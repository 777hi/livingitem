package com.qiqi.li.living.domain.stalk;

import com.qiqi.li.living.api.LivingItemManager;

/**
 * 柱形作物生长领域注册入口。
 */
public final class StalkRegistration {

    private StalkRegistration() {}

    public static void register() {
        LivingItemManager.registerFunction(new LivingStalkFunction());
    }
}
