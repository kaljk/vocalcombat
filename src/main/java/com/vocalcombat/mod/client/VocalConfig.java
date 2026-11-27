package com.vocalcombat.mod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Клиентские настройки в JSON: config/vocalcombat.json.
 * Настройки сложности здесь НЕТ намеренно: сложность считается от максимального HP моба
 * (см. {@link com.vocalcombat.mod.combat.CombatDifficulty}).
 */
public final class VocalConfig {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static VocalConfig instance;

    /** Включено ли пение в бою. Если нет — бой ванильный. */
    public boolean enabled = true;
    /** Имя устройства ввода, пусто = системное по умолчанию. */
    public String micDevice = "";
    /** Усиление микрофона (чувствительность), 0.25..4. */
    public float micGain = 1.0f;
    /** Порог шума (RMS 0..1), ниже которого звук считается тишиной. */
    public float noiseGate = 0.02f;
    /** Калибровка задержки аудио/микрофона в мс. */
    public int audioOffsetMs = 80;
    /** Громкость музыки 0..1 (используется, когда появится воспроизведение минусовок). */
    public float musicVolume = 0.8f;
    /** Если true, октава не важна. */
    public boolean octaveInvariant = true;
    /** Подстройка тональности под голос: первая нота = тон, в котором игрок начал петь. */
    public boolean relativeMode = true;
    /** Показывать названия нот (до, ре, ми) на дорожке. */
    public boolean showNoteNames = true;

    private VocalConfig() {}

    public static synchronized VocalConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("vocalcombat.json");
    }

    private static VocalConfig load() {
        Path p = path();
        if (Files.isRegularFile(p)) {
            try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                VocalConfig c = GSON.fromJson(r, VocalConfig.class);
                if (c != null) {
                    c.sanitize();
                    return c;
                }
            } catch (Exception ex) {
                LOGGER.warn("[VocalCombat] Cannot read {}: {}", p, ex.toString());
            }
        }
        VocalConfig c = new VocalConfig();
        c.migrateFromToml();
        c.sanitize();
        instance = c;
        save();
        return c;
    }

    /** Один раз переносим значения из старого config/vocalcombat-client.toml (версия 1.0.0). */
    private void migrateFromToml() {
        Path old = FMLPaths.CONFIGDIR.get().resolve("vocalcombat-client.toml");
        if (!Files.isRegularFile(old)) return;
        try {
            List<String> lines = Files.readAllLines(old, StandardCharsets.UTF_8);
            for (String line : lines) {
                String s = line.trim();
                int eq = s.indexOf('=');
                if (s.startsWith("#") || eq < 0) continue;
                String k = s.substring(0, eq).trim();
                String v = s.substring(eq + 1).trim();
                if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length() - 1);
                switch (k) {
                    case "enabled" -> enabled = Boolean.parseBoolean(v);
                    case "device" -> micDevice = v;
                    case "noiseThreshold" -> noiseGate = Float.parseFloat(v);
                    case "octaveInvariant" -> octaveInvariant = Boolean.parseBoolean(v);
                    case "latencyMs" -> audioOffsetMs = Integer.parseInt(v);
                    default -> { }
                }
            }
            LOGGER.info("[VocalCombat] Migrated settings from {}", old.getFileName());
        } catch (Exception ex) {
            LOGGER.warn("[VocalCombat] Migration from TOML failed: {}", ex.toString());
        }
    }

    private void sanitize() {
        if (micDevice == null) micDevice = "";
        micGain = clamp(micGain, 0.25f, 4.0f);
        noiseGate = clamp(noiseGate, 0.002f, 0.2f);
        audioOffsetMs = Math.max(0, Math.min(500, audioOffsetMs));
        musicVolume = clamp(musicVolume, 0f, 1f);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static synchronized void save() {
        VocalConfig c = get();
        Path p = path();
        try {
            Files.createDirectories(p.getParent());
            try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
                GSON.toJson(c, w);
            }
        } catch (Exception ex) {
            LOGGER.warn("[VocalCombat] Cannot save {}: {}", p, ex.toString());
        }
    }
}
