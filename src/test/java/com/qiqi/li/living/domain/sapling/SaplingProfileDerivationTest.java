package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 生成分支现在**从方块自身读**（{@link GrowerAccess}），不再有一张手抄表。
 *
 * <p>这条测试钉住的是「读出来的确实是原版那棵树」：挑几个结构上有代表性的种子，
 * 逐字段比对推导结果。覆盖的四类结构分别是 —— 带花变体的主/副分支（橡木）、
 * 巨树共用概率（云杉）、只有巨树没有普通（深色橡木）、只有一条分支（菌/蘑菇/杜鹃）。</p>
 *
 * <p>它同时是 {@link GrowerAccess} 反射兜底路径的验证：JUnit 里 mixin 不加载，
 * 走的是反射分支，与生产环境的 accessor 读的是同一批字段。</p>
 */
class SaplingProfileDerivationTest {

    @Test
    @DisplayName("橡木：主/副分支与花变体按 TreeGrower 原样读出")
    void oakKeepsFlowerVariantsAndSecondary() {
        SaplingProfiles.Branch ordinary = SaplingProfiles.branch(Items.OAK_SAPLING, false);
        assertNotNull(ordinary);
        assertEquals(TreeFeatures.OAK, ordinary.main().plain());
        assertEquals(TreeFeatures.OAK_BEES_005, ordinary.main().flowers());
        assertEquals(TreeFeatures.FANCY_OAK, ordinary.secondary().plain());
        assertEquals(TreeFeatures.FANCY_OAK_BEES_005, ordinary.secondary().flowers());
        assertEquals(0.1F, ordinary.secondaryChance());
        assertNull(SaplingProfiles.branch(Items.OAK_SAPLING, true), "橡木没有巨树分支");
    }

    @Test
    @DisplayName("云杉：普通分支没有副树，巨树分支共用同一个 secondaryChance")
    void spruceSplitsOrdinaryAndMega() {
        SaplingProfiles.Branch ordinary = SaplingProfiles.branch(Items.SPRUCE_SAPLING, false);
        assertEquals(TreeFeatures.SPRUCE, ordinary.main().plain());
        assertNull(ordinary.secondary());

        SaplingProfiles.Branch mega = SaplingProfiles.branch(Items.SPRUCE_SAPLING, true);
        assertNotNull(mega);
        assertEquals(TreeFeatures.MEGA_SPRUCE, mega.main().plain());
        assertEquals(TreeFeatures.MEGA_PINE, mega.secondary().plain());
        assertEquals(0.5F, mega.secondaryChance());
    }

    @Test
    @DisplayName("深色橡木：只有巨树分支，普通模式不成立")
    void darkOakIsMegaOnly() {
        assertNull(SaplingProfiles.branch(Items.DARK_OAK_SAPLING, false));
        assertEquals(TreeFeatures.DARK_OAK, SaplingProfiles.branch(Items.DARK_OAK_SAPLING, true).main().plain());
        assertEquals(java.util.Optional.empty(), SaplingProfiles.mode(Items.DARK_OAK_SAPLING, 6));
        assertEquals(java.util.Optional.of(true), SaplingProfiles.mode(Items.DARK_OAK_SAPLING, 8));
    }

    @Test
    @DisplayName("丛林：模式只看当前堆叠数，4 的倍数走巨树，3/5 都走普通")
    void jungleModeFollowsStackCount() {
        assertEquals(java.util.Optional.of(true), SaplingProfiles.mode(Items.JUNGLE_SAPLING, 4));
        assertEquals(java.util.Optional.of(true), SaplingProfiles.mode(Items.JUNGLE_SAPLING, 8));
        assertEquals(java.util.Optional.of(false), SaplingProfiles.mode(Items.JUNGLE_SAPLING, 3));
        assertEquals(java.util.Optional.of(false), SaplingProfiles.mode(Items.JUNGLE_SAPLING, 1));
        assertEquals(java.util.Optional.of(false), SaplingProfiles.mode(Items.JUNGLE_SAPLING, 5),
            "5 是整叠普通，不会拆成 4 巨 + 1 普通");
    }

    @Test
    @DisplayName("红树苗、杜鹃、蘑菇、菌：各自那一条分支读得对")
    void singleBranchPlants() {
        assertEquals(TreeFeatures.MANGROVE, SaplingProfiles.branch(Items.MANGROVE_PROPAGULE, false).main().plain());
        assertEquals(TreeFeatures.TALL_MANGROVE,
            SaplingProfiles.branch(Items.MANGROVE_PROPAGULE, false).secondary().plain());
        assertEquals(TreeFeatures.AZALEA_TREE, SaplingProfiles.branch(Items.AZALEA, false).main().plain());
        assertEquals(TreeFeatures.AZALEA_TREE, SaplingProfiles.branch(Items.FLOWERING_AZALEA, false).main().plain());
        assertEquals(TreeFeatures.HUGE_RED_MUSHROOM, SaplingProfiles.branch(Items.RED_MUSHROOM, false).main().plain());
        assertEquals(TreeFeatures.HUGE_BROWN_MUSHROOM, SaplingProfiles.branch(Items.BROWN_MUSHROOM, false).main().plain());
        assertEquals(TreeFeatures.CRIMSON_FUNGUS_PLANTED,
            SaplingProfiles.branch(Items.CRIMSON_FUNGUS, false).main().plain());
        assertEquals(TreeFeatures.WARPED_FUNGUS_PLANTED,
            SaplingProfiles.branch(Items.WARPED_FUNGUS, false).main().plain());
    }

    @Test
    @DisplayName("有分支的种子没有预设拒绝理由；普通方块根本不是种子")
    void rejectionOnlyForUnsupportedShapes() {
        assertNull(SaplingProfiles.rejection(Items.OAK_SAPLING));
        assertNull(SaplingProfiles.rejection(Items.CRIMSON_FUNGUS));
        assertNull(SaplingProfiles.rejection(Items.STONE));
    }

    @Test
    @DisplayName("地面整理口径：dirt 系算整理，缠根泥土/泥泞红树根算树体")
    void groundMaterialExcludesRootBlocks() {
        assertTrue(SaplingProfiles.isGroundMaterial(Blocks.DIRT));
        assertTrue(SaplingProfiles.isGroundMaterial(Blocks.CLAY), "黏土不在 #dirt 里，单独列入");
        assertFalse(SaplingProfiles.isGroundMaterial(Blocks.ROOTED_DIRT), "缠根泥土是树体根块");
        assertFalse(SaplingProfiles.isGroundMaterial(Blocks.MUDDY_MANGROVE_ROOTS), "泥泞红树根是树体");
        assertFalse(SaplingProfiles.isGroundMaterial(Blocks.OAK_LOG));
    }

    @Test
    @DisplayName("种子判定改成结构判据：树苗认、方块不认、种子物品不认")
    void seedPredicateIsStructural() {
        assertTrue(SaplingProfiles.isSeed(Items.OAK_SAPLING));
        assertTrue(SaplingProfiles.isSeed(Items.CRIMSON_FUNGUS));
        assertFalse(SaplingProfiles.isSeed(Items.STONE), "普通方块物品不是种子");
        assertFalse(SaplingProfiles.isSeed(Items.WHEAT_SEEDS), "不是方块物品");
        assertFalse(SaplingProfiles.isSeed(Items.DIRT));
    }
}
