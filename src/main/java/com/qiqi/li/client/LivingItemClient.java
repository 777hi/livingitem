package com.qiqi.li.client;

import com.mojang.datafixers.util.Either;
import com.qiqi.li.LivingItem;
import com.qiqi.li.client.icon.LivingIconRegistry;
import com.qiqi.li.living.domain.tools.LivingToolHostClientCache;
import com.qiqi.li.client.render.LivingChestTooltipRenderer;
import com.qiqi.li.client.render.LivingBeamRenderer;
import com.qiqi.li.client.render.LivingBeaconTooltipRenderer;
import com.qiqi.li.client.render.LivingToolModelRenderer;
import com.qiqi.li.client.render.LivingToolRayRenderer;
import com.qiqi.li.client.render.LivingWaxedCopperTooltipRenderer;
import com.qiqi.li.client.render.LivingItemTooltip;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.components.OwnerNameResolver;
import com.qiqi.li.living.domain.chest.LivingChestTooltipComponent;
import com.qiqi.li.living.domain.beacon.BeaconSegment;
import com.qiqi.li.living.domain.beacon.BeaconTooltipComponent;
import com.qiqi.li.living.domain.power.LivingWaxedCopperFunction;
import com.qiqi.li.living.domain.power.LivingWaxedCopperTooltipComponent;
import com.qiqi.li.living.domain.power.LivingWaxedGeneratorData;
import com.qiqi.li.living.domain.power.GeneratorSegment;
import com.qiqi.li.living.config.TlmClientConfig;
import com.qiqi.li.living.config.ToolVisualConfig;
import com.qiqi.li.living.util.WaxedCopperFamily;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;

/**
 * 客户端入口类，通过 LivingIconRegistry 统一管理活物品图标。
 *
 * <p>添加新活物品图标只需两步：
 * <ol>
 *   <li>在 LivingIconRegistry.registerAll() 中添加 LivingIconSpec 声明</li>
 *   <li>准备对应的纹理和模型 JSON 文件</li>
 * </ol>
 *
 * <p>不再需要为每种活物品创建 ContextAwareXxxModel、LivingXxxModelWrapper、
 * LivingXxxItemOverrides 等类，这些已由通用组件替代。
 */
@Mod(value = LivingItem.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = LivingItem.MOD_ID, value = Dist.CLIENT)
public class LivingItemClient {

    /** 被动扫描准心容器（默认不绑定，由玩家在控制里设置）。 */
    public static final KeyMapping PASSIVE_SCAN_CONTAINER = new KeyMapping(
        "key.livingitem.passive_scan_container", org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN,
        "key.categories.livingitem");

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(PASSIVE_SCAN_CONTAINER);
    }

    public LivingItemClient(IEventBus modEventBus, ModContainer container) {
        modEventBus.addListener(LivingItemClient::onRegisterKeyMappings);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // 环动画参数：客户端本机视觉，Mod 菜单可改、保存后热重载（无软依赖，始终注册）
        container.registerConfig(ModConfig.Type.CLIENT, ToolVisualConfig.SPEC, ToolVisualConfig.FILE_NAME);
        ToolVisualConfig.attach(modEventBus);
        if (ModList.get().isLoaded("touhou_little_maid")) {
            container.registerConfig(ModConfig.Type.CLIENT, TlmClientConfig.SPEC, TlmClientConfig.FILE_NAME);
            TlmClientConfig.attach(modEventBus);
        }
        LivingIconRegistry.registerAll();
        // 试种闸门的拒绝结论由服务端下发（动作栏在开界面时看不到），这里注入客户端接收器。
        com.qiqi.li.network.SaplingUnsupportedPacket.registerClientReceiver(
            com.qiqi.li.client.input.SaplingHint::markUnsupported);
    }

    /** 离开世界时清空「种不出来的种子」名单 —— 服务端判定随服务器实例重置。 */
    @SubscribeEvent
    static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        com.qiqi.li.client.input.SaplingHint.clear();
    }

    @SubscribeEvent
    static void onSaplingDataMapsUpdated(net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent event) {
        if (event.getRegistryKey() == net.minecraft.core.registries.Registries.ITEM) {
            Minecraft.getInstance().execute(com.qiqi.li.client.input.SaplingHint::clear);
        }
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        LivingItem.LOGGER.info("HELLO FROM CLIENT SETUP");
        LivingItem.LOGGER.info("MINECRAFT NAME >> {}", Minecraft.getInstance().getUser().getName());

        // 「赋灵者」tooltip：注入 UUID → 玩家名的客户端解析（先查在线玩家 tab 列表，
        // 再查 UsernameCache 本地缓存 —— 单机可用；专用服务器上离线主人解析不到时，
        // 调用方回退显示短 UUID）。
        OwnerNameResolver.install(uuid -> {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
                var info = connection.getPlayerInfo(uuid);
                if (info != null) {
                    return info.getProfile().getName();
                }
            }
            return net.neoforged.neoforge.common.UsernameCache.getLastKnownUsername(uuid);
        });

        event.enqueueWork(() -> {
            ResourceLocation isLiving = ResourceLocation.fromNamespaceAndPath(LivingItem.MOD_ID, "is_living");
            ItemProperties.register(Items.HOPPER, isLiving, (stack, level, entity, seed) ->
                LivingItemManager.isLivingItem(stack) ? 1.0F : 0.0F);
            ItemProperties.register(Items.FURNACE, isLiving, (stack, level, entity, seed) ->
                LivingItemManager.isLivingItem(stack) ? 1.0F : 0.0F);
            ItemProperties.register(Items.TNT, isLiving, (stack, level, entity, seed) ->
                LivingItemManager.isLivingItem(stack) ? 1.0F : 0.0F);
        });
    }

    @SubscribeEvent
    static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        LivingIconRegistry.onRegisterAdditionalModels(event);
    }

    @SubscribeEvent
    static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        LivingIconRegistry.onModifyBakingResult(event);
    }

    @SubscribeEvent
    static void onBakingCompleted(ModelEvent.BakingCompleted event) {
        LivingIconRegistry.onBakingCompleted(event);
    }

    @SubscribeEvent
    static void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
        LivingIconRegistry.onRegisterItemDecorations(event);
    }

    @SubscribeEvent
    static void onRegisterTooltipComponentFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(LivingChestTooltipComponent.class, LivingChestTooltipRenderer::new);
        event.register(LivingWaxedCopperTooltipComponent.class, LivingWaxedCopperTooltipRenderer::new);
        event.register(BeaconTooltipComponent.class, LivingBeaconTooltipRenderer::new);
    }


    /**
     * 活涂蜡发电机的仪器面板：追加到所有 tooltip 末尾（不再依赖 F3+H）。
     *
     * <p>面板包含相位圆盘、锈级柱状图、展开条三块图形内容，属于发电机核心信息，
     * 不应被 F3+H 开关挡住。文本层（{@code addToTooltip}）已随 F3+H 切换显示
     * 数字 / 公式，但图形面板始终可见。</p>
     *
     * <p>刻意不走 {@code ItemStack.getTooltipImage()}——NeoForge 会把那个组件插在
     * 索引 1（紧跟物品名之后），而仪器面板属于核心信息，应当与文本层一同置底。</p>
     *
     * <p>数据源：发电遥测走运行时缓存 + 网络同步。若读 DataComponent 会拿到全 0，
     * 相位圆盘与锈级柱状图整块消失（ItemTooltipEvent 的 ThreadLocal 在本事件触发前
     * 已清空，需按悬停槽位自行定位）。</p>
     */
    @SubscribeEvent
    static void onGatherTooltipComponents(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;
        if (!LivingItemManager.isLivingItem(stack)) return;

        // 活信标：9 柱小金字塔面板（设计稿 §2.6.2）——始终可见，不依赖 F3+H
        // （同发电机仪器面板口径：底座是本活物品的核心机制，不该被高级提示开关挡住）。
        // 遥测缺失（掉落物 / 未被 tick 的容器）⇒ 不挂载，tooltip 只剩文本层静态内容。
        if (stack.is(Items.BEACON)) {
            var rt = beaconRuntimeFor(stack);
            if (rt != null) {
                event.getTooltipElements().add(Either.right(BeaconTooltipComponent.from(rt)));
            }
            return;
        }

        if (!WaxedCopperFamily.isWaxedCopperBlock(stack.getItem())) return;
        if (WaxedCopperFamily.isWaxedBulb(stack.getItem())) return;

        event.getTooltipElements().add(
            Either.right(LivingWaxedCopperTooltipComponent.from(generatorDataFor(stack), stack.getCount())));
    }

    /**
     * 活信标遥测：{@code null} = 无数据（调用方不挂面板）。
     *
     * <p>⚠️ {@code GatherComponents} 触发时 {@code ItemTooltipEvent} 的 ThreadLocal 已被
     * finally 清空（见 {@code tooltip-system.md} §7-2）⇒ 必须自行悬停定位。定位逻辑与
     * 文本层 / 发电机面板共用 {@link LivingItemTooltip#resolveHoveredRuntimeData}
     * （2026-10-18 起三处不再各写一份——那正是「末影箱包冲掉容器数据」bug 的放大因素：
     * 修复要在三处同步才生效）。</p>
     */
    private static BeaconSegment.BeaconRuntime beaconRuntimeFor(ItemStack stack) {
        return LivingItemTooltip.resolveHoveredRuntimeData(stack).get(BeaconSegment.INSTANCE);
    }

    /**
     * 登录世界时清空 {@code K2} 的容器同步缓存。
     *
     * <p>维度校验只能挡住"同存档换维度"，挡不住"退出存档 → 进另一个存档"
     * （单人游戏常见，且不重启 JVM）—— 两者可能都是主世界，维度相同。
     * 不清就会把上一个存档的活工具残留渲染出来。</p>
     */
    @SubscribeEvent
    static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        LivingToolHostClientCache.clear();
        com.qiqi.li.living.domain.beacon.BeaconHostClientCache.clear();
        com.qiqi.li.living.domain.beacon.BeaconPlayerHostClientCache.clear();
        com.qiqi.li.living.domain.beacon.BeaconEntityHostClientCache.clear();
    }

    /**
     * 活工具记忆射线可视化（{@code L19} / {@code L20}）—— 把"活工具打算挖哪"画给玩家看。
     *
     * <p>时机：<b>手持</b>始终显示，其余宿主仅 {@code F3+B} 时显示（详见渲染器类注释）。
     * 命中判定的分工见 {@code L48} —— 容器形态由服务端同步布尔，其余本地 {@code clip}。</p>
     */
    @SubscribeEvent
    static void onRenderLevelStage(RenderLevelStageEvent event) {
        LivingToolRayRenderer.render(event);
        LivingToolModelRenderer.render(event);
        LivingBeamRenderer.render(event);
    }

    /**
     * 发电机仪表盘数据：优先运行时缓存（按悬停槽位定位），回退 DataComponent 兜底。
     */
    private static LivingWaxedGeneratorData generatorDataFor(ItemStack stack) {
        // 悬停定位与文本层 / 信标面板共用（见 LivingItemTooltip.resolveHoveredRuntimeData）；
        // 无遥测 ⇒ 回退 DataComponent 静态值
        var gen = LivingItemTooltip.resolveHoveredRuntimeData(stack).get(GeneratorSegment.INSTANCE);
        return gen != null ? gen : LivingWaxedGeneratorData.of(stack);
    }
}