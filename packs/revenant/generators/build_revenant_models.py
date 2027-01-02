#!/usr/bin/env python3
"""build_revenant_models.py — Builds all 6 BetterModel Generic .bbmodel files for Revenant Class Pack 04.

Assets produced in packs/revenant/models/ (and copied to packs/revenant/BetterModel/models/):
1. abyssal_entity.bbmodel          (Floating dark-stone wraith, no legs, square crests, glowing eyes,
                                    zigzag chevron collar, massive stone->lavender fists, built-in spear)
2. revenant_vfx_shadow_slash.bbmodel (8-segment ~170° horizontal crescent arc + 4-point star crystals)
3. revenant_vfx_dark_rush.bbmodel    (6 stacked parallel vertical claw-wave ribbons + dark smoke puffs)
4. revenant_vfx_shadow_blade.bbmodel (3D multi-axis spherical slash cage + 5x flashing X-cross beams)
5. revenant_vfx_cataclysm_dome.bbmodel (12-ribbon hemispherical Void Dome + 6 radiating mini-vortexes)
6. revenant_vfx_giant_spear.bbmodel  (2.5x lavender crystal spear plunging 45° + shockwave ring)

All animations snapped to 20 TPS (0.05s grid) and synced to the single combat clock:
- Shadow Slash 1/2: hit @ 3t (0.15s), len 9t (0.45s)
- Shadow Slash 3:   hit @ 4t (0.20s), peak 5-6t, len 12t (0.60s)
- Dark Rush:        hits @ 4, 7, 10t (0.20, 0.35, 0.50s), len 17t (0.85s)
- Shadow Blade:     hits @ 3, 6, 9, 12, 15t (0.15..0.75s), len 20t (1.00s)
- Abyss Cataclysm:  hover 0-8t, throw 8-11t, spear hit @ 11t (0.55s), dome @ 15t, vortexes @ 20t, len 48t (2.40s)
"""
import base64
import io
import json
import math
import shutil
import uuid as _uuid
from pathlib import Path

import numpy as np
from PIL import Image

PACK_DIR = Path(__file__).resolve().parents[1]
OUT_DIR = PACK_DIR / "models"
BM_DIR = PACK_DIR / "BetterModel" / "models"
OUT_DIR.mkdir(parents=True, exist_ok=True)
BM_DIR.mkdir(parents=True, exist_ok=True)

SEED = 20270405

# --- Blueprint 01 Entity Palette ---
SHADOW   = (0x1F, 0x1E, 0x26)  # #1F1E26
STONE    = (0x33, 0x31, 0x3B)  # #33313B
CHARCOAL = (0x54, 0x4F, 0x5E)  # #544F5E
STONE_HI = (0x6B, 0x65, 0x78)
VOID_PUR = (0x4B, 0x24, 0x78)
DEEP_PUR = (0x7B, 0x42, 0xBC)  # #7B42BC
LAVENDER = (0xB8, 0x82, 0xFF)  # #B882FF
BRIGHT   = (0xF2, 0xC6, 0xFF)  # #F2C6FF

# --- Blueprint 02 Cohesive Violet-Orchid-Lavender VFX Palette (matches Spear + Entity!) ---
V_VOID    = (0x2D, 0x0A, 0x52)  # #2D0A52 Deep Abyssal Indigo border (daylight readable)
V_VIOLET  = (0x72, 0x35, 0xB8)  # #7235B8 Royal Violet (harmonized with #7B42BC)
V_MAGENTA = (0xB8, 0x3E, 0xE8)  # #B83EE8 Orchid-Violet Energy (no harsh neon magenta clash)
V_HOTPINK = (0xD1, 0x5B, 0xFF)  # #D15BFF Bright Lavender-Magenta Accent
V_CORE    = (0xE9, 0xB8, 0xFF)  # #E9B8FF Soft Lavender Core
V_WHITE   = (0xF7, 0xE8, 0xFF)  # Narrow razor glint (kept <=12% area!)
V_LAV     = (0xD1, 0xC4, 0xE9)  # #D1C4E9
SMOKE_DK  = (0x1B, 0x17, 0x26)
SMOKE_MD  = (0x35, 0x2A, 0x4A)


def uid():
    return str(_uuid.uuid4())


def lerp(c0, c1, t):
    t = max(0.0, min(1.0, float(t)))
    return tuple(int(round(c0[i] + (c1[i] - c0[i]) * t)) for i in range(3))


def snap20(t):
    return round(round(float(t) * 20.0) / 20.0, 4)


class AtlasPacker:
    def __init__(self, w=128, h=128):
        self.w, self.h = w, h
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.x = 1
        self.y = 1
        self.row_h = 0
        self.cache = {}

    def put_array(self, arr_rgba, emit_lum=150, reuse_key=None):
        sh, sw = arr_rgba.shape[:2]
        ckey = (reuse_key, sw, sh) if reuse_key is not None else None
        if ckey is not None and ckey in self.cache:
            return list(self.cache[ckey])
        if self.x + sw + 1 > self.w:
            self.x = 1
            self.y += self.row_h + 1
            self.row_h = 0
        if self.y + sh + 1 > self.h:
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow placing {sw}x{sh} at ({self.x},{self.y})")
        x0, y0 = self.x, self.y
        self.x += sw + 1
        self.row_h = max(self.row_h, sh)
        self.img.paste(Image.fromarray(arr_rgba.astype(np.uint8), "RGBA"), (x0, y0))
        if emit_lum is not None:
            lum = 0.299 * arr_rgba[:, :, 0] + 0.587 * arr_rgba[:, :, 1] + 0.114 * arr_rgba[:, :, 2]
            em = np.zeros_like(arr_rgba)
            mask = (arr_rgba[:, :, 3] > 20) & (lum >= emit_lum)
            em[mask] = arr_rgba[mask]
            self.emit.paste(Image.fromarray(em.astype(np.uint8), "RGBA"), (x0, y0))
        uv = [x0, y0, x0 + sw, y0 + sh]
        if ckey is not None:
            self.cache[ckey] = tuple(uv)
        return uv

    def put_fn(self, fw, fh, fn, emit_fn=None, reuse_key=None):
        iw = max(1, int(round(fw)))
        ih = max(1, int(round(fh)))
        ckey = (reuse_key, iw, ih) if reuse_key is not None else None
        if ckey is not None and ckey in self.cache:
            return list(self.cache[ckey])
        arr = np.zeros((ih, iw, 4), dtype=np.uint8)
        em = np.zeros((ih, iw, 4), dtype=np.uint8)
        for py in range(ih):
            for px in range(iw):
                rgba = fn(px, py, iw, ih)
                arr[py, px] = rgba
                if emit_fn is not None:
                    em[py, px] = emit_fn(px, py, iw, ih, rgba)
        if self.x + iw + 1 > self.w:
            self.x = 1
            self.y += self.row_h + 1
            self.row_h = 0
        if self.y + ih + 1 > self.h:
            raise RuntimeError(f"Atlas {self.w}x{self.h} overflow placing {iw}x{ih} at ({self.x},{self.y})")
        x0, y0 = self.x, self.y
        self.x += iw + 1
        self.row_h = max(self.row_h, ih)
        self.img.paste(Image.fromarray(arr, "RGBA"), (x0, y0))
        self.emit.paste(Image.fromarray(em, "RGBA"), (x0, y0))
        uv = [x0, y0, x0 + iw, y0 + ih]
        if ckey is not None:
            self.cache[ckey] = tuple(uv)
        return uv

    def save_pair(self, png_path):
        self.img.save(png_path)
        self.emit.save(str(png_path).replace(".png", "_e.png"))

    def b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")


def make_cube(name, frm, to, faces_uv, rotation=(0, 0, 0), origin=None, light_emission=0):
    x0, y0, z0 = [round(float(v), 3) for v in frm]
    x1, y1, z1 = [round(float(v), 3) for v in to]
    if origin is None:
        origin = [(x0 + x1) / 2.0, (y0 + y1) / 2.0, (z0 + z1) / 2.0]
    else:
        origin = [round(float(v), 3) for v in origin]
    faces = {}
    for f in ("north", "east", "south", "west", "up", "down"):
        val = faces_uv.get(f)
        if val is None:
            faces[f] = {"uv": [0, 0, 0, 0], "texture": None}
        else:
            uv, rot = val if isinstance(val, tuple) else (val, 0)
            fd = {"uv": [round(float(c), 2) for c in uv], "texture": 0}
            if rot:
                fd["rotation"] = int(rot)
            faces[f] = fd
    el = {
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
        el["light_emission"] = int(light_emission)
    return el


def kf(channel, t, x, y, z, interp="linear"):
    return {
        "channel": channel,
        "data_points": [{"x": round(float(x), 3), "y": round(float(y), 3), "z": round(float(z), 3)}],
        "uuid": uid(),
        "time": snap20(t),
        "color": -1,
        "interpolation": interp,
    }


def make_anim(name, length_sec, loop_mode, bone_tracks):
    animators = {}
    for bone_uuid, (bone_name, kfs) in bone_tracks.items():
        animators[bone_uuid] = {
            "name": bone_name,
            "type": "bone",
            "keyframes": sorted(kfs, key=lambda k: (k["channel"], k["time"])),
        }
    return {
        "uuid": uid(),
        "name": name,
        "loop": loop_mode,
        "override": False,
        "length": snap20(length_sec),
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


def make_group(name, origin, color=0):
    return {
        "name": name,
        "origin": [round(float(v), 3) for v in origin],
        "rotation": [0, 0, 0],
        "color": color,
        "uuid": uid(),
        "export": True,
        "mirror_uv": False,
        "isOpen": True,
        "locked": False,
        "visibility": True,
        "autouv": 0,
    }


def write_bbmodel(name, atlas, elems, groups, outliner, animations, res_w=128, res_h=128):
    png_path = OUT_DIR / f"{name}.png"
    atlas.save_pair(png_path)
    tex_b64 = atlas.b64()
    doc = {
        "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
        "name": name,
        "model_identifier": name,
        "visible_box": [3, 4, 0],
        "variable_placeholders": "",
        "resolution": {"width": res_w, "height": res_h},
        "elements": elems,
        "groups": groups,
        "outliner": outliner,
        "textures": [
            {
                "path": f"{name}.png",
                "name": f"{name}.png",
                "folder": "",
                "namespace": "revenant",
                "id": "0",
                "width": res_w,
                "height": res_h,
                "uv_width": res_w,
                "uv_height": res_h,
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
                "relative_path": f"{name}.png",
                "source": f"data:image/png;base64,{tex_b64}",
            }
        ],
        "animations": animations,
    }
    bb_path = OUT_DIR / f"{name}.bbmodel"
    bb_path.write_text(json.dumps(doc, indent=2), encoding="utf-8")
    shutil.copy2(bb_path, BM_DIR / f"{name}.bbmodel")
    print(f"Built {name}.bbmodel ({len(elems)} cubes, {len(groups)} bones, {len(animations)} anims, atlas y={atlas.y + atlas.row_h}/{res_h})")
    return bb_path


# ==============================================================================
# Translucent Energy Sprite Painters (Blueprint 02 + elemental_vfx_recipes.md)
# Continuous ribbons sliced across segments so arcs fuse seamlessly with ZERO beads!
# ==============================================================================
def paint_continuous_ribbon(w=120, h=14, magenta_bias=0.72, fade_ends=True):
    """Unbroken sweeping energy ribbon across full width w (sliced cleanly per arc segment)."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h  # 0 = leading outer edge, 1 = trailing inner fade
        for x in range(w):
            nx = (x + 0.5) / w
            end_fade = min(1.0, min(nx, 1.0 - nx) * 7.5) if fade_ends else 1.0
            streak = 0.84 + 0.16 * math.sin(nx * math.pi * 8.0 + ny * 4.5)
            wave = 0.03 * math.sin(nx * math.pi * 6.0)
            d = ny + wave
            if d < 0.03 or d > 0.97:
                continue
            if d < 0.16:
                col = lerp(V_VOID, V_VIOLET, (d - 0.03) / 0.13)
                a = 230.0 * end_fade
            elif d < 0.36:
                t = (d - 0.16) / 0.20
                col = lerp(V_VIOLET, V_MAGENTA, t)
                a = 248.0 * end_fade
            elif d < 0.50:
                col = V_WHITE if (0.10 < nx < 0.90 and abs(d - 0.43) < 0.032) else V_CORE
                a = 255.0 * end_fade
            elif d < 0.76:
                t = (d - 0.50) / 0.26
                col = lerp(V_MAGENTA, V_VIOLET, t * (1.0 - 0.2 * magenta_bias))
                a = (228.0 - 42.0 * t) * end_fade * streak
            else:
                t = (d - 0.76) / 0.21
                col = lerp(V_VIOLET, V_VOID, t)
                wisp = 0.50 + 0.50 * max(0.0, math.sin(nx * math.pi * 12.0 - ny * 7.0))
                a = 175.0 * (1.0 - t) * end_fade * wisp
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def paint_continuous_claw_v(w=12, h=100):
    """Vertical continuous curved claw ribbon (flow runs top->bottom along Y, razor tapered ends!)."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = (y + 0.5) / h
        taper = math.sin(ny * math.pi) ** 0.52
        for x in range(w):
            nx = (x + 0.5) / w
            dist = abs(nx - 0.5) / max(0.10, 0.49 * taper)
            if dist > 1.0:
                continue
            if dist < 0.20:
                col = V_WHITE if (dist < 0.09 and 0.14 < ny < 0.86) else V_CORE
                a = 255.0 * taper
            elif dist < 0.52:
                col = lerp(V_MAGENTA, V_HOTPINK, (dist - 0.20) / 0.32)
                a = 242.0 * taper
            elif dist < 0.80:
                col = lerp(V_HOTPINK, V_VIOLET, (dist - 0.52) / 0.28)
                a = 210.0 * taper
            else:
                col = V_VOID
                a = 175.0 * (1.0 - (dist - 0.80) / 0.20) * taper
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def slice_uv_h(full_uv, i, n):
    """Sub-slice a horizontal strip UV [u0, v0, u1, v1] into n contiguous seamless slices."""
    u0, v0, u1, v1 = full_uv
    du = (u1 - u0) / n
    return [u0 + i * du, v0, u0 + (i + 1) * du, v1]


def slice_uv_v(full_uv, i, n):
    """Sub-slice a vertical strip UV [u0, v0, u1, v1] into n contiguous seamless slices."""
    u0, v0, u1, v1 = full_uv
    dv = (v1 - v0) / n
    return [u0, v0 + i * dv, u1, v0 + (i + 1) * dv]


def paint_star_flare(sz=16):
    """4-point diamond crystal flare sprite."""
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx = abs(x - c) / (sz * 0.5)
            dy = abs(y - c) / (sz * 0.5)
            # Crisp 4-point star metric
            star = (dx ** 0.55) + (dy ** 0.55)
            if star > 0.92:
                continue
            if star < 0.32:
                col = V_WHITE
                a = 255.0
            elif star < 0.58:
                col = V_CORE
                a = 235.0
            else:
                col = lerp(V_MAGENTA, V_VIOLET, (star - 0.58) / 0.34)
                a = 210.0 * (1.0 - (star - 0.58) / 0.36)
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def paint_crack_ring(sz=32):
    """Unique hexagonal abyssal crack-rune ring for Cataclysm Dome anchor nodes."""
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx = (x - c) / (sz * 0.48)
            dy = (y - c) / (sz * 0.48)
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            # Crisp hexagonal outer rune + inner radial fracture lines
            hex_r = 0.78 / max(0.70, math.cos(((ang + math.pi) % (math.pi / 3.0)) - math.pi / 6.0))
            if r > 0.98:
                continue
            on_outer = abs(r - 0.78 * hex_r * 0.85) < 0.095
            on_inner = abs(r - 0.42) < 0.075
            spoke = (abs(math.sin(3.0 * ang)) < 0.14) and (0.20 < r < 0.82)
            core_dot = r < 0.18
            if not (on_outer or on_inner or spoke or core_dot):
                continue
            if core_dot or (on_inner and r < 0.44):
                col, a = V_WHITE, 235.0
            elif on_outer:
                col, a = V_MAGENTA, 225.0
            else:
                col, a = V_VIOLET, 195.0
            arr[y, x] = (col[0], col[1], col[2], a)
    return arr.astype(np.uint8)


def paint_shock_ring(sz=32):
    """Sharp concentric radial impact shockwave ring for Giant Spear strike."""
    arr = np.zeros((sz, sz, 4), dtype=np.float32)
    c = (sz - 1) / 2.0
    for y in range(sz):
        for x in range(sz):
            dx = (x - c) / (sz * 0.48)
            dy = (y - c) / (sz * 0.48)
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            rays = 0.08 * math.cos(12.0 * ang)
            rr = r + rays
            if rr > 0.96 or r < 0.28:
                continue
            if 0.68 <= rr <= 0.80:
                col, a = V_CORE, 245.0
            elif 0.56 <= rr < 0.68:
                col, a = V_MAGENTA, 225.0
            elif 0.80 < rr <= 0.94:
                col, a = V_VOID, 185.0 * (1.0 - (rr - 0.80) / 0.16)
            else:
                col, a = V_VIOLET, 145.0 * ((r - 0.28) / 0.30)
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def paint_smoke_puff(sz=12):
    """Chunky solid-core Minecraft pixel smoke cloud with purple rim (no hollow hole, Day & Night legible!)."""
    arr = np.zeros((sz, sz, 4), dtype=np.uint8)
    # 3 overlapping blocky lobes forming a solid billowing cloud silhouette
    lobes = [(sz * 0.36, sz * 0.56, sz * 0.28), (sz * 0.52, sz * 0.42, sz * 0.34), (sz * 0.68, sz * 0.58, sz * 0.26)]
    for y in range(sz):
        for x in range(sz):
            dmin = min(math.hypot(x + 0.5 - cx, y + 0.5 - cy) / rad for cx, cy, rad in lobes)
            if dmin > 1.0:
                continue
            if dmin < 0.58:
                arr[y, x] = (0x24, 0x1A, 0x36, 240)  # Solid dark-violet abyssal smoke core
            elif dmin < 0.84:
                arr[y, x] = (0x4B, 0x26, 0x7A, 235)  # Deep royal-violet mid cloud
            else:
                arr[y, x] = (0x92, 0x4A, 0xE6, 215)  # Crisp bright violet rim (pops on Night AND Day!)
    return arr


def paint_solid_glow_beam(w=24, h=8):
    """X-cross glowing razor beam sprite."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for y in range(h):
        ny = abs((y + 0.5) / h - 0.5) * 2.0
        for x in range(w):
            nx = (x + 0.5) / w
            taper = math.sin(nx * math.pi) ** 0.55
            d = ny / max(0.15, taper)
            if d > 1.0:
                continue
            if d < 0.25:
                col = V_WHITE
                a = 255.0
            elif d < 0.55:
                col = V_CORE
                a = 240.0
            elif d < 0.85:
                col = V_MAGENTA
                a = 210.0 * taper
            else:
                col = V_VOID
                a = 150.0 * taper
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def _ribbon_faces_h(uv):
    return {"up": uv, "down": uv, "north": None, "south": None, "east": None, "west": None}


def _ribbon_faces_v_x(uv):
    return {"east": uv, "west": uv, "north": None, "south": None, "up": None, "down": None}


def _ribbon_faces_v_z(uv):
    return {"north": uv, "south": uv, "east": None, "west": None, "up": None, "down": None}


# ==============================================================================
# 1. ABYSSAL ENTITY (Lord of the Abyss / Spectral Dark-Stone Wraith)
# ==============================================================================
def build_abyssal_entity():
    atlas = AtlasPacker(128, 128)
    rng = np.random.default_rng(SEED + 1)

    def rgba(c, a=255):
        return (c[0], c[1], c[2], a)

    def stone_block(px, py, w, h):
        # Clean beveled MC dark-stone armor (matches revenant_spear, zero noisy deepslate speckles!)
        if py == 0:
            return rgba(STONE_HI if (px == w - 1 or (w >= 6 and px == w // 2)) else CHARCOAL)
        if py == h - 1:
            return rgba(SHADOW)
        if px == 0 and w > 2:
            return rgba(CHARCOAL if py < h - 2 else STONE)
        if px == w - 1 and w > 2:
            return rgba(SHADOW if py > 1 else STONE)
        # Subtle large 3x3 carved armor panel accents instead of busy pixel noise
        if w >= 8 and h >= 8 and (py == h // 2 or px == w // 2) and ((px + py) % 3 != 0):
            return rgba(SHADOW if py > h // 2 else CHARCOAL)
        if ((px // 3 + py // 2) % 5 == 0) and w >= 5 and h >= 5:
            return rgba(CHARCOAL)
        return rgba(STONE)

    def no_emit(px, py, w, h, col):
        return (0, 0, 0, 0)

    def full_emit(px, py, w, h, col):
        return col

    def chest_chevron(px, py, w, h):
        # Iconic Blueprint 01 high collar zigzag chevron band; full textured dark stone below (NO flat black box!)
        nx = (px + 0.5) / w
        ny = (py + 0.5) / h
        cx = abs(nx - 0.5) * 2.0
        zig = max(0.10, min(0.42, 0.16 + 0.24 * (1.0 - abs(cx - 0.45) * 1.45)))
        if ny < 0.56 and abs(ny - zig) < 0.085:
            return rgba(BRIGHT if abs(ny - zig) < 0.035 else LAVENDER)
        if ny < 0.62 and abs(ny - (zig + 0.11)) < 0.045:
            return rgba(DEEP_PUR)
        # Clean vertical armor seam + subtle shaded lower stone plate
        if abs(nx - 0.5) < 0.055 and ny > 0.42:
            return rgba(SHADOW)
        base = stone_block(px, py, w, h)
        if ny > 0.72:
            return rgba(lerp(base[:3], SHADOW, 0.28))
        return base

    def chest_emit(px, py, w, h, col):
        if col[:3] in (BRIGHT, LAVENDER, DEEP_PUR):
            return col
        return (0, 0, 0, 0)

    def fist_grad(px, py, w, h):
        ny = (py + 0.5) / h
        jag = 0.07 * math.sin(px * 1.9 + 0.5)
        t = ny + jag
        if t < 0.42:
            return stone_block(px, py, w, h)
        if t < 0.60:
            return rgba(lerp(STONE, DEEP_PUR, (t - 0.42) / 0.18))
        if t < 0.80:
            return rgba(DEEP_PUR if ((px + py) % 5 != 0) else LAVENDER)
        if t < 0.92:
            return rgba(LAVENDER if px % 3 != 0 else BRIGHT)
        return rgba(BRIGHT if (px + py) % 2 == 0 else LAVENDER)

    def fist_emit(px, py, w, h, col):
        lum = 0.299 * col[0] + 0.587 * col[1] + 0.114 * col[2]
        return col if lum >= 130 else (0, 0, 0, 0)

    def tail_wisp(px, py, w, h):
        # Spectral tattered lower torso with subtle violet rim so silhouette pops on BOTH dark & bright bgs!
        ny = (py + 0.5) / h
        col = lerp(CHARCOAL, DEEP_PUR, ny * 0.55)
        if ny < 0.24:
            return rgba(lerp(STONE, CHARCOAL, 0.35), 255)
        jag = 0.24 * math.sin(px * 2.1) + 0.10 * math.cos(px * 3.7)
        if ny > 0.86 + jag * 0.35:
            return (0, 0, 0, 0)
        if px in (0, w - 1) and ny > 0.38:
            col = lerp(DEEP_PUR, LAVENDER, 0.45)
        if ny > 0.60:
            col = lerp(DEEP_PUR, LAVENDER, 0.30 * (ny - 0.60) / 0.35)
            a = int(max(90, 225 * (1.0 - (ny - 0.60) / 0.38)))
            return rgba(col, a)
        return rgba(col, int(255 - (ny - 0.24) * 90))

    def eye_glow(px, py, w, h):
        # Rich Blueprint 01 lavender eyes with deep-purple frame so light_emission doesn't bleach white
        if px == 0 and py == 0:
            return rgba(BRIGHT)
        if px == w - 1 or py == h - 1:
            return rgba(DEEP_PUR)
        return rgba(LAVENDER)

    def spear_blade(px, py, w, h):
        nx = (px + 0.5) / w
        ny = (py + 0.5) / h
        if nx > 0.78 and ny < 0.85:
            return rgba(BRIGHT)
        if nx > 0.45:
            return rgba(lerp(LAVENDER, BRIGHT, 0.25))
        if nx > 0.18:
            return rgba(lerp(DEEP_PUR, LAVENDER, 0.35))
        return rgba(VOID_PUR)

    def shaft_grad_ent(px, py, w, h):
        ny = (py + 0.5) / h
        if ny < 0.38:
            return stone_block(px, py, w, h)
        if ny < 0.70:
            return rgba(lerp(STONE, DEEP_PUR, (ny - 0.38) / 0.32))
        return rgba(lerp(DEEP_PUR, LAVENDER, (ny - 0.70) / 0.30))

    def make_box_uvs(dx, dy, dz, fn, efn=None, key=None, front_override=None):
        out = {}
        dims = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        for f, (fw, fh) in dims.items():
            if f == "north" and front_override is not None:
                ffn, fefn, fkey = front_override
                out[f] = atlas.put_fn(fw, fh, ffn, fefn, reuse_key=fkey)
            else:
                out[f] = atlas.put_fn(fw, fh, fn, efn, reuse_key=key)
        return out

    elems = []
    # --- Groups / Hierarchy: root -> torso -> (head, arm_L, arm_R -> weapon_bone, tail_fade) ---
    g_root   = make_group("root", [0, 0, 0], 0)
    g_torso  = make_group("torso", [0, 26, 0], 1)
    g_head   = make_group("head", [0, 39, -1], 2)
    g_arm_l  = make_group("arm_L", [10, 35, 0], 3)
    g_arm_r  = make_group("arm_R", [-10, 35, 0], 4)
    g_weapon = make_group("weapon_bone", [-13.2, 15.5, -5.2], 5)
    g_tail   = make_group("tail_fade", [0, 22, 0], 6)

    # Head (facing -Z!) — boxy dark stone helm + square crests + wide-set glowing eyes
    e_head = make_cube("head_core", [-6, 39, -5.5], [6, 48, 4.1],
                       make_box_uvs(12, 9, 10, stone_block, no_emit, "ent_stone"))
    # Wide-set glowing pixel eyes protruding 0.35u forward (-Z) on north face (ZERO Z-fighting!)
    uv_eye = atlas.put_fn(2, 2, eye_glow, full_emit, reuse_key="ent_eye")
    e_eye_l = make_cube("eye_glow_l", [2.0, 41.2, -5.85], [4.4, 43.2, -5.52], {"north": uv_eye, "south": None, "east": uv_eye, "west": uv_eye, "up": uv_eye, "down": uv_eye}, light_emission=10)
    e_eye_r = make_cube("eye_glow_r", [-4.4, 41.2, -5.85], [-2.0, 43.2, -5.52], {"north": uv_eye, "south": None, "east": uv_eye, "west": uv_eye, "up": uv_eye, "down": uv_eye}, light_emission=10)
    # Square helm crests (layered flat armor slabs matching Blueprint 01 — NO curved horns!)
    e_crest_c = make_cube("head_crest_center", [-2.2, 47.6, -4.6], [2.2, 53.0, -0.4],
                          make_box_uvs(4, 5, 4, stone_block, no_emit, "ent_stone"), rotation=[-12, 0, 0], origin=[0, 48, -2.5])
    e_crest_back = make_cube("head_crest_back", [-4.5, 45.8, 1.5], [4.5, 50.8, 5.2],
                             make_box_uvs(9, 5, 4, stone_block, no_emit, "ent_stone"), rotation=[-20, 0, 0], origin=[0, 46, 2.5])
    e_crest_l = make_cube("head_crest_l", [5.5, 43.8, -2.0], [8.5, 49.5, 3.0],
                          make_box_uvs(3, 6, 5, stone_block, no_emit, "ent_stone"), rotation=[0, 0, -18], origin=[6.0, 45.0, 0.5])
    e_crest_r = make_cube("head_crest_r", [-8.5, 43.8, -2.0], [-5.5, 49.5, 3.0],
                          make_box_uvs(3, 6, 5, stone_block, no_emit, "ent_stone"), rotation=[0, 0, 18], origin=[-6.0, 45.0, 0.5])

    # Torso — broad hunched dark-stone chest + zigzag glowing chevron collar + stepped pauldrons
    # (light_emission=0 on mixed stone+chevron cube; selective glow lives in abyssal_entity_e.png!)
    e_chest = make_cube("torso_chest", [-9, 25, -5.0], [9, 39.2, 4.5],
                        make_box_uvs(18, 14, 10, stone_block, no_emit, "ent_stone",
                                     front_override=(chest_chevron, chest_emit, "ent_chest_front")))
    # Raised dark collar blocks framing head
    e_collar_l = make_cube("torso_collar_l", [5.0, 38.0, -3.5], [10.0, 41.2, 4.8],
                           make_box_uvs(5, 3, 8, stone_block, no_emit, "ent_stone"), rotation=[0, 0, -14], origin=[7.0, 38.5, 0.5])
    e_collar_r = make_cube("torso_collar_r", [-10.0, 38.0, -3.5], [-5.0, 41.2, 4.8],
                           make_box_uvs(5, 3, 8, stone_block, no_emit, "ent_stone"), rotation=[0, 0, 14], origin=[-7.0, 38.5, 0.5])
    # Broad back armor plate (non-coplanar, proud rear silhouette!)
    e_back = make_cube("torso_backplate", [-7.5, 27.5, 4.3], [7.5, 37.5, 6.5],
                       make_box_uvs(15, 10, 2, stone_block, no_emit, "ent_stone"))
    # Waist core overlapping chest cleanly
    e_waist = make_cube("torso_waist", [-6.0, 20.5, -3.8], [6.0, 25.5, 3.5],
                        make_box_uvs(12, 5, 7, stone_block, no_emit, "ent_stone"))

    # Massive chunky pauldrons + arms + 8x12x8 stone->lavender fists!
    e_pauld_l = make_cube("pauldron_l", [8.4, 32.5, -6.2], [17.2, 40.5, 5.8],
                          make_box_uvs(9, 8, 12, stone_block, no_emit, "ent_stone"), rotation=[0, 0, -12], origin=[10.5, 36.5, 0])
    e_pauld_r = make_cube("pauldron_r", [-17.2, 32.5, -6.2], [-8.4, 40.5, 5.8],
                          make_box_uvs(9, 8, 12, stone_block, no_emit, "ent_stone"), rotation=[0, 0, 12], origin=[-10.5, 36.5, 0])

    e_upper_l = make_cube("arm_upper_l", [9.6, 25.0, -4.0], [15.8, 34.0, 4.0],
                          make_box_uvs(6, 9, 8, stone_block, no_emit, "ent_stone"))
    e_fist_l = make_cube("fist_l_glow", [9.2, 13.0, -5.0], [17.2, 26.0, 4.8],
                         make_box_uvs(8, 13, 10, fist_grad, fist_emit, "ent_fist"))

    e_upper_r = make_cube("arm_upper_r", [-15.8, 25.0, -4.0], [-9.6, 34.0, 4.0],
                          make_box_uvs(6, 9, 8, stone_block, no_emit, "ent_stone"))
    e_fist_r = make_cube("fist_r_glow", [-17.2, 13.0, -5.0], [-9.2, 26.0, 4.8],
                         make_box_uvs(8, 13, 10, fist_grad, fist_emit, "ent_fist"))

    # Floating spectral lower torso (NO legs! alpha-cutout tattered wisps!)
    uv_tail = atlas.put_fn(8, 12, tail_wisp, no_emit, reuse_key="ent_tail")
    e_tail_core = make_cube("tail_core", [-4.5, 11.0, -2.8], [4.5, 21.5, 2.5],
                            {"north": uv_tail, "south": uv_tail, "east": uv_tail, "west": uv_tail, "up": None, "down": None})
    e_tail_wisp_l = make_cube("tail_wisp_l", [1.5, 6.0, -1.8], [5.5, 17.5, 1.5],
                              {"north": uv_tail, "south": uv_tail, "east": None, "west": None, "up": None, "down": None}, rotation=[0, 0, 8], origin=[3.5, 17.0, 0])
    e_tail_wisp_r = make_cube("tail_wisp_r", [-5.5, 6.0, -1.8], [-1.5, 17.5, 1.5],
                              {"north": uv_tail, "south": uv_tail, "east": None, "west": None, "up": None, "down": None}, rotation=[0, 0, -8], origin=[-3.5, 17.0, 0])
    e_tail_tip = make_cube("tail_tip_center", [-2.5, 2.0, -0.3], [2.5, 12.5, 0.3],
                           {"north": uv_tail, "south": uv_tail, "east": None, "west": None, "up": None, "down": None})

    # Built-in Abyssal Spear (EXACT 4-branched winged Revenant Spear silhouette, mounted at lower knuckles y=15.5!)
    # Generous >=0.2u Y offsets eliminate ALL coplanar & near-parallel Z-fighting faces!
    sx_c, sy_c = -13.2, 15.5
    sp_stone = make_box_uvs(2, 12, 2, stone_block, no_emit, "ent_stone")
    sp_shaft_uv = make_box_uvs(2, 16, 2, shaft_grad_ent, no_emit, "ent_sp_shaft")
    sp_blade = make_box_uvs(4, 18, 2, spear_blade, fist_emit, "ent_spblade")
    e_sp_shaft = make_cube("spear_shaft", [sx_c - 0.9, sy_c - 0.9, -18.9], [sx_c + 0.9, sy_c + 0.9, 10.6], sp_shaft_uv)
    e_sp_grip_f = make_cube("spear_grip_front", [sx_c - 1.35, sy_c - 1.35, -6.5], [sx_c + 1.35, sy_c + 1.35, -4.8], sp_stone)
    e_sp_grip_b = make_cube("spear_grip_back", [sx_c - 1.35, sy_c - 1.35, 4.6], [sx_c + 1.35, sy_c + 1.35, 6.2], sp_stone)
    e_sp_pommel_gem = make_cube("spear_pommel_gem_glow", [sx_c - 1.0, sy_c - 0.65, 10.2], [sx_c + 1.0, sy_c + 0.65, 12.2], sp_blade, rotation=[0, 45, 0], origin=[sx_c, sy_c, 11.2], light_emission=12)
    e_sp_pommel_bl = make_cube("spear_pommel_bl", [sx_c + 0.5, sy_c - 1.15, 9.6], [sx_c + 1.6, sy_c + 1.15, 11.8], sp_stone, rotation=[0, -45, 0], origin=[sx_c + 1.0, sy_c, 10.5])
    e_sp_pommel_br = make_cube("spear_pommel_br", [sx_c - 1.6, sy_c - 0.85, 9.6], [sx_c - 0.5, sy_c + 0.85, 11.8], sp_stone, rotation=[0, 45, 0], origin=[sx_c - 1.0, sy_c, 10.5])
    e_sp_guard_col = make_cube("spear_guard_collar", [sx_c - 2.0, sy_c - 1.2, -18.5], [sx_c + 2.0, sy_c + 1.2, -16.6], sp_stone)
    e_sp_guard = make_cube("spear_guard", [sx_c - 3.0, sy_c - 1.35, -21.2], [sx_c + 3.0, sy_c + 1.35, -18.2], sp_stone)
    e_sp_jewel = make_cube("spear_core_jewel_glow", [sx_c - 1.15, sy_c - 1.6, -20.8], [sx_c + 1.15, sy_c + 1.6, -18.5], sp_blade, rotation=[0, 45, 0], origin=[sx_c, sy_c, -19.65], light_emission=12)
    # 4-branched stepped wings & lower barbs matching revenant_spear!
    sp_wing_parts = []
    for sname, sgn in (("l", 1.0), ("r", -1.0)):
        def wx(a, b):
            return (sx_c + a, sx_c + b) if sgn > 0 else (sx_c - b, sx_c - a)
        ax0, ax1 = wx(2.0, 4.8)
        sp_wing_parts.append(make_cube(f"spear_wing_root_{sname}", [ax0, sy_c - 1.0, -21.4], [ax1, sy_c + 1.0, -19.4], sp_stone, rotation=[0, -45 * sgn, 0], origin=[sx_c + 2.4 * sgn, sy_c, -20.0]))
        bx0, bx1 = wx(3.6, 5.4)
        sp_wing_parts.append(make_cube(f"spear_wing_mid_{sname}_glow", [bx0, sy_c - 0.72, -25.4], [bx1, sy_c + 0.72, -20.8], sp_blade, rotation=[0, -22.5 * sgn, 0], origin=[sx_c + 4.4 * sgn, sy_c, -22.4]))
        cx0, cx1 = wx(4.1, 5.6)
        sp_wing_parts.append(make_cube(f"spear_wing_tip_{sname}_glow", [cx0, sy_c - 0.48, -26.8], [cx1, sy_c + 0.48, -23.6], sp_blade, rotation=[0, 22.5 * sgn, 0], origin=[sx_c + 4.9 * sgn, sy_c, -24.8]))
        dx0, dx1 = wx(1.8, 3.8)
        sp_wing_parts.append(make_cube(f"spear_barb_{sname}", [dx0, sy_c - 0.78, -17.6], [dx1, sy_c + 0.78, -15.6], sp_stone, rotation=[0, 45 * sgn, 0], origin=[sx_c + 2.2 * sgn, sy_c, -17.2]))
        ex0, ex1 = wx(2.6, 3.9)
        sp_wing_parts.append(make_cube(f"spear_barb_tip_{sname}_glow", [ex0, sy_c - 0.50, -16.0], [ex1, sy_c + 0.50, -14.0], sp_blade, rotation=[0, -22.5 * sgn, 0], origin=[sx_c + 3.1 * sgn, sy_c, -15.5]))
    # Sleek faceted spear blade + raised dark stone spine + EXACT centered diamond tip!
    e_sp_blade = make_cube("spear_blade_glow", [sx_c - 2.3, sy_c - 0.70, -36.5], [sx_c + 2.3, sy_c + 0.70, -20.8], sp_blade)
    e_sp_spine = make_cube("spear_spine", [sx_c - 0.65, sy_c - 1.15, -37.0], [sx_c + 0.65, sy_c + 1.15, -20.6], sp_stone)
    e_sp_tip_l = make_cube("spear_tip_taper", [sx_c - 1.8, sy_c - 0.54, -38.8], [sx_c + 1.8, sy_c + 0.54, -36.2], sp_blade)
    e_sp_tip = make_cube("spear_tip_glow", [sx_c - 1.55, sy_c - 0.36, -40.85], [sx_c + 1.55, sy_c + 0.36, -37.75], sp_blade, rotation=[0, 45, 0], origin=[sx_c, sy_c, -39.3])

    sp_all = [e_sp_shaft, e_sp_grip_f, e_sp_grip_b, e_sp_pommel_gem, e_sp_pommel_bl, e_sp_pommel_br, e_sp_guard_col, e_sp_guard, e_sp_jewel] + sp_wing_parts + [e_sp_blade, e_sp_spine, e_sp_tip_l, e_sp_tip]

    elems = [
        e_head, e_eye_l, e_eye_r, e_crest_c, e_crest_back, e_crest_l, e_crest_r,
        e_chest, e_collar_l, e_collar_r, e_back, e_waist,
        e_pauld_l, e_pauld_r, e_upper_l, e_fist_l, e_upper_r, e_fist_r,
        e_tail_core, e_tail_wisp_l, e_tail_wisp_r, e_tail_tip,
    ] + sp_all
    groups = [g_root, g_torso, g_head, g_arm_l, g_arm_r, g_weapon, g_tail]
    outliner = [{
        "uuid": g_root["uuid"],
        "isOpen": True,
        "children": [{
            "uuid": g_torso["uuid"],
            "isOpen": True,
            "children": [
                e_chest["uuid"], e_collar_l["uuid"], e_collar_r["uuid"], e_back["uuid"], e_waist["uuid"],
                {"uuid": g_head["uuid"], "isOpen": True, "children": [
                    e_head["uuid"], e_eye_l["uuid"], e_eye_r["uuid"],
                    e_crest_c["uuid"], e_crest_back["uuid"], e_crest_l["uuid"], e_crest_r["uuid"],
                ]},
                {"uuid": g_arm_l["uuid"], "isOpen": True, "children": [e_pauld_l["uuid"], e_upper_l["uuid"], e_fist_l["uuid"]]},
                {"uuid": g_arm_r["uuid"], "isOpen": True, "children": [
                    e_pauld_r["uuid"], e_upper_r["uuid"], e_fist_r["uuid"],
                    {"uuid": g_weapon["uuid"], "isOpen": True, "children": [e["uuid"] for e in sp_all]},
                ]},
                {"uuid": g_tail["uuid"], "isOpen": True, "children": [
                    e_tail_core["uuid"], e_tail_wisp_l["uuid"], e_tail_wisp_r["uuid"], e_tail_tip["uuid"],
                ]},
            ],
        }],
    }]

    # --- Animations (20 TPS snapped!) ---
    def hide_weapon(dur):
        return (g_weapon["name"], [kf("scale", 0.0, 0, 0, 0, "step"), kf("scale", dur, 0, 0, 0, "step")])

    def show_weapon(dur):
        return (g_weapon["name"], [kf("scale", 0.0, 1, 1, 1, "step"), kf("scale", dur, 1, 1, 1, "step")])

    anims = [
        # Seamless 2.0s (40t) floating idle loop
        make_anim("idle", 2.0, "loop", {
            g_torso["uuid"]: (g_torso["name"], [
                kf("position", 0.0, 0, 0, 0, "catmullrom"),
                kf("position", 1.0, 0, 3.0, 0, "catmullrom"),
                kf("position", 2.0, 0, 0, 0, "catmullrom"),
                kf("rotation", 0.0, 0, 0, 0, "catmullrom"),
                kf("rotation", 1.0, -3, 0, 0, "catmullrom"),
                kf("rotation", 2.0, 0, 0, 0, "catmullrom"),
            ]),
            g_arm_l["uuid"]: (g_arm_l["name"], [
                kf("rotation", 0.0, 5, 0, -6, "catmullrom"),
                kf("rotation", 1.0, -6, 0, -11, "catmullrom"),
                kf("rotation", 2.0, 5, 0, -6, "catmullrom"),
            ]),
            g_arm_r["uuid"]: (g_arm_r["name"], [
                kf("rotation", 0.0, 5, 0, 6, "catmullrom"),
                kf("rotation", 1.0, -6, 0, 11, "catmullrom"),
                kf("rotation", 2.0, 5, 0, 6, "catmullrom"),
            ]),
            g_tail["uuid"]: (g_tail["name"], [
                kf("rotation", 0.0, -8, 0, 0, "catmullrom"),
                kf("rotation", 1.0, -18, 0, 0, "catmullrom"),
                kf("rotation", 2.0, -8, 0, 0, "catmullrom"),
            ]),
            g_weapon["uuid"]: hide_weapon(2.0),
        }),
        # 0.30s spawn materialize
        make_anim("spawn", 0.3, "once", {
            g_root["uuid"]: (g_root["name"], [
                kf("scale", 0.0, 0.05, 0.05, 0.05, "catmullrom"),
                kf("scale", 0.2, 1.08, 1.08, 1.08, "catmullrom"),
                kf("scale", 0.3, 1.0, 1.0, 1.0, "linear"),
            ]),
            g_weapon["uuid"]: hide_weapon(0.3),
        }),
        # Shadow Slash 3rd-hit Finisher (0.60s / 12t — real windup -> horizontal cleave -> follow-through!)
        # Note: spear faces -Z at arm_R rot.x=0°; +X pitches -Z UP, so keep rot.x near 0-18° and sweep rot.y!
        make_anim("slash_finisher", 0.6, "once", {
            g_root["uuid"]: (g_root["name"], [
                kf("scale", 0.0, 0.35, 0.35, 0.35, "linear"),
                kf("scale", 0.05, 1.0, 1.0, 1.0, "linear"),
                kf("scale", 0.45, 1.0, 1.0, 1.0, "linear"),
                kf("scale", 0.6, 0.05, 0.05, 0.05, "linear"),
                kf("position", 0.0, 0, 0, 12, "linear"),
                kf("position", 0.15, 0, 1, 4, "catmullrom"),
                kf("position", 0.25, 0, 2, -26, "catmullrom"),
                kf("position", 0.45, 0, 3, -34, "linear"),
                kf("position", 0.6, 0, 4, -38, "linear"),
            ]),
            g_torso["uuid"]: (g_torso["name"], [
                kf("rotation", 0.0, -6, -42, 0, "catmullrom"),
                kf("rotation", 0.10, -8, -52, -4, "catmullrom"),
                kf("rotation", 0.20, 10, 28, 4, "linear"),
                kf("rotation", 0.35, 14, 58, 6, "catmullrom"),
                kf("rotation", 0.60, 8, 64, 0, "linear"),
            ]),
            g_arm_r["uuid"]: (g_arm_r["name"], [
                kf("rotation", 0.0, 18, -56, 22, "catmullrom"),
                kf("rotation", 0.10, 24, -68, 28, "catmullrom"),
                kf("rotation", 0.20, 6, 18, -12, "linear"),
                kf("rotation", 0.35, -4, 62, -22, "catmullrom"),
                kf("rotation", 0.60, -8, 68, -16, "linear"),
            ]),
            g_arm_l["uuid"]: (g_arm_l["name"], [
                kf("rotation", 0.0, 25, 18, -18, "linear"),
                kf("rotation", 0.20, -18, -12, -26, "catmullrom"),
                kf("rotation", 0.60, -24, -18, -20, "linear"),
            ]),
            g_weapon["uuid"]: show_weapon(0.6),
        }),
        # Dark Rush (0.85s / 17t, bare-fist surge forward -Z matching Blueprint 02 with alternating ram punches!)
        make_anim("dark_rush", 0.85, "once", {
            g_root["uuid"]: (g_root["name"], [
                kf("scale", 0.0, 0.30, 0.30, 0.30, "linear"),
                kf("scale", 0.10, 1.08, 1.08, 1.08, "linear"),
                kf("scale", 0.65, 1.05, 1.05, 1.05, "linear"),
                kf("scale", 0.85, 0.05, 0.05, 0.05, "linear"),
                kf("position", 0.0, 0, 2, 12, "linear"),
                kf("position", 0.15, 0, 0, -14, "linear"),
                kf("position", 0.35, 0, 2, -56, "catmullrom"),
                kf("position", 0.55, 0, -1, -108, "catmullrom"),
                kf("position", 0.85, 0, 5, -148, "linear"),
            ]),
            g_torso["uuid"]: (g_torso["name"], [
                kf("rotation", 0.0, 6, -12, 0, "linear"),
                kf("rotation", 0.15, 20, 16, 0, "catmullrom"),
                kf("rotation", 0.35, 26, -18, 0, "catmullrom"),
                kf("rotation", 0.55, 24, 18, 0, "catmullrom"),
                kf("rotation", 0.72, 16, 0, 0, "catmullrom"),
                kf("rotation", 0.85, 6, 0, 0, "linear"),
            ]),
            g_arm_l["uuid"]: (g_arm_l["name"], [
                kf("rotation", 0.0, 20, 0, -18, "linear"),
                kf("rotation", 0.15, 42, 8, -14, "catmullrom"),
                kf("rotation", 0.35, 86, 18, -12, "catmullrom"),
                kf("rotation", 0.55, 36, -6, -24, "catmullrom"),
                kf("rotation", 0.72, 72, 10, -18, "linear"),
                kf("rotation", 0.85, 35, 0, -26, "linear"),
            ]),
            g_arm_r["uuid"]: (g_arm_r["name"], [
                kf("rotation", 0.0, 24, 0, 18, "linear"),
                kf("rotation", 0.15, 88, -16, 12, "catmullrom"),
                kf("rotation", 0.35, 38, 6, 24, "catmullrom"),
                kf("rotation", 0.55, 84, -18, 12, "catmullrom"),
                kf("rotation", 0.72, 62, -10, 18, "linear"),
                kf("rotation", 0.85, 32, 0, 26, "linear"),
            ]),
            g_tail["uuid"]: (g_tail["name"], [
                kf("rotation", 0.0, -22, 0, 0, "linear"),
                kf("rotation", 0.35, -52, -10, 0, "catmullrom"),
                kf("rotation", 0.60, -44, 10, 0, "catmullrom"),
                kf("rotation", 0.85, -30, 0, 0, "linear"),
            ]),
            g_weapon["uuid"]: hide_weapon(0.85),
        }),
        # Shadow Blade (1.0s / 20t, rapid 5 diagonal spear slashes @ 0.15, 0.30, 0.45, 0.60, 0.75s!)
        make_anim("shadow_blade", 1.0, "once", {
            g_root["uuid"]: (g_root["name"], [
                kf("scale", 0.0, 0.25, 0.25, 0.25, "linear"),
                kf("scale", 0.08, 1.0, 1.0, 1.0, "linear"),
                kf("scale", 0.82, 1.0, 1.0, 1.0, "linear"),
                kf("scale", 1.0, 0.05, 0.05, 0.05, "linear"),
            ]),
            g_torso["uuid"]: (g_torso["name"], [
                kf("rotation", 0.0, 4, -22, 0, "linear"),
                kf("rotation", 0.15, 10, 28, 4, "catmullrom"),
                kf("rotation", 0.30, 8, -28, -4, "catmullrom"),
                kf("rotation", 0.45, 12, 32, 6, "catmullrom"),
                kf("rotation", 0.60, 6, -30, -5, "catmullrom"),
                kf("rotation", 0.75, 14, 36, 4, "catmullrom"),
                kf("rotation", 1.0, 2, 0, 0, "linear"),
            ]),
            g_arm_r["uuid"]: (g_arm_r["name"], [
                kf("rotation", 0.0, 18, -48, 24, "linear"),
                kf("rotation", 0.15, -8, 52, -26, "linear"),
                kf("rotation", 0.30, 22, -56, 30, "linear"),
                kf("rotation", 0.45, -12, 58, -22, "linear"),
                kf("rotation", 0.60, 24, -52, 28, "linear"),
                kf("rotation", 0.75, -6, 62, -32, "linear"),
                kf("rotation", 1.0, 10, 0, 8, "linear"),
            ]),
            g_arm_l["uuid"]: (g_arm_l["name"], [
                kf("rotation", 0.0, 20, 0, -18, "linear"),
                kf("rotation", 0.30, -12, 0, -28, "catmullrom"),
                kf("rotation", 0.60, 18, 0, -22, "catmullrom"),
                kf("rotation", 1.0, 8, 0, -14, "linear"),
            ]),
            g_weapon["uuid"]: show_weapon(1.0),
        }),
        # Abyss Cataclysm (2.4s / 48t — Lord rises overhead, hurls spear @ 0.45s, alive hovering command follow-through!)
        make_anim("cataclysm_throw", 2.4, "once", {
            g_root["uuid"]: (g_root["name"], [
                kf("scale", 0.0, 0.20, 0.20, 0.20, "linear"),
                kf("scale", 0.18, 1.32, 1.32, 1.32, "catmullrom"),
                kf("scale", 1.95, 1.32, 1.32, 1.32, "linear"),
                kf("scale", 2.4, 0.05, 0.05, 0.05, "linear"),
                kf("position", 0.0, 0, 22, 32, "catmullrom"),
                kf("position", 0.35, 0, 52, 38, "catmullrom"),
                kf("position", 0.85, 0, 48, 34, "catmullrom"),
                kf("position", 1.40, 0, 58, 36, "catmullrom"),
                kf("position", 1.95, 0, 52, 38, "catmullrom"),
                kf("position", 2.4, 0, 68, 44, "linear"),
            ]),
            g_torso["uuid"]: (g_torso["name"], [
                kf("rotation", 0.0, -8, -12, 0, "linear"),
                kf("rotation", 0.35, -24, -18, 0, "catmullrom"),
                kf("rotation", 0.50, 32, 14, 0, "linear"),
                kf("rotation", 0.85, 16, 4, 0, "catmullrom"),
                kf("rotation", 1.40, -6, 0, 0, "catmullrom"),
                kf("rotation", 1.95, 10, 0, 0, "catmullrom"),
                kf("rotation", 2.4, 4, 0, 0, "linear"),
            ]),
            g_arm_r["uuid"]: (g_arm_r["name"], [
                kf("rotation", 0.0, 56, -8, 18, "linear"),
                kf("rotation", 0.35, 76, -14, 14, "catmullrom"),
                kf("rotation", 0.50, -24, 10, -8, "linear"),
                kf("rotation", 0.85, 18, 6, 12, "catmullrom"),
                kf("rotation", 1.40, 58, 0, 26, "catmullrom"),
                kf("rotation", 1.95, 34, 0, 22, "catmullrom"),
                kf("rotation", 2.4, 18, 0, 18, "linear"),
            ]),
            g_arm_l["uuid"]: (g_arm_l["name"], [
                kf("rotation", 0.0, 32, 0, -22, "linear"),
                kf("rotation", 0.35, 62, 0, -32, "catmullrom"),
                kf("rotation", 0.55, 12, 0, -26, "catmullrom"),
                kf("rotation", 1.40, 58, 0, -28, "catmullrom"),
                kf("rotation", 1.95, 30, 0, -22, "catmullrom"),
                kf("rotation", 2.4, 18, 0, -18, "linear"),
            ]),
            # Hide hand spear after release @ 0.45s (giant_spear takes over!)
            g_weapon["uuid"]: (g_weapon["name"], [
                kf("scale", 0.0, 1.35, 1.35, 1.35, "step"),
                kf("scale", 0.45, 0, 0, 0, "step"),
                kf("scale", 2.4, 0, 0, 0, "step"),
            ]),
        }),
        # Death (1.2s / 24t)
        make_anim("death", 1.2, "hold", {
            g_root["uuid"]: (g_root["name"], [
                kf("scale", 0.0, 1, 1, 1, "linear"),
                kf("scale", 0.8, 0.85, 0.65, 0.85, "catmullrom"),
                kf("scale", 1.2, 0.05, 0.05, 0.05, "linear"),
                kf("position", 0.0, 0, 0, 0, "linear"),
                kf("position", 1.2, 0, -10, 0, "linear"),
            ]),
            g_torso["uuid"]: (g_torso["name"], [
                kf("rotation", 0.0, 0, 0, 0, "linear"),
                kf("rotation", 0.9, 42, 0, 0, "catmullrom"),
                kf("rotation", 1.2, 58, 0, 0, "linear"),
            ]),
            g_weapon["uuid"]: hide_weapon(1.2),
        }),
    ]
    return write_bbmodel("abyssal_entity", atlas, elems, groups, outliner, anims, 128, 128)


# ==============================================================================
# 2. VFX — SHADOW SLASH (Seamless 8-Segment ~170° Crescent Arc + 4-Point Stars)
# ==============================================================================
def build_vfx_shadow_slash():
    atlas = AtlasPacker(128, 128)
    full_arc = atlas.put_array(paint_continuous_ribbon(120, 16, fade_ends=True), emit_lum=145, reuse_key="slash_arc_full")
    echo_arc = atlas.put_array(paint_continuous_ribbon(96, 12, magenta_bias=0.45, fade_ends=True), emit_lum=150, reuse_key="slash_arc_echo")
    uv_star = atlas.put_array(paint_star_flare(16), emit_lum=160, reuse_key="star4")

    g_root = make_group("root", [0, 16, 0], 0)
    g_arc  = make_group("vfx_slash_arc_pivot", [0, 16, 0], 1)
    g_echo = make_group("vfx_slash_echo_pivot", [0, 16, 0], 2)
    g_star = make_group("vfx_stars", [0, 16, 0], 3)

    elems = []
    arc_uuids = []
    radius = 38.0
    n_seg = 8
    arc_span = 172.0
    seg_w = 17.6  # Generous overlap fuses adjacent continuous slices seamlessly!
    seg_depth = 14.5
    for i in range(n_seg):
        frac = (i + 0.5) / n_seg
        ang_deg = -arc_span * 0.5 + frac * arc_span
        ang_rad = math.radians(ang_deg)
        cx = math.sin(ang_rad) * radius
        cz = -math.cos(ang_rad) * radius
        y_off = 16.0 + (0.28 if i % 2 == 0 else -0.28)
        uv_slice = slice_uv_h(full_arc, i, n_seg)
        el = make_cube(
            f"vfx_seg_{i+1}_glow",
            [cx - seg_w * 0.5, y_off - 0.05, cz - seg_depth * 0.5],
            [cx + seg_w * 0.5, y_off + 0.05, cz + seg_depth * 0.5],
            _ribbon_faces_h(uv_slice),
            rotation=[0, -ang_deg, 0],
            origin=[cx, y_off, cz],
            light_emission=10,
        )
        elems.append(el)
        arc_uuids.append(el["uuid"])

    # Cross-tilted vertical inner echo ribbon so Front (-Z) & Back (+Z) read as a fierce curved crescent!
    echo_uuids = []
    e_rad = 33.5
    for i in range(n_seg):
        frac = (i + 0.5) / n_seg
        ang_deg = -156.0 * 0.5 + frac * 156.0
        ang_rad = math.radians(ang_deg)
        cx = math.sin(ang_rad) * e_rad
        cz = -math.cos(ang_rad) * e_rad
        y_off = 16.5 + (0.24 if i % 2 == 0 else -0.24)
        uv_slice = slice_uv_h(echo_arc, i, n_seg)
        el = make_cube(
            f"vfx_echo_{i+1}_glow",
            [cx - 7.8, y_off - 5.2, cz - 0.05],
            [cx + 7.8, y_off + 5.2, cz + 0.05],
            _ribbon_faces_v_z(uv_slice),
            rotation=[24.0, -ang_deg, 0],
            origin=[cx, y_off, cz],
            light_emission=10,
        )
        elems.append(el)
        echo_uuids.append(el["uuid"])

    star_uuids = []
    for i in range(6):
        ang_deg = -75.0 + i * 30.0
        ang_rad = math.radians(ang_deg)
        r = radius + (5.5 if i % 2 == 0 else -7.5)
        sx, sz = math.sin(ang_rad) * r, -math.cos(ang_rad) * r
        sy = 16.0 + (4.2 if i % 2 == 0 else -2.8)
        el = make_cube(
            f"vfx_star_{i+1}_glow",
            [sx - 3.4, sy - 3.4, sz - 0.05],
            [sx + 3.4, sy + 3.4, sz + 0.05],
            _ribbon_faces_v_z(uv_star),
            rotation=[0, -ang_deg, 45 if i % 2 else 0],
            origin=[sx, sy, sz],
            light_emission=14,
        )
        elems.append(el)
        star_uuids.append(el["uuid"])

    groups = [g_root, g_arc, g_echo, g_star]
    outliner = [{
        "uuid": g_root["uuid"],
        "isOpen": True,
        "children": [
            {"uuid": g_arc["uuid"], "isOpen": True, "children": arc_uuids},
            {"uuid": g_echo["uuid"], "isOpen": True, "children": echo_uuids},
            {"uuid": g_star["uuid"], "isOpen": True, "children": star_uuids},
        ],
    }]

    def make_slash_clip(name, length, y0, y1, tilt_z, tilt_x, peak_s):
        return make_anim(name, length, "once", {
            g_arc["uuid"]: (g_arc["name"], [
                kf("rotation", 0.0, tilt_x, y0, tilt_z, "linear"),
                kf("rotation", length * 0.25, tilt_x, y0 + (y1 - y0) * 0.38, tilt_z, "catmullrom"),
                kf("rotation", length * 0.65, tilt_x, y0 + (y1 - y0) * 0.80, tilt_z, "catmullrom"),
                kf("rotation", length, tilt_x, y1, tilt_z, "linear"),
                kf("scale", 0.0, 0.55, 0.90, 0.55, "linear"),
                kf("scale", 0.10, peak_s, 1.0, peak_s, "catmullrom"),
                kf("scale", length * 0.60, peak_s * 1.08, 0.95, peak_s * 1.08, "linear"),
                kf("scale", length * 0.85, peak_s * 1.12, 0.38, peak_s * 1.12, "linear"),
                kf("scale", length, peak_s * 1.15, 0.02, peak_s * 1.15, "linear"),
            ]),
            g_echo["uuid"]: (g_echo["name"], [
                kf("rotation", 0.0, tilt_x, y0, tilt_z, "linear"),
                kf("rotation", length * 0.25, tilt_x, y0 + (y1 - y0) * 0.38, tilt_z, "catmullrom"),
                kf("rotation", length * 0.65, tilt_x, y0 + (y1 - y0) * 0.80, tilt_z, "catmullrom"),
                kf("rotation", length, tilt_x, y1, tilt_z, "linear"),
                kf("scale", 0.0, 0.50, 0.80, 0.50, "linear"),
                kf("scale", 0.10, peak_s, 1.0, peak_s, "catmullrom"),
                kf("scale", length * 0.55, peak_s * 1.05, 0.90, peak_s * 1.05, "linear"),
                kf("scale", length * 0.85, peak_s * 1.08, 0.30, peak_s * 1.08, "linear"),
                kf("scale", length, peak_s * 1.10, 0.02, peak_s * 1.10, "linear"),
            ]),
            g_star["uuid"]: (g_star["name"], [
                kf("scale", 0.0, 0.02, 0.02, 0.02, "linear"),
                kf("scale", 0.15, peak_s * 1.15, peak_s * 1.15, peak_s * 1.15, "linear"),
                kf("scale", length * 0.85, peak_s * 0.70, peak_s * 0.70, peak_s * 0.70, "linear"),
                kf("scale", length, 0.02, 0.02, 0.02, "linear"),
                kf("rotation", 0.0, 0, y0 * 0.5, 0, "linear"),
                kf("rotation", length, 0, y1 * 0.85, 0, "linear"),
            ]),
        })

    anims = [
        make_slash_clip("slash_lr", 0.45, -85, 85, -10, 12, 1.05),
        make_slash_clip("slash_rl", 0.45, 85, -85, 12, -10, 1.05),
        make_slash_clip("slash_heavy", 0.60, -110, 110, -8, 16, 1.72),
    ]
    return write_bbmodel("revenant_vfx_shadow_slash", atlas, elems, groups, outliner, anims, 128, 128)


# ==============================================================================
# 3. VFX — DARK RUSH (6 Fanned Vertical Claw-Wave Ribbons + Solid Smoke Clouds)
# ==============================================================================
def build_vfx_dark_rush():
    atlas = AtlasPacker(128, 128)
    full_claw = atlas.put_array(paint_continuous_claw_v(14, 100), emit_lum=145, reuse_key="claw_rib_v")
    uv_smoke = atlas.put_array(paint_smoke_puff(12), emit_lum=None, reuse_key="dark_smoke")

    g_root = make_group("root", [0, 20, 0], 0)
    elems = []
    arc_groups = []
    children = []

    n_seg = 5
    for ci in range(6):
        x_pos = (ci - 2.5) * 7.2
        yaw_fan = (ci - 2.5) * 9.5
        g_c = make_group(f"vfx_arc_{ci+1}", [x_pos, 20, 0], 1 + (ci % 4))
        seg_uuids = []
        r = 26.0
        for si in range(n_seg):
            ang_deg = -64.0 + si * 32.0
            ang_rad = math.radians(ang_deg)
            cy = 20.0 + math.sin(ang_rad) * r
            cz = -math.cos(ang_rad) * r - (2.5 - abs(ci - 2.5)) * 1.4
            uv_slice = slice_uv_v(full_claw, (n_seg - 1 - si), n_seg)
            el = make_cube(
                f"vfx_claw_{ci+1}_s{si+1}_glow",
                [x_pos - 0.05, cy - 10.2, cz - 5.4],
                [x_pos + 0.05, cy + 10.2, cz + 5.4],
                _ribbon_faces_v_x(uv_slice),
                rotation=[ang_deg, yaw_fan, -4.0 + (ci - 2.5) * 1.8],
                origin=[x_pos, cy, cz],
                light_emission=10,
            )
            elems.append(el)
            seg_uuids.append(el["uuid"])
            el_z = make_cube(
                f"vfx_claw_{ci+1}_f{si+1}_glow",
                [x_pos - 1.35, cy - 10.0, cz - 0.05],
                [x_pos + 1.35, cy + 10.0, cz + 0.05],
                _ribbon_faces_v_z(uv_slice),
                rotation=[ang_deg, yaw_fan, -4.0 + (ci - 2.5) * 1.8],
                origin=[x_pos, cy, cz],
                light_emission=10,
            )
            elems.append(el_z)
            seg_uuids.append(el_z["uuid"])
        arc_groups.append(g_c)
        children.append({"uuid": g_c["uuid"], "isOpen": True, "children": seg_uuids})

    g_smoke = make_group("vfx_smoke", [0, 20, 6], 5)
    smoke_uuids = []
    for k in range(5):
        sx = (k - 2) * 6.8
        sy = 14.0 + (k % 3) * 5.2
        sz = 2.0 + k * 2.8
        el = make_cube(
            f"vfx_smoke_{k+1}",
            [sx - 7.5, sy - 7.5, sz - 0.05],
            [sx + 7.5, sy + 7.5, sz + 0.05],
            _ribbon_faces_v_z(uv_smoke),
            rotation=[0, (k * 18) - 36, 0],
            origin=[sx, sy, sz],
        )
        elems.append(el)
        smoke_uuids.append(el["uuid"])
    children.append({"uuid": g_smoke["uuid"], "isOpen": True, "children": smoke_uuids})

    groups = [g_root] + arc_groups + [g_smoke]
    outliner = [{"uuid": g_root["uuid"], "isOpen": True, "children": children}]

    tracks = {}
    for ci, gc in enumerate(arc_groups):
        lag = snap20(0.05 * (ci % 3))
        tracks[gc["uuid"]] = (gc["name"], [
            kf("scale", 0.0, 0.35, 0.55, 0.55, "linear"),
            kf("scale", snap20(0.10 + lag), 1.0, 1.15, 1.15, "catmullrom"),
            kf("scale", snap20(0.50 + lag), 1.0, 1.24, 1.24, "linear"),
            kf("scale", snap20(0.72 + lag), 0.72, 0.85, 0.25, "linear"),
            kf("scale", 0.85, 0.02, 0.02, 0.02, "linear"),
            kf("position", 0.0, 0, 0, 8, "linear"),
            kf("position", snap20(0.15 + lag), 0, 0, -24, "linear"),
            kf("position", snap20(0.55 + lag), 0, 0, -112, "linear"),
            kf("position", 0.85, 0, 0, -148, "linear"),
        ])
    tracks[g_smoke["uuid"]] = (g_smoke["name"], [
        kf("position", 0.0, 0, 0, 4, "linear"),
        kf("position", 0.85, 0, 8, -96, "linear"),
        kf("scale", 0.0, 0.35, 0.35, 0.35, "linear"),
        kf("scale", 0.30, 1.35, 1.35, 1.35, "linear"),
        kf("scale", 0.65, 1.05, 1.05, 1.05, "linear"),
        kf("scale", 0.85, 0.02, 0.02, 0.02, "linear"),
    ])

    anims = [make_anim("rush_wave", 0.85, "once", tracks)]
    return write_bbmodel("revenant_vfx_dark_rush", atlas, elems, groups, outliner, anims, 128, 128)


# ==============================================================================
# 4. VFX — SHADOW BLADE (Sweeping Crescent Arcs + Distinct /, \, /, \, X 5-Hit Pulses!)
# ==============================================================================
def build_vfx_shadow_blade():
    atlas = AtlasPacker(128, 128)
    full_arc = atlas.put_array(paint_continuous_ribbon(112, 12, magenta_bias=0.68, fade_ends=True), emit_lum=145, reuse_key="blade_arc_full")
    uv_beam = atlas.put_array(paint_solid_glow_beam(32, 9), emit_lum=145, reuse_key="x_beam")

    g_root = make_group("root", [0, 22, 0], 0)
    arc_defs = [
        ("vfx_ring_horiz", 0, 0, 14, 42.0),
        ("vfx_ring_diag_pos45", 0, 90, 42, 43.2),
        ("vfx_ring_diag_neg45", 0, 180, -38, 44.4),
        ("vfx_ring_vert", 24, 270, 0, 45.6),
    ]
    elems = []
    ring_groups = []
    children = []
    n_seg = 7
    arc_span = 168.0
    for r_idx, (rname, rx, ry, rz, rad) in enumerate(arc_defs):
        gr = make_group(rname, [0, 22, 0], 1 + r_idx)
        s_uuids = []
        for si in range(n_seg):
            frac = (si + 0.5) / n_seg
            ang_deg = -arc_span * 0.5 + frac * arc_span
            ang_rad = math.radians(ang_deg)
            cx = math.sin(ang_rad) * rad
            cz = -math.cos(ang_rad) * rad
            yo = 22.0 + (0.24 if si % 2 == 0 else -0.24)
            seg_w = rad * 0.48
            uv_slice = slice_uv_h(full_arc, si, n_seg)
            el = make_cube(
                f"{rname}_s{si+1}_glow",
                [cx - seg_w * 0.5, yo - 0.05, cz - 4.8],
                [cx + seg_w * 0.5, yo + 0.05, cz + 4.8],
                _ribbon_faces_h(uv_slice),
                rotation=[0, -ang_deg, 0],
                origin=[cx, yo, cz],
                light_emission=10,
            )
            elems.append(el)
            s_uuids.append(el["uuid"])
        ring_groups.append(gr)
        children.append({"uuid": gr["uuid"], "isOpen": True, "children": s_uuids})

    g_slash_a = make_group("vfx_x_slash_a", [0, 22, 0], 5)
    g_slash_b = make_group("vfx_x_slash_b", [0, 22, 0], 6)
    ba = make_cube("vfx_x_beam_a_glow", [-30, 17.6, -0.05], [30, 26.4, 0.05], _ribbon_faces_v_z(uv_beam), rotation=[0, 0, 42], origin=[0, 22, 0], light_emission=14)
    bb = make_cube("vfx_x_beam_b_glow", [-30, 17.6, -0.35], [30, 26.4, -0.25], _ribbon_faces_v_z(uv_beam), rotation=[0, 0, -42], origin=[0, 22, 0], light_emission=14)
    elems.extend([ba, bb])
    children.append({"uuid": g_slash_a["uuid"], "isOpen": True, "children": [ba["uuid"]]})
    children.append({"uuid": g_slash_b["uuid"], "isOpen": True, "children": [bb["uuid"]]})

    groups = [g_root] + ring_groups + [g_slash_a, g_slash_b]
    outliner = [{"uuid": g_root["uuid"], "isOpen": True, "children": children}]

    tracks = {
        ring_groups[0]["uuid"]: (ring_groups[0]["name"], [
            kf("rotation", 0.0, 0, -40, 14, "linear"),
            kf("rotation", 1.0, 0, 460, 14, "linear"),
            kf("scale", 0.0, 0.25, 1.0, 0.25, "linear"),
            kf("scale", 0.10, 1.04, 1.0, 1.04, "linear"),
            kf("scale", 0.80, 1.04, 1.0, 1.04, "linear"),
            kf("scale", 1.0, 1.08, 0.02, 1.08, "linear"),
        ]),
        ring_groups[1]["uuid"]: (ring_groups[1]["name"], [
            kf("rotation", 0.0, 12, 90, 42, "linear"),
            kf("rotation", 1.0, 12, -390, 42, "linear"),
            kf("scale", 0.0, 0.20, 1.0, 0.20, "linear"),
            kf("scale", 0.15, 1.0, 1.0, 1.0, "linear"),
            kf("scale", 0.80, 1.0, 1.0, 1.0, "linear"),
            kf("scale", 1.0, 1.05, 0.02, 1.05, "linear"),
        ]),
        ring_groups[2]["uuid"]: (ring_groups[2]["name"], [
            kf("rotation", 0.0, -10, 180, -38, "linear"),
            kf("rotation", 1.0, -10, 620, -38, "linear"),
            kf("scale", 0.0, 0.20, 1.0, 0.20, "linear"),
            kf("scale", 0.15, 1.0, 1.0, 1.0, "linear"),
            kf("scale", 0.82, 1.0, 1.0, 1.0, "linear"),
            kf("scale", 1.0, 1.05, 0.02, 1.05, "linear"),
        ]),
        ring_groups[3]["uuid"]: (ring_groups[3]["name"], [
            kf("rotation", 0.0, 28, 270, 0, "linear"),
            kf("rotation", 1.0, 28, -210, 0, "linear"),
            kf("scale", 0.0, 0.20, 1.0, 0.20, "linear"),
            kf("scale", 0.20, 1.0, 1.0, 1.0, "linear"),
            kf("scale", 0.82, 1.0, 1.0, 1.0, "linear"),
            kf("scale", 1.0, 1.05, 0.02, 1.05, "linear"),
        ]),
        g_slash_a["uuid"]: (g_slash_a["name"], [
            kf("scale", 0.0, 0.02, 0.02, 0.02, "step"),
            kf("scale", 0.15, 1.25, 1.25, 1.25, "step"), kf("scale", 0.22, 0.02, 0.02, 0.02, "step"),
            kf("scale", 0.45, 1.38, 1.38, 1.38, "step"), kf("scale", 0.52, 0.02, 0.02, 0.02, "step"),
            kf("scale", 0.75, 1.58, 1.58, 1.58, "step"), kf("scale", 0.88, 0.02, 0.02, 0.02, "linear"),
            kf("rotation", 0.15, 0, 0, 0, "step"),
            kf("rotation", 0.45, 0, 35, 12, "step"),
            kf("rotation", 0.75, 0, 0, 0, "step"),
        ]),
        g_slash_b["uuid"]: (g_slash_b["name"], [
            kf("scale", 0.0, 0.02, 0.02, 0.02, "step"),
            kf("scale", 0.30, 1.30, 1.30, 1.30, "step"), kf("scale", 0.37, 0.02, 0.02, 0.02, "step"),
            kf("scale", 0.60, 1.44, 1.44, 1.44, "step"), kf("scale", 0.67, 0.02, 0.02, 0.02, "step"),
            kf("scale", 0.75, 1.58, 1.58, 1.58, "step"), kf("scale", 0.88, 0.02, 0.02, 0.02, "linear"),
            kf("rotation", 0.30, 0, -25, 0, "step"),
            kf("rotation", 0.60, 0, 40, -10, "step"),
            kf("rotation", 0.75, 0, 0, 0, "step"),
        ]),
    }
    anims = [make_anim("vortex_5hit", 1.0, "once", tracks)]
    return write_bbmodel("revenant_vfx_shadow_blade", atlas, elems, groups, outliner, anims, 128, 128)


# ==============================================================================
# 5. VFX — ABYSS CATACLYSM DOME (6 Synced Arches = 6 Hex Crack-Rune Nodes + Telegraph)
# ==============================================================================
def build_vfx_cataclysm_dome():
    atlas = AtlasPacker(128, 128)
    full_arch = atlas.put_array(paint_continuous_claw_v(12, 95), emit_lum=145, reuse_key="dome_arch_v")
    uv_crack = atlas.put_array(paint_crack_ring(32), emit_lum=140, reuse_key="dome_crack_rune")
    uv_tele  = atlas.put_array(paint_shock_ring(32), emit_lum=145, reuse_key="dome_tele")
    uv_star  = atlas.put_array(paint_star_flare(16), emit_lum=155, reuse_key="dome_star")

    g_root = make_group("root", [0, 0, 0], 0)
    elems = []
    children = []
    groups = [g_root]

    # Subtle ground telegraph ring visible before eruption (0.0 -> 0.45s)
    g_tele = make_group("vfx_telegraph_ring", [0, 1.15, 0], 3)
    groups.append(g_tele)
    e_tele = make_cube("vfx_telegraph_plane_glow", [-50, 1.1, -50], [50, 1.2, 50], _ribbon_faces_h(uv_tele), light_emission=10)
    elems.append(e_tele)
    children.append({"uuid": g_tele["uuid"], "isOpen": True, "children": [e_tele["uuid"]]})

    # EXACT 6 meridian arches at yaw = 0, 60, 120, 180, 240, 300 — each landing cleanly inside its own ground crack-rune!
    g_dome = make_group("vfx_void_dome_ribbons", [0, 0, 0], 1)
    groups.append(g_dome)
    dome_children = []
    rad = 48.0
    n_seg = 5
    for mi in range(6):
        yaw = mi * 60.0
        g_m = make_group(f"vfx_meridian_{mi+1}", [0, 0, 0], 1 + (mi % 4))
        groups.append(g_m)
        m_uuids = []
        yr = math.radians(yaw)
        for si in range(n_seg):
            elev_deg = 10.0 + si * 18.0
            er = math.radians(elev_deg)
            hx = math.cos(er) * rad
            hy = math.sin(er) * rad + 2.2
            cx = math.sin(yr) * hx
            cz = -math.cos(yr) * hx
            uv_slice = slice_uv_v(full_arch, (n_seg - 1 - si), n_seg)
            # Outer facing ribbon
            el = make_cube(
                f"vfx_dome_m{mi+1}_s{si+1}_glow",
                [cx - 4.8, hy - 9.2, cz - 0.05],
                [cx + 4.8, hy + 9.2, cz + 0.05],
                _ribbon_faces_v_z(uv_slice),
                rotation=[elev_deg, -yaw, 0],
                origin=[cx, hy, cz],
                light_emission=10,
            )
            elems.append(el)
            m_uuids.append(el["uuid"])
            # Perpendicular inner fin so arch never vanishes paper-thin edge-on!
            el_p = make_cube(
                f"vfx_dome_m{mi+1}_p{si+1}_glow",
                [cx - 0.05, hy - 9.2, cz - 2.6],
                [cx + 0.05, hy + 9.2, cz + 2.6],
                _ribbon_faces_v_x(uv_slice),
                rotation=[elev_deg, -yaw, 0],
                origin=[cx, hy, cz],
                light_emission=10,
            )
            elems.append(el_p)
            m_uuids.append(el_p["uuid"])
        dome_children.append({"uuid": g_m["uuid"], "isOpen": True, "children": m_uuids})
    children.append({"uuid": g_dome["uuid"], "isOpen": True, "children": dome_children})

    # EXACT 6 ground hexagonal crack-rune nodes aligned directly at each arch foot (yaw = vi * 60.0, r = 48.0)!
    vortex_groups = []
    for vi in range(6):
        ang = vi * 60.0
        ar = math.radians(ang)
        vx = math.sin(ar) * rad
        vz = -math.cos(ar) * rad
        yv = 1.65 + (vi % 2) * 0.35
        gv = make_group(f"vfx_crack_node_{vi+1}", [vx, yv, vz], 4)
        groups.append(gv)
        vortex_groups.append((gv, vx, vz))
        el = make_cube(
            f"vfx_crack_{vi+1}_glow",
            [vx - 17.5, yv - 0.05, vz - 17.5],
            [vx + 17.5, yv + 0.05, vz + 17.5],
            _ribbon_faces_h(uv_crack),
            light_emission=10,
        )
        elems.append(el)
        children.append({"uuid": gv["uuid"], "isOpen": True, "children": [el["uuid"]]})

    g_stars = make_group("vfx_dome_stars", [0, 26, 0], 5)
    groups.append(g_stars)
    st_u = []
    for k in range(4):
        ang = k * 90.0 + 45.0
        ar = math.radians(ang)
        sx, sz = math.sin(ar) * 26.0, -math.cos(ar) * 26.0
        el = make_cube(
            f"vfx_dstar_{k+1}_glow",
            [sx - 4.0, 26.0, sz - 0.05],
            [sx + 4.0, 34.0, sz + 0.05],
            _ribbon_faces_v_z(uv_star),
            rotation=[0, -ang, 0], origin=[sx, 30.0, sz], light_emission=14,
        )
        elems.append(el)
        st_u.append(el["uuid"])
    children.append({"uuid": g_stars["uuid"], "isOpen": True, "children": st_u})

    outliner = [{"uuid": g_root["uuid"], "isOpen": True, "children": children}]

    tracks = {
        g_tele["uuid"]: (g_tele["name"], [
            kf("scale", 0.0, 0.15, 1.0, 0.15, "linear"),
            kf("scale", 0.30, 1.08, 1.0, 1.08, "catmullrom"),
            kf("scale", 0.50, 1.18, 1.0, 1.18, "linear"),
            kf("scale", 0.65, 0.02, 0.02, 0.02, "step"),
        ]),
        g_dome["uuid"]: (g_dome["name"], [
            kf("scale", 0.0, 0.12, 0.10, 0.12, "linear"),
            kf("scale", 0.25, 1.02, 1.04, 1.02, "catmullrom"),
            kf("scale", 0.55, 1.16, 1.18, 1.16, "linear"),
            # Expand outward + upward cleanly (NO flat umbrella squash!) before dissolving
            kf("scale", 0.85, 1.28, 1.26, 1.28, "catmullrom"),
            kf("scale", 1.10, 0.02, 0.02, 0.02, "linear"),
            kf("scale", 1.80, 0.02, 0.02, 0.02, "step"),
            kf("rotation", 0.0, 0, 0, 0, "linear"),
            kf("rotation", 1.10, 0, 60, 0, "linear"),
        ]),
        g_stars["uuid"]: (g_stars["name"], [
            kf("scale", 0.0, 0.02, 0.02, 0.02, "linear"),
            kf("scale", 0.30, 1.30, 1.30, 1.30, "linear"),
            kf("scale", 1.05, 0.02, 0.02, 0.02, "linear"),
            kf("rotation", 0.0, 0, 0, 0, "linear"),
            kf("rotation", 1.05, 0, 180, 0, "linear"),
        ]),
    }
    for vi, (gv, vx, vz) in enumerate(vortex_groups):
        lag = snap20(0.05 * (vi % 3))
        tracks[gv["uuid"]] = (gv["name"], [
            kf("scale", 0.0, 0.02, 0.02, 0.02, "step"),
            kf("scale", snap20(0.15 + lag), 0.72, 1.0, 0.72, "linear"),
            kf("scale", snap20(0.65 + lag), 1.08, 1.0, 1.08, "catmullrom"),
            kf("scale", snap20(1.30 + lag), 1.22, 1.0, 1.22, "linear"),
            kf("scale", 1.80, 0.02, 0.02, 0.02, "linear"),
            kf("rotation", 0.0, 0, 0, 0, "linear"),
            kf("rotation", 1.80, 0, 240 if vi % 2 == 0 else -240, 0, "linear"),
        ])

    anims = [make_anim("dome_erupt", 1.80, "once", tracks)]
    return write_bbmodel("revenant_vfx_cataclysm_dome", atlas, elems, groups, outliner, anims, 128, 128)


# ==============================================================================
# 6. VFX — GIANT SPEAR (Exact 2.5x Winged Revenant Spear + Impact Shock Ring!)
# ==============================================================================
def build_vfx_giant_spear():
    atlas = AtlasPacker(128, 128)
    uv_ring = atlas.put_array(paint_shock_ring(32), emit_lum=145, reuse_key="impact_shock_ring")

    def rgba(c, a=255):
        return (c[0], c[1], c[2], a)

    def stone_fn(px, py, w, h):
        # Clean beveled MC dark-stone armor matching revenant_spear (zero busy horizontal brick stripes!)
        if py == 0:
            return rgba(STONE_HI if px == w - 1 else CHARCOAL)
        if py == h - 1:
            return rgba(SHADOW)
        if px == w - 1 and w > 1:
            return rgba(CHARCOAL)
        if px == 0 and w > 1:
            return rgba(SHADOW if py > 1 else STONE)
        return rgba(STONE)

    def shaft_fn(px, py, w, h):
        # py=0 top (pommel: lavender) -> py=h-1 bottom (guard: dark stone)
        ny = (py + 0.5) / h
        if ny < 0.25:
            return rgba(lerp(LAVENDER, DEEP_PUR, ny / 0.25))
        if ny < 0.55:
            return rgba(lerp(DEEP_PUR, VOID_PUR, (ny - 0.25) / 0.30))
        if ny < 0.78:
            return rgba(lerp(VOID_PUR, STONE, (ny - 0.55) / 0.23))
        return stone_fn(px, py, w, h)

    def crystal_fn(px, py, w, h):
        nx = (px + 0.5) / w
        ny = (py + 0.5) / h
        if nx > 0.80 and ny < 0.85:
            return rgba(BRIGHT)
        if nx > 0.48:
            return rgba(lerp(LAVENDER, BRIGHT, 0.22))
        if nx > 0.20:
            return rgba(lerp(DEEP_PUR, LAVENDER, 0.38))
        return rgba(VOID_PUR)

    def no_em(px, py, w, h, c): return (0, 0, 0, 0)
    def cr_em(px, py, w, h, c): return c if (0.299*c[0]+0.587*c[1]+0.114*c[2]) >= 145 else (0, 0, 0, 0)

    def buv(dx, dy, dz, fn, efn, key):
        return {
            "north": atlas.put_fn(dx, dy, fn, efn, reuse_key=key),
            "south": atlas.put_fn(dx, dy, fn, efn, reuse_key=key),
            "east":  atlas.put_fn(dz, dy, fn, efn, reuse_key=key),
            "west":  atlas.put_fn(dz, dy, fn, efn, reuse_key=key),
            "up":    atlas.put_fn(dx, dz, fn, efn, reuse_key=key),
            "down":  atlas.put_fn(dx, dz, fn, efn, reuse_key=key),
        }

    g_root = make_group("root", [0, 0, 0], 0)
    g_spear = make_group("giant_spear", [0, 0, 0], 1)
    g_ring = make_group("vfx_shock_ring", [0, 1.4, 0], 2)

    st = buv(4, 16, 4, stone_fn, no_em, "gs_st")
    sh = buv(4, 24, 4, shaft_fn, no_em, "gs_sh")
    cr = buv(8, 28, 3, crystal_fn, cr_em, "gs_cr")

    # Exact slender long-hafted 2.3x clone of revenant_spear! Tip at (0,0,0), total height 108u!
    elems = [
        make_cube("gs_tip_glow", [-3.3, 1.0, -1.6], [3.3, 7.6, 1.6], cr, rotation=[0, 0, 45], origin=[0, 4.3, 0]),
        make_cube("gs_tip_mid_glow", [-3.6, 5.2, -1.35], [3.6, 11.4, 1.35], cr),
        make_cube("gs_blade_glow", [-4.5, 10.6, -1.75], [4.5, 39.5, 1.75], cr),
        make_cube("gs_spine", [-1.45, 9.8, -2.85], [1.45, 40.5, 2.85], st),
        make_cube("gs_blade_base", [-4.2, 38.0, -1.6], [4.2, 43.2, 1.6], cr),
        make_cube("gs_guard_core", [-6.0, 41.2, -3.5], [6.0, 48.8, 3.5], st),
        make_cube("gs_guard_collar", [-4.2, 48.2, -3.0], [4.2, 52.8, 3.0], st),
        make_cube("gs_core_jewel_glow", [-2.6, 42.4, -4.1], [2.6, 47.6, 4.1], cr, rotation=[0, 0, 45], origin=[0, 45.0, 0], light_emission=12),
    ]
    for sname, sgn in (("l", -1.0), ("r", 1.0)):
        def gx(a, b):
            return (a, b) if sgn > 0 else (-b, -a)
        ax0, ax1 = gx(3.7, 10.8)
        elems.append(make_cube(f"gs_wing_root_{sname}", [ax0, 43.2, -2.5], [ax1, 47.6, 2.5], st, rotation=[0, 0, -45 * sgn], origin=[5.0 * sgn, 45.4, 0]))
        bx0, bx1 = gx(7.8, 12.4)
        elems.append(make_cube(f"gs_wing_mid_{sname}_glow", [bx0, 32.8, -1.8], [bx1, 43.6, 1.8], cr, rotation=[0, 0, -22.5 * sgn], origin=[10.1 * sgn, 39.2, 0]))
        cx0, cx1 = gx(9.9, 14.3)
        elems.append(make_cube(f"gs_wing_brace_{sname}", [cx0, 38.0, -2.9], [cx1, 44.5, 2.9], st, rotation=[0, 0, -22.5 * sgn], origin=[10.1 * sgn, 39.2, 0]))
        tx0, tx1 = gx(10.1, 13.6)
        elems.append(make_cube(f"gs_wing_tip_{sname}_glow", [tx0, 28.6, -1.55], [tx1, 36.6, 1.55], cr, rotation=[0, 0, 22.5 * sgn], origin=[11.7 * sgn, 33.8, 0]))
        dx0, dx1 = gx(3.9, 9.2)
        elems.append(make_cube(f"gs_barb_{sname}", [dx0, 50.0, -2.4], [dx1, 55.6, 2.4], st, rotation=[0, 0, 45 * sgn], origin=[5.5 * sgn, 51.6, 0]))
        ex0, ex1 = gx(5.8, 9.2)
        elems.append(make_cube(f"gs_barb_tip_{sname}_glow", [ex0, 53.5, -1.7], [ex1, 58.6, 1.7], cr, rotation=[0, 0, -22.5 * sgn], origin=[7.4 * sgn, 55.2, 0]))
    elems.extend([
        make_cube("gs_shaft", [-1.9, 51.5, -1.9], [1.9, 97.5, 1.9], sh),
        make_cube("gs_grip_wrap", [-2.7, 70.0, -2.7], [2.7, 79.5, 2.7], st),
        make_cube("gs_shaft_ring", [-2.6, 86.5, -2.6], [2.6, 88.8, 2.6], st),
        make_cube("gs_pommel_collar", [-3.0, 96.5, -2.8], [3.0, 99.8, 2.8], st),
        make_cube("gs_pommel_bl", [-4.2, 98.8, -2.6], [-1.8, 104.0, 2.6], st, rotation=[0, 0, -45], origin=[-2.7, 101.4, 0]),
        make_cube("gs_pommel_br", [1.8, 98.8, -2.6], [4.2, 104.0, 2.6], st, rotation=[0, 0, 45], origin=[2.7, 101.4, 0]),
        make_cube("gs_pommel_glow", [-2.5, 99.9, -1.9], [2.5, 104.9, 1.9], cr, rotation=[0, 0, 45], origin=[0, 102.4, 0], light_emission=12),
    ])
    spear_uuids = [e["uuid"] for e in elems]
    e_ring = make_cube("vfx_shock_plane_glow", [-38, 1.35, -38], [38, 1.45, 38], _ribbon_faces_h(uv_ring), light_emission=0)
    elems.append(e_ring)

    groups = [g_root, g_spear, g_ring]
    outliner = [{
        "uuid": g_root["uuid"],
        "isOpen": True,
        "children": [
            {"uuid": g_spear["uuid"], "isOpen": True, "children": spear_uuids},
            {"uuid": g_ring["uuid"], "isOpen": True, "children": [e_ring["uuid"]]},
        ],
    }]

    # Continuous grounded shock ring (0.55..2.35s) fading cleanly WITH the spear at 2.40s -> NO dead gap, NO floating ring!
    anims = [
        make_anim("spear_throw", 2.4, "once", {
            g_spear["uuid"]: (g_spear["name"], [
                kf("position", 0.0, 0, 68, 42, "linear"),
                kf("position", 0.40, 0, 74, 46, "catmullrom"),
                kf("position", 0.55, 0, -2, 0, "linear"),
                kf("position", 1.90, 0, -2, 0, "linear"),
                kf("position", 2.40, 0, -2, 0, "linear"),
                kf("rotation", 0.0, -45, 0, 0, "linear"),
                kf("rotation", 0.40, -52, 0, 0, "linear"),
                kf("rotation", 0.55, -38, 0, 0, "linear"),
                kf("rotation", 2.40, -38, 0, 0, "linear"),
                kf("scale", 0.0, 0.25, 0.25, 0.25, "linear"),
                kf("scale", 0.20, 1.0, 1.0, 1.0, "catmullrom"),
                kf("scale", 1.95, 1.0, 1.0, 1.0, "linear"),
                kf("scale", 2.40, 0.02, 0.02, 0.02, "linear"),
            ]),
            g_ring["uuid"]: (g_ring["name"], [
                kf("scale", 0.0, 0.0, 0.0, 0.0, "step"),
                kf("scale", 0.50, 0.0, 0.0, 0.0, "step"),
                kf("scale", 0.55, 0.65, 1.0, 0.65, "linear"),
                kf("scale", 0.80, 2.35, 1.0, 2.35, "catmullrom"),
                kf("scale", 1.25, 2.75, 1.0, 2.75, "catmullrom"),
                kf("scale", 1.90, 1.85, 1.0, 1.85, "linear"),
                kf("scale", 2.40, 0.02, 0.02, 0.02, "linear"),
                kf("rotation", 0.55, 0, 0, 0, "linear"),
                kf("rotation", 2.40, 0, 240, 0, "linear"),
            ]),
        }),
    ]
    return write_bbmodel("revenant_vfx_giant_spear", atlas, elems, groups, outliner, anims, 128, 128)


def main():
    build_abyssal_entity()
    build_vfx_shadow_slash()
    build_vfx_dark_rush()
    build_vfx_shadow_blade()
    build_vfx_cataclysm_dome()
    build_vfx_giant_spear()
    print("All 6 BetterModel Generic .bbmodel files built successfully.")


if __name__ == "__main__":
    main()
