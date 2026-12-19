package com.qiqi.li.living.domain.sapling;

import com.mojang.logging.LogUtils;
import com.qiqi.li.living.api.LivingItemActivation;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.container.TickContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

public final class LivingSaplingFunction implements LivingItemFunction {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int FREEZES_PER_TICK = 2;
    /** tooltip 里待交付 / 待返还最多列几种，余下只报种数。 */
    private static final int TOOLTIP_PENDING_KINDS = 4;
    private static int freezeBudget;

    public static boolean isBase(Item item) {
        return SaplingProfiles.isBase(item);
    }

    @Nullable
    public static SaplingPlant plant(ItemStack stack) {
        return stack.get(SaplingComponents.PLANT.get());
    }

    public static boolean hasPlant(ItemStack stack) {
        return LivingItemManager.isLivingItem(stack) && plant(stack) != null;
    }

    /**
     * 种植门槛的判定结果 —— 交互谓词（{@code can_plant_sapling}）与悬停提示共用同一份判据，
     * 避免「提示说能种、点下去没反应」这类两边漂移。
     */
    public enum PlantCheck {
        /** 有空栈，或有一方不是活物品。 */
        NOT_LIVING,
        /** 光标物品不是可栽培的种植物。 */
        NOT_SEED,
        /** 目标是活物品，但不是活基底（不在 {@code #dirt} / {@code #nylium} 等集合里）。 */
        NOT_BASE,
        /** 基底上已经有种植物 —— 换种要先取消活化。 */
        ALREADY_PLANTED,
        /** 这块基底承载不了这种种植物（原版 {@code canSurvive} 拒绝）。 */
        SOIL_REJECTS,
        /** 种植物不够 —— 一堆基底消耗等量种植物。 */
        INSUFFICIENT,
        /** 只有巨树分支的种子，必须 4 株合种。 */
        NEED_MEGA,
        /** 可以种。 */
        OK
    }

    /** 种植门槛（与 {@code plant_sapling} 交互逐条一致）。 */
    public static PlantCheck checkPlant(ItemStack seed, ItemStack base) {
        if (seed.isEmpty() || base.isEmpty()
            || !LivingItemManager.isLivingItem(seed) || !LivingItemManager.isLivingItem(base)) {
            return PlantCheck.NOT_LIVING;
        }
        if (!isBase(base.getItem())) return PlantCheck.NOT_BASE;
        if (!SaplingProfiles.isSeed(seed.getItem())) return PlantCheck.NOT_SEED;
        if (LivingItemFunction.hasPlantedCrop(base)) return PlantCheck.ALREADY_PLANTED;
        if (!SaplingProfiles.canPlant(seed.getItem(), baseState(base))) return PlantCheck.SOIL_REJECTS;
        if (seed.getCount() < base.getCount()) return PlantCheck.INSUFFICIENT;
        if (SaplingProfiles.mode(seed.getItem(), base.getCount()).isEmpty()) return PlantCheck.NEED_MEGA;
        return PlantCheck.OK;
    }

    public static boolean canPlant(ItemStack seed, ItemStack base) {
        return checkPlant(seed, base) == PlantCheck.OK;
    }

    /** 是不是可栽培的种植物（结构判据 + {@code #minecraft:saplings} 兜底）。 */
    public static boolean isSeed(Item seed) {
        return SaplingProfiles.isSeed(seed);
    }

    /** 4 株合种是否走巨树分支（{@code mode} 没有可走的分支时恒 false）。 */
    public static boolean megaMode(ItemStack seed, int baseCount) {
        return SaplingProfiles.mode(seed.getItem(), baseCount).orElse(false);
    }

    static void setPlant(ItemStack stack, @Nullable SaplingPlant plant) {
        if (plant == null) stack.remove(SaplingComponents.PLANT.get());
        else stack.set(SaplingComponents.PLANT.get(), plant);
    }

    public static void beginTick() {
        freezeBudget = FREEZES_PER_TICK;
    }

    public static void drainSamples(MinecraftServer server) {
        SaplingSamples.drain(server);
    }

    @Override
    public boolean canApply(ItemStack stack) {
        return LivingItemManager.isLivingItem(stack) && isBase(stack.getItem());
    }

    @Override
    public boolean hasCrop(ItemStack stack) {
        return plant(stack) != null;
    }

    @Override
    public String getFunctionId() {
        return "living_sapling";
    }

    @Override
    public Set<DataComponentType<?>> getOwnedComponentTypes() {
        return Set.of(SaplingComponents.PLANT.get());
    }

    @Override
    public void addToTooltip(Item.TooltipContext context, Consumer<Component> add, TooltipFlag flag, ItemStack stack) {
        SaplingPlant data = plant(stack);
        if (data == null) return;

        add.accept(Component.translatable("tooltip.livingitem.sapling.title"));
        add.accept(Component.translatable("tooltip.livingitem.sapling.seed",
            new ItemStack(data.seed()).getHoverName()));
        var mode = SaplingProfiles.mode(data.seed(), stack.getCount());
        if (mode.isPresent()) {
            if (mode.get()) add.accept(Component.translatable("tooltip.livingitem.sapling.mega"));
        } else {
            add.accept(Component.translatable("tooltip.livingitem.sapling.need_mega"));
        }

        switch (data.phase()) {
            case PLANTED, SEEDLING -> add.accept(Component.translatable("tooltip.livingitem.sapling.progress",
                data.growthStage(), SaplingPlant.GROWTH_STAGES));
            case MATURE -> add.accept(Component.translatable("tooltip.livingitem.sapling.mature"));
            case HARVEST -> addPending(add, data.pending(), stack.getCount(), "tooltip.livingitem.sapling.pending");
            case REFUND -> {
                if (data.pending().isEmpty()) {
                    add.accept(Component.translatable("tooltip.livingitem.sapling.refund_empty"));
                } else {
                    addPending(add, data.pending(), stack.getCount(), "tooltip.livingitem.sapling.refund_pending");
                }
            }
        }
        if (data.partial() && (data.phase() == SaplingPlant.Phase.PLANTED
                || data.phase() == SaplingPlant.Phase.SEEDLING
                || data.phase() == SaplingPlant.Phase.MATURE)) {
            add.accept(Component.translatable("tooltip.livingitem.sapling.partial").withStyle(ChatFormatting.YELLOW));
        }
    }

    /** 待收获 / 待退回摘要：按当前堆叠数折算总量，最多列 4 种，余下只报种数。 */
    private static void addPending(Consumer<Component> add, List<SaplingPlant.Portion> pending,
                                   int copies, String labelKey) {
        if (pending.isEmpty()) return;
        List<SaplingPlant.Portion> sorted = new ArrayList<>(pending);
        sorted.sort(Comparator.comparingLong((SaplingPlant.Portion p) -> (long) p.count() * copies).reversed());

        MutableComponent list = Component.empty();
        int shown = 0;
        for (SaplingPlant.Portion portion : sorted) {
            if (shown >= TOOLTIP_PENDING_KINDS) break;
            if (shown > 0) list.append(Component.literal("、").withStyle(ChatFormatting.DARK_GRAY));
            list.append(Component.literal(((long) portion.count() * copies) + "× ").withStyle(ChatFormatting.GRAY))
                .append(portion.prototype().getHoverName());
            shown++;
        }
        if (sorted.size() > shown) {
            if (shown > 0) list.append(Component.literal("、").withStyle(ChatFormatting.DARK_GRAY));
            list.append(Component.translatable("tooltip.livingitem.sapling.more", sorted.size() - shown)
                .withStyle(ChatFormatting.DARK_GRAY));
        }
        add.accept(Component.translatable(labelKey).append(list));
    }

    /** 已种植基底对应的方块（取方块外观给图标装饰器用）。 */
    public static net.minecraft.world.level.block.Block baseBlock(ItemStack stack) {
        return baseState(stack).getBlock();
    }

    static BlockState baseState(ItemStack stack) {
        BlockState state = ((BlockItem) stack.getItem()).getBlock().defaultBlockState();
        var props = stack.get(DataComponents.BLOCK_STATE);
        return props == null ? state : props.apply(state);
    }

    static boolean canFertilize(ItemStack base) {
        var data = plant(base);
        return LivingItemManager.isLivingItem(base) && data != null && data.growing()
            && SaplingProfiles.canUseBoneMeal(data.seed());
    }

    public static ItemStack fertilized(ItemStack before) {
        if (!canFertilize(before)) return ItemStack.EMPTY;
        SaplingPlant data = plant(before);
        if (data == null) return ItemStack.EMPTY;
        ItemStack after = before.copy();
        setPlant(after, data.advance());
        return after;
    }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext container, TickContext tick, Level level) {
        if (!(level instanceof ServerLevel server)) return;
        for (SlotEntry entry : entries) {
            int slot = entry.slotIndex();
            ItemStack before = container.getItem(slot).copy();
            if (!hasPlant(before) || !StorageSlots.isStorage(container, slot)) continue;
            SaplingPlant data = plant(before);
            if (data == null) continue;
            if (data.growing()) {
                // 生长节拍：每 200 tick 一次机会、1/48 前进一阶（改这两个数就是改生长速度）。
                if (server.getGameTime() % 200 != 0 || server.random.nextInt(48) != 0) continue;
                SaplingPlant grown = data.advance();
                if (!commit(container, slot, before, grown)) continue;
                data = grown;
                before = container.getItem(slot).copy();
            }
            if (data.phase() == SaplingPlant.Phase.MATURE) {
                SaplingPlant frozen = freeze(server, before, data, container.lootOrigin());
                if (data == frozen || !commit(container, slot, before, frozen)) continue;
                data = frozen;
                before = container.getItem(slot).copy();
            }
            if (data.phase() == SaplingPlant.Phase.REFUND && data.pending().isEmpty()) {
                commit(container, slot, before, null);
            } else if (!data.pending().isEmpty()) {
                int above = StorageSlots.upper(container, slot);
                if (above >= 0) deliver(container, slot, before, data, above);
            }
        }
    }

    private static SaplingPlant freeze(ServerLevel level, ItemStack stack, SaplingPlant data,
                                       @Nullable BlockPos origin) {
        var server = level.getServer();
        if (!SaplingSamples.ready(server)) return data;
        // 模式在冻结时按当前堆叠数选表：4 的倍数走巨树，否则走普通。
        var mode = SaplingProfiles.mode(data.seed(), stack.getCount());
        if (mode.isEmpty()) return SaplingProfiles.isSeed(data.seed()) ? data : data.refund();
        var key = SaplingSamples.Key.forPlant(data.seed(), baseState(stack).getBlock(), mode.get());
        var sample = SaplingSamples.sample(server, key);
        if (sample == null) return SaplingSamples.pending(server, key) ? data : data.refund();
        if (freezeBudget <= 0) return data;
        // 掉落原点必须已加载：战利品链里的世界查询在未加载区块上会同步加载区块阻塞主线程
        if (origin == null || !level.isLoaded(origin)) return data;   // 无已加载原点 ⇒ 不掷骰，下轮重试
        freezeBudget--;
        return data.freeze(SaplingHarvest.roll(level, data.seed(), sample, origin));
    }

    static boolean commit(ContainerContext context, int slot, ItemStack before, @Nullable SaplingPlant after) {
        ItemStack next = before.copy();
        setPlant(next, after);
        return context.commitItemComponents(slot, before, next);
    }

    /**
     * 输出一轮：按当前堆叠数整数倍向上槽推每株份额，放得下整份才发，按实收推进余额。
     * 与活耕地 {@code tryOutputOnce} 同款——不预留、不止付、不重掷已冻结结果。
     */
    static void deliver(ContainerContext context, int slot, ItemStack before, SaplingPlant data, int above) {
        int copies = before.getCount();
        for (int index = 0; index < data.pending().size(); index++) {
            var portion = data.pending().get(index);
            ItemStack prototype = portion.prototype();
            int whole = (int) Math.min(Integer.MAX_VALUE, (long) copies * portion.count());
            ItemStack grown = context.getItem(above);
            int room = context.insertableSpace(above, prototype);
            // 空槽也要放得下每株一份：基底堆叠超过单槽容量时，零头进槽却记不了账。
            // 非空同类仍要求放得下整份，与原口径一致。
            boolean fullFit = grown.isEmpty()
                ? room >= copies
                : (ItemStack.isSameItemSameComponents(grown, prototype) && room >= whole);
            if (!fullFit) continue;

            // 订货量按 copies 整数倍向下取整，实发才与按份扣账对齐；
            // 容器撒谎少写时 produce 已 WARN，这里按实收记账。
            int groups = Math.min(whole, room) / copies;
            if (groups <= 0) continue;
            int shipped = context.produce(above, prototype, groups * copies);
            if (shipped <= 0) continue;
            int delivered = shipped / copies;
            if (delivered <= 0) continue;
            commit(context, slot, before, data.delivered(index, Math.min(delivered, portion.count())));
            return;
        }
    }

    @Override
    public boolean onDeactivated(ItemStack stack, Level level, @Nullable Player player, LivingItemActivation.Via via) {
        SaplingPlant data = plant(stack);
        if (data == null) return true;
        List<SaplingPlant.Portion> drops = data.cancellation();
        if (drops.isEmpty()) return true;
        if (!(level instanceof ServerLevel server) || player == null) return false;
        int count = stack.getCount();
        SaplingPlant terminal = new SaplingPlant(data.seed(), java.util.Optional.empty(),
            SaplingPlant.Phase.REFUND, drops, data.partial());
        setPlant(stack, terminal);
        while (!terminal.pending().isEmpty()) {
            var portion = terminal.pending().getFirst();
            long amount = (long) count * portion.count();
            if (amount > Integer.MAX_VALUE) return false;
            if (!drop(server, player.position().add(0, 0.25, 0), portion.prototype(), (int) amount)) return false;
            terminal = terminal.refunded(0);
            setPlant(stack, terminal);
        }
        return true;
    }

    /** 只接收原版最终确认的放置：玩法（种苗）无条件，账（收成 / 退苗）只对真实扣掉的那块结算。 */
    public static void onPlaced(UseOnContext context, ItemStack before, BlockPos placedPos, boolean consumed) {
        SaplingPlant data = plant(before);
        if (data == null || !(context.getLevel() instanceof ServerLevel level)) return;
        boolean plantFailed = false;
        if (data.phase() != SaplingPlant.Phase.REFUND) {
            try {
                ItemStack seed = new ItemStack(data.seed());
                BlockPos plantPos = placedPos.above();
                BlockState oldPlant = level.getBlockState(plantPos);
                var hit = new BlockHitResult(Vec3.atCenterOf(placedPos).add(0, 0.5, 0), Direction.UP, placedPos, false);
                var result = seed.useOn(new UseOnContext(level, context.getPlayer(), context.getHand(), seed, hit));
                BlockState newPlant = level.getBlockState(plantPos);
                plantFailed = !result.consumesAction() && oldPlant == newPlant;
            } catch (RuntimeException e) {
                LOGGER.error("活树苗放回世界的种植结果无法核实：{}", placedPos, e);
            }
        }
        // 没扣物品（创造 / 无限材料）：玩法已还原，账不动，数据留给后续出口。
        if (!consumed) return;
        List<SaplingPlant.Portion> drops = new ArrayList<>(data.pending());
        if (plantFailed) data.payment().ifPresent(drops::add);
        Vec3 pos = Vec3.atCenterOf(placedPos.above());
        for (var portion : drops) {
            try {
                if (!drop(level, pos, portion.prototype(), portion.count())) {
                    LOGGER.error("活树苗放回世界的返还被拒绝：{}，{}", placedPos, portion);
                }
            } catch (RuntimeException e) {
                LOGGER.error("活树苗放回世界的返还失败：{}，{}，{}", placedPos, portion, e);
            }
        }
    }

    private static boolean drop(ServerLevel level, Vec3 pos, ItemStack prototype, int count) {
        ItemEntity entity = new ItemEntity(level, pos.x, pos.y, pos.z, prototype.copyWithCount(count));
        entity.setDefaultPickUpDelay();
        return level.addFreshEntity(entity);
    }
}
