package com.qiqi.li.network;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 快捷键「持续扫描准心容器」请求 —— 空载荷；服务端自己用准心射线定位方块。
 *
 * <p>客户端不发坐标：位置、能力面、交互距离全部由服务端判定（不信任客户端坐标）。</p>
 */
public record ContainerPinLookPacket() implements CustomPacketPayload {
    public static final ContainerPinLookPacket INSTANCE = new ContainerPinLookPacket();
    public static final ResourceLocation ID = LivingItem.id("container_pin_look");
    public static final Type<ContainerPinLookPacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerPinLookPacket> STREAM_CODEC =
        StreamCodec.of((buf, packet) -> { }, buf -> INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ContainerPinLookPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                OnDemandBlockContainers.togglePinLookedAt(player);
            }
        });
    }
}
