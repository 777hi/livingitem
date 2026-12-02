package com.qiqi.li.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.sapling.SaplingRejection;

/**
 * 活树苗「种不出来」提示的门槛。
 *
 * <p>这条反馈取代了原来的动作栏消息 —— 动作栏属于 HUD，**开着容器界面时整块被挡住**，
 * 玩家看不到；现在由服务端下发拒绝结论，客户端悬停时在鼠标处画一行红字。</p>
 */
class SaplingHintTest {

    @AfterEach
    void clearHint() {
        SaplingHint.clear();
    }

    private static ItemStack livingBase() {
        ItemStack stack = new ItemStack(Items.DIRT, 2);
        LivingItemManager.setLiving(stack, true);
        return stack;
    }

    @Test
    @DisplayName("黑名单里的种子悬停活基底 → 一行提示")
    void unsupportedSeedOverBase_showsHint() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.SAMPLE_EMPTY);
        List<Component> lines = SaplingHint.tryBuildLines(
            new ItemStack(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines);
        assertEquals(1, lines.size());
        assertEquals(SaplingRejection.SAMPLE_EMPTY.translationKey(),
            assertInstanceOf(TranslatableContents.class, lines.get(0).getContents()).getKey());
    }

    @Test
    @DisplayName("不同拒绝理由用各自的文案")
    void rejectionReasonPicksItsOwnText() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.NO_BRANCH);
        List<Component> lines = SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines);
        assertEquals(SaplingRejection.NO_BRANCH.translationKey(),
            assertInstanceOf(TranslatableContents.class, lines.get(0).getContents()).getKey());
    }

    @Test
    @DisplayName("队列忙是临时提示：当下显示，但不写进黑名单")
    void queueBusy_isTransient() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.QUEUE_BUSY);
        List<Component> lines = SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2), livingBase());
        assertNotNull(lines, "忙的当下要给出反馈，不能静默吞点击");
        assertEquals(SaplingRejection.QUEUE_BUSY.translationKey(),
            assertInstanceOf(TranslatableContents.class, lines.get(0).getContents()).getKey());

        // 之后真正被判「种不出来」时，临时状态不能把它盖掉
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.NO_BRANCH);
        lines = SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2), livingBase());
        assertEquals(SaplingRejection.NO_BRANCH.translationKey(),
            assertInstanceOf(TranslatableContents.class, lines.get(0).getContents()).getKey());

        // 离开世界后临时状态一并清空
        SaplingHint.clear();
        assertNull(SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2), livingBase()));
    }

    @Test
    @DisplayName("没被服务端标记过的种子 → 不提示")
    void knownGoodSeed_noHint() {
        assertNull(SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2), livingBase()));
    }

    @Test
    @DisplayName("悬停的不是活基底 / 光标为空 → 不提示")
    void wrongTargetOrEmptyCarried_noHint() {
        SaplingHint.markUnsupported(Items.OAK_SAPLING, SaplingRejection.SAMPLE_EMPTY);
        ItemStack plainDirt = new ItemStack(Items.DIRT, 2);
        assertNull(SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2), plainDirt),
            "目标不是活物品");
        assertNull(SaplingHint.tryBuildLines(ItemStack.EMPTY, livingBase()), "光标为空");
        assertNull(SaplingHint.tryBuildLines(new ItemStack(Items.OAK_SAPLING, 2),
            new ItemStack(Items.STONE, 2)), "非活基底");
    }
}
