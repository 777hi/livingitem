package com.qiqi.li.living.domain.sapling;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.transfer.SlotInteraction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 物流普通骨粉推进已种植的活树苗；与活耕地施肥同一协议，就地改目标栈组件。 */
public final class SaplingFertilizeInteraction implements SlotInteraction {

    @Override
    public boolean matches(ItemStack cargo, ItemStack target) {
        return cargo.is(Items.BONE_MEAL) && !LivingItemManager.isLivingItem(cargo)
            && LivingSaplingFunction.canFertilize(target);
    }

    @Override
    public boolean interact(ItemStack cargo, ItemStack target, ServerLevel level, BlockPos origin) {
        // origin 不参与：催熟只推阶段，不掷战利品表
        if (!matches(cargo, target)) return false;
        SaplingPlant data = LivingSaplingFunction.plant(target);
        if (data == null) return false;
        LivingSaplingFunction.setPlant(target, data.advance());
        return true;
    }
}
