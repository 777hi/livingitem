package com.qiqi.li.living.domain.beacon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 底座判定的可测部分：{@code isBase} 真值表 + 非方块 / 空栈拒绝。
 *
 * <p>⚠️ <b>柱高数值不进单测</b>：真实栈的肯定断言依赖 {@code BEACON_BASE_BLOCKS} tag，
 * 而单测环境不加载 tag（{@code stack.is(TagKey)} 恒 false）⇒ 只测「未活化 ⇒ false」
 * 这一半，材质那半由游戏内验证兜底（同 {@code BeaconFeedHandlerTest} 的边界说明）。</p>
 */
class BeaconBaseBlocksTest {

    @Test
    @DisplayName("真值表：标签命中 + 已活化才算底座")
    void isBase_truthTable() {
        assertTrue(BeaconBaseBlocks.isBase(true, true));
        assertFalse(BeaconBaseBlocks.isBase(true, false), "普通矿物块不构成结构格");
        assertFalse(BeaconBaseBlocks.isBase(false, true), "活化过的非底座材质仍不算");
        assertFalse(BeaconBaseBlocks.isBase(false, false));
    }

    @Test
    @DisplayName("空栈 / 非方块物品 ⇒ 不是底座")
    void isBaseBlock_rejectsEmptyAndNonBlock() {
        assertFalse(BeaconBaseBlocks.isBaseBlock(ItemStack.EMPTY));
        assertFalse(BeaconBaseBlocks.isBaseBlock(new ItemStack(Items.STICK)));
        assertEquals(0L, BeaconBaseBlocks.columnHeight(ItemStack.EMPTY));
    }

    @Test
    @DisplayName("未活化的矿物块 ⇒ 不是底座（这一半不依赖 tag 加载）")
    void isBaseBlock_rejectsInactiveMineralBlock() {
        assertFalse(BeaconBaseBlocks.isBaseBlock(new ItemStack(Items.IRON_BLOCK)));
        assertEquals(0L, BeaconBaseBlocks.columnHeight(new ItemStack(Items.IRON_BLOCK)));
    }
}
