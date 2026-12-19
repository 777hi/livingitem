package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 末影箱锚点口径（2026-12-20 用户改口径：**末影箱里的所有活物品取玩家所在位置**，
 * 取代 2026-10-27「存放处、无锚点」的 D-container-18）。
 *
 * <p><b>被守的行为</b>：{@link EnderChestContainerContext#getAnchor()} 返回
 * {@code AtPlayer(主人)} —— 活工具开机 / 微调、活 TNT 引爆、活信标开光、掉落掷骰
 * 全部走主人位置；活末影箱本体路由仍走 {@code getOwnerPlayer()}。</p>
 */
class EnderChestContextTest {

    @Test
    @DisplayName("末影箱 ctx ⇒ 锚点 = AtPlayer(主人)（内容取玩家所在位置）")
    void anchorIsAtPlayer_ownerPosition() {
        Player player = mock(Player.class);
        EnderChestContainerContext ctx = new EnderChestContainerContext(
            new ItemStackHandler(27), player, mock(Level.class));

        assertEquals(new ContainerAnchor.AtPlayer(player), ctx.getAnchor(),
            "末影箱里的所有活物品取玩家所在位置（2026-12-20 改口径）");
        assertNull(ctx.getHostAnchor(), "非物品形态 ⇒ 宿主锚点恒 null（不借宿主开机）");
        assertEquals(-1, ctx.getHostSlot(), "非物品形态 ⇒ 无宿主槽位");
    }
}
