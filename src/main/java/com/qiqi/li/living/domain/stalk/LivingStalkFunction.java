package com.qiqi.li.living.domain.stalk;

import java.util.List;

import com.qiqi.li.living.api.FluidPresence;
import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.container.TickContext;

import java.util.Set;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;

/**
 * 柱形作物生长领域（活甘蔗 / 活仙人掌）—— 按容器槽位布局结构化自繁，见
 * {@code docs/tech/living-stalk-crop-tech.md}。
 *
 * <p>母体加向下连续同类构成柱身（≤3 格），列底格满足各自土壤/水源谓词后，按世界节拍与概率
 * 在正上方槽生成一份只带活化标记的干净母株。</p>
 */
public class LivingStalkFunction implements LivingItemFunction {

    /** 生长节拍（活耕地 {@code GROWTH_INTERVAL_TICKS} 同口径，世界轴现算不落组件）。 */
    private static final long GROWTH_INTERVAL_TICKS = 200L;

    /** 结构化布局无湿润度，生长概率系数固定 3.0（每拍 1/9）。 */
    private static final float GROWTH_FACTOR = 3.0F;

    /** 柱身最大槽数（含母体自身）：柱高达到 3 即停，对齐原版甘蔗计数从 1 起、{@code i < 3}。 */
    private static final int MAX_STALK_RUN = 3;

    /** 原版泥土类方块白名单兜底；标签叠加覆盖第三方方块（单测环境不加载原版标签成员）。 */
    private static final Set<Block> DIRT_BASES = Set.of(
        Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT,
        Blocks.PODZOL, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.MUD,
        Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM);
    /** 原版沙方块白名单兜底；标签叠加覆盖第三方沙。 */
    private static final Set<Block> SAND_BASES = Set.of(Blocks.SAND, Blocks.RED_SAND);

    private static final int[] DIRS = {
        ContainerContext.E_UP, ContainerContext.E_DOWN, ContainerContext.E_LEFT, ContainerContext.E_RIGHT
    };

    @Override
    public boolean canApply(ItemStack stack) {
        if (!LivingItemManager.isLivingItem(stack)) return false;
        return isStalkItem(stack) || isBaseBlock(stack);
    }

    /** 柱身作物：甘蔗 / 仙人掌。 */
    private static boolean isStalkItem(ItemStack stack) {
        return stack.is(Items.SUGAR_CANE) || stack.is(Items.CACTUS);
    }

    /** 结构基底：活化的泥土 / 沙类立方块（白名单 ∪ 原版标签）。 */
    static boolean isBaseBlock(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) return false;
        Block block = blockItem.getBlock();
        BlockState state = block.defaultBlockState();
        return DIRT_BASES.contains(block) || state.is(BlockTags.DIRT)
            || SAND_BASES.contains(block) || state.is(BlockTags.SAND);
    }

    @Override
    public String getFunctionId() {
        return "living_stalk";
    }

    @Override
    public void tick(List<SlotEntry> entries, ContainerContext ctx, TickContext tick, Level level) {
        if (!(level instanceof ServerLevel serverLevel)) return;
        FluidPresence fluid = tick.getFluidPresence();
        int size = ctx.getSize();
        int width = ctx.getWidth();
        long now = level.getGameTime();

        for (SlotEntry entry : entries) {
            ItemStack stack = entry.stack();
            if (isStalkItem(stack)) {
                grow(entry, ctx, fluid, size, width, now, serverLevel);
            } else {
                refreshBase(ctx, entry);
            }
        }
    }

    /** 基底格标志：上邻为结构态柱身则标记为结构基底，否则清除。 */
    private static void refreshBase(ContainerContext ctx, SlotEntry entry) {
        int above = StorageSlots.upper(ctx, entry.slotIndex());
        ItemStack aboveStack = above >= 0 ? ctx.getItem(above) : ItemStack.EMPTY;
        StalkComponents.setBase(entry.stack(), isStalkItem(aboveStack) && StalkComponents.isStructured(aboveStack));
    }

    @Override
    public Set<DataComponentType<?>> getOwnedComponentTypes() {
        return Set.of(StalkComponents.LIVING_STALK_STRUCTURED.value(),
            StalkComponents.LIVING_STALK_BASE.value());
    }

    private void grow(SlotEntry entry, ContainerContext ctx, FluidPresence fluid,
                      int size, int width, long now, ServerLevel level) {
        ItemStack stack = entry.stack();
        int slot = entry.slotIndex();

        // 结构态与生成动作解耦：每 tick 把布局结论写进组件，供图标 / 基底预览读取。
        StalkLayout layout = evaluateLayout(ctx, stack, slot, fluid, size, width);
        StalkComponents.setStructured(stack, layout.structured());
        if (!layout.canGrow()) return;

        // 节拍门：非拍沿零写入零同步。
        if (now % GROWTH_INTERVAL_TICKS != 0) return;
        // 概率：f=3.0 ⇒ nextInt(9) == 0。
        if (level.getRandom().nextInt((int) (25.0F / GROWTH_FACTOR) + 1) != 0) return;

        int upper = StorageSlots.upper(ctx, slot);
        if (upper < 0) return;
        if (!ctx.getItem(upper).isEmpty()) return;

        ItemStack prototype = cleanPrototype(stack);
        if (ctx.insertableSpace(upper, prototype) < prototype.getCount()) return;
        ctx.produce(upper, prototype, prototype.getCount());
    }

    /** 布局判定结果：结构态（图标 / 基底读）与能否继续向上长（节拍生成门）。 */
    private record StalkLayout(boolean structured, boolean canGrow) {}

    /**
     * 布局判定：柱高（母体 + 向下连续同类）≤ 3 且列底格满足各自土壤 / 水源谓词即结构态；
     * 其中柱高 < 3 的才可继续向上长。满柱顶端仍算结构态，只是不再生长。
     */
    private StalkLayout evaluateLayout(ContainerContext ctx, ItemStack stack, int slot,
                                       FluidPresence fluid, int size, int width) {
        int columnHeight = 1;
        int cursor = slot;
        while (columnHeight <= MAX_STALK_RUN) {
            int below = ContainerContext.resolveNeighbor(cursor, ContainerContext.E_DOWN, size, width);
            if (below < 0) break;
            if (!ItemStack.isSameItem(ctx.getItem(below), stack)) break;
            columnHeight++;
            cursor = below;
        }
        if (columnHeight > MAX_STALK_RUN) return new StalkLayout(false, false);

        int baseSlot = ContainerContext.resolveNeighbor(cursor, ContainerContext.E_DOWN, size, width);
        boolean structured = baseSlot >= 0
            && qualifiesBase(ctx.getItem(baseSlot), stack, fluid, baseSlot, size, width);
        return new StalkLayout(structured, structured && columnHeight < MAX_STALK_RUN);
    }

    /**
     * 列底格谓词：条件格须活化，且基底堆叠数 ≥ 母体柱身数量。仙人掌仅需活沙
     * （{@code #sand}）；甘蔗需活土/活沙（{@code #dirt}/{@code #sand}）且四邻存在可润湿流体。
     */
    private boolean qualifiesBase(ItemStack base, ItemStack stack, FluidPresence fluid,
                                  int baseSlot, int size, int width) {
        if (!LivingItemManager.isLivingItem(base)) return false;
        if (!(base.getItem() instanceof BlockItem blockItem)) return false;
        // 基底份数须托得住母体柱身：堆叠数不足则结构不成立。
        if (base.getCount() < stack.getCount()) return false;
        Block block = blockItem.getBlock();
        BlockState state = block.defaultBlockState();

        if (stack.is(Items.CACTUS)) {
            return SAND_BASES.contains(block) || state.is(BlockTags.SAND);
        }
        boolean dirt = DIRT_BASES.contains(block) || state.is(BlockTags.DIRT);
        boolean sand = SAND_BASES.contains(block) || state.is(BlockTags.SAND);
        if (!(dirt || sand)) return false;

        for (int dir : DIRS) {
            int neighbor = ContainerContext.resolveNeighbor(baseSlot, dir, size, width);
            if (neighbor >= 0 && fluid != null && fluid.canHydrateAt(neighbor)) {
                return true;
            }
        }
        return false;
    }

    /** 干净母株：清掉全部功能组件与活化标记，只重新打 IS_LIVING；堆叠数沿用母体。 */
    private static ItemStack cleanPrototype(ItemStack stack) {
        ItemStack prototype = stack.copy();
        LivingItemManager.clearLivingData(prototype);
        LivingItemManager.setLiving(prototype, true);
        return prototype;
    }
}
