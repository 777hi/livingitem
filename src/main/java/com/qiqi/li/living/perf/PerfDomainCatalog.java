package com.qiqi.li.living.perf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 性能报告的活物品领域目录（22 个 {@code living/domain/<id>} 包 + 其他 / 未分类）。
 *
 * <p>领域身份只服务于性能聚合，不进入玩法 API；新增内置功能时把它的功能 ID 登记到对应领域，
 * 未登记的功能统一归入 {@link #OTHER_ID}，不丢弃统计。</p>
 */
final class PerfDomainCatalog {

    static final String OTHER_ID = "other";
    static final Domain OTHER = new Domain(OTHER_ID, "其他 / 未分类", List.of());

    record Domain(String id, String label, List<String> functionIds) {
        Domain {
            functionIds = List.copyOf(functionIds);
        }
    }

    private static final List<Domain> BUILTIN = List.of(
        new Domain("backpack", "活背包", List.of("living_backpack")),
        new Domain("battle", "活战斗 / 不详之瓶", List.of("living_battle", "living_bottle")),
        new Domain("beacon", "活信标", List.of("living_beacon")),
        new Domain("brewing", "活酿造台", List.of("living_brewing_stand")),
        new Domain("chest", "活箱子", List.of("living_chest")),
        new Domain("ender", "活末影箱", List.of("living_ender_chest")),
        new Domain("farmland", "活耕地", List.of("living_farmland")),
        new Domain("furnace", "活熔炉", List.of("living_furnace")),
        new Domain("hopper", "活漏斗", List.of("living_hopper")),
        new Domain("maid", "活魂符", List.of("living_soul_slab")),
        new Domain("map", "活地图 / 末影珍珠", List.of("living_map", "living_ender_pearl")),
        new Domain("piston", "活活塞", List.of("living_piston")),
        new Domain("portal", "活地狱门", List.of("living_nether_portal")),
        new Domain("power", "活涂蜡铜块", List.of("living_waxed_copper")),
        new Domain("prick", "活仙人掌尖刺", List.of("living_prick")),
        new Domain("redstone", "活红石", List.of(
            "living_redstone", "living_redstone_torch", "living_repeater", "living_comparator",
            "living_observer", "living_button", "living_lever", "living_redstone_block",
            "living_redstone_lamp", "living_copper")),
        new Domain("sapling", "活树苗", List.of("living_sapling")),
        new Domain("sponge", "活海绵", List.of("living_sponge")),
        new Domain("stalk", "活甘蔗 / 活仙人掌", List.of("living_stalk")),
        new Domain("tnt", "活TNT", List.of("living_tnt", "living_flint_and_steel")),
        new Domain("tools", "活工具", List.of("living_tool")),
        new Domain("water", "活流体 / 水车", List.of("living_fluid", "living_bucket", "living_water_wheel"))
    );

    private static final List<Domain> ALL;
    private static final Map<String, Domain> BY_FUNCTION;

    static {
        List<Domain> all = new ArrayList<>(BUILTIN);
        all.add(OTHER);
        ALL = List.copyOf(all);
        Map<String, Domain> byFunction = new LinkedHashMap<>();
        for (Domain domain : BUILTIN) {
            for (String functionId : domain.functionIds()) {
                Domain previous = byFunction.putIfAbsent(functionId, domain);
                if (previous != null) {
                    throw new IllegalStateException("功能 ID 同时归属多个领域: " + functionId
                        + " (" + previous.id() + " / " + domain.id() + ")");
                }
            }
        }
        BY_FUNCTION = Map.copyOf(byFunction);
    }

    private PerfDomainCatalog() {}

    /** 目录里的全部领域（内置 + 其他 / 未分类），顺序稳定，供 JSON / 页面展开成员用。 */
    static List<Domain> all() {
        return ALL;
    }

    static List<Domain> builtin() {
        return BUILTIN;
    }

    /** 未知或第三方功能 ID 归入其他 / 未分类。 */
    static Domain domainOf(String functionId) {
        if (functionId == null) return OTHER;
        return BY_FUNCTION.getOrDefault(functionId, OTHER);
    }
}
