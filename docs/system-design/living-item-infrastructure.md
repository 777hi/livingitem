# 活物品基础设施系统设计

> **适用版本**: Minecraft 1.21.1 + NeoForge 21.1.x

## 目录

- [1. 概述](#1-概述)
  - [1.1 什么是"活物品基础设施"](#11-什么是活物品基础设施)
  - [1.2 基础设施分层](#12-基础设施分层)
  - [1.3 核心设计原则](#13-核心设计原则)
  - [1.4 架构取舍判据](#14-架构取舍判据)
- [2. 容器抽象层](#2-容器抽象层)
  - [2.1 接口拆分概览](#21-接口拆分概览)
  - [2.2 LivingContainer — 基础物品读写](#22-livingcontainer--基础物品读写)
  - [2.3 SlotInfoProvider — 槽位能力查询](#23-slotinfoprovider--槽位能力查询)
  - [2.4 ContainerSync — 客户端同步](#24-containersync--客户端同步)
  - [2.5 ContainerIdentity — 身份标识](#25-containeridentity--身份标识)
  - [2.6 TickableContainerContext — 可 tick 的容器上下文（1a-3）](#26-tickablecontainercontext--可-tick-的容器上下文1a-3)
- [3. 容器发现与缓存](#3-容器发现与缓存)
  - [3.1 拉取模型（Pull Model）](#31-拉取模型pull-model)
  - [3.1.1 异常隔离（2026-10-30，R-01）](#311-异常隔离2026-10-30r-01)
  - [3.2 ContainerChunkCache — 容器区块缓存](#32-containerchunkcache--容器区块缓存)
  - [3.2.1 强制加载入口清单（2026-09-18 全量排查）](#321-强制加载入口清单2026-09-18-全量排查)
  - [3.2.2 越界爆炸的处理逻辑（D-tnt-01 / D-tnt-03）](#322-越界爆炸的处理逻辑d-tnt-01--d-tnt-03)
  - [3.3 大箱子去重](#33-大箱子去重)
  - [3.4 进程级 static 缓存的生命周期（F-2，2026-10-05）](#34-进程级-static-缓存的生命周期f-22026-10-05)
  - [3.5 运行时缓存（ContainerRuntimeCache）的生命周期（方案 A，2026-10-11）](#35-运行时缓存containerruntimecache的生命周期方案-a2026-10-11)
- [4. 容器类型检测与访问](#4-容器类型检测与访问)
  - [4.1 三种容器来源](#41-三种容器来源)
  - [4.2 玩家背包处理](#42-玩家背包处理)
  - [4.3 玩家末影箱处理](#43-玩家末影箱处理)
  - [4.4 生存模式 vs 创造模式](#44-生存模式-vs-创造模式)
  - [4.5 世界方块容器处理](#45-世界方块容器处理)
- [5. 模组容器兼容](#5-模组容器兼容)
  - [5.1 设计理念](#51-设计理念)
  - [5.2 ContainerCompatibilityConfig — 容器兼容性配置](#52-containercompatibilityconfig--容器兼容性配置)
  - [5.3 ContainerRule — 容器规则](#53-containerrule--容器规则)
  - [5.4 扩展方式](#54-扩展方式)
  - [5.5 Container 接口槽位过滤 — 模拟玩家操作](#55-container-接口槽位过滤--模拟玩家操作)
  - [5.6 IItemHandler.insertItem 槽位参数不可靠问题](#56-iitemhandlerinsertitem-槽位参数不可靠问题)
- [6. 容器大小自动解析](#6-容器大小自动解析)
  - [6.1 列数推断](#61-列数推断)
  - [6.2 SimpleContainerContext.getWidth() 的宽解析](#62-simplecontainercontextgetwidth-的宽解析)
  - [6.3 SlotResolver — 槽位方向解析](#63-slotresolver--槽位方向解析)
- [7. 统一容器上下文实现](#7-统一容器上下文实现)
  - [7.1 SimpleContainerContext](#71-simplecontainercontext)
  - [7.2 物品写入策略：统一走 IItemHandler（2026-08-17 起移除 Container 优先写入）](#72-物品写入策略统一走-iitemhandler2026-08-17-起移除-container-优先写入)
  - [7.3 玩家盔甲槽绕过](#73-玩家盔甲槽绕过)
  - [7.4 客户端同步实现](#74-客户端同步实现)
- [8. Tick 执行模型](#8-tick-执行模型)
  - [8.1 总体流程](#81-总体流程)
  - [8.2 processContext — 按功能分组执行](#82-processcontext--按功能分组执行)
  - [8.3 TickContext — Tick 级临时状态](#83-tickcontext--tick-级临时状态)
  - [8.4 脏槽位批量同步](#84-脏槽位批量同步)
  - [8.5 跨容器虚影防护与大箱匹配 — syncWorldContainer 容器归属验证](#85-跨容器虚影防护与大箱匹配--syncworldcontainer-容器归属验证)
  - [8.6 ContainerSnapshot — 容器快照](#86-containersnapshot--容器快照)
  - [8.7 ContainerFluidData — 容器流体数据（通用流体框架）](#87-containerfluiddata--容器流体数据通用流体框架)
- [9. SlotAccessor 存储后端抽象](#9-slotaccessor-存储后端抽象)
  - [9.1 设计目标](#91-设计目标)
  - [9.2 接口定义](#92-接口定义)
  - [9.3 模拟优先传输模式](#93-模拟优先传输模式)
  - [9.4 Accessor 实现类型](#94-accessor-实现类型)
  - [9.5 FilteredSlotAccessor — 过滤装饰器](#95-filteredslotaccessor--过滤装饰器)
  - [9.6 SlotAccessorFactory — 注册式工厂](#96-slotaccessorfactory--注册式工厂)
  - [9.7 SlotInteractions — 注册式槽位交互](#97-slotinteractions--注册式槽位交互)
  - [9.7.1 TransferTargetPolicy — 注册式传输目标接管（2026-11-01）](#971-transfertargetpolicy--注册式传输目标接管2026-11-01)
  - [9.8 Mixin 层约定](#98-mixin-层约定)
- [10. 性能监控](#10-性能监控)
  - [10.1 PerfMetrics](#101-perfmetrics)
  - [10.2 性能优化策略汇总](#102-性能优化策略汇总)
  - [10.3 性能判读：`PerfMetrics` 的覆盖盲区（血的教训）](#103-性能判读perfmetrics-的覆盖盲区血的教训)
- [11. Tooltip 渲染机制（客户端）](#11-tooltip-渲染机制客户端)
  - [11.1 数据链路](#111-数据链路)
  - [11.2 信息的三类来源](#112-信息的三类来源)
  - [11.3 关键结论](#113-关键结论)
  - [11.4 与电力层 telemetry 的关系](#114-与电力层-telemetry-的关系)
- [12. 关键文件索引](#12-关键文件索引)

---

## 1. 概述

### 1.1 什么是"活物品基础设施"

活物品模组的核心逻辑是：**让容器中的物品自动执行 tick 逻辑**。要实现这一点，需要解决一系列基础问题：

- 如何发现世界中哪些容器需要处理？
- 如何统一访问不同类型的容器（箱子、漏斗、玩家背包、末影箱、模组容器）？
- 如何在不同容器间传输物品？
- 如何保证高效，不卡死服务端？

活物品基础设施就是解决这些问题的底层系统，它为上层的功能类（活熔炉、活漏斗、活末影箱等）提供统一的容器访问能力。

### 1.2 基础设施分层

```
┌──────────────────────────────────────────────────────────────────┐
│  领域层：domain/hopper/, domain/chest/, domain/ender/, ...       │
│  ─────────────────────────────────────────────────────────────── │
│  API 层：LivingItemFunction, HasDirection, HasContainerData,     │
│          RouteRegistrar（路由注册方标记）                        │
│  ─────────────────────────────────────────────────────────────── │
│  传输层：SlotAccessor (Plain/LivingChest/EnderChest/Neighbor)    │
│          + FilterData, FilteredSlotAccessor                      │
│  ─────────────────────────────────────────────────────────────── │
│  容器抽象层：ContainerContext, TickContext, ContainerSnapshot    │
│  ─────────────────────────────────────────────────────────────── │
│  容器发现层：ContainerChunkCache, ContainerLivingItemHandler     │
│  ─────────────────────────────────────────────────────────────── │
│  兼容层：ContainerCompatibilityConfig, SlotResolver             │
│  ─────────────────────────────────────────────────────────────── │
│  NeoForge 能力系统：IItemHandler (Capabilities.ItemHandler)      │
└──────────────────────────────────────────────────────────────────┘
```

#### 1.2.1 分层判据与已接受债务（D-core-13 / D-container-28）

⚠️ **上图是概念分层，不是门禁判据。** 可机械校验的分层只有 `tools/gen_code_map.py` 的
`MODULE_LAYER`（L-1…L5）：`check_layers.py` 读同一张表，`tools/layer_baseline.txt` 记已接受
债务且**只减不增**。两张图不可互相替代 —— 判据以 `MODULE_LAYER` 为准。

- **新增顶层模块必须登记 `MODULE_LAYER`**：`layer_of()` 对未登记模块**回退 L3**（不报错），
  漏登记 = 门禁看不见自己的包；机制与后果见 `guides/code-map.md` §3.1（D-core-13）。
- **已接受债务以 `tools/layer_baseline.txt` 为准**（明细用 `check_layers.py --show` 列，
  不在此处复写）。接受理由与重访条件见 D-container-28；修掉一批后跑
  `--update-baseline` 收紧，**不得手改基线**。

### 1.3 核心设计原则

| 原则 | 说明 |
|------|------|
| **统一抽象** | 所有容器通过 `IItemHandler` 统一访问，不区分原版/模组 |
| **接口隔离** | `ContainerContext` 拆分为 4 个正交接口，功能类只依赖最小接口 |
| **拉取模型** | 不推送事件，而是每 tick 主动拉取所有含容器的区块 |
| **模拟优先** | 传输前先模拟，确认可行后再执行，rollback 仅作安全兜底 |
| **开闭原则** | 新增容器类型/存储类型通过注册机制扩展，无需修改核心代码 |

### 1.4 架构取舍判据

- **判据只有一条：这条抽象解决的是我们真实存在的问题吗？** 存在 ⇒ 学；不存在 ⇒ 记下但不做。不得以「第三方项目也这么干」为理由。
- **复杂度形状**：规模大 ≠ 复杂。按玩法域分包、各域彼此独立的项目，维护负担随文件数**线性**增长（宽）；本项目大部分文件是共享机制，改一处牵动全部活物品，负担随**耦合面**增长（深）。
- ⇒ 深耦合结构下，测试与机械门禁不是可选的洁癖，是必需。评估「抄不抄」先问**这个改动会牵动多少人**，而不是对照文件规模。
- **应用：入口类暂不拆（D-core-14）** —— `LivingItem` 同时承担组件装配与 tick 编排，是
  「编排单点可见」的合理集中，不是待修的双职责。拆分只改善阅读，成本是动 mod 构造期与
  tick 热路径（回归面覆盖全部领域）；触发条件 = 下次改 tick 编排 / 装配流程本身。

---

## 2. 容器抽象层

### 2.1 接口拆分概览

`ContainerContext` 已从上帝接口重构为组合接口，拆分为 4 个正交接口：

```
ContainerContext (组合接口，继承以下 4 个接口)
    ├── LivingContainer          — 基础物品读写
    ├── SlotInfoProvider         — 槽位能力查询
    ├── ContainerSync            — 客户端数据同步
    └── ContainerIdentity        — 身份标识 + 世界信息
```

### 2.2 LivingContainer — 基础物品读写

LivingContainer.java 是容器能力体系的最小接口，所有其他容器接口都继承它。

```java
public interface LivingContainer {
    int getSize();                                   // 容器总槽位数
    ItemStack getItem(int logicalSlot);              // 读取槽位物品
    void setItem(int logicalSlot, ItemStack stack);  // 写入槽位物品
    int getMaxStackSize();                           // 默认最大堆叠数
}
```

功能类如果只需要读写物品，依赖此接口即可。

### 2.3 SlotInfoProvider — 槽位能力查询

SlotInfoProvider.java 扩展 `LivingContainer`，增加槽位限制、物品验证、模拟插入等能力。

```java
public interface SlotInfoProvider extends LivingContainer {
    int getSlotLimit(int slot);                      // 槽位最大堆叠上限（模组槽位可能远超 64）
    boolean isItemValid(int slot, ItemStack stack);  // 物品是否能放入指定槽位
    int simulateInsertItem(int slot, ItemStack stack); // 模拟插入，返回实际可插入数量
    int getWidth();                                   // 容器列数（GUI 宽度）
}
```

**为什么需要 `getSlotLimit` 和 `simulateInsertItem`？**

- 模组容器（如抽屉、精妙背包）的槽位限制可能远超 64，甚至达到 1024+
- `simulateInsertItem` 比 `isItemValid` 更全面，因为它会考虑槽位中已有物品的堆叠情况
- 对于玩家盔甲槽位，非盔甲物品会返回 false，防止物品消失

### 2.4 ContainerSync — 客户端同步

ContainerSync.java 负责将服务端修改后的物品数据同步到客户端。

```java
public interface ContainerSync extends LivingContainer {
    void syncSlotToClients(int logicalSlot, ItemStack stack);
}
```

同步策略分两种：
- **玩家背包**：通过 `-2` 窗口 ID 发送，同时更新 `inventoryMenu` 和 `containerMenu`
- **世界容器**：遍历所有正在查看该容器的玩家，发送对应槽位的同步包

#### 2.4.1 原版广播能兜住什么、兜不住什么（2026-10-08 核实）

**先看原版机制**（源码事实，非推测）：

| 位置 | 行为 |
|------|------|
| `ServerPlayer.tick()` | **每 tick 无条件**调用 `containerMenu.broadcastChanges()` |
| `AbstractContainerMenu.broadcastChanges()` | 逐槽调 `synchronizeSlotToRemote(i, stack)` |
| `synchronizeSlotToRemote` | 判据 `if (!ItemStack.matches(remoteSlots.get(i), stack))` → 发 `ClientboundContainerSetSlotPacket` |
| `ItemStack.matches` | 数量相同 **且** `isSameItemSameComponents`（= `Objects.equals(stack.components, other.components)`） |

**探针实测结论**（`ItemStack.matches` 对以下变化**全部返回 `false`，即能检测**）：
置空 / 换成另一种物品 id / 数量变化。

**时序**：`MinecraftServer.tickServer()` → `fireServerTickPre()`（**活物品 tick 在此**）→ `tickChildren()` → `ServerPlayer.tick()` → `broadcastChanges()`。
⇒ 活物品 tick 跑在**原版广播之前**，同 tick 内的改动原版广播**当拍就能看到**。

**由此得出边界**：

| 改动类型 | 是否需要手动 sync | 原因 |
|---------|------------------|------|
| 物品置空 / 换 id / 数量变化（焚毁、转化、作物产出、熔炉烧炼…） | ❌ 不需要 | `ItemStack.matches` 能检测，原版广播兜住 |
| **只改自定义 DataComponent**（id/数量都没变） | ✅ 需要 | `PatchedDataComponentMap.equals()` 检测不到，原版判据失效 |
| **缓存失效**（`bumpContainerRevision`） | ✅ 需要 | 这是模组内部的 revision 计数，原版**根本不知道**有这回事 |
| **运行时数据下发** | 另有通道 | 由 `LivingItemRuntimeSync.flush`（L4，`LivingItem.onServerTick` 收尾）负责，**不经** `syncSlotToClients` |

> ✅ **「运行时数据下发」这一行是 2026-10-08 档 2 反转发包后的形态** —— 代码已通过单测/分层/文档三重校验，
> 且**游戏内手测五项已通过**（2026-10-08 用户实测）⇒ 详见 [runtime-mechanization-plan.md](../archive/runtime-mechanization-plan.md) 文件头。

> ⚠️ **`syncSlotToClients` 是解决实际问题的机制，不是冗余**（2026-10-08 用户明确）。
> 它同时承担三件事：① 补原版对「只改自定义组件」的失效；② 触发 `bumpContainerRevision` 让缓存失效；
> ③ 把槽位变化登记进 `dirtySlots` 延迟批处理。**不要因为「原版也会广播」就删掉它** ——
> 原版广播管不到②③，而①在只改组件时本来就不触发。
>
> **`setItem` 不会自动 sync**：`SimpleContainerContext.setItem` 只做「抽旧 + 插新 + `setChanged()` + `bumpContainerRevision`」，
> **不写** `TickContext.dirtySlots`（即不直接触达客户端包）。要发物品包必须显式调 `syncSlotToClients`。

> 📌 **历史坑（别再踩）**：2026-10-08 曾据「流体焚毁/转化/凝固反应没调 sync」断言存在客户端不刷新 bug 并提交修复（`12ff45b`），
> 随后被实测证伪并 `git revert`（`1b8bc3a`）。教训：这些操作**改的是 id/数量**，原版广播本就能检测；
> 断言「某处漏了 sync」前必须先回答「那原版广播为什么没兜住」，否则就是误报。

### 2.5 ContainerIdentity — 身份标识

ContainerIdentity.java 提供容器唯一标识和世界信息，适用于需要跨容器操作的功能。

```java
public interface ContainerIdentity {
    String getContainerKey();                        // 容器唯一标识 key
    String getStableKey(int logicalSlot, String functionId); // 槽位稳定 key
    BlockPos getBlockPos();                          // 容器方块位置（nullable）
    Level getLevel();                                // 容器所在世界（nullable）
}
```

**ContainerKey 的生成规则**：

| 容器类型 | Key 格式 | 示例 |
|---------|---------|------|
| 玩家背包 | `player_<uuid>` | `player_550e8400-...` |
| 玩家末影箱 | `player_<uuid>_ender_chest` | `player_550e8400-..._ender_chest` |
| 方块容器 | `chest_<x>_<y>_<z>` | `chest_0_64_0` |
| 大箱子 | `chest_<x1>_<y1>_<z1>_<x2>_<y2>_<z2>` | `chest_0_64_0_1_64_0` |
| **实体容器** | **`entity_<uuid>`** | `entity_550e8400-...`（船 / 矿车 / 带箱驴骡，2026-10-21）|
| **掉落物** | `item_entity_<uuid>` | 地上那件装着物品的实体 |

> ⚠️ **实体容器用 UUID 而不是位置**：实体每 tick 在动，位置键会漂 ⇒ 熔炉进度被洗掉。
> 位置不进键、每 tick 现取（`runtimeContainerPositions` 从 `ServerLevel#getEntity` 反查）。
> 见 [container-boundary.md](container-boundary.md) I-C5 / `D-container-10`。

> ⚠️ 旧第三档 `container_<handlerHashCode>`（对象身份哈希）已删除（1a-2，2026-10-03）：
> BE 重建后键漂移会让落盘的容器级数据静默丢失。现「无背包、无位置」的容器直接抛
> `IllegalStateException`（测试用测试专用构造器 `SimpleContainerContext(IItemHandler)`，
> 自动生成 `test#N` 键）。

`getStableKey` 用于生成槽位级别的稳定标识，格式为 `containerKey_slot_<N>_func_<functionId>`，用于缓存和状态关联。

**`getDataHosts()` —— 容器级持久数据挂在哪**（2026-10-21，`ContainerContext` 的 default 方法）：

| 宿主 | 返回 |
|---|---|
| 方块容器 | 关联的 `BlockEntity` 列表（大箱子两半各一）|
| **实体容器** | **实体本身**（`IAttachmentHolder` 通用 ⇒ 附件跟实体走）|
| 无宿主（测试替身）| 空列表 ⇒ 容器级数据落内存表 |

读写与回填一律走这个列表，**不得假设「有 BE」**。契约见 [container-boundary.md](container-boundary.md) I-C9。

**`persist(key, value)` —— 容器级数据怎么归档**（`D-container-13`，2026-10-22 立项；`ContainerContext` 的 default 方法）：

| 宿主 | 归档到 |
|---|---|
| 方块容器 / 实体容器 | `getDataHosts()` 的附件（default 实现，现状不变）|
| 玩家背包 / 末影箱 | `Player` 附件（同上，经 `getDataHosts()`）|
| **物品形态容器** | **SavedData**（按容器 UUID 索引；ctx 覆写 `persist`）|

⇒ 领域侧从「遍历 hosts 逐个 `setData`」变成一次 `ctx.persist(key, value)`；
「数据存哪」的知识从三个地方收成 ctx 的一个方法。**拿不到 `IAttachmentHolder` 不是异常，
是一种正常宿主**（物品形态，持久层是 SavedData）。
⇒ 设计稿 [archive/living-backpack.md](../archive/living-backpack.md) §3.4（活背包）；
落地前置：`ContainerDataKey` 要带附件类型与 CODEC 句柄（SavedData 聚合快照的前提）。

**⭐ 缓存键 `getCacheKey()`（2026-10-12 新增）—— 容器级数据在静态表里的行号**：

| 容器类型 | 缓存键 | 为什么 |
|---|---|---|
| 方块容器 / 大箱子 | `<维度>\|<containerKey>`（如 `minecraft:overworld\|chest_0_64_0`）| 主世界与下界允许存在**同坐标**的两个容器 ⇒ 裸坐标键会让它们串数据 |
| 玩家背包 / 末影箱 / 掉落物 | 裸 `containerKey` | 身份是 UUID，全局唯一；且数据必须**跟着人走**（过传送门不清零身上活熔炉的燃料）|
| 拿不到维度（`getLevel()==null` / `dimension()==null`，测试替身）| 裸 `containerKey` | 退化行为 ⇒ 现有测试零改动 |

四张静态表用它当键：`ContainerRuntimeCache`（燃料/进度/冷却/遥测）、`CONTAINER_DATA`
（流体/红石/电力）、`LIVING_SLOT_ITEMS`（槽位追踪）、`POS_TO_CACHE_KEY`（位置索引的值）。

⚠️ **两种键的分工**：`getContainerKey()` 是**身份**（格式简单、可解析 —— 末影箱显式键、
`LivingItemRuntimeSync` 的 `player_` 分支、`parsePosFromContainerKey` 都依赖它，**不改它的格式**）；
`getCacheKey()` 是**表内行号**（只进静态 Map 与网络包载荷）。域侧写运行时缓存一律传
`ctx.getCacheKey()`。

📜 **历史**：2026-08-22 给 `CONTAINER_DATA` 补过维度前缀（changelog「容器级数据缓存键补齐维度」），
但 `ContainerRuntimeCache` / 槽位追踪一直用裸键 ⇒ ① 跨维度同坐标的两个箱子**共享一条燃料/进度**，
且每 tick 互相登记作废 ⇒ 进度永远攒不起来；② `removeDataByPos` 拿带前缀的键去删裸键表 ⇒
「拆箱子 ⇒ 作废整容器」**登记即打空**（拆掉原地放回，旧燃料复活）。2026-10-12 收敛到
`ContainerIdentity.getCacheKey()` 一处定义（世界容器加前缀、玩家容器不加），四张表同构。
规则原文与取舍见该方法 javadoc。

⚠️ **改缓存键形 = 改协议：格式敏感点清单**（2026-10-12 回归实证，改键形前必须逐项审计）：

> ⭐ **2026-10-13 收敛：键形解析只剩一个入口** —— `ContainerKeys`（`kindOf` / `ownerOf` /
> `positionsOf` / `isOwnedByPlayer` / `dimPrefixOf`）。**禁止在别处再写** `startsWith("player_")` /
> `substring` + UUID 解析；脚本 `tools/check_container_keys.py` 机械拦截散落
> （C1 `UUID.fromString` / C2 键前缀字面量 —— 收敛后合法点极少 ⇒ 零误报）。
>
> **动因**：2026-10-13 一次性暴露 **3 处同源 bug**，全部因为消费方各自反推键形 ——
> ① `isJustInventoryMenu` 把「开着背包界面」误判为「没开界面」（原版按 E 开背包**不换菜单**，
> 服务端根本区分不了）⇒ 背包 tooltip 运行时行不刷新；
> ② `sendToOwner` 的 UUID 解析漏剥 `_ender_chest` 后缀 ⇒ `UUID.fromString` 抛异常被吞
> ⇒ **末影箱从不发包**（其 tooltip 运行时行从未显示过）；
> ③ 客户端按「是不是 `InventoryScreen`」推断种类 ⇒ 与服务端键前缀判断**相反**
> ⇒ 读写分流错位（即使修好 ② 也读不到）。
>
> ⇒ 修法两条腿：**种类成为一等公民**（`ContainerKind` 随 `LivingItemSyncPacket` 下发，
> 客户端零推断 —— 与 `FluidFlowSyncPacket` 的 `RenderTarget` 同款，那边 2026-10-06 已用同样方式
> 解决过同一个坑）+ **解析收敛 + 脚本兜底**。

| 消费方 | 怎么认键 | 现状 |
|---|---|---|
| **全部** | `ContainerKeys`（唯一入口） | ✅ 2026-10-13 收敛 —— **新增键形只改这一处** |
| `LivingItem.parsePosFromContainerKey`（发包反查 viewer） | 委托 `ContainerKeys.positionsOf` | ✅（2026-10-12 曾漏改 ⇒ 世界容器 tooltip 遥测全停） |
| `LivingItemRuntimeSync` 发包分派 | `kindOf` → `kind.isOwnedByPlayer()`（背包/末影箱直发主人） | ✅ 2026-10-13 修（原为 `startsWith("player_")` + 界面守卫） |
| 客户端 `LivingItemSyncPacket.handle` | 按**包里的 `kind`** 分流（零推断） | ✅ 2026-10-13 修（原为 `startsWith("player_")`） |
| `ContainerRuntimeCache` / `CONTAINER_DATA` / `LIVING_SLOT_ITEMS` / `POS_TO_CACHE_KEY` | 直接用 `getCacheKey()` | 一处定义，同构 |
| `ContainerMonitor` 调试开关 | 按**裸稳定键**下达命令 | 故意不同名（玩家按坐标操作） |
| 末影箱路由表（`EnderChannelEntry`） | 自带 `dimension()` 字段 + 裸键索引 | 另一套设计，不随缓存键改 |

⭐ 回归的直接证据：提交 `8ea9aad` 的信息里点名「坐标解析依赖它（不改它的格式）」，
却恰恰漏改了需要跟着适配的那一处——**点了名≠审了它**，清单化才防得住。

⭐ **2026-10-13 的教训升级**：清单靠人守 ⇒ **仍会漏**（这次的 3 处**全在清单之外**）。
⇒ 收敛成「唯一入口 + 编译期/脚本兜底」才是根治方向：`ContainerKind` 让未来新增容器种类
被**编译器**点名（穷尽性检查），`check_container_keys.py` 让散落解析被**脚本**拦住。


> 📄 **边界带身份解析**（菜单槽位 ↔ 容器上下文、查看者匹配、大箱 `CompoundContainer` 特判）
> 另见 [container-identity.md](container-identity.md)（Q6 收敛，2026-10-04）——
> 本文 §2.5 讲的是**跨 tick 的 containerKey**（稳定键），那篇讲的是**边界带的「槽位↔容器」解析**。

### 2.6 TickableContainerContext — 可 tick 的容器上下文（1a-3）

`ContainerContext` 是**只读能力**接口（读槽位 / 同步 / 身份），被功能类广泛依赖；tick 主链路另需
四样「只有可 tick 容器才有」的能力，1a-3 把它们抽成子接口，`processContext` 等参数类型改为它 ——
`ContainerLivingItemHandler` 里的 `instanceof SimpleContainerContext` 从 9 处降到 2 处（余下 2 处属容器级数据范围）。

```java
public interface TickableContainerContext extends ContainerContext {
    void setTickContext(TickContext tick);           // 绑定本 tick 的临时状态（null = 解绑）
    void flushDirtySlots();                          // tick 末批量同步脏槽
    List<BlockEntity> getAssociatedBlockEntities();  // 关联方块实体；玩家背包 / 掉落物 → 空列表
    Inventory getInventory();                        // 玩家背包；方块容器 / 掉落物 → null
}
```

> ⚠️ **空列表 / null 是「事实陈述」，不是妥协**：掉落物容器确实没有 BE、没有背包，调用方据此自然跳过
> 容器级处理（红石 / 流体 / 应力 / 相位），与旧 `instanceof` 不匹配的效果一致。**落盘也据此分流**：
> 有 BE → `CONTAINER_FLUID_DATA` 附件；无 BE 但有玩家 → Player attachment（§8.7）。

---

## 3. 容器发现与缓存

### 3.1 拉取模型（Pull Model）

活物品不依赖事件推送来获知容器变化。相反，每 tick 主动拉取所有已知容器：

```
ServerTickEvent.Pre
    ↓
1. 遍历所有在线玩家 → 处理玩家背包
    ↓
2. 遍历所有维度 → maintain()（重扫 + 兜底清理）→ ContainerChunkCache.getProcessableChunks(level)
    ↓
3. 遍历每个含容器区块的方块实体
    ↓
4. ContainerLivingItemHandler.processContainerAt()
```

这种设计避免了事件丢失的风险，同时通过 `ContainerChunkCache` 将扫描范围从"所有区块"缩小到"有容器的区块"。

### 3.1.1 异常隔离（2026-10-30，R-01）

单个容器抛 `RuntimeException` 时，**跳过它、记录一次、继续其余容器与收尾**（尾部同步 /
爆炸账本 / 末影 flush 不再被一票否决）。隔离边界是**一个容器上下文**：

- 玩家背包 + 末影箱：`processContainer` / `processEnderChest` 内部各自 `processIsolated`
  （键 `player_<uuid>`）；
- 方块容器：`processContainerAt` → `processIsolated`；能力查询 / 上下文构建失败在
  `processChunkContainers` 按「维度|坐标」接住，并**保留区块**（无法判断它是不是容器，
  不能误踢）；
- 实体 / 掉落物容器：`processEntityContainers` 两条分支分别隔离（键 `entity_<uuid>`）；
- **发现 / 重扫**：`scanChunkForContainers` 的逐 BE 能力查询也隔离（NeoForge 不捕获
  provider 异常）—— 抛异常时保守保留区块。代价：永久抛异常的 BE 会让该区块常驻缓存、
  每 tick 重试一次。**不**对 `getBlockEntities()` 等引擎调用做逐区块兜底（可信代码不防）。

**只接 `RuntimeException`** —— `Error`（OOM / 栈溢出）照常抛。实体容器「缺能力面」已在
准入层（`EntityContainers.isContainerEntity` 双闸）优雅跳过，不再产生异常；若有人绕过准入
直接构造 `EntityContainerContext`，查不到能力仍抛，由隔离层按实体类型限频留痕（I-C7 不静默）。

**容器内收尾**：开始钩子失败也尝试刷新脏槽，刷新失败仍须解绑 `TickContext`；
业务与刷新同时失败时保留业务异常、附加刷新异常（`suppressed`）；若业务是 `RuntimeException`
而刷新是 `Error`，则优先传播 `Error`、附加业务异常，不能让隔离层吞掉 `Error`。收尾不回滚已执行的业务操作。
验证入口：`ContainerTickIsolationTest`。

**日志口径**（`FailureThrottle`）：异常首次 ERROR + 完整栈，条件型高频告警首次 WARN + 完整消息；同 key 60s 内只计数、窗口外再报时附带抑制次数；每 5 分钟汇总「活跃 key 数（异常 / 告警）+ 抑制次数」；异常与告警各一张 key 表、每表最多 256 个 key（LRU 淘汰，键表容量互不挤占 —— 告警 key 不能挤掉异常首条栈）。排查期用
`-Dliving_item.debug.isolation=false` 关闭隔离，让异常直接暴露。

### 3.2 ContainerChunkCache — 容器区块缓存

ContainerChunkCache.java 维护"包含容器方块实体的区块"列表，避免每 tick 全量扫描所有区块。

**为什么需要这个缓存？**

如果每 tick 都扫描所有已加载区块的所有方块实体，性能开销极大。实际上大部分区块不包含任何容器（纯地形区块），所以只需缓存"有容器的区块"即可。

**缓存维护策略（事件驱动 + 每 tick 维护）**：

```
区块加载   → 只登记坐标，tick 阶段重扫；暂未就绪则保留请求
区块恢复   → 复用 holder 恢复不发 ChunkEvent.Load，ticket 回升事件登记同一队列
区块卸载   → 撤销待重扫；已发现区块不立即移除，由 cleanupStaleEntries 兜底
维度卸载   → 主动模式摘除本维度发现缓存、清理时间戳、待重扫队列；按需模式摘登记与查看者记录
方块放置   → 下一 tick 重新扫描该区块
方块破坏   → 下一 tick 重新扫描该区块
```

`ContainerChunkCache.maintain(level)` 是每 tick 唯一维护入口：先 `flushPendingRescans`，
再按 `CLEANUP_INTERVAL_TICKS`（6000）调 `cleanupStaleEntries`。调用点必须在
「本维度没有可处理区块就 return」**之前** —— 否则该维度的残留缓存永远不会被清理。

**两条独立的判据**（别混）：**发现**（扫描）覆盖**所有已加载区块**（`getChunkNow`）；
**处理**（读能力 / 读邻居）只针对 **ticking 区块**（`isPositionTicking`，见 §3.2.1）。
扫描不做 ticking 过滤是**必须的** —— 区块提升到 ticking **没有**对应事件可登记，
若扫描也过滤，那些"加载后一直没进 ticking 区"的区块就永久发现不到了。

> ⚠️ **红线：区块加载事件回调里禁止任何世界交互。**
>
> `ChunkEvent.Load` 在区块 FULL 任务的主线程回调里触发
> （`ChunkStatusTasks.full()` → `EVENT_BUS.post(...)`），此刻主线程正处在"区块加载"内部，
> 且该区块尚未保证提升到 `ChunkStatus.FULL`。此时做能力查询会执行第三方能力提供者，
> 其中有些（如 Create 的传送带）会去查**别的区块**的方块实体 → 触发同步区块加载
> （`ServerChunkCache.getChunk(..., requireChunk=true)` → `managedBlock` + `join`）
> → 去等一个"只能由主线程自己推进"的 chunk future ⇒ **自己等自己，服务端线程冻结**。
>
> NeoForge 在 `ChunkEvent.Load` 的 javadoc 里已明确警告：
> "You will cause chunk loading deadlocks if you don't delay your level interactions."
> 原版为此在 `ServerChunkCache.getChunk`/`getChunkNow` 里加了 `ChunkHolder.currentlyLoading`
> 旁路，但它**只覆盖"正在加载的那个区块本身"** —— 于是"方块在同一个区块内"侥幸不卡，
> "方块指向另一个区块"必卡。
>
> **实测事故（2026-09-18，living_item 1.3.2 + Create 6.0.10）**：进世界即服务端线程卡死
> （GUI 能动、不能合成、不能 tp、玩家掉虚空）。堆栈
> `ContainerChunkCache.onChunkLoad → BeltBlockEntity.initializeItemHandler → ServerChunkCache.getChunk`。
> 复现规律：单个传送带（控制器同区块）不卡；**跨区块传送带必卡**。
>
> **因此**：`onChunkLoad` 只写内存集合（唯一允许的调用是 `level.dimension()` 这类纯 getter），
> 真正的扫描一律推迟到 `flushPendingRescans`（由 `ServerTickEvent.Pre` 调用，
> 主线程不在任何区块任务内部）。`scanChunkForContainers` 是唯一做能力查询的重扫入口，
> **不要把它挪回事件回调里**。回归守卫：`ContainerChunkCacheChunkLoadTest`。

**延后重扫队列**：`pendingRescans`（按维度、入队顺序去重；值存首次尝试时定的过期 gameTick）同时承接区块加载、区块恢复 ticket 回升、方块放置、方块破坏四类事件。
`flushPendingRescans` 每 tick 最多尝试 `MAX_RESCANS_PER_TICK = 64` 个；暂未就绪时请求移到队尾，
不能反复抢占队首让其它区块饥饿。<b>未就绪 = 不可见</b>（`getChunkNow` null）
**或 BE 未权威**（可见但未 ticking，见 2026-11-21）。首次尝试起超过
`PENDING_RESCAN_MAX_AGE_TICKS = 200` tick（约 10 秒）仍未就绪的请求直接剔除 ——
外圈 FULL(33) / spawn 常加载区块不会靠轮询变 ready，留着只会每 tick 空转；之后真正升到 ticking
由 ticket 档位跨入 block-ticking 的事件重新入队。全程只用非阻塞查询，**绝不主动加载区块**；
`onChunkUnload` 撤销待重扫，停服清空队列。能力查询可能触发事件重入，因此消费与登记/撤销
必须操作同一队列，不能取走整份集合后覆盖新状态。整拍有扫描或宽限剔除即视为有进展，清零待重扫卡死告警计时；
只有整拍无任何进展且仍有未就绪请求时才累计 10 秒告警（同维度至多 1 分钟一条），
避免大批加载 / 切维度时队列正常推进仍刷 WARN。

**2026-10-30 重载恢复修复**：旧实现把 null 请求丢掉，并误认为「真正就绪时还会再来一次
`ChunkEvent.Load`」。实际 `ChunkStatusTasks.full()` 在返回 FULL 结果前发布 Load，之后不保证重发；
第一次检查落在不可见窗口时可能永久漏掉容器发现，流体存档尚在但箱子不再 tick，也不再发渲染快照。
已移出发现缓存的旧区块同样必须能恢复。守卫：`ContainerChunkCacheChunkLoadTest` 的单 Load 延迟可见、
限额公平性、卸载撤销与重入；`LivingItemChunkContainerScanTest` 的真实单箱附件往返→重新发现→tick→发包。

**2026-12-14 复用 holder 漏登记修复**：区块在待卸载窗口内被复用激活时，`ChunkMap.updateChunkScheduling`
优先从 `pendingUnloads` 取回既有 holder，`LevelChunk` 保留、不重建，不重跑 full 任务，因此**不 post 第二次
`ChunkEvent.Load`**；主动模式发现链只挂 Load，缓存补不回。现订阅 `ChunkTicketLevelUpdatedEvent`：只在新档
**跨入 block-ticking（`ChunkLevel.isBlockTicking`：旧档 >32 且新档 ≤32）**时走同一 `pendingRescans` 入队，
复用既有 flush 门控 / 扫描链路；只降到 FULL(33) 的外圈区块不 tick，不入队（否则会常驻队列空转）；
ticking 内继续收紧与回落都不平添请求，按需模式不参与，回调内只写内存、不碰世界。
真机走远回来复测通过：目标区块 ticket 回升入队 → 门控等 ready → 扫描命中容器。

**2026-11-21 BE 权威门（走远回来箱子停 tick 根因修复）**：磁盘加载的区块在「FULL 未 ticking」期间，
BE 全在 `LevelChunk.pendingBlockEntities` —— 批量晋升只发生在 `ChunkMap.prepareTickingChunk` →
`postProcessGeneration()`（tickingChunkFuture 链内，且无事件），此前 `chunk.getBlockEntities()`
不完整。旧实现的重扫在该窗口扫描 ⇒ 把刚重载的容器区块误判「无容器」并移出缓存，升 ticking 后
无人再发现 ⇒ 箱子静默停 tick（流体不回填不渲染、耕地不长不产出、红电停发 —— 玩家反馈
「离重生点区块远了回来活物品全出问题」的根因）。修复：重扫对「可见但未 ticking」的请求与 null
同语义移到队尾，等 BE 权威后再判定（`isPositionTicking` ⇒ tickingChunkFuture 完成 ⇒
`postProcessGeneration` 已跑，与处理路径同一判据）；处理路径本来就经该过滤，不受影响。
代价：永不 ready 的请求（外圈 / spawn 区块）会轮询到 200 tick 宽限期后剔除，之后若真正升 ticking
再由 ticket 跨入 block-ticking 的事件重新入队（`ChunkTicketLevelUpdatedEvent` 覆盖该转换）。
2026-12-21 真机性能报告暴露旧实现「永久移到队尾轮转」的代价：36 个窗口 `discoveryPendingRetries`
累计 507 万次、稳定每 tick 128 次（两个维度都把 64 上限跑满），而后期 `命中` / `判空` 恒 0、缓存仅 26 区块
—— 外圈区块常驻队列空转；故补宽限剔除并收窄 ticket 入队条件。
守卫：`ContainerChunkCacheChunkLoadTest` 两用例改判据（33 圈发现延后到升 ticking、清理不依赖可处理区块）；
`LivingItemChunkContainerScanTest` 新增 stale 条目 + pending 窗口 + 升 ticking 补发现全链路用例
（负向变异：删 ready 门 ⇒ 误踢条目 ⇒ 红）。
配套观测点：两条判定移出路径（重扫判无容器 / tick 循环判无容器）移出**曾发现**的容器区块时
打 `ModLog.CONTAINER` WARN（`[容器发现]`）—— 合法成因只有「区块内已无容器」，无对应成因频发
即本族回归的直接信号；重扫路径的 WARN 另带 `BE数`（0 = 区块已无方块实体；>0 = 存在 BE 但能力查询均返回 null），
便于区分「BE 消失」与「能力返回空」；`cleanupStaleEntries` 的卸载清理不打（区块已不在世界，正确回收）。
单容器只读体检：`/livingitem debug container`（准心对容器），报告发现层 + 容器管道层四层状态，
全程只读不建状态；原版侧时序细节（BE 懒晋升 / `isPositionTicking` 语义 / spawn 区块口径）见
[reference/chunk-pipeline-timeline.md](../reference/chunk-pipeline-timeline.md)。

> ⚠️ **玩家口径（常见误解）**：spawn 区块 1.20.5+ 保持加载但**不 tick** ⇒ 其中的箱子活物品
> 不运行 —— 原版行为，不是 bug。默认半径只有 2（5×5），多数基地其实不在其中；
> 处理过滤（ticking）与重扫 ready 门（BE 权威）都不会放行它。

> 📌 **同一机制的"温和版"（tick 阶段仍可能发生，不是死锁但代价高）**
>
> tick 阶段做能力查询不会死锁，但若某个模组的 provider 去查**未加载**的区块，
> 就会走同一条 `getChunk(requireChunk = true)` —— 主线程**原地等**它生成完。
> 代价有三层：
> ① `ChunkPyramid.GENERATION_PYRAMID` 里 `FULL` 的累积依赖是 **`STRUCTURE_STARTS` 半径 8**
> ⇒ 要凑齐 **17×17 = 289 个区块**，目标区块本身还要跑完整状态链（含特性/结构/光照）；
> ② 这个 tick 的墙钟时间把上述生成时间全吃进去（专用服务器 `max-tick-time` 默认 1 分钟，
> 超了被看门狗判崩；单人存档无看门狗，表现为纯卡死）；
> ③ `TicketType.UNKNOWN` 的 lifespan 是 **1**（`Ticket.timedOut` = `currentTick - createdTick > 1`，
> `purgeStaleTickets` 每 tick 一次）⇒ 一次性触发留下的票据约 2 tick 后失效、区块被卸载。
> **但 `DistanceManager.addTicket` 会 `addOrGet` + `setCreatedTick(...)` 续期** ⇒ 连续每 tick
> 触发就是每 tick 续期、**那个区块被永久保持加载**（不是"反复重生成"；反复重生成只出现在
> 间歇触发、或容器所在区块来回卸载重载时）。
>
> 现状：`processLevelContainers` 每 tick 对每个 BE 调 `getCapability`，走这条路径；
> 已实测的 Create 传送带有 `isLoaded(controller)` 守卫，未加载时直接 return，不会触发。
> **暂未加额外防护** —— 排查触发条件：外部采样火焰图里 `getChunkCacheMiss` / `chunkLoad`
> 占比异常高时再回来查（注意 `PerfMetrics` 覆盖不到 provider 内部，见 §10.3）。

**内部结构**：

```java
// 按维度存储包含容器的区块坐标集合
private final Map<ResourceKey<Level>, Set<ChunkPos>> chunkCache;
```

**容器检测方式**：通过 NeoForge 能力系统检查方块是否提供 `IItemHandler`：

```java
private static boolean hasContainerOrItemHandler(ServerLevel level, BlockPos pos) {
    return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) != null;
}
```

这天然支持所有原版容器和任何通过 `Capabilities.ItemHandler.BLOCK` 注册能力的模组容器。

**缓存清理机制**（三层保障）：

| 层级 | 机制 | 触发时机 | 作用 |
|------|------|---------|------|
| 1 | `onChunkUnload` | 区块卸载时 | 撤销待重扫；**已发现区块不立即移除**（见下）；另清 `EnderChannelRegistry` 路由 |
| 2 | `!hasContainer` 检查 | 每 tick 遍历 | 自清洁，容器消失时移除（如方块破坏） |
| 3 | `cleanupStaleEntries` | 每 6000 ticks（约 5 分钟） | 兜底清理，移除已卸载但事件遗漏的区块 |

> ⚠️ **卸载事件红线（2026-11-01 更正）**：`ChunkEvent.Unload` 在**服务器主线程**触发 ——
> 原版 `ChunkMap.scheduleUnload` 的 `thenRunAsync(body, this.unloadQueue::add)` 里第二个参数是
> **executor**（只是把 body 入队），body 由 `ChunkMap.tick` 在主线程 poll 后 `run()`。
> 因此处理器**可以直接改** `pendingRescans` / `EnderChannelRegistry` 等 tick 线程表，**没有竞态**。
> 真正的红线是**别在卸载事件里查世界 / 能力**：此刻区块已 `setLoaded(false)`、能力已失效，
> 查询可能触发重新加载（**再入**）。
> 🔴 曾按「Unload 是异步线程」立过决策并派生 R-06 的「事件只入队」改造项 —— **已作废**
> （`D-container-21` → `D-container-22`，证据见 [event-threading.md](../reference/event-threading.md) §2）。

**兜底清理的必要性**：

`processLevelContainers` 中曾使用 `getChunkNow()` 返回 null 时立即移除区块缓存。但 `getChunkNow()` 内部通过 `GenerationChunkHolder.getChunkIfPresent(ChunkStatus.FULL)` 检查状态，而 `FULL` 状态的 `CompletableFuture` 可能与 `ChunkEvent.Load` 存在时序窗口：

```
tick N:
  ChunkStatusTasks.full() 执行 → ChunkEvent.Load → onChunkLoad → 缓存加入 ✅
  full() 返回 → FULL future 完成 → ChunkHolder 状态更新
  ServerTickEvent.Post → processLevelContainers → getChunkNow()
    ↑ 若 future 尚未完成，返回 null → toRemove 移除缓存 ❌
```

**修复**（2026-08-17）：`getChunkNow` 返回 null 时不再立即移除，只跳过本次处理。区块不会在卸载事件中移除（缓存侧 `onChunkUnload` 不删条目），由 `cleanupStaleEntries` 作为兜底定期清理残留。

**优化**（2026-08-19）：遍历世界容器时跳过未打开的战利品容器（`RandomizableContainer` 且 `lootTable != null`），避免 `getItem()` 内部 `unpackLootTable()` 触发战利品表生成。战利品表（如 `minecraft:chests/shipwreck_map`）中的 `ExplorationMapFunction` 搜索结构，在未探索区域耗时极高。

**保留**（2026-10-30，R-04）：跳过处理时必须同时把区块判为「有容器」—— 否则区块被移出处理缓存，而开箱（`lootTable` 置 null）不触发重扫，之后放入的活物品永不 tick。代价是纯战利品箱子区块常驻缓存，每 tick 对每个战利品 BE 做一次 `getLootTable()` 检查（不读槽位、不生成战利品）。

### 3.2.1 强制加载入口清单（2026-09-18 全量排查）

**判据**：`level.getBlockState(pos)` / `level.getBlockEntity(pos)` /
`level.getCapability(...BLOCK, pos, ...)` 里的 `pos` 若在**未加载区块**，就走
`getChunk(requireChunk = true)` ⇒ 强制加载。

⚠️ **能力查询本身就是加载入口** —— `BlockCapability.getCapability` 内部先
`level.getBlockState(pos)` 再 `getBlockEntity(pos)`，**不需要显式 `getChunk`**。

**为什么这是结构性问题**（`ChunkLevel` 常量）：

| 门槛 | ticket level |
|---|---|
| `FULL_CHUNK_LEVEL`（已加载） | **33** |
| `BLOCK_TICKING_LEVEL`（随机刻） | 32 |
| `ENTITY_TICKING_LEVEL`（**方块实体 tick**） | **31** |

原版保证：方块实体只在 ≤31 的区块里跑 ⇒ 它的邻居 ≤32 ⇒ **必然已加载，读邻居免费**。
本框架用 `getChunkNow` 拿的是 **≤33 的"已加载"区（含 32/33 两圈）** ⇒ 容器落在 **33 圈
（已加载但不 tick 的最外圈）** 时，它的邻居落在 **34+（生成余量圈，未加载）** ⇒ 强制加载。
**危险带 = 最外一圈区块**（视距 12 时约 625 区块中的 96 个）。

| 入口 | 频率 | 触发前提 |
|---|---|---|
| `ContainerRedstoneData.sampleFaceInput`（`getSignal` + `getBlockState`） | 每 tick × 每容器 × 4 水平方向 | 容器含**活红石系**物品（9 个 Function 才调 `calculate`）且落在危险带 |
| `CrossContainerTransfer.getNeighborHandler`（`getCapability`） | 每 tick × 每个在传输的**活漏斗** | 容器落在危险带 |
| `ContainerLivingItemHandler.processContainerAt`（`getBlockEntity(另一半)`） | 每 tick × 每个**大箱子** | 大箱子**跨区块边界**（一半在危险带） |
| `StressOutputManager.apply` / `CreateIntegration`（`getBlockEntity(below)`） | 每 tick × 每个**活水车** | 容器**正下方一格**跨区块边界 |
| `ExplosionComponent` 阶段1 读方块 + 阶段2/3 `getChunk` | 爆炸时一次 | 爆炸半径越过加载区边界（威力随数量缩放） |
| `TeleportHelper` / `SableIntegration`（`getChunk` 直调） | 传送时一次 | **有意保留**（传过去前必须先备好目标区块） |

**已做守卫的**：`LivingEnderChestAccessor`（多处 `isLoaded` 前置）、`ContainerEnergyStorage`
（只读 `be.getBlockPos()` 自身位置，不读邻居）、`flushPendingRescans`（`getChunkNow`）。

> ✅ **方向 A 已实施（2026-09-18）**：`ContainerChunkCache.getProcessableChunks(ServerLevel)`
> 在处理前过一道 `isPositionTicking`，**上面表里属于本模组自己的 5 个入口全部自动安全** ——
> 因为 `ChunkMap.prepareTickingChunk` 用 `getChunkRangeFuture(holder, 1, FULL)`，
> **ticking 区块的 3×3 邻域必然已是 FULL** ⇒ 一格距离的邻居永远已加载，读它免费。
> 剩余未覆盖：`ExplosionComponent`（半径 >1 格，独立遵守 §3.2.2 的不强制加载契约）与第三方 provider
> （`getCapability` 会执行任意模组代码，不可控面）。
> 回归守卫：`ContainerChunkCacheChunkLoadTest`「只处理 ticking 区」用例。

> ⚠️ **衍生风险：逐圈外扩（未实测；方向 A 后理论上已封死）**。被钉住的区块会触发
> `ChunkEvent.Load` → 进本类缓存 → 若它里面也有需要读邻居的活物品，就会读**更外一圈**。
> 但被钉住的是 **33 圈（不 ticking）** ⇒ 方向 A 下不再被处理 ⇒ **不再读它的邻居 ⇒ 链条断掉**。
> 验证方法：玩家静止不动反复执行 `/livingitem debug cache`，观察 `loaded区块` 是否持续增长
> 或明显超过视距基准（见 §3.2「可观测性」）。

**发生概率 = 100%**（2026-09-18 结论，更正先前"小几率"的判断）：加载区边界随玩家移动扫过世界，
**任何需要读邻居的活物品容器迟早会被扫进危险带**。所以问题不是"会不会"，而是"多频繁 / 是否持续恶化"：
玩家在基地内部静止 → 边界远离，不触发；玩家移动（尤其把基地甩在身后）→ 边界扫过基地，
逐个容器触发一次。

**后果清单**：

| # | 后果 | 持续性 |
|---|---|---|
| 1 | 单 tick 卡顿（首读要凑 289 区块足迹；未探索区域是**真生成**） | 每次触发一次 |
| 2 | 移动中周期性卡顿（沿途每个活物品容器各一次） | 移动期间反复 |
| 3 | 邻居区块被**永久钉住**（票据每 tick 续期 ⇒ 超出视距仍加载）+ 连带内存、定期保存（存档体积 / 磁盘 IO）、重进存档变慢 | 容器所在区块加载期间 |
| 4 | **语义漂移**：活物品在"已加载但不 tick"的区块里继续工作（原版 BE 只在 ≤31 跑） | 持续 |
| 5 | **逐圈外扩**（见上） | 未实测 |
| 6 | 诊断困难：`PerfMetrics` 看不到 provider 内部（§10.3），需要额外采样看 `getChunkCacheMiss` / `chunkLoad` | — |
| 7 | **传染**：强制加载是同步的 ⇒ 被加载区块的 `ChunkEvent.Load` 在我们调用栈里被 post ⇒ 其他模组的 Load 处理器此刻运行在"主线程正阻塞在 `managedBlock` 内"的状态，若它们也做世界交互就会撞同一个死锁 | 每次强制加载 |

> 第 7 条不是本模组独有（任何同步加载都会这样），但**我们等于主动制造了这个窗口**。
> 反过来：修复后的 `onChunkLoad` 只登记坐标 ⇒ 这个嵌套的 Load 事件对我们自己是安全的
> —— 修复前它还会造成 scan → 加载 → Load → scan 的**递归重入**。

> 📌 **修复方案与状态（2026-09-18）**
>
> - ✅ **方向 A 已实施 —— 把处理范围从 loaded 区收窄到 ticking 区。**
>   判据由 `getChunkNow() != null` 换成 `chunkSource.isPositionTicking(chunkPos)`，
>   落点是 `ContainerChunkCache.getProcessableChunks(ServerLevel)`（处理侧唯一入口）。
>   差别**恰好只有最外一圈**（33 圈 = 危险带）—— `isPositionTicking` 对应
>   `FullChunkStatus.BLOCK_TICKING`（32）。
>   收益：① 本模组自己的读邻居入口**全部自动安全**（ticking 区块的 3×3 邻域必为 FULL，
>   见上）；② 被钉住的邻居（33 圈）不再被处理 ⇒ **外扩必然在 1 圈处停止**；
>   ③ 顺带消除「活物品在非 tick 区工作」的语义漂移。
>   代价：最外一圈区块里的活物品停摆（玩家看不见那里）。
>   ⚠️ 实现注意：`isPositionTicking` 只查票据距离（**不受 tick 冻结影响**），但区块提升到
>   BLOCK_TICKING 前返回 false ⇒ 刚加载的区块可能晚 1 tick 才开始工作。
>   ⚠️ **扫描（`flushPendingRescans`）不做此过滤** —— 见 §3.2「两条独立的判据」。
> - ✅ **可观测性已实施**：`ContainerChunkCache.describeCacheStats(ServerLevel)` 输出
>   `缓存区块 / 可处理 / loaded区块 / 视距基准`；调试命令 **`/livingitem debug cache`**
>   （同时写日志）。这是判断"钉住 / 外扩"的**唯一直接观测量**。
> - **方向 B（爆炸）已定口径** —— 不主动加载，按自然观测补炸（D-tnt-01）；规模化定案（D-tnt-03）验收边界见 §3.2.2。
> - ⏳ **方向 C（备选，未采用）**：逐处加 `isLoaded` 守卫，或传输层改用 `BlockCapabilityCache`
>   （NeoForge 官方推荐；其 `getCapability()` 自带 `if (!level.isLoaded(pos)) return null`
>   —— 不强制加载 + 失效自动重查。代价：需按 `(level, pos, side)` 管理生命周期，不能每 tick 新建）。
>   方向 A 已覆盖本模组自己的入口，故暂不引入。
> - **不可控面（无法消除）**：`getCapability` 会执行**第三方 provider**，它可以伸到任意距离
>   （Create 传送带即一例，它自带 `isLoaded` 守卫）。方向 A 覆盖不了这一面 ——
>   只能记录在案，遇到实测问题再针对性处理。

### 3.2.2 越界爆炸的处理逻辑（D-tnt-01 / D-tnt-03）

> 本节保留不强制加载的契约与取舍来源。规模化方案已由用户确认并写入代码，
> 游戏内性能与表现仍待验；完整边界与自动化验证入口见
> [TNT tech §4.6](../tech/living-tnt-tech.md#46-规模化定案与验收边界d-tnt-03)。

**暴露面比"读邻居"大得多**：`radius = DEFAULT_BASE_RADIUS(4.0) × √TNT数`，球体横跨多个区块。

| TNT 数 | 模式 | radius（格） | 球体覆盖区块（水平） |
|---|---|---|---|
| 16 | 普通（≤64） | 16 | 3×3 = 9 |
| 64 | 普通 | 32 | 5×5 = 25 |
| 128 | 大当量（>64） | 45 | 7×7 = 49 |
| 1024 | 大当量 | 128 | 17×17 = 289 |
| 3456 | 大当量（≤3456） | 235 | **31×31 = 961** |

未加载区块一旦被 `getBlockState` 读到 ⇒ 强制加载，**每个区块 289 足迹** ⇒ 与爆炸本身的
O(r³) 叠加，直接打爆 tick。

#### ❌ 已否决的口径：「未加载区块整块跳过」

曾以"玩家看不见加载区外 + 与超级爆炸模式已有行为一致"为由提出，**2026-09-18 用户否决**：

> 「未加载区块不爆炸的话，**爆炸的语义就残缺了**。」

**否决理由（重新框定问题）**：「残缺」的本质不是少了几个方块，而是
**爆炸的作用范围由加载状态决定** —— 加载状态是**实现细节**，不该泄漏到游戏语义里。
同一个 64 TNT 爆炸，玩家站的位置不同 → 结果不同，这是**不可解释的行为**。
所以目标不是"要不要炸未加载区块"，而是：**让作用范围由物理（半径）决定，同时不阻塞主线程**。

#### 原版先例：TNT 引信在未 tick 区块**冻结**（2026-09-18 用户提出，已核实）

用户观察：「原版 TNT 在未加载区块爆炸，需要玩家靠近加载区块后才会真的爆炸。」**准确**，
机制比"靠近才爆炸"更精确 —— **引信冻结、随区块持久化、回来续走**：

| 环节 | 机制（已核实源码） |
|---|---|
| 实体只在 ticking 区块 tick | `ServerLevel.EntityCallbacks.onTickingStart/End` → `entityTickList.add/remove`；`ServerLevel.tick()` 只遍历该列表 ⇒ 区块不再 entity-ticking 时实体**移出 tick 列表**（不是消失） |
| 引信值持久化 | `PrimedTnt.addAdditionalSaveData/readAdditionalSaveData` 存 `"fuse"` 到区块 NBT |
| 玩家回来 | 区块重新 ticking → 实体恢复 → 引信**从冻结处继续** → 真的爆炸 |

**参考价值极大 —— 它给出了"未观测处不演化"的现成语义先例**：

> **世界只在被观测的地方演化；未观测处的演化被推迟到观测时，状态随区块持久化。**

这条原则下，「未加载区块不**立即**爆炸」**不是残缺，而是原版语义** ——
**前提是状态持久化 + 玩家回来时真的炸**。
⇒ 这也**修正了先前把"跳过"与"延迟到观测时"混为一谈的错误**：用户否决的是"跳过"（永不发生），
而原版支持的是"延迟"（最终一定发生）。

**但原版能"免费"做到，我们不能照抄** —— 差异在**账本的位置**：

| | 原版 TNT | 本模组爆炸 |
|---|---|---|
| 账本是什么 | `PrimedTnt` **实体**（fuse 字段） | 活 TNT 的 **DataComponent 引信** |
| 账本在哪 | **爆炸发生的那一个区块** | 容器所在区块（≠ 爆炸范围） |
| 爆炸范围 | 半径 4 ⇒ 全在 ticking 区块 + 1 格缓冲内 ⇒ **必然已加载** | 半径可达 235 ⇒ **跨几十上百区块** |

⇒ 原版不需要账本机制（实体本身就是账本，且与爆炸范围同区块）；**我们必须额外做一步**：
一个**全局**的待炸账本。**注意不能把账本挂在爆炸中心的区块上** —— 玩家从半径边缘进入时
中心可能不在加载区（视距 12 = 192 格 < 半径 235），账本不可见 ⇒ 又变残缺。

#### 三个候选（含原版模型）

| 方案 | 语义 | 原版先例 | 主线程阻塞 | 加载开销 | 复杂度 |
|---|---|---|---|---|---|
| ~~跳过~~ | **残缺** ✗（永不发生） | 无 | 无 | 无 | 极低 |
| **A. 异步预加载 + 分帧** | 立即完整 ✓ | **无**（原版从不主动生成区块） | 无 ✓ | 未加载区块**会真生成** | 中 |
| **B. 全局账本 + 自然加载时应用** ⭐ | 延迟完整 ✓ | **有**（= TNT 引信冻结模型） | 无 ✓ | **零**（区块本来就要加载） | 中高（需持久化） |

**方案 B 已由 D-tnt-01 选定**——「未观测的地形变更推迟到观测时」。

- 待炸账本必须可从覆盖边缘访问：放在每维度 `SavedData`，不能挂爆心区块或实体；
  玩家从半径边缘进入时中心可能尚未加载，中心账本会不可见。
- 三种模式复用 `ExplosionComponent.applyToChunk`，自然加载回调只提交坐标，tick 阶段才
  读写方块；不为补炸申请 ticket、同步加载或生成世界。声光 / 实体伤害仍在原触发阶段执行。
- 自然观测是延后兑现，不是永久跳过；但容量逐出 / 拒绝的有损边界必须明确告警，
  不能把正常保留条目的语义无条件外推到超容量场景。

**被否候选与理由**：

| 方案 | 不采用的理由 |
|---|---|
| 永久跳过未加载区块 | 作用范围由玩家位置 / 加载状态决定，用户已否决 |
| 异步预加载 + 分帧 | 虽可避免同步阻塞，仍会主动生成玩家未探索区块并留在存档；与自然观测语义相反 |
| 把待办挂中心实体 / 区块 | 玩家从范围边缘进入时中心可能不在已加载区，无法兑现 |
| 每条目存覆盖坐标集合替代位图 | 面积级存储仍在，不能解决巨型 SUPER；本轮保留位图族而只替换 SUPER 表示 |
| 共用容器发现队列 / 另建 loaded 登记表 | 容器发现与爆炸候选不是同一义务；`ChunkMap` 已有完整可见 holder 视图，不复制第二份事实 |

#### 规模化：参数谓词 + 纪元水印

原全模式位图把 SUPER 建档与候选注入绑定理论覆盖面积，无法支持大堆叠。当前实现仍复用
现有账本与破坏入口：NORMAL/HIGH_YIELD 留位图；SUPER 只存几何参数与正 epoch，
在已加载候选上求覆盖谓词，用 NeoForge **官方持久 chunk 附件**记录已处理 SUPER 的水印。
这扩大大规模 SUPER 的可处理能力，不改威力公式、模式阈值、引信、锚点、掉落、伤害或形状。

**跨基础设施的契约**（算法、容量与守卫正文只在 [TNT tech §4.6](../tech/living-tnt-tech.md#46-规模化定案与验收边界d-tnt-03)）：

1. 已加载候选复用 `ChunkMap` 现有 protected `getChunks()`，只加该方法的窄 AT；
   `ContainerChunkCache` 只含容器区块，不能代替完整已加载视图。
2. 可见 holder 不等于 FULL 已可用。FIFO 区分 FULL 可用 / 尚未就绪 / 已卸载；
   未就绪重试，真正卸载丢候选，由保留条目在自然加载后补触发。
3. 预算是每维度每 tick **32 个完成区块坐标整轮**，正常账本与 SUPER 瞬态降级共享；
   不按混合命中条目数扣预算，不新增任意硬 backlog 上限，也不承诺恒定 tick 耗时。
4. 固定本轮旧水印、混合条目快照保持原始登记顺序、全轮成功后才提交最大已应用 SUPER epoch；
   新登记 / 重入的候选不能被当前轮出队覆盖丢失。位图族不读 SUPER 水印。
5. 持久条目共享 4096 容量，只逐最旧 SUPER、不逐普通位图；全位图占满时拒绝新 SUPER，
   仅做拒绝瞬间 loaded-only 的预算瞬态任务，未来 Load / 目标重载不续炸。NORMAL/HIGH_YIELD
   原同步满账本降级不变。候选与瞬态任务完成 / 失效回收，服务端停止时走现有运行态清理。

#### 多场爆炸与持久化边界

不能以“终态都是空气”证明乱序无害：普通模式先处理会有掉落，SUPER 先清再普通会吞掉它。
原始登记顺序是混合模式的时序约束；SUPER 仅与固定旧水印比较，整轮成功后才推进水印。
同 tick 新登记、未就绪 FULL、异常退出与容量拒绝的自动化验证入口见 TNT tech §4.6。

一致完整回档（账本 / 计数器 / 区块内容 / 水印一起恢复同一旧快照）可保持 epoch 语义；
硬杀、部分回档或 I/O 失败则可能落入不同文件的异步保存窗口，**不是跨文件事务**。
先 apply 后水印是必要操作顺序，不是回滚或崩溃恢复保证；正常保存往返须单独测试。

**成本边界**：去掉的是 SUPER 覆盖面积级表示与建档，不是所有工作。实际成本依赖已加载
候选、保留条目、被拒任务、实体查询、破坏与同步；默认基础半径下位图族 ≤961，现有自定义
半径 API 可超出，不能声称所有 TNT 模式统一固定内存或全链 O(1)。本轮不加整块空预扫描、
嵌套优化、实体查询改写、伤害 / 形状变化。来源与未验测量留在
[规模化设计稿](../buffer/living-tnt-explosion-design.md)，代码 / 验证复核后才按文档规约分流。

### 3.3 大箱子去重

NeoForge 查询大箱子（`ChestBlock`）两半的能力时，可为同一存储空间分别创建 `IItemHandler` 包装。因此同拍去重分两层：

1. **IdentityHashMap 按 IItemHandler 实例去重**：同一实例意味着同一容器，已处理则跳过
2. **HashSet 按带维度的容器缓存键去重**：不同 handler 包装仍只处理一次，跨维度的同坐标容器各自处理。

```java
// 在 LivingItem.processLevelContainers() 中
private final IdentityHashMap<IItemHandler, Boolean> reusableHandlerMap = new IdentityHashMap<>();
private final Set<String> reusableKeySet = new HashSet<>();
```

双箱半位查找走 `DoubleChestResolvers` 注册口（原版兜底判 `ChestBlock.TYPE`，第三方双箱由 compat resolver 提供），返回 LEFT 在前的有序两半位置，用于构建包含两个坐标的 ContainerKey。

### 3.4 进程级 static 缓存的生命周期（F-2，2026-10-05）

单机「退出存档 → 进另一个存档」**不重启 JVM** ⇒ `static` 字段跨存档存活，必须显式清理。

> 🔴 **铁律（A1 成文）：新增 static 缓存 ⇒ 必须登记。**
>
> **⭐ 登记位置（2026-10-12 改）：写在缓存类<b>自己</b>的 `static {}` 块里。**
>
> ```java
> public final class XxxCache {
>     private static final Map<K, V> store = new HashMap<>();
>     static { StaticCacheRegistry.onServerStop(s -> XxxCache.clear()); }   // ← 与 clear() 同文件
>     public static void clear() { store.clear(); }
> }
> ```
>
> **为什么改**：此前约定「在领域的 `XxxRegistration` 里登记」—— 缓存类与登记点在**两个文件**，
> 写完 `clear()` 却忘接线时**静默失效**（2026-10-12 扫出 3 处零调用者的 `clear()`：
> `LivingToolPlayerClientCache` / `LivingToolAssistState` / `EnderChannelClientCache`，
> javadoc 却都写着「XX 时调用」）。改到缓存类自己后，**登记与 `clear()` 只隔几行**，
> 「写了 clear 却漏登记」在结构上几乎不可能。
> ⚠️ **分层更干净**：`StaticCacheRegistry` 在 **L1** ⇒ 任何缓存类调它都是**向下依赖**
> （L3 → L1 合法）—— 此前担心的「L1 必须 import 领域」只针对**它自己的静态块**，
> 缓存类自己调则无此问题。
> ⚠️ **注册表类不参与**（跨存档无害、本就不写 `clear()`）；「写了 `clear()`」即「需要清」的信号。
> 需要总览时调 `StaticCacheRegistry.describe()`（集中登记改分散后补回一览性）。
>
> 两种登记都走同一对 API：
> - 服务端缓存 → `onServerStop(...)`（`ServerStoppedEvent` 时执行，可读 `MinecraftServer` 上下文）；
> - 客户端缓存 → `onClientLogout(...)`（`ClientPlayerNetworkEvent.LoggingOut` 时执行）。
>
> 两个生命周期钩子（`LivingItem.onServerStopped` / `FluidClientCacheCleanup.onLoggingOut`）**只调
> `runServer` / `runClient`，不再往钩子里加**。登记即被覆盖 —— 这是把「自愿挂靠（靠记性）」
> 改为「登记表」的治本：两次漏挂事故（Q3「测试也是调用者」、流体侧 `CLIENT_ACTIVE` 未挂
> `ServerStopped`）都源于散落挂靠。
>
> 📜 **历史（2026-10-08 ~ 2026-10-12）**：曾按「框架的登记在 `StaticCacheRegistry` 静态块、
> 领域的登记在该领域 `XxxRegistration`」分两处（当时理由：怕 `StaticCacheRegistry`（L1）
> import 领域（L3）构成反向依赖，`R1 101 → 94`）。2026-10-12 改为「各缓存类自己登记」后该分工取消
> —— 各 `XxxRegistration` 里的登记行已移除（保留一行注释指向缓存类）。
> ⚠️ 同日**删除 `RuntimeRegistration`**：它只为「登记 runtime 包缓存清理」而存在，迁走后变空；
> 且 `runtime` 是 L2 机制层，本就不该有「域注册入口」。

### 3.5 运行时缓存（ContainerRuntimeCache）的生命周期（方案 A，2026-10-11）

**缓存键 = （`getCacheKey()`, 槽位索引）** —— 存的是**跨 tick 的瞬态状态**（活熔炉的燃料 / 进度、
活漏斗的冷却、活酿造台的批次进度），**不进 DataComponent**（否则每 tick 写入会破坏堆叠）。
⚠️ 世界容器的缓存键带维度前缀（`<维度>|chest_…`）⇒ 主世界/下界同坐标的两个箱子不串数据；
玩家容器是裸键 ⇒ 跟人走（规则见 §2.5）。

⚠️ **键里没有物品身份** ⇒ 默认语义是「数据属于**槽位**」。若不处理会出现：
**物品离开槽位后数据残留** ⇒ 同一槽位放入新物品时**继承**旧物品的瞬态状态
（实测：把烧了一半的活熔炉拿走、换个新的放进同一槽位 ⇒ 白得剩余燃烧时间 = **刷燃料**）；
反过来跨槽位搬运则**丢**数据。
（「跨容器搬运」看起来正常只是因为换了 `containerKey`、新键没有数据 —— 同容器内全都受影响。）

> ⭐ **语义定案（用户 2026-10-11）**：**运行时数据属于「当前槽位里的那台机器」** ——
> 机器换了，数据就该作废。

> ⭐ **生命周期结论（用户 2026-11-01）**：运行时数据是**瞬态、可重建、可随时丢弃**的；
> 需要跨区块卸载 / 重启保留的数据**不得**放在本表，必须走带持久化声明的 `ContainerDataKey` /
> DataComponent / 宿主附件。`persistent` 只表示跨 tick 内存态，不保证落盘。
>
> **统一回收契约唯一正文**见 [container-data-lifecycle.md](../reference/container-data-lifecycle.md) §2：
> 新建聚合条目登记一次，正常容器 tick 续期，查询不续期；空 store 不能作为删容器 / 索引的判据。
> 六种容器形态与显式删除 / 停止 tick 的分工也以该页为准（`D-container-23`）。
> 2026-11-05 收口退役了旧类型心跳清理；验证状态见该页 §5，不据此宣称实机修复已验收。

**运行时作废接线（`ContainerLivingItemHandler` 登记 + `LivingItem` 执行）**：

- **槽位变化**：`processContext` 扫槽后对比物品类型，L4 在 common setup 接入的回调立即调用
  `ContainerRuntimeCache.removeSlot`，在静息早退和新设备读取、写入之前清旧缓存。按槽作废不入拍末队列。
- **整容器删除**：`removeDataByKey` 立即清除整键运行时缓存。当前 tick 绑定的旧条目随之失效，
  旧上下文不得再读写运行时缓存；同键重建可在首拍写入新状态。
- **同步**：`LivingItemRuntimeSync.flush` 仍在整服拍末执行；按槽删除会标脏，最后一槽被清时照常发空快照。
  L1 只传缓存键与物理槽，不直接依赖 L2。

**两条判据红线**：

1. **失效判据只看物品类型（`Item`），不看组件** —— 燃烧标志等组件会被 tick 改写，
   若纳入判据，**每次状态翻转都会误清缓存**（燃料 / 进度丢失）。
2. **整键删除必须作废整容器运行时** —— 否则容器被破坏后运行时数据会残留。
   区块卸载本身不立即删整键，停止 tick 的兜底按 [统一回收契约](../reference/container-data-lifecycle.md) §2。
   ⚠️ 2026-10-12 修：作废链三处键此前不一致（`removeDataByPos` 从 `POS_TO_CACHE_KEY`
   取维度前缀键、`trackLivingSlots` 与 `ContainerRuntimeCache` 用裸键）⇒ 整容器作废
   **登记即打空**。现已全部统一到 `getCacheKey()`，回归见
   `ContainerRuntimeCacheLifecycleTest.containerRemoval_invalidationKey_matchesRuntimeCacheKey`。

**③ 跨存档必须清空（登记义务）**：世界容器缓存键 = 维度 + 坐标、玩家容器 = UUID ⇒ 单机
「退出存档 → 进另一个存档」**不重启 JVM**，两个存档里**同一坐标的箱子会继承**
上一个存档的燃料 / 进度 / 相位。⇒ `ContainerRuntimeCache.clear()` 登记在
**缓存类自己的静态块**里（2026-10-12 起，见下方「登记位置」）。
⚠️ **2026-10-12 补**：此前只登记了客户端侧，服务端 `store` / `dirtyContainers`
**零清理入口** —— 违反 `StaticCacheRegistry` 铁律 A1，属遗漏。

**登记位置（2026-10-12 改）**：清理登记一律写在**缓存类自己的 `static {}` 块**里
（与 `clear()` 同文件、隔几行）—— 此前约定「在领域的 `XxxRegistration` 里登记」，
实测出问题：缓存类与登记点在**两个文件**，写完 `clear()` 却忘接线时**静默失效**
（2026-10-12 扫出 3 处零调用者的 `clear()`：`LivingToolPlayerClientCache` /
`LivingToolAssistState` / `EnderChannelClientCache`，javadoc 却都写着「XX 时调用」）。
分层也干净：`StaticCacheRegistry` 在 **L1** ⇒ 任何缓存类调它都是**向下依赖**（L3→L1 合法）。
⚠️ **注册表类不参与**（跨存档无害、本就不写 `clear()`）；「写了 `clear()`」本身就是
「需要清」的信号。需要总览时调 `StaticCacheRegistry.describe()`（集中登记改分散后补回一览性）。

**已知边界（接受）**：**同类物品原地交换**（手持新熔炉直接点击槽位里的旧熔炉）判据看不出变化
⇒ 不清缓存。该场景收益有限（最多继承一次剩余燃烧时间），要彻底解决需给物品加实例 id
（会引入堆叠 / 拆堆语义问题，与活酿造台 D2「拆堆复制当特性」同族）⇒ 当前接受。

**验证**：`ContainerRuntimeCacheLifecycleTest`（6 项：离开 / 换类型 ⇒ 作废 · 同类持续 ⇒ 不作废 ·
drain 取走即空 · null 键忽略 · **整容器作废键与运行时存储键同构**）；
`SimpleContainerContextTest.CacheKey`（6 项：世界容器带维度前缀 · 跨维度同坐标键不同 ·
大箱子保留两段坐标 · 背包/末影箱裸键 · 无维度退化）。

---

## 4. 容器类型检测与访问

### 4.1 三种容器来源

活物品需要处理三种不同来源的容器：

| 容器来源 | 获取方式 | 特点 |
|---------|---------|------|
| 玩家背包 | `player.getInventory()` | 始终在线，需同步到客户端 |
| 玩家末影箱 | `player.getEnderChestInventory()` | 独立于背包，需单独处理 |
| 世界方块容器 | `level.getCapability(ItemHandler.BLOCK, pos)` | 通过区块缓存发现 |

### 4.2 玩家背包处理

LivingItem.onServerTick 中，每 tick 遍历所有在线玩家：

```java
for (var player : server.getPlayerList().getPlayers()) {
    ContainerLivingItemHandler.processContainer(player.getInventory(), player.level());
}
```

`processContainer` 通过 `player.getCapability(Capabilities.ItemHandler.ENTITY)` 获取 `IItemHandler`，然后构建 `SimpleContainerContext`。

**ContainerKey**：`player_<uuid>`

### 4.3 玩家末影箱处理

末影箱（`PlayerEnderChestContainer`）既不是方块实体也不是玩家背包的一部分，需要单独处理。
当前实现（2026-11-18 口径）：**每拍直接构建上下文并交给 `processContext`**——不再做
「先扫活物品再跳过」的惰性检测；静息成本由 Q4a 快路径统一收口（见 §8）。

```java
// LivingItem.processEnderChest()
PlayerEnderChestContainer enderChest = player.getEnderChestInventory();
IItemHandler handler = new InvWrapper(enderChest);
ContainerContext context = new EnderChestContainerContext(handler, player, level);
processContext(context, level);
```

**ContainerKey**：`player_<uuid>_ender_chest`（与玩家背包的 key 区分）

### 4.4 生存模式 vs 创造模式

活物品的容器处理逻辑在**服务端**运行，不区分生存/创造模式。两者的区别体现在客户端 GUI 层：

- **生存模式背包**：通过 `InventoryScreen` 渲染，使用 `InventoryScreenMixin` 注入 GUI 交互
- **创造模式背包**：通过 `CreativeModeInventoryScreen` 渲染，使用 `CreativeModeInventoryScreenMixin` 注入 GUI 交互

创造模式的一个特殊处理是 `carriedTag` 序列化：在创造模式下，光标物品可能被客户端修改，因此需要在发送交互包时序列化光标物品的 NBT，服务端收到后恢复：

```java
// GuiInteractionHelper.resolveCarriedTag()
// 创造模式背包下序列化光标物品 NBT
```

### 4.5 世界方块容器处理

世界中的方块容器（箱子、漏斗、熔炉等）通过 `ContainerChunkCache` 发现，然后逐个处理：

```java
// LivingItem.processLevelContainers()
for (var chunkPos : chunkSet) {
    var chunk = level.getChunk(chunkPos.x, chunkPos.z);
    for (var be : chunk.getBlockEntities().values()) {
        IItemHandler handler = level.getCapability(
            Capabilities.ItemHandler.BLOCK, be.getBlockPos(), null);
        if (handler == null) continue;
        ContainerLivingItemHandler.processContainerAt(level, pos, handler, ...);
    }
}
```

**ContainerKey**：`chest_<x>_<y>_<z>`（或大箱子：`chest_<x1>_<y1>_<z1>_<x2>_<y2>_<z2>`）

---

## 5. 模组容器兼容

### 5.1 设计理念

活物品通过 **NeoForge 能力系统（Capability System）** 实现模组容器兼容。只要模组容器通过 `Capabilities.ItemHandler.BLOCK` 注册了 `IItemHandler` 能力，活物品就能自动发现并处理。

**不需要为每个模组容器写适配代码**。NeoForge 自动为所有原版 `Container` 方块注册 `IItemHandler`，大多数模组也遵循此惯例。

### 5.2 ContainerCompatibilityConfig — 容器兼容性配置

ContainerCompatibilityConfig.java 为不同容器类型定义槽位解析规则，主要解决**非标准列数容器**的槽位方向解析问题。

**内置规则**（随 jar 打包，源文件 `src/main/resources/assets/living_item/container_rules.json`）：

| 容器 | 槽位数 | 列数 | 边界行为 | 备注 |
|------|--------|------|---------|------|
| `minecraft:chest` | 27 | 9 | INVALIDATE | 标准箱子 |
| `minecraft:double_chest` | 54 | 9 | INVALIDATE | 大箱子 |
| `minecraft:hopper` | 5 | 5 | INVALIDATE | 原版漏斗 |
| `minecraft:dispenser` / `dropper` | 9 | 3 | INVALIDATE | 发射器 / 投掷器 |
| `ironchest:iron_chest` | 54 | 9 | INVALIDATE | 铁箱子 |
| `ironchest:copper_chest` | 45 | 9 | INVALIDATE | 铜箱子 |
| `ironchest:gold_chest` | 81 | 9 | INVALIDATE | 金箱子 |
| `ironchest:diamond_chest` | 108 | 12 | INVALIDATE | 钻石箱子 |
| `ironchest:crystal_chest` | 108 | 12 | INVALIDATE | 水晶箱子 |
| `ironchest:obsidian_chest` | 108 | 12 | INVALIDATE | 黑曜石箱子 |
| `ironchest:trapped_*_chest` | 同上 | 同上 | INVALIDATE | 陷阱箱系列，槽位与普通版一致 |

> ⚠️ **2026-09-20 数据勘误**：旧表把铁箱子族写作 `ironchests:`（多一个 s）且槽位数全部编造
> （45/36/54/63/72），与 IronChests 16.0.7 实际注册名及尺寸均不符，那 7 条规则**从未生效**。
> 现真值取自该版本字节码 `IronChestsTypes.<clinit>` 的 `size, rowLength` 字段——
> IRON 54/9、COPPER 45/9、GOLD 81/9、DIAMOND 108/12、CRYSTAL 108/12、OBSIDIAN 108/12。
> 命名空间常量为 `ironchest`（`IronChestsItems.MODID`），该模组**不存在 silver 箱子**。

**不再自动生成规则**（P4，2026-12-25）：

未注册且未学习 / 无内建家族的容器类型 ⇒ `ContainerLayoutResolver` 返回 `ContainerLayout.FALLBACK`
（列数记 1、不按槽数生成方向映射），几何取 `Grid.singleCell(size)`（1×1 单格）。旧的 `findOrGenerateRule(int)` 已标 `@Deprecated`，仅供诊断与旧测试，
**不得**用来产生生效规则：

```java
// 已弃用（主解析链不调用）：未登记容器不再按槽数生成生效规则
public static ContainerRule findOrGenerateRule(int containerSize) { ... }
```

`ContainerRuleConfig` 加载时拒绝 `containerSize <= 0 || columns <= 0` 的规则（忽略并 WARN，
不再用启发式补列数）⇒ 手写规则必须显式给出列数。

> ⚠️ **旧启发式的结构性缺陷（为何不猜）**：`resolveColumns(int)` 按 `commonWidths = {9,10,12,13,8,...}` 顺序取
> **第一个能整除**槽位数的宽度。108 槽时 `108 % 9 == 0` 先命中 ⇒ 一律猜 **9 列**，
> 而铁箱子族的钻石/水晶/黑曜石箱真值是 **12 列** ⇒ 方向映射（UP/DOWN = `±columns`）整片错位。
> 这类容器**必须靠内置规则、自动学习或玩家注册提供列数**，不再依赖推断。

#### 5.2.1 配置分层与开发期导出通道

规则有两个来源，物理位置决定了「能不能随包发布」：

| 位置 | 读 | 写 | 随 jar 打包 | 语义 |
|------|----|----|------------|------|
| jar 内 `assets/living_item/container_rules.json` | ✅ | ❌ classpath 只读 | ✅ | 内置规则（项目级） |
| `config/living_item/container_rules.json` | ✅ | ✅ | ❌ | **玩家差异**（新增 / 覆盖内置 / 删除内置） |

**加载顺序**（后者可覆盖前者）：

1. 内置资源 → 登记 `BUNDLED_IDS`
2. config 的 `removed` 列表 → 从注册表**删除**这些内置规则（`REMOVED_IDS`）
3. config 的 `rules` 列表 → **覆盖或新增**（`USER_RULES`）

**增量语义（2026-09-20 起）**：`save()` 只写玩家差异，**不再把内置规则回写成副本**。
此前全量回写会让 config 变成一份冻结的旧快照——里面那些拷贝永远因「内置优先」而不生效，
纯噪声，且掩盖了「哪些是玩家真正动过的」。

**三分状态**（`inspect` / `list` 会显示）：

| 状态 | 判定 | `list` 标记 |
|------|------|------------|
| 纯内置 | `isBundledRule` 且非 `isUserModified` | 无 |
| 玩家新增 | 非 `isBundledRule` | `+` 绿 |
| 玩家覆盖内置 | `isBundledRule` 且 `isUserModified` | `*` 橙 |

⚠️ **`removed` 字段不可省**：`load()` 每次都会先读内置资源，若删除不落盘，
玩家删掉的内置规则会在下次启动被「复活」。这不是假设——引入 `save()` 增量改造后
若不补这个字段，`remove` 内置规则会静默失效。（守卫测试：`ContainerRuleConfigTest`）

#### 5.2.2 社区贡献流程（文件级覆盖，2026-09-20）

**导出的是全量生效快照，不是差异**。`exportBundledFormat()` 直接对
`ContainerCompatibilityConfig.getAllRules()` 取快照（内置 + 玩家新增 − 玩家删除），
按 ID 排序后写出。因此产物**已包含作者原有的全部内置条目**，
可以被**直接复制覆盖**到 `src/main/resources/assets/living_item/container_rules.json`，
不必逐条摘录、也不必手工合并——这正是「文件级复制粘贴」而非「条目级复制粘贴」。

| 文件 | 内容 | 格式 |
|------|------|------|
| `config/living_item/container_rules.json` | 玩家差异（`rules` + `removed` + `contentRetaining`） | v3 |
| `config/living_item/exported_rules.json` | **全量生效规则快照**（不含 `removed`） | v1，与内置资源**逐字段一致** |

```
游戏内 /livingitem container register <columns>     ← 对着真容器注册，ID 由 getKey() 自动检测
        ↓  save()
config/living_item/container_rules.json             ← 只含玩家差异（不打包）
        ↓  /livingitem container export
config/living_item/exported_rules.json              ← 全量生效快照，与 assets 完全同格式
        ↓  文件级复制粘贴（作者操作，无工具依赖）
src/main/resources/assets/living_item/container_rules.json  ← 重新打包后随模组发布
```

⚠️ **jar 内文件运行时不可写**是 Java/classpath 的硬限制，「玩家注册自动进包」物理上不存在；
导出通道是唯一可行路径，且**打包后的正式环境不参与写入**（`exportBundledFormat()` 只读内存状态）。

> **`export` 不导出 `removed`**：删除是玩家本地偏好，不构成对内置资源的修改。
> 若某条内置规则本身是错的，正确做法是**覆盖**成真值再导出，而不是删掉它。
> 玩家删掉的内置条目只是不出现在这份快照里（覆盖内置资源后它自然消失）。

**冲突处理：先到先得 + WARN**。作者合并多份玩家贡献后，同一 ID 可能出现两条不同数值的条目。
`loadFromResource()` 逐条比对，命中重复且**数值不同**时保留先出现的一条并打 WARN
（`Duplicate container id ... keeping first ... ignoring later ... resolve it manually`），
加载结束后再补一条汇总 WARN。`differs()` **只比较 `containerSize` 与 `columns`**——
描述文字措辞不同不算冲突，否则会被大量假冲突淹没。

**编码：全链路显式 UTF-8**。`save()` / `export` / `load()` 三处文件 IO 均显式指定
`StandardCharsets.UTF_8`。此前用 `FileReader`/`FileWriter` 走平台默认编码，
在中文 Windows（GBK）上导出的含中文描述文件拿给 UTF-8 环境的作者会直接
`MalformedInputException` 乱码——跨平台交换文件必须锁定编码。

**可测性接缝**：核心解析抽为包级 `loadRules(Reader, source, label)`，
`loadFromResource()` 只是它的薄壳。好处有二：
① 作者覆盖加载与内置资源加载**共用同一套解析 + 冲突检测**，不会出现"两条路径行为不同"；
② 测试可直接喂入一份模拟快照，验证「作者整文件覆盖内置资源」后的加载语义，
**无需真的替换 classpath 资源**。守卫用例：`exportedSnapshot_isLoadableAsBundledResource`、
`mergeConflict_keepsFirstAndWarns`。

> 实战价值：正因为玩家指令走 `BlockEntityType` 的 `getKey()` 自动检测，
> 玩家随手一注册往往比手写的内置数据更准——2026-09-20 的 `ironchest:` 勘误正是这样发现的。
> 社区贡献流程把这件偶然变成了常规机制：**玩家共同完善容器兼容性**。

### 5.3 ContainerRule — 容器规则

```java
public record ContainerRule(
    int containerSize,                              // 容器槽位数
    ContainerLayoutType layoutType,                 // 布局类型
    int columns,                                    // 列数
    List<Integer> validHostSlots,                   // 可作为活物品宿主的槽位
    Map<Pos2D, Integer> directionMappings,          // 方向 → 偏移量映射
    EdgeBehavior edgeBehavior,                      // 边界行为
    boolean crossBlockEntitySupport,                // 是否跨方块实体
    String description                              // 规则描述
)
```

**布局类型**：

| 类型 | 说明 |
|------|------|
| `RECTANGULAR_STANDARD` | 标准 9 列矩形 |
| `RECTANGULAR_CUSTOM` | 自定义列宽矩形 |
| `LINEAR` | 线性布局（单行） |
| `IRREGULAR` | 不规则布局 |

**边界行为**：

| 行为 | 说明 |
|------|------|
| `INVALIDATE` | 返回 -1（无效槽位，默认） |
| `WRAP` | 环绕到容器另一端（大箱子左右环绕） |
| `CLAMP` | 钳制到最近的有效边界 |
| `SKIP` | 跳过此方向 |

### 5.4 扩展方式

新增模组容器兼容只需注册规则：

```java
ContainerCompatibilityConfig.register(
    ResourceLocation.fromNamespaceAndPath("modid", "custom_container"),
    ContainerRule.builder()
        .containerSize(81)
        .columns(9)
        .validHostSlots(range(0, 80))
        .directionMapping(Pos2D.LEFT, -1)
        .directionMapping(Pos2D.RIGHT, 1)
        .directionMapping(Pos2D.UP, -9)
        .directionMapping(Pos2D.DOWN, 9)
        .edgeBehavior(EdgeBehavior.INVALIDATE)
        .build()
);
```

### 5.5 Container 接口槽位过滤 — 模拟玩家操作

**问题背景**：部分模组容器的 `IItemHandler` 实现可能暴露不可交互的槽位（如配置槽、幽灵槽、升级槽）。这些槽位在玩家 GUI 中不可见/不可操作，但通过 `IItemHandler` 遍历时可能被访问到，导致活漏斗复制物品等异常行为。

**解决方案**：在传输路径中引入 `Container` 接口的 `canTakeItem` 和 `canPlaceItem` 检查，模拟玩家操作逻辑。

**Container 接口**：`net.minecraft.world.Container` 是 Minecraft 原版接口，所有容器方块实体都必须实现它才能让玩家 GUI 正常工作。`canTakeItem` 和 `canPlaceItem` 是玩家 GUI 用来判断槽位是否可操作的底层方法，可靠性远高于各模组自由实现的 `IItemHandler`。

**过滤位置**：两条传输路径均已添加过滤：

| 传输路径 | 文件 | `canTakeItem` | `canPlaceItem` |
|----------|------|:---:|:---:|
| 跨容器传输 | `CrossContainerTransfer` | ✅ 源槽 | ✅ 目标槽 |
| 容器内传输 | `TransferPipeline` | ✅ 源槽 | ✅ 目标槽 |

**跨容器传输** — 邻居槽位遍历已提取为两个核心 helper 方法，所有传输方法复用：

```java
// CrossContainerTransfer — 拉取方向：遍历邻居槽位，过滤后创建 source，transfer 到 target
private static boolean tryPullFromNeighbor(IItemHandler handler, BlockPos pos, Level level,
    FilterData filter, SlotAccessor target, int amount) {
    Container container = getNeighborContainer(level, pos);
    for (int i = 0; i < handler.getSlots(); i++) {
        ItemStack stack = handler.getStackInSlot(i);
        if (stack.isEmpty() || LivingItemManager.isLivingItem(stack)) continue;
        if (container != null && !container.canTakeItem(container, i, stack)) continue;
        SlotAccessor source = SlotAccessorFactory.createForNeighbor(handler, i, filter, level, pos);
        if (SlotAccessor.transfer(source, target, amount)) return true;
    }
    return false;
}

// 推送方向：遍历邻居槽位，过滤后创建 target，从 source transfer
private static boolean tryPushToNeighbor(IItemHandler handler, BlockPos pos, Level level,
    SlotAccessor source, int amount, ItemStack filterItem) {
    Container container = getNeighborContainer(level, pos);
    for (int i = 0; i < handler.getSlots(); i++) {
        if (container != null && !container.canPlaceItem(i, filterItem)) continue;
        SlotAccessor target = SlotAccessorFactory.createForNeighbor(handler, i, null, level, pos);
        if (SlotAccessor.transfer(source, target, amount)) return true;
    }
    return false;
}
```

**调用方**：`tryPullFromNeighbor` 被 `pullFromNeighbor` 和 `pullFromNeighborToLivingChest` 复用；`tryPushToNeighbor` 被 `pushToNeighbor` 和 `pushFromLivingStorageToNeighbor`（合并了 `pushFromLivingChestToNeighbor` + `pushFromLivingEnderChestToNeighbor`）复用。`pushToNeighbor` 额外增加了一层"满槽跳过"优化（槽位已满且物品不同 → 跳过）。

**容器内传输** — 在 `TransferPipeline.executeInContainer()` 中，提取前检查 `canTakeItem`，放入前通过模拟提取检查 `canPlaceItem`：

```java
// TransferPipeline.executeInContainer() — 提取前检查
Container hostContainer = ContainerContext.getContainer(level, neighborPos);
if (hostContainer != null && !hostContainer.canTakeItem(hostContainer, sourceSlot, sourceStack)) {
    return false;
}

int transferAmount = Math.min(stackSize, maxTransfer);

// 放入前检查（模拟提取目标物品后验证）
if (hostContainer != null) {
    ItemStack simulated = source.simulateExtract(transferAmount);
    if (!simulated.isEmpty() && !hostContainer.canPlaceItem(targetSlot, simulated)) {
        return false;
    }
}
```

**降级策略**：如果邻居/宿主容器未实现 `Container` 接口（如纯 `IItemHandler` 的模组），则跳过过滤，回退到纯 `IItemHandler` 模式——保持原有行为不变。

### 5.6 IItemHandler.insertItem 槽位参数不可靠问题

**问题**：仅靠 `canTakeItem`/`canPlaceItem` 检查还不够。即使 `canPlaceItem(targetSlot, stack)` 返回 `true`，实际执行 `IItemHandler.insertItem(targetSlot, stack, false)` 时，物品仍可能被写入其他槽位。这是因为 `IItemHandler.insertItem` 的 `slot` 参数在 API 层面只是"建议"，许多模组容器实现会忽略它。

**解决方案**：在 `SimpleContainerContext` 的物品写入路径中，当 `Container` 接口可用时，直接使用 `Container.setItem(slot, stack)` 而非 `IItemHandler.insertItem(slot, stack, false)`。详见 [7.2 物品写入策略](#72-物品写入策略统一走-iitemhandler2026-08-17-起移除-container-优先写入)。

**影响范围**：
| 传输类型 | 是否受影响 | 原因 |
|----------|:---:|------|
| 容器内传输 | ✅ 受影响 | 精确指定目标槽位，必须槽位精确写入 |
| 跨容器传输 | ❌ 不受影响 | 遍历所有槽位逐个尝试，物品落入第一个可用槽位是预期行为 |

**相关修复**：`SimpleContainerContext.setItem()` 的**写入**自 2026-08-17 起统一走 `IItemHandler`（**移除** `Container.setItem` 优先写入，避免大箱子左右两半双记账导致物品复制）；`simulateInsertItem()` 的 Container 读取自 2026-09-22 起**先过槽位体系一致性探针**（大箱子下单半箱 27 槽与 handler 54 槽错位 27，读到另一半箱的槽位会让活漏斗静默不传输），不过则回退 IItemHandler。详见 §7.2 与 [living-hopper-tech.md](../tech/living-hopper-tech.md) §10.25。

---

## 6. 容器大小自动解析

### 6.1 列数推断

容器列数是**逻辑存储网格**的宽度，不保证复刻 GUI（熔炉等有明确的家族逻辑投影）。
`size + width` 默认按连续、行优先槽号计算邻接；逻辑槽/物理槽跨边界必须走 I-C10 的映射，
几何量必须满足 I-C11（列数 ≥1，空容器跳过）。

按槽数推得的候选列数（`9,10,12,13,8,7,6,11,5,4,3,2,1` 找首个不超过槽数且整除的值，否则 1）
**只用于诊断建议**（`ContainerLayoutResolver.suggestedColumns` / 容器信息与命令提示），
**不再是生效布局**。规则 / 学习 / 家族都没命中 ⇒ `ContainerLayout.FALLBACK`（列数记 1，
几何取 `Grid.singleCell(size)`：只把槽 0 当唯一格子，其余槽不在网格中但仍在真实槽数内）；
非几何玩法照常运行，几何玩法按单格退化运行（-1 按既有边界语义，不额外干预）；
玩家可用 `/livingitem container register` 登记规则或开箱学习升级为真实布局。

### 6.2 SimpleContainerContext.getWidth() 的宽解析

**所有生产容器共享选择顺序**：`ContainerLayoutResolver` 统一询问来源；上下文提供关联
BE、玩家库存、宿主实体或内容来源的实例列数，不再在子类里提前返回整份布局。
`SimpleContainerContext.getLayout()` 与 `getWidth()` 为 final，实体/末影箱/物品形态继承
同一入口；不继承它的掉落物上下文也委托相同解析器。结果携带列数和来源，列数仍逐次现取，
只复用值相同的不可变结果，不缓存过期的实例答案。

1. **Tier 0 活对象来源**：物品内容来源列数、宿主实例 API、放置态联动来源；优先于静态规则。
2. **Tier 1 注册规则**：目前仅关联 BE 类型 ID 与当前容量精确匹配，不借同 namespace 规则。
3. **Tier 1.5 自动学习**：目前仅按关联 `(BE id, 存储槽数)` 查有效观察记录。
4. **Tier 2 内建布局约定**：`BuiltInContainerLayouts` 收口方块家族、原版车船、玩家库存/
   末影箱及退化单槽。方块保留 instanceof 家族语义，不以精确 ID 表替代对子类的支持。
5. **未命中 = 1×1 兜底**：不按槽数猜。`getLayout()` 返回 `ContainerLayout.FALLBACK`（列数记 1），
   `grid()` 返回 `Grid.singleCell(size)`（1×1 单格；size 仍等于真实槽数）；几何消费必须取 `ctx.grid()`
   而不是自行 `Grid.of(size, width)`。所有容器（含非几何与几何玩法）照常进入 tick，不再需要 `requiresLayout()`
   或准入拒绝；学习 / 规则 / 活木棍升级后布局变为真实列数。

**为什么读服务端自己的菜单，不做客户端上报**：`Slot` 带 `x`/`y`，`addSlot` 是**双端都会跑**
的构造逻辑 ⇒ 服务端 `player.containerMenu.slots` 里已有完整布局；客户端菜单副本用同一套
`addSlot` 算，坐标不走网络、两端各自得出同一结果 ⇒ **「客户端不可信」这个约束从根上不存在**。
设计期曾两次误判「列数是客户端属性、服务端看不到」并据此设计上报方案，前提都只是没读过
服务端菜单对象。自动学习因此是「读自己的槽位视图」，不是接收客户端声明。

**某层不适用就继续下一层**：规则与学习仍只有方块目标，实体/物品/末影箱没有因此获得
可配置规则入口。内建约定的 FIXED 与 FAMILY 都属于 Tier 2，前者是具体约定、后者是
方块家族约定；不是绕过共同链的最高优先级。原版默认也不能证明其它模组没改同容量布局，
槽号映射与客户端重排仍是边界。方块现有优先级与首个可取得 Container 的家族回落语义不变。

**原版非方块容器有明确布局，不靠容量猜测**：玩家末影箱 27 槽固定 9 列；原版箱船、
箱子矿车在类型 ID 与 27 槽同时匹配时固定 9 列；原版漏斗矿车在类型 ID 与 5 槽匹配时
固定 5 列。马类继续问 `getInventoryColumns()`（驴/骡 5，羊驼随强度），摘箱后空存储区
退化为固定 1 列以满足 I-C11。类型不符或容量被改动时不得借原版固定布局，继续已有解析；
没有因此扩大未知实体的兼容承诺。`ContainerMenuInfosTest` 与 `EntityContainersTest` 守来源和边界。

**自动学习的准入边界**：只认菜单槽 `container` 本身是 BE 的情况；同一批槽必须属于
同一个容器实例、唯一覆盖全部 `0..n-1` 槽号、槽数等于容器容量、槽号顺序符合 `(y,x)`
排序，并通过等长行/正间距的形状检查。任一不符则不学，继续已有兜底。
只有验证端点或总数量，不能证明槽号连续；重复、负数、越界、缺号都要拒绝。

这套检查证明的是**服务端菜单的容器槽视图**。它不自动证明 `Container` 与能力 handler
有同一槽位映射，也不能识别客户端 Screen 重排；不要把它扩写成通用布局发现能力。
原版熔炉的槽号顺序是 input/fuel/output，按坐标却是 input/output/fuel ⇒ 拒绝学习，
保留家族 1 列。`SlotItemHandler` 或包装容器拿不到 BE 身份时不学；注册 viewer 解析器
本身不等于学习器已支持该类菜单。

**学习持久化**：与玩家规则分文件，`config/living_item/learned_layouts.json` 保存
`layouts` 和 `ambiguous`。同键观察冲突则删除有效值并保存歧义状态；加载时歧义优先，
不得从矛盾输入里返回同键布局。写盘失败不回退内存态，但记录未保存状态，后续同值学习
和歧义拒绝分支均能重试整表；不增加停止时 flush 或批处理生命周期。
玩家重置学习走指令：`list learned` 查看、`remove learned <id> <size>` 摘单条（解除歧义
锁定）、`remove learned all` 清空整表；兜底仍是删该文件并重启进程。内存状态不会因
同 JVM 换存档自动清空。

**诊断同源**：`container inspect` 复用 `ContainerLivingItemHandler.resolveContextAt`
的上下文，展示实际槽数、生效列数、生效来源与学习列数，注册规则另列。行数向上取整；
未开战利品等没有可处理上下文时明确说明，不独立启发推断。用法见
[容器兼容性指南](../guides/container-compatibility.md)。

**验证入口**：`ContainerLayoutResolverTest` 守共同顺序、子类禁止重排、来源现取/结果复用、
首个 Container 的旧回落语义与家族子类；`ContainerLayoutLearnerTest` 守菜单入口准入、
冲突/重启、失败重试与优先级；`LearnedLayoutsTest` 守条目快照、单条摘除/歧义解锁与清空落盘；
`LivingItemContainerCommandTest` 守实际命令入口的学习值、
来源覆盖规则、大箱规范化、末行与未开战利品。判据不能只靠测试名：移除保护时对应用例必须 FAIL。

### 6.3 SlotResolver — 槽位方向解析

SlotResolver.java 将相对方向偏移转换为容器中的绝对槽位索引。

**几何来源**：`SlotResolver` 只接受调用方建好的 `Grid`（`ctx.grid()` 按容器布局给出，含 1×1 兜底），
自身不持有列宽或 9 列假设。解析即 `grid.offset(baseSlot, direction.x(), direction.y())`；
无偏移（`Pos2D.NONE`）、越界、换行与末行缺口统一由 `Grid` 返回 `-1`。

**示例**（9 列标准容器）：

```
┌───┬───┬───┬───┬───┬───┬───┬───┬───┐
│ 0 │ 1 │ 2 │ 3 │ 4 │ 5 │ 6 │ 7 │ 8 │
├───┼───┼───┼───┼───┼───┼───┼───┼───┤
│ 9 │10 │11 │12 │13 │14 │15 │16 │17 │
├───┼───┼───┼───┼───┼───┼───┼───┼───┤
│18 │19 │20 │21 │22 │23 │24 │25 │26 │
└───┴───┴───┴───┴───┴───┴───┴───┴───┘

活物品在槽位 13：
  LEFT  → 12  (13 + (-1,0))
  RIGHT → 14  (13 + (1,0))
  UP    → 4   (13 + (0,-1))
  DOWN  → 22  (13 + (0,1))
```

**边界检查**：全部由 `Grid#offset` 判定（行列越界、末行缺口与无偏移均返回 `-1`）。

---

## 7. 统一容器上下文实现

### 7.1 SimpleContainerContext

SimpleContainerContext.java 是 `ContainerContext` 的通用实现，基于 `IItemHandler`。

**核心字段**：

```java
private final IItemHandler handler;              // 物品读写
private final Inventory inventory;              // 玩家背包引用（nullable）
private final String containerKey;              // 容器唯一标识
private final List<BlockPos> associatedBlockPositions;   // 关联方块位置
private final List<BlockEntity> associatedBlockEntities; // 关联方块实体
private final Level overrideLevel;              // 覆盖的世界
```

**两种构造模式**：

```java
// 玩家背包模式
new SimpleContainerContext(handler, inventory);

// 方块容器模式
new SimpleContainerContext(handler, positions, blockEntities);
```

**实现家族**（`ContainerContext` 的全部实现，2026-10-21 补全）：

| 实现 | 宿主 | 身份键 | 特化 |
|---|---|---|---|
| `SimpleContainerContext` | 方块容器 / 玩家背包 | `chest_x_y_z` / `container_<dim>_x_y_z` / `player_<uuid>` | 通用（列数三级解析、写回校验都在这） |
| `EnderChestContainerContext` | 末影箱 | `player_<uuid>_ender_chest` | 键**覆写为玩家键**（末影箱数据跟玩家走，不跟方块走） |
| `ItemEntityContainerContext` | 掉落物 | `item_entity_<uuid>` | 无位置（`getBlockPos()` 返回 null） |
| `EntityContainerContext` | **实体容器**（船 / 矿车 / 带箱驴骡） | `entity_<uuid>` | 见下 |

**`EntityContainerContext`（2026-10-21）** —— 继承 `SimpleContainerContext`，只改四处：
键（`entity_<uuid>`）、持久宿主（`getDataHosts()` 返回**实体本身**而非 BE）、方块性
（`getBlockPos()` 恒 `null`）、槽位偏移（马 / 驴 / 骡跳过索引 0 的马鞍槽）。
列数：马类问原版 `AbstractHorse#getInventoryColumns()`（驴/骡=5、羊驼随强度）；原版车船类型
与容量匹配时使用固定布局，其它情况保留父类解析，详见 §6.2。
契约见 [container-boundary.md](container-boundary.md) I-C1 / I-C5 / I-C9 / I-C10，决策
`D-container-10` / `D-container-11`；白名单在 `EntityContainers`（`ContainerEntity` + `hasChest()`）。

### 7.2 物品写入策略：统一走 IItemHandler（2026-08-17 起移除 Container 优先写入）

`setItem` 的**写入**统一只走 `IItemHandler`，**不再**经原版 `Container` 接口做精确槽位写入。`simulateInsertItem` 仍会读 `Container`，但自 2026-09-22 起该读取**先过槽位体系一致性探针**（见下方 ⚠️），不过则回退 IItemHandler；写回始终走 IItemHandler。

> ⚠️ 2026-09-22 修正：早期"读 `Container` 只是算容量，只读所以安全"的判断是**错的**。
> `simulateInsertItem` 除了算容量，还会用 `container.getItem(slot)` 判断"目标槽现有物品能否合并"——
> 这是**按逻辑槽位**的读，而大箱子下 `ContainerContext.getContainer` 只给出**单个半箱（27 槽）**，
> 与 handler 的 54 槽**错位 27**（Container 的槽 22 = GUI 的槽 49）⇒ 目标槽明明是空的，却读到
> 另一半箱对应格里的漏斗 ⇒ 判定不可插入 ⇒ 活漏斗静默不传输（源槽非空所以不设冷却，看着像卡死）。
>
> 修复：`SimpleContainerContext.isSameSlotSpaceAsHandler(container, slot)` 两级探针 ——
> ① 槽位数一致（挡"单体 vs 合并"）② 单槽交叉校验（挡"槽位数相同但合并顺序相反"）；
> 不过则回退 `handler.insertItem(slot, …, true)` —— 它内部同样转调 `canPlaceItem`/`isItemValid`，
> 语义不丢，且模拟与真实由此**同源**。判据不假设容器结构，三方块/四块容器通用。
> 详见 [living-hopper-tech.md](../tech/living-hopper-tech.md) §10.25。

**为什么放弃 Container 优先写入（2026-08-17 修正）**：大箱子（ChestBlock）左右两半在 NeoForge 下返回**同一个 `IItemHandler` 实例**，但各自是独立的 `Container`。若经 `Container.setItem` 写入，同一物理物品可能被两半的 `Container` 分别记账，引发**物品复制 bug**。改为统一走 IItemHandler 后，读写都收敛到共享的那一个 handler，大箱子两端读写一致，复制 bug 消除（详见 §10.2 性能表 "handler 统一读写" 一行）。

> ⚠️ 历史坑：本文档早期版本（及 §5.6）曾描述 `setItem` 采用 "Container 优先、IItemHandler 兜底" 的**写入**策略——那是 2026-08-17 **修正前**的设计，**不要据此重新加回 `Container.setItem` 写入路径**，否则复制 bug 复发。

**实际实现（与代码一致）**：

```java
@Override
public void setItem(int logicalSlot, ItemStack stack) {
    if (logicalSlot < 0 || logicalSlot >= handler.getSlots()) return;
    ItemStack toInsert = stack.copy();

    // 统一走 IItemHandler：先抽空再写入（slot 为建议值，模组容器可能忽略）
    handler.extractItem(logicalSlot, Integer.MAX_VALUE, false);
    ItemStack remaining = handler.insertItem(logicalSlot, toInsert, false);
    if (!remaining.isEmpty() && isArmorSlot(inventory, logicalSlot)) {
        // 活漏斗绕过盔甲槽限制，直接设置物品（盔甲非 BlockEntity Container，走此兜底）
        inventory.armor.set(logicalSlot - 36, toInsert);
        syncSlotToClients(logicalSlot, toInsert);
    } else if (!remaining.isEmpty()) {
        LOGGER.warn("SimpleContainerContext.setItem: {} items of {} 未能插入槽位 {}",
            remaining.getCount(), toInsert.getItem(), logicalSlot);
    }
    notifyBlockEntitiesChanged();
    ContainerLivingItemHandler.bumpContainerRevision(this);
}
```

```java
@Override
public int simulateInsertItem(int slot, ItemStack stack) {
    // 优先：Container 接口 + 手动容量计算
    Container container = ContainerContext.getContainer(getLevel(), getBlockPos());
    if (container != null && slot < container.getContainerSize()) {
        if (!container.canPlaceItem(slot, stack)) return 0;
        ItemStack existing = container.getItem(slot);
        int slotLimit = container.getMaxStackSize();
        if (existing.isEmpty()) {
            return Math.min(stack.getCount(), Math.min(slotLimit, stack.getMaxStackSize()));
        }
        if (ItemStack.isSameItemSameComponents(existing, stack)) {
            int space = Math.min(slotLimit, existing.getMaxStackSize()) - existing.getCount();
            return Math.min(stack.getCount(), Math.max(0, space));
        }
        return 0;
    }
    // 兜底：IItemHandler 模拟（slot 参数可能被忽略）
    ItemStack remaining = handler.insertItem(slot, stack.copy(), true);
    return stack.getCount() - remaining.getCount();
}
```

**为什么接受 IItemHandler-only 写入（权衡）**：`IItemHandler.insertItem` 的 `slot` 参数在 API 契约上只是"建议"，部分模组容器会忽略它、按"第一个可用槽位"插入——即容器内精确写入在模组容器上**不保证落入指定槽位**。这是为消除大箱子复制 bug 主动接受的代价；可靠性由传输层兜底：`Container.canTakeItem/canPlaceItem` 过滤不可交互槽位（§5.5）+ 模拟优先（`SlotAccessor.transfer` 先 `simulateInsert` 探容量再真实写入，§9.3），使正常流程下 `insertItem` 必全量落入、`remaining` 为空（见下方注）。

### 7.3 玩家盔甲槽绕过

玩家背包的盔甲槽位（slot 36-39）有严格限制——只能放入对应类型的盔甲。当 `IItemHandler.insertItem` 拒绝写入盔甲槽时，`setItem` 的兜底路径会检测 `remaining` 并直接通过 `inventory.armor.set()` 写入，绕过限制。

这允许活漏斗将物品传输到盔甲槽位（如"方块放头上"等趣味玩法）。

### 7.4 客户端同步实现

同步分两种路径：

**玩家背包同步**：

```java
// 发送 -2 窗口包（玩家背包）
serverPlayer.connection.send(
    new ClientboundContainerSetSlotPacket(-2, 0, logicalSlot, stack.copy()));

// 同步 inventoryMenu
syncInventoryMenuSlot(serverPlayer, serverPlayer.inventoryMenu, logicalSlot, stack);

// 如果玩家打开了其他容器，也同步该容器的菜单
if (serverPlayer.containerMenu != serverPlayer.inventoryMenu) {
    syncInventoryMenuSlot(serverPlayer, serverPlayer.containerMenu, logicalSlot, stack);
}
```

**世界容器同步**：遍历所有正在查看该容器的服务端玩家，通过 `containerMenu` 的 slot 匹配找到对应槽位，发送 `ClientboundContainerSetSlotPacket`。

---

## 8. Tick 执行模型

### 8.1 总体流程

```
ServerTickEvent.Pre（LivingItem.onServerTick，2026-11-18 核实口径；容器处理必须早于方块实体 tick）
    ↓
┌─ 玩家背包循环 ──────────────────────────────────────────────────┐
│ for each player:                                                │
│   processContainer(player.getInventory())                       │
│   processEnderChest(player)                                     │
└─────────────────────────────────────────────────────────────────┘
    ↓
┌─ 世界容器循环 ──────────────────────────────────────────────────┐
│ for each level:                                                 │
│   for each chunk in ContainerChunkCache.getProcessableChunks(level): │
│     for each BlockEntity in chunk:                              │
│       processContainerAt(level, pos, handler)                   │
└─────────────────────────────────────────────────────────────────┘
```

#### 方块容器按需调度

两套模式共用同一套处理与写回管道，差别只在方块容器怎么被发现：

| | 主动模式（`scan_block_containers=true`，默认） | 按需模式（`false`） |
|---|---|---|
| 发现入口 | 区块加载 / ticket 回升 / 放置破坏，整区块普查能力面 | 不普查；玩家开箱识别宿主、或准心开启被动扫描才逐个登记 |
| 登记触发 | 区块加载进来即入待重扫队列 | 菜单确认有效宿主、被动扫描标记 |
| 处理管道 | 同一 `ContainerLivingItemHandler` 派发 | 同一管道；带失败退避与停试丢弃 |
| 事件路由 | Load / Unload / 维度摘除 / ticket 回升走发现缓存 | Load / Unload / 维度摘除转发 OnDemand 登记与查看者；ticket 不参与 |

服务端**性能 → 主动扫描方块容器**（`performance.scan_block_containers`）默认 `true`，重进存档或重启服务器生效。开启时使用上面的自动发现流程；关闭时，方块容器只从已登记的位置派发，区块加载、放置和破坏不安排整区块发现。其它宿主不变。未登记箱被自动化送入第一件活物品不会自启；需要开箱或提前单独开启主动扫描。

- **查看**：从有效菜单确认唯一真实方块宿主。最后一人关箱后保留一次可处理时的复检，覆盖同拍开箱、放入和关闭。查看和待复检都只留在本次开服的内存中；没单独开启扫描、停服前尚未确认有工作的容器，重启后需要重新开箱。
- **工作**：沿用同一个处理管道；有活化标记或持续工作（包括没有活物品的活流体）则继续。已成功收尾静息且无人查看、没单独开启扫描时才退出；未就绪、异常、同拍作废和重入不是确认静息。调度方不额外扫一遍槽。
- **单独主动扫描**：全局关闭时，可用[「被动扫描准心容器」快捷键](gui-interaction-system.md#623-快捷键被动扫描准心容器)（默认不绑定）切换准心方块容器的被动扫描；服务端射线验证能力面与交互距离，双箱展开两半。空箱也保留标记探测资格，关闭不强制中断仍有的工作。

**支持矩阵与兼容契约**（2026-12-10 收口）：

| 菜单 / 宿主形态 | 是否登记 | 依据 |
|---|---|---|
| 原版单箱 / 大箱 / 熔炉等 | ✅ | 结构化：`slot.container` 就是 `BlockEntity` / `CompoundContainer` |
| 有注册逐槽解析器的模组方块容器（精妙存储等） | ✅ | compat 返回方块位置；双箱必须两半 |
| 放置态精妙背包（顶层 `BLOCK_BACKPACK`） | ✅ | 背包 compat 注册逐槽解析器，只认存储槽并返回方块位置 |
| 放置态子背包 / 物品形态背包 | ❌ | 子背包内容是物品形态容器；物品形态走玩家背包 tick |
| 只有菜单级解析器的模组菜单 | ❌ | 菜单级位置不能证明「每个槽属于它」，不用于登记 |
| 实体容器 / 物品形态容器 | ❌ | 各有自己的 tick 路径 |
| 链接存储 / 升级中的 SS 箱子 | ❌（已知边界） | 适配器返回空解析，登记跳过 |

- 逐槽解析器返回的必须是**方块位置**，解析不出返回空，不得回落到菜单级位置。
- 登记失败不重试；已登记条目连续失败按 4/8/16/32/64/64/64 tick 退避，第 8 次停试。停试后未开启被动扫描、无已确认工作、无人查看的条目丢弃；已开启被动扫描 / 有工作 / 有人看则保留，等重新开箱、查看变化或被动扫描切换复位。
- 派发结果分 `WORKING` / `SETTLED` / `RECHECK` / `UNCONFIRMED` / `UNAVAILABLE` / `FAILED`：只有缺能力、零槽、隔离异常计入退避；去重、重入、缓存失效、宿主快照不匹配、战利品未开只算正常跳过。`RECHECK` 是「只有槽位修订变化」的成功处理，不写 `working=true`，下一拍再确认。
- 查看可以让容器进入处理，但单独开启扫描要求能力面 + 交互校验；旁观开箱不登记、不写宿主 UUID。

`OnDemandBlockContainers` 的区块附件只存有工作或已单独开启扫描的逻辑宿主，方块实体附件只证明登记身份，不复用会跟随物品的容器 UUID。加载回调只安排索引恢复；就绪后定向核验方块实体，双箱用已有身份与两半校验，同址替换、拆合不继承。未就绪的成员不判作废，不强加载。按需不降低仍在工作的容器频率，也没有超限暂停或未知库存的兜底轮询。

### 8.2 processContext — 按功能分组执行

ContainerLivingItemHandler.processContext 的现行结构：

```
processContext(context, level)
  ├─ [已结算条目：静息探测]
  │   ├─ 逐槽只查 IS_LIVING，未见标记且无持续工作 ⇒ 续期、清理过期槽运行态，
  │   │  标记内容签名待刷新，丢弃旧快照；监控与性能收尾后返回
  │   └─ 见到活化标记或持续工作 ⇒ 当拍进入下方完整扫描
  │
  ├─ 阶段 1：扫描（scanAndGroupLivingItems + syncContentRevision）
  │   ├─ 遍历全槽位，按功能类型分组收集活物品，同遍混入内容签名（Q2）
  │   │   并记录 hasAnyLivingItem（扫描见到的 IS_LIVING，与功能分组无关）
  │   └─ 校验内容签名，必要时 bump 修订计数（防稳态死锁）
  │
  ├─ trackLivingSlots：LAST_SEEN 盖章 + 运行时槽位作废登记 + 位置索引补建
  │   （完整扫描后仍须在后缀早退前清掉已离场槽位）
  │
  ├─ [静息复核与收尾闩锁]
  │   └─ ContainerEntry.suffixSettled 在进入后缀前清零；整拍成功且没有活物品、
  │      没有持续工作才置真。新条目首拍、末件离场后的收尾拍不能跳过。
  │
  ├─ 自维持注入（1a-1）：把静态自维持清单中的功能塞进 grouped（空 entries）
  │   ⇒ LivingFluidFunction 等「无物品载体的容器级逻辑」在纯源容器也进主流程
  │
  ├─ [空容器分支：grouped.isEmpty() 提前返回]
  │   └─ ⚠️ 自维持清单恒塞入流体 / 红石 / 门面后 grouped 实际不再为空 —— 分支仅剩防御意义
  │
  ├─ 阶段 2：功能 tick（tickFunctionSlots + runFunctionTicks）
  │   ├─ 将功能槽位集合写入 TickContext
  │   └─ 对每种功能只调用一次 tick()，传入该组所有活物品
  │
  ├─ 阶段 3：容器级数据（runContainerDataTicks）
  │   └─ 收集 HasContainerData 实现者，按优先级排序后依次执行
  │
  ├─ 阶段 4：写回（ContainerTickHooks.fireWriteback —— 各领域注册的 ContainerTickHook）
  │   └─ 应力 / 流体 / 相位 / 末影路由维护等由各自领域钩子完成
  │
  └─ [finally] 脏槽同步 + TickContext 清理（flushDirtySlots + setTickContext(null)）
```

> 📌 **原「阶段 3 EnderChannel 刷新」与「阶段 5 writebackBlockEntities / zeroResidualRedstone」
> 已迁出或删除**（2026-10-08 计划 ⑤ / 1b-2c）：Ender 脏通道改为 L4 每 tick 统一
> `flushDirtyChannels`；写回与残留红石归零改由领域注册的 `ContainerTickHook` 承担
> （流体写回 / 海绵边沿 / 门面同步 / 红石复位）。本图不再是六阶段，勿按旧阶段号引用。

> 📌 **运行时数据下发已迁出本流程**（档 2，2026-10-08）：buff 缓存在 L2 只攒脏，发包由 L4 的
> `LivingItemRuntimeSync.flush` 在 `LivingItem.onServerTick` 的**所有**容器处理之后统一收口
> —— 见 [runtime-mechanization-plan.md](../archive/runtime-mechanization-plan.md) §7。
> 原「阶段 4.5」只是调用点，不是职责归属；反转发包后 L2 不再认识网络包（消 R1）。

> 📌 **性能量测入口**：[单元测试指南](../guides/unit-testing.md)「管道性能基准（Q3）」记录
> `processContext` 的测量场景与边界。当前空 / 普通容器的稳态样本不算签名，与历史读数不同；
> 基准不含 `onServerTick` 外层，不是整服 MSPT。

**阶段 1 — 完整扫描**：遍历容器中所有物品，将活物品按功能类型分组收集，同遍混入内容签名
（Q2，签名与扫描不再两遍）：

```java
ScanResult scan = scanAndGroupLivingItems(context);   // grouped + contentSig + hasAnyLivingItem
syncContentRevision(tickEntry, scan.contentSig());
```

**阶段 2 — 功能 tick**：对每种功能只调用一次 `tick()`，传入该容器中所有拥有此功能的活物品列表。

```java
tickFunctionSlots(grouped, tick);           // 写入 TickContext 缓存
runFunctionTicks(grouped, context, tick, level);  // 逐功能执行 tick
```

**为什么按功能分组而不是逐个调用？**

如果逐个调用 `tick`，每个活物品独立推进自己的状态，导致总速度随活物品数量线性增长（N 个活熔炉 = N 倍速度）。按功能分组后，由功能实现自行决定如何分配处理（如活熔炉每 tick 只处理一个），从根本上避免速度翻倍。

**阶段 3 — 容器级数据计算**：`tick()` 执行完毕后，收集所有实现了 `HasContainerData` 接口的功能类，按优先级排序后依次调用 `tickContainerData()`：

```java
runContainerDataTicks(grouped, context, tick);
```

**优先级顺序**：

| 优先级 | 功能类 | 容器级数据计算 |
|--------|--------|--------------|
| 0 | `LivingFluidFunction`（自维持） | 容器级流体 BFS + 快照下发（FluidFlowServerSync） |
| 1 | `LivingWaterWheelFunction` | 应力计算 + postTickSync |
| 2 | `LivingRedstoneFunction`（自维持） | 红石信号传播 —— **唯一驱动点**（2026-10-08 收归） |
| 3 | `LivingWaxedCopperFunction` | 电力记账（依赖红石已算完的 edgeGrid） |
| 4 | `LivingPortalFunction`（自维持） | 门面脆弱维护与失效清除（2026-11-14 起） |

> 旧 `LivingWaterBucketFunction`（prio 0 流体驱动 + postTickSync）已拆分：驱动收归
> `LivingFluidFunction`（1b-2b，自维持），桶物品侧随桶源退役整体删除（2026-10-03）。
> ⚠️ 排序只能靠 `HasContainerData.getPriority()` —— `getTickPriority()` 管不到自维持函数
> （被追加到 grouped 末尾）。

通过接口化设计，`ContainerLivingItemHandler.processContext()` 不再需要硬编码任何具体功能类的容器级数据计算逻辑。

**阶段 4 — 写回**：应力 / 流体 / 相位 / 末影路由等写回由各领域注册的 `ContainerTickHook`
（`ContainerTickHooks.fireWriteback`）完成：

```java
ContainerTickHooks.fireWriteback(context, tick);
```

容器完成写回不再触发全局计数式清理；自动回收由 L4 统一 sweep，见
[container-data-lifecycle.md](../reference/container-data-lifecycle.md) §2。

**残留红石归零**：旧 `zeroResidualRedstone` 兜底已删（2026-10-08）——红石自维持驱动使
该兜底守卫恒真、方法体永不执行；无物品时的归零由红石领域的驱动守卫在完整管道内完成
（有 REDSTONE 数据 ⇒ 跑 calculate ⇒ hasAny=false 分支归零）。Q4a 后无物品容器的这一拍
由静息闩锁保证：物品离场后闩锁未结算 ⇒ 必有一拍完整管道跑完归零，之后才允许跳过后缀。

### 8.3 TickContext — Tick 级临时状态

TickContext.java 的生命周期仅为单次 tick，包含：

| 字段 | 用途 |
|------|------|
| `occupiedSlots` | 槽位互斥集合，防止多个活熔炉处理同一输入槽位 |
| `transferredTargetSlots` | 级联传输防护，防止同 tick 内漏斗链级联传输 |
| `dirtySlots` | 脏槽位集合，tick 内被修改的槽位索引，tick 结束时批量同步 |
| `snapshot` | 容器快照，预扫描的活漏斗连接图和过滤链 |
| `containerDataStore` | 通用容器级数据存储（1a-4：`ContainerDataStore` 按 `ContainerDataKey<T>` 的**数组下标**存取，非哈希）。流体/应力/电力/红石四个 key 集中定义在 `ContainerDataKeys`，访问走 `tick.data(key)` / `tick.fluidData()` 等 —— 新增一种容器级数据 = `ContainerDataKeys` 加一行，三处硬编码字段已删 |
| `functionSlots` | 功能槽位缓存，processContext 分组时填充，O(1) 读取各功能的活跃槽位集合 |

**生命周期**：

TickContext 是短生命周期对象，每次 tick 创建新实例，tick 结束后自然丢弃。
JVM 年轻代 GC 可高效回收此类短生命周期对象，无需池化。

### 8.4 脏槽位批量同步

`SimpleContainerContext` 与 `TickContext` 协作，实现 tick 内脏槽位的延迟同步。

**问题**：之前每次 `setItem` 后立即调用 `syncSlotToClients` 发送同步包，一个 tick 内同一槽位可能被多次修改，产生冗余网络包。

**方案**：在 `TickContext` 中维护 `dirtySlots` 集合，`syncSlotToClients` 只标记脏，tick 结束时统一发送。

```java
// SimpleContainerContext.syncSlotToClients()
@Override
public void syncSlotToClients(int logicalSlot, ItemStack stack) {
    if (currentTickContext != null) {
        currentTickContext.dirtySlots.add(logicalSlot);  // 延迟：只标记脏
    } else {
        flushSlotSync(logicalSlot, stack);               // 立即：无 TickContext 时直接发
    }
}

// ContainerLivingItemHandler.tick() 中
TickContext tick = new TickContext(context);
if (context instanceof SimpleContainerContext simpleCtx) {
    simpleCtx.setTickContext(tick);
}
// ... 处理逻辑 ...
if (context instanceof SimpleContainerContext simpleCtx2) {
    simpleCtx2.flushDirtySlots();   // 批量发送
    simpleCtx2.setTickContext(null);
}
```

**效果**：同一 tick 内同一槽位多次修改只发送一次同步包，减少网络冗余。

### 8.5 跨容器虚影防护与大箱匹配 — syncWorldContainer 容器归属验证

`flushSlotSync` 对世界容器走 `syncWorldContainer`，它遍历所有玩家当前打开的菜单，按 `slot.getContainerSlot() == logicalSlot` 匹配槽位并发送同步包。

**原问题**：只匹配槽位索引，未验证 `slot.container` 是否属于当前容器。当容器 A 的活物品 tick 同步时，玩家若正打开容器 B，B 的同索引槽位会收到 A 的物品栈，客户端显示为无法拿取的虚影。

**修复**：在匹配条件中增加容器归属验证，`myContainers` 从 `associatedBlockEntities` 中收集所有实现了 `Container` 接口的方块实体，确保同步包只发送给真正属于本容器的槽位。

```java
// 修复前：只匹配槽位索引
if (slot.getContainerSlot() == logicalSlot && slot.container != serverPlayer.getInventory())

// 修复后：同时匹配槽位索引 + 容器归属
if (slot.getContainerSlot() == logicalSlot
    && slot.container != serverPlayer.getInventory()
    && slotBelongsTo(slot.container, myContainers))
```

**大箱匹配（2026-09-09 补丁）**：容器归属验证最初是纯实例匹配 `myContainers.contains(slot.container)`，但原版大箱子菜单的槽位容器是 `new CompoundContainer(左半BE, 右半BE)` **包装对象**而非 BE 本体——实例匹配对大箱**永远不命中**，导致活物品 DataComponent 变化的同步包从不发给大箱查看者（症状：活水车旋转动画/Tooltip、活水桶水流 Tooltip 停留在开箱快照，重开界面才恢复；单箱正常）。单箱菜单容器就是 BE 本体，故不受影响。修复为两级匹配（`slotBelongsTo`）：先实例匹配（单箱），再对 `CompoundContainer` 用其自带的 `contains(Container)`（引用相等）逐个匹配关联 BE（大箱）。

> **与 tooltip-system.md §3.2 的关系**：同一 bug 模式在 v19.1 修 `ContainerRuntimeCache.isViewingContainer`（遥测链路）时就出现过，当时只修了遥测一处，此处（组件同步链路）是漏掉的平行断点。教训已提炼为通用不变量：「任何『玩家菜单 ↔ 容器实例』匹配必须兼容 `CompoundContainer.contains(be)`」（**正文见 [container-identity.md](container-identity.md) §2**）。**新增按玩家菜单匹配容器的代码时，必须检查这两个先例**。

**槽位对齐**：大箱的 IItemHandler（`InvWrapper(CompoundContainer)`，`logicalSlot` 的来源）与菜单 `CompoundContainer` 都经 `ChestBlock.combine → DoubleBlockCombiner` 生成，拼接顺序由 `ChestBlock.TYPE`（LEFT/RIGHT）归一化——无论从哪个半箱查询，`container1` 恒为左半箱，槽位索引天然一致，同步不会左右对调。

### 8.6 ContainerSnapshot — 容器快照

ContainerSnapshot.java 在 tick 开始时预扫描容器状态，避免传输过程中反复查询。

**核心数据**：

```java
private final int[] sourceOf;   // sourceOf[slot] = 此槽位活漏斗的 source 指向哪个槽位
private final int[] targetOf;   // targetOf[slot] = 此槽位活漏斗的 target 指向哪个槽位
private final FilterData[] filterOf;  // filterOf[slot] = 此槽位继承的过滤规则
```

**过滤链构建**：过滤规则构建已委托给 `HopperFilterBuilder`（`domain/hopper/HopperFilterBuilder.java`），`ContainerSnapshot` 在 `capture()` 中调用 `HopperFilterBuilder.buildAll()` 完成预计算。详见活漏斗技术文档。

**过滤链继承**：当多个活漏斗串联时，过滤规则会沿链传递。例如：

```
[活漏斗A: 黑名单=石头] → [活漏斗B: 白名单=钻石] → [目标槽位]
                                          ↑
                    目标槽位的 filterOf = 黑名单[石头] + 白名单[钻石]
```

过滤链使用 `visited` 集合防止循环引用。

**快照缓存与失效（修订计数）**：快照构建涉及全容器扫描 + 过滤链递归，为避免每 tick
重复构建做了**跨 tick 缓存**——`TickContext.getSnapshot()` 懒构建，经
`ContainerLivingItemHandler.getCachedSnapshot()` 按容器**修订计数**复用：修订计数未变
直接返回上次快照。修订计数由两条路径推进：

1. **内容签名兜底**（`syncContentRevision`，完整处理拍的阶段 1 调用，Q2 起与槽位扫描
   **同遍**计算）：逐槽位混入「物品 id + **全部组件**（`ItemStack.hashItemAndComponents`）
   + 数量」，与上次有效签名不同则 bump，覆盖绕过模组写入入口的物品增删、移动和**同 ID 同数量换组件**。
   静息路径不核对普通货物，修订计数不代表静息期间的实时内容；唤醒时先重建签名，快照仍按需构造。
   ⚠️ 签名只在内存比对、**不得持久化**：组件类型索引是 identityHashCode，跨会话不稳定；
   组件值为 record（如 `FluidSourcesSnapshot`）时按值稳定，连续完整拍的等值替换不引起虚假失效。
2. **组件变更显式 bump**（`syncSlotToClients` / `setItem`）：模组自身的组件写入路径，
   在写入时同步 bump（使客户端脏槽位与快照失效同拍）。签名兜底已是第二道防线，
   该路径保留是因为它**当拍**生效，不必等下一 tick 的签名比对。

因此快照里的过滤链/连接图始终反映容器现状：布局或货物（含组件）一变，当拍或
下一 tick 快照重建、漏斗的黑白名单随之更新（漏斗被搬到新容器后旧规则过期，同样在
首 tick 重建自愈——详见 [living-hopper-tech.md](../tech/living-hopper-tech.md) §2.4.2 存储位置沿革）。

**快照仪表盘**（Q2）：`PerfMetrics` 记录快照重建/命中次数（`[Snapshot]` 报告行），
仅作同环境前后对比的读数，不设阈值、不进断言。

### 8.7 ContainerFluidData — 容器流体数据（通用流体框架）

ContainerFluidData.java 管理容器级流体状态，**独立于任何活物品**（驱动者是自维持的
`LivingFluidFunction`，prio 0 —— 见 §8.2 阶段 4）。设计口径与玩法机制详见
[../tech/living-fluid-tech.md](../tech/../tech/living-fluid-tech.md)。

**核心映射（一槽一 world 方块）**：

- `FlowEntry(level=0, isSource=true)` = 流体源方块；`FlowEntry(level=1~N)` = 流动流体
- 每条 `FlowEntry` 带 **`FluidType`**（1b-1：单张 map 带类型，一槽只装一种流体，
  同槽异种整条覆盖、已占格不被异种覆盖 —— 流体不混色）
- **派生源（`generatedSources: Map<Integer, FluidType>`）是唯一的源形态**：容器级永久资产，
  由倒水 / 晋升创建，不随水桶离开消失；生命周期 = 倒入/晋升而生，挤没（任何活物品进源格）
  /汲走而死，容器销毁随 attachment 湮灭（桶源已于 2026-10-03 退役）

**引擎结构（每 tick，`tick(ctx)`）**：

| 步骤 | 说明 |
|------|------|
| `recalculate` | **晋升收敛循环**：`spread()`（播种派生源 → BFS 扩散，活物品阻挡）+ `tryPromote()`（问行为 `shouldPromote(slot, 邻源数)`，真则写入 `generatedSources` 并重跑 BFS 直到不动点） |
| `transformSourceItems` | 每流体拍在**源格**问行为 `transformItem(item)`，产物写回槽位（机制三：空桶→水桶等，转化表归流体侧） |
| `pushItems`（每 4 tick） | 沿水流树下游推动物品，level **升序**处理；不推入源格/活物品格；`moved` 集合防级联双推 |

**行为分档（1b-2 契约）**：引擎不认具体流体，扩散参数问 `FluidFlowBehaviors.of(FluidType)`
—— `canFlow()`（静止流体只做源）、`maxLevel()`（水 7 / 岩浆 3）、`flowSpeed()`（预留），
未注册 = 静止（安全默认）。水行为在 `WaterRegistration` 注册（含晋升 ≥2 邻源 = 原版无限水）。
新增流体**零改引擎**，只注册一个行为。

**查询 API（供汲/倒处理器与渲染）**：`isSource(slot)` / `sourceFluid(slot)` / `hasAnySource()` /
`isGeneratedSource(slot)` / `hasGeneratedSources()`。⚠️ `isEmpty()` 必须计入派生源 ——
否则纯源容器会被驱动的 `!isEmpty()` 门挡在 tick 外（BFS 永不启动、落盘漏）。

**落盘**：`CODEC` 只序列化 `generatedSources`（流动表每 tick 重算，落盘无价值）。
- **方块容器**：`CONTAINER_FLUID_DATA` attachment（`.serialize`）随 BE 持久化；
- **玩家背包 / 末影箱**（B.5 第三项，2026-10-04）：无 BE 可挂 ⇒ 落到 **Player attachment**
  `CONTAINER_FLUID_DATA_PLAYER`（`Map<容器键, ContainerFluidData>`，`ContainerFluidData.KEYED_CODEC`）
  —— 一个玩家有背包（`player_<uuid>`）+ 末影箱（`player_<uuid>_ender_chest`）两个容器。
  读写由 `ContainerLivingItemHandler.getFluidData` / `writebackBlockEntities` 按 `ownerPlayer(ctx)` 分派。

**渲染轨（Q5）**：`FluidFlowServerSync` 在 `LivingFluidFunction.tickContainerData` 尾部把
flow 快照经 `FluidFlowSyncPacket`（流体调色板 + level/fromSlot）发给查看者 → 客户端
`FluidFlowClientCache` → `AbstractContainerScreenMixin` 按流体自适应渲染
（`IClientFluidTypeExtensions` 贴图/染色，alpha 按 `maxLevel` 归一）。
**不依赖任何活水桶物品** —— 纯源容器的水也能画。

**汲/倒交互**：客户端 `GuiInteractionHelper` 活桶分支按快照精确判定（不命中不拦截），
复用 `GuiInteractionPacket` 管道 → `LivingBucketInteractHandlers` 权威重验 →
`LivingBucketInteractSupport` 从菜单槽位反查活流体数据（玩家背包 / 单 BE /
大箱子 `CompoundContainer` 反射两半 + `DoubleChestPositions` 规范化顺序，
容器键与 tick 循环一致）。

**物品推动（pushItems）**：处理顺序按 level 升序（离水源近的先处理），物品逐层向外移动。
安全约束：不推入水源槽位 / 活物品槽位；`moved` 集合防级联双推；`ctx.setItem()` 统一走
`IItemHandler` 路径，确保大箱子读写一致。

---

## 9. SlotAccessor 存储后端抽象

### 9.1 设计目标

SlotAccessor.java 将传输引擎与具体存储类型解耦。传输引擎只调用 `extract` 和 `insert`，不关心槽位背后是普通物品、活箱子、活末影箱还是跨容器。

### 9.2 接口定义

```java
public interface SlotAccessor {
    ItemStack extract(int amount, ItemStack filterType);  // 提取物品
    int insert(ItemStack stack);                          // 插入物品（会修改 stack count）
    ItemStack simulateExtract(int amount);                // 模拟提取（不修改状态）
    int simulateInsert(ItemStack stack);                  // 模拟插入（不修改状态）
    void rollback(ItemStack stack);                       // 回滚（安全兜底）
    boolean isEmpty();
    boolean isFull();
    void markTransferred();                               // 标记已传输（级联防护）
    void sync();                                          // 同步到客户端
    SlotAccessor unwrap();                                // 解包装饰器
}
```

### 9.3 模拟优先传输模式

`SlotAccessor.transfer()` 是所有传输的统一入口，采用模拟优先模式：

```
simulateExtract(amount)        → 模拟提取：源能提供多少？
    ↓
simulateInsert(simulated)      → 模拟插入：目标能接受多少？
    ↓
extract(toExtract, null)       → 确认可行，执行真实提取
    ↓
insert(extracted)              → 执行真实插入
    ↓
rollback(leftover)             → 仅当模拟与真实不一致时触发（WARN 日志）
```

**为什么采用模拟优先？**

- 避免"先提取后插入失败导致物品丢失"的经典问题
- 模拟操作不修改任何状态，可以安全地探测传输可行性
- `rollback` 仅作为安全兜底：如果模拟与真实不一致，说明存在 bug

**上层 `Container` 接口过滤**：在进入 `SlotAccessor.transfer()` 之前，`TransferPipeline` 和 `CrossContainerTransfer` 会先通过 `Container.canTakeItem`/`canPlaceItem` 过滤不可交互的槽位（详见 [5.5 Container 接口槽位过滤](#55-container-接口槽位过滤--模拟玩家操作)）。这层过滤在模拟之前执行，避免无效的模拟开销。

### 9.4 Accessor 实现类型

| 实现 | 适用场景 |
|------|---------|
| `PlainSlotAccessor` | 普通容器槽位，直接读写 `ContainerContext` |
| `LivingChestAccessor` | 活箱子，通过 `LivingChestFunction` API 操作虚拟存储 |
| `LivingEnderChestAccessor` | 活末影箱，路由模式（查路由表）或直连模式（直接读写玩家末影箱） |
| `NeighborSlotAccessor` | 邻居容器，包装 `IItemHandler` 槽位用于跨容器传输。配合 `CrossContainerTransfer` 的 `Container` 接口过滤，仅访问玩家可交互的槽位 |
| `FilteredSlotAccessor` | 装饰器，在所有操作前检查过滤规则 |

### 9.5 FilteredSlotAccessor — 过滤装饰器

FilteredSlotAccessor.java 是一个装饰器，包装任意 `SlotAccessor`，在所有操作前检查过滤规则：

```java
public ItemStack extract(int amount, ItemStack filterType) {
    ItemStack result = delegate.extract(amount, filterType);
    if (result.isEmpty()) return result;
    if (filterData != null && !ItemFilterComponent.allows(filterData, result)) {
        delegate.rollback(result);  // 不符合过滤规则，回滚
        return ItemStack.EMPTY;
    }
    return result;
}
```

**注意**：`extract` 中过滤失败会触发 `rollback`，因为物品已经从源槽位移除。这与模拟优先模式的设计一致——`rollback` 是安全兜底。

### 9.6 SlotAccessorFactory — 注册式工厂

SlotAccessorFactory.java 通过注册机制解耦类型判断与创建逻辑：

```java
// 注册 Provider（按优先级从高到低）
registerProvider(LivingChestAccessor::tryCreate);      // 优先级 1：活箱子
registerProvider(LivingEnderChestAccessor::tryCreate); // 优先级 2：活末影箱
registerProvider(SlotAccessorFactory::defaultProvider); // 优先级 3：普通槽位（兜底）
```

**创建流程**：

1. 检查是否为活物品（非活箱子/活末影箱的活物品不参与传输，返回 null）
2. 遍历注册的 Provider，找到第一个匹配的
3. 所有 Provider 都不匹配时，使用 `defaultProvider`（`PlainSlotAccessor`）
4. 创建的 Accessor 自动包裹 `FilteredSlotAccessor`

> ⚠️ 第 1 条是跨容器能力的一个关键分界：**邻居侧槽位走 `createForNeighbor`（不查活物品）**，
> 本容器侧才走 `create`。因此「邻居侧特殊槽位」的替代语义（如骨粉 → 活耕地施肥）
> 不可能靠访问器工厂涌现，必须由下面的槽位交互注册表接管。

### 9.7 SlotInteractions — 注册式槽位交互

SlotInteraction.java /
SlotInteractions.java
把「货物 × 目标槽」的**替代语义**（不插入、改做别的动作）抽象成可注册条目，
是活漏斗传输层继 SlotAccessor 之后的第二个扩展点：

```java
// 注册（领域在各自 *Registration 里调用；transfer 不设内置条目）
SlotInteractions.register(new FarmlandBonemealInteraction());   // 骨粉 → 活耕地 = 施肥

// 两个分发入口 —— 三处传输分支只调这两个，与具体交互无关
SlotInteractions.canInteract(cargo, targetStack);                                                  // 廉价筛选（纯谓词）
SlotInteractions.tryInteract(sourceAccessor, cargo, targetStack, level, origin);                  // 货物已知
SlotInteractions.tryInteractFromNeighbor(handler, pos, targetStack, level, filter, origin);       // 拉取方向
```

`origin`（`BlockPos`，已加载的掉落掷骰原点）由调用方从 `ContainerContext.lootOrigin()` 取
（推送方向取目标邻居坐标）；`origin == null` 两个入口都直接返回 false。`SlotInteraction.interact`
接收同一 origin 并原样传给 `Block.getDrops`（⚠️ 不得回落 `BlockPos.ZERO`，见性能排查 §1.1）。

| 维度 | 说明 |
|------|------|
| 协议 | 模拟优先（`simulateExtract(consumeAmount)` → `interact` 生效 → 才真 `extract`）；不生效不扣货不设冷却 |
| 实现约定 | `matches` 纯谓词；`interact` 只改 target；equals 零空转必须返回 false |
| **货物准入** | 两个入口都先过 `isEligibleCargo`（**唯一定义点**：活物品不作货物，活箱子/活末影箱除外）。施肥属传输语义 ⇒ **活骨粉（活物品）不施肥**；`TransferPipeline.isTransferableSource` 直接委托同一谓词，规则不会两处漂移 |
| 调用点 | 容器内 `TransferPipeline.executeInContainer` / 跨容器推送 `tryPushToNeighbor` / 跨容器拉取 `pullFromNeighbor` |
| 源槽 Accessor | 三处都用既有工厂入口（容器内/推送 `create`、拉取 `createForNeighbor`）；非箱类活物品在 `create` 处返回 null，与准入规则同口径 |
| 扩展成本 | 新增交互 = 1 个实现类 + 1 行注册，**零传输代码改动** |
| 顺序与兜底 | 按 `SlotInteraction#priority()` 升序**稳定排序**（默认 0，同优先级保持注册顺序；注册时重建不可变快照）；未命中 / 命中但不生效 / 模拟提取为空 ⇒ 返回 false（不扣货不设冷却），由调用方回落通用传输。守卫 `SlotInteractionOrderTest` |
| 相关文档 | [living-hopper-tech.md §6.2.1](../tech/living-hopper-tech.md)（三处调用点与扩展方式）、§6.2.2（跨容器能力覆盖矩阵） |

> **边界**：`SlotAccessor` / `SlotInteractions` 只覆盖**容器内**的传输与槽位交互。
> **物品 ↔ 世界**这条链路完全独立、不经此处——例如「放置活耕地回世界时自动种下自带作物」
> 走的是 `mixin/BlockItemMixin` + `domain/farmland/LivingFarmlandPlacement`
> （模拟玩家右键，见 [living-farmland-tech.md §3.5](../tech/living-farmland-tech.md)）。
> 新增面向世界的物品能力时不要试图往传输层挂。

### 9.7.1 TransferTargetPolicy — 注册式传输目标接管（2026-11-01）

TransferTargetPolicy.java /
TransferTargetPolicies.java
把「目标槽有特殊语义时**替代通用传输**」抽象成可注册策略（首个 `matches` 者接管），
与 {@code SlotInteractions} 同构，但**分发阶段不同、不可互换**：

| 维度 | 说明 |
|------|------|
| 与 SlotInteractions 的分工 | 交互方程在货物准入/过滤门**之前**、裸 ItemStack（改目标内容，如施肥）；本接口在 canPlaceItem 模拟**之后**、收两侧 Accessor（换目的地，如末影箱路由） |
| 分发入口 | `interceptInContainer`（容器内末段）· `interceptCrossContainerPull`（跨容器拉取目标分派，返回 null = 无接管回落通用）· `onProbingTarget`（源侧探测：目标无接管时触发，REJECT 不触发——对齐旧 resolveTarget 时序） |
| Outcome | `CONTINUE`（回落通用传输）/ `REJECT` / `HANDLED` |
| 现有实现 | `EnderTransferPolicy`（活末影箱路由，薄适配 `EnderRouteManager`，决策逻辑零改动） |
| 扩展成本 | 新增策略 = 1 个实现类 + 1 行注册（领域 *Registration），传输调用点零改动 |
| 由来 | 清零 hopper↔ender R3 互依赖（`layer_baseline` R3 三行 → 0）；守卫测试 `TransferTargetPolicyDispatchTest` |

### 9.8 Mixin 层约定

- **配置**：服务端 Mixin 登记在 `living_item.mixins.json` 的 `mixins` 数组；客户端在
  `living_item.client.mixins.json`；Create 兼容在 `living_item.mixins-create.json`（条件加载）。
  **新增 Mixin 必须登记**，否则静默不生效。
- **`required: true` + `defaultRequire: 1` 是有意的 fail-fast**：`@At` 锚点或 target 描述符失效时
  **启动即崩**，好过静默失效 ——「功能悄悄没了」比「起不来」难查得多。
- **`@At` target 描述符的参数类型写父类型**：如
  `Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V`
  而非 `Player`（字节码描述符按**声明**类型，不按实参类型）。
- **注入在别人方法内部 ⇒ 必须 try/catch**：异常冒泡会破坏原版流程
  （如「方块已放、物品未扣」+ 炸 tick）。非必要功能（「软逻辑」）一律整段兜住 + WARN 日志。
- **读物品栈要锚在「数据还在」的时刻**：`BlockItem.place` 必须在 `consume` **之前**注入
  （`@At("RETURN")` 时单块放置已 count=0，空栈 `getComponents()` 返回 `EMPTY` ⇒ 静默失效，
  堆叠放置却正常）—— 详见 [living-farmland-tech.md §11.16](../tech/living-farmland-tech.md)。
- **Mixin 的 handler 方法保持无状态**（别加字段存中间结果）：单例 + 可重入场景下会串。
  项目内既有 Mixin 均无状态，沿用。

---

## 10. 性能监控

### 10.1 PerfMetrics

PerfMetrics.java 收集模组运行时的性能数据，每 60 秒自动打印一次报告（报告在 `LivingItem.onServerTick` 末尾落盘，
窗口时长按实际经过时间显示；无容器可 tick 时也会出）。默认只打两行摘要：`[Tick]` 总账 + `[PerfSummary]` 紧凑摘要；
完整分节明细加 `-Dlivingitem.perf.detail=true` 才输出（全部原有行保持原格式）。它是**日志侧的粗粒度性能仪表盘**，
用于定位「慢在哪一拍 / 哪一类容器 / 哪个功能」；更细的调用树不在本模组日志覆盖范围内（覆盖盲区见 §10.3）。

**读数顺序**：先看两行摘要（`[Tick]` 看本模组总耗时与占比；`[PerfSummary]` 看阶段每拍成本、领域 top3、
传输吞吐、最慢容器 top1、容器发现窗口计数）→ 需要拆分时加 `-Dlivingitem.perf.detail=true` 重跑一窗：
`[TickPhases]` 看时间花在哪个顶层阶段 → `blockScan` 重时看 `[BlockScanPhases]` / 网页“blockScan 拆解”定位维护 / 遍历 / 能力查询 / 容器内部哪一步 → `[SlowContainers]` 看最慢的容器 →
`[Domains]` / `[FunctionTime]` / `[ContainerDataTime]` 看哪个领域 / 功能吃时间 → `[Phases]` 看单容器内部阶段 →
`[Cache]` / `[Snapshot]` / `[IdleSuffix]` 看缓存与静息快路径是否生效。

| 报告行 | 说明 |
|------|------|
| `[Tick]` | 窗口内服务端 `ticks` / `window` / `tps`；本模组 `onServerTick` 处理器每拍总耗时 `oursAvg` / `oursP99` / `oursMax`（含全部阶段与 `PerfMetrics` 埋点自身开销）；服务端每拍 MSPT 的窗口统计 `serverMsptAvg` / `serverMsptP99` / `serverMsptMax`（每拍 Pre 读上一拍的 `MinecraftServer#getTickTimesNanos`，首拍 / 无样本不计）；`oursShare~` = `oursAvg / serverMsptAvg`（同为窗口口径的近似占比，不是精确归因） |
| `[PerfSummary]` | 默认常开的单行摘要：`phases` = `processContext` 各阶段窗口累计 / tick 数（按总耗时降序）；`domains` = 领域聚合总耗时 top3（= 功能 tick + 容器级数据 tick，领域归属见 `PerfDomainCatalog`，未知功能归入 `other`）；`transfer` = `moved` / `successRate` / `batches`；`slowest` = 最慢容器 top1 的 `max` / `total`；`discovery` = 容器发现窗口计数（`enq` 新入队 / `retry` 未就绪轮转 / `hit` 命中 / `noContainer` 判定无容器）。无对应数据时省略该段 |
| `[TickPhases]` | 处理器内各顶层阶段的每拍 `avg/max`（按总耗时降序）：`sapling` / `players` / `blockScan` / `entity` / `hostFlush` / `sweep` / `runtimeSync` / `explosion` / `enderFlush`；`avg` = 阶段窗口累计 / 窗口 tick 数，`max` = 单拍最大 |
| `[Container]` | `processContext` 调用数 `calls`、`callsPerTick`、单次 `avg` / `P99` / `max`、`totalPerTick`（窗口累计 / tick 数）、超 5ms 次数 `over5.00ms`；含 idle-skip 调用 |
| `[SlowContainers]` | 窗口内按累计耗时排序的 top5 容器：`cacheKey`（含维度 / 坐标 / 玩家 / 实体键）与 `calls` / `avg` / `max` / `total`；并列按 `max`、`key` 定序 |
| `[IdleSuffix]` | 静息快路径：完整处理 `full` / 跳过 `skipped` 次数与跳过率 |
| `[LivingItems]` | 每种活物品的窗口槽位次（按功能 ID）：每拍匹配槽位数累加，不是瞬时槽位数；除以窗口 ticks 得平均活跃槽位/拍 |
| `[FunctionCalls]` | 每种功能实际 `tick()` 的调用次数（按功能 ID 列出；`avg` / `max` / `total` 见 `[FunctionTime]`） |
| `[FunctionTime]` | 每种功能 `tick()` 的 `calls` / `avg` / `max` / `total`（按 `total` 降序、`id` 并列定序） |
| `[ContainerDataTime]` | 每种 `HasContainerData` 功能的容器级数据 `tickContainerData()`（阶段 3）`calls` / `avg` / `max` / `total` |
| `[Domains]` | 按领域聚合的单行明细：`id`、`calls=(func=功能调用数,data=容器级调用数)`、`avg`、`max`、`total`、`slots`（窗口槽位次），按 `total` 降序、`id` 并列定序。领域目录集中在 `perf/PerfDomainCatalog`（22 个 `living/domain/<id>` 领域 + `other`，`living_flint_and_steel` 归 `tnt`）；不新增玩法接口，未知 / 第三方功能 ID 归 `other`。聚合只在快照时读 `functionTimings` / `containerDataTimings` / `livingItemCounts`，热路径无新埋点；`sapling` phase、`enderFlush`、`explosion`、`hostFlush`、玩家背包扫描与工具事件 / Mixin 等**不在**当前领域归因范围（Phase 2 再按报告占比决定是否纳入） |
| `[Phases]` | `processContext` 内部阶段（`scan` / `func_tick` / `container_data` / `stress` / `flush_slots`）单次 `avg` / `max` / `calls` |
| `[BlockScanPhases]` | 仅世界方块容器扫描路径的子阶段窗口 `calls` / `avg` / `max` / `total`（与含玩家 / 实体容器的 `[Phases]` 分开）：`maintain`（缓存维护 / 重扫）、`traverse`（区块集合获取 + 区块定位 / 移除，残差）、`chunk_loop`（区块内 BE 拷贝 / 战利品过滤 / 循环，残差）、`capability`（`getCapability`）、`container_total`（`processContainerAt` 合计）、`dispatch`（上下文构建 / 去重）、`idle_probe`（静息探测 / 早退，`trySkipSettledContext`）、`scan`（前置 + 分组扫描，已扣除 `idle_probe`）、`func_tick` / `container_data` / `stress`（写回钩子）/ `flush_slots`。主动扫描下 `blockScan ≈ maintain + traverse + chunk_loop + capability + container_total`；`container_total` 的子项是内部拆分，差值为“容器其余 / 外层其余”。按需模式只记录能力查询与容器处理部分 |
| `[Cache]` | `currentSize` = 各维度容器区块缓存合计（每 tick 在 `onServerTick` 更新）；`selfCleanRemoves` = 窗口内自清理移除次数 |
| `[Snapshot]` | 容器快照 `rebuilds` / `hits` 与 `hitRate` |
| `[Transfer]` | 活漏斗传输成功/失败次数；批次循环吞吐 `moved` / `batches` / `avgBatch`（件/次调用，60 秒累计）、`maxBatches`（单轮最大批数）、`capTruncatedRounds`（被 `MAX_BATCHES_PER_ROUND` 截断的轮数） |
| `[TransferReasons]` | 按 `TransferOutcome.Reason` 枚举名聚合单批收口原因（与 `batches` 同量纲，非成功类 tag 即各原因下的失败轮数） |
| `[TNT/SUPER]` | SUPER 爆炸应用结果（实际改内容 / 仅元数据 / 仅高度图 / no-op）与跳过计数 |

`[SlowContainer]` 是**即时 WARN**（不属于 60 秒报告）：单次容器处理 ≥ 50ms 时打出，带 `cacheKey`、耗时、
活物品槽数与各功能槽位数（`功能ID:数量` 列表）；经 `FailureThrottle` 以 `slow_container:<cacheKey>` 为 key 限频。
用途是抓「只在某一窗口出现一次」的尖刺 —— 它可能进不了该窗口的 `[SlowContainers]` top5，但仍是单拍卡顿的嫌疑人。

`[PerfSummary]` 里 `discovery` 的逐条明细默认关闭：`ContainerChunkCache` 的 Load / 卸载 / ticket / 扫描 / 待重扫轮转
不再逐条写 DEBUG（需要时加 `-Dlivingitem.debug.discovery=true`）；待重扫队列同一维度整拍无扫描 / 剔除进展
且仍有未就绪请求时，持续 10s 才经 `FailureThrottle.warn` 每分钟告警一条（有进展即清零计时）；未就绪请求首次尝试起超过 200 tick 宽限会被剔除（同样只在 debug 明细留痕）。
待重扫队列行为（ticket 仅跨入 block-ticking 入队、宽限剔除）见「发现缓存」节。`StressOutputManager` 的 `[StressOutput]` 默认只在
netStress / rpm / suCapacity / beType 变化时打一条 DEBUG（逐次明细加 `-Dlivingitem.debug.stress=true`）。

**离线 HTML 报告（不需要 HTTP 服务）**：每个 60 秒窗口结算时，`PerfMetrics.printReport()` 在 reset 之前调用
`captureSnapshot()` 生成不可变 `PerfSnapshot`，写入内存历史环形缓冲（`HISTORY_LIMIT = 60`，约最近 1 小时；
停服与 `resetForTest()` 清空，不落盘）。管理员执行 `/livingitem debug perf`（权限 2）时，把历史快照 +
一个当前进行中窗口交给 `PerfReportExporter`，在 `logs/living_item/perf/livingitem-perf-YYYYMMDD-HHmmss.html`
写出**单文件自包含报告**（模板资源 `assets/living_item/perf/report.html|css|js`，CSS / JS / JSON 全部内嵌，
无网络请求）。页面面向玩家：中文标签、概览卡片、趋势图（整服 vs 本模组、本模组 P99/Max、容器调用量、传输量、
容器发现）、“blockScan 拆解（每拍平均）”面板（`blockScan` 的维护 / 遍历 / 能力查询 / `processContainerAt` 及其内部阶段按每拍均摊与占比展示，缩进子项显示容器内部拆分与“其余”）、窗口切换（点时间按钮或图表）、“领域性能”面板（已归属 / 公共未归属摘要 + 占本模组每拍的堆叠占比条 +
领域表，点击领域行展开成员功能细分）、功能耗时排行、容器级数据耗时、最慢容器 Top20、传输原因分布、
活物品槽位次分布（按功能 ID 显示窗口槽位次与平均槽位/拍）与其他读数；页内同时嵌入完整 JSON（含 `domainCatalog`、`captureContext` 与每快照 `domainTimings` / `blockScanPhases`），支持复制 / 下载给脚本或 AI。
根 JSON 的 `captureContext` 记录导出时的已结算 / 进行中窗口数与诊断开关（`perfDetail` / `debugDiscovery` / `debugStress` / `debugSensing`），页面头部同步显示，便于判断这份报告是否开了专项开关。
领域表的“公共 / 未归属”= 本模组每拍均摊耗时 − 已归属领域每拍均摊耗时，用于避免把领域占比误当成模组全部开销
（扫描 / 快照 / 玩家背包 / 发现队列等公共路径不计入任何领域；已归属领域每拍均摊若超过 `oursAvg`，
页面的“公共 / 未归属”显示为 0、已归属占比裁剪到 100%）。对于没有领域字段的旧报告，页面显示“旧版报告不包含该字段”。快照只保留 top-N 容器与全部
功能条目，避免 1 小时历史把大量 `cacheKey` 塞进内存；采集 / 日志 / 网页读同一窗口数据，网页**不解析日志**。
聊天栏回显的绝对路径可点击：集成服挂 `ClickEvent.Action.OPEN_FILE` 直接交系统关联程序打开；专用服因
NeoForge 序列化过滤 `OPEN_FILE`，降级为 `COPY_TO_CLIPBOARD`（点击复制服务器本机路径）。
完整排查流程（采集包 → 报告分诊 → 结论归档）见 [guides/performance-triage.md](../guides/performance-triage.md)。

### 10.2 性能优化策略汇总

| 策略 | 位置 | 效果 |
|------|------|------|
| ContainerChunkCache | 容器发现 | 避免全量扫描所有区块 |
| 静息快路径 | processContext | 已结算且无活物品、无持续工作的容器只逐槽探测 `IS_LIVING`，跳过内容签名、分组和后缀；有标记即唤醒，不能用功能分组代替 |
| 按功能分组 | processContext | 避免 N 倍速度翻倍 |
| 反向索引 | EnderChannelRegistry | 路由清理 O(路由总数) → O(相关路由) |
| 延迟同步 | EnderChannelRegistry | tick 末尾统一发包，减少网络抖动 |
| 贪心提取 | EnderChannelRegistry | 输出槽有物品时优先提取同类型（可堆叠），避免轮询到不同类型导致传输停止 |
| IdentityHashMap 去重 | 大箱子 | 避免同一 IItemHandler 被处理两次 |
| InvWrapper 缓存 | LivingEnderChestAccessor | 直连模式避免每 tick 重复创建 |
| handler 统一读写 | SimpleContainerContext.setItem() | 移除 container.setItem() 路径，统一走 IItemHandler，确保大箱子读写一致，消除物品复制 bug |
| 自维持静态清单 | LivingItemManager（1a-1） | 注册期算出「无物品载体可 tick」的功能清单（当前 3 个：流体 / 红石 / 门面），每 tick 只遍历清单不逐函数判定 |
| APPLICABLE_CACHE | LivingItemManager | 功能适用性缓存，热路径免重复匹配 |

---

### 10.3 性能判读：`PerfMetrics` 的覆盖盲区（血的教训）

- `PerfMetrics` 的 `[Tick]` / `[TickPhases]` 覆盖本模组 `onServerTick` **处理器全程**（玩家 / 方块 / 实体容器、
  写回、收口），但外部 mod 在自己 `ServerTickEvent` 里
  **直接调我们能力接口**的路径（Flux Networks → `ContainerEnergyStorage.receiveEnergy`）
  **完全不在本模组处理器内** ⇒ 不在 `ours*` 计时区间内。
- 因此 `[Tick] oursShare~` 只是「本模组处理器窗口平均耗时 / 服务端窗口平均 MSPT」的近似占比
  （两者同为窗口口径，但分母含全部第三方 tick 工作，且不含外部 mod 直调我们能力接口的耗时）；
  「PerfMetrics 说 living_item 只占 3%」与「外部采样器说某方法占 98.79%」**不矛盾**，
  是覆盖盲区 —— 曾据此误判「卡顿与本模组无关」。
  **交叉验证必须看采样节点的绝对毫秒数，不能只看百分比。**
- 用户的场景描述（「只有传输电力才卡」）比任何采样百分比都值钱 —— **先问场景，再读火焰图**。
- 领域性能表只聚合「功能 tick + 容器级数据 tick」，不是模组总耗时的完整分解：`living_hopper` 等热点能被定位，
  但公共扫描、缓存快照、玩家背包 / 宿主同步、`sapling` / `enderFlush` / `explosion` / `hostFlush` 顶层阶段与工具事件
  不计入领域条目，统一落在报告的“公共 / 未归属”里（Phase 2 再按需补入口）。领域占比异常时先核对“公共 / 未归属”占比，
  不要以为领域相加就覆盖了整个模组。
- `blockScan` 拆解（`[BlockScanPhases]` / 网页面板）只统计世界方块容器扫描：主动扫描包含维护、区块遍历、能力查询与容器处理；
  按需模式（`performance.scan_block_containers=false`）没有 `maintain` / `traverse` / `chunk_loop`，只记录能力查询与容器处理，
  其余落在“外层其余”；`blockScan` 顶账还含扫描分支外层循环等未细分开销，子项之和略小于顶账属正常。容器内部子项只覆盖
  `processContainerAt` 路径，早期返回 / 去重 / 异常隔离等未归类的时间由“容器其余”承接。


## 11. Tooltip 渲染机制（客户端）

Tooltip 是**客户端渲染**的。理解这条链路，才能解释「tooltip 显示的信息不在 NBT 里」
以及「哪些数据能显示、哪些不能」。

### 11.1 数据链路

```
服务端 tick：修改 DataComponent → context.syncSlotToClients(slot, stack)
    ↓ 槽位同步包（ClientboundContainerSetSlotPacket，含全部 networkSynchronized 组件）
客户端：物品副本更新
    ↓ 玩家悬停
ItemTooltipEvent（NeoForge 客户端事件，见 client/render/LivingItemTooltip.java）
    ↓ 各功能 addToTooltip(...) 读取客户端副本 + 实时计算
渲染
```

### 11.2 信息的三类来源

| 来源 | 例子 | 是否需要存储 |
|---|---|---|
| **纯实时计算** | 耦合管径（物品类型查表）、偏好周期（= 堆叠数）、宽带态（count==1） | 否——物品身份与堆叠数的纯函数，渲染时现算 |
| **DataComponent**（NBT + 网络双通道） | 铜灯电量 `chargeMilliFe` | 组件注册时成对声明：`persistent(CODEC)` 写 NBT，`networkSynchronized(STREAM_CODEC)` 同步客户端——**两条独立管道** |
| **服务端内存态** | `ContainerPowerData` 的周期估计/解锁度/合因子 | 不同步也不持久——**当前 tooltip 显示不了**，需阶段五 telemetry 写回组件 |

### 11.3 关键结论

1. **客户端能读什么，取决于什么被同步**：组件有 `networkSynchronized` 就能显示；
   `ContainerPowerData` 这类服务端内存态永远显示不了，除非显式写回组件；
2. **NBT 持久化与网络同步是两条独立管道**：「不在 NBT 里」不影响显示，
   「没有 networkSynchronized」才影响；
3. **服务端改组件后必须 syncSlotToClients**：漏了它，客户端副本是旧的，tooltip 显示旧值
   （原版 `broadcastChanges()` 的 `ItemStack.matches()` 检测不到自定义组件变化，见 §2.4）；
4. **`Item.TooltipContext` 当前传 `EMPTY`**（LivingItemTooltip.java）——tooltip 里查不了
   世界状态，因此「检测数据写回组件」是唯一正路，而不是在 tooltip 里反查世界。

### 11.4 与电力层 telemetry 的关系

阶段五的 tooltip 仪表盘（检测周期/相数/解锁度/功率）即按此机制实现：
服务端事件驱动算出的检测值 → 写回该槽位物品的小型 DataComponent
（参照 `LivingGrateData.sumSignal` 模式）→ `syncSlotToClients` → 客户端 tooltip 读取。
只在数值变化时同步，无额外开销。

---

## 12. 关键文件索引

| 文件 | 路径 | 职责 |
|------|------|------|
| `LivingItem.java` | `com.qiqi.li` | Mod 主类，服务端 tick 总入口 |
| `ContainerLivingItemHandler.java` | `container/` | 容器处理器，统一包装 + 按功能分组执行 + TickContext 生命周期 |
| `ContainerChunkCache.java` | `container/` | 容器区块缓存，事件驱动的容器发现 |
| `ContainerContext.java` | `container/` | 组合接口，继承 4 个子接口 |
| `LivingContainer.java` | `container/` | 基础物品读写接口 |
| `SlotInfoProvider.java` | `container/` | 槽位能力查询接口 |
| `ContainerSync.java` | `container/` | 客户端同步接口 |
| `ContainerIdentity.java` | `container/` | 容器身份标识接口 |
| `SimpleContainerContext.java` | `container/` | 统一容器上下文实现 + 脏槽位批量同步 |
| `TickContext.java` | `container/` | Tick 级临时状态 + 脏槽位集合 |
| `ContainerSnapshot.java` | `container/` | 容器快照，预扫描连接图（过滤构建委托给 HopperFilterBuilder） |
| `ContainerCompatibilityConfig.java` | `transfer/` | 容器兼容性配置 |
| `SlotResolver.java` | `transfer/` | 槽位方向解析器 |
| `SlotAccessor.java` | `transfer/` | 存储后端抽象接口 |
| `SlotAccessorFactory.java` | `transfer/` | 注册式 Accessor 工厂 |
| `SlotInteraction.java` / `SlotInteractions.java` | `transfer/` | 槽位交互接口 + 注册表/分发器（三处传输分支唯一入口） |
| `PlainSlotAccessor.java` | `transfer/` | 普通槽位访问器 |
| `FilteredSlotAccessor.java` | `transfer/` | 过滤装饰器 |
| `NeighborSlotAccessor.java` | `transfer/` | 邻居容器访问器 |
| `FilterData.java` | `transfer/` | 传输过滤规则数据（跨领域共享） |
| `PerfMetrics.java` | `perf/` | 性能监控 |
| `ContainerMonitor.java` | `debug/` | 容器监控系统，检测物品复制/丢失/活物品覆盖 |
| `ContainerMonitorCommand.java` | `debug/` | `/livingitem debug` 命令注册 |
| `ContainerFluidData.java` | `domain/water/` | 容器流体数据，BFS 水流蔓延 + 物品推动 |
| `LivingBucketFunction.java` | `domain/water/` | 活桶（交互型）：FluidStack 内容组件，汲/倒（旧活水桶功能类已随桶源退役删除） |
| `TransferPipeline.java` | `domain/hopper/` | 统一传输入口，含容器内传输的 `Container` 接口槽位过滤，复用 `CrossContainerTransfer.getNeighborContainer` |
| `HopperFilterBuilder.java` | `domain/hopper/` | 活漏斗过滤链构建（从 ContainerSnapshot 提取） |
| `CrossContainerTransfer.java` | `domain/hopper/` | 跨容器传输，含 `Container` 接口槽位过滤 + `tryPullFromNeighbor`/`tryPushToNeighbor` 核心 helper + 方向解析 + 大箱子处理 |
| `EnderRouteManager.java` | `domain/ender/` | 活末影箱路由逻辑集中管理 |