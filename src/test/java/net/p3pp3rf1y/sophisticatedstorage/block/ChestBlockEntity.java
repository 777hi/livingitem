package net.p3pp3rf1y.sophisticatedstorage.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** 精妙存储箱子的反射测试替身；类型与状态借用已注册的原版箱子。 */
public class ChestBlockEntity extends BlockEntity {
    private final BlockPos pos;
    private final StorageWrapper wrapper;
    private ChestBlockEntity mainChest;
    private BlockPos mainPos;
    private boolean linkedStorage;
    private boolean packed;

    public ChestBlockEntity(BlockPos pos, StorageWrapper wrapper) {
        super(BlockEntityType.CHEST, pos, Blocks.CHEST.defaultBlockState());
        this.pos = pos;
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

    /** 精妙 getMainPos 的替身：默认自认主半位（悬空/单箱），测试显式设置才指向主半位。 */
    public BlockPos getMainPos() {
        return mainPos != null ? mainPos : pos;
    }

    public void setMainPos(BlockPos mainPos) {
        this.mainPos = mainPos;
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

    public boolean isPacked() {
        return packed;
    }

    public void setPacked(boolean packed) {
        this.packed = packed;
    }
}
