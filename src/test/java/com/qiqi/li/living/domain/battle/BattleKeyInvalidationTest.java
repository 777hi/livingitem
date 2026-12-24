package com.qiqi.li.living.domain.battle;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.qiqi.li.living.container.ContainerLivingItemHandler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 战局旁表随整键失效清理：容器销毁 / 回收后同键重建不得沿用旧战局的事件与伤害。 */
class BattleKeyInvalidationTest {

    private static final String REMOVED = "minecraft:overworld|chest_1_1_1";
    private static final String KEPT = "minecraft:overworld|chest_2_2_2";

    @AfterEach
    void tearDown() {
        ContainerLivingItemHandler.clearAllCaches();
        // clearAllCaches 不触发整键监听，测试自己留下的旁表条目要显式清
        BattleDamageLedger.drain(REMOVED);
        BattleDamageLedger.drain(KEPT);
        BattleEventFeed.clear(REMOVED);
        BattleEventFeed.clear(KEPT);
    }

    @Test
    @DisplayName("整键失效：只清被删除键的伤害账本与事件队列")
    void removeDataByKey_clearsBattleSideTablesForThatKeyOnly() {
        BattleDamageLedger.offer(REMOVED, 0, 3f);
        BattleDamageLedger.offer(KEPT, 0, 3f);
        BattleEventFeed.offer(REMOVED, new BattleEvent(BattleEvent.Type.PIECE_LOST, 0));
        BattleEventFeed.offer(KEPT, new BattleEvent(BattleEvent.Type.PIECE_LOST, 0));

        ContainerLivingItemHandler.removeDataByKey(REMOVED);

        assertFalse(BattleDamageLedger.holds(REMOVED), "被删除键的未结算伤害必须清掉");
        assertFalse(BattleEventFeed.holds(REMOVED), "被删除键的未取走事件必须清掉");
        assertTrue(BattleDamageLedger.holds(KEPT), "其它键的伤害账本不受影响");
        assertTrue(BattleEventFeed.holds(KEPT), "其它键的事件队列不受影响");
    }
}
