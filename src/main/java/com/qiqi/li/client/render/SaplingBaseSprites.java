package com.qiqi.li.client.render;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 基底方块的平面图标纹理 —— 从**方块外观**取侧面，而不是物品模型。
 *
 * <p>为什么优先方块模型：能放置的方块一定有方块模型，而物品模型是另一份资源，
 * 模组方块完全可能没做（或做成 {@code builtin/entity}）。基底都是完整立方体，
 * 取 {@code north} 面就是玩家看到的那个侧面。</p>
 *
 * <p>顺序 {@code north → south → west → east → up → down}，跳过 {@code tintindex >= 0}
 * 的 quad（草方块的 {@code grass_block_side_overlay} 带 tint，盖上去会变绿）。
 * 方块模型取不到时回退物品模型，再取不到就返回 {@code null} —— 调用方保持原版 3D 模型。</p>
 *
 * <p>缓存按 {@link Block}，由 {@code LivingIconRegistry} 在 {@code ModelEvent.BakingCompleted}
 * 清空 —— 那一刻是主线程、新图集已 upload、{@code bakedRegistry} 已换。**不能**提前到
 * {@code ModifyBakingResult}：那还在烘焙线程，世界照常渲染，清完第一帧就会把旧图集的精灵
 * 重新写回缓存（而且裸 {@code HashMap} 跨线程改会出并发问题）。</p>
 */
public final class SaplingBaseSprites {

    private static final Map<Block, Optional<TextureAtlasSprite>> CACHE = new HashMap<>();
    private static final Direction[] SIDES = {
        Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN
    };

    /** 资源重载时清空 —— 旧精灵已释放。 */
    public static void clear() {
        CACHE.clear();
    }

    @Nullable
    public static TextureAtlasSprite of(Block block) {
        return CACHE.computeIfAbsent(block, b -> Optional.ofNullable(resolve(b))).orElse(null);
    }

    @Nullable
    private static TextureAtlasSprite resolve(Block block) {
        BlockState state = block.defaultBlockState();
        try {
            TextureAtlasSprite fromBlock = sideOf(
                Minecraft.getInstance().getBlockRenderer().getBlockModel(state), state);
            if (fromBlock != null) return fromBlock;
        } catch (RuntimeException ignored) {
            // 方块模型不可用（未初始化 / 该方块没有模型）⇒ 试物品模型
        }
        try {
            BakedModel itemModel = Minecraft.getInstance().getItemRenderer()
                .getItemModelShaper().getItemModel(new ItemStack(block));
            return sideOf(itemModel, null);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** 纯逻辑（可单测）：按方向取第一个非 tint 的 quad 精灵。 */
    @Nullable
    static TextureAtlasSprite sideOf(@Nullable BakedModel model, @Nullable BlockState state) {
        if (model == null) return null;
        RandomSource random = RandomSource.create(0L);
        for (Direction side : SIDES) {
            List<BakedQuad> quads = model.getQuads(state, side, random);
            TextureAtlasSprite sprite = firstUsable(quads);
            if (sprite != null) return sprite;
            if (!quads.isEmpty()) {
                // 该面全是带 tint 的叠加层（少见）：用第一个当兜底，总比没有图标好
                sprite = quads.get(0).getSprite();
                if (!isMissing(sprite)) return sprite;
            }
        }
        TextureAtlasSprite flat = firstUsable(model.getQuads(state, null, random));
        if (flat != null) return flat;
        TextureAtlasSprite particle = model.getParticleIcon();
        return particle == null || isMissing(particle) ? null : particle;
    }

    @Nullable
    private static TextureAtlasSprite firstUsable(List<BakedQuad> quads) {
        for (BakedQuad quad : quads) {
            if (quad.getTintIndex() >= 0) continue;
            TextureAtlasSprite sprite = quad.getSprite();
            if (sprite != null && !isMissing(sprite)) return sprite;
        }
        return null;
    }

    private static boolean isMissing(TextureAtlasSprite sprite) {
        return "missingno".equals(sprite.contents().name().getPath());
    }

    private SaplingBaseSprites() {}
}
