package com.qiqi.li.living.domain.sapling;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * 纯内存的 {@link LevelReader} 探针：世界里只有一块土壤，位置固定在 {@link #SOIL}。
 *
 * <p><b>为什么需要它</b>：接管活物品之前，「树苗能种在哪」只能看一张手抄表，而权威答案是
 * {@code BlockState#canSurvive(LevelReader, BlockPos)} —— 它有 {@code LevelReader} 参数，
 * 看起来非要真世界不可。实测（2026-12-01，16 基底 × 9 种子）证明它只读两样东西：
 * 脚下那一格的 {@code BlockState}，和 {@code getRawBrightness}。给它一块「虚拟土壤」
 * 就够了，不需要 {@code ServerLevel}。</p>
 *
 * <p><b>为什么返回默认值而不是抛异常</b>：这条路径在<b>客户端每帧</b>都会被交互谓词调用
 * （槽位高亮），抛异常会直接打崩渲染。因此未知方法一律按返回类型给零值/null，
 * 让调用方自然地判定失败；最外层再兜一次 {@link RuntimeException} ⇒ 一律 {@code false}。</p>
 *
 * <p><b>光照常数取 0</b>：原版蘑菇要求 {@code getRawBrightness < 13}（{@code #mushroom_grow_block}
 * 豁免）。探针没有世界，取 0 等于「假定在暗处」，与改造前的宽松口径一致；取 15 则会
 * 反过来把石类基底全拒掉，属于新增收窄。</p>
 *
 * <p><b>不用建新实例</b>：{@link ThreadLocal} 每线程复用一份，调用前只改土壤字段 ——
 * 否则每帧 {@code Proxy.newProxyInstance} 会成为可观测的分配压力。</p>
 */
final class SoilProbe implements InvocationHandler {

    /** 探针里的「种植位」——即 {@code canSurvive} 的参数 {@code pos}。 */
    private static final BlockPos PLANT = BlockPos.ZERO;
    /** 探针里唯一的土壤格，正是 {@code pos.below()}。 */
    private static final BlockPos SOIL = BlockPos.ZERO.below();

    private static final int MIN_Y = -64;
    private static final int MAX_Y = 320;
    /** 见类注释：0 = 假定在暗处。 */
    private static final int LIGHT = 0;

    private static final ThreadLocal<SoilProbe> PROBES = ThreadLocal.withInitial(SoilProbe::new);

    private BlockState soil = Blocks.AIR.defaultBlockState();
    private boolean wet;
    private LevelReader view;

    private SoilProbe() {}

    /**
     * 问原版：这颗植物能不能立在这块土壤上（默认「干燥」口径）。
     *
     * @param plant 植物方块状态（树苗/菌/蘑菇的 {@code defaultBlockState()}）
     * @param soil  脚下的方块状态
     */
    static boolean canSurvive(BlockState plant, BlockState soil) {
        return canSurvive(plant, soil, false);
    }

    /**
     * 同上，但可以要求把「基底下方的格子」当成水。
     *
     * <p><b>为什么需要这一档</b>：有些树苗的 {@code canSurvive} 会检查世界上下文 ——
     * 例如 Bountiful Fares 的棕榈树苗（物品是椰子）要求 11×11 范围内有水、上方 5×5×8 净空。
     * 活基底是**堆叠物品**、没有真实世界位置，这类检查在纯内存探针里必然为假。
     * 于是取**并集语义**：干燥世界站不住时，再问一次「泡在水里的基底上方」——
     * 只要存在一个我们能建模的世界让它立住，就算这块土壤能承载它。</p>
     */
    static boolean canSurvive(BlockState plant, BlockState soil, boolean wet) {
        SoilProbe probe = PROBES.get();
        probe.soil = soil;
        probe.wet = wet;
        try {
            return plant.canSurvive(probe.view(), PLANT);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private LevelReader view() {
        if (view == null) {
            view = (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class}, this);
        }
        return view;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "getBlockState": {
                return SOIL.equals(args[0]) ? soil : Blocks.AIR.defaultBlockState();
            }
            case "getFluidState": {
                if (wet && ((BlockPos) args[0]).getY() < SOIL.getY()) return Fluids.WATER.defaultFluidState();
                return SOIL.equals(args[0]) ? soil.getFluidState() : Fluids.EMPTY.defaultFluidState();
            }
            case "getRawBrightness":
                return LIGHT;
            case "getMinBuildHeight":
                return MIN_Y;
            case "getMaxBuildHeight":
                return MAX_Y;
            case "getHeight":
                // 两个重载（无参 / (Heightmap.Types,int,int)）都答同一个高度。
                return MAX_Y;
            case "getBlockEntity":
                return null;
            case "equals":
                return proxy == args[0];
            case "hashCode":
                return System.identityHashCode(proxy);
            case "toString":
                return "Soil probe";
            default:
                return zero(method.getReturnType());
        }
    }

    private static Object zero(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return (char) 0;
        return null;
    }
}
