package com.qiqi.li.network;

import com.qiqi.li.living.util.StaticCacheRegistry;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 服务端主线程上的每玩家请求窗口；各类请求独立计时。 */
enum ContainerRequestWindow {
    MENU_INFO(10),
    DEMAND_QUERY(10),
    DEMAND_PIN(2);

    private final int ticks;
    private final Map<UUID, Long> lastRequest = new HashMap<>();

    static {
        StaticCacheRegistry.onServerStop(server -> {
            for (var window : values()) window.lastRequest.clear();
        });
    }

    ContainerRequestWindow(int ticks) {
        this.ticks = ticks;
    }

    boolean allow(UUID playerId, long now) {
        Long last = lastRequest.get(playerId);
        if (last != null && now >= last && now - last < ticks) return false;
        lastRequest.put(playerId, now);
        return true;
    }

    static void removePlayer(UUID playerId) {
        for (var window : values()) window.lastRequest.remove(playerId);
    }
}
