package com.qiqi.li.living.container;

import java.util.Objects;

/**
 * 列数与产生它的依据；二者必须来自同一次解析。
 *
 * <p>列数 {@code 0}（{@link Source#UNKNOWN}）= 布局未知：解析不出可靠列数时不猜。
 * 未知布局不是几何量，不得当除数；几何查询走 {@link SlotInfoProvider#gridOrNull()}。</p>
 */
public record ContainerLayout(int columns, Source source) {

    /** 布局未知：无可用列数。 */
    public static final ContainerLayout UNKNOWN = new ContainerLayout(0, Source.UNKNOWN);

    public ContainerLayout {
        if (columns < 0) throw new IllegalArgumentException("Container columns must not be negative");
        if (columns == 0 && source != Source.UNKNOWN) {
            throw new IllegalArgumentException("Zero columns is only allowed for UNKNOWN layout");
        }
        Objects.requireNonNull(source);
    }

    /** 列数是否已知（> 0）。 */
    public boolean isKnown() {
        return columns > 0;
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
        /** 未知 / 未声明来源；列数为 0 时表示布局未知。 */
        UNKNOWN
    }
}
