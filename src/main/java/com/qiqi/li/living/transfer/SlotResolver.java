package com.qiqi.li.living.transfer;

import com.qiqi.li.living.container.Grid;
import com.qiqi.li.living.model.Pos2D;

/**
 * 槽位解析器 —— 将相对方向偏移转换为容器中的绝对槽位索引。
 *
 * <p>几何唯一来源是 {@link Grid}（由 {@code ctx.grid()} 按容器布局取得，含 1×1 兜底）；
 * 本类不再自带列宽或 9 列假设，调用方须传入已经建好的网格，避免绕过布局解析。</p>
 *
 * <p>边界、换行、末行缺口与无偏移（{@link Pos2D#NONE}）一律返回 {@code -1}，由
 * {@link Grid#offset(int, int, int)} 统一判定。</p>
 */
public final class SlotResolver {

    private SlotResolver() {}

    /** 解析相对方向为绝对槽位索引；无偏移、越界或末行缺口返回 -1。 */
    public static int resolve(int baseSlot, Pos2D direction, Grid grid) {
        if (direction.equals(Pos2D.NONE)) return -1;
        return grid.offset(baseSlot, direction.x(), direction.y());
    }
}