package com.qiqi.li.living.domain.tools;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 主动模式挖掘进度「过期」判据（{@link LivingToolReplay#isStaleProgress}）。
 *
 * <p>进度存 {@code startTick} 重算（原版重算式），跨未 tick 期间（玩家离线 / 区块卸载 /
 * 容器未被扫描）世界 {@code gameTime} 照走，回来第一拍 {@code elapsed} 虚高会直接满进度破坏；
 * 判据＝正常推进时 elapsed 至多 {@code digTicks - 1}，大于 {@code digTicks} 说明中间缺 tick
 * （{@code == digTicks} 留给该拍直接结算，避免 float 舍入下 {@code perTick * digTicks < 1} 被误判重置）。</p>
 */
class LivingToolReplayProgressTest {

    @Test
    @DisplayName("正常进度（0 ~ digTicks 内，含完成拍与边界一拍）⇒ 不算过期")
    void elapsedWithinDigTicks_isNotStale() {
        assertFalse(LivingToolReplay.isStaleProgress(0L, 10));
        assertFalse(LivingToolReplay.isStaleProgress(9L, 10),
            "elapsed = digTicks-1 是正常完成那一拍，不能当过期重置");
        assertFalse(LivingToolReplay.isStaleProgress(10L, 10),
            "边界拍直接结算（total 必 >= 1），不能判过期造成浮点舍入死循环");
    }

    @Test
    @DisplayName("缺 tick（elapsed > digTicks / 负值）⇒ 判过期重置")
    void missedTicks_isStale() {
        assertTrue(LivingToolReplay.isStaleProgress(11L, 10),
            "已超过 digTicks 一整拍以上说明中间缺了 tick");
        assertTrue(LivingToolReplay.isStaleProgress(72_000L, 10),
            "离线两小时回来 elapsed 巨大 ⇒ 不能瞬间破坏");
        assertTrue(LivingToolReplay.isStaleProgress(-1L, 10),
            "世界时间倒退按过期处理");
    }
}
