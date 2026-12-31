package com.qiqi.li.living.domain.hopper;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.qiqi.li.living.container.Grid;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 活漏斗的解析槽位数据。
 *
 * <p>记录发起槽位（host）、解析出的源 / 目标槽位、容器尺寸 / 宽度与布局是否为 1×1 兜底，
 * 并提供「是否越界（跨容器）」等判定，供悬浮提示与 {@code CrossContainerTransfer} 使用。</p>
 *
 * <p>布局描述符随数据传递（{@code fallback_layout}，Codec 可选字段兼容旧存档）：
 * 客户端只有 {@code (size, width)} 无法区分「1 列 N 行」与「1×1 兜底」，几何统一经
 * {@link #grid()} 重建。</p>
 */
public record ResolvedSlotData(
    int hostSlot,
    int sourceSlot,
    int targetSlot,
    int containerSize,
    int containerWidth,
    boolean fallbackLayout
) {

    /** 旧调用方：非兜底布局。 */
    public ResolvedSlotData(int hostSlot, int sourceSlot, int targetSlot, int containerSize, int containerWidth) {
        this(hostSlot, sourceSlot, targetSlot, containerSize, containerWidth, false);
    }

    public static final ResolvedSlotData EMPTY = new ResolvedSlotData(-1, -1, -1, 0, 0, false);

    public static final Codec<ResolvedSlotData> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Codec.INT.fieldOf("host_slot").forGetter(ResolvedSlotData::hostSlot),
            Codec.INT.fieldOf("source_slot").forGetter(ResolvedSlotData::sourceSlot),
            Codec.INT.fieldOf("target_slot").forGetter(ResolvedSlotData::targetSlot),
            Codec.INT.fieldOf("container_size").forGetter(ResolvedSlotData::containerSize),
            Codec.INT.fieldOf("container_width").forGetter(ResolvedSlotData::containerWidth),
            Codec.BOOL.optionalFieldOf("fallback_layout", false).forGetter(ResolvedSlotData::fallbackLayout)
        ).apply(instance, ResolvedSlotData::new)
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ResolvedSlotData> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.INT, ResolvedSlotData::hostSlot,
        ByteBufCodecs.INT, ResolvedSlotData::sourceSlot,
        ByteBufCodecs.INT, ResolvedSlotData::targetSlot,
        ByteBufCodecs.INT, ResolvedSlotData::containerSize,
        ByteBufCodecs.INT, ResolvedSlotData::containerWidth,
        ByteBufCodecs.BOOL, ResolvedSlotData::fallbackLayout,
        ResolvedSlotData::new
    );

    /** 重建后的网格几何：兜底（或列数非法）为 1×1 单格，其余按 (size, width)。 */
    public Grid grid() {
        if (fallbackLayout || containerWidth <= 0) return Grid.singleCell(containerSize);
        return Grid.of(containerSize, containerWidth);
    }

    public boolean sourceOutOfBounds() { return sourceSlot < 0 || sourceSlot >= containerSize; }
    public boolean targetOutOfBounds() { return targetSlot < 0 || targetSlot >= containerSize; }
    public boolean isCrossContainer() { return sourceOutOfBounds() || targetOutOfBounds(); }
    public boolean isValid() { return containerSize > 0; }
}