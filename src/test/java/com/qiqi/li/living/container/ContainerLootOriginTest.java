package com.qiqi.li.living.container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 掉落掷骰原点 {@link ContainerContext#lootOrigin()} 的守卫（2026-12-20，性能排查 §1.1）。
 *
 * <p>活耕地 / 活树苗借 {@code Block.getDrops} 摇产出，战利品 {@code ORIGIN} 必须是<b>已加载区块内</b>
 * 的坐标——曾统一传 {@code BlockPos.ZERO}，导致每次掷骰同步加载世界原点区块（主线程阻塞）。
 * 本测试钉住各容器形态的取点口径与「无从确定返回 null、绝不回落 ZERO」。</p>
 */
class ContainerLootOriginTest {

    private static final ItemStackHandler HANDLER = new ItemStackHandler(9);
    private static final BlockPos POS = new BlockPos(32, 70, -1114);

    @Test
    @DisplayName("方块容器 ⇒ lootOrigin = 方块坐标")
    void blockContext_lootOriginIsBlockPos() {
        SimpleContainerContext ctx = new SimpleContainerContext(
            HANDLER, null, List.of(POS), List.of(), mock(Level.class), null);

        assertEquals(POS, ctx.lootOrigin());
    }

    @Test
    @DisplayName("玩家容器 ⇒ lootOrigin = 玩家所在方块")
    void playerContext_lootOriginIsPlayerBlockPos() {
        Player player = mock(Player.class);
        when(player.blockPosition()).thenReturn(POS);
        Inventory inv = new Inventory(player);
        SimpleContainerContext ctx = new SimpleContainerContext(
            HANDLER, inv, List.of(), List.of(), mock(Level.class), null);

        assertEquals(POS, ctx.lootOrigin());
    }

    @Test
    @DisplayName("实体容器（船/矿车）⇒ lootOrigin = 实体所在方块")
    void entityContainer_lootOriginIsEntityBlockPos() {
        Entity entity = mock(Entity.class);
        when(entity.blockPosition()).thenReturn(POS);
        when(entity.getUUID()).thenReturn(UUID.randomUUID());
        when(entity.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ENTITY))
            .thenReturn(new ItemStackHandler(27));
        EntityContainerContext ctx = new EntityContainerContext(entity, mock(ServerLevel.class));

        assertEquals(POS, ctx.lootOrigin());
    }

    @Test
    @DisplayName("掉落物 ⇒ lootOrigin = 掉落物所在方块")
    void itemEntity_lootOriginIsEntityBlockPos() {
        ItemEntity entity = mock(ItemEntity.class);
        when(entity.getUUID()).thenReturn(UUID.randomUUID());
        when(entity.blockPosition()).thenReturn(POS);
        ItemEntityContainerContext ctx = new ItemEntityContainerContext(entity, mock(ServerLevel.class));

        assertEquals(POS, ctx.lootOrigin());
    }

    @Test
    @DisplayName("末影箱：锚点 = AtPlayer(主人)，lootOrigin 也取主人所在方块")
    void enderChest_anchorAndLootOriginFromOwner() {
        Player player = mock(Player.class);
        when(player.getStringUUID()).thenReturn(UUID.randomUUID().toString());
        when(player.blockPosition()).thenReturn(POS);
        EnderChestContainerContext ctx = new EnderChestContainerContext(HANDLER, player, mock(Level.class));

        assertEquals(new ContainerAnchor.AtPlayer(player), ctx.getAnchor(),
            "末影箱里的所有活物品取玩家所在位置（2026-12-20 改口径）");
        assertEquals(POS, ctx.lootOrigin());
    }

    @Test
    @DisplayName("物品形态：未显式给原点 ⇒ 由宿主锚点推出")
    void itemForm_derivesFromHostAnchor() {
        ItemFormContainerContext ctx = new ItemFormContainerContext(
            HANDLER, UUID.randomUUID(), mock(Level.class), 9, new ContainerAnchor.AtBlock(POS));

        assertEquals(POS, ctx.lootOrigin());
    }

    @Test
    @DisplayName("物品形态：显式 lootOrigin 与 hostAnchor 分开（宿主锚点 null 也能有原点）")
    void itemForm_explicitLootOriginIndependentOfHostAnchor() {
        BlockPos hostPos = new BlockPos(1, 64, 1);
        ItemFormContainerContext headlessHost = new ItemFormContainerContext(
            HANDLER, UUID.randomUUID(), mock(Level.class), 9, null, 3, POS);

        assertNull(headlessHost.getHostAnchor());
        assertNull(headlessHost.getAnchor());
        assertEquals(POS, headlessHost.lootOrigin(),
            "宿主锚点 null 但显式原点仍生效（原点不与宿主锚点绑定）");

        ItemFormContainerContext explicitWins = new ItemFormContainerContext(
            HANDLER, UUID.randomUUID(), mock(Level.class), 9,
            new ContainerAnchor.AtBlock(hostPos), 0, POS);
        assertEquals(POS, explicitWins.lootOrigin(), "显式原点优先于宿主锚点");
    }

    @Test
    @DisplayName("无从确定位置 ⇒ null（不得回落 BlockPos.ZERO）")
    void noAnchorAnywhere_returnsNull() {
        ContainerContext noWorld = new com.qiqi.li.testutil.FakeContainerContext(9, 3);
        assertNull(noWorld.lootOrigin(), "无锚点无主人 ⇒ null，调用方跳过掷骰");

        ItemFormContainerContext guiItemForm = new ItemFormContainerContext(
            HANDLER, UUID.randomUUID(), mock(Level.class), 9, null);
        assertNull(guiItemForm.lootOrigin());
    }
}