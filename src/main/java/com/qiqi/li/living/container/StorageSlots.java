package com.qiqi.li.living.container;

import com.qiqi.li.living.util.DoubleChestPositions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.AbstractChestedHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.VanillaHopperItemHandler;
import net.neoforged.neoforge.items.wrapper.CombinedInvWrapper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerInvWrapper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.List;

/** 普通储物格的归属与邻接；不以内容、容量或屏幕位置证明槽位映射。 */
public final class StorageSlots {
    private static final int PLAYER_FIRST = 9;
    private static final int PLAYER_END = 36;
    @Nullable private static final Field PLAYER_WRAPPER_PARTS = findPlayerWrapperParts();

    private StorageSlots() {}

    /** 当前调用内的真实 tick 写入目标，不得跨菜单或 tick 保留。 */
    public record Target(ContainerContext context, int slot) {}

    private record Cell(Container backing, int index) {
        boolean same(@Nullable Cell other) {
            return other != null && backing == other.backing && index == other.index;
        }
    }

    private record Grid(int first, int end, int width) {
        boolean contains(int index) {
            return index >= first && index < end;
        }

        int upper(int index) {
            int above = index - width;
            return contains(index) && contains(above) ? above : -1;
        }
    }

    @Nullable
    public static Target resolve(ServerPlayer player, Slot slot) {
        AbstractContainerMenu menu = player.containerMenu;
        if (!isMenuStorage(menu, slot) || !menu.stillValid(player)
                || !(player.level() instanceof ServerLevel level)) return null;
        int index = slot.getContainerSlot();
        Container backing = slot.container;
        if (backing == player.getInventory()) {
            IItemHandler handler = player.getCapability(Capabilities.ItemHandler.ENTITY);
            return handler == null ? null : target(ContainerLivingItemHandler.buildContext(handler, player.getInventory(), level), index);
        }
        if (backing instanceof PlayerEnderChestContainer && backing == player.getEnderChestInventory()) {
            return target(ContainerContexts.resolve(player, slot), index);
        }
        if (backing instanceof BlockEntity || backing.getClass() == CompoundContainer.class) {
            Cell cell = cell(backing, index);
            if (cell == null || !(cell.backing() instanceof BlockEntity be) || blockWidth(be) == 0
                    || !current(level, be)) return null;
            SimpleContainerContext ctx = blockContext(level, be);
            return ctx == null || !sameBlockGrid(backing, ctx, be) ? null : blockTarget(ctx, be, cell);
        }
        var entity = EntityContainers.menuHostEntity(menu, slot);
        if (entity == null || entity.level() != level || !entity.isAlive()
                || vehicleWidth(entity.getType()) == 0 && !(entity instanceof AbstractChestedHorse)) return null;
        Container expected = entity instanceof AbstractChestedHorse horse ? horse.getInventory()
            : entity instanceof ContainerEntity container ? container : null;
        if (backing != expected) return null;
        EntityContainerContext ctx = EntityContainers.createContext(entity, level);
        return ctx == null ? null : target(ctx, ctx.toLogicalSlot(index));
    }

    /** 把能力侧槽映射到当前无侧 tick 视图。调用方仍须用原能力执行抽取准入。 */
    @Nullable
    public static Target resolve(Level level, BlockPos pos, @Nullable Direction side, IItemHandler handler, int slot) {
        if (!(level instanceof ServerLevel) || !level.hasChunkAt(pos) || handler == null
                || slot < 0 || slot >= handler.getSlots()) return null;
        BlockEntity source = level.getBlockEntity(pos);
        if (source == null || !current(level, source) || blockWidth(source) == 0) return null;
        Cell from = capabilityCell(handler, slot, source, side);
        if (from == null) return null;
        IItemHandler live = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        if (live == null || slot >= live.getSlots() || !from.same(capabilityCell(live, slot, source, side))) return null;
        SimpleContainerContext ctx = blockContext(level, source);
        return ctx == null ? null : blockTarget(ctx, source, from);
    }

    public static boolean isStorage(ContainerContext ctx, int slot) {
        Grid grid = tickGrid(ctx);
        return grid != null && grid.contains(slot) && ctx.supportsItemComponentWrite(slot);
    }

    /** 同一库存的逻辑产出槽；首行或无法证明时返回 -1。 */
    public static int upper(ContainerContext ctx, int slot) {
        Grid grid = tickGrid(ctx);
        if (grid == null || !grid.contains(slot)) return -1;
        int above = grid.upper(slot);
        return above >= 0 && ctx.supportsItemComponentWrite(slot) && ctx.supportsItemComponentWrite(above) ? above : -1;
    }

    /** 首行也是有效储物格；客户端只认已知原版网格与真实菜单槽。 */
    public static boolean isMenuStorage(AbstractContainerMenu menu, Slot slot) {
        if (!inMenu(menu, slot)) return false;
        Grid grid = menuGrid(menu, slot);
        return grid != null && grid.contains(slot.getContainerSlot());
    }

    /** 返回同一原生库存的实际菜单槽；缺席或有重复映射时返回 null。 */
    @Nullable
    public static Slot upper(AbstractContainerMenu menu, Slot slot) {
        if (!inMenu(menu, slot)) return null;
        Grid grid = menuGrid(menu, slot);
        if (grid == null) return null;
        int above = grid.upper(slot.getContainerSlot());
        if (above < 0) return null;
        Slot result = null;
        for (Slot candidate : menu.slots) {
            if (candidate.container != slot.container || candidate.getContainerSlot() != above
                    || !isMenuStorage(menu, candidate)) continue;
            if (result != null) return null;
            result = candidate;
        }
        return result;
    }

    private static boolean inMenu(@Nullable AbstractContainerMenu menu, @Nullable Slot slot) {
        return menu != null && slot != null && slot.index >= 0 && slot.index < menu.slots.size()
            && menu.slots.get(slot.index) == slot && slot.isActive();
    }

    @Nullable
    private static Grid menuGrid(AbstractContainerMenu menu, Slot slot) {
        Container backing = slot.container;
        if (slot.getClass() == Slot.class && backing instanceof Inventory) {
            return new Grid(PLAYER_FIRST, PLAYER_END, 9);
        }
        if (slot.getClass() == Slot.class && menu.getClass() == ChestMenu.class
                && ((ChestMenu) menu).getContainer() == backing) {
            return new Grid(0, ((ChestMenu) menu).getRowCount() * 9, 9);
        }
        if (slot.getClass() == ShulkerBoxSlot.class && menu.getClass() == ShulkerBoxMenu.class
                && hasNativeBacking(menu, backing)) {
            return new Grid(0, 27, 9);
        }
        if (slot.getClass() != Slot.class || backing instanceof Inventory) return null;
        if (menu.getClass() == DispenserMenu.class && hasNativeBacking(menu, backing)) return new Grid(0, 9, 3);
        if (menu.getClass() == HopperMenu.class && hasNativeBacking(menu, backing)) return new Grid(0, 5, 5);
        if (menu.getClass() == HorseInventoryMenu.class
                && EntityContainers.menuHostEntity(menu, slot) instanceof AbstractChestedHorse horse
                && horse.hasChest() && horse.getInventoryColumns() > 0
                && (backing == horse.getInventory() || backing.getClass() == SimpleContainer.class
                    && horse.level().isClientSide && slot.index == slot.getContainerSlot() + 1)) {
            int columns = horse.getInventoryColumns();
            return new Grid(1, 1 + 3 * columns, columns);
        }
        return null;
    }

    /** 这些菜单的构造器先放原生仓格；其余槽不得借用该网格。 */
    private static boolean hasNativeBacking(AbstractContainerMenu menu, Container backing) {
        return menu.slots.getFirst().container == backing && menu.slots.getFirst().getContainerSlot() == 0;
    }

    @Nullable
    private static Target target(@Nullable ContainerContext ctx, int logical) {
        return ctx != null && isStorage(ctx, logical) ? new Target(ctx, logical) : null;
    }

    @Nullable
    private static Grid tickGrid(ContainerContext context) {
        if (!(context instanceof SimpleContainerContext ctx) || ctx.isRuntimeCacheInvalidated()) return null;
        IItemHandler handler = ctx.storageHandler();
        Inventory inventory = ctx.getInventory();
        if (inventory != null) {
            return inventory.player.getInventory() == inventory && inventory.player.level() == ctx.getLevel()
                    && handler.getSlots() >= PLAYER_END && playerBacking(handler) == inventory
                    && playerBacking(inventory.player.getCapability(Capabilities.ItemHandler.ENTITY)) == inventory
                ? new Grid(PLAYER_FIRST, PLAYER_END, 9) : null;
        }
        if (ctx instanceof EnderChestContainerContext ender) {
            return ender.getOwner().level() == ctx.getLevel() && nativeInventory(handler) == ender.getOwner().getEnderChestInventory()
                ? new Grid(0, ctx.getSize(), 9) : null;
        }
        if (ctx instanceof EntityContainerContext entityCtx) {
            var entity = entityCtx.getEntity();
            if (!entity.isAlive() || entity.level() != ctx.getLevel()) return null;
            if (entity instanceof AbstractChestedHorse horse) {
                int columns = horse.getInventoryColumns();
                return horse.hasChest() && columns > 0 && nativeInventory(handler) == horse.getInventory()
                    ? new Grid(0, ctx.getSize(), columns) : null;
            }
            int width = vehicleWidth(entity.getType());
            return width > 0 && nativeInventory(handler) == entity ? new Grid(0, ctx.getSize(), width) : null;
        }
        var entities = ctx.getAssociatedBlockEntities();
        if (entities.isEmpty() || !(ctx.getLevel() instanceof ServerLevel level)) return null;
        BlockEntity first = entities.getFirst();
        int width = blockWidth(first);
        if (width == 0 || !current(level, first)) return null;
        if (entities.size() == 1) {
            if (!DoubleChestPositions.find(level, first.getBlockPos()).isEmpty()
                    || !liveSingleHandler(ctx, level, first)) return null;
        } else if (entities.size() != 2 || !liveDoubleHandler(ctx, level, first, entities.get(1))) return null;
        return new Grid(0, ctx.getSize(), width);
    }

    private static boolean liveSingleHandler(SimpleContainerContext ctx, ServerLevel level, BlockEntity be) {
        IItemHandler live = level.getCapability(Capabilities.ItemHandler.BLOCK, be.getBlockPos(), null);
        return be instanceof Container && new Cell((Container) be, 0).same(capabilityCell(ctx.storageHandler(), 0, be, null))
            && new Cell((Container) be, 0).same(capabilityCell(live, 0, be, null));
    }

    private static boolean liveDoubleHandler(SimpleContainerContext ctx, ServerLevel level, BlockEntity first, BlockEntity second) {
        if (!(first instanceof ChestBlockEntity) || !(second instanceof ChestBlockEntity) || !current(level, second)
                || !DoubleChestPositions.find(level, first.getBlockPos()).equals(ctx.getAssociatedBlockPositions())
                || !DoubleChestPositions.find(level, second.getBlockPos()).equals(ctx.getAssociatedBlockPositions())) return false;
        BlockEntity[] pair = chestHalves(nativeInventory(ctx.storageHandler()));
        if (!isPair(pair, first, second)) return false;
        for (BlockEntity be : List.of(first, second)) {
            IItemHandler live = level.getCapability(Capabilities.ItemHandler.BLOCK, be.getBlockPos(), null);
            BlockEntity[] ordered = chestHalves(nativeInventory(live));
            if (ordered == null || ordered[0] != pair[0] || ordered[1] != pair[1]) return false;
        }
        return true;
    }

    private static boolean current(Level level, BlockEntity be) {
        return be.getLevel() == level && !be.isRemoved() && level.hasChunkAt(be.getBlockPos())
            && level.getBlockEntity(be.getBlockPos()) == be;
    }

    @Nullable
    private static SimpleContainerContext blockContext(Level level, BlockEntity be) {
        for (BlockPos pos : DoubleChestPositions.find(level, be.getBlockPos())) {
            if (!level.hasChunkAt(pos)) return null;
        }
        return ContainerLivingItemHandler.resolveContextAt(level, be.getBlockPos(), null) instanceof SimpleContainerContext ctx
            ? ctx : null;
    }

    private static boolean sameBlockGrid(Container menuBacking, SimpleContainerContext ctx, BlockEntity be) {
        var hosts = ctx.getAssociatedBlockEntities();
        return hosts.size() == 1 && hosts.getFirst() == be && menuBacking == be
            || hosts.size() == 2 && isPair(chestHalves(menuBacking), hosts.getFirst(), hosts.get(1));
    }

    @Nullable
    private static Target blockTarget(SimpleContainerContext ctx, BlockEntity be, Cell from) {
        Container backing = nativeInventory(ctx.storageHandler());
        int physical = backing == null
            ? (from.backing() == be && from.same(capabilityCell(ctx.storageHandler(), from.index(), be, null)) ? from.index() : -1)
            : indexOf(backing, from);
        return target(ctx, ctx.toLogicalSlot(physical));
    }

    @Nullable
    private static Cell capabilityCell(@Nullable IItemHandler handler, int index, BlockEntity host, @Nullable Direction side) {
        if (handler == null || index < 0 || index >= handler.getSlots()) return null;
        Container nativeInv = nativeInventory(handler);
        if (nativeInv != null) return cell(nativeInv, index);
        if (handler.getClass() == SidedInvWrapper.class && host instanceof WorldlyContainer container
                && new SidedInvWrapper(container, side).equals(handler)) {
            return cell(container, SidedInvWrapper.getSlot(container, index, side));
        }
        return null;
    }

    @Nullable
    private static Container nativeInventory(@Nullable IItemHandler handler) {
        return handler != null && (handler.getClass() == InvWrapper.class || handler.getClass() == VanillaHopperItemHandler.class)
            ? ((InvWrapper) handler).getInv() : null;
    }

    @Nullable
    private static Cell cell(Container backing, int index) {
        if (index < 0 || index >= backing.getContainerSize()) return null;
        if (!(backing instanceof CompoundContainer)) return new Cell(backing, index);
        BlockEntity[] pair = chestHalves(backing);
        if (pair == null) return null;
        Container first = (Container) pair[0];
        int split = first.getContainerSize();
        return index < split ? new Cell(first, index) : new Cell((Container) pair[1], index - split);
    }

    private static int indexOf(Container backing, Cell cell) {
        if (backing == cell.backing() && cell.index() < backing.getContainerSize()) return cell.index();
        BlockEntity[] pair = chestHalves(backing);
        if (pair == null || cell.index() < 0 || cell.index() >= cell.backing().getContainerSize()) return -1;
        if (pair[0] == cell.backing()) return cell.index();
        return pair[1] == cell.backing() ? ((Container) pair[0]).getContainerSize() + cell.index() : -1;
    }

    @Nullable
    private static BlockEntity[] chestHalves(@Nullable Container backing) {
        if (backing == null || backing.getClass() != CompoundContainer.class) return null;
        BlockEntity[] halves = ContainerContexts.reflectHalves(backing);
        return halves != null && halves[0] instanceof ChestBlockEntity && halves[1] instanceof ChestBlockEntity
            && halves[0] != halves[1] ? halves : null;
    }

    private static boolean isPair(@Nullable BlockEntity[] pair, BlockEntity first, BlockEntity second) {
        return pair != null && (pair[0] == first && pair[1] == second || pair[0] == second && pair[1] == first);
    }

    private static int blockWidth(BlockEntity be) {
        if (!(be instanceof Container container)) return 0;
        var type = be.getType();
        return type == BlockEntityType.CHEST || type == BlockEntityType.TRAPPED_CHEST || type == BlockEntityType.BARREL
            || type == BlockEntityType.SHULKER_BOX || type == BlockEntityType.HOPPER
            || type == BlockEntityType.DISPENSER || type == BlockEntityType.DROPPER
            ? Math.max(0, BuiltInContainerLayouts.columnsOf(container)) : 0;
    }

    private static int vehicleWidth(EntityType<?> type) {
        if (type == EntityType.CHEST_BOAT || type == EntityType.CHEST_MINECART) return 9;
        return type == EntityType.HOPPER_MINECART ? 5 : 0;
    }

    @Nullable
    private static Inventory playerBacking(@Nullable IItemHandler handler) {
        if (handler == null) return null;
        if (handler.getClass() == InvWrapper.class && ((InvWrapper) handler).getInv() instanceof Inventory inv) return inv;
        if (handler.getClass() == PlayerMainInvWrapper.class) return ((PlayerMainInvWrapper) handler).getInventoryPlayer();
        if (handler.getClass() != PlayerInvWrapper.class || PLAYER_WRAPPER_PARTS == null) return null;
        try {
            IItemHandlerModifiable[] parts = (IItemHandlerModifiable[]) PLAYER_WRAPPER_PARTS.get(handler);
            return parts.length > 0 && parts[0].getClass() == PlayerMainInvWrapper.class
                ? ((PlayerMainInvWrapper) parts[0]).getInventoryPlayer() : null;
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    @Nullable
    private static Field findPlayerWrapperParts() {
        // CombinedInvWrapper 无公开子视图；布局变化或禁止反射时必须关闭玩家能力映射。
        Field match = null;
        for (Field field : CombinedInvWrapper.class.getDeclaredFields()) {
            if (field.getType() != IItemHandlerModifiable[].class) continue;
            if (match != null) return null;
            match = field;
        }
        return match != null && match.trySetAccessible() ? match : null;
    }
}
