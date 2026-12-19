package com.qiqi.li.living.domain.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * 辅助挖掘的<b>速度分层</b>（2026-10-27 用户定）：物品栏顶层相加 + 背包里只取最高。
 *
 * <p>这一层是 2026-10-27 真机翻车（「方块破坏又恢复」，日志：客户端 bonus=16 / 服务端 bonus=8）
 * 的直接所在，此前没有任何回归钉住。判据是 {@link CarriedLivingItems.Carried#inContainer()}
 * —— <b>显式字段</b>，不能从槽位推断（见 {@code CarriedLivingItemsTest}）。</p>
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
    @DisplayName("顶层相加 + 背包只取最高：3 + 4（顶层）+ 9（背包最高，5 不加）= 16")
    void topLevelSums_containerTakesBestOnly() {
        ItemStack s3 = new ItemStack(Items.IRON_PICKAXE); s3.setDamageValue(3);
        ItemStack s4 = new ItemStack(Items.IRON_SHOVEL);  s4.setDamageValue(4);
        ItemStack s9 = new ItemStack(Items.DIAMOND_AXE);  s9.setDamageValue(9);
        ItemStack s5 = new ItemStack(Items.DIAMOND_SHOVEL); s5.setDamageValue(5);

        float bonus = LivingToolAssist.assistBonus(
            List.of(top(s3, 0), top(s4, 1), inner(s9, 2), inner(s5, 5)),
            LivingToolAssistTest::speedOf);

        assertEquals(16.0F, bonus, 0.0001F,
            "背包若也相加就成了「塞满铲子 = 倍速挂件」—— 只取最高那把");
    }

    @Test
    @DisplayName("空列表 ⇒ 0（不加白速度）")
    void emptyIsZero() {
        assertEquals(0.0F, LivingToolAssist.assistBonus(List.of(), LivingToolAssistTest::speedOf));
    }

    @Test
    @DisplayName("只有背包条目 ⇒ 取最高（客户端 S2C 补的条目也走这条分层）")
    void containerOnly_takesBest() {
        ItemStack s2 = new ItemStack(Items.IRON_AXE);    s2.setDamageValue(2);
        ItemStack s7 = new ItemStack(Items.NETHERITE_AXE); s7.setDamageValue(7);

        float bonus = LivingToolAssist.assistBonus(
            List.of(inner(s2, 0), inner(s7, 1)), LivingToolAssistTest::speedOf);

        assertEquals(7.0F, bonus, 0.0001F);
    }

    @Test
    @DisplayName("末影箱直存条目与顶层同权相加；箱内活背包（fromContainer=true）仍只取最高")
    void enderChestDirect_sums_enderChestContainerTakesBest() {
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

        assertEquals(17.0F, bonus, 0.0001F,
            "末影箱直存 6 相加（同物品栏顶层）+ 顶层 3 + 箱内背包最高 8 = 17（2 不加）");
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
