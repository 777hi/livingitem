package com.qiqi.li.network;

import java.util.function.Consumer;

import javax.annotation.Nullable;

import com.qiqi.li.LivingItem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * 创造虚拟光标方向请求的共用借入协议。
 *
 * <p>仅在创造模式、当前真实菜单是玩家 {@code inventoryMenu}、菜单 / 请求编号匹配且真实光标为空时，
 * 把客户端上传的光标 NBT 临时放进菜单执行更新；结束（含异常）后无条件清空真实光标。
 * {@code requestId > 0} 时无论成功、拒绝或异常都回传结果：成功回更新后的 NBT，其余回原候选，
 * 供客户端结束单请求等待；借入后修改过的实际结果不能以旧候选替代，避免复制已结算内容。
 */
final class CreativeCarriedRequest {
    private CreativeCarriedRequest() {}

    /** 在借入光标的菜单中执行更新；返回 true 表示光标已修改，需要回传更新后的 NBT。 */
    @FunctionalInterface
    interface Update {
        boolean apply(AbstractContainerMenu menu, ItemStack carried);
    }

    /**
     * @param carriedTag 非空；调用方已按「创造虚拟请求」分支进入
     * @param reply      结束客户端等待的回包消费者
     */
    static void handle(ServerPlayer player, CompoundTag carriedTag, int menuId, long requestId,
                       Update update, Consumer<CarriedUpdatePacket> reply) {
        CompoundTag responseTag = carriedTag.copy();
        AbstractContainerMenu menu = player.containerMenu;
        boolean borrowed = false;
        boolean changed = false;
        try {
            if (menu == null || !player.isCreative() || menu != player.inventoryMenu
                    || menuId != menu.containerId || requestId <= 0 || !menu.getCarried().isEmpty()
                    || !menu.stillValid(player)) {
                return;
            }
            ItemStack candidate = ItemStack.parse(player.registryAccess(), carriedTag).orElse(ItemStack.EMPTY);
            if (candidate.isEmpty()) return;
            borrowed = true;
            menu.setCarried(candidate);
            changed = update.apply(menu, candidate);
        } catch (Exception exception) {
            LivingItem.LOGGER.error("服务端：创造光标方向请求处理异常，menuId={}，requestId={}",
                menuId, requestId, exception);
        } finally {
            if (borrowed) {
                ItemStack result = ItemStack.EMPTY;
                try {
                    result = menu.getCarried().copy();
                } catch (Exception exception) {
                    LivingItem.LOGGER.error("服务端：读取方向请求借入光标结果失败", exception);
                } finally {
                    try {
                        menu.setCarried(ItemStack.EMPTY);
                    } catch (Exception exception) {
                        LivingItem.LOGGER.error("服务端：清理方向请求借入光标失败", exception);
                    }
                }
                if (changed) {
                    try {
                        responseTag = (CompoundTag) result.saveOptional(player.registryAccess());
                    } catch (Exception exception) {
                        responseTag = new CompoundTag();
                        LivingItem.LOGGER.error("服务端：编码方向请求借入光标结果失败", exception);
                    }
                }
            }
            if (requestId > 0) {
                try {
                    reply.accept(new CarriedUpdatePacket(responseTag, menuId, requestId));
                } catch (Exception exception) {
                    LivingItem.LOGGER.error("服务端：回传方向请求结果失败，menuId={}，requestId={}",
                        menuId, requestId, exception);
                }
            }
        }
    }
}