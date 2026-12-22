package com.qiqi.li.living.perf;

import com.qiqi.li.logging.ModLog;
import com.qiqi.li.living.util.StaticCacheRegistry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * 性能监控指标 —— 收集、记录、分析模组运行时的性能数据（日志侧性能仪表盘）。
 *
 * <h3>监控子系统</h3>
 * <ul>
 *   <li><b>Tick</b>：本模组 {@code onServerTick} 处理器每拍总耗时（avg / P99 / max）、窗口内 tick 数与 TPS、
 *       服务端每拍 MSPT 的窗口统计（avg / P99 / max，逐拍采样）、本模组占比；以及处理器内各阶段每拍 avg / max</li>
 *   <li><b>Container</b>：容器 <code>processContext</code> 调用耗时（avg / P99 / max / 每拍总量）、
 *       最慢容器 top-N（按 cacheKey 归集窗口累计）、活物品数量、功能调用次数</li>
 *   <li><b>Function</b>：各功能 tick 与容器级数据 tick 的调用数 / avg / max / total；
 *       领域视图按 {@link PerfDomainCatalog} 聚合二者与槽位次，未知功能归入 other</li>
 *   <li><b>Cache</b>：容器区块缓存大小（跨维度合计）、自清理移除数、快照重建 / 命中</li>
 *   <li><b>Transfer</b>：活漏斗传输成功/失败次数、批次循环的实搬件数 / 调用批次数 / 单轮最大批数 / 触顶轮数、Pipeline 收口原因聚合</li>
 *   <li><b>TNT</b>：SUPER 实际清空 / 仅修高度图 / 完全 no-op 次数</li>
 * </ul>
 *
 * <h3>报告格式</h3>
 * 每 60 秒默认打印两行摘要：{@code [Tick]} 总账 + {@code [PerfSummary]} 紧凑摘要（阶段 / 功能 / 传输 /
 * 最慢容器 / 容器发现计数）。完整明细（{@code [TickPhases]} / {@code [SlowContainers]} 等所有分节）由
 * {@code -Dlivingitem.perf.detail=true} 开启；{@code [SlowContainer]} ≥50ms 即时 WARN 与限频告警不受开关影响。
 * 报告触发点在 {@link com.qiqi.li.LivingItem#onServerTick} 末尾（窗口收口在单个服务端 tick 边界，
 * 无容器可 tick 时也会落盘）。字段口径见 docs/system-design/living-item-infrastructure.md §10.1。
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

    // ===== 容器发现（窗口计数；逐条发现日志默认关闭，见 ContainerChunkCache） =====
    private static final AtomicLong discoveryEnqueued = new AtomicLong(0);
    private static final AtomicLong discoveryPendingRetries = new AtomicLong(0);
    private static final AtomicLong discoveryHits = new AtomicLong(0);
    private static final AtomicLong discoveryNoContainer = new AtomicLong(0);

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

    // ===== P99 估算（环形缓冲区） =====
    private static final int P99_BUFFER_SIZE = 1024;
    private static final AtomicLongArray p99Buffer = new AtomicLongArray(P99_BUFFER_SIZE);
    private static final AtomicInteger p99Index = new AtomicInteger(0);

    // ===== 本模组 onServerTick 处理器总账（每 tick 末收口） =====
    private static final AtomicLong serverTickTotalNanos = new AtomicLong(0);
    private static final AtomicInteger serverTickCount = new AtomicInteger(0);
    private static final AtomicLong serverTickMaxNanos = new AtomicLong(0);
    private static final AtomicLongArray tickP99Buffer = new AtomicLongArray(P99_BUFFER_SIZE);
    private static final AtomicInteger tickP99Index = new AtomicInteger(0);
    // 服务端每拍 MSPT 的窗口样本（由 LivingItem 在 Pre 读上一拍 tickTimesNanos 传入；>0 才计入）
    private static final AtomicLong serverMsptTotalNanos = new AtomicLong(0);
    private static final AtomicInteger serverMsptCount = new AtomicInteger(0);
    private static final AtomicLong serverMsptMaxNanos = new AtomicLong(0);
    private static final AtomicLongArray serverMsptP99Buffer = new AtomicLongArray(P99_BUFFER_SIZE);
    private static final AtomicInteger serverMsptP99Index = new AtomicInteger(0);
    private static volatile long windowStartMs = System.currentTimeMillis();

    // ===== 处理器顶层阶段耗时（每 tick 每阶段记一次） =====
    private static final Map<String, PhaseStats> tickPhases = new ConcurrentHashMap<>();

    // ===== 窗口内各容器 / 各功能耗时（按 cacheKey / functionId 归集；仅服务端线程更新） =====
    private static final Map<String, TimingStat> containerTimings = new ConcurrentHashMap<>();
    private static final Map<String, TimingStat> functionTimings = new ConcurrentHashMap<>();
    private static final Map<String, TimingStat> containerDataTimings = new ConcurrentHashMap<>();
    /** blockScan 专用子阶段（只统计世界方块容器扫描路径；与全局 phaseStats 分开）。 */
    private static final Map<String, TimingStat> blockScanTimings = new ConcurrentHashMap<>();

    /** 同 key 在窗口内的累计读数；仅服务端线程写入，printReport 在同一线程读取。 */
    private static final class TimingStat {
        final String key;
        long totalNanos;
        long maxNanos;
        int calls;

        TimingStat(String key) {
            this.key = key;
        }

        void add(long nanos) {
            totalNanos += nanos;
            if (nanos > maxNanos) maxNanos = nanos;
            calls++;
        }
    }

    private static class PhaseStats {
        final AtomicLong totalNanos = new AtomicLong(0);
        final AtomicLong maxNanos = new AtomicLong(0);
        final AtomicInteger count = new AtomicInteger(0);
    }

    // ===== 报告控制 =====
    private static final long REPORT_INTERVAL_MS = 60_000;
    /** 内存中保留的窗口快照数（60s × 60 ≈ 最近 1 小时），供离线 HTML 报告使用。 */
    static final int HISTORY_LIMIT = 60;
    private static final Deque<PerfSnapshot> history = new ArrayDeque<>();
    private static volatile long lastReportTime = System.currentTimeMillis();

    static {
        for (int i = 0; i < P99_BUFFER_SIZE; i++) {
            p99Buffer.set(i, -1);
            tickP99Buffer.set(i, -1);
            serverMsptP99Buffer.set(i, -1);
        }
        StaticCacheRegistry.onServerStop(server -> resetAll());
    }

    private PerfMetrics() {}

    // ══════════════════════════════════════════════
    // Container 处理
    // ══════════════════════════════════════════════

    /** 记一次容器处理调用耗时；{@code cacheKey} 用于 [SlowContainers] 归集（可为 null，只记总账）。 */
    public static void recordTick(String cacheKey, long elapsedNanos) {
        containerTickTotalNanos.addAndGet(elapsedNanos);
        containerTickCount.incrementAndGet();
        containerTickMaxNanos.accumulateAndGet(elapsedNanos, Math::max);
        if (elapsedNanos > CONTAINER_THRESHOLD_NANOS) {
            containerOverThreshold.incrementAndGet();
        }
        int idx = p99Index.getAndIncrement() & (P99_BUFFER_SIZE - 1);
        p99Buffer.set(idx, elapsedNanos);
        if (cacheKey != null) {
            containerTimings.computeIfAbsent(cacheKey, TimingStat::new).add(elapsedNanos);
        }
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

    /** 容器发现：一个区块新进入待重扫队列（去重后的新入队）。 */
    public static void recordDiscoveryEnqueue() {
        discoveryEnqueued.incrementAndGet();
    }

    /** 容器发现：一次待重扫尝试因区块未可见 / BE 未权威被退回队尾。 */
    public static void recordDiscoveryPendingRetry() {
        discoveryPendingRetries.incrementAndGet();
    }

    /** 容器发现：一次已就绪的区块扫描结果（命中容器 / 判定无容器）。 */
    public static void recordDiscoveryScan(boolean hasContainer) {
        (hasContainer ? discoveryHits : discoveryNoContainer).incrementAndGet();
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

    /**
     * 记一次 blockScan 子阶段耗时（只统计世界方块容器扫描路径，不混入玩家 / 实体容器）。
     * 阶段名：{@code maintain} / {@code traverse} / {@code chunk_loop} / {@code capability} /
     * {@code container_total} / {@code dispatch} / {@code idle_probe} / {@code scan} /
     * {@code func_tick} / {@code container_data} / {@code stress} / {@code flush_slots}。
     */
    public static void recordBlockScanPhase(String phase, long elapsedNanos) {
        if (phase == null) return;
        long clamped = Math.max(0L, elapsedNanos);
        blockScanTimings.computeIfAbsent(phase, TimingStat::new).add(clamped);
    }

    // ══════════════════════════════════════════════
    // 服务端 tick 总账 / 顶层阶段 / 按容器 / 按功能
    // ══════════════════════════════════════════════

    /**
     * 每个服务端 tick 末调用一次：记本模组 {@code onServerTick} 处理器本拍总耗时，
     * 并累加「上一拍服务端 tick 耗时」窗口样本（{@code serverTickNanos > 0} 才计入，避开启动首拍 / 替身）。
     */
    public static void recordServerTick(long elapsedNanos, long serverTickNanos) {
        serverTickTotalNanos.addAndGet(elapsedNanos);
        serverTickCount.incrementAndGet();
        serverTickMaxNanos.accumulateAndGet(elapsedNanos, Math::max);
        int idx = tickP99Index.getAndIncrement() & (P99_BUFFER_SIZE - 1);
        tickP99Buffer.set(idx, elapsedNanos);
        if (serverTickNanos > 0) {
            serverMsptTotalNanos.addAndGet(serverTickNanos);
            serverMsptCount.incrementAndGet();
            serverMsptMaxNanos.accumulateAndGet(serverTickNanos, Math::max);
            int sIdx = serverMsptP99Index.getAndIncrement() & (P99_BUFFER_SIZE - 1);
            serverMsptP99Buffer.set(sIdx, serverTickNanos);
        }
    }

    /** 记本模组处理器内一个顶层阶段的本拍耗时（每 tick 每阶段一次）。 */
    public static void recordTickPhase(String phase, long elapsedNanos) {
        PhaseStats stats = tickPhases.computeIfAbsent(phase, k -> new PhaseStats());
        stats.totalNanos.addAndGet(elapsedNanos);
        stats.count.incrementAndGet();
        stats.maxNanos.accumulateAndGet(elapsedNanos, Math::max);
    }

    /** 记一次功能 tick（阶段 2）的耗时。 */
    public static void recordFunctionTime(String functionId, long elapsedNanos) {
        if (functionId == null) return;
        functionTimings.computeIfAbsent(functionId, TimingStat::new).add(elapsedNanos);
    }

    /** 记一次容器级数据 tick（阶段 3）的耗时。 */
    public static void recordContainerDataTime(String functionId, long elapsedNanos) {
        if (functionId == null) return;
        containerDataTimings.computeIfAbsent(functionId, TimingStat::new).add(elapsedNanos);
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

    /**
     * 打印本窗口报告并重置窗口。默认只输出两行摘要（{@code [Tick]} + {@code [PerfSummary]}）；
     * 加 {@code -Dlivingitem.perf.detail=true} 时输出原有完整分节明细。
     */
    public static synchronized void printReport() {
        long nowMs = System.currentTimeMillis();
        PerfSnapshot snapshot = captureSnapshot(nowMs, false);
        recordHistory(snapshot);

        if (!Boolean.getBoolean("livingitem.perf.detail")) {
            String tick = formatTickSummary();
            if (tick != null) ModLog.PERF.info(tick);
            String summary = formatSummary();
            if (summary != null) ModLog.PERF.info(summary);
            resetWindow();
            return;
        }

        ModLog.PERF.info("=== Performance report (last {}) ===", formatSeconds(snapshot.windowMs()));

        printTickSection();
        printContainerSection();
        printCacheSection();
        printTransferSection();
        printTntSection();

        ModLog.PERF.info("=== End of report ===");

        resetWindow();
    }

    /**
     * 最近窗口快照（按时间顺序，最多 {@value #HISTORY_LIMIT} 个），供离线 HTML 报告使用。
     * 仅服务端线程调用；返回副本，调用方不会影响内部历史。
     */
    public static synchronized List<PerfSnapshot> recentSnapshots() {
        return List.copyOf(history);
    }

    /**
     * 捕获当前尚未结算的窗口（不重置、不写日志），供报告导出时补充最近几十秒的进行中数据。
     */
    public static synchronized PerfSnapshot snapshotCurrentWindow() {
        return captureSnapshot(System.currentTimeMillis(), true);
    }

    private static void recordHistory(PerfSnapshot snapshot) {
        history.addLast(snapshot);
        while (history.size() > HISTORY_LIMIT) {
            history.removeFirst();
        }
    }

    /**
     * 把当前原子计数器转成不可变窗口快照。必须与 {@link #printReport()} / reset 同为服务端线程调用。
     * 只保留 top-N 容器（20）与全部功能条目，避免 1 小时历史把大量 cacheKey 留在内存/HTML 里。
     */
    private static PerfSnapshot captureSnapshot(long nowMs, boolean partial) {
        long windowMs = Math.max(1L, nowMs - windowStartMs);
        int ticks = serverTickCount.get();
        long oursTotal = serverTickTotalNanos.get();
        long oursAvg = ticks > 0 ? oursTotal / ticks : 0;
        long oursP99 = ticks > 0 ? computeP99(tickP99Buffer, ticks) : 0;
        long oursMax = serverTickMaxNanos.get();

        int serverCount = serverMsptCount.get();
        boolean hasServer = serverCount > 0;
        long serverAvg = hasServer ? serverMsptTotalNanos.get() / serverCount : 0;
        long serverP99 = hasServer ? computeP99(serverMsptP99Buffer, serverCount) : 0;
        long serverMax = serverMsptMaxNanos.get();
        double share = hasServer && serverAvg > 0 && ticks > 0
            ? oursAvg * 100.0 / serverAvg : Double.NaN;

        int containerCalls = containerTickCount.get();
        long containerTotal = containerTickTotalNanos.get();
        long containerAvg = containerCalls > 0 ? containerTotal / containerCalls : 0;
        long containerP99 = containerCalls > 0 ? computeP99(p99Buffer, containerCalls) : 0;

        long transferSuccessCount = transferSuccess.get();
        long transferFailCount = transferFail.get();
        long transferTotal = transferSuccessCount + transferFailCount;
        long moved = transferMovedItems.get();
        long batches = transferBatchCalls.get();
        PerfSnapshot.TransferInfo transfer = new PerfSnapshot.TransferInfo(
            transferSuccessCount, transferFailCount, moved, batches,
            transferMaxBatches.get(), transferCapTruncatedRounds.get(),
            batches > 0 ? moved / (double) batches : 0,
            transferTotal > 0 ? transferSuccessCount * 100.0 / transferTotal : 0,
            snapshotCounts(transferReasons));

        PerfSnapshot.CacheInfo cache = new PerfSnapshot.CacheInfo(
            cacheCurrentSize.get(), cacheSelfCleanRemoves.get(),
            snapshotRebuilds.get(), snapshotHits.get(), idleSuffixSkips.get(),
            discoveryEnqueued.get(), discoveryPendingRetries.get(),
            discoveryHits.get(), discoveryNoContainer.get());

        long tntChanged = superContentChanged.get();
        long tntMetadata = superMetadataOnly.get();
        long tntHeightmap = superHeightmapOnly.get();
        long tntNoOp = superNoOp.get();
        long tntTotal = tntChanged + tntMetadata + tntHeightmap + tntNoOp;
        PerfSnapshot.TntInfo tnt = new PerfSnapshot.TntInfo(
            tntTotal, tntChanged, tntMetadata, tntHeightmap, tntNoOp,
            pendingBlockEntitiesCleared.get(),
            tntNoOp, tntNoOp + tntMetadata + tntHeightmap);

        int tickDenominator = Math.max(1, ticks);
        return new PerfSnapshot(
            nowMs, windowMs, partial, ticks,
            ticks * 1000.0 / windowMs,
            oursAvg, oursP99, oursMax,
            hasServer, serverAvg, serverP99, serverMax, share,
            containerCalls, containerTotal, containerAvg, containerP99,
            containerTickMaxNanos.get(), containerOverThreshold.get(),
            containerTimings.size(),
            snapshotCounts(livingItemCounts),
            snapshotPhases(tickPhases, tickDenominator),
            snapshotPhases(phaseStats, 0),
            snapshotTimings(blockScanTimings, Integer.MAX_VALUE),
            snapshotTimings(functionTimings, Integer.MAX_VALUE),
            snapshotTimings(containerDataTimings, Integer.MAX_VALUE),
            aggregateDomainTimings(),
            snapshotTimings(containerTimings, 20),
            transfer, cache, tnt);
    }

    private static List<PerfSnapshot.CountEntry> snapshotCounts(Map<String, AtomicInteger> map) {
        List<PerfSnapshot.CountEntry> out = new ArrayList<>(map.size());
        map.forEach((name, count) -> out.add(new PerfSnapshot.CountEntry(name, count.get())));
        out.sort((a, b) -> {
            int c = Long.compare(b.count(), a.count());
            return c != 0 ? c : a.name().compareTo(b.name());
        });
        return out;
    }

    /**
     * @param tickDenominator &gt;0：顶层阶段按窗口 tick 数摊平成每拍平均（{@code [TickPhases]} 口径）；
     *                         0：容器内部阶段按自身调用次数求平均（{@code [Phases]} 口径）。
     */
    private static List<PerfSnapshot.PhaseEntry> snapshotPhases(Map<String, PhaseStats> map,
                                                                 int tickDenominator) {
        List<Map.Entry<String, PhaseStats>> list = new ArrayList<>(map.entrySet());
        list.sort((a, b) -> {
            int c = Long.compare(b.getValue().totalNanos.get(), a.getValue().totalNanos.get());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });
        List<PerfSnapshot.PhaseEntry> out = new ArrayList<>(list.size());
        for (var e : list) {
            PhaseStats s = e.getValue();
            int n = s.count.get();
            if (n == 0) continue;
            long denominator = tickDenominator > 0 ? tickDenominator : n;
            out.add(new PerfSnapshot.PhaseEntry(e.getKey(), n,
                s.totalNanos.get() / denominator, s.maxNanos.get()));
        }
        return out;
    }

    private static List<PerfSnapshot.TimingEntry> snapshotTimings(Map<String, TimingStat> map, int limit) {
        List<TimingStat> list = new ArrayList<>(map.values());
        list.sort((a, b) -> {
            int c = Long.compare(b.totalNanos, a.totalNanos);
            if (c != 0) return c;
            c = Long.compare(b.maxNanos, a.maxNanos);
            return c != 0 ? c : a.key.compareTo(b.key);
        });
        int n = Math.min(Math.max(0, limit), list.size());
        List<PerfSnapshot.TimingEntry> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            TimingStat s = list.get(i);
            out.add(new PerfSnapshot.TimingEntry(s.key, s.calls,
                s.totalNanos / Math.max(1, s.calls), s.maxNanos, s.totalNanos));
        }
        return out;
    }

    /** 领域累加器：按 {@link PerfDomainCatalog} 把功能 tick、容器级数据 tick 与槽位次归到同一领域。 */
    private static final class DomainAccumulator {
        final PerfDomainCatalog.Domain domain;
        int functionCalls;
        int containerDataCalls;
        long functionNanos;
        long containerDataNanos;
        long maxNanos;
        long slots;

        DomainAccumulator(PerfDomainCatalog.Domain domain) {
            this.domain = domain;
        }

        void addFunction(TimingStat stat) {
            functionCalls += stat.calls;
            functionNanos += stat.totalNanos;
            if (stat.maxNanos > maxNanos) maxNanos = stat.maxNanos;
        }

        void addContainerData(TimingStat stat) {
            containerDataCalls += stat.calls;
            containerDataNanos += stat.totalNanos;
            if (stat.maxNanos > maxNanos) maxNanos = stat.maxNanos;
        }
    }

    /**
     * 把当前窗口的功能 / 容器级数据耗时与槽位次按领域聚合；只读现有采集，不改热路径。
     * 未知功能归入 other 桶，不丢弃统计。
     */
    static List<PerfSnapshot.DomainTimingEntry> aggregateDomainTimings() {
        Map<String, DomainAccumulator> byDomain = new LinkedHashMap<>();
        for (TimingStat stat : functionTimings.values()) {
            PerfDomainCatalog.Domain domain = PerfDomainCatalog.domainOf(stat.key);
            byDomain.computeIfAbsent(domain.id(), k -> new DomainAccumulator(domain)).addFunction(stat);
        }
        for (TimingStat stat : containerDataTimings.values()) {
            PerfDomainCatalog.Domain domain = PerfDomainCatalog.domainOf(stat.key);
            byDomain.computeIfAbsent(domain.id(), k -> new DomainAccumulator(domain)).addContainerData(stat);
        }
        livingItemCounts.forEach((functionId, count) -> {
            PerfDomainCatalog.Domain domain = PerfDomainCatalog.domainOf(functionId);
            byDomain.computeIfAbsent(domain.id(), k -> new DomainAccumulator(domain)).slots += count.get();
        });
        List<DomainAccumulator> list = new ArrayList<>(byDomain.values());
        list.removeIf(a -> a.functionCalls == 0 && a.containerDataCalls == 0 && a.slots == 0);
        list.sort((a, b) -> {
            long ta = a.functionNanos + a.containerDataNanos;
            long tb = b.functionNanos + b.containerDataNanos;
            int c = Long.compare(tb, ta);
            if (c != 0) return c;
            c = Long.compare(b.slots, a.slots);
            return c != 0 ? c : a.domain.id().compareTo(b.domain.id());
        });
        List<PerfSnapshot.DomainTimingEntry> out = new ArrayList<>(list.size());
        for (DomainAccumulator a : list) {
            out.add(new PerfSnapshot.DomainTimingEntry(
                a.domain.id(), a.domain.label(), a.functionCalls, a.containerDataCalls,
                a.functionNanos, a.containerDataNanos, a.maxNanos, a.slots));
        }
        return out;
    }

    /**
     * 一行紧凑摘要：processContext 各阶段每拍成本、领域耗时 top3、传输摘要、最慢容器 top1、容器发现窗口计数。
     * 没有任何可摘要数据时返回 null。
     */
    static String formatSummary() {
        List<String> parts = new ArrayList<>();

        if (!phaseStats.isEmpty()) {
            int ticks = Math.max(1, serverTickCount.get());
            List<Map.Entry<String, PhaseStats>> phases = new ArrayList<>(phaseStats.entrySet());
            phases.sort((a, b) -> {
                int c = Long.compare(b.getValue().totalNanos.get(), a.getValue().totalNanos.get());
                return c != 0 ? c : a.getKey().compareTo(b.getKey());
            });
            StringBuilder sb = new StringBuilder("phases: ");
            for (int i = 0; i < phases.size(); i++) {
                var e = phases.get(i);
                if (i > 0) sb.append(", ");
                sb.append(e.getKey()).append('=').append(formatNanos(e.getValue().totalNanos.get() / ticks));
            }
            parts.add(sb.toString());
        }

        List<PerfSnapshot.DomainTimingEntry> domains = aggregateDomainTimings();
        if (!domains.isEmpty()) {
            StringBuilder sb = new StringBuilder("domains: ");
            int n = Math.min(3, domains.size());
            for (int i = 0; i < n; i++) {
                if (i > 0) sb.append(", ");
                PerfSnapshot.DomainTimingEntry d = domains.get(i);
                sb.append(d.id()).append('=').append(formatTotalNanos(d.totalNanos()));
            }
            parts.add(sb.toString());
        }

        long transferTotal = transferSuccess.get() + transferFail.get();
        if (transferTotal > 0) {
            parts.add(String.format(Locale.ROOT, "transfer: moved=%d, successRate=%.1f%%, batches=%d",
                transferMovedItems.get(), transferSuccess.get() * 100.0 / transferTotal,
                transferBatchCalls.get()));
        }

        if (!containerTimings.isEmpty()) {
            List<TimingStat> list = new ArrayList<>(containerTimings.values());
            list.sort((a, b) -> {
                int c = Long.compare(b.totalNanos, a.totalNanos);
                if (c != 0) return c;
                c = Long.compare(b.maxNanos, a.maxNanos);
                return c != 0 ? c : a.key.compareTo(b.key);
            });
            TimingStat slowest = list.get(0);
            parts.add("slowest: " + slowest.key + "(max=" + formatNanos(slowest.maxNanos)
                + ", total=" + formatTotalNanos(slowest.totalNanos) + ")");
        }

        long enq = discoveryEnqueued.get();
        long retry = discoveryPendingRetries.get();
        long hit = discoveryHits.get();
        long noContainer = discoveryNoContainer.get();
        if (enq + retry + hit + noContainer > 0) {
            parts.add(String.format("discovery: enq=%d, retry=%d, hit=%d, noContainer=%d",
                enq, retry, hit, noContainer));
        }

        return parts.isEmpty() ? null : "[PerfSummary] " + String.join("; ", parts);
    }

    private static void printTickSection() {
        String tick = formatTickSummary();
        if (tick != null) ModLog.PERF.info(tick);
        String phases = formatTickPhases();
        if (phases != null) ModLog.PERF.info(phases);
    }

    /** [Tick] 行：窗口内 tick 数 / TPS、服务端每拍 MSPT 窗口统计与本模组处理器耗时及占比（同窗口口径）。 */
    static String formatTickSummary() {
        int ticks = serverTickCount.get();
        if (ticks == 0) return null;

        long total = serverTickTotalNanos.get();
        long avg = total / ticks;
        long max = serverTickMaxNanos.get();
        long p99 = computeP99(tickP99Buffer, ticks);
        long windowMs = Math.max(1L, System.currentTimeMillis() - windowStartMs);
        double tps = ticks * 1000.0 / windowMs;
        int serverCount = serverMsptCount.get();
        boolean hasServer = serverCount > 0;
        long serverAvg = hasServer ? serverMsptTotalNanos.get() / serverCount : 0;
        long serverP99 = hasServer ? computeP99(serverMsptP99Buffer, serverCount) : 0;
        long serverMax = serverMsptMaxNanos.get();
        String share = hasServer && serverAvg > 0
            ? String.format(Locale.ROOT, "%.1f%%", avg * 100.0 / serverAvg) : "-";
        return String.format(Locale.ROOT,
            "[Tick] ticks=%d, window=%s, tps=%.1f, serverMsptAvg=%s, serverMsptP99=%s, serverMsptMax=%s, "
                + "oursAvg=%s, oursP99=%s, oursMax=%s, oursShare~=%s",
            ticks, formatSeconds(windowMs), tps,
            hasServer ? formatNanos(serverAvg) : "-",
            hasServer ? formatNanos(serverP99) : "-",
            hasServer ? formatNanos(serverMax) : "-",
            formatNanos(avg), formatNanos(p99), formatNanos(max), share);
    }

    /** [TickPhases] 行：处理器内各顶层阶段每拍 avg / max（avg 按窗口 tick 数摊平）。 */
    static String formatTickPhases() {
        if (tickPhases.isEmpty()) return null;
        int ticks = Math.max(1, serverTickCount.get());
        List<Map.Entry<String, PhaseStats>> list = new ArrayList<>(tickPhases.entrySet());
        list.sort((a, b) -> {
            int c = Long.compare(b.getValue().totalNanos.get(), a.getValue().totalNanos.get());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });
        StringBuilder sb = new StringBuilder("[TickPhases] avg/max per tick:");
        for (var e : list) {
            PhaseStats s = e.getValue();
            sb.append(' ').append(e.getKey()).append('=')
              .append(formatNanos(s.totalNanos.get() / ticks)).append('/')
              .append(formatNanos(s.maxNanos.get()));
        }
        return sb.toString();
    }

    private static void printContainerSection() {
        int count = containerTickCount.get();
        if (count == 0) return;

        int ticks = serverTickCount.get();
        long totalNanos = containerTickTotalNanos.get();
        long avgNanos = totalNanos / count;
        int overThreshold = containerOverThreshold.get();
        String callsPerTick = ticks > 0 ? String.format(Locale.ROOT, "%.1f", count / (double) ticks) : "-";
        String totalPerTick = ticks > 0 ? formatNanos(totalNanos / ticks) : "-";

        ModLog.PERF.info(
            "[Container] calls={}, callsPerTick={}, avg={}, P99={}, max={}, totalPerTick={}, over{}={}",
            count, callsPerTick, formatNanos(avgNanos), formatNanos(computeP99(p99Buffer, count)),
            formatNanos(containerTickMaxNanos.get()), totalPerTick,
            formatNanos(CONTAINER_THRESHOLD_NANOS), overThreshold);
        printSlowContainers();
        long skips = idleSuffixSkips.get();
        ModLog.PERF.info("[IdleSuffix] full={}, skipped={} (skipRate={}%)",
            Math.max(0, count - skips), skips, count == 0 ? "-" : (skips * 100 / count));
        ModLog.PERF.info("[LivingItems] {}", formatMap(livingItemCounts));
        ModLog.PERF.info("[FunctionCalls] {}", formatMap(functionCalls));
        printTimingSummary("[FunctionTime]", functionTimings);
        printTimingSummary("[ContainerDataTime]", containerDataTimings);
        String domains = formatDomainSummary();
        if (domains != null) ModLog.PERF.info(domains);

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
        String blockScan = formatTimingSummary("[BlockScanPhases]", blockScanTimings);
        if (blockScan != null) ModLog.PERF.info(blockScan);
    }

    private static final int SLOW_CONTAINER_LIMIT = 5;

    private static void printSlowContainers() {
        String line = formatSlowContainers(SLOW_CONTAINER_LIMIT);
        if (line != null) ModLog.PERF.info(line);
    }

    /** [SlowContainers] 行：按窗口累计耗时取前 N 个容器（并列按 max、key 定序，输出稳定）。 */
    static String formatSlowContainers(int limit) {
        if (containerTimings.isEmpty()) return null;
        List<TimingStat> list = new ArrayList<>(containerTimings.values());
        list.sort((a, b) -> {
            int c = Long.compare(b.totalNanos, a.totalNanos);
            if (c != 0) return c;
            c = Long.compare(b.maxNanos, a.maxNanos);
            return c != 0 ? c : a.key.compareTo(b.key);
        });
        int n = Math.min(Math.max(0, limit), list.size());
        StringBuilder sb = new StringBuilder("[SlowContainers] top").append(n).append(':');
        for (int i = 0; i < n; i++) {
            TimingStat s = list.get(i);
            sb.append(' ').append(s.key)
              .append("(calls=").append(s.calls)
              .append(", avg=").append(formatNanos(s.totalNanos / Math.max(1, s.calls)))
              .append(", max=").append(formatNanos(s.maxNanos))
              .append(", total=").append(formatTotalNanos(s.totalNanos))
              .append(')');
        }
        return sb.toString();
    }

    private static void printTimingSummary(String tag, Map<String, TimingStat> map) {
        String line = formatTimingSummary(tag, map);
        if (line != null) ModLog.PERF.info(line);
    }

    /** [Domains] 行：按领域聚合功能 tick + 容器级数据 + 槽位次，按 total 降序、id 并列定序。 */
    static String formatDomainSummary() {
        List<PerfSnapshot.DomainTimingEntry> domains = aggregateDomainTimings();
        if (domains.isEmpty()) return null;
        StringBuilder sb = new StringBuilder("[Domains]");
        for (PerfSnapshot.DomainTimingEntry d : domains) {
            sb.append(' ').append(d.id())
              .append(": calls=").append(d.totalCalls())
              .append("(func=").append(d.functionCalls()).append(",data=").append(d.containerDataCalls()).append(')')
              .append(", avg=").append(formatNanos(d.totalNanos() / Math.max(1, d.totalCalls())))
              .append(", max=").append(formatNanos(d.maxNanos()))
              .append(", total=").append(formatTotalNanos(d.totalNanos()))
              .append(", slots=").append(d.slots());
        }
        return sb.toString();
    }

    /** 按功能 / 容器级数据归集的耗时行；按 total 降序、id 并列定序。 */
    static String formatTimingSummary(String tag, Map<String, TimingStat> map) {
        if (map.isEmpty()) return null;
        List<TimingStat> list = new ArrayList<>(map.values());
        list.sort((a, b) -> {
            int c = Long.compare(b.totalNanos, a.totalNanos);
            return c != 0 ? c : a.key.compareTo(b.key);
        });
        StringBuilder sb = new StringBuilder(tag);
        for (TimingStat s : list) {
            sb.append(' ').append(s.key)
              .append(": calls=").append(s.calls)
              .append(", avg=").append(formatNanos(s.totalNanos / Math.max(1, s.calls)))
              .append(", max=").append(formatNanos(s.maxNanos))
              .append(", total=").append(formatTotalNanos(s.totalNanos));
        }
        return sb.toString();
    }

    static String formatFunctionTimeSummary() {
        return formatTimingSummary("[FunctionTime]", functionTimings);
    }

    static String formatContainerDataTimeSummary() {
        return formatTimingSummary("[ContainerDataTime]", containerDataTimings);
    }

    private static String formatSeconds(long ms) {
        return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
    }

    /** 纳秒格式化：不足 1ms 显示微秒，避免整数除法把亚毫秒耗时显示为 0 */
    private static String formatNanos(long nanos) {
        if (nanos < 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fus", nanos / 1_000.0);
        }
        return String.format(Locale.ROOT, "%.2fms", nanos / 1_000_000.0);
    }

    /** 累计耗时格式化：≥1s 用秒，避免大窗口的 total 显示成 60000.00ms。 */
    private static String formatTotalNanos(long nanos) {
        if (nanos >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.2fs", nanos / 1_000_000_000.0);
        }
        return formatNanos(nanos);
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

    private static long computeP99(AtomicLongArray buffer, int count) {
        if (count == 0) return 0;

        int validCount = Math.min(count, P99_BUFFER_SIZE);
        long[] sorted = new long[validCount];
        int idx = 0;
        for (int i = 0; i < P99_BUFFER_SIZE; i++) {
            long val = buffer.get(i);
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

    /** 只清当前窗口计数器（窗口结算后调用；保留历史快照）。 */
    private static void resetWindow() {
        containerTickTotalNanos.set(0);
        containerTickCount.set(0);
        containerTickMaxNanos.set(0);
        containerOverThreshold.set(0);
        livingItemCounts.clear();
        functionCalls.clear();

        cacheSelfCleanRemoves.set(0);
        discoveryEnqueued.set(0);
        discoveryPendingRetries.set(0);
        discoveryHits.set(0);
        discoveryNoContainer.set(0);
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
        serverTickTotalNanos.set(0);
        serverTickCount.set(0);
        serverTickMaxNanos.set(0);
        serverMsptTotalNanos.set(0);
        serverMsptCount.set(0);
        serverMsptMaxNanos.set(0);
        tickPhases.clear();
        containerTimings.clear();
        functionTimings.clear();
        containerDataTimings.clear();
        blockScanTimings.clear();
        for (int i = 0; i < P99_BUFFER_SIZE; i++) {
            p99Buffer.set(i, -1);
            tickP99Buffer.set(i, -1);
            serverMsptP99Buffer.set(i, -1);
        }
        p99Index.set(0);
        tickP99Index.set(0);
        serverMsptP99Index.set(0);
        windowStartMs = System.currentTimeMillis();
    }

    /** 停服清理：窗口计数器与历史快照都丢掉，新存档从空历史开始。 */
    private static void resetAll() {
        resetWindow();
        history.clear();
        lastReportTime = System.currentTimeMillis();
    }

    static void resetForTest() {
        resetAll();
    }

    public static void resetReportTime() {
        lastReportTime = System.currentTimeMillis();
    }
}