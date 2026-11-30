package com.qiqi.li.living.domain.sapling;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.ContainerContext;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.transfer.SlotInteraction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 物流普通骨粉只推进已种植的活树苗；组件更新必须提交到已确认的储物槽。 */
public final class SaplingFertilizeInteraction implements SlotInteraction.Transactional {

    @Override
    public boolean matches(ItemStack cargo, ItemStack target) {
        return cargo.is(Items.BONE_MEAL) && !LivingItemManager.isLivingItem(cargo)
            && LivingSaplingFunction.hasPlant(target);
    }

    @Override
    public ItemStack prepare(ItemStack cargo, ItemStack before, ContainerContext context,
                             int slot, ServerLevel level) {
        return StorageSlots.isStorage(context, slot) ? LivingSaplingFunction.fertilized(before) : ItemStack.EMPTY;
    }
}
