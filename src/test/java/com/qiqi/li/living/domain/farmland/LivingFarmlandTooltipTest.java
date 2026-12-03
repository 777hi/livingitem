package com.qiqi.li.living.domain.farmland;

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

/** 已种植活耕地的 tooltip：作物、进度与可收获余额。 */
class LivingFarmlandTooltipTest {

    private final LivingFarmlandFunction function = new LivingFarmlandFunction();

    private static ItemStack planted(FarmlandPlantComponent plant, int count) {
        ItemStack stack = new ItemStack(Items.FARMLAND, count);
        LivingItemManager.setLiving(stack, true);
        FarmlandPlantComponent.set(stack, plant);
        return stack;
    }

    private static FarmlandPlantComponent crop(int age, int maxAge, List<ItemStack> pending) {
        return new FarmlandPlantComponent(Items.WHEAT_SEEDS, age, maxAge, pending.isEmpty() ? -1 : 0, pending);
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
    void unplantedFarmlandHasNoTooltipLines() {
        ItemStack stack = new ItemStack(Items.FARMLAND, 3);
        LivingItemManager.setLiving(stack, true);
        assertTrue(tooltip(stack).isEmpty());
    }

    @Test
    void growingShowsCropAndProgress() {
        var lines = tooltip(planted(crop(3, 7, List.of()), 2));

        translated(lines, "tooltip.livingitem.farmland.title");
        var crop = translated(lines, "tooltip.livingitem.farmland.crop");
        assertEquals(1, crop.getArgs().length);
        assertInstanceOf(Component.class, crop.getArgs()[0]);
        assertArrayEquals(new Object[]{3, 7}, translated(lines, "tooltip.livingitem.farmland.progress").getArgs());
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.farmland.pending")));
    }

    @Test
    void matureShowsMatureInsteadOfProgress() {
        var lines = tooltip(planted(crop(7, 7, List.of()), 1));

        translated(lines, "tooltip.livingitem.farmland.mature");
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.farmland.progress")));
    }

    @Test
    void harvestListsPendingTotalsForTheWholeStack() {
        var data = crop(7, 7, List.of(
            new ItemStack(Items.WHEAT, 3),
            new ItemStack(Items.WHEAT_SEEDS, 1)));
        var lines = tooltip(planted(data, 2));

        var pending = line(lines, "tooltip.livingitem.farmland.pending");
        assertTrue(pending.getString().contains("6× "), pending.getString());
        assertTrue(pending.getString().contains("2× "), pending.getString());
    }

    @Test
    void alreadyDeliveredEntriesAreNotListedAgain() {
        var data = new FarmlandPlantComponent(Items.WHEAT_SEEDS, 7, 7, 1,
            List.of(new ItemStack(Items.WHEAT, 3), new ItemStack(Items.WHEAT_SEEDS, 1)));
        var lines = tooltip(planted(data, 2));

        var pending = line(lines, "tooltip.livingitem.farmland.pending");
        assertTrue(pending.getString().contains("2× "), pending.getString());
        assertFalse(pending.getString().contains("6× "), "已交付的小麦不应再出现：" + pending.getString());
    }

    @Test
    void pendingTotalsRespectTheOutputStackLimit() {
        var data = crop(7, 7, List.of(new ItemStack(Items.WHEAT, 40)));
        var lines = tooltip(planted(data, 8));

        // 8 × 40 = 320，但单轮产出按物品堆叠上限 64 截断。
        var pending = line(lines, "tooltip.livingitem.farmland.pending");
        assertTrue(pending.getString().contains("64× "), pending.getString());
    }

    @Test
    void duplicateDropsAreMerged() {
        var data = crop(7, 7, List.of(
            new ItemStack(Items.WHEAT, 2),
            new ItemStack(Items.WHEAT, 1)));
        var lines = tooltip(planted(data, 1));

        var pending = line(lines, "tooltip.livingitem.farmland.pending");
        assertTrue(pending.getString().contains("3× "), pending.getString());
        assertEquals(1, pending.getString().split("3× ", -1).length - 1);
    }

    @Test
    void pendingListCapsKindsAndReportsTheRest() {
        var data = crop(7, 7, List.of(
            new ItemStack(Items.WHEAT, 9),
            new ItemStack(Items.WHEAT_SEEDS, 8),
            new ItemStack(Items.STICK, 7),
            new ItemStack(Items.APPLE, 6),
            new ItemStack(Items.BREAD, 5)));
        var lines = tooltip(planted(data, 1));

        var pending = line(lines, "tooltip.livingitem.farmland.pending");
        var more = findTranslated(pending, "tooltip.livingitem.farmland.more");
        assertNotNull(more, "overflow kinds should be reported");
        assertArrayEquals(new Object[]{1}, more.getArgs());
    }

    @Test
    void emptyDropEntriesFallBackToMature() {
        var data = crop(7, 7, List.of(ItemStack.EMPTY));
        var lines = tooltip(planted(data, 1));

        translated(lines, "tooltip.livingitem.farmland.mature");
        assertFalse(lines.stream().anyMatch(line -> containsKey(line, "tooltip.livingitem.farmland.pending")));
    }

    @Test
    void tooltipKeysExistInBothLanguages() throws IOException {
        var keys = List.of("title", "crop", "progress", "mature", "pending", "more");
        for (String language : List.of("zh_cn", "en_us")) {
            try (var stream = getClass().getResourceAsStream("/assets/living_item/lang/" + language + ".json")) {
                assertNotNull(stream);
                var json = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
                for (String key : keys) {
                    assertFalse(json.get("tooltip.livingitem.farmland." + key).getAsString().isBlank());
                }
            }
        }
    }
}
