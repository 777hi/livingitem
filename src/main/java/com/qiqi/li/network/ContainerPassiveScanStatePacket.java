package com.qiqi.li.network;

import java.util.Objects;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.qiqi.li.LivingItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 活按钮的只读状态回包：主动扫描是否关闭、准心容器是否被动扫描、准心是否指向方块容器。
 */
public record ContainerPassiveScanStatePacket(int menuId, long requestId,
                                       boolean onDemand, boolean passiveScan, boolean container)
        implements CustomPacketPayload {
    public static final ResourceLocation ID = LivingItem.id("container_scan_state");
    public static final Type<ContainerPassiveScanStatePacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerPassiveScanStatePacket> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT, ContainerPassiveScanStatePacket::menuId,
            ByteBufCodecs.VAR_LONG, ContainerPassiveScanStatePacket::requestId,
            ByteBufCodecs.BOOL, ContainerPassiveScanStatePacket::onDemand,
            ByteBufCodecs.BOOL, ContainerPassiveScanStatePacket::passiveScan,
            ByteBufCodecs.BOOL, ContainerPassiveScanStatePacket::container,
            ContainerPassiveScanStatePacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static volatile Consumer<ContainerPassiveScanStatePacket> clientReceiver;

    public static void registerClientReceiver(Consumer<ContainerPassiveScanStatePacket> receiver) {
        clientReceiver = Objects.requireNonNull(receiver);
    }

    public static void handle(ContainerPassiveScanStatePacket packet, IPayloadContext context) {
        Consumer<ContainerPassiveScanStatePacket> receiver = clientReceiver;
        if (receiver != null) context.enqueueWork(() -> receiver.accept(packet));
    }
}
