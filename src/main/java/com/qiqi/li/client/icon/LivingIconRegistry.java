package com.qiqi.li.client.icon;
import com.qiqi.li.living.domain.redstone.LivingRedstoneTorchData;
import com.qiqi.li.living.domain.redstone.LivingRedstoneLampData;
import com.qiqi.li.living.domain.redstone.LivingLeverData;
import com.qiqi.li.living.domain.redstone.LivingCopperBulbData;
import com.qiqi.li.living.domain.power.LivingWaxedBulbData;
import com.qiqi.li.living.domain.piston.LivingPistonData;
import com.qiqi.li.living.domain.redstone.LivingObserverData;

import com.qiqi.li.LivingItem;
import com.qiqi.li.client.render.LivingBrewingStandDecorator;
import com.qiqi.li.client.render.LivingChiseledCopperDecorator;
import com.qiqi.li.client.render.LivingDefaultDecorator;
import com.qiqi.li.client.render.LivingFarmlandSeedDecorator;
import com.qiqi.li.client.render.LivingHopperDecorator;
import com.qiqi.li.client.render.LivingMapIconDecorator;
import com.qiqi.li.client.render.LivingRedstoneDecorator;
import com.qiqi.li.client.render.LivingSaplingSeedDecorator;
import com.qiqi.li.living.compat.create.CreateCompat;
import com.qiqi.li.living.domain.redstone.LivingComparatorData;
import com.qiqi.li.living.domain.redstone.LivingRepeaterData;
import com.qiqi.li.living.domain.sapling.LivingSaplingFunction;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 活物品图标注册中心，统一管理所有活物品的图标配置和模型注入。
 *
 * <p>图标系统分两层：
 * <ul>
 *   <li>模型替换层：有专门图标的活物品（漏斗、熔炉等）通过 LivingIconSpec 替换原版模型</li>
 *   <li>装饰器叠加层：所有物品通过 LivingDefaultDecorator 叠加 living.png 标记，
 *       已有专门图标的物品除外</li>
 * </ul>
 *
 * <p>注册示例：
 * <pre>
 * register(LivingIconSpec.builder(Items.FURNACE)
 *     .addLocalVariant("idle", "item/furnace_idle", stack -> !isBurning(stack))
 *     .addLocalVariant("active", "item/furnace_active", stack -> isBurning(stack))
 *     .build());
 * </pre>
 */
public final class LivingIconRegistry {

    private static final List<LivingIconSpec> SPECS = new ArrayList<>();

    private static final LivingDefaultDecorator DEFAULT_DECORATOR = new LivingDefaultDecorator();
    private static final LivingSaplingSeedDecorator SAPLING_SEED_DECORATOR = new LivingSaplingSeedDecorator();

    /**
     * 活酿造台燃料条颜色 —— 取烈焰棒纹理（{@code assets/minecraft/textures/item/blaze_rod.png}）
     * 的色相并提亮：细条画在浅灰槽位上，忠实平均色 {@code #C4861A} 偏暗会糊，
     * 原版耐久条用的也是高亮全饱和色 ⇒ 取亮部 {@code #F8A820}。
     */
    private static final int BREWING_FUEL_BAR_COLOR = 0xFFF8A820;

    private LivingIconRegistry() {}

    /**
     * 注册所有活物品的图标配置。
     *
     * <p>在此方法中声明式地添加每种活物品的图标需求。
     * 每次添加新的活物品类型时，只需在此方法中追加配置即可。
     */
    public static void registerAll() {
        register(obsidianSpec());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.HOPPER)
            .addLocalVariant("base", "item/hopper_living", stack -> true)
            .decorator(new LivingHopperDecorator())
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.FURNACE)
            .addLocalVariant("idle", "item/furnace_idle",
                stack -> !com.qiqi.li.living.domain.furnace.LivingFurnaceFunction.isBurning(stack))
            .addLocalVariant("active", "item/furnace_active",
                stack -> com.qiqi.li.living.domain.furnace.LivingFurnaceFunction.isBurning(stack))
            .build());

        // 活酿造台（2026-10-12 反馈层 / 2026-10-13 双装饰器）：原版物品图标 + living 标记
        // （layer1 烘进模型，保留此前默认装饰器给的「活」识别度；进 spec 后不再吃 DEFAULT_DECORATOR）。
        // 两个装饰器（NeoForge 原生支持一物品多装饰器）：
        //   ① 燃料条 —— 原版耐久条同款几何（左下 13×2），颜色取烈焰棒提亮色，剩几次一目了然；
        //   ② 白幕   —— 酿造中图标底部往上消退的纯白覆盖层，复刻原版物品冷却语言（末影珍珠同款）。
        // z 已分层（条 190 < 白幕 200）⇒ 播放中白幕盖在条上（白幕是「进行中」横幅）。
        register(LivingIconSpec.builder(net.minecraft.world.item.Items.BREWING_STAND)
            .addLocalVariant("base", "item/brewing_stand", stack -> true)
            .decorator(new com.qiqi.li.client.render.ProgressBarDecorator(stack -> {
                if (!com.qiqi.li.living.api.LivingItemManager.isLivingItem(stack)) return null;
                int fuel = com.qiqi.li.living.domain.brewing.LivingBrewingStandData.of(stack).fuel();
                if (fuel <= 0) return null;   // 「有货才画」（与耐久条「有损才画」互补）
                return com.qiqi.li.client.render.ProgressBarDecorator.Bar.horizontal(
                    fuel / (float) com.qiqi.li.living.domain.brewing.BrewingBatchLogic.FUEL_USES,
                    BREWING_FUEL_BAR_COLOR);
            }))
            .decorator(new LivingBrewingStandDecorator())
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.TNT)
            .addLocalVariant("lit", "item/tnt_lit",
                stack -> {
                    int timer = com.qiqi.li.living.domain.tnt.LivingTntFunction.getFuseTimer(stack);
                    return timer > 0 && timer % 10 == 0;
                })
            .addLocalVariant("idle", "item/tnt_idle", stack -> true)
            .build());

        DirectionalSpecs.create().forEach(LivingIconRegistry::register);

        // ⚠️ 3D 方案（2026-09-22 定稿）：走原版 builtin/entity（ChestRenderer），
        //    GUI 下显示**正面视角**（rotation [0,0,0]）、scale 1.0（箱体本身 14 单位 = 14px）。
        //    依据：ChestRenderer 物品渲染分支强制 FACING=SOUTH（无 Y 旋转），锁扣在 +Z 面
        //    ⇒ 正面天然朝相机；箱体 addBox(1,0,1,14,10,14) 宽 14 ⇒ scale 1 = 14px，
        //    与 16×16 图标内容观感一致。translation [0,1,0] 用于垂直居中（箱体高 14，上移 1px）。
        //    专属模型会使物品进入 dedicatedItems，本来就不会再挂默认活物品标记
        //    （`living.png` 叠加）—— 3D 箱子自身已足够辨识「活」，无需额外标记。
        register(LivingIconSpec.builder(net.minecraft.world.item.Items.CHEST)
            .addLocalVariant("base", "item/chest_3d", stack -> true)
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.REDSTONE_LAMP)
            .addLocalVariant("on", "item/redstone_lamp_on",
                stack -> LivingRedstoneLampData.of(stack).lit())
            .addLocalVariant("off", "item/redstone_lamp", stack -> true)
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.LEVER)
            .addLocalVariant("off", "item/lever",
                stack -> !LivingLeverData.of(stack).powered())
            .addLocalVariant("on", "item/lever_on",
                stack -> LivingLeverData.of(stack).powered())
            .build());

// ⚠️ 3D 方案（2026-09-22 定稿）：同箱子 —— BEWLR 持有 EnderChestBlockEntity，
        //    复用 ChestRenderer；物品渲染（无 level）统一 FACING=SOUTH ⇒ 同为正面视角。
        //    3D 末影箱自身已足够辨识「活」，不再叠加默认标记。
        register(LivingIconSpec.builder(net.minecraft.world.item.Items.ENDER_CHEST)
            .addLocalVariant("base", "item/ender_3d", stack -> true)
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.FILLED_MAP)
            .addLocalVariant("base", "item/living_map", stack -> true)
            .decorator(new LivingMapIconDecorator())
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.REDSTONE)
            .addLocalVariant("base", "item/redstone_dust", stack -> true)
            .decorator(new LivingRedstoneDecorator())
            .build());

        register(LivingIconSpec.builder(net.minecraft.world.item.Items.REDSTONE_BLOCK)
            .addLocalVariant("base", "item/redstone_block", stack -> true)
            .build());

        // 活耕地：复用原版耕地顶面纹理（干/湿两态——湿润变体引用原版 farmland_moist，
        // 零新 PNG；湿标志由 tick 翻转写入 LIVING_FARMLAND_MOIST 组件）
        // 装饰器：种子图标叠加（已种植时画所种作物的种子物品图标）。
        // 走 IItemDecorator 而非容器 Mixin——装饰器在快捷栏/容器 GUI/创造物品栏都会被调用，
        // 一份代码全覆盖（2026-09-16 从 AbstractContainerScreenMixin 迁入）。
        register(LivingIconSpec.builder(net.minecraft.world.item.Items.FARMLAND)
            .addLocalVariant("moist", "item/farmland_living_moist",
                stack -> com.qiqi.li.living.domain.farmland.FarmlandComponents.isMoist(stack))
            .addLocalVariant("dry", "item/farmland_living", stack -> true)
            .decorator(new LivingFarmlandSeedDecorator())
            .build());

        // 活树苗基底（2026-12-01）：已种植时换成平面顶面纹理图标（与活耕地同款风格、
        // 零新 PNG），一眼区别于原版 3D 方块；未种植时不设匹配变体 ⇒ 走 fallback 原版模型
        // + 默认活标记。种植物全尺寸图标仍由 SAPLING_SEED_DECORATOR 叠加。
        registerSaplingBaseIcons();

        registerCopperIcons();

        if (CreateCompat.isLoaded()) {
            try {
                Item waterWheelItem = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "water_wheel"));
                if (waterWheelItem != net.minecraft.world.item.Items.AIR) {
                    register(LivingIconSpec.builder(waterWheelItem)
                        .addLocalVariant("base", "item/water_wheel", stack -> true)
                        .rotating()
                        .build());
                    LivingItem.LOGGER.info("已注册活水车旋转图标");
                }
            } catch (Exception e) {
                LivingItem.LOGGER.warn("注册活水车图标失败: {}", e.getMessage());
            }
        }
    }

    /** 纯方向配置；不初始化外层注册中心，不创建装饰器或查询可选模组。 */
    static final class DirectionalSpecs {
        private DirectionalSpecs() {}

        static List<LivingIconSpec> create() {
            return List.of(
                // 普通/粘性活塞共用机身剖面；板/杆由 LivingPistonOverlay 绘制。
                LivingIconSpec.builder(net.minecraft.world.item.Items.PISTON)
                    .addLocalVariant("base", "item/living_piston", stack -> true)
                    .directional(stack -> LivingPistonData.of(stack).direction())
                    .build(),
                LivingIconSpec.builder(net.minecraft.world.item.Items.STICKY_PISTON)
                    .addLocalVariant("base", "item/living_piston", stack -> true)
                    .directional(stack -> LivingPistonData.of(stack).direction())
                    .build(),
                LivingIconSpec.builder(net.minecraft.world.item.Items.REDSTONE_TORCH)
                    .addLocalVariant("on", "item/redstone_torch",
                        stack -> LivingRedstoneTorchData.of(stack).isLit())
                    .addLocalVariant("off", "item/redstone_torch_off", stack -> true)
                    .directional(stack -> LivingRedstoneTorchData.of(stack).direction())
                    .build(),
                LivingIconSpec.builder(net.minecraft.world.item.Items.OBSERVER)
                    .addLocalVariant("base", "item/observer", stack -> true)
                    .directional(stack -> LivingObserverData.of(stack).direction())
                    .build(),
                LivingIconSpec.builder(net.minecraft.world.item.Items.REPEATER)
                    .addLocalVariant("1tick", "item/repeater_1tick",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 1 && !d.powered();
                        })
                    .addLocalVariant("1tick_on", "item/repeater_1tick_on",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 1 && d.powered();
                        })
                    .addLocalVariant("2tick", "item/repeater_2tick",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 2 && !d.powered();
                        })
                    .addLocalVariant("2tick_on", "item/repeater_2tick_on",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 2 && d.powered();
                        })
                    .addLocalVariant("3tick", "item/repeater_3tick",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 3 && !d.powered();
                        })
                    .addLocalVariant("3tick_on", "item/repeater_3tick_on",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 3 && d.powered();
                        })
                    .addLocalVariant("4tick", "item/repeater_4tick",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 4 && !d.powered();
                        })
                    .addLocalVariant("4tick_on", "item/repeater_4tick_on",
                        stack -> {
                            LivingRepeaterData d = LivingRepeaterData.of(stack);
                            return d.delay() == 4 && d.powered();
                        })
                    .directional(stack -> LivingRepeaterData.of(stack).direction())
                    .guiScale(1.0f)
                    .build(),
                LivingIconSpec.builder(net.minecraft.world.item.Items.COMPARATOR)
                    .addLocalVariant("compare", "item/comparator_compare",
                        stack -> {
                            LivingComparatorData d = LivingComparatorData.of(stack);
                            return !d.subtractMode() && !d.powered();
                        })
                    .addLocalVariant("compare_on", "item/comparator_compare_on",
                        stack -> {
                            LivingComparatorData d = LivingComparatorData.of(stack);
                            return !d.subtractMode() && d.powered();
                        })
                    .addLocalVariant("subtract", "item/comparator_subtract",
                        stack -> {
                            LivingComparatorData d = LivingComparatorData.of(stack);
                            return d.subtractMode() && !d.powered();
                        })
                    .addLocalVariant("subtract_on", "item/comparator_subtract_on",
                        stack -> {
                            LivingComparatorData d = LivingComparatorData.of(stack);
                            return d.subtractMode() && d.powered();
                        })
                    .directional(stack -> LivingComparatorData.of(stack).direction())
                    .guiScale(1.0f)
                    .build());
        }
    }

    private static void registerCopperIcons() {
        registerCopperBlock(net.minecraft.world.item.Items.COPPER_BLOCK, "item/copper_block");
        registerCopperBlock(net.minecraft.world.item.Items.EXPOSED_COPPER, "item/exposed_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WEATHERED_COPPER, "item/weathered_copper");
        registerCopperBlock(net.minecraft.world.item.Items.OXIDIZED_COPPER, "item/oxidized_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_COPPER_BLOCK, "item/waxed_copper_block");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_EXPOSED_COPPER, "item/waxed_exposed_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_WEATHERED_COPPER, "item/waxed_weathered_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_OXIDIZED_COPPER, "item/waxed_oxidized_copper");

        registerChiseledCopper(net.minecraft.world.item.Items.CHISELED_COPPER, "item/chiseled_copper");
        registerChiseledCopper(net.minecraft.world.item.Items.EXPOSED_CHISELED_COPPER, "item/exposed_chiseled_copper");
        registerChiseledCopper(net.minecraft.world.item.Items.WEATHERED_CHISELED_COPPER, "item/weathered_chiseled_copper");
        registerChiseledCopper(net.minecraft.world.item.Items.OXIDIZED_CHISELED_COPPER, "item/oxidized_chiseled_copper");
        registerWaxedChiseledCopper(net.minecraft.world.item.Items.WAXED_CHISELED_COPPER, "item/waxed_chiseled_copper");
        registerWaxedChiseledCopper(net.minecraft.world.item.Items.WAXED_EXPOSED_CHISELED_COPPER, "item/waxed_exposed_chiseled_copper");
        registerWaxedChiseledCopper(net.minecraft.world.item.Items.WAXED_WEATHERED_CHISELED_COPPER, "item/waxed_weathered_chiseled_copper");
        registerWaxedChiseledCopper(net.minecraft.world.item.Items.WAXED_OXIDIZED_CHISELED_COPPER, "item/waxed_oxidized_chiseled_copper");

        registerCopperBlock(net.minecraft.world.item.Items.CUT_COPPER, "item/cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.EXPOSED_CUT_COPPER, "item/exposed_cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WEATHERED_CUT_COPPER, "item/weathered_cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.OXIDIZED_CUT_COPPER, "item/oxidized_cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_CUT_COPPER, "item/waxed_cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_EXPOSED_CUT_COPPER, "item/waxed_exposed_cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_WEATHERED_CUT_COPPER, "item/waxed_weathered_cut_copper");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_OXIDIZED_CUT_COPPER, "item/waxed_oxidized_cut_copper");

        registerCopperBlock(net.minecraft.world.item.Items.COPPER_GRATE, "item/copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.EXPOSED_COPPER_GRATE, "item/exposed_copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.WEATHERED_COPPER_GRATE, "item/weathered_copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.OXIDIZED_COPPER_GRATE, "item/oxidized_copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_COPPER_GRATE, "item/waxed_copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_EXPOSED_COPPER_GRATE, "item/waxed_exposed_copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_WEATHERED_COPPER_GRATE, "item/waxed_weathered_copper_grate");
        registerCopperBlock(net.minecraft.world.item.Items.WAXED_OXIDIZED_COPPER_GRATE, "item/waxed_oxidized_copper_grate");

        registerCopperBulb(net.minecraft.world.item.Items.COPPER_BULB, "item/copper_bulb", "item/copper_bulb_lit");
        registerCopperBulb(net.minecraft.world.item.Items.EXPOSED_COPPER_BULB, "item/exposed_copper_bulb", "item/exposed_copper_bulb_lit");
        registerCopperBulb(net.minecraft.world.item.Items.WEATHERED_COPPER_BULB, "item/weathered_copper_bulb", "item/weathered_copper_bulb_lit");
        registerCopperBulb(net.minecraft.world.item.Items.OXIDIZED_COPPER_BULB, "item/oxidized_copper_bulb", "item/oxidized_copper_bulb_lit");
        registerWaxedCopperBulb(net.minecraft.world.item.Items.WAXED_COPPER_BULB, "item/waxed_copper_bulb", "item/waxed_copper_bulb_lit");
        registerWaxedCopperBulb(net.minecraft.world.item.Items.WAXED_EXPOSED_COPPER_BULB, "item/waxed_exposed_copper_bulb", "item/waxed_exposed_copper_bulb_lit");
        registerWaxedCopperBulb(net.minecraft.world.item.Items.WAXED_WEATHERED_COPPER_BULB, "item/waxed_weathered_copper_bulb", "item/waxed_weathered_copper_bulb_lit");
        registerWaxedCopperBulb(net.minecraft.world.item.Items.WAXED_OXIDIZED_COPPER_BULB, "item/waxed_oxidized_copper_bulb", "item/waxed_oxidized_copper_bulb_lit");

        // 活海绵（设计稿 §7 铜灯模式，2026-11-02）：双态变体引用原版纹理（两个三行 JSON
        // parent 到 minecraft:block/sponge / wet_sponge —— 不随包分发纹理、跟随玩家材质包）；
        // 不叠任何标记层 —— 「活」的辨识靠状态发生的时刻（原版海绵永远不会在物品栏里自己变湿）；
        // 干态与原版海绵静态同形（铜灯 unlit 同款代价），靠 tooltip 组件量辨识。
        // 流体叠加只在湿态出现（全幅、只表种类，量在 tooltip）。
        register(LivingIconSpec.builder(net.minecraft.world.item.Items.SPONGE)
            .addLocalVariant("wet", "item/sponge_living_wet",
                stack -> com.qiqi.li.living.domain.sponge.LivingSpongeData.of(stack).isWet())
            .addLocalVariant("dry", "item/sponge_living_dry", stack -> true)
            .decorator(new com.qiqi.li.client.render.LivingSpongeFluidDecorator())
            .build());
    }

    private static void registerCopperBulb(Item item, String textureOff, String textureOn) {
        register(LivingIconSpec.builder(item)
            .addLocalVariant("lit", textureOn,
                stack -> LivingCopperBulbData.of(stack).isLit())
            .addLocalVariant("unlit", textureOff, stack -> true)
            .build());
    }

    /** 涂蜡铜灯（电力层）：有电量 → 点亮图标 */
    private static void registerWaxedCopperBulb(Item item, String textureOff, String textureOn) {
        register(LivingIconSpec.builder(item)
            .addLocalVariant("lit", textureOn,
                stack -> LivingWaxedBulbData.of(stack).chargeMilliFe() > 0)
            .addLocalVariant("unlit", textureOff, stack -> true)
            .build());
    }

    static LivingIconSpec obsidianSpec() {
        return LivingIconSpec.builder(net.minecraft.world.item.Items.OBSIDIAN)
            .addLocalVariant("base", "item/obsidian", stack -> true)
            .build();
    }

    private static void registerCopperBlock(Item item, String texture) {
        register(LivingIconSpec.builder(item).addLocalVariant("base", texture, stack -> true).build());
    }

    private static void registerChiseledCopper(Item item, String texture) {
        register(LivingIconSpec.builder(item)
            .addLocalVariant("base", texture, stack -> true)
            .decorator(new LivingChiseledCopperDecorator())
            .build());
    }

    /** 涂蜡雕文（电力层移相器）：叠加输入方向箭头（v19.1，只感应输入方向） */
    private static void registerWaxedChiseledCopper(Item item, String texture) {
        register(LivingIconSpec.builder(item)
            .addLocalVariant("base", texture, stack -> true)
            .decorator(new com.qiqi.li.client.render.LivingWaxedChiseledDecorator())
            .build());
    }

    /**
     * 活树苗基底：已种植 → 平面侧面纹理（自辨为活）；未种植 → 原版模型 + 活标记。
     *
     * <p>图标不再逐方块写 JSON，由 {@link DerivedIconModel} 从方块物品的原版模型现场派生
     * （草方块/菌丝/菌岩取 {@code #side}，泥土/泥取 {@code #all}，与原手写模型逐像素一致）。
     * 派生失败（缺模型 / builtin/entity）时 {@link VariantModelStore} 取不到模型，
     * resolve 回退原版模型 ⇒ 只丢平面图标，不出紫黑格。
     *
     * <p>注册范围是 {@link LivingSaplingFunction#iconBases()} 的 13 项原版基底，**不含标签扩展**
     * —— 本方法在 mod 构造期跑，此时模组物品未注册、方块标签未绑定，标签判定只会得到空集。
     * 模组基底能活化、能种，但图标沿用原版模型 + 活标记（显示边界，见 tech 文档图标口径）。
     *
     * <p>**跳过已有 spec 的物品** —— 活耕地本身也在基底集合里（原版 {@code BushBlock.mayPlaceOn}
     * 认耕地），它的润/干两态图标先注册；再注册一份会以「后者覆盖前者」的方式把耕地图标换成
     * 泥土平面（{@code injectModel} 直接 put 原版模型位），这是 2026-12-01 引入派生图标时踩到的重入。
     */
    private static void registerSaplingBaseIcons() {
        Set<net.minecraft.world.item.Item> taken = new HashSet<>();
        for (LivingIconSpec spec : SPECS) {
            taken.add(spec.getItem());
        }
        int count = 0;
        // 遍历原版基底集合而不是整张物品表：本方法在 mod 构造期跑，模组物品尚未注册、
        // 方块标签也未绑定 —— 问 isBase 只能得到「空集 + 原版兜底」，不如直接枚举。
        for (net.minecraft.world.level.block.Block block : LivingSaplingFunction.iconBases()) {
            net.minecraft.world.item.Item item = block.asItem();
            if (item == net.minecraft.world.item.Items.AIR || taken.contains(item)) continue;
            registerSaplingBase(item);
            count++;
        }
        LivingItem.LOGGER.info("已注册 {} 个活树苗基底图标（派生模式）", count);
    }

    private static void registerSaplingBase(net.minecraft.world.item.Item item) {
        register(LivingIconSpec.builder(item)
            .addDerivedVariant("planted", stack -> LivingSaplingFunction.hasPlant(stack))
            // 进 spec 会脱离默认装饰器：未种植时按状态补回活标记，已种植时平面图标自辨为活。
            .decorator((graphics, font, stack, x, y) -> {
                if (LivingSaplingFunction.hasPlant(stack)) return false;
                return DEFAULT_DECORATOR.render(graphics, font, stack, x, y);
            })
            .build());
    }

    /** 注册一个图标配置 */
    public static void register(LivingIconSpec spec) {
        SPECS.add(spec);
    }

    /** 获取所有已注册的图标配置 */
    public static List<LivingIconSpec> getSpecs() {
        return List.copyOf(SPECS);
    }

    /**
     * 处理 ModelEvent.RegisterAdditional 事件，注册所有变体的独立模型。
     */
    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        int registered = 0;
        for (LivingIconSpec spec : SPECS) {
            if (spec.isRotating()) continue;
            for (LivingIconSpec.Variant variant : spec.getVariants()) {
                if (variant.isDerived()) continue; // 派生变体没有资源模型，烘焙期现场生成
                event.register(createVariantModelLocation(variant));
                registered++;
            }
        }
        LivingItem.LOGGER.info("已注册 {} 个活物品变体模型", registered);
    }

    /**
     * 处理 ModelEvent.ModifyBakingResult 事件，注入模型包装器。
     *
     * <p>仅为有专门图标的活物品注入模型包装器，不处理默认标记。
     * 默认标记通过 {@link LivingDefaultDecorator} 在渲染时叠加。
     */
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        for (LivingIconSpec spec : SPECS) {
            injectModel(event, spec);
        }
        if (net.neoforged.fml.ModList.get().isLoaded("touhou_little_maid")) {
            ModelResourceLocation soulSlab = ModelResourceLocation.inventory(
                ResourceLocation.fromNamespaceAndPath("touhou_little_maid", "smart_slab_has_maid"));
            BakedModel model = event.getModels().get(soulSlab);
            if (model != null) {
                event.getModels().put(soulSlab,
                    new com.qiqi.li.client.render.tlm.SoulSlabGuiModelWrapper(model));
            } else {
                LivingItem.LOGGER.warn("活魂符原模型未找到，GUI 透明模型接线已跳过");
            }
        }
    }

    /**
     * 处理 RegisterItemDecorationsEvent 事件，注册 ItemDecorator 叠加层。
     *
     * <p>分两部分：
     * <ol>
     *   <li>为有专门装饰器的活物品注册其专属装饰器（如漏斗箭头、地图缩略图）</li>
     *   <li>为所有没有专门图标的物品注册默认活物品标记装饰器</li>
     * </ol>
     */
    public static void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
        Set<Item> dedicatedItems = new HashSet<>();
        for (LivingIconSpec spec : SPECS) {
            dedicatedItems.add(spec.getItem());
            for (var decorator : spec.getDecorators()) {
                event.register(spec.getItem(), decorator);
            }
        }

        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (!dedicatedItems.contains(item)) {
                event.register(item, DEFAULT_DECORATOR);
            }
            if (LivingSaplingFunction.isBase(item)) {
                event.register(item, SAPLING_SEED_DECORATOR);
            }
        }

        LivingItem.LOGGER.info("已为 {} 个物品注册默认活物品标记装饰器 (排除 {} 个有专门图标的物品)",
            net.minecraft.core.registries.BuiltInRegistries.ITEM.size() - dedicatedItems.size(), dedicatedItems.size());
    }

    /**
     * 为单个图标配置注入模型包装器。
     */
    private static void injectModel(ModelEvent.ModifyBakingResult event, LivingIconSpec spec) {
        ModelResourceLocation vanillaLoc = createInventoryModelLocation(spec.getItem());
        BakedModel vanillaModel = event.getModels().get(vanillaLoc);

        if (vanillaModel == null) {
            LivingItem.LOGGER.warn("活物品 {} 的原版模型未找到", spec.getItem());
            return;
        }

        if (!spec.isRotating()) {
            for (LivingIconSpec.Variant variant : spec.getVariants()) {
                if (variant.isDerived()) {
                    BakedModel derived = DerivedIconModel.of(vanillaModel);
                    if (derived == null) {
                        LivingItem.LOGGER.warn("活物品 {} 变体 {} 无法派生图标（缺模型/纹理），回退原版模型",
                            spec.getItem(), variant.getName());
                        VariantModelStore.remove(spec.getItem(), variant);
                    } else {
                        VariantModelStore.put(spec.getItem(), variant, derived);
                    }
                    continue;
                }

                ModelResourceLocation variantLoc = createVariantModelLocation(variant);
                BakedModel variantModel = event.getModels().get(variantLoc);

                if (variantModel == null) {
                    LivingItem.LOGGER.warn("活物品 {} 变体 {} 的模型未找到", spec.getItem(), variant.getName());
                    // ⚠️ 缺失 = 从 STORE 移除（2026-10-27 审查 P3-1）：曾 continue 留旧条目
                    //    ⇒ 资源重载后 resolve 命中上一次的陈旧模型（其精灵已释放）⇒ 缺纹理
                    VariantModelStore.remove(spec.getItem(), variant);
                    continue;
                }

                VariantModelStore.put(spec.getItem(), variant, variantModel);
            }
        }

        event.getModels().put(vanillaLoc, new GenericLivingModelWrapper(vanillaModel, spec));
        LivingItem.LOGGER.info("已注入活物品 {} 的模型覆盖{}",
            spec.getItem(), spec.isRotating() ? " (旋转模式)" : " (" + spec.getVariants().size() + " 个变体)");
    }

    /**
     * 为原版物品创建 inventory 变体的模型定位器。
     * 例如 Items.HOPPER → minecraft:item/hopper#inventory
     */
    private static ModelResourceLocation createInventoryModelLocation(Item item) {
        ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        return ModelResourceLocation.inventory(itemId);
    }

    /** 完整模型 ID → standalone 定位器，保留其命名空间。 */
    private static ModelResourceLocation createVariantModelLocation(LivingIconSpec.Variant variant) {
        return ModelResourceLocation.standalone(variant.getModelId());
    }

    /**
     * 变体模型的临时存储。
     *
     * <p>在 onModifyBakingResult 中，我们拿到烘焙后的变体模型并存入此处，
     * 供 GenericLivingItemOverrides 在 resolve() 时读取。
     *
     * <p>这是一个桥接机制，因为 GenericLivingItemOverrides 在构造时
     * 无法直接获取变体的 BakedModel（它们还未被放入模型表），
     * 而 resolve() 在渲染时调用时模型已经就绪。
     */
    public static final class VariantModelStore {
        private static final Map<String, BakedModel> STORE = new HashMap<>();

        private VariantModelStore() {}

        /**
         * 键必须带物品：派生变体的模型是「每个物品一份」（同名的 planted 在 13 个基底上各不相同）。
         * 非派生仍按 {@code name@modelId} 区分（2026-10-27 审查 P3-2：同 spec 内重名不同路径会串模型）。
         */
        private static String key(Item item, LivingIconSpec.Variant variant) {
            if (variant.isDerived()) {
                return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)
                    + "#" + variant.getName();
            }
            return variant.getName() + "@" + variant.getModelId();
        }

        public static void put(Item item, LivingIconSpec.Variant variant, BakedModel model) {
            STORE.put(key(item, variant), model);
        }

        public static BakedModel get(Item item, LivingIconSpec.Variant variant) {
            return STORE.get(key(item, variant));
        }

        /** 资源重载后发现模型缺失时移除陈旧条目（否则 resolve 命中已释放精灵的旧模型）。 */
        public static void remove(Item item, LivingIconSpec.Variant variant) {
            STORE.remove(key(item, variant));
        }

        public static void clear() {
            STORE.clear();
        }
    }
}