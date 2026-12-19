package com.qiqi.li.living.domain.farmland;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

import com.qiqi.li.living.api.LivingItemManager;

/**
 * 活耕地掉落掷骰原点的守卫（2026-12-20，性能排查 §1.1）。
 *
 * <p>战利品 {@code ORIGIN} 曾固定传 {@code BlockPos.ZERO} ⇒ 每次成熟掷骰都命中未加载的世界原点区块，
 * 触发主线程同步加载区块。本测试钉住：掷骰用传入的已加载原点；原点 null / 未加载时原样延后
 * （不掷骰、不写组件、不扣粉）。</p>
 */
class LivingFarmlandLootOriginTest {

    private static final BlockPos ORIGIN = new BlockPos(32, 70, -1114);
    private static final BlockState MATURE_WHEAT =
        Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);

    private static FarmlandPlantComponent matureWheat() {
        return new FarmlandPlantComponent(Items.WHEAT_SEEDS, 7, 7, -1, List.of());
    }

    @Test
    @DisplayName("成熟作物掷骰用传入原点（Block.getDrops 收 ORIGIN，不是 ZERO），留种照常生效")
    void matureCrop_rollsLootAtGivenOrigin() {
        ServerLevel level = mock(ServerLevel.class);
        when(level.isLoaded(ORIGIN)).thenReturn(true);
        try (MockedStatic<Block> loot = org.mockito.Mockito.mockStatic(Block.class)) {
            loot.when(() -> Block.getDrops(MATURE_WHEAT, level, ORIGIN, null))
                .thenReturn(List.of(new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS, 2)));

            FarmlandPlantComponent frozen = LivingFarmlandFunction.tryFreezeDrops(
                matureWheat(), Blocks.WHEAT, level, ORIGIN);

            loot.verify(() -> Block.getDrops(MATURE_WHEAT, level, ORIGIN, null));
            assertEquals(0, frozen.outputIndex(), "冻结后进入输出轮次");
            assertFalse(frozen.pendingDrops().isEmpty());
            ItemStack seeds = frozen.pendingDrops().stream()
                .filter(s -> s.is(Items.WHEAT_SEEDS)).findFirst().orElseThrow();
            assertEquals(1, seeds.getCount(), "留种扣 1：种子 2 → 1");
        }
    }

    @Test
    @DisplayName("原点为 null ⇒ 原样返回延后重试（不掷骰、不触碰 level）")
    void nullOrigin_defersWithoutRoll() {
        ServerLevel level = mock(ServerLevel.class);
        FarmlandPlantComponent plant = matureWheat();
        try (MockedStatic<Block> loot = org.mockito.Mockito.mockStatic(Block.class)) {
            FarmlandPlantComponent out = LivingFarmlandFunction.tryFreezeDrops(plant, Blocks.WHEAT, level, null);

            assertSame(plant, out, "不得回落 BlockPos.ZERO 掷骰");
            loot.verifyNoInteractions();
        }
    }

    @Test
    @DisplayName("原点区块未加载 ⇒ 原样返回延后重试（不阻塞加载区块）")
    void unloadedOrigin_defersWithoutRoll() {
        ServerLevel level = mock(ServerLevel.class);
        when(level.isLoaded(ORIGIN)).thenReturn(false);
        FarmlandPlantComponent plant = matureWheat();
        try (MockedStatic<Block> loot = org.mockito.Mockito.mockStatic(Block.class)) {
            FarmlandPlantComponent out = LivingFarmlandFunction.tryFreezeDrops(plant, Blocks.WHEAT, level, ORIGIN);

            assertSame(plant, out);
            loot.verifyNoInteractions();
        }
    }

    @Test
    @DisplayName("tryFertilize（骨粉催熟到成熟）把原点一路传到 Block.getDrops")
    void tryFertilize_propagatesOriginToLootRoll() {
        ServerLevel level = mock(ServerLevel.class);
        when(level.isLoaded(ORIGIN)).thenReturn(true);
        ItemStack farmland = new ItemStack(Items.FARMLAND, 1);
        LivingItemManager.setLiving(farmland, true);
        FarmlandPlantComponent.set(farmland, matureWheat());
        ItemStack bonemeal = new ItemStack(Items.BONE_MEAL, 2);

        try (MockedStatic<Block> loot = org.mockito.Mockito.mockStatic(Block.class)) {
            loot.when(() -> Block.getDrops(MATURE_WHEAT, level, ORIGIN, null))
                .thenReturn(List.of(new ItemStack(Items.WHEAT)));

            assertTrue(LivingFarmlandFunction.tryFertilize(farmland, bonemeal, level, ORIGIN));

            loot.verify(() -> Block.getDrops(MATURE_WHEAT, level, ORIGIN, null));
            assertEquals(1, bonemeal.getCount(), "生效扣 1 粉");
            assertFalse(FarmlandPlantComponent.of(farmland).pendingDrops().isEmpty(), "已冻结待输出");
        }
    }

    @Test
    @DisplayName("原点未加载 ⇒ 施肥不生效、不扣粉（延后重试）")
    void tryFertilize_unloadedOrigin_doesNotConsume() {
        ServerLevel level = mock(ServerLevel.class);
        when(level.isLoaded(ORIGIN)).thenReturn(false);
        ItemStack farmland = new ItemStack(Items.FARMLAND, 1);
        LivingItemManager.setLiving(farmland, true);
        FarmlandPlantComponent.set(farmland, matureWheat());
        ItemStack bonemeal = new ItemStack(Items.BONE_MEAL, 2);

        assertFalse(LivingFarmlandFunction.tryFertilize(farmland, bonemeal, level, ORIGIN));
        assertEquals(2, bonemeal.getCount(), "不生效不扣粉");
        assertTrue(FarmlandPlantComponent.of(farmland).pendingDrops().isEmpty());
    }

    @Test
    @DisplayName("茎作物（南瓜：直取果块不滚战利品表）无原点也能冻结")
    void stemCrop_freezesWithoutLootOrigin() {
        ServerLevel level = mock(ServerLevel.class);
        FarmlandPlantComponent plant = new FarmlandPlantComponent(Items.PUMPKIN_SEEDS, 7, 7, -1, List.of());

        FarmlandPlantComponent frozen = LivingFarmlandFunction.tryFreezeDrops(plant, Blocks.PUMPKIN_STEM, level, null);

        assertFalse(frozen.pendingDrops().isEmpty(), "茎作物产出来自果实方块，不依赖原点");
        assertTrue(frozen.pendingDrops().getFirst().is(Items.PUMPKIN));
    }
}