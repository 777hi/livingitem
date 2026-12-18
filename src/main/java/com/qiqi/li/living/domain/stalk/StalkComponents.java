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
 * <p>只放总线；访问器 {@link #isStructured} / {@link #setStructured} 与使用它的
 * {@code <clinit>} 同属一类，避免循环静态初始化。</p>
 */
public final class StalkComponents {

    public static final DeferredRegister<DataComponentType<?>> REG =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, LivingMod.ID);

    /**
     * 结构态标志（派生数据，仅网络同步）：本格柱身是否属于成立的结构
     * （柱高含自身 ≤ 3 且列底基底合格），渲染预览数据源。
     * ⚠️ 满柱顶端仍为结构态（图标照常换结构皮肤），只是不再继续生长 —— 生长另判柱高 < 3。
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIVING_STALK_STRUCTURED =
        REG.register("living_stalk_structured", () ->
            DataComponentType.<Boolean>builder()
                .networkSynchronized(ByteBufCodecs.BOOL)
                .build());

    /** 结构基底标志（派生数据，仅网络同步）：本格上方是否为结构态的柱身作物，基底格预览数据源。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> LIVING_STALK_BASE =
        REG.register("living_stalk_base", () ->
            DataComponentType.<Boolean>builder()
                .networkSynchronized(ByteBufCodecs.BOOL)
                .build());

    private StalkComponents() {}

    /** 是否为成立结构的结构态柱身；未打标志 = 不是。 */
    public static boolean isStructured(ItemStack stack) {
        return LivingItemManager.getData(stack, LIVING_STALK_STRUCTURED.value(), Boolean.FALSE);
    }

    /** 设置结构态标志；等于默认值时自动移除组件。 */
    public static void setStructured(ItemStack stack, boolean structured) {
        LivingItemManager.setData(stack, LIVING_STALK_STRUCTURED.value(), structured, Boolean.FALSE);
    }

    /** 是否为结构态柱身的结构基底；未打标志 = 不是。 */
    public static boolean isBase(ItemStack stack) {
        return LivingItemManager.getData(stack, LIVING_STALK_BASE.value(), Boolean.FALSE);
    }

    /** 设置结构基底标志；等于默认值时自动移除组件。 */
    public static void setBase(ItemStack stack, boolean base) {
        LivingItemManager.setData(stack, LIVING_STALK_BASE.value(), base, Boolean.FALSE);
    }
}
