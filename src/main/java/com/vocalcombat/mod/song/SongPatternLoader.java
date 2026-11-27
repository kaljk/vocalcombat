package com.vocalcombat.mod.song;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import com.vocalcombat.mod.VocalCombatMod;
import com.vocalcombat.mod.combat.CombatDifficulty;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Загружает паттерны из assets/vocalcombat/patterns/*.json (клиентские ресурсы,
 * поэтому паттерны можно менять и ресурспаками).
 * Подбор: длительность и параметры диктует CombatDifficulty (от HP моба),
 * из подходящих по длительности паттернов выбирается случайный.
 */
public final class SongPatternLoader implements ResourceManagerReloadListener {
    public static final SongPatternLoader INSTANCE = new SongPatternLoader();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final Random RANDOM = new Random();
    /** Паттерны, чья длина отличается от лучшей не более чем на столько секунд, считаются равноценными. */
    private static final double DURATION_SLACK_SEC = 3.0;

    private final Map<ResourceLocation, SongPattern> byEntity = new HashMap<>();
    private final List<SongPattern> all = new ArrayList<>();

    private SongPatternLoader() {}

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        byEntity.clear();
        all.clear();
        Map<ResourceLocation, Resource> found = manager.listResources("patterns",
                rl -> rl.getNamespace().equals(VocalCombatMod.MODID) && rl.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> en : found.entrySet()) {
            try (Reader r = en.getValue().openAsReader()) {
                SongPattern p = GSON.fromJson(r, SongPattern.class);
                if (p == null || !p.isValid()) {
                    LOGGER.warn("[VocalCombat] Invalid pattern {}", en.getKey());
                    continue;
                }
                p.notes.sort(Comparator.comparingDouble(n -> n.beat));
                all.add(p);
                for (String id : p.entities) {
                    ResourceLocation rl = ResourceLocation.tryParse(id);
                    if (rl != null) byEntity.put(rl, p);
                }
            } catch (Exception ex) {
                LOGGER.warn("[VocalCombat] Failed to load pattern {}: {}", en.getKey(), ex.toString());
            }
        }
        LOGGER.info("[VocalCombat] Loaded {} patterns", all.size());
    }

    /** Паттерн для моба: длительность и сложность считаются от HP (см. CombatDifficulty). */
    public SongPattern forEntity(LivingEntity e, CombatDifficulty d) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        SongPattern p = id == null ? null : byEntity.get(id); // необязательная привязка к мобу из JSON
        if (p == null) p = pickByDuration(d.durationSec());
        if (p == null) p = SongPattern.builtin();
        return p.adapted(d);
    }

    private SongPattern pickByDuration(double targetSec) {
        double best = Double.MAX_VALUE;
        for (SongPattern p : all) best = Math.min(best, Math.abs(p.seconds() - targetSec));
        List<SongPattern> candidates = new ArrayList<>();
        for (SongPattern p : all) {
            if (Math.abs(p.seconds() - targetSec) <= best + DURATION_SLACK_SEC) candidates.add(p);
        }
        return candidates.isEmpty() ? null : candidates.get(RANDOM.nextInt(candidates.size()));
    }
}
