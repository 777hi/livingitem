package com.qiqi.li.living.transfer;

import com.qiqi.li.living.container.ContainerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** 传输中「货物 × 目标槽」的注册式替代行为。 */
public interface SlotInteraction {

    /** 纯谓词：货物和目标栈都可能是槽内引用，禁止修改。 */
    boolean matches(ItemStack cargo, ItemStack target);

    /**
     * 旧协议：在目标引用上就地修改，货物是模拟提取的副本。
     * 返回 true 才真扣货；零变化必须返回 false。
     */
    boolean interact(ItemStack cargo, ItemStack target, ServerLevel level);

    /** 一次交互消耗的货物数量，不随漏斗堆叠放大。 */
    default int consumeAmount() {
        return 1;
    }

    /** 可选组件提交协议：必须有已确认的目标槽；先真扣货再核验目标写回。 */
    interface Transactional extends SlotInteraction {
        /**
         * 在副本上计算同物品、同数量的组件更新，不得写槽或产生其它副作用。
         * 目标不合格或没有变化时返回 EMPTY。
         */
        ItemStack prepare(ItemStack cargo, ItemStack before, ContainerContext context,
                          int slot, ServerLevel level);

        @Override
        default boolean interact(ItemStack cargo, ItemStack target, ServerLevel level) {
            return false;
        }
    }
}
