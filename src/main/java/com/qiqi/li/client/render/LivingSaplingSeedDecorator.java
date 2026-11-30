package com.qiqi.li.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import com.qiqi.li.living.domain.sapling.SaplingPlant;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;

/** 活树苗的原尺寸种植物图标：基底走物品装饰器，上槽走容器前景。 */
public final class LivingSaplingSeedDecorator implements IItemDecorator {
    private static final int SEED_Z = 200;
    private static final int ITEM_MODEL_Z = 150;

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int xOffset, int yOffset) {
        SaplingPlant plant = LivingSaplingFunction.plant(stack);
        if (plant == null) return false;

        renderSeed(graphics, plant, xOffset, yOffset, SEED_Z);
        return true;
    }

    /** 上槽须由储物槽框架确认；仅生长阶段在可见空槽画苗。 */
    static void renderGrowthSlots(GuiGraphics graphics, AbstractContainerScreen<?> screen) {
        var menu = screen.getMenu();
        for (Slot base : menu.slots) {
            if (!base.isActive()) continue;
            SaplingPlant plant = LivingSaplingFunction.plant(base.getItem());
            if (plant == null || plant.reserved()) continue;
            if (plant.phase() != SaplingPlant.Phase.PLANTED && plant.phase() != SaplingPlant.Phase.SEEDLING) continue;

            Slot output = StorageSlots.upper(menu, base);
            if (output == null || !output.isActive() || !output.getItem().isEmpty()) continue;
            renderSeed(graphics, plant, screen.getGuiLeft() + output.x, screen.getGuiTop() + output.y, 0);
        }
    }

    private static void renderSeed(GuiGraphics graphics, SaplingPlant plant, int x, int y, int relativeZ) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        try {
            // 保持所在绘制层的 Z 约定；完整原版物品图也包含杜鹃的立体模型。
            pose.translate(0, 0, relativeZ - ITEM_MODEL_Z);
            graphics.renderFakeItem(new ItemStack(plant.seed()), x, y);
        } finally {
            pose.popPose();
        }
    }
}
