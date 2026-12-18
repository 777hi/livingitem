package com.qiqi.li.client.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.stalk.StalkComponents;

/**
 * 活甘蔗活标记装饰器守卫回归：仅活且非结构态叠白记，结构态走专属预览皮肤。
 *
 * <p>装饰器按 {@code Items.SUGAR_CANE} 注册，画面本身交游戏实测（客户端渲染无法单测）。</p>
 */
class LivingSugarCaneMarkDecoratorTest {

    private static ItemStack livingCane(boolean structured) {
        ItemStack stack = new ItemStack(Items.SUGAR_CANE, 1);
        LivingItemManager.setLiving(stack, true);
        StalkComponents.setStructured(stack, structured);
        return stack;
    }

    @Test
    @DisplayName("普通（非活）甘蔗 → 不画")
    void plainCane_noMark() {
        assertFalse(LivingSugarCaneMarkDecorator.shouldRenderMark(new ItemStack(Items.SUGAR_CANE)),
            "未活化甘蔗不叠活标记");
    }

    @Test
    @DisplayName("活甘蔗结构态 → 不画，走专属预览皮肤")
    void livingStructured_noMark() {
        assertFalse(LivingSugarCaneMarkDecorator.shouldRenderMark(livingCane(true)),
            "结构态由预览模型表达，不叠白记");
    }

    @Test
    @DisplayName("活甘蔗非结构态 → 画活标记白记")
    void livingUnstructured_drawsMark() {
        assertTrue(LivingSugarCaneMarkDecorator.shouldRenderMark(livingCane(false)),
            "单件活甘蔗需叠白记与未活化区分");
    }
}
