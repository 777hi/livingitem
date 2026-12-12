package com.qiqi.li.living.domain.prick;

import java.util.List;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.TickContext;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * 仙人掌尖刺领域 —— 活仙人掌上下左右四邻的非活物品整槽清空，设计稿见
 * {@code docs/buffer/活植株设计稿.md} §0.7。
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
    public void tick(List<SlotEntry> entries, ContainerContext ctx, TickContext tick, Level level) {
        int size = ctx.getSize();
        int width = ctx.getWidth();
        int[] neighbors = new int[4];
        for (SlotEntry entry : entries) {
            int count = ContainerContext.fillNeighbors(neighbors, entry.slotIndex(), size, width);
            for (int i = 0; i < count; i++) {
                int neighbor = neighbors[i];
                ItemStack stack = ctx.getItem(neighbor);
                if (stack.isEmpty() || LivingItemManager.isLivingItem(stack)) continue;
                ctx.setItem(neighbor, ItemStack.EMPTY);
            }
        }
    }
}
