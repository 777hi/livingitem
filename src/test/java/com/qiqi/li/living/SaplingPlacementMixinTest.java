package com.qiqi.li.living;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 驱动真实 ItemStack.useOn 和 NeoForge 审批；仅替换世界存储与树苗结算。 */
class SaplingPlacementMixinTest {
    private static final BlockPos HIT = new BlockPos(10, 64, 10);

    @Test
    void committedSingletonSettlesWithIntactCopyAtAdjacentPosition() {
        Fixture f = new Fixture(Items.DIRT, 1);
        f.states.put(HIT, Blocks.STONE.defaultBlockState());
        BlockPos placed = HIT.above();
        Component marker = Component.literal("pre-placement data");
        f.stack.set(DataComponents.CUSTOM_NAME, marker);
        try (var sapling = f.mockSapling()) {
            sapling.when(() -> LivingSaplingFunction.onPlaced(same(f.context), any(), eq(placed), eq(true)))
                .thenAnswer(invocation -> {
                    ItemStack before = invocation.getArgument(1);
                    assertNotSame(f.stack, before);
                    assertEquals(1, before.getCount());
                    assertSame(Items.DIRT, before.getItem());
                    assertEquals(marker, before.get(DataComponents.CUSTOM_NAME));
                    assertTrue(f.stack.isEmpty());
                    assertTrue(f.notified.contains(placed));
                    assertTrue(f.level.capturedBlockSnapshots.isEmpty());
                    assertFalse(f.level.captureBlockSnapshots);
                    return null;
                });

            assertTrue(f.stack.useOn(f.context).consumesAction());
            assertEquals(0, f.stack.getCount());
            assertTrue(f.level.getBlockState(placed).is(Blocks.DIRT));
            sapling.verify(() -> LivingSaplingFunction.onPlaced(same(f.context), any(), eq(placed), eq(true)));
        }
    }

    @Test
    void replaceableBlockUsesTheHitPosition() {
        Fixture f = new Fixture(Items.DIRT, 8);
        try (var sapling = f.mockSapling()) {
            assertTrue(f.stack.useOn(f.context).consumesAction());
            assertEquals(7, f.stack.getCount());
            assertTrue(f.level.getBlockState(HIT).is(Blocks.DIRT));
            sapling.verify(() -> LivingSaplingFunction.onPlaced(same(f.context), any(), eq(HIT), eq(true)));
        }
    }

    @Test
    void redirectedVanillaPlacementUsesTheUpdatedContextPosition() {
        Fixture f = new Fixture(Items.SCAFFOLDING, 2);
        when(f.player.getDirection()).thenReturn(Direction.EAST);
        when(f.level.isInWorldBounds(any())).thenReturn(true);
        f.states.put(HIT, Blocks.SCAFFOLDING.defaultBlockState());
        f.states.put(HIT.east(), Blocks.SCAFFOLDING.defaultBlockState());
        BlockPos placed = HIT.east(2);
        f.states.put(placed.below(), Blocks.STONE.defaultBlockState());
        try (var sapling = f.mockSapling()) {
            assertTrue(f.stack.useOn(f.context).consumesAction());
            assertEquals(1, f.stack.getCount());
            assertTrue(f.level.getBlockState(placed).is(Blocks.SCAFFOLDING));
            sapling.verify(() -> LivingSaplingFunction.onPlaced(same(f.context), any(), eq(placed), eq(true)));
        }
    }

    @Test
    void cancellationRestoresSingletonAndNeverSettles() {
        Fixture f = new Fixture(Items.DIRT, 1);
        withPlaceEvent(f, event -> {
            assertEquals(1, f.stack.getCount()); // NeoForge 审批时恢复原栈。
            assertTrue(f.level.getBlockState(HIT).is(Blocks.DIRT));
            event.setCanceled(true);
        }, () -> {
            try (var sapling = f.mockSapling()) {
                assertSame(InteractionResult.FAIL, f.stack.useOn(f.context));
                assertEquals(1, f.stack.getCount());
                assertTrue(f.level.getBlockState(HIT).isAir());
                assertNoSettlement(sapling);
            }
        });
    }

    @Test
    void creativeFreePlacementSettlesGameplayWithoutAccounting() {
        Fixture f = new Fixture(Items.DIRT, 8);
        when(f.player.isCreative()).thenReturn(true);
        when(f.player.hasInfiniteMaterials()).thenReturn(true);
        try (var sapling = f.mockSapling()) {
            assertTrue(f.stack.useOn(f.context).consumesAction());
            assertEquals(8, f.stack.getCount());
            assertTrue(f.level.getBlockState(HIT).is(Blocks.DIRT));
            // 玩法照跑（种苗由 onPlaced 内部执行），账不结算。
            sapling.verify(() -> LivingSaplingFunction.onPlaced(same(f.context), any(), eq(HIT), eq(false)));
        }
    }

    @Test
    void approvalDoesNotSettleIfTheFinalWorldNoLongerContainsTheBase() {
        Fixture f = new Fixture(Items.DIRT, 2);
        withPlaceEvent(f, event -> f.states.remove(HIT), () -> {
            try (var sapling = f.mockSapling()) {
                assertTrue(f.stack.useOn(f.context).consumesAction());
                assertEquals(1, f.stack.getCount());
                assertTrue(f.level.getBlockState(HIT).isAir());
                assertNoSettlement(sapling);
            }
        });
    }

    @Test
    void settlementRequiresExactlyOneItemDeductedAfterNotifications() {
        Fixture f = new Fixture(Items.DIRT, 8);
        doAnswer(invocation -> {
            f.stack.shrink(1);
            return null;
        }).when(f.level).markAndNotifyBlock(any(), any(), any(), any(), anyInt(), anyInt());
        try (var sapling = f.mockSapling()) {
            assertTrue(f.stack.useOn(f.context).consumesAction());
            assertEquals(6, f.stack.getCount());
            assertTrue(f.level.getBlockState(HIT).is(Blocks.DIRT));
            assertNoSettlement(sapling);
        }
    }

    private static void withPlaceEvent(Fixture f, Consumer<EntityPlaceEvent> action, Runnable test) {
        Consumer<EntityPlaceEvent> listener = event -> {
            if (event.getLevel() == f.level) action.accept(event);
        };
        NeoForge.EVENT_BUS.addListener(EntityPlaceEvent.class, listener);
        try {
            test.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }

    private static void assertNoSettlement(MockedStatic<LivingSaplingFunction> sapling) {
        sapling.verify(() -> LivingSaplingFunction.onPlaced(any(), any(), any(), anyBoolean()), never());
    }

    private static final class Fixture {
        final ServerLevel level = mock(ServerLevel.class);
        final Player player = mock(Player.class);
        final Map<BlockPos, BlockState> states = new HashMap<>();
        final Set<BlockPos> notified = new HashSet<>();
        final ItemStack stack;
        final UseOnContext context;

        Fixture(Item base, int count) {
            stack = new ItemStack(base, count);
            context = new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(HIT), Direction.UP, HIT, false));
            when(player.getAbilities()).thenReturn(new Abilities());
            when(player.getInventory()).thenReturn(new net.minecraft.world.entity.player.Inventory(player));
            when(player.getMainHandItem()).thenReturn(stack);
            when(player.getOffhandItem()).thenReturn(ItemStack.EMPTY);
            when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(stack);
            when(player.getItemInHand(InteractionHand.OFF_HAND)).thenReturn(ItemStack.EMPTY);
            when(player.level()).thenReturn(level);
            level.capturedBlockSnapshots = new ArrayList<>();
            when(level.enabledFeatures()).thenReturn(FeatureFlags.VANILLA_SET);
            when(level.getFluidState(any())).thenReturn(Fluids.EMPTY.defaultFluidState());
            when(level.isUnobstructed(any(), any(), any())).thenReturn(true);
            when(level.getBlockState(any())).thenAnswer(invocation ->
                states.getOrDefault(invocation.getArgument(0), Blocks.AIR.defaultBlockState()));
            when(level.setBlock(any(), any(), anyInt())).thenAnswer(invocation -> {
                BlockPos pos = invocation.<BlockPos>getArgument(0).immutable();
                if (level.captureBlockSnapshots) {
                    level.capturedBlockSnapshots.add(BlockSnapshot.create(Level.OVERWORLD, level, pos,
                        invocation.getArgument(2)));
                }
                states.put(pos, invocation.getArgument(1));
                return true;
            });
            doAnswer(invocation -> {
                notified.add(invocation.getArgument(0));
                return null;
            }).when(level).markAndNotifyBlock(any(), any(), any(), any(), anyInt(), anyInt());
        }

        MockedStatic<LivingSaplingFunction> mockSapling() {
            var sapling = mockStatic(LivingSaplingFunction.class);
            sapling.when(() -> LivingSaplingFunction.hasPlant(stack)).thenReturn(true);
            return sapling;
        }
    }
}
