package com.vocalcombat.mod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.vocalcombat.mod.VocalCombatMod;
import com.vocalcombat.mod.song.SongPatternLoader;
import com.vocalcombat.mod.voice.MicrophoneInputManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ClientEvents {
    public static final KeyMapping CALIBRATE_KEY = new KeyMapping(
            "key.vocalcombat.calibrate", InputConstants.KEY_V, "key.categories.vocalcombat");

    private ClientEvents() {}

    /** События игровой шины (Forge bus). */
    @Mod.EventBusSubscriber(modid = VocalCombatMod.MODID, value = Dist.CLIENT)
    public static final class GameBus {

        /** Игрок нажал ЛКМ по мобу: вместо удара открываем экран пения. */
        @SubscribeEvent
        public static void onAttackKey(InputEvent.InteractionKeyMappingTriggered e) {
            if (!e.isAttack()) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null || mc.screen != null) return;
            if (mc.player.isSpectator() || !ClientConfig.ENABLED.get()) return;
            if (!(mc.hitResult instanceof EntityHitResult hit)) return;
            if (!(hit.getEntity() instanceof Mob target) || !target.isAlive()) return;

            if (!MicrophoneInputManager.get().ensureStarted()) return; // нет микрофона: обычный удар

            e.setCanceled(true);
            e.setSwingHand(false);
            ClientBattle.open(((LivingEntity) target).getId());
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            while (CALIBRATE_KEY.consumeClick()) {
                if (mc.screen == null && mc.player != null) {
                    mc.setScreen(new CalibrationScreen());
                }
            }
        }
    }

    /** События мод-шины (регистрации). */
    @Mod.EventBusSubscriber(modid = VocalCombatMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent e) {
            e.register(CALIBRATE_KEY);
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent e) {
            e.registerReloadListener(SongPatternLoader.INSTANCE);
        }
    }
}
