"""
Documentation system consistency checker.

Verifies the invariants declared in docs/README.md §7 ("改完必查"):
  1. Path reality      - every path mentioned in a doc exists: relative markdown links,
                         repo-relative docs/... / src/... mentions, and the pointer columns
                         of decisions.md / glossary.md (resolved relative to docs/)
  2. Test green        - 最近一次**全量**测试快照 failures/errors 恒 0，且当前 XML 无失败
                         （快照由 tools/gen_test_summary.py 生成，局部 --tests 不覆盖它）
  3. Test tree         - test-map.md 生成区由 tools/gen_test_map.py 从 src/test 扫描生成，
                         逐字一致（2026-11-18 起；取代手维护名录）
  5. Entry size        - AGENTS.md stays under the entry budget (soft warning)
  6. Decisions         - 已退役（2026-11-22）：decisions.md 归档，supersedes 校验退出
  7. Java symbols      - docs 提到的 Living*.java / *Mixin.java 必须存在
  8. Commands          - docs 引用的 /livingitem 子命令必须已注册
  9. Method refs       - docs 里 ClassName.method(...) 的方法必须存在于源码
 10. §0 玩法定义        - 每份 docs/tech/living-*-tech.md 必含「§0 玩法定义」
 11. buffer 滞留       - 标着「已完成」却留在 buffer（不稳定层）的文档（soft warning）
 12. buffer 索引       - README 状态表与各文档头部「状态：」行一致
                         （表由 tools/gen_buffer_index.py 生成；不一致 = 改了头部没重跑生成器）
 13. 共享状态名单      - shared-state.md 的名单区由 tools/gen_rosters.py 扫描源码生成，
                         必须与源码逐字一致（2026-11-01 由「成员名出现即可」升级为生成制）
 14. 事件处理器名单    - event-threading.md 的 @SubscribeEvent 名单区同上
 15. 容器形态覆盖      - 每个具体 *ContainerContext 必须在 container-data-lifecycle.md 出现
                         （仍是存在性判据：那张矩阵是跨类横切，只能人写 + 带判据）
 16. 日期字段禁入      - 活跃层 + buffer 的 md 不得含「最后更新」页眉字段（D-doc-09，
                         archive 豁免）；字段不可复算必漂，负向检查防模仿回潮
 17. 版本字段禁入      - 活跃层 + buffer 不得含「文档版本」页眉字段（D-doc-10，零例外）；
                         红电 vN 引擎修订指针保留（语义见 glossary「修订历史块」）
 18. 配置路径          - JSON 配置的 init() 必须解析到 config/living_item，文档路径同口径
 19. 配置翻译          - ModConfigSpec 的 define/push 都有 .translation，键在中英文语言文件齐备
 20. 源码文档引用      - src 的 Java 注释里写的 docs/...md 必须存在，且不得引用 docs/buffer/ 未定案稿

Checks 1-3, 6-10 and 12-20 fail the run (exit 1).
Checks 5 and 11 only warn: both are maintenance signals that need a human decision,
not correctness errors.

Usage: python tools/doc_check.py [-v]
       DOC_CHECK_STRICT=1 python tools/doc_check.py   # 无全量测试快照时 FAIL（CI 用）
"""
import os
import re
import sys
import glob
import json
import datetime

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VERBOSE = "-v" in sys.argv
# CI 里没跑全量测试 / 没产出快照时必须红，不能静默 SKIP。
# 本地开发保留 SKIP：改文档时不必先跑全量测试。
STRICT = os.environ.get("DOC_CHECK_STRICT") == "1"

ENTRY = os.path.join(ROOT, "AGENTS.md")
RESULTS = os.path.join(ROOT, "build", "test-results", "test", "TEST-*.xml")
# 与 tools/gen_test_summary.py 的 SNAPSHOT 保持一致：全量测试结果的独立落点。
SNAPSHOT = os.path.join(ROOT, "build", "verification", "full-test-summary.json")
BUFFER = os.path.join(ROOT, "docs", "buffer")
# 全局索引指针列的 .md 名必须能从 docs/ 出发解析（相对路径口径）。
# 值 = 数据行前缀；空串表示「表头 / 分隔行以外的所有表格行」。
INDEX_POINTER_COLUMNS = {
    os.path.join(ROOT, "docs", "decisions.md"): "| D-",
    os.path.join(ROOT, "docs", "glossary.md"): "",
}

# chars（不是磁盘字节）：这是 AI 的**加载预算**，而 AI 按 token 消耗上下文，
# 与文件在磁盘上占多少字节无关（中文 UTF-8 一个字符 3 字节，差 1.5 倍）。
# 曾写「≤20KB」⇒ 22,377 字节的 AGENTS.md 被判 OK，红线形同虚设（2026-10-10 修正）。
ENTRY_BUDGET = 20000            # chars, see docs/README.md §1

failures = []
warnings = []


def rel(p):
    return os.path.relpath(p, ROOT).replace("\\", "/")


def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


def doc_files():
    """入口 + docs/ 下所有 md。**归档层排除**：冻结历史引用早已删除的文件是正常的，
    不该要求它链接有效（归档层不进加载路径、也不再编辑）。"""
    out = [ENTRY]
    for f in glob.glob(os.path.join(ROOT, "docs", "**", "*.md"), recursive=True):
        if os.sep + "archive" + os.sep in f:
            continue
        out.append(f)
    return out


def resolves(base, t):
    """渲染器口径：markdown 相对链接按「文件所在目录」解析——这里也只认这个。
    仓库根相对写法（从别目录写 `docs/...`）目标也许真实存在，但**点击是 404**，
    由 check_paths 降级为警告（2026-10-31 起；此前 ROOT 兜底曾掩盖 tech 层两条真断链）。"""
    return os.path.exists(os.path.normpath(os.path.join(base, t)))


def resolves_from_root(t):
    return os.path.exists(os.path.normpath(os.path.join(ROOT, t)))


# ---------------------------------------------------------------- 1. path reality

PLANNED_MARKERS = ("未建", "待建", "规划中", "已删除", "待补")


def check_paths():
    bad = []
    root_rel = []
    for f in doc_files():
        # buffer 层（设计稿 / 计划 / 路线图）整体豁免：它天然会描述**尚未创建**的文件路径，
        # 与第 7 项（Java 符号）、第 9 项（方法名）同一口径 —— 「设计稿可以引用未实现的东西」。
        if "buffer" in os.path.relpath(f, ROOT).replace("\\", "/").split("/"):
            continue
        text = read(f)
        base = os.path.dirname(f)

        for line in text.split("\n"):
            # 讨论「待建 / 已删除」文件的行不算断链
            if any(k in line for k in PLANNED_MARKERS):
                continue

            # markdown links: [label](target) — relative, or absolute file:// URLs
            # (earlier AI tools wrote file:///g:/... links; verify those too, don't skip them)
            for m in re.finditer(r"\]\(([^)\s]+)\)", line):
                t = m.group(1).strip()
                if not t or t.startswith(("http://", "https://", "mailto:")):
                    continue
                t = t.split("#")[0]
                if not t or t.startswith("/"):
                    continue
                if t.startswith("file:///"):
                    if not os.path.exists(t[len("file:///"):]):
                        bad.append((rel(f), m.group(1), "file:// 链接"))
                elif not resolves(base, t):
                    if resolves_from_root(t):
                        root_rel.append((rel(f), t))
                    else:
                        bad.append((rel(f), t, "相对链接"))

            # repo-relative mentions of docs/... or src/...
            for m in re.finditer(r"(?<![\w/.-])((?:docs|src)/[\w\-/.]*[\w\-]\.(?:md|java))", line):
                t = m.group(1)
                if not os.path.exists(os.path.join(ROOT, t)):
                    bad.append((rel(f), t, "仓库路径"))

        if f in INDEX_POINTER_COLUMNS:
            row_prefix = INDEX_POINTER_COLUMNS[f]
            for line in text.split("\n"):
                if row_prefix:
                    if not line.startswith(row_prefix):
                        continue
                elif (not line.startswith("|")
                      or line.startswith("|---")
                      or line.startswith("| 术语")):
                    continue
                cell = line.strip().strip("|").split("|")[-1]
                for m in re.finditer(r"`([^`\s]+\.md)`", cell):
                    t = m.group(1)
                    if not os.path.exists(os.path.join(base, t)):
                        bad.append((rel(f), t, "索引指针(相对 docs/)"))

    if bad:
        seen = set()
        for f, t, kind in bad:
            if (f, t) in seen:
                continue
            seen.add((f, t))
            failures.append(f"[路径] {f} 提到的 {kind} 不存在: {t}")
    if root_rel:
        seen = set()
        for f, t in root_rel:
            if (f, t) in seen:
                continue
            seen.add((f, t))
            warnings.append(f"[路径] {f} 的链接 {t} 按所在目录解析不到（仓库根相对写法，渲染器点击 404）——改成从文件出发的相对路径")
    print(f"1. 路径真实性      : {'FAIL' if bad else 'OK'}"
          + (f"（{len(set((a, b) for a, b, _ in bad))} 处）" if bad else "")
          + (f"（另 {len(set(root_rel))} 处根相对 → 警告）" if root_rel else ""))


# ---------------------------------------------------------------- 2/3. AGENTS.md facts

def check_test_green():
    """最近一次全量测试必须全绿（2026-11-09 改，D-doc-08）。

    旧口径把 AGENTS.md 声明的条数与 `build/test-results/test/*.xml` 比对：该目录会被
    `--tests` 局部运行覆盖 ⇒ 改一次文档也得先跑全量测试。现在改成：
      - `gen_test_summary.py` 只把**全量**结果写进独立快照（局部运行不覆盖）
      - 这里只校验快照 failures/errors == 0；条数不进任何文档（铁律 3）
    当前 XML 若出现 failures/errors（哪怕局部跑挂了）也立即 FAIL。
    无快照时本地 SKIP + 警告、CI 严格模式 FAIL。
    ⚠️ 本地门禁只证明「最近一次全量全绿」，不证明「当前代码已测」——
    后者由 CI 的 `./gradlew build` 兜底，见 AGENTS.md「提交前必跑」。
    """
    # 当前结果目录的失败信号：局部运行失败也要拦
    cur_bad = {"failures": 0, "errors": 0}
    for f in glob.glob(RESULTS):
        h = re.search(r"<testsuite[^>]*>", read(f))
        if not h:
            continue
        for k in cur_bad:
            m = re.search(r'%s="(\d+)"' % k, h.group(0))
            if m:
                cur_bad[k] += int(m.group(1))
    if cur_bad["failures"] or cur_bad["errors"]:
        failures.append(
            f"[全绿] 当前测试 XML 有 failures={cur_bad['failures']} errors={cur_bad['errors']}")
        print("2. 测试全绿（快照）: FAIL（当前测试 XML 有失败）")
        return

    if not os.path.exists(SNAPSHOT):
        if STRICT:
            failures.append("[全绿] 无全量测试快照：CI 必须先 ./gradlew build 并跑 gen_test_summary.py")
            print("2. 测试全绿（快照）: FAIL（无快照，严格模式）")
        else:
            warnings.append("[全绿] 无全量测试快照 —— 跑一次 ./gradlew test --rerun 后由 hook 自动记录；改文档不受影响")
            print("2. 测试全绿（快照）: SKIP（无快照）")
        return

    try:
        snap = json.loads(read(SNAPSHOT))
    except (ValueError, OSError) as e:
        failures.append(f"[全绿] 快照损坏：{e}")
        print("2. 测试全绿（快照）: FAIL（快照损坏）")
        return
    bad_f, bad_e = snap.get("failures") or 0, snap.get("errors") or 0
    if bad_f or bad_e:
        failures.append(f"[全绿] 最近一次全量测试 failures={bad_f} errors={bad_e}")
        print(f"2. 测试全绿（快照）: FAIL（快照 failures={bad_f} errors={bad_e}）")
        return
    print(f"2. 测试全绿（快照）: OK（{snap.get('tests')} 条，failures=0 errors=0，"
          f"记录于 {snap.get('recordedAt')}）")

    # 源码 / 资源指纹：快照对应的被测内容与当前不一致时提醒重跑。
    # 本地只 WARNING（指纹分不出注释与逻辑，纯注释改动不该逼跑全量）；CI 严格模式升级 FAIL。
    try:
        sys.path.insert(0, os.path.join(ROOT, "tools"))
        import gen_test_summary as gts
        cur_hash = gts.source_hash()
    except ImportError as e:
        warnings.append(f"[全绿] 无法导入 gen_test_summary，跳过源码指纹比对（{e}）")
        return
    snap_hash = snap.get("srcHash")
    if not snap_hash:
        warnings.append("[全绿] 旧快照无源码指纹 —— 跑一次 ./gradlew test --rerun 由 hook 记录")
    elif cur_hash != snap_hash:
        msg = ("[全绿] 源码 / 资源自快照后有改动：本地绿不代表当前代码已测，"
               "提交前确认全量覆盖（CI build 兜底）")
        if STRICT:
            failures.append(msg)
            print("2. 源码指纹        : FAIL（当前源码与快照被测内容不一致）")
        else:
            warnings.append(msg)
            print("2. 源码指纹        : WARN（源码 / 资源自快照后有改动）")


def check_test_tree():
    """docs/reference/test-map.md 的测试树由 tools/gen_test_map.py 从 src/test 扫描生成
    （2026-11-18 转生成制，取代手维护名录 —— 手写名录实测漏列过新增测试类，
    且旧校验只比对文件名集合、不管每行的「守什么」是否过期）。
    与第 12/13/14 项同构：生成区必须与源码扫描结果逐字一致。"""
    try:
        sys.path.insert(0, os.path.join(ROOT, "tools"))
        import gen_test_map as gtm
    except ImportError as e:
        failures.append("[测试树] 无法导入 tools/gen_test_map.py（%s）" % e)
        print("3. 测试树一致性    : FAIL（生成器不可用）")
        return
    fm = os.path.join(ROOT, "docs", "reference", "test-map.md")
    state, why = gtm.check_region(fm, gtm.build_block)
    n = gtm.count()
    if state == "ok":
        print("3. 测试树一致性    : OK（%d 个 .java · 名录与描述均由源码生成）" % n)
    elif state == "missing":
        failures.append("[测试树] test-map.md %s —— 需补 begin/end 生成区标记" % why)
        print("3. 测试树一致性    : FAIL（%s）" % why)
    else:
        failures.append("[测试树] test-map.md 生成区与源码不一致 —— 跑 python tools/gen_test_map.py")
        print("3. 测试树一致性    : FAIL（生成区过期，源码已变）")


# ---------------------------------------------------------------- 5. entry size

def check_entry_size():
    n = len(read(ENTRY))
    if n > ENTRY_BUDGET:
        warnings.append(f"[体量] AGENTS.md {n} 字符 > 预算 {ENTRY_BUDGET} —— 先查冗余（章节重复），再考虑降级搬 docs/reference/（docs/README.md §1/§5）")
        print(f"5. 入口体量        : WARN（{n} > {ENTRY_BUDGET}）")
    else:
        print(f"5. 入口体量        : OK（{n} / {ENTRY_BUDGET}）")


# ---------------------------------------------------------------- 6/7. java symbols

# 只检查「本项目专有命名」的类引用。原判据注释曾写「原版 / 第三方没有 Living* / *Mixin 命名的类」
# —— **这句是错的**（见下方 2026-10-03 实测）。当前口径：**带 `.java` 后缀**才检查。
# 2026-09-22 探针：命中 5 处，全是「| X.java | 删除 |」表格写法 ⇒ 已加豁免。
#
# ⚠️ 2026-10-03 试过放宽（去掉 `.java` 要求，直接匹配类名）：**放弃**。
# 实测命中 73 处，其中约 43 处是**误报**，且**无法机械排除**：
#   - 原版 / NeoForge 的 Living* 类：`LivingEntity`(×12)、`LivingDamageEvent`(×5)、
#     `LivingIncomingDamageEvent`(×3)、`LivingKnockBackEvent`、`LivingEquipmentChangeEvent`
#   - 第三方（Sable）的 Mixin：`ServerboundMovePlayerPacketMixin`(×5)、`ChunkMapMixin`(×3) …
#   - 占位符写法：`LivingXxxData` / `LivingXxxItemOverrides`
# ⇒ **「Living 前缀」不足以判定是本项目类。** 带 `.java` 后缀虽窄，但误报率≈0 ——
#   **窄而准 > 宽而吵**（一个 59% 误报的检查会被无视，等于没有）。
#   代价：不带后缀的引用（实例 `gui-interaction-system.md` 的 `LivingFunctionConfig`）**仍会漏**，
#   属**已知盲区**，只能靠人工复核。要补的话需要"原版类清单"之类的机制，成本另算。
JAVA_SYMBOL_RE = re.compile(r"\b(Living[A-Za-z0-9_]*\.java|[A-Z][A-Za-z0-9_]*Mixin\.java)\b")
# 行级豁免：讲历史/计划的行不算误导（「删除」覆盖「| X.java | 删除 |」这种表格写法）
JAVA_SKIP_WORDS = ("已删除", "已移除", "未实现", "设计稿", "待建", "不存在", "已废弃", "作废", "删除")
# 路径级豁免：引用原版 / 第三方源码的文件名，不是本项目文件
JAVA_SKIP_PATHS = ("libs/src/", "net/minecraft", "net/neoforged", "minecraft/")


def check_java_symbols():
    """文档提到的本项目 Java 文件必须存在（2026-09-22 新增）。

    **为什么需要**：第 1 项只校验 `.md` 链接；而文档大量以**文件名**形式引用 Java 类
    （`LivingXxx.java`、`FooMixin.java`），这类引用**不受任何机械检查**，只能靠人记性 ——
    实测漂移过多次（`Config.java`、`LivingButton.java`、`chest_living.png` 都是这么发现的）。
    用户原则：「文档是帮助我们了解项目的，**不是误导我们的**」。

    判据：文档（**排除 archive / buffer**）里出现的 `Living*.java` / `*Mixin.java`
    必须能在 `src/**` 找到；讲历史或计划的行（含「删除 / 未实现 / 设计稿…」）豁免。
    ⚠️ **不带 `.java` 后缀的引用不在检查范围** —— 放宽试过，因误报率 59% 而放弃，
    理由见上方 `JAVA_SYMBOL_RE` 的注释。
    """
    have = set()
    for root, _dirs, files in os.walk(os.path.join(ROOT, "src")):
        for f in files:
            if f.endswith(".java"):
                have.add(f)

    docs = [ENTRY]
    for f in glob.glob(os.path.join(ROOT, "docs", "**", "*.md"), recursive=True):
        parts = f.replace("\\", "/").split("/")
        if "archive" in parts or "buffer" in parts:
            continue
        docs.append(f)

    bad = []
    for p in docs:
        for i, line in enumerate(read(p).split("\n"), 1):
            if any(w in line for w in JAVA_SKIP_WORDS):
                continue
            if any(w in line for w in JAVA_SKIP_PATHS):
                continue
            for m in JAVA_SYMBOL_RE.finditer(line):
                if m.group(1) not in have:
                    bad.append("%s:%d 提到不存在的 %s" % (rel(p), i, m.group(1)))

    if bad:
        for b in bad:
            failures.append("[符号] " + b)
        print("7. Java 符号真实性 : FAIL（%d 处）" % len(bad))
        if VERBOSE:
            for b in bad:
                print("      " + b)
    else:
        print("7. Java 符号真实性 : OK")


def check_decisions():
    """第 6 项已于 2026-11-22 退役：决策索引 decisions.md 归档到 docs/archive/，
    supersedes 链校验随之退出（现行口径由 tech §0 / system-design 自检）。
    保留此函数只为输出编号 6 的退役说明，不静默消失。"""
    print("6. 决策取代关系    : 退役（decisions.md 已归档，2026-11-22）")


def check_commands():
    """命令真实性（2026-09-27 新增，第 8 项）：文档里写的 /livingitem ... 必须真实存在。

    **为什么需要**：第 7 项只校验 Java 文件名，第 1 项只校验 md 链接 ——
    两者都覆盖不到「文档里写的命令字符串」。2026-09-27 `/living_monitor` 迁至
    `/livingitem debug` 时，代码改了、4 份活跃文档共 10 处旧命令名残留，
    全部校验静默通过 ⇒ 读者照着敲会得到「未知指令」。

    判据：文档里 `/livingitem` 之后的每一级 token，必须是源码中
    `Commands.literal("...")` 注册过的字面量（参数占位符 `<x>` / `[x]` / `a|b` 跳过）。
    """
    literals = set()
    for f in glob.glob(os.path.join(ROOT, "src", "main", "java", "**", "*.java"), recursive=True):
        with open(f, encoding="utf-8") as fh:
            literals |= set(re.findall(r'literal\("([\w_]+)"\)', fh.read()))
    if not literals:
        print("8. 命令真实性      : SKIP（未找到 literal 注册）")
        return

    bad = []
    for p in doc_files():
        text = read(p)
        lines = text.split("\n")
        for i, line in enumerate(lines):
            # 行级豁免：含「待建」等标记的行不是断言 —— 设计稿描述未来命令是正当场景
            # （与第 1 项 PLANNED_MARKERS、第 7 项 JAVA_SKIP_WORDS 同一语义：
            #   「讲计划的行」不等于「声称它已存在」）。
            # 2026-09-28：interaction-rule-design.md §3 提到尚未实现的
            # /livingitem interaction ... 时首次触发本豁免需求。
            if any(k in line for k in PLANNED_MARKERS):
                continue
            m = re.search(r"/livingitem(?![A-Za-z0-9_])", line)
            if not m:
                continue
            # 单行命令形态：逐「纯 ASCII 词」校验 /livingitem 之后的 token，
            # 遇到参数占位符 <x>、含 / 的路径、或中文说明即停止 —— 那些不是命令级别。
            rest = line[m.end():]
            for tok in rest.split():
                if not re.fullmatch(r"[A-Za-z0-9_]+", tok):
                    break                      # 参数 / 路径 / 自然语言 ⇒ 命令到此结束
                if tok.isdigit():
                    continue                   # 示例命令里的参数值（如 register 9 54）
                if tok not in literals:
                    bad.append((rel(p), tok))

            # 树形图形态：/livingitem 单独一行，子命令画在下面（├── container / └── debug）
            # —— 这是 commands.md 的主要写法，必须一并校验，否则导航核心反而是盲区。
            if not rest.strip():
                for ln in lines[i + 1: i + 11]:
                    tm = re.match(r"^\s*[│\s]*[├└]──\s+([A-Za-z0-9_]+)", ln)
                    if tm:
                        if tm.group(1) not in literals:
                            bad.append((rel(p), tm.group(1)))
                    elif ln.strip() and not ln.lstrip().startswith("│"):
                        break                  # 离开树形图

    if bad:
        seen = set()
        for f, t in bad:
            if (f, t) in seen:
                continue
            seen.add((f, t))
            failures.append(f"[命令] {f} 引用了未注册的子命令: /livingitem ... {t}")
        print(f"8. 命令真实性      : FAIL（{len(seen)} 处）")
    else:
        print("8. 命令真实性      : OK")


# ---------------------------------------------------------------- 9. method refs

# 只检查「本项目类 + 方法」的组合引用（`ClassName.method(`）。
# ⚠️ **已知盲区**：**不带类名的裸方法名**（如 `getSlotSignal()`）不在检查范围 ——
# 方法名太泛（`getSignal` / `tick` / `calculate` 都是原版或通用名），放宽会误报爆炸。
# 口径与第 7 项一致：**窄而准 > 宽而吵**。
METHOD_REF_RE = re.compile(r"\b([A-Z][A-Za-z0-9_]*)\.([a-zA-Z_][A-Za-z0-9_]*)\s*\(")


def check_method_refs():
    """文档里 `ClassName.method(...)` 引用的方法必须在本项目源码中存在（2026-10-08 新增）。

    **为什么需要**：第 7 项只断言「文档提到的 `Living*.java` 文件必须存在」，
    **不校验方法名** ⇒ 删掉的方法会永远留在文档里。
    实测（2026-10-08）：`ContainerRedstoneData.getSlotSignal` 已从代码删除，
    但 `living-redstone-tech.md` / `living-tnt-tech.md` 仍有 4 处引用，无任何机械检查能发现。
    用户原则同第 7 项：「**文档不是误导我们的**」。

    判据：文档（**排除 archive / buffer** —— 冻结历史与设计稿可以引用未实现的东西）
    里出现 `ClassName.method(` 形式，若 `ClassName` 是**本项目已有类**，
    则 `method` 必须能在 `src/**` 任意位置找到（跨文件 / 继承 / 接口都算存在）。
    豁免：讲历史 / 计划的行（复用 `JAVA_SKIP_WORDS`）。

    ⚠️ **不带类名的裸方法名不在检查范围**（已知盲区，理由见上方 `METHOD_REF_RE` 注释）。
    """
    class_names = set()
    for root, _dirs, files in os.walk(os.path.join(ROOT, "src", "main", "java")):
        for f in files:
            if f.endswith(".java"):
                class_names.add(f[:-5])

    src_files = []
    for root, _dirs, files in os.walk(os.path.join(ROOT, "src", "main", "java")):
        for f in files:
            if f.endswith(".java"):
                src_files.append(os.path.join(root, f))
    all_src = "\n".join(read(p) for p in src_files)
    # 粗粒度即可：任何位置出现过 `name(` 就认为该方法名存在（含调用点，宽松 ⇒ 少误报）
    known_methods = set(re.findall(r"\b([a-zA-Z_][A-Za-z0-9_]*)\s*\(", all_src))

    docs = [ENTRY]
    for f in glob.glob(os.path.join(ROOT, "docs", "**", "*.md"), recursive=True):
        parts = f.replace("\\", "/").split("/")
        if "archive" in parts or "buffer" in parts:
            continue
        docs.append(f)

    bad = []
    for p in docs:
        for i, line in enumerate(read(p).split("\n"), 1):
            if any(w in line for w in JAVA_SKIP_WORDS):
                continue
            if any(w in line for w in JAVA_SKIP_PATHS):
                continue
            for m in METHOD_REF_RE.finditer(line):
                cls, meth = m.group(1), m.group(2)
                if cls not in class_names:
                    continue          # 原版 / 第三方类，不管
                if meth not in known_methods:
                    bad.append("%s:%d 提到不存在的 %s.%s" % (rel(p), i, cls, meth))

    # 历史：2026-10-08 上线首日曾以 **warning 级**试运行（当时报出 13 处陈旧引用、
    # 跨 8 个文档，超出当日任务范围）⇒ 同日清完后**已恢复 fail 级**。
    if bad:
        for b in bad:
            failures.append("[方法] " + b)
        print("9. 方法名真实性    : FAIL（%d 处）" % len(bad))
        if VERBOSE:
            for b in bad:
                print("      " + b)
    else:
        print("9. 方法名真实性    : OK")


# ---------------------------------------------------------------- 10. §0 play section

def check_play_sections():
    """每份 docs/tech/living-*-tech.md 必须含「## §0 玩法定义」（规约见 docs/README.md §2）。

    为什么值得自动检查：§0 是**功能需求的来源**与**行为对错的判据**，也是 AI 读子系统的
    **第一站**（AGENTS 子系统索引已注明「读子系统先读 §0」）。新加活物品时**漏写 §0
    没有别的地方会报** —— 文档系统里其它检查都只看链接 / 条数 / 符号，看不到"这一节缺失"。
    """
    files = sorted(glob.glob(os.path.join(ROOT, "docs", "tech", "living-*-tech.md")))
    missing = []
    for f in files:
        # 接受「§0 玩法定义」及带后缀写法；亦兼容活武器原有的「§0 定位与铁律」标题
        if not re.search(r"^## §0 (玩法定义|定位与铁律)", read(f), re.M):
            missing.append(os.path.basename(f))
    if missing:
        failures.append(f"[§0 玩法定义] 以下 tech 文档缺 §0: {missing}")
        print(f"10. §0 玩法定义    : FAIL（{len(missing)}/{len(files)} 份缺失）")
    else:
        print(f"10. §0 玩法定义    : OK（{len(files)} 份全覆盖）")


# ---------------------------------------------------------------- 11. buffer 滞留

# 完成态词 / 未完成态词。**未完成态词优先**：一份「部分落地」「进行中」的计划
# 内部会用 ✅ 标记已完成步骤，只匹配完成词会误报（实测 open-plan.md、
# power-refactoring-plan.md 都会命中）⇒ 双向判据。
DONE_WORDS = ("已实现", "已验收", "全部完成", "已完成", "已落地")  # 不含「已定案」：合法分类「已定案未实施」会误报（2026-11-08 状态行口径）
OPEN_WORDS = ("进行中", "部分", "未定案", "待办", "待做", "待拍板", "探讨",
              "设计中", "未实现", "规划中", "未完成", "待决")
# 旧 40 字窗口（STATUS_WINDOW）已退出（2026-11-18）：固定窗口会漏后置完成词，
# 且对粗体「**状态**：」失明。检测改用 gen_buffer_index.status_sentence
# （完整状态句，到「——」/「；」为止），与第 12 项共用同一实现。


def check_buffer_staleness():
    """buffer 层滞留检测（2026-10-10 新增，警告级）。

    防的是 docs/README.md 铁律 0 点名的**头号误导**：buffer 的定义是
    「不稳定 / 未定案，别当现状读」，一份标着「✅ 已实现并验收」的文档待在那里，
    新 AI 会把它当成未定案的设计稿（或反过来，把未定案当现状）。

    **只报警，不自动搬运**：其它活跃文档或 `buffer/README.md` 索引可能正指向它，
    搬走必然断链（第 1 项随后会报）⇒ 搬 / 改状态标注由人决定，脚本只负责提醒。

    判定口径 = `gen_buffer_index.status_sentence`（状态句到「——」/「；」为止），
    与第 12 项共用同一实现：粗体「**状态**：」与后置完成词都不再漏（2026-11-18 收口）。
    """
    try:
        sys.path.insert(0, os.path.join(ROOT, "tools"))
        import gen_buffer_index as gbi
    except ImportError as e:  # 生成器缺失/语法错：直接红，别静默跳过
        failures.append("[buffer 滞留] 无法导入 tools/gen_buffer_index.py（%s）" % e)
        print("11. buffer 滞留      : FAIL（生成器不可用）")
        return
    stale = []
    for p in sorted(glob.glob(os.path.join(BUFFER, "*.md"))):
        val = gbi.status_sentence(p)          # 只看状态句，不含「——」后的指针 / 正文
        if any(w in val for w in DONE_WORDS) and not any(w in val for w in OPEN_WORDS):
            stale.append(os.path.basename(p))
    if stale:
        warnings.append(
            "[buffer 滞留] 已完成文档仍在 buffer（会被当未定案读）: " + ", ".join(stale)
            + " —— 搬 docs/archive/（**须同步改入口指针**，第 1 项会兜底）或就地改状态标注")
        print(f"11. buffer 滞留      : WARN（{len(stale)} 份）")
    else:
        print("11. buffer 滞留      : OK")


# ---------------------------------------------------------------- 12. buffer index

def check_buffer_index():
    """docs/buffer/README.md 的状态表由 tools/gen_buffer_index.py 从各文档头部
    「状态：」行生成（2026-10-31 起，取代手工导航快照——手工快照实测必漂）。
    不一致 = 有人改了头部没重跑生成器 ⇒ 跑 `python tools/gen_buffer_index.py`。"""
    import subprocess
    r = subprocess.run(
        [sys.executable, os.path.join(ROOT, "tools", "gen_buffer_index.py"), "--check"],
        capture_output=True, text=True, encoding="utf-8", errors="replace", cwd=ROOT,
    )
    out = (r.stdout or r.stderr or "").strip().splitlines()
    print(out[-1] if out else "12. buffer 索引      : FAIL（生成器无输出）")
    if r.returncode != 0:
        failures.append("[buffer 索引] README 生成区与各文档头部状态行不一致 —— 跑 python tools/gen_buffer_index.py")


SHARED_STATE_DOC = os.path.join(ROOT, "docs", "reference", "shared-state.md")
EVENT_THREADING_DOC = os.path.join(ROOT, "docs", "reference", "event-threading.md")
CONTAINER_LIFECYCLE_DOC = os.path.join(ROOT, "docs", "reference", "container-data-lifecycle.md")

# 共享状态扫描：与 docs/reference/shared-state.md 的范围一致。
_STATIC_DECL = re.compile(
    r'static\s+final\s+([A-Za-z_][\w.]*(?:\s*<[^;=]*?>)?)\s+([A-Za-z_]\w*)\s*=\s*([^;]+);',
    re.S)
_STATIC_IMMUTABLE = (
    "Map.of", "List.of", "Set.of", "Collections.empty", "Collections.unmodifiable",
    "TypeToken", "StreamCodec", "Codec.", "buildMap()", "new SlotMapping", "ThreadLocal",
)
_SHARED_EXCLUDED_CLASSES = {
    # 配置 / 规则表（启动或 /reload 装载）
    "ActivationRuleConfig", "InteractionRuleConfig", "InteractionRegistry",
    "InteractionPredicates", "ContainerRuleConfig", "ContainerCompatibilityConfig",
    "FluidTransformTable", "FluidFlowBehaviors", "CropClassifier",
    # 启动期注册表
    "ContainerDataKey", "RuntimeSegmentRegistry", "ContainerSnapshot", "ContainerTickHooks",
    "ItemFormContainers", "ContainerHandoff", "ContainerLikeItems", "SlotAccessorFactory",
    "SlotInteractions", "MenuSlotOwners",
    # 反射 / 类型缓存（按类有界）
    "ContainerContexts", "AvaritiaMenuResolver", "SophisticatedMenuResolver",
    # 客户端缓存 / 渲染状态
    "BeaconHostClientCache", "BeaconPlayerHostClientCache", "EnderChannelClientCache",
    "LivingMapClientCache", "LivingToolHostClientCache", "LivingToolPlayerClientCache",
    "IrisBeamTagging",
    # 诊断 / 调试
    "PerfMetrics", "ContainerMonitor",
    # 不可变查找表
    "ContainerFluidData",
}
_SHARED_EXCLUDED_FIELDS = {
    "LivingItemManager#FUNCTIONS",  # 启动期注册表；同类的 APPLICABLE_CACHE 在总表内
}


def _scan_shared_state_keys():
    keys = set()
    for root in ("src/main/java/com/qiqi/li/living", "src/main/java/com/qiqi/li/network"):
        for path in glob.glob(os.path.join(ROOT, root, "**", "*.java"), recursive=True):
            owner = os.path.splitext(os.path.basename(path))[0]
            try:
                src = read(path)
            except OSError:
                continue
            for m in _STATIC_DECL.finditer(src):
                typ = m.group(1).strip()
                base = typ.split("<")[0].split(".")[-1]
                if base not in ("Map", "Set", "List", "Queue", "Deque", "ConcurrentHashMap") \
                        and not base.endswith("Cache"):
                    continue
                init = m.group(3)
                if any(marker in init for marker in _STATIC_IMMUTABLE):
                    continue
                keys.add(f"{owner}#{m.group(2)}")
    return keys


def _check_roster(item_no, label, doc_path, builder_name, count_name):
    """第 13 / 14 项的共同实现：文档的「名单生成区」必须与源码扫描结果逐字一致。

    2026-11-01 改口径。旧版只要求每个成员名在文档里**出现过** —— 那是存在性判据：
    手写表格能满足它，而表格里的**行内容**（线程 / 清理 / 持久化）写错时照样绿灯。
    实测两处错行正是这样漏过的（Unload「异步线程」、ItemFormLiveViews「每 tick 重建」）。
    ⇒ 名单交给 tools/gen_rosters.py 生成，本项改为校验「与源码一致」；
      人手写的复述列从文档里删除，剩下的判断改由「判断清单」承载（要求带判据，不受本项校验）。
    """
    if not os.path.exists(doc_path):
        failures.append("[参考层名单] 缺 %s" % os.path.relpath(doc_path, ROOT))
        print("%s. %s    : FAIL（缺文档）" % (item_no, label))
        return
    sys.path.insert(0, os.path.join(ROOT, "tools"))
    try:
        import gen_rosters as gr
    except ImportError as e:  # 生成器缺失/语法错：直接红，别静默跳过
        failures.append("[参考层名单] 无法导入 tools/gen_rosters.py（%s）" % e)
        print("%s. %s    : FAIL（生成器不可用）" % (item_no, label))
        return
    state, why = gr.check_region(doc_path, getattr(gr, builder_name))
    n = getattr(gr, count_name)()
    if state == "ok":
        print("%s. %s    : OK（%d 项 · 名单区由源码生成）" % (item_no, label, n))
    elif state == "missing":
        failures.append("[参考层名单] %s %s —— 需补 begin/end 生成区标记" % (label, why))
        print("%s. %s    : FAIL（%s）" % (item_no, label, why))
    else:
        failures.append("[参考层名单] %s 的名单区与源码不一致 —— 跑 python tools/gen_rosters.py" % label)
        print("%s. %s    : FAIL（名单区过期，源码已变）" % (item_no, label))


def check_shared_state_coverage():
    _check_roster("13", "共享状态覆盖", SHARED_STATE_DOC,
                  "build_shared_block", "shared_roster_count")


def check_event_threading_coverage():
    _check_roster("14", "事件线程覆盖", EVENT_THREADING_DOC,
                  "build_event_block", "event_roster_count")


def check_container_form_coverage():
    if not os.path.exists(CONTAINER_LIFECYCLE_DOC):
        failures.append("[容器形态] 缺 docs/reference/container-data-lifecycle.md")
        print("15. 容器形态覆盖    : FAIL（缺矩阵）")
        return
    doc = read(CONTAINER_LIFECYCLE_DOC)
    forms = set()
    for path in glob.glob(os.path.join(
            ROOT, "src/main/java/com/qiqi/li/living", "**", "*ContainerContext.java"), recursive=True):
        owner = os.path.splitext(os.path.basename(path))[0]
        if owner in ("ContainerContext", "TickableContainerContext"):
            continue
        forms.add(owner)
    missing = sorted(k for k in forms if k not in doc)
    if missing:
        for key in missing:
            failures.append(f"[容器形态] {key} 未登记到 container-data-lifecycle.md")
        print(f"15. 容器形态覆盖    : FAIL（{len(missing)} 类未登记）")
    else:
        print(f"15. 容器形态覆盖    : OK（{len(forms)} 类）")


# ---------------------------------------------------------------- 16. 日期字段禁入

# 行首（可带 "> " / * 强调前缀）的「最后更新」= 页眉日期字段；正文叙述里的提及不匹配。
DATE_FIELD_LINE = re.compile(r"^\s*(?:>\s*)?\*{0,2}\s*最后更新")
DATE_FIELD_ROOTS = ("tech", "system-design", "guides", "reference", "buffer")


def check_no_date_fields():
    """活跃层 + buffer 的 md 不得含「最后更新」页眉字段（2026-11-12 新增，D-doc-09）。

    防的是模仿回潮：字段不可复算、必漂（实测 power-tech 头写 09-08，git 实际 11-08），
    已按退出机制整体删除；但惯例靠模仿传播，零记忆 AI 会从 git 历史 / archive 的
    旧页眉照抄回来 —— 负向检查是唯一的棘轮。archive 豁免：冻结地层保留日期。
    """
    paths = [ENTRY]
    for sub in DATE_FIELD_ROOTS:
        paths.extend(glob.glob(os.path.join(ROOT, "docs", sub, "**", "*.md"), recursive=True))
    hits = []
    for p in sorted(set(paths)):
        for i, line in enumerate(read(p).splitlines(), 1):
            if DATE_FIELD_LINE.match(line):
                hits.append(f"{rel(p)}:{i}")
    if hits:
        failures.append("[日期字段] 「最后更新」已退出活跃层（D-doc-09），新鲜度查 git log —— 发现于: "
                        + ", ".join(hits))
        print(f"16. 日期字段禁入    : FAIL（{len(hits)} 处）")
    else:
        print("16. 日期字段禁入    : OK")


# ---------------------------------------------------------------- 17. 版本字段禁入

# 行首（可带 "> " / * 强调前缀）的「文档版本」= 页眉自编版本字段；正文叙述提及不匹配。
VERSION_FIELD_LINE = re.compile(r"^\s*(?:>\s*)?\*{0,2}\s*文档版本")


def check_no_version_fields():
    """活跃层 + buffer 的 md 不得含「文档版本」页眉字段（2026-11-12 新增，D-doc-10）。

    防的是模仿回潮：字段曾混装四种语义（文档自身版本 / 红电引擎修订指针 / 升格摘要 /
    纯装饰递增），不可复算、必漂，且与红电 vN 同形引歧义（redstone 页眉 v20 vs 正文引擎
    v19）。文档自身无版本；红电 vN = 红电系统.md 修订块条目索引（glossary「修订历史块」），
    锚点行用「修订基线」标签 ⇒ 规则零例外。
    """
    paths = [ENTRY]
    for sub in DATE_FIELD_ROOTS:
        paths.extend(glob.glob(os.path.join(ROOT, "docs", sub, "**", "*.md"), recursive=True))
    hits = []
    for p in sorted(set(paths)):
        for i, line in enumerate(read(p).splitlines(), 1):
            if VERSION_FIELD_LINE.match(line):
                hits.append(f"{rel(p)}:{i}")
    if hits:
        failures.append("[版本字段] 「文档版本」已退出活跃层（D-doc-10），引擎修订指针语义见 glossary「修订历史块」 —— 发现于: "
                        + ", ".join(hits))
        print(f"17. 版本字段禁入    : FAIL（{len(hits)} 处）")
    else:
        print("17. 版本字段禁入    : OK")


# ---------------------------------------------------------------- 18. config paths

CONFIG_LOADERS = {
    "src/main/java/com/qiqi/li/living/api/ActivationRuleConfig.java": "activation_rules.json",
    "src/main/java/com/qiqi/li/living/transfer/ContainerRuleConfig.java": "container_rules.json",
    "src/main/java/com/qiqi/li/living/interaction/InteractionRuleConfig.java": "interaction_rules.json",
    "src/main/java/com/qiqi/li/living/domain/water/FluidTransformTable.java": "fluid_transforms.json",
    "src/main/java/com/qiqi/li/living/container/LearnedLayouts.java": "learned_layouts.json",
}


def check_config_paths():
    """JSON 配置统一落在 config/living_item；文档路径与实际 init() 解析同源。

    曾出现 docs 写 config/living_item/interaction_rules.json、代码却读 config/ 根目录，
    玩家按文档放的文件被静默忽略（2026-12-06 审查）。
    """
    bad = []
    active_docs = "\n".join(read(p) for p in doc_files())
    for rel_path, filename in CONFIG_LOADERS.items():
        p = os.path.join(ROOT, rel_path)
        if not os.path.exists(p):
            bad.append(f"{rel_path}: 文件不存在")
            continue
        if not re.search(r'resolve\s*\(\s*"living_item"\s*\)', read(p)):
            bad.append(f"{rel_path}: init() 未解析 living_item 子目录")
        if re.search(r'config/(?!living_item/)' + re.escape(filename), active_docs):
            bad.append(f"活跃文档仍写 config/{filename}（应为 config/living_item/{filename}）")
        expected = "config/living_item/" + filename
        if expected not in active_docs:
            bad.append(f"活跃文档未提及 {expected}")
    if bad:
        failures.append("[配置路径] " + "; ".join(bad))
        print(f"18. 配置路径一致    : FAIL（{len(bad)} 处）")
    else:
        print("18. 配置路径一致    : OK")


# ---------------------------------------------------------------- 19. config translations

def check_config_translations():
    """ModConfigSpec 的每项 define / push 都要有 .translation，且键在中英文语言文件齐备。

    曾因 GameplayConfig 完全没写 .translation，配置界面直接显示 living_item.configuration.tnt
    一类原始键名（2026-12-06 截图发现）。
    """
    bad = []
    keys = set()
    for p in glob.glob(os.path.join(ROOT, "src", "main", "java", "**", "*.java"), recursive=True):
        src = read(p)
        if "ModConfigSpec.Builder" not in src:
            continue
        defines = len(re.findall(r'\.define(?:InRange)?\s*\(', src))
        pushes = len(re.findall(r'\.push\s*\(', src))
        translations = len(re.findall(r'\.translation\s*\(', src))
        if translations < defines + pushes:
            bad.append(f"{rel(p)}: {translations} 个 .translation < {defines} define + {pushes} push")
        keys.update(re.findall(r'\.translation\s*\(\s*"([^"]+)"\s*\)', src))

    langs = {}
    for name in ("zh_cn", "en_us"):
        path = os.path.join(ROOT, "src", "main", "resources", "assets", "living_item",
                            "lang", name + ".json")
        langs[name] = json.loads(read(path))
    for key in sorted(keys):
        for name, data in langs.items():
            if key not in data:
                bad.append(f"{name}.json 缺配置翻译键 {key}")
    if bad:
        failures.append("[配置翻译] " + "; ".join(bad))
        print(f"19. 配置翻译覆盖    : FAIL（{len(bad)} 处）")
    else:
        print(f"19. 配置翻译覆盖    : OK（{len(keys)} 键）")


# ---------------------------------------------------------------- 20. src -> doc refs

SRC_DOC_REF_RE = re.compile(r"docs/[A-Za-z0-9_\-./\u4e00-\u9fff]+\.md")


def check_src_doc_refs():
    """源码注释里的 docs/...md 路径必须存在，且不得引用未定案 buffer 稿。

    2026-12-21 清理时发现：buffer 设计稿归档 / 删除、想法草稿被清空后，
    Java 注释里 21 处死引用 + 20 处指向已清空草稿或未定案稿的引用长期悬空
    —— doc_check 原来只查「文档 → 源码」方向，查不到这批反向死指针。
    """
    bad = []
    for p in glob.glob(os.path.join(ROOT, "src", "**", "*.java"), recursive=True):
        src = read(p)
        for m in SRC_DOC_REF_RE.finditer(src):
            ref = m.group(0).replace("\\", "/")
            line = src.count("\n", 0, m.start()) + 1
            if ref.startswith("docs/buffer/"):
                bad.append(f"{rel(p)}:{line} 引用了未定案稿 {ref}")
            elif not os.path.exists(os.path.join(ROOT, ref)):
                bad.append(f"{rel(p)}:{line} 引用的文档不存在：{ref}")
    if bad:
        failures.append("[源码文档引用] " + "; ".join(bad))
        print(f"20. 源码文档引用    : FAIL（{len(bad)} 处）")
        for b in bad[:20]:
            print("     - " + b)
    else:
        print("20. 源码文档引用    : OK")


def main():
    print("=== 文档系统一致性检查（docs/README.md §7）===\n")
    check_paths()
    check_test_green()
    check_test_tree()
    check_entry_size()
    check_decisions()
    check_java_symbols()
    check_commands()
    check_method_refs()
    check_play_sections()
    check_buffer_staleness()
    check_buffer_index()
    check_shared_state_coverage()
    check_event_threading_coverage()
    check_container_form_coverage()
    check_no_date_fields()
    check_no_version_fields()
    check_config_paths()
    check_config_translations()
    check_src_doc_refs()

    print()
    for w in warnings:
        print("  WARN  " + w)
    for f in failures:
        print("  FAIL  " + f)
    if failures:
        print(f"\n✗ {len(failures)} 项失败（{len(warnings)} 项警告）")
        return 1
    print(f"\n✓ 全部通过（{len(warnings)} 项警告）")
    return 0


if __name__ == "__main__":
    # Windows 控制台默认 GBK —— 结论行里的 "✓" / "✗"（U+2713 / U+2717）
    # 不在 GBK 字符集内，print 会抛 UnicodeEncodeError。**即使 8 项全通过**，
    # 那句「全部通过」也打印不出来，只剩一个 traceback（失败分支的 ✗ 同样崩，
    # ⇒ 真 FAIL 时看到的是 traceback 而不是 FAIL 清单）。这里统一强制 UTF-8。
    # IDE / CI 把 stdout 换成非 TextIOWrapper 时静默跳过（这些环境通常已是 UTF-8）。
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except (AttributeError, ValueError, OSError):
        pass
    sys.exit(main())
