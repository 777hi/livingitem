package com.qiqi.li.living.mixin;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.qiqi.li.living.domain.sapling.GrowerAccess;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/**
 * 读出 {@link TreeGrower} 的七个私有字段 —— 那就是「这颗种子长成什么」的完整声明。
 *
 * <p>原版的 {@code TreeGrower} 把结构全放在字段里：普通树 {@code tree/secondaryTree}、
 * 花变体 {@code flowers/secondaryFlowers}、巨树 {@code megaTree/secondaryMegaTree}、
 * 副分支概率 {@code secondaryChance}。没有这几个字段的读取权，就只能像以前那样手抄一张表
 * —— 抄错和抄漏都是静默的（2026-12-01 那轮 `Soil` 偏差就是这么来的）。</p>
 */
@Mixin(TreeGrower.class)
public interface TreeGrowerFieldsMixin extends GrowerAccess.Fields {

    @Override
    @Accessor("tree")
    Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$tree();

    @Override
    @Accessor("secondaryTree")
    Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$secondaryTree();

    @Override
    @Accessor("flowers")
    Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$flowers();

    @Override
    @Accessor("secondaryFlowers")
    Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$secondaryFlowers();

    @Override
    @Accessor("megaTree")
    Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$megaTree();

    @Override
    @Accessor("secondaryMegaTree")
    Optional<ResourceKey<ConfiguredFeature<?, ?>>> living_item$secondaryMegaTree();

    @Override
    @Accessor("secondaryChance")
    float living_item$secondaryChance();
}
