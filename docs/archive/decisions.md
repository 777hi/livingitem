# 决策记录（Decision Log）— 已归档

> 🔴 **本文已于 2026-11-22 归档，退出冷启动路径，不再维护**。
> 归档原因：当前口径已在 `tech/*` §0 / `system-design/*` 契约里写全（AI 冷启动本就读那里）；
> 旧结论也嵌在各 tech 的"修订/已作废"留痕里——本文的"翻转留痕"职能已被就地覆盖。
> 保留供历史查证：问"某条决策当时为什么这么定 / 被谁取代"仍可 grep 本文的 `D-xxx` ID。
> ⚠️ **现行口径一律以领域文档为准**；本文任何表述不得当作现状。
> 内文的跨文档链接写于归档前（相对 `docs/`），归档后路径已失效——按链接文字里的文件名到原层查找。

> **本文是「跨领域决策视图 + 翻转留痕」的索引。** 决策**正文**写在各领域文档的
> 「定案记录 / §1.2 核心设计决策」小节，本文只存**一句话 + 指针**。
>
> **AI 读法**：
> - 改代码前 → 在下表 `grep` 相关领域，确认口径没被取代
> - 翻转某个口径时 → 走 §4 的 4 步（**旧行不删**）
> - 想找「为什么这么定」的完整理由 → 按「正文」列跳到领域文档

---

## 目录

- [1. 为什么是索引，而不是经典 ADR（每条一个文件）](#1-为什么是索引而不是经典-adr每条一个文件)
- [2. 体例](#2-体例)
- [3. 记什么 / 不记什么](#3-记什么--不记什么)
- [4. 翻转流程（4 步，缺一不可）](#4-翻转流程4-步缺一不可)
- [5. 索引](#5-索引)
- [6. 边界（诚实说明）](#6-边界诚实说明)
- [7. 与其它文档的关系](#7-与其它文档的关系)

---

## 1. 为什么是索引，而不是经典 ADR（每条一个文件）

1. **决策正文已有归宿** —— 各技术文档的「定案记录 / §1.2 核心设计决策」小节本来就在写。
   再建一份是**重复**，而重复就会漂移。
2. **真问题不是「决策没地方写」，而是「翻转后没人知道旧结论还在哪」** ——
   需要的是**跨领域可见索引 + 强制留痕**，不是更大的文件树。
3. 单文件索引能一眼扫完、能 `grep`、能进 `tools/doc_check.py` 校验。

> 触发本文诞生的两个真实案例（2026-09-16 一次终审修掉）：
> ① 活骨粉口径翻转后，旧「四方向统一放行」的表述仍留在文档与进展里；
> ② `tryFertilize` 的 javadoc 与代码**完全相反**。

## 2. 体例

**编号**：`D-<领域>-<两位序号>`。领域短码：`core` / `tnt` / `hopper` / `farmland` / `power` /
`redstone` / `render` / `net` / `doc` / **`fluid`**（容器级活流体，2026-10-08 新增）/
**`container`**（容器边界：能力面、写回、身份、嵌套，2026-10-18 新增）/
**`maid`**（活魂符 / 女仆联动）。
**序号一经分配永不复用**（删行也不回收）。

**状态**：`生效` ｜ `已被取代`（有接替者）｜ `已废弃`（无接替者）

| 字段 | 说明 |
|---|---|
| ID | `D-领域-序号` |
| 日期 | 定案日期（用户拍板的写用户拍板日） |
| 领域 | 短码 |
| 决策 | **一句话**，可判定、不含理由 |
| 理由要点 | 一句可判定的判据；事故 / 否决 / 用户拍板等不可重推的论证可就地展开（完整机制仍归正文列指向的实现层） |
| 状态 | 见上 |
| 取代关系 | 被取代 `→ D-xxx`；取代别人 `← D-xxx`；可多值 |
| 正文 | 领域文档的小节指针（或 `本文 §5`） |

## 3. 记什么 / 不记什么

**记**（会影响后续实现选择的定案）：语义口径 · 架构归属 · 结构性取舍 · 用户拍板的边界与红线。

**不记**：纯实现细节（代码里能读出来的）· 一次性 bug 修复（属 `changelog.md` 或领域文档踩坑节）·
尚未定案的讨论。

## 4. 翻转流程（4 步，缺一不可）

1. **新增**一行新决策，`取代关系` 填 `← D-旧-xx`
2. **旧行不删**，状态改 `已被取代`、`取代关系` 填 `→ D-新-xx`
   —— **留痕比整洁重要**：下一个人看到「这条被取代了」才不会照着旧结论做
3. **`grep` 扫旧结论**：把旧口径的关键词在 `docs/` + `AGENTS.md` + **代码注释**里扫一遍
   （常用词：`既有边界`、`仍被拦下`、`待复测`、`已知遗留`、`暂不支持`，以及本决策自己的旧说法）
4. 更新受影响文档的正文：旧表述要么改掉、要么标注「已于 D-新-xx 取代」

## 5. 索引

| ID | 日期 | 领域 | 决策 | 理由要点 | 状态 | 取代关系 | 正文 |
|---|---|---|---|---|---|---|---|
| D-core-01 | 2026-09-16 | core | **物品 ↔ 世界**（放置 / 交互世界方块）是独立于传输层的第三条链路，入口是 Mixin | 职责分离 | 生效 | | `system-design/living-item-infrastructure.md` §9.8 |
| D-core-02 | 2026-09-16 | core | 项目级规约**必须写在仓库里**；AI 工具侧技能只能做适配层 | 多工具协作 | 生效 | | `README.md` §1 |
| D-core-03 | 2026-09-16 | core | 文档**主要读者是 AI**：写约束不写叙述、只写代码里推不出来的、数字与路径断言必须可复算 | 读者定位 | 生效 | | `README.md` §1 铁律 |
| D-core-04 | 2026-09-18 | core | **区块加载事件回调内禁止任何世界交互**（能力查询 / 方块实体查找）；容器发现一律延后到 tick 阶段 | 曾致服务端线程死锁 | 生效 | | `system-design/living-item-infrastructure.md` §3.2 |
| D-core-05 | 2026-09-18 | core | 活物品的**处理**范围限定 **ticking 区**（`isPositionTicking`）；**发现**（扫描）仍覆盖全部已加载区块 | 否则读邻居触发强制加载 | 生效 | | `system-design/living-item-infrastructure.md` §3.2.1 |
| D-core-06 | 2026-09-30 | core | **绑定 UUID 是数据，玩家名是显示缓存** —— tooltip 显示统一走 `OwnerNameResolver#displayName`（实时解析 → 显示缓存 → 短 UUID），服务端在能确认名字时刷新缓存 | 离线也要显示人名 | 生效 | | `tech/living-ender-chest-tech.md` §绑定 / `tech/living-tool-tech.md` §5.4 |
| D-core-07 | 2026-10-03 | core | 「容器级逻辑」注册**不新增接口** —— 复用 `LivingItemFunction#shouldTickWithoutOwnItems`（默认 false）+ **注册期静态自维持清单**，不逐功能判定 | 现有 22 功能零影响 | 生效 | | `system-design/living-item-infrastructure.md` §8.2 |
| D-core-08 | 2026-10-03 | core | 容器级数据用**类型化 key + 单一存储**（`ContainerDataKey<T>` → `ContainerDataStore` **数组下标**存取），不再三处硬编码 | 新增数据 = 改 1 行 | 生效 | | `system-design/living-item-infrastructure.md` §8.3 |
| D-core-09 | 2026-10-03 | core | 容器身份键**不得含对象哈希** —— `containerKey` 第三档（`container_<handlerHash>`）删除，「无背包、无位置」者**显式抛异常** | 落盘后键漂移会静默丢数据 | 生效 | | `system-design/living-item-infrastructure.md` §2.5 |
| D-core-10 | 2026-10-03 | core | `ContainerContext` 保持**只读能力**；tick 生命周期抽 **`TickableContainerContext`** 子接口（不污染只读接口） | 职责分离 | 生效 | | `system-design/living-item-infrastructure.md` §2.6 |
| D-core-11 | 2026-10-04 | core | 多方块容器边界带「身份解析」收敛到**单一内核**：服务端 `ContainerContexts`（resolve/isViewing/ownsContainer/isSameSlotSpace）+ 客户端 `ClientSlotResolve` | 消除 6+1 处重复匹配 | 生效 | | `system-design/container-identity.md` |
| D-core-12 | 2026-11-10 | core | **架构取舍的判据是改动牵动多少耦合面，不是第三方项目怎么做**；只学能解决本项目真实问题的抽象 | 复杂度是深不是宽 | 生效 | | `system-design/living-item-infrastructure.md` §1.4 |
| D-core-13 | 2026-11-18 | core | **可校验分层以 `gen_code_map.py` 的 `MODULE_LAYER` 为唯一口径（L-1…L5）**：`check_layers` 只读同表；新增顶层模块必须登记（未登记回退 L3）；已存在违规记入 `layer_baseline.txt` 且只减不增 | 两份分层必漂：`living-item-infrastructure.md` §1.2 的「基础设施栈」是概念图、不可机械校验；不登记 = 静默回退 L3、门禁看不见自己的包（机制与后果见 `guides/code-map.md` §3.1）；棘轮把「已接受债务」与「新违规」分开，否则门禁要么永久红、要么被迫一次大重构 | 生效 | | `guides/code-map.md` §3.1/§6.2 · `system-design/living-item-infrastructure.md` §1.2.1 |
| D-core-14 | 2026-11-18 | core | **入口类 `LivingItem` 保持「装配 + tick 编排」集中，暂不拆分**；触发条件 = 下次改 tick 编排 / 装配流程本身，或出现第二个需独立生命周期的入口 | 双职责是深耦合结构下的合理集中（编排单点可见），按 D-core-12 判据不构成「待修问题」；拆分收益只是阅读，成本是动 mod 构造期与 tick 热路径，回归面覆盖全部领域，收益与风险不成比例 | 生效 | | `system-design/living-item-infrastructure.md` §1.4 |
| D-redstone-00 | 2026-11-11 | redstone | ~~活侦测器观察整个容器的物品 ID / 数量 / 槽位排列；组件状态不观测；首次观察必脉冲；忙碌期净变化在恢复后合并补发~~ | 方案由“现成整容器签名易复用”反推玩法，无法局部布线、看不到原版可侦测的红石状态，且误读原版忙碌窗口 | 已被取代 | → D-redstone-01 | `archive/活观测者-design.md` |
| D-redstone-01 | 2026-11-11 | redstone | **活侦测器只观察输出反侧的相邻槽语义快照**：通用字段 = registry ID / 数量 / 活化身份，功能经既有 `LivingItemFunction` 显式公开语义；红石 Phase 5 后统一采样最终四向出边；忙碌期变化严格丢弃；首次/改向/移动/拆合/账本重建只建基线 | 回到原版“看正面一格、背面输出”的玩法语言；避免全组件噪声与半结算/遍历顺序；运行态不跟物品迁移 | 生效 | ← D-redstone-00 | `tech/living-redstone-tech.md` §0 规则 8-10 · `LivingObserverTest` |
| D-tnt-01 | 2026-09-18 | tnt | 爆炸破坏**按区块分帧**；**未加载区块不立即炸、交给持久化待炸账本**，等其自然加载时补上（原版 TNT 引信模型） | 既不强制加载也不残缺 | 生效 | | `system-design/living-item-infrastructure.md` §3.2.2 / `tech/living-tnt-tech.md` §4.3 |
| D-tnt-02 | 2026-10-28 | tnt | **引爆失败即熄灭**：引信归零但无可用锚点时，`LivingTntFunction` 写回 `ExplosionData.DEFAULT`（`ignited=false` / `fuseTimer=0`）并写回同步槽位，不保留待爆态。熄灭后若槽位仍有红石信号，下一 tick 按正常入口重新点火（引信重头烧） | 待爆态（`ignited=true` / `fuse=1`、每 tick 重试）的后果是 TNT 挪到有锚点处**不点自爆**——背包里那颗看起来是「没炸的哑弹」，实际是随时会炸的隐患，玩家也无法判断它是否还点着。熄灭给出唯一可读状态：没炸就是没炸，要炸需重新点火 | 生效 | ← 审查报告待拍板第 3 条（2026-10-28 用户定案） | `tech/living-tnt-tech.md` §4.1 · `living/domain/tnt/LivingTntFunction.java` · `LivingTntConsumeTest` |
| D-tnt-03 | 2026-11-13 | tnt | **规模化 SUPER 用参数 + 持久正 epoch / 区块官方水印替代位图；混合模式按原登记序整轮处理；共享 4096 容量只逐最旧 SUPER，全位图满时新 SUPER 仅做拒绝瞬间 loaded-only 预算降级；玩法公式、阈值、锚点、掉落、伤害与形状不变** | 用户确认设计并授权继续实施；覆盖网格级表示无法支持真实大堆叠，不能靠重排吞普通掉落、改半径或全链 O(1) 承诺掩盖成本；代码 / 测试 / 实机验收另判 | 生效 | | `tech/living-tnt-tech.md` §4.6 · `buffer/living-tnt-explosion-design.md` §2/§3 |
| D-hopper-01 | 2026-09-15 | hopper | 活漏斗**只认普通骨粉** —— 活骨粉不给漏斗施肥（四个方向一致） | 施肥属传输语义 | 生效 | ← D-hopper-02 | `tech/living-hopper-tech.md` §6.2.1 |
| D-hopper-02 | 2026-09-15 | hopper | ~~活骨粉放行到四个方向~~（曾以「交互是消耗不是搬运」为由给隔离规则开洞） | 方向错误 | **已被取代** | → D-hopper-01 | 无（正文已删） |
| D-farmland-01 | 2026-09-15 | farmland | 施肥方程收编为**注册式槽位交互**（`SlotInteractions`），三处传输分支只调分发器 | 漏调用点降为一次 | 生效 | | `system-design/living-item-infrastructure.md` §9.7 |
| D-farmland-02 | 2026-09-16 | farmland | 放置活耕地回世界：**模拟玩家右键**（`ItemStack.useOn`），**不自己 `setBlock`** | 不绕过模组校验 | 生效 | | `tech/living-farmland-tech.md` §3.5 |
| D-farmland-03 | 2026-09-16 | farmland | 放置时**一律种成幼苗**，不保留物品里的成熟度 | 简单优先 | 生效 | | `tech/living-farmland-tech.md` §3.5 |
| D-farmland-04 | 2026-09-16 | farmland | 自动种植是**软逻辑**：种不上（含抛异常）必须静默，绝不影响原版放置流程 | 用户定调 | 生效 | | `tech/living-farmland-tech.md` §3.5 |
| D-farmland-05 | 2026-09-16 | farmland | 耕地槽种子图标走 **`IItemDecorator`**（不再写容器 Mixin） | 快捷栏不经过该屏幕 | 生效 | | `system-design/icon-system.md`「种子图标改走装饰器路径」 |
| D-farmland-06 | 2026-11-13 | farmland | **生长节拍改世界轴边沿门，`lastGrowthAttemptTick` 从物品组件删除**；同种子同阶段的生长期耕地可堆叠，成熟待产出态保持不可叠；接受种下后首次机会等 0~200t 与重进不补判定 | 生长节拍是世界时钟派生量，不写入物品组件；瞬态数据不影响物品堆叠（活熔炉同款判据） | 生效 | | `tech/living-farmland-tech.md` §0 / §2.1 / §5.1 / §11.18 · `LivingFarmlandFunctionTest` · `LivingFarmlandMoistureTest` |
| D-power-01 | 2026-09-02 | power | 共振发生在**网络之间**，锈蚀级 = 共振「声部」；`R = 1+(N−1)s ∈ [1,4]` | 二值隔离无意义 | 生效 | | `tech/living-power-tech.md` §3.7 |
| D-power-02 | 2026-09-02 | power | 解锁度 `u = 调谐效率 × (n/偏好周期)`；**移除规律度因子** | 玩家自由选难度 | 生效 | ← D-power-03 | `tech/living-power-tech.md` §3.1 |
| D-power-03 | （历史） | power | ~~`合因子 = (log₂\|Δ\| × n)^(1+u)`，解锁度含「规律度」因子~~ | 因子数过多 | **已被取代** | → D-power-02 | `system-design/红电系统.md` 修订历史块 |
| D-power-04 | 2026-09-02 | power | 共振**只读「共振前」基础值、单遍前馈、绝不回代**（否则成永动机） | 铁律 | 生效 | | `tech/living-power-tech.md` §3.7 |
| D-power-05 | 2026-09-11 | power | 份额 / 比例计算**先转 double 再夹上界**（mFE 定点制会 long 溢出） | 曾致服务端冻结 | 生效 | | `system-design/power-invariants.md` §2.G |
| D-doc-01 | 2026-09-16 | doc | 入口文档（`AGENTS.md`）**≤ 20,000 字符**，只放路由与不可违反的约束 | 新会话加载预算 | 生效 | | `README.md` §1 |
| D-doc-02 | 2026-09-16 | doc | ~~「开发进展」只保留最近 3 个批次，其余迁 `changelog.md`；先查冗余再动历史~~ | 历史是资产，冗余是负债 | **已被取代** | → D-doc-04 | `README.md` §4 |
| D-doc-03 | 2026-09-16 | doc | 搬运文档时**搬走不删掉**，且**守恒校验必须逐段判定**（不能只验第一块） | 曾误删整段 | 生效 | | `README.md` §5 / §7.2 |
| D-doc-04 | 2026-09-22 | doc | ~~「开发进展」改**一行式滚动**（最近 10 条「结论 + 指针」）~~；完整正文直接写 changelog、取消归档环节仍生效 | 条目均 705 字符占入口 55%；归档高风险手工操作 | **已被取代** | ← D-doc-02 · → D-doc-07 | `README.md` §4 |
| D-doc-05 | 2026-10-10 | doc | **清单型内容退出文档**：删 `file-map.md` 主树与 `completed-features.md`（可从代码枚举 ⇒ `find` / `gen_code_map.py` 替代），关键类指针下沉各 tech §0「实现入口」，测试树拆 `test-map.md` 保留；被否方案：脚本生成（生成物无注释 = 纯骨架）、就近年清单（必漂无解） | 人工清单必漂（实证缺 112+，同文件测试树有校验则不漂） | 生效 | | `README.md` 铁律 3 / `reference/test-map.md` |
| D-doc-06 | 2026-10-10 | doc | **需求池统一到 `TODO.md`**：tech §0 删「未实现 / 待定」字段（计划迁 TODO 并带 tech 指针；**「明确不做」的边界不随迁**，归位 §0 规则表 / 「边界与留痕」节）；被否方案：收敛到 §0（曾推荐，用户拍板反转 —— 统一一处好查，不翻 15 份） | 计划与契约混排，AI 易把 ⏳ 读成边界、⚠️ 读成计划 | 生效 | | `TODO.md` 头部 / `README.md` §1 §0 定义 |
| D-doc-07 | 2026-11-09 | doc | **取消 `AGENTS.md` 进展表**（含 10 行滚动与 `doc_check` 第 4 项）；changelog 成为唯一历史载体，删表后「两处维护」不可能发生 ⇒ 该校验按退出机制一并退役 | 流水不进只写路由的入口；10 行过程态会误导零记忆 AI | 生效 | ← D-doc-04 | `README.md` §4 |
| D-doc-08 | 2026-11-09 | doc | **测试条数退出所有文档**：门禁依据从「AGENTS 声明条数 == XML」改为 `gen_test_summary.py` 记录的最近一次全量测试快照（failures/errors 恒 0）；局部 `--tests` 不覆盖快照，本地门禁不再强制「改文档先跑全量」 | 条数必漂且 XML 会被局部运行覆盖；当前代码全绿由 CI build 兜底 | 生效 | | `README.md` §7.1 · `guides/unit-testing.md` |
| D-doc-09 | 2026-11-12 | doc | **文档头部不承载日期**（「最后更新」类字段退出活跃层 + buffer，archive 豁免——冻结地层保留日期）；新鲜度查 git log，状态跃迁查 changelog | 字段不可复算、必漂（实测：power-tech 头写 09-08，git 实际 11-08）；惯例靠模仿传播 ⇒ 负向棘轮（doc_check 16）防从历史照抄回潮 | 生效 | | `README.md` §1 / §7.1 |
| D-doc-10 | 2026-11-12 | doc | **「文档版本」字段退出活跃层 + buffer**；红电 vN = 红电系统.md 修订块条目索引（引擎修订指针保留），锚点行改「修订基线」标签，规则零例外 | 字段曾混装四种语义（文档版本 / 引擎指针 / 升格摘要 / 装饰递增）：与红电 vN 同形引歧义（redstone 页眉 v20 vs 正文 v19）、指针错位（invariants 误写 AGENTS.md v19.1）、v19/v19.1 两处口径不一致——与日期同属不可复算必漂 | 生效 | | `README.md` §1 / §7.1 |
| D-doc-11 | 2026-11-19 | doc | **恢复 `README.md` 开头「这套系统为什么存在」元认知段**（2026-09-28 立、`0b642e52` 按铁律 7 删除），并补「第二条通道：代码 → 生成物 → AI」；该段**不受铁律 7 约束**（前提 ≠ 案例） | 删段后实测一个开发周期：`doc_check` 17 项仍全绿，但方向维持成本从文档转移到人（owner 需手动控方向，AI 不能自行外推）⇒ 规约是**条目**、元认知是**外推规则**；删后者把系统降级为「只能应对已列情况」，且指标全绿掩盖该失效 | 生效 | | `README.md` 开头 |
| D-map-01 | 2026-10-28 | map | **落点不做地形避险**：按坐标传送，不找安全地形、不抬升避岩浆、不修正嵌基岩天花板；下界等维度的落点嵌地形属玩家选择 | 2026-10-27 审查曾把「下界落点嵌基岩 / 岩浆海」列为待修缺陷（v28→v29 的天花板扫描在 v50 简化时丢失）；用户 2026-10-28 明确「这个不当作 bug，已作为玩法决策」—— 替玩家避险会让同一坐标在不同地形下落到不同位置，破坏「指哪传哪」语义 | 生效 | | `tech/living-map-ender-pearl-tech.md` §0 规则 7 |
| D-fluid-01 | 2026-10-03 | fluid | **源只有一种（容器资产）**：取消「桶源」，水要么在桶里（`BucketItem.content`）要么在容器里（源），**互斥**，经倒/汲转换 | 桶源 = 重复计账 | 生效 | | `tech/living-fluid-tech.md` §4 |
| D-fluid-02 | 2026-10-04 | fluid | **桶 = 载体，零私有状态**：内容 = 原版 `BucketItem.content`，形态变换走 `Fluid.getBucket()` 注册映射 | 曾发明私有组件是负资产 | 生效 | | `tech/living-fluid-tech.md` §5 |
| D-fluid-03 | 2026-10-03 | fluid | **转化无独立节拍**（即时转化）；延迟会与漏斗节拍互锁成活锁 | 转化全是蓄意的 | 生效 | | `tech/living-fluid-tech.md` §6 |
| D-fluid-04 | 2026-10-06 | fluid | **统一时钟**：生长类（蔓延/晋升/推动）走该流体自己的节拍；反应类（挤没/源即时/焚毁/前沿反应/转化）**当拍**生效 | 外部输入不该等 30t | 生效 | | `tech/living-fluid-tech.md` §3 |
| D-fluid-05 | 2026-10-07 | fluid | **目标层按「到达时间」抢占**（多源 Dijkstra，每格成本 = 该流体节拍） | 分配与到达同一时钟 | 生效 | ← D-fluid-06 | `tech/living-fluid-tech.md` §3.1 |
| D-fluid-06 | 2026-10-07 | fluid | ~~目标层按「距离 + 入队顺序」抢占~~ | 与实际到达时间无关 | **已被取代** | → D-fluid-05 | 无（正文已删） |
| D-fluid-07 | 2026-10-07 | fluid | **目标层 BFS 跳过「实际层已被异种流体占据」的格**（蔓延不驱逐，接触面交给反应） | 驱逐会留接触前空档 | 生效 | | `tech/living-fluid-tech.md` §3.1 |
| D-fluid-08 | 2026-10-06 | fluid | **倒桶的异种源格替换是对称的**：水浇岩浆源 / 岩浆倒进水格**都替换**（原版倒桶无方向之别） | 单向限制纯属自造 | 生效 | ← D-fluid-09 | `tech/living-fluid-tech.md` §5 |
| D-fluid-09 | 2026-10-06 | fluid | ~~只有「水可替换岩浆源」，岩浆桶倒进水格被拒~~（B 档） | 引错函数（那是蔓延门槛） | **已被取代** | → D-fluid-08 | `tech/living-fluid-tech.md` §5 |
| D-fluid-10 | 2026-10-06 | fluid | **管道抽取 = 整源单位**：请求 ≥1000 给满 1000 并删源，<1000 **一分不给** | 源到处是二进制语义 | 生效 | | `tech/living-fluid-tech.md` §10 |
| D-fluid-11 | 2026-10-03 | fluid | **不做「水流跨容器蔓延」**（物品过境、水不过境；跨容器需求由桶/漏斗/活塞覆盖） | 渲染割裂、复杂度爆炸 | 生效 | | `tech/living-fluid-tech.md` §4 |
| D-fluid-12 | 2026-10-07 | fluid | **活桶无 tooltip 内容行**；「--- 活物品 ---」是**「这是活物品」标记**，零内容行时**照旧输出** | 形态本身就是信息 | 生效 | ← D-fluid-13 | `tech/living-fluid-tech.md` §5 |
| D-fluid-13 | 2026-10-07 | fluid | ~~零内容行则整段不输出（惰性标题）~~ | 会把「是活物品」标记一起丢掉 | **已被取代** | → D-fluid-12 | 无（正文已删） |
| D-container-01 | 2026-10-18 | container | **容器发现只认能力面**（`ItemHandler.BLOCK`）；`instanceof Container` 不作为「这里是不是容器」的判据 | 能力面才是扫描口径，两套口径必错位 | 生效 | | `system-design/container-boundary.md` I-C1 |
| D-container-02 | 2026-10-18 | container | **写回 ≠ 插入**：改自己槽位的物品用 `setStackInSlot`；`insertItem` 只表达「放进这个容器」，不表达「放进这个槽位」 | 第三方容器的 insertItem 可忽略 slot | 生效 | | `system-design/container-boundary.md` I-C3 |
| D-container-03 | 2026-10-18 | container | **模拟与真实写入必须同源**；模拟结果只是上界，不得当承诺 | 模拟认槽、真实整库 ⇒ 漏斗吞物品 | 生效 | | `system-design/container-boundary.md` I-C4 |
| D-container-04 | 2026-10-18 | container | **容器身份与 viewer 匹配按位置键**，不按 `Container` 实例；不得用 handler 实例反查（多层包装 + 每槽匿名 container） | 非 Container 容器否则永远匹配不上 | 生效 | | `system-design/container-boundary.md` I-C5 |
| D-container-05 | 2026-10-18 | container | **不采用「容器能力白/黑名单」排除非 `Container` 模组容器**；改为口径收敛（D-container-01/04） | 排除 = 放弃兼容 + 永久适配债 | 生效 | ← TODO 2026-10-10 待决项 | `system-design/container-boundary.md` §0 · `system-design/container-identity.md` §5 |
| D-container-06 | 2026-10-18 | container | **「扫描展开」与「活物品内部递归」是两套机制，共用一条深度预算**；扫描展开上限 1，内部递归上限由功能声明（活潜影箱 4） | 两个独立上限会叠成 1+4=5 层 | 已被取代 | → D-container-08 | `system-design/container-boundary.md` §3 |
| D-container-07 | 2026-10-18 | container | **物品池（AE2 ME / RS 网络）不得作为 tick 宿主**，只能当传输端点（给 `SlotAccessor` 加池实现，不给 `ContainerContext` 加） | 池无槽位无几何，功能无从表达 | 生效 | | `system-design/container-boundary.md` I-C8 |
| D-container-08 | 2026-10-19 | container | **容器内物品被 tick 是活潜影箱的专属逻辑，容器边界不做通用「扫描展开」**——框架只 tick「方块形态容器」与「玩家背包」；物品形态容器内部的 tick 由活潜影箱功能自己驱动（功能内部递归）。⚠️ 2026-10-21 补注：框架 tick 宿主**已扩到实体形态容器**（`D-container-10`），本条只约束「不做扫描展开」 | 通用扫描展开要遍历每个容器的每个物品查 `ItemHandler.ITEM`（108 格 × N 容器），性能需额外筛选；而活潜影箱自带「已被活化」这一门槛，展开范围天然有界。且「物品内部自成世界」本就是活潜影箱的核心卖点，泛化到所有背包会稀释它 | 生效 | ← D-container-06 | `system-design/container-boundary.md` §3 · `buffer/活潜影箱实现细节.md` |
| D-container-09 | 2026-10-19 | container | **核心不做第三方 API 猜测**：容器兼容只提供机制（结构化解析 + 注册口），**不内置任何「反射第三方方法名」的兜底**；难兼容的模组走**联动模块**（`living/compat/<mod>/` + `ModList` 门控 + 注册），与 Create / Sable 的软依赖同构 | 内置反射等于把核心绑在某个模组的 API 形状上（曾为精妙背包内置 `getBlockPosition` 反射）；模组一改名，失效的是**核心**。下沉到联动模块后，失效范围被关在模块内，核心与其它模组不受牵连。另：精妙背包只是**一个例子**，不该让本模组长成它的模样。**同一原则的第二面（2026-10-20）：规则查找也只按精确 `(id, 容量)`，不按 namespace + 分词模糊匹配**——模糊命中同样是「猜这条规则大概适用于这个 BE」，且多档时只取第一档 | 生效 | | `system-design/container-boundary.md` I-C5 · `living/compat/sophisticated/` · `living/transfer/ContainerCompatibilityConfig.java` |
| D-container-10 | 2026-10-21 | container | **实体容器是第四类 tick 宿主**（船 / 矿车 / 带箱驴骡）：身份键 = `entity_<uuid>`（**位置不进键**，每 tick 现取）、`getBlockPos()` 恒 null、数据宿主走 `getDataHosts()`；实体白名单（`ContainerEntity` + `hasChest()`）是「能力面原则」在实体上的**唯一收紧例外** | 位置键对会动的宿主必漂；`ItemHandler.ENTITY` 对全体 `LivingEntity` 有 fallback | 生效 | | `system-design/container-boundary.md` I-C1 / I-C5 / I-C9 · `living/container/EntityContainerContext.java` |
| D-container-11 | 2026-10-21 | container | **逻辑槽 ≠ 物理槽**：`ContainerContext` 对外只暴露逻辑槽（只数存储格），宿主 handler 的物理槽靠 `toPhysicalSlot`/`toLogicalSlot` 一对互逆映射转换；新增前置非存储槽时必须一次性枚举**全部跨边界点**（读写 / 对外身份 / GUI 反查） | 只改读写 ⇒ 五条通道各偏一格 | 生效 | | `system-design/container-boundary.md` I-C10 · `living/container/ContainerContext.java` |
| D-container-12 | 2026-10-21 | container | **模组自己搬容器时，用「双向交接」补第三个挂点**：核心只提供 `ContainerHandoff`（`capture`/`handoff` 宿主→物品、`stageRestore`/`restoreTo` 物品→宿主、`registerMover`），发现时机由**联动模块的 Mixin** 挂具体调用点，搬运逻辑**必须复用事件路径那份 `moveOut`/`moveIn`**。⚠️ 接口不得留 default 方法（注册点写方法引用时会静默漏掉另一个方向，真机三连失败的真凶，已加反射守卫） | 事件之外的时机不可预测；「认领式兜底」会错认领；精妙拾取与放置**两个事件都不触发** | 生效 | | `system-design/container-boundary.md` I-C9 · `living/container/ContainerHandoff.java` · `living/mixin/sophisticated/` |
| D-container-13 | 2026-10-22 | container | **容器级数据的持久化方式由 ctx 自己声明**：`ContainerContext#persist(ContainerDataKey<T>, T)`（default 走 `getDataHosts()` 写附件，**物品形态覆写为写 SavedData**）。领域不得假设有 BE；拿不到 `IAttachmentHolder` 不是异常，是一种正常宿主。否决方案 A（每个领域各自判空 hosts） | 活潜影箱会让物品形态成为常态；B 对扩展开放、对修改关闭，且顺带统一 key↔附件↔CODEC | 生效 | | `system-design/container-boundary.md` I-C9 · `archive/living-backpack.md` §3.4 · `living/container/ContainerContext.java` |
| D-container-14 | 2026-10-23 | container | **「谁在看这个容器」收成唯一入口 `ContainerViewers.of(players, cacheKey, positions)`**：按缓存键种类分派（玩家态 ⇒ 主人 + 末影箱门控 · 物品形态 ⇒ 菜单锚点 · 其余 ⇒ 位置）。两条数据轨（流体快照 / 运行时数据）都只调它，`ContainerRuntimeCache.findViewersByPositions` 删除 | 同一判定原本两条轨各一份 if-chain ⇒ 加新形态漏改一条就静默失效（2026-10-23 一天内连踩两次：流体轨修了、运行时轨没修 ⇒ 活漏斗 tooltip 不显示容器信息）。收成一个方法后「漏一条」在结构上不可能 | 生效 | | `system-design/container-boundary.md` I-C5 · `living/container/ContainerViewers.java` |
| D-container-15 | 2026-10-23 | container | **容器世界锚点收成 `ContainerAnchor`（参考物，不是坐标）**：`AtBlock` / `AtPlayer` / `AtEntity` / null。`ContainerContext#getAnchor()` 一处分类，**功能自己决定取哪个点**（射线要眼睛、应力要下方、爆炸要中心） | 「容器在世界里作用在哪」原有 4 份各写一遍的解析（TNT 爆炸 / 水车应力 / 工具射线 / 信标光束），5 种容器形态在每份里处理都不同 ⇒ 同一功能在不同形态下的行为没人有完整视图。若定义成坐标，四处取点差异就无法收拢（而这个差异是对的） | 生效 | | `archive/container-anchor-design.md` §3 · `living/container/ContainerAnchor.java` |
| D-container-16 | 2026-10-24 | container | **宿主锚点的四个消费方各由 SERVER 型玩法开关控制，默认全关**：`tnt` / `water_wheel` / `tool_and_weapon` / `beacon`。配置值缓存在静态字段（加载/重载事件刷新） | 「背包借宿主的位置干什么」是**玩法**不是修复（炸弹/随身发电/自动挖矿/随身光环），默认生效等于替玩家做玩法决定；而 `SERVER` 型是唯一能让客户端知道服务端选择的方式（自动同步 + 可按存档覆盖）。缓存字段是因为 `ConfigValue#get()` 在配置未加载时会抛异常，而这些值在 tick 路径上每容器每 tick 都读 | 生效 | | `living/config/GameplayConfig.java` · `tech/living-backpack-tech.md` §5.5 |
| D-container-17 | 2026-10-24 | container | **放置态列数也由联动来源给权威值**：`ItemFormContainers.Source#columnsOfBlockEntity(BlockEntity)`（与物品形态的 `columns(stack)` 同一套「存储槽数 ÷ 行数」），`SimpleContainerContext#getWidth()` 新增 **Tier 0**，且**来源值优先于规则表** | 方块容器的三层推断（规则表 / 已知类型表 / 启发式）不认识第三方 BE ⇒ 精妙背包装储罐后 30 存储槽被猜成 10 列（真值 5），而物品形态有 `Source#columns` 这条权威路 ⇒ 同一背包装在手里对、放在地上错。来源值从活对象现算、与升级状态同步，静态规则反而会随模组改版过期 | 生效 | | `living/container/ItemFormContainers.java` · `living/container/SimpleContainerContext.java` · `living/compat/sophisticated/` |
| D-container-18 | 2026-10-27 | container | **末影箱内容 = 存放处，不随身**：`EnderChestContainerContext#getAnchor()` 显式覆写为 `null`（默认实现会经 `getOwnerPlayer()` 退化成 AtPlayer —— 从未拍板过的意外口径）。连带：末影箱里的活工具不开机、活TNT 不炸（当时口径为哑弹，2026-10-28 起为熄灭，见 D-tnt-02）、活信标不开光（与船/掉落物同口径）；活末影箱本体路由不受影响（走 `getOwnerPlayer()`） | 退化 AtPlayer 让背包在末影箱里被 K2 当「玩家宿主」上报 ⇒ 客户端算进随身辅助、服务端 `CarriedLivingItems` 不展开末影箱 ⇒ **两端速度不同源**（「方块破坏又恢复」复发路）。反方向（随身口袋）被否：末影箱内容是玩家的原版末影箱（按玩家寻址），`Source#contentHandler(stack)` 纯函数模型套不上，随身展开 + 写回都要新造机制；「存放处」复用箱子心智、零新机制 | 生效 | | `living/container/EnderChestContainerContext.java` · `tech/living-ender-chest-tech.md` §15 · `tech/living-backpack-tech.md` §5.8 |
| D-container-19 | 2026-10-28 | container | **两层宿主语义**：活背包是其中内容物的**主容器宿主**（容器身份 = 背包 `cuuid`，运行进度 / 流体 / 红石数据按它存）；**背包自己的宿主**（玩家 / 方块 / 实体）是**另一套语义**，只提供锚点与上报位置，不改变容器身份。⇒ 背包换宿主时内容物运行数据**保留并继续**（放箱子里照常 tick）；只有取消活化 / 容器销毁才清。⚠️ A2「熔炉运行数据不随搬运保留」**只适用于方块容器**（拆方块 = 容器身份消失） | 用户 2026-10-28 明确「活背包里的活物品以活背包为主容器宿主，活背包的宿主那是另一套语义」。混为一谈会出两种错：① 背包从身上放进箱子被当成「换了容器」⇒ 进度清零（玩家看到「放一下就白烧」）；② 反向按外层宿主键存 ⇒ 两个背包放同一箱子会串数据 | 生效 | | `tech/living-backpack-tech.md` §5.8 · `system-design/container-boundary.md` I-C9 · `tech/living-furnace-tech.md` §8.9 |
| D-container-20 | 2026-11-01 | container | `ContainerRuntimeCache` 只存**瞬态、可重建**的运行状态，可随时丢弃；需要跨卸载 / 重启保留的数据不得放这里，必须走 `ContainerDataKey` / DataComponent / 宿主附件 | 运行时 ≠ 存储；避免写盘与存档负担 | 生效 | | `system-design/living-item-infrastructure.md` §3.5 · R-06 计划 |
| D-container-21 | 2026-11-01 | container | ~~`ChunkEvent.Unload` 在异步线程触发（`ChunkMap.scheduleUnload` 的 `thenRunAsync`）；处理器只能入队，不得直接改 tick 线程的表~~ **前提错，见 D-container-22** | ~~跨线程改表会丢数据 / CME~~ | 已被取代 | → D-container-22 | `system-design/living-item-infrastructure.md` §3.2 · R-06 计划 |
| D-container-22 | 2026-11-01 | container | **`ChunkEvent.Unload` 在服务器主线程触发**（`thenRunAsync` 的第二参数是 **executor**，这里是 `unloadQueue::add` ⇒ 只是入队，body 由 `ChunkMap.tick` 主线程 poll 后 run）：卸载处理器**可以**直接改 tick 线程的表，但仍**不得查世界 / 能力**（区块正卸载 ⇒ 再入，不是竞态）；R-06 **取消**「事件只入队、tick 线程 drain」改造项 | 误读 CompletableFuture 异步形；风险是再入不是线程 | 生效 | ← D-container-21 | `reference/event-threading.md` §2 · `system-design/living-item-infrastructure.md` §3.2 |
| D-container-23 | 2026-11-01 | container | **跨 tick 缓存的回收判据 = 「容器消失满阈值」**，不给每种容器形态挂事件；**新建聚合条目登记一次**，正常续期只在 `trackLivingSlots`（含已无活物品的容器），查询不续期；回收走 `removeDataByKey` 同一条入口 | 六种停止被处理的成因挂六条事件必漏其一；「没再被看到」是共同结果。2026-11-05 补明新建登记：查询 / 修订独建条目也必须可回收，不另立类型心跳 TTL | 生效 | | `reference/container-data-lifecycle.md` §2/§4 · `ContainerCacheSweepTest` |
| D-container-24 | 2026-11-07 | container | **宿主运行兼容不改变原模组准入**：不为女仆背包放行活魂符；修改第三方机制须有独立用户需求 | 运行接入不等于准入放宽 | 生效 | | [女仆联动定案](tech/living-maid-tech.md#22-定案与否决留痕) |
| D-container-25 | 2026-11-12 | container | **实体宿主自身锚点不设门**：容器在世界里的位置是自己的物理事实（方块位置 / 实体所在），功能直接用——活工具从实体眼睛位置回放、活水车向实体脚下方块注应力（掉落物同判）、活信标实体开光（buff 中心 = 实体位置、光束锚点 = 宿主顶面，A2 批同日实装）。`host_anchor.*` 四开关范围不变，只门物品形态**借**宿主锚点（D-container-16）。口径一句话：自己的位置直接用，借来的位置才要开关 | 原先实体容器不重放/不开光是保守默认，不是拍板；生物容器实现活物品功能逻辑是正常行为（用户 2026-11-12 定）。实体锚点走 `getAnchor()` 非 null ⇒ 各 `effectiveAnchor` 开关本就够不到，无需改门 | 生效 | | `tech/living-tool-tech.md` §2.3 · `tech/living-water-wheel-tech.md` §4.5 · `tech/living-beacon-tech.md` §0 |
| D-container-26 | 2026-11-13 | container | **实体容器（`entity_<uuid>`）的 viewer 判定按宿主实体身份，不按位置**：从键解出实体 UUID、按 UUID 从玩家所在 `ServerLevel` 取宿主，再用 `EntityContainers.menuPhysicalSlot` 逐槽确认「菜单里真有它的存储格」。流体轨与运行时轨共用 `ContainerViewers.of`，一次改两条轨 | 位置不是实体身份：实体每 tick 移动、且多个实体可共格。真机（2026-11-13）女仆坐在箱船上时，女仆背包的流体快照被派给正在看箱船界面的玩家 ⇒ 客户端单份 `getChestLike()` 按槽号把水画到箱船槽上，而女仆自己的界面不渲染。与 `syncWorldContainer` 已用的实体身份口径同源；**不给位置匹配加「保底覆盖」**，那是给错误口径打补丁 | 生效 | | `tech/living-fluid-tech.md` §7 · `system-design/container-boundary.md` I-C5 · `ContainerViewersTest` |
| D-container-27 | 2026-11-14 | container | ~~**GUI 自绘叠加层统一自抬 Z（`pose.setIdentity()` 之后 `translate(0,0,400)`），只抬 Z 不动 XY**~~ **绝对 Z 口径已被 D-render-02 翻转**：绝对 400 高过光标物品（基座+382）⇒ 普通界面光标物品被流体贴图挡住。起因记录（TLM 基座抬走 ⇒ Z=0 被深度剔除）仍有效，修正方向见新决策 | 真机：TLM 女仆 GUI 的 `renderBg` 有一次 `translate(0,0,200)` 未配对 `popPose` ⇒ 后续内容全在 Z≥200，Foreground 触发时深度测试开着（诊断 `depth=true`）⇒ Z=0 的流体覆盖层被深度剔除，表现为「服务端发包正常、客户端 out=2、渲染指令都发了却完全看不见」。只抬 Z 保持绝对坐标口径，其它界面零变化 | 已被取代 | → D-render-02 | `tech/living-fluid-tech.md` §7 · `client/render/GuiOverlays`（与 D-container-26 同一次女仆 GUI 排查的两段，互不取代） |
| D-container-28 | 2026-11-18 | container | **分层基线里的已存在违规是「已接受的债」，不是待修清单**：只允许收紧（`--update-baseline` 即显式接受新增），不为「消数字」搬迁接口；重访条件 = 第三方需在不依赖 `living/container` 的前提下实现 `LivingItemFunction`，或 `living/api` 需独立分发 | 当前 5 对 / 11 条（`api→container` 4 · `container→transfer` 3 · `container→components` 2 · `api→components` 1 · `container→debug` 1）集中在 `LivingItemFunction` / `HasContainerData` 直接暴露 `ContainerContext`；上移能力接口要改全部实现与调用点，收益仅是分层数字。且 `living/api` / `living/container` 都已是对外契约包（`api-contract.md` §1.2）——「契约依赖基础」在对外语义上不是错误，只是层号顺序的代价 | 生效 | | `system-design/api-contract.md` §1.2 · `system-design/living-item-infrastructure.md` §1.2.1 |
| D-container-29 | 2026-11-18 | container | **transform 的 true 仅代表槽位当前处于期望态（含 fn 原样返回 / 槽位已被改成期望态两种 no-op）；凭 true 结算「本次完成了加工」的调用方须在 fn 内自证输入匹配** —— 补契约文字，布尔签名不变；三态返回（CHANGED / UNCHANGED / REFUSED）挂起，出现第二个结算型调用方时重议 | 2026-11-18 审计全部 4 个调用方：熔炉 consumeFuel（空桶燃料值 0 进不了路径）、酿造 doBrew（Complete 要求当拍 canBrew ⇒ 至少一瓶真转化）、酿造残留物（consume 先扣空槽）均被上游闸门兜住，无活 bug；唯去皮 handler 快照→提交有真实时间窗，已用 inputMatched 自证。改签名今天修不掉任何东西，却要付共同原语与全部夹具的全量回归 | 生效 | | `system-design/api-contract.md` §1.7 · `guides/slot-ops.md` §6 · `living/container/ContainerContext.java` |
| D-maid-01 | 2026-11-10 | maid | ~~基础走位等待I秒后必定尝试：初始7，成功−1、玩法失败+1，范围1～49~~ | 确定节奏不够随性 | 已被取代 | → D-maid-02 | [女仆联动 §2.2](tech/living-maid-tech.md#22-定案与否决留痕) |
| D-maid-02 | 2026-11-10 | maid | **I表示平均等待秒数**：每秒以`1/I`概率尝试随机四向，成功−1、玩法失败+1，范围1～49 | 简化状态并保留随机节奏 | 生效 | ← D-maid-01 | [女仆联动 §0/§2.2](tech/living-maid-tech.md#22-定案与否决留痕) |
| D-maid-03 | 2026-11-10 | maid | **活魂符原图抑制按当前容器帧真实栈identity + 原槽位GUI矩阵双匹配走模型层空模型；不按组件/内容签名隐藏副本，不逐第三方screen注入**；其中“carried保持原图”已由D-maid-09、“HUD快捷栏保持原图”已由D-maid-11部分取代 | 覆盖正常物品模型链的第三方容器，同时让配方、复制栈/复制槽及同引用异位置渲染天然退化原图；只按identity会误伤同帧其它GUI控件，稳定签名会误伤同内容的非槽位渲染；非快捷栏HUD仍保持该边界 | 部分取代 | → D-maid-09（真实carried） · D-maid-11（HUD快捷栏） | [女仆联动 §2/§4](tech/living-maid-tech.md#2-宿主与客户端接缝) |
| D-maid-04 | 2026-11-10 | maid | **活塞等更早功能连续搬动活魂符时，可以长期压制其自主走位；不增加公平轮换、挣脱概率或错过机会补偿** | `movedSlots`只防旧扫描冲突，不承诺公平；高频粘性推拉困住魂符是用户认可的有趣机械互动，删失效检查会重新引入空槽/替代物误操作 | 生效 | | [活魂符 §1.1](tech/living-maid-tech.md#11-被动位移与机械压制) · [API §1.3.1](system-design/api-contract.md#131-同拍位移旧扫描失效不提供公平调度) |
| D-maid-05 | 2026-11-10 | maid | ~~随机目标为TLM居家餐允许的非活化食物时，整件作为供品消耗一份、魂符不移动、I按成功−1；待兑现好感+1随`maid_info`保存，释放入世后才经TLM原生管理器兑现~~ 食物分支（"站着吃"不移动）已被 D-maid-06 翻转为"吃一份并换位进入"；pending 存储与释放入世后经TLM原生管理器兑现的机制不变 | ~~同左~~ | 部分取代 | → D-maid-06 | [女仆联动 §1.2](tech/living-maid-tech.md#12-居家餐供品换位与待兑现好感) |
| D-maid-06 | 2026-11-12 | maid | **活魂符第三动词 = 换位：非活化普通物品与魂符整栈互换（女仆进入目标槽、对方整栈来到原槽），居家餐改为"吃一份并换位进入"，活化物品挡路；换位与吃+换位均按成功I−1；新增`swap`槽位原语（`canFullyReceive`配套预检、验证式原子、逆操作=再swap）** | 交换比推挤简单（无三格关系/无合并/无边缘失败）且布局侵蚀温和（互换非单向挤压）；`move`家族以"目标可容纳"为前提表达不了双非空互换；"站着吃"与"走"互斥破坏碰撞动词统一性 | 生效 | ← D-maid-05（食物分支） | [女仆联动 §0/§1.2](tech/living-maid-tech.md#12-居家餐供品换位与待兑现好感) · [slot-ops §2/§3](guides/slot-ops.md) |
| D-maid-07 | 2026-11-12 | maid | **空光标右键活魂符 toggle 坐下/起身；坐下时行动尝试直接跳过（I不变），被动位移照常且坐姿随物品保持；sitting是owned组件，取消活化清理；不写入`maid_info`，不影响释放出的真实女仆** | 给活生物物品补最基本的直接互动语言，并以"停车"低成本满足位置控制；坐下不是钉住，不能破坏D-maid-04机械压制；复用TLM公开`sitting`标志与原坐姿动画链，不造姿势/AI | 生效 | | [女仆联动 §0/§2](tech/living-maid-tech.md#0-玩法定义) |
| D-maid-08 | 2026-11-12 | maid | **活魂符女仆预览缩放采用仅TLM存在时注册的独立CLIENT配置`living_item-tlm-client.toml`，键`soul_slab.preview_model_scale_multiplier`默认1.25（范围0.25～4.0；1.0旧尺寸），乘在TLM模型自身`render_item_scale`之外并热重载** | 纯本机视觉偏好不应放SERVER/COMMON；独立联动文件避免未装TLM时出现死配置，也给后续TLM视觉选项留归属；乘法保留模型作者校准，绝对值替换会抹掉不同模型差异 | 生效 | | [女仆联动 §2](tech/living-maid-tech.md#2-宿主与客户端接缝) |
| D-maid-09 | 2026-11-12 | maid | **真实`menu.getCarried()`上的活魂符继续显示同一预览女仆并保留演出身份；只在`renderFloatingItem`模型调用处按真实引用+矩阵握手，触屏dragging、分堆/quick-craft副本、snapback及其它复制绘制保持原图** | 拿起/放回是高频容器互动，退回魂符图标会打断活生物身份；复用D-maid-03握手比另建光标渲染体系更窄，严格排除临时副本才能保留原版预测与回弹语义 | 生效 | ← D-maid-03（carried边界） | [女仆联动 §0/§2](tech/living-maid-tech.md#2-宿主与客户端接缝) |
| D-maid-10 | 2026-11-12 | maid | **活魂符预览恢复个人`SoundFreq`、采用Mob式待机节奏与查看者环境语音；投喂确认用`MAID_ITEM_GET`+吃声，坐起同步边沿与可见槽→真实carried迁移用普通回应；单枚仲裁、多枚不全局互斥** | 语音应服从女仆已有个人设置并与真实女仆节奏同源；互动事件有明确语义且多枚回应是期望的群体感，界面级全局冷却会错误串联独立女仆 | 生效 | | [女仆联动 §0/§2](tech/living-maid-tech.md#2-宿主与客户端接缝) |
| D-maid-11 | 2026-11-13 | maid | **活魂符预览覆盖容器真实槽、真实carried与本地玩家HUD九格快捷栏/副手；唯一匹配时三表面复用当前世界/玩家内同一实例，跨表面只settle；所有可见HUD实例完整沿用D-maid-10且不加选中槽限制/共享节流；其它HUD、配方、复制绘制、世界与手持保持原图** | 可见表面切换不应打断活生物身份；只认原版真实玩家槽、seed槽号、栈identity与实际矩阵可避免误伤副本；十枚是极少数场景，不为假设性能问题改变语音或模型玩法 | 生效 | ← D-maid-03（HUD原图边界） | [女仆联动 §0/§2/§4](tech/living-maid-tech.md#2-宿主与客户端接缝) |
| D-open-01 | 2026-09-28 | open | **对外授权 = LGPL-3.0 附加 classpath 例外**（Q1 拍板）：例外文本在 `LICENSE.txt` 末尾（GNU LGPL v3 §7 additional permission）——依赖本库的 mod/addon **可任意授权（含闭源）**；修改库本体仍须 LGPL。SPDX 无此例外标准标识符，自动化工具仍用 `LGPL-3.0-or-later`（已注明，不编造） | 排除「addon 被迫整体 LGPL」的兼容门槛，又不放弃本体 copyleft；README 双语徽标 + 第三方须知已同步 | 生效 | | `buffer/open-plan.md` §3 Q1 · `LICENSE.txt` · `../NOTICE.md` |
| D-gui-01 | 2026-11-15 | gui | **菜单身份、动作访问、存取能力与玩法条件分开**：GUI动作统一精确菜单ID/双槽号；状态权限不能用提取/插入结果代答，来源认领后的拒绝/未知/异常不回落；候选范围只读，授权前不改光标/容器，自动tick不绑定查看者 | 精妙空槽取不出物品被误当禁止点火；同号槽回退与创造光标提前覆盖使身份/拒绝边界不可靠 | 生效 | | [GUI交互 §1.1](system-design/gui-interaction-system.md#11-身份访问能力与玩法条件) |
| D-portal-01 | 2026-11-14 | portal | **活地狱门是容器级组合结构，不归单件活黑曜石；活流体/活物品/无可用位置使对应整门熄灭，恢复不复燃；真实宿主借位由portal配置控制** | 用户确定脆弱门语义，否决流体共存、框材认主与点击玩家位置兜底；复用现有容器身份/持久化/宿主位置机制 | 生效 | | [活地狱门 §0/§2](tech/living-nether-portal-tech.md) |
| D-portal-02 | 2026-12-15 | portal | **点火 / 物品过门不限维度；玩家目的地沿原版三元（下界→主世界，其余→下界），不做本维往返或维度配对** | 初版照搬原版两维互跳，并在点火 / 过门两道闸额外收窄成 OW/下界白名单，非 OW/下界直接拒绝；核查原版源码：打火石点火本不查维度，非 OW/下界是导向下界而非拒绝。对齐原版链路，删三处硬编码白名单；回程仍走原版世界门网络，不保证回原维度 | 生效 | ← D-portal-01 | [活地狱门 §0 边界](tech/living-nether-portal-tech.md) |
| D-render-01 | 2026-10-26 | render | **状态段不设每 N tick 保底覆盖；广播条目身份用容器键，不用 `BlockPos`** | 比较单位 = 发送单位；容器形态无唯一坐标 | 生效 | | `tech/living-tool-tech.md` §11.5 定案记录 |
| D-render-02 | 2026-11-14 | render | **容器界面自绘叠加层 Z 收口统一协议 `client/render/GuiOverlays`，禁止手选绝对 Z**：Foreground 覆盖层走 `paintOverContent`（捕获事件位姿基座 `m32()` + 350 + 禁深度测试，全族：流体 / 门面 / 地图 / HUD / 种植提示）；槽内实体走 `paintSlotLevel`（基座 +275，全族：活塞伸缩 / 生长槽大图）；IItemDecorator 族不动（继承槽位位姿自抬 ≤200 ⇒ 净 ≤+300）。基座随界面浮动（TLM `renderBg` 未配对 +200）⇒ 只有相对位稳定。Z 梯子与两条不变量见 `GuiOverlays` 类注释 | 同日两连真机：绝对 Z=0 被 TLM 内容深度剔除（`D-container-27` 起因）→ 修成绝对 Z=400 后又高过光标物品（基座+382）⇒ 挡光标。历史共三次 Z 事故（含 2026-09 活耕地 z=300 才可见），病根都是手选绝对 Z ⇒ 收口成协议后正确性只依赖「Foreground 之后原版只画光标物品/tooltip」这一条与界面无关的事实 | 生效 | ← D-container-27 | `client/render/GuiOverlays` · `tech/living-fluid-tech.md` §7 · `guides/living-item-design-template.md` 反馈表 |
| D-battle-01 | 2026-11-21 | battle | **大战僵尸的单位是「活物品的化身」，不是槽位的化身**：棋子 = 一栈已部署活物品（槽位定位置、count 定层数/血量/高度、组件定能力、桥实体只是身体）；整栈移动/换位 = 同一枚棋子换位（战损与状态跟随），拿出容器 = 撤子（无阵亡结算），敌军啃光 = 真消耗（count=0 物品消失） | 用户 2026-11-12 拍板「摆弄棋盘上的棋子，千里之外的战场随之变动」；槽位化身会让换槽洗掉战损、拿走放下变免费重铸 | 生效 | | [buffer/活物品大战僵尸.md](buffer/活物品大战僵尸.md) §2/§4.2 · `ReconcilePlan` move 识别 |
| D-battle-02 | 2026-11-21 | battle | **战局容器 GUI 的「摄像头」= 实体快照 + 事件流广播重演，不是画面投送**：地形由客户端确定性重建（无需区块下发协议）；敌军/弹射物走快照通道（4 tick + 客户端插值）；挥臂/爆炸/死亡走白名单事件流（五重圈定：战区 AABB / 战局成员 / 白名单枚举 / 预算丢弃 / 仅观众），fire-and-forget 无存储。~~真区块镜像~~已否决：`ClientChunkCache` 定长窗口（≤35 区块）存不下远端区块（收包即丢弃 `ClientChunkCache.java:111-113`）；~~Sable 客户端镜像~~不取：Sable 的镜像靠玩家真实在场（骑艇时坐标在地块园），不解决场外视口，且其 renderLevel/实体渲染注入点与本模组排他注入器禁令（R5）冲突 | 用户 2026-11-21 拍板「相当于放个摄像头在场地，容器里播放」；原版联机的远程动画本就是快照+事件重演，同机制成本常数级；演出不背真相（§4.4 三约束）沿用 | 生效 | | `ClientChunkCache.java:111-113` · `buffer/活物品大战僵尸.md` §6 修正 · `BattleSnapshotPacket` |
| D-battle-03 | 2026-11-21 | battle | **战中已部署棋子整栈锁定**：只允许整栈移动/换位/撤回，不允许普通拆分/合并（锁定本质是 UX 约定走 GUI 拦截；非 GUI 路径拆出的每栈各自成棋子，化身逻辑天然兜底，不产生战损账目事故） | count 同时承担层数/血量/高度，战中拆分 = 一堵墙裂变两堵，战损归属随之歧义；准备阶段自由分堆、开战即锁定 | 生效 | | 用户 2026-11-12 拍板「可以」 · [buffer/活物品大战僵尸.md](buffer/活物品大战僵尸.md) |
| D-battle-05 | 2026-11-22 | battle | **自由围猎取代车道行军**：怪不锁车道、不设行军方向，全场自由索敌（最近棋子）+ 原版寻路逼近；`LaneAdvanceGoal` 删除；行/列之争与方向配置化消解；平台改开阔（无隔断）；战败 = 防线全灭（spike）→ 瓶被啃光（production，瓶=王棋待拍）。位置控制三级范式并存：软引导（索敌，已做）/ 哨兵钳制（production，MobBattle PerimeterGoal）/ 轨道硬控（可选，石磨每 tick moveTo，AI 架空、boss 兼容） | 用户 2026-11-22 拍板"完全不必像 PvZ 那样限制怪物，玩法完全可以自由自在"；调阵=改变怪的注意力分配，策略深度更高且与 D-battle-01 化身模型完全契合；MobBattle（只换索敌全保留原 AI）与 KaleidoscopeCookery 石磨（每 tick moveTo 硬控含 boss）两生产模组印证路线 | 生效 | | [buffer/活物品大战僵尸.md](buffer/活物品大战僵尸.md) §4.3/§7/§11 · `BattleLaneAI` · `BridgeTargetingGoal` |
| D-battle-06 | 2026-11-22 | battle | **无战败：活不祥之瓶生命周期**——玩法 = 瓶的功能逻辑，瓶 = 存档介质+难度旋钮+金库，容器 = 现场（两层真相同构 D-container-19）：进度/波次/奖励账本存瓶组件（随瓶迁移、取消活化清空）；运行态（桥/敌军名册）per-容器 per-瓶键 ephemeral；**瓶被吃光 = 该战场消失，无失败判定**；多堆瓶 = 多战场重叠（per-瓶战局，怪打瓶身份+色粒区分，索敌共享棋子，难度自然叠加）；堆叠数 = 难度（数据包 JSON 映射）且瓶被啃掉层 ⇒ 难度同步降（动态难度，拍为特性）；激活暂定仅方块容器；瓶移动/容器破坏 = 清场不清进度 | 用户 2026-11-22 生命周期四点设想 + 注释拍板（"该玩法恐怕没有所谓的战败…活不祥之瓶被吃光后战场消失""多战场重叠…完全可以""啃一层就降点难度"）；实测"箱破场不消"由此闭合； MobBattle 队伍色先例 | 生效 | | [buffer/活物品大战僵尸.md](buffer/活物品大战僵尸.md) §4.1 |
| D-battle-07 | 2026-11-22 | battle | **奖励 = 瓶的数据（账本式）**：击杀即记账（kill 记录挂瓶组件，"只存有什么，不硬存多少"），结算 = 账本 × 堆叠数出奖励；**清理与奖励分离**（掉落物照刷、定期清扫纯性能保洁不碰账本）；**瓶亡账亡**（陪葬的是结算权非实物）；该瓶全部波次清完 ⇒ **瓶全部消耗** + 奖励发放（掉落 + 经验瓶 + 自定义数据包奖励 + 瓶本身可入奖励表 = 瓶经济闭环）；⏳ 结算乘数（当前/击杀时堆叠）与具体奖励机制挂账待用户想法 | 用户 2026-11-22 注释拍板（"奖励不能硬存，只存有什么，具体多少依据堆叠数，把清理和奖励分开""奖励是活不祥之瓶的数据""我倾向全部消耗，但不祥之瓶可以作为奖励的一部分"） | 生效 | | [buffer/活物品大战僵尸.md](buffer/活物品大战僵尸.md) §4.1.1 |
| D-battle-04 | 2026-11-22 | battle | **当前层战损写物品组件 `living_item:battle_damage`（随棋子走）**，~~战损不写组件~~旧口径作废：拿起放下/换槽不洗伤（D-battle-01 化身口径的直接落实）；战局边界（建局/清场/战败）全容器扫槽清零；战损不挂 owned 集（战局功能 canApply=false 不认领物品），取消活化残留为哑组件（无行为，alpha 可容忍）。单件血量 = 硬度×10（负硬度按 50 档、非方块 20），溢出伤害整层下滚、掉满全灭（`BattleMath` 纯函数） | 整栈锁定（D-battle-03）消解了旧口径"受伤≠满血不能堆叠"的顾虑；战局数据按部署 ID 键控需要跨拿起身份追踪，组件天然随栈；战败=波次重置时全清，战损只活在战局内 | 生效 | | [buffer/活物品大战僵尸.md](buffer/活物品大战僵尸.md) §4.2/§11 · `BattleMath` · `BattleComponents` |
| D-container-30 | 2026-10-21 | container | **接第三方钩子先日志确认「注入成功 + 数据走到哪一步」，再谈修法** —— 不要因「代码写了 Mixin 就该生效」跳过验证 | 精妙背包双向交接真凶是「放置侧不走标准事件路径」，而 `libs/` 只有源码快照无 jar ⇒ 注入点从未在运行环境验证；靠真机三处埋点日志才定位。与 D-container-12（挂载时机 / 双向交接）配套：那条定「挂哪」，本条定「挂完先验证再修」 | 生效 | | `system-design/container-boundary.md` I-C9 · `archive/changelog.md` 2026-10-21 节 |
| D-doc-12 | 2026-11-21 | doc | **文档核查两条铁律：①「概括写法不可当真名照抄」；②「判错字 vs 术语先查 glossary + 词源」** —— 核对比对里 `isWaxedXxx` / `anyOfSlot` / `锈蚟级` 这类写法，必须先读源码/glossary 确认，不能凭出现次数或单篇文档自洽表述下结论 | ① `isWaxedXxx` 是概括占位非真实方法（被 doc_check 第 9 项拦下）；`anyOfSlot` 两核对员说法冲突，读代码裁决为 `anyInputOfSlot`。② 「锈蚟」曾两度误判为专有术语，实为起源提交手误扩散（glossary 只有「锈蚀级/氧化级」）；根因都是「只看单处自述就断定」 | 生效 | | `README.md` §7.2 · `guides/code-map.md` |

## 6. 边界（诚实说明）

- 本索引**不能**自动发现「javadoc 与代码相反」这类漂移（今天那处就是）—— 那靠代码审查与
  `doc_check.py` 的路径检查；本索引只覆盖「文档 / 注释里的旧口径」。
- 索引自己也会漂移 ⇒ `doc_check.py` 已加一条：**校验「取代关系」双向一致**
  （A 说取代了 B，B 必须说被 A 取代）。
- **回填范围**：只收「已知被翻转过的」+「当前生效的跨领域口径 / 架构归属」。
  逐子系统的实现细节决策留在各技术文档的「定案记录」小节，本索引不收录。

## 7. 与其它文档的关系

| 文档 | 关系 |
|---|---|
| 各技术文档的「定案记录」小节 | **决策正文**（本索引指向它们） |
| `docs/archive/changelog.md` | **发生了什么**（流水账）；决策是**为什么这么定** |
| `docs/README.md` §7.2 | 「翻转后 `grep` 扫旧结论」的通用规则 |
| 本文件 | **跨领域决策视图 + 翻转留痕** |
