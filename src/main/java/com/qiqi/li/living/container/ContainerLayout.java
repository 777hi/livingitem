package com.qiqi.li.living.container;

import java.util.Objects;

/**
 * 列数与产生它的依据；二者必须来自同一次解析。
 *
 * <p>来源 {@link Source#FALLBACK} = 布局无法确认：按 1×1 单格兜底运行（列数记 1，行数由
 * {@link #rowsFor(int)} 固定返回 1，几何取 {@code Grid.singleCell(size)}）。不按槽数猜常见布局，
 * 也不因布局未知拒绝整个容器。{@link Source#UNKNOWN}（列 0）仅保留给未声明来源的诊断实现。</p>
 */
public record ContainerLayout(int columns, Source source) {

    /** 布局未知（无可用列数，仅诊断 / 兼容旧实现）。 */
    public static final ContainerLayout UNKNOWN = new ContainerLayout(0, Source.UNKNOWN);

    /** 布局无法确认的 1×1 兜底。 */
    public static final ContainerLayout FALLBACK = new ContainerLayout(1, Source.FALLBACK);

    public ContainerLayout {
        if (columns < 0) throw new IllegalArgumentException("Container columns must not be negative");
        if (columns == 0 && source != Source.UNKNOWN) {
            throw new IllegalArgumentException("Zero columns is only allowed for UNKNOWN layout");
        }
        Objects.requireNonNull(source);
    }

    /** 列数是否已知（> 0；含 1×1 兜底）。 */
    public boolean isKnown() {
        return columns > 0;
    }

    /** 是否为布局未知的 1×1 兜底。 */
    public boolean isFallback() {
        return source == Source.FALLBACK;
    }

    /** 行数：兜底固定 1、未知固定 0；其余按列数向上取整。 */
    public int rowsFor(int size) {
        if (!isKnown()) return 0;
        if (source == Source.FALLBACK) return 1;
        return (size + columns - 1) / columns;
    }

    /**
     * 按槽数构建本布局的网格几何 —— 布局到几何的唯一构造入口。
     *
     * <p>兜底 / 未知 ⇒ {@link Grid#singleCell(int)}（1×1 单格，size 仍为真实槽数）；
     * 其余 ⇒ {@link Grid#of(int, int)}（{@code size, columns}）。凡是只有布局描述符
     * （列数 + 来源）而没有上下文的地方，都应经此方法取几何，避免兜底被当成 1 列 N 行。</p>
     */
    public Grid gridFor(int size) {
        if (isFallback() || !isKnown()) return Grid.singleCell(size);
        return Grid.of(size, columns);
    }

    public enum Source {
        /** 实例自己提供（上下文实时值 / 宿主权威列数）。 */
        FIXED,
        /** 上下文实例提供的实时列数。 */
        LIVE,
        /** 规则表（内置或玩家注册）。 */
        RULE,
        /** 打开菜单时自动学到。 */
        LEARNED,
        /** 内建容器家族约定。 */
        FAMILY,
        /** 布局无法确认：1×1 单格兜底，可学习 / 登记后升级。 */
        FALLBACK,
        /** 未知 / 未声明来源；列数为 0 时表示布局未知。 */
        UNKNOWN
    }
}
