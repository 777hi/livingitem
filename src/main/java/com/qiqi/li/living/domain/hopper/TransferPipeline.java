package com.qiqi.li.living.domain.hopper;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.transfer.ContainerLikeItems;
import com.qiqi.li.living.transfer.FilterData;
import com.qiqi.li.living.transfer.SlotAccessor;
import com.qiqi.li.living.transfer.SlotAccessorFactory;
import com.qiqi.li.living.transfer.SlotInteractions;
import com.qiqi.li.living.transfer.TransferTargetPolicies;
import com.qiqi.li.living.transfer.TransferTargetPolicy;
import com.qiqi.li.living.transfer.internal.ItemFilterComponent;
import com.qiqi.li.living.model.ResolvedSlots;

/**
 * 传输管道 —— 统一活漏斗的物品传输流程。
 *
 * <p>将 {@code LivingHopperFunction.executeTransfer} 和
 * {@code CrossContainerTransfer.execute} 的公共逻辑提炼为管道阶段：</p>
 *
 * <ol>
 *   <li><b>路由分发</b> —— 容器内 vs 跨容器</li>
 *   <li><b>前置检查</b> —— 空栈、活物品、过滤、级联防护</li>
 *   <li><b>目标策略接管</b> —— 委托给 {@link TransferTargetPolicies}（注册式，末影箱路由是一条策略）</li>
 *   <li><b>执行</b> —— {@link SlotAccessor#transferAmount}</li>
 * </ol>
 *
 * <p>返回 {@link TransferOutcome}：单次编排的实搬量 + 是否「一次成交即止」（交互 / 策略 HANDLED）。
 * 节拍内多批由调用方循环（见 {@code LivingHopperFunction.tick}），本类保持单次编排语义。</p>
 */
public final class TransferPipeline {

    private TransferPipeline() {}

    /**
     * 单次传输编排。
     *
     * @param stackSize 本次可用数量 —— 调用方传「本轮剩余预算」（漏斗堆叠数 − 本轮已搬累计）；
     *                  单批实搬量仍由后端 extract 契约与目标容量钳制
     */
    public static TransferOutcome execute(ContainerContext ctx, Level level,
                                   int hostSlot, int sourceSlot, int targetSlot,
                                   int stackSize,
                                   FilterData filter,
                                   ResolvedSlots resolvedSlots,
                                   DirectionTransferData dir,
                                   TickContext tick) {
        int containerSize = ctx.getSize();

        boolean sourceOutOfBounds = sourceSlot < 0 || sourceSlot >= containerSize;
        boolean targetOutOfBounds = targetSlot < 0 || targetSlot >= containerSize;

        if (sourceOutOfBounds || targetOutOfBounds) {
            return CrossContainerTransfer.execute(
                ctx, resolvedSlots, level, filter,
                stackSize, hostSlot, tick);
        }

        return executeInContainer(ctx, level, hostSlot, sourceSlot, targetSlot,
            stackSize, filter, tick);
    }

    private static TransferOutcome executeInContainer(ContainerContext ctx, Level level,
                                               int hostSlot, int sourceSlot, int targetSlot,
                                               int stackSize,
                                               FilterData filter,
                                               TickContext tick) {
        if (sourceSlot == targetSlot) return TransferOutcome.NONE;

        var transferredTargetSlots = tick.transferredTargetSlots;
        if (transferredTargetSlots != null && transferredTargetSlots.contains(sourceSlot)) {
            return TransferOutcome.NONE;
        }

        ItemStack sourceStack = ctx.getItem(sourceSlot);
        if (sourceStack.isEmpty()) return TransferOutcome.NONE;

        MinecraftServer server = level.getServer();
        if (server == null) return TransferOutcome.NONE;

        SlotAccessor source = SlotAccessorFactory.create(server, ctx, sourceSlot, filter,
            transferredTargetSlots, tick.getSnapshot());

        // 槽位交互分发（注册式，2026-09-15）：货物 + 目标槽命中某条 SlotInteraction
        // 方程 → 由该交互接管本轮传输（骨粉 → 活耕地 = 施肥；今后新增交互只注册一条，
        // 本调用点不再改动，见 SlotInteractions）。
        // 位置在活物品隔离检查之前也无妨：交互层自己先过货物准入（isEligibleCargo，
        // 活物品不作货物）——施肥是传输语义，故活骨粉（活物品）不会被漏斗施肥；
        // 目标槽是活耕地时通用插入也必然失败（SlotAccessorFactory.create 对它返回 null）。
        // canInteract 廉价筛选在前：绝大多数组合不匹配 → 连 Accessor 都不额外分配。
        // 交互不生效（含 equals 零空转）→ 不扣货不设冷却，继续走下方通用路径。
        ItemStack targetStack = ctx.getItem(targetSlot);
        if (SlotInteractions.canInteract(sourceStack, targetStack)
            && SlotInteractions.tryInteract(source, sourceStack, targetStack, level)) {
            ctx.syncSlotToClients(targetSlot, targetStack);
            ctx.syncSlotToClients(sourceSlot, sourceStack);
            return TransferOutcome.TERMINAL;   // 一次交互 = 一次传输，本轮到此为止
        }

        if (!isTransferableSource(sourceStack)) return TransferOutcome.NONE;

        if (!isStorageContainer(sourceStack)
            && !ItemFilterComponent.allows(filter, sourceStack)) return TransferOutcome.NONE;

        Container hostContainer = ContainerContext.getContainer(level, ctx.getBlockPos());
        if (hostContainer != null && !hostContainer.canTakeItem(hostContainer, sourceSlot, sourceStack)) {
            return TransferOutcome.NONE;
        }

        SlotAccessor target = SlotAccessorFactory.create(server, ctx, targetSlot, null,
            transferredTargetSlots, tick.getSnapshot());

        if (source == null || target == null) return TransferOutcome.NONE;

        int transferAmount = stackSize;

        if (hostContainer != null) {
            ItemStack simulated = source.simulateExtract(transferAmount);
            if (!simulated.isEmpty() && !hostContainer.canPlaceItem(targetSlot, simulated)) {
                return TransferOutcome.NONE;
            }
        }

        // 目标策略接管（注册式）：目标槽有特殊语义（如末影箱路由）时由策略替代通用传输；
        // 无接管时源侧探测（偏好类型等伴随状态）后走通用传输。
        TransferTargetPolicy.Outcome outcome = TransferTargetPolicies.interceptInContainer(
            source, sourceStack, target, targetStack, ctx, level,
            sourceSlot, targetSlot, hostSlot, stackSize);

        return switch (outcome) {
            case CONTINUE -> TransferOutcome.of(SlotAccessor.transferAmount(source, target, transferAmount));
            case REJECT -> TransferOutcome.NONE;
            case HANDLED -> TransferOutcome.TERMINAL;
        };
    }

    /**
     * 活漏斗的货物准入：活物品不作货物，活箱子/活末影箱除外（它们是<b>存储容器</b>，
     * 其槽位可被展开为虚拟存储参与搬运——作源取内部、作目标写内部，<b>箱子本体不被移动</b>）。
     * 唯一定义点在 {@link SlotInteractions#isEligibleCargo}——传输层与交互层共用，
     * 避免「隔离规则」两处漂移（2026-09-15）。
     */
    private static boolean isTransferableSource(ItemStack stack) {
        return SlotInteractions.isEligibleCargo(stack);
    }

    /** 存储容器（容器类活物品）：其槽位可展开为虚拟存储，故上面那道隔离门放行。 */
    private static boolean isStorageContainer(ItemStack stack) {
        return LivingItemManager.isLivingItem(stack) && ContainerLikeItems.isContainerLike(stack);
    }
}