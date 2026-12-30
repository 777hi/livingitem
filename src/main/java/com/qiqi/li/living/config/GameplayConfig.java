package com.qiqi.li.living.config;

import com.qiqi.li.logging.ModLog;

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
 *
 * <h3>活 TNT 爆炸参数</h3>
 * <p>{@code tnt.normal_max_tnt} / {@code tnt.high_yield_max_tnt} 是三种爆炸模式的当量分界（含上限值），
 * {@code tnt.max_explosion_tnt} 是允许爆炸的最大当量（超过时引信走完也不炸、保留物品，0 = 不限）。
 * 分界只影响模式判定，不改半径 / 引信公式；两项分界顺序非法时告警并回退默认值。</p>
 */
public final class GameplayConfig {

    public static final ModConfigSpec SPEC;

    // ── 活 TNT 爆炸参数默认值与范围 ───────────────────────────────────────────
    /** 普通模式上限默认值：一组 TNT（64 颗）。 */
    public static final long DEFAULT_TNT_NORMAL_MAX = 64L;
    /** 高当量模式上限默认值：一个大箱子容量（54 槽 × 64）。 */
    public static final long DEFAULT_TNT_HIGH_YIELD_MAX = 54L * 64L;
    /** 最大爆炸当量默认值：0 = 不限制（保持既有超大当量玩法）。 */
    public static final long DEFAULT_TNT_MAX_EXPLOSION = 0L;

    public static final long MIN_TNT_NORMAL_MAX = 1L;
    public static final long MAX_TNT_NORMAL_MAX = 256L;
    public static final long MIN_TNT_HIGH_YIELD_MAX = 2L;
    public static final long MAX_TNT_HIGH_YIELD_MAX = 10_000L;
    public static final long MIN_TNT_MAX_EXPLOSION = 0L;
    public static final long MAX_TNT_MAX_EXPLOSION = 1_000_000L;

    private static final ModConfigSpec.LongValue TNT_NORMAL_MAX;
    private static final ModConfigSpec.LongValue TNT_HIGH_YIELD_MAX;
    private static final ModConfigSpec.LongValue TNT_MAX_EXPLOSION;

    private static final ModConfigSpec.BooleanValue TNT;
    private static final ModConfigSpec.BooleanValue WATER_WHEEL;
    private static final ModConfigSpec.BooleanValue TOOL_AND_WEAPON;
    private static final ModConfigSpec.BooleanValue BEACON;
    private static final ModConfigSpec.BooleanValue PORTAL;
    private static final ModConfigSpec.BooleanValue SCAN_BLOCK_CONTAINERS;

    /** 读路径只读静态缓存，未加载时保持各自的默认值。 */
    private static volatile long tntNormalMax = DEFAULT_TNT_NORMAL_MAX;
    private static volatile long tntHighYieldMax = DEFAULT_TNT_HIGH_YIELD_MAX;
    private static volatile long tntMaxExplosion = DEFAULT_TNT_MAX_EXPLOSION;
    private static volatile boolean tnt = true;
    private static volatile boolean waterWheel = true;
    private static volatile boolean toolAndWeapon = true;
    private static volatile boolean beacon = true;
    private static volatile boolean portal = true;
    private static volatile boolean scanBlockContainers = true;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment(
                "【活 TNT 爆炸】三档破坏模式的当量分界与最大爆炸当量上限。",
                "分界只决定走哪种破坏方式：普通（逐格替换 + 掉落）/ 高当量（批量改区块 + 无掉落）/ 超级（整区块清空）。",
                "不改爆炸半径（baseRadius×√N）与引信公式（80+20×(√N−1)）。",
                "两项模式分界必须满足 normal_max_tnt < high_yield_max_tnt，否则加载时告警并回退默认 64 / 3456。")
            .translation("living_item.configuration.tnt")
            .push("tnt");

        TNT_NORMAL_MAX = builder.comment(
                "普通模式（逐格替换方块 + 正常掉落）的最大当量，含此值。",
                "默认 64（一组 TNT）；范围 1~256。",
                "调大后单次爆炸要逐个改方块并生成掉落，方块更新与掉落开销会明显上涨。")
            .translation("living_item.configuration.tnt.normal_max_tnt")
            .defineInRange("normal_max_tnt", DEFAULT_TNT_NORMAL_MAX, MIN_TNT_NORMAL_MAX, MAX_TNT_NORMAL_MAX);

        TNT_HIGH_YIELD_MAX = builder.comment(
                "高当量模式（批量改区块 + 无掉落）的最大当量，含此值；大于此值进入超级爆炸（整区块清空）。",
                "必须大于 normal_max_tnt；默认 3456（54×64，一个大箱子）；范围 2~10000。",
                "调高会扩大高当量逐格扫描范围，调低会让整区块清空更早出现。")
            .translation("living_item.configuration.tnt.high_yield_max_tnt")
            .defineInRange("high_yield_max_tnt", DEFAULT_TNT_HIGH_YIELD_MAX, MIN_TNT_HIGH_YIELD_MAX, MAX_TNT_HIGH_YIELD_MAX);

        TNT_MAX_EXPLOSION = builder.comment(
                "允许爆炸的最大当量，含此值；容器内活 TNT 总当量严格大于此值时，引信走完也不爆炸：",
                "不播放声光、不造成伤害、不破坏方块、不消耗物品（引信熄灭并保留物品）。",
                "0 = 不限制；默认 0；范围 0~1000000。")
            .translation("living_item.configuration.tnt.max_explosion_tnt")
            .defineInRange("max_explosion_tnt", DEFAULT_TNT_MAX_EXPLOSION, MIN_TNT_MAX_EXPLOSION, MAX_TNT_MAX_EXPLOSION);

        builder.pop();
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
                "开启时主动扫描已加载区块内方块容器里的活物品；容器多时开销较大。",
                "关闭后只被动扫描玩家打开过且含活物品的容器，或已开启被动扫描的方块容器。",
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
     * <p>宿主位置开关与活 TNT 爆炸参数随重载刷新，方块容器调度方式只在加载时更新。</p>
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
        long normalMax = TNT_NORMAL_MAX.get();
        long highYieldMax = TNT_HIGH_YIELD_MAX.get();
        if (normalMax >= highYieldMax) {
            ModLog.CONTAINER.warn(
                "[活TNT] 配置无效：normal_max_tnt({}) 必须小于 high_yield_max_tnt({})，回退默认值 {}/{}",
                normalMax, highYieldMax, DEFAULT_TNT_NORMAL_MAX, DEFAULT_TNT_HIGH_YIELD_MAX);
            normalMax = DEFAULT_TNT_NORMAL_MAX;
            highYieldMax = DEFAULT_TNT_HIGH_YIELD_MAX;
        }
        tntNormalMax = normalMax;
        tntHighYieldMax = highYieldMax;
        tntMaxExplosion = TNT_MAX_EXPLOSION.get();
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

    /** 普通模式的最大当量（含此值）；超过后进入高当量模式。 */
    public static long tntNormalMaxTnt() {
        return tntNormalMax;
    }

    /** 高当量模式的最大当量（含此值）；超过后进入超级爆炸。 */
    public static long tntHighYieldMaxTnt() {
        return tntHighYieldMax;
    }

    /** 允许爆炸的最大当量（含此值）；0 = 不限制。 */
    public static long tntMaxExplosionTnt() {
        return tntMaxExplosion;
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
