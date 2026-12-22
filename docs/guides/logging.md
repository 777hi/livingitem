# 日志约定

> 本文是模组内日志「写到哪、写到什么级别、高频怎么限频、排查怎么开 DEBUG」的唯一约定来源。
> 入口实现：`ModLog.java`（模块命名 logger）、`FailureThrottle.java`（限频）。
> 文档形态规约见 [docs/README.md](../README.md)。

## 目录

- [1. 默认能看到什么（NeoForge 载入器的 log4j2 配置）](#1-默认能看到什么neoforge-载入器的-log4j2-配置)
- [2. 级别约定（硬约束）](#2-级别约定硬约束)
- [3. 高频告警必须限频（FailureThrottle）](#3-高频告警必须限频failurethrottle)
- [4. Logger 入口：ModLog 是什么](#4-logger-入口modlog-是什么)
- [5. 文案与定位键](#5-文案与定位键)
- [6. 改日志代码前的自查](#6-改日志代码前的自查)

---

## 1. 默认能看到什么（NeoForge 载入器的 log4j2 配置）

NeoForge 载入器自带的 `log4j2.xml` 决定了默认可见性，写日志前先记住这几条：

- 控制台与 `logs/latest.log` 默认只收 **INFO 及以上**（`forge.logging.console.level` / `forge.logging.file.level` 默认 `info`）。
- `logs/debug.log` 由 `DebugFile` appender 收 **DEBUG 及以上**（默认 `debug`）。
- `Root level="all"`，且默认**没有**按模组 / 模块的 `<Logger>` 条目 ⇒ 本模组任何 logger 的 `isDebugEnabled()` 默认都是 `true`：DEBUG 调用会被执行并写进 `debug.log`。

由此推出两条硬约束：

1. **昂贵的诊断不能靠 `isDebugEnabled()` 省开销**（默认它就是 true）。遍历 / 拼长串的诊断要么用显式系统属性开关（例：`LivingWaxedCopperFunction` 的 `-Dlivingitem.debug.sensing=true`，先判开关再构造），要么只在操作触发点写。
2. 临时在控制台 / `latest.log` 看 DEBUG：加 JVM 参数 `-Dforge.logging.console.level=debug`（`latest.log` 同步看再加 `-Dforge.logging.file.level=debug`）。

**现役显式排查开关**（均为 JVM 系统属性，默认关闭；默认日志只留摘要 / 状态变化 / 异常分支）：

| 属性 | 打开后的输出 |
|---|---|
| `-Dlivingitem.perf.detail=true` | `PerfMetrics` 60 秒报告从默认两行摘要（`[Tick]` + `[PerfSummary]`）切为完整分节明细（原 `[TickPhases]` / `[SlowContainers]` / `[Phases]` 等全部行） |
| `-Dlivingitem.debug.discovery=true` | `ContainerChunkCache` 逐条容器发现 DEBUG（Load / 卸载 / ticket / 扫描命中 / 无容器 / 待重扫轮转）；默认只在 `PerfMetrics` 摘要里给窗口计数，持续未就绪走限频 WARN |
| `-Dlivingitem.debug.stress=true` | `StressOutputManager` 每次 `apply` 的应力输出 DEBUG；默认仅 netStress / rpm / suCapacity / beType 变化时打一条 |
| `-Dlivingitem.debug.sensing=true` | `LivingWaxedCopperFunction` 应力感应诊断 |

性能日志看不懂时，管理员可执行 `/livingitem debug perf` 导出离线单文件 HTML 报告（最近 1 小时窗口趋势 +
当前窗口明细，浏览器直接打开；不启动 HTTP 服务、不联网），输出到 `logs/living_item/perf/`；聊天栏里的
路径可点击（集成服直接打开，专用服点击复制路径），报告头会显示导出时的窗口状态与诊断开关（`captureContext`）。
字段与页面说明见 [living-item-infrastructure.md §10.1](../system-design/living-item-infrastructure.md#101-perfmetrics)；
完整排查流程（采集包 → 报告分诊 → 结论归档）见 [performance-triage.md](performance-triage.md)。

自定义 log4j2 配置时，按模块调级 / 静音的锚点是 logger 名 `living_item.<模块>`（见 §4，例如 `<Logger name="living_item.container" level="warn"/>`）。

## 2. 级别约定（硬约束）

| 级别 | 写什么 | 反例（不该用它） |
|---|---|---|
| ERROR | 数据可能已不一致、必须人工核查；隔离异常的首条完整栈 | 正常拒绝、可自愈的瞬时失败 |
| WARN | 异常 / 违约 / 降级（容器后端少收、源槽写回不符、配置条目被跳过） | 正常分支、正常拒绝（目标满 / 过滤拒 / 早退） |
| INFO | 稀有且管理员需要看到的事件：启动指纹、配置加载结果、数据迁移成功、玩家可感知的大动作 | 玩家常规操作、逐槽 / 逐 tick 细节、可无限触发的动作 |
| DEBUG | 正常路径与诊断细节 | 高频且构造昂贵的日志（应走显式开关，见 §1） |

判据：**正常游玩一小时会出现多少次？** 逐 tick / 逐槽的只能 DEBUG 或走 §3 限频；正常拒绝 / 早退只能 DEBUG。

**特例（已拍板，摘要常开 / 明细按需）**：`PerfMetrics.printReport` 的 60 秒 INFO 报告是刻意常开的仪表盘，但默认只打两行摘要（`[Tick]` 总账 + `[PerfSummary]` 紧凑摘要，含领域开销 `domains` top3）；完整分节明细加 `-Dlivingitem.perf.detail=true` 才输出（含 `[Domains]` 领域聚合行 / `[BlockScanPhases]` 方块扫描拆解行）。`[SlowContainer]` ≥50ms 即时 WARN 与 `FailureThrottle` 告警不受开关影响。字段与读法见 [living-item-infrastructure.md §10.1](../system-design/living-item-infrastructure.md#101-perfmetrics)。

**丢必留痕（不可删、不可降级、不可静默）**：数据可能已经不一致的 ERROR 路径 —— `ContainerContext.ROLLBACK_LOGGER` 的回滚 / 恢复失败、`SlotAccessor.ROLLBACK_LOGGER` 的 rollback lost、`PortalItemTransfer` 的交付状态不确定 / 源恢复失败、活活塞 `undo` 失败、活树苗返还失败。判据：**删掉或降级它，会不会让一次数据事故变成静默？** 会 ⇒ 不许动。接入 §3 限频不算降级（同 key 首条仍完整打印）。

## 3. 高频告警必须限频（FailureThrottle）

正常游玩可能反复触发的 WARN 一律走 `FailureThrottle.warn(key, format, args)`，不允许裸 `logger.warn`：

- 语义：同 key 60 秒窗口内只打**首条完整消息** + 计数；窗口外再报时附带「上次报告后同 key 抑制 N 次」；每 5 分钟一行汇总；每张表最多 256 个 key（LRU 淘汰）。
- 异常隔离走 `FailureThrottle.report(key, exception)`（ERROR + 完整栈）。告警与异常**分表**：告警 key 再多也不能挤掉异常 key（异常首条带完整栈，被挤掉等于丢排查线索）。
- `key` 必须带定位键：`warn.<操作>:<容器缓存键>:<槽位>`（或 `<访问器源>><目标>:<物品>:<种类>`）。**不能全服共用一个 key**（丢失定位），也不能不带限频裸打（玩家可刷屏 / 写爆日志）。
- 接入点以 `grep "FailureThrottle.warn("` 为准；新写的高频 WARN 不接入限频即视为隐患。
- 语义回归：`FailureThrottleTest` 锁窗口抑制 / 窗口后再报 / 告警与异常容量隔离 / 停服清理登记；改限频器必须跑它。

`ModLog` 与 `FailureThrottle` 的分工：`ModLog` 管「写到哪个 logger」，`FailureThrottle` 管「同一条高频消息打几次」。

## 4. Logger 入口：ModLog 是什么

`ModLog` 只是 7 个**固定名字**的 SLF4J Logger（`living_item.perf` / `.teleport` / `.container` / `.map` / `.ender` / `.mixin` / `.general`），**没有封装、不改变 appender / 级别行为**。对照 `LogUtils.getLogger()`（Mojang）：它用 StackWalker 取调用类，logger 名 = 调用类全名。

两者的实际差别：

1. **名字稳定性**：类改名 / 移动 ⇒ 类名 logger 跟着变；`ModLog` 的名字不动。
2. **按模块过滤**：`living_item.container` 可一行配置覆盖整个容器 / 传输子系统；类名 logger 要逐类列。
3. **日志标签**：`latest.log` 的 `[%logger]` / 控制台的 `[%c{2.}]` 显示的名字不同（模块名短且稳定 vs 类名末段）。
4. 默认配置没有 `living_item.*` 条目 ⇒ 不改配置时两者输出行为相同，差别只在名字与可配置性。

约定：

- 新代码用 `ModLog.<模块>`：容器 / 传输 / 槽位操作 → `CONTAINER`；性能 → `PERF`；传送 → `TELEPORT`；末影箱 / 通道 → `ENDER`；地图 → `MAP`；Mixin 调试 → `MIXIN`；生命周期 / 配置 / 通用 → `GENERAL`。
- **例外**：测试按类名挂 Appender、依赖 `LogUtils.getLogger()` 名字的类不可换成 `ModLog`（如 `ContainerEnergyCapabilityTest` 挂 `ContainerEnergyStorage` 的类 logger，换名会让测试静默失配）。
- 存量 `LogUtils.getLogger()` 不强制一次性收口：动到哪个文件、且它属于明确模块时顺手收敛；纯为统一而统一没有行为收益。
- 正常成功路径的逐次明细降为 `TRACE`（默认 `debug.log` 的 DEBUG 级 appender 不收录）：`LivingEnderChestAccessor` 的提取 / 直插成功行走 `ModLog.ENDER.trace`，异常与丢弃分支仍为 DEBUG，`rollback lost` 仍为 ERROR。

## 5. 文案与定位键

- WARN / ERROR 必须能回答：哪台容器（容器缓存键或维度 + 坐标）、哪个槽、期望什么、实际什么。
- 物品用稳定 ID + 数量；**不要** `getHoverName()`（随语言本地化）或整栈 `ItemStack.toString()`（组件 / NBT 能拉出几 KB）。
- 不用 `System.out` / `printStackTrace`（当前 0 处，保持）：只走 logger。
- 常规消息用 SLF4J `{}` 占位，不提前拼串；但要记住 §1 —— 默认 DEBUG 也会执行构造。

## 6. 改日志代码前的自查

1. 级别符合 §2？正常分支 / 拒绝 / 早退有没有被写成 INFO / WARN？
2. 正常游玩会不会高频？高频 WARN 是否走 `FailureThrottle.warn` 且 `key` 带定位键？
3. 「丢必留痕」的 ERROR 有没有被降级、删除或改成只计数？
4. logger 选择符合 §4？尤其别碰测试按类名挂 Appender 的类 logger。
5. 改 `FailureThrottle` → 跑 `FailureThrottleTest`；改文档引用 → 跑 `python tools/doc_check.py`。
