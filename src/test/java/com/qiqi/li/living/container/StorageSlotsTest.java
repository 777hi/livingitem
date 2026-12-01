package com.qiqi.li.living.container;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StorageSlotsTest {
    @Test
    void playerInventoryIncludesQuickSlotsAndFirstRowOutputsToThem() {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer player = player(level);
        Inventory inventory = player.getInventory();
        InventoryMenu menu = new InventoryMenu(inventory, true, player);
        player.containerMenu = menu;
        when(player.getCapability(Capabilities.ItemHandler.ENTITY)).thenReturn(new PlayerInvWrapper(inventory));

        Slot quick = slotOf(menu, inventory, 0);
        Slot firstRow = slotOf(menu, inventory, 9);
        Slot secondRow = slotOf(menu, inventory, 18);
        assertTrue(StorageSlots.isMenuStorage(menu, quick));
        assertNull(StorageSlots.upper(menu, quick), "快捷栏在 GUI 底部，没有上方槽");
        assertNull(StorageSlots.upper(menu, firstRow), "背包首行在 GUI 上方也没有槽（快捷栏在下方）");
        assertSame(firstRow, StorageSlots.upper(menu, secondRow));

        var target = StorageSlots.resolve(player, secondRow);
        assertNotNull(target);
        assertEquals(18, target.slot());
        assertEquals(9, StorageSlots.upper(target.context(), target.slot()));
        assertEquals(0, StorageSlots.upper(target.context(), 9), "背包首行上邻 = 快捷栏");
        assertTrue(StorageSlots.isStorage(target.context(), 0));
        assertFalse(StorageSlots.isStorage(target.context(), target.context().getSize()));

        assertFalse(StorageSlots.isMenuStorage(menu, menu.slots.getFirst()), "合成输出不算储物槽");
        assertFalse(StorageSlots.isMenuStorage(menu, new Slot(inventory, 18, secondRow.x, secondRow.y)),
            "菜单外的槽不算");
    }

    @Test
    void chestMenuUpperMatchesByScreenCoordinates() {
        ServerPlayer player = player(mock(ServerLevel.class));
        ChestMenu menu = new ChestMenu(MenuType.GENERIC_9x6, 1,
            player.getInventory(), new SimpleContainer(54), 6);
        Slot below = menu.slots.get(45);
        assertSame(menu.slots.get(36), StorageSlots.upper(menu, below));
        assertNull(StorageSlots.upper(menu, menu.slots.getFirst()));
        assertNull(StorageSlots.upper(menu, slotOf(menu, player.getInventory(), 9)),
            "箱子界面里玩家背包首行的上方是箱子末行，但容器不同 → 不跨界");
    }

    @Test
    void staleCapabilityCannotProveOwnership() {
        ServerLevel level = mock(ServerLevel.class);
        ServerPlayer player = player(level);
        Inventory inventory = player.getInventory();
        InventoryMenu menu = new InventoryMenu(inventory, true, player);
        player.containerMenu = menu;
        when(player.getCapability(Capabilities.ItemHandler.ENTITY)).thenReturn(new PlayerInvWrapper(inventory));
        Slot slot = slotOf(menu, inventory, 18);
        assertNotNull(StorageSlots.resolve(player, slot));

        player.containerMenu = new InventoryMenu(inventory, true, player);
        assertNull(StorageSlots.resolve(player, slot), "旧菜单槽已失效");
    }

    @Test
    void contextUpperUsesLiveWidthAndSlots() {
        ServerPlayer player = player(mock(ServerLevel.class));
        Inventory inventory = player.getInventory();
        var ctx = ContainerLivingItemHandler.buildContext(
            new PlayerInvWrapper(inventory), inventory, player.level());
        assertEquals(9, ctx.getWidth());
        assertEquals(0, StorageSlots.upper(ctx, 9));
        assertEquals(9, StorageSlots.upper(ctx, 18));
        assertFalse(StorageSlots.isStorage(ctx, -1));
    }

    private static ServerPlayer player(ServerLevel level) {
        ServerPlayer player = mock(ServerPlayer.class);
        when(player.level()).thenReturn(level);
        when(player.getInventory()).thenReturn(new Inventory(player));
        when(player.getStringUUID()).thenReturn("storage-test");
        return player;
    }

    private static Slot slotOf(AbstractContainerMenu menu, Inventory inventory, int index) {
        return menu.slots.stream().filter(s -> s.container == inventory && s.getContainerSlot() == index).findFirst().orElseThrow();
    }
}
