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
 * 用于回答原版 {@code BlockState#canSurvive} —— 只提供脚下格状态与光照，不提供真世界。
 *
 * <p>约束：这条路径在客户端每帧被交互谓词调用，未知方法一律按返回类型给零值/null，
 * 不抛异常；调用方再兜 {@link RuntimeException} ⇒ 一律 {@code false}。
 * 光照恒 {@link #LIGHT}（假定暗处）。探针按 {@link ThreadLocal} 复用，不在每帧建代理。</p>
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
     * 同上，但把「基底下方的格子」当成水。
     *
     * <p>并集语义：干燥世界站不住时再问一次泡水口径，
     * 只要有一个能建模的世界让它立住，就算这块土壤承载得住。</p>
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
