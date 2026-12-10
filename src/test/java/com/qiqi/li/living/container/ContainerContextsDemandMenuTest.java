package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * 按需调度的宿主证明回归：菜单槽不是原版 {@code Container}（{@link SlotItemHandler} 共用
 * 静态 {@code emptyInventory}）时，必须落联动模块注册的逐槽解析器，而不是当成「不是容器」。
 *
 * <p>守的是 2026-12-10 审查发现：旧实现只读 {@code slot.container}，精妙存储等模组容器
 * 在关掉全局主动扫描后开箱不登记、活物品静默不跑。同时钉住「只有菜单级解析器不够」——
 * 否则实体容器 / 物品形态菜单会被误判成方块宿主。</p>
 */
class ContainerContextsDemandMenuTest {

    private static final BlockPos POS = new BlockPos(3, 64, -5);

    @Test
    @DisplayName("非原版容器槽（SlotItemHandler 共用 emptyInventory）⇒ 按注册逐槽解析器证明宿主")
    void moddedSlotOwners_resolveHost() {
        ServerPlayer player = mock(ServerPlayer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(player.serverLevel()).thenReturn(level);
        when(player.getInventory()).thenReturn(mock(Inventory.class));

        BlockEntity host = capabilityHost(level);
        stubLevel(level, host);

        ModdedMenu menu = new ModdedMenu();
        ItemStackHandler handler = new ItemStackHandler(9);
        menu.append(new SlotItemHandler(handler, 0, 0, 0));
        menu.append(new SlotItemHandler(handler, 1, 18, 0));
        player.containerMenu = menu;

        MenuSlotOwners.registerResolver((m, s, l) -> m == menu ? List.of(POS) : null);

        var resolved = ContainerContexts.resolveDemandMenu(player, menu);

        assertNotNull(resolved,
            "非原版容器槽应能证明方块宿主（旧实现读共享 emptyInventory ⇒ 恒 null）");
        assertEquals(List.of(host), resolved.blockEntities());
    }

    @Test
    @DisplayName("只有菜单级解析器、没有逐槽归属 ⇒ 不登记（宿主可用也不行）")
    void menuOnlyResolver_isNotEnough() {
        ServerPlayer player = mock(ServerPlayer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(player.serverLevel()).thenReturn(level);
        when(player.getInventory()).thenReturn(mock(Inventory.class));

        BlockEntity host = capabilityHost(level);
        stubLevel(level, host);

        MenuOnlyMenu menu = new MenuOnlyMenu();
        menu.append(new SlotItemHandler(new ItemStackHandler(9), 0, 0, 0));
        player.containerMenu = menu;

        MenuSlotOwners.registerMenuResolver(m -> m instanceof MenuOnlyMenu ? POS : null);

        assertNull(ContainerContexts.resolveDemandMenu(player, menu),
            "菜单级位置不足以证明方块宿主；否则实体 / 物品形态菜单会被误登记");
    }

    @Test
    @DisplayName("共用 emptyInventory 的不同 handler 不会被去重合并")
    void differentHandlers_areNotMerged() {
        ServerPlayer player = mock(ServerPlayer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(player.serverLevel()).thenReturn(level);
        when(player.getInventory()).thenReturn(mock(Inventory.class));

        BlockEntity host = capabilityHost(level);
        stubLevel(level, host);

        ModdedMenu menu = new ModdedMenu();
        ItemStackHandler emptyHandler = new ItemStackHandler(9);
        ItemStackHandler hostHandler = new ItemStackHandler(9);
        menu.append(new SlotItemHandler(emptyHandler, 0, 0, 0));
        menu.append(new SlotItemHandler(hostHandler, 0, 18, 0));
        player.containerMenu = menu;

        MenuSlotOwners.registerResolver((m, s, l) -> {
            if (m != menu || !(s instanceof SlotItemHandler handlerSlot)) return List.of();
            return handlerSlot.getItemHandler() == hostHandler ? List.of(POS) : List.of();
        });

        var resolved = ContainerContexts.resolveDemandMenu(player, menu);

        assertNotNull(resolved,
            "第一个 handler 解析为空不能把共享 emptyInventory 的第二个 handler 一并跳过");
        assertEquals(List.of(host), resolved.blockEntities());
    }

    @Test
    @DisplayName("原版方块实体槽仍走结构化快路径（回归）")
    void vanillaBlockEntitySlot_stillWorks() {
        ServerPlayer player = mock(ServerPlayer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(player.serverLevel()).thenReturn(level);
        when(player.getInventory()).thenReturn(mock(Inventory.class));

        BlockEntity host = host(level);
        stubLevel(level, host);

        ModdedMenu menu = new ModdedMenu();
        menu.append(new Slot((Container) host, 0, 0, 0));
        player.containerMenu = menu;

        var resolved = ContainerContexts.resolveDemandMenu(player, menu);

        assertNotNull(resolved);
        assertEquals(List.of(host), resolved.blockEntities());
    }

    private static BlockEntity host(ServerLevel level) {
        BlockEntity host = mock(BlockEntity.class, withSettings().extraInterfaces(Container.class));
        when(host.getBlockPos()).thenReturn(POS);
        when(host.getLevel()).thenReturn(level);
        when(host.isRemoved()).thenReturn(false);
        return host;
    }

    /** 只有能力面、不实现原版 {@code Container} 的宿主（精妙存储等第三方容器的形态）。 */
    private static BlockEntity capabilityHost(ServerLevel level) {
        BlockEntity host = mock(BlockEntity.class);
        when(host.getBlockPos()).thenReturn(POS);
        when(host.getLevel()).thenReturn(level);
        when(host.isRemoved()).thenReturn(false);
        return host;
    }

    private static void stubLevel(ServerLevel level, BlockEntity host) {
        when(level.getBlockEntity(POS)).thenReturn(host);
        when(level.getBlockState(POS)).thenReturn(Blocks.AIR.defaultBlockState());
        ServerChunkCache chunkSource = mock(ServerChunkCache.class);
        LevelChunk chunk = mock(LevelChunk.class);
        when(level.getChunkSource()).thenReturn(chunkSource);
        when(chunkSource.getChunkNow(anyInt(), anyInt())).thenReturn(chunk);
        when(chunk.getBlockEntity(eq(POS), eq(LevelChunk.EntityCreationType.CHECK))).thenReturn(host);
    }

    private static final class ModdedMenu extends AbstractContainerMenu {
        ModdedMenu() {
            super(MenuType.GENERIC_9x3, 0);
        }

        void append(Slot slot) {
            addSlot(slot);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    private static final class MenuOnlyMenu extends AbstractContainerMenu {
        MenuOnlyMenu() {
            super(MenuType.GENERIC_9x3, 0);
        }

        void append(Slot slot) {
            addSlot(slot);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }
}
