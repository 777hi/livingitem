
回归全绿。最后扫一遍改动里有无遗留调试代码或占位标记。
# 审查结论：整体通过，可进入提交；有 2 处可选优化建议
## 一、改动概览
本次实现「方块容器可选按需调度」（配置 `block_containers.on_demand`，默认 `false`，沿用自动发现）：
- **服务端** `OnDemandBlockContainers`：登记/派发按需宿主，查看、工作、常驻（pin）三类状态；区块附件只存 working/pinned 宿主，BE 附件只存登记身份。
- **网络** 三个可选协议包：查询、设置常驻、状态回执；服务端凭当前菜单解析宿主，不接收客户端坐标。
- **客户端** `ContainerDemandSession`（请求编号/超时/回执配对）+ 活按钮空光标右键固定、常驻徽标与 tooltip；Mixin 拦截对应右键点击与释放。
- **管道** `processContext` 增加 `WorkResult`（WORKING/SETTLED/UNCONFIRMED）观测返回值，供按需调度判定静息。
- 配置、语言、文档、测试同步更新。
## 二、门禁与测试（已实跑）
| 检查 | 结果 |
|---|---|
| check_layers | ✅ 无新增基线违规（R1 存量 5 对，计数与基线一致） |
| check_mixins | ✅ 前缀/显式成员/排他注入器全过 |
| check_container_keys / stack_ops / icon | ✅ 通过 |
| doc_check | ✅ 19 项全绿（事件名单 77、配置翻译 20 键覆盖） |
| 新增/改动单测 | ✅ OnDemand 9、Session 3、Packet 3、Config 7、ChunkLoad 15 全过 |
| 既有回归 | ✅ 内容签名 5、静息后缀 6、上下文/槽位一致性等全过 |
## 三、已核实无误的关键点
1. **事件时机安全**：读 `ServerPlayer` 源码确认 `Open` 事件在 `containerMenu = menu` 之后发布、`Close` 在重置之前发布，`resolveDemandMenu` 的菜单身份校验不会误杀。
2. **双箱身份顺序一致**：菜单解析与上下文构造都走 `DoubleChestPositions.findHalves`，`processRegisteredAt` 的宿主身份比对不会因顺序错位误判。
3. **协议防作弊**：包体不含位置；常驻请求带服务端绑定的 token 与期望布尔值，服务端每次复核菜单、宿主、交互权限；握手用 `hasChannel` 检查可选通道。
4. **不强加载**：未就绪成员保留不判作废；只在 ticking 区块处理；不扫描全区块、不轮询未知库存。
5. **持久化口径**：仅 working/pinned 落盘，单纯查看不落盘；同址替换、拆合不继承旧身份（有专门回归）。
6. **配置语义**：`worldRestart` 开关只在 `Loading` 事件刷新静态字段，`Reloading` 不更新，测试覆盖了「重载不生效、重进才生效」。
## 四、问题与建议（均非阻断）
1. **接收器注册位置偏离惯例（建议对齐）**：`ContainerDemandStatePacket.registerClientReceiver` 写在 `LivingButton` 静态块，而项目既有模式（`SaplingUnsupportedPacket`、`CarriedUpdatePacket` 等）都在客户端构造器/ClientSetup 注册。功能可自愈——按钮实例化后首帧 query 会补状态，早到回执丢失无残留；但建议挪到 `LivingItemClient` 构造器，避免依赖按钮类加载时机。
2. **`open()` 容器一致性校验可提前（轻微）**：当前先 `enrollMember` 写 BE 身份附件、entry 入桶，之后才判 `player.containerMenu != menu` 并 return。该重入窗口在主线程同步路径下正常不会触发，残留 entry 也会在下拍复检退出、不落盘；若要更严谨，可把菜单一致性校验挪到 enroll 之前。
## 五、环境提醒（与本次代码无关）
本机命令行默认 **JDK 25**，而工程 toolchain 要求 **21**；直接 `./gradlew test` 会让测试 worker 以 exit 5 崩溃（连纯编解码测试都起不来）。需指定 JDK21 再跑，例如：
```powershell
.\gradlew.bat test -Dorg.gradle.java.home=C:\Users\AI-777hi\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2
```
CI 的 `./gradlew build` 全量兜底不受影响。
需要我顺手把接收器注册挪到 `LivingItemClient`，或调整 `open()` 的校验顺序吗？
我来审查当前工作区的改动。先并行查看 git 状态、任务列表和工作区记忆。
工作区有一批未提交改动，主题是「容器按需驻留/查询」性能优化（6 个新文件 + 21 个修改文件）。没有现成任务列表，我按审查流程建立任务并逐项推进。
核心改动是「按需容器调度」新模式：只有玩家打开/驻留的容器才 tick，避免全区块扫描。我继续读新增文件和其余 diff。
通读完毕。改动实现了一个可选的「方块容器按需调度」模式（默认关闭），并配套服务端登记/派发、客户端常驻按钮协议、配置与文档。现在跑六道门禁。
六道门禁全绿。现在跑编译和改动相关单测，确认无回归。
六道门禁全绿，相关 17 个测试全部通过。我继续深挖几个架构风险点（宿主顺序匹配、工作观察判据、权限入口复用），确认是否有隐患。
门禁与测试都通过了。我再确认一下是否有之前遗留的任务上下文，同时核对几处关键实现细节。
审查基本完成。我再核对一下历史上下文，确认没有遗漏的前序要求。
没有前序历史上下文。我做最后两项核对：空白字符检查，以及确认新增文件是否已被文档/门禁完整覆盖。
六道门禁与相关测试全绿，无空白错误。我再确认测试快照是否已覆盖新增的三个测试类，确保文档门禁的「全绿」口径与当前源码一致。
快照指纹与当前源码一致（doc_check 0 警告），新增测试已被计入 300 个测试类。所有检查通过。我更新任务状态并记录一条工作日志。
我继续做最后的针对性审查：注释铁律、遗留标记和事件线程。
所有针对性检查通过：无遗留 TODO，无点名其它模组。我更新任务状态并汇总结论。
我再按项目约定把这次审查结论记入工作日志，便于后续会话追溯。
审查完成。当前工作区的未提交改动是一个完整的**「方块容器按需调度」可选功能**（配置默认关闭），我逐文件通读后未发现需要返工的问题。
## 改动摘要
- **核心机制** `OnDemandBlockContainers`：方块容器只在「玩家开箱查看 / 仍有工作 / 右键活按钮设为常驻」时进入处理；区块加载、放置、破坏都不再触发整区块发现，也不强加载区块。双箱用规范身份与两半校验，同址替换不继承登记。
- **协议**：3 个可选网络包（查询 / 设置 / 回执），凭服务端令牌绑定当前菜单实例、期望布尔值，不按裸菜单 ID 翻转，客户端只接受最新请求的回执。
- **接线**：`LivingItem` 事件、配置 `block_containers.on_demand`（`worldRestart`）、两个区块/宿主附件、`WorkResult` 工作确认判据、GUI 常驻标记与中英文本。
- **配套**：专题设计稿 §3 从「待议」收口为「现行方案」，基础设施 / GUI / 事件线程 / 测试名录文档同步，changelog 已记一行。
## 架构审查（按 AGENTS.md 铁律）
- **设计铁律**：新机制有对应物——专题稿已论证自动发现模式省不掉方块实体遍历与能力查询开销，现有抽象不足；不是症状驱动补丁。
- **排查铁律**：权限用官方 `canInteractWithBlock` / `mayInteract`，菜单身份由槽的真实持有者证明，不信任客户端自报坐标或布局摘要首槽。
- **Mixin 铁律**：新增注入仅 `@Inject` / `@Unique`（带 `living_item$` 前缀），无排他注入器。
- **注释铁律 / 工程**：注释只述是什么与约束，无点名第三方模组，无遗留 TODO/FIXME。
## 验证结果
- 六道门禁全部通过（`check_layers` 的 11 条 R1 属既有基线、无新增）。
- `./gradlew test --rerun` 相关 7 个测试类全部通过，含新增的按需容器 / 网络包 / 会话三组测试。
- `doc_check` 全绿零警告（测试快照 2727 条、指纹一致，事件处理器 77 项已覆盖新增 3 个）。
- `git diff --check` 无空白错误。
改动**仍留在工作区未提交**——审查本身不改代码，是否提交由你决定。审查结论已记入 `.workbuddy/memory/2026-12-09.md`。若需要我按「一轮一笔」提交这批改动，告诉我即可。
我重新拉一遍最新 diff，看看这轮有没有新的变化。
这轮改动比上次大很多，核心是新增“按需加载容器”与 GUI 查询/固定会话。我先读主代码 diff，再单独检查新增文件。
静态审查已覆盖新增的按需调度、会话/网络包和 GUI 入口。现在跑新增测试与门禁，确认编译、分层和文档一致性。
审查完成。这轮核心是“方块容器按需调度 + 常驻/查询协议 + 活按钮入口”，默认关闭，整体结构完整；**未发现阻塞性逻辑缺陷**，新增测试与门禁全绿。
### 主要结论
1. **建议补服务端限流（最重要）**  
   **（历史记录：`ContainerDemandQueryPacket` / `ContainerDemandPinPacket` 已随 2026-12-10 准心快捷键方案退役。）** 旧协议每个请求都会进入 `resolveDemandMenu`，遍历菜单槽、校验区块/方块实体并做权限检查。客户端正常频率是 1 秒一次，但恶意客户端可以高频发包，可能造成主线程压力和回包放大。  
   现有 `ContainerMenuInfoRequestPacket.java:34-45` 已有“每玩家 10ms 限流 + 下线清理”，两个新包可直接复用同一套 `allowRequest`（同包可访问），或抽成共享限流器。
2. **按需关闭时客户端仍会发查询**  
   `LivingButton.java:175` 首次渲染就会发 `ContainerDemandQueryPacket`；而 `LivingItem.java:773` 只在按需模式开启时创建 view。模式关闭时服务端 `queryPin` 返回 null，旧的 `ContainerDemandStatePacket` 不发回包，客户端会在 5 秒超时后继续尝试。  
   不影响功能，但在自动模式服务器上属于无效流量。建议服务端在无 view/模式关闭时回一个 `canPin=false` 状态，或客户端改为仅悬停/右键时查询，或同步模式开关。
3. **双箱常驻权限距离建议确认**  
   `ContainerContexts.java:637` 用 `player.canInteractWithBlock(pos, 1.0)`，而原版 `Container.stillValidBlockEntity` 默认用 `4.0`。双箱远端半箱在菜单仍有效时，可能因这个更严格的 1.0 被拒绝。若目标是“原版交互权限”，建议统一到 `4.0` 或 `blockInteractionRange()`；若故意收紧则可在注释里写明。
4. **同拍“开箱 → 放入 → 关箱”后立刻停服的边界**  
   `OnDemandBlockContainers.java:157` 的最后一次复检 `pendingProbes` 只存在内存。若活物品放入后还没等到一次 tick 就关箱并停服，重启后该容器没有登记，活物品不会自启，直到再次开箱或设为常驻。  
   这与文档“查看本身不落盘”一致，但建议在文档明确“最终复检不跨重启”，或落一次 probe 级登记。
5. **术语小不一致（nit）**  
   docs/changelog 使用“常驻”，按钮语言文件使用“固定”（`text.livingitem.living_button.demand.*`）。建议统一，避免玩家和文档对不上。
### 验证结果
- 相关测试全部通过（当时）：`OnDemandBlockContainersTest`、`ContainerDemandPacketTest`、`ContainerDemandSessionTest`、`ContainerChunkCacheChunkLoadTest`、`GameplayConfigTest`，`BUILD SUCCESSFUL in 44s`。（后两者已随旧协议退役删除。）
- 六道门禁全绿；`check_layers` 的 R1 11 条是既有基线（脚本判定无新增），`check_mixins` / `container_keys` / `stack_ops` / `icon_resources` / `doc_check` 均通过。
- `doc_check` 读取的全量快照为 2727 条、failures=0 errors=0（2026-12-09T20:29:26）；本次我未重新跑全量 `./gradlew test`，只跑了上述相关测试类。