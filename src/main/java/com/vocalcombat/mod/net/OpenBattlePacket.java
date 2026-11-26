package com.vocalcombat.mod.net;

import com.vocalcombat.mod.client.ClientBattle;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Сервер -> клиент: моб атакует игрока, открой экран пения. */
public record OpenBattlePacket(int mobId) {

    public static void encode(OpenBattlePacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.mobId);
    }

    public static OpenBattlePacket decode(FriendlyByteBuf buf) {
        return new OpenBattlePacket(buf.readVarInt());
    }

    public static void handle(OpenBattlePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientBattle.open(msg.mobId)));
        ctx.get().setPacketHandled(true);
    }
}
