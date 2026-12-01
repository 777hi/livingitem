package com.qiqi.li.living.domain.sapling;

import com.qiqi.li.living.api.LivingItemFunction;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.interaction.InteractionAction;
import com.qiqi.li.living.interaction.InteractionHandler;
import com.qiqi.li.living.interaction.InteractionPredicates;
import com.qiqi.li.living.interaction.InteractionRegistry;
import com.qiqi.li.living.transfer.SlotInteractions;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class SaplingRegistration {
    public static final String PLANT_ACTION = "plant_sapling";
    public static final String FERTILIZE_ACTION = "sapling_bonemeal";

    private SaplingRegistration() {}

    public static void register() {
        LivingItemManager.registerFunction(new LivingSaplingFunction());
        SlotInteractions.register(new SaplingFertilizeInteraction());
        InteractionPredicates.register("can_plant_sapling", SaplingRegistration::canPlant);
        InteractionPredicates.register("can_fertilize_sapling", SaplingRegistration::canFertilize);
        InteractionRegistry.registerHandler(PLANT_ACTION, storageAction(SaplingRegistration::plant));
        InteractionRegistry.registerHandler(FERTILIZE_ACTION, storageAction(SaplingRegistration::fertilize));
    }

    public static boolean isStorageAction(String actionId) {
        return PLANT_ACTION.equals(actionId) || FERTILIZE_ACTION.equals(actionId);
    }

    private static InteractionAction storageAction(InteractionHandler handler) {
        return new InteractionAction(InteractionAction.Kind.ITEM_STATE, handler, (player, slot, carried) -> {
            var target = StorageSlots.resolve(player, slot);
            return target == null ? null : new InteractionAction.Scope(target.context(), Set.of(target.slot()));
        });
    }

    private static boolean canPlant(ItemStack seed, ItemStack base) {
        return !seed.isEmpty() && seed.getCount() >= base.getCount() && LivingItemManager.isLivingItem(seed)
            && LivingItemManager.isLivingItem(base) && LivingSaplingFunction.isBase(base.getItem())
            && SaplingProfiles.isSeed(seed.getItem()) && !com.qiqi.li.living.api.LivingItemFunction.hasPlantedCrop(base)
            && SaplingProfiles.canPlant(seed.getItem(), LivingSaplingFunction.baseState(base))
            && SaplingProfiles.mode(seed.getItem(), base.getCount()).isPresent();
    }

    private static boolean canFertilize(ItemStack powder, ItemStack base) {
        if (!powder.is(Items.BONE_MEAL) || !LivingItemManager.isLivingItem(powder)) return false;
        SaplingPlant data = LivingSaplingFunction.plant(base);
        return LivingItemManager.isLivingItem(base) && data != null && data.growing();
    }

    private static void plant(ServerPlayer player, Slot slot) {
        var target = StorageSlots.resolve(player, slot);
        if (target == null) return;
        ItemStack seed = player.containerMenu.getCarried().copy();
        ItemStack before = target.context().getItem(target.slot()).copy();
        if (!canPlant(seed, before) || !SaplingSamples.hasRoom(player.server)) return;
        boolean mega = SaplingProfiles.mode(seed.getItem(), before.getCount()).orElseThrow();
        var soil = LivingSaplingFunction.baseState(before);
        SaplingSamples.Key key = new SaplingSamples.Key(seed.getItem(), soil.getBlock(), mega);
        // 试种闸门：「认得出」不等于「种得出来」—— 扣种之前先确认虚拟采样真的产得出东西。
        SaplingSamples.Trial trial = SaplingSamples.trial(player.server, key, soil);
        if (!trial.supported()) {
            // 只在「本次刚试出来」时提示，之后同一颗种子静默拒绝，避免每次点击刷屏。
            if (trial.fresh()) {
                player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("livingitem.sapling.unsupported"), true);
            }
            return;
        }
        boolean paid = !player.isCreative();
        SaplingPlant data = SaplingPlant.planted(seed, paid, mega);
        if (payAndCommit(player, target, before, seed, paid ? before.getCount() : 0, data)) {
            if (trial.totals() != null) {
                // 试种已经采过一份，直接记账，不再入队 —— 否则同一次种植要采两遍。
                SaplingSamples.record(player.server, key, trial.totals());
            } else {
                SaplingSamples.enqueue(player.server, key, soil);
            }
        }
    }

    private static void fertilize(ServerPlayer player, Slot slot) {
        var target = StorageSlots.resolve(player, slot);
        if (target == null) return;
        ItemStack powder = player.containerMenu.getCarried().copy();
        ItemStack before = target.context().getItem(target.slot()).copy();
        if (!canFertilize(powder, before)) return;
        SaplingPlant data = LivingSaplingFunction.plant(before);
        if (data != null) payAndCommit(player, target, before, powder, player.isCreative() ? 0 : 1, data.advance());
    }

    private static boolean payAndCommit(ServerPlayer player, StorageSlots.Target target, ItemStack before,
                                        ItemStack payment, int amount, SaplingPlant data) {
        var menu = player.containerMenu;
        if (!ItemStack.matches(payment, menu.getCarried())) return false;
        if (amount > 0) menu.setCarried(payment.copyWithCount(payment.getCount() - amount));
        if (LivingSaplingFunction.commit(target.context(), target.slot(), before, data)) return true;
        if (amount > 0 && ItemStack.matches(before, target.context().getItem(target.slot()))) menu.setCarried(payment);
        return false;
    }
}
