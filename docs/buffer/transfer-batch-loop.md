# 节拍内批次循环（多批搬运）设计稿

> **状态**：设计稿（已定案未实施，2026-12-18 依据设计文档拍板）
>
> ⚠️ 本文描述**计划 / 未实施的改动**，不是现状。传输链路现状仍是「每节拍一次编排、
> 单批搬运」，多批循环**尚未实施**（§5.3 冷却 A 口径已于 2026-12-16 先行落地）。
> 「模拟预算口径对齐」那条已核实无吞吐收益、提案否决（结论见
> [slot-ops §6](../guides/slot-ops.md#6-负面清单踩过的坑) 负面清单）；本文评估的是另一条
> 路径：**调度层多批循环**（真正提吞吐的方向）。

## §1 问题定位

超堆叠容器里，活漏斗（及走同一 Pipeline 的末影箱路由 / 邻居搬运）一轮节拍只搬一批；
单批被后端 `extractItem` 钳到 64 时，本轮吞吐就锁在 64。

成熟物流模组的「一箱子几千物品瞬间抽光」**不是单次 extract 突破 64**，而是调度层把搬运
拆成标准栈批次、连续循环搬。核实过的范式（Create `ItemHelper.extract`）：

- 外层循环 + 内层遍历槽位；每槽单批仍按 `maxStackSize` 切（`:201`），先模拟后真实（`:202/219`）；
- 抽到的栈累加进结果，达本轮总量即停（`:216/221`）。
- 另一类节点（Create 溜槽）自身是单槽缓冲，一次只抽一小批（默认 UPTO 16），靠链条节拍
  连续搬运——单节点单次量同样不大。

⇒ 可抄的是「**调度层重复编排直到收敛**」，不是「放开单次 extract 数量」。后端单批契约不动。

## §2 现状节拍（源码核实）

- `LivingHopperFunction.tick:128`：冷却结束后调**一次** `executeTransfer`；冷却公式
  `max(1, 8 - count/8)`（`:134`），除本容器源槽空外轮末设一次（A 口径，2026-12-16 已落地，见 §5.3）。
- `TransferPipeline.execute`：容器内走 `executeInContainer:127`，一次 `SlotAccessor.transfer`；
  跨容器走 `CrossContainerTransfer`，`tryPull/tryPush/transferBetweenNeighbors` 各一次 transfer。
- `SlotAccessor.transferAmount:142`：单次模拟 extract → 模拟 insert → 真实 extract → 真实
  insert，返回目标实插量；插入侧差额由 rollback 兜底。
- 级联防护 `TickContext.transferredTargetSlots`（tick 级 `Set<Integer>`）：容器内 `Pipeline:67`
  拒绝把已标记槽再当源；`markTransferred` 由 Plain / Chest / Ender accessor 标记本地槽索引，
  邻居 accessor 为空实现（跨容器无该集合）。

## §3 现有抽象为什么不够

设计铁律：先找现有对应物，答不出「现有抽象为什么不够」就退回。

- 现有 `TransferPipeline` 已经是「**单次完整编排**」：准入、过滤、槽位交互、目标策略、
  货物隔离全在里面。缺的只是「**同一节拍内重复编排直到收敛**」这一层调度循环，以及
  本轮批次 / 累计数量的预算概念。
- **项目内已有同款形状**：[slot-ops §3](../guides/slot-ops.md#3-为什么是五种swap-的准入门槛) 既定
  口径「批量搬多槽 → 调用方循环调原语，不开新 API」，流体推动循环即此先例。⇒ 批量循环放在
  调用方（功能层）、传输引擎保持单次语义，是既有惯例，不是新增机制。
- 可复用、无需新建：`transferAmount` 返回实插量（可判 0 退出）、`isEmpty/isFull`、
  级联集合、`PerfMetrics`、Pipeline 既有准入链。
- **不为这件事新增扫描器 / 注册表 / 生命周期挂点**：现有契约承载得住。

## §4 落点候选对比

| 候选 | 位置 | 结论 |
|---|---|---|
| A. `transferAmount` 内部循环 | 通用静态传输工具 | **否决**。它被施肥交互、机械压送等所有调用方复用；在内部包循环会把「一次传输」语义改成「批量」，裹挟无关调用方。 |
| B. Pipeline 内部循环 | `executeInContainer` / `CrossContainerTransfer` | **否决**。跨容器 pull / push / between 是三份独立实现（[living-hopper-tech §0 规则 8](../tech/living-hopper-tech.md) / §6.2），循环下沉就要在三处各补一套且打散「路由分发 → 前置检查 → 策略 → 执行」阶段划分，打破 slot-ops §3「传输引擎是独立入口」的分工；前置检查（交互分发、`canTakeItem` 模拟）每批照样重跑。 |
| C. 漏斗外层循环 | `LivingHopperFunction.executeTransfer` 包本轮循环 | **定案（2026-12-18）**。符合 [slot-ops §3](../guides/slot-ops.md)「调用方循环、不开新 API」的既有形状；改动集中在漏斗域；每批仍走完整 Pipeline，准入 / 隔离 / 过滤 / 策略天然逐批复核；跨容器三分支与路由策略自动被覆盖。 |

## §5 方案要点（已定案）

### 5.1 循环结构

- **落点**：`LivingHopperFunction.tick` 冷却结束后的 `executeTransfer` 外包一轮循环（候选 C）。
- **本轮预算 = 漏斗自身堆叠数 `stackSize`**：与现有 `transferAmount = stackSize`（living-hopper-tech
  §3.1 [9]）同口径。每批把**剩余预算**（`stackSize − 已搬累计`）传给 `TransferPipeline.execute`；
  累计到预算即停。
- **批数硬上限 `MAX_BATCHES_PER_ROUND = 64`**：单轮最多 64 次 Pipeline 调用（标准 64/批后端
  ≈ 4096 件/轮）。防「每批只吐 1 件」的异常后端把单拍迭代拉成 `stackSize` 次；到顶仍未花完的
  预算留到下一轮（冷却 ≤ 1 tick 时下一轮即续）。初始值 64，真机性能观察后可按需调整。
- **实搬量透出**：`SlotAccessor.transferAmount` 已返回实际插入量 int；`TransferPipeline.execute`、
  `CrossContainerTransfer`（含 `tryPullFromNeighbor` / `tryPushToNeighbor`）现为 boolean 返回，
  实施时改为透出实搬量（或携带数量的结果）。
- **每批复用同一 `TickContext`**（级联集合、快照随 tick 生命周期），不重置准入状态。
- 冷却：本轮结束后统一按 §5.3 设一次（A 口径，已落地）。

### 5.2 退出条件（任一命中即停）

1. 本批实搬量为 0（源空 / 目标满 / 两侧搬不动）；
2. 本轮累计达 `stackSize` 预算；
3. 本轮达 64 批硬上限；
4. 本批为交互成功 / 策略 HANDLED（一次成交即止，见 §5.3）；
5. 前置快速判（源 `isEmpty()` / 目标 `isFull()`）——由现有 Pipeline / `transferAmount` 承担。

### 5.3 范围与不可放宽的约束

- **跨容器 / 路由一并纳入**：循环位于统一入口 `TransferPipeline.execute` **之上**
  （living-hopper-tech §0 规则 1），容器内、跨容器 pull / push / between（§6.2 三分支）、
  末影箱路由源（`LivingEnderChestAccessor` 经 `SlotAccessor.transferAmount` 返回实搬量）自动同走
  这个循环；路由源被后端钳 64 时按批反复取，直到预算 / 为空。**不为路由或跨容器再写一套循环**。
  多批调用时路由条目按既有 `reoffer` 轮询顺序连续取货（单条源未空即放回队尾、空了不 reoffer），
  不改路由表语义。
- **邻居多槽沿用既有遍历自然推进**：拉取方向当前槽抽干后下一批自动扫到下一非空槽；推送方向已满
  槽被既有 `slotLimit` 检查跳过、下一批落到下一槽。不需要额外换槽逻辑或轮询。
- **单批契约不动**：每批仍走 `transferAmount`，后端给多少搬多少；不假设单次 extract 超 64。
- **隔离红线逐批复核**：每批仍走 Pipeline 的货物准入（活物品不作货物）、过滤链、槽位交互分发、
  目标策略接管；循环本身不新增放行路径。
- **级联防护复用**：同 tick 已标记槽不再当源；邻居槽维持现状（无集合）。
- **冷却口径（已定案 A，已落地）**：除本容器内源槽为空（等新货立即响应）外，**成败都设冷却**；
  节拍内多批后冷却仍只设一次，公式 `max(1, 8 - count/8)` 不变。稳态失败（过滤拒 / 准入拒 / 目标满 /
  邻居拒）靠冷却跳过后续节拍。跨容器源（邻居越界）不做空源豁免，失败一并冷却。
  落地与测试见 `HopperCooldownTest`；口径文档 living-hopper-tech §4.2。
- **交互 / 策略 HANDLED 一次成交即止**：交互成功（施肥）与目标策略 `HANDLED` 分支没有数量口径，
  成交一次即结束本轮（保持「一次交互 = 一次传输」语义，避免同 tick 连续施肥等行为变化）。

## §6 定案记录（2026-12-18，依据设计文档拍板）

| # | 议题 | 决定 | 依据 |
|---|---|---|---|
| 1 | 循环落点 | **C：漏斗外层**（`executeTransfer` 包一轮循环） | living-hopper-tech §0 规则 1「统一入口」前置检查只写一处；规则 8 跨容器三分支是独立实现，循环放外层自动覆盖；slot-ops §3「调用方循环、不开新 API」既有形状 |
| 2 | 本轮累计数量上限 | **= 漏斗自身堆叠数 `stackSize`**，每批消耗剩余预算 | living-hopper-tech §3.1 [9] `transferAmount = stackSize` 同口径；§4.1 堆叠越多冷却越短（阶梯加速），预算与冷却一同随堆叠缩放 |
| 3 | 本轮批数硬上限 | **固定 64 批/轮**（`MAX_BATCHES_PER_ROUND`，标准后端 ≈4096 件/轮） | 性能保护：防每批 1 件的病态后端把单拍迭代拉成 `stackSize` 次；同时覆盖「一箱几千件单拍抽空」诉求；余额下一轮（冷却 ≤ 1 tick）续；数值可依真机调整 |
| 4 | 跨容器 / 路由是否纳入同一轮循环 | **纳入（自动）**；邻居多槽沿用既有遍历顺序推进，不额外换槽 | 循环在 `TransferPipeline.execute` 之上，跨容器与路由源经同一入口；`tryPullFromNeighbor` 槽空自换下一槽、`tryPushToNeighbor` 满槽跳过 |
| 5 | 冷却口径 | **A：失败也设冷却**（本容器源槽空豁免），已落地 | 2026-12-16 定案，见 §5.3 |

## §7 边界与明确不做

- 不改后端 `extractItem` / `insertItem` 契约，不承诺单次超 64。
- 不新增扫描器 / 注册表 / 生命周期挂点（见 §3）。
- 既定边界不动：标准 Container 桥接估算、swap 整栈准入、流体容量实测、耕地产出 / 桶 / 海绵
  产物按 `maxStackSize` 成型、虚拟存储守原版 64 栈（口径见 [slot-ops §4](../guides/slot-ops.md#4-设计稿要拍板的三件事模板-15-逐条过) 与 §6 负面清单）。

## §8 规则 → 验证入口映射

| 规则 | 验证入口 |
|---|---|
| 多批收敛、累计 ≤ `stackSize`、批数 ≤ 64、无丢货（差额 rollback 兜底） | 单测驱动 `executeTransfer` 多批；mock 超 64 源栈 + 钳 64 后端，断言批次数与搬运量；交互 / HANDLED 一次即止 |
| 隔离红线在多批下不回归 | 复用 `CrossContainerTransferFertilizeTest` 类夹具：多批后活物品仍不进通用插入 |
| 级联防护不回归 | 多批后 `transferredTargetSlots` 行为同现状（容器内已标记槽不再当源） |
| 超堆叠源端到端批量 | 真机复测（本机无 OpenGL，由真机环境兜） |
