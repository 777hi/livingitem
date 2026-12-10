package com.qiqi.li.living.config;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 玩法开关（{@code SERVER} 型配置，2026-10-24）。
 *
 * <h3>为什么是 SERVER 型</h3>
 * <p>这些开关影响的是**服务端行为**（爆炸 / 应力 / 挖矿 / 光环），客户端必须知道服务端的选择 ——
 * {@code SERVER} 型会**自动同步**给客户端，且可按存档覆盖（{@code world/serverconfig/}）。
 * {@code COMMON} 不同步，联机时客户端不知道服务端开没开。</p>
 *
 * <h3>为什么要把值缓存到静态字段</h3>
 * <p>{@link ModConfigSpec.ConfigValue#get()} 在配置**尚未加载**时会抛异常。
 * 而这些值在 tick 路径上被读（每容器每 tick）⇒ 直接 {@code get()} 既慢又会在
 * "配置还没加载"的窗口里炸。所以：由配置事件写进静态字段，读路径只读字段。
 * 未加载时字段是各自的默认值。</p>
 *
 * <h3>这些开关控制什么</h3>
 * <p>物品形态容器（活背包）**没有自己的世界位置**，它借宿主的位置（`ContainerContext#getHostAnchor`）。
 * 借来干什么，是玩法：背包里的炸弹炸在宿主处、水车给宿主发电、工具用宿主的眼睛挖矿、
 * 信标给宿主开光环。全部**默认开启** —— 关掉时那些功能在活背包里不工作（活 TNT 引信走完即熄灭）。</p>
 */
public final class GameplayConfig {

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue TNT;
    private static final ModConfigSpec.BooleanValue WATER_WHEEL;
    private static final ModConfigSpec.BooleanValue TOOL_AND_WEAPON;
    private static final ModConfigSpec.BooleanValue BEACON;
    private static final ModConfigSpec.BooleanValue PORTAL;
    private static final ModConfigSpec.BooleanValue SCAN_BLOCK_CONTAINERS;

    /** 读路径只读静态缓存，未加载时保持各自的默认值。 */
    private static volatile boolean tnt = true;
    private static volatile boolean waterWheel = true;
    private static volatile boolean toolAndWeapon = true;
    private static volatile boolean beacon = true;
    private static volatile boolean portal = true;
    private static volatile boolean scanBlockContainers = true;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment(
                "【玩法开关】活背包里的活物品能不能借用宿主的位置。",
                "宿主 = 活背包所在的地方（玩家身上 / 箱子 / 实体容器）。",
                "默认全开，关闭属于保守玩法。")
            .translation("living_item.configuration.host_anchor")
            .push("host_anchor");

        TNT = builder.comment(
                "活背包里的活 TNT：开启后炸在宿主处；关闭时引信走完熄灭，挪到别处也不会自爆。")
            .translation("living_item.configuration.host_anchor.tnt")
            .define("tnt", true);

        WATER_WHEEL = builder.comment(
                "活背包里的活水车：开启后向宿主位置输出应力。")
            .translation("living_item.configuration.host_anchor.water_wheel")
            .define("water_wheel", true);

        TOOL_AND_WEAPON = builder.comment(
                "活背包里的活工具 / 活武器：开启后用宿主位置干活。")
            .translation("living_item.configuration.host_anchor.tool_and_weapon")
            .define("tool_and_weapon", true);

        BEACON = builder.comment(
                "活背包里的活信标：开启后用宿主位置开光。")
            .translation("living_item.configuration.host_anchor.beacon")
            .define("beacon", true);

        PORTAL = builder.comment(
                "活背包里的活地狱门：开启后借用宿主位置；关闭或宿主无位置时不能点燃，已有门熄灭。",
                "活地狱门玩法尚未实现，此项仅预留宿主位置配置。")
            .translation("living_item.configuration.host_anchor.portal")
            .define("portal", true);

        builder.pop();
        builder.comment("影响服务器运行开销的设置。")
            .translation("living_item.configuration.performance")
            .push("performance");
        SCAN_BLOCK_CONTAINERS = builder.comment(
                "开启时扫描已加载区块内的方块容器，活物品无需开箱就能开始工作；容器多时开销较大。",
                "关闭时只处理已打开、仍有工作，或通过快捷键开启持续扫描的容器。",
                "切换须重进存档或重启服务器后生效。")
            .translation("living_item.configuration.performance.scan_block_containers")
            .worldRestart()
            .define("scan_block_containers", true);
        builder.pop();
        SPEC = builder.build();
    }

    private GameplayConfig() {}

    /**
     * 注册加载 / 重载监听。
     *
     * <p>宿主位置开关随重载刷新，方块容器调度方式只在加载时更新。</p>
     */
    public static void attach(IEventBus modBus) {
        modBus.addListener(GameplayConfig::onLoading);
        modBus.addListener(GameplayConfig::onReloading);
    }

    private static void onLoading(ModConfigEvent.Loading event) {
        refresh(event);
    }

    private static void onReloading(ModConfigEvent.Reloading event) {
        refresh(event);
    }

    /** 只处理自己的 spec（{@code ModConfigEvent} 是给**所有**配置发的）。 */
    private static void refresh(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) return;
        if (event instanceof ModConfigEvent.Loading) {
            SCAN_BLOCK_CONTAINERS.clearCache();
            scanBlockContainers = SCAN_BLOCK_CONTAINERS.get();
        }
        tnt = TNT.get();
        waterWheel = WATER_WHEEL.get();
        toolAndWeapon = TOOL_AND_WEAPON.get();
        beacon = BEACON.get();
        portal = PORTAL.get();
    }

    // ── 读路径（tick 里调用，只读静态字段）──

    /** 是否主动扫描方块容器；切换须重启服务器或重新进入存档。 */
    public static boolean scanBlockContainers() {
        return scanBlockContainers;
    }

    public static boolean tntUsesHostAnchor() {
        return tnt;
    }

    public static boolean waterWheelUsesHostAnchor() {
        return waterWheel;
    }

    public static boolean toolAndWeaponUsesHostAnchor() {
        return toolAndWeapon;
    }

    public static boolean beaconUsesHostAnchor() {
        return beacon;
    }

    public static boolean portalUsesHostAnchor() {
        return portal;
    }
}
