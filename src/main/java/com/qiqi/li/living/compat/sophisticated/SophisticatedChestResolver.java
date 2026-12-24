package com.qiqi.li.living.compat.sophisticated;

import java.util.List;

import javax.annotation.Nullable;

import com.qiqi.li.living.container.DoubleChestResolvers;
import com.qiqi.li.living.container.MultiblockShape;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** 精妙存储拼合双箱的半位解析；BE 按类名判定，不直接引用第三方类。 */
public final class SophisticatedChestResolver implements DoubleChestResolvers.Resolver {

    private static final String CHEST_BE = "net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity";

    /** 只认两半互指的精妙双箱（判据复用箱子自身的 getMainPos）；悬空半位按单箱。 */
    @Override
    public List<BlockPos> halves(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!isSsChest(be)) return List.of();

        BlockState state = be.getBlockState();
        ChestType chestType = state.getValue(ChestBlock.TYPE);
        if (chestType == ChestType.SINGLE) return List.of();

        if (chestType == ChestType.LEFT) {
            BlockPos mainPos = SophisticatedStorageAdapter.chestMainPos(be);
            return mainPos != null && !mainPos.equals(pos) ? List.of(pos, mainPos) : List.of();
        }
        BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(state));
        BlockEntity other = level.getBlockEntity(otherPos);
        return isSsChest(other) && pos.equals(SophisticatedStorageAdapter.chestMainPos(other))
                ? List.of(otherPos, pos) : List.of();
    }

    @Override
    @Nullable
    public BlockPos otherHalf(BlockEntity broken) {
        if (!isSsChest(broken)) return null;
        BlockState state = broken.getBlockState();
        ChestType chestType = state.getValue(ChestBlock.TYPE);
        if (chestType == ChestType.SINGLE) return null;
        BlockPos pos = broken.getBlockPos();
        if (chestType == ChestType.LEFT) {
            BlockPos mainPos = SophisticatedStorageAdapter.chestMainPos(broken);
            return mainPos != null && !mainPos.equals(pos) ? mainPos : null;
        }
        BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(state));
        Level level = broken.getLevel();
        BlockEntity other = level == null ? null : level.getBlockEntity(otherPos);
        return isSsChest(other) && pos.equals(SophisticatedStorageAdapter.chestMainPos(other)) ? otherPos : null;
    }

    /**
     * 精妙双箱的合并存储以主半（RIGHT）为基座：主半槽在前、副半从槽数偏移起
     * （{@code ChestBlockEntity#getMainPos} 认 RIGHT，{@code moveStacksToMain} 写到 offset）。
     */
    @Override
    public MultiblockShape shape(Level level, BlockPos pos, int containerSize) {
        List<BlockPos> parts = halves(level, pos);
        if (parts.size() != 2) return MultiblockShape.EMPTY;
        return MultiblockShape.evenSplit(parts, containerSize, 1, 0);
    }

    private static boolean isSsChest(@Nullable BlockEntity be) {
        return be != null && CHEST_BE.equals(be.getClass().getName());
    }
}
