package com.qiqi.li.network;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 活按钮查询「主动扫描是否关闭 + 准心容器是否被动扫描」——只读，不携带坐标。
 *
 * <p>服务端用玩家视线自己射线定位（不信任客户端坐标），只回布尔值；
 * 设置仍只走 {@link ContainerPassiveScanTogglePacket}。</p>
 */
public record ContainerPassiveScanQueryPacket(int menuId, long requestId) implements CustomPacketPayload {
    public static final ResourceLocation ID = LivingItem.id("container_scan_query");
    public static final Type<ContainerPassiveScanQueryPacket> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ContainerPassiveScanQueryPacket> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT, ContainerPassiveScanQueryPacket::menuId,
            ByteBufCodecs.VAR_LONG, ContainerPassiveScanQueryPacket::requestId, ContainerPassiveScanQueryPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ContainerPassiveScanQueryPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (player.containerMenu == null || player.containerMenu.containerId != packet.menuId()) return;
            if (!context.listener().hasChannel(ContainerPassiveScanStatePacket.ID)) return;
            boolean onDemand = !GameplayConfig.scanBlockContainers();
            BlockHitResult hit = OnDemandBlockContainers.lookedAtBlock(player);
            BlockPos pos = hit != null && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
            boolean container = pos != null
                && player.serverLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, null) != null;
            boolean passiveScan = onDemand && container && OnDemandBlockContainers.isLookingAtPassiveScan(player);
            context.reply(new ContainerPassiveScanStatePacket(packet.menuId(), packet.requestId(),
                onDemand, passiveScan, container));
        });
    }
}
