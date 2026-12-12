package com.qiqi.li.living.domain.prick;

import com.qiqi.li.living.api.LivingItemManager;

/**
 * 仙人掌尖刺领域注册入口。
 */
public final class PrickRegistration {

    private PrickRegistration() {}

    public static void register() {
        LivingItemManager.registerFunction(new LivingPrickFunction());
    }
}
