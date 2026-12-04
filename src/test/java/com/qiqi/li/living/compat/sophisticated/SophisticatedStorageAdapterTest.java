package com.qiqi.li.living.compat.sophisticated;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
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
}
