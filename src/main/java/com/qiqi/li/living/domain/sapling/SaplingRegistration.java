package com.qiqi.li.living.domain.sapling;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.container.StorageSlots;
import com.qiqi.li.living.interaction.InteractionAction;
import com.qiqi.li.living.interaction.InteractionHandler;
import com.qiqi.li.living.interaction.InteractionPredicates;
import com.qiqi.li.living.interaction.InteractionRegistry;
import com.qiqi.li.living.transfer.SlotInteractions;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class SaplingRegistration {
    public static final String PLANT_ACTION = "plant_sapling";
    public static final String FERTILIZE_ACTION = "sapling_bonemeal";

    /** 「这颗种子种不出来」的通知通道，由 L4 接线层注入（领域层不依赖 network 包）。 */
    public interface RejectionNotifier {
        void notify(ServerPlayer player, Item seed, SaplingRejection rejection);
    }

    private static volatile RejectionNotifier unsupportedNotifier = (player, seed, rejection) -> {};

    private SaplingRegistration() {}

    public static void setUnsupportedNotifier(RejectionNotifier notifier) {
        unsupportedNotifier = notifier;
    }

    public static void registerDataMaps(net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent event) {
        event.register(SaplingProfileData.TYPE);
    }

    public static void register() {
        LivingItemManager.registerFunction(new LivingSaplingFunction());
        SlotInteractions.register(new SaplingFertilizeInteraction());
        // 门槛放在门面上：客户端悬停提示用同一份判据，不另写一套（见 LivingSaplingFunction#checkPlant）。
        InteractionPredicates.register("can_plant_sapling", LivingSaplingFunction::canPlant);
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

    private static boolean canFertilize(ItemStack powder, ItemStack base) {
        return powder.is(Items.BONE_MEAL) && LivingItemManager.isLivingItem(powder)
            && LivingSaplingFunction.canFertilize(base);
    }

    private static void plant(ServerPlayer player, Slot slot) {
        var target = StorageSlots.resolve(player, slot);
        if (target == null) return;
        ItemStack seed = player.containerMenu.getCarried().copy();
        ItemStack before = target.context().getItem(target.slot()).copy();
        if (!LivingSaplingFunction.canPlant(seed, before)) return;
        if (!SaplingSamples.hasRoom(player.server)) {
            // 队列满只是「这一刻忙」，不是这颗种子的问题 —— 提示走临时通道，不进黑名单。
            unsupportedNotifier.notify(player, seed.getItem(), SaplingRejection.QUEUE_BUSY);
            return;
        }
        boolean mega = SaplingProfiles.mode(seed.getItem(), before.getCount()).orElseThrow();
        var soil = LivingSaplingFunction.baseState(before);
        SaplingSamples.Key key = SaplingSamples.Key.forPlant(seed.getItem(), soil.getBlock(), mega);
        // 先看「原理上就不支持」的形状（结构树 / 读不到生成器），再交给试种闸门实跑一次。
        SaplingRejection known = SaplingProfiles.rejection(seed.getItem());
        if (known != null) {
            unsupportedNotifier.notify(player, seed.getItem(), known);
            return;
        }
        // 试种闸门：「认得出」不等于「种得出来」—— 扣种之前先确认虚拟采样真的产得出东西。
        SaplingSamples.Trial trial = SaplingSamples.trial(player.server, key, soil);
        if (!trial.supported()) {
            // 每次拒绝都通知：客户端据此在**容器界面内**提示（动作栏会被界面挡住）。
            // 客户端按物品去重，重复通知只是幂等的置位。
            unsupportedNotifier.notify(player, seed.getItem(),
                trial.rejection() == null ? SaplingRejection.SAMPLE_EMPTY : trial.rejection());
            return;
        }
        boolean paid = !player.isCreative();
        SaplingPlant data = SaplingPlant.planted(seed, paid, trial.partial());
        if (payAndCommit(player, target, before, seed, paid ? before.getCount() : 0, data)) {
            if (trial.totals() != null) {
                // 试种已经采过一份，直接记账，不再入队 —— 否则同一次种植要采两遍。
                SaplingSamples.record(player.server, key, trial.totals());
            } else {
                SaplingSamples.enqueue(player.server, key, soil);
            }
            sampleOtherBranch(player.server, seed.getItem(), soil, mega);
        }
    }

    /** 同一种子有两条分支时，顺手把另一条也采一份；拆合后按堆叠数换模式时才有表可查。 */
    private static void sampleOtherBranch(net.minecraft.server.MinecraftServer server, Item seed,
                                          net.minecraft.world.level.block.state.BlockState soil, boolean plantedMega) {
        boolean other = !plantedMega;
        if (SaplingProfiles.branch(seed, other) == null) return;
        var key = SaplingSamples.Key.forPlant(seed, soil.getBlock(), other);
        if (SaplingSamples.sample(server, key) != null || SaplingSamples.pending(server, key)) return;
        if (!SaplingSamples.hasRoom(server)) return;
        SaplingSamples.enqueue(server, key, soil);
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
