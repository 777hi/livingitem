# 性能日志排查指南

> **一句话**：先看离线性能报告和摘要日志，分层定位到「整服 / 模组 / 领域 / 公共路径 / 单个容器」；每轮以「证据 → 结论 → 下次复测看什么」收尾。
>
> 日志怎么写 / 怎么开 DEBUG 见 [logging.md](logging.md)；报告字段与 `[PerfSummary]` 口径见 [living-item-infrastructure.md §10.1](../system-design/living-item-infrastructure.md#101-perfmetrics)。

## 目录

- [1. 采集包怎么给](#1-采集包怎么给)
- [2. 分诊顺序](#2-分诊顺序)
- [3. 读数口径与常见误读](#3-读数口径与常见误读)
- [4. 结论怎么落](#4-结论怎么落)

---

## 1. 采集包怎么给

**默认先给两样 + 一句场景**，不需要额外开 JVM 参数：

- `/livingitem debug perf` 导出的 `logs/living_item/perf/livingitem-perf-*.html`（单文件；集成服聊天栏路径可点击打开，专用服点击复制服务器本机路径）。
- `latest.log`（默认 INFO 日志，含每 60 秒的 `[Tick]` / `[PerfSummary]`、`[SlowContainer]` 即时 WARN 与限频告警）。
- 场景说明：发生时间点、当时在做什么（例如「随机传送后连续切维度」「某活漏斗传输慢」）、最关心的现象（TPS / MSPT 尖刺 / 单个容器慢 / 容器发现异常 / 传输吞吐）。

只有以下情况才附额外文件：

| 额外附件 | 什么时候需要 | 注意 |
|---|---|---|
| `debug.log` | 排查容器发现 / 应力输出 / 涂蜡铜感应等专项，需要逐条 DEBUG | 默认会收别的模组 DEBUG，常达几十 MB；只附专项复现时段，并注明开了哪个开关 |

现役专项 JVM 开关（均为 `-D` 参数，默认关）：

| 场景 | 开关 | 打开后看什么 |
|---|---|---|
| 60 秒报告明细不够 | `-Dlivingitem.perf.detail=true` | `[TickPhases]` / `[SlowContainers]` / `[Domains]` / `[FunctionTime]` / `[Phases]` 等完整分节 |
| 容器发现 / 待重扫队列 | `-Dlivingitem.debug.discovery=true` | 逐条 Load / 卸载 / ticket / 扫描 / 判空 / 待重扫轮转 DEBUG；默认只看摘要与限频 WARN |
| 应力输出变化 | `-Dlivingitem.debug.stress=true` | `StressOutputManager` 每次 `apply` 的明细 |
| 涂蜡铜应力感应 | `-Dlivingitem.debug.sensing=true` | 每 20 tick 的发电机感应诊断 |

报告头和 JSON 的 `captureContext` 会记录导出时的窗口状态与上述开关值；如果它显示关键开关没开，先按对应开关复现一轮，不要拿缺数据的日志硬猜。

## 2. 分诊顺序

按下面顺序看，大多数问题在报告里就能分层：

1. **整服 vs 本模组**：先对比 `serverAvg` 与 `oursAvg`。整服高、本模组占比低时，先怀疑外部负载（新区块生成 / 随机传送 / 实体与自然刷怪 / 区块保存卸载等），不要先改模组；本模组的报告只负责本模组耗时，不能替外部负载归因。
2. **选对窗口看趋势**：确认当前是「已结算」还是「进行中」窗口；只有几 tick 的窗口均值噪声大，不宜直接与完整 60 秒窗比较。看 P99 / Max 区分偶发尖刺和持续升高，并对照场景时间点选窗口。
3. **领域性能 + 公共 / 未归属**：领域表只聚合「功能 tick + 容器级数据 tick」。先看哪个领域占已归属耗时的比例高，点开领域行看成员功能；同时看「公共 / 未归属」——它包含扫描、缓存快照、玩家背包同步、发现队列以及 `sapling` / `enderFlush` / `explosion` / `hostFlush` 等公共阶段，领域相加不等于整个模组。公共占比高时回到顶层阶段 / 容器内部阶段定位；`blockScan` 重时直接看“blockScan 拆解”面板，区分缓存维护 `maintain`、区块遍历、能力查询 `capability` 与容器处理 `processContainerAt` 内部（静息探测 / 扫描 / 功能 tick / 容器级数据 / 写回）。
4. **慢容器 / 传输 / 发现**：`[SlowContainers]` 和 `[SlowContainer]` 的 `cacheKey` 能精确到某个容器；传输看 `transferReasons` 的收口原因分布；容器发现看 `enq / retry / hit / noContainer` 计数、待重扫告警（整拍无扫描/剔除进展持续 10s 才报）以及移出缓存 WARN 的 `BE数`（`0` = 区块已无方块实体，`>0` = 存在 BE 但能力查询均返回 null）。
5. **给出事实与不确定性**：先列已经看到的数值、时间线，再列还不能判定的部分和下一次需要补的证据；有疑点宁愿记待办，不要用「应该 / 通常」补齐结论。

## 3. 读数口径与常见误读

| 读数 | 实际口径 | 常见误读 |
|---|---|---|
| `[Tick]` / 概览的每拍耗时 | `onServerTick` 窗口内平均 / P99 / 最大；含 `PerfMetrics` 埋点自身开销；`oursShare~` = 与同窗口 `serverMsptAvg` 的近似占比 | 把 `oursShare~` 当精确归因百分比；首拍没有上一拍 MSPT 样本时 `serverMspt` 为空 |
| `livingItems` / `domains.slots`（槽位次） | **窗口内每拍、每功能匹配槽位数累加**（槽位·tick）；除以窗口 `ticks` 才是平均活跃槽位/拍；同一物理槽命中多个功能会在各功能 ID 下分别计数 | 把「几万槽」当瞬时槽位数；单拍真实槽数看 `[SlowContainer]` 的 `livingSlots` |
| 领域性能 | 仅包含功能 tick + 容器级数据 tick + 槽位次；公共扫描 / 快照 / 玩家背包 / `sapling` / `enderFlush` / `explosion` / `hostFlush` / 工具事件等不在领域内，归「公共 / 未归属」 | 把领域总和当成模组总耗时；忽略公共 / 未归属 |
| blockScan 拆解 | 只统计世界方块容器扫描：`maintain` / `traverse` / `chunk_loop` / `capability` / `container_total` 及容器内部子项；主动扫描下子项近似加总为 `blockScan`，按需模式只覆盖能力查询与容器处理，剩余显示“外层其余”；子项含埋点自身开销 | 把 `container_total` 当成全部容器（不含玩家背包 / 实体 / 掉落物，那些看 `[Container]` / 容器内部阶段）；把“容器其余 / 外层其余”当成漏统 bug |
| 窗口与计数 | 每 60 秒结算一个窗口，内存最多保留最近约 1 小时；导出时再加一个「进行中」窗口；旧版报告缺字段时页面会显示「旧版报告不包含该字段」 | 把短窗 / 进行中窗口的累计计数当稳定基线 |
| `latest.log` vs `debug.log` | 默认 `latest.log` 只收 INFO 及以上；`debug.log` 收 DEBUG 及以上且包含其它模组 | 把 `debug.log` 里的外部模组报错当成本模组问题 |

## 4. 结论怎么落

每轮排查结束时固定收敛成三类，避免聊天记录里散落：

- **可立即小修**：最小改动 + 守卫测试 + changelog 一行，跑六道门禁；不在日志轮里夹带未经讨论的大改。
- **待探讨 / 待复现**：写进 `docs/TODO.md` 或 `docs/buffer/`，必须带三样：证据（时间 / 数值 / 日志行）、当前为什么不能定性、下次需要怎么采（开关 / 采样时间 / 关注的字段）。
- **真机复测清单**：写清下一次怎么跑、看什么算通过。例如「复现移出缓存 WARN 时加 `-Dlivingitem.debug.discovery=true`，看新 WARN 的 `BE数` 是 0 还是 >0」。

写结论和注释时区分**用户确认 / 真机实测 / 实现假设**，不要把临时假设写成「已拍板」的历史规则；文档与代码不一致时以代码为准，顺手修正文档。