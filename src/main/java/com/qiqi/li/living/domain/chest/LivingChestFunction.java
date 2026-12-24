package com.qiqi.li.living.domain.chest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import com.qiqi.li.living.api.LivingItemActivation;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.TickContext;

/**
 * 活箱子的功能实现。
 *
 * <p>把红石容器里的活箱子变成「可装物品的箱子」：内容存于原版 {@code DataComponents.CONTAINER}
 * （因此取消活化<b>不清空</b>内容），提供 27 槽 / 16384 字节容量的存取、字节占用计算与取消活化掉落逻辑；
 * 同时向外提供 {@link #getItems} / {@link #insertItem} / {@link #extractItem} 等跨容器传输读写入口。</p>
 */
public class LivingChestFunction implements LivingItemFunction {

    // 不依赖容器网格：布局未知时照常运行。
    @Override public boolean requiresLayout() { return false; }

    public static final String ID = "living_chest";
    public static final int CHEST_SLOTS = 27;
    public static final int MAX_STORAGE_BYTES = 16384;

    /**
     * 能力面拿不到 registries 时的精确计量回退。
     * NeoForge 给 {@link RegistryAccess#EMPTY} 打了「查不到就回落 BuiltInRegistries」的补丁，
     * 因此它仍能序列化常见组件（见 {@code LivingChestInsertByteGateTest} 的 REGISTRIES）。
     */
    private static final net.minecraft.core.HolderLookup.Provider FALLBACK_REGISTRIES = RegistryAccess.EMPTY;

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.is(Items.CHEST) && LivingItemManager.isLivingItem(stack);
    }

    @Override
    public String getFunctionId() { return ID; }

    /**
     * 【活化时机】取消活化时把内容全部掉落 —— 原先写在网络包里。
     *
     * <p>⚠️ <b>无玩家时返回 {@code false} = 本次不做</b>（{@code onDeactivated} 的否决通道）。
     * 理由很窄：<b>掉落需要一个位置，而门面没有提供位置参数</b>，玩家是此刻唯一的坐标来源。
     * 拿不到就不做 —— 这是本功能自己的选择，框架只负责「否决 ⇒ 不清任何数据」。</p>
     *
     * <p>⚠️ 与内容安全无关：本功能的物品内容存在<b>原版 {@code DataComponents.CONTAINER}</b>，
     * 而它<b>不在</b> {@link #getOwnedComponentTypes()} 里 ⇒ 取消活化<b>不会</b>清空内容
     * （箱子只是变回普通箱子，里面东西还在）。返回 false 是因为「掉不出来」，
     * <b>不是</b>因为「会丢」。</p>
     *
     * <p>返回 {@code false} 的路径**不得已产生副作用**，所以拒绝发生在 {@code dropAllItems} 之前。</p>
     */
    @Override
    public boolean onDeactivated(ItemStack stack, Level level, @Nullable Player player,
            LivingItemActivation.Via via) {
        if (player == null) return false;           // 拿不到掉落位置 ⇒ 本次不做，框架不清数据
        dropAllItems(stack, player);
        return true;
    }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
        if (level.isClientSide) return;
    }

    @Override
    public void addToTooltip(Item.TooltipContext context,
                             Consumer<Component> tooltipAdder,
                             TooltipFlag flag,
                             ItemStack stack) {
        tooltipAdder.accept(Component.nullToEmpty(""));
        tooltipAdder.accept(Component.translatable("tooltip.livingitem.chest.status"));

        int usedBytes = getCurrentByteUsage(stack);
        if (usedBytes > 0) {
            String usedStr = formatByteSize(usedBytes);
            String maxStr = formatByteSize(MAX_STORAGE_BYTES);
            double percentage = (usedBytes * 100.0) / MAX_STORAGE_BYTES;
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.chest.bytes", usedStr, maxStr, String.format("%.1f", percentage)));
        }

        int usedSlots = countUsedSlots(stack);
        if (usedSlots > 0) {
            tooltipAdder.accept(Component.translatable(
                "tooltip.livingitem.chest.slots", usedSlots, CHEST_SLOTS));
        }
    }

    @Override
    public Set<DataComponentType<?>> getIgnoredComponentTypes() {
        return Set.of();
    }

    public static boolean isLivingChest(ItemStack stack) {
        return stack.is(Items.CHEST) && LivingItemManager.isLivingItem(stack);
    }

    public static int getCapacity(ContainerContext ctx) {
        return CHEST_SLOTS;
    }

    public static List<ItemStack> getItems(ItemStack chestStack) {
        ItemContainerContents contents = chestStack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (contents == null) {
            return createEmptySlots(CHEST_SLOTS);
        }
        NonNullList<ItemStack> list = NonNullList.withSize(CHEST_SLOTS, ItemStack.EMPTY);
        contents.copyInto(list);
        return new ArrayList<>(list);
    }

    public static void setItems(ItemStack chestStack, List<ItemStack> items) {
        NonNullList<ItemStack> list = NonNullList.withSize(CHEST_SLOTS, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(items.size(), CHEST_SLOTS); i++) {
            list.set(i, items.get(i).copy());
        }
        chestStack.set(net.minecraft.core.component.DataComponents.CONTAINER, ItemContainerContents.fromItems(list));
    }

    public static boolean insertItem(ItemStack chestStack, ItemStack itemToInsert) {
        if (chestStack.getCount() > 1 || chestStack == itemToInsert) return false;
        if (!canInsert(chestStack, itemToInsert)) return false;
        return insertItemInternal(chestStack, itemToInsert);
    }

    /**
     * 回滚专用：跳过 16KB 禁止线。
     *
     * <p>回滚是**撤销**（把刚取出的物品放回去），不是新插入；被禁止线挡住会让失败传输的
     * 余量凭空消失。只允许 {@code LivingChestAccessor.rollback} 调用。</p>
     */
    public static boolean insertItemUnchecked(ItemStack chestStack, ItemStack itemToInsert) {
        if (chestStack.getCount() > 1 || chestStack == itemToInsert) return false;
        return insertItemInternal(chestStack, itemToInsert);
    }

    private static boolean insertItemInternal(ItemStack chestStack, ItemStack itemToInsert) {
        List<ItemStack> items = getItems(chestStack);
        boolean modified = false;

        for (int i = 0; i < items.size() && !itemToInsert.isEmpty(); i++) {
            ItemStack slotItem = items.get(i);
            if (slotItem.isEmpty()) {
                items.set(i, itemToInsert.copy());
                itemToInsert.setCount(0);
                modified = true;
            } else if (ItemStack.isSameItemSameComponents(slotItem, itemToInsert)) {
                int space = slotItem.getMaxStackSize() - slotItem.getCount();
                int transfer = Math.min(itemToInsert.getCount(), space);
                if (transfer > 0) {
                    slotItem.grow(transfer);
                    itemToInsert.shrink(transfer);
                    modified = true;
                }
            }
        }

        if (modified) setItems(chestStack, items);
        return itemToInsert.isEmpty();
    }

    /**
     * 带注册表的插入 —— 字节上限用<b>精确 NBT 体积</b>把关。
     *
     * <p>两参入口现在也走精确计量（{@link RegistryAccess#EMPTY} 回落 BuiltInRegistries），
     * 能力面（只拿得到 {@code ItemStack}）不再有 64B/槽的估算缺口（2026-10-29 收口）。
     * 三参版用于调用方已有 {@code HolderLookup.Provider} 的场景；{@code registries == null}
     * 时退回两参精确路径，而不是 64B 估算。</p>
     */
    public static boolean insertItem(ItemStack chestStack, ItemStack itemToInsert, net.minecraft.core.HolderLookup.Provider registries) {
        if (registries != null && !canInsert(chestStack, itemToInsert, registries)) return false;
        return insertItem(chestStack, itemToInsert);
    }

    public static ItemStack extractItem(ItemStack chestStack, int amount) {
        if (chestStack.getCount() > 1) return ItemStack.EMPTY;
        List<ItemStack> items = getItems(chestStack);
        ItemStack result = ItemStack.EMPTY;
        int remaining = amount;
        boolean modified = false;

        for (int i = 0; i < items.size() && remaining > 0; i++) {
            ItemStack slotItem = items.get(i);
            if (slotItem.isEmpty()) continue;

            if (result.isEmpty()) {
                int toExtract = Math.min(remaining, slotItem.getCount());
                result = slotItem.copyWithCount(toExtract);
                slotItem.shrink(toExtract);
                remaining -= toExtract;
                modified = true;
            } else if (ItemStack.isSameItemSameComponents(result, slotItem)) {
                int toExtract = Math.min(remaining, Math.min(slotItem.getCount(), result.getMaxStackSize() - result.getCount()));
                if (toExtract > 0) {
                    result.grow(toExtract);
                    slotItem.shrink(toExtract);
                    remaining -= toExtract;
                    modified = true;
                }
            }

            if (slotItem.isEmpty()) items.set(i, ItemStack.EMPTY);
        }

        if (modified) setItems(chestStack, items);
        return result;
    }

    public static ItemStack extractItem(ItemStack chestStack, ItemStack target, int amount) {
        if (chestStack.getCount() > 1) return ItemStack.EMPTY;
        List<ItemStack> items = getItems(chestStack);
        ItemStack result = ItemStack.EMPTY;
        int remaining = amount;
        boolean modified = false;

        for (int i = 0; i < items.size() && remaining > 0; i++) {
            ItemStack slotItem = items.get(i);
            if (slotItem.isEmpty() || !ItemStack.isSameItemSameComponents(target, slotItem)) continue;

            int toExtract;
            if (result.isEmpty()) {
                toExtract = Math.min(remaining, slotItem.getCount());
                result = slotItem.copyWithCount(toExtract);
            } else {
                toExtract = Math.min(remaining, Math.min(slotItem.getCount(), result.getMaxStackSize() - result.getCount()));
                if (toExtract <= 0) { remaining = 0; break; }
                result.grow(toExtract);
            }

            slotItem.shrink(toExtract);
            remaining -= toExtract;
            modified = true;
            if (slotItem.isEmpty()) items.set(i, ItemStack.EMPTY);
        }

        if (modified) setItems(chestStack, items);
        return result;
    }

    public static boolean hasStorage(ItemStack stack) {
        return stack.get(net.minecraft.core.component.DataComponents.CONTAINER) != null;
    }

    public static boolean isStorageEmpty(ItemStack stack) {
        return countUsedSlots(stack) == 0;
    }

    public static boolean isStorageFull(ItemStack stack) {
        return countUsedSlots(stack) >= CHEST_SLOTS;
    }

    public static boolean isByteFull(ItemStack stack) {
        return getCurrentByteUsage(stack) >= MAX_STORAGE_BYTES;
    }

    public static boolean isByteFull(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        return getCurrentByteUsage(stack, registries) >= MAX_STORAGE_BYTES;
    }

    public static int getCurrentByteUsage(ItemStack stack) {
        return calculateExactByteUsage(stack, FALLBACK_REGISTRIES);
    }

    public static int getCurrentByteUsage(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        return calculateExactByteUsage(stack, registries != null ? registries : FALLBACK_REGISTRIES);
    }

    private static int calculateExactByteUsage(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        ItemContainerContents contents = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (contents == null) return 0;

        int totalBytes = 0;
        NonNullList<ItemStack> list = NonNullList.withSize(CHEST_SLOTS, ItemStack.EMPTY);
        contents.copyInto(list);

        for (ItemStack item : list) {
            if (!item.isEmpty()) {
                totalBytes += calculateItemByteUsage(item, registries);
            }
        }
        return totalBytes;
    }

    private static int calculateItemByteUsage(ItemStack stack, net.minecraft.core.HolderLookup.Provider registries) {
        try {
            net.minecraft.nbt.CompoundTag tag = (net.minecraft.nbt.CompoundTag) stack.saveOptional(registries);
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            try (java.io.DataOutputStream dos = new java.io.DataOutputStream(baos)) {
                net.minecraft.nbt.NbtIo.write(tag, dos);
            }
            return baos.size();
        } catch (Exception e) {
            return 64;
        }
    }

    public static int getMaxStorageBytes() {
        return MAX_STORAGE_BYTES;
    }

    public static boolean canInsert(ItemStack chestStack, ItemStack itemToInsert) {
        if (chestStack == itemToInsert || chestStack.getCount() > 1) return false;
        return !isByteFull(chestStack);
    }

    public static boolean canInsert(ItemStack chestStack, ItemStack itemToInsert, net.minecraft.core.HolderLookup.Provider registries) {
        if (chestStack == itemToInsert || chestStack.getCount() > 1) return false;
        return !isByteFull(chestStack, registries);
    }

    public static void clearStorage(ItemStack chestStack) {
        if (!isLivingChest(chestStack)) return;
        chestStack.set(net.minecraft.core.component.DataComponents.CONTAINER,
            net.minecraft.world.item.component.ItemContainerContents.EMPTY);
    }

    public static void dropAllItems(ItemStack chestStack, Player player) {
        if (!isLivingChest(chestStack)) return;

        List<ItemStack> drops = collectDeactivationDrops(chestStack);
        Level level = player.level();
        BlockPos dropPos = player.blockPosition();
        int droppedCount = 0;

        for (ItemStack drop : drops) {
            level.addFreshEntity(new ItemEntity(
                level, dropPos.getX() + 0.5, dropPos.getY() + 0.5, dropPos.getZ() + 0.5,
                drop));
            droppedCount += drop.getCount();
        }

        clearStorage(chestStack);

        if (droppedCount > 0) {
            LivingItemManager.LOGGER.info("活箱子取消活化：堆叠 {} 个，共掉落 {} 个物品",
                chestStack.getCount(), droppedCount);
        }
    }

    /**
     * 计算取消活化时应返还的掉落清单（纯计算，不改组件，可重复调用）。
     *
     * <p>堆叠数 N 的活箱子语义上是 N 个内容完全相同的箱子——组件相同才允许堆叠，
     * 且堆叠期间存取关闭（{@code count > 1} 全部操作拒绝），该不变量始终成立——
     * 因此取消活化必须返还 N 份内容。每份按槽位原样掉落，
     * 单堆超出物品堆叠上限的总量拆成多个堆，掉落实体数 = ⌈槽位数量 × N / 堆叠上限⌉。</p>
     */
    public static List<ItemStack> collectDeactivationDrops(ItemStack chestStack) {
        if (!isLivingChest(chestStack)) return List.of();

        List<ItemStack> drops = new ArrayList<>();
        int copies = Math.max(1, chestStack.getCount());

        for (ItemStack slotItem : getItems(chestStack)) {
            if (slotItem.isEmpty()) continue;
            long total = (long) slotItem.getCount() * copies;
            while (total > 0) {
                int chunk = (int) Math.min(total, slotItem.getMaxStackSize());
                drops.add(slotItem.copyWithCount(chunk));
                total -= chunk;
            }
        }
        return drops;
    }

    public static int countUsedSlots(ItemStack stack) {
        ItemContainerContents contents = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (contents == null) return 0;
        NonNullList<ItemStack> list = NonNullList.withSize(CHEST_SLOTS, ItemStack.EMPTY);
        contents.copyInto(list);
        int used = 0;
        for (ItemStack item : list) {
            if (!item.isEmpty()) used++;
        }
        return used;
    }

    private static List<ItemStack> createEmptySlots(int capacity) {
        List<ItemStack> slots = new ArrayList<>(capacity);
        for (int i = 0; i < capacity; i++) slots.add(ItemStack.EMPTY);
        return slots;
    }

    public static String formatByteSize(int bytes) {
        if (bytes < 1024) return bytes + "B";
        return String.format("%.1fKB", bytes / 1024.0);
    }
}