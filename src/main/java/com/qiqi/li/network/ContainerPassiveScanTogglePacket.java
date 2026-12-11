package com.qiqi.li.network;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 快捷键「被动扫描准心容器」请求 —— 空载荷；服务端自己用准心射线定位方块。
 *
 * <p>客户端不发坐标：位置、能力面、交互距离全部由服务端判定（不信任客户端坐标）。</p>
 */
public record ContainerPassiveScanTogglePacket() implements CustomPacketPayload {
    public static final ContainerPassiveScanTogglePacket INSTANCE = new ContainerPassiveScanTogglePacket();
    public static final ResourceLocation ID = LivingItem.id("container_pin_look");
    public static final Type<ContainerPassiveScanTogglePacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerPassiveScanTogglePacket> STREAM_CODEC =
        StreamCodec.of((buf, packet) -> { }, buf -> INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ContainerPassiveScanTogglePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            // 主动扫描全覆盖时单独被动扫描不生效：早退，不写登记与附件。
            if (GameplayConfig.scanBlockContainers()) {
                player.displayClientMessage(Component.translatable(
                    "message.livingitem.passive_scan.global_scan_on"), true);
                return;
            }
            OnDemandBlockContainers.togglePassiveScanLookedAt(player);
        });
    }
}
