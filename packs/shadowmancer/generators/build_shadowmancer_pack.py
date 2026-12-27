#!/usr/bin/env python3
"""build_shadowmancer_pack.py — Original Clean-Room Shadowmancer RPG Class Pack Generator.

Generates 100% original assets inspired by dark-monarch summoner archetypes for:
  - MythicMobs Free + MythicExpansion + BetterModel (Free/MIT)
  - Dual-mode Weapon Pack: Vanilla 1.21.4–26.x resource pack (`item_model`) & ItemsAdder 4.x

Produces:
  - 2 weapon .bbmodel + Java item JSON + 1.21.4+ items/*.json + 64x64 RGBA & emissive (_e.png)
  - 10 animated BetterModel VFX & summon .bbmodel rigs (64x64 / 128x128 RGBA + _e.png)
  - 7 original 32x32 pixel-art skill icons + preview sheet
  - 13 custom 44.1 kHz MONO Vorbis .ogg SFX (encoded via ffmpeg) + sounds.json
  - pack.mcmeta (supported_formats 46..64) + ItemsAdder 4.x config

Zero external copyrighted assets, zero Blender dependency.
"""
import base64
import io
import json
import math
import shutil
import subprocess
import tempfile
import uuid as _uuid
import wave
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

PACK_DIR = Path(__file__).resolve().parents[1]
MODELS_DIR = PACK_DIR / "models"
BM_DIR = PACK_DIR / "BetterModel" / "models"
RENDERS_DIR = PACK_DIR / "renders"
RP_DIR = PACK_DIR / "resourcepack"
RP_NS = RP_DIR / "assets" / "shadowmancer"
IA_ROOT = PACK_DIR / "ItemsAdder" / "contents" / "shadowmancer"
IA_RP_NS = IA_ROOT / "resourcepack" / "assets" / "shadowmancer"

# ---------------------------------------------------------------------------
# Curated Dark Monarch Shadowmancer Palette (strictly <= 22% pure white core)
# ---------------------------------------------------------------------------
VOID_INK = (11, 7, 20)         # #0B0714 deepest obsidian shadow
ABYSS = (24, 14, 44)           # #180E2C dark indigo base
MIDNIGHT = (38, 22, 68)        # #261644 armor/body midtone
STEEL_VIO = (62, 42, 98)       # #3E2A62 metallic bevel highlight
ROYAL_VIO = (98, 36, 172)      # #6224AC saturated shadow aura
ARCANE_ORC = (166, 92, 240)    # #A65CF0 vibrant energy edge
SPECTRAL = (232, 216, 255)     # #E8D8FF bright inner core
CORE_WHITE = (255, 250, 255)   # sparse peak core glint

# Shiny Orb awakened accents
GOLD_DARK = (146, 108, 38)
GOLD_MID = (214, 172, 74)
GOLD_BRIGHT = (255, 232, 163)
CYAN_CORE = (184, 245, 255)
CYAN_MID = (82, 198, 235)

SR = 44100


def uid() -> str:
    return str(_uuid.uuid4())


def lerp_rgb(c0, c1, t: float):
    t = max(0.0, min(1.0, float(t)))
    return tuple(int(round(c0[i] + (c1[i] - c0[i]) * t)) for i in range(3))


# ---------------------------------------------------------------------------
# Pixel-Art / Translucent Sprite Atlas Builder
# ---------------------------------------------------------------------------
class Atlas:
    def __init__(self, width=128, height=128):
        self.w = width
        self.h = height
        self.img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        self._x = 1
        self._y = 1
        self._row_h = 0

    def put(self, arr_rgba: np.ndarray, emit_min_lum=115, emit_scale=1.0):
        sh, sw = arr_rgba.shape[:2]
        if self._x + sw + 1 > self.w:
            self._x = 1
            self._y += self._row_h + 1
            self._row_h = 0
        if self._y + sh + 1 > self.h:
            raise RuntimeError(f"Atlas overflow placing {sw}x{sh} at ({self._x},{self._y}) in {self.w}x{self.h}")
        x0, y0 = self._x, self._y
        self._x += sw + 1
        self._row_h = max(self._row_h, sh)
        self.img.paste(Image.fromarray(arr_rgba.astype(np.uint8), "RGBA"), (x0, y0))

        lum = 0.299 * arr_rgba[:, :, 0] + 0.587 * arr_rgba[:, :, 1] + 0.114 * arr_rgba[:, :, 2]
        em = np.zeros_like(arr_rgba, dtype=np.uint8)
        mask = (arr_rgba[:, :, 3] > 20) & (lum >= emit_min_lum)
        if np.any(mask):
            strength = np.clip((lum[mask] - emit_min_lum) / max(1.0, 255.0 - emit_min_lum) * emit_scale, 0.0, 1.0)
            em[mask, 0] = arr_rgba[mask, 0]
            em[mask, 1] = arr_rgba[mask, 1]
            em[mask, 2] = arr_rgba[mask, 2]
            em[mask, 3] = np.clip(strength * 255.0, 0, 255).astype(np.uint8)
        self.emit.paste(Image.fromarray(em, "RGBA"), (x0, y0))
        return [x0, y0, x0 + sw, y0 + sh]

    def solid_panel(self, w, h, dark, mid, light, edge=None, emissive_vein=None, min_lum=125):
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        for y in range(h):
            ty = y / max(1, h - 1)
            for x in range(w):
                tx = x / max(1, w - 1)
                # Stylized stepped top-left lighting + slight diagonal grain
                grad = 0.55 * (1.0 - ty) + 0.35 * (1.0 - abs(tx - 0.5) * 1.4)
                noise = (((x * 13 + y * 29) ^ (x * 7)) & 7) / 48.0 - 0.07
                v = grad + noise
                if v < 0.34:
                    c = dark
                elif v < 0.68:
                    c = mid
                else:
                    c = light
                if edge and (x == 0 or y == 0 or x == w - 1 or y == h - 1):
                    c = lerp_rgb(c, edge, 0.55)
                if emissive_vein and abs(tx - 0.5) < (0.14 if w >= 8 else 0.25) and 0.12 < ty < 0.88:
                    c = lerp_rgb(c, emissive_vein, 0.85 if abs(tx - 0.5) < 0.07 else 0.45)
                arr[y, x] = (*c, 255)
        return self.put(arr, emit_min_lum=min_lum)

    def energy_sprite(self, w, h, kind="flame", core=SPECTRAL, edge=ROYAL_VIO, outer=VOID_INK, emit_min_lum=80):
        """Creates crisp translucent RGBA sprites for VFX planes (wings, slashes, waves, runes)."""
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        for y in range(2, h - 2):
            ny = ((y - 2) / max(1, h - 5)) * 2.0 - 1.0
            for x in range(2, w - 2):
                nx = ((x - 2) / max(1, w - 5)) * 2.0 - 1.0
                r = math.sqrt(nx * nx + ny * ny)
                ang = math.atan2(ny, nx)
                if kind == "ring":
                    band = abs(r - 0.72)
                    wave = 0.06 * math.sin(ang * 8.0)
                    d = band + wave
                    if d < 0.19:
                        t = 1.0 - d / 0.19
                        rune = 1.0 if (math.sin(ang * 12.0) > 0.35 and 0.42 < r < 0.58) else 0.0
                        a = min(1.0, t * 1.1 + rune * 0.6)
                        c = lerp_rgb(outer, edge, min(1.0, t * 1.3))
                        if t > 0.72 or rune > 0.5:
                            c = lerp_rgb(c, core, 0.82)
                        arr[y, x] = (*c, int(round(a * 255)))
                elif kind == "slash":
                    r_arc = math.sqrt((nx + 0.12) ** 2 + (ny + 0.10) ** 2)
                    in_arc = -0.85 <= ang <= 1.25
                    band = abs(r_arc - 0.74)
                    if in_arc and band < 0.22:
                        t = 1.0 - band / 0.22
                        fade = max(0.0, 1.0 - abs(ang - 0.2) / 1.2)
                        a = (t ** 0.75) * (0.45 + 0.55 * fade)
                        c = lerp_rgb(outer, edge, min(1.0, t * 1.25))
                        if t > 0.76 and fade > 0.45:
                            c = lerp_rgb(c, core, 0.9)
                        arr[y, x] = (*c, int(round(min(1.0, a) * 255)))
                elif kind == "wing":
                    scallop = 0.38 + 0.30 * abs(math.sin((nx + 1.0) * math.pi * 1.5))
                    top_edge = -0.85 + 0.22 * (nx + 1.0)
                    if ny >= top_edge and ny <= scallop and nx >= -0.95 and nx <= 0.98:
                        rib = min(abs(nx + 0.35), abs(nx - 0.25))
                        dist_bot = (scallop - ny)
                        t_core = max(0.0, 1.0 - (ny - top_edge) / 1.3)
                        c = lerp_rgb(outer, edge, 0.25 + 0.55 * t_core)
                        if rib < 0.08 or ny < top_edge + 0.14:
                            c = lerp_rgb(c, core, 0.55)
                        alpha = 245 if dist_bot > 0.08 else int(round(max(0.0, dist_bot / 0.08) * 220))
                        arr[y, x] = (*c, alpha)
                elif kind == "cloak":
                    jag = 0.72 + 0.24 * math.sin((nx + 1.0) * 5.5)
                    half_w = 0.58 + 0.35 * ((ny + 1.0) * 0.5)
                    if abs(nx) <= half_w and ny <= jag:
                        edge_t = 1.0 - abs(nx) / max(0.05, half_w)
                        tip_t = max(0.0, (ny + 1.0) * 0.5)
                        c = lerp_rgb(outer, edge, 0.2 + 0.45 * tip_t * (1.0 - edge_t))
                        if tip_t > 0.78 and abs(nx) > half_w * 0.65:
                            c = lerp_rgb(c, core, 0.45)
                        alpha = 250 if ny < jag - 0.1 else int(round(max(0.0, (jag - ny) / 0.1) * 210))
                        arr[y, x] = (*c, alpha)
                elif kind == "star":
                    star_d = (abs(nx) ** 0.58 + abs(ny) ** 0.58)
                    if star_d < 1.05:
                        t = max(0.0, 1.0 - star_d / 1.05)
                        c = lerp_rgb(edge, core, min(1.0, t ** 1.15))
                        if t > 0.80:
                            c = CORE_WHITE
                        arr[y, x] = (*c, int(round((t ** 0.8) * 255)))
                else:  # flame / wisp spike
                    width = max(0.08, (1.0 - (ny + 1.0) * 0.5) * 0.82)
                    wobble = 0.14 * math.sin(ny * 4.2)
                    d = abs(nx - wobble) / width
                    if d < 1.0 and -0.95 <= ny <= 0.95:
                        t = 1.0 - d
                        v = (ny + 1.0) * 0.5
                        c = lerp_rgb(outer, edge, min(1.0, t * 1.15 * (0.4 + 0.7 * v)))
                        if t > 0.72 and v > 0.35:
                            c = lerp_rgb(c, core, 0.85)
                        alpha = int(round(min(1.0, t * (0.4 + 0.8 * (1.0 - abs(ny)))) * 250))
                        arr[y, x] = (*c, alpha)
        uv = self.put(arr, emit_min_lum=emit_min_lum, emit_scale=0.95)
        # Integer 1px inset inside the 2px transparent border: pixel-aligned & zero bleed
        return [uv[0] + 1.0, uv[1] + 1.0, uv[2] - 1.0, uv[3] - 1.0]

    def to_data_uri(self) -> str:
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

    def save_pair(self, base_path: Path):
        base_path.parent.mkdir(parents=True, exist_ok=True)
        self.img.save(base_path.with_suffix(".png"))
        self.emit.save(base_path.parent / (base_path.stem + "_e.png"))


# ---------------------------------------------------------------------------
# Blockbench Model & Animation Builder
# ---------------------------------------------------------------------------
BLANK_UV = [0.0, 0.0, 1.0, 1.0]


def make_faces(uv_rect, tex_idx=0):
    u0, v0, u1, v1 = [float(x) for x in uv_rect]
    return {
        face: {"uv": [u0, v0, u1, v1], "texture": tex_idx}
        for face in ("north", "east", "south", "west", "up", "down")
    }


def make_cube(name, f_xyz, t_xyz, uv_rect, origin=None, rotation=(0, 0, 0), inflate=0.0):
    f = [round(float(v), 3) for v in f_xyz]
    t = [round(float(v), 3) for v in t_xyz]
    o = [round(float(v), 3) for v in (origin if origin is not None else [(f[i] + t[i]) * 0.5 for i in range(3)])]
    r = [round(float(v), 3) for v in rotation]
    faces = make_faces(uv_rect, 0)
    # Hide thin side-edge faces on flat sprite cards so no rectangular border outlines render
    dims = [abs(t[i] - f[i]) for i in range(3)]
    min_dim = min(dims)
    if min_dim <= 0.9 and max(dims) >= 3.5:
        thin_axis = dims.index(min_dim)
        keep = {0: ("east", "west"), 1: ("up", "down"), 2: ("north", "south")}[thin_axis]
        for fname in list(faces.keys()):
            if fname not in keep:
                faces[fname] = {"uv": list(BLANK_UV), "texture": 0}
    return {
        "name": name,
        "type": "cube",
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
        "faces": faces,
        "uuid": uid(),
    }


def make_locator(name, position):
    return {
        "name": name,
        "type": "locator",
        "position": [round(float(v), 3) for v in position],
        "rotation": [0, 0, 0],
        "uuid": uid(),
    }


class HashableGroup(dict):
    def __hash__(self):
        return hash(self["uuid"])

    def __eq__(self, other):
        return isinstance(other, dict) and self.get("uuid") == other.get("uuid")


def make_group(name, origin, rotation=(0, 0, 0), children=None):
    return HashableGroup({
        "name": name,
        "origin": [round(float(v), 3) for v in origin],
        "rotation": [round(float(v), 3) for v in rotation],
        "color": 5,
        "uuid": uid(),
        "export": True,
        "mirror_uv": False,
        "isOpen": True,
        "locked": False,
        "visibility": True,
        "autouv": 0,
        "_children": list(children or []),
    })


def build_bbmodel(
    name: str,
    model_format: str,
    atlas: Atlas,
    root_groups: list,
    animations: list = None,
    display: dict = None,
):
    elements = []
    groups = []

    def flatten(node):
        if isinstance(node, dict) and node.get("type") in ("cube", "locator"):
            elements.append(node)
            return node["uuid"]
        g_copy = {k: v for k, v in node.items() if k != "_children"}
        groups.append(g_copy)
        child_nodes = [flatten(c) for c in node.get("_children", [])]
        return {"uuid": g_copy["uuid"], "isOpen": True, "children": child_nodes}

    outliner = [flatten(g) for g in root_groups]
    tex_uuid = uid()
    tex_obj = {
        "path": "",
        "name": f"{name}.png",
        "folder": "item" if model_format == "java_block" else "",
        "namespace": "shadowmancer",
        "id": "0",
        "width": atlas.w,
        "height": atlas.h,
        "uv_width": atlas.w,
        "uv_height": atlas.h,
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
        "uuid": tex_uuid,
        "relative_path": f"{name}.png",
        "source": atlas.to_data_uri(),
    }
    doc = {
        "meta": {"format_version": "5.0", "model_format": model_format, "box_uv": False},
        "name": name,
        "model_identifier": name,
        "visible_box": [1, 1, 0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": atlas.w, "height": atlas.h},
        "elements": elements,
        "groups": groups,
        "outliner": outliner,
        "textures": [tex_obj],
        "animations": animations or [],
    }
    if display:
        doc["display"] = display
    return doc


def kf(time_sec: float, xyz, interp="linear"):
    return {
        "channel": "",
        "data_points": [{"x": str(round(xyz[0], 3)), "y": str(round(xyz[1], 3)), "z": str(round(xyz[2], 3))}],
        "uuid": uid(),
        "time": round(float(time_sec), 4),
        "color": -1,
        "interpolation": interp,
    }


def make_anim(name: str, length_sec: float, loop_mode: str, bone_tracks: dict):
    """bone_tracks: {group_obj: {'rotation': [(t, xyz, interp), ...], 'position': ..., 'scale': ...}}"""
    animators = {}
    snapped_len = round(round(float(length_sec) * 20.0) / 20.0, 4)
    for g, channels in bone_tracks.items():
        dedup = {}
        order = []
        for chan, pts in channels.items():
            for pt in pts:
                t_raw, xyz = pt[0], pt[1]
                interp = pt[2] if len(pt) > 2 else "linear"
                t_snap = round(round(float(t_raw) * 20.0) / 20.0, 4)
                key = (chan, t_snap)
                k = kf(t_snap, xyz, interp)
                k["channel"] = chan
                if key not in dedup:
                    order.append(key)
                dedup[key] = k
        animators[g["uuid"]] = {
            "name": g["name"],
            "type": "bone",
            "keyframes": [dedup[key] for key in sorted(order, key=lambda item: (item[0], item[1]))],
        }
    return {
        "uuid": uid(),
        "name": name,
        "loop": loop_mode,
        "override": False,
        "length": snapped_len,
        "snapping": 20,
        "selected": False,
        "saved": False,
        "path": "",
        "anim_time_update": "",
        "blend_weight": "",
        "start_delay": "",
        "loop_delay": "",
        "animators": animators,
    }


def export_java_item_json(bbmodel: dict, namespace: str, model_name: str, texture_rel: str):
    """Exports a clean Java block/item JSON compatible with MC 1.21.4–26.x."""
    rw = bbmodel["resolution"]["width"]
    rh = bbmodel["resolution"]["height"]
    elements_out = []
    for el in bbmodel["elements"]:
        if el.get("type") != "cube":
            continue
        rot = el.get("rotation", [0, 0, 0])
        el_out = {
            "name": el["name"],
            "from": el["from"],
            "to": el["to"],
            "faces": {},
        }
        # Single-axis allowed rotation for Java items
        axes = [(i, v) for i, v in enumerate(rot) if abs(v) > 1e-4]
        if len(axes) == 1 and axes[0][1] in (-45.0, -22.5, 0.0, 22.5, 45.0):
            ax_name = ("x", "y", "z")[axes[0][0]]
            el_out["rotation"] = {"origin": el["origin"], "axis": ax_name, "angle": axes[0][1]}
        for fname, fdata in el["faces"].items():
            u0, v0, u1, v1 = fdata["uv"]
            el_out["faces"][fname] = {
                "uv": [round(u0 * 16.0 / rw, 4), round(v0 * 16.0 / rh, 4), round(u1 * 16.0 / rw, 4), round(v1 * 16.0 / rh, 4)],
                "texture": "#0",
            }
        elements_out.append(el_out)

    return {
        "credit": "MythicExpansion Shadowmancer Example Pack (Clean-Room Original)",
        "texture_size": [rw, rh],
        "textures": {
            "0": f"{namespace}:{texture_rel}",
            "particle": f"{namespace}:{texture_rel}",
        },
        "elements": elements_out,
        "display": bbmodel.get("display", {}),
    }


def save_bbmodel(doc: dict, atlas: Atlas, copy_to_bm: bool):
    name = doc["name"]
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    path = MODELS_DIR / f"{name}.bbmodel"
    path.write_text(json.dumps(doc, indent=2), encoding="utf-8")
    atlas.save_pair(MODELS_DIR / name)
    if copy_to_bm:
        BM_DIR.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, BM_DIR / f"{name}.bbmodel")
    return path


# ---------------------------------------------------------------------------
# 1. Two Original Weapon Models (Orb & Shiny Orb of Shadowmancer)
# ---------------------------------------------------------------------------
def build_orb_weapon(shiny: bool):
    name = "shiny_orb_of_shadowmancer" if shiny else "orb_of_shadowmancer"
    atlas = Atlas(64, 64)
    uv_dark = atlas.solid_panel(16, 16, VOID_INK, ABYSS, MIDNIGHT, edge=STEEL_VIO, min_lum=150)
    uv_trim = atlas.solid_panel(
        16, 16,
        GOLD_DARK if shiny else ABYSS,
        GOLD_MID if shiny else STEEL_VIO,
        GOLD_BRIGHT if shiny else ARCANE_ORC,
        edge=GOLD_BRIGHT if shiny else ROYAL_VIO,
        min_lum=145 if shiny else 140,
    )
    uv_core = atlas.solid_panel(
        16, 16,
        ROYAL_VIO if not shiny else CYAN_MID,
        ARCANE_ORC if not shiny else CYAN_CORE,
        CORE_WHITE if shiny else SPECTRAL,
        edge=SPECTRAL if not shiny else GOLD_BRIGHT,
        emissive_vein=CORE_WHITE,
        min_lum=95,
    )
    uv_ring = atlas.solid_panel(
        16, 16,
        GOLD_DARK if shiny else VOID_INK,
        GOLD_MID if shiny else ROYAL_VIO,
        GOLD_BRIGHT if shiny else ARCANE_ORC,
        min_lum=120,
    )

    cubes = [
        # Central arcane core crystal inside a protective obsidian shell
        make_cube("core_inner", [6.1, 6.4, 6.1], [9.9, 10.6, 9.9], uv_core, origin=[8, 8.5, 8], rotation=(0, 45, 0)),
        make_cube("core_crown", [6.8, 5.7, 6.8], [9.2, 11.2, 9.2], uv_core, origin=[8, 8.5, 8]),
        # Explicit hand grip (>= 4u Y-span) & connected obsidian cradle overlapping prongs and lower core
        make_cube("grip_handle", [7.1, 0.3, 7.1], [8.9, 4.5, 8.9], uv_trim, origin=[8, 2.4, 8]),
        make_cube("pommel_cap", [6.7, -0.1, 6.7], [9.3, 0.7, 9.3], uv_dark, origin=[8, 0.3, 8]),
        make_cube("base_cap", [5.6, 3.8, 5.6], [10.4, 6.1, 10.4], uv_dark, origin=[8, 4.95, 8]),
        # Four curved claw prongs cradling the orb (anchored cleanly into base_cap)
        make_cube("prong_n_lo", [7.2, 4.5, 4.4], [8.8, 8.2, 5.7], uv_dark, origin=[8, 5.0, 5.1], rotation=(-22.5, 0, 0)),
        make_cube("prong_n_hi", [7.35, 7.8, 3.6], [8.65, 11.3, 4.9], uv_trim, origin=[8, 8.0, 4.3], rotation=(22.5, 0, 0)),
        make_cube("prong_s_lo", [7.2, 4.5, 10.3], [8.8, 8.2, 11.6], uv_dark, origin=[8, 5.0, 10.9], rotation=(22.5, 0, 0)),
        make_cube("prong_s_hi", [7.35, 7.8, 11.1], [8.65, 11.3, 12.4], uv_trim, origin=[8, 8.0, 11.7], rotation=(-22.5, 0, 0)),
        make_cube("prong_e_lo", [10.3, 4.5, 7.2], [11.6, 8.2, 8.8], uv_dark, origin=[10.9, 5.0, 8], rotation=(0, 0, -22.5)),
        make_cube("prong_e_hi", [11.1, 7.8, 7.35], [12.4, 11.3, 8.65], uv_trim, origin=[11.7, 8.0, 8], rotation=(0, 0, 22.5)),
        make_cube("prong_w_lo", [4.4, 4.5, 7.2], [5.7, 8.2, 8.8], uv_dark, origin=[5.1, 5.0, 8], rotation=(0, 0, 22.5)),
        make_cube("prong_w_hi", [3.6, 7.8, 7.35], [4.9, 11.3, 8.65], uv_trim, origin=[4.3, 8.0, 8], rotation=(0, 0, -22.5)),
        # Closed equatorial halo ring (corners overlap cleanly)
        make_cube("ring_n", [3.0, 8.0, 3.0], [13.0, 9.0, 4.0], uv_ring, origin=[8, 8.5, 8]),
        make_cube("ring_s", [3.0, 8.0, 12.0], [13.0, 9.0, 13.0], uv_ring, origin=[8, 8.5, 8]),
        make_cube("ring_e", [12.0, 8.0, 3.8], [13.0, 9.0, 12.2], uv_ring, origin=[8, 8.5, 8]),
        make_cube("ring_w", [3.0, 8.0, 3.8], [4.0, 9.0, 12.2], uv_ring, origin=[8, 8.5, 8]),
        # Top floating shadow shard
        make_cube("float_crown_spike", [7.35, 12.2, 7.35], [8.65, 14.7, 8.65], uv_trim, origin=[8, 13.5, 8], rotation=(0, 45, 0)),
    ]
    if shiny:
        # Awakened tilted outer crown ring + sleek cardinal floating arcane fins
        cubes.extend([
            make_cube("halo_hi_n", [5.0, 11.7, 4.5], [11.0, 12.35, 5.2], uv_core, origin=[8, 8.5, 8], rotation=(22.5, 0, 0)),
            make_cube("halo_hi_s", [5.0, 11.7, 10.8], [11.0, 12.35, 11.5], uv_core, origin=[8, 8.5, 8], rotation=(-22.5, 0, 0)),
            make_cube("float_gem_top", [7.5, 14.8, 7.5], [8.5, 15.9, 8.5], uv_core, origin=[8, 15.35, 8]),
            make_cube("float_wing_l", [1.5, 9.5, 7.55], [2.7, 13.0, 8.45], uv_trim, origin=[2.1, 10.5, 8], rotation=(0, 0, 22.5)),
            make_cube("float_wing_r", [13.3, 9.5, 7.55], [14.5, 13.0, 8.45], uv_trim, origin=[13.9, 10.5, 8], rotation=(0, 0, -22.5)),
        ])

    root = make_group("orb_root", [8, 8, 8], children=cubes)
    display = {
        "thirdperson_righthand": {"rotation": [12, 0, 0], "translation": [0, 2.2, 1.0], "scale": [0.72, 0.72, 0.72]},
        "thirdperson_lefthand": {"rotation": [12, 0, 0], "translation": [0, 2.2, 1.0], "scale": [0.72, 0.72, 0.72]},
        "firstperson_righthand": {"rotation": [0, 25, 0], "translation": [1.8, 2.5, 0.2], "scale": [0.68, 0.68, 0.68]},
        "firstperson_lefthand": {"rotation": [0, -25, 0], "translation": [1.8, 2.5, 0.2], "scale": [0.68, 0.68, 0.68]},
        "gui": {"rotation": [26, 40, 0], "translation": [0, 0.2, 0], "scale": [0.95, 0.95, 0.95]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3.0, 0], "scale": [0.58, 0.58, 0.58]},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
    }
    doc = build_bbmodel(name, "java_block", atlas, [root], animations=[], display=display)
    save_bbmodel(doc, atlas, copy_to_bm=False)

    # Export Vanilla 1.21.4–26.x resourcepack files
    java_model = export_java_item_json(doc, "shadowmancer", name, f"item/{name}")
    (RP_NS / "models" / "item" / f"{name}.json").write_text(json.dumps(java_model, indent=2), encoding="utf-8")
    (RP_NS / "items" / f"{name}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"shadowmancer:item/{name}"}}, indent=2), encoding="utf-8")
    atlas.save_pair(RP_NS / "textures" / "item" / name)

    # Mirror into ItemsAdder resourcepack
    for sub in ("models/item", "textures/item"):
        (IA_RP_NS / sub).mkdir(parents=True, exist_ok=True)
    shutil.copy2(RP_NS / "models" / "item" / f"{name}.json", IA_RP_NS / "models" / "item" / f"{name}.json")
    shutil.copy2(RP_NS / "textures" / "item" / f"{name}.png", IA_RP_NS / "textures" / "item" / f"{name}.png")
    shutil.copy2(RP_NS / "textures" / "item" / f"{name}_e.png", IA_RP_NS / "textures" / "item" / f"{name}_e.png")


# ---------------------------------------------------------------------------
# 2. Ten Animated BetterModel VFX & Summon Rigs
# ---------------------------------------------------------------------------
def build_shadow_spirit_fx():
    atlas = Atlas(64, 64)
    uv_robe = atlas.solid_panel(16, 16, VOID_INK, ABYSS, ROYAL_VIO, edge=ARCANE_ORC, min_lum=130)
    uv_face = atlas.solid_panel(12, 12, VOID_INK, VOID_INK, SPECTRAL, emissive_vein=SPECTRAL, min_lum=90)
    uv_wisp = atlas.energy_sprite(20, 20, "flame", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)
    uv_tail = atlas.energy_sprite(16, 20, "cloak", core=ROYAL_VIO, edge=ABYSS, outer=VOID_INK)

    head = make_group("head", [0, 12, 0], children=[
        make_cube("hood_main", [-3.5, 10.5, -3.5], [3.5, 17.5, 3.5], uv_robe),
        make_cube("hood_peak", [-2.2, 16.5, -1.0], [2.2, 20.0, 4.5], uv_robe, origin=[0, 17, 1], rotation=(-22.5, 0, 0)),
        make_cube("visor", [-2.5, 12.0, -3.7], [2.5, 14.5, -3.2], uv_face),
    ])
    cloak = make_group("cloak", [0, 10.5, 0], children=[
        make_cube("torso", [-3.0, 4.5, -2.5], [3.0, 11.0, 2.5], uv_robe),
        make_cube("tail_a", [-3.5, -0.5, -0.2], [3.5, 5.5, 0.2], uv_tail, origin=[0, 5.5, 0], rotation=(10, 0, 0)),
        make_cube("tail_b", [-2.8, -0.2, 2.2], [2.8, 5.8, 2.6], uv_tail, origin=[0, 5.5, 2.4], rotation=(20, 0, 0)),
    ])
    wisp_l = make_group("wisp_left", [-7.0, 11.0, 0.0], children=[
        make_cube("wisp_l_plane", [-9.0, 8.5, -0.2], [-5.0, 14.0, 0.2], uv_wisp),
        make_cube("wisp_l_cross", [-7.2, 8.5, -2.0], [-6.8, 14.0, 2.0], uv_wisp),
    ])
    wisp_r = make_group("wisp_right", [7.0, 11.0, 0.0], children=[
        make_cube("wisp_r_plane", [5.0, 8.5, -0.2], [9.0, 14.0, 0.2], uv_wisp),
        make_cube("wisp_r_cross", [6.8, 8.5, -2.0], [7.2, 14.0, 2.0], uv_wisp),
    ])
    orbit_ring = make_group("orbit_ring", [0, 11, 0], children=[wisp_l, wisp_r])
    root = make_group("root", [0, 10, 0], children=[head, cloak, orbit_ring, make_locator("aura_center", [0, 11, 0])])

    anims = [
        make_anim("orbit_loop", 1.6, "loop", {
            root: {"position": [(0.0, (0, 0, 0), "catmullrom"), (0.4, (0, 2.2, 0), "catmullrom"), (0.8, (0, 0, 0), "catmullrom"), (1.2, (0, -2.0, 0), "catmullrom"), (1.6, (0, 0, 0), "catmullrom")]},
            orbit_ring: {"rotation": [(0.0, (0, 0, 0)), (0.8, (0, 180, 0)), (1.6, (0, 360, 0))]},
            cloak: {"rotation": [(0.0, (6, 0, 0), "catmullrom"), (0.8, (16, 0, 0), "catmullrom"), (1.6, (6, 0, 0), "catmullrom")]},
            head: {"rotation": [(0.0, (-4, 0, 0), "catmullrom"), (0.8, (5, 0, 0), "catmullrom"), (1.6, (-4, 0, 0), "catmullrom")]},
        }),
        make_anim("curse_flare", 0.6, "once", {
            root: {"scale": [(0.0, (1, 1, 1)), (0.15, (1.55, 1.55, 1.55), "catmullrom"), (0.35, (1.2, 1.2, 1.2)), (0.6, (1, 1, 1))]},
            orbit_ring: {"rotation": [(0.0, (0, 0, 0)), (0.3, (25, 240, 0)), (0.6, (0, 360, 0))]},
            wisp_l: {"scale": [(0.0, (1, 1, 1)), (0.15, (1.8, 1.8, 1.8)), (0.6, (1, 1, 1))]},
            wisp_r: {"scale": [(0.0, (1, 1, 1)), (0.15, (1.8, 1.8, 1.8)), (0.6, (1, 1, 1))]},
        }),
    ]
    doc = build_bbmodel("shadow_spirit_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_burst_fx():
    atlas = Atlas(128, 128)
    uv_ring = atlas.energy_sprite(48, 48, "ring", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)
    uv_spike = atlas.energy_sprite(24, 48, "flame", core=SPECTRAL, edge=ROYAL_VIO, outer=VOID_INK)
    uv_star = atlas.energy_sprite(32, 32, "star", core=CORE_WHITE, edge=ARCANE_ORC, outer=ROYAL_VIO)

    core = make_group("core", [0, 8, 0], children=[
        make_cube("core_a", [-6, 2, -0.25], [6, 14, 0.25], uv_star),
        make_cube("core_b", [-0.25, 2, -6], [0.25, 14, 6], uv_star),
    ])
    ring = make_group("ring", [0, 1.2, 0], children=[
        make_cube("ring_plane", [-16, 0.8, -16], [16, 1.6, 16], uv_ring),
    ])
    spikes = []
    for i in range(6):
        ang = i * 60.0
        rad = math.radians(ang)
        cx, cz = math.cos(rad) * 8.5, math.sin(rad) * 8.5
        sp = make_group(f"spike_{i}", [cx, 0.5, cz], rotation=(0, -ang, 0), children=[
            make_cube(f"sp_p_{i}", [cx - 4.0, 0.0, cz - 0.25], [cx + 4.0, 20.0, cz + 0.25], uv_spike, origin=[cx, 1.0, cz], rotation=(0, 0, -18 if i % 2 == 0 else -8)),
        ])
        spikes.append(sp)
    root = make_group("root", [0, 0, 0], children=[ring, core, *spikes])

    tracks = {
        ring: {"scale": [(0.0, (0.15, 0.5, 0.15)), (0.15, (1.15, 1.0, 1.15), "catmullrom"), (0.55, (1.65, 0.3, 1.65))]},
        core: {"scale": [(0.0, (0.1, 0.1, 0.1)), (0.1, (1.7, 1.7, 1.7), "catmullrom"), (0.4, (0.05, 0.05, 0.05))], "rotation": [(0.0, (0, 0, 0)), (0.45, (0, 135, 0))]},
    }
    # Wave Cascade staggered spike eruption (1–2 tick offsets!)
    for i, sp in enumerate(spikes):
        t0 = 0.05 + (i % 3) * 0.05
        tracks[sp] = {
            "scale": [(0.0, (0.05, 0.05, 0.05)), (t0, (0.1, 0.1, 0.1)), (t0 + 0.12, (1.15, 1.45, 1.15), "catmullrom"), (0.55, (0.65, 0.05, 0.65))],
        }
    anims = [make_anim("burst", 0.6, "once", tracks)]
    doc = build_bbmodel("shadow_burst_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_teleport_fx():
    atlas = Atlas(128, 128)
    uv_rift = atlas.energy_sprite(32, 64, "flame", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)
    uv_ring = atlas.energy_sprite(48, 48, "ring", core=ARCANE_ORC, edge=ROYAL_VIO, outer=VOID_INK)

    pillar = make_group("pillar", [0, 16, 0], children=[
        make_cube("rift_a", [-10, 0, -0.3], [10, 34, 0.3], uv_rift),
        make_cube("rift_b", [-0.3, 0, -10], [0.3, 34, 10], uv_rift),
    ])
    ring_lo = make_group("ring_lo", [0, 2, 0], children=[make_cube("rlo", [-14, 1.5, -14], [14, 2.3, 14], uv_ring)])
    ring_hi = make_group("ring_hi", [0, 22, 0], children=[make_cube("rhi", [-12, 21.5, -12], [12, 22.3, 12], uv_ring)])
    root = make_group("root", [0, 0, 0], children=[pillar, ring_lo, ring_hi])

    anims = [make_anim("rift_open", 0.65, "once", {
        pillar: {
            "scale": [(0.0, (0.05, 0.2, 0.05)), (0.12, (1.25, 1.15, 1.25), "catmullrom"), (0.4, (0.95, 1.2, 0.95)), (0.65, (0.02, 1.4, 0.02))],
            "rotation": [(0.0, (0, 0, 0)), (0.65, (0, 270, 0))],
        },
        ring_lo: {"scale": [(0.0, (0.2, 1, 0.2)), (0.2, (1.3, 1, 1.3)), (0.65, (0.1, 1, 0.1))], "rotation": [(0.0, (0, 0, 0)), (0.65, (0, -360, 0))]},
        ring_hi: {"scale": [(0.0, (0.1, 1, 0.1)), (0.25, (1.1, 1, 1.1)), (0.65, (0.05, 1, 0.05))], "position": [(0.0, (0, 0, 0)), (0.65, (0, 10, 0))]},
    })]
    doc = build_bbmodel("shadow_teleport_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_print_fx():
    atlas = Atlas(128, 128)
    uv_ring = atlas.energy_sprite(64, 64, "ring", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)
    uv_sil = atlas.solid_panel(16, 24, VOID_INK, ABYSS, ROYAL_VIO, edge=ARCANE_ORC, min_lum=120)

    sigil = make_group("sigil", [0, 0.5, 0], children=[
        make_cube("sigil_plate", [-14, 0.3, -14], [14, 0.8, 14], uv_ring),
    ])
    imprint = make_group("imprint", [0, 14, 0], children=[
        make_cube("imp_head", [-3.5, 22, -3.5], [3.5, 29, 3.5], uv_sil),
        make_cube("imp_body", [-4.0, 11, -2.5], [4.0, 22, 2.5], uv_sil),
        make_cube("imp_leg_l", [-3.5, 1, -2.0], [-0.4, 11, 2.0], uv_sil),
        make_cube("imp_leg_r", [0.4, 1, -2.0], [3.5, 11, 2.0], uv_sil),
    ])
    root = make_group("root", [0, 0, 0], children=[sigil, imprint])

    anims = [
        make_anim("idle_loop", 1.2, "loop", {
            sigil: {"rotation": [(0.0, (0, 0, 0)), (0.6, (0, 180, 0)), (1.2, (0, 360, 0))]},
            imprint: {"position": [(0.0, (0, 0, 0), "catmullrom"), (0.6, (0, 1.8, 0), "catmullrom"), (1.2, (0, 0, 0), "catmullrom")]},
        }),
        make_anim("recall_flash", 0.35, "once", {
            sigil: {"scale": [(0.0, (1, 1, 1)), (0.15, (1.8, 1, 1.8)), (0.35, (0.05, 1, 0.05))]},
            imprint: {"scale": [(0.0, (1, 1, 1)), (0.15, (1.35, 1.25, 1.35)), (0.35, (0.05, 0.05, 0.05))]},
        }),
    ]
    doc = build_bbmodel("shadow_print_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_knight_fx():
    atlas = Atlas(128, 128)
    uv_armor = atlas.solid_panel(20, 20, VOID_INK, ABYSS, STEEL_VIO, edge=ARCANE_ORC, min_lum=140)
    uv_trim = atlas.solid_panel(16, 16, ROYAL_VIO, ARCANE_ORC, SPECTRAL, min_lum=105)
    uv_visor = atlas.solid_panel(10, 6, VOID_INK, ARCANE_ORC, CORE_WHITE, emissive_vein=CORE_WHITE, min_lum=95)
    uv_cloak = atlas.energy_sprite(24, 36, "cloak", core=ARCANE_ORC, edge=ROYAL_VIO, outer=VOID_INK)
    uv_slash = atlas.energy_sprite(44, 44, "slash", core=CORE_WHITE, edge=ARCANE_ORC, outer=VOID_INK)

    head = make_group("head", [0, 24, 0], children=[
        make_cube("helm", [-4, 24, -4], [4, 32, 4], uv_armor),
        make_cube("visor", [-3, 26.5, -4.3], [3, 28.5, -3.8], uv_visor),
        make_cube("horn_l", [-4.8, 30, -2.0], [-3.2, 36, -0.4], uv_trim, origin=[-4, 30.5, -1.2], rotation=(12, 0, -22.5)),
        make_cube("horn_r", [3.2, 30, -2.0], [4.8, 36, -0.4], uv_trim, origin=[4, 30.5, -1.2], rotation=(12, 0, 22.5)),
        make_cube("crest", [-0.7, 32, -2.5], [0.7, 36.5, 4.5], uv_trim),
    ])
    cloak = make_group("cloak", [0, 23, 2.5], children=[
        make_cube("cloak_upper", [-5.5, 11, 2.2], [5.5, 23.5, 3.0], uv_cloak),
        make_cube("cloak_lower", [-6.5, 1.5, 3.2], [6.5, 12.0, 3.9], uv_cloak, origin=[0, 12, 3.5], rotation=(10, 0, 0)),
    ])
    spear = make_group("spear", [-7, 16, -2], children=[
        make_cube("shaft", [-7.7, 15.3, -24], [-6.3, 16.7, 12], uv_armor),
        make_cube("guard", [-9.5, 14.3, -15.5], [-4.5, 17.7, -14.0], uv_trim),
        make_cube("blade", [-8.6, 15.2, -35], [-5.4, 16.8, -15.5], uv_trim),
        make_cube("tip", [-7.9, 15.35, -39.5], [-6.1, 16.65, -33.0], uv_visor),
        make_locator("spear_tip", [-7, 16, -39.5]),
    ])
    arm_r = make_group("arm_r", [-6.5, 22, 0], children=[
        make_cube("pauldron_r", [-9.5, 20, -3.5], [-4.0, 25, 3.5], uv_armor),
        make_cube("upper_arm_r", [-8.5, 12, -2.2], [-4.5, 21.5, 2.2], uv_armor),
        spear,
    ])
    arm_l = make_group("arm_l", [6.5, 22, 0], children=[
        make_cube("pauldron_l", [4.0, 20, -3.5], [9.5, 25, 3.5], uv_armor),
        make_cube("upper_arm_l", [4.5, 12, -2.2], [8.5, 21.5, 2.2], uv_armor),
    ])
    leg_l = make_group("leg_l", [2.2, 12.0, 0], children=[make_cube("greave_l", [0.4, 0, -2.3], [4.2, 12.6, 2.3], uv_armor)])
    leg_r = make_group("leg_r", [-2.2, 12.0, 0], children=[make_cube("greave_r", [-4.2, 0, -2.3], [-0.4, 12.6, 2.3], uv_armor)])
    torso = make_group("torso", [0, 12, 0], children=[
        make_cube("chest", [-4.8, 12, -2.8], [4.8, 24, 2.8], uv_armor),
        make_cube("core_chest", [-2.0, 16.5, -3.1], [2.0, 21.0, -2.6], uv_visor),
        head, arm_r, arm_l, cloak,
    ])
    slash_arc = make_group("slash_arc", [0, 15, -6], children=[
        make_cube("arc_plane", [-20, 14.5, -24], [20, 15.5, 12], uv_slash),
    ])
    root = make_group("root", [0, 0, 0], children=[torso, leg_l, leg_r, slash_arc])

    # 20 TPS Combat Clock: slash1 @ 0.30s (t6), slash2 @ 0.70s (t14), spin finisher @ 1.20s (t24), end 1.70s (t34)
    anims = [
        make_anim("idle_loop", 1.2, "loop", {
            torso: {"position": [(0.0, (0, 0, 0), "catmullrom"), (0.6, (0, 0.7, 0), "catmullrom"), (1.2, (0, 0, 0), "catmullrom")]},
            cloak: {"rotation": [(0.0, (6, 0, 0), "catmullrom"), (0.6, (16, 0, 0), "catmullrom"), (1.2, (6, 0, 0), "catmullrom")]},
            arm_r: {"rotation": [(0.0, (-8, 0, 0)), (0.6, (-4, 0, 0)), (1.2, (-8, 0, 0))]},
        }),
        make_anim("combo_slash", 1.7, "once", {
            root: {
                "rotation": [(0.0, (0, 0, 0)), (0.95, (0, 0, 0)), (1.2, (0, 180, 0)), (1.45, (0, 360, 0)), (1.7, (0, 360, 0))],
                "position": [(0.0, (0, 0, 0)), (0.25, (0, 0, -4)), (0.65, (0, 0, -8)), (1.05, (0, 2.5, -10)), (1.35, (0, 0, -10)), (1.7, (0, 0, -10))],
            },
            torso: {
                "rotation": [(0.0, (-6, 28, 0)), (0.2, (-10, 42, 0)), (0.3, (8, -36, 0)), (0.55, (-8, -40, 0)), (0.7, (8, 38, 0)), (0.95, (-10, -20, 0)), (1.2, (8, 15, 0)), (1.7, (0, 0, 0))],
            },
            arm_r: {
                "rotation": [(0.0, (16, 24, -18)), (0.2, (22, 32, -22)), (0.3, (-14, -36, 18)), (0.55, (20, -32, 22)), (0.7, (-12, 36, -18)), (1.05, (6, 0, -68)), (1.25, (8, 0, -72)), (1.7, (-6, 0, 0))],
            },
            cloak: {
                "rotation": [(0.0, (12, 0, 0)), (0.3, (34, 0, 0)), (0.7, (38, 0, 0)), (1.2, (52, 0, 0)), (1.7, (10, 0, 0))],
            },
            slash_arc: {
                "scale": [(0.0, (0.01, 0.01, 0.01)), (0.24, (0.01, 0.01, 0.01)), (0.3, (1.15, 1.0, 1.15)), (0.45, (0.01, 0.01, 0.01)), (0.64, (0.01, 0.01, 0.01)), (0.7, (1.25, 1.0, 1.25)), (0.88, (0.01, 0.01, 0.01)), (1.1, (0.01, 0.01, 0.01)), (1.2, (1.65, 1.2, 1.65)), (1.5, (0.01, 0.01, 0.01)), (1.7, (0.01, 0.01, 0.01))],
                "rotation": [(0.0, (0, 0, 0)), (0.3, (0, 0, 14)), (0.7, (0, 0, -16)), (1.2, (0, 90, 0)), (1.45, (0, 270, 0))],
            },
        }),
    ]
    doc = build_bbmodel("shadow_knight_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_archer_fx():
    atlas = Atlas(128, 128)
    uv_hood = atlas.solid_panel(16, 16, VOID_INK, ABYSS, MIDNIGHT, edge=ROYAL_VIO, min_lum=145)
    uv_trim = atlas.solid_panel(16, 16, ROYAL_VIO, ARCANE_ORC, SPECTRAL, min_lum=105)
    uv_visor = atlas.solid_panel(10, 6, VOID_INK, ARCANE_ORC, CORE_WHITE, emissive_vein=CORE_WHITE, min_lum=95)
    uv_cloak = atlas.energy_sprite(24, 32, "cloak", core=ARCANE_ORC, edge=ROYAL_VIO, outer=VOID_INK)

    head = make_group("head", [0, 23, 0], children=[
        make_cube("cowl", [-3.8, 23, -3.8], [3.8, 30.5, 3.8], uv_hood),
        make_cube("cowl_brim", [-4.1, 27.6, -4.8], [4.1, 30.6, -2.2], uv_hood, origin=[0, 29.0, -3.4], rotation=(-12, 0, 0)),
        make_cube("cowl_tail", [-2.4, 27, 2.5], [2.4, 30.5, 7.2], uv_hood, origin=[0, 29, 3], rotation=(22.5, 0, 0)),
        make_cube("eyes", [-2.5, 25.5, -4.0], [2.5, 26.8, -3.6], uv_visor),
    ])
    bow = make_group("bow", [5.8, 19.5, -7.5], children=[
        make_cube("bow_grip", [5.3, 17.5, -8.5], [6.3, 21.5, -7.0], uv_hood),
        make_cube("limb_u", [5.4, 21.2, -8.0], [6.2, 28.5, -6.4], uv_trim, origin=[5.8, 21.5, -7.5], rotation=(22.5, 0, 0)),
        make_cube("limb_d", [5.4, 10.5, -8.0], [6.2, 17.8, -6.4], uv_trim, origin=[5.8, 17.5, -7.5], rotation=(-22.5, 0, 0)),
        make_cube("bow_string", [5.65, 11.5, -4.6], [5.95, 27.5, -4.3], uv_visor),
        make_locator("bow_muzzle", [5.8, 19.5, -10.5]),
    ])
    arm_bow = make_group("arm_bow", [5.5, 21, 0], children=[
        make_cube("ab_mesh", [4.0, 17.5, -8.0], [7.2, 21.5, 1.0], uv_hood),
        bow,
    ])
    arm_draw = make_group("arm_draw", [-5.5, 21, 0], children=[
        make_cube("ad_mesh", [-7.2, 17.5, -5.0], [-4.0, 21.5, 1.5], uv_hood),
    ])
    quiver = make_group("quiver", [-2.0, 20, 3.2], children=[
        make_cube("quiv_box", [-3.5, 14, 2.5], [0.5, 23, 5.2], uv_hood, origin=[-1.5, 18.5, 3.8], rotation=(0, 0, 22.5)),
        make_cube("fletch", [-2.8, 23, 3.0], [-0.4, 25.5, 4.6], uv_trim),
    ])
    cloak = make_group("cloak", [0, 22, 2.4], children=[
        make_cube("cl_mesh", [-5.0, 5.5, 2.0], [5.0, 22.5, 2.8], uv_cloak),
    ])
    torso = make_group("torso", [0, 11, 0], children=[
        make_cube("chest", [-4.0, 11, -2.5], [4.0, 23, 2.5], uv_hood),
        make_cube("belt", [-4.3, 11, -2.8], [4.3, 13, 2.8], uv_trim),
        head, arm_bow, arm_draw, quiver, cloak,
    ])
    leg_l = make_group("leg_l", [2, 11, 0], children=[make_cube("ll", [0.4, 0, -2], [3.6, 11, 2], uv_hood)])
    leg_r = make_group("leg_r", [-2, 11, 0], children=[make_cube("lr", [-3.6, 0, -2], [-0.4, 11, 2], uv_hood)])
    root = make_group("root", [0, 0, 0], children=[torso, leg_l, leg_r])

    # Staggered 3-shot volley @ ticks 6 (0.3s), 12 (0.6s), 18 (0.9s)
    anims = [
        make_anim("idle_loop", 1.2, "loop", {
            torso: {"position": [(0.0, (0, 0, 0), "catmullrom"), (0.6, (0, 0.6, 0), "catmullrom"), (1.2, (0, 0, 0), "catmullrom")]},
            cloak: {"rotation": [(0.0, (5, 0, 0), "catmullrom"), (0.6, (14, 0, 0), "catmullrom"), (1.2, (5, 0, 0), "catmullrom")]},
        }),
        make_anim("volley_3", 1.6, "once", {
            arm_draw: {
                "position": [
                    (0.0, (0, 0, 0)), (0.25, (0, 0, 3.8)), (0.3, (0, 0, -1.2)),
                    (0.55, (0, 0, 4.2)), (0.6, (0, 0, -1.2)),
                    (0.85, (0, 0, 4.6)), (0.9, (0, 0, -1.5)), (1.6, (0, 0, 0)),
                ]
            },
            arm_bow: {
                "rotation": [
                    (0.0, (0, 0, 0)), (0.3, (-8, 0, 0)), (0.4, (0, 0, 0)),
                    (0.6, (-10, 0, 0)), (0.7, (0, 0, 0)),
                    (0.9, (-12, 0, 0)), (1.2, (0, 0, 0)), (1.6, (0, 0, 0)),
                ]
            },
            torso: {"rotation": [(0.0, (0, -18, 0)), (0.3, (-4, -18, 0)), (0.6, (-5, -18, 0)), (0.9, (-7, -18, 0)), (1.6, (0, 0, 0))]},
            cloak: {"rotation": [(0.0, (8, 0, 0)), (0.3, (22, 0, 0)), (0.6, (26, 0, 0)), (0.9, (32, 0, 0)), (1.6, (8, 0, 0))]},
        }),
    ]
    doc = build_bbmodel("shadow_archer_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_arrow_fx():
    atlas = Atlas(64, 64)
    uv_shaft = atlas.solid_panel(8, 24, VOID_INK, ROYAL_VIO, ARCANE_ORC, emissive_vein=SPECTRAL, min_lum=105)
    uv_fletch = atlas.energy_sprite(16, 20, "flame", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)
    bolt = make_group("bolt", [0, 4, 0], children=[
        make_cube("core", [-0.8, 3.2, -10], [0.8, 4.8, 8], uv_shaft),
        make_cube("head", [-1.5, 2.5, -14], [1.5, 5.5, -9.5], uv_shaft, origin=[0, 4, -12], rotation=(0, 0, 45)),
        make_cube("fin_h", [-3.5, 3.85, 2], [3.5, 4.15, 11], uv_fletch),
        make_cube("fin_v", [-0.15, 0.5, 2], [0.15, 7.5, 11], uv_fletch),
    ])
    root = make_group("root", [0, 4, 0], children=[bolt])
    anims = [make_anim("fly_loop", 0.3, "loop", {bolt: {"rotation": [(0.0, (0, 0, 0)), (0.15, (0, 0, 180)), (0.3, (0, 0, 360))]}})]
    doc = build_bbmodel("shadow_arrow_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_wave_fx():
    atlas = Atlas(128, 128)
    uv_ring = atlas.energy_sprite(56, 56, "ring", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)
    uv_crest = atlas.energy_sprite(20, 36, "flame", core=ARCANE_ORC, edge=ROYAL_VIO, outer=VOID_INK)

    ring = make_group("wave_ring", [0, 0.8, 0], children=[make_cube("ring_m", [-16, 0.5, -16], [16, 1.1, 16], uv_ring)])
    crests = []
    for i in range(8):
        ang = i * 45.0
        rad = math.radians(ang)
        cx, cz = math.cos(rad) * 12.0, math.sin(rad) * 12.0
        c_grp = make_group(f"crest_{i}", [cx, 0.5, cz], rotation=(0, -ang, 0), children=[
            make_cube(f"cr_{i}", [cx - 2.6, 0, cz - 0.25], [cx + 2.6, 10.5, cz + 0.25], uv_crest),
        ])
        crests.append(c_grp)
    root = make_group("root", [0, 0, 0], children=[ring, *crests])

    tracks = {
        ring: {"scale": [(0.0, (0.2, 1, 0.2)), (0.25, (1.25, 1, 1.25), "catmullrom"), (0.7, (1.9, 0.2, 1.9))]},
    }
    for i, c_grp in enumerate(crests):
        d = (i % 2) * 0.06
        tracks[c_grp] = {
            "scale": [(0.0, (0.1, 0.1, 0.1)), (d, (0.2, 0.1, 0.2)), (d + 0.2, (1.2, 1.3, 1.2), "catmullrom"), (0.7, (1.5, 0.02, 1.5))],
        }
    anims = [make_anim("wave_expand", 0.7, "once", tracks)]
    doc = build_bbmodel("shadow_wave_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_blade_fx():
    atlas = Atlas(128, 128)
    uv_blade = atlas.solid_panel(16, 40, VOID_INK, ABYSS, STEEL_VIO, edge=ARCANE_ORC, emissive_vein=SPECTRAL, min_lum=110)
    uv_hilt = atlas.solid_panel(16, 16, VOID_INK, ROYAL_VIO, ARCANE_ORC, min_lum=130)
    uv_ring = atlas.energy_sprite(48, 48, "ring", core=SPECTRAL, edge=ARCANE_ORC, outer=VOID_INK)

    sword = make_group("sword", [0, 20, 0], children=[
        make_cube("tip", [-1.6, 0, -0.7], [1.6, 6, 0.7], uv_blade, origin=[0, 3, 0], rotation=(0, 0, 45)),
        make_cube("blade", [-2.6, 4, -0.8], [2.6, 30, 0.8], uv_blade),
        make_cube("guard", [-6.5, 29.5, -1.4], [6.5, 32.5, 1.4], uv_hilt),
        make_cube("grip", [-1.1, 32.5, -1.0], [1.1, 41.5, 1.0], uv_hilt),
        make_cube("pommel", [-2.0, 41.5, -1.6], [2.0, 44.5, 1.6], uv_hilt, origin=[0, 43, 0], rotation=(0, 0, 45)),
    ])
    impact = make_group("impact_ring", [0, 0.8, 0], children=[make_cube("imp_r", [-13, 0.5, -13], [13, 1.1, 13], uv_ring)])
    root = make_group("root", [0, 0, 0], children=[sword, impact])

    # Telegraph hover -> rapid plunge @ 0.25s -> hold -> dissolve
    anims = [make_anim("strike_drop", 1.0, "once", {
        sword: {
            "position": [(0.0, (0, 36, 0)), (0.18, (0, 40, 0), "catmullrom"), (0.28, (0, -2, 0)), (0.34, (0, 0, 0)), (0.78, (0, 0, 0)), (1.0, (0, -14, 0))],
            "scale": [(0.0, (0.2, 0.2, 0.2)), (0.12, (1.1, 1.1, 1.1)), (0.78, (1.1, 1.1, 1.1)), (1.0, (0.05, 0.05, 0.05))],
        },
        impact: {
            "scale": [(0.0, (0.01, 1, 0.01)), (0.26, (0.01, 1, 0.01)), (0.36, (1.35, 1, 1.35), "catmullrom"), (0.85, (1.8, 0.2, 1.8)), (1.0, (0.01, 0.01, 0.01))],
        },
    })]
    doc = build_bbmodel("shadow_blade_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


def build_shadow_dragon_fx():
    atlas = Atlas(128, 128)
    uv_scale = atlas.solid_panel(20, 20, VOID_INK, ABYSS, STEEL_VIO, edge=ROYAL_VIO, min_lum=145)
    uv_glow = atlas.solid_panel(16, 16, ROYAL_VIO, ARCANE_ORC, SPECTRAL, emissive_vein=CORE_WHITE, min_lum=95)
    uv_wing = atlas.energy_sprite(40, 36, "wing", core=ARCANE_ORC, edge=ROYAL_VIO, outer=VOID_INK, emit_min_lum=95)

    jaw = make_group("jaw", [0, 24.5, -24], children=[
        make_cube("jaw_box", [-3.8, 22.8, -36], [3.8, 25.0, -23.5], uv_scale),
        make_cube("jaw_glow", [-2.4, 24.8, -34], [2.4, 25.3, -25.5], uv_glow),
    ])
    head = make_group("head", [0, 27, -23], children=[
        make_cube("skull", [-4.6, 25.0, -34], [4.6, 31.5, -22.5], uv_scale),
        make_cube("snout", [-3.6, 25.2, -39], [3.6, 29.0, -33.5], uv_scale),
        make_cube("eye_l", [4.4, 28.0, -31.5], [4.9, 29.8, -28.0], uv_glow),
        make_cube("eye_r", [-4.9, 28.0, -31.5], [-4.4, 29.8, -28.0], uv_glow),
        make_cube("horn_l", [2.6, 30.8, -24], [4.6, 35.5, -14], uv_glow, origin=[3.6, 31, -23], rotation=(22.5, 14, 0)),
        make_cube("horn_r", [-4.6, 30.8, -24], [-2.6, 35.5, -14], uv_glow, origin=[-3.6, 31, -23], rotation=(22.5, -14, 0)),
        make_locator("mouth", [0, 26.2, -39.5]),
        jaw,
    ])
    neck = make_group("neck", [0, 22, -13], children=[
        make_cube("neck_a", [-4.2, 19.5, -23.5], [4.2, 27.5, -11.5], uv_scale),
        make_cube("neck_spike", [-0.9, 27.2, -21], [0.9, 31.5, -14], uv_glow),
        head,
    ])

    wing_l_tip = make_group("wing_l_tip", [26, 28, -4], children=[
        make_cube("wl_arm_2", [25.5, 27, -7.5], [50, 29.5, -4.5], uv_scale),
        make_cube("wl_mem_2", [25.5, 27.5, -5.0], [51, 28.3, 18.0], uv_wing),
    ])
    wing_l = make_group("wing_l", [7.5, 26, -5], children=[
        make_cube("wl_arm_1", [7.0, 25, -8], [26.5, 29, -4], uv_scale),
        make_cube("wl_mem_1", [7.0, 26.2, -4.5], [26.5, 27.0, 16.0], uv_wing),
        wing_l_tip,
    ])
    wing_r_tip = make_group("wing_r_tip", [-26, 28, -4], children=[
        make_cube("wr_arm_2", [-50, 27, -7.5], [-25.5, 29.5, -4.5], uv_scale),
        make_cube("wr_mem_2", [-51, 27.5, -5.0], [-25.5, 28.3, 18.0], uv_wing),
    ])
    wing_r = make_group("wing_r", [-7.5, 26, -5], children=[
        make_cube("wr_arm_1", [-26.5, 25, -8], [-7.0, 29, -4], uv_scale),
        make_cube("wr_mem_1", [-26.5, 26.2, -4.5], [-7.0, 27.0, 16.0], uv_wing),
        wing_r_tip,
    ])

    tail_c = make_group("tail_c", [0, 19, 34], children=[
        make_cube("t3", [-2.2, 17.5, 34], [2.2, 21.5, 48], uv_scale),
        make_cube("t3_blade", [-4.5, 19.0, 44], [4.5, 20.0, 52], uv_glow, origin=[0, 19.5, 48], rotation=(0, 45, 0)),
    ])
    tail_b = make_group("tail_b", [0, 19.5, 22], children=[
        make_cube("t2", [-3.2, 17.2, 22], [3.2, 22.2, 34.5], uv_scale),
        make_cube("t2_sp", [-0.8, 22.0, 25], [0.8, 26.0, 31], uv_glow),
        tail_c,
    ])
    tail_a = make_group("tail_a", [0, 20, 10], children=[
        make_cube("t1", [-4.6, 17.0, 9.5], [4.6, 23.0, 22.5], uv_scale),
        make_cube("t1_sp", [-0.9, 22.8, 12], [0.9, 27.5, 19], uv_glow),
        tail_b,
    ])

    leg_fl = make_group("leg_fl", [7.3, 15, -8], children=[
        make_cube("leg_fl_mesh", [5.2, 5.5, -10.5], [9.4, 15.5, -5.5], uv_scale, origin=[7.3, 15, -8], rotation=(18, 0, 0)),
    ])
    leg_fr = make_group("leg_fr", [-7.3, 15, -8], children=[
        make_cube("leg_fr_mesh", [-9.4, 5.5, -10.5], [-5.2, 15.5, -5.5], uv_scale, origin=[-7.3, 15, -8], rotation=(18, 0, 0)),
    ])
    leg_bl = make_group("leg_bl", [7.5, 15, 6], children=[
        make_cube("leg_bl_mesh", [5.4, 6.0, 3.5], [9.6, 16.0, 8.8], uv_scale, origin=[7.5, 15, 6], rotation=(24, 0, 0)),
    ])
    leg_br = make_group("leg_br", [-7.5, 15, 6], children=[
        make_cube("leg_br_mesh", [-9.6, 6.0, 3.5], [-5.4, 16.0, 8.8], uv_scale, origin=[-7.5, 15, 6], rotation=(24, 0, 0)),
    ])

    body = make_group("body", [0, 20, 0], children=[
        make_cube("chest", [-7.5, 15.5, -12.5], [7.5, 27.5, 10.5], uv_scale),
        make_cube("spine_crest", [-1.2, 27.2, -9.5], [1.2, 32.0, 7.5], uv_glow),
        make_cube("heart_core", [-3.5, 15.0, -7.0], [3.5, 15.8, -1.0], uv_glow),
        make_locator("seat", [0, 28.0, -2.0]),
        neck, wing_l, wing_r, tail_a, leg_fl, leg_fr, leg_bl, leg_br,
    ])
    root = make_group("root", [0, 0, 0], children=[body])

    anims = [
        make_anim("fly_loop", 1.2, "loop", {
            body: {"position": [(0.0, (0, 0, 0), "catmullrom"), (0.3, (0, 2.8, 0), "catmullrom"), (0.6, (0, 0, 0), "catmullrom"), (0.9, (0, -2.2, 0), "catmullrom"), (1.2, (0, 0, 0), "catmullrom")]},
            wing_l: {"rotation": [(0.0, (0, 0, 28), "catmullrom"), (0.6, (0, 0, -24), "catmullrom"), (1.2, (0, 0, 28), "catmullrom")]},
            wing_l_tip: {"rotation": [(0.0, (0, 0, -14), "catmullrom"), (0.4, (0, 0, 24), "catmullrom"), (0.9, (0, 0, -22), "catmullrom"), (1.2, (0, 0, -14), "catmullrom")]},
            wing_r: {"rotation": [(0.0, (0, 0, -28), "catmullrom"), (0.6, (0, 0, 24), "catmullrom"), (1.2, (0, 0, -28), "catmullrom")]},
            wing_r_tip: {"rotation": [(0.0, (0, 0, 14), "catmullrom"), (0.4, (0, 0, -24), "catmullrom"), (0.9, (0, 0, 22), "catmullrom"), (1.2, (0, 0, 14), "catmullrom")]},
            tail_a: {"rotation": [(0.0, (6, 0, 0), "catmullrom"), (0.6, (-8, 0, 0), "catmullrom"), (1.2, (6, 0, 0), "catmullrom")]},
            tail_b: {"rotation": [(0.0, (-4, 0, 0), "catmullrom"), (0.6, (10, 0, 0), "catmullrom"), (1.2, (-4, 0, 0), "catmullrom")]},
            tail_c: {"rotation": [(0.0, (-6, 0, 0), "catmullrom"), (0.6, (12, 0, 0), "catmullrom"), (1.2, (-6, 0, 0), "catmullrom")]},
            neck: {"rotation": [(0.0, (-4, 0, 0), "catmullrom"), (0.6, (4, 0, 0), "catmullrom"), (1.2, (-4, 0, 0), "catmullrom")]},
        }),
        make_anim("breath_fire", 0.7, "once", {
            neck: {"rotation": [(0.0, (12, 0, 0)), (0.15, (-14, 0, 0), "catmullrom"), (0.55, (-10, 0, 0)), (0.7, (0, 0, 0))]},
            jaw: {"rotation": [(0.0, (0, 0, 0)), (0.12, (36, 0, 0)), (0.55, (32, 0, 0)), (0.7, (0, 0, 0))]},
            wing_l: {"rotation": [(0.0, (0, 0, 12)), (0.15, (0, 0, 38)), (0.7, (0, 0, 12))]},
            wing_r: {"rotation": [(0.0, (0, 0, -12)), (0.15, (0, 0, -38)), (0.7, (0, 0, -12))]},
        }),
        make_anim("summon_roar", 0.9, "once", {
            body: {"scale": [(0.0, (0.2, 0.2, 0.2)), (0.25, (1.15, 1.15, 1.15), "catmullrom"), (0.5, (1, 1, 1)), (0.9, (1, 1, 1))]},
            neck: {"rotation": [(0.0, (25, 0, 0)), (0.35, (-24, 0, 0), "catmullrom"), (0.9, (0, 0, 0))]},
            jaw: {"rotation": [(0.0, (0, 0, 0)), (0.3, (42, 0, 0)), (0.65, (35, 0, 0)), (0.9, (0, 0, 0))]},
            wing_l: {"rotation": [(0.0, (0, 0, -45)), (0.35, (0, 0, 48)), (0.9, (0, 0, 16))]},
            wing_r: {"rotation": [(0.0, (0, 0, 45)), (0.35, (0, 0, -48)), (0.9, (0, 0, -16))]},
        }),
    ]
    doc = build_bbmodel("shadow_dragon_fx", "free", atlas, [root], anims)
    save_bbmodel(doc, atlas, copy_to_bm=True)


# ---------------------------------------------------------------------------
# 3. Seven Original 32x32 Pixel-Art Skill Icons + Sheet
# ---------------------------------------------------------------------------
def build_skill_icons():
    icon_dir = RP_NS / "textures" / "item" / "icons"
    ia_icon_dir = IA_RP_NS / "textures" / "item" / "icons"
    icon_dir.mkdir(parents=True, exist_ok=True)
    ia_icon_dir.mkdir(parents=True, exist_ok=True)

    specs = [
        ("icon_dark_monarch", "Passive: Dark Monarch", "monarch"),
        ("icon_shadow_burst", "LMB: Shadow Burst", "burst"),
        ("icon_shadow_teleport", "RMB: Shadow Teleport", "teleport"),
        ("icon_shadow_knight", "2x Shift: Shadow Knight", "knight"),
        ("icon_shadow_archer", "Shift+RMB: Shadow Archer", "archer"),
        ("icon_blades_of_shadow", "Hold Shift: Blades", "blades"),
        ("icon_shadow_dragon", "Shift+LMB: Dragon", "dragon"),
    ]

    rendered = []
    for fname, label, kind in specs:
        img = Image.new("RGBA", (32, 32), (*VOID_INK, 255))
        d = ImageDraw.Draw(img)
        # Beveled dark-arcane RPG frame
        d.rectangle([0, 0, 31, 31], outline=(*ROYAL_VIO, 255))
        d.rectangle([1, 1, 30, 30], outline=(*ABYSS, 255))
        for y in range(2, 30):
            t = (y - 2) / 27.0
            c = lerp_rgb(ABYSS, VOID_INK, t)
            d.line([(2, y), (29, y)], fill=(*c, 255))

        if kind == "monarch":
            d.ellipse([8, 8, 23, 23], outline=(*ARCANE_ORC, 255), width=2)
            d.polygon([(16, 6), (22, 16), (16, 26), (10, 16)], fill=(*ROYAL_VIO, 255), outline=(*SPECTRAL, 255))
            d.ellipse([13, 13, 18, 18], fill=(*CORE_WHITE, 255))
        elif kind == "burst":
            for a in range(0, 360, 45):
                r = math.radians(a)
                d.line([(16, 16), (16 + math.cos(r) * 11, 16 + math.sin(r) * 11)], fill=(*ARCANE_ORC, 255), width=2)
            d.ellipse([10, 10, 21, 21], fill=(*ROYAL_VIO, 255), outline=(*SPECTRAL, 255))
            d.ellipse([13, 13, 18, 18], fill=(*CORE_WHITE, 255))
        elif kind == "teleport":
            d.ellipse([7, 5, 24, 27], fill=(*MIDNIGHT, 255), outline=(*ARCANE_ORC, 255), width=2)
            d.ellipse([11, 9, 20, 23], fill=(*ROYAL_VIO, 255), outline=(*SPECTRAL, 255))
            d.line([(6, 16), (26, 16)], fill=(*CORE_WHITE, 255), width=1)
        elif kind == "knight":
            d.polygon([(8, 12), (11, 6), (16, 10), (21, 6), (24, 12), (22, 23), (10, 23)], fill=(*STEEL_VIO, 255), outline=(*ARCANE_ORC, 255))
            d.rectangle([10, 14, 21, 17], fill=(*CORE_WHITE, 255))
            d.line([(6, 26), (26, 6)], fill=(*SPECTRAL, 255), width=2)
        elif kind == "archer":
            d.arc([7, 5, 23, 27], start=280, end=80, fill=(*ARCANE_ORC, 255), width=3)
            d.line([(15, 6), (15, 26)], fill=(*SPECTRAL, 255), width=1)
            d.line([(6, 16), (26, 16)], fill=(*CORE_WHITE, 255), width=2)
            d.polygon([(27, 16), (22, 12), (22, 20)], fill=(*SPECTRAL, 255))
        elif kind == "blades":
            for bx in (7, 11, 16, 21, 25):
                top = 5 if bx == 16 else (8 if bx in (11, 21) else 11)
                d.line([(bx, top), (bx, 25)], fill=(*ARCANE_ORC, 255), width=2)
                d.line([(bx, top), (bx, 23)], fill=(*SPECTRAL, 255), width=1)
        elif kind == "dragon":
            d.polygon([(4, 11), (12, 7), (16, 15), (20, 7), (28, 11), (22, 22), (16, 19), (10, 22)], fill=(*ROYAL_VIO, 255), outline=(*ARCANE_ORC, 255))
            d.polygon([(12, 13), (16, 9), (20, 13), (16, 25)], fill=(*MIDNIGHT, 255), outline=(*SPECTRAL, 255))
            d.point((14, 14), fill=(*CORE_WHITE, 255))
            d.point((18, 14), fill=(*CORE_WHITE, 255))

        out = icon_dir / f"{fname}.png"
        img.save(out)
        shutil.copy2(out, ia_icon_dir / f"{fname}.png")
        rendered.append((img, label))

    # Build crisp upscaled contact sheet for visual QA
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)
    cell_w, cell_h = 160, 160
    sheet = Image.new("RGBA", (cell_w * len(rendered), cell_h), (18, 14, 28, 255))
    sd = ImageDraw.Draw(sheet)
    for idx, (ic, label) in enumerate(rendered):
        up = ic.resize((112, 112), Image.NEAREST)
        ox = idx * cell_w + 24
        sheet.paste(up, (ox, 12), up)
        sd.text((idx * cell_w + 8, 132), label[:20], fill=(232, 216, 255, 255))
    sheet.save(RENDERS_DIR / "skill_icons_sheet.png")


# ---------------------------------------------------------------------------
# 4. Thirteen Custom Mono 44.1 kHz Vorbis .ogg SFX (4-layer sound design)
# ---------------------------------------------------------------------------
def _norm(sig: np.ndarray, peak=0.86):
    m = float(np.max(np.abs(sig))) if sig.size else 0.0
    return (sig / m) * peak if m > 1e-8 else sig


def _synth_wave(duration: float, seed: int, fn):
    rng = np.random.default_rng(seed)
    t = np.linspace(0.0, duration, int(SR * duration), endpoint=False)
    sig = fn(t, rng)
    fade = min(len(sig) // 8, int(SR * 0.015))
    if fade > 0:
        sig[:fade] *= np.linspace(0.0, 1.0, fade)
        sig[-fade:] *= np.linspace(1.0, 0.0, fade)
    return _norm(sig)


def _write_mono_ogg(wav_sig: np.ndarray, out_ogg: Path):
    out_ogg.parent.mkdir(parents=True, exist_ok=True)
    pcm = np.clip(wav_sig * 32767.0, -32768, 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav_path = Path(tmp.name)
    try:
        with wave.open(str(wav_path), "wb") as wf:
            wf.setnchannels(1)
            wf.setsampwidth(2)
            wf.setframerate(SR)
            wf.writeframes(pcm.tobytes())
        subprocess.run(
            ["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav_path), "-ac", "1", "-ar", str(SR), "-c:a", "libvorbis", "-q:a", "4", str(out_ogg)],
            check=True,
        )
    finally:
        wav_path.unlink(missing_ok=True)


def build_sfx():
    sfx_defs = [
        ("dark_monarch_hum", 0.90, 101, lambda t, r: 0.55 * np.sin(2 * np.pi * (82 + 6 * np.sin(2 * np.pi * 2.5 * t)) * t) + 0.25 * np.sin(2 * np.pi * 164 * t) + 0.08 * r.standard_normal(len(t)) * np.exp(-t * 1.4)),
        ("dark_monarch_curse", 0.65, 102, lambda t, r: (np.sin(2 * np.pi * (420 * np.exp(-t * 2.8) + 95) * t) + 0.4 * r.standard_normal(len(t))) * np.exp(-t * 3.8)),
        ("shadow_burst_cast", 0.35, 103, lambda t, r: (0.7 * np.sin(2 * np.pi * (180 + 520 * t) * t) + 0.35 * r.standard_normal(len(t))) * np.exp(-t * 7.0)),
        ("shadow_burst_impact", 0.45, 104, lambda t, r: (0.9 * np.sin(2 * np.pi * (135 * np.exp(-t * 8.0) + 38) * t) + 0.5 * r.standard_normal(len(t)) * np.exp(-t * 11.0))),
        ("shadow_teleport_blink", 0.42, 105, lambda t, r: (0.65 * np.sin(2 * np.pi * (950 * np.exp(-t * 6.0) + 140) * t) + 0.3 * r.standard_normal(len(t)) * np.exp(-t * 5.0))),
        ("shadow_teleport_recall", 0.48, 106, lambda t, r: (0.6 * np.sin(2 * np.pi * (160 + 980 * (t / 0.48)) * t) + 0.35 * np.sin(2 * np.pi * 540 * t)) * np.exp(-t * 3.2)),
        ("shadow_knight_summon", 0.72, 107, lambda t, r: (0.8 * np.sin(2 * np.pi * (92 * np.exp(-t * 2.2) + 42) * t) + 0.35 * np.sin(2 * np.pi * 220 * t) * np.exp(-t * 3.0) + 0.25 * r.standard_normal(len(t)) * np.exp(-t * 4.5))),
        ("shadow_knight_slash", 0.34, 108, lambda t, r: (0.55 * r.standard_normal(len(t)) * np.exp(-t * 10.0) + 0.65 * np.sin(2 * np.pi * (680 * np.exp(-t * 11.0) + 120) * t))),
        ("shadow_knight_spin", 0.62, 109, lambda t, r: (0.6 * np.sin(2 * np.pi * (240 + 420 * np.sin(np.pi * t / 0.62)) * t) + 0.45 * r.standard_normal(len(t)) * np.exp(-t * 3.8))),
        ("shadow_archer_shoot", 0.28, 110, lambda t, r: (0.65 * np.sin(2 * np.pi * (860 * np.exp(-t * 12.0) + 210) * t) + 0.45 * r.standard_normal(len(t)) * np.exp(-t * 14.0))),
        ("shadow_wave_slow", 0.52, 111, lambda t, r: (0.75 * np.sin(2 * np.pi * (280 * np.exp(-t * 4.5) + 60) * t) + 0.3 * np.sin(2 * np.pi * 510 * t) * np.exp(-t * 5.0))),
        ("shadow_blade_strike", 0.46, 112, lambda t, r: (0.85 * np.sin(2 * np.pi * (150 * np.exp(-t * 9.0) + 36) * t) + 0.5 * np.sin(2 * np.pi * 1120 * t) * np.exp(-t * 12.0) + 0.4 * r.standard_normal(len(t)) * np.exp(-t * 9.5))),
        ("shadow_dragon_roar_breath", 1.15, 113, lambda t, r: (0.65 * np.sin(2 * np.pi * (95 + 32 * np.sin(2 * np.pi * 9 * t)) * t) + 0.6 * r.standard_normal(len(t))) * (0.45 + 0.55 * np.sin(np.pi * np.clip(t / 1.15, 0, 1)))),
    ]
    sounds_dir = RP_NS / "sounds"
    ia_sounds_dir = IA_RP_NS / "sounds"
    sounds_dir.mkdir(parents=True, exist_ok=True)
    ia_sounds_dir.mkdir(parents=True, exist_ok=True)

    sounds_json = {}
    for name, dur, seed, fn in sfx_defs:
        sig = _synth_wave(dur, seed, fn)
        ogg = sounds_dir / f"{name}.ogg"
        _write_mono_ogg(sig, ogg)
        shutil.copy2(ogg, ia_sounds_dir / f"{name}.ogg")
        sounds_json[name] = {
            "category": "player",
            "sounds": [{"name": f"shadowmancer:{name}", "volume": 1.0, "pitch": 1.0}],
        }
    (RP_NS / "sounds.json").write_text(json.dumps(sounds_json, indent=2), encoding="utf-8")
    shutil.copy2(RP_NS / "sounds.json", IA_RP_NS / "sounds.json")


# ---------------------------------------------------------------------------
# 5. pack.mcmeta & ItemsAdder 4.x Config
# ---------------------------------------------------------------------------
def build_pack_metadata():
    mcmeta = {
        "pack": {
            "pack_format": 46,
            "supported_formats": [46, 64],
            "description": "Shadowmancer RPG Class Pack (MythicExpansion + BetterModel, Vanilla 1.21.4-26.x)",
        }
    }
    (RP_DIR / "pack.mcmeta").write_text(json.dumps(mcmeta, indent=2), encoding="utf-8")

    ia_cfg = """info:
  namespace: shadowmancer
items:
  orb_of_shadowmancer:
    display_name: "&5&lOrb of Shadowmancer &7[&dMonarch&7]"
    permission: shadowmancer.use
    lore:
      - "&7Quả cầu hắc ám triệu hồi quân đoàn bóng tối."
      - "&5Passive: &fDark Monarch &8(Spirit orbit & curse)"
      - "&bLMB: &fShadow Burst &8| &bRMB: &fShadow Teleport / Recall"
      - "&b2x Shift: &fShadow Knight &8| &bShift+RMB: &fShadow Archer"
      - "&bHold Shift: &fBlades of Shadow &8| &5Shift+LMB: &fShadow Dragon"
    resource:
      material: ECHO_SHARD
      generate: false
      model_path: item/orb_of_shadowmancer
    durability:
      unbreakable: true
    attribute_modifiers:
      mainhand:
        attackDamage: 7.0
        attackSpeed: 1.6

  shiny_orb_of_shadowmancer:
    display_name: "&d&lShiny Orb of Shadowmancer &e[&bAwakened&e]"
    permission: shadowmancer.use
    lore:
      - "&7Phiên bản thức tỉnh ánh kim & lõi quang phổ xanh."
      - "&5Passive: &fDark Monarch &8| &d+15% Void & Fire Scaling"
    resource:
      material: ECHO_SHARD
      generate: false
      model_path: item/shiny_orb_of_shadowmancer
    durability:
      unbreakable: true
    attribute_modifiers:
      mainhand:
        attackDamage: 8.5
        attackSpeed: 1.75

  orb_of_shadowmancer_nocool:
    display_name: "&5&lOrb of Shadowmancer &8(&eNo Cooldown Test&8)"
    permission: shadowmancer.admin
    lore:
      - "&ePhiên bản test không hồi chiêu cho đủ 7 kỹ năng."
    resource:
      material: ECHO_SHARD
      generate: false
      model_path: item/orb_of_shadowmancer
    durability:
      unbreakable: true
    attribute_modifiers:
      mainhand:
        attackDamage: 10.0
        attackSpeed: 2.0

  icon_dark_monarch:
    display_name: "&5Dark Monarch"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_dark_monarch]
  icon_shadow_burst:
    display_name: "&dShadow Burst"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_burst]
  icon_shadow_teleport:
    display_name: "&dShadow Teleport"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_teleport]
  icon_shadow_knight:
    display_name: "&5Shadow Knight"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_knight]
  icon_shadow_archer:
    display_name: "&5Shadow Archer"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_archer]
  icon_blades_of_shadow:
    display_name: "&5Blades of Shadow"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_blades_of_shadow]
  icon_shadow_dragon:
    display_name: "&dShadow Dragon"
    resource:
      material: PAPER
      generate: true
      textures: [item/icons/icon_shadow_dragon]
"""
    (IA_ROOT / "configs" / "shadowmancer.yml").write_text(ia_cfg, encoding="utf-8")


def main():
    for d in (MODELS_DIR, BM_DIR, RENDERS_DIR, RP_NS / "items", RP_NS / "models" / "item", RP_NS / "textures" / "item" / "icons", RP_NS / "sounds", IA_ROOT / "configs"):
        d.mkdir(parents=True, exist_ok=True)
    build_orb_weapon(shiny=False)
    build_orb_weapon(shiny=True)
    build_shadow_spirit_fx()
    build_shadow_burst_fx()
    build_shadow_teleport_fx()
    build_shadow_print_fx()
    build_shadow_knight_fx()
    build_shadow_archer_fx()
    build_shadow_arrow_fx()
    build_shadow_wave_fx()
    build_shadow_blade_fx()
    build_shadow_dragon_fx()
    build_skill_icons()
    build_sfx()
    build_pack_metadata()
    print(f"Generated Shadowmancer pack cleanly under {PACK_DIR}")


if __name__ == "__main__":
    main()
