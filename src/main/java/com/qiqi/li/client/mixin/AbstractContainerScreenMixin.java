package com.qiqi.li.client.mixin;

import com.qiqi.li.client.gui.LivingButton;
import com.qiqi.li.client.input.GuiInteractionHelper;
import com.qiqi.li.client.input.LivingChestDepositHelper;
import com.qiqi.li.client.render.LivingMapGroups;
import com.qiqi.li.client.render.LivingMapLayout;
import com.qiqi.li.client.render.LivingMapOverlay;
import com.qiqi.li.client.util.LivingChestTabState;
import com.qiqi.li.living.domain.map.LivingEnderPearlFunction;
import com.qiqi.li.network.LivingMapGuiTeleportPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * 活物品容器界面的客户端<b>交互</b>增强：活地图右键传送、手持活末影珍珠的传送命中判定、
 * 活箱子标签页的收纳存取、活物品手持交互拦截、活按钮的容器固定与点击释放保护，
 * 以及界面开关时的缓存生命周期管理。
 *
 * <p>⚠️ <b>渲染不在这里</b>（2026-10-29 迁出）：展开地图 / 方向配置 HUD / 种植提示 / 生长槽大图
 * 原先都注入本类的 {@code render} TAIL，但「照抄一份 {@code super.render}」的第三方界面
 * （例如重写 {@code render} 时把 {@code super.render} 抄一份、另起名 {@code renderSuper}）从不调用父实现
 * ⇒ 注入字节码永远不执行 ⇒ 那类 GUI 里这些叠加层全都不渲染。
 * 现已统一挂到 {@code ContainerScreenEvent.Render.Foreground}
 * （见 {@link com.qiqi.li.client.render.LivingContainerOverlay}）。</p>
 */
@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin extends Screen {
    protected AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Shadow @Final
    protected AbstractContainerMenu menu;

    @Shadow protected int imageHeight;

    @Shadow protected int imageWidth;

    @Shadow
    protected Slot hoveredSlot;

    /**
     * 原版「按下后跳过释放处理」标志（mouseClicked 拿起物品时置位，
     * mouseReleased 开头检测到即 return true 跳过 PICKUP）。
     *
     * <p>手持触发型活物品交互（活锄头/活种子/活骨粉右键槽位）必须在拦截成功时置位：
     * 我们的拦截发生在按下阶段，但原版对「光标非空」的放置/交换发生在释放阶段——
     * 不置位的话释放阶段不匹配交互条目 → 原版 PICKUP 照常执行 → 交互生效的同时
     * 光标物品与槽位物品被交换/放置（交互未拦截原版逻辑的实感来源）。
     * 置位后原版释放阶段自我跳过一次，交互成为该次点击的唯一效果。</p>
     */
    @Shadow
    private boolean skipNextRelease;

    @Unique
    private int living_item$previousLeftPos = this.leftPos;

    @Unique
    private int living_item$previousTopPos = this.topPos;

    /** 仅抑制已由固定按钮消费的那次右键释放。 */
    @Unique
    private boolean living_item$consumedDemandPinClick;

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void living_item$interceptMouseClicked(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button == 1) {
            this.living_item$consumedDemandPinClick = false;
            if (this.menu.getCarried().isEmpty()) {
                LivingButton livingButton = living_item$findLivingButton(mouseX, mouseY);
                if (livingButton != null && livingButton.tryToggleDemandPin()) {
                    this.living_item$consumedDemandPinClick = true;
                    cir.setReturnValue(true);
                    return;
                }
            }
        }

        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;

        boolean hasPearl = living_item$hasLivingEnderPearl();

        if (button == 1 && hasPearl) {
            LivingMapLayout.MapGroup group = LivingMapLayout.findGroupAt(
                LivingMapGroups.of(self), mouseX, mouseY, leftPos, topPos);
            if (group == null && this.hoveredSlot != null) {
                group = LivingMapGroups.findGroupBySlot(self, this.hoveredSlot);
            }
            if (group != null) {
                float[] uv = LivingMapLayout.computeUV(group, mouseX, mouseY, leftPos, topPos);
                int serverSlotIndex = LivingMapGroups.resolveServerSlotIndex(
                    self, group.topLeftSlotIndex());
                PacketDistributor.sendToServer(new LivingMapGuiTeleportPacket(
                    serverSlotIndex, uv[0], uv[1]));
                cir.setReturnValue(true);
                return;
            }
            if (this.hoveredSlot != null) {
                boolean isSingle = LivingMapLayout.isSingleLivingMapSlot(this.hoveredSlot);
                if (isSingle) {
                    float[] uv = LivingMapLayout.computeSingleSlotUV(this.hoveredSlot, mouseX, mouseY, leftPos, topPos);
                    int serverSlotIndex = LivingMapGroups.resolveServerSlotIndex(this.hoveredSlot);
                    PacketDistributor.sendToServer(new LivingMapGuiTeleportPacket(
                        serverSlotIndex, uv[0], uv[1]));
                    cir.setReturnValue(true);
                    return;
                }
            }
        }

        if (GuiInteractionHelper.tryInteract(this.hoveredSlot, button, false, this.menu)) {
            this.skipNextRelease = true;   // 见字段 javadoc：防释放阶段原版 PICKUP 二次执行
            cir.setReturnValue(true);
            // ⚠️ 必须 return（2026-11-01）：这里原先落到下面的存放分支 ⇒ 一次按压同时产生
            // 「手持触发型交互」+「存放」两个效果（活锄点活箱子槽位时会既催熟又收纳）。
            return;
        }

        if (LivingChestDepositHelper.shouldDeposit(this.hoveredSlot, button, hasShiftDown(),
                LivingChestTabState.isActive(), living_item$isRecipeBookVisible())) {
            LivingChestDepositHelper.sendDeposit(this.hoveredSlot);
            // 存放也是「按压阶段就完成」的拦截 ⇒ 同 tryInteract：不让释放阶段再补一次原版点击
            this.skipNextRelease = true;
            cir.setReturnValue(true);
        }

        // 活按钮释放保护（2026-11-06）：按钮可被拖出 GUI 矩形 ⇒ 光标非空点按钮时，
        // 释放阶段 hasClickedOutside 判真 ⇒ slotId=-999 = 原版「GUI 外点击扔出光标物品」。
        // 按下被子控件消费拦不住释放阶段（同坑 10，见 skipNextRelease 字段 javadoc）⇒ 按下阶段预置置位。
        // 左键只置位不取消：vanilla body 的 super 分发是 onPress（活化）唯一入口；
        // 持物右键在按钮上无语义：取消按下（vanilla 不再设 isQuickCrafting）+ 置位 ⇒ 释放跳过且无残留。
        if ((button == 0 || button == 1)
                && !this.menu.getCarried().isEmpty()
                && living_item$findLivingButton(mouseX, mouseY) != null) {
            this.skipNextRelease = true;
            if (button == 1) {
                cir.setReturnValue(true);
            }
        }
    }

    /** 命中检测包含控件的可见及启用状态。 */
    @Unique
    private LivingButton living_item$findLivingButton(double mouseX, double mouseY) {
        for (GuiEventListener child : this.children()) {
            if (child instanceof LivingButton button && button.isMouseOver(mouseX, mouseY)) {
                return button;
            }
        }
        return null;
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void living_item$interceptMouseReleased(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button == 1 && this.living_item$consumedDemandPinClick) {
            this.living_item$consumedDemandPinClick = false;
            cir.setReturnValue(true);
            return;
        }
        if (GuiInteractionHelper.tryInteract(this.hoveredSlot, button, true, this.menu)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true)
    private void living_item$suppressTooltipOnExpandedMap(GuiGraphics guiGraphics, int x, int y, CallbackInfo ci) {
        if (!living_item$hasLivingEnderPearl()) return;

        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        LivingMapLayout.MapGroup group = LivingMapLayout.findGroupAt(
            LivingMapGroups.of(self), x, y, leftPos, topPos);
        if (group != null) {
            ci.cancel();
            return;
        }

        if (this.hoveredSlot != null && LivingMapLayout.isSingleLivingMapSlot(this.hoveredSlot)) {
            ci.cancel();
        }
    }

    @Unique
    private boolean living_item$hasLivingEnderPearl() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        return LivingEnderPearlFunction.isLivingEnderPearl(mc.player.getMainHandItem())
            || LivingEnderPearlFunction.isLivingEnderPearl(mc.player.getOffhandItem());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void living_item$addLivingButton(CallbackInfo ci) {
        this.living_item$initButtons();
        LivingMapGroups.invalidate((AbstractContainerScreen<?>) (Object) this);
    }

    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void living_item$waitForCreativeActivation(CallbackInfo ci) {
        if (com.qiqi.li.client.input.CreativeActivationRequests.pending((Screen) this)) ci.cancel();
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void living_item$cleanupExpandedTextures(CallbackInfo ci) {
        LivingMapOverlay.releaseTextures();
        LivingMapGroups.invalidate((AbstractContainerScreen<?>) (Object) this);
        // 流体快照缓存（Q5 渲染轨）：防下次打开别的容器闪现旧水
        com.qiqi.li.living.domain.water.FluidFlowClientCache.clear();
    }

    @Inject(method = "containerTick", at = @At("TAIL"))
    private void living_item$checkForLeftOrTopPosChange(CallbackInfo ci) {
        if (this.leftPos != this.living_item$previousLeftPos || this.topPos != this.living_item$previousTopPos) {
            this.living_item$initButtons();
        }
    }

    @Unique
    private void living_item$initButtons() {
        List<LivingButton> existingLivingButtons = new ArrayList<>();
        for (GuiEventListener widget : this.children()) {
            if (widget instanceof LivingButton livingButton) {
                existingLivingButtons.add(livingButton);
            }
        }

        for (LivingButton button : existingLivingButtons) {
            this.removeWidget(button);
        }

        if (this.menu.slots.size() > 9) {
            Slot invSlot = this.menu.slots.get(9);
            // 生存与创造背包均放小人框底，其余容器沿用底部中央。
            int[] def = com.qiqi.li.client.gui.LivingButtonLayout.defaultOffset(
                (Screen) this instanceof InventoryScreen, (Screen) this instanceof CreativeModeInventoryScreen,
                this.imageWidth, this.imageHeight);
            int[] pos = com.qiqi.li.client.gui.LivingButtonLayout.resolve(
                (Screen) this, this.imageWidth, this.imageHeight, def[0], def[1]);
            LivingButton button = new LivingButton(
                this.leftPos + pos[0], this.topPos + pos[1], this.menu);
            if ((Screen) this instanceof CreativeModeInventoryScreen creative) {
                button.visible = creative.isInventoryOpen();
                button.active = button.visible && !com.qiqi.li.client.input.CreativeActivationRequests.pending(creative);
            }
            this.addRenderableWidget(button);
        }

        this.living_item$previousLeftPos = this.leftPos;
        this.living_item$previousTopPos = this.topPos;
    }

    @Unique
    private boolean living_item$isRecipeBookVisible() {
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof InventoryScreen invScreen) {
            return invScreen.getRecipeBookComponent().isVisible();
        }
        return false;
    }
}
