package com.qiqi.li.living.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

import net.minecraft.resources.ResourceLocation;

/**
 * 「定向广播」去重表的跨维度合并与维度判定 —— 各定向同步器共用的收尾工具。
 *
 * <h3>为什么需要它</h3>
 * <p>这类同步器都是<b>逐维度</b>调用的（{@code for (level : server.getAllLevels())}，
 * 恒有主世界 / 地狱 / 末地三个），而去重表是<b>全服一张</b>（键是玩家 UUID）。
 * 若每个维度收尾都 {@code clear()} 再 {@code putAll(next)}，第一个维度就把
 * <b>其它维度玩家</b>的记录一起抹掉 ⇒ 他们下一 tick 查到 {@code null} ⇒ 判「有变化」
 * ⇒ <b>每 tick 重发一个包</b>。</p>
 *
 * <p>2026-10-23 在 {@code LivingToolHostSync} 实测：单条 INFO 刷了 3803 次
 * （玩家只有一个，包却每 tick 都在发）。2026-10-26 审查发现另外三个同步器
 * （{@code LivingToolPlayerSync} / {@code BeaconChestHost} / {@code BeaconPlayerHostSync}）
 * 仍在照抄旧写法，故抽到此处由四个调用点共用 —— 抄三份就会只修一份。</p>
 *
 * <h3>合并口径</h3>
 * <ul>
 *   <li>本维度本 tick 的结果（{@code next}）<b>覆盖</b>旧值；</li>
 *   <li>其它维度的记录<b>原样保留</b>（由它们各自维度的 flush 覆盖）；</li>
 *   <li>已离线 / 离服的玩家<b>淘汰</b>（否则表会随玩家进出无限累积）；</li>
 *   <li>记录随 {@link Sent} 一起存<b>发送维度</b>：客户端缓存按维度校验，
 *       {@link #needsResend} 先比维度，切维度后即使条目相同也必须重发。</li>
 * </ul>
 *
 * <p>⚠️ 抽成纯函数是为了让这条不变量能脱离服务端对象单测（{@code BroadcastDedupTest}）。
 * 改回 {@code clear()} 不会报错、也不会有别的测试红 —— 只会让每个玩家每 tick 多收一个包，
 * 属于<b>静默退化</b>，所以必须钉住。</p>
 */
public final class BroadcastDedup {

    private BroadcastDedup() {
    }

    /**
     * @param previous 上一 tick 的全服去重表（可能含<b>其它维度</b>的记录）
     * @param next     本维度本 tick 算出的记录
     * @param online   当前<b>全服</b>在线玩家 —— ⚠️ 不是本维度的：用本维度会误删其它维度玩家的记录
     */
    public static <K, V> Map<K, V> merge(Map<K, V> previous, Map<K, V> next, Set<K> online) {
        Map<K, V> merged = new HashMap<>(previous);
        merged.keySet().retainAll(online);   // 淘汰离线 / 离服玩家
        merged.putAll(next);                 // 本维度本 tick 的结果覆盖旧值
        return merged;
    }

    /**
     * 上次发给某观察者的条目 + <b>所在维度</b>。
     *
     * <p>客户端缓存按维度校验（{@code DimensionScopedCache}），切维度后旧缓存不可用 ——
     * 去重只比条目会把"同内容的新维度包"吞掉 ⇒ 必须把维度一起存下来。</p>
     */
    public record Sent<V>(ResourceLocation dimension, List<V> entries) {
        public Sent {
            entries = List.copyOf(entries);
        }
    }

    /** 内容是否与上次发给该观察者的相同（用默认 {@code List#equals}）。 */
    public static <V> boolean needsResend(Sent<V> previous, ResourceLocation dimension, List<V> entries) {
        return needsResend(previous, dimension, entries, List::equals);
    }

    /**
     * 是否需要重发：没发过 / <b>维度变了</b> / 内容变了。
     *
     * <p>维度必须在内容比较之前判：切维度后客户端按新维度查缓存，旧的同内容包对客户端
     * 等于不存在；不重发则整条通道在新维度一直为空，直到内容碰巧变化。</p>
     */
    public static <V> boolean needsResend(Sent<V> previous, ResourceLocation dimension,
                                          List<V> entries,
                                          BiPredicate<List<V>, List<V>> sameContent) {
        return previous == null
            || !previous.dimension().equals(dimension)
            || !sameContent.test(entries, previous.entries());
    }
}
