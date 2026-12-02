package com.qiqi.li.living.domain.sapling;

import com.qiqi.li.living.api.LivingMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SaplingComponents {
    public static final DeferredRegister<DataComponentType<?>> REG =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, LivingMod.ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SaplingPlant>> PLANT =
        REG.register("sapling_plant", () -> DataComponentType.<SaplingPlant>builder()
            .persistent(SaplingPlant.CODEC).networkSynchronized(SaplingPlant.STREAM_CODEC).build());

    private SaplingComponents() {}
}
