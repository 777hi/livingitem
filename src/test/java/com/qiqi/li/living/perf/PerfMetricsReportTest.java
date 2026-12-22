package com.qiqi.li.living.perf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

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
        assertNull(PerfMetrics.formatDomainSummary());
        assertNull(PerfMetrics.formatSummary());
    }

    @Test
    void summaryCompactsKeySectionsAndDiscoveryCounts() {
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordPhase("scan", 1_000_000L);
        PerfMetrics.recordPhase("scan", 1_000_000L);
        PerfMetrics.recordPhase("func_tick", 4_000_000L);
        PerfMetrics.recordFunctionTime("living_hopper", 2_000_000L);
        PerfMetrics.recordFunctionTime("living_backpack", 1_000_000L);
        PerfMetrics.recordFunctionTime("living_fluid", 500_000L);
        PerfMetrics.recordTransferRound(true, 64, 2, false);
        PerfMetrics.recordTick("dim|pos", 5_000_000L);
        PerfMetrics.recordDiscoveryEnqueue();
        PerfMetrics.recordDiscoveryPendingRetry();
        PerfMetrics.recordDiscoveryScan(true);
        PerfMetrics.recordDiscoveryScan(false);

        String line = PerfMetrics.formatSummary();
        assertTrue(line != null && line.startsWith("[PerfSummary] phases: func_tick=2.00ms, scan=1.00ms"), line);
        assertTrue(line.contains("domains: hopper=2.00ms, backpack=1.00ms, water=500.0us"), line);
        assertTrue(!line.contains("living_"), line);
        assertTrue(!line.contains("funcs:"), line);
        assertTrue(line.contains("transfer: moved=64, successRate=100.0%, batches=2"), line);
        assertTrue(line.contains("slowest: dim|pos(max=5.00ms, total=5.00ms)"), line);
        assertTrue(line.contains("discovery: enq=1, retry=1, hit=1, noContainer=1"), line);
    }

    @Test
    void resetClearsSummaryAndDiscoveryCounters() {
        PerfMetrics.recordPhase("scan", 1_000_000L);
        PerfMetrics.recordDiscoveryEnqueue();
        assertTrue(PerfMetrics.formatSummary() != null);

        PerfMetrics.resetForTest();
        assertNull(PerfMetrics.formatSummary());

        PerfMetrics.recordDiscoveryEnqueue();
        assertEquals("[PerfSummary] discovery: enq=1, retry=0, hit=0, noContainer=0",
            PerfMetrics.formatSummary());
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
        assertNull(PerfMetrics.formatDomainSummary());
    }

    @Test
    void domainTimingsAggregateMultiFunctionDomainsAndUnknownFallback() {
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordFunctionTime("living_fluid", 1_000_000L);
        PerfMetrics.recordContainerDataTime("living_fluid", 2_000_000L);
        PerfMetrics.recordFunctionTime("living_bucket", 1_000_000L);
        PerfMetrics.addLivingItem("living_fluid", 3);
        PerfMetrics.addLivingItem("living_bucket", 2);
        PerfMetrics.recordFunctionTime("living_copper", 4_000_000L);
        PerfMetrics.recordContainerDataTime("living_redstone", 500_000L);
        PerfMetrics.recordFunctionTime("third_party_machine", 6_000_000L);
        PerfMetrics.addLivingItem("third_party_machine", 1);

        PerfSnapshot s = PerfMetrics.snapshotCurrentWindow();
        List<PerfSnapshot.DomainTimingEntry> domains = s.domainTimings();
        assertEquals(3, domains.size());

        assertEquals("other", domains.get(0).id());
        assertEquals("其他 / 未分类", domains.get(0).label());
        assertEquals(6_000_000L, domains.get(0).totalNanos());
        assertEquals(1, domains.get(0).slots());

        assertEquals("redstone", domains.get(1).id());
        assertEquals(2, domains.get(1).totalCalls());
        assertEquals(1, domains.get(1).functionCalls());
        assertEquals(1, domains.get(1).containerDataCalls());
        assertEquals(4_500_000L, domains.get(1).totalNanos());
        assertEquals(4_000_000L, domains.get(1).functionNanos());
        assertEquals(500_000L, domains.get(1).containerDataNanos());
        assertEquals(4_000_000L, domains.get(1).maxNanos());

        assertEquals("water", domains.get(2).id());
        assertEquals("活流体 / 水车", domains.get(2).label());
        assertEquals(2, domains.get(2).functionCalls());
        assertEquals(1, domains.get(2).containerDataCalls());
        assertEquals(4_000_000L, domains.get(2).totalNanos());
        assertEquals(2_000_000L, domains.get(2).functionNanos());
        assertEquals(2_000_000L, domains.get(2).containerDataNanos());
        assertEquals(5, domains.get(2).slots());

        String detail = PerfMetrics.formatDomainSummary();
        assertTrue(detail != null && detail.startsWith("[Domains] other: calls=1(func=1,data=0)"), detail);
        assertTrue(detail.contains("water: calls=3(func=2,data=1), avg=1.33ms, max=2.00ms, total=4.00ms, slots=5"), detail);
        assertTrue(detail.contains("redstone: calls=2(func=1,data=1), avg=2.25ms, max=4.00ms, total=4.50ms, slots=0"), detail);
    }

    @Test
    void snapshotCurrentWindowCapturesStructuredWindow() {
        PerfMetrics.recordServerTick(2_000_000L, 10_000_000L);
        PerfMetrics.recordServerTick(4_000_000L, 30_000_000L);
        PerfMetrics.recordTickPhase("blockScan", 1_000_000L);
        PerfMetrics.recordTickPhase("blockScan", 3_000_000L);
        PerfMetrics.recordPhase("scan", 1_000_000L);
        PerfMetrics.recordPhase("scan", 2_000_000L);
        PerfMetrics.recordTick("dim|stone(1)", 5_000_000L);
        PerfMetrics.addLivingItem("living_hopper", 3);
        PerfMetrics.recordFunctionTime("living_hopper", 2_000_000L);
        PerfMetrics.recordFunctionTime("living_hopper", 4_000_000L);
        PerfMetrics.recordContainerDataTime("living_redstone", 1_500_000L);
        PerfMetrics.recordTransferRound(true, 16, 2, false);
        PerfMetrics.recordTransferReason("empty_destination");
        PerfMetrics.updateCacheSize(7);
        PerfMetrics.recordCacheSelfClean();
        PerfMetrics.recordDiscoveryEnqueue();
        PerfMetrics.recordSnapshotRebuild();
        PerfMetrics.recordSnapshotHit();
        PerfMetrics.recordIdleSuffixSkip();
        PerfMetrics.recordSuperExplosion(true, false, 0);
        PerfMetrics.recordSuperExplosion(false, true, 0);

        PerfSnapshot s = PerfMetrics.snapshotCurrentWindow();
        assertTrue(s.partial());
        assertEquals(2, s.ticks());
        assertEquals(3_000_000L, s.oursAvgNanos());
        assertEquals(20_000_000L, s.serverAvgNanos());
        assertEquals(15.0, s.oursSharePercent(), 0.001);

        assertEquals(1, s.tickPhases().size());
        assertEquals("blockScan", s.tickPhases().get(0).name());
        assertEquals(2_000_000L, s.tickPhases().get(0).avgNanos());
        assertEquals(3_000_000L, s.tickPhases().get(0).maxNanos());

        assertEquals(1, s.containerPhases().size());
        assertEquals(2, s.containerPhases().get(0).calls());
        assertEquals(1_500_000L, s.containerPhases().get(0).avgNanos());

        assertEquals("living_hopper", s.livingItems().get(0).name());
        assertEquals(3, s.livingItems().get(0).count());
        assertEquals(2, s.functionTimings().get(0).calls());
        assertEquals(3_000_000L, s.functionTimings().get(0).avgNanos());
        assertEquals(6_000_000L, s.functionTimings().get(0).totalNanos());
        assertEquals("living_redstone", s.containerDataTimings().get(0).name());
        assertEquals(2, s.domainTimings().size());
        assertEquals("hopper", s.domainTimings().get(0).id());
        assertEquals(6_000_000L, s.domainTimings().get(0).totalNanos());
        assertEquals(3, s.domainTimings().get(0).slots());
        assertEquals("redstone", s.domainTimings().get(1).id());
        assertEquals(1_500_000L, s.domainTimings().get(1).totalNanos());
        assertEquals("dim|stone(1)", s.slowContainers().get(0).name());
        assertEquals(1, s.containerTrackedCount());

        assertEquals(1, s.transfer().success());
        assertEquals(16, s.transfer().moved());
        assertEquals(2, s.transfer().batches());
        assertEquals(8.0, s.transfer().avgBatch(), 0.001);
        assertEquals(100.0, s.transfer().successRate(), 0.001);
        assertEquals("empty_destination", s.transfer().reasons().get(0).name());

        assertEquals(7, s.cache().currentSize());
        assertEquals(1, s.cache().selfCleanRemoves());
        assertEquals(1, s.cache().snapshotRebuilds());
        assertEquals(1, s.cache().snapshotHits());
        assertEquals(1, s.cache().idleSkips());
        assertEquals(1, s.cache().discoveryEnqueued());
        assertEquals(2, s.tnt().applications());
        assertEquals(1, s.tnt().contentChanged());
        assertEquals(1, s.tnt().heightmapOnly());
        assertEquals(1, s.tnt().skippedLightRefreshes());
    }

    @Test
    void blockScanPhasesAreSnapshottedAndReset() {
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordServerTick(1_000_000L, 0L);
        PerfMetrics.recordBlockScanPhase("maintain", 100_000L);
        PerfMetrics.recordBlockScanPhase("maintain", 300_000L);
        PerfMetrics.recordBlockScanPhase("capability", 500_000L);
        PerfMetrics.recordBlockScanPhase("container_total", 2_000_000L);
        PerfMetrics.recordBlockScanPhase("container_total", 4_000_000L);
        PerfMetrics.recordBlockScanPhase("func_tick", -1L);

        PerfSnapshot s = PerfMetrics.snapshotCurrentWindow();
        assertEquals(4, s.blockScanPhases().size());
        PerfSnapshot.TimingEntry container = s.blockScanPhases().get(0);
        assertEquals("container_total", container.name());
        assertEquals(2, container.calls());
        assertEquals(3_000_000L, container.avgNanos());
        assertEquals(4_000_000L, container.maxNanos());
        assertEquals(6_000_000L, container.totalNanos());
        assertEquals("capability", s.blockScanPhases().get(1).name());
        assertEquals("maintain", s.blockScanPhases().get(2).name());
        assertEquals(2, s.blockScanPhases().get(2).calls());
        assertEquals(200_000L, s.blockScanPhases().get(2).avgNanos());
        assertEquals(300_000L, s.blockScanPhases().get(2).maxNanos());
        assertEquals(400_000L, s.blockScanPhases().get(2).totalNanos());
        assertEquals("func_tick", s.blockScanPhases().get(3).name());
        assertEquals(0L, s.blockScanPhases().get(3).totalNanos());

        PerfMetrics.resetForTest();
        assertTrue(PerfMetrics.snapshotCurrentWindow().blockScanPhases().isEmpty());
    }

    @Test
    void printReportStoresHistoryAndKeepsItAfterWindowReset() {
        PerfMetrics.recordServerTick(1_000_000L, 10_000_000L);
        PerfMetrics.recordTick("dim|stone(1)", 2_000_000L);

        PerfMetrics.printReport();

        List<PerfSnapshot> history = PerfMetrics.recentSnapshots();
        assertEquals(1, history.size());
        assertFalse(history.get(0).partial());
        assertEquals(1, history.get(0).ticks());
        assertEquals(0, PerfMetrics.snapshotCurrentWindow().ticks());

        PerfMetrics.resetForTest();
        assertTrue(PerfMetrics.recentSnapshots().isEmpty());
    }
}
