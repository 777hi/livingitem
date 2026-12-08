package com.qiqi.li.living.domain.battle;

/**
 * 战局事件 —— 事件流广播的最小单元（fire-and-forget，无存储无回放）。
 *
 * <p>白名单枚举：不在 {@link Type} 里的动作不进事件流。波次 / 命中 / 爆炸 / 死亡等
 * 类型在对应原型落地时补入。</p>
 *
 * @param type 事件类型（白名单）
 * @param slot 目标棋子的逻辑槽位；{@code -1} = 无目标（战局级事件）
 */
public record BattleEvent(Type type, int slot) {

    public enum Type {
        /** 敌军攻击棋子（挥臂重演 + 棋子红闪） */
        SWING,
        /** 棋子被吃光（count=0 物品消失；GUI 长红闪） */
        PIECE_LOST
    }
}
