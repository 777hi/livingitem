package com.qiqi.li.living.compat.sophisticated;

import com.qiqi.li.living.container.DoubleChestResolvers;
import com.qiqi.li.living.container.ItemFormContainers;
import com.qiqi.li.living.container.LidOpeners;
import com.qiqi.li.living.container.MenuSlotOwners;
import com.qiqi.li.living.interaction.MenuActionAccess;

/** 精妙联动的注册式接线；加载门面只负责模组存在性。 */
public final class SophisticatedRegistration {
    private SophisticatedRegistration() {}

    public static void register() {
        var backpackSource = new SophisticatedBackpackSource();
        MenuSlotOwners.registerMenuResolver(new SophisticatedMenuResolver());
        MenuSlotOwners.registerResolver(backpackSource);
        MenuActionAccess.register(new SophisticatedMenuAccess());
        ItemFormContainers.register(backpackSource);
    }

    public static void registerStorage() {
        var adapter = new SophisticatedStorageAdapter();
        MenuSlotOwners.registerResolver(adapter::resolve);
        MenuSlotOwners.registerMenuResolver(adapter);
        MenuActionAccess.register(adapter);
        ItemFormContainers.register(adapter);
        DoubleChestResolvers.register(new SophisticatedChestResolver());
        LidOpeners.register(new SophisticatedLidOpener());
    }
}
