package com.qiqi.li.living.compat.sophisticated;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import com.qiqi.li.living.container.LidOpeners;
import com.qiqi.li.logging.ModLog;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 精妙存储箱子的开盖器。
 *
 * <p>它的方块实体自管 {@code ChestLidController}：不实现原版 {@link LidBlockEntity}，
 * 方块也不响应原版 {@code blockEvent}；开盖走 {@code setShouldBeOpen} + 自有
 * {@code StorageOpennessPayload}（客户端据此设置盖子控制器）。反射失败只记一次日志，
 * 开盖降级（光束 / buff 不受影响）。</p>
 */
public final class SophisticatedLidOpener implements LidOpeners.Opener {

    private static final String CHEST_BE = "net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity";
    private static final String OPENNESS_PAYLOAD =
        "net.p3pp3rf1y.sophisticatedstorage.network.StorageOpennessPayload";

    private static Method setShouldBeOpen;
    private static Constructor<?> payloadConstructor;
    private static boolean reflectionFailed;

    @Override
    public boolean isLidded(BlockEntity be) {
        return be != null && CHEST_BE.equals(be.getClass().getName());
    }

    @Override
    public void setOpen(ServerLevel level, BlockPos pos, boolean open) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!isLidded(be)) return;
        applyOpenState(be, open);
        sendOpenness(level, pos, open);
    }

    private static void applyOpenState(BlockEntity be, boolean open) {
        try {
            Method method = setShouldBeOpen;
            if (method == null) {
                method = be.getClass().getMethod("setShouldBeOpen", boolean.class);
                setShouldBeOpen = method;
            }
            method.invoke(be, open);
        } catch (ReflectiveOperationException | RuntimeException e) {
            failOnce("setShouldBeOpen", e);
        }
    }

    private static void sendOpenness(ServerLevel level, BlockPos pos, boolean open) {
        try {
            Constructor<?> constructor = payloadConstructor;
            if (constructor == null) {
                constructor = Class.forName(OPENNESS_PAYLOAD).getConstructor(BlockPos.class, boolean.class);
                payloadConstructor = constructor;
            }
            Object payload = constructor.newInstance(pos.immutable(), open);
            if (payload instanceof CustomPacketPayload packet) {
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos), packet);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            failOnce("StorageOpennessPayload", e);
        }
    }

    private static void failOnce(String what, Exception e) {
        if (reflectionFailed) return;
        reflectionFailed = true;
        ModLog.CONTAINER.warn("[SophisticatedStorage] 开盖反射失败（{}），精妙箱子里的活信标开盖降级：{}",
            what, e.toString());
    }
}
