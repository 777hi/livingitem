package com.qiqi.li.living.domain.tnt;

import com.qiqi.li.living.runtime.RuntimeSegmentType;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 活 TNT 的当量与模式运行时数据片段（档 2）。
 *
 * <p>tooltip 显示「当前当量 / 模式 / 爆炸直径 / 预计引信 / 超限警告」用：这些是<b>容器级聚合量</b>
 * （{@code countLivingTnt} 扫全容器），客户端无法自己算，必须由服务端下发。</p>
 *
 * <p>⚠️ <b>不含剩余引信</b>：已点燃时 {@code fuseTimer} 就在物品自己的
 * {@code LIVING_TNT_DATA} 组件里，组件天然随物品同步 ⇒ 再下发一遍是重复。</p>
 *
 * <p>⚠️ {@link #id()} 进网络包，<b>发布后不可改名</b>。</p>
 */
public final class TntSegment implements RuntimeSegmentType<TntSegment.TntRuntime> {

    public static final TntSegment INSTANCE = new TntSegment();

    private TntSegment() {}

    @Override
    public String id() {
        return "tnt";
    }

    @Override
    public StreamCodec<? super RegistryFriendlyByteBuf, TntSegment.TntRuntime> codec() {
        return TntRuntime.STREAM_CODEC;
    }

    /**
     * 活 TNT 运行时：容器当量、按当量推出的破坏模式、未点燃时的预计引信、爆炸半径与超限标记。
     *
     * @param totalTnt  容器内活 TNT 总堆叠数
     * @param mode      按 {@link ExplosionComponent#modeFor(long)} 推出的破坏模式序数
     * @param expectedFuse 若现在点火将得到的引信（tick）；已点燃时该值不展示
     * @param radius    按 {@link ExplosionComponent#radiusFor} 推出的爆炸半径（格）；
     *                  tooltip 显示直径 = 2 × radius
     * @param overLimit 是否超过最大爆炸当量上限（按 {@link ExplosionComponent#exceedsExplosionLimit(long)} 判定）；
     *                  超过时引信走完也不会爆炸，客户端只按此标记显示警告，不自行读配置
     */
    public record TntRuntime(long totalTnt, int mode, int expectedFuse, double radius, boolean overLimit) {

        public static final StreamCodec<RegistryFriendlyByteBuf, TntRuntime> STREAM_CODEC =
            StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, TntRuntime::totalTnt,
                ByteBufCodecs.VAR_INT, TntRuntime::mode,
                ByteBufCodecs.VAR_INT, TntRuntime::expectedFuse,
                ByteBufCodecs.DOUBLE, TntRuntime::radius,
                ByteBufCodecs.BOOL, TntRuntime::overLimit,
                TntRuntime::new
            );
    }
}
