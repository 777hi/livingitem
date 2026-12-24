package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.qiqi.li.living.compat.sophisticated.SophisticatedBackpackSource;
import com.qiqi.li.living.compat.sophisticated.SophisticatedChestResolver;
import com.qiqi.li.living.compat.sophisticated.SophisticatedMenuResolver;
import com.qiqi.li.living.compat.sophisticated.SophisticatedStorageAdapter;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.HorseInventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackBlockEntity;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;
import net.p3pp3rf1y.sophisticatedbackpacks.common.gui.BackpackContainer;
import net.p3pp3rf1y.sophisticatedbackpacks.common.gui.BackpackContext;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageInventorySlot;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedstorage.block.BarrelBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper;
import net.p3pp3rf1y.sophisticatedstorage.common.gui.StorageContainerMenu;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 容器身份 / 布局两侧一致性守卫：同一容器从菜单槽位解析与从方块位置解析
 * 必须给出相同 containerKey / size / layout / positions。
 *
 * <p>夹具覆盖玩家背包 / 末影箱 / 实体容器（箱子船、带箱驴）、原版单箱 / 双箱、
 * 精妙木桶单箱 / 占列 / 打包态、精妙双箱 / 占列 / 悬空副箱、精妙放置背包，
 * 以及存储槽与非存储槽。新增槽解析器或适配器时在此补一例。</p>
 */
class ContainerIdentityConsistencyTest {

    private ServerLevel level;
    private ServerPlayer player;
    private Inventory playerInventory;
    private Map<BlockPos, BlockEntity> blockEntities;
    private Map<BlockPos, BlockState> blockStates;

    private SophisticatedStorageAdapter adapter;
    private MenuSlotOwners.Resolver slotResolver;
    private MenuSlotOwners.MenuPositionResolver menuResolver;
    private ItemFormContainers.Source itemSource;
    private DoubleChestResolvers.Resolver chestResolver;
    private List<Object> savedSlotResolvers;
    private List<Object> savedMenuResolvers;
    private List<Object> savedEntityResolvers;
    private List<Object> savedItemSources;
    private List<Object> savedChestResolvers;
    private static final UUID ENTITY_ID = UUID.fromString("0f1c3b8e-7a2d-4e5f-9c6b-1d2e3f4a5b6c");
    private static final BlockPos ENTITY_POS = new BlockPos(11, 64, -7);

    @BeforeEach
    void setUp() throws Exception {
        savedSlotResolvers = isolate(MenuSlotOwners.class, "SLOT_RESOLVERS");
        savedMenuResolvers = isolate(MenuSlotOwners.class, "MENU_RESOLVERS");
        savedEntityResolvers = isolate(MenuSlotOwners.class, "ENTITY_RESOLVERS");
        savedItemSources = isolate(ItemFormContainers.class, "SOURCES");
        savedChestResolvers = isolate(DoubleChestResolvers.class, "RESOLVERS");
        LearnedLayouts.clearForTest();

        adapter = new SophisticatedStorageAdapter();
        slotResolver = adapter::resolve;
        menuResolver = adapter;
        itemSource = adapter;
        chestResolver = new SophisticatedChestResolver();
        MenuSlotOwners.registerResolver(slotResolver);
        MenuSlotOwners.registerMenuResolver(menuResolver);
        ItemFormContainers.register(itemSource);
        DoubleChestResolvers.register(chestResolver);

        level = mock(ServerLevel.class);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        blockEntities = new HashMap<>();
        blockStates = new HashMap<>();
        ServerChunkCache chunkSource = mock(ServerChunkCache.class);
        LevelChunk chunk = mock(LevelChunk.class);
        when(chunkSource.getChunkNow(anyInt(), anyInt())).thenReturn(chunk);
        when(chunk.getBlockEntities()).thenReturn(blockEntities);
        when(level.getChunkSource()).thenReturn(chunkSource);
        when(level.getBlockEntity(any(BlockPos.class)))
            .thenAnswer(invocation -> blockEntities.get(invocation.<BlockPos>getArgument(0)));
        when(level.getBlockState(any(BlockPos.class)))
            .thenAnswer(invocation -> blockStates.getOrDefault(invocation.getArgument(0), Blocks.AIR.defaultBlockState()));

        player = mock(ServerPlayer.class);
        playerInventory = new Inventory(player);
        when(player.level()).thenReturn(level);
        when(player.getInventory()).thenReturn(playerInventory);
        when(player.getStringUUID()).thenReturn("identity-guard-player");
    }

    @AfterEach
    void tearDown() throws Exception {
        restore(MenuSlotOwners.class, "SLOT_RESOLVERS", savedSlotResolvers);
        restore(MenuSlotOwners.class, "MENU_RESOLVERS", savedMenuResolvers);
        restore(MenuSlotOwners.class, "ENTITY_RESOLVERS", savedEntityResolvers);
        restore(ItemFormContainers.class, "SOURCES", savedItemSources);
        restore(DoubleChestResolvers.class, "RESOLVERS", savedChestResolvers);
        LearnedLayouts.clearForTest();
    }

    // ── 玩家背包 / 末影箱 / 实体容器 ───────────────────────────────

    @Test
    @DisplayName("玩家背包：菜单槽与 tick 构建器给出同一身份 / 尺寸 / 布局 / 位置集")
    void playerInventory_sidesAgree() {
        IItemHandler handler = new ItemStackHandler(41);
        when(player.getCapability(Capabilities.ItemHandler.ENTITY)).thenReturn(handler);
        Slot slot = new Slot(playerInventory, 0, 0, 0);

        TickableContainerContext tick = ContainerLivingItemHandler.buildContext(handler, playerInventory, level);
        TickableContainerContext menu = ContainerContexts.resolve(player, slot);

        assertSidesAgree("玩家背包", tick, menu);
        assertEquals("player_identity-guard-player", tick.getContainerKey());
        assertEquals(List.of(), tick.getAssociatedBlockPositions());
        assertEquals(new ContainerLayout(9, ContainerLayout.Source.FIXED), tick.getLayout());
    }

    @Test
    @DisplayName("末影箱：菜单槽与 tick 路径共用上下文构造（键 / 尺寸 / 布局 / 位置集一致）")
    void enderChest_sidesAgree() {
        PlayerEnderChestContainer ender = new PlayerEnderChestContainer();
        when(player.getEnderChestInventory()).thenReturn(ender);
        Slot slot = new Slot(ender, 0, 0, 0);

        TickableContainerContext tick = ContainerLivingItemHandler.resolveEnderChestContext(player, level);
        TickableContainerContext menu = ContainerContexts.resolve(player, slot);

        assertSidesAgree("末影箱", tick, menu);
        assertEquals("player_identity-guard-player_ender_chest", tick.getContainerKey());
        assertEquals(27, tick.getSize());
        assertEquals(new ContainerLayout(9, ContainerLayout.Source.FIXED), tick.getLayout());
    }

    @Test
    @DisplayName("实体·箱子船：菜单槽（槽容器即实体）与 tick 侧 EntityContainers 给同一上下文")
    void entityBoat_sidesAgree() {
        IItemHandler handler = new ItemStackHandler(27);
        Entity boat = mock(Entity.class, withSettings().extraInterfaces(ContainerEntity.class, Container.class));
        when(boat.getUUID()).thenReturn(ENTITY_ID);
        when(boat.blockPosition()).thenReturn(ENTITY_POS);
        when(boat.level()).thenReturn(level);
        when(boat.getCapability(Capabilities.ItemHandler.ENTITY)).thenReturn(handler);
        doReturn(EntityType.CHEST_BOAT).when(boat).getType();
        AbstractContainerMenu menu = menuWithSlot(new Slot((Container) boat, 0, 0, 0));
        player.containerMenu = menu;

        TickableContainerContext tick = EntityContainers.createContext(boat, level);
        TickableContainerContext menuCtx = ContainerContexts.resolve(player, menu.slots.get(0));

        assertSidesAgree("实体·箱子船", tick, menuCtx);
        assertEquals("entity_" + ENTITY_ID, tick.getContainerKey());
        assertEquals(27, tick.getSize());
        assertEquals(List.of(ENTITY_POS), tick.getAssociatedBlockPositions());
        assertEquals(new ContainerLayout(9, ContainerLayout.Source.FIXED), tick.getLayout());
    }

    @Test
    @DisplayName("实体·带箱驴：菜单槽（菜单解析器给出实体）与 tick 侧 EntityContainers 一致")
    void entityDonkey_sidesAgree() {
        Donkey donkey = mock(Donkey.class);
        when(donkey.hasChest()).thenReturn(true);
        when(donkey.getInventoryColumns()).thenReturn(5);
        when(donkey.getUUID()).thenReturn(ENTITY_ID);
        when(donkey.blockPosition()).thenReturn(ENTITY_POS);
        when(donkey.level()).thenReturn(level);
        when(donkey.getBodyArmorAccess()).thenReturn(new SimpleContainer(1));
        when(donkey.getCapability(Capabilities.ItemHandler.ENTITY)).thenReturn(new ItemStackHandler(16));
        doReturn(EntityType.DONKEY).when(donkey).getType();
        HorseInventoryMenu menu = new HorseInventoryMenu(1, playerInventory,
            new SimpleContainer(16), donkey, 5);
        MenuSlotOwners.registerEntityResolver((m, s) -> m == menu ? donkey : null);
        player.containerMenu = menu;

        TickableContainerContext tick = EntityContainers.createContext(donkey, level);
        TickableContainerContext menuCtx = ContainerContexts.resolve(player, menu.getSlot(2));

        assertSidesAgree("实体·带箱驴", tick, menuCtx);
        assertEquals("entity_" + ENTITY_ID, tick.getContainerKey());
        assertEquals(15, tick.getSize());
        assertEquals(new ContainerLayout(5, ContainerLayout.Source.LIVE), tick.getLayout());
        assertEquals(List.of(ENTITY_POS), tick.getAssociatedBlockPositions());
    }

    // ── 第三方联动注册解析器 ──────────────────────────────────────

    @Test
    @DisplayName("精妙放置背包：存储槽与非存储槽都与 tick 侧一致（槽位解析器 + 菜单位置解析器）")
    void ssPlacedBackpack_menuAndTickAgree() {
        SophisticatedBackpackSource source = new SophisticatedBackpackSource();
        MenuSlotOwners.registerResolver(source);
        MenuSlotOwners.registerMenuResolver(new SophisticatedMenuResolver());
        ItemFormContainers.register(source);

        ItemStack stack = backpackStack();
        ContainerUuids.getOrCreateItem(stack);
        BackpackWrapper wrapper = BackpackWrapper.fromStack(stack);
        IItemHandler handler = wrapper.getInventoryHandler();
        BlockPos pos = BlockPos.ZERO;
        BackpackBlockEntity be = new BackpackBlockEntity(wrapper);
        place(pos, be, Blocks.BARREL.defaultBlockState(), handler);
        BackpackContainer menu = new BackpackContainer(new BackpackContext.Block(wrapper, pos));
        menu.appendSlot(new StorageInventorySlot(handler, 0));
        Slot extra = menu.appendSlot(new Slot(new SimpleContainer(1), 0, 0, 0));
        player.containerMenu = menu;

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, pos, null);
        assertSidesAgree("精妙放置背包·存储槽", tick, ContainerContexts.resolve(player, menu.getSlot(0)));
        assertSidesAgree("精妙放置背包·非存储槽", tick, ContainerContexts.resolve(player, extra));
        assertEquals(new ContainerLayout(9, ContainerLayout.Source.LIVE), tick.getLayout());
    }

    private static ItemStack backpackStack() {
        BackpackItem item = mock(BackpackItem.class);
        doReturn(item).when(item).asItem();
        doReturn(Items.SHULKER_BOX.components()).when(item).components();
        return new ItemStack(item, 1);
    }

    // ── 原版 ──────────────────────────────────────────────────────

    @Test
    @DisplayName("原版单箱：菜单槽与方块位置给出同一身份 / 尺寸 / 布局 / 位置集")
    void vanillaSingleChest_sidesAgree() {
        BlockPos pos = new BlockPos(3, 64, 5);
        BlockState state = Blocks.CHEST.defaultBlockState();
        ChestBlockEntity chest = new ChestBlockEntity(pos, state);
        place(pos, chest, state, new ItemStackHandler(27));

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, pos, null);
        TickableContainerContext menu = ContainerContexts.resolve(player, new Slot(chest, 0, 0, 0));

        assertSidesAgree("原版单箱", tick, menu);
        assertEquals(9, tick.getWidth());
        assertEquals(List.of(pos), tick.getAssociatedBlockPositions());
    }

    @Test
    @DisplayName("原版双箱：菜单 CompoundContainer 与方块位置给出同一合并上下文")
    void vanillaDoubleChest_sidesAgree() {
        BlockPos rightPos = new BlockPos(4, 64, 5);
        BlockState rightState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        ChestBlockEntity left = new ChestBlockEntity(leftPos, leftState);
        ChestBlockEntity right = new ChestBlockEntity(rightPos, rightState);
        IItemHandler merged = new ItemStackHandler(54);
        place(leftPos, left, leftState, merged);
        place(rightPos, right, rightState, merged);

        // 真实合并序：RIGHT 是 FIRST（ChestBlock.getBlockType）⇒ CompoundContainer(right, left)
        CompoundContainer compound = new CompoundContainer(right, left);
        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, rightPos, null);
        TickableContainerContext menu = ContainerContexts.resolve(player, new Slot(compound, 0, 0, 0));

        assertSidesAgree("原版双箱", tick, menu);
        assertEquals(List.of(leftPos, rightPos), tick.getAssociatedBlockPositions());
        assertEquals(rightPos, tick.getMultiblockShape().partOfSlot(0));
        assertEquals(leftPos, tick.getMultiblockShape().partOfSlot(27));
        assertEquals(9, tick.getWidth());
    }

    @Test
    @DisplayName("原版双箱 · 菜单直接持有半箱 BE：展开为同一合并上下文（不再单半键）")
    void vanillaDoubleChest_menuHoldsHalfBe_sidesAgree() {
        BlockPos rightPos = new BlockPos(6, 64, 5);
        BlockState rightState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        ChestBlockEntity left = new ChestBlockEntity(leftPos, leftState);
        ChestBlockEntity right = new ChestBlockEntity(rightPos, rightState);
        IItemHandler merged = new ItemStackHandler(54);
        place(leftPos, left, leftState, merged);
        place(rightPos, right, rightState, merged);

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, rightPos, merged);
        TickableContainerContext menu = ContainerContexts.resolve(player, new Slot(left, 0, 0, 0));

        assertSidesAgree("原版双箱·菜单持半箱 BE", tick, menu);
        assertEquals(List.of(leftPos, rightPos), menu.getAssociatedBlockPositions());
        assertEquals(rightPos, menu.getMultiblockShape().partOfSlot(0));
    }

    @Test
    @DisplayName("双箱缺一半 BE：世界证据不全时两侧都返回 null（不拼半套上下文）")
    void vanillaDoubleChest_missingHalfBe_rejected() {
        BlockPos rightPos = new BlockPos(7, 64, 5);
        BlockState rightState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        ChestBlockEntity left = new ChestBlockEntity(leftPos, leftState);
        ChestBlockEntity right = new ChestBlockEntity(rightPos, rightState);
        IItemHandler merged = new ItemStackHandler(54);
        place(leftPos, left, leftState, merged);
        // 右半只有方块状态与能力面、没有 BE（模拟半箱 BE 丢失 / 未就绪）
        right.setLevel(level);
        blockStates.put(rightPos, rightState);
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, rightPos, null)).thenReturn(merged);

        assertNull(ContainerLivingItemHandler.resolveContextAt(level, rightPos, merged));
        assertNull(ContainerContexts.resolve(player, new Slot(new CompoundContainer(right, left), 0, 0, 0)));
    }

    // ── 精妙存储 ──────────────────────────────────────────────────

    @Test
    @DisplayName("精妙木桶单箱：存储槽与非存储槽都与 tick 侧一致")
    void ssSingleBarrel_storageAndExtraSlotAgree() {
        BlockPos pos = new BlockPos(21, 64, -4);
        StorageWrapper wrapper = new StorageWrapper(27);
        InventoryHandler raw = wrapper.getInventoryHandler();
        BarrelBlockEntity barrel = new BarrelBlockEntity(pos, wrapper);
        place(pos, barrel, Blocks.BARREL.defaultBlockState(), raw);
        StorageContainerMenu menu = openMenu(1, barrel, raw);
        Slot extra = menu.addExtraSlot(new Slot(new SimpleContainer(1), 0, 0, 0));

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, pos, null);
        assertSidesAgree("精妙单箱·存储槽", tick, ContainerContexts.resolve(player, menu.getSlot(0)));
        assertSidesAgree("精妙单箱·非存储槽", tick, ContainerContexts.resolve(player, extra));
        assertEquals(9, tick.getWidth());
    }

    @Test
    @DisplayName("精妙木桶占列：宽 = 基准列 − 占列数，两侧同值")
    void ssColumnTaken_sidesAgree() {
        BlockPos pos = new BlockPos(22, 64, -4);
        StorageWrapper wrapper = new StorageWrapper(54);
        wrapper.setColumnsTaken(2);
        InventoryHandler raw = wrapper.getInventoryHandler();
        BarrelBlockEntity barrel = new BarrelBlockEntity(pos, wrapper);
        place(pos, barrel, Blocks.BARREL.defaultBlockState(), raw);
        StorageContainerMenu menu = openMenu(2, barrel, raw);

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, pos, null);
        assertSidesAgree("精妙占列", tick, ContainerContexts.resolve(player, menu.getSlot(0)));
        assertEquals(new ContainerLayout(7, ContainerLayout.Source.LIVE), tick.getLayout());
    }

    @Test
    @DisplayName("精妙打包装态：两侧都不建立上下文（能力面为空）")
    void ssPacked_bothSidesUnavailable() {
        BlockPos pos = new BlockPos(23, 64, -4);
        StorageWrapper wrapper = new StorageWrapper(27);
        BarrelBlockEntity barrel = new BarrelBlockEntity(pos, wrapper);
        barrel.setPacked(true);
        place(pos, barrel, Blocks.BARREL.defaultBlockState(), null);
        StorageContainerMenu menu = openMenu(3, barrel, wrapper.getInventoryHandler());
        Slot extra = menu.addExtraSlot(new Slot(new SimpleContainer(1), 0, 0, 0));

        assertNull(ContainerLivingItemHandler.resolveContextAt(level, pos, null));
        assertNull(ContainerContexts.resolve(player, menu.getSlot(0)));
        assertNull(ContainerContexts.resolve(player, extra));
    }

    @Test
    @DisplayName("精妙双箱：存储槽与非存储槽都与 tick 侧同一合并上下文")
    void ssDoubleChest_storageAndExtraSlotAgree() {
        SsDoubleChest chest = placeSsDoubleChest(108, 0);
        StorageContainerMenu menu = openMenu(4, chest.main, chest.mainRaw);
        Slot extra = menu.addExtraSlot(new Slot(new SimpleContainer(1), 0, 0, 0));

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, chest.rightPos, null);
        assertSidesAgree("精妙双箱·存储槽", tick, ContainerContexts.resolve(player, menu.getSlot(0)));
        assertSidesAgree("精妙双箱·非存储槽", tick, ContainerContexts.resolve(player, extra));
        assertEquals(List.of(chest.leftPos, chest.rightPos), tick.getAssociatedBlockPositions());
        assertEquals(chest.rightPos, tick.getMultiblockShape().partOfSlot(0));
        assertEquals(chest.leftPos, tick.getMultiblockShape().partOfSlot(54));
        assertEquals(new ContainerLayout(12, ContainerLayout.Source.LIVE), tick.getLayout());
    }

    @Test
    @DisplayName("精妙双箱占列：两侧都按合并视图的占列公式")
    void ssDoubleChestColumnTaken_sidesAgree() {
        SsDoubleChest chest = placeSsDoubleChest(162, 2);
        StorageContainerMenu menu = openMenu(5, chest.main, chest.mainRaw);
        Slot extra = menu.addExtraSlot(new Slot(new SimpleContainer(1), 0, 0, 0));

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, chest.rightPos, null);
        assertSidesAgree("精妙双箱占列·存储槽", tick, ContainerContexts.resolve(player, menu.getSlot(0)));
        assertSidesAgree("精妙双箱占列·非存储槽", tick, ContainerContexts.resolve(player, extra));
        assertEquals(new ContainerLayout(10, ContainerLayout.Source.LIVE), tick.getLayout());
    }

    @Test
    @DisplayName("精妙悬空副箱：按单箱处理，不再把相邻半箱认成另一半")
    void ssDanglingHalf_treatedAsSingleOnBothSides() {
        BlockPos rightPos = new BlockPos(30, 64, 0);
        BlockState rightState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        StorageWrapper leftWrapper = new StorageWrapper(54);
        StorageWrapper rightWrapper = new StorageWrapper(54);
        net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity left =
            new net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity(leftPos, leftWrapper);
        net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity right =
            new net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity(rightPos, rightWrapper);
        left.setBlockState(leftState);
        right.setBlockState(rightState);
        right.setMainPos(rightPos);
        // left 的 getMainPos 保持默认（自身）⇒ 不互指，按单箱
        place(leftPos, left, Blocks.BARREL.defaultBlockState(), leftWrapper.getInventoryHandler());
        place(rightPos, right, Blocks.BARREL.defaultBlockState(), rightWrapper.getInventoryHandler());
        StorageContainerMenu menu = openMenu(6, right, rightWrapper.getInventoryHandler());
        Slot extra = menu.addExtraSlot(new Slot(new SimpleContainer(1), 0, 0, 0));

        TickableContainerContext tick = ContainerLivingItemHandler.resolveContextAt(level, rightPos, null);
        assertSidesAgree("精妙悬空副箱·存储槽", tick, ContainerContexts.resolve(player, menu.getSlot(0)));
        assertSidesAgree("精妙悬空副箱·非存储槽", tick, ContainerContexts.resolve(player, extra));
        assertEquals(List.of(rightPos), tick.getAssociatedBlockPositions());
        assertFalse(tick.getAssociatedBlockPositions().contains(leftPos));
    }

    // ── 夹具 ──────────────────────────────────────────────────────

    private void place(BlockPos pos, BlockEntity be, BlockState state, IItemHandler handler) {
        be.setLevel(level);
        blockEntities.put(pos, be);
        blockStates.put(pos, state);
        if (handler != null) {
            when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)).thenReturn(handler);
        }
    }

    private StorageContainerMenu openMenu(int id, BarrelBlockEntity barrel, IItemHandler slots) {
        StorageContainerMenu menu = new StorageContainerMenu(id, barrel, slots);
        player.containerMenu = menu;
        return menu;
    }

    private StorageContainerMenu openMenu(int id, net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity chest,
                                          IItemHandler slots) {
        StorageContainerMenu menu = new StorageContainerMenu(id, chest, slots);
        player.containerMenu = menu;
        return menu;
    }

    private SsDoubleChest placeSsDoubleChest(int slots, int columnsTaken) {
        BlockPos rightPos = new BlockPos(24, 64, -4);
        BlockState rightState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT);
        BlockPos leftPos = rightPos.relative(ChestBlock.getConnectedDirection(rightState));
        BlockState leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT);
        StorageWrapper mainWrapper = new StorageWrapper(slots);
        mainWrapper.setColumnsTaken(columnsTaken);
        InventoryHandler mainRaw = mainWrapper.getInventoryHandler();
        StorageWrapper halfWrapper = new StorageWrapper(54);
        net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity main =
            new net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity(rightPos, mainWrapper);
        net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity half =
            new net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity(leftPos, halfWrapper);
        main.setBlockState(rightState);
        half.setBlockState(leftState);
        main.setMainPos(rightPos);
        half.setMainPos(rightPos);
        half.setMainChest(main);
        place(leftPos, half, Blocks.BARREL.defaultBlockState(), mainRaw);
        place(rightPos, main, Blocks.BARREL.defaultBlockState(), mainRaw);
        return new SsDoubleChest(rightPos, leftPos, main, mainRaw);
    }

    private record SsDoubleChest(BlockPos rightPos, BlockPos leftPos,
                                 net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity main,
                                 InventoryHandler mainRaw) {}

    private static AbstractContainerMenu menuWithSlot(Slot slot) {
        AbstractContainerMenu menu = new AbstractContainerMenu(MenuType.GENERIC_9x3, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        menu.slots.add(slot);
        return menu;
    }

    private static void assertSidesAgree(String label, TickableContainerContext tick, TickableContainerContext menu) {
        assertNotNull(tick, label + "：tick 侧无上下文");
        assertNotNull(menu, label + "：菜单侧无上下文");
        assertEquals(tick.getContainerKey(), menu.getContainerKey(), label + "：containerKey");
        assertEquals(tick.getSize(), menu.getSize(), label + "：size");
        assertEquals(tick.getLayout(), menu.getLayout(), label + "：layout");
        assertEquals(tick.getAssociatedBlockPositions(), menu.getAssociatedBlockPositions(), label + "：positions");
    }

    @SuppressWarnings("unchecked")
    private static List<Object> registry(Class<?> owner, String field) throws ReflectiveOperationException {
        Field f = owner.getDeclaredField(field);
        f.setAccessible(true);
        return (List<Object>) f.get(null);
    }

    private static List<Object> isolate(Class<?> owner, String field) throws ReflectiveOperationException {
        List<Object> list = registry(owner, field);
        List<Object> saved = new ArrayList<>(list);
        list.clear();
        return saved;
    }

    private static void restore(Class<?> owner, String field, List<Object> saved) throws ReflectiveOperationException {
        List<Object> list = registry(owner, field);
        list.clear();
        list.addAll(saved);
    }
}
