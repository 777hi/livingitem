package com.qiqi.li;

import com.qiqi.li.living.domain.tnt.ExplosionLedger;
import com.qiqi.li.living.domain.ender.EnderChannelRegistry;
import com.qiqi.li.living.transfer.ContainerRuleConfig;
import com.qiqi.li.living.components.LivingComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import com.qiqi.li.living.domain.chest.LivingChestFunction;
import com.qiqi.li.living.domain.ender.LivingEnderChestFunction;
import com.qiqi.li.logging.ModLog;
import com.qiqi.li.living.perf.PerfMetrics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import net.minecraft.world.Container;
import net.minecraft.core.BlockPos;
import com.qiqi.li.living.container.ContainerContexts;
import com.qiqi.li.living.util.DoubleChestPositions;
import com.qiqi.li.living.util.FailureThrottle;
import com.qiqi.li.network.LivingItemRuntimeSync;
import com.qiqi.li.living.container.ContainerChunkCache;
import com.qiqi.li.living.container.ContainerLivingItemHandler;
import com.qiqi.li.living.container.OnDemandBlockContainers;
import com.qiqi.li.living.config.GameplayConfig;
import com.qiqi.li.living.runtime.ContainerRuntimeCache;
import com.qiqi.li.living.util.StaticCacheRegistry;
import com.qiqi.li.living.container.EntityContainerContext;
import com.qiqi.li.living.container.EntityContainers;
import com.qiqi.li.living.container.MenuSlotOwners;
import com.qiqi.li.living.container.ItemEntityContainerContext;
import com.qiqi.li.network.LivingTagPacket;
import com.qiqi.li.network.HopperDirectionPacket;
import com.qiqi.li.network.SlotDirectionPacket;
import com.qiqi.li.network.GuiInteractionPacket;
import com.qiqi.li.network.SaplingUnsupportedPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import com.qiqi.li.network.CarriedUpdatePacket;
import com.qiqi.li.living.domain.ender.EnderChannelSyncPacket;
import com.qiqi.li.network.LivingChestAccessPacket;
import com.qiqi.li.living.domain.map.LivingMapMetadataPacket;
import com.qiqi.li.network.LivingMapGuiTeleportPacket;
import com.qiqi.li.network.LivingItemSyncPacket;
import com.qiqi.li.living.domain.water.FluidFlowSyncPacket;
import com.qiqi.li.network.ToolMemoryClearPacket;
import com.qiqi.li.network.ToolRayTuningPacket;
import com.qiqi.li.living.domain.tools.LivingToolHostPacket;
import com.qiqi.li.living.domain.tools.LivingToolPlayerPacket;
import com.qiqi.li.living.api.ActivationRuleConfig;
import com.qiqi.li.living.interaction.InteractionRuleConfig;
import com.qiqi.li.living.api.LivingItemManager;
import com.qiqi.li.living.compat.create.ModCreate;
import com.qiqi.li.living.domain.tools.LivingToolHostSync;
import com.qiqi.li.living.domain.tools.LivingToolFunction;
import com.qiqi.li.living.domain.tools.LivingToolAssist;
import com.qiqi.li.living.domain.tools.LivingToolRecorder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import com.qiqi.li.living.domain.beacon.BeaconRegistration;
import com.qiqi.li.living.domain.brewing.BrewingStandRegistration;
import com.qiqi.li.living.domain.chest.ChestRegistration;
import com.qiqi.li.living.domain.ender.EnderRegistration;
import com.qiqi.li.living.domain.farmland.FarmlandRegistration;
import com.qiqi.li.living.domain.furnace.FurnaceRegistration;
import com.qiqi.li.living.domain.hopper.HopperRegistration;
import com.qiqi.li.living.domain.map.MapRegistration;
import com.qiqi.li.living.domain.power.PowerRegistration;
import com.qiqi.li.living.domain.redstone.RedstoneRegistration;
import com.qiqi.li.living.domain.sponge.SpongeRegistration;
import com.qiqi.li.living.domain.tnt.TntRegistration;
import com.qiqi.li.living.domain.tools.ToolRegistration;
import com.qiqi.li.living.domain.water.FluidTransformTable;
import com.qiqi.li.living.domain.water.WaterRegistration;
import com.qiqi.li.living.domain.chest.LivingChestItemHandler;
import com.qiqi.li.living.domain.ender.LivingEnderChestItemHandler;

/**
 * 活物品 Mod 主类。
 *
 * 活物品（Living Item）是一种可以自主执行逻辑的物品。
 * 当物品被标记为"活物品"后，它会在每 tick 自动执行已注册的功能
 * （如活熔炉的熔炼逻辑），无需玩家手动操作。
 *
 * 核心架构：
 *   服务端 tick → 遍历所有容器（玩家背包 + 世界容器）→
 *   对活物品执行功能 tick → 修改 DataComponent → 手动同步到客户端
 *
 * 模块划分：
 *   - living/    核心逻辑（数据组件、容器上下文、功能接口与实现、同步机制）
 *   - network/   网络通信（活物品标签切换包）
 *   - client/    客户端逻辑（GUI 按钮、Mixin、tooltip）
 */
@Mod(LivingItem.MOD_ID)
public class LivingItem {
    public static final String MOD_ID = com.qiqi.li.living.api.LivingMod.ID;
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    public LivingItem(IEventBus modEventBus, ModContainer modContainer) {
        logBuildFingerprint(modContainer);
        // 玩法开关（SERVER 型：自动同步客户端、可按存档覆盖，见 GameplayConfig 类注释）
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,
            com.qiqi.li.living.config.GameplayConfig.SPEC);
        com.qiqi.li.living.config.GameplayConfig.attach(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::onRegisterCapabilities);
        ITEMS.register(modEventBus);
        LivingComponents.DATA_COMPONENT_TYPES.register(modEventBus);
        LivingComponents.ATTACHMENT_TYPES.register(modEventBus);
        // 各领域组件总线（2026-10-08：组件定义从 LivingComponents 拆回各领域后，各自挂总线）。
        // ⚠️ 必须在【构造阶段】挂 —— 早于 commonSetup 的领域注册（那里太晚，总线已错过注册窗口）。
        com.qiqi.li.living.domain.ender.EnderComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.tnt.TntComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.tnt.TntComponents.ATTACH_REG.register(modEventBus);
        com.qiqi.li.living.domain.farmland.FarmlandComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.sapling.SaplingComponents.REG.register(modEventBus);
        modEventBus.addListener(com.qiqi.li.living.domain.sapling.SaplingRegistration::registerDataMaps);
        com.qiqi.li.living.domain.furnace.FurnaceComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.brewing.BrewingStandComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.hopper.HopperComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.water.WaterComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.water.WaterComponents.ATTACH_REG.register(modEventBus);
        com.qiqi.li.living.domain.portal.PortalComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.portal.PortalComponents.ATTACH_REG.register(modEventBus);
        com.qiqi.li.living.domain.sponge.SpongeComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.power.PowerComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.power.PowerComponents.ATTACH_REG.register(modEventBus);
        com.qiqi.li.living.domain.redstone.RedstoneComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.piston.PistonComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.tools.ToolComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.beacon.BeaconComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.maid.MaidComponents.REG.register(modEventBus);
        com.qiqi.li.living.domain.stalk.StalkComponents.REG.register(modEventBus);
        NeoForge.EVENT_BUS.register(this);
        OnDemandBlockContainers.bind(LivingComponents.ON_DEMAND_HOST_ID::get,
            LivingComponents.ON_DEMAND_REGISTRATIONS::get);
        ContainerChunkCache.getInstance().setOnDemandMode(() -> !GameplayConfig.scanBlockContainers());
        NeoForge.EVENT_BUS.register(ContainerChunkCache.getInstance());
        NeoForge.EVENT_BUS.register(LivingToolRecorder.class);
        NeoForge.EVENT_BUS.register(LivingToolAssist.class);
        modEventBus.addListener(this::onRegisterPayloadHandler);
    }

    @SubscribeEvent
    public void onTagsUpdated(net.neoforged.neoforge.event.TagsUpdatedEvent event) {
        LivingItemManager.invalidateApplicableCache();
    }

    /**
     * 启动时打印构建指纹（版本 + git commit + 构建时间），一行即可自证「跑的是哪个构建」。
     *
     * <p>缘起（2026-10-11）：Mixin 冲突修复后第一轮实测，用户跑的是改名前的旧 jar，
     * 崩溃报告里还写着旧符号名 {@code SlotWrapperAccessor} —— 源码早已改对，白白多排查一轮。
     * 有了这行日志，「报错符号名/构建指纹与当前源码对不上 ⇒ 先怀疑旧产物」从人脑判据
     * 变成日志里可直接比对的字段。</p>
     *
     * <p>资源由 Gradle {@code generateBuildProps} 任务注入（{@code src/main/build-props/} 模板，
     * commit/时间在构建期展开）；读取失败或值缺失时兜底 {@code unknown}，<b>不抛异常</b> ——
     * 指纹只是观测信息，任何异常都不能影响模组启动。</p>
     */
    private static void logBuildFingerprint(ModContainer modContainer) {
        String commit = "unknown";
        String time = "unknown";
        try (var in = LivingItem.class.getResourceAsStream("/living_item_build.properties")) {
            if (in != null) {
                var props = new java.util.Properties();
                props.load(in);
                commit = props.getProperty("build.commit", commit);
                time = props.getProperty("build.time", time);
            }
        } catch (Exception e) {
            LOGGER.warn("living_item 构建指纹读取失败（不影响运行）", e);
        }
        LOGGER.info("living_item 构建: v{} commit={} built={}",
                modContainer.getModInfo().getVersion(), commit, time);
    }

    /**
     * 驴/骡菜单 → 实体的解析器（2026-10-21 实体容器，入口层反射）。
     *
     * <p>⚠️ <b>为什么反射而不是 accessor</b>：Mixin 对自己包有隔离 —— mixin 包里的
     * accessor 接口被包外类引用（{@code new} / {@code instanceof}）会被 FML 直接拒
     * （"cannot be referenced directly"）。而消费方（{@code EntityContainers}）在
     * container 包、注册点在本类（root 包），都在 mixin 包外 ⇒ accessor 实际不可用。</p>
     *
     * <p>反射目标：{@code HorseInventoryMenu.horse}（{@code private final AbstractHorse}，
     * 无 getter）。<b>只此一处</b>，判据先卡 {@code instanceof HorseInventoryMenu}
     * （原版共享类：马/驴/骡都用它）——「是不是容器实体」（hasChest）由
     * {@code EntityContainers.isContainerEntity} 在注册表调用方统一判。</p>
     *
     * <p>失败方向：字段被改名（原版升级）⇒ 一条 debug + 实体容器显示不刷新
     * （tick/传输不受影响，数据在实体附件上）。不会把包发给错的人。</p>
     */
    private static final MenuSlotOwners.EntityResolver HORSE_MENU_RESOLVER =
        (menu, slot) -> {
            if (!(menu instanceof net.minecraft.world.inventory.HorseInventoryMenu)) return null;
            try {
                return (net.minecraft.world.entity.Entity) horseField().get(menu);
            } catch (ReflectiveOperationException | RuntimeException e) {
                ModLog.CONTAINER.debug(
                    "HorseInventoryMenu.horse 反射失败（原版升级改了字段名？）：{}", e.toString());
                return null;
            }
        };

    private static java.lang.reflect.Field horseField() throws NoSuchFieldException {
        if (HORSE_FIELD == null) {
            java.lang.reflect.Field f =
                net.minecraft.world.inventory.HorseInventoryMenu.class.getDeclaredField("horse");
            f.setAccessible(true);
            HORSE_FIELD = f;
        }
        return HORSE_FIELD;
    }

    private static java.lang.reflect.Field HORSE_FIELD;

    private void commonSetup(FMLCommonSetupEvent event) {
        ContainerLivingItemHandler.setRuntimeInvalidators((key, slots) -> {
            for (int slot : slots) ContainerRuntimeCache.removeSlot(key, slot);
        }, ContainerRuntimeCache::removeContainer);

        // 初始化容器规则配置目录
        ContainerRuleConfig.init(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());

        // 加载容器规则：模组自带（项目级）→ 玩家本地（配置目录）
        ContainerRuleConfig.load();

        // 自动学到的容器布局（Tier 1.5，2026-10-25）：与规则表同目录、独立文件。
        // ⚠️ 它记的是"已装模组的容器布局"（与存档无关）⇒ 不登记 server-stop 清理，
        //    理由见 LearnedLayouts 类注释。
        com.qiqi.li.living.container.LearnedLayouts.init(
            net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        com.qiqi.li.living.container.LearnedLayouts.load();

        // 活化规则：允许配置者（服务器主 / 整合包作者）不写 Java 就控制哪些物品可被活化（D1）
        ActivationRuleConfig.init(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        ActivationRuleConfig.load();

        // 交互规则的配置目录（D2）；load() 必须在所有域注册之后 —— 规则的 action
        // 引用要对照已注册的 handler 校验（见 InteractionRuleConfig javadoc）
        InteractionRuleConfig.init(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        // 流体转化表的配置目录（F4，2026-10-03）；纯数据（无 handler 引用），
        // load 在域注册之后统一走下方规则装载
        FluidTransformTable.init(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());

        ModCreate.init();
        // 联动模块（D-container-09）：难兼容的模组各自注册，核心不猜第三方 API。
        com.qiqi.li.living.compat.sophisticated.ModSophisticated.init();
        com.qiqi.li.living.compat.tlm.TlmContainerRegistration.register();
        // 实体容器（2026-10-21）：驴/骡菜单 → 实体的解析器。
        // ⚠️ 用反射而不是 Mixin accessor —— 试过 accessor，但 Mixin 对**自己的包有隔离**：
        // 「class is in a defined mixin package ... cannot be referenced directly」——
        // mixin 包里的 accessor 接口被包外任何类引用（new / instanceof）都会被 FML 拒。
        // 驴的槽位 container 是 NeoForge 的匿名 InvWrapper，只能问菜单本身
        // （HorseInventoryMenu.horse 是 private final 无 getter）⇒ 入口层就地反射一次。
        // 这是【原版类】反射（不是第三方 API 猜测，不触 D-container-09），项目内有先例
        // （client/util/ClientSlotResolve 反射原版 SlotWrapper）。失败方向=显示不刷新，已兜住。
        MenuSlotOwners.registerEntityResolver(HORSE_MENU_RESOLVER);
        com.qiqi.li.living.compat.avaritia.ModAvaritia.init();

        // ── 各领域自注册（A1，2026-09-27）──
        // 原先 22 个 Function / 21 条交互规则 / 9 个 handler / 3 个快照贡献者
        // 全部写在这一个方法里（152 行）⇒ 任何改动都落在同一处，
        // fork 者与上游的 diff 反复撞车（且是最难解的「无关 diff 相邻」型）。
        // 现在新增活物品：改对应域的 XxxRegistration，**不要往这里加**。
        // D2 后各域只注册 Function / handler / 谓词；交互规则一律在
        // interaction_rules.json（内置 + 玩家差异），由下面的 load() 统一装载。
        FurnaceRegistration.register();
        BrewingStandRegistration.register();
        HopperRegistration.register();
        ChestRegistration.register();
        EnderRegistration.register();
        WaterRegistration.register();
        com.qiqi.li.living.domain.portal.PortalRegistration.register();
        SpongeRegistration.register();     // 活海绵（第一段骨架：组件 + 注册，吸收随第二段）
        TntRegistration.register();        // 含活打火石（点燃规则的归属见该类注释）
        RedstoneRegistration.register();
        com.qiqi.li.living.domain.piston.PistonRegistration.register();   // 活活塞（推 / 拉 / 机械压送）
        PowerRegistration.register();
        FarmlandRegistration.register();
        com.qiqi.li.living.domain.sapling.SaplingRegistration.register();
        com.qiqi.li.living.domain.stalk.StalkRegistration.register();
        com.qiqi.li.living.domain.prick.PrickRegistration.register();
        // 试种闸门的拒绝结论下发到客户端（领域层不依赖 network，由这里接线）。
        com.qiqi.li.living.domain.sapling.SaplingRegistration.setUnsupportedNotifier(
            (player, seed, rejection) -> PacketDistributor.sendToPlayer(
                player, new SaplingUnsupportedPacket(seed, rejection)));
        ToolRegistration.register();
        MapRegistration.register();
        BeaconRegistration.register();    // 活信标（Phase 1：仅功能骨架，光束为纯客户端渲染）
        com.qiqi.li.living.domain.backpack.BackpackRegistration.register();   // 活背包（物品形态容器内部 tick）
        com.qiqi.li.living.domain.maid.MaidRegistration.register();
        // 注：原 RuntimeRegistration 已删（2026-10-12）—— 它只为「登记 runtime 包缓存清理」而存在，
        // 改由缓存类自己登记后即变空；且 runtime 是 L2 机制层，本就不该有「域注册入口」。

        // 规则装载（handler / 谓词全部就位之后）：内置 JSON + 玩家差异 → InteractionRegistry
        InteractionRuleConfig.load();
        // 流体转化表装载（F4）：内置 JSON + 玩家差异 → FluidTransformTable
        FluidTransformTable.load();

        // 各域注册完毕 ⇒ 按 getTickPriority() 稳定排序（幂等）。
        // 默认优先级全为 0 且排序稳定 ⇒ 顺序与下放前完全一致（零行为变化），
        // 但从此 tick 次序是【声明】出来的，不再藏在这 11 行的书写顺序里。
        LivingItemManager.sortFunctionsByPriority();
    }

    /**
     * 服务端 tick 事件 —— 活物品逻辑的核心入口。
     *
     * 执行流程：
     * 1. 遍历所有在线玩家的背包，处理背包中的活物品
     * 2. 遍历所有世界，通过 ContainerChunkCache 获取含容器的区块，
     *    只扫描这些区块中的方块实体，处理世界容器中的活物品
     *
     * 性能优化：
     *   - 使用 ContainerChunkCache 避免全量扫描所有区块
     *   - 使用 IdentityHashMap 对容器和箱子方块实体去重，
     *     避免大箱子被重复处理（左右两半各处理一次 = 速度翻倍）
     */
    private final IdentityHashMap<IItemHandler, Boolean> reusableHandlerMap = new IdentityHashMap<>();
    private final Set<String> reusableKeySet = new HashSet<>();

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Pre event) {
        long tickStartNanos = System.nanoTime();
        var server = event.getServer();

        long phaseStartNanos = System.nanoTime();
        com.qiqi.li.living.domain.sapling.LivingSaplingFunction.beginTick();
        com.qiqi.li.living.domain.sapling.LivingSaplingFunction.drainSamples(server);
        PerfMetrics.recordTickPhase("sapling", System.nanoTime() - phaseStartNanos);

        // 跨维度登记表清零（⚠️ 必须在这里、玩家循环【之前】——两张登记表都是全服一张
        // （PLAYER 宿主的上报就来自下面的玩家循环），而它们的 flush 是逐维度调用的；
        // 清在 flush 里会让第一个维度抽干全表、其余维度恒空。2026-10-18 审查发现并修信标，
        // 2026-10-27 审查发现 K2（活工具宿主同步）也踩同一条铁律）
        com.qiqi.li.living.domain.beacon.BeaconPlayerHostSync.beginTick();
        com.qiqi.li.living.domain.beacon.BeaconEntityHostSync.beginTick();
        com.qiqi.li.living.domain.tools.LivingToolHostSync.beginTick();

        phaseStartNanos = System.nanoTime();
        for (var player : server.getPlayerList().getPlayers()) {
            try {
                ContainerLivingItemHandler.processContainer(player.getInventory(), player.level());
            } catch (RuntimeException e) {
                FailureThrottle.report("player_" + player.getUUID(), e);
            }
        }
        PerfMetrics.recordTickPhase("players", System.nanoTime() - phaseStartNanos);

        reusableHandlerMap.clear();
        reusableKeySet.clear();

        long blockNanos = 0;
        long entityNanos = 0;
        long hostFlushNanos = 0;
        int cacheSize = 0;
        for (var level : server.getAllLevels()) {
            long blockStartNanos = System.nanoTime();
            if (!GameplayConfig.scanBlockContainers()) {
                OnDemandBlockContainers.getInstance().tick(level, reusableHandlerMap, reusableKeySet);
            } else {
                processLevelContainers(level);
            }
            long blockEndNanos = System.nanoTime();
            blockNanos += blockEndNanos - blockStartNanos;

            processEntityContainers(level);
            long entityEndNanos = System.nanoTime();
            entityNanos += entityEndNanos - blockEndNanos;

            // K2：必须在容器处理【之后】flush，才能收齐本 tick 的登记
            LivingToolHostSync.flush(level);
            // 活信标：箱子宿主开盖（20 tick 重发）+ 近处位置同步（K2 同款模式）
            com.qiqi.li.living.domain.beacon.BeaconChestHost.flush(level);
            // 活信标：玩家宿主联机广播（UUID + 等级，照 LivingToolPlayerSync 模式）
            com.qiqi.li.living.domain.beacon.BeaconPlayerHostSync.flush(level);
            // 活信标：实体宿主联机广播（实体 UUID + 等级，D-container-25）
            com.qiqi.li.living.domain.beacon.BeaconEntityHostSync.flush(level);
            // 联机可见性（最小版）：把各玩家背包里的无记忆活工具广播给附近客户端
            com.qiqi.li.living.domain.tools.LivingToolPlayerSync.flush(level);
            hostFlushNanos += System.nanoTime() - entityEndNanos;

            cacheSize += ContainerChunkCache.getInstance().getCacheSize(level.dimension());
        }
        PerfMetrics.recordTickPhase("blockScan", blockNanos);
        PerfMetrics.recordTickPhase("entity", entityNanos);
        PerfMetrics.recordTickPhase("hostFlush", hostFlushNanos);
        PerfMetrics.updateCacheSize(cacheSize);

        // R-06（2026-11-01）：回收「不再被 tick 看到」的容器 —— 区块卸载 / 玩家下线 / 实体消失 /
        // 物品销毁 / 掉落物被拾取 / 非玩家移除，六种成因都收敛为「这个键没再出现」，
        // 一个判据覆盖全部（内部按 5 分钟阈值 + 1 分钟节拍门控，不在热路径上全表扫）。
        phaseStartNanos = System.nanoTime();
        ContainerLivingItemHandler.sweepUnseenContainers();
        PerfMetrics.recordTickPhase("sweep", System.nanoTime() - phaseStartNanos);

        // 运行时数据下发（档 2：缓存在 L2 只攒脏，发包归 L4 本调用）——
        // 必须在【所有】容器处理之后，才能收齐本 tick 各容器的登记。
        phaseStartNanos = System.nanoTime();
        LivingItemRuntimeSync.flush(server.getPlayerList().getPlayers(), this::runtimeContainerPositions);
        PerfMetrics.recordTickPhase("runtimeSync", System.nanoTime() - phaseStartNanos);

        // 待炸账本：按区块分帧推进爆炸破坏（已加载的按预算处理，未加载的等自然加载）
        phaseStartNanos = System.nanoTime();
        ExplosionLedger.flushAll(server);
        PerfMetrics.recordTickPhase("explosion", System.nanoTime() - phaseStartNanos);

        // 末影频道脏通道下发（2026-10-08 计划 ⑤）—— 原在 ContainerLivingItemHandler 的
        // 「每容器阶段 3」，现移到 L4 每 tick 收口：flushDirtyChannels 幂等（空则立即返回、
        // 刷完清空脏集），且不再随容器数量重复调用。
        phaseStartNanos = System.nanoTime();
        EnderChannelRegistry.getInstance().flushDirtyChannels();
        PerfMetrics.recordTickPhase("enderFlush", System.nanoTime() - phaseStartNanos);

        // 上一拍服务端 tick 耗时：MC 在 tickCount++ + Pre 之后计时，末了写入 tickTimesNanos[tickCount % 100]
        // ⇒ 本拍 Pre 时上一拍的结果在 (tickCount - 1) % len（首拍为 0，跳过）。逐拍累计出窗口统计，
        // 不再在窗口末只看最近 100 拍平均（那会和窗口 tps 对不上）。
        long serverTickNanos = 0;
        long[] tickTimes = server.getTickTimesNanos();
        int tickCount = server.getTickCount();
        if (tickTimes != null && tickTimes.length > 0 && tickCount > 1) {
            long sample = tickTimes[Math.floorMod(tickCount - 1, tickTimes.length)];
            if (sample > 0) serverTickNanos = sample;
        }
        PerfMetrics.recordServerTick(System.nanoTime() - tickStartNanos, serverTickNanos);

        // 60 秒聚合报告统一在处理器末尾落盘（无容器可 tick 时也会出）；窗口收口在 tick 边界。
        if (PerfMetrics.shouldReport()) {
            PerfMetrics.printReport();
        }
    }

    /**
     * 掉落物形态（{@code L-f}）+ 实体容器（2026-10-21 起合并）—— 一次遍历两件事。
     *
     * <p>复用现成的容器 tick 管线（{@link ItemEntityContainerContext} 把掉落物包装成<b>单栈容器</b>），
     * 因此回放逻辑与容器形态<b>完全同源</b>，没有第二套平行实现。</p>
     *
     * <p><b>为什么直接遍历实体、不建索引</b>：{@link ContainerChunkCache} 那套区块级缓存
     * 依赖"方块容器位置稳定"；而掉落物会移动、会被合并、会被卸载，
     * 维护索引的失效成本高于收益。{@code getAllEntities()} 是 O(实体数) 的浅遍历，
     * 绝大多数在 {@code instanceof} 处短路，开销可忽略。</p>
     *
     * <p><b>准入判据</b>：{@link LivingItemManager#supportsDroppedItem} —— 物品的任一功能
     * 声明了 {@link com.qiqi.li.living.api.LivingItemFunction#supportsDroppedItem()} 才为它建上下文。
     * 掉落物形态没有方块位置、没有玩家背包，只有实体锚点；没声明的功能进来只会拿到
     * {@code getBlockPos() == null} 然后静默什么都不做。</p>
     *
     * <p>⭐ <b>判据必须是「功能自声明」，不能是物品白名单</b>（2026-10-23 真机）：
     * 原来是 {@code isLivingToolOrWeapon} 写死 —— 于是<b>活 TNT 掉在地上永远不 tick，
     * 点燃了也不会炸</b>。更早（2026-09-24）同样的形状还漏过活剑。
     * 物品白名单的漏改表现是「功能看起来在跑、其实永远不生效」，极难从现象反推。</p>
     *
     * <p>⚠️ 通过准入 ≠ 所有功能都会跑：{@code runFunctionTicks} 会按
     * {@code supportsDroppedItem()} 逐功能过滤，未声明的功能即便同属这个物品也会被跳过。</p>
     *
     * <p><b>实体容器准入的唯一定义点</b> = {@link EntityContainers#isContainerEntity}
     * （2026-11-05 收口，原先这里有一份逐行重复的私有副本）。双闸 = 形状白名单 +
     * {@code ItemHandler.ENTITY} 能力面：只判 {@code instanceof ContainerEntity} 会让
     * 第三方容器实体（实测 Lootr {@code lootr_minecart}）过了白名单却查不到能力，
     * {@link EntityContainerContext} 构造即抛 ⇒ 1.7.0 崩服。tick 与 GUI 菜单解析
     * 共用同一判据，不会再漂。</p>
     *
     * <p>⚠️ <b>不做「船永远 tick」</b>：只覆盖 {@code getAllEntities()} 的已加载实体
     * ⇒ 超出 simulation distance 停 tick，与 BE 卸载 / 掉落物路径 / 玩家下线三条既有
     * 路径一致。停 tick ≠ 丢数据（进度在活物品组件，流体/相位在实体附件且持久化）。</p>
     */
    private void processEntityContainers(ServerLevel level) {
        // ⭐ 掉落物与实体容器**合并为一次遍历**（2026-10-21）：getAllEntities() 是
        // O(实体数) 的浅扫，跑两遍是纯浪费。白名单判据都是 instanceof 短路。
        for (var entity : level.getAllEntities()) {
            try {
                if (entity instanceof ItemEntity itemEntity
                        && LivingItemManager.supportsDroppedItem(itemEntity.getItem())) {
                    ContainerLivingItemHandler.processIsolated(
                        new ItemEntityContainerContext(itemEntity, level), level);
                } else {
                    var context = EntityContainers.createContext(entity, level);
                    if (context != null) ContainerLivingItemHandler.processIsolated(context, level);
                }
            } catch (RuntimeException e) {
                // 准入层已挡住「无能力面」的实体，这里接的是领域内部异常；
                // 构造即抛仍作为「有人绕过准入」的最后防线 ⇒ 按实体类型限频留痕
                FailureThrottle.report("entity_" + entity.getType(), e);
            }
        }
    }

    /**
     * 运行时数据下发时的「容器键 → 该容器的<b>位置</b>集合」查找（档 2）。
     *
     * <p>用途：{@code LivingItemRuntimeSync.flush} 需要按容器键反查位置，才能判断
     * 「谁正看着这个容器」。**位置**而非 {@code Container} 实例是契约 I-C5 的要求
     * （2026-10-18，专题 S3）：有物品能力但不是原版 {@code Container} 的第三方方块实体
     * 会被正常 tick，却匹配不到任何 viewer
     * ⇒ 运行时 tooltip 遥测静默不发（真机表现：「tooltip 没有进度信息」）。</p>
     *
     * <p>⚠️ <b>返回空集合 = 不发包</b>（见 {@code LivingItemRuntimeSync.flush}）——
     * 所以这里是安全的：键解析不出位置（异常形态）时宁可不发，也不发错人。</p>
     *
     * <p>⚠️ <b>键形是缓存键</b>（{@code ContainerIdentity.getCacheKey()}）：世界容器 =
     * {@code <维度>|chest_…}，背包类 = 裸键。2026-10-12 回归教训：加维度前缀后此处的
     * 坐标解析没跟着改 ⇒ {@code parsePosFromContainerKey} 对前缀键返回 null ⇒
     * **所有世界容器的 tooltip 遥测包停发**（功能逻辑不受影响——它读写同用一把键），
     * 表现为「进度不滚动、熔炼正常」。现在按「有前缀 ⇒ 定向该维度」处理，见
     * {@link #runtimeContainerPositions(List, String)}。</p>
     */
    private Collection<BlockPos> runtimeContainerPositions(String containerKey) {
        return runtimeContainerPositions(currentServerLevels(), containerKey);
    }

    /**
     * 按**缓存键**在候选世界列表里反查容器位置（包级私有，供单测；生产入口是上面的实例方法）。
     *
     * <p>方块键必须有维度前缀；背包类由 {@code LivingItemRuntimeSync} 直接按所有者派发。</p>
     */
    static Collection<BlockPos> runtimeContainerPositions(List<ServerLevel> levels, String containerKey) {
        // 实体容器（2026-10-21）：entity_<uuid> ⇒ 逐维 getEntity(uuid) ⇒ 实体的**当前**位置。
        // ⚠️ 必须是实时位置而不是解析时快照：船在 GUI 开着的时候可能正在移动，位置口径的
        // 正确性正体现在这里（固定容器的反查是常量，实体容器不是）。
        // ⚠️ 键不带维度前缀（UUID 全局唯一，无跨维度撞键风险）⇒ 逐维找第一个命中；
        //    找不到 = 实体已卸载/移除 ⇒ 空集合 = 不发包（与坐标路径同款失败方向）。
        UUID entityId = com.qiqi.li.living.container.ContainerKeys.entityOf(containerKey);
        if (entityId != null) {
            for (ServerLevel level : levels) {
                Entity found = level.getEntity(entityId);
                if (found != null) return List.of(found.blockPosition());
            }
            return List.of();
        }

        String dim = dimPrefixOf(containerKey);
        if (dim == null) return List.of();

        BlockPos pos = parsePosFromContainerKey(containerKey);
        if (pos == null) return List.of();

        for (ServerLevel level : levels) {
            if (dim.equals(level.dimension().location().toString())) {
                Collection<BlockPos> positions = runtimeContainerPositions(level, pos);
                return positions == null ? List.of() : positions;
            }
        }
        return List.of();
    }

    /**
     * 单 level 的「容器键位置 → 位置集」查找（发包 viewer 匹配用，档 2）。
     *
     * <p><b>返回值语义</b>：</p>
     * <ul>
     *   <li>{@code null} —— 该位置在指定世界没有方块实体；</li>
     *   <li><b>空集合</b> —— 有方块实体但解析不出位置（当前实现不会出现，保留语义以防将来收紧）；</li>
     *   <li><b>非空</b> —— 命中一个或多个位置（单 BE / 大箱两半）。</li>
     * </ul>
     *
     * <p>⚠️ <b>2026-10-18（S3）口径翻转</b>：旧实现要求 BE 是原版 {@code Container} 才返回实例，
     * 非 {@code Container} 返回<b>空集合 = 不发包</b>（曾为 crash-2026-10-10 的
     * {@code ClassCastException} 兜底）。现在返回<b>位置</b>，非 {@code Container} 的模组容器
     * 同样能匹配 viewer —— 这正是 I-C5 要修的东西。</p>
     *
     * <p>⚠️ 静态 + 包级私有：把原私有方法拆出单 level 分支，便于单测构造「非 Container 方块实体」
     * 场景而不用拉起整个 {@code ServerLifecycleHooks}；本方法不读任何实例状态。</p>
     */
    static Collection<BlockPos> runtimeContainerPositions(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return null;

        List<BlockPos> halves = DoubleChestPositions.find(level, pos);
        if (halves.isEmpty()) {
            // ⚠️ 不判断 be instanceof Container —— 非 Container 容器也必须能匹配 viewer（I-C5）
            return List.of(pos);
        }
        return List.copyOf(halves);
    }

    /** 运行期可见的所有世界（发包查找用；找不到容器即视为「无人查看」）。 */
    private List<ServerLevel> currentServerLevels() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return List.of();
        List<ServerLevel> levels = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }
        return levels;
    }

    /**
     * 从方块容器缓存键取第一段位置；大箱另一半由指定世界的方块状态解析。
     */
    private static BlockPos parsePosFromContainerKey(String containerKey) {
        List<BlockPos> positions = com.qiqi.li.living.container.ContainerKeys.positionsOf(containerKey);
        return positions.isEmpty() ? null : positions.get(0);   // 大箱子取第一段（既有语义）
    }

    /**
     * 取缓存键的维度前缀（{@code <dim>|…} 的 {@code <dim>} 部分）；裸键返回 {@code null}。
     * 形如 {@code minecraft:overworld}。包级私有供单测。
     *
     * <p>2026-10-13 起键形解析统一走 {@link com.qiqi.li.living.container.ContainerKeys}（唯一入口）。</p>
     */
    static String dimPrefixOf(String containerKey) {
        return com.qiqi.li.living.container.ContainerKeys.dimPrefixOf(containerKey);
    }

    private void processLevelContainers(ServerLevel level) {
        long methodStartNanos = System.nanoTime();
        var cache = ContainerChunkCache.getInstance();

        // 每 tick 维护：消费上一 tick 累积的重扫请求（刚放置的容器 / 新加载区块），
        // 并按间隔兜底清理已卸载的缓存条目。
        // ⚠️ 必须在下面的早退之前 —— 清理不能依赖本维度是否有可处理区块。
        // ⚠️ 这里（ServerTickEvent.Pre）也是唯一允许做能力查询的重扫入口 ——
        // 区块加载事件里绝不能扫，见 ContainerChunkCache.onChunkLoad 的红线说明。
        long maintainStartNanos = System.nanoTime();
        cache.maintain(level);
        long maintainNanos = System.nanoTime() - maintainStartNanos;
        PerfMetrics.recordBlockScanPhase("maintain", maintainNanos);

        // ⚠️ getProcessableChunks（而非原始缓存）会过滤掉"已加载但不 tick"的最外一圈（33 圈）：
        // 各活物品逻辑会读相邻一格的方块（红石 getSignal / 活漏斗邻居容器 / 大箱子另一半 /
        // 活水车下方一格），33 圈的邻居可能落在未加载的生成余量圈 ⇒ 读邻居会强制加载区块。
        // ticking 区块则**可证明安全**（ChunkMap.prepareTickingChunk 保证其 3×3 邻域已是 FULL）。
        // 详见 ContainerChunkCache.getProcessableChunks 的说明。
        var chunkSet = cache.getProcessableChunks(level);
        if (chunkSet.isEmpty()) {
            PerfMetrics.recordBlockScanPhase("traverse",
                System.nanoTime() - methodStartNanos - maintainNanos);
            return;
        }

        var toRemove = new java.util.ArrayList<ChunkPos>();

        long startNanos = System.nanoTime();
        int processedCount = 0;
        long chunkContainersNanos = 0;

        for (var chunkPos : chunkSet) {
            var chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
            if (chunk == null) {
                // 不立即移除：区块可能正在加载中，FULL future 尚未完成。
                // 真正卸载的条目由 maintain → cleanupStaleEntries 兜底清理。
                continue;
            }

            long chunkStartNanos = System.nanoTime();
            int chunkProcessed = processChunkContainers(
                level, chunk, reusableHandlerMap, reusableKeySet);
            chunkContainersNanos += System.nanoTime() - chunkStartNanos;
            if (chunkProcessed < 0) {
                // 区块内已查不到任何容器能力 ⇒ 清出发现缓存；踢后由 ticket 回升 / 加载事件再入队重扫。
                toRemove.add(chunkPos);
            } else {
                processedCount += chunkProcessed;
            }
        }

        // 统一移除不再需要的区块
        for (var chunkPos : toRemove) {
            cache.removeChunk(level.dimension(), chunkPos);
        }

        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        if (elapsedMs > 50) {
            ModLog.PERF.warn("processLevelContainers dim={} chunks={} containers={} elapsed={}ms removed={}",
                level.dimension(), chunkSet.size(), processedCount, elapsedMs, toRemove.size());
        } else if (elapsedMs > 10) {
            ModLog.PERF.debug("processLevelContainers dim={} chunks={} containers={} elapsed={}ms removed={}",
                level.dimension(), chunkSet.size(), processedCount, elapsedMs, toRemove.size());
        }

        PerfMetrics.recordBlockScanPhase("traverse",
            System.nanoTime() - methodStartNanos - maintainNanos - chunkContainersNanos);
    }

    /**
     * 处理一个区块内的所有方块实体。
     *
     * <p>未开箱的战利品容器<b>不处理</b>（读槽位会触发战利品表生成，战利品表里的
     * 结构搜索在未探索区域极慢），但它是容器 ⇒ 区块必须保留：开箱后 {@code lootTable}
     * 变 null，下一 tick 自然按普通容器处理。若这里不置 {@code hasContainer}，区块会被
     * 移出缓存，而开箱不触发重扫 ⇒ 之后放入的活物品永不 tick。</p>
     *
     * @return {@code -1} = 区块内没有容器（调用方应移出缓存）；否则为实际处理的容器数
     *         （0 = 只有未开箱的战利品容器 —— 不处理但保留区块）
     */
    static int processChunkContainers(ServerLevel level, LevelChunk chunk,
                                      IdentityHashMap<IItemHandler, Boolean> reusableHandlerMap,
                                      Set<String> reusableKeySet) {
        long methodStartNanos = System.nanoTime();
        boolean hasContainer = false;
        int processed = 0;
        long capabilityNanos = 0;
        long containerNanos = 0;

        for (var be : new ArrayList<>(chunk.getBlockEntities().values())) {
            var pos = be.getBlockPos();

            try {
                if (be instanceof RandomizableContainer rc && rc.getLootTable() != null) {
                    hasContainer = true;
                    continue;
                }

                long capStartNanos = System.nanoTime();
                IItemHandler handler;
                try {
                    handler = level.getCapability(
                        Capabilities.ItemHandler.BLOCK, pos, null);
                } finally {
                    long capElapsed = System.nanoTime() - capStartNanos;
                    capabilityNanos += capElapsed;
                    PerfMetrics.recordBlockScanPhase("capability", capElapsed);
                }
                if (handler == null) continue;

                hasContainer = true;
                long containerStartNanos = System.nanoTime();
                try {
                    ContainerLivingItemHandler.processContainerAt(
                        level, pos, handler, reusableHandlerMap, reusableKeySet);
                } finally {
                    containerNanos += System.nanoTime() - containerStartNanos;
                }
                processed++;
            } catch (RuntimeException e) {
                // 能力查询 / 上下文构建失败时无法判断它是不是容器 —— 保留区块，避免误踢
                hasContainer = true;
                FailureThrottle.report(
                    level.dimension().location() + "|" + pos.toShortString(), e);
            }
        }

        long chunkLoopNanos = System.nanoTime() - methodStartNanos - capabilityNanos - containerNanos;
        PerfMetrics.recordBlockScanPhase("chunk_loop", chunkLoopNanos);
        return hasContainer ? processed : -1;
    }

    private void onRegisterPayloadHandler(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(LivingTagPacket.ID.getNamespace()).versioned("1.1.0");
        registrar.playToServer(LivingTagPacket.TYPE, LivingTagPacket.STREAM_CODEC, LivingTagPacket::handle);
        registrar.playToServer(HopperDirectionPacket.TYPE, HopperDirectionPacket.STREAM_CODEC, HopperDirectionPacket::handle);
        registrar.playToServer(SlotDirectionPacket.TYPE, SlotDirectionPacket.STREAM_CODEC, SlotDirectionPacket::handle);
        registrar.playToServer(GuiInteractionPacket.TYPE, GuiInteractionPacket.STREAM_CODEC, GuiInteractionPacket::handle);
        registrar.playToServer(com.qiqi.li.network.ContainerMenuInfoRequestPacket.TYPE,
            com.qiqi.li.network.ContainerMenuInfoRequestPacket.STREAM_CODEC,
            com.qiqi.li.network.ContainerMenuInfoRequestPacket::handle);
        registrar.playToClient(com.qiqi.li.network.ContainerMenuInfoPacket.TYPE,
            com.qiqi.li.network.ContainerMenuInfoPacket.STREAM_CODEC,
            com.qiqi.li.network.ContainerMenuInfoPacket::handle);
        registrar.playToServer(com.qiqi.li.network.ContainerPassiveScanTogglePacket.TYPE,
            com.qiqi.li.network.ContainerPassiveScanTogglePacket.STREAM_CODEC,
            com.qiqi.li.network.ContainerPassiveScanTogglePacket::handle);
        registrar.playToServer(com.qiqi.li.network.ContainerPassiveScanQueryPacket.TYPE,
            com.qiqi.li.network.ContainerPassiveScanQueryPacket.STREAM_CODEC,
            com.qiqi.li.network.ContainerPassiveScanQueryPacket::handle);
        registrar.playToClient(com.qiqi.li.network.ContainerPassiveScanStatePacket.TYPE,
            com.qiqi.li.network.ContainerPassiveScanStatePacket.STREAM_CODEC,
            com.qiqi.li.network.ContainerPassiveScanStatePacket::handle);
        registrar.playToClient(CarriedUpdatePacket.TYPE, CarriedUpdatePacket.STREAM_CODEC, CarriedUpdatePacket::handle);
        registrar.playToClient(EnderChannelSyncPacket.TYPE, EnderChannelSyncPacket.STREAM_CODEC, EnderChannelSyncPacket::handle);
        registrar.playToClient(LivingMapMetadataPacket.TYPE, LivingMapMetadataPacket.STREAM_CODEC, LivingMapMetadataPacket::handle);
        registrar.playToServer(LivingMapGuiTeleportPacket.TYPE, LivingMapGuiTeleportPacket.STREAM_CODEC, LivingMapGuiTeleportPacket::handle);
        registrar.playToServer(LivingChestAccessPacket.TYPE, LivingChestAccessPacket.STREAM_CODEC, LivingChestAccessPacket::handle);
        // 活工具：左键空气清除挖掘记忆（服务端感知不到左键空气，需客户端告知）
        registrar.playToServer(ToolMemoryClearPacket.TYPE, ToolMemoryClearPacket.STREAM_CODEC, ToolMemoryClearPacket::handle);
        // 活工具/活武器射线微调：背包界面点击玩家小人（左键=起点锚点/重置，右键=朝向跟随切换）
        registrar.playToServer(ToolRayTuningPacket.TYPE, ToolRayTuningPacket.STREAM_CODEC, ToolRayTuningPacket::handle);
        // 服务端 → 客户端：下发容器运行时数据（由 ContainerRuntimeCache.flushToClients 发送）
        registrar.playToClient(LivingItemSyncPacket.TYPE, LivingItemSyncPacket.STREAM_CODEC, LivingItemSyncPacket::handle);
        // 服务端 → 客户端：下发容器流体快照（Q5 渲染轨，FluidFlowServerSync.flushAfterTick 发送）
        registrar.playToClient(FluidFlowSyncPacket.TYPE, FluidFlowSyncPacket.STREAM_CODEC, FluidFlowSyncPacket::handle);
        registrar.playToClient(com.qiqi.li.living.domain.portal.PortalSnapshotPacket.TYPE,
            com.qiqi.li.living.domain.portal.PortalSnapshotPacket.STREAM_CODEC,
            com.qiqi.li.living.domain.portal.PortalSnapshotPacket::handle);
        // 活工具（K2）：近处方块容器里的活工具清单（位置 + ItemStack），
        // 供客户端渲染记忆射线与（未来的）悬浮模型 —— 不开 GUI 时客户端拿不到箱子内容
        registrar.playToClient(LivingToolHostPacket.TYPE, LivingToolHostPacket.STREAM_CODEC, LivingToolHostPacket::handle);
        // 活信标：近处箱子宿主（位置 + 激活等级），供客户端画垂直光束
        registrar.playToClient(com.qiqi.li.living.domain.beacon.BeaconHostPacket.TYPE,
            com.qiqi.li.living.domain.beacon.BeaconHostPacket.STREAM_CODEC,
            com.qiqi.li.living.domain.beacon.BeaconHostPacket::handle);
        // 活信标：近处玩家宿主（UUID + 等级），供客户端画其它玩家的光束
        registrar.playToClient(com.qiqi.li.living.domain.beacon.BeaconPlayerHostPacket.TYPE,
            com.qiqi.li.living.domain.beacon.BeaconPlayerHostPacket.STREAM_CODEC,
            com.qiqi.li.living.domain.beacon.BeaconPlayerHostPacket::handle);
        // 活信标：实体宿主（实体 UUID + 等级，D-container-25），供客户端画宿主顶面光束
        registrar.playToClient(com.qiqi.li.living.domain.beacon.BeaconEntityHostPacket.TYPE,
            com.qiqi.li.living.domain.beacon.BeaconEntityHostPacket.STREAM_CODEC,
            com.qiqi.li.living.domain.beacon.BeaconEntityHostPacket::handle);
        // 联机可见性（最小版）：近处玩家背包里的无记忆活工具清单（UUID + ItemStack），
        // 供客户端给【其它玩家】画背后的待机环（自己那份不发 —— 本机渲染更实时，且能走挖掘环）
        registrar.playToClient(LivingToolPlayerPacket.TYPE, LivingToolPlayerPacket.STREAM_CODEC, LivingToolPlayerPacket::handle);
        // 活树苗：试种闸门拒绝时下发「这颗种子种不出来」，供容器界面内联提示
        registrar.playToClient(SaplingUnsupportedPacket.TYPE, SaplingUnsupportedPacket.STREAM_CODEC, SaplingUnsupportedPacket::handle);
    }

    /**
     * 玩家打开容器 GUI ⇒ 从菜单的容器槽坐标学这个容器的真实行列（Tier 1.5，2026-10-25）。
     *
     * <p>只在服务端、一次开门一次；安全阀与"规则表答得上就不学"等判据都在
     * {@code ContainerLayoutLearner} 里。</p>
     */
    @SubscribeEvent
    public void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!GameplayConfig.scanBlockContainers()
                && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            OnDemandBlockContainers.getInstance().open(player, event.getContainer());
        }
        com.qiqi.li.living.transfer.ContainerLayoutLearner.onContainerOpen(event);
        sendRuntimeSnapshotOnOpen(event);
    }

    @SubscribeEvent
    public void onContainerClose(PlayerContainerEvent.Close event) {
        if (!GameplayConfig.scanBlockContainers()
                && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            OnDemandBlockContainers.getInstance().close(player, event.getContainer());
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (!GameplayConfig.scanBlockContainers()
                && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            OnDemandBlockContainers.getInstance().close(player, null);
        }
    }

    /**
     * 首包：打开容器时<b>立即</b>下发该容器已有的运行时快照。
     *
     * <p><b>为什么需要</b>：运行时数据只在「变化」时进脏集合并发包
     * （{@code drainDirty} → {@code LivingItemRuntimeSync.flush}）。对稳态容器
     * （活塞缩回后不再动、熔炉烧完后停住）<b>不会再产生脏数据</b>
     * ⇒ 玩家打开容器时客户端拿到的是空缓存，看不到已有状态
     * —— 活塞的伸出态、熔炉的剩余燃料都会「打开界面才消失」。
     * 这个入口原先存在但<b>无调用者</b>（{@code sendSnapshotToPlayer} 的注释写着
     * 「保留给打开容器立即显示」），这里把它接上。</p>
     *
     * <p>⚠️ 空快照不发（{@code sendSnapshotToPlayer} 内的早退）：容器没有运行时数据时
     * 客户端本来也没有；「曾经有、现在被清空」的清理由 {@code drainDirty} 负责
     * （2026-11-03 修：那里原先跳过空快照 ⇒ 客户端残留幽灵状态）。</p>
     */
    private static void sendRuntimeSnapshotOnOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var menu = event.getContainer();
        // 按 E 看自己背包时 menu == inventoryMenu（没有容器槽可言）
        if (menu == null || menu == player.inventoryMenu) return;
        java.util.Set<String> sentKeys = new java.util.HashSet<>();
        var menuEntity = MenuSlotOwners.resolveMenuEntity(menu, null);
        for (var slot : menu.slots) {
            var ctx = com.qiqi.li.living.container.ContainerContexts.resolve(player, slot);
            if (ctx == null) continue;
            String key = ctx.getCacheKey();
            // 非玩家客户端遥测仍是单目标；实体菜单的附加库存不得覆盖主宿主首包。
            if (!shouldSendMenuRuntime(menuEntity, ctx)) continue;
            if (key == null || !sentKeys.add(key)) continue;
            com.qiqi.li.network.LivingItemRuntimeSync.sendSnapshotToPlayer(key, player);
        }
    }

    static boolean shouldSendMenuRuntime(net.minecraft.world.entity.Entity menuEntity,
                                         com.qiqi.li.living.container.ContainerContext context) {
        return menuEntity == null || context instanceof com.qiqi.li.living.container.TickableContainerContext tickable
                    && tickable.getEntity() == menuEntity
                || com.qiqi.li.living.container.ContainerKeys.kindOf(context.getCacheKey())
                    == com.qiqi.li.living.container.ContainerKind.PLAYER_INV;
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        EnderChannelRegistry.getInstance()
            .setServer(event.getServer());
    }

    /**
     * 服务端关闭 —— 清空全部进程级静态缓存。
     *
     * <p>单人游戏中「退出存档 → 进入另一个存档」不会重启 JVM，
     * 若不清理会把上一个世界的路由表、区块缓存与容器级数据带入新世界。</p>
     */
    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        // 清理项由各缓存类**自己在静态块**登记（2026-10-12 改，见 StaticCacheRegistry 类注释），
        // 此处只负责统一执行。
        // 🔴 新增 static 缓存 ⇒ 在**该缓存类自己的 `static {}`** 里登记（与 clear() 同文件），不要往这里加。
        // 容器级数据的落盘规模（2026-10-29 口径：有身份的容器只存 SavedData，不跟区块走）。
        // 一条日志，用来回答「存档为什么越来越大」——身份随物品走，物品被销毁（非取消活化）
        // 时条目会残留，同类模组也如此，我们不做自动回收（判错即误删玩家数据）。
        try {
            LOGGER.info("[容器数据] SavedData 条目={}（有身份容器的容器级数据；孤儿靠取消活化清）",
                com.qiqi.li.living.container.ContainerDataSavedData.get().size());
        } catch (RuntimeException e) {
            LOGGER.warn("[容器数据] 统计失败：{}", e.toString());
        }
        StaticCacheRegistry.runServer(event.getServer());
        LOGGER.info("Cleared living item caches on server stop");
    }

    /**
     * 区块加载事件 —— <b>只登记坐标，绝不碰世界</b>。
     *
     * <p>⚠️ 本事件在区块 FULL 任务<b>内部</b>触发，做任何世界交互（能力查询 / 读方块 /
     * 查方块实体）都可能触发跨模组同步区块加载 ⇒ 主线程自等自。红线说明见
     * {@link ContainerChunkCache#onChunkLoad}。</p>
     *
     * <p>用途：把「待炸账本」里落在该区块的爆炸补上 —— 这是原版 TNT 引信模型
     * （世界只在被观测的地方演化）在爆炸范围上的落地。真正的破坏在
     * {@code ServerTickEvent.Pre} 由 {@link ExplosionLedger#flushAll} 执行。</p>
     */
    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ExplosionLedger.onChunkLoaded(level, event.getChunk().getPos());
        }
    }

    private void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.ItemHandler.ITEM,
            (stack, context) -> {
                if (!LivingItemManager.isLivingItem(stack)) return null;
                if (!LivingChestFunction.isLivingChest(stack)) return null;
                return new LivingChestItemHandler(stack);
            },
            Items.CHEST
        );

        event.registerItem(Capabilities.ItemHandler.ITEM,
            (stack, context) -> {
                if (!LivingItemManager.isLivingItem(stack)) return null;
                if (!LivingEnderChestFunction.isLivingEnderChest(stack)) return null;
                return new LivingEnderChestItemHandler(stack);
            },
            Items.ENDER_CHEST
        );

        // ── 红电对外能量接口（§3.6 v17.5）：宽注册 + 让位 + 铜灯通用电池 ──
        // 宽注册：全部 BlockEntityType（provider 内部判定：非容器/直接实现者/已有主人 → 让位）
        // ⚠️ 与流体同款：provider 只在「容器当前真有活涂蜡铜灯」时发实例 ——
        //    线缆按「能力非 null」判邻居是不是储能，恒发实例会把箱子/机器全认成储能
        //    （2026-10-31，见 ContainerEnergyStorage#resolveProvider）
        net.neoforged.neoforge.capabilities.ICapabilityProvider<BlockEntity, Direction, IEnergyStorage> blockEnergyProvider =
            (be, side) -> com.qiqi.li.living.domain.power.ContainerEnergyStorage.resolveProvider(be, side);
        for (var beType : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, beType, blockEnergyProvider);
        }

        // ── 活铜灯 = 通用电池（双向：电池槽放电 + 充能槽充电，§3.6） ──
        // ⚠️ 必须判活化（与上方活箱子 / 活末影箱同款）：capability 按【原版物品】注册
        // ⇒ 未活化的涂蜡铜灯也会被问到；不判则外部 mod 能给「原版方块」充放电，
        // 绕过「活化 = 进入能量系统」的门槛，且与容器路径的 BulbBank.isBulb 不一致。
        // 2026-10-09 收紧（此前漏判）—— 准入判据在 BulbItemEnergyStorage.of()，
        // 本处只透传（L4 只接线，判据归领域）。
        event.registerItem(Capabilities.EnergyStorage.ITEM,
            (stack, context) -> com.qiqi.li.living.domain.power.BulbItemEnergyStorage.of(stack),
            Items.WAXED_COPPER_BULB, Items.WAXED_EXPOSED_COPPER_BULB,
            Items.WAXED_WEATHERED_COPPER_BULB, Items.WAXED_OXIDIZED_COPPER_BULB);

        // ── 活海绵 = 流体容器物品（设计稿 §2.3：唯一能力面，一堆一罐）──
        // ⚠️ 判活化同款（灯泡 2026-10-09 收紧）：capability 按原版物品注册 ⇒ 未活化海绵也会被
        //    问到；不判则外部 mod 能给「原版海绵」充水，绕过活化门槛。准入在 SpongeItemFluidHandler.of()。
        event.registerItem(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM,
            (stack, context) -> com.qiqi.li.living.domain.sponge.SpongeItemFluidHandler.of(stack),
            Items.SPONGE);

        // ── 海绵垫起的容器级流体能力（⑭，2026-11-02）：管道指着放了湿活海绵的容器抽 / 灌 ──
        // 暴露的是【海绵存量】（封闭缓冲），不是容器水网（规则 7 对源网络仍然成立）。
        // ⚠️ 宽注册只是「谁都能被问到」，provider 按「有湿活海绵」发实例（§10.4 教训：
        //    恒发实例会把管道自身判成储液 ⇒ 整张网络断在假 tank 上）；存在性翻转由
        //    SpongeRegistration 注册的边沿钩子驱动 invalidateCapabilities。
        net.neoforged.neoforge.capabilities.ICapabilityProvider<BlockEntity, Direction, net.neoforged.neoforge.fluids.capability.IFluidHandler> spongeBlockProvider =
            (be, side) -> com.qiqi.li.living.domain.sponge.SpongeContainerFluidHandler.resolveProvider(be, side);
        for (var beType : BuiltInRegistries.BLOCK_ENTITY_TYPE) {
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                beType, spongeBlockProvider);
        }

        LOGGER.info("Registered living item capabilities");
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            ExplosionLedger.onChunkUnloaded(serverLevel, event.getChunk().getPos());
            EnderChannelRegistry.getInstance()
                .onChunkUnload(serverLevel, event.getChunk().getPos());
        }
    }
}