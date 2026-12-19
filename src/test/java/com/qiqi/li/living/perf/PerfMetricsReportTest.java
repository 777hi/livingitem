package com.qiqi.li.living.perf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 性能报告新增读数回归：tick 总账 / 顶层阶段 / 最慢容器 / 功能耗时 / reset 清零。 */
class PerfMetricsReportTest {

    @BeforeEach
    @AfterEach
    void reset() {
        PerfMetrics.resetForTest();
    }

    @Test
    void emptyReportHasNoTimingSummaries() {
        assertNull(PerfMetrics.formatTickSummary());
        assertNull(PerfMetrics.formatTickPhases());
        assertNull(PerfMetrics.formatSlowContainers(5));
        assertNull(PerfMetrics.formatFunctionTimeSummary());
        assertNull(PerfMetrics.formatContainerDataTimeSummary());
    }

    @Test
    void tickSummaryReportsOursAndWindowServerMspt() {
        PerfMetrics.recordServerTick(2_000_000L, 20_000_000L);
        PerfMetrics.recordServerTick(4_000_000L, 40_000_000L);

        String line = PerfMetrics.formatTickSummary();
        assertTrue(line != null && line.startsWith("[Tick] ticks=2, window="), line);
        assertTrue(line.contains("serverMsptAvg=30.00ms"), line);
        assertTrue(line.contains("serverMsptP99=40.00ms"), line);
        assertTrue(line.contains("serverMsptMax=40.00ms"), line);
        assertTrue(line.contains("oursAvg=3.00ms"), line);
        assertTrue(line.contains("oursP99=4.00ms"), line);
        assertTrue(line.contains("oursMax=4.00ms"), line);
        assertTrue(line.contains("oursShare~=10.0%"), line);
    }

    @Test
    void tickSummaryToleratesMissingServerSamples() {
        PerfMetrics.recordServerTick(1_000_000L, 0L);

        String line = PerfMetrics.formatTickSummary();
        assertTrue(line != null && line.contains("serverMsptAvg=-"), line);
        assertTrue(line.contains("serverMsptP99=-"), line);
        assertTrue(line.contains("serverMsptMax=-"), line);
        assertTrue(line.contains("oursAvg=1.00ms"), line);
        assertTrue(line.contains("oursShare~=-"), line);
    }

    @Test
    void tickPhasesAverageAcrossWindowTicks() {
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordTickPhase("blockScan", 1_000_000L);
        PerfMetrics.recordTickPhase("blockScan", 3_000_000L);
        PerfMetrics.recordTickPhase("players", 500_000L);
        PerfMetrics.recordTickPhase("players", 500_000L);

        String line = PerfMetrics.formatTickPhases();
        assertTrue(line != null && line.startsWith("[TickPhases] avg/max per tick:"), line);
        assertTrue(line.contains("blockScan=2.00ms/3.00ms"), line);
        assertTrue(line.contains("players=500.0us/500.0us"), line);
        assertTrue(line.indexOf("blockScan") < line.indexOf("players"), "按总耗时降序: " + line);
    }

    @Test
    void slowContainersSortByTotalAndKeepLimit() {
        PerfMetrics.recordTick("a", 1_000_000L);
        PerfMetrics.recordTick("b", 3_000_000L);
        PerfMetrics.recordTick("a", 5_000_000L);
        PerfMetrics.recordTick("c", 1_000_000L);

        String line = PerfMetrics.formatSlowContainers(2);
        assertEquals("[SlowContainers] top2: a(calls=2, avg=3.00ms, max=5.00ms, total=6.00ms) "
            + "b(calls=1, avg=3.00ms, max=3.00ms, total=3.00ms)", line);
    }

    @Test
    void largeContainerTotalIsFormattedInSeconds() {
        PerfMetrics.recordTick("x", 1_200_000_000L);

        String line = PerfMetrics.formatSlowContainers(5);
        assertTrue(line != null && line.contains("total=1.20s"), line);
    }

    @Test
    void functionTimeSortsByTotalAndCountsCalls() {
        PerfMetrics.recordFunctionTime("fluid", 2_000_000L);
        PerfMetrics.recordFunctionTime("hopper", 1_000_000L);
        PerfMetrics.recordFunctionTime("hopper", 3_000_000L);
        PerfMetrics.recordContainerDataTime("redstone", 1_000_000L);

        String funcs = PerfMetrics.formatFunctionTimeSummary();
        assertTrue(funcs != null && funcs.startsWith("[FunctionTime] hopper: calls=2, avg=2.00ms, max=3.00ms, total=4.00ms"), funcs);
        assertTrue(funcs.contains("fluid: calls=1, avg=2.00ms, max=2.00ms, total=2.00ms"), funcs);
        assertEquals("[ContainerDataTime] redstone: calls=1, avg=1.00ms, max=1.00ms, total=1.00ms",
            PerfMetrics.formatContainerDataTimeSummary());
    }

    @Test
    void resetClearsNewTimings() {
        PerfMetrics.recordServerTick(1_000_000L, 20_000_000L);
        PerfMetrics.recordTickPhase("blockScan", 1_000_000L);
        PerfMetrics.recordTick("a", 1_000_000L);
        PerfMetrics.recordFunctionTime("hopper", 1_000_000L);
        PerfMetrics.recordContainerDataTime("redstone", 1_000_000L);

        PerfMetrics.resetForTest();

        assertNull(PerfMetrics.formatTickSummary());
        assertNull(PerfMetrics.formatTickPhases());
        assertNull(PerfMetrics.formatSlowContainers(5));
        assertNull(PerfMetrics.formatFunctionTimeSummary());
        assertNull(PerfMetrics.formatContainerDataTimeSummary());
    }
}
