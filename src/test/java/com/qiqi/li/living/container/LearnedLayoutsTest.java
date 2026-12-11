package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.resources.ResourceLocation;

class LearnedLayoutsTest {
    private static final ResourceLocation ID = ResourceLocation.withDefaultNamespace("crafter");

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        LearnedLayouts.clearForTest();
        LearnedLayouts.init(tempDir);
    }

    @AfterEach
    void tearDown() {
        LearnedLayouts.clearForTest();
    }

    @Test
    void remove_entry_persistsOnReload() {
        assertTrue(LearnedLayouts.learn(ID, 9, 3));
        assertTrue(LearnedLayouts.remove(ID, 9));
        assertEquals(0, LearnedLayouts.columnsOf(ID, 9));

        LearnedLayouts.clearForTest();
        LearnedLayouts.init(tempDir);
        LearnedLayouts.load();
        assertEquals(0, LearnedLayouts.columnsOf(ID, 9));
    }

    @Test
    void remove_absentEntry_returnsFalse() {
        assertFalse(LearnedLayouts.remove(ID, 9));
    }

    @Test
    void remove_ambiguousKey_unlocksRelearning() {
        LearnedLayouts.learn(ID, 9, 3);
        LearnedLayouts.markAmbiguous(ID, 9);
        assertEquals(0, LearnedLayouts.columnsOf(ID, 9));
        assertFalse(LearnedLayouts.learn(ID, 9, 5), "歧义键摘除前仍拒绝学习");

        assertTrue(LearnedLayouts.remove(ID, 9));
        assertTrue(LearnedLayouts.learn(ID, 9, 5), "摘掉歧义标记后可重新学习");
        assertEquals(5, LearnedLayouts.columnsOf(ID, 9));
    }

    @Test
    void clear_removesAllAndPersists() {
        LearnedLayouts.learn(ID, 9, 3);
        LearnedLayouts.learn(ResourceLocation.withDefaultNamespace("chest"), 27, 9);
        LearnedLayouts.markAmbiguous(ID, 9);

        assertEquals(2, LearnedLayouts.clear());
        assertTrue(LearnedLayouts.entries().isEmpty());

        LearnedLayouts.clearForTest();
        LearnedLayouts.init(tempDir);
        LearnedLayouts.load();
        assertTrue(LearnedLayouts.entries().isEmpty());
    }

    @Test
    void entries_snapshotMarksAmbiguousAndIsImmutable() {
        LearnedLayouts.learn(ID, 9, 3);
        LearnedLayouts.markAmbiguous(ResourceLocation.withDefaultNamespace("chest"), 27);

        List<LearnedLayouts.Entry> entries = LearnedLayouts.entries();
        assertEquals(2, entries.size());
        LearnedLayouts.Entry learned = entries.stream()
            .filter(e -> e.id().equals(ID)).findFirst().orElseThrow();
        assertEquals(9, learned.size());
        assertEquals(3, learned.columns());
        assertFalse(learned.ambiguous());

        LearnedLayouts.Entry ambiguous = entries.stream()
            .filter(e -> e.ambiguous()).findFirst().orElseThrow();
        assertEquals(27, ambiguous.size());
        assertEquals(0, ambiguous.columns());

        assertThrows(UnsupportedOperationException.class, () -> entries.add(learned));
    }

    @Test
    void parseKey_recoversIdAndSize() {
        LearnedLayouts.learn(ID, 27, 9);
        var entry = LearnedLayouts.entries().get(0);
        assertEquals(ID, entry.id());
        assertEquals(27, entry.size());
    }

    @Test
    void entries_emptyWhenNoState() {
        assertEquals(List.of(), LearnedLayouts.entries());
    }
}
