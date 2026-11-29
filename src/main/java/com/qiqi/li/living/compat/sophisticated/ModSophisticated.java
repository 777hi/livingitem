package com.qiqi.li.living.compat.sophisticated;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.neoforged.fml.ModList;

/** 精妙系列的加载门面；背包和存储独立注册。 */
public final class ModSophisticated {

    public static final String MOD_ID = "sophisticatedbackpacks";

    private static final Logger LOGGER = LoggerFactory.getLogger("LivingItem/Sophisticated");

    private static Boolean loaded;

    private ModSophisticated() {}

    /** 缓存「是否装了精妙背包」。 */
    public static boolean isLoaded() {
        if (loaded == null) {
            loaded = ModList.get().isLoaded(MOD_ID);
        }
        return loaded;
    }

    /** 启动时调用一次（{@code LivingItem#commonSetup}）。 */
    public static void init() {
        if (isLoaded()) {
            SophisticatedRegistration.register();
            LOGGER.info("[ModSophisticated] 已注册精妙背包菜单与物品形态容器来源");
        }
        if (ModList.get().isLoaded("sophisticatedstorage")) {
            SophisticatedRegistration.registerStorage();
            LOGGER.info("[ModSophisticated] 已注册精妙存储菜单与放置态布局");
        }
    }
}
