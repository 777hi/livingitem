package com.qiqi.li.living.domain.sapling;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.qiqi.li.logging.ModLog;
import com.qiqi.li.living.util.StaticCacheRegistry;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** 全服共享的采样账本；队列只在服务端线程使用，且从不落盘。 */
final class SaplingSamples extends SavedData {
    /** 试种最多跑几次 —— 只在首次判定时付出，失败三次才永久拒绝。 */
    private static final int TRIAL_ATTEMPTS = 3;

    private static final String DATA_ID = "living_item_sapling_samples";
    // 生成分支、虚拟基底或记账口径变更时须升版，旧数据不可混入。
    static final int REVISION = 1;
    static final int CAPACITY = 64;
    private static final Factory<SaplingSamples> FACTORY = new Factory<>(SaplingSamples::new, SaplingSamples::load);
    private static final Map<MinecraftServer, RuntimeState> RUNTIME = Collections.synchronizedMap(new IdentityHashMap<>());

    static {
        StaticCacheRegistry.onServerStop(SaplingSamples::clear);
    }

    /** 声明型的配置 ID 与版本参与试种、队列和样本身份；基底的存活判定只在种植时查。 */
    record Key(Item seed, Block base, boolean mega, @Nullable SaplingProfileData.Stamp stamp) {
        Key(Item seed, Block base, boolean mega) {
            this(seed, base, mega, null);
        }

        static Key forPlant(Item seed, Block base, boolean mega) {
            return new Key(seed, base, mega, SaplingProfiles.stamp(seed));
        }

        boolean isCurrent() {
            return java.util.Objects.equals(stamp, SaplingProfiles.stamp(seed));
        }

        boolean accepts(BlockState state) {
            return state.is(base) && isCurrent() && SaplingProfiles.branch(seed, mega) != null;
        }
    }

    record Sample(long count, Map<BlockState, Long> totals) {
        Sample {
            totals = Map.copyOf(totals);
        }
    }

    private record Request(Key key, BlockState base) {}

    private static final class RuntimeState {
        final ArrayDeque<Request> requests = new ArrayDeque<>();
        final Map<Key, Integer> pending = new HashMap<>();
        /** 试种结论：这颗种子（+巨树模式）在这套环境里种不种得出来、为什么，见 {@link #trial}。 */
        final Map<Key, Verdict> support = new HashMap<>();
        final RandomSource random = RandomSource.create();
        @Nullable SaplingSamples ledger;
        long lastDrainTick = Long.MIN_VALUE;
    }

    private final Map<Key, Sample> samples = new HashMap<>();

    static boolean hasRoom(MinecraftServer server) {
        RuntimeState state = RUNTIME.get(server);
        return state == null || state.requests.size() < CAPACITY;
    }

    static void enqueue(MinecraftServer server, Key key, BlockState base) {
        if (!key.accepts(base)) throw new IllegalArgumentException("Invalid sapling sample key or base state");
        if (!hasRoom(server)) throw new IllegalStateException("Sapling sample queue is full");
        RuntimeState state = RUNTIME.computeIfAbsent(server, ignored -> new RuntimeState());
        state.requests.addLast(new Request(key, base));
        state.pending.merge(key, 1, Integer::sum);
    }

    static boolean pending(MinecraftServer server, Key key) {
        RuntimeState state = RUNTIME.get(server);
        return state != null && state.pending.containsKey(key);
    }

    @Nullable
    static Sample sample(MinecraftServer server, Key key) {
        RuntimeState state = RUNTIME.get(server);
        return state == null || state.ledger == null ? null : state.ledger.get(key);
    }

    static boolean ready(MinecraftServer server) {
        RuntimeState state = RUNTIME.get(server);
        return state != null && state.ledger != null;
    }

    static void drain(MinecraftServer server) {
        RuntimeState state = RUNTIME.computeIfAbsent(server, ignored -> new RuntimeState());
        // 首次 tick 先装载账本；成熟和交付路径只读内存状态。
        SaplingSamples ledger = ledger(server, state);
        if (ledger == null || state.requests.isEmpty()) return;
        int tick = server.getTickCount();
        if (state.lastDrainTick == tick) return;
        state.lastDrainTick = tick;
        Request request = state.requests.removeFirst();
        Key key = request.key();
        try {
            if (!key.isCurrent()) return;
            var registry = server.registryAccess().registry(Registries.CONFIGURED_FEATURE).orElse(null);
            if (registry == null) return;
            var feature = SaplingProfiles.select(key.seed(), key.mega(), registry, state.random);
            if (feature == null) return;
            var totals = SaplingCapture.capture(feature, request.base(), state.random);
            if (!totals.isEmpty()) ledger.add(key, totals);
        } finally {
            state.pending.computeIfPresent(key, (ignored, count) -> count == 1 ? null : count - 1);
        }
    }

    /** 试种闸门的判定 —— 见 {@link #trial}。{@code fresh} = 本次真的跑了一次（不是缓存命中）；
     *  {@code partial} = 这份产出来自被中止的残缺采样。 */
    record Trial(boolean supported, boolean fresh, @Nullable SaplingRejection rejection,
                 @Nullable Map<BlockState, Long> totals, boolean partial) {}

    /** 缓存的试种结论：能否种 + 拒绝理由。 */
    private record Verdict(boolean supported, @Nullable SaplingRejection rejection) {}

    /**
     * 种植前的试种闸门 —— 「认得出」不等于「种得出来」。
     *
     * <p>模组树苗的生成配置可能调用虚拟世界代理没实现的方法而中止；若照常扣种，玩家等半天
     * 只会拿回一颗同样的树苗（最坏的静默失败）。所以扣种之前先跑一次**真采样**：
     * 成功才允许扣，失败直接拒绝。结论按 {@link Key} 缓存：原理性拒绝长期记缓存，
     * 临时 / 环境类不写缓存，下次种植重新采样。</p>
     *
     * <p>成功时把这次的收成同时返回 —— 它就是**首份样本**，由调用方在确认扣种之后记账。
     * 这样采样不白跑，也不会在扣种失败时留下一条不存在的样本。拒绝时带 {@link SaplingRejection}，
     * 让界面能说清「原理不支持」还是「暂时不支持」。</p>
     */
    static Trial trial(MinecraftServer server, Key key, BlockState base) {
        if (!key.isCurrent()) return new Trial(false, false, SaplingRejection.SAMPLE_GAP, null, false);
        RuntimeState state = RUNTIME.computeIfAbsent(server, ignored -> new RuntimeState());
        Verdict known = state.support.get(key);
        if (known != null) return new Trial(known.supported(), false, known.rejection(), null, false);
        var registry = server.registryAccess().registry(Registries.CONFIGURED_FEATURE).orElse(null);
        if (registry == null) {
            return key.stamp() == null ? new Trial(true, false, null, null, false)
                : new Trial(false, false, SaplingRejection.SAMPLE_GAP, null, false);
        }
        // 单次空采样不等于「种不出来」：生成本身带随机（选哪个分支、装饰是否落位、
        // 这次长没长东西），一次为空就永久拒绝会把运气当成结论。最多试几次再下结论。
        boolean sawFeature = false;
        boolean aborted = false;
        @Nullable String lastReason = null;
        for (int attempt = 0; attempt < TRIAL_ATTEMPTS; attempt++) {
            var feature = SaplingProfiles.select(key.seed(), key.mega(), registry, state.random);
            if (feature == null) continue;
            sawFeature = true;
            var result = SaplingCapture.captureDetailed(feature, base, state.random);
            if (result.totals().isEmpty()) {
                aborted |= result.aborted();
                lastReason = result.reason();
                continue;
            }
            state.support.put(key, new Verdict(true, null));
            return new Trial(true, true, null, result.totals(), result.aborted());
        }
        SaplingRejection rejection;
        if (!sawFeature) rejection = SaplingRejection.NO_FEATURE;
        else if (aborted && lastReason != null && !"budget".equals(lastReason)) rejection = SaplingRejection.SAMPLE_GAP;
        else rejection = SaplingRejection.SAMPLE_EMPTY;
        return reject(state, key, rejection, lastReason);
    }

    private static Trial reject(RuntimeState state, Key key, SaplingRejection rejection, @Nullable String reason) {
        // 临时 / 环境类结论随随机或环境波动，不写缓存 —— 下次种植重新采样，不必退出存档重试；
        // 原理性拒绝才长期记在实例缓存里。
        if (!rejection.isTemporary()) {
            state.support.put(key, new Verdict(false, rejection));
        }
        ModLog.GENERAL.debug("活树苗：{} 无法虚拟种植（{}）{}，已拒绝并不扣种子",
            key.seed(), rejection, reason == null ? "" : "，中止：" + reason);
        return new Trial(false, true, rejection, null, false);
    }

    /** 记下试种产出的首份样本（本次不再入队，避免同一次种植采两遍）。 */
    static void record(MinecraftServer server, Key key, Map<BlockState, Long> totals) {
        SaplingSamples ledger = ledger(server, RUNTIME.computeIfAbsent(server, ignored -> new RuntimeState()));
        if (ledger != null) ledger.add(key, totals);
    }

    @Nullable
    private static SaplingSamples ledger(MinecraftServer server, RuntimeState state) {
        if (state.ledger != null) return state.ledger;
        var overworld = server.overworld();
        if (overworld == null) return null;
        state.ledger = overworld.getDataStorage().computeIfAbsent(FACTORY, DATA_ID);
        return state.ledger;
    }

    static void clear(MinecraftServer server) {
        RUNTIME.remove(server);
    }

    void add(Key key, Map<BlockState, Long> delta) {
        if (delta.isEmpty()) return;
        Sample previous = samples.get(key);
        Map<BlockState, Long> totals = previous == null ? new HashMap<>() : new HashMap<>(previous.totals());
        long count = previous == null ? 1 : previous.count() + 1;
        delta.forEach((state, amount) -> totals.merge(state, amount, Long::sum));
        samples.put(key, new Sample(count, totals));
        setDirty();
    }

    @Nullable
    Sample get(Key key) {
        return samples.get(key);
    }

    static SaplingSamples load(CompoundTag tag, HolderLookup.Provider registries) {
        SaplingSamples ledger = new SaplingSamples();
        if (tag.getInt("revision") != REVISION) return ledger;
        for (Tag raw : tag.getList("samples", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) raw;
            var seed = BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(entry.getString("seed"))).orElse(null);
            var base = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse(entry.getString("base"))).orElse(null);
            if (seed == null || base == null || !entry.contains("mega", Tag.TAG_BYTE)) continue;
            boolean mega = entry.getBoolean("mega");
            SaplingProfileData.Stamp stamp = null;
            if (entry.contains("feature") || entry.contains("sampling_revision")) {
                if (mega || !entry.contains("feature", Tag.TAG_STRING)
                    || !entry.contains("sampling_revision", Tag.TAG_INT)) continue;
                var feature = ResourceLocation.tryParse(entry.getString("feature"));
                int revision = entry.getInt("sampling_revision");
                if (feature == null || revision < 0) continue;
                stamp = new SaplingProfileData.Stamp(feature, revision);
            } else if (SaplingProfiles.branch(seed, mega) == null) {
                continue;
            }
            Key key = new Key(seed, base, mega, stamp);
            long count = entry.getLong("count");
            if (count <= 0) continue;
            Map<BlockState, Long> totals = new HashMap<>();
            var values = entry.getList("totals", Tag.TAG_COMPOUND);
            for (Tag rawValue : values) {
                var value = (CompoundTag) rawValue;
                long amount = value.getLong("amount");
                var state = BlockState.CODEC.parse(NbtOps.INSTANCE, value.getCompound("state")).result().orElse(null);
                if (state == null || state.isAir() || amount <= 0 || totals.putIfAbsent(state, amount) != null) break;
            }
            if (!totals.isEmpty() && totals.size() == values.size()) ledger.samples.putIfAbsent(key, new Sample(count, totals));
        }
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("revision", REVISION);
        ListTag entries = new ListTag();
        samples.forEach((key, sample) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("seed", BuiltInRegistries.ITEM.getKey(key.seed()).toString());
            entry.putString("base", BuiltInRegistries.BLOCK.getKey(key.base()).toString());
            entry.putBoolean("mega", key.mega());
            if (key.stamp() != null) {
                entry.putString("feature", key.stamp().feature().toString());
                entry.putInt("sampling_revision", key.stamp().revision());
            }
            entry.putLong("count", sample.count());
            ListTag totals = new ListTag();
            sample.totals().forEach((state, amount) -> {
                CompoundTag value = new CompoundTag();
                value.put("state", BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow());
                value.putLong("amount", amount);
                totals.add(value);
            });
            entry.put("totals", totals);
            entries.add(entry);
        });
        tag.put("samples", entries);
        return tag;
    }
}
