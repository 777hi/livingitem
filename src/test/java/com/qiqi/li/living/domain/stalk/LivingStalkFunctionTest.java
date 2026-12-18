package com.qiqi.li.living.domain.stalk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.api.FluidPresence;
import com.qiqi.li.living.api.LivingItemFunction.SlotEntry;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.testutil.FakeContainerContext;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 柱形作物生长领域测试 —— 列高 / 基底谓词 / 节拍概率 / 干净母株生成（设计稿 §2 规则 1~7）。
 *
 * <p>布局 27 槽 9 宽：母体 13、基底 22、上槽 4；甘蔗水源声明在 21（22 左邻）。</p>
 */
class LivingStalkFunctionTest {

    private final LivingStalkFunction fn = new LivingStalkFunction();

    @BeforeEach
    void registerWaterPresence() {
        FluidPresence water = new FluidPresence() {
            @Override
            public boolean isEmpty() {
                return false;
            }

            @Override
            public boolean hasFluidAt(int slot) {
                return slot == 21;
            }

            @Override
            public boolean canHydrateAt(int slot) {
                return slot == 21;
            }
        };
        TickContext.registerFluidPresenceResolver(t -> water);
    }

    private static ItemStack living(Item item) {
        return living(item, 1);
    }

    private static ItemStack living(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    private static ServerLevel level(long gameTime, int roll) {
        ServerLevel level = mock(ServerLevel.class);
        when(level.getGameTime()).thenReturn(gameTime);
        RandomSource random = mock(RandomSource.class);
        when(level.getRandom()).thenReturn(random);
        when(random.nextInt(9)).thenReturn(roll);
        return level;
    }

    @Test
    @DisplayName("甘蔗：活土基底 + 邻水 + 拍沿概率过 → 上槽生成干净活甘蔗")
    void sugarCane_growsOnDirtWithWater() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.DIRT));

        fn.tick(List.of(new SlotEntry(13, living(Items.SUGAR_CANE))), ctx,
            new TickContext(ctx), level(200L, 0));

        ItemStack out = ctx.getItem(4);
        assertTrue(out.is(Items.SUGAR_CANE), "上槽应生成甘蔗");
        assertTrue(LivingItemManager.isLivingItem(out), "新母株须活化");
        assertEquals(1, out.getCount());
    }

    @Test
    @DisplayName("节拍门：非拍沿（201t）不生成")
    void beatGate_offPhase_skips() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.DIRT));

        fn.tick(List.of(new SlotEntry(13, living(Items.SUGAR_CANE))), ctx,
            new TickContext(ctx), level(201L, 0));

        assertTrue(ctx.getItem(4).isEmpty(), "关门拍不生成");
    }

    @Test
    @DisplayName("概率失败：roll=1 不生成")
    void probabilityMiss_skips() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.DIRT));

        fn.tick(List.of(new SlotEntry(13, living(Items.SUGAR_CANE))), ctx,
            new TickContext(ctx), level(200L, 1));

        assertTrue(ctx.getItem(4).isEmpty(), "概率落空不生成");
    }

    @Test
    @DisplayName("基底非土/沙：石头基底不生成")
    void nonSoilBase_skips() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.COBBLESTONE));

        fn.tick(List.of(new SlotEntry(13, living(Items.SUGAR_CANE))), ctx,
            new TickContext(ctx), level(200L, 0));

        assertTrue(ctx.getItem(4).isEmpty(), "非土/沙基底不生成");
    }

    @Test
    @DisplayName("仙人掌：活沙基底无需水 → 上槽生成干净活仙人掌")
    void cactus_growsOnSandWithoutWater() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.CACTUS));
        ctx.set(22, living(Items.SAND));

        fn.tick(List.of(new SlotEntry(13, living(Items.CACTUS))), ctx,
            new TickContext(ctx), level(200L, 0));

        ItemStack out = ctx.getItem(4);
        assertTrue(out.is(Items.CACTUS), "上槽应生成仙人掌");
        assertTrue(LivingItemManager.isLivingItem(out), "新母株须活化");
        assertEquals(1, out.getCount());
    }

    @Test
    @DisplayName("仙人掌：非沙基底不生成")
    void cactus_nonSandBase_skips() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.CACTUS));
        ctx.set(22, living(Items.DIRT));

        fn.tick(List.of(new SlotEntry(13, living(Items.CACTUS))), ctx,
            new TickContext(ctx), level(200L, 0));

        assertTrue(ctx.getItem(4).isEmpty(), "仙人掌需沙基底");
    }

    @Test
    @DisplayName("基底份数不足：基底堆叠数 < 母体柱身 → 不生长并清标志")
    void baseCountTooLow_skips() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE, 2));
        ctx.set(22, living(Items.DIRT, 1));
        ItemStack stalk = living(Items.SUGAR_CANE, 2);

        fn.tick(List.of(new SlotEntry(13, stalk)), ctx,
            new TickContext(ctx), level(200L, 0));

        assertTrue(ctx.getItem(4).isEmpty(), "基底份数不足不生长");
        assertFalse(StalkComponents.isStructured(stalk), "份数不足应清掉结构态标志");
    }

    @Test
    @DisplayName("基底份数达标：基底堆叠数 ≥ 母体柱身 → 正常生成")
    void baseCountEnough_grows() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE, 2));
        ctx.set(22, living(Items.DIRT, 2));

        fn.tick(List.of(new SlotEntry(13, living(Items.SUGAR_CANE, 2))), ctx,
            new TickContext(ctx), level(200L, 0));

        ItemStack out = ctx.getItem(4);
        assertTrue(out.is(Items.SUGAR_CANE), "基底份数达标应生成甘蔗");
        assertEquals(2, out.getCount(), "新母株堆叠数沿用母体");
    }

    @Test
    @DisplayName("上槽被占：非活物品占据不生成")
    void occupiedUpper_skips() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.DIRT));
        ctx.set(4, new ItemStack(Items.COBBLESTONE, 2));

        fn.tick(List.of(new SlotEntry(13, living(Items.SUGAR_CANE))), ctx,
            new TickContext(ctx), level(200L, 0));

        assertEquals(2, ctx.getItem(4).getCount(), "上槽被占不动");
    }

    @Test
    @DisplayName("结构态标志：满足布局即置 true（非拍沿也写，与生成动作解耦）")
    void structuredFlag_setOnValidLayout() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.DIRT));
        ItemStack stalk = living(Items.SUGAR_CANE);

        fn.tick(List.of(new SlotEntry(13, stalk)), ctx,
            new TickContext(ctx), level(201L, 0));

        assertTrue(StalkComponents.isStructured(stalk), "满足布局应写结构态标志");
    }

    @Test
    @DisplayName("结构态标志：基底不符即置 false（清除组件）")
    void structuredFlag_clearedOnInvalidBase() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.COBBLESTONE));
        ItemStack stalk = living(Items.SUGAR_CANE);

        fn.tick(List.of(new SlotEntry(13, stalk)), ctx,
            new TickContext(ctx), level(201L, 0));

        assertFalse(StalkComponents.isStructured(stalk), "基底不符应清掉结构态标志");
    }

    /** 只在指定槽可润湿的流体视图（高列基底左邻随布局变化，不复用默认的 21）。 */
    private static FluidPresence hydratingOnly(int slot) {
        return new FluidPresence() {
            @Override
            public boolean isEmpty() {
                return false;
            }

            @Override
            public boolean hasFluidAt(int other) {
                return other == slot;
            }

            @Override
            public boolean canHydrateAt(int other) {
                return other == slot;
            }
        };
    }

    @Test
    @DisplayName("3 格链自限：满柱顶端不生成第 4 格，但整柱 3 格均为结构态（图标不降级）")
    void threeStalkRun_cappedAtLimit() {
        // 54 槽 6 行 9 宽，index 增大为下方；第 4 列自下而上：
        // 49(活土基底) / 40(底) / 31(中) / 22(顶) / 13(上槽)；水在基底左邻 48。
        FakeContainerContext ctx = new FakeContainerContext(54, 9);
        ctx.set(49, living(Items.DIRT));
        ItemStack bottom = living(Items.SUGAR_CANE);
        ItemStack middle = living(Items.SUGAR_CANE);
        ItemStack top = living(Items.SUGAR_CANE);
        ctx.set(40, bottom);
        ctx.set(31, middle);
        ctx.set(22, top);

        TickContext.registerFluidPresenceResolver(t -> hydratingOnly(48));

        fn.tick(List.of(new SlotEntry(40, bottom), new SlotEntry(31, middle), new SlotEntry(22, top)),
            ctx, new TickContext(ctx), level(200L, 0));

        assertTrue(ctx.getItem(13).isEmpty(), "柱高达到 3 段不再向上生成");
        assertTrue(StalkComponents.isStructured(bottom), "满柱底部为结构态");
        assertTrue(StalkComponents.isStructured(middle), "满柱中部为结构态");
        assertTrue(StalkComponents.isStructured(top), "满柱顶端仍是结构态（只是不再生长，图标照常换结构皮肤）");
    }

    @Test
    @DisplayName("2 格链仍可长：母体加下方同类为 2 段时上槽正常生成（上限是 3 不是 2）")
    void twoStalkRun_stillGrows() {
        // 同列自下而上：49(活土基底) / 40 / 31(母体顶端) / 22(上槽)；水在 48。
        FakeContainerContext ctx = new FakeContainerContext(54, 9);
        ctx.set(49, living(Items.DIRT));
        ctx.set(40, living(Items.SUGAR_CANE));
        ItemStack stalk = living(Items.SUGAR_CANE);

        TickContext.registerFluidPresenceResolver(t -> hydratingOnly(48));

        fn.tick(List.of(new SlotEntry(31, stalk)), ctx,
            new TickContext(ctx), level(200L, 0));

        ItemStack out = ctx.getItem(22);
        assertTrue(out.is(Items.SUGAR_CANE), "柱高 2 段应继续向上生成第 3 段");
    }

    @Test
    @DisplayName("不可润湿水源：邻格存在流体但 canHydrateAt=false（岩浆）不生长")
    void nonHydratingFluid_skips() {
        FluidPresence magma = new FluidPresence() {
            @Override
            public boolean isEmpty() {
                return false;
            }

            @Override
            public boolean hasFluidAt(int slot) {
                return slot == 21;
            }

            @Override
            public boolean canHydrateAt(int slot) {
                return false;
            }
        };
        TickContext.registerFluidPresenceResolver(t -> magma);

        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.SUGAR_CANE));
        ctx.set(22, living(Items.DIRT));
        ItemStack stalk = living(Items.SUGAR_CANE);

        fn.tick(List.of(new SlotEntry(13, stalk)), ctx,
            new TickContext(ctx), level(200L, 0));

        assertTrue(ctx.getItem(4).isEmpty(), "不可润湿流体不生长");
        assertFalse(StalkComponents.isStructured(stalk), "不可润湿应清掉结构态标志");
    }

    @Test
    @DisplayName("基底标志：上邻为结构态柱身 → 置结构基底")
    void baseFlag_setOnGrowableNeighbor() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ItemStack stalk = living(Items.SUGAR_CANE);
        ItemStack base = living(Items.DIRT);
        ctx.set(13, stalk);
        ctx.set(22, base);

        fn.tick(List.of(new SlotEntry(13, stalk), new SlotEntry(22, base)),
            ctx, new TickContext(ctx), level(201L, 0));

        assertTrue(StalkComponents.isBase(base), "上邻可生长柱身应标为结构基底");
    }

    @Test
    @DisplayName("基底标志：上邻非柱身 → 清除结构基底")
    void baseFlag_clearedWithoutStalkNeighbor() {
        FakeContainerContext ctx = new FakeContainerContext(27, 9);
        ctx.set(13, living(Items.COBBLESTONE));
        ItemStack base = living(Items.DIRT);

        fn.tick(List.of(new SlotEntry(22, base)),
            ctx, new TickContext(ctx), level(201L, 0));

        assertFalse(StalkComponents.isBase(base), "上邻非柱身不标结构基底");
    }

    @Test
    @DisplayName("认领口径：泥土 / 沙类立方块为基底，柱身与石头不是")
    void baseBlock_recognizesSoilOnly() {
        assertTrue(LivingStalkFunction.isBaseBlock(living(Items.DIRT)));
        assertTrue(LivingStalkFunction.isBaseBlock(living(Items.SAND)));
        assertTrue(LivingStalkFunction.isBaseBlock(living(Items.RED_SAND)));
        assertFalse(LivingStalkFunction.isBaseBlock(living(Items.SUGAR_CANE)));
        assertFalse(LivingStalkFunction.isBaseBlock(living(Items.CACTUS)));
        assertFalse(LivingStalkFunction.isBaseBlock(living(Items.COBBLESTONE)));
    }
}
