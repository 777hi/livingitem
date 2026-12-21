package net.p3pp3rf1y.sophisticatedstorage.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** 精妙木桶的反射测试替身；类型与状态借用已注册的原版箱子。 */
public class BarrelBlockEntity extends BlockEntity {
    private final StorageWrapper wrapper;
    private boolean linkedStorage;
    private boolean packed;

    public BarrelBlockEntity(BlockPos pos, StorageWrapper wrapper) {
        super(BlockEntityType.CHEST, pos, Blocks.CHEST.defaultBlockState());
        this.wrapper = wrapper;
    }

    public StorageWrapper getStorageWrapper() { return wrapper; }
    public boolean isLinkedStorage() { return linkedStorage; }
    public boolean isBeingUpgraded() { return false; }
    public void setLinkedStorage(boolean linkedStorage) { this.linkedStorage = linkedStorage; }
    public boolean isPacked() { return packed; }
    public void setPacked(boolean packed) { this.packed = packed; }
}
