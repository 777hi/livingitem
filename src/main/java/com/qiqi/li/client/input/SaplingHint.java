package com.qiqi.li.client.input;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import com.qiqi.li.living.domain.sapling.SaplingPlant;
import com.qiqi.li.living.domain.sapling.SaplingRegistration;
import com.qiqi.li.living.domain.sapling.SaplingRejection;
import com.qiqi.li.living.interaction.InteractionRegistry;

/**
 * 活树苗悬停提示 —— 光标持有种植物、悬浮在活基底上时，在鼠标处渲染门槛与代价。
 *
 * <p><b>为什么需要</b>：原版 {@code AbstractContainerScreen#renderTooltip} 对
 * 「光标非空」的悬停<b>不渲染任何 tooltip</b>（判据 {@code menu.getCarried().isEmpty()}）——
 * 玩家拿着树苗悬停基底时看不到任何说明，右键没反应（数量不足 / 已种植 / 这块土种不了）
 * 也得不到反馈。本类补上这条客户端反馈，纯展示、不发包、与服务端交互零耦合。</p>
 *
 * <p><b>门槛与交互同源</b>：能不能种、要几个、是不是 4 株合种，全部走
 * {@link LivingSaplingFunction#checkPlant} —— 与 {@code can_plant_sapling} 谓词是同一份判据，
 * 不另写一套，避免「提示说能种、点下去没反应」这类两边漂移。</p>
 *
 * <p><b>拒绝优先</b>：服务端已经判定种不出来的种子（{@code SaplingUnsupportedPacket}）只显示
 * 那一行红字 —— 那颗种子采样没过，再按土壤/数量推测只会让提示时有时无。</p>
 */
public final class SaplingHint {

    /** 服务端判定种不出来的种子 → 理由；离开世界时清空。 */
    private static final Map<Item, SaplingRejection> UNSUPPORTED = new ConcurrentHashMap<>();

    /** 临时提示（队列忙 / 采样为空 / 代理缺口）→ 拒绝理由 + 过期时间戳。只显示几秒，**不进黑名单**。 */
    private record Transient(SaplingRejection rejection, long until) {}
    private static final Map<Item, Transient> TRANSIENT = new ConcurrentHashMap<>();
    private static final long TRANSIENT_MS = 4000;

    private SaplingHint() {}

    public static void markUnsupported(Item seed, SaplingRejection rejection) {
        if (seed == null) return;
        SaplingRejection reason = rejection == null ? SaplingRejection.SAMPLE_EMPTY : rejection;
        if (reason.isTemporary()) {
            // 临时 / 环境类：结论随随机或环境波动，过期即忘，不长标红；否则一次采样失败会把种子永久标死。
            TRANSIENT.put(seed, new Transient(reason, System.currentTimeMillis() + TRANSIENT_MS));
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
        Minecraft mc = Minecraft.getInstance();
        boolean creative = mc.player != null && mc.player.isCreative();
        return tryBuildLines(menu.getCarried(), hoveredSlot.getItem(), creative);
    }

    /** 纯逻辑（可单测）：按非创造模式构造提示行。 */
    @Nullable
    static List<Component> tryBuildLines(ItemStack carried, ItemStack target) {
        return tryBuildLines(carried, target, false);
    }

    /**
     * 纯逻辑（可单测）：构造提示行。任一前提不成立返回 {@code null}。
     *
     * @param carried  光标物品（种植物）
     * @param target   悬停槽位物品（活基底）
     * @param creative 创造模式（消耗免费，仅影响文案，不影响门槛）
     */
    @Nullable
    static List<Component> tryBuildLines(ItemStack carried, ItemStack target, boolean creative) {
        if (carried.isEmpty() || target.isEmpty()) return null;
        if (!LivingItemManager.isLivingItem(target) || !LivingSaplingFunction.isBase(target.getItem())) return null;

        SaplingRejection rejection = UNSUPPORTED.get(carried.getItem());
        if (rejection == null) rejection = liveTransient(carried.getItem());
        if (rejection != null) {
            return List.of(Component.translatable(rejection.translationKey()).withStyle(ChatFormatting.RED));
        }

        if (!LivingItemManager.isLivingItem(carried) || !LivingSaplingFunction.isSeed(carried.getItem())) return null;

        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("hint.livingitem.sapling.title"));
        switch (LivingSaplingFunction.checkPlant(carried, target)) {
            case OK -> {
                // 门槛过了不等于点得动：规则 target 不匹配时（例如模组基底还没进规则集合）
                // 客户端根本不会发包。这种时候宁可不提示，也不要说「能种」却点了没反应。
                var entry = InteractionRegistry.findInteraction(carried, target, 1, false);
                if (entry == null || !SaplingRegistration.PLANT_ACTION.equals(entry.actionId())) return null;
                lines.add(Component.translatable("hint.livingitem.sapling.seed", carried.getHoverName()));
                lines.add(Component.translatable(creative
                    ? "hint.livingitem.sapling.cost_creative"
                    : "hint.livingitem.sapling.cost", target.getCount()));
                if (LivingSaplingFunction.megaMode(carried, target.getCount())) {
                    lines.add(Component.translatable("hint.livingitem.sapling.mega"));
                }
            }
            case ALREADY_PLANTED -> {
                SaplingPlant plant = LivingSaplingFunction.plant(target);
                // 占位者不一定是树苗（活耕地上可能已经种了作物），没有数据就只说「已经有」。
                lines.add(plant == null
                    ? Component.translatable("hint.livingitem.sapling.planted_other")
                    : Component.translatable("hint.livingitem.sapling.planted",
                        new ItemStack(plant.seed()).getHoverName()));
            }
            case INSUFFICIENT -> lines.add(Component.translatable("hint.livingitem.sapling.insufficient",
                target.getCount(), carried.getCount()));
            case SOIL_REJECTS -> lines.add(Component.translatable("hint.livingitem.sapling.soil"));
            case NEED_MEGA -> lines.add(Component.translatable("hint.livingitem.sapling.need_mega"));
            // 光标不是种植物 / 目标不是基底：上面已经挡掉，这里只是穷举兜底。
            case NOT_LIVING, NOT_SEED, NOT_BASE -> {
                return null;
            }
        }
        return lines;
    }

    @Nullable
    private static SaplingRejection liveTransient(Item item) {
        Transient entry = TRANSIENT.get(item);
        if (entry == null) return null;
        if (entry.until() < System.currentTimeMillis()) {
            TRANSIENT.remove(item, entry);
            return null;
        }
        return entry.rejection();
    }
}
