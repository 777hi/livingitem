package com.qiqi.li.living.domain.battle;

import com.qiqi.li.living.api.LivingItemManager;

/**
 * 战局领域注册入口（挂点见 {@code LivingItem#commonSetup}）。
 *
 * <p>⚠️ 当前<b>未接线</b>：本类的 {@link #register()} 已从启动链路摘除，不参与启动；
 * 保留作纯数据骨架，启用时在 {@code LivingItem} 恢复调用。</p>
 *
 * <p>⚠️ 本类只放 {@code LivingItemManager.registerFunction}（check_layers R4）。</p>
 */
public final class BattleRegistration {

    private BattleRegistration() {}

    public static void register() {
        LivingItemManager.registerFunction(new LivingBottleFunction());
        LivingItemManager.registerFunction(new LivingBattleFunction());
    }
}
