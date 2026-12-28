#!/usr/bin/env python3
"""shadowmancer_kit.py — Clean-room Blockbench 5.0 & Minecraft RPG Pixel-Art Toolkit.

Built strictly following:
  - .agents/skills/minecraft-rpg-3d-modeling/references/mc_look_cookbook.md
  - .agents/skills/minecraft-rpg-3d-modeling/references/boss_archetypes_and_rigs.md
  - .agents/skills/minecraft-rpg-3d-modeling/references/weapon_modeling_majestica.md
  - .agents/skills/minecraft-rpg-3d-modeling/examples/tideglass.py
  - .agents/skills/minecraft-rpg-3d-modeling/scripts/bbgen.py

Discipline enforced automatically:
  - 60-30-10 Charcoal Slate + Spectral Seafoam-Cyan + Alpha Smoke Wisps (NO random noise, NO checkerboard, NO uniform border outlines).
  - Exact 6-face keys on every cube (omitted/thin faces use {"uv": [0, 0, 0, 0], "texture": None}).
  - Uniform integer pixel UVs scaled by `ppu` (zero texel density drift).
  - Zero-thickness alpha-cutout planes (`plane()`), bidirectional wingtip UVs, `rot_xyz()` exact Euler tip helper.
  - Exact 20 TPS (0.05s) keyframe snapping + selective `light_emission` + `_e.png` emissive mask.
"""
from __future__ import annotations

import base64
import io
import json
import math
import shutil
import uuid as _uuid
from pathlib import Path
from typing import Dict, Iterable, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image

PACK_DIR = Path(__file__).resolve().parents[1]
MODELS_DIR = PACK_DIR / "models"
BM_DIR = PACK_DIR / "BetterModel" / "models"
RP_NS = PACK_DIR / "resourcepack" / "assets" / "shadowmancer"
IA_RP_NS = PACK_DIR / "ItemsAdder" / "contents" / "shadowmancer" / "resourcepack" / "assets" / "shadowmancer"

FACES = ("north", "east", "south", "west", "up", "down")
NULL_FACE = {"uv": [0, 0, 0, 0], "texture": None}

# ---------------------------------------------------------------------------
# Curated 4-Tone Material Ramps (Charcoal + Seafoam-Cyan + Alpha Smoke)
# ---------------------------------------------------------------------------
def hex_rgba(h: str, a: int = 255) -> Tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), int(a))


RAMPS = {
    # Primary dark forged steel / charcoal slate (lifted slightly so backs never crush pure black)
    "charcoal":  ("#161B24", "#242C38", "#354050", "#516073"),
    # Armor plate cool steel-slate (secondary beveled plates)
    "armor":     ("#1A212C", "#2A3444", "#3E4C61", "#5E7087"),
    # Shadow Print silhouette (readable on dark & light terrain with subtle mist edge)
    "void_sil":  ("#141922", "#1F2633", "#2C3647", "#425266"),
    # Spectral Seafoam-Cyan emissive accents (saturated so Lavapipe & snow never bleach flat white!)
    "cyan":      ("#1D565C", "#308287", "#52B3B0", "#86E2DC"),
    # Deep dragon membrane seafoam-teal
    "membrane":  ("#1A383E", "#2D6268", "#4A9191", "#77C4BE"),
    # Dark smoke alpha-cutout wisps (10%)
    "smoke":     ("#10141C", "#1D2430", "#2F394A", "#465468"),
    # Normal Orb carved silver-stone lattice
    "silver":    ("#4E5866", "#717D8E", "#9AA6B6", "#CBD4E0"),
    # Shiny Orb carved amethyst lattice
    "amethyst":  ("#2D1442", "#4E2472", "#7B3DAD", "#AC63DE"),
    # Dark recessed core inside Orbs
    "orb_core":  ("#090D14", "#101722", "#192534", "#243548"),
    "shiny_core": ("#0D0617", "#190C2B", "#291447", "#43226E"),
    # Shadow Wave translucent square wall
    "wave":      ("#161D28", "#263342", "#3A4E61", "#5AA8A5"),
}

_RAMP_RGB = {k: [hex_rgba(c)[:3] for c in v] for k, v in RAMPS.items()}


def uid() -> str:
    return str(_uuid.uuid4())


def lerp_rgb(c0, c1, t: float) -> Tuple[int, int, int]:
    t = max(0.0, min(1.0, float(t)))
    return (
        int(round(c0[0] + (c1[0] - c0[0]) * t)),
        int(round(c0[1] + (c1[1] - c0[1]) * t)),
        int(round(c0[2] + (c1[2] - c0[2]) * t)),
    )


def rot_xyz(dx: float, dy: float, dz: float, rx_d: float, ry_d: float, rz_d: float) -> Tuple[float, float, float]:
    """Blockbench intrinsic XYZ Euler rotation (matches element rotation)."""
    rx, ry, rz = map(math.radians, (rx_d, ry_d, rz_d))
    y1 = dy * math.cos(rx) - dz * math.sin(rx)
    z1 = dy * math.sin(rx) + dz * math.cos(rx)
    x2 = dx * math.cos(ry) + z1 * math.sin(ry)
    z2 = -dx * math.sin(ry) + z1 * math.cos(ry)
    x3 = x2 * math.cos(rz) - y1 * math.sin(rz)
    y3 = x2 * math.sin(rz) + y1 * math.cos(rz)
    return (x3, y3, z2)


def face_dims(size: Sequence[float], face: str) -> Tuple[float, float]:
    sx, sy, sz = abs(size[0]), abs(size[1]), abs(size[2])
    if face in ("north", "south"):
        return sx, sy
    if face in ("east", "west"):
        return sz, sy
    return sx, sz


# ---------------------------------------------------------------------------
# Strict Pixel-Art Atlas Packer (integer UVs, shelf packing, 1px gutters)
# ---------------------------------------------------------------------------
class PixelAtlas:
    def __init__(self, width: int = 128, height: int = 128):
        self.w = int(width)
        self.h = int(height)
        self.img = Image.new("RGBA", (self.w, self.h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (self.w, self.h), (0, 0, 0, 0))
        self._x = 1
        self._y = 1
        self._row_h = 0

    def alloc(self, w: int, h: int, pad: int = 1) -> Tuple[int, int]:
        w, h = max(1, int(w)), max(1, int(h))
        if self._x + w + pad > self.w:
            self._x = 1
            self._y += self._row_h + 1
            self._row_h = 0
        if self._y + h + pad > self.h:
            raise RuntimeError(f"PixelAtlas overflow placing {w}x{h} at ({self._x},{self._y}) in {self.w}x{self.h}")
        x0, y0 = self._x, self._y
        self._x += w + 1
        self._row_h = max(self._row_h, h)
        return x0, y0

    def put_rgba(self, arr: np.ndarray, emit_mask: Optional[np.ndarray] = None) -> List[int]:
        h, w = arr.shape[:2]
        x0, y0 = self.alloc(w, h)
        self.img.paste(Image.fromarray(arr.astype(np.uint8), "RGBA"), (x0, y0))
        if emit_mask is not None and np.any(emit_mask):
            em = np.zeros_like(arr, dtype=np.uint8)
            em[emit_mask] = arr[emit_mask]
            self.emit.paste(Image.fromarray(em, "RGBA"), (x0, y0))
        return [x0, y0, x0 + w, y0 + h]

    # ---- Material painters (ZERO random noise, ZERO checkerboard) ----------
    def panel(
        self,
        w: int,
        h: int,
        ramp: str = "charcoal",
        kind: str = "armor",
        trim_top: bool = False,
        trim_bot: bool = False,
        trim_sides: bool = False,
        trim_ramp: str = "cyan",
        seed: int = 0,
    ) -> List[int]:
        w, h = max(1, int(w)), max(1, int(h))
        r = _RAMP_RGB[ramp]
        tr = _RAMP_RGB[trim_ramp]
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        em = np.zeros((h, w), dtype=bool)

        for y in range(h):
            for x in range(w):
                c = r[1]
                if kind == "plate":
                    # Clean forged metal plate: light top edge, dark bottom edge, subtle horizontal strata
                    if y == 0:
                        c = r[3]
                    elif y == h - 1:
                        c = r[0]
                    elif x == 0 and h > 2:
                        c = r[2]
                    elif x == w - 1 and h > 2:
                        c = r[0]
                    elif (y == 1 and h >= 5) or ((x + y + seed) % 17 == 0 and 1 < y < h - 2):
                        c = r[2]
                    elif (x * 3 + y * 5 + seed) % 19 == 0 and y > h // 2:
                        c = r[0]
                elif kind == "armor":
                    # Disciplined stepped armor shading with occasional 2px highlight clusters & rivets
                    if y == 0 and h >= 2:
                        c = r[2]
                    elif y == h - 1 and h >= 2:
                        c = r[0]
                    elif x == w - 1 and w >= 3:
                        c = r[0]
                    elif ((x + y * 2 + seed) % 13 == 0) and (x + y < w + h - 3):
                        c = r[2]
                    elif ((x * 5 + y * 3 + seed) % 16 == 0) and y > 1:
                        c = r[0]
                    # subtle top-left corner rivet highlight on larger armor plates
                    if w >= 6 and h >= 6 and x == 1 and y == 1:
                        c = r[3]
                elif kind == "scales":
                    # Staggered 2x2 dragon scale rows (upper row lighter than lower row)
                    row = y // 2
                    sx = (x + (row % 2)) % 3
                    if y % 2 == 0 and sx != 0:
                        c = r[2] if y < h * 0.65 else r[1]
                    elif sx == 0:
                        c = r[0]
                    else:
                        c = r[1] if y < h * 0.7 else r[0]
                    if y == 0 and sx != 0:
                        c = r[3]
                elif kind == "cloth":
                    # 1px vertical fabric folds (never checkerboard)
                    fold = (x + seed) % 4
                    c = r[0] if fold == 0 else r[2] if fold == 2 else r[1]
                    if y == h - 1:
                        c = r[0]
                    elif y == 0:
                        c = r[2]
                elif kind == "stone_lattice":
                    # Crisp stepped stone/amethyst lattice bar (bright top bevel, dark under-bevel)
                    if y == 0 or (x == 0 and y < h - 1):
                        c = r[3]
                    elif y == h - 1 or x == w - 1:
                        c = r[0]
                    elif (x + y) % 5 == 0 and 1 <= x < w - 1 and 1 <= y < h - 1:
                        c = r[2]
                    else:
                        c = r[1] if (y >= h // 2) else r[2]
                elif kind == "glow":
                    # Emissive crystal/cyan core: bright interior, saturated rim
                    edge = min(x, y, w - 1 - x, h - 1 - y)
                    if edge == 0 and w >= 3 and h >= 3:
                        c = r[1]
                    elif edge == 1 and w >= 5 and h >= 5:
                        c = r[2]
                    else:
                        c = r[3] if (x + y) % 3 != 0 else r[2]
                    em[y, x] = True
                elif kind == "matte":
                    # Pure dark shadow silhouette with minimal value separation
                    c = r[2] if y == 0 else r[0] if y == h - 1 else r[1]
                elif kind == "orb_core":
                    # Deep dark core with faint glowing center glyph
                    dx = abs(x - (w - 1) * 0.5) / max(1.0, w * 0.5)
                    dy = abs(y - (h - 1) * 0.5) / max(1.0, h * 0.5)
                    d = max(dx, dy)
                    c = r[3] if d < 0.35 else r[2] if d < 0.65 else r[1] if d < 0.85 else r[0]

                # Crisp 1px emissive cyan armor trim bands (applied cleanly where requested)
                is_trim = False
                if trim_top and y == 0:
                    is_trim = True
                if trim_bot and y == h - 1:
                    is_trim = True
                if trim_sides and (x == 0 or x == w - 1):
                    is_trim = True
                if is_trim:
                    c = tr[3] if (x % 3 == 0 or y == 0) else tr[2]
                    em[y, x] = True

                arr[y, x] = (*c, 255)
        return self.put_rgba(arr, em)

    def paint_box(
        self,
        size: Sequence[float],
        ppu: float = 1.0,
        ramp: str = "armor",
        kind: str = "armor",
        faces: Iterable[str] = FACES,
        seed: int = 0,
        trim_map: Optional[Dict[str, Tuple[bool, bool, bool]]] = None,
    ) -> Dict[str, dict]:
        """Allocates per-face UVs scaled strictly by `ppu` (integer pixels, zero density mismatch)."""
        out: Dict[str, dict] = {f: dict(NULL_FACE) for f in FACES}
        for fi, f in enumerate(faces):
            fw, fh = face_dims(size, f)
            pw = max(1, int(round(fw * ppu)))
            ph = max(1, int(round(fh * ppu)))
            tt, tb, ts = (trim_map or {}).get(f, (False, False, False))
            uv = self.panel(pw, ph, ramp=ramp, kind=kind, trim_top=tt, trim_bot=tb, trim_sides=ts, seed=seed + fi * 3)
            out[f] = {"uv": uv, "texture": 0}
        return out

    def smoke_wisp(self, w: int, h: int, shape: str = "horn", ramp: str = "smoke", flip_x: bool = False) -> List[int]:
        """Alpha-cutout jagged dark shadow smoke plane (0-thickness, hard pixel edges, NO soft blurry box!)."""
        w, h = max(4, int(w)), max(4, int(h))
        r = _RAMP_RGB[ramp]
        arr = np.zeros((h, w, 4), dtype=np.uint8)

        for y in range(h):
            ty = y / max(1, h - 1)  # 0=top, 1=bottom
            for x in range(w):
                tx = x / max(1, w - 1)  # 0=left, 1=right
                solid = False
                tone = 1
                if shape == "horn":
                    # Swept-back tapering smoke horn (thick base bottom-left, jagged tapering curl up-right)
                    center = 0.20 + 0.62 * (1.0 - ty) ** 1.15 + 0.08 * math.sin(ty * 9.0)
                    half = max(0.06, 0.26 * (ty ** 0.72))
                    if abs(tx - center) <= half and ty >= 0.05:
                        solid = True
                        tone = 0 if abs(tx - center) > half * 0.62 else (2 if ty < 0.35 else 1)
                    # detached 1px shadow ember curl near tip
                    if 0.0 <= ty <= 0.16 and abs(tx - (0.86 - ty * 0.4)) < 0.055:
                        solid = True
                        tone = 1
                elif shape == "plume":
                    # Vertical tattered helm crest / flame-like smoke tuft
                    center = 0.5 + 0.10 * math.sin(ty * 7.5)
                    half = 0.42 * (ty ** 0.55) * (0.72 + 0.28 * math.sin(ty * 13.0))
                    # notched cutouts
                    notch = (ty < 0.55 and abs(tx - center) < 0.10 and math.sin(ty * 16.0) > 0.35)
                    if abs(tx - center) <= half and not notch and ty >= 0.04:
                        solid = True
                        tone = 2 if (ty < 0.35 and abs(tx - center) < half * 0.4) else (0 if abs(tx - center) > half * 0.65 else 1)
                elif shape == "cloak":
                    # Tattered hanging cloak / tail banner (ragged bottom teeth)
                    jag = 0.70 + 0.26 * math.sin(tx * math.pi * 5.0 + 0.4) + 0.08 * math.cos(tx * 17.0)
                    half_w = 0.46 - 0.06 * (1.0 - ty)
                    if abs(tx - 0.5) <= half_w and ty <= jag:
                        solid = True
                        fold = x % 3
                        tone = 0 if (ty > jag - 0.14 or fold == 0) else (2 if fold == 1 and ty < 0.6 else 1)
                elif shape == "burst_rib":
                    # Arched hollow smoke cage rib for Shadow Burst dome (bottom grounded, ragged vertical teeth!)
                    dx = (tx - 0.5) * 2.0
                    arch_top = 1.0 - math.sqrt(max(0.0, 1.0 - dx * dx))
                    if abs(dx) <= 0.96 and ty >= arch_top + 0.02:
                        # vertical jagged slit cutouts creating unmistakable smoky ribs
                        rib_wave = math.sin(tx * math.pi * 7.0)
                        if ty < arch_top + 0.18 or rib_wave > -0.25 or (ty > 0.80 and abs(dx) > 0.35):
                            solid = True
                            if ty < arch_top + 0.14:
                                tone = 3  # crisp dusty slate crown edge
                            elif rib_wave > 0.45:
                                tone = 2
                            else:
                                tone = 0 if ty > 0.72 else 1
                elif shape == "guard_horn":
                    # Upward-curling smoky horn sprouting outward from greatsword crossguard (base at bottom-left)
                    center_y = 0.82 - 0.68 * (tx ** 0.9) + 0.08 * math.sin(tx * 8.0)
                    half_h = max(0.06, 0.24 * (1.0 - tx) ** 0.75)
                    if abs(ty - center_y) <= half_h and tx <= 0.96:
                        solid = True
                        tone = 0 if abs(ty - center_y) > half_h * 0.6 else (2 if tx > 0.6 else 1)
                    # detached upper dark wisp curl
                    if 0.12 <= ty <= 0.36 and 0.66 <= tx <= 0.84 and abs((tx - 0.75) + (ty - 0.24) * 0.6) < 0.06:
                        solid = True
                        tone = 1
                elif shape == "tail_s":
                    # Horizontal tapering S-curve smoke tail (thick at left tx=0, wispy tip at tx=1)
                    cy = 0.50 + 0.18 * math.sin(tx * math.pi * 2.0 - 0.4)
                    half_h = max(0.04, 0.36 * ((1.0 - tx) ** 0.82))
                    if abs(ty - cy) <= half_h and tx <= 0.98:
                        solid = True
                        tone = 0 if ty > cy + half_h * 0.45 else (2 if tx < 0.35 and ty < cy else 1)
                        # faint cyan wisp pixel near base
                elif shape == "wave_wall":
                    # Translucent vertical square wave wall (clean flat top rim, wispy bottom fade)
                    if 0.04 <= ty <= 0.98:
                        alpha = 205 if ty < 0.14 else int(round(175 - (ty - 0.14) * 115))
                        # vertical wisps
                        streak = (x % 4 == 1) and ty < 0.82
                        col = r[3] if ty < 0.12 else (r[2] if streak else r[1] if ty < 0.55 else r[0])
                        arr[y, x] = (*col, max(45, min(225, alpha)))
                    continue
                elif shape == "spark":
                    # Crisp 4-point cyan diamond slash/spark
                    d = abs(tx - 0.5) ** 0.68 + abs(ty - 0.5) ** 0.68
                    if d < 0.72:
                        solid = True
                        tone = 3 if d < 0.34 else 2 if d < 0.55 else 1
                if solid:
                    arr[y, x] = (*r[tone], 255)
        if flip_x:
            arr = arr[:, ::-1, :].copy()
        em = None
        if ramp == "cyan":
            em = arr[:, :, 3] > 128
        return self.put_rgba(arr, em)

    def wing_membrane(self, w: int, h: int, stage: str = "inner", flip_x: bool = False) -> List[int]:
        """Seamless 3-stage seafoam-cyan bat wing membrane with dark diagonal finger ribs."""
        w, h = max(6, int(w)), max(6, int(h))
        mc = _RAMP_RGB["membrane"]
        bone = _RAMP_RGB["charcoal"]
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        em = np.zeros((h, w), dtype=bool)

        for y in range(h):
            ty = y / max(1, h - 1)  # 0=leading spar edge (top), 1=trailing scalloped edge (bottom)
            for x in range(w):
                tx = x / max(1, w - 1)  # 0=body side, 1=wingtip side
                if stage == "inner":
                    # Full-height inner membrane attached cleanly along leading spar & body flank
                    scallop = 0.94 - 0.12 * math.sin(tx * math.pi)
                    in_shape = ty <= scallop
                    rib = (abs(tx - 0.52 - ty * 0.14) < 0.045) or (tx < 0.05)
                elif stage == "mid":
                    # Broad mid membrane with twin dramatic scallops
                    scallop = 0.96 - 0.16 * abs(math.sin(tx * math.pi * 2.0))
                    in_shape = ty <= scallop
                    rib = (abs(tx - 0.04 - ty * 0.08) < 0.042) or (abs(tx - 0.50 - ty * 0.12) < 0.042) or (abs(tx - 0.94) < 0.042)
                else:  # "tip" — tapered pointed wingtip (full height at tx=0, razor point at tx=1,ty=0.05)
                    max_ty = max(0.0, (1.0 - tx) ** 0.92 * (0.94 - 0.14 * math.sin(tx * math.pi * 1.4)))
                    in_shape = ty <= max_ty
                    rib = (abs(tx - 0.05 - ty * 0.18) < 0.045) or (ty > max_ty - 0.07 and max_ty > 0.12)
                if not in_shape:
                    continue
                if rib or ty < 0.06:
                    c = bone[1] if ty < 0.5 else bone[0]
                    arr[y, x] = (*c, 255)
                else:
                    # Clean pixel-banded seafoam-cyan glow gradient (brighter toward mid-lower membrane)
                    band = ty * 0.65 + (1.0 - abs(tx - 0.5)) * 0.35
                    if band > 0.62:
                        c = mc[3]
                        em[y, x] = True
                    elif band > 0.36:
                        c = mc[2]
                        em[y, x] = True
                    elif band > 0.18:
                        c = mc[1]
                    else:
                        c = mc[0]
                    # Subtle horizontal tonal stripe matching pixel-art bat membranes
                    if (y % 4 == 0) and band > 0.25:
                        c = lerp_rgb(c, mc[1], 0.35)
                    arr[y, x] = (*c, 255)
        if flip_x:
            arr = arr[:, ::-1, :].copy()
            em = em[:, ::-1].copy()
        return self.put_rgba(arr, em)

    def blade_panel(self, w: int, h: int, tip_taper: bool = False) -> List[int]:
        """Broad greatsword blade transitioning smoothly from dark charcoal hilt-end into glowing seafoam-cyan edges & point."""
        w, h = max(4, int(w)), max(4, int(h))
        ch = _RAMP_RGB["charcoal"]
        cy = _RAMP_RGB["cyan"]
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        em = np.zeros((h, w), dtype=bool)
        for y in range(h):
            ty = y / max(1, h - 1)  # 0=top (near guard), 1=bottom (sharp downward point)
            half_max = (1.0 - ty) * 0.96 if tip_taper else 1.0
            for x in range(w):
                nx = abs(((x + 0.5) / w) * 2.0 - 1.0)
                if nx > half_max:
                    continue
                if tip_taper:
                    # Seamless razor point glow
                    if nx > half_max - 0.34 or ty > 0.52:
                        c = cy[3] if nx > half_max - 0.16 or ty > 0.72 else cy[2]
                        em[y, x] = True
                    else:
                        c = cy[1] if ty > 0.22 else ch[2]
                        em[y, x] = ty > 0.22
                else:
                    # Vertical transition: charcoal near guard (top) -> seafoam-cyan cutting edges & lower body
                    glow_t = max(0.0, (ty - 0.12) / 0.88)
                    is_edge = nx > 0.64
                    if is_edge:
                        c = cy[3] if glow_t > 0.35 else cy[2] if glow_t > 0.08 else cy[1]
                        em[y, x] = True
                    elif nx > 0.28:
                        if glow_t > 0.55:
                            c = cy[2]
                            em[y, x] = True
                        elif glow_t > 0.25:
                            c = cy[1]
                        else:
                            c = ch[2]
                    else:
                        # dark center fuller ridge
                        c = cy[1] if glow_t > 0.72 else ch[1] if glow_t > 0.28 else ch[0]
                        if glow_t > 0.78:
                            em[y, x] = True
                arr[y, x] = (*c, 255)
        return self.put_rgba(arr, em)

    def to_data_uri(self) -> str:
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

    def save_pair(self, base_path: Path):
        base_path.parent.mkdir(parents=True, exist_ok=True)
        self.img.save(base_path.with_suffix(".png"))
        if self.emit.getbbox():
            self.emit.save(base_path.parent / (base_path.stem + "_e.png"))


# ---------------------------------------------------------------------------
# Blockbench 5.0 Model Builder
# ---------------------------------------------------------------------------
class Model5:
    def __init__(self, name: str, atlas: PixelAtlas, model_format: str = "free"):
        self.name = name
        self.atlas = atlas
        self.format = model_format
        self.elements: List[dict] = []
        self.outliner: List[dict] = []
        self.groups: Dict[str, dict] = {}
        self.anims: List[dict] = []
        self.display: Optional[dict] = None

    def group(self, name: str, pivot: Sequence[float], parent: Optional[str] = None, rotation=(0, 0, 0)) -> str:
        if name in self.groups:
            raise ValueError(f"Duplicate group {name} in {self.name}")
        g = {
            "name": name,
            "origin": [round(float(v), 3) for v in pivot],
            "rotation": [round(float(v), 3) for v in rotation],
            "uuid": uid(),
            "children": [],
            "color": 5,
        }
        (self.groups[parent]["children"] if parent else self.outliner).append(g)
        self.groups[name] = g
        return name

    def cube(
        self,
        group: str,
        name: str,
        frm: Sequence[float],
        to: Sequence[float],
        faces: Dict[str, dict],
        origin: Optional[Sequence[float]] = None,
        rotation: Sequence[float] = (0, 0, 0),
        inflate: float = 0.0,
        light_emission: int = 0,
    ) -> str:
        f = [round(float(v), 3) for v in frm]
        t = [round(float(v), 3) for v in to]
        o = [round(float(v), 3) for v in (origin if origin is not None else [(f[i] + t[i]) * 0.5 for i in range(3)])]
        r = [round(float(v), 3) for v in rotation]
        full_faces = {fn: (dict(faces[fn]) if fn in faces else dict(NULL_FACE)) for fn in FACES}
        el = {
            "name": name,
            "type": "cube",
            "uuid": uid(),
            "from": f,
            "to": t,
            "origin": o,
            "rotation": r,
            "inflate": round(float(inflate), 3),
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "autouv": 0,
            "color": 0,
            "faces": full_faces,
        }
        if light_emission:
            el["light_emission"] = int(max(0, min(15, light_emission)))
        self.elements.append(el)
        self.groups[group]["children"].append(el["uuid"])
        return el["uuid"]

    def box(
        self,
        group: str,
        name: str,
        frm: Sequence[float],
        to: Sequence[float],
        ppu: float = 1.0,
        ramp: str = "armor",
        kind: str = "armor",
        origin: Optional[Sequence[float]] = None,
        rotation: Sequence[float] = (0, 0, 0),
        inflate: float = 0.0,
        light_emission: int = 0,
        seed: int = 0,
        trim_map: Optional[Dict[str, Tuple[bool, bool, bool]]] = None,
        omit_faces: Sequence[str] = (),
    ) -> str:
        size = [to[i] - frm[i] for i in range(3)]
        active = [f for f in FACES if f not in omit_faces]
        faces = self.atlas.paint_box(size, ppu=ppu, ramp=ramp, kind=kind, faces=active, seed=seed, trim_map=trim_map)
        return self.cube(group, name, frm, to, faces, origin=origin, rotation=rotation, inflate=inflate, light_emission=light_emission)

    def plane(
        self,
        group: str,
        name: str,
        frm: Sequence[float],
        to: Sequence[float],
        uv: Sequence[float],
        axis: str = "z",
        origin: Optional[Sequence[float]] = None,
        rotation: Sequence[float] = (0, 0, 0),
        flip_back_u: bool = False,
        light_emission: int = 0,
    ) -> str:
        """Zero-thickness double-sided alpha-cutout plane with hidden thin edges (`texture: None`)."""
        f = [float(v) for v in frm]
        t = [float(v) for v in to]
        ax_i = "xyz".index(axis)
        t[ax_i] = f[ax_i]
        u0, v0, u1, v1 = [int(round(v)) for v in uv]
        front_uv = [u0, v0, u1, v1]
        back_uv = [u1, v0, u0, v1] if flip_back_u else [u0, v0, u1, v1]
        pair = {"z": ("north", "south"), "x": ("east", "west"), "y": ("up", "down")}[axis]
        faces = {fn: dict(NULL_FACE) for fn in FACES}
        faces[pair[0]] = {"uv": front_uv, "texture": 0}
        faces[pair[1]] = {"uv": back_uv, "texture": 0}
        return self.cube(group, name, f, t, faces, origin=origin, rotation=rotation, light_emission=light_emission)

    def locator(self, group: str, name: str, position: Sequence[float]) -> str:
        el = {
            "name": name,
            "type": "locator",
            "uuid": uid(),
            "position": [round(float(v), 3) for v in position],
            "rotation": [0, 0, 0],
        }
        self.elements.append(el)
        self.groups[group]["children"].append(el["uuid"])
        return el["uuid"]

    def animation(self, name: str, length: float, loop: str = "loop", tracks: Optional[dict] = None, snapping: int = 20):
        snapped_len = round(round(float(length) * snapping) / snapping, 4)
        animators = {}
        for bone, chans in (tracks or {}).items():
            if bone not in self.groups:
                raise KeyError(f"Animation '{name}' targets unknown bone '{bone}' in {self.name}")
            dedup = {}
            for ch, pts in chans.items():
                for pt in pts:
                    t_raw, xyz = pt[0], pt[1]
                    mode = pt[2] if len(pt) > 2 else "linear"
                    t_snap = round(round(float(t_raw) * snapping) / snapping, 4)
                    dedup[(ch, t_snap)] = {
                        "channel": ch,
                        "time": t_snap,
                        "interpolation": mode,
                        "uuid": uid(),
                        "color": -1,
                        "data_points": [{"x": str(round(xyz[0], 3)), "y": str(round(xyz[1], 3)), "z": str(round(xyz[2], 3))}],
                    }
            kfs = [dedup[k] for k in sorted(dedup.keys())]
            animators[self.groups[bone]["uuid"]] = {"name": bone, "type": "bone", "keyframes": kfs}
        self.anims.append({
            "uuid": uid(),
            "name": name,
            "loop": loop,
            "override": False,
            "length": snapped_len,
            "snapping": snapping,
            "selected": False,
            "saved": False,
            "path": "",
            "anim_time_update": "",
            "blend_weight": "",
            "start_delay": "",
            "loop_delay": "",
            "animators": animators,
        })

    def to_dict(self) -> dict:
        groups_v5 = []

        def conv(nodes):
            out = []
            for n in nodes:
                if isinstance(n, dict):
                    groups_v5.append({
                        "name": n["name"],
                        "origin": n["origin"],
                        "rotation": n["rotation"],
                        "bedrock_binding": "",
                        "color": n.get("color", 5),
                        "uuid": n["uuid"],
                        "export": True,
                        "mirror_uv": False,
                        "isOpen": True,
                        "locked": False,
                        "visibility": True,
                        "autouv": 0,
                    })
                    out.append({"uuid": n["uuid"], "isOpen": True, "children": conv(n["children"])})
                else:
                    out.append(n)
            return out

        outliner_v5 = conv(self.outliner)
        doc = {
            "meta": {"format_version": "5.0", "model_format": self.format, "box_uv": False},
            "name": self.name,
            "model_identifier": self.name,
            "visible_box": [1, 1, 0],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": {"width": self.atlas.w, "height": self.atlas.h},
            "elements": self.elements,
            "groups": groups_v5,
            "outliner": outliner_v5,
            "animations": self.anims,
            "textures": [{
                "path": "",
                "name": f"{self.name}.png",
                "folder": "item" if self.format == "java_block" else "",
                "namespace": "shadowmancer",
                "id": "0",
                "width": self.atlas.w,
                "height": self.atlas.h,
                "uv_width": self.atlas.w,
                "uv_height": self.atlas.h,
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
                "uuid": uid(),
                "relative_path": f"{self.name}.png",
                "source": self.atlas.to_data_uri(),
            }],
        }
        if self.display:
            doc["display"] = self.display
        return doc

    def save(self, copy_to_bm: bool = False) -> Path:
        MODELS_DIR.mkdir(parents=True, exist_ok=True)
        path = MODELS_DIR / f"{self.name}.bbmodel"
        path.write_text(json.dumps(self.to_dict(), indent=2), encoding="utf-8")
        self.atlas.save_pair(MODELS_DIR / self.name)
        if copy_to_bm:
            BM_DIR.mkdir(parents=True, exist_ok=True)
            shutil.copy2(path, BM_DIR / f"{self.name}.bbmodel")
        return path
