package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 迁移护栏：**从方块推导出的生成分支必须与手抄的 {@code PROFILES} 逐字段相等**。
 *
 * <p>为什么要这条测试：「树苗长成什么」此前是 14 条手写条目，抄错/抄漏完全是静默的 ——
 * 2026-12-01 那轮 `Soil` 偏差就是手抄表与原版脱节的后果。现在有了 {@link GrowerAccess}
 * （mixin 读 {@code TreeGrower} / {@code MushroomBlock.feature}），先证明推导 == 手抄，
 * 才允许把运行时切过去、把表删掉。</p>
 *
 * <p>本测试运行在 **mixin 未加载** 的 JUnit 环境里，走的是 {@link GrowerAccess} 的反射兜底路径
 * —— 这恰好也验证了兜底是通的：两条路径读到的是同一批字段。</p>
 */
class SaplingProfileDerivationTest {

    @Test
    @DisplayName("每种已登记种子的方块都能推导出与手抄表一致的分支")
    void derivedBranchesMatchHandWrittenTable() {
        assertFalse(SaplingProfiles.seeds().isEmpty(), "手抄表不该是空的");
        for (Item seed : SaplingProfiles.seeds()) {
            var block = ((BlockItem) seed).getBlock();
            SaplingProfiles.Derived derived = SaplingProfiles.derive(block);
            assertNotNull(derived, () -> seed + " 的方块推导不出生成分支");

            assertEquals(SaplingProfiles.branch(seed, false), derived.ordinary(),
                () -> seed + " 的普通分支与手抄表不一致");
            assertEquals(SaplingProfiles.branch(seed, true), derived.mega(),
                () -> seed + " 的巨树分支与手抄表不一致");
        }
    }

    @Test
    @DisplayName("非树苗方块推导为 null，不误伤")
    void nonPlantBlocksHaveNoGrower() {
        assertNull(SaplingProfiles.derive(Blocks.STONE));
        assertNull(SaplingProfiles.derive(Blocks.FARMLAND));
        assertNull(SaplingProfiles.derive(Blocks.OAK_LOG));
    }
}
