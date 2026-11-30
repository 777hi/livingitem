package com.qiqi.li.living.container;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class StorageSlotsTest {
    @Test
    void playerMainRowsUseNativeIndicesAndNeverIncludeQuickSlots() {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer player = player(level);
        Inventory inventory = player.getInventory();
        InventoryMenu menu = new InventoryMenu(inventory, true, player);
        player.containerMenu = menu;
        when(player.getCapability(Capabilities.ItemHandler.ENTITY)).thenReturn(new PlayerInvWrapper(inventory));

        Slot first = slotOf(menu, inventory, 9);
        Slot second = slotOf(menu, inventory, 18);
        Slot third = slotOf(menu, inventory, 27);
        assertTrue(StorageSlots.isMenuStorage(menu, first));
        assertNull(StorageSlots.upper(menu, first));
        assertSame(first, StorageSlots.upper(menu, second));
        assertSame(second, StorageSlots.upper(menu, third));
        for (int excluded : new int[]{0, 8, 36, 39, 40}) {
            Slot slot = slotOf(menu, inventory, excluded);
            assertFalse(StorageSlots.isMenuStorage(menu, slot));
            assertNull(StorageSlots.resolve(player, slot));
        }
        assertFalse(StorageSlots.isMenuStorage(menu, menu.slots.getFirst()), "crafting output is not storage");
        assertFalse(StorageSlots.isMenuStorage(menu, new Slot(inventory, 18, second.x, second.y)));
        var target = StorageSlots.resolve(player, second);
        assertNotNull(target);
        assertEquals(18, target.slot());
        assertEquals(9, StorageSlots.upper(target.context(), target.slot()));
        assertFalse(StorageSlots.isStorage(target.context(), 8));
        assertFalse(StorageSlots.isStorage(target.context(), 36));

        when(player.getCapability(Capabilities.ItemHandler.ENTITY))
            .thenReturn(new PlayerInvWrapper(new Inventory(player)));
        assertNull(StorageSlots.resolve(player, second), "same wrapper class does not prove the same inventory");
        player.containerMenu = new InventoryMenu(inventory, true, player);
        assertNull(StorageSlots.resolve(player, second), "a prior menu slot is stale");
    }

    @Test
    void doubleChestMapsBothOrdersAndUpperCanCrossTheJoin() {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer player = player(level);
        BlockPos leftPos = new BlockPos(0, 64, 0);
        BlockPos rightPos = leftPos.east();
        BlockState leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
            .setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockState rightState = leftState.setValue(ChestBlock.TYPE, ChestType.RIGHT);
        ChestBlockEntity left = spy(new ChestBlockEntity(leftPos, leftState));
        ChestBlockEntity right = spy(new ChestBlockEntity(rightPos, rightState));
        doNothing().when(left).startOpen(player);
        doNothing().when(right).startOpen(player);
        attach(level, left, leftState);
        attach(level, right, rightState);
        when(player.canInteractWithBlock(leftPos, 4.0)).thenReturn(true);
        when(player.canInteractWithBlock(rightPos, 4.0)).thenReturn(true);
        InvWrapper tick = new InvWrapper(new CompoundContainer(right, left));
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, leftPos, null)).thenReturn(tick);
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, rightPos, null)).thenReturn(tick);
        ChestMenu menu = ChestMenu.sixRows(1, player.getInventory(), new CompoundContainer(right, left));
        player.containerMenu = menu;

        Slot below = menu.slots.get(27);
        assertSame(menu.slots.get(18), StorageSlots.upper(menu, below));
        var target = StorageSlots.resolve(player, below);
        assertNotNull(target);
        assertEquals(List.of(leftPos, rightPos), target.context().getAssociatedBlockPositions());
        assertEquals(27, target.slot());
        assertEquals(18, StorageSlots.upper(target.context(), target.slot()));
        assertTrue(target.context().trySetItemExact(target.slot(), new ItemStack(Items.STONE)));
        assertSame(Items.STONE, left.getItem(0).getItem());
        assertTrue(right.getItem(0).isEmpty());

        ChestMenu reversedMenu = ChestMenu.sixRows(2, player.getInventory(), new CompoundContainer(left, right));
        player.containerMenu = reversedMenu;
        assertEquals(27, StorageSlots.resolve(player, reversedMenu.slots.getFirst()).slot());
        assertEquals(0, StorageSlots.resolve(player, reversedMenu.slots.get(27)).slot());
        when(level.getBlockEntity(rightPos)).thenReturn(new ChestBlockEntity(rightPos, rightState));
        assertFalse(StorageSlots.isStorage(target.context(), 27), "a half was replaced at the same position");
        assertNull(StorageSlots.resolve(player, reversedMenu.slots.getFirst()));
    }

    @Test
    void clientMenuFindsActualUpperSlotButNeverCrossesToPlayerInventory() {
        ServerPlayer player = player(mock(ServerLevel.class));
        Inventory inventory = player.getInventory();
        ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x3, 1, inventory, new SimpleContainer(27), 3);
        Slot chestTop = menu.slots.getFirst();
        Slot firstPlayer = slotOf(menu, inventory, 9);
        assertNull(StorageSlots.upper(menu, chestTop));
        assertNull(StorageSlots.upper(menu, firstPlayer));
        assertSame(chestTop, StorageSlots.upper(menu, menu.slots.get(9)));
        assertSame(firstPlayer, StorageSlots.upper(menu, slotOf(menu, inventory, 18)));
    }

    @Test
    void singleBlockRejectsCoincidentHandlerAndReplacedBacking() {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer player = player(level);
        BlockPos pos = new BlockPos(1, 64, 2);
        BlockState state = Blocks.BARREL.defaultBlockState();
        BarrelBlockEntity barrel = spy(new BarrelBlockEntity(pos, state));
        doNothing().when(barrel).startOpen(player);
        attach(level, barrel, state);
        when(player.canInteractWithBlock(pos, 4.0)).thenReturn(true);
        ChestMenu menu = ChestMenu.threeRows(1, player.getInventory(), barrel);
        player.containerMenu = menu;
        Slot slot = menu.slots.get(9);

        when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)).thenReturn(new ItemStackHandler(27));
        assertNull(StorageSlots.resolve(player, slot), "all empty slots and equal capacity are not proof");
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)).thenReturn(new InvWrapper(barrel));
        var target = StorageSlots.resolve(player, slot);
        assertNotNull(target);
        assertEquals(9, target.slot());
        assertEquals(0, StorageSlots.upper(target.context(), 9));
        when(level.hasChunkAt(pos)).thenReturn(false);
        assertFalse(StorageSlots.isStorage(target.context(), 9));
        assertNull(StorageSlots.resolve(player, slot));
    }

    @Test
    void sidedCapabilityRequiresLiveBackingAndMapsNativeIndex() {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer player = player(level);
        BlockPos pos = new BlockPos(2, 64, 5);
        BlockState state = Blocks.SHULKER_BOX.defaultBlockState();
        ShulkerBoxBlockEntity shulker = new ShulkerBoxBlockEntity(pos, state);
        attach(level, shulker, state);
        var from = new SidedInvWrapper(shulker, Direction.NORTH);
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH))
            .thenReturn(new SidedInvWrapper(shulker, Direction.NORTH));
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)).thenReturn(new SidedInvWrapper(shulker, null));
        var mapped = StorageSlots.resolve(level, pos, Direction.NORTH, from, 9);
        assertNotNull(mapped);
        assertEquals(9, mapped.slot());
        assertEquals(0, StorageSlots.upper(mapped.context(), mapped.slot()));
        assertNull(StorageSlots.resolve(level, pos, Direction.SOUTH, from, 9));
        assertNull(StorageSlots.resolve(level, pos, Direction.NORTH, new ItemStackHandler(27), 9));
        ShulkerBoxMenu menu = new ShulkerBoxMenu(1, player.getInventory());
        assertSame(menu.slots.getFirst(), StorageSlots.upper(menu, menu.slots.get(9)));
        when(level.getBlockEntity(pos)).thenReturn(new ShulkerBoxBlockEntity(pos, state));
        assertNull(StorageSlots.resolve(level, pos, Direction.NORTH, from, 9));
    }

    private static ServerPlayer player(ServerLevel level) {
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.level()).thenReturn(level);
        when(player.getInventory()).thenReturn(new Inventory(player));
        when(player.getStringUUID()).thenReturn("storage-test");
        return player;
    }

    private static Slot slotOf(net.minecraft.world.inventory.AbstractContainerMenu menu, Inventory inventory, int index) {
        return menu.slots.stream().filter(s -> s.container == inventory && s.getContainerSlot() == index).findFirst().orElseThrow();
    }

    private static void attach(ServerLevel level, net.minecraft.world.level.block.entity.BlockEntity be, BlockState state) {
        be.setLevel(level);
        BlockPos pos = be.getBlockPos();
        when(level.hasChunkAt(pos)).thenReturn(true);
        when(level.getBlockEntity(pos)).thenReturn(be);
        when(level.getBlockState(pos)).thenReturn(state);
    }
}
