package com.vocalcombat.mod.net;

import com.vocalcombat.mod.server.BattleServer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Клиент -> сервер: чем закончилась песня. */
public record BattleResultPacket(int mobId, byte result, float damage) {
    public static final byte FAIL = 0;
    public static final byte SUCCESS = 1;
    /** Микрофон недоступен: сервер применяет обычный урон. */
    public static final byte SKIPPED = 2;

    public static void encode(BattleResultPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.mobId);
        buf.writeByte(msg.result);
        buf.writeFloat(msg.damage);
    }

    public static BattleResultPacket decode(FriendlyByteBuf buf) {
        return new BattleResultPacket(buf.readVarInt(), buf.readByte(), buf.readFloat());
    }

    public static void handle(BattleResultPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender != null) {
                BattleServer.handleResult(sender, msg.mobId, msg.result, msg.damage);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
