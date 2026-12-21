package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.mockito.Mockito.mockStatic;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.MockedStatic;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 区块加载死锁回归守卫（2026-09-18）+ 重扫 BE 权威门（2026-11-21，未 ticking 不判定、升 ticking 补发现）。
 *
 * <p>背景：{@code ChunkEvent.Load} 在区块 FULL 任务的主线程回调里触发
 * （{@code ChunkStatusTasks.full()} → {@code EVENT_BUS.post(...)}）。在这个回调里做世界交互
 * （尤其是能力查询）会执行第三方能力提供者，其中有些会去查别的区块的方块实体 →
 * 触发同步区块加载 → {@code managedBlock} + {@code join} 等一个只能由主线程自己推进的
 * chunk future ⇒ 服务端线程自等自冻结。实测触发者：某模组的 {@code BeltBlockEntity}
 * （跨区块传送带必卡，同区块不卡 —— 原版 {@code ChunkHolder.currentlyLoading} 旁路只覆盖
 * "正在加载的那个区块本身"）。</p>
 *
 * <p>所以这里钉住三条不变量：</p>
 * <ol>
 *   <li><b>红线</b>：{@code onChunkLoad} 里除纯 getter（{@code dimension()}）外不得有任何
 *       level 交互 —— 用 {@code verifyNoMoreInteractions} 把整个方法钉死；</li>
 *   <li><b>不丢</b>：登记的区块会在下一 tick 的 {@code flushPendingRescans} 里被真正扫描，
 *       容器照常进缓存（修死锁不能顺手把容器发现弄丢）；</li>
 *   <li><b>不主动加载</b>：延后重扫只用 {@code getChunkNow}，区块没到 FULL 就跳过。</li>
 * </ol>
 */
class ContainerChunkCacheChunkLoadTest {

    private ContainerChunkCache cache;

    @BeforeEach
    void setUp() {
        cache = ContainerChunkCache.getInstance();
        cache.clear(); // 单例 + 静态状态：跨用例必须清干净，否则用例互相污染
    }

    @AfterEach
    void tearDown() {
        cache.clear();
    }

    // ---------- 替身 ----------
    // ⚠️ 每个 helper 都必须作为独立语句调用：把 stubbing helper 塞进另一个
    //    when(...).thenReturn(...) 的参数里会触发 UnfinishedStubbingException。

    private static ServerLevel mockLevel() {
        ServerLevel level = Mockito.mock(ServerLevel.class);
        Mockito.when(level.dimension()).thenReturn(Level.OVERWORLD);
        return level;
    }

    private static LevelChunk mockChunk(ServerLevel level, ChunkPos pos) {
        LevelChunk chunk = Mockito.mock(LevelChunk.class);
        Mockito.when(chunk.getLevel()).thenReturn(level); // ChunkEvent 构造会读它
        Mockito.when(chunk.getPos()).thenReturn(pos);
        return chunk;
    }

    /** 一个「含 1 个容器」的区块替身（能力查询返回非 null → 会被判为容器区块） */
    private static LevelChunk containerChunk(ServerLevel level, ChunkPos pos) {
        BlockPos bePos = new BlockPos(pos.getMinBlockX(), 64, pos.getMinBlockZ());
        BlockEntity be = Mockito.mock(BlockEntity.class);
        Mockito.when(be.getBlockPos()).thenReturn(bePos);

        LevelChunk chunk = mockChunk(level, pos);
        Mockito.when(chunk.getBlockEntities()).thenReturn(Map.of(bePos, be));
        Mockito.when(level.getCapability(Capabilities.ItemHandler.BLOCK, bePos, null))
               .thenReturn(Mockito.mock(IItemHandler.class));
        return chunk;
    }

    /**
     * 让 {@code getChunkNow} 按坐标从 {@code loaded} 里取区块（取不到 = null = 还没到 FULL）。
     * <p>同时把这些区块默认标为 <b>ticking</b>（loaded 且 tick，即"可处理"）——
     * 需要模拟"已加载但不 tick"（33 圈危险带）的用例自行覆盖 {@code isPositionTicking}。</p>
     */
    private static ServerChunkCache mockChunkSource(ServerLevel level, Map<Long, LevelChunk> loaded) {
        ServerChunkCache source = Mockito.mock(ServerChunkCache.class);
        Mockito.when(source.getChunkNow(Mockito.anyInt(), Mockito.anyInt()))
               .thenAnswer(inv -> loaded.get(ChunkPos.asLong(
                   inv.getArgument(0, Integer.class), inv.getArgument(1, Integer.class))));
        for (long packed : loaded.keySet()) {
            Mockito.when(source.isPositionTicking(packed)).thenReturn(true);
        }
        Mockito.when(level.getChunkSource()).thenReturn(source);
        return source;
    }

    /** 走完整事件入口登记一个区块（被测路径，不直接调私有方法） */
    private void fireChunkLoad(ServerLevel level, ChunkPos pos) {
        cache.onChunkLoad(new ChunkEvent.Load(mockChunk(level, pos), true));
    }

    /** 走 ticket 事件入口模拟一次档位回升（复用 holder 恢复不发 Load） */
    private void fireTicketLevelChange(ServerLevel level, ChunkPos pos, int oldLevel, int newLevel) {
        cache.onChunkTicketLevelChanged(new ChunkTicketLevelUpdatedEvent(level, pos.toLong(), oldLevel, newLevel, null));
    }

    // ---------- 1. 红线：事件里不碰世界 ----------

    @Test
    @DisplayName("红线：ChunkEvent.Load 里除 dimension() 外不得有任何 level 交互（否则触发同步区块加载 → 死锁）")
    void chunkLoad_neverTouchesLevel() {
        ServerLevel level = mockLevel();

        fireChunkLoad(level, new ChunkPos(3, 7));

        // dimension() 是纯 getter（登记待重扫需要它）；除此之外一次 level 调用都不许有。
        // 刻意不逐条 verify(never()) —— 列不全，将来在事件里加别的世界调用会漏网。
        Mockito.verify(level).dimension();
        Mockito.verifyNoMoreInteractions(level);
    }

    @Test
    @DisplayName("按需模式下加载、放置和破坏都不安排普通区块重扫")
    void onDemandEventsDoNotScheduleDiscovery() {
        ServerLevel level = mockLevel();
        var pos = new ChunkPos(3, 7);
        var chunk = containerChunk(level, pos);
        mockChunkSource(level, Map.of(pos.toLong(), chunk));
        var placement = Mockito.mock(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent.class);
        Mockito.when(placement.getLevel()).thenReturn(level);
        var breaking = Mockito.mock(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent.class);
        Mockito.when(breaking.getLevel()).thenReturn(level);
        Mockito.when(breaking.getPos()).thenReturn(new BlockPos(pos.getMinBlockX(), 64, pos.getMinBlockZ()));

        cache.setOnDemandMode(() -> true);
        try {
            cache.onChunkLoad(new ChunkEvent.Load(chunk, true));
            cache.onChunkLoad(new ChunkEvent.Load(chunk, false));
            cache.onBlockPlace(placement);
            cache.onBlockBreak(breaking);
            cache.flushPendingRescans(level);
            Mockito.verify(chunk, Mockito.never()).getBlockEntities();
            Mockito.verify(level, Mockito.never()).getCapability(Mockito.eq(Capabilities.ItemHandler.BLOCK),
                Mockito.any(BlockPos.class), Mockito.isNull());
            assertEquals(0, cache.getCacheSize(Level.OVERWORLD));
        } finally {
            cache.setOnDemandMode(() -> !com.qiqi.li.living.config.GameplayConfig.scanBlockContainers());
        }
    }

    // ---------- 2. 不丢：下一 tick 照常发现容器 ----------

    @Test
    @DisplayName("不丢：事件只登记，下一 tick flush 时容器照常进缓存")
    void deferredRescan_discoversContainer() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);

        fireChunkLoad(level, pos);
        assertFalse(cache.getProcessableChunks(level).contains(pos),
            "事件阶段不该扫描（扫描会死锁），此时缓存里不应有它");

        LevelChunk chunk = containerChunk(level, pos);
        mockChunkSource(level, Map.of(pos.toLong(), chunk));

        cache.flushPendingRescans(level);

        assertTrue(cache.getProcessableChunks(level).contains(pos),
            "延后重扫必须补上容器发现 —— 修死锁不能把功能一起修掉");
        assertEquals(1, cache.getCacheSize(Level.OVERWORLD));
    }

    // ---------- 2b. 复用 holder 恢复：不发 Load，靠 ticket 回升补登记 ----------

    @Test
    @DisplayName("复用 holder 不发 Load：ticket 回升把区块补入队，flush 后容器照常进缓存")
    void ticketLevelChange_recoversWithoutLoadEvent() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);

        // 不发 ChunkEvent.Load；只发 ticket 回升（卸载档 33 → 活跃档 31）
        fireTicketLevelChange(level, pos, 33, 31);
        assertTrue(cache.isRescanPending(Level.OVERWORLD, pos),
            "复用恢复不发 Load，ticket 回升必须补入队");

        LevelChunk chunk = containerChunk(level, pos);
        mockChunkSource(level, Map.of(pos.toLong(), chunk));
        cache.flushPendingRescans(level);

        assertTrue(cache.getProcessableChunks(level).contains(pos));
        assertEquals(1, cache.getCacheSize(Level.OVERWORLD));
    }

    @Test
    @DisplayName("红线：ticket 事件里除 dimension() 外不得有任何 level 交互")
    void ticketLevelChange_neverTouchesLevel() {
        ServerLevel level = mockLevel();

        fireTicketLevelChange(level, new ChunkPos(3, 7), 33, 31);

        Mockito.verify(level).dimension();
        Mockito.verifyNoMoreInteractions(level);
    }

    @Test
    @DisplayName("回落：ticket 退到不活跃档（new≥old）不安排重扫")
    void ticketLevelChange_doesNotScheduleOnDowngrade() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);

        fireTicketLevelChange(level, pos, 31, 33);

        assertFalse(cache.isRescanPending(Level.OVERWORLD, pos));
    }

    @Test
    @DisplayName("边界圈：ticket 只降到 FULL(33) 不入队，跨入 block-ticking(32) 才入队")
    void ticketLevelChange_onlyEnqueuesWhenEnteringBlockTicking() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);

        fireTicketLevelChange(level, pos, 35, 33);
        assertFalse(cache.isRescanPending(Level.OVERWORLD, pos),
            "FULL(33) 外圈不 tick，入队只会常驻待重扫队列空转");

        fireTicketLevelChange(level, pos, 33, 32);
        assertTrue(cache.isRescanPending(Level.OVERWORLD, pos),
            "跨入 block-ticking 档位才安排重扫");
    }

    @Test
    @DisplayName("按需模式：ticket 回升也不安排普通区块重扫")
    void onDemandTicketChangeDoesNotScheduleDiscovery() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);
        LevelChunk chunk = containerChunk(level, pos);
        mockChunkSource(level, Map.of(pos.toLong(), chunk));

        cache.setOnDemandMode(() -> true);
        try {
            fireTicketLevelChange(level, pos, 33, 31);
            cache.flushPendingRescans(level);
            Mockito.verify(chunk, Mockito.never()).getBlockEntities();
            Mockito.verify(level, Mockito.never()).getCapability(Mockito.eq(Capabilities.ItemHandler.BLOCK),
                Mockito.any(BlockPos.class), Mockito.isNull());
            assertEquals(0, cache.getCacheSize(Level.OVERWORLD));
        } finally {
            cache.setOnDemandMode(() -> !com.qiqi.li.living.config.GameplayConfig.scanBlockContainers());
        }
    }

    @Test
    @DisplayName("按需卸载：转发 OnDemand 摘除条目")
    void chunkUnload_forwardsToOnDemandOnlyInOnDemandMode() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);
        LevelChunk chunk = mockChunk(level, pos);
        OnDemandBlockContainers onDemand = Mockito.mock(OnDemandBlockContainers.class);

        try (MockedStatic<OnDemandBlockContainers> mocked = mockStatic(OnDemandBlockContainers.class)) {
            mocked.when(OnDemandBlockContainers::getInstance).thenReturn(onDemand);

            cache.setOnDemandMode(() -> true);
            try {
                cache.onChunkUnload(new ChunkEvent.Unload(chunk));
                Mockito.verify(onDemand).onChunkUnload(level, chunk);
            } finally {
                cache.setOnDemandMode(() -> !com.qiqi.li.living.config.GameplayConfig.scanBlockContainers());
            }
        }
    }

    @Test
    @DisplayName("按需加载：转发 OnDemand 登记恢复")
    void chunkLoad_forwardsToOnDemandInOnDemandMode() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);
        LevelChunk chunk = mockChunk(level, pos);
        OnDemandBlockContainers onDemand = Mockito.mock(OnDemandBlockContainers.class);

        try (MockedStatic<OnDemandBlockContainers> mocked = mockStatic(OnDemandBlockContainers.class)) {
            mocked.when(OnDemandBlockContainers::getInstance).thenReturn(onDemand);

            cache.setOnDemandMode(() -> true);
            try {
                cache.onChunkLoad(new ChunkEvent.Load(chunk, true));
                Mockito.verify(onDemand).onChunkLoad(level, chunk);
            } finally {
                cache.setOnDemandMode(() -> !com.qiqi.li.living.config.GameplayConfig.scanBlockContainers());
            }
        }
    }

    @Test
    @DisplayName("按需维度卸载：转发 OnDemand 清空维度记录")
    void levelUnload_forwardsToOnDemandInOnDemandMode() {
        ServerLevel level = mockLevel();
        OnDemandBlockContainers onDemand = Mockito.mock(OnDemandBlockContainers.class);

        try (MockedStatic<OnDemandBlockContainers> mocked = mockStatic(OnDemandBlockContainers.class)) {
            mocked.when(OnDemandBlockContainers::getInstance).thenReturn(onDemand);

            cache.setOnDemandMode(() -> true);
            try {
                cache.onLevelUnload(new LevelEvent.Unload(level));
                Mockito.verify(onDemand).onLevelUnload(level);
            } finally {
                cache.setOnDemandMode(() -> !com.qiqi.li.living.config.GameplayConfig.scanBlockContainers());
            }
        }
    }

    // ---------- 3. 限量：剩余留到下一 tick，不丢 ----------

    @Test
    @DisplayName("限量：单 tick 最多扫 MAX_RESCANS_PER_TICK 个，剩余留到下一 tick 且不丢")
    void flush_isBudgeted_remainderCarriedOver() {
        int total = ContainerChunkCache.MAX_RESCANS_PER_TICK + 1;

        ServerLevel level = mockLevel();
        Map<Long, LevelChunk> loaded = new HashMap<>();
        for (int i = 0; i < total; i++) {
            ChunkPos pos = new ChunkPos(i, 0);
            fireChunkLoad(level, pos);
            loaded.put(pos.toLong(), containerChunk(level, pos));
        }
        mockChunkSource(level, loaded);

        cache.flushPendingRescans(level);
        assertEquals(ContainerChunkCache.MAX_RESCANS_PER_TICK, cache.getCacheSize(Level.OVERWORLD),
            "单 tick 只扫限量个（区块加载会成批涌入，避免峰值堆到同一 tick）");

        cache.flushPendingRescans(level);
        assertEquals(total, cache.getCacheSize(Level.OVERWORLD),
            "剩余的必须留到下一 tick 继续，不能丢");
    }

    // ---------- 4. 不主动加载区块 ----------

    @Test
    @DisplayName("不主动加载：区块还没到 FULL → 跳过，不调 getChunk 强载")
    void flush_skipsChunkNotLoadedYet() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);

        fireChunkLoad(level, pos);

        ServerChunkCache source = mockChunkSource(level, Map.of()); // getChunkNow 一律 null

        cache.flushPendingRescans(level);

        assertEquals(0, cache.getCacheSize(Level.OVERWORLD));
        Mockito.verify(source, Mockito.never())
               .getChunk(Mockito.anyInt(), Mockito.anyInt(), Mockito.any(), Mockito.anyBoolean());
    }

    @Test
    @DisplayName("重载：首次重扫未就绪，之后没有第二次 Load 事件也能发现容器")
    void flush_retriesUnavailableChunkWithoutAnotherLoadEvent() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        ServerChunkCache source = mockChunkSource(level, loaded);
        Mockito.when(source.isPositionTicking(pos.toLong())).thenReturn(true);

        fireChunkLoad(level, pos);
        cache.flushPendingRescans(level);
        assertEquals(0, cache.getCacheSize(Level.OVERWORLD), "尚未就绪，不能提前判为容器");

        loaded.put(pos.toLong(), containerChunk(level, pos));
        cache.flushPendingRescans(level);

        assertTrue(cache.getProcessableChunks(level).contains(pos),
            "Load 只发生一次；未就绪不能丢弃请求，否则重载后容器永不 tick");
        Mockito.verify(source, Mockito.never())
               .getChunk(Mockito.anyInt(), Mockito.anyInt(), Mockito.any(), Mockito.anyBoolean());
    }

    @Test
    @DisplayName("滞留超时：超过宽限期仍未就绪即剔除，之后跨入 ticking 仍可重新入队发现")
    void flush_dropsNeverReadyPendingAfterMaxAge_andTicketPromotionRecovers() {
        ServerLevel level = mockLevel();
        AtomicLong gameTime = mockGameTime(level);
        ChunkPos pos = new ChunkPos(3, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        ServerChunkCache source = mockChunkSource(level, loaded);

        fireChunkLoad(level, pos);
        cache.flushPendingRescans(level);
        assertEquals(1, cache.pendingRescanCount(Level.OVERWORLD), "宽限期内必须保留请求");

        gameTime.set(ContainerChunkCache.PENDING_RESCAN_MAX_AGE_TICKS - 1L);
        cache.flushPendingRescans(level);
        assertEquals(1, cache.pendingRescanCount(Level.OVERWORLD), "未到宽限期不能提前丢弃");

        gameTime.set(ContainerChunkCache.PENDING_RESCAN_MAX_AGE_TICKS + 1L);
        cache.flushPendingRescans(level);
        assertEquals(0, cache.pendingRescanCount(Level.OVERWORLD),
            "超过宽限期必须剔除，否则永不 ticking 的外圈区块会每 tick 空转");

        loaded.put(pos.toLong(), containerChunk(level, pos));
        Mockito.when(source.isPositionTicking(pos.toLong())).thenReturn(true);
        fireTicketLevelChange(level, pos, 33, 32);
        cache.flushPendingRescans(level);
        assertTrue(cache.getProcessableChunks(level).contains(pos),
            "真正升到 ticking 时 ticket 事件会重新入队并补发现");
    }

    @Test
    @DisplayName("告警计时：本拍有扫描进展不累计待重扫卡死；整拍无进展才计入，有进展即清零")
    void flush_pendingStuckTimerResetsOnProgress() {
        ServerLevel level = mockLevel();
        mockGameTime(level);
        ChunkPos blocked = new ChunkPos(3, 7);
        ChunkPos ready = new ChunkPos(4, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(ready.toLong(), containerChunk(level, ready));
        ServerChunkCache source = mockChunkSource(level, loaded);

        fireChunkLoad(level, blocked);
        fireChunkLoad(level, ready);
        cache.flushPendingRescans(level);
        assertTrue(cache.getProcessableChunks(level).contains(ready), "同拍的就绪区块必须照常扫描");
        assertFalse(cache.isPendingStuckTracked(Level.OVERWORLD),
            "本拍已扫描区块 = 队列有推进，不能开始累计卡死告警");

        cache.flushPendingRescans(level);
        assertTrue(cache.isPendingStuckTracked(Level.OVERWORLD),
            "整拍没有任何扫描 / 剔除进展且仍有未就绪请求，才累计卡死告警");

        ChunkPos readyLater = new ChunkPos(5, 7);
        fireChunkLoad(level, readyLater);
        loaded.put(readyLater.toLong(), containerChunk(level, readyLater));
        Mockito.when(source.isPositionTicking(readyLater.toLong())).thenReturn(true);
        cache.flushPendingRescans(level);
        assertTrue(cache.getProcessableChunks(level).contains(readyLater));
        assertFalse(cache.isPendingStuckTracked(Level.OVERWORLD),
            "重新出现扫描进展后必须清零旧计时，避免队列正常推进仍发 WARN");
    }

    @Test
    @DisplayName("重试公平性：未就绪请求不能反复占满预算，后面的已就绪区块必须被扫描")
    void flush_unavailableChunksDoNotStarveReadyChunks() {
        ServerLevel level = mockLevel();
        Map<Long, LevelChunk> loaded = new HashMap<>();
        ServerChunkCache source = mockChunkSource(level, loaded);
        java.util.List<ChunkPos> requested = new java.util.ArrayList<>();
        int budget = ContainerChunkCache.MAX_RESCANS_PER_TICK;
        for (int i = 0; i <= budget; i++) {
            ChunkPos pos = new ChunkPos(i, 0);
            requested.add(pos);
            fireChunkLoad(level, pos);
        }

        // 首拍所有请求均未就绪；选实际未被尝试的那个区块在下一拍就绪。
        cache.flushPendingRescans(level);
        var xs = org.mockito.ArgumentCaptor.forClass(Integer.class);
        var zs = org.mockito.ArgumentCaptor.forClass(Integer.class);
        Mockito.verify(source, Mockito.times(budget)).getChunkNow(xs.capture(), zs.capture());
        java.util.Set<ChunkPos> attempted = new java.util.HashSet<>();
        for (int i = 0; i < xs.getAllValues().size(); i++) {
            attempted.add(new ChunkPos(xs.getAllValues().get(i), zs.getAllValues().get(i)));
        }
        ChunkPos ready = requested.stream().filter(pos -> !attempted.contains(pos)).findFirst().orElseThrow();
        loaded.put(ready.toLong(), containerChunk(level, ready));
        Mockito.when(source.isPositionTicking(ready.toLong())).thenReturn(true);

        cache.flushPendingRescans(level);
        assertTrue(cache.getProcessableChunks(level).contains(ready),
            "重试必须排到未尝试请求之后，不能让未就绪区块饿死后面的区块");

        // 最初失败的请求同样必须保留，不得以丢弃它们换取公平性。
        for (ChunkPos pos : requested) {
            if (pos.equals(ready)) continue;
            loaded.put(pos.toLong(), containerChunk(level, pos));
            Mockito.when(source.isPositionTicking(pos.toLong())).thenReturn(true);
        }
        cache.flushPendingRescans(level);
        assertEquals(requested.size(), cache.getCacheSize(Level.OVERWORLD),
            "全部就绪后应发现全部容器，首拍失败的请求不能丢");
    }

    @Test
    @DisplayName("卸载：撤销未完成重扫，不查询世界；之后重新加载可再次登记")
    void chunkUnload_cancelsPendingRescanAndAllowsReload() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(pos.toLong(), containerChunk(level, pos));
        ServerChunkCache source = mockChunkSource(level, loaded);

        fireChunkLoad(level, pos);
        Mockito.clearInvocations(level, source);
        cache.onChunkUnload(new ChunkEvent.Unload(mockChunk(level, pos)));
        Mockito.verify(level, Mockito.atMostOnce()).dimension();
        Mockito.verifyNoMoreInteractions(level);
        Mockito.verifyNoInteractions(source);

        cache.flushPendingRescans(level);
        Mockito.verifyNoInteractions(source);
        assertEquals(0, cache.getCacheSize(Level.OVERWORLD), "已卸载请求必须撤销");

        fireChunkLoad(level, pos);
        cache.flushPendingRescans(level);
        assertTrue(cache.getProcessableChunks(level).contains(pos), "重新加载不能被旧的撤销状态挡住");
    }

    @Test
    @DisplayName("卸载：已经延期的重扫也必须撤销，之后不再查询该区块")
    void chunkUnload_cancelsDeferredRetry() {
        ServerLevel level = mockLevel();
        ChunkPos pos = new ChunkPos(3, 7);
        ServerChunkCache source = mockChunkSource(level, Map.of());

        fireChunkLoad(level, pos);
        cache.flushPendingRescans(level);
        cache.onChunkUnload(new ChunkEvent.Unload(mockChunk(level, pos)));
        Mockito.clearInvocations(source);

        cache.flushPendingRescans(level);
        Mockito.verifyNoInteractions(source);
    }

    @Test
    @DisplayName("重扫重入：能力查询期间卸载另一个待扫区块，撤销立即生效且不破坏队列")
    void flush_honorsUnloadDuringCapabilityQuery() {
        ServerLevel level = mockLevel();
        ChunkPos first = new ChunkPos(3, 7);
        ChunkPos unloaded = new ChunkPos(4, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(first.toLong(), containerChunk(level, first));
        loaded.put(unloaded.toLong(), containerChunk(level, unloaded));
        ServerChunkCache source = mockChunkSource(level, loaded);
        BlockPos firstBe = new BlockPos(first.getMinBlockX(), 64, first.getMinBlockZ());
        IItemHandler handler = Mockito.mock(IItemHandler.class);
        Mockito.when(level.getCapability(Capabilities.ItemHandler.BLOCK, firstBe, null))
               .thenAnswer(inv -> {
                   cache.onChunkUnload(new ChunkEvent.Unload(mockChunk(level, unloaded)));
                   return handler;
               });

        fireChunkLoad(level, first);
        fireChunkLoad(level, unloaded);
        cache.flushPendingRescans(level);

        assertTrue(cache.getProcessableChunks(level).contains(first));
        assertFalse(cache.getProcessableChunks(level).contains(unloaded),
            "能力查询可触发事件重入；卸载撤销必须作用于正在消费的队列");
        Mockito.verify(source, Mockito.never()).getChunkNow(unloaded.x, unloaded.z);
    }

    // ---------- 5. 只处理 ticking 区（防止跨区块强制加载） ----------

    @Test
    @DisplayName("只处理 ticking 区：最外一圈（33 圈）被排除；发现延后到升 ticking，由保留的重试请求补上")
    void processableChunks_excludesNonTickingButDiscoversAfterPromotion() {
        ServerLevel level = mockLevel();
        ChunkPos ticking = new ChunkPos(1, 1);
        ChunkPos dangerRing = new ChunkPos(2, 2); // 已加载但不 tick = 危险带

        fireChunkLoad(level, ticking);
        fireChunkLoad(level, dangerRing);

        LevelChunk tickingChunk = containerChunk(level, ticking);
        LevelChunk ringChunk = containerChunk(level, dangerRing);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(ticking.toLong(), tickingChunk);
        loaded.put(dangerRing.toLong(), ringChunk);
        ServerChunkCache source = mockChunkSource(level, loaded);
        Mockito.when(source.isPositionTicking(dangerRing.toLong())).thenReturn(false);

        cache.flushPendingRescans(level);
        assertEquals(1, cache.getCacheSize(Level.OVERWORLD),
            "BE 未权威（未 ticking）的区块不判定 —— blockEntities 可能不完整，此时扫描「无容器」是误判");

        var processable = cache.getProcessableChunks(level);
        assertTrue(processable.contains(ticking), "ticking 区块必须被处理");
        assertFalse(processable.contains(dangerRing),
            "已加载但不 tick 的区块必须排除 —— 它的邻居可能落在未加载的生成余量圈，读邻居会强制加载");

        // 区块提升到 ticking 没有对应事件 —— 保留的重试请求自身轮询补上发现，不能丢
        Mockito.when(source.isPositionTicking(dangerRing.toLong())).thenReturn(true);
        cache.flushPendingRescans(level);
        assertEquals(2, cache.getCacheSize(Level.OVERWORLD),
            "升 ticking 后 dangerRing 必须被补发现 —— 靠重试请求，不靠第二次 Load");
        assertTrue(cache.getProcessableChunks(level).contains(dangerRing));
    }

    // ---------- 6. 可观测性：验证钉住/外扩的唯一直接观测量 ----------

    @Test
    @DisplayName("可观测性：describeCacheStats 同时输出缓存规模与 loaded 区块数（含视距基准）")
    void describeCacheStats_reportsLoadedChunkCount() {
        ServerLevel level = mockLevel();
        MinecraftServer server = Mockito.mock(MinecraftServer.class);
        PlayerList playerList = Mockito.mock(PlayerList.class);
        Mockito.when(level.getServer()).thenReturn(server);
        Mockito.when(server.getPlayerList()).thenReturn(playerList);
        Mockito.when(playerList.getViewDistance()).thenReturn(12);

        ServerChunkCache source = Mockito.mock(ServerChunkCache.class);
        Mockito.when(source.getLoadedChunksCount()).thenReturn(631);
        Mockito.when(level.getChunkSource()).thenReturn(source);

        String line = cache.describeCacheStats(level);

        assertTrue(line.contains("loaded区块=631"), "必须输出 loaded 区块数，否则无法观测钉住/外扩：" + line);
        assertTrue(line.contains("基准625"), "视距 12 的基准 (2×12+1)² = 625，用于判断是否超出：" + line);
        assertTrue(line.contains("待重扫=0"), "必须输出待重扫队列规模（BE 权威门引入滞留轮转后的代价观测量）：" + line);
    }

    // ---------- 7. 每 tick 维护：兜底清理不依赖可处理区块 ----------

    @Test
    @DisplayName("维护：已卸载的缓存条目在下一次清理周期被移除")
    void maintain_removesUnloadedChunks() {
        ServerLevel level = mockLevel();
        AtomicLong gameTime = mockGameTime(level);
        ChunkPos pos = new ChunkPos(3, 7);

        fireChunkLoad(level, pos);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(pos.toLong(), containerChunk(level, pos));
        mockChunkSource(level, loaded);

        cache.maintain(level); // 首次维护：发现容器 + 初始化清理计时
        assertEquals(1, cache.getCacheSize(Level.OVERWORLD));

        loaded.clear(); // 模拟卸载：getChunkNow 返回 null
        gameTime.set(ContainerChunkCache.CLEANUP_INTERVAL_TICKS);
        cache.maintain(level);

        assertEquals(0, cache.getCacheSize(Level.OVERWORLD),
            "已卸载的区块必须被兜底清理，否则缓存与每 tick 遍历都会永久残留");
    }

    @Test
    @DisplayName("维度卸载：主动模式摘除发现缓存、清理时间戳与待重扫队列的本维度记录")
    void levelUnload_dropsAllDimensionScopedRecords() {
        ServerLevel level = mockLevel();
        mockGameTime(level);
        ChunkPos discovered = new ChunkPos(3, 7);
        ChunkPos pending = new ChunkPos(4, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(discovered.toLong(), containerChunk(level, discovered));
        mockChunkSource(level, loaded);

        fireChunkLoad(level, discovered);
        fireChunkLoad(level, pending); // 不在 loaded 里：留队待重扫
        cache.maintain(level);
        assertEquals(1, cache.getCacheSize(Level.OVERWORLD));
        assertEquals(1, cache.pendingRescanCount(Level.OVERWORLD));
        assertTrue(cache.hasCleanupTimestamp(Level.OVERWORLD));

        cache.onLevelUnload(new LevelEvent.Unload(level));

        assertEquals(0, cache.getCacheSize(Level.OVERWORLD), "发现缓存不得残留维度键");
        assertEquals(0, cache.pendingRescanCount(Level.OVERWORLD), "待重扫队列不得残留维度键");
        assertFalse(cache.hasCleanupTimestamp(Level.OVERWORLD), "清理时间戳不得残留维度键");
    }

    @Test
    @DisplayName("维护：本维度没有可处理区块时，清理照常执行（不能依赖处理阶段的早退）")
    void maintain_cleansEvenWhenNoProcessableChunks() {
        ServerLevel level = mockLevel();
        AtomicLong gameTime = mockGameTime(level);
        ChunkPos pos = new ChunkPos(3, 7);
        Map<Long, LevelChunk> loaded = new HashMap<>();
        loaded.put(pos.toLong(), containerChunk(level, pos));
        ServerChunkCache source = mockChunkSource(level, loaded);

        fireChunkLoad(level, pos);
        cache.maintain(level);
        assertEquals(1, cache.getCacheSize(Level.OVERWORLD), "先正常发现");

        // 模拟降级：区块已加载但不 tick —— 条目保留（卸载才清），维度无可处理区块
        Mockito.when(source.isPositionTicking(pos.toLong())).thenReturn(false);
        assertTrue(cache.getProcessableChunks(level).isEmpty(),
            "该维度没有任何可处理区块 —— 旧实现会在这里直接 return，连清理一起跳过");

        loaded.clear();
        gameTime.set(ContainerChunkCache.CLEANUP_INTERVAL_TICKS);
        cache.maintain(level);

        assertEquals(0, cache.getCacheSize(Level.OVERWORLD),
            "清理必须在处理阶段的早退之前执行");
    }

    // ---------- 8. 重扫隔离：第三方能力查询失败不中断其余 pending ----------

    @Test
    @DisplayName("重扫隔离：能力查询抛异常 ⇒ 该区块保守保留，其余区块照常发现")
    void flush_isolatesThrowingCapability() {
        ServerLevel level = mockLevel();
        ChunkPos bad = new ChunkPos(0, 0);
        ChunkPos good = new ChunkPos(1, 0);
        fireChunkLoad(level, bad);
        fireChunkLoad(level, good);

        BlockPos badPos = new BlockPos(bad.getMinBlockX(), 64, bad.getMinBlockZ());
        BlockEntity badBe = Mockito.mock(BlockEntity.class);
        Mockito.when(badBe.getBlockPos()).thenReturn(badPos);
        LevelChunk badChunk = mockChunk(level, bad);
        Mockito.when(badChunk.getBlockEntities()).thenReturn(Map.of(badPos, badBe));
        Mockito.when(level.getCapability(Capabilities.ItemHandler.BLOCK, badPos, null))
               .thenThrow(new RuntimeException("capability boom"));

        LevelChunk goodChunk = containerChunk(level, good);
        mockChunkSource(level, Map.of(bad.toLong(), badChunk, good.toLong(), goodChunk));

        assertDoesNotThrow(() -> cache.flushPendingRescans(level));

        var processable = cache.getProcessableChunks(level);
        assertTrue(processable.contains(bad), "能力查询失败 ⇒ 无法判断，区块必须保守保留");
        assertTrue(processable.contains(good), "一个区块失败不能中断其余 pending");
    }

    /** 可推进的 gameTime（清理按 gameTime 间隔触发） */
    private static AtomicLong mockGameTime(ServerLevel level) {
        AtomicLong gameTime = new AtomicLong();
        Mockito.when(level.getGameTime()).thenAnswer(inv -> gameTime.get());
        return gameTime;
    }
}
