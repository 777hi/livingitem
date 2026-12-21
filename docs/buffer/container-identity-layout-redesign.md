# 容器身份与布局 · 单一来源专题

> 状态：设计稿（未定案）—— 主方案（容器身份 / 布局解析收口）在 §1~§8 待拍板；附录 A 是已落地机制（服务端菜单自省 / 实体容器 / 列数来源）的查证底稿，不是现状。
>
> 读法：§1~§8 写方案取舍、前提核实与验证判据（原 `container-identity-layout-redesign.md`）；
> 附录 A 保留不可从代码重推的查证、翻案与否决留痕（原 `container-menu-introspection-topic.md`，机制已全部落地）。
> **机制现状一律以稳定层为准**：[container-identity.md](../system-design/container-identity.md) ·
> [container-overview.md](../system-design/container-overview.md) ·
> [living-item-infrastructure.md](../system-design/living-item-infrastructure.md) ·
> 契约正文 [container-boundary.md](../system-design/container-boundary.md)（I-C1~I-C11）。

## 1. 要解决的三类结构问题

从 2026-12-21 精妙存储双箱 12/9 列分叉排查反推，结构弱点有三处（事故直接根因「占列升级时列宽变 null」已修掉，不在本文范围）：

1. **同一容器的身份有两处推导，靠人肉镜像。**
   tick 侧 `ContainerLivingItemHandler.resolveContextAt`（位置 → 能力面 handler → `DoubleChestPositions.find` 规范化 → `SimpleContainerContext`）
   与菜单侧 `ContainerContexts.resolve(player, slot)`（槽 → 各结构分支 → `MenuSlotOwners` → 自建 `beContext`）
   各自组装上下文，注释写着「镜像 / 同源同键」。菜单侧漏一条分支或给错位置集，容器键、槽数、布局就与 tick 侧不同——
   实例：双箱菜单的非存储槽（升级槽）走 `menuPosition(menu)` 回落主半单格位置，得到 `chest_<主半>` 键；tick 侧与存储槽都是 `chest_<LEFT>_<RIGHT>` 键（同一个合并 handler 两个键）。
2. **布局算不出时仍然会「猜」，且猜值和实测值同权。**
   `ContainerLayout` 只有 `(columns, source)`，`columns < 1` 直接抛异常，没有未知态；
   `ItemFormContainers.columnsOfBlockEntity` 返回 `int`，`0` 同时表「不是我的」与「认领但算不出」；
   认不出就掉 `ContainerCompatibilityConfig.resolveColumns(slotCount)` 的通用启发式（候选序 `{9,10,12,13,…}`，162、108 都先中 9），
   下游消费点把它当 LIVE 一样当除数用。`ContainerLayout.Source` 目前只用于展示（inspect / monitor）与 `previous` 复用比较，没有行为分支按它区分。
3. **槽段序与位置序没有进类型。**
   合并 handler 的槽段序是 `[主半(RIGHT) 0..N−1, 副半(LEFT) N..2N−1]`（原版 `DoubleBlockCombiner` / `CompoundContainer` 与 SS `moveStacksToMain` 一致）；
   而 `DoubleChestPositions.find` 返回的位置列表规范序是 `[LEFT, RIGHT]`。两边都只是 `List<BlockPos>`。
   按下标当半区用的两处已反：`CrossContainerTransfer.getBasePosCandidates`（`hostSlot / perBlock` 取列表下标）、
   `BeaconFunction.beamPos`（`lidPositions.get(slot * 2 / size)`）——前者因候选全试仅影响优先级，后者纯视觉偏半格。

## 2. 前提（已核实的现状）

| 前提 | 核实结论 |
|---|---|
| SS GUI 槽位排布 | `StorageScreenBase.updateStorageSlotsPositions` 按槽号顺序铺 `getSlotsOnLine()` 宽的行主序；过滤只看 `stackFilter.test(物品)`（无搜索时恒 true）。不可访问槽**原位保留**（换背景 + `mayPlace` / `mayPickup` false），只有搜索框过滤才临时压缩显示（纯客户端）。⇒ 均匀网格按槽号行主序对 SS 成立，**不需要**因不可访问槽拒绝 LIVE。 |
| 非均匀布局是否存在 | `IInventoryLayoutContributor`、`IInventorySlotBlocker` 在本快照均无实现；不可访问槽的现实来源是 part 覆写（`CompressionInventoryPart`、`InfinityInventoryPart`）；`fixed:` 部件（no-sort / memory 固定槽、不可访问槽）固定在原槽位。⇒ 现状没有非均匀布局。 |
| 列宽的两条推导入口 | tick 侧 `columnsOfBlockEntity` → 适配器 `grid()`；菜单侧 `resolve(menu, slot)` / `host(menu)`。两边最终都查同一个 `ContainerLayoutResolver`，分叉发生在「认容器层」。 |
| 消费点算术 | `ContainerContext.resolveNeighbor` / `fillNeighbors` 等直接以 `columns` 为除数（`slot % width`、`slot / width`）——所以「无布局」不能简单返回 0。 |
| 两套槽序 | 原版与 SS 合并 handler 都是主半在前；`DoubleChestPositions.find` / `DoubleChestResolvers.findHalves` 规范化 LEFT 在前。 |

## 3. 方案

### 3.1 单一工厂：`resolve(level, Anchor)`，菜单侧只做翻译

**现有抽象为什么不够**：`ContainerContext` 只是结果，没有唯一入口；两个工厂各自 `new SimpleContainerContext`，身份规则维护在两边。

- `Anchor`：世界位置集合（多方块 = 全部部件位置）；玩家背包 / 实体 / 物品形态作为显式其它 Anchor 形态。
- 唯一工厂 `resolve(level, Anchor)`：由形状解析口（`DoubleChestResolvers` 等）得 `MultiblockShape`；在形状规定的规范位置经 `Capabilities.ItemHandler.BLOCK` 取 handler；由部件 BE 查布局提供者；产出的上下文同时携带位置集合与 handler。
- **约束**：handler 只能从 Anchor 的规范位置取，`positions` 与 `handler` 绑定 ⇒「162 槽 handler 配 1 个位置」这种错配结构上造不出来。
- 菜单侧 `ContainerContexts.resolve(player, slot)` 降级为「Slot → Anchor」翻译器（原有结构快路径 + `MenuSlotOwners` 注册解析器），不再自己组装上下文。精妙适配器的 `resolve(menu, slot)` 对归属于它的任何槽返回完整半集或空（不能只给宿主一格）。
- tick 侧 `resolveContextAt` 的现有语义就是该工厂的模板。菜单侧为什么能用槽位做翻译、为什么服务端自己是权威来源：见附录 A.3。

### 3.2 布局带未知态

- `LayoutResult = Known(Grid, Source) | Unknown(reason)` 取代 `ContainerLayout(int, Source)`。
- 提供者（LIVE）返回 `Known` 或 `Unknown`；规则表 / 学习表 / 内置表同理。
- **删掉通用 `resolveColumns(slotCount)` 兜底**；按槽数猜只能作为某容器家族显式写进规则表（`container_rules.json`），不是全球默认。
- 消费侧：算行/列的功能声明 `requiresGrid()`（跨容器方向、信标列扫描、流体账本等），`Unknown` 上直接跳过；只按槽号顺序工作的功能照跑。
- `Source` 保留展示 / 置信度用途，不进入行为分支（现状如此，写进契约）。

### 3.3 值类型

- **`Grid(columns, rows, size)`**：`cellOf(slot)` / `slotAt(row, col)` / `neighbor(slot, direction)` / `columnOf(slot)`。全仓 `slot % width`、`slot / width` 消费点改调它。
- **`MultiblockShape`**：同时装两套顺序——`parts()` 世界规范序（双箱 `[LEFT, RIGHT]`）、`slotSpans()` handler 槽段序（`[主(RIGHT) 0..N−1, 副(LEFT) N..2N−1]`）；对外只给 `partOfSlot(slot)`。`getBasePosCandidates`、`BeaconFunction.beamPos` 改问它。

### 3.4 守卫

「菜单侧上下文 == 世界侧 `resolveContextAt` 上下文」从注释约定变成可测属性：

- 对每个注册的槽解析器 / 适配器，用替身造单箱 / 双箱 / 占列 / 打包态 / 悬空副箱；
- 从菜单槽问一遍、从方块位置问一遍，断言 `containerKey / getSize / getLayout / positions` 完全相等。

## 4. 否决与不做

| 不做什么 | 理由 |
|---|---|
| 另起一套容器身份新框架 | 现有 `resolveContextAt`、适配器注册口、`ContainerLayoutResolver` 链方向都对——只是收权 + 三个值类型，不加新机制。 |
| 换成任意布局引擎 | SS GUI 仍按槽号行主序、不可访问槽原位保留、`fixed:` 部件不挪位；`IInventoryLayoutContributor` 本快照无实现。等出现多格部件贡献者再议。 |
| 用 `isSlotAccessible` 拦 LIVE | 已证伪：不可访问槽不挪位，行主序仍成立；拦了反而把压缩 / 无限升级的合法 SS 容器误判为无布局。 |
| 一开始就改 `getWidth()` 签名 | `Unknown` 签名变更触及全部宽度消费点，是唯一大工程；先用 `hasGrid()` 门禁顶住再分批迁移。 |

## 5. 分期（代价从小到大）

各期的具体改动面与量级见 §6。

1. **命名 + 收口**：`MultiblockShape` / `Grid` 纯结构，顺手修两处半区反了的下标用法（`getBasePosCandidates`、`beamPos`）。
2. **单一工厂 + 守卫测试**：菜单侧改走统一入口；加「菜单 ⇔ tick 一致」守卫测试。
3. **未知态**：先 `hasGrid()` 门禁 → 逐批改签名 → 删 `resolveColumns` 通用兜底。

## 6. 改动面（量级参考，2026-12-21 扫描）

> 数字是扫描当天 `src/main/java`、`src/test/java` 的快照，实施前重扫（按文中类名 / 方法名 grep 即可复算）；这里只记量级与集中位置，不列文件清单。

| 期 | 面 | 量级 | 集中位置 |
|---|---|---|---|
| 1 | `getWidth()` 直接消费 | 52 处 / 33 文件 | container 12 · water 7 · beacon 6 · piston 6 · portal 6 · hopper 3 · client 3 · 其余 9 个功能各 1 |
| 1 | `resolveNeighbor` / `getNeighbors` / `fillNeighbors` | 56 处 / 15 文件 | `RedstonePropagation` 20 · `ContainerContext` 本体 8 · `ContainerRedstoneData` 5 · `ContainerFluidData` 4 · `LivingFarmlandFunction` 3 · `PortalStructure` 3 · `LivingStalkFunction` 3 · piston 4 · 其它 6 |
| 1 | 双箱 / 多方块位置列表 | `DoubleChestPositions.find` 11 调用点；`getAssociatedBlockPositions()` 19 处 / 14 文件 | 真正改逻辑的只有 `getBasePosCandidates`、`BeaconFunction.beamPos` 2 处 + `DoubleChestPositions` / `DoubleChestResolvers` 引出 `MultiblockShape`；其余只把位置列表当即合集合 |
| 2 | 菜单侧入口 | `ContainerContexts.resolve(player, slot)` 16 处 / 12 文件 | `MenuActionAccess` 3 · `PortalInteractHandlers` 2 · `PortalServerSync` 2 · 其余 9 个调用方各 1；**调用方签名不变**，改的是 `ContainerContexts` 内部 5 条结构分支 + `beContext` / `compoundContext` |
| 2 | 上下文装配点 | `resolveContextAt` 10 处 / 8 文件；`SimpleContainerContext` 直接构造 17 处 / 5 文件 | `ContainerLivingItemHandler` 本体 2 处（玩家背包 / 位置）；外部装配点 4 个（`ContainerContexts` 2、`PortalDataMigration` 2、`ContainerEnergyStorage` 2）逐个判定是否走工厂 |
| 2 | 注册口与形态 | `MenuSlotOwners` 27 处引用；注册 7 处；`ItemFormContainers.Source` 实现 2 个 | `SophisticatedRegistration` 6、`ModAvaritia` 1；精妙背包 / 精妙存储各 1；具体 `*ContainerContext` 6 个（Simple / EnderChest / Entity / ItemEntity / ItemForm / Maid）决定 Anchor 覆盖形态 |
| 3 | 布局类型与读取 | `getLayout()` / `ContainerLayout` 42 处 / 12 文件 | `ContainerLayoutResolver` 11 · `BuiltInContainerLayouts` 10 · 命令 inspect 3 · `ItemEntityContainerContext` 3 · `SimpleContainerContext` 3 · `ContainerMenuInfoPacket` 3 · `ContainerInfoTooltip` 2 · `SlotInfoProvider` 2 等 |
| 3 | 宽度消费全部 | 同第 1 期 52 处 / 33 文件 + 依赖 width 非零的 56 处 / 15 文件 | 签名改造面；先用 `hasGrid()`（只动 `ContainerContext` 一处）门禁顶住，按功能入口逐个加保护 |
| 3 | 布局来源 | 2 个 `ItemFormContainers.Source` 实现；`ContainerCompatibilityConfig.resolveColumns` 4 处；`ContainerLayoutResolver.resolve` 仅 2 个调用点 | `SimpleContainerContext:225`、`ItemEntityContainerContext:91` |

**测试面**：`SimpleContainerContext(` 193 处 / 36 文件（夹具构造，最重）· `ContainerLayout` 103 处 / 11 文件 · `ContainerContexts.resolve(` 53 处 / 12 文件 · `getWidth()` 37 处 / 14 文件 · 双箱解析 3 处 / 1 文件；布局相关测试类 10 个左右（`ContainerLayoutResolverTest`、`SimpleContainerContextTest`、`ContainerContextsTest`、`DoubleChestResolversTest`、`ItemFormContainerContextTest`、`LearnedLayoutsTest`、`ContainerLayoutLearnerTest` 等）。

**按触达点排序**：第 3 期 > 第 1 期 > 第 2 期。真正改行为的核心点很少——2 处半区下标、`ContainerContexts` 装配收口、2 个布局 Source 实现；其余多数是裸 `slot % width` / `List<BlockPos>` → 值类型调用的机械迁移。

## 7. 判据（规则 → 验证入口）

| 规则 | 验证入口 |
|---|---|
| 同一容器，菜单侧与 tick 侧给出相同 key / size / layout / positions（单箱、双箱、占列、打包态、悬空副箱） | 新增守卫测试，复用 `SophisticatedStorageAdapterTest`、`SophisticatedChestResolverTest` 的替身夹具 |
| 槽段序与位置序由类型区分；双箱槽 0 属主半（RIGHT） | `MultiblockShape.partOfSlot` 单测；`CrossContainerTransfer` 面候选排序测试（`getBasePosCandidates` 已包级可见） |
| 布局未知不被当成 9 列猜 | `LayoutResult.Unknown` + `requiresGrid()` 跳过测试 |
| 现有交互不回退 | `SophisticatedStorageAdapterTest`、`GuiInteractionDispatchTest` 全绿 |

## 8. 未决问题（待拍板）

1. `Unknown` 状态下「要求网格」的功能口径与名单：哪些功能必须停、哪些照跑。
2. 通用 HEURISTIC 是彻底删，还是缩为逐容器家族规则（默认关闭）。现状对照见附录 A.4（启发式对原版四类实体容器全对，列数学习已落地）。
3. tick 侧是否同口径看 inventory part（`hasPlainInventory`：压缩 / 无限分区时菜单动作鉴权拒答、tick 侧仍 LIVE，两条路径宽松度不一致）。
4. Anchor 形态边界：位置集合之外的实体 / 玩家 / 物品形态是同一接口还是保留各自上下文类。
5. 本轮做到哪一期（是否先做第 1、2 期）。

---

## 附录 A：服务端菜单自省与实体容器（已落地 · 查证底稿）

> ⚠️ 本附录机制**已全部落地**：实体容器 2026-10-21 端到端实施并真机验证（A.4 / A.6 / A.8）；
> 列数自动学习 2026-10-25 以「容器布局自动学 Tier 1.5」落地（`ContainerLayoutLearner`；
> 现状见 [基础设施 §6](../system-design/living-item-infrastructure.md)）。原稿旧记的「列数探测仍延后 ⇒ 唯一未落地项」
> **已不成立**。本附录留在 buffer 的原因只剩：**A.2 位置广播证伪 / A.3 服务端菜单论证 / A.6 viewer 翻案 /
> A.8 明确不做 / A.10 风险** 这些不可重推的查证与否决留痕。
> **现状以稳定层为准**，不要把本附录当实施清单或现状读；契约正文见
> [container-boundary.md](../system-design/container-boundary.md)（I-C1~I-C11）。

### A.1 为什么立文（两个悬而未决的问题）

新容器的列数只能靠人录：依赖几何的 8 个活物品域（熔炉 / 漏斗 / 酿造 / 信标 / 耕地 / 红石 / 蜡镀铜电力 / 流体）的兼容性完全押在 `container_rules.json` 的列数覆盖上。未收录的容器靠启发式猜，猜错时这 8 个域一起失效——**症状分裂**：熔炉「不烧」（可见）、漏斗「搬错格子但仍在搬」（隐形）。

实体容器从未进门：箱子船 / 箱子矿车 / 漏斗矿车 / 驴骡带箱，四类都有 `ItemHandler.ENTITY`（NeoForge `CapabilityHooks` 显式注册前三类，`AbstractHorse` 靠 fallback），但扫描器只有「区块 BE」一条路 ⇒ 完全不 tick。`ContainerKeys` 里预留的 `container_<dim>_x_y_z` 一天没用过。

共用的缺口：两个问题都指向同一件事——**服务端没有从「玩家菜单」这条路获取容器信息。**

### A.2 位置广播证伪：不存在需求，B① 关闭（2026-10-21）

用户直觉是「移动容器的位置相关视觉要跟着实体走 ⇒ 需要位置广播（每 tick / 每 N tick 发给附近客户端）」。查证后**唯一候选需求就消失了**：

- 唯一候选是**活信标光束**（唯一按世界位置渲染、GUI 无关的视觉）。
- 但信标宿主判据是 `isLiddedChest(...)`，而 `LidBlockEntity` 的实现**只有三个、全是方块实体**（`ChestBlockEntity` / `EnderChestBlockEntity`）——船、矿车、驴、骡一个都不是。
- ⇒ **实体容器里的活信标压根不开光** ⇒ 没有「光束要跟着船走」。

枚举全部位置相关视觉后的结论：信标光束（不开光）/ 活流体 GUI 轨（关箱即失，不需广播）/ 图标与 tooltip（viewer 匹配**每次实时解**，已是最新）⇒ **无一需要广播**。

> 顺带的认知收获（用户自省「当时把信标限定在有盖容器是偷懒」）：`LidBlockEntity` 这个判据
> **不是顺手，是选对了**——它其实是「**容器有世界存在感**」的代理指标：有盖箱子在 GUI 之外
> 你看得见盖子开合，实体容器关箱后 GUI 外什么都看不见，没有需要锚定的世界存在。
> 若判据当年写成「任何 27 格容器」，今天才真的要还一笔广播债。
> ⇒ **先问「这条限制为什么存在」，再问「它挡住了什么」**——前者问出意义，后者证明是资产。

### A.3 关键事实（查证过，含两次纠错）

> ⚠️ 本节是全文的地基。**它推翻过两个想当然的判断**，所以把证据列全。

#### A.3.1 服务端**有**槽位坐标 —— 不是「只有客户端知道」

- `Slot` 带 `public final int x; public final int y;`（`world/inventory/Slot.java:15-16`）
- `addSlot(new Slot(container, k + j * 9, 8 + k * 18, 18 + j * 18))` 是**双端都会跑的构造逻辑**（`ChestMenu` 等菜单类），x/y 在 `addSlot` 时写进 `Slot` 对象
- ⇒ 每个打开容器的玩家，服务端的 `player.containerMenu.slots` 里就带着完整布局

**纠错记录**：设计过程中两次断言「列数是客户端属性，服务端看不到」，并提出「客户端探测 + 上报」方案。**前提是错的**——我们只是从没读过服务端的菜单对象。

#### A.3.2 两端坐标天然一致 ⇒ 不需要同步、不需要信任

客户端 `handleOpenScreen` 也用**同一套 `addSlot` 代码**构造自己的菜单副本。

> 坐标不走网络，因为两端各自算、算的是同一套逻辑。

所以服务端读**自己的**那份即可，**完全不必问客户端**——「客户端不可信」这个约束从根上消失。这正是它优于「客户端上报」的全部理由。

#### A.3.3 已有两个「会动的实体容器」先例

```
① getPlayerList()  → player.getInventory()   键 = player_<uuid>
③ level.getAllEntities() → ItemEntity …      键 = item_entity_<uuid>
```

⇒ 实体容器的键形答案是 **`entity_<uuid>`**，不是预留的 `container_<dim>_x_y_z`（位置键，会随移动漂移）。
`ContainerKeys` 的 javadoc 明写「新增键形 ⇒ 只改本类」，加前缀即可。

#### A.3.4 「能力面存在 ≠ 该当容器」

NeoForge 的 fallback 给**所有** `LivingEntity` 注册 `ItemHandler.ENTITY`（主手 + 副手 + 盔甲）。
所以扫实体必须按**实体类型白名单**，否则僵尸盔甲槽也成容器。
这与 I-C1「只认能力面」构成张力：**能力面是必要条件，不是充分条件。**

### A.4 列数来源：启发式对照与缓存优先级

> 当时（2026-10-21）查证 `resolveColumns` 的候选宽度顺序 `{9,10,12,13,8,7,6,11,5,4,3,2,1}` 让四类实体容器**全部命中**：

| 容器 | 槽数 | 启发式 | 事实 |
|---|---|---|---|
| 箱子船 / 箱子矿车 | 27 | **9** ✓ | 原版 `ChestMenu.threeRows` = 9 列 |
| 漏斗矿车 | 5 | **5** ✓ | 原版一排 5 个 |
| 驴 / 骡带箱 | 15 | **5** ✓ | 原版 `AbstractHorse#getInventoryColumns()` = 5 |

⇒ 当时 §2.1 的列数缓存**降级为纯优化**（改善「未登记新模组容器」），不再是实体容器的前置；按 A.9 新排序**延后实施**。

**缓存优先级（当时讨论稿）**：

```
① 服务端菜单探测缓存（玩家开过这个容器）
② container_rules.json 规则表（显式数据）
③ Tier 2 原版类型表（ChestBlockEntity → 9 …）
④ Tier 3 加权启发式
```

缓存键：`(方块实体类型 id, 容器大小)` → `columns`。

> **为什么规则表仍在探测之前/之后要讨论**：规则表是权威数据（玩家可校准），探测是自动学习。倾向 **规则表优先、探测补空**（探测只填规则表没覆盖的），理由是规则表可被玩家**主动纠正**，而探测对不规则布局可能学错且无人发现。

⚠️ **后续现状**：列数自动学习已于 2026-10-25 以 Tier 1.5 落地（`ContainerLayoutLearner`）；现行来源优先级与生效顺序见 [基础设施 §6](../system-design/living-item-infrastructure.md)。本节只保留当时的对照数据与「规则表 vs 探测」取舍讨论。

### A.5 实体容器方案（2026-10-21 实施）

| 维度 | 设计 |
|---|---|
| 白名单 | `CHEST_BOAT` / `CHEST_MINECART` / `HOPPER_MINECART` / **`AbstractHorse`**（按 `hasChest()` 判 15 格） |
| 键形 | `entity_<uuid>`（照 `item_entity_<uuid>`） |
| 容器级数据 | 挂**实体附件**（照玩家的 `CONTAINER_FLUID_DATA_PLAYER` 思路；NeoForge 支持实体 attachment） |
| 列数 | 27→9、5→5、15→5 启发式已对；`AbstractHorse.getInventoryColumns()` 是**原版权威 API**，应优先用它 |
| 跨形态 | 按 I-C9 **不迁移**（船/矿车/驴破坏后内容不跟物品走） |
| viewer 匹配 | 见 A.6 |

### A.6 viewer 匹配翻案：实体容器天然正确（2026-10-21 查证）

原稿（10-21 晨）判断「菜单不存实体位置 ⇒ viewer 三级全断 ⇒ 只能降级」。**查证后翻案：实体容器反而是位置口径的最佳展示。**

**事实链**：

**① 船/矿车的菜单槽 container 就是实体本身。**

```java
// ChestBoat.createMenu —— this 即船（ContainerEntity extends Container）
return ChestMenu.threeRows(containerId, playerInventory, this);
// MinecartChest.createMenu ——— 同
```

1.21 的 `ContainerEntity extends Container` ⇒ `MenuSlotOwners` 结构化分支只要加 `container instanceof Entity`，**船与两种矿车零反射**。

**② 驴需要一条 accessor，但是范式内的。**
NeoForge 给 `AbstractHorse` 的 fallback 是 `new InvWrapper(horse.getInventory())` ⇒ 驴菜单槽的 container 是匿名 `InvWrapper`，结构化认不出来。它的位置在 `HorseInventoryMenu.horse`（`private final AbstractHorse`，无 getter）⇒ 照项目已有范式 `SlotAccessorFactory` 加 Mixin accessor——**Minecraft 类在编译 classpath 上，比第三方反射硬一个量级**（D-container-09 不禁止对原版类用编译期手段）。

**③ viewer 匹配天然实时 ⇒ 比固定容器还准。**

- `MenuSlotOwners.resolve` **无缓存**，每次 flush 都重新解析；
- `entity_<uuid>` 键每 tick 从 `ServerLevel#getEntity(UUID)` 反查实体当前位置（API 已确认存在，`ServerLevel:1326`）；
- `EntityContainerContext` 每 tick 新建（与掉落物 ctx 同范式）⇒ 位置快照即当前 tick。

⇒ 开着箱子船 GUI 时船在漂，**图标和 tooltip 跟着船的真实位置刷新**。固定容器位置不变所以看不出区别；实体容器是「位置是唯一事实源」这条口径的活广告。**所谓「漂走」是伪问题——它只在「解析结果被缓存」时才存在，而我们从不缓存。**

**④ 唯一真正的新增只是 accessor**（驴）。GUI 内的倒/汲走 `ContainerContexts.resolve` 的新实体分支（slot.container 直达，不绕位置）。

### A.7 验收判据（当时口径，机制已落地）

| # | 判据 | 怎么测 |
|---|---|---|
| 1 | 船/矿车/驴里的活熔炉开始 tick | 游戏内实测 |
| 2 | 实体容器键 `entity_<uuid>` 稳定（移动不漂移） | 单测：键形只依赖 UUID；游戏内：推船走一段再开 |
| 3 | 非白名单实体不被当容器（僵尸盔甲槽不 tick） | 单测：白名单过滤（`ContainerEntity` + `AbstractHorse.hasChest()`） |
| 4 | 开着箱子船 GUI 时船在动，图标/tooltip 跟着船的实时位置刷新 | 单测（resolve 返回实体当前位置）+ 游戏内 |
| 5 | 船 GUI 内能对背包槽倒水（GUI 边界带） | 单测：`resolve` 实体分支 |
| 6 | 无人区块停 tick 但**不丢数据**（划回来接着烧） | 单测（容器级数据宿主=实体附件）+ 游戏内 |
| 7 | 船破坏 ⇒ 内容掉出继续 tick；流体随附件消失（I-C9 自动对齐） | 游戏内 |
| 8 | 活信标在船里不开光（`LidBlockEntity` 判据） | 单测或游戏内 |

### A.8 明确不做

- **不做位置广播**（A.2：唯一候选需求被证伪，枚举后无一需要广播）
- **不做「所有实体都能当容器」**（A.3.4 I-C1 张力；白名单外一概不 tick）
- **不做「船永远 tick」**：实体容器走 `getAllEntities()` ⇒ 超出 simulation distance 即停 tick（与 BE 卸载、掉落物路径、玩家下线**三条既有路径完全一致**）。停 tick ≠ 丢数据：进度在活物品自己的组件、流体/相位在实体附件（NeoForge 明示 "written, and read from disc"）⇒ 划回来接着烧。强行全局 tick 需要自建持久实体账本——那是我们在消灭的东西。且载具无 `checkDespawn` ⇒ 卸载也不会消失。
- **暂不做客户端列数探测/上报**（A.4 延后 + A.3.2 信任论证：正解是服务端菜单，非客户端）
- **不改 `container_rules.json` 的定位**（它仍是权威数据与玩家校准入口；四类实体容器启发式已全对，无须加规则）

### A.9 实施阶段（2026-10-21 定：并为**一段**，列数探测延后）

用户拍板「直接上实体容器，跳过列数探测」。四段合并为一段端到端实施——因为前面①段的探测机制对实体容器已无必要（A.4），独立做第一段会做出「躺缓存里、玩家零感知」的半截价值。

| 项 | 内容 | 要点 |
|---|---|---|
| ① | `ContainerKeys` 加 `entity_<uuid>` + `ContainerKind.ENTITY` | 照 `item_entity_<uuid>` 先例；键形唯一解析入口 |
| ② | `EntityContainerContext`（新类，继承 `SimpleContainerContext` explicitKey 构造器） | positions = 实体实时位置；每 tick 新建 ⇒ 无陈旧问题 |
| ③ | 实体枚举 pass：与掉落物**合并**为一次 `getAllEntities()` 遍历 | 白名单 = `ContainerEntity`（船/两矿车）+ `AbstractHorse.hasChest()`；能力面四类均有（NeoForge 显式注册 3 + fallback 1） |
| ④ | 容器级数据宿主抽象：`ContainerContext#getPrimaryDataHost()` 返回 `IAttachmentHolder` | BE 与 Entity 同接口 ⇒ 流体/相位 writeback 不改语义即支持实体附件；掉落物返回 null 自然跳过 |
| ⑤ | `runtimeContainerPositions` 认 `entity_` 键 | `ServerLevel#getEntity(UUID)` 逐维反查 |
| ⑥ | `MenuSlotOwners` 结构化分支认 `Entity`；`resolveContainerEntity`（驴走 `HorseInventoryMenu` accessor） | 船/矿车零反射；accessor 照 `SlotAccessorFactory` 范式 |
| ⑦ | `ContainerContexts.resolve` 实体分支 | GUI 内倒/汲直达（slot.container 即实体，不绕位置） |
| ⑧ | 列数：**不接探测**，`getWidth` Tier 3 启发式已全对（A.4） | 若未来加新模组容器再走 A.4 |

列数探测（原一二段）**保留设计、延后实施**，优先级触发条件：真机出现「规则表没收录、启发式算错」的具体容器。

### A.10 风险

| 风险 | 缓解 |
|---|---|
| 每 tick `getAllEntities()` 全扫 + 能力查询 | 与掉落物合并为**一次**遍历；白名单判据是 `instanceof` 短路；能力查询每个容器实体每 tick 一次（`InvWrapper` 分配，相对容器 tick 成本可忽略） |
| 实体附件是新的持久化面 | 只存已被证明该持久的（附件带 serialize 判据，I-C9）；驴/船破坏即随实体消失（I-C9 对齐：内容不跟走 ⇒ 属性也不留） |
| 船恰好停在箱子上方 ⇒ `getBlockEntity(船位置)` 拿到别的箱子 | `EntityContainerContext` 的容器级数据宿主是**实体本身**，不经过位置查 BE ⇒ 误碰地形 BE 的路径不存在；信标侧 `isLiddedChest(level.getBlockEntity(pos))` 需防误判 ⇒ 让 ctx 的 `getBlockPos()` 返回 null（它不是方块容器，见 ItemEntityContainerContext 同款语义） |
| `AbstractHorse` 无箱时 inventory 只有 2 格（鞍+盔甲） | 白名单判 `hasChest()`；无箱马不进容器模型（活马铠没有意义） |
| 船/矿车有 loot table 未 unpack（`getItemStacks()` 为空） | 空容器自然无活物品；unpack 后自愈，无需特殊处理 |

### A.11 与已记录条目的关系

- `docs/TODO.md` 的「客户端列数探测」**前提已错**（A.3.1/A.3.2）；A.4 起延后实施，TODO 条目保留为 backlog（触发条件：真机出现规则表没收录且启发式算错的容器）
- `docs/TODO.md` 的「实体容器」相关内容并入本文 A.5 / A.9
- 设计模板 `living-item-design-template.md` §1.4 第一条（列数覆盖）暂不因本文改动（探测延后 ⇒ 规则表+启发式仍是唯一机制）
- A.2 的「LidBlockEntity = 世界存在感代理」判据属跨切认知，已同步进活信标文档
