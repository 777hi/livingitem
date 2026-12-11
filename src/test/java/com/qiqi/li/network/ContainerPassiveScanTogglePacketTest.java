package com.qiqi.li.network;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;

import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** 被动扫描切换包：主动扫描全覆盖时必须早退，不登记、不写附件。 */
class ContainerPassiveScanTogglePacketTest {

    @AfterEach
    void resetConfig() {
        setScanBlockContainers(true);
    }

    @Test
    void activeScan_rejectsWithoutDelegatingToDemand() {
        setScanBlockContainers(true);
        ServerPlayer player = mock(ServerPlayer.class);
        IPayloadContext context = context(player);

        try (MockedStatic<OnDemandBlockContainers> demand = mockStatic(OnDemandBlockContainers.class)) {
            ContainerPassiveScanTogglePacket.handle(ContainerPassiveScanTogglePacket.INSTANCE, context);

            demand.verify(() -> OnDemandBlockContainers.togglePassiveScanLookedAt(any()), never());
            verify(player).displayClientMessage(any(Component.class), anyBoolean());
        }
    }

    @Test
    void onDemand_delegatesToLookedAtToggle() {
        setScanBlockContainers(false);
        ServerPlayer player = mock(ServerPlayer.class);
        IPayloadContext context = context(player);

        try (MockedStatic<OnDemandBlockContainers> demand = mockStatic(OnDemandBlockContainers.class)) {
            ContainerPassiveScanTogglePacket.handle(ContainerPassiveScanTogglePacket.INSTANCE, context);

            demand.verify(() -> OnDemandBlockContainers.togglePassiveScanLookedAt(player));
            verify(player, never()).displayClientMessage(any(Component.class), anyBoolean());
        }
    }

    private static IPayloadContext context(ServerPlayer player) {
        IPayloadContext context = mock(IPayloadContext.class);
        when(context.player()).thenReturn(player);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return CompletableFuture.completedFuture(null);
        }).when(context).enqueueWork(any(Runnable.class));
        return context;
    }

    /** 配置开关靠反射翻静态字段，与 BeaconHostDispatchTest 同款做法。 */
    private static void setScanBlockContainers(boolean value) {
        try {
            Field field = GameplayConfig.class.getDeclaredField("scanBlockContainers");
            field.setAccessible(true);
            field.set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("无法设置 GameplayConfig.scanBlockContainers", e);
        }
    }
}
