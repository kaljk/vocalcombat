package com.vocalcombat.mod;

import com.vocalcombat.mod.client.ClientConfig;
import com.vocalcombat.mod.net.Net;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

@Mod(VocalCombatMod.MODID)
public class VocalCombatMod {
    public static final String MODID = "vocalcombat";

    public VocalCombatMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        Net.register();
    }
}
