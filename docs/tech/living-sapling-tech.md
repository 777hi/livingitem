# 活树苗技术文档

## 目录

- [§0 玩法定义](#0-玩法定义)
- [1. 采样与结算](#1-采样与结算)
- [2. 第三方兼容](#2-第三方兼容)
  - [2.1 实测记录](#21-实测记录)
  - [2.2 设计边界](#22-设计边界)

---

## §0 玩法定义

**语义**：把原版树木、大蘑菇、下界大菌、竹子与紫颂花的整株产出搬进容器，不在真实世界生成整株。**宿主是容器，不是树苗类型** —— 库存归属、槽映射、邻接与写回由框架负责，树苗只管栽培准入、成熟与按组交付。

**获取**：在可写的普通储物格中，用活化过的种植物右键兼容的活基底，不必先耕地。生存消耗与基底堆叠数等量的苗，创造仍校验准入但免扣。不可证明槽位归属时不接管右键。

**核心循环**：种下时按基底数量试种并排首份样本 → 按世界节拍（支持施肥的种植物可用骨粉）生长 → 成熟时按当前堆叠数选普通/巨树样本冻结每株收成 → 在同一库存的上方格分批出货 → 重新生长。

| 规则 | 判据 |
|---|---|
| 冻结时选模式 | 成熟冻结按当前堆叠数选表：有巨树分支且为 4 的倍数时走巨树；否则走普通分支（存在时）。冻结后每株一份，交付按当前堆叠数乘份额。只有巨树分支的种子在数量非 4 倍数时不冻结、等待凑够 4 的倍数。 |
| 竹子与紫颂花 | 两者只走普通分支。竹子种在泥土系，可用骨粉；采无灰化土的整株生成配置，不复现玩家栽培时长成的精确株高。紫颂花的内置配对仅末地石，不可用骨粉；紫颂茎只作产物，不作种植物。 |
| 余额随物品 | 无上槽或堵槽照常成熟并冻结。只交付整批，按当前堆叠数乘每株份额。冻结后不重掷。 |
| 无表 | 同键尚在排队则等；无表也无请求时只退实付苗，发完结束种植。有效样本掷出空收成不退苗。 |
| 退出 | 取消活化返还实付苗和未交付收成；放下基底即还原种植状态（创造同样种苗，只是不扣物品、账不动），能种则留幼苗，种不上退实付苗。收成与退款只对真实扣掉的那一块结算，不兑现未确认的出货。 |
| 客户端 | 基底全尺寸种植物图标；只有未成熟且实际产出槽为空才在上方空槽画小苗——走世界管线渲染树苗方块默认态（`renderBlockIcon`，与活耕地生长槽大图同款），种子物品图标仅作方块解析失败时的兜底；不画成熟预览或容量提示。已种植基底的 tooltip 显示品种、按当前堆叠数判定的巨树模式、生长进度与可收获 / 待退回余额（按当前堆叠数折算总量，最多列 4 种）；只有巨树分支且数量非 4 倍数时提示「需要 4 的倍数」。 |

**能力清单**：普通和巨树模式、队列与存档统计、原版掉落及本体回退、容器施肥、退出结算和双槽反馈。未证明槽位映射的容器不接管；第三方优先按原版语义自动接入，读不到标准生长器时可声明单株生成配置（见 §2）。

**验证入口**：`SaplingPlantTest`（冻结和守恒）· `SaplingVanillaCaptureTest`（原版配置矩阵）· `SaplingCaptureTest` / `SaplingSamplesTest`（隔离、预算、存档）· `StorageSlotsTest`（映射）· `SaplingFertilizeInteractionTest`（物流）· `SaplingPlacementMixinTest`（实际放置结果）· `LivingSaplingTooltipTest`（tooltip 版式与余额折算）。自动测试不替代联机界面和模组库存实测。

**实测状态（2026-12-02 复测）**：原版 10 种树苗（含两种杜鹃与红树苗）与四类蘑菇/菌树正常出货；Twilight Forest 的矿石/时光树苗在补齐代理方法后可出货，高大暮色橡树是明确的「不支持」；Bountiful Fares 的棕榈（物品是椰子）在探针加水下档后可出货。逐项结论见 §2 实测记录。联机同步、模组储物、拆堆重进后的守恒及集中成熟 tick 开销仍未验证。

**图标口径（2026-12-02 改为装饰器覆盖）**：已种植的基底用平面侧面纹理，未种植保持原版 3D 模型 + 活标记；种植物全尺寸图标在已种植时叠加。**不替换模型，也不写模型 JSON**：`LivingSaplingSeedDecorator` 在渲染时先 `blit` 一张 16×16 的方块侧面把底层 3D 模型盖住，再叠种植物图标。侧面来自 `SaplingBaseSprites` —— 优先 `BlockRenderer` 的方块状态模型（能放的方块一定有），按 `north → south → west → east → up → down` 取第一个 `tintindex < 0` 的 quad（跳过草方块的 `grass_block_side_overlay`）；取不到再回退物品模型，仍取不到就不盖、保持原版模型。

**为什么走装饰器而不是模型替换**：换模型要先在烘焙期把 wrapper 装到物品上，而「是不是基底」依赖方块标签 —— 标签进世界才有，烘焙早于它。装饰器在**渲染时**跑，标签已绑，所以模组方块进 `#dirt` / `#nylium` 后自动获得平面图标，不需要逐物品注册或包装模型。装饰器按 `BlockItem` 全量注册，非基底在第一行 `plant == null` 就返回。

**代价**：底层 3D 模型仍会画一遍再被盖住；方块模型的 GUI 变换若溢出 16×16，边缘会露 1–2 像素。取不到纹理时什么都不盖，观感退回原版。**纹理缓存清在 `ModelEvent.BakingCompleted`**（主线程、图集已 upload、`bakedRegistry` 已换）—— 不能提前到 `ModifyBakingResult`：那还在烘焙线程，世界照常渲染，清完第一帧就会把旧图集的精灵写回来，还得跨线程改 `HashMap`。

**实现口径（2026-12-01 简化后）**：槽位归属与上邻复用容器层通用入口（`ContainerContexts.resolve` + `ContainerContext.resolveNeighbor` + 屏幕坐标匹配），**玩家背包首行的上邻是快捷栏**，可正常交付；不再维护独立的槽位证明框架。物流施肥与活耕地共用单协议 `SlotInteraction`（就地改目标栈组件），不设事务提交/抽取核验。交付按 `produce` 实收记账（`shipped / 堆叠数` 份），无预留与止付状态；冻结后的收成不重掷。

## 1. 采样与结算

`SaplingProfiles` 识别种植物及其生成分支，标准分支由 `GrowerAccess` 直接从方块读 —— `SaplingBlock.treeGrower`、`TreeGrower` 的七个字段（普通/巨树、主/副、花变体、`secondaryChance`）、`MushroomBlock`/`FungusBlock` 的 `feature`；杜鹃把 `TreeGrower.AZALEA` 写死在 `performBonemeal` 里，单独认这个常量。标准推导结果按方块缓存，声明按物品读取（见 §2）。普通分支**优先取有花变体**（`OAK_BEES_005` 这类），缺该配置才回退无花版 —— 不要求摆花，也不预铺花，样本里没出现蜂巢就正常入表。沿用这些方块类型的模组种植物自动成为候选。**栽培准入**仍须通过原版 `BlockState#canSurvive`，用 `SoilProbe` 当世界 —— 一个纯内存 `LevelReader` 代理，只回答「脚下这一格是什么方块」和「光照 = 0」，未知方法一律返回零值而不是抛异常（客户端每帧的交互谓词会调它，抛异常等于打崩渲染）。在通用基底内，菌认全部 `#nylium` + 泥土系、蘑菇认实心方块（耕地被正确拒绝）、黏土只对红树苗与杜鹃开放，第三方土壤实现 NeoForge `canSustainPlant` 钩子也会自动被认出来。

`isBase` 是另一件事：它决定「哪些方块**值得登记成活基底物品**」（能活化、配图标），判据是方块标签 `#living_item:sapling_bases`，保留原版通用基底作标签未绑定时的兜底。活基底集合**不等于**种植准入；声明型配对和标准推导型的基底范围见 §2。

`SaplingCapture` 只记录有限的本地方块及流体；越界、超限或要求真实世界能力时中止采样，`abort(原因)` 记下是哪个方法或哪份预算挡住的（DEBUG 日志可见）。中止前已写出的方块不丢弃，随残缺样本一起带出。只取最终变化的非空气方块状态，不保留树形、生成后的随机刻或方块实体。基底层（y≤-1）被改写成**纯土壤/菌岩材质**视为地面整理排除（否则巨型针叶树会把铺地的百余块灰化土计入收成）；判据是标签 `#minecraft:dirt` / `#nylium` + 耕地 + 黏土，所以模组草方块在生长时换成「自己那种泥土」也自动算整理。`rooted_dirt` / `muddy_mangrove_roots` 虽然在 `#dirt` 里但属于**树体根块**，显式排除、继续算产出。

**试种闸门（2026-12-01，2026-12-05 补残缺放行）**：`SaplingSamples.trial` 在**扣种之前**跑一次真采样 —— 成功才允许种，失败当场拒绝。成功的那次采样同时作为首份样本记账，不会为同一次种植采两遍。试种结论按采样键（种植物、基底方块、模式，声明型再加配置 ID 与 `sampling_revision`）缓存在服务端内存：原理性拒绝长期缓存，同一键不重试；临时 / 环境类（队列忙 / 采样为空 / 代理缺口）随随机分支或环境波动，**不写缓存**，下次种植重新采样，不必退出存档重试（重启后服务端内存一并清空）。**一次空采样不判死**：生成本身带随机，最多试 3 次才下结论。**中止不等于全拒**：采样被中止（代理缺口或场地超限）时，中止前已写出的树体作为**残缺样本**放行 —— 植株组件记 `partial` 标志，生长到成熟阶段的 tooltip 补一行黄字提示收成可能偏少；只有三次都写不出任何方块才拒绝。**采样队列满不静默**：走 `QUEUE_BUSY` 临时提示（客户端 4 秒过期、不进黑名单），不然玩家点一下毫无反应。**拒绝的反馈走容器界面**：服务端下发 `SaplingUnsupportedPacket`，客户端把物品记进黑名单，光标拿着它悬停活基底时在鼠标处画一行红字（`SaplingHint`，走 `LivingContainerOverlay` 覆盖层族）。动作栏不能用来做这件事 —— 它属于 HUD，开着界面时整块被挡住。**悬停提示与交互同源（2026-12-02）**：`SaplingHint` 不只显示拒绝理由 —— 光标拿着活树苗悬停活基底时，按 `LivingSaplingFunction#checkPlant`（与 `can_plant_sapling` 谓词是同一份判据）给出五种状态：可种（种植物名 + 消耗 + 是否 4 的倍数巨树）、已种植（显示基底上已有的种植物）、数量不足（需要 / 持有）、只能按 4 的倍数种植（只有巨树分支的种子）、土壤不承载。**「可种」只在交互规则真能路由时显示**（`InteractionRegistry.findInteraction` 命中 `plant_sapling`）—— 规则 target 没覆盖到的基底宁可沉默，也不做「能种却点不动」的假承诺。原版 `renderTooltip` 对「光标非空」的悬停不画任何 tooltip，没有这条反馈玩家只能靠点下去试；与活耕地的 `FarmlandPlantHint` 同款，纯客户端展示、不发包。为什么要有这道闸：「认得出」由方块类型、声明或候选标签决定，「种得出来」由虚拟世界的代理覆盖度决定，两者不等价 —— 没有闸门时，一颗种不出来的模组树苗会照常扣掉，玩家熬完一个完整生长周期、到成熟才发现没有样本，然后靠 `LivingSaplingFunction#freeze` 的退种分支把种子还回来：东西不丢，但白等一轮，且日志里一片空白。

`SaplingSamples` 在主世界 `SavedData` 保存种植物、基底方块和模式对应的样本数、状态累计数。样本表只存最终 `BlockState` 与块数，**不存掉落结果** ⇒ 只改战利品表不需要重采；只有生成配置本身变了才要换表。只在成功种植时排队，全服每 tick 至多采一份；重启不补队列。采样版本改变不混用旧表。成熟时逐状态随机取整、逐块掷空工具掉落，没掉物品才取方块对应物品；过滤后不补本体。紫颂茎沿用既有 `SaplingHarvest`：每段先掷原版紫颂果（0 或 1 个），掷空才以 `asItem` 兜底产出紫颂茎物品。掷骰的 `ORIGIN` 用容器 `lootOrigin()`（已加载坐标；曾传 `BlockPos.ZERO` 会同步加载世界原点区块，见性能排查 §1.1），原点缺失或未加载时推迟冻结、不消耗冻结预算。留一枚同种种植物，但不把原本非空的收成扣空。

`SaplingPlant` 组件存实付凭据、进度与每株余额；模式不落盘，成熟冻结时按当前堆叠数重新选表。双分支种子在种植时会顺手给另一分支排一份样本，避免拆合后换模式时缺表。普通出货先核实组容量和旧栈，再保留本批额度；已确认未交付才释放额度重试，未确认则留痕止付。取消活化和世界放置不重算收成。创造免扣放置照常种苗，但不兑现余额；事件取消也不兑现（方块都没落下）。

## 2. 第三方兼容

兼容优先沿用现有标准推导；读不到标准生长器时才查声明，不用声明改写原有推导结果。

| 面 | 问谁 | 接入 | 进不来 |
|---|---|---|---|
| 认 | `BlockItem` 的方块类型（`SaplingBlock` / `MushroomBlock` / `FungusBlock`）、物品声明或 `#minecraft:saplings` | 沿用标准方块或提供声明的种植物 | 非 `BlockItem` 不认；只有标签、无可读配置与声明 ⇒ `UNREADABLE` |
| 种 | 方块标签 `#living_item:sapling_bases`（手动交互 target 为 `block#living_item:sapling_bases`）、基底配对与 `BlockState#canSurvive`（`SoilProbe`） | 进标签且通过存活判定的第三方土壤，包括实现 NeoForge `canSustainPlant` 的土壤 | 需要真实世界坐标才能成立的检查 ⇒ 由水下档兜住一类，其余拒绝 |
| 长 | `GrowerAccess` 读 `treeGrower` / `feature` 字段，或取声明的单株配置 | 标准 grower（含继承它的第三方子类）或可采样的声明 | `growTree` 被整个改写、四个 Optional 全空 ⇒ `NO_BRANCH` |
| 采 | `SaplingCapture` 的 `WorldGenLevel` 代理 | 只用读块 / 写块 / 高度 / 区域 / 水位 / tick 队列的配置树 | 要 `getBiome` / `getChunk`：有残留按残缺样本放行；全空才拒，缺口类记 `SAMPLE_GAP`（`getBlockEntity` / `getLevel` 返空，不中止；`getLevel` 没有真实 `ServerLevel`，调用钩子须自行防空） |
| 算 | 真实 `Block.getDrops` + 标签化地面整理 | 模组草方块换成自家泥土也认作整理 | 通过 `BlockGrowFeatureEvent` 动态换树：采样用的仍是推导或声明的配置 |

**声明入口**：NeoForge ITEM（物品注册表）Data Map `living_item:sapling_profiles`，数据包文件 `data/living_item/data_maps/item/sapling_profiles.json`。顶层 `values` 以种植物的 Item ID 为键（须为 `BlockItem`），每项的值包含：

- `feature`：供单株采样的 `ConfiguredFeature` ID，只提供普通分支。
- `bases`：允许配对的基底数组，元素为方块 ID 或带 `#` 前缀的方块标签。
- `sampling_revision`：可选的非负整数，默认 `0`。同一 `feature` ID 的生成内容变更时须提高此值；换 ID 会隔离旧样本。两者都不会重抽已冻结的收成。

| 内置种植物 Item ID | `feature` | `bases` |
|---|---|---|
| `minecraft:bamboo` | `minecraft:bamboo_no_podzol` | `[#minecraft:dirt]` |
| `minecraft:chorus_flower` | `minecraft:chorus_plant` | `[minecraft:end_stone]` |

扩展基底集合用现有方块标签 `#living_item:sapling_bases`，仅在 `bases` 里列出方块不会让它成为活基底；新增专用基底不放宽标准推导种植物原有的准入。声明配对还须通过方块存活判定和扣种前的试种。声明型种植物仅在其方块原生实现 `BonemealableBlock` 时接受骨粉，现有树种的施肥行为不变。

拒绝理由按 `SaplingRejection` 分五类（`NO_BRANCH` / `UNREADABLE` / `NO_FEATURE` / `SAMPLE_EMPTY` / `SAMPLE_GAP`），玩家看到的文案不同 —— 「原理不支持」「读不到配置」「数据包缺配置」「场地或树不成立」「采样环境缺能力」需要做的事完全不同。其中 `NO_BRANCH` / `UNREADABLE` / `NO_FEATURE` 是原理类（长期黑名单、写服务端缓存），`SAMPLE_EMPTY` / `SAMPLE_GAP`（连同 `QUEUE_BUSY`）是临时类（不写缓存、客户端 4 秒短过期提示）。

### 2.1 实测记录

| 来源 | 树苗 | 通道 | 结论 |
|---|---|---|---|
| 原版 | 橡木 / 云杉 / 白桦 / 丛林 / 金合欢 / 深色橡木 / 樱花 / 红树苗 / 杜鹃（两种） | `TreeGrower` | ✅ 正常出货（2026-12-01） |
| 原版 | 红 / 棕大蘑菇、绯红 / 诡异大菌 | `feature` 字段 | ✅ 正常出货（2026-12-01） |
| Twilight Forest | 矿石、时光 | 配置树 | ✅ 补 `isOutsideBuildHeight` / `isAreaLoaded` 后正常 |
| Twilight Forest | 高大暮色橡树 | 结构树（自定义 grower，四空） | ⛔ 明确拒绝 `NO_BRANCH`，原理不支持 |
| Bountiful Fares | 棕榈（物品是**椰子**） | 配置树 + 水下档 | ✅ 补水下档后正常 |
| Bountiful Fares | 苹果 / 橙 / 柠檬 / 李 / 金苹果 | 配置树 | ✅ 补 `isWaterAt` 后通过（2026-12-02 实测；父类 `PublicSaplingBlock` 确认为 `SaplingBlock` 子类） |
| ATM10（含 StructureOverlapless 1.5.0） | 橡木 / 丛林 / 深色橡木 | `TreeGrower` | ✅ 补 `getLevel` 返空后正常出货（2026-12-14 真机；该 mod 在 `Feature.place` HEAD 注入先取 `level.getLevel()` 查占用索引） |

**判据**：种植物须被 `isSeed` 识别，基底须通过配对与 `canSurvive`，标准推导或声明给出的 feature 须通过试种。**只列真机见过的**；上表不含竹子与紫颂花，不作为两者渲染、专用服务端或真机游玩的验证证据。

### 2.2 设计边界

这三类**不是待办**，是原理或取舍上的终点。遇到时按「明确拒绝」处理，不要当 bug 查：

- **结构树**：`growTree` 被改写成放结构，需要 `level.getChunkSource().randomState()`、`getStructureManager()`、真实区块加载 —— 只有真 `ServerLevel` 有这些。虚拟世界给不了，也不该伪造。
- **`BlockGrowFeatureEvent` 动态换树**：真实生长在 `TreeGrower.growTree` 里 fire 这个事件，模组可在此换 feature；我们的虚拟种植直接调 `ConfiguredFeature.place`，不经过它。补发事件等于主动请别人的 handler 到假世界上运行（它们合理地假设 level 是 `ServerLevel`），把「产出对不上」换成「可能不出货」，不划算。改 datapack JSON 的模组不受影响 —— 每次结算都从注册表现取。
- **只加标签的非标准树苗**：`#minecraft:saplings` 只把它认成候选。读不到标准生长器且无 §2 的声明时，试种拒绝 `UNREADABLE`。

