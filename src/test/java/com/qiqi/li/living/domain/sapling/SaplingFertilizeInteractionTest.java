package com.qiqi.li.living.domain.sapling;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.SimpleContainerContext;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.living.domain.hopper.TransferPipeline;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.model.ResolvedSlots;
import com.qiqi.li.living.transfer.FilterData;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SaplingFertilizeInteractionTest {
    private static final BlockPos HOST = new BlockPos(96, 64, 96);
    private static final BlockPos INPUT = HOST.south();
    private static final BlockPos OUTPUT = HOST.north();
    private static final int SOURCE = 2;
    private static final int TARGET = 4;

    enum Route {
        LOCAL(false, false), PUSH(false, true), PULL(true, false), DIRECT(true, true);

        final boolean neighborSource;
        final boolean neighborTarget;

        Route(boolean neighborSource, boolean neighborTarget) {
            this.neighborSource = neighborSource;
            this.neighborTarget = neighborTarget;
        }
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void allRoutesDebitOneAndCommitWithoutMutatingTheBorrowedStack(Route route) {
        ServerLevel level = level();
        Host host = chest(level, HOST, null);
        Host from = route.neighborSource ? chest(level, INPUT, Direction.NORTH) : host;
        Host to = route.neighborTarget ? chest(level, OUTPUT, Direction.SOUTH) : host;
        from.inventory().setItem(SOURCE, new ItemStack(Items.BONE_MEAL, 6));
        if (route.neighborTarget) {
            for (int slot = 0; slot < TARGET; slot++) to.inventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        to.inventory().setItem(TARGET, planted());
        ItemStack borrowed = to.inventory().getItem(TARGET);

        assertTrue(transfer(level, host, route));
        assertEquals(5, from.inventory().getItem(SOURCE).getCount());
        assertEquals(SaplingPlant.Phase.PLANTED, phase(borrowed));
        assertEquals(SaplingPlant.Phase.SEEDLING, phase(to.inventory().getItem(TARGET)));
        if (!route.neighborTarget) {
            verify(host.context()).syncSlotToClients(eq(TARGET), argThat(stack ->
                phase(stack) == SaplingPlant.Phase.SEEDLING));
        }
    }

    @Test
    void maturePlantAndLivingBoneMealNeverConsumeCargo() {
        ServerLevel level = level();
        Host host = chest(level, HOST, null);
        host.inventory().setItem(TARGET, planted());
        ItemStack living = new ItemStack(Items.BONE_MEAL, 3);
        LivingItemManager.setLiving(living, true);
        host.inventory().setItem(SOURCE, living);
        assertFalse(transfer(level, host, Route.LOCAL));
        assertEquals(3, host.inventory().getItem(SOURCE).getCount());
        assertEquals(SaplingPlant.Phase.PLANTED, phase(host.inventory().getItem(TARGET)));

        host.inventory().setItem(SOURCE, new ItemStack(Items.BONE_MEAL, 3));
        assertTrue(transfer(level, host, Route.LOCAL));
        assertTrue(transfer(level, host, Route.LOCAL));
        assertFalse(transfer(level, host, Route.LOCAL));
        assertEquals(1, host.inventory().getItem(SOURCE).getCount());
        assertEquals(SaplingPlant.Phase.MATURE, phase(host.inventory().getItem(TARGET)));
    }

    @Test
    void unprovenSidedDestinationDoesNotSpendPowderOrChangeTheTickSlot() {
        ServerLevel level = level();
        Host host = chest(level, HOST, null);
        Host target = chest(level, OUTPUT, Direction.SOUTH);
        host.inventory().setItem(SOURCE, new ItemStack(Items.BONE_MEAL, 6));
        target.inventory().setItem(0, planted());
        ItemStackHandler unknownSide = new ItemStackHandler(1);
        unknownSide.setStackInSlot(0, target.inventory().getItem(0).copy());
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, OUTPUT, Direction.SOUTH)).thenReturn(unknownSide);

        assertFalse(transfer(level, host, Route.PUSH));
        assertEquals(6, host.inventory().getItem(SOURCE).getCount());
        assertEquals(SaplingPlant.Phase.PLANTED, phase(target.inventory().getItem(0)));
        assertEquals(SaplingPlant.Phase.PLANTED, phase(unknownSide.getStackInSlot(0)));
    }

    @Test
    void falseRealExtractionReceiptDoesNotAdvanceOrMintAReturn() {
        ServerLevel level = level();
        Host host = chest(level, HOST, null);
        host.inventory().setItem(TARGET, planted());
        ItemStackHandler neighbor = new ItemStackHandler(1) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return super.extractItem(slot, amount, true);
            }
        };
        neighbor.setStackInSlot(0, new ItemStack(Items.BONE_MEAL, 3));
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, INPUT, Direction.NORTH)).thenReturn(neighbor);

        assertFalse(transfer(level, host, Route.PULL));
        assertEquals(3, neighbor.getStackInSlot(0).getCount());
        assertEquals(SaplingPlant.Phase.PLANTED, phase(host.inventory().getItem(TARGET)));
    }

    @Test
    void targetChangingDuringRealExtractionRejectsCommitAndRefundsExactlyOne() {
        ServerLevel level = level();
        Host host = chest(level, HOST, null);
        host.inventory().setItem(TARGET, planted());
        ItemStackHandler neighbor = new ItemStackHandler(1) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!simulate) host.inventory().setItem(TARGET, new ItemStack(Items.STONE));
                return super.extractItem(slot, amount, simulate);
            }
        };
        neighbor.setStackInSlot(0, new ItemStack(Items.BONE_MEAL, 3));
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, INPUT, Direction.NORTH)).thenReturn(neighbor);

        assertFalse(transfer(level, host, Route.PULL));
        assertEquals(3, neighbor.getStackInSlot(0).getCount());
        assertTrue(host.inventory().getItem(TARGET).is(Items.STONE));
    }

    private static boolean transfer(ServerLevel level, Host host, Route route) {
        int source = route.neighborSource ? -1 : SOURCE;
        int target = route.neighborTarget ? -1 : TARGET;
        var slots = ResolvedSlots.ofTransfer(source, target, Pos2D.UP, Pos2D.DOWN);
        return TransferPipeline.execute(host.context(), level, 0, source, target, 6, 6, FilterData.EMPTY,
            slots, null, new TickContext(host.context()));
    }

    private static ServerLevel level() {
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        PlayerList players = mock(PlayerList.class);
        when(level.dimension()).thenReturn(Level.OVERWORLD);
        when(level.getServer()).thenReturn(server);
        when(server.getPlayerList()).thenReturn(players);
        when(players.getPlayers()).thenReturn(List.of());
        return level;
    }

    private static Host chest(ServerLevel level, BlockPos pos, Direction side) {
        var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        var chest = new ChestBlockEntity(pos, state);
        chest.setLevel(level);
        var handler = new InvWrapper(chest);
        when(level.hasChunkAt(pos)).thenReturn(true);
        when(level.getBlockEntity(pos)).thenReturn(chest);
        when(level.getBlockState(pos)).thenReturn(state);
        when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)).thenReturn(handler);
        if (side != null) when(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side)).thenReturn(handler);
        return new Host(chest, spy(new SimpleContainerContext(handler, null, List.of(pos), List.of(chest), level)));
    }

    private static ItemStack planted() {
        ItemStack stack = new ItemStack(Items.DIRT);
        LivingItemManager.setLiving(stack, true);
        LivingSaplingFunction.setPlant(stack, SaplingPlant.planted(new ItemStack(Items.OAK_SAPLING), true, false));
        return stack;
    }

    private static SaplingPlant.Phase phase(ItemStack stack) {
        return LivingSaplingFunction.plant(stack).phase();
    }

    private record Host(ChestBlockEntity inventory, SimpleContainerContext context) {}
}
