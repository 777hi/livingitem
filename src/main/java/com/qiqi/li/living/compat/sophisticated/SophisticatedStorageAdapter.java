package com.qiqi.li.living.compat.sophisticated;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

import com.qiqi.li.living.container.ItemFormContainers;
import com.qiqi.li.living.interaction.MenuActionAccess;
import com.qiqi.li.living.interaction.MenuActionAccess.Decision;
import com.qiqi.li.logging.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** 精妙存储的单方块宿主、普通库存动作与放置态布局。 */
public final class SophisticatedStorageAdapter implements MenuActionAccess.Resolver, ItemFormContainers.Source {
    private static final String STORAGE = "net.p3pp3rf1y.sophisticatedstorage.";
    private static final String CORE = "net.p3pp3rf1y.sophisticatedcore.";
    private static final String MENU = STORAGE + "common.gui.StorageContainerMenu";
    private static final String CHEST = STORAGE + "block.ChestBlockEntity";
    private static final String STORAGE_SLOT = CORE + "common.gui.StorageInventorySlot";
    private static final String DEFAULT_PART = CORE + "inventory.IInventoryPartHandler$Default";

    private static final Map<MethodKey, Optional<Method>> METHODS = new ConcurrentHashMap<>();
    private record MethodKey(Class<?> type, String name, boolean indexed) {}
    private record Grid(IItemHandler inventory, int columns) {}
    private record Host(BlockEntity blockEntity, Grid grid) {}

    @Override
    public boolean supports(AbstractContainerMenu menu) {
        return hasType(menu.getClass(), MENU);
    }

    public List<BlockPos> resolve(AbstractContainerMenu menu, Slot slot, Level expectedLevel) {
        if (!supports(menu) || !isStorageSlot(slot)) return List.of();
        try {
            Host host = host(menu);
            return host != null && host.blockEntity().getLevel() == expectedLevel
                && matches(menu, slot, host.grid().inventory())
                ? List.of(host.blockEntity().getBlockPos()) : List.of();
        } catch (ReflectiveOperationException | RuntimeException e) {
            ModLog.CONTAINER.debug("[SophisticatedStorage] 菜单槽归属解析失败：{}", e.toString());
            return List.of();
        }
    }

    @Override
    public Decision check(MenuActionAccess.Request request) {
        Slot target = request.target();
        if (target.container == request.player().getInventory()) {
            if (!MenuActionAccess.standardSlot(request.player(), target)) return Decision.UNKNOWN;
            for (int logical : request.logicalSlots()) {
                Slot slot = MenuActionAccess.scopeSlot(request, logical);
                if (slot == null || slot.container != target.container
                        || !MenuActionAccess.standardSlot(request.player(), slot)) return Decision.DENY;
            }
            return Decision.ALLOW;
        }
        if (!isStorageSlot(target)) return Decision.DENY;

        try {
            Host host = host(request.menu());
            if (host == null || host.blockEntity().getLevel() != request.player().level()) return Decision.DENY;
            IItemHandler inventory = host.grid().inventory();
            if (!accessible(request.menu(), target, inventory) || !hasPlainInventory(inventory)) {
                return Decision.DENY;
            }
            if (!request.logicalSlots().isEmpty()) {
                var ctx = request.context();
                if (ctx == null || ctx.getLevel() != host.blockEntity().getLevel()
                        || !ctx.getAssociatedBlockPositions().equals(List.of(host.blockEntity().getBlockPos()))) {
                    return Decision.DENY;
                }
                for (int logical : request.logicalSlots()) {
                    Slot slot = MenuActionAccess.scopeSlot(request, logical);
                    if (slot == null || !accessible(request.menu(), slot, inventory)) return Decision.DENY;
                }
            }
            return Decision.ALLOW;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ModLog.CONTAINER.debug("[SophisticatedStorage] 菜单动作访问 API 失败：{}", e.toString());
            return Decision.UNKNOWN;
        }
    }

    @Nullable
    private static Host host(AbstractContainerMenu menu) throws ReflectiveOperationException {
        if (!(call(menu, "getStorageBlockEntity") instanceof BlockEntity be)
                || !isOrdinaryStorage(be) || be.isRemoved() || !(be.getLevel() instanceof ServerLevel level)) {
            return null;
        }
        BlockPos pos = be.getBlockPos();
        var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
            SectionPos.blockToSectionCoord(pos.getZ()));
        if (chunk == null || chunk.getBlockEntities().get(pos) != be) return null;
        Object wrapper = call(be, "getStorageWrapper");
        if (wrapper != call(menu, "getStorageWrapper")) return null;
        Grid grid = grid(wrapper);
        if (grid == null || grid.inventory().getSlots() != (int) call(menu, "getNumberOfStorageInventorySlots")) {
            return null;
        }
        // 自动化能力可能套过滤，不要求与 GUI handler 同一实例，但两边槽空间必须一致。
        IItemHandler capability = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        return capability != null && capability.getSlots() == grid.inventory().getSlots()
            ? new Host(be, grid) : null;
    }

    private static boolean isOrdinaryStorage(BlockEntity be) throws ReflectiveOperationException {
        String type = be.getClass().getName();
        if (type.equals(CHEST)) {
            var state = be.getBlockState();
            if (!state.hasProperty(BlockStateProperties.CHEST_TYPE)
                    || state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) return false;
        } else if (!type.equals(STORAGE + "block.BarrelBlockEntity")
                && !type.equals(STORAGE + "block.ShulkerBoxBlockEntity")) {
            return false;
        }
        return !(boolean) call(be, "isLinkedStorage") && !(boolean) call(be, "isBeingUpgraded");
    }

    @Nullable
    private static Grid grid(Object wrapper) throws ReflectiveOperationException {
        if (!(call(wrapper, "getInventoryHandler") instanceof IItemHandler inventory)) return null;
        // Storage 的占列字段不保证 handler 同步缩槽；只声明已对齐的普通布局。
        if ((int) call(wrapper, "getColumnsTaken") != 0) return null;
        int slots = inventory.getSlots();
        int columns = slots <= 81 ? 9 : 12;
        int rows = (int) call(wrapper, "getNumberOfSlotRows");
        return slots > 0 && rows == Math.ceilDiv(slots, columns) ? new Grid(inventory, columns) : null;
    }

    private static boolean isStorageSlot(Slot slot) {
        return slot instanceof SlotItemHandler && hasType(slot.getClass(), STORAGE_SLOT);
    }

    private static boolean matches(AbstractContainerMenu menu, Slot slot, IItemHandler inventory)
            throws ReflectiveOperationException {
        int index = slot.index;
        return slot.isActive() && index >= 0 && index < menu.slots.size() && index < inventory.getSlots()
            && menu.slots.get(index) == slot && slot.getContainerSlot() == index
            && slot instanceof SlotItemHandler handler && handler.getItemHandler() == inventory
            && (boolean) call(menu, "isStorageInventorySlot", index);
    }

    private static boolean accessible(AbstractContainerMenu menu, Slot slot, IItemHandler inventory)
            throws ReflectiveOperationException {
        return isStorageSlot(slot) && matches(menu, slot, inventory)
            && (boolean) call(inventory, "isSlotAccessible", slot.getContainerSlot());
    }

    /** 流体会越过点击格；按当前槽位的实际分区核验，分区记录的容量可能滞后于升档。 */
    private static boolean hasPlainInventory(IItemHandler inventory) throws ReflectiveOperationException {
        Object partitioner = call(inventory, "getInventoryPartitioner");
        int slots = inventory.getSlots();
        for (int slot = 0; slot < slots; slot++) {
            Object part = call(partitioner, "getPartBySlot", slot);
            if (part == null || !part.getClass().getName().equals(DEFAULT_PART)) return false;
        }
        return true;
    }

    @Override
    public boolean isContainerItem(ItemStack stack) {
        return false;
    }

    @Override
    @Nullable
    public IItemHandler contentHandler(ItemStack stack) {
        return null;
    }

    @Override
    public int columnsOfBlockEntity(BlockEntity be) {
        try {
            if (!isOrdinaryStorage(be)) return 0;
            Grid grid = grid(call(be, "getStorageWrapper"));
            return grid == null ? 0 : grid.columns();
        } catch (ReflectiveOperationException | RuntimeException e) {
            ModLog.CONTAINER.debug("[SophisticatedStorage] 放置态布局 API 失败：{}", e.toString());
            return 0;
        }
    }

    private static boolean hasType(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            if (current.getName().equals(name)) return true;
        }
        return false;
    }

    private static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        var key = new MethodKey(target.getClass(), name, args.length != 0);
        Method method = METHODS.computeIfAbsent(key, SophisticatedStorageAdapter::findMethod)
            .orElseThrow(() -> new NoSuchMethodException(key.type().getName() + "." + name));
        return method.invoke(target, args);
    }

    private static Optional<Method> findMethod(MethodKey key) {
        try {
            return Optional.of(key.indexed() ? key.type().getMethod(key.name(), int.class)
                : key.type().getMethod(key.name()));
        } catch (NoSuchMethodException e) {
            return Optional.empty();
        }
    }
}
