package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

/**
 * 土壤探针的两种口径：**干燥**与**水下**。
 *
 * <p>2026-12-02 读 Bountiful Fares 源码发现：棕榈树苗（物品是**椰子**，`ItemNameBlockItem`）
 * 的 {@code canSurvive} 要求 11×11 范围内有水、上方 5×5×8 净空。活基底是**堆叠物品**、
 * 没有真实世界位置，这类检查在纯内存探针里必然为假，椰子就永远种不上。于是探针取
 * **并集语义**：干燥站着不住时，再问一次「基底泡在水里」。</p>
 *
 * <p>植物用 mock 而不是自定义 Block：测试期方块注册表已冻结，`new Block(...)` 直接抛
 * {@code Registry is already frozen}。这里只需要「一个会去问脚下第二格流体的 canSurvive」，
 * 用 mock 反而更贴近要验证的契约。</p>
 */
class SoilProbeTest {

    /** 模拟棕榈那类：只有脚下第二格是水时才承认站得住。 */
    private static BlockState waterHungryPlant() {
        BlockState plant = mock(BlockState.class);
        when(plant.canSurvive(any(), any())).thenAnswer(call -> {
            LevelReader level = call.getArgument(0);
            // 用流体实例比较而不是 #water 标签：单测环境标签未绑定（与棕榈源码的 is(Fluids.WATER) 同款）。
            return level.getFluidState(BlockPos.ZERO.below().below()).getType() == Fluids.WATER;
        });
        return plant;
    }

    @Test
    void dryProbeRejectsWaterHungryPlant() {
        assertFalse(SoilProbe.canSurvive(waterHungryPlant(), Blocks.DIRT.defaultBlockState()),
            "干燥世界里它站不住");
    }

    @Test
    void wetProbeAcceptsWaterHungryPlant() {
        assertTrue(SoilProbe.canSurvive(waterHungryPlant(), Blocks.DIRT.defaultBlockState(), true),
            "基底泡在水里时它站得住");
    }

    @Test
    void wetOnlyFillsBelowTheSoil() {
        BlockState probe = mock(BlockState.class);
        when(probe.canSurvive(any(), any())).thenAnswer(call -> {
            LevelReader level = call.getArgument(0);
            // 土壤本身仍是土壤，不被当成水；只有它下面才是水。
            return level.getFluidState(BlockPos.ZERO.below()).getType() != Fluids.WATER
                && level.getFluidState(BlockPos.ZERO.below().below()).getType() == Fluids.WATER;
        });
        assertTrue(SoilProbe.canSurvive(probe, Blocks.DIRT.defaultBlockState(), true));
        assertFalse(SoilProbe.canSurvive(probe, Blocks.DIRT.defaultBlockState(), false));
    }
}
