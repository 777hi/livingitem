package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.api.LivingItemRegistrationScope;
import com.qiqi.li.living.components.LivingComponents;
import com.qiqi.li.living.container.OnDemandBlockContainers.Member;
import com.qiqi.li.living.container.OnDemandBlockContainers.Registration;
import com.qiqi.li.living.domain.water.ContainerFluidData;
import com.qiqi.li.living.domain.water.FluidFlowServerSync;
import com.qiqi.li.living.domain.water.LivingFluidFunction;
import com.qiqi.li.living.domain.water.WaterComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

@Isolated
class OnDemandBlockContainersTest {
    private static final BlockPos POS = new BlockPos(1, 64, 2);
    private static final BlockPos NEIGHBOR = POS.east();
    private static final int MENU_ID = 7;
    private static final int SOURCE_SLOT = 13;

    private LivingItemRegistrationScope functions;

    @BeforeEach
    void isolateContainerPipeline() {
        ContainerLivingItemHandler.clearAllCaches();
        FluidFlowServerSync.clearRuntimeState();
        functions = LivingItemRegistrationScope.isolated(List.of(new LivingFluidFunction()));
    }

    @AfterEach
    void resetContainerPipeline() {
        functions.close();
        ContainerLivingItemHandler.clearAllCaches();
        FluidFlowServerSync.clearRuntimeState();
    }

    @Test
    void tickQueriesOnlyTheRegisteredHostEvenInTheSameChunk() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host registered = world.installChest(chunk, POS);
        Host untouched = world.installChest(chunk, NEIGHBOR);
        OnDemandBlockContainers demand = newService();

        demand.onChunkLoad(world.level, chunk.levelChunk);
        verify(world.level).dimension();
        verifyNoMoreInteractions(world.level);
        world.tick(demand);
        verifyNoInteractions(world.source, registered.handler(), untouched.handler());
        verify(chunk.levelChunk, never()).getBlockEntities();
        verify(chunk.levelChunk, never()).getBlockEntity(any(BlockPos.class));
        verify(chunk.levelChunk, never()).getBlockEntity(any(BlockPos.class), any(LevelChunk.EntityCreationType.class));

        world.open(demand, registered.chest());
        clearInvocations(world.level, chunk.levelChunk, registered.handler(), untouched.handler());
        world.tick(demand);

        verify(registered.handler(), atLeastOnce()).getStackInSlot(0);
        verify(chunk.levelChunk, never()).getBlockEntities();
        verify(chunk.levelChunk, never()).getBlockEntity(NEIGHBOR);
        verify(chunk.levelChunk, never()).getBlockEntity(eq(NEIGHBOR), any(LevelChunk.EntityCreationType.class));
        verify(world.level, never()).getBlockEntity(NEIGHBOR);
        verify(world.level, never()).getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(NEIGHBOR), any());
        verifyNoInteractions(untouched.handler());
        assertNull(untouched.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
    }

    @Test
    void insertsAndClosesBeforeFirstTick_thenStopsAfterLastItemIsRemoved() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();

        AbstractContainerMenu menu = world.open(demand, host.chest());
        assertTrue(chunk.records().isEmpty(), "An open viewer alone must not create a saved registration");
        ItemStack living = new ItemStack(Items.OBSIDIAN);
        LivingItemManager.setLiving(living, true);
        menu.getSlot(0).set(living);
        world.close(demand, menu);

        world.tick(demand);
        UUID hostId = host.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get());
        assertNotNull(hostId);
        assertEquals(List.of(new Registration(List.of(new Member(POS, hostId)), false, true)), chunk.records());
        clearInvocations(host.handler());
        world.tick(demand);
        verify(host.handler(), atLeastOnce()).getStackInSlot(0);

        host.chest().setItem(0, ItemStack.EMPTY);
        world.tick(demand);
        assertTrue(chunk.records().isEmpty(), "The first successful idle tick must remove idle work");
        clearInvocations(world.level, chunk.levelChunk, host.handler());
        world.tick(demand);
        verifyNoInteractions(chunk.levelChunk, host.handler());
        verify(world.level, never()).getCapability(Capabilities.ItemHandler.BLOCK, POS, null);
    }

    @Test
    void closedFluidOnlyChestContinuesUntilTheLastSourceIsRemoved() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        AbstractContainerMenu menu = world.open(demand, host.chest());

        var context = ContainerLivingItemHandler.resolveContextAt(world.level, POS, host.handler());
        assertNotNull(context);
        var fluid = ContainerFluidData.getOrCreate(context);
        assertNotNull(fluid);
        fluid.registerGeneratedSource(SOURCE_SLOT, Fluids.WATER.getFluidType());
        world.close(demand, menu);
        assertTrue(host.chest().isEmpty(), "An item must not keep this chest registered");

        world.tick(demand);
        assertTrue(fluid.isSource(SOURCE_SLOT), "The closed chest must still drive container fluid");
        assertEquals(Map.of(SOURCE_SLOT, Fluids.WATER.getFluidType()),
            host.chest().getData(WaterComponents.CONTAINER_FLUID_DATA).getGeneratedSources());
        assertTrue(chunk.records().getFirst().working());
        assertFalse(chunk.records().getFirst().passiveScan());
        clearInvocations(host.handler());
        world.tick(demand);
        verify(host.handler(), atLeastOnce()).getStackInSlot(0);

        fluid.removeGeneratedSource(SOURCE_SLOT);
        world.tick(demand);
        assertTrue(host.chest().getData(WaterComponents.CONTAINER_FLUID_DATA).isEmpty());
        world.tick(demand);
        assertTrue(chunk.records().isEmpty());
        clearInvocations(host.handler());
        world.tick(demand);
        verifyNoInteractions(host.handler());
    }

    @Test
    void lastViewerRetainsOneFinalProbe() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        AbstractContainerMenu first = world.open(demand, host.chest());
        ServerPlayer second = mock(ServerPlayer.class);
        var inventory = new Inventory(second);
        when(second.getUUID()).thenReturn(UUID.randomUUID());
        when(second.serverLevel()).thenReturn(world.level);
        when(second.level()).thenReturn(world.level);
        when(second.getInventory()).thenReturn(inventory);
        when(second.canInteractWithBlock(any(BlockPos.class), anyDouble())).thenReturn(true);
        AbstractContainerMenu other = new StorageMenu(inventory, host.chest());
        second.containerMenu = other;
        demand.open(second, other);

        world.close(demand, first);
        world.tick(demand);
        clearInvocations(host.handler());
        world.tick(demand);
        verify(host.handler(), atLeastOnce()).getStackInSlot(0);
        demand.close(second, other);
        clearInvocations(host.handler());
        world.tick(demand);
        verify(host.handler(), atLeastOnce()).getStackInSlot(0);
        clearInvocations(host.handler());
        world.tick(demand);
        verifyNoInteractions(host.handler());
    }

    @Test
    void passiveScanEmptyChestStartsWhenAutomationInsertsTheFirstLivingItem() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        assertEquals(Boolean.TRUE, demand.togglePassiveScanAt(world.level, POS));
        world.tick(demand);
        assertFalse(chunk.records().getFirst().working());

        ItemStack living = new ItemStack(Items.OBSIDIAN);
        LivingItemManager.setLiving(living, true);
        host.chest().setItem(26, living);
        world.tick(demand);
        assertTrue(chunk.records().getFirst().working());
        assertTrue(chunk.records().getFirst().passiveScan());
    }

    @Test
    void invalidatedOpenDoesNotEnrollAWorkingContainer() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        ItemStack living = new ItemStack(Items.OBSIDIAN);
        LivingItemManager.setLiving(living, true);
        host.chest().setItem(0, living);
        doAnswer(invocation -> {
            world.player.containerMenu = null;
            return null;
        }).when(world.level).updateNeighbourForOutputSignal(POS, Blocks.CHEST);

        world.open(demand, host.chest());
        world.tick(demand);

        assertNotNull(host.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
        assertTrue(chunk.records().isEmpty(), "A host UUID alone must not authorize processing");
        verify(world.level, never()).getCapability(Capabilities.ItemHandler.BLOCK, POS, null);
        verifyNoInteractions(host.handler());
    }

    @Test
    void nestedOpenUsesTheSameInstalledHostIdentity() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        var identities = new ArrayList<UUID>();
        doAnswer(invocation -> {
            if (identities.isEmpty()) {
                identities.add(host.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
                world.open(demand, host.chest());
                identities.add(host.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
            }
            return null;
        }).when(world.level).updateNeighbourForOutputSignal(POS, Blocks.CHEST);

        world.open(demand, host.chest());

        assertEquals(identities.get(0), identities.get(1), "The nested open must reuse the installed host identity");
        assertEquals(identities.get(0), host.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
        assertTrue(chunk.records().isEmpty(), "A view-only open must not persist a registration");
    }

    @Test
    void restoresSavedIndexAfterDelayedLoadButRejectsReplacementAtSamePosition() {
        World world = new World();
        TestChunk oldChunk = world.loadChunkAt(POS);
        Host oldHost = world.installChest(oldChunk, POS);
        OnDemandBlockContainers beforeReload = newService();
        assertEquals(Boolean.TRUE, beforeReload.togglePassiveScanAt(world.level, POS));
        var indexCodec = Registration.CODEC.listOf();
        var indexSnapshot = indexCodec.encodeStart(NbtOps.INSTANCE, oldChunk.records()).getOrThrow();
        var hostSnapshot = oldHost.chest().saveWithFullMetadata(RegistryAccess.EMPTY);
        beforeReload.onChunkUnload(world.level, oldChunk.levelChunk);
        world.unload(oldChunk);

        OnDemandBlockContainers afterReload = newService();
        TestChunk reloadedChunk = new TestChunk(new ChunkPos(POS));
        reloadedChunk.registrations = indexCodec.parse(NbtOps.INSTANCE, indexSnapshot).getOrThrow();
        var reloadedChest = new ChestBlockEntity(POS, Blocks.CHEST.defaultBlockState());
        reloadedChest.loadWithComponents(hostSnapshot, RegistryAccess.EMPTY);
        Host reloaded = world.installChest(reloadedChunk, reloadedChest);
        var expected = oldChunk.records().getFirst();
        assertEquals(expected.members().getFirst().id(),
            reloaded.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
        clearInvocations(world.level, world.source, reloaded.handler());

        afterReload.onChunkLoad(world.level, reloadedChunk.levelChunk);
        verify(world.level).dimension();
        verifyNoMoreInteractions(world.level);
        verifyNoInteractions(world.source, reloaded.handler());
        verify(reloadedChunk.levelChunk, never()).getBlockEntities();
        verify(reloadedChunk.levelChunk, never()).getBlockEntity(any(BlockPos.class));
        verify(reloadedChunk.levelChunk, never()).getBlockEntity(any(BlockPos.class), any(LevelChunk.EntityCreationType.class));
        world.tick(afterReload);
        verifyNoInteractions(reloaded.handler());
        world.makeAvailable(reloadedChunk);
        world.tick(afterReload);
        verify(reloaded.handler(), atLeastOnce()).getStackInSlot(0);
        assertEquals(List.of(expected), reloadedChunk.records());
        verify(world.source, never()).getChunk(anyInt(), anyInt(), any(), eq(true));

        Host replacement = world.installChest(reloadedChunk, POS);
        replacement.chest().setData(LivingComponents.ON_DEMAND_HOST_ID.get(), expected.members().getFirst().id());
        clearInvocations(world.level, replacement.handler());
        world.tick(afterReload);
        assertTrue(reloadedChunk.records().isEmpty(), "Even a copied ID cannot replace an already bound BE");
        verify(world.level, never()).getCapability(Capabilities.ItemHandler.BLOCK, POS, null);
        verifyNoInteractions(replacement.handler());
    }

    @Test
    void doubleChestUsesOneAnchorAndWaitsForItsUnloadedHalf() {
        World world = new World();
        BlockPos leftPos = new BlockPos(15, 64, 2);
        var leftState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
            .setValue(ChestBlock.TYPE, ChestType.LEFT);
        BlockPos rightPos = leftPos.relative(ChestBlock.getConnectedDirection(leftState));
        TestChunk leftChunk = world.loadChunkAt(leftPos);
        TestChunk rightChunk = world.loadChunkAt(rightPos);
        assertNotEquals(leftChunk.pos, rightChunk.pos);
        var leftChest = new ChestBlockEntity(leftPos, leftState);
        var rightChest = new ChestBlockEntity(rightPos, leftState.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        var contents = new CompoundContainer(leftChest, rightChest);
        Host left = world.installChest(leftChunk, leftChest, contents);
        Host right = world.installChest(rightChunk, rightChest, contents);
        OnDemandBlockContainers demand = newService();
        assertEquals(Boolean.TRUE, demand.togglePassiveScanAt(world.level, leftPos));
        var saved = leftChunk.records().getFirst();
        assertEquals(List.of(leftPos, rightPos), saved.members().stream().map(Member::pos).toList());
        assertTrue(rightChunk.records().isEmpty());

        world.ticking.remove(leftChunk.pos.toLong());
        clearInvocations(world.level, left.handler(), right.handler());
        world.tick(demand);
        verify(world.level).getCapability(Capabilities.ItemHandler.BLOCK, rightPos, null);
        verify(right.handler(), atLeastOnce()).getStackInSlot(53);
        verifyNoInteractions(left.handler());

        demand.onChunkUnload(world.level, rightChunk.levelChunk);
        world.unload(rightChunk);
        world.ticking.add(leftChunk.pos.toLong());
        clearInvocations(world.level, world.source, left.handler(), right.handler());
        world.tick(demand);
        verify(world.level, never()).getCapability(eq(Capabilities.ItemHandler.BLOCK), any(BlockPos.class), any());
        verify(world.source, never()).getChunk(anyInt(), anyInt(), any(), eq(true));
        verifyNoInteractions(left.handler(), right.handler());
        assertEquals(List.of(saved), leftChunk.records());

        world.makeAvailable(rightChunk);
        demand.onChunkLoad(world.level, rightChunk.levelChunk);
        world.tick(demand);
        verify(world.level).getCapability(Capabilities.ItemHandler.BLOCK, leftPos, null);
        verify(left.handler(), atLeastOnce()).getStackInSlot(53);
        verifyNoInteractions(right.handler());
    }

    @Test
    void menuWithTwoIndependentHostsCannotCreateAnEnrollment() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host first = world.installChest(chunk, POS);
        Host other = world.installChest(chunk, NEIGHBOR);
        OnDemandBlockContainers demand = newService();
        var menu = new StorageMenu(world.inventory, first.chest(), other.chest());
        world.player.containerMenu = menu;
        assertNull(ContainerContexts.resolveDemandMenu(world.player, menu));
        demand.open(world.player, menu);
        world.tick(demand);
        verifyNoInteractions(first.handler(), other.handler());
        assertTrue(chunk.records().isEmpty());
    }

    @Test
    void spectatorOpenDoesNotRegisterOrWriteHostId() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        when(world.player.isSpectator()).thenReturn(true);

        world.open(demand, host.chest());
        world.tick(demand);

        assertNull(host.chest().getExistingDataOrNull(LivingComponents.ON_DEMAND_HOST_ID.get()));
        assertTrue(chunk.records().isEmpty());
        verify(world.level, never()).getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(POS), any());
    }

    @Test
    void missingCapabilityBacksOffAndStopsAfterEightFailures() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        AbstractContainerMenu menu = world.open(demand, host.chest());
        world.close(demand, menu);
        when(world.level.getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(POS), any())).thenReturn(null);
        clearInvocations(world.level);

        for (int i = 0; i < 400; i++) world.tick(demand);

        verify(world.level, times(8)).getCapability(Capabilities.ItemHandler.BLOCK, POS, null);
        assertTrue(chunk.records().isEmpty(), "停试且无人看 / 无工作 / 未 pin ⇒ 不保留无效登记");
    }

    @Test
    void zeroSlotsBacksOffAndPassiveScanToggleResets() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, new ChestBlockEntity(POS, Blocks.CHEST.defaultBlockState()),
            new SimpleContainer(0));
        OnDemandBlockContainers demand = newService();
        assertEquals(Boolean.TRUE, demand.togglePassiveScanAt(world.level, POS));
        clearInvocations(world.level);

        for (int i = 0; i < 400; i++) world.tick(demand);
        verify(world.level, times(8)).getCapability(Capabilities.ItemHandler.BLOCK, POS, null);
        assertFalse(chunk.records().isEmpty(), "pin 的条目停试后必须保留");
        assertTrue(chunk.records().getFirst().passiveScan());

        clearInvocations(world.level);
        world.open(demand, host.chest());
        world.tick(demand);
        verify(world.level, atLeastOnce()).getCapability(Capabilities.ItemHandler.BLOCK, POS, null);
    }

    @Test
    void revisionOnlyTickKeepsEntryWithoutPersistingWorking() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        AbstractContainerMenu menu = world.open(demand, host.chest());
        world.close(demand, menu);
        clearInvocations(world.level, host.handler());

        var savedHooks = ContainerTickHooks.snapshotForTest();
        AtomicBoolean wrote = new AtomicBoolean();
        ContainerTickHooks.replaceForTest(List.of(new ContainerTickHook() {
            @Override
            public void onWriteback(TickableContainerContext ctx, TickContext tick) {
                if (wrote.compareAndSet(false, true)) {
                    ctx.setItem(0, new ItemStack(Items.STONE));
                }
            }
        }));
        try {
            world.tick(demand);
            assertTrue(chunk.records().isEmpty(), "revision-only 不写 working=true");

            clearInvocations(world.level, host.handler());
            world.tick(demand);
            assertTrue(chunk.records().isEmpty());

            clearInvocations(world.level, host.handler());
            world.tick(demand);
            verify(world.level, never()).getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(POS), any());
        } finally {
            ContainerTickHooks.replaceForTest(savedHooks);
        }
    }

    @Test
    void capabilityQueryExceptionCountsAsFailure() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        AbstractContainerMenu menu = world.open(demand, host.chest());
        world.close(demand, menu);
        when(world.level.getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(POS), any()))
            .thenThrow(new RuntimeException("boom"));
        clearInvocations(world.level);

        world.tick(demand);
        clearInvocations(world.level);
        world.tick(demand);
        world.tick(demand);
        world.tick(demand);

        verify(world.level, never()).getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(POS), any());
    }

    @Test
    void lookingAtPassiveScanReflectsState() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        when(world.player.getEyePosition()).thenReturn(new Vec3(0, 64, 0));
        when(world.player.getLookAngle()).thenReturn(new Vec3(0, 0, 1));
        when(world.player.blockInteractionRange()).thenReturn(5.0);
        when(world.level.clip(any(ClipContext.class)))
            .thenReturn(new BlockHitResult(new Vec3(POS.getX(), POS.getY(), POS.getZ()), Direction.UP, POS, false));

        assertFalse(demand.isLookingAtPassiveScanInternal(world.player));
        assertEquals(Boolean.TRUE, demand.togglePassiveScanAt(world.level, POS));
        assertTrue(demand.isLookingAtPassiveScanInternal(world.player));
        assertEquals(Boolean.FALSE, demand.togglePassiveScanAt(world.level, POS));
        assertFalse(demand.isLookingAtPassiveScanInternal(world.player));
    }

    @Test
    void registrationStoresPassiveScanUnderItsOwnKey() {
        var registration = new Registration(List.of(new Member(POS, new UUID(1, 2))), true, false);
        var tag = (CompoundTag) Registration.CODEC.encodeStart(NbtOps.INSTANCE, registration).getOrThrow();

        assertTrue(tag.contains("passive_scan"));
        assertFalse(tag.contains("pinned"), "存档键随字段改名，不保留旧键");
        assertTrue(tag.getBoolean("passive_scan"));
    }

    @Test
    void togglePassiveScanAtCreatesAndRemovesIdleEntry() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        Host host = world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();

        assertEquals(Boolean.TRUE, demand.togglePassiveScanAt(world.level, POS));
        assertTrue(chunk.records().getFirst().passiveScan());
        world.tick(demand);
        verify(host.handler(), atLeastOnce()).getStackInSlot(0);

        assertEquals(Boolean.FALSE, demand.togglePassiveScanAt(world.level, POS));
        assertTrue(chunk.records().isEmpty(), "取消 pin 且无工作 / 查看者 ⇒ 移除登记");
    }

    @Test
    void togglePassiveScanAtRejectsBlockWithoutItemHandler() {
        World world = new World();
        TestChunk chunk = world.loadChunkAt(POS);
        world.installChest(chunk, POS);
        OnDemandBlockContainers demand = newService();
        when(world.level.getCapability(eq(Capabilities.ItemHandler.BLOCK), eq(POS), any())).thenReturn(null);

        assertNull(demand.togglePassiveScanAt(world.level, POS));
        assertTrue(chunk.records().isEmpty());
    }

    private static OnDemandBlockContainers newService() {
        return new OnDemandBlockContainers(LivingComponents.ON_DEMAND_HOST_ID::get,
            LivingComponents.ON_DEMAND_REGISTRATIONS::get);
    }

    private record Host(ChestBlockEntity chest, InvWrapper handler) {}

    private static final class TestChunk {
        final ChunkPos pos;
        final LevelChunk levelChunk = mock(LevelChunk.class);
        final Map<BlockPos, Host> hosts = new HashMap<>();
        List<Registration> registrations;

        TestChunk(ChunkPos pos) {
            this.pos = pos;
            when(levelChunk.getPos()).thenReturn(pos);
            when(levelChunk.getBlockEntity(any(BlockPos.class), any(LevelChunk.EntityCreationType.class))).thenAnswer(invocation -> {
                Host host = hosts.get(invocation.getArgument(0));
                return host == null ? null : host.chest();
            });
            when(levelChunk.getBlockEntities()).thenAnswer(invocation -> {
                Map<BlockPos, BlockEntity> blockEntities = new HashMap<>();
                hosts.forEach((blockPos, host) -> blockEntities.put(blockPos, host.chest()));
                return blockEntities;
            });
            var type = LivingComponents.ON_DEMAND_REGISTRATIONS.get();
            when(levelChunk.getExistingDataOrNull(type)).thenAnswer(invocation -> registrations);
            when(levelChunk.setData(eq(type), anyList())).thenAnswer(invocation -> {
                var previous = registrations;
                registrations = List.copyOf(invocation.getArgument(1));
                return previous;
            });
            when(levelChunk.removeData(type)).thenAnswer(invocation -> {
                var previous = registrations;
                registrations = null;
                return previous;
            });
        }

        List<Registration> records() {
            return registrations == null ? List.of() : registrations;
        }
    }

    private static final class World {
        final ServerLevel level = mock(ServerLevel.class);
        final ServerChunkCache source = mock(ServerChunkCache.class);
        final ServerPlayer player = mock(ServerPlayer.class);
        final Inventory inventory = new Inventory(player);
        final Map<Long, TestChunk> loaded = new HashMap<>();
        final Set<Long> ticking = new HashSet<>();
        long gameTime;

        World() {
            var dimensionType = mock(DimensionType.class);
            when(level.dimension()).thenReturn(Level.OVERWORLD);
            when(level.dimensionType()).thenReturn(dimensionType);
            when(level.getGameTime()).thenAnswer(invocation -> gameTime);
            when(level.getChunkSource()).thenReturn(source);
            when(level.hasChunkAt(any(BlockPos.class))).thenAnswer(invocation -> {
                BlockPos pos = invocation.getArgument(0);
                return loaded.containsKey(new ChunkPos(pos).toLong());
            });
            when(source.getChunkNow(anyInt(), anyInt())).thenAnswer(invocation -> {
                TestChunk chunk = loaded.get(ChunkPos.asLong(invocation.getArgument(0), invocation.getArgument(1)));
                return chunk == null ? null : chunk.levelChunk;
            });
            when(source.isPositionTicking(anyLong())).thenAnswer(invocation -> ticking.contains(invocation.getArgument(0)));
            when(level.getBlockEntity(any(BlockPos.class))).thenAnswer(invocation -> {
                Host host = hostAt(invocation.getArgument(0));
                return host == null ? null : host.chest();
            });
            when(level.getBlockState(any(BlockPos.class))).thenAnswer(invocation -> {
                Host host = hostAt(invocation.getArgument(0));
                return host == null ? Blocks.AIR.defaultBlockState() : host.chest().getBlockState();
            });
            when(level.getCapability(eq(Capabilities.ItemHandler.BLOCK), any(BlockPos.class), any()))
                .thenAnswer(invocation -> {
                    Host host = hostAt(invocation.getArgument(1));
                    return host == null ? null : host.handler();
                });
            when(player.serverLevel()).thenReturn(level);
            when(player.level()).thenReturn(level);
            when(player.getUUID()).thenReturn(UUID.randomUUID());
            when(player.getInventory()).thenReturn(inventory);
            when(player.canInteractWithBlock(any(BlockPos.class), anyDouble())).thenReturn(true);
            when(level.mayInteract(eq(player), any(BlockPos.class))).thenReturn(true);
        }

        TestChunk loadChunkAt(BlockPos pos) {
            TestChunk chunk = new TestChunk(new ChunkPos(pos));
            makeAvailable(chunk);
            return chunk;
        }

        void makeAvailable(TestChunk chunk) {
            loaded.put(chunk.pos.toLong(), chunk);
            ticking.add(chunk.pos.toLong());
        }

        void unload(TestChunk chunk) {
            loaded.remove(chunk.pos.toLong());
            ticking.remove(chunk.pos.toLong());
        }

        Host installChest(TestChunk chunk, BlockPos pos) {
            return installChest(chunk, new ChestBlockEntity(pos, Blocks.CHEST.defaultBlockState()));
        }

        Host installChest(TestChunk chunk, ChestBlockEntity chest) {
            return installChest(chunk, chest, chest);
        }

        Host installChest(TestChunk chunk, ChestBlockEntity chest, Container contents) {
            chest.setLevel(level);
            Host host = new Host(chest, spy(new InvWrapper(contents)));
            chunk.hosts.put(chest.getBlockPos(), host);
            return host;
        }

        Host hostAt(BlockPos pos) {
            TestChunk chunk = loaded.get(new ChunkPos(pos).toLong());
            return chunk == null ? null : chunk.hosts.get(pos);
        }

        AbstractContainerMenu open(OnDemandBlockContainers demand, Container storage) {
            AbstractContainerMenu menu = new StorageMenu(inventory, storage);
            player.containerMenu = menu;
            demand.open(player, menu);
            return menu;
        }

        void close(OnDemandBlockContainers demand, AbstractContainerMenu menu) {
            demand.close(player, menu);
            player.containerMenu = null;
        }

        void tick(OnDemandBlockContainers demand) {
            gameTime++;
            demand.tick(level, new IdentityHashMap<>(), new HashSet<>());
        }
    }

    private static final class StorageMenu extends AbstractContainerMenu {
        private final Container storage;

        StorageMenu(Inventory inventory, Container storage, Container... additional) {
            super(MenuType.GENERIC_9x3, MENU_ID);
            this.storage = storage;
            addSlot(new Slot(storage, 0, 0, 0));
            for (Container other : additional) addSlot(new Slot(other, 0, 0, 0));
            addSlot(new Slot(inventory, 0, 0, 0));
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return storage.stillValid(player);
        }
    }
}
