package com.qiqi.li.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import com.qiqi.li.living.api.HasDirection;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.api.LivingItemRegistrationScope;
import com.qiqi.li.living.domain.furnace.LivingFurnaceFunction;
import com.qiqi.li.living.domain.hopper.LivingHopperFunction;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.model.SlotMapping;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 方向包：真实光标旧路径不回归；创造虚拟光标借入、回包与非授权拒绝。 */
@Isolated
class DirectionPacketTest {
    private final List<CarriedUpdatePacket> replies = new ArrayList<>();
    private LivingItemRegistrationScope registration;
    private RegistryAccess registry;
    private ServerPlayer player;
    private RecordingInventoryMenu menu;

    @BeforeEach
    void setUp() throws Exception {
        registration = LivingItemRegistrationScope.isolated(
            List.of(new LivingHopperFunction(), new LivingFurnaceFunction()));
        registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        player = mock(ServerPlayer.class);
        when(player.registryAccess()).thenReturn(registry);
        when(player.getName()).thenReturn(Component.literal("tester"));
        Inventory inventory = new Inventory(player);
        when(player.getInventory()).thenReturn(inventory);
        menu = new RecordingInventoryMenu(inventory, player);
        Field inventoryMenu = Player.class.getDeclaredField("inventoryMenu");
        inventoryMenu.setAccessible(true);
        inventoryMenu.set(player, menu);
        player.containerMenu = menu;
        player.connection = mock(ServerGamePacketListenerImpl.class);
    }

    @AfterEach
    void tearDown() {
        if (registration != null) registration.close();
    }

    @Test
    void hopperCodec_roundTripsPlainAndCreativeEnvelope() {
        CompoundTag mapping = SlotMapping.fromDirections(Pos2D.UP, Pos2D.DOWN).toNBT();
        roundTripHopper(new HopperDirectionPacket(mapping));
        CompoundTag carried = tag(living(Items.HOPPER));
        roundTripHopper(new HopperDirectionPacket(mapping, carried, 7, 0x1020304050607080L));
    }

    @Test
    void slotCodec_roundTripsSingleAndBatchEntries() {
        roundTripSlot(new SlotDirectionPacket("living_furnace", "input", 0, -1));
        CompoundTag carried = tag(living(Items.FURNACE));
        roundTripSlot(new SlotDirectionPacket("living_furnace", List.of(
            new SlotDirectionPacket.Entry("input", 0, -1),
            new SlotDirectionPacket.Entry("fuel", 1, 0)), carried, 0, 88));
    }

    @Test
    void hopperCreative_borrowsUpdatesRestoresAndReplies() {
        when(player.isCreative()).thenReturn(true);
        ItemStack hopper = living(Items.HOPPER);
        CompoundTag candidate = tag(hopper);
        CompoundTag candidateBefore = candidate.copy();
        SlotMapping expected = SlotMapping.fromDirections(Pos2D.UP, Pos2D.DOWN);

        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(expected.toNBT(), candidate, menu.containerId, 71), replies::add);

        assertEquals(1, replies.size());
        assertEquals(menu.containerId, replies.getFirst().menuId());
        assertEquals(71, replies.getFirst().requestId());
        assertNotSame(candidate, replies.getFirst().carriedTag());
        assertEquals(candidateBefore, candidate, "请求中的候选 NBT 不得被就地改写");
        ItemStack result = ItemStack.parseOptional(registry, replies.getFirst().carriedTag());
        var direction = LivingHopperFunction.readDirectionData(result);
        assertEquals(Pos2D.UP, direction.sourceOffset());
        assertEquals(Pos2D.DOWN, direction.targetOffset());
        assertTrue(LivingItemManager.isLivingItem(result));
        assertTrue(menu.getCarried().isEmpty(), "借入后必须还原空真实光标");
        assertEquals(2, menu.writes);
        verifyNoInteractions(player.connection);
    }

    @Test
    void hopperCreative_rejectionsReplyOriginalAndNeverBorrow() {
        when(player.isCreative()).thenReturn(true);
        CompoundTag candidate = tag(living(Items.HOPPER));
        CompoundTag mapping = SlotMapping.fromDirections(Pos2D.UP, Pos2D.DOWN).toNBT();

        // 错误 menuId
        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(mapping, candidate, menu.containerId + 1, 72), replies::add);
        assertOriginalReply(candidate, menu.containerId + 1, 72);
        assertEquals(0, menu.writes);

        // 真实光标非空
        ItemStack real = new ItemStack(Items.STONE, 2);
        menu.setCarried(real);
        menu.writes = 0;
        replies.clear();
        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(mapping, candidate, menu.containerId, 73), replies::add);
        assertOriginalReply(candidate, menu.containerId, 73);
        assertEquals(0, menu.writes);
        assertTrue(menu.getCarried() == real);
    }

    @Test
    void hopperCreative_nonLivingOrNonHopperCandidateIsRejectedAfterCleanup() {
        when(player.isCreative()).thenReturn(true);
        SlotMapping mapping = SlotMapping.fromDirections(Pos2D.UP, Pos2D.DOWN);
        for (ItemStack candidateStack : List.of(living(Items.FURNACE), new ItemStack(Items.HOPPER))) {
            menu.setCarried(ItemStack.EMPTY);
            menu.writes = 0;
            replies.clear();
            CompoundTag candidate = tag(candidateStack);
            ServerPacketHandler.handleHopperDirection(player,
                new HopperDirectionPacket(mapping.toNBT(), candidate, menu.containerId, 74), replies::add);
            assertOriginalReply(candidate, menu.containerId, 74);
            assertTrue(menu.getCarried().isEmpty());
            assertEquals(2, menu.writes, "借入后仍须清空");
            verifyNoInteractions(player.connection);
        }
    }

    @Test
    void hopperVirtualRequiresCreativeAndPositiveRequestIdAndInventoryMenu() {
        CompoundTag candidate = tag(living(Items.HOPPER));
        CompoundTag mapping = SlotMapping.fromDirections(Pos2D.UP, Pos2D.DOWN).toNBT();

        // 非创造带 tag：拒绝并回原候选
        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(mapping, candidate, menu.containerId, 75), replies::add);
        assertOriginalReply(candidate, menu.containerId, 75);
        assertEquals(0, menu.writes);

        // 创造但 requestId 非正：不借入、不回包
        when(player.isCreative()).thenReturn(true);
        replies.clear();
        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(mapping, candidate, menu.containerId, 0), replies::add);
        assertTrue(replies.isEmpty());
        assertEquals(0, menu.writes);

        // 创造但不是 inventoryMenu：拒绝并回原候选
        AbstractContainerMenu other = new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player p) { return true; }
        };
        player.containerMenu = other;
        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(mapping, candidate, 0, 76), replies::add);
        assertOriginalReply(candidate, 0, 76);
        assertEquals(0, menu.writes);
    }

    @Test
    void hopperRealCarriedPath_isUnchangedInSurvival() {
        ItemStack hopper = living(Items.HOPPER);
        menu.setCarried(hopper);
        menu.writes = 0;
        SlotMapping expected = SlotMapping.fromDirections(Pos2D.LEFT, Pos2D.RIGHT);

        ServerPacketHandler.handleHopperDirection(player,
            new HopperDirectionPacket(expected.toNBT()), replies::add);

        var direction = LivingHopperFunction.readDirectionData(hopper);
        assertEquals(Pos2D.LEFT, direction.sourceOffset());
        assertEquals(Pos2D.RIGHT, direction.targetOffset());
        assertEquals(0, menu.writes);
        assertTrue(replies.isEmpty());
        verify(player.connection).send(any(net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket.class));
    }

    @Test
    void slotCreative_borrowsAppliesWholeBatchAndRepliesOnce() {
        when(player.isCreative()).thenReturn(true);
        ItemStack furnace = living(Items.FURNACE);
        CompoundTag candidate = tag(furnace);
        LivingFurnaceFunction furnaceFunction = new LivingFurnaceFunction();
        Pos2D defaultOutput = furnaceFunction.getSlotDirection(furnace, "output");

        ServerPacketHandler.handleSlotDirection(player, new SlotDirectionPacket(
            furnaceFunction.getFunctionId(), List.of(
                new SlotDirectionPacket.Entry("input", Pos2D.UP.x(), Pos2D.UP.y()),
                new SlotDirectionPacket.Entry("fuel", Pos2D.RIGHT.x(), Pos2D.RIGHT.y())),
            candidate, menu.containerId, 81), replies::add);

        assertEquals(1, replies.size());
        assertEquals(81, replies.getFirst().requestId());
        ItemStack result = ItemStack.parseOptional(registry, replies.getFirst().carriedTag());
        assertEquals(Pos2D.UP, slotDirection(result, furnaceFunction, "input"));
        assertEquals(Pos2D.RIGHT, slotDirection(result, furnaceFunction, "fuel"));
        assertEquals(defaultOutput, slotDirection(result, furnaceFunction, "output"), "未提交槽位保持默认");
        assertTrue(menu.getCarried().isEmpty());
        assertEquals(2, menu.writes);
        verifyNoInteractions(player.connection);
    }

    @Test
    void slotCreative_undeclaredSlotOrWrongFunctionRejectsAndRepliesOriginal() {
        when(player.isCreative()).thenReturn(true);
        CompoundTag candidate = tag(living(Items.FURNACE));
        for (SlotDirectionPacket packet : List.of(
                new SlotDirectionPacket("living_furnace", List.of(
                    new SlotDirectionPacket.Entry("input", 0, -1),
                    new SlotDirectionPacket.Entry("nope", 1, 0)), candidate, menu.containerId, 82),
                new SlotDirectionPacket("wrong_function", List.of(
                    new SlotDirectionPacket.Entry("input", 0, -1)), candidate, menu.containerId, 83),
                new SlotDirectionPacket("living_furnace", List.of(), candidate, menu.containerId, 84))) {
            menu.setCarried(ItemStack.EMPTY);
            menu.writes = 0;
            replies.clear();
            ServerPacketHandler.handleSlotDirection(player, packet, replies::add);
            assertEquals(1, replies.size());
            assertEquals(candidate, replies.getFirst().carriedTag());
            assertTrue(menu.getCarried().isEmpty());
        }
    }

    @Test
    void slotRealCarriedPath_updatesAndNotifiesInSurvival() {
        ItemStack furnace = living(Items.FURNACE);
        menu.setCarried(furnace);
        menu.writes = 0;
        LivingFurnaceFunction furnaceFunction = new LivingFurnaceFunction();

        ServerPacketHandler.handleSlotDirection(player, new SlotDirectionPacket(
            furnaceFunction.getFunctionId(), "input", Pos2D.LEFT.x(), Pos2D.LEFT.y()), replies::add);

        assertEquals(Pos2D.LEFT, slotDirection(furnace, furnaceFunction, "input"));
        assertEquals(0, menu.writes);
        assertTrue(replies.isEmpty());
        verify(player.connection).send(any(net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket.class));
    }

    @Test
    void hopperPayloadContext_routesCorrelatedReplyThroughReplyConsumer() {
        when(player.isCreative()).thenReturn(true);
        IPayloadContext context = mock(IPayloadContext.class);
        when(context.player()).thenReturn(player);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }).when(context).enqueueWork(any(Runnable.class));
        CompoundTag candidate = tag(living(Items.HOPPER));
        CompoundTag mapping = SlotMapping.fromDirections(Pos2D.UP, Pos2D.DOWN).toNBT();

        HopperDirectionPacket.handle(new HopperDirectionPacket(mapping, candidate, menu.containerId, 91), context);

        var captor = org.mockito.ArgumentCaptor.forClass(CarriedUpdatePacket.class);
        verify(context).reply(captor.capture());
        assertEquals(menu.containerId, captor.getValue().menuId());
        assertEquals(91, captor.getValue().requestId());
        assertTrue(menu.getCarried().isEmpty());
    }

    private static Pos2D slotDirection(ItemStack stack, HasDirection dir, String slotName) {
        return dir.getSlotDirection(stack, slotName);
    }

    private static ItemStack living(net.minecraft.world.item.Item item) {
        ItemStack stack = new ItemStack(item);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private CompoundTag tag(ItemStack stack) {
        return (CompoundTag) stack.saveOptional(registry);
    }

    private void assertOriginalReply(CompoundTag candidate, int menuId, long requestId) {
        assertEquals(List.of(new CarriedUpdatePacket(candidate, menuId, requestId)), replies);
        assertNotSame(candidate, replies.getFirst().carriedTag());
    }

    private static void roundTripHopper(HopperDirectionPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            HopperDirectionPacket.STREAM_CODEC.encode(buf, packet);
            assertEquals(packet, HopperDirectionPacket.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    private static void roundTripSlot(SlotDirectionPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            SlotDirectionPacket.STREAM_CODEC.encode(buf, packet);
            assertEquals(packet, SlotDirectionPacket.STREAM_CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    private static class RecordingInventoryMenu extends InventoryMenu {
        int writes;
        RecordingInventoryMenu(Inventory inventory, Player player) { super(inventory, true, player); }
        @Override public void setCarried(ItemStack stack) { writes++; super.setCarried(stack); }
    }
}