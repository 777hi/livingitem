package com.qiqi.li.living.domain.sapling;

import javax.annotation.Nullable;

/**
 * 「这颗种子为什么种不出来」—— 拒绝理由，供界面提示与日志分流。
 *
 * <p>五类理由按可处置性分为原理类（写缓存、长期黑名单）与临时类（不缓存、短过期），
 * 见 {@link #isTemporary()}。</p>
 */
public enum SaplingRejection {

    /** 有 {@code TreeGrower} 但四个 Optional 全空 —— 生长路径被方块自己改写（改成放结构）。 */
    NO_BRANCH("livingitem.sapling.reject.no_branch"),

    /** 只在 {@code #minecraft:saplings} 里，读不到生成器 —— 自定义方块类，够不着它的生长配置。 */
    UNREADABLE("livingitem.sapling.reject.unreadable"),

    /** 生成器里写的 feature 在当前数据包中不存在。 */
    NO_FEATURE("livingitem.sapling.reject.no_feature"),

    /** 虚拟世界跑完了但什么都没产出 —— 场地装不下，或这颗树本身不在这个世界成立。 */
    SAMPLE_EMPTY("livingitem.sapling.reject.sample_empty"),

    /** 采样跑到代理没实现的世界能力（白名单外的方法）—— 暂时不支持，值得反馈。 */
    SAMPLE_GAP("livingitem.sapling.reject.sample_gap"),

    /** 采样队列暂时排满。**不是种子的属性**，只是这一刻环境忙 —— 客户端只做临时提示，
     *  绝不记进黑名单（否则忙一次这颗种子会永久显示「种不出来」）。 */
    QUEUE_BUSY("livingitem.sapling.reject.queue_busy");

    private final String translationKey;

    SaplingRejection(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }

    /**
     * 是否为临时 / 环境类拒绝：结论随生成分支或环境波动，不写服务端缓存，
     * 下次种植可重新采样；原理性拒绝（结构树 / 读不到配置 / 缺 feature）才长期记缓存。
     */
    public boolean isTemporary() {
        return this == QUEUE_BUSY || this == SAMPLE_EMPTY || this == SAMPLE_GAP;
    }

    /** 按枚举名查拒绝理由；上线用名字而非 ordinal，增删/重排理由不会让旧包错位。 */
    @Nullable
    public static SaplingRejection byName(String name) {
        for (SaplingRejection value : values()) {
            if (value.name().equals(name)) return value;
        }
        return null;
    }
}
