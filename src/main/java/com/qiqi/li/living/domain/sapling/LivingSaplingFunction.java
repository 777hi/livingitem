package com.qiqi.li.living.domain.sapling;

import com.mojang.logging.LogUtils;
import com.qiqi.li.living.api.LivingItemActivation;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.container.TickContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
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
        if (data != null) add.accept(Component.translatable("tooltip.living_item.sapling." + data.phase().getSerializedName()));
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

    public static ItemStack fertilized(ItemStack before) {
        if (!hasPlant(before)) return ItemStack.EMPTY;
        SaplingPlant data = plant(before);
        if (data == null || !data.growing()) return ItemStack.EMPTY;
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
                if (server.getGameTime() % 200 != 0 || server.random.nextInt(26) != 0) continue;
                SaplingPlant grown = data.advance();
                if (!commit(container, slot, before, grown)) continue;
                data = grown;
                before = container.getItem(slot).copy();
            }
            if (data.phase() == SaplingPlant.Phase.MATURE) {
                SaplingPlant frozen = freeze(server, before, data);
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

    private static SaplingPlant freeze(ServerLevel level, ItemStack stack, SaplingPlant data) {
        var server = level.getServer();
        if (!SaplingSamples.ready(server)) return data;
        var key = new SaplingSamples.Key(data.seed(), baseState(stack).getBlock(), data.mega());
        var sample = SaplingSamples.sample(server, key);
        if (sample == null) return SaplingSamples.pending(server, key) ? data : data.refund();
        if (freezeBudget <= 0) return data;
        freezeBudget--;
        return data.freeze(SaplingHarvest.roll(level, data.seed(), sample));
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
            int amount = (int) Math.min(Integer.MAX_VALUE, (long) copies * portion.count());
            if (amount <= 0) continue;

            ItemStack grown = context.getItem(above);
            boolean fullFit = grown.isEmpty()
                || (ItemStack.isSameItemSameComponents(grown, prototype)
                    && context.insertableSpace(above, prototype) >= amount);
            if (!fullFit) continue;

            int shipped = context.produce(above, prototype, amount);
            if (shipped <= 0) continue;
            int groups = shipped / copies;
            if (groups <= 0) continue;
            commit(context, slot, before, data.delivered(index, Math.min(groups, portion.count())));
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
        SaplingPlant terminal = new SaplingPlant(data.seed(), java.util.Optional.empty(), data.mega(),
            SaplingPlant.Phase.REFUND, drops);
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

    /** 只接收原版最终确认并实际扣掉的一块基底。 */
    public static void onPlaced(UseOnContext context, ItemStack before, BlockPos placedPos) {
        SaplingPlant data = plant(before);
        if (data == null || !(context.getLevel() instanceof ServerLevel level)) return;
        List<SaplingPlant.Portion> drops = new ArrayList<>(data.pending());
        if (data.phase() != SaplingPlant.Phase.REFUND) {
            try {
                ItemStack seed = new ItemStack(data.seed());
                BlockPos plantPos = placedPos.above();
                BlockState oldPlant = level.getBlockState(plantPos);
                var hit = new BlockHitResult(Vec3.atCenterOf(placedPos).add(0, 0.5, 0), Direction.UP, placedPos, false);
                var result = seed.useOn(new UseOnContext(level, context.getPlayer(), context.getHand(), seed, hit));
                BlockState newPlant = level.getBlockState(plantPos);
                if (!result.consumesAction() && oldPlant == newPlant) {
                    data.payment().ifPresent(drops::add);
                }
            } catch (RuntimeException e) {
                LOGGER.error("活树苗放回世界的种植结果无法核实：{}", placedPos, e);
            }
        }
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
