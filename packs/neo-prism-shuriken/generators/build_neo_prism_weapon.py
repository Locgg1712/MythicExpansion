#!/usr/bin/env python3
"""Procedural generator for Neo Prism Shuriken main weapon (java_block, 128x128 atlas).

Creates a sharp, symmetric 4-pointed cybernetic prism shuriken in the X-Y item plane
centered at [8, 8, 8] for crisp Java item GUI, ground, and third/first-person poses:
- Crisp quantized pixel-art palette (<= 22 unique colours, authentic MC RPG ramps)
- Dark beveled gunmetal diamond hub (zero emission)
- Proud neon magenta hourglass/Y core emblem (light_emission: 15)
- 4 faceted prism blades (collar -> electric cyan root -> cyber violet body -> hot magenta tip
  with thin ice-white central ridge highlight, <= 20% white area to avoid bloom washout)
- Anatomically rooted bone pivots (zero bad_joints)
- Uniform ~3 px/u texel density across faces
- Embedded PNG + external albedo (.png) and emissive mask (_e.png)
"""
from __future__ import annotations

import base64
import io
import json
import uuid
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
MODELS_DIR = ROOT / "models"
MODELS_DIR.mkdir(parents=True, exist_ok=True)


def det_uuid(tag: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"neo-prism-shuriken.weapon.{tag}"))


# Strict 16-colour Cyber-Neon pixel-art ramp palette (authentic MC style, zero bloat)
PALETTE = {
    "void_black": (16, 18, 28),     # Deep hub recess
    "gun_dark":   (28, 32, 48),     # Dark obsidian shadow
    "gun_base":   (42, 47, 68),     # Gunmetal body (readable on #0D0F18 night bg)
    "gun_mid":    (76, 86, 120),    # Gunmetal bevel
    "gun_hi":     (128, 142, 184),  # Crisp metallic rim highlight (readable on #0D0F18 & 16px Dark)
    "cyan_dark":  (0, 148, 202),    # Deep teal edge
    "cyan_base":  (0, 214, 248),    # Cyber cyan
    "cyan_hi":    (20, 248, 255),   # Electric cyan highlight
    "aqua_soft":  (132, 252, 255),  # Ice-cyan transition
    "vio_dark":   (72, 48, 204),    # Deep indigo-violet
    "vio_base":   (108, 82, 255),   # Cyber violet
    "vio_hi":     (168, 52, 255),   # Bright electric purple
    "mag_dark":   (204, 22, 180),   # Deep magenta edge
    "mag_base":   (255, 36, 232),   # Hot neon magenta
    "pink_hi":    (255, 112, 214),  # Bright pink inner bevel
    "ice_white":  (250, 255, 255),  # Pure crisp luminous spine core
}


def paint_weapon_atlas() -> tuple[Image.Image, Image.Image, dict[str, list[int]]]:
    """Paint a crisp 128x128 pixel-art atlas using strict 16-colour ramps."""
    W, H = 128, 128
    albedo = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    emissive = Image.new("RGBA", (W, H), (0, 0, 0, 0))

    a_px = albedo.load()
    e_px = emissive.load()
    P = PALETTE

    regions: dict[str, list[int]] = {}

    def fill_rect(name: str, x0: int, y0: int, x1: int, y1: int, fn):
        regions[name] = [x0, y0, x1, y1]
        rw, rh = x1 - x0, y1 - y0
        for y in range(y0, y1):
            v = (y - y0) / max(1, rh - 1)
            for x in range(x0, x1):
                u = (x - x0) / max(1, rw - 1)
                cname, em_alpha = fn(u, v, x - x0, y - y0, rw, rh)
                if cname is None:
                    a_px[x, y] = (0, 0, 0, 0)
                    continue
                rgb = P[cname]
                a_px[x, y] = (*rgb, 255)
                if em_alpha > 0:
                    e_px[x, y] = (*rgb, em_alpha)

    # 1. Gunmetal hub face (16x16 @ ~3.3px/u) with hollow 8x8 center window (transparent alpha)
    def hub_face(u, v, ix, iy, rw, rh):
        edge = min(ix, iy, rw - 1 - ix, rh - 1 - iy)
        if edge >= 4:
            return None, 0
        if edge == 0:
            return ("gun_hi" if (ix + iy) < (rw + rh - 2) * 0.55 else "gun_mid"), 0
        if edge == 1:
            return "gun_mid", 0
        if edge == 2:
            return "gun_base", 0
        return "gun_dark", 0

    fill_rect("hub_main", 2, 2, 18, 18, hub_face)

    # 2. Outer gunmetal bevel rim (18x18) with matching hollow center window
    def hub_rim(u, v, ix, iy, rw, rh):
        edge = min(ix, iy, rw - 1 - ix, rh - 1 - iy)
        if edge >= 5:
            return None, 0
        if edge == 0:
            return "gun_hi", 0
        if edge == 1 and (ix in (0, 1, rw - 2, rw - 1) and iy in (0, 1, rh - 2, rh - 1)):
            return "cyan_dark", 180
        if edge == 1 and ((ix + iy) % 3 == 0):
            return "gun_mid", 0
        return "gun_dark", 0

    fill_rect("hub_rim", 22, 2, 40, 20, hub_rim)

    # 3. Collar (10x4 -> matches 2.9x1.1u at ~3.4px/u)
    def collar_face(u, v, ix, iy, rw, rh):
        if iy == 0:
            return "gun_hi", 0
        if abs(ix - (rw - 1) / 2) <= 0.6 and iy in (1, 2):
            return "cyan_hi", 230
        if ix in (0, rw - 1):
            return "gun_dark", 0
        return "gun_mid", 0

    fill_rect("collar", 44, 2, 54, 6, collar_face)

    # 4. Hub inner recess (10x10) — hollow rim only (no dead black backing)
    def recess_face(u, v, ix, iy, rw, rh):
        edge = min(ix, iy, rw - 1 - ix, rh - 1 - iy)
        if edge >= 2:
            return None, 0
        return ("gun_hi" if edge == 0 else "gun_dark"), 0

    fill_rect("recess", 58, 2, 68, 12, recess_face)

    # 5. Core emblem (8x8 -> fully opaque 4-way symmetric faceted crystal, ZERO exposed flat edges!)
    def emblem_face(u, v, ix, iy, rw, rh):
        dx = abs(ix - (rw - 1) / 2.0)
        dy = abs(iy - (rh - 1) / 2.0)
        md = dx + dy
        edge = min(ix, iy, rw - 1 - ix, rh - 1 - iy)
        if dx < 0.75 and dy < 0.75:
            return "ice_white", 255
        if md <= 2.2:
            return "pink_hi", 255
        if edge == 0:
            return "vio_dark", 210
        if md <= 3.6:
            return "mag_base", 255
        return "vio_hi", 230

    fill_rect("emblem", 72, 2, 80, 10, emblem_face)

    # 6. Blade root prism (14x6 -> matches 3.7x1.7u)
    def blade_root(u, v, ix, iy, rw, rh):
        dx = abs(u - 0.5) * 2.0
        if dx < 0.14:
            return ("ice_white" if v < 0.55 else "aqua_soft"), 255
        if dx > 0.78:
            return "cyan_dark", 215
        if v > 0.62:
            return "cyan_base", 240
        if v > 0.25:
            return "cyan_hi", 250
        return "vio_base", 240

    fill_rect("blade_root", 2, 26, 16, 32, blade_root)

    # 7. Blade side fin (4x6)
    def cyan_fin(u, v, ix, iy, rw, rh):
        if ix == 0 or v > 0.8:
            return "cyan_dark", 210
        if v < 0.25:
            return "vio_base", 235
        return "cyan_hi", 245

    fill_rect("cyan_edge", 20, 26, 24, 32, cyan_fin)

    # 8. Blade mid prism (10x7)
    def blade_mid(u, v, ix, iy, rw, rh):
        dx = abs(u - 0.5) * 2.0
        t = 1.0 - v
        if dx < 0.14:
            return ("aqua_soft" if t < 0.5 else "ice_white"), 255
        if dx > 0.74:
            return ("cyan_hi" if t < 0.45 else "mag_dark"), 245
        if t < 0.35:
            return "vio_base", 235
        if t < 0.7:
            return "vio_hi", 245
        return "mag_dark", 248

    fill_rect("blade_mid", 28, 26, 38, 33, blade_mid)

    # 9. Blade tip prism (6x7)
    def blade_tip(u, v, ix, iy, rw, rh):
        dx = abs(u - 0.5) * 2.0
        if dx < 0.18 and v > 0.2:
            return "ice_white" if v < 0.6 else "pink_hi", 255
        if dx > 0.72:
            return "mag_dark", 240
        if v < 0.28:
            return "pink_hi", 255
        if v > 0.72:
            return "vio_hi", 245
        return "mag_base", 255

    fill_rect("blade_tip", 42, 26, 48, 33, blade_tip)

    # 10. Needle point (4x4)
    def needle_face(u, v, ix, iy, rw, rh):
        if ix in (1, 2) and iy == 0:
            return "ice_white", 255
        if ix in (1, 2):
            return "pink_hi", 255
        return "mag_base", 255

    fill_rect("needle", 52, 26, 56, 30, needle_face)

    # 11. Central ridge spine (4x14)
    def ridge_face(u, v, ix, iy, rw, rh):
        t = 1.0 - v
        if t < 0.28:
            return ("cyan_hi" if ix in (1, 2) else "cyan_base"), 255
        if t < 0.58:
            return ("aqua_soft" if ix in (1, 2) else "vio_base"), 255
        if t < 0.80:
            return ("ice_white" if ix in (1, 2) else "vio_hi"), 255
        return ("pink_hi" if ix in (1, 2) else "mag_base"), 255

    fill_rect("blade_spine", 60, 26, 64, 40, ridge_face)

    # 12. Stepped pixel-art side edge strips (match front bevel detail on weapon_side.png)
    def side_metal(u, v, ix, iy, rw, rh):
        if ix == 0:
            return "gun_hi", 0
        if iy % 3 == 0:
            return "gun_mid", 0
        return "gun_dark", 0

    fill_rect("side_metal", 2, 46, 6, 54, side_metal)

    def side_cyan(u, v, ix, iy, rw, rh):
        if ix == 1 and iy in (3, 4):
            return "ice_white", 255
        if iy < 3:
            return ("cyan_hi" if ix == 0 else "aqua_soft"), 245
        if iy < 6:
            return ("cyan_base" if ix == 0 else "cyan_dark"), 235
        return "vio_base", 230

    fill_rect("side_cyan", 10, 46, 13, 54, side_cyan)

    def side_violet(u, v, ix, iy, rw, rh):
        if ix == 1 and iy in (3, 4):
            return "aqua_soft", 250
        if iy < 3:
            return "vio_hi", 245
        if iy < 6:
            return "vio_base", 235
        return "cyan_base", 235

    fill_rect("side_violet", 16, 46, 19, 54, side_violet)

    def side_mag(u, v, ix, iy, rw, rh):
        if ix == 1 and iy in (2, 3):
            return "ice_white", 255
        if iy < 3:
            return "pink_hi", 255
        if iy < 6:
            return "mag_base", 245
        return "vio_hi", 240

    fill_rect("side_mag", 22, 46, 25, 54, side_mag)

    return albedo, emissive, regions


def cube_faces(uv_rect: list[int], side_uv: list[int], tex: int = 0) -> dict[str, dict]:
    return {
        "north": {"uv": uv_rect, "texture": tex},
        "south": {"uv": uv_rect, "texture": tex},
        "east": {"uv": side_uv, "texture": tex},
        "west": {"uv": side_uv, "texture": tex},
        "up": {"uv": side_uv, "texture": tex},
        "down": {"uv": side_uv, "texture": tex},
    }


def make_cube(
    name: str,
    fr: list[float],
    to: list[float],
    uv_rect: list[int],
    side_uv: list[int],
    *,
    rotation: list[float] | None = None,
    origin: list[float] | None = None,
    light_emission: int = 0,
    color: int = 0,
) -> dict:
    c = {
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
        "faces": cube_faces(uv_rect, side_uv, tex=0),
        "uuid": det_uuid(f"cube.{name}"),
    }
    # light_emission is applied deterministically to exported Java JSON in package_pack.py
    # so headless WebGPU previews show accurate saturated cyan/violet/magenta colours.
    return c


def build_oriented_box(
    name: str,
    dx0: float,
    dy0: float,
    dz0: float,
    dx1: float,
    dy1: float,
    dz1: float,
    angle_deg: float,
    uv_rect: list[int],
    side_uv: list[int],
    *,
    light_emission: int = 0,
    color: int = 0,
) -> dict:
    a = angle_deg % 360.0
    n_rot = 0
    s_rot = 0
    if abs(a - 0.0) < 1e-4:
        fr = [8.0 + dx0, 8.0 + dy0, 8.0 + dz0]
        to = [8.0 + dx1, 8.0 + dy1, 8.0 + dz1]
        uv = list(uv_rect)
    elif abs(a - 180.0) < 1e-4:
        fr = [8.0 - dx1, 8.0 - dy1, 8.0 + dz0]
        to = [8.0 - dx0, 8.0 - dy0, 8.0 + dz1]
        uv = [uv_rect[0], uv_rect[3], uv_rect[2], uv_rect[1]]
    elif abs(a - 90.0) < 1e-4:
        fr = [8.0 - dy1, 8.0 + dx0, 8.0 + dz0]
        to = [8.0 - dy0, 8.0 + dx1, 8.0 + dz1]
        uv = list(uv_rect)
        n_rot = 90
        s_rot = 270
    else:  # 270
        fr = [8.0 + dy0, 8.0 - dx1, 8.0 + dz0]
        to = [8.0 + dy1, 8.0 - dx0, 8.0 + dz1]
        uv = list(uv_rect)
        n_rot = 270
        s_rot = 90

    c = make_cube(
        name, fr, to, uv, side_uv,
        origin=[8.0, 8.0, 8.0],
        light_emission=light_emission,
        color=color,
    )
    if n_rot:
        c["faces"]["north"]["rotation"] = n_rot
    if s_rot:
        c["faces"]["south"]["rotation"] = s_rot
    return c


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

    # --- 1. Central Gunmetal Diamond Hub (rotated 45° around Z at [8,8,8]) ---
    hub_children: list[str] = []
    hub_specs = [
        make_cube("hub_diamond_main", [5.6, 5.6, 7.38], [10.4, 10.4, 8.62], r["hub_main"], r["side_metal"],
                  rotation=[0, 0, 45], light_emission=0, color=7),
        make_cube("hub_diamond_bevel", [5.15, 5.15, 7.58], [10.85, 10.85, 8.42], r["hub_rim"], r["side_metal"],
                  rotation=[0, 0, 45], light_emission=0, color=7),
        make_cube("hub_inner_chamber", [6.45, 6.45, 7.30], [9.55, 9.55, 8.70], r["recess"], r["side_metal"],
                  rotation=[0, 0, 45], light_emission=0, color=7),
        make_cube("core_emblem_front", [7.05, 7.05, 7.22], [8.95, 8.95, 8.78], r["emblem"], r["side_mag"],
                  rotation=[0, 0, 45], light_emission=15, color=2),
        make_cube("core_jewel_pin", [7.55, 7.55, 7.12], [8.45, 8.45, 8.88], r["needle"], r["side_mag"],
                  rotation=[0, 0, 45], light_emission=15, color=3),
    ]
    for c in hub_specs:
        elements.append(c)
        hub_children.append(c["uuid"])

    # --- 2. Four Symmetric Faceted Prism Blades (pivots seated directly at collar roots!) ---
    blade_groups = []
    blade_dirs = [
        ("blade_up",    0.0,   [8.0, 11.1, 8.0]),
        ("blade_left",  90.0,  [4.9,  8.0, 8.0]),
        ("blade_down",  180.0, [8.0,  4.9, 8.0]),
        ("blade_right", 270.0, [11.1, 8.0, 8.0]),
    ]

    for bname, ang, pivot in blade_dirs:
        b_children: list[str] = []
        segs = [
            # Dark metallic mounting collar clasping the blade root (widened slightly to seal hub V-gaps)
            ("collar",      -1.35, 2.35, -0.52,  1.35, 3.55, 0.52, "collar",      "side_metal",  0,  7),
            # Sleek 5-step diamond-tapered faceted prism blade (matching reference silhouette)
            ("root_prism",  -1.85, 3.45, -0.44,  1.85, 5.15, 0.44, "blade_root",  "side_cyan",   15, 3),
            ("mid_prism",   -1.50, 5.05, -0.35,  1.50, 6.75, 0.35, "blade_mid",   "side_violet", 15, 1),
            ("taper_prism", -1.05, 6.65, -0.26,  1.05, 8.10, 0.26, "blade_tip",   "side_mag",    15, 2),
            ("tip_prism",   -0.62, 8.00, -0.19,  0.62, 9.25, 0.19, "blade_tip",   "side_mag",    15, 2),
            ("tip_needle",  -0.28, 9.15, -0.12,  0.28, 10.10, 0.12, "needle",     "side_mag",    15, 2),
            # Raised crystalline central ridge (gives crisp 3D diamond cross-section from side view)
            ("ridge",       -0.46, 3.50, -0.60,  0.46, 7.65, 0.60, "blade_spine", "side_cyan",   15, 3),
        ]
        for suf, dx0, dy0, dz0, dx1, dy1, dz1, uv_k, side_k, light, col in segs:
            c = build_oriented_box(
                f"{bname}_{suf}",
                dx0, dy0, dz0, dx1, dy1, dz1,
                ang, r[uv_k], r[side_k], light_emission=light, color=col,
            )
            elements.append(c)
            b_children.append(c["uuid"])
        blade_groups.append(add_group(bname, pivot, b_children))

    hub_grp = add_group("core_hub", [8.0, 8.0, 8.0], hub_children)
    root_node = add_group("grip", [8.0, 8.0, 8.0], [hub_grp] + blade_groups)

    buf = io.BytesIO()
    albedo.save(buf, format="PNG")
    data_url = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

    display = {
        "thirdperson_righthand": {"rotation": [12, 85, -18], "translation": [0.0, 0.5, 0.75], "scale": [0.68, 0.68, 0.68]},
        "thirdperson_lefthand":  {"rotation": [12, -85, 18], "translation": [0.0, 0.5, 0.75], "scale": [0.68, 0.68, 0.68]},
        "firstperson_righthand": {"rotation": [15, -62, 22], "translation": [1.8, 2.2, 0.4],  "scale": [0.58, 0.58, 0.58]},
        "firstperson_lefthand":  {"rotation": [15, 62, -22], "translation": [1.8, 2.2, 0.4],  "scale": [0.58, 0.58, 0.58]},
        "ground":                {"rotation": [90, 0, 0],    "translation": [0.0, 2.0, 0.0],  "scale": [0.52, 0.52, 0.52]},
        "gui":                   {"rotation": [0, 0, 45],    "translation": [0.0, 0.0, 0.0],  "scale": [0.76, 0.76, 0.76]},
        "head":                  {"rotation": [0, 0, 45],    "translation": [0.0, 12.0, 0.0], "scale": [0.85, 0.85, 0.85]},
        "fixed":                 {"rotation": [0, 0, 45],    "translation": [0.0, 0.0, 0.0],  "scale": [0.88, 0.88, 0.88]},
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
