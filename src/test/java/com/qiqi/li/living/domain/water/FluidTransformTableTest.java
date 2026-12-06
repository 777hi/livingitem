package com.qiqi.li.living.domain.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.qiqi.li.living.api.LivingItemManager;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;

/**
 * 流体转化表 JSON 加载语义守卫（F4，2026-10-03）——
 * 三层来源 / 玩家覆盖与删除 / 坏值跳过 / 未知字段不崩 / 转化口径（等量替换 + 缩容等待 + 非活过滤）。
 *
 * <p>口径与 {@code InteractionRuleConfigTest} 一致（同构加载器）。</p>
 */
class FluidTransformTableTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        FluidTransformTable.init(tempDir);
    }

    private void writeUserFile(String json) throws Exception {
        Files.writeString(tempDir.resolve("living_item").resolve("fluid_transforms.json"), json);
    }

    // ── 1. 内置数据 ──────────────────────────────────────────

    @Test
    @DisplayName("内置 JSON 全部装载成功：16 色混凝土 + 空瓶→水瓶（**无桶条目**），物品/流体真实存在")
    void bundledTransformsLoad() {
        FluidTransformTable.load();

        int count = FluidTransformTable.entryCount();
        assertTrue(count >= 17, "内置转化应至少 17 条（16 混凝土 + 1 水瓶），实际 " + count);
        assertEquals(count, FluidTransformTable.bundledCount(),
            "无玩家文件时全部条目都应是内置的");

        // ⚠️ 2026-10-06 定稿：无「空桶→水桶」条目 —— 非活化物品不得从活化资产取物
        var water = Fluids.WATER.getFluidType();
        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.BUCKET)),
            "空桶不转化（催化剂语义：转化不产出「含该流体」的容器物品）");
        // 抽查：白/黑混凝土粉末 → 混凝土
        assertEquals(Items.WHITE_CONCRETE,
            FluidTransformTable.transform(water, new ItemStack(Items.WHITE_CONCRETE_POWDER)).getItem());
        assertEquals(Items.BLACK_CONCRETE,
            FluidTransformTable.transform(water, new ItemStack(Items.BLACK_CONCRETE_POWDER)).getItem());
    }

    // ── 2. 玩家差异 ──────────────────────────────────────────

    @Test
    @DisplayName("玩家文件：追加新条目 / 按 id 覆盖内置 / removed 删除")
    void userDelta_appendOverrideRemove() throws Exception {
        writeUserFile("""
            {
              "version": 1,
              "removed": ["water_black_concrete"],
              "transforms": [
                { "id": "water_white_concrete", "fluid": "minecraft:water",
                  "input": "minecraft:white_concrete_powder", "output": "minecraft:lava_bucket" },
                { "id": "water_dirt_to_grass", "fluid": "minecraft:water",
                  "input": "minecraft:dirt", "output": "minecraft:grass_block" }
              ]
            }""");
        FluidTransformTable.load();

        var water = Fluids.WATER.getFluidType();
        assertEquals(Items.LAVA_BUCKET,
            FluidTransformTable.transform(water, new ItemStack(Items.WHITE_CONCRETE_POWDER)).getItem(),
            "按 id 覆盖内置（白混凝土粉末→岩浆桶，仅为验证覆盖语义）");
        assertEquals(Items.GRASS_BLOCK,
            FluidTransformTable.transform(water, new ItemStack(Items.DIRT)).getItem(),
            "玩家追加条目生效");
        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.BLACK_CONCRETE_POWDER)),
            "removed 删除的内置条目不复活");
        assertEquals(17, FluidTransformTable.entryCount(),
            "16 内置生效（black_concrete 被 removed）+ 1 玩家追加");
        assertEquals(17, FluidTransformTable.bundledCount(),
            "bundled 集合含全部内置锚点（removed/覆盖后仍是锚点，同 InteractionRuleConfig 口径）");
    }

    @Test
    @DisplayName("玩家文件损坏：version 不识别 ⇒ 跳过整个文件（内置不受影响）")
    void brokenUserFile_skipped() throws Exception {
        writeUserFile("""
            {
              "version": 999,
              "transforms": [
                { "id": "x", "fluid": "minecraft:water", "input": "minecraft:dirt",
                  "output": "minecraft:grass_block" }
              ]
            }""");
        FluidTransformTable.load();

        assertEquals(FluidTransformTable.entryCount(), FluidTransformTable.bundledCount(),
            "坏文件整份跳过 ⇒ 只有内置条目");
        assertNull(FluidTransformTable.transform(Fluids.WATER.getFluidType(),
            new ItemStack(Items.DIRT)), "坏文件里的条目不生效");
    }

    // ── 3. 沉默即缺陷：坏条目跳过 ────────────────────────────

    @Test
    @DisplayName("坏条目跳过：未知字段 / 未知物品 / 缺字段，其余条目照常生效")
    void badEntries_skippedOthersSurvive() throws Exception {
        writeUserFile("""
            {
              "version": 1,
              "transforms": [
                { "id": "typo_field", "fluid": "minecraft:water", "inpt": "minecraft:dirt",
                  "output": "minecraft:grass_block" },
                { "id": "unknown_item", "fluid": "minecraft:water", "input": "minecraft:not_a_real_item",
                  "output": "minecraft:grass_block" },
                { "id": "unknown_fluid", "fluid": "minecraft:not_a_real_fluid",
                  "input": "minecraft:dirt", "output": "minecraft:grass_block" },
                { "id": "missing_field", "fluid": "minecraft:water", "input": "minecraft:dirt" },
                { "id": "water_good", "fluid": "minecraft:water", "input": "minecraft:dirt",
                  "output": "minecraft:grass_block" }
              ]
            }""");
        FluidTransformTable.load();

        assertEquals(1, FluidTransformTable.entryCount() - FluidTransformTable.bundledCount(),
            "5 条里只有 1 条好的生效");
        assertEquals(Items.GRASS_BLOCK,
            FluidTransformTable.transform(Fluids.WATER.getFluidType(),
                new ItemStack(Items.DIRT)).getItem());
    }

    // ── 4. 转化口径 ──────────────────────────────────────────

    @Test
    @DisplayName("缩容等待：整槽存量 > 产物最大堆叠 ⇒ 不转化（玩家条目 DIRT→末影珍珠，上限 16）")
    void transform_shrinkingStackStalls() throws Exception {
        writeUserFile("""
            {
              "version": 1,
              "transforms": [
                { "id": "water_dirt_to_pearl", "fluid": "minecraft:water",
                  "input": "minecraft:dirt", "output": "minecraft:ender_pearl" }
              ]
            }""");
        FluidTransformTable.load();
        var water = Fluids.WATER.getFluidType();

        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.DIRT, 64)),
            "64 个 DIRT 超过末影珍珠上限 16 ⇒ 整槽无法等量替换 ⇒ 等待拆分");
        var ok = FluidTransformTable.transform(water, new ItemStack(Items.DIRT, 16));
        assertEquals(Items.ENDER_PEARL, ok.getItem());
        assertEquals(16, ok.getCount(), "等量替换（缩容规则属表侧，引擎不重复实现）");
    }

    @Test
    @DisplayName("活物品不转化；非转化表的物品返回 null；等比转化不受缩容限制（混凝土 64→64）")
    void transform_livingFilteredAndRatioKept() {
        FluidTransformTable.load();
        var water = Fluids.WATER.getFluidType();

        ItemStack livingBucket = new ItemStack(Items.BUCKET);
        LivingItemManager.setLiving(livingBucket, true);
        assertNull(FluidTransformTable.transform(water, livingBucket), "活物品不转化（挤没在先，防御在后）");

        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.DIRT)), "表外物品不转化");
        assertNull(FluidTransformTable.transform(Fluids.LAVA.getFluidType(), new ItemStack(Items.BUCKET)),
            "岩浆无转化条目：空桶在岩浆源格走**焚毁**，不是变岩浆桶（转化是活水源的机制三）");

        var big = FluidTransformTable.transform(water, new ItemStack(Items.WHITE_CONCRETE_POWDER, 64));
        assertEquals(64, big.getCount(), "等比转化（64 ≤ 64 堆叠上限）整槽通过");
    }

    // ── 5. output_potion（2026-10-11）────────────────────────

    @Test
    @DisplayName("output_potion：空瓶→水瓶（带「水」内容，非 EMPTY）；一叠不转化；未知药水跳过整条")
    void outputPotion() throws Exception {
        FluidTransformTable.load();
        var water = Fluids.WATER.getFluidType();

        ItemStack bottle = FluidTransformTable.transform(water, new ItemStack(Items.GLASS_BOTTLE));
        assertNotNull(bottle, "空瓶 ×1 应转化为水瓶");
        assertEquals(Items.POTION, bottle.getItem());
        assertEquals(Potions.WATER,
            bottle.get(DataComponents.POTION_CONTENTS).potion().orElseThrow(),
            "内容必须是「水」—— 只写 output: minecraft:potion 会得到 PotionContents.EMPTY（不可合成的药水）");

        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.GLASS_BOTTLE, 2)),
            "空瓶 ×2 超过药水堆叠上限 1 ⇒ 缩容等待（只有单个才泡）");

        writeUserFile("""
            {
              "version": 1,
              "transforms": [
                { "id": "bad_potion", "fluid": "minecraft:water", "input": "minecraft:dirt",
                  "output": "minecraft:potion", "output_potion": "minecraft:not_a_real_potion" }
              ]
            }""");
        FluidTransformTable.load();
        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.DIRT)),
            "引用未知药水的条目整条跳过（不产出错东西）");
    }

    @Test
    @DisplayName("output_potion 的 output 必须是药水类物品（ItemStack.set 不校验支持性，装载期拦掉）")
    void outputPotion_outputMustSupportComponent() throws Exception {
        FluidTransformTable.load();
        var water = Fluids.WATER.getFluidType();

        // dirt 不声明 POTION_CONTENTS ⇒ 整条跳过（否则会产出「带药水 tooltip 的怪栈」）
        writeUserFile("""
            {
              "version": 1,
              "transforms": [
                { "id": "potion_on_dirt", "fluid": "minecraft:water", "input": "minecraft:dirt",
                  "output": "minecraft:dirt", "output_potion": "minecraft:water" }
              ]
            }""");
        FluidTransformTable.load();
        assertNull(FluidTransformTable.transform(water, new ItemStack(Items.DIRT)),
            "output 不支持药水内容 ⇒ 条目被跳过，dirt 不转化");
        assertEquals(0, FluidTransformTable.entryCount() - FluidTransformTable.bundledCount(),
            "坏条目不占位（生效条目仍是纯内置）");

        // 合法形态（output = 药水类物品）仍照常生效
        writeUserFile("""
            {
              "version": 1,
              "transforms": [
                { "id": "potion_ok", "fluid": "minecraft:water", "input": "minecraft:dirt",
                  "output": "minecraft:potion", "output_potion": "minecraft:water" }
              ]
            }""");
        FluidTransformTable.load();
        var out = FluidTransformTable.transform(water, new ItemStack(Items.DIRT));
        assertNotNull(out, "output 为药水类物品 ⇒ 条目生效");
        assertEquals(Potions.WATER, out.get(DataComponents.POTION_CONTENTS).potion().orElseThrow());
    }
}
