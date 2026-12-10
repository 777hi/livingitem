package com.qiqi.li.living.container;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 开盖能力注册口：活信标「箱盖保持打开」只从这里问。
 *
 * <p>原版箱子 / 陷阱箱 / 铁箱子族实现 {@link LidBlockEntity}，走内置兜底
 * （{@code blockEvent(1, ·)}）；自管盖子、不走原版协议的第三方箱子由联动模块注册
 * {@link Opener}（如「设开盖状态 + 发自有网络包」）。核心不认识第三方箱子类型。</p>
 */
public final class LidOpeners {

    /** 一个开盖器（每个支持的联动模组注册一个）。 */
    public interface Opener {
        /** 该方块实体是否由本开盖器负责（调用方据此决定是否当作「有盖箱子」宿主）。 */
        boolean isLidded(BlockEntity be);

        /** 开/关盖；只在 {@link #isLidded} 为 true 的实体上调用。 */
        void setOpen(ServerLevel level, BlockPos pos, boolean open);
    }

    private static final List<Opener> OPENERS = new CopyOnWriteArrayList<>();

    private LidOpeners() {}

    /** 注册开盖器；调用点必须在联动模块的初始化里。 */
    public static void register(Opener opener) {
        OPENERS.add(opener);
    }

    /** 是否「能保持开盖」的箱子宿主：注册口优先，原版 {@link LidBlockEntity} 兜底。 */
    public static boolean isLidded(@Nullable BlockEntity be) {
        if (be == null) return false;
        for (Opener opener : OPENERS) {
            if (opener.isLidded(be)) return true;
        }
        return be instanceof LidBlockEntity;
    }

    /**
     * 开/关盖 —— 按位置现取方块实体（箱子可能已被破坏），未命中注册口则走原版
     * {@code blockEvent(1, ·)}。
     *
     * <p>⚠️ 调用方必须先保证区块已加载（{@code ServerLevel#hasChunkAt}）；本方法不代做该守卫
     * —— 未加载区块上取方块 / 实体 / 发事件都会同步拉起区块。</p>
     */
    public static void setOpen(ServerLevel level, BlockPos pos, boolean open) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            for (Opener opener : OPENERS) {
                if (opener.isLidded(be)) {
                    opener.setOpen(level, pos, open);
                    return;
                }
            }
        }
        BlockState state = level.getBlockState(pos);
        level.blockEvent(pos, state.getBlock(), 1, open ? 1 : 0);
    }

    /** 测试用：清空注册；生产代码不该调。 */
    public static void clearForTest() {
        OPENERS.clear();
    }
}
