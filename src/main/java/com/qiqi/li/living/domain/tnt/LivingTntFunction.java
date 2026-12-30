package com.qiqi.li.living.domain.tnt;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.domain.tnt.ExplosionData;
import com.qiqi.li.living.domain.tnt.LivingTntData;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.runtime.LivingItemClientCache;
import com.qiqi.li.living.runtime.RuntimeSegments;

/**
 * 活 TNT 的功能实现。
 *
 * <p>每 tick 检测所在槽位的红石信号：收到信号即点燃并启动引信倒计时，归零时经
 * {@link ExplosionComponent#ignite} 触发爆炸；同时维持红石账本以放行红石层的驱动守卫（容器里只有活 TNT 时也是如此）。</p>
 */
public class LivingTntFunction implements LivingItemFunction {

    // 不依赖容器网格：布局未知时照常运行。
    @Override public boolean requiresLayout() { return false; }

    public static final String ID = "living_tnt";

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.is(Items.TNT) && LivingItemManager.isLivingItem(stack);
    }

    @Override
    public boolean supportsDroppedItem() {
        // 爆炸点走 ContainerAnchor.AtEntity ⇒ 炸在原地（见 ExplosionComponent#ignite）
        return true;
    }

    @Override
    public String getFunctionId() { return ID; }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
        if (level.isClientSide) return;

        // 确保红石账本存在 —— ⚠️ **这行不是冗余代码，别删**：
        // 红石层的驱动守卫（LivingRedstoneFunction.tickContainerData）以「账本已存在」为放行判据之一，
    // 容器里只有活 TNT 时正是靠这行让守卫放行（见 {@code docs/tech/living-redstone-tech.md}）。
        // （2026-10-08 计划 ⑤：getSensor 内部即「取或创建账本」，故改走端口 ——
        //  这样 TNT 不必 import redstone 领域，中继由 TickContext 承担。）
        tick.getSensor(context);
        int size = context.getSize();

        // 容器级当量：tooltip 的本槽读数与 ignite 的威力共用同一份算法（countLivingTnt）。
        // 每 tick 算一次，下面给每个活 TNT 槽写同一份快照。
        long totalTnt = ExplosionComponent.countLivingTnt(context);
        TntSegment.TntRuntime tntRuntime = totalTnt <= 0 ? null
            : new TntSegment.TntRuntime(totalTnt,
                ExplosionComponent.modeFor(totalTnt).ordinal(),
                ExplosionComponent.fuseTicksFor(totalTnt),
                ExplosionComponent.radiusFor(totalTnt, ExplosionComponent.DEFAULT_BASE_RADIUS),
                ExplosionComponent.exceedsExplosionLimit(totalTnt));

        for (SlotEntry entry : entries) {
            int slot = entry.slotIndex();
            if (slot < 0 || slot >= size) continue;

            ItemStack stack = entry.stack();

            // 遥测：容器里有活 TNT 时，每个活 TNT 槽都写同一份聚合快照 ⇒
            // hover 任意一块都能看到同一个容器总量（客户端按物理槽查，见 ContainerRuntimeCache）。
            if (tntRuntime != null) {
                ContainerRuntimeCache.update(context, slot,
                    RuntimeSegments.EMPTY.with(TntSegment.INSTANCE, tntRuntime));
            }

            LivingTntData data = LivingTntData.of(stack);
            ExplosionData explosion = data.explosion();

            if (!explosion.ignited()) {
                int signal = tick.getSensor(context).maxSensedSignal(slot);
                if (signal > 0) {
                    // 引信按「点火瞬间的容器当量」锁定（与 tooltip 的预计引信同源同算法）。
                    // 之后补料不回算 —— 由 !ignited 守卫保证。
                    explosion = explosion.ignite(ExplosionComponent.fuseTicksFor(totalTnt));
                    LivingTntData.set(stack, data.withExplosion(explosion));
                    // 与引信递减走同一条「改了就写回」规则（见下方长注释）
                    context.setItem(slot, stack);
                    context.syncSlotToClients(slot, stack);
                }
                continue;
            }

            explosion = explosion.tick();

            if (explosion.isExploded()) {
                if (ExplosionComponent.ignite(context, level)) {
                    // ⚠️ 消耗由 ignite 完成 —— 它把容器里**所有**活 TNT 槽位写成 EMPTY。
                    // 所以这里**必须直接结束**，绝不能往下走到写回：
                    //   · 写回 `stack` 会把刚清掉的槽位用本地栈填回去 ⇒ 「炸了但 TNT 还在」
                    //     （2026-10-23 真机实录）；
                    //   · 也不能只 continue 到下一个条目 —— `entries` 是 tick 前的快照，
                    //     其余条目的槽位同样已被 ignite 清空，写回会把它们一起复活。
                    return;
                }
                // 引爆不了（无可用锚点 / 当量超过最大爆炸上限）⇒ **熄灭**：清零 ignited / fuseTimer，变回未点燃的活 TNT。
                // 不保留「待爆」态 —— 否则挪到有锚点处会不点自爆（2026-10-28 用户定）。
                // 熄灭后若所在槽位仍有红石信号，下一 tick 会按正常入口重新点火（引信重头烧）。
                if (context.getItem(slot).isEmpty()) {
                    // ignite 的另一条早退路径（计数异常）不会清空槽位；真被清空则说明物品已不在，
                    // 任何写回都会把它复活 ⇒ 直接结束。
                    return;
                }
                LivingTntData.set(stack, data.withExplosion(ExplosionData.DEFAULT));
                context.setItem(slot, stack);
                context.syncSlotToClients(slot, stack);
                continue;
            }

            LivingTntData.set(stack, data.withExplosion(explosion));

            // ⚠️ 必须**显式写回**，不能只靠「getItem 返回的栈是活引用」：
            // NBT 背书的容器（第三方 item handler）里就地改组件不会触发它自己的保存钩子，
            // 而本函数的修改（引信递减）是唯一的数据来源。工具类早已这么做（writeBack），
            // TNT 此前漏了（2026-10-23 普查）。
            context.setItem(slot, stack);
            context.syncSlotToClients(slot, stack);
        }
    }

    @Override
    public void addToTooltip(Item.TooltipContext context,
                             Consumer<Component> tooltipAdder,
                             TooltipFlag flag,
                             ItemStack stack) {
        LivingTntData data = LivingTntData.of(stack);
        ExplosionData explosion = data.explosion();

        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.status"));

        // 容器当量 / 模式 / 预计引信：服务端遥测（客户端不自算，见 TNT tech §2「同源」）。
        TntSegment.TntRuntime runtime =
            LivingItemClientCache.getCurrentTooltipData().get(TntSegment.INSTANCE);

        // 当量 + 模式：两个状态都显示（当量按爆炸瞬间的实时值，见 §0 规则 4）。
        boolean hasRuntime = runtime != null && runtime.totalTnt() > 0;
        if (hasRuntime) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.amount",
                runtime.totalTnt()));
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.mode",
                Component.translatable(modeKey(runtime.mode()))));
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.diameter",
                formatBlocks(runtime.radius() * 2.0)));
            if (runtime.overLimit()) {
                tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.over_limit")
                    .withStyle(net.minecraft.ChatFormatting.RED));
            }
        }

        if (explosion.ignited()) {
            // 已点燃：引信是「点燃瞬间锁定」的 ⇒ 只显示剩余，绝不显示「预计」
            //（点燃后补料会让当量涨，但引信不会变长，显示预计就是假话）。
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.fuse_remaining",
                    formatFuse(explosion.fuseTimer()))
                .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD));
        } else if (hasRuntime) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.tnt.fuse_expected",
                formatFuse(runtime.expectedFuse())));
        } else {
            // 无遥测（未被 tick 的容器 / 掉落物）：退回静态文本，不编造数值。
            tooltipAdder.accept(Component.literal("TNT")
                .withStyle(net.minecraft.ChatFormatting.RED));
        }
    }

    /** 模式序数 → i18n 键。序数来自 {@link ExplosionParams.Mode}（NORMAL / HIGH_YIELD / SUPER）。 */
    private static String modeKey(int ordinal) {
        return switch (ordinal) {
            case 0 -> "tooltip.livingitem.tnt.mode.normal";
            case 1 -> "tooltip.livingitem.tnt.mode.high_yield";
            default -> "tooltip.livingitem.tnt.mode.super";
        };
    }

    /**
     * 格数 → 可读文本。小范围给整数格，大范围用「千格 / 万格」，避免一眼数不清位数。
     */
    private static String formatBlocks(double blocks) {
        if (blocks < 1000.0) return String.format(java.util.Locale.ROOT, "%.0f 格", blocks);
        if (blocks < 100_000.0) {
            return String.format(java.util.Locale.ROOT, "%.1f 千格", blocks / 1000.0);
        }
        return String.format(java.util.Locale.ROOT, "%.1f 万格", blocks / 10_000.0);
    }

    /**
     * 引信 tick → 可读时长。长引信需要「分 / 小时 / 天」，不能只显示裸 tick 数。
     *
     * <p>取 1 位小数：{@code 80 → "4.0 秒"}、{@code 1235 → "61.8 秒"}（3456 颗的落点）。</p>
     */
    private static String formatFuse(int ticks) {
        double seconds = ticks / 20.0;
        if (seconds < 60.0) return String.format(java.util.Locale.ROOT, "%.1f 秒", seconds);
        double minutes = seconds / 60.0;
        if (minutes < 60.0) return String.format(java.util.Locale.ROOT, "%.1f 分", minutes);
        double hours = minutes / 60.0;
        if (hours < 24.0) return String.format(java.util.Locale.ROOT, "%.1f 小时", hours);
        return String.format(java.util.Locale.ROOT, "%.1f 天", hours / 24.0);
    }

    @Override
    public Set<DataComponentType<?>> getOwnedComponentTypes() {
        return Set.of(TntComponents.LIVING_TNT_DATA.value());
    }

    @Override
    public Set<DataComponentType<?>> getIgnoredComponentTypes() {
        return Set.of();
    }

    public static boolean isFuseActive(ItemStack stack) {
        return LivingTntData.of(stack).explosion().ignited();
    }

    public static int getFuseTimer(ItemStack stack) {
        ExplosionData e = LivingTntData.of(stack).explosion();
        return e.ignited() ? e.fuseTimer() : -1;
    }

}