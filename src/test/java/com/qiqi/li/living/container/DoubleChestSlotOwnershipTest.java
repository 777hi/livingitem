package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/**
 * P0：用真实半箱存储证明双箱槽位归属。
 *
 * <p>不是只证明「菜单侧 == tick 侧」—— 两条路径可能一起答错。这里直接从原版
 * {@link ChestBlock#getContainer} 得到合并存储，再用两半各自的标记物品验证
 * 槽 0..26 属 RIGHT、27..53 属 LEFT；并核对 {@link MultiblockShape} 的槽段归属。</p>
 */
class DoubleChestSlotOwnershipTest {

    @Test
    @DisplayName("原版真实合并：CompoundContainer(FIRST=RIGHT, SECOND=LEFT)，槽 0..26 读 RIGHT、27..53 读 LEFT")
    void vanillaRealMerge_slotOwnershipAndShape() {
        BlockPos rightPos = new BlockPos(1, 64, 0);
        BlockState rightState = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.TYPE, ChestType.RIGHT)
            .setValue(ChestBlock.FACING, Direction.NORTH);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.TYPE, ChestType.LEFT)
            .setValue(ChestBlock.FACING, Direction.NORTH);

        ChestBlockEntity right = new ChestBlockEntity(rightPos, rightState);
        ChestBlockEntity left = new ChestBlockEntity(leftPos, leftState);
        right.setItem(0, new ItemStack(Items.DIAMOND));
        right.setItem(26, new ItemStack(Items.IRON_INGOT));
        left.setItem(0, new ItemStack(Items.COAL));
        left.setItem(26, new ItemStack(Items.GOLD_INGOT));

        ServerLevel level = mockLevel(
            Map.of(rightPos, rightState, leftPos, leftState),
            Map.of(rightPos, right, leftPos, left));
        Container merged = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, rightState, level, rightPos, false);

        assertNotNull(merged);
        assertInstanceOf(CompoundContainer.class, merged);
        assertEquals(54, merged.getContainerSize());
        assertEquals(Items.DIAMOND, merged.getItem(0).getItem(), "槽 0 = RIGHT 半（FIRST）");
        assertEquals(Items.IRON_INGOT, merged.getItem(26).getItem(), "槽 26 = RIGHT 半末格");
        assertEquals(Items.COAL, merged.getItem(27).getItem(), "槽 27 = LEFT 半（SECOND）首格");
        assertEquals(Items.GOLD_INGOT, merged.getItem(53).getItem(), "槽 53 = LEFT 半末格");

        // NeoForge 能力面（CapabilityHooks 注册方块能力时用 override=true + InvWrapper）——
        // 从任一半查询都应得到同一合并槽序，不能按查询位置翻转
        var wrapped = new InvWrapper(merged);
        assertEquals(Items.DIAMOND, wrapped.getStackInSlot(0).getItem(), "InvWrapper 槽 0 = RIGHT");
        assertEquals(Items.COAL, wrapped.getStackInSlot(27).getItem(), "InvWrapper 槽 27 = LEFT");
        Container fromLeft = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, leftState, level, leftPos, true);
        assertNotNull(fromLeft, "从 LEFT 半查询能力面同样应得到合并容器");
        assertEquals(Items.DIAMOND, fromLeft.getItem(0).getItem(), "从 LEFT 查询仍 FIRST=RIGHT");
        assertEquals(Items.COAL, fromLeft.getItem(27).getItem(), "从 LEFT 查询仍 SECOND=LEFT");

        MultiblockShape shape = DoubleChestResolvers.shape(level, rightPos, merged.getContainerSize());
        assertEquals(List.of(leftPos, rightPos), shape.parts(), "位置规范序仍是 [LEFT, RIGHT]");
        assertEquals(rightPos, shape.partOfSlot(0));
        assertEquals(rightPos, shape.partOfSlot(26));
        assertEquals(leftPos, shape.partOfSlot(27));
        assertEquals(leftPos, shape.partOfSlot(53));

        // 上下文暴露同一形状（槽位归属来源唯一；不得再用位置下标 / 均分）
        SimpleContainerContext ctx = new SimpleContainerContext(new ItemStackHandler(54), null,
            List.of(leftPos, rightPos), List.of(), level);
        assertEquals(rightPos, ctx.getMultiblockShape().partOfSlot(13));
        assertEquals(leftPos, ctx.getMultiblockShape().partOfSlot(40));
    }

    @Test
    @DisplayName("单箱 / 玩家式无位置容器：没有多方块形状")
    void singleBlock_hasEmptyShape() {
        BlockPos pos = new BlockPos(2, 64, 0);
        BlockState state = Blocks.CHEST.defaultBlockState();
        ChestBlockEntity chest = new ChestBlockEntity(pos, state);
        ServerLevel level = mockLevel(Map.of(pos, state), Map.of(pos, chest));

        SimpleContainerContext ctx = new SimpleContainerContext(new ItemStackHandler(27), null,
            List.of(pos), List.of(), level);
        assertEquals(MultiblockShape.EMPTY, ctx.getMultiblockShape());
    }

    private static ServerLevel mockLevel(Map<BlockPos, BlockState> states, Map<BlockPos, BlockEntity> entities) {
        ServerLevel level = mock(ServerLevel.class);
        when(level.getBlockState(any(BlockPos.class)))
            .thenAnswer(invocation -> states.getOrDefault(invocation.getArgument(0), Blocks.AIR.defaultBlockState()));
        when(level.getBlockEntity(any(BlockPos.class)))
            .thenAnswer(invocation -> entities.get(invocation.getArgument(0)));
        entities.values().forEach(be -> be.setLevel(level));
        return level;
    }
}
