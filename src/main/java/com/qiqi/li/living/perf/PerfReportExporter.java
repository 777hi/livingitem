package com.qiqi.li.living.perf;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 离线性能报告导出器：把 {@link PerfSnapshot} 列表渲染为单文件 HTML（CSS / JS / JSON 全部内嵌）。
 *
 * <p>不启动 HTTP 服务、不访问网络、不解析日志；模板资源位于 {@code /assets/living_item/perf/}。
 * 页面面向玩家：中文标签、趋势图、窗口切换、耗时拆解与传输原因；页内同时保留 JSON 供脚本/AI 读取。</p>
 */
public final class PerfReportExporter {

    private static final String RESOURCE_ROOT = "/assets/living_item/perf/";
    private static final DateTimeFormatter FILE_TIME =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private PerfReportExporter() {}

    /**
     * 导出到指定目录，文件名形如 {@code livingitem-perf-20261221-163600.html}。
     * 调用方负责在服务端线程执行并决定目录（命令用 {@code logs/living_item/perf}）。
     */
    public static Path exportHtml(Path directory, List<PerfSnapshot> snapshots, long nowMs) throws IOException {
        Files.createDirectories(directory);
        String name = "livingitem-perf-" + FILE_TIME.format(
            LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), ZoneId.systemDefault())) + ".html";
        Path file = directory.resolve(name);
        Files.writeString(file, renderHtml(snapshots, nowMs), StandardCharsets.UTF_8);
        return file;
    }

    /** 渲染完整单文件 HTML（测试与命令共用入口）。 */
    public static String renderHtml(List<PerfSnapshot> snapshots) {
        return renderHtml(snapshots, System.currentTimeMillis());
    }

    static String renderHtml(List<PerfSnapshot> snapshots, long generatedAtMs) {
        String html = readResource("report.html");
        html = html.replace("/*__PERF_REPORT_CSS__*/", readResource("report.css"));
        html = html.replace("/*__PERF_REPORT_JS__*/", readResource("report.js"));
        // 数据最后替换：此时不会再把 JSON 内容当成模板占位符扫描。
        html = html.replace("__PERF_REPORT_DATA__", renderJson(snapshots, generatedAtMs));
        return html;
    }

    /** 生成页面内嵌的 JSON（快照列表 + 导出元信息）。 */
    static String renderJson(List<PerfSnapshot> snapshots, long generatedAtMs) {
        JsonObject root = new JsonObject();
        root.addProperty("generatedAtMs", generatedAtMs);
        root.addProperty("historyLimit", PerfMetrics.HISTORY_LIMIT);
        root.add("captureContext", captureContextJson(snapshots));
        JsonArray catalog = new JsonArray();
        for (PerfDomainCatalog.Domain domain : PerfDomainCatalog.all()) {
            JsonObject d = new JsonObject();
            d.addProperty("id", domain.id());
            d.addProperty("label", domain.label());
            JsonArray functions = new JsonArray();
            for (String functionId : domain.functionIds()) functions.add(functionId);
            d.add("functions", functions);
            catalog.add(d);
        }
        root.add("domainCatalog", catalog);
        JsonArray arr = new JsonArray();
        for (PerfSnapshot snapshot : snapshots) {
            arr.add(toJson(snapshot));
        }
        root.add("snapshots", arr);
        Gson gson = new GsonBuilder().serializeNulls().create();
        return gson.toJson(root)
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")
            .replace("&", "\\u0026")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029");
    }

    /** 导出时的采集上下文：已结算 / 进行中窗口数，以及当前 JVM 上的诊断开关。 */
    private static JsonObject captureContextJson(List<PerfSnapshot> snapshots) {
        JsonObject ctx = new JsonObject();
        int inProgress = 0;
        for (PerfSnapshot snapshot : snapshots) {
            if (snapshot.partial()) inProgress++;
        }
        ctx.addProperty("settledWindows", snapshots.size() - inProgress);
        ctx.addProperty("inProgressWindows", inProgress);
        JsonObject flags = new JsonObject();
        flags.addProperty("perfDetail", Boolean.getBoolean("livingitem.perf.detail"));
        flags.addProperty("debugDiscovery", Boolean.getBoolean("livingitem.debug.discovery"));
        flags.addProperty("debugStress", Boolean.getBoolean("livingitem.debug.stress"));
        flags.addProperty("debugSensing", Boolean.getBoolean("livingitem.debug.sensing"));
        ctx.add("flags", flags);
        return ctx;
    }

    private static JsonObject toJson(PerfSnapshot s) {
        JsonObject o = new JsonObject();
        o.addProperty("capturedAtMs", s.capturedAtMs());
        o.addProperty("windowMs", s.windowMs());
        o.addProperty("partial", s.partial());
        o.addProperty("ticks", s.ticks());
        o.addProperty("tps", s.tps());
        o.addProperty("oursAvgNanos", s.oursAvgNanos());
        o.addProperty("oursP99Nanos", s.oursP99Nanos());
        o.addProperty("oursMaxNanos", s.oursMaxNanos());
        o.addProperty("hasServerMspt", s.hasServerMspt());
        o.addProperty("serverAvgNanos", s.serverAvgNanos());
        o.addProperty("serverP99Nanos", s.serverP99Nanos());
        o.addProperty("serverMaxNanos", s.serverMaxNanos());
        if (Double.isNaN(s.oursSharePercent())) {
            o.add("oursSharePercent", JsonNull.INSTANCE);
        } else {
            o.addProperty("oursSharePercent", s.oursSharePercent());
        }
        o.addProperty("containerCalls", s.containerCalls());
        o.addProperty("containerTotalNanos", s.containerTotalNanos());
        o.addProperty("containerAvgNanos", s.containerAvgNanos());
        o.addProperty("containerP99Nanos", s.containerP99Nanos());
        o.addProperty("containerMaxNanos", s.containerMaxNanos());
        o.addProperty("containerOver5ms", s.containerOver5ms());
        o.addProperty("containerTrackedCount", s.containerTrackedCount());
        o.add("livingItems", countsJson(s.livingItems()));
        o.add("tickPhases", phasesJson(s.tickPhases()));
        o.add("containerPhases", phasesJson(s.containerPhases()));
        o.add("blockScanPhases", timingsJson(s.blockScanPhases()));
        o.add("functionTimings", timingsJson(s.functionTimings()));
        o.add("containerDataTimings", timingsJson(s.containerDataTimings()));
        o.add("domainTimings", domainTimingsJson(s.domainTimings()));
        o.add("slowContainers", timingsJson(s.slowContainers()));

        JsonObject transfer = new JsonObject();
        PerfSnapshot.TransferInfo t = s.transfer();
        transfer.addProperty("success", t.success());
        transfer.addProperty("fail", t.fail());
        transfer.addProperty("moved", t.moved());
        transfer.addProperty("batches", t.batches());
        transfer.addProperty("maxBatches", t.maxBatches());
        transfer.addProperty("capTruncatedRounds", t.capTruncatedRounds());
        transfer.addProperty("avgBatch", t.avgBatch());
        transfer.addProperty("successRate", t.successRate());
        transfer.add("reasons", countsJson(t.reasons()));
        o.add("transfer", transfer);

        JsonObject cache = new JsonObject();
        PerfSnapshot.CacheInfo c = s.cache();
        cache.addProperty("currentSize", c.currentSize());
        cache.addProperty("selfCleanRemoves", c.selfCleanRemoves());
        cache.addProperty("snapshotRebuilds", c.snapshotRebuilds());
        cache.addProperty("snapshotHits", c.snapshotHits());
        cache.addProperty("idleSkips", c.idleSkips());
        cache.addProperty("discoveryEnqueued", c.discoveryEnqueued());
        cache.addProperty("discoveryPendingRetries", c.discoveryPendingRetries());
        cache.addProperty("discoveryHits", c.discoveryHits());
        cache.addProperty("discoveryNoContainer", c.discoveryNoContainer());
        o.add("cache", cache);

        JsonObject tnt = new JsonObject();
        PerfSnapshot.TntInfo x = s.tnt();
        tnt.addProperty("applications", x.applications());
        tnt.addProperty("contentChanged", x.contentChanged());
        tnt.addProperty("metadataOnly", x.metadataOnly());
        tnt.addProperty("heightmapOnly", x.heightmapOnly());
        tnt.addProperty("noOp", x.noOp());
        tnt.addProperty("pendingBlockEntitiesCleared", x.pendingBlockEntitiesCleared());
        tnt.addProperty("skippedChunkPackets", x.skippedChunkPackets());
        tnt.addProperty("skippedLightRefreshes", x.skippedLightRefreshes());
        o.add("tnt", tnt);
        return o;
    }

    private static JsonArray countsJson(List<PerfSnapshot.CountEntry> entries) {
        JsonArray arr = new JsonArray();
        for (PerfSnapshot.CountEntry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("name", e.name());
            o.addProperty("count", e.count());
            arr.add(o);
        }
        return arr;
    }

    private static JsonArray phasesJson(List<PerfSnapshot.PhaseEntry> entries) {
        JsonArray arr = new JsonArray();
        for (PerfSnapshot.PhaseEntry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("name", e.name());
            o.addProperty("calls", e.calls());
            o.addProperty("avgNanos", e.avgNanos());
            o.addProperty("maxNanos", e.maxNanos());
            arr.add(o);
        }
        return arr;
    }

    private static JsonArray timingsJson(List<PerfSnapshot.TimingEntry> entries) {
        JsonArray arr = new JsonArray();
        for (PerfSnapshot.TimingEntry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("name", e.name());
            o.addProperty("calls", e.calls());
            o.addProperty("avgNanos", e.avgNanos());
            o.addProperty("maxNanos", e.maxNanos());
            o.addProperty("totalNanos", e.totalNanos());
            arr.add(o);
        }
        return arr;
    }

    private static JsonArray domainTimingsJson(List<PerfSnapshot.DomainTimingEntry> entries) {
        JsonArray arr = new JsonArray();
        for (PerfSnapshot.DomainTimingEntry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("id", e.id());
            o.addProperty("label", e.label());
            o.addProperty("functionCalls", e.functionCalls());
            o.addProperty("containerDataCalls", e.containerDataCalls());
            o.addProperty("totalCalls", e.totalCalls());
            o.addProperty("functionNanos", e.functionNanos());
            o.addProperty("containerDataNanos", e.containerDataNanos());
            o.addProperty("totalNanos", e.totalNanos());
            o.addProperty("maxNanos", e.maxNanos());
            o.addProperty("slots", e.slots());
            arr.add(o);
        }
        return arr;
    }

    private static String readResource(String name) {
        String resource = RESOURCE_ROOT + name;
        try (InputStream in = PerfReportExporter.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("缺少性能报告模板资源: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("读取性能报告模板失败: " + resource, e);
        }
    }
}