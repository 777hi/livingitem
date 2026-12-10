#!/usr/bin/env python3
"""架构分层校验 —— 违规即退出码 1（可挂进 CI / 提交前检查）。

**它读的是 `gen_code_map.py` 里的 `LAYERS` 表 —— 不复制第二份。**
改分层标准只需改那一处（`docs/guides/code-map.md` §3.1 的铁律）。

规则
----
R1  跨模块依赖只能「上层 → 下层」。**下层依赖上层 = 违规**。
R2  `@Mixin` 只能声明在 L4 / L5 —— 挂原版钩子必须关在接线层。
R3  领域（`living/domain/*`）之间应尽量不互相依赖。
R5  流体方向只能来自 `FluidFlowVector` —— water 包之外**禁止**读 `FlowEntry.fromSlot()`
    自算方向（推动 / 渲染 / 水车曾各算一套，方向不一致）。零容忍，不进基线。

⚠️ **棘轮机制（为什么现在就能用）**：项目当前已有违规，一次性修完不现实。
所以基线文件 `tools/layer_baseline.txt` 记录**已存在的违规**：
**只允许减少、不允许增加** —— 新增违规 ⇒ 退出码 1。
修掉一批之后跑 `--update-baseline` 收紧基线。

**为什么不用 jQAssistant**：它最值钱的是「规则可强制」，而这条不需要 Neo4j。
详见 `docs/guides/code-map.md`。

用法
----
    python tools/check_layers.py                     # 校验（有新增违规 ⇒ 退出 1）
    python tools/check_layers.py -v                  # 连类级明细一起列
    python tools/check_layers.py --show              # 只看当前违规，不做基线比对
    python tools/check_layers.py --update-baseline   # 修完后收紧基线
"""
from __future__ import annotations

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_code_map as G  # noqa: E402  —— 复用它的 LAYERS 表与解析器（单一事实源）

ROOT = G.ROOT
BASELINE = os.path.join(ROOT, "tools", "layer_baseline.txt")

R1, R2, R3, R4, R5 = "module", "mixin", "domain", "registry", "flowdir"
TITLES = {
    R1: "R1 跨模块方向违规（下层依赖上层）",
    R2: "R2 Mixin 位置违规（只能声明在 L4 / L5）",
    R3: "R3 领域互依赖（living/domain/* 之间）",
    R4: "R4 注册入口不唯一（注册调用散落在 *Registration.java 之外）",
    R5: "R5 流体方向自算（water 包外读 fromSlot，应走 FluidFlowVector）",
}
# 规则顺序固定，便于基线文件 diff
ORDER = (R1, R2, R3, R4, R5)

# ---------------------------------------------------------------- R4 的注册方法清单
#
# ⚠️ **这是显式清单，不是自动发现** —— 自动发现会把 `CropClassifier.registerManualSeed`、
# `PerfMetrics.addLivingItem` 这类**内部装表方法**误判成注册表（实测 30 个候选里大半是误报）。
# 分类永远由人在这里显式登记；下面的反向检查**不会自动把候选加进清单**，只报「缺了一行」。
#
# 双向校验（2026-11-09 补反向）：
#   ① 清单里有、代码里找不到 ⇒ stale（原有）
#   ② `*Registration.java` 里出现注册调用、却既不在清单也不在豁免 ⇒ unlisted
# ② 防的是「新增注册方法没补清单 ⇒ R4 正则只认清单内方法 ⇒ 门禁照样通过」的静默漏检。
#
# 判据：**注册方法的调用点必须落在 `*Registration.java`，或该方法自己的声明文件里。**
# 为什么这条重要：它让「注册表有哪些成员」=「有哪些 *Registration 文件」——
# **人 / AI 都能一眼枚举，不需要静态分析**（注册式关系在图上没有边）。
#
# ⚠️ **只收「成员注册表（SPI 型）」—— 注册的是「谁实现了这个接口」，成员是**代码**。**
# **不收「规则表（数据型）」**（如 `ContainerCompatibilityConfig.register`）：它注册的是
# **数据条目**（来源是 JSON / 命令），成员从**配置文件**枚举 —— 不是这条规则管的事。
# 第一次跑 R4 就是靠这个区分收窄的（见 docs/guides/code-map.md §6）。
REGISTRY_METHODS = [
    "LivingItemManager.registerFunction",
    "EntityContainers.registerProvider",
    "ItemFormContainers.register",
    "DoubleChestResolvers.register",
    "LidOpeners.register",
    "InteractionRegistry.register",
    "InteractionRegistry.registerHandler",
    "MenuActionAccess.register",
    "InteractionPredicates.register",
    "FluidFlowBehaviors.register",
    "SlotInteractions.register",
    "TransferTargetPolicies.register",
    "ContainerTickHooks.register",
    "SlotAccessorFactory.registerProvider",
    "ContainerSnapshot.registerProvider",
    "ContainerHandoff.registerMover",
    "LivingIconRegistry.register",
    # 2026-11-09 补齐：清单建立（10-06）后新增、一直没被 R4 扫到的 SPI 注册点
    "MechanicalReceivers.register",
    "ContainerLikeItems.register",
    "RuntimeSegmentRegistry.register",
    "TickContext.registerSensorResolver",
    "TickContext.registerFluidPresenceResolver",
    "TickContext.registerSourceLedgerResolver",
]

# 已显式归类、但**不纳入 R4 正向扫描**的注册调用；反向检查见到它们算「已归类」。
# 两类成员：
#   ① 非 SPI：初始化 / 事件挂钩，不注册任何成员。
#   ② 跨约定的 SPI：`MenuSlotOwners` 体系同时被 TLM 的 `*Registration`、各 compat 的
#      `init()`、以及入口层兜底（`LivingItem.java` 的 HORSE_MENU_RESOLVER）调用，
#      本就不在 A1「领域自注册」契约内；硬纳入 R4 会把合法的入口层兜底报成违规。
# ⇒ 把「隐式漏检」变成「显式豁免」。新增这类调用也要在这里归类。
R4_EXEMPT_CALLS = {
    "Loaded.register",
    "LivingMapEventHandler.register",
    "ItemFrameMapTeleportHandler.register",
    "MenuSlotOwners.registerEntityResolver",
    "MenuSlotOwners.registerMenuResolver",
    "MenuSlotOwners.registerResolver",
}

REGISTRY_RE = re.compile(
    r"\b(" + "|".join(m.replace(".", r"\s*\.\s*") for m in REGISTRY_METHODS) + r")\s*\(")
# 反向检查用：捕获 `Owner.registerXxx(` 的 owner + 方法名（全限定名取最后一段）。
REGISTRATION_CALL_RE = re.compile(r"\b([A-Z]\w*)\.(register\w*)\s*\(")


def collect() -> tuple[dict[str, dict[tuple[str, str], int]], list[str], dict[str, set[str]]]:
    """返回 ({规则: {(源, 目标): 条数}}, 清单里已不存在的注册方法, 未归类的注册调用)。"""
    files = [G.parse_file(p) for p in G.collect_java()]
    graph = G.build_graph(files)

    lay = {m["id"]: G.layer_of(m["id"]) for m in graph["modules"]}
    out: dict[str, dict[tuple[str, str], int]] = {k: {} for k in ORDER}

    for e in graph["moduleEdges"]:
        a, b, w = e["s"], e["d"], e["w"]
        if a not in lay or b not in lay:
            continue
        if lay[a] < lay[b]:
            out[R1][(a, b)] = out[R1].get((a, b), 0) + w
        elif a.startswith("living/domain/") and b.startswith("living/domain/"):
            out[R3][(a, b)] = out[R3].get((a, b), 0) + w

    # R2：声明了 @Mixin 的类，其所在层必须是 L4 / L5
    for f in files:
        if f["kind"] == "file" or not f["mixins"]:
            continue
        if G.layer_of(f["module"]) not in (4, 5):
            out[R2][(f["pkg"] + "." + f["name"], f["module"])] = 1

    # R4：注册方法的调用点必须落在 `*Registration.java`，或该方法**自己的声明文件**里。
    # 为什么这条重要：注册式关系在图上没有边（注册表不静态认识成员）——
    # 把调用点收敛到 Registration 文件后，「注册表有哪些成员」= 「有哪些 *Registration 文件」，
    # 人和 AI 都能一眼枚举。
    decl = {f["name"]: f["path"] for f in files if f["kind"] != "file"}
    for f in files:
        if f["kind"] == "file":
            continue
        for m in REGISTRY_RE.finditer(f["code"]):
            method = re.sub(r"\s*\.\s*", ".", m.group(1))
            owner = method.split(".", 1)[0]
            if f["path"].endswith("Registration.java") or f["path"] == decl.get(owner):
                continue
            key = (method, f["path"])
            out[R4][key] = out[R4].get(key, 0) + 1

    # R5：流体方向只能来自 FluidFlowVector —— water 包之外禁止读 `FlowEntry.fromSlot()`
    # 自算方向（`code` 已剥离注释与字符串，不会误伤文档性提及）。
    # 为什么零容忍：2026-10-31 之前推动 / 渲染 / 水车各算一套，同一格水的方向不一致；
    # 收口后这条规则防止下一个消费者（活海绵等）再自算一次。
    for f in files:
        if f["kind"] == "file":
            continue
        norm = f["path"].replace("\\", "/")
        if "/living/domain/water/" in norm:
            continue   # water 包内是唯一允许读写方向算法/上游数据的地方
        n = len(re.findall(r"\.fromSlot\s*\(", f["code"]))
        if n:
            out[R5][(norm.split("/src/")[-1], "fromSlot")] = n

    # R4 反向检查：Registration 文件里出现的注册调用，必须已归到清单或显式豁免。
    # 只在「注册入口」范围内取候选，避开当年自动发现实测的大量内部装表方法误报
    # （那些不在 `*Registration.java` 里被调用）。分类仍由人做，这里只报「缺了一行」。
    listed = set(REGISTRY_METHODS)
    unlisted: dict[str, set[str]] = {}
    for f in files:
        if f["kind"] == "file" or not f["path"].endswith("Registration.java"):
            continue
        for m in REGISTRATION_CALL_RE.finditer(f["code"]):
            call = m.group(1) + "." + m.group(2)
            if call in listed or call in R4_EXEMPT_CALLS:
                continue
            unlisted.setdefault(call, set()).add(f["path"])

    stale = [m for m in REGISTRY_METHODS if m.split(".", 1)[0] not in decl]
    return out, stale, unlisted


def read_baseline() -> dict[str, dict[tuple[str, str], int]]:
    base: dict[str, dict[tuple[str, str], int]] = {k: {} for k in ORDER}
    if not os.path.exists(BASELINE):
        return base
    with open(BASELINE, encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) != 4:
                continue
            kind, a, b, n = parts
            if kind in base:
                base[kind][(a, b)] = int(n)
    return base


def write_baseline(cur: dict[str, dict[tuple[str, str], int]]) -> None:
    lines = [
        "# 架构分层基线 —— 已存在的违规。**只允许减少，不允许增加。**",
        "# 由 tools/check_layers.py 读写；除删行外请勿手改。",
        "# 修掉一批后跑：python tools/check_layers.py --update-baseline",
        "# 格式：规则 <TAB> 源 <TAB> 目标 <TAB> 条数",
        "",
    ]
    for kind in ORDER:
        rows = cur[kind]
        lines.append("# %s" % TITLES[kind])
        if not rows:
            lines.append("#   （无）")
        for (a, b), n in sorted(rows.items(), key=lambda x: (-x[1], x[0])):
            lines.append("%s\t%s\t%s\t%d" % (kind, a, b, n))
        lines.append("")
    with open(BASELINE, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines))


def main() -> int:
    verbose = "-v" in sys.argv
    show_only = "--show" in sys.argv
    update = "--update-baseline" in sys.argv

    cur, stale, unlisted = collect()
    totals = {k: (sum(cur[k].values()), len(cur[k])) for k in ORDER}

    print("=== 架构分层校验（tools/check_layers.py）===\n")
    for k in ORDER:
        n, pairs = totals[k]
        flag = "OK " if n == 0 else "!! "
        print("%s%s   %3d 条 / %d 对" % (flag, TITLES[k], n, pairs))
    if stale:
        print("\n🔴 注册方法清单已过期（清单里有、代码里找不到）—— 检查会静默失效，必须修：")
        for m in stale:
            print("   %s" % m)
    if unlisted:
        print("\n🔴 注册调用未归类（清单里没有、也不是已知非 SPI 调用）—— R4 会静默漏检，必须归类：")
        for call in sorted(unlisted):
            where = ", ".join(sorted(os.path.relpath(p, ROOT).replace("\\", "/")
                                     for p in unlisted[call]))
            print("   %s   （%s）" % (call, where))
    print()

    # 清单与代码不一致 ⇒ R4 结果本身不完整。此时无论校验还是更新基线都没有意义。
    # `--show` 只用于查看现状，不阻断。
    if (stale or unlisted) and not show_only:
        print("✗ 失败：注册清单与代码不一致 —— 先修 `REGISTRY_METHODS` / `R4_EXEMPT_CALLS`。")
        return 1

    if show_only or update:
        for k in ORDER:
            if not cur[k]:
                continue
            print("\n%s" % TITLES[k])
            for (a, b), n in sorted(cur[k].items(), key=lambda x: (-x[1], x[0])):
                extra = ""
                if k == R1:
                    extra = "  （%s → %s）" % (G.layer_name_of(G.layer_of(a)),
                                              G.layer_name_of(G.layer_of(b)))
                print("  %-28s -> %-28s %3d%s" % (a, b, n, extra))
        if update:
            write_baseline(cur)
            print("\n✅ 基线已更新：%s" % os.path.relpath(BASELINE, ROOT).replace("\\", "/"))
        return 0

    base = read_baseline()
    if not base[R1] and not base[R2] and not base[R3] and not os.path.exists(BASELINE):
        print("⚠ 还没有基线文件。先跑一次 `--update-baseline` 记录现状，之后才开始「只减不增」。")
        print("  （当前 %d 条违规会被记入基线，不算失败）"
              % sum(totals[k][0] for k in ORDER))
        return 0

    added: list[tuple[str, str, str, int, int]] = []
    shrunk: list[tuple[str, str, str, int, int]] = []
    for k in ORDER:
        for key, n in cur[k].items():
            old = base[k].get(key, 0)
            if n > old:
                added.append((k, key[0], key[1], old, n))
        for key, n in base[k].items():
            now = cur[k].get(key, 0)
            if now < n:
                shrunk.append((k, key[0], key[1], n, now))

    if added:
        print("🔴 新增违规 %d 条（基线不允许增加）：" % len(added))
        for k, a, b, old, n in sorted(added, key=lambda x: -x[4]):
            where = ""
            if k == R1:
                where = "  （%s → %s）" % (G.layer_name_of(G.layer_of(a)),
                                          G.layer_name_of(G.layer_of(b)))
            elif k == R2:
                where = "  （%s）" % G.layer_name_of(G.layer_of(b))
            print("   %-8s %-30s -> %-30s  %d → %d%s" % (k, a, b, old, n, where))
            if verbose and k == R1:
                print("           修法：让 %s 不再认识 %s —— 用注册表 / 上移契约 / 下沉入口"
                      % (a, b))
    if shrunk:
        print("\n⬇ 已消除 %d 条 —— 可以跑 `--update-baseline` 收紧基线：" % len(shrunk))
        for k, a, b, old, now in sorted(shrunk, key=lambda x: -(x[3] - x[4])):
            print("   %-8s %-30s -> %-30s  %d → %d" % (k, a, b, old, now))

    if added:
        print("\n✗ 失败：基线只允许减少，不允许增加。")
        print("  如果这是**有意的**架构决策，跑 `--update-baseline` 显式接受它。")
        return 1
    if shrunk:
        print("\n✓ 通过（有已消除项，记得收紧基线）")
    else:
        print("✓ 通过（无新增违规）")
    return 0


if __name__ == "__main__":
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except (AttributeError, ValueError, OSError):
        pass
    sys.exit(main())
