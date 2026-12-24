package com.qiqi.li.living.container;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

/**
 * 实体容器上下文 —— 把「装着物品的实体」包装成容器（2026-10-21）。
 *
 * <h3>覆盖对象（准入判据见 {@link EntityContainers#isContainerEntity}）</h3>
 * <ul>
 *   <li>箱子船 / 箱子矿车 / 漏斗矿车（{@link ContainerEntity}，1.21 接口 = {@code Container} + {@code MenuProvider}）</li>
 *   <li>带箱驴 / 骡（{@link AbstractHorse#hasChest()}）</li>
 * </ul>
 *
 * <h3>为什么继承 {@link SimpleContainerContext} 而不是新写</h3>
 * <p>实体容器与方块容器在 tick 管线里<b>只需要三处不同</b>：身份键（{@code entity_<uuid>}）、
 * 持久宿主（实体附件而非 BE 附件）、方块性（它不是方块）。其余全部相同 ——
 * 列数解析链（{@code ContainerLayoutResolver}，未命中即未知）、槽位读写、脏槽同步、
 * 容器级数据 peek/create 都是复用。</p>
 *
 * <h3>三个关键决策</h3>
 * <ol>
 *   <li><b>键只依赖 UUID</b>（不掺位置）：实体每 tick 移动，位置键会漂 ⇒ 熔炉进度被洗掉。
 *      位置每 tick 由 {@code positions} 快照提供，而 ctx <b>每 tick 新建</b>（与掉落物 ctx
 *      同范式）⇒ 快照即当前 tick，不存在陈旧问题。详见
 *       {@code docs/system-design/container-identity.md} §2.2。</li>
 *   <li><b>{@link #getBlockPos()} 返回 {@code null}</b>：语义上「实体容器不是方块容器」
 *       （同 {@link ItemEntityContainerContext} 的意图标识）。这同时防了一个真 bug——
 *       船恰好停在箱子上方时，{@code getBlockEntity(船位置)} 会拿到地形里的箱子 ⇒
 *       活信标误判「有盖容器宿主」而把光束漂在下面的箱子上。返回 null 后信标走
 *       「非方块宿主 ⇒ 需玩家宿主 ⇒ 实体无 owner ⇒ 不开光」的空路径，与
 *       {@code LidBlockEntity} 判据的本意一致（GUI 外的世界存在感）。</li>
 *   <li><b>列数与来源同源</b>：上下文只提供宿主实体，实例 API 与原版内建约定由
 *       {@link ContainerLayoutResolver} 按共同顺序选择。</li>
 * </ol>
 *
 * <p>⚠️ <b>能力面</b>：NeoForge 只按 {@code EntityType} 显式给 {@code CHEST_BOAT}/
 * {@code CHEST_MINECART}/{@code HOPPER_MINECART} 注册 {@code ItemHandler.ENTITY}
 * （{@code CapabilityHooks}），驴靠 {@code AbstractHorse} 的 fallback ⇒ 原版四类全有。
 * <b>第三方 {@code ContainerEntity} 不在此列</b>（2026-11-05 Lootr 崩服）：它形状上
 * 会过白名单，却没有 ENTITY 能力 ⇒ 准入判据 {@link EntityContainers#isContainerEntity}
 * 已加「能力面双闸」，生产路径不会走到本构造。本方法保留「查不到就抛」作为
 * 绕过准入时的最后防线（I-C7：留痕不静默），不再是「白名单与注册面必然一致」的假设。</p>
 */
public class EntityContainerContext extends SimpleContainerContext {

    /**
     * 马鞍槽偏移（2026-10-21 真机修正）—— {@code AbstractHorse} 的 inventory 布局是
     * <b>鞍在最前</b>：索引 0 = 马鞍（装备槽），索引 {@code 1..} 才是箱子格
     * （原版 {@code HorseInventoryMenu} 的 {@code new Slot(horseContainer, 0, …)} 是鞍槽，
     * 箱子格 {@code 1 + l + k * columns}；常量 {@code AbstractHorse.INV_SLOT_SADDLE = 0}）。
     *
     * <p>⚠️ 不排除它的后果（真机实测「驴被识别成 8×2」的完整因果）：16 槽（15 箱 + 1 鞍）
     * 直接喂启发式 ⇒ {@code 16 % 8 = 0} ⇒ 8 列；且槽 0（鞍）被当普通存储格 ⇒
     * 往那格倒水会得到玩家取不出的幽灵物品（GUI 只渲染鞍）。</p>
     */
    private static final int SADDLE_OFFSET = 1;

    private final Entity entity;
    /** 跳过前置装备槽后的“首个存储格”在 handler 里的索引（马 = 1，船/矿车 = 0）。 */
    private final int storageOffset;

    public EntityContainerContext(Entity entity, ServerLevel level) {
        this(entity, level, handlerOf(entity));
    }

    /** 已选定的实体存储视图；不得传入混合装备/饰品的整实体能力面。 */
    public EntityContainerContext(Entity entity, ServerLevel level, IItemHandler handler) {
        super(java.util.Objects.requireNonNull(handler), null,
            List.of(entity.blockPosition()),    // 位置快照：本 tick 的实时位置
            List.of(),                          // 无方块实体
            (Level) level,
            "entity_" + entity.getUUID());      // 显式稳定键（父类 buildContainerKey 三条都不满足）
        this.entity = entity;
        this.storageOffset = entity instanceof AbstractHorse ? SADDLE_OFFSET : 0;
    }

    /** 被包装的实体（viewer 匹配 / 数据宿主 / 位置反查都用它）。 */
    @Override
    public Entity getEntity() {
        return entity;
    }

    /**
     * 容器口径的槽位数 —— <b>只数存储格</b>：带箱驴 16 槽去掉鞍槽 = 15（5×3）。
     *
     * <p>船/矿车无装备槽 ⇒ 等于 handler 槽位数（27 / 5）。</p>
     */
    @Override
    public int getSize() {
        return Math.max(0, super.getSize() - storageOffset);
    }

    /** 逻辑槽先验界，再跨到 handler；负号不得经偏移落进装备槽。 */
    @Override
    public ItemStack getItem(int logicalSlot) {
        return isValidSlot(logicalSlot) ? super.getItem(logicalSlot + storageOffset) : ItemStack.EMPTY;
    }

    /** 写存储格（同 {@link #getItem} 的偏移；clamp/脏标记/同步全走父类既有路径）。 */
    @Override
    public void setItem(int logicalSlot, ItemStack stack) {
        if (isValidSlot(logicalSlot)) super.setItem(logicalSlot + storageOffset, stack);
    }

    /** 组件提交使用同一逻辑→物理槽映射，不写前置装备槽。 */
    @Override
    public boolean trySetItemExact(int logicalSlot, ItemStack stack) {
        if (!isValidSlot(logicalSlot)) return false;
        return super.trySetItemExact(logicalSlot + storageOffset, stack);
    }

    /**
     * 逻辑槽 → 物理槽（+ 装备槽偏移）。
     *
     * <p>对外通道（GUI 槽号 / 槽位同步包 / 运行时遥测键 / 客户端 tooltip 的
     * {@code getContainerSlot()}）全用物理槽；功能类内部用逻辑槽。
     * 不过这一层的后果是**显示整体偏一格**（真机「渲染和逻辑差了一格」）。</p>
     */
    @Override
    public int toPhysicalSlot(int logicalSlot) {
        return isValidSlot(logicalSlot) ? logicalSlot + storageOffset : -1;
    }

    /** 物理槽 → 逻辑槽（− 装备槽偏移）；GUI 交互（倒/汲水）靠它把槽号拉回存储格编号。 */
    @Override
    public int toLogicalSlot(int physicalSlot) {
        return physicalSlot >= storageOffset && physicalSlot < super.getSize()
            ? physicalSlot - storageOffset : -1;
    }

    // ── 容量/校验/模拟三通道过逻辑↔物理映射（2026-10-27 审查 P2-1，I-C4/I-C10）──
    // 父类三查询把传入槽直接当 handler 物理槽索引用；马族 storageOffset=1 时逻辑 L
    // 落在物理 L（= 逻辑 L-1，首格即马鞍）⇒ 鞍了鞍的带箱驴第 1 个箱子格永远无法被
    // 活漏斗/活流体写入（simulate=0）、getSlotLimit/isItemValid 偏一格。
    // 「新增前置槽必须一次性枚举全部跨边界点」——这三条是 I-C10 清单漏掉的通道。

    @Override
    public int getSlotLimit(int logicalSlot) {
        return isValidSlot(logicalSlot) ? super.getSlotLimit(logicalSlot + storageOffset) : 0;
    }

    @Override
    public boolean isItemValid(int logicalSlot, ItemStack stack) {
        return isValidSlot(logicalSlot) && super.isItemValid(logicalSlot + storageOffset, stack);
    }

    @Override
    public int simulateInsertItem(int logicalSlot, ItemStack stack) {
        return isValidSlot(logicalSlot) ? super.simulateInsertItem(logicalSlot + storageOffset, stack) : 0;
    }

    @Override
    public int simulateExtractItem(int logicalSlot, int amount) {
        return isValidSlot(logicalSlot) ? super.simulateExtractItem(logicalSlot + storageOffset, amount) : 0;
    }

    @Override
    public boolean supportsExactWrite(int logicalSlot) {
        return isValidSlot(logicalSlot) && super.supportsExactWrite(logicalSlot + storageOffset);
    }

    @Override
    public void syncSlotToClients(int logicalSlot, ItemStack stack) {
        if (isValidSlot(logicalSlot)) super.syncSlotToClients(logicalSlot, stack);
    }

    /**
     * 容器级持久数据的宿主 = <b>实体本身</b>（流体 / 电力相位附件）。
     *
     * <p>BE 与 Entity 同为 {@link IAttachmentHolder} ⇒ 领域侧 writeback 不问类型，
     * 只遍历宿主列表。实体附件持久化（NeoForge 明示 "written, and read from disc"）⇒
     * 船划到无人区块停 tick、区块卸载再回来，附件里的数据还在。</p>
     */
    @Override
    public List<IAttachmentHolder> getDataHosts() {
        return List.of(entity);
    }

    /**
     * 锚点 = 实体本身（船 / 矿车）。
     *
     * <p>⚠️ <b>必须覆写</b>：本类 {@link #getBlockPos()} 刻意返回 null，且实体容器没有
     * 「主人」⇒ 走默认实现会退化成「没有锚点」，让所有需要世界锚点的功能在船上静默失效
     * （2026-10-23 普查发现的缺口）。</p>
     */
    @Override
    public com.qiqi.li.living.container.ContainerAnchor getAnchor() {
        return new com.qiqi.li.living.container.ContainerAnchor.AtEntity(entity);
    }

    /**
     * 恒为 {@code null} —— 实体容器<b>不是方块容器</b>（见类注释决策 ②：
     * 防船停箱子上被信标误判；语义与 {@link ItemEntityContainerContext} 的
     * 「{@code getBlockPos()} 默认返回 null」一致）。
     *
     * <p>覆写而不是沿用父类（父类返回 positions 首元素）—— 父类那个返回值对
     * 「方块容器」是正确的，对本类不是。</p>
     */
    @Override
    public BlockPos getBlockPos() {
        return null;
    }

    private static IItemHandler handlerOf(Entity entity) {
        IItemHandler handler = entity.getCapability(Capabilities.ItemHandler.ENTITY);
        if (handler == null) {
            throw new IllegalStateException("实体 " + entity.getType()
                + " 无 ItemHandler.ENTITY 能力 —— 白名单与 NeoForge 注册面不一致（I-C7：不得静默继续）");
        }
        return handler;
    }
}
