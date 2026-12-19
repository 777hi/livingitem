package com.qiqi.li.living.domain.sapling;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class SaplingHarvest {
    private SaplingHarvest() {}

    /** @param origin 掉落掷骰原点（已加载坐标，来自容器 {@code lootOrigin()}）；⚠️ 不得传 {@code BlockPos.ZERO} */
    static List<SaplingPlant.Portion> roll(ServerLevel level, Item seed, SaplingSamples.Sample sample, BlockPos origin) {
        return roll(seed, sample, level.random, state -> {
            List<ItemStack> loot = Block.getDrops(state, level, origin, null);
            List<ItemStack> selected = loot.stream().filter(stack -> !stack.isEmpty()).toList();
            if (selected.isEmpty()) selected = List.of(new ItemStack(state.getBlock().asItem()));
            return selected.stream().filter(stack -> !stack.isEmpty() && stack.isItemEnabled(level.enabledFeatures())).toList();
        });
    }

    static List<SaplingPlant.Portion> roll(Item seed, SaplingSamples.Sample sample, RandomSource random,
                                          Function<BlockState, List<ItemStack>> drops) {
        Map<SaplingPlant.Portion, Integer> counts = new LinkedHashMap<>();
        for (var entry : sample.totals().entrySet().stream().sorted(Map.Entry.comparingByKey(
                java.util.Comparator.comparing(BlockState::toString))).toList()) {
            long blocks = entry.getValue() / sample.count();
            long remainder = entry.getValue() % sample.count();
            if (remainder != 0 && random.nextDouble() < (double) remainder / sample.count()) blocks++;
            for (long i = 0; i < blocks; i++) {
                for (ItemStack drop : drops.apply(entry.getKey())) {
                    if (!drop.isEmpty()) counts.merge(new SaplingPlant.Portion(drop, 1), drop.getCount(), Math::addExact);
                }
            }
        }
        if (counts.size() > 1 || counts.values().stream().anyMatch(count -> count > 1)) {
            var retained = counts.keySet().stream().filter(key -> key.prototype().is(seed)).findFirst();
            retained.ifPresent(key -> counts.computeIfPresent(key, (k, count) -> count == 1 ? null : count - 1));
        }
        return counts.entrySet().stream().map(entry -> new SaplingPlant.Portion(entry.getKey().prototype(), entry.getValue())).toList();
    }
}
