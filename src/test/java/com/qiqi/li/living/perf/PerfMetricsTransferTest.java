package com.qiqi.li.living.perf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 传输读数回归：单轮最大批数 / 触顶轮数 / 原因 tag 聚合与 reset 清零（living-hopper-tech.md §3.4）。 */
class PerfMetricsTransferTest {

    @BeforeEach
    @AfterEach
    void reset() {
        PerfMetrics.resetForTest();
    }

    @Test
    void emptyReportHasNoTransferSummary() {
        assertNull(PerfMetrics.formatTransferSummary());
        assertNull(PerfMetrics.formatTransferReasonSummary());
    }

    @Test
    void roundSummaryReportsMaxBatchesAndCapTruncation() {
        PerfMetrics.recordTransferRound(true, 128, 2, false);
        PerfMetrics.recordTransferRound(true, 64, 64, true);
        PerfMetrics.recordTransferRound(false, 0, 1, false);

        assertEquals(
            "[Transfer] successRate=66.7%, success=2, fail=1, moved=192, batches=67, avgBatch=2.9, maxBatches=64, capTruncatedRounds=1",
            PerfMetrics.formatTransferSummary());
    }

    @Test
    void reasonTagsAggregateAndOnlyCapTruncatedRoundsCount() {
        PerfMetrics.recordTransferRound(true, 64, 1, false);
        PerfMetrics.recordTransferReason("MOVED");
        PerfMetrics.recordTransferRound(false, 0, 1, false);
        PerfMetrics.recordTransferReason("FILTER");
        PerfMetrics.recordTransferRound(false, 0, 1, false);
        PerfMetrics.recordTransferReason("FILTER");
        PerfMetrics.recordTransferReason(null);

        String reasons = PerfMetrics.formatTransferReasonSummary();
        assertTrue(reasons != null && reasons.startsWith("[TransferReasons] "));
        assertTrue(reasons.contains("MOVED: 1"), reasons);
        assertTrue(reasons.contains("FILTER: 2"), reasons);
        assertTrue(PerfMetrics.formatTransferSummary().endsWith("capTruncatedRounds=0"),
            PerfMetrics.formatTransferSummary());
    }

    @Test
    void resetClearsTransferCountersAndReasons() {
        PerfMetrics.recordTransferRound(false, 0, 1, true);
        PerfMetrics.recordTransferReason("EMPTY_SOURCE");

        PerfMetrics.resetForTest();

        assertNull(PerfMetrics.formatTransferSummary());
        assertNull(PerfMetrics.formatTransferReasonSummary());
    }
}