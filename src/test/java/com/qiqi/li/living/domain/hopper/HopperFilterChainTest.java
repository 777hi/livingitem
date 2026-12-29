package com.qiqi.li.living.domain.hopper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.Grid;
import com.qiqi.li.living.model.Pos2D;
import com.qiqi.li.living.transfer.FilterData;
import com.qiqi.li.living.transfer.SlotResolver;
import com.qiqi.li.testutil.FakeContainerContext;

/**
 * 活漏斗过滤链传递回归（living-hopper-tech.md §2.4.6 / §12.3）。
 *
 * <p>语义：source 槽货物注册黑名单、target 槽货物注册白名单；名单从注册漏斗出发沿
 * source/target 指向的活漏斗逐跳单向传播，不回流、不绕环，注册漏斗不持有自己发出的名单。</p>
 */
class HopperFilterChainTest {

    /** 容器 27 槽、9 列；链布局统一放第 1 行（槽 9..17）避开边界换行。 */
    private static FakeContainerContext container() {
        return new FakeContainerContext(27, 9);
    }

    private static ItemStack hopper(Pos2D source, Pos2D target) {
        return hopper(source, target, 1);
    }

    private static ItemStack hopper(Pos2D source, Pos2D target, int count) {
        ItemStack stack = new ItemStack(Items.HOPPER, count);
        LivingItemManager.setLiving(stack, true);
        LivingHopperData.set(stack, LivingHopperData.of(stack)
            .withDirection(new DirectionTransferData(source, target)));
        return stack;
    }

    /** 按 HopperSnapshotProvider 的口径计算 sourceOf/targetOf 后调用 HopperFilterBuilder.buildAll。 */
    private static FilterData[] build(ContainerContext ctx) {
        int size = ctx.getSize();
        Grid grid = Grid.of(size, ctx.getWidth());
        int[] sourceOf = new int[size];
        int[] targetOf = new int[size];
        Arrays.fill(sourceOf, -1);
        Arrays.fill(targetOf, -1);
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = ctx.getItem(slot);
            if (!LivingHopperFunction.isLivingHopper(stack)) continue;
            DirectionTransferData dir = LivingHopperData.of(stack).direction();
            sourceOf[slot] = SlotResolver.resolve(slot, dir.sourceOffset(), grid);
            targetOf[slot] = SlotResolver.resolve(slot, dir.targetOffset(), grid);
        }
        return HopperFilterBuilder.buildAll(ctx, size, sourceOf, targetOf);
    }

    @Test
    @DisplayName("2段链 [A][H1→][H2→][B]：H1 只拿白[B]，H2 只拿黑[A]（不反向传染）")
    void twoSegmentChain_eachGetsOnlyOtherEntry() {
        FakeContainerContext ctx = container();
        ctx.set(9, new ItemStack(Items.DIAMOND));      // A
        ctx.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT));  // H1: source=9, target=11
        ctx.set(11, hopper(Pos2D.LEFT, Pos2D.RIGHT));  // H2: source=10, target=12
        ctx.set(12, new ItemStack(Items.IRON_INGOT));  // B

        FilterData[] filters = build(ctx);

        FilterData h1 = filters[10];
        assertTrue(h1.whitelist().contains("minecraft:iron_ingot"), "H1 应有白名单 B，实际: " + h1);
        assertEquals(List.of(12), h1.whitelistSlots());
        assertTrue(h1.blacklist().isEmpty(), "H1 不应被自己的黑[A] 或 H2 反向传染，实际: " + h1);

        FilterData h2 = filters[11];
        assertTrue(h2.blacklist().contains("minecraft:diamond"), "H2 应有黑名单 A，实际: " + h2);
        assertEquals(List.of(9), h2.blacklistSlots());
        assertTrue(h2.whitelist().isEmpty(), "H2 不应拿回自己注册的白[B]，实际: " + h2);
    }

    @Test
    @DisplayName("3段链 [A][H1→][H2→][H3→][B]：H1=白[B]，H2=黑[A]+白[B]，H3=黑[A]")
    void threeSegmentChain_middleGetsBothEnds() {
        FakeContainerContext ctx = container();
        ctx.set(9, new ItemStack(Items.DIAMOND));      // A
        ctx.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT));  // H1
        ctx.set(11, hopper(Pos2D.LEFT, Pos2D.RIGHT));  // H2（中继，无自身货物）
        ctx.set(12, hopper(Pos2D.LEFT, Pos2D.RIGHT));  // H3
        ctx.set(13, new ItemStack(Items.IRON_INGOT));  // B

        FilterData[] filters = build(ctx);

        assertTrue(filters[10].whitelist().contains("minecraft:iron_ingot"));
        assertTrue(filters[10].blacklist().isEmpty());

        assertTrue(filters[11].blacklist().contains("minecraft:diamond"));
        assertTrue(filters[11].whitelist().contains("minecraft:iron_ingot"));
        assertEquals(List.of(9), filters[11].blacklistSlots());
        assertEquals(List.of(13), filters[11].whitelistSlots());

        assertTrue(filters[12].blacklist().contains("minecraft:diamond"));
        assertEquals(List.of(9), filters[12].blacklistSlots());
        assertTrue(filters[12].whitelist().isEmpty());
    }

    @Test
    @DisplayName("互相指向 A.target=B 且 B.target=A：双方各拿对方注册的条目就停，不并集")
    void mutualTargeting_stopsAfterOtherEntry() {
        FakeContainerContext ctx = container();
        ctx.set(9, new ItemStack(Items.DIAMOND));      // A 的 source 货物
        ctx.set(2, new ItemStack(Items.IRON_INGOT));   // B 的 source 货物（B 正上方）
        ctx.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT));  // A: source=9, target=11(B)
        ctx.set(11, hopper(Pos2D.UP, Pos2D.LEFT));     // B: source=2, target=10(A)

        FilterData[] filters = build(ctx);

        FilterData a = filters[10];
        assertEquals(List.of("minecraft:iron_ingot"), a.blacklist(), "A 只应收下 B 注册的铁锭: " + a);
        assertEquals(List.of(2), a.blacklistSlots());
        assertTrue(a.whitelist().isEmpty());

        FilterData b = filters[11];
        assertEquals(List.of("minecraft:diamond"), b.blacklist(), "B 只应收下 A 注册的钻石: " + b);
        assertEquals(List.of(9), b.blacklistSlots());
        assertTrue(b.whitelist().isEmpty());
    }

    @Test
    @DisplayName("4 环 A→B→D→C→A：注册条目到达其余三个漏斗就停，不绕回注册方、不累积")
    void fourRing_stopsBeforeRegistrant() {
        FakeContainerContext ctx = container();
        ctx.set(9, new ItemStack(Items.DIAMOND));       // A 的 source 货物
        ctx.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT));   // A: 9 → 11(B)
        ctx.set(11, hopper(Pos2D.LEFT, Pos2D.DOWN));    // B: 10(A) → 20(D)
        ctx.set(20, hopper(Pos2D.UP, Pos2D.LEFT));      // D: 11(B) → 19(C)
        ctx.set(19, hopper(Pos2D.RIGHT, Pos2D.UP));     // C: 20(D) → 10(A)

        FilterData[] filters = build(ctx);

        assertTrue(filters[10].equals(FilterData.EMPTY),
            "注册方 A 不持有自己发出的黑名单: " + filters[10]);
        for (int slot : new int[] {11, 19, 20}) {
            FilterData f = filters[slot];
            assertEquals(List.of("minecraft:diamond"), f.blacklist(), "槽 " + slot + " 应恰好一条黑名单");
            assertEquals(List.of(9), f.blacklistSlots());
            assertTrue(f.whitelist().isEmpty());
        }
    }

    @Test
    @DisplayName("条目级别取注册漏斗的堆叠数，沿途转发不改变（中继堆叠数无关）")
    void entryLevel_followsRegistrantStackCount() {
        // 注册方 H1 堆叠 2 → NBT 级；中继 H2 堆叠 1、H3 堆叠 1 不降级
        FakeContainerContext nbt = container();
        nbt.set(9, new ItemStack(Items.DIAMOND_SWORD));
        nbt.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT, 2));  // H1: NBT 级
        nbt.set(11, hopper(Pos2D.LEFT, Pos2D.RIGHT, 1));  // H2: 中继
        nbt.set(12, hopper(Pos2D.LEFT, Pos2D.RIGHT, 1));  // H3: 中继
        nbt.set(13, new ItemStack(Items.IRON_INGOT));

        FilterData[] nbtFilters = build(nbt);
        FilterData h3 = nbtFilters[12];
        assertTrue(h3.blacklist().isEmpty(), "NBT 级不应落进 ID 名单: " + h3);
        assertEquals(1, h3.blComposites().size(), "H3 应收到 1 条 NBT 级黑名单: " + h3);
        assertTrue(h3.blComposites().get(0).startsWith("minecraft:diamond_sword@"));
        assertTrue(h3.whitelist().isEmpty(), "H3 是白名单注册方，不持有自己发出的条目: " + h3);

        FilterData h1 = nbtFilters[10];
        assertTrue(h1.whitelist().contains("minecraft:iron_ingot"), "H1 应收到 H3 注册的白名单: " + h1);
        assertTrue(h1.blacklist().isEmpty() && h1.blComposites().isEmpty(),
            "H1 是黑名单注册方，不持有自己发出的条目: " + h1);

        // 反向：注册方 H1 堆叠 1 → ID 级；中继 H2 堆叠 2 不把条目升级成 NBT
        FakeContainerContext id = container();
        id.set(9, new ItemStack(Items.DIAMOND));
        id.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT, 1));
        id.set(11, hopper(Pos2D.LEFT, Pos2D.RIGHT, 2));
        id.set(12, hopper(Pos2D.LEFT, Pos2D.RIGHT, 1));

        FilterData[] idFilters = build(id);
        FilterData h3Id = idFilters[12];
        assertTrue(h3Id.blComposites().isEmpty(), "ID 级不应因中继堆叠 2 升级成 NBT: " + h3Id);
        assertEquals(List.of("minecraft:diamond"), h3Id.blacklist());
    }

    @Test
    @DisplayName("分叉：中继漏斗收到条目后沿自己两端继续传给两个分支漏斗")
    void relayForwardsToBothBranches() {
        FakeContainerContext ctx = container();
        ctx.set(10, new ItemStack(Items.DIAMOND));      // O 的 source 货物
        ctx.set(11, hopper(Pos2D.LEFT, Pos2D.RIGHT));   // O: 10 → 12(R)
        ctx.set(12, hopper(Pos2D.UP, Pos2D.DOWN));      // R: 3(H_up) / 21(H_down)，无自身货物
        ctx.set(3, hopper(Pos2D.LEFT, Pos2D.RIGHT));    // H_up 两端为空槽，不自注册
        ctx.set(21, hopper(Pos2D.LEFT, Pos2D.RIGHT));   // H_down 两端为空槽，不自注册

        FilterData[] filters = build(ctx);

        assertTrue(filters[11].equals(FilterData.EMPTY), "注册方 O 不持有自己发出的条目: " + filters[11]);
        assertEquals(List.of("minecraft:diamond"), filters[12].blacklist(), "中继 R 应收到黑名单: " + filters[12]);
        for (int slot : new int[] {3, 21}) {
            FilterData f = filters[slot];
            assertEquals(List.of("minecraft:diamond"), f.blacklist(), "分叉槽 " + slot + " 应收到中继转发的黑名单");
            assertEquals(List.of(10), f.blacklistSlots());
            assertTrue(f.whitelist().isEmpty());
        }
    }

    @Test
    @DisplayName("单跳基础语义仍成立，且注册方自己不持有条目")
    void singleHop_registrantDoesNotHoldOwnEntry() {
        FakeContainerContext ctx = container();
        ctx.set(9, new ItemStack(Items.DIAMOND));
        ctx.set(10, hopper(Pos2D.LEFT, Pos2D.RIGHT, 1));
        ctx.set(11, hopper(Pos2D.LEFT, Pos2D.RIGHT, 1));

        FilterData[] filters = build(ctx);

        assertTrue(filters[10].equals(FilterData.EMPTY), "注册方 H1 自身无名单: " + filters[10]);
        assertEquals(List.of("minecraft:diamond"), filters[11].blacklist());
        assertFalse(filters[11].blacklist().isEmpty());
    }
}