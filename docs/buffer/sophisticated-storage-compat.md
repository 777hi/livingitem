# 精妙存储容器兼容议题

> 状态：探讨中 —— 未实施的修复议题，不是现状或执行授权。
> 现象排查与候选修法均待实机分叉确认；定案后规则进主域 tech / system-design，未实现需求由 TODO 登记。

## 1. 议题现象

两条相关现象，先分开记录，修法不共用：

- **A. SS 双箱（拼合大箱子）**：活物品在 SS 拼成的大箱子里，归属解析、容器身份、跨箱传输、拆半清理疑似不生效。
- **B. 升级道具转换**：用 SS 的升级道具把原版大箱子转成 SS 箱子后，箱内原本在跑的活物品停止 tick。

## 2. 源码已核实的事实

### 2.1 SS 升级替换 BE 的方式

升级路径在第三方源码 `libs/src/SophisticatedStorage-1.21.x`（可选、被 gitignore）：旧 BE 被
`removeBlockEntity` → `removeBlock` → `setBlock` → `setBlockEntity` 整体销毁重建，物品逐槽读出再塞回新 BE；
双箱最后走 `joinWithChest` 合并搬物。

### 2.2 本项目监听的事件都不被触发

本项目容器重扫入队挂在 `EntityPlaceEvent` / `BreakEvent`；容器级附件迁移挂在
`BlockDropsEvent`（搬出）与 `EntityPlaceEvent`（搬入）。已读反编译 `Level.java` 核实：
直接 `setBlock` / `removeBlock` 不 post 这两个事件；NEForge 1.21.1 也没有覆盖「BE 被第三方整体替换」的通用事件类。

### 2.3 双箱结构事实

SS 自有箱子 BE **不继承原版 `ChestBlock`**；双箱两半中物品与升级全部并入主箱 wrapper，
副箱外部物品面转发到主箱 BE。BE 上有公开的主箱定位入口（`getMainPos()` / `getMainChestBlockEntity()`）。

## 3. 已排除的硬候选（源码依据，避免重复排查）

| 候选 | 排除依据 |
|---|---|
| 活物品组件在搬运中丢失 | 活物品判定只看栈上的 `IS_LIVING` 组件；SS 塞栈走分区器，不清洗组件 |
| 能力面缓存了旧 BE 的 handler | NEForge 实时能力查询不缓存返回对象；本项目也未使用 `BlockCapabilityCache` |
| 扫描管道按容器类型白名单拦截 | 扫描只判物品面非空；规则表只决定列数，不做准入 |
| 新容器首拍被静息闩锁跳过 | 新 entry 的闩锁默认未结算，首拍必走完整管道 |
| 塞栈时被改写成空栈 / 剥离数据 | 分区器 `setStackInSlot` 原样存栈，未做组件裁剪 |

## 4. 缺口与候选修法

### 4.1 缺口一：升级后区块未重新入扫描（对应现象 B，全停路径，待证实）

**根因**：BE 被第三方整体替换，放置/破坏事件都不发，待重扫队列不入队。现有发现缓存若因
替换那一拍能力面短暂取不到而误判无容器，区块被踢出后没有事件再把它找回来。

**现有抽象**：`ContainerChunkCache` 已有「未就绪留队尾重试」的重扫门；缺的只是一个供联动层调用的入队口
（当前 `schedulePendingRescan` 为私有）。

**改动层**：核心暴露入队口；compat 层挂 SS 升级方法的注入点，成功后对涉及位置入队重扫。

**待决议点**：
- 升级那一拍新 BE 能力面是否真有短暂空窗；若主循环每 tick 重扫 chunk 内 BE 已能扫到新 BE，本缺口可能不成立。
- 注入点选在升级项外层方法（覆盖原版→SS 与 SS 升档两条 definition）还是 definition 内部。

### 4.2 缺口二：双箱身份只认原版箱子（对应现象 A）

**状态：已落地并实机复核通过（2026-12-05）** —— 核心 `DoubleChestResolvers` 注册口 + 原版兜底已就位，compat 已注册 SS 拼合双箱解析。00:29 体检：两半合并为一个上下文，键 `chest_9_71_14_9_71_13`，LEFT/RIGHT 两半位置反查都指向本键，槽位追踪归并到同一条目（`slot51 hopper`）。

**根因**：半箱位置查找与拆半清理硬编码原版 `ChestBlock`，SS 箱子恒返回空。四处复用同一逻辑：
扫描合并、跨容器传输、viewer 位置集合、拆半附件清理。

**现有抽象**：项目已有第三方来源注册口的成熟模式（物品形态容器来源、菜单槽位归属解析器）。
双箱半位解析应照此做成接口链，原版实现保留为默认兜底，SS 实现放 compat 层。

**改动层**：核心定义解析接口与注册口；`DoubleChestPositions` / `ContainerDrops.otherChestHalf`
改走接口链；compat 提供 SS 实现（反射调 BE 主箱定位入口）。

**否决的替代**：在核心判断里 instanceof SS 类型 —— 违反分层，核心不认识第三方类型。

**已定口径（非开放决策）：**
- 拆半守恒沿用 A6 定案（2026-10-27）：容器级状态不分摊、不复制，拆半后清存活半、重新开始；流体 / 门户 / 相位均按此口径，SS 双箱接同一清理路径，不另选口径。
- 副箱位置进位置反向索引：沿用现状，`indexPositions` 遍历全部关联位置登记，两半都进。

**复核记录（2026-12-04）：**

复用点全清单——经工具类 `DoubleChestPositions.find` 自动受益（切委托即可，无需逐个改）：
- `ContainerLivingItemHandler.findDoubleChestPositions`（扫描合并上下文）；
- `CrossContainerTransfer:85 / 152`（跨箱传输候选邻居面）；
- `LivingItem.runtimeContainerPositions:558`（viewer 位置集合）；
- `ContainerContexts:175`（菜单反查双箱上下文）。

直接读 `ChestBlock.TYPE`、需改走注册口：
- `ContainerDrops.otherChestHalf`（拆半附件清理）；
- `PortalDataMigration:103 / 165–168`（门户数据拆半清理）。

不属本次范围（勿混进来）：
- `BuiltInContainerLayouts:62`（BE 类型布局识别）——布局 / 缺口四范畴；
- `SophisticatedStorageAdapter:126`（归属判定挡 SINGLE 双箱）——缺口四；
- SS linked storage（储物架 / 控制器链接）——另一套结构，resolver 只处理 `TYPE≠SINGLE` 的拼合双箱。

已核实源码事实：
- 副箱 `getExternalItemHandler` 转发主箱 BE，两半共享同一主箱 inventory handler 实例；
- SS BE 公开入口 `getMainPos()`（LEFT→对面 RIGHT，其它→自己）、`getMainChestBlockEntity()`；块状态复制原版 `ChestBlock.TYPE`；
- 本项目扫描双重去重：handler 实例 IdentityHashMap + 容器键 HashSet。

方案副作用复核：
- 上下文合并：两半 positions / BE 合进一个上下文，handler 两半共享主箱实例，口径一致；
- 位置索引：`indexPositions` 遍历全部关联位置登记，半位修好后两半自动进索引，沿用现状；
- 条目归并：旧副箱影子条目靠 TTL 回收 + 索引覆盖自愈。

实现注意：
- 注册口「首非空胜出」；SS resolver 对非 SS 箱必须返回空，回落原版兜底；
- 注册口留 `clearForTest()` 测试夹具（同款 `ItemFormContainers`）；
- 实机需核对 SS 双箱 inventory handler 槽位顺序与两半对应关系，避免合并上下文后槽位映射错位。

**补充修复（2026-12-04，GUI 反查同源同键）：**
`ContainerContexts.resolve` 模组容器分支原先把归属解析出的多个半位逐个拆成单位置上下文，双箱键只含一个半位、与 tick 双箱条目键对不上 ⇒ 活桶倒水落到副本、下一 tick 被覆盖。改为收集全部解析位置与 BE 整体构造上下文，与 tick 路径同源同键。

### 4.3 缺口三：容器级数据在 BE→BE 转换中不迁移（对应现象 B 的容器级状态丢失）

**根因**：现有 `ContainerHandoff` 通道的载体是物品栈（宿主 ⇄ 物品）；SS 升级是旧 BE → 新 BE，
中间不过物品，现有四时机用不上。旧 BE 附件随销毁蒸发，新 BE 没有回填。

**现有抽象**：流体、相位、传送门三个领域已注册 Mover；迁移内核与事件路径共用一份实现。
候选方向是给 Handoff 补一对宿主到宿主的直迁时机，HEAD 捕获旧 BE、RETURN 搬进新 BE，
领域 mover 复用现有数据内核，避免两条路径语义分叉。

**约束**：迁移时内存表与 BE 附件必须同时写 —— 只写附件会被下 tick 的回写空对象覆盖
（现有流体迁移文档已记这条教训）。是否迁移仍由各领域自己的 `contentRetaining` 判据决定，通道不判断。

**否决的替代**：核心扫描管道按「同位置旧键 → 新键」兜底回填。理由：核心层不该感知第三方 BE 替换；
双箱键形会变（两段坐标 → 单段坐标），位置对不上；也与现有事件驱动迁移口径不一致。

**待决议点**：
- 直迁时机挂在升级注入点，还是另找通用的 BE 替换钩子。
- 升级前后 cacheKey 不同（双箱键形变）时，内存表旧条目由现有 TTL 回收，还是直迁时显式作废。

### 4.4 缺口四：adapter 把双箱排除在 GUI 归属之外（对应现象 A，附带项）

**状态：已落地并实机复核通过（2026-12-05）** —— 补 SS 存储菜单级位置解析器；放开 CHEST 双箱判定（不再要求 `SINGLE`）；白名单补 LimitedBarrel；逐槽解析返回双箱两半位置。实机：活物品正常 tick、活桶倒水 / 汲水正常，体检无 DENY、无异常栈。

**根因**：兼容层归属判定对 CHEST 类型要求 `ChestType.SINGLE`，双箱主箱被挡；类型白名单也未覆盖
注册了物品面的其它 SS 容器。

**改动层**：compat 层内部修正 —— 双箱归属解析到主箱位置；白名单补齐有物品面的容器类型。

**边界**：本项只修 GUI 归属、动作审批、放置态列数布局，不影响世界 tick 链路，与前三项分开提交。

**补充修复（2026-12-04，动作鉴权位置口径）：**
倒水 / 汲水 action 在执行 handler 前先走 `MenuActionAccess.check`。adapter 身份比对原先把双箱上下文关联位置硬比成宿主单位置列表（`List.of(hostPos)`），两半位置必然不等 ⇒ 双箱被 DENY、handler 不执行；单箱位置列表正好是单位置，所以单箱能倒、双箱不能。改为按 `halvesOf` 解析出的半位全集比对，与归属解析同源同序。此断点在归属解析上下文构造修好之后才暴露：ctx 已是非 null 的双位置上下文，卡在鉴权这道闸。

**补充修复（2026-12-05，双箱布局列数取主箱合并视图）：**
体检发现 108 槽大箱被 tooltip 算成 9×12（应为 12×9）。布局解析按 LEFT→RIGHT 顺序逐半 BE 问列数，首个非零值胜出；副箱拼合后只清栈不缩槽（`moveStacksToMain` 仅 `setStackInSlot EMPTY`），wrapper 保留拼合前基础档（≤81 槽推 9 列），先返回 9 列，主箱 108 槽 12 列被跳过。adapter 取列数前先经 `getMainChestBlockEntity()` 转发到主箱 BE，再按主箱合并 wrapper 推列数；体检命令补输出布局列 / 行 / 来源与逐半 BE 来源列数，便于实机复核。静态依据：`StorageWrapper.getNumberOfSlotRows()` 按自身 `numberOfInventorySlots` 算、不转发主箱；副箱该行口径与自身基础档 handler 一致，故副箱 grid 校验能通过并给出 9 列。

## 5. 实机分叉确认（动代码前先做）

以下观察用来区分「整个容器没被扫到」还是「扫到了但容器级状态丢失」，两者修法不同：

1. 不 tick 的是哪类活物品：纯物品级（工具 / 武器 / TNT / 地图）还是容器级（流体 / 水车 / 红石 / 红电 / 相位）。
2. 打开新 SS 箱子 GUI：活物品是否还在槽里，tooltip 状态 / 图标是否还在。
3. 诊断输出：`/livingitem debug monitor on`、`/livingitem debug container`、`/livingitem debug cache`、
   `/livingitem container inspect`。
4. 补充环境：升级的是单箱还是双箱；箱子内装了哪些 SS 升级件。

## 6. 讨论与落地顺序（候选）

1. 先实机分叉，确认现象 B 属于缺口一还是缺口三（或两者）。
2. 缺口一：改动最小，先解决「全停」。
3. 缺口二：双箱解析注册口 + SS 实现。
4. 缺口三：宿主直迁时机。
5. 缺口四：adapter GUI 修正。

> 未实现需求在定案后登记 TODO；定案结论沉淀到对应主域 tech / system-design，本稿按 buffer 维护判据分流。

## 7. 首轮实机日志记录（存档「活树苗」，21:16–21:17）

### 7.1 日志里能确认的

| 观察 | 日志证据 | 对应缺口 |
|---|---|---|
| SS 存储菜单 viewer 归属降级 | 21:17:00 `StorageContainerMenu 没有注册位置解析器`。`registerStorage()` 只把 adapter 挂到逐槽解析器（SLOT_RESOLVERS），菜单级解析器（MENU_RESOLVERS）没有 storage 实现；背包走的是 `registerMenuResolver` | 缺口四（实锤；仅 GUI 归属 / 动作审批，不影响世界 tick） |
| 容器身份键分裂、位置索引挂在旧键 | 21:17:07 体检：当前 ctx 键 `chest_9_71_11`（单段坐标），位置反查 9,71,11 指向旧两段键 `chest_9_71_12_9_71_11`；旧条目尚未回收 | 缺口二（直接后果在内存表实测可见） |
| 新容器已进入扫描管道 | 同条体检：聚合条目=有、盖章 34.9s、待重扫=false、ticking=true | 缺口一（全停路径）暂无日志证据 |

### 7.2 日志不能确认的

- **缺口三（BE→BE 附件直迁）无直接证据**：日志里没有升级动作本身的痕迹。21:16:32 两条 `moveIn 早退：宿主未声明 contentRetaining（ChestBlockEntity）` 来自放置路径（`EntityPlaceEvent`）；按现行口径普通箱子非潜影盒、不迁移附件，这条早退是预期行为，不是升级路径证据。
- **停掉的是哪类活物品无法归位**：perf 21:16:55 显示 bucket=681、hopper=460 在被调用，但这些大概率在玩家背包或其它容器，不能算到 9,71,11 这个 SS 箱子头上；该 SS 箱条目槽位追踪=无、却残留 portal 容器级数据。
- **跨容器传输失败率 92%**（success 22 / fail 265）：失败原因未在日志拆分，是否由缺口二（双箱漏面、找不到对面半箱）导致待查。
- monitor 日志 0 字节：monitor 21:17:22 才开启、21:17:43 退出，没赶上事件，里面没有条目。

### 7.3 下一轮需要补的观察

1. 升级后停掉的是物品级活物品（漏斗 / 工具 / 武器 / TNT / 地图）还是容器级（流体 / 水车 / 红石 / 红电 / 相位 / portal）。
2. 打开升级后 SS 箱子 GUI：活物品是否仍在槽内，tooltip 状态 / 图标是否还在。
3. 对着升级后箱子跑 `/livingitem debug container`：聚合条目、槽位追踪、位置反查分别指向哪个键。
4. 升级的是单箱还是双箱；箱内装了哪些 SS 升级件。

### 7.4 第二轮日志观察（21:19–21:28）

- 21:27:53 体检 9,71,11：旧两段键条目已被 TTL 回收，位置反查改挂本键；条目聚合=有、盖章 54.1s、待重扫=false、ticking=true；**槽位追踪仍=无**，容器级数据=[无]。
- 本轮没有打开 SS 存储 GUI，故未再出现菜单解析器 miss；全程无容器扫描异常、无异常栈。
- 跨容器传输成功率长期 0.0%–2.7%（如 21:23 0/2634、21:26 18/3600、21:27 0/3577）。传输失败代码路径不落原因日志；是否与缺口二相关未证实，也可能是布置朝向 / 邻居无容器导致，暂不归咎 SS。
- 升级动作本身在两份日志里都没有痕迹（SS 升级方法不打日志，本项目也尚无注入点），缺口一 / 缺口三仍无法从日志证实或排除。

### 7.5 第三轮日志观察（21:31）

- 21:31:37 体检 9,71,11：条目聚合=有、盖章 277.5s、ticking=true、待重扫=false；槽位追踪=无、容器级数据=[无]、反查本键。
- 21:31:29 `dump_inventory` 只 dump **玩家背包**（树苗 / 桶 / 漏斗 / 骨粉等大量 `[L]`，另有 `stack_upgrade_tier_5`、`basic_to_iron_tier_upgrade`）；perf 的 sapling / bucket / hopper 计数对应背包这些活物品，不能归到 9,71,11 箱子。
- **诊断盲区（本轮已补）**：原先命令都不输出容器槽内物品——`dump_inventory` 读玩家背包，`container inspect` 只给容器 ID / 槽位 / 列数 / 规则来源，日志层面看不到 SS 箱子内部。`/livingitem debug container` 已扩为全量体检：宿主 BE 类型/类名、能力面槽位、身份半位、管道条目、逐槽物品清单（空槽折叠）、菜单归属一次出齐，下次测试对着升级后箱子跑这条即可分流。
- Transfer 成功率仍长期 0.0%–0.7%；失败代码路径不落原因，是否与缺口二相关未证实，暂不归咎 SS。

### 7.6 第四轮日志观察（22:00，全量体检首跑）

体检对象 9,71,11（SS 拼合大箱半箱）：

- **BE**：`sophisticatedstorage:chest`（`net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity`），`chestType=RIGHT`。
- **能力面**：存在，handler 108 槽。
- **身份**：关联位置仅 `[9,71,11]`；**双箱半位 `find=[]`**（缺口二实锤：SS 块类不继承原版 `ChestBlock`，半位查找直接返回空）。
- **管道**：聚合条目=有、静息闩锁=未结算（完整管道）、盖章 1.8s、**活物品槽位追踪=无**、容器级数据=[无]、反查本键。
- **槽内清单**：`slot[53]: dirt x64`；**`slot[65]: hopper x1 [L]`**；空槽 106 个。

**本轮已排除的环节：**
- 不是能力面取不到（存在、108 槽可读，清单能读出 dirt / hopper）；
- 不是组件被洗（`[L]` 在，`isLivingItem` 通过）；
- 不是功能 `canApply` 不认（漏斗 `canApply = is(HOPPER) && isLivingItem`，纯类型+组件、不看容器；结果按 Item 缓存，同物品在别处能跑）；
- 不是静息快路径跳过（闩锁未结算、走完整管道）。

**SS 源码核实（`ChestBlockEntity` / `StorageBlockEntity`）：** 副箱 `getExternalItemHandler(side)` 转发到主箱 BE；主箱 `side=null` 返回 `getStorageWrapper().getInventoryForInputOutput()`。即两半取能力面拿到的是**同一个主箱 inventory handler 实例**。本项目 `processBlockEntities` 按 handler 实例 IdentityHashMap 去重，副箱会在主箱处理后被跳过。

**未决（需补数据）：** 主箱半位 9,71,12 的上下文是否正常把漏斗分进功能组；slot65 在主箱 handler 视图里为何漏认，静态推不出结论。下一步对主箱位置 9,71,12 再跑一次同条体检，并确认漏斗实际放在 GUI 哪一半。

### 7.7 第五轮日志观察（22:14，两半各测一次）

**主箱 LEFT 9,71,12：**
- 能力面 108 槽；身份 `find=[]`；
- 管道：条目=有、修订=1、**容器级数据=[portal, redstone]**、盖章 0.0s、**槽位追踪=[65=minecraft:hopper]**、反查本键；
- 槽内：slot53 dirt x64、slot65 hopper x1 `[L] 功能=[living_hopper]`。

**副箱 RIGHT 9,71,11：**
- 能力面 108 槽；身份 `find=[]`；
- 管道：条目=有、修订=0、容器级数据=[无]、**盖章停在 23.9s / 29.6s 不刷新**、**槽位追踪=无**、反查本键；
- 槽内：slot53 dirt x64、slot65 hopper x1 `[L] 功能=[living_hopper]`。

**结论：**
- **主箱上下文正常**：漏斗认领成功、被追踪、在跑；portal / redstone 容器级数据未丢。
- **副箱是影子条目**：与主箱共享同一 handler，但槽位追踪=无、容器级数据=无、盖章不刷新、修订=0。它在 `processContainerAt` 被 handler 实例去重跳过，条目残留自更早时刻。
- 两半都 `find=[]`，身份分裂成两个单箱条目；这正是缺口二的直接后果。
- **缺口一（全停）、缺口三（BE→BE 附件直迁）在现有数据里未复现**：主箱漏斗在跑，portal/redstone 数据仍在。
- 运行期无本项目 ERROR / 异常栈；加载期 WARN 均为环境性（refmap dev 提示、oshi 注册表、JEI 等）。

**待用户确认：** 最初观察到「停」的具体表现——是漏斗不抽 / 不投，还是某类活物品不动？用以判断主现象是否就归在缺口二。

### 7.8 第六轮日志观察（2026-12-05 00:29，修复后复核）

体检对象 9,71,13（RIGHT 主箱）与 9,71,14（LEFT 副箱）各跑一次 `/livingitem debug container`：

- **身份合并**：两半 `find=[14, 13]`，上下文键 `chest_9_71_14_9_71_13`，两半位置反查都指向本键，不再分裂成单箱条目。
- **布局**：槽位=108 **列=12 行=9 来源=LIVE**；LEFT / RIGHT 两半来源列数均=12（副箱已转发主箱合并视图，不再取基础档 9 列）。
- **管道**：聚合条目=有、静息闩锁=未结算、盖章距今=0.0s（在刷新）、槽位追踪=`[51=minecraft:hopper]`、容器级数据=`[portal, fluid, redstone]`。
- **槽内**：slot51 `hopper x2 [L] 功能=[living_hopper]` 在跑；其余为圆石 / 樱桃木。
- 实机表现：活物品正常 tick，活桶倒水 / 汲水正常；两份日志无 ERROR / 异常栈 / DENY / 反射失败。

**缺口一（升级后全停）、缺口三（BE→BE 附件直迁）本轮仍无复现证据**：容器级 fluid / portal / redstone 数据都在条目上。
