package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * 开盖注册口回归：注册口优先、原版 {@code LidBlockEntity} 兜底、未命中回落
 * {@code blockEvent(1, ·)}。
 */
class LidOpenersTest {

    private static final BlockPos POS = new BlockPos(1, 64, 1);

    @BeforeEach
    void setUp() {
        LidOpeners.clearForTest();
    }

    @AfterEach
    void tearDown() {
        LidOpeners.clearForTest();
    }

    @Test
    @DisplayName("原版箱子实现 LidBlockEntity ⇒ 兜底判据 true；木桶 / null ⇒ false")
    void vanillaFallback() {
        assertTrue(LidOpeners.isLidded(
            new ChestBlockEntity(POS, Blocks.CHEST.defaultBlockState())));
        assertFalse(LidOpeners.isLidded(
            new BarrelBlockEntity(POS, Blocks.BARREL.defaultBlockState())));
        assertFalse(LidOpeners.isLidded(null));
    }

    @Test
    @DisplayName("注册口优先：非原版协议的实体也能认成有盖宿主，开盖走注册器")
    void registeredOpenerTakesPrecedence() {
        BarrelBlockEntity barrel = new BarrelBlockEntity(POS, Blocks.BARREL.defaultBlockState());
        ServerLevel level = mock(ServerLevel.class);
        when(level.getBlockEntity(POS)).thenReturn(barrel);

        boolean[] opened = new boolean[1];
        LidOpeners.register(new LidOpeners.Opener() {
            @Override
            public boolean isLidded(BlockEntity be) {
                return be == barrel;
            }

            @Override
            public void setOpen(ServerLevel l, BlockPos p, boolean open) {
                opened[0] = open;
            }
        });

        assertTrue(LidOpeners.isLidded(barrel));
        LidOpeners.setOpen(level, POS, true);
        assertTrue(opened[0]);
        verify(level, never()).blockEvent(any(), any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("未命中注册口 ⇒ 回落原版 blockEvent(1, ·)")
    void vanillaFallbackSendsBlockEvent() {
        ChestBlockEntity chest = new ChestBlockEntity(POS, Blocks.CHEST.defaultBlockState());
        ServerLevel level = mock(ServerLevel.class);
        when(level.getBlockEntity(POS)).thenReturn(chest);
        when(level.getBlockState(POS)).thenReturn(chest.getBlockState());

        LidOpeners.setOpen(level, POS, true);

        verify(level).blockEvent(POS, chest.getBlockState().getBlock(), 1, 1);
    }
}
