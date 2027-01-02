#!/usr/bin/env python3
"""build_revenant_spear.py — Faithful Revenant Spear (Java Block/Item .bbmodel).

Designed from 01_Blueprint_VuKhi_ThucThe_Revenant_Verified95.png & design doc:
- Total span: 46 units (y=-15..31.5), strictly within Java [-16, 32] limits.
- Strict single-axis rotations (0, +-22.5, +-45 deg) compatible with Java Item JSON.
- 64x64 pixel-clustered RGBA atlas (1:1 texel density, integer islands, 1px pad)
  + selective emissive map (_e.png, light_emission=15 on crystal core/blade/jewel).
- Non-coplanar layered Z depths (>=0.15u offset) to prevent Z-fighting.
- Clean named grip zone (grip_shaft, grip_wrap) for auto-grip & weapon grip checks.
"""
import base64
import io
import json
import math
import uuid as _uuid
from pathlib import Path

import numpy as np
from PIL import Image

PACK_DIR = Path(__file__).resolve().parents[1]
OUT_DIR = PACK_DIR / "models"
OUT_DIR.mkdir(parents=True, exist_ok=True)
SEED = 20270404

# Exact locked palette from Blueprint 01
COL_SHADOW   = (0x1F, 0x1E, 0x26)  # #1F1E26 Abyssal Shadow
COL_STONE    = (0x33, 0x31, 0x3B)  # #33313B Dark Stone
COL_CHARCOAL = (0x54, 0x4F, 0x5E)  # #544F5E Medium Charcoal
COL_STEEL_HI = (0x6E, 0x68, 0x7A)  # Highlight on stone bevels
COL_DEEP_PUR = (0x7B, 0x42, 0xBC)  # #7B42BC Deep Purple
COL_VOID_PUR = (0x4E, 0x27, 0x7A)  # Shadow transition purple
COL_LAVENDER = (0xB8, 0x82, 0xFF)  # #B882FF Lavender Crystal
COL_BRIGHT   = (0xF2, 0xC6, 0xFF)  # #F2C6FF Bright Highlight
COL_WHITE_PK = (0xFF, 0xE6, 0xFF)  # Tiny razor highlight cluster

TEX_W, TEX_H = 128, 128


def uid():
    return str(_uuid.uuid4())


def lerp(c0, c1, t):
    t = max(0.0, min(1.0, float(t)))
    return tuple(int(round(c0[i] + (c1[i] - c0[i]) * t)) for i in range(3))


class AtlasPacker:
    """Packs integer-sized per-face UV islands with 1px gutter and edge bleed."""

    def __init__(self, w=TEX_W, h=TEX_H):
        self.w, self.h = w, h
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.x = 1
        self.y = 1
        self.row_h = 0
        self.cache = {}

    def alloc_and_paint(self, fw, fh, paint_fn, emit_fn=None, reuse_key=None):
        iw = max(1, int(round(fw)))
        ih = max(1, int(round(fh)))
        ckey = (reuse_key, iw, ih) if reuse_key is not None else None
        if ckey is not None and ckey in self.cache:
            return list(self.cache[ckey])
        if self.x + iw + 1 > self.w:
            self.x = 1
            self.y += self.row_h + 1
            self.row_h = 0
        if self.y + ih + 1 > self.h:
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow placing {iw}x{ih} at ({self.x},{self.y})")
        x0, y0 = self.x, self.y
        self.x += iw + 1
        self.row_h = max(self.row_h, ih)

        arr = np.zeros((ih, iw, 4), dtype=np.uint8)
        em = np.zeros((ih, iw, 4), dtype=np.uint8)
        for py in range(ih):
            for px in range(iw):
                rgba = paint_fn(px, py, iw, ih)
                arr[py, px] = rgba
                if emit_fn is not None:
                    e = emit_fn(px, py, iw, ih, rgba)
                    em[py, px] = e
        self.img.paste(Image.fromarray(arr, "RGBA"), (x0, y0))
        self.emit.paste(Image.fromarray(em, "RGBA"), (x0, y0))
        uv = [x0, y0, x0 + iw, y0 + ih]
        if ckey is not None:
            self.cache[ckey] = tuple(uv)
        return uv


def _rgba(c, a=255):
    return (c[0], c[1], c[2], a)


def make_painters(rng):
    def blade_crystal(px, py, w, h, flip_x=False):
        nx = (px + 0.5) / w
        if flip_x:
            nx = 1.0 - nx
        ny = 1.0 - (py + 0.5) / h  # 0 bottom -> 1 top
        # Rich Blueprint 01 lavender crystal: deep violet shadow -> saturated lavender body -> narrow bright edge
        edge_bias = nx
        if edge_bias > 0.84 and ny > 0.25:
            col = COL_BRIGHT
        elif edge_bias > 0.62:
            col = lerp(COL_LAVENDER, COL_BRIGHT, 0.25 + 0.35 * ny)
        elif edge_bias > 0.30:
            col = lerp(COL_DEEP_PUR, COL_LAVENDER, 0.35 + 0.45 * ny)
        else:
            col = lerp(COL_VOID_PUR, COL_DEEP_PUR, 0.30 + 0.50 * ny)
        # Clean facet highlight band
        if py in (0, 1) and nx < 0.72:
            col = lerp(col, COL_VOID_PUR, 0.35)
        elif (py // 3 + px // 2) % 3 == 0 and 0.20 < nx < 0.68 and 0.12 < ny < 0.88:
            col = lerp(col, COL_BRIGHT, 0.12)
        if py >= h - 2:
            col = lerp(col, COL_VOID_PUR, 0.40)
        return _rgba(col)

    def blade_emit(px, py, w, h, rgba):
        lum = 0.299 * rgba[0] + 0.587 * rgba[1] + 0.114 * rgba[2]
        if lum >= 155:
            return rgba
        return (0, 0, 0, 0)

    def blade_edge_side(px, py, w, h, bright=True):
        ny = 1.0 - (py + 0.5) / h
        if bright:
            return _rgba(lerp(COL_DEEP_PUR, COL_BRIGHT, 0.30 + 0.45 * ny))
        return _rgba(lerp(COL_VOID_PUR, COL_DEEP_PUR, 0.25 + 0.50 * ny))

    def spine_stone(px, py, w, h):
        ny = 1.0 - (py + 0.5) / h
        # Central dark stone ridge with subtle top bevel & rune seam
        if py == 0:
            return _rgba(COL_STEEL_HI)
        if px == 0 and w >= 2:
            return _rgba(COL_CHARCOAL if (py % 5 != 2) else COL_STONE)
        if px == w - 1 and w >= 2:
            return _rgba(COL_SHADOW if (py % 5 != 3) else COL_STONE)
        if py % 6 == 3 and ny > 0.25 and ny < 0.85:
            return _rgba(COL_DEEP_PUR)
        return _rgba(COL_STONE if py < h - 2 else COL_SHADOW)

    def spine_emit(px, py, w, h, rgba):
        if rgba[:3] == COL_DEEP_PUR:
            return _rgba(COL_LAVENDER)
        return (0, 0, 0, 0)

    def shaft_grad(px, py, w, h):
        # py=0 is top (near crossguard: dark stone) -> py=h-1 is bottom (near pommel: lavender)
        ny = (py + 0.5) / h
        if ny < 0.32:
            col = COL_SHADOW if py == 0 else (COL_CHARCOAL if px == w - 1 and py % 3 == 1 else COL_STONE)
        elif ny < 0.55:
            col = lerp(COL_STONE, COL_VOID_PUR, (ny - 0.32) / 0.23)
        elif ny < 0.80:
            col = lerp(COL_VOID_PUR, COL_DEEP_PUR, (ny - 0.55) / 0.25)
        else:
            col = lerp(COL_DEEP_PUR, COL_LAVENDER, (ny - 0.80) / 0.20)
        # Subtle bevel highlight on right column
        if px == w - 1 and ny >= 0.35:
            col = lerp(col, COL_BRIGHT, 0.2)
        if px == 0 and ny < 0.85:
            col = lerp(col, COL_SHADOW, 0.22)
        return _rgba(col)

    def grip_wrap(px, py, w, h):
        if py in (0, h - 1):
            return _rgba(COL_CHARCOAL)
        if py == h // 2:
            return _rgba(COL_DEEP_PUR)
        return _rgba(COL_SHADOW if (px + py) % 2 == 0 else COL_STONE)

    def stone_armor(px, py, w, h):
        # Crisp MC armor block: top 1px light, bottom 1px shadow, cluster middle
        if py == 0:
            return _rgba(COL_STEEL_HI if px == w - 1 else COL_CHARCOAL)
        if py == h - 1:
            return _rgba(COL_SHADOW)
        if px == w - 1 and w > 1:
            return _rgba(COL_CHARCOAL)
        if px == 0 and w > 1:
            return _rgba(COL_SHADOW if py > 1 else COL_STONE)
        return _rgba(COL_STONE)

    def wing_crystal(px, py, w, h):
        ny = 1.0 - (py + 0.5) / h
        nx = (px + 0.5) / w
        if ny > 0.72 or nx > 0.75:
            return _rgba(COL_BRIGHT)
        if ny > 0.35:
            return _rgba(COL_LAVENDER)
        return _rgba(COL_DEEP_PUR)

    def jewel_gem(px, py, w, h):
        cx, cy = (w - 1) / 2.0, (h - 1) / 2.0
        dist = (abs(px - cx) + abs(py - cy)) / max(1.0, (w + h) * 0.5)
        if dist < 0.28:
            return _rgba(COL_WHITE_PK)
        if dist < 0.52:
            return _rgba(COL_BRIGHT)
        if dist < 0.78:
            return _rgba(COL_LAVENDER)
        return _rgba(COL_DEEP_PUR)

    def jewel_emit(px, py, w, h, rgba):
        return rgba

    return {
        "blade_crystal": blade_crystal,
        "blade_emit": blade_emit,
        "blade_edge_side": blade_edge_side,
        "spine_stone": spine_stone,
        "spine_emit": spine_emit,
        "shaft_grad": shaft_grad,
        "grip_wrap": grip_wrap,
        "stone_armor": stone_armor,
        "wing_crystal": wing_crystal,
        "jewel_gem": jewel_gem,
        "jewel_emit": jewel_emit,
    }


def make_cube(name, frm, to, atlas, face_spec, rotation=(0.0, 0.0, 0.0), origin=None, light_emission=0):
    x0, y0, z0 = [round(float(v), 3) for v in frm]
    x1, y1, z1 = [round(float(v), 3) for v in to]
    assert -16.0 <= x0 <= 32.0 and -16.0 <= x1 <= 32.0, f"{name} X out of Java bounds: {x0}..{x1}"
    assert -16.0 <= y0 <= 32.0 and -16.0 <= y1 <= 32.0, f"{name} Y out of Java bounds: {y0}..{y1}"
    assert -16.0 <= z0 <= 32.0 and -16.0 <= z1 <= 32.0, f"{name} Z out of Java bounds: {z0}..{z1}"
    dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
    if origin is None:
        origin = [(x0 + x1) / 2.0, (y0 + y1) / 2.0, (z0 + z1) / 2.0]
    else:
        origin = [round(float(v), 3) for v in origin]

    face_dims = {
        "north": (dx, dy), "south": (dx, dy),
        "east": (dz, dy),  "west": (dz, dy),
        "up": (dx, dz),    "down": (dx, dz),
    }
    faces = {}
    for fname, (fw, fh) in face_dims.items():
        spec = face_spec.get(fname, face_spec.get("default"))
        paint_fn, emit_fn, rkey = spec
        # Scale UV size cleanly at 1:1 texel density (round >= 1)
        uv = atlas.alloc_and_paint(fw, fh, paint_fn, emit_fn=emit_fn, reuse_key=rkey)
        faces[fname] = {"uv": uv, "texture": 0}

    elem = {
        "name": name,
        "type": "cube",
        "from": [x0, y0, z0],
        "to": [x1, y1, z1],
        "origin": origin,
        "rotation": [round(float(r), 3) for r in rotation],
        "inflate": 0,
        "box_uv": False,
        "rescale": False,
        "locked": False,
        "autouv": 0,
        "color": 0,
        "faces": faces,
        "uuid": uid(),
    }
    if light_emission > 0:
        elem["light_emission"] = int(light_emission)
    return elem


def build_spear():
    rng = np.random.default_rng(SEED)
    atlas = AtlasPacker(TEX_W, TEX_H)
    P = make_painters(rng)

    def spec(key, pfn, efn=None, share=True):
        return (pfn, efn, key if share else None)

    stone_spec = {
        "default": spec("stone_def", P["stone_armor"]),
    }
    blade_face = spec("blade_main", lambda x, y, w, h: P["blade_crystal"](x, y, w, h, False), P["blade_emit"])
    blade_back = spec("blade_back", lambda x, y, w, h: P["blade_crystal"](x, y, w, h, True), P["blade_emit"])
    blade_spec = {
        "north": blade_face,
        "south": blade_back,
        "east": spec("blade_e", lambda x, y, w, h: P["blade_edge_side"](x, y, w, h, True), P["blade_emit"]),
        "west": spec("blade_w", lambda x, y, w, h: P["blade_edge_side"](x, y, w, h, False), P["blade_emit"]),
        "up": spec("blade_u", lambda x, y, w, h: _rgba(COL_BRIGHT), P["blade_emit"]),
        "down": spec("blade_d", lambda x, y, w, h: _rgba(COL_DEEP_PUR), P["blade_emit"]),
    }
    wing_spec = {
        "default": spec("wing_cry", P["wing_crystal"], P["blade_emit"]),
    }
    jewel_spec = {
        "default": spec("jewel", P["jewel_gem"], P["jewel_emit"]),
    }
    shaft_spec = {
        "default": spec("shaft_main", P["shaft_grad"], None),
    }
    wrap_spec = {
        "default": spec("grip_wrap_s", P["grip_wrap"], None),
    }
    spine_spec = {
        "default": spec("spine_s", P["spine_stone"], P["spine_emit"]),
    }

    elems = []
    # --- 1. POMMEL (y = -15.2 .. -10.8, compact diamond tip) ---
    elems.append(make_cube("pommel_gem_glow", [7.1, -14.2, 7.25], [8.9, -12.4, 8.75],
                           atlas, jewel_spec, rotation=[0, 0, 45], origin=[8.0, -13.3, 8.0], light_emission=15))
    elems.append(make_cube("pommel_bracket_l", [6.2, -14.4, 6.8], [7.2, -12.2, 9.2],
                           atlas, stone_spec, rotation=[0, 0, 45], origin=[6.9, -13.3, 8.0]))
    elems.append(make_cube("pommel_bracket_r", [8.8, -14.4, 6.8], [9.8, -12.2, 9.2],
                           atlas, stone_spec, rotation=[0, 0, -45], origin=[9.1, -13.3, 8.0]))
    elems.append(make_cube("pommel_collar", [6.8, -12.7, 6.9], [9.2, -10.5, 9.1],
                           atlas, stone_spec))

    # --- 2. LONG SLEEK SHAFT & NAMED GRIP (y = -11.4 .. +9.5, 20.9u long -> unmistakable SPEAR silhouette!) ---
    elems.append(make_cube("grip_shaft", [7.2, -11.4, 7.2], [8.8, 9.5, 8.8],
                           atlas, shaft_spec))
    elems.append(make_cube("grip_wrap", [6.85, -3.4, 6.85], [9.15, 0.8, 9.15],
                           atlas, wrap_spec))
    elems.append(make_cube("shaft_ring_low", [6.9, -7.2, 6.9], [9.1, -6.2, 9.1],
                           atlas, stone_spec))

    # --- 3. CROSSGUARD CORE & 4-BRANCHED STEPPED WINGS (y = +5.2 .. +18.0, compact ornate collar) ---
    elems.append(make_cube("guard_collar", [6.2, 7.4, 6.7], [9.8, 9.6, 9.3],
                           atlas, stone_spec))
    elems.append(make_cube("guard_core_frame", [5.4, 9.2, 6.4], [10.6, 12.6, 9.6],
                           atlas, stone_spec))
    elems.append(make_cube("guard_core_jewel_glow", [6.85, 9.75, 6.05], [9.15, 12.05, 9.95],
                           atlas, jewel_spec, rotation=[0, 0, 45], origin=[8.0, 10.9, 8.0], light_emission=15))

    # Upper wings (symmetric stepped lightning wings reaching x=2.0..14.0, y=18.0)
    for side_name, sx in (("l", -1), ("r", 1)):
        def mx(a, b):
            if sx == 1:
                return 8.0 + a, 8.0 + b
            return 8.0 - b, 8.0 - a

        # Root arm angled out-up 45°, overlapping core cleanly
        ax0, ax1 = mx(1.6, 4.7)
        elems.append(make_cube(f"guard_wing_root_{side_name}", [ax0, 9.8, 6.85], [ax1, 11.7, 9.15],
                               atlas, stone_spec, rotation=[0, 0, 45 * sx],
                               origin=[8.0 + 2.2 * sx, 10.75, 8.0]))
        # Mid stepped wing crystal slab (exact same pivot/rot as brace with generous face offsets -> 0 near-parallel)
        bx0, bx1 = mx(3.4, 5.4)
        elems.append(make_cube(f"guard_wing_mid_{side_name}_glow", [bx0, 11.5, 7.2], [bx1, 16.2, 8.8],
                               atlas, wing_spec, rotation=[0, 0, 22.5 * sx],
                               origin=[8.0 + 4.4 * sx, 13.4, 8.0]))
        # Outer dark frame brace hugging mid wing cleanly (>=0.4u offset on every face)
        cx0, cx1 = mx(4.3, 6.2)
        elems.append(make_cube(f"guard_wing_brace_{side_name}", [cx0, 11.1, 6.45], [cx1, 13.9, 9.55],
                               atlas, stone_spec, rotation=[0, 0, 22.5 * sx],
                               origin=[8.0 + 4.4 * sx, 13.4, 8.0]))
        # Upper stepped tip spire solidly seated into mid wing
        tx0, tx1 = mx(4.4, 5.9)
        elems.append(make_cube(f"guard_wing_tip_{side_name}_glow", [tx0, 14.5, 7.35], [tx1, 18.0, 8.65],
                               atlas, wing_spec, rotation=[0, 0, -22.5 * sx],
                               origin=[8.0 + 5.1 * sx, 15.8, 8.0]))

        # Lower collar barb angled downward hugging the shaft
        dx0, dx1 = mx(1.7, 4.0)
        elems.append(make_cube(f"guard_barb_{side_name}", [dx0, 6.3, 6.9], [dx1, 8.8, 9.1],
                               atlas, stone_spec, rotation=[0, 0, -45 * sx],
                               origin=[8.0 + 2.4 * sx, 8.1, 8.0]))
        ex0, ex1 = mx(2.5, 4.0)
        elems.append(make_cube(f"guard_barb_tip_{side_name}_glow", [ex0, 5.0, 7.25], [ex1, 7.3, 8.75],
                               atlas, wing_spec, rotation=[0, 0, 22.5 * sx],
                               origin=[8.0 + 3.2 * sx, 6.4, 8.0]))

    # --- 4. SLEEK LONG SPEAR BLADE (y = +11.6 .. +31.7, 3.6u narrow spearhead -> ZERO clay slit!) ---
    elems.append(make_cube("blade_base_step", [6.35, 11.6, 7.42], [9.65, 14.0, 8.58],
                           atlas, blade_spec))
    elems.append(make_cube("blade_body_glow", [6.2, 13.4, 7.22], [9.8, 25.0, 8.78],
                           atlas, blade_spec))
    elems.append(make_cube("blade_spine", [7.45, 11.8, 6.7], [8.55, 25.8, 9.3],
                           atlas, spine_spec))
    elems.append(make_cube("blade_tip_lower_glow", [6.5, 24.4, 7.36], [9.5, 27.6, 8.64],
                           atlas, blade_spec))
    elems.append(make_cube("blade_tip_mid_glow", [7.0, 26.8, 7.5], [9.0, 29.6, 8.5],
                           atlas, blade_spec))
    elems.append(make_cube("blade_tip_point_glow", [6.65, 27.6, 7.12], [9.35, 30.3, 8.88],
                           atlas, blade_spec, rotation=[0, 0, 45], origin=[8.0, 28.95, 8.0]))

    # Save PNGs (albedo + selective emissive)
    png_path = OUT_DIR / "revenant_spear.png"
    emit_path = OUT_DIR / "revenant_spear_e.png"
    atlas.img.save(png_path)
    atlas.emit.save(emit_path)

    buf = io.BytesIO()
    atlas.img.save(buf, format="PNG")
    b64 = base64.b64encode(buf.getvalue()).decode("ascii")

    # Organize clean outliner groups
    grp_pommel = uid()
    grp_shaft = uid()
    grp_guard = uid()
    grp_blade = uid()
    grp_root = uid()

    def uuids_of(prefix_tuple):
        return [e["uuid"] for e in elems if e["name"].startswith(prefix_tuple)]

    pommel_u = uuids_of(("pommel_",))
    shaft_u = uuids_of(("grip_", "shaft_"))
    guard_u = uuids_of(("guard_",))
    blade_u = uuids_of(("blade_",))

    model = {
        "meta": {
            "format_version": "5.0",
            "model_format": "java_block",
            "box_uv": False,
        },
        "name": "revenant_spear",
        "model_identifier": "revenant_spear",
        "visible_box": [1, 3, 0],
        "variable_placeholders": "",
        "resolution": {"width": TEX_W, "height": TEX_H},
        "elements": elems,
        "groups": [
            {"name": "root", "origin": [8, 0, 8], "rotation": [0, 0, 0], "color": 0, "uuid": grp_root, "export": True, "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0},
            {"name": "pommel", "origin": [8, -12.5, 8], "rotation": [0, 0, 0], "color": 1, "uuid": grp_pommel, "export": True, "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0},
            {"name": "grip", "origin": [8, 0, 8], "rotation": [0, 0, 0], "color": 2, "uuid": grp_shaft, "export": True, "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0},
            {"name": "crossguard", "origin": [8, 10.9, 8], "rotation": [0, 0, 0], "color": 3, "uuid": grp_guard, "export": True, "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0},
            {"name": "blade", "origin": [8, 20, 8], "rotation": [0, 0, 0], "color": 4, "uuid": grp_blade, "export": True, "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0},
        ],
        "outliner": [
            {
                "uuid": grp_root,
                "isOpen": True,
                "children": [
                    {"uuid": grp_pommel, "isOpen": True, "children": pommel_u},
                    {"uuid": grp_shaft, "isOpen": True, "children": shaft_u},
                    {"uuid": grp_guard, "isOpen": True, "children": guard_u},
                    {"uuid": grp_blade, "isOpen": True, "children": blade_u},
                ],
            }
        ],
        "textures": [
            {
                "path": "revenant_spear.png",
                "name": "revenant_spear.png",
                "folder": "",
                "namespace": "revenant",
                "id": "0",
                "width": TEX_W,
                "height": TEX_H,
                "uv_width": TEX_W,
                "uv_height": TEX_H,
                "particle": True,
                "use_as_default": True,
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
                "uuid": uid(),
                "relative_path": "revenant_spear.png",
                "source": f"data:image/png;base64,{b64}",
            }
        ],
        "animations": [],
        "display": {
            "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0, 8.6, 0.6], "scale": [0.95, 0.95, 0.95]},
            "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0, 8.6, 0.6], "scale": [0.95, 0.95, 0.95]},
            "firstperson_righthand": {"rotation": [-12, -80, 14], "translation": [-0.8, 3.6, -1.2], "scale": [0.60, 0.60, 0.60]},
            "firstperson_lefthand": {"rotation": [-12, 80, -14], "translation": [-0.8, 3.6, -1.2], "scale": [0.60, 0.60, 0.60]},
            "gui": {"rotation": [0, 0, -45], "translation": [0.0, -0.1, 0], "scale": [0.34, 0.34, 0.34]},
            "ground": {"rotation": [0, 0, 45], "translation": [0, 5.5, 0], "scale": [0.52, 0.52, 0.52]},
            "fixed": {"rotation": [0, 0, -45], "translation": [0.0, -0.1, 0], "scale": [0.36, 0.36, 0.36]},
            "head": {"rotation": [0, 0, 0], "translation": [0, 12, 0], "scale": [0.8, 0.8, 0.8]},
        },
    }

    bb_path = OUT_DIR / "revenant_spear.bbmodel"
    bb_path.write_text(json.dumps(model, indent=2), encoding="utf-8")

    # Quick stats
    ys = [e["from"][1] for e in elems] + [e["to"][1] for e in elems]
    xs = [e["from"][0] for e in elems] + [e["to"][0] for e in elems]
    zs = [e["from"][2] for e in elems] + [e["to"][2] for e in elems]
    print(f"Built {bb_path} ({len(elems)} cubes, X={min(xs):.2f}..{max(xs):.2f}, Y={min(ys):.2f}..{max(ys):.2f}, Z={min(zs):.2f}..{max(zs):.2f})")
    print(f"Atlas cursor ended at y={atlas.y + atlas.row_h}/{TEX_H}")


if __name__ == "__main__":
    build_spear()
