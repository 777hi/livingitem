import me.lucko.spark.proto.SparkSamplerProtos.SamplerData;
import me.lucko.spark.proto.SparkSamplerProtos.StackTraceNode;
import me.lucko.spark.proto.SparkSamplerProtos.ThreadNode;

import java.io.FileInputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Spark .sparkprofile（protobuf SamplerData）摘要工具；由 tools/spark_digest.py 自动找 spark jar 后运行。 */
public final class SparkDigest {

    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault());
    private static final String DEFAULT_FOCUS = "living_item|com\\.qiqi\\.li";

    private SparkDigest() {}

    private static final class Options {
        String path;
        String threadName;
        int top = 25;
        String focus = DEFAULT_FOCUS;
        String children;
        String paths;
        Pattern focusPattern;
        Pattern childrenPattern;
        Pattern pathsPattern;
        int depth = 8;
        boolean perWindow;
        int packages = 15;
    }

    private static final class Frame {
        String cls;
        String method;
        int line;
        double[] times;
        double[] self;
        int[] refs;

        String label() {
            return cls + "#" + method + ":" + line;
        }

        String methodKey() {
            return cls + "#" + method;
        }
    }

    public static void main(String[] args) throws Exception {
        Options options;
        try {
            options = parseArgs(args);
        } catch (IllegalArgumentException e) {
            System.err.println("[SparkDigest] " + e.getMessage());
            printUsage(System.err);
            System.exit(2);
            return;
        }
        if (options == null) {
            printUsage(System.out);
            return;
        }
        Path file = Path.of(options.path);
        if (!Files.isRegularFile(file)) {
            System.err.println("[SparkDigest] 找不到 sparkprofile 文件: " + options.path);
            System.exit(2);
            return;
        }
        SamplerData data;
        try (var in = new FileInputStream(file.toFile())) {
            data = SamplerData.parseFrom(in);
        } catch (Exception e) {
            System.err.println("[SparkDigest] 解析 sparkprofile 失败: " + e.getMessage());
            System.exit(1);
            return;
        }

        var md = data.getMetadata();
        long spanMs = Math.max(0L, md.getEndTime() - md.getStartTime());
        System.out.println("=== SPARK PROFILE ===");
        System.out.println("文件: " + file.toAbsolutePath().normalize());
        System.out.println("时间: " + fmtTime(md.getStartTime()) + " ~ " + fmtTime(md.getEndTime())
            + " (" + fmt2(spanMs / 1000.0) + "s) · 采样间隔 " + md.getInterval() + "µs"
            + " · ticks=" + md.getNumberOfTicks()
            + " · mode=" + md.getSamplerMode() + " · engine=" + md.getSamplerEngine());
        System.out.println("窗口数=" + data.getTimeWindowsCount() + " · 线程数=" + data.getThreadsCount());

        List<Integer> statKeys = new ArrayList<>(data.getTimeWindowStatisticsMap().keySet());
        Collections.sort(statKeys);
        for (int key : statKeys) {
            var w = data.getTimeWindowStatisticsOrThrow(key);
            System.out.printf(Locale.ROOT,
                " WINDOW id=%d ticks=%d msptMedian=%.2f msptMax=%.2f start=%s end=%s chunks=%d entities=%d tileEntities=%d%n",
                key, w.getTicks(), w.getMsptMedian(), w.getMsptMax(),
                fmtTime(w.getStartTime()), fmtTime(w.getEndTime()),
                w.getChunks(), w.getEntities(), w.getTileEntities());
        }
        if (data.getThreadsCount() == 0) {
            System.out.println("（profile 没有线程数据）");
            return;
        }
        if (options.threadName != null) {
            for (int i = 0; i < data.getThreadsCount(); i++) {
                System.out.println(" THREAD " + data.getThreads(i).getName()
                    + " children=" + data.getThreads(i).getChildrenCount());
            }
        } else {
            System.out.println(" THREAD " + data.getThreads(0).getName()
                + " children=" + data.getThreads(0).getChildrenCount());
        }

        ThreadNode thread = selectThread(data, options.threadName);
        if (thread == null) {
            System.err.println("[SparkDigest] 找不到线程: " + options.threadName);
            System.exit(2);
            return;
        }
        System.out.println("分析线程: " + thread.getName());

        int windowCount = Math.max(1, data.getTimeWindowsCount());
        int[] windowIds = new int[windowCount];
        Arrays.fill(windowIds, -1);
        for (int i = 0; i < data.getTimeWindowsCount(); i++) windowIds[i] = data.getTimeWindows(i);
        double[] rootTimes = toFixedArray(thread.getTimesList(), windowCount);
        System.out.println("根采样耗时: total=" + fmt2(sum(rootTimes)) + "ms"
            + " perW=" + fmtArray(rootTimes) + " windows=" + Arrays.toString(windowIds));

        List<Frame> frames = new ArrayList<>(thread.getChildrenCount());
        for (int i = 0; i < thread.getChildrenCount(); i++) {
            StackTraceNode n = thread.getChildren(i);
            Frame f = new Frame();
            f.cls = n.getClassName();
            f.method = n.getMethodName();
            f.line = n.getLineNumber();
            f.times = toFixedArray(n.getTimesList(), windowCount);
            f.refs = toInts(n.getChildrenRefsList());
            frames.add(f);
        }
        double[][] childSum = new double[frames.size()][windowCount];
        for (int i = 0; i < frames.size(); i++) {
            Frame f = frames.get(i);
            for (int r : f.refs) {
                if (r < 0 || r >= frames.size()) continue;
                add(childSum[i], frames.get(r).times);
            }
        }
        for (int i = 0; i < frames.size(); i++) {
            Frame f = frames.get(i);
            f.self = new double[windowCount];
            for (int w = 0; w < windowCount; w++) {
                f.self[w] = Math.max(0.0, f.times[w] - childSum[i][w]);
            }
        }
        if (frames.isEmpty()) {
            System.out.println("（线程下没有调用帧）");
            return;
        }

        double rootTotal = sum(rootTimes);
        System.out.println("说明: 时间为采样累计毫秒（ms）；百分比相对根采样总耗时；只看百分比容易误判，结论请同时看绝对 ms。");
        printTop("TOP INCLUSIVE (all windows)", frames, options.top, -1, false, rootTotal);
        printTop("TOP SELF (all windows)", frames, options.top, -1, true, rootTotal);

        if (options.focusPattern != null) {
            printFocus(frames, options.focusPattern, windowCount, options.top);
        }
        if (options.packages > 0) {
            printPackages(frames, windowCount, options.packages);
        }
        if (options.childrenPattern != null) {
            printChildren(frames, options.childrenPattern, windowCount, options.top);
        }
        if (options.pathsPattern != null) {
            printPaths(frames, options.pathsPattern, windowCount, options.depth, options.top);
        }
        if (options.perWindow) {
            for (int w = 0; w < windowCount; w++) {
                System.out.println("\n=== WINDOW " + w + " id=" + windowIds[w]
                    + " root=" + fmt2(rootTimes[w]) + "ms ===");
                printTop("top inclusive", frames, Math.min(15, options.top), w, false, rootTimes[w]);
                printTop("top self", frames, Math.min(10, options.top), w, true, rootTimes[w]);
            }
        }
    }

    private static Options parseArgs(String[] args) {
        if (args.length == 0) throw new IllegalArgumentException("缺少 sparkprofile 路径");
        Options o = new Options();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("-h".equals(arg) || "--help".equals(arg)) return null;
            if (!arg.startsWith("--")) {
                if (o.path != null) throw new IllegalArgumentException("多余参数: " + arg);
                o.path = arg;
                continue;
            }
            switch (arg) {
                case "--thread" -> o.threadName = nextValue(args, ++i, arg);
                case "--top" -> o.top = parsePositiveInt(nextValue(args, ++i, arg), arg);
                case "--focus" -> o.focus = nextValue(args, ++i, arg);
                case "--children" -> o.children = nextValue(args, ++i, arg);
                case "--paths" -> o.paths = nextValue(args, ++i, arg);
                case "--depth" -> o.depth = parsePositiveInt(nextValue(args, ++i, arg), arg);
                case "--per-window" -> o.perWindow = true;
                case "--packages" -> o.packages = parseInt(nextValue(args, ++i, arg), arg);
                default -> throw new IllegalArgumentException("未知选项: " + arg);
            }
        }
        if (o.path == null) throw new IllegalArgumentException("缺少 sparkprofile 路径");
        if (o.packages < 0) throw new IllegalArgumentException("--packages 不能小于 0");
        if (o.focus != null && !o.focus.isBlank()) o.focusPattern = compilePattern(o.focus, "--focus");
        if (o.children != null) o.childrenPattern = compilePattern(o.children, "--children");
        if (o.paths != null) o.pathsPattern = compilePattern(o.paths, "--paths");
        return o;
    }

    private static String nextValue(String[] args, int index, String option) {
        if (index >= args.length) throw new IllegalArgumentException(option + " 缺少参数");
        return args[index];
    }

    private static int parseInt(String value, String option) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(option + " 需要整数: " + value);
        }
    }

    private static int parsePositiveInt(String value, String option) {
        int n = parseInt(value, option);
        if (n <= 0) throw new IllegalArgumentException(option + " 需要正整数: " + value);
        return n;
    }

    private static Pattern compilePattern(String regex, String option) {
        try {
            return Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException(option + " 正则无效: " + e.getMessage());
        }
    }

    private static ThreadNode selectThread(SamplerData data, String requested) {
        if (requested != null) {
            for (int i = 0; i < data.getThreadsCount(); i++) {
                if (data.getThreads(i).getName().equals(requested)) return data.getThreads(i);
            }
            return null;
        }
        for (int i = 0; i < data.getThreadsCount(); i++) {
            if ("Server thread".equals(data.getThreads(i).getName())) return data.getThreads(i);
        }
        return data.getThreads(0);
    }

    private static void printTop(String title, List<Frame> frames, int top, int window, boolean self, double denom) {
        System.out.println("\n=== " + title + " ===");
        List<Frame> sorted = new ArrayList<>(frames);
        sorted.sort((a, b) -> Double.compare(score(b, window, self), score(a, window, self)));
        int printed = 0;
        for (Frame f : sorted) {
            double value = score(f, window, self);
            if (value <= 0 || printed >= top) break;
            double pct = denom > 0 ? value / denom * 100.0 : 0.0;
            System.out.printf(Locale.ROOT, " %6.2f%% %9.2f ms  %s%n", pct, value, f.label());
            printed++;
        }
        if (printed == 0) System.out.println(" （无数据）");
    }

    private static double score(Frame f, int window, boolean self) {
        double[] values = self ? f.self : f.times;
        return window < 0 ? sum(values) : values[window];
    }

    private static void printFocus(List<Frame> frames, Pattern pattern, int windowCount, int top) {
        System.out.println("\n=== FOCUS FRAMES (" + pattern.pattern() + ") ===");
        Map<String, double[]> inc = new LinkedHashMap<>();
        Map<String, double[]> self = new LinkedHashMap<>();
        for (Frame f : frames) {
            if (!pattern.matcher(f.methodKey()).find()) continue;
            String key = f.methodKey();
            add(inc.computeIfAbsent(key, k -> new double[windowCount]), f.times);
            add(self.computeIfAbsent(key, k -> new double[windowCount]), f.self);
        }
        if (inc.isEmpty()) {
            System.out.println(" （无匹配帧；可用 --focus 更换正则）");
            return;
        }
        List<String> keys = new ArrayList<>(inc.keySet());
        keys.sort((a, b) -> Double.compare(sum(inc.get(b)), sum(inc.get(a))));
        int count = 0;
        for (String key : keys) {
            if (count >= top) break;
            double[] a = inc.get(key);
            double[] s = self.get(key);
            System.out.printf(Locale.ROOT, " inc=%9.2fms self=%9.2fms  %s  perW=%s%n",
                sum(a), sum(s), key, fmtArray(a));
            count++;
        }
    }

    private static void printPackages(List<Frame> frames, int windowCount, int top) {
        System.out.println("\n=== PACKAGES (self, all windows) ===");
        Map<String, double[]> pkg = new LinkedHashMap<>();
        for (Frame f : frames) {
            add(pkg.computeIfAbsent(packageKey(f.cls), k -> new double[windowCount]), f.self);
        }
        List<Map.Entry<String, double[]>> list = new ArrayList<>(pkg.entrySet());
        list.sort((a, b) -> Double.compare(sum(b.getValue()), sum(a.getValue())));
        int count = 0;
        for (var e : list) {
            if (count >= top) break;
            System.out.printf(Locale.ROOT, " %9.2fms  %-55s perW=%s%n",
                sum(e.getValue()), e.getKey(), fmtArray(e.getValue()));
            count++;
        }
    }

    private static void printChildren(List<Frame> frames, Pattern pattern, int windowCount, int top) {
        System.out.println("\n=== CHILDREN OF /" + pattern.pattern() + "/ ===");
        Map<String, double[]> agg = new LinkedHashMap<>();
        double[] parentTotals = new double[windowCount];
        int matches = 0;
        for (Frame f : frames) {
            if (!pattern.matcher(f.methodKey()).find()) continue;
            matches++;
            add(parentTotals, f.times);
            for (int r : f.refs) {
                if (r < 0 || r >= frames.size()) continue;
                Frame child = frames.get(r);
                add(agg.computeIfAbsent(child.methodKey(), k -> new double[windowCount]), child.times);
            }
        }
        System.out.println(" matches=" + matches + " parentTotal=" + fmt2(sum(parentTotals)) + "ms"
            + " perW=" + fmtArray(parentTotals));
        if (agg.isEmpty()) {
            System.out.println(" （没有匹配帧或匹配帧无子调用）");
            return;
        }
        List<Map.Entry<String, double[]>> list = new ArrayList<>(agg.entrySet());
        list.sort((a, b) -> Double.compare(sum(b.getValue()), sum(a.getValue())));
        int count = 0;
        for (var e : list) {
            if (count >= top) break;
            System.out.printf(Locale.ROOT, " %9.2fms  %s  perW=%s%n",
                sum(e.getValue()), e.getKey(), fmtArray(e.getValue()));
            count++;
        }
    }

    private static void printPaths(List<Frame> frames, Pattern pattern, int windowCount, int depth, int top) {
        System.out.println("\n=== PATHS OF /" + pattern.pattern() + "/ ===");
        int n = frames.size();
        int[] parent = new int[n];
        Arrays.fill(parent, -1);
        for (int i = 0; i < n; i++) {
            for (int r : frames.get(i).refs) {
                if (r >= 0 && r < n) parent[r] = i;
            }
        }
        Map<String, double[]> agg = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            Frame f = frames.get(i);
            if (!pattern.matcher(f.label()).find()) continue;
            List<String> chain = new ArrayList<>();
            int cur = i;
            int guard = 0;
            while (cur >= 0 && guard++ < 128) {
                chain.add(frames.get(cur).label());
                cur = parent[cur];
            }
            int to = Math.min(depth, chain.size());
            String key = String.join(" <- ", chain.subList(0, to));
            add(agg.computeIfAbsent(key, k -> new double[windowCount]), f.times);
        }
        if (agg.isEmpty()) {
            System.out.println(" （无匹配帧）");
            return;
        }
        List<Map.Entry<String, double[]>> list = new ArrayList<>(agg.entrySet());
        list.sort((a, b) -> Double.compare(sum(b.getValue()), sum(a.getValue())));
        int count = 0;
        for (var e : list) {
            if (count >= top) break;
            System.out.printf(Locale.ROOT, " %9.2fms  %s  perW=%s%n",
                sum(e.getValue()), e.getKey(), fmtArray(e.getValue()));
            count++;
        }
    }

    private static String packageKey(String cls) {
        if (cls.startsWith("com.qiqi.li")) {
            return cls.startsWith("com.qiqi.li.living") ? "com.qiqi.li.living" : "com.qiqi.li";
        }
        if (cls.startsWith("net.minecraft")) return "net.minecraft";
        if (cls.startsWith("net.neoforged")) return "net.neoforged";
        if (cls.startsWith("java.") || cls.startsWith("javax.") || cls.startsWith("jdk.") || cls.startsWith("sun.")) {
            return "JDK";
        }
        String[] parts = cls.split("\\.");
        return parts.length >= 3 ? parts[0] + "." + parts[1] + "." + parts[2] : cls;
    }

    private static double[] toFixedArray(List<Double> values, int size) {
        double[] out = new double[size];
        for (int i = 0; i < Math.min(size, values.size()); i++) out[i] = values.get(i);
        return out;
    }

    private static int[] toInts(List<Integer> values) {
        int[] out = new int[values.size()];
        for (int i = 0; i < out.length; i++) out[i] = values.get(i);
        return out;
    }

    private static double sum(double[] values) {
        double s = 0.0;
        for (double v : values) s += v;
        return s;
    }

    private static void add(double[] target, double[] values) {
        for (int i = 0; i < target.length; i++) target[i] += values[i];
    }

    private static String fmtArray(double[] values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(fmt2(values[i]));
        }
        return sb.append(']').toString();
    }

    private static String fmt2(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String fmtTime(long epochMs) {
        if (epochMs <= 0) return "-";
        return TIME_FMT.format(Instant.ofEpochMilli(epochMs));
    }

    private static void printUsage(PrintStream out) {
        out.println("用法: python tools/spark_digest.py <profile.sparkprofile> [选项]");
        out.println("  --thread <name>    分析哪个线程（默认 Server thread；找不到时用第一个线程）");
        out.println("  --top <n>          每个排行榜的条数（默认 25）");
        out.println("  --focus <regex>    专项帧正则（默认 " + DEFAULT_FOCUS + "）");
        out.println("  --children <regex> 打印匹配帧的直接子调用汇总");
        out.println("  --paths <regex>    打印匹配帧的祖先调用链汇总");
        out.println("  --depth <n>        --paths 的调用链深度（默认 8）");
        out.println("  --per-window       额外打印每个时间窗口的 top 帧");
        out.println("  --packages <n>     包名 self 排行条数（默认 15；0 关闭）");
        out.println("  -h, --help         显示本帮助");
    }
}