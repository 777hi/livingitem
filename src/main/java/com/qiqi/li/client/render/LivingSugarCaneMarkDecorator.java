package com.qiqi.li.client.render;

import com.qiqi.li.LivingItem;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.stalk.StalkComponents;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;

/**
 * 活甘蔗非结构态活标记装饰器：单件活甘蔗未满足布局时，叠 living.png 四角白记与未活化区分。
 *
 * <p>结构态（{@code isStructured}，含满柱顶端）走专属预览模型皮肤，不再叠白记；仙人掌活化后有专属图标，不挂本装饰器。</p>
 */
public class LivingSugarCaneMarkDecorator implements IItemDecorator {

    private static final ResourceLocation LIVING_ICON =
        ResourceLocation.fromNamespaceAndPath(LivingItem.MOD_ID, "textures/item/living.png");

    /** 纯逻辑守卫（包级可见，供单测）：活且非结构态才画白记。 */
    static boolean shouldRenderMark(ItemStack stack) {
        if (!LivingItemManager.isLivingItem(stack)) return false;
        return !StalkComponents.isStructured(stack);
    }

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int xOffset, int yOffset) {
        if (!shouldRenderMark(stack)) return false;
        graphics.blit(LIVING_ICON, xOffset, yOffset, 0, 0, 16, 16, 16, 16);
        return true;
    }
}
