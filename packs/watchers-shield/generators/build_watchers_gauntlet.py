#!/usr/bin/env python3
"""build_watchers_gauntlet.py — True-3D Blockbench 5.0 Eldritch Gauntlet (WARDEN & RIFT forms).

Original procedural geometry & 256x256 4 px/u pixel-art atlas inspired by Outer Gods Series:
  - Heavy fluted cold-steel forearm bracer/cuff with vertical temple-pillar grooves & bright lower rim
  - Overlapping diagonal void-indigo knuckle/wrist armor plates
  - Protruding beveled diamond steel bezel framing the fiery Eldritch Eye (yellow/amber/crimson + vertical dark slit)
  - Twin iconic upward/outward-swept curved horn-prongs with molten amber-gold glowing tips
  - Flanking steel guard fins & knuckle claw plates
  - RIFT variant ignites icy-cyan plasma energy veins along prongs, bezel, wrist seams & adds cyan rift spurs
  - Portable Java constraints: [-15.9, 31.9], single-axis {-45,-22.5,0,22.5,45}, explicit 'grip' (Y=0..7)
"""
import base64
import io
import json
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

# Palette from DESIGN_BLUEPRINT.md (crisp dark ink + steel + void indigo + eldritch eye + rift cyan)
C = {
    "K": (9, 10, 16, 255),       # Pitch-black ink outline
    "S0": (24, 29, 40, 255),     # Dark steel recess
    "S1": (43, 50, 66, 255),     # Armor steel shadow
    "S2": (76, 88, 112, 255),    # Armor steel mid
    "S3": (139, 155, 184, 255),  # Armor steel highlight
    "S4": (182, 198, 224, 255),  # Crisp bevel glint
    "V0": (22, 14, 36, 255),     # Void indigo deep
    "V1": (44, 28, 72, 255),     # Void indigo mid
    "V2": (72, 52, 108, 255),    # Void indigo ridge
    "V3": (112, 86, 156, 255),   # Void violet highlight
    "E0": (74, 13, 16, 255),     # Eye slit dark crimson
    "E1": (184, 29, 36, 255),    # Eye outer crimson
    "E2": (255, 122, 0, 255),    # Eye fiery orange
    "E3": (255, 209, 102, 255),  # Eye molten amber-gold
    "E4": (255, 245, 157, 255),  # Eye pale gold core
    "G0": (98, 44, 18, 255),     # Bronze horn base
    "G1": (196, 106, 20, 255),   # Bronze horn mid
    "G2": (255, 168, 34, 255),   # Glowing gold horn tip
    "G3": (255, 224, 120, 255),  # Gold glint
    "C0": (18, 72, 140, 255),    # Rift deep blue
    "C1": (29, 148, 255, 255),   # Rift electric blue
    "C2": (76, 232, 255, 255),   # Rift cyan bright
    "C3": (200, 250, 255, 255),  # Ice cyan glow
    "W": (255, 255, 255, 255),   # Pure white core
}
EMIT_KEYS = {"E2", "E3", "E4", "G2", "G3", "C1", "C2", "C3", "W"}
ALLOWED_ANGLES = {-45.0, -22.5, 0.0, 22.5, 45.0}


def uid():
    return str(_uuid.uuid4())


def _clamp_bb(v):
    return round(max(-15.9, min(31.9, float(v))), 3)


class PixelAtlas256:
    """Uniform integer-packed pixel-art atlas + emissive _e.png."""

    def __init__(self, w=256, h=256, px_per_u=3.0, rift=False):
        self.w, self.h = w, h
        self.px_per_u = px_per_u
        self.rift = rift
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
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow allocating {w}x{h} (y={self._y})")
        x, y = self._x, self._y
        self._x += w + 1
        self._row_h = max(self._row_h, h)
        return x, y

    def set_pix(self, x, y, key):
        col = C[key]
        self.px[x, y] = col
        if key in EMIT_KEYS:
            self.epx[x, y] = col

    def paint_box(self, size_u, style="steel"):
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
            is_cap = fn in ("up", "down")
            for py in range(fh):
                for px in range(fw):
                    k = self._sample(style, px, py, fw, fh, fn, is_cap)
                    self.set_pix(x0 + px, y0 + py, k)
            uvs[fn] = [x0, y0, x0 + fw, y0 + fh]
        return uvs

    def _sample(self, style, x, y, w, h, fn, is_cap):
        on_edge = (x == 0 or y == 0 or x == w - 1 or y == h - 1)
        on_tl = (x == 0 or y == 0)
        on_br = (x == w - 1 or y == h - 1)
        nx = (x + 0.5) / w
        ny = (y + 0.5) / h

        if style == "fluted_bracer":
            if is_cap:
                if on_edge:
                    return "S3" if fn == "up" else "K"
                return "S1" if (nx > 0.25 and nx < 0.75 and ny > 0.25 and ny < 0.75) else "S2"
            if y == h - 1:
                return "K"
            if y == h - 2:
                return "C2" if self.rift and (x % 3 == 1) else "S3"
            if y == 0:
                return "S4" if nx < 0.65 else "S3"
            if on_edge:
                return "K" if on_br else "S1"
            # Vertical fluted temple-pillar grooves
            groove = x % 4
            if groove == 0:
                return "K" if self.rift is False else ("C1" if y == h // 2 else "S0")
            if groove == 1:
                return "S3" if ny < 0.48 else "S2"
            if groove == 2:
                return "S2" if ny < 0.62 else "S1"
            return "S1"

        if style == "void_plate":
            if on_edge:
                return "K" if on_br else ("V3" if (not is_cap and on_tl and ny < 0.5) else "V0")
            # Cohesive overlapping armor plates + jagged plasma fissure in Rift form
            band = y % 5
            jig = 0.09 if (y % 4 == 1) else (-0.08 if (y % 4 == 3) else 0.0)
            dist_f = abs((nx - 0.5) + (ny - 0.5) * 0.38 + jig)
            if self.rift and dist_f < 0.085 and 0.12 < ny < 0.88:
                return "C3" if dist_f < 0.032 else ("C1" if dist_f < 0.068 else "C0")
            if band == 0:
                return "V0"
            if band == 1:
                return "V3" if ny < 0.45 else "V2"
            if band == 2:
                return "V2" if nx < 0.62 else "V1"
            return "V1" if ny < 0.72 else "V0"

        if style == "bezel":
            if on_edge:
                return "C2" if (self.rift and on_tl) else ("S4" if on_tl else "K")
            if (x == 1 or y == 1 or x == w - 2 or y == h - 2) and w >= 5 and h >= 5:
                return "V0"
            return "S3" if ny < 0.36 else ("S2" if ny < 0.72 else "S1")

        if style == "eldritch_eye":
            # Vertical glowing eye with bold pitch-black slit pupil legible even at 3/4 angles
            dx = abs(nx - 0.5) * 2.0
            dy = abs(ny - 0.5) * 2.0
            if fn in ("east", "west", "up", "down"):
                return "E0" if on_edge else "E1"
            if on_edge:
                return "K" if on_br else "E0"
            if dx < 0.25 and dy < 0.74:
                return "K" if dx < 0.18 else "E0"
            r = (dx * 1.12) ** 2 + (dy * 0.90) ** 2
            if r < 0.24:
                return "W" if self.rift and dy < 0.22 else "E4"
            if r < 0.50:
                return "E4" if ny < 0.42 else "E3"
            if r < 0.80:
                return "E2"
            return "E1" if r < 1.12 else "E0"

        if style == "horn_base":
            if on_edge:
                return "K" if on_br else "S2"
            if self.rift and abs(nx - 0.5) < 0.22 and ny < 0.78:
                return "C2"
            if ny < 0.26:
                return "S3" if nx < 0.5 else "S2"
            return "V2" if nx < 0.5 else "V1"

        if style == "horn_tip":
            if on_edge:
                return "C0" if self.rift else "G0"
            if self.rift:
                return "W" if ny < 0.22 else ("C3" if ny < 0.48 else ("C2" if ny < 0.78 else "C1"))
            if ny < 0.24:
                return "G3"
            if ny < 0.56:
                return "G2"
            return "G1" if ny < 0.85 else "G0"

        if style == "steel":
            if on_edge:
                return "K" if on_br else ("S4" if (not is_cap and on_tl) else "S1")
            if is_cap:
                if x == 1 or y == 1 or x == w - 2 or y == h - 2:
                    return "S3" if (x == 1 or y == 1) else "S1"
                return "S2" if (abs(nx - 0.5) < 0.30 and abs(ny - 0.5) < 0.30) else "S1"
            return "S3" if ny < 0.28 else ("S2" if ny < 0.72 else "S1")

        if style == "rift_blade":
            if on_edge:
                return "K" if on_br else "C0"
            if abs(nx - 0.5) < 0.26:
                return "W" if ny < 0.35 else "C3"
            return "C2" if ny < 0.65 else "C1"

        return "S2"

    def save_pair(self, png_path):
        self.img.save(png_path)
        self.emit.save(str(png_path).replace(".png", "_e.png"))

    def png_b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")


def build_gauntlet(rift=False):
    name = "eldritch_gauntlet_rift" if rift else "eldritch_gauntlet"
    atlas = PixelAtlas256(256, 256, px_per_u=3.0, rift=rift)
    elements = []
    groups = []
    outliner = []

    def make_group(gname, origin=(8, 8, 8)):
        gu = uid()
        groups.append({
            "name": gname, "origin": list(origin), "rotation": [0, 0, 0],
            "color": 0, "uuid": gu, "export": True, "mirror_uv": False,
            "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
        })
        node = {"uuid": gu, "isOpen": True, "children": []}
        outliner.append(node)
        return node

    def add_cube(grp_node, ename, f, t, style, rot=None, origin=None, light_emission=0):
        f = [_clamp_bb(v) for v in f]
        t = [_clamp_bb(v) for v in t]
        for i in range(3):
            if t[i] <= f[i]:
                t[i] = _clamp_bb(f[i] + 0.5)
        r = [0.0, 0.0, 0.0] if rot is None else [float(v) for v in rot]
        nz = [(i, v) for i, v in enumerate(r) if abs(v) > 1e-6]
        assert len(nz) <= 1, f"{ename}: multi-axis rotation forbidden {r}"
        if nz:
            assert nz[0][1] in ALLOWED_ANGLES, f"{ename}: invalid Java rotation {nz[0][1]}"
        orig = [(f[i] + t[i]) * 0.5 for i in range(3)] if origin is None else [float(v) for v in origin]
        sz = [t[i] - f[i] for i in range(3)]
        uvs = atlas.paint_box(sz, style=style)
        faces = {fn: {"uv": uvs[fn], "texture": 0} for fn in ("north", "east", "south", "west", "up", "down")}
        eu = uid()
        elements.append({
            "name": ename, "box_uv": False, "rescale": False, "locked": False,
            "light_emission": int(light_emission), "render_order": "default",
            "allow_mirror_modeling": True, "from": f, "to": t, "autouv": 0,
            "color": 0, "origin": [round(v, 3) for v in orig], "rotation": r,
            "faces": faces, "type": "cube", "uuid": eu,
        })
        grp_node["children"].append(eu)
        return eu

    cx, cz = 8.0, 8.0

    # --- 1. Grip / Core Wrist Cuff (Y = 0.0 .. 7.0 -> explicit 'grip' >= 4u) ---
    g_grip = make_group("grip", (cx, 3.5, cz))
    add_cube(g_grip, "wrist_core", [cx - 3.6, 0.2, cz - 3.4], [cx + 3.6, 7.2, cz + 3.4], "void_plate")
    add_cube(g_grip, "wrist_band_low", [cx - 4.0, 0.0, cz - 3.8], [cx + 4.0, 1.4, cz + 3.8], "steel")
    add_cube(g_grip, "wrist_band_mid", [cx - 4.0, 3.8, cz - 3.7], [cx + 4.0, 5.2, cz + 3.7], "steel")
    # Overlapping dorsal armor scales on front (+Z) & back (-Z)
    add_cube(g_grip, "scale_front_l", [cx - 3.9, 5.0, cz + 2.4], [cx - 0.5, 8.6, cz + 4.2], "void_plate", rot=[0, 0, -22.5], origin=[cx - 2.2, 6.8, cz + 3.3])
    add_cube(g_grip, "scale_front_r", [cx + 0.5, 5.0, cz + 2.4], [cx + 3.9, 8.6, cz + 4.2], "void_plate", rot=[0, 0, 22.5], origin=[cx + 2.2, 6.8, cz + 3.3])
    add_cube(g_grip, "scale_back_mid", [cx - 3.5, 5.0, cz - 4.1], [cx + 3.5, 8.4, cz - 2.5], "void_plate")

    # --- 2. Fluted Temple-Pillar Steel Forearm Bracer (upper cuff, Y = 7.2 .. 15.8) ---
    g_bracer = make_group("bracer", (cx, 11.4, cz))
    add_cube(g_bracer, "bracer_main", [cx - 4.2, 7.4, cz - 3.8], [cx + 4.2, 13.8, cz + 3.8], "fluted_bracer")
    add_cube(g_bracer, "bracer_top_rim", [cx - 4.5, 13.4, cz - 4.1], [cx + 4.5, 14.8, cz + 4.1], "steel")
    add_cube(g_bracer, "bracer_crown_step", [cx - 3.2, 14.8, cz - 3.0], [cx + 3.2, 15.9, cz + 3.0], "void_plate")
    add_cube(g_bracer, "bracer_collar_l", [cx - 4.9, 8.2, cz - 2.6], [cx - 3.8, 13.2, cz + 2.6], "steel")
    add_cube(g_bracer, "bracer_collar_r", [cx + 3.8, 8.2, cz - 2.6], [cx + 4.9, 13.2, cz + 2.6], "steel")
    add_cube(g_bracer, "bracer_crest_back", [cx - 2.6, 9.8, cz - 4.3], [cx + 2.6, 13.6, cz - 3.4], "fluted_bracer")

    # --- 3. Unified Curved Fist & Knuckle Guard (Y = -1.6 .. 2.0, zero stubby feet) ---
    g_knuckle = make_group("knuckles", (cx, 0.2, cz))
    add_cube(g_knuckle, "knuckle_plate", [cx - 3.7, -1.4, cz - 3.2], [cx + 3.7, 1.0, cz + 3.2], "void_plate")
    add_cube(g_knuckle, "knuckle_cuff_rim", [cx - 4.0, -1.6, cz - 3.5], [cx + 4.0, -0.4, cz + 3.5], "steel")
    add_cube(g_knuckle, "knuckle_ridge", [cx - 4.2, -0.4, cz + 2.2], [cx + 4.2, 1.2, cz + 4.0], "steel")
    add_cube(g_knuckle, "knuckle_guard_front", [cx - 3.1, -1.8, cz + 1.0], [cx + 3.1, -0.2, cz + 3.8], "steel", rot=[22.5, 0, 0], origin=[cx, -1.0, cz + 2.4])
    add_cube(g_knuckle, "knuckle_guard_back", [cx - 3.0, -1.5, cz - 3.7], [cx + 3.0, 0.4, cz - 1.6], "void_plate")

    # --- 4. Signature Recessed Eldritch Eye & Diamond Bezel (front/+Z face, zero overhang) ---
    g_eye = make_group("eldritch_eye", (cx, 6.2, cz + 4.4))
    add_cube(g_eye, "eye_bezel_diamond", [cx - 2.9, 3.3, cz + 2.8], [cx + 2.9, 9.1, cz + 4.8],
             "bezel", rot=[0, 0, 45.0], origin=[cx, 6.2, cz + 3.8], light_emission=4 if rift else 0)
    add_cube(g_eye, "eye_socket_dark", [cx - 2.2, 4.0, cz + 3.9], [cx + 2.2, 8.4, cz + 5.1],
             "void_plate", rot=[0, 0, 45.0], origin=[cx, 6.2, cz + 4.5])
    # Upright glowing eye snugly recessed inside the 4.4u diagonal socket (shallow so slit shows in 3/4!)
    add_cube(g_eye, "eye_core_gem", [cx - 1.35, 4.6, cz + 4.8], [cx + 1.35, 7.8, cz + 5.45],
             "eldritch_eye", light_emission=15)
    # Matching smaller amber ward-eye jewel on back (-Z) so 360° spin looks complete
    add_cube(g_eye, "eye_back_bezel", [cx - 2.0, 4.4, cz - 4.7], [cx + 2.0, 8.4, cz - 3.4],
             "bezel", rot=[0, 0, 45.0], origin=[cx, 6.4, cz - 4.05])
    add_cube(g_eye, "eye_back_gem", [cx - 0.95, 5.2, cz - 5.0], [cx + 0.95, 7.6, cz - 4.2],
             "eldritch_eye", light_emission=14)

    # --- 5. Twin Iconic Swept Horn-Prongs with Molten Amber-Gold Tips ---
    g_horn_l = make_group("horn_left", (cx - 4.8, 11.4, cz + 2.6))
    add_cube(g_horn_l, "horn_l_base", [cx - 5.3, 6.8, cz + 0.8], [cx - 3.5, 11.4, cz + 3.1],
             "horn_base", rot=[0, 0, 22.5], origin=[cx - 4.2, 7.6, cz + 2.0])
    add_cube(g_horn_l, "horn_l_mid", [cx - 5.8, 10.6, cz + 1.6], [cx - 4.1, 14.8, cz + 3.7],
             "horn_base", rot=[-22.5, 0, 0], origin=[cx - 5.0, 11.0, cz + 2.6])
    add_cube(g_horn_l, "horn_l_tip", [cx - 5.7, 13.8, cz + 2.6], [cx - 4.2, 17.6, cz + 4.3],
             "horn_tip", rot=[-22.5, 0, 0], origin=[cx - 5.0, 14.2, cz + 3.4], light_emission=15)
    add_cube(g_horn_l, "claw_guard_l", [cx - 5.2, 3.2, cz + 0.6], [cx - 3.6, 7.2, cz + 2.8],
             "steel", rot=[0, 0, 45.0], origin=[cx - 4.0, 4.8, cz + 1.7])

    g_horn_r = make_group("horn_right", (cx + 4.8, 11.4, cz + 2.6))
    add_cube(g_horn_r, "horn_r_base", [cx + 3.5, 6.8, cz + 0.8], [cx + 5.3, 11.4, cz + 3.1],
             "horn_base", rot=[0, 0, -22.5], origin=[cx + 4.2, 7.6, cz + 2.0])
    add_cube(g_horn_r, "horn_r_mid", [cx + 4.1, 10.6, cz + 1.6], [cx + 5.8, 14.8, cz + 3.7],
             "horn_base", rot=[-22.5, 0, 0], origin=[cx + 5.0, 11.0, cz + 2.6])
    add_cube(g_horn_r, "horn_r_tip", [cx + 4.2, 13.8, cz + 2.6], [cx + 5.7, 17.6, cz + 4.3],
             "horn_tip", rot=[-22.5, 0, 0], origin=[cx + 5.0, 14.2, cz + 3.4], light_emission=15)
    add_cube(g_horn_r, "claw_guard_r", [cx + 3.6, 3.2, cz + 0.6], [cx + 5.2, 7.2, cz + 2.8],
             "steel", rot=[0, 0, -45.0], origin=[cx + 4.0, 4.8, cz + 1.7])

    # --- 6. RIFT Form Anchored Tapered Crystal Spurs (no stray bottom specks) ---
    if rift:
        g_rl = make_group("rift_left", (cx - 6.0, 14.2, cz + 2.8))
        add_cube(g_rl, "float_rift_spur_l_base", [cx - 6.8, 12.2, cz + 2.4], [cx - 5.2, 16.4, cz + 3.4],
                 "rift_blade", rot=[0, 0, -22.5], origin=[cx - 6.0, 14.0, cz + 2.9], light_emission=15)
        add_cube(g_rl, "float_rift_spur_l_tip", [cx - 6.5, 16.0, cz + 2.6], [cx - 5.5, 19.6, cz + 3.2],
                 "rift_blade", rot=[0, 0, -22.5], origin=[cx - 6.0, 14.0, cz + 2.9], light_emission=15)
        g_rr = make_group("rift_right", (cx + 6.0, 14.2, cz + 2.8))
        add_cube(g_rr, "float_rift_spur_r_base", [cx + 5.2, 12.2, cz + 2.4], [cx + 6.8, 16.4, cz + 3.4],
                 "rift_blade", rot=[0, 0, 22.5], origin=[cx + 6.0, 14.0, cz + 2.9], light_emission=15)
        add_cube(g_rr, "float_rift_spur_r_tip", [cx + 5.5, 16.0, cz + 2.6], [cx + 6.5, 19.6, cz + 3.2],
                 "rift_blade", rot=[0, 0, 22.5], origin=[cx + 6.0, 14.0, cz + 2.9], light_emission=15)
        g_rc = make_group("rift_crown", (cx, 17.6, cz))
        add_cube(g_rc, "float_rift_crown_base", [cx - 1.0, 15.9, cz - 0.7], [cx + 1.0, 17.8, cz + 0.7],
                 "rift_blade", light_emission=15)
        add_cube(g_rc, "float_rift_crown_tip", [cx - 0.5, 17.6, cz - 0.45], [cx + 0.5, 19.6, cz + 0.45],
                 "rift_blade", light_emission=15)

    display = {
        "thirdperson_righthand": {"rotation": [78, 0, 0], "translation": [0.0, 1.4, 1.2], "scale": [0.64, 0.64, 0.64]},
        "thirdperson_lefthand":  {"rotation": [78, 0, 0], "translation": [0.0, 1.4, 1.2], "scale": [0.64, 0.64, 0.64]},
        "firstperson_righthand": {"rotation": [10, -24, -6], "translation": [-1.8, 5.8, -0.4], "scale": [0.56, 0.56, 0.56]},
        "firstperson_lefthand":  {"rotation": [10, 24, 6], "translation": [1.8, 5.8, -0.4], "scale": [0.56, 0.56, 0.56]},
        "ground": {"rotation": [0, 0, 0], "translation": [0.0, 4.0, 0.0], "scale": [0.60, 0.60, 0.60]},
        "gui":    {"rotation": [22, -32, 0], "translation": [0.0, 0.6, 0.0], "scale": [0.72, 0.72, 0.72]},
        "head":   {"rotation": [0, 0, 0], "translation": [0.0, 14.0, 0.0], "scale": [0.90, 0.90, 0.90]},
        "fixed":  {"rotation": [0, 180, 0], "translation": [0.0, 0.6, 0.0], "scale": [0.76, 0.76, 0.76]},
    }

    model = {
        "meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False},
        "name": name,
        "model_identifier": name,
        "visible_box": [2, 2, 2],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": atlas.w, "height": atlas.h},
        "elements": elements,
        "groups": groups,
        "outliner": outliner,
        "textures": [{
            "path": f"{name}.png", "name": f"{name}.png", "folder": "item",
            "namespace": "watchers_shield", "id": "0",
            "width": atlas.w, "height": atlas.h, "uv_width": atlas.w, "uv_height": atlas.h,
            "particle": False, "use_as_default": False, "layers_enabled": False,
            "sync_to_project": "", "render_mode": "default", "render_sides": "auto",
            "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
            "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": uid(), "relative_path": f"{name}.png",
            "source": "data:image/png;base64," + atlas.png_b64(),
        }],
        "display": display,
    }
    print(f"{name}: {len(elements)} cubes, {len(groups)} groups, atlas y_end={atlas._y + atlas._row_h}/{atlas.h} ({atlas.px_per_u} px/u)")
    return model, atlas


def _extract_rgba(model, view="back", size=420):
    from collections import deque
    rgb = studio.render_model_image(model, view=view, size=size, clay=False, no_grid=True, bloom=False).convert("RGBA")
    arr = np.array(rgb)
    h, w = arr.shape[:2]
    bg_plate = np.array(studio.render_model_image({**model, "elements": [], "outliner": []}, view=view, size=size, clay=False, no_grid=True, bloom=False).convert("RGBA"))
    bg_cand = np.max(np.abs(arr[:, :, :3].astype(np.int16) - bg_plate[:, :, :3].astype(np.int16)), axis=2) <= 1
    visited = np.zeros((h, w), dtype=bool)
    q = deque()
    for x in range(w):
        if bg_cand[0, x]:
            visited[0, x] = True; q.append((0, x))
        if bg_cand[h - 1, x]:
            visited[h - 1, x] = True; q.append((h - 1, x))
    for y in range(h):
        if bg_cand[y, 0] and not visited[y, 0]:
            visited[y, 0] = True; q.append((y, 0))
        if bg_cand[y, w - 1] and not visited[y, w - 1]:
            visited[y, w - 1] = True; q.append((y, w - 1))
    while q:
        cy, cx = q.popleft()
        for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx] and bg_cand[ny, nx]:
                visited[ny, nx] = True
                q.append((ny, nx))
    arr[visited, 3] = 0
    return Image.fromarray(arr, "RGBA")


def render_boards(bb_warden, m_warden, bb_rift, m_rift):
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)
    studio.make_contact_sheet(bb_warden, RENDERS_DIR / "gauntlet_contact_sheet.png", panel_size=384)
    studio.make_display_sheet(str(bb_warden), str(RENDERS_DIR / "gauntlet_display.png"), preset="spear_melee", panel_size=384)

    # Note: eye sits on +Z face ('back' view in bbmodel_studio faces +Z directly)
    hero_w = studio.render_model_image(m_warden, view="iso", size=720, clay=False, no_grid=True, bloom=True)
    hero_w.save(RENDERS_DIR / "gauntlet_hero.png")
    hero_r = studio.render_model_image(m_rift, view="iso", size=720, clay=False, no_grid=True, bloom=True)
    hero_r.save(RENDERS_DIR / "gauntlet_rift_hero.png")

    crop = studio.render_model_image(m_warden, view="back", size=640, clay=False, no_grid=True, bloom=True)
    crop.crop((100, 60, 540, 560)).save(RENDERS_DIR / "gauntlet_crop_core.png")

    views = [("back", "EYE (+Z)"), ("side", "SIDE"), ("front", "BACK (-Z)"), ("iso", "ISO 3/4")]
    clay = Image.new("RGB", (360 * 4 + 25, 360 + 36), (14, 16, 22))
    d = ImageDraw.Draw(clay)
    for i, (vw, lbl) in enumerate(views):
        im = studio.render_model_image(m_warden, view=vw, size=360, clay=True, no_grid=True, bloom=False)
        x = 5 + i * 365
        clay.paste(im, (x, 28))
        d.text((x + 8, 8), f"CLAY 360px - {lbl}", fill=(255, 209, 102))
    clay.save(RENDERS_DIR / "gauntlet_clay_360.png")

    front_rgba = _extract_rgba(m_warden, view="back", size=420)
    rift_rgba = _extract_rgba(m_rift, view="back", size=420)
    bg_dark = Image.new("RGB", (420, 420), (10, 12, 18))
    bg_dark.paste(front_rgba, (0, 0), front_rgba)
    bg_snow = Image.new("RGB", (420, 420), (220, 234, 232))
    bg_snow.paste(front_rgba, (0, 0), front_rgba)
    bg_rift = Image.new("RGB", (420, 420), (220, 234, 232))
    bg_rift.paste(rift_rgba, (0, 0), rift_rgba)
    board = Image.new("RGB", (420 * 3 + 24, 420 + 40), (12, 14, 20))
    bd = ImageDraw.Draw(board)
    bd.text((12, 10), "DARK BG (Night) - WARDEN", fill=(255, 209, 102))
    bd.text((436, 10), "LIGHT BG (Snow) - WARDEN", fill=(255, 209, 102))
    bd.text((860, 10), "LIGHT BG (Snow) - RIFT FORM", fill=(76, 232, 255))
    board.paste(bg_dark, (6, 32))
    board.paste(bg_snow, (432, 32))
    board.paste(bg_rift, (858, 32))
    board.save(RENDERS_DIR / "gauntlet_bg_compare.png")

    # 32x32 and 16x16 GUI icon readability check
    gui_src = _extract_rgba(m_warden, view="back", size=256)
    bbox = gui_src.getbbox()
    gc = gui_src.crop(bbox) if bbox else gui_src
    pad = Image.new("RGBA", (max(gc.size) + 28,) * 2, (0, 0, 0, 0))
    pad.paste(gc, ((pad.width - gc.width) // 2, (pad.height - gc.height) // 2))
    ib = Image.new("RGB", (540, 260), (24, 26, 34))
    idraw = ImageDraw.Draw(ib)
    idraw.text((16, 12), "GUI ICON CHECK - 32x32 (6x zoom)", fill=(255, 209, 102))
    idraw.text((280, 12), "GUI ICON CHECK - 16x16 (12x zoom)", fill=(255, 209, 102))
    for ox, sz in ((20, 32), (284, 16)):
        cell = Image.new("RGB", (192, 192), (139, 139, 139))
        ic_s = pad.resize((sz, sz), Image.Resampling.BOX)
        arr = np.array(ic_s)
        arr[:, :, 3] = np.where(arr[:, :, 3] >= 60, 255, 0).astype(np.uint8)
        ic = Image.fromarray(arr, "RGBA").resize((192, 192), Image.Resampling.NEAREST)
        cell.paste(ic, (0, 0), ic)
        ib.paste(cell, (ox, 42))
    ib.save(RENDERS_DIR / "gauntlet_icons.png")


def main():
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    m_w, a_w = build_gauntlet(rift=False)
    bb_w = MODELS_DIR / "eldritch_gauntlet.bbmodel"
    bb_w.write_text(json.dumps(m_w, indent=2), encoding="utf-8")
    a_w.save_pair(MODELS_DIR / "eldritch_gauntlet.png")

    m_r, a_r = build_gauntlet(rift=True)
    bb_r = MODELS_DIR / "eldritch_gauntlet_rift.bbmodel"
    bb_r.write_text(json.dumps(m_r, indent=2), encoding="utf-8")
    a_r.save_pair(MODELS_DIR / "eldritch_gauntlet_rift.png")

    render_boards(bb_w, m_w, bb_r, m_r)
    print("DONE: Built eldritch_gauntlet & eldritch_gauntlet_rift + QA render boards")


if __name__ == "__main__":
    main()
