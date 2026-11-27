package com.vocalcombat.mod.client;

import com.vocalcombat.mod.combat.CombatDifficulty;
import com.vocalcombat.mod.combat.PerformanceJudge;
import com.vocalcombat.mod.net.BattleResultPacket;
import com.vocalcombat.mod.net.Net;
import com.vocalcombat.mod.song.SongPattern;
import com.vocalcombat.mod.song.SongPattern.NoteEvent;
import com.vocalcombat.mod.voice.MicrophoneInputManager;
import com.vocalcombat.mod.voice.NoteUtil;
import com.vocalcombat.mod.voice.PitchFrame;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Экран пения: ноты летят справа налево к белой линии, маркер на линии показывает
 * текущую высоту голоса игрока. Вертикальная ось — высота тона.
 *
 * Подстройка под голос (relativeMode): в конце вступления игрок поёт «ааа» в удобном тоне,
 * этот тон становится первой нотой, вся мелодия сдвигается на нужное число полутонов.
 * Знать ноты не нужно: важно только повторять «выше / ниже» относительно первой ноты.
 */
public class SingingScreen extends Screen {
    private enum Phase { PLAYING, RESULT }

    private static final double SEMI_RANGE = 16.0;  // сколько полутонов по вертикали
    private static final double ANCHOR_WINDOW_BEATS = 3.0; // за сколько битов до первой ноты слушаем тон игрока

    private final LivingEntity target;
    private final int targetId;
    private final SongPattern pattern;
    private final CombatDifficulty difficulty;
    private final PerformanceJudge judge;
    private final MicrophoneInputManager mic = MicrophoneInputManager.get();

    private final long startNanos = System.nanoTime();
    private final double beatMs, leadInMs, lastEndMs, firstNoteMs, viewBeats;
    private final boolean octInv, relative, showNames;
    private final int latencyMs;

    private volatile double center;
    private volatile int transpose;
    private volatile boolean anchored;
    private final List<Float> anchorSamples = new ArrayList<>();

    private Phase phase = Phase.PLAYING;
    private int resultTicks;
    private boolean sent;
    private boolean passed;
    private double finalDamage;

    public SingingScreen(LivingEntity target, SongPattern pattern, CombatDifficulty difficulty) {
        super(Component.translatable("gui.vocalcombat.singing"));
        this.target = target;
        this.targetId = target.getId();
        this.pattern = pattern;
        this.difficulty = difficulty;
        VocalConfig cfg = VocalConfig.get();
        this.octInv = cfg.octaveInvariant;
        this.latencyMs = cfg.audioOffsetMs;
        this.relative = cfg.relativeMode;
        this.showNames = cfg.showNoteNames;
        this.judge = new PerformanceJudge(pattern, octInv);
        this.beatMs = pattern.beatMs();
        this.leadInMs = pattern.leadInBeats * beatMs;
        this.lastEndMs = pattern.endBeat() * beatMs;
        this.firstNoteMs = pattern.notes.get(0).beat * beatMs;
        this.viewBeats = difficulty.viewBeats();
        this.center = pattern.centerMidi();
        this.anchored = !relative;
        mic.setListener(this::onFrame);
    }

    // ---- время ----

    private double nowSongMs() {
        return (System.nanoTime() - startNanos) / 1_000_000.0 - leadInMs;
    }

    private void onFrame(PitchFrame f) {
        if (phase != Phase.PLAYING) return;
        double songMs = (f.nanos() - startNanos) / 1_000_000.0 - leadInMs - latencyMs;
        if (!anchored) collectAnchor(f, songMs);
        judge.onFrame(f, songMs);
    }

    // ---- подстройка под голос ----

    private synchronized void collectAnchor(PitchFrame f, double songMs) {
        if (anchored) return;
        if (songMs >= firstNoteMs - 0.1 * beatMs) {
            lockAnchor();
            return;
        }
        if (f != null && f.voiced() && songMs >= firstNoteMs - ANCHOR_WINDOW_BEATS * beatMs) {
            anchorSamples.add(f.midi());
        }
    }

    /** Берёт медианный тон, спетый перед первой нотой, и сдвигает всю мелодию на разницу. */
    private void lockAnchor() {
        int first = pattern.notes.get(0).midi;
        int shift = 0;
        if (anchorSamples.size() >= 4) {
            List<Double> diffs = new ArrayList<>();
            for (float m : anchorSamples) {
                double d = m - first;
                if (octInv) {
                    d = ((d % 12.0) + 12.0) % 12.0;
                    if (d > 6.0) d -= 12.0;
                }
                diffs.add(d);
            }
            Collections.sort(diffs);
            shift = (int) Math.round(diffs.get(diffs.size() / 2));
        }
        transpose = shift;
        judge.setTranspose(shift);
        center = pattern.centerMidi() + shift;
        anchored = true;
    }

    // ---- логика ----

    @Override
    public void tick() {
        if (phase == Phase.PLAYING) {
            double songMs = nowSongMs() - latencyMs;
            if (!anchored) collectAnchor(null, songMs); // страховка, если кадры с микрофона не приходят
            judge.advance(songMs);
            if (songMs >= lastEndMs + 120) finish();
        } else if (++resultTicks > 50) {
            onClose();
        }
    }

    private void finish() {
        judge.finishAll();
        passed = judge.passed();
        finalDamage = passed ? judge.damage() : 0.0;
        phase = Phase.RESULT;
        mic.stop();
        sendResult(passed ? BattleResultPacket.SUCCESS : BattleResultPacket.FAIL, (float) finalDamage);
    }

    private void sendResult(byte result, float damage) {
        if (sent) return;
        sent = true;
        Net.CHANNEL.sendToServer(new BattleResultPacket(targetId, result, damage));
    }

    /** Закрытие экрана до конца песни (Esc) считается провалом. */
    @Override
    public void removed() {
        mic.stop();
        sendResult(BattleResultPacket.FAIL, 0f);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- отрисовка ----

    private int yFor(double midi, int top, int trackH) {
        double t = (midi - (center - SEMI_RANGE / 2)) / SEMI_RANGE;
        t = Math.max(0.0, Math.min(1.0, t));
        return (int) (top + trackH - t * trackH);
    }

    private int activeIndex(double now) {
        for (int i = 0; i < pattern.notes.size(); i++) {
            NoteEvent ne = pattern.notes.get(i);
            if (now >= ne.beat * beatMs && now <= (ne.beat + ne.length) * beatMs) return i;
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);

        int left = 30, right = width - 30;
        int hitX = left + (right - left) / 5;
        int top = height / 2 - 70, bottom = height / 2 + 70;
        int trackH = bottom - top;
        double now = nowSongMs();
        double pxPerMs = (right - hitX) / (beatMs * viewBeats);
        int shift = transpose;

        // заголовок и сложность (считается автоматически от HP моба)
        g.drawCenteredString(font, Component.translatable("gui.vocalcombat.song",
                target.getDisplayName(), pattern.name), width / 2, 10, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("gui.vocalcombat.difficulty",
                Component.translatable("gui.vocalcombat.level." + difficulty.level().id()),
                difficulty.durationSec()), width / 2, 22, difficulty.level().color());

        // прогресс песни
        double prog = Math.max(0.0, Math.min(1.0, now / lastEndMs));
        g.fill(left, 34, right, 38, 0x66FFFFFF);
        g.fill(left, 34, left + (int) ((right - left) * prog), 38, 0xFF55AAFF);

        // дорожка и линии полутонов
        g.fill(left, top, right, bottom, 0xAA101018);
        for (int s = 0; s <= (int) SEMI_RANGE; s++) {
            int y = (int) (bottom - s * trackH / SEMI_RANGE);
            g.fill(left, y, right, y + 1, 0x14FFFFFF);
        }
        g.fill(hitX - 1, top, hitX + 1, bottom, 0xFFFFFFFF);

        // ноты
        int nh = Math.max(8, (int) (trackH / SEMI_RANGE * 1.2));
        int active = activeIndex(now);
        PitchFrame f = mic.latest();
        boolean matching = false;
        double cents = 0;
        if (active >= 0 && f.voiced()) {
            cents = NoteUtil.centsOff(f.midi(), pattern.notes.get(active).midi + shift, octInv);
            matching = Math.abs(cents) <= pattern.toleranceCents;
        }
        for (int i = 0; i < pattern.notes.size(); i++) {
            NoteEvent ne = pattern.notes.get(i);
            double s = ne.beat * beatMs, e = (ne.beat + ne.length) * beatMs;
            int x1 = (int) (hitX + (s - now) * pxPerMs);
            int x2 = (int) (hitX + (e - now) * pxPerMs);
            if (x2 < left || x1 > right) continue;
            x1 = Math.max(x1, left);
            x2 = Math.min(x2, right);
            int y = yFor(ne.midi + shift, top, trackH);
            int color;
            switch (judge.state(i)) {
                case PerformanceJudge.HIT -> color = 0xFF55FF55;
                case PerformanceJudge.MISS -> color = 0xFFFF5555;
                default -> color = (i == active) ? (matching ? 0xFF99FF99 : 0xFFFFDD55) : 0xFF55AAFF;
            }
            g.fill(x1, y - nh / 2, x2, y + nh / 2, color);
            if (showNames && x2 - x1 > 22) {
                g.drawString(font, NoteUtil.solfege(ne.midi + shift), x1 + 3, y - 4, 0xFF000000, false);
            }
        }

        // маркер голоса и подсказка «выше / ниже» (без нот и центов)
        String pitchText = Component.translatable("gui.vocalcombat.no_signal").getString();
        int pitchColor = 0xDDDDDD;
        if (f.voiced()) {
            double m = f.midi();
            if (octInv) {
                double d = (((m - center) % 12.0) + 12.0) % 12.0;
                if (d > 6.0) d -= 12.0;
                m = center + d;
            }
            int y = yFor(m, top, trackH);
            g.fill(hitX - 8, y - 4, hitX + 8, y + 4, matching ? 0xFF00FF66 : 0xFFFFFFFF);
            pitchText = showNames ? NoteUtil.solfege((int) Math.round(f.midi())).getString() : "";
            if (active >= 0) {
                String hintKey = matching ? "gui.vocalcombat.pitch.ok"
                        : (cents > 0 ? "gui.vocalcombat.pitch.lower" : "gui.vocalcombat.pitch.higher");
                pitchText = (pitchText + "   " + Component.translatable(hintKey).getString()).trim();
                pitchColor = matching ? 0x55FF55 : 0xFFAA55;
            }
        }
        g.drawCenteredString(font, pitchText, width / 2, bottom + 8, pitchColor);

        // обратный отсчёт и подсказка для подстройки под голос
        if (now < 0) {
            int beatsLeft = (int) Math.ceil(-now / beatMs);
            g.drawCenteredString(font, String.valueOf(beatsLeft), hitX + 40, top - 14, 0xFFFF55);
            if (relative) {
                g.drawCenteredString(font, Component.translatable("gui.vocalcombat.anchor_hint"),
                        width / 2, top - 28, 0xFFFFAA);
            }
        }

        // HUD
        g.drawString(font, Component.translatable("gui.vocalcombat.combo", judge.combo()), left, bottom + 24, 0xFFFFFF);
        g.drawString(font, Component.translatable("gui.vocalcombat.accuracy",
                String.valueOf(Math.round(judge.accuracy() * 100))), left, bottom + 36, 0xFFFFFF);
        g.drawString(font, Component.translatable("gui.vocalcombat.hits", judge.hits(), judge.misses()),
                left, bottom + 48, 0xFFFFFF);

        // индикатор громкости
        int meterW = 100;
        int lvl = (int) (meterW * Math.min(1.0, Math.sqrt(f.rms() / 0.25)));
        g.fill(right - meterW, bottom + 26, right, bottom + 32, 0x55FFFFFF);
        g.fill(right - meterW, bottom + 26, right - meterW + lvl, bottom + 32, 0xFF55FF55);

        // итог
        if (phase == Phase.RESULT) {
            g.fill(0, height / 2 - 28, width, height / 2 + 28, 0xCC000000);
            g.drawCenteredString(font, Component.translatable(passed
                    ? "gui.vocalcombat.result.success" : "gui.vocalcombat.result.fail"),
                    width / 2, height / 2 - 18, passed ? 0x55FF55 : 0xFF5555);
            g.drawCenteredString(font, Component.translatable("gui.vocalcombat.result.damage",
                    String.format(Locale.ROOT, "%.1f", finalDamage)), width / 2, height / 2 + 2, 0xFFFFFF);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }
}
