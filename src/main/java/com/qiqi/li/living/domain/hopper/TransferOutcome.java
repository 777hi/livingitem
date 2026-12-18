package com.qiqi.li.living.domain.hopper;

/**
 * 单次传输编排（一次 {@code TransferPipeline.execute}）的结果。
 *
 * <p>{@code moved} 是目标实际接收量（{@code SlotAccessor.transferAmount} 口径），供调用方
 * 累计本轮预算；{@code terminal} 表示本轮不应再继续 —— 槽位交互成功 / 目标策略 HANDLED
 * 这两类成交没有数量口径，保持「一次交互 = 一次传输」语义（同 tick 不连续施肥）。</p>
 *
 * <p>{@code reason} 是本次编排的收口原因 —— 唯一定义点在管道各返回处；perf 只按枚举名聚合，
 * 不在漏斗层重算准入 / 过滤口径。</p>
 */
public record TransferOutcome(int moved, boolean terminal, Reason reason) {

    /** 单次编排的收口原因；成功类只有 {@link #MOVED} / {@link #INTERACT} / {@link #POLICY_HANDLED}。 */
    public enum Reason {
        /** 通用传输实搬 &gt; 0（{@code SlotAccessor.transferAmount}）。 */
        MOVED,
        /** 槽位交互成交（骨粉 → 活耕地等），无数量口径。 */
        INTERACT,
        /** 目标策略接管成交（末影箱直连插入 / 路由注册），无数量口径。 */
        POLICY_HANDLED,

        /** 源槽 = 目标槽（自环）。 */
        SELF,
        /** 源槽已是本 tick 的写入目标（级联防环）。 */
        CASCADE,
        /** 源侧无可取货物：源槽空 / 模拟提取为空 / 邻居无货。 */
        EMPTY_SOURCE,
        /** 宿主方块无朝向（GUI 方向无法映射到世界面）。 */
        NO_FACING,
        /** 该世界面无邻居容器（无能力 / 内部贴合面）。 */
        NO_NEIGHBOR,
        /** 缺服务端实例（{@code level.getServer() == null}）。 */
        NO_SERVER,
        /** 跨容器缺上下文（{@code level} 或容器位置为 null）。 */
        NO_LEVEL,
        /** 货物准入拒：活物品非存储容器（{@code SlotInteractions.isEligibleCargo}）。 */
        NOT_CARGO,
        /** 过滤拦截（黑白名单）。 */
        FILTER,
        /** 宿主容器 {@code canTakeItem} 拒。 */
        CANNOT_TAKE,
        /** 源槽无访问器（{@code SlotAccessorFactory.create} 返回 null）。 */
        NO_SOURCE_ACCESSOR,
        /** 目标槽无访问器（目标不是可写存储）。 */
        NO_TARGET_ACCESSOR,
        /** 宿主容器 {@code canPlaceItem} 拒。 */
        CANNOT_PLACE,
        /** 没搬动：目标满 / 目标无槽可收 / 源抽不出。 */
        TARGET_FULL,
        /** 目标策略拒绝（如末影箱同频道自传守卫）。 */
        POLICY_REJECT,
        /** 源与目标都在容器内，不归跨容器编排管。 */
        NOT_CROSS_CONTAINER,
    }

    /** 通用传输实搬 {@code moved > 0} 件。 */
    public static TransferOutcome ofMoved(int moved) {
        return new TransferOutcome(moved, false, Reason.MOVED);
    }

    /** 未搬动、继续尝试下一批（由调用方按预算 / 批数上限决定是否续）。 */
    public static TransferOutcome failed(Reason reason) {
        return new TransferOutcome(0, false, reason);
    }

    /** 成交但无数量口径（槽位交互 / 策略 HANDLED）—— 本轮到此为止。 */
    public static TransferOutcome terminal(Reason reason) {
        return new TransferOutcome(0, true, reason);
    }

    public boolean movedAnything() {
        return moved > 0;
    }

    /** 是否发生了实际动作：真搬了货，或一次成交即止的交互 / 策略成交。 */
    public boolean succeeded() {
        return moved > 0 || terminal;
    }

    /** 本轮是否应继续下一批：有实搬量且不是一次成交即止的分支。 */
    public boolean continuesRound() {
        return moved > 0 && !terminal;
    }
}