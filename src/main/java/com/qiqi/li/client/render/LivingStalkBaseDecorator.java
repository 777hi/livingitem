package com.qiqi.li.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.stalk.StalkComponents;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;

/**
 * 活植株结构基底图标：被可生长柱身承接时，先盖一层方块侧面平面纹理。
 *
 * <p>与树苗基底装饰器同一路线：装饰器在渲染时跑、方块标签已绑，基底判定不依赖烘焙期模型；
 * 平面纹理复用 {@link SaplingBaseSprites} 从方块模型取非 tint 侧面。取不到纹理时不盖，
 * 保持原版 3D 模型。</p>
 */
public final class LivingStalkBaseDecorator implements IItemDecorator {
    /** 基底平面图层级，与树苗基底同档。 */
    private static final int BASE_Z = 199;

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int xOffset, int yOffset) {
        if (!LivingItemManager.isLivingItem(stack)) return false;
        if (!StalkComponents.isBase(stack)) return false;
        if (!(stack.getItem() instanceof BlockItem blockItem)) return false;

        TextureAtlasSprite side = SaplingBaseSprites.of(blockItem.getBlock());
        if (side == null) return false;

        PoseStack pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(xOffset, yOffset, BASE_Z);
            graphics.blit(0, 0, 0, 16, 16, side);
        } finally {
            pose.popPose();
        }
        return true;
    }
}
