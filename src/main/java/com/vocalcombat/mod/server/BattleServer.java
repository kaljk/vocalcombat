package com.vocalcombat.mod.server;

import com.vocalcombat.mod.VocalCombatMod;
import com.vocalcombat.mod.combat.CombatDifficulty;
import com.vocalcombat.mod.net.BattleResultPacket;
import com.vocalcombat.mod.net.Net;
import com.vocalcombat.mod.net.OpenBattlePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Серверная часть боя: перехватывает атаки мобов, просит клиент открыть экран пения
 * и применяет урон по результату. Работает и в одиночной игре (встроенный сервер).
 */
@Mod.EventBusSubscriber(modid = VocalCombatMod.MODID)
public final class BattleServer {
    private static final int SESSION_TIMEOUT_TICKS = 20 * 90;
    private static final int GRACE_TICKS = 40;     // неуязвимость после боя
    private static final int MIN_GAP_TICKS = 20;   // антиспам результатов
    private static final float MAX_DAMAGE = 40f;   // потолок урона по результату клиента
    private static final double MAX_DIST_SQ = 8.0 * 8.0;

    private record Session(int mobId, int startTick, float originalAmount, DamageSource source) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Integer> LAST_RESULT = new HashMap<>();
    private static final Set<UUID> BYPASS = new HashSet<>();

    private BattleServer() {}

    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide) return;

        DamageSource src = e.getSource();
        if (!(src.getEntity() instanceof Mob mob) || src.getDirectEntity() != mob) return; // только ближний бой мобов

        UUID id = player.getUUID();
        if (BYPASS.contains(id)) return;
        if (player.isCreative() || player.isSpectator()) return;

        int now = player.server.getTickCount();
        Session s = SESSIONS.get(id);
        if (s != null && now - s.startTick() < SESSION_TIMEOUT_TICKS) {
            e.setCanceled(true); // идёт песня — игрока не бьют
            return;
        }
        Integer last = LAST_RESULT.get(id);
        if (last != null && now - last < GRACE_TICKS) {
            e.setCanceled(true);
            return;
        }

        SESSIONS.put(id, new Session(mob.getId(), now, e.getAmount(), src));
        e.setCanceled(true);
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenBattlePacket(mob.getId()));
    }

    /** Вызывается из BattleResultPacket на серверном потоке. */
    public static void handleResult(ServerPlayer player, int mobId, byte result, float damage) {
        UUID id = player.getUUID();
        int now = player.server.getTickCount();
        Session s = SESSIONS.remove(id);

        if (s == null) {
            // Игрок сам ударил моба: защита от спама результатами
            Integer last = LAST_RESULT.get(id);
            if (last != null && now - last < MIN_GAP_TICKS) return;
        }
        LAST_RESULT.put(id, now);

        if (result == BattleResultPacket.SKIPPED) {
            if (s != null) applyToPlayer(player, s.source(), s.originalAmount());
            return;
        }

        Entity ent = player.level().getEntity(mobId);
        if (!(ent instanceof LivingEntity target) || !target.isAlive()) return;
        if (player.distanceToSqr(target) > MAX_DIST_SQ) return;

        if (result == BattleResultPacket.SUCCESS) {
            float cap = Math.min(MAX_DAMAGE, CombatDifficulty.fromMob(target).maxDamage());
            float dmg = Mth.clamp(damage, 0f, cap);
            if (dmg > 0f) {
                target.hurt(player.damageSources().playerAttack(player), dmg);
            }
        } else {
            float dmg = target.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)
                    ? (float) target.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2f;
            applyToPlayer(player, player.damageSources().mobAttack(target), dmg);
        }
    }

    private static void applyToPlayer(ServerPlayer player, DamageSource source, float amount) {
        UUID id = player.getUUID();
        BYPASS.add(id);
        try {
            player.hurt(source, amount);
        } finally {
            BYPASS.remove(id);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        SESSIONS.remove(id);
        LAST_RESULT.remove(id);
        BYPASS.remove(id);
    }
}
