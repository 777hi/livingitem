package com.qiqi.li.living.domain.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * 辅助挖掘的<b>速度合并</b>：随身携带的每把活工具逐把相加、不设上限（2026-12-20 取消 2026-10-27
 * 的「物品栏顶层相加 + 背包只取最高」限速）。
 *
 * <p>旧限速曾导致 2026-10-27 真机翻车（「方块破坏又恢复」，日志：客户端 bonus=16 / 服务端 bonus=8）——
 * 根因是用 {@code innerSlot >= 0} 猜分层。现口径一视同仁相加，但仍保留
 * {@link CarriedLivingItems.Carried#inContainer()} 作写回位置语义（见 {@code CarriedLivingItemsTest}）。</p>
 */
class LivingToolAssistTest {

    /** 用耐久值当速度标记（测试只关心分层数学，不关心速度怎么算）。 */
    private static float speedOf(ItemStack stack) {
        return stack.getDamageValue();
    }

    private static CarriedLivingItems.Carried top(ItemStack stack, int slot) {
        return new CarriedLivingItems.Carried(stack, slot, -1, false);
    }

    private static CarriedLivingItems.Carried inner(ItemStack stack, int innerSlot) {
        return new CarriedLivingItems.Carried(stack, 10, innerSlot, true);
    }

    @Test
    @DisplayName("全部相加（2026-12-20）：顶层 3 + 4 + 背包 9 + 5 = 21")
    void topLevelAndContainer_allSum() {
        ItemStack s3 = new ItemStack(Items.IRON_PICKAXE); s3.setDamageValue(3);
        ItemStack s4 = new ItemStack(Items.IRON_SHOVEL);  s4.setDamageValue(4);
        ItemStack s9 = new ItemStack(Items.DIAMOND_AXE);  s9.setDamageValue(9);
        ItemStack s5 = new ItemStack(Items.DIAMOND_SHOVEL); s5.setDamageValue(5);

        float bonus = LivingToolAssist.assistBonus(
            List.of(top(s3, 0), top(s4, 1), inner(s9, 2), inner(s5, 5)),
            LivingToolAssistTest::speedOf);

        assertEquals(21.0F, bonus, 0.0001F,
            "物品栏顶层与背包内容一视同仁逐把相加（取消「背包只取最高」）");
    }

    @Test
    @DisplayName("空列表 ⇒ 0（不加白速度）")
    void emptyIsZero() {
        assertEquals(0.0F, LivingToolAssist.assistBonus(List.of(), LivingToolAssistTest::speedOf));
    }

    @Test
    @DisplayName("只有背包条目 ⇒ 也逐把相加（客户端 S2C 补的条目同口径）")
    void containerOnly_alsoSums() {
        ItemStack s2 = new ItemStack(Items.IRON_AXE);    s2.setDamageValue(2);
        ItemStack s7 = new ItemStack(Items.NETHERITE_AXE); s7.setDamageValue(7);

        float bonus = LivingToolAssist.assistBonus(
            List.of(inner(s2, 0), inner(s7, 1)), LivingToolAssistTest::speedOf);

        assertEquals(9.0F, bonus, 0.0001F);
    }

    @Test
    @DisplayName("末影箱直存与箱内活背包 2026-12-20 起也一视同仁相加：3 + 6 + 8 + 2 = 19")
    void enderChestEntries_alsoSum() {
        ItemStack top3 = new ItemStack(Items.IRON_PICKAXE); top3.setDamageValue(3);
        ItemStack enderDirect6 = new ItemStack(Items.IRON_SHOVEL); enderDirect6.setDamageValue(6);
        ItemStack enderPack8 = new ItemStack(Items.DIAMOND_AXE); enderPack8.setDamageValue(8);
        ItemStack enderPack2 = new ItemStack(Items.DIAMOND_SHOVEL); enderPack2.setDamageValue(2);

        float bonus = LivingToolAssist.assistBonus(List.of(
            top(top3, 0),
            new CarriedLivingItems.Carried(enderDirect6, 4, -1, false, true),
            new CarriedLivingItems.Carried(enderPack8, -1, -1, true),
            new CarriedLivingItems.Carried(enderPack2, -1, -1, true)),
            LivingToolAssistTest::speedOf);

        assertEquals(19.0F, bonus, 0.0001F,
            "顶层 3 + 末影箱直存 6 + 箱内活背包 8 + 2 = 19（全相加）");
    }

    /** 两端唯一速度公式（2026-12-19）：只吃工具自身数据 —— 基础速度 + 效率等级²。 */
    @Test
    @DisplayName("assistDigSpeed：基础速度 > 1 才叠加效率；≤ 1 不叠加")
    void assistDigSpeed_addsEfficiencyOnlyAboveOne() {
        assertEquals(17.0F, LivingToolAssist.assistDigSpeed(8.0F, 9.0F), 0.0001F,
            "钻石镐 8 + 效率 III(9) = 17（两端必须同一个数）");
        assertEquals(1.0F, LivingToolAssist.assistDigSpeed(1.0F, 25.0F), 0.0001F,
            "基础速度 ≤ 1 时原版不叠效率（不能凭效率凭空变成快速工具）");
    }

    @Test
    @DisplayName("assistDigSpeed 取工具自身基础速度，不额外乘任何全局乘区")
    void assistDigSpeed_usesRawToolSpeed() {
        ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
        var stone = Blocks.STONE.defaultBlockState();

        assertEquals(pick.getDestroySpeed(stone), LivingToolAssist.assistDigSpeed(pick, stone),
            0.0001F, "未附魔时 = 工具原始速度（单测未加载方块标签，不硬编码 8.0）");
    }

    @Test
    @DisplayName("效率加成 = 等级²（Lv3 ⇒ +9），与原版 MINING_EFFICIENCY 同口径")
    void efficiencyBonus_isLevelSquared() {
        assertEquals(0.0F, LivingToolAssist.efficiencyBonus(0), 0.0001F);
        assertEquals(1.0F, LivingToolAssist.efficiencyBonus(1), 0.0001F);
        assertEquals(25.0F, LivingToolAssist.efficiencyBonus(5), 0.0001F);
    }
}
