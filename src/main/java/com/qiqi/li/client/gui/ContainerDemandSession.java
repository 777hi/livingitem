package com.qiqi.li.client.gui;

import com.qiqi.li.network.ContainerDemandPinPacket;
import com.qiqi.li.network.ContainerDemandQueryPacket;
import com.qiqi.li.network.ContainerDemandStatePacket;

import javax.annotation.Nullable;
import java.util.concurrent.atomic.AtomicLong;

/** 每个按钮独占的固定状态；只接收本菜单最新请求的回包，请求编号跨按钮实例不复用。 */
final class ContainerDemandSession {
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final long REFRESH_MILLIS = 1000;
    private static final long REPLY_TIMEOUT_MILLIS = 5000;

    private final int menuId;
    private long lastRequest = Long.MIN_VALUE;
    private long pendingRequest;
    private boolean pendingPin;
    private boolean unavailable;
    private @Nullable ContainerDemandStatePacket state;

    ContainerDemandSession(int menuId) {
        this.menuId = menuId;
    }

    @Nullable ContainerDemandQueryPacket request(long now, boolean hovered) {
        expire(now);
        if (unavailable || pendingRequest != 0 || (lastRequest != Long.MIN_VALUE
                && (!hovered || now - lastRequest < REFRESH_MILLIS))) return null;
        return new ContainerDemandQueryPacket(menuId, begin(now));
    }

    @Nullable ContainerDemandPinPacket toggle(long now) {
        expire(now);
        if (state == null || !state.canPin() || pendingPin) return null;
        pendingPin = true;
        return new ContainerDemandPinPacket(menuId, begin(now), state.token(), !state.pinned());
    }

    void accept(ContainerDemandStatePacket reply) {
        if (pendingRequest != 0 && reply.menuId() == menuId && reply.requestId() == pendingRequest) {
            unavailable = reply.isUnavailable();
            state = unavailable ? null : reply;
            pendingRequest = 0;
            pendingPin = false;
        }
    }

    @Nullable ContainerDemandStatePacket state() { return state; }

    private long begin(long now) {
        lastRequest = now;
        return pendingRequest = SEQUENCE.incrementAndGet();
    }

    private void expire(long now) {
        if (pendingRequest != 0 && now - lastRequest >= REPLY_TIMEOUT_MILLIS) {
            pendingRequest = 0;
            pendingPin = false;
            state = null;
        }
    }
}
