package com.qiqi.li.network;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import com.qiqi.li.LivingItem;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 活物品槽位方向配置网络包（用于 SLOTS 模式，如活熔炉的 input/fuel/output）。
 *
 * 功能：
 * 将客户端一次完成的槽位方向修改请求发送到服务端，
 * 由服务端更新活物品的 NBT 数据并同步回客户端。
 *
 * 数据格式：
 * - functionId：功能 ID（如 "living_furnace"）
 * - entries：本次完成的各槽位方向（槽位名称 + 方向偏移）
 *
 * 多槽位一次成包：完成多键输入后所有槽位共用一次借入 / 一次回包，避免逐槽覆盖同一虚拟光标。
 *
 * 创造背包里光标物品只存在于客户端：该界面下额外携带 {@code carriedTag + menuId + requestId}，
 * 服务端临时借入后回发 {@link CarriedUpdatePacket} 结束客户端单请求等待。
 *
 * 通信流程：
 *   客户端 LivingItemInputHandler → PacketDistributor.sendToServer()
 * → 服务端 ServerPacketHandler.handleSlotDirection()
 * → 更新光标物品 NBT → 同步到客户端
 */
public record SlotDirectionPacket(
    String functionId,
    List<Entry> entries,
    @Nullable CompoundTag carriedTag,
    int menuId,
    long requestId
) implements CustomPacketPayload {

    /** 单个槽位的方向修改。 */
    public record Entry(String slotName, int directionX, int directionY) {}

    public SlotDirectionPacket(String functionId, String slotName, int directionX, int directionY) {
        this(functionId, List.of(new Entry(slotName, directionX, directionY)), null, 0, 0);
    }

    public SlotDirectionPacket(String functionId, List<Entry> entries) {
        this(functionId, entries, null, 0, 0);
    }

    public static final Type<SlotDirectionPacket> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(LivingItem.MOD_ID, "slot_direction"));

    public static final StreamCodec<FriendlyByteBuf, SlotDirectionPacket> STREAM_CODEC = StreamCodec.of(
        SlotDirectionPacket::encode,
        SlotDirectionPacket::decode
    );

    private static void encode(FriendlyByteBuf buf, SlotDirectionPacket pkt) {
        buf.writeUtf(pkt.functionId());
        buf.writeVarInt(pkt.entries().size());
        for (Entry entry : pkt.entries()) {
            buf.writeUtf(entry.slotName());
            buf.writeInt(entry.directionX());
            buf.writeInt(entry.directionY());
        }
        buf.writeBoolean(pkt.carriedTag() != null);
        if (pkt.carriedTag() != null) buf.writeNbt(pkt.carriedTag());
        buf.writeVarInt(pkt.menuId());
        buf.writeLong(pkt.requestId());
    }

    private static SlotDirectionPacket decode(FriendlyByteBuf buf) {
        String functionId = buf.readUtf();
        int count = buf.readVarInt();
        java.util.List<Entry> entries = new java.util.ArrayList<>(Math.max(0, Math.min(count, 8)));
        for (int i = 0; i < count; i++) {
            entries.add(new Entry(buf.readUtf(), buf.readInt(), buf.readInt()));
        }
        CompoundTag carried = buf.readBoolean() ? buf.readNbt() : null;
        return new SlotDirectionPacket(functionId, List.copyOf(entries), carried, buf.readVarInt(), buf.readLong());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SlotDirectionPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                ServerPacketHandler.handleSlotDirection(serverPlayer, payload, context::reply);
            }
        });
    }
}
