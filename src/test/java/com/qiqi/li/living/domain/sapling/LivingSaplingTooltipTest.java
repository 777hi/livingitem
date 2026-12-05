package com.qiqi.li.living.domain.sapling;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonParser;
import com.qiqi.li.living.api.LivingItemManager;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

import org.junit.jupiter.api.Test;

/** 已种植基底的 tooltip：种植物、模式、进度与待发余额。 */
class LivingSaplingTooltipTest {

    private final LivingSaplingFunction function = new LivingSaplingFunction();

    private static ItemStack living(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private static ItemStack planted(SaplingPlant data, int count) {
        ItemStack stack = living(Items.DIRT, count);
        LivingSaplingFunction.setPlant(stack, data);
        return stack;
    }

    private static SaplingPlant mature(boolean paid) {
        return SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING), paid).advance().advance();
    }

    private List<Component> tooltip(ItemStack stack) {
        List<Component> lines = new ArrayList<>();
        function.addToTooltip(Item.TooltipContext.EMPTY, lines::add, TooltipFlag.NORMAL, stack);
        return lines;
    }

    private static TranslatableContents translated(List<Component> lines, String key) {
        return contents(line(lines, key));
    }

    private static TranslatableContents contents(Component line) {
        return (TranslatableContents) line.getContents();
    }

    private static Component line(List<Component> lines, String key) {
        return lines.stream()
            .filter(candidate -> candidate.getContents() instanceof TranslatableContents contents
                && contents.getKey().equals(key))
            .findFirst().orElseThrow(() -> new AssertionError("Missing tooltip key: " + key));
    }

    private static boolean containsKey(Component component, String key) {
        if (component.getContents() instanceof TranslatableContents contents && contents.getKey().equals(key)) {
            return true;
        }
        return component.getSiblings().stream().anyMatch(sibling -> containsKey(sibling, key));
    }

    private static TranslatableContents findTranslated(Component component, String key) {
        if (component.getContents() instanceof TranslatableContents contents && contents.getKey().equals(key)) {
            return contents;
        }
        for (Component sibling : component.getSiblings()) {
            TranslatableContents found = findTranslated(sibling, key);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    void unplantedBaseHasNoTooltipLines() {
        assertTrue(tooltip(living(Items.DIRT, 3)).isEmpty());
    }

    @Test
    void plantedShowsSpeciesAndProgress() {
        var lines = tooltip(planted(SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING, 2), true), 2));

        translated(lines, "tooltip.livingitem.sapling.title");
        var seed = translated(lines, "tooltip.livingitem.sapling.seed");
        assertEquals(1, seed.getArgs().length);
        assertInstanceOf(Component.class, seed.getArgs()[0]);
        assertArrayEquals(new Object[]{0, 2}, translated(lines, "tooltip.livingitem.sapling.progress").getArgs());
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.mega")));
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.pending")));
    }

    @Test
    void seedlingAdvancesTheProgressStage() {
        var data = SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING, 1), true).advance();
        var lines = tooltip(planted(data, 1));

        assertArrayEquals(new Object[]{1, 2}, translated(lines, "tooltip.livingitem.sapling.progress").getArgs());
    }

    @Test
    void megaModeIsCalledOut() {
        var lines = tooltip(planted(SaplingPlant.planted(new ItemStack(Items.SPRUCE_SAPLING), true), 4));

        translated(lines, "tooltip.livingitem.sapling.mega");
    }

    @Test
    void onlyMegaSpeciesWithNonMultipleCountReportsTheRequirement() {
        var data = SaplingPlant.planted(new ItemStack(Items.DARK_OAK_SAPLING), true);
        var lines = tooltip(planted(data, 5));

        translated(lines, "tooltip.livingitem.sapling.need_mega");
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.mega")));
    }

    @Test
    void matureShowsMatureInsteadOfProgress() {
        var lines = tooltip(planted(mature(true), 1));

        translated(lines, "tooltip.livingitem.sapling.mature");
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.progress")));
    }

    @Test
    void harvestListsPendingTotalsForTheWholeStack() {
        var data = mature(true).freeze(List.of(
            new SaplingPlant.Portion(new ItemStack(Items.OAK_LOG), 3),
            new SaplingPlant.Portion(new ItemStack(Items.APPLE), 1)));
        var lines = tooltip(planted(data, 2));

        var pending = line(lines, "tooltip.livingitem.sapling.pending");
        assertTrue(pending.getString().contains("6× "), pending.getString());
        assertTrue(pending.getString().contains("2× "), pending.getString());
    }

    @Test
    void pendingListCapsKindsAndReportsTheRest() {
        var data = mature(true).freeze(List.of(
            new SaplingPlant.Portion(new ItemStack(Items.OAK_LOG), 9),
            new SaplingPlant.Portion(new ItemStack(Items.OAK_LEAVES), 8),
            new SaplingPlant.Portion(new ItemStack(Items.STICK), 7),
            new SaplingPlant.Portion(new ItemStack(Items.APPLE), 6),
            new SaplingPlant.Portion(new ItemStack(Items.OAK_SAPLING), 5)));
        var lines = tooltip(planted(data, 1));

        var pending = line(lines, "tooltip.livingitem.sapling.pending");
        var more = findTranslated(pending, "tooltip.livingitem.sapling.more");
        assertNotNull(more, "overflow kinds should be reported");
        assertArrayEquals(new Object[]{1}, more.getArgs());
    }

    @Test
    void refundPhaseShowsWhatIsStillOwed() {
        var lines = tooltip(planted(mature(true).refund(), 3));

        var owed = line(lines, "tooltip.livingitem.sapling.refund_pending");
        assertTrue(owed.getString().contains("3× "), owed.getString());
    }

    @Test
    void freePlantingHasNothingToRefund() {
        var lines = tooltip(planted(mature(false).refund(), 1));

        translated(lines, "tooltip.livingitem.sapling.refund_empty");
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.refund_pending")));
    }

    @Test
    void partialPlantShowsIncompleteHintDuringGrowthAndMature() {
        var growing = planted(SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING), true, true), 1);
        assertTrue(tooltip(growing).stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.partial")));

        var mature = planted(SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING), true, true)
            .advance().advance(), 1);
        assertTrue(tooltip(mature).stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.partial")));
    }

    @Test
    void nonPartialPlantHasNoIncompleteHint() {
        var lines = tooltip(planted(SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING), true), 1));
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.partial")));
    }

    @Test
    void partialHintIsHiddenOnceHarvestStarts() {
        var harvested = mature(true).freeze(List.of(new SaplingPlant.Portion(new ItemStack(Items.OAK_LOG), 1)));
        var partial = new SaplingPlant(harvested.seed(), harvested.payment(),
            SaplingPlant.Phase.HARVEST, harvested.pending(), true);
        var lines = tooltip(planted(partial, 1));
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.sapling.partial")));
    }

    @Test
    void tooltipKeysExistInBothLanguages() throws IOException {
        var keys = List.of("title", "seed", "mega", "need_mega", "progress", "mature",
            "pending", "refund_pending", "refund_empty", "more", "partial");
        for (String language : List.of("zh_cn", "en_us")) {
            try (var stream = getClass().getResourceAsStream("/assets/living_item/lang/" + language + ".json")) {
                assertNotNull(stream);
                var json = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
                for (String key : keys) {
                    assertFalse(json.get("tooltip.livingitem.sapling." + key).getAsString().isBlank());
                }
            }
        }
    }
}
