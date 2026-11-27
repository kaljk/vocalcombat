package com.vocalcombat.mod.voice;

import com.mojang.logging.LogUtils;
import com.vocalcombat.mod.client.VocalConfig;
import org.slf4j.Logger;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Захват микрофона через Java Sound API (TargetDataLine) в отдельном потоке.
 * Всё считается локально, звук никуда не отправляется.
 * Микрофон включён только пока открыт экран боя или калибровки.
 */
public final class MicrophoneInputManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final MicrophoneInputManager INSTANCE = new MicrophoneInputManager();

    public static final float SAMPLE_RATE = 44100f;
    public static final int WINDOW = 2048; // окно анализа (~46 мс)
    public static final int HOP = 1024;    // шаг (~23 мс)
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);

    private final PitchDetector detector = new PitchDetector(SAMPLE_RATE, WINDOW);

    private volatile PitchFrame latest = PitchFrame.SILENCE;
    private volatile Consumer<PitchFrame> listener;
    private volatile float noiseThreshold = 0.02f;
    private volatile float gain = 1.0f;
    private volatile float minConfidence = 0.55f;
    private volatile String lastError = "";

    private TargetDataLine line;
    private volatile boolean running;

    private MicrophoneInputManager() {}

    public static MicrophoneInputManager get() {
        return INSTANCE;
    }

    /** Названия устройств, которые умеют записывать в нужном формате. */
    public static List<String> listDevices() {
        List<String> names = new ArrayList<>();
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            try {
                if (AudioSystem.getMixer(mi).isLineSupported(info)) {
                    names.add(mi.getName());
                }
            } catch (Exception ignored) {
            }
        }
        return names;
    }

    public void setListener(Consumer<PitchFrame> l) {
        this.listener = l;
    }

    public void setGain(float v) {
        this.gain = v;
    }

    public void setNoiseThreshold(float v) {
        this.noiseThreshold = v;
    }

    public PitchFrame latest() {
        return latest;
    }

    public String lastError() {
        return lastError;
    }

    public boolean isRunning() {
        return running;
    }

    /** Открывает микрофон, если он ещё не открыт. Возвращает false, если не получилось. */
    public synchronized boolean ensureStarted() {
        if (running) return true;
        noiseThreshold = VocalConfig.get().noiseGate;
        gain = VocalConfig.get().micGain;
        TargetDataLine l = null;
        try {
            l = openLine(VocalConfig.get().micDevice);
            l.open(FORMAT, HOP * 2 * 4);
            l.start();
        } catch (Exception ex) {
            lastError = String.valueOf(ex.getMessage());
            LOGGER.warn("[VocalCombat] Cannot open microphone: {}", ex.toString());
            if (l != null) l.close();
            return false;
        }
        line = l;
        running = true;
        final TargetDataLine mine = l;
        Thread t = new Thread(() -> loop(mine), "VocalCombat-Mic");
        t.setDaemon(true);
        t.start();
        return true;
    }

    public synchronized void stop() {
        running = false;
        listener = null;
        latest = PitchFrame.SILENCE;
        if (line != null) {
            line.stop();
            line.close();
            line = null;
        }
    }

    private static TargetDataLine openLine(String deviceName) throws Exception {
        if (deviceName != null && !deviceName.isEmpty()) {
            for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
                if (mi.getName().equals(deviceName)) {
                    return AudioSystem.getTargetDataLine(FORMAT, mi);
                }
            }
            LOGGER.warn("[VocalCombat] Device '{}' not found, using default", deviceName);
        }
        return AudioSystem.getTargetDataLine(FORMAT);
    }

    private void loop(TargetDataLine mine) {
        byte[] bytes = new byte[HOP * 2];
        float[] window = new float[WINDOW];
        while (running && line == mine) {
            int n;
            try {
                n = mine.read(bytes, 0, bytes.length);
            } catch (Exception ex) {
                break;
            }
            if (n <= 0) continue;
            long nanos = System.nanoTime();
            int s = n / 2;

            System.arraycopy(window, s, window, 0, WINDOW - s);
            double sum = 0;
            for (int i = 0; i < s; i++) {
                short v = (short) ((bytes[2 * i + 1] << 8) | (bytes[2 * i] & 0xFF));
                float f = Math.max(-1f, Math.min(1f, v / 32768f * gain));
                window[WINDOW - s + i] = f;
                sum += f * f;
            }
            float rms = (float) Math.sqrt(sum / s);

            PitchFrame frame;
            try {
                frame = detector.analyze(window, rms, noiseThreshold, minConfidence, nanos);
            } catch (Exception ex) {
                frame = new PitchFrame(-1f, -1f, 0f, rms, nanos);
            }
            latest = frame;
            Consumer<PitchFrame> l = listener;
            if (l != null) {
                try {
                    l.accept(frame);
                } catch (Exception ex) {
                    LOGGER.warn("[VocalCombat] listener failed", ex);
                }
            }
        }
    }
}
