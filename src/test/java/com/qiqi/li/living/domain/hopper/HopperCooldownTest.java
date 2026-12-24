package com.qiqi.li.living.domain.hopper;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.runtime.RuntimeSegments;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.testutil.FakeContainerContext;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 漏斗冷却设置时机回归测试：除本容器内源槽为空外，传输成败都设冷却（A 口径）。
 *
 * <p>稳态失败（过滤拒 / 目标满 / 邻居拒）若不设冷却，漏斗会每拍空转重试；失败也设冷却
 * 跳过后续节拍。源槽为空属「无货可传」，豁免冷却，等新货加入后立即响应。</p>
 */
class HopperCooldownTest {

    private static final int HOPPER = 13;
    private static final int SOURCE = 4;    // UP 邻槽
    private static final int TARGET = 22;   // DOWN 邻槽

    private FakeContainerContext ctx;

    @AfterEach
    void cleanRuntimeCache() {
        if (ctx != null) {
            ContainerRuntimeCache.removeContainer(ctx.getContainerKey());
        }
    }

    private static ItemStack livingHopper() {
        ItemStack stack = new ItemStack(Items.HOPPER);
        LivingItemManager.setLiving(stack, true);
        LivingHopperData.set(stack, LivingHopperData.of(stack)
            .withDirection(new DirectionTransferData(Pos2D.UP, Pos2D.DOWN)));
        return stack;
    }

    private static Level mockLevel() {
        // isClientSide 是 public final 字段，mock 默认 false（= 服务端），无需打桩
        return org.mockito.Mockito.mock(Level.class);
    }

    private void tick() {
        List<LivingItemFunction.SlotEntry> entries = List.of(
            new LivingItemFunction.SlotEntry(HOPPER, ctx.getItem(HOPPER)));
        new LivingHopperFunction().tick(entries, ctx, new TickContext(ctx), mockLevel());
    }

    private int cooldown() {
        RuntimeSegments cached = ContainerRuntimeCache.get(ctx, HOPPER);
        HopperSegment.HopperRuntime hr = cached.get(HopperSegment.INSTANCE);
        return hr != null ? hr.cooldown() : 0;
    }

    @Test
    @DisplayName("布局未知：框架门控跳过几何功能，不搬物品、不推进冷却（保留配置与状态）")
    void unknownLayout_skipsWithoutMovingOrCooldown() {
        var handler = new net.neoforged.neoforge.items.ItemStackHandler(27);
        handler.setStackInSlot(HOPPER, livingHopper());
        handler.setStackInSlot(SOURCE, new ItemStack(Items.DIRT));
        var unknownCtx = new com.qiqi.li.living.container.SimpleContainerContext(handler, mockLevel());
        try {
            com.qiqi.li.living.container.ContainerLivingItemHandler.processContext(unknownCtx, mockLevel());

            assertEquals(com.qiqi.li.living.container.ContainerLayout.UNKNOWN, unknownCtx.getLayout());
            var hr = ContainerRuntimeCache.get(unknownCtx, HOPPER).get(HopperSegment.INSTANCE);
            assertEquals(0, hr != null ? hr.cooldown() : 0, "跳过时不应推进冷却");
            assertEquals(1, unknownCtx.getItem(SOURCE).getCount(), "源物品原地不动");
            assertTrue(unknownCtx.getItem(TARGET).isEmpty(), "目标槽不得被写入");
        } finally {
            ContainerRuntimeCache.removeContainer(unknownCtx.getContainerKey());
        }
    }

    @Test
    @DisplayName("失败也设冷却：源是不可作货物的活物品被拒后，冷却 > 0")
    void rejectedSource_setsCooldown() {
        ctx = new FakeContainerContext(27, 9);
        ctx.set(HOPPER, livingHopper());
        ItemStack cargo = new ItemStack(Items.DIRT);
        LivingItemManager.setLiving(cargo, true);   // 活物品非存储容器 → 准入拒
        ctx.set(SOURCE, cargo);

        tick();

        assertTrue(cooldown() > 0, "准入拒绝（失败）也应设冷却，实际 cooldown=" + cooldown());
    }

    @Test
    @DisplayName("空源豁免：源槽为空不设冷却，等新货加入立即响应")
    void emptySource_skipsCooldown() {
        ctx = new FakeContainerContext(27, 9);
        ctx.set(HOPPER, livingHopper());
        // SOURCE、TARGET 均为空

        tick();

        assertEquals(0, cooldown(), "源槽为空不应设冷却，实际 cooldown=" + cooldown());
    }
}
