package com.qiqi.li.living.container;

import javax.annotation.Nullable;
import com.qiqi.li.living.transfer.ContainerCompatibilityConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

/**
 * 共同布局选择顺序：实例来源 → 方块规则 → 方块学习 → 内建约定。
 *
 * <p>都不命中 ⇒ {@link ContainerLayout#FALLBACK}（1×1 单格兜底，不按槽数猜常见布局）。
 * 玩家可开箱学习，或用 {@code /livingitem container register} 登记规则升级为真实布局。</p>
 */
public final class ContainerLayoutResolver {
    private ContainerLayoutResolver() {}

    public static ContainerLayout resolve(TickableContainerContext ctx, @Nullable ContainerLayout previous) {
        int columns = ctx.getLiveColumns();
        if (columns > 0) return result(columns, ContainerLayout.Source.LIVE, previous);
        if (ctx.getEntity() instanceof AbstractHorse horse) {
            columns = horse.getInventoryColumns();
            if (columns > 0) return result(columns, ContainerLayout.Source.LIVE, previous);
        }
        for (var be : ctx.getAssociatedBlockEntities()) {
            columns = ItemFormContainers.columnsOfBlockEntity(be);
            if (columns > 0) return result(columns, ContainerLayout.Source.LIVE, previous);
        }

        int size = ctx.getSize();
        for (var be : ctx.getAssociatedBlockEntities()) {
            var id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
            if (id == null) continue;
            var rule = ContainerCompatibilityConfig.findRule(id, size);
            if (rule.isPresent()) return result(rule.get().columns(), ContainerLayout.Source.RULE, previous);
        }
        for (var be : ctx.getAssociatedBlockEntities()) {
            var id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
            if (id == null) continue;
            columns = LearnedLayouts.columnsOf(id, size);
            if (columns > 0) return result(columns, ContainerLayout.Source.LEARNED, previous);
        }

        ContainerLayout builtIn = BuiltInContainerLayouts.find(ctx);
        if (builtIn != null) return builtIn;
        return result(1, ContainerLayout.Source.FALLBACK, previous);
    }

    /**
     * 仅诊断建议：按槽数给出的候选列数。供容器信息 / 命令提示玩家该填多少；
     * 不得作为生效布局或几何计算依据。
     */
    public static int suggestedColumns(int size) {
        return ContainerCompatibilityConfig.resolveColumns(size);
    }

    private static ContainerLayout result(int columns, ContainerLayout.Source source,
                                          @Nullable ContainerLayout previous) {
        if (columns == 0) {
            return previous != null && previous.columns() == 0 && previous.source() == source
                ? previous : ContainerLayout.UNKNOWN;
        }
        if (previous != null && previous.columns() == columns && previous.source() == source) return previous;
        return new ContainerLayout(columns, source);
    }
}
