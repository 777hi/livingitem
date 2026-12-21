package com.qiqi.li.living.compat.sophisticated;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.p3pp3rf1y.sophisticatedstorage.block.BarrelBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper;

/** 精妙存储 adapter 放置态列数解析的守卫。 */
class SophisticatedStorageAdapterTest {

    private static final BlockPos POS = new BlockPos(11, 64, -7);
    private final SophisticatedStorageAdapter adapter = new SophisticatedStorageAdapter();

    @Test
    @DisplayName("双箱副箱转发主箱合并视图取列数，不按副箱基础档推")
    void doubleChest_halfResolvesColumnsFromMainChest() {
        // 副箱保留拼合前基础档 54 槽（9 列）；主箱合并视图 108 槽（12 列）。
        ChestBlockEntity mainChest = new ChestBlockEntity(POS, new StorageWrapper(108));
        ChestBlockEntity half = new ChestBlockEntity(POS.above(), new StorageWrapper(54));
        half.setMainChest(mainChest);

        assertEquals(12, adapter.columnsOfBlockEntity(half),
                "副箱必须转发到主箱合并视图，列数随主箱 wrapper");
        assertEquals(12, adapter.columnsOfBlockEntity(mainChest));
    }

    @Test
    @DisplayName("占列升级：宽 = 基准列 − 占列数（与精妙 GUI getSlotsOnLine 同式）")
    void columnsTaken_narrowsColumnsByTakenCount() {
        StorageWrapper doubleChest = new StorageWrapper(162);
        doubleChest.setColumnsTaken(2);
        assertEquals(10, adapter.columnsOfBlockEntity(new ChestBlockEntity(POS, doubleChest)),
                "162 槽占 2 列：(162 + 2×14 > 81 ⇒ 基准 12) − 2 = 10");

        StorageWrapper goldSingle = new StorageWrapper(81);
        goldSingle.setColumnsTaken(2);
        assertEquals(10, adapter.columnsOfBlockEntity(new ChestBlockEntity(POS, goldSingle)),
                "81 槽占 2 列：基准升到 12（81 + 2×9 > 81），12 − 2 = 10");

        StorageWrapper small = new StorageWrapper(54);
        small.setColumnsTaken(2);
        assertEquals(7, adapter.columnsOfBlockEntity(new ChestBlockEntity(POS, small)),
                "54 槽占 2 列：基准仍 9（54 + 2×6 <= 81），9 − 2 = 7");
    }

    @Test
    @DisplayName("占列吃光整行宽或打包装态时不给布局")
    void columnsTakenExhaustedOrPacked_resolvesNoLayout() {
        StorageWrapper exhausted = new StorageWrapper(162);
        exhausted.setColumnsTaken(12);
        assertEquals(0, adapter.columnsOfBlockEntity(new ChestBlockEntity(POS, exhausted)));

        ChestBlockEntity packed = new ChestBlockEntity(POS, new StorageWrapper(81));
        packed.setPacked(true);
        assertEquals(0, adapter.columnsOfBlockEntity(packed));

        BarrelBlockEntity packedBarrel = new BarrelBlockEntity(POS, new StorageWrapper(81));
        packedBarrel.setPacked(true);
        assertEquals(0, adapter.columnsOfBlockEntity(packedBarrel));
    }
}
