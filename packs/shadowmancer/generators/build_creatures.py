#!/usr/bin/env python3
"""build_creatures.py — Group 3 Shadowmancer Creatures (clean-room Blockbench 5.0).

Gate 2 polish edition (aligned to saturated seafoam-cyan RAMPS in shadowmancer_kit.py):
  1. shadow_dragon_fx  (Archetype C grand winged dragon, 256x256 atlas, ppu=1, 79 cubes, 19 bones)
     - Dramatic bat-wing M/V arch in rest pose (+26 deg shoulder rise -> -8 deg mid -> -20 deg tip)
     - Extra-wide elbow/wrist membrane overlaps (zero split even in summon_roar 0.45s/0.65s!)
     - Smooth diagonal dragon scales (no cobblestone brick grid), dark bone elbow claw & claws
     - Recessed dark inner mouth + glowing seafoam-cyan throat/breath core, sleek flush fangs
     - Aerodynamic tucked trailing legs (-46/-54 deg X) in fly_loop + bold bob & S-wave
  2. shadow_spirit_fx  (Tapered floating shadow wolf/drake-wisp, 128x128 atlas, ppu=1, 34 cubes, 6 bones)
     - Lifted charcoal slate mid-tones (+18%) so front/back never crush into dark backgrounds
     - Vivid saturated seafoam-cyan eyes, dorsal spine tips, inner fin edge, jaw wisp & smoke-tail core fade
     - Shorter sloped wolf/drake snout (no crocodile!), sharper outward-flared swept wolf ear-horns
     - Stronger sinusoidal pitch S-wave propagating head -> torso -> tail_a -> tail_b in orbit_loop

Exports .bbmodel + PNG/_e.png into models/ and copies .bbmodel into BetterModel/models/.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from shadowmancer_kit import (
    FACES,
    NULL_FACE,
    RAMPS,
    Model5,
    PixelAtlas,
    hex_rgba,
    lerp_rgb,
    rot_xyz,
)

# Lifted spectral charcoal ramps (prevents ortho dark-crush while keeping 60-30-10 Charcoal Slate)
DRAGON_CHAR = [
    hex_rgba("#212937")[:3],
    hex_rgba("#313E52")[:3],
    hex_rgba("#465872")[:3],
    hex_rgba("#647A99")[:3],
]
DRAGON_ARMOR = [
    hex_rgba("#263042")[:3],
    hex_rgba("#37465D")[:3],
    hex_rgba("#4E627E")[:3],
    hex_rgba("#6F86A6")[:3],
]
SPIRIT_SLATE = [
    hex_rgba("#202838")[:3],
    hex_rgba("#303C52")[:3],
    hex_rgba("#465672")[:3],
    hex_rgba("#647896")[:3],
]
CYAN_RGB = [hex_rgba(c)[:3] for c in RAMPS["cyan"]]
CYAN_BRIGHT = lerp_rgb(CYAN_RGB[2], CYAN_RGB[3], 0.35)  # saturated seafoam-cyan, resists Lavapipe whiteout
CHAR_RGB = [hex_rgba(c)[:3] for c in RAMPS["charcoal"]]
ARMOR_RGB = [hex_rgba(c)[:3] for c in RAMPS["armor"]]
MEM_RGB = [hex_rgba(c)[:3] for c in RAMPS["membrane"]]
SMOKE_RGB = [hex_rgba(c)[:3] for c in RAMPS["smoke"]]
MOUTH_DARK = hex_rgba("#0E1218")[:3]
FANG_BONE = [
    hex_rgba("#3D4F60")[:3],
    hex_rgba("#587182")[:3],
    hex_rgba("#7699A2")[:3],
]


# ---------------------------------------------------------------------------
# UV-safe helpers for ultra-thin double-sided planes (anti-z-fight)
# ---------------------------------------------------------------------------
def add_plane_y_aligned(
    m: Model5,
    group: str,
    name: str,
    frm: Sequence[float],
    to: Sequence[float],
    uv: Sequence[int],
    origin: Sequence[float] | None = None,
    rotation: Sequence[float] = (0, 0, 0),
    light_emission: int = 0,
    thickness: float = 0.18,
) -> str:
    """Ultra-thin horizontal Y-axis plane (0.18u prevents co-planar up/down Z-fighting;
    4 thin edge faces hidden via texture=None). `down` face V-flipped to align top/bottom."""
    f = [float(v) for v in frm]
    t = [float(v) for v in to]
    f[1] -= thickness * 0.5
    t[1] = f[1] + thickness
    u0, v0, u1, v1 = [int(round(v)) for v in uv]
    faces = {fn: dict(NULL_FACE) for fn in FACES}
    faces["up"] = {"uv": [u0, v0, u1, v1], "texture": 0}
    faces["down"] = {"uv": [u0, v1, u1, v0], "texture": 0}
    return m.cube(group, name, f, t, faces, origin=origin, rotation=rotation, light_emission=light_emission)


def add_plane_x_swept(
    m: Model5,
    group: str,
    name: str,
    frm: Sequence[float],
    to: Sequence[float],
    uv_flipped_x: Sequence[int],
    origin: Sequence[float] | None = None,
    rotation: Sequence[float] = (0, 0, 0),
    light_emission: int = 0,
    thickness: float = 0.16,
) -> str:
    """Ultra-thin vertical YZ plane (0.16u anti-z-fight; 4 thin edges texture=None).
    Uses a pre-flip_x=True texture so both sides anchor base at -Z and sweep tip to +Z."""
    f = [float(v) for v in frm]
    t = [float(v) for v in to]
    f[0] -= thickness * 0.5
    t[0] = f[0] + thickness
    u0, v0, u1, v1 = [int(round(v)) for v in uv_flipped_x]
    faces = {fn: dict(NULL_FACE) for fn in FACES}
    faces["east"] = {"uv": [u0, v0, u1, v1], "texture": 0}
    faces["west"] = {"uv": [u1, v0, u0, v1], "texture": 0}
    return m.cube(group, name, f, t, faces, origin=origin, rotation=rotation, light_emission=light_emission)


# ---------------------------------------------------------------------------
# Gate 2 Material Painters (smooth organic scales, saturated seafoam-cyan, ZERO chalk white)
# ---------------------------------------------------------------------------
def _face_dims(size: Sequence[float], face: str) -> Tuple[float, float]:
    sx, sy, sz = abs(size[0]), abs(size[1]), abs(size[2])
    if face in ("north", "south"):
        return sx, sy
    if face in ("east", "west"):
        return sz, sy
    return sx, sz


def paint_organic_box(
    atlas: PixelAtlas,
    size: Sequence[float],
    ppu: float = 1.0,
    palette: Sequence[Tuple[int, int, int]] = CHAR_RGB,
    style: str = "dragon_scales",
    seed: int = 0,
    face_overrides: Optional[Dict[str, str]] = None,
) -> Dict[str, dict]:
    """Paints clean, organic dark-slate armor/scale plating without harsh brick-wall mortar
    or bright rectangular vent borders. Supports per-face overrides ('mouth', 'cyan_edge')."""
    out: Dict[str, dict] = {}
    for fi, fname in enumerate(FACES):
        fw, fh = _face_dims(size, fname)
        pw = max(1, int(round(fw * ppu)))
        ph = max(1, int(round(fh * ppu)))
        arr = np.zeros((ph, pw, 4), dtype=np.uint8)
        em = np.zeros((ph, pw), dtype=bool)
        ov = (face_overrides or {}).get(fname)

        for y in range(ph):
            ty = y / max(1, ph - 1)
            for x in range(pw):
                tx = x / max(1, pw - 1)
                if ov == "mouth":
                    # Deep recessed dark mouth cavity (#0E1218)
                    c = lerp_rgb(MOUTH_DARK, palette[0], min(1.0, (abs(tx - 0.5) * 1.2 + ty * 0.3) * 0.25))
                elif style == "dragon_scales":
                    # Smooth sweeping diagonal dragon plating (NO rectangular top/bottom frame border!)
                    diag = (x * 0.58 + y * 0.92 + seed * 0.7)
                    wave = math.sin(diag * 0.85)
                    cross = math.sin((x * 0.42 - y * 0.65 + seed * 1.3) * 0.75)
                    comb = wave * 0.72 + cross * 0.28
                    if comb > 0.52:
                        c = palette[2]
                    elif comb > 0.16:
                        c = lerp_rgb(palette[1], palette[2], 0.55)
                    elif comb < -0.56:
                        c = palette[0]
                    elif comb < -0.22:
                        c = lerp_rgb(palette[0], palette[1], 0.55)
                    else:
                        c = palette[1]
                elif style == "bone_plate":
                    # Smooth beveled dark slate ridge (NO bright rectangular vent border!)
                    band = math.sin((y * 1.05 + x * 0.42 + seed) * 0.85)
                    if band > 0.45:
                        c = lerp_rgb(palette[1], palette[2], 0.72)
                    elif band < -0.52:
                        c = lerp_rgb(palette[0], palette[1], 0.35)
                    else:
                        c = palette[1]
                elif style == "cyan_grad":
                    # Saturated deep-teal base -> rich seafoam-cyan tip (zero chalk white!)
                    t = 1.0 - ty  # brighter near top (y=0)
                    if t > 0.76:
                        c = CYAN_BRIGHT
                        em[y, x] = True
                    elif t > 0.44:
                        c = CYAN_RGB[2]
                        em[y, x] = True
                    elif t > 0.18:
                        c = CYAN_RGB[1]
                        em[y, x] = True
                    else:
                        c = CYAN_RGB[0]
                elif style == "throat_strip":
                    # Deep narrow saturated seafoam-cyan throat ember strip (zero whiteout!)
                    dx = abs(tx - 0.5) * 2.0
                    dy = abs(ty - 0.5) * 2.0
                    if max(dx, dy) > 0.72:
                        c = CYAN_RGB[0]
                    elif max(dx, dy) > 0.38:
                        c = CYAN_RGB[1]
                        em[y, x] = True
                    else:
                        c = CYAN_RGB[2]
                        em[y, x] = True
                elif style == "fang_bone":
                    # Cool charcoal-bone fang transitioning to subtle pale teal tip (no glowing white peg!)
                    t = 1.0 - ty
                    if t > 0.65:
                        c = FANG_BONE[2]
                    elif t > 0.32:
                        c = FANG_BONE[1]
                    else:
                        c = FANG_BONE[0]
                elif style == "cyan_bone":
                    # Dark charcoal-bone root transitioning smoothly into saturated seafoam-cyan tip
                    t = max(0.0, min(1.0, (1.0 - ty) * 0.65 + (1.0 - tx if fname == "north" else tx) * 0.35))
                    if t > 0.78:
                        c = CYAN_RGB[2]
                        em[y, x] = True
                    elif t > 0.50:
                        c = CYAN_RGB[1]
                    elif t > 0.25:
                        c = lerp_rgb(DRAGON_ARMOR[2], CYAN_RGB[0], 0.55)
                    else:
                        c = DRAGON_ARMOR[1]
                elif style == "eye_cyan":
                    # Saturated jewel seafoam-cyan eye (rich dark teal rim, crisp seafoam core, NO whiteout)
                    edge = min(x, y, pw - 1 - x, ph - 1 - y)
                    if edge == 0 and pw >= 3 and ph >= 2:
                        c = CYAN_RGB[0]
                    elif (x + y) % 2 == 0 or (pw <= 2):
                        c = CYAN_RGB[1]
                    else:
                        c = CYAN_RGB[2]
                    em[y, x] = True
                elif style == "fin_cyan_edge":
                    # Lifted slate wing-fin with thin glowing saturated seafoam-cyan trailing/top ridge
                    if ov == "cyan_top" and y == 0:
                        c = CYAN_RGB[2]
                        em[y, x] = True
                    elif ov == "cyan_edge" and (x == pw - 1):
                        c = CYAN_RGB[2]
                        em[y, x] = True
                    else:
                        diag = math.sin((x * 0.7 + y * 0.9 + seed) * 0.8)
                        c = palette[2] if diag > 0.45 else palette[0] if ty > 0.8 else palette[1]
                else:
                    c = palette[1]

                arr[y, x] = (*c, 255)
        out[fname] = {"uv": atlas.put_rgba(arr, em), "texture": 0}
    return out


def box_organic(
    m: Model5,
    group: str,
    name: str,
    frm: Sequence[float],
    to: Sequence[float],
    ppu: float = 1.0,
    palette: Sequence[Tuple[int, int, int]] = CHAR_RGB,
    style: str = "dragon_scales",
    origin: Sequence[float] | None = None,
    rotation: Sequence[float] = (0, 0, 0),
    light_emission: int = 0,
    seed: int = 0,
    face_overrides: Optional[Dict[str, str]] = None,
) -> str:
    size = [to[i] - frm[i] for i in range(3)]
    faces = paint_organic_box(
        m.atlas, size, ppu=ppu, palette=palette, style=style, seed=seed, face_overrides=face_overrides
    )
    return m.cube(group, name, frm, to, faces, origin=origin, rotation=rotation, light_emission=light_emission)


def paint_solid_bat_membrane(
    atlas: PixelAtlas,
    w: int,
    h: int,
    stage: str = "inner",
    flip_x: bool = False,
) -> List[int]:
    """Solid, pinhole-free 3-stage saturated seafoam-cyan bat membrane with crisp scallops & thick ribs."""
    w, h = max(8, int(w)), max(8, int(h))
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)

    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            if stage == "inner":
                scallop = 0.96 - 0.14 * math.sin(tx * math.pi)
                in_shape = ty <= scallop
                rib = (x <= 1) or (abs(tx - (0.56 + ty * 0.10)) < 0.075)
            elif stage == "mid":
                scallop = 0.96 - 0.15 * abs(math.sin(tx * math.pi * 2.0))
                in_shape = ty <= scallop
                rib = (x <= 1) or (x >= w - 2) or (abs(tx - (0.50 + ty * 0.08)) < 0.072)
            else:  # "tip"
                max_ty = max(0.0, (1.0 - tx) ** 0.88 * (0.96 - 0.12 * math.sin(tx * math.pi)))
                in_shape = ty <= max_ty
                rib = (x <= 1) or (ty > max_ty - 0.09 and max_ty > 0.10)
            if not in_shape:
                continue

            if rib or y <= 1:
                c = CHAR_RGB[2] if (y == 0 or (x <= 0 and ty < 0.5)) else CHAR_RGB[1] if ty < 0.55 else CHAR_RGB[0]
                arr[y, x] = (*c, 255)
            else:
                band = ty * 0.58 + (1.0 - abs(tx - 0.5)) * 0.42
                if band > 0.68:
                    c = MEM_RGB[3]
                    em[y, x] = True
                elif band > 0.40:
                    c = MEM_RGB[2]
                    em[y, x] = True
                elif band > 0.22:
                    c = MEM_RGB[1]
                else:
                    c = MEM_RGB[0]
                arr[y, x] = (*c, 255)

    if flip_x:
        arr = arr[:, ::-1, :].copy()
        em = em[:, ::-1].copy()
    return atlas.put_rgba(arr, em)


def paint_snout_with_nostrils_and_mouth(
    atlas: PixelAtlas,
    size: Sequence[float],
    ppu: float = 1.0,
    palette: Sequence[Tuple[int, int, int]] = CHAR_RGB,
    seed: int = 0,
) -> Dict[str, dict]:
    faces = paint_organic_box(
        atlas, size, ppu=ppu, palette=palette, style="dragon_scales", seed=seed,
        face_overrides={"down": "mouth"},
    )
    dark = (*MOUTH_DARK, 255)
    rim = (*palette[0], 255)

    u0, v0, u1, v1 = faces["north"]["uv"]
    pw, ph = u1 - u0, v1 - v0
    if pw >= 4 and ph >= 3:
        px = atlas.img.load()
        lx = u0 + max(1, pw // 4)
        rx = u1 - 1 - max(1, pw // 4)
        ny = v0 + max(0, ph // 3)
        px[lx, ny] = dark
        px[rx, ny] = dark
        if ph >= 5:
            px[lx, ny + 1] = rim
            px[rx, ny + 1] = rim

    uu0, uv0, uu1, uv1 = faces["up"]["uv"]
    upw, uph = uu1 - uu0, uv1 - uv0
    if upw >= 4 and uph >= 4:
        px = atlas.img.load()
        lx = uu0 + max(1, upw // 4)
        rx = uu1 - 1 - max(1, upw // 4)
        nz = uv0 + 1
        px[lx, nz] = dark
        px[rx, nz] = dark
    return faces


def paint_spirit_smoke_tail(atlas: PixelAtlas, w: int, h: int, horizontal: bool = False) -> List[int]:
    """S-curve alpha-cutout smoke tail with a saturated seafoam-cyan spectral core streak
    at the root fading gracefully into dark wispy smoke toward the tip."""
    w, h = max(8, int(w)), max(8, int(h))
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            if horizontal:
                # v0=-Z root -> v1=+Z wispy tip
                progress = ty
                center = 0.50 + 0.16 * math.sin(ty * math.pi * 2.0 - 0.35)
                half = max(0.06, 0.40 * ((1.0 - ty) ** 0.75))
                dist = abs(tx - center)
            else:
                # pre-flipped horizontally: tx=1 is root (-Z after flip_back_u), tx=0 is tip (+Z)
                progress = 1.0 - tx
                center = 0.50 + 0.18 * math.sin(progress * math.pi * 2.0 - 0.4)
                half = max(0.05, 0.38 * ((1.0 - progress) ** 0.78))
                dist = abs(ty - center)
            if dist <= half and progress <= 0.98:
                nd = dist / max(0.01, half)
                if progress < 0.62 and nd < (0.48 * (1.0 - progress * 0.8)):
                    c = CYAN_RGB[2] if progress < 0.25 else CYAN_RGB[1] if progress < 0.45 else CYAN_RGB[0]
                    em[y, x] = progress < 0.48
                elif progress < 0.32 and nd < 0.72:
                    c = lerp_rgb(SMOKE_RGB[2], CYAN_RGB[0], 0.55)
                else:
                    c = SMOKE_RGB[3] if (nd < 0.38 and progress < 0.7) else SMOKE_RGB[1] if nd < 0.72 else SMOKE_RGB[0]
                arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_spirit_horn_wisp(atlas: PixelAtlas, w: int, h: int) -> List[int]:
    """Swept-back alpha-cutout smoke horn wisp with subtle dark-cyan ember tip accent."""
    w, h = max(8, int(w)), max(8, int(h))
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)  # 0=top tip, 1=thick base
        for x in range(w):
            tx = x / max(1, w - 1)
            # Swept back (pre-flip_x=True: base bottom-right, tip top-left)
            fx = 1.0 - tx
            center = 0.20 + 0.62 * (1.0 - ty) ** 1.15 + 0.08 * math.sin(ty * 9.0)
            half = max(0.06, 0.27 * (ty ** 0.72))
            if abs(fx - center) <= half and ty >= 0.05:
                nd = abs(fx - center) / max(0.01, half)
                if ty < 0.28 and nd < 0.55:
                    c = CYAN_RGB[1] if ty < 0.16 else CYAN_RGB[0]
                    em[y, x] = ty < 0.18
                else:
                    c = SMOKE_RGB[0] if nd > 0.64 else (SMOKE_RGB[3] if ty < 0.42 else SMOKE_RGB[2] if ty < 0.72 else SMOKE_RGB[1])
                arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def paint_spirit_fin_claw_wisp(atlas: PixelAtlas, w: int, h: int) -> List[int]:
    """Sleek swept-back spectral claw-wisp fin membrane (pre-flip_x=True):
    darker charcoal base/leading ridge -> crisp saturated seafoam-cyan trailing edge
    so silhouette reads sharply on BOTH snow AND night backgrounds."""
    w, h = max(8, int(w)), max(8, int(h))
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        ty = y / max(1, h - 1)  # 0=top leading edge, 1=bottom trailing edge
        for x in range(w):
            tx = x / max(1, w - 1)
            # Pre-flip_x=True: tx=1 is root (-Z after flip), tx=0 is tip (+Z)
            p = 1.0 - tx
            top_edge = 0.06 + 0.30 * (p ** 1.15)
            # Swept claw profile with crisp notch separating upper claw & lower wisp
            notch = 0.16 * math.exp(-((p - 0.58) / 0.12) ** 2)
            bot_edge = max(top_edge, 0.90 * ((1.0 - p) ** 0.72) + 0.16 - notch)
            if p <= 0.97 and top_edge <= ty <= bot_edge:
                span = max(0.05, bot_edge - top_edge)
                nt = (ty - top_edge) / span
                if nt > 0.74 or p > 0.80:
                    c = CYAN_RGB[2] if p < 0.86 else CYAN_RGB[1]
                    em[y, x] = True
                elif nt > 0.50:
                    c = CYAN_RGB[0]
                elif nt < 0.24:
                    c = SPIRIT_SLATE[2]
                else:
                    c = SPIRIT_SLATE[0] if p < 0.38 else SPIRIT_SLATE[1]
                arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def sine_track(
    length: float,
    amp_x: float = 0.0,
    amp_y: float = 0.0,
    amp_z: float = 0.0,
    phase: float = 0.0,
    offset_x: float = 0.0,
    offset_y: float = 0.0,
    offset_z: float = 0.0,
    step: float = 0.10,
) -> List[Tuple[float, Tuple[float, float, float], str]]:
    """Exact periodic sine wave sampled on the 20 TPS grid (seamless t=0 == t=length)."""
    n = int(round(length / step))
    pts = []
    for i in range(n + 1):
        t = round(i * step, 3)
        ang = 2.0 * math.pi * (t / length) + phase
        s = math.sin(ang)
        pts.append((
            t,
            (
                round(offset_x + amp_x * s, 3),
                round(offset_y + amp_y * s, 3),
                round(offset_z + amp_z * s, 3),
            ),
            "catmullrom",
        ))
    pts[-1] = (round(length, 3), pts[0][1], "catmullrom")
    return pts


def add_dorsal_spike(
    m: Model5,
    group: str,
    name: str,
    half_w: float,
    y_base: float,
    height: float,
    z_center: float,
    depth: float,
    tilt_x: float = 26.0,
    light_emission: int = 7,
    seed: int = 0,
    ppu: float = 1.0,
):
    box_organic(
        m, group, name,
        [-half_w, y_base - 0.5, z_center - depth * 0.5],
        [half_w, y_base + height, z_center + depth * 0.5],
        ppu=ppu, palette=CYAN_RGB, style="cyan_grad",
        origin=[0.0, y_base, z_center],
        rotation=(tilt_x, 0.0, 0.0),
        light_emission=light_emission,
        seed=seed,
    )


# ---------------------------------------------------------------------------
# 1. shadow_dragon_fx — Archetype C Grand Winged Shadow Dragon
# ---------------------------------------------------------------------------
def build_shadow_dragon_fx() -> Tuple[Model5, Path]:
    atlas = PixelAtlas(256, 256)
    m = Model5("shadow_dragon_fx", atlas, model_format="free")
    PPU = 1.0

    uv_horn_lg = atlas.smoke_wisp(22, 28, shape="horn", ramp="smoke", flip_x=True)
    uv_crest_sm = atlas.smoke_wisp(16, 18, shape="horn", ramp="smoke", flip_x=True)

    # Extra-wide overlapped 3-stage solid seafoam-cyan membranes (zero split even in roar!)
    uv_mem_in_l = paint_solid_bat_membrane(atlas, 25, 22, stage="inner", flip_x=False)
    uv_mem_mid_l = paint_solid_bat_membrane(atlas, 29, 22, stage="mid", flip_x=False)
    uv_mem_tip_l = paint_solid_bat_membrane(atlas, 27, 22, stage="tip", flip_x=False)

    uv_mem_in_r = paint_solid_bat_membrane(atlas, 25, 22, stage="inner", flip_x=True)
    uv_mem_mid_r = paint_solid_bat_membrane(atlas, 29, 22, stage="mid", flip_x=True)
    uv_mem_tip_r = paint_solid_bat_membrane(atlas, 27, 22, stage="tip", flip_x=True)

    BY = 4.0

    # ---- Hierarchy: root -> body ----
    m.group("root", [0, 0, 0])
    m.group("body", [0, 22.0 + BY, 0], parent="root")

    # Smooth organic lifted dark-slate scaled chest, abdomen & sternum armor (NO vent border!)
    box_organic(m, "body", "chest", [-7.8, 16.5 + BY, -13.5], [7.8, 28.5 + BY, 1.5], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=1)
    box_organic(m, "body", "abdomen", [-6.0, 17.8 + BY, -0.5], [6.0, 27.2 + BY, 12.5], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=7)
    box_organic(m, "body", "keel", [-4.6, 15.0 + BY, -12.0], [4.6, 17.2 + BY, 6.5], ppu=PPU, palette=DRAGON_ARMOR, style="dragon_scales", seed=13)
    box_organic(m, "body", "saddle_plate", [-6.6, 27.2 + BY, -10.8], [6.6, 29.4 + BY, 1.0], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", seed=19)
    box_organic(m, "body", "chest_core", [-2.2, 14.7 + BY, -9.0], [2.2, 15.3 + BY, -4.0], ppu=PPU, palette=CYAN_RGB, style="throat_strip", light_emission=4, seed=23)

    add_dorsal_spike(m, "body", "back_spike_1", 0.9, 28.5 + BY, 6.4, -7.2, 4.4, tilt_x=22.5, light_emission=4, seed=31)
    add_dorsal_spike(m, "body", "back_spike_2", 0.9, 28.0 + BY, 7.6, -1.2, 4.8, tilt_x=25.0, light_emission=4, seed=33)
    add_dorsal_spike(m, "body", "back_spike_3", 0.8, 27.0 + BY, 6.2, 4.8, 4.2, tilt_x=27.0, light_emission=4, seed=35)
    add_dorsal_spike(m, "body", "back_spike_4", 0.7, 26.4 + BY, 5.2, 10.2, 3.8, tilt_x=29.0, light_emission=4, seed=37)

    m.locator("body", "seat", [0.0, 29.8 + BY, -2.5])

    # ---- Proud Extended S-Curve Neck (neck_a -> neck_b -> head -> jaw) ----
    na_piv = (0.0, 23.8 + BY, -11.5)
    m.group("neck_a", na_piv, parent="body")
    na_rot = (28.0, 0.0, 0.0)
    na_len = 11.8
    box_organic(m, "neck_a", "neck_a_seg", [-4.8, na_piv[1] - 3.4, na_piv[2] - na_len], [4.8, na_piv[1] + 4.0, na_piv[2] + 1.5], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", origin=na_piv, rotation=na_rot, seed=41)
    # Recessed flush under-neck ridge (NO dark rectangular vent frame on chest/neck!)
    box_organic(m, "neck_a", "neck_a_throat", [-2.6, na_piv[1] - 3.55, na_piv[2] - na_len + 1.2], [2.6, na_piv[1] - 2.6, na_piv[2] + 0.6], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", origin=na_piv, rotation=na_rot, seed=43)
    box_organic(m, "neck_a", "neck_a_spike", [-0.8, na_piv[1] + 3.6, na_piv[2] - 8.2], [0.8, na_piv[1] + 9.4, na_piv[2] - 3.8], ppu=PPU, palette=CYAN_RGB, style="cyan_grad", origin=na_piv, rotation=(na_rot[0] + 18.0, 0.0, 0.0), light_emission=4, seed=45)

    na_dx, na_dy, na_dz = rot_xyz(0.0, 0.0, -(na_len - 1.6), *na_rot)
    nb_piv = (na_piv[0] + na_dx, na_piv[1] + na_dy, na_piv[2] + na_dz)
    m.group("neck_b", nb_piv, parent="neck_a")
    nb_rot = (10.0, 0.0, 0.0)
    nb_len = 10.6
    nb_x, nb_y, nb_z = nb_piv
    box_organic(m, "neck_b", "neck_b_seg", [nb_x - 4.1, nb_y - 3.2, nb_z - nb_len], [nb_x + 4.1, nb_y + 3.6, nb_z + 1.6], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", origin=nb_piv, rotation=nb_rot, seed=47)
    box_organic(m, "neck_b", "neck_b_spike", [nb_x - 0.7, nb_y + 3.2, nb_z - 7.4], [nb_x + 0.7, nb_y + 8.6, nb_z - 3.4], ppu=PPU, palette=CYAN_RGB, style="cyan_grad", origin=nb_piv, rotation=(nb_rot[0] + 20.0, 0.0, 0.0), light_emission=4, seed=49)

    nb_dx, nb_dy, nb_dz = rot_xyz(0.0, 0.0, -(nb_len - 1.5), *nb_rot)
    hd_piv = (nb_piv[0] + nb_dx, nb_piv[1] + nb_dy, nb_piv[2] + nb_dz)
    m.group("head", hd_piv, parent="neck_b")
    hx, hy, hz = hd_piv

    # Skull, snout, brow, eyes, horns all rigidly locked inside head bone (ZERO snout flip!)
    box_organic(m, "head", "skull", [hx - 4.6, hy - 2.0, hz - 9.2], [hx + 4.6, hy + 4.8, hz + 1.8], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=51, face_overrides={"down": "mouth"})
    box_organic(m, "head", "brow_l", [hx + 2.0, hy + 3.2, hz - 9.8], [hx + 5.2, hy + 5.2, hz - 0.8], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=[hx + 3.5, hy + 4.2, hz - 5.0], rotation=(-6.0, -8.0, -12.0), seed=53)
    box_organic(m, "head", "brow_r", [hx - 5.2, hy + 3.2, hz - 9.8], [hx - 2.0, hy + 5.2, hz - 0.8], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=[hx - 3.5, hy + 4.2, hz - 5.0], rotation=(-6.0, 8.0, 12.0), seed=55)

    snout_frm = [hx - 3.4, hy - 1.4, hz - 16.4]
    snout_to = [hx + 3.4, hy + 3.0, hz - 8.0]
    snout_size = [snout_to[i] - snout_frm[i] for i in range(3)]
    snout_faces = paint_snout_with_nostrils_and_mouth(atlas, snout_size, ppu=PPU, palette=DRAGON_CHAR, seed=57)
    m.cube("head", "snout", snout_frm, snout_to, snout_faces)
    box_organic(m, "head", "snout_ridge", [hx - 1.5, hy + 2.6, hz - 16.0], [hx + 1.5, hy + 4.0, hz - 8.0], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", seed=59)

    # Recessed dark mouth cavity (#0E1218) + small narrow saturated seafoam-cyan glow strip framed inside!
    box_organic(m, "head", "mouth_cavity", [hx - 2.7, hy - 2.45, hz - 7.8], [hx + 2.7, hy - 1.1, hz - 1.4], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=58, face_overrides={"north": "mouth", "east": "mouth", "west": "mouth", "south": "mouth", "up": "mouth", "down": "mouth"})
    box_organic(m, "head", "throat_core", [hx - 0.9, hy - 2.25, hz - 8.05], [hx + 0.9, hy - 1.65, hz - 5.6], ppu=PPU, palette=CYAN_RGB, style="throat_strip", light_emission=4, seed=60)

    # Vivid saturated seafoam-cyan eyes (light_emission=5, zero chalk whiteout!)
    box_organic(m, "head", "eye_l", [hx + 4.3, hy + 1.3, hz - 7.0], [hx + 4.9, hy + 3.0, hz - 3.6], ppu=PPU, palette=CYAN_RGB, style="eye_cyan", light_emission=5, seed=61)
    box_organic(m, "head", "eye_r", [hx - 4.9, hy + 1.3, hz - 7.0], [hx - 4.3, hy + 3.0, hz - 3.6], ppu=PPU, palette=CYAN_RGB, style="eye_cyan", light_emission=5, seed=63)
    # Sleek cool bone-teal upper fangs (NO glowing white dots!)
    box_organic(m, "head", "upper_fang_l", [hx + 2.5, hy - 2.35, hz - 15.1], [hx + 3.0, hy - 1.25, hz - 14.4], ppu=PPU, palette=FANG_BONE, style="fang_bone", light_emission=0, seed=65)
    box_organic(m, "head", "upper_fang_r", [hx - 3.0, hy - 2.35, hz - 15.1], [hx - 2.5, hy - 1.25, hz - 14.4], ppu=PPU, palette=FANG_BONE, style="fang_bone", light_emission=0, seed=67)

    # Wide-flared swept-back smoke horns
    add_plane_x_swept(m, "head", "horn_l", [hx + 3.6, hy + 3.6, hz - 4.2], [hx + 3.6, hy + 20.6, hz + 12.8], uv_horn_lg, origin=[hx + 3.6, hy + 4.2, hz - 1.0], rotation=(32.0, 22.0, -24.0))
    add_plane_x_swept(m, "head", "horn_r", [hx - 3.6, hy + 3.6, hz - 4.2], [hx - 3.6, hy + 20.6, hz + 12.8], uv_horn_lg, origin=[hx - 3.6, hy + 4.2, hz - 1.0], rotation=(32.0, -22.0, 24.0))
    add_plane_x_swept(m, "head", "crown_crest", [hx, hy + 3.8, hz - 4.5], [hx, hy + 13.8, hz + 5.5], uv_crest_sm, origin=[hx, hy + 4.2, hz - 1.5], rotation=(24.0, 0.0, 0.0))
    m.locator("head", "mouth", [hx, hy - 0.8, hz - 16.6])

    # Hinged lower jaw with dark inner floor & dark-slate armored chin (NO bright mint chin bar!)
    jaw_piv = (hx, hy - 2.0, hz - 1.6)
    jaw_rest = (-6.0, 0.0, 0.0)
    m.group("jaw", jaw_piv, parent="head")
    box_organic(m, "jaw", "jaw_base", [hx - 3.2, hy - 4.1, hz - 15.2], [hx + 3.2, hy - 1.7, hz - 0.2], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", origin=jaw_piv, rotation=jaw_rest, seed=71, face_overrides={"up": "mouth"})
    box_organic(m, "jaw", "jaw_chin_trim", [hx - 2.5, hy - 4.35, hz - 15.3], [hx + 2.5, hy - 3.65, hz - 7.8], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=73)
    box_organic(m, "jaw", "lower_fang_l", [hx + 2.2, hy - 1.9, hz - 13.7], [hx + 2.7, hy - 0.85, hz - 13.0], ppu=PPU, palette=FANG_BONE, style="fang_bone", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=75)
    box_organic(m, "jaw", "lower_fang_r", [hx - 2.7, hy - 1.9, hz - 13.7], [hx - 2.2, hy - 0.85, hz - 13.0], ppu=PPU, palette=FANG_BONE, style="fang_bone", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=77)

    # ---- 3-Segment Sweeping Tapered Tail ----
    m.group("tail_a", [0.0, 22.2 + BY, 11.0], parent="body")
    box_organic(m, "tail_a", "tail_a_seg", [-4.4, 19.0 + BY, 10.2], [4.4, 26.0 + BY, 24.0], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=81)
    add_dorsal_spike(m, "tail_a", "tail_a_sp1", 0.7, 25.8 + BY, 4.9, 14.8, 4.0, tilt_x=28.0, light_emission=4, seed=83)
    add_dorsal_spike(m, "tail_a", "tail_a_sp2", 0.6, 25.4 + BY, 4.4, 20.4, 3.8, tilt_x=28.0, light_emission=4, seed=85)

    m.group("tail_b", [0.0, 21.8 + BY, 22.6], parent="tail_a")
    box_organic(m, "tail_b", "tail_b_seg", [-3.1, 19.3 + BY, 21.8], [3.1, 24.4 + BY, 36.0], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=87)
    add_dorsal_spike(m, "tail_b", "tail_b_sp1", 0.6, 24.2 + BY, 4.4, 26.6, 3.8, tilt_x=30.0, light_emission=4, seed=89)
    add_dorsal_spike(m, "tail_b", "tail_b_sp2", 0.5, 23.8 + BY, 4.0, 32.4, 3.6, tilt_x=30.0, light_emission=4, seed=91)

    m.group("tail_c", [0.0, 21.4 + BY, 34.6], parent="tail_b")
    box_organic(m, "tail_c", "tail_c_seg", [-1.9, 19.8 + BY, 33.8], [1.9, 23.2 + BY, 47.0], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", seed=93)
    add_dorsal_spike(m, "tail_c", "tail_c_sp", 0.5, 22.9 + BY, 3.5, 38.6, 3.4, tilt_x=34.0, light_emission=4, seed=95)
    box_organic(m, "tail_c", "tail_spear_core", [-3.2, 21.0 + BY, 44.5], [3.2, 22.2 + BY, 50.9], ppu=PPU, palette=CYAN_RGB, style="cyan_grad", origin=[0.0, 21.6 + BY, 47.7], rotation=(0.0, 45.0, 0.0), light_emission=4, seed=97)
    box_organic(m, "tail_c", "tail_spear_tip", [-1.4, 21.2 + BY, 48.5], [1.4, 22.0 + BY, 53.5], ppu=PPU, palette=CYAN_RGB, style="cyan_grad", light_emission=5, seed=99)

    # ---- Dramatic Bat-Wing M/V Arch with Extra-Wide Overlaps (NO split in summon_roar!) ----
    def build_wing(side: str):
        sx = 1.0 if side == "l" else -1.0
        mem_in_uv = uv_mem_in_l if sx > 0 else uv_mem_in_r
        mem_mid_uv = uv_mem_mid_l if sx > 0 else uv_mem_mid_r
        mem_tip_uv = uv_mem_tip_l if sx > 0 else uv_mem_tip_r
        seed_base = 110 if sx > 0 else 150

        in_len = 19.5
        in_rot = (0.0, sx * 6.0, sx * 26.0)
        in_piv = (sx * 6.4, 26.8 + BY, -7.5)
        g_in = m.group(f"wing_{side}_in", in_piv, parent="body")

        x_a, x_b = sorted((in_piv[0] - sx * 1.2, in_piv[0] + sx * in_len))
        box_organic(m, g_in, f"w{side}_arm_in", [x_a, in_piv[1] - 1.5, in_piv[2] - 1.5], [x_b, in_piv[1] + 1.5, in_piv[2] + 1.5], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=in_piv, rotation=in_rot, seed=seed_base)
        rx_a, rx_b = sorted((in_piv[0] + sx * 10.6, in_piv[0] + sx * 11.8))
        box_organic(m, g_in, f"w{side}_rib_in", [rx_a, in_piv[1] - 0.55, in_piv[2] - 0.4], [rx_b, in_piv[1] + 0.55, in_piv[2] + 18.0], ppu=PPU, palette=DRAGON_CHAR, style="bone_plate", origin=in_piv, rotation=in_rot, seed=seed_base + 2)
        # Extended +4.6u past elbow pivot so summon_roar spread stays solidly overlapped!
        mx_a, mx_b = sorted((in_piv[0] - sx * 1.2, in_piv[0] + sx * (in_len + 4.6)))
        add_plane_y_aligned(m, g_in, f"w{side}_mem_in", [mx_a, in_piv[1], in_piv[2] - 0.4], [mx_b, in_piv[1], in_piv[2] + 21.6], mem_in_uv, origin=in_piv, rotation=in_rot)

        dx1, dy1, dz1 = rot_xyz(sx * (in_len - 1.4), 0.0, 0.0, *in_rot)
        mid_piv = (in_piv[0] + dx1, in_piv[1] + dy1, in_piv[2] + dz1)
        mid_len = 19.5
        mid_rot = (0.0, sx * -4.0, sx * -8.0)
        g_mid = m.group(f"wing_{side}_mid", mid_piv, parent=g_in)

        x_a, x_b = sorted((mid_piv[0] - sx * 1.8, mid_piv[0] + sx * mid_len))
        box_organic(m, g_mid, f"w{side}_arm_mid", [x_a, mid_piv[1] - 1.3, mid_piv[2] - 1.3], [x_b, mid_piv[1] + 1.3, mid_piv[2] + 1.3], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=mid_piv, rotation=mid_rot, seed=seed_base + 5)
        # Dark charcoal bone elbow knuckle claw (NO blank white glow peg!)
        cx_a, cx_b = sorted((mid_piv[0] - sx * 0.75, mid_piv[0] + sx * 0.75))
        box_organic(m, g_mid, f"w{side}_elbow_claw", [cx_a, mid_piv[1] - 0.3, mid_piv[2] - 4.8], [cx_b, mid_piv[1] + 1.4, mid_piv[2] - 0.2], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=mid_piv, rotation=(22.0, sx * -12.0, 0.0), light_emission=0, seed=seed_base + 7)
        rx_a, rx_b = sorted((mid_piv[0] + sx * 8.9, mid_piv[0] + sx * 10.1))
        box_organic(m, g_mid, f"w{side}_rib_mid", [rx_a, mid_piv[1] - 0.5, mid_piv[2] - 0.4], [rx_b, mid_piv[1] + 0.5, mid_piv[2] + 19.0], ppu=PPU, palette=DRAGON_CHAR, style="bone_plate", origin=mid_piv, rotation=mid_rot, seed=seed_base + 9)
        # Starts -4.8u inside elbow & extends +4.6u past wrist -> ZERO split at roar peak!
        mx_a, mx_b = sorted((mid_piv[0] - sx * 4.8, mid_piv[0] + sx * (mid_len + 4.6)))
        add_plane_y_aligned(m, g_mid, f"w{side}_mem_mid", [mx_a, mid_piv[1] - 0.15, mid_piv[2] - 0.4], [mx_b, mid_piv[1] - 0.15, mid_piv[2] + 21.6], mem_mid_uv, origin=mid_piv, rotation=mid_rot)

        dx2, dy2, dz2 = rot_xyz(sx * (mid_len - 1.4), 0.0, 0.0, *mid_rot)
        tip_piv = (mid_piv[0] + dx2, mid_piv[1] + dy2, mid_piv[2] + dz2)
        tip_len = 20.5
        tip_rot = (0.0, sx * -12.0, sx * -20.0)
        g_tip = m.group(f"wing_{side}_tip", tip_piv, parent=g_mid)

        x_a, x_b = sorted((tip_piv[0] - sx * 1.8, tip_piv[0] + sx * tip_len))
        box_organic(m, g_tip, f"w{side}_spar_tip", [x_a, tip_piv[1] - 0.95, tip_piv[2] - 0.95], [x_b, tip_piv[1] + 0.95, tip_piv[2] + 0.95], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=tip_piv, rotation=tip_rot, seed=seed_base + 11)
        mx_a, mx_b = sorted((tip_piv[0] - sx * 4.8, tip_piv[0] + sx * (tip_len + 1.4)))
        add_plane_y_aligned(m, g_tip, f"w{side}_mem_tip", [mx_a, tip_piv[1] - 0.30, tip_piv[2] - 0.4], [mx_b, tip_piv[1] - 0.30, tip_piv[2] + 21.6], mem_tip_uv, origin=tip_piv, rotation=tip_rot)

    build_wing("l")
    build_wing("r")

    # ---- 4 Taller, Wider-Spaced Muscular Legs w/ Dark-Bone-to-Cyan Claws ----
    def build_leg(side: str, pos_tag: str, hip: Tuple[float, float, float], thigh_w: float, thigh_h: float, thigh_rot_x: float, shin_h: float, shin_rot_x: float, seed_base: int):
        sx = 1.0 if side == "l" else -1.0
        g_leg = m.group(f"leg_{pos_tag}{side}", hip, parent="body")
        hx, hy, hz = hip
        t_rot = (thigh_rot_x, 0.0, sx * -6.0)
        box_organic(m, g_leg, f"leg_{pos_tag}{side}_thigh", [hx - thigh_w * 0.5, hy - thigh_h, hz - thigh_w * 0.55], [hx + thigh_w * 0.5, hy + 1.6, hz + thigh_w * 0.55], ppu=PPU, palette=DRAGON_CHAR, style="dragon_scales", origin=hip, rotation=t_rot, seed=seed_base)
        kdx, kdy, kdz = rot_xyz(0.0, -(thigh_h - 1.1), 0.0, *t_rot)
        knee = (hx + kdx, hy + kdy, hz + kdz)
        s_rot = (shin_rot_x, 0.0, 0.0)
        sw = thigh_w * 0.72
        box_organic(m, g_leg, f"leg_{pos_tag}{side}_shin", [knee[0] - sw * 0.5, knee[1] - shin_h, knee[2] - sw * 0.5], [knee[0] + sw * 0.5, knee[1] + 1.1, knee[2] + sw * 0.5], ppu=PPU, palette=DRAGON_ARMOR, style="bone_plate", origin=knee, rotation=s_rot, seed=seed_base + 3)
        fdx, fdy, fdz = rot_xyz(0.0, -(shin_h - 0.7), 0.0, *s_rot)
        foot = (knee[0] + fdx, knee[1] + fdy, knee[2] + fdz)
        for ci, yaw in enumerate((-22.0, 0.0, 22.0)):
            cw = 0.54
            cl_len = 3.3 if ci == 1 else 2.7
            box_organic(
                m, g_leg, f"leg_{pos_tag}{side}_claw_{ci}",
                [foot[0] - cw + (ci - 1) * 1.1, foot[1] - 0.85, foot[2] - cl_len],
                [foot[0] + cw + (ci - 1) * 1.1, foot[1] + 0.7, foot[2] + 0.8],
                ppu=PPU, palette=DRAGON_ARMOR, style="cyan_bone",
                origin=[foot[0] + (ci - 1) * 0.85, foot[1], foot[2]],
                rotation=(-14.0, yaw, 0.0),
                light_emission=0, seed=seed_base + 7 + ci,
            )

    build_leg("l", "f", (7.6, 19.6 + BY, -8.4), thigh_w=4.2, thigh_h=8.8, thigh_rot_x=-18.0, shin_h=8.2, shin_rot_x=20.0, seed_base=180)
    build_leg("r", "f", (-7.6, 19.6 + BY, -8.4), thigh_w=4.2, thigh_h=8.8, thigh_rot_x=-18.0, shin_h=8.2, shin_rot_x=20.0, seed_base=190)
    build_leg("l", "b", (6.8, 20.0 + BY, 7.6), thigh_w=4.6, thigh_h=9.2, thigh_rot_x=-26.0, shin_h=8.6, shin_rot_x=24.0, seed_base=200)
    build_leg("r", "b", (-6.8, 20.0 + BY, 7.6), thigh_w=4.6, thigh_h=9.2, thigh_rot_x=-26.0, shin_h=8.6, shin_rot_x=24.0, seed_base=210)

    # ---- Animations (strict 20 TPS = 0.05s grid) ----
    # Verified in side render: -X rotates hanging legs BACKWARD toward tail (+Z)!
    # Deepened tuck (-62 / -68 deg X) keeps both thighs & shins clearly swept back in flight.
    T_FLY = 1.20
    w_phase = 2.0 * math.pi / T_FLY
    m.animation("fly_loop", T_FLY, "loop", {
        "body": {
            "position": sine_track(T_FLY, amp_y=4.0, phase=0.0, step=0.10),
            "rotation": sine_track(T_FLY, amp_x=3.5, phase=-0.4, step=0.10),
        },
        "wing_l_in": {"rotation": sine_track(T_FLY, amp_y=4.0, amp_z=24.0, offset_z=-4.0, phase=0.5 * math.pi, step=0.10)},
        "wing_l_mid": {"rotation": sine_track(T_FLY, amp_y=4.0, amp_z=20.0, phase=0.5 * math.pi - 0.05 * w_phase, step=0.10)},
        "wing_l_tip": {"rotation": sine_track(T_FLY, amp_z=22.0, phase=0.5 * math.pi - 0.10 * w_phase, step=0.10)},
        "wing_r_in": {"rotation": sine_track(T_FLY, amp_y=-4.0, amp_z=-24.0, offset_z=4.0, phase=0.5 * math.pi, step=0.10)},
        "wing_r_mid": {"rotation": sine_track(T_FLY, amp_y=-4.0, amp_z=-20.0, phase=0.5 * math.pi - 0.05 * w_phase, step=0.10)},
        "wing_r_tip": {"rotation": sine_track(T_FLY, amp_z=-22.0, phase=0.5 * math.pi - 0.10 * w_phase, step=0.10)},
        # Delayed neck & tail S-waves
        "neck_a": {"rotation": sine_track(T_FLY, amp_x=6.0, phase=0.3, step=0.10)},
        "neck_b": {"rotation": sine_track(T_FLY, amp_x=5.5, phase=-0.5, step=0.10)},
        "head": {"rotation": sine_track(T_FLY, amp_x=-5.0, phase=-1.0, step=0.10)},
        "tail_a": {"rotation": sine_track(T_FLY, amp_x=9.0, amp_y=3.5, phase=0.0, step=0.10)},
        "tail_b": {"rotation": sine_track(T_FLY, amp_x=13.0, amp_y=5.5, phase=-0.9, step=0.10)},
        "tail_c": {"rotation": sine_track(T_FLY, amp_x=16.0, amp_y=8.0, phase=-1.8, step=0.10)},
        # Aerodynamically tucked trailing legs swept clearly BACKWARD toward tail (-62 / -68 deg X)!
        "leg_fl": {"rotation": sine_track(T_FLY, amp_x=4.0, offset_x=-62.0, phase=0.2, step=0.10)},
        "leg_fr": {"rotation": sine_track(T_FLY, amp_x=4.0, offset_x=-62.0, phase=0.2, step=0.10)},
        "leg_bl": {"rotation": sine_track(T_FLY, amp_x=5.0, offset_x=-68.0, phase=0.5, step=0.10)},
        "leg_br": {"rotation": sine_track(T_FLY, amp_x=5.0, offset_x=-68.0, phase=0.5, step=0.10)},
    })

    # Natural grounded/low poised crouch (0.00s) -> proud heroic roar (+24 deg total head pitch, jaw -36 deg)
    m.animation("summon_roar", 0.90, "once", {
        "body": {
            "position": [(0.0, (0, -3.0, 0)), (0.30, (0, 1.5, 0), "catmullrom"), (0.65, (0, 0.8, 0)), (0.90, (0, 0, 0))],
            "scale": [(0.0, (0.78, 0.78, 0.78)), (0.20, (1.06, 1.06, 1.06), "catmullrom"), (0.45, (1.0, 1.0, 1.0)), (0.90, (1.0, 1.0, 1.0))],
            "rotation": [(0.0, (-3, 0, 0)), (0.30, (4, 0, 0), "catmullrom"), (0.65, (2, 0, 0)), (0.90, (0, 0, 0))],
        },
        "neck_a": {"rotation": [(0.0, (-6, 0, 0)), (0.30, (7, 0, 0), "catmullrom"), (0.60, (5, 0, 0)), (0.90, (0, 0, 0))]},
        "neck_b": {"rotation": [(0.0, (-2, 0, 0)), (0.35, (5, 0, 0), "catmullrom"), (0.65, (4, 0, 0)), (0.90, (0, 0, 0))]},
        "head": {"rotation": [(0.0, (6, 0, 0)), (0.35, (8, 0, 0), "catmullrom"), (0.65, (6, 0, 0)), (0.90, (0, 0, 0))]},
        "jaw": {"rotation": [(0.0, (0, 0, 0)), (0.25, (-34, 0, 0), "catmullrom"), (0.65, (-30, 0, 0)), (0.90, (0, 0, 0))]},
        "wing_l_in": {"rotation": [(0.0, (0, -4, -18)), (0.30, (0, 6, 22), "catmullrom"), (0.65, (0, 4, 14)), (0.90, (0, 0, 0))]},
        "wing_l_mid": {"rotation": [(0.0, (0, 0, -10)), (0.40, (0, 0, 12), "catmullrom"), (0.90, (0, 0, 0))]},
        "wing_l_tip": {"rotation": [(0.0, (0, 0, -8)), (0.45, (0, 0, 8), "catmullrom"), (0.90, (0, 0, 0))]},
        "wing_r_in": {"rotation": [(0.0, (0, 4, 18)), (0.30, (0, -6, -22), "catmullrom"), (0.65, (0, -4, -14)), (0.90, (0, 0, 0))]},
        "wing_r_mid": {"rotation": [(0.0, (0, 0, 10)), (0.40, (0, 0, -12), "catmullrom"), (0.90, (0, 0, 0))]},
        "wing_r_tip": {"rotation": [(0.0, (0, 0, 8)), (0.45, (0, 0, -8), "catmullrom"), (0.90, (0, 0, 0))]},
        "tail_a": {"rotation": [(0.0, (-6, 0, 0)), (0.35, (10, 0, 0), "catmullrom"), (0.90, (0, 0, 0))]},
        "tail_b": {"rotation": [(0.0, (-5, 0, 0)), (0.45, (8, 0, 0), "catmullrom"), (0.90, (0, 0, 0))]},
    })

    m.animation("breath_fire", 0.70, "once", {
        "body": {"rotation": [(0.0, (0, 0, 0)), (0.10, (4, 0, 0)), (0.20, (-5, 0, 0), "catmullrom"), (0.55, (-4, 0, 0)), (0.70, (0, 0, 0))]},
        "neck_a": {"rotation": [(0.0, (0, 0, 0)), (0.10, (8, 0, 0)), (0.20, (-12, 0, 0), "catmullrom"), (0.55, (-10, 0, 0)), (0.70, (0, 0, 0))]},
        "neck_b": {"rotation": [(0.0, (0, 0, 0)), (0.10, (6, 0, 0)), (0.20, (-8, 0, 0), "catmullrom"), (0.55, (-6, 0, 0)), (0.70, (0, 0, 0))]},
        "head": {"rotation": [(0.0, (0, 0, 0)), (0.10, (-6, 0, 0)), (0.20, (12, 0, 0), "catmullrom"), (0.55, (10, 0, 0)), (0.70, (0, 0, 0))]},
        "jaw": {"rotation": [(0.0, (0, 0, 0)), (0.15, (-34, 0, 0)), (0.55, (-34, 0, 0)), (0.70, (0, 0, 0))]},
        "wing_l_in": {"rotation": [(0.0, (0, 0, 0)), (0.15, (0, 6, 20), "catmullrom"), (0.55, (0, 4, 16)), (0.70, (0, 0, 0))]},
        "wing_l_mid": {"rotation": [(0.0, (0, 0, 0)), (0.20, (0, 0, 14), "catmullrom"), (0.55, (0, 0, 10)), (0.70, (0, 0, 0))]},
        "wing_r_in": {"rotation": [(0.0, (0, 0, 0)), (0.15, (0, -6, -20), "catmullrom"), (0.55, (0, -4, -16)), (0.70, (0, 0, 0))]},
        "wing_r_mid": {"rotation": [(0.0, (0, 0, 0)), (0.20, (0, 0, -14), "catmullrom"), (0.55, (0, 0, -10)), (0.70, (0, 0, 0))]},
    })

    out = m.save(copy_to_bm=True)
    return m, out


# ---------------------------------------------------------------------------
# 2. shadow_spirit_fx — Tapered Floating Spectral Seafoam-Cyan Wolf/Drake-Wisp
# ---------------------------------------------------------------------------
def build_shadow_spirit_fx() -> Tuple[Model5, Path]:
    atlas = PixelAtlas(128, 128)
    m = Model5("shadow_spirit_fx", atlas, model_format="free")
    PPU = 1.0

    # Alpha-cutout smoke wisps accented with spectral seafoam-cyan cores/tips!
    uv_ear_smoke = paint_spirit_horn_wisp(atlas, 16, 16)
    uv_crest_smoke = paint_spirit_horn_wisp(atlas, 12, 12)
    uv_fin_wisp = paint_spirit_fin_claw_wisp(atlas, 18, 12)
    uv_tail_v = paint_spirit_smoke_tail(atlas, 24, 14, horizontal=False)
    uv_tail_h = paint_spirit_smoke_tail(atlas, 12, 18, horizontal=True)

    # ---- Hierarchy: root -> torso -> (head -> jaw, fin_l, fin_r, tail_a -> tail_b) ----
    m.group("root", [0.0, 12.0, 0.0])
    m.group("torso", [0.0, 12.2, -2.5], parent="root")

    # Lifted spectral-slate chest -> narrow athletic waist
    box_organic(m, "torso", "chest", [-3.7, 9.2, -6.8], [3.7, 15.0, -0.4], ppu=PPU, palette=SPIRIT_SLATE, style="dragon_scales", origin=[0.0, 12.2, -3.6], rotation=(10.0, 0.0, 0.0), seed=5)
    box_organic(m, "torso", "shoulder_mantle", [-4.1, 13.4, -6.2], [4.1, 15.4, -2.0], ppu=PPU, palette=SPIRIT_SLATE, style="fin_cyan_edge", origin=[0.0, 14.4, -4.1], rotation=(14.0, 0.0, 0.0), seed=9, face_overrides={"north": "cyan_top", "east": "cyan_top", "west": "cyan_top"})
    box_organic(m, "torso", "waist", [-2.4, 10.2, -1.2], [2.4, 14.0, 3.6], ppu=PPU, palette=SPIRIT_SLATE, style="dragon_scales", seed=11)
    box_organic(m, "torso", "belly_glow", [-1.3, 9.0, -5.2], [1.3, 9.6, -1.2], ppu=PPU, palette=CYAN_RGB, style="throat_strip", light_emission=4, seed=13)
    add_dorsal_spike(m, "torso", "spine_cyan_1", 0.5, 15.0, 2.9, -4.2, 2.4, tilt_x=32.0, light_emission=4, seed=15, ppu=PPU)
    add_dorsal_spike(m, "torso", "spine_cyan_2", 0.45, 14.0, 2.6, -0.8, 2.2, tilt_x=34.0, light_emission=4, seed=17, ppu=PPU)
    add_dorsal_spike(m, "torso", "spine_cyan_3", 0.4, 13.6, 2.3, 2.0, 2.0, tilt_x=36.0, light_emission=4, seed=18, ppu=PPU)

    add_plane_x_swept(m, "torso", "dorsal_wisp", [0.0, 14.4, -4.5], [0.0, 20.4, 1.5], uv_crest_smoke, origin=[0.0, 14.8, -3.0], rotation=(34.0, 0.0, 0.0))

    # Sleek swept-back spectral claw-wisp side fins (stepped narrower dark charcoal base -> saturated cyan edge!)
    for side in ("l", "r"):
        sx = 1.0 if side == "l" else -1.0
        fb_piv = (sx * 3.1, 12.2, -4.6)
        g_fin = m.group(f"fin_{side}", fb_piv, parent="torso")
        fb_rot = (14.0, sx * 22.0, sx * -16.0)
        bx0, bx1 = sorted((sx * 2.5, sx * 4.1))
        box_organic(
            m, g_fin, f"fin_{side}_base",
            [bx0, 11.4, -5.2], [bx1, 13.2, -0.6],
            ppu=PPU, palette=SPIRIT_SLATE, style="bone_plate",
            origin=fb_piv, rotation=fb_rot, light_emission=0,
            seed=45 if sx > 0 else 48,
        )
        fdx, fdy, fdz = rot_xyz(sx * 0.6, 0.0, 3.6, *fb_rot)
        ft_piv = (fb_piv[0] + fdx, fb_piv[1] + fdy, fb_piv[2] + fdz)
        ft_rot = (20.0, sx * 30.0, sx * -20.0)
        tx0, tx1 = sorted((ft_piv[0] - sx * 0.45, ft_piv[0] + sx * 0.60))
        box_organic(
            m, g_fin, f"fin_{side}_tip",
            [tx0, ft_piv[1] - 0.55, ft_piv[2] - 0.8], [tx1, ft_piv[1] + 0.65, ft_piv[2] + 3.6],
            ppu=PPU, palette=SPIRIT_SLATE, style="fin_cyan_edge",
            origin=ft_piv, rotation=ft_rot, light_emission=3,
            seed=46 if sx > 0 else 49,
            face_overrides={"east": "cyan_edge", "west": "cyan_edge"},
        )
        add_plane_x_swept(
            m, g_fin, f"fin_{side}_wisp",
            [ft_piv[0] + sx * 0.08, ft_piv[1] - 2.3, ft_piv[2] - 1.6],
            [ft_piv[0] + sx * 0.08, ft_piv[1] + 1.9, ft_piv[2] + 7.4],
            uv_fin_wisp,
            origin=ft_piv, rotation=(22.0, sx * 32.0, sx * -28.0),
            light_emission=4,
        )
    m.locator("torso", "aura_center", [0.0, 12.2, -2.0])

    # ---- Shorter Sleek Wolf/Drake Wedge Head (NO flat crocodile!) ----
    m.group("head", [0.0, 13.0, -6.2], parent="torso")
    box_organic(m, "head", "skull", [-2.6, 11.2, -11.2], [2.6, 15.2, -5.8], ppu=PPU, palette=SPIRIT_SLATE, style="dragon_scales", seed=21, face_overrides={"down": "mouth"})
    box_organic(m, "head", "cheek_l", [2.0, 11.0, -10.2], [3.5, 13.8, -5.6], ppu=PPU, palette=SPIRIT_SLATE, style="bone_plate", origin=[2.4, 12.4, -9.6], rotation=(6.0, -24.0, -10.0), seed=22)
    box_organic(m, "head", "cheek_r", [-3.5, 11.0, -10.2], [-2.0, 13.8, -5.6], ppu=PPU, palette=SPIRIT_SLATE, style="bone_plate", origin=[-2.4, 12.4, -9.6], rotation=(6.0, 24.0, 10.0), seed=25)
    box_organic(m, "head", "brow_l", [0.8, 14.2, -11.4], [3.0, 15.2, -6.6], ppu=PPU, palette=SPIRIT_SLATE, style="bone_plate", origin=[1.9, 14.7, -9.0], rotation=(-6.0, -8.0, -16.0), seed=23)
    box_organic(m, "head", "brow_r", [-3.0, 14.2, -11.4], [-0.8, 15.2, -6.6], ppu=PPU, palette=SPIRIT_SLATE, style="bone_plate", origin=[-1.9, 14.7, -9.0], rotation=(-6.0, 8.0, 16.0), seed=24)

    # Shorter gently sloped wolf/drake muzzle
    sn_frm = [-1.8, 11.7, -14.4]
    sn_to = [1.8, 14.0, -10.8]
    sn_size = [sn_to[i] - sn_frm[i] for i in range(3)]
    sn_faces = paint_snout_with_nostrils_and_mouth(atlas, sn_size, ppu=PPU, palette=SPIRIT_SLATE, seed=26)
    m.cube("head", "snout", sn_frm, sn_to, sn_faces, origin=[0.0, 12.8, -10.8], rotation=(-5.0, 0.0, 0.0))

    # Vivid saturated glowing 2x1 seafoam-cyan eyes (light_emission=5 max!)
    box_organic(m, "head", "eye_l", [2.45, 12.9, -10.7], [2.85, 13.9, -8.7], ppu=PPU, palette=CYAN_RGB, style="eye_cyan", light_emission=5, seed=27)
    box_organic(m, "head", "eye_r", [-2.85, 12.9, -10.7], [-2.45, 13.9, -8.7], ppu=PPU, palette=CYAN_RGB, style="eye_cyan", light_emission=5, seed=29)

    # Sharper outward-flared swept wolf/dragon ear-horns + cyan-tipped smoke wisps
    for side in ("l", "r"):
        sx = 1.0 if side == "l" else -1.0
        hx0, hx1 = sorted((sx * 1.6, sx * 2.8))
        box_organic(
            m, "head", f"horn_{side}_core",
            [hx0, 14.3, -9.6], [hx1, 16.0, -2.6],
            ppu=PPU, palette=SPIRIT_SLATE, style="fin_cyan_edge",
            origin=[sx * 2.2, 14.8, -8.8], rotation=(40.0, sx * 24.0, sx * -20.0),
            seed=51 if sx > 0 else 53,
            face_overrides={"up": "cyan_top"},
        )
        add_plane_x_swept(m, "head", f"ear_smoke_{side}", [sx * 2.4, 14.8, -8.4], [sx * 2.4, 23.0, -0.2], uv_ear_smoke, origin=[sx * 2.4, 15.0, -7.2], rotation=(42.0, sx * 24.0, sx * -22.0))
    add_plane_x_swept(m, "head", "crown_smoke", [0.0, 14.4, -9.2], [0.0, 20.6, -3.0], uv_crest_smoke, origin=[0.0, 14.8, -7.6], rotation=(38.0, 0.0, 0.0))

    # Separated lower jaw with dark charcoal jawline shading + crisp fangs (NO flat unshaded mint slab!)
    jaw_piv = (0.0, 11.2, -7.4)
    jaw_rest = (-8.0, 0.0, 0.0)
    m.group("jaw", jaw_piv, parent="head")
    box_organic(m, "jaw", "jaw_box", [-1.5, 9.7, -14.0], [1.5, 11.1, -7.2], ppu=PPU, palette=SPIRIT_SLATE, style="dragon_scales", origin=jaw_piv, rotation=jaw_rest, seed=31, face_overrides={"up": "mouth"})
    box_organic(m, "jaw", "jaw_fang_l", [0.9, 10.9, -13.6], [1.32, 11.85, -13.0], ppu=PPU, palette=FANG_BONE, style="fang_bone", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=33)
    box_organic(m, "jaw", "jaw_fang_r", [-1.32, 10.9, -13.6], [-0.9, 11.85, -13.0], ppu=PPU, palette=FANG_BONE, style="fang_bone", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=35)
    box_organic(m, "jaw", "jaw_tooth_l", [1.0, 10.9, -11.7], [1.35, 11.55, -11.15], ppu=PPU, palette=FANG_BONE, style="fang_bone", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=36)
    box_organic(m, "jaw", "jaw_tooth_r", [-1.35, 10.9, -11.7], [-1.0, 11.55, -11.15], ppu=PPU, palette=FANG_BONE, style="fang_bone", origin=jaw_piv, rotation=jaw_rest, light_emission=0, seed=38)

    # ---- Tapered Tail -> Solid Fin Core + Cyan-to-Smoke Sweeping S-Curve Tail ----
    m.group("tail_a", [0.0, 12.0, 2.8], parent="torso")
    box_organic(m, "tail_a", "tail_a_seg", [-1.7, 10.7, 2.2], [1.7, 13.4, 8.8], ppu=PPU, palette=SPIRIT_SLATE, style="dragon_scales", seed=37)
    add_dorsal_spike(m, "tail_a", "tail_a_spine", 0.35, 13.2, 2.0, 5.4, 2.0, tilt_x=38.0, light_emission=4, seed=39, ppu=PPU)

    m.group("tail_b", [0.0, 12.0, 8.2], parent="tail_a")
    box_organic(m, "tail_b", "tail_b_seg", [-1.0, 11.1, 7.6], [1.0, 12.9, 13.4], ppu=PPU, palette=SPIRIT_SLATE, style="dragon_scales", seed=41)
    box_organic(m, "tail_b", "tail_b_fin_core", [-0.45, 11.6, 12.0], [0.45, 13.8, 17.6], ppu=PPU, palette=SPIRIT_SLATE, style="fin_cyan_edge", origin=[0.0, 12.2, 12.4], rotation=(14.0, 0.0, 0.0), seed=43, face_overrides={"up": "cyan_top"})
    add_plane_x_swept(m, "tail_b", "tail_smoke_v", [0.0, 8.2, 11.6], [0.0, 15.8, 24.4], uv_tail_v, origin=[0.0, 12.0, 11.6], light_emission=3)
    add_plane_y_aligned(m, "tail_b", "tail_smoke_h", [-3.4, 12.0, 11.6], [3.4, 12.0, 21.4], uv_tail_h, origin=[0.0, 12.0, 11.6], light_emission=3)

    # ---- Animations (strict 20 TPS = 0.05s grid) ----
    # Sinusoidal pitch wave propagating head -> torso -> tail_a -> tail_b + trailing fin wave!
    T_ORB = 1.60
    m.animation("orbit_loop", T_ORB, "loop", {
        "root": {"position": sine_track(T_ORB, amp_y=2.8, phase=0.0, step=0.10)},
        "torso": {"rotation": sine_track(T_ORB, amp_x=6.0, amp_y=7.0, phase=0.0, step=0.10)},
        "head": {"rotation": sine_track(T_ORB, amp_x=-8.0, amp_y=-9.0, phase=0.6, step=0.10)},
        "fin_l": {"rotation": sine_track(T_ORB, amp_x=5.0, amp_y=8.0, amp_z=10.0, phase=-0.5, step=0.10)},
        "fin_r": {"rotation": sine_track(T_ORB, amp_x=5.0, amp_y=-8.0, amp_z=-10.0, phase=-0.5, step=0.10)},
        "tail_a": {"rotation": sine_track(T_ORB, amp_x=12.0, amp_y=16.0, phase=-0.9, step=0.10)},
        "tail_b": {"rotation": sine_track(T_ORB, amp_x=18.0, amp_y=25.0, phase=-1.8, step=0.10)},
    })

    m.animation("curse_flare", 0.60, "once", {
        "root": {
            "position": [(0.0, (0, 0, 0)), (0.10, (0, 1.0, 2.2), "catmullrom"), (0.25, (0, 0.5, -4.5), "catmullrom"), (0.60, (0, 0, 0))],
            "scale": [(0.0, (1, 1, 1)), (0.20, (1.28, 1.28, 1.28), "catmullrom"), (0.40, (1.12, 1.12, 1.12)), (0.60, (1, 1, 1))],
        },
        "torso": {"rotation": [(0.0, (0, 0, 0)), (0.10, (12, 0, 0)), (0.25, (-10, 0, 0), "catmullrom"), (0.60, (0, 0, 0))]},
        "head": {"rotation": [(0.0, (0, 0, 0)), (0.10, (-8, 0, 0)), (0.25, (12, 0, 0), "catmullrom"), (0.60, (0, 0, 0))]},
        "jaw": {"rotation": [(0.0, (0, 0, 0)), (0.15, (-28, 0, 0), "catmullrom"), (0.35, (-22, 0, 0)), (0.60, (0, 0, 0))]},
        "fin_l": {"rotation": [(0.0, (0, 0, 0)), (0.15, (0, -14, -10), "catmullrom"), (0.30, (0, 16, 12)), (0.60, (0, 0, 0))]},
        "fin_r": {"rotation": [(0.0, (0, 0, 0)), (0.15, (0, 14, 10), "catmullrom"), (0.30, (0, -16, -12)), (0.60, (0, 0, 0))]},
        "tail_a": {"rotation": [(0.0, (0, 0, 0)), (0.15, (-14, 16, 0), "catmullrom"), (0.35, (12, -14, 0)), (0.60, (0, 0, 0))]},
        "tail_b": {"rotation": [(0.0, (0, 0, 0)), (0.20, (-18, 24, 0), "catmullrom"), (0.40, (14, -20, 0)), (0.60, (0, 0, 0))]},
    })

    out = m.save(copy_to_bm=True)
    return m, out


def summarize(m: Model5, path: Path):
    cubes = [e for e in m.elements if e.get("type") == "cube"]
    locs = [e for e in m.elements if e.get("type") == "locator"]
    xs = [v for c in cubes for v in (c["from"][0], c["to"][0])]
    ys = [v for c in cubes for v in (c["from"][1], c["to"][1])]
    zs = [v for c in cubes for v in (c["from"][2], c["to"][2])]
    print(
        f"[OK] {m.name}: cubes={len(cubes)} locators={len(locs)} bones={len(m.groups)} "
        f"anims={len(m.anims)} ({', '.join(a['name'] for a in m.anims)}) "
        f"atlas={m.atlas.w}x{m.atlas.h} "
        f"bbox=({max(xs)-min(xs):.1f}w x {max(ys)-min(ys):.1f}h x {max(zs)-min(zs):.1f}l) "
        f"-> {path}"
    )


def main():
    for builder in (build_shadow_dragon_fx, build_shadow_spirit_fx):
        m, p = builder()
        summarize(m, p)


if __name__ == "__main__":
    main()
