package com.qiqi.li.living.domain.hopper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.runtime.RuntimeSegments;
import com.qiqi.li.testutil.FakeContainerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 节拍内批次循环回归（living-hopper-tech.md §3.4）：
 *
 * <ul>
 *   <li>本轮预算 = 漏斗自身堆叠数：一批吃不下的余额在同节拍内多批吃完；</li>
 *   <li>单批仍按后端契约（标准容器钳 64），循环只增加批次数，不突破单批数量；</li>
 *   <li>批数硬上限 {@code MAX_BATCHES_PER_ROUND}：每批只吐 1 件的后端被截断，余额留到下一轮；</li>
 *   <li>目标装满即停（不空转重试）。</li>
 * </ul>
 *
 * <p>漏斗在第 0 行 ⇒ 源槽（UP）越界 = 邻居容器（拉取方向），目标槽在容器内。</p>
 */
class HopperBatchLoopTest {

    private static final BlockPos ORIGIN = new BlockPos(3, 64, 3);
    private static final Direction FACE_DIR = Direction.NORTH;
    /** GUI「上」= 世界 SOUTH（facing NORTH），邻居挂在容器南侧。 */
    private static final BlockPos NEIGHBOR_POS = ORIGIN.relative(Direction.SOUTH);
    private static final int HOPPER = 4;    // 第 0 行 ⇒ 源槽越界
    private static final int TARGET = 13;   // DOWN

    private FakeContainerContext ctx;

    @AfterEach
    void cleanRuntimeCache() {
        if (ctx != null) {
            ContainerRuntimeCache.removeContainer(ctx.getContainerKey());
        }
    }

    private static ItemStack livingHopper(int count) {
        ItemStack stack = new ItemStack(Items.HOPPER, count);
        LivingItemManager.setLiving(stack, true);
        LivingHopperData.set(stack, LivingHopperData.of(stack)
            .withDirection(new DirectionTransferData(Pos2D.UP, Pos2D.DOWN)));
        return stack;
    }

    private static Level mockLevel(IItemHandler neighbor) {
        Level level = Mockito.mock(Level.class);
        BlockState state = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.TYPE, ChestType.SINGLE)
            .setValue(ChestBlock.FACING, FACE_DIR);
        Mockito.when(level.getBlockState(ORIGIN)).thenReturn(state);
        Mockito.when(level.getServer()).thenReturn(Mockito.mock(MinecraftServer.class));
        Mockito.<IItemHandler>when(level.getCapability(
            eq(Capabilities.ItemHandler.BLOCK), eq(NEIGHBOR_POS), eq(Direction.NORTH)))
            .thenReturn(neighbor);
        return level;
    }

    /** 27 槽全部 1024 上限（超堆叠宿主），目标槽不会因为 64 上限提前装满。 */
    private FakeContainerContext superStackHost(int hopperCount) {
        int[] limits = new int[27];
        java.util.Arrays.fill(limits, 1024);
        FakeContainerContext c = new FakeContainerContext(27, 9, "test_batch_loop")
            .withBlockPos(ORIGIN)
            .withSlotLimits(limits);
        c.set(HOPPER, livingHopper(hopperCount));
        return c;
    }

    private void tick(Level level) {
        List<LivingItemFunction.SlotEntry> entries = List.of(
            new LivingItemFunction.SlotEntry(HOPPER, ctx.getItem(HOPPER)));
        new LivingHopperFunction().tick(entries, ctx, new TickContext(ctx), level);
    }

    private int cooldown() {
        RuntimeSegments cached = ContainerRuntimeCache.get(ctx, HOPPER);
        HopperSegment.HopperRuntime hr = cached.get(HopperSegment.INSTANCE);
        return hr != null ? hr.cooldown() : 0;
    }

    @Test
    @DisplayName("钳 64 后端：堆叠 200 的漏斗在同一节拍内 4 批搬完 200（64+64+64+8）")
    void clampedBackend_drainsWholeBudgetWithinOneTick() {
        ctx = superStackHost(200);
        ItemStackHandler neighbor = new ItemStackHandler(1);
        neighbor.setStackInSlot(0, new ItemStack(Items.DIRT, 200));

        tick(mockLevel(neighbor));

        assertTrue(neighbor.getStackInSlot(0).isEmpty(), "邻居 200 件应被同节拍搬空");
        assertEquals(200, ctx.getItem(TARGET).getCount(), "目标槽收到全部 200 件（预算 = 堆叠数）");
        assertEquals(1, cooldown(), "堆叠 200 ⇒ 冷却贴地 1 tick，下一轮可立即续");
    }

    @Test
    @DisplayName("预算封顶：堆叠 64 的漏斗一轮最多搬 64，余额留在邻居")
    void budgetCapsRoundAtHopperStackSize() {
        ctx = superStackHost(64);
        ItemStackHandler neighbor = new ItemStackHandler(1);
        neighbor.setStackInSlot(0, new ItemStack(Items.DIRT, 200));

        tick(mockLevel(neighbor));

        assertEquals(64, ctx.getItem(TARGET).getCount(), "一轮预算 = 漏斗堆叠数");
        assertEquals(136, neighbor.getStackInSlot(0).getCount(), "超出预算的余额留给下一轮");
    }

    @Test
    @DisplayName("批数硬上限：每批只吐 1 件的后端被截断在 64 批，余额留到下一轮")
    void trickleBackend_stopsAtBatchCap() {
        ctx = superStackHost(200);
        IItemHandler trickle = new TrickleHandler(new ItemStack(Items.DIRT, 200));

        tick(mockLevel(trickle));

        assertEquals(64, ctx.getItem(TARGET).getCount(),
            "MAX_BATCHES_PER_ROUND=64 ⇒ 最多 64 批 × 1 件");
        assertEquals(136, trickle.getStackInSlot(0).getCount(), "余额不丢，下一轮续搬");
        assertEquals(1, cooldown(), "到顶仍按轮末设冷却（≤ 1 tick 即续）");
    }

    @Test
    @DisplayName("目标装满即停：目标槽 64 上限时搬 64 后自然收敛，不空转")
    void fullTarget_stopsRoundWithoutSpinning() {
        ctx = new FakeContainerContext(27, 9, "test_batch_loop")
            .withBlockPos(ORIGIN);        // 默认槽位上限 64
        ctx.set(HOPPER, livingHopper(200));
        ItemStackHandler neighbor = new ItemStackHandler(1);
        neighbor.setStackInSlot(0, new ItemStack(Items.DIRT, 200));

        tick(mockLevel(neighbor));

        assertEquals(64, ctx.getItem(TARGET).getCount(), "标准 64 上限目标装满");
        assertEquals(136, neighbor.getStackInSlot(0).getCount(), "搬不动的余额留在邻居");
    }

    /** 每批只给 1 件的病态后端（模拟「单次 extract 极小」的容器）。 */
    private static final class TrickleHandler implements IItemHandler {
        private ItemStack slot;

        TrickleHandler(ItemStack stack) {
            this.slot = stack;
        }

        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return this.slot; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return true; }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (this.slot.isEmpty() || amount <= 0) return ItemStack.EMPTY;
            ItemStack out = this.slot.copyWithCount(1);
            if (!simulate) {
                this.slot = this.slot.getCount() == 1
                    ? ItemStack.EMPTY : this.slot.copyWithCount(this.slot.getCount() - 1);
            }
            return out;
        }
    }
}