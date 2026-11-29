package net.p3pp3rf1y.sophisticatedcore.inventory;

import net.neoforged.neoforge.items.ItemStackHandler;

/** 精妙核心原始库存的反射测试替身。 */
public class InventoryHandler extends ItemStackHandler {
    private final InventoryPartitioner partitioner;
    private int inaccessibleSlot = -1;

    public InventoryHandler(int slots) {
        super(slots);
        partitioner = new InventoryPartitioner(slots);
    }

    public boolean isSlotAccessible(int slot) { return slot != inaccessibleSlot; }
    public InventoryPartitioner getInventoryPartitioner() { return partitioner; }
    public void setInaccessibleSlot(int slot) { inaccessibleSlot = slot; }
}
