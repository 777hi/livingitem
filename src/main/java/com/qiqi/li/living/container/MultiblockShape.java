package com.qiqi.li.living.container;

import java.util.List;

import net.minecraft.core.BlockPos;

/**
 * 多方块容器的部件与槽段归属。
 *
 * <p>两个顺序分开保存：{@link #parts()} 是<b>规范位置序</b>（键 / 查看者 / 菜单用的
 * {@code [LEFT, RIGHT]}）；{@link #partOfSlot(int)} 是槽位 → 部件的<b>实际归属</b>
 * （按合并 handler 的槽段序）。原版与精妙双箱的合并 handler 都是主半（RIGHT）在前
 * ⇒ 槽 {@code 0..N−1} 属 RIGHT、{@code N..2N−1} 属 LEFT，与位置规范序相反。
 * 不得用位置列表下标直接当槽段下标。</p>
 *
 * <p>{@link #EMPTY} = 非多方块 / 无从得知。本类型只描述结构与槽位归属，不带世界访问。</p>
 */
public final class MultiblockShape {

    public static final MultiblockShape EMPTY = new MultiblockShape(List.of(), new int[0]);

    private final List<BlockPos> parts;
    /** 槽位下标 → {@link #parts} 下标。 */
    private final int[] slotToPart;

    private MultiblockShape(List<BlockPos> parts, int[] slotToPart) {
        this.parts = List.copyOf(parts);
        this.slotToPart = slotToPart;
    }

    /**
     * 等分槽段到各部件；{@code slotOrder} 是「第 i 段槽属于 parts 的哪个下标」。
     *
     * <p>原版 / 精妙双箱：parts = {@code [LEFT, RIGHT]}、slotOrder = {@code {1, 0}}。
     * 省略（空）表示按 parts 顺序。</p>
     */
    public static MultiblockShape evenSplit(List<BlockPos> parts, int slotCount, int... slotOrder) {
        if (parts == null || parts.isEmpty() || slotCount <= 0) return EMPTY;
        int partCount = parts.size();
        int perSegment = Math.max(1, slotCount / partCount);
        int[] slotToPart = new int[slotCount];
        for (int slot = 0; slot < slotCount; slot++) {
            int segment = Math.min(slot / perSegment, partCount - 1);
            int partIndex = segment < slotOrder.length ? slotOrder[segment] : segment;
            if (partIndex < 0 || partIndex >= partCount) {
                throw new IllegalArgumentException("slotOrder[" + segment + "]=" + partIndex
                    + " 超出部件数 " + partCount);
            }
            slotToPart[slot] = partIndex;
        }
        return new MultiblockShape(parts, slotToPart);
    }

    /** 按显式槽位归属构造：{@code slotToPart[slot]} 为 parts 下标。 */
    public static MultiblockShape of(List<BlockPos> parts, int[] slotToPart) {
        if (parts == null || parts.isEmpty() || slotToPart == null || slotToPart.length == 0) {
            return EMPTY;
        }
        int[] copy = slotToPart.clone();
        for (int index : copy) {
            if (index < 0 || index >= parts.size()) {
                throw new IllegalArgumentException("槽位归属下标 " + index + " 超出部件数 " + parts.size());
            }
        }
        return new MultiblockShape(parts, copy);
    }

    public boolean isEmpty() {
        return parts.isEmpty();
    }

    public int size() {
        return slotToPart.length;
    }

    /** 规范位置序（键 / 查看者 / 菜单用）。 */
    public List<BlockPos> parts() {
        return parts;
    }

    /** 槽位实际所属部件位置；越界槽按最近端钳制（与旧候选排序的回退一致）。 */
    public BlockPos partOfSlot(int slot) {
        if (slotToPart.length == 0) {
            throw new IllegalStateException("MultiblockShape.EMPTY 没有槽位归属");
        }
        int clamped = Math.max(0, Math.min(slot, slotToPart.length - 1));
        return parts.get(slotToPart[clamped]);
    }
}
