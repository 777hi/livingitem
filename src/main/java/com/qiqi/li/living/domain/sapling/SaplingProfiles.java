package com.qiqi.li.living.domain.sapling;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;

/** 1.21.1 原版栽培准入和生成分支；不把第三方标签扩展视为已验证的栽培配置。 */
final class SaplingProfiles {
    private static final Set<Block> DIRT = Set.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.COARSE_DIRT, Blocks.MYCELIUM, Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.MUDDY_MANGROVE_ROOTS);

    /** 纯土壤/菌岩材质：基底层的这些改写属于地面整理（如巨树铺灰化土），不算整树产出。
     *  不含 rooted_dirt / muddy_mangrove_roots —— 那些是树体根块。 */
    private static final Set<Block> GROUND_MATERIALS = Set.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.COARSE_DIRT, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.CLAY, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM);

    static boolean isGroundMaterial(Block block) {
        return GROUND_MATERIALS.contains(block) || block == Blocks.FARMLAND;
    }

    private enum Soil {
        TREE, CLAY_TREE, MUSHROOM, CRIMSON, WARPED;

        boolean accepts(Block base) {
            return switch (this) {
                case TREE -> DIRT.contains(base) || base == Blocks.FARMLAND;
                case CLAY_TREE -> TREE.accepts(base) || base == Blocks.CLAY;
                case MUSHROOM -> DIRT.contains(base) || CRIMSON.accepts(base) || WARPED.accepts(base);
                case CRIMSON -> base == Blocks.CRIMSON_NYLIUM;
                case WARPED -> base == Blocks.WARPED_NYLIUM;
            };
        }
    }

    // 蜂巢版优先；仅缺失该资源时回退到同一树形的无花版。
    record Variant(ResourceKey<ConfiguredFeature<?, ?>> plain, @Nullable ResourceKey<ConfiguredFeature<?, ?>> flowers) {
        @Nullable ConfiguredFeature<?, ?> resolve(Registry<ConfiguredFeature<?, ?>> registry) {
            var preferred = flowers == null ? null : registry.get(flowers);
            return preferred == null ? registry.get(plain) : preferred;
        }
    }

    record Branch(Variant main, @Nullable Variant secondary, float secondaryChance) {
        Variant choose(RandomSource random) {
            return secondary != null && random.nextFloat() < secondaryChance ? secondary : main;
        }
    }

    private record Profile(Soil soil, @Nullable Branch ordinary, @Nullable Branch mega, Feature<?> feature) {
        @Nullable Branch branch(boolean useMega) {
            return useMega ? mega : ordinary;
        }
    }

    private static final Map<Item, Profile> PROFILES = Map.ofEntries(
        Map.entry(Items.OAK_SAPLING, tree(Soil.TREE,
            new Branch(new Variant(TreeFeatures.OAK, TreeFeatures.OAK_BEES_005),
                new Variant(TreeFeatures.FANCY_OAK, TreeFeatures.FANCY_OAK_BEES_005), 0.1F), null)),
        Map.entry(Items.SPRUCE_SAPLING, tree(Soil.TREE, branch(TreeFeatures.SPRUCE),
            new Branch(plain(TreeFeatures.MEGA_SPRUCE), plain(TreeFeatures.MEGA_PINE), 0.5F))),
        Map.entry(Items.BIRCH_SAPLING, tree(Soil.TREE, branch(TreeFeatures.BIRCH, TreeFeatures.BIRCH_BEES_005), null)),
        Map.entry(Items.JUNGLE_SAPLING, tree(Soil.TREE, branch(TreeFeatures.JUNGLE_TREE_NO_VINE), branch(TreeFeatures.MEGA_JUNGLE_TREE))),
        Map.entry(Items.ACACIA_SAPLING, tree(Soil.TREE, branch(TreeFeatures.ACACIA), null)),
        Map.entry(Items.DARK_OAK_SAPLING, tree(Soil.TREE, null, branch(TreeFeatures.DARK_OAK))),
        Map.entry(Items.CHERRY_SAPLING, tree(Soil.TREE, branch(TreeFeatures.CHERRY, TreeFeatures.CHERRY_BEES_005), null)),
        Map.entry(Items.MANGROVE_PROPAGULE, tree(Soil.CLAY_TREE,
            new Branch(plain(TreeFeatures.MANGROVE), plain(TreeFeatures.TALL_MANGROVE), 0.85F), null)),
        Map.entry(Items.AZALEA, tree(Soil.CLAY_TREE, branch(TreeFeatures.AZALEA_TREE), null)),
        Map.entry(Items.FLOWERING_AZALEA, tree(Soil.CLAY_TREE, branch(TreeFeatures.AZALEA_TREE), null)),
        Map.entry(Items.RED_MUSHROOM, new Profile(Soil.MUSHROOM, branch(TreeFeatures.HUGE_RED_MUSHROOM), null, Feature.HUGE_RED_MUSHROOM)),
        Map.entry(Items.BROWN_MUSHROOM, new Profile(Soil.MUSHROOM, branch(TreeFeatures.HUGE_BROWN_MUSHROOM), null, Feature.HUGE_BROWN_MUSHROOM)),
        Map.entry(Items.CRIMSON_FUNGUS, new Profile(Soil.CRIMSON, branch(TreeFeatures.CRIMSON_FUNGUS_PLANTED), null, Feature.HUGE_FUNGUS)),
        Map.entry(Items.WARPED_FUNGUS, new Profile(Soil.WARPED, branch(TreeFeatures.WARPED_FUNGUS_PLANTED), null, Feature.HUGE_FUNGUS))
    );

    static boolean isBase(Item item) {
        return item instanceof BlockItem blockItem
            && (Soil.CLAY_TREE.accepts(blockItem.getBlock()) || Soil.MUSHROOM.accepts(blockItem.getBlock()));
    }

    static boolean isSeed(Item item) {
        return PROFILES.containsKey(item);
    }

    static boolean canPlant(Item seed, BlockState base) {
        Profile profile = PROFILES.get(seed);
        return profile != null && profile.soil().accepts(base.getBlock());
    }

    static Optional<Boolean> mode(Item seed, int count) {
        Profile profile = PROFILES.get(seed);
        if (profile == null || count <= 0) return Optional.empty();
        if (profile.mega() != null && count % 4 == 0) return Optional.of(true);
        return profile.ordinary() != null ? Optional.of(false) : Optional.empty();
    }

    @Nullable
    static Branch branch(Item seed, boolean mega) {
        Profile profile = PROFILES.get(seed);
        return profile == null ? null : profile.branch(mega);
    }

    @Nullable
    static ConfiguredFeature<?, ?> select(Item seed, boolean mega, Registry<ConfiguredFeature<?, ?>> registry, RandomSource random) {
        Profile profile = PROFILES.get(seed);
        Branch branch = profile == null ? null : profile.branch(mega);
        if (branch == null) return null;
        var configured = branch.choose(random).resolve(registry);
        return configured != null && configured.feature() == profile.feature() ? configured : null;
    }

    private static Profile tree(Soil soil, @Nullable Branch ordinary, @Nullable Branch mega) {
        return new Profile(soil, ordinary, mega, Feature.TREE);
    }

    private static Variant plain(ResourceKey<ConfiguredFeature<?, ?>> key) {
        return new Variant(key, null);
    }

    private static Branch branch(ResourceKey<ConfiguredFeature<?, ?>> main) {
        return new Branch(plain(main), null, 0);
    }

    private static Branch branch(ResourceKey<ConfiguredFeature<?, ?>> main, ResourceKey<ConfiguredFeature<?, ?>> flowers) {
        return new Branch(new Variant(main, flowers), null, 0);
    }

    private SaplingProfiles() {}
}
