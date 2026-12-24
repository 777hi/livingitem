package com.qiqi.li.living.domain.hopper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.api.RedstoneSensor;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.domain.redstone.ContainerRedstoneData;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.runtime.RuntimeSegments;
import com.qiqi.li.testutil.FakeContainerContext;

/** 活漏斗红石锁定：信号 > 0 跳过搬运与冷却倒计时，信号消失后恢复。 */
@Isolated
class HopperRedstoneLockTest {

    private static final int HOPPER = 13;
    private static final int SOURCE = 4;    // UP 邻槽
    private static final int TARGET = 22;   // DOWN 邻槽

    private static int signal = 0;

    private FakeContainerContext ctx;
    private final Level level = org.mockito.Mockito.mock(Level.class);

    @AfterEach
    void clean() {
        if (ctx != null) ContainerRuntimeCache.removeContainer(ctx.getContainerKey());
        ContainerRuntimeCache.clear();
        signal = 0;
        TickContext.registerSensorResolver(
            c -> c.getOrCreateContainerData(ContainerRedstoneData.KEY));
    }

    private static ItemStack livingHopper() {
        ItemStack stack = new ItemStack(Items.HOPPER, 4);
        LivingItemManager.setLiving(stack, true);
        LivingHopperData.set(stack, LivingHopperData.of(stack)
            .withDirection(new DirectionTransferData(Pos2D.UP, Pos2D.DOWN)));
        return stack;
    }

    private void setUp() {
        org.mockito.Mockito.when(level.getServer())
            .thenReturn(org.mockito.Mockito.mock(net.minecraft.server.MinecraftServer.class));
        ctx = new FakeContainerContext(27, 9, "test_hopper_lock");
        ctx.set(HOPPER, livingHopper());
        ctx.set(SOURCE, new ItemStack(Items.DIRT, 4));
        TickContext.registerSensorResolver(c -> new RedstoneSensor() {
            @Override public int sensedSignal(int slot, int dir) { return signal; }
            @Override public int prevSensedSignal(int slot, int dir) { return signal; }
            @Override public int maxSensedSignal(int slot) { return signal; }
        });
    }

    private void tick() {
        List<LivingItemFunction.SlotEntry> entries = List.of(
            new LivingItemFunction.SlotEntry(HOPPER, ctx.getItem(HOPPER)));
        new LivingHopperFunction().tick(entries, ctx, new TickContext(ctx), level);
    }

    private int cooldown() {
        RuntimeSegments cached = ContainerRuntimeCache.get(ctx, HOPPER);
        HopperSegment.HopperRuntime hr = cached.get(HopperSegment.INSTANCE);
        return hr != null ? hr.cooldown() : 0;
    }

    private boolean disabled() {
        return LivingHopperData.of(ctx.getItem(HOPPER)).disabled();
    }

    @Test
    @DisplayName("锁定：信号 > 0 不搬运、不设冷却，组件标 disabled")
    void locked_blocksTransferAndDoesNotStartCooldown() {
        setUp();
        signal = 15;

        tick();

        assertEquals(4, ctx.getItem(SOURCE).getCount(), "锁定期间源物品不得动");
        assertTrue(ctx.getItem(TARGET).isEmpty(), "锁定期间目标槽不得被写入");
        assertTrue(disabled(), "锁定期间组件应标 disabled（tooltip 口径）");
        assertEquals(0, cooldown(), "锁定跳过传输，不应建立冷却");
    }

    @Test
    @DisplayName("冷却中锁定：冷却倒计时暂停，不因锁定清零也不递减")
    void lockedDuringCooldown_keepsCooldown() {
        setUp();
        ContainerRuntimeCache.update(ctx, HOPPER,
            RuntimeSegments.EMPTY.with(HopperSegment.INSTANCE, new HopperSegment.HopperRuntime(5, null)));
        signal = 15;

        tick();

        assertEquals(5, cooldown(), "锁定期间冷却不得递减");
        assertEquals(4, ctx.getItem(SOURCE).getCount(), "锁定期间不搬运");
    }

    @Test
    @DisplayName("信号消失后恢复：清 disabled 并照常搬运")
    void unlocked_resumesTransfer() {
        setUp();
        signal = 15;
        tick();
        assertTrue(disabled(), "前置：已锁定");

        signal = 0;
        tick();

        assertFalse(disabled(), "信号消失后应清 disabled");
        assertEquals(0, ctx.getItem(SOURCE).getCount(), "源物品已搬走");
        assertEquals(4, ctx.getItem(TARGET).getCount(), "目标槽收到 4 件");
    }
}
