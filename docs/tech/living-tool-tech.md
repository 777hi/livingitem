# Living Tool (活工具) 技术文档

> **适用版本**: Minecraft 1.21.1 + NeoForge 21.1.219
> **状态**: **挖掘记忆回放 + 交互记忆回放 + 清除记忆已实现**（挖掘已通过实测）；掉落物形态 / 实体攻击 / 可视化待实现
> **设计定案索引**: 本文 §7（代码注释中的 `L*` / `A3` 编号以此为准）

## 目录

- [§0 玩法定义](#0-玩法定义)
- [1. 架构概览](#1-架构概览)
  - [1.1 什么是活工具？](#11-什么是活工具)
  - [1.2 关键设计取向](#12-关键设计取向)
  - [1.3 回放链路](#13-回放链路)
- [2. 核心概念](#2-核心概念)
  - [2.1 记忆（RayMemory）](#21-记忆raymemory)
  - [2.2 纯净射线（`L15`）](#22-纯净射线l15)
  - [2.3 宿主（Host）](#23-宿主host)
  - [2.4 黑名单（Blacklist）](#24-黑名单blacklist)
  - [2.5 射线微调：起点锚点 + 朝向跟随（2026-09-30 新增）](#25-射线微调起点锚点--朝向跟随2026-09-30-新增)
  - [2.6 槽内手动去皮](#26-槽内手动去皮)
- [3. 数据模型](#3-数据模型)
  - [3.1 LivingToolMemory](#31-livingtoolmemory)
  - [3.2 LivingToolProgress](#32-livingtoolprogress)
  - [3.3 LivingToolOwner（UUID）](#33-livingtoolowneruuid)
- [4. 记忆录制](#4-记忆录制)
  - [4.1 判定：什么是活工具](#41-判定什么是活工具)
  - [4.2 通道一：挖掘记忆 → `BlockEvent.BreakEvent`](#42-通道一挖掘记忆--blockeventbreakevent)
  - [4.3 通道二：交互记忆 → `BlockEvent.BlockToolModificationEvent`](#43-通道二交互记忆--blockeventblocktoolmodificationevent)
  - [4.4 ⚠️ 必须排除假玩家（`L39`）](#44--必须排除假玩家l39)
- [5. 记忆回放](#5-记忆回放)
  - [5.1 找目标：逐格扫描 + 黑名单（`L40`）](#51-找目标逐格扫描--黑名单l40)
  - [5.2 推进进度：原版**重算式**](#52-推进进度原版重算式)
  - [5.3 极短记忆：允许挖宿主（`L42`）](#53-极短记忆允许挖宿主l42)
  - [5.4 为什么用 FakePlayer（`L24`）](#54-为什么用-fakeplayerl24)
  - [5.5 模拟完整操作（`L36`）](#55-模拟完整操作l36)
  - [5.6 工具副本与写回](#56-工具副本与写回)
  - [5.7 受控 tick 驱动：让假玩家"真的活"（2026-09-30 重构）](#57-受控-tick-驱动让假玩家真的活2026-09-30-重构)
- [6. 四宿主](#6-四宿主)
  - [6.1 渲染的配置门（2026-10-28 立；2026-11-12 改按 hostSlot 分流）](#61-渲染的配置门2026-10-28-立2026-11-12-改按-hostslot-分流)
- [7. 设计定案索引](#7-设计定案索引)
- [8. 实现文件与注册点](#8-实现文件与注册点)
  - [8.1 文件清单](#81-文件清单)
  - [8.2 注册点](#82-注册点)
- [9. 踩坑记录](#9-踩坑记录)
  - [9.1 活工具自己录自己（2026-09-19 实测）](#91-活工具自己录自己2026-09-19-实测)
  - [9.2 clip 起点在方块内 → 挖掉容器（2026-09-19 实测）](#92-clip-起点在方块内--挖掉容器2026-09-19-实测)
  - [9.3 效率附魔不生效 —— FakePlayer 不 tick（`L46`，2026-09-19 实测）](#93-效率附魔不生效--fakeplayer-不-tickl462026-09-19-实测)
  - [9.4 其他易错点](#94-其他易错点)
  - [9.5 为什么 `FakePlayer#tick()` 是空的 —— 以及我们为它付的代价](#95-为什么-fakeplayertick-是空的--以及我们为它付的代价)
  - [9.6 掉落物射线起点取错 → 只挖底面（`L14=d` 修订，2026-09-19 实测）](#96-掉落物射线起点取错--只挖底面l14d-修订2026-09-19-实测)
  - [9.7 站在半砖上 / 泡在水里 → 不挖（2026-09-19 实测，含一次诊断修正）](#97-站在半砖上--泡在水里--不挖2026-09-19-实测含一次诊断修正)
- [10. 验证清单](#10-验证清单)
- [11. 待实现](#11-待实现)
  - [11.1 已实现：交互记忆回放（2026-09-19）](#111-已实现交互记忆回放2026-09-19)
  - [11.1.1 记忆保护期（`L44`）—— 防止「惯性误触」清空](#1111-记忆保护期l44-防止惯性误触清空)
  - [11.2 已实现：清除记忆（`L13` / `L43`）](#112-已实现清除记忆l13--l43)
  - [11.3 已实现：记忆射线可视化（`L19` / `L20`，2026-09-19）](#113-已实现记忆射线可视化l19--l202026-09-19)
  - [11.4 已实现：掉落物形态（`L-f`，2026-09-19）](#114-已实现掉落物形态l-f2026-09-19)
  - [11.5 已实现：悬浮模型 + 动画（`K` 组，2026-09-19）](#115-已实现悬浮模型--动画k-组2026-09-19)
  - [11.6 已实现：辅助玩家挖掘（`A3` 支线，2026-09-20）](#116-已实现辅助玩家挖掘a3-支线2026-09-20)
  - [11.7 已实现：活工具 tooltip（2026-09-20）](#117-已实现活工具-tooltip2026-09-20)
  - [11.8 已实现：辅助环（2026-09-21）](#118-已实现辅助环2026-09-21)
  - [11.9 已实现：联机可见性 · 最小版（2026-09-21）](#119-已实现联机可见性--最小版2026-09-21)
- [12. 已实现：`K2` 容器内容 S2C 同步（2026-09-19）](#12-已实现k2-容器内容-s2c-同步2026-09-19)
  - [12.1 为什么必须新增一个包](#121-为什么必须新增一个包)
  - [12.2 三个设计决策](#122-三个设计决策)
  - [12.3 客户端如何「自己推断」动画（`K31` 修订）](#123-客户端如何自己推断动画k31-修订)
  - [12.4 包格式（草案）](#124-包格式草案)
  - [12.4 文件清单（草案）](#124-文件清单草案)
  - [12.5 边界情况](#125-边界情况)
  - [12.6 跨维度铁律（2026-10-27 审查修，与 `BeaconPlayerHostSync` 同一条）](#126-跨维度铁律2026-10-27-审查修与-beaconplayerhostsync-同一条)
- [13. 官方 API 审查（2026-09-24）](#13-官方-api-审查2026-09-24)
  - [13.1 `faceTarget` 改用官方 `lookAt` 的收益](#131-facetarget-改用官方-lookat-的收益)
  - [13.2 位置类附魔效果：只在「换了另一把」时触发](#132-位置类附魔效果只在换了另一把时触发)

---

## §0 玩法定义

> **实现入口**：`living/domain/tools/` —— 关键类：`LivingToolFunction`（功能入口）·
> `LivingToolRecorder`（记录挖掘/交互记忆）· `LivingToolReplay`（FakePlayer 回放）·
> `LivingToolAssist`（无记忆时的辅助环）

> **性质**：本节「规则」是**契约**（违反即 bug），不是实现细节 —— 它是本子系统
> **功能需求的来源**与**行为对错的判据**。⚠️ **只写规则与语义**；数值与操作步骤归实现层。

**语义**：**活工具 = 记忆并自动重放玩家操作的工具**（镐 / 斧 / 铲 / 锄）。活化后放在
**容器 / 背包 / 掉落物**里，会**记住**玩家的一次操作（那条射线 + 动作），之后**自动重放**。

**获取**：原版工具（镐 / 斧 / 铲 / 锄）+ 活化 → 手持并做一次操作（**录制**）。

**核心循环**：录制（手持 + 左键 / 右键）→ 记忆存进物品 → 活工具在容器里**以自身位置为起点
沿同一射线重放** → 消耗耐久（走原版管线）。

**规则**（违反即 bug）：

| # | 规则 | 为什么 / 后果 |
|---|---|---|
| 1 | **记忆的是「操作行为」而非「玩法语义」** | 记的是左键 / 右键**动作**，不是「挖掘 / 去皮」⇒ 回放走完整玩家操作链路，**模组工具的自定义效果也能触发** |
| 2 | **服务端管逻辑，客户端只管表现** | 客户端不参与任何判定，只是「照着画」 |
| 3 | **两端独立算同一条射线** | 记忆同步后客户端本地 `clip` 即得同样结果 ⇒ **服务端无需同步「命中了什么」** |
| 4 | **不替玩家兜底** | 射线落空 / 位置不对 ⇒ 用**可视化暴露**给玩家，玩家重录即可 |
| 5 | 耐久走**原版管线** | 附魔 / 属性自动生效（三层管线见 §5.6） |
| 6 | **只走官方入口**（NeoForge / 原版钩子） | 不识别具体模组 ⇒ 兼容是自然结果 |
| 7 | **无记忆的活工具不自动加工槽位** | 辅助环只做世界侧交互；玩家手动 GUI 去皮不属于自动回放，不要求记忆，也不改变既有记忆 |
| 8 | **手动槽内去皮只作用于活木料整堆，工具必须是单件活去皮工具；确认写回后只请求一次基础损耗，创造免损耗** | 原版损耗管线保留；失败不扣耐久、不播成功音；具体支持边界见 §2.6 |

**能力清单**：✅ 记忆录制 / 回放 · ✅ 四宿主（方块容器 / 实体容器 / 玩家背包 / 掉落物）· ✅ 挖掘 / 交互回放
· ✅ 射线微调（起点锚点 + 朝向跟随）· ✅ 辅助 / 自主模式 · ✅ 记忆清除 · ✅ 悬浮模型渲染 · ✅ Tooltip
· 手动槽内去皮（自动回归通过，核心流程简单实测通过；边界项按用户决定不再逐项验收，2026-11-19，见 §2.6）


（活武器是同一套「代玩家出手」抽象的另一半）

**验证入口**：按 [测试索引](../reference/test-map.md) 的工具域核对；槽内去皮见 §2.6，世界回放及宿主实机边界见 §6 / §9 / §10。
共享基础设施（FakePlayer / 记忆射线 / 回放）的约束见 §2「核心概念」

---

## 1. 架构概览

### 1.1 什么是活工具？

活工具（活镐子 / 活斧子 / 活铲子 / 活锄头）活化后放在**容器 / 背包 / 掉落物**里，
会**记住玩家的操作行为**，之后自动重放这个操作。

```
【录制】玩家手持活斧子 → 左键挖方块 / 右键去皮
            ↓ 记住「这条射线」+（蹲下时）方块类型
【回放】活斧子待在容器里 → 以自己所在位置为起点，沿同一条射线重做这个操作
```

### 1.2 关键设计取向

| 取向 | 说明 |
|---|---|
| **记忆的是「操作行为」而非「玩法语义」** | 记的是**左键 / 右键**这两个动作，不是"挖掘"/"去皮"。回放走完整玩家操作链路，模组工具的自定义效果也能触发（`L36`） |
| **服务端管逻辑，客户端只管表现** | 客户端不参与任何判定，只是"照着画"（`K30`） |
| **两端独立算同一条射线** | 记忆同步到客户端后，客户端本地 `clip` 即可得出同样结果，**服务端无需同步"命中了什么"** |
| **不替玩家兜底** | 射线落空、位置不对 —— 用可视化暴露给玩家，玩家重录即可（`L15` 设计原则） |

### 1.3 回放链路

```
容器 tick（现有管线，无需新增扫描通道）
   ↓
LivingToolFunction.tick(entries, ...)
   ↓ 每个活工具
LivingToolReplay.replayDig(...)
   ├─ 沿记忆射线【逐格扫描】→ 跳过黑名单 → 命中目标（或 null 就停）
   ├─ 推进进度（原版重算式）
   └─ progress ≥ 1 → FakePlayer.gameMode.destroyBlock()
                      └─ 内部自动：BreakEvent → canHarvestBlock → mineBlock → 掉落
```

---

## 2. 核心概念

### 2.1 记忆（RayMemory）

一条记忆 = **一根射线** + 可选的类型约束。

```java
public record RayMemory(Vec3 offset, @Nullable Block block) { }
```

- **`offset`**：录制时「玩家眼睛 → 射线命中点（方块表面）」的**完整偏移向量**
- **`block`**：仅**蹲下**时记录；`null` = 不限类型

两条记忆互相独立，各自只保留**最新一条**（新覆盖旧）：

- **挖掘记忆**（`dig`）= 左键操作
- **交互记忆**（`use`）= 右键操作

### 2.2 纯净射线（`L15`）

`offset` **不做任何加工**：

- ❌ 不归一化
- ❌ 不加命中余量
- ❌ 不改用方块中心

理由：玩家按 **F3** 能看到真实射线，记忆必须与之**逐位一致**，否则玩家会困惑。

> 实现提示：`BreakEvent` 只给 `BlockPos`、拿不到表面命中点，
> 故录制时补一次 `level.clip()` 取 `getLocation()`（见 §4.2）。
> `BlockToolModificationEvent` 则可直接用 `getContext().getClickLocation()`。

**长度上限 = 32 格（双端护栏）**：录制侧截断（`LivingToolRecorder.MAX_RAY_LENGTH`）+
回放侧兜底（`LivingToolReplay.MAX_SCAN_LENGTH`），与渲染剔除、`LivingToolHostSync.RADIUS`、
`LivingToolPlayerSync.RADIUS` 对齐——超长射线会强制加载未加载区块（I/O 灾难）。

### 2.3 宿主（Host）

活工具当前所在的载体，决定**射线起点**：

| 宿主 | 射线起点 |
|---|---|
| 方块容器 | **容器方块中心**（`L14=a`） |
| 玩家背包 | **玩家眼睛**（`L3=a`，与录制端一致） |
| 掉落物 | **碰撞箱中心**（`L14=d`，用 position() 会落在脚下方块里） |
| 实体容器（船 / 矿车 / 生物背包） | **实体眼睛位置**（2026-11-12，自己的物理事实不设门，见 D-container-25） |

记忆与宿主解耦 —— 存的是"这条线本身"，宿主换了就换个起点重放。

### 2.4 黑名单（Blacklist）

沿射线扫描时**直接无视**的方块集合。目前 = 宿主自身方块（大箱子两格都算；
**实体宿主** 2026-11-12 起含**载体脚下方块**——工具不会挖女仆站着的那格）。

它是个通用接口 `Set<BlockPos>`，将来可扩：玩家配置保护方块、模组标记方块等（`L41`）。

⚠️ **例外**：若整条射线都在宿主体内（极短记忆），**允许挖宿主**（`L42`，见 §5.3）。

### 2.5 射线微调：起点锚点 + 朝向跟随（2026-09-30 新增）

主动模式（有记忆）的活工具/活武器，可在**背包界面点击玩家小人**做两项 per-item 配置
（组件 `LIVING_TOOL_RAY_TUNING`，仅**玩家形态**生效；容器/掉落物形态随物品走但不生效）：

| 交互 | 效果 |
|---|---|
| **左键点躯干中心 / 躯干底部** | 射线起点锚到该部位（身体中轴，y = 1.125 / 0.75，**不随朝向转**） |
| **左键点脑袋** | **重置键** —— 清除锚点，起点回默认眼睛（脑袋不是锚点） |
| **右键小人任意位置** | 切换**朝向跟随**：开 = 射线方向绑定玩家身体朝向（与背后环同款刚性跟随），关 = 世界方向固定 |

**数据与变换的分工（⭐ 不破坏纯净射线 L15）**：原始 `offset` 永远是录制时的世界系向量；
生效时 `有效offset = rotateY(原始offset, 当前视线朝向 − followRefYaw)`（followRefYaw =
**绑定时刻**的视线朝向 `yRot`），**衍生副本**，原始组件不动。pitch 永不参与。

🔴 **参考朝向必须用 `yRot`，不能用 `yBodyRot`**（2026-09-30 实测踩坑）：服务端的
`ServerPlayer.yBodyRot` **从不随移动包更新**（`handleMovePlayer` 只写 `yRot`；
LivingEntity 的 body 旋转推进只走 `isEffectiveAi` 分支，玩家不满足）⇒ 用它当参考
= 拿陈旧值当原点，绑定瞬间射线整体跳变（= 重置玩家与射线的关系）。对玩家而言
站立时身体朝向 == 视线朝向，两端（服务端捕获/回放、客户端渲染）统一用 `getYRot()`。

**硬约束**：
- 起点与朝向**正交**（锚点全在中轴上 ⇒ 起点无旋转可言）；对物品的**全部记忆**一体生效
- **录制新记忆 = 整个配置重置**（新记忆是新录的线，旧配置无意义）
- **客户端渲染与服务端回放共用同一公式**（`LivingToolRayTuning.resolveAnchorOrigin` /
  `transform`）——否则画出来的线和实际挖/打的地方分叉（违背 §6 的 L48 教训）。
  ⭐ 同一套变换的消费者共三处：**射线渲染 / 悬空模型渲染（`LivingToolModelRenderer#renderOne`，
  待机位·surfacePoint 裁剪起点·朝向全走微调后的 origin+memory）/ 服务端回放** ——
  漏掉任何一处都会出现"模型在老地方、射线在锚点上"的分叉
- 主手槽位物品才可配；被动模式（无记忆）点击无操作；光标持物时点击不响应
- 创造背包（INVENTORY 标签页）同样支持；小人命中判定 = **渲染矩形竖向三分**
  （头 0~30% 重置 / 躯干中心 30~55% / 躯干底部 55~100%），不做 3D 拾取
- ⚠️ **命中区与活按钮重叠 → 按钮优先**（2026-10-13）：活按钮默认位在生存背包小人框底
  （y70-78 一条，同矩形），`InventoryScreenMixin` 微调判定前有「光标在 LivingButton 上
  则跳过」避让 —— 否则微调的 HEAD 拦截先于控件分发，门禁命中时按钮永远点不到。
  微调只损失框底一条，「躯干底部」锚点在按钮上方照常可点（详见
  [gui-interaction-system.md](../system-design/gui-interaction-system.md) §6.2.1）
- ⚠️ **锚点高度是按原版玩家比例写死的绝对值**（1.125 / 0.75，身高 1.8），**不随实体
  尺寸缩放**（2026-09-30 用户定：不修）—— 缩放 mod 放大/缩小实体、或 morph 成其它
  生物时，锚点退化成「脚底上方固定高度」（巨人 = 膝盖、小模型 = 头顶上方），
  只语义漂移、不出错；对比：脑袋重置回的默认眼睛走 `getEyePosition()` 是自适应的。
  将来要修 = 高度改按 `getBoundingBox().getYsize()` 比例（62.5% / 41.7%），
  GUI 分区层不动

实现：`LivingToolRayTuning`（组件+公式）/ `ToolRayTuningPacket`（服务端校验「主手有记忆
的活工具/武器」后写入并强制同步 -2 槽位包）/ `ToolRayTuningClicks`（客户端命中判定）。

**验证清单**（2026-09-30 实测通过）：

- [x] 左键躯干中心/底部 → F3+B 射线起点移到对应高度；左键脑袋 → 回眼睛；动作栏有反馈
- [x] 右键小人 → 转身时射线刚性跟随（从背后射出的关系保持）；再右键 → 回世界固定
- [x] 悬空模型与射线同步跟随（待机位 / 挖掘转圈 / 攻击脉冲全走微调后 origin）
- [x] 玩家移动/转身平滑（partialTick 插值），不再顿挫
- [x] 容器/掉落物形态不生效（世界系原样）；录制新记忆后配置重置
- [x] 朝向参考用 `yRot`（`yBodyRot` 服务端从不更新 —— 绑定跳变踩坑已修，见上）

---

### 2.6 槽内手动去皮

单件活工具声明 `AXE_STRIP` 能力，右键真实存储槽中的活木料，整槽 N → N 原位变成去皮活木料；不按木料数量或工具数量放大损耗。成功后调用一次 `hurtAndBreak(1, …)`，附魔、不可破坏与模组损坏钩子仍走原版管线；创造模式仅免损耗。最后一点耐久用尽后工具消失，已完成的木料转换保留。

- **范围**：原木、全皮木、下界菌柄/菌核、竹块；规则候选与 `AxeItem.getAxeStrippingState` 均须接受。仅覆盖方块 override 或工具修改事件的模组木料不在本版支持范围；不伪造世界坐标或调用 `useOn`。
- **隔离**：双方必须已活化，多件工具先拆分；已去皮、无结果、源/结果有其它活功能或木料带容器载荷/方块实体数据时拒绝，不借加工迁移其它功能。刮铜、脱蜡、铺土径与自动加工不属于本功能。
- **数据**：以新物品默认组件为底保留原组件补丁（含显式删除），状态属性只保留官方转换结果认可的部分；普通木料不额外写默认轴向。未知第三方组件只保留补丁，不承诺跨物品语义兼容。
- **提交**：菜单访问、真实槽映射、提取与放入资格分别校验；通过 `transform` 精确提交并确认完整产物后才扣耐久和向操作者播音。过期输入、只读或拒写不结算；未匹配时原版右键照常，已发包的拒绝不补演原版点击。
- **反馈**：提示与点击拦截共同排除合成输入、合成结果及未映射的非存储槽，不吞掉这些槽的原版右键。悬停提示产物、数量及基础损耗；多件工具提示拆分。提示依当前规则，删除/覆盖规则后不得继续承诺可加工；最终写回仍以服务端为准。
- **记忆**：手动 GUI 加工不录制、不清除、不覆盖现有记忆，与世界方块交互回放独立。
- **判据**：整堆 N 件只请求一次基础损耗，是**有意偏离原版逐方块损耗的便利性玩法**（用户拍板），不是性能优化——实现时不得自行改成按件扣；不维护第二张「原木 → 去皮木」映射（J3 定案），只问官方纯入口；`getToolModifiedState(..., simulate=true)` 是协议，不是世界副作用隔离器，不得用它当纯函数判定。

**自动验证**：`AxeStripHandlerTest`（转换/组件/数量/损耗/权限/拒写/过期输入）、`AxeStripInteractionTest`、`AxeStripHintTest`、`InteractionRuleConfigTest`；精确写与恢复见 `ContainerSlotOpsTest`，双索引拒绝见 `GuiInteractionPacketTest`。损耗守卫已负向验证：改为按木料数量扣耐久时，多件木料用例失败，恢复一次基础损耗后通过。

**实机验证**：核心去皮流程经用户简单实测正常（2026-11-18，功能逻辑层面，未深入游玩）。开发客户端 `runClient` 仍在 NeoForge early display 阶段因 WGL 不支持 OpenGL 退出。**边界项不再逐项验收**（2026-11-19 用户确认：10 条游戏内验收清单取消）；未覆盖的手势与跨模组组合按「未验」对待，不据此扩大兼容承诺，单测与客户端启动也不代替它们。

## 3. 数据模型

三个 `DataComponent`，均注册在 `LivingItemManager`：

| 组件 | 类型 | 持久化 | 网络同步 | 用途 |
|---|---|---|---|---|
| `LIVING_TOOL_MEMORY` | `LivingToolMemory` | ✅ | ✅ | 挖掘记忆 + 交互记忆 |
| `LIVING_TOOL_PROGRESS` | `LivingToolProgress` | ✅ | ✅ | 当前在挖的目标 + 起始 tick |
| `LIVING_TOOL_OWNER` | `UUID` | ✅ | ❌ | 主人 UUID（服务端专用） |

### 3.1 LivingToolMemory

```java
public record LivingToolMemory(@Nullable RayMemory dig, @Nullable RayMemory use) {
    public record RayMemory(Vec3 offset, @Nullable Block block) {
        public static RayMemory record(Vec3 eyePosition, Vec3 hitLocation, @Nullable Block block);
        public Vec3 endpointFrom(Vec3 origin);      // 回放：宿主 + offset
        public boolean matches(Block target);       // null block = 不限制
    }
}
```

`block` 记 `Block` 而非 `BlockState` 的好处：**去皮 / 耕地后 Block 改变 → 匹配不上 → 天然停止**（正好实现 `L8`）。

### 3.2 LivingToolProgress

```java
public record LivingToolProgress(BlockPos target, long startTick) { }
```

组件缺失 = 没在挖。**只在开始挖时写一次**，之后每 tick 重算，不写组件（写入量极小）。

### 3.3 LivingToolOwner（UUID）

`FakePlayer` 用它伪装成真实玩家，以通过领地 / 保护插件（`L25`，见 §5.4）。

**谁写它（2026-10-04 起）**：`LivingToolFunction#onActivated` ——
原先是 `LivingTagPacket` 里的内联判断。清除侧一直由本功能的 `getOwnedComponentTypes()`
声明 ⇒ 现在**读在功能、写也在功能**（A2 契约的另一半，见
[api-contract.md §1.5](../system-design/api-contract.md)）。
副作用是**非工具物品不再携带这个组件**（此前任何被活化的物品都会写 16B UUID）。

⚠️ **玩家缺席 ⇒ 不写 owner**（组件缺失 = 无主，回放走 `FALLBACK_UUID` 通用 FakePlayer，
tooltip 不显示「赋灵者」行）—— 这是**既有的合法态**，内部产出（活耕地 / 活地图）走的正是它。

---

## 4. 记忆录制

**两条通道，都无需 mixin。**

### 4.1 判定：什么是活工具

```java
public static boolean isLivingTool(ItemStack stack) {
    if (stack.isEmpty() || !LivingItemManager.isLivingItem(stack)) return false;
    return stack.canPerformAction(ItemAbilities.PICKAXE_DIG)
        || stack.canPerformAction(ItemAbilities.AXE_DIG)
        || stack.canPerformAction(ItemAbilities.SHOVEL_DIG)
        || stack.canPerformAction(ItemAbilities.HOE_DIG)
        || stack.canPerformAction(ItemAbilities.SWORD_DIG)
        || stack.canPerformAction(ItemAbilities.SHEARS_DIG);
}
```

沿用项目语义判定惯例（`Tillables#isHoeLike`）：**不枚举物品清单**，模组工具自动兼容。

⭐ **剑在列（2026-11-07 用户拍板「口径同活斧子」）** —— 活剑双身份（D3 共存），
[武器 tech §6](living-weapon-tech.md) 的双记忆调度直接生效（有怪打怪、没怪挖树叶）。
剑的挖掘面弱（普通方块 1.0 / `#minecraft:sword_efficient` 1.5）⇒ 辅助挖掘出力谓词
`getDestroySpeed > 1.0`（`LivingToolAssist#onBreakSpeed`）自动收窄成「只对树叶 / 作物 / 竹子等搭把手」，
不会出现「背一叠剑 = 全方块小急迫」。守卫测试：`ActivationHookTest#livingSwordIsBothToolAndWeapon`。

⭐ **剪刀也在列（2026-11-07 v1，用户定「不扩大」）** —— 挖掘面：羊毛 5.0 / 蛛网 15（minesAndDrops）/
树叶 15 / 藤蔓·发光地衣 2.0，辅助挖掘与辅助环全链现成；交互侧走 `SHEARS_TRIM`（修剪植物顶端 ——
NeoForge 补丁后经 `getToolModifiedState` 发 `BlockToolModificationEvent` ⇒ 现有录制端可录、
回放分支 A 可用，天然终止同去皮）。🔴 **边界外不做**（残余登记 [TODO](../TODO.md)）：
剪蜂巢/南瓜雕刻在 block 侧 `useItemOn`（L36 边界），剪羊在实体侧 `mobInteract` —— 都需要新回放分支。
守卫测试：`ActivationHookTest#livingShearsIsTool`。

### 4.2 通道一：挖掘记忆 → `BlockEvent.BreakEvent`

| 项 | 说明 |
|---|---|
| 触发时机 | 方块**真正被破坏**时（一次），不是按住左键的每一 tick |
| 工具来源 | **只认主手**（原版 `destroyBlock` 也用 `getMainHandItem()`） |
| 命中点 | 事件只给 `pos`，故补一次 `level.clip()` 取**表面命中点** |
| 类型记录 | `player.isShiftKeyDown()` 时记 `Block` |

### 4.3 通道二：交互记忆 → `BlockEvent.BlockToolModificationEvent`

覆盖 `AXE_STRIP`（去皮）/ `HOE_TILL`（耕地）/ `SHOVEL_FLATTEN`（铺路）等全部 `ItemAbility`，
模组自定义的也会走这里 —— **自动兼容**。

| 项 | 说明 |
|---|---|
| ⚠️ **`isSimulated()` 必须过滤** | 原版会先跑一趟 simulate，不过滤会**重复录制** |
| 命中点 | `event.getContext().getClickLocation()`（直接给精确位置） |
| 工具来源 | `event.getHeldItemStack()` |

#### 🔴 已知问题：工具右键「不可交互方块」也会录上 use 记忆（2026-09-24 实测，暂未修）

**症状**：活斧子右键石头等不可交互方块 ⇒ 交互记忆被录上（本该只录去皮等真实交互）。

**因果链（源码实锤，`libs/src/neoforge-21.1.219-merged/`）**：

1. **事件在「判定之前」post** —— `AxeItem#evaluateNewBlockState`（94/99/105 行）对**任何方块**
   无条件连发三次 `state.getToolModifiedState(AXE_STRIP / AXE_SCRAPE / AXE_WAX_OFF)`；
   而 `IBlockStateExtension#getToolModifiedState`（648 行）是**先 post 事件、后跑原版判定**
   （事件 `finalState` 初始 = 原状态 ⇒ **handler 里无法区分会不会成功**）⇒
   「注定失败的尝试」也会触发我们的 `onToolModify` ⇒ 录上。
2. **L44 保护期挡住了自愈清除** —— 本有兜底：useOn 对石头 PASS ⇒ `RightClickItem` 触发
   ⇒ `onRightClickItem` 清 use 记忆；但录制时刚 `markRecorded` ⇒ 同一次右键的清除
   **正好落在 1 秒保护期内被跳过** ⇒ 假录制持续残留。
   （该保护期本是防「剥皮后惯性误触清掉真记忆」的，被假录制钻了空子。）

**将来修法**（集中改 `onToolModify` 一个 handler）：按 `event.getItemAbility()` **自己重算原版判定**
——`AXE_STRIP` → 查 strippables 数据映射（`AxeItem#getAxeStrippingState`）、`AXE_SCRAPE` → 铜氧化
上一阶段、`AXE_WAX_OFF` → 含蜡变体……查不到结果就不录。原版方法/数据映射均可直接访问。

### 4.4 ⚠️ 必须排除假玩家（`L39`）

```java
private static boolean isRecordablePlayer(@Nullable Player player) {
    return player instanceof ServerPlayer && !player.isFakePlayer();
}
```

**`FakePlayer` 是 `ServerPlayer` 的子类** —— `instanceof ServerPlayer` 挡不住它（详见 §9.1）。

---

## 5. 记忆回放

### 5.1 找目标：逐格扫描 + 黑名单（`L40`）

```java
private static BlockPos scanForTarget(Vec3 origin, Vec3 end, Set<BlockPos> blacklist, ServerLevel level) {
    Vec3 dir = end.subtract(origin).normalize();
    BlockPos previous = null;
    for (double t = 0.0; t <= length; t += 0.1) {
        BlockPos current = BlockPos.containing(origin.add(dir.scale(t)));
        if (current.equals(previous)) continue;
        previous = current;
        if (blacklist.contains(current)) continue;   // 黑名单：直接无视
        if (!level.isEmptyBlock(current)) return current;
    }
    return null;   // L7：没方块就停
}
```

**为什么不用 `level.clip()`**：clip 不支持"跳过某些方块"，而容器形态下起点在方块内部，
clip 必然先命中宿主自己，于是要"移出宿主"等补丁 —— 且补丁容易失效（§9.2）。
改成逐格扫描后天然支持黑名单、不受起点位置影响，且**仍然沿真实路径，不会隔空挖**。

> ⚠️ **2026-09-23 起实现已换**：上例是早期固定 0.1 步进的**示意**；现行实现走原版
> `BlockGetter.traverseBlocks`（沿真实射线逐格遍历）+ `MAX_SCAN_LENGTH = 32` 截断（§2.2）。
> 黑名单与「不隔空挖」语义不变；别照抄步进循环。

### 5.2 推进进度：原版**重算式**

```java
float perTick = state.getDestroyProgress(fake, level, target);
float total   = perTick * (now - progress.startTick() + 1);
```

源码依据 `ServerPlayerGameMode#incrementDestroyProgress`：

```java
int i = this.gameTicks - startTick;
float f = state.getDestroyProgress(this.player, this.player.level(), pos) * (float)(i + 1);
```

⚠️ **时间源必须用 `level.getGameTime()`（世界轴）**，不能用 `gameMode.gameTicks` ——
后者靠 `gameMode.tick()` 自增，而 FakePlayer 的 `tick()` 是空实现（`L27`）。

**对比 Create 的累加式**（`DeployerHandler:260-265` 用 `progress += perTick * 16`）：
×16 是因为部署器**有冷却**、不是每 tick 动作。我们每 tick 推进，不需要补偿。

**节奏口径（定案，不设节流）**：回放**每 tick 推进、不加节流**——FakePlayer 走原版破坏进度，
本身天然限速；多把活工具同时挖**同一格**各算各的进度（不合并、不加速）；
「容器 + 活镐」贴着刷石机 = 永动挖矿机是**用户明确接受的玩法**（2026-09 定案），不是 bug。

**两个守卫（2026-12-19）**

- **过期进度重置**：`LivingToolReplay#isStaleProgress(elapsed, digTicks)` —— 正常推进时进入
  `replayDig` 的 `elapsed` 至多 `digTicks - 1`（那一拍完成破坏并清进度）；若 `elapsed > digTicks`
  （玩家离线 / 区块卸载 / 容器未被扫描期间 `gameTime` 照走）或为负，直接按 `freshStart` 重开 ——
  否则回来第一拍 `total = perTick * (elapsed + 1)` 直接满进度秒破。边界取 `>` 不取 `>=`：
  `digTicks = ceil(1/perTick)` 是 float 运算，极端值下 `perTick * digTicks` 可能因舍入略小于 1
  （上一拍未完成），`elapsed == digTicks` 须留给该拍直接结算，避免被误判过期成重置死循环。
- **破坏被拒不当成功**：`fake.gameMode.destroyBlock(target)` 返回 `false`（保护类模组取消
  `BreakEvent` / `GameMasterBlock` / 权限限制 / `onDestroyedByPlayer` 拒绝）时走 `stopDigging`
  （清裂纹 + ABORT 留痕 + 限频 WARN），**不**清成成功后继续成功路径 —— 否则进度会反复走满又清零、
  方块永远不破。

### 5.3 极短记忆：允许挖宿主（`L42`）

若扫描没找到外部目标，**且射线终点落在宿主方块内**，则挖宿主。

📌 **真实可触发**：玩家挖**头顶**方块时，眼睛到方块仅约 **0.4 格**，
回放时终点仍在宿主方块内 → 活工具会把容器挖掉。玩家主动为之，视为玩法而非异常。

### 5.4 为什么用 FakePlayer（`L24`）

破坏速度 `BlockState#getDestroyProgress(Player, ...)` **依赖 Player**。
把活工具放进 FakePlayer 主手后，**原版自己算**：

- ✅ 效率附魔（`getDigSpeed` 里 `f += i²+1`）
- ✅ 材质门槛（`canHarvestBlock` → 决定掉不掉；活铁镐挖黑曜石不掉）
- ✅ 时运 / 精准（loot table 用 stack 判）
- ✅ 耐久（`mineBlock`）
- ❌ 经验修补（需捡经验球，FakePlayer 不捡）

**过领地的关键技巧**（Create / Mekanism 同款）：

```java
// LivingToolFakePlayer —— 覆写 getId() 与 getUUID() 返回主人 UUID
private static class OwnerGameProfile extends GameProfile {
    public UUID getId() { return owner == null ? super.getId() : owner; }
}
```

**实例管理**：按 **(维度, 主人 UUID)** 缓存共享（`L26`）。
FakePlayer 在这是**无状态执行器** —— 进度在组件里、tick 单线程、每次只需三项配置：

```java
fake.setPos(origin.x, origin.y, origin.z);
fake.setOnGround(true);          // L28：不设会被判"离地"→ 速度 /5
fake.setItemInHand(InteractionHand.MAIN_HAND, held);
```

**主人属性镜像**：每次回放开头 `syncOwnerAttributes()` 会把主人身上的白名单属性修饰符
（攻击伤害/攻速/击退/挖掘效率/挖掘速度）复制到 FakePlayer ⇒ **饰品加成对活工具同样生效**，
且**与宿主形态无关**（只看主人在线 + 同维度）—— 机制与边界见
[living-weapon-tech.md](living-weapon-tech.md) §8.1 / §8.1.1。

**主人显示（tooltip「赋灵者」行）**：绑定 UUID 是**数据**（`LIVING_TOOL_OWNER`），
玩家名是**显示缓存**（`LIVING_TOOL_OWNER_NAME`，活化时记名、回放遇到在线主人时刷新）。
tooltip 统一走 `OwnerNameResolver#displayName`：实时解析 → 显示缓存 → 短 UUID ——
与活末影箱（`EnderChannelData.boundPlayerName`）同口径（历史决策 ID `D-core-06` 见已归档的 `archive/decisions.md`）。

### 5.5 模拟完整操作（`L36`）

直接调 `gameMode.destroyBlock()` 会**跳过**挥击前置，故首次命中时补上：

```java
if (freshStart) {
    CommonHooks.onLeftClickBlock(fake, target, face, Action.START_DESTROY_BLOCK);
    state.attack(level, target, fake);
    EnchantmentHelper.onHitBlock(level, held, fake, fake, EquipmentSlot.MAIN_HAND, ...);
}
```

⚠️ 只在**首次命中**触发一次 —— 每 tick 触发会让音效 / 粒子 / 模组回调疯狂调用（`L38`）。

**右键回放的前置链路（与左键对称）**：右键方块 = `CommonHooks.onRightClickBlock` →
`useOn`；右键空气 / 物品 = `onItemRightClick` → `use`。**两个右击事件完全独立**，按命中
类型二选一（实现：`LivingToolReplay` 先 post `onRightClickBlock`，失败回退 `onItemRightClick`）。

> 口诀：**凡原版由客户端发包触发的交互，服务端直调路径必须手动补 post**
> （⚠️ 对攻击侧不适用——`attack()` 自带前置，见 `living-weapon-tech.md` §4.3）。

### 5.6 工具副本与写回

破坏会扣耐久，甚至损坏为空（`F3`）。为了让容器触发**脏槽位同步**：

1. 给 FakePlayer 一份 `tool.copy()`
2. 破坏后由 `LivingToolFunction` 比对，变化才 `context.setItem()` + `syncSlotToClients()`

**耐久的三层官方管线**（`ItemStack#hurtAndBreak` 内部）：① `damageItem`（NeoForge 钩子）
→ ② `processDurabilityChange`（耐久附魔 / 修补）→ ③ `onEquippedItemBroken`（破毁回调）。
只要走原版管线，模组的「不毁」类附魔**自动生效**——空 lambda 绕过管线会吞掉这些行为
（2026-09-21 实测修过）。FakePlayer 的副本走的就是这条完整管线。

### 5.7 受控 tick 驱动：让假玩家"真的活"（2026-09-30 重构）

**问题**：NeoForge 的 `FakePlayer.tick()` 被刻意掏空（设计前提 = "假玩家不该活着"），
但活武器的"代持"语义需要一个**活着的持械者** —— 以下原版机制全部住在真链里，
假玩家不 tick 就全部冻结：

| 冻结的原生机制 | 处置（2026-09-30 二次修正后） | 曾经的症状 |
|---|---|---|
| 逐槽 `inventoryTick`（手持 buff/足迹/蓄能） | 真链接管（代持 tick 第一行退役） | 手持类效果全灭 |
| `ItemCooldowns.tick` | 真链接管（第二行退役） | 技能施放一次永久锁死 |
| `tickEffects`（药效衰减） | 真链接管（共享 fake buff 永久残留 = 跨武器污染 → 消失） | proc 条件判断异常 |
| 装备属性刷新（`handleEquipmentChanges`） | 真链接管 + `equipTool` 摘旧装新保留（消除单 tick 迟滞） | 属性镜像竞态 → 白板化 |
| `attackStrengthTicker`（攻击节奏） | **per-weapon 注入**：节奏是【每把武器一份】的语义，而原生 ticker 长在共享 fake 上（全体武器一个时钟）⇒ 缩放由回放侧按各武器上次攻击记录算好注入 | 被动模式只有最靠前的武器出手 / 节奏计算死锁 |
| `updatingUsingItem`（蓄力推进） | 真链接管（蓄力型地基就绪） | — |

**机制**（`LivingToolFakePlayer#driveWielderTick`）：由回放路径按 **game time 去重**
驱动（每 game tick 至多一次；多宿主/辅助路径共享同一假玩家），调
**`doTick()`**（内部 `super.tick()` = `Player.tick → LivingEntity.tick` 真链）。
物理钉住：`noGravity` + 每 tick 归零 `deltaMovement`（travel 不得位移），
不 `addFreshEntity` 进世界（不渲染、无碰撞）。

🔴 **必须调 `doTick()`，不能调 `tick()`**（实测踩坑）：`ServerPlayer.tick()` 只做
ServerPlayer 侧簿记（gameMode/broadcast/criteria），**不含 `super.tick()`** ——
真链在 `ServerPlayer.doTick()` 里，由连接器 `tick() → player.doTick()` 驱动，
而 FakePlayer 把连接器 tick 也掏空了 ⇒ 调 `tick()` = 只跑簿记，
`attackStrengthTicker` 永远 0 ⇒ 攻击冷却门永远 COOLING（武器两模式都不攻击）。
NeoForge 对此的防御是双层的：`FakePlayer.tick()` 与其连接器的 `tick()` 都是空的。

**被原生化取代的补丁（全部退役）**：冷却门的手动节奏计算（连带"没打过必须当满冷却"
的死锁坑、写回被 `matches` 吞掉的坑）、`getAttackStrengthScale` 覆写、
"代持 tick"两行。`equipTool` 的每次摘旧装新**保留**——消除原生装备检测的
单 tick 迟滞（首次装备/换武器当 tick 立即生效），与原生刷新幂等不冲突。

**范围与边界**：
- **驱动点唯一**：`replayAttack`（**武器路径**）—— `replayDig` / `replayUse`
  不驱动（两者的「代持 tick」两行已退役；且它们不需要 per-tick 状态：
  挖掘进度是纯函数每 tick 重算、装备属性靠 `equipTool` 摘旧装新）⇒
  **主动模式每 tick**；被动辅助攻击因复用 `replayAttack` 同样驱动
  （有 game time 去重，同 tick 不重复）；辅助挖掘 `digSpeed` 独立路径不驱动
  （瞬时路径，无 per-tick 语义可失真）
- 容器/掉落物形态照常生效（箱子/掉落物本就不 tick 物品 ⇒ 我们的驱动是唯一一次，
  纯收益）；**玩家形态双 tick**（真背包 selected=false + 假玩家 selected=true）——
  少数无检查的效果双倍计数，语义可辩护（假玩家是独立持有者），接受
- 被动模式的「必须主手装备」检查无法也不应伪造（物品确实不在手上）
- `inventoryTick` 对 `held`（回放副本）的修改：挖掘路径只在挖完时写回，
  中断即丢失 —— 罕见模式，接受
- **事件面**：真链触发 `PlayerTickEvent` / `LivingEquipmentChangeEvent` 等，
  第三方 mod 对假玩家的 tick 可见（本项目内部处理器均有 isFakePlayer 防护）——
  接受并观察；假玩家数量按（维度，主人）有限
- **热身**：假玩家新建/换武器后 `attackStrengthTicker` 从 0 爬升 ⇒ 首刀前有
  一个冷却期 —— 与真玩家换武器后的原生行为一致

**⚠️ 世界交互边界（2026-10-23 群友实测两个 bug 后收口，均在 `LivingToolFakePlayer`）**：
假玩家坐标始终贴着玩家（回放起点 = 玩家眼睛；且 tick **先于** `setPos` 跑、用的是
上一次的位置 —— 辅助挖掘算速度时还会把它摆在玩家**脚上**）⇒ 真链里两条
「与世界交互」的默认行为会反噬玩家：

| # | 原版默认行为（源码行号见 `libs/src/neoforge-21.1.219-merged/`） | 症状 | 收口 |
|---|---|---|---|
| ① | `Player#aiStep:564-586` 实体接触环：包围盒 `inflate(1.0, 0.5, 1.0)` 内 `getEntities` → `playerTouch`（掉落物 / 经验球 / 箭各一条拾取路径，终点 `getInventory().add` + 物品实体 discard） | 玩家身边的掉落物被吸进假玩家**不可见的背包** ⇒ 对玩家即"消失"；**玩家自己背包满不满毫无关系**（小偷是假玩家）。群友实测：刷塔打怪，女巫掉的水瓶/红石粉/萤石粉"一下就没了" | `aiStep()` 覆写：tick 期间临时换成**底界之外的退化包围盒**（`NO_BODY`）⇒ 接触环查不到任何实体，一处收口**全部** `playerTouch` 路径（掉落物/经验球有 NeoForge 事件，**箭没有**，模组还可能自己实现 ⇒ 事件路线天然漏），顺带屏蔽 `pushEntities` 对玩家身边实体的推挤 |
| ② | `Player#attack:1312-1334` 横扫 / `MaceItem:161-194` 重锤冲击的 AoE 过滤 `!attacker.isAlliedTo(victim)` —— 而 `Entity#isAlliedTo` 是**队伍制**（比 scoreboard team），假玩家无队伍 ⇒ 一律不豁免 | 贴身在怪旁的玩家被自己的活武器横扫打死；死亡信息显示"自己打死自己"（FakePlayer 的 UUID/名字就是主人的） | `isAlliedTo(Entity)` 覆写：`entity instanceof Player \|\| super.isAlliedTo(entity)` ⇒ AoE 过滤整体跳过玩家（伤害/击退/火焰附加点燃是同一 if 块的整体，拦伤害事件拦不住后两者） |
| ③ | `Player#attack:1312-1334` 横扫对**非玩家**实体不豁免 —— ② 的 `isAlliedTo` 覆写只认 Player，而队伍制表达不了「这个实体是我的载体」 | 载体（女仆等实体宿主）被自己背包武器的横扫伤害/击退：出手原点 = 载体眼睛位置，补刀时贴着目标 ⇒ **必在横扫框内**；主人的宠物 / 周围村民同理（2026-11-14 用户实测） | 官方挂点 `SweepAttackEvent`：出手者 instanceof `LivingToolFakePlayer` ⇒ `setSweeping(false)` 整段关（被扫伤害/扫击音效/横扫粒子同块）。出手语义 = **直连一刀**，溅射不在承诺内；原版横扫条件被 `prepareWielder`（恒 onGround + 满充能 + 剑类 `SWORD_SWEEP`）恒满足 ⇒ 不关必扫。重锤冲击不走本事件，载体仍会被落地 AoE 波及，属已知边界 |

> ⭐ 与 `isAttackableByLivingWeapon`「活武器不打任何玩家（无 PVP）」同口径，主人与其他玩家一视同仁。
> ⚠️ ① 只有活武器会触发：`driveWielderTick` 全项目仅 `replayAttack` 一处调用
> （挖掘 / 交互路径不驱动 tick）⇒ 群友「只有用活剑才吸物品」的控制变量结论正对应此。
> ② / ③ 同理只有武器会走到（只有 `attack` 才有横扫 / 重锤 AoE）；工具的挖掘 / 交互零变化。
> 复算：`Player.java:564-586`（接触环）/ `:1312-1334`（横扫）/ `MaceItem.java:161-194`（重锤）/
> `SweepAttackEvent.java`（③ 的官方挂点，`CommonHooks.fireSweepAttack` 在 `Player#attack` 内触发）。
> ⭐ **推论（武器有 / 工具没有的原因）**：两个覆写对**活工具是死代码** ——
> 工具不驱动 tick（`aiStep` 不跑 ⇒ 接触环/pushEntities 无从触发）、不调 `attack`
> （`isAlliedTo` 不被问）⇒ 挖掘 / 交互行为零变化。反过来也别给工具补真链：
> 只会把副作用引进来而没有收益（挖掘该有的原版计算全走瞬时路径）。

---

## 6. 四宿主

| 宿主 | 射线起点 | 客户端怎么知道 | 现状 |
|---|---|---|---|
| **方块容器** | 容器方块中心 | ✅ `K2` 的 S2C 包（2026-09-19 完成，见 §12） | ✅ 已实现 |
| **玩家背包** | 玩家眼睛 | ✅ 本人已知 | ✅ 已实现 |
| **掉落物** | **碰撞箱中心** | ✅ **免费**（`itemEntity.getItem()` 走实体同步） | ✅ **已实现**（2026-09-19，见 §11.4） |
| **实体容器**（船 / 矿车 / 生物背包） | **实体眼睛位置**（2026-11-12，D-container-25） | ✅ `K2` 上报 `ofEntity(uuid, -1)`，客户端画实体中心（`HostOrigin`） | ✅ 已实现 |

**四者共用同一条回放逻辑**：都走 `ContainerLivingItemHandler#processContext`，
差异只在"射线起点"（`LivingToolFunction#resolveOrigin`）与"写回同步"。

> ⚠️ **活箱子不是宿主** —— 放进活箱子里的活物品
> **不会被 tick**（设计现状，非 bug）；复算判据见 [living-chest-tech.md](living-chest-tech.md) §3.3。

| 宿主 | 扫描通道 | 上下文实现 | 写回同步 |
|---|---|---|---|
| 方块容器 | `processLevelContainers`（区块 → 方块实体） | `SimpleContainerContext` | `ClientboundContainerSetSlotPacket` |
| 玩家背包 | `processContainer`（在线玩家） | `SimpleContainerContext` | 同上（`inventoryMenu`） |
| 掉落物 | `processEntityContainers`（遍历实体） | `ItemEntityContainerContext` | `ClientboundSetEntityDataPacket` |
| 实体容器 | `processEntityContainers`（遍历实体） | `EntityContainerContext` | 槽位同步（`syncSlotToClients`） |
| —— | **客户端可见性** | —— | —— |
| 方块容器 | ❌ 瞎（不开 GUI 拿不到）→ **`K2` 的 `LivingToolHostPacket`** | `LivingToolHostSync` → `LivingToolHostClientCache` | 见 §12 |

### 6.1 渲染的配置门（2026-10-28 立；2026-11-12 改按 hostSlot 分流）

`tool_and_weapon` 开关（`GameplayConfig`，管「物品形态容器**借**宿主锚点」）关闭时，
**借来的锚点条目（`HostRef.hostSlot() ≥ 0` = 物品形态活背包，无论宿主是玩家 / 方块 / 实体）的
工具外显一并取消**——悬浮模型、记忆射线、背后环都不画（`LivingToolModelRenderer` ③ /
`LivingToolRayRenderer#renderContainerHosts` 按 `hostSlot ≥ 0 && !开关` 跳过）。
对齐活信标口径：功能关 ⇒ 光束消失。
宿主自己的直接内容（方块容器 / 实体容器 / 末影箱直存，`hostSlot = -1`）不借位置、**不受此开关** ⇒ 照常渲染
（D-container-25：自己的位置直接用，借来的位置才要开关；末影箱直存按玩家宿主上报但 `hostSlot = -1`）。

- K2 上报**不**受此门控制（2026-10-27 定）：客户端算辅助挖掘速度（2026-12-20 起随身工具
  一视同仁逐把相加，取消 2026-10-27「背包只取最高」）
  需要知道背包里有哪些工具 ⇒ 上报照常、只关渲染。
- 🔴 **被动辅助（挖掘 / 攻击）不受此门控制**（2026-10-29 真机发现并确认）：
  辅助**不用锚点** —— 起点是挥刀者眼睛（`LivingToolAssist` / `LivingWeaponAssist`，
  实体宿主同理，见 D-container-25），走的是「随身携带 = 物品栏顶层 + 已活化容器内容 + 末影箱」
  （`CarriedLivingItems`，玩家；物品栏 / 活背包 / 末影箱一视同仁逐把相加，2026-12-20）或实体容器逐槽
  （`EntityContainers` 准入，宿主侧）判据，
  它们不读 `tool_and_weapon`。⇒ 开关关 = **主动模式停 + 外显消失，但背包里的活武器照样补刀、
  活工具照样加速挖掘**（观感：看不见，但还在打 / 还在变快）。
  📌 要真关必须**同时**改两处：`CarriedLivingItems`（消费侧，服务端不展开容器内容）+
  `LivingToolFunction#reportHostTools`（生产侧，物品形态宿主不再上报 K2）——
  只关服务端会让客户端预测的挖掘速度高于服务端 ⇒ **方块破坏回弹**（2026-10-27 踩过）。
  **2026-10-29 用户定：暂不改，只记录**（开关的语义目前是「借不借宿主位置」，不是「干不干活」）。
- **已知局限**：活背包放进**方块容器**（箱子）时，其内容经宿主锚点上报为方块宿主
  ⇒ 开关关时这类背包里的工具模型仍渲染（判据是宿主种类，判不出"包在箱子里"）。
  根治需 K2 条目带「功能休眠」标志（协议变更），暂不做（见 TODO）。

---

## 7. 设计定案索引

设计定案编号索引（代码注释中的 `L*` / `A3` 以此为准；含后续修订口径）：

| 编号 | 定案 |
|---|---|
| `L1/L2/L15` | 存**完整偏移向量**（不归一化、不加余量、不改中心），忠于原版射线 |
| `L3/L14` | 射线起点：玩家眼睛 / 容器方块中心 / 掉落物位置 |
| `L4` | 蹲下记 **`Block`**（不是 `BlockState`）—— 去皮后天然停止 |
| `L5` | 工具 `maxStackSize=1`，记忆整堆叠共享，不做按堆叠倍增 |
| `L6` | `FakePlayer` + `gameMode.destroyBlock()` |
| `L7` | 有方块就挖，没方块就停 |
| `L8` | 交互记忆同 `L7`；类型不匹配即停 |
| `L13/L17/L18` | 左键/右键 **`MISS`** 清对应记忆；取消活化清全部组件 |
| `L21` | 进度存 DataComponent `{targetPos, startTick}`（重算式，写入量小） |
| `L23` | 目标变了 → 进度重置 |
| `L24-L26` | FakePlayer；主人 UUID；按（维度,主人）缓存共享 |
| `L25` | 有主人用主人 UUID，无主人（未来自动活化）用自定义 UUID |
| `L27` | `gameMode.tick()` 是空的 → **必须自己推进进度**；时间源用世界轴 |
| `L28` | 每次使用前 `setOnGround(true)`，否则速度 `/5` |
| `L36` | 模拟**完整操作**，补上挥击前置事件 |
| `L37` | 左键命中实体 → 攻击（为将来活剑铺路） |
| `L39` | 录制必须排除假玩家 |
| `L40` | 逐格扫描 + 黑名单（不用 clip） |
| `L42` | 极短记忆允许挖宿主 |
| `F3` | 损坏即消失（最原版） |
| `K30` | 悬浮渲染**不用实体**，纯客户端 `RenderLevelStageEvent` |
| `L19` | 射线**可视化**暴露偏差，不替玩家做浮点余量兜底（§0 规则 4） |
| `L20` | **修订**：手持始终显示射线；非手持才受 F3+B；容器形态另受 `GameplayConfig.toolAndWeaponUsesHostAnchor()` 门（原「仅 F3+B」已过时，见 `LivingToolRayRenderer`） |
| `L48` | **修订**：仅容器形态由服务端同步命中布尔、客户端不自算；玩家 / 掉落物形态仍本地 `clip` + `RayTuning.transform` |
| `A3` | 无记忆活工具在背后环辅助挖掘 / 攻击；**后续修订**：已有 `PlayerAssistHarvestMixin`（非零 mixin）、活背包内容纳入、速度「一视同仁逐把相加」（2026-12-20 取消 2026-10-27「背包取最高」） |

---

## 8. 实现文件与注册点

### 8.1 文件清单

```
src/main/java/com/qiqi/li/living/domain/tools/
├── LivingToolMemory.java            记忆组件（含 RayMemory）
├── LivingToolProgress.java          进度组件
├── LivingToolRecorder.java          录制器（两条事件通道）
├── LivingToolFakePlayer.java        假玩家（主人 UUID 技巧）
├── LivingToolFakePlayerCache.java   按（维度,主人）缓存
├── LivingToolReplay.java            回放核心（扫描 / 进度 / 破坏）
└── LivingToolFunction.java          挂进容器 tick 管线

src/main/java/com/qiqi/li/client/render/
└── LivingToolRayRenderer.java       记忆射线可视化（L19/L20，纯客户端）

src/main/java/com/qiqi/li/living/container/
└── ItemEntityContainerContext.java  掉落物包装成单栈容器（L-f）

src/main/java/com/qiqi/li/living/domain/tools/
├── LivingToolHostSync.java          服务端：收集活跃容器 + 定向广播（K2）
└── LivingToolHostClientCache.java   客户端缓存（K2）

src/main/java/com/qiqi/li/network/
└── LivingToolHostPacket.java        S2C：近处容器里的活工具清单（K2）
```

### 8.2 注册点

| 位置 | 内容 |
|---|---|
| `LivingItemManager` | 3 个 DataComponent + `getToolMemory/setToolMemory`、`getToolProgress/setToolProgress`、`getToolOwner/setToolOwner`（⚠️ `setLiving(stack, living, owner)` 重载已于 2026-10-04 **删除** —— owner 改由 `LivingToolFunction#onActivated` 写，`setLiving` 退回「只翻标记」的原语） |
| `LivingItemManager.clearLivingData` | 移除 `LIVING_TOOL_MEMORY` / `LIVING_TOOL_PROGRESS` / `LIVING_TOOL_OWNER` |
| `LivingItem` 构造函数 | `NeoForge.EVENT_BUS.register(LivingToolRecorder.class)` |
| `LivingItem.commonSetup` | `LivingItemManager.registerFunction(new LivingToolFunction())` |
| `LivingItem.onServerStopped` | `LivingToolFakePlayerCache.clear()` |
| `LivingToolFunction.onActivated` | 记录主人 UUID + 名字显示缓存（2026-10-04 起，原先在 `LivingTagPacket`） |
| `LivingItem.onRegisterPayloadHandler` | `playToServer(ToolMemoryClearPacket...)` |
| `LivingItemInputHandler`（客户端） | `onLeftClickEmpty` → 发 `ToolMemoryClearPacket` |
| `ServerPacketHandler.handleToolMemoryClear` | 清记忆 + `broadcastChanges()` |
| `network/ToolMemoryClearPacket.java` | 新增 C2S 包（`LeftClickEmpty` 单端，必须客户端发起） |
| `LivingItemClient.onRenderLevelStage`（客户端） | `LivingToolRayRenderer.render(event)` —— 记忆射线可视化（`L19` / `L20`：手持始终显示，非手持受 F3+B） |

---

## 9. 踩坑记录

### 9.1 活工具自己录自己（2026-09-19 实测）

**症状**：回放一次后方向越飘越偏，最终变成**垂直向下一直挖**。

**根因**：`FakePlayer` **是 `ServerPlayer` 的子类**，录制器的 `instanceof ServerPlayer`
检查挡不住它 → 活工具把「自己挖的这一次」录成了新记忆，覆盖掉玩家录的。

**修法**：

```java
player instanceof ServerPlayer && !player.isFakePlayer()
```

### 9.2 clip 起点在方块内 → 挖掉容器（2026-09-19 实测）

**症状**：活工具放进箱子后把箱子自己挖掉。

**根因**：容器形态射线起点在容器方块内部，`clip` 第一个命中的就是容器。

**失败的修法**："命中后小步前进" —— 起点在方块内时**命中点也在方块内**，
0.05 步长 × 4 次 = 只走 0.2 格，**没走出容器那一格**（半格就 0.5）。

**最终修法**：改为**沿射线逐格扫描 + 黑名单**（§5.1），顺带删掉
`clip` / `clipSkipping` / `exitHost` 三个补丁方法。

### 9.3 效率附魔不生效 —— FakePlayer 不 tick（`L46`，2026-09-19 实测）

**症状**：挖掘回放里**效率附魔完全不起作用**，但**材质门槛、精准采集正常**。

这个"一半好一半坏"的现象本身就是线索 —— 说明**走 `getMainHandItem()` 的路径都对，
只有走属性表的失效了**。

**根因**：原版挖掘速度的取值链有一段隐藏依赖：

```java
// Player#getDigSpeed
float f = this.inventory.getDestroySpeed(state);              // ① 背包选中槽 → 工具基础速度
if (f > 1.0F) {
    f += (float) this.getAttributeValue(Attributes.MINING_EFFICIENCY);   // ② 效率附魔走这里
}
```

效率附魔在 1.21 注册为一个**属性效果**（`Enchantments.java` 已核对）：

```java
.withEffect(EnchantmentEffectComponents.ATTRIBUTES,
    new EnchantmentAttributeEffect(
        ResourceLocation.withDefaultNamespace("enchantment.efficiency"),
        Attributes.MINING_EFFICIENCY,
        new LevelBasedValue.LevelsSquared(1.0F),      // 值 = 等级²（效率 III = +9）
        AttributeModifier.Operation.ADD_VALUE))
```

而 `MINING_EFFICIENCY` 属性由 `LivingEntity#collectEquipmentChanges()` 刷新，
它只在 **`LivingEntity#tick()`**（源码 line 2482 `this.detectEquipmentUpdates()`）里被调用。
**`FakePlayer#tick()` 是空实现** → 属性永远不更新 → 加成恒为 0。

**为什么其它都正常**：

| 能力 | 取值路径 | 结果 |
|---|---|---|
| 材质门槛 | `hasCorrectToolForDrops` → `getMainHandItem()` | ✅ 正常 |
| 精准采集 / 时运 | `EnchantmentHelper` 直接读 ItemStack 的 `enchantments` 组件 | ✅ 正常 |
| **效率附魔** | `getAttributeValue(MINING_EFFICIENCY)` ← **属性表** | ❌ **失效** |

**修法**：原版 `detectEquipmentUpdates()` 是 `private`，故在 `LivingToolFakePlayer#equipTool()`
里**复刻它内部的摘除 / 装配两段逻辑**（仅限主手槽，用公开的 `ItemStack#forEachModifier`）：

```java
public void equipTool(ItemStack stack) {
    removeEnchantmentModifiers(this.lastEquipped);      // 摘掉上一把留下的（实例跨工具共享）
    this.setItemInHand(InteractionHand.MAIN_HAND, stack);
    addEnchantmentModifiers(stack);                     // 加上这把附魔提供的
    this.lastEquipped = stack;
}
```

⚠️ **必须成对摘除**：`LivingToolFakePlayer` 实例按「维度 + 主人 UUID」缓存并**跨工具共享**
（`L26`），只加不摘会让多把工具的修饰符**叠加**。

### 9.4 其他易错点

| 坑 | 说明 |
|---|---|
| `isSimulated()` | 不过滤会重复录制交互记忆 |
| `setOnGround(true)` | 漏了挖掘速度变 1/5，且不易察觉 |
| 时间源 | 用 `gameMode.gameTicks` 会因 tick 空实现而永远是 0 |
| 写回容器 | 不写回则客户端看到的还是旧耐久 |
| 装备属性 | 物品附魔给的属性修饰符**不会**自动生效（见 §9.3） |
| 破坏裂纹 | 停止挖掘时**必须自己清**（原版靠 `gameMode.tick()` 收尾，见 §9.5 的 `L47`） |
| 实体坐标 | `Entity#position()` 是包围盒**底部**，不是中心；起点取错会让"只挖底面"（见 §9.6） |
| 扫描判据 | `isEmptyBlock()` 判 `isAir()`，**水不是空气**；非满高方块（半砖）会让起点落在方块内（见 §9.7） |

### 9.5 为什么 `FakePlayer#tick()` 是空的 —— 以及我们为它付的代价

**两层空实现，都不是偶然**：

| 层 | 位置 | 作用 |
|---|---|---|
| ① | `FakePlayer.FakePlayerNetHandler#tick()` | 服务端驱动玩家 tick 的入口是 `ServerGamePacketListenerImpl#tick()` → `this.player.doTick()`。它空了 → **FakePlayer 根本不在服务器的 tick 循环里** |
| ② | `FakePlayer#tick()` | 第二道保险：即使有人手工调 `tick()`，也是空转 |

**为什么这么设计** —— NeoForge javadoc 原文：
*"A basic fake server player implementation that can be used to **simulate player actions**."*

> FakePlayer 是 **「`Player` 参数」的载体**，不是世界里的实体。
> 它的用途是被当作参数传给原版方法（`getDestroyProgress` / `useOn` / loot context / 权限判定），
> **用完即弃**。

**真 tick 了，对它是负担甚至有害**：

| tick 里的动作 | 后果 |
|---|---|
| `ServerPlayer#doTick` 遍历背包对 `ComplexItem` 发 `getUpdatePacket` | 空转（`send()` 是空实现），白跑 |
| `containerMenu.broadcastChanges()` | 同样空转，且它的菜单是构造出来的假菜单 |
| `LivingEntity#collectEquipmentChanges()` → `getChunkSource().broadcast(...)` | ⚠️ **会给附近玩家广播"假玩家"的装备变化** |
| `aiStep()` 物理 / AI | 没有客户端输入 → 可能乱动 |
| 血量 / 饥饿 / 经验 / 成就 / 药水效果 | 全是白跑 |

**⭐ 与我们架构的冲突**：上述设计前提是「**用完即弃**」。
而 `L26` 让 FakePlayer **按「维度 + 主人 UUID」缓存、跨工具共享**，
变成了**长生命周期**对象 —— 于是"不 tick"从"无所谓"升级成**坑源**：
它身上那些本应由 tick 维护的状态，**永远不会刷新**。

**已经踩到的四个坑，其实是同一件事的四种表现**：

| 需要 tick 维护的状态 | 症状 | 编号 |
|---|---|---|
| 装备属性（`MINING_EFFICIENCY`） | 效率附魔失效 | `L46` |
| `onGround` | 挖掘慢 5 倍 | `L28` |
| 破坏进度（`gameMode.tick()`） | 进度不推进 | `L27` |
| **破坏裂纹的清除** | 停止挖掘时无人清 → **裂纹永久残留** | `L47` |

> ⭐ **2026-09-30 口径翻转**：随着活武器演进（手持 buff / 技能冷却 / 蓄力型），
"完全不 tick" 的代价已超过收益 ⇒ `LivingToolFakePlayer#driveWielderTick` 现在按
game tick 去重**驱动真链**（`super.tick()`，物理钉住、不进世界）。上述四个坑中
装备属性（L46）由原生装备刷新接管；L27/L47/L28 的挖掘侧补丁**保留**
（`gameMode.tick` 的破坏进度与裂纹收尾仍不在真链里，见源码 `ServerPlayerGameMode#tick`）。
代持 tick 两行退役（由真链的 `inventory.tick` / `cooldowns.tick` 接管），详见 §5.7。

#### ⚠️ 破坏裂纹为什么必须自己清（`L47`）

原版 `ServerPlayerGameMode#tick()` 里有一段收尾：

```java
} else if (this.isDestroyingBlock) {
    BlockState s = this.level.getBlockState(this.destroyPos);
    if (s.isAir()) {
        this.level.destroyBlockProgress(this.player.getId(), this.destroyPos, -1);  // ← 清裂纹
        ...
    }
}
```

**FakePlayer 不 tick ⇒ 这段永远不跑。**

裂纹的客户端渲染（`LevelRenderer`）有两点值得注意：

1. 它是 **10 张固定纹理**（`destroy_stage_*`），渲染时**不检查那个位置现在还是不是方块** ——
   所以方块没了，裂纹照样画。
2. 它按 **`breakerId`（实体 id）** 索引（`destroyingBlocks` 是 `Map<Integer, BlockDestructionProgress>`）。

⭐ **第 2 点让问题被放大**：`LivingToolFakePlayer` 是按「维度 + 主人」**共享**的，
同一个主人的所有活工具**共用一个 `breakerId`** —— 一旦某个工具停止挖掘却不清裂纹，
就**再也没人会覆盖它**，那片裂纹永久留在世界上。

**修法**：`replayDig` 的**每一条「停」的路径**都走 `stopDigging()`（清裂纹 + 复位进度）：

| 停止原因 | 位置 |
|---|---|
| 无挖掘记忆 | `ray == null` |
| 路径上没有可挖方块（`L7`） | `target == null` |
| 类型不匹配（`L8`，如去皮后） | `!ray.matches(...)` |
| 换成新目标（`L23`） | `freshStart && previous != null` |
| 被模组 / 保护插件取消 | `onLeftClickBlock(...).isCanceled()` |
| 挖不动（基岩 / 硬度 -1） | `perTick <= 0` |

另有一处**写回侧的坑**：`held` 是「写进度之后」才 `copy()` 的副本，
完成破坏时只清了 `tool` 的进度 ⇒ 写回槽位的那份**带着残留进度**，
下一 tick 会误判为「已经挖了很久」而**瞬间破坏**（无裂纹动画）。
故完成破坏时必须 `setToolProgress(held, null)` 一并清掉。

**结论**：**我们只要 FakePlayer 的「身份」，不要它的「行为」** ——
保持不 tick、按需手工补状态，是正确取舍（让它真 tick 会引入上表那些副作用）。

**实践准则**：今后凡是从 `Player` / `LivingEntity` 读到的、**依赖 tick 刷新**的状态，
都必须先确认"它会不会自己更新"；不会的就要在统一入口里手工补。
建议把「定位 + `setPos` + `setOnGround` + `equipTool`」收拢成**一个装配方法**，
避免以后再需要补第四项时漏掉某处 —— 散落的 setter 是这类 bug 的温床。

---

### 9.6 掉落物射线起点取错 → 只挖底面（`L14=d` 修订，2026-09-19 实测）

**症状**：活工具丢在地上后，射线永远指向**所站的那块方块**（底面）。

**根因**：`Entity#position()` 返回的是碰撞箱的**底部** ——
`EntityDimensions#makeBoundingBox` 构造的是 `new AABB(x-f, y, z-f, x+f, y+height, z+f)`，
`y` 就是**底边**。掉落物落地后这个点**正好贴着脚下方块的上表面**，
而回放的逐格扫描从 `t=0` 开始 ⇒ 第一个格子就命中自己站的那块方块。

**修法**：改用 `getBoundingBox().getCenter()`（抬高 0.125 格），
并提取为 `ItemEntityContainerContext#rayOrigin(ItemEntity)` 作为**单一真源** ——
服务端回放与客户端渲染**共用**，保证"画出来的线"和"实际挖的地方"永远一致。

**教训**：**`Entity#position()` 是包围盒底部，不是中心。**
凡是要"从实体出发"的位置，都得先想清楚该取哪个点（眼睛 / 中心 / 底部），
而且**两端必须共用同一个取法** —— 否则会出现"可视化是对的、挖掘是错的"这种最难查的不一致。

### 9.7 站在半砖上 / 泡在水里 → 不挖（2026-09-19 实测，含一次诊断修正）

两个现象都表现为"**射线看起来没问题，但就是不挖**"，但**根因不同**。

#### ① 半砖 —— 服务端用「格子级」判据，客户端用「形状级」

| | 判据 | 结果 |
|---|---|---|
| **客户端渲染**（`level.clip`） | 射线 × **方块形状**求交 | 半砖形状只占下半 ⇒ 射线从它**上半的空气部分**穿过 ⇒ **穿过** ✅ |
| **服务端回放**（`scanForTarget`） | 格子是否 `isEmptyBlock` | 半砖那格**不是空气** ⇒ **命中** ❌ |

⇒ 分歧就在这里：**"画出来的线是对的，挖的时候却卡在半砖上"**。
用户反馈"我看射线没有在半砖内部呀"，指的正是这个 ——
**视觉上起点确实在半砖上方的空气里**（半砖模型只占下半），
但它在**格子层面**属于半砖那一格。

**修法**：`scanForTarget` 补上**形状求交**，与客户端 `clip` **同源**：

```java
// 只有射线【真的穿过该格的形状】才算命中
if (level.getBlockState(current).getShape(level, current).clip(from, to, current) == null) {
    continue;
}
```

> 📌 **一次诊断修正**：初版把原因归为"起点落在半砖方块内 ⇒ 掉落物缺少黑名单"，
> 并加了"把起点所在格当宿主跳过"的补丁。用户指出"射线没有在半砖内部"之后重新分析，
> 才定位到真正的分歧是**判据粒度不同**（格子 vs 形状）。
> **补丁已撤** —— 直接跳过整格会漏掉那一格里真正的目标；
> 形状求交既精确、又与客户端一致。
>
> ⭐ **教训**：**"可视化"与"判定"必须共用同一套判据。**
> 客户端用 `level.clip`（形状级），服务端用逐格 `isEmptyBlock`（格子级），
> 两者天然会分叉 —— 这类 bug 的表现就是"看的和做的不一样"。

#### ② 泡在水里 —— `isEmptyBlock()` 判的是 `isAir()`

**根因**：`Level#isEmptyBlock(pos)` 等价于 `state.isAir()`，而 **水方块不是空气**。
掉落物浮在水面 / 沉在水下时，射线立刻命中水；穿水时也会被水体挡住。

**修法**：扫描的"可穿过"判据从「非空气」升级为「**非空气、且非纯流体**」：

```java
private static boolean isOpenSpace(ServerLevel level, BlockPos pos) {
    BlockState state = level.getBlockState(pos);
    if (state.isAir()) return true;
    // 判据用「有流体【且】无碰撞箱」，而不是「有流体」——
    // 否则会误伤充水方块（waterlogged 台阶 / 楼梯），那些应当是可挖目标
    return !state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
}
```

`replayDig` / `replayUse` **共用** `scanForTarget`，一处改动两边生效；
`L42`（允许挖宿主自己）的判据也一并换成 `isOpenSpace`（否则会去挖水）。

---

## 10. 验证清单

**挖掘回放**（2026-09-19 全部实测通过）：

- [x] 手持活工具挖方块 → 记忆录下
- [x] 放入箱子 → 自动重放，方向稳定
- [x] 不会挖掉宿主容器
- [x] 方块上有原版破坏裂纹
- [x] 通过控制录制距离可控制回放距离
- [x] 蹲下录制的类型约束生效（去皮/耕地后自动停止）
- [x] 材质门槛（活铁镐挖黑曜石**不掉**东西）
- [x] 精准采集 / 时运生效
- [x] 耐久消耗与损坏消失（`F3`）
- [x] 极短记忆（挖头顶）会挖掉宿主（`L42`）
- [ ] **效率附魔影响速度** —— 曾失效，`L46`（§9.3）修复后**待复测**

**交互回放 / 清除**（2026-09-19 实测通过）：

- [x] 手持活斧子右键原木去皮 → 记忆录下
- [x] 放入箱子 → 自动对同位置去皮
- [x] 去皮后 Block 改变 → 自动停止（不反复触发）
- [x] 左键空气 → 清挖掘记忆
- [x] 右键空气 → 清交互记忆
- [x] 取消活化 → 全部组件被清

**掉落物形态**（`L-f`，2026-09-19 实测通过）：

- [x] 把活工具丢在地上 → 它会继续按记忆回放
- [x] 掉落物移动 → 射线起点跟随移动（`L10=a`）
- [x] 破坏成功后耐久正确扣减并同步到客户端
- [x] 工具挖到耐久耗尽 → 掉落物消失

**容器形态同步**（`K2`，待实测）：

- [ ] 把活工具放进箱子 → 不开 GUI、只按 F3+B → 应看到射线从**箱子中心**射出
- [ ] 走远超过 32 格 → 射线消失（半径定向）
- [ ] 走回来 → 射线重新出现
- [ ] 把活工具取出放进背包 → 容器那条射线消失（整体替换机制）
- [ ] 换维度 → 不残留上一个维度的射线
- [ ] 退出存档再进另一个 → 不残留（登录时清缓存）
- [ ] 大箱子（两格）→ 射线从第一格中心射出，且不会挖掉箱子自己

**射线扫描的边界场景**（2026-09-19 实测通过）：

- [x] 掉在**半砖 / 台阶**上 → 正常挖（`L14=d` 起点取碰撞箱中心 + §9.7 形状求交）
- [x] 掉进**水里** → 正常挖（§9.7 的 `isOpenSpace`）
- [x] 掉在普通满高方块上 → 回归正常
- [x] 站在半砖上、录"挖脚下"的短记忆 → 能挖到半砖
- [x] 活工具挖到一半、方块被人挖走 → **破坏裂纹立刻消失**（`L47`）

**记忆「难得易忘」规则**（`L43` / `L44` / `L45`，2026-09-19 实测通过）：

- [x] 挖完一个方块 → 记忆形成
- [x] 挖完后**不松手**、顺势挖下一个一下 → 记忆**保留**（`L44` 保护期）
- [x] 挖完后隔一会儿再轻点别的方块 → 记忆被清除（`L43`）
- [x] 右键没交互成（如对着石头右键）→ 交互记忆被清除
- [x] 狭小空间内右键 → 交互记忆仍能清掉（不再被 `isRayMiss` 卡住）
- [x] 放入箱子后**立即**去皮，无 0.5 秒延迟（`L45` 去掉限流）

---

## 11. 待实现

| 项 | 说明 |
|---|---|
| ~~`L-f` 掉落物形态~~ | ✅ **已实现**（2026-09-19），见 §11.4 |
| **`L37` 实体攻击** | 左键命中实体时攻击（为活剑铺路） |
| ~~`L19/L20` 射线可视化~~ | ✅ **已实现**（2026-09-19），见 §11.3 |
| ~~`K` 组悬浮渲染~~ | ✅ **已实现**（射线侧 2026-09-19 / **辅助环侧 2026-09-21**），见 §11.5、§11.8 |
| ~~联机可见性（待机环）~~ | ✅ **已实现**（2026-09-21），见 §11.9 |
| **联机可见性（挖掘环 / 射线）** | ⏳ 待做 —— 需要额外广播"他正在挖哪一格"（`LivingToolAssistState` 目前是各机器本地记录） |

### 11.1 已实现：交互记忆回放（2026-09-19）

`LivingToolReplay#replayUse` —— 只调工具自身的 `ItemStack#useOn`（去皮 / 耕地 / 铺路等 `ItemAbility`），
**不调**方块的 `useItemOn`（避免活工具去开门、开箱子）。

**不节流**（`L45`）—— 曾按「每 10 tick 至多尝试一次」限流，但 `now % N == 0` 的**取模对齐**
会让<b>首次交互最多等 0.5 秒</b>，手感很迟钝。改为每 tick 尝试，靠**天然终止**限速：
原版 `ItemAbility`（去皮 / 耕地 / 铺路）都会**改变方块**，下一次扫描到的已不是同一个方块
（记住类型时 `matches` 直接失败，未记类型时 `useOn` 返回 PASS），于是自动停下。

### 11.1.1 记忆保护期（`L44`）—— 防止「惯性误触」清空

**问题**：玩家挖完一个方块后往往**来不及松开左键**，准星顺势落到下一个方块上。
服务端会收到 `LeftClickBlock(START)`，按 `L43` 的规则就把**刚录好的记忆清掉了**。

**解决**：写入记忆后进入 **1 秒（20 tick）保护期**，期间任何清除入口一律跳过。

| 写入记忆的时机 | 开启保护期 |
|---|---|
| `BlockEvent.BreakEvent`（挖完） | ✅ |
| `BlockEvent.BlockToolModificationEvent`（去皮 / 耕地） | ✅ |

| 清除入口 | 是否受保护期约束 |
|---|---|
| `LeftClickBlock(START)`（左键点方块） | ✅ |
| `RightClickItem`（右键没交互成） | ✅ |
| `ServerPacketHandler#handleToolMemoryClear`（左键空气） | ✅ |

实现：静态 `Map<UUID, Long> LAST_RECORD_TICK`（服务端内存态），
在 `PlayerLoggedOutEvent` / `ServerStoppedEvent` 清理（同 `LivingMapEventHandler` 的既有惯例）。

### 11.2 已实现：清除记忆（`L13` / `L43`）

⭐ **核心口径：「记忆难得易忘」—— 只有完整操作才留下记忆，半途而废就忘却。**

| 事件 | 结果 | 通道 |
|---|---|---|
| **左键开始挖方块**（`LeftClickBlock` action=`START`） | ❌ **清除**挖掘记忆 | 服务端事件 |
| **左键挖完**（`BlockEvent.BreakEvent`） | ✅ **记录**挖掘记忆 | 服务端事件 |
| **左键空气**（`LeftClickEmpty`） | ❌ **清除**挖掘记忆 | **需网络包**（见下） |
| **右键交互成功**（`BlockToolModificationEvent`） | ✅ **记录**交互记忆 | 服务端事件 |
| **右键没交互成**（`RightClickItem`） | ❌ **清除**交互记忆 | 服务端事件 |
| **取消活化** | 移除全部活工具组件 | `clearLivingData` |

**左右键规则完全对称**：完整操作 → 记录；不完整操作 → 清除。

于是「轻点一下方块」= 清除、「完整挖完」= 形成记忆，语义天然成立。

#### ⚠️ 两个已踩的坑

**① `RightClickItem` 不要加"是否命中空气"的过滤**

`RightClickItem` 在"命中方块但交互 PASS"时也会触发，而**这是正常情况** ——
在狭小空间里玩家根本无法对着空气右键。
若要求 `hit.getType()==MISS` 才清除，会导致交互记忆**永远清不掉**。
判据就是「这次右键没产生任何有效交互」。

**② 服务端的 `LeftClickBlock` 只在开始/结束时触发，不是每 tick**

`PlayerInteractEvent.LeftClickBlock.Action` 有三个值（源码注释已确认）：

| 值 | 含义 |
|---|---|
| `START` | 首次左键点在方块上 ← **用这个** |
| `STOP` | 方块被**挖完** |
| `ABORT` | 中途松手 / 换了目标（= 没挖完） |

#### 包链路（仅左键空气需要）

`LeftClickEmpty` **只在客户端触发** —— NeoForge 注释原文：
*"The server is not aware of when the client left clicks empty space, you will need to tell the server yourself."*

```
LivingItemInputHandler.onLeftClickEmpty（客户端，且确有记忆时才发）
  → ToolMemoryClearPacket
  → ServerPacketHandler.handleToolMemoryClear
  → 清记忆 + broadcastChanges()
```

---

### 11.3 已实现：记忆射线可视化（`L19` / `L20`，2026-09-19）

`client/render/LivingToolRayRenderer` —— 把"活工具打算挖 / 交互哪里"画给玩家看。

**为什么需要它**：记忆是一条「纯净射线」（§2.2）。若它擦着两格方块之间的缝隙过去，
回放时会 `MISS`。我们**不做浮点余量兜底**，而是把它**画出来** ——
玩家一眼看出偏了，重录一条即可。（设计原则：给玩家「信息与手段」，而不是在代码里兜底。）

| 项 | 结论 |
|---|---|
| 接入点 | `RenderLevelStageEvent` @ **`AFTER_ENTITIES`** —— 地形与实体深度已写入，线会被**正确遮挡** |
| 显示时机 | **手持 → 始终显示**；其余宿主（背包非手持槽 / 掉落物）→ 仅在 **F3+B** 时显示。<br>⚠️ `L20` 于 2026-09-19 **修订**：手持正是"玩家正在操作、最需要确认记忆方向"的时刻，不该被开关挡住。<br>开关读 `shouldRenderHitBoxes()`，纯客户端、无需同步 |
| 手持判定 | 用 **引用相等**：`Player#getMainHandItem()` 最终就是 `Inventory#getItem(selected)`，同一个 `ItemStack` 对象 —— 比反查槽位索引可靠 |
| 颜色 | 挖掘记忆（左键）= 橙红；交互记忆（右键）= 青蓝 |
| 命中与否 | 本地 `clip`：**命中 → 画到命中点（alpha 1.0）**；**落空 → 画到终点（alpha **0.7**）** ← 稍淡即"这条线落空了"的信号 |
| ⚠️ "落空"是常态 | 记忆录的是「眼睛 → 方块表面」的偏移。玩家录完只要挪动一步，眼睛位置就变 ⇒ 射线终点偏移 ⇒ **本来命中的记忆也会落空**。故落空的线仍须清晰（初版 alpha 0.25 实测太淡）。<br>📌 也解释了为什么"擦缝 MISS"不必靠代码兜底：**可视化本来就把这件事摆给玩家看了** |
| 正在挖时 | **不画** —— 原版 `destroyBlockProgress()` 已自动显示破坏裂纹（零渲染代码） |
| 画法 | **垂直于视线的四边形「光带」**：`RenderType.debugQuads()`（纯色 / 无纹理 / 支持透明 / 双面可见），顶点 `addVertex(pose,…).setColor(…,…,…,…)` |
| 粗细 | 半宽 = `clamp(相机到线段中点距离 × 0.0025, 0.015, 0.15)` ⇒ **屏幕上的粗细大致恒定**（≈4px @1080p/FOV70） |
| ⚠️ 为什么**不**用 `RenderType.lines()` | **OpenGL core profile 下很多驱动只保证 1.0 像素线宽**，调 `LineStateShard` 也可能没效果（实测偏细）。画光带则宽度完全自控、**跨驱动一致** |
| 横向轴 | `dir × (camera - mid)` ⇒ 光带平面始终"侧对"玩家，任何角度看都是条粗线；退化时（视线与线平行）回退到世界 Y / X 轴 |
| 坐标 | 事件给的 `PoseStack` 已是**相机相对**，只需 `translate(origin - cameraPos)` |
| 裁剪 | 距离 ≤ 32 格 + `Frustum#isVisible(AABB)` |
| flush | 画完**必须** `bufferSource.endBatch(RenderType.lines())`，否则不保证本帧画出来 |

**各宿主的射线起点**（必须与回放侧一致）：

| 宿主 | 起点 | v1 状态 |
|---|---|---|
| 玩家（背包 / 主手 / 副手） | 眼睛（`L3=a`） | ✅ |
| 掉落物 | **碰撞箱中心**（`L14=d`） | ✅ |
| **方块容器** | 容器方块中心（`L14=a`） | ✅ 由 `K2` 的 S2C 包提供（不开 GUI 时客户端拿不到箱子内容） |

> 背包形态不需单独处理主手/副手：`Inventory#getContainerSize()`（41）已含快捷栏与副手。

#### ⚠️ `L47` → `L48`：客户端不自算命中，改由服务端给 target（2026-09-19）

**`L47` 的坑**：容器形态起点是**方块中心**（`L14=a`），`level.clip` **一出发就命中宿主自己的
OUTLINE**，`tip ≈ origin` ⇒ **光带长度为 0**。
症状：挖掘功能完全正常，但 F3+B 下什么都看不到 —— 只有切旁观模式**穿进箱子内部**才看得到一个小点。

⭐ **为什么服务端没这个问题**：`scanForTarget` 用「黑名单 + 逐格扫描」，天然跳过宿主。
所以**只有渲染被自己的家卡住了**。

**第一版修法（走了弯路）**：在客户端**复刻**服务端的判据（`scanOutOfHost` 步进扫描）。
表面修好了，却立刻引出三处新分歧 —— 宿主范围（大箱子是两格）/ 流体 / 形状求交，
而且**永远追不齐**（判据要维护两份，必然逐步走偏）。

**⭐ `L48` 定案：客户端根本不自算，而且要的东西越少越好。**

服务端 `resolveDigTarget` / `resolveUseTarget` 判定后，**只同步一个布尔**
（`LivingToolHostPacket.ToolRay` 的 `digLanded` / `useLanded`）。
客户端画的是**记忆射线本身** `origin → origin + offset`（**恒定**），布尔只用来选透明度。

| | 客户端重算 | 服务端给结论（采用） |
|---|---|---|
| 判据份数 | 2 份，必然走偏 | **1 份** |
| 起点 | 被迫推到方块外（**从边缘发射**） | 就是**中心**（`L14=a`，诚实） |
| 终点 | 客户端推演 | `origin + offset`（**恒定**） |
| 命中判定 | 客户端猜 | **权威布尔** |
| `L47` 类 bug | 会发生 | 不可能 |

⚠️ **中途走过的弯路（值得记住）**：定案后我又把终点画到了目标方块中心
（同步 `BlockPos` 而非布尔），结果**射线跟着目标跳** —— 挖完一格就跳下一格。
表面看是"更精确"，实际背离了 `L19`「把记忆画出来、让玩家看出偏没偏」的初衷：
**一条会跳的线根本看不出偏没偏**。用户连追两次（"根本不需要呀" → "客户端渲染根线要算什么交点"）才拆干净。

**射进方块的那一段不需要我们处理** —— `AFTER_ENTITIES` 阶段地形深度已写入，
**深度测试免费把它挡掉**，视觉上照样"停在表面"。

**为什么只改容器形态**（用户拍板）：容器是**静止**的，同步结果零成本；
玩家 / 掉落物会**高速运动**，本地重算才能零延迟跟上手 —— 且它们起点在空气中，
`clip` 本来就是对的，不必动。

**残留**：`L42`（挖自己的家）时 `target` = 宿主自己 → 画出来是极短的线。
这是**真实情况**（它确实在挖自己），属于诚实呈现；若要更易读，可改成高亮宿主方块轮廓。

⭐ **顺手为 `K` 组铺好了地基**：本节建立的正是悬浮渲染要用的**全套底层能力** ——
`RenderLevelStageEvent` 接入、相机相对坐标、**满亮光照**与深度处理、距离 / 视锥裁剪。
`K` 组此后只需在这个骨架上加「模型 + 动画」，不必再趟一遍渲染管线的坑。

---

### 11.4 已实现：掉落物形态（`L-f`，2026-09-19）

**做法：把掉落物包装成「单栈容器」**，复用现成的 `processContext` 管线 ——
**没有第二套平行回放实现**。

```
LivingItem.onServerTick
  ├── processContainer(玩家背包)           → SimpleContainerContext
  ├── processLevelContainers(区块方块实体)  → SimpleContainerContext
  └── processEntityContainers(实体)          → ItemEntityContainerContext（新）
                    ↓
        ContainerLivingItemHandler.processContext（同一条）
                    ↓
        LivingToolFunction.tick → LivingToolReplay.replayDig / replayUse（同一套）
```

**为什么这条路能走通**：`processContext` 完全不依赖"方块" ——
凡是 `instanceof SimpleContainerContext` 的分支（红石 / 流体 / 应力 / 相位快照 / tooltip 同步）
对掉落物**自动跳过**，正是我们要的结果。

| 关注点 | 做法 |
|---|---|
| 槽位数 | `getSize() = 1`（`SINGLE_SLOT`） |
| `getBlockPos()` | 默认 `null` ⇒ 回放侧走"掉落物作起点"分支（`L14=d`） |
| 射线起点 | `rayOrigin(entity)` = **碰撞箱中心**（⚠️ **不是** `position()`，见 §9.6）；服务端与客户端**共用**此方法 |
| `getLevel()` | 实体所在世界（FakePlayer 的 `setPos` 与权限判定要用） |
| 写回同步 | `ClientboundSetEntityDataPacket`（掉落物没有容器菜单） |
| 扫描方式 | 遍历 `ServerLevel#getAllEntities()`，`instanceof ItemEntity` + `isLivingTool` |

#### ⚠️ 同步的坑：必须"先置空再写回"

`ItemEntity` 的物品走 `SynchedEntityData#set`，内部按 `equals` 判重；
自定义 DataComponent 的变更不一定能被检出（与容器侧 `ContainerSync` 同一原因）。
所以 `syncSlotToClients` 里先 `setItem(EMPTY)` 再 `setItem(stack)` ——
**保证一定被标脏**，再用 `packDirty()` 打包广播。
两次赋值发生在同一 tick、客户端只会收到最终值，无副作用。

#### ⚠️ 只处理活工具，不处理全部活物品

其它活物品的功能类都假定自己有方块坐标（从 `getBlockPos()` 取），
扔进掉落物上下文会拿到 `null`。要让更多活物品支持掉落物形态，
得先给 `LivingItemFunction` 加**宿主能力声明** —— 不在 `L-f` 范围内。

#### ⚠️ 为什么直接遍历实体、不建索引

`ContainerChunkCache` 那套区块级缓存依赖"方块容器位置稳定"；
掉落物会移动、会被合并、会被卸载，**维护索引失效的成本高于收益**。
`getAllEntities()` 是 O(实体数) 的浅遍历，绝大多数在 `instanceof` 处短路。

---

### 11.5 已实现：悬浮模型 + 动画（`K` 组，2026-09-19）

`client/render/LivingToolModelRenderer` —— 让活工具在世界里「活起来」。

**模型**：直接用活工具**物品本身的 3D 模型**（`ItemDisplayContext.FIXED`；⚠️ 不能用 `GUI`，那是 2D 图标）。

**位置：一切挂在记忆射线上**

| 位置 | 公式 | 说明 |
|---|---|---|
| 待机位 | `origin + dir × d`，`d = 1.5·L/(L+3)` | **双曲饱和**：射线越长待机位越远，但**增长越来越慢且严格有上界 1.5 格** |
| 交互位 | 射线命中方块**表面**的点 | 用方块自身 `VoxelShape` 求交（只做几何细化，不算判定） |

**动画**

| 状态 | 位置 | 动作 |
|---|---|---|
| 待机 | 待机位 | **不动**，朝向射线方向 |
| 挖掘中 | **瞬现**到交互位 | **风车式转圈**，挖越快转越快 |
| 交互 | **瞬现**到交互位 | **缩放脉冲**，不转圈 |
| 干完 | 飞回待机位 | 缓出，**恒定时长**（默认 8 tick，可配）⇒ 距离越远自然飞得越快 |

⭐ **为什么「去」是瞬现**：交互是瞬时动作，飞过去必然"方块都挖完了模型还在半路上"。回程恒定时长就自动满足"距离越远越快"，不需要速度函数。

> 🔧 **动画时长 / 环大小现可在游戏里调（2026-11-26）**：`ToolVisualConfig`（`CLIENT` 型，
> `living_item-tool-visual-client.toml`，与 `TlmClientConfig` 同款模式）暴露 9 项——
> `pulse_ticks`（脉冲时长）、`attack_ring_ticks`（攻击环停留）、`pulse_scale`（脉冲力度）、
> `spin_period_min|max|divisor`（挖掘环转速）、`return_ticks`（飞回耗时）、
> `ring_radius_max|ring_radius_half_saturation`（三种环共用的半径公式）。
> Mod 菜单改完保存即热重载，**不影响玩法、不同步他人**；默认值与改造前的常量逐位一致。
> 🔴 **`attack_ring_ticks` 与 `pulse_ticks` 已拆成两个独立配置**：脉冲状态簿记
> （`LivingToolModelRenderer#pulseWindowTicks`）取两者较大值做冻结钳制与剪枝——
> 只按脉冲时长剪枝的话，把攻击环调长后它会永远停在目标处收不回来（有回归测试钉住）。
> ⚠️ `MAX_DISTANCE=32` **仍是不可调常量**：必须与 K2 同步半径、原版裂纹广播半径一致。

⭐ **为什么自转绕【薄板法线】**：镐子本质上是一块**平面**（T 形薄板）。绕什么轴转，决定了看不看得出在转：

| 自转轴 | 效果 |
|---|---|
| 柄轴 | 对称图形绕对称轴 ⇒ **从侧面几乎看不出来** ❌ |
| T 平面**内**的横轴 | 工具"**横着翻滚**"，姿势别扭 ❌（2026-09-20 实测踩过） |
| **垂直于 T 平面**（薄板法线） | 薄板在自己平面里旋转 ⇒ **任何视角都一眼看出在转** ✅ |

模型空间里柄是 `+Y`、薄板躺在 `XY` 平面 ⇒ **法线恰好是 `Z`**，所以自转就是一个 `Axis.ZP.rotation(spin)`。

⭐ **位置：写在 `rollRad` 的【内侧】、立正的【紧外侧】**：

```java
poseStack.mulPose(Axis.YP.rotation(rollRad));            // 只调"脸朝哪"（相对射线）
poseStack.mulPose(Axis.ZP.rotation(-spinRad));           // 自转：轴 = 立正后的 Z = 板面法线
poseStack.mulPose(Axis.ZP.rotation(MODEL_UPRIGHT_FIX));  // 立正
```

这样自转轴就是「**立正后的 `Z`**」= 板面法线，而且 **相对模型自身恒定** ——
不随 `rollRad`、也不随射线方向改变。

> 📌 **用户澄清（2026-09-20）**：*"这个自转是相对于模型本身的，不是相对于射线的。射线不是模型自转的参考系。"*
>
> ⚠️ **曾写错**：一开始把自转放在 `rollRad` 的**外侧**，还特意注释"这样自转轴会跟着 rollRad 滚"。
> 那是把「自转轴」和「朝向修正」绑在了一起 —— 结果自转轴被带到**模型 X**（T 平面内的横轴）上，
> 变成"横着翻滚"。`rollRad` 是**相对射线**的调整，不该当自转的参考系。
>
> 📌 **教训**：**"朝向修正"和"自转轴"是两个独立的东西**，不要图省事让后者的参考系跟着前者跑。
> 判据很简单：**自转轴应当在模型自身的坐标系里恒定**。

⚠️ **转圈最快只能是 4 tick/圈**（不是 1）：60fps 下 1 tick 只有 3 帧，1 tick/圈 = 每帧 120°，远超 Nyquist 极限 ⇒ 会看成**倒转或抖动**（车轮效应）。

**同步：只加 2 个 network-only 组件**

| 组件 | 何时写 | 用途 |
|---|---|---|
| `LIVING_TOOL_DIG_TICKS` (int) | 开始挖新目标时**一次** | 转圈速度（挖掘期间速度恒定） |
| `LIVING_TOOL_LAST_ACTION` (tick + BlockPos) | 交互成功时 | 触发脉冲 + 定位瞬现点 |

挖掘的"是否在挖 / 挖哪一格"**不用新增** —— `LIVING_TOOL_PROGRESS` 本来就是 `networkSynchronized` 且含目标，客户端直接读即可。

⭐ **动画是纯表现层，零逻辑耦合**：所有"要不要干、挖哪、多快"都由服务端定（`L48`），本类只读结果。动画播错/漏播**不影响核心功能**。

> ⚠️ **动画时钟约束（2026-10-29）**：转圈 / 脉冲 / 飞回一律用**客户端本地连续时钟**
> （`Util.getMillis() / 50`，见 `localAnimTick`），**禁止锚 `level.getGameTime()`**——
> 它每秒被服务器时间同步包硬覆盖（相位 / 进度跳变），且 float 大数吃掉 partialTick
> （老存档转圈退化成 20 Hz 整 tick 步进）。动作脉冲（服务端写的 `LIVING_TOOL_LAST_ACTION`）
> 在客户端**首见该戳时冻结起点**（按同步延迟折算、钳到窗口 ⇒ 陈旧动作不重播），
> 之后逐帧只靠本地时钟推进。与活水车图标同款约束（`WaterWheelRenderState`）。
> 门限类判定（AssistState 的 3t 窗口）仍用游戏时钟。回归：`LivingToolModelRendererAnimTest`。

**覆盖范围**

| 形态 | 是否画 | 说明 |
|---|---|---|
| 玩家背包（非手持） | ✅ | — |
| 掉落物 | ✅ **额外**渲染 | ⚠️ 原版 `ItemEntityRenderer` 仍会画一个（位置更低、带旋转浮动），**两者视觉重叠**（用户 2026-09-20 明确要求）。若嫌重叠，可用 mixin 对活工具掉落物隐藏原版那个 |
| 方块容器 | ✅ | — |
| **手持** | ❌ | 玩家手里已经拿着了，再飘一个是重复 |

#### ⭐ 两种模式，两套位置逻辑（2026-09-20 补）

「有没有记忆」不只决定功能，也决定**模型长什么样** —— 位置本身就是模式指示器：

| 模式 | 待机位置 | 挖掘时 | 传达的含义 |
|---|---|---|---|
| **有记忆**（自主） | 挂在**记忆射线**上（`d = 1.5·L/(L+3)`），朝向射线 | 瞬现到命中面 + 风车自转 | 它是**工人** —— 一直在这儿干活 |
| **无记忆**（辅助） | **玩家背部**围成环，放射状朝外 | 瞬现到**目标方块**围成环 + 风车自转 | 它是**帮手** —— 用完就归位 |

**环（辅助模式）的关键设计**

- **自适应半径**：`r = clamp(0.28 + 0.055 × 工具数, …, 1.10)` ——
  工具越多环越大，弧长 `2πr/n` 大致恒定，不至于挤成一坨。
- ⭐ **参考系 = 玩家「水平」朝向 + 世界竖直**（2026-09-21 定稿）——
  **只跟转身，不跟抬头低头**：

  | 基准 | 用途 |
  |---|---|
  | `flat` 水平前方（**只看 yaw**） | 圆平面**法线** ⇒ 圆平面**竖直** |
  | `right = flat × WORLD_UP` | 张成圆平面 |
  | `WORLD_UP` 世界竖直 | 张成圆平面 ⇒ 环内的"上"永远是**世界**的"上" |

- **环心 = 脑袋后面（世界竖直高度 + 水平向后）**：
  `玩家位置 + (0, RING_HEIGHT, 0) − flat × RING_BACK_OFFSET`
  - ⚠️ `RING_HEIGHT = 1.7` 别调低：环半径最大 `1.10`，放胸口（`1.0`）时最低点 `−0.10`，
    **下半环埋进地底**（用户实测）。头部高度则最低点 `0.6`，安全。
  - ⚠️ `RING_BACK_OFFSET = 0.75` 别调小：`0.45` 时某些视角下活工具会**穿透脑袋、挡视线**。
- **挖掘环仍是世界参考系**（法线指向玩家、环内的"上"取世界竖直）——
  目标方块在**世界**里，不属于玩家。

> 🔴 **关键区分：法线【不能】用含俯仰的视线方向**（2026-09-21 用户实测）
>
> 用了之后环**永远正对相机** ⇒ 看起来像**贴在屏幕上**（怎么转都一样），
> 失去"背在背后的物体"的感觉。用户原话：**"这个环应当显示在玩家背后，而非屏幕上"**。
>
> 代价是抬头低头时会**斜看环** ⇒ 环在屏幕上变成**椭圆** —— 这正是"真物体"的表现。
> 且**透视变形 ≠ 模型在转**：盘上每个模型的姿态没有变，只是投影变了。
>
> 📌 **MC 的一个坑**：玩家的**身体朝向和视线方向是同一个量**（`getViewVector`）。
> 所以"以身体为参考系"**必然**导致"永远正对相机" —— 想要"世界物体感"，
> 就必须**主动丢掉俯仰分量**（取 `(look.x, 0, look.z)`）。

> ⚠️ **历史教训：位置和朝向必须用同一套基准。**
> 2026-09-20 试过一版"跟随俯仰"被打回 —— 但那版是**半吊子**：
> **位置**按世界水平偏移、**只有朝向**跟随俯仰 ⇒ 两者不匹配，看着像环在"仰倒"。
> 同理 2026-09-21 改成"水平 + 世界竖直"时，**位置也一起改**（环心不再随俯仰移动）。
>
> ⚠️ 曾经的 `RING_FOLLOW_VIEW`（0~1）参数 —— 在"跟随视角"和"钉死世界北"之间插值 ——
> 是**没抓住参考系**时的产物，已**删除**。参考系只有一个，没有强度。
>
> ⚠️ 视线**正上 / 正下**时，"水平前方"退化为**零向量** ⇒ 归一化出 NaN ⇒
> 整圈工具消失。此时**沿用上一次的有效值**（`lastRingFlat`），
> **不能**退回写死的方向，否则环会"啪"地钉到固定一侧（用户实测）。
- **长轴沿半径朝外** ⇒ 工具**头朝外、柄朝圆心**，呈放射状。
  ⚠️ 前提是模型已**立正**（见下文 `MODEL_UPRIGHT_FIX`）—— 否则贴图那 45° 的倾斜会盖过
  这里设的朝向，看起来"怎么摆都不对"。
- **起始角从正上方起**（`RING_START_ANGLE = π/2`）⇒ 单工具**竖直立于头顶**、双工具一上一下。
  ⚠️ 从 `0`（玩家右手边）起步时，只有一个工具会**横躺在右侧、头朝右**，不像"待命"。
- ⭐ **工具姿态：用 MC 原生 `Axis` 旋转（和射线模式逐字同构）** —— 2026-09-21 定稿

  三根轴（参考系 = **圆平面**，不是世界）：

  | 局部轴 | 指向 | 含义 |
  |---|---|---|
  | `+Y` | **径向** `r̂` | 柄（长轴）⇒ **头朝外、柄朝圆心**，延长线过圆心 = **放射状** |
  | `+X` | **圆平面法线**（恒定，朝**前**） | 斧刃 / 鼓出面 ⇒ **⊥ 圆平面**、整圈朝同一方向 ✅ |
  | `+Z` | **切向** `t̂` | 板面法线 ⇒ 板面 **⊥ 圆平面** |

  实现 = **三步 `Axis` 旋转**（`drawModel` 的环分支）：

  ```
  ① mulPose(YP, yaw   = atan2(dir.x, dir.z))
  ② mulPose(XP, pitch = atan2(h, dir.y))      // 把 +Y 转到 dir（径向）
  ③ mulPose(YP, ringRoll)                      // 让 +X 朝前（⊥ 圆平面）
  ```

  `ringRoll` **只依赖 `θ`（第几把）** ⇒ **纯刚性、与视角无关**：
  `yaw`/`pitch` 之后局部 `+X` 落在 `sign(cosθ)·flat`，目标是 `+flat`
  ⇒ `cosθ > 0` 那半圈再转 180° 抵消符号。

  ⚠️ 正上 / 正下两把压在分界线上，会**各自镜像**（用户已确认"没关系"）。

- 🔴🔴 **血的教训：不要自造矩阵去定向模型**（2026-09-21，排查了整整一天）

  最初用的是**自造的正交基矩阵** `new Matrix4f(faceX, dir, faceZ)`。症状：

  | 症状 | 看起来像 |
  |---|---|
  | **柄不指向圆心** | "对齐错了" |
  | **模型姿态随视角乱转**（像每个模型自己在转，而非相对环面固定） | "参考系 / 跟随没做对" |

  ⇒ **症状伪装成"参考系问题"，极难定位** —— 为此把参考系、朝向、布局全改了一遍，全都无效。
  **换成 MC 原生的 `Axis` 旋转后立刻正常。**

  > 📌 **为什么**：`Axis.YP/XP` 用的是 **MC 自己的约定**（手性、坐标系、与 display
  > transform 的配合），而且**和射线模式走的是同一条代码路径**（那条路一直是对的）。
  > 自造矩阵只要有一处不符，整块基就废了。
  >
  > ✅ **通用判据**：某处"对齐"出问题时，**先把它换成与已工作的那条路径逐字同构的实现**，
  > 而不是继续调参数。

- ⚠️ **"⊥ 圆平面"有两个解，只能实测定**：
  `+flat`（**朝前**，背离玩家/相机）或 `−flat`（朝相机）。
  首次实现取了 `−flat` ⇒ 斧刃**朝后**了；改 `+flat` 才对（2026-09-21 用户实测）。

- ⚠️ **不要对滚转角做「按世界方向统一符号」的补救**
  （曾用 `faceZ.y` 当判据翻转 `faceX`，结果斧刃变成"半圈朝前、半圈朝后" = 用户报的**螺旋感**）。
  正确做法：让 `ringRoll` **只由 `θ` 决定** ⇒ 整圈自然刚性。

> 📌 **已废弃并删除的方案（别再走）**
>
> 曾实现过一整套"让图案活起来 / 四方向对称"的机制：**随时间漂移**（`RING_PSI_*`）、
> **立体程度呼吸**（`RING_ALPHA_*`）、**随视角反向补偿**（`RING_PSI_VIEW_WEIGHT`）。
> 它们各自都"有效"，但叠加后环变得很难理解，最终**全部关闭并删除**。
>
> **用户的最终结论**：*"这悬浮工具主要是图个好看。"*
> —— 所以判定标准是**肉眼好不好看**，不是"数学上是否一致"。
> （**符号统一**曾被保留过一段时间，但 2026-09-21 查明它正是「螺旋感」的来源，已移除。）
>
> ⚠️ 重启用前先想清楚：这些机制会让"环的样子"变得难以预测，
> 而调参成本（每一次都要重新感受）远高于收益。
- **只有出力的去挖掘环**，其余留在背部环 —— "环上少了几把"本身就是"它们去帮忙了"的表达。
- 顺序按**槽位号升序** ⇒ 环上的角度稳定、不跳。

**"正在挖哪一格"从哪来**：`LivingToolAssistState` —— 由 `LivingToolAssist` 在**客户端**侧
写入（挂在 `BreakSpeed` 事件上），**不需要任何网络同步**。静默超过 3 tick 即视为停止。

> ⚠️ **修正（2026-09-20，实测 bug）**：原设计认为"`BreakSpeed` 每 tick 触发 ⇒ 最近有没有事件
> 就表达了在不在挖"。**这是错的** —— `BreakSpeed` **只要准心对着可破坏方块就每 tick 触发**，
> 根本不需要按住左键。
> 于是渲染出的症状是：**玩家没挖，准心指向哪，模型就在那格转圈**。
>
> **修法**：渲染侧额外要求 `MultiPlayerGameMode#isDestroying()` —— 它才是"玩家确实按着左键
> 在挖"的权威判据。
>
> 📌 **教训**：给"状态"找代理信号时，要确认那个信号的**触发条件**与真实意图**等价**，
> 而不是"经常一起发生"。`BreakSpeed`（"对着"）≠ 挖掘（"按着"）。

**⭐ 朝向：模型天生是【斜 45°】的 —— 必须先"立正"再对齐**

⚠️ 这是本项目踩过的一个**认知坑**（2026-09-20 由用户定位）：

MC 的 `item/handheld` 贴图是**斜 45° 对角**画的（镐头在右上、柄在左下），
为的是在**物品栏图标**里好看。而 `ItemDisplayContext.FIXED` 的 display 变换**只有"绕 Y 转 180°"**
（模型 json 的 `"fixed"` 块），不含任何"立正"旋转 ⇒ 渲染出来仍是**贴图原生朝向** = **斜的**。
（`GROUND` 掉落物同理 —— 所以掉落物也是斜的。）

📌 **推论：模型"哪边是上"这个信息，MC 里没有元数据可查** —— 它**画在贴图里**。
`ItemTransforms` 只给各 context 的变换，给不出"模型自身的上下"。
唯一的办法是**按贴图约定校正 + 实测**。

**完整链路**（注意第 2 步，FIXED 自己也会转一下 —— 漏了它符号就会反）：

| # | 变换 | 贴图长轴方向 |
|---|---|---|
| 1 | 模型原始空间：贴图 `(0,16) → 模型 (0,0)`、`(16,0) → 模型 (1,1)`（Y 翻转） | `(+1,+1)` |
| 2 | **`FIXED` 自带：绕 Y 转 180°**（`(x,y,z) → (-x,y,-z)`） | `(-1,+1)` |
| 3 | **`MODEL_UPRIGHT_FIX`：绕 Z 转 `-45°`** | `(0, √2)` ⇒ 立成 `+Y` |
| 4 | `drawModel`：把 `+Y` 对齐目标方向（`yaw` + `pitch`） | 指向目标 |

验算第 3 步：`x' = -cos(-45) − sin(-45) = 0`、`y' = -sin(-45) + cos(-45) = √2` ⇒ 头朝上、柄朝下。

都写在 `PoseStack` 最内层（= 最先作用于模型），常量偏差可直接调。

**绕长轴的滚转：两条路径期望不同（`RAY_ROLL_FIX`）**

**立正只固定了"长轴竖直"，还留着一个绕长轴的自由度 —— 即板面朝向（"脸朝哪"）。**
两条路径对这个自由度的期望**不一样**（2026-09-20 用户实测）：

| 路径 | 滚转怎么定 | 值 |
|---|---|---|
| **射线上** | 固定补角 | `RAY_ROLL_FIX = +270°` |
| **辅助环** | 按 `θ` 算（让斧刃 ⊥ 圆平面且**朝前**） | `ringRoll`（见上文） |

实现上它是 `drawModel` 的一个参数，写在**立正的外侧**：

```java
poseStack.mulPose(Axis.YP.rotation(rollRad));            // 绕长轴（此时 +Y 才是长轴）
poseStack.mulPose(Axis.ZP.rotation(MODEL_UPRIGHT_FIX));  // 立正（更内层）
```

> ⚠️ 顺序不能反：只有**立正之后** `+Y` 才等于长轴，绕 Y 转才是"绕长轴滚转"。

> 📌 **教训**：调朝向 / 变换前，先确认「**模型的原始坐标系长什么样**」。
> 我在没确认这一点的情况下调了两轮滚转角（还**绕错了轴** —— 用了 Y，而平面内旋转应是 Z），
> 结果"柄 45° 斜朝下"，怎么调都不对。**在错误的前提下调参数，只会越调越乱。**

**⚠️ 一个隐蔽 bug：动画状态永远同步不到「掉落物」形态**

`LivingToolFunction#writeBack` 开头有 `ItemStack.matches(before, after)` 短路，
而 `PatchedDataComponentMap.equals()` **检测不到自定义组件的变化**（项目已知坑）——
于是「只改了 `LIVING_TOOL_PROGRESS` / `LIVING_TOOL_LAST_ACTION`」时短路命中、**直接 return，永不同步**。

各形态表现不同，正是因为**兜底通道的有无**：

| 形态 | 兜底通道 | 结果 |
|---|---|---|
| 方块容器 | `K2` 内容去重（**键含动画状态**，2026-10-26 修） | 看得到 |
| 玩家背包 | 原版 `broadcastChanges()` | 看得到（**侥幸**） |
| **掉落物** | **无** | ❌ 永远看不到"开始挖 / 停挖 / 刚交互" ⇒ **模型完全没动画** |

> 🔴 **本表第一行原本写的是「`K2` 每 tick 全量同步 → 看得到（侥幸）」，而它在写下时就是错的**
> （2026-09-20）：`K2` 一天前（2026-09-19）就已经把去重从 `ItemStack.matches` 收窄成
> 「物品种类 + 记忆」，进度 / 动作根本不触发重发 ⇒ 方块容器**从来没有过**兜底，
> 模型上线第一天起就只是"有模型、不转圈"（2026-10-26 真机确认）。
>
> 教训：**写"侥幸"两个字的时候，要去确认那条侥幸通道真的存在** —— 一个没核实的兜底假设，
> 会让后面所有人（包括排查者）都不往那个方向看。

**修法**：`syncStateFlip` —— 在回放之后比较 progress / action 是否翻转，翻转则显式
`context.syncSlotToClients(...)`。两个组件都是翻转语义，故不会每 tick 重发。

📌 教训：**"侥幸能工作"的路径最容易藏 bug** —— 三种形态里两种靠各自的兜底通道掩盖了问题，
只有第三种暴露出来。定位时应先问"这三种的差异在哪"，而不是"是不是渲染写错了"。

#### 🔧 渲染依赖收成 `ToolRenderState`（2026-10-26）

上面那个 bug 的根因不是"忘了加字段"，而是**同一组数据有两份手写清单**：
`LivingToolHostSync` 里一份（比较用）、`LivingToolModelRenderer` 里散落五处（渲染用），
分居两个文件、隔了三百行 ⇒ 加一个渲染依赖时漏改一边就是**静默失效**（不报错、不掉帧，只是画面不对）。

现在两边都从 `ToolRenderState`（一个 record，住在 `domain/tools`）取：

| 消费方 | 用法 |
|---|---|
| 服务端 `sameTool` | `a.getItem() == b.getItem() && ToolRenderState.of(a).equals(ToolRenderState.of(b))` |
| 客户端 `renderOne` 等 5 处 | `ToolRenderState.of(stack)` 一次取完 memory / progress / action / digTicks |

**加字段 = 改那一个文件**：字段定义、`of()` 的提取、`equals`（record 自动生成）在 20 行内相邻。

⚠️ 两条边界，改它时别破坏：

1. **它不进包** —— 这是"从 ItemStack 提取"的纯函数，服务端与客户端各自从手里的栈算
   ⇒ **协议零变更**。别把它塞进 `ToolRay`，那会把一次免费的重构变成一次协议变更。
2. **耐久不进它** —— 耐久是状态，但渲染不读它；进比较键只会白刷包（2026-09-19 实测每 tick 一包）。

> 📌 教训（比上面那条更硬）：**"两份清单"本身就是 bug 温床** —— 只要"比较什么"和"用什么"
> 写在两处，就一定会漂移。合并成**一个类型**之后，漂移从"跨文件的隐式约定"降级为
> "同一文件里的相邻几行"，漏改变得几乎不可能。

#### 定案记录：渲染态广播（2026-10-26，`D-render-01`）

⭐ **两条拍板（违反即 bug）**：

1. **状态段不设每 N tick 保底覆盖** —— 只用「变化即发」。安全性来自「**比较单位 = 发送单位**」：
   `ToolRenderState` 既是提取点也是比较单位，加字段时比较自动跟上；周期重发是给不存在的风险付钱。
2. **广播条目身份用容器键，不用 `BlockPos`** —— 反例：两艘船同一格、带箱驴站在箱子上、
   玩家背包没有坐标、活背包跟着玩家跑。代价：字符串 20~40B（vs `BlockPos` 8B）。

⚠️ **被否掉的方案（别重新提议）**：

| 方案 | 否掉的理由 |
|---|---|
| `TargetedBroadcast<T>` 服务端骨架 | `BroadcastDedup#merge` 已拿走最有价值的部分；剩下四个 `flush` 循环在收集时机 / 是否排除自己 / 3D vs 水平半径上差异大，硬抽会变成「三开关 + 四 lambda」的配置框架 |
| 协议分段（结构段 / 状态段） | 一个 record 同时是提取点与比较单位已达成同样目的，且不必改包格式、不必两端同版本 |
| 状态段每 N tick 保底覆盖 | 见拍板 1 |
| `PlayerSync` 跟进同一套 | 它只画待机环，不读 progress / action |
| `ToolRenderState` 通用化 | **等第二个消费者**（活 TNT / 活熔炉的世界渲染）；现在只有一把工具在用 |
| 声明 `RENDER_STATE` 组件集合生成去重键 | 实际解法是 `ToolRenderState` record，不是组件集合 |
| 借 `BlockEntity#getUpdateTag` 搭车 | 状态归属是**物品**不是 BE；实体容器（船 / 驴）没有 BE ⇒ 覆盖不全 |
| 用 `syncSlotToClients` 一条通道打通 | 它的可见性是「菜单持有者」，世界渲染要「路过就看得见」；两个消费者语义不同 |
| 客户端自己推算动画 | 判据要维护两份，必然走偏（`L48` 已踩过：客户端复刻 `scanForTarget` 连错三处） |
| 继续手写去重键 | 要求「渲染器加字段时记得改键」，靠人记；两次事故已证明会漏 |

> 两次事故（2026-10-23 逐维度 `flush` 清 `lastSent` ⇒ 每 tick 重发空包；2026-10-26 去重键漏动画状态
> ⇒ 活工具「有模型、不转圈」）根因相同：**同一段逻辑四份、只修了一份**。落地流水见 `changelog.md`。

---

### 11.6 已实现：辅助玩家挖掘（`A3` 支线，2026-09-20）

`domain/tools/LivingToolAssist` —— 背包里的活工具给玩家的挖掘「搭把手」。

**边界：记忆是「分工开关」（用户定）**
- **有记忆** → 它**自己**干活（`L` 组回放），不帮忙
- **没记忆** → 它**帮玩家**挖

**⭐ 近乎零 mixin —— 只有「直读入口」这一处（2026-10-10 修订）**

原设计里标着"唯一技术难点"的 `B1`（Mixin `ServerPlayerGameMode` 拿破坏进度）**整个不需要**：
原版每 tick 调 `getDigSpeed` / `hasCorrectToolForDrops`（后者的**位置敏感重载**会发钩子）——
**"玩家正在挖哪一格"它自己会告诉我们**，中断 / 换目标天然被处理 ⇒ `B2`、`B3` 也一并消失。

| 维度 | 入口 | 接法 |
|---|---|---|
| **加速** | 事件 | `PlayerEvent.BreakSpeed` → `setNewSpeed(原速 + Σ 各活工具速度)` |
| **材质门槛** | 事件 | `PlayerEvent.HarvestCheck` → 任意一把挖得动 → `setCanHarvest(true)` |
| **材质门槛** | **直读**（⚠️ mixin） | `PlayerAssistHarvestMixin` → `Player#hasCorrectToolForDrops(BlockState)` 判 false 时，再问一次 `hasBackpackToolFor` |
| **附魔归属** | 事件 | `BlockDropsEvent` → 用**槽位最靠前**那把重算掉落与经验（`E6`） |
| **耐久** | 事件 | 同上，每把出过力的扣 1 点（`F`） |

#### ⭐ 为什么「材质门槛」必须有两条入口（2026-10-10，传送石碑不掉落）

同一件事（"玩家算不算持有正确工具"）在 NeoForge 上有两个查询入口，**只有事件那个发钩子**：

| 入口 | 谁会走 | 覆盖 |
|---|---|---|
| `BlockState#canHarvestBlock(level, pos, player)`（位置敏感）<br>→ `EventHooks.doPlayerHarvestCheck` | 原版 `ServerPlayerGameMode`；跟进 NeoForge 的模组 | ✅ 事件钩子 |
| `Player#hasCorrectToolForDrops(BlockState)`（1 参数） | **模组直读**。该重载被 NeoForge 标 `@Deprecated // Neo: use position sensitive version below`，**不发任何事件** | ❌ 钩子挂不上 ⇒ 只能 mixin |

**实例**：传送石碑（Waystones 1.21.1）的 `WaystoneBlockBase#playerWillDestroy` 拿 1 参数版当**掉落闸门**：

```java
if (!player.getAbilities().instabuild && player.hasCorrectToolForDrops(state)) {
    dropResources(state, ...); dropResources(offsetState, ...);   // ← 石碑物品的唯一来源
}
```

辅助模式玩家**空手**（活工具在背包）⇒ 该判据 false ⇒ 手动掉落整段跳过；
紧接着 `playerDestroy` 又因"双格方块"把状态换成 `Blocks.AIR` ⇒ **石碑消失但零掉落**。

> ⚠️ **为什么只有辅助模式中招**：主动模式的破坏者是 `LivingToolFakePlayer`，活工具经
> `equipTool` 装进**假玩家主手** ⇒ 同一个判据自然为 true。
> **两条路径的唯一差别就是"执行者主手有没有工具"。**

**判据同源**：两条入口共用 `LivingToolAssist#hasBackpackToolFor`
（= 背包**非主手槽**里有无记忆的活工具挖得动；未活化的普通工具、有记忆的活工具都不算）
⇒ 口径只有一处，将来改 `LivingToolRecorder#isAssistTool` 两边自动跟上。

**不影响挖掘速度**：`getDestroyProgress` 里的 30 / 100 走的是 `doPlayerHarvestCheck`（**发事件**），
那条早已放行 ⇒ 本 mixin 一个 tick 都不影响速度。

> ⚠️ **仍有边界**：直接读**主手物品内容**（`player.getMainHandItem().isCorrectToolForDrops(...)`）
> 的模组我们覆盖不了 —— 改 `getMainHandItem` 会污染所有读主手的代码（渲染 / 其他模组 / 拾取），
> 不划算。那类只能靠模组自己改用能力判据。

**⭐ 速度公式两端唯一：`LivingToolAssist#assistDigSpeed`（2026-12-19 定）**

```java
static float assistDigSpeed(ItemStack stack, BlockState state) {
    float speed = stack.getDestroySpeed(state);
    if (speed > 1.0F) {
        speed += efficiencyBonus(stack);   // 效率等级²，与原版 MINING_EFFICIENCY 同口径
    }
    return speed;
}
```

- 加成**只吃工具自身数据**（物品基础速度 + 效率附魔），**不乘**主人的 `BLOCK_BREAK_SPEED` /
  饰品 `MINING_EFFICIENCY` / 水下 / 药水等全局乘区 —— 玩家自身的基础速度仍照常走原版
  `Player#getDigSpeed` 的全部乘区。
- 两端调用**同一个纯函数**，服务端不再为辅助加成拉起 `LivingToolFakePlayer`（减少开销、
  消除事件副作用）；主动回放仍用 FakePlayer（服务端直算，无客户端对应物）。
- 主人名字显示缓存刷新保留：服务端直接按 owner UUID 查在线主人后 `LivingToolOwnerName#refresh`。

> ⚠️ **为什么不再分端算**（2026-12-19 修"辅助挖矿进度到一半清零/方块回弹"）：服务端原先走
> FakePlayer `getDigSpeed`（带主人镜像属性、水下 `SUBMERGED_MINING_SPEED` 等），客户端只算
> `基础 + 效率²` ⇒ 两端速度分叉：客户端偏快时服务端 `f1 < 0.7F` 拒绝破坏、预测回滚（方块回弹、
> 进度清零）；服务端偏快时服务端 `incrementDestroyProgress` 广播 `j >= 10`，原版
> `LevelRenderer#destroyBlockProgress` 把 `progress >= 10` 当"清裂纹"处理 ⇒ 客户端进度到一半被清掉。
> 附魔等组件变化还必须触发 K2 重发（`LivingToolHostSync#sameTool` 现同时比 `speedEquivalent`，
> 忽略 `DAMAGE`），否则客户端缓存的工具栈陈旧 ⇒ 速度 / 材质门槛仍会分叉。

> ⚠️ FakePlayer 是 `ServerPlayer` 子类，它的 `getDigSpeed` 会**再次触发 `BreakSpeed` 事件** ——
> 所有回调的第一行都过滤 `isFakePlayer()`，故无递归（`L39` 同一坑，已有先例）。

**定案（用户拍板）**

| 项 | 结论 |
|---|---|
| 生效范围 | 仅**玩家背包**；手持普通工具时**也帮**；旁观**跳过**（创造 2026-09-25 放开） |
| 距离 | **不需要**（只作用于玩家当前目标，天然受限） |
| 叠加 | 速度**直接相加、不设上限** —— 用户口径：*"玩家背包槽位数量就已经是上限了"* |
| 材质门槛 | 任意一把活工具挖得动即可 |
| 排序 | 槽位号升序（与 `SlotEntry.slotIndex` 一致） |

#### 多把活工具的「优先级」规则（2026-09-25 确认，仅此处按背包顺序）

| 环节 | 规则 |
|---|---|
| 挖掘速度 | 全部**相加**，无顺序 |
| 材质门槛 | 任意一把满足即放行，无顺序 |
| **掉落 + 经验归属** | ⭐ **唯一按背包顺序的**：`helpers.get(0)`（槽位最靠前那把）重算掉落与经验 —— 即「时运 III 的活镐」和「无时运的活铲」同时在包时，**掉落按靠前那把的附魔算**（即使挖得快的是另一把）。玩家可控（把好附魔的放前面 = 玩法）；曾讨论「按附魔最优」口径，未采纳 |
| 耐久 | 每把出过力的各扣 1 点，无顺序 |

**模组特性（范围挖掘之类）的边界**：辅助挖掘只「加速 + 归属」，**破坏动作仍是玩家自己** ⇒
范围挖掘等特性按玩家主手正常触发，活工具不接管也不干扰。
自主回放（有记忆）则由 FakePlayer 出手 —— 特性能否触发**取决于该模组的判定方式**：
按 UUID 判「玩家」的会触发（FakePlayer UUID = 主人），按实体类型 / 主手物品判的不会。

**⚠️ 两处「不与玩家抢手」**

1. **主手那一格被跳过** —— 原版 `getDigSpeed` 已经把手持工具算进去了，再算一次会**翻倍**。
2. **掉落重算只在玩家自己挖不动时才接管** —— 玩家能挖就完全走原版，不干预。

#### ⭐⭐ 关键坑：破坏的节奏由【客户端】控制（2026-09-20 实测踩到）

原版 `ServerPlayerGameMode#tick`：

```java
private float incrementDestroyProgress(...) {
    float f = state.getDestroyProgress(...) * (float)(i + 1);
    ... this.level.destroyBlockProgress(...)   // ← 只用来发破坏裂纹（客户端显示）
    return f;                                   // ← 返回值【被丢弃】，服务端不破坏
}
```

真正触发破坏的是客户端算完进度后发来的 `STOP_DESTROY_BLOCK`：

```java
} else if (action == STOP_DESTROY_BLOCK) {
    float f1 = blockstate1.getDestroyProgress(...) * (float)(j + 1);
    if (f1 >= 0.7F) { 破坏 }
```

⇒ **只加速服务端 = 完全没用**：客户端仍按原速等满时长才松手，服务端只能干等。

**症状极具迷惑性**（正是它让我查错方向）：

| 维度 | 是否生效 | 为什么 |
|---|---|---|
| 材质门槛 | ✅ | 服务端在 STOP 时判定 |
| 时运 / 精准采集 | ✅ | 同上 |
| **速度** | ❌ | **客户端才是节奏控制者**，它没被加速 |

⭐ 用户的实测描述一句话点破：*"空手挖完石头后石头掉落了，还吃到了精准采集附魔效果，
就是没有加速"* —— **门槛和附魔是服务端判的，速度是客户端控的**，于是"一半好一半坏"。

**修法**：`isAssistable` 放宽到两端都要放行（原先 `player instanceof ServerPlayer` 把客户端
`LocalPlayer` 直接挡在门外了），且两端**共用同一个纯函数**算加成：

| 端 | 算法 | 理由 |
|---|---|---|
| 服务端 | `assistDigSpeed(stack, state)`（基础 + 效率²） | 与客户端同一份公式；不再用 FakePlayer 精算加成 |
| **客户端** | `assistDigSpeed(stack, state)`（同一函数） | 客户端没有 `ServerLevel`，纯函数两端都能跑 |

最终仍由服务端二次校验（`f1 >= 0.7F`）兜底。**两端必须同一函数**：分端实现（哪怕只是乘区差异）
会让客户端进度与服务端校验不同步 ⇒ 进度清零 / 方块回弹。

📌 教训：**"一半生效一半不生效"时，先问"这两半各由哪一端判定"** ——
比逐行读代码快得多。

---

### 11.7 已实现：活工具 tooltip（2026-09-20）

`LivingToolFunction#addToTooltip`（框架按 `canApply` 过滤，故只有活工具会显示）。

**⭐ 为什么这个 tooltip 重要**：记忆是**隐形**的 —— 手持才画射线，在容器里还要 F3+B。
而 `A3` 之后**「有没有记忆」直接决定这把工具是哪一种模式**：

```
无记忆 → 辅助模式（在背包里帮玩家挖）
有记忆 → 自主模式（自己按记忆干活）
```

不说清楚的话，玩家根本不知道手上这把是「帮手」还是「工人」。

**显示内容**

```
--- 活物品 ---

  模式: 辅助玩家挖掘              ← 或 "自主挖掘"

  模式: 自主挖掘
  挖掘记忆: 前方 3.2 格
  交互记忆: 前方 2.8 格 (限定: 橡木原木)   ← 只有蹲下录的才带「限定」
```

距离 = 记忆偏移向量的长度；「限定」= `RayMemory.block()` 非空（蹲下录制时的类型约束）。

词条收在 `lang/zh_cn.json` / `en_us.json` 的 `tooltip.livingitem.tool.*`。

---

### 11.8 已实现：辅助环（2026-09-21）

无记忆的活工具（"帮手"）在玩家背后围成一圈；挖方块时**能对那个方块出力的**会瞬现到方块处转圈。

**两个环可以同时存在**（按历史版本恢复的分组逻辑）：

| 批次 | 判据 | 环心 | 法线 | 动画 |
|---|---|---|---|---|
| **出力** | `stack.getDestroySpeed(目标方块) > 1.0F` | 目标方块中心 | 指向玩家 | 风车自转（挖得越快转得越快） |
| **其余** | 否则 | 玩家脑袋后面 | 水平前方 | 静止 |

⚠️ **"确实在挖"的判据必须用 `mc.gameMode.isDestroying()`，不能用 BreakSpeed 事件** ——
后者【只要准心对着方块就每 tick 触发】（不需要按住左键）⇒ 会导致"**指着哪就在哪转圈**"
（2026-09-20 用户报过的 bug）。

**几何（用户 2026-09-21 规格）**：柄在圆平面内、延长线过圆心（**放射状**）；斧刃 ⊥ 圆平面且**朝前**。

**参考系 = 玩家「水平」朝向 + 世界竖直**（只跟转身，不跟抬头低头）：

| 基准 | 用途 |
|---|---|
| `flat` 水平前方（只看 yaw） | 圆平面**法线** ⇒ 圆平面竖直 |
| `WORLD_UP` 世界竖直 | 张成圆平面 ⇒ 环内的"上"永远是世界的"上" |

> 🔴 **法线【不能】用含俯仰的视线方向**：那会让环永远正对相机 ⇒ 看起来像**贴在屏幕上**
> （怎么转都一样）。用户原话：*"这个环应当显示在玩家背后，而非屏幕上"*。
> 代价是抬头低头时环会变椭圆（透视）—— **那正是"真物体"的表现，不是模型在转**。
>
> 📌 **MC 的坑**：玩家**身体朝向 = 视线方向**（同一个量）⇒ "以身体为参考系"**必然**导致
> "永远正对相机"。想要世界物体感，必须**主动丢掉俯仰分量**（取 `(look.x, 0, look.z)`）。

> 🔴🔴 **血的教训（排查了整整一天）：不要自造矩阵去定向模型**
>
> 最初用自造的正交基矩阵 `new Matrix4f(faceX, dir, faceZ)` 定向。症状：
> **柄不指向圆心** + **模型姿态随视角乱转**（像每个模型自己在转，而非相对环面固定）。
> **症状伪装成"参考系问题"，极难定位** —— 为此把参考系、朝向、布局全改了一遍都无效。
> **换成 MC 原生的 `Axis` 旋转后立刻正常。**
>
> ⇒ **通用判据**：某处"对齐"出问题时，**先把它换成与已工作的那条路径逐字同构的实现**
> （这里是 `renderOne` 的 `yaw`/`pitch`），而不是继续调参数。

**实现 = 三步 `Axis` 旋转**（`drawModel` 的环分支，与射线模式同构）：

```
① mulPose(YP, yaw   = atan2(dir.x, dir.z))
② mulPose(XP, pitch = atan2(h, dir.y))      // 把 +Y 转到 dir（径向）
③ mulPose(YP, ringRoll)                      // 让 +X（斧刃）朝前（⊥ 圆平面）
```

`ringRoll` **只依赖 θ（第几把）** ⇒ 纯刚性、与视角无关：
`yaw`/`pitch` 之后局部 `+X` 落在 `sign(cosθ)·flat`，目标是 `+flat` ⇒ `cosθ > 0` 那半圈再转 180°。

⚠️ 正上 / 正下两把压在分界线上，会**各自镜像**（用户已确认"没关系"）。

**关键常量**：`RING_HEIGHT = 1.7`（别调低 —— 半径最大 1.10，放胸口会埋进地底）、
`RING_BACK_OFFSET = 0.75`（别调小 —— 0.45 时工具会穿透脑袋）、
`RING_START_ANGLE = π/2`（从正上方起步）、半径 `clamp(0.28 + 0.055n, …, 1.10)`。

---

### 11.9 已实现：联机可见性 · 最小版（2026-09-21）

**问题**：渲染器是**每个客户端各自跑**的，而"背包"那一路只读 `mc.player.getInventory()`
（自己）⇒ **别人看不到你背后的环**。

| 来源 | 别人能看到吗 |
|---|---|
| 你**背包**里的活工具 | ❌ → ✅ **已修复**（本节） |
| **掉落物**形式的 | ✅ 本来就能（原版实体同步） |
| **箱子等容器**里的 | ✅ 本来就能（`K2` 的 S2C 包，见 §12） |

**方案**（完全对齐 `K2` 那套）：

| 文件 | 职责 |
|---|---|
| `domain/tools/LivingToolPlayerPacket` | S2C：`维度 + [(玩家UUID, 工具列表)]` |
| `domain/tools/LivingToolPlayerClientCache` | 客户端缓存（整体替换 + 维度校验） |
| `domain/tools/LivingToolPlayerSync` | 服务端广播（`RADIUS = 32` + 内容去重） |

⭐ **包里只有 UUID + 工具** —— 玩家的**位置 / 朝向走原版实体同步**，
客户端渲染时直接读 `Player`（带帧间插值）⇒ **不需要进包**。

⭐ **自己那份不发** —— 本机渲染更实时，而且只有自己能走挖掘环。

⚠️ `RADIUS` **必须与 `LivingToolHostSync.RADIUS` 一致**（两者都是"活工具可视范围"），
否则会出现"**看得到环、看不到射线**"。

⚠️ **挖掘环 / 射线不在最小版范围内** —— 那需要"他正在挖哪一格"，
而 `LivingToolAssistState` 是各机器**本地**记录的（要额外广播）。

**渲染复用**：`renderBackRing(player, tools, …)` —— 本机与远程共用同一条路径
（参考系直接取 `player` 自己的位置 / 朝向）。

#### ✅ 扩展：攻击环 + 主动模式联机可见（2026-09-25，零新增同步）

`LivingToolAction` / `LivingToolMemory` / `LivingToolProgress` 全在物品的 DataComponent 上，
`LivingToolPlayerPacket` 的工具副本经 `ItemStack.STREAM_CODEC` 编码时**天然携带**
（与手持动画同一机制）⇒ 客户端读别人的工具副本组件即可渲染：

| 状态 | 别人看到 |
|---|---|
| 无记忆（环成员）的武器 `action` 在窗口内 | **攻击环**（飞到目标生物处脉冲，`renderOtherPlayerItems`） |
| 无记忆其余 | 背后环 |
| **有记忆（主动模式）** | `renderOne`（悬空工具体 + 挖掘转圈 / 攻击脉冲，起点 = 他的眼睛 `L3=a`）+ **记忆射线**（F3+B，`RayRenderer` 第四条路 `renderRemotePlayerHosts`，与掉落物 / 容器同门） |

实现要点：收集口径从 `isAssistItem` 扩为 **`isAssistItem ∪ 有记忆`**（活石头照旧排除）；
去重天然工作 —— `lastAction` 只在出手时写、`progress` 只在换目标时写 ⇒ 不会每 tick 重发；
`renderOne` 的 key 加玩家前缀（`"o"+UUID+"_"+i`）防串台。

仍不可见：**被动辅助挖掘环**（"他正在挖哪格"不在组件里，`LivingToolAssistState` 是本机
BreakSpeed 的本地记录；要做得新增协议字段，判定偏复杂暂缓）。

#### ✅ 扩展：实体宿主的背后环（2026-11-12，D-container-25）

**实体宿主（船 / 矿车 / 生物背包）直接内容（`hostSlot = -1`）里的无记忆工具 / 武器，
进【该宿主的背后环】**——环心 = 载体身后（`getViewVector` 水平分量定向，与玩家背后环同款
几何，`renderBackRing` 已泛化到 `Entity`）。数据**零新增同步**：K2 实体路径
（`hostRefOfContext`）本来就每 tick 载着容器完整工具清单，客户端 ③ 收集即可。
方块容器是**地点**不是携带者 ⇒ **无环**（辅助工具在方块容器里维持不显示，只有主动模式
悬浮模型）；物品形态嵌套（`hostSlot ≥ 0`，女仆身上活背包里的辅助武器）也不进环——
与补刀收集同口径（只收直接槽位，展开活背包缓办，见 TODO 实体宿主节）。

**攻击环同款分流**：环成员按各自 `LivingToolAction` 戳分流（`splitByAction`——与
本机攻击环 / 远程玩家 ⑤ **唯一同源判据**）。女仆（等实体宿主）打中生物触发补刀时，
服务端写好的动作戳同步到客户端后**由这条路径消费**：刚出手的武器飞到最新目标处
（缩放脉冲、剑尖朝圆心），其余（含冷却中的）留在背后环。曾整体只画静态环不读动作戳，
表现为"女仆打怪、环上武器纹丝不动"。

**末影箱直存工具（2026-12-20）**：K2 以玩家宿主 `hostSlot = -1` 上报（`HostRef.ofPlayer(主人, -1)`），
走 ③ 玩家宿主分支 —— 本人无记忆工具进背后环，有记忆工具走 `renderOne` + 记忆射线，与随身武器同路。

**挖掘动画不在实体宿主环路径**：无记忆工具不替宿主挖掘（宿主侧挖掘语义是缓办的
C 批，见 TODO 实体宿主节）——没有挖掘活动就没有动画可画。有记忆工具走回放 +
`renderOne`（挖掘转圈 / 攻击脉冲），不受此限。

---

## 12. 已实现：`K2` 容器内容 S2C 同步（2026-09-19）

> ✅ 已按本节方案落地。三宿主现在**全部**能在客户端画射线。
>
> **最终定案**（相比草案有 3 处简化，均为用户拍板）：
> ① 同步 `ItemStack`（一次满足射线 / 模型 / 动画三个需求）
> ② **去掉节流** —— 内容去重后本就是按需发送
> ③ **状态字段先不加** —— 挖掘靠原版破坏裂纹推断，交互是瞬时动作
> ④ R = **32**，理由是**必须与原版裂纹广播半径一致**（不是随便取的值）

### 12.1 为什么必须新增一个包

现有 `LivingItemSyncPacket` **不能用**，有两个硬伤：

| 硬伤 | 说明 |
|---|---|
| **只发给正在看 GUI 的玩家** | `isViewingContainer(player, containers)` 要求玩家菜单里含该容器 —— 世界渲染需要的是"**路过就能看见**"，不开 GUI 也要看得见 |
| **不含 ItemStack** | 它同步的是 `LivingItemRuntimeData`（遥测/瞬态），没有物品本体 —— 客户端既画不出记忆、也渲染不了模型 |

### 12.2 三个设计决策

#### ① 同步什么 —— 推荐：位置 + **活工具的 ItemStack 副本**

| 方案 | 内容 | 评价 |
|---|---|---|
| a | `BlockPos` + **每个活工具的 `ItemStack`** | ⭐ **推荐** |
| b | `BlockPos` + 只提取记忆（offset/block）+ 物品 id | 包更小，但 `K` 组渲染模型时还得再补一次 |

**为什么推荐 a**：同步 `ItemStack` **一次满足三个需求**：

| 需求 | 靠什么 |
|---|---|
| 射线可视化 | `LIVING_TOOL_MEMORY`（已 `networkSynchronized`）随 ItemStack 一起到 |
| 悬浮模型渲染 | ItemStack 本体 → `ItemRenderer` 直接渲染 |
| 动画驱动（`K31=a`） | 未来的 `LIVING_TOOL_ACTION` 做成 network-only 组件，同样随 ItemStack 到 |

**安全**：只同步**活工具**（`isLivingTool` 筛过），**不泄露容器内的其他物品**。

**体积**：活工具 `maxStackSize = 1`（不堆叠），且只在近处 → 条目数是个位数。

#### ② 多久同步一次 —— 推荐：节流 **N tick** + 内容去重

| 方案 | 评价 |
|---|---|
| a | 每 tick 全量 —— 太重 |
| b | **节流 N tick**（建议 **10**，=0.5 秒），且与"上次发给该玩家的内容"比对，**无变化就不发** ⭐ |
| c | 纯增量（只发变化的那几条） —— 最省，但要处理"移除"，复杂度高 |

**为什么 0.5 秒可接受**：破坏裂纹由原版 `destroyBlockProgress` 广播（不依赖本包），
记忆录制时工具还在玩家手上（背包形态客户端本来就已知）**⇒ 没有需要零延迟的场景**。

**去重方式**：服务端为每个玩家缓存上次发出的条目列表，逐项比较（条目是个位数，开销可忽略）。

> ⚠️ **2026-09-19 修正**：原方案用 `ItemStack.matches` **全量比较组件**，但容器里的活工具
> 每 tick 都在被写入 `LIVING_TOOL_PROGRESS`（挖掘进度）与耐久 ⇒ **"内容永远在变"、去重彻底失效**。
> 实测日志确认退化为**每 tick 发一个包**。
>
> 改为只比较**渲染真正用到的**：命中目标 + 物品种类 + 记忆（`sameRay` / `sameTool`）。
> 📌 教训：**同步包的去重口径，应当只覆盖"消费方真正依赖的字段"** ——
> 用"全量相等"当去重条件，很容易被无关的易变字段击穿。
>
> 🔧 **2026-10-26 补正：口径对，但"消费方依赖什么"当时算漏了。**
> 那次收窄发生在**模型渲染还不存在**的时候（`LivingToolModelRenderer` 是第二天 `028ffcb` 才加的），
> 所以"渲染只依赖记忆 + 布尔"在当时成立；动画一进来，依赖集合就扩到了
> `LIVING_TOOL_PROGRESS` / `LIVING_TOOL_LAST_ACTION` / `LIVING_TOOL_DIG_TICKS`，
> 而键没跟着扩 ⇒ 方块容器形态「有模型、不转圈」（真机确认，从模型上线起就没通过）。
>
> 现已补上这三个字段。**代价很小**：进度只在「开始挖 / 挖完 / 停」时翻转
> （`LivingToolReplay#replayDig` 的 `freshStart` 分支），不是每 tick 写，
> 所以是「每挖一格约 2 个包」而不是「每 tick 一个包」；耐久等易变字段**仍然不比**。
>
> 📌 教训（比上一条更硬）：**去重键是"生产者"与"消费方"之间的一份隐式契约，
> 消费方新增依赖时，必须回头改生产者的变化检测** —— 否则失效方式是静默的
> （不报错、不掉帧，只是画面不对）。落地判据见 `LivingToolHostSyncDedupTest`
> （两个方向都钉：少比一个 ⇒ 没动画；多比一个 ⇒ 刷包）。

#### ③ 发给谁 —— 推荐：**按距离定向**

| 方案 | 评价 |
|---|---|
| a | 全服广播 —— ❌ 明确禁止（项目已有教训：`EnderChannelSyncPacket` 全服广播） |
| b | **只发半径内的在线玩家** ⭐（建议 **R = 32**，与 `LivingToolRayRenderer.MAX_DISTANCE` 对齐） |

**客户端清理**：每次收到包就**整体替换**缓存 —— 不需要处理"移除"逻辑，
玩家走远 / 世界里已无活工具时收到空（或不发但下包覆盖）即自然清空；
换维度时客户端按新维度查缓存，服务端去重键含维度 ⇒ 新维度首轮必重发并整体替换。

### 12.3 客户端如何「自己推断」动画（`K31` 修订）

> 📌 用户口径：*"客户端只需要知道两点：1. 活工具正在回放记忆 2. 活工具闲着。
> 其它的动画都从客户端自己推断播放。"*

于是状态从"细分动作（DIG / STRIP / IDLE）"**收缩为 1 bit「忙 / 闲」**，
`K31=a` 那个 `LIVING_TOOL_ACTION` 组件**直接省掉**。

客户端拿到的只有「忙 / 闲」，剩下的**全部本地推断**：

| 客户端观测 | 推断 | 播放 |
|---|---|---|
| 忙 + **该位置有破坏裂纹** | 在**挖掘**（裂纹由原版 `destroyBlockProgress` 广播，**零同步**） | 挖掘挥动，节奏跟**裂纹档位**（`K31=c`） |
| 忙 + 无裂纹 | 在**交互**（去皮 / 耕地这类一次性动作） | 一次性交互动作 |
| 闲 | 待机 | 转圈 / 摇晃 / 浮动 |

**朝向**也不需要同步：客户端自己读记忆的 `offset` 向量即可（它本来就同步着）。

⭐ **结论**：动画这一层**只剩 1 bit 需要同步**，其余全是客户端本地计算 + 原版已有广播。

### 12.4 包格式（草案）

```
varint count
for each:
    BlockPos pos            (BlockPos.STREAM_CODEC)
    varint toolCount
    for each:
        ItemStack stack     (ItemStack.STREAM_CODEC, 需 RegistryFriendlyByteBuf)
        byte state          // 0 = 空闲, 1 = 工作中（见 §12.3）
```

复用 `LivingItemSyncPacket` 已有的写法：`StreamCodec<FriendlyByteBuf, ...>` 里
cast 到 `RegistryFriendlyByteBuf`（`ItemStack.STREAM_CODEC` 需要注册表访问）。

> ⚠️ 注意 `ItemStack` **仍然要同步** —— 它不是为了动画，而是为了
> ① **画记忆射线**（需要 `LIVING_TOOL_MEMORY`）② **渲染悬浮模型**（需要物品本体）。
> 用户这次简化的是**动画状态**，不是这两项。

### 12.4 文件清单（草案）

| 文件 | 职责 |
|---|---|
| `domain/tools/LivingToolHostPacket.java` | 新 S2C 包 |
| `domain/tools/LivingToolHostSync.java` | 服务端：收集活跃容器 + 节流 + 定向广播 |
| `domain/tools/LivingToolHostClientCache.java` | 客户端缓存（整体替换） |
| `client/render/LivingToolRayRenderer.java` | 新增容器形态的读取分支 |
| `LivingItem.java` | 注册包 + 每 tick 调用广播 |

> 命名待定：`Host` / `Presence` / `Float` 均可，先不定死。

### 12.5 边界情况

| 情况 | 处理 |
|---|---|
| **大箱子两格** | 同步 `getBlockPos()`（第一格）即可；渲染若需两格可后补 `getAssociatedBlockPositions()` |
| **跨维度** | 每条登记**自带上报维度**，flush 只取本维度条目（§12.6）；包里仍只带 flush 维度 |
| **容器被破坏** | 下一轮收集时条目消失 → 该玩家签名变化 → 发新包 → 客户端整体替换 ✅ |
| **容器内容变了**（耐久 / 记忆） | 每轮收集的都是**当前** ItemStack → 签名变化 → 自动发 ✅ |
| **玩家刚进 / 换维度** | 首轮必发（去重键含维度：即便条目与上一维度完全相同也发新维度包，否则客户端按新维度查缓存为空）✅ |

### 12.6 跨维度铁律（2026-10-27 审查修，与 `BeaconPlayerHostSync` 同一条）

**登记表是全服一张，flush 是逐维度调用的 ⇒ 登记表绝不能在 flush 里清。**

- **PLAYER 宿主的上报来自玩家循环**（`onServerTick` 里玩家背包在维度循环**之前**统一处理）
  ⇒ 若 flush 抽干登记表，第一个 flush（主世界恒先）把全表抽走，
  非主世界玩家条目又被 `resolveHostPos` 按「owner 在本维度」丢弃
  ⇒ **地狱 / 末地玩家的随身背包条目永远发不出去**（背包活工具不渲染 + 客户端辅助缺加成），
  且错误自锁（`lastSent` 被空表覆盖后下一 tick 发空包清客户端）。
  引入 PLAYER 宿主上报（10-26）之前上报只来自各维度世界容器（维度内自产自销），
  抽干恰好无害 —— 旧写法因此被保留，PLAYER 一接上就爆。
- **修法**：清表在 `beginTick()`（tick 开头，玩家循环之前）；flush 只读；
  每条登记自带上报维度（`report(host, dimension, tools)`），flush 按维度取
  —— 方块 / 实体宿主的跨维度隔离**从「抽干顺序」的隐式约定变成显式判定**
  （同坐标方块在两维度都存在，没有显式维度就会互相漏）。
- 回归：`LivingToolHostSyncDimensionTest`（两个 `ServerLevel` 替身驱动双维度 flush；含「切维度条目相同也必须重发新维度包」）、`BeaconChestHostDimensionTest` / `BeaconPlayerHostSyncTest` 同型用例，`BroadcastDedupTest` 钉 `needsResend` 的维度优先判据。

---

## 13. 官方 API 审查（2026-09-24）

> 对活工具 / 活武器做了一次「有没有官方 API 可用」的审查。
> **起因**：需要"无视实体无敌帧打出多段伤害"时，我 grep 到 `hurt()` 里的
> `getPostAttackInvulnerabilityTicks()` 却没深追，直接去改 `invulnerableTime` 字段 ——
> 而正解是 NeoForge 官方接口。
> ⇒ 排查铁律已写进 [AGENTS.md](../../AGENTS.md)「排查铁律：原版机制挡路时」。

| 点 | 审查前 | 官方 API 存在？ | 结论 |
|---|---|---|---|
| **朝向** `faceTarget` | 手写公式反解 | ✅ `LivingEntity#lookAt(Anchor, Vec3)` | 🔧 **已改用官方** |
| 属性同步 `equipTool` | 复刻 private 方法 | ❌ `detectEquipmentUpdates` / `collectEquipmentChanges` / `handleEquipmentChanges` **全是 private** | 保留（**已确认无入口**） |
| **位置类附魔效果** | 原漏了 | ✅ `EnchantmentHelper.runLocationChangedEffects` / `stopLocationBasedEffects` | 🔧 **已补** |
| 攻击冷却 | override `getAttackStrengthScale` | ❌ 只有 `resetAttackStrengthTicker()`（设 0，不是设满） | 保留（**唯一解**） |
| 实体检测 | `ProjectileUtil.getEntityHitResult` | ✅ 已用 | ✅ |
| 方块扫描 | `BlockGetter.traverseBlocks` | ✅ 已用（2026-09-23 从固定步长改来） | ✅ |
| 可空 `BlockPos` 编码 | 手写 | ❌ `ByteBufCodecs.optional(BlockPos.STREAM_CODEC)` 泛型不匹配（`BlockPos.STREAM_CODEC` 是 `StreamCodec<ByteBuf,…>`） | 保留 |
| 无敌帧（辅助攻击待做） | — | ✅ `LivingIncomingDamageEvent#getContainer().setPostAttackInvulnerabilityTicks(0)` | **待实现，用官方** |

### 13.1 `faceTarget` 改用官方 `lookAt` 的收益

官方 `Entity#lookAt` 除了设 `XRot / YRot`，还会同步：

- `yHeadRot` —— 部分模组读的是头部朝向
- `yBodyRot / yBodyRotO / yHeadRotO`（`LivingEntity` 覆写补的）
- **`xRotO / yRotO`（上一帧值）** —— ⚠️ **手写反解会漏掉** ⇒ 客户端插值时朝向会"甩一下"

⭐ **Anchor 必须传 `FEET`**：起点取实体脚部 = 我们 `setPos` 的 `origin`，与记忆射线起点一致。
⚠️ 用 `EYES` 会偏高约 1.6 格 ⇒ 近处目标角度偏差明显。

> 📌 不矛盾于"录制用眼睛"：录制决定 `offset`；回放用 `origin` 重放；
> `faceTarget` 只需保证 FakePlayer 的视线起点 == `origin`（射线起点）。

### 13.2 位置类附魔效果：只在「换了另一把」时触发

`equipTool` **每 tick 都被调用**，而原版位置类效果只在**装备变化**时触发 ⇒
无条件调用会被每 tick 重复触发。故用 `ItemStack.isSameItem` 判断：

```java
boolean changed = !ItemStack.isSameItem(stack, this.lastEquipped);
this.setItemInHand(MAIN_HAND, stack);        // ← 每次都要（耐久会变，回放读的就是它）
if (changed) {
    addEnchantmentModifiers(stack);
    runLocationChangedEffects(stack);         // ← 只在切换时
}
```

> ⚠️ **手上的物品必须每次更新**（攻击 / 挖掘会扣耐久）；只有属性与效果走 `changed` 分支。
> ⚠️ 用 `isSameItem`（只比类型）而非 `matches` —— 后者会因耐久变化每 tick 判为"变了"。
