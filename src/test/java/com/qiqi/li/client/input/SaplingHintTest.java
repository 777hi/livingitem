package com.qiqi.li.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import com.qiqi.li.living.domain.sapling.SaplingComponents;
import com.qiqi.li.living.domain.sapling.SaplingPlant;
import com.qiqi.li.living.domain.sapling.SaplingRejection;
import com.qiqi.li.living.domain.sapling.SaplingRegistration;
import com.qiqi.li.living.interaction.InteractionEntry;
import com.qiqi.li.living.interaction.InteractionRegistry;

/**
 * 活树苗悬停提示：可种植时给出名称/代价，种不成时给出具体理由。
 *
 * <p>门槛走 {@link LivingSaplingFunction#checkPlant}（与 {@code can_plant_sapling} 同一份判据），
 * 所以这里也顺带钉住「提示与交互不漂移」。单测环境方块标签默认未绑定，
 * 与 {@code SaplingVanillaCaptureTest} 同款：装载 {@code #dirt} 再断言。</p>
 */
class SaplingHintTest {

    private static final Map<TagKey<Block>, List<Holder<Block>>> PREVIOUS_TAGS = new HashMap<>();

    private List<InteractionEntry> entries;
    private List<InteractionEntry> savedEntries;

    @BeforeAll
    static void bindDirt() {
        var blocks = BuiltInRegistries.BLOCK;
        blocks.getTags().forEach(pair -> PREVIOUS_TAGS.put(pair.getFirst(), pair.getSecond().stream().toList()));
        Map<TagKey<Block>, List<Holder<Block>>> tags = new HashMap<>(PREVIOUS_TAGS);
        tags.put(BlockTags.DIRT, List.of(
            blocks.wrapAsHolder(Blocks.DIRT), blocks.wrapAsHolder(Blocks.GRASS_BLOCK),
            blocks.wrapAsHolder(Blocks.PODZOL), blocks.wrapAsHolder(Blocks.COARSE_DIRT),
            blocks.wrapAsHolder(Blocks.MYCELIUM), blocks.wrapAsHolder(Blocks.ROOTED_DIRT),
            blocks.wrapAsHolder(Blocks.MOSS_BLOCK), blocks.wrapAsHolder(Blocks.MUD),
            blocks.wrapAsHolder(Blocks.MUDDY_MANGROVE_ROOTS)));
        blocks.bindTags(tags);
    }

    @AfterAll
    static void restoreTags() {
        var blocks = BuiltInRegistries.BLOCK;
        Map<TagKey<Block>, List<Holder<Block>>> restored = new HashMap<>(PREVIOUS_TAGS);
        blocks.getTags().forEach(pair -> restored.putIfAbsent(pair.getFirst(), List.of()));
        blocks.bindTags(restored);
    }

    @BeforeEach
    void setUpRules() throws ReflectiveOperationException {
        entries = registeredEntries();
        savedEntries = List.copyOf(entries);
        entries.clear();
        // 提示只在「客户端真会发包」时才报价 —— 规则 target 决定链路是否接通。
        // 用方块标签而不是物品 ID，顺带覆盖 InteractionEntry#matchesTarget 的方块分支。
        InteractionRegistry.register(new InteractionEntry(null, null, BlockTags.DIRT, null, null, 1,
            SaplingRegistration.PLANT_ACTION, false, null));
    }

    @AfterEach
    void clearHint() {
        SaplingHint.clear();
        if (savedEntries != null) {
            entries.clear();
            entries.addAll(savedEntries);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<InteractionEntry> registeredEntries() throws ReflectiveOperationException {
        Field field = InteractionRegistry.class.getDeclaredField("ENTRIES");
        field.setAccessible(true);
        return (List<InteractionEntry>) field.get(null);
    }

    private static ItemStack livingSeed(net.minecraft.world.item.Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private static ItemStack living(Block block, int count) {
        ItemStack stack = new ItemStack(block, count);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private static ItemStack livingBase() {
        return living(Blocks.DIRT, 2);
    }

    private static String key(Component line) {
        return assertInstanceOf(TranslatableContents.class, line.getContents()).getKey();
    }

    @Test
    @DisplayName("可种植 → 标题 + 种植物 + 消耗")
    void plantableSeed_showsPlantHint() {
        List<Component> lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines);
        assertEquals(3, lines.size());
        assertEquals("hint.livingitem.sapling.title", key(lines.get(0)));
        assertEquals("hint.livingitem.sapling.seed", key(lines.get(1)));
        assertEquals("hint.livingitem.sapling.cost", key(lines.get(2)));
    }

    @Test
    @DisplayName("创造模式只换文案，门槛不变")
    void creativeOnlyChangesCostText() {
        List<Component> lines = SaplingHint.tryBuildLines(
            livingSeed(Items.OAK_SAPLING, 2), livingBase(), true);
        assertNotNull(lines);
        assertEquals("hint.livingitem.sapling.cost_creative", key(lines.get(2)));
    }

    @Test
    @DisplayName("4 株合种走巨树分支 → 多一行巨树模式")
    void megaModeAddsOneLine() {
        List<Component> lines = SaplingHint.tryBuildLines(
            livingSeed(Items.DARK_OAK_SAPLING, 4), living(Blocks.DIRT, 4));
        assertNotNull(lines);
        assertEquals(4, lines.size());
        assertEquals("hint.livingitem.sapling.mega", key(lines.get(3)));
    }

    @Test
    @DisplayName("只有巨树分支的种子不足 4 株 → 提示必须合种")
    void megaOnlySeedBelowFour_asksForFour() {
        List<Component> lines = SaplingHint.tryBuildLines(
            livingSeed(Items.DARK_OAK_SAPLING, 2), living(Blocks.DIRT, 2));
        assertNotNull(lines);
        assertEquals("hint.livingitem.sapling.need_mega", key(lines.get(1)));
    }

    @Test
    @DisplayName("种植物少于基底堆叠数 → 提示差额")
    void insufficientSeeds_reportsShortfall() {
        List<Component> lines = SaplingHint.tryBuildLines(
            livingSeed(Items.OAK_SAPLING, 1), living(Blocks.DIRT, 2));
        assertNotNull(lines);
        assertEquals("hint.livingitem.sapling.insufficient", key(lines.get(1)));
    }

    @Test
    @DisplayName("基底承载不了这种种植物 → 说明是土壤问题，不是数量")
    void soilRejects_saysSo() {
        List<Component> lines = SaplingHint.tryBuildLines(
            livingSeed(Items.OAK_SAPLING, 2), living(Blocks.CLAY, 2));
        assertNotNull(lines);
        assertEquals("hint.livingitem.sapling.soil", key(lines.get(1)));
    }

    @Test
    @DisplayName("基底上已经种了 → 显示已有的种植物，而不是再报价")
    void alreadyPlanted_showsExistingSeed() {
        ItemStack base = livingBase();
        base.set(SaplingComponents.PLANT.get(), new SaplingPlant(
            Items.OAK_SAPLING, Optional.empty(), SaplingPlant.Phase.PLANTED, List.of(), false));

        List<Component> lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), base);

        assertNotNull(lines);
        assertEquals("hint.livingitem.sapling.planted", key(lines.get(1)));
    }

    @Test
    @DisplayName("服务端判过「种不出来」→ 只显示那一行红字（黑名单优先）")
    void unsupportedSeedOverBase_showsHint() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.SAMPLE_EMPTY);
        List<Component> lines = SaplingHint.tryBuildLines(
            livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines);
        assertEquals(1, lines.size());
        assertEquals(SaplingRejection.SAMPLE_EMPTY.translationKey(), key(lines.get(0)));
    }

    @Test
    @DisplayName("不同拒绝理由用各自的文案")
    void rejectionReasonPicksItsOwnText() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.NO_BRANCH);
        List<Component> lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines);
        assertEquals(SaplingRejection.NO_BRANCH.translationKey(), key(lines.get(0)));
    }

    @Test
    @DisplayName("队列忙是临时提示：当下显示，但不写进黑名单")
    void queueBusy_isTransient() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.QUEUE_BUSY);
        List<Component> lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines, "忙的当下要给出反馈，不能静默吞点击");
        assertEquals(SaplingRejection.QUEUE_BUSY.translationKey(), key(lines.get(0)));

        // 之后真正被判「种不出来」时，临时状态不能把它盖掉
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.NO_BRANCH);
        lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertEquals(SaplingRejection.NO_BRANCH.translationKey(), key(lines.get(0)));

        // 离开世界后临时状态一并清空 —— 回到「能种」的常规提示，而不是残留拒绝理由
        SaplingHint.clear();
        lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines);
        assertEquals("hint.livingitem.sapling.title", key(lines.get(0)));
    }

    @Test
    @DisplayName("采样类拒绝走临时提示，不进长期黑名单")
    void sampleRejectionGoesTransientNotBlacklist() throws ReflectiveOperationException {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.SAMPLE_GAP);
        assertFalse(unsupportedMap().containsKey(Items.OAK_SAPLING), "采样类拒绝不长标红");
        List<Component> lines = SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines, "当下仍要给出拒绝理由");
    }

    @Test
    @DisplayName("原理类拒绝进长期黑名单")
    void permanentRejectionGoesBlacklist() throws ReflectiveOperationException {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.UNREADABLE);
        assertTrue(unsupportedMap().containsKey(Items.OAK_SAPLING));
    }

    @SuppressWarnings("unchecked")
    private static Map<Item, SaplingRejection> unsupportedMap() throws ReflectiveOperationException {
        Field field = SaplingHint.class.getDeclaredField("UNSUPPORTED");
        field.setAccessible(true);
        return (Map<Item, SaplingRejection>) field.get(null);
    }

    @Test
    @DisplayName("方块标签 target 按方块判定：泥土命中，石头与树苗都不命中")
    void blockTagTargetMatchesByBlock() {
        InteractionEntry rule = new InteractionEntry(null, null, BlockTags.DIRT, null, null, 1,
            SaplingRegistration.PLANT_ACTION, false, null);
        assertTrue(rule.matchesTarget(new ItemStack(Items.DIRT)));
        assertFalse(rule.matchesTarget(new ItemStack(Items.STONE)));
        assertFalse(rule.matchesTarget(new ItemStack(Items.OAK_SAPLING)));
    }

    @Test
    @DisplayName("规则没接上时不报价 —— 避免「提示说能种、点了没反应」")
    void noRule_noOffer() {
        entries.clear();
        assertNull(SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), livingBase()));
    }

    @Test
    @DisplayName("光标为空 / 目标不是活基底 / 光标不是种植物 → 不提示")
    void wrongPairing_noHint() {
        ItemStack plainDirt = new ItemStack(Items.DIRT, 2);
        assertNull(SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2), plainDirt),
            "目标不是活物品");
        assertNull(SaplingHint.tryBuildLines(ItemStack.EMPTY, livingBase()), "光标为空");
        assertNull(SaplingHint.tryBuildLines(livingSeed(Items.OAK_SAPLING, 2),
            new ItemStack(Items.STONE, 2)), "非活基底");
        assertNull(SaplingHint.tryBuildLines(livingSeed(Items.STICK, 2), livingBase()),
            "光标不是种植物");
    }
}
