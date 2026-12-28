<!-- markdownlint-disable -->

# 活物品扩展点契约（API Contract）

> **定位**：这里写已生效的扩展约束与已知限制。对外边界见 §1.2，不能从 Java 可见性推断。
> 独立附属试验与尚未承诺的接口见 [开放计划](../buffer/open-plan.md)。

---

## 目录

- [1. 已生效的契约](#1-已生效的契约)
  - [1.1 DataComponent 归属 —— `getOwnedComponentTypes()`](#11-datacomponent-归属--getownedcomponenttypes)
  - [1.2 现有注册式扩展点（现状盘点）](#12-现有注册式扩展点现状盘点)
  - [1.3 tick 顺序契约（2026-11-06 校正作用域）](#13-tick-顺序契约2026-11-06-校正作用域)
  - [1.4 容器级数据与单拍数据](#14-容器级数据与单拍数据)
  - [1.5 活化时机自声明 —— `onActivated()` / `onDeactivated()`](#15-活化时机自声明--onactivated--ondeactivated)
  - [1.6 构建依赖契约（2026-10-08 生效）](#16-构建依赖契约2026-10-08-生效)
  - [1.7 槽位数量操作原语（2026-11-05 生效）](#17-槽位数量操作原语2026-11-05-生效)
  - [1.8 槽位物品组件提交（2026-11-06 生效）](#18-槽位物品组件提交2026-11-06-生效)
  - [1.9 双槽关系操作 swap（2026-11-12 生效）](#19-双槽关系操作-swap2026-11-12-生效)
- [2. 验证入口](#2-验证入口)

---

## 1. 已生效的契约

### 1.1 DataComponent 归属 —— `getOwnedComponentTypes()`

**机制**：每个 `LivingItemFunction` 自声明它挂到物品上的 DataComponent；
`LivingItemManager.clearLivingData` 遍历全部已注册功能统一清除，`IS_LIVING` 由框架单独清。

```java
// LivingItemFunction.java —— 默认空实现，有自带数据的功能覆盖它
default Set<DataComponentType<?>> getOwnedComponentTypes() { return Set.of(); }
```

**约束**：新增组件不应再要求第三方修改本体的清除清单。声明归属只覆盖本功能拥有的数据，不包含被联动物品本身的组件。

#### 不变量（违反即 bug）

| # | 断言 | 违反后果 |
|---|---|---|
| **I-C1** | 每个 DataComponent **必须**被恰好一个 `LivingItemFunction` 声明归属（`IS_LIVING` 除外） | 漏列 ⇒ 取消活化后组件残留，成为**孤儿数据**：组件还在、无人认领，再次活化时读到脏旧值 |
| **I-C2** | 同一组件**不得**被两个以上的功能声明 | 清理语义互相踩；语义归属不明 |
| **I-C3** | 任何功能**不得**声明 `IS_LIVING` | `IS_LIVING` 属框架本身，不是某个功能的数据 |

#### 守卫

`ComponentOwnershipTest` 检查夹具内的归属、重复声明与框架标记。**夹具显式列出功能与反射扫描的组件持有类**，不等于覆盖生产注册全集或外部附属。新增功能 / 持有类时核对夹具范围；附属自行验证自己的组件。

#### 与相邻概念的区别

| 方法 | 语义 | 用途 |
|---|---|---|
| `getOwnedComponentTypes()` | 「这是我的」 | 取消活化时随之增删 |
| `getIgnoredComponentTypes()` | 「比较时别看我」 | 可堆叠性判定 |

二者**正交**，同一组件可同时出现在两边（如 `LIVING_FURNACE_BURNING`）。

---

### 1.2 现有注册式扩展点（现状盘点）

#### 包级边界口径（2026-09-28 定）：默认内部，例外对外

**对外包只有 5 个**：`living/api`、`living/container`、`living/transfer`、`living/model`、
`living/interaction`（各带 package-info 契约）；**仅指这些精确包名，不自动包含子包**。
`living/transfer/internal` 等其余包默认内部，第三方不得依赖；内部类的 Java `public`
可见性仅供本模组跨包调用，不构成对外承诺。**新类要进对外包才是需要拍板的决策**
（写 javadoc、按契约审查）。

> 为什么不逐类标 `@ApiStatus.Internal`：曾批量标注 211 个内部类型后撤销 ——
> 包结构已画线，逐类标注是同一信息的第二份清单（必然漂移）。先例支持：
> Create（2539 文件仅 11 处标注）、AnvilCraft（2539 文件仅 4 处）均靠包结构
> 表达边界。`doc_check` 第 9 项只检查方法引用存在性，不校验公开包边界；包说明与本节仍须人工对照。

下表盘点现有注册入口；Java `public` 不等于对外 API，第三方使用范围以上述包级边界为准：

| 扩展点 | 位置 | 状态 |
|---|---|---|
| `LivingItemManager.registerFunction` | `LivingItemManager.java` | ✅ 可用 |
| **框架数据组件注册** `LivingComponents.*` | `components/LivingComponents.java` | 内部注册站，不是第三方扩展入口；领域组件由各领域的 `XxxComponents` 注册 |
| `InteractionRegistry.register` / `registerHandler` | `interaction/InteractionRegistry.java` | 可用；Java 注册动作与 JSON 规则重载的边界见 [GUI交互 §5](gui-interaction-system.md#5-新增交互) |
| `ContainerSnapshot.registerProvider` | 各域 `*Registration` | ✅ 注册驱动，已解除 container 包对 domain 类的依赖 |
| 可选接口 `HasDirection` / `HasContainerData` | `living/api/` | 可选；方向配置现有链路只选第一个方向功能，不能独立配置同物品的第二个方向功能 |
| 可选接口 `RouteRegistrar`（标记） | `living/api/` | ✅（2026-11-01）实现者的槽位可作跨容器路由注册方（当前活漏斗）；路由表按能力自查注册方是否离场，不 import 注册方域 |
| `TransferTargetPolicies.register` | `living/transfer/` | ✅（2026-11-01）传输目标接管策略：目标槽在 canPlaceItem 模拟之后、Accessor 级分发的「改目的地」语义（形状对齐 `SlotInteractions`；两者分发阶段不可互换） |
| `MechanicalReceivers.register` | `living/transfer/` | ✅（2026-11-03）机械施压接收端：共享层提供原始本体源 + 实际交付量 q，领域只认中立请求；首个 matches 独占（返回0也不回落）。当前实现者：活漏斗；common setup 注册，按类去重 |
| `SlotInteractions.register` | `SlotInteractions.java` | ✅（2026-12-25）槽位交互扩展点：`SlotInteraction#priority()` 升序稳定排序（默认 0，同优先级保持注册顺序）；未命中 / 不生效返回 false，由调用方回落通用传输。当前 2 处领域注册（活耕地 / 活树苗）；守卫 `SlotInteractionOrderTest` |
| `LivingIconRegistry.register` | `LivingIconRegistry.java` | ⚠️ public，但内置调用时机在 mod 构造函数，无时序契约 |
| `ContainerHandoff.registerMover` | `living/container/ContainerHandoff.java` | ✅ 容器级数据跨形态搬运方向注册（`Mover` 两方向都要实现；内置水 / 门 / 电领域注册） |
| `ItemFormContainers.register` | `living/container/ItemFormContainers.java` | ✅ 物品形态容器来源注册（第三方背包物品接入；内置 `SophisticatedBackpackSource`） |
| 可选钩子 `onActivated` / `onDeactivated` | `living/api/LivingItemFunction.java` | ✅ default 空实现，契约见 §1.5（2026-10-04）—— ⚠️ 与其它钩子不同，它**有守卫测试**（`ActivationHookTest`） |

#### GUI 动作访问边界

`InteractionRegistry.registerHandler(actionId, handler)` 默认声明物品状态动作，只接受非空活物品；容器状态/使用动作须注册带语义与只读范围的 `InteractionAction`。规则JSON只匹配对象，不授予权限；`MenuActionAccess` 的来源接口先认领当前菜单，认领后的拒绝/未知/异常不得回落。提取/插入结果不证明状态动作授权，拒绝不改光标、不执行容器后置维护。完整契约只在 [GUI交互 §1.1](gui-interaction-system.md#11-身份访问能力与玩法条件)。

#### Function ID 唯一性（2026-11-11）

`LivingItemManager.registerFunction` 按 `getFunctionId()` 的字符串值拒绝重复（包括同一实例二次注册），在日志、追加、缓存失效和自维持回调之前抛 `IllegalStateException`，报告 ID 与双方实现类。相同类的不同 ID 可注册；不静默去重、不替换已注册功能。Function ID 暂不迁移为 ResourceLocation。

合法注册仍按既有逻辑使适用缓存失效并重建自维持视图；没有新增注册冻结或注册回调的通用事务保证。守卫为 `LivingItemRegistrationTest`。测试隔离见 [unit-testing.md](../guides/unit-testing.md)「Function 注册夹具隔离」；测试接缝为包内方法，不增加对外 reset/unregister 能力。

#### ⚠️ 已知缺口：注册时序是隐式的

`getApplicableFunctions` 以 `Item` 缓存匹配列表。`canApply` 对同类型活物品须稳定；逐栈组件、数量和宿主条件在执行时判。`hasAnyFunctionFor` 的副本探针不填此缓存。

下表是内置调用时机，**不是外部并发注册保证**。`registerFunction` 追加到共享列表，没有为多个模组并行写入提供同步，晚于排序的追加也不会自动重排。

| 扩展点 | 实际时机 |
|---|---|
| `registerFunction` | `FMLCommonSetupEvent` |
| `MechanicalReceivers.register` | `FMLCommonSetupEvent`（各领域 `*Registration.register`；按实现类去重） |
| `SlotInteractions.register` | `FMLCommonSetupEvent`（领域 `*Registration`） |
| `LivingIconRegistry.registerAll` | **mod 构造函数** |

⇒ 第三方若想给自己的活物品配图标，必须在 `LivingIconRegistry.onRegisterAdditionalModels`
消费 SPECS **之前**注册；这个窗口今天只能靠读源码推出（open-plan.md §4 A3 待补）。

---

### 1.3 tick 顺序契约（2026-11-06 校正作用域）

⭐ **两条顺序互相独立，不得互相推断**：

| 顺序 | 决定者 | 作用域 |
|---|---|---|
| **功能 `tick()` 执行序** | 容器槽位扫描序 —— 功能按「**在扫描中首次出现的槽位**」先后执行；同一槽位挂多个功能时，才按 `getTickPriority()` 非降序 | 扫描分组 → `runFunctionTicks` |
| **容器级数据执行序** | `HasContainerData#getPriority()`（0 流体 → 1 水车 → 2 红石 → 3 电力 → 4 传送门） | `runContainerDataTicks` |

**规则（已生效）**：`LivingItem#commonSetup` 在所有域注册完毕后调用
`LivingItemManager.sortFunctionsByPriority()` —— 按 `LivingItemFunction#getTickPriority()`
**稳定排序**（数值小的在前，相同优先级保持注册顺序）。`getAllFunctions()` 与
`getApplicableFunctions` 按此顺序返回功能列表。

⚠️ **本排序不决定功能 `tick()` 的跨槽执行序**：扫描按槽位升序、逐槽把命中的功能插入分组表，
所以一个功能即使在列表里排最后，只要它在第 0 槽出现，就先于「只在第 5 槽出现、但列表靠前」的功能执行。
⇒ **新增功能时，不得靠调整 `getTickPriority()` 改变它相对其它功能的执行时机**（跨槽无效）。

| 事实 | 说明 |
|---|---|
| 默认优先级全为 0 | **全库 0 个功能覆写**（由 `TickOrderTest` 断言）⇒ `getTickPriority()` 今天不产生可观察效果，只是未来声明点 |
| **只排序、不冻结注册** | 曾计划同时冻结（此后注册抛异常），实测发现会打断测试中注册 mock 功能的既有模式，而「防 tick 期间注册」防的是一个并不存在的问题 ⇒ 放弃。不冻结 ≠ 支持并发或运行中热插拔 |
| 为什么必须显式 | 注册下放各领域后，**列表顺序**变成「主类调用次序 × 各文件内部排列」，没有任何一处能读出完整顺序 —— 本方法把它变成**可声明、可 grep、可断言**的 |

> 历史：2026-09-28 版写成「按 `getAllFunctions()` 的列表顺序分组调用 `tick()`」，
> 与扫描期分组的实际结构不符（[TODO §物品传输 3](../TODO.md) 2026-11-03 记录）。
> **取舍**：保留扫描遭遇序，不把功能列表排序和有物理因果的容器数据顺序合并。

#### 1.3.1 同拍位移：旧扫描失效，不提供公平调度

容器先扫描槽位再按功能分组；任一功能通过容器移动原语成功搬动物品后，源槽与目标槽都会登记到本拍
`TickContext.movedSlots`。后续功能执行前，框架丢弃原槽已登记移动的扫描条目，且不会把目标位置临时补成
一条新扫描结果。这个集合只在本次容器 tick 内有效。

**契约边界**：

1. `movedSlots`是**过期扫描 / 槽位运行时失效标记**，不是槽位锁、所有权或禁止二次移动的预留表；
   后续功能仍可读取当前真实布局并再次机械搬运同一物品。
2. 被更早功能搬走的活物品，本拍不再按旧槽执行自己的功能；成功搬运后又撤销的槽也保守保持失效，
   不能因最终布局复原就复用中途已经过期的扫描对象。
3. 本机制只保证安全，**不保证功能间公平、轮换或最终获得执行机会**。执行序由§1.3的首次出现槽位决定；
   更早功能若持续搬动同一活物品，可以长期压制其后执行的自主功能。这不是数据冲突，也不积攒补偿 tick。
4. 新移动机制必须走会调用`onSlotsMoved`的容器原语；不得为让某功能“仍能行动”而绕开失效标记，
   否则可能让旧条目操作空槽、替代品或错误的槽位运行时。

活粘性活塞高频推拉活魂符是该契约的已接受玩法结果，具体口径见
[living-maid-tech.md §1.1](../tech/living-maid-tech.md#11-被动位移与机械压制)。

### 1.4 容器级数据与单拍数据

按 `ContainerDataKey<T>` 区分寿命，不为新玩法给 `TickContext` 增加领域专属字段。

| 意图 | 入口 | 边界 |
|---|---|---|
| 读取已有值 | `tick.data(key)` | 跨拍键委托 `ctx.peekContainerData(key)`，单拍键只读当前 tick 的 store；处理缺值。 |
| 允许创建 | `tick.getOrCreateData(key)` | 跨拍键交给 `ctx.getOrCreateContainerData(key)`，单拍键按工厂创建。 |
| 直接放入单拍值 | `tick.put(key, value)` | 只写单拍 store，不能用来更新跨拍值。 |

跨拍保留不等于写入存档。宿主、落盘与清理按 [容器数据生命周期](../reference/container-data-lifecycle.md) 核对。单件物品随身状态不放在此处。

### 1.5 活化时机自声明 —— `onActivated()` / `onDeactivated()`

**机制**：每个 `LivingItemFunction` 自声明「这件物品被活化 / 被取消活化的那一刻要挂什么」；
`LivingItemActivation.apply` 切换 `IS_LIVING` 后（或清除前）向
**认领该物品的功能**（`getApplicableFunctions`）派发。

```java
// LivingItemFunction.java —— 两个默认空实现
default void onActivated(ItemStack stack, Level level, @Nullable Player player, Via via) {}
default boolean onDeactivated(ItemStack stack, Level level, @Nullable Player player, Via via) { return true; }
```

**为何如此**（一句话）：与 §1.1 **同构**——组件归属自声明 + 活化时机自声明，
是同一件事的两半。收编前这五段是 `LivingTagPacket` 里的内联类型判断
（活箱子掉物 / 活末影箱绑定与解绑 / 活工具写主人），新增功能必须去改网络包。

**唯一入口**：`LivingItemActivation.apply(stack, level, player, via, activate)`
—— 活按钮、活耕地、活地图三个入口都走它。⚠️ 判定（`evaluate`）**故意不在**其中，
理由见 `LivingItemActivation` 类 javadoc（INTERNAL 途径按设计不受规则约束）。

#### 不变量（违反即 bug）

| # | 断言 | 违反后果 |
|---|---|---|
| **I-H1** | 派发时物品**必定处于「活」状态** ⇒ 活化必须「先写标记后派发」，取消必须「先派发后清标记」 | 判据（`canApply` 系列）都含 `isLivingItem` ⇒ 功能认不出物品（是否要在此基础上做别的，取决于功能自己） |
| **I-H2** | 派发目标是**认领该物品的功能**（`getApplicableFunctions`），**不得**用 `hasAnyFunctionFor` 的 copy 探针 | 探针只回答是否存在匹配，不提供派发列表，也不填适用缓存 |
| **I-H3** | `onDeactivated` 返回 `false`（否决）时**不得已产生副作用** | 按序调用，遇否决即中止；不得靠框架回滚本次回调的副作用 |
| **I-H4** | `player` **可为 null**；覆盖钩子时若依赖玩家数据，必须显式定义缺席时的行为 | 无定义 ⇒ 将来出现「无玩家」调用路径时 NPE 或静默错绑 |

#### 上游承诺什么 / 不承诺什么 ⭐ 分层的关键

上游只提供**开关**，具体动作全部下游自决。框架的承诺**仅两条**：

| 承诺 | 内容 |
|---|---|
| **零改动** | `onDeactivated` 返回 `false` ⇒ 框架**不清任何数据、不改 `IS_LIVING`**，并如实返回「状态未被切换」 |
| **原样送达** | `stack` / `level` / `player` / `via` 原样送达，不做任何包装或加工 |

> **多功能限制**：「零改动」指框架不继续清理。当前 `apply` 逐个调用，不能撤销先前已同意的功能所做的掉物或清空。多功能整体无副作用是[待验证目标](../buffer/open-plan.md)，不能当作现有事务保证。

框架**不承诺**（下游自负）：

- ❌ 不承诺「否决时数据本来是否安全」——那是具体功能的数据语义，框架无从判断
- ❌ 不承诺玩家缺席时各功能该做什么——**逐功能的降级行为属下游**，写在该功能自己的 javadoc 里
- ❌ 不替下游准备玩家数据（不造上下文对象、不做补全）

> ⚠️ 因此「拒绝」与 `evaluate` 的**策略拒绝**（配置者写的黑白名单）是两件不同的东西：
> 后者是**配置意图**，前者是**下游自决**。否决走**返回值**，不占用 `Result` 枚举。

> ⚠️ 玩家为 null 的入口**今天不存在**（三个入口都持有 `player`）；
> 该约定是为**批量转化**预留的（`docs/TODO.md` 的未来活物品）。
> 上下文对象（能力袋）**刻意不做** —— 那是无终点的框架机制，触发条件见
> `activation-hook-refactoring-plan.md` §3.5。

#### 守卫

`src/test/java/com/qiqi/li/living/api/ActivationHookTest.java`（7 项）覆盖 I-H1~I-H4
（用 mock 功能验派发契约 + 下游真功能的现成行为）。

> ⭐ **为什么必须有守卫**：新写法「忘了覆盖钩子」是**静默失败** ——
> 该挂的东西没挂上，系统不报错。与 §1.1 的「忘了声明」同病。

#### 可测性边界

依赖真实玩家（`ServerPlayer`）的下游分支无法在单测里构造 ⇒ 只由游戏内验证覆盖。

---

### 1.6 构建依赖契约（2026-10-08 生效）

**第三方模组 jar 一律不进版本控制**——要么 Maven 坐标，要么运行时条件化；`libs/` 保持
gitignore（第三方**源码**树 `libs/src/` 同样不入库，仅本机阅读用）。gradle wrapper 自身的
jar 不在此限。引入例外只有一个前提：许可证允许再分发且体积可接受。
复算：`git ls-files 'libs/*.jar'` → 0；`-Plivingitem.devModsDir=nonexistent_dir_ci_sim`
本地复现「干净克隆」+ `--no-build-cache --rerun-tasks` 强制全量重编。

### 1.7 槽位数量操作原语（2026-11-05 生效）

`ContainerContext`（第三方 tick() 拿到的公开上下文）提供四个数量操作原语，
**数量增减必须走原语**，不得用裸 `setItem` 拼「先写目标、再无条件扣源」
（`setItem` 是覆盖语义，写失败无法表达——守恒不变量 `I-C12` 的根因）。
棘轮门禁 `tools/check_stack_ops.py` 把 domain/function 的存量裸写冻结为只减不增。
另有**双槽关系操作 `swap`**（整栈互换、不改数量），不是数量原语，见 §1.9。

| 原语 | 签名 | 语义 / 契约 |
|---|---|---|
| `move` | `MoveResult move(from, to, amount[, MovePolicy])` | 槽→槽按数量搬运，**允许部分交付**（`Success.moved ≤ amount`）与同类合并；四态结果复用 `MoveResult`；`undo(token)` 可撤销。`STANDARD` 问容量+准入（`simulateInsertItem`）与抽取权限（`simulateExtractItem`）；`PHYSICAL` = A3 特例（流体推动）：容量只问 `getSlotLimit`，不问准入与抽取权限。**活物品隔离由调用方把关** |
| `produce` | `int produce(slot, prototype, amount)` | 产物放置（虚拟源 → 槽）：预算 = `simulateInsertItem`（I-C14①），返回**实际放入量**；差额只 WARN 不回滚（无源槽 ⇒ 无复制面，已放入部分是真产物） |
| `consume` | `int consume(slot, maxUnit)` | 输入消费（槽 → 虚空）：查抽取权限（I-C12 第三维），返回**实际扣减量**；写回不符恢复原状返回 0（调用方按 0 = 本拍不推进） |
| `transform` | `boolean transform(slot, fn)` | 原地整槽替换（I-C13 不可拆）：fn 收**副本**；改变内容时必须支持精确写回，正写与恢复均不抽插、不截断；写入被拒或回读不符则尝试精确恢复并返回 false；无变化返回 true 且不写。⚠️ true 含两种 no-op（fn 原样返回 / 槽位已处期望态），仅代表槽位**当前**处于期望态；凭 true 结算「本次完成了加工」的调用方须自证输入匹配（fn 内核对快照），不得把 no-op 当工作量（D-container-29） |

**变换顺序契约（熔炉型「输入→产物」功能）**：`consume` 先行、`produce` 后行，
产物量 = 实际扣减量 × 每单位产出。反向（先写产物再扣输入）在产物写失败时会留下
「扣了输入、产物凭空消失」；先写产物在 `actual` 非产出整数倍时会凭空多产物。
**丢 ≤ 复制**，所以 consume 先行（`I-C12` 边界：丢必留痕）。

守卫测试：`ContainerSlotOpsTest`（六场景 × 双容器实现 + 违约三态 + 负向验证）。

### 1.8 槽位物品组件提交（2026-11-06 生效）

**用途**：修改槽内同一种物品、同一数量的组件，并在确认写入后才对外报账。`getItem`
可能给活引用，也可能给副本；两者都不能替代明确的写入协议。这不是第五种数量操作原语，
不改变 §1.7 的四原语、`transform` 或旧 `setItem` 的语义。

`ContainerContext` 提供：

| 入口 | 契约 |
|---|---|
| `boolean supportsItemComponentWrite(int slot)` | **默认 false**；按槽声明是否具有直接、可修改的精确写入面。只读能力或只有插入/抽取能力，不足以声明支持 |
| `boolean trySetItemExact(int slot, ItemStack stack)` | **默认 false**；直接写入完整栈，不夹容量、不拆数量、不走插入/抽取或旧 `setItem` 回退；实现不得修改传入快照。返回值不能替代提交层的写后回读 |
| `boolean commitItemComponents(int slot, ItemStack before, ItemStack after)` | 按下列协议提交组件；只有返回 true，调用方才可把对应资产变化算作已交付 |

**提交协议（违反即 bug）**：

1. 槽位必须支持组件写入；`before` / `after` 必须**都非空、同 Item、同 count**。
   方法复制两份参数作内部快照；调用方、写入器与槽内引用不得污染这些快照。
2. 当前槽必须与 `before` 的物品、数量及组件完全一致；过期快照返回 false，**不得写槽**。
   当前匹配且 `before` / `after` 完全相同，返回 true，**不得调用写入器**。
3. 向直接写入面交付 `after` 的副本，随后回读并与 `after` 精确比较。
   只读拒绝、no-op 写入器、`UnsupportedOperationException`、容量截断或回读不符都不能算成功；
   **不得改走插入/抽取、容量夹断或旧覆盖入口**。
4. 失败且槽已部分改变时，用 `before` 的副本尝试精确恢复，并回读核验。
   恢复失败必须记 **ERROR**；提交仍返回 false。**不承诺任意第三方后端都能恢复**，
   更不承诺对恶意或违约写入器的普遍原子性；失败槽不得向调用方报作已交付。

**实现边界**：`SimpleContainerContext` 复用 `writeBackDirectly`，仅承认直接可修改的写入面，
并处理 `UnsupportedOperationException`；不得把能力不可写转成普通容器的数量操作回退。
实际写入并提交成功，或失败槽曾部分改变并执行了恢复尝试，必须向**全部关联 BE**标脏并同步
最终实际状态；未改变的拒写、无变化与过期快照不通知。
这不是能力存在性变更，不以反复 `invalidateCapabilities` 代替存储与同步。
实体上下文的直接写入必须遵守既有**逻辑槽 → 物理槽**映射，不能把逻辑槽号直接交给后端。

**调用方责任**：在副本上计算组件变化；提交 false 时停止相应交付，批量操作只返回此前
已成功提交的量。本入口只保证上述核验与恢复尝试，不替调用方回滚外部流体或其它资产。
选型见 [slot-ops §2.1](../guides/slot-ops.md#21-只改组件不改物品与数量)。

### 1.9 双槽关系操作 swap（2026-11-12 生效）

`swap(from, to)` 是 `ContainerContext` 上的公开**关系操作**（首个用户：活魂符换位），
**不是数量操作原语**——整栈互换两槽内容、不改总量，与 §1.7 的四原语并列。

| 入口 | 契约 |
|---|---|
| `MoveResult swap(int from, int to)` | 双方非空、整栈互换、不拆分不合并（一空一非空走 `moveStack`）。成功 `Success.moved` = 移入 `to` 的数量（即原 `from` 栈数量）；**不返回撤销凭据**（逆操作 = 再 swap，与 `UndoToken` 单向快照语义不匹配） |
| `boolean canFullyReceive(int slot, ItemStack stack)` | swap 配套预检：「假定槽位清空后能否完整接纳整栈」（纯准入 + 数量上界）。区别于 `canAcceptAll` 走 `simulateInsertItem` 的「现有内容之上合并」——后者表达不了「槽内原有物品即将让位」的互换场景；实现若有 `simulateInsertItem` 独有的准入桥接应覆写补齐 |

**I-C12 三维度**：容量与准入用 `canFullyReceive`（互换场景两槽都被占用，`canAcceptAll` 不适用）；
抽取权限双向必查（`simulateExtractItem`）；精确写双向必查（`supportsExactWrite`，整栈覆盖语义与 `moveStack` 同档）。

**验证式原子**：写入后逐槽回读，任一步不符即恢复双槽到操作前快照并报 `BackendViolation`；
末尾再做一次双槽终验，防「后续写入引发回调改动先前槽」。

**拒绝态**：无效槽 / `from == to` ⇒ `INVALID_ADDRESS`；任一槽空 ⇒ `SOURCE_EMPTY`；
无精确写面 ⇒ `EXACT_WRITE_UNSUPPORTED`；抽取权限不足 ⇒ `SOURCE_NOT_EXTRACTABLE`；
`canFullyReceive` 不过 ⇒ `TARGET_INSUFFICIENT`。

活物品隔离由**调用方**把关（与 `move` 同责），内核不认「活物品」概念。
守卫并入 `ContainerSlotOpsTest`；不变量叙述见 [container-boundary I-C12](container-boundary.md)。

## 2. 验证入口

- 注册与组件：`LivingItemRegistrationTest`、`ComponentOwnershipTest`、`ActivationHookTest`；夹具隔离见 [测试指南](../guides/unit-testing.md)。
- 执行次序：`TickOrderTest` 只验证功能列表；容器执行阶段与同拍移动 / 撤销由 `ContainerTickOrderIntegrationTest` 与 `ContainerMoveStackTest` 固定，漏斗红石锁定由 `HopperRedstoneLockTest` 固定；槽位交互优先级排序与未命中回落由 `SlotInteractionOrderTest` 固定。
- 领域注册归各自 `*Registration`，本体保留显式装配目录；规则数据与代码处理器分开，见 [交互规则](../guides/interaction-rules.md)。`python tools/check_layers.py` 核对纳入清单的注册入口，不能证明独立附属已可接入。
