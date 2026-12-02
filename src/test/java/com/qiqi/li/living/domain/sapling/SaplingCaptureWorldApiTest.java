package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 虚拟世界的 {@code WorldGenLevel} 白名单 —— 挡住一个方法，整棵树的采集就作废。
 *
 * <p>实测两次：模组树苗的 feature 会问 {@code isOutsideBuildHeight} / {@code isAreaLoaded}
 * （高度守卫、区域加载），也会问 {@code isWaterAt}（树干放置前的湿地检查）—— 代理少一个
 * 就整份采集作废，日志里只有「采样为空」。这里用一个只调这几个方法的假 feature 钉住，
 * 免得下次再靠玩家实测才发现。</p>
 */
class SaplingCaptureWorldApiTest {

    @Test
    void heightGuardAndAreaCheckDoNotAbort() {
        var feature = new ConfiguredFeature<>(new HeightGuardedFeature(), NoneFeatureConfiguration.INSTANCE);

        var totals = SaplingCapture.capture(feature, Blocks.DIRT.defaultBlockState(), RandomSource.create(0));

        assertFalse(totals.isEmpty(), "高度守卫与区域查询不该让整份采集作废");
        assertEquals(1L, totals.getOrDefault(Blocks.OAK_LOG.defaultBlockState(), 0L), "假 feature 放下的原木应被计入");
    }

    @Test
    void waterQueryDoesNotAbort() {
        var feature = new ConfiguredFeature<>(new WaterAwareFeature(), NoneFeatureConfiguration.INSTANCE);

        var totals = SaplingCapture.capture(feature, Blocks.DIRT.defaultBlockState(), RandomSource.create(0));

        assertFalse(totals.isEmpty(), "isWaterAt 是 LevelReader 默认方法，代理必须回答");
        assertEquals(1L, totals.getOrDefault(Blocks.OAK_LOG.defaultBlockState(), 0L));
    }

    /** 模拟「放置前问这格是不是水」的树 feature（虚拟世界恒 false，放行继续）。 */
    private static final class WaterAwareFeature extends Feature<NoneFeatureConfiguration> {
        WaterAwareFeature() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            WorldGenLevel level = context.level();
            BlockPos origin = context.origin();
            if (level.isWaterAt(origin.above())) return false;
            level.setBlock(origin.above(), Blocks.OAK_LOG.defaultBlockState(), 3);
            return true;
        }
    }

    /** 模拟这类 feature 的形状：先问高度、再问区域是否加载，最后放一个方块。 */
    private static final class HeightGuardedFeature extends Feature<NoneFeatureConfiguration> {
        HeightGuardedFeature() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            WorldGenLevel level = context.level();
            BlockPos origin = context.origin();
            if (level.isOutsideBuildHeight(origin.getY() + 12)) return false;
            if (!level.isAreaLoaded(origin, 5)) return false;
            level.setBlock(origin, Blocks.OAK_LOG.defaultBlockState(), 3);
            return true;
        }
    }
}
