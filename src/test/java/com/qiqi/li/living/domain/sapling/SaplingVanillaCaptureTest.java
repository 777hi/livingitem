package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;

import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SaplingVanillaCaptureTest {
    private record Case(ResourceKey<ConfiguredFeature<?, ?>> feature, Block soil, Block stem, Block crown) {}

    private static final ResourceKey<ConfiguredFeature<?, ?>> BAMBOO_NO_PODZOL = ResourceKey.create(
        Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace("bamboo_no_podzol"));
    private static final ResourceKey<ConfiguredFeature<?, ?>> CHORUS_PLANT = ResourceKey.create(
        Registries.CONFIGURED_FEATURE, ResourceLocation.withDefaultNamespace("chorus_plant"));

    private static final List<Case> CASES = List.of(
        new Case(TreeFeatures.OAK, Blocks.GRASS_BLOCK, Blocks.OAK_LOG, Blocks.OAK_LEAVES),
        new Case(TreeFeatures.OAK_BEES_005, Blocks.GRASS_BLOCK, Blocks.OAK_LOG, Blocks.OAK_LEAVES),
        new Case(TreeFeatures.FANCY_OAK, Blocks.DIRT, Blocks.OAK_LOG, Blocks.OAK_LEAVES),
        new Case(TreeFeatures.FANCY_OAK_BEES_005, Blocks.DIRT, Blocks.OAK_LOG, Blocks.OAK_LEAVES),
        new Case(TreeFeatures.SPRUCE, Blocks.DIRT, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
        new Case(TreeFeatures.MEGA_SPRUCE, Blocks.DIRT, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
        new Case(TreeFeatures.MEGA_PINE, Blocks.DIRT, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES),
        new Case(TreeFeatures.BIRCH, Blocks.DIRT, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES),
        new Case(TreeFeatures.BIRCH_BEES_005, Blocks.DIRT, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES),
        new Case(TreeFeatures.JUNGLE_TREE_NO_VINE, Blocks.DIRT, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES),
        new Case(TreeFeatures.MEGA_JUNGLE_TREE, Blocks.DIRT, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES),
        new Case(TreeFeatures.ACACIA, Blocks.DIRT, Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES),
        new Case(TreeFeatures.DARK_OAK, Blocks.DIRT, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES),
        new Case(TreeFeatures.CHERRY, Blocks.DIRT, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES),
        new Case(TreeFeatures.CHERRY_BEES_005, Blocks.DIRT, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES),
        new Case(TreeFeatures.MANGROVE, Blocks.MUD, Blocks.MANGROVE_LOG, Blocks.MANGROVE_ROOTS),
        new Case(TreeFeatures.TALL_MANGROVE, Blocks.MUD, Blocks.MANGROVE_LOG, Blocks.MUDDY_MANGROVE_ROOTS),
        new Case(TreeFeatures.AZALEA_TREE, Blocks.CLAY, Blocks.OAK_LOG, Blocks.ROOTED_DIRT),
        new Case(TreeFeatures.HUGE_RED_MUSHROOM, Blocks.MYCELIUM, Blocks.MUSHROOM_STEM, Blocks.RED_MUSHROOM_BLOCK),
        new Case(TreeFeatures.HUGE_BROWN_MUSHROOM, Blocks.PODZOL, Blocks.MUSHROOM_STEM, Blocks.BROWN_MUSHROOM_BLOCK),
        new Case(TreeFeatures.CRIMSON_FUNGUS_PLANTED, Blocks.CRIMSON_NYLIUM, Blocks.CRIMSON_STEM, Blocks.NETHER_WART_BLOCK),
        new Case(TreeFeatures.WARPED_FUNGUS_PLANTED, Blocks.WARPED_NYLIUM, Blocks.WARPED_STEM, Blocks.WARPED_WART_BLOCK)
    );

    private static final Map<TagKey<Block>, List<Holder<Block>>> PREVIOUS_TAGS = new HashMap<>();
    private static Registry<ConfiguredFeature<?, ?>> features;

    @BeforeAll
    static void loadVanillaFixtures() throws Exception {
        var blocks = BuiltInRegistries.BLOCK;
        blocks.getTags().forEach(pair -> PREVIOUS_TAGS.put(pair.getFirst(), pair.getSecond().stream().toList()));
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()))) {
            var tags = new HashMap<TagKey<Block>, List<Holder<Block>>>();
            var loader = new TagLoader<Holder<Block>>(blocks::getHolder, "tags/block");
            loader.loadAndBuild(resources).forEach((id, values) -> tags.put(TagKey.create(Registries.BLOCK, id), List.copyOf(values)));
            assertTrue(tags.containsKey(BlockTags.DIRT), "Vanilla data pack is required by this fixture");
            blocks.bindTags(tags);

            var configured = new MappedRegistry<ConfiguredFeature<?, ?>>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
            var ops = RegistryOps.create(JsonOps.INSTANCE, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
            var keys = Stream.concat(CASES.stream().map(Case::feature), Stream.of(BAMBOO_NO_PODZOL, CHORUS_PLANT)).toList();
            for (var key : keys) {
                var file = key.location().withPath(path -> "worldgen/configured_feature/" + path + ".json");
                try (var reader = resources.getResourceOrThrow(file).openAsReader()) {
                    var feature = ConfiguredFeature.DIRECT_CODEC.parse(ops, JsonParser.parseReader(reader)).getOrThrow();
                    Registry.register(configured, key, feature);
                }
            }
            features = configured.freeze();
        }
    }

    @AfterAll
    static void restoreTags() {
        var blocks = BuiltInRegistries.BLOCK;
        Map<TagKey<Block>, List<Holder<Block>>> restored = new HashMap<>(PREVIOUS_TAGS);
        blocks.getTags().forEach(pair -> restored.putIfAbsent(pair.getFirst(), List.of()));
        blocks.bindTags(restored);
    }

    @Test
    void everyTreeVariantIncludingFallbacksProducesStemAndCrown() {
        for (Case entry : CASES) {
            assertTrue(IntStream.range(0, 64).anyMatch(seed -> {
                var totals = capture(entry.feature(), entry.soil(), seed);
                return total(totals, entry.stem()) > 0 && total(totals, entry.crown()) > 0;
            }), entry.feature().location().toString());
        }
    }

    @Test
    void bambooNoPodzolCapturesBambooStalksOnDirtWithoutPodzol() {
        var totals = capture(BAMBOO_NO_PODZOL, Blocks.DIRT, 0);
        assertTrue(total(totals, Blocks.BAMBOO) > 0);
        assertEquals(0L, total(totals, Blocks.PODZOL));
    }

    @Test
    void chorusPlantCapturesStemsAndFlowersOnEndStone() {
        var totals = capture(CHORUS_PLANT, Blocks.END_STONE, 0);
        assertTrue(total(totals, Blocks.CHORUS_PLANT) > 0);
        assertTrue(total(totals, Blocks.CHORUS_FLOWER) > 0);
    }

    @Test
    void beeVariantCanCaptureNestButDoesNotRequireBeesOrFlowers() {
        var feature = TreeFeatures.OAK_BEES_005;
        assertTrue(IntStream.range(0, 128).anyMatch(seed -> total(capture(feature, Blocks.GRASS_BLOCK, seed), Blocks.BEE_NEST) > 0));
        assertTrue(IntStream.range(0, 32).anyMatch(seed -> {
            var totals = capture(feature, Blocks.GRASS_BLOCK, seed);
            return total(totals, Blocks.BEE_NEST) == 0 && total(totals, Blocks.OAK_LOG) > 0;
        }));
    }

    @Test
    void highFungiAreNotClippedAndBaseSoilRewritesAreExcluded() {
        int highSeed = IntStream.range(0, 1024).filter(seed -> {
            RandomSource random = RandomSource.create(seed);
            int height = random.nextInt(10) + 4;
            return height >= 11 && random.nextInt(12) == 0;
        }).findFirst().orElseThrow();
        assertTrue(total(capture(TreeFeatures.CRIMSON_FUNGUS_PLANTED, Blocks.CRIMSON_NYLIUM, highSeed), Blocks.CRIMSON_STEM) >= 22);
        assertTrue(total(capture(TreeFeatures.WARPED_FUNGUS_PLANTED, Blocks.WARPED_NYLIUM, highSeed), Blocks.WARPED_STEM) >= 22);
        assertTrue(capture(TreeFeatures.CRIMSON_FUNGUS_PLANTED, Blocks.WARPED_NYLIUM, highSeed).isEmpty());
        assertEquals(0L, total(capture(TreeFeatures.OAK, Blocks.GRASS_BLOCK, 0), Blocks.DIRT),
            "草方块被橡树改写成泥土属于基底整理，不计入收成");
        assertEquals(0L, total(capture(TreeFeatures.OAK, Blocks.DIRT, 0), Blocks.DIRT));
        assertEquals(0L, total(capture(TreeFeatures.MEGA_SPRUCE, Blocks.DIRT, 0), Blocks.PODZOL),
            "巨型云杉铺的 133 块灰化土在基底层，不计入收成");
    }

    @Test
    void profilesUseVanillaModeAndPreferFlowersWithPlainFallback() {
        assertEquals(Optional.empty(), SaplingProfiles.mode(Items.DARK_OAK_SAPLING, 6));
        assertEquals(Optional.of(true), SaplingProfiles.mode(Items.DARK_OAK_SAPLING, 8));
        assertEquals(Optional.of(false), SaplingProfiles.mode(Items.SPRUCE_SAPLING, 6));
        assertEquals(Optional.of(true), SaplingProfiles.mode(Items.SPRUCE_SAPLING, 8));
        assertEquals(Optional.of(false), SaplingProfiles.mode(Items.OAK_SAPLING, 8));
        assertEquals(Optional.of(false), SaplingProfiles.mode(Items.RED_MUSHROOM, 8));
        assertFalse(SaplingProfiles.isSeed(Items.WHEAT_SEEDS));
        assertFalse(SaplingProfiles.isBase(Items.STONE));
        assertTrue(SaplingProfiles.isBase(Items.WARPED_NYLIUM));
        assertTrue(SaplingProfiles.canPlant(Items.BROWN_MUSHROOM, Blocks.WARPED_NYLIUM.defaultBlockState()));
        // 栽培准入改为问原版 canSurvive（2026-12-01）：菌认 #nylium 全部，不再只认自己那一种。
        assertTrue(SaplingProfiles.canPlant(Items.CRIMSON_FUNGUS, Blocks.WARPED_NYLIUM.defaultBlockState()));
        assertTrue(SaplingProfiles.canPlant(Items.CRIMSON_FUNGUS, Blocks.DIRT.defaultBlockState()));
        assertTrue(SaplingProfiles.canPlant(Items.OAK_SAPLING, Blocks.DIRT.defaultBlockState()));
        assertFalse(SaplingProfiles.canPlant(Items.OAK_SAPLING, Blocks.CLAY.defaultBlockState()),
            "黏土只对红树苗/杜鹃开放（MangrovePropaguleBlock、AzaleaBlock 各自覆写）");
        assertTrue(SaplingProfiles.canPlant(Items.MANGROVE_PROPAGULE, Blocks.CLAY.defaultBlockState()));
        assertFalse(SaplingProfiles.canPlant(Items.RED_MUSHROOM, Blocks.FARMLAND.defaultBlockState()),
            "耕地非满方块，原版蘑菇种不上");
        assertEquals(0.1F, SaplingProfiles.branch(Items.OAK_SAPLING, false).secondaryChance());
        assertEquals(0.5F, SaplingProfiles.branch(Items.SPRUCE_SAPLING, true).secondaryChance());
        assertEquals(0.85F, SaplingProfiles.branch(Items.MANGROVE_PROPAGULE, false).secondaryChance());
        assertSame(features.get(TreeFeatures.BIRCH_BEES_005), SaplingProfiles.select(Items.BIRCH_SAPLING, false, features, RandomSource.create(0)));
        var plain = new MappedRegistry<ConfiguredFeature<?, ?>>(Registries.CONFIGURED_FEATURE, Lifecycle.stable());
        Registry.register(plain, TreeFeatures.BIRCH, features.get(TreeFeatures.BIRCH));
        assertSame(features.get(TreeFeatures.BIRCH), SaplingProfiles.select(Items.BIRCH_SAPLING, false, plain, RandomSource.create(0)));
    }

    private static Map<BlockState, Long> capture(ResourceKey<ConfiguredFeature<?, ?>> key, Block soil, int seed) {
        return SaplingCapture.capture(features.getOrThrow(key), soil.defaultBlockState(), RandomSource.create(seed));
    }

    private static long total(Map<BlockState, Long> sample, Block block) {
        return sample.entrySet().stream().filter(entry -> entry.getKey().is(block)).mapToLong(Map.Entry::getValue).sum();
    }
}
