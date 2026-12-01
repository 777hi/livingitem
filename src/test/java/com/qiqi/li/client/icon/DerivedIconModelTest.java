package com.qiqi.li.client.icon;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/**
 * {@link DerivedIconModel} 的渲染契约。
 *
 * <p>2026-12-01 实机事故：打开装着「已种植基底」的箱子直接崩溃。崩溃报告只写
 * {@code NullPointerException: Rendering item}，真实栈藏在 {@code debug.log} ——
 * {@code ItemRenderer#renderModelLists} 会<b>逐个方向</b>取 {@code getQuads(state, dir, random)}
 * 并立刻 {@code quads.isEmpty()}，而 {@code SimpleBakedModel} 对未登记的方向返回 {@code null}。
 * 派生模型当时只交了 unculled 单面、侧面表是空 {@code Map} ⇒ 六个方向全是 {@code null}。</p>
 */
class DerivedIconModelTest {

    @Test
    void everyDirectionAnswersNonNullQuads() {
        TextureAtlasSprite sprite = mock(TextureAtlasSprite.class);
        SpriteContents contents = mock(SpriteContents.class);
        when(sprite.contents()).thenReturn(contents);
        when(contents.name()).thenReturn(ResourceLocation.withDefaultNamespace("block/dirt"));

        BakedQuad side = mock(BakedQuad.class);
        when(side.getTintIndex()).thenReturn(-1);
        when(side.getSprite()).thenReturn(sprite);

        BakedModel source = mock(BakedModel.class);
        when(source.getQuads(isNull(), eq(Direction.NORTH), any())).thenReturn(List.of(side));

        BakedModel derived = DerivedIconModel.of(source);
        assertNotNull(derived, "精灵可用时应派生成功");

        for (Direction direction : Direction.values()) {
            assertNotNull(derived.getQuads(null, direction, RandomSource.create(0)),
                "方向 " + direction + " 必须回空表而不是 null（renderModelLists 直接解引用）");
        }
        assertFalse(derived.getQuads(null, null, RandomSource.create(0)).isEmpty());
        assertNotNull(derived.getParticleIcon());
        assertFalse(derived.isGui3d(), "平面图标不该按 3D 物品抬升");
    }
}
