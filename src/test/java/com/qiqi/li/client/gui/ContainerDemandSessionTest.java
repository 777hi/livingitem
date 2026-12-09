package com.qiqi.li.client.gui;

import com.qiqi.li.network.ContainerDemandStatePacket;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ContainerDemandSessionTest {
    private static final int MENU_ID = 42;
    private static final UUID TOKEN = new UUID(1, 2);

    @Test
    void reopenedMenuRejectsOldRepliesEvenWhenMenuIdIsReused() {
        var previous = new ContainerDemandSession(MENU_ID);
        var oldQuery = previous.request(0, false);
        var current = new ContainerDemandSession(MENU_ID);
        var currentQuery = current.request(0, false);

        assertNotEquals(oldQuery.requestId(), currentQuery.requestId());
        current.accept(state(oldQuery.requestId(), true, true));
        current.accept(new ContainerDemandStatePacket(MENU_ID + 1, currentQuery.requestId(), TOKEN, true, true));
        assertNull(current.state());
        assertNull(current.toggle(1));

        var reply = state(currentQuery.requestId(), false, true);
        current.accept(reply);
        assertEquals(reply, current.state());
    }

    @Test
    void pinUsesExplicitDesiredBitAndWaitsForAuthoritativeReply() {
        var session = new ContainerDemandSession(MENU_ID);
        var query = session.request(0, false);
        session.accept(state(query.requestId(), false, true));
        var refresh = session.request(1000, true);
        var pin = session.toggle(1001);

        assertEquals(TOKEN, pin.token());
        assertTrue(pin.pinned());
        assertNull(session.toggle(1002));
        assertNull(session.request(2001, true));
        session.accept(state(refresh.requestId(), true, true));
        assertFalse(session.state().pinned());

        var authoritative = state(pin.requestId(), true, true);
        session.accept(authoritative);
        session.accept(state(pin.requestId(), false, true));
        assertEquals(authoritative, session.state());

        var unpin = session.toggle(2002);
        assertFalse(unpin.pinned());
        var denied = state(unpin.requestId(), true, false);
        session.accept(denied);
        assertEquals(denied, session.state());
        assertNull(session.toggle(2003));
    }

    @Test
    void permissionAndUnansweredRequestsFailClosed() {
        var session = new ContainerDemandSession(MENU_ID);
        var query = session.request(0, false);
        session.accept(state(query.requestId(), true, false));
        assertNull(session.toggle(1));

        var refresh = session.request(1000, true);
        session.accept(state(refresh.requestId(), true, true));
        var unpin = session.toggle(1001);
        assertNotNull(unpin);
        var retry = session.request(6001, true);
        assertNotNull(retry);
        session.accept(state(unpin.requestId(), false, true));
        assertNull(session.state());
        assertNull(session.toggle(6002));
    }

    @Test
    void unavailableStopsOnlyTheMatchingSessionAndClearsKnownState() {
        var session = new ContainerDemandSession(MENU_ID);
        var initial = session.request(0, false);
        var pinned = state(initial.requestId(), true, true);
        session.accept(pinned);
        var refresh = session.request(1000, true);

        session.accept(unavailable(MENU_ID, initial.requestId()));
        session.accept(unavailable(MENU_ID + 1, refresh.requestId()));
        assertEquals(pinned, session.state());

        session.accept(unavailable(MENU_ID, refresh.requestId()));
        session.accept(state(refresh.requestId(), true, true));
        assertNull(session.state());
        assertNull(session.toggle(1001));
        assertNull(session.request(2000, true));
        assertNull(session.request(10000, true));
        assertNotNull(new ContainerDemandSession(MENU_ID).request(10000, false));
    }

    @Test
    void unansweredQueryCanRetry() {
        var session = new ContainerDemandSession(MENU_ID);
        var initial = session.request(0, false);
        assertNull(session.request(4999, true));
        var retry = session.request(5000, true);
        assertNotNull(retry);
        assertNotEquals(initial.requestId(), retry.requestId());
        session.accept(unavailable(MENU_ID, initial.requestId()));
        var reply = state(retry.requestId(), false, false);
        session.accept(reply);
        assertEquals(reply, session.state());
        assertNull(session.toggle(5001));
        assertNotNull(session.request(6000, true));
    }

    private static ContainerDemandStatePacket unavailable(int menuId, long requestId) {
        return new ContainerDemandStatePacket(menuId, requestId, new UUID(0, 0), false, false);
    }

    private static ContainerDemandStatePacket state(long requestId, boolean pinned, boolean canPin) {
        return new ContainerDemandStatePacket(MENU_ID, requestId, TOKEN, pinned, canPin);
    }
}
