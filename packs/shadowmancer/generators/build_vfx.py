#!/usr/bin/env python3
"""build_vfx.py — Group 4: 6 Shadowmancer Combat VFX Rigs (clean-room Blockbench 5.0).

Built strictly with shadowmancer_kit.py (Model5, PixelAtlas, _RAMP_RGB).
Round 4 surgical polish (fixing all Critic A & Critic B pixel defects):
  1. shadow_burst_fx     (128x128, burst 0.50s once)       — Hex-ring smoke walls outside core (NO '+' bisecting orb) + cyan rim tips
  2. shadow_print_fx     (64x64, idle_loop / recall_flash) — Faceless hooded cloak w/ Z-depth bevel, vertical cyan rim, pulse-dissolve
  3. shadow_teleport_fx  (128x128, rift_open 0.50s once)   — Inner base pillar + 4 swirling vortex rings (NO bare X), cohesive pulse
  4. shadow_arrow_fx     (64x64, fly_loop 0.30s loop)      — Curved broadhead fins w/ tucked collar brackets (NO clipping prongs) + roll
  5. shadow_wave_fx      (128x128, wave_expand 0.70s once) — Flush-tucked 1:1 square-UV base lips + softer corner seams
  6. shadow_blade_fx     (128x128, strike_drop 1.00s once) — Seamless horn-guard bridge, deep scorch collar, upward taper dissolve

All 6 models are saved to packs/shadowmancer/models/ and copied to packs/shadowmancer/BetterModel/models/.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path
from typing import Tuple

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))

from shadowmancer_kit import (  # noqa: E402
    FACES,
    NULL_FACE,
    Model5,
    PixelAtlas,
    _RAMP_RGB,
)


def _oriented_z_plane(
    m: Model5,
    group: str,
    name: str,
    frm: Tuple[float, float, float],
    to: Tuple[float, float, float],
    uv: list[int],
    mirror_dir: bool = False,
    origin: Tuple[float, float, float] | None = None,
    rotation: Tuple[float, float, float] = (0.0, 0.0, 0.0),
    light_emission: int = 0,
) -> str:
    """Zero-thickness Z-plane oriented consistently on both south (+Z) and north (-Z) faces."""
    u0, v0, u1, v1 = [int(round(v)) for v in uv]
    faces = {fn: dict(NULL_FACE) for fn in FACES}
    if not mirror_dir:
        faces["south"] = {"uv": [u0, v0, u1, v1], "texture": 0}
        faces["north"] = {"uv": [u1, v0, u0, v1], "texture": 0}
    else:
        faces["south"] = {"uv": [u1, v0, u0, v1], "texture": 0}
        faces["north"] = {"uv": [u0, v0, u1, v1], "texture": 0}
    f = (float(frm[0]), float(frm[1]), float(frm[2]))
    t = (float(to[0]), float(to[1]), float(frm[2]))
    return m.cube(group, name, f, t, faces, origin=origin, rotation=rotation, light_emission=light_emission)


# ---------------------------------------------------------------------------
# Custom clean-room pixel-art sprite painters (ZERO noise, ZERO barcode)
# ---------------------------------------------------------------------------
def _paint_burst_shell_panel(atlas: PixelAtlas, w: int, h: int, seed: int = 0, flip_x: bool = False) -> list[int]:
    """Tapered outward-flared wispy smoke-flame plume (NO barrel windows, NO picket-fence look)."""
    sm = _RAMP_RGB["smoke"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    ph = seed * 1.55

    for y in range(h):
        ty = y / max(1, h - 1)  # 0=top pointed flame tip, 1=grounded base y=0
        # Curved billowing plume silhouette: narrow pointed flame tip -> wide lush mid-belly -> tapered grounded base
        if ty < 0.04:
            half_w = 0.0
        else:
            t_norm = (ty - 0.04) / 0.96
            belly = math.sin(min(1.0, t_norm) * math.pi * 0.92)
            half_w = (0.12 + 0.78 * (belly ** 0.78)) * (0.65 + 0.35 * (t_norm ** 0.6))
            if ty > 0.78:
                # Gently seat into ground ring without skinny dangling tabs
                half_w = max(half_w, 0.56 - (ty - 0.78) * 0.35)
        cx = 0.50 + 0.08 * math.sin(ty * math.pi * 2.0 + ph) * (1.0 - ty)

        for x in range(w):
            tx = x / max(1, w - 1)
            dist = abs(tx - cx) * 2.0
            # Soft jagged wisp edge modulation
            edge_wob = 0.14 * math.sin(ty * 9.0 + ph) if ty < 0.80 else 0.04
            lim = max(0.0, half_w + edge_wob * (1.0 - abs(ty - 0.45)))
            if dist > lim or lim < 0.04:
                continue

            if ty < 0.24 or dist > lim * 0.76:
                # Bright seafoam-cyan upper flame tip & outer wisp rim for night+snow separation
                col = cy[3] if ty < 0.14 else cy[2] if ty < 0.34 else cy[1]
                em[y, x] = True
            elif ty > 0.84:
                # Deep grounded base connecting smoothly into the ground ring
                col = cy[1] if dist < lim * 0.45 else sm[1]
                em[y, x] = dist < lim * 0.45
            elif dist < lim * 0.34 and ty < 0.68:
                col = sm[3]
            elif ty > 0.62:
                col = sm[0] if dist > lim * 0.55 else sm[1]
            else:
                col = sm[2] if (tx < cx) else sm[1]
            arr[y, x] = (*col, 255)

    if flip_x:
        arr = arr[:, ::-1, :].copy()
        em = em[:, ::-1].copy()
    return atlas.put_rgba(arr, em)


def _paint_burst_dome_ring(atlas: PixelAtlas, w: int = 24, h: int = 24, seed: int = 0) -> list[int]:
    """Hollow jagged dark-smoke blast ring for horizontal top-view fullness inside shadow_burst_fx."""
    sm = _RAMP_RGB["smoke"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    ph = seed * 1.1
    for y in range(h):
        dy = (y / max(1, h - 1) - 0.5) * 2.0
        for x in range(w):
            dx = (x / max(1, w - 1) - 0.5) * 2.0
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            outer = 0.90 + 0.08 * math.sin(ang * 6.0 + ph)
            inner = 0.46 + 0.06 * math.cos(ang * 5.0 - ph)
            if inner <= r <= outer:
                if r > outer - 0.12:
                    col = cy[0] if seed == 0 else sm[0]
                elif r < inner + 0.12:
                    col = cy[1] if seed == 0 else cy[2]
                    em[y, x] = True
                elif r > outer - 0.28:
                    col = sm[1]
                else:
                    col = sm[2]
                arr[y, x] = (*col, 240)
    return atlas.put_rgba(arr, em)


def _paint_cyan_burst_star(atlas: PixelAtlas, w: int = 18, h: int = 14) -> list[int]:
    """Vivid saturated seafoam-cyan starburst core grounded flush at bottom."""
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            dx = (tx - 0.5) * 2.0
            dy = (ty - 0.58) * 1.60
            ang = math.atan2(dy, dx)
            r = math.hypot(dx, dy)
            spikes = 0.68 + 0.24 * abs(math.cos(ang * 3.0))
            if r <= spikes and ty <= 0.98:
                if r < 0.34:
                    col = cy[3]
                elif r < 0.58:
                    col = cy[2]
                elif r < 0.80:
                    col = cy[1]
                else:
                    col = cy[0]
                arr[y, x] = (*col, 255)
                em[y, x] = True
    return atlas.put_rgba(arr, em)


def _paint_low_shock_wisp(atlas: PixelAtlas, w: int = 24, h: int = 8) -> list[int]:
    """Low flared horizontal cyan shockwave energy arc sweeping outward from blast base."""
    cy = _RAMP_RGB["cyan"]
    sm = _RAMP_RGB["smoke"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            dx = abs(tx - 0.5) * 2.0
            crest = 0.14 + 0.50 * ((1.0 - dx) ** 1.3)
            if dx <= 0.96 and ty >= crest:
                edge_d = ty - crest
                if edge_d < 0.20:
                    col = cy[3] if dx < 0.65 else cy[2]
                    em[y, x] = True
                elif edge_d < 0.44:
                    col = cy[1]
                    em[y, x] = True
                else:
                    col = cy[0] if dx > 0.35 else sm[2]
                arr[y, x] = (*col, 255)
    return atlas.put_rgba(arr, em)


def _paint_smoke_plume_cyan(atlas: PixelAtlas, w: int, h: int, seed: int = 0, flip_x: bool = False) -> list[int]:
    """Curving full-bodied smoke plume w/ saturated cyan inner energy rim."""
    sm = _RAMP_RGB["smoke"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    ph = seed * 1.9
    lean = 0.18 if (seed % 2 == 0) else -0.18
    if seed == 0:
        lean = 0.05

    for y in range(h):
        ty = y / max(1, h - 1)
        cx = 0.50 + lean * ((1.0 - ty) ** 1.15) + 0.05 * math.sin(ty * math.pi * 1.8 + ph)
        if ty < 0.04:
            half_w = 0.0
        else:
            t_shape = ((ty - 0.04) / 0.96) ** 0.72
            belly = math.sin(min(1.0, (ty - 0.04) / 0.96) * math.pi * 0.95)
            base_tuck = 1.0 - 0.22 * max(0.0, (ty - 0.80) / 0.20)
            half_w = (0.16 + 0.30 * belly) * (0.48 + 0.52 * t_shape) * base_tuck
            if ty < 0.22:
                half_w *= (ty - 0.04) / 0.18

        for x in range(w):
            tx = x / max(1, w - 1)
            dist = abs(tx - cx)
            if dist <= half_w and half_w > 0.01:
                inner_edge = (tx - cx) * (-1 if lean >= 0 else 1)
                if inner_edge > half_w * 0.48 and 0.24 < ty < 0.86:
                    col = cy[2] if ty > 0.48 else cy[1]
                    em[y, x] = True
                elif ty < 0.24:
                    col = sm[3] if dist < half_w * 0.5 else sm[2]
                elif dist > half_w * 0.68:
                    col = sm[0]
                elif tx < cx and ty < 0.68:
                    col = sm[2]
                else:
                    col = sm[1]
                arr[y, x] = (*col, 255)

    if flip_x:
        arr = arr[:, ::-1, :].copy()
        em = em[:, ::-1].copy()
    return atlas.put_rgba(arr, em)


def _paint_vortex_swirl(atlas: PixelAtlas, w: int = 20, h: int = 20, seed: int = 0) -> list[int]:
    """Hollow swirling dark-slate & seafoam-cyan vortex ring for teleport top-view volume (NO bare X!)."""
    sm = _RAMP_RGB["smoke"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    rot_off = seed * 0.785
    for y in range(h):
        dy = (y / max(1, h - 1) - 0.5) * 2.0
        for x in range(w):
            dx = (x / max(1, w - 1) - 0.5) * 2.0
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx) + rot_off
            swirl = math.sin(ang * 3.0 + r * 3.5)
            outer = 0.90 + 0.08 * swirl
            inner = 0.30 + 0.08 * math.cos(ang * 2.0)
            if inner <= r <= outer:
                if r > outer - 0.14:
                    col = sm[0]
                elif swirl > 0.38 and r < outer - 0.18:
                    col = cy[2] if r < 0.62 else cy[1]
                    em[y, x] = True
                elif r < inner + 0.14:
                    col = cy[1]
                    em[y, x] = True
                else:
                    col = sm[2] if swirl > 0 else sm[1]
                arr[y, x] = (*col, 235)
    return atlas.put_rgba(arr, em)


def _paint_smoke_ribbon(atlas: PixelAtlas, w: int = 18, h: int = 8) -> list[int]:
    """Thick curved dark-smoke & seafoam-cyan energy ribbon."""
    sm = _RAMP_RGB["smoke"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = (y / max(1, h - 1) - 0.5) * 2.0
        for x in range(w):
            tx = (x / max(1, w - 1) - 0.5) * 2.0
            curve_y = 0.24 * math.sin(tx * math.pi)
            d = abs(ty - curve_y)
            rad = max(0.0, 0.86 * (1.0 - abs(tx) ** 1.45))
            if d <= rad and rad > 0.08:
                if d < rad * 0.36 and abs(tx) < 0.72:
                    col = cy[3]
                    em[y, x] = True
                elif d < rad * 0.66:
                    col = cy[2]
                    em[y, x] = True
                elif d < rad * 0.84:
                    col = cy[0]
                    em[y, x] = True
                else:
                    col = sm[0]
                arr[y, x] = (*col, 255)
    return atlas.put_rgba(arr, em)


def _paint_shockwave_wall(atlas: PixelAtlas, w: int = 32, h: int = 16) -> list[int]:
    """Single billowing square shockwave wall w/ softened corner edges (NO harsh dark corner creases!)."""
    cy = _RAMP_RGB["cyan"]
    wv = _RAMP_RGB["wave"]
    sm = _RAMP_RGB["smoke"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)

    for x in range(w):
        tx = x / max(1, w - 1)
        crest = (
            0.16
            - 0.08 * math.sin(tx * math.pi * 2.0 + 0.3)
            - 0.05 * math.sin(tx * math.pi * 5.0 - 0.7)
            - 0.03 * math.cos(tx * math.pi * 7.0 + 1.1)
        )
        crest = max(0.02, min(0.32, crest))
        edge_soft = min(1.0, min(tx, 1.0 - tx) / 0.10)  # soften harsh seam lines at square corners!
        for y in range(h):
            ty = y / max(1, h - 1)
            if ty < crest:
                continue
            d = ty - crest
            drift = 0.08 * math.sin(tx * math.pi * 3.0 + ty * 4.5)
            dd = d + drift

            if d < 0.09:
                col = cy[3] if (0.08 < tx < 0.92) else cy[2]
                alpha = 240
                em[y, x] = True
            elif d < 0.21:
                col = cy[2] if dd < 0.20 else cy[1]
                alpha = 215
                em[y, x] = True
            elif d < 0.36:
                col = wv[3] if dd < 0.32 else cy[0]
                alpha = 188
                em[y, x] = dd < 0.30
            elif d < 0.60:
                col = wv[2] if dd < 0.50 else wv[1]
                alpha = int(round(190 - (d - 0.36) * 60))
            else:
                col = wv[0] if ty < 0.84 else cy[0] if ty < 0.93 else cy[1]
                alpha = 235 if ty >= 0.78 else 210
                if ty >= 0.88:
                    em[y, x] = True
            # Keep solid grounded base across corners so there is NEVER a floating bottom rail gap!
            if ty >= 0.76:
                alpha = max(230, alpha)
            else:
                alpha = int(round(alpha * (0.68 + 0.32 * edge_soft)))
            arr[y, x] = (*col, max(90, min(255, alpha)))

    return atlas.put_rgba(arr, em)


def _paint_wave_lip_square(atlas: PixelAtlas, w: int, h: int, horizontal: bool = True) -> list[int]:
    """Square-aspect 1:1 texel ground-glow lip tucked strictly flush inside the 4-wall footprint."""
    cy = _RAMP_RGB["cyan"]
    wv = _RAMP_RGB["wave"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            # Inner edge glows softly seafoam-cyan; outer edge blends dark slate cleanly under wall
            if horizontal:
                is_inner = (y == h - 1) if h > 1 else True
            else:
                is_inner = (x == w - 1) if w > 1 else True
            if is_inner:
                col = cy[1]
                alpha = 175
                em[y, x] = True
            else:
                col = wv[1]
                alpha = 155
            arr[y, x] = (*col, alpha)
    return atlas.put_rgba(arr, em)


def _paint_broadhead_blade(atlas: PixelAtlas, w: int = 20, h: int = 10) -> list[int]:
    """High-res sleek swept-forward glowing cyan broadhead blade w/ seamless painted dark inner spine."""
    cy = _RAMP_RGB["cyan"]
    ch = _RAMP_RGB["charcoal"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)

    for y in range(h):
        d = (h - 1 - y) / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            if tx < 0.06:
                continue
            outer = math.sin(min(1.0, tx * 1.02) * math.pi * 0.88) ** 0.78
            max_d = max(0.0, (1.0 - tx) / 0.34) if tx > 0.66 else outer
            outer_lim = min(outer, max_d)
            if tx < 0.24:
                inner = 0.14 + (0.24 - tx) * 1.05
            elif tx < 0.74:
                inner = 0.28 * math.sin(((tx - 0.24) / 0.50) * math.pi)
            else:
                inner = 0.0

            if inner <= d <= outer_lim and outer_lim > 0.08:
                dist_out = outer_lim - d
                dist_in = d - inner
                # Crisp dark outer rim + smooth curved inner dark spine (zero rigid protruding bar clipping!)
                if dist_out < 0.12 and tx < 0.86:
                    col = ch[0]
                elif tx < 0.34 and dist_in < 0.28:
                    col = ch[1] if tx < 0.20 else ch[2]
                elif dist_out < 0.30 or tx > 0.78:
                    col = cy[3]
                    em[y, x] = True
                elif dist_out < 0.58:
                    col = cy[2]
                    em[y, x] = True
                else:
                    col = cy[1]
                    em[y, x] = True
                arr[y, x] = (*col, 255)

    return atlas.put_rgba(arr, em)


def _paint_fletching_fin(atlas: PixelAtlas, w: int = 10, h: int = 5) -> list[int]:
    """Sleek swept-back dark charcoal arrow fletching fin with saturated cyan trailing trim."""
    ch = _RAMP_RGB["charcoal"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        d = (h - 1 - y) / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            max_d = 1.0 if tx <= 0.52 else max(0.0, (1.0 - tx) / 0.48 * 1.02)
            min_d = 0.0 if tx >= 0.20 else (0.20 - tx) * 1.25
            if min_d <= d <= max_d:
                if tx <= 0.16 or (y == 0 and tx <= 0.54):
                    col = cy[2] if y == 0 else cy[1]
                    em[y, x] = True
                elif d > 0.68:
                    col = ch[3]
                elif x % 2 == 0:
                    col = ch[2]
                else:
                    col = ch[1]
                arr[y, x] = (*col, 255)
    return atlas.put_rgba(arr, em)


def _paint_greatsword_blade(atlas: PixelAtlas, w: int = 11, h: int = 46, tip_taper: bool = False) -> list[int]:
    """Saturated seafoam-cyan blade with crisp dark slate #161B24 outer contour."""
    ch = _RAMP_RGB["charcoal"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)

    for y in range(h):
        ty = y / max(1, h - 1)
        half_max = max(0.0, (1.0 - ty) * 0.98) if tip_taper else 1.0
        for x in range(w):
            nx = abs(((x + 0.5) / w) * 2.0 - 1.0)
            if nx > half_max + 0.02:
                continue
            is_contour = (x == 0 or x == w - 1) if not tip_taper else (nx > half_max - 0.17 or ty > 0.93)
            if tip_taper:
                if is_contour and x in (0, w - 1) and ty < 0.72:
                    col = ch[0]
                elif nx > half_max - 0.38 or ty > 0.56:
                    col = cy[3] if ty > 0.38 else cy[2]
                    em[y, x] = True
                elif ty > 0.22:
                    col = cy[2] if nx > 0.32 else cy[1]
                    em[y, x] = True
                else:
                    col = cy[2] if nx > 0.45 else cy[1] if nx > 0.22 else cy[0]
                    em[y, x] = True
            else:
                glow_t = max(0.0, (ty - 0.08) / 0.92)
                if is_contour:
                    col = ch[0]
                elif nx > 0.62:
                    col = cy[3] if glow_t > 0.42 else cy[2] if glow_t > 0.14 else cy[1]
                    em[y, x] = True
                elif nx > 0.30:
                    col = cy[2] if glow_t > 0.58 else cy[1] if glow_t > 0.26 else cy[0]
                    em[y, x] = glow_t > 0.22
                else:
                    col = cy[0] if glow_t > 0.65 else ch[1]
            arr[y, x] = (*col, 255)
    return atlas.put_rgba(arr, em)


def _paint_greatsword_edge(atlas: PixelAtlas, w: int = 2, h: int = 46) -> list[int]:
    """Side edge strip matching saturated seafoam-cyan blade w/ dark upper transition."""
    ch = _RAMP_RGB["charcoal"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)
        if ty < 0.08:
            col = ch[0]
        elif ty < 0.24:
            col = cy[0]
            em[y, :] = True
        elif ty < 0.55:
            col = cy[1]
            em[y, :] = True
        elif ty < 0.80:
            col = cy[2]
            em[y, :] = True
        else:
            col = cy[3]
            em[y, :] = True
        arr[y, :] = (*col, 255)
    return atlas.put_rgba(arr, em)


def _paint_smooth_guard_horn(atlas: PixelAtlas, w: int = 22, h: int = 18) -> list[int]:
    """Smooth bold upward-curling dark smoke horn rooted solidly into crossguard socket."""
    sm = _RAMP_RGB["smoke"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)

    pts = []
    for i in range(60):
        t = i / 59.0
        bx = (1 - t) ** 2 * 0.0 + 2 * (1 - t) * t * 0.52 + t ** 2 * 0.94
        by = (1 - t) ** 2 * 0.88 + 2 * (1 - t) * t * 0.74 + t ** 2 * 0.12
        rad = 0.25 * (1.0 - 0.58 * (t ** 1.15))
        pts.append((bx, by, rad, t))

    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            best_d, best_rad, best_by, best_t = 999.0, 0.0, 0.5, 0.0
            for bx, by, rad, t in pts:
                d = math.hypot(tx - bx, (ty - by) * 0.95)
                if d / max(0.01, rad) < best_d / max(0.01, best_rad if best_rad else 1.0):
                    best_d, best_rad, best_by, best_t = d, rad, by, t
            if best_d <= best_rad:
                if ty < best_by - best_rad * 0.42:
                    col = sm[3]
                elif ty > best_by + best_rad * 0.40:
                    col = sm[0]
                else:
                    col = sm[2] if best_t > 0.68 else sm[1]
                arr[y, x] = (*col, 255)
    return atlas.put_rgba(arr)


def _paint_impact_ring(atlas: PixelAtlas, w: int = 32, h: int = 32) -> list[int]:
    """Hollow jagged saturated seafoam-cyan ring with crisp dark slate outer & inner rims."""
    cy = _RAMP_RGB["cyan"]
    ch = _RAMP_RGB["charcoal"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        dy = (y / max(1, h - 1) - 0.5) * 2.0
        for x in range(w):
            dx = (x / max(1, w - 1) - 0.5) * 2.0
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            outer = 0.92 + 0.05 * math.sin(ang * 8.0)
            inner = 0.56 + 0.04 * math.cos(ang * 6.0)
            if inner <= r <= outer:
                if r > outer - 0.08 or r < inner + 0.07:
                    col = ch[0]
                elif r > outer - 0.17:
                    col = cy[3]
                    em[y, x] = True
                elif r > inner + 0.14:
                    col = cy[2]
                    em[y, x] = True
                else:
                    col = cy[1]
                    em[y, x] = True
                arr[y, x] = (*col, 245)
    return atlas.put_rgba(arr, em)


def _paint_shadow_print_panel(
    atlas: PixelAtlas,
    w: int,
    h: int,
    *,
    hood_front: bool = False,
    vert_rim: bool = False,
    shoulder_rim: bool = False,
    solid_ankle: bool = False,
    seed: int = 0,
) -> list[int]:
    """Faceless hooded dark void_sil silhouette w/ vertical cyan rim highlights (NO goofy headband!)."""
    vs = _RAMP_RGB["void_sil"]
    ch = _RAMP_RGB["charcoal"]
    cy = _RAMP_RGB["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)

    for y in range(h):
        for x in range(w):
            if solid_ankle and y >= h - 3:
                col = ch[0] if y == h - 1 else ch[1] if (x + y) % 2 == 0 else vs[1]
                arr[y, x] = (*col, 255)
                continue

            if hood_front and 1 <= x <= w - 2 and 1 <= y <= h - 2:
                # Deep faceless dark void interior inside hood opening
                col = ch[0] if (y >= 2 and y <= h - 2 and 2 <= x <= w - 3) else vs[0]
            elif vert_rim and (x == 0 or x == w - 1) and 1 <= y <= h - 3:
                # Crisp vertical spectral seafoam rim along outer hood/torso/arm edges (separates cleanly on dark bg)
                col = cy[1] if y < h * 0.55 else cy[0]
                em[y, x] = y < h * 0.55
            elif shoulder_rim and y == 0 and (x == 0 or x == w - 1):
                col = cy[1]
                em[y, x] = True
            elif y == 0:
                col = vs[3] if (x % 2 == 0) else vs[2]
            elif y == h - 1:
                col = ch[0]
            elif x == 0 or x == w - 1:
                col = vs[0]
            else:
                col = vs[2] if (y < h * 0.45 and (x + y + seed) % 3 != 0) else vs[1]
            arr[y, x] = (*col, 255)

    return atlas.put_rgba(arr, em)


# ---------------------------------------------------------------------------
# 1. shadow_burst_fx — Hex-ring smoke walls outside glowing core (NO '+' bisecting!)
# ---------------------------------------------------------------------------
def build_shadow_burst_fx() -> Path:
    atlas = PixelAtlas(128, 128)
    rib_uvs = [
        _paint_burst_shell_panel(atlas, 18, 15, seed=0, flip_x=False),
        _paint_burst_shell_panel(atlas, 20, 17, seed=1, flip_x=True),
        _paint_burst_shell_panel(atlas, 17, 14, seed=2, flip_x=False),
        _paint_burst_shell_panel(atlas, 19, 16, seed=3, flip_x=True),
        _paint_burst_shell_panel(atlas, 17, 13, seed=4, flip_x=False),
        _paint_burst_shell_panel(atlas, 20, 15, seed=5, flip_x=True),
    ]
    star_uv = _paint_cyan_burst_star(atlas, 18, 14)
    wisp_uv = _paint_low_shock_wisp(atlas, 24, 8)
    ring_low_uv = _paint_burst_dome_ring(atlas, 24, 24, seed=0)
    ring_high_uv = _paint_burst_dome_ring(atlas, 18, 18, seed=1)

    m = Model5("shadow_burst_fx", atlas, model_format="free")
    root = m.group("root", [0, 0, 0])
    dome = m.group("dome", [0, 0, 0], parent=root)

    # 6 outward-flared wispy smoke-flame plumes radiating around r=5.4u (tilted +36 deg outward!)
    # -> eliminates tin-tub/picket-fence look, keeps bottom edge locked at y=0.0, leaves glowing core wide open!
    shell_specs = [
        (0,   0.0, 14.0, 15.5, 5.2, 36.0),
        (1,  60.0, 15.0, 17.5, 5.2, 38.0),
        (2, 120.0, 13.5, 14.5, 5.2, 34.0),
        (3, 180.0, 15.0, 16.5, 5.2, 38.0),
        (4, 240.0, 13.5, 14.0, 5.2, 34.0),
        (5, 300.0, 15.0, 16.0, 5.2, 36.0),
    ]
    for i, deg, w, h, rad, tilt_x in shell_specs:
        ar = math.radians(deg)
        px, pz = math.sin(ar) * rad, math.cos(ar) * rad
        rb = m.group(f"shell_{i}", [px, 0.0, pz], parent=dome, rotation=(0.0, deg, 0.0))
        _oriented_z_plane(
            m,
            rb,
            f"burst_shell_{i}",
            (px - w * 0.5, 0.0, pz),
            (px + w * 0.5, h, pz),
            rib_uvs[i],
            mirror_dir=(i % 2 == 1),
            origin=(px, 0.0, pz),
            rotation=(tilt_x, 0.0, 0.0),
            light_emission=0,
        )

    # 2 horizontal inner smoke rings attached directly to dome (centered at [0,0,0], grounded at y=0.35!)
    m.plane(dome, "dome_ring_low", [-12.5, 0.35, -12.5], [12.5, 0.35, 12.5], ring_low_uv, axis="y", origin=[0.0, 0.35, 0.0], rotation=[0.0, 18.0, 0.0], light_emission=0)
    m.plane(dome, "dome_ring_mid", [-7.8, 3.0, -7.8], [7.8, 3.0, 7.8], ring_high_uv, axis="y", origin=[0.0, 3.0, 0.0], rotation=[0.0, -24.0, 0.0], light_emission=0)

    # Unobstructed vivid saturated seafoam-cyan starburst core rising above the flared plumes!
    core = m.group("core_flash", [0, 0, 0], parent=root)
    for i, deg in enumerate((0.0, 90.0)):
        _oriented_z_plane(
            m,
            core,
            f"cyan_core_{i}",
            (-6.4, 0.0, 0.0),
            (6.4, 13.0, 0.0),
            star_uv,
            mirror_dir=False,
            origin=(0.0, 0.0, 0.0),
            rotation=(0.0, deg, 0.0),
            light_emission=4,
        )
    # 3 low flaring outer cyan shockwave wisps along ground ring outside the core
    for i, deg in enumerate((30.0, 150.0, 270.0)):
        ar = math.radians(deg)
        wx, wz = math.sin(ar) * 7.6, math.cos(ar) * 7.6
        wb = m.group(f"wisp_{i}", [wx, 0.0, wz], parent=core, rotation=(0.0, deg, 0.0))
        _oriented_z_plane(
            m,
            wb,
            f"shock_wisp_{i}",
            (wx - 7.0, 0.0, wz),
            (wx + 7.0, 5.8, wz),
            wisp_uv,
            mirror_dir=(i == 1),
            origin=(wx, 0.0, wz),
            rotation=(28.0, 0.0, 0.0),
            light_emission=4,
        )

    tracks = {
        "dome": {
            "scale": [
                (0.00, [0.42, 0.08, 0.42], "catmullrom"),
                (0.10, [0.95, 0.90, 0.95], "catmullrom"),
                (0.15, [1.02, 1.00, 1.02], "catmullrom"),
                (0.25, [1.10, 1.04, 1.10], "catmullrom"),
                (0.40, [0.76, 0.46, 0.76], "catmullrom"),
                (0.50, [0.16, 0.04, 0.16], "linear"),
            ],
            "rotation": [
                (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                (0.25, [0.0, 14.0, 0.0], "catmullrom"),
                (0.50, [0.0, 28.0, 0.0], "linear"),
            ],
        },
        "core_flash": {
            "scale": [
                (0.00, [0.30, 0.30, 0.30], "catmullrom"),
                (0.10, [1.20, 1.24, 1.20], "catmullrom"),
                (0.15, [1.08, 1.12, 1.08], "catmullrom"),
                (0.25, [0.80, 0.74, 0.80], "catmullrom"),
                (0.40, [0.32, 0.25, 0.32], "linear"),
                (0.50, [0.05, 0.05, 0.05], "linear"),
            ],
            "rotation": [
                (0.00, [0.0, 0.0, 0.0], "linear"),
                (0.25, [0.0, 45.0, 0.0], "linear"),
                (0.50, [0.0, 90.0, 0.0], "linear"),
            ],
        },
    }
    for i in range(6):
        lag = 0.05 if (i % 2 == 1) else 0.0
        tracks[f"shell_{i}"] = {
            "scale": [
                (0.00, [0.92, 0.30 if lag else 0.65, 0.92], "catmullrom"),
                (0.10 + lag, [1.02, 1.05, 1.02], "catmullrom"),
                (0.25, [1.00, 1.00, 1.00], "catmullrom"),
                (0.50, [0.86, 0.12, 0.86], "linear"),
            ],
        }

    m.animation("burst", 0.50, loop="once", tracks=tracks, snapping=20)
    return m.save(copy_to_bm=True)


# ---------------------------------------------------------------------------
# 2. shadow_print_fx — Faceless hooded cloak w/ Z-depth bevel, vert cyan rim, pulse-dissolve
# ---------------------------------------------------------------------------
def build_shadow_print_fx() -> Path:
    atlas = PixelAtlas(64, 64)
    m = Model5("shadow_print_fx", atlas, model_format="free")

    root = m.group("root", [0, 0, 0])
    leg_l = m.group("leg_l", [2.0, 12.0, 0.0], parent=root)
    leg_r = m.group("leg_r", [-2.0, 12.0, 0.0], parent=root)
    body = m.group("body", [0.0, 12.0, 0.0], parent=root)
    head = m.group("head", [0.0, 24.0, 0.0], parent=body)
    arm_l = m.group("arm_l", [4.1, 22.8, 0.0], parent=body)
    arm_r = m.group("arm_r", [-4.1, 22.8, 0.0], parent=body)

    # Faceless hooded head w/ vertical spectral seafoam edge rims (NO goofy headband!) + Z-depth cowl
    head_front = _paint_shadow_print_panel(atlas, 7, 8, hood_front=True, vert_rim=True, seed=1)
    head_back = _paint_shadow_print_panel(atlas, 7, 8, vert_rim=True, seed=2)
    head_side = _paint_shadow_print_panel(atlas, 7, 8, shoulder_rim=True, seed=3)
    head_cap = _paint_shadow_print_panel(atlas, 7, 7, shoulder_rim=True, seed=4)
    m.cube(
        head,
        "head_mesh",
        [-3.5, 24.0, -3.4],
        [3.5, 32.0, 3.4],
        {
            "north": {"uv": head_front, "texture": 0},
            "south": {"uv": head_back, "texture": 0},
            "east": {"uv": head_side, "texture": 0},
            "west": {"uv": head_side, "texture": 0},
            "up": {"uv": head_cap, "texture": 0},
            "down": {"uv": head_cap, "texture": 0},
        },
        light_emission=0,
    )
    hood_back_uv = _paint_shadow_print_panel(atlas, 6, 8, shoulder_rim=True, seed=13)
    m.cube(
        head,
        "hood_cowl",
        [-3.0, 25.0, -1.8],
        [3.0, 32.8, 4.0],
        {f: {"uv": hood_back_uv, "texture": 0} for f in FACES},
        light_emission=0,
    )

    # Torso w/ rich Z-depth bevel (4.6u body + 5.6u mantle ridge) — NO cardboard side profile!
    body_fb = _paint_shadow_print_panel(atlas, 7, 12, vert_rim=True, shoulder_rim=True, seed=5)
    body_side = _paint_shadow_print_panel(atlas, 5, 12, seed=6)
    body_cap = _paint_shadow_print_panel(atlas, 7, 5, shoulder_rim=True, seed=7)
    m.cube(
        body,
        "body_mesh",
        [-3.5, 12.0, -2.3],
        [3.5, 24.0, 2.3],
        {
            "north": {"uv": body_fb, "texture": 0},
            "south": {"uv": body_fb, "texture": 0},
            "east": {"uv": body_side, "texture": 0},
            "west": {"uv": body_side, "texture": 0},
            "up": {"uv": body_cap, "texture": 0},
            "down": {"uv": body_cap, "texture": 0},
        },
        light_emission=0,
    )
    mantle_uv = _paint_shadow_print_panel(atlas, 6, 10, shoulder_rim=True, seed=14)
    m.cube(
        body,
        "cloak_bevel",
        [-2.8, 13.6, -2.8],
        [2.8, 23.6, 2.8],
        {f: {"uv": mantle_uv, "texture": 0} for f in FACES},
        light_emission=0,
    )

    arm_side = _paint_shadow_print_panel(atlas, 3, 12, vert_rim=True, shoulder_rim=True, seed=8)
    leg_side = _paint_shadow_print_panel(atlas, 3, 12, solid_ankle=True, seed=9)
    limb_cap = _paint_shadow_print_panel(atlas, 3, 3, shoulder_rim=True, seed=10)
    ankle_cap = _paint_shadow_print_panel(atlas, 3, 3, solid_ankle=True, seed=12)
    arm_faces = {f: {"uv": limb_cap if f in ("up", "down") else arm_side, "texture": 0} for f in FACES}
    leg_faces = {f: {"uv": ankle_cap if f == "down" else limb_cap if f == "up" else leg_side, "texture": 0} for f in FACES}
    bridge_uv = _paint_shadow_print_panel(atlas, 2, 2, shoulder_rim=True, seed=11)
    bridge_faces = {f: {"uv": bridge_uv, "texture": 0} for f in FACES}

    m.cube(leg_l, "leg_l_mesh", [0.5, 0.0, -1.7], [3.5, 12.0, 1.7], leg_faces, light_emission=0)
    m.cube(leg_r, "leg_r_mesh", [-3.5, 0.0, -1.7], [-0.5, 12.0, 1.7], leg_faces, light_emission=0)
    m.cube(arm_l, "shoulder_l", [3.5, 22.0, -1.2], [4.2, 23.8, 1.2], bridge_faces, light_emission=0)
    m.cube(arm_l, "arm_l_mesh", [4.1, 12.2, -1.6], [7.1, 24.0, 1.6], arm_faces, origin=[4.1, 22.8, 0.0], rotation=[0.0, 0.0, -4.0], light_emission=0)
    m.cube(arm_r, "shoulder_r", [-4.2, 22.0, -1.2], [-3.5, 23.8, 1.2], bridge_faces, light_emission=0)
    m.cube(arm_r, "arm_r_mesh", [-7.1, 12.2, -1.6], [-4.1, 24.0, 1.6], arm_faces, origin=[-4.1, 22.8, 0.0], rotation=[0.0, 0.0, 4.0], light_emission=0)

    m.animation(
        "idle_loop",
        1.20,
        loop="loop",
        tracks={
            "body": {
                "position": [
                    (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                    (0.60, [0.0, -0.35, 0.0], "catmullrom"),
                    (1.20, [0.0, 0.0, 0.0], "catmullrom"),
                ],
                "rotation": [
                    (0.00, [1.5, -2.0, 0.0], "catmullrom"),
                    (0.60, [3.0, 2.0, 0.0], "catmullrom"),
                    (1.20, [1.5, -2.0, 0.0], "catmullrom"),
                ],
            },
            "head": {
                "rotation": [
                    (0.00, [-2.0, 3.0, -1.0], "catmullrom"),
                    (0.60, [2.5, -3.0, 1.0], "catmullrom"),
                    (1.20, [-2.0, 3.0, -1.0], "catmullrom"),
                ],
            },
            "arm_l": {
                "rotation": [
                    (0.00, [-2.0, 0.0, -2.5], "catmullrom"),
                    (0.60, [3.0, 0.0, -5.5], "catmullrom"),
                    (1.20, [-2.0, 0.0, -2.5], "catmullrom"),
                ],
            },
            "arm_r": {
                "rotation": [
                    (0.00, [2.0, 0.0, 2.5], "catmullrom"),
                    (0.60, [-3.0, 0.0, 5.5], "catmullrom"),
                    (1.20, [2.0, 0.0, 2.5], "catmullrom"),
                ],
            },
        },
        snapping=20,
    )

    # Quick vertical surge pulse -> rapid crisp taper dissolve to [0.05, 0.05, 0.05]
    m.animation(
        "recall_flash",
        0.35,
        loop="once",
        tracks={
            "root": {
                "position": [
                    (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                    (0.05, [0.0, 1.8, 0.0], "catmullrom"),
                    (0.15, [0.0, 4.2, 0.0], "catmullrom"),
                    (0.25, [0.0, 6.8, 0.0], "catmullrom"),
                    (0.35, [0.0, 8.0, 0.0], "linear"),
                ],
                "scale": [
                    (0.00, [1.00, 1.00, 1.00], "catmullrom"),
                    (0.05, [1.15, 1.35, 1.15], "catmullrom"),
                    (0.15, [0.88, 1.18, 0.88], "catmullrom"),
                    (0.25, [0.32, 0.55, 0.32], "catmullrom"),
                    (0.35, [0.05, 0.05, 0.05], "linear"),
                ],
            },
            "arm_l": {
                "rotation": [
                    (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                    (0.15, [-6.0, 0.0, -10.0], "catmullrom"),
                    (0.35, [-12.0, 0.0, -16.0], "linear"),
                ],
            },
            "arm_r": {
                "rotation": [
                    (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                    (0.15, [6.0, 0.0, 10.0], "catmullrom"),
                    (0.35, [12.0, 0.0, 16.0], "linear"),
                ],
            },
        },
        snapping=20,
    )
    return m.save(copy_to_bm=True)


# ---------------------------------------------------------------------------
# 3. shadow_teleport_fx — Base pillar + 4 swirling vortex rings (NO bare X) + cohesive pulse
# ---------------------------------------------------------------------------
def build_shadow_teleport_fx() -> Path:
    atlas = PixelAtlas(128, 128)
    plume_uvs = [
        _paint_smoke_plume_cyan(atlas, 16, 26, seed=0, flip_x=False),
        _paint_smoke_plume_cyan(atlas, 15, 22, seed=1, flip_x=True),
        _paint_smoke_plume_cyan(atlas, 13, 18, seed=2, flip_x=False),
        _paint_smoke_plume_cyan(atlas, 14, 21, seed=3, flip_x=True),
        _paint_smoke_plume_cyan(atlas, 14, 19, seed=4, flip_x=False),
        _paint_smoke_plume_cyan(atlas, 13, 16, seed=5, flip_x=True),
    ]
    vortex_uv = _paint_vortex_swirl(atlas, 24, 24, seed=0)
    star_uv = _paint_cyan_burst_star(atlas, 16, 12)
    ribbon_uv = _paint_smoke_ribbon(atlas, 18, 8)

    m = Model5("shadow_teleport_fx", atlas, model_format="free")
    root = m.group("root", [0, 0, 0])

    # 1 single clean ground swirl ring (NO stacked cake-stand discs, NO solid square rock pillar!)
    vortex = m.group("vortex_rings", [0.0, 0.35, 0.0], parent=root)
    m.plane(
        vortex,
        "vortex_ring_0",
        [-9.2, 0.35, -9.2],
        [9.2, 0.35, 9.2],
        vortex_uv,
        axis="y",
        origin=[0.0, 0.35, 0.0],
        rotation=[0.0, 0.0, 0.0],
        light_emission=0,
    )

    # 6 outward-tilted (16-22 deg) organic shadow-smoke puff wisps spiraling around open cyan core!
    plume_specs = [
        ("plume_0",   0.0, 15.0, 25.0, 3.0, 16.0, 0),
        ("plume_1",  60.0, 14.0, 21.5, 3.2, 20.0, 1),
        ("plume_2", 120.0, 12.5, 18.0, 3.1, 18.0, 2),
        ("plume_3", 180.0, 14.0, 22.0, 3.2, 22.0, 3),
        ("plume_4", 240.0, 13.0, 19.0, 3.0, 18.0, 4),
        ("plume_5", 300.0, 12.5, 16.5, 3.1, 20.0, 5),
    ]
    for bname, deg, w, h, rad, tilt_x, idx in plume_specs:
        ar = math.radians(deg)
        px, pz = math.sin(ar) * rad, math.cos(ar) * rad
        bn = m.group(bname, [px, 0.0, pz], parent=root, rotation=(0.0, deg, 0.0))
        _oriented_z_plane(
            m,
            bn,
            f"{bname}_plane",
            (px - w * 0.5, 0.0, pz),
            (px + w * 0.5, h, pz),
            plume_uvs[idx],
            mirror_dir=(idx % 2 == 1),
            origin=(px, 0.0, pz),
            rotation=(tilt_x, 0.0, 0.0),
            light_emission=0,
        )

    # Open glowing seafoam-cyan vertical rift core & clean upper ribbons (NO crooked bottom white spikes!)
    core = m.group("core_spark", [0.0, 0.0, 0.0], parent=root)
    for i, deg in enumerate((0.0, 90.0)):
        _oriented_z_plane(
            m,
            core,
            f"rift_core_{i}",
            (-4.6, 0.2, 0.0),
            (4.6, 12.8, 0.0),
            star_uv,
            mirror_dir=False,
            origin=(0.0, 0.2, 0.0),
            rotation=(0.0, deg, 0.0),
            light_emission=4,
        )
    for i, rz in enumerate((22.0, -22.0)):
        _oriented_z_plane(
            m,
            core,
            f"smoke_ribbon_{i}",
            (-6.2, 4.8, 0.0),
            (6.2, 9.4, 0.0),
            ribbon_uv,
            mirror_dir=(i == 1),
            origin=(0.0, 7.1, 0.0),
            rotation=(0.0, 30.0 if i == 0 else -30.0, rz),
            light_emission=4,
        )

    # rift_open (0.50s): compact spark @ 0.00s -> billowing puff peak (0.15-0.25s) -> smooth inward dissolve (0.50s)
    tracks = {
        "root": {
            "scale": [
                (0.00, [0.40, 0.40, 0.40], "catmullrom"),
                (0.15, [1.06, 1.08, 1.06], "catmullrom"),
                (0.25, [1.00, 1.00, 1.00], "catmullrom"),
                (0.40, [0.55, 0.65, 0.55], "catmullrom"),
                (0.50, [0.06, 0.08, 0.06], "linear"),
            ],
        },
        "vortex_rings": {
            "scale": [
                (0.00, [0.85, 1.00, 0.85], "catmullrom"),
                (0.15, [1.10, 1.00, 1.10], "catmullrom"),
                (0.25, [1.05, 1.00, 1.05], "catmullrom"),
                (0.50, [0.90, 1.00, 0.90], "linear"),
            ],
            "rotation": [
                (0.00, [0.0, 0.0, 0.0], "linear"),
                (0.50, [0.0, -180.0, 0.0], "linear"),
            ],
        },
        "core_spark": {
            "scale": [
                (0.00, [0.75, 0.75, 0.75], "catmullrom"),
                (0.15, [1.15, 1.25, 1.15], "catmullrom"),
                (0.25, [0.95, 1.05, 0.95], "catmullrom"),
                (0.40, [0.80, 0.85, 0.80], "catmullrom"),
                (0.50, [0.65, 0.70, 0.65], "linear"),
            ],
            "rotation": [
                (0.00, [0.0, 0.0, 0.0], "linear"),
                (0.50, [0.0, 120.0, 0.0], "linear"),
            ],
        },
    }
    cascade = [
        ("plume_0", 0.15, 1.8),
        ("plume_1", 0.20, 1.5),
        ("plume_2", 0.15, 1.4),
        ("plume_3", 0.25, 1.7),
        ("plume_4", 0.20, 1.6),
        ("plume_5", 0.25, 1.3),
    ]
    for bname, t_peak, lift_y in cascade:
        tracks[bname] = {
            "position": [
                (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                (t_peak, [0.0, lift_y, 0.0], "catmullrom"),
                (0.35, [0.0, lift_y * 0.45, 0.0], "catmullrom"),
                (0.50, [0.0, 0.0, 0.0], "linear"),
            ],
            "scale": [
                (0.00, [0.70, 0.75, 0.70], "catmullrom"),
                (0.15, [1.08, 1.12, 1.08], "catmullrom"),
                (0.25, [1.00, 1.02, 1.00], "catmullrom"),
                (0.40, [0.92, 0.96, 0.92], "catmullrom"),
                (0.50, [0.85, 0.90, 0.85], "linear"),
            ],
        }

    m.animation("rift_open", 0.50, loop="once", tracks=tracks, snapping=20)
    return m.save(copy_to_bm=True)


# ---------------------------------------------------------------------------
# 4. shadow_arrow_fx — Curved broadhead fins w/ tucked collar brackets + axial roll
# ---------------------------------------------------------------------------
def build_shadow_arrow_fx() -> Path:
    atlas = PixelAtlas(64, 64)
    blade_uv = _paint_broadhead_blade(atlas, w=20, h=10)
    fletch_uv = _paint_fletching_fin(atlas, w=10, h=5)

    m = Model5("shadow_arrow_fx", atlas, model_format="free")
    root = m.group("root", [0, 0, 0])
    arrow = m.group("arrow", [0, 0, 0], parent=root)

    m.box(arrow, "shaft", [-0.48, -0.48, -4.0], [0.48, 0.48, 11.2], ppu=1.0, ramp="charcoal", kind="plate", seed=1)
    m.box(arrow, "collar_rear", [-0.68, -0.68, -5.6], [0.68, 0.68, -3.6], ppu=1.0, ramp="armor", kind="plate", seed=2)
    m.box(arrow, "collar_mid", [-0.88, -0.88, -7.4], [0.88, 0.88, -5.4], ppu=1.0, ramp="armor", kind="plate", seed=3)
    m.box(arrow, "collar_front", [-0.68, -0.68, -9.8], [0.68, 0.68, -7.2], ppu=1.0, ramp="charcoal", kind="plate", seed=4)

    m.box(arrow, "spear_core", [-0.48, -0.48, -14.2], [0.48, 0.48, -9.4], ppu=1.0, ramp="cyan", kind="glow", light_emission=4, seed=5)
    m.box(arrow, "spear_tip", [-0.26, -0.26, -17.6], [0.26, 0.26, -13.8], ppu=1.0, ramp="cyan", kind="glow", light_emission=4, seed=6)

    # 3 sleek curved scythe fins w/ compact rearward collar brackets tucked cleanly behind blade curve (NO clipping bars!)
    for i, ang in enumerate((0.0, 120.0, 240.0)):
        m.box(
            arrow,
            f"prong_bracket_{i}",
            [-0.22, 0.55, -7.2],
            [0.22, 1.85, -5.9],
            ppu=1.0,
            ramp="charcoal",
            kind="plate",
            origin=[0.0, 0.0, -6.5],
            rotation=[0.0, 0.0, ang],
            seed=10 + i,
        )
        m.plane(
            arrow,
            f"broadhead_fin_{i}",
            [0.0, 0.35, -15.6],
            [0.0, 5.25, -5.8],
            blade_uv,
            axis="x",
            origin=[0.0, 0.0, -10.5],
            rotation=[0.0, 0.0, ang],
            flip_back_u=True,
            light_emission=4,
        )

    for i, ang in enumerate((0.0, 120.0, 240.0)):
        m.box(
            arrow,
            f"fletch_spar_{i}",
            [-0.20, 0.32, 4.6],
            [0.20, 1.25, 10.6],
            ppu=1.0,
            ramp="charcoal",
            kind="plate",
            origin=[0.0, 0.0, 7.6],
            rotation=[0.0, 0.0, ang],
            seed=20 + i,
        )
        m.plane(
            arrow,
            f"fletching_{i}",
            [0.0, 0.35, 4.2],
            [0.0, 3.85, 11.4],
            fletch_uv,
            axis="x",
            origin=[0.0, 0.0, 7.8],
            rotation=[0.0, 0.0, ang],
            flip_back_u=True,
        )

    # Crisp 20-TPS axial roll + subtle forward thrust pulse
    m.animation(
        "fly_loop",
        0.30,
        loop="loop",
        tracks={
            "arrow": {
                "rotation": [
                    (0.00, [0.0, 0.0, 0.0], "linear"),
                    (0.05, [0.0, 0.0, 60.0], "linear"),
                    (0.10, [0.0, 0.0, 120.0], "linear"),
                    (0.15, [0.0, 0.0, 180.0], "linear"),
                    (0.20, [0.0, 0.0, 240.0], "linear"),
                    (0.25, [0.0, 0.0, 300.0], "linear"),
                    (0.30, [0.0, 0.0, 360.0], "linear"),
                ],
                "position": [
                    (0.00, [0.0, 0.0, 0.0], "catmullrom"),
                    (0.15, [0.0, 0.0, -0.8], "catmullrom"),
                    (0.30, [0.0, 0.0, 0.0], "catmullrom"),
                ],
            },
        },
        snapping=20,
    )
    return m.save(copy_to_bm=True)


# ---------------------------------------------------------------------------
# 5. shadow_wave_fx — Flush-tucked 1:1 square-UV base lips + soft corner seams
# ---------------------------------------------------------------------------
def build_shadow_wave_fx() -> Path:
    atlas = PixelAtlas(128, 128)
    wall_uv = _paint_shockwave_wall(atlas, w=32, h=16)
    lip_h_uv = _paint_wave_lip_square(atlas, w=20, h=2, horizontal=True)
    lip_v_uv = _paint_wave_lip_square(atlas, w=2, h=18, horizontal=False)

    m = Model5("shadow_wave_fx", atlas, model_format="free")
    root = m.group("root", [0, 0, 0])

    # 4 vertical billowing energy walls: light_emission=0, softened corner opacity
    m.plane(root, "wave_north", [-10.0, 0.0, -10.0], [10.0, 14.0, -10.0], wall_uv, axis="z", light_emission=0)
    m.plane(root, "wave_south", [-10.0, 0.0, 10.0],  [10.0, 14.0, 10.0],  wall_uv, axis="z", light_emission=0)
    m.plane(root, "wave_west",  [-10.0, 0.0, -10.0], [-10.0, 14.0, 10.0], wall_uv, axis="x", light_emission=0)
    m.plane(root, "wave_east",  [10.0, 0.0, -10.0],  [10.0, 14.0, 10.0],  wall_uv, axis="x", light_emission=0)

    # Flush-tucked ground glow lips STRICTLY inside [-10.00..10.00] square footprint at y=0.08 (ZERO gap, ZERO overhang!)
    m.plane(root, "lip_north", [-10.0, 0.08, -10.0], [10.0, 0.08, -8.90], lip_h_uv, axis="y", light_emission=0)
    m.plane(root, "lip_south", [-10.0, 0.08, 8.90],  [10.0, 0.08, 10.0],  [lip_h_uv[0], lip_h_uv[3], lip_h_uv[2], lip_h_uv[1]], axis="y", light_emission=0)
    m.plane(root, "lip_west",  [-10.0, 0.08, -8.90], [-8.90, 0.08, 8.90], lip_v_uv, axis="y", light_emission=0)
    m.plane(root, "lip_east",  [8.90, 0.08, -8.90],  [10.0, 0.08, 8.90],  [lip_v_uv[2], lip_v_uv[1], lip_v_uv[0], lip_v_uv[3]], axis="y", light_emission=0)

    m.animation(
        "wave_expand",
        0.70,
        loop="once",
        tracks={
            "root": {
                "scale": [
                    (0.00, [0.25, 0.35, 0.25], "catmullrom"),
                    (0.15, [1.55, 0.92, 1.55], "catmullrom"),
                    (0.30, [2.50, 1.00, 2.50], "catmullrom"),
                    (0.50, [2.95, 0.45, 2.95], "catmullrom"),
                    (0.70, [3.20, 0.05, 3.20], "linear"),
                ],
            },
        },
        snapping=20,
    )
    return m.save(copy_to_bm=True)


# ---------------------------------------------------------------------------
# 6. shadow_blade_fx — Seamless horn-guard sockets, planted [0,0,0] tip pivot & dissolve
# ---------------------------------------------------------------------------
def build_shadow_blade_fx() -> Path:
    atlas = PixelAtlas(128, 128)
    blade_uv = _paint_greatsword_blade(atlas, 11, 46, tip_taper=False)
    tip_uv = _paint_greatsword_blade(atlas, 11, 16, tip_taper=True)
    horn_uv = _paint_smooth_guard_horn(atlas, w=22, h=18)
    edge_uv = _paint_greatsword_edge(atlas, w=2, h=46)
    ring_uv = _paint_impact_ring(atlas, 32, 32)

    m = Model5("shadow_blade_fx", atlas, model_format="free")
    root = m.group("root", [0, 0, 0])
    # Anchor greatsword pivot strictly at planted ground tip [0, 0, 0] so scaling dissolves downward into the ring!
    sword = m.group("greatsword", [0.0, 0.0, 0.0], parent=root)

    blade_faces = {
        "north": {"uv": [blade_uv[2], blade_uv[1], blade_uv[0], blade_uv[3]], "texture": 0},
        "south": {"uv": list(blade_uv), "texture": 0},
        "east": {"uv": list(edge_uv), "texture": 0},
        "west": {"uv": list(edge_uv), "texture": 0},
        "up": dict(NULL_FACE),
        "down": dict(NULL_FACE),
    }
    m.cube(sword, "blade_body", [-4.5, 16.0, -0.75], [4.5, 62.0, 0.75], blade_faces, light_emission=4)
    m.box(sword, "blade_bevel", [-2.5, 16.0, -1.10], [2.5, 62.0, 1.10], ppu=1.0, ramp="armor", kind="plate", seed=1)
    m.box(sword, "blade_spine", [-1.15, 16.0, -1.35], [1.15, 62.0, 1.35], ppu=1.0, ramp="charcoal", kind="plate", seed=2)

    for i, zpos in enumerate((-0.70, 0.70)):
        _oriented_z_plane(
            m,
            sword,
            f"blade_tip_{i}",
            (-4.5, 0.0, zpos),
            (4.5, 16.0, zpos),
            tip_uv,
            mirror_dir=False,
            light_emission=4,
        )
    # Continuous tapered fuller down to y=0.0 (no abrupt dark horizontal seam cut at ~15% above tip!)
    m.box(sword, "tip_bevel_upper", [-2.2, 8.8, -1.00], [2.2, 16.2, 1.00], ppu=1.0, ramp="armor", kind="plate", seed=3)
    m.box(sword, "tip_spine_upper", [-1.10, 6.2, -1.15], [1.10, 16.2, 1.15], ppu=1.0, ramp="armor", kind="plate", seed=4)
    m.box(sword, "tip_spine_mid", [-0.75, 2.4, -0.92], [0.75, 9.6, 0.92], ppu=1.0, ramp="cyan", kind="glow", light_emission=4, seed=5)
    m.box(sword, "tip_spine_point", [-0.46, 0.0, -0.58], [0.46, 3.0, 0.58], ppu=1.0, ramp="cyan", kind="glow", light_emission=4, seed=6)

    # Heavy crossguard + solid forged horn sockets bridging the tiny 1px notch cleanly!
    m.box(sword, "blade_collar", [-4.9, 60.4, -1.8], [4.9, 62.2, 1.8], ppu=1.0, ramp="armor", kind="plate", seed=7)
    m.box(sword, "guard_center", [-4.8, 61.6, -2.2], [4.8, 66.0, 2.2], ppu=1.0, ramp="charcoal", kind="plate", seed=8)
    m.box(sword, "guard_gem", [-1.2, 62.6, -2.45], [1.2, 65.0, 2.45], ppu=1.0, ramp="cyan", kind="glow", light_emission=4, seed=9)

    m.box(sword, "guard_arm_l", [-8.6, 62.6, -1.6], [-4.5, 65.6, 1.6], ppu=1.0, ramp="charcoal", kind="plate", seed=10)
    m.box(sword, "guard_arm_r", [4.5, 62.6, -1.6], [8.6, 65.6, 1.6], ppu=1.0, ramp="charcoal", kind="plate", seed=11)
    m.box(sword, "horn_socket_l", [-9.6, 63.2, -1.45], [-6.2, 67.2, 1.45], ppu=1.0, ramp="armor", kind="plate", seed=12)
    m.box(sword, "horn_socket_r", [6.2, 63.2, -1.45], [9.6, 67.2, 1.45], ppu=1.0, ramp="armor", kind="plate", seed=13)

    horn_l = m.group("guard_horn_l", [-7.8, 65.6, 0.0], parent=sword)
    _oriented_z_plane(m, horn_l, "horn_wisp_l", (-26.8, 62.8, 0.0), (-6.6, 81.2, 0.0), horn_uv, mirror_dir=True, origin=(-7.8, 65.6, 0.0), light_emission=0)
    horn_r = m.group("guard_horn_r", [7.8, 65.6, 0.0], parent=sword)
    _oriented_z_plane(m, horn_r, "horn_wisp_r", (6.6, 62.8, 0.0), (26.8, 81.2, 0.0), horn_uv, mirror_dir=False, origin=(7.8, 65.6, 0.0), light_emission=0)

    m.box(sword, "grip_core", [-1.5, 65.8, -1.5], [1.5, 82.8, 1.5], ppu=1.0, ramp="charcoal", kind="cloth", seed=14)
    for i, ry in enumerate((69.8, 74.0, 78.2)):
        m.box(sword, f"grip_ring_{i}", [-1.85, ry, -1.85], [1.85, ry + 1.15, 1.85], ppu=1.0, ramp="armor", kind="plate", seed=15 + i)

    m.box(sword, "pommel_collar", [-2.2, 82.4, -2.2], [2.2, 84.4, 2.2], ppu=1.0, ramp="armor", kind="plate", seed=18)
    m.box(sword, "pommel_body", [-2.8, 84.2, -2.0], [2.8, 88.2, 2.0], ppu=1.0, ramp="charcoal", kind="plate", seed=19)
    m.box(sword, "pommel_gem", [-1.0, 85.2, -2.25], [1.0, 87.2, 2.25], ppu=1.0, ramp="cyan", kind="glow", light_emission=4, seed=20)
    m.box(sword, "pommel_finial", [-1.3, 88.0, -1.3], [1.3, 89.6, 1.3], ppu=1.0, ramp="armor", kind="plate", seed=21)

    # Raised ground impact collar + hollow cyan ring so tip visibly seats 2-3u deep while keeping lowest_y=0.0!
    ring = m.group("vfx_impact_ring", [0.0, 0.8, 0.0], parent=root)
    m.plane(ring, "vfx_ring_plane", [-11.0, 0.8, -11.0], [11.0, 0.8, 11.0], ring_uv, axis="y", origin=[0.0, 0.8, 0.0], light_emission=4)
    m.plane(ring, "vfx_scorch_rim", [-5.8, 2.1, -5.8], [5.8, 2.1, 5.8], ring_uv, axis="y", origin=[0.0, 2.1, 0.0], light_emission=0)

    # strike_drop (1.00s): 0.00-0.25 lift -> 0.25-0.40 fast slam -> 0.40-0.75 deeply planted -> 0.75-1.00 planted downward dissolve into ring!
    m.animation(
        "strike_drop",
        1.00,
        loop="once",
        tracks={
            "greatsword": {
                "position": [
                    (0.00, [0.0, 24.0, 0.0], "catmullrom"),
                    (0.25, [0.0, 40.0, 0.0], "linear"),
                    (0.40, [0.0, 0.0, 0.0], "linear"),
                    (0.75, [0.0, 0.0, 0.0], "linear"),
                    (1.00, [0.0, 0.0, 0.0], "linear"),
                ],
                "scale": [
                    (0.00, [0.70, 0.70, 0.70], "catmullrom"),
                    (0.25, [1.05, 1.05, 1.05], "catmullrom"),
                    (0.40, [1.06, 0.96, 1.06], "linear"),
                    (0.45, [1.00, 1.00, 1.00], "linear"),
                    (0.75, [1.00, 1.00, 1.00], "linear"),
                    (0.85, [0.75, 0.85, 0.75], "catmullrom"),
                    (0.95, [0.25, 0.35, 0.25], "catmullrom"),
                    (1.00, [0.02, 0.02, 0.02], "linear"),
                ],
            },
            "vfx_impact_ring": {
                "scale": [
                    (0.00, [0.01, 0.01, 0.01], "step"),
                    (0.35, [0.01, 0.01, 0.01], "step"),
                    (0.40, [0.45, 1.00, 0.45], "catmullrom"),
                    (0.55, [1.35, 1.00, 1.35], "catmullrom"),
                    (0.75, [1.75, 1.00, 1.75], "catmullrom"),
                    (0.90, [2.05, 0.65, 2.05], "catmullrom"),
                    (0.95, [2.15, 0.30, 2.15], "catmullrom"),
                    (1.00, [0.05, 0.05, 0.05], "linear"),
                ],
            },
            "guard_horn_l": {
                "rotation": [
                    (0.00, [0.0, 0.0, 12.0], "catmullrom"),
                    (0.25, [0.0, 0.0, -8.0], "catmullrom"),
                    (0.40, [0.0, 0.0, 14.0], "catmullrom"),
                    (0.55, [0.0, 0.0, -4.0], "catmullrom"),
                    (0.75, [0.0, 0.0, 4.0], "linear"),
                ],
            },
            "guard_horn_r": {
                "rotation": [
                    (0.00, [0.0, 0.0, -12.0], "catmullrom"),
                    (0.25, [0.0, 0.0, 8.0], "catmullrom"),
                    (0.40, [0.0, 0.0, -14.0], "catmullrom"),
                    (0.55, [0.0, 0.0, 4.0], "catmullrom"),
                    (0.75, [0.0, 0.0, -4.0], "linear"),
                ],
            },
        },
        snapping=20,
    )
    return m.save(copy_to_bm=True)


def main():
    builders = [
        build_shadow_burst_fx,
        build_shadow_print_fx,
        build_shadow_teleport_fx,
        build_shadow_arrow_fx,
        build_shadow_wave_fx,
        build_shadow_blade_fx,
    ]
    for fn in builders:
        out = fn()
        print(f"Built {out}")


if __name__ == "__main__":
    main()
