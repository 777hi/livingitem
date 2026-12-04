package com.qiqi.li.living.compat.sophisticated;

import java.util.List;

import javax.annotation.Nullable;

import com.qiqi.li.living.container.DoubleChestResolvers;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** 精妙存储拼合双箱的半位解析；BE 按类名判定，不直接引用第三方类。 */
public final class SophisticatedChestResolver implements DoubleChestResolvers.Resolver {

    private static final String CHEST_BE = "net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity";

    @Override
    public List<BlockPos> halves(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!isSsChest(be)) return List.of();

        BlockState state = be.getBlockState();
        ChestType chestType = state.getValue(ChestBlock.TYPE);
        if (chestType == ChestType.SINGLE) return List.of();

        BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(state));
        return chestType == ChestType.LEFT ? List.of(pos, otherPos) : List.of(otherPos, pos);
    }

    @Override
    @Nullable
    public BlockPos otherHalf(BlockEntity broken) {
        if (!isSsChest(broken)) return null;
        BlockState state = broken.getBlockState();
        if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return broken.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
    }

    private static boolean isSsChest(@Nullable BlockEntity be) {
        return be != null && CHEST_BE.equals(be.getClass().getName());
    }
}
