package com.qiqi.li.living.perf;

import java.util.List;

/**
 * 一个 PerfMetrics 采集窗口的不可变快照。
 *
 * <p>窗口结束时由 {@link PerfMetrics#printReport()} 捕获并进入历史环形缓冲，
 * 离线 HTML 报告与摘要日志读的是同一个窗口数据；不在 tick 热路径创建。</p>
 *
 * <p>字段约定：耗时字段单位均为纳秒，时间字段为毫秒；{@code oursSharePercent} 为 NaN 表示无服务端
 * MSPT 样本（不可计算占比）。</p>
 */
public record PerfSnapshot(
    long capturedAtMs,
    long windowMs,
    boolean partial,
    int ticks,
    double tps,
    long oursAvgNanos,
    long oursP99Nanos,
    long oursMaxNanos,
    boolean hasServerMspt,
    long serverAvgNanos,
    long serverP99Nanos,
    long serverMaxNanos,
    double oursSharePercent,
    long containerCalls,
    long containerTotalNanos,
    long containerAvgNanos,
    long containerP99Nanos,
    long containerMaxNanos,
    long containerOver5ms,
    int containerTrackedCount,
    List<CountEntry> livingItems,
    List<PhaseEntry> tickPhases,
    List<PhaseEntry> containerPhases,
    List<TimingEntry> blockScanPhases,
    List<TimingEntry> functionTimings,
    List<TimingEntry> containerDataTimings,
    List<DomainTimingEntry> domainTimings,
    List<TimingEntry> slowContainers,
    TransferInfo transfer,
    CacheInfo cache,
    TntInfo tnt
) {
    public PerfSnapshot {
        livingItems = List.copyOf(livingItems);
        tickPhases = List.copyOf(tickPhases);
        containerPhases = List.copyOf(containerPhases);
        blockScanPhases = List.copyOf(blockScanPhases);
        functionTimings = List.copyOf(functionTimings);
        containerDataTimings = List.copyOf(containerDataTimings);
        domainTimings = List.copyOf(domainTimings);
        slowContainers = List.copyOf(slowContainers);
    }

    /** 名称 → 计数的通用条目（活物品槽位数、传输原因计数）。 */
    public record CountEntry(String name, long count) {}

    /** 阶段条目：tickPhases 的 avgNanos 为每拍平均，containerPhases 为单次调用平均。 */
    public record PhaseEntry(String name, int calls, long avgNanos, long maxNanos) {}

    /** 功能 / 容器耗时条目（按 totalNanos 降序）。 */
    public record TimingEntry(String name, int calls, long avgNanos, long maxNanos, long totalNanos) {}

    /**
     * 领域窗口聚合条目（按 totalNanos 降序）：功能 tick 与容器级数据 tick 相加，槽位次同
     * {@code livingItems} 口径。领域归属见 {@link PerfDomainCatalog}，未知功能归入 other。
     */
    public record DomainTimingEntry(
        String id,
        String label,
        int functionCalls,
        int containerDataCalls,
        long functionNanos,
        long containerDataNanos,
        long maxNanos,
        long slots
    ) {
        public int totalCalls() {
            return functionCalls + containerDataCalls;
        }

        public long totalNanos() {
            return functionNanos + containerDataNanos;
        }
    }

    /** 传输窗口读数与收口原因计数。 */
    public record TransferInfo(
        long success,
        long fail,
        long moved,
        long batches,
        int maxBatches,
        long capTruncatedRounds,
        double avgBatch,
        double successRate,
        List<CountEntry> reasons
    ) {
        public TransferInfo {
            reasons = List.copyOf(reasons);
        }

        public long total() {
            return success + fail;
        }
    }

    /** 缓存 / 快照 / 静息快路径 / 容器发现窗口计数。 */
    public record CacheInfo(
        int currentSize,
        int selfCleanRemoves,
        long snapshotRebuilds,
        long snapshotHits,
        long idleSkips,
        long discoveryEnqueued,
        long discoveryPendingRetries,
        long discoveryHits,
        long discoveryNoContainer
    ) {}

    /** SUPER 爆炸应用结果（skipped* 沿用日志口径的推导值）。 */
    public record TntInfo(
        long applications,
        long contentChanged,
        long metadataOnly,
        long heightmapOnly,
        long noOp,
        long pendingBlockEntitiesCleared,
        long skippedChunkPackets,
        long skippedLightRefreshes
    ) {}
}