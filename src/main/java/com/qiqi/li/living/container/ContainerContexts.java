package com.qiqi.li.living.container;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

import com.qiqi.li.living.util.DoubleChestPositions;

/**
 * 多方块容器<b>边界带身份解析</b>共享内核（Q6，2026-10-04）。
 *
 * <h3>为什么存在</h3>
 * <p>原版 / NeoForge 的多方块容器（大箱子）<b>没有统一身份句柄</b> ——
 * {@code Container} 实例、{@code BlockEntity}+位置、合并 {@code IItemHandler} 三个视图
 * <b>互不可达</b>（{@code CompoundContainer} 不给两半访问器、菜单不暴露位置）。
 * 于是每个需要「菜单槽位 / 同步 / 世界 ↔ 容器状态」的消费者都被迫各解一遍，
 * 教训还散落四处（hopper §10.25/§6.4、container-compatibility、changelog）。</p>
 *
 * <p><b>tick 主链路不乱</b>（上下文以 positions/BEs/合并 handler 单一事实构建）；
 * 乱的是<b>边界带</b> —— GUI 级新功能每个都重新踩一遍。本类把边界带收敛到一处。</p>
 *
 * <h3>收编原则：搬家不是重写</h3>
 * <p>本类的每个方法都是<b>已验证的现成实现</b>的迁移（含各自的坑位注释），
 * 消费者改走本入口（或保留薄委托）。</p>
 *
 * <p>批次 A（2026-10-04）收编服务端 {@link #resolve}；
 * 批次 B（2026-10-04）补 {@link #isSameSlotSpace}（槽位体系探针）；
 * 批次 C（2026-10-04）的客户端槽位解析因 {@code LivingItemSlotWrapperAccessor} 是<b>客户端 Mixin</b>
 * （common 引用会让专用服务端崩）⇒ <b>不能放本类</b>，实装为
 * {@code com.qiqi.li.client.util.ClientSlotResolve}（被迫分居两侧）。</p>
 */
public final class ContainerContexts {

    private static final Map<Class<?>, Field[]> COMPOUND_FIELDS = new ConcurrentHashMap<>();

    private ContainerContexts() {}

    // ── resolve：菜单槽位 → tick 循环里的那个上下文 ──────────────

    /**
     * 从菜单槽位反查它所属容器的 <b>tick 上下文</b>（容器键与 {@code processContainerAt}
     * 的构建规则一致 ⇒ 同一容器同一键）。不支持的类型返回 {@code null}。
     *
     * <p>规则镜像 {@code ContainerLivingItemHandler.processContainerAt}：</p>
     * <ul>
     *   <li>玩家背包：{@code slot.container == player.getInventory()}</li>
     *   <li>单 BE 容器：{@code slot.container instanceof BlockEntity}</li>
     *   <li>原版大箱子：{@code CompoundContainer}（半箱无公开访问器 ⇒ 反射取两半，
     *       顺序经 {@link DoubleChestPositions#find} 规范化为 LEFT 在前，与 tick 构建同源）</li>
     *   <li>末影箱（F-1，2026-10-05）：{@code slot.container instanceof PlayerEnderChestContainer}
     *       —— 原版末影箱 GUI 的槽位容器<b>不是 BE</b>（这正是它原先走不进上面三分支的原因）
     *       ⇒ 构造 {@link EnderChestContainerContext}，键 = {@code player_<uuid>_ender_chest}，
     *       与 tick 路径 {@code processEnderChest} 同源</li>
     *   <li><b>模组容器</b>（2026-10-19）：以上都不命中 ⇒ 问<b>菜单</b>自己是哪个方块
     *       （{@link MenuSlotOwners}，与 viewer 匹配同一套）⇒ 按位置构造 BE 上下文。
     *       ⚠️ 玩家背包槽位在分支 ① 已提前返回，所以模组 GUI 下方那条玩家物品栏
     *       不会被误并进方块容器</li>
     * </ul>
     */
    public static TickableContainerContext resolve(ServerPlayer player, Slot slot) {
        Level level = player.level();
        Container container = slot.container;

        if (container == player.getInventory()) {
            IItemHandler handler = player.getCapability(Capabilities.ItemHandler.ENTITY);
            if (handler == null) return null;
            return new SimpleContainerContext(handler, player.getInventory(), new ArrayList<>(),
                new ArrayList<>(), level);
        }

        if (container instanceof BlockEntity be) {
            if (be.getLevel() == null) return null;
            return beContext(level, List.of(be.getBlockPos()), List.of(be));
        }

        if (container instanceof CompoundContainer) {
            return compoundContext(level, container);
        }

        // 末影箱（F-1，2026-10-05）：原版末影箱 GUI 的槽位容器是 PlayerEnderChestContainer
        // （不是 BE）—— 这正是它走不进上面三分支的原因。与 tick 路径（processEnderChest）同源构造。
        if (container instanceof PlayerEnderChestContainer) {
            PlayerEnderChestContainer enderChest = player.getEnderChestInventory();
            if (enderChest == null) return null;
            return new EnderChestContainerContext(new InvWrapper(enderChest), player, level);
        }

        // 实体容器（2026-10-21）：船/矿车的槽位 container 就是实体本身（ContainerEntity
        // extends Container ⇒ ChestBoat#createMenu 传 this）；驴/骡的菜单存 horse 字段
        // （槽位 container 是 NeoForge 的匿名 InvWrapper ⇒ 走 accessor）。
        // ⚠️ 不绕位置：GUI 开着的时候船可能正在移动，而位置快照只在 ctx 构造那一刻有效。
        // ⚠️ 放在菜单位置分支【之前】：菜单位置分支按 getBlockEntity(pos) 反查，实体位置上
        //    没有 BE ⇒ 对它恒 null，必须由本分支先接住。
        Entity containerEntity = EntityContainers.menuHostEntity(player.containerMenu, slot);
        if (containerEntity != null) {
            if (containerEntity.level() != level || !(level instanceof ServerLevel serverLevel)
                    || EntityContainers.menuPhysicalSlot(containerEntity, player.containerMenu, slot) < 0) {
                return null;
            }
            return EntityContainers.createContext(containerEntity, serverLevel);
        }
        // ⚠️ 形状是实体容器、却被双闸（能力面）拦下 ⇒ 到此为止（2026-11-05）。
        //    继续走下面的菜单位置分支会按 getBlockEntity(实体位置) 反查，矿车/船恰好停在
        //    箱子上时就会误判成那个方块容器 —— 这条落点是准入修复后才第一次开放的。
        if (container instanceof net.minecraft.world.entity.vehicle.ContainerEntity) {
            return null;
        }

        // 物品/子容器菜单先按来源认领，不能按菜单的外层位置误认成 parent BE。
        ItemFormContainerContext itemContext = ItemFormContainers.contextOf(player.containerMenu, player);
        if (itemContext != null) return itemContext;
        // 明确的物品菜单解析失败不能退成外层 BE，也不能猜玩家携带的其它容器。
        if (ItemFormContainers.isItemContentMenu(player.containerMenu, player)) return null;

        // 模组容器（2026-10-19，I-C5 收尾）：槽位容器可能是 NeoForge SlotItemHandler 的
        // 每槽匿名 Container ⇒ 上面四条全不命中。改问**菜单**自己是哪个方块——
        // 与 MenuSlotOwners（viewer 匹配）同一套解析，避免「能 tick、不能交互」。
        //
        // ⚠️ 只在前面都不命中时才走：玩家背包槽位已在分支 ① 提前返回，
        //    所以背包 GUI 下方的玩家物品栏区仍解析为玩家背包，不会被误并进方块容器。
        List<BlockPos> resolved = MenuSlotOwners.resolve(player.containerMenu, slot, level);
        if (!resolved.isEmpty()) {
            List<BlockEntity> resolvedBes = new ArrayList<>();
            for (BlockPos pos : resolved) {
                if (level.getBlockEntity(pos) instanceof BlockEntity be) resolvedBes.add(be);
            }
            if (!resolvedBes.isEmpty()) return beContext(level, resolved, resolvedBes);
        }

        // 旧来源保留末端 Handle 消费路径；没有宿主证据，不借查看者的位置。
        ItemFormContainers.Handle handle = ItemFormContainers.handleOf(player.containerMenu, player);
        return handle == null ? null : new ItemFormContainerContext(
            handle.handler(), handle.containerUuid(), level, handle.columns(), null);
    }

    public record DemandMenuHost(List<BlockEntity> blockEntities, boolean mayPin) {}

    /** 仅用菜单槽持有的实际宿主证明唯一逻辑容器，不查询槽内容或能力。 */
    @Nullable
    public static DemandMenuHost resolveDemandMenu(ServerPlayer player, AbstractContainerMenu menu) {
        return resolveDemandMenu(player, menu, true);
    }

    /**
     * @param withPin 是否顺带计算「能否单独开启主动扫描」。开箱登记只用宿主，传 {@code false}
     *                避免多一次能力面查询；pin 查询 / 设置传 {@code true}。
     */
    @Nullable
    static DemandMenuHost resolveDemandMenu(ServerPlayer player, AbstractContainerMenu menu, boolean withPin) {
        if (menu == null || menu != player.containerMenu || menu == player.inventoryMenu || !menu.stillValid(player)) {
            return null;
        }
        ServerLevel level = player.serverLevel();
        // 逐槽归属：结构化快路径 + 联动模块注册的逐槽解析器（不回落实体 / 菜单级位置）。
        // ⚠️ 不能按 slot.container 去重：所有 SlotItemHandler 共用同一个静态 emptyInventory。
        Set<Object> seenOwners = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<BlockPos> positions = new LinkedHashSet<>();
        for (Slot slot : menu.slots) {
            if (slot.container == player.getInventory()) continue;
            Object ownerKey = slot instanceof SlotItemHandler handlerSlot
                ? handlerSlot.getItemHandler() : slot.container;
            if (seenOwners.contains(ownerKey)) continue;
            List<BlockPos> owners = MenuSlotOwners.resolveBlockSlotOwners(menu, slot, level);
            if (owners.isEmpty()) continue;   // 非存储槽 / 无法证明：不记去重键，同 handler 的后续槽仍可命中
            seenOwners.add(ownerKey);
            positions.addAll(owners);
            if (positions.size() > 2) return null;
        }
        if (positions.isEmpty()) return null;

        List<BlockEntity> hosts = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            BlockEntity host = level.getBlockEntity(pos);
            if (host == null) return null;
            hosts.add(host);
        }
        for (BlockEntity host : hosts) {
            BlockPos pos = host.getBlockPos();
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (host.isRemoved() || host.getLevel() != level || chunk == null
                    || chunk.getBlockEntity(pos, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.CHECK) != host) {
                return null;
            }
        }
        List<BlockEntity> ordered = List.copyOf(hosts);
        List<BlockPos> halves = DoubleChestPositions.find(level, ordered.getFirst().getBlockPos());
        if (halves.isEmpty()) {
            if (ordered.size() != 1) return null;
        } else {
            if (halves.size() != 2 || ordered.size() != 2
                    || !halves.contains(ordered.get(0).getBlockPos()) || !halves.contains(ordered.get(1).getBlockPos())) {
                return null;
            }
            if (!ordered.getFirst().getBlockPos().equals(halves.getFirst())) {
                ordered = List.of(ordered.get(1), ordered.get(0));
            }
        }
        return new DemandMenuHost(ordered, withPin && canPinDemandMenu(player, level, ordered));
    }

    /**
     * 能否单独开启主动扫描（pin）—— 能力面 + 交互校验，不认方块实体 / 菜单的类型命名空间。
     *
     * <p>宿主身份已由 {@link #resolveDemandMenu} 用「结构化 + 注册逐槽解析器」证明；这里只确认
     * 它确实是可读写的方块容器（{@code ItemHandler.BLOCK}）、玩家仍能交互。原版容器额外走
     * {@code Container#stillValid}；第三方容器（如精妙存储）不实现原版 {@code Container}，
     * 以能力面为准。</p>
     */
    private static boolean canPinDemandMenu(ServerPlayer player, ServerLevel level, List<BlockEntity> hosts) {
        if (player.isSpectator()) return false;
        for (BlockEntity host : hosts) {
            BlockPos pos = host.getBlockPos();
            if (level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) return false;
            if (host instanceof Container inventory && !inventory.stillValid(player)) return false;
            if (!player.canInteractWithBlock(pos, 1.0) || !level.mayInteract(player, pos)) return false;
        }
        return true;
    }

    private static TickableContainerContext beContext(Level level, List<BlockPos> positions,
                                                      List<BlockEntity> blockEntities) {
        for (BlockEntity be : blockEntities) {
            if (be instanceof RandomizableContainerBlockEntity rc && rc.getLootTable() != null) return null;
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, positions.get(0), null);
        if (handler == null) return null;
        return new SimpleContainerContext(handler, null, new ArrayList<>(positions),
            new ArrayList<>(blockEntities), level);
    }

    /**
     * 大箱子：反射取 {@code CompoundContainer} 的两半（container1 / container2），
     * 顺序用 {@link DoubleChestPositions#find} 规范化（LEFT 在前，与 tick 构建的容器键一致）。
     */
    private static TickableContainerContext compoundContext(Level level, Container container) {
        BlockEntity[] halves = reflectHalves(container);
        if (halves == null) return null;

        List<BlockPos> doubleChestPos = DoubleChestPositions.find(level, halves[0].getBlockPos());
        if (doubleChestPos.isEmpty()) return null;

        List<BlockEntity> blockEntities = new ArrayList<>();
        for (BlockPos pos : doubleChestPos) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) return null;
            blockEntities.add(be);
        }
        return beContext(level, doubleChestPos, blockEntities);
    }

    /** 反射取 {@code CompoundContainer} 的两个 {@code Container} 半箱字段（结果按类缓存）。 */
    static BlockEntity[] reflectHalves(Container container) {
        Field[] fields = COMPOUND_FIELDS.computeIfAbsent(CompoundContainer.class, clazz -> {
            List<Field> found = new ArrayList<>();
            for (Field f : clazz.getDeclaredFields()) {
                if (f.getType() == Container.class) {
                    f.setAccessible(true);
                    found.add(f);
                }
            }
            return found.toArray(new Field[0]);
        });
        if (fields.length < 2) return null;
        try {
            Object a = fields[0].get(container);
            Object b = fields[1].get(container);
            if (a instanceof BlockEntity be1 && b instanceof BlockEntity be2) {
                return new BlockEntity[]{be1, be2};
            }
        } catch (IllegalAccessException e) {
            return null;
        }
        return null;
    }

    // ── 方块容器 viewer 匹配（I-C5）───

    static boolean isInDimension(ServerPlayer player, ResourceKey<Level> dimension) {
        Level playerLevel = player.level();
        return dimension != null && playerLevel != null && dimension.equals(playerLevel.dimension());
    }

    /** 按来源维度和菜单槽归属匹配；不要求方块实体实现原版 {@link Container}。 */
    public static boolean isViewingPositions(ServerPlayer player, ResourceKey<Level> dimension,
                                             Collection<BlockPos> positions) {
        if (positions == null || positions.isEmpty() || !isInDimension(player, dimension)) return false;
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == null || menu == player.inventoryMenu) return false;
        var blockSlots = MenuSlotOwners.blockSlots(player, menu, positions, player.level());
        for (Slot slot : menu.slots) {
            if (blockSlots.matches(slot)) return true;
        }
        return false;
    }

    /**
     * 玩家当前是否<b>正打开自己的末影箱界面</b>。
     *
     * <p><b>用途（2026-10-06 第 ③ 次泄漏修复）</b>：原版末影箱既不是 BE 也不在玩家
     * {@code Inventory} 里 ⇒ 流体快照派发无法像 BE 容器那样按位置匹配 viewer
     * 「菜单槽位是否属于该容器」，只能问「这个菜单是不是末影箱」。此前该分支
     * <b>不判 viewer</b>、每 tick 直发主人 ⇒ 玩家关掉末影箱打开普通箱子后，包仍在来，
     * 客户端 {@code chestLikeTarget} 提示被翻成 {@code ENDER_CHEST} ⇒
     * <b>末影箱的水渲染到别的箱子界面上</b>。</p>
     *
     * <p>判据（服务端侧真实容器可达，与 {@code LivingEnderChestFunction} 原有实现逐字一致）：
     * {@code menu instanceof ChestMenu && menu.getContainer() instanceof PlayerEnderChestContainer}。
     * 本类是<b>唯一实现点</b>，活化绑定与快照派发共用。</p>
     */
    public static boolean isViewingEnderChest(Player player) {
        return isEnderChestMenu(player.containerMenu);
    }

    /** 包级私有（供单测构造菜单替身）：菜单是否为末影箱菜单。 */
    static boolean isEnderChestMenu(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu chest && chest.getContainer() instanceof PlayerEnderChestContainer;
    }

    // ── isSameSlotSpace：Container 与 handler 是否共用同一套槽位编号 ──

    /**
     * 槽位体系一致性探针 —— {@code Container} 与 {@code IItemHandler} 是否共用同一套槽位编号。
     *
     * <p>多方块容器（大箱子）的两套槽位体系可能整体错位：{@code Container} 给单个半箱（27 槽），
     * {@code IItemHandler} 给合并（54 槽）。按逻辑槽位读写前先探一次，不过则回退 handler。</p>
     *
     * <p>两级判据，逐级加严，且<b>都不依赖「知道容器由几个方块组成」</b>（三方块 / 四块同样成立）：</p>
     * <ol>
     *   <li><b>槽位数一致</b> —— 不一致必然是「单体 vs 合并」；</li>
     *   <li><b>单槽交叉校验</b> —— 挡住「槽位数相同但映射不同」（如合并顺序相反）：
     *       比对同一槽位在两套体系里的「空/非空 + 物品」是否一致。</li>
     * </ol>
     *
     * <p>收编自 {@code SimpleContainerContext.isSameSlotSpaceAsHandler}（hopper §10.25 修复）。</p>
     */
    public static boolean isSameSlotSpace(Container container, IItemHandler handler, int slot) {
        int size = container.getContainerSize();
        if (size != handler.getSlots() || slot < 0 || slot >= size) return false;

        ItemStack viaContainer = container.getItem(slot);
        ItemStack viaHandler = handler.getStackInSlot(slot);
        if (viaContainer.isEmpty() || viaHandler.isEmpty()) {
            return viaContainer.isEmpty() && viaHandler.isEmpty();
        }
        return ItemStack.isSameItemSameComponents(viaContainer, viaHandler);
    }
}
