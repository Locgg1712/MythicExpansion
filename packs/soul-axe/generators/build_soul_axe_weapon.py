#!/usr/bin/env python3
"""build_soul_axe_weapon.py — True-3D Blockbench 5.0 Asymmetrical Soul Axe (v2).

Redesigned from observed MCModels #17713 gallery images (step_6_shot_1 & shot_3)
using 100% original geometry and Spectral Emerald-Mint + Pitch-Black Ink palette:
  - Asymmetrical double-headed crescent greataxe:
      * Right/+X blade: broader, sweeping high horn + pronounced lower hooked beard
      * Left/-X blade: narrower, sharper, swept higher for agile anime silhouette
  - Dark obsidian interior plates with glowing mint-emerald pixel notches and
    continuous bright mint outer cutting edge
  - Crisp square-framed glowing emerald-mint diamond core + smaller matching neck diamond
  - Dark pixel-art chains connecting inner blade wings toward the shaft neck
  - 4 tiny hollow cyan-bordered floating square motes around the blades (float_ prefixed)
  - Slender dark shaft with continuous glowing mint center inlay + explicit 'grip' (Y=0..7)
  - Matching mint-framed diamond pommel crystal
  - 256x256 uniform 2 px/u atlas + emissive _e.png
  - Strictly portable Java constraints ([-15.9, 31.9], single-axis {-45,-22.5,0,22.5,45})
"""
import base64
import io
import json
import math
import sys
import uuid as _uuid
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / ".agents" / "skills" / "mc-classpack-recreation" / "scripts"))
import bbmodel_studio as studio  # noqa: E402

PACK_DIR = Path(__file__).resolve().parents[1]
MODELS_DIR = PACK_DIR / "models"
RENDERS_DIR = PACK_DIR / "renders"

# Spectral Emerald-Mint vs Pitch-Black Ink palette (from observed gallery stills)
C = {
    "T": (0, 0, 0, 0),
    "K": (5, 9, 8, 255),         # Pitch-black ink outline / deep recess
    "O": (12, 22, 19, 255),      # Deep ink charcoal / obsidian body
    "M": (24, 40, 35, 255),      # Dark pine-slate bevel
    "S": (42, 68, 60, 255),      # Cold obsidian rim highlight
    "G": (18, 28, 25, 255),      # Grip dark leather
    "L": (38, 56, 50, 255),      # Grip highlight
    "F": (12, 51, 38, 255),      # Deep forest emerald
    "D": (16, 108, 78, 255),     # Dark emerald teal
    "C": (26, 229, 160, 255),    # Spectral emerald primary
    "B": (66, 245, 196, 255),    # Mint-emerald bright
    "P": (140, 255, 228, 255),   # Pale mint aqua
    "E": (212, 255, 245, 255),   # Mint specular highlight
    "W": (255, 255, 255, 255),   # Pure glint
}
EMIT_KEYS = {"C", "B", "P", "E", "W"}
ALLOWED_ANGLES = {-45.0, -22.5, 0.0, 22.5, 45.0}


def uid():
    return str(_uuid.uuid4())


def _clamp_bb(v):
    return round(max(-15.9, min(31.9, float(v))), 3)


class PixelAtlas256:
    """Uniform 4 px/u integer-packed 256x256 pixel-art atlas + separate emissive map."""

    def __init__(self, w=256, h=256, px_per_u=4.0):
        self.w, self.h = w, h
        self.px_per_u = px_per_u
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.px = self.img.load()
        self.epx = self.emit.load()
        self._x = 1
        self._y = 1
        self._row_h = 0

    def alloc(self, w, h):
        w, h = max(1, int(w)), max(1, int(h))
        if self._x + w + 1 > self.w:
            self._x = 1
            self._y += self._row_h + 1
            self._row_h = 0
        if self._y + h + 1 > self.h:
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow allocating {w}x{h}")
        x, y = self._x, self._y
        self._x += w + 1
        self._row_h = max(self._row_h, h)
        return x, y

    def set_pix(self, x, y, key):
        col = C[key]
        self.px[x, y] = col
        if key in EMIT_KEYS:
            self.epx[x, y] = col

    def paint_crescent_blade_sprite(self, w_u, h_u, side="right"):
        """Paint an alpha-cutout sculpted anime crescent axe blade (pure 0/255 alpha)."""
        sw = max(1, int(round(w_u * self.px_per_u)))
        sh = max(1, int(round(h_u * self.px_per_u)))
        x0, y0 = self.alloc(sw, sh)

        def _interp(pts, t):
            if t <= pts[0][0]:
                return pts[0][1]
            for i in range(len(pts) - 1):
                t0, v0 = pts[i]
                t1, v1 = pts[i + 1]
                if t <= t1:
                    f = (t - t0) / max(1e-6, (t1 - t0))
                    # Smoothstep blend for organic swept anime curves
                    fs = f * f * (3.0 - 2.0 * f)
                    return v0 + (v1 - v0) * (0.45 * f + 0.55 * fs)
            return pts[-1][1]

        if side == "right":
            # Broader primary crescent: high sweeping horn (top) + deep concave belly + hooked beard (bottom)
            outer_pts = [
                (0.00, 0.08), (0.05, 0.28), (0.14, 0.56), (0.28, 0.80),
                (0.42, 0.94), (0.54, 0.97), (0.68, 0.90), (0.81, 0.72),
                (0.91, 0.44), (0.97, 0.20), (1.00, 0.05),
            ]
            inner_pts = [
                (0.00, 0.08), (0.07, 0.14), (0.16, 0.26), (0.26, 0.34),
                (0.35, 0.22), (0.44, 0.12), (0.53, 0.12), (0.62, 0.26),
                (0.72, 0.36), (0.82, 0.32), (0.92, 0.18), (1.00, 0.05),
            ]
            edge_w_base = 0.135
            rune_centers = [(0.62, 0.34, 0.080, 0.072), (0.64, 0.57, 0.072, 0.062)]
            cutout_hole = (0.34, 0.48, 0.052, 0.038)
        else:
            # Narrower, sharper, higher-swept agile crescent blade
            outer_pts = [
                (0.00, 0.06), (0.06, 0.28), (0.16, 0.58), (0.30, 0.82),
                (0.45, 0.96), (0.58, 0.94), (0.72, 0.78), (0.85, 0.50),
                (0.94, 0.24), (1.00, 0.06),
            ]
            inner_pts = [
                (0.00, 0.06), (0.08, 0.14), (0.18, 0.28), (0.30, 0.35),
                (0.40, 0.20), (0.49, 0.14), (0.58, 0.26), (0.70, 0.36),
                (0.82, 0.30), (0.92, 0.16), (1.00, 0.06),
            ]
            edge_w_base = 0.145
            rune_centers = [(0.64, 0.36, 0.072, 0.068), (0.60, 0.59, 0.062, 0.055)]
            cutout_hole = (0.35, 0.49, 0.048, 0.036)

        # Build crisp boolean mask first for exact distance-to-edge bevel/ink shading
        mask = [[False] * sw for _ in range(sh)]
        uo_row = [0.0] * sh
        ui_row = [0.0] * sh
        for py in range(sh):
            vn = (py + 0.5) / sh
            uo = _interp(outer_pts, vn)
            ui = _interp(inner_pts, vn)
            uo_row[py] = uo
            ui_row[py] = ui
            for px in range(sw):
                xn = (px + 0.5) / sw
                u = xn if side == "right" else (1.0 - xn)
                if ui <= u <= uo and (uo - ui) > 0.015:
                    # Punch a crisp small stylized diamond cutout inside the blade root
                    cx_h, cy_h, rx_h, ry_h = cutout_hole
                    if abs(u - cx_h) / rx_h + abs(vn - cy_h) / ry_h < 1.0:
                        continue
                    mask[py][px] = True

        for py in range(sh):
            vn = (py + 0.5) / sh
            uo = uo_row[py]
            ui = ui_row[py]
            span = max(0.02, uo - ui)
            edge_w = edge_w_base * (0.70 + 0.45 * min(1.0, span / 0.55))
            # Horn/beard tips glow brighter pale mint/white
            tip_boost = 1.0 if (vn < 0.14 or vn > 0.86) else 0.0
            for px in range(sw):
                if not mask[py][px]:
                    continue
                xn = (px + 0.5) / sw
                u = xn if side == "right" else (1.0 - xn)
                d_out = uo - u
                d_in = u - ui
                pos = d_in / span  # 0=inner edge, 1=outer cutting edge

                # Check 4-neighbor boundary for crisp pixel-art outline
                is_border = (
                    px == 0 or px == sw - 1 or py == 0 or py == sh - 1
                    or not mask[py][px - 1] or not mask[py][px + 1]
                    or not mask[py - 1][px] or not mask[py + 1][px]
                )
                is_hole_rim = False
                cx_h, cy_h, rx_h, ry_h = cutout_hole
                if abs(u - cx_h) / (rx_h + 0.032) + abs(vn - cy_h) / (ry_h + 0.024) < 1.0:
                    is_hole_rim = True

                # Glowing emerald-mint rune notches recessed inside the obsidian blade
                in_rune = 0
                for ru, rv, rrw, rrh in rune_centers:
                    md = abs(u - ru) / rrw + abs(vn - rv) / rrh
                    if md < 0.58:
                        in_rune = 2
                    elif md < 0.98:
                        in_rune = max(in_rune, 1)

                # Outer cutting arc: emerald-mint rim outside -> white-mint specular core ridge -> ink separator
                if tip_boost > 0.5 and d_out < edge_w * 1.45:
                    if d_out < 0.028:
                        k = "B"
                    elif d_out < 0.068 or vn < 0.045 or vn > 0.955:
                        k = "E" if vn < 0.08 or vn > 0.92 else "W"
                    elif d_out < edge_w * 0.85:
                        k = "P"
                    else:
                        k = "B"
                elif d_out < 0.026:
                    k = "B"
                elif d_out < edge_w * 0.42:
                    k = "W" if (0.34 < vn < 0.62 and 0.026 <= d_out < 0.056) else "E"
                elif d_out < edge_w * 0.82:
                    k = "P"
                elif d_out < edge_w * 1.12:
                    k = "B"
                elif d_out < edge_w * 1.38:
                    k = "C"
                elif d_out < edge_w * 1.62:
                    # Crisp pitch-black ink separator between razor glow and obsidian body
                    k = "K"
                elif is_hole_rim:
                    k = "B" if is_border else "C"
                elif is_border:
                    # Dark ink border on inner concave curve with subtle slate bevel catch
                    k = "K"
                elif in_rune == 2:
                    k = "P" if vn < 0.48 else "B"
                elif in_rune == 1:
                    k = "C" if (0.28 < vn < 0.66) else "D"
                elif abs(pos - 0.68) < 0.055 and 0.14 < vn < 0.86:
                    # Subtle forged obsidian fuller bevel groove
                    k = "D" if (0.24 < vn < 0.76) else "F"
                elif abs(pos - 0.32) < 0.06 and 0.18 < vn < 0.82:
                    k = "S" if vn < 0.48 else "M"
                elif d_in < 0.065:
                    k = "M" if vn < 0.50 else "K"
                else:
                    # Clean cel-shaded obsidian interior gradient (zero diagonal Moire noise!)
                    if vn < 0.34 and pos > 0.42:
                        k = "S" if pos > 0.58 else "M"
                    elif vn < 0.58:
                        k = "M" if pos < 0.48 else "O"
                    elif vn < 0.80:
                        k = "O"
                    else:
                        k = "K"

                self.set_pix(x0 + px, y0 + py, k)

        return [x0, y0, x0 + sw, y0 + sh]

    def paint_box(self, size_u, style="obsidian"):
        sw = max(1, int(round(size_u[0] * self.px_per_u)))
        sh = max(1, int(round(size_u[1] * self.px_per_u)))
        sd = max(1, int(round(size_u[2] * self.px_per_u)))
        dims = {
            "north": (sw, sh), "south": (sw, sh),
            "east": (sd, sh), "west": (sd, sh),
            "up": (sw, sd), "down": (sw, sd),
        }
        uvs = {}
        for fn, (fw, fh) in dims.items():
            x0, y0 = self.alloc(fw, fh)
            is_side = fn in ("east", "west", "up", "down")
            for py in range(fh):
                for px in range(fw):
                    k = self._sample(style, px, py, fw, fh, fn, is_side)
                    self.set_pix(x0 + px, y0 + py, k)
            uvs[fn] = [x0, y0, x0 + fw, y0 + fh]
        return uvs

    def _sample(self, style, x, y, w, h, fn, is_side):
        on_edge = (x == 0 or y == 0 or x == w - 1 or y == h - 1)
        on_tl = (x == 0 or y == 0)
        on_br = (x == w - 1 or y == h - 1)
        nx = (x + 0.5) / w
        ny = (y + 0.5) / h
        manh = (abs(nx - 0.5) + abs(ny - 0.5)) * 2.0

        if style == "shaft_inlay":
            # Dark obsidian shaft with continuous glowing mint-emerald center line
            if fn in ("up", "down"):
                return "C" if (x == w // 2 and y == h // 2) else "O"
            if x == w // 2 or (w >= 3 and abs(nx - 0.5) < 0.24):
                return "B" if (y % 7 in (2, 3)) else "C"
            return "M" if (x == 0 and y % 5 == 1) else ("K" if x == w - 1 else "O")

        if style == "grip":
            if fn in ("up", "down"):
                return "C" if (x == w // 2 and y == h // 2) else "G"
            if y % 4 == 0:
                return "D" if (x == w // 2) else "K"
            if x == w // 2 and w >= 3:
                return "C"
            return "L" if (x == 0) else "G"

        if style == "obsidian":
            if on_edge:
                return "K" if on_br else ("S" if (not is_side and on_tl) else "M")
            if is_side:
                return "M" if ny < 0.45 else "O"
            return "M" if (nx + ny) < 0.85 else "O"

        if style == "chain":
            # Dark obsidian pixel chain link with subtle emerald edge catch
            if (x + y) % 2 == 0:
                return "K" if on_edge else "S"
            return "M" if not on_br else "K"

        if style == "blade_body":
            # Deep obsidian inner blade with clean forged bevel & recessed emerald fuller groove
            if on_edge:
                return "K" if on_br else ("S" if (not is_side and on_tl) else "K")
            if is_side:
                return "D" if ny < 0.35 else "O"
            if 0.54 < nx < 0.72 and 0.18 < ny < 0.82:
                return "C" if (0.60 < nx < 0.66 and 0.24 < ny < 0.76) else "D"
            if 0.22 < nx < 0.42 and 0.26 < ny < 0.74:
                return "S" if ny < 0.42 else "M"
            return "M" if (nx + ny) < 0.78 else ("K" if ny > 0.82 else "O")

        if style == "mint_edge":
            # Smooth continuous radiant mint-aqua outer crescent cutting arc (no checker dither)
            if is_side:
                return "P" if nx < 0.5 else "B"
            if on_tl and x == 0 and y == 0:
                return "E"
            if nx > 0.68 or ny < 0.22:
                return "P"
            if nx > 0.34:
                return "B"
            if nx > 0.16:
                return "C"
            return "D"

        if style == "mint_tip":
            if is_side:
                return "P" if manh < 0.55 else "B"
            if x == 0 and y == 0:
                return "W"
            if manh < 0.45:
                return "E"
            return "P" if on_tl else "B"

        if style == "framed_gem":
            # Signature framed diamond: bright mint outer frame -> dark ink channel -> smooth faceted emerald gem (no + cross!)
            if on_edge:
                return "B" if on_tl else "C"
            if (x == 1 or y == 1 or x == w - 2 or y == h - 2) and w >= 5 and h >= 5:
                return "K"
            if nx < 0.52 and ny < 0.52:
                return "E" if manh < 0.38 else "P"
            if manh < 0.46:
                return "P"
            if manh < 0.72:
                return "B"
            return "C"

        if style == "hollow_mote":
            # Tiny floating hollow square: glowing mint border with pitch-black pixel center
            if on_edge or w <= 2 or h <= 2:
                return "P" if on_tl else "C"
            return "K"

        return "O"

    def save_pair(self, png_path):
        self.img.save(png_path)
        self.emit.save(str(png_path).replace(".png", "_e.png"))

    def png_b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")


def build_soul_axe():
    atlas = PixelAtlas256(256, 256, px_per_u=4.0)
    elements = []
    groups = []
    outliner = []

    def make_group(name, origin=(8, 8, 8)):
        g_uuid = uid()
        groups.append({
            "name": name, "origin": list(origin), "rotation": [0, 0, 0],
            "color": 0, "uuid": g_uuid, "export": True, "mirror_uv": False,
            "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
        })
        node = {"uuid": g_uuid, "isOpen": True, "children": []}
        outliner.append(node)
        return node

    def add_cube(grp_node, name, f, t, style, rot=None, origin=None, light_emission=0):
        f = [_clamp_bb(v) for v in f]
        t = [_clamp_bb(v) for v in t]
        for i in range(3):
            if t[i] <= f[i]:
                t[i] = _clamp_bb(f[i] + 0.1)
        r = [0.0, 0.0, 0.0] if rot is None else [float(v) for v in rot]
        nz = [(i, v) for i, v in enumerate(r) if abs(v) > 1e-6]
        assert len(nz) <= 1, f"{name}: multi-axis rotation forbidden {r}"
        if nz:
            assert nz[0][1] in ALLOWED_ANGLES, f"{name}: invalid Java rotation {nz[0][1]}"
        orig = [(f[i] + t[i]) * 0.5 for i in range(3)] if origin is None else [float(v) for v in origin]
        sz = [t[i] - f[i] for i in range(3)]
        uvs = atlas.paint_box(sz, style=style)
        faces = {fn: {"uv": uvs[fn], "texture": 0} for fn in ("north", "east", "south", "west", "up", "down")}
        eu = uid()
        el = {
            "name": name, "box_uv": False, "rescale": False, "locked": False,
            "light_emission": int(light_emission), "render_order": "default",
            "allow_mirror_modeling": True, "from": f, "to": t, "autouv": 0,
            "color": 0, "origin": [round(v, 3) for v in orig], "rotation": r,
            "faces": faces, "type": "cube", "uuid": eu,
        }
        elements.append(el)
        grp_node["children"].append(eu)
        return eu

    def add_cutout_plate(grp_node, name, f, t, sprite_uv, light_emission=14):
        f = [_clamp_bb(v) for v in f]
        t = [_clamp_bb(v) for v in t]
        u0, v0, u1, v1 = sprite_uv
        faces = {
            "south": {"uv": [u0, v0, u1, v1], "texture": 0},
            # Mirror horizontally on north so front & back silhouettes match pixel-for-pixel
            "north": {"uv": [u1, v0, u0, v1], "texture": 0},
            "east":  {"uv": [0, 0, 0, 0], "texture": None},
            "west":  {"uv": [0, 0, 0, 0], "texture": None},
            "up":    {"uv": [0, 0, 0, 0], "texture": None},
            "down":  {"uv": [0, 0, 0, 0], "texture": None},
        }
        orig = [(f[i] + t[i]) * 0.5 for i in range(3)]
        eu = uid()
        el = {
            "name": name, "box_uv": False, "rescale": False, "locked": False,
            "light_emission": int(light_emission), "render_order": "default",
            "allow_mirror_modeling": True, "from": f, "to": t, "autouv": 0,
            "color": 0, "origin": [round(v, 3) for v in orig], "rotation": [0.0, 0.0, 0.0],
            "faces": faces, "type": "cube", "uuid": eu,
        }
        elements.append(el)
        grp_node["children"].append(eu)
        return eu

    cx, cz = 8.0, 8.0

    # Allocate tallest crescent sprites FIRST for optimal 256x256 packing
    uv_blade_r = atlas.paint_crescent_blade_sprite(12.2, 22.0, side="right")
    uv_blade_l = atlas.paint_crescent_blade_sprite(10.2, 18.8, side="left")

    # --- 1. Pommel (Y = -12.3 .. -6.5): mint-framed diamond butt crystal ---
    g_pommel = make_group("pommel", (cx, -9.0, cz))
    add_cube(g_pommel, "pommel_collar", [cx - 1.15, -7.8, cz - 1.1], [cx + 1.15, -6.5, cz + 1.1], "obsidian")
    add_cube(g_pommel, "pommel_gem", [cx - 1.8, -11.4, cz - 0.72], [cx + 1.8, -7.8, cz + 0.72],
             "framed_gem", rot=[0, 0, 45.0], origin=[cx, -9.6, cz], light_emission=14)
    add_cube(g_pommel, "pommel_cap", [cx - 0.4, -12.3, cz - 0.4], [cx + 0.4, -11.6, cz + 0.4],
             "mint_tip", light_emission=13)

    # --- 2. Explicit 'grip' group (Y = 0.0 .. 7.0 -> 7u span >= 4u) ---
    g_grip = make_group("grip", (cx, 3.5, cz))
    add_cube(g_grip, "grip_wrap_main", [cx - 0.98, 0.0, cz - 0.98], [cx + 0.98, 7.0, cz + 0.98], "grip")
    add_cube(g_grip, "grip_ring_low", [cx - 1.18, 0.3, cz - 1.18], [cx + 1.18, 1.0, cz + 1.18], "obsidian")
    add_cube(g_grip, "grip_ring_mid", [cx - 1.14, 3.1, cz - 1.14], [cx + 1.14, 3.7, cz + 1.14], "obsidian")
    add_cube(g_grip, "grip_ring_high", [cx - 1.18, 6.0, cz - 1.18], [cx + 1.18, 6.7, cz + 1.18], "obsidian")

    # --- 3. Slender Shaft with Continuous Glowing Mint Center Line ---
    g_shaft = make_group("shaft", (cx, 8.0, cz))
    add_cube(g_shaft, "shaft_lower", [cx - 0.86, -6.5, cz - 0.86], [cx + 0.86, 0.0, cz + 0.86], "shaft_inlay", light_emission=13)
    add_cube(g_shaft, "shaft_upper", [cx - 0.88, 7.0, cz - 0.88], [cx + 0.88, 16.0, cz + 0.88], "shaft_inlay", light_emission=13)
    add_cube(g_shaft, "shaft_collar_1", [cx - 1.12, 10.6, cz - 1.12], [cx + 1.12, 11.4, cz + 1.12], "obsidian")
    add_cube(g_shaft, "shaft_collar_2", [cx - 1.25, 14.2, cz - 1.12], [cx + 1.25, 15.2, cz + 1.12], "obsidian")
    add_cube(g_shaft, "neck_gem", [cx - 1.65, 15.4, cz - 0.90], [cx + 1.65, 18.7, cz + 0.90],
             "framed_gem", rot=[0, 0, 45.0], origin=[cx, 17.05, cz], light_emission=14)
    add_cube(g_shaft, "neck_bridge", [cx - 0.78, 18.2, cz - 0.72], [cx + 0.78, 20.4, cz + 0.72], "obsidian")

    # --- 4. Signature Square-Framed Core Diamond, Chains & Inner Guard Fins ---
    g_core = make_group("soul_core", (cx, 22.0, cz))
    add_cube(g_core, "core_framed_diamond", [cx - 2.35, 19.65, cz - 1.05], [cx + 2.35, 24.35, cz + 1.05],
             "framed_gem", rot=[0, 0, 45.0], origin=[cx, 22.0, cz], light_emission=15)
    add_cube(g_core, "core_inner_jewel", [cx - 1.25, 20.75, cz - 1.32], [cx + 1.25, 23.25, cz + 1.32],
             "mint_tip", rot=[0, 0, 45.0], origin=[cx, 22.0, cz], light_emission=15)
    add_cube(g_core, "core_top_fin", [cx - 0.65, 25.0, cz - 0.56], [cx + 0.65, 27.6, cz + 0.56], "obsidian")
    add_cube(g_core, "core_top_edge", [cx - 0.38, 27.0, cz - 0.36], [cx + 0.38, 28.4, cz + 0.36],
             "mint_tip", light_emission=14)

    # Sturdy forged obsidian-emerald inner struts linking blade wings smoothly into the shaft core
    add_cube(g_core, "chain_right_1", [cx + 1.8, 18.4, cz - 0.48], [cx + 5.8, 19.8, cz + 0.48],
             "obsidian", rot=[0, 0, 22.5], origin=[cx + 2.5, 19.0, cz])
    add_cube(g_core, "chain_right_2", [cx + 1.6, 15.6, cz - 0.48], [cx + 5.6, 16.9, cz + 0.48],
             "obsidian", rot=[0, 0, 22.5], origin=[cx + 2.2, 16.2, cz])
    add_cube(g_core, "chain_left_1", [cx - 5.6, 18.7, cz - 0.48], [cx - 1.8, 20.1, cz + 0.48],
             "obsidian", rot=[0, 0, -22.5], origin=[cx - 2.5, 19.3, cz])
    add_cube(g_core, "chain_left_2", [cx - 5.2, 16.1, cz - 0.48], [cx - 1.6, 17.4, cz + 0.48],
             "obsidian", rot=[0, 0, -22.5], origin=[cx - 2.2, 16.7, cz])

    add_cube(g_core, "guard_fin_r", [cx + 1.0, 14.4, cz - 0.45], [cx + 2.7, 15.6, cz + 0.45],
             "mint_edge", rot=[0, 0, 22.5], origin=[cx + 1.2, 14.8, cz], light_emission=14)
    add_cube(g_core, "guard_fin_l", [cx - 2.7, 14.4, cz - 0.45], [cx - 1.0, 15.6, cz + 0.45],
             "mint_edge", rot=[0, 0, -22.5], origin=[cx - 1.2, 14.8, cz], light_emission=14)

    # --- 5. Sculpted Alpha-Cutout Crescent Blades + 3D Inner Forged Spines ---
    # RIGHT (+X): Broader primary crescent (Y=9.2..31.2)
    g_br = make_group("blade_right", (cx + 7.5, 20.2, cz))
    add_cutout_plate(g_br, "float_br_crescent", [cx + 2.4, 9.2, cz - 0.24], [cx + 14.6, 31.2, cz + 0.24],
                     uv_blade_r, light_emission=14)
    # 3D stepped obsidian spine ribs strictly inside the solid opaque center (u=0.43..0.52)
    add_cube(g_br, "float_br_spine_mid", [cx + 7.75, 17.4, cz - 0.68], [cx + 8.65, 23.0, cz + 0.68], "obsidian")
    add_cube(g_br, "float_br_bevel_up", [cx + 7.65, 22.8, cz - 0.56], [cx + 8.55, 25.4, cz + 0.56],
             "obsidian", rot=[0, 0, -22.5], origin=[cx + 8.1, 23.6, cz])
    add_cube(g_br, "float_br_bevel_low", [cx + 7.65, 15.0, cz - 0.56], [cx + 8.55, 17.6, cz + 0.56],
             "obsidian", rot=[0, 0, 22.5], origin=[cx + 8.1, 16.8, cz])

    # LEFT (-X): Narrower, sharper, higher-swept crescent (Y=12.8..31.6)
    g_bl = make_group("blade_left", (cx - 6.8, 22.2, cz))
    add_cutout_plate(g_bl, "float_bl_crescent", [cx - 12.6, 12.8, cz - 0.24], [cx - 2.4, 31.6, cz + 0.24],
                     uv_blade_l, light_emission=14)
    # 3D stepped obsidian spine ribs strictly inside the solid opaque center (u=0.44..0.52)
    add_cube(g_bl, "float_bl_spine_mid", [cx - 7.65, 19.6, cz - 0.66], [cx - 6.85, 24.8, cz + 0.66], "obsidian")
    add_cube(g_bl, "float_bl_bevel_up", [cx - 7.60, 24.4, cz - 0.54], [cx - 6.80, 26.6, cz + 0.54],
             "obsidian", rot=[0, 0, 22.5], origin=[cx - 7.2, 25.2, cz])
    add_cube(g_bl, "float_bl_bevel_low", [cx - 7.60, 17.8, cz - 0.54], [cx - 6.80, 20.0, cz + 0.54],
             "obsidian", rot=[0, 0, -22.5], origin=[cx - 7.2, 19.2, cz])

    # --- 6. Four Signature Floating Diamond Soul Shards ---
    g_motes = make_group("float_motes", (cx, 22.0, cz))
    add_cube(g_motes, "float_mote_1", [cx + 13.0, 29.0, cz - 0.26], [cx + 13.9, 29.9, cz + 0.26],
             "mint_tip", rot=[0, 0, 45.0], light_emission=15)
    add_cube(g_motes, "float_mote_2", [cx + 12.0, 10.2, cz - 0.26], [cx + 12.9, 11.1, cz + 0.26],
             "mint_tip", rot=[0, 0, 45.0], light_emission=15)
    add_cube(g_motes, "float_mote_3", [cx - 12.0, 29.8, cz - 0.26], [cx - 11.1, 30.7, cz + 0.26],
             "mint_tip", rot=[0, 0, 45.0], light_emission=15)
    add_cube(g_motes, "float_mote_4", [cx - 11.0, 13.2, cz - 0.26], [cx - 10.1, 14.1, cz + 0.26],
             "mint_tip", rot=[0, 0, 45.0], light_emission=15)

    display = {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 4.8, 2.4], "scale": [1.02, 1.06, 1.02]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0], "translation": [0.0, 4.8, 2.4], "scale": [1.02, 1.06, 1.02]},
        "firstperson_righthand": {"rotation": [8, -68, -14], "translation": [-1.8, 3.8, -1.8], "scale": [0.52, 0.54, 0.52]},
        "firstperson_lefthand":  {"rotation": [8, 68, 14], "translation": [-1.8, 3.8, -1.8], "scale": [0.52, 0.54, 0.52]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.8, 0.0], "scale": [0.46, 0.46, 0.46]},
        "gui":    {"rotation": [0, 0, -45], "translation": [-1.2, -1.0, 0.0], "scale": [0.34, 0.34, 0.34]},
        "head":   {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [0.9, 0.9, 0.9]},
        "fixed":  {"rotation": [0, 0, -45], "translation": [-1.0, -0.8, 0.0], "scale": [0.44, 0.44, 0.44]},
    }

    model = {
        "meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False},
        "name": "soul_axe",
        "model_identifier": "soul_axe",
        "visible_box": [2, 3, 1],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": atlas.w, "height": atlas.h},
        "elements": elements,
        "groups": groups,
        "outliner": outliner,
        "textures": [{
            "path": "soul_axe.png", "name": "soul_axe.png", "folder": "item",
            "namespace": "soul_axe", "id": "0",
            "width": atlas.w, "height": atlas.h, "uv_width": atlas.w, "uv_height": atlas.h,
            "particle": False, "use_as_default": False, "layers_enabled": False,
            "sync_to_project": "", "render_mode": "default", "render_sides": "auto",
            "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
            "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": uid(), "relative_path": "soul_axe.png",
            "source": "data:image/png;base64," + atlas.png_b64(),
        }],
        "display": display,
    }
    print(f"Atlas usage: y_end={atlas._y + atlas._row_h}/{atlas.h} (px_per_u={atlas.px_per_u})")
    return model, atlas


def _render_ortho_front_rgba(model, atlas, size=420):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    y_min, y_max = -13.5, 32.5
    x_center, y_center = 8.0, (y_min + y_max) * 0.5
    scale = (size * 0.88) / (y_max - y_min)

    def rot_pt(pt, orig, rot):
        rx, ry, rz = [math.radians(a) for a in rot]
        x, y, z = pt[0] - orig[0], pt[1] - orig[1], pt[2] - orig[2]
        if abs(rx) > 1e-8:
            y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
        if abs(ry) > 1e-8:
            x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
        if abs(rz) > 1e-8:
            x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
        return (x + orig[0], y + orig[1], z + orig[2])

    quads = []
    alb = atlas.img
    for el in model["elements"]:
        x0, y0, z0 = el["from"]
        x1, y1, z1 = el["to"]
        orig, rot = el["origin"], el["rotation"]
        pts = [rot_pt((x0, y1, z1), orig, rot), rot_pt((x1, y1, z1), orig, rot),
               rot_pt((x1, y0, z1), orig, rot), rot_pt((x0, y0, z1), orig, rot)]
        uv = el["faces"]["south"]["uv"]
        patch = alb.crop((int(uv[0]), int(uv[1]), max(int(uv[0]) + 1, int(uv[2])), max(int(uv[1]) + 1, int(uv[3]))))
        col = tuple(int(v) for v in np.array(patch.convert("RGB")).mean(axis=(0, 1)))
        quads.append((sum(p[2] for p in pts) / 4.0, pts, col, el.get("light_emission", 0)))
    quads.sort(key=lambda q: q[0])
    for _, pts, col, emit in quads:
        poly = [(size * 0.5 + (p[0] - x_center) * scale, size * 0.5 - (p[1] - y_center) * scale) for p in pts]
        draw.polygon(poly, fill=(col[0], col[1], col[2], 255))
        rim = (min(255, col[0] + 35), min(255, col[1] + 45), min(255, col[2] + 35), 255) if emit >= 13 else (5, 9, 8, 255)
        draw.line(poly + [poly[0]], fill=rim, width=1)
    return img


def _extract_textured_rgba(model, view="front", size=420):
    rgb = studio.render_model_image(model, view=view, size=size, clay=False, no_grid=True, bloom=False).convert("RGBA")
    arr = np.array(rgb)
    r, g, b = arr[:, :, 0].astype(np.int16), arr[:, :, 1].astype(np.int16), arr[:, :, 2].astype(np.int16)
    is_bg = (r <= 28) & (g <= 24) & (b <= 44) & (b > g + 2)
    arr[is_bg, 3] = 0
    return Image.fromarray(arr, "RGBA")


def render_qa_boards(bb_path, model, atlas):
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)
    studio.make_contact_sheet(bb_path, RENDERS_DIR / "soul_axe_contact_sheet.png", panel_size=400)

    views = [("front", "FRONT"), ("side", "SIDE"), ("back", "BACK"), ("iso", "ISO 3/4")]
    clay_board = Image.new("RGB", (360 * 4 + 25, 360 + 36), (14, 18, 17))
    d = ImageDraw.Draw(clay_board)
    for i, (vw, label) in enumerate(views):
        im = studio.render_model_image(model, view=vw, size=360, clay=True, no_grid=True, bloom=False)
        x = 5 + i * 365
        clay_board.paste(im, (x, 28))
        d.text((x + 8, 8), f"CLAY 360px - {label}", fill=(140, 255, 228))
    clay_board.save(RENDERS_DIR / "soul_axe_clay_360.png")

    front_rgba = _extract_textured_rgba(model, view="front", size=420)
    hero_dark = Image.new("RGB", (420, 420), (8, 12, 11))
    hero_dark.paste(front_rgba, (0, 0), front_rgba)
    hero_light = Image.new("RGB", (420, 420), (228, 238, 235))
    hero_light.paste(front_rgba, (0, 0), front_rgba)
    hero_iso = studio.render_model_image(model, view="hero45", size=420, clay=False, no_grid=True, bloom=True)
    bg_board = Image.new("RGB", (420 * 3 + 24, 420 + 40), (10, 14, 13))
    bd = ImageDraw.Draw(bg_board)
    bd.text((12, 10), "DARK BG (Night/Obsidian) - Front", fill=(140, 255, 228))
    bd.text((436, 10), "LIGHT BG (Day/Snow) - Front", fill=(140, 255, 228))
    bd.text((860, 10), "HERO 3/4 - Bloom Preview", fill=(140, 255, 228))
    bg_board.paste(hero_dark, (6, 32))
    bg_board.paste(hero_light, (432, 32))
    bg_board.paste(hero_iso, (858, 32))
    bg_board.save(RENDERS_DIR / "soul_axe_bg_compare.png")

    gui_src = _extract_textured_rgba(model, view="front", size=256)
    bbox = gui_src.getbbox()
    pad = Image.new("RGBA", (int(math.ceil(max(gui_src.crop(bbox).size) * 1.18)) + 24,) * 2, (0, 0, 0, 0)) if bbox else gui_src
    if bbox:
        gc = gui_src.crop(bbox)
        pad.paste(gc, ((pad.width - gc.width) // 2, (pad.height - gc.height) // 2))
    gui_rot = pad.rotate(45, resample=Image.Resampling.BICUBIC)
    ib = Image.new("RGB", (540, 260), (26, 32, 30))
    idraw = ImageDraw.Draw(ib)
    idraw.text((16, 12), "GUI ICON CHECK - 32x32 (6x zoom)", fill=(140, 255, 228))
    idraw.text((280, 12), "GUI ICON CHECK - 16x16 (12x zoom)", fill=(140, 255, 228))
    for ox, sz in ((20, 32), (284, 16)):
        bg = Image.new("RGB", (192, 192), (139, 139, 139))
        ic_small = gui_rot.resize((sz, sz), Image.Resampling.BOX)
        sarr = np.array(ic_small)
        sarr[:, :, 3] = np.where(sarr[:, :, 3] >= 65, 255, 0).astype(np.uint8)
        ic = Image.fromarray(sarr, "RGBA").resize((192, 192), Image.Resampling.NEAREST)
        bg.paste(ic, (0, 0), ic)
        ib.paste(bg, (ox, 42))
    ib.save(RENDERS_DIR / "soul_axe_icons.png")

    hero_full = studio.render_model_image(model, view="hero45", size=720, clay=False, no_grid=True, bloom=True)
    hero_full.save(RENDERS_DIR / "soul_axe_hero.png")

    head_zoom = studio.render_model_image(model, view="front", size=720, clay=False, no_grid=True, bloom=True)
    head_zoom.crop((110, 20, 610, 490)).save(RENDERS_DIR / "soul_axe_crop_core.png")


def main():
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)
    model, atlas = build_soul_axe()
    bb_path = MODELS_DIR / "soul_axe.bbmodel"
    bb_path.write_text(json.dumps(model, indent=2), encoding="utf-8")
    atlas.save_pair(MODELS_DIR / "soul_axe.png")
    print(f"Saved v3 weapon {bb_path} ({len(model['elements'])} cubes, {len(model['groups'])} groups)")
    render_qa_boards(bb_path, model, atlas)


if __name__ == "__main__":
    main()
