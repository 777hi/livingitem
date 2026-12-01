package com.qiqi.li.living.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.qiqi.li.living.domain.sapling.GrowerAccess;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.FungusBlock;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/** 读出 {@code FungusBlock.feature}（private final）—— 绯红/诡异大菌同理。 */
@Mixin(FungusBlock.class)
public interface FungusBlockFeatureMixin extends GrowerAccess.FeatureSource {

    @Override
    @Accessor("feature")
    ResourceKey<ConfiguredFeature<?, ?>> living_item$feature();
}
