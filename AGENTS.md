# Living Item (活物品)

**Minecraft 1.21.1 + NeoForge 21.1.x**
*状态: Alpha 测试阶段；更早变更见 [changelog](docs/archive/changelog.md)*

---

## 硬约束（违反即返工）

1. **注释**只写「是什么 + 约束」；点名其它模组的唯一条件是**直接对接**它 —— 详见「注释铁律」。
2. **设计**新机制前先找对应物，答不出「现有抽象为什么不够」就退回 —— 详见「设计铁律」。
3. **Mixin**：`@Accessor` / `@Invoker` 方法名必须带 `living_item$` 前缀 + 显式指定成员；禁用 `@Redirect` / `@ModifyArg` / `@ModifyArgs` / `@Overwrite` —— 详见「Mixin 铁律」，判据 `check_mixins`。
4. **原版机制挡路**时先找官方入口（看到 getter 就想 setter，看到 container 就想事件），确认没有才用 AT / 反射并写明代价 —— 详见「排查铁律」。
5. **提交粒度：一轮一笔。** 可含多个相关主题，不拆碎；补一行、改名、顺手改注释跟着主改动走。
6. **结论前先验证**：涉及原版 / NeoForge / 第三方模组的行为，先读源码再下结论；读不到就说「没查到」，不要用「应该 / 通常」填空。查源码用 [tools/game_src.py](tools/game_src.py)（见「文档导航」）。
7. **文档与代码冲突时以代码为准**，顺手修文档 —— 文档可能写着上一个版本的现状，不能当结论依据。
8. **提交前六道门禁必须全绿**（见下）。

---

## 提交前必跑

```bash
python tools/check_layers.py          # 层纪律：R1 依赖方向 / R2 Mixin 位置 / R3 领域互依赖 / R4 注册入口
python tools/check_mixins.py          # Mixin：R1 living_item$ 前缀 / R2 显式成员 / R3 配置 ↔ 源文件
python tools/check_container_keys.py  # 容器键解析收敛（ContainerKeys 唯一入口）
python tools/check_stack_ops.py       # 槽位裸写棘轮：domain/function 的 setItem( 只减不增
python tools/check_icon_resources.py  # 图标声明入口与本地模型/parent/texture（不替代实际烘焙）
python tools/doc_check.py             # 文档一致性：路径 / 测试全绿快照 / 入口体量 / 生成名单区 …
```

**任一为红就不要提交。** `check_layers` 与 `check_stack_ops` 是**棘轮**（基线只允许收紧），其余是零容忍门禁，新引入的违规一定会被看见。

> 📝 **改完代码顺手记一行** [changelog](docs/archive/changelog.md) 顶部对应日期节（修 bug 也记；纯改名 / 格式 / 挪位置不记），体例见 [docs/README.md](docs/README.md) §4.0。
> ⚠️ **全量复核必须加 `--rerun`**：`FROM-CACHE` / `UP-TO-DATE` 是假绿。
> 💡 **自动防护**：`sh tools/setup-dev.sh` 装仓库内 `.githooks/pre-commit`（等价 `git config core.hooksPath .githooks`）。设了 hooksPath 后本地 `.git/hooks/pre-commit` 不再执行，两套不要同时维护。
> 🤖 **CI 跑同样检查** + `gen_test_summary.py` + 图标门禁夹具，且 `doc_check` 用 `DOC_CHECK_STRICT=1`（没快照直接红）。

**「测试全绿」的口径**：`doc_check` 第 2 项读 `tools/gen_test_summary.py` 记录的最近一次**全量**快照（failures / errors 恒 0）；快照另记源码/资源指纹，门禁比对不一致会提醒重跑（本地 WARNING，CI 严格 FAIL）。条数不进文档（每次加测试必漂，可从脚本输出或 `build/verification/full-test-summary.json` 读）。局部 `--tests` 不覆盖快照 ⇒ 改文档无需跑全量；**代码是否全绿由 CI 的 `./gradlew build` 兜底**。已知 `@Disabled` 为环境性（FML 单测不加载 item tags，已游戏内验证兜住），说明与回归入口见 [test-map.md](docs/reference/test-map.md)。

---

## 项目定位

**活物品 = 可携带的玩法载体**：任意玩法皆可活化成活物品，不按功能来源限定——方块功能（熔炉、漏斗）、物品自身行为（工具/武器记忆回放、活地图）、容器级结构/网络（活地狱门、红电、流体账本）、跨实体联动（活魂符/女仆背包）皆在其列。活物品在容器（箱子、背包等）内自动运行，状态通过 DataComponent 持久化、跟随物品跨容器迁移；超出单件物品的容器级玩法由容器级数据（`HasContainerData`）与组合结构机制承载。代表玩法：活箱子 / 活末影箱 / 活漏斗 / 活工具与武器（记忆 + 回放） / 活地图传送 / 活红电 / 活地狱门 / 活魂符与女仆背包联动 / 活耕地与活树苗。

**21 个功能子系统**见下方索引表（族内直链）；能力口径以各子系统文档 §0 为准。

### 架构骨架

```
服务端 tick (LivingItem.onServerTick)
  → ContainerChunkCache（容器位置缓存）→ ContainerLivingItemHandler（扫描 / 按功能分组）
  → LivingItemFunction.tick()（各功能类自管 DataComponent，无中间层）
  → 容器级数据 HasContainerData（全库 5 个实现者，按优先级）
      LivingFluid(0) · LivingWaterWheel(1) · LivingRedstone(2) · LivingWaxedCopper(3) · LivingPortal(4)
  → ContainerContext → TickContext（tick 级临时状态 + 脏槽位批量同步）→ SlotAccessor
```

> 容器级流体 / 红石数据以「维度 + containerKey」跨 tick 持久化，并维护「位置 → 缓存键」反向索引供 mixin 热路径 O(1) 查询。
> 📄 [基础设施](docs/system-design/living-item-infrastructure.md) · [数据模型](docs/system-design/data-model.md) · [框架重构总结](docs/archive/framework-refactoring.md)

---

## 子系统索引

> **下方全部子系统均已实现**（没列的就是没做）。族内每项直链其文档；**读子系统先读它 tech 文档最前面的「§0 玩法定义」**
> —— 它是功能需求的来源与行为对错的判据（规约见 [docs/README.md](docs/README.md)）。
> 📏 四份大文档先看开头再决定深读：活地图 107K · 活工具 73K · 活漏斗 68K · 活红石 65K；其余 tech 多在 10–30K。

| 族 | 子系统（点击直达文档） |
|----|----------------------|
| **活物品功能（22）** | [活TNT](docs/tech/living-tnt-tech.md) · [活流体](docs/tech/living-fluid-tech.md) · [活熔炉](docs/tech/living-furnace-tech.md) · [活酿造台](docs/tech/living-brewing-stand-tech.md) · [活漏斗](docs/tech/living-hopper-tech.md) · [活箱子](docs/tech/living-chest-tech.md) · [活末影箱](docs/tech/living-ender-chest-tech.md) · [活水车](docs/tech/living-water-wheel-tech.md) · [活地图传送](docs/tech/living-map-ender-pearl-tech.md) · [活耕地](docs/tech/living-farmland-tech.md) · [活树苗](docs/tech/living-sapling-tech.md) · [活工具](docs/tech/living-tool-tech.md) · [活武器](docs/tech/living-weapon-tech.md) · [活红石](docs/tech/living-redstone-tech.md)（信号层含 [活铜](docs/tech/living-copper-tech.md)） · [活涂蜡铜块（红电发电）](docs/tech/living-power-tech.md) · [活打火石](docs/tech/living-flint-and-steel-tech.md) · [活信标](docs/tech/living-beacon-tech.md) · [活背包](docs/tech/living-backpack-tech.md) · [活海绵](docs/tech/living-sponge-tech.md) · [活活塞](docs/tech/living-piston-tech.md) · [活甘蔗 / 活仙人掌](docs/tech/living-stalk-crop-tech.md) · [活魂符 / 女仆背包联动](docs/tech/living-maid-tech.md) |
| **组合结构玩法（1）** | [活地狱门](docs/tech/living-nether-portal-tech.md)（活黑曜石围闭 + 门面传送） |
| **容器基础设施（6）** | [容器七问总览](docs/system-design/container-overview.md) · [基础设施](docs/system-design/living-item-infrastructure.md) · [多方块容器身份解析](docs/system-design/container-identity.md) · [容器边界口径](docs/system-design/container-boundary.md) · [数据模型](docs/system-design/data-model.md) · [超大堆叠审计](docs/system-design/oversized-stack-audit.md) |
| **红电 · 电力（2）** | [红电架构演进](docs/buffer/redstone-evolution-roadmap.md) · [红电不变量测试](docs/system-design/power-invariants.md) |
| **跨域机制（3）** | [GUI交互](docs/system-design/gui-interaction-system.md) · [图标系统](docs/system-design/icon-system.md) · [Tooltip 系统](docs/system-design/tooltip-system.md) |
| **工程实践** | [单元测试](docs/guides/unit-testing.md) · [活物品设计模板](docs/guides/living-item-design-template.md) · [槽位操作选型](docs/guides/slot-ops.md) · [日志约定](docs/guides/logging.md) · **配置字段**：[活化规则](docs/guides/activation-rules.md) / [交互规则](docs/guides/interaction-rules.md) / [容器兼容](docs/guides/container-compatibility.md) · [分层口径与检查工具](docs/system-design/living-item-infrastructure.md#12-基础设施分层)（历史诊断见 archive/architecture-layering-plan.md） |

---

## 代码在哪

> 人工文件树快照已删除（清单必然漂移）。**找类 / 估爆炸半径用 `python tools/gen_code_map.py --query <类名>`，找文件用 `find src/main -name "*.java"`。**

- `living/api` 公开接口 + 管理器 · `living/container` 容器抽象（跨活物品共享） · `living/domain/<领域>` 每个活物品内聚 · `living/compat` 第三方兼容（均软依赖） · `living/mixin` 服务端 Mixin
- `client` 客户端（图标 / 渲染 / 输入 / Mixin） · `network` 网络包 · `logging` 日志入口 · `tools` 门禁与生成脚本

---

## 铁律详解

### 排查铁律：原版机制挡路时

**按顺序**做，别跳步：

1. **先找官方配置入口。** 该机制通常留了口子 —— 看到 getter / container / 事件名，就顺着追它的 setter 与调用方。
2. **确认没有，才考虑改字段 / 反射 / Access Transformer** —— 并在注释里写明**代价**（如「生产环境会因混淆失效」）。

> ⚠️ 跳步的代价：野路子会在 MC / NeoForge 改内部实现时**静默失效**，且往往波及本不该波及的场景。
> 📌 判据：**看到 getter 就该想到有 setter，看到 container 就该想到有事件入口。**
> 依据（2026-09-24 无敌帧事故）见 [agents-rationale §1](docs/archive/agents-rationale.md)。

### Mixin 铁律：方法名前缀与排他注入器

`@Accessor` / `@Invoker` 会在**目标类上生成合成方法，名字取自接口里的方法名**。通用名（`getTarget` 等）只要被别的模组也用了，同一目标类加载时就触发 `Incompatible @Accessor` ⇒ `MixinApplyError` ⇒ 客户端崩溃 —— **单人环境测不出**。

📌 **硬性规则**：所有 `@Accessor` / `@Invoker` 方法名一律 `living_item$` 前缀，**且必须显式指定目标成员**（`@Accessor("字段名")` / `@Invoker("方法名")`）。冲突判定以「在目标类上生成的方法名」为键，与接口名 / 包名无关。

🚫 **禁用排他注入器**（2026-11-14）：`@Redirect` / `@ModifyArg` / `@ModifyArgs` / `@Overwrite` 对注入点独占，第三方在同一点注入即加载期崩溃。一律用可叠加的 `@WrapOperation` / `@ModifyExpressionValue`；`@Inject` 本就可叠加。

> `@Shadow` 相反：必须与目标成员**同名**、不能加前缀（加了会解析不到），且不生成新成员、无碰撞风险。
> 来历与两次事故（裸 `@Accessor` 启动 FATAL、通用名撞名）见 [agents-rationale §2](docs/archive/agents-rationale.md)。
> 判据可复算：`python tools/check_mixins.py`（R1–R5，违例退出码 1）。

### 设计铁律：新增机制前先找对应物

**顺序不可倒置：先定作用对象和行为，再找对应抽象；现有接口不能反向定义玩法。** 设计前填 [设计模板](docs/guides/living-item-design-template.md) 的「玩法原点」五问。

方案里每出现一层**新机制**（扫描器 / 生命周期 / 新挂点 / 新键形），必须能回答「**现有抽象为什么不够**」。答不上来就退回上一步 —— 症状驱动 + 增量补丁会系统性地把人带离核心抽象（2026-10-22 实证：活背包绕了三轮 viewer / 框架扫描才回到 `LivingItemFunction`）。

**点醒句**：冒出新机制 ⇒「现有架构里有对应物吗？」· 连续补丁 ⇒「回到原点，本来应该是什么？」· 在治症状 ⇒「这是症状还是病？」· 层数在涨 ⇒「能不能用现有抽象表达？」。安全词：**原点**。

### 注释铁律：只写「是什么 + 约束」

注释只写两件事：**这是什么**、**改动它有什么约束**。不写推导过程与背景论证。

**点名其它模组的唯一条件**：这段代码**直接对接**它（联动模块、调它的 API、替身类与守卫测试）。拿它**举例 / 对照 / 论证** ⇒ 泛化成「第三方模组」「某模组」「其它模组的同类实现」。

📌 正例：`// ⚠️ 必须带容量：同一 BE 类型可有多档容量且列数不同`
　反例：`// ⚠️ 必须带容量：某模组 27/45 是 9 列`（点名只为举例）

**用词朴素**：不造术语（「实测矩阵」→「实测记录」）；文档写给下一个零记忆读者，不是写给当时的自己。

---

## 文档导航

> grep 找机制时排除 `docs/archive`。

**冷启动默认路径**：本文件 → [glossary.md](docs/glossary.md)（术语表，先扫这一页）→ 目标子系统 `docs/tech/living-*-tech.md` §0 建立心智模型。要改文档先读 [docs/README.md](docs/README.md) §1。旧决策索引已归档 `docs/archive/decisions.md`，仅在查「当时为什么这么定」时 grep，不作为改代码前置。

⚠️ **别沿路径硬推**：任务跨多个子系统、要改玩法规则、文档与代码看着不一致、或需要知道「为什么否决过某方案」时，改走上方「子系统索引」/ `docs/README.md` §3.1。信息不足就停下来查证，不要继续推断。

文档按**层**组织（契约 / 实现 / 指南 / 参考 / 归档）—— 分层定义、体量约束与维护规约见 [docs/README.md](docs/README.md)。

| 想做的事 | 读它 |
|---|---|
| **看不懂某个名词** | [glossary.md](docs/glossary.md)（术语表） |
| **查原版 / NeoForge / 第三方源码** | `python tools/game_src.py java <类路径>` / `tag <id>` / `model <ns:block/x>` / `asset <assets 路径>` / `list`；第三方源码若本机有 `libs/src/`（可选、被 gitignore）直接搜 |
| 找某个源文件 / 估改动爆炸半径 | `python tools/gen_code_map.py --query <类名>` 或 `find src/main -name "*.java"`；说明见 [code-map.md](docs/guides/code-map.md) |
| 改文档 / 归档 / 校验 | [docs/README.md](docs/README.md) + `python tools/doc_check.py` |
| **设计新活物品 / 写设计稿** | [living-item-design-template.md](docs/guides/living-item-design-template.md)（最小集 3 项 + 按需检查表） |
| **写槽位数量操作 / 更新槽内组件** | [slot-ops.md](docs/guides/slot-ops.md)；契约见 [api-contract §1.7/§1.8](docs/system-design/api-contract.md) |
| 写测试 / 跑全量 / mock `Level` | [unit-testing.md](docs/guides/unit-testing.md) |
| **查某子系统的待定计划 / 还欠什么** | [TODO.md](docs/TODO.md)（全项目唯一需求池） |
| **改容器层 / 排查容器 bug** | [container-overview.md](docs/system-design/container-overview.md)（七问：先定位属于哪一问） |
| **性能卡顿 / 日志采样排查** | [performance-triage.md](docs/guides/performance-triage.md)（采集包 → 报告分诊 → 结论归档）；日志写作约定见 [logging.md](docs/guides/logging.md) |
| **给第三方写扩展 / 查对外契约** | [api-contract.md](docs/system-design/api-contract.md) |
| **查全项目通用纪律**（违反即 bug） | [living-item-invariants.md](docs/system-design/living-item-invariants.md) |
| 红电系统总体设计 | [红电系统.md](docs/system-design/红电系统.md) |
| 查历史变更 | [changelog.md](docs/archive/changelog.md)（按日期倒序） |
| 查原版边界事实（区块加载 / BE 时序） | [chunk-pipeline-timeline.md](docs/reference/chunk-pipeline-timeline.md) |
| **未定案的草稿**（设计稿 / 计划 / 路线图） | `docs/buffer/`（中间层，别当现状读） |
| 查表 / 快照 / 外部资料 | `docs/reference/` |

层入口：[archive/README.md](docs/archive/README.md)（按用途分组） · [buffer/README.md](docs/buffer/README.md)（状态索引）。
