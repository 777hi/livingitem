# 待办 / 已知问题

> **性质**：随手记的待办池，**不是**规格文档 —— 也是**全项目待定计划的唯一登记处**
> （2026-10-10 拍板 `D-doc-06`：tech 文档 §0 不再维护「未实现」清单，计划统一到这里）。
> **完成项处理（2026-11-22 改）**：做完就**从本文删除**，不堆积删除线（待办池只放还没做的）。
> 删除前按内容分流：① 一般完成 ⇒ 直接删；② 有「状态跃迁」价值 ⇒ 压成一行进
> `archive/changelog.md`（体例见 `README.md` §4.0）；③ 含**否决 / 教训 / 用户拍板边界**
> 这种代码推不出的 ⇒ 先归位到对应 tech 定案节 / `system-design/`，再删本文正文。
> 判据：删掉它会让谁少看到一处谎言？会 ⇒ 先归位；不会 ⇒ 直接删。
> 未定案设计稿的**正文**放 `docs/buffer/`，这里只放一行 + 指针。

## 目录

- [本轮评估执行队列（2026-11-15 登记）](#本轮评估执行队列2026-11-15-登记)
- [女仆联动（首版及展示用户实测通过，后续与专项核对）](#女仆联动首版及展示用户实测通过后续与专项核对)
- [实体宿主行为兼容（2026-11-12 拍板；批次 A/B/A2 已落地，C 批缓办）](#实体宿主行为兼容2026-11-12-拍板批次-aba2-已落地c-批缓办)
- [审查整改（2026-10-29）](#审查整改2026-10-29)
- [框架演进：容器、附属、战场与移植](#框架演进)
- [框架层待办（2026-11-10 按代码实测登记）](#框架层待办2026-11-10-按代码实测登记)
- [文档系统维护（2026-11-22 登记）](#文档系统维护2026-11-22-登记)
- [活信标 · 游玩实测（2026-10-18 收尾时挂起）](#活信标--游玩实测2026-10-18-收尾时挂起)
- [配方书活箱子标签页 · 游玩实测（2026-10-29 重构收尾挂起）](#配方书活箱子标签页--游玩实测2026-10-29-重构收尾挂起)
- [性能（2026-10-03 盘点）](#性能2026-10-03-盘点)
- [活地狱门 · 组合结构玩法（设计探讨）](#活地狱门--组合结构玩法设计探讨)
- [活流体（流体侧挂起项 —— 原 idea.md 任务队列 2026-10-08 已蒸馏进 tech/archive，本节为现行台账）](#活流体流体侧挂起项--原-ideamd-任务队列-2026-10-08-已蒸馏进-techarchive本节为现行台账)
- [活海绵（2026-11-05 游玩反馈与源码核查 · 修复与验收状态逐项标注）](#活海绵2026-11-05-游玩反馈与源码核查--修复与验收状态逐项标注)
- [活水车](#活水车)
- [红电（2026-10-10 自 `living-power-tech.md` §0 迁入，需求池统一 D-doc-06）](#红电2026-10-10-自-living-power-techmd-0-迁入需求池统一-d-doc-06)
- [活红石 / 活铜（2026-10-10 自 tech §0 迁入，D-doc-06）](#活红石--活铜2026-10-10-自-tech-0-迁入d-doc-06)
- [物品传输（跨子系统，2026-10-31 记 · 未排期）](#物品传输跨子系统2026-10-31-记--未排期)
- [旁观模式（2026-12-10 源码排查，暂缓）](#旁观模式2026-12-10-源码排查暂缓)
- [容器边界（2026-10-10 记 · 2026-10-18/19 立项并完成主体）](#容器边界2026-10-10-记--2026-10-1819-立项并完成主体)
- [活武器（2026-10-10 自 `living-weapon-tech.md` §0/§9 迁入，D-doc-06）](#活武器2026-10-10-自-living-weapon-techmd-09-迁入d-doc-06)
- [活TNT（2026-10-13 记）](#活tnt2026-10-13-记)
- [GUI 交互（2026-10-31 自 gui-interaction-redesign.md 收口登记，D-doc-06）](#gui-交互2026-10-31-自-gui-interaction-redesignmd-收口登记d-doc-06)
- [渲染态广播 · 后续验证（三步已收口，见 D-render-01）](#渲染态广播--后续验证三步已收口见-d-render-01)
- [2026-10-27 审查后续 · 代码与文档口径对齐](#2026-10-27-审查后续--代码与文档口径对齐)
- [活工具 · 系列扩展（2026-10-31 清点登记，D-doc-06）](#活工具--系列扩展2026-10-31-清点登记d-doc-06)
- [活工具 / 活背包 · 2026-10-27 全项目审查挂起项（P3，未定先后）](#活工具--活背包--2026-10-27-全项目审查挂起项p3未定先后)
- [活耕地 · 取消活化返还（待做）](#活耕地--取消活化返还待做)
- [活树苗 / 活耕地 · 产出槽预览渲染（2026-12-01 记，与活耕地一起探讨）](#活树苗--活耕地--产出槽预览渲染2026-12-01-记与活耕地一起探讨)
- [活树苗 · 第三方兼容的三堵墙（2026-12-02 收口）](#活树苗--第三方兼容的三堵墙2026-12-02-收口)
- [活甘蔗 / 活仙人掌（柱形作物，主体已落地）](#活甘蔗--活仙人掌柱形作物主体已落地)
- [图标派生化 · 全模组推广（2026-12-01 记，2026-12-02 活树苗改走装饰器）](#图标派生化--全模组推广2026-12-01-记2026-12-02-活树苗改走装饰器)
- [未来活物品（2026-10-04 用户提出，功能池）](#未来活物品2026-10-04-用户提出功能池)

---

## 本轮评估执行队列（2026-11-15 登记）

> **性质**：工作层执行队列，不是新规格，也不复制机制正文。状态用 ⏳ 待办 / 🟢 进行中 / ✅ 完成 / ⏸ 暂缓（不占队首）；**每次只从队首取一项**，一个批次做完、全量测试与门禁绿、文档同步后再取下一项；**完成即按头部三分法从本文删除**（Q1~Q6 已全部完成，仅作历史留痕暂留，见各行）。
> **当前队首**：暂空，待下轮选择；Q4b 仍暂缓且不占队首（Q4a 已于 2026-11-18 完成）。Q5/Q6 已按 2026-11-17 用户整体反馈结案；涉及代码口径变化的后续批次，完成判据统一包含 `./gradlew test --rerun`、CI 同款门禁和对应 tech / system-design 文档同步。

1. ✅ **Q1 大箱相位文档结案** —— ~~待办~~ ✅ 已结案（2026-11-15）：旧结论「未修」改为 A6 已修 + 指针；稳定层补规则，真机证据沿用 2026-10-28 A6 复验的「红电重新锁相、拆半前相位布局不作数」。
   - 留痕：`PhaseDataMigration.clearPhaseOnChestSplit` / `ContainerDrops.otherChestHalf` / `PhaseDataMigrationChestSplitTest` / `tech/living-power-tech.md` §0 规则 12；archive 与 buffer 的历史描述按规约保留，**未改生产代码**。
   - 实机：既有 A6 真机复验已覆盖双箱拆半后的红电重锁；本轮未另起客户端，「多相电力 + 分两次破坏两半」不再单列为未修 bug，后续出现实际反例再按新 bug 立项。

3. ✅ **Q3 管道性能基准** —— ~~待办~~ ✅ 已完成（2026-11-15）：新增 `ContainerPipelinePerfTest`（`@Tag("perf")`，默认排除），量完整 `processContext` 管道；**未改 `src/main` 的 tick 逻辑**。
   - 基线（本机 FML / JDK 21.0.11，10k 容器 × 54 槽，每拍中位）：空容器 **9.31 ms**、普通 **11.07 ms**、复杂 **39.63 ms**；每容器每拍 0.93 / 1.11 / 3.96 µs，1k / 5k / 10k 三档线性度好；P90 @10k 为 9.67 / 11.89 / 48.20 ms。
   - 结论：三个自维持功能（`living_redstone` / `living_nether_portal` / `living_fluid`）每容器每拍各跑一次，空容器也不例外 ⇒ 早退上限约 9 ms/拍；但复杂场景 39.63 ms/拍 的增量集中在 `container_data`（10k 稳态 avg 1.3 µs vs 空场景 0.2 µs）⇒ **Q4 不能只做早退**，收益取决于真实存档的空容器占比。按 50 ms/tick 粗算，10k 复杂容器已占约 79%，且未计外层。
   - 留痕：落盘 `build/minecraft-junit/build/_perf_pipeline.txt`；分阶段见同轮 `[Phases]` 日志；入口与口径见 `docs/guides/unit-testing.md`「管道性能基准（Q3）」；`docs/reference/test-map.md` 已登记测试类；`living-item-infrastructure.md` §8.2 补指针。
   - 边界：单测无真实 `Level` / BE / 玩家列表，量不到 L4 外层；依赖 `level.isClientSide` 的领域功能（活漏斗）未纳入，复杂场景只用 `tick` 为空实现的活红石粉。数字只用于同环境前后比较，**不能宣称真机 MSPT**。（快照命中率计数器已随 Q2 补齐，此边界不再是缺口。）
   - 口径（2026-11-15 定）：**性能基准是仪表盘读数，不设 tick 预算阈值、不需要约定数值**；Q4 及后续优化一律按「同环境 / 同口径 / 优化前后对比」判定，真机开销另由专用服务端实测留痕。（2026-11-17 注：Q2 落地后基线已重测，见 `unit-testing.md` Q3 节 2026-11-17/18 读数；2026-11-15 的 9.31 / 11.07 / 39.63 为 **Q2 前历史读数**。）

6. ✅ **Q6 流体组件值不可变化** —— ~~代码已接线，待实机验收~~ ✅ 已结案（2026-11-17）：用户反馈本轮既定验收均正常；未逐项说明的容器变体与操作组合不外推为单独证据。原 `CONTAINER_FLUID_DATA_ITEM` 存可变 `ContainerFluidData`（无 equals/hashCode），违反组件值语义，现已改为不可变值。
   - 已接线（2026-11-16）：组件值改为不可变 record `FluidSourcesSnapshot`（与 `PhaseSnapshot` 同构），条目定义抽成共享 `FluidSourceEntry`（字段名 `slot`/`fluid` 不变 ⇒ NBT 形状零迁移）；组件按口径成对声明 persistent + networkSynchronized；`moveOut` 写 `captureSources()` 快照、`moveIn` 走 `fromSnapshot` 每次建全新运行时对象（创造多次放置互不污染）；`ContainerFluidData.snapshot()` 零调用已删。
   - 自动回归入口：`FluidSourcesSnapshotTest`（真 set 不抛校验异常 / 值判等 / CODEC 形状 / 往返 / 独立性 / 未知 id / 端到端守恒）+ `ContainerDataMigrationTest`；关键守卫已做负向验证。
   - 真机验收范围沿用原清单：contentRetaining 三容器破坏→放置、GUI 拖拽、创造连续放置；整体反馈正常，不拆成逐组合证据。
   - 不做：不为旧存档引入迁移逻辑；不改 BE/Player 附件；不顺手修 3.3 末尾的 `getFlows()` 注释债。

> **暂缓区（不进当前队列）**：GameTest / 专用服务端与客户端启动烟测、落盘 version 字段与可选依赖上界、玩家上手说明与进度设计。它们属于 1.0 或产品拍板项，等 Q1~Q6 清完再按真实触发条件排期。

## 女仆联动（首版及展示用户实测通过，后续与专项核对）

1. **展示验收** —— ~~无槽裁剪、四向身体、有限头部追光标待验~~ ✅ 用户反馈效果都很好（2026-11-08）；当时接受的关界面/取起重建回正已由D-maid-09/11翻转为跨carried/HUD复用实例并settle回正。原生待机/走路/语音已确认。
   反馈范围及特殊模型、启动/生命周期组合核对入口见[living-maid-tech.md §4](tech/living-maid-tech.md#4-验证状态与已知边界)。
2. **图片气泡验收** —— ~~最小图片气泡实机待验~~ ✅ 用户反馈“实测正常”（2026-11-09）。配置、PNG/GIF、清理及特殊模型未逐项确认的覆盖范围见[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)。
3. **后续互动** —— 基础走位已改为每秒`1/I`概率自适应；~~随机目标为非活化居家餐时投喂并永久增加好感~~ ✅ 已实现（2026-11-10：供品整件消失、pending随快照、释放后TLM原生兑现）。手持食物吸引/光标方向偏置、状态文字/颜文字/聊天内容、槽位物品寻路、饱食度消费、经验奖励及INIT原地生成仍未实现、未排期。
4. **兼容专项边界** —— 末影背包多宿主反馈、第三方自绘界面及宿主附件收存交接仍按[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)核对，不要求保留已兑现的设计稿。
5. **模型层接缝验收** —— ~~新接缝核心路线待验~~ ✅ 用户反馈“实测效果很好”，且原先不显示的容器现已能显示女仆（2026-11-10）；容器槽核心路线已确认。HUD九格/副手与关界面连续身份、配方/复制槽/异常回退等组合继续按[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)核对。
6. **换位玩法** —— ~~已拍板未实施~~ ✅ 已实装（2026-11-12：`swap` 槽位原语 + 碰撞表接入，食物翻转"吃一份并换位进入"，活物品挡路，被动位移不触发；D-maid-06）；~~核心链路实机待验~~ ✅ 用户反馈"基本功能逻辑正常"（2026-11-12）。食物堆逐份消耗、活塞压制、超大堆叠等未逐项组合见[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)；"手持食物吸引"已被用户否决（2026-11-12）。
7. **坐下互动** —— ~~已拍板未实施~~ ✅ 已实装（2026-11-12：空光标右键toggle；坐下跳过行动、I不变；被动位移保持坐姿；owned组件；预览复用TLM坐姿；tooltip休息行，D-maid-07）。实机核对右键拦截、Gecko/Bedrock坐姿、YSM响应及活塞推走保持坐姿，见[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)。
8. **光标预览与语音互动** —— ~~真实carried退回魂符图标、个人语音频率未恢复、待机固定10～30秒~~ ✅ 已实装（2026-11-12：槽↔真实carried延续同一预览，触屏/分堆/quick-craft/snapback保原图；个人`SoundFreq`、Mob式环境待机、拿起/坐起回应、投喂`MAID_ITEM_GET`，D-maid-09/10）。实机组合见[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)。
9. **HUD快捷栏连续预览** —— ~~HUD九格/副手退回魂符、关容器必重建~~ ✅ 已实装（2026-11-13：原版HUD真实槽短token握手；GUI槽↔carried↔HUD同一实例，跨表面settle；全部可见HUD女仆完整沿用D-maid-10，不限选中槽、不共享节流，D-maid-11）。待实机核对十枚、pop/数量/耐久/decorator、冷却、聊天/F1、第三方HUD与真实性能，见[技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)；旁观核对见[旁观模式](#旁观模式2026-12-10-源码排查暂缓)。
10. 🚫 **女仆 GUI 里活按钮缺失（不做，2026-11-17 用户否决）** —— 已知原因是 TLM `AbstractMaidContainerGui.init()` 在 `super.init()` **之后**调用 `clearWidgets()`，清掉 `AbstractContainerScreenMixin` 刚添加的 `LivingButton`；保持该界面不显示活按钮，不新增 TLM 专用挂载时机或事件接线。与流体渲染无关（那次根因是 Z，见 `D-container-27`）。

11. **预览平滑后续杠杆（2026-11-14）** —— 用户反馈箱内数十枚魂符不稳滑，本轮分配优化已做（渲染缓冲静态复用、快照按栈引用缓存、好感观察按同步边沿、匹配首同引用跳过深比较，见 changelog 2026-11-14 与 [技术文档 §4](tech/living-maid-tech.md#4-验证状态与已知边界)）；优化后实测若仍卡顿，下一杠杆：逐 maid 的 GL 状态查询（renderOne 每帧 5 次 GL 读）与 `graphics.flush()` 合并、不可见或滚动出视野预览的绘制裁剪。均不改玩法判定。

## 实体宿主行为兼容（2026-11-12 拍板；批次 A/B/A2 已落地，C 批缓办）

拍板记录与理由见 [decisions.md](archive/decisions.md) D-container-25（自己的位置直接用，借来的位置才要开关）；各子系统口径已归位 [活工具](tech/living-tool-tech.md) §2.3 · [活水车](tech/living-water-wheel-tech.md) §4.5 · [活信标](tech/living-beacon-tech.md) §0 · [活武器](tech/living-weapon-tech.md) §0。
1. **A2 批：活信标实体开光** —— ~~buff + 光束 + 联机同步待做~~ ✅ 已实装（2026-11-12：buff 中心 = 实体位置、光束锚点 = 宿主顶面、`BeaconEntityHostSync` 联机通道；三宿主完整）。规则见 [信标 §0](tech/living-beacon-tech.md#0-玩法定义)。
2. **C 批（缓办，宿主特有）** —— 辅助挖掘的宿主侧语义（女仆瞬时破坏无玩家式加速面；唯一真实缝 = 女仆掉落判定 tool 传 EMPTY 的「正确工具掉落补位」，属 TLM 定制联动）；射线微调 followBody 映射实体头转角；红石世界互通实体化（「移动红石塔」单独立项）。设计稿 §3。
3. **实体宿主辅助收集展开一层活背包** —— 女仆身上活背包里的无记忆武器 / 工具目前**不参与**补刀与背后环（环与补刀同口径只收直接槽位，2026-11-12 定）；玩家路径是展开一层的（`CarriedLivingItems`）。展开需经 `ItemFormLiveViews` 活视图读内容并验证写回语义（组件提交契约 §1.5⑤ 同族风险），缓办。

## 审查整改（2026-10-29）

> 三份审查文档（报告 / 整改计划 / 测试域梳理）已于 2026-11-19 移入 `docs/archive/`，
> 仅作带日期的原始记录，**不再是进度 / 取舍的权威来源**。现行归宿见下方各条。

1. 全项目审查（四路代码审查 + 门禁/构建体检）的问题台账与分批实施步骤见
   [2026-10-29-全项目审查整改计划.md](archive/2026-10-29-全项目审查整改计划.md)（已归档）。
   **进度以本页为准**——
   R 台账已修项落各 tech / changelog；性能待办见[本页性能节](#性能2026-10-03-盘点)。
   M 项实机仅补未覆盖的场景（M-3/5/6/7/9a/b/c，先核对既有记录），条件见[总纲阶段 1.3](buffer/architecture-evolution-roadmap.md)。
2. 测试域专项梳理（测试分布 / 覆盖矩阵 / 接缝与不变量缺口）见
   [2026-10-29-测试域梳理.md](archive/2026-10-29-测试域梳理.md)（已归档）。
   **现行口径**：分层与 known-gap 见 [unit-testing](guides/unit-testing.md)；
   test-map 计数由 `tools/gen_test_map.py` 生成；性能量测见
   [评估队列 Q3](#本轮评估执行队列2026-11-15-登记)。

## 框架演进

> **只看方向与先后**：[总纲 §0](buffer/architecture-evolution-roadmap.md#0-先看这一屏)。以下是待做或待选事项，不表示一次实施全部。

- **容器底层**：见[容器边界](#容器边界2026-10-10-记--2026-10-1819-立项并完成主体)。优先建议核实双箱实际槽段；位移后共享快照的疑点先复现。
- **开放生态**：待选第一条既有联动试拆独立附属，验证注册时序、同物品多功能共存、取消否决与方向寻址；[开放计划 §3–4](buffer/open-plan.md)。
- **活物品大战僵尸**：下一项大型玩法，[投影竞技场设计稿](buffer/活物品大战僵尸.md)。桥实体与棋子对应、战损提交、场次切换及卸载回收留到相应实现阶段另谈，不恢复旧原型作为定案。
- **高版本移植**：战场之后推进，目标版本组合待定；先留[可重复的游戏内验收场景](buffer/architecture-evolution-roadmap.md#3-移植前留什么证据)，不改变 alpha 存档政策。
- **远期设想，不排期：容器向世界投影**。由一种活物品将所在容器的布局映射到世界；一排活黑曜石形成的是实体墙，不放置真实方块。玩家挪动或活活塞推动时投影随动。先保留这个玩法例子，不要求战场实现通用投影引擎；真正立项再讨论哪些映射能复用。

- **遥测客户端推导 / 统一宿主模型 / 协议判据 / per-item 数据纪律** —— 正文
   [framework-evolution-plan.md](buffer/framework-evolution-plan.md)。触发于活信标复盘。
   现状判断：**A（客户端推导）等「第二个内容派生型域」出现才值得做**（今天只有信标一个用户）；
   **B（统一宿主）⏸ 暂缓**（2026-10-18 用户定：等之后的新活物品需要时再做；届时先抽传输内核）；
   **C ✅ 已落地**（2026-10-18：宿主协议化 + 列宽双源对齐 + 守卫测试）；
   **D ✅ 已落地**（2026-10-18 写进设计模板 §1.1-b）。

## 框架层待办（2026-11-10 按代码实测登记）

- **图标声明重构后的客户端烟测**（2026-11-11）：getter 自声明/完整模型 ID 的自动回归不替代实际烘焙；待核四向 GUI、非活/手持/掉落物/展示框回退、箱子特殊渲染、Create 水车与资源重载。玩法保持已验收口径，见 [图标系统](system-design/icon-system.md#4-新增活物品图标)。

> 原对标稿已删；以下条目**以当前代码为准**，不是旧稿「定稿值」的复述。排期与触发门仍以
> [architecture-evolution-roadmap.md](buffer/architecture-evolution-roadmap.md) 为准（D-doc-06）。

1. ⏳ **规则 JSON 挂原版 reload 钩子 / 迁 `data/living_item/`**：4 个规则 JSON 仍在 `assets/living_item/`，`data/living_item/` 不存在；`AddReloadListenerEvent` 全库 0 命中，现靠 `commonSetup` 装载 + 4 个命令 reload。触发门见路线图 §4.5；「非标准 JSON 不被原版解析」须实机验证。
2. ⏳ **落盘结构留 `version` 字段**：4 个配置 JSON 已有；Codec / SavedData（`ContainerFluidData` / `FilterData` / `LearnedLayouts` / `ContainerDataSavedData`）无 version。1.0 前必须在位（路线图 §4.4），alpha 不做旧存档兼容。
5. ⏳ **Q12：分层违规报告是否接进 `doc_check.py`**：CI 现独立跑 `check_layers.py`（`build.yml:56`），`doc_check` 的检查项里没有分层。

## 文档系统维护（2026-11-22 登记）

1. ⏳ **changelog 轮转归档**：`docs/archive/changelog.md` 已 667KB / 89 日期节，是只增不减的流水（README §4「没有归档环节」）。用户定「它可以是文档系统的厕所——AI 写流水不可避免，就指定一个地方」；**触发条件暂不设**（用户 2026-11-22 定，以后再定）。
   届时做法：满足条件的旧节整体迁 `archive/changelog-<年份>.md`，当前 `changelog.md` 只留最近一段 + 一个「哪天在哪份」的索引页（现有 24 处链接均无锚点、只指整文件名，轮转不会断链，但正文里「见 2026-XX-XX 节」的文字会需要索引兜底）。与 archive 层整洁化（同轮发现：README 自述 33 份/801K 已过期，实际 38 份/1.47MB）是同一议题，可合并处理。

2. ✅ **活物品总定义更新**（2026-12-09 落地）：`AGENTS.md` 项目定位段与 `glossary.md` 活物品行统一改为「活物品 = 可携带的玩法载体」载体口径——不按功能来源限定（方块功能 / 物品自身行为 / 容器级结构·网络 / 跨实体联动皆在其列），机制句（容器内自动 tick、DataComponent 持久化跨容器迁移）不变，代表玩法列表补齐四族；glossary 出处改「项目定位」（随 AGENTS.md 现行节名）。顺手对齐活化行：「普通方块物品」→「普通物品」（与同句「任何物品都能活化」一致）。

## 活信标 · 游玩实测（2026-10-18 收尾时挂起）

1. **§6.1 验证清单待游玩对照** —— 用户定「细节问题实际游玩的时候再慢慢反馈」，
   **不设专门测试轮**。清单在 [living-beacon-tech.md](tech/living-beacon-tech.md) §6.1
   （19 条）；2026-10-18 当天已通过实测反馈修掉 11 项（见 changelog 2026-10-18 节），
   未勾项 = 游玩中尚未遇到或尚未反馈的。游玩中发现的问题按惯例落 changelog。

> 底座要求活化已于 2026-12-09 实施（口径见 [信标 §2.4](tech/living-beacon-tech.md#24-金字塔层数--下方一行-9-列的1d-金字塔用户-2026-10-15-晚定)），出池。

## 配方书活箱子标签页 · 游玩实测（2026-10-29 重构收尾挂起）

1. **拆出 mixin 后的游戏内烟测** —— 渲染 / 点击路径单测不可覆盖，重构虽为纯搬移
   （行为零变化，三处历史怪癖原样保留），仍需过一遍：
   打开配方书 → 切活箱子标签（默认仍停原版标签页）→ 网格显示与悬浮提示 →
   搜索（拼音全拼 / 首字母缩写 / 英文 / 空）→ 翻页（页码与首末页禁用态）→
   左键空手取出一组 / Shift 全部取出入背包 → 右键取半组 / Shift 取 1 →
   手持物品左键全部存入 / 右键存 1 → 点击原版标签 / 搜索框外的原版区域自动退出 →
   活箱子物品在合成表显示可制作（材料统计）。
   架构与约束见 [recipe-book-tech.md](tech/common/recipe-book-tech.md)；发现问题按惯例落 changelog。

## 性能（2026-10-03 盘点）

> 前提：设计目标是**大型整合包跑图** —— 容器数量按**上万**估算。
> 「每 tick 每单位一次分配」这类开销在 100 容器时无所谓，在 10000 容器时会累积成主要开销。

- **方块容器 tick 性能治理（专题）**：活跃容器按需算签名、外层诊断和整合包实测，见[专题](buffer/container-tick-performance-governance.md)。

1. ~~**战利品箱子「半忽略」**~~ ✅ 已修 2026-10-30（R-04）——
   发现阶段（`ContainerChunkCache.scanChunkForContainers`）不检查战利品表，
   处理阶段（`LivingItem.processChunkContainers`）才检查。
   现行行为：未开箱的战利品容器**不处理但保留区块**（`hasContainer = true`），
   开箱后 `getLootTable()` 变 null ⇒ 下一 tick 自然按普通容器处理。
   代价：纯战利品箱子区块常驻缓存，每 tick 每个战利品 BE 做一次 `getLootTable()` 检查。
   ⚠️ 不能改回「发现阶段加同一行检查」：那样区块永远不进缓存，开箱后更收不回来。
   剩余可选优化：开箱触发重扫（需新机制，未定案）。

2. **`getProcessableChunks` 每 tick 新建 Set**（大小 = 缓存区块数）——
   10000 区块时每 tick 一个万级 `ObjectOpenHashSet`。修法：双缓冲或复用。

3. **`processLevelContainers` 每区块 `new ArrayList<>(chunk.getBlockEntities().values())`** ——
   10000 区块时每 tick 一万个 ArrayList（防御性拷贝）。

4. **`scanAndGroupLivingItems` 每容器 `new LinkedHashMap<>()`** —— 同上量级。

6. **配方书标签页每帧扫描玩家背包**（2026-10-03 起）——
   `LivingChestRecipeTab.collectLivingChestItems()`（原 `RecipeBookComponentMixin` 内联）
   在内容网格渲染帧与材料统计路径各扫一遍背包全部槽位。
   只在标签激活时才渲染 ⇒ 未开标签零开销；激活时的量级 = 背包 36 槽 × 判活检查。
   修法（若将来要省）：按内容签名缓存或仅背包变更时重扫。

7. **2026-12-22 随机传送场景 spark 复核待探讨项**（详见[性能日志排查 §6](buffer/2026-12-20-性能日志排查.md)）：
   - **新区块普通容器每 tick 扫描成本** —— 传送落点的结构区域内 `processChunkContainers` 从约 1.89ms/t 升至 2.99ms/t；其中 `getCapability` 1.71s/200.7s，其余是普通容器（无活物品）的 `scanAndGroupLivingItems` / `trySkipSettledContext`。待设计：缓存确有活物品的容器跳过普通容器每拍扫描、先判内容修订号，或与 §1.4 全槽哈希 / [容器 tick 性能治理](buffer/container-tick-performance-governance.md) §2 合并评估。
   - **「曾发现 → 重扫判无容器被移出缓存」异常复现** —— 00:14–00:16 随机传送 / 连续切维度期间出现 70 条（69 条主世界、1 条 the_other），终点基地 12/46 未丢；现有日志无法区分临时区块重载时序与扫描误判。下次复现带 `-Dlivingitem.debug.discovery=true`，移出 WARN 已附 `BE数`（0 = BE 消失 / >0 = 能力返回 null）。
   - **活树苗 31 槽尖刺复现** —— 00:18:44 同箱 `chest_32_253_1122_31_253_1122` 仍出现 73.6ms（`living_sapling:31` / `living_stalk:30`），原点修复后 61–74ms 仍在；按[性能日志排查 §1.2](buffer/2026-12-20-性能日志排查.md) 继续讨论。

## 活地狱门 · 组合结构玩法（设计探讨）

1. **活黑曜石围闭 + 活打火石点燃的容器门面** —— ~~设计与配置预留~~ ✅ 核心代码已接入（2026-11-14），全量回归通过；~~创造模式玩家背包显示与活黑曜石平面图标待复测~~ ✅ 用户复测“实测都正常，暂时没发现什么其它问题”（2026-11-15）。未逐项验证的双世界/宿主/交接边界及子菜单扩展见[活地狱门 §5](tech/living-nether-portal-tech.md)，后续游玩反馈再处理。

## 活流体（流体侧挂起项 —— 原 idea.md 任务队列 2026-10-08 已蒸馏进 tech/archive，本节为现行台账）

3. 满活桶对世界放水（复用 `emptyContents`）**无反馈 UX**（2026-10-10 自 fluid §9 迁入）。
4. **游戏实测清单** —— 漏斗自动化活锁、多流体同屏渲染、创造模式汲/倒、**黑曜石存活窗口
   （≈1.5s）是否够抽走**。
   （活桶世界侧已定稿零拦截：取/放水为原版原生行为，swap 丢活标记属预期，
   重新活化即可——无需专项测试。）
8. **专用流体活物品**（未来方向，用户 2026-10-06 拍板时的原话：「后面直接出专门的流体相关的
   活物品再说，就像活涂蜡铜灯存电一样的逻辑」）—— 需要"细水长流"的自动化时做**专用物品**：
   自带缓冲与规则，范本 = 红电 `ContainerEnergyStorage`（对外一个能力、内部一个池、
   无缓冲时按请求量扣），**不在通用源能力上开后门**（分数源会污染挤没/晋升/汲走/刷石机/落盘/渲染）。
   📄 **设计稿（2026-10-29 立稿，探讨中）**：**活海绵**（流体存储，照抄灯泡存电模型）与
   **活滴水石锥**（流体运输，方向阀）——两个**独立**活物品（相互无搭配依赖），
   见 [living-sponge-tech.md](tech/living-sponge-tech.md) / [活滴水石锥.md](buffer/活滴水石锥.md)。
10. **流体推动 ×「本拍已写入槽」的互斥（C1，2026-10-31 记录，暂不实施）** ——
    现状：`TickContext.transferredTargetSlots` 由漏斗 `markTransferred()` 写入，
    **唯一消费者是漏斗自己**（`TransferPipeline` 跳过「本 tick 已被写入过」的来源槽，
    防 A→B→C 同 tick 级联）；流体推动完全不看它 ⇒ 漏斗本拍落料，**同 tick 就被水冲走**。
    接入方案：`ContainerFluidData.tick` 增加 `Set<Integer> frozenSlots` 参数，
    `LivingFluidFunction` 传 `tick.transferredTargetSlots`；`pushFluidItems` 循环里
    `if (frozen.contains(slot)) continue`（保留 `tick(ctx)` 重载给测试）。
    已知边界：该集合是「本 tick 被写入过」而非「新物品」⇒ 漏斗**每 tick 连续供料**的槽
    会**永远**被跳过（物品堆着不动）；若要「只保护第一拍」，需按槽记录上次写入 tick。
    顺带：`TickContext.occupiedSlots` 全项目**零引用**（死字段，注释却写「防止多个活熔炉
    处理同一输入槽位」），要么删、要么补使用。
    判据：漏斗落料当拍不被水流移动；连续供料时行为需拍板。
## 活海绵（2026-11-05 游玩反馈与源码核查 · 修复与验收状态逐项标注）

4. **其余 getter 活引用修改路径按实际风险评估迁移** —— 海绵自动吸收/GUI汲、
   活箱子内部存取及部分红石/工具等组件更新尚未接入共同提交；需按各域业务结算顺序验证，
   不能用「同步时顺便写回」替代明确提交。铜灯BLOCK外部充放已接入（见红电第4项）；
   其他域目前为源码风险待守卫，不等于已发生实机故障，更不要求所有容器都能运行活物品。
   **排期条件**：明确需要支持的玩法场景，或有虚报收付/复制/丢失等结算证据，再做定向回归与迁移；
   不因写法相似自动安排全库重构。新功能按 [设计模板 §1.4/§2.2](guides/living-item-design-template.md) 检查。
   无通用setter的第三方容器不强转、不拆包装器绕过只读，具体适配需真实需求与官方入口。
5. **海绵 handler 长期持有的上下文风险待核实** —— 本轮未改接口寿命；官方失效后正常重查
   可以更新provider，没有具体第三方升级后仍指旧存储的实机证据。与已修写回及Create停抽分开。
6. ⏳ **源网络「僵尸源」修复的实机复验（2026-11-07 挂起，用户定「现在不测试」）** ——
   代码层已修：`ContainerFluidData.demoteOrphanSources` 在 `pruneActual` 之后、反应类之前，
   同拍把「账本已删、实际层仍是源」的格按目标层降级为流动格；`ContainerFluidDataTest` ㊴b/㊴c
   两条回归（旧代码 2 项红、其余 61 项流体既有测试绿）与全量 1663 项零失败已通过。
   **待实机**：容器里放活海绵 + 活岩浆源网络，往里倒一桶活岩浆让海绵吸走，观察
   ① tooltip 立即变；② 该槽不再以源格渲染「一小会」（应立刻变流动岩浆；孤立单源直接消失）；
   ③ 随后让活水流贴到该槽四邻，确认产物不是黑曜石（流动格遇水最多圆石，属原版语义）。
   顺带看一眼慢流体生长 / 晋升 / 刷石机循环无回归。链路与判据见
   [流体 §2.2 / §3](tech/living-fluid-tech.md) · [海绵踩坑 §12 #11](tech/living-sponge-tech.md)。

## 活水车

1. 在航空学载具上，玩家应力无法传输到脚下。（2026-09-22 复核：**仍未解决**）

## 红电（2026-10-10 自 `living-power-tech.md` §0 迁入，需求池统一 D-doc-06）

1. ⏳ **活避雷针**（Step 13：**供需分配** —— 让雷电给容器充电；排期在阶段四后）
   —— 详见 `living-power-tech.md` §8。
## 活红石 / 活铜（2026-10-10 自 tech §0 迁入，D-doc-06）

2. ⏳ **活门**（P3：开 / 关可视化）—— `living-redstone-tech.md`
3. ⏳ 铜块物品栏装饰器渲染（纯视觉）—— `living-copper-tech.md`
4. 🔮 活潜影箱集成（信号穿透边界）—— 设计探讨见 `buffer/活潜影箱实现细节.md`
5. ~~🔮 **活侦测器**~~ ✅ **v2 已实施**（2026-11-11，D-redstone-01）—— 只观察输出反侧相邻槽的公开语义状态；红石 Phase 5 后统一采样最终四向出边；2gt×2 单边脉冲、忙碌期严格丢弃；首次 / 改向 / 移动 / 拆合 / 账本重建只建基线。旧「整容器内容签名」方案已否。
   图标 missing-model / 3D 方块观感 / 方向误读火把组件同轮修复；✅ **2026-11-11 用户真机验收通过**：v2 功能逻辑、活塞本体侦测、平面图标与四向旋转均正常。极端生命周期组合仍以单测守卫为准。
   规约见 [living-redstone-tech.md](tech/living-redstone-tech.md) §0 规则 8-10；旧设计留痕 = [archive/活观测者-design.md](archive/活观测者-design.md)

## 物品传输（跨子系统，2026-10-31 记 · 未排期）

> **2026-11-03：本节的三类问题已提升为容器层不变量 `I-C12~14`**
> （[container-boundary.md](system-design/container-boundary.md) §2）——
> 位移守恒 / 变换单元与写回粒度 / 容量权威与饱和算术。
> 契约是「口径」；本节是「存量还有哪些没做到」。

1. **「移动 = 写目标 + 清源」没有事务语义**（= `I-C12`）—— 同族表现：
   **A1**（流体推动写入失败仍清源槽 ⇒ 物品消失）· **A2**（合并按物品上限而非槽位上限
   ⇒ 丢数量）· **R-03**（末影箱回滚余量丢失，已修：只回原槽 + ERROR 日志）·
   **R-13**（活箱子 `insertItem` 余量从原栈算 ⇒ 复制，已修）。
   共同根因：**先写、再无条件扣源**；`ContainerContext.setItem` 是 void，
   无法表达「写失败 / 部分写」。
   根治三步：
   ① ✅ **止血已完成（2026-11-01）**：A1 写后**回读目标槽**（只扣实际进入量 + WARN）；
   A2 合并改用**槽位上限**（对齐 R-13 口径）；空槽路径同步补容量前置
   （原先完全不查，实测丢 436 —— 见 `ContainerFluidConservationTest`）。
   ⚠️ 容量**不能**改用 `simulateInsertItem`：它含准入校验，会推翻 A3 定案。
   ② ~~**收敛**：抽唯一移动原语~~ ✅ **2026-11-05 完成**——四原语
   `move(from, to, amount, MovePolicy)`（部分交付 + 合并，PHYSICAL = A3）/
   `produce`（产物放置，返回实收量）/ `consume`（输入消费，查抽取权限）/
   `transform`（原地整槽替换）落在 `ContainerContext`；熔炉（consume 先行）/ 酿造 /
   耕地 / 流体推动四域收编，守卫测试 `ContainerSlotOpsTest`（32 例，含负向验证）。
   ⚠️ 范围修正：漏斗 / 末影箱 rollback / 活箱子 **未换入口**——`ContainerContext`
   「共享数量内核、不共享入口」的既定分工（SlotAccessor = 传输引擎专用、活箱子 = 组件
   内存模型），2026-11-05 审计已判达标，不为统一而统一。
   ③ ~~**契约化**：加 `insertItem(slot, stack, simulate)`~~ ✅ **同日完成**——API 形状调整为
   四原语各答「实际量」（produce/consume 返回实收数、move 走 `MoveResult.Success.moved`），
   「实际写入量」成为契约；`insertItem(slot, stack, simulate)` 不再单加方法。
   判据：**守恒不变量** —— 任意移动前后 `源数量 + 目标数量` 不变；参数化覆盖
   「目标空 / 满 / 同类 / 异类 / 拒绝写入」，跑所有容器实现（✅ 2026-11-05 落实：
   `ContainerSlotOpsTest` 六场景 × SimpleContainerContext / FakeContainerContext 双实现）。
   边界：第三方容器违约（`insertItem` 撒谎、`getSlotLimit` 撒谎、`setStackInSlot`
   静默失败）**无法根治** ⇒ 目标是「可控路径不丢 + 丢必留痕」，不是「永不丢」。
   📄 来源：A1/A2 已并入本节上文（2026-10-31），原稿归档 `archive/living-fluid-review.md`。

2. **按 `I-C12~14` 自查存量**（2026-11-03 立契约后新增）—— 契约见
   [container-boundary.md](system-design/container-boundary.md) §2。
   ✅ **2026-11-05 存量收口完成**（全项目审计 + 修复，+11 测试）。三类结论：

   | 不变量 | 结论 |
   |---|---|
   | **I-C12 源侧核验** | ✅ 流体推动：源写回后回读，不成立 ⇒ 整拍撤销目标写入（目标快照先于写入——`setItem` 覆盖语义会抽干活引用）。✅ `PlainSlotAccessor` extract / insert / rollback 写后回读（照 `BodySlotAccessor` 形状）。✅ 其余搬运点审计完毕：漏斗 / 末影箱 / 活箱子均为原子或组件内写；`ServerPacketHandler` 存取为退款式 |
   | **I-C14 容量** | ✅ 传输层（Plain / Body 的 insert 与 simulateInsert）与变换产物（熔炉 `calculateOutputSpace` / 耕地 / 酿造 `placeRemainder` / 流体反应产物）一律以 `simulateInsertItem` 为容量权威（流体为 A3 特例只问 `getSlotLimit`）；`SlotInfoProvider` 默认实现改内容感知（异类 ⇒ 0、同类扣已有量——内容盲默认会害合并路径）。✅ `isFull` 三 Accessor 统一为「容器自答还能不能塞进一个同类」——**NeoForge 默认 handler 的 `getSlotLimit` = `ABSOLUTE_MAX_STACK_SIZE`(99) 不是真容量**，任何公式都猜错一侧 |
   | **I-C14 算术** | ✅ long 化：fluid `tryMoveInto` 预算、熔炉产出乘法（307/310）、耕地乘法（225）、`UndoToken:39`。✅ 判定 safe-by-construction 不改：`ServerPacketHandler:193/233`（退款 = 之前 split 的量）、`ServerPlaceRecipeMixin:75`（原版 `handleRecipeClicked` 把 maxAmount 钳到 `min(k, ingredient.maxStackSize)` 且 placeRecipe 前 `clearGrid` ⇒ grow 上界 ≤64）、`LivingChestFunction:168/212/244`（=「不必改」活箱子重叠项） |

   台账勘误（2026-11-05 审计）：行号漂移 3 处（brewing:365→391、fluid:432/912→466/938）；
   审计新发现同族位点已一并修：`BodySlotAccessor:99/103/156`（11-04 活活塞新文件）、
   `LivingFurnaceFunction:307`（漏列乘法）、`LivingFarmlandFunction:234`、`UndoToken:39`。
   ~~⏳ **遗留两件，单列不静默**~~（2026-11-05 处置）：
   ① ~~熔炉输入扣减 / 熔炉·酿造·耕地 setItem 的「先写无回读」~~ ✅ **已随四原语收编**
   （熔炉 = consume 先行 + produce；酿造瓶槽 = transform、残留物 = produce；耕地 = produce，
   空槽路径由此获得容量前置——原先 outputCount 超槽位上限被 clamp 静默截断）。
   ② **抽取权限维度未接入读取路径**（`PlainSlotAccessor.simulateExtract` 未查
   `simulateExtractItem`、流体推动不看抽取权限）—— 玩法口径需拍板：水流要不要尊重
   输出过滤器（`ContainerBoundaryContractTest` 的 `ExtractBlockedHandler` 只守了写回侧）。
   ⚠️ `move(PHYSICAL)` 完整保留流体现行口径（不问准入与抽取权限），本项不受原语落地影响；
   `consume`（熔炉/酿造输入）已接入抽取权限——若拍板「水流也尊重」，只需把 PHYSICAL
   档的抽取分支改对齐 STANDARD。

## 旁观模式（2026-12-10 源码排查，暂缓）

> **玩法范围**：活物品是玩法模组，玩法设计和验收只考虑生存、创造模式。旁观模式不作为玩法支持目标；这里只记录现状，暂不改行为，是否调整留待后议。
>
> 排查基于当前工作区（含准心快捷键改造）和本机 Minecraft 1.21.1 / NeoForge 21.1.219 源码，未做实机复验。

- **直接判断**：`OnDemandBlockContainers.open` 在旁观者开箱时直接返回（不登记、不写宿主 UUID），`togglePinLookedAtInternal` 也拒绝旁观者；旧「活按钮右键固定」协议已退役；`RecipeBookComponentMixin` 不接管活箱子标签、翻页和槽位点击；`LivingToolAssist` 不提供挖掘辅助；`LivingWeaponAssist` 在玩家和实体宿主两个补刀分支都排除旁观来源。没有统一停用活物品或切换玩家模式的逻辑。
- **开箱与处理**：原版旁观只通过可用的菜单提供者开容器。普通箱子、潜影盒、箱船和集装箱矿车有这条路径；未解战利品的容器拒绝打开，原版末影箱和带箱驴骡不走这条路径。成功打开且能识别宿主时，模组仍做布局识别与状态同步，但**旁观开箱不再进入按需登记**（普通玩家仍登记）；`viewer` 指当前菜单查看者，不是游戏模式，也不等于原版开盖计数。方块和实体容器的自动处理不查查看者模式，在线玩家的背包和个人末影箱也仍会处理；`spectatorsGenerateChunks` 只经原版区块加载间接影响扫描。
- **菜单写入**：原版槽位、配方放置和菜单按钮对旁观者只读或不执行，模组自定义交互仍按自己的菜单、槽位和宿主权限判定。精妙存储已有边界：切到旁观前已打开的菜单，切换后仍可能触发活物品动作；不把它外推到所有菜单或动作。
- **工具 / 武器**：`LivingToolReplay` 的自主攻击排除所有玩家，不是旁观专属规则。回放用假玩家不继承主人模式，防拾取也不靠旁观。普通挖掘、攻击的录制受原版输入限制；左键清记忆的监听本身没有旁观判断，原版旁观客户端不发起普通挖掘。
- **地图 / 门面**：手持活地图右键被原版拦住，展示框地图走另一条实体交互，未排除旁观者；满足原有条件时仍扣珍珠，但免摔落伤害。旁观者接触未加载区块而跳过玩家 tick 时，地图结构扫描也跳过。`PortalPlayerTeleport` 本身不查模式，不代表上游菜单入口可用。
- **世界作用 / 渲染**：活信标的原版范围查询排除旁观者，不给或刷新药效；活红石只读已有外部信号（如原版压力板在信号源头已排除旁观者）。活 TNT 普通爆炸伤害被原版免伤拦住，但仍可能写入服务端速度，未测客户端位移。原版旁观快捷栏不绘制物品，所以活魂符快捷栏预览不画、可见状态过期后停声，不等于关闭容器内预览。
- **验证边界**：7 处 `isSpectator=true` 是扫描、同步或音效测试的夹具，不是旁观开箱或操作权限的实机证据。女仆 HUD 的旁观实机核对也归本条暂缓。

## 容器边界（2026-10-10 记 · 2026-10-18/19 立项并完成主体）

> **契约**：[system-design/container-boundary.md](system-design/container-boundary.md)（不变量 I-C1~I-C14，已生效）
> **专题结项总览**：[system-design/container-overview.md](system-design/container-overview.md)（七问 + 还剩什么）
> **阶段实施记录**：[archive/container-compat-stages.md](archive/container-compat-stages.md)（S1~S9 验收判据）
>
> 本条目只留「还没做完的」，不再承载设计正文。

- ⏸ **精妙存储兼容的已知边界（暂不处理）** —— 切到旁观后的菜单动作见[旁观模式](#旁观模式2026-12-10-源码排查暂缓)；
  自定义容量末行不满时，世界侧红石输出可能漏掉真实边界槽（如 40 槽、9 列木桶的第 40 格向右输出）。
  试玩 jar 与单测同名替身尚未隔离，真实 Storage + Core 组合未验收，不能以替身测试代替。
  108 槽从原先猜测的 9 列对齐到实际 12 列，已有布置的邻接会变，槽内物品不自动重排。
  占列升级（储罐 / 电池）已按精妙 GUI 公式联动列宽；链接存储与 `isBeingUpgraded` 过渡态现落到 **布局未知**
  （`ContainerLayout.FALLBACK` / 列 1 / 几何 `Grid.singleCell(size)` 1×1 单格；2026-12-31 起按兜底布局运行：非几何玩法照常，几何玩法单格退化，容器信息与命令给出兜底提示与候选建议，不再按槽数猜）。
- 📝 **容器底层逻辑再设计**：按已知能力运行，身份、网格与世界部件、状态失效、执行时序分别验证。**P0/P1 已落地（2026-12-24）**：`DoubleChestSlotOwnershipTest` 用真实半箱存储（两半各自标记物 + `ChestBlock.getContainer`）证明原版合并序槽 `0..26` 属 RIGHT、`27..53` 属 LEFT；新增 `MultiblockShape`（`DoubleChestResolvers.Resolver.shape` / `DoubleChestPositions.shape` / `ContainerContext#getMultiblockShape`），活漏斗选面与信标光束起点改按槽位实际归属（不再把位置规范序 `[LEFT, RIGHT]` 当槽段序）；旧 `CrossContainerTransferFaceSelectionTest` 反序断言已翻转、守卫夹具改真实合并序。**P2 已落地（2026-12-24）**：新增 `BlockContainers` 统一方块装配（tick `resolveContextAt` / 菜单直接 BE / `CompoundContainer` / `MenuSlotOwners` 位置回落共用）；菜单持半箱 BE 也展开为合并上下文，`CompoundContainer` 核对反射两半与形状 / handler 槽空间，多方块缺 BE 或证据不一致返回 null（`ContainerIdentityConsistencyTest` 新增 2 例）。**P3 已落地（2026-12-24）**：新增 `Grid` 值类型（行列 / 格子 / 邻居 / 边界 / 末行缺口），领域层的裸行列计算（红石 / 流体 / 水车应力 / 耕地 / 植株 / 海绵 / 传送门 / 活塞 / 漏斗 / 酿造 / 熔炉 / 信标 / 铜网络 / 女仆灵魂板，以及客户端信标列高与红石边输出）迁入并复用网格；旧 `ContainerContext.resolveNeighbor` / `fillNeighbors` / `getNeighbors` 与 `SlotResolver.resolve(..., size, width)` 保留为薄委托；矩形网格上行为与旧公式等价，末行缺口处 `Grid.fillNeighbors` 只写有效邻居（旧实现会写入并计数 `-1`，`GridTest` 固化旧公式并单列缺口差异）。**P4 已落地（2026-12-25）**：`ContainerLayout` 支持 `UNKNOWN`（列 0、`isKnown()` 判已知）；`ContainerLayoutResolver` 去掉按槽数启发式兜底，未命中规则 / 学习 / 家族 / 实例来源即未知（候选列数只留 `suggestedColumns` 供诊断）；`SlotInfoProvider#gridOrNull()` 取代 `grid()`；`ContainerRuleConfig` 加载拒绝非正列数规则（不再暗中转为猜测）。（当时曾用 `LivingItemFunction#requiresLayout()` 逐功能跳过并保留非几何玩法；2026-12-31 已按下方「布局未知口径调整」收口为 1×1 兜底，该开关与领域未知分支已删除。）容器信息 tooltip 显示兜底提示 + `/livingitem container register`，`/livingitem container inspect` 与 debug 监控另附候选列数（仅诊断）；同步包按兜底列数下发。测试：`UnknownLayoutBehaviorTest` 改为 1×1 兜底 / 非几何 tick / 学习升级用例，旧测试中依赖布局的处理夹具改用 `TestKnownContext`。**P5 已落地（2026-12-25）**：`ContainerLivingItemHandler#onKeyInvalidated` 监听让按缓存键旁表随 `removeDataByKey` 统一失效；接入流体 `CLIENT_ACTIVE`、战局 `PENDING` / `FEED`（容器销毁后同键重建不沿用旧记录），已核 `BeaconChestHost` / `PortalServerSync.SENT` 自动清理、`ContainerMonitor` 属诊断不接；新增 `BattleKeyInvalidationTest` 与流体整键失效用例。**P6 已落地（2026-12-25）**：新增 `ContainerTickOrderIntegrationTest`（真实 `processContext` 固定 tickStart 钩子 → 功能（扫描首次遇见序）→ 容器数据（priority）→ 写回；同拍移动后函数索引刷新、被移动旧条目本拍跳过、快照重建、下拍重新扫描）、`ContainerMoveStackTest` 撤销用例（成功撤销也登记 `movedSlots`、同拍快照重建）、`HopperRedstoneLockTest`（信号锁定不搬运不推进冷却、冷却中锁定暂停、解锁恢复）；未复现活塞移动 → 漏斗快照 → 索引 → 红石故障，未新增集中阶段声明（阶段顺序仍在 `processContext` 单处）。
- ✅ **布局未知按 1×1 兜底（2026-12-31 拍板并落地）**：无法解析布局的容器落到 `ContainerLayout.FALLBACK`（列数记 1，几何 `Grid.singleCell(size)` 只含槽 0 一个格子、size 仍等于真实槽数）；不再在准入层拒绝（`BlockContainers.resolveAt` / `ContainerContexts.resolve` / `processContext` 均放行），非几何活物品照常运行，几何玩法按单格无邻接退化（-1 仍按既有边界语义，含跨容器路径，不为兜底额外干预）。领域几何统一取 `ctx.grid()`；已删除 `LivingItemFunction#requiresLayout()` 与未知布局守卫；`UnknownLayoutBehaviorTest` 覆盖 1×1 单格 / 非几何 tick / 学习升级，`GUI` 信息提示显示「1×1 兜底（布局未确认）」+ 登记建议。布局调整权后续交给新玩法「活木棍」（见[未来活物品](#未来活物品2026-10-04-用户提出功能池)），[容器专题设计稿](buffer/container-identity-layout-redesign.md) 顶部已按此口径更新。
- ⏳ **精妙存储升级转换后 `portal` / `redstone` 附件迁移实测** —— 流体分支已验证：原版箱升级转 SS 箱后 `fluid` 附件仍挂在条目上、倒水正常。`portal` / `redstone` 容器级附件是否随 BE 迁移尚未单独确认（条目清单在列，但分不清是迁移过来还是转换后重新积累）；需拿对应容器级活物品在升级转换后复测。

3. ✅ **S5 已取消（`D-container-08`）** —— 「容器内物品被 tick」是**活潜影箱的专属逻辑**，
   不是框架的通用能力。框架职责收敛为：tick「方块形态容器」+「实体形态容器」+「玩家背包」
   （实体形态 2026-10-21 加入，见 `D-container-10`）。
   ⇒ 想做「物品形态容器内部运转」，去做 [活潜影箱](buffer/活潜影箱实现细节.md)，不在此专题。

   **已完成的相邻项（与本条无关，保留记录）**：
   - ✅ **跨形态数据保全**（`ContainerDataMigration`）：流体保持「容器属性」语义不变，
     只换存储介质 —— 破坏时 `BlockDropsEvent` 把 BE 附件搬进掉落物组件，
     放置时 `EntityPlaceEvent` 搬回新 BE。覆盖精妙背包 / 原版潜影盒。
     ⚠️ 双箱：迁移后必须清两半附件，否则两次破坏各得一份 = **复制**。
     ⚠️ 放置侧必须校验「手持物品 == 本次放置的方块」，否则手持带数据的背包去放别的方块会错塞。
   - ✅ **精妙的「拾取 + 放置」双向已修（2026-10-21，真机日志驱动）** —— 精妙**两个事件都不给**：
     - 拾取 `putInPlayersHandAndRemove`（`setItemInHand` + `removeBlock`）不产生掉落物
       ⇒ 无 `BlockDropsEvent`；
     - 放置 `BackpackItem.tryPlace`（**不是 `BlockItem`**，自己 `setBlockAndUpdate`）
       ⇒ 无 `EntityPlaceEvent`；且方块物品与 `diamond_backpack` 是两个不同 item，
       `placedItemInHand` 的 `asItem()` 判据也认不出。
     修法：**双向交接**（`ContainerHandoff`）+ 联动模块两个 Mixin
     （`BackpackBlockMixin` 挂 `putInPlayersHandAndRemove`、`BackpackItemMixin` 挂 `tryPlace`，
     各 HEAD/RETURN），搬运逻辑复用事件路径那份 `moveOut`/`moveIn`。
     ⚠️ **暂存必须 copy**：`tryPlace` 末尾 `shrink(1)` 会就地改手持栈。
     ⚠️ 原计划的「`RightClickBlock` HEAD 暂存 → 同 tick 末检查手上出现同类物品」**未采用**：
     它需要「认领」判定，而错认领（手上本来就有同款背包）比丢失更难查；Mixin 直接落在
     具体方法上，零认领。代价是软依赖第三方类（`require = 0` + 资源探测门控 +
     方法缺失时 ERROR 日志，见 `D-container-12`）。
     🔴 **真凶（第 4 轮才找到）**：注册写成 `registerMover(ContainerDataMigration::moveOut)`，
     而 `Mover.moveIn` 是 **default 空实现** ⇒ 方法引用只覆盖 `moveOut`，**放置方向静默失效**。
     修法：去掉 default（漏实现编译期报错）+ 反射守卫 `mover_hasNoDefaultMethods`。
     **通用教训**：注册点用方法引用时，接口里不能留「可选实现」。
     ✅ **真机通过（2026-10-21 深夜，用户）**：蹲下拾取 / 左键破坏成掉落物 / 放置 —— 三条路径流体都在。
     ⚠️ **方法论教训**：`libs/` 里没有精妙 jar（只有 `libs/src` 源码快照）⇒ 注入点从未在
     运行环境验证过；本次是靠真机日志（三处埋点）才定位到「放置侧不走标准路径」。
     以后接第三方钩子，先要日志确认「注入成功 + 数据走到了哪一步」，再谈修法。
   - ✅ **「只写附件无效」—— 容器级数据有两个副本（2026-10-21 真机定位，比 mixin 更根本）**：
     内存表 `CONTAINER_DATA`（按 cacheKey）是**唯一真相源**，`ContainerFluidWriteback` /
     `ContainerPhaseWriteback` **每 tick 用内存表覆盖附件** ⇒ 放置时只写附件 = 下一 tick 被空对象盖掉。
     ⚠️ 以前「破坏再放回」偶尔能成，是因为 `getOrCreateFluidData` 只在内存表**没有该键**时才走
     「附件回填」：换位置放置（新 cacheKey）能成，**同位置**破坏再放置（旧空对象还在）就丢。
     **这个 bug 与精妙无关，是所有容器放置路径共有的**。
     修法：`moveIn` 用**同一个对象**同时写内存表 + 附件；相位额外 `PhaseSnapshot.restoreInto` 还原进账本。
   - ❌ **已否：隐形占位物（让槽位不空）** —— 会砸掉转化机制：`transformSourceItems` 依赖
     「**源格 + 物品同格**」（水+某物品→产物），`incinerateFlowItems` 同理。槽被占住 ⇒
     转化 / 焚毁 / 源诞生全线失效。代码注释已明写「派生源与物品同格，供后续机制三转化」是刻意设计。
     ⇒ 「空槽能不能存东西」这个方向：**不能，也不该**——源格必须保持可放物品。

3.1 ✅ **大箱子的相位可能各得一份** —— ~~2026-10-20 发现，未修~~ ✅ A6 已修（2026-10-27；2026-10-28 实测通过；2026-11-15 文档结案）。
   现状：`ContainerDrops.otherChestHalf` 判出拆半后，`PhaseDataMigration.clearPhaseOnChestSplit` 在 `BlockDropsEvent` 先清存活半的相位快照，再让被破坏半走迁移；流体同理由 `clearFluidOnChestSplit` 清存活半。旧状态不分摊、不复制，两半按新布局重新锁相。
   守卫：`PhaseDataMigrationChestSplitTest` / `ContainerDataMigrationChestSplitTest`；规则见 `tech/living-power-tech.md` §0 规则 12 与 `tech/living-fluid-tech.md` 拆半条款；真机记录见本文「2026-10-27 审查修复 · 真机复验」A6 项，历史说明见 `archive/changelog.md` 2026-10-27 A6。
   ⚠️ 边界：`otherChestHalf` 走 `DoubleChestResolvers` 注册口（原版兜底 + 精妙存储 compat 已注册）；其它第三方双箱未接 resolver 时按新 bug 立项，不把本条重新打开。

3.2 🔮 **客户端入口下沉**（2026-10-20 记）—— `LivingItemClient` 在 `com/qiqi/li/` 根目录，
   引用 7 个 `client/render` 渲染器 ⇒ `check_layers.py` R1 违规（已 `--update-baseline` 显式接受）。
   彻底消除的办法是把入口类移进 `client/` 包（项目里 `client/` 下的
   `@EventBusSubscriber` 本就能被事件总线发现），但那要动 mod 入口组织、
   **只能真机验证** ⇒ 先记录。

3.3 ✅ **`ContainerFluidData` 当数据组件值违反 NeoForge 约定**（2026-10-21 写单测时暴露；
   2026-11-14 按代码复核，修正下面三处口径；**2026-11-16 Q6 代码落地，2026-11-17 用户反馈既定实机验收正常**）——
   组件 `CONTAINER_FLUID_DATA_ITEM` 的值是可变的 `ContainerFluidData`（无 equals/hashCode），
   `ItemStack.set` 在 `CommonHooks.validateComponent` 下抛 `IllegalArgumentException`
   （`net/neoforged/neoforge/common/CommonHooks.java:1460-1485`）。开关是
   `SharedConstants.IS_RUNNING_IN_IDE`（= `!FMLLoader.isProduction()`）⇒ IDE 下必抛、生产不校验。
   ① 生产后果**不是「未定义行为」**，是**判等偏保守**：无 equals ⇒ 引用相等 ⇒
   `ItemStack.matches` / `ItemStackMixin.java:77` 恒判不等 ⇒ 带组件物品无法堆叠；
   **不复制、不损坏**。
   ② 触发路径**不是旧存档兜底**：`moveOut` ② 分支（`ContainerDataMigration.java:150-166`）是
   **普通方块容器（无容器 UUID）的常态路径** —— `getOrCreateHost` 全库零调用点
   （仅 `ContainerUuids.java:94` 有定义），`ofHost` 恒 null。`contentRetaining` 内置 3 个
   （潜影盒 / 精妙背包 / 无尽箱子，`container_rules.json:3-7`），原版箱子等不走。
   ③ 组件**实际只承载源列表**：`CODEC` 只序列化 `generatedSources`
   （`ContainerFluidData.java:296-298`），flows 不落盘、不进组件语义、全库无读取点
   ⇒ 物品上那份 flows 是冗余；`snapshot()` 对 flows 是浅拷贝（共享 `FlowEntry`），
   当前靠「`FlowEntry` 从不就地改」维持安全，无测试守住。
   修法方向（总纲阶段 1.2，已定）：不可变快照（与 `PhaseSnapshot`
   同构）或补齐值语义；`networkSynchronized` 成对声明或注明「仅服务端」；破坏/放置迁移 +
   GUI 拖拽实测。⇒ **已落地**（2026-11-16：`FluidSourcesSnapshot` record + 成对声明 +
   `captureSources`/`fromSnapshot`，自动回归见 `FluidSourcesSnapshotTest`；既定真机清单已按队列 Q6 结案，
   未逐项说明的组合不外推为单独证据）。
   相邻债（本次不顺手修）：`getFlows()` 返回原始 `flows` 引用，而其附近注释声称「已返回只读视图」
   ——注释与实现不符；改只读前需排查调用方是否依赖可变性，单独排期。

3.4 🔮 **实体容器的列数校准入口没做**（2026-10-26 记）—— `/livingitem container register` 与
   `inspect` 都按**准心方块**解析，船 / 矿车 / 带箱驴骡无法校准。原版四类已有明确布局
   （`getInventoryColumns()` / 固定 9 列 / 5 列），**特殊第三方容器优先专门联动**，
   不因界面有按钮就承诺支持。触发条件：出现「原版布局被模组改动、且布局解析结果错误」的实体容器。

3.5 ~~**旧清理绕过容器 lastSeen 生命周期，误删活跃条目 / 位置索引**~~
   ✅ **2026-11-06 我方根因修复完成（+14 回归，全量通过）** —— 旧 1200 次计数清理与
   领域墙钟心跳接口退役，统一按容器消失回收；查询创建补登记且不续期，显式销毁清时间记录，
   空 store 不删活跃位置索引。旧代码回归11项红，修复后保留标志/索引、查询-only回收、
   同键重建和反复删除不泄漏均通过。口径见 [生命周期契约 §2](reference/container-data-lifecycle.md)；
   Create 无铜灯持续抽取实机验收已通过（见「活海绵」第1项），其他守恒/保存通知问题未顺带修复。

3.6 ✅ **inspect 可观测性两小项**（2026-11-14 记；2026-11-17 完成）——
   ① **学习值与规则矛盾展示**：`inspectContainer` 用 `LearnedLayouts.peek(id,size)` 对比精确规则列数；不同时显示双方数值、`RULE > LEARNED` 以及「实际值以上方生效列数为准」（专门联动可能比规则层更优先，故不谎称规则值就是生效值）；相同/无学习值时静默。
   ② **删除误导性校准建议**：未注册分支不再输出 `/livingitem container register <启发式列数>`——启发式可能算错，照登后会永久遮蔽正确学习值；保留未注册状态与玩家移除备注。
   守卫：`LivingItemContainerCommandTest` 覆盖冲突提示/一致时静默/未注册不建议；两项均做负向验证（删冲突分支、恢复旧建议 ⇒ 对应用例分别红）。

4. ♻️ **「客户端列数探测」前提已错，已被设计稿取代**（2026-10-21 更正）——
   见 [archive/container-menu-introspection-topic.md](archive/container-menu-introspection-topic.md) A.3.1/A.3.2：
   `Slot.x/y` 是**服务端就有**的信息（`addSlot` 双端跑，写进 `Slot` 对象），
   两端各自构造同一套布局 ⇒ 坐标天然一致、不走网络。
   ⇒ 正确做法是「**服务端读自己的菜单**」，不需要客户端上报，信任问题从根上消失。
   下面的原记录保留作废过程。

   <details>
   <summary>已作废的原记录（2026-10-20）</summary>


   B 类活物品（熔炉 / 漏斗 / 酿造 / 信标 / 耕地 / 红石全家桶 / 蜡镀铜电力 / 流体，共 8 个域）
   的兼容性**完全**取决于规则表的列数覆盖；未收录的模组容器只能靠启发式
   （整除 + 常见宽度排序），猜错时这 8 个域一起失效。症状是分裂的：
   熔炉「不烧」（可见）、漏斗「搬错格子但仍在搬」（隐形）——同一偏差，两种可见度。

   **为什么服务端探测不可行**：列数是**客户端属性**。`Container` 接口只有一维
   `getContainerSize()`，BE 眼里没有行列；布局只以 `Slot.x/y` 像素坐标的形式存在于
   GUI 层（原版靠菜单类里的硬编码常量，如 `ChestMenu` 的 `k + j * 9`）。
   服务端能观察到的（能力方向性、`canPlaceItem` 分区）都是**语义**分区，不按行分，
   与行宽没有稳定对应 ⇒ 纯服务端猜不可靠。

   **三层，从可靠到兜底**：① 规则表（显式数据，要人录入）→ ② **客户端探测**
   （按 `Slot.y` 分组取众数——这不是猜，是读数）→ ③ 启发式（无客户端信息时兜底）。

   **实施分两步**
   - **第一步（先做，小）**：`/livingitem container probe` —— 玩家打开目标容器后敲命令，
     客户端算列数 → 玩家确认 → 写入玩家配置（`USER_RULES`）。
     复用现有命令框架与 `USER_RULES` 持久化，**不新增网络协议、无信任问题**。
   - **第二步（大）**：打开容器时静默自动上报 + 服务端缓存。要处理新协议、缓存清理时机、
     恶意值校验（至少 `size % columns == 0`，否则拒收）；且「首次打开前」仍靠启发式
     ⇒ 那一 tick 不烧、之后自愈。

   **已知边界（所以 ② 永远不能取代 ①）**
   - 不规则布局（L 形、格子大小不一、中间空行）⇒ 分组众数可能不是行宽
   - 从没打开过的容器 ⇒ 探测不到，回落启发式
   - 熔炉这类**非矩形**容器（`AbstractFurnaceMenu` 的三个槽是语义常量 `INGREDIENT/FUEL/RESULT`
     而非坐标）证明「行列」不是通用概念 ⇒ 我们的 `RECTANGULAR_STANDARD` 本来就是近似

   验证手感建议：先用炼金箱子（104 格 13 列，启发式碰巧对）与铁箱子大箱（144 格 18 列），
   一个「对但不知为何对」、一个「明确错」，最容易看出探测的成色。

   </details>

4.1 ✅ **实体容器已入门**（2026-10-21 落地，设计稿见上）—— 箱子船 / 箱子矿车 /
   漏斗矿车 / 带箱驴骡现在都 tick：键 `entity_<uuid>`（每 tick 从 `ServerLevel#getEntity`
   反查**实时**位置 ⇒ GUI 开着船在漂也刷新）、容器级数据（流体/相位）挂实体附件
   （NeoForge 附件持久化 ⇒ 区块卸载再回来数据还在）、白名单
   `ContainerEntity` + `AbstractChestedHorse#hasChest()`。
   ⚠️ **不走位置广播**：活信标光束在实体容器里本就不开光（`LidBlockEntity` 判据，
   三实现全是 BE）⇒ 唯一候选需求证伪，设计稿 §0.1。
   ⚠️ **无人区块停 tick 但不丢数据**：超出 simulation distance 停（与 BE 卸载 / 掉落物 /
   玩家下线三条既有路径一致），回来接着烧。
   ✅ **真机已验证并修正驴的槽位布局**（2026-10-21 下午）：原版 `AbstractHorse` inventory 是
   **16 槽 = 索引 0 马鞍 + 索引 1..15 箱子格（5×3）**（`INV_SLOT_SADDLE = 0`，
   `HorseInventoryMenu` 的箱子格从 `1 + l + k*columns` 起）。不排除鞍槽的后果：
   启发式 `16 % 8 = 0` ⇒ **8 列**（真机「8×2」）+ 往鞍槽倒水得到玩家取不出的幽灵物品。
   修法：`EntityContainerContext` 的 `SADDLE_OFFSET`（size 减 1、getItem/setItem 加偏移、
   `getWidth` 问原版 `getInventoryColumns()`）。船/矿车无装备槽 ⇒ offset 0 直通。
   ⚠️ 驴的菜单解析最终走**入口层反射**（Mixin accessor 被包隔离否掉，见 changelog）。
   ✅ **第二处真机修正**：加偏移后「渲染和逻辑差了一格」⇒ 引入 `toPhysicalSlot`/`toLogicalSlot`
   一对互逆映射，并在 5 条跨边界通道上强制过它（槽位同步 / 遥测键 / 作废键 / 流体渲染包 /
   GUI 倒汲与信标喂食）。**新增前置非存储槽时必须一次性枚举所有跨边界点**。
   ✅ **真机复验闭环**（2026-10-21 晚）：驴 GUI 5×3 对齐、tooltip 逐格对应、倒水落进所点格子。
   实体容器这条线（`entity_<uuid>` 键 → 菜单自省 → 鞍槽偏移 → 双口径贯通）不再有未验项。

5. 🔮 **池端点（长期，未定案）** —— 给 `SlotAccessor` 加「物品池」实现（按类型 extract/insert），
   让活漏斗能对 AE2 ME 接口 / RS 网络推拉。**不做**池宿主（`D-container-07` / I-C8）。
   前置：复用 `MenuSlotOwners.registerResolver` 同一套注册。

5.1 ⏸ **槽位解析收编（S1b/S2 暂缓，不做）** —— 自动学习已独立落地，不代表恢复合表或 provenance 重排；同键多布局仍单独讨论。历史方案见 [archive/container-layout-resolution.md](archive/container-layout-resolution.md)，现状口径见 [基础设施 §6](system-design/living-item-infrastructure.md#6-容器大小自动解析)。

5.2 ✅ ~~**容器布局解析审查交接**~~（2026-10-25 两轮已处理）—— 准入端点漏洞 / 歧义失败重试 / 矛盾输入失效、门禁独立回归与现有诊断同源均修复并负向验证；不恢复 S1b/S2、不引入完整 Layout。记录见 [专题 §10.5](archive/container-layout-resolution.md#105-第二轮审查闭环2026-10-25用户批准实施)。

5.3 ✅ ~~**活按钮显示当前容器基本信息**~~（2026-10-26 已实施，**用户真机总体反馈良好**）—— 已定位并修驴无 MenuType 查询失败，原版末影箱/车船明确布局；2026-10-28 全面实测通过。现状与验收入口见 [GUI 交互 §6.2.2](system-design/gui-interaction-system.md#622-活按钮当前容器基本信息2026-10-26)，设计记录见 [living-button-container-info.md](archive/living-button-container-info.md)。

5.4 ✅ ~~**布局选择共同入口与内建来源收口**~~（2026-10-26 已实施）—— 各形态通过同一实例/规则/学习/内建/启发式顺序，子类只给事实；方块规则范围不扩、家族语义保留，不恢复S1b/S2。现状见 [基础设施 §6.2](system-design/living-item-infrastructure.md#62-simplecontainercontextgetwidth-的宽解析)，过程见 [布局专题 §10.6](archive/container-layout-resolution.md#106-共同布局选择入口2026-10-26)。

5.5 🔮 **自动学的两条硬局限**（2026-10-25 查证，2026-10-26 记入待办）—— ① 客户端 Screen 可任意重排
   `Slot.x/y`（fxntstorage 服务端一横排 / 客户端 12 列 + 竖向滚动）⇒ 学到的未必是玩家所见；
   ② 拿不到容器身份就学不了（NeoForge `SlotItemHandler` 的 `container` 是共享静态空容器）
   ⇒ fxntstorage 全部 + twilightforest 三件（MasonJar / DryingRack / ChiseledCanopyBookshelf）
   为**布局未知**（不再按槽数猜；2026-12-31 起按 1×1 兜底布局运行并提示，不静默用猜测值跑）。要治得逐模组注册菜单解析器（约 10 行/模组）或登记规则。
   触发条件：真机需要这些容器恢复几何玩法的具体容器。口径见 [容器七问 §2](system-design/container-overview.md)。

5.6 ⚠️ **真机台账稀疏**（2026-10-26 记）—— 新形态接入清单 11 条的验收多数只有**替身测试**，
   真机只覆盖了精妙背包一条线（方块 + 物品形态）。替身证明「我对第三方行为的**理解**被守住」，
   真机才证明「理解**是否成立**」。触发条件：接入下一个新形态容器时，至少按清单跑一遍真机。

6. ✅ **活背包：精妙背包作为活物品功能（2026-10-22 立项 → 10-23 实施并真机验收）** ——
   现象是「精妙背包打开 GUI 里面流体层不渲染」，但**根因不是数据丢失**（数据在物品组件上，
   双向交接已修好），而是**这东西根本不活**：没人在 tick 它 ⇒ 没有 ctx、没有容器级数据、
   渲染/tooltip/倒汲/演化全线无输入。这不是精妙独有（潜影盒 / mod 背包同缺）。
   **正确定位**：活背包 = **一个活物品功能**（`LivingBackpackFunction`：`canApply` 精妙背包+IS_LIVING，
   `tick` 里对每个背包构建内部 ctx 并 `processContext` 递归）⇒ **框架零改动**，
   `scanAndGroupLivingItems` 已经会把它当活物品扫出来。活化门槛顺带解决性能与判定。
   设计稿：[archive/living-backpack.md](archive/living-backpack.md)（含四轮纠偏留档）。

   **已落地**（8 个 commit，`d452997` → `6bcd5a2`）：地基四步（`persist` 钩子 + key CODEC /
   UUID 组件 + `cuuid_` 键形 + `ContainerDataSavedData` / 身份优先的形态迁移 /
   `LivingBackpackFunction` + 物品形态 ctx + 精妙联动）+ #6 菜单解析 + #7 viewer 匹配。
   接入清单 11 条线：**✅1~9 + ✅11，仅 ❌10 明确不做**（10 通 + 1 不做）。
   （#3 列数 10-23 改权威值并真机验收；#8 客户端同步 10-24 结案 —— 物品形态的内容一定在
   被原版同步的槽位里，自己的通道 no-op 是对的，见 tech 文档 §6。）

   **✅ 真机验收（2026-10-23 用户实测）**：两个活背包倒汲 / 关界面不再刷第三方 ERROR /
   储罐插件动态列数（各尺寸含方块形态）/ 活漏斗高级 tooltip 容器信息 —— 四项全通。

   **剩余缺口**：无（#3 列数已改 `Source#columns` 权威值；#8 已结案）。
   仅 ❌10 世界语义明确不做（归活潜影箱）。
   **未定案 2 项**：嵌套上限放开时机（写死 1，等活潜影箱立项）· handler 获取开销（要实测）。

6.1 🟡 **客户端渲染没有「物品形态」数据源**（2026-10-24 定位 → **工具通道 2026-10-26 已实施，待真机复验**；信标光束仍未做）——
   四个宿主锚点开关全开后实测：活背包在玩家背包 / 箱子里，活 TNT ✅、活水车 ✅、
   工具主动模式 ✅、信标 buff ✅，但**活工具模型不显示、活信标没有光束**。
   根因是客户端压根不知道背包里有什么：
   - 工具模型（`LivingToolModelRenderer.render`）只枚举四条：① 本机背包逐槽
     ② 掉落物 ③ 方块容器（K2 的 S2C，**按位置**）④ 别人背包（S2C，**按玩家**）
     —— 背包内容不在任何一条里。
   - 信标光束（`LivingBeamRenderer.render`）同：`renderPlayerHost` 只扫
     `mc.player.getInventory()`，另两条按玩家 / 按位置。
   - 服务端也**从没发过对应的包**：`LivingToolHostSync.report` 要 `hostPos != null`
     （方块容器），`BeaconPlayerHostSync.report` 要 `getOwnerPlayer() != null` ——
     物品形态这两个都是 null ⇒ 不是包发错了，是**这条通道整个不存在**。
   - 🔴 **更根本（2026-10-26 查证，推翻本条原判断）**：**客户端根本读不到背包内容**。
     精妙的内容源是 `BackpackWrapper.BackpackStorageContentsSource` ⇒ `BackpackStorage
     extends SavedData`（服务端全局，`Map<UUID, CompoundTag>`），物品上只存
     `STORAGE_UUID` 组件；客户端只有一个 `clientStorageCopy`，由精妙自己的
     `BackpackContentsPayload` 填充（开 GUI 时 `BackpackContainer` 发 / 悬停 tooltip 时
     `RequestBackpackInventoryContentsPayload` 请求）。
     ⇒ 原判断「背包内容存在物品组件里，客户端本地读得到」**是错的** ⇒ **b 档不成立**，
     「自己看得见」也必须走 S2C。
   - 原来记的第二个理由（槽位同步用 `ItemStack.matches`、检测不到组件变化）**仍然成立**，
     但已不是主要障碍 —— 即使组件变化能被检测，背包物品栈本身也没变（内容不在它身上）。
     ⇒ tech §6-#8 的结论要补一条边界：「内容一定处在被同步的槽位里」仍成立，
     **「同步会及时发生」不成立**（组件级变化不触发比对）。
     ⚠️ **2026-10-31 收窄**：这句话只对「外层装背包的槽位」成立；**打开的背包 GUI 里**
     组件翻转的及时性已由 `syncItemFormSlot`（按容器 UUID 直发内层槽位包）补上
     （真机回归：活水车在背包 GUI 转向不刷新）。本条剩余范围（工具模型 / 信标光束
     的 S2C 通道）不受影响 —— 那是「外层槽位标脏 + 渲染数据下发」，不是槽位包。

   **要补的是三件事，缺一不可**：
   - a. **脏消息要能递出物品形态**（地基）：内层 ctx 写回时把外层装背包的槽位标脏
     + bump 修订，否则客户端读到什么都是旧的。
   - b. ~~客户端扫本机背包、本地读内容~~ **不成立**（见上，内容在服务端 SavedData）。
     客户端仍要加数据源，但数据只能来自 S2C；它**不需要扫背包** —— 包里带位置就够
     （渲染器只需要「位置 + 渲染状态」，不需要背包物品本身）。
   - c. **远程可见性**：别人背包里的内容别的客户端无从得知 ⇒ 需要一条 S2C。
     形状照抄 K2，但键用**容器 UUID**（去重与身份），**位置取外层 anchor**
     （`AtBlock` / `AtPlayer` / `AtEntity` —— 内层 ctx 的 `getHostAnchor()` 已经答了）。
   **分档（2026-10-26 修正）**：原「a + b / 再 c」分档**作废**（b 不成立）。
     ⇒ **a 与 c 是同一件事的两面**：a 是触发时机（内层写回标脏），c 是通道
     （按容器 UUID 下发渲染数据）。最小版 = 工具 + 信标共用一条「位置 + 渲染状态」的
     S2C，客户端按位置渲染、不依赖本地能否找到背包物品。

   **✅ 进度（2026-10-26）**：**工具通道已实施** —— `K2` 宿主键 `BlockPos` → `HostRef`
   （方块 / 玩家 / 实体），客户端 `HostOrigin` 一处解析宿主坐标；
   **信标已接（同日）**：`containerUuid` 决定「发不发自己」。**待真机复验**。

   ℹ️ **复制品不防、只给自查**（用户定）：中键复制会连 UUID 一起复制 ⇒ 两个背包共享数据。
   活背包 tooltip 显示容器 ID 短码（高级提示给完整 UUID + 提示），两个 ID 相同就是复制品，
   取消活化再重新活化即换新身份。见 [tech §5.6](tech/living-backpack-tech.md)。

   ✅ **同一宿主多背包的覆盖已修（2026-10-26）**：`HostRef` 加 `hostSlot`，
   来源 `ContainerContext#getHostSlot()`（tick 路径传 `entry.slotIndex()`）。
   原来两个背包在同一宿主上会撞成一条、后写覆盖先写。见 [tech §5.7](tech/living-backpack-tech.md)。
   ⚠️ 同源缺口（不是 bug，是结构）：客户端辅助 / 可视化三条线
   （`LivingToolPlayerSync.collectAssistTools` / `LivingToolAssist.assistTools` /
   `LivingWeaponAssist`）都只扫 `player.getInventory()` ⇒ **无记忆（被动模式）的
   工具 / 武器在背包里注定什么都不做**。要不要让"背包内容算装备"是独立玩法问题。

6.2 ✅ **宿主锚点只接了一半**（2026-10-24 定位 → **10-25 已修**）——
   两处下游都在问容器自己，物品形态两个字段都是 null：
   - **信标**：`BeaconFunction.tick` 按 `getBlockPos()` / `getOwnerPlayer()` 分派 ⇒
     光束 / 开盖 / 玻璃色 / 联机广播全部不执行（只有 `applyEffects` 吃到了 hostPos
     ——「buff 生效但没光」的真因）。
   - **工具**：`hostBlocks`（「别挖自己容器」黑名单）取自
     `getAssociatedBlockPositions()` + `getBlockPos()`，物品形态两者皆空 ⇒
     在箱子里射线起点 = 箱子方块中心，第一个穿到的格子就是那只箱子：
     记过类型 ⇒ 停住（完全没反应）；没记类型 ⇒ **挖自己所在的箱子**。

   **修法（同一原则）**：抽出 `effectiveAnchor(context)`（容器自己的锚点，物品形态
   没有 ⇒ 开关打开时借宿主的），**取点与下游分派共用它** ——「宿主是谁」只问一次，
   不许回头问容器自己的身份。信标分派改成 `anchor instanceof AtBlock/AtPlayer`；
   工具黑名单加一条「`AtBlock` 时把那一格算进去」。

   **已知局限（未修，需先拍板）**：锚点是单个 `BlockPos`，拿不到宿主的完整位置列表
   ⇒ ① 大箱里背包的信标，`beamPos` 只能取锚点那一格，算不出「信标在前半还是后半」；
   ② 大箱里背包的工具，另一半箱子不在黑名单内。要修得加
   `ContainerContext#getHostBlockPositions()`（新增 API，见设计稿 §6-4）。

   ⚠️ **信标在玩家身上的背包里**：修好后**背的人自己看不到光束** —— 客户端本机渲染
   只扫 `mc.player.getInventory()`，扫不到背包内容；只有身边的人看得见（S2C 广播）。
   补自己那条归 TODO 6.1-b。

## 活武器（2026-10-10 自 `living-weapon-tech.md` §0/§9 迁入，D-doc-06）

1. ⏳ **蓄力型**（弓 / 三叉戟）—— **设计已定稿**（免录制方案，2026-09-30），
   设计稿全文见 `buffer/living-weapon-design.md`；**待拍板 4 项**（弹药经济学 /
   回充触发门槛 / 回充时长可配 / Crossbow 一期已定排除）见设计稿
2. ⏳ **PVP** —— 需先定义「敌对关系」判据（现为硬排除所有 `Player`）—— `living-weapon-tech.md` §9
3. ⏳ **R3「记仇」** —— 被某生物击杀 ⇒ 半径 32 内自动追踪攻击（D4 拍板**先不做**）；
   配套 U3「记仇搜索降频」建议。规则本体见 [buffer/living-weapon-design.md](buffer/living-weapon-design.md) §1.5 / §2.7

## 活TNT（2026-10-13 记）

1. **爆炸规模化游戏内组合验收（D-tnt-03）** —— 极限规模已实测：无尽箱子
   `300 × 2,147,483,647 = 644,245,094,100` 个活 TNT 在出生点引爆流畅；当前加载范围迅速
   清空，连续传送在约 320 万格处观察到边界，与理论半径 `3,210,595.19` 格一致。
   这验证参数化建档与自然加载破坏，不表示未加载范围被预生成。剩余组合项：混合档掉落时序、
   未就绪到 FULL 的补炸、重建后重载保留、新 epoch 再炸、跨维度 / 正常重启续炸、容量降级、
   换存档清理及独立光照表现。约束与自动化入口见
   [TNT tech §4.6](tech/living-tnt-tech.md#46-规模化定案与验收边界d-tnt-03)；全部实机项通过后再分流
   [设计来源](buffer/living-tnt-explosion-design.md)。
2. **批量破坏高度图实机验收** —— SUPER 空区块重置与 HIGH_YIELD 删除列更新已接入；
   延迟方块实体清理已通过频繁 SUPER 实测（共清 8368 条 pending NBT，DUMMY / 空气 BE 警告均 0）。
   剩余用新爆炸验证不再按旧地面浮空刷怪、雨雪/剩余地面/客户端高度正确及极限爆炸仍流畅；
   已完成水印的历史空洞不自动修复。机制与边界见 [TNT 批量破坏修复](tech/living-tnt-tech.md)。

3. **本轮 TNT 正确性实机验收** —— 新爆炸验证：正负坐标镜像爆坑；床/工作站/钟被
   HIGH/SUPER 清除后村民不再认领或寻路，保存重进仍无幽灵 POI；超大半径即时实体伤害
   不因理论 AABB 扫描卡顿。自动化入口见 `ExplosionParamsTest` / `ExplosionPoiCleanupTest` /
   `ExplosionComponentDamageTest`；旧在途负坐标位图与旧存档幽灵 POI 不迁移。

> 求和溢出已于 2026-10-27 改 long + 计数守卫（`ExplosionComponentCountTest`），
> 不再作为未修需求；原事故留在设计稿 §1.4。本轮不填测试条数或未经测量的 O(1) / TPS 保证。

## GUI 交互（2026-10-31 自 gui-interaction-redesign.md 收口登记，D-doc-06）

1. ⏳ **活指针模式**（步骤 3 = E2a 点击活化 + E2b 悬停配方向）—— 未实现；
   设计与已定稿的 Q2/Q3/Q4/Q6 见 [buffer/gui-interaction-redesign.md](buffer/gui-interaction-redesign.md) §4 表 / §5。
2. ⏳ **框选批量活化**（步骤 4 = E2c）—— 未实现；Q3/Q5 已定案（框选 = 只活化、矩形覆盖即选中），
   见 [buffer/gui-interaction-redesign.md](buffer/gui-interaction-redesign.md) §4.2。
3. ⏳ **E1 增强（可选）**：拖动 + 位置持久化已落地（2026-10-10，存 `config/living_item/button_layout.json`）；
   **吸附 / 碰撞避让 / 显示开关**当轮明确不做，要做再按设计稿 §4.1。
4. ⏸ **精妙界面隐藏槽的覆盖层漏画（暂缓，未实机复现）** —— 精妙存储 / 背包滚动或搜索隐藏储物格后，
   活流体、活地狱门门面、作物大图和魂符女仆预览等独立补画路径可能仍尝试绘制隐藏格；不是槽位数据丢失。
   先用真实模组验证滚出、滚回、搜索隐藏和清空搜索。复现后由容器界面统一提供真实可见槽和视口，
   各覆盖层沿用自己的显示规则（作物按格分段、魂符不硬裁成单格）。先前只过滤流体与门面的补丁已撤回，不逐个渲染器加判断。

## 渲染态广播 · 后续验证（三步已收口，见 D-render-01）

1. ⏳ **第 5 个世界可见活物品**出现时验证「不新增包类 / 缓存类」判据；包体实测与
   tooltip 通道是否纳入未定。触发门见
   [architecture-evolution-roadmap.md](buffer/architecture-evolution-roadmap.md) 阶段 2.6。

## 2026-10-27 审查后续 · 代码与文档口径对齐

> 原「代码与文档口径对齐台账」的 A1~A8 已全部收口，结论分别落入
> `D-tnt-02` / `D-map-01` / `D-container-18`、各 tech 文档与 [三判据](guides/unit-testing.md)；
> 2026-11-07 按「都不问 ⇒ 删」删除台账本体（git 保历史），**仅把尚未完成的 B1~B12 移交本页**。
> 原始发现见 [审查摘要](archive/2026-10-27-全项目审查报告.md)，其中完成范围、修复数量、
> 已修项目与因果推断有误记，保留历史但不再作为验收依据。
> 用户已明确：**TNT没锚点不炸；熔炉运行过程数据不随搬运保留；地图指哪传哪，不按地形替玩家避险；
> 铜的红电信号不直接作世界红石输出，中继器逻辑对齐原版。** 不再将这些列为待选玩法。
> A4 飞艇传送（含误诊纠正）已落 [地图传送 §11.2.1](tech/living-map-ender-pearl-tech.md)；
> A5 停机重启 / A6 拆合重算已实施；A8「双箱只按一个容器提供一份产能」仍是**建议、未实施**。

## 活工具 · 系列扩展（2026-10-31 清点登记，D-doc-06）

> 回放链路**已实施**，现状见 [tech/living-tool-tech.md](tech/living-tool-tech.md)；以下为**未实现残留**（落地同步表口径）。

1. **容器内 GUI 三件套**（J 组，H3 已拍板「加」）—— ~~活斧手动槽内去皮~~ 已实装（2026-11-18，核心流程简单实测通过；边界项不再逐项验收，2026-11-19）；**刮铜 / 脱蜡 / 活铲铺土径**仍未实施（J3 定案 = 直接调原版方法、不写映射表；现存活锄头 GUI 仍是 `Tillables.TILLED_RESULTS` 手写映射表）。
   「谓词自查 `isLivingItem`」仍是红线（[farmland tech §3.1-3.2](tech/living-farmland-tech.md)）；「通配条目吞右键」已由 `InteractionRegistry.findInteraction` 匹配阶段过滤消除。
   **去皮子项**：已按用户拍板接入代码（2026-11-18，一整堆只请求一次基础耐久损耗），全量重跑与门禁通过；核心功能逻辑经用户简单实测正常（2026-11-18，未深入边界项；开发客户端 runClient 因 OpenGL 初始化失败未进入游戏）；仅手动去皮，刮铜/脱蜡/铺土径仍未实施。现状见 [活工具 §2.6](tech/living-tool-tech.md#26-槽内手动去皮)。边界项不再逐项验收（2026-11-19 用户确认）。
   **待实测（2026-11-18 登记；2026-11-19 用户决定：去皮边界项不再逐项验收，仅保留 transform 跨功能回归）**：
   - [ ] **共同 transform 回归**：原版及实际使用的第三方可精确写回容器里，活熔炉岩浆桶→空桶、普通煤炭熔炼、活酿造台瓶子转化与龙息残留物安置正常；后者仍按既有规则另寻归宿，不误当成整槽抽插回退。
   - [ ] **拒写边界**：若有可复现的只读/无精确写接口容器，核对岩浆桶替换失败不取得燃料；酿造瓶变换失败不计产出，全部未成时不扣材料（不承诺退还批次启动时已扣燃料）。无法找到真实容器时注明仅由自动夹具守卫，不标为实机通过。
2. ⏳ **系列边界探讨**（H 组待定）—— 活锄头判据层已纳入（`LivingToolRecorder.isLivingTool` 含 `HOE_DIG`），待定的是 GUI 层是否收编（H1）/ 斧铲**世界层**辅助
   做不做（H2 倾向先不做）。**活剑已落地**（2026-11-07：`SWORD_DIG` 纳入工具判据，双身份同斧子，
   见 [living-tool-tech.md](tech/living-tool-tech.md) §4.1）。**活剪刀 v1 已落地**（同日，用户定不扩大：
   `SHEARS_DIG` 判据；挖掘（羊毛/蛛网/树叶/藤蔓）与剪植物顶端（`SHEARS_TRIM`，补丁后经
   `getToolModifiedState` 发事件 ⇒ 现有录制/回放链直接可用）全现成）。**剪刀残余待做**：
   剪蜂巢/南瓜雕刻（block 侧 `useItemOn`，L36 边界，需能力面收窄分支）/ 剪羊毛等（实体侧
   `mobInteract`，需新增「实体交互回放」分支 + 新记忆形态，官方入口 `fake.interactOn`）。
   **活钓鱼竿**
   （同日调研）：非射线族 —— `use()` 是抛/收切换 ⇒ 需 phase 状态机 + 咬钩探测（`nibble` 私有，
   需 @Accessor）+ 战利品路由（掉落物飞向假玩家会被 `playerTouch` 吞），只做自主模式，另出设计稿。
3. ⏳ **活剑 / 活剪刀 v1 / 辅助攻击直连的实机复验（2026-11-07 挂起，用户定「现在不测试」）** ——
   三项均已提交、单测与五门禁全绿，只差游戏内验证：
   ① **活剑双身份**（`6c040c98`）：无记忆活剑挖树叶/作物/竹子 → 辅助挖掘**出力** + 飞挖掘环，
   挖普通方块**不出力**（出力谓词 `getDestroySpeed>1.0`）；双记忆剑有怪打怪、没怪挖树叶。
   ② **活剪刀 v1**（`660d2498`）：无记忆剪挖羊毛/树叶/藤蔓/蛛网 → 同上（蛛网走掉落重算归属）；
   录挖掘记忆后自主回放；右键剪植物顶端（海带/洞穴藤蔓尖）→ 录交互记忆 → 回放修剪，剪完天然停。
   ③ **辅助攻击直连**（`528eb1ef`，11-06）：怪掉坑里只露头时辅助照样出手（旧射线方案在此误判隔墙）；
   横扫多只时事件按受击怪逐个触发，但**每把无记忆活武器受冷却闸门约束，一拍内只对第一只（即主目标）补刀**
   —— 后续怪只是空触发，别误判成「横扫没补满」的 bug；直连方案保证补的就是事件里那只
   （旧射线方案会打到射线上更近的别的怪）；雪球/箭等「账算在玩家头上」的远程伤害**也触发**补刀，
   用户拍板有意保留（口径见 [weapon §9](tech/living-weapon-tech.md)）；
   自主模式回归 [武器 tech §10](tech/living-weapon-tech.md) 第 2-6 项。
   判据与链路见 [tool §4.1](tech/living-tool-tech.md) · [weapon §9/§10](tech/living-weapon-tech.md)。

## 活工具 / 活背包 · 2026-10-27 全项目审查挂起项（P3，未定先后）

> 2026-10-27 审查修掉了 2×P1（K2 跨维度抽干、末影箱口径）与 1×P2（手持背包），
> 见 changelog 同日节。以下是当时记录、评估后**暂不修**的 P3。

1. ✅ **工具速度两端乘区已收口（2026-12-19）** —— 原挂起项：服务端 FakePlayer 镜像部分属性、
   客户端独立速度公式。现两端共用纯函数 `LivingToolAssist#assistDigSpeed`（基础速度 + 效率²，
   不乘主人属性/药水/水下乘区），服务端辅助加成不再走 FakePlayer；`LivingToolHostSync#sameTool`
   补 `speedEquivalent`（除 DAMAGE 外组件比较）防客户端缓存陈旧。见 changelog 2026-12-19。
2. ⏳ **开关关时背包工具仍被渲染**（已知副作用，tech §5.8 有留痕）—— 根治需协议区分
   「为辅助上报」与「为渲染上报」（Entry 加渲染门控位），动协议，等有第二个诉求再说。
3. ✅ **客户端速度公式与 FakePlayer 的缝隙已收口（2026-12-19）** —— 水下 / 离地 `/5`、`DIGGING`
   等环境乘区原先两端不对齐；辅助加成现为两端同一纯函数（不乘这些乘区，只作用于玩家基础速度），
   见 #1。
4. **活武器背包辅助口径已核对** —— 当前逐把回放，实际出手各自承担耐久；
   挖掘速度 2026-12-20 起也改为「一视同仁逐把相加」（取消 2026-10-27 的“背包只取最高”），
   与武器侧同口径，不再有不对称限制。第三方容器写回正确性另作验证，不混成攻击限制。
5. ⏳ **`ToolRenderState` 不含射线微调（tuning）** —— 两个渲染器从 K2 副本读 tuning，
   而去重键不含它；今日安全（tuning 只写主手、主手不进 K2），将来若允许对容器内工具
   配置微调即静默失效。建议在 `ToolRenderState` 注释记边界。
6. ⏳ **`HostOrigin` ENTITY 分支每帧 O(实体数) 线性扫** —— 条目个位数时可接受，
   量大后换 `level.getEntity(uuid)` 类查询。
7. ⏳ **自玩家双光束** —— 顶层信标 + 背包信标同时激活时本机玩家看到两根光束同点
   （视觉重复，非功能错误）。
8. ⏳ **同箱多背包信标开盖键形错配** —— `BeaconChestHost` 按 `containerKey` 归组，
   物品形态背包按各自 cuuid ⇒ 同箱两枚不同背包的信标是两组、同一箱口，取走一枚后
   另一枚 20t 节流未到时盖子最多关 1 秒再弹开（视觉闪烁）。
9. ⏳ **嵌套背包是 K2 渲染盲区** —— 背包里的背包不产出 HostRef（与「只展开一层」
   口径一致，属已知设计边界）；建议在 `living-backpack-tech.md` 渲染节标注为静默限制。
10. ⏳ **`LivingToolPlayerSync.same` 用全组件比较（含耐久）** —— 比 K2 的
    `ToolRenderState` 宽 ⇒ 每破坏一个方块多一次重发（方向是多发、量级小），
    与「渲染依赖清单只有一份」的原则不一致，顺手统一。
11. ⏳ **背包在方块容器里的渲染门盲区（2026-10-28）** —— 活背包放进箱子时其内容按
    方块宿主上报 ⇒ `tool_and_weapon` 关闭时这类背包里的工具模型仍渲染
    （[living-tool-tech](tech/living-tool-tech.md) §6.1 已知局限；玩家/实体身上的背包已正确关门）。
    根治需 K2 条目带「功能休眠」标志（协议变更）。

## 活耕地 · 取消活化返还（待做）

- 参照[活树苗的退出规则](tech/living-sapling-tech.md)：取消活化返还实付种子和已冻结但尚未交付的收成；沿用活箱子的返还入口，不与放回世界的流程合并。

## 活树苗 / 活耕地 · 产出槽预览渲染（2026-12-01 记，与活耕地一起探讨）

- **现状**：产出槽的小苗/作物预览走屏幕坐标匹配（统一入口 `StorageSlots.upper(menu, slot)`；耕地私有 `findSlotAbove` 已删）。玩家背包 GUI 里快捷栏在背包**下方** —— 背包首行在 tick 侧的上邻是快捷栏（索引 9 → 0，已能正常出货），但界面上那格没有上方槽 ⇒ **不画预览**。只影响提示，不影响交付。
- **2026-12-03 已做**：上邻查找收编到 `StorageSlots.upper`；树苗上槽小苗从种子物品图标改为树苗方块默认态模型（方块解析失败回退物品图标），并补上与耕地同口径的帧级防双画认领。**遗留**：背包首行预览仍不画——交付（逻辑网格）与预览（屏幕坐标）两套口径未合并，是否改判据 / 改挂点待统一决策。
- **用户拍板（2026-12-01）**：这条渲染问题暂不单独处理，留到与活耕地的产出槽预览一起探讨时统一决策（两者的坐标匹配口径同源，分开改会分裂）。

## 活树苗 · 第三方兼容的三堵墙（2026-12-02 收口）

- **第一堵「能种在哪」—— 已拆**：`canPlant` 改问原版 `BlockState#canSurvive`，用 `SoilProbe`（纯内存 `LevelReader` 代理，只认一格土壤 + 光照常数 0）当世界。`Soil` 枚举整段删除，三处偏差归位（菌收窄 10 种基底、蘑菇误许耕地、蘑菇误拒暗处）。第三方土壤只要实现 NeoForge `canSustainPlant` 钩子即自动接入，不需要我们的注册 API。
- **第二堵「长成什么」—— 已拆（2026-12-01）**：`TreeGrower` 是 `final`、七个字段全 `private final`，`Registries.BLOCK_TYPE` 的 codec 只按名字查表、没有分发路径。已铺 `GrowerAccess`（L3 契约 + 反射兜底）与四个 accessor mixin（L4），`isSeed` 随之从 14 项白名单改成**结构判据**，模组树苗自动纳入；`PROFILES` 手抄表整段删除。**边界（见 tech §2.2）**：`BlockGrowFeatureEvent` 的动态改写不追（补发事件等于让别人的 handler 跑在假世界上）；「自定义方块类」靠 `#minecraft:saplings` 兜底认出来，但读不到生成器 ⇒ 明确拒绝（`UNREADABLE`），要真支持得让模组提供声明入口。
- **第三堵「种得出来」—— 有闸门，覆盖度仍是硬上限**：`WorldGenLevel` 继承 `ServerLevelAccessor`，`getLevel()` 要真 `ServerLevel`；NeoForge 不提供任何空实现。**2026-12-13 更新**：`getLevel()` 代理固定返 `null` 不再中止（无真实 `ServerLevel`，调用钩子须自行防空）—— 起因是 ATM10 的 StructureOverlapless 在 `Feature.place` HEAD 注入，先取 `level.getLevel()` 查结构占用索引，撞上未实现方法把原版树苗全拒成 `SAMPLE_GAP`；其 `isFeatureBlocked` 对 null 防空（白名单外直接放行、索引表 `get(null)` 为空）；**2026-12-14 真机复跑：橡木 / 丛林 / 深色橡木正常出货**。`getBiome` / `getChunk` 仍是缺口。2026-12-01 起：① `abort(原因)` 记下被哪个方法挡住（DEBUG），② 试种闸门保证「种不出来」当场拒绝，并用 `SaplingHint` 在容器界面内持续提示（动作栏会被界面挡住，不能用于此）。**实测（2026-12-01 ~ 02）**：Twilight Forest 的矿石/时光树苗死在 `isOutsideBuildHeight`（已补，同时补 `isAreaLoaded`），修复后正常；高大暮色橡树是**结构树**（自定义 grower 改写 `growTree` 放结构），不可能虚拟采样，现在会被识别并明确拒绝。Bountiful Fares 的棕榈（物品是椰子）要求周围有水，靠 `SoilProbe` 水下档修复。**结案**：白名单按实测方法名扩过两轮后停手 —— 剩下的缺口由试种闸门兜住（拒绝 + 具体理由），继续预猜方法名没有收益。逐项结论与设计边界见 [living-sapling-tech §2](tech/living-sapling-tech.md#2-第三方兼容)。
- **审查遗留（2026-12-02 外部审查；① 未修，② 2026-12-03 复核后撤销）**：① `LivingSaplingFunction#onDeactivated` 在返还中途失败时已改写栈为 REFUND、并掉落了部分物品，却返回 `false`，与 `LivingItemActivation` 的「false = 未清任何数据」契约不符 —— 实际不可达（`addFreshEntity` 几乎总成功），但下次 tick 会把剩余余额投到上槽而不是继续掉在脚下；② **已撤销**：原判「`#onPlaced` 的第二次 `seed.useOn` 直接调 `Item.useOn`，不经过 `CommonHooks.onPlaceItemIntoWorld` ⇒ 不触发 `EntityPlaceEvent` / 领地保护」不成立 —— `seed` 是 `ItemStack`，服务端 `ItemStack#useOn` 就走 `CommonHooks.onPlaceItemIntoWorld`（`ItemStack.java:366`），会发 `BlockEvent.EntityPlaceEvent`（`EventHooks.java:194`）；事件取消时回滚并返回 FAIL，`onPlaced` 正好走退苗分支。与真实放置的剩余差异只有两点：用脱离光标的副本栈（会多发一次 `UseItemOnBlockEvent` / `PlayerDestroyItemEvent`），落点固定在刚放置的基底正上方。
- **仍未验证（2026-12-02 记）**：① 模组树苗的**巨树模式** —— 4 的倍数堆叠走 mega 分支这条只验过原版，模组树苗没跑过（风险是「少一个模式」，不是出错）；② **模组草方块的地面整理** —— 标签化后在逻辑上正确，但没有真实模组验证，只在「模组草方块 + 巨树」同时出现时触发。
- **两个运行时耦合**（都是事件，不是 API）：
  - `BlockGrowFeatureEvent`：真实生长在 `TreeGrower.growTree` 里触发、模组可在此换树；我们的虚拟种植直接 `ConfiguredFeature.place`，**永远不触发它** ⇒ 用事件改写树形的模组，真实种植与活树苗产出会分叉（改 datapack JSON 的模组则跟得上，`SaplingSamples` 每次结算现取注册表）。
  - `AlterGroundEvent`：在 `AlterGroundDecorator.place` 里，**位于 feature 内部**，我们的代理跑得到 ⇒ 任何装了监听器的模组，其 handler 都会在假世界上执行，摸到未实现方法就 abort；失败会被试种闸门拦住并留下 `abort(原因)` 日志，但「装了 A 模组导致 B 树苗种不出来」仍然只对看日志的人可见。**已缓解**：地面整理口径改成标签判据（`#dirt` / `#nylium` + 耕地 + 黏土，显式排除 `rooted_dirt` / `muddy_mangrove_roots`），模组草方块通过 `onTreeGrow` 换成自家泥土也自动算整理，不再依赖手抄表。**剩余**：要不要为监听 `AlterGroundEvent` 的模组补代理方法，等真实反馈再定。

## 图标派生化 · 全模组推广（2026-12-01 记，2026-12-02 活树苗改走装饰器）

- **现状**：大部分活物品图标走 `item/generated` + `layer0` 指原版方块纹理（熔炉、漏斗、TNT、活耕地、活活塞…），每个物品一份 JSON，内容只差纹理名。
- **已做（并已改道）**：活树苗基底 13 种曾用 `addDerivedVariant` + `DerivedIconModel` 在烘焙期派生，删掉 12 个 `sapling_base_*.json`。2026-12-02 改成**渲染期装饰器覆盖**（`LivingSaplingSeedDecorator` + `SaplingBaseSprites`）：已种植时先 blit 方块侧面盖住 3D 模型，再叠种植物。两条路的取舍见 [living-sapling-tech 图标口径](tech/living-sapling-tech.md)：装饰器不需要包装模型、能覆盖模组基底，代价是底层模型仍画一遍；派生的纹理是「真替换」，适合需要独立几何的场合。
- **待做**：其余「图标 = 方块自身纹理压平」的条目逐项切到派生或装饰器，删对应 JSON；判据是「除 `layer0` 外没有自绘/多层/`display` 差异」。
- **不适用**：多层叠加（涂蜡铜块 `layer1`）、自绘纹理（TNT 点燃态、红石火把）、`builtin/entity` 3D（箱子/末影箱/水车）、需要方向或缩放硬编码的条目 —— 继续用 JSON。
- **代价**：`check_icon_resources.py` 看不见派生/覆盖（没有资源可查），只能实机烟测；失败会静默回退原版模型（不出紫黑格，但也意味着「图标没换」不会被构建拦下）。

## 活甘蔗 / 活仙人掌（柱形作物，主体已落地）

> 现行玩法与规则见 [living-stalk-crop-tech](tech/living-stalk-crop-tech.md)；设计稿留未定扩展位见 [buffer 活植株设计稿](buffer/活植株设计稿.md)。

- **第三方作物兼容（首版只认原版物品 `Items.SUGAR_CANE` / `Items.CACTUS`）**：① 类型兜底 instanceof 原版类及其子类未接；② 自定义方块标签收「柱形作物」未接；③ Data Map 按物品 ID 声明布局参数首版不建，留扩展位。
- **土壤承载 `canSustainPlant` TriState 钩子**：首版未接（树苗 `SoilProbe` 口径），留扩展位。
- **GUI 真机烟测**：模型层变体与基底装饰器观感待另一台机器验证——甘蔗结构态预览平面精灵、非结构态叠活标记白记；仙人掌结构态侧面精灵、非结构态顶面精灵（不叠白记）；已承接基底格盖方块侧面平面纹理、不叠白框；单层替换后不透出底层叠影。本机无 OpenGL 不起客户端。

## 未来活物品（2026-10-04 用户提出，功能池）

> ⭐ 三者**都不是**「新增一个功能」，而是**三台不同的机器**：
> ① ② 是**转化型**（消耗自身 → 改写目标物品，方向相反 ⇒ 一套机制两个朝向）；
> ③ 是**快照型**（活化时记录、取消活化时回放）。
> 记在这里是因为它们把「活化/取消活化这一刻能做什么」的边界顶到了极限 ——
> 该边界的现状分析与待决口径见
> [archive/activation-hook-refactoring-plan.md](archive/activation-hook-refactoring-plan.md)。
>
> 📌 **2026-10-04 已铺好的地基**（活化时机钩子已落地，契约见
> [api-contract.md §1.5](system-design/api-contract.md)）：三台机器的活化/还原**统一走门面
> `LivingItemActivation.apply`**；「玩家缺席」已是合法态（`Player` 可空 + 逐功能降级表），
> 且有**数据安全否决**通道（`onDeactivated` 返回 false ⇒ 不清任何数据）——
> 活箱子无玩家时正是靠它保住 27 格内容。
> ⚠️ **F1 / F2 落地时必须回来重评上下文模型**（是否需要 Context 对象 / 槽位参数）——
> 判据与「现在为什么不做」见该方案 §3.5。

| # | 活物品 | 语义 | 已复用 / 待造 |
|---|---|---|---|
| F1 | **活经验瓶** | **消耗自身**，把目标槽位的**非活**物品**活化**（创造方向） | 朝向 = `HasDirection`（WASD 现成）；范围/过滤 = 容器规则 + 漏斗过滤器 |
| F2 | **活凋零玫瑰** | **消耗自身**，把目标槽位的**活**物品去活化（终结方向，与 F1 严格对偶） | 同上 |
| F3 | **活纸**（蓝图） | **活化时**快照当前容器的**布局 + 内容**（活与非活都记）；**取消活化时**用玩家背包里的物品**还原布局**，并把还原出来的非活物品顺便活化 | ⬛ 快照是**唯一真正要新造**的东西（其余全部可复用） |
| F4 | **活木棍**（布局调试棒） | 参考原版调试棒：**右键方块容器调整该容器布局**，把布局的调整权交给玩家；无法解析布局的容器按 1×1 兜底布局运行（不猜常见列数，执行层不再为各玩法保留未知布局分支） | ⬛ 待造：调整交互（调整项 / 切换方式 / 撤销）、权限与物品归属、布局持久化范围（单容器 / 类型规则 / 学习记录）及与规则表优先级 |

**F1/F2 共用机制**（⇒ 实现时必须写成一套、两个方向）：

- 「消耗自身」= 减堆叠数 / 销毁，**朝向决定消费方向**（F2 ⇒ 凋零玫瑰原版语义是"凋零"，对得上）
- 目标槽位的圈定：全容器？玩家背包？跨容器？周围 N 格？⇒ 走 `ContainerRuleConfig` 的容器黑白名单 +
  `TransferPipeline` 的槽位过滤，**不要新造第三套过滤**
- ⚠️ **待拍板**：批量 `setLiving` 时**要不要派发各功能的活化钩子**（活末影箱要不要顺手绑定玩家？活纸还原出来的物品没有玩家上下文）
- ⚠️ **待拍板**：F2 去活化时，活箱子**已存物品要不要掉地**（否则数据静默消失）、活末影箱要不要清绑定

**F3 的四个硬问题**（想清楚再动手）：

1. **活按钮激活时物品在鼠标上（`carried`），不在任何槽位** ⇒「当前容器的布局」在活按钮路径上
   **没有定义**。要么改交互模型（槽位旁的按钮），要么明确规定「只在背包/箱子槽位内可激活」
   （与 [archive/activation-hook-refactoring-plan.md](archive/activation-hook-refactoring-plan.md) 同一个根问题）
2. **快照存哪** ⇒ 必须存**物品自身**（组件），才符合「状态跟随物品跨容器迁移」的既定原则；
   但容器 27 槽 × 物品 NBT 的**体积是硬约束**（要定上限与截断策略）
3. **还原的耗损** ⇒ 背包里材料不够时：部分还原？全不还原？「尽量还原 + 报告缺料」需要定
4. **还原时布局已变**（别人在容器里放过东西）⇒ 以快照覆盖，还是只填空位

**F4 活木棍**（2026-12-31 用户提出，先记玩法，未排期）：布局调整不再由核心包办或猜测，改由玩家用活木棍右键方块容器显式调整；配套口径是「无法解析布局的容器落到 1×1 单格兜底」——不猜常见列数，也不在领域里按玩法写未知布局分支；玩家用活木棍显式调整可升级为真实布局。实现前需定：活木棍如何调整（列数 / 行列 / 模板）、交互与撤销方式、权限与耐久/消耗、布局写在哪一层（单容器 / 类型规则 / 学习记录）以及非法布局（越界、末行缺口）的校验。

