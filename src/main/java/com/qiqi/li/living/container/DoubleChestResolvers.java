package com.qiqi.li.living.container;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * 双箱半位解析注册口：扫描合并、跨箱传输、viewer 位置、拆半清理统一从这里问两半位置。
 *
 * <p>核心不认识第三方箱子类型；联动模块注册自己的解析器，原版箱子由内置兜底解析。</p>
 */
public final class DoubleChestResolvers {

    /** 一个双箱解析器（每个支持的联动模组注册一个）。 */
    public interface Resolver {
        /**
         * 返回有序两半位置（LEFT 在前）；非双箱返回空列表。
         */
        List<BlockPos> halves(Level level, BlockPos pos);

        /**
         * 被破坏的半箱对应的存活另一半位置；单箱 / 非双箱返回 {@code null}。
         */
        @Nullable
        BlockPos otherHalf(BlockEntity broken);
    }

    private static final List<Resolver> RESOLVERS = new CopyOnWriteArrayList<>();
    private static final Resolver VANILLA = new VanillaChestResolver();

    private DoubleChestResolvers() {}

    /** 注册解析器；调用点必须在联动模块的初始化里。 */
    public static void register(Resolver resolver) {
        RESOLVERS.add(resolver);
    }

    /** 找有序两半；按注册顺序问，首个非空胜出，全空回落原版兜底。 */
    public static List<BlockPos> findHalves(Level level, BlockPos pos) {
        if (level == null || pos == null) return List.of();
        for (Resolver resolver : RESOLVERS) {
            List<BlockPos> halves = resolver.halves(level, pos);
            if (!halves.isEmpty()) return halves;
        }
        return VANILLA.halves(level, pos);
    }

    /** 找存活另一半；按注册顺序问，首个非 null 胜出，全空回落原版兜底。 */
    @Nullable
    public static BlockPos otherHalf(BlockEntity broken) {
        if (broken == null) return null;
        for (Resolver resolver : RESOLVERS) {
            BlockPos other = resolver.otherHalf(broken);
            if (other != null) return other;
        }
        return VANILLA.otherHalf(broken);
    }

    /** 测试用：清空注册；生产代码不该调。 */
    public static void clearForTest() {
        RESOLVERS.clear();
    }

    /** 原版箱子双箱解析兜底。 */
    private static final class VanillaChestResolver implements Resolver {

        @Override
        public List<BlockPos> halves(Level level, BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            if (state == null || !(state.getBlock() instanceof ChestBlock)) return List.of();

            ChestType chestType = state.getValue(ChestBlock.TYPE);
            if (chestType == ChestType.SINGLE) return List.of();

            BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(state));
            return chestType == ChestType.LEFT ? List.of(pos, otherPos) : List.of(otherPos, pos);
        }

        @Override
        @Nullable
        public BlockPos otherHalf(BlockEntity broken) {
            BlockState state = broken.getBlockState();
            if (!(state.getBlock() instanceof ChestBlock)) return null;
            if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
            Direction connected = ChestBlock.getConnectedDirection(state);
            return broken.getBlockPos().relative(connected);
        }
    }
}
