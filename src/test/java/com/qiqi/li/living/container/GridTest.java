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
    @DisplayName("矩形网格：邻居与旧公式逐槽一致（旧实现固化在本测试内，不委托 Grid）")
    void neighborsMatchLegacyMath() {
        int[][] shapes = {{27, 9}, {54, 9}, {108, 12}, {9, 9}};
        for (int[] shape : shapes) {
            int size = shape[0], width = shape[1];
            Grid grid = Grid.of(size, width);
            for (int slot = 0; slot < size; slot++) {
                for (int dir = 0; dir < 4; dir++) {
                    assertEquals(legacyNeighbor(slot, dir, size, width),
                        grid.neighbor(slot, dir), "shape=" + size + "/" + width + " slot=" + slot + " dir=" + dir);
                }
                int[] buf = new int[4];
                int count = grid.fillNeighbors(buf, slot);
                int[] legacy = legacyNeighbors(slot, size, width);
                assertEquals(legacy.length, count, "fillNeighbors count " + slot);
                assertArrayEquals(legacy, count == 4 ? buf : java.util.Arrays.copyOf(buf, count),
                    "fillNeighbors order " + slot);
            }
        }
    }

    @Test
    @DisplayName("末行缺口与旧实现差异：旧 fillNeighbors 会把缺口写成 -1 并计数，Grid 省略")
    void raggedLastRow_legacyWroteHoles_gridOmitsThem() {
        int size = 20, width = 7;   // 行 0: 0..6；行 1: 7..13；行 2: 14..19（缺 (2,6)）
        Grid grid = Grid.of(size, width);
        int slot = 19;              // 末行最后一个有效格，右邻落在缺口

        assertEquals(-1, legacyNeighbor(slot, ContainerContext.E_RIGHT, size, width),
            "旧公式对缺口右邻返回 -1");
        int[] legacyOut = new int[4];
        int legacyCount = legacyFillNeighbors(legacyOut, slot, size, width);
        assertEquals(3, legacyCount, "旧 fillNeighbors 把 -1 也计入个数");
        assertEquals(-1, legacyOut[1], "旧 fillNeighbors 把 -1 写入缓冲");

        int[] out = new int[4];
        int count = grid.fillNeighbors(out, slot);
        assertEquals(2, count, "Grid 只写入有效邻居（左=18、上=12）");
        assertArrayEquals(new int[] {18, 12}, java.util.Arrays.copyOf(out, count));
        assertEquals(-1, grid.neighbor(slot, ContainerContext.E_RIGHT));
    }

    /** 旧版 ContainerContext.resolveNeighbor 的冻结副本（用于防止测试自证）。 */
    private static int legacyNeighbor(int slot, int dir, int size, int width) {
        int col = slot % width;
        int row = slot / width;
        int newCol = col;
        int newRow = row;
        switch (dir) {
            case ContainerContext.E_UP:    newRow = row - 1; break;
            case ContainerContext.E_DOWN:  newRow = row + 1; break;
            case ContainerContext.E_LEFT:  newCol = col - 1; break;
            case ContainerContext.E_RIGHT: newCol = col + 1; break;
            default: return -1;
        }
        if (newCol < 0 || newCol >= width || newRow < 0) return -1;
        int result = newRow * width + newCol;
        return result < size ? result : -1;
    }

    /** 旧版 ContainerContext.getNeighbors 的冻结副本。 */
    private static int[] legacyNeighbors(int slot, int containerSize, int width) {
        int[] result = new int[4];
        int count = legacyFillNeighbors(result, slot, containerSize, width);
        return count == 4 ? result : java.util.Arrays.copyOf(result, count);
    }

    /** 旧版 ContainerContext.fillNeighbors 的冻结副本。 */
    private static int legacyFillNeighbors(int[] out, int slot, int containerSize, int width) {
        int i = 0;
        if (slot % width > 0) out[i++] = legacyNeighbor(slot, ContainerContext.E_LEFT, containerSize, width);
        if ((slot + 1) % width != 0) out[i++] = legacyNeighbor(slot, ContainerContext.E_RIGHT, containerSize, width);
        if (slot >= width) out[i++] = legacyNeighbor(slot, ContainerContext.E_UP, containerSize, width);
        if (slot + width < containerSize) out[i++] = legacyNeighbor(slot, ContainerContext.E_DOWN, containerSize, width);
        return i;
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
