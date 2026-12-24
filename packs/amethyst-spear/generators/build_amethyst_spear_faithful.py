#!/usr/bin/env python3
"""build_amethyst_spear_faithful.py

Independent Blockbench 5.0 recreation of the Amethyst Spear silhouette, proportions,
and color palette observed in the public MCModels preview gallery
(https://mcmodels.net/products/17718/class-pack-amethyst-spear).

Strictly uses:
  - Blockbench 5.0 6-face completeness on every cube
  - Java Item JSON bounds [-16, 32]
  - Single-axis rotations in {-45, -22.5, 0, 22.5, 45}
  - Hand-painted crisp Minecraft pixel art sampled directly from ref_01_weapon_closeup.png
  - Zero gold trim, zero clunky grey crossguard, zero random unreferenced details!

Also outputs:
  - 4 progressive construction stage renders (clay + final textured)
  - Side-by-side comparison vs ref_01_weapon_closeup.png
  - 8x upscaled texture + emissive map preview
  - Multi-angle contact sheet (Front, Right, Back, 3/4 Iso)
  - Exact cube coordinate JSON & Markdown dump
  - Matching refined Ranged Form (amethyst_spear_ranged) in the exact same palette
"""
import base64
import io
import json
import math
import shutil
import sys
import uuid as _uuid
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "mc3d"))
import bbmodel_studio as studio  # noqa: E402

OUT_REMASTER = Path(__file__).resolve().parents[1] / "amethyst_spear_remaster"
MODELS_DIR = Path(__file__).resolve().parents[1] / "models"
REF_IMG_PATH = Path(__file__).resolve().parents[1] / "reference" / "ref_01_weapon_closeup.png"
RENDERS_DIR = Path(__file__).resolve().parents[1] / "renders"

# Exact palette sampled from ref_01_weapon_closeup.png (16 curated colors -> clean MC pixel art)
C = {
    "T": (0, 0, 0, 0),            # transparent
    "K": (24, 6, 38, 255),        # #180626 deepest plum / hollow cavity
    "D": (40, 10, 59, 255),       # #280a3b dark midnight-violet shaft
    "S": (62, 19, 94, 255),       # #3e135e shaft highlight / deep crystal shadow
    "R": (86, 24, 130, 255),      # #561882 dark royal amethyst
    "P": (120, 34, 168, 255),     # #7822a8 rich royal amethyst
    "M": (142, 68, 192, 255),     # #8e44c0 mid amethyst crystal
    "V": (168, 95, 214, 255),     # #a85fd6 bright violet facet
    "L": (178, 125, 204, 255),    # #b27dcc lilac body
    "B": (205, 163, 206, 255),    # #cda3ce pale silver-lilac border
    "H": (228, 199, 235, 255),    # #e4c7eb highlight rim
    "G": (247, 236, 252, 255),    # #f7ecfc glowing specular white-lavender
    "W": (255, 255, 255, 255),    # #ffffff pure glint
}
EMIT_KEYS = {"G", "W", "H"}


def uid():
    return str(_uuid.uuid4())


class PixelAtlas:
    """Clean integer-packed 64x64 pixel-art atlas + separate emissive map."""

    def __init__(self, w=64, h=64):
        self.w, self.h = w, h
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
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow allocating {w}x{h} at ({self._x},{self._y})")
        x, y = self._x, self._y
        self._x += w + 1
        self._row_h = max(self._row_h, h)
        return x, y

    def stamp_grid(self, x0, y0, rows, emit_mask=None):
        """Stamp ASCII pixel-art grid using C palette."""
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                col = C[ch]
                self.px[x0 + i, y0 + j] = col
                if emit_mask is not None:
                    if emit_mask[j][i] == "1":
                        self.epx[x0 + i, y0 + j] = col
                elif ch in EMIT_KEYS and col[3] > 0:
                    self.epx[x0 + i, y0 + j] = col
        return [x0, y0, x0 + len(rows[0]), y0 + len(rows)]

    def alloc_solid(self, w, h, key, border_key=None, highlight_key=None, emit_all=False):
        x0, y0 = self.alloc(w, h)
        for j in range(h):
            for i in range(w):
                ch = key
                if border_key and (i == 0 or i == w - 1 or j == 0 or j == h - 1):
                    ch = border_key
                if highlight_key and (i == 0 or j == 0):
                    ch = highlight_key
                col = C[ch]
                self.px[x0 + i, y0 + j] = col
                if emit_all or ch in EMIT_KEYS:
                    self.epx[x0 + i, y0 + j] = col
        return [x0, y0, x0 + w, y0 + h]

    def data_url(self):
        buf = io.BytesIO()
        self.img.save(buf, "PNG")
        return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()

    def save(self, base_path):
        self.img.save(base_path)
        self.emit.save(str(base_path).replace(".png", "_e.png"))


# Hand-crafted pixel-art sprites matching MCModels Image 1
GEM_BRIGHT_4 = [
    "HBBL",
    "HGVB",
    "BVMP",
    "LPMR",
]
GEM_BRIGHT_3 = [
    "HBL",
    "HGV",
    "LMP",
]
GEM_HOLLOW_4 = [
    "HBBH",
    "BMKB",
    "BKMB",
    "LPRB",
]
GEM_SHARD_2 = [
    "HB",
    "MP",
]
GEM_CORE_5 = [
    "HBBBL",
    "HGGVB",
    "BGVMB",
    "BVMPB",
    "LPMRP",
]
GEM_HOLLOW_5 = [
    "HBBBH",
    "BMMMB",
    "BMKMB",
    "BPRMB",
    "LPPPR",
]
# Signature kite-shaped hollow spearhead face (15 wide x 21 tall — ultra-crisp Minecraft pixel art!)
KITE_BLADE_15x21 = [
    "TTTTTTTWTTTTTTT",
    "TTTTTTWGWTTTTTT",
    "TTTTTTHGHHTTTTT",
    "TTTTTHVVMMHTTTT",
    "TTTTTHVPMMHTTTT",
    "TTTTHVMPPMMHTTT",
    "TTTHBMPKKPMBTTT",
    "TTTHBPKDDKPBTTT",
    "TTHBMPKHHKPMBTT",
    "TTHBPKDWWDPPBTT",
    "THBMPKDHHDPPMBT",
    "THBPPKDDDDKPPBT",
    "THBPPPKDDKPPPBT",
    "TTHBPPKKKKPPBTT",
    "TTHBPPPRRPPPBTT",
    "TTTHBPPPPPBBTTT",
    "TTTTBPPPPPBBTTT",
    "TTTTTHBMMBHTTTT",
    "TTTTTTHBBHTTTTT",
    "TTTTTTTHHTTTTTT",
    "TTTTTTTLTTTTTTT",
]
KITE_BLADE_EMIT_15x21 = [
    "000000010000000",
    "000000111000000",
    "000000111000000",
    "000001000010000",
    "000001000010000",
    "000010000001000",
    "000100000000100",
    "000100000000100",
    "001000011000010",
    "001000011000010",
    "010000011000001",
    "010000000000010",
    "010000000000010",
    "001000000000100",
    "001000000000100",
    "000000000000000",
    "000000000000000",
    "000000000000000",
    "000000000000000",
    "000000000000000",
    "000000000000000",
]
# Ranged awakened split-blade sprite (open glowing rift through center)
KITE_RANGED_15x21 = [
    "TTTTTTTWTTTTTTT",
    "TTTTTTWGWTTTTTT",
    "TTTTTTHGHHTTTTT",
    "TTTTTHBWGBHTTTT",
    "TTTTTHBWWBHTTTT",
    "TTTTHBMGGMMHTTT",
    "TTTHBMPTGPMBTTT",
    "TTTHBPTWWTBPTTT",
    "TTHBMPTWWTMPBTT",
    "TTHBPTWGGWTPBTT",
    "THBMPTWGGWTMPBT",
    "THBPPTWTTWTPPBT",
    "THBPPPTGGTPPPBT",
    "TTHBPPMPPPMPBTT",
    "TTHBPPPMMPPPBTT",
    "TTTHBPPPPPBBTTT",
    "TTTTBPPPPPBBTTT",
    "TTTTTHBMMBHTTTT",
    "TTTTTTHBBHTTTTT",
    "TTTTTTTHHTTTTTT",
    "TTTTTTTLTTTTTTT",
]
KITE_RANGED_EMIT_15x21 = [
    "000000010000000",
    "000000111000000",
    "000000111000000",
    "000001011010000",
    "000001011010000",
    "000010011001000",
    "000100001000100",
    "000100011000100",
    "001000011000010",
    "001000111100010",
    "010000111100001",
    "010000100100010",
    "010000011000010",
    "001000000000100",
    "001000000000100",
    "000000000000000",
    "000000000000000",
    "000000000000000",
    "000000000000000",
    "000000000000000",
    "000000000000000",
]

SHAFT_STRIP = [
    "DD",
    "DD",
    "DK",
    "DS",
    "DD",
    "DD",
    "DK",
    "DS",
    "DD",
    "DD",
]


class SpearBuilder:
    def __init__(self, name, atlas):
        self.name = name
        self.atlas = atlas
        self.elements = []
        self.groups = {}
        self.outliner = []

    def group(self, name, pivot=(8, 8, 8), parent=None):
        g = {
            "name": name, "origin": list(pivot), "rotation": [0, 0, 0],
            "bedrock_binding": "", "color": len(self.groups) % 8, "uuid": uid(),
            "export": True, "mirror_uv": False, "isOpen": True, "locked": False,
            "visibility": True, "autouv": 0, "_children": [],
        }
        self.groups[name] = g
        if parent:
            self.groups[parent]["_children"].append(g)
        else:
            self.outliner.append(g)
        return name

    def cube(self, group, name, frm, to, face_uvs, rotation=(0, 0, 0), origin=None):
        if origin is None:
            origin = [(frm[i] + to[i]) * 0.5 for i in range(3)]
        faces = {}
        for f in ("north", "east", "south", "west", "up", "down"):
            uv = face_uvs.get(f)
            if uv is None:
                faces[f] = {"uv": [0, 0, 0, 0], "texture": None}
            else:
                faces[f] = {"uv": [int(round(v)) for v in uv], "texture": 0}
        el = {
            "name": name, "uuid": uid(), "type": "cube",
            "from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to],
            "origin": [round(v, 3) for v in origin], "rotation": [round(v, 3) for v in rotation],
            "inflate": 0, "box_uv": False, "rescale": False, "locked": False,
            "autouv": 0, "color": 0, "faces": faces,
        }
        self.elements.append(el)
        self.groups[group]["_children"].append(el["uuid"])
        return el

    def all_faces_box(self, group, name, frm, to, front_uv, side_uv, rotation=(0, 0, 0), origin=None):
        return self.cube(group, name, frm, to, {
            "north": front_uv, "south": front_uv,
            "east": side_uv, "west": side_uv,
            "up": side_uv, "down": side_uv,
        }, rotation=rotation, origin=origin)

    def to_dict(self):
        groups_v5 = []

        def convert(nodes):
            out = []
            for n in nodes:
                if isinstance(n, dict):
                    g_copy = {k: v for k, v in n.items() if k != "_children"}
                    groups_v5.append(g_copy)
                    out.append({"uuid": n["uuid"], "isOpen": True, "children": convert(n["_children"])})
                else:
                    out.append(n)
            return out

        outliner_v5 = convert(self.outliner)
        return {
            "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
            "name": self.name,
            "model_identifier": self.name,
            "resolution": {"width": self.atlas.w, "height": self.atlas.h},
            "elements": self.elements,
            "groups": groups_v5,
            "outliner": outliner_v5,
            "animations": [],
            "textures": [{
                "name": f"{self.name}.png", "id": "0", "uuid": uid(),
                "width": self.atlas.w, "height": self.atlas.h,
                "uv_width": self.atlas.w, "uv_height": self.atlas.h,
                "render_mode": "default", "render_sides": "double",
                "visible": True, "internal": True, "saved": True,
                "source": self.atlas.data_url(),
            }],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
        }


def build_spear(name="amethyst_spear", ranged=False):
    atlas = PixelAtlas(64, 64)

    # Allocate crisp hand-painted pixel-art UV regions
    uv_gem_b4 = atlas.stamp_grid(*atlas.alloc(4, 4), GEM_BRIGHT_4)
    uv_gem_b3 = atlas.stamp_grid(*atlas.alloc(3, 3), GEM_BRIGHT_3)
    uv_gem_h4 = atlas.stamp_grid(*atlas.alloc(4, 4), GEM_HOLLOW_4)
    uv_gem_s2 = atlas.stamp_grid(*atlas.alloc(2, 2), GEM_SHARD_2)
    uv_core_5 = atlas.stamp_grid(*atlas.alloc(5, 5), GEM_CORE_5)
    uv_holl_5 = atlas.stamp_grid(*atlas.alloc(5, 5), GEM_HOLLOW_5)

    uv_shaft = atlas.stamp_grid(*atlas.alloc(2, 10), SHAFT_STRIP)
    uv_shaft_cap = atlas.alloc_solid(2, 2, "D", border_key="K")
    uv_gem_side = atlas.alloc_solid(2, 2, "P", border_key="R", highlight_key="M")
    uv_filigree = atlas.alloc_solid(2, 4, "M", border_key="B", highlight_key="H")
    uv_filigree_edge = atlas.alloc_solid(2, 2, "L", border_key="P", highlight_key="B")
    uv_blade_side = atlas.alloc_solid(1, 4, "P", border_key="M", highlight_key="B")
    uv_white_gem = atlas.alloc_solid(2, 2, "G", border_key="H", highlight_key="W", emit_all=True)

    kite_rows = KITE_RANGED_15x21 if ranged else KITE_BLADE_15x21
    kite_emit = KITE_RANGED_EMIT_15x21 if ranged else KITE_BLADE_EMIT_15x21
    uv_kite = atlas.stamp_grid(*atlas.alloc(15, 21), kite_rows, emit_mask=kite_emit)

    b = SpearBuilder(name, atlas)
    root = b.group("amethyst_spear", pivot=(8, 8, 8))
    pommel = b.group("pommel_crystals", pivot=(8, -9, 8), parent=root)
    shaft = b.group("shaft", pivot=(8, 3, 8), parent=root)
    shards = b.group("floating_shaft_shards", pivot=(8, 6, 8), parent=root)
    guard = b.group("crystal_guard", pivot=(8, 14, 8), parent=root)
    head = b.group("spearhead", pivot=(8, 22, 8), parent=root)

    # ------------------------------------------------------------------
    # Group 1: Pommel — 3 stepped diamond crystals (observed in Image 1)
    # ------------------------------------------------------------------
    b.all_faces_box(pommel, "pommel_gem_bottom", (6.55, -13.0, 7.2), (9.45, -10.1, 8.8), uv_gem_b4, uv_gem_side, rotation=(0, 0, 45), origin=(8.0, -11.55, 8.0))
    b.all_faces_box(pommel, "pommel_gem_mid",    (6.9, -9.8, 7.3),   (9.1, -7.6, 8.7),   uv_gem_h4, uv_gem_side, rotation=(0, 0, 45), origin=(8.0, -8.7, 8.0))
    b.all_faces_box(pommel, "pommel_gem_top",    (7.1, -7.2, 7.4),   (8.9, -5.4, 8.6),   uv_gem_b3, uv_gem_side, rotation=(0, 0, 45), origin=(8.0, -6.3, 8.0))

    # ------------------------------------------------------------------
    # Group 2: Slender dark midnight-violet shaft (observed in Image 1)
    # ------------------------------------------------------------------
    b.cube(shaft, "shaft_lower", (7.4, -6.0, 7.4), (8.6, 3.0, 8.6), {
        "north": uv_shaft, "south": uv_shaft, "east": uv_shaft, "west": uv_shaft,
        "up": uv_shaft_cap, "down": uv_shaft_cap,
    })
    b.cube(shaft, "shaft_upper", (7.4, 3.0, 7.4), (8.6, 12.0, 8.6), {
        "north": uv_shaft, "south": uv_shaft, "east": uv_shaft, "west": uv_shaft,
        "up": uv_shaft_cap, "down": uv_shaft_cap,
    })

    # ------------------------------------------------------------------
    # Group 3: Floating crystal shards along shaft (observed in Image 1)
    # ------------------------------------------------------------------
    b.all_faces_box(shards, "shaft_shard_l1", (5.0, 4.9, 7.5), (6.1, 6.0, 8.5), uv_gem_s2, uv_gem_side, rotation=(0, 0, 45), origin=(5.55, 5.45, 8.0))
    b.all_faces_box(shards, "shaft_shard_l2", (4.7, 6.3, 7.4), (6.2, 7.8, 8.6), uv_gem_h4, uv_gem_side, rotation=(0, 0, 45), origin=(5.45, 7.05, 8.0))
    b.all_faces_box(shards, "shaft_shard_l3", (5.5, 8.1, 7.5), (6.6, 9.2, 8.5), uv_gem_b3, uv_gem_side, rotation=(0, 0, 45), origin=(6.05, 8.65, 8.0))
    b.all_faces_box(shards, "shaft_shard_r1", (9.6, 6.8, 7.5), (10.7, 7.9, 8.5), uv_gem_s2, uv_gem_side, rotation=(0, 0, 45), origin=(10.15, 7.35, 8.0))
    b.all_faces_box(shards, "shaft_shard_r2", (10.2, 8.2, 7.5), (11.4, 9.4, 8.5), uv_gem_b3, uv_gem_side, rotation=(0, 0, 45), origin=(10.8, 8.8, 8.0))

    # ------------------------------------------------------------------
    # Group 4: Open-filigree double-diamond crystal guard (Image 1!)
    # ------------------------------------------------------------------
    # Lower glowing diamond core #1
    b.all_faces_box(guard, "guard_core_lower", (6.25, 11.25, 7.15), (9.75, 14.75, 8.85), uv_core_5, uv_gem_side, rotation=(0, 0, 45), origin=(8.0, 13.0, 8.0))
    # Subtle lower jewel sitting between shaft and core #1
    b.all_faces_box(guard, "guard_neck_gem",   (7.0, 9.5, 7.35),    (9.0, 11.5, 8.65),   uv_gem_b3, uv_gem_side, rotation=(0, 0, 45), origin=(8.0, 10.5, 8.0))
    # Swept amethyst-lilac filigree side brackets hugging lower core
    b.all_faces_box(guard, "guard_bracket_ll", (5.1, 11.1, 7.4), (6.3, 13.9, 8.6), uv_filigree, uv_filigree_edge, rotation=(0, 0, 45), origin=(5.9, 12.1, 8.0))
    b.all_faces_box(guard, "guard_bracket_rl", (9.7, 11.1, 7.4), (10.9, 13.9, 8.6), uv_filigree, uv_filigree_edge, rotation=(0, 0, -45), origin=(10.1, 12.1, 8.0))
    b.all_faces_box(guard, "guard_arm_l",      (4.8, 13.3, 7.45), (5.9, 16.0, 8.55), uv_filigree, uv_filigree_edge, rotation=(0, 0, -22.5), origin=(5.4, 14.6, 8.0))
    b.all_faces_box(guard, "guard_arm_r",      (10.1, 13.3, 7.45), (11.2, 16.0, 8.55), uv_filigree, uv_filigree_edge, rotation=(0, 0, 22.5), origin=(10.6, 14.6, 8.0))
    # Upper curved wing-claw tips flanking hollow core #2
    b.all_faces_box(guard, "guard_claw_l",     (5.2, 15.5, 7.45), (6.35, 17.7, 8.55), uv_filigree, uv_filigree_edge, rotation=(0, 0, 45), origin=(5.8, 16.6, 8.0))
    b.all_faces_box(guard, "guard_claw_r",     (9.65, 15.5, 7.45), (10.8, 17.7, 8.55), uv_filigree, uv_filigree_edge, rotation=(0, 0, -45), origin=(10.2, 16.6, 8.0))
    # Upper hollow diamond core #2 (dark recessed center!)
    b.all_faces_box(guard, "guard_core_upper", (6.35, 15.15, 7.2), (9.65, 18.45, 8.8), uv_holl_5, uv_gem_side, rotation=(0, 0, 45), origin=(8.0, 16.8, 8.0))
    # Tiny floating accent diamonds outside upper guard
    b.all_faces_box(guard, "guard_dot_l",      (3.6, 15.6, 7.5), (4.65, 16.65, 8.5), uv_gem_s2, uv_gem_side, rotation=(0, 0, 45), origin=(4.12, 16.12, 8.0))
    b.all_faces_box(guard, "guard_dot_r",      (11.35, 15.6, 7.5), (12.4, 16.65, 8.5), uv_gem_s2, uv_gem_side, rotation=(0, 0, 45), origin=(11.88, 16.12, 8.0))
    b.all_faces_box(guard, "guard_dot_top_l",  (4.9, 18.5, 7.5), (6.0, 19.6, 8.5), uv_gem_b3, uv_gem_side, rotation=(0, 0, 45), origin=(5.45, 19.05, 8.0))
    b.all_faces_box(guard, "guard_dot_top_r",  (10.0, 18.5, 7.5), (11.1, 19.6, 8.5), uv_gem_b3, uv_gem_side, rotation=(0, 0, 45), origin=(10.55, 19.05, 8.0))

    # ------------------------------------------------------------------
    # Group 5: Kite-shaped hollow-heart amethyst spearhead (Image 1!)
    # ------------------------------------------------------------------
    if not ranged:
        # Clean 3D kite plate (1.0 thick so 0 sub-pixel warnings!) with 15x21 alpha-cutout razor pixel art
        b.cube(head, "blade_kite_plate", (3.6, 17.8, 7.5), (12.4, 30.2, 8.5), {
            "north": uv_kite, "south": uv_kite,
            "east": None, "west": None, "up": None, "down": None,
        })
        # Inner dark depth block strictly thinner in X/Y behind the hollow cavity for subtle 3D side relief
        b.all_faces_box(head, "blade_center_depth", (7.15, 22.8, 7.35), (8.85, 24.5, 8.65), uv_shaft_cap, uv_shaft_cap, rotation=(0, 0, 45), origin=(8.0, 23.65, 8.0))
        # Suspended glowing crystal heart jewel peeking crisp & small in the center
        b.all_faces_box(head, "blade_heart_gem",    (7.45, 23.75, 7.15), (8.55, 24.85, 8.85), uv_white_gem, uv_white_gem, rotation=(0, 0, 45), origin=(8.0, 24.3, 8.0))
    else:
        # Awakened Ranged Form: split kite blade plate + hovering violet prism core + floating shards
        b.cube(head, "blade_ranged_plate", (3.4, 17.6, 7.5), (12.6, 30.4, 8.5), {
            "north": uv_kite, "south": uv_kite,
            "east": None, "west": None, "up": None, "down": None,
        })
        b.all_faces_box(head, "ranged_core_gem",   (7.2, 23.2, 7.1), (8.8, 24.8, 8.9), uv_white_gem, uv_white_gem, rotation=(0, 0, 45), origin=(8.0, 24.0, 8.0))
        b.all_faces_box(head, "ranged_prong_l",    (4.9, 20.6, 7.45), (6.0, 25.0, 8.55), uv_filigree, uv_blade_side, rotation=(0, 0, -22.5), origin=(5.45, 22.8, 8.0))
        b.all_faces_box(head, "ranged_prong_r",    (10.0, 20.6, 7.45), (11.1, 25.0, 8.55), uv_filigree, uv_blade_side, rotation=(0, 0, 22.5), origin=(10.55, 22.8, 8.0))
        b.all_faces_box(head, "ranged_float_l",    (2.4, 21.9, 7.5), (3.5, 23.0, 8.5), uv_white_gem, uv_white_gem, rotation=(0, 0, 45), origin=(2.95, 22.45, 8.0))
        b.all_faces_box(head, "ranged_float_r",    (12.5, 21.9, 7.5), (13.6, 23.0, 8.5), uv_white_gem, uv_white_gem, rotation=(0, 0, 45), origin=(13.05, 22.45, 8.0))

    return b.to_dict(), atlas


def subset_model(model, keep_groups):
    """Clone model retaining only specified group names (for construction stage renders)."""
    keep_uuids = {g["uuid"] for g in model["groups"] if g["name"] in keep_groups}
    kept_elem_uuids = set()

    def walk(nodes):
        res = []
        for n in nodes:
            if isinstance(n, dict):
                ch = walk(n.get("children", []))
                if n["uuid"] in keep_uuids or ch:
                    res.append({"uuid": n["uuid"], "isOpen": True, "children": ch})
            elif n in kept_elem_uuids:
                res.append(n)
        return res

    # first pass collect element uuids directly inside kept groups
    def collect(nodes, inside=False):
        for n in nodes:
            if isinstance(n, dict):
                collect(n.get("children", []), inside or (n["uuid"] in keep_uuids))
            elif inside:
                kept_elem_uuids.add(n)

    collect(model["outliner"], False)
    m2 = json.loads(json.dumps(model))
    m2["elements"] = [e for e in model["elements"] if e["uuid"] in kept_elem_uuids]
    m2["groups"] = [g for g in model["groups"] if g["uuid"] in keep_uuids or g["name"] == "amethyst_spear"]
    m2["outliner"] = walk(model["outliner"])
    return m2


def make_comparison_image(ref_path, model_dict, out_path):
    """Side-by-side comparison: MCModels Image 1 (cropped upper weapon zone) vs our hero45 render."""
    size = 540
    ref = Image.open(ref_path).convert("RGB")
    # Crop weapon region above title text in ref_01 so both sides frame the spear cleanly
    rw, rh = ref.size
    ref_crop = ref.crop((0, 0, rw, int(rh * 0.72))).resize((size, size), Image.Resampling.NEAREST)
    ours = studio.render_model_image(model_dict, view="hero45", size=size, no_grid=True)

    board = Image.new("RGB", (size * 2 + 24, size + 56), (16, 13, 24))
    d = ImageDraw.Draw(board)
    d.text((16, 16), "ANH GOC THAM CHIEU — MCModels #17718 (Lost Assets)", fill=(228, 199, 235))
    d.text((size + 28, 16), "MODEL TAI TAO — Blockbench 5.0 (hero45 render)", fill=(205, 163, 255))
    board.paste(ref_crop, (8, 46))
    board.paste(ours, (size + 16, 46))
    board.save(out_path)


def make_texture_preview(atlas, out_path):
    """8x nearest-neighbor upscaled side-by-side Albedo + Emissive preview with grid labels."""
    scale = 8
    w, h = atlas.w * scale, atlas.h * scale
    checker = Image.new("RGB", (w, h), (34, 30, 44))
    cd = ImageDraw.Draw(checker)
    for y in range(0, h, scale * 4):
        for x in range(0, w, scale * 4):
            if ((x // (scale * 4)) + (y // (scale * 4))) % 2 == 0:
                cd.rectangle([x, y, x + scale * 4, y + scale * 4], fill=(46, 40, 58))
    alb_big = atlas.img.resize((w, h), Image.Resampling.NEAREST)
    checker.paste(alb_big, (0, 0), alb_big)

    emit_bg = Image.new("RGB", (w, h), (6, 4, 12))
    emit_big = atlas.emit.resize((w, h), Image.Resampling.NEAREST)
    emit_bg.paste(emit_big, (0, 0), emit_big)

    board = Image.new("RGB", (w * 2 + 30, h + 52), (16, 13, 24))
    d = ImageDraw.Draw(board)
    d.text((12, 14), "ALBEDO — amethyst_spear.png (64x64, zoom 8x)", fill=(228, 199, 235))
    d.text((w + 22, 14), "EMISSIVE — amethyst_spear_e.png (64x64, zoom 8x)", fill=(247, 236, 252))
    board.paste(checker, (10, 42))
    board.paste(emit_bg, (w + 20, 42))
    board.save(out_path)


def export_faithful_java_item(model_dict, out_path, texture_ref):
    tw, th = model_dict["resolution"]["width"], model_dict["resolution"]["height"]
    display = {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 2.5, 1.0], "scale": [1.35, 1.35, 1.35]},
        "thirdperson_lefthand":  {"rotation": [0, 90, 0],  "translation": [0.0, 2.5, 1.0], "scale": [1.35, 1.35, 1.35]},
        "firstperson_righthand": {"rotation": [12, -85, 8], "translation": [2.2, 2.0, 0.8], "scale": [0.85, 0.85, 0.85]},
        "firstperson_lefthand":  {"rotation": [12, 85, -8], "translation": [2.2, 2.0, 0.8], "scale": [0.85, 0.85, 0.85]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 4.5, 0.0], "scale": [0.68, 0.68, 0.68]},
        "gui":    {"rotation": [0, 0, -45], "translation": [-0.5, -0.5, 0.0], "scale": [0.58, 0.58, 0.58]},
        "head":   {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed":  {"rotation": [0, 0, -45], "translation": [0.0, -0.5, 0.0], "scale": [0.68, 0.68, 0.68]},
    }
    out = {
        "credit": "Independent fan recreation inspired by public MCModels #17718 preview imagery (not original author asset).",
        "texture_size": [tw, th],
        "textures": {"0": texture_ref, "particle": texture_ref},
        "elements": [],
        "display": display,
    }
    for e in model_dict["elements"]:
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": {}}
        r = e.get("rotation", [0, 0, 0])
        nz = [(i, v) for i, v in enumerate(r) if abs(v) > 1e-6]
        if nz:
            i, v = nz[0]
            el["rotation"] = {"angle": v, "axis": "xyz"[i], "origin": e["origin"]}
        for fn, fd in e["faces"].items():
            if fd.get("texture") is None:
                continue
            u = fd["uv"]
            el["faces"][fn] = {
                "uv": [round(u[0] * 16.0 / tw, 4), round(u[1] * 16.0 / th, 4),
                       round(u[2] * 16.0 / tw, 4), round(u[3] * 16.0 / th, 4)],
                "texture": "#0",
            }
        out["elements"].append(el)
    Path(out_path).write_text(json.dumps(out, indent=2), encoding="utf-8")


def dump_cube_table(model_dict, out_json, out_md):
    gmap = {g["uuid"]: g["name"] for g in model_dict["groups"]}
    elem_group = {}

    def walk(nodes, gname="root"):
        for n in nodes:
            if isinstance(n, dict):
                walk(n.get("children", []), gmap.get(n["uuid"], gname))
            else:
                elem_group[n] = gname

    walk(model_dict["outliner"])
    rows = []
    md_lines = [
        "| Nhóm | Tên Cube | From (X, Y, Z) | To (X, Y, Z) | Size | Pivot | Rotation |",
        "|---|---|---|---|---|---|---|",
    ]
    for e in model_dict["elements"]:
        g = elem_group.get(e["uuid"], "root")
        f, t, o, r = e["from"], e["to"], e["origin"], e["rotation"]
        sz = [round(t[i] - f[i], 2) for i in range(3)]
        rows.append({"group": g, "name": e["name"], "from": f, "to": t, "size": sz, "pivot": o, "rotation": r})
        md_lines.append(
            f"| `{g}` | `{e['name']}` | `{f}` | `{t}` | `{sz}` | `{o}` | `{r}` |"
        )
    Path(out_json).write_text(json.dumps(rows, indent=2), encoding="utf-8")
    Path(out_md).write_text("\n".join(md_lines) + "\n", encoding="utf-8")


def main():
    OUT_REMASTER.mkdir(parents=True, exist_ok=True)
    melee_dict, melee_atlas = build_spear("amethyst_spear", ranged=False)
    ranged_dict, ranged_atlas = build_spear("amethyst_spear_ranged", ranged=True)

    # 1. Save standalone deliverable folder packs/amethyst-spear/amethyst_spear_remaster/
    bb_path = OUT_REMASTER / "amethyst_spear.bbmodel"
    bb_path.write_text(json.dumps(melee_dict, indent=2), encoding="utf-8")
    melee_atlas.save(OUT_REMASTER / "amethyst_spear.png")
    export_faithful_java_item(melee_dict, OUT_REMASTER / "amethyst_spear.json", "amethyst_spear:item/amethyst_spear_melee")
    dump_cube_table(melee_dict, OUT_REMASTER / "cube_coordinates.json", OUT_REMASTER / "cube_coordinates.md")

    # 2. Save progressive construction stage renders
    stages = [
        ("stage1_shaft_pommel.png", {"pommel_crystals", "shaft"}, True, "front"),
        ("stage2_guard_filigree.png", {"pommel_crystals", "shaft", "crystal_guard"}, True, "front"),
        ("stage3_spearhead_shards.png", {"pommel_crystals", "shaft", "floating_shaft_shards", "crystal_guard", "spearhead"}, True, "front"),
        ("stage4_textured_final.png", {"pommel_crystals", "shaft", "floating_shaft_shards", "crystal_guard", "spearhead"}, False, "hero45"),
    ]
    for fname, grp_set, is_clay, vw in stages:
        sub = subset_model(melee_dict, grp_set)
        im = studio.render_model_image(sub, view=vw, size=540, clay=is_clay, no_grid=(vw == "hero45"))
        im.save(OUT_REMASTER / fname)
        print(f"rendered {fname}")

    # 3. Contact sheet, texture 8x preview & side-by-side comparison vs MCModels Image 1
    studio.make_contact_sheet(bb_path, OUT_REMASTER / "preview_contact_sheet.png", panel_size=440)
    make_texture_preview(melee_atlas, OUT_REMASTER / "amethyst_spear_texture_preview_8x.png")
    if REF_IMG_PATH.exists():
        make_comparison_image(REF_IMG_PATH, melee_dict, OUT_REMASTER / "preview_comparison_ref_vs_model.png")

    # 4. Also sync into main pack models + resourcepack + ItemsAdder + renders
    melee_pack = json.loads(json.dumps(melee_dict))
    melee_pack["name"] = "amethyst_spear_melee"
    melee_pack["model_identifier"] = "amethyst_spear_melee"
    melee_pack["textures"][0]["name"] = "amethyst_spear_melee.png"
    (MODELS_DIR / "amethyst_spear_melee.bbmodel").write_text(json.dumps(melee_pack), encoding="utf-8")
    melee_atlas.save(MODELS_DIR / "amethyst_spear_melee.png")
    (MODELS_DIR / "amethyst_spear_ranged.bbmodel").write_text(json.dumps(ranged_dict), encoding="utf-8")
    ranged_atlas.save(MODELS_DIR / "amethyst_spear_ranged.png")

    # Sync exported Java item JSON + textures to Vanilla RP and ItemsAdder
    for target_root in [
        Path(__file__).resolve().parents[1] / "resourcepack" / "assets" / "amethyst_spear",
        Path(__file__).resolve().parents[1] / "ItemsAdder" / "contents" / "amethyst_spear" / "resourcepack" / "assets" / "amethyst_spear",
    ]:
        export_faithful_java_item(melee_pack, target_root / "models" / "item" / "amethyst_spear_melee.json", "amethyst_spear:item/amethyst_spear_melee")
        export_faithful_java_item(ranged_dict, target_root / "models" / "item" / "amethyst_spear_ranged.json", "amethyst_spear:item/amethyst_spear_ranged")
        for fn in ("amethyst_spear_melee.png", "amethyst_spear_melee_e.png", "amethyst_spear_ranged.png", "amethyst_spear_ranged_e.png"):
            shutil.copy2(MODELS_DIR / fn, target_root / "textures" / "item" / fn)

    studio.make_contact_sheet(MODELS_DIR / "amethyst_spear_melee.bbmodel", RENDERS_DIR / "amethyst_spear_melee_sheet.png", panel_size=400)
    studio.make_contact_sheet(MODELS_DIR / "amethyst_spear_ranged.bbmodel", RENDERS_DIR / "amethyst_spear_ranged_sheet.png", panel_size=400)

    print(f"DONE: amethyst_spear.bbmodel ({len(melee_dict['elements'])} cubes, {len(melee_dict['groups'])} groups)")
    print(f"DONE: amethyst_spear_ranged.bbmodel ({len(ranged_dict['elements'])} cubes, {len(ranged_dict['groups'])} groups)")


if __name__ == "__main__":
    main()
