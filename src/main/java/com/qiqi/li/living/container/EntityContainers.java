package com.qiqi.li.living.container;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 实体容器的白名单与菜单解析（2026-10-21）—— 契约见
 * {@code docs/system-design/container-identity.md} §2.2 / {@code docs/system-design/container-boundary.md} I-C1。
 *
 * <h3>白名单（{@link #isContainerEntity}）</h3>
 * <ul>
 *   <li>箱子船 / 箱子矿车 / 漏斗矿车：1.21 {@link ContainerEntity}（= {@code Container} +
 *       {@code MenuProvider}）。NeoForge 在 {@code CapabilityHooks} 里<b>显式</b>给这三个
 *       实体类型注册 {@code ItemHandler.ENTITY}。</li>
 *   <li>带箱驴 / 骡：{@link AbstractChestedHorse#hasChest()}，走 NeoForge 的 LivingEntity
 *       fallback。</li>
 * </ul>
 *
 * <p>⚠️ <b>为什么必须白名单</b>：{@code ItemHandler.ENTITY} 的 fallback provider
 * 覆盖注册表里的<b>所有</b> {@code EntityType}，对 {@code LivingEntity} 一律返回
 * 「主手 + 副手 + 盔甲」的 handler ⇒ 「能力面存在」≠「该当容器」
 * （契约 I-C1 的一处真实张力）。僵尸的盔甲槽不该 tick；无箱驴/骡的 inventory
 * 只有 2 格（鞍 + 体甲）也不该 —— 活马铠没有意义。</p>
 *
 * <p>⚠️ <b>反向也要挡</b>（2026-11-05，1.7.0 崩服反馈）：过了白名单不代表有能力面，
 * 判据见 {@link #isContainerEntity}。Lootr 的 {@code lootr_minecart} 实现了
 * {@link ContainerEntity} 却没有 {@code ItemHandler.ENTITY} ⇒ 1.7.0 在构造
 * {@code EntityContainerContext} 时抛异常，直接拖垮整个服务端 tick。</p>
 *
 * <h3>菜单解析（{@link #resolveMenuEntity}）</h3>
 * <p>两条路，按可靠性排序：</p>
 * <ol>
 *   <li><b>结构化</b>（船 / 两种矿车）：1.21 的 {@code ContainerEntity extends Container}
 *       ⇒ 菜单槽的 {@code container} <b>就是实体本身</b>（{@code ChestBoat#createMenu}
 *       传 {@code this}）⇒ {@code instanceof} 直取，零反射。</li>
 *   <li><b>Mixin accessor</b>（驴）：槽的 container 是 NeoForge 的匿名 {@code InvWrapper}
 *       ⇒ 只能问菜单（{@code HorseInventoryMenu.horse}，private final 无 getter）⇒
 *       编译期 accessor（原版类在编译 classpath 上，比反射硬一个量级）。</li>
 * </ol>
 */
public final class EntityContainers {

    /** 实体存储宿主；准入、factory 与菜单存储槽必须认领同一范围。 */
    public interface Provider {
        boolean supports(Entity entity);
        EntityContainerContext createContext(Entity entity, ServerLevel level);
        /** 返回上下文的物理槽；装备、隐藏槽及其他宿主返回 -1。双端可调用。 */
        int menuPhysicalSlot(Entity entity, AbstractContainerMenu menu, Slot slot);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    private EntityContainers() {}

    /** 由联动的 *Registration 登记；先登记先认领。 */
    public static void registerProvider(Provider provider) {
        PROVIDERS.add(Objects.requireNonNull(provider));
    }

    @Nullable
    private static Provider providerOf(Entity entity) {
        if (entity == null) return null;
        for (Provider provider : PROVIDERS) {
            if (provider.supports(entity)) return provider;
        }
        return null;
    }

    /** 未认领的实体返回 null；原版仍需同时通过白名单与能力面。 */
    @Nullable
    public static EntityContainerContext createContext(Entity entity, ServerLevel level) {
        Provider provider = providerOf(entity);
        if (provider != null) return provider.createContext(entity, level);
        return isVanillaContainerEntity(entity) ? new EntityContainerContext(entity, level) : null;
    }

    /** 同一实体存储范围的菜单槽归属；非存储槽不得按实体位置回落。 */
    public static int menuPhysicalSlot(Entity entity, AbstractContainerMenu menu, Slot slot) {
        if (entity == null || menu == null || slot == null) return -1;
        Provider provider = providerOf(entity);
        if (provider != null) return Math.max(-1, provider.menuPhysicalSlot(entity, menu, slot));
        if (!isVanillaContainerEntity(entity)) return -1;
        IItemHandler handler = entity.getCapability(Capabilities.ItemHandler.ENTITY);
        // ⚠️ 客户端副本能力可能未附着；取不到时不认领该槽，避免空指针。
        if (handler == null) return -1;
        int physical = slot.getContainerSlot();
        int offset = entity instanceof net.minecraft.world.entity.animal.horse.AbstractHorse ? 1 : 0;
        int size = handler.getSlots();
        if (physical < offset || physical >= size) return -1;
        if (slot.container == entity) return physical;
        // 原版马菜单第 0/1 槽是鞍/体甲，第 2 槽起才是箱子格。
        if (menu instanceof HorseInventoryMenu && menu.slots.indexOf(slot) >= 2
                && menu.slots.indexOf(slot) < size + 1
                && MenuSlotOwners.resolveMenuEntity(menu, slot) == entity) return physical;
        return -1;
    }

    /** 原始宿主解析；即使未通过准入或此槽是装备也保留实体身份用于阻止位置回落。 */
    @Nullable
    public static Entity menuHostEntity(AbstractContainerMenu menu, Slot slot) {
        if (slot != null && slot.container instanceof Entity entity) return entity;
        return menu == null ? null : MenuSlotOwners.resolveMenuEntity(menu, slot);
    }

    /**
     * 是否「该被当容器 tick」的实体 —— <b>白名单 + 能力面双闸</b>（2026-11-05）。
     *
     * <p>⚠️ <b>为什么还要查能力面</b>：{@link ContainerEntity} 只是「形状像容器」的结构化
     * 判据，第三方实体完全可能实现它、却<b>没有</b> {@code ItemHandler.ENTITY}：NeoForge
     * {@code CapabilityHooks#registerVanillaProviders} 只按 {@code EntityType} 显式注册
     * {@code CHEST_BOAT}/{@code CHEST_MINECART}/{@code HOPPER_MINECART} 三个原版类型，
     * 而 {@code registerFallbackVanillaProviders} 的兜底 provider 只对
     * {@code AbstractHorse}/{@code LivingEntity} 返回 handler，其余返回 {@code null}。
     * 模组自定义实体类型既不在三者名单里、也不是生物 ⇒ 能力面恒为 {@code null}。</p>
     *
     * <p>没能力面 = 我们本来就没法读写它的槽（Lootr 还是每玩家独立战利品视图）⇒
     * 正确做法是<b>在准入层优雅跳过</b>，与
     * {@code ContainerLivingItemHandler#processContainer} 对玩家背包
     * {@code handler == null} 的处理同口径。「构造即抛」保留在
     * {@code EntityContainerContext.handlerOf} 作为「有人绕过准入」的最后防线，
     * 由 tick 的 {@code FailureThrottle} 限频留痕，不静默吞真 bug。</p>
     */
    public static boolean isContainerEntity(Entity entity) {
        return providerOf(entity) != null || isVanillaContainerEntity(entity);
    }

    private static boolean isVanillaContainerEntity(Entity entity) {
        if (entity instanceof AbstractChestedHorse horse) {
            if (!horse.hasChest()) return false;   // 无箱驴/骡只有 2 格（鞍 + 体甲）
        } else if (!(entity instanceof ContainerEntity)) {
            return false;
        }
        return entity.getCapability(Capabilities.ItemHandler.ENTITY) != null;
    }

    /**
     * 菜单槽 → 容器实体（GUI 边界带的汲/倒/空槽交互、viewer 匹配共用）。
     *
     * <p>与 {@link MenuSlotOwners#resolve}（菜单槽 → 位置）的分工：那个答「在哪」
     * （同步轨用），本方法答「是哪个实体」（构造 {@code EntityContainerContext} 用）。
     * 两者共用同一套判定，不会漂。</p>
     *
     * @return 容器实体；该槽不属任何实体容器（玩家背包槽 / 普通方块槽 / 无箱马）返回 {@code null}
     */
    @Nullable
    public static Entity resolveMenuEntity(AbstractContainerMenu menu, Slot slot) {
        Entity entity = menuHostEntity(menu, slot);
        return entity != null && menuPhysicalSlot(entity, menu, slot) >= 0 ? entity : null;
    }


}
