package com.qiqi.li.network;

import java.util.Objects;
import java.util.function.BiConsumer;

import com.qiqi.li.living.domain.sapling.SaplingRejection;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：这颗种子「种不出来」，附带理由。
 *
 * <p>反馈画在容器界面内 —— 动作栏属于 HUD，开界面时被整块挡住。
 * 客户端交给 {@code SaplingHint}：原理类记长期黑名单，临时类走短过期提示。
 * 理由按物品合并、不区分巨树模式：客户端不知道某颗种子有没有巨树分支。</p>
 *
 * <p>理由用枚举名编解码，不用 ordinal —— 增删或重排理由不会让两端错位。
 * ⚠️ 这是线格式变更（ordinal → UTF 名）：客户端与服务端必须同步升级，混版会解析错乱。</p>
 */
public record SaplingUnsupportedPacket(Item seed, SaplingRejection rejection) implements CustomPacketPayload {

    public static final ResourceLocation ID =
        ResourceLocation.fromNamespaceAndPath("living_item", "sapling_unsupported");
    public static final CustomPacketPayload.Type<SaplingUnsupportedPacket> TYPE = new CustomPacketPayload.Type<>(ID);

    public static final StreamCodec<FriendlyByteBuf, SaplingUnsupportedPacket> STREAM_CODEC = StreamCodec.of(
        SaplingUnsupportedPacket::encode, SaplingUnsupportedPacket::decode);

    private static void encode(FriendlyByteBuf buf, SaplingUnsupportedPacket packet) {
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(packet.seed()));
        buf.writeUtf(packet.rejection().name());
    }

    private static SaplingUnsupportedPacket decode(FriendlyByteBuf buf) {
        Item item = BuiltInRegistries.ITEM.byId(buf.readVarInt());
        SaplingRejection rejection = SaplingRejection.byName(buf.readUtf());
        return new SaplingUnsupportedPacket(
            item == null ? net.minecraft.world.item.Items.AIR : item,
            rejection == null ? SaplingRejection.SAMPLE_EMPTY : rejection);
    }

    @Override
    public Type<SaplingUnsupportedPacket> type() {
        return TYPE;
    }

    /** 客户端接收器（构造期注入，避免公共包直接引用客户端类）。 */
    private static volatile BiConsumer<Item, SaplingRejection> clientReceiver;

    public static void registerClientReceiver(BiConsumer<Item, SaplingRejection> receiver) {
        clientReceiver = Objects.requireNonNull(receiver);
    }

    public static void handle(SaplingUnsupportedPacket packet, IPayloadContext context) {
        BiConsumer<Item, SaplingRejection> receiver = clientReceiver;
        if (receiver == null) return;
        context.enqueueWork(() -> receiver.accept(packet.seed(), packet.rejection()));
    }
}
