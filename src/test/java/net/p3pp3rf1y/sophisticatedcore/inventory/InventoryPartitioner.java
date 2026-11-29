package net.p3pp3rf1y.sophisticatedcore.inventory;

/** 反射测试替身；实际分区起点不依赖分区报告的容量。 */
public class InventoryPartitioner {
    private IInventoryPartHandler firstPart;
    private final IInventoryPartHandler otherPart;
    private int otherPartStart;

    public InventoryPartitioner(int slots) {
        firstPart = new IInventoryPartHandler.Default(slots);
        otherPartStart = slots;
        otherPart = () -> slots - otherPartStart;
    }

    public IInventoryPartHandler getPartBySlot(int slot) {
        return slot < otherPartStart ? firstPart : otherPart;
    }

    public void setFirstPart(IInventoryPartHandler part) { firstPart = part; }
    public void setOtherPartStart(int slot) { otherPartStart = slot; }
}
