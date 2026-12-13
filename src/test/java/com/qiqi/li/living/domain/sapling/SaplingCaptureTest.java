package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

class SaplingCaptureTest {
    @Test
    void countsOnlyAirGrownBlocksAndExcludesBaseSoilRewrites() {
        BlockState soil = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        var sample = capture(level -> {
            var pos = new BlockPos.MutableBlockPos();
            assertSame(soil, level.getBlockState(pos.set(0, -1, 0)));
            assertTrue(level.isEmptyBlock(pos.set(0, 0, 0)));
            level.setBlock(pos, log, 3);
            level.setBlock(pos.set(1, 0, 0), log, 3);
            assertTrue(level.destroyBlock(pos, true));
            level.setBlock(pos.set(0, -1, 0), dirt, 3);
            level.setBlock(pos.set(1, -1, 0), soil, 3);
            level.setBlock(pos.set(2, -1, 0), dirt, 3);
            level.setBlock(pos, soil, 3);
            return true;
        }, soil);
        assertEquals(Map.of(log, 1L), sample, "基底层(y=-1)的泥土改写不计入收成");
    }

    @Test
    void localFluidAndScheduledTicksDoNotRun() {
        var water = Blocks.WATER.defaultBlockState();
        var sample = capture(level -> {
            BlockPos pos = BlockPos.ZERO;
            level.setBlock(pos, water, 3);
            assertTrue(level.isFluidAtPosition(pos, state -> state.isSourceOfType(Fluids.WATER)));
            assertTrue(level.isStateAtPosition(pos, state -> state.is(Blocks.WATER)));
            assertSame(Fluids.WATER, level.getFluidState(pos).getType());
            level.scheduleTick(pos, Blocks.WATER, 1);
            level.scheduleTick(pos, Fluids.WATER, 1);
            assertTrue(level.getBlockTicks().hasScheduledTick(pos, Blocks.WATER));
            assertTrue(level.getFluidTicks().hasScheduledTick(pos, Fluids.WATER));
            assertFalse(level.getFluidTicks().willTickThisTick(pos, Fluids.WATER));
            return true;
        });
        assertEquals(Map.of(water, 1L), sample);
    }

    @Test
    void falseOrEmptyOrUnknownWorldAccessDiscardsWholeSampleEvenIfCaught() {
        assertTrue(capture(level -> false).isEmpty());
        assertTrue(capture(level -> true).isEmpty());
        assertTrue(capture(level -> {
            level.setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            return false;
        }).isEmpty());
    }

    @Test
    void abortedCaptureKeepsResidualBlocksAsPartialSample() {
        var result = captureDetailed(level -> {
            level.setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            level.getBiome(BlockPos.ZERO);
            return true;
        });
        assertTrue(result.aborted());
        assertEquals(1L, result.totals().getOrDefault(Blocks.OAK_LOG.defaultBlockState(), 0L),
            "中止前已写出的树体作为残缺样本保留");
    }

    @Test
    void getLevelReturnsNullWithoutAborting() {
        var result = captureDetailed(level -> {
            assertNull(level.getLevel());
            level.setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            return true;
        });
        assertFalse(result.aborted());
        assertEquals(1L, result.totals().getOrDefault(Blocks.OAK_LOG.defaultBlockState(), 0L));
    }

    @Test
    void extentAndVolumeThrowAtWriteBeforeFeatureCanFinalizeShape() {
        var reachedFinalization = new AtomicBoolean();
        int edge = SaplingCapture.HORIZONTAL_LIMIT;
        var first = captureDetailed(level -> {
            level.setBlock(new BlockPos(-edge, 0, -edge), Blocks.OAK_LOG.defaultBlockState(), 3);
            level.setBlock(new BlockPos(edge, 8, edge), Blocks.AIR.defaultBlockState(), 3);
            reachedFinalization.set(true);
            return true;
        });
        assertTrue(first.aborted());
        assertFalse(reachedFinalization.get());
        var second = captureDetailed(level -> {
            level.setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            level.setBlock(new BlockPos(Integer.MIN_VALUE, 0, 0), Blocks.OAK_LOG.defaultBlockState(), 3);
            return true;
        });
        assertTrue(second.aborted());
    }

    @Test
    void sameCoordinateCannotBypassReadOrWriteBudgets() {
        var read = captureDetailed(level -> {
            level.setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            for (int i = 0; i <= SaplingCapture.MAX_READS; i++) level.getBlockState(BlockPos.ZERO);
            return true;
        });
        assertTrue(read.aborted());
        var write = captureDetailed(level -> {
            for (int i = 0; i <= SaplingCapture.MAX_WRITES; i++) {
                level.setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            }
            return true;
        });
        assertTrue(write.aborted());
    }

    private static Map<BlockState, Long> capture(Function<WorldGenLevel, Boolean> placement) {
        return capture(placement, Blocks.DIRT.defaultBlockState());
    }

    private static Map<BlockState, Long> capture(Function<WorldGenLevel, Boolean> placement, BlockState base) {
        return captureDetailed(placement, base).totals();
    }

    private static SaplingCapture.CaptureResult captureDetailed(Function<WorldGenLevel, Boolean> placement) {
        return captureDetailed(placement, Blocks.DIRT.defaultBlockState());
    }

    private static SaplingCapture.CaptureResult captureDetailed(Function<WorldGenLevel, Boolean> placement, BlockState base) {
        var feature = new Feature<NoneFeatureConfiguration>(NoneFeatureConfiguration.CODEC) {
            @Override
            public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
                assertNull(context.chunkGenerator());
                return placement.apply(context.level());
            }
        };
        return SaplingCapture.captureDetailed(new ConfiguredFeature<>(feature, NoneFeatureConfiguration.INSTANCE),
            base, RandomSource.create(8));
    }
}
