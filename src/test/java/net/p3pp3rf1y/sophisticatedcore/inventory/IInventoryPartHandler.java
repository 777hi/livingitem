package net.p3pp3rf1y.sophisticatedcore.inventory;

/** 精妙核心分区的反射测试替身。 */
public interface IInventoryPartHandler {
    int getSlots();

    record Default(int slots) implements IInventoryPartHandler {
        @Override public int getSlots() { return slots; }
    }
}
