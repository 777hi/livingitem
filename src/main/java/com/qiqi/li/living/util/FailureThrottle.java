package com.qiqi.li.living.util;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

import com.qiqi.li.logging.ModLog;

/**
 * 服务端高频日志的限频报告器（tick 异常 + 条件型告警）。
 *
 * <p>首次完整；同 key 在窗口内只计数；每窗口输出一次汇总；key 数有上限
 * （LRU 淘汰，防止限频器自己泄漏）。<b>仅服务端线程调用，不做同步。</b></p>
 *
 * <p>异常与告警各用一张 key 表（容量上限各自独立）：告警 key 再多也不能把异常 key 挤掉
 * —— 异常首条带完整栈，被挤掉等于丢排查线索。各表分别用 {@code report} / {@code warn}
 * 上报；{@code key} 为 null / 空时归入 {@code unknown}。</p>
 *
 * <p>隔离层只接 {@link RuntimeException}；{@link Error}（OOM / 栈溢出）必须照常抛出。</p>
 */
public final class FailureThrottle {

    private static final long DEFAULT_LOG_WINDOW_MS = 60_000;
    private static final long DEFAULT_SUMMARY_WINDOW_MS = 300_000;
    private static final int DEFAULT_MAX_KEYS = 256;

    private static final Map<String, Failure> FAILURES = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<String, Failure> WARNINGS = new LinkedHashMap<>(16, 0.75f, true);
    private static long logWindowMs = DEFAULT_LOG_WINDOW_MS;
    private static long summaryWindowMs = DEFAULT_SUMMARY_WINDOW_MS;
    private static int maxKeys = DEFAULT_MAX_KEYS;
    private static LongSupplier clock = System::currentTimeMillis;
    private static long lastSummaryAt = -1;

    static {
        // 与 clear() 同文件登记（StaticCacheRegistry 类注释的「登记位置」约定）。
        // 不清的代价不是内存而是**漏报**：旧存档里某个 BE 的失败 key 会在新存档继续占着
        // 「60s 内只计数」的窗口 ⇒ 新存档首条完整栈被抑制，排查时看不到根因。
        StaticCacheRegistry.onServerStop(s -> clear());
    }

    private FailureThrottle() {}

    /** 停服 / 切存档时丢掉全部失败 / 告警 key 与汇总节拍。 */
    private static void clear() {
        FAILURES.clear();
        WARNINGS.clear();
        lastSummaryAt = -1;
    }

    /** 记录一次被隔离的异常。{@code key} 为 null / 空时归入 {@code unknown}。 */
    public static void report(String key, RuntimeException failure) {
        long now = clock.getAsLong();
        String k = normalize(key);

        Failure f = FAILURES.get(k);
        if (f == null) {
            f = putNew(FAILURES, k, now);
            f.logged++;
            ModLog.CONTAINER.error(
                "LivingItem tick failure isolated at {}（同 key {}ms 内只计数）", k, logWindowMs, failure);
        } else if (now - f.lastLoggedAt >= logWindowMs) {
            int suppressed = f.suppressed;
            f.suppressed = 0;
            f.logged++;
            f.lastLoggedAt = now;
            f.lastSeenAt = now;
            ModLog.CONTAINER.error(
                "LivingItem tick failure isolated at {}（上次报告后抑制 {} 次）", k, suppressed, failure);
        } else {
            f.suppressed++;
            f.lastSeenAt = now;
        }

        summarizeIfDue(now);
    }

    /**
     * 记录一条高频条件型告警（WARN 级）：不会丢首条，窗口内同 key 只计数，
     * 窗口外再报时附带期间的抑制次数（复用异常限频的窗口 / LRU / 汇总语义）。
     *
     * @param key    限频键（应带来源前缀与容器 / 槽位定位键，如 {@code "warn.move:<cacheKey>:<slot>"}）
     * @param format SLF4J 占位符模板
     * @param args   占位符参数
     */
    public static void warn(String key, String format, Object... args) {
        long now = clock.getAsLong();
        String k = normalize(key);

        Failure f = WARNINGS.get(k);
        if (f == null) {
            f = putNew(WARNINGS, k, now);
            f.logged++;
            ModLog.CONTAINER.warn(format, args);
        } else if (now - f.lastLoggedAt >= logWindowMs) {
            int suppressed = f.suppressed;
            f.suppressed = 0;
            f.logged++;
            f.lastLoggedAt = now;
            f.lastSeenAt = now;
            ModLog.CONTAINER.warn("{}（上次报告后同 key 抑制 {} 次）", formatMessage(format, args), suppressed);
        } else {
            f.suppressed++;
            f.lastSeenAt = now;
        }

        summarizeIfDue(now);
    }

    private static Failure putNew(Map<String, Failure> table, String k, long now) {
        if (table.size() >= maxKeys) {
            Iterator<String> it = table.keySet().iterator();
            it.next();
            it.remove();
        }
        Failure f = new Failure(now);
        table.put(k, f);
        return f;
    }

    private static String formatMessage(String format, Object... args) {
        if (args == null || args.length == 0) return format;
        return org.slf4j.helpers.MessageFormatter.arrayFormat(format, args).getMessage();
    }

    private static void summarizeIfDue(long now) {
        if (lastSummaryAt < 0) {
            lastSummaryAt = now;
        }
        if (now - lastSummaryAt >= summaryWindowMs) {
            summarize();
            lastSummaryAt = now;
        }
    }

    private static void summarize() {
        int activeFailures = 0;
        int activeWarnings = 0;
        int suppressedFailures = 0;
        int suppressedWarnings = 0;
        for (Failure f : FAILURES.values()) {
            if (f.lastSeenAt >= lastSummaryAt) {
                activeFailures++;
                suppressedFailures += f.suppressed;
                f.suppressed = 0;
            }
        }
        for (Failure f : WARNINGS.values()) {
            if (f.lastSeenAt >= lastSummaryAt) {
                activeWarnings++;
                suppressedWarnings += f.suppressed;
                f.suppressed = 0;
            }
        }
        int active = activeFailures + activeWarnings;
        if (active > 0) {
            ModLog.CONTAINER.warn(
                "LivingItem throttled log summary: {} active key(s) ({} failure, {} warning), {} suppressed in last {}ms",
                active, activeFailures, activeWarnings,
                suppressedFailures + suppressedWarnings, summaryWindowMs);
        }
    }

    private static String normalize(String key) {
        return key == null || key.isBlank() ? "unknown" : key;
    }

    // ---------------------------------------------------------------- 测试接缝

    /** 仅测试用：缩短窗口 / 注入时钟。 */
    static void configureForTest(long logWindowMs, long summaryWindowMs, int maxKeys, LongSupplier testClock) {
        FailureThrottle.logWindowMs = logWindowMs;
        FailureThrottle.summaryWindowMs = summaryWindowMs;
        FailureThrottle.maxKeys = maxKeys;
        FailureThrottle.clock = testClock;
        FailureThrottle.lastSummaryAt = -1;
        FAILURES.clear();
        WARNINGS.clear();
    }

    /** 仅测试用：恢复默认状态。 */
    static void reset() {
        configureForTest(DEFAULT_LOG_WINDOW_MS, DEFAULT_SUMMARY_WINDOW_MS, DEFAULT_MAX_KEYS,
            System::currentTimeMillis);
    }

    static int trackedKeys() {
        return FAILURES.size();
    }

    /** 不存在返回 -1。 */
    static int loggedCount(String key) {
        Failure f = FAILURES.get(key);
        return f == null ? -1 : f.logged;
    }

    /** 不存在返回 -1。 */
    static long suppressedCount(String key) {
        Failure f = FAILURES.get(key);
        return f == null ? -1 : f.suppressed;
    }

    static int trackedWarningKeys() {
        return WARNINGS.size();
    }

    /** 不存在返回 -1。 */
    static int warningLoggedCount(String key) {
        Failure f = WARNINGS.get(key);
        return f == null ? -1 : f.logged;
    }

    /** 不存在返回 -1。 */
    static long warningSuppressedCount(String key) {
        Failure f = WARNINGS.get(key);
        return f == null ? -1 : f.suppressed;
    }

    static long lastSummaryAt() {
        return lastSummaryAt;
    }

    private static final class Failure {
        long lastLoggedAt;
        long lastSeenAt;
        int suppressed;
        int logged;

        Failure(long now) {
            this.lastLoggedAt = now;
            this.lastSeenAt = now;
        }
    }
}
