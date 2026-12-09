package com.qiqi.li.client.render;

import java.util.HashSet;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import com.qiqi.li.living.domain.sapling.SaplingPlant;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.IItemDecorator;

import javax.annotation.Nullable;

/**
 * 活树苗基底图标：已种植时先盖一层**方块侧面**平面纹理，再叠原尺寸种植物图标。
 *
 * <p>为什么用装饰器覆盖而不是替换模型：替换要先把 wrapper 装到该物品的烘焙模型上，
 * 而「是不是基底」依赖方块标签 —— 标签进世界才有，烘焙早于它。装饰器在**渲染时**跑，
 * 那时标签已绑，所以模组基底也能自动获得平面风格，不需要为每个物品写模型或包装。</p>
 *
 * <p>代价是底层 3D 模型仍会画一遍、再被盖住；只要方块模型的 GUI 变换不溢出 16×16，
 * 观感与真替换一致。取不到侧面纹理时什么都不盖，保持原版 3D 模型 + 种植物图标。</p>
 */
public final class LivingSaplingSeedDecorator implements IItemDecorator {
    /** 基底平面图：略低于种植物，后者盖在上面。 */
    private static final int BASE_Z = 199;
    private static final int SEED_Z = 200;
    private static final int ITEM_MODEL_Z = 150;

    @Override
    public boolean render(GuiGraphics graphics, Font font, ItemStack stack, int xOffset, int yOffset) {
        SaplingPlant plant = LivingSaplingFunction.plant(stack);
        if (plant == null) return false;

        renderBase(graphics, stack, xOffset, yOffset);
        renderSeed(graphics, plant, xOffset, yOffset, SEED_Z);
        return true;
    }

    /** 已种植的基底换成平面侧面纹理（自辨为活，不再叠白框）。 */
    private static void renderBase(GuiGraphics graphics, ItemStack stack, int x, int y) {
        TextureAtlasSprite side = SaplingBaseSprites.of(LivingSaplingFunction.baseBlock(stack));
        if (side == null) return;
        PoseStack pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(x, y, BASE_Z);
            graphics.blit(0, 0, 0, 16, 16, side);
        } finally {
            pose.popPose();
        }
    }

    /** 上槽须由储物槽框架确认；仅生长阶段在可见空槽画苗。 */
    static void renderGrowthSlots(GuiGraphics graphics, AbstractContainerScreen<?> screen) {
        var menu = screen.getMenu();
        // 同帧双基底隔空行抢同一上槽 → 先到先得，防双画（与活耕地生长槽认领同口径）
        Set<Slot> claimed = new HashSet<>();
        for (Slot base : menu.slots) {
            if (!base.isActive()) continue;
            SaplingPlant plant = LivingSaplingFunction.plant(base.getItem());
            if (plant == null) continue;
            if (plant.phase() != SaplingPlant.Phase.PLANTED && plant.phase() != SaplingPlant.Phase.SEEDLING) continue;

            Slot output = StorageSlots.upper(menu, base);
            if (output == null || !output.isActive() || !output.getItem().isEmpty()) continue;
            if (!claimed.add(output)) continue;

            BlockState state = seedBlockState(plant);
            if (state != null) {
                LivingIconRenderHelper.renderBlockIcon(graphics, state,
                    screen.getGuiLeft() + output.x, screen.getGuiTop() + output.y);
            } else {
                renderSeed(graphics, plant, screen.getGuiLeft() + output.x, screen.getGuiTop() + output.y, 0);
            }
        }
    }

    /** 种子物品 → 小苗方块默认态；无对应方块返回 null，调用方回退物品图标。 */
    @Nullable
    static BlockState seedBlockState(SaplingPlant plant) {
        Item seed = plant.seed();
        if (seed == Items.BAMBOO) return Blocks.BAMBOO_SAPLING.defaultBlockState();
        return seed instanceof BlockItem bi ? bi.getBlock().defaultBlockState() : null;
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
