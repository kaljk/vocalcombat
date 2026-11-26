package com.vocalcombat.mod.voice;

/**
 * Один результат анализа аудиоокна.
 *
 * @param hz         частота основного тона, -1 если голоса нет
 * @param midi       дробный MIDI-номер, -1 если голоса нет
 * @param confidence уверенность алгоритма YIN (0..1)
 * @param rms        громкость окна (0..1)
 * @param nanos      System.nanoTime() в момент получения кадра
 */
public record PitchFrame(float hz, float midi, float confidence, float rms, long nanos) {
    public static final PitchFrame SILENCE = new PitchFrame(-1f, -1f, 0f, 0f, 0L);

    public boolean voiced() {
        return hz > 0f && midi > 0f;
    }
}
