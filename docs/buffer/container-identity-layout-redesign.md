# 容器身份与布局模型重构 · 设计稿

> 状态：设计稿（未定案）
>
> 触发：2026-12-21 精妙存储双箱 12/9 列分叉排查后对「本模组自己的槽位解析逻辑」的复盘。
> 本文写方案取舍、前提核实与验证判据；**不描述现状**，现行口径见
> [container-identity.md](../system-design/container-identity.md)、
> [container-overview.md](../system-design/container-overview.md)、
> [living-item-infrastructure.md](../system-design/living-item-infrastructure.md)。

## 1. 要解决的三类结构问题

从那次事故反推，结构弱点有三处（事故直接根因「占列升级时列宽变 null」已在 2026-12-21 修掉，不在本文范围）：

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
- tick 侧 `resolveContextAt` 的现有语义就是该工厂的模板。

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
2. 通用 HEURISTIC 是彻底删，还是缩为逐容器家族规则（默认关闭）。
3. tick 侧是否同口径看 inventory part（`hasPlainInventory`：压缩 / 无限分区时菜单动作鉴权拒答、tick 侧仍 LIVE，两条路径宽松度不一致）。
4. Anchor 形态边界：位置集合之外的实体 / 玩家 / 物品形态是同一接口还是保留各自上下文类。
5. 本轮做到哪一期（是否先做第 1、2 期）。
