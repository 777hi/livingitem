package com.qiqi.li.living.domain.sapling;

import java.lang.reflect.Field;
import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FungusBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/**
 * 生成分支的只读快照入口 —— 从方块自身的私有字段读取，不构造 {@code Profile}、不缓存判定。
 *
 * <p>生产走 L4 accessor mixin（字段改名 / 消失 = 启动期报错，失败是响的），
 * 单元测试不加载 mixin 时退回反射。</p>
 *
 * <p>契约由 L3 定义、L4 实现：mixin 只能声明在 L4，{@link SaplingProfiles} 在 L3。
 * 访问器方法名一律带 {@code living_item$} 前缀并显式指定目标成员。</p>
 */
public final class GrowerAccess {

    /** 生成分支的只读快照。{@code Optional.empty()} 在这里统一折成 {@code null}。 */
    public record Snapshot(
        @Nullable ResourceKey<ConfiguredFeature<?, ?>> tree,
        @Nullable ResourceKey<ConfiguredFeature<?, ?>> secondaryTree,
        @Nullable ResourceKey<ConfiguredFeature<?, ?>> flowers,
        @Nullable ResourceKey<ConfiguredFeature<?, ?>> secondaryFlowers,
        @Nullable ResourceKey<ConfiguredFeature<?, ?>> megaTree,
        @Nullable ResourceKey<ConfiguredFeature<?, ?>> secondaryMegaTree,
        float secondaryChance
    ) {}

    /** 由 {@code SaplingBlock} 的 mixin 实现。 */
    public interface SaplingSource {
        TreeGrower living_item$treeGrower();
    }

    /** 由 {@code MushroomBlock} / {@code FungusBlock} 的 mixin 实现。 */
    public interface FeatureSource {
        ResourceKey<ConfiguredFeature<?, ?>> living_item$feature();
    }

    /** 由 {@code TreeGrower} 的 mixin 实现。 */
    public interface Fields {
        Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$tree();

        Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$secondaryTree();

        Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$flowers();

        Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$secondaryFlowers();

        Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$megaTree();

        Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$secondaryMegaTree();

        float living_item$secondaryChance();
    }

    /**
     * 读一个方块的生成分支；读不到（不是这几类方块、或字段读取失败）返回 {@code null}。
     */
    @Nullable
    public static Snapshot of(Block block) {
        // 杜鹃不是 SaplingBlock：它把 TreeGrower.AZALEA 写死在 performBonemeal 里，
        // 没有自己的字段可读，只能认这个常量。
        if (block instanceof AzaleaBlock) {
            return of(TreeGrower.AZALEA);
        }
        if (block instanceof SaplingBlock sapling) {
            TreeGrower grower = sapling instanceof SaplingSource source
                ? source.living_item$treeGrower()
                : Reflect.treeGrower(sapling);
            return grower == null ? null : of(grower);
        }
        if (block instanceof MushroomBlock mushroom) {
            ResourceKey<ConfiguredFeature<?, ?>> feature = mushroom instanceof FeatureSource source
                ? source.living_item$feature()
                : Reflect.feature(Reflect.MUSHROOM_FEATURE, mushroom);
            return featureOnly(feature);
        }
        if (block instanceof FungusBlock fungus) {
            ResourceKey<ConfiguredFeature<?, ?>> feature = fungus instanceof FeatureSource source
                ? source.living_item$feature()
                : Reflect.feature(Reflect.FUNGUS_FEATURE, fungus);
            return featureOnly(feature);
        }
        return null;
    }

    /** 读一个现成 {@link TreeGrower} 的分支快照。 */
    @Nullable
    public static Snapshot of(TreeGrower grower) {
        // TreeGrower 是 final 且不声明实现 Fields（由 mixin 在运行期挂上）⇒ 必须先转 Object，
        // 否则 javac 直接判「不可能的类型转换」。
        if (((Object) grower) instanceof Fields fields) {
            return new Snapshot(
                fields.living_item$tree().orElse(null),
                fields.living_item$secondaryTree().orElse(null),
                fields.living_item$flowers().orElse(null),
                fields.living_item$secondaryFlowers().orElse(null),
                fields.living_item$megaTree().orElse(null),
                fields.living_item$secondaryMegaTree().orElse(null),
                fields.living_item$secondaryChance());
        }
        return Reflect.snapshot(grower);
    }

    @Nullable
    private static Snapshot featureOnly(@Nullable ResourceKey<ConfiguredFeature<?, ?>> feature) {
        return feature == null ? null : new Snapshot(feature, null, null, null, null, null, 0.0F);
    }

    /** 反射兜底：只在单测（mixin 未加载）与 mixin 未命中时使用。 */
    private static final class Reflect {
        private static final Field SAPLING_GROWER = field(SaplingBlock.class, "treeGrower");
        private static final Field MUSHROOM_FEATURE = field(MushroomBlock.class, "feature");
        private static final Field FUNGUS_FEATURE = field(FungusBlock.class, "feature");
        private static final Field TREE = field(TreeGrower.class, "tree");
        private static final Field SECONDARY_TREE = field(TreeGrower.class, "secondaryTree");
        private static final Field FLOWERS = field(TreeGrower.class, "flowers");
        private static final Field SECONDARY_FLOWERS = field(TreeGrower.class, "secondaryFlowers");
        private static final Field MEGA_TREE = field(TreeGrower.class, "megaTree");
        private static final Field SECONDARY_MEGA_TREE = field(TreeGrower.class, "secondaryMegaTree");
        private static final Field SECONDARY_CHANCE = field(TreeGrower.class, "secondaryChance");

        private static Field field(Class<?> owner, String name) {
            try {
                Field result = owner.getDeclaredField(name);
                result.setAccessible(true);
                return result;
            } catch (NoSuchFieldException | RuntimeException ignored) {
                return null;
            }
        }

        @Nullable
        private static Object read(@Nullable Field field, Object target) {
            if (field == null) return null;
            try {
                return field.get(target);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }

        @Nullable
        private static TreeGrower treeGrower(SaplingBlock sapling) {
            return read(SAPLING_GROWER, sapling) instanceof TreeGrower grower ? grower : null;
        }

        @Nullable
        private static ResourceKey<ConfiguredFeature<?, ?>> feature(@Nullable Field field, Object target) {
            return read(field, target) instanceof ResourceKey<?> key
                ? castKey(key)
                : null;
        }

        @Nullable
        private static Snapshot snapshot(TreeGrower grower) {
            Object chance = read(SECONDARY_CHANCE, grower);
            if (!(chance instanceof Float value)) return null;
            return new Snapshot(
                key(TREE, grower), key(SECONDARY_TREE, grower), key(FLOWERS, grower),
                key(SECONDARY_FLOWERS, grower), key(MEGA_TREE, grower), key(SECONDARY_MEGA_TREE, grower),
                value);
        }

        @Nullable
        @SuppressWarnings("unchecked")
        private static ResourceKey<ConfiguredFeature<?, ?>> key(@Nullable Field field, Object target) {
            Object value = read(field, target);
            if (!(value instanceof Optional<?> optional) || optional.isEmpty()) return null;
            Object raw = optional.get();
            return raw instanceof ResourceKey<?> resourceKey ? (ResourceKey<ConfiguredFeature<?, ?>>) (ResourceKey<?>) resourceKey : null;
        }

        @Nullable
        @SuppressWarnings("unchecked")
        private static ResourceKey<ConfiguredFeature<?, ?>> castKey(ResourceKey<?> key) {
            return (ResourceKey<ConfiguredFeature<?, ?>>) (ResourceKey<?>) key;
        }

        private Reflect() {}
    }

    private GrowerAccess() {}
}
