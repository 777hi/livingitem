package com.qiqi.li.network;

import static org.junit.jupiter.api.Assertions.*;

import com.qiqi.li.living.domain.sapling.SaplingRejection;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

class SaplingUnsupportedPacketTest {
    private static SaplingUnsupportedPacket roundTrip(SaplingUnsupportedPacket packet) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SaplingUnsupportedPacket.STREAM_CODEC.encode(buf, packet);
            return SaplingUnsupportedPacket.STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    @Test
    void everyRejectionRoundTripsByName() {
        for (var rejection : SaplingRejection.values()) {
            assertEquals(new SaplingUnsupportedPacket(Items.OAK_SAPLING, rejection),
                roundTrip(new SaplingUnsupportedPacket(Items.OAK_SAPLING, rejection)));
        }
    }

    @Test
    void unknownNameFallsBackInsteadOfThrowing() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeVarInt(net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(Items.OAK_SAPLING));
            buf.writeUtf("NO_SUCH_REJECTION");
            assertEquals(SaplingRejection.SAMPLE_EMPTY,
                SaplingUnsupportedPacket.STREAM_CODEC.decode(buf).rejection());
        } finally {
            buf.release();
        }
    }
}
