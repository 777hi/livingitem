package com.qiqi.li.living.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 服务端 ItemStack.useOn 的基底放置结算，不参与可取消的放置事件；玩法对创造同样生效，账只随真实扣减。 */
@Mixin(value = CommonHooks.class, remap = false)
public abstract class SaplingPlacementMixin {

    @WrapOperation(method = "onPlaceItemIntoWorld", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/Item;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"),
        remap = false)
    private static InteractionResult living_item$captureSaplingPlacement(Item item, UseOnContext context,
            Operation<InteractionResult> original, @Share("saplingBefore") LocalRef<ItemStack> beforeRef,
            @Share("saplingPos") LocalRef<BlockPos> posRef) {
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        if (!(item instanceof BlockItem blockItem) || level.isClientSide()
            || !LivingSaplingFunction.hasPlant(stack)) {
            return original.call(item, context);
        }

        ItemStack before = stack.copy();
        int firstSnapshot = level.capturedBlockSnapshots.size();
        InteractionResult result = original.call(item, context);
        int delta = before.getCount() - stack.getCount();
        // 扣 1 = 生存；0 = 创造 / 无限材料（原版 consume 不 shrink）。其它差值不猜。
        if (!result.consumesAction() || (delta != 1 && !(delta == 0 && player != null && player.hasInfiniteMaterials()))) {
            return result;
        }

        // 实际世界写入已包含原版可替换判定与 updatePlacementContext 的落点调整。
        Block base = blockItem.getBlock();
        BlockPos placedPos = null;
        for (int i = firstSnapshot; i < level.capturedBlockSnapshots.size(); i++) {
            BlockSnapshot snapshot = level.capturedBlockSnapshots.get(i);
            BlockPos pos = snapshot.getPos();
            BlockState current = level.getBlockState(pos);
            if (!current.is(base) || current == snapshot.getState()) continue;
            // 多个不同位置都写入了同类基底时，不猜哪块应结算。
            if (placedPos != null && !placedPos.equals(pos)) return result;
            placedPos = pos;
        }
        if (placedPos != null) {
            beforeRef.set(before);
            posRef.set(placedPos);
        }
        return result;
    }

    // CommonHooks 在此之前处理取消回滚，或提交扣减与方块通知，并清除捕获列表。
    @Inject(method = "onPlaceItemIntoWorld", at = @At("TAIL"), remap = false)
    private static void living_item$settleSaplingPlacement(UseOnContext context,
            CallbackInfoReturnable<InteractionResult> cir, @Share("saplingBefore") LocalRef<ItemStack> beforeRef,
            @Share("saplingPos") LocalRef<BlockPos> posRef) {
        ItemStack before = beforeRef.get();
        if (before == null || !cir.getReturnValue().consumesAction()) return;
        int delta = before.getCount() - context.getItemInHand().getCount();
        boolean consumed = delta == 1;
        Player player = context.getPlayer();
        if (!consumed && !(delta == 0 && player != null && player.hasInfiniteMaterials())) return;

        BlockPos pos = posRef.get();
        if (pos != null && context.getLevel().getBlockState(pos).is(((BlockItem) before.getItem()).getBlock())) {
            LivingSaplingFunction.onPlaced(context, before, pos, consumed);
        }
    }
}
