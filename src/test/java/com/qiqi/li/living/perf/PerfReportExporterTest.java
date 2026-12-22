package com.qiqi.li.living.perf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** 离线性能报告导出：JSON 字段 / HTML 占位符替换 / 数据安全转义 / 文件落盘。 */
class PerfReportExporterTest {

    @BeforeEach
    @AfterEach
    void reset() {
        PerfMetrics.resetForTest();
    }

    @Test
    void renderJsonSerializesSnapshotAndEscapesScriptTag() {
        PerfMetrics.recordServerTick(2_000_000L, 20_000_000L);
        PerfMetrics.recordTick("</script><b>x</b>", 3_000_000L);
        PerfMetrics.recordFunctionTime("living_hopper", 1_000_000L);
        PerfMetrics.recordBlockScanPhase("container_total", 4_000_000L);
        PerfMetrics.recordBlockScanPhase("func_tick", 1_000_000L);
        PerfMetrics.recordTransferRound(true, 8, 1, false);

        PerfSnapshot snapshot = PerfMetrics.snapshotCurrentWindow();
        String json = PerfReportExporter.renderJson(List.of(snapshot), 123456789L);

        assertFalse(json.contains("</script>"));
        assertTrue(json.contains("\\u003c/script\\u003e"), json);
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        assertEquals(123456789L, root.get("generatedAtMs").getAsLong());
        JsonArray arr = root.getAsJsonArray("snapshots");
        assertEquals(1, arr.size());
        JsonObject snap = arr.get(0).getAsJsonObject();
        assertEquals(true, snap.get("partial").getAsBoolean());
        assertEquals(2_000_000L, snap.get("oursAvgNanos").getAsLong());
        assertEquals("living_hopper",
            snap.getAsJsonArray("functionTimings").get(0).getAsJsonObject().get("name").getAsString());
        JsonObject domain = snap.getAsJsonArray("domainTimings").get(0).getAsJsonObject();
        assertEquals("hopper", domain.get("id").getAsString());
        assertEquals("活漏斗", domain.get("label").getAsString());
        assertEquals(1_000_000L, domain.get("totalNanos").getAsLong());
        JsonArray blockPhases = snap.getAsJsonArray("blockScanPhases");
        assertEquals(2, blockPhases.size());
        JsonObject containerPhase = blockPhases.get(0).getAsJsonObject();
        assertEquals("container_total", containerPhase.get("name").getAsString());
        assertEquals(4_000_000L, containerPhase.get("totalNanos").getAsLong());
        assertEquals("func_tick", blockPhases.get(1).getAsJsonObject().get("name").getAsString());
        JsonArray catalog = root.getAsJsonArray("domainCatalog");
        assertEquals(23, catalog.size());
        assertEquals("backpack", catalog.get(0).getAsJsonObject().get("id").getAsString());
        assertEquals("other", catalog.get(22).getAsJsonObject().get("id").getAsString());
        JsonObject context = root.getAsJsonObject("captureContext");
        assertEquals(0, context.get("settledWindows").getAsInt());
        assertEquals(1, context.get("inProgressWindows").getAsInt());
        JsonObject flags = context.getAsJsonObject("flags");
        assertTrue(flags.has("perfDetail"));
        assertTrue(flags.has("debugDiscovery"));
        assertTrue(flags.has("debugStress"));
        assertTrue(flags.has("debugSensing"));
        assertEquals("</script><b>x</b>",
            snap.getAsJsonArray("slowContainers").get(0).getAsJsonObject().get("name").getAsString());
    }

    @Test
    void captureContextReflectsDiagnosticSystemProperties() {
        String previous = System.getProperty("livingitem.perf.detail");
        try {
            System.setProperty("livingitem.perf.detail", "true");
            String json = PerfReportExporter.renderJson(List.of(), 42L);
            JsonObject flags = JsonParser.parseString(json).getAsJsonObject()
                .getAsJsonObject("captureContext").getAsJsonObject("flags");
            assertEquals(true, flags.get("perfDetail").getAsBoolean());
        } finally {
            if (previous == null) System.clearProperty("livingitem.perf.detail");
            else System.setProperty("livingitem.perf.detail", previous);
        }
    }

    @Test
    void renderHtmlIsSelfContainedAndReplacesAllPlaceholders() {
        PerfMetrics.recordServerTick(1_000_000L, 10_000_000L);
        String html = PerfReportExporter.renderHtml(
            List.of(PerfMetrics.snapshotCurrentWindow()), 42L);

        assertTrue(html.startsWith("<!DOCTYPE html>"));
        assertTrue(html.contains("活物品性能报告"));
        assertTrue(html.contains("id=\"chartLoad\""));
        assertTrue(html.contains("id=\"domainTable\""));
        assertTrue(html.contains("id=\"captureContext\""));
        assertTrue(html.contains("id=\"blockScanPhases\""));
        assertTrue(html.contains("blockScan 拆解"));
        assertTrue(html.contains("\"blockScanPhases\""));
        assertTrue(html.contains("\"captureContext\""));
        assertTrue(html.contains("活物品槽位次分布"));
        assertTrue(html.contains("槽位次"));
        assertTrue(html.contains("\"generatedAtMs\":42"));
        assertFalse(html.contains("/*__PERF_REPORT_CSS__*/"));
        assertFalse(html.contains("/*__PERF_REPORT_JS__*/"));
        assertFalse(html.contains("__PERF_REPORT_DATA__"));
    }

    @Test
    void renderHtmlWithEmptySnapshotsStillBuildsPage() {
        String html = PerfReportExporter.renderHtml(List.of(), 42L);

        assertTrue(html.contains("\"snapshots\":[]"));
        assertFalse(html.contains("__PERF_REPORT_DATA__"));
    }

    @Test
    void exportHtmlWritesFileUnderDirectory(@TempDir Path tempDir) throws Exception {
        PerfMetrics.recordServerTick(1_000_000L, 10_000_000L);
        PerfSnapshot snapshot = PerfMetrics.snapshotCurrentWindow();
        Path dir = tempDir.resolve("nested").resolve("perf");

        Path file = PerfReportExporter.exportHtml(dir, List.of(snapshot), 1_800_000_000_000L);

        assertTrue(Files.exists(file));
        assertEquals(dir.toAbsolutePath(), file.toAbsolutePath().getParent());
        String name = file.getFileName().toString();
        assertTrue(name.startsWith("livingitem-perf-") && name.endsWith(".html"), name);
        assertTrue(Files.readString(file).contains("活物品性能报告"));
    }
}