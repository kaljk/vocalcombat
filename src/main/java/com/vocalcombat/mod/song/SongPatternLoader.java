package com.vocalcombat.mod.song;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import com.vocalcombat.mod.VocalCombatMod;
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
 */
public final class SongPatternLoader implements ResourceManagerReloadListener {
    public static final SongPatternLoader INSTANCE = new SongPatternLoader();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final Random RANDOM = new Random();

    private final Map<ResourceLocation, SongPattern> byEntity = new HashMap<>();
    private final Map<Integer, List<SongPattern>> byTier = new HashMap<>();

    private SongPatternLoader() {}

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        byEntity.clear();
        byTier.clear();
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
                byTier.computeIfAbsent(p.tier, k -> new ArrayList<>()).add(p);
                for (String id : p.entities) {
                    ResourceLocation rl = ResourceLocation.tryParse(id);
                    if (rl != null) byEntity.put(rl, p);
                }
            } catch (Exception ex) {
                LOGGER.warn("[VocalCombat] Failed to load pattern {}: {}", en.getKey(), ex.toString());
            }
        }
        LOGGER.info("[VocalCombat] Loaded {} patterns", byTier.values().stream().mapToInt(List::size).sum());
    }

    /** Подбирает паттерн: по id моба, иначе по «сложности» (максимальному здоровью). */
    public SongPattern forEntity(LivingEntity e) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        SongPattern p = id == null ? null : byEntity.get(id);
        if (p != null) return p;

        float hp = e.getMaxHealth();
        int tier = hp <= 20f ? 1 : (hp <= 80f ? 2 : 3);
        for (int t = tier; t >= 1; t--) {
            List<SongPattern> list = byTier.get(t);
            if (list != null && !list.isEmpty()) return list.get(RANDOM.nextInt(list.size()));
        }
        for (List<SongPattern> list : byTier.values()) {
            if (!list.isEmpty()) return list.get(0);
        }
        return SongPattern.builtin();
    }
}
