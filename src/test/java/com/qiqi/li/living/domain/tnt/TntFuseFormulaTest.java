package com.qiqi.li.living.domain.tnt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.domain.tnt.ExplosionParams.Mode;

/**
 * 引信公式与当量→模式判定（`TNT tech §2`「引信公式」与「必须守住的语义」的守卫）。
 *
 * <p>钉三件事：① {@code N=1} 严格等于原版 80 tick；② 单调递增且与 √N 同阶；
 * ③ 极端当量钳位到 {@code Integer.MAX_VALUE} 而不溢出成负。</p>
 */
class TntFuseFormulaTest {

    @Test
    @DisplayName("N=1 ⇒ 严格 80 tick（原版对齐）")
    void singleTntEqualsVanillaFuse() {
        assertEquals(80, ExplosionComponent.fuseTicksFor(1),
            "1 颗必须严格等于原版 PrimedTnt.DEFAULT_FUSE_TIME");
    }

    @Test
    @DisplayName("常态落点：64 / 1728 / 3456（向下取整，引信不会比理论值更长）")
    void normalRangeMatchesDocumentedTable() {
        assertEquals(220, ExplosionComponent.fuseTicksFor(64), "64 颗 → 220 tick (11s)");
        assertEquals(891, ExplosionComponent.fuseTicksFor(1728), "满箱 1728 颗 → 891 tick");
        // √3456 = 58.7877 ⇒ 80 + 20×57.7877 = 1235.75 ⇒ 取整 1235（不是 1236）
        assertEquals(1235, ExplosionComponent.fuseTicksFor(3456), "大箱 3456 颗 → 1235 tick (61.75s)");
    }

    @Test
    @DisplayName("单调递增：当量涨 ⇒ 引信不缩短")
    void fuseIsMonotonic() {
        long previous = -1;
        for (long n = 1; n <= 4096; n *= 2) {
            int fuse = ExplosionComponent.fuseTicksFor(n);
            assertTrue(fuse >= previous, "当量 " + n + " 的引信不得短于前一档");
            previous = fuse;
        }
    }

    @Test
    @DisplayName("次线性：当量翻 4 倍，引信增量只为 2 倍（不是线性放大）")
    void fuseGrowsSlowerThanLinearly() {
        int at100 = ExplosionComponent.fuseTicksFor(100);
        int at400 = ExplosionComponent.fuseTicksFor(400);
        int delta100 = at100 - 80;
        int delta400 = at400 - 80;
        // √400 / √100 = 2 ⇒ 增量应约为 2 倍，明显小于 4 倍（线性会翻 4 倍）
        assertTrue(delta400 < delta100 * 3,
            "√N 增长应为次线性：delta400=" + delta400 + " vs delta100=" + delta100);
    }

    @Test
    @DisplayName("极端当量钳位到 int 上限，绝不溢出为负")
    void extremeAmountClampsToIntMax() {
        assertEquals(Integer.MAX_VALUE, ExplosionComponent.fuseTicksFor(Long.MAX_VALUE),
            "极限当量必须钳位，溢出成负数会让 isExploded() 立刻为真（秒炸）");
    }

    @Test
    @DisplayName("当量→模式边界：64 / 65 / 3456 / 3457")
    void modeBoundaries() {
        assertEquals(Mode.NORMAL, ExplosionComponent.modeFor(64));
        assertEquals(Mode.HIGH_YIELD, ExplosionComponent.modeFor(65));
        assertEquals(Mode.HIGH_YIELD, ExplosionComponent.modeFor(3456));
        assertEquals(Mode.SUPER, ExplosionComponent.modeFor(3457));
    }

    @Test
    @DisplayName("模式分界读取配置：同时移动 normal_max 与 high_yield_max")
    void modeBoundariesFollowConfigThresholds() {
        setTntConfig("tntNormalMax", 10L);
        setTntConfig("tntHighYieldMax", 100L);
        try {
            assertEquals(Mode.NORMAL, ExplosionComponent.modeFor(10));
            assertEquals(Mode.HIGH_YIELD, ExplosionComponent.modeFor(11));
            assertEquals(Mode.HIGH_YIELD, ExplosionComponent.modeFor(100));
            assertEquals(Mode.SUPER, ExplosionComponent.modeFor(101));
        } finally {
            restoreDefaultTntConfig();
        }
    }

    @Test
    @DisplayName("最大爆炸当量上限：严格大于才超限，0 = 不限")
    void explosionLimitBoundary() {
        try {
            assertFalse(ExplosionComponent.exceedsExplosionLimit(Long.MAX_VALUE), "默认 0 表示不限");
            setTntConfig("tntMaxExplosion", 100L);
            assertFalse(ExplosionComponent.exceedsExplosionLimit(100), "等于上限允许爆炸");
            assertTrue(ExplosionComponent.exceedsExplosionLimit(101), "严格大于上限才取消爆炸");
            setTntConfig("tntMaxExplosion", 0L);
            assertFalse(ExplosionComponent.exceedsExplosionLimit(101), "0 = 不限制");
        } finally {
            restoreDefaultTntConfig();
        }
    }

    private static void setTntConfig(String fieldName, long value) {
        try {
            Field field = GameplayConfig.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            field.setLong(null, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("无法设置 GameplayConfig." + fieldName, e);
        }
    }

    private static void restoreDefaultTntConfig() {
        setTntConfig("tntNormalMax", GameplayConfig.DEFAULT_TNT_NORMAL_MAX);
        setTntConfig("tntHighYieldMax", GameplayConfig.DEFAULT_TNT_HIGH_YIELD_MAX);
        setTntConfig("tntMaxExplosion", GameplayConfig.DEFAULT_TNT_MAX_EXPLOSION);
    }

    @Test
    @DisplayName("爆炸半径 = baseRadius×√N，直径 = 2×半径（tooltip 与 ignite 同一函数）")
    void radiusMatchesBlastFormula() {
        assertEquals(4.0, ExplosionComponent.radiusFor(1, ExplosionComponent.DEFAULT_BASE_RADIUS), 1e-9,
            "1 颗 ⇒ 半径恒为 baseRadius");
        assertEquals(8.0, ExplosionComponent.radiusFor(4, ExplosionComponent.DEFAULT_BASE_RADIUS), 1e-9,
            "4 颗 ⇒ 4×2");
        assertEquals(235.15, ExplosionComponent.radiusFor(3456, ExplosionComponent.DEFAULT_BASE_RADIUS), 0.01,
            "3456 颗 ⇒ 4×√3456 ≈ 235.15 格（直径约 470 格）");
        assertEquals(0.0, ExplosionComponent.radiusFor(0, ExplosionComponent.DEFAULT_BASE_RADIUS),
            "零当量不产生半径，不返回非法值");
    }
}
