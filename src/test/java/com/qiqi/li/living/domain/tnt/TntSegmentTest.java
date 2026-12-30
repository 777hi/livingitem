package com.qiqi.li.living.domain.tnt;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 活 TNT 运行时片段的网络契约守卫。
 *
 * <p>钉住 {@code id} 不可变与含 {@code overLimit} 在内的字段编解码往返；
 * 该字段决定客户端是否画「超过上限不会爆炸」红字。</p>
 */
class TntSegmentTest {

    @Test
    @DisplayName("TntRuntime 编解码往返：overLimit 布尔值与各数值字段原样保留")
    void runtimeRoundTripsWithOverLimitFlag() {
        for (boolean overLimit : new boolean[]{false, true}) {
            TntSegment.TntRuntime state = new TntSegment.TntRuntime(
                3457L, 2, 1219, 235.151, overLimit);
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                TntSegment.INSTANCE.codec().encode(buf, state);
                assertEquals(state, TntSegment.INSTANCE.codec().decode(buf));
                assertEquals(0, buf.readableBytes(), "编解码后不应有未消费字节");
            } finally {
                buf.release();
            }
        }
    }

    @Test
    @DisplayName("片段 id 发布后不可改名（进网络包）")
    void typeIdIsStable() {
        assertEquals("tnt", TntSegment.INSTANCE.id());
    }
}
