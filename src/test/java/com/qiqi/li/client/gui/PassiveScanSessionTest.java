package com.qiqi.li.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.network.ContainerPassiveScanStatePacket;

/** 活按钮只读扫描状态的请求/回包配对（含首按不被哨兵挡住）。 */
class PassiveScanSessionTest {

    @Test
    @DisplayName("首按可发出请求、悬停刷新限频、只接受本菜单最新回包")
    void requestAcceptAndDedupe() {
        PassiveScanSession session = new PassiveScanSession(7);

        var first = session.request(1000L, true);
        assertNotNull(first, "首按必须能发出查询（Long.MIN_VALUE 哨兵会溢出成「限频中」）");
        assertEquals(7, first.menuId());
        assertNull(session.request(1100L, true), "1 秒内重复悬停不再发");

        session.accept(new ContainerPassiveScanStatePacket(8, first.requestId(), true, true, true));
        assertNull(session.state(), "其它菜单的回包不能采信");
        session.accept(new ContainerPassiveScanStatePacket(7, first.requestId() + 1, true, true, true));
        assertNull(session.state(), "过期请求号的回包不能采信");

        session.accept(new ContainerPassiveScanStatePacket(7, first.requestId(), true, true, true));
        assertNotNull(session.state());
        assertTrue(session.state().passiveScan());
    }
}
