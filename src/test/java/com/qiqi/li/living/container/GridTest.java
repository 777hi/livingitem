package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Grid 值类型：行列 / 格子 / 邻居 / 边界的等价与缺口语义。
 */
class GridTest {

    @Test
    @DisplayName("基本映射：行主序 slot = row * columns + column，反向一致")
    void basicMapping() {
        Grid grid = Grid.of(54, 9);
        assertEquals(9, grid.columns());
        assertEquals(6, grid.rows());
        assertEquals(54, grid.size());
        for (int slot = 0; slot < 54; slot++) {
            Grid.Cell cell = grid.cellOf(slot);
            assertEquals(slot / 9, cell.row());
            assertEquals(slot % 9, cell.column());
            assertEquals(slot, grid.slotAt(cell.row(), cell.column()));
        }
        assertEquals(new Grid.Cell(1, 4), grid.cellOf(13));
    }

    @Test
    @DisplayName("邻居与边界：四向编码 E_UP/E_DOWN/E_LEFT/E_RIGHT，越界返回 -1")
    void neighborsMatchLegacyMath() {
        int[][] shapes = {{27, 9}, {54, 9}, {108, 12}, {20, 7}, {9, 9}};
        for (int[] shape : shapes) {
            int size = shape[0], width = shape[1];
            Grid grid = Grid.of(size, width);
            for (int slot = 0; slot < size; slot++) {
                for (int dir = 0; dir < 4; dir++) {
                    assertEquals(ContainerContext.resolveNeighbor(slot, dir, size, width),
                        grid.neighbor(slot, dir), "shape=" + size + "/" + width + " slot=" + slot + " dir=" + dir);
                }
                int[] buf = new int[4];
                int count = grid.fillNeighbors(buf, slot);
                int[] legacy = ContainerContext.getNeighbors(slot, size, width);
                assertEquals(legacy.length, count, "fillNeighbors count " + slot);
                assertArrayEquals(legacy, count == 4 ? buf : java.util.Arrays.copyOf(buf, count),
                    "fillNeighbors order " + slot);
            }
        }
    }

    @Test
    @DisplayName("末行缺口：slotAt / neighbor / fillNeighbors 不吐出不存在的槽")
    void raggedLastRow_holesRejected() {
        Grid grid = Grid.of(5, 3);      // 行 0: 0 1 2；行 1: 3 4（缺 (1,2)）
        assertEquals(2, grid.rows());
        assertEquals(-1, grid.slotAt(1, 2));
        assertEquals(-1, grid.slotAt(2, 0));
        assertEquals(-1, grid.slotAt(-1, 0));
        assertEquals(-1, grid.slotAt(0, 3));
        assertTrue(grid.contains(4));
        assertFalse(grid.contains(5));
        assertEquals(-1, grid.neighbor(4, ContainerContext.E_RIGHT));
        assertEquals(-1, grid.neighbor(5, ContainerContext.E_LEFT));
        assertEquals(-1, grid.neighbor(0, ContainerContext.E_UP));
        assertEquals(-1, grid.neighbor(0, ContainerContext.E_LEFT));
        assertEquals(-1, grid.neighbor(0, 99), "非法方向");

        int[] buf = new int[4];
        int count = grid.fillNeighbors(buf, 4);
        assertEquals(2, count, "槽 4：左=3、上=1；右是缺口不写入");
        assertEquals(3, buf[0]);
        assertEquals(1, buf[1]);
        assertArrayEquals(new int[] {3, 1}, grid.getNeighbors(4));
    }

    @Test
    @DisplayName("offset 支持任意行列位移；零偏移 / 越界 / 非法槽返回 -1")
    void offsetAndInvalid() {
        Grid grid = Grid.of(27, 9);
        assertEquals(-1, grid.offset(13, 0, 0), "零偏移按旧 SlotResolver NONE 语义返回 -1");
        assertEquals(22, grid.offset(13, 0, 1));
        assertEquals(12, grid.offset(13, -1, 0));
        assertEquals(14, grid.offset(13, 1, 0));
        assertEquals(-1, grid.offset(0, -1, 0));
        assertEquals(-1, grid.offset(8, 1, 0));
        assertEquals(-1, grid.offset(27, 0, 1), "越界槽");
        assertThrows(IllegalArgumentException.class, () -> grid.cellOf(-1));
        assertThrows(IllegalArgumentException.class, () -> grid.cellOf(27));
        assertThrows(IllegalArgumentException.class, () -> Grid.of(9, 0));
    }
}
