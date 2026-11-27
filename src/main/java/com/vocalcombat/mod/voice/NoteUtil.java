package com.vocalcombat.mod.voice;

import net.minecraft.network.chat.Component;

/** Вспомогательные функции для работы с нотами (MIDI-номера, центы, названия). */
public final class NoteUtil {
    private static final String[] NAMES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    private NoteUtil() {}

    public static double hzToMidi(double hz) {
        return 69.0 + 12.0 * Math.log(hz / 440.0) / Math.log(2.0);
    }

    /** Название ноты без октавы: «до», «ре#»... Через lang-ключи, чтобы не заставлять игрока знать латиницу (C, D, E). */
    public static Component solfege(int midi) {
        return Component.translatable("note.vocalcombat." + (((midi % 12) + 12) % 12));
    }

    public static String name(int midi) {
        int pc = ((midi % 12) + 12) % 12;
        return NAMES[pc] + (Math.floorDiv(midi, 12) - 1);
    }

    /**
     * Отклонение спетой ноты от целевой в центах (100 центов = полутон).
     * При octaveInvariant октава не важна: сравниваются только ноты внутри октавы,
     * результат лежит в диапазоне [-600, 600].
     */
    public static double centsOff(double sungMidi, int targetMidi, boolean octaveInvariant) {
        double d = (sungMidi - targetMidi) * 100.0;
        if (octaveInvariant) {
            d = ((d % 1200.0) + 1200.0) % 1200.0;
            if (d > 600.0) d -= 1200.0;
        }
        return d;
    }
}
