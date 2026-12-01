package com.qiqi.li.living.domain.sapling;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;

/** 原版种植物与生成分支。栽培准入不在这张表里 —— 见 {@link #canPlant}。 */
final class SaplingProfiles {
    /** 活基底白名单的基线：原版九种 dirt 系 + 耕地 + 黏土 + 两种菌岩。
     *
     *  <p>主判据是标签（{@link BlockTags#DIRT} / {@link BlockTags#NYLIUM}）—— 模组方块只要
     *  进了标签就自动成为活基底，不用改我们一行代码。这张表兜的是「标签尚未绑定」的时刻：
     *  客户端图标注册发生在资源重载期，此时内建注册表的标签未必已绑，纯靠标签会让原版
     *  13 种基底整体掉出白名单（表现是全部退回原版 3D 图标）。</p> */
    private static final Set<Block> VANILLA_BASES = Set.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.COARSE_DIRT, Blocks.MYCELIUM, Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.MUDDY_MANGROVE_ROOTS, Blocks.FARMLAND, Blocks.CLAY, Blocks.CRIMSON_NYLIUM,
        Blocks.WARPED_NYLIUM);

    /** 纯土壤/菌岩材质：基底层的这些改写属于地面整理（如巨树铺灰化土），不算整树产出。
     *  不含 rooted_dirt / muddy_mangrove_roots —— 那些是树体根块。 */
    private static final Set<Block> GROUND_MATERIALS = Set.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.COARSE_DIRT, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.CLAY, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM);

    static boolean isGroundMaterial(Block block) {
        return GROUND_MATERIALS.contains(block) || block == Blocks.FARMLAND;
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

    /** 生成分支（{@code TreeGrower} 的 tree / mega_tree）与 feature 类型。
     *  栽培准入不在这里 —— 那是原版 {@code canSurvive} 的答案，见 {@link #canPlant}。 */
    private record Profile(@Nullable Branch ordinary, @Nullable Branch mega, Feature<?> feature) {
        @Nullable Branch branch(boolean useMega) {
            return useMega ? mega : ordinary;
        }
    }

    private static final Map<Item, Profile> PROFILES = Map.ofEntries(
        Map.entry(Items.OAK_SAPLING, tree(
            new Branch(new Variant(TreeFeatures.OAK, TreeFeatures.OAK_BEES_005),
                new Variant(TreeFeatures.FANCY_OAK, TreeFeatures.FANCY_OAK_BEES_005), 0.1F), null)),
        Map.entry(Items.SPRUCE_SAPLING, tree(branch(TreeFeatures.SPRUCE),
            new Branch(plain(TreeFeatures.MEGA_SPRUCE), plain(TreeFeatures.MEGA_PINE), 0.5F))),
        Map.entry(Items.BIRCH_SAPLING, tree(branch(TreeFeatures.BIRCH, TreeFeatures.BIRCH_BEES_005), null)),
        Map.entry(Items.JUNGLE_SAPLING, tree(branch(TreeFeatures.JUNGLE_TREE_NO_VINE), branch(TreeFeatures.MEGA_JUNGLE_TREE))),
        Map.entry(Items.ACACIA_SAPLING, tree(branch(TreeFeatures.ACACIA), null)),
        Map.entry(Items.DARK_OAK_SAPLING, tree(null, branch(TreeFeatures.DARK_OAK))),
        Map.entry(Items.CHERRY_SAPLING, tree(branch(TreeFeatures.CHERRY, TreeFeatures.CHERRY_BEES_005), null)),
        Map.entry(Items.MANGROVE_PROPAGULE, tree(
            new Branch(plain(TreeFeatures.MANGROVE), plain(TreeFeatures.TALL_MANGROVE), 0.85F), null)),
        Map.entry(Items.AZALEA, tree(branch(TreeFeatures.AZALEA_TREE), null)),
        Map.entry(Items.FLOWERING_AZALEA, tree(branch(TreeFeatures.AZALEA_TREE), null)),
        Map.entry(Items.RED_MUSHROOM, new Profile(branch(TreeFeatures.HUGE_RED_MUSHROOM), null, Feature.HUGE_RED_MUSHROOM)),
        Map.entry(Items.BROWN_MUSHROOM, new Profile(branch(TreeFeatures.HUGE_BROWN_MUSHROOM), null, Feature.HUGE_BROWN_MUSHROOM)),
        Map.entry(Items.CRIMSON_FUNGUS, new Profile(branch(TreeFeatures.CRIMSON_FUNGUS_PLANTED), null, Feature.HUGE_FUNGUS)),
        Map.entry(Items.WARPED_FUNGUS, new Profile(branch(TreeFeatures.WARPED_FUNGUS_PLANTED), null, Feature.HUGE_FUNGUS))
    );

    /** 从方块自身读出的生成分支（不含 feature 类型，那要按方块类另行判定）。 */
    record Derived(@Nullable Branch ordinary, @Nullable Branch mega) {}

    /** 从方块自身推导生成分支 —— 迁移阶段的对照实现。
     *
     *  <p>顺序是「先证明推导 == 手抄，再让运行时改用它」：{@link SaplingProfileDerivationTest}
     *  逐项比对本方法与 {@link #PROFILES}，全绿之后才允许删表。这样推导出错是测试红，不是玩家崩。</p> */
    @Nullable
    static Derived derive(Block block) {
        GrowerAccess.Snapshot snapshot = GrowerAccess.of(block);
        return snapshot == null ? null : new Derived(branchOf(snapshot, false), branchOf(snapshot, true));
    }

    @Nullable
    private static Branch branchOf(GrowerAccess.Snapshot snapshot, boolean mega) {
        if (mega) {
            if (snapshot.megaTree() == null) return null;
            Variant secondary = snapshot.secondaryMegaTree() == null
                ? null
                : new Variant(snapshot.secondaryMegaTree(), null);
            return new Branch(new Variant(snapshot.megaTree(), null), secondary, chanceOf(secondary, snapshot));
        }
        if (snapshot.tree() == null) return null;
        Variant secondary = snapshot.secondaryTree() == null
            ? null
            : new Variant(snapshot.secondaryTree(), snapshot.secondaryFlowers());
        return new Branch(new Variant(snapshot.tree(), snapshot.flowers()), secondary, chanceOf(secondary, snapshot));
    }

    /** 没有副分支时把概率归零 —— {@code TreeGrower} 只有一个 {@code secondaryChance} 供普通/巨树
     *  两条分支共用（云杉是 0.5），而我们模型里概率只在有副分支时有意义。
     *  归一化不让任何行为改变：{@code Branch#choose} 对空副分支根本不看概率。 */
    private static float chanceOf(@Nullable Variant secondary, GrowerAccess.Snapshot snapshot) {
        return secondary == null ? 0.0F : snapshot.secondaryChance();
    }

    /** 「哪些方块值得登记成活基底物品」—— 与「能种什么」是两件事。
     *
     *  <p>判据放在标签上而不是逐块列举：模组方块进了 {@code #minecraft:dirt} 或 {@code #nylium}
     *  就自动进来。这<b>不等于</b>放宽种植准入（那由 {@link #canPlant} 问原版），
     *  它决定的是「哪些物品能当活树苗的载体、配专属图标、参与活化」。</p>
     *
     *  <p>⚠️ 不按原版 {@code canSurvive} 反推：原版蘑菇认任意实心方块，按那个口径
     *  石头、木板都会变成活基底，图标要为一整个方块库做派生。</p> */
    static boolean isBase(Item item) {
        if (!(item instanceof BlockItem blockItem)) return false;
        Block block = blockItem.getBlock();
        if (VANILLA_BASES.contains(block)) return true;
        BlockState state = block.defaultBlockState();
        return state.is(BlockTags.DIRT) || state.is(BlockTags.NYLIUM);
    }

    static boolean isSeed(Item item) {
        return PROFILES.containsKey(item);
    }

    /** 已登记的全部种子。迁移期用于逐项比对（{@code SaplingProfileDerivationTest}）。 */
    static Set<Item> seeds() {
        return PROFILES.keySet();
    }

    /** 栽培准入 —— 问原版，不查表。
     *
     *  <p>{@code canSurvive} 是唯一权威判据：它自动覆盖 {@code MangrovePropaguleBlock} 认黏土、
     *  {@code FungusBlock} 认菌岩/菌丝/灵魂土/泥土、{@code MushroomBlock} 认实心方块+光照，
     *  以及第三方土壤实现的 NeoForge {@code canSustainPlant} 钩子。手抄表把菌收窄了 10 种基底，
     *  又误许蘑菇种在耕地上 —— 2026-12-01 探针实测，两处都已随本次改造归位。</p> */
    static boolean canPlant(Item seed, BlockState base) {
        if (!PROFILES.containsKey(seed) || !(seed instanceof BlockItem blockItem)) return false;
        return SoilProbe.canSurvive(blockItem.getBlock().defaultBlockState(), base);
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

    private static Profile tree(@Nullable Branch ordinary, @Nullable Branch mega) {
        return new Profile(ordinary, mega, Feature.TREE);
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
