package net.p3pp3rf1y.sophisticatedcore.common.gui;

import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** 用精妙核心真实二进制名暴露菜单槽的 handler。 */
public class StorageInventorySlot extends SlotItemHandler {
    public StorageInventorySlot(IItemHandler handler, int slot) {
        super(handler, slot, 0, 0);
    }
}
