# 容器底层逻辑再设计：身份 · 拓扑 · 状态 · 调度

> 状态：设计稿（方向已明确，实施方案待定）—— 按能力运行；§5 建议分期，§6 验收，§7 仍需决定的玩法问题。
>
> 前身：原「容器身份与布局 · 单一来源专题」（范围只覆盖 L1 / L2）。2026-12-24 起扩为支撑全部玩法的四层底层逻辑：**身份 → 拓扑 → 状态 → 调度**。
> 历史查证底稿（服务端菜单自省 / 实体容器，机制均已落地）已迁至 [archive/container-menu-introspection-topic.md](../archive/container-menu-introspection-topic.md)，不再留在本文。
> **机制现状一律以稳定层为准**：[container-identity.md](../system-design/container-identity.md) ·
> [container-overview.md](../system-design/container-overview.md) ·
> [living-item-infrastructure.md](../system-design/living-item-infrastructure.md) ·
> 契约 [container-boundary.md](../system-design/container-boundary.md)（I-C1~I-C11）。
>
> **2026-12-31 方向更新（已落地）**：布局未知口径收口为 **1×1 单格兜底**——无法解析布局的容器落到 `ContainerLayout.FALLBACK`（列数记 1，几何 `Grid.singleCell(size)` 只含槽 0、size 仍为真实槽数）；所有容器照常进入 tick，非几何玩法正常、几何玩法按单格无邻接退化；不再按玩法定义未知布局退化分支，P4 的 `requiresLayout()` 与领域未知守卫已删除。`-1` 仍按既有边界语义处理（含跨容器路径，不为兜底再增加干预，2026-12-31 用户确认）。布局调整权后续交给玩家玩法「活木棍」（见 [TODO 未来活物品](../TODO.md#未来活物品2026-10-04-用户提出功能池)）；下文 §3 L2 / §6 中关于「按玩法裁定退化」的表述按本口径作废，其余机制设计保留。

## 1. 为什么重画：五处结构性弱点

几乎所有玩法都跑在同一条链上：`容器扫描 → 身份 / 布局 → 槽位视图 → 容器级数据 → 功能 tick`。这条链在 2026-12 的事故与排查里反复露出同一类病——**同一事实没有唯一来源，且类型表达不了「不知道」**：

| # | 弱点 | 现状证据 |
|---|---|---|
| 1 | **容器身份两处推导** | tick 侧 `ContainerLivingItemHandler.resolveContextAt` 与菜单侧 `ContainerContexts.resolve(player, slot)` 各自组装上下文，靠注释「镜像 / 同源同键」；双箱非存储槽曾因此得到 `chest_<主半>` 与 `chest_<LEFT>_<RIGHT>` 两个键。 |
| 2 | **布局是裸 int，没有未知态** | `ContainerLayout(int columns, Source)` 要求 `columns ≥ 1`；`getWidth()` 对认不出的容器只能给猜测值，猜值与实测值同权；`columnsOfBlockEntity` 用 `0` 兼表「不是我的」与「认领但算不出」；消费点把列宽当除数（`slot % width`，52 处 / 33 文件）；认不出还掉通用启发式 `resolveColumns(slotCount)`（候选序 `{9,10,12,13,…}`）。 |
| 3 | **槽段序与位置序没有进类型** | 合并 handler 槽段序 `[主半(RIGHT) 0..N−1, 副半(LEFT) N..2N−1]`；`DoubleChestPositions.find` 位置序 `[LEFT, RIGHT]`。两者都只是 `List<BlockPos>`，已写反两处（`CrossContainerTransfer.getBasePosCandidates`、`BeaconFunction.beamPos`）——两面都能接收时前者改变物品去向，后者改变光束起点。 |
| 4 | **容器级状态与旁表失效不同步** | 跨 tick 状态散在 `ContainerEntry` store、各功能自己的缓存与反向索引里，「发现 → 重扫 → 移出缓存」靠补丁对齐；出现过「曾发现但重扫判定无容器」的悬空项。 |
| 5 | **跨阶段读值的时刻容易漏掉** | 普通功能按扫描首次遇见顺序执行，列表排序参与同槽顺序；容器级数据另按优先级。漏斗锁定与发电读红石的时刻不同，不能靠统一排序改写。 |

第 1 条已有一致性守卫：`ContainerIdentityConsistencyTest`对同一容器分别走菜单槽与方块位置，断言 `containerKey / size / layout / positions` 相等；首跑即抓出双箱非存储槽分叉并修掉（`ContainerContexts.resolve` 回落点展开规范两半；末影箱菜单 / tick 共用入口）。

**已核实的现状前提**（决定方案边界，不是待办）：

- 精妙存储 GUI 按槽号行主序铺 `getSlotsOnLine()` 宽的行；不可访问槽**原位保留**（只换背景 + 禁交互），仅搜索过滤才在客户端临时压缩 ⇒ 均匀网格仍成立，不该以「不可访问槽」拒 LIVE。
- 本快照没有 `IInventoryLayoutContributor` / `IInventorySlotBlocker` 实现，「非均匀布局」目前不存在。
- 列宽两条推导入口（`columnsOfBlockEntity` → 适配器 `grid()`；菜单 `resolve(menu, slot)` / `host(menu)`）最终都查 `ContainerLayoutResolver`，分叉发生在「认容器层」。
- 原版与精妙合并 handler 都是主半在前；`DoubleChestPositions.find` / `DoubleChestResolvers.findHalves` 规范化 LEFT 在前。

## 2. 不可改的前提（MC 给定的约束）

- 容器**不是持久对象**：物品住在第三方的 `Container` / `IItemHandler` 里，容器本身可能被拆、被升级、随区块卸载；
- 容器布局**可能不可知**：模组容器只暴露 capability，不保证暴露几何；
- 世界只有 **server tick 一个时钟**；发现只能靠扫描，MC / NeoForge 没有「物品进入任意容器」的全局事件；
- 以上决定：**单件物品状态随物品走（DataComponent）是必须**；**多件物品共享的状态必须挂在容器键下**；**跨模组只能经 capability 观察**。

⇒ 现有骨架里「状态随物品、容器级数据临时挂、功能按物品注册、容器读写 `ContainerContext` 与 tick 级 `TickContext` 分离」四条是对的，本次重画**保留**；改的是它们之间被重复推导与无主维护的部分。

## 3. 四个问题分开答（提案）

容器是玩法发生的空间，宿主差异不必消除。**知道什么就允许依赖它的行为；证明不了的条件，不当成已满足，也不当成已失败。** 不给整个容器打一个全能 / 不支持的标签。

### L1 身份：同一种容器只装配一次

现有 `ContainerContext` 表示结果，菜单与 tick 却各自组装方块上下文。先收这条路径：菜单提供槽位归属证据，位置查询提供世界证据，统一核对部件、能力来源、槽位空间和布局，再构造上下文。已有 handler 也要能对应同一形状；证据不足不拼半套结果。菜单直接持有 BE、合并容器和注册解析器回落都要覆盖。

`ContainerAnchor` 回答「行为作用在世界中的谁身上」，不能替代容器身份。玩家背包和末影箱能共用一个玩家锚点，但不能共用同一个存储键。物品形态解析失败不能借外层 BE；实体不能用脚下的箱子代替。**统一同类的规则，不预设所有宿主必须共用一个新 Anchor 类型。**

### L2 空间：分开内部网格与世界部件

- `Grid` 只回答行列、格子和邻居，校验槽数及末行缺口。`MultiblockShape` 只回答规范部件序、槽段归属与世界位置。知道其一不代表知道另一项。别把所有多方块按数量均分或全局反序。
- 保留键和查看者使用的位置规范序。按各家真实合并规则提供 `partOfSlot`，让漏斗与信标不再各算半区。仅有宿主锚点不能证明嵌套物品在宿主哪一格。
- 布局可确定时给网格与来源，不确定时给原因。解析器要能区分「不归我解析」和「归我但暂时算不出」。来源用于解释，不让玩法自行维护来源白名单。
- 方向查询至少区分**找到槽、确认越界、未知**。漏斗只有确认越界才能走跨容器路径；未知不转成 `-1`、空槽或默认九列。冷却可独立推进；有状态玩法须按 §7 定义，不是一律跳过整个功能。
- **建议**：通用按槽数猜测仅作诊断候选，已确认的家族规则仍可给出网格。先盘点 `ContainerRuleConfig` 中非正列数的间接兜底与不能学习的容器，再决定切换范围。内建实体有固定或实例来源，不能说全靠猜；`ContainerLayoutLearner` 只接受符合条件的 BE 菜单，不保证开一次箱就能学会。

### L3 状态：区分查询、失效和释放

`ContainerEntry`、`ContainerDataStore` 和 `ContainerDataKey` 已能表达所有权和存取（[现行契约 §1.4](../system-design/api-contract.md)）。先查整键失效时谁还留着同步表或反向索引，不另建总 store。可从流体 `FluidFlowServerSync` 与现有失效出口做对照。应力等逐拍重建数据不收进跨拍存储，物品自身状态仍跟随物品。

解析上下文不等于新建玩法，关菜单不等于容器销毁。区块卸载、发现缓存移除、超时回收、宿主破坏、拆合迁移分别核对 [生命周期表](../reference/container-data-lifecycle.md)。不能用缓存超时替代外部资源的及时释放，也不能因为一次查询失败删掉持久状态。

### L4 调度：先验证读的是哪一拍

[实际执行顺序](../system-design/api-contract.md) 与功能列表排序不同。先用真实容器循环验证普通功能、容器数据、写回之间的时序。容器级数据确需集中声明时优先固定阶段表；不改变普通功能首次遇见顺序、移动后重验或已接受的机械压制。没有真实依赖难题不做全领域拓扑排序。

## 4. 否决与暂缓

| 不做什么 | 为什么 |
|---|---|
| 通用槽位图传播引擎或任意布局引擎 | 邻接可以共享，信号、流量、湿度和结构判定不是同一条规则；尚无真实非均匀布局用例。 |
| 用不可交互槽拒绝整个 LIVE 布局 | 不能操作不代表挪了格子。身份与几何一致不授予菜单写权限，仍按 [GUI 契约](../system-design/gui-interaction-system.md) 分开判。 |
| 重写状态随物品、函数注册、容器上下文与 tick 上下文分离的骨架 | 先补证据缺口；新机制要说明已有入口缺什么。 |
| 让身份解析发出全局 attach / detach，或给每件物品加永久 UUID | 一次查询不能证明生灭；只有需要追踪个体的玩法才付身份成本。 |

## 5. 建议分期（不是全部开工的前置清单）

| 顺序 | 最小改动 | 刻意分开 |
|---|---|---|
| P0 | 用真实半箱存储构造例子，先证明哪一槽属于哪一半 | 不只证明菜单与 tick 互相相等 |
| P1 | 明确槽段归属，修漏斗选面与信标起点 | 键、查看者位置序不变；这是行为修复 |
| P2 | 收拢方块上下文装配，补不同菜单入口 | 不统一所有宿主参数，不放宽交互授权 |
| P3 | 用网格承接行列计算，分领域验证等价性 | 不同时改变列宽来源 |
| P4 | 逐查询引入未知，按玩法裁定退化，再调整启发式 | 不把兼容性变化藏进机械迁移 |
| P5 | 从确有残留的旁表收口失效通知 | 有独立复现可提前，不等全部网格迁完 |
| P6 | 固定关键时序测试，必要时集中容器级阶段声明 | 不用列表排序替代容器执行语义 |

实施前用 `rg -n 'getWidth\(|resolveColumns\(|getBasePosCandidates|resolveContextAt\(' src/main/java` 重查调用点，按语义筛选，不把历史数量当工作量。

## 6. 验收：用玩家看得见的结果判断

| 场景 | 判据与入口 |
|---|---|
| 从任一半、菜单存储槽及可识别的非存储槽解析 | `ContainerIdentityConsistencyTest` 比 key / size / layout / positions；补真实槽内标记，不能用一个脱离两半的空 handler 证明归属。 |
| 原版双箱两面都能收货 | 用 `tools/game_src.py` 核 `ChestBlock.getBlockType` → `DoubleBlockCombiner` → `CompoundContainer` 和 NeoForge `CapabilityHooks` / `InvWrapper`。槽 0、26 属 RIGHT，27、53 属 LEFT。核对 `CrossContainerTransferFaceSelectionTest` 的旧相反断言、真实收货方、首选失败回退、机械压送和光束起点。第三方单独核。 |
| 只知道槽数，不知道几列 | 漏斗不向外误送；非几何行为仍可运行。再由已知布局恢复，不能凭空消耗资源或重复结算。 |
| 活塞移动 → 漏斗只读快照 → 更新索引 → 当拍红石 | 同拍移动的函数索引刷新、旧条目跳过与快照重建由 `ContainerTickOrderIntegrationTest` 固定，成功撤销的 `movedSlots` 登记与快照重建由 `ContainerMoveStackTest` 固定（2026-12-25）；活塞链路未复现故障。 |
| 失效与同键重建 | 显式删除与超时回收均查旁表，拆合、短卸载、同址替换分别验证；不可丢持久数据或沿用旧运行实例。 |
| 信号变化、交换槽序 | 观察首拍、升降沿、漏斗锁定和发电记账。`TickOrderTest` 只守功能列表，不能代替容器运行测试。 |

## 7. 何时请用户决定

1. **切换布局策略前**：列出实际受影响的未登记容器与替代办法；通用猜测仅作建议，还是允许明确选择兼容模式？
2. **迁移有状态玩法前**：例如熔炉未知时保留进度和余热，还是继续某些计时？「找不到格子」不自动等于「缺原料」，先给正反例。
3. **遇到真实联动或新宿主时**：若现有存取、失效与时序无法表达，先写出失败场景，再决定是否加公共能力。战场和未来世界投影的单位语义不在这里预定。
