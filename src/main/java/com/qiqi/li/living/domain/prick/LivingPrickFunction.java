package com.qiqi.li.living.domain.prick;

import java.util.List;
import java.util.function.Consumer;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.Grid;
import com.qiqi.li.living.container.TickContext;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 仙人掌尖刺领域 —— 活仙人掌上下左右四邻的非活物品整槽清空，见
 * {@code docs/tech/living-stalk-crop-tech.md}。
 *
 * <p>只清邻格、不生成、不搬运；活物品与空槽跳过。</p>
 */
public class LivingPrickFunction implements LivingItemFunction {

    @Override
    public boolean canApply(ItemStack stack) {
        if (!LivingItemManager.isLivingItem(stack)) return false;
        return stack.is(Items.CACTUS);
    }

    @Override
    public String getFunctionId() {
        return "living_prick";
    }

    @Override
    public void addToTooltip(Item.TooltipContext context,
                             Consumer<Component> tooltipAdder,
                             TooltipFlag flag,
                             ItemStack stack) {
        // 破坏性常驻效果，与生长状态无关：活化即每拍清邻格，tooltip 常显警告。
        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.prick.warning"));
    }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext ctx, TickContext tick, Level level) {
        Grid grid = Grid.of(ctx.getSize(), ctx.getWidth());
        int[] neighbors = new int[4];
        for (SlotEntry entry : entries) {
            int count = grid.fillNeighbors(neighbors, entry.slotIndex());
            for (int i = 0; i < count; i++) {
                int neighbor = neighbors[i];
                ItemStack stack = ctx.getItem(neighbor);
                if (stack.isEmpty() || LivingItemManager.isLivingItem(stack)) continue;
                ctx.setItem(neighbor, ItemStack.EMPTY);
            }
        }
    }
}
