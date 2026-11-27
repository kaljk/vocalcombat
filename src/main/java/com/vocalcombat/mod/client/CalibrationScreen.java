package com.vocalcombat.mod.client;

import com.vocalcombat.mod.voice.MicrophoneInputManager;
import com.vocalcombat.mod.voice.NoteUtil;
import com.vocalcombat.mod.voice.PitchFrame;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Калибровка: выбор устройства, порог шума, живой индикатор уровня и ноты. */
public class CalibrationScreen extends Screen {
    private final MicrophoneInputManager mic = MicrophoneInputManager.get();
    private List<String> devices = new ArrayList<>();
    private Button deviceButton;
    private final Screen parent;

    public CalibrationScreen() {
        this(null);
    }

    public CalibrationScreen(Screen parent) {
        super(Component.translatable("gui.vocalcombat.calibration"));
        this.parent = parent;
    }

    private static float meter(double v) {
        return (float) Math.min(1.0, Math.sqrt(v / 0.25));
    }

    @Override
    protected void init() {
        devices = new ArrayList<>();
        devices.add("");
        devices.addAll(MicrophoneInputManager.listDevices());

        int cx = width / 2;
        deviceButton = addRenderableWidget(Button.builder(deviceLabel(), b -> cycleDevice())
                .bounds(cx - 150, 40, 300, 20).build());
        addRenderableWidget(new ThresholdSlider(cx - 150, 66, 300, 20));
        addRenderableWidget(Button.builder(octaveLabel(), b -> {
            VocalConfig.get().octaveInvariant = !VocalConfig.get().octaveInvariant;
            VocalConfig.save();
            b.setMessage(octaveLabel());
        }).bounds(cx - 150, 92, 300, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(cx - 100, height - 30, 200, 20).build());

        mic.ensureStarted();
    }

    private Component deviceLabel() {
        String d = VocalConfig.get().micDevice;
        return Component.translatable("gui.vocalcombat.device",
                d.isEmpty() ? Component.translatable("gui.vocalcombat.device.default").getString() : d);
    }

    private Component octaveLabel() {
        return Component.translatable(VocalConfig.get().octaveInvariant
                ? "gui.vocalcombat.octave.on" : "gui.vocalcombat.octave.off");
    }

    private void cycleDevice() {
        int idx = devices.indexOf(VocalConfig.get().micDevice);
        String next = devices.get((idx + 1) % devices.size());
        VocalConfig.get().micDevice = next;
        VocalConfig.save();
        mic.stop();
        mic.ensureStarted();
        deviceButton.setMessage(deviceLabel());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 16, 0xFFFFFF);

        int cx = width / 2;
        int y = 130;
        PitchFrame f = mic.latest();

        g.drawCenteredString(font, Component.translatable("gui.vocalcombat.hint"), cx, y, 0xAAAAAA);
        y += 16;
        g.drawString(font, Component.translatable("gui.vocalcombat.level"), cx - 150, y, 0xFFFFFF);
        y += 12;
        g.fill(cx - 150, y, cx + 150, y + 10, 0x55FFFFFF);
        g.fill(cx - 150, y, cx - 150 + (int) (300 * meter(f.rms())), y + 10, 0xFF55FF55);
        int thrX = cx - 150 + (int) (300 * meter(VocalConfig.get().noiseGate));
        g.fill(thrX, y - 3, thrX + 2, y + 13, 0xFFFF5555);

        y += 26;
        String text = mic.isRunning()
                ? (f.voiced()
                    ? String.format(Locale.ROOT, "%s   %.0f Hz", NoteUtil.solfege((int) Math.round(f.midi())).getString(), f.hz())
                    : Component.translatable("gui.vocalcombat.no_signal").getString())
                : mic.lastError();
        g.drawCenteredString(font, text, cx, y, mic.isRunning() ? 0xFFFFFF : 0xFF5555);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void removed() {
        mic.stop();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private final class ThresholdSlider extends AbstractSliderButton {
        ThresholdSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), toSlider(VocalConfig.get().noiseGate));
            updateMessage();
        }

        private static double toSlider(double thr) {
            return Math.sqrt(Math.max(0.0, (thr - 0.001) / 0.15));
        }

        private static double fromSlider(double v) {
            return 0.001 + 0.15 * v * v;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("gui.vocalcombat.threshold",
                    String.format(Locale.ROOT, "%.3f", fromSlider(value))));
        }

        @Override
        protected void applyValue() {
            double thr = fromSlider(value);
            VocalConfig.get().noiseGate = (float) thr;
            mic.setNoiseThreshold((float) thr);
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            VocalConfig.save();
        }
    }
}
