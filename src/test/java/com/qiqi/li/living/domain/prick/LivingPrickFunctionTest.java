package com.qiqi.li.living.domain.prick;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.qiqi.li.living.api.LivingItemFunction.SlotEntry;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.TickContext;
import com.qiqi.li.testutil.FakeContainerContext;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * 仙人掌尖刺领域测试 —— 四邻非活物品整槽清空；活物品与空槽跳过（设计稿 §0.7 规则 1~3）。
 */
class LivingPrickFunctionTest {

    private final LivingPrickFunction fn = new LivingPrickFunction();
    private final Level level = Mockito.mock(Level.class);

    private static FakeContainerContext box() {
        return new FakeContainerContext(27, 9);
    }

    private static ItemStack living(Item item) {
        ItemStack stack = new ItemStack(item);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    @Test
    @DisplayName("四邻非活物品整槽清空；活物品与空槽跳过")
    void clearsNonLivingNeighborsOnly() {
        FakeContainerContext ctx = box();
        // 仙人掌在 13：左 12、右 14、上 4、下 22。
        ctx.set(12, new ItemStack(Items.COBBLESTONE, 3));
        ctx.set(14, new ItemStack(Items.DIRT, 5));
        ctx.set(4, living(Items.CACTUS));
        // 22 留空槽。

        fn.tick(List.of(new SlotEntry(13, living(Items.CACTUS))), ctx, new TickContext(ctx), level);

        assertTrue(ctx.getItem(12).isEmpty(), "左侧非活物品应清空");
        assertTrue(ctx.getItem(14).isEmpty(), "右侧非活物品应清空");
        assertFalse(ctx.getItem(4).isEmpty(), "活物品邻格保留");
        assertTrue(ctx.getItem(22).isEmpty(), "空槽跳过");
        assertEquals(1, ctx.getItem(4).getCount());
    }
}
