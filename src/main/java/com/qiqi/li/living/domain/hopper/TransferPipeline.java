package com.qiqi.li.living.domain.hopper;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.StorageSlots;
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
 *   <li><b>执行</b> —— {@link SlotAccessor#transfer}</li>
 * </ol>
 */
public final class TransferPipeline {

    private TransferPipeline() {}

    public static boolean execute(ContainerContext ctx, Level level,
                                   int hostSlot, int sourceSlot, int targetSlot,
                                   int stackSize, int maxTransfer,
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
                stackSize, maxTransfer, hostSlot, tick);
        }

        return executeInContainer(ctx, level, hostSlot, sourceSlot, targetSlot,
            stackSize, maxTransfer, filter, tick);
    }

    private static boolean executeInContainer(ContainerContext ctx, Level level,
                                               int hostSlot, int sourceSlot, int targetSlot,
                                               int stackSize, int maxTransfer,
                                               FilterData filter,
                                               TickContext tick) {
        if (sourceSlot == targetSlot) return false;

        var transferredTargetSlots = tick.transferredTargetSlots;
        if (transferredTargetSlots != null && transferredTargetSlots.contains(sourceSlot)) {
            return false;
        }

        ItemStack sourceStack = ctx.getItem(sourceSlot);
        if (sourceStack.isEmpty()) return false;

        MinecraftServer server = level.getServer();
        if (server == null) return false;

        SlotAccessor source = SlotAccessorFactory.create(server, ctx, sourceSlot, filter,
            transferredTargetSlots, tick.getSnapshot());

        ItemStack targetStack = ctx.getItem(targetSlot);
        if (SlotInteractions.canInteract(sourceStack, targetStack)) {
            SlotInteractions.Outcome outcome = SlotInteractions.tryInteract(source, sourceStack, targetStack, level,
                () -> new StorageSlots.Target(ctx, targetSlot),
                amount -> amount <= Math.min(stackSize, maxTransfer)
                    && ctx.simulateExtractItem(sourceSlot, amount) >= amount);
            if (outcome == SlotInteractions.Outcome.LEGACY) {
                ctx.syncSlotToClients(targetSlot, targetStack);
                ctx.syncSlotToClients(sourceSlot, sourceStack);
            }
            if (outcome != SlotInteractions.Outcome.NONE) return true;
        }

        if (!isTransferableSource(sourceStack)) return false;

        if (!isStorageContainer(sourceStack)
            && !ItemFilterComponent.allows(filter, sourceStack)) return false;

        Container hostContainer = ContainerContext.getContainer(level, ctx.getBlockPos());
        if (hostContainer != null && !hostContainer.canTakeItem(hostContainer, sourceSlot, sourceStack)) {
            return false;
        }

        SlotAccessor target = SlotAccessorFactory.create(server, ctx, targetSlot, null,
            transferredTargetSlots, tick.getSnapshot());

        if (source == null || target == null) return false;

        int transferAmount = Math.min(stackSize, maxTransfer);

        if (hostContainer != null) {
            ItemStack simulated = source.simulateExtract(transferAmount);
            if (!simulated.isEmpty() && !hostContainer.canPlaceItem(targetSlot, simulated)) {
                return false;
            }
        }

        // 目标策略接管（注册式）：目标槽有特殊语义（如末影箱路由）时由策略替代通用传输；
        // 无接管时源侧探测（偏好类型等伴随状态）后走通用传输。
        TransferTargetPolicy.Outcome outcome = TransferTargetPolicies.interceptInContainer(
            source, sourceStack, target, targetStack, ctx, level,
            sourceSlot, targetSlot, hostSlot, stackSize, maxTransfer);

        return switch (outcome) {
            case CONTINUE -> SlotAccessor.transfer(source, target, transferAmount);
            case REJECT -> false;
            case HANDLED -> true;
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