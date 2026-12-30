package com.qiqi.li.living.domain.tnt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.runtime.LivingItemClientCache;
import com.qiqi.li.living.runtime.RuntimeSegments;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;

/**
 * 活 TNT tooltip 文本层守卫：遥测超限标记 → 中文红字警告行的选键、落位、颜色与双语文案。
 */
class TntTooltipTest {

    private static final String PREFIX = "tooltip.livingitem.tnt.";
    private static final Pattern PLACEHOLDER = Pattern.compile("%[sd]");

    private final LivingTntFunction function = new LivingTntFunction();

    @AfterEach
    void clearTooltipState() {
        LivingItemClientCache.clearCurrentTooltipData();
    }

    private static ItemStack livingTnt(ExplosionData explosion) {
        ItemStack stack = new ItemStack(Items.TNT);
        LivingItemManager.setLiving(stack, true);
        LivingTntData.set(stack, new LivingTntData(explosion));
        return stack;
    }

    private static TntSegment.TntRuntime runtime(long total, int mode, int expectedFuse,
                                                 double radius, boolean overLimit) {
        return new TntSegment.TntRuntime(total, mode, expectedFuse, radius, overLimit);
    }

    private List<Component> tooltip(ItemStack stack, TntSegment.TntRuntime rt) {
        LivingItemClientCache.setCurrentTooltipData(rt == null
            ? RuntimeSegments.EMPTY
            : RuntimeSegments.EMPTY.with(TntSegment.INSTANCE, rt));
        List<Component> lines = new ArrayList<>();
        function.addToTooltip(Item.TooltipContext.EMPTY, lines::add, TooltipFlag.NORMAL, stack);
        return lines;
    }

    private static List<Component> linesWithKey(List<Component> lines, String key) {
        List<Component> out = new ArrayList<>();
        for (Component line : lines) {
            if (line.getContents() instanceof TranslatableContents contents
                && contents.getKey().equals(key)) {
                out.add(line);
            }
        }
        return out;
    }

    private static List<String> keys(List<Component> lines) {
        List<String> out = new ArrayList<>();
        for (Component line : lines) {
            if (line.getContents() instanceof TranslatableContents contents
                && contents.getKey().startsWith(PREFIX)) {
                out.add(contents.getKey());
            }
        }
        return out;
    }

    @Test
    @DisplayName("超限遥测 ⇒ 在爆炸直径之后、引信行之前追加红字警告")
    void overLimitWarningSitsAfterDiameterBeforeFuse() {
        List<Component> lines = tooltip(livingTnt(ExplosionData.DEFAULT),
            runtime(101, 0, 80, 40.0, true));
        List<String> keys = keys(lines);

        int diameter = keys.indexOf(PREFIX + "diameter");
        int warning = keys.indexOf(PREFIX + "over_limit");
        int fuse = keys.indexOf(PREFIX + "fuse_expected");
        assertTrue(diameter >= 0, "前提：应显示爆炸直径");
        assertTrue(warning > diameter, "超限警告必须排在爆炸直径之后");
        assertTrue(fuse > warning, "超限警告必须排在引信行之前");

        Component warningLine = linesWithKey(lines, PREFIX + "over_limit").get(0);
        assertNotNull(warningLine.getStyle().getColor(), "超限警告必须带颜色样式");
        assertEquals(ChatFormatting.RED.getColor(), warningLine.getStyle().getColor().getValue(),
            "超限警告必须是红色");
    }

    @Test
    @DisplayName("已点燃且超限 ⇒ 保留引信剩余行，并在其上方追加警告")
    void ignitedOverLimitStillShowsRemainingFuseAndWarning() {
        List<Component> lines = tooltip(livingTnt(new ExplosionData(true, 15)),
            runtime(101, 0, 80, 40.0, true));
        List<String> keys = keys(lines);

        assertTrue(keys.contains(PREFIX + "fuse_remaining"));
        assertTrue(keys.indexOf(PREFIX + "fuse_remaining") > keys.indexOf(PREFIX + "over_limit"));
    }

    @Test
    @DisplayName("未超限或无遥测 ⇒ 不显示超限警告")
    void noWarningWhenWithinLimitOrMissingTelemetry() {
        assertFalse(keys(tooltip(livingTnt(ExplosionData.DEFAULT),
            runtime(100, 0, 80, 40.0, false))).contains(PREFIX + "over_limit"));
        assertFalse(keys(tooltip(livingTnt(ExplosionData.DEFAULT), null)).contains(PREFIX + "over_limit"));
    }

    @Test
    @DisplayName("lang 双语：超限及所有渲染出的 TNT tooltip 键存在且占位符数与参数个数一致")
    void langPlaceholdersMatchRenderedArgs() throws IOException {
        Map<String, Integer> emitted = new LinkedHashMap<>();
        collect(emitted, tooltip(livingTnt(ExplosionData.DEFAULT),
            runtime(100, 0, 80, 40.0, false)));
        collect(emitted, tooltip(livingTnt(ExplosionData.DEFAULT),
            runtime(101, 1, 80, 40.0, true)));
        collect(emitted, tooltip(livingTnt(new ExplosionData(true, 15)),
            runtime(101, 2, 1219, 235.151, true)));
        collect(emitted, tooltip(livingTnt(ExplosionData.DEFAULT), null));
        assertTrue(emitted.containsKey(PREFIX + "over_limit"), "采样必须覆盖超限警告键");

        for (String language : List.of("zh_cn", "en_us")) {
            try (var stream = getClass().getResourceAsStream("/assets/living_item/lang/" + language + ".json")) {
                assertNotNull(stream, language);
                var json = JsonParser.parseString(
                    new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                emitted.forEach((key, argCount) -> {
                    assertTrue(json.has(key), language + " 缺键 " + key);
                    String template = json.get(key).getAsString();
                    assertFalse(template.isBlank(), language + " 空文案 " + key);
                    assertEquals(argCount.intValue(), placeholders(template),
                        language + " 占位符数与代码参数不符: " + key);
                });
            }
        }
    }

    private static void collect(Map<String, Integer> emitted, List<Component> lines) {
        for (Component line : lines) {
            collectComponent(emitted, line);
        }
    }

    private static void collectComponent(Map<String, Integer> emitted, Component component) {
        if (!(component.getContents() instanceof TranslatableContents contents)) {
            return;
        }
        if (contents.getKey().startsWith(PREFIX)) {
            emitted.put(contents.getKey(), contents.getArgs().length);
        }
        for (Object arg : contents.getArgs()) {
            if (arg instanceof Component nested) {
                collectComponent(emitted, nested);
            }
        }
    }

    private static int placeholders(String template) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        int n = 0;
        while (matcher.find()) {
            n++;
        }
        return n;
    }
}
