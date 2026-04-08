#!/usr/bin/env python3
"""
Generate a 5-second, 30 fps, 25×25 Glyph Matrix animation:
  Heart (pulse) → Explosion → Sprinkles → "luv u"
Output: heart_animation.json  (< 1 MB)
"""

import json, math, os, random, sys

SIDE = 25
SIZE = SIDE * SIDE
FPS = 30
DURATION_S = 5.0
TOTAL = int(FPS * DURATION_S)  # 150 frames
MAX_B = 2047
CENTER_X, CENTER_Y = 12.0, 10.5

# ── Heart shape ───────────────────────────────────────────────────────

def heart_pixels():
    px = []
    def row(y, *ranges):
        for lo, hi in ranges:
            px.extend((x, y) for x in range(lo, hi + 1))
    row(3,  (5,9),  (15,19))
    row(4,  (3,11), (13,21))
    row(5,  (2,22))
    row(6,  (1,23))
    row(7,  (1,23))
    row(8,  (2,22))
    row(9,  (3,21))
    row(10, (4,20))
    row(11, (5,19))
    row(12, (6,18))
    row(13, (7,17))
    row(14, (8,16))
    row(15, (9,15))
    row(16, (10,14))
    row(17, (11,13))
    row(18, (12,12))
    return px

HEART = heart_pixels()

# ── "luv u" pixel-art text ────────────────────────────────────────────

def luv_u_pixels():
    glyphs = {
        "l": ["#.", "#.", "#.", "#.", "##"],
        "u": ["#.#", "#.#", "#.#", "#.#", ".#."],
        "v": ["#.#", "#.#", "#.#", ".#.", ".#."],
    }
    sequence = [("l", 2), ("u", 3), ("v", 3), (None, 2), ("u", 3)]
    total_w = sum(w for _, w in sequence) + 3  # 3 inter-letter gaps
    sx = (SIDE - total_w) // 2
    sy = (SIDE - 5) // 2
    px, cx = [], sx
    for ch, w in sequence:
        if ch is None:
            cx += w
            continue
        for ri, row in enumerate(glyphs[ch]):
            for ci, c in enumerate(row):
                if c == "#":
                    px.append((cx + ci, sy + ri))
        cx += w + 1
    return px

LUV_U = luv_u_pixels()

# ── Frame helpers ─────────────────────────────────────────────────────

def blank():
    return [0] * SIZE

def set_px(f, x, y, b):
    if 0 <= x < SIDE and 0 <= y < SIDE and b > 0:
        idx = y * SIDE + x
        f[idx] = max(f[idx], min(b, MAX_B))

# ── Phase 1: heart fade-in + breathing pulse (45 frames, 1.5 s) ──────

def phase_heart(frames):
    for i in range(45):
        f = blank()
        if i < 8:
            b = int(MAX_B * (i / 7.0))
        else:
            t = (i - 8) / 37.0
            b = int(MAX_B * (0.82 + 0.18 * math.sin(t * math.pi * 4)))
        for x, y in HEART:
            f[y * SIDE + x] = b
        frames.append(f)

# ── Phase 2: explosion outward (36 frames, 1.2 s) ────────────────────

def phase_explosion(frames):
    random.seed(42)
    particles = []
    for px, py in HEART:
        dx, dy = px - CENTER_X, py - CENTER_Y
        spread = 0.7 + random.random() * 0.6
        particles.append({
            "x": float(px), "y": float(py),
            "vx": dx * 0.20 * spread + (random.random() - 0.5) * 0.5,
            "vy": dy * 0.20 * spread + (random.random() - 0.5) * 0.5,
            "b": MAX_B,
        })
    for _ in range(36):
        f = blank()
        for p in particles:
            p["x"] += p["vx"]
            p["y"] += p["vy"]
            p["vy"] += 0.02  # tiny gravity for natural feel
            p["b"] = max(0, p["b"] - 58)
            set_px(f, round(p["x"]), round(p["y"]), p["b"])
        frames.append(f)

# ── Phase 3: sprinkles (45 frames, 1.5 s) ────────────────────────────

def phase_sprinkles(frames):
    random.seed(777)
    for i in range(45):
        f = blank()
        if i < 12:
            n = 8 + i * 4
        elif i < 28:
            n = 56
        else:
            n = max(4, 56 - (i - 28) * 4)
        for _ in range(n):
            set_px(f, random.randint(0, 24), random.randint(0, 24),
                   random.randint(500, MAX_B))
        frames.append(f)

# ── Phase 4: dark pause (8 frames, ~0.27 s) ──────────────────────────

def phase_pause(frames):
    for _ in range(8):
        frames.append(blank())

# ── Phase 5: "luv u" fade-in + hold (16 frames, ~0.53 s) ────────────

def phase_luv_u(frames):
    for i in range(16):
        f = blank()
        b = int(MAX_B * min(1.0, i / 5.0)) if i < 6 else MAX_B
        for x, y in LUV_U:
            f[y * SIDE + x] = b
        frames.append(f)

# ── Main ──────────────────────────────────────────────────────────────

def main():
    frames = []
    phase_heart(frames)       # 45
    phase_explosion(frames)   # 36
    phase_sprinkles(frames)   # 45
    phase_pause(frames)       #  8
    phase_luv_u(frames)       # 16
    assert len(frames) == TOTAL, f"Expected {TOTAL}, got {len(frames)}"

    out = {
        "fps": FPS,
        "side": SIDE,
        "maxBrightness": MAX_B,
        "totalFrames": TOTAL,
        "durationMs": int(DURATION_S * 1000),
        "phases": [
            {"name": "heart_pulse", "startFrame": 0,   "endFrame": 44},
            {"name": "explosion",   "startFrame": 45,  "endFrame": 80},
            {"name": "sprinkles",   "startFrame": 81,  "endFrame": 125},
            {"name": "pause",       "startFrame": 126, "endFrame": 133},
            {"name": "luv_u",       "startFrame": 134, "endFrame": 149},
        ],
        "frames": frames,
    }

    dst = os.path.join(os.path.dirname(__file__),
                       "..", "app", "src", "main", "assets",
                       "heart_animation.json")
    dst = os.path.normpath(dst)
    with open(dst, "w") as fp:
        json.dump(out, fp, separators=(",", ":"))

    size = os.path.getsize(dst)
    print(f"Wrote {len(frames)} frames → {dst}")
    print(f"File size: {size:,} bytes ({size/1024:.1f} KB)")

if __name__ == "__main__":
    main()
