package com.qiqi.li.living.domain.hopper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ItemFormLiveViews;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.domain.ender.EnderChannelEntry;
import com.qiqi.li.living.domain.ender.EnderChannelKey;
import com.qiqi.li.living.domain.ender.EnderChannelRegistry;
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
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 末影箱路由源的多批搬运回归（living-hopper-tech.md §3.4）。
 *
 * <p>漏斗源槽是路由模式活末影箱（未绑定、堆叠 2 = 公共频道 2），路由源是物品形态容器里
 * 单格 200 件 —— 路由提取走 {@code IItemHandler.extractItem}（标准后端单批钳 64），
 * 预算 200 必须在同一节拍内连续 {@code poll → extract → reoffer} 多批收敛。</p>
 *
 * <p>活末影箱的 Accessor 提供者与 {@code ContainerLikeItems} 由模组 common setup 在测试 JVM
 * 内注册（与 {@code HopperMechanicalReceiverTest} 依赖的 {@code MechanicalReceivers} 同一机制）。</p>
 */
class HopperEnderRouteMultiBatchTest {

    private static final BlockPos ORIGIN = new BlockPos(3, 64, 3);
    private static final int HOPPER = 4;          // 第 0 行第 4 列
    private static final int ENDER_SOURCE = 3;    // HOPPER 的 LEFT（容器内源槽：活末影箱）
    private static final int TARGET = 13;         // HOPPER 的 DOWN（容器内目标槽）
    private static final EnderChannelKey CHANNEL = EnderChannelKey.publicChannel(2);
    private static final String ITEM_ID = "minecraft:diamond";

    private FakeContainerContext ctx;

    @AfterEach
    void clean() {
        EnderChannelRegistry.getInstance().clearAll();
        ItemFormLiveViews.clear();
        if (ctx != null) {
            ContainerRuntimeCache.removeContainer(ctx.getContainerKey());
        }
    }

    private static ItemStack livingHopper(int count) {
        ItemStack stack = new ItemStack(Items.HOPPER, count);
        LivingItemManager.setLiving(stack, true);
        LivingHopperData.set(stack, LivingHopperData.of(stack)
            .withDirection(new DirectionTransferData(Pos2D.LEFT, Pos2D.DOWN)));
        return stack;
    }

    private static ItemStack livingEnderChest(int count) {
        ItemStack stack = new ItemStack(Items.ENDER_CHEST, count);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private static Level mockLevel() {
        Level level = Mockito.mock(Level.class);
        BlockState state = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.TYPE, ChestType.SINGLE)
            .setValue(ChestBlock.FACING, Direction.NORTH);
        Mockito.when(level.getBlockState(ORIGIN)).thenReturn(state);
        Mockito.when(level.getServer()).thenReturn(Mockito.mock(MinecraftServer.class));
        return level;
    }

    private void tick() {
        List<LivingItemFunction.SlotEntry> entries = List.of(
            new LivingItemFunction.SlotEntry(HOPPER, ctx.getItem(HOPPER)));
        new LivingHopperFunction().tick(entries, ctx, new TickContext(ctx), mockLevel());
    }

    /** 公共频道 2 上挂一条物品形态容器路由：源 handler 第 0 槽放 200 件钻石。 */
    private ItemStackHandler offerRouteSource() {
        UUID containerUuid = UUID.randomUUID();
        ItemStackHandler routeSource = new ItemStackHandler(27);
        routeSource.setStackInSlot(0, new ItemStack(Items.DIAMOND, 200));
        ItemFormLiveViews.register(containerUuid, routeSource, null);
        EnderChannelRegistry.getInstance().offer(CHANNEL, new EnderChannelEntry(
            ITEM_ID, Level.OVERWORLD, null, 0, 1, "cuuid_" + containerUuid, 3, "cuuid_" + containerUuid, null));
        return routeSource;
    }

    private void host(int targetLimit) {
        int[] limits = new int[27];
        Arrays.fill(limits, targetLimit);
        ctx = new FakeContainerContext(27, 9, "test_ender_route_batch")
            .withBlockPos(ORIGIN)
            .withSlotLimits(limits);
        ctx.set(HOPPER, livingHopper(200));
        ctx.set(ENDER_SOURCE, livingEnderChest(2));
    }

    @Test
    @DisplayName("路由源单批钳 64：堆叠 200 的漏斗同一节拍 4 批搬完 200（64+64+64+8）")
    void enderRouteSource_drainsWholeBudgetAcrossBatchesInOneTick() {
        ItemStackHandler routeSource = offerRouteSource();
        host(1024);

        tick();

        assertTrue(routeSource.getStackInSlot(0).isEmpty(), "路由源 200 件应被同节拍多批抽空");
        assertEquals(200, ctx.getItem(TARGET).getCount(), "目标槽收到全部 200 件（预算 = 堆叠数）");
        assertNull(EnderChannelRegistry.getInstance().peek(CHANNEL),
            "源槽抽空后条目不再 reoffer，频道收敛为空");
        RuntimeSegments cached = ContainerRuntimeCache.get(ctx, HOPPER);
        HopperSegment.HopperRuntime hr = cached.get(HopperSegment.INSTANCE);
        assertEquals(1, hr.cooldown(), "堆叠 200 ⇒ 冷却贴地 1 tick");
    }

    @Test
    @DisplayName("目标 64 上限：第一批 64 后目标满，第二批收敛停手且条目留在频道")
    void enderRouteSource_stopsWhenTargetFull() {
        ItemStackHandler routeSource = offerRouteSource();
        host(64);

        tick();

        assertEquals(64, ctx.getItem(TARGET).getCount(), "标准 64 上限目标装满");
        assertEquals(136, routeSource.getStackInSlot(0).getCount(), "没搬走的余额仍在路由源");
        assertNotNull(EnderChannelRegistry.getInstance().peek(CHANNEL),
            "源未空 ⇒ 条目已 reoffer，下一轮可续搬");
    }
}