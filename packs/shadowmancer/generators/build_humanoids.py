#!/usr/bin/env python3
"""build_humanoids.py — Group 2 Humanoid Summons for Shadowmancer Pack.

Builds 2 clean-room Archetype A Blockbench 5.0 models using shadowmancer_kit.py:
  1. shadow_knight_fx  (free, 128x128, ppu=1, ~38.8u tall, facing -Z, feet y=0)
  2. shadow_archer_fx  (free, 128x128, ppu=1, ~34.5u tall, facing -Z, feet y=0)

Palette discipline (60-30-10):
  - 60% Charcoal / forged armor slate (RAMPS["charcoal"], RAMPS["armor"], RAMPS["void_sil"])
  - 30% Layered dark smoke alpha-cutout wisps (RAMPS["smoke"])
  - 10% Crisp thin emissive Seafoam-Cyan trim, visors & weapon cores (RAMPS["cyan"])
Zero random noise, zero checkerboard, zero neon purple, zero boxy chest T-sticker.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

THIS_DIR = Path(__file__).resolve().parent
if str(THIS_DIR) not in sys.path:
    sys.path.insert(0, str(THIS_DIR))

from shadowmancer_kit import (
    FACES,
    NULL_FACE,
    RAMPS,
    Model5,
    PixelAtlas,
    hex_rgba,
    rot_xyz,
)

_R = {k: [hex_rgba(c)[:3] for c in v] for k, v in RAMPS.items()}


# ---------------------------------------------------------------------------
# Custom clean-room pixel-art painters (zero noise, zero checkerboard)
# ---------------------------------------------------------------------------
def paint_knight_chest_front(atlas: PixelAtlas, w: int, h: int) -> list[int]:
    """Forged charcoal breastplate with subtle angled bevel seam & crisp 1px cyan collar trim."""
    ar = _R["armor"]
    ch = _R["charcoal"]
    cy = _R["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    cx = (w - 1) * 0.5
    for y in range(h):
        for x in range(w):
            dx = abs(x - cx)
            if y == 0:
                c = ar[3]
            elif y == h - 1:
                c = ch[0]
            elif x == 0 or x == w - 1:
                c = ch[0] if x == w - 1 else ar[2]
            elif dx < 0.6 and 1 <= y <= h - 2:
                # Subtle central sternum forge seam
                c = ch[0]
            elif y == 2 and dx >= 1.5 and dx <= w * 0.36:
                c = ar[3]
            elif y == 4 and dx <= w * 0.30:
                c = ch[0]
            else:
                c = ar[2] if y <= 3 else (ar[1] if dx < w * 0.38 else ch[2])
            # Crisp 1px V-collar seafoam-cyan seam at top center
            if (y == 0 and dx <= 2.2) or (y == 1 and abs(dx - 1.5) < 0.7):
                c = cy[3] if y == 0 else cy[2]
                em[y, x] = True
            # Subtle 1px pectoral bottom bevel highlights (zero giant T sticker!)
            elif y == 3 and (abs(dx - 2.6) < 0.7):
                c = ar[3]
            # Tiny 1px center sternum diamond clasp
            elif y == 3 and dx < 0.6:
                c = cy[2]
                em[y, x] = True
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_knight_helm_front(atlas: PixelAtlas, w: int = 8, h: int = 8) -> list[int]:
    """Shadowed charcoal greathelm with razor-sharp glowing seafoam-cyan '+' cross visor slit."""
    ar = _R["armor"]
    ch = _R["charcoal"]
    vs = _R["void_sil"]
    cy = _R["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            # Base dark helmet plate with beveled crown & chin
            if y == 0:
                c = ar[3] if 1 <= x <= w - 2 else ar[2]
            elif y == 1:
                c = ar[2] if 1 <= x <= w - 2 else ar[1]
            elif y == h - 1:
                c = ch[0]
            elif x == 0:
                c = ar[1]
            elif x == w - 1:
                c = ch[0]
            else:
                c = ar[1] if y < 4 else ch[2]

            # Recessed deeply shadowed visor window
            if 2 <= y <= h - 2 and 1 <= x <= w - 2:
                c = vs[0]

            # Brow edge bevel framing visor
            if y == 2 and x in (1, w - 2):
                c = ch[1]
            if y == h - 2 and x in (1, w - 2):
                c = ch[1]

            # Crisp glowing seafoam-cyan '+' cross visor slit (vertical center + horizontal eyes)
            is_h_slit = (y == 3) and (1 <= x <= w - 2)
            is_v_slit = (2 <= y <= h - 2) and (x in (w // 2 - 1, w // 2))
            if is_h_slit or is_v_slit:
                if y == 3 and x in (w // 2 - 1, w // 2):
                    c = cy[3]
                elif is_h_slit and x in (2, w - 3):
                    c = cy[3]
                elif is_v_slit and 3 <= y <= h - 3:
                    c = cy[2]
                else:
                    c = cy[1]
                em[y, x] = True

            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_archer_hood_front(atlas: PixelAtlas, w: int = 8, h: int = 8) -> list[int]:
    """Deep shadowed hooded cowl with narrow horizontal glowing seafoam-cyan eye slit."""
    ar = _R["armor"]
    ch = _R["charcoal"]
    vs = _R["void_sil"]
    cy = _R["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            # Outer draped cowl border
            on_rim = (y == 0) or (x == 0) or (x == w - 1) or (y == 1 and x in (1, w - 2))
            if on_rim:
                if y == 0:
                    c = ar[2] if 1 <= x <= w - 2 else ar[1]
                elif x == 0:
                    c = ar[1]
                else:
                    c = ch[0]
            else:
                # Deep dark void interior face recess
                c = vs[0] if (2 <= y <= h - 2 and 2 <= x <= w - 3) else vs[1]

            # Subtle cyan hood trim pixel at peak forehead notch
            if y == 0 and x in (w // 2 - 1, w // 2):
                c = cy[2]
                em[y, x] = True

            # Narrow horizontal glowing eye slit (2x1 eyes with dim 1px bridge)
            if y == 4 and x in (2, w - 3):
                c = cy[3]
                em[y, x] = True
            elif y == 4 and x in (1, w - 2):
                c = cy[1]
                em[y, x] = True
            elif y == 4 and x in (3, 4):
                c = cy[2]
                em[y, x] = True

            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_archer_chest_front(atlas: PixelAtlas, w: int = 8, h: int = 10) -> list[int]:
    """Lifted cool slate brigandine tunic (#2E3A4A..#677B96) with diagonal strap, vertical rib trim & cyan clasp."""
    c_dark = (46, 58, 74)         # #2E3A4A shadow fold
    c_base = (62, 77, 98)         # #3E4D62 main slate tunic
    c_mid = (77, 95, 117)         # #4D5F75 lifted chest panel
    c_hi = (103, 123, 150)        # #677B96 top bevel highlight
    c_strap = (30, 38, 50)        # #1E2632 dark leather strap
    cy = _R["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            # Lifted vertical brigandine armor panels so bow & chest separate cleanly
            c = c_mid if (x in (1, 2, 5, 6)) else c_base
            if y == 0:
                c = c_hi
            elif y == h - 1:
                c = c_dark
            elif x in (0, w - 1):
                c = c_dark
            # Subtle vertical cyan tunic rib accents framing sternum
            if 2 <= y <= h - 3 and x in (2, 5) and y % 2 == 0:
                c = cy[1]
                em[y, x] = True
            # Diagonal quiver leather strap across torso
            if abs((w - 1 - x) - y * 0.72) < 0.75 and 1 <= y <= h - 3:
                c = c_strap if (y % 2 == 0) else c_dark
            # Belt row near bottom
            if y == h - 2:
                c = c_strap
                if x in (3, 4):
                    c = cy[2]
                    em[y, x] = True
                elif x in (2, 5):
                    c = cy[0]
            # Crisp thin cyan collar V seam
            if y == 0 and x in (2, 3, 4, 5):
                c = cy[2]
                em[y, x] = True
            elif y == 1 and x in (3, 4):
                c = cy[2]
                em[y, x] = True
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_boot_bands(atlas: PixelAtlas, w: int = 4, h: int = 12) -> list[int]:
    """Crisscross seafoam-cyan trim wraps over agile dark archer greaves/boots."""
    ar = _R["armor"]
    ch = _R["charcoal"]
    cy = _R["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            if y == 0:
                c = ar[2]
            elif y >= h - 3:
                c = ch[0] if y == h - 1 else ch[1]
            else:
                c = ar[1] if x < w - 1 else ch[0]
            # Crisp knee cuff cyan line
            if y == 3:
                c = cy[2]
                em[y, x] = True
            # Crisscross boot wrap bands near ankle
            if y in (7, 8, 9):
                if (x + y) % 3 == 0 or (x - y) % 3 == 0:
                    c = cy[2] if y == 8 else cy[1]
                    em[y, x] = True
            if y == h - 2 and x in (1, 2):
                c = cy[3]
                em[y, x] = True
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_slash_arc(atlas: PixelAtlas, w: int = 44, h: int = 24) -> list[int]:
    """Sleek directional tapered energy-whip crescent slash ribbon.

    Crisp dark charcoal-slate leading rim + saturated seafoam-cyan body (#2B7F87 -> #52B3B0)
    with darker, tapered alpha-fading trailing edge so it reads as a fast whip on night & snow.
    """
    c_border = (24, 31, 42)       # #181F2A crisp dark charcoal-slate border
    c_trail = (30, 40, 54)        # #1E2836 darker trailing wake
    c_deep = (43, 127, 135)       # #2B7F87 saturated deep seafoam-teal
    c_mid = (62, 157, 159)        # #3E9D9F rich seafoam-cyan mid body
    c_bright = (82, 179, 176)     # #52B3B0 bright saturated seafoam-cyan core
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ny = y / max(1, h - 1)
        for x in range(w):
            nx = (x / max(1, w - 1)) * 2.0 - 1.0  # -1=trailing whip tail, +1=leading razor tip
            outer_y = 0.08 + 0.78 * (nx * nx)
            # Swept energy whip envelope: fuller toward leading +0.25 head, razor-thin tail behind
            tail_t = (nx + 1.0) * 0.5  # 0 at tail, 1 at leading head
            envelope = max(0.0, 1.0 - ((nx - 0.14) / 0.88) ** 2)
            envelope = (envelope ** 0.70) if nx > 0.14 else (envelope ** 1.35)
            thickness = 0.40 * envelope * (0.45 + 0.55 * tail_t)
            inner_y = outer_y + thickness
            if thickness > 0.02 and outer_y <= ny <= inner_y:
                t = (ny - outer_y) / max(0.01, thickness)
                fade = 0.38 + 0.62 * (tail_t ** 0.85)
                if t < 0.16 or abs(nx) > 0.90:
                    c = c_border
                    a = int(240 * (0.55 + 0.45 * tail_t))
                elif t < 0.46:
                    c = c_bright if nx > -0.20 else c_mid
                    a = int(248 * fade)
                    em[y, x] = True
                elif t < 0.72:
                    c = c_mid if nx > -0.35 else c_deep
                    a = int(225 * fade * (0.55 + 0.45 * envelope))
                    em[y, x] = nx > -0.45
                elif t < 0.88:
                    c = c_deep
                    a = int(165 * fade * (0.45 + 0.55 * envelope))
                else:
                    # Darker tapered trailing wake for energy-whip motion feel
                    c = c_trail
                    a = int(135 * fade * (0.35 + 0.65 * envelope))
                arr[y, x] = (*c, max(0, min(255, a)))
    return atlas.put_rgba(arr, em)


def paint_knight_spear_blade(atlas: PixelAtlas, w: int = 8, h: int = 12, tip_taper: bool = False) -> list[int]:
    """Saturated seafoam-cyan spearhead (#2B7F87 -> #52B3B0) framed by a dark charcoal-slate border for snow readability."""
    c_border = (26, 33, 44)       # #1A212C
    c_slate = (42, 52, 68)        # #2A3444
    c_deep = (43, 127, 135)       # #2B7F87
    c_mid = (62, 157, 159)        # #3E9D9F
    c_bright = (82, 179, 176)     # #52B3B0
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)  # 0=base near guard, 1=razor tip
        half_max = max(0.08, (1.0 - ty) * 0.96) if tip_taper else 0.96
        for x in range(w):
            nx = abs(((x + 0.5) / w) * 2.0 - 1.0)
            if nx > half_max:
                continue
            on_outer = (nx > half_max - 0.24) or (tip_taper and ty > 0.86) or (not tip_taper and y == 0)
            if on_outer:
                c = c_border
            elif nx < 0.20:
                c = c_slate if ty < 0.55 else c_deep
            elif tip_taper and ty > 0.45:
                c = c_bright if nx < half_max - 0.34 else c_mid
                em[y, x] = True
            else:
                c = c_mid if (nx > 0.34 or ty > 0.38) else c_deep
                if ty > 0.25:
                    em[y, x] = True
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_spear_core_box(atlas: PixelAtlas, size: list[float], ppu: float = 1.0, bright: bool = False) -> dict:
    """Saturated #2B7F87 -> #52B3B0 glowing spearhead core box with crisp dark border (no white washout)."""
    c_border = (26, 33, 44)
    c_deep = (43, 127, 135)
    c_mid = (62, 157, 159)
    c_bright = (82, 179, 176)
    out = {fn: dict(NULL_FACE) for fn in FACES}
    dims = {
        "north": (size[0], size[1]), "south": (size[0], size[1]),
        "east": (size[2], size[1]), "west": (size[2], size[1]),
        "up": (size[0], size[2]), "down": (size[0], size[2]),
    }
    for fn in FACES:
        fw, fh = dims[fn]
        pw, ph = max(1, int(round(fw * ppu))), max(1, int(round(fh * ppu)))
        arr = np.zeros((ph, pw, 4), dtype=np.uint8)
        em = np.zeros((ph, pw), dtype=bool)
        for y in range(ph):
            for x in range(pw):
                if (pw >= 3 and (x == 0 or x == pw - 1)) or (ph >= 3 and (y == 0 or y == ph - 1)):
                    c = c_border if fn in ("north", "south") else c_deep
                elif bright and y < ph * 0.6:
                    c = c_bright
                    em[y, x] = True
                else:
                    c = c_mid if (x + y) % 3 != 0 else c_deep
                    em[y, x] = True
                arr[y, x] = (*c, 255)
        out[fn] = {"uv": atlas.put_rgba(arr, em), "texture": 0}
    return out


def paint_spear_blade(atlas: PixelAtlas, w: int = 8, h: int = 14) -> list[int]:
    """Sleek tapered spearhead plane (base bottom -> razor tip top)."""
    return paint_knight_spear_blade(atlas, w, h, tip_taper=True)


def paint_smoke_fletch(atlas: PixelAtlas, w: int = 6, h: int = 6) -> list[int]:
    """Crisp jagged cyan arrow fletching fin (zero-thickness alpha plane)."""
    cy = _R["cyan"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            if ty >= 0.12 and (0.20 + ty * 0.15) <= tx <= (0.95 - ty * 0.35):
                if (x + y) % 2 == 0 or tx > 0.5:
                    c = cy[3] if ty < 0.45 else cy[2]
                    arr[y, x] = (*c, 255)
                    em[y, x] = True
    return atlas.put_rgba(arr, em)


def paint_clean_smoke_horn(atlas: PixelAtlas, w: int = 12, h: int = 14, flip_x: bool = False) -> list[int]:
    """Bold continuous swept-back shadow horn (thick sturdy base, lifted slate tone, zero flecks)."""
    sm = _R["smoke"]
    ar = _R["armor"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        ty = y / max(1, h - 1)  # 0=top sharp tip, 1=bottom thick root base
        cx = 0.28 + 0.60 * ((1.0 - ty) ** 1.25)
        half = 0.05 + 0.28 * (ty ** 0.78)
        for x in range(w):
            tx = x / max(1, w - 1)
            d = abs(tx - cx)
            if d <= half:
                if ty < 0.25:
                    c = ar[3] if d < half * 0.5 else sm[3]
                elif d > half * 0.62:
                    c = sm[1]
                else:
                    c = sm[2] if ty < 0.65 else ar[1]
                arr[y, x] = (*c, 255)
    if flip_x:
        arr = arr[:, ::-1, :].copy()
    return atlas.put_rgba(arr, None)


def paint_hero_plume(atlas: PixelAtlas, w: int = 14, h: int = 14, flip_x: bool = False) -> list[int]:
    """Sleek tapered sweeping knight war-crest plume (sharp trailing curve, NOT a puffy cloud!)."""
    sm = _R["smoke"]
    ar = _R["armor"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        ty = y / max(1, h - 1)  # 0=sharp swept tip, 1=helm mount base
        # Sweeps cleanly up and backward in a tight sickle arc
        cx = 0.22 + 0.64 * ((1.0 - ty) ** 1.15)
        # Taper cleanly to a razor point at top (ty=0 -> 0.05), sturdy anchor at base (ty=1 -> 0.30)
        half = 0.05 + 0.26 * (ty ** 0.72)
        if ty > 0.72:
            half = max(half, 0.30)
        for x in range(w):
            tx = x / max(1, w - 1)
            d = abs(tx - cx)
            if d <= half:
                if ty < 0.28:
                    c = ar[3] if d < half * 0.45 else sm[3]
                elif d > half * 0.62:
                    c = sm[0]
                else:
                    c = sm[2] if ty < 0.60 else ar[1]
                arr[y, x] = (*c, 255)
    if flip_x:
        arr = arr[:, ::-1, :].copy()
    return atlas.put_rgba(arr, None)


def paint_knight_helm_back(atlas: PixelAtlas, w: int = 8, h: int = 8) -> list[int]:
    """Layered dark forged steel greathelm rear plate (zero stray dots, clean bevels & center spine seam)."""
    ar = _R["armor"]
    ch = _R["charcoal"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        for x in range(w):
            if y == 0:
                c = ar[3] if 1 <= x <= w - 2 else ar[2]
            elif y == h - 1:
                c = ch[0]
            elif x == 0 or x == w - 1:
                c = ch[1]
            elif y == 2 and 1 <= x <= w - 2:
                c = ar[3]  # subtle brow ridge line wrapping around back
            elif y == 5 and 1 <= x <= w - 2:
                c = ch[1]  # nape band seam
            elif x in (w // 2 - 1, w // 2):
                c = ar[0] if x == w // 2 else ar[2]  # vertical center plate bevel
            else:
                c = ar[2] if y < 3 else ar[1]
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, None)


def paint_knight_helm_side(atlas: PixelAtlas, w: int = 8, h: int = 8) -> list[int]:
    """Clean forged greathelm side plate (zero stray dark dots, crisp rear bevel seam)."""
    ar = _R["armor"]
    ch = _R["charcoal"]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        for x in range(w):
            if y == 0:
                c = ar[3]
            elif y == h - 1:
                c = ch[0]
            elif x == 0 or x == w - 1:
                c = ch[1]
            elif y == 2:
                c = ar[3]
            elif y == 5:
                c = ch[1]
            else:
                c = ar[2] if y < 3 else ar[1]
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, None)


def paint_clean_cloak(atlas: PixelAtlas, w: int = 14, h: int = 16, flip_x: bool = False, lifted: bool = False, lower: bool = False) -> list[int]:
    """Soft organic tattered charcoal-slate cloak with curved cloth drape (zero rigid wood-slat striping!)."""
    if lifted:
        c_edge = (36, 46, 62)     # #242E3E
        c_base = (52, 65, 84)     # #344154
        c_mid = (69, 86, 108)     # #45566C
        c_hi = (94, 114, 140)     # #5E728C
    else:
        c_edge = (26, 33, 44)     # #1A212C
        c_base = (42, 52, 68)     # #2A3444
        c_mid = (58, 72, 92)      # #3A485C
        c_hi = (78, 95, 118)      # #4E5F76
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        ty = y / max(1, h - 1)
        half_w = (0.39 + 0.10 * ty) if not lower else (0.44 + 0.05 * ty)
        for x in range(w):
            tx = x / max(1, w - 1)
            # Asymmetrical organic tattered cloth hem teeth (distinct silhouette, NOT flat planks!)
            if lower:
                jag = (0.64 + 0.20 * math.sin(tx * math.pi * 2.8 + 0.5)
                       + 0.12 * math.cos(tx * math.pi * 6.2 - 0.8))
                # Soft notch cutout near center-left
                notch = (0.28 < tx < 0.36 and ty > 0.62) or (0.69 < tx < 0.77 and ty > 0.58)
            else:
                jag = 0.86 + 0.11 * math.sin(tx * math.pi * 2.4 + 0.2) + 0.04 * math.cos(tx * math.pi * 5.0)
                notch = False
            if abs(tx - 0.5) <= half_w and ty <= jag and not notch:
                # Smooth diagonal flowing drape wave instead of repeating vertical slats!
                sway = math.sin((tx - 0.5) * 5.8 + ty * 1.9 * (1.0 if not lower else -1.1))
                if ty < 0.10 and not lower:
                    c = c_hi
                elif ty > jag - 0.12 or abs(tx - 0.5) > half_w - 0.08:
                    c = c_edge
                elif sway > 0.42:
                    c = c_mid
                elif sway < -0.52:
                    c = c_edge
                else:
                    c = c_base
                arr[y, x] = (*c, 255)
    if flip_x:
        arr = arr[:, ::-1, :].copy()
    return atlas.put_rgba(arr, None)


def paint_lifted_archer_box(
    atlas: PixelAtlas,
    size: list[float],
    ppu: float = 1.0,
    seed: int = 0,
    kind: str = "cloth",
    trim_up: bool = False,
) -> dict:
    """Lifted cool charcoal-slate box painter for archer hood & quiver so back view reads crisply."""
    if kind == "quiver":
        pal = ((38, 48, 63), (56, 69, 89), (76, 93, 117), (102, 122, 149))
    else:
        pal = ((40, 50, 66), (58, 72, 92), (76, 94, 118), (98, 118, 146))
    cy = _R["cyan"]
    out = {fn: dict(NULL_FACE) for fn in FACES}
    dims = {
        "north": (size[0], size[1]), "south": (size[0], size[1]),
        "east": (size[2], size[1]), "west": (size[2], size[1]),
        "up": (size[0], size[2]), "down": (size[0], size[2]),
    }
    for fi, fn in enumerate(FACES):
        fw, fh = dims[fn]
        pw, ph = max(1, int(round(fw * ppu))), max(1, int(round(fh * ppu)))
        arr = np.zeros((ph, pw, 4), dtype=np.uint8)
        em = np.zeros((ph, pw), dtype=bool)
        for y in range(ph):
            for x in range(pw):
                if kind == "cloth":
                    fold = (x + seed + fi) % 4
                    c = pal[0] if fold == 0 else (pal[2] if fold == 2 else pal[1])
                    if y == 0:
                        c = pal[3] if fn == "up" else pal[2]
                    elif y == ph - 1:
                        c = pal[0]
                else:
                    if y == 0:
                        c = pal[3]
                    elif y == ph - 1:
                        c = pal[0]
                    elif x == 0:
                        c = pal[2]
                    elif x == pw - 1:
                        c = pal[0]
                    else:
                        c = pal[2] if (y == 2 or ((x + y + seed) % 9 == 0)) else pal[1]
                if trim_up and fn == "up" and (y == 0 or y == ph - 1):
                    c = cy[2]
                    em[y, x] = True
                arr[y, x] = (*c, 255)
        out[fn] = {"uv": atlas.put_rgba(arr, em), "texture": 0}
    return out


# ---------------------------------------------------------------------------
# 1. shadow_knight_fx (Archetype A Heavy Spear Knight, ~42.5u tall w/ tapered crest, facing -Z)
# ---------------------------------------------------------------------------
def build_shadow_knight_fx() -> Path:
    atlas = PixelAtlas(128, 128)
    m = Model5("shadow_knight_fx", atlas, model_format="free")
    ppu = 1.0

    # Pre-paint specialty textures onto atlas
    uv_chest_f = paint_knight_chest_front(atlas, 12, 8)
    uv_helm_f = paint_knight_helm_front(atlas, 8, 8)
    uv_helm_b = paint_knight_helm_back(atlas, 8, 8)
    uv_helm_s = paint_knight_helm_side(atlas, 8, 8)
    uv_plume_side = paint_hero_plume(atlas, 14, 14)
    uv_plume_rear = paint_hero_plume(atlas, 12, 12, flip_x=True)
    uv_cloak_top = paint_clean_cloak(atlas, 12, 10, lower=False)
    uv_cloak_bot = paint_clean_cloak(atlas, 14, 10, flip_x=True, lower=True)
    uv_slash = paint_slash_arc(atlas, 44, 24)
    uv_shaft_front = atlas.paint_box([1.2, 1.2, 18.0], ppu=ppu, ramp="charcoal", kind="plate", seed=63)
    uv_spear_tip = paint_knight_spear_blade(atlas, 8, 12, tip_taper=True)
    uv_spear_base = paint_knight_spear_blade(atlas, 6, 6, tip_taper=False)

    # ---- Bones (ALL rest rotations = [0, 0, 0]) ----
    m.group("root", (0, 0, 0))
    m.group("torso", (0, 12.6, 0), "root")
    m.group("tasset_f", (0, 14.4, -2.6), "torso")
    m.group("tasset_l", (4.0, 14.4, 0), "torso")
    m.group("tasset_r", (-4.0, 14.4, 0), "torso")
    m.group("tasset_b", (0, 14.4, 2.6), "torso")
    m.group("cloak", (0, 24.4, 3.85), "torso")
    m.group("cloak_lower", (0, 15.6, 4.55), "cloak")
    m.group("head", (0, 25.4, 0), "torso")
    m.group("pauldron_l", (5.8, 24.2, 0), "torso")
    m.group("pauldron_r", (-5.8, 24.2, 0), "torso")
    m.group("arm_l", (6.5, 22.8, 0), "torso")
    m.group("forearm_l", (6.8, 18.0, 0), "arm_l")
    m.group("arm_r", (-6.5, 22.8, 0), "torso")
    m.group("forearm_r", (-6.8, 18.6, -1.2), "arm_r")
    m.group("spear", (-7.9, 18.6, -3.2), "forearm_r")
    # Tucked INSIDE chest_plate at (0, 18.6, 0.0) so ZERO stray pixel floats in top/side rest views!
    m.group("vfx_slash_arc", (0, 18.6, 0.0), "torso")
    m.group("leg_l", (2.8, 12.6, 0), "root")
    m.group("leg_r", (-2.8, 12.6, 0), "root")

    # ---- Legs (grounded y=0.0, clear 2.0u daylight gap, disciplined subtle cyan trim — NO zebra stripes!) ----
    uv_thigh = atlas.paint_box([3.4, 5.6, 3.8], ppu=ppu, ramp="charcoal", kind="armor", seed=3)
    uv_knee = atlas.paint_box([4.4, 2.8, 4.6], ppu=ppu, ramp="armor", kind="plate", seed=12)
    uv_gcuff = atlas.paint_box([4.7, 1.4, 5.0], ppu=ppu, ramp="charcoal", kind="plate", seed=17)
    uv_greave = atlas.paint_box([4.2, 3.4, 4.6], ppu=ppu, ramp="armor", kind="armor", seed=21,
                                trim_map={"north": (False, True, False)})
    uv_boot = atlas.paint_box([4.6, 2.4, 6.1], ppu=ppu, ramp="charcoal", kind="plate", seed=31)
    for side, sgn in (("l", 1), ("r", -1)):
        lg = f"leg_{side}"
        cx = sgn * 2.8
        m.cube(lg, f"thigh_{side}", [cx - 1.7, 7.8, -1.9], [cx + 1.7, 13.4, 1.9], uv_thigh)
        m.cube(lg, f"knee_{side}", [cx - 2.2, 6.2, -2.8], [cx + 2.2, 9.0, 1.8], uv_knee)
        m.cube(lg, f"greave_cuff_{side}", [cx - 2.35, 5.2, -2.5], [cx + 2.35, 6.6, 2.5], uv_gcuff)
        m.cube(lg, f"greave_{side}", [cx - 2.1, 2.2, -2.3], [cx + 2.1, 5.6, 2.3], uv_greave)
        m.cube(lg, f"boot_{side}", [cx - 2.3, 0.0, -3.5], [cx + 2.3, 2.4, 2.6], uv_boot)

    # ---- Torso (heroic V-taper: 12.0u broad chest vs 7.4u waist = 1.62x ratio) ----
    m.box("torso", "waist_core", [-3.7, 12.2, -2.2], [3.7, 17.2, 2.2],
          ppu=ppu, ramp="charcoal", kind="armor", seed=5)
    m.box("torso", "waist_belt", [-4.3, 13.8, -2.7], [4.3, 15.6, 2.7],
          ppu=ppu, ramp="armor", kind="plate", seed=7)
    m.box("torso", "belt_clasp", [-1.1, 13.7, -3.05], [1.1, 15.7, -2.5],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=12)

    chest_faces = atlas.paint_box([12.0, 8.2, 6.2], ppu=ppu, ramp="armor", kind="armor",
                                  faces=("east", "south", "west", "up", "down"), seed=9)
    chest_faces["north"] = {"uv": uv_chest_f, "texture": 0}
    m.cube("torso", "chest_plate", [-6.0, 16.8, -3.1], [6.0, 25.0, 3.1], chest_faces)

    # Armored collar gorget (subtle front cyan seam ONLY!)
    m.box("torso", "collar_rim", [-4.2, 24.4, -2.8], [4.2, 26.2, 2.8],
          ppu=ppu, ramp="armor", kind="plate", seed=14,
          trim_map={"north": (True, False, False)})
    m.box("torso", "back_plate", [-3.8, 17.6, 2.5], [3.8, 24.6, 3.5],
          ppu=ppu, ramp="armor", kind="plate", seed=18)
    m.box("torso", "cloak_yoke", [-4.6, 23.4, 2.8], [4.6, 25.0, 4.35],
          ppu=ppu, ramp="armor", kind="plate", seed=19)

    # ---- Stepped Flared Waist Tasset Skirt ----
    m.box("tasset_f", "tasset_front", [-2.6, 9.2, -3.2], [2.6, 14.5, -2.4],
          ppu=ppu, ramp="armor", kind="plate", origin=(0, 14.4, -2.6), rotation=(16, 0, 0))
    m.box("tasset_b", "tasset_back", [-3.6, 9.4, 2.3], [3.6, 14.5, 3.1],
          ppu=ppu, ramp="armor", kind="plate", origin=(0, 14.4, 2.6), rotation=(-18, 0, 0))
    m.box("tasset_l", "tasset_side_l", [3.9, 9.0, -2.4], [4.9, 14.5, 2.4],
          ppu=ppu, ramp="armor", kind="plate", origin=(4.0, 14.4, 0), rotation=(0, 0, -22))
    m.box("tasset_r", "tasset_side_r", [-4.9, 9.0, -2.4], [-3.9, 14.5, 2.4],
          ppu=ppu, ramp="armor", kind="plate", origin=(-4.0, 14.4, 0), rotation=(0, 0, 22))

    # ---- 2-Tier Flowing Tattered Smoke Cloak (drapes naturally DOWNWARD against back!) ----
    m.plane("cloak", "cloak_upper", [-5.8, 15.0, 3.88], [5.8, 24.4, 3.88], uv_cloak_top,
            axis="z", origin=(0, 24.4, 3.88), rotation=(-4, 0, 0))
    m.plane("cloak_lower", "cloak_hem", [-6.6, 5.8, 4.6], [6.6, 15.8, 4.6], uv_cloak_bot,
            axis="z", origin=(0, 15.8, 4.6), rotation=(-5, 0, 0))

    # ---- Head / Greathelm + '+' Cyan Visor + Sealed Rear Armor Plate & Spine + Tapered War-Crest ----
    helm_faces = atlas.paint_box([7.8, 7.6, 7.8], ppu=ppu, ramp="armor", kind="plate", faces=("up", "down"), seed=33)
    helm_faces["north"] = {"uv": uv_helm_f, "texture": 0}
    helm_faces["south"] = {"uv": uv_helm_b, "texture": 0}
    helm_faces["east"] = {"uv": uv_helm_s, "texture": 0}
    helm_faces["west"] = {"uv": uv_helm_s, "texture": 0}
    m.cube("head", "helm_main", [-3.9, 25.4, -3.9], [3.9, 33.0, 3.9], helm_faces)
    # Overlapping rear helmet shell (0.2u overlap seals any vertical corner seam gap!)
    hb_faces = {fn: {"uv": uv_helm_b, "texture": 0} for fn in FACES}
    hb_faces["east"] = {"uv": [uv_helm_s[0], uv_helm_s[1], uv_helm_s[0] + 1, uv_helm_s[3]], "texture": 0}
    hb_faces["west"] = {"uv": [uv_helm_s[2] - 1, uv_helm_s[1], uv_helm_s[2], uv_helm_s[3]], "texture": 0}
    hb_faces["up"] = {"uv": [uv_helm_b[0], uv_helm_b[1], uv_helm_b[2], uv_helm_b[1] + 1], "texture": 0}
    hb_faces["down"] = {"uv": [uv_helm_b[0], uv_helm_b[3] - 1, uv_helm_b[2], uv_helm_b[3]], "texture": 0}
    m.cube("head", "helm_back_plate", [-4.1, 25.2, 3.2], [4.1, 33.1, 4.2], hb_faces)
    # Sculpted vertical rear armor ridge + subtle cyan spine accent
    m.box("head", "helm_rear_ridge", [-0.95, 26.2, 3.85], [0.95, 33.2, 4.7],
          ppu=ppu, ramp="charcoal", kind="plate", seed=36, omit_faces=("north",))
    m.box("head", "helm_rear_cyan", [-0.35, 27.0, 4.55], [0.35, 32.0, 4.82],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=4, omit_faces=("north",))
    # Flared rear nape guard rim
    m.box("head", "helm_nape_guard", [-4.2, 24.7, 2.9], [4.2, 26.3, 4.55],
          ppu=ppu, ramp="charcoal", kind="plate", origin=(0, 26.1, 3.2), rotation=(-14, 0, 0), seed=38, omit_faces=("north",))
    m.box("head", "visor_h", [-2.4, 29.2, -4.02], [2.4, 30.1, -3.72],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=15)
    m.box("head", "visor_v", [-0.5, 26.8, -4.02], [0.5, 31.1, -3.72],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=15)
    m.box("head", "helm_brow", [-4.3, 31.1, -4.4], [4.3, 33.3, -1.5],
          ppu=ppu, ramp="charcoal", kind="plate", seed=35)
    m.box("head", "helm_crown_ridge", [-1.3, 32.6, -4.2], [1.3, 34.8, 4.2],
          ppu=ppu, ramp="armor", kind="plate", seed=37)
    # Sleek tapered sweeping crest (~8.5u high, zero puffy rounded blob!)
    m.plane("head", "plume_dorsal", [0.0, 33.4, -3.0], [0.0, 42.6, 8.8], uv_plume_side,
            axis="x", origin=(0, 34.0, 0.0), rotation=(-6, 0, 0))
    m.plane("head", "plume_flank_l", [0.65, 33.2, -2.0], [0.65, 41.2, 7.6], uv_plume_side,
            axis="x", origin=(0.65, 34.0, 0.0), rotation=(-10, 0, -10))
    m.plane("head", "plume_flank_r", [-0.65, 33.2, -2.0], [-0.65, 41.2, 7.6], uv_plume_side,
            axis="x", origin=(-0.65, 34.0, 0.0), rotation=(-10, 0, 10))
    m.plane("head", "plume_rear_cross", [-3.0, 33.2, 2.4], [3.0, 40.4, 2.4], uv_plume_rear,
            axis="z", origin=(0, 33.8, 2.4), rotation=(-16, 0, 0))

    # ---- Layered 2-Tier Pauldrons (disciplined thin outer cyan rim on upper tier ONLY!) ----
    uv_pin = atlas.paint_box([4.0, 3.6, 7.2], ppu=ppu, ramp="armor", kind="plate",
                             trim_map={"up": (True, False, False)}, seed=41)
    uv_pout = atlas.paint_box([3.7, 3.2, 7.8], ppu=ppu, ramp="charcoal", kind="plate", seed=46)
    for side, sgn in (("l", 1), ("r", -1)):
        pg = f"pauldron_{side}"
        x_in, x_out = sgn * 5.0, sgn * 9.0
        lo_x, hi_x = min(x_in, x_out), max(x_in, x_out)
        m.cube(pg, f"pauldron_in_{side}", [lo_x, 22.8, -3.6], [hi_x, 26.4, 3.6], uv_pin,
               origin=(sgn * 5.8, 24.4, 0), rotation=(0, 0, -sgn * 14))
        lo_x2, hi_x2 = min(sgn * 6.2, sgn * 9.9), max(sgn * 6.2, sgn * 9.9)
        m.cube(pg, f"pauldron_out_{side}", [lo_x2, 20.4, -3.9], [hi_x2, 23.6, 3.9], uv_pout,
               origin=(sgn * 6.6, 23.0, 0), rotation=(0, 0, -sgn * 26))

    # ---- Arms & Armored Gauntlets (minimalist cyan cuff trim ONLY — ZERO zebra arms!) ----
    uv_upper_arm = atlas.paint_box([3.2, 5.8, 3.6], ppu=ppu, ramp="charcoal", kind="armor", seed=51)
    uv_elbow = atlas.paint_box([3.6, 1.8, 4.0], ppu=ppu, ramp="armor", kind="plate", seed=53)
    uv_hand = atlas.paint_box([3.2, 1.8, 3.5], ppu=ppu, ramp="charcoal", kind="armor", seed=59)
    m.cube("arm_l", "upper_arm_l", [5.1, 17.6, -1.8], [8.3, 23.4, 1.8], uv_upper_arm)
    m.cube("arm_l", "elbow_l", [4.9, 17.0, -2.0], [8.5, 18.8, 2.0], uv_elbow)
    m.box("forearm_l", "gauntlet_l", [5.0, 12.8, -2.0], [8.6, 18.0, 2.0],
          ppu=ppu, ramp="armor", kind="plate", seed=56,
          trim_map={"north": (False, True, False)})
    m.cube("forearm_l", "hand_l", [5.2, 12.0, -2.1], [8.4, 13.8, 1.4], uv_hand)

    m.cube("arm_r", "upper_arm_r", [-8.3, 17.8, -1.8], [-5.1, 23.4, 1.8], uv_upper_arm)
    m.cube("arm_r", "elbow_r", [-8.8, 17.2, -2.2], [-5.2, 19.6, 1.8], uv_elbow)
    m.box("forearm_r", "gauntlet_r", [-9.0, 17.0, -4.2], [-5.6, 20.2, 0.2],
          ppu=ppu, ramp="armor", kind="plate", seed=54,
          trim_map={"north": (False, True, False)})
    m.cube("forearm_r", "hand_r", [-9.2, 17.2, -4.8], [-6.0, 20.0, -2.2], uv_hand)

    # ---- Long Dark Spear / Lance (offset 0.5u outward at sx=-7.9 to clear ribcage during spins!) ----
    sx, sy = -7.9, 18.6
    m.box("spear", "spear_shaft_back", [sx - 0.6, sy - 0.6, -3.2], [sx + 0.6, sy + 0.6, 11.5],
          ppu=ppu, ramp="charcoal", kind="plate", seed=61)
    m.box("spear", "spear_pommel", [sx - 1.0, sy - 1.0, 11.0], [sx + 1.0, sy + 1.0, 13.4],
          ppu=ppu, ramp="armor", kind="plate", seed=62)
    m.cube("spear", "spear_shaft_front", [sx - 0.6, sy - 0.6, -20.8], [sx + 0.6, sy + 0.6, -2.8], uv_shaft_front)
    m.box("spear", "spear_guard_collar", [sx - 1.8, sy - 1.6, -21.2], [sx + 1.8, sy + 1.6, -18.8],
          ppu=ppu, ramp="armor", kind="plate", seed=65,
          trim_map={"north": (True, True, False)})
    m.box("spear", "spear_guard_wing", [sx - 3.8, sy - 0.55, -20.6], [sx + 3.8, sy + 0.55, -19.2],
          ppu=ppu, ramp="charcoal", kind="plate", seed=66)
    m.box("spear", "spear_head_base", [sx - 1.45, sy - 0.72, -25.0], [sx + 1.45, sy + 0.72, -20.6],
          ppu=ppu, ramp="armor", kind="plate", seed=68)
    m.cube("spear", "spear_head_mid", [sx - 0.95, sy - 0.48, -31.8], [sx + 0.95, sy + 0.48, -24.4],
           paint_spear_core_box(atlas, [1.9, 0.96, 7.4], ppu=ppu, bright=False), light_emission=4)
    m.cube("spear", "spear_head_tip", [sx - 0.42, sy - 0.28, -36.6], [sx + 0.42, sy + 0.28, -31.2],
           paint_spear_core_box(atlas, [0.84, 0.56, 5.4], ppu=ppu, bright=True), light_emission=4)
    u0, v0, u1, v1 = uv_spear_tip
    tip_h_faces = {fn: dict(NULL_FACE) for fn in FACES}
    tip_h_faces["up"] = {"uv": [u0, v1, u1, v0], "texture": 0}
    tip_h_faces["down"] = {"uv": [u0, v0, u1, v1], "texture": 0}
    m.cube("spear", "spear_blade_h", [sx - 3.4, sy, -38.8], [sx + 3.4, sy, -22.2],
           tip_h_faces, light_emission=4)
    tip_v_faces = {fn: dict(NULL_FACE) for fn in FACES}
    tip_v_faces["east"] = {"uv": [u0, v0, u1, v1], "texture": 0, "rotation": 270}
    tip_v_faces["west"] = {"uv": [u0, v0, u1, v1], "texture": 0, "rotation": 90}
    m.cube("spear", "spear_blade_v", [sx, sy - 2.6, -37.8], [sx, sy + 2.6, -22.4],
           tip_v_faces, light_emission=4)
    ub0, vb0, ub1, vb1 = uv_spear_base
    base_h_faces = {fn: dict(NULL_FACE) for fn in FACES}
    base_h_faces["up"] = {"uv": [ub0, vb1, ub1, vb0], "texture": 0}
    base_h_faces["down"] = {"uv": [ub0, vb0, ub1, vb1], "texture": 0}
    m.cube("spear", "spear_blade_collar", [sx - 2.8, sy + 0.04, -26.0], [sx + 2.8, sy + 0.04, -20.8],
           base_h_faces, light_emission=3)

    # ---- Sleek Single Directional Crescent Slash VFX Plane (light_emission=3 so snow never washes out!) ----
    slash_faces = {fn: dict(NULL_FACE) for fn in FACES}
    su0, sv0, su1, sv1 = uv_slash
    slash_faces["up"] = {"uv": [su0, sv0, su1, sv1], "texture": 0}
    slash_faces["down"] = {"uv": [su0, sv1, su1, sv0], "texture": 0}
    # Base size: 0.40 x 0.24 tucked INSIDE chest_plate at (0, 18.6, 0.0) -> ZERO floating pixel in top view!
    m.cube("vfx_slash_arc", "vfx_slash_plane", [-0.20, 18.6, -0.12], [0.20, 18.6, 0.12],
           slash_faces, light_emission=3)

    # ---- Animations (20 TPS snapped) ----
    m.animation("idle_loop", 1.20, "loop", {
        "torso": {
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.30, (0, -0.35, 0), "catmullrom"),
                         (0.60, (0, 0.15, 0), "catmullrom"), (0.90, (0, -0.20, 0), "catmullrom"),
                         (1.20, (0, 0, 0), "catmullrom")],
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.60, (-2.5, 2.0, 0), "catmullrom"),
                         (1.20, (0, 0, 0), "catmullrom")],
        },
        "head": {
            "rotation": [(0.0, (2, 0, 0), "catmullrom"), (0.60, (-2, -2, 0), "catmullrom"),
                         (1.20, (2, 0, 0), "catmullrom")],
        },
        "arm_r": {
            "rotation": [(0.0, (6, 0, -4), "catmullrom"), (0.60, (10, -3, -6), "catmullrom"),
                         (1.20, (6, 0, -4), "catmullrom")],
        },
        "spear": {
            "rotation": [(0.0, (-6, 0, 0), "catmullrom"), (0.60, (-10, 0, 0), "catmullrom"),
                         (1.20, (-6, 0, 0), "catmullrom")],
        },
        "arm_l": {
            "rotation": [(0.0, (6, 0, 6), "catmullrom"), (0.60, (2, 0, 9), "catmullrom"),
                         (1.20, (6, 0, 6), "catmullrom")],
        },
        "cloak": {
            "rotation": [(0.0, (-2, 0, 0), "catmullrom"), (0.35, (-6, 0, 1.5), "catmullrom"),
                         (0.75, (-4, 0, -1.5), "catmullrom"), (1.20, (-2, 0, 0), "catmullrom")],
        },
        "cloak_lower": {
            "rotation": [(0.0, (-3, 0, 0), "catmullrom"), (0.45, (-7, 0, 2), "catmullrom"),
                         (0.85, (-4, 0, -2), "catmullrom"), (1.20, (-3, 0, 0), "catmullrom")],
        },
        "vfx_slash_arc": {
            "scale": [(0.0, (0.001, 0.001, 0.001), "step"), (1.20, (0.001, 0.001, 0.001), "step")],
        },
    })

    # combo_slash (1.70s / 34 ticks): lunge -> Slash 1 (t6) -> Slash 2 (t14) -> 360 spin (t22-t27) -> recovery
    m.animation("combo_slash", 1.70, "once", {
        "root": {
            "position": [
                (0.00, (0, 0.0, 0), "catmullrom"),
                (0.15, (0, 1.1, -1.2), "catmullrom"),
                (0.30, (0, 1.3, -2.5), "linear"),
                (0.55, (0, 1.2, -2.2), "catmullrom"),
                (0.70, (0, 1.3, -3.2), "linear"),
                (0.90, (0, 1.1, -2.6), "catmullrom"),
                (1.05, (0, 1.6, -2.8), "linear"),
                (1.20, (0, 1.7, -2.8), "linear"),
                (1.35, (0, 1.3, -2.6), "linear"),
                (1.50, (0, 0.5, -1.0), "catmullrom"),
                (1.70, (0, 0.0, 0.0), "catmullrom"),
            ],
            "rotation": [
                (0.00, (0, 0, 0), "linear"),
                (0.95, (0, 0, 0), "linear"),
                (1.10, (0, -120, 0), "linear"),
                (1.20, (0, -240, 0), "linear"),
                (1.35, (0, -360, 0), "linear"),
                (1.70, (0, -360, 0), "linear"),
            ],
        },
        "torso": {
            "position": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (0, -0.7, 0), "catmullrom"),
                (0.30, (0, -0.9, 0), "linear"),
                (0.55, (0, -0.6, 0), "catmullrom"),
                (0.70, (0, -0.9, 0), "linear"),
                (0.95, (0, -0.4, 0), "catmullrom"),
                (1.35, (0, -0.5, 0), "catmullrom"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.20, (-8, 36, -4), "catmullrom"),
                (0.30, (-12, -34, 4), "linear"),
                (0.40, (-10, -40, 4), "catmullrom"),
                (0.55, (-6, -44, 5), "catmullrom"),
                (0.70, (-12, 38, -5), "linear"),
                (0.85, (-8, 30, -3), "catmullrom"),
                (0.95, (-10, 10, 0), "catmullrom"),
                (1.35, (-12, -8, 0), "linear"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "head": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.20, (6, -24, 0), "catmullrom"),
                (0.30, (10, 26, 0), "linear"),
                (0.55, (6, 28, 0), "catmullrom"),
                (0.70, (10, -26, 0), "linear"),
                (1.00, (8, 0, 0), "catmullrom"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "arm_r": {
            "rotation": [
                (0.00, (6, 0, -4), "catmullrom"),
                (0.20, (24, 40, -18), "catmullrom"),
                (0.30, (20, -44, -10), "linear"),
                (0.40, (16, -50, -8), "catmullrom"),
                (0.55, (24, -50, -8), "catmullrom"),
                (0.70, (20, 44, -18), "linear"),
                (0.85, (18, 32, -14), "catmullrom"),
                (0.95, (14, -8, -12), "catmullrom"),
                (1.35, (14, -12, -12), "linear"),
                (1.55, (8, 0, -8), "catmullrom"),
                (1.70, (6, 0, -4), "catmullrom"),
            ],
        },
        "spear": {
            "rotation": [
                (0.00, (-6, 0, 0), "catmullrom"),
                (0.20, (-16, 0, 0), "catmullrom"),
                (0.30, (-10, 0, 0), "linear"),
                (0.40, (-8, 0, 0), "catmullrom"),
                (0.55, (-16, 0, 0), "catmullrom"),
                (0.70, (-10, 0, 0), "linear"),
                (0.95, (-6, 0, 0), "catmullrom"),
                (1.35, (-6, 0, 0), "linear"),
                (1.70, (-6, 0, 0), "catmullrom"),
            ],
        },
        "arm_l": {
            # Off-hand braced cleanly across chest toward spear shaft (zero loose floating arm at 0.30s!)
            "rotation": [
                (0.00, (6, 0, 8), "catmullrom"),
                (0.20, (28, 18, -12), "catmullrom"),
                (0.30, (44, 34, -22), "linear"),
                (0.40, (40, 32, -20), "catmullrom"),
                (0.55, (36, 26, -16), "catmullrom"),
                (0.70, (26, 20, -14), "linear"),
                (1.00, (34, 24, -18), "catmullrom"),
                (1.35, (32, 22, -16), "linear"),
                (1.70, (6, 0, 8), "catmullrom"),
            ],
        },
        "forearm_l": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.20, (32, 22, -10), "catmullrom"),
                (0.30, (48, 36, -14), "linear"),
                (0.55, (42, 30, -12), "catmullrom"),
                (0.70, (36, 26, -10), "linear"),
                (1.00, (44, 28, -12), "catmullrom"),
                (1.35, (40, 26, -12), "linear"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "pauldron_r": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.20, (12, 0, -14), "catmullrom"),
                (0.30, (10, 0, -8), "linear"),
                (0.70, (10, 0, -12), "linear"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "pauldron_l": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.30, (6, 0, 8), "catmullrom"),
                (0.70, (-6, 0, 12), "catmullrom"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "leg_l": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (18, 0, 4), "catmullrom"),
                (0.30, (22, 0, 4), "linear"),
                (0.55, (-14, 0, 6), "catmullrom"),
                (0.70, (24, 0, 5), "linear"),
                (0.95, (14, 0, 6), "catmullrom"),
                (1.35, (10, 0, 4), "linear"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "leg_r": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (-16, 0, -4), "catmullrom"),
                (0.30, (-20, 0, -4), "linear"),
                (0.55, (16, 0, -5), "catmullrom"),
                (0.70, (-20, 0, -5), "linear"),
                (0.95, (-12, 0, -6), "catmullrom"),
                (1.35, (-10, 0, -4), "linear"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "cloak": {
            # Natural downward billowing drape (mild -6..-10 deg flare, ZERO plank shelf!)
            "rotation": [
                (0.00, (-2, 0, 0), "catmullrom"),
                (0.20, (-5, 0, -4), "catmullrom"),
                (0.30, (-8, 0, 5), "linear"),
                (0.55, (-6, 0, 6), "catmullrom"),
                (0.70, (-8, 0, -5), "linear"),
                (1.05, (-9, 0, 4), "linear"),
                (1.35, (-10, 0, 4), "linear"),
                (1.55, (-4, 0, 0), "catmullrom"),
                (1.70, (-2, 0, 0), "catmullrom"),
            ],
        },
        "cloak_lower": {
            "rotation": [
                (0.00, (-3, 0, 0), "catmullrom"),
                (0.25, (-6, 0, -5), "catmullrom"),
                (0.35, (-8, 0, 6), "linear"),
                (0.60, (-6, 0, 7), "catmullrom"),
                (0.75, (-8, 0, -6), "linear"),
                (1.10, (-8, 0, 5), "linear"),
                (1.40, (-9, 0, 5), "linear"),
                (1.60, (-4, 0, 0), "catmullrom"),
                (1.70, (-3, 0, 0), "catmullrom"),
            ],
        },
        "tasset_f": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.30, (14, 0, 0), "linear"),
                (0.70, (16, 0, 0), "linear"),
                (1.20, (18, 0, 0), "linear"),
                (1.70, (0, 0, 0), "catmullrom"),
            ],
        },
        "vfx_slash_arc": {
            # Rest pivot is (0, 18.6, 0.0) inside chest_plate -> all active position.z shifted by -14.0!
            # Softened whip onset at 0.20s -> sweeping peak 0.25s-0.35s -> fade 0.40s.
            "scale": [
                (0.00, (0.001, 0.001, 0.001), "step"),
                (0.20, (28.0, 1.0, 22.0), "linear"),
                (0.25, (74.0, 1.0, 58.0), "linear"),
                (0.30, (98.0, 1.0, 86.0), "linear"),
                (0.35, (108.0, 1.0, 96.0), "linear"),
                (0.40, (68.0, 1.0, 52.0), "linear"),
                (0.45, (0.001, 0.001, 0.001), "step"),
                (0.65, (92.0, 1.0, 86.0), "linear"),
                (0.70, (116.0, 1.0, 112.0), "linear"),
                (0.75, (112.0, 1.0, 108.0), "linear"),
                (0.80, (78.0, 1.0, 68.0), "linear"),
                (0.85, (0.001, 0.001, 0.001), "step"),
                (1.10, (118.0, 1.0, 102.0), "linear"),
                (1.15, (124.0, 1.0, 108.0), "linear"),
                (1.20, (130.0, 1.0, 112.0), "linear"),
                (1.25, (126.0, 1.0, 110.0), "linear"),
                (1.30, (118.0, 1.0, 104.0), "linear"),
                (1.35, (102.0, 1.0, 88.0), "linear"),
                (1.40, (0.001, 0.001, 0.001), "step"),
                (1.70, (0.001, 0.001, 0.001), "step"),
            ],
            "position": [
                (0.00, (0, 0, 0), "step"),
                (0.20, (-21.0, 10.6, -21.5), "linear"),
                (0.25, (-2.0, 4.8, -25.0), "linear"),
                (0.30, (2.0, 3.0, -24.0), "linear"),
                (0.40, (3.5, 2.2, -23.5), "linear"),
                (0.45, (0, 0, 0), "step"),
                (0.65, (-6.0, 7.6, -24.0), "linear"),
                (0.70, (-11.0, 11.2, -22.5), "linear"),
                (0.75, (-12.0, 11.6, -21.5), "linear"),
                (0.80, (-11.0, 10.6, -22.5), "linear"),
                (0.85, (0, 0, 0), "step"),
                (1.10, (-1.0, 3.3, -25.5), "linear"),
                (1.15, (-1.0, 3.3, -25.5), "linear"),
                (1.20, (-1.0, 3.3, -25.5), "linear"),
                (1.25, (-1.0, 3.3, -25.5), "linear"),
                (1.30, (-1.0, 3.3, -25.5), "linear"),
                (1.35, (-1.0, 3.3, -25.5), "linear"),
                (1.40, (0, 0, 0), "step"),
            ],
            "rotation": [
                (0.00, (0, 0, 0), "step"),
                (0.20, (12, 48, -14), "linear"),
                (0.25, (6, 26, -8), "linear"),
                (0.30, (4, -8, -4), "linear"),
                (0.40, (4, -26, 0), "linear"),
                (0.45, (0, 0, 0), "step"),
                (0.65, (8, -12, -6), "linear"),
                (0.70, (14, 24, -18), "linear"),
                (0.75, (14, 30, -18), "linear"),
                (0.80, (10, 24, -14), "linear"),
                (0.85, (0, 0, 0), "step"),
                (1.10, (0, -24, 0), "linear"),
                (1.15, (0, -10, 0), "linear"),
                (1.20, (0, 4, 0), "linear"),
                (1.25, (0, 16, 0), "linear"),
                (1.30, (0, 26, 0), "linear"),
                (1.35, (0, 36, 0), "linear"),
                (1.40, (0, 0, 0), "step"),
            ],
        },
    })

    return m.save(copy_to_bm=True)


# ---------------------------------------------------------------------------
# 2. shadow_archer_fx (Archetype A Agile Hooded Archer, ~36.8u tall w/ horns, facing -Z)
# ---------------------------------------------------------------------------
def build_shadow_archer_fx() -> Path:
    atlas = PixelAtlas(128, 128)
    m = Model5("shadow_archer_fx", atlas, model_format="free")
    ppu = 1.0

    # Pre-paint specialty textures (lifted charcoal mid-tones for clean 360° readability!)
    uv_chest_f = paint_archer_chest_front(atlas, 8, 10)
    uv_hood_f = paint_archer_hood_front(atlas, 8, 8)
    uv_boot_f = paint_boot_bands(atlas, 4, 12)
    uv_cloak = paint_clean_cloak(atlas, 12, 16, lifted=True, lower=False)
    uv_cloak_side = paint_clean_cloak(atlas, 8, 12, flip_x=True, lifted=True, lower=True)
    uv_fletch = paint_smoke_fletch(atlas, 6, 6)

    # ---- Bones (ALL rest rotations = [0, 0, 0]) ----
    # Note: arm_bow is LEFT arm (+X=5.0) hanging straight down at rest so that in volley_3
    # rotating arm_bow.rot.x = +90° raises the bow STRAIGHT FORWARD (-Z) at shoulder height (y=21.4, z=-8.6),
    # and counter-rotating bow.rot.x = -90° stands the bow DEAD-UPRIGHT aiming directly downrange (-Z)!
    m.group("root", (0, 0, 0))
    m.group("torso", (0, 12.2, 0), "root")
    m.group("cloak", (0, 22.8, 3.2), "torso")
    m.group("quiver", (1.8, 20.2, 4.4), "torso")
    m.group("head", (0, 23.0, 0), "torso")
    m.group("pauldron_l", (4.5, 22.2, 0), "torso")
    m.group("pauldron_r", (-4.5, 22.2, 0), "torso")
    m.group("arm_bow", (5.0, 21.4, 0), "torso")
    m.group("bow", (5.0, 13.6, -1.8), "arm_bow")
    m.group("nocked_arrow", (5.0, 13.6, -1.8), "bow")
    m.group("arm_draw", (-5.0, 21.4, 0), "torso")
    m.group("forearm_draw", (-5.0, 17.6, 0), "arm_draw")
    m.group("leg_l", (2.2, 12.2, 0), "root")
    m.group("leg_r", (-2.2, 12.2, 0), "root")

    # ---- Agile Legs with Crisscross Cyan Boot Bands (grounded y=0.0, clear leg gap) ----
    uv_a_leg = atlas.paint_box([3.6, 12.4, 3.8], ppu=ppu, ramp="charcoal", kind="armor", seed=11)
    uv_a_leg["north"] = {"uv": uv_boot_f, "texture": 0}
    uv_a_boot = atlas.paint_box([3.8, 2.0, 4.6], ppu=ppu, ramp="charcoal", kind="plate", seed=15,
                                trim_map={"north": (False, True, False)})
    for side, sgn in (("l", 1), ("r", -1)):
        lg = f"leg_{side}"
        cx = sgn * 2.2
        m.cube(lg, f"leg_core_{side}", [cx - 1.8, 0.0, -1.9], [cx + 1.8, 12.4, 1.9], uv_a_leg)
        m.cube(lg, f"boot_toe_{side}", [cx - 1.9, 0.0, -2.7], [cx + 1.9, 2.0, 1.9], uv_a_boot)

    # ---- Agile Torso (lifted slate mid-tones so bow & chest separate cleanly!) ----
    chest_faces = paint_lifted_archer_box(atlas, [8.0, 10.6, 4.4], ppu=ppu, seed=18, kind="quiver")
    chest_faces["north"] = {"uv": uv_chest_f, "texture": 0}
    m.cube("torso", "chest_body", [-4.0, 12.2, -2.2], [4.0, 22.8, 2.2], chest_faces)
    m.box("torso", "belt_ring", [-4.3, 12.2, -2.4], [4.3, 13.8, 2.4],
          ppu=ppu, ramp="armor", kind="plate", seed=22)
    m.box("torso", "belt_clasp", [-0.9, 12.3, -2.7], [0.9, 13.7, -2.2],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=5)
    m.box("torso", "tabard_front", [-1.7, 8.6, -2.6], [1.7, 12.5, -2.1],
          ppu=ppu, ramp="armor", kind="cloth", origin=(0, 12.4, -2.2), rotation=(8, 0, 0),
          trim_map={"north": (False, True, False)})
    m.box("torso", "collar_cowl", [-4.4, 21.8, -2.8], [4.4, 23.8, 3.0],
          ppu=ppu, ramp="armor", kind="cloth", seed=24,
          trim_map={"north": (True, False, False)})
    m.box("torso", "cloak_yoke", [-4.0, 21.8, 2.0], [4.0, 23.2, 3.45],
          ppu=ppu, ramp="armor", kind="cloth", seed=25)

    # ---- Sleek Compact Pauldrons (disciplined top cyan rim only) ----
    uv_ap = atlas.paint_box([3.0, 2.6, 5.2], ppu=ppu, ramp="armor", kind="plate",
                            trim_map={"up": (True, False, False)}, seed=29)
    for side, sgn in (("l", 1), ("r", -1)):
        pg = f"pauldron_{side}"
        x0, x1 = min(sgn * 3.8, sgn * 6.8), max(sgn * 3.8, sgn * 6.8)
        m.cube(pg, f"pauldron_{side}_top", [x0, 20.6, -2.6], [x1, 23.2, 2.6], uv_ap,
               origin=(sgn * 4.6, 22.2, 0), rotation=(0, 0, -sgn * 16))

    # ---- Tattered Back Smoke Cloak (1.15u clear behind torso, lifted mid-tones!) ----
    m.plane("cloak", "cloak_main", [-5.4, 7.6, 3.35], [5.4, 23.0, 3.35], uv_cloak,
            axis="z", origin=(0, 23.0, 3.35), rotation=(-6, 0, 0))
    m.plane("cloak", "cloak_wisp_l", [0.8, 9.8, 3.75], [5.8, 22.6, 3.75], uv_cloak_side,
            axis="z", origin=(3.0, 22.6, 3.75), rotation=(-8, -8, -4))
    m.plane("cloak", "cloak_wisp_r", [-5.8, 9.8, 3.75], [-0.8, 22.6, 3.75], uv_cloak_side,
            axis="z", origin=(-3.0, 22.6, 3.75), rotation=(-8, 8, 4), flip_back_u=True)

    # ---- Angled Quiver (lifted armor slate tone so back view reads crisply!) ----
    m.cube("quiver", "quiver_body", [0.6, 15.0, 3.6], [3.2, 22.8, 5.8],
           paint_lifted_archer_box(atlas, [2.6, 7.8, 2.2], ppu=ppu, seed=31, kind="quiver", trim_up=True),
           origin=(1.9, 19.6, 4.7), rotation=(-10, 0, -18))
    for i, (ox, oy, oz) in enumerate([(-0.5, 22.4, 4.3), (0.2, 22.8, 4.7), (0.9, 22.2, 5.0)]):
        m.box("quiver", f"quiver_shaft_{i}", [1.8 + ox - 0.2, oy, oz - 0.2], [1.8 + ox + 0.2, oy + 2.8, oz + 0.2],
              ppu=ppu, ramp="armor", kind="plate", origin=(1.9, 19.6, 4.7), rotation=(-10, 0, -18))
        m.plane("quiver", f"quiver_fletch_{i}", [1.8 + ox - 0.9, oy + 1.8, oz], [1.8 + ox + 0.9, oy + 3.6, oz],
                uv_fletch, axis="z", origin=(1.9, 19.6, 4.7), rotation=(-10, 0, -18), light_emission=4)

    # ---- Sculpted Tapered Hooded Cowl (trimmed brow lip, less square TV-box!) ----
    hood_faces = paint_lifted_archer_box(atlas, [6.6, 6.8, 6.8], ppu=ppu, seed=35, kind="cloth")
    hood_faces["north"] = {"uv": uv_hood_f, "texture": 0}
    m.cube("head", "hood_face_recess", [-3.3, 23.0, -3.5], [3.3, 29.8, 3.3], hood_faces)
    m.box("head", "eye_slit_l", [0.7, 26.0, -3.58], [2.2, 26.65, -3.35],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=14)
    m.box("head", "eye_slit_r", [-2.2, 26.0, -3.58], [-0.7, 26.65, -3.35],
          ppu=ppu, ramp="cyan", kind="glow", light_emission=14)
    m.cube("head", "hood_brow", [-3.85, 29.1, -4.35], [3.85, 30.65, 3.6],
           paint_lifted_archer_box(atlas, [7.7, 1.55, 7.95], ppu=ppu, seed=36, kind="cloth"),
           origin=(0, 30.0, 0.0), rotation=(-8, 0, 0))
    m.cube("head", "hood_crown_ridge", [-2.45, 30.2, -3.4], [2.45, 31.65, 3.8],
           paint_lifted_archer_box(atlas, [4.9, 1.45, 7.2], ppu=ppu, seed=37, kind="cloth"),
           origin=(0, 30.8, 0.0), rotation=(-12, 0, 0))
    m.cube("head", "hood_side_l", [3.05, 22.8, -4.0], [4.15, 29.8, 3.6],
           paint_lifted_archer_box(atlas, [1.1, 7.0, 7.6], ppu=ppu, seed=38, kind="cloth"),
           origin=(3.6, 26.4, 0.0), rotation=(0, -8, 0))
    m.cube("head", "hood_side_r", [-4.15, 22.8, -4.0], [-3.05, 29.8, 3.6],
           paint_lifted_archer_box(atlas, [1.1, 7.0, 7.6], ppu=ppu, seed=39, kind="cloth"),
           origin=(-3.6, 26.4, 0.0), rotation=(0, 8, 0))
    m.cube("head", "hood_back_slope", [-3.6, 23.4, 2.2], [3.6, 30.4, 5.0],
           paint_lifted_archer_box(atlas, [7.2, 7.0, 2.8], ppu=ppu, seed=40, kind="cloth"),
           origin=(0, 29.6, 2.8), rotation=(-16, 0, 0))
    m.cube("head", "hood_back_tip", [-2.2, 23.8, 4.3], [2.2, 28.2, 6.8],
           paint_lifted_archer_box(atlas, [4.4, 4.4, 2.5], ppu=ppu, seed=41, kind="cloth"),
           origin=(0, 27.6, 4.6), rotation=(-28, 0, 0))

    # ---- 2 Swept-Back 3-Segment Tapered 3D Voxel Horns (ZERO flat cardboard X-planes!) ----
    uv_horn_b1 = paint_lifted_archer_box(atlas, [2.1, 3.7, 2.2], ppu=ppu, seed=71, kind="quiver")
    uv_horn_b2 = paint_lifted_archer_box(atlas, [1.56, 3.45, 1.7], ppu=ppu, seed=75, kind="quiver")
    uv_horn_b3 = paint_spear_core_box(atlas, [0.96, 3.0, 1.04], ppu=ppu, bright=False)
    for side, sgn in (("l", 1), ("r", -1)):
        h1_o = (sgn * 3.3, 29.6, 0.6)
        h1_rot = (20.0, -sgn * 14.0, -sgn * 22.0)  # +X rotates UP toward +Z (swept backward!)
        h1_len = 3.2
        m.cube("head", f"horn_{side}_1",
               [h1_o[0] - 1.05, h1_o[1] - 0.5, h1_o[2] - 1.1],
               [h1_o[0] + 1.05, h1_o[1] + h1_len, h1_o[2] + 1.1],
               uv_horn_b1, origin=h1_o, rotation=h1_rot)
        dh1 = rot_xyz(0, h1_len - 0.65, 0, *h1_rot)
        h2_o = (h1_o[0] + dh1[0], h1_o[1] + dh1[1], h1_o[2] + dh1[2])
        h2_rot = (36.0, -sgn * 20.0, -sgn * 28.0)
        h2_len = 2.9
        m.cube("head", f"horn_{side}_2",
               [h2_o[0] - 0.78, h2_o[1] - 0.55, h2_o[2] - 0.85],
               [h2_o[0] + 0.78, h2_o[1] + h2_len, h2_o[2] + 0.85],
               uv_horn_b2, origin=h2_o, rotation=h2_rot)
        dh2 = rot_xyz(0, h2_len - 0.65, 0, *h2_rot)
        h3_o = (h2_o[0] + dh2[0], h2_o[1] + dh2[1], h2_o[2] + dh2[2])
        h3_rot = (48.0, -sgn * 24.0, -sgn * 28.0)
        h3_len = 2.5
        m.cube("head", f"horn_{side}_3",
               [h3_o[0] - 0.48, h3_o[1] - 0.5, h3_o[2] - 0.52],
               [h3_o[0] + 0.48, h3_o[1] + h3_len, h3_o[2] + 0.52],
               uv_horn_b3, origin=h3_o, rotation=h3_rot, light_emission=3)

    # ---- Arms (clean hanging arms at rest so +90° X raises BOTH squarely forward to shoulder height!) ----
    # Left bow arm (arm_bow, x=+5.0)
    m.box("arm_bow", "arm_l_upper", [3.6, 13.0, -1.6], [6.4, 22.0, 1.6],
          ppu=ppu, ramp="charcoal", kind="armor", seed=41)
    m.box("arm_bow", "bracer_l", [3.45, 13.4, -1.75], [6.55, 16.4, 1.75],
          ppu=ppu, ramp="armor", kind="plate", seed=45,
          trim_map={"north": (False, True, False)})

    # Right draw arm (2-part articulated: upper arm + forearm bending cleanly to pull bowstring!)
    m.box("arm_draw", "arm_r_upper", [-6.4, 17.4, -1.6], [-3.6, 22.0, 1.6],
          ppu=ppu, ramp="charcoal", kind="armor", seed=39)
    m.box("forearm_draw", "arm_r_fore", [-6.45, 13.0, -1.65], [-3.55, 17.8, 1.65],
          ppu=ppu, ramp="armor", kind="plate", seed=43,
          trim_map={"north": (False, True, False)})

    # ---- Curved Multi-Segment Dark Voxel Bow (attached cleanly at arm_bow hand: x=5.0, y=13.6, z=-1.8) ----
    bx, by, bz = 5.0, 13.6, -1.8
    m.box("bow", "bow_grip", [bx - 0.75, by - 2.1, bz - 0.85], [bx + 0.75, by + 2.1, bz + 0.85],
          ppu=ppu, ramp="charcoal", kind="plate", seed=51)

    u1_o = (bx, by + 1.7, bz)
    u1_len = 5.0
    m.box("bow", "bow_u1", [bx - 0.65, u1_o[1] - 0.4, bz - 0.7], [bx + 0.65, u1_o[1] + u1_len, bz + 0.7],
          ppu=ppu, ramp="armor", kind="plate", origin=u1_o, rotation=(22.5, 0, 0), seed=52)
    du1 = rot_xyz(0, u1_len - 0.6, 0, 22.5, 0, 0)
    u2_o = (u1_o[0] + du1[0], u1_o[1] + du1[1], u1_o[2] + du1[2])
    u2_len = 4.6
    m.box("bow", "bow_u2", [u2_o[0] - 0.55, u2_o[1] - 0.4, u2_o[2] - 0.6], [u2_o[0] + 0.55, u2_o[1] + u2_len, u2_o[2] + 0.6],
          ppu=ppu, ramp="armor", kind="plate", origin=u2_o, rotation=(38.0, 0, 0), seed=53)
    du2 = rot_xyz(0, u2_len - 0.4, 0, 38.0, 0, 0)
    u_tip = (u2_o[0] + du2[0], u2_o[1] + du2[1], u2_o[2] + du2[2])
    m.box("bow", "bow_tip_u", [u_tip[0] - 0.6, u_tip[1] - 0.4, u_tip[2] - 0.6], [u_tip[0] + 0.6, u_tip[1] + 1.6, u_tip[2] + 0.6],
          ppu=ppu, ramp="cyan", kind="glow", origin=u_tip, rotation=(48.0, 0, 0), light_emission=4)

    l1_o = (bx, by - 1.7, bz)
    m.box("bow", "bow_l1", [bx - 0.65, l1_o[1] - u1_len, bz - 0.7], [bx + 0.65, l1_o[1] + 0.4, bz + 0.7],
          ppu=ppu, ramp="armor", kind="plate", origin=l1_o, rotation=(-22.5, 0, 0), seed=54)
    dl1 = rot_xyz(0, -(u1_len - 0.6), 0, -22.5, 0, 0)
    l2_o = (l1_o[0] + dl1[0], l1_o[1] + dl1[1], l1_o[2] + dl1[2])
    m.box("bow", "bow_l2", [l2_o[0] - 0.55, l2_o[1] - u2_len, l2_o[2] - 0.6], [l2_o[0] + 0.55, l2_o[1] + 0.4, l2_o[2] + 0.6],
          ppu=ppu, ramp="armor", kind="plate", origin=l2_o, rotation=(-38.0, 0, 0), seed=55)
    dl2 = rot_xyz(0, -(u2_len - 0.4), 0, -38.0, 0, 0)
    l_tip = (l2_o[0] + dl2[0], l2_o[1] + dl2[1], l2_o[2] + dl2[2])
    m.box("bow", "bow_tip_l", [l_tip[0] - 0.6, l_tip[1] - 1.6, l_tip[2] - 0.6], [l_tip[0] + 0.6, l_tip[1] + 0.4, l_tip[2] + 0.6],
          ppu=ppu, ramp="cyan", kind="glow", origin=l_tip, rotation=(-48.0, 0, 0), light_emission=4)

    # Articulated 2-part bowstring (straight at rest; pulls into crisp taut V-notch during each draw!)
    sz = u_tip[2] + 0.25
    m.group("string_u", (u_tip[0], u_tip[1], sz), "bow")
    m.group("string_l", (l_tip[0], l_tip[1], sz), "bow")
    str_uv = paint_spear_core_box(atlas, [0.36, 9.0, 0.36], ppu=ppu, bright=False)
    m.cube("string_u", "bow_string_u", [u_tip[0] - 0.18, by - 0.1, sz - 0.18], [u_tip[0] + 0.18, u_tip[1] + 0.2, sz + 0.18],
           str_uv, light_emission=4)
    m.cube("string_l", "bow_string_l", [l_tip[0] - 0.18, l_tip[1] - 0.2, sz - 0.18], [l_tip[0] + 0.18, by + 0.1, sz + 0.18],
           str_uv, light_emission=4)

    # ---- Nocked Glowing Cyan Arrow (rest geometry tucked inside bow_grip at 0.05x; LONG 14.3u shaft when drawn!) ----
    s_rest = 0.05
    uv_ar_shaft = atlas.paint_box([0.5, 0.5, 14.3], ppu=ppu, ramp="charcoal", kind="plate", seed=61)
    uv_ar_head = paint_spear_core_box(atlas, [1.1, 1.1, 3.0], ppu=ppu, bright=True)
    uv_ar_tip = paint_spear_core_box(atlas, [0.56, 0.56, 1.6], ppu=ppu, bright=True)
    # Full shaft spans bz - 8.5 .. bz + 5.8 -> stretches cleanly from string nock past bow riser!
    m.cube("nocked_arrow", "arrow_shaft",
           [bx - 0.25 * s_rest, by - 0.25 * s_rest, bz - 8.5 * s_rest],
           [bx + 0.25 * s_rest, by + 0.25 * s_rest, bz + 5.8 * s_rest], uv_ar_shaft)
    m.cube("nocked_arrow", "arrow_head",
           [bx - 0.55 * s_rest, by - 0.55 * s_rest, bz - 11.1 * s_rest],
           [bx + 0.55 * s_rest, by + 0.55 * s_rest, bz - 8.1 * s_rest], uv_ar_head, light_emission=4)
    m.cube("nocked_arrow", "arrow_head_tip",
           [bx - 0.28 * s_rest, by - 0.28 * s_rest, bz - 12.3 * s_rest],
           [bx + 0.28 * s_rest, by + 0.28 * s_rest, bz - 10.7 * s_rest], uv_ar_tip, light_emission=4)
    m.plane("nocked_arrow", "arrow_fletch_h",
            [bx - 1.2 * s_rest, by, bz + 3.2 * s_rest],
            [bx + 1.2 * s_rest, by, bz + 6.0 * s_rest], uv_fletch, axis="y", light_emission=4)
    m.plane("nocked_arrow", "arrow_fletch_v",
            [bx, by - 1.2 * s_rest, bz + 3.2 * s_rest],
            [bx, by + 1.2 * s_rest, bz + 6.0 * s_rest], uv_fletch, axis="x", light_emission=4)

    # ---- Animations (20 TPS snapped) ----
    # idle_loop: poised ready stance with bow angled slightly forward (+30° X, counter-rot bow -30° X)
    m.animation("idle_loop", 1.20, "loop", {
        "torso": {
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.30, (0, -0.3, 0), "catmullrom"),
                         (0.60, (0, 0.2, 0), "catmullrom"), (0.90, (0, -0.2, 0), "catmullrom"),
                         (1.20, (0, 0, 0), "catmullrom")],
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.60, (-2, -3, 0), "catmullrom"),
                         (1.20, (0, 0, 0), "catmullrom")],
        },
        "head": {
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.60, (-2, 4, 0), "catmullrom"),
                         (1.20, (0, 0, 0), "catmullrom")],
        },
        "arm_bow": {
            "rotation": [(0.0, (32, 0, 6), "catmullrom"), (0.60, (36, 0, 8), "catmullrom"),
                         (1.20, (32, 0, 6), "catmullrom")],
        },
        "bow": {
            "rotation": [(0.0, (-32, 0, 0), "catmullrom"), (0.60, (-36, 0, 0), "catmullrom"),
                         (1.20, (-32, 0, 0), "catmullrom")],
        },
        "arm_draw": {
            "rotation": [(0.0, (12, 0, -6), "catmullrom"), (0.60, (8, 0, -9), "catmullrom"),
                         (1.20, (12, 0, -6), "catmullrom")],
        },
        "forearm_draw": {
            "rotation": [(0.0, (16, 0, 0), "catmullrom"), (0.60, (20, 0, 0), "catmullrom"),
                         (1.20, (16, 0, 0), "catmullrom")],
        },
        "cloak": {
            "rotation": [(0.0, (-4, 0, 0), "catmullrom"), (0.35, (-12, 0, 3), "catmullrom"),
                         (0.75, (-7, 0, -3), "catmullrom"), (1.20, (-4, 0, 0), "catmullrom")],
        },
        "nocked_arrow": {
            "scale": [(0.0, (0.001, 0.001, 0.001), "step"), (1.20, (0.001, 0.001, 0.001), "step")],
        },
    })

    # Compute exact bowstring V-notch angles & lengths for 3 crisp draws
    half_str = max(1.0, u_tip[1] - by)
    def _str_pose(pull_z: float):
        ang = math.degrees(math.atan2(pull_z, half_str))
        scl_y = math.sqrt(half_str * half_str + pull_z * pull_z) / half_str
        return ang, scl_y
    a1, s1 = _str_pose(4.4)
    a2, s2 = _str_pose(4.8)
    a3, s3 = _str_pose(5.3)

    # volley_3 (1.60s / 32 ticks):
    # Grounded athletic stance (root upright rot=[0,0,0], ZERO falling-plank backward tilt!).
    # Lead bow arm extends clearly forward/outward (ry=-22..-28 -> clears chest & hood in open space!).
    # 3 distinct escalating shot beats across 0.15s-1.25s (snapped to 20 TPS = 0.05s):
    #   Cycle 1: 0.15s (nock) -> 0.25s (full draw V-string) -> 0.30s (release!) -> 0.35s (recoil)
    #   Cycle 2: 0.45s (re-nock) -> 0.60s (full draw V-string) -> 0.65s (release!) -> 0.70s (recoil)
    #   Cycle 3: 0.80s (re-nock) -> 0.90s (heaviest draw) -> 0.95s (release!) -> 1.05s (recoil) -> 1.55s settle
    m.animation("volley_3", 1.60, "once", {
        "root": {
            "position": [
                (0.00, (0, 0.0, 0), "catmullrom"),
                (0.05, (0, 0.28, 0), "catmullrom"),
                (0.15, (0, 0.62, 0), "catmullrom"),
                (0.30, (0, 0.68, 0.15), "linear"),
                (0.45, (0, 0.65, 0.10), "catmullrom"),
                (0.60, (0, 0.68, 0.15), "linear"),
                (0.65, (0, 0.72, 0.25), "linear"),
                (0.80, (0, 0.68, 0.20), "catmullrom"),
                (0.90, (0, 0.72, 0.25), "linear"),
                (0.95, (0, 0.75, 0.38), "linear"),
                (1.10, (0, 0.62, 0.18), "catmullrom"),
                (1.35, (0, 0.35, 0.04), "catmullrom"),
                (1.55, (0, 0.0, 0.0), "catmullrom"),
                (1.60, (0, 0.0, 0.0), "catmullrom"),
            ],
            "rotation": [
                (0.00, (0, 0, 0), "step"),
                (1.60, (0, 0, 0), "step"),
            ],
        },
        "torso": {
            "position": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (0, -0.35, 0), "catmullrom"),
                (0.25, (0, -0.45, 0.05), "linear"),
                (0.30, (0, -0.50, 0.20), "linear"),
                (0.45, (0, -0.38, 0.10), "catmullrom"),
                (0.60, (0, -0.50, 0.12), "linear"),
                (0.65, (0, -0.55, 0.28), "linear"),
                (0.80, (0, -0.40, 0.15), "catmullrom"),
                (0.90, (0, -0.55, 0.18), "linear"),
                (0.95, (0, -0.60, 0.35), "linear"),
                (1.25, (0, -0.20, 0), "catmullrom"),
                (1.55, (0, 0, 0), "catmullrom"),
                (1.60, (0, 0, 0), "catmullrom"),
            ],
            # Athletic upright/forward-lean sideways archer twist (NO backward falling-plank X tilt!)
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (-4, 14, 0), "catmullrom"),
                (0.25, (-5, 18, 0), "linear"),
                (0.30, (-1, 20, 0), "linear"),          # Brief recoil twist 1 (stays upright!)
                (0.35, (-3, 18, 0), "catmullrom"),
                (0.45, (-4, 15, 0), "catmullrom"),
                (0.60, (-6, 20, 0), "linear"),
                (0.65, (0, 22, 0), "linear"),           # Brief recoil twist 2
                (0.70, (-3, 20, 0), "catmullrom"),
                (0.80, (-4, 16, 0), "catmullrom"),
                (0.90, (-7, 22, 0), "linear"),
                (0.95, (1, 24, 0), "linear"),           # Brief recoil twist 3
                (1.05, (-2, 18, 0), "catmullrom"),
                (1.25, (-2, 8, 0), "catmullrom"),
                (1.55, (0, 0, 0), "catmullrom"),
                (1.60, (0, 0, 0), "catmullrom"),
            ],
        },
        "head": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (4, -14, 0), "catmullrom"),
                (0.95, (5, -22, 0), "catmullrom"),
                (1.25, (2, -8, 0), "catmullrom"),
                (1.55, (0, 0, 0), "catmullrom"),
                (1.60, (0, 0, 0), "catmullrom"),
            ],
        },
        "arm_bow": {
            # NEGATIVE ry (-22..-28) swings raised -Z bow arm OUTWARD (+X) clearly away from hood & chest!
            "rotation": [
                (0.00, (32, -8, 6), "catmullrom"),
                (0.15, (86, -22, 0), "catmullrom"),
                (0.25, (88, -24, 0), "linear"),
                (0.30, (96, -24, 0), "linear"),         # Recoil kick 1
                (0.35, (90, -24, 0), "catmullrom"),
                (0.45, (86, -24, 0), "catmullrom"),
                (0.60, (88, -26, 0), "linear"),
                (0.65, (98, -26, 0), "linear"),         # Recoil kick 2
                (0.70, (90, -26, 0), "catmullrom"),
                (0.80, (86, -26, 0), "catmullrom"),
                (0.90, (90, -28, 0), "linear"),
                (0.95, (102, -28, 0), "linear"),        # Recoil kick 3
                (1.05, (92, -26, 0), "catmullrom"),
                (1.25, (60, -14, 2), "catmullrom"),
                (1.55, (32, -8, 6), "catmullrom"),
                (1.60, (32, -8, 6), "catmullrom"),
            ],
        },
        "bow": {
            "rotation": [
                (0.00, (-32, 0, 0), "catmullrom"),
                (0.15, (-86, 6, 0), "catmullrom"),
                (0.25, (-88, 6, 0), "linear"),
                (0.30, (-76, 6, 0), "linear"),
                (0.35, (-84, 6, 0), "catmullrom"),
                (0.45, (-86, 6, 0), "catmullrom"),
                (0.60, (-88, 6, 0), "linear"),
                (0.65, (-74, 6, 0), "linear"),
                (0.70, (-82, 6, 0), "catmullrom"),
                (0.80, (-86, 6, 0), "catmullrom"),
                (0.90, (-90, 6, 0), "linear"),
                (0.95, (-70, 6, 0), "linear"),
                (1.05, (-82, 6, 0), "catmullrom"),
                (1.25, (-60, 2, 0), "catmullrom"),
                (1.55, (-32, 0, 0), "catmullrom"),
                (1.60, (-32, 0, 0), "catmullrom"),
            ],
        },
        "string_u": {
            "rotation": [
                (0.00, (0, 0, 0), "step"),
                (0.15, (0, 0, 0), "linear"),
                (0.25, (-a1, 0, 0), "linear"),
                (0.30, (4, 0, 0), "step"),
                (0.35, (-3, 0, 0), "linear"),
                (0.45, (0, 0, 0), "linear"),
                (0.60, (-a2, 0, 0), "linear"),
                (0.65, (5, 0, 0), "step"),
                (0.70, (-3, 0, 0), "linear"),
                (0.80, (0, 0, 0), "linear"),
                (0.90, (-a3, 0, 0), "linear"),
                (0.95, (6, 0, 0), "step"),
                (1.05, (0, 0, 0), "linear"),
                (1.60, (0, 0, 0), "step"),
            ],
            "scale": [
                (0.00, (1, 1, 1), "step"),
                (0.15, (1, 1, 1), "linear"),
                (0.25, (1, s1, 1), "linear"),
                (0.30, (1, 1, 1), "step"),
                (0.45, (1, 1, 1), "linear"),
                (0.60, (1, s2, 1), "linear"),
                (0.65, (1, 1, 1), "step"),
                (0.80, (1, 1, 1), "linear"),
                (0.90, (1, s3, 1), "linear"),
                (0.95, (1, 1, 1), "step"),
                (1.60, (1, 1, 1), "step"),
            ],
        },
        "string_l": {
            "rotation": [
                (0.00, (0, 0, 0), "step"),
                (0.15, (0, 0, 0), "linear"),
                (0.25, (a1, 0, 0), "linear"),
                (0.30, (-4, 0, 0), "step"),
                (0.35, (3, 0, 0), "linear"),
                (0.45, (0, 0, 0), "linear"),
                (0.60, (a2, 0, 0), "linear"),
                (0.65, (-5, 0, 0), "step"),
                (0.70, (3, 0, 0), "linear"),
                (0.80, (0, 0, 0), "linear"),
                (0.90, (a3, 0, 0), "linear"),
                (0.95, (-6, 0, 0), "step"),
                (1.05, (0, 0, 0), "linear"),
                (1.60, (0, 0, 0), "step"),
            ],
            "scale": [
                (0.00, (1, 1, 1), "step"),
                (0.15, (1, 1, 1), "linear"),
                (0.25, (1, s1, 1), "linear"),
                (0.30, (1, 1, 1), "step"),
                (0.45, (1, 1, 1), "linear"),
                (0.60, (1, s2, 1), "linear"),
                (0.65, (1, 1, 1), "step"),
                (0.80, (1, 1, 1), "linear"),
                (0.90, (1, s3, 1), "linear"),
                (0.95, (1, 1, 1), "step"),
                (1.60, (1, 1, 1), "step"),
            ],
        },
        "arm_draw": {
            "position": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (0, 0, -0.5), "linear"),
                (0.25, (0, 0.2, 3.2), "linear"),
                (0.30, (0, 0.0, 0.0), "linear"),
                (0.45, (0, 0, -0.5), "linear"),
                (0.60, (0, 0.3, 3.5), "linear"),
                (0.65, (0, 0.0, -0.2), "linear"),
                (0.80, (0, 0, -0.5), "linear"),
                (0.90, (0, 0.4, 3.8), "linear"),
                (0.95, (0, 0.0, -0.3), "linear"),
                (1.25, (0, 0, 0), "catmullrom"),
                (1.55, (0, 0, 0), "catmullrom"),
                (1.60, (0, 0, 0), "catmullrom"),
            ],
            "rotation": [
                (0.00, (12, 0, -6), "catmullrom"),
                (0.15, (92, -32, 6), "linear"),
                (0.25, (62, -14, -22), "linear"),
                (0.30, (86, -24, -4), "linear"),
                (0.35, (48, 12, -36), "catmullrom"),
                (0.45, (92, -32, 6), "linear"),
                (0.60, (58, -12, -26), "linear"),
                (0.65, (88, -26, -6), "linear"),
                (0.70, (44, 16, -40), "catmullrom"),
                (0.80, (92, -34, 6), "linear"),
                (0.90, (54, -10, -30), "linear"),
                (0.95, (90, -28, -8), "linear"),
                (1.05, (36, 20, -44), "catmullrom"),
                (1.25, (38, 0, -12), "catmullrom"),
                (1.55, (12, 0, -6), "catmullrom"),
                (1.60, (12, 0, -6), "catmullrom"),
            ],
        },
        "forearm_draw": {
            "rotation": [
                (0.00, (16, 0, 0), "catmullrom"),
                (0.15, (12, -16, 0), "linear"),
                (0.25, (66, -32, 0), "linear"),
                (0.30, (18, 0, 0), "linear"),
                (0.35, (28, 8, 0), "catmullrom"),
                (0.45, (12, -16, 0), "linear"),
                (0.60, (70, -34, 0), "linear"),
                (0.65, (16, 0, 0), "linear"),
                (0.70, (28, 10, 0), "catmullrom"),
                (0.80, (12, -16, 0), "linear"),
                (0.90, (74, -36, 0), "linear"),
                (0.95, (14, 0, 0), "linear"),
                (1.05, (24, 10, 0), "catmullrom"),
                (1.25, (18, 0, 0), "catmullrom"),
                (1.55, (16, 0, 0), "catmullrom"),
                (1.60, (16, 0, 0), "catmullrom"),
            ],
        },
        "nocked_arrow": {
            "scale": [
                (0.00, (0.001, 0.001, 0.001), "step"),
                (0.15, (20.0, 20.0, 20.0), "step"),
                (0.30, (0.001, 0.001, 0.001), "step"),
                (0.45, (20.0, 20.0, 20.0), "step"),
                (0.65, (0.001, 0.001, 0.001), "step"),
                (0.80, (20.0, 20.0, 20.0), "step"),
                (0.95, (0.001, 0.001, 0.001), "step"),
                (1.60, (0.001, 0.001, 0.001), "step"),
            ],
            "position": [
                (0.00, (0, 0, 0), "step"),
                (0.15, (0, 0, 0.0), "linear"),
                (0.25, (0, 0, 4.4), "linear"),
                (0.30, (0, 0, 0.0), "step"),
                (0.45, (0, 0, 0.0), "linear"),
                (0.60, (0, 0, 4.8), "linear"),
                (0.65, (0, 0, 0.0), "step"),
                (0.80, (0, 0, 0.0), "linear"),
                (0.90, (0, 0, 5.3), "linear"),
                (0.95, (0, 0, 0.0), "step"),
                (1.60, (0, 0, 0.0), "step"),
            ],
        },
        "leg_l": {
            # Stepped athletic forward brace (feet stay planted grounded near y=0!)
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (16, 0, 5), "catmullrom"),
                (0.95, (18, 0, 6), "catmullrom"),
                (1.55, (0, 0, 0), "catmullrom"),
                (1.60, (0, 0, 0), "catmullrom"),
            ],
        },
        "leg_r": {
            "rotation": [
                (0.00, (0, 0, 0), "catmullrom"),
                (0.15, (-14, 0, -5), "catmullrom"),
                (0.95, (-16, 0, -6), "catmullrom"),
                (1.55, (0, 0, 0), "catmullrom"),
                (1.60, (0, 0, 0), "catmullrom"),
            ],
        },
        "cloak": {
            "rotation": [
                (0.00, (-2, 0, 0), "catmullrom"),
                (0.25, (-8, 0, 0), "catmullrom"),
                (0.30, (-14, 0, 5), "linear"),
                (0.60, (-10, 0, 0), "catmullrom"),
                (0.65, (-16, 0, 6), "linear"),
                (0.90, (-12, 0, 0), "catmullrom"),
                (0.95, (-18, 0, 7), "linear"),
                (1.25, (-8, 0, 0), "catmullrom"),
                (1.55, (-2, 0, 0), "catmullrom"),
                (1.60, (-2, 0, 0), "catmullrom"),
            ],
        },
    })

    return m.save(copy_to_bm=True)


def main():
    p1 = build_shadow_knight_fx()
    p2 = build_shadow_archer_fx()
    print(f"Built: {p1}")
    print(f"Built: {p2}")


if __name__ == "__main__":
    main()
