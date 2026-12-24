package com.qiqi.li.living.container;

import javax.annotation.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;

/**
 * 储物槽归属与正上方邻居 —— 容器层的薄封装，复用通用上下文解析与网格 API。
 *
 * <p>不做 handler 身份核对、菜单类精确匹配或反射：这些判据由
 * {@link ContainerContexts#resolve} 与 {@link ContainerLayoutResolver} 统一负责。
 * 客户端只认「菜单里真实存在的同容器槽」，并以屏幕坐标（同列、上一行）判上邻，
 * 与活耕地 {@code LivingFarmlandOverlay} 同款。</p>
 */
public final class StorageSlots {
    private StorageSlots() {}

    /** 当前调用内的真实 tick 写入目标，不得跨菜单或 tick 保留。 */
    public record Target(ContainerContext context, int slot) {}

    /** 从菜单槽解析写入目标；槽不在菜单里、归属不明或不可写组件时返回 null。 */
    @Nullable
    public static Target resolve(ServerPlayer player, Slot slot) {
        AbstractContainerMenu menu = player.containerMenu;
        if (!inMenu(menu, slot) || !menu.stillValid(player)) return null;
        TickableContainerContext ctx = ContainerContexts.resolve(player, slot);
        if (ctx == null) return null;
        int logical = ctx.toLogicalSlot(slot.getContainerSlot());
        return ctx.isValidSlot(logical) && ctx.supportsItemComponentWrite(logical)
            ? new Target(ctx, logical) : null;
    }

    /** 有效且可写组件的储物格（玩家快捷栏同样是合法储物格）。 */
    public static boolean isStorage(ContainerContext ctx, int slot) {
        return ctx.isValidSlot(slot) && ctx.supportsItemComponentWrite(slot);
    }

    /** 同一库存的**逻辑**上邻槽；顶行返回 -1。玩家背包含快捷栏，故背包首行的上邻是快捷栏。
     *
     *  <p>与 {@link #upper(AbstractContainerMenu, Slot)} 是**两套口径，故意不同**：这里按逻辑网格
     *  （{@code slot - width}）算交付目标，背包首行会投到快捷栏；那里按屏幕坐标（{@code y - 18}）
     *  找预览槽，背包首行上方没有槽。改任一处前先确认另一处是否也要跟着动 —— 它们回答的是
     *  「货发到哪」与「小苗画在哪」，不是同一个问题。</p>
     */
    public static int upper(ContainerContext ctx, int slot) {
        if (!ctx.isValidSlot(slot)) return -1;
        Grid grid = Grid.of(ctx.getSize(), ctx.getWidth());   // 无布局时抛异常，不静默当越界
        int above = grid.neighbor(slot, ContainerContext.E_UP);
        return above >= 0 && isStorage(ctx, above) ? above : -1;
    }

    /** 菜单里真实存在的储物槽；合成/结果/装备/副手不算。 */
    public static boolean isMenuStorage(AbstractContainerMenu menu, Slot slot) {
        if (!inMenu(menu, slot)) return false;
        Container backing = slot.container;
        if (backing instanceof CraftingContainer || backing instanceof ResultContainer) return false;
        return !(backing instanceof Inventory) || slot.getContainerSlot() < 36;
    }

    /** 同容器、同列、正上方一格的真实菜单槽；缺席或有重复映射时返回 null。
     *
     *  <p>**屏幕坐标**版，只服务预览渲染。背包首行在屏幕上没有上方槽（快捷栏画在下方）
     *  ⇒ 返回 null、小苗不画；但交付走 {@link #upper(ContainerContext, int)} 的逻辑网格，
     *  仍会正常投进快捷栏。两者不一致是已知取舍，见 tech 文档的实现口径。</p>
     */
    @Nullable
    public static Slot upper(AbstractContainerMenu menu, Slot slot) {
        if (!inMenu(menu, slot)) return null;
        Slot result = null;
        for (Slot candidate : menu.slots) {
            if (!inMenu(menu, candidate) || candidate.container != slot.container) continue;
            if (candidate.x != slot.x || candidate.y != slot.y - 18) continue;
            if (result != null) return null;
            result = candidate;
        }
        return result;
    }

    private static boolean inMenu(@Nullable AbstractContainerMenu menu, @Nullable Slot slot) {
        // ⚠️ 不能用 slot.index 反查：它是「槽在菜单里的位置」，只由 AbstractContainerMenu.addSlot
        //    赋值。创造模式背包重排槽位时直接 slots.add(new SlotWrapper(...))，index 保持默认 0
        //    ⇒ 用 index 反查会把所有玩家背包槽判成「不属于本菜单」，上槽预览在创造模式里整个消失。
        return menu != null && slot != null && slot.isActive() && menu.slots.contains(slot);
    }
}
