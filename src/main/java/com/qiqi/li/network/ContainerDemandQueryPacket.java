package com.qiqi.li.network;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 查询当前菜单的容器固定状态，不接受客户端指定容器位置。 */
public record ContainerDemandQueryPacket(int menuId, long requestId) implements CustomPacketPayload {
    public static final ResourceLocation ID = LivingItem.id("container_demand_query");
    public static final Type<ContainerDemandQueryPacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerDemandQueryPacket> STREAM_CODEC =
        StreamCodec.of((buf, packet) -> {
            buf.writeVarInt(packet.menuId);
            buf.writeLong(packet.requestId);
        }, buf -> new ContainerDemandQueryPacket(buf.readVarInt(), buf.readLong()));

    @Override public Type<ContainerDemandQueryPacket> type() { return TYPE; }

    public static void handle(ContainerDemandQueryPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            var menu = player.containerMenu;
            if (menu == null || menu.containerId != packet.menuId
                    || !context.listener().hasChannel(ContainerDemandStatePacket.ID)) return;
            if (!ContainerRequestWindow.DEMAND_QUERY.allow(player.getUUID(), player.level().getGameTime())) return;

            if (!OnDemandBlockContainers.hasPinSession(player, packet.menuId)) {
                if (player.containerMenu == menu) {
                    context.reply(ContainerDemandStatePacket.unavailable(packet.menuId, packet.requestId));
                }
                return;
            }
            var state = OnDemandBlockContainers.queryPin(player, packet.menuId);
            if (player.containerMenu == menu) {
                ContainerDemandStatePacket.reply(context, packet.menuId, packet.requestId, state);
            }
        });
    }
}
