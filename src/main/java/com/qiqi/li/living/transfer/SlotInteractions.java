package com.qiqi.li.living.transfer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.StorageSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

/** 槽位交互注册表；本容器、推送、拉取和邻居间直传共用同一分发。 */
public final class SlotInteractions {

    /** 旧协议由调用方同步目标；组件提交及其通知由目标上下文负责。 */
    public enum Outcome { NONE, LEGACY, COMMITTED }

    private static final List<SlotInteraction> INTERACTIONS =
        Collections.synchronizedList(new ArrayList<>());

    private SlotInteractions() {}

    /** 注册一条槽位交互；按注册顺序优先匹配。 */
    public static void register(SlotInteraction interaction) {
        INTERACTIONS.add(interaction);
    }

    /**
     * 活物品不作货物；活箱子和活末影箱仅可展开内部存储，本体不参与搬运。
     * 活骨粉只用于手动交互。
     */
    public static boolean isEligibleCargo(ItemStack stack) {
        if (!LivingItemManager.isLivingItem(stack)) return true;
        return ContainerLikeItems.isContainerLike(stack);
    }

    /** 纯谓词查询；不建访问器、不解析目标，也不检查槽位写入能力。 */
    public static boolean canInteract(ItemStack cargo, ItemStack target) {
        if (cargo.isEmpty() || target.isEmpty()) return false;
        if (!isEligibleCargo(cargo)) return false;
        for (SlotInteraction interaction : INTERACTIONS) {
            if (interaction.matches(cargo, target)) return true;
        }
        return false;
    }

    /** 兼容旧协议：没有已确认目标槽时不能执行组件提交。 */
    public static boolean tryInteract(SlotAccessor source, ItemStack cargo, ItemStack target, Level level) {
        return tryInteract(source, cargo, target, level, () -> null, amount -> true) == Outcome.LEGACY;
    }

    /**
     * 已知货物入口。仅组件提交交互解析精确目标；未知返回 null。
     * {@code canExtract} 为旧访问器未覆盖的源槽抽取权限，仅用于组件提交协议。
     */
    public static Outcome tryInteract(SlotAccessor source, ItemStack cargo, ItemStack target, Level level,
                                      Supplier<StorageSlots.Target> destination, IntPredicate canExtract) {
        if (source == null || cargo.isEmpty() || target.isEmpty() || !isEligibleCargo(cargo)
                || !(level instanceof ServerLevel serverLevel)) return Outcome.NONE;

        for (SlotInteraction interaction : INTERACTIONS) {
            if (!interaction.matches(cargo, target)) continue;
            int amount = interaction.consumeAmount();
            if (interaction instanceof SlotInteraction.Transactional transactional) {
                StorageSlots.Target resolved = destination.get();
                if (resolved != null && amount > 0 && canExtract.test(amount)
                        && tryCommit(transactional, source, cargo, target, resolved, amount, serverLevel)) {
                    return Outcome.COMMITTED;
                }
                continue;
            }
            ItemStack simulated = source.simulateExtract(amount);
            if (!simulated.isEmpty() && interaction.interact(simulated, target, serverLevel)) {
                source.extract(amount, null);
                return Outcome.LEGACY;
            }
        }
        return Outcome.NONE;
    }

    private static boolean tryCommit(SlotInteraction.Transactional interaction, SlotAccessor source,
                                     ItemStack cargo, ItemStack target, StorageSlots.Target destination,
                                     int amount, ServerLevel level) {
        ContainerContext context = destination.context();
        int slot = destination.slot();
        if (!context.isValidSlot(slot) || !context.supportsItemComponentWrite(slot)) return false;
        ItemStack before = context.getItem(slot).copy();
        if (!ItemStack.matches(before, target)) return false;
        ItemStack simulated = source.simulateExtract(amount).copy();
        if (simulated.getCount() != amount || !isEligibleCargo(simulated)
                || !ItemStack.isSameItemSameComponents(simulated, cargo)) return false;

        ItemStack after = interaction.prepare(simulated.copy(), before.copy(), context, slot, level);
        if (after.isEmpty() || before.getItem() != after.getItem() || before.getCount() != after.getCount()
                || ItemStack.matches(before, after)) return false;

        ItemStack extracted = extractVerified(source, simulated);
        if (extracted.isEmpty()) return false;
        if (!context.commitItemComponents(slot, before, after)) {
            refund(source, extracted);
            return false;
        }
        source.sync();
        return true;
    }

    /** 邻居能力除了真实返回值还需核对源槽扣减；不能退回实际没有离槽的货。 */
    private static ItemStack extractVerified(SlotAccessor source, ItemStack simulated) {
        int amount = simulated.getCount();
        if (source.unwrap() instanceof NeighborSlotAccessor neighbor) {
            IItemHandler handler = neighbor.getHandler();
            int slot = neighbor.getSlot();
            ItemStack before = handler.getStackInSlot(slot).copy();
            if (before.getCount() < amount || !ItemStack.isSameItemSameComponents(before, simulated)) {
                return ItemStack.EMPTY;
            }
            ItemStack extracted = source.extract(amount, simulated.copy());
            ItemStack actual = handler.getStackInSlot(slot);
            if (ItemStack.matches(extracted, simulated)
                    && ItemStack.matches(actual, before.copyWithCount(before.getCount() - amount))) return extracted;
            boolean sourceChanged = !ItemStack.matches(actual, before);
            if (!extracted.isEmpty() || sourceChanged) {
                SlotAccessor.ROLLBACK_LOGGER.warn(
                    "Slot interaction: neighbor extraction did not match expected cargo and debit (slot {})", slot);
            }
            if (sourceChanged) {
                if (actual.isEmpty() || ItemStack.isSameItemSameComponents(actual, before)) {
                    refund(source, before.copyWithCount(Math.max(0, before.getCount() - actual.getCount())));
                } else {
                    source.sync();
                }
            }
            return ItemStack.EMPTY;
        }

        ItemStack extracted = source.extract(amount, simulated.copy());
        if (ItemStack.matches(extracted, simulated)) return extracted;
        if (!extracted.isEmpty()) refund(source, extracted);
        return ItemStack.EMPTY;
    }

    private static void refund(SlotAccessor source, ItemStack extracted) {
        try {
            if (!extracted.isEmpty()) source.rollback(extracted.copy());
        } catch (RuntimeException e) {
            SlotAccessor.ROLLBACK_LOGGER.error("Slot interaction: exact-slot cargo refund failed", e);
        }
        source.sync();
    }

    /** 兼容旧协议：拉取时遍历邻居槽位；无目标证明不执行组件提交。 */
    public static boolean tryInteractFromNeighbor(IItemHandler neighborHandler, BlockPos neighborPos,
                                                  ItemStack target, Level level, FilterData filter) {
        return tryInteractFromNeighbor(neighborHandler, neighborPos, target, level, filter, null, 0) == Outcome.LEGACY;
    }

    /** 拉取入口：先用纯谓词筛货，再建邻居源访问器并走同一分发。 */
    public static Outcome tryInteractFromNeighbor(IItemHandler neighborHandler, BlockPos neighborPos,
                                                  ItemStack target, Level level, FilterData filter,
                                                  StorageSlots.Target destination, int maxAmount) {
        if (target.isEmpty() || !(level instanceof ServerLevel)) return Outcome.NONE;

        Container container = ContainerContext.getContainer(level, neighborPos);
        for (int i = 0; i < neighborHandler.getSlots(); i++) {
            ItemStack cargo = neighborHandler.getStackInSlot(i);
            if (cargo.isEmpty() || !canInteract(cargo, target)) continue;
            if (container != null && !container.canTakeItem(container, i, cargo)) continue;
            SlotAccessor source = SlotAccessorFactory.createForNeighbor(neighborHandler, i, filter, level, neighborPos);
            Outcome outcome = tryInteract(source, cargo, target, level, () -> destination, amount -> amount <= maxAmount);
            if (outcome != Outcome.NONE) return outcome;
        }
        return Outcome.NONE;
    }
}
