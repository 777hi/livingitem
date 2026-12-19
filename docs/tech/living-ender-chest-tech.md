# Living Ender Chest (活末影箱) 技术文档

> **适用版本**: Minecraft 1.21.1
>
> **v12 重大变更**：频道标识由 `int` 升级为复合键 `EnderChannelKey`（归属玩家 + 堆叠数），
> 工作机制由「双模式」扩展为「三态」（直连 / 专属频道 / 公共频道）。
> 详见 §12.9。

## 目录

- [§0 玩法定义](#0-玩法定义)
- [1. 架构概览](#1-架构概览)
  - [1.1 什么是活末影箱？](#11-什么是活末影箱)
  - [1.2 核心设计理念：共享黑板模式](#12-核心设计理念共享黑板模式)
  - [1.3 关键类和职责](#13-关键类和职责)
  - [1.4 组件架构总览](#14-组件架构总览)
- [2. 核心数据结构](#2-核心数据结构)
  - [2.1 EnderChannelEntry — 路由条目](#21-enderchannelentry--路由条目)
  - [2.2 EnderChannelRegistry — 全局路由表](#22-enderchannelregistry--全局路由表)
  - [2.3 ChannelData — 频道数据](#23-channeldata--频道数据)
- [3. 三态工作机制](#3-三态工作机制)
  - [3.1 模式概述](#31-模式概述)
  - [3.2 玩家绑定机制](#32-玩家绑定机制)
  - [3.3 访问器工厂分发](#33-访问器工厂分发)
  - [3.4 直连模式数据流](#34-直连模式数据流)
- [4. Push 端流程（注册路由）](#4-push-端流程注册路由)
  - [4.1 容器内路由注册](#41-容器内路由注册)
  - [4.2 跨容器路由注册](#42-跨容器路由注册)
- [5. Pull 端流程（无线提取）](#5-pull-端流程无线提取)
  - [5.1 提取流程](#51-提取流程)
  - [5.2 轮询调度与贪心提取](#52-轮询调度与贪心提取)
- [6. 路由生命周期](#6-路由生命周期)
  - [6.1 路由注册](#61-路由注册)
  - [6.2 路由消费](#62-路由消费)
  - [6.3 路由清理](#63-路由清理)
- [7. 冷却机制](#7-冷却机制)
- [8. 频道隔离](#8-频道隔离)
  - [8.1 频道定义（v12 复合键）](#81-频道定义v12-复合键)
  - [8.2 频道是命名空间，不是权限](#82-频道是命名空间不是权限)
  - [8.3 频道用途](#83-频道用途)
- [9. 路由清理策略](#9-路由清理策略)
  - [9.1 统一验证方法（v9 重构）](#91-统一验证方法v9-重构)
  - [9.1.1 检查 2 为什么必须比对频道键（v12 新增）](#911-检查-2-为什么必须比对频道键v12-新增)
  - [9.2 清理场景](#92-清理场景)
  - [9.3 容器隔离清理](#93-容器隔离清理)
- [10. 区块卸载处理](#10-区块卸载处理)
  - [10.1 源容器区块卸载](#101-源容器区块卸载)
  - [10.2 注册者容器区块卸载](#102-注册者容器区块卸载)
- [11. Tooltip 显示](#11-tooltip-显示)
  - [11.1 显示内容](#111-显示内容)
  - [11.2 高级模式路由明细（F3+H）](#112-高级模式路由明细f3h)
  - [11.2 实现](#112-实现)
  - [11.3 客户端缓存同步](#113-客户端缓存同步)
- [12. 已知问题与修复记录](#12-已知问题与修复记录)
  - [12.1 跨容器路由 targetSlot 误绑定](#121-跨容器路由-targetslot-误绑定)
  - [12.2 注册者容器路由泄漏](#122-注册者容器路由泄漏)
  - [12.3 Tooltip 路由闪烁](#123-tooltip-路由闪烁)
- [13. 调试指南](#13-调试指南)
  - [13.1 查看路由表](#131-查看路由表)
  - [13.2 日志输出](#132-日志输出)
  - [13.3 常见问题排查](#133-常见问题排查)
  - [12.3 v5 架构变更 (2026-07-28)](#123-v5-架构变更-2026-07-28)
  - [12.4 v6 架构变更 (2026-07-28)](#124-v6-架构变更-2026-07-28)
  - [12.5 v7 架构变更：路由提取指针推进修正 (2026-07-28)](#125-v7-架构变更路由提取指针推进修正-2026-07-28)
  - [12.6 v8 架构重构：Deque 替代 List+nextIndex (2026-07-28)](#126-v8-架构重构deque-替代-listnextindex-2026-07-28)
  - [12.7 v9 架构重构：统一路由验证 + functionSlots 缓存 (2026-07-29)](#127-v9-架构重构统一路由验证--functionslots-缓存-2026-07-29)
  - [12.8 v10 贪心提取策略 (2026-07-29)](#128-v10-贪心提取策略-2026-07-29)
  - [12.9 v12 架构变更：频道键复合化与三态模型 (2026-09-01)](#129-v12-架构变更频道键复合化与三态模型-2026-09-01)
- [14. 验证清单](#14-验证清单)
  - [14.1 三态切换](#141-三态切换)
  - [14.2 路由模式](#142-路由模式)
  - [14.3 跨容器路由](#143-跨容器路由)
  - [14.4 路由清理](#144-路由清理)
  - [14.5 过滤规则](#145-过滤规则)
  - [14.6 Tooltip 与同步](#146-tooltip-与同步)
  - [14.7 数据持久化](#147-数据持久化)
- [15. 容器宿主口径：取玩家所在位置（2026-12-20 改口径）](#15-容器宿主口径取玩家所在位置2026-12-20-改口径)

---

## §0 玩法定义

> **实现入口**：`living/domain/ender/` —— 关键类：`LivingEnderChestFunction`（功能入口）·
> `EnderRouteManager`（路由逻辑集中）· `EnderChannelRegistry`（全局路由表）·
> `EnderRegistration`（域注册）

> **活塞机械压送（已实现边界，2026-11-03）**：只复用本 accessor 的真实插入语义——
> 直连模式写绑定玩家末影箱；公共 / 专属路由模式 `simulateInsert/insert` 返回0，故拒绝且不登记路由；
> 主动提取活物品隔离不变。主规则见 [living-piston-tech §3.4](living-piston-tech.md)。

> **性质**：本节「规则」是**契约**（违反即 bug），不是实现细节 —— 它是本子系统
> **功能需求的来源**与**行为对错的判据**。⚠️ **只写规则与语义**；数值与操作步骤归实现层。

**语义**：**活末影箱 = 无线传输路由器** —— 它**不存储任何物品**，本质是全局路由表上的一个
「频道」。与活漏斗配合，把不同容器（甚至不同维度）的物品传输链路接起来。

⭐ **设计理念：共享黑板模式** —— 全局单例 `EnderChannelRegistry` 是黑板，**没有主导者、
没有协调者**：push 端（活漏斗→活末影箱）往黑板**写**「我这里有 XX 物品在 YY 位置」，
pull 端（活末影箱→输出槽）从黑板**读**「有东西吗？有就跳过去取」。两端**互不感知对方存在**。

**获取**：原版末影箱 + 活化。

**核心循环**：一处容器里的活漏斗把物品**注册到频道** → 另一处容器里的活漏斗从**同频道**取走。

**规则**（违反即 bug）：

| # | 规则 | 为什么 / 后果 |
|---|---|---|
| 1 | **三态由「是否绑定玩家 + 堆叠数」决定**：未绑定 → 公共频道（频道号 = 堆叠数）；绑定 + 堆叠 1 → **直连**（直接读写该玩家末影箱）；绑定 + 堆叠 ≥2 → **专属频道**（走路由表） | 同一物品随堆叠数**切换语义** |
| 2 | **频道号 = 堆叠数** ⇒ 不同堆叠数 = 不同频道 | 拆 / 合堆叠即换频道（Tooltip 须反映） |
| 3 | **专属频道在玩家离线时仍工作** | 物品不进玩家背包、**只注册指针** —— 这是 v12 的关键收益 |
| 4 | 直连模式下玩家离线 ⇒ **跳过传输** | 直连要真读写玩家背包，离线无对象 |
| 5 | 同频道多源**轮询公平调度** | 防单个源饿死其他源 |
| 6 | 路由条目**去重**（同一源不重复注册） | 防路由表膨胀 |
| 7 | 解绑后**恢复公共频道** | 与「活化 / 取消活化」对称 |
| 8 | **路由身份含维度**：同一 (位置, 槽位, 物品) 在不同维度是两条独立路由；注册去重、按位置清理、区块卸载、`validateRoutes` 都按维度隔离 | 容器键是裸键（`chest_x_y_z`），跨维度同坐标同值 ⇒ 缺维度会**漏注册**（去重误判）或**误删**（2026-10-28 修，回归 `EnderChannelRegistryDimTest`） |
| 9 | **源必须可寻址**：方块位置 / 玩家容器（`player_`）/ 物品形态容器（`cuuid_`，按容器 UUID 取 `ItemFormLiveViews` 的本 tick 活视图）。物品形态要求**注册时活视图存在**（背包正在 tick）。另：**在物品容器内活化不会绑定玩家** | 活视图登记表（2026-10-28）让「背包里的货」也能被路由；**背包不 tick 时取不到货**（放进不 tick 的容器 / 玩家退出后 TTL 过期）——这是「没有世界位置」的固有边界，不是实现遗漏。绑定只发生在「末影箱界面活化」，背包里开的是背包界面 ⇒ 只能先绑定再放入（回归 `EnderRouteManagerSourceTest`） |

| 10 | **源解析不到 ⇒ 条目丢弃**。路由只有「注册 / 不注册」两态，**没有「暂时不可用」的保留态**（2026-10-29 口径，用户定） | 解析失败 ⟺ 源**不在跑**（区块没加载 / 玩家离线 / 活视图过期 / 方块被搬走），而不在跑的源不产出；它恢复跑的那一刻漏斗会再推一次（`EnderRouteManager#resolveTarget`）⇒ 路由自己重新注册。⚠️ 2026-10-28 曾改成 `reoffer` 保留，真机后果：方块被搬走后 BE 永远不在 ⇒ 条目永久留在队里、每轮失败一次，只有一条路由时**该频道彻底不出货**（回归 `EnderRouteExtractTest`） |

| 11 | **同一容器 UUID 同一时刻只有一个「活形态」**：条目录下源的容器 UUID（`sourceContainerUuid`，方块从 BE 附件读、物品形态从物品组件读，同一个值）；`validateRoutes` 按 UUID 补捞候选，条目形态与当前 ctx 形态不符 ⇒ 丢弃 | 方块↔物品切换会换掉 pos/键的**种类**，旧条目在 `posIndex`/`keyIndex` 里都查不到 ⇒ 校验「看不见」它，而它又可能照样能解析（背包放回原位）⇒ 两条路由抽同一份内容的两种视图 ⇒ **刷物品**（2026-10-29 真机：`cuuid_` 与 `BlockPos` 两条同时在抽同一槽，源计数每次放置跳回满值）。回归 `EnderChannelRegistryDimTest`；邻居注册的 `sourceContainerUuid` 取源邻居 BE 的 `ContainerUuids.ofHost`，不是注册者；无身份为 null（2026-10-29 修，回归 `EnderRouteManagerNeighborUuidTest`） |

| 12 | **回滚只回原槽；失败必须上报**：回滚只尝试提取时的原槽（持有 `sourceHandler` + slot）；装不下/被占/源失效 ⇒ `LOGGER.error` 记录物品、数量、源与槽位；**不落地、不找其它槽、不塞玩家背包** | 回滚是撤销，不是二次安置；把物品散到别处与丢失无异，且会掩盖真正的 simulate/real 不一致。日志是唯一反馈（用户定 2026-10-29） |

**能力清单**：✅ 三态机制 · ✅ 全局路由表（跨容器 / 跨维度）· ✅ 频道隔离
· ✅ 轮询公平调度 · ✅ 路由清理 + 区块卸载处理 · ✅ 冷却 · ✅ Tooltip

**验证入口**：`EnderChannelRegistryDimTest`（路由表维度隔离 4 项）+ **§14「验证清单」**；路由全链路仍无端到端测试
（14.1 三态切换 / 14.2 路由模式 / …）。⚠️ 标注 `(→ 12.X)` 的条目**来源于历史 bug，不可省略**。

---

## 1. 架构概览

### 1.1 什么是活末影箱？

活末影箱是一种特殊的活物品（Living Item），它**不存储任何物品**，本质是一个**无线传输路由器**。通过与活漏斗配合，活末影箱可以将不同容器中的物品传输链路连接起来，实现跨容器甚至跨维度的无线物品传输。

活末影箱的宿主物品是 `minecraft:ender_chest`（末影箱），必须同时具备活物品标记。

### 1.2 核心设计理念：共享黑板模式

```
┌──────────────────────────────────────────────────────────────────┐
│                       EnderChannelRegistry                       │
│                       (全局单例·共享黑板)                        │
│                                                                  │
│  频道1: [钻石@容器A槽0, 铁锭@容器B槽2, ...]                       │
│  频道2: [石头@容器C槽5, ...]                                     │
│  频道3: [空]                                                     │
│                                                                  │
│         ▲ 写入路由                          ▼ 读取路由            │
│  ┌──────┴──────────┐              ┌─────────┴──────────┐        │
│  │ push端活漏斗     │              │ pull端活漏斗        │        │
│  │ [活漏斗]→[活末影箱]│              │ [活末影箱]→[输出槽]  │        │
│  │                 │              │                    │        │
│  │ 容器A           │              │ 容器B              │        │
│  └─────────────────┘              └────────────────────┘        │
└──────────────────────────────────────────────────────────────────┘
```

**没有主导者，没有协调者。** push端和pull端互不感知对方的存在，它们只通过 `EnderChannelRegistry` 这个全局路由表（黑板）进行通信：
- **push端**（活漏斗→活末影箱）：往黑板上写"我这里有XX物品在YY位置"
- **pull端**（活末影箱→输出槽）：从黑板上读"有东西吗？有就跳转过去取"

### 1.3 关键类和职责

| 类名 | 文件位置 | 职责 |
|------|---------|------|
| `LivingEnderChestFunction` | `domain/ender/LivingEnderChestFunction.java` | 活末影箱功能入口，实现 `LivingItemFunction` 接口，管理玩家绑定数据和路由清理 |
| `LivingEnderChestAccessor` | `domain/ender/LivingEnderChestAccessor.java` | 活末影箱槽位访问器，实现 extract/insert/rollback，支持路由模式和直连模式 |
| `EnderRouteManager` | `domain/ender/EnderRouteManager.java` | 路由逻辑集中管理，路由注册/提取/验证/同通道防护/偏好类型/直连模式 |
| `EnderChannelRegistry` | `domain/ender/EnderChannelRegistry.java` | 全局路由表单例（服务端），维护频道→路由条目列表的映射，轮询调度，路由清理 |
| `EnderChannelClientCache` | `domain/ender/EnderChannelClientCache.java` | 客户端路由缓存，存储频道快照供 Tooltip 读取（ConcurrentHashMap，线程安全） |
| `EnderChannelSyncPacket` | `domain/ender/EnderChannelSyncPacket.java` | S2C 同步包，将路由快照从服务端发送到客户端 |
| `EnderChannelEntry` | `domain/ender/EnderChannelEntry.java` | 路由条目 record，描述源物品的"指针"，支持方块容器和玩家背包两种类型 |
| `SlotAccessorFactory` | `transfer/SlotAccessorFactory.java` | 工厂类，检测到活末影箱时创建 LivingEnderChestAccessor |
| `CrossContainerTransfer` | `domain/hopper/CrossContainerTransfer.java` | 跨容器传输工具类，处理相邻容器与活末影箱之间的路由注册和物品拉取 |
| `TransferPipeline` | `domain/hopper/TransferPipeline.java` | 统一传输入口，通过 EnderRouteManager 注册路由 |
| `LivingHopperFunction` | `domain/hopper/LivingHopperFunction.java` | 活漏斗功能入口，通过 TransferPipeline 检测活末影箱并分发到路由注册/提取逻辑 |

### 1.4 组件架构总览

```
┌──────────────────────────────────────────────────────────────────┐
│                    LivingEnderChestFunction                      │
│                    (功能入口 · 实现 LivingItemFunction)           │
├──────────────────────────────────────────────────────────────────┤
│                                                                  │
│  活末影箱本身不执行传输逻辑！路由和传输由活漏斗的                    │
│  TransferPipeline.execute() 触发，通过 LivingEnderChestAccessor   │
│  和 EnderRouteManager 完成。                                     │
│                                                                  │
│  tick() 中仅做路由清理：                                          │
│    - validateRoutes(context, activeRegistrarSlots, activeTargetSlots) │
│      一次性验证注册者/目标/源物品三项有效性                        │
│                                                                  │
└──────────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────────┐
│                TransferPipeline.execute()                        │
│                (统一传输入口 · 分发)                              │
│                                                                  │
│  ┌─────────────────────────────────────────────────────────┐    │
│  │  target instanceof LivingEnderChestAccessor?             │    │
│  │  ├─ YES → push端：EnderRouteManager.registerRoute()      │    │
│  │  │        → return true                                  │    │
│  │  └─ NO  → 继续                                          │    │
│  │                                                          │    │
│  │  source instanceof LivingEnderChestAccessor?             │    │
│  │  ├─ YES → pull端：extract() → 从路由表查找 → 跳转提取    │    │
│  │  └─ NO  → 普通传输：SlotAccessor.transfer()              │    │
│  └─────────────────────────────────────────────────────────┘    │
│                                                                  │
│  ┌──────────────────┐         ┌──────────────────────────────┐  │
│  │ EnderRouteManager│         │ extract()                    │  │
│  │ .registerRoute() │         │ "读取路由表 → 跳转 → 提取"   │  │
│  │ "写入路由表"      │         │                              │  │
│  └────────┬─────────┘         └──────────────┬───────────────┘  │
│           │                                  │                   │
│           │     ┌────────────────────┐       │                   │
│           └────→│ EnderChannelRegistry│◄─────┘                   │
│                 │  (全局单例)         │                          │
│                 │  Map<频道, ChannelData>                        │
│                 │  ChannelData {                                 │
│                 │    entries: List<EnderChannelEntry>            │
│                 │    nextIndex: int (轮询指针)                   │
│                 │  }                                             │
│                 └────────────────────┘                           │
└──────────────────────────────────────────────────────────────────┘
```

---

## 2. 核心数据结构

### 2.1 EnderChannelEntry — 路由条目

```java
public record EnderChannelEntry(
    String itemType,                    // 物品注册名，如 "minecraft:diamond"
    ResourceKey<Level> sourceDim,       // 源容器所在维度
    BlockPos sourcePos,                 // 源容器方块位置
    int sourceSlot,                     // 源物品在容器中的槽位索引
    int registrarSlot,                  // 注册此路由的活漏斗所在槽位（用于清理）
    String containerKey,                // 源容器唯一标识 key
    int targetSlot,                     // 活末影箱所在槽位（真实槽位，用于清理关联）
    String registrarContainerKey        // 注册者容器的唯一标识 key（用于跨容器路由清理）
)
```

路由条目**不存储物品本身**，只存储"指针"——指向源物品的位置。物品始终留在源容器中，由 pull 端的活漏斗负责实际提取。

### 2.2 EnderChannelRegistry — 全局路由表

```java
// 单例
private static final EnderChannelRegistry INSTANCE = new EnderChannelRegistry();

// 内部结构（v12 起频道键复合化）
private final Map<EnderChannelKey, ChannelData> channels = new HashMap<>();   // EnderChannelKey(owner, count)

// 反向索引（v5 新增；posIndex 外层带维度，2026-10-28 修）
private final Map<ResourceKey<Level>, Map<BlockPos, List<EnderChannelEntry>>> posIndex = new HashMap<>();
private final Map<String, List<EnderChannelEntry>> keyIndex = new HashMap<>();       // 容器 key → 路由条目
private final Map<String, List<EnderChannelEntry>> registrarKeyIndex = new HashMap<>(); // 注册者容器 key → 路由条目（v9 新增）
private final Map<UUID, List<EnderChannelEntry>> uuidIndex = new HashMap<>();         // 源容器 UUID → 条目（跨形态稳定）
private final Map<EnderChannelEntry, EnderChannelKey> entryToChannel = new HashMap<>(); // 条目 → 所属频道（O(1) 查）

// 延迟同步（v6 新增）
private final Set<EnderChannelKey> dirtyChannels = new HashSet<>();                  // 本 tick 内被修改的频道集合
```

**反向索引**（v5 新增）：

路由注册/移除时同步维护 `posIndex`、`keyIndex` 和 `registrarKeyIndex` 三个反向索引，清理时直接查询相关路由，不需要遍历所有频道：

| 索引 | 键 | 用途 |
|------|-----|------|
| `posIndex` | `BlockPos` | 按方块位置快速查找相关路由 |
| `keyIndex` | `String`（容器 key） | 按容器标识快速查找相关路由（玩家背包等无 BlockPos 的场景） |
| `registrarKeyIndex` | `String`（注册者容器 key） | 按注册者容器标识快速查找相关路由（v9 新增） |

**性能优化**：`validateRoutes()` 使用反向索引后，时间复杂度从 O(所有频道) 优化到 O(相关路由)。

**关键方法**：

> 下表 `key` 一律是复合键 `EnderChannelKey`（owner + 堆叠数，见 §8.1），不是 int。

| 方法 | 职责 |
|------|------|
| `offer(key, entry)` | 注册路由条目（去重），同步更新反向索引 |
| `contains(key, entry)` | 检查条目是否已存在（快速路径） |
| `peek(key, filterData)` | 轮询查看路由条目（不移除），支持物品过滤 |
| `peek(key, filterData, preferredItemType)` | 贪心查看：优先返回匹配偏好类型的条目（v10 新增） |
| `poll(key)` | 从头部取出路由条目 |
| `poll(key, preferredItemType)` | 贪心取出：优先取出匹配偏好类型的条目（v10 新增） |
| `reoffer(key, entry)` | 将条目放回尾部（源物品还有剩余时） |
| `remove(key, entry)` | 移除指定路由条目，同步更新反向索引 |
| `removeByPositionAndSlot(key, pos, slot)` | 移除指定位置+槽位的路由 |
| `validateRoutes(context, activeRegistrarSlots, activeTargetSlots)` | 统一路由验证：一次遍历完成注册者/目标/源物品三项检查（v9 新增，替代旧版 5 个独立清理方法） |
| `onChunkUnload(level, chunkPos)` | 区块卸载时清理该区块所有相关路由 |
| `flushDirtyChannels()` | 延迟同步：遍历 dirty 频道统一发包后清空（由 `LivingItem.onServerTick`（L4）每 tick 收口调用一次，不再随容器数重复调用） |

### 2.3 ChannelData — 频道数据

```java
private static class ChannelData {
    final Deque<EnderChannelEntry> entries = new ArrayDeque<>();  // 轮询 = 取头/放回尾
    final Set<RouteKey> routeKeys = new HashSet<>();              // O(1) 去重（含维度，见上）
}
```
（旧版 `List + int nextIndex` 轮询指针已在 v10 改为 `peekEntry`/`advancePointer` 分离、后随队列化删除；见 §12.9。）

---

## 3. 三态工作机制

### 3.1 模式概述

活末影箱支持三种工作模式，由**绑定状态**与**堆叠数**共同决定：

| 模式 | 触发条件 | 数据流向 | 路由表 |
|------|---------|---------|--------|
| **直连模式** | 绑定玩家 且 堆叠数 = 1 | 直接读写绑定玩家的末影箱背包 | ❌ 绕过 |
| **专属频道** | 绑定玩家 且 堆叠数 ≥ 2 | 经全局路由表无线传输，频道键带玩家归属 | ✅ 使用 |
| **公共频道** | 未绑定玩家 | 经全局路由表无线传输，频道键仅由堆叠数决定 | ✅ 使用 |

判定逻辑统一收敛到 `EnderChannelKey`：

```java
EnderChannelKey key = EnderChannelKey.of(stack);   // (绑定UUID, 堆叠数)
key.isDirect()          // 绑定 && count == 1  → 直连模式
key.isPrivateChannel()  // 绑定 && count >= 2  → 专属频道
key.isPublic()          // 未绑定              → 公共频道
```

**模式切换**：玩家拆分/合并活末影箱堆叠即可切换模式 —— 这是本 mod「堆叠数即配置旋钮」
一贯设计的延伸（对比：活箱子堆叠数 > 1 即锁定存取、红石堆叠数影响信号强度）。

> ⚠️ **直连与路由的物理后果不同，切换会让行为发生跳变。**
> 直连模式下物品**真的被搬进**玩家末影箱背包；路由模式下物品**留在源容器**，只注册指针。
> 因此把绑定的活末影箱从 2 个拆成 1 个，漏斗的行为会从「注册指针」变成「真搬物品」。
> 这是符合设计意图的（拆堆即改配置），但玩家必须能从 Tooltip 看出当前处于哪种模式，
> 详见 [§11 Tooltip 显示](#11-tooltip-显示)。

### 3.2 玩家绑定机制

**绑定触发**：玩家在末影箱 GUI 中，光标持有末影箱物品，点击活按钮 → 末影箱被活化并绑定当前玩家。

> 📍 **触发点在哪（2026-10-04 起）**：`LivingEnderChestFunction#onActivated` ——
> 判定「是否在末影箱 GUI 内」也搬进了这个功能（问的是**玩家正在干什么**，属于触发场景，
> 不是物品数据）。取消活化时由 `#onDeactivated` 清空绑定（**不需要玩家**）。
> ⚠️ **玩家缺席 ⇒ 不绑定**，落回下表的「公共频道」—— 未绑定是**已存在的合法模式**，不是错误状态。
> 契约见 [api-contract.md §1.5](../system-design/api-contract.md)。

绑定数据存储在活末影箱物品的 DataComponent 中（通过 `LivingEnderChestData` + `EnderChannelData` record）：

```java
// EnderChannelData — 绑定玩家数据（2026-09-30 定稿：UUID=绑定数据，名字=显示缓存）
// ⚠️ 两个字段语义不对等：绑定关系只看 UUID；bound_player_name 是衍生显示数据，
//    专治「专用服务器上主人离线、客户端实时解析失败」—— 服务端在能确认名字时刷新
//    （绑定时记名；tick 遇到在线绑定玩家刷新，withPlayerNameCache 只动缓存不动绑定），
//    陈旧只是显示旧名、不会显示错人。与活工具/活武器（LIVING_TOOL_OWNER_NAME）同口径：
//    显示统一走 OwnerNameResolver#displayName（实时解析 → 显示缓存 → 短 UUID）。
public record EnderChannelData(
    Optional<String> boundPlayerUuid,   // 绑定玩家 UUID（字符串形式）—— 绑定数据
    Optional<String> boundPlayerName    // 绑定玩家名 —— 显示缓存（允许陈旧）
) {
    public static final EnderChannelData EMPTY = new EnderChannelData(Optional.empty(), Optional.empty());

    public EnderChannelData withBoundPlayer(UUID uuid, String nameCache) {
        return new EnderChannelData(Optional.of(uuid.toString()), Optional.of(nameCache));
    }

    public Optional<UUID> getPlayerUuid() {
        return boundPlayerUuid.map(UUID::fromString);
    }
}

// LivingEnderChestData — 活末影箱数据容器
public record LivingEnderChestData(EnderChannelData channel) implements TooltipProvider {
    public static final LivingEnderChestData EMPTY = new LivingEnderChestData(EnderChannelData.EMPTY);
    public LivingEnderChestData withChannel(EnderChannelData c) { return new LivingEnderChestData(c); }
}
```

> **v5 变更**：`EnderChannelData` 的 `boundPlayerUuid` 字段类型从 `Optional<UUID>` 改为 `Optional<String>`，序列化时直接存储 UUID 字符串，避免 Codec 兼容性问题。通过 `getPlayerUuid()` 方法在运行时转换回 `UUID`。

### 3.3 访问器工厂分发

`LivingEnderChestAccessor.tryCreate()` 从物品栈解析频道键，模式判定由规范构造器统一完成：

```java
ItemStack stack = containerCtx.getItem(slot);
if (!LivingEnderChestFunction.isLivingEnderChest(stack)) return null;

EnderChannelKey key = EnderChannelKey.of(stack);   // (绑定UUID, 堆叠数)
return new LivingEnderChestAccessor(server, key, filterData, transferredTargetSlots, key.owner());
```

构造器内部按三态分派：

```java
this.directMode = boundPlayerUuid != null && channelKey.count() == 1;

if (directMode) {
    // 直连模式：过滤交由 FilteredSlotAccessor，路由表不参与
    this.filterData = null;
    // 预加载玩家末影箱引用，避免每次操作都查找玩家
    ServerPlayer player = server.getPlayerList().getPlayer(boundPlayerUuid);
    this.cachedEnderChest  = player != null ? player.getEnderChestInventory() : null;
    this.cachedInvWrapper  = cachedEnderChest != null ? new InvWrapper(cachedEnderChest) : null;
} else {
    // 路由模式（公共频道 / 玩家专属频道）：filterData 必须保留，用于路由表预过滤
    this.filterData = filterData;
    this.cachedEnderChest = null;
    this.cachedInvWrapper = null;
}
```

> **v12 修复：`filterData` 在绑定分支被丢弃**
>
> v11 里「绑定 = 直连」，构造器把 `filterData` 硬设为 `null`，过滤交给 `FilteredSlotAccessor`。
> 三态模型下绑定的末影箱可能处于**专属频道**（路由模式），过滤要靠
> `registry.peek(key, filterData, ...)` 预过滤。若不保留 `filterData`，
> 黑白名单在专属频道里完全失效。

### 3.4 直连模式数据流

直连模式下，活漏斗通过 `LivingEnderChestAccessor` 直接与玩家末影箱背包交互：

```
┌──────────────────────────────────────────────────────────────┐
│                    直连模式数据流                              │
│                                                              │
│  活漏斗 → LivingEnderChestAccessor                           │
│                       │                                      │
│                       ├─ extract() → 获取玩家在线状态         │
│                       │   ├─ 在线 → 读取 PlayerEnderChestContainer │
│                       │   └─ 离线 → 返回 EMPTY（跳过）        │
│                       │                                      │
│                       └─ insert() → 写入玩家末影箱            │
│                           ├─ 在线 → 写入背包                  │
│                           └─ 离线 → 返回 0（跳过）            │
│                                                              │
│  注意：直连模式完全跳过 EnderChannelRegistry！                │
└──────────────────────────────────────────────────────────────┘
```

---

## 4. Push 端流程（注册路由）

### 4.1 容器内路由注册

当活漏斗的 target 是活末影箱（路由模式）时，在 `TransferPipeline.execute()` 中触发：

```java
// TransferPipeline.execute()
if (target.unwrap() instanceof LivingEnderChestAccessor enderChest) {
    if (enderChest.isDirectMode()) {
        // 直连模式 → 直接传输
        return SlotAccessor.transfer(source, target, amount);
    }
    // 路由模式 → 注册路由（通过 EnderRouteManager）
    ItemStack srcStack = ctx.getItem(sourceSlot);
    if (!srcStack.isEmpty() && !LivingItemManager.isLivingItem(srcStack)) {
        EnderRouteManager.registerRoute(srcStack, ctx, sourceSlot, hostSlot, targetSlot);
    }
    return true;
}
```

### 4.2 跨容器路由注册

当活漏斗的 source 越界（从相邻容器拉取）、target 是活末影箱时，通过 `CrossContainerTransfer` 处理：

```
TransferPipeline.execute()
  └─ sourceOutOfBounds → CrossContainerTransfer
      └─ pullFromNeighbor()
          └─ target 是活末影箱 → pullFromNeighborToLivingEnderChest()
              ├─ 有绑定 UUID → 直连模式提取
              └─ 无绑定 → 路由模式
                  ├─ 遍历相邻容器槽位，找到可传输物品
                  └─ registry.insert(channel, EnderChannelEntry(
                         itemType, sourceDim, sourcePos, sourceSlot,
                         registrarSlot, containerKey, -1,  // targetSlot = -1
                         registrarContainerKey
                     ))
```

**targetSlot 设计**：路由条目记录活末影箱所在的真实槽位，用于 `validateRoutes()` 判断活末影箱是否被移走。跨容器场景下活末影箱不在当前容器中，`CrossContainerTransfer` 传入实际的 `targetSlot`。

---

## 5. Pull 端流程（无线提取）

### 5.1 提取流程

当活漏斗的 source 是活末影箱（路由模式）时：

```
TransferPipeline.execute()
  └─ source 是 LivingEnderChestAccessor
      └─ enderChest.extract(amount, filterType)
          ├─ 从 EnderChannelRegistry 查找匹配路由
          ├─ peek(channel, filterState) → 轮询获取路由条目
          ├─ 根据路由条目中的 sourceDim + sourcePos + sourceSlot
          │   跳转到源容器，提取物品
          ├─ 提取成功 → 移除路由条目
          └─ 提取失败 → 路由条目保留（下次重试）
```

### 5.2 轮询调度与贪心提取

`EnderChannelRegistry` 使用 `Deque` 的 `poll`/`reoffer` 实现轮询公平调度：取出头部 → 验证 → 有效则提取，源还有物品则放回尾部。

**默认轮询行为**：铁锭、金锭交替提取，保证公平。

**贪心提取策略**（v10 新增）：当输出槽已有物品时，优先提取相同类型的物品（可堆叠），避免轮询到不同类型导致传输停止。

```
场景：push端铁锭+金锭，pull端输出槽已有铁锭

轮询模式（旧）：
  Tick 1: 提取铁锭 → 输出槽=铁锭
  Tick 2: 轮询到金锭 → 无法堆叠 → 传输停止 ❌
  （必须拿走铁锭才能继续）

贪心模式（新）：
  Tick 1: 提取铁锭 → 输出槽=铁锭
  Tick 2: 偏好铁锭 → 继续提取铁锭 → 堆叠 ✅
  Tick 3: 铁锭满了/没了 → 回退轮询 → 提取金锭
```

实现方式：

1. `TransferPipeline.execute()` 创建 source accessor 后，检查 target 槽位物品类型
2. 如果 target 槽有物品，将物品注册名设置到 `LivingEnderChestAccessor.preferredItemType`
3. `EnderChannelRegistry.peek(channel, filterData, preferredItemType)` 优先返回匹配偏好类型的条目
4. `EnderChannelRegistry.poll(channel, preferredItemType)` 优先取出匹配偏好类型的条目
5. 找不到匹配条目时，回退到正常轮询（头部条目）

```java
// TransferPipeline.execute()
if (source.unwrap() instanceof LivingEnderChestAccessor sourceEnder && !sourceEnder.isDirectMode()) {
    ItemStack targetStack = ctx.getItem(targetSlot);
    if (!targetStack.isEmpty()) {
        sourceEnder.setPreferredItemType(
            BuiltInRegistries.ITEM.getKey(targetStack.getItem()).toString());
    }
}

// EnderChannelRegistry.peek()
public EnderChannelEntry peek(EnderChannelKey key, FilterData filterData, String preferredItemType) {
    // 1. 优先查找偏好类型
    if (preferredItemType != null) {
        EnderChannelEntry preferred = findPreferred(data, filterData, preferredItemType);
        if (preferred != null) return preferred;
    }
    // 2. 找不到 → 回退正常轮询
    return filterData == null ? data.entries.peekFirst() : ...;
}
```

---

## 6. 路由生命周期

### 6.1 路由注册

```
活漏斗 tick → TransferPipeline.execute() → target=活末影箱
  └─ EnderRouteManager.registerRoute()
      └─ EnderChannelRegistry.offer(key, entry)
          ├─ 检查重复（contains）
          └─ 添加到 channels[key].entries
```

### 6.2 路由消费

```
活漏斗 tick → TransferPipeline.execute() → source=活末影箱
  └─ LivingEnderChestAccessor.extract()
      └─ EnderChannelRegistry.peek(channel, filter)
          ├─ 找到匹配路由 → 跳转提取
          └─ 提取成功 → remove(entry)
```

### 6.3 路由清理

路由在以下情况被清理（详见第 9 章）：
- 源物品被移走或改变
- 活漏斗被移走
- 活末影箱被移走
- 容器区块卸载
- 注册者容器区块卸载

---

## 7. 冷却机制

活末影箱本身没有冷却机制。冷却由活漏斗管理（详见活漏斗文档）。

---

## 8. 频道隔离

### 8.1 频道定义（v12 复合键）

频道标识 = `EnderChannelKey`（归属玩家 + 堆叠数）：

```java
public record EnderChannelKey(@Nullable UUID owner, int count) {

    /** 绑定玩家且堆叠数 = 1 → 直连模式（不参与路由表） */
    public boolean isDirect()         { return owner != null && count == 1; }
    /** 绑定玩家且堆叠数 ≥ 2 → 玩家专属频道 */
    public boolean isPrivateChannel() { return owner != null && count >= 2; }
    /** 未绑定玩家 → 公共频道 */
    public boolean isPublic()         { return owner == null; }

    public static EnderChannelKey of(ItemStack stack) {
        UUID bound = LivingEnderChestFunction.getBoundPlayerUuid(stack);
        return new EnderChannelKey(bound, stack.getCount());
    }
}
```

| 形态 | 键 | 说明 |
|------|-----|------|
| 公共频道 | `(null, N)` | 未绑定玩家，堆叠数即频道号 |
| 玩家专属频道 | `(uuid, N≥2)` | 绑定玩家且堆叠数 ≥ 2，走路由表 |
| 直连模式 | `(uuid, 1)` | 绑定玩家且堆叠数 = 1，**不进入路由表** |

### 8.2 频道是命名空间，不是权限

**关键语义**：绑定信息存放在物品的 DataComponent 中并**跟随物品流转**，
因此「谁持有活末影箱，谁就能接入该物品指向的频道」。

- 玩家 A 持有绑定了玩家 B 的活末影箱 → 同样可以使用 B 的专属频道
- 频道之间互不干扰，但**不存在持有者鉴权**（这是刻意的设计选择）

这带来一个重要简化：**路由快照沿用广播策略**，不需要定向投递，
也不需要玩家登录时的全量快照补偿。详见 [§11.3](#113-客户端缓存同步)。

### 8.3 频道用途

- 同一频道内的活末影箱共享路由表
- 不同频道完全隔离：`(A, 2)`、`(B, 2)`、`(公共, 2)` 三者互不相通
- 玩家可以通过堆叠/拆分活末影箱切换频道；绑定后还可在「直连 ↔ 专属频道」之间切换

---

## 9. 路由清理策略

### 9.1 统一验证方法（v9 重构）

路由清理统一通过 `EnderChannelRegistry.validateRoutes()` 完成，替代旧版 5 个独立清理方法。
**调用点只有一个**（2026-11-01 起）：`EnderRouteMaintenance.onWriteback()`（`ContainerTickHook` 写回钩子，
由 `EnderRegistration` 注册，每容器 tick 一次）——旧版「漏斗 tick 与末影箱 tick 互传对方槽位数据」的
镜像双调用已删（那是 hopper↔ender 领域互依赖的根源）：

```java
// EnderRouteMaintenance.onWriteback()（写回钩子）
Set<Integer> enderSlots = tick.getFunctionSlots(LivingEnderChestFunction.ID);
Map<Integer, EnderChannelKey> targetKeysBySlot = EnderChannelKey.ofSlots(ctx, enderSlots);
registry.validateRoutes(ctx, targetKeysBySlot);
```

**参数说明**：

| 参数 | 含义 | null 行为 |
|------|------|----------|
| `context` | 容器上下文，提供容器位置和物品读取 | 不可为 null |
| `targetKeysBySlot` | 活末影箱槽位 → **当前频道键**（由本领域自给，引自己的 ID） | null = 跳过目标检查 |

**注册者检查不靠调用方传参**（2026-11-01 改）：`shouldRemoveRoute` 对每条注册条目自查
`ctx.getItem(entry.registrarSlot())` 的适用函数里是否有 `RouteRegistrar` 实现者（当前为活漏斗；
能力发现式，不 import 漏斗域）。槽位越界 / 物品为空 / 无实现者 ⇒ 注册方离场 ⇒ 清理。

> **null 与空集语义不同**（由 `EnderChannelKey.ofSlots()` 严格区分）：
> `slots == null` → 返回 `null`（调用方未提供信息，跳过检查）；
> `slots` 为空集 → 返回空 Map（容器内确实没有活末影箱，目标检查判定全部失效）。

**内部流程（v12）**：

```
validateRoutes(context, activeRegistrarSlots, targetKeysBySlot)
    │
    ├─ 通过 3 个反向索引收集相关路由（posIndex + keyIndex + registrarKeyIndex）
    ├─ 去重后遍历
    │
    ├─ 检查1: 注册者还在吗？  registrarSlot ∈ activeRegistrarSlots?
    ├─ 检查2: 目标还在，且频道键未变？                      ← v12 加强
    │         targetKeysBySlot.get(targetSlot) == entryToChannel.get(entry)?
    ├─ 检查3: 源物品还在吗？  context.getItem(sourceSlot) 匹配?
    │
    └─ 任一不满足 → 删除路由
```

### 9.1.1 检查 2 为什么必须比对频道键（v12 新增）

玩家拆分/合并活末影箱堆叠会改变堆叠数，进而改变频道键甚至切换工作模式。
v11 的检查 2 只判断「槽位上还有没有活末影箱」，察觉不到频道键变化：

```
容器 [槽0 活漏斗 → 槽1] [槽1: 绑定玩家A的活末影箱 ×3] [邻居源箱子有钻石]

tick 1..N   活漏斗 push → entry 进 (A,3) 频道
            entry = {itemType:钻石, registrarSlot:0, targetSlot:1, ...}

玩家操作    槽1 拆成 count=1（拿走 2 个）→ 现在是直连模式

tick N+1    检查1 注册者在?   registrarSlot=0 ∈ {0}   ✅ 通过
            检查2 目标在?     targetSlot=1 ∈ {1}      ✅ 通过   ← v11 漏在这里
            检查3 源物品在?   源箱子还有钻石           ✅ 通过
            → 不删。entry 永久停留在 (A,3)。
```

**后果链**：

1. `(A,3)` 频道永久挂着指向源箱子的路由，`cleanupChannel()` 因 entries 非空永不回收
2. 玩家日后在同一容器再放一个 count=3 的绑定末影箱 + pull 漏斗 →
   **它立刻开始抽源箱子的钻石**，玩家以为「新频道从零开始」，实际继承了遗留指针
3. 不是绝对永久：源箱子被拆时 `removeByPositionAndSlotFromAllChannels` 会扫全频道清掉它，
   但触发条件不可控

v12 的检查 2 同时覆盖「末影箱被移走」与「末影箱频道键变化」两种情况：

```java
if (isRegistrar && targetKeysBySlot != null && entry.targetSlot() >= 0) {
    EnderChannelKey currentKey = targetKeysBySlot.get(entry.targetSlot());
    if (currentKey == null || !currentKey.equals(entryToChannel.get(entry))) {
        return true;   // 移走，或频道键已变化 → 清理
    }
}
```

**已验证的边界情况**：

| 场景 | 结论 |
|------|------|
| 跨容器：末影箱不在注册者容器？ | 不会。`CrossContainerTransfer.pullFromNeighbor()` 的 target 恒取自 `containerCtx`，即注册者容器 |
| 拆出的一半去了别的容器？ | 被覆盖。反向索引按**源/注册者容器**索引，旧 entry 只会在原容器被检查到 |
| 合成方向（count 小变大） | 被覆盖。原容器 tick 时 `targetKeys.get(slot)` 与新键不符 → 删，下一 tick 在新频道重注册 |
| 容器里两个同频道末影箱，漏斗只指其中一个 | 不误伤。按 `targetSlot` 精确比对，另一个槽位不受影响 |
| 末影箱拿走又放回（同一 tick） | 删了重建。物品没丢（路由只是指针），仅多一次抖动 |
| 跨容器 pull 端「莫名断供」 | 共享黑板架构的固有特性（push 端消失即断供），非 v12 引入，不需处理 |

**槽位来源**：`TickContext.functionSlots` 缓存，由 `processContext()` 分组时一次性填充，功能类 O(1) 读取，无需遍历容器。

### 9.2 清理场景

| 场景 | 触发方 | 判定 | 效果 |
|------|--------|------|------|
| 活漏斗被拿走 | `EnderRouteMaintenance`（写回钩子） | 注册方槽位无 `RouteRegistrar` 实现者 | 清理 |
| 活末影箱被拿走 | `EnderRouteMaintenance`（写回钩子） | 键表空集（`ofSlots(ctx, 空集)`） | 清理 |
| 末影箱堆叠拆/合（频道键变化） | `EnderRouteMaintenance`（写回钩子） | 检查2：键不匹配 → 清理 | 防遗留路由被继承 |
| 源物品消失 | `EnderRouteMaintenance`（写回钩子） | 检查3 → 源槽空或类型不匹配 | 清理 |
| 区块卸载 | `onChunkUnload()` | 独立方法 | 不经过 validateRoutes |

### 9.3 容器隔离清理

`registrarContainerKey` 字段确保跨容器路由的清理只影响正确的容器：

```
容器A（注册者）          容器B（源）
┌──────────────┐       ┌──────────────┐
│ 活漏斗(槽3)  │       │ 钻石(槽0)    │
│ target=末影箱 │       │              │
└──────────────┘       └──────────────┘

路由条目：itemType="钻石", sourcePos=容器B, registrarSlot=3, registrarContainerKey=容器A

容器A区块卸载 → onChunkUnload → 清理所有 registrarContainerKey="容器A" 的路由
容器B区块卸载 → 不会误删容器A注册的路由
```

---

## 10. 区块卸载处理

### 10.1 源容器区块卸载

当源容器所在的区块被卸载时，`onChunkUnload()` 会清理该区块所有相关路由（通过 `posIndex` 反向索引查找）。

> **取物阶段的兜底守卫（不加载区块）**：即便路由条目因时序原因残留在路由表中，
> `LivingEnderChestAccessor` 在 `routeExtract` / `routeSimulateExtract` 取物前会先调用
> `resolveSourceHandler()` 检查 `sourceLevel.isLoaded(sourcePos)`
> （`LivingEnderChestAccessor.java:557` 与 `:238`）。若源区块未加载：
> - 取物直接跳过（`return ItemStack.EMPTY` / `return null`）；
> - 该路由条目被视作无效，**从队列移除且不再 `reoffer`**，物品保留在源容器中；
> - 源区块重新加载、其容器再次 tick 时，会因源槽仍有物品而**重新注册路由**，传输自动恢复。
>
> **关键约束**：活物品体系全程不执行任何 `forceLoad` / 区块 ticket。
> 活末影箱的路由传输**只在「源容器与目标容器的区块同时处于已加载状态」的 tick 才能完成**。
> 若要让远距离、无人值守的传输持续工作，必须由外部手段（玩家在附近、出生点区块、
> 区块加载器类模组）保持两端区块加载——系统本身不负责加载区块。

### 10.2 注册者容器区块卸载

当注册者容器所在的区块被卸载时，`onChunkUnload()` 会清理所有以该容器为注册者的路由（通过 `registrarKeyIndex` 反向索引查找），防止路由泄漏。

---

## 11. Tooltip 显示

### 11.1 显示内容

v12 起 Tooltip 按三态分别显示，**必须明确标注当前模式** —— 直连与路由的物理后果不同，
玩家需要一眼看出自己处于哪种模式。

| 状态 | 显示内容 |
|------|---------|
| **直连模式**（绑定 + 堆叠 1） | "绑定: xxx"（紫加粗） + "模式: 直连玩家末影箱"（青色） |
| **专属频道**（绑定 + 堆叠 ≥ 2） | "绑定: xxx"（紫加粗） + "绑定频道: N" + "路由: X条" |
| **公共频道**（未绑定） | "公共频道: N" + "路由: X条" |
| 高级模式（F3+H） | 每条路由的详细信息（物品类型、位置、槽位） |

> **措辞说明**：使用「绑定频道」而非「专属频道」，避免玩家误解为「别人看不到」。
> 频道是命名空间而非权限（见 §8.2）。

### 11.2 高级模式路由明细（F3+H）

开启高级提示后，每条路由额外显示一行明细，格式统一为：

```
物品类型 @ <位置> slot=<源槽位>
```

`<位置>` 按路由来源分两种：

| 来源 | `<位置>` 格式 | 示例 |
|------|-------------|------|
| 方块容器 | `<维度> <坐标>`（维度来自 `dimKey`，坐标为 `BlockPos.toShortString()`） | `minecraft:overworld X:12, Y:64, Z:-8` |
| 玩家背包 / 末影箱 | `<维度> player <玩家名>`（玩家名由服务端同步时按 UUID 解析，离线则回退 UUID） | `minecraft:overworld player Steve` |

- **维度必显**：活末影箱路由可跨维度，因此高级明细始终包含维度键（早期版本方块容器只显示坐标、缺维度，后续已修正）。
- **玩家名服务端解析**：`EntryDisplay.playerName` 由 `EnderChannelSyncPacket.fromRegistry` 在服务端用
  `MinecraftServer.getPlayerList().getPlayer(uuid)` 解析后下发；玩家离线时解析为 `null`，
  客户端回退到 `containerKey` 中的 UUID 字符串。
- `containerKey`（`"player_<uuid>"` / `"player_<uuid>_ender_chest"`）仍随包下发，
  用于客户端判定条目类型为玩家容器，以及离线时的 UUID 兜底显示。

> **v12 变更**：移除了原来的「路由: X条/共Y条」中的「共Y条」。
> 该数字是全服所有频道（含其他玩家的专属频道）的路由总和，对玩家是纯噪音，
> 且会随他人建频道而波动。

### 11.2 实现

```java
@Override
public void addToTooltip(Item.TooltipContext context,
                         Consumer<Component> tooltipAdder,
                         TooltipFlag flag,
                         ItemStack stack) {
    LivingEnderChestData data = LivingEnderChestData.of(stack);
    EnderChannelData channel = data.channel();

    tooltipAdder.accept(Component.nullToEmpty(""));
    tooltipAdder.accept(Component.translatable("tooltip.livingitem.ender_chest.status"));

    if (channel.boundPlayerUuid().isPresent()) {
        // 直连模式 —— 统一显示口径：实时解析 → 显示缓存 → 短 UUID
        String name = OwnerNameResolver.displayName(
            channel.getPlayerUuid().orElseThrow(), channel.boundPlayerName().orElse(null));
        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.ender_chest.bound_player", name)
            .withStyle(style -> style.withColor(0xDD44FF).withBold(true)));
    } else {
        // 路由模式 — 从客户端缓存读取（键为复合键，显示值取堆叠数）
        EnderChannelKey key = EnderChannelKey.of(stack);
        var snapshot = EnderChannelClientCache.getSnapshot(key);

        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.ender_chest.channel", key.count())
            .withStyle(style -> style.withColor(0xCC66FF)));
        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.ender_chest.routes", snapshot.channelSize(), snapshot.totalRoutes())
            .withStyle(style -> style.withColor(0xAA88FF)));

        // 高级模式显示详细路由
        if (snapshot.channelSize() > 0 && flag.isAdvanced()) {
            for (var entry : snapshot.entries()) {
                String locStr;
                if (entry.sourcePos() != null) {
                    locStr = entry.sourcePos().toShortString();
                } else if (entry.dimKey() != null) {
                    locStr = entry.dimKey();
                } else {
                    locStr = "???";
                }
                tooltipAdder.accept(Component.literal(
                    "  " + entry.itemType() + " @" + locStr + " slot=" + entry.sourceSlot())
                    .withStyle(style -> style.withColor(0x9966CC).withItalic(true)));
            }
        }
    }
}
```

### 11.3 客户端缓存同步

路由信息通过 `EnderChannelSyncPacket`（S2C）从服务端同步到客户端 `EnderChannelClientCache`。

**v6 延迟同步机制**：

路由变化时不再立即发包，而是标记频道为 dirty，在 tick 末尾统一同步：

```
服务端 EnderChannelRegistry.offer/remove
  └─ syncChannelToAll(key)
      └─ dirtyChannels.add(key)                  ← 仅标记 dirty，不发包

LivingItem.onServerTick（L4，每 tick 收口调用一次）
  └─ EnderChannelRegistry.flushDirtyChannels()
      └─ for each dirty key:
          ├─ 构造 EnderChannelSyncPacket
          └─ 发送给所有在线玩家
              └─ 客户端 EnderChannelClientCache.update(key, ...)
                  └─ Tooltip 读取 EnderChannelClientCache.getSnapshot(key)
```

**为什么需要延迟同步？** 同一个 tick 内，push 端注册路由和 pull 端提取删除路由可能交替发生。如果每次变化都立即同步，客户端会收到"有路由→无路由→有路由"的闪烁序列，导致 Tooltip 闪烁。延迟同步将同一 tick 内的所有变化合并为一次同步（最终状态），消除闪烁。

`EnderChannelClientCache` 使用 `ConcurrentHashMap` 存储，确保网络线程写入和渲染线程读取的线程安全。

**v12 变更1：沿用广播，不做定向投递**

专属频道是命名空间而非权限（§8.2），其路由不视为隐私信息，
因此 `flushDirtyChannels()` 仍广播给所有在线玩家，保持「构造 1 个包 + 发 N 次」的开销。
这避免了定向投递带来的一系列问题：

- 不需要 `PlayerEvent.PlayerLoggedIn` 全量快照补偿
- 不存在「owner 离线期间频道清空包发不出去 → 重连后客户端缓存陈旧」的离线黑洞

**v12 变更2：客户端缓存淘汰**

频道键空间为「堆叠数 1~64 × (玩家数 + 1)」，长在线客户端会持续累积快照。
`EnderChannelClientCache.update()` 在 `channelSize == 0` 时**移除**条目而非覆盖成空快照。

> v11 及之前 `EnderChannelClientCache.clear()` / `removeChannel()` 全项目零调用者，
> 缓存只增不减；v12 补上了淘汰路径。

---

## 12. 已知问题与修复记录

### 12.1 跨容器路由 targetSlot 误绑定

**问题**：跨容器场景下 `targetSlot` 被设为活末影箱在当前容器中的槽位，容器刷新时路由被误清理。

**修复**：将跨容器场景下的 `targetSlot` 设为 `-1`，避免路由与活末影箱的具体槽位绑定。

> **v9 更新**：此问题已通过 `validateRoutes()` 统一验证方法彻底解决。`targetSlot` 现在始终记录真实槽位，`validateRoutes()` 通过 `activeTargetSlots` 参数判断活末影箱是否还在，不再依赖 `targetSlot >= 0` 的硬编码条件。

### 12.2 注册者容器路由泄漏

**问题**：注册者容器区块卸载时，跨容器路由未被清理，导致路由泄漏。

**修复**：新增 `registrarContainerKey` 字段和 `removeStaleRoutesByRegistrarKey()` 方法，实现按注册者容器隔离清理。

### 12.3 Tooltip 路由闪烁

**问题**：路由模式下 Tooltip 中路由条目频繁闪烁（消失又出现）。原因是 `syncChannelToAll()` 在每次路由变化时立即发包，同一 tick 内 push 端注册路由和 pull 端提取删除路由交替发生，客户端收到"有路由→无路由"的闪烁序列。

**修复**：引入延迟同步机制。`syncChannelToAll()` 不再立即发包，只标记频道为 dirty；`flushDirtyChannels()` 由 `LivingItem.onServerTick`（L4）每 tick 收口调用一次，统一同步所有 dirty 频道（不再随容器数重复调用）。同一 tick 内的所有变化合并为一次同步（最终状态），消除闪烁。

---

## 13. 调试指南

### 13.1 查看路由表

在游戏中通过 Tooltip（F3+H 高级模式）查看当前频道的路由条目。

### 13.2 日志输出

启用 debug 日志可查看路由注册、消费和清理的详细记录：
```
EnderChannelComponent: cleaned N stale routes at tick T
```

### 13.3 常见问题排查

| 问题 | 可能原因 | 排查方法 |
|------|---------|---------|
| 物品不传输 | 频道不匹配 | 检查两端活末影箱堆叠数是否相同 |
| 路由丢失 | 区块卸载 | 检查源容器和注册者容器是否在同一区块 |
| 传输速度慢 | 轮询调度 | 正常现象，多个路由条目轮流调度 |
| 直连模式不工作 | 玩家离线 | 直连模式需要玩家在线 |

---

### 12.3 v5 架构变更 (2026-07-28)

**变更1：EnderChannelData 字段类型调整**

`boundPlayerUuid` 从 `Optional<UUID>` 改为 `Optional<String>`，序列化时直接存储 UUID 字符串，避免 Codec 兼容性问题。运行时通过 `getPlayerUuid()` 转换回 `UUID`。

**变更2：反向索引优化**

`EnderChannelRegistry` 新增 `posIndex`（BlockPos → 路由条目）和 `keyIndex`（容器 key → 路由条目）两个反向索引。路由注册/移除时同步维护，`cleanStaleSourceRoutes()` 使用反向索引后时间复杂度从 O(所有路由) 优化到 O(相关路由)。

**变更3：tick() 使用 entries 参数**

`LivingEnderChestFunction.tick()` 从遍历全容器查找活末影箱槽位改为直接从 `entries` 参数读取，消除冗余扫描。

**变更4：EnderChannelClientCache 线程安全**

客户端缓存使用 `ConcurrentHashMap` 替代普通 `HashMap`，确保网络线程写入和渲染线程读取的线程安全。

---

### 12.4 v6 架构变更 (2026-07-28)

**变更1：延迟同步机制（Deferred Sync）**

`syncChannelToAll()` 不再在每次路由变化时立即发包，只标记频道为 dirty。新增 `flushDirtyChannels()` 方法，由 `LivingItem.onServerTick`（L4）每 tick 收口调用一次，统一同步所有 dirty 频道。

修复 Tooltip 路由闪烁问题：同一 tick 内 push 端注册路由和 pull 端提取删除路由交替发生时，延迟同步将所有变化合并为一次同步（最终状态），消除"有路由→无路由"的闪烁序列。

---

### 12.5 v7 架构变更：路由提取指针推进修正 (2026-07-28)

**问题**：无黑白名单时，`routeExtract()` 中 `peek()` 先推进指针再验证条目，失效条目被 `remove()` 时 `nextIndex` 再次调整，导致指针抖动，提取顺序出现"部分随机"现象。

**根因**：`peek()` 和 `remove()` 各自独立修改 `nextIndex`，两步操作非原子：

```
peek()  →  nextIndex = (oldIndex + 1) % size  （推进）
remove() →  if idx < nextIndex: nextIndex--    （回退）
```

失效条目被跳过时，指针经历了"推进→回退"的抖动，相邻条目可能被跳过。

**修复**：新增 `peekEntry()` 和 `advancePointer()` 方法，将"查看"和"推进"分离：

- `peekEntry(channel)` — 返回当前 `nextIndex` 位置的条目，不推进指针
- `advancePointer(channel)` — 推进 `nextIndex` 到下一个位置

`routeExtract()` 改为：先 `peekEntry()` 查看 → 验证有效性 → 无效则 `remove()`（`nextIndex` 自动修正）→ 有效则 `advancePointer()` + 提取。

**效果**：指针仅在条目验证通过后才推进，失效条目被 remove 时指针自然指向下一个条目，消除抖动。

### 12.6 v8 架构重构：Deque 替代 List+nextIndex (2026-07-28)

**背景**：v7 修复了指针抖动 bug，但 `List<Entry> + nextIndex` 的设计本质上是手动模拟轮询，
导致 `peekEntry()`/`advancePointer()`/`peek()` 三个方法协作管理一个指针，概念复杂且容易出错。

**重构**：用 `ArrayDeque` 天然实现轮询，消除手动指针管理。

| 改动前 | 改动后 |
|--------|--------|
| `List<Entry> + nextIndex` | `Deque<Entry>` |
| `peekEntry()` + `advancePointer()` | `poll()` 取出头部 |
| 保留条目 = 不动列表 | `reoffer()` 放回尾部 |
| 丢弃条目 = `remove()` + 指针调整 | `poll()` 已取出，不还回去 |
| `contains()` = O(N) 线性扫描 | `RouteKey` HashSet = O(1) |
| 清理 = 遍历+删除+指针调整 | 收集后删除，不触碰 Deque 迭代器 |
| `findChannelForEntry()` = O(C×N) | `entryToChannel` = O(1) |

**代码量变化**：~580 行 → ~500 行，消除 `nextIndex`、`findChannelForEntry()`、`removeEntryFromChannel()`。

**安全设计**：热路径（`poll`/`reoffer`/`offer`/`contains`）只做单元素操作，永不触发迭代器的 `ConcurrentModificationException`。
清理路径（`removeIf`/`removeStaleRoutesInternal`）使用"收集后删除"模式，迭代期间不修改 Deque。

**核心逻辑变更**：

```java
// 改动前：查看→验证→推进→删除（三步骤）
entry = registry.peekEntry(channel);    // 看
if (invalid) { registry.remove(...); continue; }  // 删
registry.advancePointer(channel);       // 推进
extract...
if (sourceEmpty) { registry.remove(...); }  // 删

// 改动后：取出→验证→决定是否还回去（单操作）
entry = registry.poll(channel);         // 取出（已从队列移除）
if (invalid) { continue; }              // 丢弃（不还回去）
extract...
if (sourceEmpty) { /* 丢弃 */ }         // 不还回去
else { registry.reoffer(channel, entry); }  // 放回尾部
```

---

### 12.7 v9 架构重构：统一路由验证 + functionSlots 缓存 (2026-07-29)

**问题1：路由注销 API 碎片化**

5 个独立清理方法（`removeStaleRoutes`、`removeStaleEnderChestRoutes`、`removeStaleRoutesByRegistrarKey`、`cleanStaleSourceRoutes`、`removeStaleRoutes(containerKey)`）分属 2 个调用者，存在重复清理（`removeStaleEnderChestRoutes` 被两个函数各调一次），且调用者需自行拼凑调用顺序。

**问题2：活末影箱被拿走后路由不清理**

`EnderRouteManager.registerRoute()` 硬编码 `targetSlot = -1`，导致 `removeStaleEnderChestRoutes` 的条件 `targetSlot >= 0` 永远不满足，活末影箱被拿走后路由残留。放回后旧路由仍在，`contains()` 返回 true，新路由无法注册。

**问题3：活漏斗被拿起到鼠标后路由不清理**

`LivingEnderChestFunction.tick()` 传 `null` 给 `activeRegistrarSlots`，跳过注册者检查，导致活漏斗被拿走后路由残留。

**修复1：`validateRoutes()` 统一验证方法**

替代旧版 5 个方法，一次遍历完成注册者/目标/源物品三项检查。通过 3 个反向索引（posIndex + keyIndex + **registrarKeyIndex** 新增）收集相关路由，去重后遍历。

**修复2：`EnderRouteManager.registerRoute()` 接收 `targetSlot` 参数**

路由条目正确记录活末影箱所在槽位，`validateRoutes()` 通过 `activeTargetSlots` 参数判断活末影箱是否还在。

**修复3：`TickContext.functionSlots` 缓存**

`processContext()` 分组时一次性填充各功能的活跃槽位集合，功能类通过 `tick.getFunctionSlots("living_hopper")` / `tick.getFunctionSlots("living_ender_chest")` O(1) 读取，无需遍历容器。`LivingEnderChestFunction.tick()` 现在也扫描活漏斗槽位，空集 = 所有路由的注册者不在 → 立即清理。

| 维度 | 旧版 | v9 |
|------|------|-----|
| API 数量 | 5 个公开方法 | 1 个 `validateRoutes` |
| 调用次数 | 6 次（含重复） | 2 次（无重复） |
| 查找方式 | 全频道扫描 ×3 | 反向索引 ×1 |
| 槽位查找 | 各功能类遍历容器 O(N) | `functionSlots` 缓存 O(1) |
| 活末影箱被拿走 | 路由残留 | 立即清理 |
| 活漏斗被拿走 | 路由残留 | 立即清理 |

---

### 12.8 v10 贪心提取策略 (2026-07-29)

**问题：轮询调度不考虑输出槽状态**

多 push 一 pull 场景下（如铁锭+金锭），pull 端轮询提取铁锭后，下一 tick 轮询到金锭，但输出槽有铁锭无法堆叠，传输停止。只有拿走铁锭后才能继续，用户体验差。

**根因**：`poll(channel)` 严格按 Deque 头部取出，`reoffer` 放回尾部，不考虑输出槽已有物品类型。

**修复：`preferredItemType` 偏好提取**

1. `LivingEnderChestAccessor` 新增 `preferredItemType` 字段
2. `TransferPipeline.execute()` 创建 source accessor 后，检查 target 槽位物品类型并设置偏好
3. `EnderChannelRegistry.peek(channel, filterData, preferredItemType)` 优先返回匹配偏好类型的条目
4. `EnderChannelRegistry.poll(channel, preferredItemType)` 优先取出匹配偏好类型的条目
5. 找不到匹配条目时，回退到正常轮询（头部条目）

**效果**：输出槽有铁锭时，优先继续提取铁锭（可堆叠）；铁锭没了或满了，自然回退到金锭。无需白名单即可实现"贪心堆叠"行为。

| 维度 | 旧版（纯轮询） | v10（贪心提取） |
|------|----------------|-----------------|
| 提取策略 | 严格轮询，不考虑输出槽 | 偏好匹配输出槽物品类型 |
| 铁锭+金锭场景 | 铁锭→金锭（卡住）→停止 | 铁锭→铁锭→...→金锭 |
| 需要白名单 | 是（才能单独提取指定物品） | 否（默认贪心，白名单仍可用） |
| 回退行为 | N/A | 偏好类型无匹配时回退轮询 |

---

### 12.9 v12 架构变更：频道键复合化与三态模型 (2026-09-01)

**背景**

v11 及之前，频道就是一个 `int`（= 活末影箱堆叠数），工作模式是二元的：
`boundUuid != null` → 直连模式（完全绕过路由表，堆叠数无意义）；否则 → 路由模式。
这导致绑定玩家的活末影箱**无法使用频道机制** —— 一旦绑定就永久直连，
「堆叠数 = 频道号」这套玩法对绑定物品完全失效。

**需求**：绑定玩家的活末影箱，堆叠数 = 1 时直连玩家末影箱；堆叠数 ≥ 2 时使用玩家专属频道。

**变更1：新增 `EnderChannelKey` 复合键**

```java
public record EnderChannelKey(@Nullable UUID owner, int count) {}
```

`owner == null` 表示公共频道。牵连改动：

| 位置 | v11 | v12 |
|------|-----|-----|
| `EnderChannelRegistry.channels` | `Map<Integer, ChannelData>` | `Map<EnderChannelKey, ChannelData>` |
| `EnderChannelRegistry.entryToChannel` | `Map<EnderChannelEntry, Integer>` | `Map<EnderChannelEntry, EnderChannelKey>` |
| `EnderChannelRegistry.dirtyChannels` | `Set<Integer>` | `Set<EnderChannelKey>` |
| `EnderChannelSyncPacket.channel` | `int` | `EnderChannelKey` |
| `EnderChannelClientCache` 缓存键 | `int` | `EnderChannelKey` |
| `LivingEnderChestAccessor.getChannel()`（旧名，已废弃） | `int` | `getChannelKey()` → `EnderChannelKey` |
| `validateRoutes` 第三参数 | `Set<Integer> activeTargetSlots` | `Map<Integer, EnderChannelKey> targetKeysBySlot` |

**协议编码**：`writeBoolean(hasOwner)` +（可选）`writeUUID` + `writeVarInt(count)`。
无状态、无句柄表 —— 客户端可独立从 DataComponent + `getCount()` 算出同样的键，
因此服务端无需下发「键的计算方式」。

> 曾考虑「服务端维护 key → int 句柄映射，包里仍传 int」以实现零协议改动，
> 但该方案要求客户端维护与服务端**分配顺序完全一致**的句柄表，
> 客户端未见过的频道无法算出句柄，故排除。

**变更2：三态模型**

| 模式 | 条件 | 路由表 |
|------|------|--------|
| 直连模式 | 绑定 && count == 1 | ❌ 绕过 |
| 专属频道 | 绑定 && count >= 2 | ✅ 使用 |
| 公共频道 | 未绑定 | ✅ 使用 |

**变更3：修复 `filterData` 在绑定分支被丢弃**

v11 的绑定分支把 `filterData` 硬设为 `null`（因为「绑定 = 直连」，过滤交给 `FilteredSlotAccessor`）。
三态下绑定的末影箱可能处于专属频道（路由模式），必须保留 `filterData`
供 `registry.peek(key, filterData, ...)` 预过滤，否则黑白名单在专属频道失效。

**变更4：`validateRoutes` 检查 2 增加频道键比对**

修复堆叠数变化导致的路由泄漏，详见 [§9.1.1](#911-检查-2-为什么必须比对频道键v12-新增)。

**变更5：移除 `totalRoutes`**

原「路由: X条/共Y条」中的「共Y条」是全服所有频道（含他人专属频道）的总和，
对玩家是噪音且会随他人操作波动。Tooltip 改为只显示本频道条数。

**变更6：删除零调用者的死代码**

`getChannels()` / `getActiveChannelCount()` / `getChannelSnapshot()` /
`getEntries()` / `getChannelSize()` / `getTotalRouteCount()` /
`ChannelSnapshot` record 全项目无外部调用者，一并删除，
避免为复合键改造增加无谓的表面积。

**变更7：客户端缓存补淘汰路径**

`EnderChannelClientCache.update()` 在 `channelSize == 0` 时移除条目。
v11 及之前 `clear()` / `removeChannel()` 全项目零调用者，缓存只增不减。

**刻意保留的设计（不要"顺手优化"掉）**

- **同步沿用广播**：专属频道是命名空间而非权限（§8.2），路由不视为隐私。
  定向投递会引入离线黑洞与登录补偿问题，收益为零。
- **不做持有者鉴权**：绑定信息跟随物品流转，谁持有谁就能接入该频道。

---

## 14. 验证清单

> 重构或架构迁移后，必须逐项验证以下用例。标注 `(→ 12.X)` 的条目来源于历史 bug，不可省略。

### 14.1 三态切换

- [ ] 未绑定玩家 → 公共频道，堆叠数 = 频道号
- [ ] 绑定玩家 + 堆叠数 1 → 直连模式，直接读写玩家末影箱
- [ ] 绑定玩家 + 堆叠数 ≥ 2 → 专属频道，走路由表且与其他玩家频道隔离
- [ ] 直连模式下玩家离线时跳过传输
- [ ] **专属频道在玩家离线时仍能工作**（物品不进玩家背包，只注册指针）(→ v12 关键收益)
- [ ] 解绑后恢复公共频道
- [ ] 拆/合堆叠可切换模式，且 Tooltip 正确反映当前模式 (→ §3.1)

### 14.2 路由模式

- [ ] 活漏斗 target 指向活末影箱时注册路由到全局路由表
- [ ] 活漏斗 source 指向活末影箱时从路由表提取物品
- [ ] 同频道多个源物品轮询公平调度
- [ ] 频道号=堆叠数，不同堆叠数的活末影箱在不同频道
- [ ] 路由条目去重：同一源物品不重复注册
- [ ] 贪心提取：输出槽有铁锭时优先继续提取铁锭，而非轮询到金锭（→ 12.8）
- [ ] 贪心回退：偏好类型无匹配路由时，回退到正常轮询提取其他类型

### 14.3 跨容器路由

- [ ] 活漏斗 source 越界 + target 是活末影箱时，路由仍能注册（→ 10.9）
- [ ] 跨容器路由的 targetSlot 设为 -1，不绑定具体槽位（→ 12.1）
- [ ] 注册者容器区块卸载时，跨容器路由被清理（→ 12.2）

### 14.4 路由清理

- [ ] 源物品被移走后，路由被清理（validateRoutes 检查3：源物品验证）
- [ ] 活末影箱被移走后，相关路由被清理（validateRoutes 检查2：目标验证）
- [ ] 活漏斗被拿起到鼠标后，路由被清理（validateRoutes 检查1：注册者验证，空集触发）
- [ ] 区块卸载时，该区块所有相关路由被清理（onChunkUnload）
- [ ] 三个反向索引正确维护：路由注册/移除时 posIndex、keyIndex、registrarKeyIndex 同步更新
- [ ] validateRoutes 使用反向索引，不遍历所有频道
- [ ] TickContext.functionSlots 缓存正确填充，功能类 O(1) 读取

### 14.5 过滤规则

- [ ] 活末影箱的过滤规则（黑白名单）在路由提取时生效
- [ ] peek(channel, filterData) 正确过滤不匹配的源物品

### 14.6 Tooltip 与同步

- [ ] 路由模式显示频道号和路由数量
- [ ] 直连模式显示绑定玩家（紫色加粗；实时解析名字，离线且无缓存时显示短 UUID）
- [ ] 高级模式（F3+H）显示每条路由的详细信息
- [ ] 客户端缓存与服务端同步：路由变化后 Tooltip 立即更新
- [ ] EnderChannelClientCache 线程安全（ConcurrentHashMap）
- [ ] 延迟同步：同一 tick 内路由注册+删除不会导致 Tooltip 闪烁（→ 12.3）

### 14.7 数据持久化

- [ ] boundPlayerUuid 以字符串形式序列化，运行时通过 getPlayerUuid() 转换
- [ ] 解绑后 EnderChannelData 为 EMPTY，不残留旧数据
---

## 15. 容器宿主口径：取玩家所在位置（2026-12-20 改口径）

**末影箱里的所有活物品取玩家所在位置。** `EnderChestContainerContext#getAnchor()` 返回
`AtPlayer(主人)`（回归：`EnderChestContextTest`；信标分派由
`BeaconHostDispatchTest#enderChestContent_usesOwnerPlayerHost` 守住）。

| 功能 | 现行行为 |
|---|---|
| **活工具主动模式 / 射线微调** | origin = 玩家眼睛（`AtPlayer`）⇒ 开机并微调，与玩家物品栏同路 |
| **活工具辅助模式（被动）** | 末影箱按玩家随身背包看（2026-12-20）：直存活工具按玩家宿主上报 K2（`HostRef.ofPlayer(主人 UUID, -1)`），服务端 `CarriedLivingItems` 同步扫末影箱并支持写回 ⇒ 两端同源。速度合并 2026-12-20 起与物品栏顶层一视同仁逐把相加（取消 2026-10-27「背包只取最高」）；写回：直存写末影箱槽位、箱内活背包内容走背包 handler |
| **活TNT** | 锚点 = 玩家 ⇒ 在主人在处引爆（引信与熄灭规则见 [living-tnt-tech](living-tnt-tech.md) §4.1） |
| **活信标** | 玩家宿主：从玩家处开光、施 buff，与信标在玩家物品栏同路 |
| **掉落掷骰（活耕地 / 活树苗 / 活背包内容）** | `lootOrigin()` = 主人所在方块（见 [性能日志排查](../buffer/2026-12-20-性能日志排查.md) §1.1） |
| **活末影箱本体** | 路由功能不受影响：走 `getOwnerPlayer()`，不走锚点 |

**历史（2026-10-27 → 2026-12-20）**：`D-container-18` 曾把本类锚点显式覆写为 `null`
（「存放处」），连带口径是末影箱里的活工具不开机、活 TNT 不炸、活信标不开光。当时担心的
是默认退化成 `AtPlayer` 后，K2 把末影箱里的工具当「玩家宿主」上报 ⇒ 客户端算进随身辅助、
服务端 `CarriedLivingItems` 不展开末影箱 ⇒ 两端速度不同源（「方块破坏又恢复」路）。
2026-12-20 用户改口径为「末影箱里的所有活物品取玩家所在位置」，锚点改回 `AtPlayer(主人)`；
同日进一步拍板「**末影箱彻底按玩家随身背包看待**」，两端已成对补齐：K2 上报按玩家宿主
（直存 `hostSlot = -1`、箱内活背包 `hostSlot = HostRef.enderChestHostSlot(箱内槽位)` 偏移编码，与物品栏槽位错开防 K2 键相撞），服务端 `CarriedLivingItems`
扫末影箱直存内容 + 箱内已活化容器一层，写回写末影箱槽位或背包 handler ⇒ **不再存在两端不同源**。
以后改锚点或改 K2 上报，必须同时检查 `CarriedLivingItems` 与 `LivingToolFunction#hostRefOfContext`。

**不受影响**：信标在**玩家物品栏**里的玩家宿主光束（那是 `SimpleContainerContext`，不是本类）；
活末影箱**本体**的路由功能（走 `getOwnerPlayer()`）；末影箱方块本身仍不 tick / 不开盖 / 不发光
（世界扫描发现不了它，内容由 `processEnderChest` 按玩家锚定容器 tick）。
