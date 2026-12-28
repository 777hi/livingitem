package com.qiqi.li.living.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * {@link SlotInteractions} 顺序与兜底守卫（对照 {@code LivingItemManager.sortFunctionsByPriority}
 * + {@code TickOrderTest}）：
 *
 * <ul>
 *   <li>内置交互默认 priority 0（零行为变化）；排序稳定，不同优先级与注册先后无关；</li>
 *   <li>命中但未生效 → 继续下一条；全部未命中 / 不生效 → 返回 false 且不触碰源槽，
 *       由调用方回落通用传输兜底。</li>
 * </ul>
 */
class SlotInteractionOrderTest {

    private static final ServerLevel LEVEL = mock(ServerLevel.class);
    private static final BlockPos ORIGIN = BlockPos.ZERO;

    private List<SlotInteraction> saved;

    @BeforeEach
    void saveRegistry() {
        saved = SlotInteractions.snapshotForTest();
    }

    @AfterEach
    void restoreRegistry() {
        SlotInteractions.replaceForTest(saved);
    }

    /** 测试交互：按货物类型匹配，记录 interact 调用顺序，可配 priority 与是否生效。 */
    private static final class Stub implements SlotInteraction {
        final String name;
        final int priority;
        final Item cargoItem;
        final boolean effective;
        final List<String> order;
        int interactCalls;

        Stub(String name, int priority, Item cargoItem, boolean effective, List<String> order) {
            this.name = name;
            this.priority = priority;
            this.cargoItem = cargoItem;
            this.effective = effective;
            this.order = order;
        }

        @Override public int priority() { return priority; }

        @Override public boolean matches(ItemStack cargo, ItemStack target) {
            return !cargo.isEmpty() && cargo.is(cargoItem);
        }

        @Override public boolean interact(ItemStack cargo, ItemStack target, ServerLevel level, BlockPos origin) {
            interactCalls++;
            order.add(name);
            return effective;
        }
    }

    @Test
    @DisplayName("内置交互都声明默认优先级 0（未有意改序）")
    void builtInInteractions_defaultToPriorityZero() {
        List<SlotInteraction> registered = SlotInteractions.snapshotForTest();
        assertFalse(registered.isEmpty(), "测试环境应已注册内置槽位交互");
        for (SlotInteraction interaction : registered) {
            assertEquals(0, interaction.priority(),
                interaction.getClass().getName() + " 未声明优先级时应为 0 —— 非 0 会改变同组合匹配顺序");
        }
    }

    @Test
    @DisplayName("排序稳定：priority 小在前，同优先级保持原顺序")
    void sortByPriority_isStable() {
        List<String> order = new ArrayList<>();
        Stub a = new Stub("a", 5, Items.BONE_MEAL, true, order);
        Stub b = new Stub("b", 1, Items.BONE_MEAL, true, order);
        Stub c = new Stub("c", 5, Items.BONE_MEAL, true, order);
        Stub d = new Stub("d", 1, Items.BONE_MEAL, true, order);

        assertEquals(List.of(b, d, a, c), SlotInteractions.sortByPriority(List.of(a, b, c, d)));
    }

    @Test
    @DisplayName("注册按优先级重排：先注册高优先级也不会抢先")
    void register_sortsByPriorityNotRegistrationOrder() {
        SlotInteractions.replaceForTest(List.of());
        List<String> order = new ArrayList<>();
        Stub high = new Stub("high", 5, Items.BONE_MEAL, true, order);
        Stub low = new Stub("low", -1, Items.BONE_MEAL, true, order);
        Stub lowLater = new Stub("lowLater", -1, Items.BONE_MEAL, true, order);

        SlotInteractions.register(high);
        SlotInteractions.register(low);
        SlotInteractions.register(lowLater);

        assertEquals(List.of(low, lowLater, high), SlotInteractions.snapshotForTest(),
            "priority 小的在前；同 priority 保持注册顺序");
    }

    @Test
    @DisplayName("分发按优先级：低优先级先匹配并生效后短路，高优先级不再被调用")
    void tryInteract_lowerPriorityWinsRegardlessOfInsertion() {
        List<String> order = new ArrayList<>();
        Stub high = new Stub("high", 5, Items.BONE_MEAL, true, order);
        Stub low = new Stub("low", -1, Items.BONE_MEAL, true, order);
        SlotInteractions.replaceForTest(List.of(high, low));
        SlotAccessor source = mock(SlotAccessor.class);
        when(source.simulateExtract(1)).thenReturn(new ItemStack(Items.BONE_MEAL));

        assertTrue(SlotInteractions.tryInteract(source,
            new ItemStack(Items.BONE_MEAL), new ItemStack(Items.WHEAT), LEVEL, ORIGIN));

        assertEquals(List.of("low"), order);
        assertEquals(0, high.interactCalls, "低优先级生效后不得再问高优先级");
    }

    @Test
    @DisplayName("命中但未生效：继续下一条，不扣货；全部不生效则返回 false 交调用方兜底")
    void matchedButIneffective_fallsThroughWithoutConsuming() {
        List<String> order = new ArrayList<>();
        Stub first = new Stub("first", -1, Items.BONE_MEAL, false, order);
        Stub second = new Stub("second", 0, Items.BONE_MEAL, true, order);
        SlotInteractions.replaceForTest(List.of(first, second));
        SlotAccessor source = mock(SlotAccessor.class);
        when(source.simulateExtract(1)).thenReturn(new ItemStack(Items.BONE_MEAL));

        assertTrue(SlotInteractions.tryInteract(source,
            new ItemStack(Items.BONE_MEAL), new ItemStack(Items.WHEAT), LEVEL, ORIGIN));
        assertEquals(List.of("first", "second"), order, "前一条命中但返回 false ⇒ 继续下一条");

        List<String> declinedOrder = new ArrayList<>();
        Stub declined = new Stub("declined", 0, Items.BONE_MEAL, false, declinedOrder);
        SlotInteractions.replaceForTest(List.of(declined));
        SlotAccessor unused = mock(SlotAccessor.class);
        when(unused.simulateExtract(1)).thenReturn(new ItemStack(Items.BONE_MEAL));

        assertFalse(SlotInteractions.tryInteract(unused,
            new ItemStack(Items.BONE_MEAL), new ItemStack(Items.WHEAT), LEVEL, ORIGIN));
        assertEquals(List.of("declined"), declinedOrder);
        verify(unused, never()).extract(anyInt(), any());
    }

    @Test
    @DisplayName("未命中兜底：空注册表 / 不匹配的货物 ⇒ false 且不触碰源槽")
    void unmatchedOrEmptyRegistry_fallsBackWithoutTouchingSource() {
        SlotInteractions.replaceForTest(List.of());
        SlotAccessor source = mock(SlotAccessor.class);
        ItemStack cargo = new ItemStack(Items.BONE_MEAL);
        ItemStack target = new ItemStack(Items.WHEAT);

        assertFalse(SlotInteractions.canInteract(cargo, target));
        assertFalse(SlotInteractions.tryInteract(source, cargo, target, LEVEL, ORIGIN));
        verifyNoInteractions(source);

        List<String> order = new ArrayList<>();
        SlotInteractions.replaceForTest(List.of(new Stub("other", 0, Items.WHEAT_SEEDS, true, order)));
        assertFalse(SlotInteractions.canInteract(cargo, target), "无交互匹配 ⇒ 交给调用方通用路径");
        assertFalse(SlotInteractions.tryInteract(source, cargo, target, LEVEL, ORIGIN));
        verifyNoInteractions(source);
    }

    @Test
    @DisplayName("拉取入口未命中同样静默回落：返回 false，不调用交互")
    void tryInteractFromNeighbor_noMatch_returnsFalse() {
        SlotInteractions.replaceForTest(List.of());
        IItemHandler neighbor = mock(IItemHandler.class);
        when(neighbor.getSlots()).thenReturn(1);
        when(neighbor.getStackInSlot(0)).thenReturn(new ItemStack(Items.BONE_MEAL));

        assertFalse(SlotInteractions.tryInteractFromNeighbor(
            neighbor, ORIGIN, new ItemStack(Items.WHEAT), LEVEL, null, ORIGIN));
    }
}
