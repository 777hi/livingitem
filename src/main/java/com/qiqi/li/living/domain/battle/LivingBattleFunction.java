package com.qiqi.li.living.domain.battle;

import java.util.List;
import java.util.Map;

import com.qiqi.li.living.api.HasContainerData;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.ContainerLivingItemHandler;
import com.qiqi.li.living.container.TickContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 战局编排（HasContainerData，prio 5）—— 自维持、唯一驱动点。
 *
 * <p>⚠️ 当前<b>未接线</b>：注册挂点已从启动链路摘除，本功能不参与 tick，发版不生效；
 * 保留作纯数据骨架，启用时在 {@code BattleRegistration} 恢复注册。</p>
 *
 * <p>纯数据路线：战局状态挂容器级数据，不生成世界实体、不建场地。
 * tick 链：廉价 no-op 门（无战局数据立即 return）→ 瓶在场判定 → 伤害账本结算。
 * 波次机、单位记录与近战原型在 M0/M1 补入。</p>
 *
 * <p>⚠️ 自维持函数对每个被处理的容器每 tick 调用 ⇒ 首行必须是廉价门
 * （活流体 {@code fluidData.isEmpty()} 同款）。</p>
 */
public class LivingBattleFunction implements LivingItemFunction, HasContainerData {

    // 不依赖容器网格：布局未知时照常运行。
    @Override public boolean requiresLayout() { return false; }

    public static final String ID = "living_battle";

    @Override
    public boolean canApply(ItemStack stack) {
        return false;
    }

    @Override
    public String getFunctionId() {
        return ID;
    }

    /**
     * 两阶段自维持：注册期（ctx == null）声明候选；每拍回答「此容器是否有战局」。
     * 只 peek 不创建。
     */
    @Override
    public boolean shouldTickWithoutOwnItems(ContainerContext ctx) {
        if (ctx == null) return true;
        BattleArenaData data = ContainerLivingItemHandler.peekExistingContainerData(ctx, BattleArenaData.KEY);
        return data != null && !data.isEmpty();
    }

    /** 容器级数据顺序：5 = 最后（独立编排，不依赖其它容器级数据）。 */
    @Override
    public int getPriority() {
        return 5;
    }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext container, TickContext tick, Level level) {
        // no-op：纯容器级逻辑，只走自维持通道
    }

    @Override
    public void tickContainerData(List<SlotEntry> entries, ContainerContext ctx, TickContext tick) {
        // 激活边界：玩家背包 / 实体容器 / 掉落物（getBlockPos == null）= 暂停保进度，不建场
        if (ctx.getBlockPos() == null) return;

        ItemStack bottle = findBottle(ctx);
        BattleArenaData data = tick.data(BattleArenaData.KEY);

        if (bottle == null) {
            // 瓶消失（被吃光 / 移走 / 取消活化）⇒ 清场（进度随瓶走，账随瓶亡）
            if (data != null && !data.isEmpty()) {
                BattleEventFeed.clear(data.battleKey());
                data.reset();
            }
            return;
        }
        if (data == null || data.isEmpty()) {
            data = initFromBottle(ctx, bottle);
            if (data == null) return;
        }

        drainDamage(data, ctx);
    }

    /** 瓶驱动建局：进度读瓶（迁移 = 从进度继续）· 建局清零棋子旧战损。 */
    private static BattleArenaData initFromBottle(ContainerContext ctx, ItemStack bottle) {
        String key = ctx.getCacheKey();
        if (key == null) return null;
        int wave = BattleComponents.BattleProgress.of(bottle).wave();

        BattleArenaData data = ctx.getOrCreateContainerData(BattleArenaData.KEY);
        data.configure(key, wave);
        sweepDamage(ctx);
        BattleEventFeed.clear(key);
        return data;
    }

    /**
     * 回向：结算账本伤害 → 组件累加 / 掉层 / 吃光消失。
     * 伤害跨拍聚合在 {@link BattleDamageLedger}，同拍多源同槽只结算一次。
     */
    private static void drainDamage(BattleArenaData data, ContainerContext ctx) {
        for (Map.Entry<Integer, Float> entry : BattleDamageLedger.drain(data.battleKey()).entrySet()) {
            int slot = entry.getKey();
            ItemStack stack = ctx.getItem(slot);
            if (stack.isEmpty() || !LivingItemManager.isLivingItem(stack)) continue;

            int perPiece = BattleMath.perPiece(stack);
            var outcome = BattleMath.applyDamage(perPiece, stack.getCount(),
                BattleComponents.BattleDamage.of(stack), Math.round(entry.getValue()));
            if (outcome.destroyed()) {
                ctx.consume(slot, stack.getCount());   // 棋子被吃光：物品真实消失
                BattleEventFeed.offer(data.battleKey(),
                    new BattleEvent(BattleEvent.Type.PIECE_LOST, slot));
                continue;
            }
            if (outcome.layersLost() > 0) {
                ctx.consume(slot, outcome.layersLost());   // 掉层：count−1
                stack = ctx.getItem(slot);
                if (stack.isEmpty()) continue;
            }
            if (outcome.newLayerDamage() != BattleComponents.BattleDamage.of(stack)) {
                ItemStack after = stack.copy();
                after.set(BattleComponents.BATTLE_DAMAGE.get(),
                    new BattleComponents.BattleDamage(outcome.newLayerDamage()));
                ctx.commitItemComponents(slot, stack, after);
            }
        }
    }

    /**
     * 战局边界清零：剥离全容器活物品上的战损组件（建局 / 清场三处调用；
     * 取消活化残留为哑组件，无行为，alpha 可容忍）。
     */
    public static void sweepDamage(ContainerContext ctx) {
        for (int i = 0; i < ctx.getSize(); i++) {
            ItemStack stack = ctx.getItem(i);
            if (stack.isEmpty() || !LivingItemManager.isLivingItem(stack)) continue;
            if (BattleComponents.BattleDamage.of(stack) == 0) continue;
            ItemStack after = stack.copy();
            after.remove(BattleComponents.BATTLE_DAMAGE.get());
            ctx.commitItemComponents(i, stack, after);
        }
    }

    // ⚠️ M1 起：findBottle 需改为取全部活化瓶（D-battle-09 共享 wave / killed、
    // total / 最高 amplifier 采样），当前骨架先取第一枚。
    private static ItemStack findBottle(ContainerContext ctx) {
        for (int i = 0; i < ctx.getSize(); i++) {
            ItemStack stack = ctx.getItem(i);
            if (!stack.isEmpty() && stack.is(net.minecraft.world.item.Items.OMINOUS_BOTTLE)
                && LivingItemManager.isLivingItem(stack)) {
                return stack;
            }
        }
        return null;
    }
}
