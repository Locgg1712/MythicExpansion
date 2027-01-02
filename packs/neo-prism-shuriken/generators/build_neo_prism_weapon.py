#!/usr/bin/env python3
"""Procedural generator for Neo Prism Shuriken main weapon (V2 — reference-matched).

Faithfully reproduces the real reference frames (f_002, f_014, f_030, f_035, f_037, f_039):
- Solid axis-aligned beveled square warm-gunmetal metallic hub (ZERO emission on metal)
- Proud glowing neon hot-magenta cyber-visor / split-V fox-mask sigil on hub faces
- 4 razor-sharp diagonal kite/arrowhead blades shooting from the 4 hub CORNERS (NE, NW, SE, SW)
  using valid Java single-axis Z rotations (±45°):
    * Electric Cyan / Ice-Blue inner core right at the hub corner
    * Electric Blue-Violet faceted prism body
    * Hot Neon Magenta-Pink swept razor shoulders & needle tip
- Slim 3D faceted central prism spine blocks + transparent-sided alpha-cutout kite vanes
- Strict quantized pixel-art palette (<= 22 colours), white-core <= 20%
- light_emission: 15 is injected deterministically into exported Java JSON by package_pack.py
  so headless WebGPU renders saturated cyan/violet/magenta colours without white washout.
"""
from __future__ import annotations

import base64
import io
import json
import math
import uuid
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
MODELS_DIR = ROOT / "models"
MODELS_DIR.mkdir(parents=True, exist_ok=True)


def det_uuid(tag: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"neo-prism-shuriken.weapon.v2.{tag}"))


# Quantized 18-colour palette directly sampled from reference frames (warm smoky metal + cyber-neon)
PALETTE = {
    "metal_void":  (32, 26, 32),     # Dark recessed groove
    "metal_dark":  (54, 46, 52),     # Warm charcoal-gunmetal shadow
    "metal_base":  (82, 71, 76),     # Reference warm taupe-gunmetal plate
    "metal_mid":   (112, 99, 102),   # Beveled edge midtone
    "metal_hi":    (150, 134, 132),  # Top warm metallic rim highlight
    "cyan_dark":   (0, 132, 212),    # Deep electric blue-cyan
    "cyan_base":   (0, 208, 255),    # Electric cyan core
    "cyan_hi":     (68, 240, 255),   # Bright ice-cyan
    "ice_white":   (238, 252, 255),  # Crisp pinpoint highlight
    "blue_elec":   (44, 118, 255),   # Cyan-to-violet bridge
    "vio_dark":    (76, 34, 188),    # Deep indigo-violet
    "vio_base":    (124, 54, 255),   # Electric cyber violet
    "vio_hi":      (184, 52, 255),   # Violet-magenta bridge
    "mag_dark":    (192, 18, 152),   # Deep magenta rim
    "mag_base":    (255, 28, 206),   # Hot neon magenta-pink
    "pink_hi":     (255, 96, 204),   # Bright neon rose-pink
    "pink_core":   (255, 178, 234),  # Soft glowing pink inner glint
    "rose_trim":   (214, 78, 128),   # Subtle metallic rim rose accent
}


def paint_weapon_atlas() -> tuple[Image.Image, Image.Image, dict[str, list[int]]]:
    """Paint crisp 128x128 pixel-art atlas matching f_037/f_039/f_014."""
    W, H = 128, 128
    albedo = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    emissive = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    a_px = albedo.load()
    e_px = emissive.load()
    P = PALETTE
    regions: dict[str, list[int]] = {}

    def put_px(x: int, y: int, cname: str, em_alpha: int = 0) -> None:
        rgb = P[cname]
        a_px[x, y] = (*rgb, 255)
        if em_alpha > 0:
            e_px[x, y] = (*rgb, em_alpha)

    def fill_rect(name: str, x0: int, y0: int, x1: int, y1: int, fn) -> None:
        regions[name] = [x0, y0, x1, y1]
        rw, rh = x1 - x0, y1 - y0
        for y in range(y0, y1):
            v = (y - y0) / max(1, rh - 1)
            for x in range(x0, x1):
                u = (x - x0) / max(1, rw - 1)
                res = fn(u, v, x - x0, y - y0, rw, rh)
                if res is None or res[0] is None:
                    a_px[x, y] = (0, 0, 0, 0)
                    continue
                put_px(x, y, res[0], res[1])

    # Reserve transparent region [0, 0, 2, 2] for invisible thin-plane edges
    regions["empty"] = [0, 0, 2, 2]

    # 1. Solid beveled square warm-gunmetal hub face (28x28 -> ~5px/u for 5.6x5.6u)
    def hub_face(u, v, ix, iy, rw, rh):
        edge = min(ix, iy, rw - 1 - ix, rh - 1 - iy)
        if edge == 0:
            return ("metal_hi" if (ix + iy) < (rw + rh - 2) * 0.55 else "metal_mid"), 0
        if edge == 1:
            return "metal_mid", 0
        if edge == 2:
            return "metal_dark", 0
        if edge == 3:
            return "metal_base", 0
        # Subtle recessed inner bevel frame
        if edge == 4 and (ix < 8 or ix >= rw - 8 or iy < 8 or iy >= rh - 8):
            return "metal_dark", 0
        # Subtle metallic grain without breaking style
        if (ix + iy * 2) % 11 == 0 and 6 < ix < rw - 7 and 6 < iy < rh - 7:
            return "metal_mid", 0
        return "metal_base", 0

    fill_rect("hub_plate", 4, 4, 32, 32, hub_face)

    # 2. Outer hub rim frame (30x30) — dark metallic chamfer with subtle rose-pink rim gleam
    def hub_rim(u, v, ix, iy, rw, rh):
        edge = min(ix, iy, rw - 1 - ix, rh - 1 - iy)
        if edge == 0:
            if ix in (0, 1, rw - 2, rw - 1) and iy in (0, 1, rh - 2, rh - 1):
                return "metal_hi", 0
            return "rose_trim", 0
        if edge == 1:
            return "metal_hi", 0
        return "metal_dark", 0

    fill_rect("hub_rim", 36, 4, 66, 34, hub_rim)

    # 3. Hub metallic side strip with neon rose-magenta center seam (28x6)
    def hub_side(u, v, ix, iy, rw, rh):
        if iy in (0, rh - 1):
            return "metal_dark", 0
        if iy in (2, 3):
            return "rose_trim", 200
        return "metal_mid", 0

    fill_rect("hub_side", 4, 38, 32, 44, hub_side)

    # 4. Iconic glowing magenta cyber-visor / split-V fox-mask emblem (24x24, alpha-cutout outside!)
    def visor_sigil(u, v, ix, iy, rw, rh):
        cx = (rw - 1) / 2.0
        cy = (rh - 1) / 2.0
        ax = abs(ix - cx) / cx   # 0..1 from center
        ny = (iy - cy) / cy      # -1 top .. +1 bottom

        # Twin fierce angled fox-visor eyes (`\` `/`) matching f_037 / f_039!
        # Lower edge slopes downward from inner-bottom to outer-top: ny ≈ 0.38 - 0.85 * ax
        eye_y = 0.32 - 0.78 * ax
        dist_eye = abs(ny - eye_y)
        in_eye_x = 0.16 <= ax <= 0.86
        if in_eye_x and dist_eye < 0.14:
            if dist_eye < 0.055 and 0.24 <= ax <= 0.72:
                return "pink_core", 255
            return "pink_hi", 255
        if in_eye_x and dist_eye < 0.25:
            return "mag_base", 255
        if in_eye_x and dist_eye < 0.34:
            return "mag_dark", 220

        # Inner angled fangs / brow accents framing center gap
        if 0.08 <= ax <= 0.32 and 0.12 <= ny <= 0.56:
            brow_dist = abs((ny - 0.12) - (0.32 - ax) * 1.45)
            if brow_dist < 0.12:
                return "mag_base", 245

        # Subtle glowing top chevron bar
        if ax <= 0.55 and abs(ny + 0.62 - 0.22 * ax) < 0.10:
            return ("pink_hi" if ax < 0.30 else "mag_base"), 240
        if ax <= 0.60 and abs(ny + 0.62 - 0.22 * ax) < 0.17:
            return "vio_hi", 215

        return None, 0

    fill_rect("emblem", 70, 4, 94, 28, visor_sigil)

    # 5. Corner collar clasp (10x6, unlit dark gunmetal)
    def collar_face(u, v, ix, iy, rw, rh):
        if iy == 0:
            return "metal_hi", 0
        if ix in (0, rw - 1):
            return "metal_dark", 0
        if iy == rh - 1:
            return "metal_void", 0
        return "metal_base", 0

    fill_rect("collar", 98, 4, 108, 10, collar_face)

    # 6. Corner cyan socket gem (6x6)
    def corner_gem(u, v, ix, iy, rw, rh):
        dx = abs(ix - (rw - 1) / 2.0)
        dy = abs(iy - (rh - 1) / 2.0)
        if dx < 0.9 and dy < 0.9:
            return "ice_white", 255
        if dx + dy <= 2.4:
            return "cyan_hi", 255
        return "cyan_dark", 230

    fill_rect("corner_gem", 98, 14, 104, 20, corner_gem)

    # 7. RAZOR-SHARP KITE / ARROWHEAD OUTER BLADE VANE (30x46, alpha-cutout!)
    # v=0 (top) = RAZOR MAGENTA TIP; v=1 (bottom) = CYAN CORE AT HUB CORNER
    def kite_outer(u, v, ix, iy, rw, rh):
        ax = abs(u - 0.5) * 2.0  # 0 center .. 1 edge
        t = 1.0 - v              # 0 root (hub corner) .. 1 needle tip

        # Sharp swept kite / arrowhead envelope:
        # widens quickly from 0.24 at root to 0.96 at shoulder (t=0.28), then tapers straight to 0.0 at tip (t=1.0)
        if t < 0.28:
            half_w = 0.24 + (t / 0.28) * 0.72
        else:
            half_w = max(0.0, 0.96 * (1.0 - (t - 0.28) / 0.72))

        if ax > half_w:
            return None, 0

        # Distance from outer blade edge (0 at razor edge, >0 inside)
        edge_d = half_w - ax

        # Blazing hot neon magenta-pink outer razor rim all along the swept taper!
        if t > 0.78:
            if ax < half_w * 0.35 and t < 0.92:
                return "pink_core", 255
            return ("pink_hi" if edge_d < 0.14 else "mag_base"), 255
        if edge_d < 0.13:
            return ("pink_hi" if t > 0.42 else "mag_base"), 255
        if edge_d < 0.25 and t > 0.20:
            return ("mag_base" if t > 0.48 else "vio_hi"), 255

        # Electric cyan/ice-blue heart right near the hub corner!
        if t < 0.44 and ax < (0.62 - t * 0.95):
            if t < 0.22 and ax < 0.16:
                return "ice_white", 255
            if t < 0.34 and ax < 0.32:
                return "cyan_hi", 255
            return "cyan_base", 255

        # Smooth electric blue -> cyber violet -> magenta-violet crystal body
        if t < 0.50:
            return ("blue_elec" if ax < half_w * 0.55 else "cyan_dark"), 245
        if t < 0.68:
            return ("vio_base" if ax < half_w * 0.48 else "vio_dark"), 250
        return ("vio_hi" if ax < half_w * 0.45 else "mag_dark"), 255

    fill_rect("kite_outer", 4, 52, 34, 98, kite_outer)

    # 8. INNER FACETED CRYSTAL PRISM VANE (22x38, alpha-cutout!) — adds layered depth in 3/4 view
    def kite_inner(u, v, ix, iy, rw, rh):
        ax = abs(u - 0.5) * 2.0
        t = 1.0 - v
        if t < 0.25:
            half_w = 0.22 + (t / 0.25) * 0.68
        else:
            half_w = max(0.0, 0.90 * (1.0 - (t - 0.25) / 0.75))
        if ax > half_w:
            return None, 0
        if t < 0.38 and ax < 0.45:
            return ("ice_white" if (ax < 0.15 and t < 0.22) else "cyan_hi"), 255
        if t < 0.58:
            return ("cyan_base" if ax < 0.30 else "blue_elec"), 250
        if t < 0.78:
            return ("vio_hi" if ax < 0.35 else "vio_base"), 252
        return ("pink_core" if ax < 0.28 else "mag_base"), 255

    fill_rect("kite_inner", 40, 52, 62, 90, kite_inner)

    # 9. Slim 3D centerline prism spine strips (8x14 each)
    def spine_root(u, v, ix, iy, rw, rh):
        if ix in (3, 4):
            return "ice_white", 255
        if ix in (2, 5):
            return "cyan_hi", 255
        return "cyan_base", 250

    fill_rect("spine_root", 68, 52, 76, 66, spine_root)

    def spine_mid(u, v, ix, iy, rw, rh):
        t = 1.0 - v
        if ix in (3, 4) and t < 0.5:
            return "cyan_hi", 255
        if t < 0.45:
            return "blue_elec", 248
        if t < 0.78:
            return "vio_hi", 252
        return "mag_base", 255

    fill_rect("spine_mid", 80, 52, 88, 66, spine_mid)

    def spine_tip(u, v, ix, iy, rw, rh):
        t = 1.0 - v
        if ix in (3, 4) and t > 0.55:
            return "pink_core", 255
        if t > 0.45:
            return "pink_hi", 255
        return "mag_base", 255

    fill_rect("spine_tip", 92, 52, 100, 66, spine_tip)

    return albedo, emissive, regions


def make_cube(
    name: str,
    fr: list[float],
    to: list[float],
    faces: dict[str, dict],
    *,
    rotation: list[float] | None = None,
    origin: list[float] | None = None,
    color: int = 0,
) -> dict:
    return {
        "name": name,
        "type": "cube",
        "from": [round(v, 4) for v in fr],
        "to": [round(v, 4) for v in to],
        "origin": [round(v, 4) for v in (origin if origin is not None else [8.0, 8.0, 8.0])],
        "rotation": [round(v, 4) for v in (rotation if rotation is not None else [0.0, 0.0, 0.0])],
        "inflate": 0,
        "box_uv": False,
        "rescale": False,
        "locked": False,
        "autouv": 0,
        "color": color,
        "faces": faces,
        "uuid": det_uuid(f"cube.{name}"),
    }


def flat_plane_faces(uv_rect: list[int], empty_uv: list[int], tex: int = 0) -> dict[str, dict]:
    """Map north/south to sprite UV and side faces to transparent empty UV (no boxy edges!)."""
    return {
        "north": {"uv": list(uv_rect), "texture": tex},
        "south": {"uv": list(uv_rect), "texture": tex},
        "east": {"uv": list(empty_uv), "texture": tex},
        "west": {"uv": list(empty_uv), "texture": tex},
        "up": {"uv": list(empty_uv), "texture": tex},
        "down": {"uv": list(empty_uv), "texture": tex},
    }


def all_faces(uv_rect: list[int], side_uv: list[int], tex: int = 0) -> dict[str, dict]:
    return {
        "north": {"uv": list(uv_rect), "texture": tex},
        "south": {"uv": list(uv_rect), "texture": tex},
        "east": {"uv": list(side_uv), "texture": tex},
        "west": {"uv": list(side_uv), "texture": tex},
        "up": {"uv": list(side_uv), "texture": tex},
        "down": {"uv": list(side_uv), "texture": tex},
    }


def build_weapon_bbmodel() -> tuple[dict, Image.Image, Image.Image]:
    albedo, emissive, r = paint_weapon_atlas()
    elements: list[dict] = []
    groups: list[dict] = []

    def add_group(name: str, origin: list[float], child_uuids: list) -> dict:
        g_uuid = det_uuid(f"group.{name}")
        groups.append({
            "name": name,
            "origin": [round(v, 4) for v in origin],
            "rotation": [0.0, 0.0, 0.0],
            "color": 0,
            "uuid": g_uuid,
            "export": True,
            "mirror_uv": False,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
        })
        return {"uuid": g_uuid, "isOpen": True, "children": child_uuids}

    # --- 1. Solid Axis-Aligned Square Warm-Gunmetal Hub + Glowing Magenta Cyber-Visor ---
    hub_children: list[str] = []
    hub_cubes = [
        make_cube("hub_plate", [5.2, 5.2, 7.35], [10.8, 10.8, 8.65],
                  all_faces(r["hub_plate"], r["hub_side"]), color=7),
        make_cube("hub_rim", [4.9, 4.9, 7.55], [11.1, 11.1, 8.45],
                  all_faces(r["hub_rim"], r["hub_side"]), color=7),
        make_cube("core_emblem_plate", [5.6, 5.6, 7.22], [10.4, 10.4, 8.78],
                  flat_plane_faces(r["emblem"], r["empty"]), color=2),
    ]
    for c in hub_cubes:
        elements.append(c)
        hub_children.append(c["uuid"])

    # --- 2. Four Diagonal Corner Razor-Kite Blades (NE, NW, SE, SW) ---
    # Valid single-axis Java rotations: ±45° around Z at [8, 8, 8]
    # (+45° maps +Y -> NW and -Y -> SE; -45° maps +Y -> NE and -Y -> SW)
    blade_specs = [
        ("blade_ne", +1, -45.0, [10.25, 10.25, 8.0]),
        ("blade_nw", +1, +45.0, [5.75,  10.25, 8.0]),
        ("blade_se", -1, +45.0, [10.25, 5.75,  8.0]),
        ("blade_sw", -1, -45.0, [5.75,  5.75,  8.0]),
    ]
    blade_groups = []

    def flip_v(uv: list[int], is_down: bool) -> list[int]:
        return [uv[0], uv[3], uv[2], uv[1]] if is_down else list(uv)

    for bname, y_sgn, rot_z, pivot in blade_specs:
        is_down = y_sgn < 0
        b_children: list[str] = []

        def y_box(r0: float, r1: float) -> tuple[float, float]:
            if y_sgn > 0:
                return 8.0 + r0, 8.0 + r1
            return 8.0 - r1, 8.0 - r0

        parts = [
            # Dark corner clasp seated onto square hub corner (unlit)
            ("collar",     0.95, 2.95, 4.05, 0.50, all_faces(r["collar"], r["collar"]), 7),
            # Tiny glowing cyan corner energy socket
            ("corner_gem", 0.58, 3.65, 4.45, 0.58, all_faces(r["corner_gem"], r["corner_gem"]), 3),
            # Razor-sharp outer alpha-cutout kite vane (zero boxy sides!)
            ("vane_outer", 2.35, 3.70, 10.55, 0.08, flat_plane_faces(flip_v(r["kite_outer"], is_down), r["empty"]), 2),
            # Slightly narrower inner crystal diamond plane for lush depth in 3/4 view
            ("vane_inner", 1.55, 4.05, 9.55, 0.19, flat_plane_faces(flip_v(r["kite_inner"], is_down), r["empty"]), 3),
            # 3 slim tapered 3D centerline prism spine segments for crisp side silhouette
            ("spine_root", 0.52, 4.05, 5.75, 0.34, all_faces(flip_v(r["spine_root"], is_down), flip_v(r["spine_root"], is_down)), 3),
            ("spine_mid",  0.38, 5.65, 7.65, 0.25, all_faces(flip_v(r["spine_mid"], is_down), flip_v(r["spine_mid"], is_down)), 1),
            ("spine_tip",  0.22, 7.55, 9.40, 0.15, all_faces(flip_v(r["spine_tip"], is_down), flip_v(r["spine_tip"], is_down)), 2),
        ]
        for suf, half_w, r0, r1, half_z, faces, col in parts:
            y0, y1 = y_box(r0, r1)
            c = make_cube(
                f"{bname}_{suf}",
                [8.0 - half_w, y0, 8.0 - half_z],
                [8.0 + half_w, y1, 8.0 + half_z],
                faces,
                rotation=[0.0, 0.0, rot_z],
                origin=[8.0, 8.0, 8.0],
                color=col,
            )
            elements.append(c)
            b_children.append(c["uuid"])
        blade_groups.append(add_group(bname, pivot, b_children))

    hub_grp = add_group("core_hub", [8.0, 8.0, 8.0], hub_children)
    root_node = add_group("grip", [8.0, 8.0, 8.0], [hub_grp] + blade_groups)

    buf = io.BytesIO()
    albedo.save(buf, format="PNG")
    data_url = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

    # Blades already form an X at ±45° around the upright square hub -> GUI rotation = [0, 0, 0]!
    display = {
        "thirdperson_righthand": {"rotation": [10, 85, -12], "translation": [0.0, 0.6, 0.75], "scale": [0.68, 0.68, 0.68]},
        "thirdperson_lefthand":  {"rotation": [10, -85, 12], "translation": [0.0, 0.6, 0.75], "scale": [0.68, 0.68, 0.68]},
        "firstperson_righthand": {"rotation": [12, -60, 16], "translation": [1.8, 2.2, 0.4],  "scale": [0.58, 0.58, 0.58]},
        "firstperson_lefthand":  {"rotation": [12, 60, -16], "translation": [1.8, 2.2, 0.4],  "scale": [0.58, 0.58, 0.58]},
        "ground":                {"rotation": [90, 0, 0],    "translation": [0.0, 2.0, 0.0],  "scale": [0.54, 0.54, 0.54]},
        "gui":                   {"rotation": [0, 0, 0],     "translation": [0.0, 0.0, 0.0],  "scale": [0.80, 0.80, 0.80]},
        "head":                  {"rotation": [0, 0, 0],     "translation": [0.0, 12.0, 0.0], "scale": [0.85, 0.85, 0.85]},
        "fixed":                 {"rotation": [0, 0, 0],     "translation": [0.0, 0.0, 0.0],  "scale": [0.90, 0.90, 0.90]},
    }

    bbmodel = {
        "meta": {"format_version": "5.0", "model_format": "java_block", "box_uv": False},
        "name": "neo_prism_shuriken",
        "model_identifier": "neo_prism_shuriken",
        "visible_box": [1, 1, 0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "ambientocclusion": False,
        "front_gui_light": True,
        "resolution": {"width": 128, "height": 128},
        "elements": elements,
        "groups": groups,
        "outliner": [root_node],
        "textures": [
            {
                "name": "neo_prism_shuriken.png",
                "path": "neo_prism_shuriken.png",
                "folder": "item",
                "namespace": "neo_prism_shuriken",
                "id": "0",
                "width": 128,
                "height": 128,
                "uv_width": 128,
                "uv_height": 128,
                "particle": True,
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
                "uuid": det_uuid("texture.main"),
                "source": data_url,
            }
        ],
        "display": display,
        "animations": [],
    }
    return bbmodel, albedo, emissive


def main() -> None:
    bbmodel, albedo, emissive = build_weapon_bbmodel()
    bb_path = MODELS_DIR / "neo_prism_shuriken.bbmodel"
    albedo_path = MODELS_DIR / "neo_prism_shuriken.png"
    em_path = MODELS_DIR / "neo_prism_shuriken_e.png"

    bb_path.write_text(json.dumps(bbmodel, indent=2), encoding="utf-8")
    albedo.save(albedo_path)
    emissive.save(em_path)
    print(f"Wrote {bb_path} ({len(bbmodel['elements'])} elements, {len(bbmodel['groups'])} groups)")

    arr = np.array(albedo)
    opaque = arr[:, :, 3] > 200
    uniq = len(np.unique(arr[opaque][:, :3], axis=0))
    white = opaque & (arr[:, :, 0] > 235) & (arr[:, :, 1] > 240) & (arr[:, :, 2] > 240)
    print(f"Palette unique colours: {uniq} (target <= 28), white-core ratio: {100.0 * white.sum() / max(1, opaque.sum()):.1f}% (target <= 20%)")


if __name__ == "__main__":
    main()
