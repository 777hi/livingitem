package com.qiqi.li.living.domain.sapling;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 单株种植和待发余额；堆叠数只在交付时参与计算。 */
public record SaplingPlant(Item seed, Optional<Portion> payment, boolean mega, Phase phase,
                           List<Portion> pending, boolean reserved) {
    public enum Phase implements StringRepresentable {
        PLANTED("planted"), SEEDLING("seedling"), MATURE("mature"), HARVEST("harvest"), REFUND("refund");

        private final String name;

        Phase(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public record Portion(ItemStack prototype, int count) {
        static final Codec<Portion> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.CODEC.fieldOf("item").forGetter(Portion::prototype),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(Portion::count)
        ).apply(i, Portion::new));

        public Portion {
            if (prototype.isEmpty() || count <= 0) throw new IllegalArgumentException("empty sapling portion");
            prototype = prototype.copyWithCount(1);
        }

        @Override
        public ItemStack prototype() {
            return prototype.copy();
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Portion other && count == other.count
                && ItemStack.isSameItemSameComponents(prototype, other.prototype);
        }

        @Override
        public int hashCode() {
            return 31 * ItemStack.hashItemAndComponents(prototype) + count;
        }
    }

    public static final Codec<SaplingPlant> CODEC = RecordCodecBuilder.create(i -> i.group(
        BuiltInRegistries.ITEM.byNameCodec().fieldOf("seed").forGetter(SaplingPlant::seed),
        Portion.CODEC.optionalFieldOf("payment").forGetter(SaplingPlant::payment),
        Codec.BOOL.fieldOf("mega").forGetter(SaplingPlant::mega),
        StringRepresentable.fromEnum(Phase::values).fieldOf("phase").forGetter(SaplingPlant::phase),
        Portion.CODEC.listOf().optionalFieldOf("pending", List.of()).forGetter(SaplingPlant::pending),
        Codec.BOOL.optionalFieldOf("reserved", false).forGetter(SaplingPlant::reserved)
    ).apply(i, SaplingPlant::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SaplingPlant> STREAM_CODEC =
        ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public SaplingPlant {
        pending = List.copyOf(pending);
    }

    static SaplingPlant planted(ItemStack seed, boolean paid, boolean mega) {
        return new SaplingPlant(seed.getItem(), paid ? Optional.of(new Portion(seed, 1)) : Optional.empty(),
            mega, Phase.PLANTED, List.of(), false);
    }

    boolean growing() {
        return !reserved && (phase == Phase.PLANTED || phase == Phase.SEEDLING);
    }

    SaplingPlant advance() {
        return growing() ? with(phase == Phase.PLANTED ? Phase.SEEDLING : Phase.MATURE, List.of(), false) : this;
    }

    SaplingPlant freeze(List<Portion> drops) {
        return phase == Phase.MATURE && !reserved
            ? with(drops.isEmpty() ? Phase.PLANTED : Phase.HARVEST, drops, false) : this;
    }

    SaplingPlant refund() {
        return phase == Phase.MATURE && !reserved ? with(Phase.REFUND, payment.stream().toList(), false) : this;
    }

    SaplingPlant reserve(int index, int perPlant) {
        if (reserved || (phase != Phase.REFUND && phase != Phase.HARVEST)) throw new IllegalStateException();
        List<Portion> next = new ArrayList<>(pending);
        Portion portion = next.remove(index);
        if (perPlant <= 0 || perPlant > portion.count()) throw new IllegalArgumentException();
        if (portion.count() > perPlant) next.add(new Portion(portion.prototype(), portion.count() - perPlant));
        return with(phase, next, true);
    }

    SaplingPlant confirm() {
        return phase == Phase.HARVEST && pending.isEmpty()
            ? with(Phase.PLANTED, List.of(), false) : with(phase, pending, false);
    }

    List<Portion> cancellation() {
        if (reserved || phase == Phase.REFUND) return pending;
        List<Portion> result = new ArrayList<>(pending);
        payment.ifPresent(result::add);
        return List.copyOf(result);
    }

    private SaplingPlant with(Phase next, List<Portion> drops, boolean stopping) {
        return new SaplingPlant(seed, payment, mega, next, drops, stopping);
    }
}
