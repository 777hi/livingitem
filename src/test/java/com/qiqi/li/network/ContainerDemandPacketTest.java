package com.qiqi.li.network;

import com.qiqi.li.living.container.ContainerMenuInfo;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import com.qiqi.li.living.container.OnDemandBlockContainers.PinState;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContainerDemandPacketTest {
    private static final UUID TOKEN = UUID.fromString("77c3885f-274c-4b2b-ba34-3a89ce425360");
    private static final UUID ZERO = new UUID(0L, 0L);
    private static final long REQUEST = 0x1234_5678_ABCD_EF01L;

    @Test
    void queryRoundTripsCorrelation() {
        assertRoundTrip(ContainerDemandQueryPacket.STREAM_CODEC, new ContainerDemandQueryPacket(73, REQUEST));
    }

    @Test
    void pinRoundTripsTokenAndBothDesiredBits() {
        assertRoundTrip(ContainerDemandPinPacket.STREAM_CODEC, new ContainerDemandPinPacket(73, REQUEST, TOKEN, true));
        assertRoundTrip(ContainerDemandPinPacket.STREAM_CODEC, new ContainerDemandPinPacket(73, REQUEST, TOKEN, false));
    }

    @Test
    void stateRoundTripsPinAndPermissionIndependently() {
        for (boolean pinned : new boolean[] { false, true }) {
            for (boolean canPin : new boolean[] { false, true }) {
                var state = new ContainerDemandStatePacket(73, REQUEST, TOKEN, pinned, canPin);
                assertRoundTrip(ContainerDemandStatePacket.STREAM_CODEC, state);
                assertFalse(state.isUnavailable());
            }
        }
    }

    @Test
    void unavailableUsesTheExistingStateWireFields() {
        var packet = ContainerDemandStatePacket.unavailable(73, REQUEST);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ContainerDemandStatePacket.STREAM_CODEC.encode(buffer, packet);
            buffer.markReaderIndex();
            assertEquals(73, buffer.readVarInt());
            assertEquals(REQUEST, buffer.readLong());
            assertEquals(ZERO, buffer.readUUID());
            assertFalse(buffer.readBoolean());
            assertFalse(buffer.readBoolean());
            assertEquals(0, buffer.readableBytes());
            buffer.resetReaderIndex();
            var decoded = ContainerDemandStatePacket.STREAM_CODEC.decode(buffer);
            assertEquals(packet, decoded);
            assertTrue(decoded.isUnavailable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void missingSessionIsTerminalButUnresolvedSessionStaysSilent() {
        var fixture = new TestMenu();
        int menuId = fixture.menu.containerId;
        try (var service = mockStatic(OnDemandBlockContainers.class)) {
            fixture.query(REQUEST);
            service.verify(() -> OnDemandBlockContainers.hasPinSession(fixture.player, menuId));
            service.verify(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId), never());
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, REQUEST, ZERO, false, false));

            fixture.time(110);
            service.when(() -> OnDemandBlockContainers.hasPinSession(fixture.player, menuId)).thenReturn(true);
            fixture.query(REQUEST + 1);
            service.verify(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId));
            verify(fixture.context, times(1)).reply(any());

            fixture.time(120);
            service.when(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId))
                .thenReturn(new PinState(TOKEN, false, false));
            fixture.query(REQUEST + 2);
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, REQUEST + 2, TOKEN, false, false));
        }
    }

    @Test
    void invalidMenuOrMissingChannelNeverConsumesAWindowAndInvalidPinStaysSilent() {
        var fixture = new TestMenu();
        int menuId = fixture.menu.containerId;
        try (var service = mockStatic(OnDemandBlockContainers.class)) {
            ContainerDemandQueryPacket.handle(new ContainerDemandQueryPacket(menuId + 1, REQUEST), fixture.context);
            ContainerDemandPinPacket.handle(new ContainerDemandPinPacket(menuId + 1, REQUEST, TOKEN, true), fixture.context);
            verify(fixture.context, never()).listener();

            when(fixture.listener.hasChannel(ContainerDemandStatePacket.ID)).thenReturn(false);
            fixture.query(REQUEST);
            fixture.pin(REQUEST);
            verify(fixture.player, never()).level();
            service.verifyNoInteractions();
            verify(fixture.context, never()).reply(any());

            when(fixture.listener.hasChannel(ContainerDemandStatePacket.ID)).thenReturn(true);
            fixture.pin(REQUEST + 1);
            service.verify(() -> OnDemandBlockContainers.setPin(fixture.player, menuId, TOKEN, true));
            verify(fixture.context, never()).reply(any());

            fixture.query(REQUEST + 2);
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, REQUEST + 2, ZERO, false, false));
        }
    }

    @Test
    void handlersUseIndependentWindowsBeforeResolvingState() {
        var fixture = new TestMenu();
        int menuId = fixture.menu.containerId;
        try (var service = mockStatic(OnDemandBlockContainers.class)) {
            service.when(() -> OnDemandBlockContainers.hasPinSession(fixture.player, menuId)).thenReturn(true);
            service.when(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId))
                .thenReturn(new PinState(TOKEN, false, true));
            service.when(() -> OnDemandBlockContainers.setPin(fixture.player, menuId, TOKEN, true))
                .thenReturn(new PinState(TOKEN, true, true));

            fixture.info(1);
            fixture.query(2);
            fixture.pin(3);
            fixture.time(101);
            fixture.info(4);
            fixture.query(5);
            fixture.pin(6);
            fixture.time(102);
            fixture.pin(7);
            fixture.time(109);
            fixture.info(8);
            fixture.query(9);
            fixture.time(110);
            fixture.info(10);
            fixture.query(11);

            verify(fixture.menu, times(2)).getType();
            service.verify(() -> OnDemandBlockContainers.hasPinSession(fixture.player, menuId), times(2));
            service.verify(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId), times(2));
            service.verify(() -> OnDemandBlockContainers.setPin(fixture.player, menuId, TOKEN, true), times(2));
            verify(fixture.context).reply(new ContainerMenuInfoPacket(menuId, 1, ContainerMenuInfo.NON_HOST));
            verify(fixture.context).reply(new ContainerMenuInfoPacket(menuId, 10, ContainerMenuInfo.NON_HOST));
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, 2, TOKEN, false, true));
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, 11, TOKEN, false, true));
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, 3, TOKEN, true, true));
            verify(fixture.context).reply(new ContainerDemandStatePacket(menuId, 7, TOKEN, true, true));
            verify(fixture.context, times(6)).reply(any());
        }
    }

    @Test
    void replacementMenuWithSameIdNeverReceivesPinOrQueryResult() {
        var fixture = new TestMenu();
        int menuId = fixture.menu.containerId;
        var replacement = mock(AbstractContainerMenu.class);
        assertEquals(menuId, replacement.containerId);
        try (var service = mockStatic(OnDemandBlockContainers.class)) {
            service.when(() -> OnDemandBlockContainers.hasPinSession(fixture.player, menuId)).thenReturn(true);
            service.when(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId)).thenAnswer(invocation -> {
                fixture.player.containerMenu = replacement;
                return new PinState(TOKEN, false, true);
            });
            service.when(() -> OnDemandBlockContainers.setPin(fixture.player, menuId, TOKEN, true)).thenAnswer(invocation -> {
                fixture.player.containerMenu = fixture.menu;
                return new PinState(TOKEN, true, true);
            });
            fixture.query(REQUEST);
            fixture.pin(REQUEST + 1);
            service.verify(() -> OnDemandBlockContainers.queryPin(fixture.player, menuId));
            service.verify(() -> OnDemandBlockContainers.setPin(fixture.player, menuId, TOKEN, true));
            verify(fixture.context, never()).reply(any());
        }
    }

    private static final class TestMenu {
        final ServerPlayer player = mock(ServerPlayer.class);
        final AbstractContainerMenu menu = mock(AbstractContainerMenu.class);
        final Level level = mock(Level.class);
        final ICommonPacketListener listener = mock(ICommonPacketListener.class);
        final IPayloadContext context = mock(IPayloadContext.class);

        TestMenu() {
            player.containerMenu = menu;
            doReturn(MenuType.CRAFTING).when(menu).getType();
            when(player.getUUID()).thenReturn(UUID.randomUUID());
            when(player.level()).thenReturn(level);
            when(context.player()).thenReturn(player);
            when(context.listener()).thenReturn(listener);
            when(listener.hasChannel(ContainerDemandStatePacket.ID)).thenReturn(true);
            when(listener.hasChannel(ContainerMenuInfoPacket.TYPE.id())).thenReturn(true);
            doAnswer(invocation -> {
                invocation.<Runnable>getArgument(0).run();
                return CompletableFuture.completedFuture(null);
            }).when(context).enqueueWork(any(Runnable.class));
            time(100);
        }

        void time(long tick) {
            when(level.getGameTime()).thenReturn(tick);
        }

        void info(long requestId) {
            ContainerMenuInfoRequestPacket.handle(new ContainerMenuInfoRequestPacket(menu.containerId, requestId), context);
        }

        void query(long requestId) {
            ContainerDemandQueryPacket.handle(new ContainerDemandQueryPacket(menu.containerId, requestId), context);
        }

        void pin(long requestId) {
            ContainerDemandPinPacket.handle(new ContainerDemandPinPacket(menu.containerId, requestId, TOKEN, true), context);
        }
    }

    private static <T> void assertRoundTrip(StreamCodec<FriendlyByteBuf, T> codec, T packet) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            codec.encode(buffer, packet);
            assertEquals(packet, codec.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }
}
