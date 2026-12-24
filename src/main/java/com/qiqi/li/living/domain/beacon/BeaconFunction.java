package com.qiqi.li.living.domain.beacon;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.container.ContainerAnchor;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.Grid;
import com.qiqi.li.living.container.LidOpeners;
import com.qiqi.li.living.container.MultiblockShape;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.runtime.LivingItemClientCache;
import com.qiqi.li.living.runtime.RuntimeSegments;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 活信标的功能实现（技术文档 {@code docs/tech/living-beacon-tech.md}）。
 *
 * <p>职责（Phase 1~4 已全部落地）：tick 读下方一行 9 列底座柱高 → {@link BeaconPyramid}
 * 判级 → 遥测（{@link BeaconSegment}）发布 → 宿主（玩家 / 箱子）两路：buff 施加、
 * 箱子开盖保持 + S2C 同步、玩家联机广播；tooltip 文本层（等级 / 生效数 / 休眠三因）。</p>
 */
public class BeaconFunction implements LivingItemFunction {

    public static final String ID = "living_beacon";

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.is(Items.BEACON) && LivingItemManager.isLivingItem(stack);
    }

    @Override
    public String getFunctionId() {
        return ID;
    }

    /**
     * 效果配置（5 矿石槽）归属本功能 —— 取消活化时由框架 {@code clearLivingData} 统一清除。
     *
     * <p>⚠️ 2026-10-18 修（用户实测「取消活化配置效果不会被清除」）：本域接入时漏了这份
     * 自声明 ⇒ {@code BEACON_CONFIG} 成为孤儿数据（组件还在、无人认领）⇒ 取消活化后
     * 配置原样幸存、再次活化读到脏旧值。设计稿 §2.5 定的「取消活化清空」自此才真正落地。
     * 同族的 15 个域都声明了，唯信标漏了——{@code ComponentOwnershipTest} 已把本域纳入
     * 守卫范围（名单 + 扫描两处盲区均补），漏声明会立刻红。</p>
     */
    @Override
    public Set<DataComponentType<?>> getOwnedComponentTypes() {
        return Set.of(BeaconComponents.BEACON_CONFIG.value());
    }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
        if (level.isClientSide) {
            return;
        }

        for (SlotEntry entry : entries) {
            int slot = entry.slotIndex();
            if (slot < 0 || slot >= context.getSize()) {
                continue;
            }

            ItemStack stack = entry.stack();
            // 柱高与列存在性共用同一次槽位解析（2026-10-18 审查：原先各解析一次）
            int[] columnSlots = resolveColumnSlots(slot, context.getSize(), context.getWidth());
            long[] heights = heightsFrom(context, columnSlots);
            boolean[] exists = columnExistsFrom(columnSlots);
            int pyramidLevel = BeaconPyramid.resolveLevel(heights);

            // 效果计算（纯逻辑，BeaconEffects）：生效矿石效果；再生是等级的直接函数（见 applyEffects）
            BeaconConfig config = BeaconConfig.of(stack);
            int stackCount = stack.getCount();
            List<BeaconConfig.Entry> active =
                BeaconEffects.activeEntries(pyramidLevel, stackCount, config);

            // 遥测发布（tooltip 实时行 + 9 柱小金字塔面板共用）；等级每 tick 现算，不进组件
            ContainerRuntimeCache.update(context, slot,
                RuntimeSegments.EMPTY.with(BeaconSegment.INSTANCE,
                    new BeaconSegment.BeaconRuntime(pyramidLevel, heights, exists)));

            // 宿主（规则 1：玩家 / 箱子 / 实体容器，D-container-25）—— 未激活 = 完全死物 ⇒ 无 buff / 无光束 / 不开盖
            Vec3 hostPos = resolveHostPosition(context, level);
            if (pyramidLevel >= 1 && hostPos != null) {
                // buff 施加：照原版 80 刻节奏（时长 (9+等级×2) 秒 ⇒ 范围内永不掉效）
                if (level.getGameTime() % 80L == 0L) {
                    applyEffects(level, hostPos, pyramidLevel, active);
                }

                // ⭐ 宿主分派按【锚点】判，不按容器自己的身份判（2026-10-25 修）：
                //    旧写法问 context.getBlockPos() / getOwnerPlayer()，而物品形态这两个
                //    恒为 null ⇒ 两条分支都进不去 ⇒ 光束 / 开盖 / 玻璃色 / 联机广播全部
                //    不执行，只有 applyEffects 吃到了 hostPos —— 这就是真机「buff 生效
                //    但没有光」的成因（锚点已经传下来了，下游却在问别人）。
                //    「宿主是谁」只问一次，答完就用它。
                ContainerAnchor anchor = effectiveAnchor(context);
                if (anchor instanceof ContainerAnchor.AtBlock block) {
                    // 箱子宿主：开盖保持 + 近处同步
                    BlockPos hostBlockPos = block.pos();
                    if (isLiddedChest(level.getBlockEntity(hostBlockPos))) {
                        List<BlockPos> lidPositions = context.getAssociatedBlockPositions();
                        if (lidPositions.isEmpty()) {
                            // 物品形态没有自己的位置列表 ⇒ 用宿主那一格兜住。
                            // ⚠️ 大箱两半时只取锚点那一格，算不出「信标在前半还是后半」
                            //    （那需要宿主的完整位置列表 = getHostBlockPositions()，
                            //    属新增 API，见设计稿 §6-4 与 TODO 6.2 的已知局限）。
                            lidPositions = List.of(hostBlockPos);
                        }
                        // 光束起点 = 信标实际所在半箱（槽段归属按真实合并序，不按位置列表下标）
                        BlockPos beamPos = resolveBeamPosition(context, slot, hostBlockPos);
                        // 信标同列向上的容器玻璃色（客户端不开 GUI 读不到容器内容 ⇒ 随包下发）
                        List<Integer> glassColors = BeaconGlassColor.scanColumn(
                            slot, context.getSize(), context.getWidth(), context::getItem);
                        // 每枚信标一条宿主（2026-10-18 用户定「同容器多枚每枚一条」）：
                        // 键 = 容器 + 槽位 ⇒ 各自的等级 / 玻璃色 / 光束互不覆盖
                        BeaconChestHost.report(level.dimension().location(), context.getCacheKey(),
                            slot, beamPos, lidPositions, pyramidLevel, glassColors);
                    }
                } else if (anchor instanceof ContainerAnchor.AtPlayer at) {
                    // 玩家宿主：联机广播
                    // 世界玻璃色不随包下发（U3 方案 A：客户端本地读世界方块即可，含别人的光束）；
                    // 容器玻璃色必须下发（客户端看不到别人背包内容）
                    //
                    // ⚠️ containerUuid 决定「这条要不要也发给他自己」：
                    //     普通形态客户端读得到自己的物品栏（本机渲染更实时）⇒ 不发自己；
                    //     **物品形态容器的内容在服务端 SavedData**，客户端读不到 ⇒ 必须发自己
                    //     （2026-10-26 真机：背包背在身上时活信标没有光束，放箱子里却有）。
                    BeaconPlayerHostSync.report(at.player().getUUID(), context.getContainerUuid(),
                        pyramidLevel,
                        BeaconGlassColor.scanColumn(slot, context.getSize(), context.getWidth(),
                            context::getItem));
                } else if (anchor instanceof ContainerAnchor.AtEntity entityAnchor) {
                    // 实体宿主（船 / 矿车 / 生物背包 / 掉落物）：buff 已在 hostPos = 实体位置施加；
                    // 光束 / 联机走实体键通道——没有「自己那份不发」（主人物品栏里没有信标，
                    // 所有跟踪者含主人都靠包，D-container-25）
                    BeaconEntityHostSync.report(entityAnchor.entity().getUUID(), pyramidLevel,
                        BeaconGlassColor.scanColumn(slot, context.getSize(), context.getWidth(),
                            context::getItem));
                }
            }
        }
    }

    /**
     * 宿主位置（规则 1：玩家 / 箱子 / 实体容器）—— 无效宿主返回 {@code null}。
     *
     * <ul>
     *   <li><b>方块容器</b>（{@code getBlockPos() != null}）：只有<b>有盖子的箱子</b>算宿主——
     *       判据 {@link #isLiddedChest}（容器层 {@link LidOpeners} 注册口，2026-12-10 升级）：
     *       原版箱 / 陷阱箱 / 铁箱子全家自动覆盖；木桶 / 潜影盒 / 漏斗等不是。
     *       ⚠️ <b>末影箱方块压根到不了这条判定</b>：它不暴露 {@code ItemHandler.BLOCK} 能力面
     *       ⇒ 世界容器扫描（{@code processContainerAt}）发现不了它 ⇒ 其内容由
     *       {@code processEnderChest} 按<b>玩家锚定容器</b> tick（{@code EnderChestContainerContext}，
     *       键 {@code player_<uuid>_ender_chest}，positions 空）；其 {@code getAnchor()} 为
     *       {@code AtPlayer(主人)}（2026-12-20 改口径：末影箱里的活物品取玩家所在位置）
     *       ⇒ 末影箱里的信标按玩家宿主开光、施 buff。</li>
     *   <li><b>非方块容器</b>：玩家背包取主人位置；<b>实体容器</b>（船 / 矿车 / 生物背包 /
     *       掉落物）取实体位置（2026-11-12 D-container-25，原「无主人 ⇒ null」保守默认翻转：
     *       buff 中心 = 实体位置，光束锚点在渲染侧取宿主顶面）。</li>
     * </ul>
     */
    /**
     * 本次要用的锚点 —— <b>「宿主是谁」只问一次，取点与分派共用它</b>。
     *
     * <p>容器自己的锚点；物品形态自己没有 ⇒ 玩法开关打开时借宿主的
     * （{@code GameplayConfig#beaconUsesHostAnchor()}，默认开）。</p>
     *
     * <p>⭐ 2026-10-25：抽出本方法是为了让 {@link #resolveHostPosition}（取点）与
     * {@link #tick} 里的宿主分派用<b>同一个</b>锚点。此前分派绕回去问
     * {@code getBlockPos()/getOwnerPlayer()}，物品形态两个都是 null
     * ⇒ 光束 / 开盖 / 联机广播全不执行（buff 却生效）——「有 buff 没光」的真因。</p>
     */
    // 包级可见：供单测验「取点与宿主分派同源」（见 BeaconHostDispatchTest）。
    @Nullable
    static ContainerAnchor effectiveAnchor(ContainerContext context) {
        ContainerAnchor anchor = context.getAnchor();
        if (anchor == null && GameplayConfig.beaconUsesHostAnchor()) {
            anchor = context.getHostAnchor();
        }
        return anchor;
    }

    /**
     * 光束起点 = 信标所在部件。多方块槽位归属走 {@link ContainerContext#getMultiblockShape()}
     * （按真实合并槽段序）；无形状（单方块 / 物品形态只有宿主一格）⇒ {@code hostBlockPos}。
     */
    // 包级可见：供单测钉槽段归属（BeaconBeamPositionTest）。
    static BlockPos resolveBeamPosition(ContainerContext context, int slot, BlockPos hostBlockPos) {
        MultiblockShape shape = context.getMultiblockShape();
        if (shape == null || shape.isEmpty()) return hostBlockPos;
        return shape.partOfSlot(slot);
    }

    // 包级可见：供单测验「实体宿主取点」（BeaconHostDispatchTest）。
    static Vec3 resolveHostPosition(ContainerContext context, Level level) {
        // 分类统一走 ContainerAnchor（2026-10-23 普查：此处原是与另外三处重复的一份三选一）
        ContainerAnchor anchor = effectiveAnchor(context);
        if (anchor instanceof ContainerAnchor.AtBlock block) {
            return isLiddedChest(level.getBlockEntity(block.pos()))
                ? Vec3.atCenterOf(block.pos()) : null;
        }
        if (anchor instanceof ContainerAnchor.AtPlayer at) {
            return at.player().position();
        }
        if (anchor instanceof ContainerAnchor.AtEntity entityAnchor) {
            // 实体宿主：buff 中心 = 实体位置（光束锚点在客户端渲染侧取宿主顶面，
            // 2026-11-12 D-container-25，原「不开光」保守默认翻转）
            return entityAnchor.entity().position();
        }
        // 无锚点（物品形态且开关关闭）⇒ 不开光。
        return null;
    }

    /**
     * 是否「有盖子的箱子」宿主 —— 判据走容器层注册口 {@link LidOpeners}：
     * 原版协议 {@code LidBlockEntity}（{@code ChestLidController} + 响应
     * {@code triggerEvent(1, ·)} 开盖协议 ⇒ 我们的 {@code blockEvent(1,1)} 开盖保持直接可用）
     * 兜底；联动模块注册的开盖器优先（自管盖子、不走原版协议的第三方箱子）。
     *
     * <p><b>覆盖矩阵</b>：原版箱 / 陷阱箱 ✅、<b>铁箱子全家</b> ✅（协议自动覆盖）、
     * 精妙存储箱 ✅（compat 注册开盖器）、木桶 ❌（开盖走方块状态）、潜影盒 ❌（自有动画）。
     * ⇒ 实现原版协议的第三方容器自动纳入；其余由 compat 注册，核心不认识第三方类型。</p>
     *
     * <p>⚠️ <b>末影箱不在本判据的射程内</b>：它虽是 {@code LidBlockEntity}，
     * 但其容器上下文 {@code getBlockPos()} 恒为 null（末影箱方块无 {@code ItemHandler.BLOCK}
     * 能力面，内容由 {@code processEnderChest} 按玩家锚定容器 tick），锚点是
     * {@code AtPlayer(主人)} —— 走 {@code AtPlayer} 分支而不是方块宿主分支；
     * 里面的信标按玩家宿主开光。故<b>不需要</b>为排除末影箱加任何特判。</p>
     */
    static boolean isLiddedChest(BlockEntity be) {
        return LidOpeners.isLidded(be);
    }

    /**
     * 施加 buff —— 照原版 {@code BeaconBlockEntity.applyEffects} 等价逻辑：
     * 范围 = {@code 等级×10+10} 的**立方体**（原版就是 inflate 出的 AABB 撑到世界高度，
     * 不是球体——审查时订正措辞）；范围内所有玩家获得「生效矿石效果 + 满级再生 II」，
     * 时长 {@code (9+等级×2)×20}、ambient + 显示粒子。
     *
     * <p>满级再生<b>无条件</b>（2026-11-08 用户拍板）：L4 恒给 II，与堆叠数 / 加倍 / 配置无关
     * ——不再做原版「II 吃掉次槽」的类比（2026-10-15 的三档规则已删）。</p>
     */
    private static void applyEffects(Level level, Vec3 hostPos, int pyramidLevel,
                                     List<BeaconConfig.Entry> active) {
        double range = BeaconPyramid.rangeBlocks(pyramidLevel);
        AABB area = new AABB(BlockPos.containing(hostPos)).inflate(range)
            .expandTowards(0.0, level.getHeight(), 0.0);
        int duration = BeaconEffects.buffDurationTicks(pyramidLevel);

        for (Player player : level.getEntitiesOfClass(Player.class, area)) {
            for (BeaconConfig.Entry entry : active) {
                player.addEffect(new MobEffectInstance(entry.ore().effect,
                    duration, BeaconEffects.amplifier(entry), true, true));
            }
            if (pyramidLevel >= BeaconPyramid.MAX_LEVEL) {
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
                    duration, 1, true, true));
            }
        }
    }

    /**
     * 读信标下方一行 9 列柱高 —— 以信标所在列为中心（偏移 ±4），越出容器边界列视为 0。
     *
     * <p>⚠️ 底座材质判定走 {@link BeaconBaseBlocks}（原版 {@code BEACON_BASE_BLOCKS} tag），
     * tag 在单测环境不加载 ⇒ 材质部分由游戏内验证兜底，纯槽位数学见
     * {@link #resolveColumnSlots}（已单测）。</p>
     *
     * <p><b>⚠️ 传入的 {@code targets} 必须来自 {@link #resolveColumnSlots}</b> —— tick 里柱高与
     * 列存在性<b>共用同一次解析</b>（2026-10-18 审查：原先两个包装方法各解析一次 ⇒ 每信标每 tick
     * 多算一遍 + 多分配一组 9 个 {@code Pos2D}）。</p>
     */
    static long[] heightsFrom(ContainerContext context, int[] targets) {
        long[] heights = new long[BeaconPyramid.COLUMNS];
        for (int c = 0; c < targets.length; c++) {
            if (targets[c] >= 0) {
                heights[c] = BeaconBaseBlocks.columnHeight(context.getItem(targets[c]));
            }
        }
        return heights;
    }

    /**
     * 纯槽位数学：信标下方一行 9 列的槽位下标（{@link BeaconPyramid#CENTER} = 信标本列；
     * 越出容器边界 = −1，柱高按 0 计）。
     *
     * <p>Slot 索引口径 9 列网格（背包 hotbar 第 0 行、主区 1~3 行）。</p>
     */
    static int[] resolveColumnSlots(int slot, int size, int width) {
        Grid grid = Grid.of(size, width);
        int[] targets = new int[BeaconPyramid.COLUMNS];
        for (int offset = -BeaconPyramid.CENTER; offset <= BeaconPyramid.CENTER; offset++) {
            targets[offset + BeaconPyramid.CENTER] = grid.offset(slot, offset, 1);
        }
        return targets;
    }

    /**
     * 纯函数：槽位下标 ≥ 0 ⇒ 该列存在（单测直接喂 {@code targets}）。
     *
     * <p>区分「空槽（差材料）」与「该列不存在（别填了）」：没有它，9 柱面板会把永远填不上的
     * 列显示成缺口（设计稿 §2.6.2 越界列 / 不可达兜底）。</p>
     */
    static boolean[] columnExistsFrom(int[] targets) {
        boolean[] exists = new boolean[BeaconPyramid.COLUMNS];
        for (int c = 0; c < targets.length && c < exists.length; c++) {
            exists[c] = targets[c] >= 0;
        }
        return exists;
    }

    /**
     * tooltip（设计稿 §2.6.1 定稿的三层分工：图标零改动 / 文本层只留面板表达不了的 /
     * 图形层管底座几何）。
     *
     * <ul>
     *   <li><b>状态行</b>（遥测缺失 ⇒ 不猜，只有静态层）：等级 + {@code 生效数/承载位}——
     *       分子 {@code min(堆叠数, 合格槽数)} 与 buff 共用 {@link BeaconEffects#activeEntries}
     *       单一事实源；分母 {@code min(堆叠数, MAX_SLOTS)} = 这摞能承载几个 buff（客户端本地算）；</li>
     *   <li><b>账本</b>：未激活 ⇒ 折叠成一行（U17「完全死物」）；否则逐行列
     *       <b>休眠三因</b>（档位不够 {@code 需 L{n}} / 堆叠数不够 {@code 信标不足}）。
     *       条目配色三态同待喂入菜单：生效=青 / 休眠=暗灰 / 遥测缺失=中性（不猜）；</li>
     *   <li><b>满级再生授予行</b>：账本末尾（{@link #appendRegenGrant}）——满级恒给 II，非满级不画；</li>
     *   <li><b>待喂入菜单</b>：未配置矿石 → 效果映射（喂锭引导，颜色三态，见
     *       {@link #appendFeedMenu}）；满级未加倍条目追加升 II 行动指令（不可操作的不显示）；</li>
     *   <li>底座几何与差额<b>不在文本层</b>（9 柱面板已表达，双写 = 双维护）。</li>
     * </ul>
     *
     * <p><b>配色落点（2026-11-08 实机踩坑）</b>：原版 {@code StringDecomposer} 逐<b>字面段</b>解析 §，
     * § 状态<b>不跨</b> {@code %s}/{@code %d} 参数边界、也不带进下一段 ⇒ 模板里的 § 够不到参数文本
     * （参数与后续段继承行的样式，默认白）。故<b>凡带占位符的行，颜色一律 {@code withStyle} 设在
     * Component 上</b>（行级整行着色 / 参数级单独提亮），lang 模板不带 §；
     * 无占位符的键（status / config_title / config_empty / feed_title）才保留 §。
     * 守卫：{@code BeaconTooltipTest} 注入 Language 后渲染级逐字符取色。</p>
     */
    @Override
    public void addToTooltip(Item.TooltipContext context,
                             Consumer<Component> tooltipAdder,
                             TooltipFlag flag,
                             ItemStack stack) {
        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.beacon.status"));

        BeaconSegment.BeaconRuntime rt = LivingItemClientCache.getCurrentTooltipData()
            .get(BeaconSegment.INSTANCE);
        BeaconConfig config = BeaconConfig.of(stack);
        boolean inactive = rt != null && rt.level() == 0;
        // 生效槽算一次、状态行与账本共用（2026-10-18 审查：原先同一次渲染算两遍）
        List<BeaconConfig.Entry> active = rt != null
            ? BeaconEffects.activeEntries(rt.level(), stack.getCount(), config)
            : List.of();

        // ── 运行时层 ────────────────────────────────────────────────
        if (rt != null && rt.level() > 0) {
            // 分母 = 这摞的「承载位」= min(堆叠数, 槽上限)：一个信标承载一个 buff。
            // ⚠️ 不能用裸堆叠数（堆 10 配 5 会显示 5/10，虚报 5 个不存在的空位），
            // 也不用 config.size()（提示不了「再加一个信标就能多上一个 buff」这个杠杆）。
            // ⚠️ 颜色必须 withStyle 上 Component：原版 § 码不跨 %s 参数边界（见类下「配色落点」注）。
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.beacon.level",
                greenNumber(rt.level()), greenNumber(active.size()),
                greenNumber(Math.min(stack.getCount(), BeaconConfig.MAX_SLOTS)))
                .withStyle(ChatFormatting.GRAY));
        }

        // ── 静态层：效果配置 ─────────────────────────────────────────
        if (inactive) {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.beacon.config_inactive", config.size())
                .withStyle(ChatFormatting.GRAY));
            if (config.size() == 0) {
                tooltipAdder.accept(Component.translatable("tooltip.livingitem.beacon.config_empty"));
            }
            return;
        }

        tooltipAdder.accept(Component.translatable("tooltip.livingitem.beacon.config_title"));
        if (config.size() == 0) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.beacon.config_empty"));
        } else {
            int index = 1;
            for (BeaconConfig.Entry entry : config.entries()) {
                Component suffix = Component.empty();
                if (rt != null && rt.level() > 0 && !active.contains(entry)) {
                    suffix = (entry.ore().unlockTier > rt.level()
                        ? Component.translatable("tooltip.livingitem.beacon.sleep_level",
                            entry.ore().unlockTier)
                        : Component.translatable("tooltip.livingitem.beacon.sleep_ingot",
                            requiredStacks(config, entry, rt.level())))
                        .withStyle(ChatFormatting.RED);
                } else if (rt != null && rt.level() == BeaconPyramid.MAX_LEVEL && !entry.amplified()) {
                    // 满级且未加倍 ⇒ 升 II 此刻可操作（行动指令；非满级不提示——不可操作的不显示）
                    suffix = Component.translatable("tooltip.livingitem.beacon.upgrade_hint")
                        .withStyle(ChatFormatting.GREEN);
                }
                // 三态配色（同待喂入菜单口径）：生效=青 / 休眠=暗灰 / 遥测缺失=中性不猜。
                // 三态共用同一份模板 ⇒ 状态只体现在行色上（模板内容完全相同，不拆三个键）。
                // 矿石名作为参数单独压成灰（元信息退后），休眠时与整行同色（不跳出来）。
                boolean dormant = rt != null && !active.contains(entry);
                ChatFormatting entryColor = rt == null ? null
                    : dormant ? ChatFormatting.DARK_GRAY : ChatFormatting.AQUA;
                MutableComponent entryLine = Component.translatable(
                    "tooltip.livingitem.beacon.config_entry",
                    index++,
                    Component.translatable(entry.ore().effectKey()),
                    entry.amplified() ? "II" : "I",
                    Component.translatable(entry.ore().ingot.getDescriptionId())
                        .withStyle(dormant ? ChatFormatting.DARK_GRAY : ChatFormatting.GRAY),
                    suffix);
                if (entryColor != null) {
                    entryLine.withStyle(entryColor);
                }
                tooltipAdder.accept(entryLine);
            }
        }
        appendRegenGrant(tooltipAdder, rt);
        appendFeedMenu(tooltipAdder, config, rt);
    }

    /**
     * 满级再生授予行 —— 落在<b>账本末尾</b>（2026-11-08 用户定，取代原「等级行下方独立一行」）。
     *
     * <ul>
     *   <li>再生也是身上的 buff ⇒ 与矿石条目同一列读完，不用跳两个区域；</li>
     *   <li>用「＋」<b>不占编号</b> ⇒ 不冒充第 6 槽（固定 5 槽，见 {@link BeaconConfig#MAX_SLOTS}）；</li>
     *   <li><b>满级无条件给 II</b>（同日用户拍板「就当满级奖励」）：与堆叠数 / 加倍 / 配置无关，
     *       所以只有两种形态——有（青）/ 无（非满级或遥测缺失，整行不画）；</li>
     *   <li>非满级不画；遥测缺失 ⇒ 不猜。</li>
     * </ul>
     */
    private static void appendRegenGrant(Consumer<Component> tooltipAdder,
                                         @Nullable BeaconSegment.BeaconRuntime rt) {
        if (rt == null || rt.level() < BeaconPyramid.MAX_LEVEL) {
            return;
        }
        tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.beacon.regen.ii", MobEffects.REGENERATION.value().getDisplayName())
            .withStyle(ChatFormatting.AQUA));
    }

    /** 等级行里的读数：绿色数字（行底灰，数字单独提亮）。 */
    private static MutableComponent greenNumber(int value) {
        return Component.literal(String.valueOf(value)).withStyle(ChatFormatting.GREEN);
    }

    /**
     * 待喂入菜单：未配置矿石 → 效果 的映射（喂锭引导，2026-10-27 用户定「加强引导」）。
     *
     * <ul>
     *   <li>空配置不画小标题 —— 上方 {@code config_empty} 规则行（喂法 + 成本）就是菜单的引子；</li>
     *   <li>颜色三态：当前可喂 = 绿（行动项）/ 档位锁定 = 暗（别试，需 L{n}）/ 遥测缺失
     *       = 灰（只标静态属性「L{n} 解锁」，不猜当前可否——同「遥测缺失 ⇒ 不猜」口径）；</li>
     *   <li>5 槽全配后菜单自然消失（5 矿石 = 5 槽，无剩余）。</li>
     * </ul>
     */
    private static void appendFeedMenu(Consumer<Component> tooltipAdder,
                                       BeaconConfig config, @Nullable BeaconSegment.BeaconRuntime rt) {
        List<OreType> remaining = BeaconEffects.feedSuggestions(config);
        if (remaining.isEmpty()) {
            return;
        }
        if (config.size() > 0) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.beacon.feed_title"));
        }
        for (OreType ore : remaining) {
            Component ingot = Component.translatable(ore.ingot.getDescriptionId());
            Component effect = Component.translatable(ore.effectKey());
            MutableComponent line;
            if (rt == null) {
                line = Component.translatable(
                    "tooltip.livingitem.beacon.feed_entry_unknown", ingot, effect, ore.unlockTier)
                    .withStyle(ChatFormatting.GRAY);
            } else if (ore.unlockTier > rt.level()) {
                line = Component.translatable(
                    "tooltip.livingitem.beacon.feed_entry_locked", ingot, effect, ore.unlockTier)
                    .withStyle(ChatFormatting.DARK_GRAY);
            } else {
                line = Component.translatable("tooltip.livingitem.beacon.feed_entry", ingot, effect)
                    .withStyle(ChatFormatting.GREEN);
            }
            tooltipAdder.accept(line);
        }
    }

    /**
     * 让某休眠槽生效所需的信标堆叠数（该槽在「档位合格」序列里的 1 基序号）。
     *
     * <p>休眠若非档位原因，必是 {@code min(堆叠数, 合格槽数)} 取前 N 时被截断 ⇒
     * 所需堆叠数 = 它的合格序号。tooltip 与 buff 共用 {@link BeaconEffects#activeEntries}
     * 同一口径，不会出现「tooltip 说生效、实际没 buff」。</p>
     */
    static int requiredStacks(BeaconConfig config, BeaconConfig.Entry entry, int level) {
        int ordinal = 0;
        for (BeaconConfig.Entry e : config.entries()) {
            if (e.ore().unlockTier <= level) {
                ordinal++;
                if (e.equals(entry)) {
                    return ordinal;
                }
            }
        }
        return config.size();
    }
}
