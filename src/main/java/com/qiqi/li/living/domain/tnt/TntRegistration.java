package com.qiqi.li.living.domain.tnt;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.function.LivingFlintAndSteelFunction;
import com.qiqi.li.living.interaction.InteractionRegistry;
import com.qiqi.li.living.runtime.RuntimeSegmentRegistry;

/**
 * 活TNT 域注册入口 —— 见 {@code RedstoneRegistration} 的类注释了解为何有这个类（A1）。
 *
 * <p><b>跨领域规则的归属</b>：点燃是「活TNT × 活打火石」两个物品的合作，
 * 归属选 TNT 域 —— TNT 是被作用的一方、也是本规则的意义所在；
 * 打火石只是纯触发器（无 tick 逻辑，见 {@link LivingFlintAndSteelFunction}）。
 */
public final class TntRegistration {

    private TntRegistration() {}

    public static void register() {
        // ── 功能 ──
        LivingItemManager.registerFunction(new LivingTntFunction());
        LivingItemManager.registerFunction(new LivingFlintAndSteelFunction());

        // ── 交互：活打火石右键活TNT点燃（及反向）──
        // 规则（谁触发谁）在 interaction_rules.json（D2 全迁）；这里只注册行为（handler）。
        InteractionRegistry.registerHandler("ignite", new IgniteHandler());
        InteractionRegistry.registerHandler("ignite_carried", new IgniteCarriedHandler());

        // ── 遥测片段：tooltip 显示容器当量 / 模式 / 预计引信 ──
        // ⚠️ 必须登记：L4 发包时按 id 查 codec（RuntimeSegmentRegistry.byId），漏登记则该段发不出去。
        RuntimeSegmentRegistry.register(TntSegment.INSTANCE);

        // 注：static 缓存清理已改由缓存类**自己**登记（2026-10-12）——
        // 见 ExplosionLedger 的静态块与 StaticCacheRegistry 类注释
    }
}
