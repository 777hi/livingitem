package com.qiqi.li.living.domain.hopper;
import com.qiqi.li.living.components.LivingComponents;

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
import com.qiqi.li.living.api.RouteRegistrar;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.Grid;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.transfer.SlotResolver;
import com.qiqi.li.living.perf.PerfMetrics;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.model.ResolvedSlots;
import com.qiqi.li.living.model.SlotMapping;
import com.qiqi.li.living.domain.hopper.DirectionTransferData;
import com.qiqi.li.living.transfer.FilterData;
import com.qiqi.li.living.domain.hopper.LivingHopperData;
import com.qiqi.li.living.domain.hopper.TransferData;
import com.qiqi.li.living.transfer.internal.ItemFilterComponent;
import com.qiqi.li.living.domain.hopper.HopperSegment.HopperRuntime;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.runtime.LivingItemClientCache;
import com.qiqi.li.living.runtime.RuntimeSegments;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * 活漏斗的功能实现。
 *
 * <p>每 tick 依据方向解析出源 / 目标槽位，受红石信号可临时禁用，并按冷却节奏通过
 * {@code TransferPipeline} 执行传输（含跨容器与活箱子 / 活末影箱特殊路径）；瞬态冷却与槽位信息写入
 * <b>运行时缓存</b>，仅方向与过滤链等持久 / 同步状态写入 {@code DataComponent}。
 * 跨容器路由的维护在末影领域的写回钩子里（本类只提供 {@link RouteRegistrar} 身份）。</p>
 */
public class LivingHopperFunction implements LivingItemFunction, RouteRegistrar {

    public static final String ID = "living_hopper";
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int DEFAULT_COOLDOWN = 8;

    /**
     * 单轮最多调用 Pipeline 的批次数（标准 64/批后端 ≈ 4096 件/轮）。
     *
     * <p>防「每批只吐 1 件」的病态后端把单拍迭代拉成堆叠数那么多次；到顶的余额留到下一轮
     * （冷却 ≤ 1 tick 立即续）。数值可依真机性能调整。</p>
     */
    static final int MAX_BATCHES_PER_ROUND = 64;

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.is(Items.HOPPER) && LivingItemManager.isLivingItem(stack);
    }

    @Override
    public String getFunctionId() { return ID; }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
        if (level.isClientSide) return;

        for (SlotEntry entry : entries) {
            int slot = entry.slotIndex();
            if (slot < 0 || slot >= context.getSize()) continue;

            ItemStack stack = entry.stack();
            LivingHopperData data = LivingHopperData.of(stack);
            // 缓存键（世界容器带维度前缀，见 ContainerIdentity.getCacheKey）——
            // 传裸 getContainerKey() 会让主世界/下界同坐标的两个箱子串冷却（2026-10-12 修）
            String cacheKey = context.getCacheKey();

            // 从运行时缓存读取瞬态数据（不影响物品堆叠的 DataComponent）
            RuntimeSegments cached = ContainerRuntimeCache.get(context, slot);
            HopperRuntime hr = cached.get(HopperSegment.INSTANCE);
            int cooldown = hr != null ? hr.cooldown() : 0;
            ResolvedSlotData slotInfo = hr != null && hr.slotInfo() != null
                ? hr.slotInfo() : ResolvedSlotData.EMPTY;
            data = data.withTransfer(new TransferData(cooldown)).withSlotInfo(slotInfo);

                boolean hasRedstoneSignal = tick.getSensor(context).maxSensedSignal(slot) > 0;

            if (hasRedstoneSignal) {
                if (!data.disabled()) {
                    data = data.withDisabled(true);
                    // 写入 DataComponent 时重置运行时字段，不影响物品堆叠
                    LivingHopperData.set(stack,
                        data.withTransfer(TransferData.DEFAULT).withSlotInfo(ResolvedSlotData.EMPTY));
                    context.syncSlotToClients(slot, stack);
                }
                continue;
            }

            if (data.disabled()) {
                data = data.withDisabled(false);
                LivingHopperData.set(stack,
                    data.withTransfer(TransferData.DEFAULT).withSlotInfo(ResolvedSlotData.EMPTY));
                context.syncSlotToClients(slot, stack);
            }

            DirectionTransferData dir = data.direction();
            int containerSize = context.getSize();
            int containerWidth = context.getWidth();
            Grid grid = context.grid();
            boolean fallbackLayout = context.getLayout() != null && context.getLayout().isFallback();

            int sourceSlot = SlotResolver.resolve(slot, dir.sourceOffset(), grid);
            int targetSlot = SlotResolver.resolve(slot, dir.targetOffset(), grid);

            TransferData transfer = data.transfer();
            if (transfer.isOnCooldown()) {
                transfer = transfer.tick();
                // 只更新运行时缓存，不写入 DataComponent
                ContainerRuntimeCache.update(context, slot,
                    RuntimeSegments.EMPTY.with(HopperSegment.INSTANCE,
                        new HopperRuntime(transfer.cooldown(), slotInfo)));
                continue;
            }

            FilterData filter = tick.getSnapshot().getFilterOf(slot);

            // 过滤链回写：黑白名单是容器级派生数据（每 tick 由 HopperFilterBuilder 从
            // 容器布局+物品重建，不落盘），组件仅用于网络同步给客户端 tooltip
            // （living-hopper-tech.md §2.4.2）。规则变化时才写组件（稳态零写入）；
            // 漏斗搬去新容器后旧规则过期，下一 tick 用重建结果自愈。
            if (!filter.equals(FilterData.of(stack))) {
                FilterData.set(stack, filter);
                context.syncSlotToClients(slot, stack);
            }

            // 节拍内批次循环（living-hopper-tech.md §3.4）：本轮预算 = 漏斗自身
            // 堆叠数，每批把剩余预算交给 Pipeline。单批仍按后端 extract 契约走（标准 64），
            // 多批把「一箱几千件」摊平到同一节拍；批数硬上限防「每批只吐 1 件」的病态后端
            // 把单拍迭代拉成 stackSize 次。余额留到下一轮（冷却 ≤ 1 tick 即续）。
            int budget = stack.getCount();
            int movedTotal = 0;
            int batches = 0;
            boolean handled = false;
            TransferOutcome last = null;
            while (batches < MAX_BATCHES_PER_ROUND && movedTotal < budget) {
                batches++;
                TransferOutcome outcome = executeTransfer(context, level, slot, sourceSlot, targetSlot,
                    budget - movedTotal, filter, dir, tick);
                PerfMetrics.recordTransferReason(outcome.reason().name());
                movedTotal += outcome.moved();
                last = outcome;
                if (!outcome.continuesRound()) {
                    handled = outcome.terminal();
                    break;
                }
            }
            // 触顶口径：到批数硬上限时仍有剩余预算，且上一批本可继续（余额被截断留给下一轮）
            boolean capTruncated = batches == MAX_BATCHES_PER_ROUND && movedTotal < budget
                && last != null && last.continuesRound();
            boolean transferred = handled || movedTotal > 0;

            PerfMetrics.recordTransferRound(transferred, movedTotal, batches, capTruncated);

            // 冷却：除本容器内源槽为空（无货可传，等新货加入后立即响应）外，无论传输成败
            // 都设。稳态失败（过滤拒 / 目标满 / 邻居拒）靠冷却跳过后续节拍，避免每拍空转重试。
            boolean sourceEmpty = sourceSlot >= 0 && sourceSlot < containerSize
                && context.getItem(sourceSlot).isEmpty();
            if (!sourceEmpty) {
                int actualCooldown = Math.max(1, DEFAULT_COOLDOWN - stack.getCount() / 8);
                transfer = transfer.withCooldown(actualCooldown);
            }

            slotInfo = new ResolvedSlotData(slot, sourceSlot, targetSlot, containerSize, containerWidth,
                fallbackLayout);
            // 只更新运行时缓存（cooldown、slotInfo），不写入 DataComponent
            ContainerRuntimeCache.update(context, slot,
                RuntimeSegments.EMPTY.with(HopperSegment.INSTANCE,
                    new HopperRuntime(transfer.cooldown(), slotInfo)));
        }
    }

    private TransferOutcome executeTransfer(ContainerContext ctx, Level level, int hostSlot,
                                     int sourceSlot, int targetSlot,
                                     int amount, FilterData filter,
                                     DirectionTransferData dir,
                                     TickContext tick) {
        return TransferPipeline.execute(
            ctx, level, hostSlot, sourceSlot, targetSlot,
            amount, filter,
            ResolvedSlots.ofTransfer(sourceSlot, targetSlot, dir.sourceOffset(), dir.targetOffset()),
            dir, tick);
    }

    @Override
    public void addToTooltip(Item.TooltipContext context,
                             Consumer<Component> tooltipAdder,
                             TooltipFlag flag,
                             ItemStack stack) {
        LivingHopperData data = LivingHopperData.of(stack);

        // 从客户端缓存读取运行时数据（不影响物品堆叠）
        RuntimeSegments runtimeData = LivingItemClientCache.getCurrentTooltipData();
        TransferData transfer;
        ResolvedSlotData slotInfo;
        HopperRuntime hr = runtimeData.get(HopperSegment.INSTANCE);
        if (hr != null) {
            transfer = new TransferData(hr.cooldown());
            slotInfo = hr.slotInfo() != null ? hr.slotInfo() : ResolvedSlotData.EMPTY;
        } else {
            transfer = data.transfer();
            slotInfo = data.slotInfo();
        }
        // 合并运行时数据到 DataComponent 数据用于 tooltip 显示
        data = data.withTransfer(transfer).withSlotInfo(slotInfo);

        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.hopper.status"));

        if (data.disabled()) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.hopper.disabled")
                .withStyle(net.minecraft.ChatFormatting.RED));
        }

        DirectionTransferData dir = data.direction();
        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.direction.transfer",
            dir.sourceOffset().getSymbol(),
            dir.targetOffset().getSymbol(),
            Component.literal(
                findMappingName(dir.sourceOffset(), dir.targetOffset()))
        ).withStyle(net.minecraft.ChatFormatting.GOLD));

        if (transfer.isOnCooldown()) {
            tooltipAdder.accept(Component.literal(
                "\u51b7\u5374\u4e2d: " + transfer.cooldown() + " ticks")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }

        // 过滤链在独立组件 LIVING_HOPPER_FILTER 中（由 tick 从快照回写）
        FilterData filter = FilterData.of(stack);
        if (filter != null && !filter.equals(FilterData.EMPTY)) {
            ItemFilterComponent.appendFilterTooltip(filter, tooltipAdder);
        }

        if (flag.isAdvanced()) {
            appendAdvancedTooltip(tooltipAdder, stack, data, dir, transfer);
        }
    }

    private void appendAdvancedTooltip(Consumer<Component> tooltipAdder,
                                        ItemStack stack,
                                        LivingHopperData data,
                                        DirectionTransferData dir,
                                        TransferData transfer) {
        int stackCount = stack.getCount();
        int actualCooldown = Math.max(1, DEFAULT_COOLDOWN - stackCount / 8);
        double rate = 20.0 / actualCooldown;
        int filterMode = ItemFilterComponent.normalizeMode(stackCount);
        ResolvedSlotData slotInfo = data.slotInfo();

        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.hopper.advanced.title")
            .withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));

        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.hopper.advanced.stack",
            stackCount, actualCooldown, String.format("%.1f", rate))
            .withStyle(net.minecraft.ChatFormatting.GRAY));

        String modeStr = switch (filterMode) {
            case ItemFilterComponent.MODE_COMPONENT -> "NBT";
            case ItemFilterComponent.MODE_TAG -> "Tag";
            default -> "ID";
        };
        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.hopper.advanced.filter_mode", modeStr)
            .withStyle(net.minecraft.ChatFormatting.GRAY));

        if (slotInfo.isValid()) {
            appendSlotInfo(tooltipAdder, slotInfo, dir);
        }

        if (transfer.isOnCooldown()) {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.hopper.advanced.cooldown_detail",
                transfer.cooldown(), actualCooldown)
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.hopper.advanced.ready")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        boolean hasRules = FilterData.of(stack) != null
            && !FilterData.of(stack).equals(FilterData.EMPTY);
        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.hopper.advanced.has_filter",
            hasRules ? Component.translatable("tooltip.livingitem.hopper.advanced.yes")
                .withStyle(net.minecraft.ChatFormatting.GREEN)
                : Component.translatable("tooltip.livingitem.hopper.advanced.no")
                .withStyle(net.minecraft.ChatFormatting.RED))
            .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private void appendSlotInfo(Consumer<Component> tooltipAdder,
                                 ResolvedSlotData slotInfo,
                                 DirectionTransferData dir) {
        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.hopper.advanced.container.title")
            .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));

        Grid grid = slotInfo.grid();
        if (slotInfo.fallbackLayout()) {
            tooltipAdder.accept(Component.translatable("tooltip.livingitem.hopper.advanced.container.fallback")
                .withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.hopper.advanced.container.size",
            slotInfo.containerSize(), slotInfo.containerWidth(),
            grid.rows())
            .withStyle(net.minecraft.ChatFormatting.GRAY));

        tooltipAdder.accept(Component.translatable(
            "tooltip.livingitem.hopper.advanced.container.host",
            slotInfo.hostSlot(),
            grid.rowOf(slotInfo.hostSlot()),
            grid.columnOf(slotInfo.hostSlot()))
            .withStyle(net.minecraft.ChatFormatting.GRAY));

        String srcSymbol = dir.sourceOffset().getSymbol();
        String tgtSymbol = dir.targetOffset().getSymbol();

        if (slotInfo.sourceOutOfBounds()) {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.hopper.advanced.slot.cross",
                srcSymbol, slotInfo.sourceSlot())
                .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        } else {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.hopper.advanced.slot.in_container",
                srcSymbol, slotInfo.sourceSlot(),
                grid.rowOf(slotInfo.sourceSlot()),
                grid.columnOf(slotInfo.sourceSlot()))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        if (slotInfo.targetOutOfBounds()) {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.hopper.advanced.slot.cross",
                tgtSymbol, slotInfo.targetSlot())
                .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        } else {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.hopper.advanced.slot.in_container",
                tgtSymbol, slotInfo.targetSlot(),
                grid.rowOf(slotInfo.targetSlot()),
                grid.columnOf(slotInfo.targetSlot()))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    private String findMappingName(Pos2D source, Pos2D target) {
        for (var preset : SlotMapping.PRESETS) {
            if (preset.sourceOffset().equals(source) && preset.targetOffset().equals(target)) {
                return preset.displayName();
            }
        }
        return source.getSymbol() + "-" + target.getSymbol();
    }

    public static boolean isLivingHopper(ItemStack stack) {
        return stack.is(Items.HOPPER) && LivingItemManager.isLivingItem(stack);
    }

    public static boolean updateTransferMapping(ItemStack hopperStack, SlotMapping newMapping) {
        if (hopperStack == null || hopperStack.isEmpty() || newMapping == null) return false;
        LivingHopperData data = LivingHopperData.of(hopperStack);
        DirectionTransferData dir = data.direction()
            .withSource(newMapping.sourceOffset())
            .withTarget(newMapping.targetOffset());
        LivingHopperData.set(hopperStack, data.withDirection(dir));
        return true;
    }

    public static DirectionTransferData readDirectionData(ItemStack hopperStack) {
        return LivingHopperData.of(hopperStack).direction();
    }

    @Override
    public Set<DataComponentType<?>> getOwnedComponentTypes() {
        return Set.of(HopperComponents.LIVING_HOPPER_DATA.value(), LivingComponents.LIVING_HOPPER_FILTER.value());
    }

    @Override
    public Set<DataComponentType<?>> getIgnoredComponentTypes() {
        // 过滤链是容器环境的派生数据（同一容器里两个漏斗的规则必然不同），
        // 不忽略会破坏漏斗堆叠；堆叠合并后下一 tick 由快照重建自愈
        return Set.of(LivingComponents.LIVING_HOPPER_FILTER.value());
    }
}