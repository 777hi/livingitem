package com.qiqi.li.living.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.TextColor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

/** 性能报告导出后的聊天栏提示：集成服可点击打开文件，专用服退回复制路径。 */
class ContainerMonitorCommandPerfLinkTest {

    private static final Path REPORT = Path.of(
        "logs", "living_item", "perf", "livingitem-perf-20261221-213130.html");

    @Test
    @DisplayName("集成服：路径挂 OPEN_FILE，点击直接用系统关联程序打开报告")
    void integratedServerPathOpensFile() {
        String absolute = REPORT.toAbsolutePath().normalize().toString();
        Component message = ContainerMonitorCommand.perfReportMessage(REPORT, true);

        assertTrue(message.getString().contains(absolute), message.getString());
        Component link = findByText(message, absolute);
        assertNotNull(link, "报告路径必须作为独立文本节点渲染");
        assertEquals(ClickEvent.Action.OPEN_FILE, link.getStyle().getClickEvent().getAction());
        assertEquals(absolute, link.getStyle().getClickEvent().getValue());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.AQUA), link.getStyle().getColor());
        assertTrue(link.getStyle().isUnderlined());
        assertEquals(HoverEvent.Action.SHOW_TEXT, link.getStyle().getHoverEvent().getAction());
    }

    @Test
    @DisplayName("专用服：不能发 OPEN_FILE，路径改为 COPY_TO_CLIPBOARD 且不丢消息")
    void dedicatedServerPathCopiesToClipboard() {
        String absolute = REPORT.toAbsolutePath().normalize().toString();
        Component message = ContainerMonitorCommand.perfReportMessage(REPORT, false);

        assertTrue(message.getString().contains("点击复制"), message.getString());
        assertTrue(message.getString().contains(absolute), message.getString());
        Component link = findByText(message, absolute);
        assertNotNull(link);
        assertEquals(ClickEvent.Action.COPY_TO_CLIPBOARD, link.getStyle().getClickEvent().getAction());
        assertEquals(absolute, link.getStyle().getClickEvent().getValue());
        assertTrue(link.getStyle().isUnderlined());
    }

    private static Component findByText(Component root, String text) {
        if (text.equals(root.getString()) && root.getSiblings().isEmpty()) return root;
        for (Component sibling : root.getSiblings()) {
            Component found = findByText(sibling, text);
            if (found != null) return found;
        }
        return null;
    }
}
