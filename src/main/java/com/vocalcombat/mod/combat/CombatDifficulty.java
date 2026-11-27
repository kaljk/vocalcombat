package com.vocalcombat.mod.combat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Сложность и длительность поединка целиком определяются максимальным HP моба.
 * Игрок её не выбирает. Функция чистая и одинаковая на клиенте и сервере:
 * обе стороны считают один и тот же результат из entity.getMaxHealth().
 *
 * Шкала (по HP):
 *   <= 10   слабые (курица 4, овца 8, свинья/корова 10)  10..15 с, лёгкий режим
 *   11..50  обычные (паук 16, зомби/скелет/крипер 20, эндермен 40)  30 с, средняя
 *   51..100 сильные (железный голем 100)  30..45 с
 *   101..199 очень сильные  45..60 с
 *   >= 200  боссы (дракон 200, визер 300, варден 500)  60 с, максимальная
 */
public record CombatDifficulty(
        Level level,
        float maxHealth,
        int durationSec,          // длительность поединка
        float noteSpeed,          // скорость нот: 1.0 = базовая; на экране видно viewBeats() битов
        int pitchToleranceCents,  // допуск по высоте тона
        float holdRatio,          // окно попадания: какую долю ноты нужно удержать
        float passAccuracy,       // минимальная точность для победы
        float maxMissRatio,       // допустимая доля промахов
        float baseDamage) {       // урон за идеальное исполнение

    public enum Level {
        WEAK("weak", 0xFF55FF55),
        NORMAL("normal", 0xFFFFDD55),
        STRONG("strong", 0xFFFF9944),
        BOSS("boss", 0xFFFF5555);

        private final String id;
        private final int color;

        Level(String id, int color) {
            this.id = id;
            this.color = color;
        }

        public String id() {
            return id;
        }

        public int color() {
            return color;
        }
    }

    public static CombatDifficulty fromMob(Entity e) {
        float hp = e instanceof LivingEntity le ? le.getMaxHealth() : 20f;
        return fromMaxHealth(hp);
    }

    public static CombatDifficulty fromMaxHealth(float maxHealth) {
        float hp = Math.max(1f, maxHealth);
        Level level;
        double seconds, s; // s: «трудность» 0..1
        if (hp <= 10f) {
            double t = clamp01((hp - 4.0) / 6.0);
            level = Level.WEAK;
            seconds = lerp(10, 15, t);
            s = lerp(0.00, 0.15, t);
        } else if (hp <= 50f) {
            double t = clamp01((hp - 10.0) / 40.0);
            level = Level.NORMAL;
            seconds = 30;
            s = lerp(0.30, 0.45, t);
        } else if (hp <= 100f) {
            double t = clamp01((hp - 50.0) / 50.0);
            level = Level.STRONG;
            seconds = lerp(30, 45, t);
            s = lerp(0.50, 0.70, t);
        } else if (hp < 200f) {
            double t = clamp01((hp - 100.0) / 100.0);
            level = Level.STRONG;
            seconds = lerp(45, 60, t);
            s = lerp(0.70, 0.90, t);
        } else {
            level = Level.BOSS;
            seconds = 60;
            s = 1.0;
        }
        return new CombatDifficulty(
                level,
                hp,
                (int) Math.round(seconds),
                (float) lerp(1.0, 1.75, s),
                (int) Math.round(lerp(220, 95, s)),
                (float) lerp(0.40, 0.56, s),
                (float) lerp(0.30, 0.48, s),
                (float) lerp(0.60, 0.35, s),
                (float) lerp(6, 30, s));
    }

    /** Сколько битов видно на дорожке: чем быстрее ноты, тем меньше. */
    public double viewBeats() {
        return 7.0 / noteSpeed;
    }

    /** Потолок урона, который сервер примет от клиента за этот бой. */
    public float maxDamage() {
        return baseDamage * 1.6f;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
