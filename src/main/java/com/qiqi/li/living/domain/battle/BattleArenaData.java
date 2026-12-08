package com.qiqi.li.living.domain.battle;

import com.qiqi.li.living.container.ContainerDataKey;

/**
 * 容器级战局数据（per-container）—— 波次时钟、击杀计数等运行态。
 *
 * <p>一容器一场战局；{@code battleKey == null} 即无战局，是 tick 路径的廉价 no-op 门。
 * 单位记录、配额名册在 M1 画像 / 近战原型落地时补入本类。</p>
 */
public final class BattleArenaData {

    public static final ContainerDataKey<BattleArenaData> KEY =
        ContainerDataKey.persistent("battle_arena", BattleArenaData::new);

    /** 战局归属键（= 容器缓存键）；null = 无战局。 */
    private String battleKey;
    /** 当前波次（读自瓶进度组件，迁移随瓶）。 */
    private int currentWave = 1;
    /** 本波已击杀计数（容器运行态，不落盘）。 */
    private int killed;

    public boolean isEmpty() {
        return battleKey == null;
    }

    public String battleKey() {
        return battleKey;
    }

    public int currentWave() {
        return currentWave;
    }

    public int killed() {
        return killed;
    }

    /** 建立战局；重复建立 = 重置运行态名册。 */
    public void configure(String battleKey, int wave) {
        this.battleKey = battleKey;
        this.currentWave = Math.max(1, wave);
        this.killed = 0;
    }

    public void addKill() {
        this.killed++;
    }

    public void advanceWave(int wave) {
        this.currentWave = Math.max(1, wave);
        this.killed = 0;
    }

    /** 清局。 */
    public void reset() {
        battleKey = null;
        currentWave = 1;
        killed = 0;
    }
}
