package com.qiqi.li.living.container;

import com.qiqi.li.living.perf.PerfMetrics;
import com.qiqi.li.living.util.FailureThrottle;
import com.qiqi.li.logging.ModLog;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import com.qiqi.li.living.util.StaticCacheRegistry;

/**
 * 容器区块缓存 —— 维护"包含容器方块实体的区块"列表，避免每 tick 全量扫描所有区块。
 *
 * 为什么需要这个缓存：
 *   活物品 tick 需要遍历世界中所有容器来处理活物品逻辑。
 *   如果每 tick 都扫描所有已加载区块的所有方块实体，性能开销极大。
 *   实际上大部分区块不包含任何容器，所以只需缓存"有容器的区块"即可。
 *
 * 缓存维护策略（事件驱动 + 每 tick 维护）：
 *   - 区块加载 → **只登记坐标**，区块升到 ticking（BE 晋升完成）后扫描，若有容器则加入缓存
 *   - 区块恢复（复用 holder 不发 Load）→ ticket 回升事件登记坐标，走同一延迟扫描入口
 *   - 区块卸载 → **不立即移除**（与加载事件存在时序窗口），由 {@link #cleanupStaleEntries} 兜底
 *   - 方块放置/破坏 → 下一 tick 重新扫描该区块，更新缓存（玩家交互必在 ticking 区，无等待窗口）
 *
 * 使用方式：
 *   在 {@link com.qiqi.li.LivingItem#onServerTick} 中先调用 {@link #maintain}，
 *   再通过 {@link #getProcessableChunks} 获取当前维度的可处理容器区块列表，
 *   只遍历这些区块中的方块实体。
 *
 * <p>⚠️ <b>本类最重要的红线</b>：{@link #onChunkLoad} 在区块加载任务内部被回调，
 * 那里<b>只能写内存、不能碰世界</b>。所有能力查询（{@code getCapability}）必须推迟到
 * {@link #flushPendingRescans}（tick 阶段）执行。违反会导致服务端线程自等自的死锁 ——
 * 详见 {@link #onChunkLoad} 的说明。</p>
 *
 * <p>⚠️ <b>第二条红线</b>：<b>处理</b>（读能力 / 读邻居）只能针对 {@code ticking} 区区块，
 * 见 {@link #getProcessableChunks} —— 否则会触发跨区块强制加载。</p>
 */
public class ContainerChunkCache {
    private static final ContainerChunkCache INSTANCE = new ContainerChunkCache();
    /** 逐条容器发现日志开关；默认关，窗口计数进 PerfMetrics 摘要，持续未就绪走限频 WARN。 */
    private static final boolean DEBUG_DISCOVERY = Boolean.getBoolean("livingitem.debug.discovery");
    private static final long PENDING_STUCK_WARN_DELAY_MS = 10_000L;
    private static final long PENDING_STUCK_WARN_INTERVAL_MS = 60_000L;
    private BooleanSupplier onDemandMode = () -> false;

    /** 接入服务端的方块容器调度模式。 */
    public void setOnDemandMode(BooleanSupplier onDemandMode) {
        this.onDemandMode = onDemandMode;
    }

    static {
        // static 缓存清理：登记与 clear() 同文件（见 StaticCacheRegistry 类注释「登记位置」）
        StaticCacheRegistry.onServerStop(s -> ContainerChunkCache.getInstance().clear());
    }

    /** 按维度存储包含容器的区块坐标集合 */
    private final Map<ResourceKey<Level>, Set<ChunkPos>> chunkCache = new Object2ObjectOpenHashMap<>();

    /** 每个维度待重扫队列上次清理的时间戳（gameTime），用于定期清理已卸载的区块 */
    private final Map<ResourceKey<Level>, Long> lastCleanupTick = new Object2ObjectOpenHashMap<>();

    /** 待重扫队列持续未就绪的告警节拍（仅服务端线程访问）。 */
    private final Map<ResourceKey<Level>, PendingStuck> pendingStuck = new Object2ObjectOpenHashMap<>();

    private record PendingStuck(long sinceMs, long lastWarnMs) {}

    /**
     * 待重扫区块队列（按维度，去重且保留入队顺序；值 = 首次尝试时定的过期 gameTick，0 表示尚未定）。
     *
     * <p>方块放置/破坏事件触发时，目标位置的 BlockEntity 可能尚未完成初始化
     * （不少模组容器的 ItemHandler 依赖 BE 内部字段，在 {@code onLoad()} 或读 NBT 后才可用），
     * 此刻查询 capability 会返回 null，导致重扫扫不到刚放下的容器。
     * 因此把重扫推迟到下一 tick，由 {@link #flushPendingRescans} 执行。</p>
     *
     * <p>区块加载事件走同一条队列，事件回调里不得查询世界。
     * <b>未就绪请求移到队尾重试</b>（不可见，或可见但 BE 未权威）；卸载事件只撤销待重扫，不改已发现的区块集合。
     * 超过 {@value #PENDING_RESCAN_MAX_AGE_TICKS} tick 仍未就绪的请求会被剔除 ——
     * 视距外圈 / 常加载但永不 ticking 的区块不会靠轮询变 ready，留着只会每 tick 空转；
     * 之后真正升到 ticking 时由 ticket 档位跨入 block-ticking 的回升事件重新入队。</p>
     */
    private final Map<ResourceKey<Level>, Object2LongLinkedOpenHashMap<ChunkPos>> pendingRescans =
        new Object2ObjectOpenHashMap<>();

    /**
     * 单 tick 最多执行的延后重扫数（见 {@link #flushPendingRescans}）。
     *
     * <p>包级可见是为了让回归测试能引用它，不必在断言里硬编码魔法数字。</p>
     */
    static final int MAX_RESCANS_PER_TICK = 64;

    /**
     * 未就绪请求的最长轮询宽限（tick，约 10 秒）。
     *
     * <p>正常「Load → 升 ticking」只需数拍；超过宽限仍不可见或未 ticking 的请求属于
     * 外圈 FULL(33) / spawn 常加载区块，不再靠轮询等待，后续由 ticket 档位跨入
     * block-ticking 的事件重新入队。</p>
     */
    static final int PENDING_RESCAN_MAX_AGE_TICKS = 200;

    /** 兜底清理间隔（tick）：约 5 分钟 */
    static final int CLEANUP_INTERVAL_TICKS = 6000;

    private ContainerChunkCache() {}

    /** 获取单例实例 */
    public static ContainerChunkCache getInstance() {
        return INSTANCE;
    }

    /**
     * 区块加载事件 —— 只登记"下一 tick 重扫"，<b>绝不在事件里碰世界</b>。
     *
     * <p>⚠️ <b>红线（2026-09-18，Create 跨区块传送带服务端死锁）</b></p>
     *
     * <p>本事件在区块 FULL 任务的主线程回调里触发
     * （{@code ChunkStatusTasks.full()} → {@code NeoForge.EVENT_BUS.post(new ChunkEvent.Load(...))}），
     * 此刻主线程正处在"区块加载"内部，且该区块<b>尚未保证</b>提升到 {@link net.minecraft.world.level.chunk.status.ChunkStatus#FULL}。
     * 在事件里做任何世界交互（能力查询 / 方块实体查找 / 读方块状态）都可能触发
     * <b>其他模组的同步区块加载</b>：{@code ServerChunkCache.getChunk(..., requireChunk=true)}
     * 会 {@code mainThreadProcessor.managedBlock(future::isDone)} + {@code future.join()}，
     * 去等一个"只能由主线程自己推进"的 chunk future ⇒ <b>自己等自己，服务端线程冻结</b>。</p>
     *
     * <p>NeoForge 在 {@code ChunkEvent.Load} 的 javadoc 里已明确警告：
     * "You will cause chunk loading deadlocks if you don't delay your level interactions."
     * 原版为此在 {@code ServerChunkCache.getChunk}/{@code getChunkNow} 里加了
     * {@code ChunkHolder.currentlyLoading} 旁路，但它<b>只覆盖"正在加载的那个区块本身"</b> ——
     * 于是"方块在同一个区块内"侥幸不卡，"方块指向另一个区块"必卡。</p>
     *
     * <p>实测触发者：Create 的 {@code BeltBlockEntity} 能力提供者 ——
     * {@code registerCapabilities} 里的 lambda 会调 {@code initializeItemHandler()}，
     * 后者 {@code level.getBlockEntity(controller)} 去拿传送带控制器所在区块的 BE。
     * 传送带完全落在一个区块内时 controller 同区块 → 命中 {@code currentlyLoading} 旁路 → 不卡；
     * 跨区块时 controller 在别的区块 → 走同步加载 → 死锁（复现：进世界即服务端线程卡死）。</p>
     *
     * <p>因此这里<b>只写内存集合</b>（唯一允许的调用是 {@code level.dimension()} 这类纯 getter），
     * 真正的扫描交给 {@link #flushPendingRescans} —— 它在 {@code ServerTickEvent.Pre} 里被调用，
     * 主线程不在任何区块任务内部，同步加载才是合法的。
     * 回归守卫见 {@code ContainerChunkCacheChunkLoadTest}。</p>
     */
    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ResourceKey<Level> dim = level.dimension();
        ChunkPos loadPos = event.getChunk().getPos();
        if (onDemandMode.getAsBoolean()) {
            OnDemandBlockContainers.getInstance().onChunkLoad(level, event.getChunk());
            if (DEBUG_DISCOVERY) {
                ModLog.CONTAINER.debug("发现: 收到区块 Load 事件(按需) dim={} chunk={}", dim.location(), loadPos);
            }
        } else {
            schedulePendingRescan(dim, loadPos);
            if (DEBUG_DISCOVERY) {
                ModLog.CONTAINER.debug("发现: 收到区块 Load 事件(主动) 已入队 dim={} chunk={}", dim.location(), loadPos);
            }
        }
    }

    /** 区块卸载只撤销待处理的内存记录，不查询世界或能力。 */
    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ResourceKey<Level> dim = level.dimension();
        ChunkPos unloadPos = event.getChunk().getPos();
        if (onDemandMode.getAsBoolean()) {
            OnDemandBlockContainers.getInstance().onChunkUnload(level, event.getChunk());
            return;
        }
        boolean removed = false;
        var pending = pendingRescans.get(dim);
        if (pending != null && pending.containsKey(unloadPos)) {
            pending.removeLong(unloadPos);
            removed = true;
        }
        if (removed && pending.isEmpty()) pendingStuck.remove(dim);
        if (DEBUG_DISCOVERY) {
            ModLog.CONTAINER.debug("发现: 区块卸载撤销待重扫 dim={} chunk={} 撤销条目={}",
                    dim.location(), unloadPos, removed);
        }
    }

    /**
     * ticket 回升事件 —— 复用 holder 恢复时不发 {@link ChunkEvent.Load}，但本事件照发。
     *
     * <p>约束：与 {@link #onChunkLoad} 同一红线，回调内只写内存集合、不碰世界；
     * 区块是否 ready 由 {@link #flushPendingRescans} 门控把关。主动模式入队，按需模式不参与。
     * 仅在 ticket 档位<b>跨入 block-ticking（≤32）</b>时入队：只降到 FULL(33) 的外圈区块
     * 不会 tick，入队只会常驻待重扫队列空转；卸载回落与 ticking 内继续收紧都不平添请求。</p>
     */
    @SubscribeEvent
    public void onChunkTicketLevelChanged(ChunkTicketLevelUpdatedEvent event) {
        if (onDemandMode.getAsBoolean()) return;
        int oldLevel = event.getOldTicketLevel();
        int newLevel = event.getNewTicketLevel();
        if (newLevel >= oldLevel) return;
        if (ChunkLevel.isBlockTicking(oldLevel) || !ChunkLevel.isBlockTicking(newLevel)) return;
        ServerLevel level = event.getLevel();
        ResourceKey<Level> dim = level.dimension();
        ChunkPos pos = new ChunkPos(event.getChunkPos());
        boolean alreadyPending = isRescanPending(dim, pos);
        schedulePendingRescan(dim, pos);
        if (!alreadyPending && DEBUG_DISCOVERY) {
            ModLog.CONTAINER.debug("发现: ticket 回升入队 dim={} chunk={} 旧档={} 新档={}",
                    dim.location(), pos, oldLevel, newLevel);
        }
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ResourceKey<Level> dim = level.dimension();
        if (onDemandMode.getAsBoolean()) {
            OnDemandBlockContainers.getInstance().onLevelUnload(level);
        } else {
            if (DEBUG_DISCOVERY) {
                ModLog.CONTAINER.debug("发现: 维度卸载摘除发现记录 dim={} 缓存={} 待重扫={}",
                        dim.location(), getCacheSize(dim), pendingRescanCount(dim));
            }
            removeDimension(dim);
        }
    }

    /** 维度卸载：摘除本维度在发现缓存、清理时间戳、待重扫队列中的全部记录。 */
    private void removeDimension(ResourceKey<Level> dim) {
        chunkCache.remove(dim);
        lastCleanupTick.remove(dim);
        pendingRescans.remove(dim);
        pendingStuck.remove(dim);
    }

    /** 自动模式在下一 tick 发现新宿主；放置事件中不提前查询能力。 */
    @SubscribeEvent
    public void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!onDemandMode.getAsBoolean() && event.getLevel() instanceof ServerLevel level) {
            schedulePendingRescan(level, event.getPos());
        }
    }

    /** 两种模式均清理被破坏位置的容器数据，只有自动模式安排发现。 */
    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ContainerLivingItemHandler.removeDataByPos(level, event.getPos());
            if (!onDemandMode.getAsBoolean()) schedulePendingRescan(level, event.getPos());
        }
    }

    private void schedulePendingRescan(ServerLevel level, BlockPos pos) {
        schedulePendingRescan(level.dimension(), new ChunkPos(pos));
    }

    /**
     * 登记一个待重扫区块。
     *
     * <p><b>只写内存集合，不碰世界</b> —— 该方法被 {@link #onChunkLoad} 调用，
     * 而那里处在区块加载任务内部（见 {@link #onChunkLoad} 的红线说明）。</p>
     */
    private void schedulePendingRescan(ServerLevel level, ChunkPos chunkPos) {
        schedulePendingRescan(level.dimension(), chunkPos);
    }

    private void schedulePendingRescan(ResourceKey<Level> dim, ChunkPos chunkPos) {
        var pending = pendingRescans.computeIfAbsent(dim, k -> new Object2LongLinkedOpenHashMap<>());
        if (!pending.containsKey(chunkPos)) {
            pending.put(chunkPos, 0L);
            PerfMetrics.recordDiscoveryEnqueue();
        }
    }

    /**
     * 执行本 tick 累积的延后重扫（由 tick 循环在处理容器前调用）。
     *
     * <p>⚠️ <b>这里是唯一允许做能力查询的重扫入口。</b>它在 {@code ServerTickEvent.Pre} 里被调用，
     * 主线程不在任何区块任务内部，因此即使某个模组的能力提供者触发同步区块加载也是合法的。
     * <b>不要把 {@link #scanChunkForContainers} 挪回事件回调里</b> —— 见 {@link #onChunkLoad} 的红线说明。</p>
     *
     * <p>每 tick 最多尝试 {@value #MAX_RESCANS_PER_TICK} 个请求；未就绪请求留到队尾，
     * 不阻塞尚未尝试的请求。<b>未就绪 = 不可见</b>（{@code getChunkNow} null）或 BE 未权威
     * （区块可见但未 ticking ⇒ {@code postProcessGeneration} 未跑，{@code blockEntities}
     * 可能不完整）—— 两者都只移到队尾重试，不判定。首次尝试时记下过期时间；超过
     * {@value #PENDING_RESCAN_MAX_AGE_TICKS} tick 仍未 ready 的请求（外圈 FULL / spawn 常加载区块）
     * 直接剔除，避免每 tick 空转；之后升 ticking 由 ticket 档位跨入 block-ticking 重新入队。
     * 卸载时由 {@code onChunkUnload} 撤销。扫描期间新增/撤销的请求作用于同一队列，不迭代可变集合。</p>
     *
     * @param level 服务端世界
     */
    public void flushPendingRescans(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        var pending = pendingRescans.get(dim);
        if (pending == null || pending.isEmpty()) return;

        long now = level.getGameTime();
        int attempts = Math.min(pending.size(), MAX_RESCANS_PER_TICK);
        var chunkSource = level.getChunkSource();
        boolean blocked = false;
        int scanned = 0;
        int expired = 0;
        for (int i = 0; i < attempts && !pending.isEmpty(); i++) {
            ChunkPos cPos = pending.firstKey();
            long deadline = pending.getLong(cPos);
            if (deadline == 0L) {
                deadline = now + PENDING_RESCAN_MAX_AGE_TICKS;
                pending.put(cPos, deadline);
            }

            // 非阻塞：尚未可见不是再次触发 Load 的承诺，必须保留请求到宽限期结束。
            LevelChunk chunk = chunkSource.getChunkNow(cPos.x, cPos.z);
            // ⚠️ BE 未权威不判定：磁盘加载的区块在「FULL 未 ticking」期间 BE 仍在
            // pendingBlockEntities（要等 ChunkMap.prepareTickingChunk → postProcessGeneration
            // 批量晋升，此步无事件）⇒ 此时 blockEntities 不完整，扫描会把刚重载的容器区块
            // 误判「无容器」并踢出缓存，升 ticking 后无人再发现 ⇒ 箱子静默停 tick
            // （2026-11-21 修「走远回来活物品失灵」）。处理路径经 getProcessableChunks 的
            // isPositionTicking（⇒ tickingChunkFuture 完成 ⇒ BE 已晋升）不受影响；
            // 此处对齐同一判据：未 ready 同 null 语义移到队尾，升 ticking 后再判定。
            boolean ticking = chunk != null && chunkSource.isPositionTicking(cPos.toLong());
            if (!ticking) {
                if (now >= deadline) {
                    pending.removeLong(cPos);
                    expired++;
                    if (DEBUG_DISCOVERY) {
                        ModLog.CONTAINER.debug("发现: 待重扫超过宽限期仍未就绪，剔除 dim={} chunk={} 可见={}",
                                dim.location(), cPos, chunk != null);
                    }
                    continue;
                }
                pending.removeLong(cPos);
                pending.put(cPos, deadline);
                PerfMetrics.recordDiscoveryPendingRetry();
                blocked = true;
                if (DEBUG_DISCOVERY) {
                    ModLog.CONTAINER.debug("发现: {}，待重扫留队尾 dim={} chunk={}",
                            chunk == null ? "区块未可见(未加载)" : "BE 未权威(未 ticking)",
                            dim.location(), cPos);
                }
                continue;
            }

            pending.removeLong(cPos);
            scanChunkForContainers(level, chunk);
            scanned++;
        }
        if (pending.isEmpty()) {
            pendingRescans.remove(dim);
            pendingStuck.remove(dim);
        } else if (blocked && scanned == 0 && expired == 0) {
            reportPendingStuck(dim, pending.size());
        } else {
            pendingStuck.remove(dim);
        }
        if (expired > 0 && DEBUG_DISCOVERY) {
            ModLog.CONTAINER.debug("发现: 本拍剔除过期待重扫 {} 个 dim={} 剩余={}",
                    expired, dim.location(), pending.isEmpty() ? 0 : pending.size());
        }
    }

    /** 整拍无扫描 / 剔除进展且仍有未就绪请求时累计计时，持续 10s 才告警（同维度至多 1 分钟一条）；有进展即清零，避免大批加载 / 切维度时队列正常推进仍刷 WARN。 */
    private void reportPendingStuck(ResourceKey<Level> dim, int pendingCount) {
        long now = System.currentTimeMillis();
        PendingStuck state = pendingStuck.get(dim);
        if (state == null) {
            pendingStuck.put(dim, new PendingStuck(now, 0L));
            return;
        }
        long waitingMs = now - state.sinceMs();
        if (waitingMs < PENDING_STUCK_WARN_DELAY_MS) return;
        if (state.lastWarnMs() != 0L && now - state.lastWarnMs() < PENDING_STUCK_WARN_INTERVAL_MS) return;
        pendingStuck.put(dim, new PendingStuck(state.sinceMs(), now));
        FailureThrottle.warn("warn.discovery.pending:" + dim.location(),
            "[容器发现] 待重扫队列持续未就绪 dim={} pending={} 持续={}ms",
            dim.location(), pendingCount, waitingMs);
    }

    /**
     * 每 tick 维护入口：先消费延后重扫，再按 {@value #CLEANUP_INTERVAL_TICKS} tick 的间隔做兜底清理。
     *
     * <p>⚠️ 必须在 tick 阶段调用（能力查询红线，见 {@link #flushPendingRescans}）。
     * 调用点必须在任何"本维度无事可做"的早退<b>之前</b> —— 清理不能依赖
     * {@link #getProcessableChunks} 是否为空。</p>
     *
     * @param level 服务端世界
     */
    public void maintain(ServerLevel level) {
        flushPendingRescans(level);
        cleanupStaleEntries(level, CLEANUP_INTERVAL_TICKS);
    }

    /**
     * 扫描指定区块，检查是否包含容器方块实体（通过 IItemHandler 能力），更新缓存。
     *
     * <p>⚠️ <b>只能在"不在区块加载任务内部"的上下文里调用</b>（当前唯一调用点：
     * {@link #flushPendingRescans}）。这里的 {@code level.getCapability(...)} 会执行任意模组
     * 注册的能力提供者，其中有些（如 Create 传送带）会去查别的区块的方块实体、
     * 从而触发同步区块加载。在 {@code ChunkEvent.Load} 里这么干会死锁 —— 见 {@link #onChunkLoad}。</p>
     *
     * <p>⚠️ <b>调用前置：目标区块必须已 ticking</b>（BE 权威）—— 见
     * {@link #flushPendingRescans} 的未就绪门。对「FULL 未 ticking」的区块判定
     * 「无容器」是误判（BE 可能还在 pendingBlockEntities）。</p>
     *
     * @param level 服务端世界
     * @param chunk 要扫描的区块
     */
    private void scanChunkForContainers(ServerLevel level, LevelChunk chunk) {
        ResourceKey<Level> dim = level.dimension();
        ChunkPos pos = chunk.getPos();
        var beMap = chunk.getBlockEntities();
        int beCount = beMap.size();

        boolean hasContainer = false;
        for (BlockEntity be : beMap.values()) {
            try {
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, be.getBlockPos(), null) != null) {
                    hasContainer = true;
                    break;
                }
            } catch (RuntimeException e) {
                // NeoForge 不捕获能力提供者的异常（BlockCapability#getCapability 直接调用），
                // 这里只隔离第三方代码。抛异常时无法判断它是不是容器 ⇒ 保守保留区块。
                // 代价：永久抛异常的 BE 会让该区块常驻缓存、每 tick 重试一次（日志已限频）。
                hasContainer = true;
                FailureThrottle.report(
                    dim.location() + "|" + be.getBlockPos().toShortString(), e);
                break;
            }
        }

        Set<ChunkPos> chunkSet = chunkCache.computeIfAbsent(dim, k -> new ObjectOpenHashSet<>());
        PerfMetrics.recordDiscoveryScan(hasContainer);
        if (hasContainer) {
            chunkSet.add(pos);
            if (DEBUG_DISCOVERY) {
                ModLog.CONTAINER.debug("发现: 扫描命中容器 dim={} chunk={} BE数={}", dim.location(), pos, beCount);
            }
        } else {
            if (DEBUG_DISCOVERY) {
                ModLog.CONTAINER.debug("发现: 扫描判定无容器 dim={} chunk={} BE数={}", dim.location(), pos, beCount);
            }
            if (chunkSet.remove(pos)) {
                logContainerChunkEvicted(dim, pos, "重扫判定无容器", beCount);
            }
        }
    }

    /**
     * 获取指定维度中**当前可处理**的容器区块坐标集合的快照副本。
     *
     * <p>「可处理」= 缓存命中 **且** 该区块处于 <b>ticking 区</b>
     * （{@code ServerChunkCache.isPositionTicking} ⇒ {@code FullChunkStatus.BLOCK_TICKING}，
     * ticket level ≤ 32）。</p>
     *
     * <p>⚠️ <b>为什么必须过滤掉"已加载但不 tick"的最外一圈（33 圈）</b>（2026-09-18）：</p>
     * <ul>
     *   <li>各活物品逻辑会读<b>相邻一格</b>的方块（红石 {@code getSignal}、活漏斗邻居容器、
     *       大箱子另一半、活水车下方一格）。33 圈的邻居可能落在 34+ 的<b>生成余量圈（未加载）</b>
     *       ⇒ 读邻居会触发强制加载。</li>
     *   <li>反过来，ticking 区块是**可证明安全**的：{@code ChunkMap.prepareTickingChunk} 用
     *       {@code getChunkRangeFuture(holder, 1, ChunkStatus.FULL)} ⇒ ticking 区块的
     *       <b>3×3 邻域必然已是 FULL</b> ⇒ 一格距离的邻居永远已加载，读它免费。
     *       这正是原版"BE 只在 ≤31 跑 ⇒ 邻居必然已加载"那条不变量的现代形式。</li>
     *   <li>附带效果：被强制加载/钉住的 33 圈区块不再被处理 ⇒ 不再读它的邻居
     *       ⇒ <b>加载区无法逐圈外扩</b>。</li>
     * </ul>
     *
     * <p>注意：<b>扫描（{@link #flushPendingRescans}）同样要求区块已 ticking（BE 权威）</b>，
     * 未就绪请求留在队列中轮转，超过宽限期剔除；之后真正跨入 block-ticking 时由
     * ticket 档位变化事件重新入队。本方法只过滤当前缓存集合中仍在 ticking 的区块，二者判据一致。</p>
     *
     * <p>返回副本而非原始集合的视图，确保调用方在遍历时不会被事件回调
     * （如区块加载/卸载）对底层集合的修改影响，避免 ConcurrentModification。</p>
     *
     * @param level 服务端世界
     * @return 可处理区块坐标集合的快照副本；没有则返回空集合
     */
    public Set<ChunkPos> getProcessableChunks(ServerLevel level) {
        Set<ChunkPos> raw = chunkCache.get(level.dimension());
        if (raw == null || raw.isEmpty()) return Collections.emptySet();

        var chunkSource = level.getChunkSource();
        Set<ChunkPos> result = new ObjectOpenHashSet<>(raw.size());
        for (ChunkPos pos : raw) {
            if (chunkSource.isPositionTicking(pos.toLong())) {
                result.add(pos);
            }
        }
        return result;
    }

    /** 清空所有缓存（用于服务端关闭或维度卸载等场景） */
    public void clear() {
        chunkCache.clear();
        lastCleanupTick.clear();
        pendingRescans.clear();
        pendingStuck.clear();
    }

    /** 从缓存中移除指定区块（自清洁，由 tick 循环调用） */
    public void removeChunk(ResourceKey<Level> dim, ChunkPos pos) {
        Set<ChunkPos> chunkSet = chunkCache.get(dim);
        if (chunkSet != null && chunkSet.remove(pos)) {
            PerfMetrics.recordCacheSelfClean();
            logContainerChunkEvicted(dim, pos, "tick 循环判定无容器", -1);
        }
    }

    /**
     * 「曾发现的容器区块被移出发现缓存」的观测点（2026-11-21）。
     *
     * <p>合法成因只有「区块内已无容器」（容器被拆 / 被替换）。若无对应成因却频发，
     * 即区块发现同族回归的直接信号 —— 2026-11-21 修复的「走远回来箱子停 tick」
     * 正是此处被误触发（pending 窗口扫描误判无容器）。{@code cleanupStaleEntries}
     * 的卸载清理不走此点：区块已不在世界，属正确回收。</p>
     */
    private static void logContainerChunkEvicted(ResourceKey<Level> dim, ChunkPos pos, String reason, int beCount) {
        if (beCount >= 0) {
            ModLog.CONTAINER.warn("[容器发现] 曾发现的容器区块被移出缓存 dim={} chunk={} 原因={} BE数={}",
                dim.location(), pos, reason, beCount);
        } else {
            ModLog.CONTAINER.warn("[容器发现] 曾发现的容器区块被移出缓存 dim={} chunk={} 原因={}",
                dim.location(), pos, reason);
        }
    }

    /**
     * 定期清理缓存中已不再加载的区块。
     *
     * 与 onChunkUnload 不同，此方法作为兜底机制，防止卸载事件未覆盖的路径
     * （`ChunkEvent.Unload` 只在 `pendingUnloads` 命中且区块是 `LevelChunk` 时发出）
     * 导致已卸载区块残留在缓存中。每隔 intervalTicks 执行一次清理。
     *
     * @param level         服务端世界
     * @param intervalTicks 清理间隔（tick）
     */
    public void cleanupStaleEntries(ServerLevel level, int intervalTicks) {
        ResourceKey<Level> dim = level.dimension();
        long gameTime = level.getGameTime();

        Long lastCleanup = lastCleanupTick.get(dim);
        if (lastCleanup == null) {
            lastCleanupTick.put(dim, gameTime);
            return;
        }
        if (gameTime - lastCleanup < intervalTicks) {
            return;
        }
        lastCleanupTick.put(dim, gameTime);

        Set<ChunkPos> chunkSet = chunkCache.get(dim);
        if (chunkSet == null || chunkSet.isEmpty()) return;

        var toRemove = new java.util.ArrayList<ChunkPos>();
        for (ChunkPos pos : chunkSet) {
            if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null) {
                toRemove.add(pos);
            }
        }
        for (ChunkPos pos : toRemove) {
            chunkSet.remove(pos);
        }
        if (!toRemove.isEmpty() && DEBUG_DISCOVERY) {
            ModLog.CONTAINER.debug("cleanupStaleEntries removed {} chunks in {}: {}",
                    toRemove.size(), dim.location(), toRemove);
        }
    }

    public int getCacheSize(ResourceKey<Level> dim) {
        Set<ChunkPos> chunkSet = chunkCache.get(dim);
        return chunkSet == null ? 0 : chunkSet.size();
    }

    /** 指定区块是否已在发现缓存中（只读；单容器体检用）。 */
    public boolean isChunkDiscovered(ResourceKey<Level> dim, ChunkPos pos) {
        Set<ChunkPos> chunkSet = chunkCache.get(dim);
        return chunkSet != null && chunkSet.contains(pos);
    }

    /** 指定区块是否还有待重扫请求在排队（只读；单容器体检用）。 */
    public boolean isRescanPending(ResourceKey<Level> dim, ChunkPos pos) {
        var pending = pendingRescans.get(dim);
        return pending != null && pending.containsKey(pos);
    }

    /** 本维度待重扫队列规模（只读；BE 权威门引入滞留轮转后的代价观测量）。 */
    public int pendingRescanCount(ResourceKey<Level> dim) {
        var pending = pendingRescans.get(dim);
        return pending == null ? 0 : pending.size();
    }

    /** 指定维度是否还留有兜底清理时间戳（只读；维度卸载回收守卫生成）。 */
    public boolean hasCleanupTimestamp(ResourceKey<Level> dim) {
        return lastCleanupTick.containsKey(dim);
    }

    /** 指定维度是否处于无进展待重扫计时中（只读；告警计时回归守卫用）。 */
    boolean isPendingStuckTracked(ResourceKey<Level> dim) {
        return pendingStuck.containsKey(dim);
    }

    /**
     * 生成一行「缓存 / 加载」统计，供日志与调试命令共用（{@code /living_monitor cache}）。
     *
     * <p>为什么要把 <b>loaded 区块数</b> 和缓存规模一起输出：这是判断"强制加载 / 钉住 /
     * 逐圈外扩"是否真的发生的<b>唯一直接观测量</b>（见 {@link #getProcessableChunks} 的说明）。</p>
     *
     * <p>读法：玩家站着不动时反复采样。`loaded区块` 若持续增长、或明显超过括号里的视距基准
     * （多出来的是出生点/强制加载/被钉住的区块），说明存在"视距之外仍被加载"的区块。</p>
     *
     * @param level 服务端世界
     * @return 形如 {@code dim=overworld 缓存区块=12 可处理=10 loaded区块=631（视距12基准625）}
     */
    public String describeCacheStats(ServerLevel level) {
        int viewDistance = level.getServer().getPlayerList().getViewDistance();
        int baseline = (2 * viewDistance + 1) * (2 * viewDistance + 1);
        String stats = String.format("dim=%s 缓存区块=%d 可处理=%d loaded区块=%d 待重扫=%d（视距%d基准%d）",
            level.dimension().location(),
            getCacheSize(level.dimension()),
            getProcessableChunks(level).size(),
            level.getChunkSource().getLoadedChunksCount(),
            pendingRescanCount(level.dimension()),
            viewDistance,
            baseline);
        if (!onDemandMode.getAsBoolean()) return stats;
        return stats + String.format(" 按需登记=%d（旧发现计数不适用）",
            OnDemandBlockContainers.loadedEntryCount(level));
    }
}