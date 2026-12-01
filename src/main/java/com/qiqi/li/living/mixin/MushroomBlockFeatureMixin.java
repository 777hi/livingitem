package com.qiqi.li.living.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.qiqi.li.living.domain.sapling.GrowerAccess;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/** 读出 {@code MushroomBlock.feature}（private final）—— 红/棕大蘑菇的配置在方块里，不在物品上。 */
@Mixin(MushroomBlock.class)
public interface MushroomBlockFeatureMixin extends GrowerAccess.FeatureSource {

    @Override
    @Accessor("feature")
    ResourceKey<ConfiguredFeature<?, ?>> living_item$feature();
}
