#!/usr/bin/env python3
"""build_raikou_vfx.py — V2 Modular High-Res BetterModel VFX Generator for RAIKOU.

Faithful frame-by-frame modular architecture derived from sub-second video analysis (07s-62s):
  1. vfx_raikou_crescent_slash  (256x256) — ONE seamless polar-coordinate crescent arc (ZERO petal seams!)
  2. vfx_raikou_lightning_burst (128x128) — Razor jagged bolts, X-spark, sky bolt, ground cracks, wave proj
  3. vfx_raikou_galaxy_dash     (128x128) — 3D 6-fin spear-cone + bright-tipped origin starburst
  4. vfx_raikou_voltaic_orb     (256x256) — Sleek orb + razor-sharp circular slash rings (seamless loop!)
  5. vfx_raikou_void_rift_ground(256x256) — Huge irregular non-circular jagged starry void rift
  6. vfx_raikou_abyssal_impale  (128x128) — Curved dark-violet barbed spikes impaling target inward
  7. vfx_raikou_stance_emblem   (128x128) — Pure hollow 3-comma Mitsudomoe (NO outer circle!) + ground halo
  8. vfx_raikou_galaxy_beam     (128x128) — Sleek 4-plane star-cross prism 18-block dimensional rift beam
  9. vfx_raikou_sky_rift        (256x256) — Massive elongated starry void sky rift (ZERO eyeball!) + seal
 10. vfx_raikou_divine_arm      (256x256) — Colossal Divine Arm + gold bracers + REAL sculpted Galaxy Odachi

All keyframes strictly snapped to 20 TPS (0.05s); zero 100%-linear clips; BetterModel MIT tags.
"""
import base64
import io
import json
import math
import shutil
import uuid as _uuid
from pathlib import Path

import numpy as np
from PIL import Image

PACK_DIR = Path(__file__).resolve().parents[1]
MODELS_DIR = PACK_DIR / "models"
BM_DIR = PACK_DIR / "BetterModel" / "models"

# RAIKOU Electro-Cosmic Palette
VOID_CORE = (9, 4, 20)         # #090414
DEEP_COSMOS = (22, 8, 46)      # #16082E
DEEP_VIOLET = (91, 24, 154)    # #5B189A
ELEC_VIOLET = (139, 47, 201)   # #8B2FC9
NEON_MAG = (217, 70, 239)      # #D946EF
HOT_MAG = (255, 77, 255)       # #FF4DFF
LILAC_GLOW = (252, 231, 255)   # #FCE7FF
PURE_WHITE = (255, 255, 255)   # #FFFFFF
VOLTAIC_GOLD = (253, 230, 138) # #FDE68A
GOLD_RICH = (217, 119, 6)      # #D97706
GOLD_DEEP = (146, 64, 14)      # #92400E
GOLD_MID = (234, 179, 8)       # #EAB308
ARM_PALE = (232, 185, 252)     # pale crystalline lavender-white

ZERO = (0.0, 0.0, 0.0)


def uid():
    return str(_uuid.uuid4())


def snap20(t):
    return round(round(float(t) * 20.0) / 20.0, 2)


def _lerp(c0, c1, t):
    t = max(0.0, min(1.0, float(t)))
    return (
        c0[0] + (c1[0] - c0[0]) * t,
        c0[1] + (c1[1] - c0[1]) * t,
        c0[2] + (c1[2] - c0[2]) * t,
    )


class SpriteAtlas:
    def __init__(self, w=128, h=128):
        self.w = w
        self.h = h
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self._x = 1
        self._y = 1
        self._row_h = 0

    def put(self, arr_rgba, emit_lum=120):
        sh, sw = arr_rgba.shape[:2]
        if self._x + sw + 1 > self.w:
            self._x = 1
            self._y += self._row_h + 1
            self._row_h = 0
        if self._y + sh + 1 > self.h:
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow placing {sw}x{sh} at ({self._x},{self._y})")
        x0, y0 = self._x, self._y
        self._x += sw + 1
        self._row_h = max(self._row_h, sh)
        sp = Image.fromarray(np.clip(arr_rgba, 0, 255).astype(np.uint8), "RGBA")
        self.img.paste(sp, (x0, y0))

        lum = 0.299 * arr_rgba[:, :, 0] + 0.587 * arr_rgba[:, :, 1] + 0.114 * arr_rgba[:, :, 2]
        em = np.zeros_like(arr_rgba)
        mask = (arr_rgba[:, :, 3] > 28) & (lum >= emit_lum)
        em[mask] = arr_rgba[mask]
        self.emit.paste(Image.fromarray(np.clip(em, 0, 255).astype(np.uint8), "RGBA"), (x0, y0))
        return [x0, y0, x0 + sw, y0 + sh]

    def png_b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")

    def save_pair(self, png_path):
        self.img.save(png_path)
        self.emit.save(str(png_path).replace(".png", "_e.png"))


# ---------------------------------------------------------------------------
# High-Res Procedural RGBA Sprite Painters (Zero Scalloped Seams!)
# ---------------------------------------------------------------------------
def paint_seamless_crescent_256(sz=248, span_deg=210.0, outer_r=0.95, max_thick=0.34):
    """ONE continuous mathematical polar-coordinate crescent arc (ZERO petal seams!)."""
    yy, xx = np.mgrid[0:sz, 0:sz]
    c = (sz - 1) / 2.0
    dx = (xx - c) / c
    dy = (yy - c) / c
    r = np.sqrt(dx * dx + dy * dy)
    # Angle centered around forward (-Y in image coords) sweeping span_deg
    ang = np.degrees(np.arctan2(dx, -dy))  # -180..180, 0 is forward (-Y)
    half_span = span_deg / 2.0
    t_ang = (ang + half_span) / span_deg  # 0 tail .. 1 spear-tip
    in_arc = (t_ang >= 0.0) & (t_ang <= 1.0)
    ta = np.clip(t_ang, 0.0, 1.0)
    thick = max_thick * (np.sin(ta * math.pi) ** 0.65) * (0.32 + 0.68 * ta)
    r_inner = outer_r - thick
    mask = in_arc & (r <= outer_r) & (r >= r_inner) & (thick > 0.008)

    rn = np.where(mask, (r - r_inner) / np.maximum(0.008, thick), 0.0)
    streak = 0.88 + 0.12 * np.sin(ta * math.pi * 14.0 + rn * 9.0)
    arr = np.zeros((sz, sz, 4), dtype=np.float32)

    m_white = mask & (rn > 0.78)
    m_mag = mask & (rn > 0.44) & (rn <= 0.78)
    m_vio = mask & (rn > 0.15) & (rn <= 0.44)
    m_tail = mask & (rn <= 0.15)

    for ch in range(3):
        arr[m_white, ch] = PURE_WHITE[ch]
        t_m = (rn[m_mag] - 0.44) / 0.34
        arr[m_mag, ch] = NEON_MAG[ch] + (HOT_MAG[ch] - NEON_MAG[ch]) * t_m
        t_v = (rn[m_vio] - 0.15) / 0.29
        arr[m_vio, ch] = (DEEP_VIOLET[ch] + (ELEC_VIOLET[ch] - DEEP_VIOLET[ch]) * t_v) * streak[m_vio]
        arr[m_tail, ch] = DEEP_COSMOS[ch]

    taper_a = np.clip(np.sin(ta * math.pi) ** 0.45 * 1.15, 0.0, 1.0)
    arr[m_white, 3] = 255.0 * taper_a[m_white]
    arr[m_mag, 3] = 248.0 * taper_a[m_mag]
    arr[m_vio, 3] = 225.0 * taper_a[m_vio]
    arr[m_tail, 3] = 190.0 * (rn[m_tail] / 0.15) * taper_a[m_tail]
    return arr


def paint_razor_bolt(w=16, h=60):
    arr = np.zeros((h, w, 4), dtype=np.float32)
    pts = [(0.50, 0.00), (0.24, 0.18), (0.74, 0.35), (0.26, 0.54), (0.72, 0.74), (0.48, 1.00)]
    for y in range(h):
        ny = (y + 0.5) / h
        cx = 0.5
        for i in range(len(pts) - 1):
            y0, y1 = pts[i][1], pts[i + 1][1]
            if y0 <= ny <= y1:
                cx = pts[i][0] + (pts[i + 1][0] - pts[i][0]) * ((ny - y0) / max(1e-4, y1 - y0))
                break
        taper = math.sin(ny * math.pi) ** 0.35
        for x in range(w):
            d = abs((x + 0.5) / w - cx)
            lim = 0.25 * max(0.35, taper)
            if d > lim:
                continue
            rn = d / lim
            if rn < 0.34:
                col, a = PURE_WHITE, 255
            elif rn < 0.68:
                col, a = HOT_MAG, 245
            else:
                col, a = ELEC_VIOLET, 195 * (1.0 - (rn - 0.68) / 0.32)
            arr[y, x] = (col[0], col[1], col[2], a)
    return arr


def paint_sharp_x_spark(sz=44):
    """Bright razor-thin 4-point diagonal cross-slash spark (NO dark muddy tips!)."""
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx = (x - c) / c
            dy = (y - c) / c
            r = math.sqrt(dx * dx + dy * dy)
            diag = abs(abs(dx) - abs(dy)) * 0.707
            cross = min(abs(dx), abs(dy))
            ray_d = max(0.0, 1.0 - (r * 0.96 + diag * 6.8))
            ray_c = max(0.0, 1.0 - (r * 1.30 + cross * 7.5)) * 0.85
            core = max(0.0, 1.0 - r * 3.8)
            v = max(ray_d, ray_c, core)
            if v < 0.08:
                continue
            if v > 0.62 or r < 0.20:
                col, a = PURE_WHITE, 255
            elif v > 0.32:
                col, a = _lerp(HOT_MAG, LILAC_GLOW, (v - 0.32) / 0.30), 245
            else:
                col, a = _lerp(ELEC_VIOLET, HOT_MAG, v / 0.32), 210 * (v / 0.32 + 0.2)
            arr[y, x] = (col[0], col[1], col[2], min(255, a))
    return arr


def paint_wave_crescent(w=48, h=48):
    """Sleek forward-flying seamless crescent moon wave projectile (Hit 3)."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h * 2.0 - 1.0
        for x in range(w):
            nx = (x + 0.5) / w  # 0 back .. 1 nose
            lead = 0.94 - 0.78 * (ny * ny)
            thick = max(0.0, (0.34 - 0.32 * (ny * ny)))
            trail = lead - thick
            if nx > lead or nx < trail or thick < 0.03:
                continue
            t = (nx - trail) / thick
            if t > 0.74:
                col, a = PURE_WHITE, 255
            elif t > 0.42:
                col, a = _lerp(NEON_MAG, HOT_MAG, (t - 0.42) / 0.32), 246
            else:
                col, a = _lerp(DEEP_VIOLET, ELEC_VIOLET, t / 0.42), 215 * (t / 0.42 + 0.2)
            arr[y, x] = (col[0], col[1], col[2], min(255, a))
    return arr


def paint_x_flare(sz=34):
    """Bright-tipped 4/8-point starburst flare (ZERO dark/black tip falloff!)."""
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx = (x - c) / c
            dy = (y - c) / c
            r = math.sqrt(dx * dx + dy * dy)
            cross = min(abs(dx), abs(dy))
            diag = abs(abs(dx) - abs(dy)) * 0.707
            arm = max(0.0, 1.0 - (r * 0.92 + cross * 5.2))
            darm = max(0.0, 1.0 - (r * 1.25 + diag * 6.2)) * 0.80
            core = max(0.0, 1.0 - r * 3.2)
            v = max(arm, darm, core)
            if v < 0.08:
                continue
            if v > 0.68 and r < 0.40:
                col, a = PURE_WHITE, 255
            elif v > 0.38:
                col, a = _lerp(HOT_MAG, LILAC_GLOW, (v - 0.38) / 0.30), 242
            else:
                col, a = _lerp(ELEC_VIOLET, NEON_MAG, v / 0.38), 200 * (v / 0.38 + 0.15)
            arr[y, x] = (col[0], col[1], col[2], min(255, a))
    return arr


def paint_spear_fin(w=62, h=22):
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        dy = abs((y + 0.5) / h * 2.0 - 1.0)
        for x in range(w):
            nx = (x + 0.5) / w
            half = max(0.0, (1.0 - nx) ** 0.75 * 0.95) if nx > 0.18 else (nx / 0.18) * 0.95
            if dy > half:
                continue
            r = dy / max(0.05, half)
            if r < 0.24:
                col, a = _lerp(PURE_WHITE, LILAC_GLOW, r / 0.24), 255
            elif r < 0.60:
                col, a = _lerp(HOT_MAG, NEON_MAG, (r - 0.24) / 0.36), 240
            elif r < 0.86:
                col, a = _lerp(ELEC_VIOLET, DEEP_VIOLET, (r - 0.60) / 0.26), 215
            else:
                col, a = DEEP_VIOLET, 170
            arr[y, x] = (col[0], col[1], col[2], a)
    return arr


def paint_razor_slash_ring_120(sz=120, gold_edge=False):
    """Two opposed razor-sharp 155-deg crescent slash-arcs forming a sleek circular ring."""
    yy, xx = np.mgrid[0:sz, 0:sz]
    c = (sz - 1) / 2.0
    dx = (xx - c) / c
    dy = (yy - c) / c
    r = np.sqrt(dx * dx + dy * dy)
    ang = np.degrees(np.arctan2(dy, dx))  # -180..180
    outer_r = 0.94
    arr = np.zeros((sz, sz, 4), dtype=np.float32)

    for center_deg in (0.0, 180.0):
        delta = (ang - center_deg + 180.0) % 360.0 - 180.0
        half = 77.5
        t_ang = (delta + half) / (2.0 * half)
        in_arc = (t_ang >= 0.0) & (t_ang <= 1.0)
        ta = np.clip(t_ang, 0.0, 1.0)
        thick = 0.015 + 0.060 * (np.sin(ta * math.pi) ** 0.72)
        r_in = outer_r - thick
        mask = in_arc & (r <= outer_r) & (r >= r_in)
        rn = np.where(mask, (r - r_in) / thick, 0.0)
        taper_a = np.clip(np.sin(ta * math.pi) ** 0.35 * 1.2, 0.0, 1.0)

        m_core = mask & (rn > 0.68)
        m_mid = mask & (rn > 0.30) & (rn <= 0.68)
        m_tail = mask & (rn <= 0.30)

        c_core = VOLTAIC_GOLD if gold_edge else PURE_WHITE
        c_mid = _lerp(GOLD_MID, PURE_WHITE, 0.35) if gold_edge else HOT_MAG
        c_tail = GOLD_RICH if gold_edge else ELEC_VIOLET

        for ch in range(3):
            arr[m_core, ch] = c_core[ch]
            arr[m_mid, ch] = c_mid[ch]
            arr[m_tail, ch] = c_tail[ch]
        arr[m_core, 3] = 255.0 * taper_a[m_core]
        arr[m_mid, 3] = 242.0 * taper_a[m_mid]
        arr[m_tail, 3] = 195.0 * taper_a[m_tail]
    return arr


def paint_voltaic_core_64(sz=64):
    """Crisp thin luminous electro-violet sphere ring + inner star cross."""
    yy, xx = np.mgrid[0:sz, 0:sz]
    c = (sz - 1) / 2.0
    dx = (xx - c) / c
    dy = (yy - c) / c
    r = np.sqrt(dx * dx + dy * dy)
    arr = np.zeros((sz, sz, 4), dtype=np.float32)

    d_ring = np.abs(r - 0.80)
    m_rw = d_ring < 0.032
    m_rm = (d_ring >= 0.032) & (d_ring < 0.085)
    m_rv = (d_ring >= 0.085) & (d_ring < 0.13)
    for ch in range(3):
        arr[m_rw, ch] = PURE_WHITE[ch]
        arr[m_rm, ch] = HOT_MAG[ch]
        arr[m_rv, ch] = ELEC_VIOLET[ch]
    arr[m_rw, 3] = 255
    arr[m_rm, 3] = 238
    arr[m_rv, 3] = 185

    # Thin crisp inner cross-star
    cross = np.minimum(np.abs(dx), np.abs(dy))
    ray = np.maximum(0.0, 1.0 - (r * 1.45 + cross * 9.0))
    mr = ray > 0.18
    for ch in range(3):
        arr[mr, ch] = np.where(ray[mr] > 0.58, PURE_WHITE[ch], LILAC_GLOW[ch])
    arr[mr, 3] = np.maximum(arr[mr, 3], 248.0 * np.clip(ray[mr] * 1.3, 0.0, 1.0))
    return arr


def paint_needle_ray(w=64, h=10):
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        dy = abs((y + 0.5) / h * 2.0 - 1.0)
        for x in range(w):
            nx = (x + 0.5) / w
            half = max(0.0, math.sin(nx * math.pi) ** 0.55)
            if dy > half or half < 0.05:
                continue
            r = dy / half
            if r < 0.42:
                col, a = PURE_WHITE, 255
            elif r < 0.78:
                col, a = HOT_MAG, 235
            else:
                col, a = ELEC_VIOLET, 175
            arr[y, x] = (col[0], col[1], col[2], a * min(1.0, half * 1.5))
    return arr


def paint_irregular_void_rift_256(w=236, h=148, seed=7):
    """HUGE non-circular elongated jagged torn void rift (30.20s-33.20s)."""
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx + 0.5) / w * 2.0 - 1.0  # -1..1
    ny = (yy + 0.5) / h * 2.0 - 1.0
    ang = np.arctan2(ny, nx)
    # Asymmetric torn shape + jagged lightning-sawtooth teeth along left & right sides
    asym = 0.80 + 0.14 * np.sin(ang * 2.0 + 0.6) - 0.10 * np.cos(ang * 3.0 - 0.3)
    side_amp = np.abs(np.cos(ang)) ** 1.35
    teeth = (0.11 + 0.09 * side_amp) * np.sin(ang * 19.0 + 0.4) + 0.06 * np.cos(ang * 31.0 - 1.1)
    lim = np.clip(asym + teeth, 0.35, 0.99)
    r = np.sqrt((nx * 0.96) ** 2 + (ny * 1.04) ** 2)
    rn = r / lim
    mask = rn <= 1.0

    arr = np.zeros((h, w, 4), dtype=np.float32)
    m_w = mask & (rn > 0.89)
    m_m = mask & (rn > 0.77) & (rn <= 0.89)
    m_v = mask & (rn > 0.68) & (rn <= 0.77)
    m_in = mask & (rn <= 0.68)

    for ch in range(3):
        arr[m_w, ch] = PURE_WHITE[ch]
        t_m = (rn[m_m] - 0.77) / 0.12
        arr[m_m, ch] = ELEC_VIOLET[ch] + (HOT_MAG[ch] - ELEC_VIOLET[ch]) * t_m
        arr[m_v, ch] = DEEP_VIOLET[ch]
        t_i = rn[m_in] / 0.68
        arr[m_in, ch] = VOID_CORE[ch] + (DEEP_COSMOS[ch] - VOID_CORE[ch]) * t_i
    arr[m_w, 3] = 255
    arr[m_m, 3] = 250
    arr[m_v, 3] = 248
    arr[m_in, 3] = 250

    for _ in range(78):
        sx = int(rng.integers(24, w - 24))
        sy = int(rng.integers(18, h - 18))
        if m_in[sy, sx]:
            sc = PURE_WHITE if rng.random() < 0.60 else LILAC_GLOW if rng.random() < 0.86 else HOT_MAG
            arr[sy, sx] = (sc[0], sc[1], sc[2], 255)
            if rng.random() < 0.25 and sx + 1 < w:
                arr[sy, sx + 1] = (sc[0], sc[1], sc[2], 220)
    return arr


def paint_curved_void_spike(w=26, h=76):
    """Slender slightly curved obsidian-black & deep royal-violet barbed tendril spike."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h  # 0 sharp needle tip .. 1 wide base
        cx = 0.50 + 0.16 * math.sin(ny * math.pi)
        half = max(0.05, 0.36 * (ny ** 0.75))
        # Subtle barbed notch midway
        if 0.36 < ny < 0.48:
            half += 0.12 * (1.0 - abs(ny - 0.42) / 0.06)
        for x in range(w):
            dx = abs((x + 0.5) / w - cx)
            if dx > half:
                continue
            r = dx / half
            if r > 0.76:
                col, a = _lerp(NEON_MAG, HOT_MAG, (r - 0.76) / 0.24), 255
            elif r > 0.46:
                col, a = _lerp(DEEP_VIOLET, ELEC_VIOLET, (r - 0.46) / 0.30), 250
            else:
                col, a = _lerp(VOID_CORE, DEEP_COSMOS, r / 0.46), 252
            arr[y, x] = (col[0], col[1], col[2], a)
    return arr


def paint_mitsudomoe(sz=64):
    """PURE hollow 3-comma Mitsudomoe crest (NO outer circle, NO opaque backing disk!)."""
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx = (x - c) / c
            dy = (y - c) / c
            r = math.sqrt(dx * dx + dy * dy)
            if r > 0.96 or r < 0.14:
                continue
            hit = 0.0
            for k in range(3):
                ang0 = k * (2.0 * math.pi / 3.0)
                hx, hy = 0.42 * math.cos(ang0), 0.42 * math.sin(ang0)
                dh = math.sqrt((dx - hx) ** 2 + (dy - hy) ** 2)
                if dh < 0.25:
                    hit = max(hit, 1.0 - dh / 0.25)
                for s in range(1, 16):
                    t = s / 15.0
                    ta = ang0 + t * 1.55
                    tr = 0.42 + 0.20 * math.sin(t * math.pi)
                    tx, ty = tr * math.cos(ta), tr * math.sin(ta)
                    dt = math.sqrt((dx - tx) ** 2 + (dy - ty) ** 2)
                    rad = 0.20 * (1.0 - t * 0.84)
                    if dt < rad:
                        hit = max(hit, (1.0 - dt / rad) * 0.96)
            if hit > 0.08:
                if hit > 0.68:
                    col, a = _lerp(LILAC_GLOW, PURE_WHITE, (hit - 0.68) / 0.32), 255
                elif hit > 0.24:
                    col, a = _lerp(NEON_MAG, HOT_MAG, (hit - 0.24) / 0.44), 248
                else:
                    col, a = _lerp(VOID_CORE, DEEP_VIOLET, (hit - 0.08) / 0.16), 236
                arr[y, x] = (col[0], col[1], col[2], a)
    return arr


def paint_ground_halo_ring(sz=52):
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx, dy = (x - c) / c, (y - c) / c
            r = math.sqrt(dx * dx + dy * dy)
            dist = abs(r - 0.84)
            if dist > 0.10:
                continue
            if dist < 0.028:
                col, a = PURE_WHITE, 255
            elif dist < 0.062:
                col, a = HOT_MAG, 240
            else:
                col, a = DEEP_VIOLET, 190
            arr[y, x] = (col[0], col[1], col[2], a)
    return arr


def paint_starfield_beam(w=62, h=22, seed=21):
    rng = np.random.default_rng(seed)
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h * 2.0 - 1.0
        for x in range(w):
            nx = (x + 0.5) / w
            taper = math.sin(nx * math.pi) ** 0.42
            lim = 0.90 * taper
            d = abs(ny)
            if d > lim or lim < 0.04:
                continue
            rn = d / max(0.05, lim)
            if rn > 0.78:
                col, a = _lerp(LILAC_GLOW, PURE_WHITE, (rn - 0.78) / 0.22), 255
            elif rn > 0.56:
                col, a = _lerp(NEON_MAG, HOT_MAG, (rn - 0.56) / 0.22), 246
            elif rn > 0.42:
                col, a = DEEP_VIOLET, 240
            else:
                col, a = _lerp(VOID_CORE, DEEP_COSMOS, 0.5 + 0.5 * math.sin(x * 0.28)), 248
            arr[y, x] = (col[0], col[1], col[2], a)
    for _ in range(30):
        sx = int(rng.integers(5, w - 5))
        sy = int(rng.integers(7, h - 7))
        if arr[sy, sx, 3] > 200 and arr[sy, sx, 0] < 40:
            sc = PURE_WHITE if rng.random() < 0.55 else VOLTAIC_GOLD
            arr[sy, sx] = (sc[0], sc[1], sc[2], 255)
    return arr


def paint_elongated_sky_rift_256(w=244, h=96, seed=99):
    """MASSIVE elongated blade-shaped starry void sky rift (ZERO eyeball/iris!)."""
    rng = np.random.default_rng(seed)
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx + 0.5) / w
    ny = (yy + 0.5) / h * 2.0 - 1.0
    jag = 0.12 * np.sin(nx * math.pi * 11.0) + 0.05 * np.cos(nx * math.pi * 23.0)
    half_y = (np.sin(nx * math.pi) ** 0.85) * (0.86 + jag)
    half_y = np.maximum(0.0, half_y)
    mask = (half_y > 0.03) & (np.abs(ny) <= half_y)
    rn = np.where(mask, np.abs(ny) / np.maximum(0.03, half_y), 0.0)

    arr = np.zeros((h, w, 4), dtype=np.float32)
    m_w = mask & (rn > 0.82)
    m_m = mask & (rn > 0.65) & (rn <= 0.82)
    m_v = mask & (rn > 0.50) & (rn <= 0.65)
    m_in = mask & (rn <= 0.50)

    for ch in range(3):
        arr[m_w, ch] = PURE_WHITE[ch]
        t_m = (rn[m_m] - 0.65) / 0.17
        arr[m_m, ch] = NEON_MAG[ch] + (HOT_MAG[ch] - NEON_MAG[ch]) * t_m
        arr[m_v, ch] = DEEP_VIOLET[ch]
        arr[m_in, ch] = VOID_CORE[ch] + (DEEP_COSMOS[ch] - VOID_CORE[ch]) * (rn[m_in] / 0.50)
    arr[m_w, 3] = 255
    arr[m_m, 3] = 250
    arr[m_v, 3] = 248
    arr[m_in, 3] = 250

    for _ in range(65):
        sx = int(rng.integers(14, w - 14))
        sy = int(rng.integers(10, h - 10))
        if m_in[sy, sx]:
            sc = PURE_WHITE if rng.random() < 0.60 else LILAC_GLOW
            arr[sy, sx] = (sc[0], sc[1], sc[2], 255)
    return arr


def paint_divine_arm_tex(w=32, h=48, gold_bracer=False):
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h
        for x in range(w):
            nx = (x + 0.5) / w
            if gold_bracer:
                if ny < 0.14 or ny > 0.86 or (0.44 < ny < 0.56):
                    col = GOLD_DEEP
                elif 0.22 < ny < 0.36 or 0.64 < ny < 0.78:
                    col = VOLTAIC_GOLD if abs(nx - 0.5) < 0.26 else GOLD_RICH
                else:
                    col = _lerp(GOLD_MID, GOLD_DEEP, abs(nx - 0.5) * 1.4)
                arr[y, x] = (col[0], col[1], col[2], 255)
                continue
            if x in (0, w - 1) or y in (0, h - 1):
                col = NEON_MAG
            elif abs(math.sin(ny * math.pi * 3.0) * 0.20 + 0.5 - nx) < 0.06:
                col = PURE_WHITE
            elif abs(nx - 0.5) > 0.30:
                col = _lerp(ELEC_VIOLET, ARM_PALE, 0.45)
            else:
                col = _lerp(ARM_PALE, LILAC_GLOW, 0.5 * math.sin(ny * math.pi))
            arr[y, x] = (col[0], col[1], col[2], 255)
    return arr


def paint_odachi_blade_colossal(w=96, h=28):
    """Cosmic obsidian-violet starry fuller + vivid magenta band + blazing white razor edge."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h  # 0 spine .. 1 razor cutting edge
        for x in range(w):
            nx = (x + 0.5) / w
            if nx > 0.78:
                tt = (nx - 0.78) / 0.22
                y_min = 0.06 + 0.58 * (tt ** 1.2)
                y_max = 0.96 - 0.06 * tt
            else:
                y_min, y_max = 0.06, 0.96
            if ny < y_min or ny > y_max:
                continue
            rn = (ny - y_min) / max(0.05, y_max - y_min)
            if rn > 0.78:
                col = _lerp(HOT_MAG, PURE_WHITE, (rn - 0.78) / 0.22)
            elif rn > 0.56:
                col = _lerp(NEON_MAG, HOT_MAG, (rn - 0.56) / 0.22)
            elif rn > 0.14:
                col = _lerp(DEEP_COSMOS, DEEP_VIOLET, (rn - 0.14) / 0.42)
                if (x * 7 + y * 13) % 31 == 0:
                    col = LILAC_GLOW
                elif (x * 11 + y * 5) % 47 == 0:
                    col = VOLTAIC_GOLD
            else:
                col = VOID_CORE
            arr[y, x] = (col[0], col[1], col[2], 255)
    return arr


def paint_solid_swatch(rgb, w=12, h=12, rim=None):
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        for x in range(w):
            col = rim if (rim is not None and (x == 0 or y == 0 or x == w - 1 or y == h - 1)) else rgb
            arr[y, x] = (col[0], col[1], col[2], 250)
    return arr


# ---------------------------------------------------------------------------
# Blockbench 5.0 Free Model Builder
# ---------------------------------------------------------------------------
class VfxModel:
    def __init__(self, name, res_w=128, res_h=128):
        self.name = name
        self.res_w = res_w
        self.res_h = res_h
        self.elements = []
        self.groups = {}
        self.outliner = []
        self.anims = []

    def group(self, name, pivot=(0, 0, 0), parent=None, rot=None):
        gu = uid()
        node = {"uuid": gu, "isOpen": True, "children": []}
        g = {
            "name": name,
            "origin": [round(float(v), 3) for v in pivot],
            "color": 0,
            "uuid": gu,
            "export": True,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
            "_node": node,
        }
        if rot is not None:
            g["rotation"] = [round(float(v), 3) for v in rot]
        self.groups[gu] = g
        if parent is None:
            self.outliner.append(node)
        else:
            self.groups[parent]["_node"]["children"].append(node)
        return gu

    def box(self, g_uuid, name, frm, to, uv, rot=(0, 0, 0), origin=None, faces_mask=None):
        f = [round(float(v), 3) for v in frm]
        t = [round(float(v), 3) for v in to]
        orig = origin if origin is not None else [(f[i] + t[i]) * 0.5 for i in range(3)]
        faces = {}
        for fn in ("north", "east", "south", "west", "up", "down"):
            if faces_mask is None or fn in faces_mask:
                faces[fn] = {"uv": list(uv), "texture": 0}
            else:
                faces[fn] = {"uv": [0, 0, 0, 0], "texture": None}
        eu = uid()
        self.elements.append({
            "name": name,
            "type": "cube",
            "from": f,
            "to": t,
            "origin": [round(float(v), 3) for v in orig],
            "rotation": [round(float(v), 3) for v in rot],
            "inflate": 0,
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "autouv": 0,
            "color": 0,
            "faces": faces,
            "uuid": eu,
        })
        self.groups[g_uuid]["_node"]["children"].append(eu)
        return eu

    def plane_y(self, g_uuid, name, cx, y, cz, w, d, uv, rot=(0, 0, 0)):
        return self.box(g_uuid, name, (cx - w / 2, y, cz - d / 2), (cx + w / 2, y + 0.12, cz + d / 2),
                        uv, rot=rot, origin=(cx, y + 0.06, cz), faces_mask={"up", "down"})

    def plane_z(self, g_uuid, name, cx, cy, cz, w, h, uv, rot=(0, 0, 0)):
        return self.box(g_uuid, name, (cx - w / 2, cy - h / 2, cz - 0.06), (cx + w / 2, cy + h / 2, cz + 0.06),
                        uv, rot=rot, origin=(cx, cy, cz), faces_mask={"north", "south"})

    def plane_x(self, g_uuid, name, cx, cy, cz, d, h, uv, rot=(0, 0, 0)):
        return self.box(g_uuid, name, (cx - 0.06, cy - h / 2, cz - d / 2), (cx + 0.06, cy + h / 2, cz + d / 2),
                        uv, rot=rot, origin=(cx, cy, cz), faces_mask={"east", "west"})

    def anim(self, name, length, loop, tracks):
        animators = {}
        g_by_name = {g["name"]: gu for gu, g in self.groups.items()}
        for bname, ch_map in tracks.items():
            gu = g_by_name.get(bname)
            if not gu:
                continue
            kfs = []
            for channel, pts in ch_map.items():
                for pt in pts:
                    if len(pt) == 2:
                        t_sec, (vx, vy, vz) = pt
                        interp = "catmullrom"
                    else:
                        t_sec, (vx, vy, vz), interp = pt
                    kfs.append({
                        "channel": channel,
                        "data_points": [{"x": round(float(vx), 3), "y": round(float(vy), 3), "z": round(float(vz), 3)}],
                        "uuid": uid(),
                        "time": snap20(t_sec),
                        "color": -1,
                        "interpolation": interp,
                    })
            animators[gu] = {"name": bname, "type": "bone", "keyframes": kfs}
        self.anims.append({
            "uuid": uid(),
            "name": name,
            "loop": loop,
            "override": False,
            "length": snap20(length),
            "snapping": 20,
            "selected": False,
            "saved": False,
            "path": "",
            "anim_time_update": "",
            "blend_weight": "",
            "start_delay": "",
            "loop_delay": "",
            "animators": animators,
        })

    def save(self, atlas):
        groups_clean = [{k: v for k, v in g.items() if k != "_node"} for g in self.groups.values()]
        data = {
            "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
            "name": self.name,
            "model_identifier": self.name,
            "visible_box": [4, 4, 4],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": {"width": self.res_w, "height": self.res_h},
            "elements": self.elements,
            "groups": groups_clean,
            "outliner": self.outliner,
            "textures": [{
                "path": f"{self.name}.png",
                "name": f"{self.name}.png",
                "folder": "",
                "namespace": "raikou",
                "id": "0",
                "width": self.res_w,
                "height": self.res_h,
                "uv_width": self.res_w,
                "uv_height": self.res_h,
                "particle": True,
                "use_as_default": True,
                "layers_enabled": False,
                "sync_to_project": "",
                "render_mode": "default",
                "render_sides": "auto",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "internal": True,
                "saved": True,
                "uuid": uid(),
                "relative_path": f"{self.name}.png",
                "source": f"data:image/png;base64,{atlas.png_b64()}",
            }],
            "animations": self.anims,
        }
        MODELS_DIR.mkdir(parents=True, exist_ok=True)
        BM_DIR.mkdir(parents=True, exist_ok=True)
        out_bb = MODELS_DIR / f"{self.name}.bbmodel"
        out_bb.write_text(json.dumps(data), encoding="utf-8")
        atlas.save_pair(MODELS_DIR / f"{self.name}.png")
        shutil.copy2(out_bb, BM_DIR / f"{self.name}.bbmodel")
        total_kf = sum(len(a["keyframes"]) for an in self.anims for a in an["animators"].values())
        print(f"Built {self.name} ({self.res_w}x{self.res_h}): {len(self.elements)} elems, {len(self.groups)} bones, {len(self.anims)} anims, {total_kf} kf")


def _hide(t_end):
    return {"scale": [(0.00, ZERO, "step"), (t_end, ZERO, "step")]}


# ---------------------------------------------------------------------------
# 1. vfx_raikou_crescent_slash — ONE Seamless Polar Crescent Arc (256x256)
# ---------------------------------------------------------------------------
def build_vfx_crescent_slash():
    m = VfxModel("vfx_raikou_crescent_slash", 256, 256)
    atlas = SpriteAtlas(256, 256)
    uv_cresc = atlas.put(paint_seamless_crescent_256(248, span_deg=210.0, outer_r=0.95, max_thick=0.34))

    root = m.group("root", (0, 14, 0))
    arc = m.group("glow_crescent_main", (0, 14, 0), root)
    m.plane_y(arc, "vfx_cresc_core", 0, 14.0, 0, 48, 48, uv_cresc)
    m.plane_y(arc, "vfx_cresc_echo_hi", 0, 14.8, 0, 46, 46, uv_cresc, rot=(10, -8, 0))
    m.plane_y(arc, "vfx_cresc_echo_lo", 0, 13.2, 0, 46, 46, uv_cresc, rot=(-10, 8, 0))

    m.anim("slash_right", 0.55, "once", {
        "glow_crescent_main": {
            "rotation": [(0.00, (10, 85, -8)), (0.15, (6, 25, -4)), (0.35, (-2, -55, 4)), (0.55, (-6, -105, 8))],
            "scale": [(0.00, (0.10, 0.10, 0.10)), (0.10, (0.95, 1.0, 0.95)), (0.20, (1.20, 1.15, 1.20)), (0.40, (1.05, 0.65, 1.05)), (0.55, (0.02, 0.02, 0.02))],
        },
    })
    m.anim("slash_left", 0.55, "once", {
        "glow_crescent_main": {
            "rotation": [(0.00, (10, -85, 8)), (0.15, (6, -25, 4)), (0.35, (-2, 55, -4)), (0.55, (-6, 105, -8))],
            "scale": [(0.00, (0.10, 0.10, 0.10)), (0.10, (0.95, 1.0, 0.95)), (0.20, (1.20, 1.15, 1.20)), (0.40, (1.05, 0.65, 1.05)), (0.55, (0.02, 0.02, 0.02))],
        },
    })
    m.anim("slash_vert", 0.70, "once", {
        "glow_crescent_main": {
            "rotation": [(0.00, (75, 0, 90)), (0.15, (5, 0, 90)), (0.40, (-45, 0, 90)), (0.70, (-75, 0, 90))],
            "scale": [(0.00, (0.12, 0.12, 0.12)), (0.15, (1.45, 1.35, 1.45)), (0.45, (1.30, 0.85, 1.30)), (0.70, (0.02, 0.02, 0.02))],
        },
    })
    m.anim("slash_horiz_wide", 0.75, "once", {
        "glow_crescent_main": {
            "rotation": [(0.00, (10, 100, -4)), (0.20, (6, -15, 0)), (0.50, (2, -85, 3)), (0.75, (2, -110, 4))],
            "scale": [(0.00, (0.15, 0.15, 0.15)), (0.15, (1.65, 1.25, 1.65)), (0.50, (1.50, 0.75, 1.50)), (0.75, (0.02, 0.02, 0.02))],
        },
    })
    m.anim("ult_sweep_giant", 0.95, "once", {
        "glow_crescent_main": {
            "rotation": [(0.00, (8, 120, 0)), (0.25, (4, -40, 0)), (0.60, (2, -115, 0)), (0.95, (0, -160, 0))],
            "scale": [(0.00, (0.20, 0.20, 0.20)), (0.20, (2.65, 1.85, 2.65)), (0.55, (2.40, 1.10, 2.40)), (0.95, (0.02, 0.02, 0.02))],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 2. vfx_raikou_lightning_burst — Modular Bolts, X-Spark, Cracks, Wave Proj
# ---------------------------------------------------------------------------
def build_vfx_lightning_burst():
    m = VfxModel("vfx_raikou_lightning_burst", 128, 128)
    atlas = SpriteAtlas(128, 128)
    uv_bolt = atlas.put(paint_razor_bolt(16, 60))
    uv_x = atlas.put(paint_sharp_x_spark(44))
    uv_wave = atlas.put(paint_wave_crescent(48, 48))

    root = m.group("root", (0, 14, 0))
    gx = m.group("glow_x_spark", (0, 14, -14), root)
    m.plane_z(gx, "vfx_x_main", 0, 14, -14, 24, 24, uv_x)
    m.plane_z(gx, "vfx_x_streak_a", -5, 14, -14.2, 4.2, 26, uv_bolt, rot=(0, 0, 38))
    m.plane_z(gx, "vfx_x_streak_b", 5, 14, -14.4, 4.2, 26, uv_bolt, rot=(0, 0, -40))

    sky = m.group("glow_sky_bolt", (0, 26, 0), root)
    m.plane_z(sky, "vfx_sky_main_a", 0, 28, 0, 6.2, 58, uv_bolt)
    m.plane_x(sky, "vfx_sky_main_b", 0, 28, 0, 6.2, 58, uv_bolt)
    m.plane_z(sky, "vfx_sky_branch_l", -10, 22, 3, 4.4, 42, uv_bolt, rot=(0, 25, 24))
    m.plane_z(sky, "vfx_sky_branch_r", 10, 22, -3, 4.4, 40, uv_bolt, rot=(0, -25, -26))

    cracks = m.group("glow_ground_cracks", (0, 0.22, 0), root)
    for k in range(6):
        ang = k * 60.0 + 14.0
        m.plane_y(cracks, f"vfx_crack_{k}", 0, 0.22, 0, 5.4, 48, uv_bolt, rot=(0, ang, 0))

    wave = m.group("glow_wave_crescent", (0, 14, -6), root)
    m.plane_y(wave, "vfx_wave_main", 0, 14, -8, 28, 24, uv_wave, rot=(12, -90, 0))
    m.plane_y(wave, "vfx_wave_tilt", 0, 14.5, -8, 26, 22, uv_wave, rot=(-12, -90, 0))

    m.anim("spark_cross_x", 0.50, "once", {
        "glow_x_spark": {
            "scale": [(0.00, ZERO, "step"), (0.05, (1.40, 1.40, 1.40)), (0.20, (1.15, 1.15, 1.15), "step"), (0.35, (1.30, 0.55, 1.0)), (0.50, ZERO, "step")],
            "rotation": [(0.00, (0, 0, -6)), (0.25, (0, 0, 8)), (0.50, (0, 0, 14))],
        },
        "glow_sky_bolt": _hide(0.50),
        "glow_ground_cracks": _hide(0.50),
        "glow_wave_crescent": _hide(0.50),
    })
    m.anim("sky_bolt_strike", 0.85, "once", {
        "glow_x_spark": _hide(0.85),
        "glow_sky_bolt": {
            "scale": [(0.00, ZERO, "step"), (0.05, (1.25, 1.30, 1.25), "step"), (0.20, (0.90, 1.15, 0.90), "step"), (0.35, (1.35, 1.25, 1.35), "step"), (0.55, (0.65, 1.05, 0.65), "step"), (0.85, ZERO, "step")],
        },
        "glow_ground_cracks": _hide(0.85),
        "glow_wave_crescent": _hide(0.85),
    })
    m.anim("ground_cracks_burst", 1.60, "once", {
        "glow_x_spark": _hide(1.60),
        "glow_sky_bolt": _hide(1.60),
        "glow_ground_cracks": {
            "scale": [(0.00, (0, 1, 0), "step"), (0.15, (0.40, 1, 0.40)), (0.35, (1.25, 1, 1.25)), (1.15, (1.05, 1, 1.05)), (1.55, (0, 1, 0), "step"), (1.60, (0, 1, 0), "step")],
        },
        "glow_wave_crescent": _hide(1.60),
    })
    m.anim("wave_projectile", 0.75, "once", {
        "glow_x_spark": _hide(0.75),
        "glow_sky_bolt": _hide(0.75),
        "glow_ground_cracks": _hide(0.75),
        "glow_wave_crescent": {
            "position": [(0.00, (0, 0, 4)), (0.25, (0, 0, -16)), (0.55, (0, 0, -34)), (0.75, (0, 0, -44))],
            "scale": [(0.00, (0.30, 0.30, 0.30)), (0.15, (1.30, 1.20, 1.30)), (0.55, (1.15, 0.90, 1.15)), (0.75, (0.04, 0.04, 0.04))],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 3. vfx_raikou_galaxy_dash — 3D 6-Fin Spear-Cone + Bright Origin Starburst
# ---------------------------------------------------------------------------
def build_vfx_galaxy_dash():
    m = VfxModel("vfx_raikou_galaxy_dash", 128, 128)
    atlas = SpriteAtlas(128, 128)
    uv_fin = atlas.put(paint_spear_fin(62, 22))
    uv_star = atlas.put(paint_x_flare(34))
    uv_rib = atlas.put(paint_needle_ray(58, 16))

    root = m.group("root", (0, 14, 0))
    cone = m.group("glow_spear_cone", (0, 14, 0), root)
    for ang in (0, 30, 60, 90, 120, 150):
        m.plane_x(cone, f"vfx_cone_fin_{ang}", 0, 14, -10, 28, 11.5, uv_fin, rot=(0, 0, ang))

    origin_star = m.group("glow_origin_star", (0, 14, 14), root)
    m.plane_z(origin_star, "vfx_origin_flare_a", 0, 14, 14, 22, 22, uv_star)
    m.plane_z(origin_star, "vfx_origin_flare_b", 0, 14, 13.7, 17, 17, uv_star, rot=(0, 0, 45))

    trail = m.group("glow_trail_ribbons", (0, 14, 8), root)
    m.plane_x(trail, "vfx_trail_l", -6.0, 14, 6, 32, 4.4, uv_rib, rot=(0, 0, 10))
    m.plane_x(trail, "vfx_trail_r", 6.0, 14, 6, 32, 4.4, uv_rib, rot=(0, 0, -10))
    m.plane_y(trail, "vfx_trail_t", 0, 18.5, 6, 4.4, 30, uv_rib, rot=(0, 90, 0))

    m.anim("dash_pierce", 0.65, "once", {
        "glow_origin_star": {
            "scale": [(0.00, (0.35, 0.35, 0.35)), (0.10, (1.15, 1.15, 1.15)), (0.20, (1.40, 1.40, 1.40)), (0.45, (0.65, 0.65, 0.65)), (0.65, (0.02, 0.02, 0.02))],
            "rotation": [(0.00, (0, 0, 0)), (0.65, (0, 0, 135))],
        },
        "glow_spear_cone": {
            "scale": [(0.00, (0.15, 0.15, 0.10)), (0.10, (0.45, 0.45, 0.40)), (0.20, (1.25, 1.25, 1.50)), (0.40, (1.05, 1.05, 1.35)), (0.65, (0.02, 0.02, 0.02))],
            "position": [(0.00, (0, 0, 10)), (0.10, (0, 0, 6)), (0.25, (0, 0, -10)), (0.65, (0, 0, -24))],
        },
        "glow_trail_ribbons": {
            "scale": [(0.00, (0.05, 0.05, 0.05)), (0.15, (0.90, 0.90, 1.10)), (0.35, (1.10, 1.10, 1.50)), (0.65, (0.02, 0.02, 0.02))],
        },
    })
    m.anim("dash_galaxy_burst", 0.80, "once", {
        "glow_origin_star": {
            "scale": [(0.00, (0.30, 0.30, 0.30)), (0.15, (1.65, 1.65, 1.65)), (0.45, (1.2, 1.2, 1.2)), (0.80, (0.02, 0.02, 0.02))],
            "rotation": [(0.00, (0, 0, 0)), (0.80, (0, 0, -180))],
        },
        "glow_spear_cone": {
            "scale": [(0.00, (0.20, 0.20, 0.15)), (0.20, (1.55, 1.55, 1.90)), (0.50, (1.15, 1.15, 1.45)), (0.80, (0.02, 0.02, 0.02))],
            "position": [(0.00, (0, 0, 8)), (0.25, (0, 0, -16)), (0.80, (0, 0, -28))],
        },
        "glow_trail_ribbons": {
            "scale": [(0.00, (0.10, 0.10, 0.10)), (0.25, (1.35, 1.35, 1.85)), (0.80, (0.02, 0.02, 0.02))],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 4. vfx_raikou_voltaic_orb — Razor-Sharp Circular Slash Rings (Seamless Loop!)
# ---------------------------------------------------------------------------
def build_vfx_voltaic_orb():
    m = VfxModel("vfx_raikou_voltaic_orb", 256, 256)
    atlas = SpriteAtlas(256, 256)
    uv_slash_m = atlas.put(paint_razor_slash_ring_120(120, gold_edge=False))
    uv_slash_g = atlas.put(paint_razor_slash_ring_120(120, gold_edge=True))
    uv_core = atlas.put(paint_voltaic_core_64(64))
    uv_flare = atlas.put(paint_sharp_x_spark(44))
    uv_needle = atlas.put(paint_needle_ray(64, 10))

    root = m.group("root", (0, 20, 0))
    core = m.group("glow_core_orb", (0, 20, 0), root)
    m.plane_z(core, "vfx_core_ring", 0, 20, 0, 16, 16, uv_core)
    m.plane_z(core, "vfx_core_flare", 0, 20, 0.25, 13, 13, uv_flare)

    # Static parent tilt bones + single-axis Y spin child bones = 100% seamless loop!
    tilts = [
        (0, (24, 0, 16), 36, uv_slash_m),
        (1, (-36, 0, -22), 44, uv_slash_g),
        (2, (64, 0, 10), 30, uv_slash_m),
    ]
    for idx, tilt_rot, r_sz, r_uv in tilts:
        tg = m.group(f"slash_ring_{idx}_tilt", (0, 20, 0), root, rot=tilt_rot)
        rg = m.group(f"orbit_slash_{idx}", (0, 20, 0), tg)
        m.plane_y(rg, f"vfx_slash_ring_{idx}", 0, 20, 0, r_sz, r_sz, r_uv)

    needles = m.group("glow_side_needles", (0, 20, 0), root)
    m.plane_z(needles, "vfx_needle_l", -19, 20, 0.4, 24, 3.6, uv_needle, rot=(0, 0, 16))
    m.plane_z(needles, "vfx_needle_r", 19, 20, 0.4, 24, 3.6, uv_needle, rot=(0, 0, -18))

    m.anim("voltaic_charge", 1.50, "once", {
        "glow_core_orb": {
            "scale": [(0.00, (0.20, 0.20, 0.20)), (0.30, (0.95, 0.95, 0.95)), (1.15, (1.28, 1.28, 1.28)), (1.50, (0.02, 0.02, 0.02))],
            "rotation": [(0.00, (0, 0, 0)), (1.50, (0, 0, 360))],
        },
        "slash_ring_0_tilt": {"rotation": [(0.00, tilts[0][1], "step"), (1.50, tilts[0][1], "step")]},
        "slash_ring_1_tilt": {"rotation": [(0.00, tilts[1][1], "step"), (1.50, tilts[1][1], "step")]},
        "slash_ring_2_tilt": {"rotation": [(0.00, tilts[2][1], "step"), (1.50, tilts[2][1], "step")]},
        "orbit_slash_0": {
            "rotation": [(0.00, (0, 0, 0)), (0.75, (0, 180, 0)), (1.50, (0, 540, 0))],
            "scale": [(0.00, (0.15, 0.15, 0.15)), (0.25, (1.05, 1.05, 1.05)), (1.20, (1.20, 1.20, 1.20)), (1.50, (0.02, 0.02, 0.02))],
        },
        "orbit_slash_1": {
            "rotation": [(0.00, (0, 0, 0)), (0.75, (0, -180, 0)), (1.50, (0, -540, 0))],
            "scale": [(0.00, (0.05, 0.05, 0.05)), (0.35, (1.08, 1.08, 1.08)), (1.25, (1.24, 1.24, 1.24)), (1.50, (0.02, 0.02, 0.02))],
        },
        "orbit_slash_2": {
            "rotation": [(0.00, (0, 0, 0)), (0.75, (0, 180, 0)), (1.50, (0, 540, 0))],
            "scale": [(0.00, (0.05, 0.05, 0.05)), (0.45, (1.00, 1.00, 1.00)), (1.25, (1.16, 1.16, 1.16)), (1.50, (0.02, 0.02, 0.02))],
        },
        "glow_side_needles": {
            "scale": [(0.00, ZERO, "step"), (0.20, (1.15, 1.0, 1.0)), (0.60, (0.85, 1.0, 1.0)), (1.05, (1.28, 1.15, 1.0)), (1.40, ZERO, "step")],
        },
    })

    # 100% SEAMLESS voltaic_loop (1.00s): Z-spin core + single-axis Y linear 0->+-360 rings + symmetric pulse!
    m.anim("voltaic_loop", 1.00, "loop", {
        "glow_core_orb": {
            "rotation": [(0.00, (0, 0, 0), "linear"), (1.00, (0, 0, 360), "linear")],
            "scale": [(0.00, (1.0, 1.0, 1.0)), (0.25, (1.05, 1.05, 1.05)), (0.50, (1.10, 1.10, 1.10)), (0.75, (1.05, 1.05, 1.05)), (1.00, (1.0, 1.0, 1.0))],
        },
        "slash_ring_0_tilt": {"rotation": [(0.00, tilts[0][1], "step"), (1.00, tilts[0][1], "step")]},
        "slash_ring_1_tilt": {"rotation": [(0.00, tilts[1][1], "step"), (1.00, tilts[1][1], "step")]},
        "slash_ring_2_tilt": {"rotation": [(0.00, tilts[2][1], "step"), (1.00, tilts[2][1], "step")]},
        "orbit_slash_0": {"rotation": [(0.00, (0, 0, 0), "linear"), (1.00, (0, 360, 0), "linear")]},
        "orbit_slash_1": {"rotation": [(0.00, (0, 0, 0), "linear"), (1.00, (0, -360, 0), "linear")]},
        "orbit_slash_2": {"rotation": [(0.00, (0, 0, 0), "linear"), (1.00, (0, 360, 0), "linear")]},
        "glow_side_needles": {
            "scale": [(0.00, (0.85, 1.0, 1.0)), (0.50, (1.18, 1.0, 1.0)), (1.00, (0.85, 1.0, 1.0))],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 5. vfx_raikou_void_rift_ground — HUGE Non-Circular Irregular Torn Void Rift
# ---------------------------------------------------------------------------
def build_vfx_void_rift_ground():
    m = VfxModel("vfx_raikou_void_rift_ground", 256, 256)
    atlas = SpriteAtlas(256, 256)
    uv_rift = atlas.put(paint_irregular_void_rift_256(236, 148, seed=7))
    uv_cube = atlas.put(paint_solid_swatch(DEEP_COSMOS, 12, 12, rim=NEON_MAG))

    root = m.group("root", (0, 0, 0))
    rift = m.group("glow_void_rift", (0, 0.10, 0), root)
    m.plane_y(rift, "vfx_void_rift_floor", 0, 0.10, 0, 92, 58, uv_rift)

    cubes = m.group("float_void_cubes", (0, 4, 0), root)
    for k in range(10):
        ang = math.radians(k * 36.0 + 12.0)
        rad = 16.0 + (k % 3) * 8.5
        cx, cz = rad * math.cos(ang), rad * 0.65 * math.sin(ang)
        cy = 3.5 + (k % 4) * 3.8
        m.box(cubes, f"float_cube_{k}", (cx - 1.5, cy - 1.5, cz - 1.5), (cx + 1.5, cy + 1.5, cz + 1.5),
              uv_cube, rot=(18 * (k % 3), k * 28, 12))

    m.anim("void_rift_open", 3.00, "once", {
        "glow_void_rift": {
            "scale": [
                (0.00, (0.08, 1, 0.85)),
                (0.30, (1.05, 1, 1.05)),
                (2.45, (1.00, 1, 1.00)),
                (2.75, (0.14, 1, 0.90)),
                (2.95, (0, 1, 0), "step"),
                (3.00, (0, 1, 0), "step"),
            ],
        },
        "float_void_cubes": {
            "position": [(0.00, (0, -3, 0)), (1.10, (0, 7, 0)), (2.45, (0, 15, 0)), (3.00, (0, 0, 0))],
            "scale": [(0.00, ZERO, "step"), (0.25, (1.0, 1.0, 1.0)), (2.25, (0.9, 0.9, 0.9)), (2.65, ZERO, "step"), (3.00, ZERO, "step")],
            "rotation": [(0.00, (0, 0, 0)), (2.65, (0, 140, 0))],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 6. vfx_raikou_abyssal_impale — Inward-Impaling Curved Dark-Violet Spikes
# ---------------------------------------------------------------------------
def build_vfx_abyssal_impale():
    m = VfxModel("vfx_raikou_abyssal_impale", 128, 128)
    atlas = SpriteAtlas(128, 128)
    uv_spike = atlas.put(paint_curved_void_spike(26, 76))
    uv_flash = atlas.put(paint_sharp_x_spark(44))

    root = m.group("root", (0, 0, 0))
    # 6 curved barbed spikes placed at r=10..15u leaning INWARD toward target torso (0, 14, 0)
    specs = [
        (0,   12.0, 34, 7.6, 0.00),
        (60,  14.5, 38, 7.2, 0.05),
        (120, 11.0, 32, 7.8, 0.05),
        (180, 14.0, 36, 7.4, 0.10),
        (240, 10.5, 30, 7.6, 0.10),
        (300, 15.0, 40, 7.0, 0.15),
    ]
    tracks = {}
    for i, (ang_d, rad, h, w, t_off) in enumerate(specs):
        ang = math.radians(ang_d)
        sx, sz = rad * math.cos(ang), rad * math.sin(ang)
        sg = m.group(f"glow_impale_{i}", (sx, 0.0, sz), root)
        # Tilt inward toward center (0, 14, 0)
        rx = -math.sin(ang) * 32.0
        rz = math.cos(ang) * 32.0
        m.plane_z(sg, f"vfx_impale_{i}_a", sx, h / 2.0, sz, w, h, uv_spike, rot=(rx, -ang_d, rz))
        m.plane_x(sg, f"vfx_impale_{i}_b", sx, h / 2.0, sz, w, h, uv_spike, rot=(rx, -ang_d, rz))
        t_in = snap20(t_off + 0.05)
        t_pk = snap20(t_off + 0.20)
        t_hd = snap20(0.80 + t_off * 0.5)
        tracks[f"glow_impale_{i}"] = {
            "scale": [
                (0.00, (0.05, 0.01, 0.05), "step"),
                (t_in, (0.65, 0.12, 0.65)),
                (t_pk, (1.15, 1.25, 1.15)),
                (snap20(t_pk + 0.10), (1.0, 1.0, 1.0)),
                (t_hd, (0.95, 0.95, 0.95)),
                (1.10, ZERO, "step"),
                (1.20, ZERO, "step"),
            ],
        }

    flash = m.group("glow_impale_flash", (0, 14, 0), root)
    m.plane_z(flash, "vfx_impale_x_a", 0, 14, 0, 22, 22, uv_flash)
    m.plane_x(flash, "vfx_impale_x_b", 0, 14, 0, 22, 22, uv_flash)
    tracks["glow_impale_flash"] = {
        "scale": [(0.00, ZERO, "step"), (0.20, (1.35, 1.35, 1.35)), (0.35, (0.95, 0.95, 0.95)), (0.50, ZERO, "step"), (1.20, ZERO, "step")],
    }

    m.anim("impale_stab", 1.20, "once", tracks)
    m.save(atlas)


# ---------------------------------------------------------------------------
# 7. vfx_raikou_stance_emblem — Pure Hollow 3-Comma Mitsudomoe (NO Outer Ring!)
# ---------------------------------------------------------------------------
def build_vfx_stance_emblem():
    m = VfxModel("vfx_raikou_stance_emblem", 128, 128)
    atlas = SpriteAtlas(128, 128)
    uv_tomoe = atlas.put(paint_mitsudomoe(64))
    uv_ring = atlas.put(paint_ground_halo_ring(52))
    uv_flare = atlas.put(paint_x_flare(28))

    root = m.group("root", (0, 16, 0))
    emblem = m.group("glow_mitsudomoe", (0, 26, 0), root)
    m.plane_z(emblem, "vfx_tomoe_front", 0, 26, 0, 22, 22, uv_tomoe)
    m.plane_z(emblem, "vfx_tomoe_back", 0, 26, 0.35, 21, 21, uv_tomoe)

    aura = m.group("orbit_galaxy_aura", (0, 12, 0), root)
    m.plane_y(aura, "vfx_aura_ring_lo", 0, 2.5, 0, 26, 26, uv_ring)
    sp = m.group("float_aura_sparks", (0, 12, 0), aura)
    for k in range(3):
        a = math.radians(k * 120)
        m.plane_z(sp, f"float_spark_{k}", 11 * math.cos(a), 12 + (k - 1) * 4, 11 * math.sin(a), 5.5, 5.5, uv_flare)

    m.anim("emblem_awaken", 1.20, "once", {
        "glow_mitsudomoe": {
            "scale": [(0.00, (0.08, 0.08, 0.08)), (0.25, (1.28, 1.28, 1.28)), (0.75, (0.95, 0.95, 0.95)), (1.20, (0.42, 0.42, 0.42))],
            "rotation": [(0.00, (0, 0, 0)), (0.60, (0, 0, 180)), (1.20, (0, 0, 360))],
            "position": [(0.00, (0, -4, 0)), (0.30, (0, 2, 0)), (1.20, (0, 0, 0))],
        },
        "orbit_galaxy_aura": {
            "scale": [(0.00, (0.08, 0.08, 0.08)), (0.35, (1.15, 1.15, 1.15)), (1.20, (1.0, 1.0, 1.0))],
            "rotation": [(0.00, (0, 0, 0), "linear"), (1.20, (0, -360, 0), "linear")],
        },
    })
    m.anim("galaxy_aura_loop", 2.00, "loop", {
        "glow_mitsudomoe": {
            "scale": [(0.00, (0.42, 0.42, 0.42)), (0.50, (0.45, 0.45, 0.45)), (1.00, (0.48, 0.48, 0.48)), (1.50, (0.45, 0.45, 0.45)), (2.00, (0.42, 0.42, 0.42))],
            "rotation": [(0.00, (0, 0, 0), "linear"), (2.00, (0, 0, 360), "linear")],
        },
        "orbit_galaxy_aura": {"rotation": [(0.00, (0, 0, 0), "linear"), (2.00, (0, 360, 0), "linear")]},
        "float_aura_sparks": {"position": [(0.00, (0, 0, 0)), (1.00, (0, 2.5, 0)), (2.00, (0, 0, 0))]},
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 8. vfx_raikou_galaxy_beam — Sleek 4-Plane Star-Cross Prism (18-Block Rift)
# ---------------------------------------------------------------------------
def build_vfx_galaxy_beam():
    m = VfxModel("vfx_raikou_galaxy_beam", 128, 128)
    atlas = SpriteAtlas(128, 128)
    uv_beam = atlas.put(paint_starfield_beam(62, 22, seed=21))
    uv_flare = atlas.put(paint_x_flare(34))
    uv_shard = atlas.put(paint_solid_swatch(VOID_CORE, 10, 10, rim=HOT_MAG))

    root = m.group("root", (0, 14, 0))
    hilt = m.group("glow_hilt_x", (0, 14, -2), root)
    m.plane_z(hilt, "vfx_hilt_flash", 0, 14, -2, 18, 18, uv_flare)

    beam = m.group("glow_rift_corridor", (0, 14, -2), root)
    for ang in (0, 45, 90, 135):
        m.plane_x(beam, f"vfx_beam_fin_{ang}", 0, 14, -50, 96, 9.2, uv_beam, rot=(0, 0, ang))

    shards = m.group("float_rift_debris", (0, 14, -36), root)
    for k in range(6):
        zz = -14.0 - k * 14.0
        xx = (-6.5 if k % 2 == 0 else 6.5)
        m.box(shards, f"float_sq_{k}", (xx - 1.5, 12.5 + (k % 3) * 1.5, zz - 1.5), (xx + 1.5, 15.5 + (k % 3) * 1.5, zz + 1.5), uv_shard, rot=(20, k * 25, 10))

    m.anim("beam_cut", 1.20, "once", {
        "glow_hilt_x": {
            "scale": [(0.00, (0.35, 0.35, 0.35)), (0.10, (1.45, 1.45, 1.45)), (0.30, (1.0, 1.0, 1.0)), (0.90, (0.02, 0.02, 0.02))],
            "rotation": [(0.00, (0, 0, 0)), (0.30, (0, 0, 45)), (0.90, (0, 0, 90))],
        },
        "glow_rift_corridor": {
            "scale": [(0.00, (0.12, 0.12, 0.25)), (0.10, (0.22, 0.22, 1.0)), (0.20, (1.28, 1.28, 1.0)), (0.55, (1.12, 1.12, 1.0)), (0.95, (0.28, 0.28, 1.0)), (1.20, (0.02, 0.02, 0.90))],
        },
        "float_rift_debris": {
            "scale": [(0.00, ZERO, "step"), (0.20, (1.0, 1.0, 1.0)), (0.85, (1.15, 1.15, 1.15)), (1.20, (0.02, 0.02, 0.02))],
            "position": [(0.00, (0, 0, 0)), (1.20, (0, 5.0, -6.0))],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 9. vfx_raikou_sky_rift — MASSIVE Elongated Torn Starry Void Rift (NO Eyeball!)
# ---------------------------------------------------------------------------
def build_vfx_sky_rift():
    m = VfxModel("vfx_raikou_sky_rift", 256, 256)
    atlas = SpriteAtlas(256, 256)
    uv_rift = atlas.put(paint_elongated_sky_rift_256(244, 96, seed=99))
    uv_tomoe = atlas.put(paint_mitsudomoe(64))

    root = m.group("root", (0, 56, 0))
    sky = m.group("glow_sky_rift", (0, 56, 22), root)
    m.plane_z(sky, "vfx_sky_tear", 0, 56, 22, 128, 50, uv_rift)
    seal = m.group("glow_rift_mitsudomoe", (0, 56, 19), sky)
    m.plane_z(seal, "vfx_sky_tomoe", 0, 56, 19, 24, 24, uv_tomoe)

    m.anim("rift_diag_down", 3.50, "once", {
        "glow_sky_rift": {
            "rotation": [(0.00, (0, 0, 26), "step"), (3.50, (0, 0, 26), "step")],
            "scale": [(0.00, (0.05, 0.05, 1)), (0.20, (1.00, 0.05, 1)), (0.70, (1.05, 0.85, 1)), (2.70, (1.02, 0.82, 1)), (3.20, (0.95, 0.05, 1)), (3.50, ZERO, "step")],
        },
        "glow_rift_mitsudomoe": {
            "rotation": [(0.00, (0, 0, 0), "linear"), (3.50, (0, 0, 360), "linear")],
            "scale": [(0.00, ZERO, "step"), (0.65, (0.55, 0.55, 0.55)), (2.65, (0.50, 0.50, 0.50)), (3.20, ZERO, "step")],
        },
    })
    m.anim("rift_sky_giant", 4.50, "once", {
        "glow_sky_rift": {
            "rotation": [(0.00, (0, 0, -6), "step"), (4.50, (0, 0, -6), "step")],
            "scale": [(0.00, (0.05, 0.04, 1)), (0.25, (1.15, 0.06, 1)), (0.80, (1.25, 1.15, 1)), (3.90, (1.20, 1.10, 1)), (4.20, (1.05, 0.08, 1)), (4.50, ZERO, "step")],
        },
        "glow_rift_mitsudomoe": {
            "rotation": [(0.00, (0, 0, 0), "linear"), (4.50, (0, 0, 720), "linear")],
            "scale": [(0.00, ZERO, "step"), (0.75, (1.20, 1.20, 1.20)), (3.85, (1.15, 1.15, 1.15)), (4.25, ZERO, "step")],
        },
    })
    m.save(atlas)


# ---------------------------------------------------------------------------
# 10. vfx_raikou_divine_arm — Colossal Arm + REAL Sculpted Galaxy Odachi!
# ---------------------------------------------------------------------------
def build_vfx_divine_arm():
    m = VfxModel("vfx_raikou_divine_arm", 256, 256)
    atlas = SpriteAtlas(256, 256)
    uv_arm = atlas.put(paint_divine_arm_tex(32, 48, gold_bracer=False))
    uv_gold = atlas.put(paint_divine_arm_tex(32, 24, gold_bracer=True))
    uv_blade = atlas.put(paint_odachi_blade_colossal(96, 28))
    uv_tsuba = atlas.put(paint_solid_swatch(DEEP_VIOLET, 14, 14, rim=GOLD_MID))
    uv_shard = atlas.put(paint_solid_swatch(DEEP_COSMOS, 12, 12, rim=NEON_MAG))

    root = m.group("root", (0, 46, 0))
    shoulder = m.group("arm_shoulder", (0, 56, 12), root)
    m.box(shoulder, "arm_pauldron", (-9.5, 50, 6), (9.5, 62, 16), uv_arm)
    upper = m.group("arm_upper", (0, 52, 8), shoulder)
    m.box(upper, "arm_upper_mesh", (-6.5, 44, -2), (6.5, 56, 10), uv_arm)
    forearm = m.group("arm_forearm", (0, 44, -2), upper)
    m.box(forearm, "arm_forearm_mesh", (-5.8, 38, -16), (5.8, 49, 0), uv_arm)
    bracer = m.group("arm_bracer_gold", (0, 43, -12), forearm)
    m.box(bracer, "arm_bracer_cuff_a", (-7.6, 36.2, -13.5), (7.6, 50.2, -9.2), uv_gold)
    m.box(bracer, "arm_bracer_cuff_b", (-7.4, 36.6, -19.2), (7.4, 49.8, -15.0), uv_gold)
    hand = m.group("arm_hand", (0, 43, -21), bracer)
    m.box(hand, "arm_fist", (-6.0, 37.2, -26.5), (6.0, 48.8, -18.0), uv_arm)

    # REAL Sculpted Colossal RAIKOU Galaxy Odachi gripped by the Divine Hand (toward -Z)!
    sword = m.group("glow_colossal_odachi", (0, 43, -24), hand)
    # Pommel + Hilt inside/behind fist
    m.box(sword, "vfx_odachi_pommel", (-2.6, 40.0, -13.0), (2.6, 45.6, -8.5), uv_gold)
    m.box(sword, "vfx_odachi_hilt", (-1.8, 40.8, -26.5), (1.8, 45.2, -13.0), uv_tsuba)
    # Sculpted horned crescent Gold-Purple Tsuba guard (height 20u!)
    m.box(sword, "vfx_odachi_tsuba_core", (-2.4, 37.5, -29.5), (2.4, 48.5, -26.2), uv_tsuba)
    m.box(sword, "vfx_odachi_tsuba_horn_u", (-1.8, 47.0, -32.2), (1.8, 53.5, -27.5), uv_gold, rot=(-24, 0, 0))
    m.box(sword, "vfx_odachi_tsuba_horn_d", (-1.8, 32.5, -32.0), (1.8, 39.0, -27.5), uv_gold, rot=(24, 0, 0))
    # Golden Habaki collar
    m.box(sword, "vfx_odachi_habaki", (-2.1, 39.0, -33.2), (2.1, 47.2, -29.2), uv_gold)
    # Smooth 3-segment curved Nagasa blade + angled Kissaki tip (~76u blade length, gentle 4->8 deg Sori!)
    m.box(sword, "vfx_odachi_blade_1", (-1.3, 39.4, -56.0), (1.3, 47.0, -32.8), uv_blade)
    m.box(sword, "vfx_odachi_blade_2", (-1.1, 39.8, -80.0), (1.1, 46.8, -55.0), uv_blade, rot=(4, 0, 0))
    m.box(sword, "vfx_odachi_blade_3", (-0.9, 41.2, -101.0), (0.9, 47.4, -79.0), uv_blade, rot=(8, 0, 0))
    m.box(sword, "vfx_odachi_kissaki", (-0.7, 43.2, -109.5), (0.7, 48.2, -99.5), uv_blade, rot=(14, 0, 0))

    shards = m.group("float_void_shards", (0, 44, -18), shoulder)
    for k in range(8):
        ang = math.radians(k * 45.0)
        sx, sy = 15.0 * math.cos(ang), 44.0 + 11.0 * math.sin(ang)
        sz = -24.0 + (k % 3) * 8.0
        m.box(shards, f"float_cube_{k}", (sx - 1.6, sy - 1.6, sz - 1.6), (sx + 1.6, sy + 1.6, sz + 1.6), uv_shard, rot=(22, k * 35, 18))

    # 1. arm_raijin_down_slam (3.50s — matches 37.00s-38.30s straight-UP then straight-DOWN slam!)
    m.anim("arm_raijin_down_slam", 3.50, "once", {
        "arm_shoulder": {
            "position": [(0.00, (0, 0, 8)), (0.70, (0, 0, 6)), (1.20, (0, 8, -10)), (1.65, (0, -14, -18)), (2.20, (0, -10, -10)), (2.90, (0, 0, 8)), (3.50, (0, 0, 8))],
            "rotation": [(0.00, (68, 0, 0)), (0.70, (68, 0, 0)), (1.20, (68, 0, 0)), (1.65, (-58, 0, 0)), (2.20, (-40, 0, 0)), (2.90, (48, 0, 0)), (3.50, (48, 0, 0))],
            "scale": [(0.00, (0.02, 0.02, 0.02), "step"), (0.70, (0.25, 0.25, 0.25)), (1.05, (1.0, 1.0, 1.0)), (2.25, (0.95, 0.95, 0.95)), (2.85, (0.08, 0.08, 0.08)), (2.95, ZERO, "step"), (3.50, ZERO, "step")],
        },
        "arm_forearm": {
            "rotation": [(0.00, (18, 0, 0)), (1.20, (18, 0, 0)), (1.65, (-22, 0, 0)), (2.20, (-12, 0, 0)), (3.50, (10, 0, 0))],
        },
        "glow_colossal_odachi": {
            "rotation": [(0.00, (12, 0, 0)), (1.20, (12, 0, 0)), (1.65, (-16, 0, 0)), (3.50, (8, 0, 0))],
        },
        "float_void_shards": {
            "scale": [(0.00, ZERO, "step"), (1.10, (1.0, 1.0, 1.0)), (2.40, (1.25, 1.25, 1.25)), (2.90, ZERO, "step")],
            "rotation": [(0.00, (0, 0, 0), "linear"), (3.50, (0, 360, 0), "linear")],
        },
    })

    # 2. arm_ult_galaxy_cleave (4.50s — matches 58.50s-60.50s colossal arm reaching out & horizontal-diagonal cleave!)
    m.anim("arm_ult_galaxy_cleave", 4.50, "once", {
        "arm_shoulder": {
            "position": [(0.00, (0, 0, 10)), (0.90, (0, 0, 8)), (1.90, (10, -4, -12)), (2.60, (-12, -10, -18)), (3.15, (-10, -8, -12)), (3.85, (0, 0, 8)), (4.50, (0, 0, 10))],
            "rotation": [(0.00, (-18, -55, 0)), (0.90, (-18, -55, 0)), (1.90, (-22, -55, 0)), (2.60, (-32, 65, 18)), (3.15, (-28, 52, 14)), (3.85, (-18, 0, 0)), (4.50, (-18, 0, 0))],
            "scale": [(0.00, (0.02, 0.02, 0.02), "step"), (0.90, (0.25, 0.25, 0.25)), (1.50, (1.05, 1.05, 1.05)), (3.20, (0.95, 0.95, 0.95)), (3.80, (0.08, 0.08, 0.08)), (3.90, ZERO, "step"), (4.50, ZERO, "step")],
        },
        "arm_forearm": {
            "rotation": [(0.00, (-10, -18, 0)), (1.90, (-14, -22, 0)), (2.60, (-18, 22, 0)), (3.85, (-8, 0, 0)), (4.50, (-8, 0, 0))],
        },
        "glow_colossal_odachi": {
            "rotation": [(0.00, (6, -15, 0)), (1.90, (8, -18, 0)), (2.60, (-12, 20, 0)), (3.85, (4, 0, 0)), (4.50, (4, 0, 0))],
        },
        "float_void_shards": {
            "scale": [(0.00, ZERO, "step"), (1.20, (1.1, 1.1, 1.1)), (2.80, (1.45, 1.45, 1.45)), (3.80, ZERO, "step")],
            "rotation": [(0.00, (0, 0, 0), "linear"), (4.50, (0, 360, 0), "linear")],
        },
    })
    m.save(atlas)


def main():
    build_vfx_crescent_slash()
    build_vfx_lightning_burst()
    build_vfx_galaxy_dash()
    build_vfx_voltaic_orb()
    build_vfx_void_rift_ground()
    build_vfx_abyssal_impale()
    build_vfx_stance_emblem()
    build_vfx_galaxy_beam()
    build_vfx_sky_rift()
    build_vfx_divine_arm()


if __name__ == "__main__":
    main()
