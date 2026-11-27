package com.vocalcombat.mod.client;

import com.vocalcombat.mod.combat.CombatDifficulty;
import com.vocalcombat.mod.net.BattleResultPacket;
import com.vocalcombat.mod.net.Net;
import com.vocalcombat.mod.song.SongPattern;
import com.vocalcombat.mod.song.SongPatternLoader;
import com.vocalcombat.mod.voice.MicrophoneInputManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Точка входа: «триггер боя» -> экран пения. */
public final class ClientBattle {
    private ClientBattle() {}

    public static void open(int mobId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (mc.screen instanceof SingingScreen) return;

        Entity e = mc.level.getEntity(mobId);
        if (!(e instanceof LivingEntity target)) {
            // моб уже исчез — освобождаем серверную сессию
            Net.CHANNEL.sendToServer(new BattleResultPacket(mobId, BattleResultPacket.SKIPPED, 0f));
            return;
        }
        if (!VocalConfig.get().enabled || !MicrophoneInputManager.get().ensureStarted()) {
            mc.player.displayClientMessage(Component.translatable("msg.vocalcombat.no_mic"), true);
            Net.CHANNEL.sendToServer(new BattleResultPacket(mobId, BattleResultPacket.SKIPPED, 0f));
            return;
        }
        CombatDifficulty difficulty = CombatDifficulty.fromMob(target); // только от HP моба, без выбора игрока
        SongPattern pattern = SongPatternLoader.INSTANCE.forEntity(target, difficulty);
        mc.setScreen(new SingingScreen(target, pattern, difficulty));
    }
}
