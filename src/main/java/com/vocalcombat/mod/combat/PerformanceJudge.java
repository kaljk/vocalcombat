package com.vocalcombat.mod.combat;

import com.vocalcombat.mod.song.SongPattern;
import com.vocalcombat.mod.song.SongPattern.NoteEvent;
import com.vocalcombat.mod.voice.NoteUtil;
import com.vocalcombat.mod.voice.PitchFrame;

/**
 * Оценивает исполнение: кадры с микрофона попадают в окно ноты по времени
 * (так проверяется ритм) и сравниваются по высоте (так проверяется нота).
 * Урон за ноту = baseDamage / количество нот * качество * множитель комбо.
 */
public final class PerformanceJudge {
    public static final int PENDING = 0, HIT = 1, MISS = 2;

    private final SongPattern p;
    private final boolean octaveInvariant;
    private final double beatMs;
    private final int n;
    private final int[] total, matched, state;
    private volatile int transpose;
    private int cursor;
    private int combo, maxCombo, hits, misses;
    private double scoreSum, damage;

    public PerformanceJudge(SongPattern pattern, boolean octaveInvariant) {
        this.p = pattern;
        this.octaveInvariant = octaveInvariant;
        this.beatMs = pattern.beatMs();
        this.n = pattern.notes.size();
        this.total = new int[n];
        this.matched = new int[n];
        this.state = new int[n];
    }

    /** Сдвиг всей мелодии в полутонах (подстройка под голос игрока). */
    public void setTranspose(int semitones) {
        this.transpose = semitones;
    }

    /** songMs — время кадра от начала песни (уже с поправкой на задержку микрофона). */
    public synchronized void onFrame(PitchFrame f, double songMs) {
        for (int i = cursor; i < n; i++) {
            NoteEvent ne = p.notes.get(i);
            double s = ne.beat * beatMs;
            double e = (ne.beat + ne.length) * beatMs;
            if (s > songMs) break;
            if (songMs <= e) {
                total[i]++;
                if (f.voiced() && Math.abs(NoteUtil.centsOff(f.midi(), ne.midi + transpose, octaveInvariant)) <= p.toleranceCents) {
                    matched[i]++;
                }
            }
        }
    }

    /** Закрывает ноты, время которых уже прошло. */
    public synchronized void advance(double songMs) {
        while (cursor < n) {
            NoteEvent ne = p.notes.get(cursor);
            double e = (ne.beat + ne.length) * beatMs;
            if (songMs < e + 60) break;
            finalizeNote(cursor++);
        }
    }

    public synchronized void finishAll() {
        while (cursor < n) finalizeNote(cursor++);
    }

    private void finalizeNote(int i) {
        float ratio = total[i] == 0 ? 0f : matched[i] / (float) total[i];
        if (ratio >= p.holdRatio) {
            state[i] = HIT;
            hits++;
            combo++;
            maxCombo = Math.max(maxCombo, combo);
            float q = 0.6f + 0.4f * Math.min(1f, (ratio - p.holdRatio) / Math.max(0.01f, 1f - p.holdRatio));
            double mult = 1.0 + Math.min(combo, 10) * 0.05;
            scoreSum += q;
            damage += p.baseDamage / n * q * mult;
        } else {
            state[i] = MISS;
            misses++;
            combo = 0;
        }
    }

    public synchronized int state(int i) {
        return state[i];
    }

    public synchronized int combo() {
        return combo;
    }

    public synchronized int maxCombo() {
        return maxCombo;
    }

    public synchronized int hits() {
        return hits;
    }

    public synchronized int misses() {
        return misses;
    }

    public synchronized double accuracy() {
        return scoreSum / n;
    }

    public synchronized double damage() {
        return damage;
    }

    public synchronized boolean passed() {
        return accuracy() >= p.passAccuracy && misses <= p.maxMissRatio * n;
    }
}
