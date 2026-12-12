package com.qiqi.li.living.domain.stalk;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.api.LivingMod;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 柱形作物生长领域的组件注册总线。
 *
 * <p>只放总线；访问器 {@link #isGrowable} / {@link #setGrowable} 与使用它的
 * {@code <clinit>} 同属一类，避免循环静态初始化。</p>
 */
public final class StalkComponents {

    public static final DeferredRegister<DataComponentType<?>> REG =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, LivingMod.ID);

    /** 可生长标志（派生数据，仅网络同步）：当前布局是否满足生长条件，渲染预览数据源。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIVING_STALK_GROWABLE =
        REG.register("living_stalk_growable", () ->
            DataComponentType.<Boolean>builder()
                .networkSynchronized(ByteBufCodecs.BOOL)
                .build());

    /** 结构基底标志（派生数据，仅网络同步）：本格上方是否为可生长的柱身作物，基底格预览数据源。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIVING_STALK_BASE =
        REG.register("living_stalk_base", () ->
            DataComponentType.<Boolean>builder()
                .networkSynchronized(ByteBufCodecs.BOOL)
                .build());

    private StalkComponents() {}

    /** 是否满足当前生长布局；未打标志 = 不满足。 */
    public static boolean isGrowable(ItemStack stack) {
        return LivingItemManager.getData(stack, LIVING_STALK_GROWABLE.value(), Boolean.FALSE);
    }

    /** 设置可生长标志；等于默认值时自动移除组件。 */
    public static void setGrowable(ItemStack stack, boolean growable) {
        LivingItemManager.setData(stack, LIVING_STALK_GROWABLE.value(), growable, Boolean.FALSE);
    }

    /** 是否为可生长柱身的结构基底；未打标志 = 不是。 */
    public static boolean isBase(ItemStack stack) {
        return LivingItemManager.getData(stack, LIVING_STALK_BASE.value(), Boolean.FALSE);
    }

    /** 设置结构基底标志；等于默认值时自动移除组件。 */
    public static void setBase(ItemStack stack, boolean base) {
        LivingItemManager.setData(stack, LIVING_STALK_BASE.value(), base, Boolean.FALSE);
    }
}
