package com.qiqi.li.living.domain.hopper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.transfer.internal.ItemFilterComponent;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.transfer.FilterData;

/**
 * 活漏斗过滤构建器 —— 从容器上下文中构建所有活漏斗的过滤数据。
 *
 * <p>名单按「条目的有向可达」传播：活漏斗的 source 槽放普通货物注册一条黑名单、
 * target 槽放普通货物注册一条白名单（级别取注册漏斗的堆叠数）；每条名单从注册漏斗出发，
 * 沿 source/target 指向的活漏斗逐跳传递，到达的漏斗收下后继续沿自己的指向端传递。
 * 每条名单带自己的已访问集合（注册漏斗也算已访问），不回流、不绕环，注册漏斗不持有自己发出的名单。</p>
 */
public final class HopperFilterBuilder {

    private HopperFilterBuilder() {}

    public static FilterData[] buildAll(ContainerContext ctx, int containerSize,
                                         int[] sourceOf, int[] targetOf) {
        FilterData[] filterOf = new FilterData[containerSize];
        Arrays.fill(filterOf, FilterData.EMPTY);

        boolean[] isHopper = new boolean[containerSize];
        for (int slot = 0; slot < containerSize; slot++) {
            isHopper[slot] = LivingHopperFunction.isLivingHopper(ctx.getItem(slot));
        }

        Accumulator[] accumulators = new Accumulator[containerSize];
        for (int origin = 0; origin < containerSize; origin++) {
            if (!isHopper[origin]) continue;

            int sourceSlot = sourceOf[origin];
            int targetSlot = targetOf[origin];
            boolean hasBlackSeed = isCargo(ctx, sourceSlot, containerSize, isHopper);
            boolean hasWhiteSeed = isCargo(ctx, targetSlot, containerSize, isHopper);
            if (!hasBlackSeed && !hasWhiteSeed) continue;

            List<Integer> reachable = reachableFrom(origin, containerSize, isHopper, sourceOf, targetOf);
            if (reachable.isEmpty()) continue;

            // ⚠️ 级别取注册条目的漏斗（origin）的堆叠数，沿途转发不改变条目级别
            int mode = ItemFilterComponent.normalizeMode(ctx.getItem(origin).getCount());
            if (hasBlackSeed) {
                ItemStack seed = ctx.getItem(sourceSlot);
                for (int dest : reachable) {
                    accumulator(accumulators, dest).add(mode, seed, true, sourceSlot);
                }
            }
            if (hasWhiteSeed) {
                ItemStack seed = ctx.getItem(targetSlot);
                for (int dest : reachable) {
                    accumulator(accumulators, dest).add(mode, seed, false, targetSlot);
                }
            }
        }

        for (int slot = 0; slot < containerSize; slot++) {
            if (accumulators[slot] != null) {
                filterOf[slot] = accumulators[slot].toFilterData();
            }
        }

        return filterOf;
    }

    /**
     * 注册漏斗沿 source/target 指向边能到达的活漏斗（有向 BFS，不含注册漏斗自身）。
     *
     * <p>已访问集合让每条名单在环与互相指向上自然止步——不需要额外的环检测分支。</p>
     */
    private static List<Integer> reachableFrom(int origin, int containerSize,
                                                boolean[] isHopper, int[] sourceOf, int[] targetOf) {
        boolean[] visited = new boolean[containerSize];
        visited[origin] = true;
        List<Integer> reached = new ArrayList<>();
        Deque<Integer> queue = new ArrayDeque<>();
        queue.add(origin);

        while (!queue.isEmpty()) {
            int slot = queue.poll();
            for (int end = 0; end < 2; end++) {
                int next = end == 0 ? sourceOf[slot] : targetOf[slot];
                if (next < 0 || next >= containerSize) continue;
                if (!isHopper[next] || visited[next]) continue;
                visited[next] = true;
                reached.add(next);
                queue.add(next);
            }
        }
        return reached;
    }

    /** 该槽位是否放有可作名单条目的普通货物（活物品不作名单货物）。 */
    private static boolean isCargo(ContainerContext ctx, int slot, int containerSize, boolean[] isHopper) {
        if (slot < 0 || slot >= containerSize || isHopper[slot]) return false;
        ItemStack stack = ctx.getItem(slot);
        if (stack.isEmpty()) return false;
        return !LivingItemManager.isLivingItem(stack);
    }

    private static Accumulator accumulator(Accumulator[] accumulators, int slot) {
        Accumulator acc = accumulators[slot];
        if (acc == null) {
            acc = new Accumulator();
            accumulators[slot] = acc;
        }
        return acc;
    }

    /** 单个漏斗槽位的名单累积器（构建期可变，产出 FilterData 后不可变）。 */
    private static final class Accumulator {

        private final List<String> blacklist = new ArrayList<>();
        private final List<String> whitelist = new ArrayList<>();
        private final List<Integer> blacklistSlots = new ArrayList<>();
        private final List<Integer> whitelistSlots = new ArrayList<>();
        private final List<String> blComposites = new ArrayList<>();
        private final List<String> wlComposites = new ArrayList<>();
        private final List<String> blTags = new ArrayList<>();
        private final List<String> wlTags = new ArrayList<>();
        private final List<Integer> blTagSlots = new ArrayList<>();
        private final List<Integer> wlTagSlots = new ArrayList<>();

        void add(int mode, ItemStack stack, boolean isBlacklist, int refSlot) {
            List<String> ids = isBlacklist ? blacklist : whitelist;
            List<Integer> idSlots = isBlacklist ? blacklistSlots : whitelistSlots;
            List<String> composites = isBlacklist ? blComposites : wlComposites;
            List<String> tags = isBlacklist ? blTags : wlTags;
            List<Integer> tagSlots = isBlacklist ? blTagSlots : wlTagSlots;

            switch (mode) {
                case ItemFilterComponent.MODE_COMPONENT -> {
                    String composite = ItemFilterComponent.getCompositeKey(stack);
                    if (!composites.contains(composite)) {
                        composites.add(composite);
                    }
                }
                case ItemFilterComponent.MODE_TAG -> {
                    for (String tag : ItemFilterComponent.collectItemTags(stack)) {
                        if (!tags.contains(tag)) {
                            tags.add(tag);
                            tagSlots.add(refSlot);
                        }
                    }
                }
                default -> {
                    String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                    if (!ids.contains(itemId)) {
                        ids.add(itemId);
                        idSlots.add(refSlot);
                    }
                }
            }
        }

        FilterData toFilterData() {
            if (blacklist.isEmpty() && whitelist.isEmpty() && blComposites.isEmpty()
                && wlComposites.isEmpty() && blTags.isEmpty() && wlTags.isEmpty()) {
                return FilterData.EMPTY;
            }
            return new FilterData(blacklist, whitelist, blacklistSlots, whitelistSlots,
                blComposites, wlComposites, blTags, wlTags, blTagSlots, wlTagSlots);
        }
    }
}