# Living Map & Living Ender Pearl (活地图 & 活末影珍珠) 技术文档

> **适用版本**: Minecraft 1.21.1

## 目录

- [§0 玩法定义](#0-玩法定义)
- [1. 架构概览](#1-架构概览)
  - [1.1 什么是活地图传送？](#11-什么是活地图传送)
  - [1.2 数据流总览图](#12-数据流总览图)
  - [1.3 核心设计原则](#13-核心设计原则)
- [2. 活末影珍珠：冷却机制](#2-活末影珍珠冷却机制)
  - [2.1 使用原版冷却系统](#21-使用原版冷却系统)
  - [2.2 传送消耗](#22-传送消耗)
- [3. 活地图：视角→目标映射算法](#3-活地图视角目标映射算法)
  - [3.1 核心公式](#31-核心公式)
  - [3.2 Pitch 映射关系](#32-pitch-映射关系)
  - [3.3 原点选择逻辑](#33-原点选择逻辑)
  - [3.4 射线-矩形相交算法](#34-射线-矩形相交算法)
- [4. 活地图：传送执行](#4-活地图传送执行)
  - [4.1 传送流程](#41-传送流程)
  - [4.2 地面Y坐标](#42-地面y坐标)
  - [4.3 传送优先级](#43-传送优先级)
  - [4.4 三个传送场景](#44-三个传送场景)
  - [4.5 旗帜传送](#45-旗帜传送)
  - [4.6 可传送图标传送](#46-可传送图标传送)
  - [4.7 传送参数](#47-传送参数)
- [5. 活地图：客户端标记渲染](#5-活地图客户端标记渲染)
  - [5.1 渲染方式](#51-渲染方式)
  - [5.2 标记样式](#52-标记样式)
  - [5.3 客户端图标检测](#53-客户端图标检测)
  - [5.4 渲染代码结构](#54-渲染代码结构)
- [6. 元数据同步：LivingMapMetadataPacket](#6-元数据同步livingmapmetadatapacket)
  - [6.1 为什么需要自定义同步包？](#61-为什么需要自定义同步包)
  - [6.2 数据包结构](#62-数据包结构)
  - [6.3 发送时机](#63-发送时机)
  - [6.4 客户端缓存](#64-客户端缓存)
- [7. 客户端数据不可靠问题与解决方案](#7-客户端数据不可靠问题与解决方案)
  - [7.1 问题根源](#71-问题根源)
  - [7.2 解决方案演进](#72-解决方案演进)
  - [7.3 维度判断的重要性](#73-维度判断的重要性)
- [8. 展示框地图传送](#8-展示框地图传送)
  - [8.1 功能概述](#81-功能概述)
  - [8.2 事件拦截](#82-事件拦截)
  - [8.3 hitVec → 地图像素坐标](#83-hitvec--地图像素坐标)
  - [8.4 传送流程](#84-传送流程)
  - [8.5 安全物品返回](#85-安全物品返回)
  - [8.6 framePos 获取方式](#86-framepos-获取方式)
- [9. 展示框地图：客户端光标渲染](#9-展示框地图客户端光标渲染)
  - [9.1 渲染方式](#91-渲染方式)
  - [9.2 上下文区分](#92-上下文区分)
  - [9.3 光标位置计算](#93-光标位置计算)
  - [9.4 光标样式](#94-光标样式)
  - [9.5 渲染代码结构](#95-渲染代码结构)
- [10. 活空地图：远程开图](#10-活空地图远程开图)
  - [10.1 功能概述](#101-功能概述)
  - [10.2 距离公式](#102-距离公式)
  - [10.3 目标位置计算](#103-目标位置计算)
  - [10.4 事件实现](#104-事件实现)
  - [10.5 与原版行为的差异](#105-与原版行为的差异)
  - [10.6 设计决策](#106-设计决策)
  - [10.7 结构标记（StructureMapDecorator）](#107-结构标记structuremapdecorator)
- [11. 骑乘传送与 Sable 飞艇兼容](#11-骑乘传送与-sable-飞艇兼容)
  - [11.1 骑乘传送](#111-骑乘传送)
  - [11.2 Sable 飞艇传送](#112-sable-飞艇传送)
  - [11.3 Sable 软依赖架构](#113-sable-软依赖架构)
  - [11.4 构建配置](#114-构建配置)
- [12. 关键类和职责](#12-关键类和职责)
- [13. 已知问题与修复记录](#13-已知问题与修复记录)
  - [v1 → v2：标记不能覆盖全图](#v1--v2标记不能覆盖全图)
  - [v2 → v3：视角联动别扭](#v2--v3视角联动别扭)
  - [v3 → v4：标记以地图中心为零点](#v3--v4标记以地图中心为零点)
  - [v4 → v5：传送传到地底](#v4--v5传送传到地底)
  - [v5 → v6：维度判断不可靠](#v5--v6维度判断不可靠)
  - [v6 → v7：远距离传送掉入虚空](#v6--v7远距离传送掉入虚空)
  - [v7 → v8：旗帜传送位置错误](#v7--v8旗帜传送位置错误)
  - [v8 → v9：标记样式改为原版准心](#v8--v9标记样式改为原版准心)
  - [v9 → v10：客户端旗帜/宝藏检测不工作](#v9--v10客户端旗帜宝藏检测不工作)
  - [v10 → v11：传送后光标物品消失](#v10--v11传送后光标物品消失)
  - [v11 → v12：展示框传送位置偏离（边框偏移错误）](#v11--v12展示框传送位置偏离边框偏移错误)
  - [v12 → v13：展示框传送位置偏离（framePos 获取错误）](#v12--v13展示框传送位置偏离framepos-获取错误)
  - [v13 → v14：展示框光标左右方向反转](#v13--v14展示框光标左右方向反转)
  - [v14 → v15：展示框旋转后光标方向错误](#v14--v15展示框旋转后光标方向错误)
  - [v15 → v16：地板/天花板展示框光标方向错误](#v15--v16地板天花板展示框光标方向错误)
  - [v16 → v17：骑乘传送与 Sable 飞艇兼容](#v16--v17骑乘传送与-sable-飞艇兼容)
  - [v17 → v18：代码重构 + 事件取消修复](#v17--v18代码重构--事件取消修复)
  - [v18 → v19：冷却系统改用原版 ItemCooldowns](#v18--v19冷却系统改用原版-itemcooldowns)
  - [v19 → v20：Sable 飞艇超远距离传送"飞快移动" + 站在飞艇上虚空掉落](#v19--v20sable-飞艇超远距离传送飞快移动--站在飞艇上虚空掉落)
  - [v20 → v21：站在飞艇上仅传送飞艇不传送玩家](#v20--v21站在飞艇上仅传送飞艇不传送玩家)
  - [v21 → v22：跨维度坐骑传送仅传送坐骑不传送玩家](#v21--v22跨维度坐骑传送仅传送坐骑不传送玩家)
  - [v22 → v23：多乘客载具传送处理](#v22--v23多乘客载具传送处理)
  - [v23 → v24：飞艇上多玩家传送同步](#v23--v24飞艇上多玩家传送同步)
  - [v24 → v25：站在飞艇上远距离传送"虚空无限下坠"](#v24--v25站在飞艇上远距离传送虚空无限下坠)
  - [v25 → v26：站在飞艇上只传送玩家，不传送飞艇](#v25--v26站在飞艇上只传送玩家不传送飞艇)
  - [v26 → v27：只有骑乘者随飞艇传送](#v26--v27只有骑乘者随飞艇传送)
  - [v27 → v28：传送逻辑全面修复](#v27--v28传送逻辑全面修复)
  - [v28 → v29：安全Y坐标区分天花板维度](#v28--v29安全y坐标区分天花板维度)
  - [v29 → v30：GUI传送堆叠珍珠全部消耗 + 光标遮挡 + 扩展地图装饰](#v29--v30gui传送堆叠珍珠全部消耗--光标遮挡--扩展地图装饰)
  - [v30 → v31：扩展地图左上角传送位置错误 + 光标隐藏坐标bug + 光标形状改为十字形](#v30--v31扩展地图左上角传送位置错误--光标隐藏坐标bug--光标形状改为十字形)
  - [v31 → v32：交互拦截精简 + 单个活地图UV传送 + 光标隐藏 + 左上角传送修复](#v31--v32交互拦截精简--单个活地图uv传送--光标隐藏--左上角传送修复)
  - [v32 → v33：未探索区域传送——消耗一组活末影珍珠](#v32--v33未探索区域传送消耗一组活末影珍珠)
  - [v33 → v34：同维度载具传送客户端位置不同步导致抽搐](#v33--v34同维度载具传送客户端位置不同步导致抽搐)
  - [v34 → v35：光标逻辑清理 + tooltip拦截 + 十字光标修复 + 未探索消耗从背包凑](#v34--v35光标逻辑清理--tooltip拦截--十字光标修复--未探索消耗从背包凑)
  - [v35 → v36：容器区块缓存遍历 ConcurrentModification 导致服务器崩溃](#v35--v36容器区块缓存遍历-concurrentmodification-导致服务器崩溃)
  - [v36 → v37：活末影珍珠查找遗漏副手槽位](#v36--v37活末影珍珠查找遗漏副手槽位)
  - [v37 → v38：展示框活地图传送时客户端未取消事件导致地图旋转](#v37--v38展示框活地图传送时客户端未取消事件导致地图旋转)
  - [v38 → v39：创造模式 GUI 传送单个活地图失败（SlotWrapper 索引不匹配）](#v38--v39创造模式-gui-传送单个活地图失败slotwrapper-索引不匹配)
  - [v39 → v40：跨地图传送首次传送到基岩层](#v39--v40跨地图传送首次传送到基岩层)
  - [v40 → v41：可传送图标扩展至33种 + 准心颜色统一](#v40--v41可传送图标扩展至33种--准心颜色统一)
  - [v41 → v42：修复远距离传送后服务端卡死](#v41--v42修复远距离传送后服务端卡死)
  - [v42 → v43：远程开图预渲染生物群系轮廓](#v42--v43远程开图预渲染生物群系轮廓)
  - [v43 → v44：远程开图结构标记（创建时搜索）](#v43--v44远程开图结构标记创建时搜索)
  - [v44 → v45：结构标记改为懒标记（玩家靠近时扫描）](#v44--v45结构标记改为懒标记玩家靠近时扫描)
  - [v45 → v46：Mixin 兼容性优化](#v45--v46mixin-兼容性优化)
  - [v46 → v48：探索性优化——区块加载优化（v50 已回退）](#v46--v48探索性优化区块加载优化v50-已回退)
  - [v48 → v49：手持传送客户端事件取消修复——空白等待的真正根因](#v48--v49手持传送客户端事件取消修复空白等待的真正根因)
  - [v49 → v50：代码清理——移除过度优化](#v49--v50代码清理移除过度优化)
  - [v50 → v51：真正的根因——原版 MapItem.update() 同步阻塞](#v50--v51真正的根因原版-mapitemupdate-同步阻塞)
  - [v51 → v52：地下结构独立图标 + 模组结构覆盖修复](#v51--v52地下结构独立图标--模组结构覆盖修复)
  - [v52 → v53：物品栏活地图图标改用原版羊皮纸底图 + 未探索区域去黑](#v52--v53物品栏活地图图标改用原版羊皮纸底图--未探索区域去黑)
  - [v53 → v54：全量代码审查修复](#v53--v54全量代码审查修复)
  - [v54 → v55：重进存档后容器内活地图渲染消失](#v54--v55重进存档后容器内活地图渲染消失)
  - [v55 → v56：绳索连接的航空学载具传送拉爆物理](#v55--v56绳索连接的航空学载具传送拉爆物理)
  - [v56 → v57：高视距频繁传送卡死（区块生成风暴）](#v56--v57高视距频繁传送卡死区块生成风暴)
  - [v57 → v58：精妙背包界面里扩展地图完全不渲染（渲染挂点）](#v57--v58精妙背包界面里扩展地图完全不渲染渲染挂点)
  - [v58 → v59：藏宝图活化后出现两枚红叉（结构标记落点口径）](#v58--v59藏宝图活化后出现两枚红叉结构标记落点口径)

---

## §0 玩法定义

> **实现入口**：`living/domain/map/` —— 关键类：`LivingMapFunction` / `LivingEnderPearlFunction`（功能入口）·
> `MapTeleportExecutor`（传送执行器）· `MapCoordHelper`（UV 坐标换算）· `MapRegistration`（域注册）

> **性质**：本节「规则」是**契约**（违反即 bug），不是实现细节 —— 它是本子系统
> **功能需求的来源**与**行为对错的判据**。⚠️ **只写规则与语义**；数值与操作步骤归实现层。

**语义**：**活地图传送 = 跨维度传送机制**，由**两个活物品协同**：
**活地图**（`filled_map` + 活标记）提供坐标系与目标计算；**活末影珍珠**（`ender_pearl` + 活标记）
提供传送能力与冷却。玩家手持活地图，按**视角方向**在地图上标记目标，右键**消耗活末影珍珠**传送过去。

**获取**：原版地图 / 末影珍珠 + 活化。

**核心循环**：手持活地图 → 按视角方向出现目标标记 → 右键（消耗活末影珍珠）→ **传送到目标位置**。

**规则**（违反即 bug）：

| # | 规则 | 为什么 / 后果 |
|---|---|---|
| 1 | **两个物品协同**：地图给坐标，珍珠给传送 | 缺一不可 |
| 2 | **目标由视角方向决定**（不是准星射线） | 见 §3「视角 → 目标映射算法」 |
| 3 | **传送消耗活末影珍珠 + 冷却** | 限流（冷却见 §2） |
| 4 | 地图**元数据由服务端权威同步**（`LivingMapMetadataPacket`） | 客户端不自行推导 |
| 5 | 客户端**标记渲染**与元数据一致 | 见 §5 客户端标记渲染 |
| 6 | GUI 点击传送走**数据包**（`LivingMapGuiTeleportPacket`） | 容器界面内的传送入口 |
| 7 | **落点不做地形避险**：指哪传哪 —— 不扫描安全地形、不抬升避岩浆、不修正嵌基岩 | 传送是玩家对坐标的选择；替玩家避险会让同一坐标在不同地形下落到不同位置（`D-map-01`，2026-10-28 定案） |

**能力清单**：✅ 视角 → 目标映射 · ✅ 跨维度传送 · ✅ 珍珠消耗 + 冷却 · ✅ 元数据同步
· ✅ 客户端标记渲染 · ✅ GUI 点击传送

**验证入口**：`MapCoordHelperTest`（坐标换算）· §6 测试节 · §附录/验证清单（如有）

---

## 1. 架构概览

### 1.1 什么是活地图传送？

活地图传送是一种**跨维度传送机制**：玩家手持活地图（Living Map）时，根据视角方向在地图上标记目标位置，右键消耗活末影珍珠（Living Ender Pearl）传送到该位置。

两个活物品协同工作：
- **活地图**（`minecraft:filled_map` + 活物品标记）：提供地图坐标系和目标计算
- **活末影珍珠**（`minecraft:ender_pearl` + 活物品标记）：提供传送能力和冷却机制

### 1.2 数据流总览图

```
┌─────────────────────────────────────────────────────────────────────┐
│                     活地图传送 完整数据流                             │
│                                                                     │
│  服务器端（权威数据源）                                               │
│  ┌─────────────────────────────────────────────────────────────┐   │
│  │  MapItemSavedData（存档NBT）                                 │   │
│  │    centerX = 1024          ← 地图中心X（世界坐标）            │   │
│  │    centerZ = 512           ← 地图中心Z（世界坐标）            │   │
│  │    dimension = overworld   ← 地图维度                        │   │
│  │    scale = 0               ← 缩放等级                        │   │
│  │    colors[16384]           ← 地形颜色数据                    │   │
│  └─────────────────────────────────────────────────────────────┘   │
│          │                              │                           │
│          │ 元数据同步包                  │ 右键传送                  │
│          ▼                              ▼                           │
│  ┌──────────────────┐         ┌──────────────────────────┐        │
│  │ LivingMapMetadata│         │ LivingMapEventHandler    │        │
│  │ Packet (变化时发) │         │ .onRightClickItem        │        │
│  │ mapId, centerX,  │         │                          │        │
│  │ centerZ, dimKey  │         │ 1. 检查活地图+活珍珠      │        │
│  └──────────────────┘         │ 2. getTargetFromYawPitch │        │
│          │                    │ 3. MapTeleportExecutor    │        │
│          │                    │    → 旗帜/宝藏/已探索     │        │
│          ▼                    │    → TeleportHelper传送   │        │
│  客户端                        └──────────────────────────┘        │
│  ┌──────────────────┐                                             │
│  │ LivingMapClient  │                                             │
│  │ Cache            │                                             │
│  │ mapId → {centerX,│                                             │
│  │  centerZ, dim}   │                                             │
│  └──────────────────┘                                             │
│          │                                                         │
│          ▼                                                         │
│  ┌──────────────────────────────────────────────────────────┐     │
│  │ ItemInHandRendererMixin（每帧渲染）                        │     │
│  │                                                          │     │
│  │ 1. 从缓存获取 centerX/centerZ/dimension                  │     │
│  │ 2. 用本地 yaw/pitch 计算目标像素坐标                      │     │
│  │ 3. 在3D空间中渲染十字准星标记                              │     │
│  └──────────────────────────────────────────────────────────┘     │
└─────────────────────────────────────────────────────────────────────┘
```

### 1.3 核心设计原则

**服务器提供"地图信息"，客户端提供"视角信息"，两者在客户端合在一起算出标记位置。**

- 服务器端持有地图的真实元数据（centerX/centerZ/dimension），通过自定义网络包同步给客户端
- 客户端持有玩家的实时视角（yaw/pitch），每帧本地计算标记位置，零延迟
- 传送逻辑完全在服务器端执行，客户端无法伪造传送目标

---

## 2. 活末影珍珠：冷却机制

### 2.1 使用原版冷却系统

活末影珍珠使用 Minecraft 原版的 `player.getCooldowns()` 冷却系统，而非自定义 DataComponent。

```java
// 检查冷却
player.getCooldowns().isOnCooldown(Items.ENDER_PEARL)

// 设置冷却
player.getCooldowns().addCooldown(Items.ENDER_PEARL, 40)
```

**为什么用原版而非自定义？**

| 对比项 | 自定义 DataComponent | 原版 ItemCooldowns |
|--------|---------------------|-------------------|
| 冷却存储 | 每个物品栈独立 | 按物品类型共享 |
| tick 逻辑 | 需手动 tick + syncSlotToClients | `Player.tick()` 自动调用 |
| 客户端显示 | 需自定义 tooltip | 原版扫光动画（sweep）自动显示 |
| 跨栈冷却 | ❌ 每个珍珠独立冷却 | ✅ 所有末影珍珠共享冷却 |
| 代码量 | DataComponent + tick + tooltip + sync | 2 行调用 |

原版冷却按 `Items.ENDER_PEARL` 类型，活珍珠和普通珍珠共享冷却，防止绕过冷却。

### 2.2 传送消耗

| 模式 | 已探索区域 | 未探索区域 |
|------|-----------|-----------|
| 生存模式 | 消耗 1 个活末影珍珠（`shrink(1)`） | 消耗 16 个活末影珍珠（从整个背包凑齐，`consumeFromInventory`） |
| 创造模式 | 不消耗 | 不消耗 |

---

## 3. 活地图：视角→目标映射算法

### 3.1 核心公式

将玩家的 yaw（水平朝向）和 pitch（俯仰角度）映射到地图上的目标像素坐标：

```
方向向量：
  dx = -sin(yaw)
  dz = cos(yaw)

原点选择：
  玩家在地图内 + 同维度 → 原点 = 玩家位置
  否则                  → 原点 = 地图中心

最大距离：
  maxDist = calcMaxDistToMapEdge(原点, 方向, 地图边界)

实际距离：
  distance = ((90° - pitch) / 90°) × maxDist
  distance = clamp(distance, 0, maxDist)

目标世界坐标：
  targetX = originX + dx × distance
  targetZ = originZ + dz × distance

目标像素坐标：
  mapX = (targetX - centerX) / scale + 64
  mapY = (targetZ - centerZ) / scale + 64
```

### 3.2 Pitch 映射关系

| pitch | 含义 | 距离 |
|-------|------|------|
| 90° | 低头看脚下 | 0（标记在原点） |
| 45° | 斜看 | maxDist / 2 |
| 0° | 平视 | maxDist（标记在地图边缘） |

低头→标记近，平视→标记远，符合直觉。

### 3.3 原点选择逻辑

```
玩家在地图内？
  ┌─ 是（playerMapX ∈ [0,128) 且 playerMapY ∈ [0,128)）
  │   且 同维度？
  │   ┌─ 是 → 原点 = 玩家位置（以玩家箭头为零点）
  │   └─ 否 → 原点 = 地图中心
  └─ 否 → 原点 = 地图中心
```

**为什么区分？**

- 玩家在地图内时，标记以玩家箭头为起点，转动视角时标记自然跟随
- 玩家在地图外时（距离太远或跨维度），玩家箭头不在地图上，以地图中心为起点更合理

### 3.4 射线-矩形相交算法

`calcMaxDistToMapEdge` 计算从原点沿方向到地图矩形边界的最大距离：

```
地图边界：
  minX = centerX - 64 × scale
  maxX = centerX + 64 × scale
  minZ = centerZ - 64 × scale
  maxZ = centerZ + 64 × scale

对每条边界：
  如果 dx > 0 → 到右边界的距离 = (maxX - originX) / dx
  如果 dx < 0 → 到左边界的距离 = (minX - originX) / dx
  同理处理 dz

maxDist = 四条边界距离中的最小正值
```

这确保标记不会超出地图范围，且当原点不在地图中心时仍能覆盖全图。

---

## 4. 活地图：传送执行

### 4.1 传送流程

```
右键活地图
  │
  ├─ 检查：是否手持活地图？是否有活末影珍珠？
  │
  ├─ 计算：getTargetFromYawPitch → 目标像素坐标 + 世界坐标
  │
  ├─ 检查：目标是否在地图范围内 [0, 128)？
  │
  ├─ 委托：MapTeleportExecutor.execute()
  │   ├─ 旗帜命中？→ TeleportHelper.teleportToBanner（精确旗帜坐标，不走地表高度）
  │   ├─ 红色大叉叉命中？→ resolveTargetPointWorldPos → TeleportHelper.teleportToMapPosition
  │   ├─ 未探索？
  │   │   ├─ 创造模式 → TeleportHelper.teleportToMapPosition（免费传送）
  │   │   ├─ 生存模式 + 背包珍珠 ≥ 16 → TeleportHelper.teleportToMapPosition（消耗16个）
  │   │   └─ 生存模式 + 背包珍珠 < 16 → 提示"需要16个活末影珍珠"，返回失败
  │   └─ 已探索？→ TeleportHelper.teleportToMapPosition（消耗1个）
  │
  └─ TeleportHelper.executeTeleport（实际传送）
      ├─ TeleportHelper.teleportToMapPosition 中 getChunk() + getHeight() 获取地表高度
      ├─ 玩家在 Sable 飞艇上？
      │   ├─ 跨维度 → 拒绝，提示"权能不足"
      │   └─ 同维度 → teleportSubLevel 瞬移飞艇
      ├─ 普通骑乘？
      │   ├─ 跨维度 → vehicle.changeDimension()（原版内部处理乘客传送和重新骑乘）
      │   └─ 同维度 → 乘客下车 → 传送坐骑 → 传送玩家+其他乘客 → 重新骑乘
      ├─ 无骑乘 → player.changeDimension() / player.teleportTo()（内部 POST_TELEPORT ticket 异步加载）
      ├─ 重置坠落距离
      ├─ 传送粒子效果（PORTAL）+ 音效（ENDERMAN_TELEPORT）
      ├─ 5点坠落伤害
      └─ 消耗珍珠 + 设置冷却（40 tick）
```

### 4.2 地面Y坐标

```java
int chunkX = (int) worldX >> 4;
int chunkZ = (int) worldZ >> 4;
LevelChunk chunk = targetLevel.getChunk(chunkX, chunkZ);
int safeY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) worldX, (int) worldZ);
double destY = safeY + 1.0;
```

- `getHeight` 返回「最高阻挡方块自身的 Y」，**+1** 才是站立面（漏 +1 会把玩家脚嵌进方块）。
- **不做地形安全检查**（A3 定案 2026-10-27）：指哪传哪，卡墙、岩浆、虚空由玩家自己选择；虚空柱（高度图返回世界下限）照传不拒。

使用原版 `getChunk()` + `getHeight()` 获取地形高度。已加载区块瞬间返回，未加载区块由原版 `POST_TELEPORT` ticket 机制异步加载（`changeDimension`/`teleportTo` 内部触发）。

### 4.3 传送优先级

传送时按以下优先级依次检测：

```
1. 旗帜命中（5像素半径内）
   → 传送到旗帜精确位置（bannerPos.getY() + 1.0），不走地表高度
   → 旗帜本身需要两格空间，位置安全
   → 消耗1个活末影珍珠（生存模式）

2. 可传送图标命中（5像素半径内）
   → 支持33种图标类型（详见下方"可传送图标类型"）
   → 优先从 MAP_DECORATIONS 组件读取精确世界坐标
   → 组件缺失时回退到像素→世界坐标转换
   → 传送到目标位置的地表高度
   → 消耗1个活末影珍珠（生存模式）

3. 已探索区域
   → 传送到目标位置的地表高度
   → 消耗1个活末影珍珠（生存模式）

4. 未探索区域
   → 创造模式：免费传送
   → 生存模式 + 背包珍珠总数 ≥ 16：消耗16个活末影珍珠（从整个背包凑齐），传送到目标位置
   → 生存模式 + 背包珍珠总数 < 16：拒绝传送，提示"此区域尚未探索，需要一组（16个）活末影珍珠才能传送"
```

**可传送图标类型（33种）**：

| 类别 | 图标类型 | 传送目标 | 获取方式 |
|------|---------|---------|---------|
| 玩家 | `player` | 该玩家实时位置 | 地图范围内其他玩家自动出现 |
| 物品帧 | `frame` | 物品帧方块位置 | 地图放入物品帧自动出现 |
| 自定义标记 | `red_marker`, `blue_marker` | 命令设置的固定坐标 | `/give` + 数据包 |
| 目标标记 | `target_x`, `target_point`, `red_x` | 命令/DataComponent设置的坐标 | 沉船宝箱、命令、数据包 |
| 结构 | `mansion`, `monument`, `jungle_temple`, `swamp_hut`, `trial_chambers` | 结构生成位置 | 制图师村民交易 |
| 村庄 | `village_desert`, `village_plains`, `village_savanna`, `village_snowy`, `village_taiga` | 村庄生成位置 | 制图师村民交易 |
| 旗帜 | `banner_white` ~ `banner_black`（16色） | 旗帜方块精确 BlockPos | 地图范围内放置旗帜自动出现 |

**不可传送图标（2种）**：`player_off_map`、`player_off_limits`——坐标被截断到地图边缘（±128/127），不是真实位置。

**未探索区域传送的设计意图**：活空地图远程开图创建的地图，其目标区域在地图上是未探索的。消耗一组珍珠作为"强行撕裂空间"的代价，既保留了传送能力，又设置了合理的门槛。消耗时从整个背包凑齐16个（`LivingEnderPearlFunction.consumeFromInventory`），不要求单个栈满16。

### 4.4 三个传送场景

三个场景的传送优先级和消耗逻辑共享（最终都调用 `MapTeleportExecutor.execute()`），但**珍珠查找方式不同**：

| 场景 | 触发方式 | 目标计算 | 珍珠查找 | 入口类 |
|------|---------|---------|---------|--------|
| 手持传送 | 右键活地图 | 视角（yaw/pitch）→射线→像素坐标 | 整个背包 `findInInventory` | `LivingMapEventHandler` |
| 展示框传送 | 右键展示框上的活地图 | hitVec→UV→像素坐标 | 主/副手 `resolvePearlStack` | `ItemFrameMapTeleportHandler` |
| GUI传送 | 右键扩展地图/单个活地图 | 鼠标坐标→UV→像素坐标 | 主/副手 `resolvePearlStack` | `AbstractContainerScreenMixin` → `LivingMapGuiTeleportPacket` |

**为什么查找方式不同**：

- **手持传送**：玩家手持活地图，珍珠只能在背包里，所以遍历整个背包查找
- **展示框传送**：玩家手持活末影珍珠右键展示框，珍珠必须在手上
- **GUI传送**：玩家手持活末影珍珠右键地图，珍珠必须在手上

**消耗差异**：

| 消耗场景 | 手持传送 | 展示框/GUI传送 |
|---------|---------|--------------|
| 已探索 | 从找到的第一个栈 `shrink(1)` | 从主/副手栈 `shrink(1)` |
| 未探索 | `consumeFromInventory(player, 16)` 从整个背包凑 | `consumeFromInventory(player, 16)` 从整个背包凑 |
| 未探索判断 | `countInInventory(player) >= 16` | `countInInventory(player) >= 16` |

### 4.5 旗帜传送

旗帜传送使用 `MapBanner.pos()` 获取精确世界坐标，直接传送到旗帜所在位置（`bannerPos.getY() + 1.0`），不走 `findSafeY` 地表高度。这样旗帜在地底等位置时也能精准到达。

### 4.6 可传送图标传送

除旗帜外，所有可传送图标（33种中的非旗帜31种）通过 `MapCoordHelper.findTargetPointHit()` 检测，传送坐标获取分两步：

1. **优先路径**：从物品的 `DataComponents.MAP_DECORATIONS` 组件读取匹配条目的精确世界坐标（`entry.x()`, `entry.z()`）
2. **回退路径**：组件缺失时，从 `MapDecoration` 的像素坐标反推世界坐标（有缩放精度损失）

**图标判定逻辑**：`MapCoordHelper.isTeleportableType(decoration)` 检查 decoration 的注册名路径是否在 `TELEPORTABLE_DECORATION_PATHS` 常量集中。该集合包含 33 个路径字符串，排除了 `player_off_map` 和 `player_off_limits`（坐标被截断到地图边缘，不是真实位置）。

> **注意**：`red_x` 等图标的 `explorationMapElement()` 返回 `false`，不能用此方法过滤。必须使用注册名精确匹配。

### 4.7 传送参数

| 参数 | 值 | 说明 |
|------|-----|------|
| 冷却 | 40 tick (2秒) | 防止频繁传送 |
| 坠落伤害 | 5.0 | 模拟末影珍珠伤害 |
| 珍珠消耗（已探索） | 1个 | 生存模式消耗，创造模式不消耗 |
| 珍珠消耗（未探索） | 16个（从整个背包凑齐） | 生存模式从背包凑齐16个，创造模式不消耗 |
| 粒子效果 | PORTAL | 传送点 + 出发点（跨维度时） |
| 音效 | ENDERMAN_TELEPORT | 传送点 |

---

## 5. 活地图：客户端标记渲染

### 5.1 渲染方式

通过 Mixin 注入到 `ItemInHandRenderer.renderMap()` 方法的 TAIL，在3D空间中渲染标记。

**为什么用 Mixin 而不是 GUI Overlay？**

GUI Overlay 在屏幕2D空间渲染，而地图在3D空间渲染（有透视变换）。两者的坐标系不匹配，导致标记位置偏移。Mixin 注入到 `renderMap` 可以复用相同的 `PoseStack`，在3D空间中精确对齐。

### 5.2 标记样式

使用原版准心纹理（`minecraft:hud/crosshair`）通过 `GuiSpriteManager` 获取 sprite，以 `RenderType.text()` 渲染到地图上。

**颜色三档**：

| 颜色 | 条件 | 说明 |
|------|------|------|
| 🟠 橙色 `0xFFFFAA00` | 准心命中任意可传送图标 | 旗帜/结构/村庄/红X/玩家等 |
| 🟢 绿色 `0xFF00FF00` | 已探索区域 | 可传送 |
| 🔴 红色 `0xFFFF3333` | 未探索区域 | 不可传送 |

命中可传送图标时，准心稍大（halfSize = 5.0 vs 4.0），提供视觉"锁定"反馈。

**渲染参数**：
- 纹理来源：`GuiSpriteManager.getSprite("minecraft:hud/crosshair")`
- 渲染类型：`RenderType.text(sprite.atlasLocation())`
- 顶点格式：`addVertex().setColor(r,g,b,a).setUv(u,v).setLight(packedLight)`
- 渲染层级：z = -0.03（略低于地图纹理，避免 z-fighting）

### 5.3 客户端图标检测

客户端无法使用 `mapData.getBanners()`（数据不传输），改用 `mapData.getDecorations()` 检测：

| 检测方法 | 数据来源 | 过滤条件 | 用途 |
|---------|---------|---------|------|
| `isTeleportableDecorationHit` | `getDecorations()` | 注册名在 `TELEPORTABLE_DECORATION_PATHS` 中 | 客户端准心变色 |
| `findTargetPointHit` | `getDecorations()` | 同上，返回5像素半径内最近的匹配 decoration | 服务端传送 |
| `findBannerHit` | `getBanners()` | 遍历所有 MapBanner | 服务端传送（精确世界坐标，优先级最高） |

**`TELEPORTABLE_DECORATION_PATHS` 常量集**：包含 33 个注册名路径字符串，覆盖所有有真实世界坐标的图标类型。排除了 `player_off_map` 和 `player_off_limits`（坐标被截断到地图边缘）。

**旗帜注册名格式**：`minecraft:banner_<颜色>`（如 `banner_pink`、`banner_white`），注意是 `banner_` 前缀而非 `_banner` 后缀。

**客户端旗帜检测需要传入正确的 centerX/centerZ**：客户端 `mapData.centerX/centerZ` 为 0（不准确），必须使用 `LivingMapClientCache` 中的元数据。`findBannerHit` 提供了重载版本 `findBannerHit(mapData, mapX, mapY, centerX, centerZ)` 供客户端使用。

### 5.4 渲染代码结构

```java
@Inject(method = "renderMap", at = @At("TAIL"))
private void renderLivingMapTargetMarker(PoseStack poseStack, MultiBufferSource buffer, ...) {
    // 1. 检查是否为活地图（LivingItemManager.isLivingMap）
    // 2. 获取 MapItemSavedData
    // 3. 从 LivingMapClientCache 获取元数据
    // 4. MapCoordHelper.calcClientTarget → 目标像素坐标
    // 5. 检查是否在地图范围内
    // 6. MapCoordHelper.isTeleportableDecorationHit → 可传送图标命中检测
    // 7. MapCoordHelper.isExplored → 已探索检测
    // 8. LivingMapTargetRenderer.renderMarker → 原版准心纹理 + 三色着色
}
```

---

## 6. 元数据同步：LivingMapMetadataPacket

### 6.1 为什么需要自定义同步包？

Minecraft 原版的 `ClientboundMapItemDataPacket` 不包含三个关键字段：

| 字段 | 服务器端 | 网络传输 | 客户端 |
|------|---------|---------|--------|
| `dimension` | ✅ 准确 | ❌ 不传输 | ❌ 猜测 |
| `centerX` | ✅ 准确 | ❌ 不传输 | ❌ 硬编码0 |
| `centerZ` | ✅ 准确 | ❌ 不传输 | ❌ 硬编码0 |

客户端的 `MapItemSavedData` 在首次收到地图数据时通过 `createForClient()` 创建，`dimension` 被设为客户端当前维度（而非地图实际维度），`centerX/centerZ` 被硬编码为 0。后续的 `applyToMap()` 只更新颜色和装饰，不更新这三个字段。

### 6.2 数据包结构

```java
// LivingMapMetadataPacket.java
public record LivingMapMetadataPacket(
    int mapId,        // 地图ID
    int centerX,      // 地图中心X（世界坐标）
    int centerZ,      // 地图中心Z（世界坐标）
    String dimensionKey  // 维度Key（如 "minecraft:overworld"）
) implements CustomPacketPayload
```

### 6.3 发送时机

```java
// LivingMapEventHandler.onPlayerTick()
// 每秒检查1次（player.tickCount % 20 == 0）
// 仅当玩家手持活地图，且包内容与上次发送的不同时才发送
```

`MapItemSavedData` 的 `centerX`/`centerZ`/`dimension`/`scale` 全为 `final`，同一 mapId 的元数据恒定不变，因此按玩家 UUID 缓存上次发送的包，只在换图或跨维度时才真正发送。稳态下零流量。客户端收到后缓存到 `LivingMapClientCache`，每帧渲染时直接读取缓存，无网络延迟。

### 6.4 客户端缓存

```java
// LivingMapClientCache.java
private static final Map<Integer, MapMetadata> cache = new ConcurrentHashMap<>();

public record MapMetadata(int centerX, int centerZ, ResourceKey<Level> dimension) {}

// 更新（来自网络包）
public static void update(int mapId, int centerX, int centerZ, String dimensionKey)

// 查询（来自渲染器，每帧调用）
public static MapMetadata get(int mapId)
```

按 mapId 索引，支持多张地图同时缓存。使用 `ConcurrentHashMap` 保证线程安全。

---

## 7. 客户端数据不可靠问题与解决方案

### 7.1 问题根源

`ClientPacketListener.handleMapItemData()` 中：

```java
if (mapitemsaveddata == null) {
    // 首次收到地图数据 → 创建客户端对象
    // dimension 用的是客户端当前维度，不是地图真实维度！
    mapitemsaveddata = MapItemSavedData.createForClient(
        packet.scale(), packet.locked(),
        this.minecraft.level.dimension()  // ← 猜的
    );
    // centerX = 0, centerZ = 0  ← 硬编码
}
// 后续只更新颜色和装饰，不更新 dimension/centerX/centerZ
packet.applyToMap(mapitemsaveddata);
```

此外，`ClientboundMapItemDataPacket` 只传输 `decorations`（`MapDecoration` 列表），**不传输 `banners`**（`MapBanner` 列表）。所以客户端的 `mapData.getBanners()` 永远为空，客户端旗帜检测必须使用 `getDecorations()` 并通过注册名过滤。

### 7.2 解决方案演进

| 版本 | 方案 | 问题 |
|------|------|------|
| v1 | 直接用 `mapData.centerX/centerZ` | 值为0，标记位置完全错误 |
| v2 | `calculateMapCenterCoord` 反算中心 | 维度判断不可靠，跨维度时坐标无意义 |
| v3 | 自定义网络包同步元数据 | ✅ 准确可靠 |

### 7.3 维度判断的重要性

玩家和地图可能不在同一维度（如在下界打开主世界地图）。此时：
- 下界坐标与主世界坐标是不同的物理空间，直接相减无意义
- 原版地图只在同维度时显示玩家箭头（`tickCarriedBy` 中 `dimension == this.dimension` 才添加 PLAYER 装饰）
- 我们的标记计算也必须区分：同维度用玩家位置作原点，跨维度用地图中心作原点

---

## 8. 展示框地图传送

### 8.1 功能概述

玩家手持活末影珍珠，右键展示框中的活地图，传送到射线指向的地图区域。与手持地图传送不同，展示框传送通过射线与展示框碰撞箱的交点（hitVec）计算目标位置，而非玩家视角。

### 8.2 事件拦截

使用 NeoForge 的 `PlayerInteractEvent.EntityInteractSpecific` 事件，而非 `PlayerInteractEvent.EntityInteract`：

| 事件 | hitVec | 用途 |
|------|--------|------|
| `EntityInteractSpecific` | ✅ 精确的射线-碰撞箱交点 | 展示框传送（需要精确点击位置） |
| `EntityInteract` | ❌ 不提供 hitVec | 不适用 |

事件提供 `getLocalPos()` 返回相对于实体位置的局部坐标，需加上实体位置转为世界坐标：

```java
Vec3 localPos = event.getLocalPos();
Vec3 worldHit = new Vec3(
    frame.getX() + localPos.x,
    frame.getY() + localPos.y,
    frame.getZ() + localPos.z
);
```

### 8.3 hitVec → 地图像素坐标

核心转换链：`hitVec → UV → 地图像素`

#### 8.3.1 hitVec → UV

`MapCoordHelper.hitVecToMapPixel` 根据展示框朝向（facing）计算 UV：

```java
// U 轴（水平方向）
double u = switch (facing) {
    case NORTH -> hitVec.x - framePos.getX();
    case SOUTH -> 1 - (hitVec.x - framePos.getX());
    case EAST  -> hitVec.z - framePos.getZ();
    case WEST  -> 1 - (hitVec.z - framePos.getZ());
    case DOWN  -> hitVec.x - framePos.getX();
    case UP    -> hitVec.x - framePos.getX();
};

// V 轴（垂直方向）
double v = switch (facing) {
    case NORTH -> 1 - (hitVec.y - framePos.getY());
    case SOUTH -> 1 - (hitVec.y - framePos.getY());
    case EAST  -> 1 - (hitVec.y - framePos.getY());
    case WEST  -> 1 - (hitVec.y - framePos.getY());
    case DOWN  -> hitVec.z - framePos.getZ();
    case UP    -> 1 - (hitVec.z - framePos.getZ());
};
```

#### 8.3.2 朝向修正

展示框的 hitVec 坐标系与地图纹理坐标系存在差异，需要根据朝向翻转：

```java
if (facing == Direction.DOWN || facing == Direction.UP) {
    v = 1 - v;    // 地板/天花板：翻转V轴
} else {
    u = 1 - u;    // 墙壁：翻转U轴
}
```

| 朝向 | U轴修正 | V轴修正 | 原因 |
|------|---------|---------|------|
| 墙壁（N/S/E/W） | 翻转 | 不翻转 | hitVec的X轴方向与地图U轴相反 |
| 地板/天花板（DOWN/UP） | 不翻转 | 翻转 | hitVec的Z轴方向与地图V轴相反 |

#### 8.3.3 旋转修正

`frame.getRotation()` 返回**持续递增**的整数（0, 1, 2, 3, 4, 5...），不是 0-3 循环。必须取模：

```java
int rot = rotation % 4;

double rotatedU = switch (rot) {
    case 1 -> v;
    case 2 -> 1 - u;
    case 3 -> 1 - v;
    default -> u;
};

double rotatedV = switch (rot) {
    case 1 -> 1 - u;
    case 2 -> 1 - v;
    case 3 -> u;
    default -> v;
};
```

| 旋转角度 | 旋转次数 | rotation值 | rot | UV变换 |
|---------|---------|-----------|-----|--------|
| 0° | 0次 | 0 | 0 | (u, v) |
| 90° | 1次 | 1 | 1 | (v, 1-u) |
| 180° | 2次 | 2 | 2 | (1-u, 1-v) |
| 270° | 3次 | 3 | 3 | (1-v, u) |
| 0° | 4次 | 4 | 0 | (u, v) ← 取模后正确 |

#### 8.3.4 UV → 像素坐标

地图纹理铺满整个方块面（1×1），没有边框偏移。UV 范围 [0, 1] 直接映射到像素 [0, 128]：

```java
int mapX = (int) (u * 128);
int mapY = (int) (v * 128);
```

### 8.4 传送流程

```
右键展示框中的活地图（手持活末影珍珠）
  │
  ├─ 检查：展示框内是活地图？手持活末影珍珠？冷却中？
  │
  ├─ 获取：MapId → MapItemSavedData → 目标维度
  │
  ├─ 计算：hitVec → hitVecToMapPixel → UV → 像素坐标
  │
  ├─ 检查：UV 是否在 [0, 1] 范围内？像素是否在 [0, 128) 范围内？
  │
  ├─ 委托：MapTeleportExecutor.execute()
  │   ├─ 旗帜命中？→ TeleportHelper.teleportToBanner
  │   ├─ 红色大叉叉命中？→ TeleportHelper.teleportToMapPosition
  │   ├─ 未探索？→ 提示"未探索区域"，返回失败
  │   └─ 已探索？→ TeleportHelper.teleportToMapPosition
  │
  └─ 始终取消事件（无论传送成功与否，防止展示框交互旋转地图）
```

### 8.5 安全物品返回

传送会导致容器菜单关闭，如果玩家在容器界面中操作（如整理物品），光标上可能持有物品。传送后玩家已离开，光标物品会被丢弃到旧位置导致丢失。

```java
// 传送前执行
private static void safeReturnCarried(ServerPlayer player) {
    ItemStack carried = player.containerMenu.getCarried();
    if (carried.isEmpty()) return;
    player.containerMenu.setCarried(ItemStack.EMPTY);
    if (!player.getInventory().add(carried)) {
        player.drop(carried, false);
    }
}
```

优先放回背包，背包满则掉落至玩家脚下，确保物品不丢失。

### 8.6 framePos 获取方式

使用 `frame.blockPosition()` 而非 `frame.getOnPos()`：

| 方法 | 返回值 | 用途 |
|------|--------|------|
| `blockPosition()` | 展示框所在的方块坐标 | ✅ UV计算需要 |
| `getOnPos()` | 展示框"站立"的方块坐标 | ❌ 对墙壁展示框返回脚下方块 |

---

## 9. 展示框地图：客户端光标渲染

### 9.1 渲染方式

通过 Mixin 注入到 `MapRenderer.render()` 方法的 TAIL，在地图纹理渲染完成后叠加光标标记。

**为什么注入 MapRenderer 而非 ItemFrameRenderer？**

- `MapRenderer.render()` 的 PoseStack 处于 128×128 像素坐标系中，和手持地图渲染完全一致
- 不需要处理展示框朝向/旋转的3D反算
- 渲染代码可完全复用 `ItemInHandRendererMixin` 的逻辑

### 9.2 上下文区分

`MapRenderer.render()` 被手持地图和展示框共用。Mixin 通过 `Minecraft.hitResult` 区分：

```java
// 只在注视展示框时渲染光标
if (!(mc.hitResult instanceof EntityHitResult hitResult)) return;
if (!(hitResult.getEntity() instanceof ItemFrame frame)) return;
if (!isLivingMap(frame.getItem())) return;

// 确认是同一张地图
MapId frameMapId = frame.getItem().get(DataComponents.MAP_ID);
if (frameMapId == null || frameMapId.id() != mapId.id()) return;
```

当玩家手持地图时，`hitResult` 通常是 `BlockHitResult`，Mixin 自动跳过，不会误渲染。

### 9.3 光标位置计算

与手持地图不同，展示框光标位置来自射线命中点而非玩家视角：

```java
Vec3 hitVec = hitResult.getLocation();
MapCoordHelper.HitResult uv = MapCoordHelper.hitVecToMapPixel(
    hitVec, frame.blockPosition(), frame.getDirection(), frame.getRotation());
int mapX = MapCoordHelper.uvToMapX(uv.u());
int mapY = MapCoordHelper.uvToMapY(uv.v());
```

### 9.4 光标样式

与手持地图标记完全一致：原版准心纹理 + 三色着色 + z=-0.03 偏移。

| 颜色 | 条件 | 说明 |
|------|------|------|
| 🟠 橙色 | 命中任意可传送图标 | 旗帜/结构/村庄/红X/玩家等 |
| 🟢 绿色 | 已探索区域 | 可传送 |
| 🔴 红色 | 未探索区域 | 不可传送 |

### 9.5 渲染代码结构

```java
@Mixin(MapRenderer.class)
public class MapRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void renderItemFrameCursor(PoseStack poseStack, MultiBufferSource buffer,
            MapId mapId, MapItemSavedData mapData, boolean active, int packedLight, CallbackInfo ci) {
        // 1. 检查：玩家手持活末影珍珠？
        // 2. 检查：注视的是活地图展示框？
        // 3. 确认：展示框地图ID == 当前渲染地图ID？
        // 4. hitVec → hitVecToMapPixel → 像素坐标
        // 5. 像素范围检查 [0, 128)
        // 6. 可传送图标/已探索 命中检测
        // 7. renderMarker → 原版准心纹理 + 三色着色
    }
}
```

---

## 10. 活空地图：远程开图

### 10.1 功能概述

空地图（`minecraft:map`，即 `EmptyMapItem`）活化后变活空地图。右键使用时，不是在玩家当前位置开图，而是在玩家**朝向方向的远程位置**创建活地图。距离由堆叠数量决定。

### 10.2 距离公式

```
distance = 128 × n²  （格/blocks）

其中 n = 堆叠数量
```

| 堆叠数量 | 距离（格） | 约等于 |
|---------|-----------|--------|
| 1 | 128 | 1张地图 |
| 2 | 512 | 4张地图 |
| 4 | 2,048 | 16张地图 |
| 8 | 8,192 | 64张地图 |
| 16 | 32,768 | 256张地图 |
| 32 | 131,072 | 约130km |
| 64 | 524,288 | 约524km |

少量堆叠就近处探索，大量堆叠可远距离开图。

**斜向距离说明**：`128 × n²` 是直线距离（欧几里得距离），与朝向角度无关。斜向时距离分摊到两个轴上，单轴偏移量会缩短：

```
X方向偏移 = 直线距离 × |sin(yaw)|
Z方向偏移 = 直线距离 × |cos(yaw)|
```

以 n=32（直线距离 ≈ 131km）为例：

| 朝向 | yaw | X偏移 | Z偏移 | 直线距离 |
|------|-----|-------|-------|---------|
| 北 | 0° | 0 | 131km | 131km |
| 东北 | 45° | 93km | 93km | 131km |
| 东 | 90° | 131km | 0 | 131km |

斜向时单轴偏移约为直线距离的 0.707 倍（`1/√2`），但直线距离始终等于 `128 × n²`。`calculateMapCenterCoord` 的网格对齐误差最多 ±64 格，对远距离开图可忽略。

**pitch（俯仰角）不影响远程开图距离**，距离只由堆叠数量决定。这与活地图传送不同——传送中 pitch 控制标记远近（低头近、平视远）。

### 10.3 目标位置计算

```java
// 方向向量（基于玩家 yaw）
double dx = -Math.sin(Math.toRadians(yaw));
double dz =  Math.cos(Math.toRadians(yaw));

// 目标世界坐标
double targetX = player.getX() + dx * distance;
double targetZ = player.getZ() + dz * distance;

// 对齐到地图网格（scale = 0 时网格间距 128 格）
int centerX = calculateMapCenterCoord(targetX, 0);
int centerZ = calculateMapCenterCoord(targetZ, 0);
```

`calculateMapCenterCoord` 确保地图中心对齐到 128 格的整数倍网格，与原版 `MapItemSavedData.createFresh` 的行为一致。

### 10.4 事件实现

通过 NeoForge `PlayerInteractEvent.RightClickItem` 事件拦截活空地图的右键使用：

```java
// LivingMapEventHandler.java
@SubscribeEvent
public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    if (!(player.level() instanceof ServerLevel sourceLevel)) return;

    if (handleLivingMapCreation(event, player, sourceLevel)) return;
    // ... 传送逻辑
}

private static boolean handleLivingMapCreation(PlayerInteractEvent.RightClickItem event,
                                              ServerPlayer player, ServerLevel level) {
    ItemStack stack = event.getItemStack();
    if (!(stack.getItem() instanceof EmptyMapItem)) return false;
    if (!LivingItemManager.isLivingItem(stack)) return false;

    // 1. 计算远程目标位置（基于堆叠数量和朝向）
    // 2. 对齐到地图网格
    // 3. consume(1) 消耗1个空地图
    // 4. MapItem.create() 创建活地图
    // 5. MapItem.renderBiomePreviewMap() 预渲染生物群系轮廓
    // 6. LivingItemManager.setLiving(newMap, true) 标记为活地图
    // 7. 返回新地图
    // 8. 取消事件
}
```

> **兼容性说明**：原实现通过 `MapItemMixin`（`@Inject` 到 `EmptyMapItem.use`）实现活地图创建。现改为 NeoForge 事件系统，消除 Mixin 依赖，提高与其他模组的兼容性。

### 10.5 与原版行为的差异

| 行为 | 原版空地图 | 活空地图 |
|------|-----------|---------|
| 开图位置 | 玩家当前位置 | 玩家朝向 × 距离 |
| 缩放等级 | 固定 scale=0 | 固定 scale=0 |
| 创建的地图 | 普通地图 | **活地图**（带 IS_LIVING 标记） |
| 初始外观 | 空白（需手持逐步填充） | **预渲染生物群系轮廓**（水域橙色 + 海岸线棕色） |
| 结构标记 | 无 | **懒标记附近结构图标** |
| 消耗 | consume(1) | consume(1) |
| 不跨维度 | — | 仅当前维度 |

### 10.6 设计决策

**为什么用 n² 而非 n？**

线性增长（128n）最远仅 8km（64个堆叠），不够远距离探索。平方增长（128n²）在少量堆叠时仍可近处开图（1个=128格），大量堆叠时可达数百公里（64个=524km），兼顾实用性和探索感。

**为什么不支持缩放等级？**

原版空地图的缩放等级硬编码为 `(byte)0`（见 `EmptyMapItem.use()` 源码），没有 DataComponent 存储 scale。缩放升级需要制图台，升级后地图变为 `FILLED_MAP`，不再是空地图。因此活空地图固定 scale=0。

---

### 10.7 结构标记（StructureMapDecorator）

远程开图创建地图后，`StructureMapDecorator` 负责在地图上标记结构图标。采用**懒标记**策略：创建时不扫描结构，玩家靠近地图区域时才扫描。

#### 标记流程

```
运行时（LivingMapEventHandler.onPlayerTick，每 20 tick 检查）：
  scanStructuresLazy() → 检查玩家是否在地图范围内 → doScan()
  doScan() → 遍历未扫描的已加载区块 → getAllReferences() → 匹配 structureIconMap → addDecoration()
```

#### 原版结构标签 → 图标映射

| 结构标签 | 图标类型 |
|---------|---------|
| `on_woodland_explorer_maps` | `WOODLAND_MANSION` |
| `on_ocean_explorer_maps` | `OCEAN_MONUMENT` |
| `on_trial_chambers_maps` | `TRIAL_CHAMBERS` |
| `on_desert_village_maps` | `DESERT_VILLAGE` |
| `on_plains_village_maps` | `PLAINS_VILLAGE` |
| `on_savanna_village_maps` | `SAVANNA_VILLAGE` |
| `on_snowy_village_maps` | `SNOWY_VILLAGE` |
| `on_taiga_village_maps` | `TAIGA_VILLAGE` |
| `on_jungle_explorer_maps` | `JUNGLE_TEMPLE` |
| `on_swamp_explorer_maps` | `SWAMP_HUT` |

#### 无专属图标的结构：按地下/地表区分

上表未覆盖的结构（含所有模组结构）按**生成阶段**回退到两种通用图标：

| 生成阶段（`Structure.step()`） | 图标 | id 前缀 |
|------|------|---------|
| `UNDERGROUND_STRUCTURES` / `STRONGHOLDS` | `RED_X` | `underground_` |
| 其余全部 | `TARGET_X` | `surface_` |

覆盖示例：要塞、废弃矿井、地牢、远古城市 → `RED_X`；沉船、海底废墟、掠夺者前哨站、废弃传送门 → `TARGET_X`。

**为什么用 `GenerationStep` 判定地下？** 零开销（纯字段读取，在 `ensureIconMappingBuilt` 一次性缓存），且模组结构基本都遵守这个约定。相比读 `StructureStart` 包围盒实际 Y 坐标再对比地表高度，无需额外区块查询，也不受 `getAllReferences()` 只返回起始区块坐标的限制。

**为什么这两个图标？** `RED_X` 与 `TARGET_X` 的 `trackCount` 均为 `false`，不占用地图追踪装饰额度；两者视觉区分明显；且都已在 `MapCoordHelper.TELEPORTABLE_DECORATION_PATHS` 白名单内，可直接点击传送。

#### 结构覆盖范围

`ensureIconMappingBuilt` 遍历 `registry.holders()` **全量**结构，因此**无标签的模组结构也能被标记**（早期实现遍历标签，会漏掉这类结构）。原版结构也不再排除，要塞/沉船/海底废墟/埋藏的宝藏均会标记。

#### 落点口径（原版 locate 位）

标记坐标走原版 `ChunkGenerator#getStructureGeneratingAt` 的口径：`getPlacementsForStructure(holder)` 里命中该区块（`isStructureChunk`）的 `StructurePlacement`，用 `getLocatePos(chunkPos)`（区块角 + `locate_offset`）。

⚠️ 不能硬编码区块中心 `(minX+8, minZ+8)`：埋藏宝藏的 structure_set 配了 `locate_offset [9, 0, 9]`，箱子就在区块 (9,9)；按中心打点会偏 1 格 —— 原版藏宝图上与原版红叉重叠成半像素重影，模组自建图上照着红叉挖也挖不到箱子。没有 placement 命中时（数据包自定义放置 / 结构集被移除）退回区块中心，保持旧行为。

#### 物品自带条目优先

原版探险图 / 藏宝图把目标世界坐标写进物品的 `MAP_DECORATIONS` 组件，携带时又经 `MapItemSavedData#tickCarriedBy` 并进地图装饰。扫到**同图标 + 同像素（±0.5）**的条目时以条目为准：

- 按原版口径补写该条目（从未被携带过的地图也能出图标；装饰 id 沿用条目的键，后续 `tickCarriedBy` 不会重复添加）
- 清掉旧扫描曾按区块中心写下的同 id（`struct_…` / `underground_…`）错位标记

否则再补一枚只会在原版藏宝图 / 探险图上叠成两枚同款图标。

#### 扫描机制

- **触发条件**：玩家手持活地图 + 玩家在地图覆盖范围内
- **扫描方式**：遍历地图范围内已加载区块（`getChunkNow()`，不触发加载），每个区块调用 `getAllReferences()` 获取结构引用
- **图标匹配**：`structureIconMap`（`HashMap<Holder<Structure>, Holder<MapDecorationType>>`），O(1) 查找；未命中时查 `undergroundStructureSet` 决定回退图标
- **落点解析**：`getPlacementsForStructure` 的结果按结构缓存（每次 `doScan` 一份），只对未扫描过的区块判 `isStructureChunk`
- **去重**：同 id 重复添加由 `addDecoration()` 覆盖（旧存档的错位标记因此自愈）；与物品自带 `MAP_DECORATIONS` 同处的结构不再重复添加（见上）
- **标记添加**：`MapItemSavedData.addDecoration()` 添加运行时标记（自动同步客户端）
- **扫描缓存**：`SCANNED_CHUNKS`（`Map<Integer, Set<Long>>`）按地图 ID → 已扫描区块坐标缓存，后续 tick 只扫描新加载的区块，而非一次性扫描后永久跳过

#### 关键特性

- **不触发区块加载**：`getChunkNow()` 只返回已加载区块，未加载的返回 null 跳过
- **天然兼容模组**：`getAllReferences()` 返回所有结构引用（含模组结构），配合 registry 全量遍历，无需依赖标签
- **开图秒出**：创建时不搜索结构

---

## 11. 骑乘传送与 Sable 飞艇兼容

### 11.1 骑乘传送

传送时根据玩家是否骑乘以及是否跨维度，采用不同策略：

| 场景 | 处理方式 |
|------|---------|
| 同维度 + 有坐骑 | `ensureChunkLoaded` + 下马 → `vehicle.teleportTo()` → `player.changeDimension()` → 其他 `ServerPlayer` 乘客 `connection.teleport()` → 重新骑乘 |
| 同维度 + 无坐骑 | `ensureChunkLoaded` + `player.changeDimension(transition)`（同维度分支调用 `connection.teleport()` 同步客户端位置） |
| 跨维度 + 有坐骑 | `vehicle.changeDimension(transition)`，原版内部自动处理乘客传送和重新骑乘 |
| 跨维度 + 无坐骑 | `player.changeDimension(transition)` 跨维度传送 |
| 同维度 + 骑乘飞艇坐垫 | `ensureChunkLoaded` + `ModSable.teleportSubLevel()` 传送整个飞艇 + **显式平移载客坐垫**与操作者所骑载具（自动跟随假设已勘误，见 §11.2.1） |
| 同维度 + 站在飞艇上 | 只传送玩家，走普通路径；tracking 由 Sable 移动包 Mixin 在下一个移动包自动清除（本模组不代清，见 §11.2.1 P2-3 注） |

**跨维度带坐骑的关键**：`Entity.changeDimension()` 内部已经处理了乘客的跨维度传送和重新骑乘（`unRide()` → 乘客递归 `changeDimension()` → 乘客 `startRiding(新载具)`），不需要外部手动管理。手动管理反而会导致乘客被 `changeDimension` 两次，产生重复实体。

**同维度远距离传送的关键**：`vehicle.teleportTo()` 的 `teleportPassengers()` 不会为 `ServerPlayer` 乘客发送 `ClientboundPlayerPositionPacket`，导致客户端位置不同步。因此同维度传送必须使用 `player.changeDimension()`（同维度分支内部调用 `connection.teleport()` 发送位置同步包），而非 `player.teleportTo()`。载具传送流程：先下马 → `vehicle.teleportTo()` 传送载具 → `player.changeDimension()` 传送玩家 → 其他 `ServerPlayer` 乘客 `connection.teleport()` 同步位置 → 重新骑乘。

### 11.2 Sable 飞艇传送

Sable（机械动力：航空学）的飞艇使用 SubLevel 投影机制：飞艇方块真实存储在世界极远处的 Plotyard，玩家看到的是通过 `logicalPose()` 投影的位置。

#### 11.2.1 同维度飞艇传送

**核心原则：移动飞艇投影 + 用 `setPos()` 同步玩家位置。**

Sable 有三个关键的 Mixin 机制：

1. **`teleport_players/ServerPlayerMixin`**：Wrap 了 `player.teleportTo(DDD)`，自动调用 `projectOutOfSubLevel()` 把投影坐标反算为 Plotyard 真实坐标。传入世界坐标会被当作投影坐标反算，玩家被传到几千万格外。
2. **`entities_stick_sublevels/ServerPlayerMixin`**：每 tick 根据 `logicalPose` 和 `lastPose` 的差值自动移动玩家，让玩家"粘"在 SubLevel 上。
3. **`plot/ClientChunkCacheMixin`**：拦截客户端区块卸载，Plot 区块不允许被卸载（抛出 `UnsupportedOperationException: Cannot drop chunks in plot`）。

因此，**绝对不能调用 `player.teleportTo()`**。必须用 `player.setPos()` 直接设置坐标（绕过 Mixin），否则会触发以下崩溃链：

```
只移动 logicalPose，不更新玩家位置
  → SubLevelTrackingSystem.shouldLoad() 判定玩家远离飞艇（距离超过追踪范围）
  → 发送 ClientboundForgetLevelChunkPacket 卸载区块
  → 客户端 ClientChunkCacheMixin 拒绝卸载 Plot 区块
  → UnsupportedOperationException: Cannot drop chunks in plot → 断开连接
```

**传送流程**：

```
1. 获取玩家所在的 SubLevel
2. 预载目标点 3×3 区块（贴地降落时地形碰撞体必须就位）
3. 用世界坐标计算玩家相对飞艇原点的偏移 offset = playerPos - airshipPos
4. 计算新飞艇位置 newAirshipPos = destPos - offset（Y 艇底对齐目标）
5. 保存玩家局部坐标 playerLocal = oldPose.transformPositionInverse(playerPos)
6. resetVelocity 归零刚体残速（对齐 Sable 原生 /sable sub_level teleport 官方流程）
7. 直接设置 logicalPose（双保险）+ handle.teleport() 通知物理管线
8. 坐着的生物随艇：平移「机械动力坐垫 && 载着乘客 && 在艇包围盒内」的坐椅并把 tracking 指回本艇（见下"坐着的生物随艇"一节）；站甲板生物 / 空坐椅 / 其它载具不跟随
9. 用新 logicalPose 把 playerLocal 投影回世界坐标，player.setPos + ClientboundPlayerPositionPacket
10. updateLastPose() 同步上一 tick 姿态（实体网络化按 lastPose 反算 plot 局部坐标，必须同步）
```

**偏移计算**（世界坐标；普通坐骑与飞艇的高度语义不同）：

- **普通马／船／矿车／骆驼**：把坐骑实体移到目标坐标，再由原版骑乘系统把玩家放回各自座位。
- **Sable 飞艇**：X/Z 保持操作者相对飞艇原点的水平偏移，使操作者对齐地图目标 X/Z；**Y 艇底对齐目标**（`newAirshipY = 旧原点Y + (目标Y − 当前艇底Y)`，贴地降落，可升可降）。

```java
double offsetX = player.getX() - airshipPos.x();
double offsetZ = player.getZ() - airshipPos.z();

double newAirshipX = destX - offsetX;
double newAirshipZ = destZ - offsetZ;
double newAirshipY = airshipPos.y() + (destY - bounds.minY());
```

⚠️ **2026-10-28 误诊纠正（记录留痕）**：艇底对齐实施后真机报告"传送很奇怪、传送不了、飞艇变得很奇怪、方块破坏后会复原"，当时**误诊**为"Rapier 物理与地形剧烈互穿（飞艇乱飞）"并回退为只升不降——**"乱飞/互穿"从未被用户报告，属过度解读**。该三个症状后来被证实全部是 `lastNetworkedPose` 压制杀死客户端位姿同步的同一根因（见下"飞快移动"一节），与下降无关。已随根因修复**恢复艇底对齐**，并把目标点区块预载扩到 3×3（贴地降落时地形碰撞体必须传送瞬间就位）。
**坐着的生物随艇（2026-10-28 用户定案）**：「坐着」= **坐在机械动力坐垫上的生物**。传送平移「坐垫实体 && 载着乘客 && 包围盒与艇的世界投影包围盒相交」的坐椅，乘客由骑乘系统放回座位；操作者本人走局部坐标精确落位（其所骑载具无论是不是坐垫都跟，否则会被拽回原地）。
**不带**：站甲板上的生物、空坐椅、其它载具（马 / 船 / 载具叠载具）——「艇上所有生物随艇」（含站甲板）实测不可稳定实现，已撤销，站甲板不随艇是定案口径。

⚠️ **v27 假设勘误**：版本沿革（v26→v27）曾以为"坐垫实体在 SubLevel 内、logicalPose 变化后自动更新，不需要额外代码"——**不成立**：自动携带是 delta 制（`SubLevelEntityCollision` 以 `subLevelPose × lastPose⁻¹ × 位置` 重锚定），而流程第 10 步 `updateLastPose` 已把 lastPose 归到新位姿 ⇒ 差值归零，传送轮不到自动携带；且贴近 plot 时 Sable 每 tick 末强制清 tracking（「不能既 tracking 又在 plot 内」）⇒「谁在艇上」只能按几何判定。因此坐垫**必须显式平移**。坐垫口径是「带乘客的载具」中可判定的子集——坐椅必然载着乘客，且"操作者的坐椅跟着走"在实机验收中工作正常。
搬完把坐椅 / 载具的 tracking 指回本艇：网络化按 `lastPose` 反算成 plot 局部坐标、客户端 `plotLerpTo` 跟随（与正常飞行同源），并绕过客户端「world 坐标落在 plotgrid 内但不在任何 plot ⇒ 丢弃位置包」分支。

**玩家位置同步**（局部坐标投影，适用于有旋转飞艇）：

```java
// 传送前：玩家在旧飞艇局部坐标系中的位置
Vector3d playerLocal = oldPose.transformPositionInverse(
    new Vector3d(player.getX(), player.getY(), player.getZ()));

// 传送后：用新飞艇的 logicalPose 把局部坐标投影回世界坐标
Vector3d newPlayerPos = newPose.transformPosition(playerLocal);
player.setPos(newPlayerPos.x(), newPlayerPos.y(), newPlayerPos.z());
```

**logicalPose 双保险**：参照 `SubLevelSerializer` 的模式，在调用 `handle.teleport()` 之前先直接设置 `logicalPose`。`StaticPhysicsPipeline.teleport()` 会更新 logicalPose，但其他物理管线实现可能不会。直接设置确保 `SubLevelTrackingSystem.shouldLoad()` 始终能正确判断玩家与飞艇的距离。

**为什么不能调用 `player.teleportTo()`**：

| 方法 | Sable Mixin 行为 | 后果 |
|------|-----------------|------|
| `player.teleportTo(ServerLevel, x, y, z, ...)` | 触发跨维度逻辑，stopRiding + 移动坐骑实体 | 把 SubLevel 的坐骑实体从 Plotyard 拉到目标坐标，破坏投影关系 |
| `player.teleportTo(double, double, double)` | WrapMethod 调用 `projectOutOfSubLevel()` 反投影 | 把世界坐标当投影坐标反算，玩家被传到几千万格外 |
| `player.setPos(double, double, double)` | 无 Mixin 拦截，直接设置坐标 | ✅ 正确：绕过所有 Sable Mixin |

**超远距离传送（>320格）"飞快移动"问题**：传送后若客户端沿用旧坐标继续发移动包，会被原版反作弊踢出（moved too quickly）。

**修复（两层）**：

1. `updateLastPose()` 把 `lastPose` 归到新位姿，服务端碰撞携带的 per-tick 差值归零，不再持续缓动实体；
2. 传送后立即发送 `ClientboundPlayerPositionPacket`（见下），客户端瞬间跳到新坐标，后续移动包基于新坐标，与服务端一致。

⚠️ **2026-10-28 全面审查纠正——「传送不了」的根因**：此前曾在此处额外手动
`lastNetworkedPose().set(logicalPose)` + `setLastNetworkedStopped(true)`，意图"让网络系统认为飞艇已停止移动"。
**这恰好把客户端位姿同步整个杀死**：`SubLevelTrackingSystem#sendMovementUpdates` 只在
「logicalPose 与 lastNetworkedPose 有差」时才向客户端发 MOVE 位姿快照，手动抹平差异骗过了判据
⇒ 客户端永远收不到传送后的位姿，飞艇在客户端原地不动（服务端已到位）。实测日志佐证：服务端
4 次传送全部 complete、无拦截无报错，玩家仍报"传送不了"。
`lastNetworkedPose` / `lastNetworkedStopped` 必须留给 Sable 自行维护（发送 MOVE 后它自己会置
stopped）；两个 `latestLinear/AngularVelocity` 清零保留——防物理暂停时把传送前残速发进快照导致客户端外插甩飞。

**站在飞艇上虚空掉落问题**：站在飞艇上（非骑乘坐垫）传送后，客户端仍发送传送前旧坐标的移动包。`ServerboundMovePlayerPacketMixin` 中 `Sable.HELPER.getContaining(level, oldX, oldZ)` 返回 null（飞艇已传送），Mixin 清除 `trackingSubLevel`，玩家脱离飞艇掉入虚空。

**修复**：传送后发送 `ClientboundPlayerPositionPacket` 同步客户端位置，确保客户端后续移动包使用新坐标。

**关键**：必须发送**世界坐标**（`newPlayerPos`），而非 SubLevel 局部坐标（`localPos`）。因为 Sable 的 `LevelPlot`（地块）`plotPos` 固定，传送后 `getContaining(newPlayerPos)` 返回 null（玩家不在 SubLevel 的 plot 范围内），发送局部坐标会导致客户端渲染玩家在 0,0,0 附近，而非飞艇旁。`SubLevelEntityCollision` 基于 `logicalPose` 处理碰撞，玩家可正常站在飞艇方块上：

```java
player.connection.send(new ClientboundPlayerPositionPacket(
    newPlayerPos.x, newPlayerPos.y, newPlayerPos.z,
    player.getYRot(), player.getXRot(),
    Set.of(), -1
));
```

**站立和坐垫均支持**：`Sable.HELPER.getTrackingOrVehicleSubLevel(player)` 覆盖两种情况：

| 状态 | Sable 内部机制 | 返回值 |
|------|---------------|--------|
| 站在飞艇上 | `entities_stick_sublevels` tick 系统粘住玩家 | `getTrackingSubLevel()` |
| 坐在坐垫上 | 玩家骑乘的实体在 SubLevel 内 | `getVehicleSubLevel()` |

两种情况下 `player.getX/Y/Z()` 都是世界投影坐标，偏移计算和 `setPos()` 逻辑完全一致。

#### 11.2.2 跨维度飞艇传送（保守方案：拒绝）

由于以下技术限制，跨维度飞艇传送暂不实现：

1. **SubLevel 绑定 Level**：`logicalPose()` 的坐标是相对于其所属 `ServerLevel` 的，跨维度后坐标无意义
2. **追踪系统卸载**：`SubLevelTrackingSystem` 检测到玩家不在同维度时，会主动发送移除包，客户端飞艇渲染消失
3. **客户端渲染**：飞艇的投影渲染依赖客户端 SubLevel 的插值系统，维度切换时无法平滑过渡

当玩家骑乘飞艇尝试跨维度传送时，显示提示：

| 语言 | 文案 |
|------|------|
| 中文 | 跃迁权能不足，无法撕裂位面壁垒 |
| 英文 | Insufficient jump authority, cannot pierce the planar barrier |

翻译键：`chat.livingitem.ender_pearl.insufficient_authority`

#### 11.2.3 软连接拦截（绳索/关节连接的载具拒绝传送）

**背景**：传送只移动玩家所在的单个 SubLevel 刚体。载具通过绳索/关节与**另一个 SubLevel** 相连时，另一端不随传送移动，Jolt 物理约束下一帧被拉出巨大冲量——绳索弹飞、结构解体或物理卡死。

**拦截位置**：`TeleportHelper.executeTeleport()` 子位面分支内，`teleportSubLevel` 之前。命中时 `sendSoftConnectionMessage` 提示后返回 false（不消耗珍珠、不进冷却）。

**双重判据**（`SableIntegration.hasSoftConnection`）：

| 判据 | API | 覆盖 |
|------|-----|------|
| 连接链 | `SubLevelHelper.getConnectedChain()` 长度 > 1 | 方块实体跨 SubLevel 连接（关节等） |
| 绳索相交 | `physicsSystem.getArbitraryObjects()` 中 `RopePhysicsObject` 包围盒 vs 载具 `boundingBox()`（膨胀 1 格容错） | 绳索 |

**为何用几何相交而非读 attachment**：`startAttachmentSubLevel` 为 protected，且 END 端 attachment 只存在于物理引擎内部，Java 层拿不到。几何判据保守（绳子恰好飘过载具旁也会拒绝），对“传坏”而言安全方向正确。

**已知局限**：`getConnectedChain` 依赖各 mod 实现 `sable$getConnectionDependencies()`（Sable 源码无实现类，默认 null），关节判据当前可能恒 false，绳索判据是主防线。若 Aeronautics 改变绳子实现（不走 `SubLevelPhysicsSystem.addObject` 注册），检测会静默失效——诊断日志（`living_item.teleport` 的 `[SoftConnection]` 前缀，INFO 仅拦截时输出）用于快速定位。

**玩家提示**：翻译键 `chat.livingitem.ender_pearl.soft_connection`（中文「载具通过绳索与其他结构相连，无法跃迁」/ 英文「Vehicle is rope-linked to another structure, cannot jump」）。

### 11.3 Sable 软依赖架构

Sable 是可选依赖，未安装时所有飞艇传送逻辑自动跳过，不影响普通传送功能。采用三层架构：

```
TeleportHelper
    │
    └─ ModSable（安全调用入口）
        │
        ├─ SableCompat（依赖检测：ModList.isLoaded("sable")）
        │
        └─ SableIntegration（核心逻辑：直接引用 Sable 类）
```

| 层 | 类 | 职责 | 加载时机 |
|----|-----|------|---------|
| 1 | `SableCompat` | 检测 Sable 是否加载 | 始终加载 |
| 2 | `ModSable` | 安全调用入口，捕获 `NoClassDefFoundError` | 始终加载 |
| 3 | `SableIntegration` | 直接引用 Sable API 的核心逻辑 | 仅 Sable 已加载时 |

**类加载保护**：`ModSable` 通过 `Class.forName()` 检查 `SableIntegration` 是否可用，并 try-catch `NoClassDefFoundError`。即使 Sable 版本不兼容也不会崩溃，只是自动禁用飞艇传送功能。

### 11.4 构建配置

```groovy
// Sable 兼容（compileOnly 编译，玩家可选安装）
compileOnly files("libs/sable-neoforge-1.21.1-2.0.3.jar")
compileOnly files("libs/sable-companion-common-1.21.1-1.6.0.jar")  // JarJar 嵌套依赖
```

- `compileOnly`：编译时可用，不打包进发布 jar
- 不设 `runtimeOnly`：Sable 要求 Flywheel 1.0.6+，但 Create 内置 Flywheel 1.0.4，开发环境会冲突
- `sable-companion-common`：Sable 使用 JarJar 打包，编译时需单独提取嵌套的 companion jar

---

## 12. 关键类和职责

| 类名 | 文件位置 | 职责 |
|------|---------|------|
| `MapCoordHelper` | `domain/map/MapCoordHelper.java` | 坐标计算核心：射线-矩形相交、视角映射、像素↔世界坐标转换、旗帜命中检测、hitVec→UV转换。私有 `calcTarget` 是准心与落点的唯一真源，服务端 `getTargetFromYawPitch` 与客户端 `calcClientTarget` 均委派给它 |
| `MapTeleportExecutor` | `domain/map/MapTeleportExecutor.java` | 传送决策链：统一处理"旗帜→宝藏→已探索区域→未探索区域"的传送优先级和消息发送，未探索区域需消耗一组（16个）珍珠，消除手持/展示框/容器三处重复逻辑 |
| `LivingMapEventHandler` | `domain/map/LivingMapEventHandler.java` | 事件处理入口：右键传送事件拦截、活空地图创建（`handleLivingMapCreation`）、元数据同步包发送（仅内容变化时发）、容器打开时推送全量地图数据包（`onContainerOpen`，修复重进存档后容器地图渲染消失）、`ServerStoppedEvent` 触发 `StructureMapDecorator.reset()`，传送逻辑委托给 `MapTeleportExecutor` |
| `ItemFrameMapTeleportHandler` | `domain/map/ItemFrameMapTeleportHandler.java` | 展示框传送：EntityInteractSpecific事件拦截、hitVec→像素坐标，传送逻辑委托给 `MapTeleportExecutor` |
| `TeleportHelper` | `domain/map/TeleportHelper.java` | 传送执行：安全Y坐标、骑乘传送、跨维度传送、Sable飞艇传送、软连接拦截（绳索/关节连接拒绝传送）、粒子/音效、伤害、冷却、珍珠消耗（已探索1个/未探索16个，实扣不足时写 warn 日志） |
| `LivingItemManager` | `api/LivingItemManager.java` | 活物品管理：`isLivingItem()`、`isLivingMap()` 等通用判断 |
| `LivingEnderPearlFunction` | `domain/map/LivingEnderPearlFunction.java` | 活末影珍珠功能：`isLivingEnderPearl()`、`isOnCooldown(player)`、`setCooldown(player)`、`findInInventory(player)`、`countInInventory(player)`、`consumeFromInventory(player, amount)`（返回实际消耗数），冷却委托给原版 `player.getCooldowns()` |
| `LivingMapMetadataPacket` | `domain/map/LivingMapMetadataPacket.java` | 服务器→客户端网络包：同步地图元数据 |
| `LivingMapClientCache` | `domain/map/LivingMapClientCache.java` | 客户端缓存：按 mapId 存储 centerX/centerZ/dimension，LRU 上限 64，断开连接时 `clear()` |
| `LivingMapTargetRenderer` | `client/render/LivingMapTargetRenderer.java` | 客户端渲染工具：3D准心标记渲染（`renderMarker`，原版准心纹理）、GUI十字形光标渲染（`renderMarkerGui`，5像素十字形，z=4 压过装饰），颜色由共用的 `pickColor` 按"已探索/图标命中"三色决定，供 `ItemInHandRendererMixin`、`MapRendererMixin`、`AbstractContainerScreenMixin` 共享 |
| `ItemInHandRendererMixin` | `client/mixin/ItemInHandRendererMixin.java` | 客户端渲染：注入 renderMap 方法，3D空间中渲染目标标记 |
| `MapRendererMixin` | `client/mixin/MapRendererMixin.java` | 客户端渲染：注入 MapRenderer.render 方法，展示框地图光标渲染 |
| `StructureMapDecorator` | `living/domain/map/StructureMapDecorator.java` | 远程开图结构标记：懒标记（玩家靠近时扫描已加载区块），原版结构按标签映射专属图标，无专属图标的结构按生成阶段回退为 `RED_X`（地下）/ `TARGET_X`（地表）。落点走原版 locate 口径（`StructurePlacement#getLocatePos`，含 `locate_offset`），物品自带 `MAP_DECORATIONS` 同处条目优先。`reset()` 清空图标映射与已扫描区块集，必须在服务器停止时调用 |
| `ModSable` | `compat/sable/ModSable.java` | Sable 安全调用入口：类加载保护、NoClassDefFoundError 捕获、`hasSoftConnection` 容错包装 |
| `SableCompat` | `compat/sable/SableCompat.java` | Sable 依赖检测：ModList.isLoaded("sable") |
| `SableIntegration` | `compat/sable/SableIntegration.java` | Sable 核心逻辑：SubLevel 检测、飞艇瞬移、偏移计算、软连接检测（连接链 + 绳索包围盒相交） |
| `ExpandedMapTexture` | `client/render/ExpandedMapTexture.java` | 扩展地图动态纹理：128×128 DynamicTexture 管理，颜色数据更新和哈希检测，未探索像素填充羊皮纸色（`UNEXPLORED_ABGR`），资源注册/释放 |
| `LivingMapIconDecorator` | `client/render/LivingMapIconDecorator.java` | 物品栏活地图图标：14×14 缩略图（`IItemDecorator`），四边露出 1px 羊皮纸底图，未探索像素填充羊皮纸色，`blitOffset=200` 压过物品模型 |
| `LivingMapLayout` | `client/render/LivingMapLayout.java` | 扩展地图布局：槽位扫描（`scan`）、MapGroup 数据结构、UV 坐标计算（`computeUV`/`computeSingleSlotUV`）、区域命中检测（`findGroupAt`）、单个活地图槽位判断（`isSingleLivingMapSlot`） |
| `LivingMapGuiTeleportPacket` | `network/LivingMapGuiTeleportPacket.java` | GUI传送网络包：客户端→服务端传送请求，区分创造/生存模式处理光标物品同步 |
| `CarriedUpdatePacket` | `network/CarriedUpdatePacket.java` | 光标同步网络包：服务端→客户端强制同步光标物品状态，绕过创造模式原版同步限制 |
| `AbstractContainerScreenMixin` | `client/mixin/AbstractContainerScreenMixin.java` | 容器界面**交互**Mixin：交互拦截（右键+活末影珍珠→UV传送）、传送包发送、tooltip 抑制、活按钮生命周期。⚠️ **渲染已于 2026-10-29 迁出**（见 `LivingContainerOverlay`） |
| `LivingContainerOverlay` | `client/render/LivingContainerOverlay.java` | 容器界面**自绘叠加层**的统一入口：展开地图 / 方向配置 HUD / 种植提示 / 生长槽大图。挂 `ContainerScreenEvent.Render.Foreground`（原版与「照抄 `super.render`」的第三方界面都会发），先把位姿重置为 identity 再用绝对坐标 |
| `LivingMapOverlay` | `client/render/LivingMapOverlay.java` | 扩展地图渲染本体（底图纹理 + 装饰图标 + 传送准心）与扩展纹理缓存的注册/释放；布局来源是 `LivingMapGroups` |
| `LivingMapGroups` | `client/render/LivingMapGroups.java` | 每界面的地图组缓存（内容哈希失效、`WeakHashMap` 按界面实例持有）：渲染与命中判定（右键传送 / tooltip 抑制）**读同一份布局**，另含「客户端槽位 → 服务端槽号」换算 |

---

## 13. 已知问题与修复记录

### v1 → v2：标记不能覆盖全图

**问题**：使用固定地图半径 `scale * 64` 作为最大距离，当玩家不在地图中心时，标记无法到达某些边缘。

**修复**：实现射线-矩形相交算法 `calcMaxDistToMapEdge`，动态计算从原点沿方向到地图边界的最大距离。

### v2 → v3：视角联动别扭

**问题**：pitch 映射范围不合理，需要仰头才能将标记移到远处。

**修复**：将 pitch [90°, 0°] 映射到 [0, maxDist]，低头看自己、平视看边缘。

### v3 → v4：标记以地图中心为零点

**问题**：客户端 `mapData.centerX = 0`，导致 `isPlayerOnMap` 判断失败，始终走地图中心零点分支。

**修复**：添加 `calculateMapCenterCoord` 反算中心坐标。

### v4 → v5：传送传到地底

**问题**：`findSafeY` 逻辑判断反了，找到的是非实心方块而非地面。

**修复**：改用 `level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY()`，直接使用原版高度图。

### v5 → v6：维度判断不可靠

**问题**：客户端 `mapData.dimension` 是猜测的，跨维度时可能错误。

**修复**：创建 `LivingMapMetadataPacket` 自定义网络包，从服务器端同步真实的 centerX/centerZ/dimension 到客户端 `LivingMapClientCache`。

### v6 → v7：远距离传送掉入虚空

**问题**：目标区块未加载时，`getHeightmapPos` 返回最低高度，导致传送到基岩层以下。

**修复**：在 `findSafeY` 中添加 `level.getChunk(chunkX, chunkZ)` 强制加载目标区块。

### v7 → v8：旗帜传送位置错误

**问题**：旗帜在地底时，`teleportToBanner` 使用地表高度而非旗帜实际位置。

**修复**：重写 `teleportToBanner` 方法，直接使用 `bannerPos.getY() + 1.0` 作为目标 Y 坐标。

### v8 → v9：标记样式改为原版准心

**问题**：自定义线条标记与原版风格不一致。

**修复**：改用 `GuiSpriteManager.getSprite("minecraft:hud/crosshair")` 获取原版准心 sprite，通过 `RenderType.text(sprite.atlasLocation())` 渲染。顶点颜色着色实现状态区分（当前为三色，见 `LivingMapTargetRenderer.pickColor`）。

### v9 → v10：客户端旗帜/宝藏检测不工作

**问题1**：客户端 `mapData.getBanners()` 为空（网络包不传输 banners），导致 `findBannerHit` 永远返回 null。

**修复1**：新增 `isBannerDecorationHit` 方法，使用 `getDecorations()` + `startsWith("banner_")` 过滤。

**问题2**：旗帜注册名格式为 `banner_<颜色>`（如 `banner_pink`），不是 `<颜色>_banner`。`endsWith("_banner")` 永远匹配不到。

**修复2**：改为 `startsWith("banner_")`。

**问题3**：红色大叉叉注册名为 `red_x`，且 `explorationMapElement()` 返回 `false`，导致 `findTargetPointHit` 过滤掉了所有红色大叉叉。

**修复3**：新增 `isRedXType` 方法，直接用 `equals("red_x")` 判断。

**问题4**：客户端 `mapData.centerX/centerZ` 为 0，旗帜像素坐标计算偏移巨大，准心永远命中不了旗帜。

**修复4**：`findBannerHit` 新增重载版本 `findBannerHit(mapData, mapX, mapY, centerX, centerZ)`，客户端调用时传入 `metadata.centerX()` 和 `metadata.centerZ()`。

### v10 → v11：传送后光标物品消失

**问题**：传送导致容器菜单关闭，光标上持有的物品被丢弃到旧位置，玩家已传送导致物品丢失。

**修复**：传送前调用 `safeReturnCarried`，将光标物品放回背包，背包满则掉落至玩家脚下。

### v11 → v12：展示框传送位置偏离（边框偏移错误）

**问题**：假设地图纹理在展示框中有边框偏移（UV 范围 0.0625~0.9375），导致传送位置偏向地图中心。

**修复**：地图纹理铺满整个方块面，没有边框偏移。UV 范围 [0, 1] 直接映射到像素 [0, 128]。

### v12 → v13：展示框传送位置偏离（framePos 获取错误）

**问题**：使用 `frame.getOnPos()` 获取展示框位置，对墙壁展示框返回脚下方块而非展示框所在方块。

**修复**：改用 `frame.blockPosition()` 获取展示框所在的方块坐标。

### v13 → v14：展示框光标左右方向反转

**问题**：hitVec 的 U 轴方向与地图纹理 U 轴方向相反，导致光标左右反转。

**修复**：墙壁朝向翻转 U 轴（`u = 1 - u`），地板/天花板朝向翻转 V 轴（`v = 1 - v`）。

### v14 → v15：展示框旋转后光标方向错误

**问题**：`frame.getRotation()` 返回持续递增的整数（0,1,2,3,4,5...），switch 的 default 分支将 4+ 当成 0 处理，导致第二圈旋转光标位置错误。

**修复**：旋转变换前取模 `rotation % 4`。

### v15 → v16：地板/天花板展示框光标方向错误

**问题**：地板/天花板展示框的 V 轴方向与地图纹理 V 轴也相反，但之前只翻转了 U 轴。

**修复**：区分朝向——墙壁翻转 U，地板/天花板翻转 V。

### v16 → v17：骑乘传送与 Sable 飞艇兼容

**问题1**：跨维度传送时 `vehicle.dismountTo()` 把坐骑移到源维度的目标坐标，坐骑和玩家分离。

**修复1**：跨维度时分别传送坐骑和玩家到目标维度，再 `player.startRiding(vehicle)` 重新骑乘。

**问题2**：Sable 飞艇传送后载具消失。`handle.teleport()` 在某些物理管线中不更新 `logicalPose()`，追踪系统判断玩家不在飞艇范围内，发送移除包导致客户端飞艇消失。

**修复2**：参照 `SubLevelSerializer` 模式，在 `handle.teleport()` 前直接设置 `logicalPose`（双保险），传送后使用 `player.teleportTo(ServerLevel, ...)` 完整传送确保区块加载和位置同步。

**问题3**：Sable 飞艇跨维度传送技术限制（SubLevel 绑定 Level、追踪系统卸载、客户端渲染）。

**修复3**：保守方案——跨维度拒绝传送，显示提示「跃迁权能不足，无法撕裂位面壁垒」。

### v17 → v18：代码重构 + 事件取消修复

**问题1**：`calcTargetMapPixel` 重复实现 3 次（服务端 `MapCoordHelper`、客户端 `ItemInHandRendererMixin`、客户端 `LivingMapTargetRenderer`），`renderMarker` 重复实现 2 次，`findPearlInInventory` 重复 3 次，`isLivingMap` 重复 5 次，`MAP_SIZE = 128` 重复 4 次。

**修复1**：提取公共方法——`MapCoordHelper.calcClientTarget()`、`LivingMapTargetRenderer.renderMarker()`、`LivingEnderPearlFunction.findInInventory()`、`LivingItemManager.isLivingMap()`、`MapCoordHelper.MAP_SIZE`。新增 `MapTeleportExecutor` 统一传送决策链，消除手持/展示框/容器三处重复逻辑。总计减少约 160 行重复代码。

**问题2**：手持活地图右键传送失败时（如 Sable 跨维度拒绝），事件未取消，原版地图缩放行为仍然触发。

**修复2**：`LivingMapEventHandler.onRightClickItem` 改为始终取消事件（与展示框传送一致），无论传送成功与否。

**问题3**：展示框传送失败时右键交互传递给展示框，活地图被旋转。

**修复3**：`ItemFrameMapTeleportHandler` 改为检测到活地图+活珍珠组合后始终取消事件，无论传送成功与否。

**问题4**：`LivingMapTargetRenderer` 包含死代码（空 `register()` 方法、未使用的 `getHeldLivingMap()` 和 `calcClientTarget()` 委托）。

**修复4**：清理为纯渲染工具类，仅保留 `renderMarker()` 方法。`ItemInHandRendererMixin` 直接调用 `MapCoordHelper.calcClientTarget()`。

### v18 → v19：冷却系统改用原版 ItemCooldowns

**问题**：自定义 `LivingEnderPearlData` DataComponent 重复实现了原版已有的冷却功能，且每个珍珠独立冷却，玩家可通过切换珍珠栈绕过冷却。

**修复**：删除 `LivingEnderPearlData` 及其注册（`LIVING_ENDER_PEARL_DATA`），改用原版 `player.getCooldowns()` 系统。

| 变更 | 旧实现 | 新实现 |
|------|--------|--------|
| 冷却检查 | `isOnCooldown(ItemStack)` | `isOnCooldown(ServerPlayer)` → `player.getCooldowns().isOnCooldown(Items.ENDER_PEARL)` |
| 设置冷却 | `setCooldown(ItemStack, ticks)` | `setCooldown(ServerPlayer, ticks)` → `player.getCooldowns().addCooldown(Items.ENDER_PEARL, ticks)` |
| tick 逻辑 | 每 tick 修改 DataComponent + syncSlotToClients | 不需要，`Player.tick()` 自动调用 |
| 客户端显示 | 自定义 tooltip（灰色倒计时/绿色就绪） | 原版扫光动画（sweep） |
| 冷却范围 | 每个珍珠独立 | 所有末影珍珠共享（含普通珍珠） |

删除文件：`LivingEnderPearlData.java`。

### v19 → v20：Sable 飞艇超远距离传送"飞快移动" + 站在飞艇上虚空掉落

**问题1**：飞艇超远距离跨地图传送（>320格）时，玩家不是直接传送到目标位置，而是以极快速度飞过去。原因是 `entities_stick_sublevels` Mixin 根据 `logicalPose` 和 `lastPose` 的差值每 tick 平滑移动玩家，超远距离时产生"缓动"效果。

**修复1**：传送后同步 `lastNetworkedPose` 与 `logicalPose`，清零线速度/角速度，标记为已停止。使网络同步系统认为飞艇没有移动，不发送移动包。

```java
serverSubLevel.lastNetworkedPose().set(serverSubLevel.logicalPose());
serverSubLevel.latestLinearVelocity.zero();
serverSubLevel.latestAngularVelocity.zero();
serverSubLevel.setLastNetworkedStopped(true);
```

**问题2**：站在飞艇上（非骑乘坐垫）跨地图传送时，玩家掉入虚空不断下落。原因是传送后客户端仍发送旧坐标的移动包，`ServerboundMovePlayerPacketMixin` 中 `Sable.HELPER.getContaining(level, oldX, oldZ)` 返回 null（飞艇已传送），Mixin 清除 `trackingSubLevel`，玩家脱离飞艇。

**修复2**：传送后发送 `ClientboundPlayerPositionPacket` 同步客户端位置，确保客户端后续移动包使用新坐标。参考 Sable 在 `ServerPlayerMixin.sable$adjustTeleportPacket` 中处理骑乘时的做法。

### v20 → v21：站在飞艇上仅传送飞艇不传送玩家

**问题**：站在飞艇上跨地图传送后，玩家留在原地，只有飞艇被传送。v20 使用 SubLevel 局部坐标（`localPos`）发送 `ClientboundPlayerPositionPacket`，但 Sable 的 `LevelPlot`（地块）`plotPos` 是固定的 ChunkPos，不会随 `logicalPose` 移动。传送后 `getContaining(newPlayerPos)` 返回 null（plot 仍在旧位置），客户端收到局部坐标后渲染玩家在 0,0,0 附近，而非飞艇旁。

**修复**：改为发送世界坐标（`newPlayerPos`）而非 SubLevel 局部坐标（`localPos`）。`SubLevelEntityCollision` 基于 `logicalPose` 而非 `plotPos` 处理碰撞，玩家可正常站在飞艇方块上。

```diff
- Vector3d localPos = serverSubLevel.logicalPose()
-     .transformPositionInverse(newPlayerPos, new Vector3d());
- player.connection.send(new ClientboundPlayerPositionPacket(
-     localPos.x, localPos.y, localPos.z, ...));
+ player.connection.send(new ClientboundPlayerPositionPacket(
+     newPlayerPos.x, newPlayerPos.y, newPlayerPos.z, ...));
```

**根因分析**：Sable 的 `LevelPlot` 与 `logicalPose` 是两个独立的概念：

| 概念 | 作用 | 传送后是否变化 |
|------|------|---------------|
| `logicalPose` | 飞艇在世界中的投影位置 | ✅ 变化（手动设置） |
| `LevelPlot.plotPos` | 地块的固定 ChunkPos | ❌ 不变（始终在 Plotyard） |
| `getContaining()` | 基于 `plotPos` 判断玩家是否在 SubLevel 内 | ❌ 返回 null（plot 在旧位置） |

因此，传送后不能依赖 `getContaining()` 来判断位置同步方式，必须直接发送世界坐标。

### v21 → v22：跨维度坐骑传送仅传送坐骑不传送玩家

**问题**：跨维度传送时，原代码只调用 `vehicle.changeDimension(transition)`，未同时传送玩家。`Entity.changeDimension()` 内部会调用 `unRide()` 卸载所有乘客，导致玩家被留在旧维度，只有坐骑被传送到目标维度。

**修复**：在调用 `vehicle.changeDimension()` 之前先 `player.stopRiding()` 干净解除骑乘，然后分别传送坐骑和玩家到目标维度，最后 `player.startRiding(vehicle)` 重新建立骑乘关系。

```java
if (vehicle != null) {
    player.stopRiding();
    vehicle.changeDimension(transition);
    player.changeDimension(transition);
    player.startRiding(vehicle);
}
```

**为什么用 `changeDimension()` 而非 `teleportTo()`**：1.21.1 引入了 `DimensionTransition` 类作为跨维度传送的标准方式。`changeDimension()` 会正确处理实体在维度间的注册/注销、数据保存/加载等逻辑，比手动 `teleportTo(ServerLevel, ...)` 更可靠。`DimensionTransition.DO_NOTHING` 跳过传送门搜索逻辑，直接传送到精确坐标。

### v22 → v23：多乘客载具传送处理

**问题**：当载具上有多个乘客（如船上有两个玩家），传送时只处理了传送者：
- 跨维度：`vehicle.changeDimension()` 内部 `unRide()` 会把其他乘客踢下船留在旧维度
- 同维度：`player.teleportTo()` 内部 `stopRiding()` 只把传送者踢下船，其他乘客也被带到目标位置

**修复**：

**跨维度** — 保存所有乘客，清空后逐个传送并重新骑乘：

```java
List<Entity> passengers = new ArrayList<>(vehicle.getPassengers());
for (Entity passenger : passengers) {
    passenger.stopRiding();
}
vehicle.changeDimension(transition);
for (Entity passenger : passengers) {
    passenger.changeDimension(transition);
    passenger.startRiding(vehicle);
}
```

**同维度** — `dismountTo()` 本身就能带所有乘客移动，只需用 `ClientboundPlayerPositionPacket` 同步客户端位置，替代会踢人下船的 `teleportTo()`：

```java
vehicle.dismountTo(destX, destY, destZ);
player.connection.send(new ClientboundPlayerPositionPacket(
    destX, destY, destZ, player.getYRot(), player.getXRot(),
    Set.of(), -1));
```

### v23 → v24：飞艇上多玩家传送同步

**问题**：飞艇上有多个玩家时，传送只同步了传送者的位置：
- 坐在坐垫上的玩家：坐垫实体在 SubLevel 内，`logicalPose` 变化后坐垫位置跟着变，骑乘者自动跟随 ✅
- 站在飞艇上的玩家：依赖 `entities_stick_sublevels` 每 tick 移动，但传送后 `lastPose` 与 `logicalPose` 差值为零，系统不做任何移动，留在原地掉入虚空 ❌

**修复**：在 `SableIntegration.teleportSubLevel()` 中，传送前遍历所有其他玩家，找到同 SubLevel 的，保存其局部坐标；传送后将局部坐标转回世界坐标，同步位置。

```java
// 传送前：保存飞艇上其他玩家的局部坐标
Map<ServerPlayer, Vector3d> otherPlayersLocal = new HashMap<>();
for (ServerPlayer otherPlayer : player.serverLevel().players()) {
    if (otherPlayer == player) continue;
    if (Sable.HELPER.getTrackingOrVehicleSubLevel(otherPlayer) == serverSubLevel) {
        Vector3d local = oldPose.transformPositionInverse(
            new Vector3d(otherPlayer.getX(), otherPlayer.getY(), otherPlayer.getZ()), new Vector3d());
        otherPlayersLocal.put(otherPlayer, local);
    }
}

// 传送后：同步所有其他玩家的位置
for (Map.Entry<ServerPlayer, Vector3d> entry : otherPlayersLocal.entrySet()) {
    Vector3d otherNewPos = serverSubLevel.logicalPose()
        .transformPosition(entry.getValue(), new Vector3d());
    otherPlayer.setPos(otherNewPos.x, otherNewPos.y, otherNewPos.z);
    otherPlayer.connection.send(new ClientboundPlayerPositionPacket(...));
}
```

### v24 → v25：站在飞艇上远距离传送"虚空无限下坠"

**问题**：站在飞艇上（不骑乘）远距离跨地图传送时，玩家会经历长时间的虚空下坠，然后才传送成功。坐在飞艇上则瞬间完成。

**根因**：`ServerboundMovePlayerPacketMixin` 的位置变换循环。

传送后的时序：
1. `teleportSubLevel()` 将 `logicalPose` 移到新位置，`player.setPos()` 设置新坐标，发送 `ClientboundPlayerPositionPacket`
2. 但 `trackingSubLevel` 未清除
3. 网络延迟期间，客户端发送移动包（旧坐标）
4. Mixin 处理：`getContaining(旧x, 旧z)` 返回 SubLevel（plot 在旧位置）
5. `logicalPose.transformPosition(旧坐标)` → 旧坐标穿过新 logicalPose → 完全错误的位置
6. `ClientboundPlayerPositionPacket` 到达 → 纠正
7. 客户端又发移动包 → 又弹飞 → 无限循环

**为什么坐着不触发**：原版骑乘系统不发送 `ServerboundMovePlayerPacket`，Mixin 完全不参与。

**修复**：传送后清除 `trackingSubLevel`，使 Mixin 不再做坐标变换：

```java
((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
```

对所有被传送的玩家（传送者 + 飞艇上其他玩家）都需要清除。

### v25 → v26：站在飞艇上只传送玩家，不传送飞艇

**决策**：站在飞艇上传送涉及太多边缘情况（plot 位置固定、tracking 清除时机、`ServerboundMovePlayerPacketMixin` 坐标变换循环等），且站在飞艇上"带着飞艇一起传送"的语义不够直观。简化为：只有骑乘飞艇坐垫时才传送飞艇，站在飞艇上只传送玩家自己。

**修改**：`SableIntegration.isPlayerOnSubLevel()` 从"是否在 SubLevel 上"改为"是否骑乘在 SubLevel 上"：

```java
static boolean isPlayerOnSubLevel(ServerPlayer player) {
    SubLevel subLevel = Sable.HELPER.getTrackingOrVehicleSubLevel(player);
    if (!(subLevel instanceof ServerSubLevel)) return false;
    if (player.getVehicle() != null) return true;          // 骑乘 → 传送飞艇
    ((EntityMovementExtension) player).sable$setTrackingSubLevel(null); // 站着 → 清除tracking
    return false;                                           // 走普通传送
}
```

站在飞艇上时清除 `trackingSubLevel` 是必要的，否则 `ServerboundMovePlayerPacketMixin` 会在下一个移动包中把玩家弹回飞艇位置。

### v26 → v27：只有骑乘者随飞艇传送

**决策**：`teleportSubLevel` 中的 `otherPlayersLocal` 逻辑会把飞艇上所有玩家（包括站着的）一起传送。这与 v26 的"站着只传送玩家自己"的决策不一致。简化：只有骑乘坐垫的实体随飞艇传送，站着的留在原地。

**修改**：删除 `SableIntegration.teleportSubLevel()` 中的 `otherPlayersLocal` 收集和同步逻辑（约 30 行），只保留传送者自身的同步。

**骑乘者（坐垫上）怎么传送**：Sable 的坐垫实体在 SubLevel 内，`logicalPose` 变化后坐垫的世界位置自动更新，骑乘者通过原版骑行系统跟随，不需要额外代码。

> ⚠️ **2026-10-28 勘误**：本条"自动更新，不需要额外代码"的假设不成立——自动携带是逐 tick 差值制，`updateLastPose` 归零差值后传送轮不到它；坐垫必须显式平移。现行口径与实现见 §11.2.1「坐着的生物随艇」。

### v27 → v28：传送逻辑全面修复

**问题1**：跨维度带坐骑传送时，外部手动保存乘客→下车→逐个传送→重新骑乘，但 `Entity.changeDimension()` 内部已经做了同样的事，导致乘客被 `changeDimension` 两次（产生重复实体），且 `vehicle` 变量指向旧维度的已移除实体。

**修复1**：移除外部手动乘客管理，直接调用 `vehicle.changeDimension(transition)`，让原版内部处理乘客传送和重新骑乘。

**问题2**：同维度远距离传送时，`vehicle.dismountTo()` 不加载目标区块，实体可能被移到未加载区块导致"消失"。同时手动发送 `ClientboundPlayerPositionPacket` 同步客户端位置，但 `dismountTo` + 手动发包的顺序可能导致客户端短暂看到玩家在旧位置。

**修复2**：改用 `ensureChunkLoaded` + `vehicle.teleportTo()`。`teleportTo` 内部调用 `moveTo()` + `teleportPassengers()`，`teleportPassengers` 自动遍历所有乘客调用 `moveTo` 同步位置，不需要手动发包。

**问题3**：`teleportToBanner` 手动调用 `targetLevel.getChunk()` 加载区块，但 `executeTeleport` 同维度路径已调用 `ensureChunkLoaded`，重复加载。

**修复3**：移除 `teleportToBanner` 中的冗余区块加载。

**问题4**：Sable 飞艇传送路径没有调用 `ensureChunkLoaded`，虽然 `SableIntegration.teleportSubLevel` 内部加载了区块，但作为防御性编程添加。

**修复4**：在 Sable 路径调用 `teleportSubLevel` 前添加 `ensureChunkLoaded`。

**问题5**：`MapTeleportHandler` 和 `MapTeleportCarriedHandler` 在传送前清空光标物品（`setCarried(EMPTY)`），然后 `safeReturnCarried` 放回背包或掉落。如果传送失败，光标物品已被清空且可能掉落在旧位置。

**修复5**：不再清空光标，直接将光标/槽位中的珍珠引用传给 `TeleportHelper.teleportToMapPosition`。`executeTeleport` 内部的 `consumePearl` 只在传送成功后调用 `pearlStack.shrink(1)`，传送失败时物品不受影响。移除 `safeReturnCarried` 方法。

**问题6**：`MapCoordHelper.isRedXEntry` 没有使用已提取的 `matchEntryPath` 通用方法。

**修复6**：改为 `return matchEntryPath(entry, path -> path.equals("red_x"))`，与 `isBannerType`/`isRedXType` 风格统一。

### v28 → v29：安全Y坐标区分天花板维度

**问题**：`findSafeY` 只使用 `MOTION_BLOCKING + 1`，在地狱中 `MOTION_BLOCKING` 返回基岩天花板（Y≈127），`+1` 后玩家被传送到天花板上方（Y≈128），卡在地狱顶部。

**根因**：`MOTION_BLOCKING` 高度图返回该列最高阻挡运动的方块。在地狱中，基岩天花板（Y≈127）是最高的阻挡方块，不是地板。旧代码不区分天花板维度和无天花板维度，统一向上扫描，导致地狱传送位置在天花板上方。

**修复**：重写 `findSafeY`，根据 `level.dimensionType().hasCeiling()` 区分两种策略：
- **有天花板维度（地狱）**：从天花板向下扫描，找到第一个脚部安全（非实心、非岩浆）、下方有地面（实心或岩浆）、头部安全（非实心）的位置
- **无天花板维度（主世界）**：从地表向上扫描，跳过实心方块和岩浆，找到第一个安全站立位置

返回值直接是玩家站立Y坐标，调用方不再 `+1.0`。

### v29 → v30：GUI传送堆叠珍珠全部消耗 + 光标遮挡 + 扩展地图装饰

**问题1**：手持堆叠活末影珍珠在GUI中传送时，整组珍珠全部消失。

**根因**：`LivingMapGuiTeleportPacket.handle()` 中，生存模式下也执行了 `carriedRestored = true`（因为客户端 `resolveCarriedTag()` 对非创造模式也发送了 carriedTag），导致：
1. 服务端从 carriedTag 恢复光标 → `menu.setCarried(carried)` 设置为N个珍珠
2. `consumePearl()` → `pearlStack.shrink(1)` → 光标变为N-1个
3. `carriedRestored = true` → `menu.setCarried(ItemStack.EMPTY)` 清空服务端光标
4. 发送 `CarriedUpdatePacket` 携带N-1个珍珠
5. `broadcastChanges()` → `synchronizeCarriedToRemote()` 检测到光标从N-1变为EMPTY，发送原版包携带EMPTY
6. 客户端先收到 `CarriedUpdatePacket`（N-1），再收到原版包（EMPTY），最终光标为空

**修复**：区分创造/非创造模式处理光标状态：

| 模式 | carriedTag | carriedRestored | 光标同步方式 |
|------|-----------|----------------|-------------|
| 创造 | 发送（解决创造模式服务端无光标问题） | 可为true | `CarriedUpdatePacket` 强制同步 |
| 生存 | 不发送（服务端已有正确光标） | 始终false | `broadcastChanges()` 自动同步 |

```java
// 客户端：只在创造模式下发送 carriedTag
private CompoundTag living_item$resolveCarriedTag() {
    if (!(mc.screen instanceof CreativeModeInventoryScreen)) return null;
    ItemStack carried = menu.getCarried();
    if (carried.isEmpty()) return null;
    return (CompoundTag) carried.saveOptional(mc.player.registryAccess());
}

// 服务端：只在创造模式下恢复光标和发送 CarriedUpdatePacket
boolean carriedRestored = false;
if (player.isCreative() && packet.carriedTag() != null) {
    menu.setCarried(carried);
    carriedRestored = true;
}
// ...传送逻辑...
if (player.isCreative() && (carriedRestored || pearlFromCursor)) {
    ItemStack modifiedCarried = menu.getCarried().copy();
    menu.setCarried(ItemStack.EMPTY);
    PacketDistributor.sendToPlayer(player, new CarriedUpdatePacket(carriedSyncTag));
}
menu.broadcastChanges(); // 生存模式依赖此调用同步消耗后的物品
```

**问题2**：手持活末影珍珠悬浮在扩展地图区域上时，光标物品图标遮挡地图内容。

**修复**：注入 `AbstractContainerScreen.renderFloatingItem` 方法，当光标物品为活末影珍珠且鼠标位于扩展地图区域时，取消渲染光标物品。

```java
@Inject(method = "renderFloatingItem", at = @At("HEAD"), cancellable = true)
private void living_item$hideFloatingPearl(GuiGraphics guiGraphics, ItemStack stack,
                                            int x, int y, String text, CallbackInfo ci) {
    if (LivingEnderPearlFunction.isLivingEnderPearl(stack)) {
        living_item$updateMapGroups();
        float cursorX = x + 8;  // 光标中心点（已减去 leftPos/topPos 偏移）
        float cursorY = y + 8;
        for (LivingMapLayout.MapGroup group : living_item$mapGroups) {
            float relAreaX = group.x() - LivingMapLayout.SLOT_BORDER_OFFSET;
            float relAreaY = group.y() - LivingMapLayout.SLOT_BORDER_OFFSET;
            float areaSize = group.n() * LivingMapLayout.SLOT_SIZE;
            if (cursorX >= relAreaX && cursorX < relAreaX + areaSize
                && cursorY >= relAreaY && cursorY < relAreaY + areaSize) {
                ci.cancel();
                return;
            }
        }
    }
}
```

**坐标系统说明**：`renderFloatingItem` 的 `x`/`y` 参数已在 `render()` 的 `guiGraphics.pose().translate(leftPos, topPos, 0)` 变换之后，是相对于GUI左上角的坐标。`group.x()`/`group.y()` 是槽位相对于容器原点的偏移，也是相对于 `(leftPos, topPos)` 的偏移，因此两者在同一坐标系中可以直接比较。

**问题3**：扩展地图不渲染旗帜、红色大叉等装饰图案。`ExpandedMapTexture` 仅处理了颜色数据（`mapData.colors`），未渲染 `MapDecoration`。

**修复**：新增 `living_item$renderExpandedMapDecorations` 方法，参考原版 `MapRenderer.render()` 的装饰渲染逻辑：

```java
private void living_item$renderExpandedMapDecorations(GuiGraphics guiGraphics,
        MapItemSavedData mapData, int areaX, int areaY, int areaSize) {
    MapDecorationTextureManager decoTextures = Minecraft.getInstance().getMapDecorationTextures();
    float scale = (float) areaSize / 128;

    guiGraphics.pose().pushPose();
    guiGraphics.pose().translate(areaX, areaY, 1); // z偏移1，在地图纹理之上

    for (MapDecoration deco : mapData.getDecorations()) {
        // 地图像素坐标 → 屏幕坐标
        float decoX = ((float) deco.x() / 2.0F + 64.0F) * scale;
        float decoY = ((float) deco.y() / 2.0F + 64.0F) * scale;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(decoX, decoY, index * -0.01F);
        guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(deco.rot() * 360 / 16.0F));
        float decoSize = 4.0F * scale;
        guiGraphics.pose().scale(decoSize, decoSize, 1.0F);
        guiGraphics.pose().translate(-0.5F, 0.5F, 0.0F);

        // 使用 VertexConsumer 渲染装饰纹理
        TextureAtlasSprite sprite = decoTextures.get(deco);
        VertexConsumer vc = guiGraphics.bufferSource()
            .getBuffer(RenderType.text(sprite.atlasLocation()));
        Matrix4f matrix = guiGraphics.pose().last().pose();
        vc.addVertex(matrix, -1, 1, 0).setColor(-1).setUv(u0, v0).setLight(0xF000F0);
        // ... 四个顶点 ...

        guiGraphics.pose().popPose();
    }
    guiGraphics.pose().popPose();
}
```

**渲染要点**：

| 参数 | 原版 MapRenderer | 扩展地图 | 说明 |
|------|-----------------|---------|------|
| 坐标变换 | `translate(mapX, mapY, z)` | `translate(areaX, areaY, 1)` | 扩展地图在 PoseStack z=300 基础上偏移+1 |
| 缩放 | 原版固定大小 | `4.0F * scale` | scale = areaSize / 128，随地图尺寸缩放 |
| 旋转 | `deco.rot() * 360 / 16` | 同左 | 装饰旋转角度，16级离散 |
| 纹理 | `MapDecorationTextureManager.get(deco)` | 同左 | 返回 `TextureAtlasSprite`，从图集获取 |
| 渲染方式 | `VertexConsumer` + `RenderType.text()` | 同左 | 使用文字渲染类型确保透明度正确 |
| 光照 | `0xF000F0`（全亮） | 同左 | GUI渲染不需要光照计算 |

**装饰像素坐标计算**：`MapDecoration.x()`/`y()` 是字节值（-128~127），原版通过 `x / 2.0 + 64.0` 映射到 [0, 128] 像素坐标范围。扩展地图乘以 `scale` 将像素坐标映射到实际屏幕尺寸。

### v30 → v31：扩展地图左上角传送位置错误 + 光标隐藏坐标bug + 光标形状改为十字形

**问题1**：在扩展地图的左上角（原活地图槽位所在区域），右键传送时传送到地图中心，而非鼠标点击位置对应的实际显示区域位置。

**根因**：`LivingMapLayout.findGroupAt()` 基于鼠标坐标检测扩展地图区域时，在某些边界条件下对左上角区域返回 null。此时点击事件落入 `GuiInteractionHelper.tryInteract()`，匹配 `map_teleport_carried` 交互规则（trigger=ENDER_PEARL, target=FILLED_MAP），触发 `MapTeleportCarriedHandler` 传送到地图中心（`mapData.centerX, mapData.centerZ`），而非使用 UV 坐标精确传送。

**修复**：在 `mouseClicked` 和 `mouseReleased` 中，当 `findGroupAt()` 返回 null 时，添加基于 `hoveredSlot` 的备用查找——通过 `MapGroup.containsSlot(hoveredSlot.index)` 检查当前悬浮槽位是否属于某个扩展地图组：

```java
// mouseClicked 中
if (living_item$hasLivingEnderPearl()) {
    LivingMapLayout.MapGroup group = LivingMapLayout.findGroupAt(
        living_item$mapGroups, mouseX, mouseY, leftPos, topPos);

    // 备用检查：findGroupAt 返回 null 时，通过 hoveredSlot 查找所属组
    if (group == null && this.hoveredSlot != null) {
        group = living_item$findGroupBySlot(this.hoveredSlot.index);
    }

    if (group != null) {
        // 精确 UV 传送...
    }
}

// mouseReleased 中同样添加备用检查
if (living_item$hasLivingEnderPearl()) {
    boolean inExpandedArea = LivingMapLayout.findGroupAt(...) != null;
    if (!inExpandedArea && this.hoveredSlot != null) {
        inExpandedArea = living_item$findGroupBySlot(this.hoveredSlot.index) != null;
    }
    if (inExpandedArea) { cir.setReturnValue(true); return; }
}
```

新增辅助方法 `living_item$findGroupBySlot`：

```java
@Unique
@Nullable
private LivingMapLayout.MapGroup living_item$findGroupBySlot(int slotIndex) {
    for (LivingMapLayout.MapGroup group : living_item$mapGroups) {
        if (group.containsSlot(slotIndex)) {
            return group;
        }
    }
    return null;
}
```

**问题2**：`renderFloatingItem` 中光标物品隐藏的坐标比较使用了错误的坐标系——`cursorX/cursorY`（`x + 8`, `y + 8`）是屏幕绝对坐标，而 `relAreaX/relAreaY`（`group.x() - SLOT_BORDER_OFFSET`）是容器相对坐标，两者不在同一坐标系中，导致光标隐藏判断失效。

**修复**：将容器相对坐标转换为屏幕绝对坐标，加上 `leftPos`/`topPos` 偏移：

```diff
- float relAreaX = group.x() - LivingMapLayout.SLOT_BORDER_OFFSET;
- float relAreaY = group.y() - LivingMapLayout.SLOT_BORDER_OFFSET;
+ float areaLeft = leftPos + group.x() - LivingMapLayout.SLOT_BORDER_OFFSET;
+ float areaTop = topPos + group.y() - LivingMapLayout.SLOT_BORDER_OFFSET;
```

> **注意**：v30 文档中关于 `renderFloatingItem` 坐标系的说明有误——`x`/`y` 参数并非"相对于GUI左上角"，而是屏幕绝对坐标。`renderFloatingItem` 在 `render()` 方法中被调用时，`guiGraphics.pose()` 的变换已在 `blitOffset` 处理中恢复，`x`/`y` 直接对应屏幕像素位置。

**问题3**：GUI 扩展地图上的传送光标为 4 像素正方形，视觉上不够直观。

**修复**：将 `LivingMapTargetRenderer.renderMarkerGui` 的光标形状从带边框的实心正方形改为 5 像素组成的十字形：

```
  ■
■ ■ ■
  ■
```

5 个 `guiGraphics.fill()` 调用分别绘制上、左、中心、右、下，每个方块大小为 `pixelSize × pixelSize`，以鼠标所在的地图像素为中心向四个方向延伸一格。

### v31 → v32：交互拦截精简 + 单个活地图UV传送 + 光标隐藏 + 左上角传送修复

**问题1**：扩展地图的交互拦截逻辑分散在5个注入点中（`mouseClicked`、`mouseReleased`、`renderSlot`、`renderFloatingItem`、`isSlotInExpandedMap`），其中 `isSlotInExpandedMap` 无条件拦截扩展地图区域内的所有点击，导致普通左键移动物品操作也被拦截。

**修复**：精简交互拦截逻辑为3个核心注入点：

| 注入点 | 功能 | 条件 |
|--------|------|------|
| `mouseClicked` | 右键+活末影珍珠时拦截扩展地图/单个活地图区域点击，发送UV传送包 | `button == 1 && hasLivingEnderPearl()` |
| `mouseClicked` | `GuiInteractionHelper.tryInteract` 处理活物品交互 | 始终检查 |
| `renderFloatingItem` | 活末影珍珠悬浮在扩展地图/单个活地图上时隐藏光标物品 | `isLivingEnderPearl(stack)` |

删除 `isSlotInExpandedMap` 方法和 `renderSlot` 中的无条件拦截，删除 `mouseReleased` 中的扩展地图拦截。左键移动物品操作不再被任何逻辑拦截。

**问题2**：单个活地图（非扩展地图）槽位不支持UV精确传送，右键传送时走 `GuiInteractionHelper` → `MapTeleportCarriedHandler` 传送到地图中心。

**修复**：在 `mouseClicked` 中添加单个活地图槽位的检测和UV传送逻辑：

```java
if (this.hoveredSlot != null && LivingMapLayout.isSingleLivingMapSlot(this.hoveredSlot)) {
    float[] uv = LivingMapLayout.computeSingleSlotUV(this.hoveredSlot, mouseX, mouseY, leftPos, topPos);
    CompoundTag carriedTag = living_item$resolveCarriedTag();
    PacketDistributor.sendToServer(new LivingMapGuiTeleportPacket(
        this.hoveredSlot.index, uv[0], uv[1], carriedTag));
    cir.setReturnValue(true);
    return;
}
```

新增 `LivingMapLayout.computeSingleSlotUV` 方法，将单个槽位内的鼠标坐标转换为 [0,1] 范围的UV坐标：

```java
public static float[] computeSingleSlotUV(Slot slot, double mouseX, double mouseY, int leftPos, int topPos) {
    double areaLeft = leftPos + slot.x - SLOT_BORDER_OFFSET;
    double areaTop = topPos + slot.y - SLOT_BORDER_OFFSET;
    double areaSize = SLOT_SIZE;
    float u = (float) ((mouseX - areaLeft) / areaSize);
    float v = (float) ((mouseY - areaTop) / areaSize);
    u = Math.max(0f, Math.min(1f, u));
    v = Math.max(0f, Math.min(1f, v));
    return new float[]{u, v};
}
```

新增 `LivingMapLayout.isSingleLivingMapSlot` 方法，判断槽位是否为单个活地图（已打开的活地图，非空地图）。

**问题3**：手持活末影珍珠悬浮在单个活地图槽位上时，光标物品图标不会隐藏（仅对扩展地图区域做了隐藏）。

**修复**：在 `renderFloatingItem` 注入中添加单个活地图槽位的遍历检查：

```java
for (Slot slot : this.menu.slots) {
    if (LivingMapLayout.isSingleLivingMapSlot(slot)) {
        float relSlotX = slot.x - LivingMapLayout.SLOT_BORDER_OFFSET;
        float relSlotY = slot.y - LivingMapLayout.SLOT_BORDER_OFFSET;
        float slotSize = LivingMapLayout.SLOT_SIZE;
        if (cursorX >= relSlotX && cursorX < relSlotX + slotSize
            && cursorY >= relSlotY && cursorY < relSlotY + slotSize) {
            ci.cancel();
            return;
        }
    }
}
```

**问题4**：扩展地图左上角（原活地图槽位所在区域）右键传送时，传送到地图中心而非鼠标点击位置。`findGroupAt()` 在某些边界条件下对左上角区域返回 null，导致点击落入 `GuiInteractionHelper.tryInteract()` → `MapTeleportCarriedHandler` 传送到地图中心。

**修复**：在 `mouseClicked` 中，当 `findGroupAt()` 返回 null 时，通过 `hoveredSlot` 备用查找所属扩展地图组：

```java
LivingMapLayout.MapGroup group = LivingMapLayout.findGroupAt(
    living_item$mapGroups, mouseX, mouseY, leftPos, topPos);
if (group == null && this.hoveredSlot != null) {
    group = living_item$findGroupBySlot(this.hoveredSlot);
}
```

新增辅助方法 `living_item$findGroupBySlot`，遍历所有 MapGroup 检查 hoveredSlot 是否属于某个组：

```java
@Unique
@Nullable
private LivingMapLayout.MapGroup living_item$findGroupBySlot(Slot slot) {
    for (LivingMapLayout.MapGroup group : living_item$mapGroups) {
        for (int idx : group.slotIndices()) {
            if (menu.slots.get(idx) == slot) {
                return group;
            }
        }
    }
    return null;
}
```

**问题5**：删除了 `MapTeleportHandler` 和 `MapTeleportCarriedHandler` 的注册，统一走 `LivingMapGuiTeleportPacket` UV传送逻辑。`GuiInteractionHelper.tryInteract` 仅处理非地图传送的活物品交互。

**交互拦截优先级总结**：

```
mouseClicked:
  1. 右键 + 活末影珍珠？
     ├─ findGroupAt 命中扩展地图？→ UV传送（computeUV）
     ├─ findGroupBySlot 备用命中？→ UV传送（computeUV）
     └─ hoveredSlot 是单个活地图？→ UV传送（computeSingleSlotUV）
  2. GuiInteractionHelper.tryInteract → 活物品交互（非地图传送）
  3. 其他逻辑（中键活箱子、Shift+左键活箱子快捷存放）

renderFloatingItem:
  活末影珍珠 + 鼠标在扩展地图/单个活地图区域？→ 取消渲染光标物品
```

### v32 → v33：未探索区域传送——消耗一组活末影珍珠

**问题**：活空地图远程开图创建的地图，其目标区域在地图上是未探索的。旧机制下GUI单活地图传送可以传送到地图中心（绕过未探索限制），但v32统一了4个场景的传送逻辑后，未探索区域被完全拒绝传送，导致远程开图的地图无法使用传送功能。

**修复**：修改 `MapTeleportExecutor.execute()` 中未探索区域的处理逻辑，允许消耗一组（16个）活末影珍珠传送到未探索区域：

| 模式 | 已探索区域 | 未探索区域 |
|------|-----------|-----------|
| 生存模式 | 消耗1个珍珠 | 消耗16个珍珠（一组） |
| 创造模式 | 不消耗 | 不消耗 |

```java
// MapTeleportExecutor.execute() 中
boolean unexplored = !MapCoordHelper.isExplored(mapData, mapX, mapY);
if (unexplored) {
    if (player.isCreative()) {
        // 创造模式免费传送
        success = TeleportHelper.teleportToMapPosition(..., pearlStack, true);
    } else if (pearlStack.getCount() >= UNEXPLORED_PEARL_COST) {
        // 生存模式：消耗一组珍珠传送
        success = TeleportHelper.teleportToMapPosition(..., pearlStack, true);
    } else {
        // 珍珠不足，拒绝传送
        TeleportHelper.sendUnexploredMessage(player);
        return new Result(false, false);
    }
} else {
    success = TeleportHelper.teleportToMapPosition(..., pearlStack, false);
}
```

**消耗逻辑**：`TeleportHelper.consumePearl` 根据 `unexplored` 参数决定消耗数量：

```java
private static void consumePearl(ServerPlayer player, ItemStack pearlStack, boolean unexplored) {
    if (player.isCreative()) return;
    if (unexplored) {
        pearlStack.shrink(MapTeleportExecutor.UNEXPLORED_PEARL_COST); // 16
    } else {
        pearlStack.shrink(1);
    }
}
```

**提示消息更新**：珍珠不足时提示"此区域尚未探索，需要一组（16个）活末影珍珠才能传送"，告知玩家所需数量。

**四个场景统一**：手持传送、展示框传送、GUI扩展地图传送、GUI单个活地图传送均通过 `MapTeleportExecutor.execute()` 共享此逻辑，行为一致。

**常量**：`MapTeleportExecutor.UNEXPLORED_PEARL_COST = 16`（末影珍珠最大堆叠数）。

### v33 → v34：同维度载具传送客户端位置不同步导致抽搐

**问题**：同维度骑乘坐骑远距离传送后，玩家处于不断抽搐状态，皮肤发红（受击效果），视角抖动，无法移动和正常操作。

**根因**：`vehicle.teleportTo()` 内部的 `teleportPassengers()` 只调用 `Entity::moveTo` 设置乘客坐标，不会为 `ServerPlayer` 发送 `ClientboundPlayerPositionPacket`。客户端仍持有旧位置，继续基于旧位置发送移动包，服务端不断纠正 → 客户端回弹 → 抽搐。加上后续 `player.hurt()` 的受击效果（红屏+视角抖动），抽搐更加明显。

**为什么跨维度不会出现此问题**：跨维度走 `changeDimension()`，客户端收到 `ClientboundRespawnPacket`（维度切换），整个世界状态重置，不存在"旧位置"冲突。

**原版末影珍珠的做法**：`ThrownEnderpearl.onHit()` 中，即使是同维度也走 `player.changeDimension()`，其 `ServerPlayer` 重写版本在同维度分支调用 `connection.teleport()` + `connection.resetPosition()`，正确发送位置同步包。

**修复**：同维度传送改用 `player.changeDimension()`，载具传送流程改为：

```java
// 同维度 + 有载具
List<Entity> passengers = new ArrayList<>(vehicle.getPassengers());
for (Entity passenger : passengers) {
    passenger.stopRiding();                    // 1. 所有乘客下马
}
vehicle.teleportTo(destX, destY, destZ);       // 2. 传送载具
DimensionTransition transition = new DimensionTransition(
    targetLevel, new Vec3(destX, destY, destZ), Vec3.ZERO,
    player.getYRot(), player.getXRot(), DimensionTransition.DO_NOTHING);
player.changeDimension(transition);            // 3. 传送玩家（发送 ClientboundPlayerPositionPacket）
for (Entity passenger : passengers) {
    if (passenger != player && passenger instanceof ServerPlayer serverPassenger) {
        serverPassenger.connection.teleport(destX, destY, destZ, ...);  // 4. 其他玩家乘客同步位置
        serverPassenger.connection.resetPosition();
    }
}
for (Entity passenger : passengers) {
    passenger.startRiding(vehicle, true);      // 5. 重新骑乘
}

// 同维度 + 无载具
player.changeDimension(transition);            // 替代原来的 player.teleportTo()
```

**关键**：`ServerPlayer.changeDimension()` 同维度分支只做 `connection.teleport()` + `connection.resetPosition()`，不会触发维度切换逻辑（不发送 `ClientboundRespawnPacket`），开销极小。

### v34 → v35：光标逻辑清理 + tooltip拦截 + 十字光标修复 + 未探索消耗从背包凑

**问题1**：GUI传送中光标持有活末影珍珠时的同步逻辑复杂且存在bug（`carriedTag` 序列化、`CarriedUpdatePacket` 强制同步等），维护成本高。

**修复**：完全移除光标相关逻辑，简化交互流程：

- `LivingMapGuiTeleportPacket`：删除 `carriedTag` 字段及编解码逻辑，删除 `CarriedUpdatePacket` 同步，`resolvePearlStack` 仅从主/副手查找珍珠
- `AbstractContainerScreenMixin`：`hasLivingEnderPearl()` 移除 `menu.getCarried()` 检查，删除 `living_item$resolveCarriedTag` 方法，删除 `living_item$hideFloatingPearl` 注入
- 删除中键+活箱子拦截逻辑（不再需要）
- GUI传送现在只认主/副手的活末影珍珠，不检查光标

**问题2**：手持活末影珍珠悬浮在扩展地图上时会显示物品tooltip，影响视觉。

**修复**：注入 `renderTooltip` 方法，当手持活末影珍珠且鼠标在扩展地图区域或单个活地图槽位上时，取消tooltip渲染。

**问题3**：多个扩展地图时，每个地图上都会渲染十字光标，而非只在鼠标所在的地图上渲染。

**修复**：在十字光标渲染条件中增加 `findGroupAt(...) == group` 判断，确保只在鼠标实际所在的扩展地图上渲染光标。

**问题4**：未探索区域传送消耗只检查单个栈数量是否≥16，无法从多个栈凑齐16个。

**修复**：
- `LivingEnderPearlFunction` 新增 `countInInventory(player)` 统计整个背包活末影珍珠总数
- `LivingEnderPearlFunction` 新增 `consumeFromInventory(player, amount)` 从多个栈依次扣除凑齐指定数量
- `MapTeleportExecutor.execute()` 未探索判断改为 `countInInventory(player) >= UNEXPLORED_PEARL_COST`
- `TeleportHelper.consumePearl()` 未探索消耗改为 `consumeFromInventory(player, UNEXPLORED_PEARL_COST)`

### v35 → v36：容器区块缓存遍历 ConcurrentModification 导致服务器崩溃

**问题**：频繁传送到未探索区域后，游戏进程崩溃，服务器线程抛出 `NullPointerException`：

```
java.lang.NullPointerException: Cannot invoke "it.unimi.dsi.fastutil.objects.ObjectArrayList.get(int)" 
  because "this.wrapped" is null
    at it.unimi.dsi.fastutil.objects.ObjectOpenHashSet$SetIterator.next(ObjectOpenHashSet.java:575)
    at java.util.Collections$UnmodifiableCollection$1.next(Collections.java:1080)
    at com.qiqi.li.LivingItem.processLevelContainers(LivingItem.java:198)
```

**根因**：`processLevelContainers` 在遍历 `ContainerChunkCache` 的区块集合时，调用了 `cache.removeChunk()` 修改底层 `ObjectOpenHashSet`，触发 fastutil 迭代器的 fail-fast 机制。

具体流程：
1. `getCachedChunks()` 返回 `Collections.unmodifiableSet(raw)` — 只是底层 `ObjectOpenHashSet` 的只读视图，不是副本
2. `for (var chunkPos : chunkSet)` 遍历时，迭代器直接操作底层集合的内部数组
3. 遍历中调用 `cache.removeChunk()` → 修改底层 `ObjectOpenHashSet` → 迭代器检测到结构修改，将内部 `wrapped` 数组置为 null → 下一次 `next()` 调用抛出 NPE

**为什么频繁传送更容易触发**：频繁传送到未探索区域时，区块加载/卸载频繁，`processLevelContainers` 中"区块已卸载"或"区块不再包含容器"的判断更频繁命中，`removeChunk` 调用次数大增。

**修复**：两层防御：

**修复1**：`processLevelContainers` 中延迟移除 — 遍历时收集需要移除的区块到 `toRemove` 列表，遍历结束后统一调用 `cache.removeChunk()`：

```java
var toRemove = new ArrayList<ChunkPos>();

for (var chunkPos : chunkSet) {
    if (!level.hasChunk(chunkPos.x, chunkPos.z)) {
        toRemove.add(chunkPos);  // 不再立即移除
        continue;
    }
    // ... 处理容器 ...
    if (!hasContainer) {
        toRemove.add(chunkPos);  // 不再立即移除
    }
}

// 遍历结束后统一移除
for (var chunkPos : toRemove) {
    cache.removeChunk(level.dimension(), chunkPos);
}
```

**修复2**：`ContainerChunkCache.getCachedChunks()`（旧名，已废弃）返回快照副本 — 从 `Collections.unmodifiableSet(raw)` 改为 `new HashSet<>(raw)`，确保即使区块加载/卸载事件在遍历期间修改了底层集合，也不会影响正在进行的遍历：

```java
public Set<ChunkPos> getCachedChunks(ResourceKey<Level> dim) {
    Set<ChunkPos> raw = chunkCache.get(dim);
    if (raw == null || raw.isEmpty()) return Collections.emptySet();
    return new HashSet<>(raw);  // 快照副本，而非原始集合的视图
}
```

**为什么 `Collections.unmodifiableSet()` 不够安全**：它只阻止通过该视图修改集合，但底层集合被其他途径（如事件回调 `onChunkLoad`/`onChunkUnload`）修改时，正在遍历该视图的迭代器仍会崩溃。返回快照副本则完全隔离了遍历与修改。

> ⚠️ **后续变更（2026-09-18）**：该方法已更名为
> **`ContainerChunkCache.getProcessableChunks(ServerLevel)`** —— 签名由「维度 Key」改为
> 「`ServerLevel`」，并在快照之上**新增 ticking 过滤**（只返回 `isPositionTicking` 为真的区块）。
> 上面这段历史记录里的 `getCachedChunks` / `getCachedChunks(ResourceKey<Level>)` 已不存在。
> 原因与不变量见 [living-item-infrastructure.md](../system-design/living-item-infrastructure.md) §3.2.1。

### v36 → v37：活末影珍珠查找遗漏副手槽位

**问题**：`LivingEnderPearlFunction.findInInventory()` 只遍历 `player.getInventory().items`（主背包 36 格），不检查副手槽位。当活末影珍珠只在副手时，手持传送会静默失败。

**影响范围**：

| 场景 | 珍珠查找方法 | 修复前 | 修复后 |
|------|------------|--------|--------|
| 手持传送 | `findInInventory(player)` | ❌ 不检查副手 | ✅ 检查副手 |
| GUI传送（创造模式） | `findInInventory(player)` | ❌ 不检查副手 | ✅ 检查副手 |
| GUI传送（生存模式） | `resolvePearlStack(player)` | ✅ 已检查主/副手 | 不变 |
| 展示框传送 | `resolvePearlStack(player, heldItem)` | ✅ 传入的 heldItem 已检查主/副手 | 不变 |

**修复**：在 `findInInventory` 方法末尾添加副手检查：

```java
@Nullable
public static ItemStack findInInventory(ServerPlayer player) {
    if (isOnCooldown(player)) return null;
    for (ItemStack stack : player.getInventory().items) {
        if (isLivingEnderPearl(stack)) {
            return stack;
        }
    }
    // 修复：主背包未找到时，检查副手
    ItemStack offhand = player.getOffhandItem();
    if (isLivingEnderPearl(offhand)) {
        return offhand;
    }
    return null;
}
```

**注意**：`countInInventory()` 和 `consumeFromInventory()` 原本已正确检查副手，无需修改。

### v37 → v38：展示框活地图传送时客户端未取消事件导致地图旋转

**问题**：`ItemFrameMapTeleportHandler.onEntityInteractSpecific()` 第一行 `if (!(event.getEntity() instanceof ServerPlayer player)) return;` 导致客户端事件直接返回，不取消事件。客户端的原版展示框交互逻辑正常执行，将活地图旋转 45°。服务端虽然取消了事件，但不会发送纠正包（因为服务端认为交互从未发生），导致客户端-服务端展示框旋转状态不同步。

**触发条件**：玩家手持活末影珍珠右键展示框上的活地图时，传送成功但地图被旋转。在机械动力载具上更容易观察到（载具传送后展示框状态变化更明显）。

**根因**：

```java
// 修复前：客户端事件直接 return，不取消
if (!(event.getEntity() instanceof ServerPlayer player)) return;  // ← 客户端直接跳过
// ... 后续取消事件的代码在客户端不会执行
event.setCanceled(true);  // ← 只在服务端执行
```

**修复**：将 `ServerPlayer` 检查移到事件取消之后，确保客户端和服务端都取消事件，防止原版展示框旋转逻辑执行。传送逻辑仅在服务端执行：

```java
// 修复后：先取消事件（客户端+服务端），再判断服务端执行传送
if (!(event.getTarget() instanceof ItemFrame frame)) return;
if (!LivingItemManager.isLivingMap(frame.getItem())) return;

ItemStack heldItem = event.getEntity().getMainHandItem();
if (!LivingEnderPearlFunction.isLivingEnderPearl(heldItem)) {
    heldItem = event.getEntity().getOffhandItem();
    if (!LivingEnderPearlFunction.isLivingEnderPearl(heldItem)) return;
}

// 客户端和服务端都取消事件，防止原版展示框旋转逻辑执行
event.setCanceled(true);
event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));

// 传送逻辑仅在服务端执行
if (!(event.getEntity() instanceof ServerPlayer player)) return;
```

### v38 → v39：创造模式 GUI 传送单个活地图失败（SlotWrapper 索引不匹配）

**问题**：创造模式下右键单个活地图无法传送，扩展地图传送正常。服务端日志显示 `resolveSlot returned null for slotIndex=0`。

**根因**：创造模式下客户端使用 `CreativeModeInventoryScreen.ItemPickerMenu`，`hoveredSlot.index` 是 `ItemPickerMenu` 的槽位索引。但服务端的 `player.containerMenu` 是 `InventoryMenu`，两者的槽位索引不对应。例如客户端 slot 0 指向背包第一格，而服务端 `InventoryMenu` 的 slot 0 是合成结果槽。

**为什么扩展地图不受影响**：扩展地图的 `MapGroup.topLeftSlotIndex()` 也是 `ItemPickerMenu` 的索引，同样存在不匹配问题。但扩展地图传送在之前的版本中可能未在创造模式下测试过，或恰好索引对齐。

**SlotWrapper 机制**：`CreativeModeInventoryScreen` 的 `ItemPickerMenu` 中，背包槽位被 `SlotWrapper` 包装。`SlotWrapper` 持有底层 `InventoryMenu` 的 `Slot` 引用（通过 `target` 字段），其 `index` 才是服务端能识别的索引。

**修复**：在 `AbstractContainerScreenMixin` 中添加 `living_item$resolveServerSlotIndex` 方法，发送传送包前解包 `SlotWrapper`：

```java
@Unique
private int living_item$resolveServerSlotIndex(Slot slot) {
    if (slot instanceof LivingItemSlotWrapperAccessor accessor) {
        return accessor.living_item$getWrappedTarget().index;
    }
    return slot.index;
}

@Unique
private int living_item$resolveServerSlotIndex(int clientSlotIndex) {
    if (clientSlotIndex >= 0 && clientSlotIndex < menu.slots.size()) {
        Slot slot = menu.slots.get(clientSlotIndex);
        if (slot instanceof LivingItemSlotWrapperAccessor accessor) {
            return accessor.living_item$getWrappedTarget().index;
        }
    }
    return clientSlotIndex;
}
```

`LivingItemSlotWrapperAccessor` 是通过 Mixin `@Accessor` 暴露 `SlotWrapper.target` 字段的接口
（命名铁律见 AGENTS.md「Mixin 铁律」：方法名带 `living_item$` 前缀，防与其它模组在目标类上
撞生成的合成方法名 ⇒ `Incompatible @Accessor` 崩溃；前缀会让 Mixin 的 `get`/`is` 推断失效，
故字段名必须显式 ⇒ 否则 `InvalidAccessorException` 启动即崩）：

```java
@Mixin(targets = "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$SlotWrapper")
public interface LivingItemSlotWrapperAccessor {
    @Accessor("target")
    Slot living_item$getWrappedTarget();
}
```

**调用点**：`mouseClicked` 中发送 `LivingMapGuiTeleportPacket` 时，对 `group.topLeftSlotIndex()` 和 `hoveredSlot` 都调用 `resolveServerSlotIndex`，确保客户端发送的槽位索引与服务端 `InventoryMenu` 一致。

### v39 → v40：跨地图传送首次传送到基岩层

**问题**：跨地图传送到一个很久没有传送过的地图时，玩家会被传送到基岩层（Y=-64），卡在方块里面。后续再传送到同一地图则正常。

**根因**：`Level.getHeightmapPos()` 内部先调用 `hasChunk()` 检查区块是否已加载，如果 `hasChunk()` 返回 `false`，直接返回 `getMinBuildHeight()`（主世界 -64，即基岩层高度）。

```java
// Level.java
public int getHeight(Heightmap.Types heightmapType, int x, int z) {
    if (this.hasChunk(...)) {                          // ← 先检查区块是否"已加载"
        return this.getChunk(...).getHeight(...) + 1;  // ← 已加载：从区块读取高度图
    } else {
        return this.getMinBuildHeight();               // ← 未加载：返回 -64（基岩层！）
    }
}
```

而 `ensureChunkLoaded` 通过 `level.getChunk()` 加载区块时，内部添加的是 `TicketType.UNKNOWN` 类型的 ticket，其超时时间仅 **1 tick**：

```java
// TicketType.java
public static final TicketType<ChunkPos> UNKNOWN = create("unknown", Comparator.comparingLong(ChunkPos::toLong), 1);
//                                                                                                            ↑ timeout = 1 tick
```

在 `ServerChunkCache.tick()` 的 `purgeStaleTickets()` 中，超时的 ticket 会被立即清理。如果区块没有其他 ticket 保持加载（如玩家附近的 `PLAYER` ticket），`hasChunk()` 就会返回 `false`。

**为什么"第一次传送到基岩层，后续正常"**：

| 次数 | 区块状态 | hasChunk() | getHeightmapPos() 返回 |
|------|---------|-----------|----------------------|
| 第一次 | 区块从未加载，`ensureChunkLoaded` 添加 `UNKNOWN` ticket（1 tick 超时） | `false`（ticket 可能已被清理） | `getMinBuildHeight()` = -64 |
| 后续 | 玩家已传送到目标位置附近，`PLAYER` ticket 保持区块加载 | `true` | 正确的地表高度 |

**修复**：`findSafeY` 直接从 `ensureChunkLoaded` 返回的 `LevelChunk` 对象读取高度图，绕过 `hasChunk()` 检查。高度图数据本身是正确的，不需要扫描逻辑：

```java
private static int findSafeY(LevelChunk chunk, BlockPos pos) {
    return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX() & 15, pos.getZ() & 15) + 1;
}
```

`ensureChunkLoaded` 改为返回 `ChunkLoadResult` record，包含 `LevelChunk` 和加载耗时：

```java
private record ChunkLoadResult(LevelChunk chunk, long elapsedMs) {}

private static ChunkLoadResult ensureChunkLoaded(ServerLevel level, double x, double z) {
    int chunkX = (int) x >> 4;
    int chunkZ = (int) z >> 4;
    LevelChunk chunk = level.getChunk(chunkX, chunkZ);
    return new ChunkLoadResult(chunk, elapsed);
}
```

同时修复了 `destY = safeY + 1.0` 的 bug：`findSafeY` 返回的已经是玩家脚底 Y 坐标（`chunk.getHeight() + 1`），不需要再加 1。

### v40 → v41：可传送图标扩展至33种 + 准心颜色统一

**问题1**：传送仅支持旗帜（`banner_*`）和红色大叉叉（`red_x`）两种图标，原版地图的33种图标（结构、村庄、玩家、物品帧等）均不可传送。

**修复1**：`MapCoordHelper` 新增 `TELEPORTABLE_DECORATION_PATHS` 常量集（33个注册名路径），新增 `isTeleportableType(decoration)` 和 `isTeleportableEntry(entry)` 判定方法，替换原来的 `isRedXType`/`isRedXEntry`/`isBannerDecorationHit`。`findTargetPointHit` 现在匹配所有33种可传送图标。

**可传送图标（33种）**：

| 类别 | 图标 | 数量 |
|------|------|------|
| 通用 | player, frame, red_marker, blue_marker, target_x, target_point, red_x | 7 |
| 结构 | mansion, monument, jungle_temple, swamp_hut, trial_chambers | 5 |
| 村庄 | village_desert, village_plains, village_savanna, village_snowy, village_taiga | 5 |
| 旗帜 | banner_white ~ banner_black | 16 |

**不可传送图标（2种）**：`player_off_map`、`player_off_limits`——坐标被 `MapItemSavedData` 截断到地图边缘（±128/127），不是真实世界坐标。

**问题2**：准心颜色有4档（金色=旗帜、青色=红X、绿色=已探索、红色=未探索），旗帜和红X用不同颜色区分，但扩展到33种图标后区分颜色意义不大。

**修复2**：合并为3档——橙色（`0xFFFFAA00`，命中任意可传送图标）、绿色（已探索）、红色（未探索）。`LivingMapTargetRenderer` 的 `bannerHit`+`targetPointHit` 参数合并为单个 `decoHit` 参数，`COLOR_BANNER`+`COLOR_TARGET` 合并为 `COLOR_DECO_HIT`。

**修改文件**：

| 文件 | 改动 |
|------|------|
| `MapCoordHelper` | 新增 `TELEPORTABLE_DECORATION_PATHS`、`isTeleportableType`、`isTeleportableEntry`、`isTeleportableDecorationHit`，替换 `isRedXType`/`isRedXEntry`/`isBannerDecorationHit` |
| `LivingMapTargetRenderer` | 合并 `bannerHit`+`targetPointHit` → `decoHit`，合并 `COLOR_BANNER`+`COLOR_TARGET` → `COLOR_DECO_HIT` |
| `MapRendererMixin` | 适配新 API，移除 `MapDecoration` import |
| `ItemInHandRendererMixin` | 同上 |
| `AbstractContainerScreenMixin` | 同上 |

### v41 → v42：修复远距离传送后服务端卡死

**问题**：远距离传送后，服务端完全卡死（无响应约30秒+）。日志显示 `processLevelContainers` 每 tick 耗时 200-600ms，区块数持续增长（46→106），且 `removed=0`（无区块被移除）。

**根因**：`processLevelContainers` 中使用 `level.getChunk(chunkPos.x, chunkPos.z)` 获取区块。`getChunk` 是同步加载调用，会给区块添加 `TicketType.UNKNOWN`（1 tick 超时），阻止区块卸载。这导致：

1. 传送后，旧区块应被卸载
2. 但 `processLevelContainers` 每 tick 遍历缓存，对每个缓存区块调用 `getChunk`
3. `getChunk` 重新加载旧区块（添加 1 tick ticket）
4. 下一个 tick，ticket 过期，区块准备卸载
5. 但 `processLevelContainers` 又调用 `getChunk` 重新加载
6. **死循环**：旧区块永远无法卸载，缓存只增不减

远距离传送后新区块大量加载加入缓存，旧区块又无法卸载移除，缓存暴涨，每 tick 处理时间超过 tick 预算（50ms），服务端越来越慢直至卡死。

**修复**：将 `level.getChunk()` 替换为 `level.getChunkSource().getChunkNow()`。`getChunkNow` 只返回已加载的区块，不触发加载、不添加 ticket。区块未加载时返回 null，直接加入 `toRemove` 移除缓存。

**修改文件**：

| 文件 | 改动 |
|------|------|
| `LivingItem.processLevelContainers` | `level.getChunk()` → `level.getChunkSource().getChunkNow()`，`null` 时加入 `toRemove` |
| `ContainerChunkCache.rescanChunk` | 同上，`level.hasChunk()` + `level.getChunk()` → `getChunkNow()` |

### v42 → v43：远程开图预渲染生物群系轮廓

**问题**：活地图远程开图后，地图完全空白，没有任何地形信息。村民交换的探险地图则能显示水域轮廓和海岸线。

**原因**：`handleLivingMapCreation` 中只调用了 `MapItem.create()` 创建地图，没有调用 `MapItem.renderBiomePreviewMap()` 预渲染生物群系轮廓。`MapItem.create` 创建的 `MapItemSavedData` 的 `colors` 数组默认全为 0（空白），地形数据需要玩家手持地图时通过 `MapItem.update` 逐步填充。

**修复**：在 `MapItem.create` 之后调用 `MapItem.renderBiomePreviewMap(serverLevel, newMap)`。该方法：

1. 扫描地图覆盖范围内 128×128 个采样点的生物群系
2. 判断每个点是否属于水域（`BiomeTags.WATER_ON_MAP_OUTLINES`）
3. 根据水域分布计算海岸线轮廓
4. 用 `MapColor.COLOR_ORANGE`（水域）和 `MapColor.COLOR_BROWN`（海岸线）着色写入 `colors` 数组

`renderBiomePreviewMap` 通过 `BiomeManager.getBiome` → `noiseBiomeSource.getNoiseBiome` 获取生物群系，**不需要区块已加载**，从噪声生成器直接计算，因此远距离开图也能立即渲染。

**效果**：远程开图后，地图立即显示水域轮廓（橙色）和海岸线（棕色），与村民探险地图的初始外观一致。后续玩家手持地图靠近时，`MapItem.update` 会逐步填充详细地形颜色（绿色草地、灰色石头、白色雪地等）。

**修改文件**：

| 文件 | 改动 |
|------|------|
| `handleLivingMapCreation` | `MapItem.create()` 后新增 `MapItem.renderBiomePreviewMap(serverLevel, newMap)` |

### v43 → v44：远程开图结构标记（创建时搜索）

**功能**：远程开图后，在地图上标记中心位置和附近结构图标，类似村民探险地图的结构标记。

**问题**：创建时遍历所有结构标签调用 `findNearestMapStructure()`（螺旋搜索 O(radius²)），10+N 个标签导致开图耗时数秒。

### v44 → v45：结构标记改为懒标记（玩家靠近时扫描）

**功能**：同 v44，但改为玩家靠近地图区域时才扫描结构，开图秒出。

**实现**：重写 `StructureMapDecorator`，从"标签→结构"改为"结构→标签"：

1. **创建时**（`handleLivingMapCreation`）：只调用 `addCenterMarker()`，不搜索结构，开图秒出
2. **运行时**（`LivingMapEventHandler.onPlayerTick`）：玩家手持活地图时，每秒检查：
   - 地图是否已扫描过（`SCANNED_MAPS` Set 缓存）
   - 玩家是否在地图覆盖范围内
   - 若均满足，扫描地图范围内已加载区块的结构引用
3. **扫描逻辑**（`doScan`）：
   - 遍历地图范围内所有区块，`getChunkNow()` 获取已加载区块（不触发加载）
   - 每个区块调用 `getAllReferences()` 获取结构引用（`Map<Structure, LongSet>`）
   - 对每个结构，通过 `structureIconMap` 查找对应图标（O(1) HashMap 查找）
   - 原版结构用对应图标，模组结构用 `TARGET_X`
   - 调用 `MapItemSavedData.addDecoration()` 添加运行时标记

**优势对比**：

| | v44（标签→结构） | v45（结构→标签） |
|--|----------------|------------------|
| 搜索方式 | 每个标签螺旋搜索 | 扫描已加载区块 |
| 调用次数 | 10+N 次 `findNearestMapStructure` | 区块数次 `getAllReferences` |
| 触发时机 | 开图时（卡顿） | 玩家靠近时（自然） |
| 区块加载 | 不需要（但螺旋搜索慢） | 需要（但玩家靠近时已加载） |
| 模组兼容 | 需遍历所有标签 | 自动（`getAllReferences` 返回所有结构） |

**修改文件**：

| 文件 | 改动 |
|------|------|
| `StructureMapDecorator` | 重写：移除 `searchAndMarkStructures`/`searchModStructures`，新增 `scanStructuresLazy`/`doScan` |
| `handleLivingMapCreation` | 移除 `searchAndMarkStructures` 调用，只保留 `addCenterMarker` |
| `LivingMapEventHandler.onPlayerTick` | 新增 `StructureMapDecorator.scanStructuresLazy` 调用 |

### v45 → v46：Mixin 兼容性优化

**目标**：降低 Mixin 兼容性风险，移除高风险 Mixin，改用 NeoForge API 或低风险替代方案。

**变更**：

| 变更 | 旧实现 | 新实现 | 原因 |
|------|--------|--------|------|
| 移除 `MapItemMixin` | `@Inject` 到 `EmptyMapItem.use` | `PlayerInteractEvent.RightClickItem` 事件 | 消除 Mixin 依赖，NeoForge 事件更兼容 |
| 移除 `MapItemUpdateMixin` | `@Redirect` 替换 `Level.getChunk` | 删除，依赖原版 `MapItem.update` | `@Redirect` 高风险，与暮色森林魔法地图冲突导致服务端卡死；玩家附近区块通常已加载 |
| 移除 `BlockEntityMixin` | 接口注入 + 字段注入 `livingItem$stressData` | NeoForge `AttachmentType`（`CONTAINER_STRESS_DATA`） | 框架级支持、自动序列化、类型安全，无需 Mixin |
| `RecipeBookComponentMixin` 3个 `@Redirect` | 替换 `RecipeBookPage` 的 render/tooltip/mouseClick | `RecipeBookPageMixin` 的 `@Inject HEAD cancellable` | `@Redirect` 高风险，`@Inject` 低风险，允许多模组链式共存 |

**Mixin 风险等级**：

| 类型 | 风险 | 说明 |
|------|------|------|
| `@Inject` | 低 | 不修改方法签名和返回值，多模组可共存 |
| `@Redirect` | 高 | 替换整个方法调用，同一调用点只能有一个 Redirect |
| `@ModifyArg`/`@ModifyReturnValue` | 中 | 修改参数或返回值，可能与其他模组冲突 |
| `@Mixin(Interface)` | 低 | 接口注入，运行时多态，不修改原类 |
| `@Shadow @Mutable @Final` | 中 | 修改 final 字段，可能破坏不可变约定 |

**修改文件**：

| 文件 | 改动 |
|------|------|
| `MapItemMixin.java` | 删除 |
| `MapItemUpdateMixin.java` | 删除 |
| `BlockEntityMixin.java` | 删除 |
| `StressDataProvider.java` | 删除 |
| `RecipeBookPageMixin.java` | 新增：3个 `@Inject HEAD cancellable` 替代原 `@Redirect` |
| `RecipeBookComponentMixin.java` | 移除 3个 `@Redirect` 方法 |
| `LivingMapEventHandler.java` | 新增 `handleLivingMapCreation` 方法 |
| `LivingItemManager.java` | 新增 `CONTAINER_STRESS_DATA` AttachmentType 注册 |
| `ContainerLivingItemHandler.java` | `StressDataProvider` → `be.setData(CONTAINER_STRESS_DATA, ...)` |
| `living_item.mixins.json` | 移除 `MapItemMixin`、`MapItemUpdateMixin`、`BlockEntityMixin` |
| `living_item.client.mixins.json` | 新增 `RecipeBookPageMixin` |

### v46 → v48：探索性优化——区块加载优化（v50 已回退）

**背景**：远距离传送到未探索区域时 `ensureChunkLoaded` 使用 `level.getChunk()`（默认 `ChunkStatus.FULL`），导致主线程阻塞等待 289 个区块的生成任务，MSPT 峰值达 16200ms。

**v47 尝试**：将 `ChunkStatus` 从 `FULL` 降为 `LIGHT`，跳过 `SPAWN` 和 `FULL` 两个阶段。但 `LIGHT` 仍依赖 `STRUCTURE_STARTS` 半径 8。

**v48 尝试**：用 `ChunkGenerator.getBaseHeight()` 直接从噪声计算地表高度，彻底绕过区块加载。同时引入 `EntitySetPosRawMixin`（绕过 NeoForge 的 `setPosRaw` 中 `getChunk` 调用）、`prewarmTargetChunks`（异步预热）、`ChunkMapMixin`（临时降低视距）。

**v50 回退原因**：物品栏传送和展示框传送在此优化前就已流畅，证明这些服务端优化并非关键。真正根因在客户端事件处理（见 v48→v49）。过度优化增加代码复杂度，保持简洁性。

### v48 → v49：手持传送客户端事件取消修复——空白等待的真正根因

**问题**：经过大量测试确认，所有服务端优化（零区块加载、EntitySetPosRawMixin、异步预热、视距临时调整）对减少传送后空白等待收效甚微，但手持传送的空白等待时间**显著长于**展示框传送和物品栏传送。说明问题根因不在服务端，而在客户端。

**根因分析**：

三种传送方式的客户端事件处理存在关键差异：

| 传送方式 | 事件/网络包 | 客户端事件取消 | 方块预测 |
|---------|-----------|:---:|:---:|
| 手持传送 | `PlayerInteractEvent.RightClickItem` | ❌ 未取消 | ✅ 进入 `startPrediction` |
| 展示框传送 | `PlayerInteractEvent.EntityInteractSpecific` | ✅ 已取消 | ❌ 不进入 |
| 物品栏传送 | `LivingMapGuiTeleportPacket`（自定义包） | 不涉及事件 | ❌ 不涉及 |

**手持传送的客户端事件流程**：

1. 玩家右键 → `Minecraft.startUseItem()` → `MultiPlayerGameMode.useItem()` → `startPrediction()`
2. `startPrediction()` 调用 `level.getBlockStatePredictionHandler().startPredicting()`，递增预测序列号，设置 `isPredicting = true`
3. 客户端发送 `ServerboundUseItemPacket`（携带序列号）
4. 服务端处理传送 → 在下一个 tick 发送 `ClientboundPlayerPositionPacket`（传送位置）+ `ClientboundChunksAroundBeginPacket` + `ClientboundLevelChunkWithLightPacket`（区块数据）
5. 服务端 `handleUseItem` 调用了 `ackBlockChangesUpTo(sequence)` → 在同一个 tick 发送 `ClientboundBlockChangedAckPacket`（携带序列号）
6. 客户端收到 `ClientboundBlockChangedAckPacket` → `endPredictionsUpTo(sequence)` → 遍历预测记录恢复方块状态

**为什么展示框传送不受影响**：`handleInteract` 不调用 `ackBlockChangesUpTo()`，服务端不发送 `ClientboundBlockChangedAckPacket`，客户端不进入方块预测状态恢复流程。

**为什么物品栏传送不受影响**：`LivingMapGuiTeleportPacket` 通过 `context.enqueueWork()` 在服务端直接执行传送，不经过 `handleUseItem`/`handleInteract` 等包处理流程，完全不走客户端方块预测系统。

**方块预测系统的额外开销**：

1. **序列号同步**：`ServerboundUseItemPacket` 携带序列号，服务端记录后回传 `ClientboundBlockChangedAckPacket`
2. **确认回包**：服务端在传送后的 tick 中发送 `ClientboundBlockChangedAckPacket`，与区块数据包混合发送，可能干扰客户端区块数据接收顺序
3. **客户端状态恢复**：`endPredictionsUpTo(sequence)` 遍历 `serverVerifiedStates` 预测记录，调用 `level.syncBlockState()` 逐个恢复方块状态

虽然手持传送本身不修改方块（预测记录为空），但 `startPrediction`/`endPredictionsUpTo` 的进入和退出流程、`ClientboundBlockChangedAckPacket` 的额外网络往返，仍可能干扰客户端对传送位置和区块数据的正常处理。

**修复**：在 `LivingMapEventHandler.onRightClickItem` 中，**在客户端也取消事件**，与展示框传送 `ItemFrameMapTeleportHandler` 的处理方式一致：

```java
// 修复前：客户端直接 return，事件未取消
if (!(event.getEntity() instanceof ServerPlayer player)) return;
// ... 后续取消事件的代码在客户端不会执行

// 修复后：先检查是否为活地图（客户端/服务端均可执行），再取消事件
ItemStack mapStack = event.getItemStack();
boolean isLivingMap = LivingItemManager.isLivingMap(mapStack);
boolean isLivingEmptyMap = (mapStack.getItem() instanceof EmptyMapItem) && LivingItemManager.isLivingItem(mapStack);
if (!isLivingMap && !isLivingEmptyMap) return;

// 客户端和服务端都取消事件，防止客户端进入方块预测/item use 流程
event.setCanceled(true);
event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));

// 传送逻辑仅在服务端执行
if (!(event.getEntity() instanceof ServerPlayer player)) return;
```

**关键变化**：

1. **活地图检查提前**：在 `ServerPlayer` 判断之前，先通过 `LivingItemManager.isLivingMap()` 判断是否为活地图。此检查在客户端和服务端均可执行（不依赖 `ServerPlayer`）
2. **客户端也取消事件**：`event.setCanceled(true)` + `sidedSuccess(event.getLevel().isClientSide())` 在客户端返回 `SUCCESS`，让 `MultiPlayerGameMode.useItem()` 提前退出
3. **不进入 startPrediction**：事件被取消后，`CommonHooks.onItemRightClick()` 返回 `CONSUME`，`MultiPlayerGameMode.useItem()` 直接返回 `SUCCESS`，不进入 `startPrediction()` 方块预测流程
4. **不发送 ClientboundBlockChangedAckPacket**：客户端 `startPrediction` 未执行 → `ServerboundUseItemPacket` 的序列号为 0 → 服务端 `ackBlockChangesUpTo(0)` 不影响已确认的序列号 → 不发送确认包

**修改文件**：

| 文件 | 改动 |
|------|------|
| `LivingMapEventHandler.java` | `onRightClickItem`：活地图检查从 `ServerPlayer` 判断之后移到之前；在客户端也取消事件；`handleLivingMapCreation` 移除冗余的事件取消代码 |

### v49 → v50：代码清理——移除过度优化

**背景**：v48→v49 定位到客户端事件取消是手持传送空白等待的根因。v46→v48 期间引入的大量服务端优化（零区块加载、EntitySetPosRawMixin、异步预热、视距调整）对问题无实质帮助。

**移除的项目**：

| 移除项 | 说明 |
|--------|------|
| `getSafeYFromNoise` | 噪声计算地表高度，恢复为 `getChunk()` + `getHeight()` |
| `EntitySetPosRawMixin` | 绕过 NeoForge `setPosRaw` 中 `getChunk`，删除 Mixin 文件 |
| `ChunkMapMixin` | 临时降低视距，删除 Mixin 文件 |
| `BYPASSING_CHUNK_LOAD` ThreadLocal | 传送期间的 Mixin 标记 |
| `REDUCED_VIEWS` + `ReducedViewState` | 视距状态管理 |
| `prewarmTargetChunks` | 异步区块预热 |
| `ensureChunkForSubLevel` | 子位面 `getChunk`（`ModSable.teleportSubLevel` 内部处理） |
| `PerfMetrics.recordTeleport` | 传送性能指标统计 |

**修改文件**：

| 文件 | 改动 |
|------|------|
| `TeleportHelper.java` | 移除 3 个方法、2 个字段、1 个 record；`teleportToMapPosition` 简化为 `getChunk` + `getHeight`；移除 10 个 import |
| `EntitySetPosRawMixin.java` | 删除 |
| `ChunkMapMixin.java` | 删除 |
| `PerfMetrics.java` | 移除 5 个传送 Atomic 字段、`recordTeleport`、`printTeleportSection` |
| `living_item.mixins.json` | 移除 `EntitySetPosRawMixin`、`ChunkMapMixin` 条目 |

**⚠️ v51 更正**：v48→v49 的"客户端事件取消是根因"结论**不正确**。后续测试发现，将活地图放在副手或主手时，物品栏传送和展示框传送也都会经历漫长空白等待——与传送方式无关，只与手上是否拿着要传送的地图有关。真正根因见 v50→v51。

---

### v50 → v51：真正的根因——原版 MapItem.update() 同步阻塞

**问题发现**：经过大量测试，最终定位到一个关键现象：

> 将活地图放在副手或主手时，**物品栏传送和展示框传送**也都会经历漫长的空白等待。和传送方式没有关系，只和手上是否拿着**要传送的那张地图**有关。拿其他活地图不影响。

这推翻了之前"客户端事件取消是根因"的结论，指向一个更根本的问题：**手持地图时，原版 Minecraft 做了什么？**

**根因**：原版 `MapItem.inventoryTick()` 每 tick 调用 `MapItem.update()`，后者在 MapItem.java:113 调用 `level.getChunk()`——**同步阻塞等待区块生成至 FULL 状态**。

完整因果链：

```
玩家手持地图
  → 每 tick 触发 MapItem.inventoryTick()
    → 调用 MapItem.update() 更新地图颜色数据
      → update() 遍历地图范围，调用 level.getChunk() 获取每个区块
        → level.getChunk() 同步阻塞，等待区块生成至 FULL 状态
          → 传送到未探索区域后，目标区块全部未加载
            → update() 逐个阻塞加载这些区块
              → 服务端主线程被阻塞，无法向客户端发送区块数据包
                → 客户端长时间空白等待
```

**为什么拿其他地图不卡顿？** 其他地图可能已锁定（`mapitemsaveddata.locked = true`），`inventoryTick()` 中的 `update()` 调用条件 `!mapitemsaveddata.locked` 不满足，跳过更新。

**修复方案**：传送后跳过若干 tick 的 `MapItem.update()` 调用，让区块加载系统先完成玩家周围区块的生成，再恢复地图更新。

**新增文件**：

| 文件 | 说明 |
|------|------|
| `MapUpdateSkipHelper.java` | 基于服务端 tick 计数的冷却追踪，`markTeleported()` 标记传送完成，`shouldSkip()` 判断是否应跳过更新 |
| `MapItemMixin.java` | 注入 `MapItem.inventoryTick()`，传送后 40 tick（2秒）内取消方法执行 |

**修改文件**：

| 文件 | 改动 |
|------|------|
| `TeleportHelper.java` | `executeTeleport()` 中调用 `MapUpdateSkipHelper.markTeleported(player)` |
| `LivingMapEventHandler.java` | 回退 `TickTask` 延迟执行，恢复为直接调用 `MapTeleportExecutor.execute()` |
| `living_item.mixins.json` | 新增 `MapItemMixin` 条目 |

**40 tick 冷却时间的选择**：玩家视距 8 chunk 时，`ChunkMap.updateChunkTracking()` 在传送后添加约 289 个区块的 `PLAYER` ticket。服务端 tick 内处理这些区块生成需要约 2 秒。40 tick = 2 秒足以让玩家周围区块加载完毕，之后恢复 `update()` 时区块已缓存，不会阻塞。

### v51 → v52：地下结构独立图标 + 模组结构覆盖修复

**需求**：给位于地底的结构换一种图标，与地表结构区分。

**图标选型**：原版 `MapDecorationTypes` 共 33 种，已被专属映射占用 10 种。可用于回退的候选中选定 `RED_X`（地下）+ `TARGET_X`（地表）：

| 候选 | 是否采用 | 原因 |
|------|---------|------|
| `RED_X` | ✅ 采用（地下） | `trackCount=false` 不占追踪额度，与 `TARGET_X` 视觉区分明显，已在传送白名单内 |
| `TARGET_X` | ✅ 保留（地表） | 原有回退图标，行为不变 |
| `TARGET_POINT` | ❌ | 语义上易与旧的地图中心标记混淆 |
| `RED_MARKER` / `BLUE_MARKER` | ❌ | `trackCount=true`，大量标记会挤占地图追踪装饰额度 |
| 16 种 `*_BANNER` | ❌ | `MapCoordHelper.isBannerType()` 按 `banner_` 前缀判定，会被误认为旗帜 |
| `PLAYER` / `FRAME` / `PLAYER_OFF_MAP` / `PLAYER_OFF_LIMITS` | ❌ | 原版专用 |

**地下判定**：采用 `Structure.step()` 生成阶段判定，`UNDERGROUND_STRUCTURES` / `STRONGHOLDS` 视为地下。零运行时开销（在 `ensureIconMappingBuilt` 中一次性缓存到 `undergroundStructureSet`），模组结构基本遵守该约定。

> 备选方案是读 `StructureStart.getBoundingBox()` 的实际 Y 与地表高度对比，但 `getAllReferences()` 只返回起始区块坐标，当前扫描的区块不一定是起始区块，还需额外 `getHeight()` 查询，收益不足。

**顺带修复的覆盖漏洞**：旧 `ensureIconMappingBuilt` 通过**遍历标签**收集模组结构，导致**完全没有标签的模组结构被漏掉**（`doScan` 中走 `else continue` 直接跳过，不显示任何图标）。改为遍历 `registry.holders()` 全量后，无标签模组结构也能正常标记。

**排除名单移除**：`EXCLUDED_TAGS`（`eye_of_ender_located`、`dolphin_located`、`on_treasure_maps`、`cats_spawn_in`、`cats_spawn_as_black`）删除，要塞/沉船/海底废墟/埋藏的宝藏现在均会标记。要塞属地下阶段显示 `RED_X`，其余显示 `TARGET_X`。

**图标优先级**：地下/地表判定**只对无专属图标的结构生效**。试炼密室虽是地下结构，但命中 `structureIconMap` 的 `TRIAL_CHAMBERS` 专属图标，不受影响。

**修改文件**：

| 文件 | 改动 |
|------|------|
| `StructureMapDecorator` | 删除 `EXCLUDED_TAGS` 与 `modStructureSet`；新增 `undergroundStructureSet` + `isUndergroundStep()`；`ensureIconMappingBuilt` 改为 registry 全量遍历；`doScan` 按地下/地表选择回退图标，id 前缀改为 `underground_`/`surface_` |

**过时文档清理**：`addCenterMarker()` / `TARGET_POINT` 中心标记在早期版本已从代码中移除（`handleLivingMapCreation` 无此调用），但 §10.4/§10.5/§10.7 仍有残留描述，本次一并清理。

---

### v52 → v53：物品栏活地图图标改用原版羊皮纸底图 + 未探索区域去黑

**需求**：活地图物品栏图标使用原版方形羊皮纸底图；扩展地图与物品栏缩略图的未探索区域不再显示黑色。

#### 底图选型

原计划复用 `minecraft:item/filled_map` 作为底图，逐像素查证后发现它是**斜卷轴菱形**（与 `map.png` 基本一致），方形缩略图叠上去菱形尖角会外露。改用 `textures/map/map_background.png`（64×64 方形羊皮纸，即地图 GUI 背景）。

**关键限制**：`textures/map/` **不在方块图集内**（`atlases/blocks.json` 只拼接 `block/` 和 `item/`），因此**不能**写进 `living_map.json` 的 `layer0`。最终做法是把该贴图按 4×4 块**平均值降采样**生成一份 16×16 到 `living_item:item/living_map`，保留四周深色毛边。

> 副作用：日后原版若修改 `map_background.png`，本地副本不会自动同步。

**顺带修复**：`living_map.png` 原为 16×16 全透明，导致装饰器提前 return 时（如 `mapData == null`，客户端刚进服地图数据未同步）图标完全隐形。现在会稳定显示一张空白羊皮纸。

> 注意 `living_map.png` **只在 GUI 场景生效** —— `GenericContextAwareModel` 非 GUI 时返回 `vanillaModel`，手持/掉落物场景一直用的是原版卷轴图标。

#### 缩略图被底图遮挡（z 深度）

底图变为不透明后，缩略图被物品模型盖住。根因：`GuiGraphics.renderItem()` 把物品模型渲染在 **z=150**，而装饰器原先调用的 `blit` 重载 `blitOffset` 固定为 0。之前底图全透明所以缩略图能透出来，换成不透明羊皮纸后即被遮挡。

**修复**：改用带 `blitOffset` 的公开重载，传 `THUMB_Z = 200`（与原版堆叠数文字的 `translate(0, 0, 200)` 同层，既压过模型的 150，又不会盖到 tooltip）。

```java
guiGraphics.blit(iconTexture.location, xOffset + INSET, yOffset + INSET, THUMB_Z,
    0.0F, 0.0F, THUMB_SIZE, THUMB_SIZE, THUMB_SIZE, THUMB_SIZE);
```

> 该重载的 `uOffset`/`vOffset` 是 `float`，需传 `0.0F` 而非 `0`。

同时移除了初版添加的底图 `blit`：`GuiGraphics.renderItemDecorations()` 中装饰器在**物品模型之后**调用，羊皮纸已由模型层铺好，再 blit 一次纯属重复。

#### 未探索区域显示黑色

**初判有误**：起初认为黑色来自 `AbstractContainerScreenMixin` 的黑色垫底 `fill(..., 0xFF000000)` 透过透明像素露出，以为只改 `fill` 颜色即可。

**真正根因**：`MapColor.NONE.calculateRGBColor()` 直接 `return 0`（**全透明**，非黑色），而 `GuiGraphics.innerBlit()` 使用 `getPositionTexShader` 且**不启用 alpha 混合**，透明像素被直接写成黑色 —— 垫底色根本透不出来。必须在**像素上传的源头**替换。

```java
int abgr = MapColor.getColorFromPackedId(mapData.colors[colorIndex]);
if ((abgr >>> 24) == 0) {
    abgr = UNEXPLORED_ABGR;   // 0xFF96BED6
}
texture.getPixels().setPixelRGBA(x, y, abgr);
```

**字节序说明**：`0xFF96BED6` 字面看像蓝色，实际是对的。`MapColor.calculateRGBColor()` 返回 `0xFF000000 | 蓝<<16 | 绿<<8 | 红`，即 **ABGR** 而非 RGBA（`setPixelRGBA` 方法名有误导性；原版 `MapRenderer.updateTexture()` 同样直接透传，可交叉印证）。解出来正是羊皮纸内芯色 RGB(214,190,150) —— 该值由逐像素统计 `map_background.png` 内芯区得出（唯一纯色），非目测取值。

**未探索判定**：用 `alpha == 0` 而非比较色值。`calculateRGBColor()` 对 `NONE` 直接返回 0，其余所有颜色都强制带 `0xFF` alpha，故 `alpha == 0` 与"未探索"严格等价。

**修改文件**：

| 文件 | 改动 |
|------|------|
| `textures/item/living_map.png` | 从 16×16 全透明改为 `map_background.png` 降采样的方形羊皮纸 |
| `textures/item/living_map_border.png` | 删除（自绘 1px 灰框，已被羊皮纸边替代） |
| `LivingMapIconDecorator` | 缩略图 `DynamicTexture` 16×16 → 14×14，降采样 `scale` 由 `128/16` 改为 `128/14`；新增 `THUMB_Z=200`；未探索像素填充羊皮纸色；删除未使用的 `BORDER` 常量 |
| `ExpandedMapTexture` | 新增 `UNEXPLORED_ABGR` 常量；`uploadTexture()` 替换透明像素 |
| `AbstractContainerScreenMixin` | 垫底色 `0xFF000000` → `living_item$MAP_BACKDROP_COLOR`（羊皮纸色）。纹理现已全不透明会完全盖住它，保留仅为防止纹理未上传那一帧闪黑 |

---

### v53 → v54：全量代码审查修复

一轮系统性审查，覆盖 `living/domain/map/` 与 `client/render/` 全部实现，共修复 12 项。以下按严重程度记录，重点是前三项功能性缺陷。

#### 54.1 扩展地图装饰 z 步进方向错误（装饰数 >100 时图标消失）

**现象**：扩展地图上的图标"像分两层显示"，部分不显示，边缘图标被底图切掉一角。时好时坏。

**根因**：三处 z 叠加后余量不足，且步进方向反了。

| 层 | 代码 | 绝对 z |
|----|------|--------|
| 底图 `blit` | `translate(0,0,300)` | 300 |
| 装饰基准 | `translate(areaX, areaY, 1)` | 301 |
| 单个装饰 | `translate(..., index * -0.01F)` | 301 − index×0.01 |

`RenderType.text` 自带 `LEQUAL_DEPTH_TEST`，底图已把 z=300 写入深度缓冲。于是：

- index 0–99：z ∈ (300, 301]，正常
- index 100：z = 300.00，与底图同深度，z-fighting
- index >100：z < 300，**被深度测试剔除**

`MapItemSavedData.TRACKED_DECORATION_LIMIT = 256`，装饰数超过 100 就开始丢图标。探索进度决定装饰数量，这正是"时好时坏"的来源。

**易误判点**：GUI 坐标系中 **z 越大越靠前**（物品 z=150、堆叠数 z=200、tooltip z=400）。`MapRenderer` 用 `-0.001F` 是因为它在 `translate(0,0,-0.01F)` 后的**倒转坐标系**里工作，那里负值才是朝观察者。直接照搬符号到 GUI 坐标系必然反向。

**修复**：改为正向递增，并把基准余量从 1 提到 2。

```java
private static final int living_item$MAP_BASE_Z = 300;
private static final int living_item$DECORATION_Z_OFFSET = 2;
private static final float living_item$DECORATION_Z_STEP = 0.001F;

// 装饰基准：整体抬到底图之上，预留余量
guiGraphics.pose().translate(areaX, areaY, living_item$DECORATION_Z_OFFSET);
// 单个装饰：正向递增，256 个仅占 0.256，稳定落在 (302, 302.256]
guiGraphics.pose().translate(decoX, decoY, (float) index * living_item$DECORATION_Z_STEP);
```

同时 `LivingMapTargetRenderer.renderMarkerGui` 原用 `fill` 的 5 参重载（z 固定 0），绝对 z = 300 与底图同深度。改为传入 `MARKER_Z = 4`，压在装饰之上。

#### 54.2 静态图标缓存跨存档不重置

`StructureMapDecorator` 的三个静态字段一次构建后永不重建：

```java
private static Map<Holder<Structure>, Holder<MapDecorationType>> structureIconMap = null;
private static Set<Holder<Structure>> undergroundStructureSet = null;
private static final Map<Integer, Set<Long>> SCANNED_CHUNKS = new HashMap<>();
```

**两重危害**：

1. **图标查找静默失效**。`Holder.Reference.equals` 用 `getKey() ==` 引用相等，而 `ResourceKey.VALUES` 是 weakValues 缓存。退出存档后旧 `ResourceKey` 若被 GC，重进存档时会 intern 出新对象 → 全部 `containsKey` miss → 所有结构退化为 `TARGET_X`，且 id 前缀一律错标 `surface_`。若未被 GC 则看似正常，故此 bug 表现随机。
2. **内存泄漏**。`Holder` 强引用整个旧 `Registry`，阻止其回收。`SCANNED_CHUNKS` 的 key 是 vanilla 单调递增且永不复用的 `MapId.id()`，scale=4 时单张地图可攒 16384 个 boxed `Long`，全项目此前无任何清理入口。

**修复**：新增 `reset()`，由 `LivingMapEventHandler` 监听 `ServerStoppedEvent` 触发。

顺带修正了 `ensureIconMappingBuilt` 末尾的赋值顺序 —— `structureIconMap != null` 是构建完成的判定条件，必须**最后**赋值，否则存在 `structureIconMap` 已就绪而 `undergroundStructureSet` 仍为 null 的窗口。

#### 54.3 未探索传送的珍珠扣费 TOCTOU

`consumeFromInventory` 原为 `void`，背包不足时走完两个循环直接结束，已 `shrink` 的部分不回滚，调用方无从知晓。

问题在于检查与扣款之间隔了两个可被外部干预的操作：

```
countInInventory >= 16  ←── MapTeleportExecutor 的前置检查
      ↓
changeDimension          ←── 跨维度
      ↓
hurt(fall, 5.0)          ←── 其他 mod 可监听此事件改背包；玩家可能死亡掉落
      ↓
consumeFromInventory(16) ←── 此时背包可能已不足 16
```

**修复**：改为返回实际消耗数，`TeleportHelper.consumePearl` 校验并告警。

```java
int consumed = LivingEnderPearlFunction.consumeFromInventory(player, cost);
if (consumed < cost) {
    ModLog.TELEPORT.warn("Unexplored teleport underpaid: player={} expected={} consumed={}",
        player.getGameProfile().getName(), cost, consumed);
}
```

选择告警而非回滚：此时玩家已完成传送，回滚珍珠等于免费传送，反而更糟。留日志便于事后追查。

#### 54.4 双端准心公式合并为单一真源

`getTargetFromYawPitch`（服务端，决定落点）与 `calcClientTarget`（客户端，决定准心显示）原为两份独立实现，方向向量、origin 选择、`maxDist`、distance 钳制、像素换算共 8 段逐条对应。任一侧改动漏改另一侧就会出现"准心指向 A、传送到 B"。

**修复**：提取私有 `calcTarget(player, scale, centerX, centerZ, sameDimension)`，两个公开方法都委派给它。差异只剩中心数据来源（服务端读 `mapData`，客户端读同步来的元数据）与返回类型。

注意服务端版原先调用 `isPlayerOnMap(mapData, player)`（接收 `ServerPlayer`），合并后改用内联的边界判断以兼容客户端 `Player`。两者计算完全一致。

#### 54.5 其余修复

| 项 | 文件 | 改动 |
|----|------|------|
| 元数据包每秒冗余重发 | `LivingMapEventHandler` | `MapItemSavedData` 的 `centerX`/`centerZ`/`dimension`/`scale` 全为 `final`，同一 mapId 内容恒定，原先每秒发一次 100% 冗余。改为按 UUID 缓存上次发送的包，仅内容变化（换图、跨维度）时发送；玩家离线与服务器停止时清理缓存 |
| 同构方法重复 | `MapCoordHelper` | `isTeleportableDecorationHit` 改为 `findTargetPointHit(...) != null`。原实现逐行复制前者，其中的 `closestDist` 追踪对布尔结果毫无影响，是纯冗余状态 |
| 死代码 | `MapCoordHelper` / `LivingMapClientCache` | 删除零调用的 `mapPixelToWorld`、`remove`；`findBannerHit` 四参重载降为 private |
| `clear()` 接入 | `LivingItemInputHandler` | `LivingMapClientCache.clear()` 原本零调用。接入 `ClientPlayerNetworkEvent.LoggingOut`，避免切换存档/服务器后残留旧 mapId 的中心坐标 |
| 重复分支 | `MapTeleportExecutor` | 创造模式与珍珠≥16 两分支实参字符级完全一致（消耗差异已由 `consumePearl` 内的 `isCreative` 短路处理），合并为 `player.isCreative() \|\| countInInventory(...) >= COST`。短路顺序保证创造模式不做多余的背包遍历 |
| 颜色逻辑重复 | `LivingMapTargetRenderer` | `renderMarker` 与 `renderMarkerGui` 的三色 if/else 完全同构，提取 `pickColor(explored, decoHit)` |
| 全限定名 | `MapCoordHelper` | `java.util.Set`、`java.util.function.Predicate`、`Player` 共 5 处改为 import |
| 不可达判空 | `ItemInHandRendererMixin` | `calcClientTarget` 永不返回 null，删除 `if (target == null) return;` |
| 距离比较开方 | `MapCoordHelper` | `Math.sqrt` 改为平方比较，新增 `HIT_RADIUS_SQ = 5.0 * 5.0`。两处命中判定（图标、旗帜）同步改造。注意 `closestDist` 也须一并改为平方值，否则最近判定失效 |

#### 54.6 审查中排除的两个误报

| 疑点 | 排除理由 |
|------|----------|
| `MapUpdateSkipHelper.cooldowns` 玩家离线不清理 | key 为玩家 UUID，数量有界；`shouldSkip` 命中过期时自动 `remove`，存在自愈路径。非泄漏 |
| 扩展地图渲染"分层"是渲染顺序问题 | 实为 54.1 的深度测试剔除。与绘制顺序无关，改顺序无效 |

### v54 → v55：重进存档后容器内活地图渲染消失

**问题**：退出存档重进后，箱子等容器里展开的活地图渲染消失，必须把地图放进玩家背包才显示。

**根因**：原版地图同步链 `ServerPlayer.doTick()` 只遍历**玩家背包**的 `isComplex()` 物品并调 `MapItemSavedData.getUpdatePacket()`。容器里的地图永远不注册 HoldingPlayer，客户端 `ClientLevel.mapData` 为空 → `AbstractContainerScreenMixin` 渲染入口 `MapItem.getSavedData()` 返回 null 直接跳过。

**修复**：`LivingMapEventHandler.onContainerOpen` 监听 `PlayerContainerEvent.Open`（服务端 `openMenu` 时 post），收集菜单槽位中的活地图（mapId 去重），构造**全量** `ClientboundMapItemDataPacket`（完整 128×128 colors patch + 全部装饰）直接发送。客户端 `handleMapItemData` 自动 `createForClient + overrideMapData` 建立数据，打开容器 1-2 帧内出现渲染，无需任何客户端改动。

**要点**：
- 服务端 `MapItemSavedData` 统一存 overworld `DataStorage`（任意维度 `getMapData` 均可取），跨维度玩家无影响
- 玩家背包中的地图仍由原版 doTick 同步，无需处理
- 不能用 `tickCarriedBy` 注册 HoldingPlayer 的原因：doTick 只遍历玩家背包，注册了也没人调 getUpdatePacket，必须直发全量包

### v55 → v56：绳索连接的航空学载具传送拉爆物理

**问题**：航空学通过绳索连接的结构（气球+吊篮等）传送后绳索弹飞、结构解体或物理卡死。

**根因**：`SableIntegration.teleportSubLevel` 只传送玩家所在的一个 SubLevel 刚体。绳索是独立 `RopePhysicsObject`，两端 attachment 分别绑在两个 SubLevel 上；只 teleport 一端，Jolt 约束下一帧被拉出巨大冲量。

**修复**：传送前 `ModSable.hasSoftConnection` 检测软连接，命中即拒绝传送并提示（不消耗珍珠、不进冷却）。判据与已知局限详见 §11.2.3。实机验证通过。

**修改文件**：`SableIntegration`（hasSoftConnection + 诊断日志）、`ModSable`（容错包装）、`TeleportHelper`（拦截 + `sendSoftConnectionMessage`）、语言文件（`soft_connection` 中英文）。

### v56 → v57：高视距频繁传送卡死（区块生成风暴）

**问题**：暮色森林中手持活地图频繁传送（4 次/13 秒）到未探索区域后，服务端无响应。spark 报告显示 `Timed out waiting for world statistics`，客户端正常。

**根因**：服务端视距为 32（`Changing view distance to 32, from 10`），每次传送到未探索区域需生成 **(32×2+1)² = 4225 个区块**。3 次连续未探索传送叠加，区块生成量远超服务端处理能力，主线程被区块生成任务阻塞，无法向客户端发送区块数据包，导致客户端空白等待 → 服务端完全无响应。

**为何 v50→v51 的 `MapUpdateSkipHelper` 不能解决**：`MapUpdateSkipHelper` 只跳过 `MapItem.update()` 的区块加载，而区块生成风暴发生在**区块加载之前**的 `ChunkMap.scheduleChunkGeneration()` 阶段。视距 32 下 4225 个区块的生成任务远超 40 tick 冷却窗口能覆盖的范围。

**确切结论**：**非 living_item 自身 bug，是视距过高导致的原版区块生成过载**。living_item 的 `processLevelContainers` 处理所有容器（含暮色森林自然生成的）平均耗时 <10ms，无性能警告。

**验证**：将视距从 32 调低后，同样频繁传送不再卡死。

**后续建议**：可考虑在传送时临时降低服务端视距（类似早期 v48 试验的 `ChunkMapMixin` 方案），但 v50 已回退此优化。当前推荐方案是用户自行控制视距设置。

### v57 → v58：精妙背包界面里扩展地图完全不渲染（渲染挂点）

**问题**：真机——把「已展开活地图 + 3 张空活地图」摆成 2×2 放进精妙背包，扩展显示**一点不画**；
同一套摆法在原版箱子 / 玩家物品栏里正常。

**根因**：`AbstractContainerScreenMixin` 把展开地图渲染注入在 `AbstractContainerScreen.render` 的 TAIL。
精妙核心的 `StorageScreenBase.render` 把 `super.render` **抄了一份**（`renderSuper`）而**从不调用父实现**
⇒ 父类里的注入字节码永远不执行 ⇒ 那类界面里所有 `render @TAIL` 的叠加层都是死的。
**与 2026-10-19 活流体那次同一个根因**（当时只修了流体，见 `living-fluid-tech.md` §7 的⚠️）：
那时就写下「形似的问题不止流体」，这次连坐的是**展开地图 / 方向配置 HUD / 种植提示 / 生长槽大图**四项。

**修复**：四项统一迁到 `ContainerScreenEvent.Render.Foreground`（原版会发，照抄型界面那段也发）——
`LivingContainerOverlay` 做入口，`LivingMapOverlay` / `LivingFarmlandOverlay` 做具体绘制；
地图组布局抽到 `LivingMapGroups`，让「渲染」与「命中判定」（`mouseClicked` 右键传送、`renderTooltip` 抑制）
读同一份缓存，避免「看得见的地方点不中」。
⚠️ 该事件在**已按 `(leftPos, topPos)` 平移**的位姿里触发 ⇒ 入口处 `pose.setIdentity()`，
之后一律用 `getGuiLeft()/getGuiTop() + slot.x/y`（`leftPos` 是 protected，外部类只能走 getter）。

**行为差异（已知并接受）**：叠加层现在绘制于「光标携带物」之前（原先是之后）⇒ 拖着物品时
图标压在扩展地图上，而不是被地图盖住 —— 更符合直觉，且 tooltip 顺序未变。

**修改文件**：`LivingContainerOverlay`（新）、`LivingMapOverlay`（新）、`LivingMapGroups`（新）、
`LivingContainerOverlaySubscriber`（新）、`LivingFarmlandOverlay`（新）、`AbstractContainerScreenMixin`（瘦身成纯交互）。

### v58 → v59：藏宝图活化后出现两枚红叉（结构标记落点口径）

**问题**：真机——把原版藏宝图（埋藏宝藏的 `filled_map`）活化成活地图后，宝箱位置出现**两枚红叉**，
两枚指示的落点不一致，难以传送到宝箱正上方。

**根因**：结构标记曾按「起始区块中心」`(minX+8, minZ+8)` 打点；原版藏宝图的目标装饰走
`StructurePlacement#getLocatePos`（区块角 + `locate_offset`），而 `buried_treasures` 配的是
`[9, 0, 9]` —— 箱子就在区块 (9,9)。⇒ 两枚红叉的世界坐标差 1 格（zoom 1 图上差半像素，红叉笔画细，
表现为重影）；组件条目没命中而退到像素反推时，落点还会各自偏 1 格（偏向随宝箱在地图中心东/西侧翻转）。

**修复**：`doScan` 改用 `getPlacementsForStructure` 里命中 `isStructureChunk` 的 placement 的
`getLocatePos`（无 placement 命中时回退区块中心）；物品 `MAP_DECORATIONS` 同处条目（同图标 + 同像素 ±0.5）
优先 —— 按原版口径补写条目并清掉旧扫描写下的同 id 错位标记，原版藏宝图 / 探险图上不再叠第二枚图标。

**行为变化（已知并接受）**：模组自建图里**非宝藏结构**的图标也从「区块中心」移到「原版 locate 位」
（多数是区块角，最多偏 8 格；zoom 1 图上 4 像素）。这是向原版口径对齐 —— 原版探险图一直按 locate 位画。

**修改文件**：`StructureMapDecorator`（落点改 locate + 条目优先）、`StructureMapDecoratorComponentEntryTest`（新）。

**验证**：`gradlew test --tests '*StructureMapDecoratorComponentEntryTest' --tests '*MapCoordHelper*'` 全绿
（条目同处 / 半像素容差 / 差 8 格不命中 / 图标类型不同不命中 / 无条目五例）；实机验证通过
（藏宝图活化后只剩一枚红叉、压在宝箱上，传送落在宝箱上方）。

