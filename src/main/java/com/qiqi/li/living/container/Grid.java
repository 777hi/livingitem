package com.qiqi.li.living.container;

import java.util.Arrays;

/**
 * 容器槽位网格 —— 行列 / 格子 / 邻居 / 边界的唯一值类型。
 *
 * <p>布局是一行 {@code columns} 列的行主序网格：{@code slot = row * columns + column}。
 * 槽数不必填满末行（{@link #size()} 可小于 {@code rows * columns}）；越界槽、越界行列、
 * 末行缺口都由本类型校验并返回 {@code -1}（{@link #cellOf(int)} 对非法槽抛异常）。</p>
 *
 * <p>{@link #singleCell(int)} 是布局未知容器的 1×1 兜底：只把槽 0 当作唯一格子，
 * 其余槽仍保留在 {@link #size()} 里（数组按真实槽数分配），但不在网格中
 * （{@link #contains(int)} 为 false，所有邻居 / 偏移返回 {@code -1}）。</p>
 *
 * <p>只描述几何，不持有容器 / 世界访问；要查世界部件用 {@link MultiblockShape}。</p>
 */
public final class Grid {

    /** 格子坐标（行、列）。 */
    public record Cell(int row, int column) {}

    private final int columns;
    private final int rows;
    private final int size;
    private final boolean singleCell;

    private Grid(int columns, int rows, int size, boolean singleCell) {
        this.columns = columns;
        this.rows = rows;
        this.size = size;
        this.singleCell = singleCell;
    }

    /** 按槽数与列数建网格；{@code rows = ceil(size / columns)}。 */
    public static Grid of(int size, int columns) {
        if (columns < 1) throw new IllegalArgumentException("Grid columns must be >= 1: " + columns);
        if (size < 0) throw new IllegalArgumentException("Grid size must be >= 0: " + size);
        return new Grid(columns, Math.ceilDiv(size, columns), size, false);
    }

    /**
     * 1×1 兜底网格：容器槽数仍为 {@code slotCount}（{@link #size()} 用于数组/槽位上限），
     * 但几何只包含槽 0 这一个格子，其余槽不在网格中。布局未知容器专用。
     */
    public static Grid singleCell(int slotCount) {
        if (slotCount < 0) throw new IllegalArgumentException("Grid size must be >= 0: " + slotCount);
        return new Grid(1, slotCount > 0 ? 1 : 0, slotCount, true);
    }

    /** 是否为布局未知的 1×1 兜底网格。 */
    public boolean isSingleCell() {
        return singleCell;
    }

    public int columns() {
        return columns;
    }

    /** 行数（含末行可能未填满的行）。 */
    public int rows() {
        return rows;
    }

    public int size() {
        return size;
    }

    public boolean contains(int slot) {
        if (singleCell) return slot == 0 && size > 0;
        return slot >= 0 && slot < size;
    }

    /** 槽位所在行；1×1 兜底只认槽 0，其余返回 -1。普通网格按纯除法不做校验。 */
    public int rowOf(int slot) {
        if (singleCell) return contains(slot) ? 0 : -1;
        return slot / columns;
    }

    /** 槽位所在列；1×1 兜底只认槽 0，其余返回 -1。普通网格按纯取模不做校验。 */
    public int columnOf(int slot) {
        if (singleCell) return contains(slot) ? 0 : -1;
        return slot % columns;
    }

    /** 槽位 → (行, 列)；非法槽抛 {@link IllegalArgumentException}。 */
    public Cell cellOf(int slot) {
        if (!contains(slot)) {
            throw new IllegalArgumentException("slot " + slot + " out of grid [0, " + size + ")");
        }
        return new Cell(rowOf(slot), columnOf(slot));
    }

    /** (行, 列) → 槽位；越界或落在末行缺口（{@code slot >= size}）返回 -1。 */
    public int slotAt(int row, int column) {
        if (singleCell) return (size > 0 && row == 0 && column == 0) ? 0 : -1;
        if (row < 0 || column < 0 || column >= columns || row >= rows) return -1;
        int slot = row * columns + column;
        return slot < size ? slot : -1;
    }

    /**
     * 相邻槽位（方向编码用 {@link ContainerContext} 的 {@code E_UP/E_DOWN/E_LEFT/E_RIGHT}）；
     * 越界 / 末行缺口 / 非法方向返回 -1。
     */
    public int neighbor(int slot, int dir) {
        return offset(slot, dirDx(dir), dirDy(dir));
    }

    /**
     * 槽位按 (dx, dy) 行列偏移；零偏移、越界、末行缺口返回 -1。
     */
    public int offset(int slot, int dx, int dy) {
        if (!contains(slot) || (dx == 0 && dy == 0)) return -1;
        return slotAt(rowOf(slot) + dy, columnOf(slot) + dx);
    }

    /**
     * 四邻写入调用方缓冲（顺序与旧实现一致：左、右、上、下），返回有效个数。
     * 越界 / 末行缺口的方向不写入。
     */
    public int fillNeighbors(int[] out, int slot) {
        if (!contains(slot)) return 0;
        Cell c = cellOf(slot);
        int i = 0;
        if (c.column() > 0) {
            int left = slotAt(c.row(), c.column() - 1);
            if (left >= 0) out[i++] = left;
        }
        if (c.column() + 1 < columns) {
            int right = slotAt(c.row(), c.column() + 1);
            if (right >= 0) out[i++] = right;
        }
        if (c.row() > 0) {
            int up = slotAt(c.row() - 1, c.column());
            if (up >= 0) out[i++] = up;
        }
        if (c.row() + 1 < rows) {
            int down = slotAt(c.row() + 1, c.column());
            if (down >= 0) out[i++] = down;
        }
        return i;
    }

    /** 四邻数组；角落按实际有效邻居数裁剪。 */
    public int[] getNeighbors(int slot) {
        int[] result = new int[4];
        int count = fillNeighbors(result, slot);
        return count == 4 ? result : Arrays.copyOf(result, count);
    }

    private static int dirDx(int dir) {
        if (dir == ContainerContext.E_LEFT) return -1;
        if (dir == ContainerContext.E_RIGHT) return 1;
        return 0;
    }

    private static int dirDy(int dir) {
        if (dir == ContainerContext.E_UP) return -1;
        if (dir == ContainerContext.E_DOWN) return 1;
        return 0;
    }
}
