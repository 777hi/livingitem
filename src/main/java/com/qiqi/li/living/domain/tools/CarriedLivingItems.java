package com.qiqi.li.living.domain.tools;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import com.qiqi.li.living.container.ContainerUuids;
import com.qiqi.li.living.container.HostRef;
import com.qiqi.li.living.container.ItemFormContainers;
import com.qiqi.li.logging.ModLog;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/**
 * 「玩家<b>随身携带</b>的活物品」的唯一判据（2026-10-27）。
 *
 * <h3>它回答什么</h3>
 * <p>被动模式的辅助（挖掘 / 攻击）、远程可见性、背后环，问的都是同一个问题：
 * <b>「这个人身上有哪些活物品」</b>。</p>
 *
 * <h3>为什么需要它</h3>
 * <p>原来三条线各自写成 {@code for (slot : player.getInventory())} —— 那等于把
 * 「随身携带」定义成「物品栏顶层」。**物品形态容器（活背包）打破了这个定义**：
 * 工具在背包里、背包在物品栏里，而工具不在顶层 ⇒ 三条线一起失效；
 * **末影箱也按随身看（2026-12-20 改口径：末影箱里的所有活物品取玩家所在位置）**：
 * 末影箱直存工具与物品栏顶层同权，末影箱里的活背包展开一层（速度全相加，2026-12-20）。</p>
 *
 * <p>⇒ 这里把定义写成一条：<b>物品栏顶层 + 已活化容器物品的内容（只展开一层）+ 玩家末影箱
 * （直存内容 + 其中的已活化容器物品，只展开一层）</b>。</p>
 *
 * <h3>为什么返回 {@link Carried} 而不是 {@code ItemStack}</h3>
 * <p>写回需要<b>位置</b>：工具扣耐久是就地改栈（{@code hurtAndBreak}），而容器内容拿到的
 * 可能是副本 ⇒ 不写回就等于「白干活不掉耐久」。位置同时能区分「物品栏第几格」与
 * 「容器内容第几格」，写回时各走各的通道（{@code setItem} / {@code setStackInSlot}）。</p>
 *
 * <h3>两个边界（都是刻意的）</h3>
 * <ul>
 *   <li><b>只展开已活化的容器物品</b>（有 {@code CONTAINER_UUID}）：未活化的背包不进 tick
 *       管线、零开销 —— 展开它等于替玩家把没启用的东西算进战斗力。</li>
 *   <li><b>只展开一层</b>：与 {@code LivingBackpackFunction.MAX_DEPTH = 1} 一致。
 *       背包里的背包不参与，等活潜影箱放开深度时再一起改。</li>
 * </ul>
 *
 * <p>⚠️ 每次调用都会遍历物品栏 + 展开每个已活化容器 ⇒ 调用点应保持在「每 tick 每玩家一次」量级。</p>
 */
public final class CarriedLivingItems {

    /**
     * 一件随身携带的活物品 + 它在哪。
     *
     * @param outerSlot     物品栏槽位（背包 / 工具所在的那一格）；{@code -1} = 客户端从 S2C 补的
     * @param innerSlot     容器内容槽位；{@code -1} = 不在容器里
     * @param fromContainer <b>它是不是住在容器里</b> —— 显式字段，<b>不能从槽位推断</b>。
     *                      <p>语义 =「位置在物品形态容器（活背包）里」：决定写回走容器 handler（而非物品栏槽位）。
     *                      历史上 2026-10-27 曾用它做「背包只取最高」速度分层 —— 2026-12-20 速度改全相加后
     *                      <b>不再按它分层</b>，字段保留作写回路由与显式位置语义。</p>
     *                      <p>⚠️ 客户端从 S2C 补的条目拿不到位置（两个槽位都是 -1），但仍须标成容器内。
     *                      曾经用 {@code innerSlot >= 0} 推断 ⇒ 客户端补的条目被判成"顶层"、
     *                      参与相加 ⇒ 客户端比服务端快一倍 ⇒ 服务端拒绝破坏、方块破坏又恢复
     *                      （2026-10-27 真机，日志：客户端 bonus=16 / 服务端 bonus=8）。</p>
     * @param inEnderChest 位置在玩家末影箱里（{@code outerSlot} = 末影箱槽位；写回走末影箱容器）。
     *                     末影箱直存工具 {@code fromContainer=false}，
     *                     末影箱里的活背包内容 {@code fromContainer=true}。
     */
    public record Carried(ItemStack stack, int outerSlot, int innerSlot, boolean fromContainer,
                          boolean inEnderChest) {

        /** 旧四参构造（物品栏侧）—— 客户端从 S2C 补的条目与既有测试用。 */
        public Carried(ItemStack stack, int outerSlot, int innerSlot, boolean fromContainer) {
            this(stack, outerSlot, innerSlot, fromContainer, false);
        }

        /** 住在容器里（活背包的内容）—— 写回走容器 handler（速度不再按它分层，2026-12-20 起全相加）。 */
        public boolean inContainer() {
            return fromContainer;
        }

        /** 能否写回：客户端从 S2C 补的条目没有位置（{@code outerSlot = -1}）。 */
        public boolean canWriteBack() {
            return outerSlot >= 0;
        }
    }

    private CarriedLivingItems() {
    }

    /**
     * @param accept       过滤（调用方自己组合「是不是活工具 / 活武器」等条件）
     * @param skipMainHand 主手那一格<b>不收工具本身</b>（原版已把手持工具计入，再算一次会翻倍）。
     *                     <p>⚠️ 只跳「工具本身」，<b>不能跳容器展开</b>：手持的是活背包时，
     *                     原版计入的是背包、不是背包里的工具。曾经连展开一起跳，而客户端的
     *                     K2 条目没有「主手」概念、照算 ⇒ 手持背包挖矿时客户端偏快
     *                     ⇒ 服务端拒绝破坏（2026-10-27 审查，与「方块破坏又恢复」同症状）。</p>
     */
    public static List<Carried> of(Player player, Predicate<ItemStack> accept, boolean skipMainHand) {
        Inventory inventory = player.getInventory();
        List<Carried> out = new ArrayList<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (!(skipMainHand && slot == inventory.selected) && accept.test(stack)) {
                out.add(new Carried(stack, slot, -1, false));
            }
            if (!(player instanceof ServerPlayer)) {
                // ⚠️ 客户端读不到容器内容（服务端 SavedData，`container-overview` §0.1 推论 1）
                //    ⇒ 不本地展开，改由 K2 的 S2C 补（见下方）。本地展开会拿到"时有时无"的
                //    缓存副本，导致两端速度不一致 ⇒ 挖掘进度条卡住（2026-10-27 真机）。
                continue;
            }
            collectFromContainer(stack, slot, accept, out, false);
        }
        if (player instanceof ServerPlayer) {
            collectFromEnderChest(player, accept, out);
        } else {
            collectFromHostCache(player, accept, out);
        }
        return out;
    }

    /**
     * 玩家末影箱（2026-12-20 起按随身看）：直存内容与物品栏顶层同权，其中的已活化容器物品展开一层。
     *
     * <p>与 K2 上报对齐：{@code LivingToolFunction.hostRefOfContext} 把末影箱按玩家宿主上报
     * （{@code hostSlot = -1}），客户端从 K2 缓存里拿到的正是这一份内容。</p>
     */
    private static void collectFromEnderChest(Player player, Predicate<ItemStack> accept,
                                              List<Carried> out) {
        PlayerEnderChestContainer enderChest = player.getEnderChestInventory();
        if (enderChest == null) {
            return;
        }
        for (int slot = 0; slot < enderChest.getContainerSize(); slot++) {
            ItemStack stack = enderChest.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (accept.test(stack)) {
                out.add(new Carried(stack, slot, -1, false, true));
            }
            collectFromContainer(stack, slot, accept, out, true);
        }
    }

    /**
     * 客户端补充：从 K2 的 S2C 里取「宿主是这个玩家」的条目。
     *
     * <p>服务端已经把这些工具（含完整 ItemStack / 附魔）发过来了，客户端直接用于算速度 ——
     * 这样<b>两端看到的是同一份工具集合</b>，不会出现「客户端不加成、服务端加成」的错位。</p>
     *
     * <p>⚠️ 这些条目<b>不可写回</b>（{@code outerSlot = -1}）：客户端读不到容器 handler，
     * 而扣耐久本来也只在服务端发生。</p>
     */
    private static void collectFromHostCache(Player player, Predicate<ItemStack> accept,
                                             List<Carried> out) {
        ResourceLocation dimension = player.level().dimension().location();
        for (LivingToolHostPacket.Entry entry : LivingToolHostClientCache.get(dimension)) {
            if (entry.host().kind() != HostRef.Kind.PLAYER) {
                continue;
            }
            if (!player.getUUID().equals(entry.host().entityId())) {
                continue;
            }
            // hostSlot ≥ 0 = 物品形态容器（活背包住在玩家 / 末影箱第 N 格）⇒ fromContainer=true；
            // hostSlot = -1 = 末影箱直存内容 ⇒ fromContainer=false（写回位置语义；速度两端全相加）。
            // 与服务端 CarriedLivingItems.of 的 fromContainer 标记保持一致。
            boolean fromContainer = entry.host().hostSlot() >= 0;
            for (LivingToolHostPacket.ToolRay ray : entry.tools()) {
                if (accept.test(ray.stack())) {
                    out.add(new Carried(ray.stack(), -1, -1, fromContainer));
                }
            }
        }
    }

    /**
     * 把改过的栈写回它原来的位置。
     *
     * <p>⚠️ 容器内容走 {@link IItemHandlerModifiable#setStackInSlot}（`I-C3`：写回 ≠ 插入）；
     * handler 不支持精确写回 / 目标格内容已变时<b>放弃并留痕</b>（I-C6：降级不静默）——
     * 不退回 {@code insertItem}，那会把物品塞到别的格子里。</p>
     *
     * <p>⚠️ 写回前校验「目标格还是不是采集时的那件」：{@link LivingToolReplay} 的回放会跑
     * 完整事件链，第三方回调若在此期间动过容器，盲写会错写别的格子。</p>
     */
    public static void writeBack(Player player, Carried carried, ItemStack updated) {
        if (!carried.canWriteBack()) {
            return;   // 客户端从 S2C 补的条目：位置未知，且扣耐久只在服务端发生
        }
        if (carried.inEnderChest()) {
            writeBackToEnderChest(player, carried, updated);
            return;
        }
        if (!carried.inContainer()) {
            player.getInventory().setItem(carried.outerSlot(), updated);
            return;
        }
        writeBackToContainerItem(player.getInventory().getItem(carried.outerSlot()),
            carried, updated, "物品栏第 " + carried.outerSlot() + " 格");
    }

    /** 末影箱条目写回：直存槽写末影箱槽位；活背包内容写回背包 handler（同物品栏容器写回口径）。 */
    private static void writeBackToEnderChest(Player player, Carried carried, ItemStack updated) {
        PlayerEnderChestContainer enderChest = player.getEnderChestInventory();
        if (enderChest == null) {
            ModLog.CONTAINER.warn("[辅助] 写回放弃：末影箱上下文缺失（slot={}）", carried.outerSlot());
            return;
        }
        int slot = carried.outerSlot();
        if (slot >= enderChest.getContainerSize()) {
            ModLog.CONTAINER.warn("[辅助] 写回放弃：末影箱槽位越界（slot={}）", slot);
            return;
        }
        if (!carried.inContainer()) {
            if (!ItemStack.isSameItemSameComponents(enderChest.getItem(slot), carried.stack())) {
                ModLog.CONTAINER.warn("[辅助] 写回放弃：末影箱第 {} 格内容已变（回放期间被改动，盲写会错格）", slot);
                return;
            }
            enderChest.setItem(slot, updated);
            return;
        }
        writeBackToContainerItem(enderChest.getItem(slot), carried, updated,
            "末影箱第 " + slot + " 格中的容器");
    }

    /** 写回活背包内容（物品栏里的或末影箱里的，由 {@code hostLabel} 标注宿主位置）。 */
    private static void writeBackToContainerItem(ItemStack container, Carried carried, ItemStack updated,
                                                 String hostLabel) {
        ItemFormContainers.Source source = ItemFormContainers.find(container);
        if (source == null) {
            ModLog.CONTAINER.warn("[辅助] 写回放弃：{}已不是容器（采集后被换走）", hostLabel);
            return;
        }
        IItemHandler handler = source.contentHandler(container);
        if (!(handler instanceof IItemHandlerModifiable modifiable)) {
            ModLog.CONTAINER.warn("[辅助] 写回放弃：宿主容器不支持精确写回（host={}, innerSlot={}）",
                hostLabel, carried.innerSlot());
            return;
        }
        if (carried.innerSlot() >= modifiable.getSlots()
                || !ItemStack.isSameItemSameComponents(
                    modifiable.getStackInSlot(carried.innerSlot()), carried.stack())) {
            ModLog.CONTAINER.warn("[辅助] 写回放弃：{} 的第 {} 格内容已变（回放期间被改动，盲写会错格）",
                hostLabel, carried.innerSlot());
            return;
        }
        modifiable.setStackInSlot(carried.innerSlot(), updated);
    }

    /** 物品形态容器（活背包）里的一层内容；不是已活化的容器就什么都不做。 */
    private static void collectFromContainer(ItemStack stack, int outerSlot,
                                             Predicate<ItemStack> accept, List<Carried> out,
                                             boolean inEnderChest) {
        if (!ItemFormContainers.isContainerItem(stack)) {
            return;
        }
        if (ContainerUuids.ofItem(stack) == null) {
            return;   // 未活化 ⇒ 不是活容器（活化门槛即性能闸门）
        }
        IItemHandler handler = contentHandlerOf(stack);
        if (handler == null) {
            return;
        }
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack inner = handler.getStackInSlot(i);
            if (!inner.isEmpty() && accept.test(inner)) {
                out.add(new Carried(inner, outerSlot, i, true, inEnderChest));
            }
        }
    }

    @Nullable
    private static IItemHandler contentHandlerOf(ItemStack containerStack) {
        ItemFormContainers.Source source = ItemFormContainers.find(containerStack);
        return source == null ? null : source.contentHandler(containerStack);
    }
}
