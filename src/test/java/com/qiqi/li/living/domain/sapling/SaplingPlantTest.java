package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.mojang.serialization.JsonOps;
import com.google.gson.JsonParser;
import com.qiqi.li.living.container.ContainerContext;
import java.util.List;
import java.util.Map;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** 每株余额守恒：冻结后的输出、拆堆、返还，与活耕地同款的 produce 记账。 */
class SaplingPlantTest {
    private static SaplingPlant mature() {
        return SaplingPlant.planted(new ItemStack(Items.SPRUCE_SAPLING, 8), true).advance().advance();
    }

    @Test
    void splitAfterPartialDeliveryPreservesRemainingHarvestAndPaidSeed() {
        var data = mature().freeze(List.of(new SaplingPlant.Portion(new ItemStack(Items.SPRUCE_LOG), 4)));
        ItemStack eight = new ItemStack(Items.DIRT, 8);
        LivingSaplingFunction.setPlant(eight, data);
        var slots = new Slots(eight, 24, 24);
        LivingSaplingFunction.deliver(slots.context, 0, eight, data, 1);
        assertEquals(24, slots.output.getCount());
        var left = LivingSaplingFunction.plant(slots.base);
        assertNotNull(left);
        assertEquals(1, left.pending().getFirst().count());
        var restored = SaplingPlant.CODEC.parse(JsonOps.INSTANCE,
            SaplingPlant.CODEC.encodeStart(JsonOps.INSTANCE, left).getOrThrow()).getOrThrow();
        assertEquals(left, restored);
        ItemStack six = slots.base.copyWithCount(6);
        ItemStack two = slots.base.copyWithCount(2);
        var right = new Slots(six, 6, 6);
        LivingSaplingFunction.deliver(right.context, 0, six, left, 1);
        assertEquals(SaplingPlant.Phase.PLANTED, LivingSaplingFunction.plant(right.base).phase());
        var cancellation = LivingSaplingFunction.plant(two).cancellation();
        assertEquals(32, slots.output.getCount() + right.output.getCount() + two.getCount() * cancellation.getFirst().count());
        assertTrue(cancellation.getLast().prototype().is(Items.SPRUCE_SAPLING));
        assertEquals(1, cancellation.getLast().count());
    }

    @Test
    void insufficientSpaceDoesNotDebitAndPartialWriteIsRecordedAsDelivered() {
        var data = mature().freeze(List.of(new SaplingPlant.Portion(new ItemStack(Items.SPRUCE_LOG), 3)));
        ItemStack eight = new ItemStack(Items.DIRT, 8);
        LivingSaplingFunction.setPlant(eight, data);
        var blocked = new Slots(eight, 0, 0);
        LivingSaplingFunction.deliver(blocked.context, 0, eight, data, 1);
        assertEquals(data, LivingSaplingFunction.plant(blocked.base));
        var partial = new Slots(eight, 16, 9);
        LivingSaplingFunction.deliver(partial.context, 0, eight, data, 1);
        assertEquals(9, partial.output.getCount());
        assertEquals(2, LivingSaplingFunction.plant(partial.base).pending().getFirst().count(),
            "实发 9 / 8 株 = 每株 1 份，pending 从 3 降到 2");
    }

    @Test
    void outputSlotSmallerThanBaseCountDoesNotShipUnaccountedRemainder() {
        // 基底堆 8、上槽单槽只放得下 5：不足每株一份，零头进槽就记不了账，一分都不该发。
        var data = mature().freeze(List.of(new SaplingPlant.Portion(new ItemStack(Items.SPRUCE_LOG), 1)));
        ItemStack eight = new ItemStack(Items.DIRT, 8);
        LivingSaplingFunction.setPlant(eight, data);
        var slots = new Slots(eight, 5, 5);
        LivingSaplingFunction.deliver(slots.context, 0, eight, data, 1);
        assertTrue(slots.output.isEmpty());
        assertEquals(data, LivingSaplingFunction.plant(slots.base));
    }

    @Test
    void remainderRoomOrdersWholeGroupsOnly() {
        // room=9、copies=8：只订 8（1 整组），第 9 个是零头，不能实发却不记账。
        var data = mature().freeze(List.of(new SaplingPlant.Portion(new ItemStack(Items.SPRUCE_LOG), 3)));
        ItemStack eight = new ItemStack(Items.DIRT, 8);
        LivingSaplingFunction.setPlant(eight, data);
        var slots = new Slots(eight, 9, 9);
        LivingSaplingFunction.deliver(slots.context, 0, eight, data, 1);
        assertEquals(8, slots.output.getCount());
        assertEquals(2, LivingSaplingFunction.plant(slots.base).pending().getFirst().count());
    }

    @Test
    void exactlyOnePerPlantFitsAndIsAccounted() {
        var data = mature().freeze(List.of(new SaplingPlant.Portion(new ItemStack(Items.SPRUCE_LOG), 3)));
        ItemStack eight = new ItemStack(Items.DIRT, 8);
        LivingSaplingFunction.setPlant(eight, data);
        var slots = new Slots(eight, 8, 8);
        LivingSaplingFunction.deliver(slots.context, 0, eight, data, 1);
        assertEquals(8, slots.output.getCount());
        assertEquals(2, LivingSaplingFunction.plant(slots.base).pending().getFirst().count());
    }

    @Test
    void emptyHarvestAndMissingSampleHaveDifferentSettlement() {
        var mature = mature();
        assertEquals(SaplingPlant.Phase.PLANTED, mature.freeze(List.of()).phase());
        assertEquals(SaplingPlant.Phase.REFUND, mature.refund().phase());
        assertEquals(1, mature.refund().cancellation().getFirst().count());
        var creative = SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING), false).advance().advance();
        assertTrue(creative.refund().cancellation().isEmpty());
    }

    @Test
    void legacyMegaFieldIsIgnoredWhenLoading() {
        var legacy = JsonParser.parseString("""
            {"seed":"minecraft:oak_sapling","phase":"planted","pending":[],"mega":true}
            """);
        var parsed = SaplingPlant.CODEC.parse(JsonOps.INSTANCE, legacy).getOrThrow();
        assertEquals(Items.OAK_SAPLING, parsed.seed());
        assertEquals(SaplingPlant.Phase.PLANTED, parsed.phase());
        assertTrue(parsed.pending().isEmpty());
    }

    @Test
    void legacyWithoutPartialFieldDefaultsToNotPartial() {
        var legacy = JsonParser.parseString("""
            {"seed":"minecraft:oak_sapling","phase":"planted","pending":[]}
            """);
        var parsed = SaplingPlant.CODEC.parse(JsonOps.INSTANCE, legacy).getOrThrow();
        assertFalse(parsed.partial());
    }

    @Test
    void stochasticRoundingAndRetentionDoNotTurnAValidHarvestIntoEmpty() {
        var state = Blocks.OAK_LEAVES.defaultBlockState();
        var random = mock(RandomSource.class);
        when(random.nextDouble()).thenReturn(0.49, 0.5);
        var sample = new SaplingSamples.Sample(2, Map.of(state, 3L));
        var extra = SaplingHarvest.roll(Items.OAK_SAPLING, sample, random, ignored -> List.of(new ItemStack(Items.STICK)));
        var rounded = SaplingHarvest.roll(Items.OAK_SAPLING, sample, random, ignored -> List.of(new ItemStack(Items.STICK)));
        assertEquals(2, extra.getFirst().count());
        assertEquals(1, rounded.getFirst().count());
        var seedOnly = SaplingHarvest.roll(Items.OAK_SAPLING, new SaplingSamples.Sample(1, Map.of(state, 1L)),
            random, ignored -> List.of(new ItemStack(Items.OAK_SAPLING)));
        assertEquals(1, seedOnly.getFirst().count());
    }

    @Test
    void chorusStemOnlyFallsBackToTheBlockItemWhenLootIsEmpty() {
        var state = Blocks.CHORUS_PLANT.defaultBlockState();
        var sample = new SaplingSamples.Sample(1, Map.of(state, 1L));
        var level = mock(net.minecraft.server.level.ServerLevel.class);
        when(level.enabledFeatures()).thenReturn(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS);
        var origin = new net.minecraft.core.BlockPos(4, 64, -2);
        try (var loot = mockStatic(net.minecraft.world.level.block.Block.class)) {
            loot.when(() -> net.minecraft.world.level.block.Block.getDrops(state, level, origin, null))
                .thenReturn(List.of(new ItemStack(Items.CHORUS_FRUIT)), List.of());
            var fruit = SaplingHarvest.roll(level, Items.CHORUS_FLOWER, sample, origin);
            var stem = SaplingHarvest.roll(level, Items.CHORUS_FLOWER, sample, origin);
            assertEquals(1, fruit.size());
            assertTrue(fruit.getFirst().prototype().is(Items.CHORUS_FRUIT));
            assertEquals(1, stem.size());
            assertTrue(stem.getFirst().prototype().is(Items.CHORUS_PLANT));
        }
    }

    private static final class Slots {
        final ContainerContext context = mock(ContainerContext.class);
        ItemStack base;
        ItemStack output = ItemStack.EMPTY;

        Slots(ItemStack base, int capacity, int written) {
            this.base = base.copy();
            when(context.getItem(anyInt())).thenAnswer(call -> (int) call.getArgument(0) == 0 ? this.base : output);
            when(context.insertableSpace(anyInt(), any())).thenReturn(capacity);
            when(context.simulateInsertItem(eq(1), any())).thenReturn(capacity);
            when(context.commitItemComponents(eq(0), any(), any())).thenAnswer(call -> {
                if (!ItemStack.matches(this.base, call.getArgument(1))) return false;
                this.base = call.getArgument(2);
                return true;
            });
            when(context.produce(eq(1), any(), anyInt())).thenAnswer(call -> {
                ItemStack prototype = call.getArgument(1);
                // 真实容器按订货量写入，written / capacity 是它愿意收的上限。
                int actual = Math.min(call.<Integer>getArgument(2), Math.min(written, capacity));
                output = prototype.copyWithCount(actual);
                return actual;
            });
        }
    }
}
