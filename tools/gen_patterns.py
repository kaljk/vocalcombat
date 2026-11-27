#!/usr/bin/env python3
"""Генератор паттернов Vocal Combat (assets/vocalcombat/patterns/gen_*.json).
Запуск из корня проекта:  python3 tools/gen_patterns.py
Детерминирован (seed на паттерн), поэтому результат воспроизводим."""
import json, os, random

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources",
                   "assets", "vocalcombat", "patterns")

SCALES = {
    "major": [0, 2, 4, 5, 7, 9, 11], "minor": [0, 2, 3, 5, 7, 8, 10],
    "pent_major": [0, 2, 4, 7, 9], "pent_minor": [0, 3, 5, 7, 10],
    "dorian": [0, 2, 3, 5, 7, 9, 10], "mixolydian": [0, 2, 4, 5, 7, 9, 10],
}
# ритм одного такта (4 доли); отрицательное число = пауза
RHYTHMS = {
    1: [[2, 2], [1, 1, 2], [2, 1, 1], [4], [1, 1, 1, 1], [2, 1, -1], [1, 1, 1, -1]],
    2: [[1, 1, 1, 1], [1.5, .5, 1, 1], [1, .5, .5, 2], [2, 1, 1], [1, 1, 2],
        [.5, .5, 1, 2], [1, -.5, .5, 1, 1], [1.5, .5, 2]],
    3: [[.5, .5, 1, .5, .5, 1], [.5, .5, .5, .5, 1, 1], [1, .5, .5, .5, .5, 1],
        [.75, .75, .5, .5, .5, 1], [1, .5, .5, 1, -.5, .5], [2, .5, .5, 1],
        [1, 1, .5, .5, 1], [.5, .5, .5, .5, .5, .5, .5, .5]],
}
STEPS = {  # шаг по ступеням -> вес
    1: {-2: .1, -1: .4, 1: .4, 2: .1},
    2: {-3: .07, -2: .15, -1: .28, 0: .1, 1: .28, 2: .15, 3: .07},
    3: {-4: .05, -3: .1, -2: .15, -1: .2, 0: .05, 1: .2, 2: .15, 3: .1, 4: .05},
}
WINDOW = {1: (0, 7), 2: (-3, 9), 3: (-4, 8)}  # диапазон в полутонах от тоники (<= 12: влезает в дорожку)

def pick(rng, weights):
    r, acc = rng.random() * sum(weights.values()), 0
    for k, w in weights.items():
        acc += w
        if r <= acc:
            return k
    return 0

def phrase(rng, scale, tonic, diff, bars, start_deg, end_deg):
    lo, hi = WINDOW[diff]
    n = len(scale)
    midi = lambda d: tonic + scale[d % n] + 12 * (d // n)
    ok = lambda d: lo <= midi(d) - tonic <= hi
    rhythm = [rng.choice(RHYTHMS[diff]) for _ in range(bars)]
    count = sum(1 for r in rhythm for x in r if x > 0)
    degs, d = [start_deg], start_deg
    for i in range(1, count):
        for _ in range(20):
            nd = d + pick(rng, STEPS[diff])
            if ok(nd):
                break
        else:
            nd = d
        d = nd
        degs.append(d)
    degs[-1] = end_deg
    return rhythm, degs

def build(spec):
    rng = random.Random(spec["seed"])
    scale, tonic, diff, bpm, bars = (SCALES[spec["scale"]], spec["tonic"],
                                     spec["diff"], spec["bpm"], spec["bars"])
    n = len(scale)
    midi = lambda d: tonic + scale[d % n] + 12 * (d // n)
    mid_deg = 2 if n == 7 else 1
    dom_deg = 4 if n == 7 else 3
    A = phrase(rng, scale, tonic, diff, 2, 0, mid_deg)
    # A' — тот же ритм, часть ступеней сдвинута на ±1, финал на тонике
    lo, hi = WINDOW[diff]
    inwin = lambda d: lo <= midi(d) - tonic <= hi
    shifted = []
    for i, d in enumerate(A[1]):
        nd = d + (rng.choice([-1, 1]) if rng.random() < .35 and 0 < i < len(A[1]) - 1 else 0)
        shifted.append(nd if inwin(nd) else d)
    shifted[-1] = 0
    A2 = (A[0], shifted)
    B = phrase(rng, scale, tonic, diff, 2, mid_deg, dom_deg)
    form = [A, A2, B, A2]
    notes, beat, bar_i = [], 0.0, 0
    k = 0
    while bar_i < bars:
        rhythm, degs = form[k % 4]
        k += 1
        di = 0
        for bar in rhythm:
            if bar_i >= bars:
                break
            if bar_i == bars - 1:   # финальный такт — длинная тоника
                notes.append({"beat": beat, "length": 3.5, "midi": midi(0)})
                beat += 4.0
                bar_i += 1
                break
            for x in bar:
                if x < 0:
                    beat += -x
                else:
                    notes.append({"beat": beat, "length": x, "midi": midi(degs[di])})
                    di += 1
                    beat += x
            bar_i += 1
    # ограничим длину ноты, чтобы между нотами оставался вдох
    for a, b in zip(notes, notes[1:]):
        a["length"] = round(min(a["length"], b["beat"] - a["beat"]), 3)
    seconds = round(bars * 4 * 60 / bpm, 1)
    return {
        "name": spec["name"], "key": spec["key"], "seconds": seconds, "tier": spec["tier"],
        "bpm": bpm, "baseDamage": spec["dmg"], "toleranceCents": spec["tol"],
        "holdRatio": spec["hold"], "passAccuracy": spec["acc"], "leadInBeats": 4,
        "entities": [], "notes": notes,
    }

def S(file, name, key, scale, tonic, tier, diff, bpm, bars, dmg, tol, hold, acc, seed):
    return dict(file=file, name=name, key=key, scale=scale, tonic=tonic, tier=tier, diff=diff,
                bpm=bpm, bars=bars, dmg=dmg, tol=tol, hold=hold, acc=acc, seed=seed)

SPECS = [
    # tier 1: слабые мобы, ~11-14 c, лёгкий режим, широкий допуск
    S("t1_meadow", "Утренний луг", "C мажор пентатоника", "pent_major", 60, 1, 1, 72, 4, 6, 220, .40, .30, 11),
    S("t1_brook", "Ручеёк", "G мажор", "major", 55, 1, 1, 80, 4, 6, 210, .40, .30, 12),
    S("t1_dusk", "Тихие сумерки", "A минор пентатоника", "pent_minor", 57, 1, 1, 76, 4, 6, 220, .40, .30, 13),
    S("t1_breeze", "Лёгкий бриз", "D миксолидийский", "mixolydian", 62, 1, 1, 84, 4, 7, 200, .40, .32, 14),
    S("t1_hearth", "У очага", "F мажор", "major", 53, 1, 1, 68, 4, 6, 220, .40, .30, 15),
    # tier 2: обычные мобы, ~30 c, средняя сложность
    S("t2_march", "Ночной дозор", "E минор", "minor", 52, 2, 2, 96, 12, 10, 150, .50, .35, 21),
    S("t2_caravan", "Караван", "D дорийский", "dorian", 62, 2, 2, 100, 12, 10, 150, .50, .35, 22),
    S("t2_forge", "Кузница", "C мажор", "major", 60, 2, 2, 112, 14, 11, 140, .50, .36, 23),
    S("t2_tide", "Прилив", "B♭ мажор пентатоника", "pent_major", 58, 2, 2, 88, 11, 10, 150, .50, .35, 24),
    S("t2_rush", "Погоня", "F♯ минор", "minor", 54, 2, 2, 128, 16, 12, 130, .52, .38, 25),
    # tier 3: сильные мобы и боссы, 45-60 c, быстрые ноты, узкий допуск
    S("t3_golem", "Каменное сердце", "A минор", "minor", 57, 3, 2, 128, 24, 18, 120, .52, .40, 31),
    S("t3_citadel", "Цитадель", "D дорийский", "dorian", 50, 3, 3, 144, 27, 20, 110, .55, .42, 32),
    S("t3_ember", "Пепел и пламя", "G♯ минор", "minor", 56, 3, 3, 120, 30, 24, 105, .55, .45, 33),
    S("t3_void", "Бездна", "C♯ дорийский", "dorian", 61, 3, 3, 136, 34, 26, 100, .55, .45, 34),
    S("t3_storm", "Последняя гроза", "E♭ мажор", "major", 51, 3, 3, 152, 38, 30, 100, .56, .48, 35),
]

def fmt(p):
    head = {k: v for k, v in p.items() if k not in ("notes", "entities")}
    lines = ["{"]
    for k, v in head.items():
        lines.append(f'  {json.dumps(k)}: {json.dumps(v, ensure_ascii=False)},')
    lines.append('  "entities": [],')
    lines.append('  "notes": [')
    ns = [f'    {{ "beat": {n["beat"]:g}, "length": {n["length"]:g}, "midi": {n["midi"]} }}' for n in p["notes"]]
    lines.append(",\n".join(ns))
    lines.append("  ]\n}")
    return "\n".join(lines) + "\n"

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for s in SPECS:
        p = build(s)
        with open(os.path.join(OUT, f'gen_{s["file"]}.json'), "w", encoding="utf-8") as f:
            f.write(fmt(p))
        ms = [n["midi"] for n in p["notes"]]
        print(f'{s["file"]:12} tier{p["tier"]} {p["bpm"]:>3}bpm {p["seconds"]:>5}s notes={len(ms):>3} '
              f'range={max(ms)-min(ms):>2}st {p["key"]}')
