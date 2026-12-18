package com.qiqi.li.living.domain.hopper;

/**
 * 单次传输编排（一次 {@code TransferPipeline.execute}）的结果。
 *
 * <p>{@code moved} 是目标实际接收量（{@code SlotAccessor.transferAmount} 口径），供调用方
 * 累计本轮预算；{@code terminal} 表示本轮不应再继续 —— 槽位交互成功 / 目标策略 HANDLED
 * 这两类成交没有数量口径，保持「一次交互 = 一次传输」语义（同 tick 不连续施肥）。</p>
 */
public record TransferOutcome(int moved, boolean terminal) {

    /** 没有发生传输（准入拒 / 过滤拒 / 目标满 / 搬不动）。 */
    public static final TransferOutcome NONE = new TransferOutcome(0, false);

    /** 成交但无数量口径（槽位交互 / 策略 HANDLED）—— 本轮到此为止。 */
    public static final TransferOutcome TERMINAL = new TransferOutcome(0, true);

    public static TransferOutcome of(int moved) {
        return moved > 0 ? new TransferOutcome(moved, false) : NONE;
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