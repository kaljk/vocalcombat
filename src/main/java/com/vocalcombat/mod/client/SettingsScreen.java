package com.vocalcombat.mod.client;

import com.vocalcombat.mod.voice.MicrophoneInputManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * Экран настроек: микрофон, чувствительность, порог шума, задержка аудио, громкость музыки,
 * подстройка под голос и названия нот. Сложности здесь нет: она зависит только от HP моба.
 */
public class SettingsScreen extends Screen {
    private final Screen parent;
    private final MicrophoneInputManager mic = MicrophoneInputManager.get();
    private List<String> devices = new ArrayList<>();
    private Button deviceButton;

    public SettingsScreen() {
        this(null);
    }

    public SettingsScreen(Screen parent) {
        super(Component.translatable("gui.vocalcombat.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        VocalConfig c = VocalConfig.get();
        devices = new ArrayList<>();
        devices.add("");
        devices.addAll(MicrophoneInputManager.listDevices());

        int w = 150, step = 24, y0 = 36;
        int lx = width / 2 - 155, rx = width / 2 + 5;

        // левая колонка: микрофон
        addRenderableWidget(toggle(lx, y0, w, "gui.vocalcombat.setting.enabled", () -> c.enabled, v -> c.enabled = v));
        deviceButton = addRenderableWidget(Button.builder(deviceLabel(), b -> cycleDevice())
                .bounds(lx, y0 + step, w, 20).build());
        addRenderableWidget(new ValueSlider(lx, y0 + 2 * step, w, 20, "gui.vocalcombat.setting.gain",
                0.25, 4.0, c.micGain,
                v -> String.valueOf(Math.round(v * 100)),
                v -> {
                    c.micGain = (float) v;
                    mic.setGain((float) v);
                }));
        addRenderableWidget(new ValueSlider(lx, y0 + 3 * step, w, 20, "gui.vocalcombat.setting.gate",
                0.002, 0.100, c.noiseGate,
                v -> String.format(Locale.ROOT, "%.3f", v),
                v -> {
                    c.noiseGate = (float) v;
                    mic.setNoiseThreshold((float) v);
                }));
        addRenderableWidget(new ValueSlider(lx, y0 + 4 * step, w, 20, "gui.vocalcombat.setting.offset",
                0, 500, c.audioOffsetMs,
                v -> String.valueOf(Math.round(v)),
                v -> c.audioOffsetMs = (int) Math.round(v)));

        // правая колонка: музыка и удобство
        addRenderableWidget(new ValueSlider(rx, y0, w, 20, "gui.vocalcombat.setting.music",
                0, 1, c.musicVolume,
                v -> String.valueOf(Math.round(v * 100)),
                v -> c.musicVolume = (float) v));
        addRenderableWidget(toggle(rx, y0 + step, w, "gui.vocalcombat.octave", () -> c.octaveInvariant, v -> c.octaveInvariant = v));
        addRenderableWidget(toggle(rx, y0 + 2 * step, w, "gui.vocalcombat.setting.relative", () -> c.relativeMode, v -> c.relativeMode = v));
        addRenderableWidget(toggle(rx, y0 + 3 * step, w, "gui.vocalcombat.setting.names", () -> c.showNoteNames, v -> c.showNoteNames = v));

        int by = y0 + 5 * step + 8;
        addRenderableWidget(Button.builder(Component.translatable("gui.vocalcombat.setting.mic_test"),
                b -> minecraft.setScreen(new CalibrationScreen(this))).bounds(lx, by, w, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(rx, by, w, 20).build());
    }

    private static Button toggle(int x, int y, int w, String keyBase, BooleanSupplier get, Consumer<Boolean> set) {
        return Button.builder(toggleLabel(keyBase, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(toggleLabel(keyBase, get.getAsBoolean()));
        }).bounds(x, y, w, 20).build();
    }

    private static Component toggleLabel(String keyBase, boolean on) {
        return Component.translatable(keyBase + (on ? ".on" : ".off"));
    }

    private Component deviceLabel() {
        String d = VocalConfig.get().micDevice;
        String shown = d.isEmpty() ? Component.translatable("gui.vocalcombat.device.default").getString() : d;
        if (shown.length() > 16) shown = shown.substring(0, 15) + "…";
        return Component.translatable("gui.vocalcombat.device", shown);
    }

    private void cycleDevice() {
        VocalConfig c = VocalConfig.get();
        int idx = devices.indexOf(c.micDevice);
        c.micDevice = devices.get((idx + 1) % devices.size());
        mic.stop();
        deviceButton.setMessage(deviceLabel());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("gui.vocalcombat.setting.difficulty_note"),
                width / 2, height - 24, 0xAAAAAA);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        VocalConfig.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Универсальный слайдер: диапазон min..max, подпись из lang-ключа с форматированным значением. */
    private static final class ValueSlider extends AbstractSliderButton {
        private final String key;
        private final double min, max;
        private final DoubleFunction<String> fmt;
        private final DoubleConsumer setter;

        ValueSlider(int x, int y, int w, int h, String key, double min, double max, double current,
                    DoubleFunction<String> fmt, DoubleConsumer setter) {
            super(x, y, w, h, Component.empty(), (current - min) / (max - min));
            this.key = key;
            this.min = min;
            this.max = max;
            this.fmt = fmt;
            this.setter = setter;
            updateMessage();
        }

        private double mapped() {
            return min + (max - min) * value;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable(key, fmt.apply(mapped())));
        }

        @Override
        protected void applyValue() {
            setter.accept(mapped());
        }
    }
}
