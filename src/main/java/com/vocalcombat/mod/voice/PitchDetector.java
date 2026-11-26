package com.vocalcombat.mod.voice;

import be.tarsos.dsp.pitch.FastYin;
import be.tarsos.dsp.pitch.PitchDetectionResult;

/** Обёртка над TarsosDSP (FastYin): окно сэмплов -> нота. */
public final class PitchDetector {
    private static final float MIN_HZ = 70f;
    private static final float MAX_HZ = 1100f;

    private final FastYin yin;

    public PitchDetector(float sampleRate, int windowSize) {
        // Если FastYin вдруг не подойдёт, можно заменить на be.tarsos.dsp.pitch.Yin (тот же конструктор и getPitch)
        this.yin = new FastYin(sampleRate, windowSize);
    }

    public PitchFrame analyze(float[] window, float rms, float noiseThreshold, float minConfidence, long nanos) {
        if (rms < noiseThreshold) {
            return new PitchFrame(-1f, -1f, 0f, rms, nanos);
        }
        PitchDetectionResult r = yin.getPitch(window);
        float hz = r.getPitch();
        float prob = r.getProbability();
        if (hz < MIN_HZ || hz > MAX_HZ || prob < minConfidence) {
            return new PitchFrame(-1f, -1f, prob, rms, nanos);
        }
        return new PitchFrame(hz, (float) NoteUtil.hzToMidi(hz), prob, rms, nanos);
    }
}
