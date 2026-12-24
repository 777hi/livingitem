package com.qiqi.li.living.util;

import java.util.List;

import com.qiqi.li.living.container.DoubleChestResolvers;
import com.qiqi.li.living.container.MultiblockShape;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 大箱子双半箱位置查找工具；实际解析委托 {@link DoubleChestResolvers} 注册口。
 *
 * <p>大箱子由两个方块组成（LEFT + RIGHT），返回有序列表 [左半箱, 右半箱]，
 * 用于跨容器传输和容器扫描中的双箱合并处理。</p>
 */
public final class DoubleChestPositions {

    private DoubleChestPositions() {}

    /**
     * 查找大箱子的两个半箱位置。
     *
     * @param level 世界
     * @param pos   任意一个半箱的位置
     * @return 有序列表 [左半箱, 右半箱]；若非大箱子则返回空列表
     */
    public static List<BlockPos> find(Level level, BlockPos pos) {
        return DoubleChestResolvers.findHalves(level, pos);
    }

    /**
     * 槽位归属（规范位置序 + 真实合并槽段序）；单箱 / 未知返回 {@link MultiblockShape#EMPTY}。
     */
    public static MultiblockShape shape(Level level, BlockPos pos, int containerSize) {
        return DoubleChestResolvers.shape(level, pos, containerSize);
    }
}
