package com.qiqi.li.network;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.container.OnDemandBlockContainers.PinState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/** 服务端确认的持久固定标记，不表示容器此刻是否运行。 */
public record ContainerDemandStatePacket(int menuId, long requestId, UUID token, boolean pinned, boolean canPin)
        implements CustomPacketPayload {
    public static final ResourceLocation ID = LivingItem.id("container_demand_state");
    public static final Type<ContainerDemandStatePacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerDemandStatePacket> STREAM_CODEC =
        StreamCodec.of((buf, packet) -> {
            buf.writeVarInt(packet.menuId);
            buf.writeLong(packet.requestId);
            buf.writeUUID(packet.token);
            buf.writeBoolean(packet.pinned);
            buf.writeBoolean(packet.canPin);
        }, buf -> new ContainerDemandStatePacket(buf.readVarInt(), buf.readLong(), buf.readUUID(),
            buf.readBoolean(), buf.readBoolean()));

    private static final UUID UNAVAILABLE_TOKEN = new UUID(0L, 0L);

    @Override public Type<ContainerDemandStatePacket> type() { return TYPE; }

    static ContainerDemandStatePacket unavailable(int menuId, long requestId) {
        return new ContainerDemandStatePacket(menuId, requestId, UNAVAILABLE_TOKEN, false, false);
    }

    /** 无固定会话的终态；有真实令牌的只读状态仍可刷新。 */
    public boolean isUnavailable() {
        return UNAVAILABLE_TOKEN.equals(token) && !pinned && !canPin;
    }

    static void reply(IPayloadContext context, int menuId, long requestId, @Nullable PinState state) {
        if (state != null) {
            context.reply(new ContainerDemandStatePacket(menuId, requestId, state.token(), state.pinned(), state.canPin()));
        }
    }

    private static volatile Consumer<ContainerDemandStatePacket> clientReceiver;

    public static void registerClientReceiver(Consumer<ContainerDemandStatePacket> receiver) {
        clientReceiver = Objects.requireNonNull(receiver);
    }

    public static void handle(ContainerDemandStatePacket packet, IPayloadContext context) {
        Consumer<ContainerDemandStatePacket> receiver = clientReceiver;
        if (receiver != null) context.enqueueWork(() -> receiver.accept(packet));
    }
}
