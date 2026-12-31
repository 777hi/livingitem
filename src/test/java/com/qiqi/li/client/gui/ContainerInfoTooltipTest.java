package com.qiqi.li.client.gui;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import com.qiqi.li.living.container.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class ContainerInfoTooltipTest {
    private static ContainerMenuInfo info(ContainerLayout.Source source) {
        return new ContainerMenuInfo(ContainerMenuInfo.Status.AVAILABLE, ContainerKind.WORLD_BLOCK,
            10, new ContainerLayout(3, source), "test:container");
    }
    private static boolean hasKey(List<Component> lines, String suffix) {
        return lines.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t
            && t.getKey().equals("text.livingitem.container_info." + suffix));
    }
    @Test void ordinaryTooltip_includesGeometryButNotDebugSource() {
        var lines = ContainerInfoTooltip.lines(info(ContainerLayout.Source.RULE), false);
        assertTrue(hasKey(lines, "kind"));
        assertTrue(hasKey(lines, "size"));
        assertTrue(hasKey(lines, "layout"));
        assertFalse(hasKey(lines, "source"));
        var geometry = (TranslatableContents) lines.stream().filter(c -> c.getContents() instanceof TranslatableContents t
            && t.getKey().endsWith(".layout")).findFirst().orElseThrow().getContents();
        assertArrayEquals(new Object[] {3, 4L}, geometry.getArgs());
    }
    @Test void unknownLayout_showsHintWithoutGeometry() {
        var unknown = new ContainerMenuInfo(ContainerMenuInfo.Status.AVAILABLE, ContainerKind.WORLD_BLOCK,
            10, ContainerLayout.UNKNOWN, "test:container");
        var lines = ContainerInfoTooltip.lines(unknown, false);
        assertTrue(hasKey(lines, "layout_unknown"));
        assertTrue(hasKey(lines, "unknown_hint"));
        assertFalse(hasKey(lines, "layout"));
        assertEquals(0L, unknown.rows());
        assertFalse(hasKey(ContainerInfoTooltip.lines(info(ContainerLayout.Source.RULE), false), "layout_unknown"));
    }
    @Test void fallbackLayout_showsFallbackHintAndWorldUnknownHint() {
        var fallback = new ContainerMenuInfo(ContainerMenuInfo.Status.AVAILABLE, ContainerKind.WORLD_BLOCK,
            27, ContainerLayout.FALLBACK, "test:container");
        var lines = ContainerInfoTooltip.lines(fallback, false);

        assertTrue(hasKey(lines, "layout"), "兜底仍显示生效布局（1×1）");
        assertTrue(hasKey(lines, "layout_fallback"), "兜底必须显式提示布局未确认");
        assertTrue(hasKey(lines, "unknown_hint"), "世界方块兜底附候选列数指引");
        assertFalse(hasKey(lines, "layout_unknown"), "兜底不是未知（列数已定为 1）");
        assertEquals(1L, fallback.rows());
        assertFalse(hasKey(ContainerInfoTooltip.lines(info(ContainerLayout.Source.RULE), false), "layout_fallback"));
    }

    @Test void unavailableDoesNotClaimNonHost() {
        var lines = ContainerInfoTooltip.lines(ContainerMenuInfo.UNAVAILABLE, true);
        assertTrue(hasKey(lines, "unavailable"));
        assertFalse(hasKey(lines, "non_host"));
        assertFalse(hasKey(lines, "layout"));
    }
    @Test void nonHostDoesNotInventGeometry() {
        var lines = ContainerInfoTooltip.lines(ContainerMenuInfo.NON_HOST, false);
        assertTrue(hasKey(lines, "non_host"));
        assertFalse(hasKey(lines, "unavailable"));
        assertFalse(hasKey(lines, "size"));
    }
    @Test void advancedTooltip_includesSourceAndTypeId() {
        var lines = ContainerInfoTooltip.lines(info(ContainerLayout.Source.LIVE), true);
        assertTrue(hasKey(lines, "source"));
        assertTrue(lines.stream().anyMatch(c -> c.getString().equals("test:container")));
    }
}
