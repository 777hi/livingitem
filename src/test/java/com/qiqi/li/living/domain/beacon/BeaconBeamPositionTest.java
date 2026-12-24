package com.qiqi.li.living.domain.beacon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.container.DoubleChestResolvers;
import com.qiqi.li.living.container.SimpleContainerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 信标光束起点按槽位真实归属（{@link com.qiqi.li.living.container.MultiblockShape}）取部件，
 * 不再按位置列表下标 / 均分（原版双箱槽 0..26 = RIGHT、27..53 = LEFT）。
 */
class BeaconBeamPositionTest {

    @BeforeEach
    @AfterEach
    void clearResolvers() {
        DoubleChestResolvers.clearForTest();
    }

    @Test
    @DisplayName("原版双箱：槽 0/26 光束在 RIGHT 半箱，27/53 在 LEFT 半箱")
    void doubleChest_beamFollowsRealSlotOwnership() {
        BlockPos rightPos = new BlockPos(10, 64, 0);
        BlockState rightState = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.TYPE, ChestType.RIGHT)
            .setValue(ChestBlock.FACING, Direction.NORTH);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.TYPE, ChestType.LEFT)
            .setValue(ChestBlock.FACING, Direction.NORTH);

        Level level = mock(Level.class);
        when(level.getBlockState(leftPos)).thenReturn(leftState);
        when(level.getBlockState(rightPos)).thenReturn(rightState);
        SimpleContainerContext ctx = new SimpleContainerContext(new ItemStackHandler(54), null,
            List.of(leftPos, rightPos), List.of(), level);

        assertEquals(rightPos, BeaconFunction.resolveBeamPosition(ctx, 0, leftPos));
        assertEquals(rightPos, BeaconFunction.resolveBeamPosition(ctx, 26, leftPos));
        assertEquals(leftPos, BeaconFunction.resolveBeamPosition(ctx, 27, leftPos));
        assertEquals(leftPos, BeaconFunction.resolveBeamPosition(ctx, 53, leftPos));
    }

    @Test
    @DisplayName("单箱 / 无形状容器：光束起点回落到宿主格")
    void singleChest_fallsBackToHostPos() {
        BlockPos pos = new BlockPos(12, 64, 0);
        Level level = mock(Level.class);
        when(level.getBlockState(pos)).thenReturn(Blocks.CHEST.defaultBlockState());
        SimpleContainerContext ctx = new SimpleContainerContext(new ItemStackHandler(27), null,
            List.of(pos), List.of(), level);

        assertEquals(pos, BeaconFunction.resolveBeamPosition(ctx, 13, pos));
    }
}
