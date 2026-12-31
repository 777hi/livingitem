package com.qiqi.li.living.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.api.LivingItemRegistrationScope;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.ContainerLayout;
import com.qiqi.li.living.container.ContainerLivingItemHandler;
import com.qiqi.li.living.container.Grid;
import com.qiqi.li.living.container.LearnedLayouts;
import com.qiqi.li.living.container.SimpleContainerContext;
import com.qiqi.li.living.container.TickContext;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 布局兜底：布局无法确认的容器按 1×1 单格运行（几何只认槽 0、其余槽不参与邻接），
 * 非几何活物品照常工作；学习 / 登记后升级为真实布局。
 */
@Isolated
class UnknownLayoutBehaviorTest {

    private static final BlockPos POS = new BlockPos(1, 64, 1);
    private static final ResourceLocation CRAFTER_ID =
        ResourceLocation.fromNamespaceAndPath("minecraft", "crafter");

    private static final class Probe implements LivingItemFunction {
        int ticks;

        @Override
        public boolean canApply(ItemStack stack) {
            return stack.is(Items.DIAMOND);
        }

        @Override
        public String getFunctionId() {
            return "probe_fallback_layout";
        }

        @Override
        public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
            ticks++;
        }
    }

    private static BlockEntity unknownBe() {
        BlockEntity be = mock(BlockEntity.class);
        doReturn(BlockEntityType.CRAFTER).when(be).getType();
        return be;
    }

    private static Level levelWith(BlockEntity be, ItemStackHandler handler) {
        Level level = mock(Level.class);
        when(level.getBlockEntity(POS)).thenReturn(be);
        when(level.getBlockState(any(BlockPos.class))).thenReturn(Blocks.AIR.defaultBlockState());
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, POS, null)).thenReturn(handler);
        return level;
    }

    @Test
    @DisplayName("兜底布局：1×1 单格只认槽 0，其余槽仍有真实 size 但不在网格内")
    void fallbackLayout_isSingleCell() {
        SimpleContainerContext ctx = new SimpleContainerContext(new ItemStackHandler(27));
        assertEquals(ContainerLayout.FALLBACK, ctx.getLayout());
        assertEquals(1, ctx.getWidth());
        assertEquals(1, ctx.getLayout().rowsFor(27));

        Grid grid = ctx.grid();
        assertTrue(grid.isSingleCell());
        assertEquals(27, grid.size(), "size 仍等于真实槽数（数组/遍历靠它）");
        assertEquals(1, grid.rows());
        assertEquals(1, grid.columns());
        assertTrue(grid.contains(0));
        assertFalse(grid.contains(1));
        for (int dir = 0; dir < 4; dir++) {
            assertEquals(-1, grid.neighbor(0, dir));
            assertEquals(-1, grid.neighbor(1, dir));
        }
        assertEquals(0, grid.fillNeighbors(new int[4], 1));

        assertTrue(ContainerLayout.FALLBACK.gridFor(27).isSingleCell(), "布局到几何的唯一入口同样兜底");
        assertTrue(ContainerLayout.UNKNOWN.gridFor(27).isSingleCell());
        Grid ruled = new ContainerLayout(9, ContainerLayout.Source.RULE).gridFor(27);
        assertFalse(ruled.isSingleCell());
        assertEquals(3, ruled.rows());
        assertEquals(9, ruled.columns());
    }

    @Test
    @DisplayName("兜底布局：非几何活物品在任意槽照常 tick")
    void fallbackLayout_runsLivingItemFunctions() {
        ItemStackHandler handler = new ItemStackHandler(27);
        SimpleContainerContext ctx = new SimpleContainerContext(handler, mock(Level.class));
        ItemStack diamond = new ItemStack(Items.DIAMOND);
        LivingItemManager.setLiving(diamond, true);
        handler.setStackInSlot(5, diamond);

        Probe probe = new Probe();
        try (LivingItemRegistrationScope scope = LivingItemRegistrationScope.isolated(List.of(probe))) {
            ContainerLivingItemHandler.processContext(ctx, mock(Level.class));
            assertEquals(1, probe.ticks, "兜底布局仍是可运行容器，功能 tick 必须执行");
        }
        assertTrue(handler.getStackInSlot(5).is(Items.DIAMOND), "槽内容保持不变");
    }

    @Test
    @DisplayName("准入放行：resolveContextAt 对未登记容器返回 1×1 兜底上下文")
    void resolveContextAt_returnsFallbackContext() {
        BlockEntity be = unknownBe();
        ItemStackHandler handler = new ItemStackHandler(9);
        Level level = levelWith(be, handler);

        var ctx = ContainerLivingItemHandler.resolveContextAt(level, POS, handler);
        assertNotNull(ctx, "布局未知不再拒绝整个容器");
        assertEquals(ContainerLayout.FALLBACK, ctx.getLayout());
        assertTrue(ctx.grid().isSingleCell());
        assertEquals(9, ctx.grid().size());
    }

    @Test
    @DisplayName("学习 / 登记后升级：兜底布局变成真实布局")
    void learnedLayout_upgradesFallback() {
        BlockEntity be = unknownBe();
        ItemStackHandler handler = new ItemStackHandler(9);
        Level level = levelWith(be, handler);

        try {
            assertTrue(LearnedLayouts.learn(CRAFTER_ID, 9, 3), "模拟开箱学习写入 3 列");
            var accepted = ContainerLivingItemHandler.resolveContextAt(level, POS, handler);
            assertNotNull(accepted);
            assertEquals(new ContainerLayout(3, ContainerLayout.Source.LEARNED), accepted.getLayout());
            assertEquals(3, accepted.getWidth());
            assertFalse(accepted.grid().isSingleCell());
            assertEquals(9, accepted.grid().size());
            assertEquals(3, accepted.grid().rows());
        } finally {
            LearnedLayouts.remove(CRAFTER_ID, 9);
        }
    }
}
