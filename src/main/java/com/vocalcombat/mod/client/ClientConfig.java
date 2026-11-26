package com.vocalcombat.mod.client;

import net.minecraftforge.common.ForgeConfigSpec;

/** Клиентские настройки: config/vocalcombat-client.toml */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> DEVICE;
    public static final ForgeConfigSpec.DoubleValue NOISE_THRESHOLD;
    public static final ForgeConfigSpec.BooleanValue OCTAVE_INVARIANT;
    public static final ForgeConfigSpec.IntValue LATENCY_MS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ENABLED = b.comment("Singing combat enabled. If false, combat is vanilla.")
                .define("enabled", true);
        DEVICE = b.comment("Input device name. Empty = system default.")
                .define("device", "");
        NOISE_THRESHOLD = b.comment("Volume (RMS 0..1) below which input is treated as silence.")
                .defineInRange("noiseThreshold", 0.02, 0.001, 0.2);
        OCTAVE_INVARIANT = b.comment("If true, the octave does not matter (a note in any octave counts).")
                .define("octaveInvariant", true);
        LATENCY_MS = b.comment("Microphone latency compensation in milliseconds.")
                .defineInRange("latencyMs", 80, 0, 500);
        SPEC = b.build();
    }

    private ClientConfig() {}
}
