package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import com.qiqi.li.living.api.HasContainerData;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.api.LivingItemRegistrationScope;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.testutil.TestKnownContext;

/**
 * 真实容器循环下的阶段顺序：tick 开始钩子 → 普通功能（扫描首次遇见序）→
 * 容器级数据（priority 升序）→ 写回钩子；同拍移动后函数索引刷新、旧条目本拍跳过、下拍重扫。
 */
@Isolated
class ContainerTickOrderIntegrationTest {

    private static final int DIAMOND_SLOT = 0;
    private static final int EMERALD_SLOT = 1;
    private static final int GOLD_SLOT = 2;
    private static final int MOVED_SLOT = 8;

    private final List<String> log = new ArrayList<>();
    private LivingItemRegistrationScope registration;
    private List<ContainerTickHook> savedHooks;

    private TestKnownContext ctx;
    private Level level;
    private PlainProbe plain;
    private DataProbe dataA;
    private DataProbe dataB;

    private abstract static class Probe implements LivingItemFunction {
        final String id;
        final Item item;
        final List<String> log;

        Probe(String id, Item item, List<String> log) {
            this.id = id;
            this.item = item;
            this.log = log;
        }

        @Override public boolean canApply(ItemStack stack) {
            return stack.is(item) && LivingItemManager.isLivingItem(stack);
        }

        @Override public String getFunctionId() { return id; }
    }

    private static final class PlainProbe extends Probe {
        Consumer<TickContext> onTick;

        PlainProbe(String id, Item item, List<String> log) { super(id, item, log); }

        @Override public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
            if (entries.isEmpty()) return;
            log.add("fn:" + id);
            if (onTick != null) onTick.accept(tick);
        }
    }

    private static final class DataProbe extends Probe implements HasContainerData {
        final int priority;
        Consumer<TickContext> onContainerData;

        DataProbe(String id, Item item, int priority, List<String> log) {
            super(id, item, log);
            this.priority = priority;
        }

        @Override public int getPriority() { return priority; }

        @Override public void tick(List<SlotEntry> entries, ContainerContext context, TickContext tick, Level level) {
            if (entries.isEmpty()) return;
            log.add("fn:" + id);
        }

        @Override public void tickContainerData(List<SlotEntry> entries, ContainerContext context, TickContext tick) {
            if (entries.isEmpty()) return;
            log.add("data:" + id);
            if (onContainerData != null) onContainerData.accept(tick);
        }
    }

    private final class OrderHook implements ContainerTickHook {
        @Override public void onTickStart(ContainerContext context, TickContext tick) {
            log.add("hook:start");
        }

        @Override public void onWriteback(TickableContainerContext context, TickContext tick) {
            log.add("hook:writeback");
        }
    }

    @BeforeEach
    void setUp() {
        plain = new PlainProbe("probe_plain", Items.DIAMOND, log);
        dataA = new DataProbe("probe_data_a", Items.GOLD_INGOT, 0, log);
        dataB = new DataProbe("probe_data_b", Items.EMERALD, 1, log);
        registration = LivingItemRegistrationScope.isolated(List.of(plain, dataA, dataB));
        savedHooks = ContainerTickHooks.snapshotForTest();
        ContainerTickHooks.replaceForTest(List.of(new OrderHook()));

        ItemStackHandler handler = new ItemStackHandler(27);
        handler.setStackInSlot(DIAMOND_SLOT, living(Items.DIAMOND, 1));
        handler.setStackInSlot(EMERALD_SLOT, living(Items.EMERALD, 1));
        handler.setStackInSlot(GOLD_SLOT, living(Items.GOLD_INGOT, 1));
        level = mock(Level.class);
        ctx = new TestKnownContext(handler, level);
    }

    @AfterEach
    void tearDown() {
        if (registration != null) registration.close();
        if (savedHooks != null) ContainerTickHooks.replaceForTest(savedHooks);
        ContainerLivingItemHandler.clearAllCaches();
        ContainerRuntimeCache.clear();
    }

    private static ItemStack living(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    @Test
    @DisplayName("阶段顺序：tick 开始钩子 → 功能(扫描首次遇见序) → 容器数据(priority) → 写回")
    void phases_runInContractOrder() {
        ContainerLivingItemHandler.processContext(ctx, level);

        assertEquals(List.of(
            "hook:start",
            "fn:probe_plain", "fn:probe_data_b", "fn:probe_data_a",
            "data:probe_data_a", "data:probe_data_b",
            "hook:writeback"), log);
    }

    @Test
    @DisplayName("同拍移动：函数索引刷新到新槽，被移动旧条目不执行，快照重建，下拍重新扫描")
    void moveDuringFunctionTick_refreshesIndexAndSkipsStaleEntries() {
        Set<Integer> slotsBeforeMove = new HashSet<>();
        Set<Integer> slotsSeenByContainerData = new HashSet<>();
        boolean[] moved = {false};

        plain.onTick = tick -> {
            slotsBeforeMove.addAll(tick.getFunctionSlots("probe_data_b"));
            ContainerSnapshot before = tick.getSnapshot();
            MoveResult moveResult = ctx.moveStack(EMERALD_SLOT, MOVED_SLOT);
            assertInstanceOf(MoveResult.Success.class, moveResult, "moveResult=" + moveResult);
            assertNotSame(before, tick.getSnapshot(), "移动后同拍快照必须重建");
            moved[0] = true;
        };
        dataA.onContainerData = tick -> slotsSeenByContainerData.addAll(tick.getFunctionSlots("probe_data_b"));

        ContainerLivingItemHandler.processContext(ctx, level);

        assertTrue(moved[0], "探针应已在功能 tick 内完成移动与快照检查");
        assertEquals(Set.of(EMERALD_SLOT), slotsBeforeMove, "移动前索引指向旧槽");
        assertEquals(Set.of(MOVED_SLOT), slotsSeenByContainerData,
            "refreshMovedFunctionSlots 后容器级功能读到的索引已指向新槽");
        assertEquals(List.of(
            "hook:start",
            "fn:probe_plain", "fn:probe_data_a",
            "data:probe_data_a",
            "hook:writeback"), log,
            "被移动槽的旧条目（dataB）本拍功能 tick 与容器数据都不执行");

        plain.onTick = null;   // 下一拍不再搬（EMERALD 已在新槽）
        log.clear();
        ContainerLivingItemHandler.processContext(ctx, level);

        assertTrue(log.contains("fn:probe_data_b"), "下一拍重新扫描后新位置恢复执行");
        assertTrue(log.contains("data:probe_data_b"), "下一拍容器级数据也按新位置执行");
        assertTrue(log.contains("fn:probe_plain"), "未移动的 DIAMOND 仍照常执行");
    }
}
