package com.vocalcombat.mod;

import com.vocalcombat.mod.client.ClientInit;
import com.vocalcombat.mod.net.Net;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;

@Mod(VocalCombatMod.MODID)
public class VocalCombatMod {
    public static final String MODID = "vocalcombat";

    public VocalCombatMod() {
        Net.register();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientInit::registerConfigScreen);
    }
}
