package com.qiqi.li.network;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 凭当前菜单的服务端令牌设置固定标记，不发送相对的切换动作。 */
public record ContainerDemandPinPacket(int menuId, long requestId, UUID token, boolean pinned)
        implements CustomPacketPayload {
    public static final ResourceLocation ID = LivingItem.id("container_demand_pin");
    public static final Type<ContainerDemandPinPacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerDemandPinPacket> STREAM_CODEC =
        StreamCodec.of((buf, packet) -> {
            buf.writeVarInt(packet.menuId);
            buf.writeLong(packet.requestId);
            buf.writeUUID(packet.token);
            buf.writeBoolean(packet.pinned);
        }, buf -> new ContainerDemandPinPacket(buf.readVarInt(), buf.readLong(), buf.readUUID(), buf.readBoolean()));

    @Override public Type<ContainerDemandPinPacket> type() { return TYPE; }

    public static void handle(ContainerDemandPinPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            var menu = player.containerMenu;
            if (menu == null || menu.containerId != packet.menuId
                    || !context.listener().hasChannel(ContainerDemandStatePacket.ID)) return;
            if (!ContainerRequestWindow.DEMAND_PIN.allow(player.getUUID(), player.level().getGameTime())) return;

            var state = OnDemandBlockContainers.setPin(player, packet.menuId, packet.token, packet.pinned);
            if (player.containerMenu == menu) {
                ContainerDemandStatePacket.reply(context, packet.menuId, packet.requestId, state);
            }
        });
    }
}
