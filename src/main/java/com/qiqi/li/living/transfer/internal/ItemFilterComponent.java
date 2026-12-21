package com.qiqi.li.living.transfer.internal;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.qiqi.li.living.transfer.FilterData;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 活漏斗过滤规则引擎。
 *
 * <p>集中实现黑名单 / 白名单的「按优先级匹配」（NBT 复合 &gt; ID &gt; Tag），并提供 {@link #allows} 判定、
 * 模式归一化（随堆叠数在 ID / NBT / Tag 间切换）与悬浮提示渲染。</p>
 */
public final class ItemFilterComponent {

    public static final String ID = "item_filter";

    public static final int MODE_ID = 1;
    public static final int MODE_COMPONENT = 2;
    public static final int MODE_TAG = 3;

    private static final int PRIORITY_NBT = 3;
    private static final int PRIORITY_ID = 2;
    private static final int PRIORITY_TAG = 1;

    private ItemFilterComponent() {}

    public static int normalizeMode(int stackCount) {
        if (stackCount == 2) return MODE_COMPONENT;
        if (stackCount == 3) return MODE_TAG;
        return MODE_ID;
    }

    public static String getCompositeKey(ItemStack stack) {
        return getCompositeKey(getItemId(stack), stack);
    }

    private static String getCompositeKey(String itemId, ItemStack stack) {
        return itemId + "@" + stack.getComponents().hashCode();
    }

    public static Set<String> collectItemTags(ItemStack stack) {
        Set<String> tags = new HashSet<>();
        Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(stack.getItem());
        holder.tags().forEach(tagKey -> tags.add(tagKey.location().toString()));
        return tags;
    }

    public static boolean allows(FilterData filterData, ItemStack item) {
        if (filterData == null || item.isEmpty()) return true;
        FilterData.Compiled fs = filterData.compiled();
        if (!fs.hasAnyRules()) return true;

        String itemId = getItemId(item);
        String composite = fs.hasComposites() ? getCompositeKey(itemId, item) : null;
        int wlPriority = calcMatchPriority(fs, true, itemId, composite, item);
        int blPriority = calcMatchPriority(fs, false, itemId, composite, item);

        if (wlPriority > 0 && blPriority > 0) {
            return wlPriority > blPriority;
        }
        if (wlPriority > 0) return true;
        if (blPriority > 0) return false;

        return !fs.hasWhitelistRules();
    }

    public static boolean allowsItemType(FilterData filterData, String itemId) {
        if (filterData == null) return true;
        FilterData.Compiled fs = filterData.compiled();
        if (!fs.hasAnyRules()) return true;
        return allowsItemTypeByPriority(fs, itemId);
    }

    public static boolean hasFilterRules(FilterData filterData) {
        return filterData != null && filterData.hasAnyRules();
    }

    public static void appendFilterTooltip(FilterData filterData,
                                            Consumer<Component> tooltipAdder) {
        if (filterData == null) return;
        FilterData.Compiled fs = filterData.compiled();
        if (!fs.hasAnyRules()) return;

        Map<String, Integer> idSlots = listToSlotMap(filterData.blacklist(), filterData.blacklistSlots());
        idSlots.putAll(listToSlotMap(filterData.whitelist(), filterData.whitelistSlots()));
        Map<String, Integer> tagSlots = listToSlotMap(filterData.blTags(), filterData.blTagSlots());
        tagSlots.putAll(listToSlotMap(filterData.wlTags(), filterData.wlTagSlots()));

        boolean hasWhitelist = fs.hasWhitelistRules();
        boolean hasBlacklist = !fs.blacklist().isEmpty() || !fs.blComposites().isEmpty() || !fs.blTags().isEmpty();

        if (hasWhitelist) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.filter.whitelist"));
            appendFilterEntries(tooltipAdder, fs.whitelist(), fs.wlComposites(), fs.wlTags(),
                idSlots, tagSlots, fs, true);
        }

        if (hasBlacklist) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.filter.blacklist"));
            appendFilterEntries(tooltipAdder, fs.blacklist(), fs.blComposites(), fs.blTags(),
                idSlots, tagSlots, fs, false);
        }
    }

    // ==================== 内部实现 ====================

    private static int calcMatchPriority(FilterData.Compiled fs, boolean whitelistSide,
            String itemId, String composite, ItemStack item) {
        if (composite != null && fs.composites(whitelistSide).contains(composite)) return PRIORITY_NBT;

        boolean hasNbtForId = fs.hasNbtEntriesForId(whitelistSide, itemId);
        if (!hasNbtForId && fs.ids(whitelistSide).contains(itemId)) return PRIORITY_ID;

        if (fs.matchesAnyTag(whitelistSide, item)) return PRIORITY_TAG;

        return 0;
    }

    private static boolean allowsItemTypeByPriority(FilterData.Compiled fs, String itemId) {
        boolean wlHasNbtForId = fs.hasNbtEntriesForId(true, itemId);
        boolean blHasNbtForId = fs.hasNbtEntriesForId(false, itemId);

        int wlPriority = 0;
        if (!wlHasNbtForId && fs.whitelist().contains(itemId)) wlPriority = PRIORITY_ID;
        if (wlPriority == 0 && fs.matchesAnyTagForItemId(true, itemId)) wlPriority = PRIORITY_TAG;

        int blPriority = 0;
        if (!blHasNbtForId && fs.blacklist().contains(itemId)) blPriority = PRIORITY_ID;
        if (blPriority == 0 && fs.matchesAnyTagForItemId(false, itemId)) blPriority = PRIORITY_TAG;

        if (wlPriority > 0 && blPriority > 0) return wlPriority > blPriority;
        if (wlPriority > 0) return true;
        if (blPriority > 0) return false;

        return !fs.hasWhitelistRules();
    }

    private static String getItemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static void appendFilterEntries(Consumer<Component> tooltipAdder,
            Set<String> idSet, Set<String> compositeSet, Set<String> tagSet,
            Map<String, Integer> idSlots, Map<String, Integer> tagSlots,
            FilterData.Compiled fs, boolean whitelistSide) {
        for (String composite : compositeSet) {
            int at = composite.indexOf('@');
            String itemId = at > 0 ? composite.substring(0, at) : composite;
            MutableComponent line = Component.literal("  - ").append(getItemDisplayName(itemId));
            Integer slot = idSlots.get(itemId);
            if (slot != null && slot >= 0) {
                line.append(Component.literal(" (\u00a77\u69fd" + (slot + 1) + "\u00a7r)"));
            }
            line.append(Component.literal(" \u00a7b[NBT]\u00a7r"));
            tooltipAdder.accept(line.withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        for (String itemId : idSet) {
            if (fs.hasNbtEntriesForId(whitelistSide, itemId)) continue;
            Integer slot = idSlots.get(itemId);
            MutableComponent line = Component.literal("  - ").append(getItemDisplayName(itemId));
            if (slot != null && slot >= 0) {
                line.append(Component.literal(" (\u00a77\u69fd" + (slot + 1) + "\u00a7r)"));
            }
            line.append(Component.literal(" \u00a7f[ID]\u00a7r"));
            tooltipAdder.accept(line.withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        for (String tag : tagSet) {
            MutableComponent line = Component.literal("  - \u00a7d#\u00a7r" + tag);
            Integer slot = tagSlots.get(tag);
            if (slot != null && slot >= 0) {
                line.append(Component.literal(" (\u00a77\u69fd" + (slot + 1) + "\u00a7r)"));
            }
            line.append(Component.literal(" \u00a7d[Tag]\u00a7r"));
            tooltipAdder.accept(line.withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    private static Component getItemDisplayName(String itemId) {
        try {
            ResourceLocation rl = ResourceLocation.parse(itemId);
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item != null) {
                return new ItemStack(item).getDisplayName();
            }
        } catch (Exception ignored) {
        }
        return Component.literal(itemId);
    }

    private static Map<String, Integer> listToSlotMap(List<String> items, List<Integer> slots) {
        Map<String, Integer> map = new HashMap<>();
        int size = Math.min(items.size(), slots.size());
        for (int i = 0; i < size; i++) {
            int slot = slots.get(i);
            if (slot >= 0) map.put(items.get(i), slot);
        }
        return map;
    }
}