package com.qiqi.li.living.compat.create;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.qiqi.li.living.api.StressSource;
import com.qiqi.li.living.util.StaticCacheRegistry;
import com.qiqi.li.logging.ModLog;

import java.util.WeakHashMap;

/**
 * 活水车应力输出管理器 —— 合并原 {@link ModCreate} 和 {@link CreateIntegration} 的职责。
 *
 * <p>单一入口方法 {@link #apply(Level, BlockPos, com.qiqi.li.living.api.StressSource)} 完成：
 * 找下方 BE → 白名单检查 → 方向兼容性检查 → RPM/SU 换算 → 注入应力。</p>
 *
 * <p>使用 {@link LivingItemStressOutput#livingItem$applyStress} 统一接口，
 * 不再拆分为两个独立调用，消除隐式顺序依赖。</p>
 */
public class StressOutputManager {

    /** 逐次应用明细开关（默认只在状态变化时打一条 DEBUG）。 */
    private static final boolean DEBUG_STRESS = Boolean.getBoolean("livingitem.debug.stress");
    /** ⚠️ 仅服务端线程访问；弱键随 BE 卸载回收，值不持有 BE。 */
    private static final WeakHashMap<BlockEntity, AppliedState> LAST_LOGGED = new WeakHashMap<>();

    static {
        StaticCacheRegistry.onServerStop(server -> LAST_LOGGED.clear());
    }

    private record AppliedState(int netStress, float rpm, float suCapacity, Class<?> beClass) {}

    public static final float BASE_RPM = 8.0f;
    public static final float BASE_SU_CAPACITY = 32.0f;

    public static void apply(Level level, BlockPos containerPos, com.qiqi.li.living.api.StressSource stressData) {
        if (!CreateCompat.isLoaded()) return;
        if (level == null || level.isClientSide) return;

        BlockPos belowPos = containerPos.below();
        BlockEntity be = level.getBlockEntity(belowPos);
        if (be == null) return;

        if (!(be instanceof LivingItemStressOutput stressOutput)) return;

        if (!stressOutput.livingItem$isSafeForStressInjection()) {
            if (DEBUG_STRESS) {
                ModLog.CONTAINER.debug("[StressOutput] BE type {} is not in safe whitelist, skipping",
                    be.getClass().getSimpleName());
            }
            return;
        }

        float rpm = 0;
        float suCapacity = 0;
        int netStress = 0;
        if (stressData != null && !stressData.isEmpty()) {
            netStress = stressData.getNetStress();
            rpm = -Math.signum(netStress) * BASE_RPM;
            suCapacity = Math.abs(netStress) * BASE_SU_CAPACITY;
        }

        Class<?> beClass = be.getClass();
        AppliedState prev = DEBUG_STRESS ? null : LAST_LOGGED.get(be);
        boolean changed = DEBUG_STRESS || prev == null
            || prev.netStress != netStress
            || Float.compare(prev.rpm, rpm) != 0
            || Float.compare(prev.suCapacity, suCapacity) != 0
            || prev.beClass != beClass;
        if (changed) {
            if (!DEBUG_STRESS) {
                LAST_LOGGED.put(be, new AppliedState(netStress, rpm, suCapacity, beClass));
            }
            ModLog.CONTAINER.debug("[StressOutput] at {}: netStress={}, rpm={}, suCapacity={}, beType={}",
                belowPos, netStress, rpm, suCapacity, beClass.getSimpleName());
        }

        if (rpm != 0 && !isDirectionCompatible(stressOutput, rpm)) {
            if (changed) {
                ModLog.CONTAINER.debug("[StressOutput] Direction incompatible on {} at {}, skipping injection",
                    beClass.getSimpleName(), belowPos);
            }
            stressOutput.livingItem$applyStress(0, 0);
            return;
        }

        stressOutput.livingItem$applyStress(rpm, suCapacity);
    }

    private static boolean isDirectionCompatible(LivingItemStressOutput stressOutput, float injectedRPM) {
        float existingSpeed = stressOutput.livingItem$getTheoreticalSpeed();
        if (existingSpeed == 0) return true;
        return Math.signum(injectedRPM) == Math.signum(existingSpeed);
    }
}