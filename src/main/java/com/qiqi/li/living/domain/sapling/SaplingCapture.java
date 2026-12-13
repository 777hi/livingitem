package com.qiqi.li.living.domain.sapling;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import com.qiqi.li.logging.ModLog;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;

/** 单棵树的隔离场地；只开放捕获所需能力，不能访问真实世界或调度。 */
final class SaplingCapture implements InvocationHandler {
    static final int HORIZONTAL_LIMIT = 24;
    private static final int MIN_Y = -16;
    private static final int MAX_Y = 64;
    static final int MAX_READS = 65_536;
    static final int MAX_WRITES = 8_192;
    private static final int MAX_WRITE_VOLUME = 16_384;

    private final BlockState base;
    private final RandomSource random;
    private final Map<BlockPos, BlockState> changes = new HashMap<>();
    private final LocalTicks<Block> blockTicks = new LocalTicks<>();
    private final LocalTicks<Fluid> fluidTicks = new LocalTicks<>();
    private int reads;
    private int writes;
    private int scheduled;
    private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
    private boolean failed;
    /** 中止原因（方法名 / 预算名）—— 只为诊断，见 {@link #abort(String)}。 */
    @Nullable
    private String abortReason;
    /** 首个中止点的现场轨迹 —— 只为 DEBUG 定位缺口是被哪一环回调的。 */
    @Nullable
    private Throwable abortTrace;

    /** 采样结果：残留方块、是否被中止、中止原因（方法名 / budget / exception）。 */
    record CaptureResult(Map<BlockState, Long> totals, boolean aborted, @Nullable String reason) {}

    static Map<BlockState, Long> capture(ConfiguredFeature<?, ?> feature, BlockState base, RandomSource random) {
        return captureDetailed(feature, base, random).totals();
    }

    static CaptureResult captureDetailed(ConfiguredFeature<?, ?> feature, BlockState base, RandomSource random) {
        if (feature.config() instanceof HugeFungusConfiguration config && !config.planted) {
            return new CaptureResult(Map.of(), false, null);
        }
        var capture = new SaplingCapture(base, random);
        var level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
            new Class<?>[]{WorldGenLevel.class}, capture);
        try {
            // 仅允许不需要 ChunkGenerator 的配置；不提供真实生成器作为退路。
            if (feature.place(level, null, random, BlockPos.ZERO) && !capture.failed) {
                return new CaptureResult(capture.totals(), false, null);
            }
            return new CaptureResult(Map.of(), false, null);
        } catch (Abort ignored) {
            ModLog.GENERAL.debug("虚拟采样中止：{}（{}）", feature, capture.abortReason, capture.abortTrace);
            // 中止前已写入的方块作为残缺样本保留：树体已写出一部分，比整份丢弃更接近真实收成。
            return new CaptureResult(capture.totals(), true, capture.abortReason);
        } catch (RuntimeException exception) {
            ModLog.GENERAL.debug("Virtual sapling generation failed", exception);
            return new CaptureResult(Map.of(), true, "exception");
        }
    }

    private SaplingCapture(BlockState base, RandomSource random) {
        this.base = base;
        this.random = random;
    }

    private BlockState initial(BlockPos pos) {
        // 同一层铺真实基底；下层岩石给红树根确定的终止面。
        if (pos.getY() == -1) return base;
        return pos.getY() < -1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
    }

    private Map<BlockState, Long> totals() {
        Map<BlockState, Long> totals = new HashMap<>();
        changes.forEach((pos, state) -> {
            if (state.isAir() || state == initial(pos)) return;
            // 基底层(y<=-1)被改写成纯土壤/菌岩属于地面整理（巨型针叶树铺灰化土、
            // 草方块变泥土），排除；红树根/树体结构仍在收成内。
            if (!initial(pos).isAir() && SaplingProfiles.isGroundMaterial(state.getBlock())) return;
            totals.merge(state, 1L, Long::sum);
        });
        return Map.copyOf(totals);
    }

    private void checkPosition(BlockPos pos) {
        if (failed || pos.getX() < -HORIZONTAL_LIMIT || pos.getX() > HORIZONTAL_LIMIT
            || pos.getZ() < -HORIZONTAL_LIMIT || pos.getZ() > HORIZONTAL_LIMIT
            || pos.getY() < MIN_Y || pos.getY() >= MAX_Y) throw abort();
    }

    private void checkRead(BlockPos pos) {
        checkPosition(pos);
        if (++reads > MAX_READS) throw abort();
    }

    private BlockState read(BlockPos pos) {
        checkRead(pos);
        return changes.getOrDefault(pos, initial(pos));
    }

    private boolean write(BlockPos pos, BlockState state) {
        checkPosition(pos);
        if (++writes > MAX_WRITES) throw abort();
        minX = Math.min(minX, pos.getX());
        minY = Math.min(minY, pos.getY());
        minZ = Math.min(minZ, pos.getZ());
        maxX = Math.max(maxX, pos.getX());
        maxY = Math.max(maxY, pos.getY());
        maxZ = Math.max(maxZ, pos.getZ());
        // TreeFeature 的收尾体素包含每个 setter 坐标，连写回相同状态的坐标也必须记入界限。
        int volume = (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > MAX_WRITE_VOLUME) throw abort();
        BlockState initial = initial(pos);
        BlockState before = changes.getOrDefault(pos, initial);
        if (state == initial) changes.remove(pos);
        else changes.put(pos.immutable(), state);
        return before != state;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object invoke(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "getMinBuildHeight" -> MIN_Y;
            case "getMaxBuildHeight" -> MAX_Y;
            case "isOutsideBuildHeight" -> {
                // 两个重载（BlockPos / int）。树 feature 常用它做高度守卫。
                int y = args[0] instanceof BlockPos pos ? pos.getY() : (Integer) args[0];
                yield y < MIN_Y || y >= MAX_Y;
            }
            // NeoForge 的 ILevelReaderExtension 默认方法：合成世界的这一片区域始终「已加载」。
            case "isAreaLoaded" -> true;
            case "getHeight" -> {
                if (method.getParameterCount() != 0) throw abort();
                yield MAX_Y - MIN_Y;
            }
            case "getRandom" -> random;
            case "ensureCanWrite" -> {
                checkRead((BlockPos) args[0]);
                yield true;
            }
            case "getBlockState" -> read((BlockPos) args[0]);
            case "getFluidState" -> read((BlockPos) args[0]).getFluidState();
            // LevelReader 的默认方法：树干/树叶放置前会问「这格是不是水」。
            // 虚拟世界的流体恒为空，所以恒 false —— 但必须回答，否则整份采样作废。
            case "isWaterAt" -> read((BlockPos) args[0]).getFluidState().is(net.minecraft.tags.FluidTags.WATER);
            case "isStateAtPosition" -> ((Predicate<BlockState>) args[1]).test(read((BlockPos) args[0]));
            case "isFluidAtPosition" -> ((Predicate<FluidState>) args[1]).test(read((BlockPos) args[0]).getFluidState());
            case "isEmptyBlock" -> read((BlockPos) args[0]).isAir();
            case "setBlock" -> write((BlockPos) args[0], (BlockState) args[1]);
            case "removeBlock", "destroyBlock" -> write((BlockPos) args[0], Blocks.AIR.defaultBlockState());
            case "getBlockEntity" -> {
                checkRead((BlockPos) args[0]);
                yield args.length == 1 ? null : Optional.empty();
            }
            // ServerLevelAccessor.getLevel()：虚拟世界没有真实 ServerLevel，固定给 null；
            // 外部生成钩子拿到后必须自行防空，不得解引用。
            case "getLevel" -> null;
            case "getBlockTicks" -> blockTicks;
            case "getFluidTicks" -> fluidTicks;
            case "scheduleTick" -> {
                BlockPos pos = (BlockPos) args[0];
                int delay = (Integer) args[2];
                TickPriority priority = args.length == 4 ? (TickPriority) args[3] : TickPriority.NORMAL;
                if (args[1] instanceof Block block) blockTicks.schedule(new ScheduledTick<>(block, pos, delay, priority, scheduled));
                else if (args[1] instanceof Fluid fluid) fluidTicks.schedule(new ScheduledTick<>(fluid, pos, delay, priority, scheduled));
                else throw abort();
                yield null;
            }
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "Virtual sapling level";
            default -> throw abort(method.getName());
        };
    }

    private final class LocalTicks<T> implements LevelTickAccess<T> {
        private record Key<T>(BlockPos pos, T type) {}
        private final Map<Key<T>, ScheduledTick<T>> ticks = new HashMap<>();

        @Override
        public void schedule(ScheduledTick<T> tick) {
            checkPosition(tick.pos());
            if (++scheduled > MAX_READS) throw abort();
            ticks.putIfAbsent(new Key<>(tick.pos(), tick.type()), tick);
        }

        @Override
        public boolean hasScheduledTick(BlockPos pos, T type) {
            checkRead(pos);
            return ticks.containsKey(new Key<>(pos, type));
        }

        @Override
        public boolean willTickThisTick(BlockPos pos, T type) {
            checkRead(pos);
            return false;
        }

        @Override
        public int count() {
            return ticks.size();
        }
    }

    /** 中止采样并记下原因（方法名 / 预算名），供诊断与拒绝理由分流。 */
    private Abort abort(String reason) {
        failed = true;
        if (abortReason == null) {
            abortReason = reason;
            abortTrace = new Throwable("sapling capture abort");
        }
        return new Abort();
    }

    private Abort abort() {
        return abort("budget");
    }

    @Nullable
    String abortReason() {
        return abortReason;
    }

    @Nullable
    Throwable abortTrace() {
        return abortTrace;
    }

    private static final class Abort extends RuntimeException {
        Abort() {
            super(null, null, false, false);
        }
    }
}
