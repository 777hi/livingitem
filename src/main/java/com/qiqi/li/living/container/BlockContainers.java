package com.qiqi.li.living.container;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.qiqi.li.living.util.DoubleChestPositions;

import net.minecraft.core.BlockPos;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 方块容器上下文统一装配入口（tick 反查、菜单直接 BE、CompoundContainer、槽位归属解析器共用）。
 *
 * <p>菜单侧只提供「锚到哪个位置 / 哪个容器」的证据；双箱部件与槽段归属由
 * {@link DoubleChestPositions#shape} 查世界核实，不再各自推一套。证据不足（多方块缺 BE、
 * 战利品未开箱）返回 {@code null}，不拼半套结果。布局无法确认的容器由
 * {@link ContainerLayoutResolver} 落到 1×1 兜底布局，不在这里拒绝。</p>
 */
final class BlockContainers {

    private BlockContainers() {}

    /**
     * 位置证据 → 方块容器上下文。
     *
     * @param knownHandler 已有 handler（null = 经能力面在 {@code pos} 取）；非 null 时其槽数用于解析形状
     */
    @Nullable
    static TickableContainerContext resolveAt(Level level, BlockPos pos, @Nullable IItemHandler knownHandler) {
        if (level == null || pos == null) return null;
        IItemHandler handler = knownHandler != null
            ? knownHandler : level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (handler == null) return null;

        MultiblockShape shape = DoubleChestPositions.shape(level, pos, handler.getSlots());
        List<BlockPos> positions;
        if (shape.isEmpty()) {
            positions = List.of(pos);
        } else {
            // 世界解析出的形状必须包含证据位置（解析器错报 / 世界已变形时不认）
            if (!shape.parts().contains(pos)) return null;
            positions = shape.parts();
        }
        return assemble(level, positions, handler);
    }

    /**
     * 规范位置集 + handler → 上下文。
     * 多方块任一部件缺 BE ⇒ {@code null}；单方块允许无 BE 的能力面容器（NeoForge block capability 可不挂 BE）。
     */
    @Nullable
    static TickableContainerContext assemble(Level level, List<BlockPos> positions, IItemHandler handler) {
        if (positions == null || positions.isEmpty()) return null;
        List<BlockEntity> blockEntities = new ArrayList<>(positions.size());
        for (BlockPos part : positions) {
            BlockEntity be = level.getBlockEntity(part);
            if (be == null) {
                if (positions.size() > 1) return null;
                continue;
            }
            if (be instanceof RandomizableContainer rc && rc.getLootTable() != null) return null;
            blockEntities.add(be);
        }
        return new SimpleContainerContext(handler, null, new ArrayList<>(positions), blockEntities, level);
    }

}
