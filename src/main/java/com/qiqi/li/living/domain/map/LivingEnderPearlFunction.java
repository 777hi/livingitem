package com.qiqi.li.living.domain.map;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.TickContext;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 活末影珍珠的功能实现。
 *
 * <p>识别活末影珍珠（羊皮纸地图传送的支付物），并集中提供冷却查询（{@link #isOnCooldown}）、
 * 背包查找（{@link #findInInventory} / {@link #countInInventory}）与消耗（{@link #consumeFromInventory}）
 * 等静态工具，让各传送入口复用同一套代价与冷却规则。</p>
 */
public class LivingEnderPearlFunction implements LivingItemFunction {

    // 不依赖容器网格：布局未知时照常运行。
    @Override public boolean requiresLayout() { return false; }

    public static final String ID = "living_ender_pearl";

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.is(Items.ENDER_PEARL) && LivingItemManager.isLivingItem(stack);
    }

    @Override
    public String getFunctionId() { return ID; }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext container, TickContext tick, Level level) {
    }

    @Override
    public void addToTooltip(Item.TooltipContext context,
                             Consumer<net.minecraft.network.chat.Component> tooltipAdder,
                             TooltipFlag flag,
                             ItemStack stack) {
    }

    @Override
    public Set<DataComponentType<?>> getIgnoredComponentTypes() {
        return Set.of();
    }

    public static boolean isLivingEnderPearl(ItemStack stack) {
        return stack.is(Items.ENDER_PEARL) && LivingItemManager.isLivingItem(stack);
    }

    public static boolean isOnCooldown(ServerPlayer player) {
        return player.getCooldowns().isOnCooldown(Items.ENDER_PEARL);
    }

    public static void setCooldown(ServerPlayer player, int cooldown) {
        player.getCooldowns().addCooldown(Items.ENDER_PEARL, cooldown);
    }

    @Nullable
    public static ItemStack findInInventory(ServerPlayer player) {
        if (isOnCooldown(player)) return null;
        for (ItemStack stack : player.getInventory().items) {
            if (isLivingEnderPearl(stack)) return stack;
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (isLivingEnderPearl(stack)) return stack;
        }
        return null;
    }

    public static int countInInventory(ServerPlayer player) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (isLivingEnderPearl(stack)) total += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (isLivingEnderPearl(stack)) total += stack.getCount();
        }
        return total;
    }

    /**
     * 从背包（主背包 + 副手）中消耗指定数量的活末影珍珠。
     *
     * @return 实际消耗的数量。背包不足时小于 {@code amount}，调用方需据此判断扣费是否完整
     */
    public static int consumeFromInventory(ServerPlayer player, int amount) {
        int remaining = amount;
        for (ItemStack stack : player.getInventory().items) {
            if (!isLivingEnderPearl(stack)) continue;
            int take = Math.min(remaining, stack.getCount());
            stack.shrink(take);
            remaining -= take;
            if (remaining <= 0) return amount;
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (!isLivingEnderPearl(stack)) continue;
            int take = Math.min(remaining, stack.getCount());
            stack.shrink(take);
            remaining -= take;
            if (remaining <= 0) return amount;
        }
        return amount - remaining;
    }
}