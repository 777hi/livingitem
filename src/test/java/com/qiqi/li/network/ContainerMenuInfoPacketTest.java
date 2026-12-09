package com.qiqi.li.network;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.qiqi.li.living.container.*;
import com.qiqi.li.living.util.StaticCacheRegistry;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

class ContainerMenuInfoPacketTest {
    private ContainerMenuInfoPacket roundTrip(ContainerMenuInfoPacket value) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ContainerMenuInfoPacket.STREAM_CODEC.encode(buf, value);
            return ContainerMenuInfoPacket.STREAM_CODEC.decode(buf);
        } finally { buf.release(); }
    }
    @Test void availableInfo_roundTripsAllKindsAndSources() {
        for (var kind : ContainerKind.values()) for (var source : ContainerLayout.Source.values()) {
            var info = new ContainerMenuInfo(ContainerMenuInfo.Status.AVAILABLE, kind, 30,
                new ContainerLayout(5, source), "test:container");
            var packet = new ContainerMenuInfoPacket(4, 123L, info);
            assertEquals(packet, roundTrip(packet));
        }
    }
    @Test void unavailableAndNonHost_roundTripSeparately() {
        assertEquals(ContainerMenuInfo.UNAVAILABLE, roundTrip(new ContainerMenuInfoPacket(1, 2, ContainerMenuInfo.UNAVAILABLE)).info());
        assertEquals(ContainerMenuInfo.NON_HOST, roundTrip(new ContainerMenuInfoPacket(1, 2, ContainerMenuInfo.NON_HOST)).info());
    }
    @Test void request_roundTripsCorrelation() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var packet = new ContainerMenuInfoRequestPacket(4, 987L);
            ContainerMenuInfoRequestPacket.STREAM_CODEC.encode(buf, packet);
            assertEquals(packet, ContainerMenuInfoRequestPacket.STREAM_CODEC.decode(buf));
        } finally { buf.release(); }
    }
    @Test void requests_areRateLimitedPerPlayer() {
        var player = UUID.randomUUID();
        assertTrue(ContainerMenuInfoRequestPacket.allowRequest(player, 100));
        assertFalse(ContainerMenuInfoRequestPacket.allowRequest(player, 109));
        assertTrue(ContainerMenuInfoRequestPacket.allowRequest(player, 110));
        assertTrue(ContainerMenuInfoRequestPacket.allowRequest(UUID.randomUUID(), 100));
        assertTrue(ContainerMenuInfoRequestPacket.allowRequest(player, 1));
        assertFalse(ContainerMenuInfoRequestPacket.allowRequest(player, 2));
    }
    @Test void requestForOldMenu_isIgnoredBeforeResolution() {
        var player = mock(ServerPlayer.class);
        var menu = mock(AbstractContainerMenu.class);
        player.containerMenu = menu;
        var context = context(player, true);
        ContainerMenuInfoRequestPacket.handle(new ContainerMenuInfoRequestPacket(menu.containerId + 1, 1), context);
        verify(context, never()).reply(any());
        verify(player, never()).level();
        verifyNoInteractions(menu);
    }
    @Test void requestWithoutReplyChannel_isIgnoredBeforeThrottling() {
        var player = mock(ServerPlayer.class);
        var menu = mock(AbstractContainerMenu.class);
        player.containerMenu = menu;
        var context = context(player, false);
        ContainerMenuInfoRequestPacket.handle(new ContainerMenuInfoRequestPacket(menu.containerId, 1), context);
        verify(context, never()).reply(any());
        verify(player, never()).level();
        verifyNoInteractions(menu);
    }
    @Test void logout_releasesAllRequestWindowsForThatPlayer() {
        var id = UUID.randomUUID();
        var other = UUID.randomUUID();
        var player = mock(ServerPlayer.class);
        when(player.getUUID()).thenReturn(id);
        assertTrue(ContainerMenuInfoRequestPacket.allowRequest(id, 100));
        for (var window : ContainerRequestWindow.values()) assertTrue(window.allow(other, 100));
        assertTrue(ContainerRequestWindow.DEMAND_QUERY.allow(id, 100));
        assertTrue(ContainerRequestWindow.DEMAND_PIN.allow(id, 100));
        ContainerMenuInfoRequestPacket.onPlayerLogout(new PlayerLoggedOutEvent(player));
        for (var window : ContainerRequestWindow.values()) {
            assertTrue(window.allow(id, 101));
            assertFalse(window.allow(other, 101));
        }
    }

    @Test void serverStop_releasesAllRequestWindows() {
        var id = UUID.randomUUID();
        for (var window : ContainerRequestWindow.values()) assertTrue(window.allow(id, 100));
        StaticCacheRegistry.runServer(mock(MinecraftServer.class));
        for (var window : ContainerRequestWindow.values()) assertTrue(window.allow(id, 101));
    }

    @Test void validCurrentMenu_requestRepliesWithCorrelatedInfo() {
        var player = mock(ServerPlayer.class);
        var menu = mock(AbstractContainerMenu.class);
        player.containerMenu = menu;
        doReturn(MenuType.CRAFTING).when(menu).getType();
        withGameTime(player);
        var context = context(player, true);
        ContainerMenuInfoRequestPacket.handle(new ContainerMenuInfoRequestPacket(menu.containerId, 42), context);
        verify(context).reply(new ContainerMenuInfoPacket(menu.containerId, 42, ContainerMenuInfo.NON_HOST));
    }

    @Test void replacementMenuWithSameId_dropsResolvedInfo() {
        var player = mock(ServerPlayer.class);
        var menu = mock(AbstractContainerMenu.class);
        var replacement = mock(AbstractContainerMenu.class);
        player.containerMenu = menu;
        doAnswer(invocation -> {
            player.containerMenu = replacement;
            return MenuType.CRAFTING;
        }).when(menu).getType();
        withGameTime(player);
        var context = context(player, true);
        assertEquals(menu.containerId, replacement.containerId);
        ContainerMenuInfoRequestPacket.handle(new ContainerMenuInfoRequestPacket(menu.containerId, 42), context);
        verify(menu).getType();
        verify(context, never()).reply(any());
    }

    @Test void invalidGeometry_rejectedAndPartialRowRoundedUp() {
        assertThrows(IllegalArgumentException.class, () -> new ContainerLayout(0, ContainerLayout.Source.FIXED));
        var info = new ContainerMenuInfo(ContainerMenuInfo.Status.AVAILABLE, ContainerKind.WORLD_BLOCK,
            10, new ContainerLayout(3, ContainerLayout.Source.RULE), "");
        assertEquals(4, info.rows());
    }

    private static void withGameTime(ServerPlayer player) {
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        var level = mock(Level.class);
        when(player.level()).thenReturn(level);
        when(level.getGameTime()).thenReturn(100L);
    }

    private static IPayloadContext context(ServerPlayer player, boolean canReply) {
        var context = mock(IPayloadContext.class);
        var listener = mock(ICommonPacketListener.class);
        when(context.player()).thenReturn(player);
        when(context.listener()).thenReturn(listener);
        when(listener.hasChannel(ContainerMenuInfoPacket.TYPE.id())).thenReturn(canReply);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return CompletableFuture.completedFuture(null);
        }).when(context).enqueueWork(any(Runnable.class));
        return context;
    }
}
