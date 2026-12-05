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
 * <p><b>为什么要有这个包</b>：拒绝发生在服务端（试种闸门），而反馈必须画在**容器界面里** ——
 * 动作栏（{@code displayClientMessage(..., true)}）属于 HUD，开着界面时整块被挡住，玩家看不到；
 * 而且原先只在首次判定时发一条，等于没有反馈。客户端收到后交给
 * {@code SaplingHint}：原理类记长期黑名单，临时类走短过期提示，光标拿着它悬停活基底时显示对应红字。</p>
 *
 * <p><b>为什么带上理由</b>：结构树是「原理上不支持」、代理缺口是「暂时不支持」、
 * 缺配置是「数据包问题」—— 玩家能做的事完全不同，混成一句只会让人觉得功能坏了。</p>
 *
 * <p><b>为什么只发物品、不分巨树模式</b>：提示只回答「这颗种子能不能虚拟种植」；分开记会让
 * 1 株和 4 株各判一次，而客户端并不知道这颗种子有没有巨树分支。同一颗种子的失败通常来自
 * 同一处缺口，合并成一条结论既简单也不会漏报。</p>
 */
public record SaplingUnsupportedPacket(Item seed, SaplingRejection rejection) implements CustomPacketPayload {

    public static final ResourceLocation ID =
        ResourceLocation.fromNamespaceAndPath("living_item", "sapling_unsupported");
    public static final CustomPacketPayload.Type<SaplingUnsupportedPacket> TYPE = new CustomPacketPayload.Type<>(ID);

    public static final StreamCodec<FriendlyByteBuf, SaplingUnsupportedPacket> STREAM_CODEC = StreamCodec.of(
        SaplingUnsupportedPacket::encode, SaplingUnsupportedPacket::decode);

    private static void encode(FriendlyByteBuf buf, SaplingUnsupportedPacket packet) {
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(packet.seed()));
        buf.writeByte(packet.rejection().ordinal());
    }

    private static SaplingUnsupportedPacket decode(FriendlyByteBuf buf) {
        Item item = BuiltInRegistries.ITEM.byId(buf.readVarInt());
        SaplingRejection rejection = SaplingRejection.byOrdinal(buf.readByte() & 0xFF);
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
