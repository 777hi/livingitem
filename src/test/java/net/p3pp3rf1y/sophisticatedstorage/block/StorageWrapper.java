package net.p3pp3rf1y.sophisticatedstorage.block;

import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;

/** 精妙存储 wrapper 的反射测试替身。 */
public class StorageWrapper {
    private final InventoryHandler inventory;
    private int columnsTaken;

    public StorageWrapper(int slots) { inventory = new InventoryHandler(slots); }

    public InventoryHandler getInventoryHandler() { return inventory; }
    public int getColumnsTaken() { return columnsTaken; }
    public int getNumberOfSlotRows() {
        int slots = inventory.getSlots();
        return Math.ceilDiv(slots, slots <= 81 ? 9 : 12);
    }

    public void setColumnsTaken(int columnsTaken) { this.columnsTaken = columnsTaken; }
}
