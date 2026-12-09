package com.qiqi.li.living.domain.sapling;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/** 自动读取或声明种植物的生成分支。 */
final class SaplingProfiles {
    private static final TagKey<Block> BASES = BlockTags.create(
        ResourceLocation.fromNamespaceAndPath("living_item", "sapling_bases"));

    /** 原有通用基底的原版兜底；声明新增的基底不改变旧品种的准入。 */
    private static final Set<Block> VANILLA_BASES = Set.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.COARSE_DIRT, Blocks.MYCELIUM, Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.MUDDY_MANGROVE_ROOTS, Blocks.FARMLAND, Blocks.CLAY, Blocks.CRIMSON_NYLIUM,
        Blocks.WARPED_NYLIUM);

    /** 纯土壤/菌岩材质：基底层的这些改写属于地面整理（如巨树铺灰化土），不算整树产出。
     *
     *  <p>主判据是标签 —— 模组草方块在树生长时换成的「自己那种泥土」会进 {@code #dirt}，
     *  自动算作整理；手抄的 11 项只兜「标签尚未绑定」的时刻（单测环境）。
     *  见 {@link #isGroundMaterial}。</p> */
    private static final Set<Block> VANILLA_GROUND = Set.of(Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.PODZOL,
        Blocks.COARSE_DIRT, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.CLAY, Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.FARMLAND);

    /** 在 {@code #dirt} 标签里、但属于**树体**而不是地面整理的两块 —— 它们必须继续算产出。 */
    private static final Set<Block> ROOT_BLOCKS = Set.of(Blocks.ROOTED_DIRT, Blocks.MUDDY_MANGROVE_ROOTS);

    static boolean isGroundMaterial(Block block) {
        if (ROOT_BLOCKS.contains(block)) return false;
        if (VANILLA_GROUND.contains(block)) return true;
        BlockState state = block.defaultBlockState();
        return state.is(BlockTags.DIRT) || state.is(BlockTags.NYLIUM);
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

    /** 生成分支：普通与巨树各一条，显式声明只提供普通分支。 */
    private record Profile(@Nullable Branch ordinary, @Nullable Branch mega, @Nullable SaplingProfileData declared) {
        @Nullable Branch branch(boolean useMega) {
            return useMega ? mega : ordinary;
        }
    }

    /** 只缓存方块自身的生长器；数据包声明每次从物品读取。 */
    private static final Map<Block, Optional<Profile>> CACHE = new ConcurrentHashMap<>();

    @Nullable
    private static Profile profile(Item seed) {
        if (!(seed instanceof BlockItem blockItem)) return null;
        var automatic = CACHE.computeIfAbsent(blockItem.getBlock(), block -> Optional.ofNullable(derive(block)));
        if (automatic.isPresent()) return automatic.get();
        var declared = SaplingProfileData.get(seed);
        if (declared == null) return null;
        var feature = ResourceKey.create(Registries.CONFIGURED_FEATURE, declared.feature());
        return new Profile(new Branch(new Variant(feature, null), null, 0), null, declared);
    }

    @Nullable
    static SaplingProfileData.Stamp stamp(Item seed) {
        var profile = profile(seed);
        return profile == null || profile.declared() == null ? null : profile.declared().stamp();
    }

    static boolean canUseBoneMeal(Item seed) {
        var profile = profile(seed);
        return profile == null || profile.declared() == null
            || ((BlockItem) seed).getBlock() instanceof BonemealableBlock;
    }

    /** 空分支也是已读出的生长器，试种时仍须报告 {@link SaplingRejection#NO_BRANCH}。 */
    @Nullable
    private static Profile derive(Block block) {
        GrowerAccess.Snapshot snapshot = GrowerAccess.of(block);
        return snapshot == null ? null : new Profile(branchOf(snapshot, false), branchOf(snapshot, true), null);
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

    /** 活基底的功能认领与交互路由共用标签。 */
    static boolean isBase(Item item) {
        return item instanceof BlockItem blockItem && (VANILLA_BASES.contains(blockItem.getBlock())
            || blockItem.getBlock().defaultBlockState().is(BASES));
    }

    private static boolean isGeneralBase(BlockState state) {
        return VANILLA_BASES.contains(state.getBlock()) || state.is(BlockTags.DIRT) || state.is(BlockTags.NYLIUM);
    }

    /** 标准生长器、数据声明或 {@code #minecraft:saplings} 候选；试种负责验证实际生成。 */
    static boolean isSeed(Item item) {
        return profile(item) != null || taggedSapling(item);
    }

    /** 「这颗种子为什么种不出来」—— {@code null} = 有分支，交给试种闸门判断。 */
    @Nullable
    static SaplingRejection rejection(Item seed) {
        Profile profile = profile(seed);
        if (profile == null) {
            return taggedSapling(seed) ? SaplingRejection.UNREADABLE : null;
        }
        return profile.ordinary() == null && profile.mega() == null ? SaplingRejection.NO_BRANCH : null;
    }

    /** 只在 {@code #minecraft:saplings} 里、读不到生成器的方块。 */
    private static boolean taggedSapling(Item item) {
        return item instanceof BlockItem blockItem
            && blockItem.getBlock().defaultBlockState().is(BlockTags.SAPLINGS);
    }

    /** 基底先按品种配对，再由原版存活判定决定能否种下。 */
    static boolean canPlant(Item seed, BlockState base) {
        if (!(seed instanceof BlockItem blockItem)) return false;
        var profile = profile(seed);
        if (profile == null && !taggedSapling(seed)) return false;
        var declared = profile == null ? null : profile.declared();
        if (!(declared == null ? isGeneralBase(base) : declared.allows(base))) return false;
        BlockState plant = blockItem.getBlock().defaultBlockState();
        // 并集语义：干燥世界站不住时，再问一次「基底泡在水里」—— 见 {@link SoilProbe#canSurvive}。
        return SoilProbe.canSurvive(plant, base) || SoilProbe.canSurvive(plant, base, true);
    }

    static Optional<Boolean> mode(Item seed, int count) {
        if (count <= 0) return Optional.empty();
        Profile profile = profile(seed);
        if (profile == null) {
            // 标签兜底的「读不到生成器」：放行一次尝试，让试种闸门给出 UNREADABLE。
            return taggedSapling(seed) ? Optional.of(false) : Optional.empty();
        }
        if (profile.mega() != null && count % 4 == 0) return Optional.of(true);
        if (profile.ordinary() != null) return Optional.of(false);
        // 两条分支都空（结构树一类）：放行一次单株尝试，让试种闸门拒绝并给出 NO_BRANCH；
        // 只有「仅巨树」的种子才继续要求 4 株。
        return profile.mega() == null ? Optional.of(false) : Optional.empty();
    }

    @Nullable
    static Branch branch(Item seed, boolean mega) {
        Profile profile = profile(seed);
        return profile == null ? null : profile.branch(mega);
    }

    /** 取这次生长要用哪个配置。**不再校验 feature 类型**：模组树苗可能指向自定义
     *  {@code Feature}，「类型对不对」交给试种（{@code SaplingSamples#trial}）用实际结果回答，
     *  而不是靠一张我们猜的类型表把它挡在门外。 */
    @Nullable
    static ConfiguredFeature<?, ?> select(Item seed, boolean mega, Registry<ConfiguredFeature<?, ?>> registry, RandomSource random) {
        Profile profile = profile(seed);
        Branch branch = profile == null ? null : profile.branch(mega);
        return branch == null ? null : branch.choose(random).resolve(registry);
    }

    private SaplingProfiles() {}
}
