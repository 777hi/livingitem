package com.qiqi.li.living.domain.tnt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.LevelLightEngine;

/**
 * 爆炸后**光照刷新**守卫（2026-09-22 初立 / 2026-12-30 补发包守卫）。
 *
 * <p>背景：玩家报告「活TNT爆炸后光照没有刷新，所有方块都黑黑的」。根因是大当量/超级模式
 * 为了性能**直接调 {@code LevelChunkSection.setBlockState()}**，绕过了
 * {@code LevelChunk.setBlockState()} —— 而原版把光照更新写在后者里
 * （{@code LevelChunk.java:258~270}）：
 * ① section 由非空变空 → {@code updateSectionStatus}；② 光照属性变化 → {@code checkBlock}。
 * 于是光照引擎完全不知道方块没了：天光柱高图仍认为地下被堵死 ⇒ 客户端收到的整区块包带着旧光照。</p>
 *
 * <p>本用例钉的是**接线、顺序与补发包**（真实光照计算要真世界，属游戏内验证范畴）：
 * 四条光照入口 + 完成后补发必须按序发生，少一步光照仍可能是旧的或客户端收不到。</p>
 *
 * <ol>
 *   <li><b>顺序红线</b>：{@code initializeLightSources()}（重建天光柱高图）**必须早于**
 *       {@code propagateLightSources()} —— 后者是按柱高图算天光的，高图是旧的 ⇒ 算出来还是黑的；</li>
 *   <li><b>section 空态</b>：按 {@code hasOnlyAir()} 上报，供原版维护截面状态
 *       （不等于丢弃旧方块光——邻接 section 非空时旧光仍需 ④ 显式减光）；</li>
 *   <li><b>section Y ≠ 索引</b>：必须用 {@code minSection + i}（世界最低段为负时直接传索引会错位）；</li>
 *   <li><b>减光</b>：被炸掉的发光方块要逐个 {@code checkBlock} ——
 *       {@code propagateLightSources} 只管增光，光源没了得靠这条把旧光降下来；</li>
 *   <li><b>补发包</b>：光照任务异步执行，必须在 {@code waitForPendingTasks} 完成后
 *       再发 {@code ClientboundLightUpdatePacket} —— {@code propagateLightSources}
 *       直接写 DataLayer 的天光不会登记 {@code sectionsAffectedByLightUpdates}，
 *       可见但非 ticking 的区块也不会由 {@code ChunkHolder} 自动发包。</li>
 * </ol>
 */
class ExplosionComponentLightTest {

    private static final ChunkPos CHUNK = new ChunkPos(3, 7);

    // ---------- 替身 ----------
    // ⚠️ 与 ExplosionLedgerTest 同样的纪律：stubbing 必须独立成句，
    //    塞进 when(...).thenReturn(...) 的参数里会触发 UnfinishedStubbingException。

    private static LevelChunkSection section(boolean onlyAir) {
        LevelChunkSection section = Mockito.mock(LevelChunkSection.class);
        when(section.hasOnlyAir()).thenReturn(onlyAir);
        return section;
    }

    private static LevelChunk chunk(int minSection, LevelChunkSection... sections) {
        LevelChunk chunk = Mockito.mock(LevelChunk.class);
        when(chunk.getPos()).thenReturn(CHUNK);
        when(chunk.getMinSection()).thenReturn(minSection);
        when(chunk.getSectionsCount()).thenReturn(sections.length);
        for (int i = 0; i < sections.length; i++) {
            when(chunk.getSection(i)).thenReturn(sections[i]);
        }
        return chunk;
    }

    private static ServerLevel level(LevelLightEngine lightEngine) {
        ServerLevel level = Mockito.mock(ServerLevel.class);
        when(level.getLightEngine()).thenReturn(lightEngine);
        return level;
    }

    // ---------- 1. 顺序红线 ----------

    @Test
    @DisplayName("四条光照入口按正确顺序调用：重建天光柱高图 → section 空态 → 重算本区块")
    void refresh_callsVanillaEntriesInOrder() {
        LevelLightEngine lightEngine = Mockito.mock(LevelLightEngine.class);
        ServerLevel level = level(lightEngine);
        LevelChunk chunk = chunk(0, section(true), section(false));

        ExplosionComponent.refreshLightAfterBulkEdit(level, chunk, List.of());

        InOrder order = inOrder(chunk, lightEngine);
        order.verify(chunk).initializeLightSources();
        order.verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, 0), true);
        order.verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, 1), false);
        order.verify(lightEngine).propagateLightSources(CHUNK);
    }

    // ---------- 2. section 空态 ----------

    @Test
    @DisplayName("section 空态按实际 hasOnlyAir 上报（供原版维护截面状态）")
    void refresh_reportsSectionEmptiness() {
        LevelLightEngine lightEngine = Mockito.mock(LevelLightEngine.class);
        ServerLevel level = level(lightEngine);
        LevelChunk chunk = chunk(0, section(false), section(true), section(false));

        ExplosionComponent.refreshLightAfterBulkEdit(level, chunk, List.of());

        verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, 0), false);
        verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, 1), true);
        verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, 2), false);
    }

    // ---------- 3. section Y ≠ 索引 ----------

    @Test
    @DisplayName("section Y 用 minSection + 索引换算（最低段为负时直接传索引会错位）")
    void refresh_usesSectionYNotIndex() {
        LevelLightEngine lightEngine = Mockito.mock(LevelLightEngine.class);
        ServerLevel level = level(lightEngine);
        LevelChunk chunk = chunk(-4, section(true), section(true));

        ExplosionComponent.refreshLightAfterBulkEdit(level, chunk, List.of());

        verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, -4), true);
        verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, -3), true);
        verify(lightEngine, never()).updateSectionStatus(SectionPos.of(CHUNK, 0), true);
    }

    // ---------- 4. 减光 ----------

    @Test
    @DisplayName("被炸掉的发光方块逐个 checkBlock（把残留旧光降下来）")
    void refresh_decreasesLightForRemovedEmitters() {
        LevelLightEngine lightEngine = Mockito.mock(LevelLightEngine.class);
        ServerLevel level = level(lightEngine);
        LevelChunk chunk = chunk(0, section(true));

        BlockPos torch = new BlockPos(10, 64, 20);
        BlockPos lava = new BlockPos(11, 30, 21);
        ExplosionComponent.refreshLightAfterBulkEdit(level, chunk, List.of(torch, lava));

        verify(lightEngine).checkBlock(torch);
        verify(lightEngine).checkBlock(lava);
    }

    @Test
    @DisplayName("没有发光方块被炸掉时不做无谓的 checkBlock")
    void refresh_skipsCheckBlockWhenNoEmittersRemoved() {
        LevelLightEngine lightEngine = Mockito.mock(LevelLightEngine.class);
        ServerLevel level = level(lightEngine);
        LevelChunk chunk = chunk(0, section(true));

        ExplosionComponent.refreshLightAfterBulkEdit(level, chunk, List.of());

        verify(lightEngine, never()).checkBlock(Mockito.any(BlockPos.class));
    }

    // ---------- 5. 光照任务完成后补发全量光照包 ----------

    @Test
    @DisplayName("waitForPendingTasks 完成后才发送 ClientboundLightUpdatePacket")
    void refresh_resyncsFullLightAfterPendingTasks() throws ReflectiveOperationException {
        ThreadedLevelLightEngine lightEngine = Mockito.mock(ThreadedLevelLightEngine.class);
        when(lightEngine.getLightSectionCount()).thenReturn(0);
        CompletableFuture<Void> pending = new CompletableFuture<>();
        Mockito.doReturn(pending).when(lightEngine).waitForPendingTasks(CHUNK.x, CHUNK.z);

        MinecraftServer server = Mockito.mock(MinecraftServer.class);
        when(server.isRunning()).thenReturn(true);
        doAnswer(inv -> {
            ((Runnable) inv.getArgument(0)).run();
            return null;
        }).when(server).execute(any(Runnable.class));
        ServerLevel level = level(lightEngine);
        when(level.getServer()).thenReturn(server);

        ServerChunkCache source = Mockito.mock(ServerChunkCache.class);
        ChunkMap chunkMap = Mockito.mock(ChunkMap.class);
        Field field = ServerChunkCache.class.getDeclaredField("chunkMap");
        field.setAccessible(true);
        field.set(source, chunkMap);
        when(level.getChunkSource()).thenReturn(source);
        ServerPlayer player = Mockito.mock(ServerPlayer.class);
        ServerGamePacketListenerImpl connection = Mockito.mock(ServerGamePacketListenerImpl.class);
        player.connection = connection;
        when(chunkMap.getPlayers(CHUNK, false)).thenReturn(List.of(player));

        LevelChunk chunk = chunk(0, section(true));
        BlockPos torch = new BlockPos(10, 64, 20);
        ExplosionComponent.refreshLightAfterBulkEdit(level, chunk, List.of(torch));

        InOrder order = inOrder(chunk, lightEngine);
        order.verify(chunk).initializeLightSources();
        order.verify(lightEngine).updateSectionStatus(SectionPos.of(CHUNK, 0), true);
        order.verify(lightEngine).propagateLightSources(CHUNK);
        order.verify(lightEngine).checkBlock(torch);
        order.verify(lightEngine).waitForPendingTasks(CHUNK.x, CHUNK.z);
        verifyNoInteractions(connection);

        pending.complete(null);

        ArgumentCaptor<ClientboundLightUpdatePacket> packets =
            ArgumentCaptor.forClass(ClientboundLightUpdatePacket.class);
        verify(connection).send(packets.capture());
        assertEquals(CHUNK.x, packets.getValue().getX());
        assertEquals(CHUNK.z, packets.getValue().getZ());
    }

    @Test
    @DisplayName("服务端已停止时不再补发光照包")
    void resync_skipsWhenServerStopped() {
        ThreadedLevelLightEngine lightEngine = Mockito.mock(ThreadedLevelLightEngine.class);
        Mockito.doReturn(CompletableFuture.completedFuture(null))
            .when(lightEngine).waitForPendingTasks(CHUNK.x, CHUNK.z);
        MinecraftServer server = Mockito.mock(MinecraftServer.class);
        when(server.isRunning()).thenReturn(false);
        doAnswer(inv -> {
            ((Runnable) inv.getArgument(0)).run();
            return null;
        }).when(server).execute(any(Runnable.class));
        ServerLevel level = level(lightEngine);
        when(level.getServer()).thenReturn(server);

        ExplosionComponent.resyncClientLightWhenReady(level, CHUNK, lightEngine);

        verify(level, never()).getChunkSource();
    }

    @Test
    @DisplayName("没有服务端时不安排光照补发")
    void resync_skipsWithoutServer() {
        ThreadedLevelLightEngine lightEngine = Mockito.mock(ThreadedLevelLightEngine.class);
        ServerLevel level = level(lightEngine);

        ExplosionComponent.resyncClientLightWhenReady(level, CHUNK, lightEngine);

        verify(lightEngine, never()).waitForPendingTasks(CHUNK.x, CHUNK.z);
    }
}
