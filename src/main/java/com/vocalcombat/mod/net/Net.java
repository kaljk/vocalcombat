package com.vocalcombat.mod.net;

import com.vocalcombat.mod.VocalCombatMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(VocalCombatMod.MODID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private Net() {}

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, OpenBattlePacket.class,
                OpenBattlePacket::encode, OpenBattlePacket::decode, OpenBattlePacket::handle);
        CHANNEL.registerMessage(id++, BattleResultPacket.class,
                BattleResultPacket::encode, BattleResultPacket::decode, BattleResultPacket::handle);
    }
}
