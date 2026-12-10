package com.qiqi.li.client.gui;

import java.util.concurrent.atomic.AtomicLong;

import javax.annotation.Nullable;

import com.qiqi.li.network.ContainerPassiveScanQueryPacket;
import com.qiqi.li.network.ContainerPassiveScanStatePacket;

/** 活按钮的只读扫描状态会话：只收本菜单最新请求的回包，悬停时每秒刷新。 */
final class PassiveScanSession {
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final long REFRESH_MILLIS = 1000;
    private static final long TIMEOUT_MILLIS = 5000;

    private final int menuId;
    private long lastRequest = -1L;
    private long pendingRequest;
    private long lastReplyAt = -1L;
    private @Nullable ContainerPassiveScanStatePacket state;

    PassiveScanSession(int menuId) {
        this.menuId = menuId;
    }

    @Nullable
    ContainerPassiveScanQueryPacket request(long now, boolean hovered) {
        expire(now);
        if (!hovered || pendingRequest != 0
                || (lastRequest != -1L && now - lastRequest < REFRESH_MILLIS)) return null;
        return new ContainerPassiveScanQueryPacket(menuId, begin(now));
    }

    void accept(ContainerPassiveScanStatePacket reply) {
        if (pendingRequest != 0 && reply.menuId() == menuId && reply.requestId() == pendingRequest) {
            state = reply;
            pendingRequest = 0;
            lastReplyAt = System.currentTimeMillis();
        }
    }

    @Nullable
    ContainerPassiveScanStatePacket state() {
        return state;
    }

    private long begin(long now) {
        lastRequest = now;
        return pendingRequest = SEQUENCE.incrementAndGet();
    }

    private void expire(long now) {
        if (state != null && now - lastReplyAt > TIMEOUT_MILLIS) {
            state = null;
        }
        if (pendingRequest != 0 && now - lastRequest > TIMEOUT_MILLIS) {
            pendingRequest = 0;
        }
    }
}
