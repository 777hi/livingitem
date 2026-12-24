package com.qiqi.li.testutil;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;

import com.qiqi.li.living.container.ContainerLayoutResolver;
import com.qiqi.li.living.container.SimpleContainerContext;

/**
 * 测试夹具：显式把「按槽数推得的常见列数」作为已知列数（LIVE）注入，
 * 复现旧测试夹具隐含的 9 / 10 / 12 列几何，而不依赖生产层的布局猜测。
 */
public class TestKnownContext extends SimpleContainerContext {

    private final int columns;

    private static int guess(int size) {
        return ContainerLayoutResolver.suggestedColumns(size);
    }

    public TestKnownContext(IItemHandler handler) {
        super(handler);
        this.columns = guess(handler.getSlots());
    }

    public TestKnownContext(IItemHandler handler, Level level) {
        super(handler, level);
        this.columns = guess(handler.getSlots());
    }

    public TestKnownContext(IItemHandler handler, Inventory inventory) {
        super(handler, inventory);
        this.columns = guess(handler.getSlots());
    }

    public TestKnownContext(IItemHandler handler, List<BlockPos> positions, List<BlockEntity> blockEntities) {
        super(handler, positions, blockEntities);
        this.columns = guess(handler.getSlots());
    }

    public TestKnownContext(IItemHandler handler, Inventory inventory, List<BlockPos> positions,
                            List<BlockEntity> blockEntities, Level level) {
        super(handler, inventory, positions, blockEntities, level);
        this.columns = guess(handler.getSlots());
    }

    public TestKnownContext(IItemHandler handler, Inventory inventory, List<BlockPos> positions,
                            List<BlockEntity> blockEntities, Level level, String explicitContainerKey) {
        super(handler, inventory, positions, blockEntities, level, explicitContainerKey);
        this.columns = guess(handler.getSlots());
    }

    @Override
    public int getLiveColumns() {
        return columns;
    }
}
