package net.p3pp3rf1y.sophisticatedstorage.common.gui;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageInventorySlot;
import net.p3pp3rf1y.sophisticatedstorage.block.BarrelBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper;

/** 精妙存储菜单替身；额外显示槽不属于主库存。 */
public class StorageContainerMenu extends AbstractContainerMenu {
    private final BarrelBlockEntity blockEntity;
    private final int storageSlots;
    private int broadcasts;

    public StorageContainerMenu(int id, BarrelBlockEntity blockEntity, IItemHandler slotInventory) {
        super(null, id);
        this.blockEntity = blockEntity;
        storageSlots = blockEntity.getStorageWrapper().getInventoryHandler().getSlots();
        for (int slot = 0; slot < storageSlots; slot++) {
            addSlot(new StorageInventorySlot(slotInventory, slot));
        }
    }

    public BarrelBlockEntity getStorageBlockEntity() { return blockEntity; }
    public StorageWrapper getStorageWrapper() { return blockEntity.getStorageWrapper(); }
    public boolean isStorageInventorySlot(int index) { return index >= 0 && index < storageSlots; }
    public int getNumberOfStorageInventorySlots() { return storageSlots; }
    public Slot addExtraSlot(Slot slot) { return addSlot(slot); }
    public int broadcasts() { return broadcasts; }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return true; }
    @Override public void broadcastChanges() { broadcasts++; super.broadcastChanges(); }
}
