package com.qiqi.li.client.icon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import com.qiqi.li.client.render.LivingSugarCaneMarkDecorator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * 图标注册接线回归：进 spec 的物品不再吃默认白框，辨识方式必须显式挂在 spec 上。
 *
 * <p>本轮事故：甘蔗进 spec 后被排除默认装饰器，又未挂专属装饰器，非结构态丢活标记。
 * 本测试钉住甘蔗 / 仙人掌的现行接线口径；皮肤自带活辨识的条目不在机械断言范围。</p>
 */
@Isolated
class LivingIconWiringTest {

    @BeforeAll
    static void registerAll() {
        LivingIconRegistry.registerAll();
    }

    private static LivingIconSpec specOf(Item item) {
        List<LivingIconSpec> matches = new ArrayList<>();
        for (LivingIconSpec spec : LivingIconRegistry.getSpecs()) {
            if (spec.getItem() == item) {
                matches.add(spec);
            }
        }
        assertEquals(1, matches.size(), "同一物品只允许注册一个 spec: " + item);
        return matches.getFirst();
    }

    @Test
    @DisplayName("spec 物品无重复注册")
    void noDuplicateItemSpecs() {
        Set<Item> seen = new HashSet<>();
        for (LivingIconSpec spec : LivingIconRegistry.getSpecs()) {
            assertTrue(seen.add(spec.getItem()), "重复注册: " + spec.getItem());
        }
    }

    @Test
    @DisplayName("甘蔗：非结构态由白记装饰器承接辨识，结构态走预览变体")
    void caneWiring() {
        LivingIconSpec spec = specOf(Items.SUGAR_CANE);
        assertEquals(1, spec.getDecorators().size());
        assertInstanceOf(LivingSugarCaneMarkDecorator.class, spec.getDecorators().getFirst());
        assertEquals(1, spec.getVariants().size());
        assertEquals("preview", spec.getVariants().getFirst().getName());
        assertEquals(ResourceLocation.fromNamespaceAndPath("living_item", "item/sugar_cane_living"),
            spec.getVariants().getFirst().getModelId());
    }

    @Test
    @DisplayName("仙人掌：双态变体即专属图标，不挂白记装饰器")
    void cactusWiring() {
        LivingIconSpec spec = specOf(Items.CACTUS);
        assertTrue(spec.getDecorators().isEmpty());
        Set<String> names = spec.getVariants().stream()
            .map(v -> v.getName()).collect(Collectors.toSet());
        assertEquals(Set.of("side", "top"), names);
    }
}
