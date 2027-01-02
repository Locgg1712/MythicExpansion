#!/usr/bin/env python3
"""Procedural generator (v2.2 Polished) for all 7 The Sculk Terror BetterModel VFX models.

Outputs (under packs/sculk-terror/models/):
  1. sculk_claw_marks.{bbmodel,png,_e.png}        - clip: claw_rake (1.00s / 20t)
  2. sculk_spin_slash.{bbmodel,png,_e.png}        - clips: slash_360 (0.80s / 16t), ribbon_beam (1.20s / 24t), dash_arc (0.80s / 16t)
  3. sculk_emerging_spikes.{bbmodel,png,_e.png}   - clips: telegraph_pillar (0.80s / 16t), spike_erupt (1.40s / 28t)
  4. sculk_spike_crater.{bbmodel,png,_e.png}      - clips: laser_channel (1.00s / 20t), crystal_forest (1.80s / 36t)
  5. sculk_table_flip_rocks.{bbmodel,png,_e.png}  - clips: table_flip (1.40s / 28t), serious_flip (1.80s / 36t)
  6. sculk_dig_fx.{bbmodel,png,_e.png}            - clips: dig_cue (0.80s / 16t), dig_erupt (1.20s / 24t)
  7. sculk_dimensional_rift.{bbmodel,png,_e.png}  - clips: rift_burst (1.50s / 30t), rift_shatter (2.40s / 48t)

v2.2 targeted polish:
  - Crisp deep ocean-teal/dark-slate contrast border (#042129-#084B59) around ALL cyan/white
    blades, claw streaks, slash arcs, rift cracks, and crystal bevels for #C9DAE4 daylight readability.
  - Bright white/pale-cyan core capped <=20% of opaque pixels; borders kept non-emissive in _e.png.
  - 5-tier stepped pointed crystal spears on sculk_emerging_spikes & sculk_spike_crater.
  - T-crossbar stub removed from sculk_claw_marks; double-ended needle taper on all claw streaks & fins.
  - Continuous 16-segment toothed crescent slash_360 (no quadrant gaps or stray toothpicks; legible t=0.10s).
  - Connected tangent-aligned 12-segment sweeping ribbon_beam (no floating LEGO bricks; zero leftovers at t=0.95s).
  - Kinetic forward-lunging, stretching, diving dash_arc animation.
  - Organic asymmetric vertex-connected shattering-glass sculk_dimensional_rift with smooth unfold
    (fixed catmullrom zero-hold overshoot pop!).
  - Grounded asymmetric ballistic-arc debris on table_flip / serious_flip (no hovering overhead halo).
  - Broader stepped swirling vortex crater + interlocked fissure blades + ballistic shards on sculk_dig_fx.

Format: Blockbench 5.0 `free`, per-face integer UVs, embedded + external RGBA PNG + _e.png emissive map.
Strict 20 TPS (0.05s) keyframe grid, smooth catmullrom/bezier + snap-hold-fade easing.
"""

from __future__ import annotations

import base64
import io
import json
import math
import random
import uuid
from pathlib import Path
from typing import Callable, Dict, List, Optional, Sequence, Tuple

from PIL import Image

REPO_ROOT = Path(__file__).resolve().parents[3]
OUT_DIR = REPO_ROOT / "packs" / "sculk-terror" / "models"
OUT_DIR.mkdir(parents=True, exist_ok=True)

# ---------------------------------------------------------------------------
# Color Palettes (razor-sharp on BOTH #0E1318 dark AND #C9DAE4 bright daylight)
# ---------------------------------------------------------------------------
RGBA = Tuple[int, int, int, int]

TRANSPARENT: RGBA = (0, 0, 0, 0)

# Sculk Cyan Energy (dark ocean-teal perimeter -> vibrant mid -> tight white-cyan core)
CYAN_BORDER: RGBA = (4, 33, 41, 255)          # #042129 (crisp daylight silhouette frame!)
CYAN_OUTER_DARK: RGBA = (6, 51, 61, 255)      # #06333D
CYAN_RIM: RGBA = (8, 75, 89, 255)             # #084B59
CYAN_DEEP: RGBA = (12, 118, 132, 255)         # #0C7684
CYAN_MID: RGBA = (18, 172, 186, 255)          # #12ACBA
CYAN_BRIGHT: RGBA = (38, 218, 226, 255)       # #26DAE2
CYAN_HALO: RGBA = (98, 238, 244, 255)         # #62EEF4
CYAN_ICE: RGBA = (188, 250, 255, 255)         # #BCFAFF (keep core+ice <= 20%!)
CYAN_CORE: RGBA = (242, 255, 255, 255)        # #F2FFFF

# Telegraph Orange-Gold
ORG_BORDER: RGBA = (66, 20, 2, 255)           # #421402
ORG_OUTER: RGBA = (92, 31, 4, 255)            # #5C1F04
ORG_RIM: RGBA = (158, 56, 8, 255)             # #9E3808
ORG_MID: RGBA = (217, 91, 20, 255)            # #D95B14
ORG_BRIGHT: RGBA = (245, 134, 34, 255)        # #F58622
ORG_HALO: RGBA = (255, 178, 68, 255)          # #FFB244
ORG_CORE: RGBA = (255, 240, 184, 255)         # #FFF0B8

# Deepslate / Deep-Dark Rock
STONE_DEEP: RGBA = (14, 19, 25, 255)          # #0E1319
STONE_DARK: RGBA = (23, 29, 37, 255)          # #171D25
STONE_MID: RGBA = (34, 44, 54, 255)           # #222C36
STONE_LIGHT: RGBA = (48, 60, 72, 255)         # #303C48
STONE_BEVEL: RGBA = (64, 80, 94, 255)         # #40505E
SCULK_DARK: RGBA = (7, 50, 58, 255)           # #07323A


def _em(c: RGBA, strength: float) -> RGBA:
    """Scale RGB for controlled _e.png emissive glow (keeps alpha crisp)."""
    if c[3] == 0 or strength <= 0.0:
        return TRANSPARENT
    return (
        min(255, max(0, int(round(c[0] * strength)))),
        min(255, max(0, int(round(c[1] * strength)))),
        min(255, max(0, int(round(c[2] * strength)))),
        255,
    )


def _apply_border(
    tc: Image.Image,
    te: Image.Image,
    w: int,
    h: int,
    border_c: RGBA = CYAN_BORDER,
    border_em: RGBA = TRANSPARENT,
    include_edges: bool = True,
) -> None:
    """Frame every opaque island perimeter with a crisp dark border pixel (non-emissive by default)."""
    pc, pe = tc.load(), te.load()
    to_dark: List[Tuple[int, int]] = []
    for y in range(h):
        for x in range(w):
            if pc[x, y][3] == 0:
                continue
            is_edge = include_edges and (x == 0 or x == w - 1 or y == 0 or y == h - 1)
            if is_edge:
                to_dark.append((x, y))
                continue
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if 0 <= nx < w and 0 <= ny < h and pc[nx, ny][3] == 0:
                    to_dark.append((x, y))
                    break
    for x, y in to_dark:
        pc[x, y] = border_c
        pe[x, y] = border_em


def _uid(seed_str: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"sculk-terror-vfx:{seed_str}"))


def _tick(t: int) -> float:
    return round(t * 0.05, 2)


def _euler_align_x(dx: float, dy: float, dz: float, bank_deg: float = 0.0) -> Tuple[float, float, float]:
    """Return Blockbench (rx, ry, rz) degrees (ZYX intrinsic = Rz*Ry*Rx) aligning +X along (dx, dy, dz)."""
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    if length < 1e-6:
        return (bank_deg, 0.0, 0.0)
    ux, uy, uz = dx / length, dy / length, dz / length
    ry = -math.degrees(math.asin(max(-1.0, min(1.0, uz))))
    rz = math.degrees(math.atan2(uy, ux))
    return (round(bank_deg, 3), round(ry, 3), round(rz, 3))


def _hold_zero_scale(start_t: int, end_t: int, val_zero: Tuple[float, float, float] = (0.0, 0.0, 0.0)) -> list:
    """Strictly non-overshooting zero-scale hold from tick 0 until start_t (prevents catmullrom pop!)."""
    if start_t <= 0:
        return [("scale", 0, val_zero, "linear")]
    kfs = [("scale", 0, val_zero, "step")]
    if start_t >= 2:
        kfs.append(("scale", start_t - 1, val_zero, "step"))
    kfs.append(("scale", start_t, val_zero, "linear"))
    return kfs


def _ballistic_pos_kfs(
    start_t: int,
    land_t: int,
    end_t: int,
    dx: float,
    dz: float,
    peak_h: float,
    y0: float = -2.0,
    bounce_h: float = 0.0,
    y_end: float = -3.0,
    step_t: int = 3,
) -> list:
    """Generate parabolic gravity arc position keyframes on strict 20 TPS integer ticks."""
    kfs = [("position", 0, (0.0, y0, 0.0), "step")]
    if start_t >= 2:
        kfs.append(("position", start_t - 1, (0.0, y0, 0.0), "step"))
    kfs.append(("position", start_t, (0.0, 0.0, 0.0), "linear"))
    dur = max(2, land_t - start_t)
    t = start_t + step_t
    while t < land_t:
        u = (t - start_t) / dur
        py = 4.0 * peak_h * u * (1.0 - u)
        px = dx * u
        pz = dz * u
        kfs.append(("position", t, (round(px, 2), round(py, 2), round(pz, 2)), "linear"))
        t += step_t
    kfs.append(("position", land_t, (round(dx, 2), 0.0, round(dz, 2)), "linear"))
    if bounce_h > 0.2 and land_t + 3 < end_t:
        mid_b = land_t + 2
        down_b = min(end_t - 1, land_t + 4)
        kfs.append(("position", mid_b, (round(dx * 1.07, 2), round(bounce_h, 2), round(dz * 1.07, 2)), "catmullrom"))
        kfs.append(("position", down_b, (round(dx * 1.13, 2), 0.0, round(dz * 1.13, 2)), "bezier"))
    kfs.append(("position", end_t, (round(dx * 1.18, 2), y_end, round(dz * 1.18, 2)), "linear"))
    return kfs


# ---------------------------------------------------------------------------
# Shelf Atlas Packer (guaranteed integer UVs, >= 1px padding, RGBA + _e.png)
# ---------------------------------------------------------------------------
class AtlasPacker:
    def __init__(self, width: int, height: int, padding: int = 1):
        self.width = width
        self.height = height
        self.padding = padding
        self.color = Image.new("RGBA", (width, height), TRANSPARENT)
        self.emissive = Image.new("RGBA", (width, height), TRANSPARENT)
        self._x = padding
        self._y = padding
        self._row_h = 0
        self._cache: Dict[str, Tuple[int, int, int, int]] = {}

    def alloc(
        self,
        key: str,
        w: int,
        h: int,
        painter: Callable[[Image.Image, Image.Image, int, int], None],
    ) -> Tuple[int, int, int, int]:
        if key in self._cache:
            return self._cache[key]
        w = int(w)
        h = int(h)
        assert w >= 1 and h >= 1, f"Bad island size {key}: {w}x{h}"
        if self._x + w + self.padding > self.width:
            self._x = self.padding
            self._y += self._row_h + self.padding
            self._row_h = 0
        if self._y + h + self.padding > self.height:
            raise RuntimeError(
                f"Atlas overflow ({self.width}x{self.height}) packing {key} ({w}x{h}) at y={self._y}"
            )
        x0, y0 = self._x, self._y
        tile_c = Image.new("RGBA", (w, h), TRANSPARENT)
        tile_e = Image.new("RGBA", (w, h), TRANSPARENT)
        painter(tile_c, tile_e, w, h)
        self.color.paste(tile_c, (x0, y0))
        self.emissive.paste(tile_e, (x0, y0))
        rect = (x0, y0, x0 + w, y0 + h)
        self._cache[key] = rect
        self._x += w + self.padding
        self._row_h = max(self._row_h, h)
        return rect

    def png_bytes(self, img: Image.Image) -> bytes:
        buf = io.BytesIO()
        img.save(buf, format="PNG")
        return buf.getvalue()

    def data_uri(self) -> str:
        b64 = base64.b64encode(self.png_bytes(self.color)).decode("ascii")
        return f"data:image/png;base64,{b64}"

    def core_ratio(self) -> float:
        """Fraction of opaque pixels with high brightness (luminance > 220)."""
        px = self.color.load()
        total = 0
        bright = 0
        for y in range(self.height):
            for x in range(self.width):
                r, g, b, a = px[x, y]
                if a == 0:
                    continue
                total += 1
                lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
                if lum > 220:
                    bright += 1
        return (bright / total) if total else 0.0


# ---------------------------------------------------------------------------
# Sharp Angular Minecraft-Voxel Texture Painters (Daylight #C9DAE4 rimmed!)
# ---------------------------------------------------------------------------
def paint_claw_streak(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 0) -> None:
    """Double-ended needle/claw gash along Y with crisp dark ocean-teal border."""
    pc, pe = tc.load(), te.load()
    cx = (w - 1) / 2.0
    cy = (h - 1) / 2.0
    for y in range(h):
        ny = abs(y - cy) / max(1.0, cy)  # 0 center, 1 tip
        half_w = (1.0 - (ny ** 1.18)) * (w * 0.56)
        if ny > 0.90:
            half_w = max(0.45, half_w)
        for x in range(w):
            dx = abs(x - cx)
            if dx > half_w + 0.15:
                continue
            ratio = dx / max(0.5, half_w)
            if ny < 0.34 and ratio < 0.16 and w >= 5:
                c, e = CYAN_CORE, _em(CYAN_CORE, 0.98)
            elif ny < 0.52 and ratio < 0.28 and w >= 4:
                c, e = CYAN_ICE, _em(CYAN_ICE, 0.90)
            elif ratio < 0.58:
                c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.80)
            elif ratio < 0.78:
                c, e = CYAN_MID, _em(CYAN_MID, 0.65)
            else:
                c, e = CYAN_RIM, _em(CYAN_RIM, 0.35)
            pc[x, y] = c
            pe[x, y] = e
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=True)


def paint_claw_streak_horiz(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 0) -> None:
    """Double-ended needle/claw fin along X (clean diamond taper matching flat claw from side views)."""
    pc, pe = tc.load(), te.load()
    cx = (w - 1) / 2.0
    cy = (h - 1) / 2.0
    for x in range(w):
        nx = abs(x - cx) / max(1.0, cx)  # 0 center, 1 tip
        half_h = (1.0 - (nx ** 1.15)) * (h * 0.56)
        if nx > 0.90:
            half_h = max(0.45, half_h)
        for y in range(h):
            dy = abs(y - cy)
            if dy > half_h + 0.15:
                continue
            ratio = dy / max(0.5, half_h)
            if nx < 0.35 and ratio < 0.25 and h >= 3:
                c, e = CYAN_ICE, _em(CYAN_ICE, 0.92)
            elif nx < 0.65 and ratio < 0.58:
                c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.80)
            elif nx < 0.88:
                c, e = CYAN_MID, _em(CYAN_MID, 0.65)
            else:
                c, e = CYAN_OUTER_DARK, _em(CYAN_RIM, 0.32)
            pc[x, y] = c
            pe[x, y] = e
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=False)
    # Border only top/bottom center edges while keeping sharp 1px tips cyan-rimmed
    for x in range(w):
        for y in (0, h - 1):
            if pc[x, y][3] > 0:
                pc[x, y] = CYAN_BORDER if abs(x - cx) / max(1.0, cx) < 0.72 else CYAN_OUTER_DARK
                pe[x, y] = TRANSPARENT


def paint_slash_blade(
    tc: Image.Image, te: Image.Image, w: int, h: int, teeth: int = 4, flip: bool = False, seed: int = 1
) -> None:
    """Jagged sawtooth crescent segment with dark-teal border on BOTH outer teeth and inner leading edge."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    for x in range(w):
        u = x / max(1, w - 1)
        edge_taper = 1.0 - 0.14 * abs(u * 2 - 1)
        tooth = abs(((x * teeth) % max(2, w)) - max(1, w // 2)) / max(1.0, w / 2.0)
        outer_cut = int(round((1.0 - edge_taper * (0.64 + 0.36 * tooth)) * (h * 0.44)))
        inner_cut = 0
        for y in range(h):
            yy = (h - 1 - y) if flip else y
            if yy < outer_cut or yy > h - 1 - inner_cut:
                continue
            span = max(1, (h - 1 - inner_cut) - outer_cut)
            v = (yy - outer_cut) / span  # 0 outer toothed edge -> 1 inner leading edge
            if v < 0.22:
                c, e = CYAN_OUTER_DARK, _em(CYAN_RIM, 0.28)
            elif v < 0.44:
                c, e = CYAN_RIM if rng.random() > 0.22 else CYAN_DEEP, _em(CYAN_DEEP, 0.52)
            elif v < 0.66:
                c, e = CYAN_MID, _em(CYAN_MID, 0.68)
            elif v < 0.82:
                c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.84)
            elif v < 0.92:
                c, e = CYAN_ICE if (x + seed) % 3 != 0 else CYAN_CORE, _em(CYAN_ICE, 0.94)
            else:
                c, e = CYAN_RIM, _em(CYAN_RIM, 0.35)
            pc[x, y] = c
            pe[x, y] = e
    # Keep outer/inner silhouette framed crisply on daylight, leave side seams seamless!
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=False)
    for x in range(w):
        for y in (0, h - 1):
            if pc[x, y][3] > 0:
                pc[x, y] = CYAN_BORDER
                pe[x, y] = TRANSPARENT


def paint_dash_crescent(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 12) -> None:
    """Sweeping curved scythe crescent with crisp #042129 rim around BOTH edges."""
    pc, pe = tc.load(), te.load()
    for x in range(w):
        u = x / max(1, w - 1)  # 0 back tail -> 1 leading tip
        curve_y = 0.14 + 0.70 * ((u - 0.64) ** 2) / 0.44
        band = 0.06 + 0.36 * math.sin(math.pi * (u ** 0.82))
        for y in range(h):
            v = y / max(1, h - 1)
            dist = v - curve_y
            if dist < -0.02 or dist > band:
                continue
            if u < 0.32 and dist > band * 0.62 and ((x + seed) % 3 == 0):
                continue
            n = dist / max(0.05, band)
            if n < 0.18:
                c, e = CYAN_RIM, _em(CYAN_RIM, 0.35)
            elif n < 0.34 and u > 0.25:
                c, e = CYAN_CORE if (u > 0.45 and (x % 2 == 0)) else CYAN_ICE, _em(CYAN_ICE, 0.94)
            elif n < 0.62:
                c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.80)
            elif n < 0.84:
                c, e = CYAN_MID, _em(CYAN_MID, 0.64)
            else:
                c, e = CYAN_OUTER_DARK, _em(CYAN_RIM, 0.30)
            pc[x, y] = c
            pe[x, y] = e
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=True)


def paint_ribbon_bar(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 2) -> None:
    """Sleek polygonal cyan ribbon segment with razor #042129 top/bottom border & tight glowing vein."""
    pc, pe = tc.load(), te.load()
    mid_y = h // 2
    for y in range(h):
        for x in range(w):
            if h >= 3 and (y == 0 or y == h - 1):
                c, e = CYAN_BORDER, TRANSPARENT
            elif h >= 5 and (y == 1 or y == h - 2):
                c, e = CYAN_RIM if (x + seed) % 4 != 0 else CYAN_DEEP, _em(CYAN_DEEP, 0.48)
            elif y == mid_y and (x + seed) % 5 != 0:
                c, e = CYAN_ICE if (x + seed) % 4 == 0 else CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.88)
            elif (x + y * 2 + seed) % 6 == 0:
                c, e = CYAN_DEEP, _em(CYAN_DEEP, 0.56)
            else:
                c, e = CYAN_MID, _em(CYAN_MID, 0.70)
            pc[x, y] = c
            pe[x, y] = e


def paint_laser_beam(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 3) -> None:
    """Razor-sharp cyan-white laser beam framed with deep ocean-teal edges (never washes out!)."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    cx = (w - 1) / 2.0
    for y in range(h):
        pulse = 0.06 * math.sin(y * 0.7 + seed)
        for x in range(w):
            if w >= 3 and (x == 0 or x == w - 1):
                pc[x, y] = CYAN_BORDER if (y + seed) % 7 != 0 else CYAN_RIM
                pe[x, y] = TRANSPARENT if (y + seed) % 7 != 0 else _em(CYAN_RIM, 0.35)
                continue
            ratio = abs(x - cx) / max(0.5, cx + 0.01) if w > 1 else 0.0
            ratio = max(0.0, ratio - pulse)
            if w <= 2:
                if (y + x + seed) % 4 == 0:
                    c, e = CYAN_ICE, _em(CYAN_ICE, 0.92)
                elif (y + seed) % 3 == 0:
                    c, e = CYAN_DEEP, _em(CYAN_DEEP, 0.58)
                else:
                    c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.82)
            elif ratio < 0.25:
                c, e = CYAN_CORE if (y + seed) % 3 == 0 else CYAN_ICE, _em(CYAN_CORE, 0.96)
            elif ratio < 0.52:
                c, e = CYAN_BRIGHT if rng.random() > 0.25 else CYAN_HALO, _em(CYAN_BRIGHT, 0.82)
            else:
                c, e = CYAN_MID, _em(CYAN_MID, 0.64)
            pc[x, y] = c
            pe[x, y] = e


def paint_pillar_orange(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 4) -> None:
    """Vertical orange-gold warning telegraph light pillar framed with dark-amber border."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    cx = (w - 1) / 2.0
    for y in range(h):
        ny = y / max(1, h - 1)
        band = (y % 6 == 0)
        for x in range(w):
            dx = abs(x - cx) / max(0.5, cx + 0.01) if w > 1 else 0.0
            if ny < 0.06 and dx > 0.55 and rng.random() < 0.45:
                continue
            if w >= 4 and (x == 0 or x == w - 1):
                c, e = ORG_BORDER, TRANSPARENT
            elif dx < 0.24 and ny > 0.14:
                c, e = ORG_CORE if (y % 3 == 0) else ORG_HALO, _em(ORG_CORE, 0.96)
            elif dx < 0.52:
                c, e = ORG_HALO if not band else ORG_CORE, _em(ORG_HALO, 0.86)
            elif dx < 0.82:
                c, e = ORG_BRIGHT if not band else ORG_HALO, _em(ORG_BRIGHT, 0.74)
            else:
                c, e = ORG_RIM, _em(ORG_MID, 0.48)
            pc[x, y] = c
            pe[x, y] = e
    _apply_border(tc, te, w, h, ORG_BORDER, TRANSPARENT, include_edges=True)


def paint_deepslate(
    tc: Image.Image, te: Image.Image, w: int, h: int, vein: Optional[str] = None, seed: int = 5
) -> None:
    """Chunky cobbled deepslate stone with crisp bevels and optional emissive cyan/orange fissures."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    shades = [STONE_DEEP, STONE_DARK, STONE_MID, STONE_LIGHT, STONE_BEVEL]
    for y in range(h):
        for x in range(w):
            edge = x == 0 or x == w - 1 or y == 0 or y == h - 1
            if edge:
                c = STONE_BEVEL if (y == 0 or x == 0) else STONE_DEEP
            else:
                idx = 1 + rng.randint(0, 2)
                if (x // 2 + y // 3) % 3 == 0:
                    idx = min(3, idx + 1)
                if rng.random() < 0.14:
                    idx = 0
                c = shades[idx]
            pc[x, y] = c
            pe[x, y] = TRANSPARENT

    if vein in ("cyan", "orange"):
        vx = rng.randint(max(0, w // 4), max(0, (3 * w) // 4))
        for y in range(h):
            if y % 2 == 0:
                vx = max(0, min(w - 1, vx + rng.choice([-1, 0, 1])))
            for ox in (-1, 1):
                xx = vx + ox
                if 0 <= xx < w:
                    if vein == "cyan":
                        pc[xx, y] = CYAN_RIM
                        pe[xx, y] = _em(CYAN_MID, 0.46)
                    else:
                        pc[xx, y] = ORG_RIM
                        pe[xx, y] = _em(ORG_MID, 0.50)
            if vein == "cyan":
                pc[vx, y] = CYAN_ICE if (y % 4 == 0) else CYAN_BRIGHT
                pe[vx, y] = _em(CYAN_ICE if (y % 4 == 0) else CYAN_BRIGHT, 0.92)
            else:
                pc[vx, y] = ORG_CORE if (y % 4 == 0) else ORG_HALO
                pe[vx, y] = _em(ORG_CORE if (y % 4 == 0) else ORG_HALO, 0.94)


def paint_crystal_facet(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 6) -> None:
    """Faceted icy cyan crystal spire face with crisp dark ocean-teal border (pops on daylight!)."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    for y in range(h):
        ny = y / max(1, h - 1)  # 0 top tip -> 1 bottom rock socket
        for x in range(w):
            nx = x / max(1, w - 1)
            on_edge = x == 0 or x == w - 1 or y == 0 or y == h - 1
            facet = nx + ny * 0.55
            if w == 1:
                # 1px razor needle cap: deep teal tip/base framing vibrant cyan glint
                if y == 0 or y == h - 1:
                    c, e = CYAN_BORDER, TRANSPARENT
                elif y == 1:
                    c, e = CYAN_ICE, _em(CYAN_ICE, 0.92)
                elif y % 2 == 0:
                    c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.80)
                else:
                    c, e = CYAN_DEEP, _em(CYAN_DEEP, 0.55)
            elif on_edge:
                if y == 0 or x == 0 or x == w - 1:
                    c, e = CYAN_BORDER, TRANSPARENT
                else:
                    c, e = CYAN_OUTER_DARK, _em(CYAN_RIM, 0.28)
            elif ny > 0.78:
                c, e = CYAN_OUTER_DARK if rng.random() > 0.3 else SCULK_DARK, _em(CYAN_RIM, 0.34)
            elif ny < 0.28 and abs(nx - 0.45) < 0.26:
                c, e = CYAN_CORE if (x + y) % 2 == 0 else CYAN_ICE, _em(CYAN_CORE, 0.96)
            elif facet < 0.52:
                c, e = CYAN_HALO if rng.random() > 0.35 else CYAN_BRIGHT, _em(CYAN_HALO, 0.82)
            elif facet < 0.82:
                c, e = CYAN_BRIGHT if rng.random() > 0.28 else CYAN_MID, _em(CYAN_BRIGHT, 0.72)
            else:
                c, e = CYAN_DEEP if rng.random() > 0.25 else CYAN_RIM, _em(CYAN_MID, 0.50)
            pc[x, y] = c
            pe[x, y] = e


def paint_crack_strip(
    tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 7, solid: bool = False
) -> None:
    """Sharp stepped shattered-glass crack framed with #042129 dark-teal perimeter."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    if solid:
        for y in range(h):
            for x in range(w):
                if h >= 3 and (y == 0 or y == h - 1):
                    pc[x, y] = CYAN_BORDER
                    pe[x, y] = TRANSPARENT
                elif w >= 4 and (x == 0 or x == w - 1):
                    pc[x, y] = CYAN_OUTER_DARK
                    pe[x, y] = _em(CYAN_RIM, 0.25)
                elif h >= 3 and y == h // 2:
                    pc[x, y] = CYAN_ICE if (x + seed) % 3 == 0 else CYAN_BRIGHT
                    pe[x, y] = _em(CYAN_ICE, 0.92)
                else:
                    pc[x, y] = CYAN_MID if (x + seed) % 2 == 0 else CYAN_DEEP
                    pe[x, y] = _em(CYAN_MID, 0.68)
        return
    if w >= h:
        cy = h // 2
        for x in range(w):
            if x % 3 == 0 and h >= 4:
                cy = max(1, min(h - 2, cy + rng.choice([-1, 0, 1])))
            for dy in (-1, 1):
                yy = cy + dy
                if 0 <= yy < h:
                    pc[x, yy] = CYAN_RIM if (x + seed) % 3 == 0 else CYAN_MID
                    pe[x, yy] = _em(CYAN_MID, 0.56)
            pc[x, cy] = CYAN_CORE if (x + seed) % 5 == 0 else CYAN_BRIGHT
            pe[x, cy] = _em(CYAN_BRIGHT, 0.90)
    else:
        cx = w // 2
        for y in range(h):
            if y % 3 == 0 and w >= 4:
                cx = max(1, min(w - 2, cx + rng.choice([-1, 0, 1])))
            for dx in (-1, 1):
                xx = cx + dx
                if 0 <= xx < w:
                    pc[xx, y] = CYAN_RIM if (y + seed) % 3 == 0 else CYAN_MID
                    pe[xx, y] = _em(CYAN_MID, 0.56)
            pc[cx, y] = CYAN_CORE if (y + seed) % 5 == 0 else CYAN_BRIGHT
            pe[cx, y] = _em(CYAN_BRIGHT, 0.90)
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=True)


def paint_rune_bar(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 8) -> None:
    """Floating angular cyan rune bar / halo segment framed in #042129."""
    pc, pe = tc.load(), te.load()
    for y in range(h):
        for x in range(w):
            edge = x == 0 or x == w - 1 or y == 0 or y == h - 1
            glyph = w >= 6 and (x % 3 == 1) and (y == h // 2)
            if edge:
                c, e = CYAN_BORDER, TRANSPARENT
            elif glyph:
                c, e = CYAN_ICE if (x + seed) % 2 == 0 else CYAN_BRIGHT, _em(CYAN_ICE, 0.92)
            elif (x + y) % 2 == 0:
                c, e = CYAN_MID, _em(CYAN_MID, 0.72)
            else:
                c, e = CYAN_DEEP, _em(CYAN_DEEP, 0.56)
            pc[x, y] = c
            pe[x, y] = e


def paint_dig_vortex(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 9) -> None:
    """Broad dark-slate swirling sculk vortex ring with crisp cyan spiral cracks."""
    rng = random.Random(seed)
    pc, pe = tc.load(), te.load()
    cx, cy = (w - 1) / 2.0, (h - 1) / 2.0
    for y in range(h):
        for x in range(w):
            dx, dy = (x - cx) / max(1.0, cx), (y - cy) / max(1.0, cy)
            r = math.sqrt(dx * dx + dy * dy)
            ang = math.atan2(dy, dx)
            swirl = math.sin(ang * 4.0 + r * 6.5 + seed * 0.4)
            if r > 0.98:
                continue
            if r > 0.88:
                if swirl < -0.35 and rng.random() < 0.35:
                    continue
                c, e = STONE_DEEP, TRANSPARENT
            elif r > 0.72:
                c = STONE_MID if swirl > 0.1 else STONE_DARK
                e = TRANSPARENT
            elif r > 0.44:
                if swirl > 0.52:
                    c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.82)
                elif swirl > 0.12:
                    c, e = CYAN_DEEP, _em(CYAN_DEEP, 0.54)
                else:
                    c, e = SCULK_DARK, _em(CYAN_RIM, 0.25)
            elif r > 0.20:
                if swirl > 0.40:
                    c, e = CYAN_ICE, _em(CYAN_ICE, 0.92)
                elif swirl > -0.15:
                    c, e = CYAN_MID, _em(CYAN_MID, 0.72)
                else:
                    c, e = CYAN_OUTER_DARK, _em(CYAN_RIM, 0.30)
            else:
                c, e = CYAN_OUTER_DARK if r < 0.10 else CYAN_MID, _em(CYAN_MID, 0.65)
            pc[x, y] = c
            pe[x, y] = e
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=True)


def paint_orange_ring(tc: Image.Image, te: Image.Image, w: int, h: int) -> None:
    pc, pe = tc.load(), te.load()
    cx, cy = (w - 1) / 2.0, (h - 1) / 2.0
    for y in range(h):
        for x in range(w):
            r = math.sqrt(((x - cx) / max(1, cx)) ** 2 + ((y - cy) / max(1, cy)) ** 2)
            if 0.60 <= r <= 1.02:
                if r > 0.88:
                    c, e = ORG_BORDER, TRANSPARENT
                elif r > 0.74:
                    c, e = ORG_BRIGHT, _em(ORG_BRIGHT, 0.82)
                else:
                    c, e = ORG_CORE, _em(ORG_CORE, 0.96)
                pc[x, y] = c
                pe[x, y] = e


def paint_dig_fissure_arc(tc: Image.Image, te: Image.Image, w: int, h: int, seed: int = 10) -> None:
    """Curved interlocking vortex fissure blade with crisp #042129 daylight rim."""
    pc, pe = tc.load(), te.load()
    for x in range(w):
        u = x / max(1, w - 1)
        curve = 0.25 + 0.35 * ((u - 0.5) * 2.0) ** 2
        band = 0.25 + 0.45 * math.sin(math.pi * u)
        for y in range(h):
            v = y / max(1, h - 1)
            dist = v - curve
            if dist < -0.05 or dist > band:
                continue
            n = dist / max(0.08, band)
            if n < 0.36:
                c, e = CYAN_ICE if (x + seed) % 2 == 0 else CYAN_BRIGHT, _em(CYAN_ICE, 0.90)
            elif n < 0.78:
                c, e = CYAN_BRIGHT, _em(CYAN_BRIGHT, 0.80)
            else:
                c, e = CYAN_MID, _em(CYAN_MID, 0.62)
            pc[x, y] = c
            pe[x, y] = e
    _apply_border(tc, te, w, h, CYAN_BORDER, TRANSPARENT, include_edges=True)


# ---------------------------------------------------------------------------
# Blockbench 5.0 `free` Format Model Builder
# ---------------------------------------------------------------------------
FACES = ("north", "east", "south", "west", "up", "down")


class VFXModel:
    def __init__(self, name: str, atlas_w: int = 256, atlas_h: int = 256, padding: int = 1):
        self.name = name
        self.atlas = AtlasPacker(atlas_w, atlas_h, padding=padding)
        self.elements: List[dict] = []
        self.groups: Dict[str, dict] = {}
        self.outliner: List[dict] = []
        self.animations: List[dict] = []
        self._node_map: Dict[str, dict] = {}
        self._tex_uid = _uid(f"{name}:tex0")

    def bone(
        self,
        name: str,
        origin: Sequence[float] = (0.0, 0.0, 0.0),
        rotation: Sequence[float] = (0.0, 0.0, 0.0),
        parent: Optional[str] = None,
    ) -> str:
        assert name not in self.groups, f"Duplicate bone {name}"
        uid = _uid(f"{self.name}:bone:{name}")
        g = {
            "name": name,
            "origin": [round(float(v), 3) for v in origin],
            "rotation": [round(float(v), 3) for v in rotation],
            "color": 0,
            "uuid": uid,
            "export": True,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
        }
        self.groups[name] = g
        node = {
            "name": name,
            "origin": [round(float(v), 3) for v in origin],
            "rotation": [round(float(v), 3) for v in rotation],
            "color": 0,
            "uuid": uid,
            "export": True,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
            "children": [],
        }
        self._node_map[name] = node
        if parent is None:
            self.outliner.append(node)
        else:
            self._node_map[parent]["children"].append(node)
        return name

    def cube(
        self,
        bone: str,
        name: str,
        fr: Sequence[float],
        to: Sequence[float],
        uv_key: str,
        painter: Callable[[Image.Image, Image.Image, int, int], None],
        rotation: Sequence[float] = (0.0, 0.0, 0.0),
        origin: Optional[Sequence[float]] = None,
        light_emission: int = 0,
        faces_on: Optional[Sequence[str]] = None,
        face_uv_keys: Optional[Dict[str, Tuple[str, Callable]]] = None,
        shared_uv: bool = True,
    ) -> dict:
        x0, y0, z0 = [round(float(v), 3) for v in fr]
        x1, y1, z1 = [round(float(v), 3) for v in to]
        assert x1 >= x0 and y1 >= y0 and z1 >= z0, f"Inverted cube {name}: {fr} -> {to}"
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
        dims = {
            "north": (dx, dy),
            "south": (dx, dy),
            "east": (dz, dy),
            "west": (dz, dy),
            "up": (dx, dz),
            "down": (dx, dz),
        }
        active = set(faces_on) if faces_on is not None else set(FACES)
        faces_dict: Dict[str, dict] = {}
        for f in FACES:
            fw, fh = dims[f]
            if f not in active or fw < 0.999 or fh < 0.999:
                faces_dict[f] = {"uv": [0, 0, 0, 0], "texture": None}
                continue
            iw, ih = int(round(fw)), int(round(fh))
            if not (math.isclose(fw, iw, abs_tol=1e-3) and math.isclose(fh, ih, abs_tol=1e-3)):
                raise ValueError(f"Cube {name} face {f} has non-integer size {fw}x{fh}")
            if face_uv_keys and f in face_uv_keys:
                fk, fp = face_uv_keys[f]
                rect = self.atlas.alloc(fk, iw, ih, fp)
            else:
                k = f"{uv_key}_{iw}x{ih}" if shared_uv else f"{uv_key}_{f}_{iw}x{ih}"
                rect = self.atlas.alloc(k, iw, ih, painter)
            faces_dict[f] = {"uv": list(rect), "texture": 0}

        assert any(fd["texture"] is not None for fd in faces_dict.values()), f"No textured face on {name}"

        if origin is None:
            origin = [(x0 + x1) / 2.0, (y0 + y1) / 2.0, (z0 + z1) / 2.0]
        uid = _uid(f"{self.name}:cube:{bone}:{name}")
        el = {
            "name": name,
            "type": "cube",
            "from": [x0, y0, z0],
            "to": [x1, y1, z1],
            "origin": [round(float(v), 3) for v in origin],
            "rotation": [round(float(v), 3) for v in rotation],
            "inflate": 0,
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "autouv": 0,
            "color": 0,
            "light_emission": 0,  # Always 0 when shipping _e.png emissive maps!
            "faces": faces_dict,
            "uuid": uid,
        }
        self.elements.append(el)
        self._node_map[bone]["children"].append(uid)
        return el

    def slab(
        self,
        bone: str,
        name: str,
        center: Sequence[float],
        size: Sequence[float],
        normal_axis: str,
        uv_key: str,
        painter: Callable[[Image.Image, Image.Image, int, int], None],
        rotation: Sequence[float] = (0.0, 0.0, 0.0),
        origin: Optional[Sequence[float]] = None,
        light_emission: int = 0,
        thickness: float = 0.4,
    ) -> dict:
        """Thin double-sided VFX plane/slab (thickness=0.4u) with integer broad faces only."""
        cx, cy, cz = center
        sx, sy, sz = size
        if normal_axis == "y":
            sx, sz = int(round(sx)), int(round(sz))
            sy = thickness
            faces_on = ("up", "down")
        elif normal_axis == "z":
            sx, sy = int(round(sx)), int(round(sy))
            sz = thickness
            faces_on = ("north", "south")
        elif normal_axis == "x":
            sy, sz = int(round(sy)), int(round(sz))
            sx = thickness
            faces_on = ("east", "west")
        else:
            raise ValueError(f"Unknown normal_axis {normal_axis}")
        fr = [cx - sx / 2.0, cy - sy / 2.0, cz - sz / 2.0]
        to = [cx + sx / 2.0, cy + sy / 2.0, cz + sz / 2.0]
        return self.cube(
            bone, name, fr, to, uv_key, painter,
            rotation=rotation, origin=origin if origin is not None else center,
            light_emission=0, faces_on=faces_on,
        )

    def connect_bar(
        self,
        bone: str,
        name: str,
        p0: Sequence[float],
        p1: Sequence[float],
        height: int,
        depth: float,
        uv_key: str,
        painter: Callable[[Image.Image, Image.Image, int, int], None],
        overlap: float = 1.0,
        bank_deg: float = 0.0,
        z_override: Optional[float] = None,
        faces_on: Optional[Sequence[str]] = None,
        extra_rot: Optional[Tuple[float, float, float]] = None,
    ) -> dict:
        """Create a rotated bar spanning exact 3D points p0 -> p1 with optional overlap & Z separation."""
        x0, y0, z0 = p0
        x1, y1, z1 = p1
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
        dist = math.sqrt(dx * dx + dy * dy + dz * dz)
        seg_len = max(2, int(round(dist + overlap)))
        cx = (x0 + x1) / 2.0
        cy = (y0 + y1) / 2.0
        cz = z_override if z_override is not None else (z0 + z1) / 2.0
        rot = extra_rot if extra_rot is not None else _euler_align_x(dx, dy, dz, bank_deg=bank_deg)
        if depth < 0.99:
            return self.slab(
                bone, name, (cx, cy, cz), (seg_len, height, depth), "z",
                uv_key, painter, rotation=rot, origin=(cx, cy, cz), thickness=depth,
            )
        id_d = int(round(depth))
        return self.cube(
            bone, name,
            (cx - seg_len / 2.0, cy - height / 2.0, cz - id_d / 2.0),
            (cx + seg_len / 2.0, cy + height / 2.0, cz + id_d / 2.0),
            uv_key, painter, rotation=rot, origin=(cx, cy, cz), faces_on=faces_on,
        )

    def anim(
        self,
        name: str,
        length_ticks: int,
        tracks: Dict[str, List[Tuple[str, int, Sequence[float], str]]],
        loop: str = "once",
    ) -> None:
        length = _tick(length_ticks)
        animators: Dict[str, dict] = {}
        for bname, kfs in tracks.items():
            assert bname in self.groups, f"Animation {name} references unknown bone {bname}"
            buid = self.groups[bname]["uuid"]
            dedup: Dict[Tuple[str, int], Tuple[int, Tuple[str, int, Sequence[float], str]]] = {}
            for idx, entry in enumerate(kfs):
                ch, tk, val, interp = entry
                assert 0 <= tk <= length_ticks, f"Tick {tk} out of range [0, {length_ticks}] in {name}/{bname}"
                assert ch in ("position", "rotation", "scale")
                assert interp in ("linear", "catmullrom", "bezier", "step")
                dedup[(ch, tk)] = (idx, entry)
            kf_list = []
            for (ch, tk), (idx, (_, _, val, interp)) in dedup.items():
                kf_list.append({
                    "channel": ch,
                    "data_points": [{
                        "x": str(round(float(val[0]), 3)),
                        "y": str(round(float(val[1]), 3)),
                        "z": str(round(float(val[2]), 3)),
                    }],
                    "uuid": _uid(f"{self.name}:anim:{name}:{bname}:{ch}:{tk}:{idx}"),
                    "time": _tick(tk),
                    "color": -1,
                    "interpolation": interp,
                })
            kf_list.sort(key=lambda k: (k["time"], k["channel"]))
            animators[buid] = {"name": bname, "type": "bone", "keyframes": kf_list}

        self.animations.append({
            "uuid": _uid(f"{self.name}:anim:{name}"),
            "name": name,
            "loop": loop,
            "override": False,
            "length": length,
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

    def hide_bones(self, bone_names: Sequence[str], length_ticks: int) -> Dict[str, list]:
        out: Dict[str, list] = {}
        for b in bone_names:
            out[b] = [
                ("scale", 0, (0.0, 0.0, 0.0), "step"),
                ("scale", length_ticks, (0.0, 0.0, 0.0), "step"),
            ]
        return out

    def save(self) -> Tuple[Path, float]:
        tex_name = f"{self.name}.png"
        em_name = f"{self.name}_e.png"
        (OUT_DIR / tex_name).write_bytes(self.atlas.png_bytes(self.atlas.color))
        (OUT_DIR / em_name).write_bytes(self.atlas.png_bytes(self.atlas.emissive))

        doc = {
            "meta": {
                "format_version": "5.0",
                "model_format": "free",
                "box_uv": False,
            },
            "name": self.name,
            "model_identifier": self.name,
            "visible_box": [1, 1, 0],
            "resolution": {
                "width": self.atlas.width,
                "height": self.atlas.height,
            },
            "elements": self.elements,
            "groups": list(self.groups.values()),
            "outliner": self.outliner,
            "textures": [{
                "path": tex_name,
                "name": tex_name,
                "folder": "",
                "namespace": "sculk_terror",
                "id": "0",
                "width": self.atlas.width,
                "height": self.atlas.height,
                "uv_width": self.atlas.width,
                "uv_height": self.atlas.height,
                "particle": True,
                "use_as_default": True,
                "layers_enabled": False,
                "sync_to_project": "",
                "render_mode": "default",
                "render_sides": "double",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "internal": True,
                "saved": True,
                "uuid": self._tex_uid,
                "relative_path": tex_name,
                "source": self.atlas.data_uri(),
            }],
            "animations": self.animations,
        }
        out_path = OUT_DIR / f"{self.name}.bbmodel"
        out_path.write_text(json.dumps(doc, indent=2), encoding="utf-8")
        return out_path, self.atlas.core_ratio()


# ---------------------------------------------------------------------------
# Helper: 5-tier stepped pointed crystal spear (NO flat-topped smokestacks!)
# ---------------------------------------------------------------------------
def add_stepped_spire(
    m: VFXModel,
    bone: str,
    prefix: str,
    cx: float,
    cz: float,
    total_h: int,
    rock_h: int,
    rock_vein: Optional[str],
    seed: int,
    crystal_shaft_start_tier: int = 2,
) -> None:
    """Build a crisp 5-tier tapered rock->crystal spear: 8x8 -> 6x6 -> 4x4 -> 2x2 -> 1x1 needle tip."""
    remaining = max(14, total_h - rock_h)
    h1 = max(5, int(round(remaining * 0.30)))  # 6x6
    h2 = max(5, int(round(remaining * 0.28)))  # 4x4
    h3 = max(4, int(round(remaining * 0.22)))  # 2x2
    h4 = max(4, remaining - h1 - h2 - h3)      # 1x1 needle cap

    tiers = [
        ("base", 4.0, 0, rock_h, rock_vein, f"sp_rock_8x{rock_h}_{seed % 2}", True),
        ("mid", 3.0, rock_h, h1, rock_vein, f"sp_t1_6x{h1}_{seed % 3}", crystal_shaft_start_tier > 1),
        ("upp", 2.0, rock_h + h1, h2, None, f"sp_t2_4x{h2}_{seed % 3}", False),
        ("spr", 1.0, rock_h + h1 + h2, h3, None, f"sp_t3_2x{h3}_{seed % 2}", False),
        ("cap", 0.5, rock_h + h1 + h2 + h3, h4, None, f"sp_t4_1x{h4}_{seed % 2}", False),
    ]
    for idx, (tag, half, y0, th, vein, key, is_stone) in enumerate(tiers):
        painter_fn = (
            (lambda tc, te, w, h, s=seed + idx * 11, v=vein: paint_deepslate(tc, te, w, h, vein=v, seed=s))
            if is_stone
            else (lambda tc, te, w, h, s=seed + idx * 17: paint_crystal_facet(tc, te, w, h, seed=s))
        )
        m.cube(
            bone, f"{prefix}_{tag}",
            (cx - half, y0, cz - half),
            (cx + half, y0 + th, cz + half),
            key, painter_fn,
        )


# ---------------------------------------------------------------------------
# 1. sculk_claw_marks (claw_rake: 1.00s / 20t) — NO T-crossbars, needle tips!
# ---------------------------------------------------------------------------
def build_sculk_claw_marks() -> Tuple[Path, float]:
    m = VFXModel("sculk_claw_marks", 128, 128, padding=1)
    root = m.bone("vfx_claw_root", origin=(0, 0, 0))

    # 4 primary fanned parallel tapered double-ended claw gashes (crisp gaps in clay silhouette!)
    claws = [
        ("vfx_claw_0", (-16.5, 0.45, -1.5), (6, 36), -4.0, 101),
        ("vfx_claw_1", (-5.5, 1.00, 1.5),   (7, 48), -1.5, 102),
        ("vfx_claw_2", (5.5, 1.55, 2.0),    (7, 44),  1.5, 103),
        ("vfx_claw_3", (16.5, 2.10, -1.0),  (6, 32),  4.0, 104),
    ]
    claw_bones = []
    for bname, (x, y, z), (cw, cl), yaw, seed in claws:
        m.bone(bname, origin=(x, y, z), rotation=(0, yaw, 0), parent=root)
        claw_bones.append(bname)
        m.slab(
            bname, f"{bname}_flat", (x, y, z), (cw, 0.4, cl), "y",
            f"claw_{cw}x{cl}_{seed}",
            lambda tc, te, w, h, s=seed: paint_claw_streak(tc, te, w, h, s),
            thickness=0.4,
        )
        # Tapered vertical dorsal crest (double-ended needle, NOT blunt rectangle!)
        fin_h = 4
        fin_l = max(20, cl - 6)
        m.slab(
            bname, f"{bname}_fin", (x, y + 1.9, z), (0.4, fin_h, fin_l), "x",
            f"clawfin_{fin_l}x{fin_h}_{seed}",
            lambda tc, te, w, h, s=seed: paint_claw_streak_horiz(tc, te, w, h, s),
            thickness=0.4,
        )

    # 3 slender PARALLEL trailing echo gashes (NO perpendicular T-crossbar stub!)
    sec_specs = [
        ("vfx_claw_sec_0", (-19.5, 2.85, 5.0), (5, 26), -6.5, 111),
        ("vfx_claw_sec_1", (19.5, 3.45, 5.5),  (5, 24),  6.5, 112),
        ("vfx_claw_sec_2", (0.0, 4.05, 8.5),   (5, 30),  0.0, 113),
    ]
    sec_bones = []
    for bname, (x, y, z), (cw, cl), yaw, seed in sec_specs:
        m.bone(bname, origin=(x, y, z), rotation=(0, yaw, 0), parent=root)
        sec_bones.append(bname)
        m.slab(
            bname, f"{bname}_flat", (x, y, z), (cw, 0.4, cl), "y",
            f"clawsec_{cw}x{cl}_{seed}",
            lambda tc, te, w, h, s=seed: paint_claw_streak(tc, te, w, h, s),
            thickness=0.4,
        )

    # 4 ultra-slender forward-streaking cyan tear needles (no blocky bars!)
    shard_specs = [
        ("shard_claw_0", (-9.5, 4.75, -13.0), -3.0, 121),
        ("shard_claw_1", (9.5, 5.35, -11.0),   3.0, 122),
        ("shard_claw_2", (-7.5, 5.95, 10.5),  -5.0, 123),
        ("shard_claw_3", (10.5, 6.55, 9.0),    4.5, 124),
    ]
    shard_bones = []
    for bname, (x, y, z), yaw, seed in shard_specs:
        m.bone(bname, origin=(x, y, z), rotation=(0, yaw, 0), parent=root)
        shard_bones.append(bname)
        m.slab(
            bname, f"{bname}_body", (x, y, z), (3, 0.4, 12), "y",
            f"clawshard_{seed}",
            lambda tc, te, w, h, s=seed: paint_claw_streak(tc, te, w, h, s),
            thickness=0.4,
        )

    tracks: Dict[str, list] = {}
    for i, b in enumerate(claw_bones):
        st = i  # 0, 1, 2, 3 ticks cascade
        tracks[b] = _hold_zero_scale(st, 20) + [
            ("scale", st + 2, (1.28, 1.15, 1.22), "catmullrom"),
            ("scale", st + 5, (1.0, 1.0, 1.04), "bezier"),
            ("scale", st + 11, (0.92, 0.85, 0.96), "bezier"),
            ("scale", min(20, st + 16), (0.0, 0.2, 0.25), "linear"),
            ("scale", 20, (0.0, 0.0, 0.0), "step"),
            ("position", 0, (0, 0, -5.0), "step"),
            ("position", st, (0, 0, -5.0), "linear"),
            ("position", st + 3, (0, 0.4, 2.5), "catmullrom"),
            ("position", st + 12, (0, 0.2, 5.5), "bezier"),
            ("position", 20, (0, 0.0, 8.0), "linear"),
        ]
    for i, b in enumerate(sec_bones):
        st = 3 + i * 2
        tracks[b] = _hold_zero_scale(st, 20) + [
            ("scale", st + 2, (1.22, 1.1, 1.20), "catmullrom"),
            ("scale", st + 6, (0.94, 1.0, 1.0), "bezier"),
            ("scale", min(20, st + 12), (0.0, 0.0, 0.0), "linear"),
            ("scale", 20, (0.0, 0.0, 0.0), "step"),
            ("position", 0, (0, 0, -3.5), "step"),
            ("position", st, (0, 0, -3.5), "linear"),
            ("position", min(20, st + 10), (0, 0.4, 4.5), "bezier"),
        ]
    for i, b in enumerate(shard_bones):
        st = 2 + i * 2
        dir_x = -3.0 if i % 2 == 0 else 3.0
        tracks[b] = _hold_zero_scale(st, 20) + [
            ("scale", st + 2, (1.15, 1.0, 1.35), "catmullrom"),
            ("scale", min(20, st + 11), (0.0, 0.0, 0.0), "linear"),
            ("scale", 20, (0.0, 0.0, 0.0), "step"),
            ("position", 0, (0, 0, -2.0), "step"),
            ("position", st, (0, 0, -2.0), "linear"),
            ("position", st + 6, (dir_x, 3.0 + i * 0.4, 6.0), "catmullrom"),
            ("position", 20, (dir_x * 1.4, 1.8, 10.0), "linear"),
        ]

    m.anim("claw_rake", 20, tracks, loop="once")
    return m.save()


# ---------------------------------------------------------------------------
# 2. sculk_spin_slash (slash_360 16t, ribbon_beam 24t, dash_arc 16t)
# ---------------------------------------------------------------------------
def build_sculk_spin_slash() -> Tuple[Path, float]:
    m = VFXModel("sculk_spin_slash", 256, 256, padding=1)
    root = m.bone("vfx_spin_root", origin=(0, 12, 0))

    # --- A. Continuous 16-segment toothed crescent ring (slash_360) ---
    ring_parent = m.bone("vfx_slash_ring", origin=(0, 12, 0), rotation=(10, 0, 0), parent=root)
    arc_bones = [m.bone(f"vfx_arc_q{q}", origin=(0, 12, 0), parent=ring_parent) for q in range(4)]
    n_arc = 16
    radius = 22.0
    for i in range(n_arc):
        ang_deg = i * (360.0 / n_arc)
        ang = math.radians(ang_deg)
        # 4-tier Y stagger (0.55u spacing) prevents ANY near-parallel z-fighting while reading seamless!
        y_off = 12.0 + (i % 4) * 0.55
        cx = math.sin(ang) * radius
        cz = math.cos(ang) * radius
        qb = arc_bones[i // 4]
        # Generous width (12u * 16 = 192u > 138u circumference) closes ALL quadrant gaps!
        seg_w = 12
        # Taper height around ring for authentic crescent thick-to-thin silhouette
        u = i / n_arc
        seg_h = 10 if 0.15 <= u <= 0.65 else (8 if u < 0.85 else 6)
        m.slab(
            qb, f"arc_seg_{i}", (cx, y_off, cz), (seg_w, 0.4, seg_h), "y",
            f"slash_{seg_w}x{seg_h}_{i % 2}",
            lambda tc, te, w, h, s=200 + i: paint_slash_blade(tc, te, w, h, teeth=4, seed=s),
            rotation=(0, ang_deg, 0), origin=(cx, y_off, cz),
            thickness=0.4,
        )

    # 4 snug inner-wake crescent arcs hugging ring (r=23.0, NO stray detached toothpicks!)
    trail_parent = m.bone("vfx_slash_trail", origin=(0, 14.0, 0), rotation=(10, 0, 0), parent=root)
    trail_bones = [
        m.bone("vfx_trail_a", origin=(0, 14.0, 0), parent=trail_parent),
        m.bone("vfx_trail_b", origin=(0, 14.8, 0), parent=trail_parent),
    ]
    for i in range(4):
        ang_deg = i * 90.0 + 22.0
        ang = math.radians(ang_deg)
        r_t = 23.0
        cx, cz = math.sin(ang) * r_t, math.cos(ang) * r_t
        y_t = 14.3 + (i % 2) * 0.70
        m.slab(
            trail_bones[i % 2], f"trail_{i}", (cx, y_t, cz), (14, 0.4, 4), "y",
            f"trail_14x4_{i % 2}",
            lambda tc, te, w, h, s=230 + i: paint_dash_crescent(tc, te, w, h, seed=s),
            rotation=(0, ang_deg, 0), origin=(cx, y_t, cz),
            thickness=0.4,
        )

    # --- B. Connected tangent-aligned 12-segment sweeping ribbon + razor beam (ribbon_beam) ---
    ribbon_parent = m.bone("vfx_ribbon_arc", origin=(0, 20, 0), parent=root)
    ribbon_bones = [m.bone(f"vfx_rib_g{g}", origin=(0, 20, 0), parent=ribbon_parent) for g in range(6)]
    n_rib_pts = 13
    rib_pts: List[Tuple[float, float, float]] = []
    for i in range(n_rib_pts):
        t = i / (n_rib_pts - 1)
        ang = math.radians(-118 + t * 236)
        rx = math.sin(ang) * 26.0
        ry = 13.0 + math.sin(t * math.pi) * 21.0 + math.sin(t * 2.0 * math.pi) * 2.5
        rz = -math.cos(ang) * 11.0 + (t - 0.5) * 14.0
        rib_pts.append((rx, ry, rz))

    for i in range(n_rib_pts - 1):
        t = (i + 0.5) / (n_rib_pts - 1)
        # Taper cleanly: needle tail -> bold wide ribbon -> needle tip!
        seg_h = max(2, int(round(2.0 + 4.0 * math.sin(math.pi * t))))
        bank = -28.0 + t * 56.0
        gb = ribbon_bones[min(5, i // 2)]
        # Offset slight Z depth on alternating segments so joints overlap cleanly with zero z-fight
        p0, p1 = rib_pts[i], rib_pts[i + 1]
        m.connect_bar(
            gb, f"rib_bar_{i}", p0, p1,
            height=seg_h, depth=1.0,
            uv_key=f"rib_{seg_h}_{i % 2}",
            painter=lambda tc, te, w, h, s=260 + i: paint_ribbon_bar(tc, te, w, h, s),
            overlap=1.8, bank_deg=bank,
        )

    # Cohesive razor diagonal beam streak (dark-rimmed core + double-ended tapered cross flares!)
    laser_bone = m.bone("vfx_laser_streak", origin=(0, 18, 0), rotation=(20, -30, 32), parent=root)
    m.cube(
        laser_bone, "laser_core",
        (-1, 17, -29), (1, 19, 29),
        "laser_core_2x58",
        lambda tc, te, w, h: paint_laser_beam(tc, te, w, h, 280),
    )
    m.slab(
        laser_bone, "laser_halo_a", (0, 18, 0), (6, 0.4, 54), "y",
        "laser_halo_6x54",
        lambda tc, te, w, h: paint_claw_streak(tc, te, w, h, 281),
        rotation=(0, 0, 45), origin=(0, 18, 0), thickness=0.4,
    )
    m.slab(
        laser_bone, "laser_halo_b", (0, 18, 0), (6, 0.4, 54), "y",
        "laser_halo_6x54",
        lambda tc, te, w, h: paint_claw_streak(tc, te, w, h, 282),
        rotation=(0, 0, -45), origin=(0, 18, 0), thickness=0.4,
    )

    # --- C. Kinetic sweeping crescent dash arcs (dash_arc) ---
    dash_l = m.bone("vfx_dash_left", origin=(-15, 14, 0), rotation=(0, 10, -14), parent=root)
    dash_r = m.bone("vfx_dash_right", origin=(15, 14, 0), rotation=(0, -10, 14), parent=root)
    for side, bone, sx in (("l", dash_l, -15), ("r", dash_r, 15)):
        m.slab(
            bone, f"dash_fin_{side}_0", (sx, 14, 0), (0.4, 14, 28), "x",
            "dash_cresc_28x14",
            lambda tc, te, w, h, s=290: paint_dash_crescent(tc, te, w, h, seed=s),
            thickness=0.4,
        )
        m.slab(
            bone, f"dash_fin_{side}_1", (sx + (-2.8 if side == "l" else 2.8), 16.5, -7), (0.4, 9, 20), "x",
            "dash_cresc_20x9",
            lambda tc, te, w, h, s=291: paint_dash_crescent(tc, te, w, h, seed=s),
            thickness=0.4,
        )

    # Animation 1: slash_360 (0.80s / 16t) — legible crescent immediately at t=0.10s!
    t_slash = m.hide_bones(ribbon_bones + [laser_bone, dash_l, dash_r], 16)
    t_slash[ring_parent] = [
        ("rotation", 0, (12, -30, 0), "catmullrom"),
        ("rotation", 2, (14, 25, 3), "catmullrom"),
        ("rotation", 5, (12, 115, 4), "catmullrom"),
        ("rotation", 10, (9, 240, -3), "bezier"),
        ("rotation", 16, (10, 340, 0), "linear"),
    ]
    # Sector 0 & 1 enter at tick 0 at substantial scale so t=0.10s is a bold wide crescent;
    # hold all 4 cohesive through tick 10 (t=0.50s) so t=0.45s is an unbroken toothed blade ring!
    sector_starts = [0, 0, 1, 2]
    for i, b in enumerate(arc_bones):
        st = sector_starts[i]
        init_sc = (0.85, 1.0, 0.85) if i < 2 else (0.0, 1.0, 0.0)
        kfs = [
            ("scale", 0, init_sc, "linear" if i < 2 else "step"),
        ]
        if i >= 2 and st >= 1:
            kfs.append(("scale", st, (0.0, 1.0, 0.0), "linear"))
        kfs.extend([
            ("scale", st + 2, (1.12, 1.0, 1.12), "catmullrom"),
            ("scale", st + 5, (1.02, 1.0, 1.02), "bezier"),
            ("scale", 10, (0.98, 1.0, 0.98), "bezier"),
            ("scale", 14, (0.58 if i >= 2 else 0.35, 1.0, 0.58 if i >= 2 else 0.35), "linear"),
            ("scale", 16, (0.0, 1.0, 0.0), "step"),
        ])
        t_slash[b] = kfs
    t_slash[trail_parent] = [
        ("rotation", 0, (12, -45, 0), "catmullrom"),
        ("rotation", 16, (10, 260, 0), "linear"),
    ]
    for i, b in enumerate(trail_bones):
        st = 1 + i * 2
        t_slash[b] = _hold_zero_scale(st, 16, (0.0, 1.0, 0.0)) + [
            ("scale", st + 2, (1.16, 1.0, 1.16), "catmullrom"),
            ("scale", st + 6, (1.0, 1.0, 1.0), "bezier"),
            ("scale", min(15, st + 11), (0.0, 1.0, 0.0), "linear"),
            ("scale", 16, (0.0, 1.0, 0.0), "step"),
        ]
    m.anim("slash_360", 16, t_slash, loop="once")

    # Animation 2: ribbon_beam (1.20s / 24t) — smooth connected whip, ZERO leftovers at t=0.95s!
    t_rib = m.hide_bones(arc_bones + trail_bones + [dash_l, dash_r], 24)
    for i, b in enumerate(ribbon_bones):
        st = i  # rapid 0..5t connected whip unfold!
        fade_out = 14 + i // 2  # all vanish cleanly by tick 17-18 (0.85-0.90s)!
        t_rib[b] = _hold_zero_scale(st, 24) + [
            ("scale", st + 2, (1.08, 1.16, 1.08), "catmullrom"),
            ("scale", st + 6, (1.0, 1.0, 1.0), "bezier"),
            ("scale", fade_out, (0.85, 0.35, 0.85), "bezier"),
            ("scale", fade_out + 2, (0.0, 0.0, 0.0), "linear"),
            ("scale", 24, (0.0, 0.0, 0.0), "step"),
        ]
    t_rib[laser_bone] = _hold_zero_scale(4, 24) + [
        ("scale", 6, (1.42, 1.42, 1.25), "catmullrom"),
        ("scale", 11, (0.98, 0.98, 1.08), "bezier"),
        ("scale", 17, (0.35, 0.35, 1.15), "bezier"),
        ("scale", 19, (0.0, 0.0, 0.0), "linear"),
        ("scale", 24, (0.0, 0.0, 0.0), "step"),
    ]
    m.anim("ribbon_beam", 24, t_rib, loop="once")

    # Animation 3: dash_arc (0.80s / 16t) — dramatic forward stretch, dive pitch, flare & fade!
    t_dash = m.hide_bones(arc_bones + trail_bones + ribbon_bones + [laser_bone], 16)
    for b, sx in ((dash_l, -1.0), (dash_r, 1.0)):
        t_dash[b] = [
            ("position", 0, (sx * 5.0, -2.0, -22.0), "linear"),
            ("position", 2, (sx * 3.5, -0.5, -9.0), "catmullrom"),
            ("position", 5, (0.0, 0.5, 3.0), "catmullrom"),
            ("position", 9, (sx * 2.0, 2.2, 15.0), "catmullrom"),
            ("position", 13, (sx * 4.5, 3.8, 26.0), "bezier"),
            ("position", 16, (sx * 6.0, 4.5, 32.0), "linear"),
            ("rotation", 0, (-18.0, sx * 16.0, -sx * 6.0), "linear"),
            ("rotation", 2, (-8.0, sx * 12.0, -sx * 4.0), "catmullrom"),
            ("rotation", 5, (5.0, sx * 2.0, 0.0), "catmullrom"),
            ("rotation", 9, (13.0, -sx * 6.0, sx * 5.0), "catmullrom"),
            ("rotation", 13, (20.0, -sx * 10.0, sx * 8.0), "linear"),
            ("rotation", 16, (24.0, -sx * 12.0, sx * 10.0), "linear"),
            ("scale", 0, (1.0, 0.45, 0.45), "linear"),
            ("scale", 2, (1.0, 1.28, 1.35), "catmullrom"),
            ("scale", 5, (1.0, 1.05, 1.85), "catmullrom"),
            ("scale", 9, (1.0, 0.65, 2.0), "bezier"),
            ("scale", 13, (1.0, 0.24, 1.45), "linear"),
            ("scale", 16, (1.0, 0.0, 0.0), "step"),
        ]
    m.anim("dash_arc", 16, t_dash, loop="once")
    return m.save()


# ---------------------------------------------------------------------------
# 3. sculk_emerging_spikes (telegraph_pillar 16t, spike_erupt 28t)
# ---------------------------------------------------------------------------
def build_sculk_emerging_spikes() -> Tuple[Path, float]:
    m = VFXModel("sculk_emerging_spikes", 256, 256, padding=1)
    root = m.bone("vfx_emerge_root", origin=(0, 0, 0))

    # 6 thin vertical orange-gold warning telegraph pillars (dark-amber daylight rimmed)
    pillar_coords = [
        (0.0, 0.0, 44),
        (16.0, 0.0, 38),
        (-16.0, 0.0, 38),
        (8.0, 14.0, 36),
        (-8.0, 14.0, 36),
        (0.0, -16.0, 40),
    ]
    pillar_bones = []
    for i, (px, pz, ph) in enumerate(pillar_coords):
        bname = f"vfx_pillar_{i}"
        m.bone(bname, origin=(px, 0, pz), parent=root)
        pillar_bones.append(bname)
        m.slab(
            bname, f"pil_a_{i}", (px, ph / 2.0, pz), (5, ph, 0.4), "z",
            f"pil_org_5x{ph}",
            lambda tc, te, w, h, s=300 + i: paint_pillar_orange(tc, te, w, h, s),
            thickness=0.4,
        )
        m.slab(
            bname, f"pil_b_{i}", (px, ph / 2.0, pz), (0.4, ph, 5), "x",
            f"pil_org_5x{ph}",
            lambda tc, te, w, h, s=300 + i: paint_pillar_orange(tc, te, w, h, s),
            thickness=0.4,
        )
        m.slab(
            bname, f"pil_base_{i}", (px, 0.45, pz), (9, 0.4, 9), "y",
            "pil_ring_9x9",
            lambda tc, te, w, h: paint_orange_ring(tc, te, w, h),
            thickness=0.4,
        )

    # 8 tall jagged 5-tier stepped pointed stone->crystal spears (ZERO smokestacks!)
    spike_specs = [
        (0.0, 0.0, 44, (2, 12, 5)),
        (10.0, 6.0, 36, (12, 45, -14)),
        (-10.0, 6.0, 34, (10, -40, 14)),
        (0.0, -11.0, 39, (-16, 15, 0)),
        (19.0, -5.0, 29, (-8, 70, -18)),
        (-19.0, -5.0, 31, (-10, -68, 18)),
        (13.0, 18.0, 26, (16, 30, -16)),
        (-13.0, 18.0, 28, (18, -32, 16)),
    ]
    spike_bones = []
    for i, (sx, sz, sh, rot) in enumerate(spike_specs):
        bname = f"vfx_spike_{i}"
        m.bone(bname, origin=(sx, 0, sz), rotation=rot, parent=root)
        spike_bones.append(bname)
        rock_h = max(8, int(round(sh * 0.28)))
        add_stepped_spire(m, bname, f"spk_{i}", sx, sz, sh, rock_h, "cyan", seed=330 + i, crystal_shaft_start_tier=2)

    # 6 angular flying stone/cyan debris shards (varied shapes!)
    chip_shapes = [(2, 4, 1), (3, 2, 2), (1, 4, 2), (2, 3, 2), (3, 2, 1), (2, 5, 1)]
    shard_bones = []
    for i in range(6):
        ang = math.radians(i * 60 + 22)
        dx, dz = math.sin(ang) * 14.0, math.cos(ang) * 14.0
        cw, ch, cd = chip_shapes[i]
        bname = f"shard_spike_{i}"
        m.bone(bname, origin=(dx, 1.5, dz), parent=root)
        shard_bones.append(bname)
        m.cube(
            bname, f"spk_chip_{i}",
            (dx - cw / 2, 0.5, dz - cd / 2), (dx + cw / 2, 0.5 + ch, dz + cd / 2),
            f"chip_slate_{cw}x{ch}_{i % 2}",
            lambda tc, te, w, h, s=360 + i: paint_deepslate(tc, te, w, h, vein="cyan" if i % 2 == 0 else None, seed=s),
            rotation=(18 + i * 7, i * 48, -14 - i * 4),
        )

    # Clip 1: telegraph_pillar (0.80s / 16t)
    t_pil = m.hide_bones(spike_bones + shard_bones, 16)
    for i, b in enumerate(pillar_bones):
        st = 0 if i == 0 else 1 + (i % 3)
        t_pil[b] = _hold_zero_scale(st, 16, (0.0, 0.0, 0.0)) + [
            ("scale", st + 2, (1.30, 1.12, 1.30), "catmullrom"),
            ("scale", st + 5, (0.95, 1.0, 0.95), "catmullrom"),
            ("scale", st + 8, (1.22, 1.08, 1.22), "bezier"),
            ("scale", min(15, st + 12), (0.15, 1.18, 0.15), "linear"),
            ("scale", 16, (0.0, 0.0, 0.0), "step"),
        ]
    m.anim("telegraph_pillar", 16, t_pil, loop="once")

    # Clip 2: spike_erupt (1.40s / 28t)
    t_spk = m.hide_bones(pillar_bones, 28)
    for i, b in enumerate(spike_bones):
        st = (0 if i < 4 else 3) + (i % 4)
        t_spk[b] = [
            ("position", 0, (0, -40.0, 0), "step"),
            ("position", st, (0, -36.0, 0), "linear"),
            ("position", st + 3, (0, 3.5, 0), "catmullrom"),
            ("position", st + 6, (0, 0.0, 0), "bezier"),
            ("position", 18, (0, -0.5, 0), "catmullrom"),
            ("position", 28, (0, -40.0, 0), "linear"),
            ("scale", 0, (0.1, 0.1, 0.1), "step"),
            ("scale", st, (0.4, 0.2, 0.4), "linear"),
            ("scale", st + 3, (1.10, 1.14, 1.10), "catmullrom"),
            ("scale", st + 6, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 20, (0.95, 0.9, 0.95), "catmullrom"),
            ("scale", 28, (0.1, 0.1, 0.1), "linear"),
        ]
    for i, b in enumerate(shard_bones):
        ang = math.radians(i * 60 + 22 + (i % 2) * 14)
        dist = 10.0 + (i % 3) * 4.5
        ox, oz = math.sin(ang) * dist, math.cos(ang) * dist
        st = 2 + (i % 3)
        t_spk[b] = (
            _hold_zero_scale(st, 28)
            + [
                ("scale", st + 1, (1.0, 1.0, 1.0), "linear"),
                ("scale", 23, (0.75, 0.75, 0.75), "bezier"),
                ("scale", 28, (0.0, 0.0, 0.0), "linear"),
            ]
            + _ballistic_pos_kfs(st, st + 12, 28, ox, oz, peak_h=12.0 + (i % 3) * 3.5, y0=-2.0, bounce_h=2.0, y_end=-1.5)
            + [
                ("rotation", 0, (0, 0, 0), "step"),
                ("rotation", 28, (240 + i * 25, 160 * (1 if i % 2 == 0 else -1), 130), "linear"),
            ]
        )
    m.anim("spike_erupt", 28, t_spk, loop="once")
    return m.save()


# ---------------------------------------------------------------------------
# 4. sculk_spike_crater (laser_channel 20t, crystal_forest 36t)
# ---------------------------------------------------------------------------
def build_sculk_spike_crater() -> Tuple[Path, float]:
    m = VFXModel("sculk_spike_crater", 256, 256, padding=1)
    root = m.bone("vfx_crater_root", origin=(0, 0, 0))

    # --- A. Straight floor chain line + vertical dark-rimmed cyan lasers (laser_channel) ---
    track_bones = []
    beam_bones = []
    for i in range(5):
        z = -24.0 + i * 12.0
        ty = 0.4 + (i % 2) * 0.55
        tb = f"vfx_chain_track_{i}"
        m.bone(tb, origin=(0, ty, z), parent=root)
        track_bones.append(tb)
        m.slab(
            tb, f"trk_{i}", (0, ty, z), (8, 0.4, 12), "y",
            f"trk_8x12_{i % 2}",
            lambda tc, te, w, h, s=400 + i: paint_ribbon_bar(tc, te, w, h, s),
            thickness=0.4,
        )
        bb = f"vfx_laser_beam_{i}"
        m.bone(bb, origin=(0, 0, z), parent=root)
        beam_bones.append(bb)
        m.cube(
            bb, f"beam_core_{i}",
            (-1.5, 0, z - 1.5), (1.5, 56, z + 1.5),
            "lbeam_3x56",
            lambda tc, te, w, h: paint_laser_beam(tc, te, w, h, 410),
        )
        m.slab(
            bb, f"beam_flare_{i}", (0, 26, z), (7, 52, 0.4), "z",
            "lflare_7x52",
            lambda tc, te, w, h: paint_claw_streak(tc, te, w, h, 411),
            thickness=0.4,
        )

    # --- B. Ring of 8 dramatic 5-tier stepped crystal spears (crystal_forest) ---
    crystal_bones = []
    n_crys = 8
    for i in range(n_crys):
        ang_deg = i * (360.0 / n_crys)
        ang = math.radians(ang_deg)
        r = 17.5 + (i % 2) * 5.0
        cx, cz = math.sin(ang) * r, math.cos(ang) * r
        ch = 32 + (i % 3) * 7
        tilt = 14.0 + (i % 2) * 8.0
        bname = f"vfx_crystal_{i}"
        m.bone(bname, origin=(cx, 0, cz), rotation=(tilt * math.cos(ang), ang_deg, -tilt * math.sin(ang)), parent=root)
        crystal_bones.append(bname)
        add_stepped_spire(m, bname, f"cr_{i}", cx, cz, ch, rock_h=7, rock_vein="cyan", seed=430 + i, crystal_shaft_start_tier=1)

    shard_bones = [m.bone(f"vfx_crater_chip_{g}", origin=(0, 8, 0), parent=root) for g in range(4)]
    for i in range(6):
        ang = math.radians(i * 60 + 18)
        sx, sz = math.sin(ang) * 14.0, math.cos(ang) * 14.0
        bname = shard_bones[i % 4]
        m.cube(
            bname, f"cr_shard_{i}",
            (sx - 1, 5 + i * 2, sz - 1), (sx + 1, 10 + i * 2, sz + 1),
            "cr_chip_2x5",
            lambda tc, te, w, h: paint_crystal_facet(tc, te, w, h, 465),
            rotation=(20, i * 50, -15), origin=(sx, 7.5 + i * 2, sz),
        )

    # Clip 1: laser_channel (1.00s / 20t)
    t_las = m.hide_bones(crystal_bones + shard_bones, 20)
    for i in range(5):
        st = i * 2
        t_las[track_bones[i]] = _hold_zero_scale(st, 20) + [
            ("scale", st + 2, (1.18, 1.0, 1.05), "catmullrom"),
            ("scale", min(19, st + 9), (1.0, 1.0, 1.0), "bezier"),
            ("scale", 20, (0.0, 0.0, 0.0), "linear"),
        ]
        bst = st + 1
        t_las[beam_bones[i]] = _hold_zero_scale(bst, 20) + [
            ("scale", bst + 2, (1.45, 1.06, 1.45), "catmullrom"),
            ("scale", bst + 5, (0.95, 1.0, 0.95), "bezier"),
            ("scale", min(19, bst + 10), (0.0, 1.08, 0.0), "linear"),
            ("scale", 20, (0.0, 0.0, 0.0), "step"),
        ]
    m.anim("laser_channel", 20, t_las, loop="once")

    # Clip 2: crystal_forest (1.80s / 36t)
    t_cr = m.hide_bones(track_bones + beam_bones, 36)
    for i, b in enumerate(crystal_bones):
        st = i
        t_cr[b] = [
            ("position", 0, (0, -38.0, 0), "step"),
            ("position", st, (0, -34.0, 0), "linear"),
            ("position", st + 4, (0, 2.5, 0), "catmullrom"),
            ("position", st + 8, (0, 0.0, 0), "bezier"),
            ("position", 24, (0, -0.5, 0), "catmullrom"),
            ("position", 36, (0, -38.0, 0), "linear"),
            ("scale", 0, (0.2, 0.1, 0.2), "step"),
            ("scale", st, (0.5, 0.2, 0.5), "linear"),
            ("scale", st + 4, (1.08, 1.12, 1.08), "catmullrom"),
            ("scale", st + 8, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 26, (0.95, 0.92, 0.95), "catmullrom"),
            ("scale", 36, (0.2, 0.1, 0.2), "linear"),
        ]
    for i, b in enumerate(shard_bones):
        st = 4 + i * 2
        t_cr[b] = _hold_zero_scale(st, 36) + [
            ("scale", st + 3, (1.15, 1.15, 1.15), "catmullrom"),
            ("scale", 28, (0.8, 0.8, 0.8), "bezier"),
            ("scale", 36, (0.0, 0.0, 0.0), "linear"),
            ("position", 0, (0, 0, 0), "step"),
            ("position", st, (0, -4, 0), "linear"),
            ("position", st + 16, (0, 14.0 + i, 0), "catmullrom"),
            ("position", 36, (0, 21.0, 0), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", 36, (180, 260, 90), "linear"),
        ]
    m.anim("crystal_forest", 36, t_cr, loop="once")
    return m.save()


# ---------------------------------------------------------------------------
# 5. sculk_table_flip_rocks (table_flip 28t, serious_flip 36t)
# ---------------------------------------------------------------------------
def build_sculk_table_flip_rocks() -> Tuple[Path, float]:
    m = VFXModel("sculk_table_flip_rocks", 256, 256, padding=1)
    root = m.bone("vfx_flip_root", origin=(0, 0, 0))

    # 6 varied upturned deepslate floor slabs with orange-gold fissure seams (distinct XZ & Y!)
    slab_specs = [
        (-13.5, 2.9, -10.5, 10, 5, 11, -8),
        (0.0,   4.0, -14.5, 12, 6, 11,  4),
        (13.5,  3.2, -9.5,  10, 5, 10, 10),
        (-12.5, 2.2,  4.5,   9, 4,  9, 14),
        (12.5,  2.8,  5.5,  10, 4,  9, -12),
        (0.0,   3.5, 13.5,  11, 5,  9,  6),
    ]
    slab_bones = []
    for i, (cx, cy, cz, sx, sy, sz, yaw) in enumerate(slab_specs):
        bname = f"vfx_slab_{i}"
        m.bone(bname, origin=(cx, 0, cz), rotation=(0, yaw, 0), parent=root)
        slab_bones.append(bname)
        m.cube(
            bname, f"slab_{i}",
            (cx - sx / 2, cy - sy / 2, cz - sz / 2),
            (cx + sx / 2, cy + sy / 2, cz + sz / 2),
            f"slab_org_{sx}x{sy}_{i % 2}",
            lambda tc, te, w, h, s=500 + i: paint_deepslate(tc, te, w, h, vein="orange", seed=s),
        )

    # 6 larger 3-tier stepped cyan-veined upheaval boulders (for serious_flip)
    boulder_bones = []
    for i in range(6):
        ang = math.radians(i * 60 + 28)
        bx, bz = math.sin(ang) * 20.0, math.cos(ang) * 20.0
        bname = f"vfx_boulder_{i}"
        m.bone(bname, origin=(bx, 0, bz), rotation=(0, i * 60 + 12, 0), parent=root)
        boulder_bones.append(bname)
        m.cube(
            bname, f"bld_{i}",
            (bx - 6, 0, bz - 5), (bx + 6, 10, bz + 5),
            f"bld_cyan_{i % 2}",
            lambda tc, te, w, h, s=520 + i: paint_deepslate(tc, te, w, h, vein="cyan", seed=s),
        )
        m.cube(
            bname, f"bld_mid_{i}",
            (bx - 4, 10, bz - 3), (bx + 4, 16, bz + 3),
            f"bld_mid_c_{i % 2}",
            lambda tc, te, w, h, s=530 + i: paint_crystal_facet(tc, te, w, h, s),
        )
        m.cube(
            bname, f"bld_cap_{i}",
            (bx - 2, 16, bz - 1.5), (bx + 2, 22, bz + 1.5),
            f"bld_cap_c_{i % 2}",
            lambda tc, te, w, h, s=535 + i: paint_crystal_facet(tc, te, w, h, s),
        )

    # 8 asymmetric angular rubble chunks NESTED LOW near ground (NO floating halo!)
    chunk_specs = [
        (-9.0, 1.2, -5.0, 5, 2, 4, (14, 22, -18)),
        (11.0, 1.5, -7.0, 3, 5, 2, (-18, -34, 12)),
        (-5.5, 1.0,  7.5, 4, 3, 3, (22, 45, 16)),
        (14.0, 1.4,  2.5, 5, 2, 3, (-12, 65, -24)),
        (-15.0, 1.8, -1.0, 3, 4, 3, (26, -15, 20)),
        (3.5, 1.1, -11.0, 4, 2, 5, (-22, 32, -14)),
        (8.0, 1.6,  11.0, 2, 5, 3, (16, -55, 28)),
        (-12.0, 1.3, 10.5, 5, 3, 2, (-24, 18, -22)),
    ]
    rubble_bones = []
    for i, (rx, ry, rz, cw, ch, cd, rot) in enumerate(chunk_specs):
        bname = f"shard_rock_{i}"
        m.bone(bname, origin=(rx, ry, rz), rotation=rot, parent=root)
        rubble_bones.append(bname)
        m.cube(
            bname, f"rbl_{i}",
            (rx - cw / 2, ry, rz - cd / 2), (rx + cw / 2, ry + ch, rz + cd / 2),
            f"rbl_{cw}x{ch}_{i % 2}",
            lambda tc, te, w, h, s=540 + i: paint_deepslate(tc, te, w, h, vein="orange" if i % 3 == 0 else "cyan", seed=s),
        )

    # Launch vectors (strongly asymmetric outward radial arcs!)
    tf_arcs = [
        (-18, -14, 11.0, 13, 2.0),
        ( 22, -16, 13.5, 14, 1.6),
        (-14,  18,  8.5, 12, 1.8),
        ( 26,   8, 10.0, 13, 1.4),
        (-28,  -3, 12.0, 15, 2.2),
        (  6, -24, 15.0, 15, 1.5),
        ( 16,  22,  9.5, 13, 1.2),
        (-22,  20,  7.5, 12, 1.6),
    ]

    # Clip 1: table_flip (1.40s / 28t)
    t_tf = m.hide_bones(boulder_bones, 28)
    for i, b in enumerate(slab_bones):
        st = i % 3
        t_tf[b] = [
            ("position", 0, (0, -6.0, 0), "step"),
            ("position", st, (0, 0.0, -2.0), "linear"),
            ("position", st + 5, (0, 11.0 + (i % 3) * 2.5, -10.0 - (i % 2) * 3.0), "catmullrom"),
            ("position", st + 13, (0, 0.0, -18.0 - (i % 2) * 2.0), "bezier"),
            ("position", 24, (0, -1.5, -20.0), "catmullrom"),
            ("position", 28, (0, -7.0, -20.0), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", st + 5, (-58 - i * 5, (i - 2.5) * 8, 6 if i % 2 == 0 else -6), "catmullrom"),
            ("rotation", st + 13, (-118, (i - 2.5) * 12, 10 if i % 2 == 0 else -10), "bezier"),
            ("rotation", 28, (-128, (i - 2.5) * 14, 12 if i % 2 == 0 else -12), "linear"),
        ]
    for i, b in enumerate(rubble_bones):
        dx, dz, peak, land, bounce = tf_arcs[i]
        st = i % 4
        t_tf[b] = (
            _hold_zero_scale(st, 28)
            + [
                ("scale", st + 1, (1.0, 1.0, 1.0), "linear"),
                ("scale", 22, (0.85, 0.85, 0.85), "bezier"),
                ("scale", 28, (0.0, 0.0, 0.0), "linear"),
            ]
            + _ballistic_pos_kfs(st, st + land, 28, dx, dz, peak_h=peak, y0=-2.0, bounce_h=bounce, y_end=-1.0)
            + [
                ("rotation", 0, (0, 0, 0), "step"),
                ("rotation", 28, (260 + i * 35, 170 * (1 if i % 2 == 0 else -1), 190 - i * 20), "linear"),
            ]
        )
    m.anim("table_flip", 28, t_tf, loop="once")

    # Clip 2: serious_flip (1.80s / 36t)
    t_sf: Dict[str, list] = {}
    for i, b in enumerate(slab_bones):
        ang = math.radians(i * 60 + (i % 2) * 14)
        ox, oz = math.sin(ang) * (9.0 + (i % 3) * 2.5), math.cos(ang) * (9.0 + (i % 3) * 2.5)
        st = i % 3
        t_sf[b] = [
            ("position", 0, (0, -8.5, 0), "step"),
            ("position", st + 5, (ox * 0.45, 13.5 + (i % 2) * 4.5, oz * 0.45), "catmullrom"),
            ("position", st + 13, (ox * 0.78, 7.2, oz * 0.78), "bezier"),
            ("position", 24, (ox * 1.18, 0.5, oz * 1.18), "catmullrom"),
            ("position", 36, (ox * 1.35, -8.5, oz * 1.35), "linear"),
            ("rotation", 0, (-6 if i % 2 == 0 else 6, 0, 5 if i % 2 == 0 else -5), "step"),
            ("rotation", 14, (-52 - i * 6, i * 28, 22 if i % 2 == 0 else -22), "catmullrom"),
            ("rotation", 36, (-142, i * 52, 70 if i % 2 == 0 else -70), "linear"),
        ]
    for i, b in enumerate(boulder_bones):
        ang = math.radians(i * 60 + 28)
        ox, oz = math.sin(ang) * 11.0, math.cos(ang) * 11.0
        st = 2 + (i % 3) * 2
        t_sf[b] = [
            ("position", 0, (0, -24, 0), "step"),
            ("position", st, (0, -20, 0), "linear"),
            ("position", st + 5, (ox * 0.25, 3.5, oz * 0.25), "catmullrom"),
            ("position", st + 10, (ox * 0.35, 1.0, oz * 0.35), "bezier"),
            ("position", 26, (ox * 0.65, 0.0, oz * 0.65), "catmullrom"),
            ("position", 36, (ox * 0.85, -24.0, oz * 0.85), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", st + 8, (18 * math.cos(ang), 0, -18 * math.sin(ang)), "catmullrom"),
            ("rotation", 36, (35 * math.cos(ang), 0, -35 * math.sin(ang)), "linear"),
        ]
    for i, b in enumerate(rubble_bones):
        dx, dz, peak, land, bounce = tf_arcs[i]
        st = 1 + (i % 4)
        t_sf[b] = (
            _hold_zero_scale(st, 36)
            + [
                ("scale", st + 1, (1.18, 1.18, 1.18), "linear"),
                ("scale", 29, (0.85, 0.85, 0.85), "bezier"),
                ("scale", 36, (0.0, 0.0, 0.0), "linear"),
            ]
            + _ballistic_pos_kfs(st, st + land + 4, 36, dx * 1.25, dz * 1.25, peak_h=peak * 1.25, y0=-2.0, bounce_h=bounce * 1.2, y_end=-1.5, step_t=4)
            + [
                ("rotation", 0, (0, 0, 0), "step"),
                ("rotation", 36, (340 + i * 25, -220 * (1 if i % 2 == 0 else -1), 200), "linear"),
            ]
        )
    m.anim("serious_flip", 36, t_sf, loop="once")
    return m.save()


# ---------------------------------------------------------------------------
# 6. sculk_dig_fx (dig_cue 16t, dig_erupt 24t) — vortex ring + shard burst!
# ---------------------------------------------------------------------------
def build_sculk_dig_fx() -> Tuple[Path, float]:
    m = VFXModel("sculk_dig_fx", 128, 128, padding=1)
    root = m.bone("vfx_dig_root", origin=(0, 0, 0))

    # Broader stepped swirling vortex crater (NOT a flat doormat!)
    mound = m.bone("vfx_dig_mound", origin=(0, 1.5, 0), parent=root)
    m.cube(
        mound, "mnd_base", (-12, 0, -12), (12, 2, 12), "dig_vtx_24x24",
        lambda tc, te, w, h: paint_dig_vortex(tc, te, w, h, 600),
    )
    m.cube(
        mound, "mnd_mid", (-9, 2, -9), (9, 4, 9), "dig_vtx_18x18",
        lambda tc, te, w, h: paint_dig_vortex(tc, te, w, h, 601),
        rotation=(0, 22.5, 0),
    )
    # 4 tilted deepslate crater rim lips giving authentic hollowed pit silhouette
    for i in range(4):
        ang_deg = i * 90.0 + 45.0
        ang = math.radians(ang_deg)
        lx, lz = math.sin(ang) * 9.5, math.cos(ang) * 9.5
        m.cube(
            mound, f"mnd_lip_{i}",
            (lx - 4, 1.2, lz - 2), (lx + 4, 5.2, lz + 2),
            f"dig_lip_{i % 2}",
            lambda tc, te, w, h, s=605 + i: paint_deepslate(tc, te, w, h, vein="cyan", seed=s),
            rotation=(-26, ang_deg, 0), origin=(lx, 3.2, lz),
        )

    # Counter-spinning glowing inner vortex swirl core
    swirl = m.bone("vfx_dig_swirl", origin=(0, 3.5, 0), parent=root)
    m.slab(
        swirl, "swirl_disc", (0, 5.5, 0), (10, 0.4, 10), "y",
        "dig_swirl_10x10",
        lambda tc, te, w, h: paint_dig_vortex(tc, te, w, h, 609),
        thickness=0.4,
    )
    m.slab(
        swirl, "swirl_fin", (0, 6.8, 0), (12, 5, 0.4), "z",
        "dig_fin_12x5",
        lambda tc, te, w, h: paint_claw_streak_horiz(tc, te, w, h, 610),
        rotation=(0, 35, 0), origin=(0, 6.8, 0), thickness=0.4,
    )

    # 8 tightly interlocked curved fissure blades around crater rim (grouped in 4 bones!)
    ring_bones = [m.bone(f"vfx_dig_ring_{g}", origin=(0, 1.0, 0), parent=root) for g in range(4)]
    for i in range(8):
        ang_deg = i * 45.0
        ang = math.radians(ang_deg)
        r_f = 17.6 + (i % 2) * 0.8
        rx, rz = math.sin(ang) * r_f, math.cos(ang) * r_f
        ry = 0.65 + (i % 2) * 0.55
        m.slab(
            ring_bones[i % 4], f"dring_{i}", (rx, ry, rz), (13, 0.4, 5), "y",
            f"dig_arc_13x5_{i % 2}",
            lambda tc, te, w, h, s=615 + i: paint_dig_fissure_arc(tc, te, w, h, s),
            rotation=(0, ang_deg, 0), origin=(rx, ry, rz),
            thickness=0.4,
        )

    # 8 varied angular rock & tapered cyan crystal shards (ballistic arcs, NO neat ring hops!)
    shard_shapes = [
        (4, 2, 3, True),  (2, 6, 2, False), (3, 4, 2, True),  (2, 5, 2, False),
        (5, 2, 3, True),  (2, 7, 2, False), (3, 3, 2, True),  (2, 5, 1, False),
    ]
    shard_bones = []
    for i in range(8):
        ang = math.radians(i * 45 + 14 + (i % 2) * 11)
        dist_0 = 6.5 + (i % 3) * 2.0
        sx, sz = math.sin(ang) * dist_0, math.cos(ang) * dist_0
        sy = 2.0 + (i % 3) * 1.2
        cw, ch, cd, is_rock = shard_shapes[i]
        bname = f"shard_dig_{i}"
        m.bone(bname, origin=(sx, sy + ch / 2, sz), rotation=(15 * (i % 3 - 1), i * 42, 18 * (i % 2 * 2 - 1)), parent=root)
        shard_bones.append(bname)
        if is_rock:
            m.cube(
                bname, f"dsh_{i}",
                (sx - cw / 2, sy, sz - cd / 2), (sx + cw / 2, sy + ch, sz + cd / 2),
                f"dig_rbl_{cw}x{ch}_{i % 2}",
                lambda tc, te, w, h, s=630 + i: paint_deepslate(tc, te, w, h, vein="cyan", seed=s),
            )
        else:
            m.cube(
                bname, f"dsh_{i}",
                (sx - cw / 2, sy, sz - cd / 2), (sx + cw / 2, sy + ch, sz + cd / 2),
                f"dig_crys_{cw}x{ch}",
                lambda tc, te, w, h, s=640 + i: paint_crystal_facet(tc, te, w, h, s),
            )

    # Clip 1: dig_cue (0.80s / 16t)
    t_cue = m.hide_bones(shard_bones, 16)
    t_cue[mound] = [
        ("rotation", 0, (0, 0, 0), "catmullrom"),
        ("rotation", 16, (0, 145, 0), "linear"),
        ("scale", 0, (0.45, 0.35, 0.45), "linear"),
        ("scale", 4, (1.14, 1.32, 1.14), "catmullrom"),
        ("scale", 8, (0.94, 0.92, 0.94), "catmullrom"),
        ("scale", 12, (1.18, 1.38, 1.18), "bezier"),
        ("scale", 16, (0.95, 0.90, 0.95), "linear"),
    ]
    t_cue[swirl] = [
        ("rotation", 0, (0, 0, 0), "linear"),
        ("rotation", 16, (0, -320, 0), "linear"),
        ("scale", 0, (0.3, 0.5, 0.3), "linear"),
        ("scale", 5, (1.25, 1.35, 1.25), "catmullrom"),
        ("scale", 11, (0.95, 1.0, 0.95), "bezier"),
        ("scale", 16, (1.15, 1.25, 1.15), "linear"),
    ]
    for i, b in enumerate(ring_bones):
        st = i
        t_cue[b] = _hold_zero_scale(st, 16, (0.0, 1.0, 0.0)) + [
            ("scale", st + 3, (1.18, 1.0, 1.18), "catmullrom"),
            ("scale", st + 7, (0.98, 1.0, 0.98), "bezier"),
            ("scale", 16, (0.75, 1.0, 0.75), "linear"),
            ("rotation", 0, (0, 0, 0), "linear"),
            ("rotation", 16, (0, 65 if i % 2 == 0 else -45, 0), "linear"),
        ]
    m.anim("dig_cue", 16, t_cue, loop="once")

    # Clip 2: dig_erupt (1.20s / 24t)
    t_er: Dict[str, list] = {
        mound: [
            ("scale", 0, (1.0, 1.0, 1.0), "linear"),
            ("scale", 4, (1.18, 1.08, 1.18), "catmullrom"),
            ("scale", 14, (0.85, 1.0, 0.85), "bezier"),
            ("scale", 24, (0.0, 1.0, 0.0), "linear"),
            ("position", 0, (0, 0, 0), "linear"),
            ("position", 8, (0, 1.2, 0), "catmullrom"),
            ("position", 24, (0, -3.5, 0), "linear"),
            ("rotation", 0, (0, 0, 0), "linear"),
            ("rotation", 24, (0, 150, 0), "linear"),
        ],
        swirl: [
            ("scale", 0, (1.0, 1.0, 1.0), "linear"),
            ("scale", 4, (1.45, 1.85, 1.45), "catmullrom"),
            ("scale", 14, (0.8, 0.6, 0.8), "bezier"),
            ("scale", 24, (0.0, 0.0, 0.0), "linear"),
            ("rotation", 0, (0, 0, 0), "linear"),
            ("rotation", 24, (0, -360, 0), "linear"),
        ],
    }
    for i, b in enumerate(ring_bones):
        st = i % 2
        t_er[b] = [
            ("scale", 0, (0.55, 1.0, 0.55), "linear"),
            ("scale", st + 4, (1.32, 1.0, 1.32), "catmullrom"),
            ("scale", 18, (1.45, 1.0, 1.45), "bezier"),
            ("scale", 24, (0.0, 1.0, 0.0), "step"),
        ]
    dig_arcs = [
        (-16, -12, 13.0, 12, 1.8),
        ( 19, -14, 17.5, 13, 1.2),
        (-12,  17, 10.5, 11, 1.5),
        ( 22,   7, 14.5, 13, 1.4),
        (-24,  -2, 11.5, 12, 2.0),
        (  5, -21, 18.0, 14, 1.0),
        ( 15,  19,  9.5, 11, 1.6),
        (-18,  16, 12.5, 12, 1.3),
    ]
    for i, b in enumerate(shard_bones):
        dx, dz, peak, land, bounce = dig_arcs[i]
        st = i % 3
        t_er[b] = (
            _hold_zero_scale(st, 24)
            + [
                ("scale", st + 1, (1.12, 1.12, 1.12), "linear"),
                ("scale", 18, (0.85, 0.85, 0.85), "bezier"),
                ("scale", 24, (0.0, 0.0, 0.0), "linear"),
            ]
            + _ballistic_pos_kfs(st, st + land, 24, dx, dz, peak_h=peak, y0=-2.0, bounce_h=bounce, y_end=-1.5)
            + [
                ("rotation", 0, (0, 0, 0), "step"),
                ("rotation", 24, (270 + i * 28, 190 * (1 if i % 2 == 0 else -1), 160), "linear"),
            ]
        )
    m.anim("dig_erupt", 24, t_er, loop="once")
    return m.save()


# ---------------------------------------------------------------------------
# 7. sculk_dimensional_rift (rift_burst 30t, rift_shatter 48t)
#    Organic asymmetric shattered-glass fracture web matching board_vfx.png!
# ---------------------------------------------------------------------------
def build_sculk_dimensional_rift() -> Tuple[Path, float]:
    m = VFXModel("sculk_dimensional_rift", 256, 256, padding=1)
    cy = 27.0
    root = m.bone("vfx_rift_root", origin=(0, cy, 0))

    # --- A. Irregular cracked core polygon (Z = 4.0..8.0, 0.75u spacing) ---
    core = m.bone("vfx_rift_core", origin=(0, cy, 0), parent=root)
    core_angles = [8, 68, 134, 186, 252, 312]
    core_radii = [5.4, 4.6, 6.2, 4.8, 5.8, 4.4]
    core_pts: List[Tuple[float, float, float]] = [
        (math.cos(math.radians(a)) * r, cy + math.sin(math.radians(a)) * r, 0.0)
        for a, r in zip(core_angles, core_radii)
    ]
    for i in range(6):
        p0 = core_pts[i]
        p1 = core_pts[(i + 1) % 6]
        m.connect_bar(
            core, f"core_bar_{i}", p0, p1,
            height=3, depth=0.4, uv_key="rift_core_3",
            painter=lambda tc, te, w, h, s=700 + i: paint_crack_strip(tc, te, w, h, s, solid=True),
            overlap=1.2, z_override=4.0 + i * 0.75,
        )

    # --- B. 8 ASYMMETRIC jagged branching crack spokes (exact connected vertices!) ---
    spoke_angles = [14, 58, 102, 152, 198, 229, 276, 326]
    spoke_r1 = [15.5, 13.0, 17.5, 14.0, 18.0, 13.5, 16.5, 15.0]
    spoke_kink = [19, -22, 14, -26, 21, -18, 24, -20]
    spoke_len2 = [13.0, 11.5, 16.5, 10.5, 18.5, 14.0, 19.0, 12.5]

    spoke_bones = [m.bone(f"vfx_crack_spoke_{g}", origin=(0, cy, 0), parent=root) for g in range(4)]
    mid_pts: List[Tuple[float, float, float]] = []
    end_pts: List[Tuple[float, float, float]] = []
    for i in range(8):
        a0 = math.radians(spoke_angles[i])
        # Start near core vertex / perimeter
        r_start = 4.6 + (i % 2) * 0.9
        p_start = (math.cos(a0) * r_start, cy + math.sin(a0) * r_start, 0.0)
        a_mid = math.radians(spoke_angles[i] + (spoke_kink[i] * 0.25))
        p_mid = (math.cos(a_mid) * spoke_r1[i], cy + math.sin(a_mid) * spoke_r1[i], 0.0)
        a_out = math.radians(spoke_angles[i] + spoke_kink[i])
        p_end = (p_mid[0] + math.cos(a_out) * spoke_len2[i], p_mid[1] + math.sin(a_out) * spoke_len2[i], 0.0)
        mid_pts.append(p_mid)
        end_pts.append(p_end)

        bname = spoke_bones[i % 4]
        z_in = -5.5 + i * 0.75
        z_out = 0.8 + i * 0.75  # Wait: avoid core Z=4.0..7.75! Put outer spokes at Z = -12.0..-6.75!
        z_out = -12.0 + i * 0.75
        m.connect_bar(
            bname, f"spk_in_{i}", p_start, p_mid,
            height=3, depth=0.4, uv_key=f"crack_in_{i % 3}",
            painter=lambda tc, te, w, h, s=710 + i: paint_crack_strip(tc, te, w, h, s),
            overlap=1.2, z_override=z_in,
        )
        m.connect_bar(
            bname, f"spk_out_{i}", p_mid, p_end,
            height=3, depth=0.4, uv_key=f"crack_out_{i % 3}",
            painter=lambda tc, te, w, h, s=720 + i: paint_crack_strip(tc, te, w, h, s),
            overlap=1.2, z_override=z_out,
        )

    # --- C. 10 vertex-to-vertex asymmetric spiderweb bridge cracks (Z = 9.0..15.75) ---
    web_bones = [m.bone(f"vfx_crack_web_{g}", origin=(0, cy, 0), parent=root) for g in range(3)]
    web_pairs = [
        (mid_pts[0], mid_pts[1]),
        (mid_pts[1], mid_pts[2]),
        (mid_pts[2], mid_pts[3]),
        (mid_pts[3], mid_pts[4]),
        (mid_pts[4], mid_pts[5]),
        (mid_pts[5], mid_pts[6]),
        (mid_pts[6], mid_pts[7]),
        (mid_pts[7], mid_pts[0]),
        (mid_pts[0], end_pts[1]),
        (mid_pts[4], end_pts[5]),
    ]
    for i, (pa, pb) in enumerate(web_pairs):
        m.connect_bar(
            web_bones[i % 3], f"web_{i}", pa, pb,
            height=3, depth=0.4, uv_key=f"web_{i % 3}",
            painter=lambda tc, te, w, h, s=730 + i: paint_crack_strip(tc, te, w, h, s),
            overlap=1.0, z_override=9.0 + i * 0.75,
        )

    # --- D. Broken asymmetric outer shattered-glass frame (connects outer endpoints, NO clock-ticks!) ---
    halo_bones = [m.bone(f"vfx_halo_ring_{g}", origin=(0, cy, 0), parent=root) for g in range(4)]
    # Connect adjacent outer endpoints with slight natural breaks/offsets (8 chords + 2 outer arcs)
    halo_pairs = [
        (end_pts[0], end_pts[1], 1.0),
        (end_pts[1], end_pts[2], 1.0),
        (end_pts[2], end_pts[3], 1.0),
        (end_pts[3], end_pts[4], 1.0),
        (end_pts[4], end_pts[5], 1.0),
        (end_pts[5], end_pts[6], 1.0),
        (end_pts[6], end_pts[7], 1.0),
        (end_pts[7], end_pts[0], 1.0),
    ]
    for i, (pa, pb, _) in enumerate(halo_pairs):
        # Pull outer rim slightly outward organically for glass-crack framing
        scale_f = 1.06 if i % 2 == 0 else 0.98
        pa2 = (pa[0] * scale_f, cy + (pa[1] - cy) * scale_f, 0.0)
        pb2 = (pb[0] * scale_f, cy + (pb[1] - cy) * scale_f, 0.0)
        m.connect_bar(
            halo_bones[i % 4], f"halo_{i}", pa2, pb2,
            height=3, depth=1.0, uv_key=f"halo_{i % 2}",
            painter=lambda tc, te, w, h, s=740 + i: paint_ribbon_bar(tc, te, w, h, s),
            overlap=1.4, z_override=-14.5 - i * 1.4,
        )

    # --- E. 8 branching outer lightning crack twigs / shattered shards attached directly to end_pts ---
    rune_bones = [m.bone(f"vfx_rune_{g}", origin=(0, cy, 0), parent=root) for g in range(4)]
    twig_angles = [44, 108, 146, 198, 224, 272, 318, 12]
    twig_lens = [7, 8, 6, 9, 8, 7, 9, 6]
    for i in range(8):
        p0 = end_pts[i]
        ta = math.radians(twig_angles[i])
        tl = twig_lens[i]
        p1 = (p0[0] + math.cos(ta) * tl, p0[1] + math.sin(ta) * tl, 0.0)
        m.connect_bar(
            rune_bones[i % 4], f"rune_{i}", p0, p1,
            height=3, depth=0.4, uv_key=f"twig_{i % 2}",
            painter=lambda tc, te, w, h, s=760 + i: paint_crack_strip(tc, te, w, h, s),
            overlap=1.2, z_override=17.5 + i * 0.75,
        )

    # Clip 1: rift_burst (1.50s / 30t)
    t_b: Dict[str, list] = {
        core: _hold_zero_scale(0, 30, (0.0, 0.0, 1.0)) + [
            ("scale", 4, (1.48, 1.48, 1.0), "catmullrom"),
            ("scale", 10, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 22, (1.28, 1.28, 1.0), "catmullrom"),
            ("scale", 30, (0.0, 0.0, 1.0), "linear"),
            ("rotation", 0, (0, 0, 0), "linear"),
            ("rotation", 30, (0, 0, 95), "linear"),
        ]
    }
    for i, b in enumerate(spoke_bones):
        st = 2 + i
        t_b[b] = _hold_zero_scale(st, 30, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.26, 1.26, 1.0), "catmullrom"),
            ("scale", st + 10, (1.04, 1.04, 1.0), "bezier"),
            ("scale", 26, (1.28, 1.28, 1.0), "bezier"),
            ("scale", 30, (0.0, 0.0, 1.0), "linear"),
        ]
    for i, b in enumerate(web_bones):
        st = 5 + i * 2
        t_b[b] = _hold_zero_scale(st, 30, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.16, 1.16, 1.0), "catmullrom"),
            ("scale", 24, (1.32, 1.32, 1.0), "bezier"),
            ("scale", 30, (0.0, 0.0, 1.0), "linear"),
        ]
    for i, b in enumerate(halo_bones):
        st = 6 + (i % 2) * 2
        t_b[b] = _hold_zero_scale(st, 30, (0.0, 0.0, 1.0)) + [
            ("scale", st + 5, (1.18, 1.18, 1.0), "catmullrom"),
            ("scale", 22, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 30, (0.0, 0.0, 1.0), "linear"),
            ("rotation", 0, (0, 0, -14), "linear"),
            ("rotation", 30, (0, 0, 42 + i * 6), "linear"),
        ]
    for i, b in enumerate(rune_bones):
        st = 8 + i * 2
        t_b[b] = _hold_zero_scale(st, 30, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.22, 1.22, 1.0), "catmullrom"),
            ("scale", 30, (0.0, 0.0, 1.0), "linear"),
        ]
    m.anim("rift_burst", 30, t_b, loop="once")

    # Clip 2: rift_shatter (2.40s / 48t) — smooth progressive crack unfold -> hold -> SHATTER!
    # ZERO negative-scale catmullrom overshoot pop between t=0.25s and t=0.70s!
    t_s: Dict[str, list] = {
        core: _hold_zero_scale(0, 48, (0.0, 0.0, 1.0)) + [
            ("scale", 4, (1.30, 1.30, 1.0), "catmullrom"),
            ("scale", 9, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 26, (1.08, 1.08, 1.0), "catmullrom"),
            ("scale", 30, (1.42, 1.42, 1.0), "catmullrom"),
            ("scale", 48, (0.0, 0.0, 1.0), "linear"),
            ("rotation", 0, (0, 0, 0), "linear"),
            ("rotation", 30, (0, 0, 32), "bezier"),
            ("rotation", 48, (0, 0, 145), "linear"),
        ]
    }
    for i, b in enumerate(spoke_bones):
        ang = math.radians(i * 90.0 + 18.0)
        st = 3 + i * 2  # smooth wave 3..9t (active & legible at t=0.25s = 5t!)
        t_s[b] = _hold_zero_scale(st, 48, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.12, 1.12, 1.0), "catmullrom"),
            ("scale", st + 8, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 29, (1.04, 1.04, 1.0), "catmullrom"),
            ("scale", 48, (0.0, 0.0, 1.0), "linear"),
            ("position", 0, (0, 0, 0), "step"),
            ("position", 29, (0, 0, 0), "linear"),
            ("position", 48, (math.cos(ang) * 14, math.sin(ang) * 12 - 12, (-14 + i * 9)), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", 29, (0, 0, 0), "linear"),
            ("rotation", 48, (24 if i % 2 == 0 else -24, 18, 42 if i % 2 == 0 else -50), "linear"),
        ]
    for i, b in enumerate(web_bones):
        ang = math.radians(i * 120.0 + 35.0)
        st = 9 + i * 2  # emerges smoothly right as spokes finish branching (t=0.45..0.65s)!
        t_s[b] = _hold_zero_scale(st, 48, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.12, 1.12, 1.0), "catmullrom"),
            ("scale", st + 7, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 29, (1.0, 1.0, 1.0), "catmullrom"),
            ("scale", 48, (0.0, 0.0, 1.0), "linear"),
            ("position", 0, (0, 0, 0), "step"),
            ("position", 29, (0, 0, 0), "linear"),
            ("position", 48, (math.cos(ang) * 16, math.sin(ang) * 12 - 15, (10 if i % 2 == 0 else -10)), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", 29, (0, 0, 0), "linear"),
            ("rotation", 48, (48, -36 if i % 2 == 0 else 36, 76), "linear"),
        ]
    for i, b in enumerate(halo_bones):
        ang = math.radians(i * 90.0 + 12.0)
        st = 11 + i * 2  # smoothly follows web at t=0.55..0.85s (ZERO early hexagon pop!)
        t_s[b] = _hold_zero_scale(st, 48, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.12, 1.12, 1.0), "catmullrom"),
            ("scale", st + 7, (1.0, 1.0, 1.0), "bezier"),
            ("scale", 29, (1.0, 1.0, 1.0), "catmullrom"),
            ("scale", 48, (0.0, 0.0, 1.0), "linear"),
            ("position", 0, (0, 0, 0), "step"),
            ("position", 29, (0, 0, 0), "linear"),
            ("position", 48, (math.cos(ang) * 18, math.sin(ang) * 14 - 13, (-10 if i % 2 == 0 else 10)), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", 29, (0, 0, 0), "linear"),
            ("rotation", 48, (-38, 28, 60 if i % 2 == 0 else -60), "linear"),
        ]
    for i, b in enumerate(rune_bones):
        ang = math.radians(i * 90.0 + 48.0)
        st = 14 + i * 2
        t_s[b] = _hold_zero_scale(st, 48, (0.0, 0.0, 1.0)) + [
            ("scale", st + 4, (1.18, 1.18, 1.0), "catmullrom"),
            ("scale", 29, (1.04, 1.04, 1.0), "bezier"),
            ("scale", 48, (0.0, 0.0, 1.0), "linear"),
            ("position", 0, (0, 0, 0), "step"),
            ("position", 24, (math.cos(ang) * 1.8, math.sin(ang) * 1.8, 0), "catmullrom"),
            ("position", 29, (0, 0, 0), "bezier"),
            ("position", 48, (math.cos(ang) * 20, math.sin(ang) * 18 - 16, (12 if i % 2 == 0 else -12)), "linear"),
            ("rotation", 0, (0, 0, 0), "step"),
            ("rotation", 29, (0, 0, 0), "linear"),
            ("rotation", 48, (85, 85, -100 if i % 2 == 0 else 100), "linear"),
        ]
    m.anim("rift_shatter", 48, t_s, loop="once")
    return m.save()


def main() -> None:
    builders = [
        build_sculk_claw_marks,
        build_sculk_spin_slash,
        build_sculk_emerging_spikes,
        build_sculk_spike_crater,
        build_sculk_table_flip_rocks,
        build_sculk_dig_fx,
        build_sculk_dimensional_rift,
    ]
    for fn in builders:
        p, core_pct = fn()
        print(f"Built {p.relative_to(REPO_ROOT)} ({p.stat().st_size:,} bytes, bright-core={core_pct*100:.1f}%)")


if __name__ == "__main__":
    main()
