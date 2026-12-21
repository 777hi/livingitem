package com.qiqi.li.living.compat.sophisticated;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper;

/** 精妙双箱半位解析：邻居校验以箱子自身的 getMainPos 为准，悬空半位按单箱。 */
class SophisticatedChestResolverTest {

    private static final BlockPos RIGHT_POS = new BlockPos(1, 64, 0);
    private static final BlockState RIGHT_STATE =
            Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT);
    private static final BlockPos LEFT_POS = RIGHT_POS.relative(ChestBlock.getConnectedDirection(RIGHT_STATE));
    private static final BlockState LEFT_STATE =
            Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);

    private final SophisticatedChestResolver resolver = new SophisticatedChestResolver();

    private static ChestBlockEntity chest(BlockPos pos, BlockState state) {
        ChestBlockEntity be = new ChestBlockEntity(pos, new StorageWrapper(54));
        be.setBlockState(state);
        return be;
    }

    @Test
    @DisplayName("两半互指的真双箱：无论从哪半问，规范序都是 [LEFT, RIGHT]")
    void linkedPair_resolvesBothHalvesInCanonicalOrder() {
        Level level = mock(Level.class);
        ChestBlockEntity left = chest(LEFT_POS, LEFT_STATE);
        ChestBlockEntity right = chest(RIGHT_POS, RIGHT_STATE);
        left.setLevel(level);
        right.setLevel(level);
        left.setMainPos(RIGHT_POS);
        right.setMainPos(RIGHT_POS);      // 精妙 RIGHT 的 getMainPos 恒返回自身
        when(level.getBlockEntity(LEFT_POS)).thenReturn(left);
        when(level.getBlockEntity(RIGHT_POS)).thenReturn(right);

        assertEquals(List.of(LEFT_POS, RIGHT_POS), resolver.halves(level, LEFT_POS));
        assertEquals(List.of(LEFT_POS, RIGHT_POS), resolver.halves(level, RIGHT_POS));
        assertEquals(RIGHT_POS, resolver.otherHalf(left));
        assertEquals(LEFT_POS, resolver.otherHalf(right));
    }

    @Test
    @DisplayName("悬空 LEFT（getMainPos 自认主半位）：不把相邻方块当另一半")
    void danglingLeft_treatedAsSingle() {
        Level level = mock(Level.class);
        ChestBlockEntity left = chest(LEFT_POS, LEFT_STATE);     // 默认 getMainPos = 自身
        ChestBlockEntity right = chest(RIGHT_POS, RIGHT_STATE);
        when(level.getBlockEntity(LEFT_POS)).thenReturn(left);
        when(level.getBlockEntity(RIGHT_POS)).thenReturn(right);

        assertTrue(resolver.halves(level, LEFT_POS).isEmpty());
        assertNull(resolver.otherHalf(left));
    }

    @Test
    @DisplayName("RIGHT 的邻居 LEFT 不认它为主半位：整对按单箱")
    void rightWithUnlinkedNeighbour_treatedAsSingle() {
        Level level = mock(Level.class);
        ChestBlockEntity left = chest(LEFT_POS, LEFT_STATE);     // 悬空 LEFT
        ChestBlockEntity right = chest(RIGHT_POS, RIGHT_STATE);
        right.setLevel(level);
        when(level.getBlockEntity(LEFT_POS)).thenReturn(left);
        when(level.getBlockEntity(RIGHT_POS)).thenReturn(right);

        assertTrue(resolver.halves(level, RIGHT_POS).isEmpty());
        assertNull(resolver.otherHalf(right));
    }
}
