package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.file.Path;
import java.util.Map;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaplingSamplesTest {
    private static final SaplingSamples.Key OAK = new SaplingSamples.Key(Items.OAK_SAPLING, Blocks.GRASS_BLOCK, false);
    private static final SaplingSamples.Key MEGA_SPRUCE = new SaplingSamples.Key(Items.SPRUCE_SAPLING, Blocks.DIRT, true);

    @Test
    void persistsAggregateAndPropertyValuesWithSeparateKeysAndRevision() {
        var ledger = new SaplingSamples();
        var log = Blocks.OAK_LOG.defaultBlockState();
        var leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.DISTANCE, 4);
        var nest = Blocks.BEE_NEST.defaultBlockState();
        var spruce = Blocks.SPRUCE_LOG.defaultBlockState();
        ledger.add(OAK, Map.of(log, 7L, leaf, 7L, nest, 1L));
        var first = ledger.get(OAK);
        ledger.add(OAK, Map.of(log, 3L, leaf, 14L));
        ledger.add(OAK, Map.of());
        ledger.add(MEGA_SPRUCE, Map.of(spruce, 27L));
        assertEquals(1L, first.count());
        assertEquals(7L, first.totals().get(log));
        assertTrue(ledger.isDirty());

        var tag = ledger.save(new CompoundTag(), RegistryAccess.EMPTY);
        var restored = SaplingSamples.load(tag, RegistryAccess.EMPTY);
        assertEquals(new SaplingSamples.Sample(2, Map.of(log, 10L, leaf, 21L, nest, 1L)), restored.get(OAK));
        assertEquals(new SaplingSamples.Sample(1, Map.of(spruce, 27L)), restored.get(MEGA_SPRUCE));
        assertNull(restored.get(new SaplingSamples.Key(Items.SPRUCE_SAPLING, Blocks.DIRT, false)));
        assertFalse(restored.isDirty());
        assertThrows(UnsupportedOperationException.class, () -> restored.get(OAK).totals().put(log, 11L));

        tag.putInt("revision", SaplingSamples.REVISION + 1);
        assertNull(SaplingSamples.load(tag, RegistryAccess.EMPTY).get(OAK));
    }

    @Test
    void repeatedSamplesAccumulateCountsAndTotals() {
        var ledger = new SaplingSamples();
        var log = Blocks.OAK_LOG.defaultBlockState();
        var leaves = Blocks.OAK_LEAVES.defaultBlockState();
        ledger.add(OAK, Map.of(log, 3L));
        ledger.add(OAK, Map.of(log, 4L, leaves, 10L));
        var sample = ledger.get(OAK);
        assertEquals(2, sample.count());
        assertEquals(7L, sample.totals().get(log));
        assertEquals(10L, sample.totals().get(leaves));
    }

    @Test
    void capsQueueAndDrainsOnlyOneRequestPerServerTickEvenWhenGenerationFails(@TempDir Path directory) {
        var server = mock(MinecraftServer.class);
        var otherServer = mock(MinecraftServer.class);
        var world = mock(ServerLevel.class);
        var storage = new DimensionDataStorage(directory.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
        var soil = Blocks.GRASS_BLOCK.defaultBlockState();
        var spruceSoil = Blocks.DIRT.defaultBlockState();
        when(server.registryAccess()).thenReturn(RegistryAccess.EMPTY);
        when(server.overworld()).thenReturn(world);
        when(world.getDataStorage()).thenReturn(storage);
        when(server.getTickCount()).thenReturn(7);
        try {
            assertNull(SaplingSamples.sample(server, OAK));
            verify(server, never()).overworld();
            SaplingSamples.drain(server);
            verify(server, times(1)).overworld();
            assertTrue(SaplingSamples.hasRoom(server));
            assertThrows(IllegalArgumentException.class, () -> SaplingSamples.enqueue(server, OAK, spruceSoil));
            SaplingSamples.enqueue(server, OAK, soil);
            for (int i = 1; i < SaplingSamples.CAPACITY; i++) SaplingSamples.enqueue(server, MEGA_SPRUCE, spruceSoil);
            assertFalse(SaplingSamples.hasRoom(server));
            assertTrue(SaplingSamples.pending(server, OAK));
            assertFalse(SaplingSamples.pending(otherServer, OAK));
            assertTrue(SaplingSamples.hasRoom(otherServer));
            assertThrows(IllegalStateException.class, () -> SaplingSamples.enqueue(server, OAK, soil));

            SaplingSamples.drain(server);
            assertTrue(SaplingSamples.hasRoom(server));
            assertFalse(SaplingSamples.pending(server, OAK));
            assertTrue(SaplingSamples.pending(server, MEGA_SPRUCE));
            SaplingSamples.enqueue(server, OAK, soil);
            SaplingSamples.drain(server);
            assertFalse(SaplingSamples.hasRoom(server));
            verify(server, times(1)).registryAccess();
            verify(server, times(1)).overworld();

            when(server.getTickCount()).thenReturn(8);
            SaplingSamples.drain(server);
            assertTrue(SaplingSamples.hasRoom(server));
            assertTrue(SaplingSamples.pending(server, MEGA_SPRUCE));
            verify(server, times(2)).registryAccess();
        } finally {
            SaplingSamples.clear(server);
        }
        assertTrue(SaplingSamples.hasRoom(server));
        assertFalse(SaplingSamples.pending(server, MEGA_SPRUCE));
    }
}
