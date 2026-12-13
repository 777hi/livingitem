package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mojang.serialization.Lifecycle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 试种闸门 —— 「认得出」不等于「种得出来」。
 *
 * <p>这里只有一条规则要守：**虚拟采样产不出东西时，种植必须被拒绝**，否则玩家会白掉一颗种子，
 * 等半天拿回一颗同样的树苗（最坏的静默失败）。至于拒绝之后怎么提示，是交互层的事。</p>
 */
class SaplingTrialTest {

    private static final SaplingSamples.Key OAK_KEY =
        new SaplingSamples.Key(Items.OAK_SAPLING, Blocks.DIRT, false);

    @Test
    void temporaryEmptySampleIsRetriedInsteadOfCached() {
        MinecraftServer server = serverWith(features());

        SaplingSamples.Trial first = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        assertFalse(first.supported(), "采样为空 ⇒ 不能种");
        assertTrue(first.fresh(), "第一次是刚试出来的，值得提示一次");
        assertEquals(SaplingRejection.SAMPLE_EMPTY, first.rejection(), "理由要能区分代理缺口");
        assertNull(first.totals());

        SaplingSamples.Trial second = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        assertFalse(second.supported());
        assertTrue(second.fresh(), "采样类拒绝不写缓存，下次种植重新采样");
        assertEquals(SaplingRejection.SAMPLE_EMPTY, second.rejection(), "理由要保住");
    }

    @Test
    void emptyFirstAttemptsAreRetriedBeforeRejecting() {
        // 前两次「这次什么都没长」、第三次长出一块 —— 单次空采样不该直接判死。
        MinecraftServer server = serverWith(featuresOf(new FlakyFeature(2)));

        SaplingSamples.Trial trial = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());

        assertTrue(trial.supported(), "重试后出得来就该通过");
        assertEquals(1L, trial.totals().getOrDefault(Blocks.OAK_LOG.defaultBlockState(), 0L));
    }

    @Test
    void missingFeatureIsRejectedAndCached() {
        MinecraftServer server = serverWith(emptyFeatures());
        var first = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        assertFalse(first.supported(), "注册表里没有这个 feature ⇒ 种不出来");
        assertEquals(SaplingRejection.NO_FEATURE, first.rejection());

        var second = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        assertFalse(second.supported());
        assertFalse(second.fresh(), "原理性拒绝写缓存，不再重采");
    }

    @Test
    void partialCaptureWithResidualIsAcceptedAsPartial() {
        MinecraftServer server = serverWith(featuresOf(new GapAbortFeature(true)));

        SaplingSamples.Trial trial = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());

        assertTrue(trial.supported(), "中止前已写出树体 ⇒ 残缺也放行");
        assertTrue(trial.partial(), "残缺采样要带上残缺标志");
        assertEquals(1L, trial.totals().getOrDefault(Blocks.OAK_LOG.defaultBlockState(), 0L));
    }

    @Test
    void gapAbortWithNoResidualIsRejectedAsSampleGap() {
        MinecraftServer server = serverWith(featuresOf(new GapAbortFeature(false)));

        SaplingSamples.Trial trial = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());

        assertFalse(trial.supported());
        assertEquals(SaplingRejection.SAMPLE_GAP, trial.rejection(), "白名单外方法中止 ⇒ 代理缺口");
    }

    @Test
    void budgetAbortWithNoResidualIsRejectedAsSampleEmpty() {
        MinecraftServer server = serverWith(featuresOf(new BudgetAbortFeature()));

        SaplingSamples.Trial trial = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());

        assertFalse(trial.supported());
        assertEquals(SaplingRejection.SAMPLE_EMPTY, trial.rejection(), "场地/预算中止 ⇒ 树本身不成立");
    }

    @Test
    void temporaryRejectionIsRetriedInsteadOfCached() {
        var feature = new CountingFeature();
        MinecraftServer server = serverWith(featuresOf(feature));

        SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        int afterFirst = feature.calls;
        assertTrue(afterFirst > 0);

        SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        assertTrue(feature.calls > afterFirst, "采样类拒绝不写缓存，下次种植重新采样");
    }

    @Test
    void rejectionByNameSurvivesReorderingAndRejectsUnknown() {
        // 上线按名字而非 ordinal：枚举重排后旧名仍解析到同一个理由。
        for (SaplingRejection rejection : SaplingRejection.values()) {
            assertEquals(rejection, SaplingRejection.byName(rejection.name()));
        }
        assertNull(SaplingRejection.byName("NO_SUCH_REJECTION"));
    }

    @Test
    void missingRegistryFailsOpen() {
        MinecraftServer server = mock(MinecraftServer.class);
        when(server.registryAccess()).thenReturn(RegistryAccess.EMPTY);
        // 拿不到注册表属于环境异常：不该让玩家背锅，放行给既有链路。
        SaplingSamples.Trial trial = SaplingSamples.trial(server, OAK_KEY, Blocks.DIRT.defaultBlockState());
        assertTrue(trial.supported());
        assertFalse(trial.fresh());
        assertNull(trial.rejection());
    }

    private static MinecraftServer serverWith(MappedRegistry<ConfiguredFeature<?, ?>> features) {
        MinecraftServer server = mock(MinecraftServer.class);
        RegistryAccess.Frozen access = mock(RegistryAccess.Frozen.class);
        when(access.registry(Registries.CONFIGURED_FEATURE))
            .thenReturn(java.util.Optional.<Registry<ConfiguredFeature<?, ?>>>of(features));
        when(server.registryAccess()).thenReturn(access);
        return server;
    }

    /** 把「什么都不放」的 feature 挂到橡木可能用到的**全部** key 上 —— 采样必然为空。
     *  四个都要挂：橡木的普通分支有 10% 概率走副树（FANCY_OAK），花变体还会优先取
     *  {@code OAK_BEES_005}，只挂一个 key 会随机落到「解析不到」而不是「采样为空」。 */
    private static MappedRegistry<ConfiguredFeature<?, ?>> features() {
        MappedRegistry<ConfiguredFeature<?, ?>> registry =
            new MappedRegistry<>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
        for (var key : java.util.List.of(TreeFeatures.OAK, TreeFeatures.OAK_BEES_005,
                TreeFeatures.FANCY_OAK, TreeFeatures.FANCY_OAK_BEES_005)) {
            Registry.register(registry, key,
                new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE));
        }
        return registry;
    }

    /** 把同一个 feature 实例挂到橡木可能用到的全部 key 上（重试时会重新 select）。 */
    private static MappedRegistry<ConfiguredFeature<?, ?>> featuresOf(Feature<NoneFeatureConfiguration> feature) {
        MappedRegistry<ConfiguredFeature<?, ?>> registry =
            new MappedRegistry<>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
        var configured = new ConfiguredFeature<>(feature, NoneFeatureConfiguration.INSTANCE);
        for (var key : java.util.List.of(TreeFeatures.OAK, TreeFeatures.OAK_BEES_005,
                TreeFeatures.FANCY_OAK, TreeFeatures.FANCY_OAK_BEES_005)) {
            Registry.register(registry, key, configured);
        }
        return registry;
    }

    /** 前 N 次返回「没长东西」，之后放一块原木。 */
    private static final class FlakyFeature extends Feature<NoneFeatureConfiguration> {
        private final java.util.concurrent.atomic.AtomicInteger emptyAttempts;

        FlakyFeature(int emptyAttempts) {
            super(NoneFeatureConfiguration.CODEC);
            this.emptyAttempts = new java.util.concurrent.atomic.AtomicInteger(emptyAttempts);
        }

        @Override
        public boolean place(net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<NoneFeatureConfiguration> context) {
            if (emptyAttempts.getAndDecrement() > 0) return false;
            context.level().setBlock(net.minecraft.core.BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            return true;
        }
    }

    /** 空注册表：select 解析不到 feature。 */
    private static MappedRegistry<ConfiguredFeature<?, ?>> emptyFeatures() {
        return new MappedRegistry<>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
    }

    /** 调到代理白名单外的方法（getBiome）触发缺口中止；{@code placeBefore} 控制中止前是否写残留。 */
    private static final class GapAbortFeature extends Feature<NoneFeatureConfiguration> {
        private final boolean placeBefore;

        GapAbortFeature(boolean placeBefore) {
            super(NoneFeatureConfiguration.CODEC);
            this.placeBefore = placeBefore;
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            if (placeBefore) {
                context.level().setBlock(BlockPos.ZERO, Blocks.OAK_LOG.defaultBlockState(), 3);
            }
            context.level().getBiome(BlockPos.ZERO);
            return true;
        }
    }

    /** 写到场地越界位置触发预算中止。 */
    private static final class BudgetAbortFeature extends Feature<NoneFeatureConfiguration> {
        BudgetAbortFeature() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            context.level().setBlock(new BlockPos(Integer.MIN_VALUE, 0, 0),
                Blocks.OAK_LOG.defaultBlockState(), 3);
            return true;
        }
    }

    /** 统计 place 调用次数，用来断言结论有没有被缓存。 */
    private static final class CountingFeature extends Feature<NoneFeatureConfiguration> {
        int calls;

        CountingFeature() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
            calls++;
            return false;
        }
    }
}
