package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;

import java.util.List;

import javax.annotation.Nullable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 双箱解析注册口编排回归：首非空胜出、空解析器被跳过、清空后回落兜底。 */
class DoubleChestResolversTest {

    private static final BlockPos P1 = new BlockPos(1, 64, 1);
    private static final BlockPos P2 = new BlockPos(2, 64, 1);
    private static final BlockPos P3 = new BlockPos(3, 64, 1);

    private Level level;
    private BlockEntity broken;

    @BeforeEach
    void isolate() {
        DoubleChestResolvers.clearForTest();
        level = Mockito.mock(Level.class);
        BlockState state = Mockito.mock(BlockState.class);
        Block block = Mockito.mock(Block.class);
        Mockito.when(level.getBlockState(any())).thenReturn(state);
        Mockito.when(state.getBlock()).thenReturn(block);
        broken = Mockito.mock(BlockEntity.class);
        Mockito.when(broken.getBlockState()).thenReturn(state);
        Mockito.when(broken.getBlockPos()).thenReturn(P1);
    }

    @AfterEach
    void tearDown() {
        DoubleChestResolvers.clearForTest();
    }

    private static DoubleChestResolvers.Resolver stub(List<BlockPos> halves, @Nullable BlockPos other) {
        return new DoubleChestResolvers.Resolver() {
            @Override
            public List<BlockPos> halves(Level l, BlockPos p) {
                return halves;
            }

            @Override
            @Nullable
            public BlockPos otherHalf(BlockEntity broken) {
                return other;
            }
        };
    }

    @Test
    @DisplayName("首个非空解析器胜出")
    void firstNonEmptyResolverWins() {
        DoubleChestResolvers.register(stub(List.of(P1, P2), P2));

        assertEquals(List.of(P1, P2), DoubleChestResolvers.findHalves(level, P1));
        assertEquals(P2, DoubleChestResolvers.otherHalf(broken));
    }

    @Test
    @DisplayName("返回空的解析器被跳过，落到下一个非空解析器")
    void emptyResolverIsSkipped() {
        DoubleChestResolvers.register(stub(List.of(), null));
        DoubleChestResolvers.register(stub(List.of(P2, P3), P3));

        assertEquals(List.of(P2, P3), DoubleChestResolvers.findHalves(level, P2));
        assertEquals(P3, DoubleChestResolvers.otherHalf(broken));
    }

    @Test
    @DisplayName("清空注册后回落内置兜底（非箱子返回空 / null）")
    void clearForTest_fallsBackToVanilla() {
        DoubleChestResolvers.register(stub(List.of(P1, P2), P2));
        DoubleChestResolvers.clearForTest();

        assertEquals(List.of(), DoubleChestResolvers.findHalves(level, P1));
        assertNull(DoubleChestResolvers.otherHalf(broken));
    }
}
