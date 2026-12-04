package net.p3pp3rf1y.sophisticatedstorage.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** 精妙存储箱子的反射测试替身；类型与状态借用已注册的原版箱子。 */
public class ChestBlockEntity extends BlockEntity {
    private final StorageWrapper wrapper;
    private ChestBlockEntity mainChest;
    private boolean linkedStorage;

    public ChestBlockEntity(BlockPos pos, StorageWrapper wrapper) {
        super(BlockEntityType.CHEST, pos, Blocks.CHEST.defaultBlockState());
        this.wrapper = wrapper;
    }

    public void setMainChest(ChestBlockEntity mainChest) {
        this.mainChest = mainChest;
    }

    public StorageWrapper getStorageWrapper() {
        return wrapper;
    }

    public ChestBlockEntity getMainChestBlockEntity() {
        return mainChest != null ? mainChest : this;
    }

    public boolean isLinkedStorage() {
        return linkedStorage;
    }

    public boolean isBeingUpgraded() {
        return false;
    }

    public void setLinkedStorage(boolean linkedStorage) {
        this.linkedStorage = linkedStorage;
    }
}
