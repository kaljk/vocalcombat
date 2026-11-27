package com.vocalcombat.mod.client;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/** Клиентская инициализация (вызывается только на Dist.CLIENT). */
public final class ClientInit {
    private ClientInit() {}

    /** Кнопка «Настройки» мода в меню Mods открывает наш экран. */
    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new SettingsScreen(parent)));
    }
}
