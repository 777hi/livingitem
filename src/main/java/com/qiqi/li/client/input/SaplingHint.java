package com.qiqi.li.client.input;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.sapling.SaplingRejection;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;

/**
 * 活树苗悬停提示：光标拿着**种不出来**的种子、悬停在活基底上时，在鼠标处画一行红字。
 *
 * <p><b>为什么不用动作栏</b>：拒绝发生在服务端，最早用的是
 * {@code player.displayClientMessage(..., true)} —— 可动作栏属于 HUD，**开着容器界面时整块被挡住**，
 * 玩家什么都看不到；而且只在首次判定时发一条，等于没有反馈。现在改成：
 * 服务端拒绝时下发 {@code SaplingUnsupportedPacket}，客户端把物品记进 {@link #UNSUPPORTED}，
 * 之后悬停就能持续看到（{@code LivingContainerOverlay} 在 {@code renderTooltip} 之后绘制，
 * 天然排在物品图标之上）。</p>
 *
 * <p><b>门槛</b>：光标物品必须在黑名单里、悬停槽位是活物品且是活基底。不判断土壤能否承载 ——
 * 那颗种子已经确定种不出来，再判土壤只会让提示时有时无。</p>
 */
public final class SaplingHint {

    /** 服务端判定种不出来的种子 → 理由；离开世界时清空。 */
    private static final Map<Item, SaplingRejection> UNSUPPORTED = new ConcurrentHashMap<>();

    /** 临时提示（队列忙之类）→ 过期时间戳。只显示几秒，**不进黑名单**。 */
    private static final Map<Item, Long> TRANSIENT = new ConcurrentHashMap<>();
    private static final long TRANSIENT_MS = 4000;

    private SaplingHint() {}

    public static void markUnsupported(Item seed, SaplingRejection rejection) {
        if (seed == null) return;
        SaplingRejection reason = rejection == null ? SaplingRejection.SAMPLE_EMPTY : rejection;
        if (reason == SaplingRejection.QUEUE_BUSY) {
            // 「忙」是环境状态，不是这颗种子的属性：过期即忘，否则忙一次就永久标死。
            TRANSIENT.put(seed, System.currentTimeMillis() + TRANSIENT_MS);
            return;
        }
        UNSUPPORTED.put(seed, reason);
    }

    /** 离开世界时清空 —— 服务端的判定随服务器实例重置，客户端不该留着上个存档的结论。 */
    public static void clear() {
        UNSUPPORTED.clear();
        TRANSIENT.clear();
    }

    @Nullable
    public static List<Component> getHintLines(@Nullable AbstractContainerMenu menu, @Nullable Slot hoveredSlot) {
        if (menu == null || hoveredSlot == null) return null;
        return tryBuildLines(menu.getCarried(), hoveredSlot.getItem());
    }

    /** 纯逻辑（可单测）：命中返回一行红字，否则 {@code null}。 */
    @Nullable
    static List<Component> tryBuildLines(ItemStack carried, ItemStack target) {
        if (carried.isEmpty()) return null;
        SaplingRejection rejection = UNSUPPORTED.get(carried.getItem());
        if (rejection == null) rejection = liveTransient(carried.getItem());
        if (rejection == null) return null;
        if (target.isEmpty() || !LivingItemManager.isLivingItem(target)) return null;
        if (!LivingSaplingFunction.isBase(target.getItem())) return null;
        return List.of(Component.translatable(rejection.translationKey()).withStyle(ChatFormatting.RED));
    }

    @Nullable
    private static SaplingRejection liveTransient(Item item) {
        Long until = TRANSIENT.get(item);
        if (until == null) return null;
        if (until < System.currentTimeMillis()) {
            TRANSIENT.remove(item, until);
            return null;
        }
        return SaplingRejection.QUEUE_BUSY;
    }
}
