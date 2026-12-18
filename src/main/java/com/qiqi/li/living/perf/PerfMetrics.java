package com.qiqi.li.living.perf;

import com.qiqi.li.logging.ModLog;
import com.qiqi.li.living.util.StaticCacheRegistry;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * 性能监控指标 —— 收集、记录、分析模组运行时的性能数据。
 *
 * <h3>监控子系统</h3>
 * <ul>
 *   <li><b>Container</b>：容器处理耗时、活物品数量、功能调用次数</li>
 *   <li><b>Teleport</b>：传送次数、区块加载耗时、总传送耗时</li>
 *   <li><b>Cache</b>：容器区块缓存大小、自清理移除数</li>
 *   <li><b>Transfer</b>：活漏斗传输成功/失败次数、批次循环的实搬件数 / 调用批次数 / 单轮最大批数 / 触顶轮数、Pipeline 收口原因聚合</li>
 *   <li><b>TNT</b>：SUPER 实际清空 / 仅修高度图 / 完全 no-op 次数</li>
 * </ul>
 *
 * <h3>报告格式</h3>
 * 每 60 秒自动打印一次报告，包含各子系统的汇总数据。
 * 报告触发点在 {@link com.qiqi.li.living.container.ContainerLivingItemHandler#processContext} 中。
 */
public class PerfMetrics {

    // ===== Container 处理耗时（以纳秒累计，避免单容器耗时不足 1ms 时整数除法归零） =====
    private static final AtomicLong containerTickTotalNanos = new AtomicLong(0);
    private static final AtomicInteger containerTickCount = new AtomicInteger(0);
    private static final AtomicLong containerTickMaxNanos = new AtomicLong(0);
    private static final AtomicInteger containerOverThreshold = new AtomicInteger(0);
    private static final long CONTAINER_THRESHOLD_NANOS = 5_000_000L;

    // ===== 活物品数量 =====
    private static final Map<String, AtomicInteger> livingItemCounts = new ConcurrentHashMap<>();

    // ===== 功能调用 =====
    private static final Map<String, AtomicInteger> functionCalls = new ConcurrentHashMap<>();

    // ===== 容器区块缓存 =====
    private static final AtomicInteger cacheSelfCleanRemoves = new AtomicInteger(0);
    private static final AtomicInteger cacheCurrentSize = new AtomicInteger(0);

    // ===== 快照缓存（Q2 仪表盘：重建 = capture，命中 = 跨 tick 复用） =====
    private static final AtomicLong snapshotRebuilds = new AtomicLong(0);
    private static final AtomicLong snapshotHits = new AtomicLong(0);

    // ===== 静息快路径（Q4a 仪表盘：跳过后缀的 processContext 次数；full = tickCount - skipped） =====
    private static final AtomicLong idleSuffixSkips = new AtomicLong(0);

    // ===== 传输 =====
    private static final AtomicLong transferSuccess = new AtomicLong(0);
    private static final AtomicLong transferFail = new AtomicLong(0);

    // ===== 传输量（批次循环吞吐，living-hopper-tech.md §3.4） =====
    private static final AtomicLong transferMovedItems = new AtomicLong(0);
    private static final AtomicLong transferBatchCalls = new AtomicLong(0);
    private static final AtomicLong transferCapTruncatedRounds = new AtomicLong(0);
    private static final AtomicInteger transferMaxBatches = new AtomicInteger(0);
    /** 单次 Pipeline 调用的收口原因（枚举名 → 次数，与 transferBatchCalls 同量纲）。 */
    private static final Map<String, AtomicInteger> transferReasons = new ConcurrentHashMap<>();

    // ===== SUPER 爆炸应用结果 =====
    private static final AtomicLong superContentChanged = new AtomicLong(0);
    private static final AtomicLong superHeightmapOnly = new AtomicLong(0);
    private static final AtomicLong superMetadataOnly = new AtomicLong(0);
    private static final AtomicLong superNoOp = new AtomicLong(0);
    private static final AtomicLong pendingBlockEntitiesCleared = new AtomicLong(0);

    // ===== processContext 分阶段耗时 =====
    private static final Map<String, PhaseStats> phaseStats = new ConcurrentHashMap<>();

    private static class PhaseStats {
        final AtomicLong totalNanos = new AtomicLong(0);
        final AtomicLong maxNanos = new AtomicLong(0);
        final AtomicInteger count = new AtomicInteger(0);
    }

    // ===== 报告控制 =====
    private static final long REPORT_INTERVAL_MS = 60_000;
    private static volatile long lastReportTime = System.currentTimeMillis();

    // ===== P99 估算（环形缓冲区） =====
    private static final int P99_BUFFER_SIZE = 1024;
    private static final AtomicLongArray p99Buffer = new AtomicLongArray(P99_BUFFER_SIZE);
    private static final AtomicInteger p99Index = new AtomicInteger(0);

    static {
        for (int i = 0; i < P99_BUFFER_SIZE; i++) {
            p99Buffer.set(i, -1);
        }
        StaticCacheRegistry.onServerStop(server -> reset());
    }

    private PerfMetrics() {}

    // ══════════════════════════════════════════════
    // Container 处理
    // ══════════════════════════════════════════════

    public static void recordTick(long elapsedNanos) {
        containerTickTotalNanos.addAndGet(elapsedNanos);
        containerTickCount.incrementAndGet();
        containerTickMaxNanos.accumulateAndGet(elapsedNanos, Math::max);
        if (elapsedNanos > CONTAINER_THRESHOLD_NANOS) {
            containerOverThreshold.incrementAndGet();
        }
        int idx = p99Index.getAndIncrement() & (P99_BUFFER_SIZE - 1);
        p99Buffer.set(idx, elapsedNanos);
    }

    public static void addLivingItem(String functionId, int count) {
        livingItemCounts.computeIfAbsent(functionId, k -> new AtomicInteger(0))
                        .addAndGet(count);
    }

    public static void recordFunctionCall(String functionId) {
        functionCalls.computeIfAbsent(functionId, k -> new AtomicInteger(0))
                     .incrementAndGet();
    }

    // ══════════════════════════════════════════════
    // 容器区块缓存
    // ══════════════════════════════════════════════

    public static void recordCacheSelfClean() {
        cacheSelfCleanRemoves.incrementAndGet();
    }

    public static void updateCacheSize(int size) {
        cacheCurrentSize.set(size);
    }

    /** 快照重建（capture）/ 复用（命中）计数 —— 仅仪表盘读数，不设阈值、不进断言（Q3 口径）。 */
    public static void recordSnapshotRebuild() {
        snapshotRebuilds.incrementAndGet();
    }

    public static void recordSnapshotHit() {
        snapshotHits.incrementAndGet();
    }

    /** 静息快路径计数（Q4a）：本次 processContext 在扫描后跳过了后缀。 */
    public static void recordIdleSuffixSkip() {
        idleSuffixSkips.incrementAndGet();
    }

    // ══════════════════════════════════════════════
    // 传输
    // ══════════════════════════════════════════════

    /**
     * 一次批次循环（漏斗一轮节拍）的读数 —— 仅仪表盘，不设阈值、不进断言。
     *
     * @param success      本轮是否有成交（实搬 &gt; 0，或一次成交即止的交互 / 策略成交）
     * @param moved        本轮实搬件数
     * @param batches      本轮 Pipeline 调用次数（含最后那次收敛失败的试探，反映真实调度成本）
     * @param capTruncated 本轮是否被批数硬上限截断（到顶时仍有剩余预算且上一批本可继续）
     */
    public static void recordTransferRound(boolean success, int moved, int batches, boolean capTruncated) {
        if (success) {
            transferSuccess.incrementAndGet();
        } else {
            transferFail.incrementAndGet();
        }
        if (moved > 0) transferMovedItems.addAndGet(moved);
        if (batches > 0) {
            transferBatchCalls.addAndGet(batches);
            transferMaxBatches.accumulateAndGet(batches, Math::max);
        }
        if (capTruncated) transferCapTruncatedRounds.incrementAndGet();
    }

    /**
     * 单次 Pipeline 调用的收口原因（按枚举名聚合）—— 仅仪表盘，不设阈值、不进断言。
     *
     * <p>没搬动的轮次只跑 1 批就收敛，所以非成功类 tag 的计数就是各原因下的失败轮数。</p>
     */
    public static void recordTransferReason(String reason) {
        if (reason == null) return;
        transferReasons.computeIfAbsent(reason, k -> new AtomicInteger(0)).incrementAndGet();
    }

    /** 每次 SUPER 区块应用归入且只归入一种结果。 */
    public static void recordSuperExplosion(boolean contentChanged, boolean heightmapChanged,
                                            int pendingCleared) {
        pendingBlockEntitiesCleared.addAndGet(pendingCleared);
        if (contentChanged) {
            superContentChanged.incrementAndGet();
        } else if (pendingCleared > 0) {
            superMetadataOnly.incrementAndGet();
        } else if (heightmapChanged) {
            superHeightmapOnly.incrementAndGet();
        } else {
            superNoOp.incrementAndGet();
        }
    }

    public static boolean hasSuperExplosionData() {
        return superContentChanged.get() != 0 || superMetadataOnly.get() != 0
            || superHeightmapOnly.get() != 0 || superNoOp.get() != 0;
    }

    // ══════════════════════════════════════════════
    // processContext 分阶段耗时
    // ══════════════════════════════════════════════

    public static void recordPhase(String phase, long elapsedNanos) {
        PhaseStats stats = phaseStats.computeIfAbsent(phase, k -> new PhaseStats());
        stats.totalNanos.addAndGet(elapsedNanos);
        stats.count.incrementAndGet();
        stats.maxNanos.accumulateAndGet(elapsedNanos, Math::max);
    }

    // ══════════════════════════════════════════════
    // 报告
    // ══════════════════════════════════════════════

    public static boolean shouldReport() {
        long now = System.currentTimeMillis();
        if (now - lastReportTime >= REPORT_INTERVAL_MS) {
            lastReportTime = now;
            return true;
        }
        return false;
    }

    public static synchronized void printReport() {
        ModLog.PERF.info("=== Performance report (last 60s) ===");

        printContainerSection();
        printCacheSection();
        printTransferSection();
        printTntSection();

        ModLog.PERF.info("=== End of report ===");

        reset();
    }

    private static void printContainerSection() {
        int count = containerTickCount.get();
        if (count == 0) return;

        long avgNanos = containerTickTotalNanos.get() / count;
        int overThreshold = containerOverThreshold.get();

        ModLog.PERF.info("[Container] calls={}, avg={}, P99={}, max={}, over{}={}",
            count, formatNanos(avgNanos), formatNanos(computeP99()),
            formatNanos(containerTickMaxNanos.get()),
            formatNanos(CONTAINER_THRESHOLD_NANOS), overThreshold);
        long skips = idleSuffixSkips.get();
        ModLog.PERF.info("[IdleSuffix] full={}, skipped={} (skipRate={}%)",
            Math.max(0, count - skips), skips, count == 0 ? "-" : (skips * 100 / count));
        ModLog.PERF.info("[LivingItems] {}", formatMap(livingItemCounts));
        ModLog.PERF.info("[FunctionCalls] {}", formatMap(functionCalls));

        if (!phaseStats.isEmpty()) {
            StringBuilder sb = new StringBuilder("[Phases]");
            phaseStats.forEach((phase, stats) -> {
                int n = stats.count.get();
                if (n == 0) return;
                sb.append(" ").append(phase)
                  .append(": avg=").append(formatNanos(stats.totalNanos.get() / n))
                  .append(" max=").append(formatNanos(stats.maxNanos.get()))
                  .append(" calls=").append(n);
            });
            ModLog.PERF.info(sb.toString());
        }
    }

    /** 纳秒格式化：不足 1ms 显示微秒，避免整数除法把亚毫秒耗时显示为 0 */
    private static String formatNanos(long nanos) {
        if (nanos < 1_000_000L) {
            return String.format("%.1fus", nanos / 1_000.0);
        }
        return String.format("%.2fms", nanos / 1_000_000.0);
    }

    private static void printCacheSection() {
        int size = cacheCurrentSize.get();
        int removes = cacheSelfCleanRemoves.get();
        ModLog.PERF.info("[Cache] currentSize={}, selfCleanRemoves={}", size, removes);
        long rebuilds = snapshotRebuilds.get();
        long hits = snapshotHits.get();
        long total = rebuilds + hits;
        ModLog.PERF.info("[Snapshot] rebuilds={}, hits={} (hitRate={}%)",
            rebuilds, hits, total == 0 ? "-" : (hits * 100 / total));
    }

    private static void printTransferSection() {
        String summary = formatTransferSummary();
        if (summary == null) return;
        ModLog.PERF.info(summary);
        String reasons = formatTransferReasonSummary();
        if (reasons != null) ModLog.PERF.info(reasons);
    }

    static String formatTransferSummary() {
        long total = transferSuccess.get() + transferFail.get();
        if (total == 0) return null;

        double successRate = transferSuccess.get() * 100.0 / total;
        long moved = transferMovedItems.get();
        long batches = transferBatchCalls.get();
        return String.format(
            "[Transfer] successRate=%.1f%%, success=%d, fail=%d, moved=%d, batches=%d, avgBatch=%s, maxBatches=%d, capTruncatedRounds=%d",
            successRate, transferSuccess.get(), transferFail.get(),
            moved, batches,
            batches == 0 ? "-" : String.format("%.1f", moved / (double) batches),
            transferMaxBatches.get(), transferCapTruncatedRounds.get());
    }

    /** Pipeline 收口原因按 tag 聚合的一行；无数据返回 null。 */
    static String formatTransferReasonSummary() {
        return transferReasons.isEmpty() ? null : "[TransferReasons] " + formatMap(transferReasons);
    }

    private static void printTntSection() {
        String summary = formatTntSummary();
        if (summary != null) ModLog.PERF.info(summary);
    }

    static String formatTntSummary() {
        long changed = superContentChanged.get();
        long metadataOnly = superMetadataOnly.get();
        long heightmapOnly = superHeightmapOnly.get();
        long noOp = superNoOp.get();
        long pendingCleared = pendingBlockEntitiesCleared.get();
        long total = changed + metadataOnly + heightmapOnly + noOp;
        if (total == 0) return null;

        double noOpRate = noOp * 100.0 / total;
        return String.format(
            "[TNT/SUPER] applications=%d, contentChanged=%d, metadataOnly=%d, heightmapOnly=%d, noOp=%d (%.1f%%), pendingBlockEntitiesCleared=%d, skippedChunkPackets=%d, skippedLightRefreshes=%d",
            total, changed, metadataOnly, heightmapOnly, noOp, noOpRate, pendingCleared,
            noOp, noOp + metadataOnly + heightmapOnly);
    }

    // ══════════════════════════════════════════════
    // P99 计算
    // ══════════════════════════════════════════════

    private static long computeP99() {
        int count = containerTickCount.get();
        if (count == 0) return 0;

        int validCount = Math.min(count, P99_BUFFER_SIZE);
        long[] sorted = new long[validCount];
        int idx = 0;
        for (int i = 0; i < P99_BUFFER_SIZE; i++) {
            long val = p99Buffer.get(i);
            if (val >= 0 && idx < validCount) {
                sorted[idx++] = val;
            }
        }
        if (idx == 0) return 0;

        java.util.Arrays.sort(sorted, 0, idx);
        int p99Pos = (int) (idx * 0.99);
        return sorted[Math.min(p99Pos, idx - 1)];
    }

    // ══════════════════════════════════════════════
    // 工具方法
    // ══════════════════════════════════════════════

    private static String formatMap(Map<String, AtomicInteger> map) {
        if (map.isEmpty()) return "no data";
        StringBuilder sb = new StringBuilder();
        map.forEach((id, count) -> {
            if (sb.length() > 0) sb.append(", ");
            sb.append(id).append(": ").append(count.get());
        });
        return sb.toString();
    }

    private static void reset() {
        containerTickTotalNanos.set(0);
        containerTickCount.set(0);
        containerTickMaxNanos.set(0);
        containerOverThreshold.set(0);
        livingItemCounts.clear();
        functionCalls.clear();

        cacheSelfCleanRemoves.set(0);
        snapshotRebuilds.set(0);
        snapshotHits.set(0);
        idleSuffixSkips.set(0);
        transferSuccess.set(0);
        transferFail.set(0);
        transferMovedItems.set(0);
        transferBatchCalls.set(0);
        transferCapTruncatedRounds.set(0);
        transferMaxBatches.set(0);
        transferReasons.clear();
        superContentChanged.set(0);
        superHeightmapOnly.set(0);
        superMetadataOnly.set(0);
        superNoOp.set(0);
        pendingBlockEntitiesCleared.set(0);
        phaseStats.clear();
        for (int i = 0; i < P99_BUFFER_SIZE; i++) {
            p99Buffer.set(i, -1);
        }
        p99Index.set(0);
    }

    static void resetForTest() {
        reset();
        lastReportTime = System.currentTimeMillis();
    }

    public static void resetReportTime() {
        lastReportTime = System.currentTimeMillis();
    }
}