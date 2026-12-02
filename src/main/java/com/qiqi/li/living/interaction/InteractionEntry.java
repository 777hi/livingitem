package com.qiqi.li.living.interaction;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import java.util.function.BiPredicate;
import javax.annotation.Nullable;

/**
 * GUI交互规则条目 —— 声明一条"光标物品A + 按键 → 槽位物品B → 动作"的交互规则。
 *
 * <p>规则由 {@code InteractionRuleConfig} 从 JSON 加载（内置资源 + 玩家差异，D2），
 * 由 InteractionRegistry 统一管理查询；动作执行体（handler）仍是 Java 代码，
 * 按 {@code actionId} 关联 —— <b>规则是数据、行为是代码</b>，JSON 只能把已有动作
 * 接到新的物品组合上，不能创造新行为。</p>
 *
 * 匹配流程：
 *   客户端检测到鼠标按键 → 查询 InteractionRegistry →
 *   匹配 trigger + target + button → 发送 GuiInteractionPacket(actionId) →
 *   服务端通过 actionId 查找 InteractionHandler 执行逻辑
 *
 * 自交互（self-interaction）：
 *   当 trigger 两项均为 null 时，表示目标物品可以被任意光标物品（包括空手）右键触发。
 *   适用于按钮按压、拉杆切换等自激活场景。
 *
 * ⚠️ 通配条目的拦截代价（2026-09-13 实测反馈）：
 *   通配条目会让客户端拦截「所有」右键——包括原版的拿起/放置/
 *   分堆等操作（客户端拦截发生在原版逻辑前，不匹配时 handler 静默返回，但原版
 *   点击已被取消，右键分堆等操作被吞）。若通配条目的实际语义是「某一类光标可触发」
 *   （如种植：任意可种植种子），<b>必须</b>提供 {@code triggerFilter} 把可触发光标
 *   收窄到该类物品——拦截面从「任意光标」收窄到「该类光标」，原版操作不再被吞。
 *
 * <h3>tag 支持（D2，2026-09-28；方块标签 2026-12-02）</h3>
 * target 可为物品 ID、物品 {@link TagKey}，或<b>方块标签</b>（JSON 写 {@code "block#命名空间:路径"}，
 * 匹配该方块对应的 BlockItem）—— 后者的价值是「模组方块进标签即自动纳入」，例如活基底用
 * {@code block#minecraft:dirt} 而不是抄一份 13 项物品清单。trigger 只接受物品 / 物品标签。
 * 典型收益：13 种按钮逐条注册 → {@code #minecraft:buttons} 一条。
 * 存 TagKey 而非展开物品集合 —— commonSetup 时 tag 尚未 resolve，
 * 匹配期（进世界后）{@code stack.is(TagKey)} 才查询，天然免掉时序问题。
 */
public record InteractionEntry(
    @Nullable Item targetItem,
    @Nullable TagKey<Item> targetTag,
    @Nullable TagKey<Block> targetBlockTag,
    @Nullable Item triggerItem,
    @Nullable TagKey<Item> triggerTag,
    int button,
    String actionId,
    boolean onRelease,
    @Nullable BiPredicate<ItemStack, ItemStack> triggerFilter
) {
    /**
     * 规范化：target 必须「物品 ID / 物品标签 / 方块标签」三选一，trigger 二选一 ——
     * 都空 = 无目标，多个非空 = 配置自相矛盾。加载器与便捷构造器最终都走这里，坏配置在此拦下。
     */
    public InteractionEntry {
        int targets = (targetItem != null ? 1 : 0) + (targetTag != null ? 1 : 0) + (targetBlockTag != null ? 1 : 0);
        if (targets == 0) {
            throw new IllegalArgumentException(
                "InteractionEntry[" + actionId + "]: target 缺失（item / 物品标签 / 方块标签须三选一）");
        }
        if (targets > 1) {
            throw new IllegalArgumentException(
                "InteractionEntry[" + actionId + "]: target 的 item / 物品标签 / 方块标签只能填一个");
        }
    }

    // ── 便捷构造器（旧形态：Item target；Java 侧少量调用与测试用） ──

    public InteractionEntry(Item targetItem, @Nullable Item triggerItem, int button, String actionId) {
        this(targetItem, null, null, triggerItem, null, button, actionId, false, null);
    }

    public InteractionEntry(Item targetItem, @Nullable Item triggerItem, int button, String actionId,
                            boolean onRelease) {
        this(targetItem, null, null, triggerItem, null, button, actionId, onRelease, null);
    }

    public InteractionEntry(Item targetItem, @Nullable Item triggerItem, int button, String actionId,
                            boolean onRelease, @Nullable BiPredicate<ItemStack, ItemStack> triggerFilter) {
        this(targetItem, null, null, triggerItem, null, button, actionId, onRelease, triggerFilter);
    }

    /**
     * 判断给定的槽位物品是否匹配此交互的目标（物品 ID / 物品标签 / 方块标签）。
     */
    public boolean matchesTarget(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (targetBlockTag != null) {
            // 方块标签看的是「这个物品放出哪个方块」—— 模组方块因此不必逐条登记。
            return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock().defaultBlockState().is(targetBlockTag);
        }
        return targetItem != null ? stack.is(targetItem) : stack.is(targetTag);
    }

    /**
     * 判断给定的光标物品是否匹配此交互的触发器（仅物品/tag 层）。
     *
     * <p>两者皆 null 的通配条目恒真——组合级过滤（依赖 target 状态/数量等）
     * 走 {@code triggerFilter}（BiPredicate：trigger, target），
     * 由 {@link InteractionRegistry#findInteraction} 在两趟匹配中统一执行。</p>
     */
    public boolean matchesTrigger(ItemStack stack) {
        if (triggerItem == null && triggerTag == null) return true;
        if (stack.isEmpty()) return false;
        return triggerItem != null ? stack.is(triggerItem) : stack.is(triggerTag);
    }

    /** target 侧用的是 tag 吗（物品标签或方块标签，描述规则时区分粒度用）。 */
    public boolean hasTargetTag() {
        return targetTag != null || targetBlockTag != null;
    }
}
