package com.qiqi.li.living.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import net.minecraft.world.item.ItemStack;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.container.ContainerLayout;
import com.qiqi.li.living.container.SimpleContainerContext;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.domain.piston.PistonChainResolver;
import com.qiqi.li.living.domain.piston.PistonPlan;
import com.qiqi.li.living.domain.portal.PortalStructure;
import com.qiqi.li.living.domain.water.ContainerFluidData;
import com.qiqi.li.living.model.Pos2D;

/**
 * P4：布局未知（未登记容器 / 实体）时，几何玩法暂停且保留状态，不猜列数。
 */
class UnknownLayoutBehaviorTest {

    private static SimpleContainerContext unknown(int size) {
        return new SimpleContainerContext(new net.neoforged.neoforge.items.ItemStackHandler(size));
    }

    @Test
    @DisplayName("未知布局：列宽 0、无网格、来源 UNKNOWN")
    void unknownLayout_exposesNoGeometry() {
        SimpleContainerContext ctx = unknown(27);
        assertEquals(ContainerLayout.UNKNOWN, ctx.getLayout());
        assertEquals(0, ctx.getWidth());
        assertNull(ctx.gridOrNull());
        assertEquals(27, ctx.getSize(), "身份与槽数仍可用，非几何玩法不受影响");
    }

    @Test
    @DisplayName("流体：未知布局本拍不计算（流动表为空），已存派生源原样保留")
    void fluid_pausedButKeepsSources() {
        SimpleContainerContext ctx = unknown(9);
        ContainerFluidData data = ContainerFluidData.getOrCreate(ctx);
        data.registerGeneratedSource(4, net.minecraft.world.level.material.Fluids.WATER.getFluidType());

        data.tick(ctx);

        assertTrue(data.getFlows().isEmpty(), "布局未知时不做几何传播");
        assertEquals(net.minecraft.world.level.material.Fluids.WATER.getFluidType(),
            data.sourceAt(4), "派生源（持久化数据）不得被未知态清掉");
    }

    @Test
    @DisplayName("活塞：未知布局无法定位邻格 ⇒ 计划被挡（不移动物品）")
    void piston_blockedWhenLayoutUnknown() {
        PistonPlan plan = PistonChainResolver.resolve(unknown(27), 0, Pos2D.RIGHT, 1);
        PistonPlan.Blocked blocked = assertInstanceOf(PistonPlan.Blocked.class, plan);
        assertEquals(PistonPlan.Reason.INVALID_ADDRESS, blocked.reason());
    }

    @Test
    @DisplayName("传送门：未知布局无法判定围闭 ⇒ 找区域返回空、校验失败")
    void portal_cannotResolveStructure() {
        SimpleContainerContext ctx = unknown(27);
        assertTrue(PortalStructure.findEnclosed(ctx, 0).isEmpty());
        assertFalse(PortalStructure.validate(ctx, Set.of(0), slot -> false));
        assertFalse(PortalStructure.validate(ctx,
            new com.qiqi.li.living.domain.portal.ContainerPortalData.PortalRegion(9, Set.of(0)),
            slot -> false));
    }

    @Test
    @DisplayName("储物上邻查询：未知布局抛异常（不静默当越界，框架已保证几何功能不运行）")
    void storageUpper_noGeometryFailsLoudly() {
        assertThrows(IllegalArgumentException.class, () -> StorageSlots.upper(unknown(27), 0));
    }

    @Test
    @DisplayName("几何依赖声明：依赖网格的功能默认 true，非几何功能显式豁免")
    void requiresLayoutDeclaration() {
        assertTrue(new com.qiqi.li.living.domain.hopper.LivingHopperFunction().requiresLayout());
        assertTrue(new com.qiqi.li.living.domain.water.LivingFluidFunction().requiresLayout());
        assertTrue(new com.qiqi.li.living.domain.portal.LivingPortalFunction().requiresLayout());
        assertTrue(new com.qiqi.li.living.domain.redstone.LivingRedstoneFunction().requiresLayout());
        assertFalse(new com.qiqi.li.living.domain.tnt.LivingTntFunction().requiresLayout());
        assertFalse(new com.qiqi.li.living.domain.tools.LivingToolFunction().requiresLayout());
        assertFalse(new com.qiqi.li.living.domain.backpack.LivingBackpackFunction().requiresLayout());
        // 铜网络：非几何的对外储能能力报名仍需运行，几何计算在 tickContainerData 内单独跳过
        assertFalse(new com.qiqi.li.living.domain.power.LivingWaxedCopperFunction().requiresLayout());
    }
}
