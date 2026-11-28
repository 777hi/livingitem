<!-- markdownlint-disable -->

# Living Redstone (活红石) 技术文档

> **适用版本**: Minecraft 1.21.1

## 目录

- [§0 玩法定义](#0-玩法定义)
- [1. 架构概览](#1-架构概览)
  - [1.1 什么是活红石？](#11-什么是活红石)
  - [1.2 关键类和职责](#12-关键类和职责)
- [2. 数据结构](#2-数据结构)
  - [2.1 LivingRedstoneData — 活红石粉物品数据](#21-livingredstonedata--活红石粉物品数据)
  - [2.2 LivingRedstoneTorchData — 活红石火把物品数据](#22-livingredstonetorchdata--活红石火把物品数据)
  - [2.3 ContainerRedstoneData — 容器级信号数据](#23-containerredstonedata--容器级信号数据)
  - [2.3.1 EdgeGrid — 每槽自有出边信号网格](#231-edgegrid--每槽自有出边信号网格)
  - [2.4 LivingButtonData — 活按钮物品数据](#24-livingbuttondata--活按钮物品数据)
  - [2.5 LivingLeverData — 活拉杆物品数据](#25-livingleverdata--活拉杆物品数据)
  - [2.6 LivingRedstoneLampData — 活红石灯物品数据](#26-livingredstonelampdata--活红石灯物品数据)
  - [2.7 LivingRepeaterData — 活中继器物品数据](#27-livingrepeaterdata--活中继器物品数据)
  - [2.8 LivingComparatorData — 活比较器物品数据](#28-livingcomparatordata--活比较器物品数据)
  - [2.8.1 LivingObserverData — 活侦测器物品数据（2026-11-11 v2 收窄）](#281-livingobserverdata--活侦测器物品数据2026-11-11-v2-收窄)
  - [2.8.2 ObservableStackState — 公开语义快照](#282-observablestackstate--公开语义快照)
  - [2.9 存储结构](#29-存储结构)
- [3. 信号传播算法](#3-信号传播算法)
  - [3.1 触发时机](#31-触发时机)
  - [3.2 六阶段边信号传播算法](#32-六阶段边信号传播算法)
  - [3.2.1 容器内外红石交互（面信号模型）](#321-容器内外红石交互面信号模型)
  - [3.3 邻居计算](#33-邻居计算)
  - [3.4 信号传播示例](#34-信号传播示例)
  - [3.5 连接状态计算（computeDustConnections）](#35-连接状态计算computedustconnections)
- [4. 活红石火把](#4-活红石火把)
  - [4.1 双重身份](#41-双重身份)
  - [4.2 朝向配置](#42-朝向配置)
  - [4.3 反相器逻辑](#43-反相器逻辑)
  - [4.4 火把独立存在](#44-火把独立存在)
- [5. 活中继器](#5-活中继器)
  - [5.1 功能概述](#51-功能概述)
  - [5.2 核心逻辑](#52-核心逻辑)
  - [5.3 延迟档位](#53-延迟档位)
  - [5.4 信号刷新](#54-信号刷新)
  - [5.5 中继器锁定机制](#55-中继器锁定机制)
- [6. 活比较器](#6-活比较器)
  - [6.1 功能概述](#61-功能概述)
  - [6.2 比较模式（默认）](#62-比较模式默认)
  - [6.3 减法模式](#63-减法模式)
  - [6.4 物品检测](#64-物品检测)
  - [6.5 信号输出](#65-信号输出)
- [7. 堆叠数与信号强度](#7-堆叠数与信号强度)
  - [7.1 设计原则](#71-设计原则)
  - [7.2 信号上限表](#72-信号上限表)
  - [7.3 信号源](#73-信号源)
  - [7.4 传播上限](#74-传播上限)
  - [7.5 传播距离](#75-传播距离)
- [8. 与框架的集成](#8-与框架的集成)
  - [8.1 HasContainerData 接口 —— 红石层只有一个实现者](#81-hascontainerdata-接口--红石层只有一个实现者)
  - [8.2 容器级数据计算流程](#82-容器级数据计算流程)
  - [8.3 HasDirection 接口（火把/中继器/比较器）](#83-hasdirection-接口火把中继器比较器)
  - [8.4 僵尸数据清理（v12 修复 → 2026-10-08 职责转移）](#84-僵尸数据清理v12-修复--2026-10-08-职责转移)
  - [8.5 稳态跳过优化（已移除，v19.1）](#85-稳态跳过优化已移除v191)
- [9. 实施状态](#9-实施状态)
  - [已完成（P0-P2）](#已完成p0-p2)
  - [计划中（P3）](#计划中p3)
  - [未来扩展](#未来扩展)
- [10. 图标渲染](#10-图标渲染)
  - [10.1 活红石粉图标](#101-活红石粉图标)
  - [10.2 活侦测器图标（2026-11-11 修复）](#102-活侦测器图标2026-11-11-修复)

---

## §0 玩法定义

> **实现入口**：`living/domain/redstone/` —— 关键类：`LivingRedstoneFunction`（唯一驱动点，自维持）·
> `RedstonePropagation`（BFS 传播核心）· `ContainerRedstoneData`（容器级信号数据，EdgeGrid）·
> `RedstoneRegistration`（9 Function + 交互规则注册）

> **性质**：本节「规则」是**契约**（违反即 bug），不是实现细节 —— 它是本子系统
> **功能需求的来源**与**行为对错的判据**。⚠️ **只写规则与语义**；数值与操作步骤归实现层。

**语义**：**活红石 = 红电的信号层主体** —— 在 2D 容器网格里实现**原版红石信号传播的等价逻辑**，
采用**边信号模型**（每槽拥有朝 4 个方向发出的 4 条出边）。同层另有铜块元件
（[活铜](living-copper-tech.md)）；与活涂蜡铜块**发电层**合称**红电**（[glossary.md](../glossary.md)）。

**获取**：原版红石元件（粉 / 火把 / 按钮 / 拉杆 / 红石灯 / 中继器 / 比较器 / 红石块 / 侦测器）+ 活化。

**核心循环**：信号源写边 → 红石粉衰减传播 → 各元件按自身规则处理 → 消费者（红石灯）响应；
**与世界红石双向互通**（容器边界出边即面边界）。

**规则**（违反即 bug）：

| # | 规则 | 为什么 / 后果 |
|---|---|---|
| 1 | **边信号模型**：边归**发出方**所有（v15 起） | 读某方向输入 = 读**邻居的对应出边**；旧「共享边」模型已废 |
| 2 | 红石粉**自身强度** = `max(非粉入边, 粉入边 - 1)` —— 衰减只在**粉→粉**这一跳；信号上限随**堆叠数** | 对齐原版 `calculateTargetStrength`（非粉邻居不减）；粉对外一律按**自身强度**输出，1 强度的粉必须能驱动中继器 / 比较器 / 灯 |
| 3 | 火把 = 信号源 + **反相器** + **3 边输出**（排除输入边） | 反相环必须**永不冻结**（振荡守卫，见下） |
| 4 | 中继器 = **延迟**（一档 2 game tick）+ 单向 + 信号刷新 | — |
| 5 | 比较器 = 比较 / 减法 + **物品检测** + 边网格回退读取 | 链式依赖需迭代到稳定（≥4 级双向链） |
| 6 | 红石灯 = **消费者**（`anyInputOfSlot` 亮 / 灭） | 不参与传播 |
| 7 | **与世界红石双向互通** | 容器边界即面边界 |
| 8 | **活侦测器只观察输出反方向的相邻槽**：普通物品比较稳定 registry ID、精确数量与活化身份；活物品可由各 `LivingItemFunction` 显式公开语义状态；正面越界 = 无目标、不工作 | 局部布线对齐原版「看正面一格」；不扫描整个容器、不比较全部 DataComponent（耐久/名称/未知内部数据默认不触发） |
| 9 | **侦测采样在红石 Phase 5 结算后统一执行**：全部侦测器先从同一最终边网格捕获，再统一比较；红石元件公开可见配置 + 四向最终出边，排除倒计时/历史字段 | 比较器/粉/切铜输出不能从组件猜；统一采样消除槽位遍历顺序和半结算状态；新受理最早下一拍参与传播 |
| 10 | **活侦测器时序 = 2gt 延迟 + 2gt 单边脉冲**；延迟/脉冲（含结束拍）中的变化严格丢弃并追平基线；首次放入、改向、机械移动、拆合堆叠、运行账本重建只建立基线，不发脉冲；运行态不跟物品迁移 | 对齐原版忙碌窗口（不恢复后补发）；方向是输出向，正面 = 反方向；堆叠只改变 `getSignalCap(count)` |

**能力清单**：✅ 9 种元件（粉 / 火把 / 按钮 / 拉杆 / 灯 / 中继器 / 比较器 / 红石块 / 侦测器）
· ✅ 边信号模型 + 六阶段 BFS + 面信号模型 · ✅ 僵尸数据清理
· ✅ **驱动权已收归单点**（`LivingRedstoneFunction` 自维持 + 守卫，2026-10-08）


· 🔮 活潜影箱集成（信号穿透边界，做层次化芯片设计）

**验证入口**：

| 规则 / 能力 | 守卫 |
|---|---|
| 1 边模型 · 7 跨层查询 | `ContainerRedstoneDataTest`（跨层信号查询：读邻居出边而非自身） |
| 2 堆叠数 · 衰减 · 粉自身强度 | `ContainerRedstoneDataTest`（信号上限 / 距离随堆叠增长；**强度 1 的粉驱动中继器 / 比较器 / 灯**；比较器读满强度粉输出 15；边界粉仍按到达值对外） |
| 3 反相环不冻结 | `ContainerRedstoneDataTest`（**火把反相环：lit 逐 tick 翻转、振荡永不冻结** —— 状态演化回归守卫） |
| 4 中继器延迟 | `ContainerRedstoneDataTest`（一档 2 game tick 后才输出） |
| 5 比较器链 | `ContainerRedstoneDataTest`（比较器链 ≥4 级双向全亮） |
| 6 红石灯 | `ContainerRedstoneDataTest`（被供电点亮 / 失去信号熄灭） |
| 端到端 | `ContainerRedstoneIntegrationTest` |
| 8-10 活侦测器（相邻槽语义粒度 / 结算后统一采样 / 红石公开状态 / 严格忙碌窗口 / 2gt×2 / 改向移动拆合重建基线 / 单边 cap / 账本丢失无假脉冲 / movedSlots 索引刷新） | `LivingObserverTest` · `DirectionalLivingModelTest`（平面模型/方向组件）· ✅ 2026-11-11 用户真机验收：v2 功能、活塞本体侦测、平面图标与四向旋转正常 |

---

## 1. 架构概览

### 1.1 什么是活红石？

活红石系统在 2D 容器网格（如 9×6 背包、9×3 箱子）中实现了原版红石信号传播的等价逻辑。采用**边信号模型**：信号存储于每条边上，每个槽位拥有**自己朝 4 个方向发出的 4 条出边**（`edges[slot*4+dir]`），活红石粉通过 BFS 传播信号，活红石火把/中继器/比较器作为信号源直接向自己的出边写入信号，信号强度受堆叠数量影响。

> **v15 边模型重构**：旧版为「共享边」模型（相邻两槽共用同一条 `hEdges`/`vEdges` 数组条目，A 的 RIGHT 边 = B 的 LEFT 边）。新版改为「每槽自有出边」模型——边归**发出方**所有，某槽读某方向输入时读的是**邻居的对应出边**（`inputAt(slot,dir)=edgeGrid.get(neighbor,oppositeDir(dir))`）。详见 §2.3.1 与 §3.2.1.1。

```
┌──────────────────────────────────────────────────────────────────┐
│                    活红石 边信号传播流程                           │
│                                                                  │
│  ┌──────────────────┐    写边       ┌──────────────────┐        │
│  │ 活红石火把（点亮） │ ──────────→  │ 活红石粉（介质）  │        │
│  │ cap = 信号上限    │  set(slot,   │ 读4边 → 自身强度   │        │
│  │ 排除输入边(3边出) │   RIGHT, 15) │ (对粉 -1) 写4边入队 │        │
│  └──────────────────┘              └────────┬─────────┘        │
│                                            │ BFS 传播           │
│                                            ▼                    │
│                              ┌──────────────────────────┐      │
│                              │ ContainerRedstoneData     │      │
│                              │   .calculate()            │      │
│                              │   EdgeGrid + 每槽自有出边  │      │
│                              │   每 tick 传播 + 输出     │      │
│                              └────────┬─────────────────┘      │
│                                       │                         │
│              ┌────────────────────────┼──────────────────┐     │
│              ▼                        ▼                  ▼     │
│        ┌──────────┐           ┌──────────┐       ┌──────────┐ │
│        │ 活红石粉  │           │ 活中继器  │       │ 活比较器  │ │
│        │ 更新信号  │           │ Phase1源  │       │ Phase1源  │ │
│        │ 4边max   │           │ 写方向边  │       │ 写方向边  │ │
│        └──────────┘           └──────────┘       └──────────┘ │
│              ▼                        ▼                  ▼     │
│        ┌──────────┐           ┌──────────┐       ┌──────────┐ │
│        │ 活红石灯  │           │ 活按钮    │       │ 活拉杆    │ │
│        │ anyOfSlot │           │ 长按输出  │       │ 切换输出  │ │
│        └──────────┘           └──────────┘       └──────────┘ │
└──────────────────────────────────────────────────────────────────┘
```

### 1.2 关键类和职责

| 类名 | 文件位置 | 职责 |
|------|---------|------|
| `LivingRedstoneFunction` | `domain/redstone/LivingRedstoneFunction.java` | 活红石粉功能入口；**红石层唯一驱动点** —— 唯一实现 `HasContainerData`，自维持 + 带守卫 |
| `LivingRedstoneTorchFunction` | `domain/redstone/LivingRedstoneTorchFunction.java` | 活红石火把功能入口，实现 `HasDirection`（2026-10-08 起不再实现 `HasContainerData`） |
| `LivingButtonFunction` | `domain/redstone/LivingButtonFunction.java` | 活按钮功能，右键长按输出信号 |
| `LivingLeverFunction` | `domain/redstone/LivingLeverFunction.java` | 活拉杆功能，右键切换开关 |
| `LivingRedstoneLampFunction` | `domain/redstone/LivingRedstoneLampFunction.java` | 活红石灯功能，信号消费者 |
| `LivingRepeaterFunction` | `domain/redstone/LivingRepeaterFunction.java` | 活中继器功能，延迟 + 单向 + 信号刷新 |
| `LivingComparatorFunction` | `domain/redstone/LivingComparatorFunction.java` | 活比较器功能，比较/减法 + 物品检测 |
| `LivingObserverFunction` | `domain/redstone/LivingObserverFunction.java` | 活侦测器功能入口，实现 `HasDirection`；方向 = 输出向，公开状态由 Function 契约提供，运行态归容器红石账本 |
| `ContainerRedstoneData` | `domain/redstone/ContainerRedstoneData.java` | 容器级红石信号数据，`calculate()` 编排 6 个 phase |
| `RedstonePropagation` | `domain/redstone/RedstonePropagation.java` | 6 个 phase 方法与辅助方法（`propagateDir`/`computeDustConnections`/`computeComparatorOutput`/`checkRepeaterLocked` 等），持有共享 mutable 引用，用完即弃（v17 从 `ContainerRedstoneData` 提取） |
| `EdgeGrid` | `domain/redstone/ContainerRedstoneData.java` | 每槽自有出边信号网格，内嵌类（v15 起 `edges[slot*4+dir]`，v17 改为包级可见供 `RedstonePropagation` 访问） |
| `LivingRedstoneData` | `domain/redstone/LivingRedstoneData.java` | 活红石粉物品级数据：信号强度 + 是否激活 |
| `LivingRedstoneTorchData` | `domain/redstone/LivingRedstoneTorchData.java` | 活红石火把物品级数据：朝向 + 是否点亮 |
| `LivingButtonData` | `domain/redstone/LivingButtonData.java` | 活按钮数据：是否按下 |
| `LivingLeverData` | `domain/redstone/LivingLeverData.java` | 活拉杆数据：是否激活 |
| `LivingRedstoneLampData` | `domain/redstone/LivingRedstoneLampData.java` | 活红石灯数据：是否点亮 |
| `LivingRepeaterData` | `domain/redstone/LivingRepeaterData.java` | 活中继器数据：方向 + 延迟 + 供电 + 计时器 |
| `LivingComparatorData` | `domain/redstone/LivingComparatorData.java` | 活比较器数据：方向 + 模式 + 输出强度 |
| `LivingObserverData` | `domain/redstone/LivingObserverData.java` | 活侦测器物品级数据：仅持久输出方向；观测基线 / 延迟 / 脉冲相位不跟物品走 |
| `LivingRedstoneDecorator` | `client/render/LivingRedstoneDecorator.java` | 活红石粉物品栏图标装饰器，绘制连接纹理 + 动态着色 |

---

## 2. 数据结构

### 2.1 LivingRedstoneData — 活红石粉物品数据

```java
public record LivingRedstoneData(
    int signalStrength,    // 当前信号强度
    boolean isPowered,     // 是否被信号激活
    byte connections       // 连接状态（位掩码，4 方向）
) implements TooltipProvider {

    public static final byte CONN_UP    = 1 << 0;  // 0b0001
    public static final byte CONN_DOWN  = 1 << 1;  // 0b0010
    public static final byte CONN_LEFT  = 1 << 2;  // 0b0100
    public static final byte CONN_RIGHT = 1 << 3;  // 0b1000

    public static final LivingRedstoneData DEFAULT = new LivingRedstoneData(0, false, (byte)0);

    public LivingRedstoneData withSignal(int strength) {
        return new LivingRedstoneData(strength, isPowered, connections);
    }

    public LivingRedstoneData withPowered(boolean powered) {
        return new LivingRedstoneData(signalStrength, powered, connections);
    }

    public LivingRedstoneData withConnections(byte connections) {
        return new LivingRedstoneData(signalStrength, isPowered, connections);
    }
}
```

| 字段 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `signalStrength` | int | 0 | 当前信号强度 |
| `isPowered` | boolean | false | 是否被红石信号激活 |
| `connections` | byte | 0 | 连接状态位掩码，对应 CONN_UP/DOWN/LEFT/RIGHT |

**连接状态位掩码**：每个方向占 1 bit，共 4 个方向。`connections = CONN_UP | CONN_RIGHT` 表示上、右方向有连接。连接状态由 `computeDustConnections` 在 Phase 4 计算，用于 `LivingRedstoneDecorator` 绘制连接纹理。

### 2.2 LivingRedstoneTorchData — 活红石火把物品数据

```java
public record LivingRedstoneTorchData(
    Pos2D direction,    // 朝向（默认 UP）
    boolean isLit       // 是否点亮
) implements TooltipProvider {

    public static final LivingRedstoneTorchData DEFAULT =
        new LivingRedstoneTorchData(Pos2D.UP, true);

    public LivingRedstoneTorchData withDirection(Pos2D dir) {
        return new LivingRedstoneTorchData(dir, isLit);
    }

    public LivingRedstoneTorchData withLit(boolean lit) {
        return new LivingRedstoneTorchData(direction, lit);
    }
}
```

| 字段 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `direction` | Pos2D | UP | 火把朝向，决定输出方向和输入方向 |
| `isLit` | boolean | true | 是否点亮（默认点亮，输入端有信号时熄灭） |

### 2.3 ContainerRedstoneData — 容器级信号数据

```java
public class ContainerRedstoneData {
    private static final int TICKS_PER_REPEATER_STEP = 2;  // 中继器 1 档 = 2 game tick

    private EdgeGrid edgeGrid;          // 当前帧边信号网格
    private EdgeGrid prevEdgeGrid;      // 上一帧边信号（用于断电检测）
    private int[] slotMask;             // 槽位元件类型位图（热路径去装箱）
    private boolean processedThisTick;  // 当前 tick 是否已计算

    public ContainerRedstoneData() { ... }  // 无参构造，edgeGrid 在首次 calculate() 时按需创建
    public void calculate(ContainerContext context, TickContext tick) { ... }
    public void resetProcessedFlag() { ... }
    public static boolean hasRedstoneElements(TickContext tick) { ... }  // 本容器有无红石元件（驱动守卫共用）
    public int getSignal(int slot) { ... }  // 便捷别名 = maxSensedSignal（四方向入边最大值）
    public int getBoundarySignal(int dir) { ... }  // 查询指定边界面的输出信号
}
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `edgeGrid` | EdgeGrid | 当前帧边信号网格，存储所有槽位间边的信号值（纯内部信号） |
| `prevEdgeGrid` | EdgeGrid | 上一帧边信号，Phase 0 用于中继器断电检测 |
| `faceInput[4]` | int[4] | 外部注入信号强度（4 方向），仅用于定向元件的输入检测（中继器/比较器/边界火把反相），不参与红石粉传播 |
| `faceOutput[4]` | int[4] | 内部信号在 4 个边界面的输出信号，扫描 edgeGrid 边界边得出，每 tick 更新 |
| `prevFaceOutput[4]` | int[4] | 上一帧 faceOutput，用于变化检测避免不必要的方块更新 |
| `slotMask` | int[] | 每槽位的元件类型位图（`BIT_DUST`/`BIT_TORCH`/…），每 tick 由 `buildSlotMask()` 重建。传播热路径的类型判定走 O(1) 数组访问，替代 `Set<Integer>.contains` 的装箱 + 哈希 |
| `processedThisTick` | boolean | 同一 tick 内多个 Function 触发时，保证只计算一次。每 tick 开始时由 `SimpleContainerContext.setTickContext()` 重置 |
| `TICKS_PER_REPEATER_STEP` | int (static) | 中继器档位到 game tick 的换算系数。档位 N 充能时 `delayTimer = N × 2`，保持原版「1 红石刻 = 2 game tick」语义 |

> **时间分辨率 = 1 game tick**。早期实现每 2 tick 才传播一次（先用容器私有 `tickCounter`，
> 后改为 `getGameTime() % 2`），这把容器内最快振荡周期限制在 4 tick。
> 实测满载 54 格容器单次传播约 4.9μs（不足单 tick 预算的 0.01%），
> 因此取消跳帧，改为每 tick 传播，元件延迟统一以 game tick 计数。

**跨 tick 保留**：`ContainerRedstoneData` 放在 `ContainerLivingItemHandler.CONTAINER_DATA` 的
聚合条目 store 中，按容器缓存键复用，不依赖每 tick 重建的 ctx。信号网格等状态因此可跨 tick 连续；
`resetProcessedFlag()` 随 tick 上下文重置。**红石域不维护墙钟回收心跳**，缓存寿命以
[container-data-lifecycle.md](../reference/container-data-lifecycle.md) §2 的统一契约为准；
游戏 tick 的传播 / 延迟计时不属于缓存 TTL。

### 2.3.1 EdgeGrid — 每槽自有出边信号网格

信号存储在**边**上，而非槽位上。v15 起从共享边模型改为**每槽自有出边**模型：

```
对于 W×H 的槽位网格（slotCount = W×H）：
  edges[slotCount * 4] — 每槽 4 条出边，连续排布
  edges[slot * 4 + dir] — 槽位 slot 朝 dir 方向【发出】的边信号

  dir: E_UP=0, E_DOWN=1, E_LEFT=2, E_RIGHT=3
```

**出边归发出方所有**：源槽用 `set(slot, dir, v)` 写**自己**朝 `dir` 方向发出的边；某槽读 `dir` 方向输入时，读的是**邻居的对应出边**：

```
inputAt(slot, dir):
  neighbor = resolveSlot(slot, dir)
  if neighbor < 0 → return 0                     // 容器外不参与 BFS（外部信号只走 faceInput → 定向元件）
  return edgeGrid.get(neighbor, oppositeDir(dir)) // 邻居朝本槽方向的出边
```

**出边的值 = 发出方的自身发射强度**（所有元件同一口径）：火把 / 中继器 / 比较器 / 红石块 / 侦测器写自己的 `cap`；红石粉写**自身强度** `max(非粉入边, 粉入边 - 1)` —— 「粉 → 粉」的 -1 在**粉算自己强度时**做，不预先扣在自己的出边上。因此二极管 / 灯 / 铜块 / 导电方块读粉的边就拿到满强度（强度 1 的粉也能驱动元件）。

**共享边 vs 每槽出边（v15 变更要点）**：

| 维度 | 旧·共享边 | 新·每槽出边 |
|------|-----------|-------------|
| 存储 | `hEdges[height*(W+1)]` + `vEdges[(H+1)*W]` | `edges[slotCount*4]` |
| A→B 边 | A 的 RIGHT 边 = B 的 LEFT 边（同一数组项） | `edges[A*4+RIGHT]` 与 `edges[B*4+LEFT]` 是**两个独立项** |
| 写值方 | A、B 都可能写同一共享项（谁最后写谁赢） | 只有发出方写自己的出边 |
| 读输入 | `edgeGrid.get(slot, dir)`（共享项） | `inputAt(slot, dir)`（邻居出边） |
| 外部边界 | 存储边界边行/列 | 边界槽位的对应出边即面边界（`computeFaceOutput` 见 §3.2.1） |

**高度计算**：`height = (size + width - 1) / width`（向上取整），兼容最后一行不满的容器（如玩家背包 41 槽 = 9×5 最后一行仅 5 槽）。

**边常量**：
```java
E_UP = 0, E_DOWN = 1, E_LEFT = 2, E_RIGHT = 3
opposite(dir) = dir ^ 1  // 0↔1, 2↔3
edgeIndex(Pos2D) → 将 Pos2D 方向转为边索引
```

**EdgeGrid API**（静态内部类，纯内部信号传播）：
| 方法 | 作用 |
|------|------|
| `get(slot, dir)` | 读槽位朝 `dir` 发出的出边（**注意：是本槽的出边，非入边**），越界返回 0 |
| `set(slot, dir, value)` | 写槽位朝 `dir` 发出的出边（纯内部，不涉及外部交互） |
| `maxOfSlot(slot)` | 4 条出边最大值（用于显示/面输出） |
| `anyOfSlot(slot)` | 任一出边 > 0 |
| `zero()` | 清零所有出边 |

> **读输入一律走 `inputAt`**：所有「读某槽某方向受到的信号」都收敛到 `inputAt/maxInputOfSlot/anyInputOfSlot` 抽象助手（§3.2.1.1），旧模型下 `inputAt ≡ get(slot,dir)`，新模型下 `inputAt = get(neighbor,oppositeDir(dir))`。电力层（涂蜡铜块发电机）通过 `getIncomingEdgeValue(slot,dir)` 读取的也是**入边**（邻居朝本槽的出边）——涂蜡槽是绝缘体，信号层从不为其写边，读自己的出边恒为 0（2026-09-05 修复的 v15 回归：电力层失去全部信号源）；边界外入边返回 0，涂蜡块不感应容器外红石（外部信号走 `faceInput`，从不写入 edgeGrid，与旧版行为一致）。

### 2.4 LivingButtonData — 活按钮物品数据

```java
public record LivingButtonData(
    boolean pressed     // 是否按下
) implements TooltipProvider {

    public static final LivingButtonData DEFAULT = new LivingButtonData(false);

    public LivingButtonData withPressed(boolean p) {
        return new LivingButtonData(p);
    }
}
```

### 2.5 LivingLeverData — 活拉杆物品数据

```java
public record LivingLeverData(
    boolean powered     // 是否开启
) implements TooltipProvider {

    public static final LivingLeverData DEFAULT = new LivingLeverData(false);

    public LivingLeverData withPowered(boolean p) {
        return new LivingLeverData(p);
    }
}
```

### 2.6 LivingRedstoneLampData — 活红石灯物品数据

```java
public record LivingRedstoneLampData(
    boolean lit         // 是否点亮
) implements TooltipProvider {

    public static final LivingRedstoneLampData DEFAULT = new LivingRedstoneLampData(false);

    public LivingRedstoneLampData withLit(boolean l) {
        return new LivingRedstoneLampData(l);
    }
}
```

### 2.7 LivingRepeaterData — 活中继器物品数据

```java
public record LivingRepeaterData(
    Pos2D direction,    // 输出方向
    int delay,          // 延迟档位 1-4（红石刻 = 2 game tick）
    boolean powered,    // 是否接收到输入信号
    int delayTimer,     // 剩余延迟（game tick，0=就绪，到期输出）
    boolean locked      // 是否被侧向信号锁定（锁定时 Phase 3 跳过）
) implements TooltipProvider {

    public static final LivingRepeaterData DEFAULT =
        new LivingRepeaterData(Pos2D.UP, 1, false, 0, false);

    public LivingRepeaterData withDirection(Pos2D dir) { ... }
    public LivingRepeaterData withDelay(int d) { ... }
    public LivingRepeaterData withPowered(boolean p) { ... }
    public LivingRepeaterData withDelayTimer(int t) { ... }
    public LivingRepeaterData withLocked(boolean l) { ... }

    public int outputSignal(int cap) { ... }   // 对外输出强度：有输入且延迟走完才为 cap
}
```

| 字段 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `direction` | Pos2D | UP | 输出方向，决定信号传播方向 |
| `delay` | int | 1 | 延迟档位，1-4 红石刻 |
| `powered` | boolean | false | 输入端是否有信号 |
| `delayTimer` | int | 0 | 剩余延迟（game tick），0 表示就绪，>0 等待中 |
| `locked` | boolean | false | 侧向锁定，true 时 Phase 3 不刷新输入 |

> 对外输出强度只有两档：`outputSignal(cap)` = `powered && delayTimer <= 0 ? cap : 0`。Phase 4 写边与
> tooltip「输出信号」共用它（同源，两处各自推导会出现「提示说亮了、实际没输出」）。

### 2.8 LivingComparatorData — 活比较器物品数据

```java
public record LivingComparatorData(
    Pos2D direction,        // 输出方向
    boolean subtractMode,   // true=减法模式，false=比较模式
    int output              // 对外输出强度（0 = 无输出；每 tick 由 Phase 3 重算写回）
) implements TooltipProvider {

    public static final LivingComparatorData DEFAULT =
        new LivingComparatorData(Pos2D.UP, false, 0);

    public LivingComparatorData withDirection(Pos2D dir) { ... }
    public LivingComparatorData withSubtractMode(boolean sm) { ... }
    public LivingComparatorData withOutput(int value) { ... }

    public boolean powered() { ... }   // 派生访问器：output > 0
}
```

| 字段 | 类型 | 默认值 | 说明 |
|------|------|--------|------|
| `direction` | Pos2D | UP | 输出方向 |
| `subtractMode` | boolean | false | 比较模式（false）/ 减法模式（true） |
| `output` | int | 0 | 对外输出强度（比较 / 减法结果），0 = 无输出 |

> `powered()` 是派生访问器（`output > 0`），不再单独存储 —— 只关心有/无的调用方（图标、锁定判定）语义不变。
> 编码用 `optionalFieldOf("output", 0)`：旧存档里的 `powered` 字段被忽略，下一 tick 按实际重算。

### 2.8.1 LivingObserverData — 活侦测器物品数据（2026-11-11 v2 收窄）

```java
public record LivingObserverData(Pos2D direction) {
    public static final LivingObserverData DEFAULT = new LivingObserverData(Pos2D.UP);
    public LivingObserverData withDirection(Pos2D dir) { ... }
}
```

物品组件**只保存输出方向**。观测目标 = 输出方向反侧的相邻槽；基线、阶段（IDLE / DELAY / PULSE）
与剩余时间属于 `ContainerRedstoneData` 的每槽运行态，换槽 / 机械移动 / 改向 / 拆合堆叠 / 账本重建时
只建立当前基线，不跟随物品迁移，也不制造假脉冲。

### 2.8.2 ObservableStackState — 公开语义快照

框架基础字段 = 空态 / 稳定物品 registry ID / 精确数量 / 活化身份；活物品的全部适用功能可经
`LivingItemFunction#getObservableState` 按唯一 `functionId` 追加语义标签，聚合入口为
`LivingItemFunction.captureObservableState`。标签深拷贝并按功能 ID 排序；未知 DataComponent 默认不参与。
红石元件统一追加 Phase 5 后的四向最终出边，明确排除倒计时与边沿历史。

### 2.9 存储结构

活红石物品的数据存储在 ItemStack 的 DataComponent 中：

```
ItemStack (minecraft:redstone)
├── IS_LIVING: true                              ← 活物品标记
└── LIVING_REDSTONE_DATA: LivingRedstoneData     ← 信号状态
    ├─ signalStrength: int                       ← 当前信号强度
    └─ isPowered: boolean                        ← 是否激活

ItemStack (minecraft:redstone_block)
├── IS_LIVING: true                              ← 活物品标记
└── （无额外数据）                                ← 常亮信号源，无需状态数据

ItemStack (minecraft:redstone_torch)
├── IS_LIVING: true
└── LIVING_REDSTONE_TORCH_DATA: LivingRedstoneTorchData
    ├─ direction: Pos2D                          ← 朝向（UP/DOWN/LEFT/RIGHT）
    └─ isLit: boolean                            ← 是否点亮

ItemStack (minecraft:repeater)
├── IS_LIVING: true
└── LIVING_REPEATER_DATA: LivingRepeaterData
    ├─ direction: Pos2D                          ← 输出方向
    ├─ delay: int                                ← 延迟档位 1-4
    ├─ powered: boolean                          ← 是否有输入信号
    └─ delayTimer: int                           ← 剩余延迟刻数

ItemStack (minecraft:comparator)
├── IS_LIVING: true
└── LIVING_COMPARATOR_DATA: LivingComparatorData
    ├─ direction: Pos2D                          ← 输出方向
    ├─ subtractMode: boolean                     ← 比较/减法模式
    └─ output: int                               ← 对外输出强度（0 = 无输出）

ItemStack (minecraft:observer)
├── IS_LIVING: true
└── LIVING_OBSERVER_DATA: LivingObserverData
    └─ direction: Pos2D                          ← 输出方向（运行态不进组件）
```

---

## 3. 信号传播算法

### 3.1 触发时机

信号传播由 `ContainerRedstoneData.calculate()` 执行，**每 game tick 一次**全量传播重算
（v17.2 起取消跳帧，1 tick 分辨率；⚠️ 本文早先版本写的「每 2 tick / 偶数 tick 传播」已作废）。
单次执行：

`injectExternalInputs` → `reset` → 6 阶段传播 → `computeFaceOutput` → `notifyBoundaryChange`

**驱动权已收归单点**（2026-10-08）：`calculate()` 只由 `LivingRedstoneFunction.tickContainerData()`
**一处**触发。该类**自维持**（`shouldTickWithoutOwnItems` 恒真）—— 即便容器里没有活红石粉，
也进入容器级数据流程，按 `HasContainerData` 优先级 2 被容器处理器调用。

> ⚠️ **收归前**：9 个红石元件 + 活 TNT **各写一段完全相同的调用**，靠 `processedThisTick`
> 幂等短路兜底才没算重 —— 那是「**错误样板的产地**」（活 TNT 那处就是照抄来的，连注释一起抄错）。
> 决策与代价见 [redstone-driver-consolidation-plan.md](../archive/redstone-driver-consolidation-plan.md) §5。

**无红石元件时**（`hasAny == false`）：`edgeGrid.zero()` → `computeFaceOutput`（全 0）→
`notifyBoundaryChange`（通知世界信号消失）。这条分支**同时承担残留归零职责** ——
容器里的活红石被移走后账本仍在（`REDSTONE` 数据未删），下一次 `calculate` 走此分支把信号清掉。
（2026-10-08 前这项工作由 `ContainerLivingItemHandler.zeroResidualRedstone` 兜底，该方法已删除。）

### 3.2 六阶段边信号传播算法

`calculate()` 拆分为 6 个阶段，基于边信号模型。**v17 结构重构**：6 个 phase 方法已从 `ContainerRedstoneData` 提取到 `RedstonePropagation` 类，`calculate()` 创建 `RedstonePropagation` 实例后依次调用各 phase。传播每 game tick 执行一次（v17.2 起 1 tick 分辨率）：

```
calculate(context, tick):
  1. processedThisTick 去重检查
  2. faceInput 刷新：injectExternalInputs(context)（须先于 reset() 的双缓冲交换）
  3. 取容器快照；若 edgeGrid 与容器尺寸不匹配 → 重建

  4. 若全部为空 → edgeGrid.zero() → computeFaceOutput → notifyBoundaryChange → 返回
     （无红石物品时立即清零信号并通知邻居）

  5. 侦测器运行态对齐：移走/改向/拆合/新账本只重建基线；既有 DELAY/PULSE 计时推进
  6. 重置：swap edgeGrid ↔ prevEdgeGrid，清零 edgeGrid
  7. RedstonePropagation prop = new RedstonePropagation(edgeGrid, slotMask, faceInput, ...)
  prop.phase0CountdownDelays()    — 中继器/按钮倒计时 + 断电检测
  prop.phase1CollectSources()     — 信号源（含既有 PULSE 侦测器）写边，红石粉邻居入队
  prop.phase2Propagation()        — BFS 传播（仅红石粉入队，faceInput 不再参与）
  prop.phase4PowerConductors()    — 信号源向导电活物品充能，触发第二波 BFS
  prop.phase3RecheckInputs()      — 重新检测级联输入（中继器/比较器），比较器写回边网格
  prop.phase5UpdateDisplay()      — 更新物品显示状态（火把/灯/红石粉）

  capture all observer targets   — 全部从同一最终 edgeGrid 捕获正面槽公开状态
  settle observer comparisons    — 捕获完再统一比较；新受理只安排未来脉冲
  computeFaceOutput(width, height)
  notifyBoundaryChange(context, ...)  （变化时才通知世界）

  输出通过 Mixin 完成：
  BlockStateBase.getSignal()           — 弱信号（返回 getBoundarySignal()）
  BlockStateBase.getDirectSignal()     — 强信号（返回 getBoundarySignal()）
  RedStoneWireBlock.getConnectingSide() — 让红石粉连接容器方块
```

**与旧模型（槽位信号）的核心区别**：
- 信号存储在**每槽自有出边**上（`edges[slot*4+dir]`），A 朝 B 发出 → `edges[A*4+RIGHT]`，B 读入 → `inputAt(B,LEFT)=edges[A*4+RIGHT]`，无需显式同步
- 信号源**不入队**，直接写自己的出边；BFS 队列**仅包含红石粉**
- 每个组件通过**写自己的出边 / 读邻居出边**实现方向性输入/输出

**Phase 0 — 倒计时**（2026-10-27 定案：中继器逻辑对齐原版 `DiodeBlock`——已排定的状态按原样走完，输入消失不取消，短脉冲不过滤；输入恢复同样按原版语义处理）：
```
遍历中继器：
  if locked → skip
  if !powered → skip
  if delayTimer == 0 → skip

  if delayTimer > 0（ON_DELAY，等待开启）：
    delayTimer--（继续倒计时；归零后由 Phase 3 依输入决定开启或转入 OFF_DELAY）
  else（delayTimer < 0，OFF_DELAY，等待关闭）：
    delayTimer++（向 0 递增）
    if delayTimer == 0 → powered = false（延迟结束，关闭）

遍历按钮：
  if pressed && pulseTimer > 0 → pulseTimer -= 1
  if pulseTimer <= 0 → pressed = false
```

**delayTimer 语义**：利用正负号区分两种延迟方向，无需修改数据记录结构：
| delayTimer | 状态 | 输出信号 | 说明 |
|-----------|------|---------|------|
| > 0 | ON_DELAY | 否 | 输入已出现，等待延迟后开启输出 |
| = 0 | ON | 是 | 正常输出信号 |
| < 0 | OFF_DELAY | **是** | 输入已消失，等待延迟后关闭输出（期间继续输出） |

**Phase 1 — 收集信号源**：
```
信号源直接向自己的边写入信号，不进入队列。
只有红石粉邻居才入队。

遍历火把：
  if !isLit → skip
  cap = getSignalCap(count)
  skipDir = edgeIndex(data.direction().opposite())  // 不输出到输入边
  for 4 方向 dir：
    if dir == skipDir → continue（排除输入边）
    if cap > edgeGrid.get(slot, dir)：
      edgeGrid.set(slot, dir, cap)          // 写自己该方向的边
      if 邻居是红石粉 → 邻居入队

遍历按钮/拉杆：
  if 未激活 → skip
  cap = getSignalCap(count)
  for 4 方向 dir：
    if cap > edgeGrid.get(slot, dir)：
      edgeGrid.set(slot, dir, cap)
      if 邻居是红石粉 → 邻居入队

遍历中继器：
  if !powered || delayTimer > 0 → skip
  cap = getSignalCap(count)
  outDir = edgeIndex(data.direction())      // 仅输出方向
  if cap > edgeGrid.get(slot, outDir)：
    edgeGrid.set(slot, outDir, cap)
    if 邻居是红石粉 → 邻居入队

遍历比较器：
  output = computeComparatorOutput()
  if output <= 0 → skip
  outDir = edgeIndex(data.direction())
  if output > edgeGrid.get(slot, outDir)：
    edgeGrid.set(slot, outDir, output)
    if 邻居是红石粉 → 邻居入队

遍历红石块：
  cap = getSignalCap(count)
  for 4 方向 dir：
    if cap > edgeGrid.get(slot, dir)：
      edgeGrid.set(slot, dir, cap)
      if 邻居是红石粉 → 邻居入队

遍历活侦测器（仅当前运行态为 PULSE 的槽）：
  cap = getSignalCap(count)
  outDir = edgeIndex(direction)        // 输出方向单边
  edgeGrid.set(slot, outDir, cap)
  if 邻居是红石粉 → 邻居入队

返回 BFS 队列（仅含红石粉）
```

**Phase 2 — BFS 传播**：
```
while queue not empty:
  current = queue.poll()
  if 不是红石粉 → continue

  # 自身强度：非粉邻居取边值原样、粉邻居取边值 -1（对齐原版 calculateTargetStrength）
  power = max(非粉 4 向入边 max, 粉邻居 4 向入边 max - 1)

  if power <= 0 → continue

  output = min(power, getSignalCap(自身堆叠数))   // 出边写自身强度，不预减

  for 4 方向 dir：
    neighbor = resolveSlot(current, dir)

    if output > edgeGrid.get(current, dir)：
      edgeGrid.set(current, dir, output)    // 始终写边（无论邻居是什么）
      if neighbor 是红石粉 → 邻居入队       // 仅红石粉入队继续传播
    # 邻居粉下一拍按「粉入边 - 1」再减 1
```

> **设计变更（v12）**：Phase 2 中 `maxInput` 不再纳入 `faceInput`。外部信号仅通过 `getEffectiveInput()` 影响定向元件的输入检测（中继器/比较器/边界火把反相），不参与红石粉 BFS 传播。这从根本上打破了容器输出信号 → 外部世界 → 外部信号重新注入 → 内部传播的反馈回路。

**活漏斗红石信号控制**：
活漏斗在 `LivingHopperFunction.tick()` 中通过 `ContainerRedstoneData.getSignal(slot)` 检测槽位 4 条边是否有信号。任意边信号 > 0 时，漏斗被禁用（跳过传输和冷却倒计时），tooltip 显示红色警告。信号消失后自动恢复传输。

**读取语义（v19.1 修正）**：v15 出边模型下，漏斗/TNT 是非红石组件——信号层从不为它们写边，槽位自身出边恒 0。`getSignal`（= `maxSensedSignal`）改读**四方向入边**的最大值（= 邻居朝本槽发出的出边），与电力层涂蜡采样同语义。旧实现 `edgeGrid.maxOfSlot()`（读自身出边）在 v15 后恒 0，曾导致漏斗锁定 / TNT 点燃永久失效。活 TNT 的点燃检测同款修复。

> ⚠️ 早期版本提到的 `getSlotSignal(slot, size, width)`（额外并入边界 `faceInput`）**已从代码删除** ——
> TNT 现用 `maxSensedSignal`，**不含容器外输入**。这是刻意的：外部信号只对**方向性元件**开放
> （见 §「面信号模型」与 `红电系统.md` 的反馈循环防护），漏斗 / TNT 没有方向概念 ⇒ 天然不在其列。

**Phase 3 — 重新检测输入**：
```
遍历中继器：
  if locked → skip（锁定状态冻结，见 §5.5）
  if powered && delayTimer > 0 → 跳过（ON_DELAY 进行中，由 Phase 0 倒计时）
  inputDir = edgeIndex(data.direction().opposite())
  hasInput = getEffectiveInput(slot, inputDir) > 0  // 内部边 + 边界 faceInput

  // 三种过渡（对齐原版：短脉冲保留、输入恢复不取消已排定的关闭）：
  if hasInput && !powered → powered = true, delayTimer = delay（OFF → ON_DELAY）
  if hasInput && powered && delayTimer < 0 → delayTimer = 0（OFF_DELAY → ON，输入恢复）
  if !hasInput && powered && delayTimer == 0 → delayTimer = -delay（ON → OFF_DELAY）

遍历比较器：
  output = computeComparatorOutput()
  if output != data.output() → 写回组件并同步（组件里的 output 即实际对外强度，tooltip 显示同源）
  // v15：比较器出边的写值已移至 Phase 4（powerConductiveNeighbor 前直接 set，
  // 可抬可压），此处不再用 Phase 3 的 != 兜底——旧共享边模型下该兜底会误压
  // 下游粉的 -1 衰减信号。详见 §3.2.1.1 与 §6.5。
```

**Phase 4 — 充能导电活物品**：

```
phase4PowerConductors(torchSlots, buttonSlots, leverSlots,
    repeaterSlots, comparatorSlots, dustSlots, redstoneBlockSlots, ...):

  secondQueue = 空队列

  # 红石粉：按 connections 方向输出自身强度（不预减，粉算强度时才做粉→粉衰减）
  for dustSlots：
    power = max(非粉入边 max, 粉邻居入边 max - 1)
    if power <= 0 → continue
    output = min(power, getSignalCap(count))
    conn = LivingRedstoneData.of(stack).connections()
    for 4 方向 dir：
      if conn 中 dir 无连接 → continue
      powerConductiveNeighbor(slot, output, dir, secondQueue)

  # 火把：除输入方向外全方向输出
  for torchSlots：
    if !isLit → continue
    cap = getSignalCap(count)
    skipDir = edgeIndex(data.direction().opposite())
    for 4 方向 dir：
      if dir == skipDir → continue
      powerConductiveNeighbor(slot, cap, dir, secondQueue)

  # 按钮/拉杆/红石块：全方向输出
  for buttonSlots/leverSlots/redstoneBlockSlots：
    if 未激活 → continue
    cap = getSignalCap(count)
    for 4 方向 dir：
      powerConductiveNeighbor(slot, cap, dir, secondQueue)

  # 中继器：仅输出方向
  for repeaterSlots：
    if !powered || delayTimer > 0 → continue
    cap = getSignalCap(count)
    outDir = edgeIndex(data.direction())
    powerConductiveNeighbor(slot, cap, outDir, secondQueue)

  # 比较器：仅输出方向，信号为计算结果
  for comparatorSlots：
    output = computeComparatorOutput()
    outDir = edgeIndex(data.direction())
    # v15：直接在 powerConductiveNeighbor 前 set 本槽出边（可抬可压），
    # 替代原 Phase 3 的 != 兜底。关闭时出边归零 → 下游粉下一 tick 自然衰减。
    edgeGrid.set(slot, outDir, output)
    if output <= 0 → continue
    powerConductiveNeighbor(slot, output, outDir, secondQueue)

  # ── powerConductiveNeighbor 实现 ──
  def powerConductiveNeighbor(slot, signal, dir, secondQueue):
    neighbor = resolveSlot(slot, dir)
    if neighbor < 0 → return
    if neighbor 是火把/按钮/拉杆/中继器/比较器/红石块/侦测器 → return
    if neighbor 为空 → return

    # 红石粉：不是导电方块，只设输入边 + 入队让 phase2 算出边
    if neighbor 是红石粉：
      if signal > 0:
        inputEdge = opposite(dir)
        if signal > edgeGrid.get(neighbor, inputEdge):
          edgeGrid.set(neighbor, inputEdge, signal)
        secondQueue.add(neighbor)
      return

    # 雕纹铜块（二极管）与切制铜块（立交桥）：不是导电方块，只设输入边
    # 方向性由 phase4 铜块处理决定。设置全部 4 条边会破坏方向性。
    if neighbor 是雕纹铜块 或 切制铜块：
      if signal > 0:
        inputEdge = opposite(dir)
        if signal > edgeGrid.get(neighbor, inputEdge):
          edgeGrid.set(neighbor, inputEdge, signal)
      return

    # 活铜格栅（加法器）与活铜灯（信号记忆）：不是导线，跳过强充能
    # 它们有独立的功能逻辑（phase1/phase3），不应被强充能穿透。
    if neighbor 是活铜格栅 或 活铜灯 → return

    # 导电方块 / 基础铜块（导线）：全部 4 边充能
    if neighbor 不是基础铜块 且 不是导电方块 → return
    for d2 in 0..3:
      if signal > edgeGrid.get(neighbor, d2):
        edgeGrid.set(neighbor, d2, signal)
        n2 = resolveSlot(neighbor, d2)
        if n2 是红石粉或铜导线 → secondQueue.add(n2)

  # 第二波 BFS：充能导体后，相邻红石粉重新传播
  if secondQueue not empty：
    phase2Propagation(secondQueue, dustSlots, ...)
```

**导体判定**（`isConductiveBlock`）：仅活物品可被充能，复用原版 `isRedstoneConductor` 判定导电性：

```java
private static boolean isConductiveBlock(ItemStack stack) {
    if (stack.getItem() instanceof BlockItem blockItem) {
        return LivingItemManager.isLivingItem(stack)
            && blockItem.getBlock().defaultBlockState()
                .isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
    return false;
}
```

**判定顺序**：`BlockItem` → `isLivingItem` → `isRedstoneConductor`。非活物品即使原版是导体（如普通箱子）也不会被充能。

**充能规则**：
- 普通导电方块（原版 `isRedstoneConductor` 为 true 的活物品）：信号写入该方块的**全部 4 条边**，不衰减，模拟方块被强充能后向四周输出
- **红石粉不是导电方块**：不充能其全部 4 条边。仅设粉朝向源的那条边（输入边，`oppositeDir(dir)`），然后入队让 phase2Propagation 重新处理。phase2 中因 `output <= 输入边` 而跳过输入边，出边写为**粉自身强度**；下游粉按「粉入边 - 1」读到正确的衰减信号
- **雕纹铜块（二极管）与切制铜块（立交桥）不是导电方块**：仅设输入边，不入队。方向性由 phase4 铜块处理决定。设置全部 4 条边会破坏方向性——雕纹铜块只应从输入方向接收信号，切制铜块的水平/垂直通道应分离
- **活铜格栅（加法器）与活铜灯（信号记忆）不是导线**：直接跳过强充能。它们有独立的功能逻辑（格栅的加法器求和、铜灯的信号记录），不应被强充能穿透

| 信号源 | 输出方向 | 信号值 |
|--------|---------|--------|
| 红石粉 | connections 方向 | min(粉自身强度, cap)，自身强度 = max(非粉入边, 粉入边 - 1) |
| 火把 | 除输入方向外 3 方向 | cap |
| 按钮/拉杆 | 4 方向 | cap |
| 红石块 | 4 方向 | cap |
| 中继器 | 朝向方向 | cap |
| 比较器 | 朝向方向 | 计算结果 |
| 侦测器 | 朝向方向（脉冲期 2gt） | cap |

**充能示例**：

```
[火把(15)] [红石粉A] [活箱子] [红石粉B]
              conn:      ──充能──→  conn:
              LEFT+RIGHT  所有边=15  LEFT+RIGHT

Phase 1: 火把 → 边缘[火把, RIGHT]=15
Phase 2: BFS: 红石粉A 读取 15 → 自身强度 15（非粉邻居不减）→ 边缘[A, RIGHT]=15
Phase 4: 红石粉A 的 RIGHT 有连接 → 邻居是活箱子（导体）→ 活箱子 所有边=15
         → 活箱子 RIGHT 邻接红石粉B → 红石粉B 入 secondQueue
         第二波 BFS: 红石粉B 读取 15（方块强充能不衰减）→ 自身强度 15 → 出边 15
Phase 5: 更新显示

[比较器(15)] [红石粉A] [红石粉B]
               输入边=15  出边=15（粉B 自身 14）

Phase 1: 比较器 → 边缘[比较器, RIGHT]=15
Phase 2: BFS: 红石粉A 读取 15 → 自身强度 15 → 边缘[A, RIGHT]=15
Phase 4: 比较器 → powerConductiveNeighbor(比较器, 15, RIGHT, secondQueue):
         邻居 = 红石粉A → 只设输入边(LEFT)=15 → 红石粉A 入 secondQueue
         第二波 BFS: 红石粉A 重新处理：
           power = max(15, ...) = 15
           output = 15
           LEFT(15) ≥ 15 → 跳过（不覆盖输入边）
           RIGHT(15) < 15 → 不覆盖（相等）
           → 红石粉A 出边: LEFT=15, RIGHT=15, ...
           → 红石粉B 读到 15 → 自身强度 14
         结果: 比较器→粉A(15)→粉B(14) ✅ 衰减从粉→粉开始
```

> **v18 变更**：修复活红石比较器输出到红石粉时信号不衰减的问题。`powerConductiveNeighbor` 不再把红石粉的全部 4 条边都设为信号值，改为只设输入边（`oppositeDir(dir)`）然后入队让 phase2 算出边。参见 §6.5 比较器信号输出。

**Phase 5 — 更新显示状态**：
```
遍历火把：
  inputDir = edgeIndex(data.direction().opposite())
  hasInput = edgeGrid.get(slot, inputDir) > 0
  newLit = !hasInput  // 反相：有输入→熄灭
  if isLit != newLit → 更新同步

遍历红石粉：
  maxSignal = min(粉自身强度, getSignalCap(count))   // = 出边值
  conn = computeDustConnections(slot, ...)  // 计算连接状态
  if signalStrength != maxSignal || isPowered != (maxSignal > 0) || connections != conn → 更新同步

遍历红石灯：
  hasSignal = anyInputOfSlot(slot)
  if lit != hasSignal → 更新同步
```

**Phase 5 之后 — 计算面输出（computeFaceOutput）**：
```
每槽自有出边模型下，朝外的面信号 = 边界槽位朝该方向发出的出边最大值：
  faceOutput[E_UP]    = max( slot 在顶行 c ∈ [0,W) 的 edges[c*4+E_UP] )
  faceOutput[E_DOWN]  = max( slot 在底行 c ∈ [0,W) 的 edges[(H-1)*W+c)*4+E_DOWN] )
  faceOutput[E_LEFT]  = max( slot 在左列 r ∈ [0,H) 的 edges[r*W*4+E_LEFT] )
  faceOutput[E_RIGHT] = max( slot 在右列 r ∈ [0,H) 的 edges[(r*W+W-1)*4+E_RIGHT] )

仅包含内部信号（edgeGrid 不再存储外部信号），
避免外部信号被误输出导致反馈循环。
```

**设计要点**：
- **每槽自有出边（v15 起）**：源写自己的出边 `set(slot,dir,v)`，目标读输入走 `inputAt(slot,dir)=get(neighbor,oppositeDir(dir))`，二者在旧共享边模型下语义等价、新模型下各自独立。详见 §3.2.1.1
- **BFS 仅红石粉**：队列只包含红石粉，信号源和终端不参与传播循环
- **边界出边即面边界**：边界槽位朝外的出边（`edges[slot*4+边界dir]`）即面信号来源，`computeFaceOutput` 扫描这些出边得出 `faceOutput`
- **向上取整高度**：`(size + width - 1) / width` 兼容非满行容器（如玩家背包 41 槽）
- **导体充能**：Phase 4 通过 `isRedstoneConductor` 自动判定所有 BlockItem 的导电性，不依赖功能注册。中继器/比较器通过邻居出边自动读取导体的信号，无需特殊处理
- **第二波 BFS**：充能导体后触发第二轮 BFS，确保信号穿过导体继续在红石粉中传播

### 3.2.1 容器内外红石交互（面信号模型）

容器内红石信号可与外部世界红石双向交互。采用**面信号模型**：容器的 4 个水平面各有一个输入通道和一个输出通道，对标原版 `getSignal(face)` 语义。

#### 3.2.1.1 边模型重构（v15：共享边 → 每槽自有出边）

v15 把 EdgeGrid 从「相邻两槽共用一条 `hEdges`/`vEdges`」重构为「每槽拥有自己朝 4 方向发出的 4 条出边 `edges[slot*4+dir]`」。这是纯存储层重构，传播算法与元件行为不变。

**重构动机（共享边模型的局限）**：
- 同一物理边由两个端点共享，谁最后写谁赢，无法区分「A 发给 B」与「B 反向发给 A」；
- 比较器/中继器读输出方向边时，会读到下游粉经共享边**反向写回**的 -1 衰减信号，迫使 phase3 用 `!=` 兜底去纠正，逻辑耦合脆弱；
- 电力层 `runBfs` 读 `getEdgeValue(current,dir)` 时，共享边值混合了双向写入，语义不纯。

**重构策略（增量抽象层）**：分两步，行为全程由测试护驾。
1. **Step A — 引入 input 抽象层**：所有「读某槽某方向受到的信号」收敛到 `inputAt/maxInputOfSlot/anyInputOfSlot` 助手。抽象层内部在共享边模型下 `inputAt(slot,dir) ≡ edgeGrid.get(slot,dir)`，在新模型下 `inputAt(slot,dir) = edgeGrid.get(neighbor, oppositeDir(dir))`——调用方无需感知。Step A 合入后全测试绿，证明行为等价。
2. **Step B — 翻 EdgeGrid 存储**：`hEdges`/`vEdges` → `edges[slot*4+dir]`，`get/set` 改为返回本槽出边。写方（信号源、propagateDir、powerConductiveNeighbor）本就写「自己朝 dir 发出的出边」，无需改动；读方已全部走 inputAt。Step B 合入后信号层 + 电力层测试全绿。

**读写语义对照**：
```
写（发出方）：  edgeGrid.set(slot, dir, v)      → edges[slot*4+dir] = v
读输入：        inputAt(slot, dir)              → edges[neighbor*4 + oppositeDir(dir)]
                （neighbor<0 时回退 faceInput[dir]）
读本槽出边：    getEdgeValue(slot, dir)         → edges[slot*4+dir]   （电力层上升沿采样用）
面输出：        computeFaceOutput 扫描边界槽位出边
```

**配套清理（v15）**：比较器出边的写值从 phase3 的 `!=` 兜底移至 phase4（`powerConductiveNeighbor` 前直接 `set` 本槽出边，可抬可压）。原因：共享边下 `!=` 会误压下游粉 -1 衰减信号；每槽出边下该出边只归比较器自己所有，不再有污染，且 phase4 直接 set 能保证关闭时出边归零、下游粉自然衰减。详见 §6.5。

#### 核心数据结构

```
ContainerRedstoneData
├── edgeGrid              — 边信号网格（纯内部信号，外部信号不写入）
├── faceInput[4]          — 每面的外部输入信号（4 方向）
├── faceOutput[4]         — 每面的内部输出信号（扫描 edgeGrid 边界边得出）
├── prevFaceOutput[4]     — 上一帧面输出（用于变化检测）
└── prevEdgeGrid          — 上一帧边信号（用于断电检测）

RedstonePropagation（v17 提取，用完即弃）
├── 持有 edgeGrid / slotMask / faceInput 等共享 mutable 引用
├── phase0 ~ phase5 方法
└── 辅助方法（propagateDir / powerConductiveNeighbor / computeDustConnections 等）

```

**面信号模型核心思想**：`edgeGrid` 回归纯粹的内部传播角色，`faceInput` / `faceOutput` 作为容器面的抽象，对标原版的 `getSignal(face)`：

| 数据 | 内容 | 用途 |
|------|------|------|
| `edgeGrid` | 纯内部信号 | 内部槽位间信号传播 |
| `faceInput[4]` | 外部注入信号 | 定向元件输入检测（中继器/比较器/边界火把反相） |
| `faceOutput[4]` | 内部信号输出 | 对外暴露（getBoundarySignal），每 tick 更新 |

#### 输入：外部信号注入（injectExternalInputs）

在 `calculate()` 开始时（Phase 0 之前），遍历容器**所有关联方块位置**（大箱子遍历两个半箱），读取四周的红石信号：

```
injectExternalInputs(context):
  1. 获取关联方块位置列表（大箱子 = 两个半箱）
  2. 对每个位置：
     a. 获取方块的朝向（facing）
     b. 遍历 4 个世界方向（NORTH/SOUTH/WEST/EAST）
     c. 读取邻居方块的信号: level.getSignal(pos.relative(worldDir), worldDir)
     d. CrossContainerTransfer.worldToGrid(worldDir, facing) → 内部网格方向
     e. faceInput[internalDir] = max(faceInput[internalDir], signal)
  3. 仅记录到 faceInput，不写入 edgeGrid
```

**关键变化**：外部信号**不再写入 edgeGrid**，仅存储在 `faceInput[4]` 中。`edgeGrid` 保持纯内部信号，从根本上避免外部信号污染输出。

#### 外部信号用途：组件状态检测（getEffectiveInput）

外部信号（`faceInput`）**不再参与红石粉 BFS 传播**，仅通过 `getEffectiveInput()` 影响组件状态检测：

```
getEffectiveInput(slot, dir, width, height):
  edgeVal = edgeGrid.get(slot, dir)  // 优先使用内部边信号
  if edgeVal > 0 → return edgeVal
  
  // 内部边无信号，检查边界外部信号
  if slot 在边界 && dir 指向该面 → return faceInput[dir]
  return 0
```

`getEffectiveInput()` 被以下组件使用：

| 组件 | Phase | 用途 |
|------|-------|------|
| 中继器 | Phase 0 (倒计时) | 边界中继器检测输入是否持续 |
| 中继器 | Phase 3 (重新检测) | 判断中继器是否被供电 |
| 火把 | Phase 4 (充能导体) | 边界火把按外部输入反相亮灭（无烧毁机制，反相环永不冻结） |
| 火把 | Phase 5 (更新显示) | 更新火把 lit 显示状态 |
| 比较器 | computeComparatorOutput | 比较器主输入信号检测 |
| 红石灯 | Phase 5 (更新显示) | 信号消费者（不读取容器外部信号，2026-10-27 定案） |

**关键**：`seedBoundaryDust` 方法已被移除。外部信号不再将边界红石粉加入 BFS 队列，从根本上切断了外部信号重新注入内部传播的路径。

#### 输出：内部信号传出（computeFaceOutput）

传播 tick 结束时执行 `computeFaceOutput`，扫描 edgeGrid 边界边：

```
computeFaceOutput(width, height):
  扫描边界槽位的出边，取每面最大值：
    faceOutput[E_UP]    = max(顶行槽位 edges[slot*4+E_UP])
    faceOutput[E_DOWN]  = max(底行槽位 edges[slot*4+E_DOWN])
    faceOutput[E_LEFT]  = max(左列槽位 edges[slot*4+E_LEFT])
    faceOutput[E_RIGHT] = max(右列槽位 edges[slot*4+E_RIGHT])

  仅包含内部信号（edgeGrid 不存储外部信号），
  避免外部信号被误输出导致反馈循环。
```

> **边界粉的口径转换**：粉的出边存**自身强度**，而世界侧把容器当**方块**读
> （原版 `getBestNeighborSignal` 对非粉方块不减 1）。所以边界槽是粉时，`computeFaceOutput`
> 补回「粉 → 粉」的那次 -1（**出边值 - 1**），让容器边界等价于一格粉、
> 与世界粉链衰减一致；其余元件（火把 / 中继器 / 红石块…）按自身强度直接对外。
> 代价：世界侧紧贴容器的**比较器**读粉边界仍会少 1（世界侧读的是方块信号，无法区分粉与其它方块）。

**输出路径**：

```
内部信号源（火把/红石块/红石粉等）
  → phase1-5 传播 → edgeGrid 边界边
  → computeFaceOutput → faceOutput[dir]
  → getBoundarySignal(dir) → faceOutput[dir]
  → BlockStateBaseMixin.onGetSignal（Mixin 注入）
  → 容器方块对外输出红石信号
```

#### 反馈循环防护

**v12 改进**：通过三层机制彻底打破反馈循环：

```
外部输入 → faceInput[4] → getEffectiveInput() → 组件状态检测（仅此用途）
                              │
                              ✗ 不再参与 phase2Propagation（maxInput 不含 faceInput）
                              ✗ 不再调用 seedBoundaryDust（方法已移除）
                              │
内部信号源 → edgeGrid（纯内部） → computeFaceOutput → faceOutput[4] → 对外输出
                              │
          faceInput 无法再驱动 edgeGrid 传播！
```

**三层防护**：
1. `seedBoundaryDust` 移除：外部信号不再将边界红石粉加入 BFS 队列
2. `phase2Propagation` 中 `maxInput` 不再包含 `faceInput`：外部信号无法影响红石粉传播
3. `edgeGrid` 保持纯内部信号：`faceInput` 永不写入 `edgeGrid`

**信号消失时序**：当内部信号源被移除后，下一个传播 tick 会重新计算 edgeGrid（清零后无信号源写入），faceOutput 变为 0，notifyBoundaryChange 检测到变化并通知世界。外部世界可能仍残留一 tick 的旧信号，但该信号无法通过 faceInput 重新注入 edgeGrid 传播，反馈回路被切断。

#### 信号变化通知（notifyBoundaryChange）

对比 `faceOutput` 与 `prevFaceOutput`，仅在变化时通知**所有关联方块**的邻居（大箱子通知两个半箱）：

```
notifyBoundaryChange(context, width, height):
  for 4 方向 dir:
    if faceOutput[dir] != prevFaceOutput[dir] → changed = true
    prevFaceOutput[dir] = faceOutput[dir]

  if changed:
    for pos in context.getAssociatedBlockPositions():  // 大箱子遍历两个半箱
      level.updateNeighborsAt(pos, state.getBlock())
```

#### 红石粉连接判定（RedStoneWireBlockMixin）

Minecraft 原版红石粉不会主动连接容器方块。通过 `RedStoneWireBlockMixin` 注入 `getConnectingSide` 方法，当邻居是容器方块时强制返回 `RedstoneSide.SIDE`，使外部红石粉能连接到容器读取信号。

#### 方向映射

复用 `CrossContainerTransfer` 的方向映射系统，自动处理容器朝向旋转：

```
输出方向：direction.getOpposite() → worldToGrid → 内部网格方向
  （BlockStateBaseMixin 中，getSignal(direction) 的 direction 是从调用者到容器，
   getOpposite() 翻转后得到从容器的哪个面输出）
输入方向：worldDir → worldToGrid → 内部网格方向
  （injectExternalInputs 中，worldDir 是从容器到邻居）
```

大箱子（CompoundContainer）左右半箱合并为无缝网格，6 个物理面自然映射为 4 个逻辑边界方向。

#### 跨容器传输

面信号模型天然支持相邻容器间的红石信号传输。以下详细说明跨容器信号传输的完整数据流。

##### 总览

```
┌──────────────────────────────────────────────────────────────────────┐
│                         容器 A                                       │
│                                                                      │
│  信号源（火把/红石块/红石粉等）                                        │
│    │ Phase 1-5 传播                                                  │
│    ▼                                                                 │
│  edgeGrid 边界边信号                                                  │
│    │ computeFaceOutput()                                              │
│    ▼                                                                 │
│  faceOutput[4]                                                       │
│    │ ① notifyBoundaryChange() → level.updateNeighborsAt(pos, block)  │
│    ▼                                                                 │
│  ┌─────────────────────────────────────────────────────────────────┐ │
│  │  外部世界                                                        │ │
│  │                                                                  │ │
│  │  红石线收到 neighborChanged 通知，重新计算信号                     │ │
│  │    │                                                             │ │
│  │    ▼ 查询 BlockState.getSignal(容器A_pos, direction)               │ │
│  │  BlockStateBaseMixin 拦截 → 返回 faceOutput[dir]                   │ │
│  │    │                                                             │ │
│  │    ▼ 红石线被充能，强度 = faceOutput 值                            │ │
│  └─────────────────────────────────────────────────────────────────┘ │
│                                                                      │
│  ┌─────────────────────────────────────────────────────────────────┐ │
│  │                         容器 B                                   │ │
│  │                                                                  │ │
│  │  ② injectExternalInputs() 读取外部信号                            │ │
│  │    │ 遍历容器四个水平方向:                                        │ │
│  │    │                                                             │ │
│  │    ├── level.getSignal(neighborPos, worldDir)                     │ │
│  │    │     ├── 邻居是红石线? → 返回线的信号强度                      │ │
│  │    │     └── 邻居是容器A? → Mixin拦截 → 返回 faceOutput            │ │
│  │    │                                                             │ │
│  │    ├── 额外直读：邻居容器A                                        │ │
│  │    │     ContainerRedstoneData neighborData =                     │ │
│  │    │         peekContainerDataByPos(level, neighborPos, KEY)     │ │
│  │    │     if (neighborData != null) {                              │ │
│  │    │         signal = max(signal,                                 │ │
│  │    │           neighborData.getBoundarySignal(                     │ │
│  │    │             worldToGrid(worldDir.getOpposite(),               │ │
│  │    │                        neighborFacing)))                     │ │
│  │    │     }                                                        │ │
│  │    │                                                             │ │
│  │    └── signal > 0?                                               │ │
│  │          worldToGrid(worldDir, facing) → faceInput[dir] = signal  │ │
│  │                                                                  │ │
│  │  ③ faceInput[dir] 被消费:                                        │ │
│  │    getEffectiveInput(slot, dir)                                   │ │
│  │      ├── 边界位置? → max(edgeGrid信号, faceInput[dir])            │ │
│  │      └── 非边界   → edgeGrid信号                                  │ │
│  │                                                                  │ │
│  │    被以下组件使用:                                                │ │
│  │    ├── 火把: 检测输入侧是否被充能 → 决定亮/灭                     │ │
│  │    ├── 中继器: 检测输入侧信号 → 延迟计数                          │ │
│  │    └── 比较器: 检测输入侧信号 → 比较/减法模式                     │ │
│  └─────────────────────────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────────────────────────┘
```

##### 方向映射（CrossContainerTransfer.worldToGrid）

容器方块的世界方向 (NORTH/SOUTH/EAST/WEST) 通过 `worldToGrid(worldDir, blockFacing)` 映射为容器网格方向 (UP/DOWN/LEFT/RIGHT)：

```java
// 根据容器方块 FACING 旋转世界方向，映射到网格方向
// 容器朝 NORTH: NORTH→DOWN, SOUTH→UP, WEST→RIGHT, EAST→LEFT
// 容器朝 EAST:  NORTH→RIGHT, SOUTH→LEFT, WEST→DOWN, EAST→UP
// 以此类推（逆时针旋转 FACING 的 ordinal 次）
```

**关键细节**：Mixin 中调用 `worldToGrid(direction.getOpposite(), facing)`，用了 `getOpposite()`，因为 `getSignal(pos, direction)` 的 `direction` 是查询者所在的方向，需要反转才能得到信号从容器哪个面输出。同样，`injectExternalInputs` 中直读邻居容器时使用 `worldToGrid(worldDir.getOpposite(), neighborFacing)`，翻转方向以从邻居容器视角读取对应面。

##### 输出路径（容器 A → 世界）

```
edgeGrid 边界边信号
  → computeFaceOutput() → 扫描边界边，取每面最大值
  → faceOutput[UP/DOWN/LEFT/RIGHT]
  → notifyBoundaryChange() → 比较 faceOutput vs prevFaceOutput
    → changed → level.updateNeighborsAt(pos, block)
  → 世界红石线收到 neighborChanged 通知
  → 红石线调用 BlockState.getSignal(容器pos, direction)
  → BlockStateBaseMixin.onGetSignal() 拦截
    → 查 CONTAINER_DATA（ContainerEntry.redstone）→ ContainerRedstoneData
    → worldToGrid(direction.getOpposite(), facing) → gridDir
    → 返回 faceOutput[gridDir]
  → 红石线被充能，强度 = faceOutput 值
```

##### 输入路径（世界 → 容器 B）

```
injectExternalInputs() —— 每传播周期调用
  → 获取容器所有关联方块位置（大箱子遍历两个半箱）
  → 对每个位置，遍历 4 个水平方向:
    → level.getSignal(neighborPos, worldDir)  // 原版路径
    → 额外检查邻居是否为容器:
      → peekContainerDataByPos(level, neighborPos, KEY)  // 直接读邻居容器数据
      → neighborData.getBoundarySignal(dir)  // 绕过原版 0-15 截断
    → worldToGrid(worldDir, facing) → faceInput[dir] = signal
```

##### 直连场景（两容器紧贴）

```
  ┌─────────┐          ┌─────────┐
  │ 容器 A   │          │ 容器 B   │
  │ 火把 ON  │  faceOut │         │
  │         │  →→→→→→→ │         │
  │ 输出→───┼──────────┼───→输入  │
  │  faceOut│   红石线  │ faceIn  │
  │  [UP]=15│  =15     │  [DOWN] │
  │         │          │  =15    │
  └─────────┘          └─────────┘
       │                    │
       │ ① notifyBoundary   │ ② injectExternal
       │    updateNeighbors │    level.getSignal
       │                    │    + getBoundarySignal
       ▼                    ▼
   红石线收到通知         faceInput[DOWN]=15
   查询容器A getSignal     边界火把读到输入
   返回 faceOutput[UP]=15   → 火把灭
```

两个容器之间不一定需要红石线——`injectExternalInputs` 中会直接读取邻居容器的 `getBoundarySignal()`，所以面对面贴着的两个容器也能直接传输信号。

##### 时序说明

| 操作 | 频率 | 说明 |
|------|------|------|
| 内部传播 (6 phase) | 每 tick | `calculate()` 触发 |
| `computeFaceOutput` | 每 tick | `calculate()` 末尾 |
| `notifyBoundaryChange` | 每 tick | `calculate()` 末尾 |
| `injectExternalInputs` | 每 tick | `calculate()` 开头 |
| Mixin `getSignal` 拦截 | 每次世界查询时 | `BlockStateBaseMixin` |

##### 跨容器直读机制（超限信号传输）

原版 `level.getSignal()` 读取方块信号时受限于 0-15 强度上限，导致相邻容器间无法传输超过 15 的信号（如堆叠 4 火把输出的 16 强度信号会被截断为 15）。

**解决方案**：`injectExternalInputs` 检测邻居方块是否为容器，若是则直接读取其 `ContainerRedstoneData.faceOutput`，绕过原版 `BlockState` 的 0-15 截断：

```
injectExternalInputs(context):
  对每个关联方块位置：
    遍历 4 个世界方向：
      neighborPos = pos.relative(worldDir)
      neighborState = level.getBlockState(neighborPos)

      if neighborState 是容器方块：
        neighborData = ContainerLivingItemHandler.peekContainerDataByPos(level, neighborPos, KEY)
        if neighborData != null：
          neighborFacing = CrossContainerTransfer.getBlockFacing(neighborState)
          neighborGridDir = CrossContainerTransfer.worldToGrid(worldDir.getOpposite(), neighborFacing)
          if neighborGridDir 有效：
            signal = max(signal, neighborData.getBoundarySignal(neighborInternalDir))
      else：
        signal = level.getSignal(neighborPos, worldDir)  // 原版路径（0-15）

      faceInput[internalDir] = max(faceInput[internalDir], signal)
```

**关键**：`worldDir.getOpposite()` 翻转方向——从容器的视角看向邻居，翻转为从邻居的视角看向容器，从而正确读取邻居对面那个面的 `faceOutput`。

**效果**：堆叠 4 活红石火把（信号上限 16）放在容器 A 边界 → `faceOutput[RIGHT] = 16` → 相邻容器 B 直读 → `faceInput[LEFT] = 16` → 容器 B 内部红石粉获得 16 强度信号，超限传输成功。

##### 相邻容器边界反馈环（v12 已修复）

**v12 之前**：相邻容器边界的红石粉会形成衰减反馈环：
```
容器 A 边界红石粉（信号 15） → faceOutput[RIGHT] = 14（衰减 -1）
  → 容器 B 直读 faceOutput → faceInput[LEFT] = 14
  → 容器 B 边界红石粉获得 14 强度 → faceOutput[LEFT] = 13（衰减 -1）
  → 容器 A 直读 faceOutput → faceInput[RIGHT] = 13
  → 容器 A 边界红石粉获得 13 强度 → faceOutput[RIGHT] = 12
  → ... 循环衰减
```

**v12 修复**：由于 `faceInput` 不再参与红石粉 BFS 传播（`phase2Propagation` 的 `maxInput` 不含 `faceInput`，`seedBoundaryDust` 已移除），相邻容器边界的红石粉**不会**从对方容器的 `faceOutput` 获取信号并重新传播。反馈环已被彻底切断。

容器间的信号传输仍然正常工作——信号源（火把/中继器/红石块等）在 Phase 1 直接写边，红石粉在 Phase 2 传播，最终通过 `faceOutput` 输出到相邻容器。相邻容器的组件通过 `getEffectiveInput()` 读取外部信号，但外部信号不会重新驱动红石粉传播。

### 3.3 邻居计算

```java
// ContainerRedstoneData.resolveSlot(slot, dir, size, width)
// 返回指定方向的邻居槽位索引，越界返回 -1
// 注意：resolveSlot 仅用于判断"邻居是否存在"和"邻居类型"，
// 信号值本身通过 EdgeGrid 的每槽出边获取（inputAt 读邻居出边），无需通过邻居索引

private static int resolveSlot(int slot, int dir, int size, int width) {
    int col = slot % width;
    int row = slot / width;
    switch (dir) {
        case E_UP:    row--; break;
        case E_DOWN:  row++; break;
        case E_LEFT:  col--; break;
        case E_RIGHT: col++; break;
    }
    if (col < 0 || col >= width || row < 0) return -1;
    int result = row * width + col;
    return result < size ? result : -1;
}
```

### 3.4 信号传播示例

```
9×4 容器中的信号传播（假设所有红石粉堆叠数为 1）：

初始状态：
  [火把] [粉A] [粉B] [粉C] [  ] [  ] [  ] [  ] [  ]
  [  ]   [  ]  [  ]  [  ]  [  ] [  ] [  ] [  ] [  ]

Phase 1：火把写自己的 RIGHT 出边 = 15
          粉A 经 inputAt(LEFT) 从火把出边读到 15
          粉A 入队

Phase 2 BFS：
  粉A：自身强度 = max(非粉入边 15, 粉入边 - 1) = 15   // 火把是非粉邻居，不减 1
       output = min(15, 15) = 15
       写 4 边 = 15，粉B 经 inputAt(LEFT) 读到 15
       粉B 入队
  粉B：自身强度 = 粉A 的边 15 - 1 = 14              // 粉→粉才减 1
       output = 14
       写 4 边 = 14，粉C 经 inputAt(LEFT) 读到 14
       粉C 入队
  粉C：自身强度 = 14 - 1 = 13
       output = 13
       写 4 边 = 13
       邻居为空，不继续

最终结果（每格自身强度 / 出边，两者恒等）：
  [火把] [粉A] [粉B] [粉C] [  ] [  ] [  ] [  ] [  ]
   15     15    14    13    0    0    0    0    0
  （中继器 / 比较器 / 灯 / 导电方块读到的是这条边值，强度 1 的粉对外仍为 1；
    容器边界另有「到达值」转换，见 §3.2.1）
```

**关键**：信号值存储在出边上，粉A 经 `inputAt(LEFT)` 直接读火把的出边拿到 15，不需要通过邻居槽位索引再查一次数组。

### 3.5 连接状态计算（computeDustConnections）

`computeDustConnections` 在 Phase 4 中为每个活红石粉计算 4 方向的连接状态，结果写入 `LivingRedstoneData.connections` 位掩码，供 `LivingRedstoneDecorator` 绘制连接纹理。

**设计原则**：参照原版 `RedStoneWireBlock.shouldConnectTo` 方法，对中继器/比较器进行方向感知连接判断。

**连接规则**：

| 邻居类型 | 连接条件 |
|---------|---------|
| 活红石粉、活红石灯、活红石火把、活按钮、活拉杆、活红石块、活侦测器 | 无条件连接 |
| 活中继器、活比较器 | 仅当红石粉方向与中继器/比较器的输出方向或输入方向（反方向）一致时连接 |

**方向感知逻辑**（参照原版 `shouldConnectTo`）：
```java
// 中继器/比较器：仅轴线方向连接
if (repeaterSlots.contains(neighbor) || comparatorSlots.contains(neighbor)) {
    Pos2D facing = /* 获取中继器/比较器的方向 */;
    Pos2D d = DIR_POS[dir];  // 红石粉 → 邻居的方向
    if (d.equals(facing) || d.equals(facing.opposite())) {
        conn |= (1 << dir);  // 方向匹配才连接
    }
}
```

**示例**：中继器指向右（输出方向 = RIGHT），红石粉在其左侧。红石粉 → 中继器的方向 = RIGHT，与中继器的输出方向匹配 → 连接。红石粉在其上方 → 方向 = UP，与 RIGHT 不匹配 → 不连接。

**DIR_POS 映射**：`dir` 0=上→UP, 1=下→DOWN, 2=左→LEFT, 3=右→RIGHT。

**自动补全连接**（参照原版 `getConnectionState`）：

计算完实际连接后，应用自动补全规则：如果某一整条轴完全没有连接，就把那条轴的两端都补上。`conn == 0`（点状）时跳过补全。

```java
if (conn != 0) {
    boolean hasUp = (conn & 1) != 0, hasDown = (conn & 2) != 0;
    boolean hasLeft = (conn & 4) != 0, hasRight = (conn & 8) != 0;

    boolean noVertical = !hasUp && !hasDown;    // 上下轴无连接
    boolean noHorizontal = !hasLeft && !hasRight; // 左右轴无连接

    if (!hasLeft && noVertical)  conn |= 4;   // 无上下 → 补左右
    if (!hasRight && noVertical) conn |= 8;
    if (!hasUp && noHorizontal)  conn |= 1;   // 无左右 → 补上下
    if (!hasDown && noHorizontal) conn |= 2;
}
```

**自动补全示例**：

| 实际连接 | 补全后 | 形状 |
|---------|--------|------|
| UP（仅上方有火把） | UP + DOWN | 直线 |
| LEFT（仅左边有红石粉） | LEFT + RIGHT | 直线 |
| UP + LEFT（拐角） | UP + LEFT | 拐角（不变） |
| UP + RIGHT + LEFT（T形） | UP + RIGHT + LEFT | T形（不变） |
| 无连接 | 无连接 | 点（不补全） |

---

## 4. 活红石火把

### 4.1 双重身份

活红石火把同时是**信号源**和**反相器**：

| 角色 | 行为 |
|------|------|
| 信号源 | 点亮时输出 `count × 15` 强度信号，向所有方向传播 |
| 反相器 | 输入端有信号 → 熄灭（不输出）；输入端无信号 → 点亮（输出） |

输入端 = 朝向的**反方向**，通过 `Pos2D.opposite()` 计算：

```java
// Pos2D.opposite() — 框架原语
public Pos2D opposite() {
    if (this == UP)    return DOWN;
    if (this == DOWN)  return UP;
    if (this == LEFT)  return RIGHT;
    if (this == RIGHT) return LEFT;
    return this.negate();
}
```

调用方式：`data.direction().opposite()`，不再需要各 Function 类中重复定义的 `getInputDirection()`。

### 4.2 朝向配置

火把朝向通过 `HasDirection` 接口实现，由 WASD 按键配置：

```
拿起活红石火把悬浮在活按钮上 → 按 W/A/S/D → 切换朝向

W → 朝上（默认）
S → 朝下
A → 朝左
D → 朝右
```

```java
// 不再需要！已由 Pos2D.opposite() 替代
// LivingRedstoneTorchFunction 中：
//   inputDir = data.direction().opposite()
```

### 4.3 反相器逻辑

```
Phase 4 中火把状态更新：

for each torch slot:
    inputDir = edgeIndex(data.direction().opposite())
    hasInputSignal = edgeGrid.get(slot, inputDir) > 0  // 读输入边

    newLit = !hasInputSignal  // 反相：有输入 → 熄灭，无输入 → 点亮

    if isLit != newLit:
        setTorchData(stack, data.withLit(newLit))
        syncSlotToClients(slot, stack)
```

### 4.4 火把独立存在

当容器中只有活红石火把（没有活红石粉）时，红石层的**单点驱动**（`LivingRedstoneFunction`，自维持）
仍会跑 `ContainerRedstoneData.calculate()` —— 它的判据是「**容器里有没有红石元件**」，不要求活红石粉在场。
此时火把不需要红石粉中介，直接代表信号源的存在——点亮状态表示"有信号在输出"，
但因为没有红石粉作为传输介质，信号不会在容器中传播。

---

## 5. 活中继器

### 5.1 功能概述

活中继器是**延迟 + 单向 + 信号刷新**的组合器件，与原版中继器行为一致，但输出信号强度与其堆叠数相关。

### 5.2 核心逻辑

活中继器的处理分布在 Phase 0、Phase 1 和 Phase 3 中：

```
Phase 0（倒计时）：
  1. locked → 跳过
  2. delayTimer > 0（等待开启）→ delayTimer--
  3. delayTimer < 0（等待关闭）→ delayTimer++，归零时关闭

Phase 1（作为信号源输出）：
  1. powered && delayTimer == 0 → 向输出方向边写入信号
  2. 输出值 = getSignalCap(count)（自己的堆叠数满信号）
  3. 若输出方向邻居是红石粉 → 邻居入队

Phase 3（重新检测输入）：
  1. locked → 跳过
  2. hasInput && !powered → powered = true, delayTimer = delay × TICKS_PER_REPEATER_STEP（档位 1-4，每档 2 game tick）
  3. hasInput && powered && delayTimer < 0 → delayTimer = 0（输入恢复，取消关闭）
  4. !hasInput && powered && delayTimer == 0 → delayTimer = -delay × TICKS_PER_REPEATER_STEP（安排关闭）
```

**关键变化**：中继器不再参与 Phase 2 BFS 传播。它在 Phase 1 作为信号源直接向输出边写入信号，红石粉在 Phase 2 通过 BFS 传播该信号。这简化了中继器的处理逻辑，使其与火把、按钮、拉杆等信号源行为一致。

### 5.3 延迟档位

| 档位 | delay | 实际延迟（game tick） | 说明 |
|------|-------|---------------------|------|
| 1 | 1 | 2 | 最小延迟，与原版一致 |
| 2 | 2 | 4 | 中等延迟 |
| 3 | 3 | 6 | 较大延迟 |
| 4 | 4 | 8 | 最大延迟，与原版一致 |

右键循环切换：1 → 2 → 3 → 4 → 1

### 5.4 信号刷新

中继器**不透明传输**输入信号，而是：
- 延迟到期后，输出**自己堆叠数对应的最大信号**（`getSignalCap(count)`）
- 这是"信号刷新"——无论输入信号多弱，输出都是满信号

```
输入信号 5 → [中继器(1堆叠)] → 输出信号 15（刷新）
输入信号 5 → [中继器(4堆叠)] → 输出信号 16（刷新）
```

### 5.5 中继器锁定机制

活中继器支持原版的中继器锁定机制。当一个中继器的侧面（垂直于输出方向的两个方向）有另一个处于**已输出**状态（`powered && delayTimer == 0`）的中继器时，该中继器会被锁定。

```
         [中继器B]  ← 已输出状态
              │
              │ 侧面锁定
              ↓
[输入] → [中继器A] → [输出]  ← 被锁定，状态冻结
```

**锁定行为**：
- 被锁定的中继器，其 `powered` 和 `delayTimer` 状态被冻结，不再随输入变化
- Phase 0（倒计时）和 Phase 3（状态转移）均跳过被锁定的中继器
- Phase 1（输出）不受影响，被锁定的中继器继续输出其冻结时的状态

**用途**：锁存器/存储器——用两个中继器即可实现 1-bit 存储单元，是时序电路的基础。

```
中继器锁定检测逻辑（checkRepeaterLocked）：
  1. 获取中继器的输出方向 D
  2. 确定两个垂直方向（UP/DOWN 的垂直方向 = LEFT/RIGHT，反之亦然）
  3. 检查每个垂直方向的邻居槽位是否为中继器
  4. 若邻居中继器 powered && delayTimer == 0 → 返回 true（锁定）
```

---

## 6. 活比较器

### 6.1 功能概述

活比较器有两种模式（右键切换），与原版比较器一致：

```
        后(A)
         ↑
    ┌────┼────┐
侧  │   比较器 │ 侧
(B) │    →    │ (B)
    └─────────┘
         ↓
       输出
```

### 6.2 比较模式（默认）

```
A ≥ B → 输出 A
A < B → 输出 0
```

**用途**：检测后方信号是否 ≥ 侧边信号。如检测后方箱子是否已满（信号达到阈值），侧边放参考信号。

### 6.3 减法模式

```
输出 A - B（最少为 0）
```

**用途**：计算两个信号的差值。

### 6.4 物品检测

活比较器可读取后方/侧边物品的信号值。当对应方向的边网格信号为 0 时，回退到读取物品：

- **非活物品** → 按堆叠充满度比例计算：
  ```
  信号 = round( (堆叠数 / 最大堆叠数) × 比较器信号上限 )，至少为 1
  ```
  其中 `比较器信号上限 = getSignalCap(比较器自身堆叠数)`，通过 `readComparatorOutput(stack, maxSignal)` 传入。
- **活物品** → 通过 `LivingItemFunction.getComparatorOutput(ItemStack)` 自定义输出，上限为比较器信号上限
  - 默认返回 0（不检测）
  - 可覆盖实现自定义检测（如熔炉进度、TNT 引信时间）

回退读物品的输出上限统一受 `getSignalCap(count)` 约束；边网格路径不截断（见 §6.5）。

### 6.5 信号输出

活比较器的处理分布在 Phase 1 和 Phase 4 中（v15 起出边写值从 Phase 3 的 `!=` 兜底移入 Phase 4）：

```
Phase 1（作为信号源输出，仅抬高）：
  output = computeComparatorOutput()
  if output > 0 → 向输出方向出边写入 output（仅当更高时，guard: output > 当前）
  if 输出方向邻居是红石粉 → 邻居入队

Phase 4（充能导电活物品，抬/压都处理；在 Phase 3 之前执行）：
  output = computeComparatorOutput()
  outDir = edgeIndex(data.direction())
  edgeGrid.set(slot, outDir, output)        // 直接同步本槽出边（可抬可压）
  if output > 0 → powerConductiveNeighbor 灌下游导体/粉
    // v18：powerConductiveNeighbor 对红石粉不再设全部 4 条边，
    // 改为只设输入边（oppositeDir(dir)）然后入队让 phase2 算出边。
    // 衰减只在红石粉之间发生，源→粉边界不衰减。
    // 参见 §4 充能规则。

Phase 3（重新检测输入，Phase 2 粉尘传播后）：
  output = computeComparatorOutput()
  if output != data.output() → 写回组件（tooltip 显示同源）
  // 只更新组件里的输出强度，不再写边（出边写值见 Phase 4）
```

> **为什么出边必须在 Phase 4 同步（而非仅 Phase 1 抬高）**：若只在 Phase 1 用 `>` 抬高，比较器关闭（output=0）时出边不会归零，下游粉下一 tick 仍读到高 `maxInput` 而卡死。Phase 4 的 `set(slot, outDir, output)` 既抬高也压低，关闭时出边归零，下游粉经 `maxInput` 自然衰减。旧模型的 Phase 3 `!=` 兜底做同样的事，但在共享边模型下会误压下游粉的 -1 衰减信号，故 v15 改为 Phase 4 直接 set 本槽出边后删除。

**computeComparatorOutput() 逻辑**：
```java
int inputDir = edgeIndex(data.direction().opposite());  // 后方输入边
int signalA = edgeGrid.get(slot, inputDir);              // 后方信号

// 边网格无信号时，回退到读取后方物品
if (signalA == 0) {
    signalA = LivingComparatorFunction.readComparatorOutput(backStack, signalCap);
}

int[] sideDirs = perpendicularEdges(inputDir);           // 侧边（垂直于后方）
int signalB = max(edgeGrid.get(slot, sideDirs[0]),
                  edgeGrid.get(slot, sideDirs[1]));      // 侧边最大信号

// 侧边网格无信号时，回退到读取侧边物品
for (int sideDir : sideDirs) {
    if (edgeGrid.get(slot, sideDir) == 0) {
        signalB = max(signalB, readComparatorOutput(sideStack, signalCap));
    }
}

// 比较模式：A >= B → A，否则 0
// 减法模式：A - B（最少 0）
int output = subtractMode ? max(0, A - B) : (A >= B ? A : 0);
```

> **口径（2026-11-28 显式化）：比较器输出不按自身 cap 截断**
> `signalA` / `signalB` 直接读上游出边，**不截到 `getSignalCap(自身堆叠数)`**；自身 cap 只约束
> 「边网格无信号 → 回退读物品」那条 `readComparatorOutput` 路径。这与原版一致（`ComparatorBlock`
> 比较模式输出就是 `A`，原版 `A` 天然 ≤ 15，所以看不出差别）。本模组上游出边可超过自身 cap
> （`[红石块×4] → [粉×4] → [比较器×1]`：16 → 16 → 输出 16，而比较器自身 cap 15），
> 此时 tooltip 同时显示「输出信号: 16」与「最大信号: 15」——「最大信号」是自身 cap，比较器只是
> **原样转发上游**，不是缺陷。若改成截到自身 cap，背接超堆叠源时输出会从 16 降到 15；
> 当前选择保持原版语义（不截断）。

与中继器一样，比较器在 Phase 1 作为信号源直接写边，不参与 Phase 2 BFS 传播。但 Phase 4 会重新计算并写回边网格（Phase 3 只把输出强度写回组件），确保依赖 Phase 2 粉尘传播的信号（如后方是红石粉）能正确反映到输出。

> **设计变更（v16）：比较器/中继器链改为「迭代到稳定」**
> 现象：活比较器首尾相连时，链只能亮若干级、再往后一级彻底无信号（"第 4 个就死"）。
> 根因：元件输出依赖上游元件出边，但 `powerConductiveNeighbor` 对元件位直接 return（不把下游元件入队），链式传播只能靠 Phase 4 内 `for (slot : comparatorSlots/repeaterSlots)` 单遍遍历顺序推进；而这两组槽位是 `HashSet`（哈希桶序，与几何方向无关），于是链的推进长度 = 桶序碰巧与几何吻合的长度，且 `reset()` 每 tick 清零使断链永不自愈。
> 修复：Phase 4 的元件计算外包一层 `for (iter = 0; iter < size+2; iter++)` 迭代到稳定——每遍对中继器/比较器算 `output` 并与上一 tick 的 `edgeGrid.get` 比较，仅变化才 `set` 并置 `changed`、变化则 `powerConductiveNeighbor` 把下游入队；无变化即 `break`。稳态无依赖变化时一轮即停（零额外开销），链式依赖逐轮收敛自愈。中继器 `output` 取 `data.outputSignal(getSignalCap(count))`（有输入且延迟走完才输出上限，否则 0），不再依赖调用点 `delayTimer<=0` 检查。回归测试：`ContainerRedstoneDataTest.bugA_comparatorChain_forward_allLit` / `bugA_comparatorChain_reverse_allLit`（≥4 级双向链全亮）。

---

## 7. 堆叠数与信号强度

### 7.1 设计原则

活红石系统中，信号强度公式为 **`n == 1 ? 15 : n²`**，与原版红石不同：

- 原版红石：信号强度固定 0-15，与放置数量无关
- 活红石：1 堆叠保持原版 15 信号，高堆叠按平方增长

### 7.2 信号上限表

| 堆叠数 | 1 | 2 | 3 | 4 | 5 | 8 | 16 | 32 | 64 |
|--------|---|---|---|---|---|---|----|----|-----|-----|
| 信号上限 | 15 | 4 | 9 | 16 | 25 | 64 | 256 | 1024 | 4096 |

> 表值是「元件**自己当源**」的写边上限（火把 / 中继器 / 红石块 / 粉）。比较器不在内 —— 它原样转发上游出边，
> 输出可超过自身 cap（见 §6.5）；tooltip 的「最大信号」即本表值。

### 7.3 信号源

```
信号源强度 = getSignalCap(堆叠数)

1 个火把  → 信号 15
2 个火把  → 信号 4
4 个火把  → 信号 16
8 个火把  → 信号 64
64 个火把 → 信号 4096
```

### 7.4 传播上限

```
粉自身强度 = max(非粉邻居出边 max, 粉邻居出边 max - 1)
出边       = min(粉自身强度, getSignalCap(自身堆叠数))

减 1 只发生在「粉 → 粉」这一跳（对齐原版 calculateTargetStrength）；
非粉邻居（火把 / 中继器 / 比较器 / 红石块 / 侦测器 / 导电方块 / 铜块）不减 1。
```

- 堆叠 1 的红石粉最多传递 15 强度信号 → 与原版一致
- 堆叠 4 的红石粉最多传递 16 强度信号
- tooltip 显示 = 粉自身强度（同样受 cap 约束），与出边一致；只有粉→粉才少 1

### 7.5 传播距离

```
堆叠 1 的红石粉串，最大传播距离 = 15 格（与原版一致）
堆叠 4 的红石粉串，最大传播距离 = 16 格
堆叠 64 的红石粉串，最大传播距离 = 4096 格
```

---

## 8. 与框架的集成

### 8.1 HasContainerData 接口 —— 红石层只有一个实现者

活红石系统通过 `HasContainerData` 接口融入容器级数据计算流程，但**全层只有 `LivingRedstoneFunction`
一个类实现它**（2026-10-08 收归）—— 它是红石层的**唯一驱动点**，且**自维持**：

```java
public class LivingRedstoneFunction implements LivingItemFunction, HasContainerData {

    @Override
    public boolean shouldTickWithoutOwnItems(ContainerContext ctx) {
        return true;   // 容器里没有活红石粉也要跑（否则「只有活按钮」的容器无人驱动）
    }

    @Override
    public int getPriority() {
        return 2;      // 流体 0 → 水车 1 → 红石 2 → 电力 3（电力依赖本层已算完）
    }

    @Override
    public void tickContainerData(List<SlotEntry> entries, ContainerContext ctx, TickContext tick) {
        // 廉价守卫：容器既无红石元件、也无历史账本 ⇒ 与红石无关，零开销跳过
        if (ctx.peekContainerData(ContainerDataKeys.REDSTONE) == null
                && !ContainerRedstoneData.hasRedstoneElements(tick)) {
            return;
        }
        tick.getOrCreateRedstoneData(ctx).calculate(ctx, tick);
    }
}
```

> ⚠️ **收归前**（2026-10-08 之前）：9 个红石元件 + 活 TNT **各自实现本接口、各写一段相同的
> `calculate()` 调用**，靠 `processedThisTick` 幂等短路兜底。收归后那 9 处全部删除。
> 决策与代价见 [redstone-driver-consolidation-plan.md](../archive/redstone-driver-consolidation-plan.md) §5。

**`processedThisTick` 保留**（不再是正确性依赖，退化为防御性幂等）：
`ContainerRedstoneData` 实例由容器级持久 store 跨 tick 保存，
`SimpleContainerContext.setTickContext()` 每 tick 开始时调用 `resetProcessedFlag()` 重置。

**数据获取链路**：
```
tick.getOrCreateRedstoneData(ctx)          // TickContext
  → context.getOrCreateContainerData(ContainerDataKeys.REDSTONE)
    → 容器持久 store 里的 ContainerRedstoneData 实例（跨 tick 保持 edgeGrid）
```

### 8.2 容器级数据计算流程

```
ContainerLivingItemHandler.processContext()   阶段 4
  │
  ├─ 收集 HasContainerData 实现者（全库仅 4 个）
  ├─ 按优先级排序
  │   ├─ 0: LivingFluidFunction        — 流体 BFS（自维持）
  │   ├─ 1: LivingWaterWheelFunction   — 应力计算
  │   ├─ 2: LivingRedstoneFunction     — 红石信号传播（自维持，唯一驱动点）
  │   └─ 3: LivingWaxedCopperFunction  — 电力记账（依赖红石已算完）
  │
  └─ 依次调用 tickContainerData()
```

> ⚠️ **2026-10-08 前**：优先级 2 上并列 9 个红石元件（红石粉 / 火把 / 中继器 / 比较器 / 按钮 /
> 拉杆 / 灯 / 红石块 / 涂蜡铜块），另有活 TNT 占优先级 1。收归后只剩 `LivingRedstoneFunction` 一个。

### 8.3 HasDirection 接口（火把/中继器/比较器）

火把的 WASD 朝向配置通过 `HasDirection` 接口自动集成到输入处理和网络处理中，无需修改 `LivingItemInputHandler` 或 `ServerPacketHandler`。

### 8.4 僵尸数据清理（v12 修复 → 2026-10-08 职责转移）

**背景**：当容器内所有红石物品被移除后，`ContainerRedstoneData` 缓存中的 `faceOutput` 可能残留旧信号值，
导致外部世界持续读取到已经不存在的红石信号（`BlockStateBaseMixin` 注入的 `getSignal` 会返回它）。

**归零机制**：`calculate()` 中 `hasAny=false` 分支执行
`edgeGrid.zero()` → `computeFaceOutput`（全 0）→ `notifyBoundaryChange`（通知邻居信号消失）。

**职责归属变更（2026-10-08）**：原先由 `ContainerLivingItemHandler.zeroResidualRedstone`
（更早是 `handleEmptyContainer`）在容器级数据之前**兜底**跑一次 `calculate()` —— 但自 1b-2b
起 `grouped` 恒非空，那个兜底的守卫条件恒真、方法体永不执行。收归单点后两个方法均已删除：
`LivingRedstoneFunction` 自维持 ⇒ 恒在分组里 ⇒ **只要账本存在（`REDSTONE` 数据未删）它就必跑**，
归零自然发生。

**流程**：
```
容器内所有红石物品被移除
  → 账本仍在（REDSTONE 数据未删）⇒ 驱动守卫放行
  → LivingRedstoneFunction.tickContainerData() 跑 calculate
  → hasAny=false ⇒ edgeGrid.zero() → faceOutput = 0 → notifyBoundaryChange
  → 世界邻居收到更新，重新读取信号 → 0 ✓
```

### 8.5 稳态跳过优化（已移除，v19.1）

**结论**：该优化已在 v19.1 **整体移除**，`SteadyState` 类删除，`calculate()` 恢复逐 tick 全量六阶段传播。

**移除原因（游戏内实测：火把反相环振荡全部静止）**——三闸门模型有一个结构性漏洞：
它假设「传播是输入（rev / externalSig / 定时器）的纯函数」，但**火把的 lit 是内部状态**：

1. 火把在 phase5 翻转 lit（`syncSlotToClients` bump rev）→ 实算出口 `withRecord`
   重采样 rev，**把这次翻转吸收进稳态快照**；
2. 翻转的**后果**（新 lit 驱动的输出写入 edgeGrid、传播到下游、引发下一轮翻转）
   要到**下一拍** phase1/phase2 才发生——而下一拍开头采样 rev 与快照相等、
   外部签名相等、火把环无中继器/按钮（hadActiveTimers=false）→ 三闸全过 → **跳过**；
3. 跳过拍吞掉了后果的生效 tick，此后电路再无任何 rev/sig/timer 变化 →
   跳过**自我维持**，振荡永久冻结。

这不是火把特有的问题：任何「内部状态 + 状态驱动的输出」类元件（未来的活塞、
时钟等）都会踩同一类坑。要修对判据，就必须为每一类状态演化来源加闸门——
在红石这种逐 tick 高敏感场景里，等价于重新实现一个「这拍会不会变」的预测器，
脆弱且不断新增漏报面。

**性能复盘**：该优化省下的是稳态电路的全量 BFS——在槽位位图优化后，满载 54 格
传播仅约 4.9μs，稳态更低；20Hz × 多容器的常驻开销在微秒量级，可忽略。
用微秒级收益赌每一类状态元件的正确性，不值。历史上该优化还先后踩过
rev-bump 差一拍、修订计数停滞（原版直写绕过 bump，需内容签名兜底）、
跳过拍 prevEdgeGrid 不同步压碎电力层周期估计三个坑——修复成本已超过收益。

**回归守卫**：`ContainerRedstoneDataTest.torchNotRing_oscillates`——
火把 + 红石粉环（1 个反相器 + 环路延迟）跑 12 tick，断言 lit 两种状态都出现
（振荡未冻结）。原两个稳态跳过用例随优化一并删除。

---

## 9. 实施状态

### 已完成（P0-P2）

| 物品 | 功能 | 实现 |
|------|------|------|
| 活红石粉 | 信号传播介质，读4边max → 衰减1 → 写4边，getSignalCap 上限 | `LivingRedstoneFunction` |
| 活红石火把 | 信号源 + 反相器 + 四方向朝向 + 3边输出排除输入边 | `LivingRedstoneTorchFunction` |
| 活按钮 | 右键长按持续输出信号，4边写边 | `LivingButtonFunction` + `ButtonPressHandler` |
| 活拉杆 | 右键切换开关状态，4边写边 | `LivingLeverFunction` + `LeverToggleHandler` |
| 活红石灯 | 信号消费者，anyOfSlot 亮/灭可视化 | `LivingRedstoneLampFunction` |
| 活中继器 | 延迟 + 单向 + 信号刷新 + Phase1 写方向边 | `LivingRepeaterFunction` + `RepeaterCycleHandler` |
| 活比较器 | 比较/减法 + 物品检测 + 边网格回退读取 + Phase1/Phase3 写方向边 | `LivingComparatorFunction` + `ComparatorToggleHandler` |
| 边信号模型 | EdgeGrid 每槽自有出边（v15）+ 边界出边即面边界 + 六阶段 BFS + 面信号模型 + 僵尸数据清理 | `ContainerRedstoneData` |
| Phase 方法提取 | 6 个 phase 及辅助方法提取到 `RedstonePropagation`，`calculate()` 编排调用（v17） | `RedstonePropagation` |
| 活侦测器 | 正面相邻槽语义快照（registry ID / count / 活化身份 + 功能公开状态）+ Phase 5 后统一采样 + 原版忙碌窗口丢弃 + 2gt×2 单边脉冲 + 运行态随槽位生命周期 | `LivingObserverFunction` / `ObservableStackState` / `ContainerRedstoneData.ObserverRuntime` |

### 计划中（P3）

| 优先级 | 物品 | 功能 |
|--------|------|------|
| P3 | 活活塞 | 推/拉相邻物品 |
| P3 | 活门 | 开/关可视化 |

### 未来扩展

- **活潜影箱集成**：信号穿透活潜影箱边界，实现层次化芯片设计
- **活铜块联动**：红石信号与电力系统电磁感应耦合

---

## 10. 图标渲染

### 10.1 活红石粉图标

活红石粉在物品栏中的图标由 `LivingRedstoneDecorator`（`IItemDecorator` 实现）负责渲染，由 `LivingIconRegistry` 声明式注册。

**渲染层次**：

```
┌─────────────────────────────────────────────┐
│  Layer 0: 基底模型（item/generated）         │
│  texture: living_item:item/redstone_dust_dot │
│  → 灰度中心点纹理（无颜色）                    │
├─────────────────────────────────────────────┤
│  Layer 1: LivingRedstoneDecorator            │
│  → 动态着色中心点 + 四方向连接线              │
│  → 使用 guiGraphics.setColor() 着色           │
└─────────────────────────────────────────────┘
```

**纹理文件**：

| 纹理 | 路径 | 说明 |
|------|------|------|
| `minecraft:block/redstone_dust_dot` | **原版**（2026-09-22 起） | 中心点，灰度图；装饰器 `setColor` 染色。⚠️ 原先随包的 `textures/item/redstone_dust_dot.png` **已删**（去原版化），装饰器 `DOT_TEXTURE` 改指原版 |
| `redstone_dust_line0.png` | `textures/item/` | 连接线，灰度图（无颜色），通过旋转覆盖四方向；**保留**（去底色优化版，md5 与原版不同） |

**动态着色机制**：

原版红石粉纹理（`redstone_dust_line0.png`、`redstone_dust_dot.png`）是**【灰度图，不含颜色】**。原版方块通过模型中的 `"tintindex": 0` + `BlockColors` 注册实现着色：

```java
// 原版 BlockColors 注册（方块渲染管线的着色机制）
blockcolors.register(
    (state, level, pos, tintIndex) -> RedStoneWireBlock.getColorForPower(state.getValue(POWER)),
    Blocks.REDSTONE_WIRE
);
```

活红石粉是**物品**，无法使用 `BlockColors` 机制。因此在 `LivingRedstoneDecorator` 中手动实现等价着色：

```java
// LivingRedstoneDecorator.render() 核心逻辑
int power = data.signalStrength();
int color = RedStoneWireBlock.getColorForPower(Mth.clamp(power, 0, 15));
float r = ((color >> 16) & 0xFF) / 255.0f;
float g = ((color >> 8) & 0xFF) / 255.0f;
float b = (color & 0xFF) / 255.0f;

guiGraphics.setColor(r, g, b, 1.0f);  // 设置 shader 颜色，灰度纹理被染成红色

// 绘制中心点
guiGraphics.blit(DOT_TEXTURE, 0, 0, 0, 0, 16, 16, 16, 16);

// 绘制四方向连接线（单张纹理 + 旋转）
if (conn & CONN_UP)    drawRotatedLine(guiGraphics, 0);    // 上
if (conn & CONN_DOWN)  drawRotatedLine(guiGraphics, 180);  // 下
if (conn & CONN_LEFT)  drawRotatedLine(guiGraphics, 270);  // 左
if (conn & CONN_RIGHT) drawRotatedLine(guiGraphics, 90);   // 右

guiGraphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);  // 恢复默认颜色
```

**颜色计算**（`RedStoneWireBlock.getColorForPower`）：

| power | 颜色 | 视觉效果 |
|-------|------|---------|
| 0 | 暗红 | 无信号，暗淡 |
| 7 | 中红 | 中等信号 |
| 15 | 亮红 | 满信号，最亮 |

**连接线旋转**：只需一张 `redstone_dust_line0.png` 纹理，通过 `PoseStack` Z 轴旋转 0°/90°/180°/270° 覆盖四个方向，避免创建 4 张纹理。

**信号钳制**：`Mth.clamp(power, 0, 15)` 防止超范围值导致 `ArrayIndexOutOfBoundsException`（`getColorForPower` 内部直接 `COLORS[power]`，数组容量仅 16）。
- **客户端渲染**：信号强度颜色渐变、火把朝向指示器、红石灯亮灭动画

### 10.2 活侦测器图标（2026-11-11 修复）

活侦测器在 `LivingIconRegistry` 中声明为 `addLocalVariant("base", "item/observer", ...)` + `directional(stack -> LivingObserverData.of(stack).direction())`。图标变体路径固定解析到
`living_item` 命名空间，因此必须存在 `assets/living_item/models/item/observer.json`。该模型走
`minecraft:item/generated` 平面图标，`layer0` 直接引用原版带方向箭头的
`minecraft:block/observer_top`；不复制原版资产，并随玩家材质包变化。GUI 图标按输出方向旋转；
手持 / 掉落物 / 展示框仍由 `GenericContextAwareModel` 回退原版 3D 物品模型。

此前先补了一层 `parent: minecraft:item/observer`：解决了黑紫 missing model，却仍继承完整方块模型，
GUI 呈现立体方块；v2 改为上述平面模型。

方向数据源现在由图标 spec 自声明；`GenericLivingItemOverrides` 只调用 getter，不再有物品 if-chain 或火把兜底。原来漏接侦测器分支会静默按 UP 渲染的风险已消除。守卫见
`DirectionalLivingModelTest`（平面模型资源/原版方向纹理 + 侦测器方向数据源）。