package com.qiqi.li.client.render;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import com.qiqi.li.living.domain.sapling.SaplingPlant;

/**
 * 活树苗上槽预览的种子 → 方块解析回归。
 *
 * <p>渲染画面交游戏实测（客户端渲染无法单测）；这里只钉住
 * {@link LivingSaplingSeedDecorator#seedBlockState} 的纯逻辑：种子解析成小苗方块默认态，
 * 无对应方块时返回 null 由调用方回退物品图标。</p>
 */
class LivingSaplingSeedDecoratorTest {

    private static SaplingPlant plantOf(Item seed) {
        return new SaplingPlant(seed, Optional.empty(), SaplingPlant.Phase.PLANTED, List.of(), false);
    }

    @Test
    @DisplayName("方块物品种子 → 解析为对应树苗方块默认态")
    void blockItemSeed_resolvesSaplingBlock() {
        SaplingPlant plant = plantOf(Items.SPRUCE_SAPLING);
        BlockState state = LivingSaplingSeedDecorator.seedBlockState(plant);
        assertNotNull(state, "树苗方块应可解析");
        assertSame(Blocks.SPRUCE_SAPLING, state.getBlock());
    }

    @Test
    @DisplayName("竹子种子 → 预览竹笋方块默认态")
    void bambooSeed_resolvesBambooSaplingBlock() {
        assertSame(Blocks.BAMBOO_SAPLING.defaultBlockState(),
            LivingSaplingSeedDecorator.seedBlockState(plantOf(Items.BAMBOO)));
    }

    @Test
    @DisplayName("非方块物品种子 → 返回 null，回退物品图标")
    void nonBlockItemSeed_returnsNull() {
        SaplingPlant plain = plantOf(Items.WHEAT);
        assertNull(LivingSaplingSeedDecorator.seedBlockState(plain),
            "非方块物品没有方块模型可画，交给物品图标兜底");
    }
}
