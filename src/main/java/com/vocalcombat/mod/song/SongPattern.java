package com.vocalcombat.mod.song;

import com.vocalcombat.mod.combat.CombatDifficulty;

import java.util.ArrayList;
import java.util.List;

/** Паттерн («песня») для моба. Поля читаются из JSON через Gson, значения по умолчанию — ниже. */
public class SongPattern {
    public String name = "Pattern";
    public int tier = 1;
    public float bpm = 80f;
    public float baseDamage = 6f;
    /** Допустимое отклонение от ноты в центах (100 = полутон). Чем меньше, тем сложнее. */
    public float toleranceCents = 150f;
    /** Какую долю длины ноты нужно держать правильный тон, чтобы засчитать попадание. */
    public float holdRatio = 0.5f;
    /** Минимальная общая точность для победы (0..1). */
    public float passAccuracy = 0.35f;
    public int leadInBeats = 4;
    /** Допустимая доля промахов (1 = без ограничения). Выставляется из CombatDifficulty. */
    public float maxMissRatio = 1f;
    public List<String> entities = new ArrayList<>();
    public List<NoteEvent> notes = new ArrayList<>();

    public static class NoteEvent {
        public float beat;
        public float length = 1f;
        public int midi = 60;
    }

    public double beatMs() {
        return 60000.0 / bpm;
    }

    /** Длительность самой мелодии в секундах (без вступления). */
    public double seconds() {
        return endBeat() * beatMs() / 1000.0;
    }

    /** Копия паттерна с параметрами сложности, посчитанными от HP моба. Ноты общие (только чтение). */
    public SongPattern adapted(CombatDifficulty d) {
        SongPattern c = new SongPattern();
        c.name = name;
        c.tier = tier;
        c.bpm = bpm;
        c.leadInBeats = leadInBeats;
        c.entities = entities;
        c.notes = notes;
        c.baseDamage = d.baseDamage();
        c.toleranceCents = d.pitchToleranceCents();
        c.holdRatio = d.holdRatio();
        c.passAccuracy = d.passAccuracy();
        c.maxMissRatio = d.maxMissRatio();
        return c;
    }

    public double endBeat() {
        double m = 0;
        for (NoteEvent n : notes) m = Math.max(m, n.beat + n.length);
        return m;
    }

    public double centerMidi() {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (NoteEvent n : notes) {
            lo = Math.min(lo, n.midi);
            hi = Math.max(hi, n.midi);
        }
        return (lo + hi) / 2.0;
    }

    public boolean isValid() {
        return bpm > 0 && !notes.isEmpty() && holdRatio > 0 && holdRatio < 1;
    }

    /** Запасной паттерн, если ресурсы не загрузились. */
    public static SongPattern builtin() {
        SongPattern p = new SongPattern();
        p.name = "Builtin";
        int[] midis = {60, 62, 64, 62, 60};
        for (int i = 0; i < midis.length; i++) {
            NoteEvent n = new NoteEvent();
            n.beat = i * 2;
            n.length = 2;
            n.midi = midis[i];
            p.notes.add(n);
        }
        return p;
    }
}
