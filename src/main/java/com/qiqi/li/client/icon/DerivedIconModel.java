package com.qiqi.li.client.icon;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/**
 * 从物品的原版烘焙模型现场派生一个 {@code item/generated} 风格的平面图标。
 *
 * <p>动机：活树苗的基底（泥土/草方块/菌岩…）此前每个方块一个手写
 * {@code models/item/sapling_base_*.json}，内容只有一行差异 —— {@code layer0} 指向哪个纹理。
 * 那个选择恰好就是原版方块模型 {@code north} 面表达的东西（草方块 {@code #side}、
 * 泥土 {@code #all}、菌岩 {@code #side}），所以不必手抄，直接问原版模型要。
 *
 * <p>派生流程：
 * <ol>
 *   <li>按 {@code north → south → west → east → up → down} 取第一个不带 tint 的方块侧面
 *       （跳过草方块的 {@code grass_block_side_overlay}，它带 tintindex 0）</li>
 *   <li>都没有则退到 unculled 面（{@code item/generated} 类模型），再退到粒子图标</li>
 *   <li>用该精灵烘一个 16×16 单片，几何与 {@code ItemModelGenerator} 一致（z 7.5–8.5）</li>
 * </ol>
 *
 * <p><b>失败即回退</b>：精灵是 {@code missingno}（模组方块没做物品模型、或模型是
 * {@code builtin/entity}）时返回 null，调用方据此保留原版模型 —— 物品栏里不会出现紫黑格。
 */
final class DerivedIconModel {
    private static final FaceBakery BAKERY = new FaceBakery();
    /** 与 item/generated 相同的单片几何。 */
    private static final Vector3f FROM = new Vector3f(0.0F, 0.0F, 7.5F);
    private static final Vector3f TO = new Vector3f(16.0F, 16.0F, 8.5F);
    private static final BlockElementFace FACE = new BlockElementFace(null, BlockElementFace.NO_TINT,
        "#0", new BlockFaceUV(new float[]{0.0F, 0.0F, 16.0F, 16.0F}, 0));
    private static final Direction[] SIDES = {
        Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP, Direction.DOWN
    };

    @Nullable
    static BakedModel of(BakedModel source) {
        TextureAtlasSprite sprite = iconSprite(source);
        if (sprite == null || isMissing(sprite)) return null;
        BakedQuad quad = BAKERY.bakeQuad(FROM, TO, FACE, sprite, Direction.SOUTH,
            BlockModelRotation.X0_Y0, null, true);
        // unculled 单面：ItemRenderer 只读 getQuads(null, null, random)。
        return new SimpleBakedModel(List.of(quad), Map.of(), true, false, false,
            sprite, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
    }

    @Nullable
    private static TextureAtlasSprite iconSprite(BakedModel model) {
        RandomSource random = RandomSource.create(0L);
        for (Direction side : SIDES) {
            List<BakedQuad> quads = model.getQuads(null, side, random);
            for (BakedQuad quad : quads) {
                if (quad.getTintIndex() < 0) return quad.getSprite();
            }
            if (!quads.isEmpty()) return quads.get(0).getSprite();
        }
        List<BakedQuad> flat = model.getQuads(null, null, random);
        if (!flat.isEmpty()) return flat.get(0).getSprite();
        return model.getParticleIcon();
    }

    private static boolean isMissing(TextureAtlasSprite sprite) {
        return "missingno".equals(sprite.contents().name().getPath());
    }

    private DerivedIconModel() {}
}
