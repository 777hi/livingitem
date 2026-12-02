package com.qiqi.li.living.domain.sapling;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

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

    /** 生成分支：普通与巨树各一条。栽培准入不在这里 —— 那是原版 {@code canSurvive} 的答案。 */
    private record Profile(@Nullable Branch ordinary, @Nullable Branch mega) {
        @Nullable Branch branch(boolean useMega) {
            return useMega ? mega : ordinary;
        }
    }

    /** 方块 → 生成分支。{@code TreeGrower} 是方块注册后就不再变的静态属性，而
     *  {@link #isSeed} / {@link #mode} 会在**客户端每帧**的交互谓词里被问到 ——
     *  没有缓存的话每帧都要读一遍私有字段并新建 Branch/Variant。 */
    private static final Map<Block, Optional<Profile>> CACHE = new ConcurrentHashMap<>();

    @Nullable
    private static Profile profile(Block block) {
        return CACHE.computeIfAbsent(block, key -> Optional.ofNullable(derive(key))).orElse(null);
    }

    @Nullable
    private static Profile profile(Item seed) {
        return seed instanceof BlockItem blockItem ? profile(blockItem.getBlock()) : null;
    }

    /** 从方块自身推导生成分支 —— 原版把结构放在私有字段里，见 {@link GrowerAccess}。
     *
     *  <p>⚠️ 两条分支都为空的 {@code TreeGrower} 是合法存在的（子类把 {@code growTree}
     *  整个改写成放一个结构，四个 Optional 全是空）。这种方块仍然**算种子**，
     *  好让试种闸门给出明确的「种不出来」；
     *  如果在这里返回 null，它就会从「被拒绝」退化成「点了没反应」。</p> */
    @Nullable
    private static Profile derive(Block block) {
        GrowerAccess.Snapshot snapshot = GrowerAccess.of(block);
        return snapshot == null ? null : new Profile(branchOf(snapshot, false), branchOf(snapshot, true));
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
     *  它决定的是「哪些物品能当活树苗的载体、参与活化」。</p>
     *
     *  <p>⚠️ 平面图标<b>不</b>跟着标签走：客户端图标在 mod 构造期注册，那时模组物品尚未注册、
     *  方块标签也未绑定，标签判定只会得到空集。所以图标只认 {@link #iconBases()} 这 13 项
     *  原版基底；模组基底能活化、能种，但图标沿用原版模型 + 活标记。</p>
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

    /** 平面图标覆盖的原版基底 —— 比 {@link #isBase} 窄，不含标签扩展。
     *
     *  <p>原因见 {@link #isBase}：客户端图标注册早于模组物品注册与标签绑定，
     *  唯一可靠的集合就是这份原版清单。</p> */
    static Set<Block> iconBases() {
        return VANILLA_BASES;
    }

    /** 是不是一颗「可栽培的种子」—— 判据是方块自带生成分支，**不再有物品白名单**。
     *
     *  <p>模组树苗因此自动纳入（只要它的方块还是原版那三类之一）。「认得出」不等于
     *  「种得出来」：虚拟采样失败时由 {@code SaplingSamples#trial} 在种植那一刻拒绝，
     *  **绝不扣种子** —— 这一步是「认出但种不出」唯一的安全网。</p>
     *
     *  <p>另有兜底：只出现在 {@code #minecraft:saplings} 标签里、读不到生成器的方块
     *  （自定义方块类的模组树苗）也算种子 —— 它终归种不出来，但至少会走到试种闸门
     *  给出明确拒绝，而不是「点了没反应」。见 {@link #rejection}。</p> */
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

    /** 栽培准入 —— 问原版，不查表。
     *
     *  <p>{@code canSurvive} 是唯一权威判据：它自动覆盖 {@code MangrovePropaguleBlock} 认黏土、
     *  {@code FungusBlock} 认菌岩/菌丝/灵魂土/泥土、{@code MushroomBlock} 认实心方块+光照，
     *  以及第三方土壤实现的 NeoForge {@code canSustainPlant} 钩子。手抄表把菌收窄了 10 种基底，
     *  又误许蘑菇种在耕地上 —— 2026-12-01 探针实测，两处都已随本次改造归位。</p> */
    static boolean canPlant(Item seed, BlockState base) {
        if (!(seed instanceof BlockItem blockItem) || !isSeed(seed)) return false;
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
