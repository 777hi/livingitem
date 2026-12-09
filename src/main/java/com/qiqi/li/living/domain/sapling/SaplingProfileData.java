package com.qiqi.li.living.domain.sapling;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/** 标准生长器读不到时，声明普通分支及允许的基底。 */
record SaplingProfileData(ResourceLocation feature, List<Either<TagKey<Block>, ResourceLocation>> bases,
                          int samplingRevision) {
    static final Codec<SaplingProfileData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ResourceLocation.CODEC.fieldOf("feature").forGetter(SaplingProfileData::feature),
        Codec.either(TagKey.hashedCodec(Registries.BLOCK), ResourceLocation.CODEC).listOf()
            .fieldOf("bases").forGetter(SaplingProfileData::bases),
        ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("sampling_revision", 0).forGetter(SaplingProfileData::samplingRevision)
    ).apply(instance, SaplingProfileData::new));

    static final DataMapType<Item, SaplingProfileData> TYPE = DataMapType.builder(
        ResourceLocation.fromNamespaceAndPath("living_item", "sapling_profiles"), Registries.ITEM, CODEC)
        .synced(CODEC, false).build();

    SaplingProfileData {
        bases = List.copyOf(bases);
    }

    @Nullable
    static SaplingProfileData get(Item seed) {
        return seed.builtInRegistryHolder().getData(TYPE);
    }

    boolean allows(BlockState base) {
        var id = BuiltInRegistries.BLOCK.getKey(base.getBlock());
        return bases.stream().anyMatch(entry -> entry.map(tag -> base.is(tag), id::equals));
    }

    Stamp stamp() {
        return new Stamp(feature, samplingRevision);
    }

    record Stamp(ResourceLocation feature, int revision) {}
}
