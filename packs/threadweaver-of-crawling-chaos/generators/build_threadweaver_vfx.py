#!/usr/bin/env python3
"""build_threadweaver_vfx.py — Phase 1 V3 BetterModel VFX & Entity Generator.

Builds ALL 9 animated BetterModel VFX models for The Threadweaver of Crawling Chaos
using verified in-game palettes from RESEARCH.md, 3-layer Anime Ink Contrast atlases
(256x256 / 512x512 RGBA + _e.png), pure-white <= 15-25%, ZERO sin*cos noise,
4-layer VFX anatomy (Core/Shell/Wake/Aftermath), Wave Cascade (1-3t),
Progressive Peel/Unfold (4-12t), seamless loops, and strict 20 TPS keyframe grids.

Models saved to models/ (with .png & _e.png) and copied to BetterModel/models/*.bbmodel:
  1. tw_vfx_thread_halo
  2. tw_vfx_sigil_scroll
  3. tw_vfx_crow_hex
  4. tw_vfx_eldritch_elixirs
  5. tw_vfx_doomspike
  6. tw_vfx_circle_wings
  7. tw_vfx_abyssal_crucible
  8. tw_vfx_spell_circle
  9. tw_vfx_outer_god
"""
import base64
import io
import json
import math
import shutil
import uuid as _uuid
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

PACK_DIR = Path(__file__).resolve().parents[1]
MODELS_DIR = PACK_DIR / "models"
BM_DIR = PACK_DIR / "BetterModel" / "models"
MODELS_DIR.mkdir(parents=True, exist_ok=True)
BM_DIR.mkdir(parents=True, exist_ok=True)


def uid():
    return str(_uuid.uuid4())


def hex_rgb(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def lerp_rgb(c0, c1, t):
    t = max(0.0, min(1.0, float(t)))
    return tuple(int(round(c0[i] + (c1[i] - c0[i]) * t)) for i in range(3))


def q20(t):
    """Snap timestamp strictly to 20 TPS (0.05s) grid."""
    return round(round(float(t) * 20.0) / 20.0, 2)


# ---------------------------------------------------------------------------
# Verified In-Game Color Palette (RESEARCH.md)
# ---------------------------------------------------------------------------
INK_VOID   = hex_rgb("#1d0d30")
INK_WINE   = hex_rgb("#490210")
INK_BRN    = hex_rgb("#5c3926")
INK_SLATE  = hex_rgb("#222933")

CRIM_DK    = hex_rgb("#5e0515")
CRIM_MID   = hex_rgb("#a30626")
CRIM_BRT   = hex_rgb("#c20835")
CRIM_HOT   = hex_rgb("#d7243a")
CRIM_EDGE  = hex_rgb("#de454f")
ROSE_SOFT  = hex_rgb("#de8b7f")
PINK_NEON  = hex_rgb("#fd4d83")
PINK_CORE  = hex_rgb("#ffb8c8")
PINK_FLOOR = hex_rgb("#c9828b")
PINK_FLR_L = hex_rgb("#eeb8b8")
PINK_FLR_D = hex_rgb("#893e51")
PURE_WHITE = (255, 250, 246)

GOLD_DK    = hex_rgb("#8a4231")
GOLD_MID   = hex_rgb("#ba886e")
GOLD_BRT   = hex_rgb("#ffd87b")
GOLD_CREAM = hex_rgb("#fdf0bc")

OFUDA_BG   = hex_rgb("#f2c1a2")
OFUDA_RIM  = hex_rgb("#c2754e")
OFUDA_INK  = hex_rgb("#9c4933")

ICE_DK     = hex_rgb("#5d9890")
ICE_MID    = hex_rgb("#88b8a9")
ICE_BRT    = hex_rgb("#bae8d6")
ICE_CORE   = hex_rgb("#ddf5e4")

FIRE_DK    = hex_rgb("#6e1f0e")
FIRE_MID   = hex_rgb("#943519")
FIRE_BRT   = hex_rgb("#ed7c2b")
FIRE_CORE  = hex_rgb("#ffd27d")

VOID_DK    = hex_rgb("#2b1540")
VOID_MID   = hex_rgb("#6a2278")
VOID_BRT   = hex_rgb("#b03c9c")
VOID_CORE  = hex_rgb("#f0b5e8")

PLUM_STONE = hex_rgb("#432327")
PLUM_DARK  = hex_rgb("#27181e")
PLUM_TRIM  = hex_rgb("#a87a7c")
INDIGO_CL  = hex_rgb("#40516e")
BONE_MASK  = hex_rgb("#d9beb6")
BONE_SH    = hex_rgb("#8b7079")
BONE_HI    = hex_rgb("#f2e4df")


# ---------------------------------------------------------------------------
# Atlas Packer & BBModel 5.0 Helpers
# ---------------------------------------------------------------------------
class VfxAtlas:
    def __init__(self, size=256):
        self.w = self.h = size
        self.img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        self._x = 2
        self._y = 2
        self._rh = 0

    def add(self, pil_or_arr, emit_lum=150, emit_mask=None, emit_red=None):
        if isinstance(pil_or_arr, Image.Image):
            arr = np.array(pil_or_arr.convert("RGBA"), dtype=np.uint8)
        else:
            arr = np.asarray(pil_or_arr, dtype=np.uint8)
        sh, sw = arr.shape[:2]
        if self._x + sw + 2 > self.w:
            self._x = 2
            self._y += self._rh + 2
            self._rh = 0
        if self._y + sh + 2 > self.h:
            raise RuntimeError(f"VfxAtlas ({self.w}x{self.h}) overflow placing {sw}x{sh} at ({self._x},{self._y})")
        x0, y0 = self._x, self._y
        self._x += sw + 2
        self._rh = max(self._rh, sh)
        self.img.paste(Image.fromarray(arr, "RGBA"), (x0, y0))
        em = np.zeros_like(arr)
        if emit_mask is not None:
            em[emit_mask] = arr[emit_mask]
        else:
            m = np.zeros((sh, sw), dtype=bool)
            if emit_lum is not None:
                lum = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]
                m |= (arr[:, :, 3] > 28) & (lum >= emit_lum)
            if emit_red is not None:
                m |= (arr[:, :, 3] > 80) & (arr[:, :, 0] >= emit_red)
            em[m] = arr[m]
        self.emit.paste(Image.fromarray(em, "RGBA"), (x0, y0))
        return [x0, y0, x0 + sw, y0 + sh]

    def solid(self, w, h, rgb, a=255, emit=False, border=None, hi_top=None, sh_bot=None):
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        arr[:, :, :3] = rgb
        arr[:, :, 3] = a
        if border is not None:
            arr[0, :, :3] = border
            arr[-1, :, :3] = border
            arr[:, 0, :3] = border
            arr[:, -1, :3] = border
        if hi_top is not None and h >= 2:
            arr[0, :, :3] = hi_top
        if sh_bot is not None and h >= 2:
            arr[-1, :, :3] = sh_bot
        return self.add(arr, emit_lum=(0 if emit else None))

    def save_pair(self, png_path: Path):
        self.img.save(png_path)
        self.emit.save(png_path.with_name(png_path.stem + "_e.png"))

    def png_b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")


def face_dict(uv, rot=0):
    if uv is None:
        return {"uv": [0, 0, 0, 0], "texture": None}
    d = {"uv": uv, "texture": 0}
    if rot:
        d["rotation"] = rot
    return d


def six_faces(uv_map=None, default_uv=None):
    uv_map = uv_map or {}
    return {f: face_dict(uv_map[f] if f in uv_map else default_uv)
            for f in ("north", "east", "south", "west", "up", "down")}


def cube(name, f, t, faces, origin=None, rotation=None, light_emission=None):
    el = {
        "name": name,
        "box_uv": False,
        "rescale": False,
        "locked": False,
        "type": "cube",
        "from": [round(float(v), 3) for v in f],
        "to": [round(float(v), 3) for v in t],
        "autouv": 0,
        "color": 0,
        "origin": [round(float(v), 3) for v in (origin if origin is not None else [(f[i] + t[i]) * 0.5 for i in range(3)])],
        "rotation": [round(float(v), 3) for v in (rotation if rotation is not None else [0, 0, 0])],
        "faces": faces,
        "uuid": uid(),
    }
    if light_emission is not None:
        el["light_emission"] = int(light_emission)
    return el


def plane_z(name, x0, y0, x1, y1, z, uv_f, uv_b=None, origin=None, rotation=None, emit=15):
    return cube(
        name, [x0, y0, z - 0.03], [x1, y1, z + 0.03],
        six_faces({"north": uv_f, "south": uv_b if uv_b is not None else uv_f}),
        origin=origin if origin is not None else [(x0 + x1) * 0.5, (y0 + y1) * 0.5, z],
        rotation=rotation, light_emission=emit,
    )


def plane_y(name, x0, z0, x1, z1, y, uv_t, uv_b=None, origin=None, rotation=None, emit=15):
    return cube(
        name, [x0, y - 0.03, z0], [x1, y + 0.03, z1],
        six_faces({"up": uv_t, "down": uv_b if uv_b is not None else uv_t}),
        origin=origin if origin is not None else [(x0 + x1) * 0.5, y, (z0 + z1) * 0.5],
        rotation=rotation, light_emission=emit,
    )


def plane_x(name, y0, z0, y1, z1, x, uv_e, uv_w=None, origin=None, rotation=None, emit=15):
    return cube(
        name, [x - 0.03, y0, z0], [x + 0.03, y1, z1],
        six_faces({"east": uv_e, "west": uv_w if uv_w is not None else uv_e}),
        origin=origin if origin is not None else [x, (y0 + y1) * 0.5, (z0 + z1) * 0.5],
        rotation=rotation, light_emission=emit,
    )


def kf(time_s, vec, interp="catmullrom"):
    return {
        "time": q20(time_s),
        "color": -1,
        "interpolation": interp,
        "data_points": [{"x": round(float(vec[0]), 3), "y": round(float(vec[1]), 3), "z": round(float(vec[2]), 3)}],
    }


def make_anim(name, length_s, loop_mode, bone_tracks, group_uuid_by_name):
    """bone_tracks: {bone_name: {'position': [...], 'rotation': [...], 'scale': [...]}}"""
    animators = {}
    for bname, chans in bone_tracks.items():
        if bname not in group_uuid_by_name:
            raise KeyError(f"Unknown bone '{bname}' in animation '{name}'")
        g_uid = group_uuid_by_name[bname]
        kfs = []
        for ch, pts in chans.items():
            for p in pts:
                item = dict(p)
                item["channel"] = ch
                item["uuid"] = uid()
                kfs.append(item)
        animators[g_uid] = {"name": bname, "type": "bone", "keyframes": kfs}
    return {
        "uuid": uid(),
        "name": name,
        "loop": loop_mode,  # "loop" | "once" | "hold"
        "override": False,
        "length": q20(length_s),
        "snapping": 20,
        "selected": False,
        "saved": False,
        "animators": animators,
    }


def save_vfx_bbmodel(name, atlas: VfxAtlas, elements, tree, anim_specs):
    groups = []
    g_map = {}

    def walk(nodes):
        out = []
        for n in nodes:
            if isinstance(n, str):
                out.append(n)
            else:
                g_uid = uid()
                groups.append({
                    "name": n["name"],
                    "origin": [round(float(v), 3) for v in n.get("origin", [0, 0, 0])],
                    "rotation": [round(float(v), 3) for v in n.get("rotation", [0, 0, 0])],
                    "color": n.get("color", 0),
                    "uuid": g_uid,
                    "export": True,
                    "mirror_uv": False,
                    "isOpen": True,
                    "locked": False,
                    "visibility": True,
                    "autouv": 0,
                })
                g_map[n["name"]] = g_uid
                out.append({"uuid": g_uid, "isOpen": True, "children": walk(n.get("children", []))})
        return out

    outliner = walk(tree)
    anims = [make_anim(an, ln, lp, tr, g_map) for an, ln, lp, tr in anim_specs]

    bb = {
        "meta": {
            "format_version": "5.0",
            "model_format": "free",
            "box_uv": False,
        },
        "name": name,
        "model_identifier": name,
        "visible_box": [2, 2, 0],
        "variable_placeholders": "",
        "resolution": {"width": atlas.w, "height": atlas.h},
        "elements": elements,
        "groups": groups,
        "outliner": outliner,
        "textures": [{
            "path": f"{name}.png",
            "name": f"{name}.png",
            "folder": "entity",
            "namespace": "threadweaver",
            "id": "0",
            "width": atlas.w,
            "height": atlas.h,
            "uv_width": atlas.w,
            "uv_height": atlas.h,
            "particle": False,
            "use_as_default": False,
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
            "relative_path": f"{name}.png",
            "source": "data:image/png;base64," + atlas.png_b64(),
        }],
        "animations": anims,
    }
    p_bb = MODELS_DIR / f"{name}.bbmodel"
    p_png = MODELS_DIR / f"{name}.png"
    p_bb.write_text(json.dumps(bb, indent=1), encoding="utf-8")
    atlas.save_pair(p_png)
    shutil.copy2(p_bb, BM_DIR / f"{name}.bbmodel")
    print(f"[OK] {name}.bbmodel ({len(elements)} cubes, {len(groups)} bones, {len(anims)} anims, {atlas.w}x{atlas.h})")


# ---------------------------------------------------------------------------
# Crisp Hand-Crafted Anime Ink-Contrast Sprite Painters (ZERO sin*cos noise!)
# ---------------------------------------------------------------------------
def paint_eye_orb(size=48, active=False):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    r_out = size // 2 - 2
    # Ink outer crescent spikes
    d.ellipse([c - r_out, c - r_out, c + r_out, c + r_out], fill=(*INK_WINE, 235))
    d.polygon([(c, 0), (c + 5, 10), (c - 5, 10)], fill=(*CRIM_DK, 240))
    d.polygon([(c, size - 1), (c + 5, size - 11), (c - 5, size - 11)], fill=(*CRIM_DK, 240))
    r_mid = r_out - 4
    d.ellipse([c - r_mid, c - r_mid, c + r_mid, c + r_mid],
              fill=(*(CRIM_HOT if active else CRIM_DK), 245))
    r_in = r_mid - 4
    d.ellipse([c - r_in, c - r_in, c + r_in, c + r_in],
              fill=(*(GOLD_BRT if active else INK_VOID), 255))
    if active:
        d.ellipse([c - 6, c - 9, c + 6, c + 9], fill=(*INK_VOID, 255))
        d.ellipse([c - 2, c - 5, c + 2, c + 1], fill=(*PURE_WHITE, 255))
    else:
        d.ellipse([c - 4, c - 4, c + 4, c + 4], fill=(*CRIM_MID, 200))
    return img


def paint_square_eye_glyph(size=48, active=False):
    """Iconic square eldritch eye: black square core, glowing orange-gold inner rim, bright crimson outer frame."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    rim_out = hex_rgb("#e81c3a") if not active else hex_rgb("#ff2e52")
    rim_in = hex_rgb("#ffaa33") if not active else hex_rgb("#ffe488")
    pupil = hex_rgb("#120618")
    # Outer dark wine aura & corner blood barbs
    d.rectangle([4, 4, size - 5, size - 5], fill=(*INK_WINE, 240))
    d.polygon([(c, 0), (c + 5, 8), (c - 5, 8)], fill=(*rim_out, 250))
    d.polygon([(c, size - 1), (c + 5, size - 9), (c - 5, size - 9)], fill=(*rim_out, 250))
    d.polygon([(0, c), (8, c + 5), (8, c - 5)], fill=(*rim_out, 250))
    d.polygon([(size - 1, c), (size - 9, c + 5), (size - 9, c - 5)], fill=(*rim_out, 250))
    # Bright crimson outer square frame
    d.rectangle([7, 7, size - 8, size - 8], fill=(*rim_out, 255))
    d.rectangle([10, 10, size - 11, size - 11], fill=(*INK_WINE, 255))
    # Glowing orange-gold inner square rim
    d.rectangle([12, 12, size - 13, size - 13], fill=(*rim_in, 255))
    # Deep black square eye core
    d.rectangle([16, 16, size - 17, size - 17], fill=(*pupil, 255))
    if active:
        d.rectangle([c - 2, c - 5, c + 2, c + 5], fill=(*hex_rgb("#ffe488"), 255))
        d.rectangle([c - 1, c - 3, c + 1, c + 1], fill=(*PURE_WHITE, 255))
    return img


def paint_ofuda_scroll(w=48, h=112):
    """High-contrast cream-gold Ofuda talisman with black-red double border & red-brown ancient glyphs."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    BLACK_RED = hex_rgb("#24050c")
    MAROON = hex_rgb("#7a151b")
    CREAM = hex_rgb("#f7e6c4")
    CREAM_SH = hex_rgb("#e5c496")
    d.rectangle([1, 1, w - 2, h - 2], fill=(*BLACK_RED, 255))
    d.rectangle([4, 4, w - 5, h - 5], fill=(*CREAM, 255))
    d.rectangle([5, h - 18, w - 6, h - 5], fill=(*CREAM_SH, 255))
    d.rectangle([6, 6, w - 7, h - 7], outline=(*MAROON, 255), width=4)
    d.rectangle([12, 12, w - 13, h - 13], outline=(*BLACK_RED, 255), width=2)
    # Upper square eye seal glyph
    d.rectangle([w // 2 - 10, 17, w // 2 + 10, 37], outline=(*MAROON, 255), width=4)
    d.rectangle([w // 2 - 5, 22, w // 2 + 5, 32], fill=(*hex_rgb("#e81c3a"), 255))
    d.rectangle([w // 2 - 2, 25, w // 2 + 2, 29], fill=(*BLACK_RED, 255))
    # Lower horizontal red-brown calligraphy rune bars
    for yy in (46, 56, 68, 79, 90):
        d.rectangle([14, yy, w - 15, yy + 4], fill=(*MAROON, 255))
    d.rectangle([w // 2 - 2, 43, w // 2 + 2, 97], fill=(*BLACK_RED, 245))
    d.rectangle([5, 5, w - 6, 8], fill=(*PURE_WHITE, 210))
    return img


def paint_sigil_trail(w=24, h=96):
    """Sleek tapering glowing golden-crimson ribbon wake along +Z behind flying talisman cards."""
    arr = np.zeros((h, w, 4), dtype=np.float32)
    cx = w * 0.5
    for y in range(h):
        ny = (y + 0.5) / h  # 0 = leading card end, 1 = sharp trailing needle tip
        # Slim ribbon spine + gentle ethereal wave flicker
        wave = math.sin(ny * math.pi * 2.5) * (1.4 * ny)
        half_w = max(0.0, (1.0 - ny) ** 1.15) * (w * 0.30)
        for x in range(w):
            dx = abs((x + 0.5) - (cx + wave))
            if dx > half_w or half_w < 0.35:
                continue
            t = dx / max(0.4, half_w)
            if t < 0.38 and ny < 0.78:
                col = GOLD_CREAM if ny < 0.45 else GOLD_BRT
            elif t < 0.72:
                col = lerp_rgb(FIRE_BRT, CRIM_HOT, min(1.0, ny * 0.9))
            else:
                col = hex_rgb("#c81838")
            a = 240.0 * ((1.0 - ny) ** 0.75) * (1.0 - t * 0.35)
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    # Detached floating gold-crimson trailing sparks
    for sx, sy, col in ((6, 36, GOLD_BRT), (17, 50, CRIM_HOT), (8, 66, GOLD_CREAM), (16, 78, FIRE_BRT)):
        arr[sy:sy + 3, sx:sx + 2, :3] = col
        arr[sy:sy + 3, sx:sx + 2, 3] = 225
    return arr.astype(np.uint8)


def paint_thin_ring(size=96, color=GOLD_CREAM, rim=OFUDA_RIM, width=4):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([4, 4, size - 5, size - 5], outline=(*INK_BRN, 175), width=width + 3)
    d.ellipse([5, 5, size - 6, size - 6], outline=(*rim, 225), width=width + 1)
    d.ellipse([6, 6, size - 7, size - 7], outline=(*color, 250), width=max(2, width - 1))
    return img


def paint_dashed_pull_ring(size=160):
    """Bold 8-segment dashed crimson-red pull ring on the ground under Abyssal Crucible (video 01:10!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pad = int(round(size * 0.06))
    box_out = [pad - 2, pad - 2, size - pad + 1, size - pad + 1]
    box_mid = [pad, pad, size - pad - 1, size - pad - 1]
    box_hi = [pad + 2, pad + 2, size - pad - 3, size - pad - 3]
    for i in range(8):
        start = i * 45 + 6
        end = start + 30
        d.arc(box_out, start=start, end=end, fill=(*hex_rgb("#880624"), 235), width=9)
        d.arc(box_mid, start=start, end=end, fill=(*hex_rgb("#ff1a45"), 255), width=6)
        d.arc(box_hi, start=start + 3, end=end - 3, fill=(*hex_rgb("#ff7090"), 255), width=2)
    return img


def paint_spiky_firing_ring(size=128):
    """Glowing jagged crimson circle halo with 8 outward star-thorns behind empowered wings (video 01:34!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size * 0.5
    r_in = size * 0.27
    r_out = size * 0.34
    d.ellipse([c - r_out - 2, c - r_out - 2, c + r_out + 2, c + r_out + 2], outline=(*hex_rgb("#7a0620"), 220), width=6)
    d.ellipse([c - r_out, c - r_out, c + r_out, c + r_out], outline=(*hex_rgb("#ff1e4d"), 255), width=5)
    d.ellipse([c - r_in, c - r_in, c + r_in, c + r_in], outline=(*hex_rgb("#ff8aa8"), 255), width=2)
    for i in range(8):
        ang = math.radians(i * 45.0)
        tip_len = size * (0.48 if i % 2 == 0 else 0.42)
        perp = math.radians(i * 45.0 + 90.0)
        bw = size * 0.048
        p1 = (c + math.cos(ang) * (r_in + 2) + math.cos(perp) * bw, c + math.sin(ang) * (r_in + 2) + math.sin(perp) * bw)
        p2 = (c + math.cos(ang) * (r_in + 2) - math.cos(perp) * bw, c + math.sin(ang) * (r_in + 2) - math.sin(perp) * bw)
        pt = (c + math.cos(ang) * tip_len, c + math.sin(ang) * tip_len)
        d.polygon([p1, p2, pt], fill=(*hex_rgb("#ff1e4d"), 255), outline=(*hex_rgb("#7a0620"), 230))
        pt_in = (c + math.cos(ang) * (tip_len - 5), c + math.sin(ang) * (tip_len - 5))
        p1_in = (c + math.cos(ang) * (r_out - 1) + math.cos(perp) * (bw * 0.45), c + math.sin(ang) * (r_out - 1) + math.sin(perp) * (bw * 0.45))
        p2_in = (c + math.cos(ang) * (r_out - 1) - math.cos(perp) * (bw * 0.45), c + math.sin(ang) * (r_out - 1) - math.sin(perp) * (bw * 0.45))
        d.polygon([p1_in, p2_in, pt_in], fill=(*hex_rgb("#ff8aa8"), 255))
    return img


def paint_slash_crescent(w=128, h=40, c_body=None, c_dark=None, c_core=None):
    """RAZOR-SHARP pointed crimson anime slash ribbon with whip-thin needle tips & jagged blood barbs."""
    c_body = c_body or hex_rgb("#ff1e42")
    c_dark = c_dark or hex_rgb("#1a020a")
    c_core = c_core or hex_rgb("#ffd8e4")
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for x in range(w):
        nx = (x + 0.5) / w
        span = math.sin(nx * math.pi)
        if span <= 0.03:
            continue
        # Sharp whip-needle taper (span**1.45) for crisp razor ends!
        arch = 0.22 + 0.54 * ((1.0 - span) ** 1.15)
        thick = 0.46 * (span ** 1.45)
        # Subtle pointed blood-ink barbs trailing off outer edge
        barb = 0.0
        if 0.18 < nx < 0.82:
            phase = ((nx - 0.18) * 6.0) % 1.0
            if phase < 0.22:
                barb = 0.14 * (1.0 - phase / 0.22) * span
        top = arch
        bot = min(0.98, arch + thick + barb)
        for y in range(h):
            ny = (y + 0.5) / h
            if ny < top or ny > bot:
                continue
            t = (ny - top) / max(1e-4, bot - top)
            if t < 0.09:
                col = c_dark
                a = 250.0
            elif t < 0.17:
                col = lerp_rgb(PURE_WHITE, c_core, (t - 0.09) / 0.08)
                a = 255.0
            elif t < 0.62:
                col = lerp_rgb(c_body, hex_rgb("#b8062a"), (t - 0.17) / 0.45)
                a = 240.0 * (0.55 + 0.45 * span)
            elif t < 0.88:
                col = lerp_rgb(hex_rgb("#880420"), c_dark, (t - 0.62) / 0.26)
                a = 215.0 * (1.0 - (t - 0.62) * 1.6)
            else:
                col = c_dark
                a = 190.0 * (1.0 - (t - 0.88) / 0.12)
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def paint_jagged_wing(w=96, h=48, dark=None, mid=None, brt=None, tip=None):
    """Serrated crimson crow wing-feather plane solid & flush at root (x=w-1) with zero floating gap!"""
    dark = dark or hex_rgb("#1a020a")
    mid = mid or hex_rgb("#5e071a")
    brt = brt or hex_rgb("#e8183c")
    tip = tip or hex_rgb("#ffd8e4")
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Root edge along x = w-1 is solid (y=12..34) so inner wing joins torso seamlessly!
    pts_outer = [(w - 1, 10), (w - 1, 34), (72, 36), (52, 33), (62, 42), (34, 34),
                 (16, 40), (22, 26), (1, 18), (28, 12), (4, 6), (36, 6), (68, 4)]
    d.polygon(pts_outer, fill=(*dark, 255))
    pts_mid = [(w - 1, 13), (w - 1, 31), (70, 32), (48, 29), (54, 36), (32, 29),
               (20, 34), (24, 24), (8, 17), (32, 13), (14, 9), (40, 9), (68, 7)]
    d.polygon(pts_mid, fill=(*mid, 255))
    pts_brt = [(w - 1, 15), (w - 1, 27), (66, 26), (40, 22), (18, 16), (40, 12), (68, 10)]
    d.polygon(pts_brt, fill=(*brt, 255))
    d.line([(w - 1, 13), (68, 8), (38, 9), (12, 9)], fill=(*tip, 255), width=2)
    return img


def paint_sweeping_arc_ribbon(w=128, h=56, c_body=None, c_dark=None, c_core=None):
    """Bold, deeply curved, feathered crimson slash crescent matching yt_08_crow_hex_detonate.png!"""
    c_body = c_body or hex_rgb("#f0143c")
    c_dark = c_dark or hex_rgb("#24030e")
    c_core = c_core or hex_rgb("#ffe0ea")
    arr = np.zeros((h, w, 4), dtype=np.float32)
    for x in range(w):
        nx = (x + 0.5) / w  # 0..1 along arc
        t_tip = math.sin(nx * math.pi)
        # Deep graceful upward crescent curve
        cy = h * 0.68 - (t_tip ** 0.85) * (h * 0.44)
        # Bold sweeping belly (up to 15px thick), razor-thin tips!
        thick = (t_tip ** 0.95) * (h * 0.25)
        if thick < 0.6:
            continue
        # Feathered outer barb along trailing concave side
        barb = 3.5 * max(0.0, math.sin(nx * 18.0)) * t_tip
        for y in range(h):
            dy = y + 0.5 - cy
            # Asymmetric crescent: sharper outer curve, feathered lower edge
            if dy < -thick * 0.55 or dy > thick * 0.95 + barb:
                continue
            if dy < 0:
                u = abs(dy) / max(0.5, thick * 0.55)
            else:
                u = dy / max(0.5, thick * 0.95 + barb)
            if u > 0.78:
                col = c_dark
                a = 240.0 * (1.0 - (u - 0.78) * 2.5)
            elif dy < thick * 0.08 and dy > -thick * 0.22 and t_tip > 0.30:
                col = lerp_rgb(c_core, c_body, max(0.0, abs(dy + thick * 0.07) / max(0.5, thick * 0.20)))
                a = 255.0
            else:
                col = lerp_rgb(c_body, c_dark, max(0.0, (u - 0.25) * 0.95))
                a = 245.0
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def paint_hex_mark(size=64):
    """Sharp eldritch diamond/polygon eye seal: crimson rim, white-hot core, slit pupil, 4 needle spikes."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    # 4 needle spikes extending past diamond
    d.polygon([(c, 0), (c + 4, 16), (c - 4, 16)], fill=(*hex_rgb("#ff1e42"), 255))
    d.polygon([(c, size - 1), (c + 4, size - 17), (c - 4, size - 17)], fill=(*hex_rgb("#ff1e42"), 255))
    d.polygon([(0, c), (16, c + 4), (16, c - 4)], fill=(*hex_rgb("#ff1e42"), 255))
    d.polygon([(size - 1, c), (size - 17, c + 4), (size - 17, c - 4)], fill=(*hex_rgb("#ff1e42"), 255))
    # Sharp diamond polygon layers
    d.polygon([(c, 6), (size - 6, c), (c, size - 6), (6, c)], fill=(*hex_rgb("#1a020a"), 255))
    d.polygon([(c, 10), (size - 10, c), (c, size - 10), (10, c)], fill=(*hex_rgb("#ff1e42"), 255))
    d.polygon([(c, 16), (size - 16, c), (c, size - 16), (16, c)], fill=(*hex_rgb("#ffd8e4"), 255))
    d.polygon([(c, 21), (size - 21, c), (c, size - 21), (21, c)], fill=(*PURE_WHITE, 255))
    # Crisp dark vertical slit eye pupil
    d.polygon([(c, 22), (c + 4, c), (c, size - 22), (c - 4, c)], fill=(*hex_rgb("#120618"), 255))
    return img


def paint_star_flare(size=48, col=GOLD_BRT, core=PURE_WHITE):
    """Sharp 4-point cross star flare for Spell Circle dome arches & vortex sparkles."""
    arr = np.zeros((size, size, 4), dtype=np.float32)
    c = (size - 1) * 0.5
    for y in range(size):
        for x in range(size):
            dx = abs(x - c) / c
            dy = abs(y - c) / c
            dist = math.sqrt(dx * dx + dy * dy)
            spike = max(0.0, 1.0 - (min(dx, dy) * 6.0 + max(dx, dy) * 0.85))
            halo = max(0.0, 1.0 - dist * 1.55) * 0.42
            val = min(1.0, spike + halo)
            if val < 0.08:
                continue
            if val > 0.72:
                rgb = lerp_rgb(col, core, (val - 0.72) / 0.28)
            elif val > 0.30:
                rgb = lerp_rgb(CRIM_HOT, col, (val - 0.30) / 0.42)
            else:
                rgb = INK_WINE
            arr[y, x] = (rgb[0], rgb[1], rgb[2], min(255.0, val * 255.0))
    return arr.astype(np.uint8)


def paint_spell_circle_disc(size=320):
    """Crisp luminous red/neon-pink ground magic circle with delicate broken rune arcs (yt_17)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2

    def poly_ring(r, n, rot_deg=0, color=CRIM_BRT, w=3):
        pts = [(c + r * math.cos(math.radians(rot_deg + i * 360 / n)),
                c + r * math.sin(math.radians(rot_deg + i * 360 / n))) for i in range(n)]
        pts.append(pts[0])
        d.line(pts, fill=(*color, 250), width=w)

    d.ellipse([9, 9, size - 10, size - 10], outline=(*hex_rgb("#7a0620"), 145), width=7)
    d.ellipse([11, 11, size - 12, size - 12], outline=(*hex_rgb("#ff2050"), 255), width=4)
    d.ellipse([26, 26, size - 27, size - 27], outline=(*PINK_NEON, 240), width=2)
    for deg in range(0, 360, 22):
        ang = math.radians(deg)
        rr = c - 19
        px, py = c + rr * math.cos(ang), c + rr * math.sin(ang)
        rs = 6 if deg % 90 == 0 else 3
        col = GOLD_BRT if deg % 90 == 0 else CRIM_EDGE
        d.polygon([(px, py - rs), (px + rs, py), (px, py + rs), (px - rs, py)], fill=(*col, 255))
    # Delicate concentric broken rune arcs (yt_17)
    for st in range(0, 360, 30):
        d.arc([38, 38, size - 39, size - 39], start=st, end=st + 18, fill=(*CRIM_HOT, 245), width=3)
    for st in range(15, 360, 45):
        d.arc([58, 58, size - 59, size - 59], start=st, end=st + 24, fill=(*PINK_NEON, 235), width=2)
    poly_ring(c - 44, 5, -90, hex_rgb("#ff1e42"), 4)
    poly_ring(c - 44, 5, -18, hex_rgb("#ff7098"), 3)
    for deg in (0, 90, 180, 270):
        ang = math.radians(deg)
        ux, uy = math.cos(ang), math.sin(ang)
        nx, ny = -uy, ux
        p0 = (c + (c - 64) * ux, c + (c - 64) * uy)
        p1 = (c + (c - 22) * ux + 6 * nx, c + (c - 22) * uy + 6 * ny)
        p2 = (c + (c - 4) * ux, c + (c - 4) * uy)
        p3 = (c + (c - 22) * ux - 6 * nx, c + (c - 22) * uy - 6 * ny)
        d.polygon([p0, p1, p2, p3], fill=(*CRIM_HOT, 235))
    return img


def paint_inner_rune_disc(size=192):
    """Counter-rotating inner star & eye sigil ring for Spell Circle."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2

    def poly_ring(r, n, rot_deg=0, color=CRIM_HOT, w=3):
        pts = [(c + r * math.cos(math.radians(rot_deg + i * 360 / n)),
                c + r * math.sin(math.radians(rot_deg + i * 360 / n))) for i in range(n)]
        pts.append(pts[0])
        d.line(pts, fill=(*color, 250), width=w)

    d.ellipse([8, 8, size - 9, size - 9], outline=(*PINK_NEON, 248), width=3)
    poly_ring(c - 16, 3, -90, hex_rgb("#ff1e42"), 4)
    poly_ring(c - 16, 3, 90, GOLD_BRT, 3)
    d.polygon([(c, c - 30), (c + 34, c), (c, c + 30), (c - 34, c)], outline=(*GOLD_CREAM, 255), width=3)
    d.ellipse([c - 13, c - 20, c + 13, c + 20], fill=(*INK_VOID, 255), outline=(*GOLD_BRT, 255), width=3)
    d.rectangle([c - 3, c - 10, c + 3, c + 10], fill=(*hex_rgb("#ff1e42"), 255))
    return img


def paint_outer_god_floor(size=256):
    """Mottled swirling purple-mauve/dusty-rose/pale-cream void swamp disc with THICK neon-pink rim (yt_19/yt_20!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    VOID_DK_P = hex_rgb("#482040")
    DUSTY_ROSE = hex_rgb("#8c4f72")
    CREAM_PINK = hex_rgb("#f0d4dc")
    NEON_RIM = hex_rgb("#ff267e")
    NEON_HI = hex_rgb("#ffd4e8")
    # Solid void swamp base
    d.ellipse([3, 3, size - 4, size - 4], fill=(*VOID_DK_P, 252))
    # Thick blazing neon-pink outer rim
    d.ellipse([5, 5, size - 6, size - 6], outline=(*NEON_RIM, 255), width=15)
    d.ellipse([11, 11, size - 12, size - 12], outline=(*NEON_HI, 255), width=5)
    d.ellipse([18, 18, size - 19, size - 19], fill=(*VOID_DK_P, 248))
    # Mottled swirling dusty-rose & pale cream-pink blotch arcs
    for start, r_arc, w_arc, col in (
        (15, 92, 18, DUSTY_ROSE), (105, 90, 16, CREAM_PINK), (200, 94, 18, DUSTY_ROSE), (290, 88, 15, CREAM_PINK),
        (45, 68, 16, CREAM_PINK), (150, 66, 17, DUSTY_ROSE), (250, 68, 16, CREAM_PINK),
        (18, 44, 13, DUSTY_ROSE), (125, 42, 13, CREAM_PINK), (230, 45, 14, DUSTY_ROSE),
    ):
        d.arc([c - r_arc, c - r_arc, c + r_arc, c + r_arc], start=start, end=start + 62, fill=(*col, 248), width=w_arc)
    for px, py, sz, col in (
        (-54, -36, 20, CREAM_PINK), (44, -46, 18, DUSTY_ROSE), (-48, 42, 16, DUSTY_ROSE),
        (56, 30, 20, CREAM_PINK), (-16, -68, 16, CREAM_PINK), (18, 64, 18, DUSTY_ROSE),
    ):
        d.rectangle([c + px - sz, c + py - sz // 2, c + px + sz, c + py + sz // 2], fill=(*col, 244))
    d.ellipse([c - 26, c - 26, c + 26, c + 26], fill=(*CREAM_PINK, 255), outline=(*NEON_RIM, 255), width=6)
    d.ellipse([c - 10, c - 10, c + 10, c + 10], fill=(*GOLD_CREAM, 255), outline=(*INK_VOID, 255), width=3)
    return img


def paint_summon_circle_under(size=160):
    """Separate occult crimson-purple summoning ring directly under the Demon Deer (user spec!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    d.ellipse([4, 4, size - 5, size - 5], fill=(*hex_rgb("#260820"), 235), outline=(*hex_rgb("#ff2058"), 255), width=6)
    d.ellipse([14, 14, size - 15, size - 15], outline=(*GOLD_BRT, 250), width=3)
    for deg in range(0, 360, 60):
        ang = math.radians(deg)
        x0, y0 = c + 16 * math.cos(ang), c + 16 * math.sin(ang)
        x1, y1 = c + (c - 16) * math.cos(ang), c + (c - 16) * math.sin(ang)
        d.line([(x0, y0), (x1, y1)], fill=(*hex_rgb("#ff1e68"), 240), width=3)
    pts_a = [(c + (c - 24) * math.cos(math.radians(-90 + i * 120)),
              c + (c - 24) * math.sin(math.radians(-90 + i * 120))) for i in range(3)]
    pts_a.append(pts_a[0])
    pts_b = [(c + (c - 24) * math.cos(math.radians(90 + i * 120)),
              c + (c - 24) * math.sin(math.radians(90 + i * 120))) for i in range(3)]
    pts_b.append(pts_b[0])
    d.line(pts_a, fill=(*hex_rgb("#ff9ac4"), 255), width=4)
    d.line(pts_b, fill=(*hex_rgb("#ff1e42"), 255), width=4)
    d.ellipse([c - 14, c - 14, c + 14, c + 14], fill=(*INK_VOID, 255), outline=(*GOLD_CREAM, 255), width=3)
    return img


def paint_orbital_eye_ring(size=192):
    """Bold glowing neon-pink planetary chain ring with 8 crisp glowing square nodes (yt_20!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size * 0.5
    r = size * 0.43
    bbox = [int(c - r), int(c - r), int(c + r), int(c + r)]
    d.ellipse(bbox, outline=(*hex_rgb("#ff2070"), 255), width=7)
    d.ellipse(bbox, outline=(*hex_rgb("#ffd6e8"), 255), width=2)
    # 8 bright glowing square chain-eye nodes around the orbit (yt_20!)
    for ang_deg in range(0, 360, 45):
        rad = math.radians(ang_deg)
        ex, ey = int(c + math.cos(rad) * r), int(c + math.sin(rad) * r)
        sz = 10 if ang_deg % 90 == 0 else 7
        d.rectangle([ex - sz, ey - sz, ex + sz, ey + sz], fill=(*hex_rgb("#ff2070"), 255), outline=(*hex_rgb("#ffd6e8"), 255), width=2)
        inner = max(3, sz - 4)
        d.rectangle([ex - inner, ey - inner, ex + inner, ey + inner], fill=(*hex_rgb("#1c0618"), 255))
        if sz >= 10:
            d.rectangle([ex - 2, ey - 2, ex + 2, ey + 2], fill=(*hex_rgb("#ffe090"), 255))
    return img


def paint_tattered_robe(w=48, h=64):
    """Layered dark-plum & dusty-violet FEATHERED cloak (100% opaque, overlapping pointed feather plumes matching IMG_2367.jpeg)."""
    img = Image.new("RGBA", (w, h), (*hex_rgb("#120718"), 255))
    d = ImageDraw.Draw(img)
    F_INK = hex_rgb("#15081a")
    F_DK = hex_rgb("#26112e")
    F_MID = hex_rgb("#3b1c44")
    F_HI = hex_rgb("#582c5c")
    F_RIM = hex_rgb("#733d6e")
    # Paint overlapping rows of pointed downward-draping feathers from top to bottom
    fw = 8
    fh = 12
    for row_idx, y0 in enumerate(range(-4, h, 8)):
        x_off = (fw // 2) if (row_idx % 2 == 1) else 0
        ny = max(0.0, min(1.0, y0 / max(1, h - 1)))
        for x0 in range(-fw, w + fw, fw):
            cx = x0 + x_off + fw // 2
            top_y = y0
            bot_y = y0 + fh + (2 if ((row_idx + (x0 // fw)) % 3 == 0) else 0)
            # Subtle vertical darkening toward hem with dusty rose-violet lower tips
            shade_base = lerp_rgb(F_HI if (row_idx % 2 == 0) else F_MID, F_DK, ny * 0.55)
            rim_col = lerp_rgb(F_RIM, F_HI, ny * 0.35)
            poly = [
                (cx - fw // 2, top_y),
                (cx + fw // 2, top_y),
                (cx + fw // 2 - 1, top_y + fh * 0.58),
                (cx, bot_y),
                (cx - fw // 2 + 1, top_y + fh * 0.58),
            ]
            d.polygon(poly, fill=(*shade_base, 255), outline=(*F_INK, 255))
            # Central feather quill shaft & lighter barb edge
            d.line([(cx, top_y + 1), (cx, bot_y - 2)], fill=(*F_DK, 255), width=1)
            d.line([(cx - fw // 2 + 1, top_y + fh * 0.58), (cx, bot_y - 1)], fill=(*rim_col, 255), width=1)
    # Ragged deep shadow border on bottom hem
    for x in range(w):
        jag = 2 + (x % 3) * 2
        for y in range(max(0, h - jag), h):
            img.putpixel((x, y), (*F_INK, 255))
    return img


def paint_feather_shawl(w=48, h=36):
    """Warm cream-tan jagged feathered shoulder shawl with dark-plum V-collar mark (matching IMG_2367.jpeg)."""
    img = Image.new("RGBA", (w, h), (*hex_rgb("#26112e"), 255))
    d = ImageDraw.Draw(img)
    S_CREAM = hex_rgb("#f0e3c8")
    S_TAN = hex_rgb("#d6ba8c")
    S_OCHRE = hex_rgb("#b0875f")
    S_SH = hex_rgb("#6e4c44")
    S_PLUM = hex_rgb("#2b122e")
    # Overlapping cream-tan pointed shoulder feather tufts
    d.rectangle([0, 0, w - 1, h - 10], fill=(*S_TAN, 255))
    for i, x0 in enumerate(range(-4, w + 4, 6)):
        tip_y = h - (2 if i % 2 == 0 else 7)
        cx = x0 + 3
        col = S_CREAM if i % 3 == 0 else (S_TAN if i % 3 == 1 else S_OCHRE)
        d.polygon([(x0, 6), (x0 + 6, 6), (x0 + 5, h - 11), (cx, tip_y), (x0 + 1, h - 11)],
                  fill=(*col, 255), outline=(*S_SH, 255))
        d.line([(cx, 8), (cx, tip_y - 3)], fill=(*S_OCHRE, 255), width=1)
    # Crisp dark-plum V-collar stripe around neck matching IMG_2367.jpeg
    d.line([(2, 3), (w // 2, h - 12), (w - 3, 3)], fill=(*S_PLUM, 255), width=3)
    d.line([(0, 0), (w - 1, 0)], fill=(*S_CREAM, 255), width=2)
    return img


def paint_eye_frame_plate(size=64, inner_col=GOLD_BRT):
    """Square crimson-spiked eye portal collar."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([10, 10, size - 11, size - 11], fill=(*INK_WINE, 255))
    d.rectangle([13, 13, size - 14, size - 14], outline=(*hex_rgb("#e81c3a"), 255), width=6)
    d.rectangle([20, 20, size - 21, size - 21], fill=(*CRIM_DK, 255), outline=(*inner_col, 255), width=4)
    d.rectangle([26, 26, size - 27, size - 27], fill=(*INK_VOID, 255))
    c = size // 2
    d.polygon([(c, 0), (c + 6, 12), (c - 6, 12)], fill=(*CRIM_HOT, 255))
    d.polygon([(c, size - 1), (c + 6, size - 13), (c - 6, size - 13)], fill=(*CRIM_HOT, 255))
    d.polygon([(0, c), (12, c + 6), (12, c - 6)], fill=(*CRIM_HOT, 255))
    d.polygon([(size - 1, c), (size - 13, c + 6), (size - 13, c - 6)], fill=(*CRIM_HOT, 255))
    return img


def paint_doomspike_head(size=64):
    """Vivid dark-red/bright-red spiky square eye head matching image_2.png (4 long cardinal + 4 corner spikes!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    CRIM_BR = hex_rgb("#e81c3a")
    CRIM_HI = hex_rgb("#ff4060")
    # 4 long cardinal spikes
    d.polygon([(c, 0), (c + 6, 16), (c - 6, 16)], fill=(*CRIM_HI, 255), outline=(*INK_WINE, 255))
    d.polygon([(c, size - 1), (c + 6, size - 17), (c - 6, size - 17)], fill=(*CRIM_HI, 255), outline=(*INK_WINE, 255))
    d.polygon([(0, c), (16, c + 6), (16, c - 6)], fill=(*CRIM_HI, 255), outline=(*INK_WINE, 255))
    d.polygon([(size - 1, c), (size - 17, c + 6), (size - 17, c - 6)], fill=(*CRIM_HI, 255), outline=(*INK_WINE, 255))
    # 4 shorter corner spikes
    for sx, sy in ((6, 6), (size - 7, 6), (6, size - 7), (size - 7, size - 7)):
        d.polygon([(sx, sy), (c + (sx - c) // 3, c), (c, c + (sy - c) // 3)], fill=(*CRIM_BR, 255))
    # Thick vivid crimson square frame (NO beige gold!)
    d.rectangle([12, 12, size - 13, size - 13], fill=(*INK_WINE, 255))
    d.rectangle([14, 14, size - 15, size - 15], fill=(*CRIM_BR, 255))
    d.rectangle([17, 17, size - 18, size - 18], outline=(*CRIM_HI, 255), width=2)
    # Hollow square eye: blazing orange-gold inner rim + pitch-black pupil
    d.rectangle([20, 20, size - 21, size - 21], fill=(*hex_rgb("#ffaa33"), 255))
    d.rectangle([22, 22, size - 23, size - 23], outline=(*hex_rgb("#ffe488"), 255), width=2)
    d.rectangle([25, 25, size - 26, size - 26], fill=(*hex_rgb("#0f0512"), 255))
    return img


def paint_doomspike_flame_tail(w=128, h=40):
    """Sleek narrow jagged crimson flame-ribbon wake behind Doomspike head (zero bulbous sausage — image_2.png!)."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cy = h // 2
    # Sharp barbed crimson spine behind eye guard (x 0..56)
    pts = [(0, cy), (14, cy - 2), (26, cy + 2), (38, cy - 3), (52, cy + 2), (66, cy - 1)]
    d.line(pts, fill=(*INK_WINE, 255), width=5)
    d.line(pts, fill=(*hex_rgb("#e81c3a"), 255), width=3)
    d.line(pts, fill=(*hex_rgb("#ff6884"), 255), width=1)
    for bx in (10, 22, 34, 46, 58):
        d.line([(bx, cy - 6), (bx + 3, cy + 6)], fill=(*hex_rgb("#d4143a"), 255), width=2)
    # Sleek tapered ragged flame ribbon trailing to a sharp point (x 54..122, max 12-14px tall)
    ribbon_out = [
        (52, cy - 3), (68, cy - 6), (82, cy - 8), (94, cy - 5), (108, cy - 6), (123, cy - 1),
        (110, cy + 4), (96, cy + 7), (80, cy + 6), (64, cy + 4), (52, cy + 3),
    ]
    d.polygon(ribbon_out, fill=(*INK_WINE, 235))
    ribbon_in = [
        (54, cy - 2), (68, cy - 5), (82, cy - 6), (95, cy - 3), (106, cy - 4), (118, cy - 1),
        (106, cy + 3), (94, cy + 5), (80, cy + 4), (64, cy + 2), (54, cy + 2),
    ]
    d.polygon(ribbon_in, fill=(*hex_rgb("#e81c3a"), 248))
    d.polygon([(58, cy - 1), (78, cy - 3), (98, cy - 2), (108, cy), (90, cy + 2), (68, cy + 1)],
              fill=(*hex_rgb("#ff6884"), 250))
    # Tiny crisp flicking embers trailing behind
    for ex, ey, es, col in (
        (112, cy - 9, 2, hex_rgb("#ff4060")),
        (120, cy + 5, 2, hex_rgb("#d4143a")),
        (125, cy - 3, 2, hex_rgb("#ff2a55")),
        (98, cy - 11, 2, hex_rgb("#ff2a55")),
        (104, cy + 9, 2, hex_rgb("#880420")),
    ):
        d.rectangle([ex, ey, ex + es, ey + es], fill=(*col, 245))
    return img


def paint_hover_flame(size=48):
    """Flickering crimson-orange hover fire wisp for hovering Doomspike spears."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    d.polygon([(c, 3), (c + 12, 22), (c + 8, 42), (c - 8, 42), (c - 12, 22)], fill=(*INK_WINE, 220))
    d.polygon([(c, 8), (c + 9, 23), (c + 6, 39), (c - 6, 39), (c - 9, 23)], fill=(*hex_rgb("#ff2a55"), 245))
    d.polygon([(c, 16), (c + 5, 27), (c + 3, 37), (c - 3, 37), (c - 5, 27)], fill=(*FIRE_BRT, 250))
    d.polygon([(c, 24), (c + 2, 32), (c - 2, 32)], fill=(*GOLD_CREAM, 255))
    return img


def paint_doomspike_wake_ribbon(w=128, h=36):
    """Wavy tapered crimson-orange plasma smoke wake dissolving into dark-crimson pixel embers (image_2.png)."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cy = h * 0.5
    # Horizontal ribbon: x=0 is leading spearhead side, x=w-1 is trailing wispy point
    for x in range(w):
        nx = x / max(1, w - 1)
        wave = math.sin(nx * math.pi * 3.0) * (3.2 * nx)
        hw = max(0.0, ((1.0 - nx) ** 0.88) * (h * 0.36))
        if hw < 0.6:
            continue
        yc = cy + wave
        y0 = max(0, int(round(yc - hw)))
        y1 = min(h - 1, int(round(yc + hw)))
        col_out = lerp_rgb(hex_rgb("#a00824"), hex_rgb("#480212"), nx)
        d.line([(x, y0), (x, y1)], fill=(*col_out, int(235 * (1.0 - 0.35 * nx))))
        if hw >= 2.2:
            col_mid = lerp_rgb(hex_rgb("#ff244e"), hex_rgb("#c81034"), nx)
            d.line([(x, int(round(yc - hw * 0.68))), (x, int(round(yc + hw * 0.68)))], fill=(*col_mid, 248))
        if hw >= 3.2 and nx < 0.72:
            col_core = lerp_rgb(hex_rgb("#ffbe5c"), hex_rgb("#ff4068"), nx / 0.72)
            d.line([(x, int(round(yc - hw * 0.28))), (x, int(round(yc + hw * 0.28)))], fill=(*col_core, 255))
    # Scattered dissolving pixel sparks flanking wake
    for px, py, sz, col in (
        (16, 4, 3, "#ff3860"), (34, 28, 3, "#d81838"), (52, 5, 2, "#ff7848"),
        (68, 27, 3, "#b81030"), (84, 7, 2, "#ff2a55"), (98, 24, 2, "#8c0824"),
        (110, 12, 2, "#ff3860"), (118, 20, 2, "#5c0418"),
    ):
        d.rectangle([px, py, px + sz, py + sz], fill=(*hex_rgb(col), 240))
    return img


def paint_crow_tail_fan(w=48, h=64):
    """Dedicated crow tail fan with 100% opaque dark-wine feather root at y=0..16 tapering to sharp forked crimson plumes."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # 100% opaque root block spanning top edge so tail welds seamlessly into crow_rump with ZERO gap!
    d.polygon([
        (2, 0), (w - 3, 0),
        (w - 2, 24), (w - 6, 46), (w - 10, 62),
        (w // 2 + 4, 42), (w // 2, 34), (w // 2 - 4, 42),
        (10, 62), (6, 46), (2, 24),
    ], fill=(*hex_rgb("#58081a"), 255), outline=(*hex_rgb("#1a020a"), 255))
    # Bright crimson inner feather highlights on twin forked plumes
    d.polygon([(8, 6), (20, 6), (17, 38), (11, 56)], fill=(*hex_rgb("#d4163a"), 255))
    d.polygon([(w - 20, 6), (w - 8, 6), (w - 11, 56), (w - 17, 38)], fill=(*hex_rgb("#d4163a"), 255))
    d.polygon([(11, 14), (16, 14), (13, 46)], fill=(*hex_rgb("#ff3860"), 255))
    d.polygon([(w - 16, 14), (w - 11, 14), (w - 13, 46)], fill=(*hex_rgb("#ff3860"), 255))
    return img


def paint_skull_mask(w=64, h=64):
    """Tapered ivory deer-skull face with deep angled eye sockets & bone suture (IMG_2367.jpeg)."""
    img = Image.new("RGBA", (w, h), (*hex_rgb("#ede8dc"), 255))
    d = ImageDraw.Draw(img)
    IVORY = hex_rgb("#ede8dc")
    CREAM = hex_rgb("#f7f4ec")
    TAN_SH = hex_rgb("#c4b292")
    TAN_DK = hex_rgb("#8f7858")
    d.rectangle([0, 0, w - 1, h - 1], fill=(*IVORY, 255))
    d.rectangle([0, 0, w - 1, 7], fill=(*TAN_SH, 255))
    d.rectangle([10, 6, w - 11, 22], fill=(*CREAM, 255))
    d.rectangle([0, 0, 5, h - 1], fill=(*TAN_SH, 255))
    d.rectangle([w - 6, 0, w - 1, h - 1], fill=(*TAN_SH, 255))
    d.line([(w // 2, 4), (w // 2, 54)], fill=(*TAN_DK, 220), width=2)
    # Deep angled hollow deer eye sockets (larger, almond-shaped, sweeping outward)
    d.polygon([(5, 22), (26, 26), (22, 46), (8, 41)], fill=(*INK_VOID, 255), outline=(*TAN_DK, 255))
    d.polygon([(59, 22), (38, 26), (42, 46), (56, 41)], fill=(*INK_VOID, 255), outline=(*TAN_DK, 255))
    # Cheek shadows & nasal bridge start
    d.polygon([(26, 48), (38, 48), (35, 62), (29, 62)], fill=(*TAN_SH, 255))
    return img


def paint_deer_snout_tip(w=32, h=32):
    """Elongated deer muzzle front texture with twin dark oval nostrils (IMG_2367.jpeg)."""
    img = Image.new("RGBA", (w, h), (*hex_rgb("#ede8dc"), 255))
    d = ImageDraw.Draw(img)
    TAN_SH = hex_rgb("#c4b292")
    TAN_DK = hex_rgb("#7e664d")
    d.rectangle([0, 0, w - 1, 4], fill=(*hex_rgb("#f7f4ec"), 255))
    d.rectangle([0, h - 5, w - 1, h - 1], fill=(*TAN_SH, 255))
    d.rectangle([0, 0, 3, h - 1], fill=(*TAN_SH, 255))
    d.rectangle([w - 4, 0, w - 1, h - 1], fill=(*TAN_SH, 255))
    d.line([(w // 2, 3), (w // 2, h - 6)], fill=(*TAN_DK, 220), width=2)
    # Twin dark hollow oval nostrils
    d.ellipse([5, 11, 13, 25], fill=(*INK_VOID, 255), outline=(*TAN_DK, 255))
    d.ellipse([w - 14, 11, w - 6, 25], fill=(*INK_VOID, 255), outline=(*TAN_DK, 255))
    return img


def paint_rune_cube_face(size=32):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, size - 1, size - 1], fill=(*INK_VOID, 255))
    d.rectangle([2, 2, size - 3, size - 3], outline=(*GOLD_BRT, 255), width=3)
    d.rectangle([8, 8, size - 9, size - 9], outline=(*GOLD_CREAM, 255), width=2)
    d.rectangle([13, 13, size - 14, size - 14], fill=(*CRIM_HOT, 255))
    return img


def paint_ice_crystal(w=32, h=64):
    """Faceted teal-to-cyan glacial crystal gradient."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    TEAL_DEEP = hex_rgb("#1c5860")
    TEAL_MID = hex_rgb("#318287")
    CYAN_BRT = hex_rgb("#68c8c0")
    CYAN_EDGE = hex_rgb("#a8ebe0")
    for y in range(h):
        ny = y / max(1, h - 1)
        for x in range(w):
            nx = (x + 0.5) / w
            if nx < 0.10 or nx > 0.90 or y >= h - 4:
                col = TEAL_DEEP
            elif y < 4:
                col = CYAN_EDGE
            elif nx < 0.36:
                col = lerp_rgb(CYAN_EDGE, CYAN_BRT, ny * 0.85)
            elif nx < 0.64:
                col = lerp_rgb(CYAN_BRT, TEAL_MID, ny * 0.90)
            else:
                col = lerp_rgb(TEAL_MID, TEAL_DEEP, ny)
            arr[y, x] = (*col, 252)
    return arr


def paint_magma_chunk(size=24):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, size - 1, size - 1], fill=(*FIRE_DK, 255))
    d.rectangle([2, 2, size - 3, size - 3], fill=(*FIRE_BRT, 255), outline=(*FIRE_DK, 255), width=2)
    d.rectangle([5, 5, 11, 10], fill=(*INK_WINE, 255))
    d.rectangle([13, 12, 19, 18], fill=(*FIRE_MID, 255))
    d.rectangle([7, 13, 12, 19], fill=(*FIRE_CORE, 255))
    d.rectangle([8, 15, 10, 17], fill=(*PURE_WHITE, 235))
    return img


def paint_magma_ground_disc(size=96):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    d.ellipse([4, 4, size - 5, size - 5], fill=(*hex_rgb("#26120f"), 238), outline=(*FIRE_DK, 255), width=4)
    d.ellipse([10, 10, size - 11, size - 11], outline=(*FIRE_MID, 240), width=3)
    for deg in range(0, 360, 45):
        ang = math.radians(deg)
        r_mid = 22 if deg % 90 == 0 else 16
        d.line([(c, c), (c + r_mid * math.cos(ang), c + r_mid * math.sin(ang))], fill=(*FIRE_CORE, 250), width=4)
        d.line([(c + r_mid * math.cos(ang), c + r_mid * math.sin(ang)),
                (c + 38 * math.cos(ang + 0.14), c + 38 * math.sin(ang + 0.14))], fill=(*FIRE_BRT, 245), width=3)
    d.ellipse([c - 11, c - 11, c + 11, c + 11], fill=(*FIRE_BRT, 255), outline=(*FIRE_CORE, 255), width=3)
    d.ellipse([c - 5, c - 5, c + 5, c + 5], fill=(*FIRE_CORE, 255))
    return img


def paint_void_crystal(w=24, h=56):
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        ny = y / max(1, h - 1)
        for x in range(w):
            nx = (x + 0.5) / w
            if nx < 0.12 or nx > 0.88 or y >= h - 4:
                col = VOID_DK
            elif y < 5:
                col = VOID_CORE
            elif nx < 0.42:
                col = lerp_rgb(VOID_CORE, VOID_BRT, ny * 0.85)
            elif nx < 0.72:
                col = lerp_rgb(VOID_BRT, VOID_MID, ny * 0.85)
            else:
                col = lerp_rgb(VOID_MID, VOID_DK, ny)
            arr[y, x] = (*col, 252)
    return arr


def paint_ice_puddle(size=96):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    TEAL_DK = hex_rgb("#1c5860")
    TEAL_MID = hex_rgb("#318287")
    CYAN_PALE = hex_rgb("#88dbd2")
    CYAN_HI = hex_rgb("#b4f2ea")
    d.ellipse([3, 3, size - 4, size - 4], fill=(*CYAN_PALE, 225), outline=(*TEAL_DK, 255), width=4)
    d.ellipse([10, 10, size - 11, size - 11], fill=(*hex_rgb("#68c4bc"), 215), outline=(*TEAL_MID, 240), width=2)
    d.ellipse([22, 22, size - 23, size - 23], fill=(*CYAN_HI, 225), outline=(*TEAL_MID, 220), width=2)
    for deg in range(0, 360, 45):
        ang = math.radians(deg)
        d.line([(c + 6 * math.cos(ang), c + 6 * math.sin(ang)),
                (c + 41 * math.cos(ang), c + 41 * math.sin(ang))], fill=(*TEAL_DK, 230), width=2)
        ang2 = math.radians(deg + 18)
        d.line([(c + 18 * math.cos(ang), c + 18 * math.sin(ang)),
                (c + 34 * math.cos(ang2), c + 34 * math.sin(ang2))], fill=(*CYAN_HI, 240), width=2)
    d.ellipse([c - 9, c - 9, c + 9, c + 9], fill=(*hex_rgb("#a8f0e8"), 238), outline=(*TEAL_MID, 240), width=2)
    return img


def paint_void_rift_disc(size=96):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size // 2
    d.ellipse([3, 3, size - 4, size - 4], fill=(*VOID_DK, 245), outline=(*VOID_BRT, 255), width=4)
    d.ellipse([10, 10, size - 11, size - 11], fill=(*hex_rgb("#1c0d2e"), 250), outline=(*VOID_CORE, 240), width=2)
    for start in range(0, 360, 72):
        d.arc([16, 16, size - 17, size - 17], start=start, end=start + 44, fill=(*VOID_BRT, 245), width=4)
        d.arc([24, 24, size - 25, size - 25], start=start + 20, end=start + 56, fill=(*VOID_CORE, 235), width=3)
    d.ellipse([c - 14, c - 14, c + 14, c + 14], fill=(*VOID_MID, 245), outline=(*VOID_CORE, 255), width=2)
    d.ellipse([c - 6, c - 6, c + 6, c + 6], fill=(*INK_VOID, 255))
    return img


def paint_red_shockwave_wall(w=24, h=32, is_inner=False):
    """Low thick cylindrical red-pink shockwave ring: blazing white-pink base -> neon crimson mid -> deep red top."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        ny = y / max(1, h - 1)  # 0 = top rim, 1 = ground base
        if ny > 0.80:
            col = lerp_rgb(hex_rgb("#ff7b9c"), hex_rgb("#fff0f4"), (ny - 0.80) / 0.20)
            a = 248 if not is_inner else 185
        elif ny > 0.35:
            col = lerp_rgb(hex_rgb("#e81c3a"), hex_rgb("#ff406c"), (ny - 0.35) / 0.45)
            a = 238 if not is_inner else 160
        else:
            col = lerp_rgb(hex_rgb("#880420"), hex_rgb("#e81c3a"), ny / 0.35)
            a = 230 if not is_inner else 135
        arr[y, :, :3] = col
        arr[y, :, 3] = a
    return arr


def paint_red_blood_pool(size=128):
    """Filled glowing crimson-magenta blood pool with swirling dark-wine runes & blazing pink rim (yt_12!)."""
    arr = np.zeros((size, size, 4), dtype=np.float32)
    c = (size - 1) * 0.5
    r_max = size * 0.48
    for y in range(size):
        for x in range(size):
            dx = x - c
            dy = y - c
            r = math.sqrt(dx * dx + dy * dy) / r_max
            if r > 1.0:
                continue
            ang = math.atan2(dy, dx)
            swirl = math.sin(ang * 5.0 + r * 7.0)
            if r > 0.88:
                col = lerp_rgb(hex_rgb("#ff4070"), hex_rgb("#ffe0ec"), (r - 0.88) / 0.12)
                a = 248.0 * (1.0 - max(0.0, (r - 0.96) / 0.04))
            elif r > 0.62:
                t = (r - 0.62) / 0.26
                col = lerp_rgb(hex_rgb("#d41038"), hex_rgb("#ff2e60"), t)
                a = 235.0
            elif r > 0.25:
                col = hex_rgb("#6e0820") if swirl > 0.35 else hex_rgb("#b00c30")
                a = 228.0
            else:
                col = lerp_rgb(hex_rgb("#ff5a84"), hex_rgb("#880424"), r / 0.25)
                a = 242.0
            arr[y, x] = (col[0], col[1], col[2], max(0.0, min(255.0, a)))
    return arr.astype(np.uint8)


def paint_eldritch_wing_blade(w=128, h=64):
    """Broad bold curved crimson demon scythe-feather with stepped pixel barbs (image_4.png!)."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pts_out = [
        (w - 1, 30), (w - 1, 52), (102, 54), (86, 44), (68, 49), (56, 36),
        (36, 40), (26, 26), (12, 22), (1, 5), (20, 7), (48, 8), (80, 14), (110, 22),
    ]
    d.polygon(pts_out, fill=(*hex_rgb("#980a28"), 255))
    pts_mid = [
        (w - 1, 33), (w - 1, 48), (100, 50), (84, 41), (66, 45), (54, 33),
        (35, 36), (25, 23), (14, 19), (5, 7), (22, 9), (48, 11), (78, 17), (108, 25),
    ]
    d.polygon(pts_mid, fill=(*hex_rgb("#e81438"), 255))
    # Deep wine inner shadow band along concave bottom belly
    d.polygon([(w - 1, 42), (100, 48), (80, 40), (66, 43), (52, 33), (76, 35)], fill=(*hex_rgb("#b21032"), 255))
    # Hot coral-pink leading edge highlight
    d.line([(w - 1, 34), (106, 25), (78, 17), (48, 11), (22, 9), (7, 8)], fill=(*hex_rgb("#ff5a78"), 255), width=3)
    return img


def paint_eldritch_wing_curled(w=128, h=72):
    """Broad sweeping lower crimson scythe-blade ending in crisp pixel-art spiral hook curl (image_4.png!)."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pts_out = [
        (w - 1, 16), (w - 1, 38), (102, 52), (72, 62), (38, 65), (14, 58),
        (3, 44), (5, 28), (16, 22), (28, 26), (28, 38), (18, 42), (15, 35),
        (20, 34), (21, 30), (14, 30), (11, 37), (16, 48), (36, 51),
        (68, 46), (98, 32), (w - 4, 18),
    ]
    d.polygon(pts_out, fill=(*hex_rgb("#980a28"), 255))
    pts_mid = [
        (w - 1, 19), (w - 1, 35), (100, 48), (71, 58), (39, 61), (17, 55),
        (7, 42), (9, 30), (16, 25), (25, 29), (25, 36), (18, 39), (16, 36),
        (21, 32), (15, 29), (12, 39), (18, 50), (38, 53), (70, 47), (98, 34),
    ]
    d.polygon(pts_mid, fill=(*hex_rgb("#e81438"), 255))
    # Broad swept belly fill inside hook arc (keeps mass unmistakable!)
    d.polygon([(w - 1, 20), (w - 1, 35), (102, 48), (70, 57), (38, 58), (16, 52),
               (16, 45), (38, 46), (68, 38), (96, 25)], fill=(*hex_rgb("#e81438"), 255))
    d.line([(w - 1, 20), (96, 26), (68, 38), (38, 46), (16, 46), (9, 36)], fill=(*hex_rgb("#ff5a78"), 255), width=3)
    return img


def paint_cauldron_stone(w=32, h=24):
    """Mottled dark-purple/maroon cobblestone matching Abyssal Crucible in image_3.png!"""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 255))
    pal = [hex_rgb("#261026"), hex_rgb("#3d1735"), hex_rgb("#581f46"), hex_rgb("#6e2954")]
    for by in range(0, h, 4):
        for bx in range(0, w, 4):
            idx = (bx // 4 * 7 + by // 4 * 13) % 4
            if by == 0 or by == h - 4:
                idx = 0
            c = pal[idx]
            for dy in range(4):
                for dx in range(4):
                    if bx + dx < w and by + dy < h:
                        shade = 0 if (dy == 3 or dx == 3) else 1
                        cc = pal[max(0, idx - 1)] if shade == 0 else c
                        img.putpixel((bx + dx, by + dy), (*cc, 255))
    return img


def paint_cauldron_brew(size=32):
    """Bubbling crimson-magenta potion liquid surface inside cauldron."""
    img = Image.new("RGBA", (size, size), (*hex_rgb("#580822"), 255))
    d = ImageDraw.Draw(img)
    d.rectangle([2, 2, size - 3, size - 3], fill=(*hex_rgb("#9c0c34"), 255))
    d.ellipse([5, 5, size - 6, size - 6], fill=(*hex_rgb("#e81c48"), 255))
    d.ellipse([10, 10, size - 11, size - 11], fill=(*hex_rgb("#ff4070"), 255))
    for bx, by, br in ((8, 12, 2), (22, 9, 2), (18, 22, 3), (11, 23, 2)):
        d.ellipse([bx - br, by - br, bx + br, by + br], fill=(*hex_rgb("#ffd8e4"), 255))
    return img


def paint_side_rune_vent(size=32):
    """Glowing red-orange U-shaped rune vent on cauldron sides (image_3.png!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.arc([7, 6, size - 8, size - 6], start=180, end=360, fill=(*hex_rgb("#ff2a2a"), 255), width=4)
    d.line([(8, 15), (8, 25)], fill=(*hex_rgb("#ff2a2a"), 255), width=4)
    d.line([(size - 9, 15), (size - 9, 25)], fill=(*hex_rgb("#ff2a2a"), 255), width=4)
    d.ellipse([11, 18, 20, 28], fill=(*hex_rgb("#ffaa33"), 255))
    d.ellipse([13, 20, 18, 26], fill=(*hex_rgb("#ffe488"), 255))
    return img


def paint_cauldron_eye_frame(size=48):
    """Raised beveled bright-white/mauve square eye frame with dark crimson eye core (video 01:06!)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, size - 1, size - 1], fill=(*hex_rgb("#ffffff"), 255), outline=(*hex_rgb("#3e2438"), 255), width=2)
    d.rectangle([3, 3, size - 4, size - 4], fill=(*hex_rgb("#e0d8dc"), 255), outline=(*hex_rgb("#5a4452"), 255), width=2)
    d.rectangle([7, 7, size - 8, size - 8], fill=(*hex_rgb("#7a6872"), 255))
    d.rectangle([10, 10, size - 11, size - 11], fill=(*hex_rgb("#ff2a55"), 255))
    d.rectangle([13, 13, size - 14, size - 14], fill=(*hex_rgb("#ffaa33"), 255))
    d.rectangle([16, 16, size - 17, size - 17], fill=(*hex_rgb("#140410"), 255))
    return img


def paint_vertical_blast_pillar(w=48, h=112):
    """Vertical blazing crimson-magenta + white-gold core eruption pillar with jagged vertical streaks."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx = w * 0.5
    rng_offsets = [-2, 1, -1, 2, -2, 0, 2, -1, 1, -2, 0, 1]
    for y in range(h):
        ny = y / max(1, h - 1)  # 0 = top tip, 1 = ground base
        # Flare wide near base, narrow sharply near top, slight jagged flicker
        base_half = w * (0.14 + 0.32 * (ny ** 0.72))
        jagged = rng_offsets[(y // 5) % len(rng_offsets)] * (1.0 - 0.35 * ny)
        hw = max(2.0, base_half + jagged)
        x0 = max(0, int(round(cx - hw)))
        x1 = min(w - 1, int(round(cx + hw)))
        # Outer dark wine rim
        d.line([(x0, y), (x1, y)], fill=(*INK_WINE, 255))
        # Crimson-magenta body
        if x1 - x0 >= 4:
            col_body = lerp_rgb(hex_rgb("#ff1e68"), hex_rgb("#e81848"), ny)
            d.line([(x0 + 2, y), (x1 - 2, y)], fill=(*col_body, 255))
        # Bright neon-pink inner sheath
        ihw = hw * 0.62
        if ihw >= 2.0:
            ix0, ix1 = int(round(cx - ihw)), int(round(cx + ihw))
            col_in = lerp_rgb(hex_rgb("#ff78a8"), hex_rgb("#ffb8d0"), ny)
            d.line([(ix0, y), (ix1, y)], fill=(*col_in, 255))
        # Blazing white-gold core streak
        chw = hw * 0.28
        if chw >= 1.2 and ny > 0.08:
            cx0, cx1 = int(round(cx - chw)), int(round(cx + chw))
            col_core = PURE_WHITE if ny > 0.35 else hex_rgb("#ffe6f0")
            d.line([(cx0, y), (cx1, y)], fill=(*col_core, 255))
    # Detached vertical speed sparks flanking the pillar
    for sx_rel, sy_rel, sh_len, col in (
        (-0.42, 0.72, 16, "#ff4080"), (0.40, 0.68, 18, "#ff4080"),
        (-0.34, 0.45, 12, "#ff90b8"), (0.33, 0.42, 14, "#ff90b8"),
        (-0.24, 0.22, 10, "#ffd8e8"), (0.25, 0.24, 10, "#ffd8e8"),
    ):
        sx = int(round(cx + w * sx_rel))
        sy = int(round(h * sy_rel))
        d.line([(sx, max(0, sy - sh_len)), (sx, min(h - 1, sy))], fill=(*hex_rgb(col), 255), width=2)
    return img


# ---------------------------------------------------------------------------
# 0. NEW tw_vfx_athame_idle (blinking eye + dripping blood droplets beneath blade)
# ---------------------------------------------------------------------------
def build_athame_idle():
    import sys as _sys
    from pathlib import Path as _Path
    _gen_dir = str(_Path(__file__).resolve().parent)
    if _gen_dir not in _sys.path:
        _sys.path.insert(0, _gen_dir)
    import build_threadweaver_weapons as bw

    atlas = VfxAtlas(256)
    uv_bronze = atlas.solid(12, 8, hex_rgb("#8b5a3c"), border=hex_rgb("#4a2618"), hi_top=hex_rgb("#b87c52"))
    # Large bulging 3D square eye matching 7da57bc8/image.png (reuses tw_weapon_athame painter!)
    eye_arr, eye_em = bw.paint_eye_bulge_square(10, 10)
    uv_eye_face = atlas.add(eye_arr, emit_mask=eye_em)
    uv_eye_side_cream = atlas.solid(4, 4, hex_rgb("#fff2a8"), hi_top=hex_rgb("#fffbe0"), sh_bot=hex_rgb("#ee8a30"), emit=True)
    uv_eye_side_red = atlas.solid(4, 4, hex_rgb("#e83018"), hi_top=hex_rgb("#ee8a30"), sh_bot=hex_rgb("#c82012"), emit=True)
    uv_eye_pupil_core = atlas.solid(4, 4, hex_rgb("#24080e"))

    # Selective emissive bright 2-row golden slit lips on matte bronze eyelids (crisp closed slit!)
    lid_t_arr = np.zeros((10, 8, 4), dtype=np.uint8)
    lid_t_em = np.zeros((10, 8), dtype=bool)
    lid_t_arr[0:7, :, :3]  = hex_rgb("#5a2d1f"); lid_t_arr[0:7, :, 3]  = 255
    lid_t_arr[7, :, :3]    = hex_rgb("#3e1c14"); lid_t_arr[7, :, 3]    = 255
    lid_t_arr[8:10, :, :3] = hex_rgb("#ffe27a"); lid_t_arr[8:10, :, 3] = 255
    lid_t_em[8:10, :] = True
    uv_lid_t = atlas.add(lid_t_arr, emit_mask=lid_t_em)

    lid_b_arr = np.zeros((10, 8, 4), dtype=np.uint8)
    lid_b_em = np.zeros((10, 8), dtype=bool)
    lid_b_arr[0:2, :, :3]  = hex_rgb("#ffe27a"); lid_b_arr[0:2, :, 3]  = 255
    lid_b_arr[2, :, :3]    = hex_rgb("#3e1c14"); lid_b_arr[2, :, 3]    = 255
    lid_b_arr[3:10, :, :3] = hex_rgb("#5a2d1f"); lid_b_arr[3:10, :, 3] = 255
    lid_b_em[0:2, :] = True
    uv_lid_b = atlas.add(lid_b_arr, emit_mask=lid_b_em)
    uv_drop = atlas.solid(4, 10, hex_rgb("#ff2a55"), hi_top=hex_rgb("#ff9ab0"), sh_bot=hex_rgb("#b81034"), emit=True)
    uv_drop_dk = atlas.solid(4, 10, hex_rgb("#d4143a"), hi_top=hex_rgb("#ff5a78"), sh_bot=hex_rgb("#8c0c24"), emit=True)

    # Smooth border-free ruby/bronze solids matching tw_weapon_athame
    uv_ruby_spine = atlas.solid(4, 14, hex_rgb("#961533"), hi_top=hex_rgb("#f04d65"), sh_bot=hex_rgb("#63102d"))
    uv_ruby_bevel = atlas.solid(4, 14, hex_rgb("#e03052"), hi_top=hex_rgb("#f04d65"), sh_bot=hex_rgb("#961533"))
    uv_ruby_wing = atlas.solid(6, 6, hex_rgb("#961533"), hi_top=hex_rgb("#e03052"), sh_bot=hex_rgb("#63102d"))
    uv_bronze_quill = atlas.solid(6, 6, hex_rgb("#8b5a3c"), hi_top=hex_rgb("#b87c52"), sh_bot=hex_rgb("#6e442c"))

    # Reuse tw_weapon_athame sprites for 1:1 silhouette & palette parity!
    bl_arr, bl_em = bw.paint_blade_edge_plane(12, 26)
    uv_blade_f = atlas.add(bl_arr, emit_mask=bl_em)
    uv_blade_b = atlas.add(bl_arr[:, ::-1, :], emit_mask=bl_em[:, ::-1])

    ws_arr, ws_em = bw.paint_blood_wisp_ribbon(8, 20)
    uv_wisp_f = atlas.add(ws_arr, emit_mask=ws_em)
    uv_wisp_b = atlas.add(ws_arr[:, ::-1, :], emit_mask=ws_em[:, ::-1])

    dr_arr, dr_em = bw.paint_float_droplet(4, 4)
    uv_drop_f = atlas.add(dr_arr, emit_mask=dr_em)
    uv_drop_b = atlas.add(dr_arr[:, ::-1, :], emit_mask=dr_em[:, ::-1])

    rw_arr, rw_em = bw.paint_rear_demon_wing(20, 20)
    uv_rw_web_b = atlas.add(rw_arr, emit_mask=rw_em)
    uv_rw_web_f = atlas.add(rw_arr[:, ::-1, :], emit_mask=np.fliplr(rw_em))

    els = []
    # Central bronze frame + HUGE BULGING 3D SQUARE EYE + protruding dark square pupil (7da57bc8/image.png!)
    f_t = cube("eye_frame_t", [-2.8, 13.95, -0.85], [2.8, 14.8, 0.85], six_faces(default_uv=uv_bronze))
    f_b = cube("eye_frame_b", [-2.8, 9.2, -0.85],   [2.8, 10.05, 0.85], six_faces(default_uv=uv_bronze))
    f_l = cube("eye_frame_l", [-2.8, 9.85, -0.85],  [-1.95, 14.15, 0.85], six_faces(default_uv=uv_bronze))
    f_r = cube("eye_frame_r", [1.95, 9.85, -0.85],  [2.8, 14.15, 0.85], six_faces(default_uv=uv_bronze))
    eye_bulge = cube("eye_bulge_f", [-2.25, 9.75, -1.35], [2.25, 14.25, 1.35],
                     six_faces({"north": uv_eye_face, "south": uv_eye_face,
                                "up": uv_eye_side_red, "down": uv_eye_side_cream,
                                "east": uv_eye_side_cream, "west": uv_eye_side_cream}),
                     light_emission=15)
    eye_pupil = cube("eye_pupil_3d", [-1.25, 10.75, -1.42], [1.25, 13.25, 1.42],
                     six_faces(default_uv=uv_eye_pupil_core))
    lid_t = cube("eyelid_top_c", [-1.95, 14.08, -1.50], [1.95, 14.28, 1.50], six_faces(default_uv=uv_lid_t), light_emission=15)
    lid_b = cube("eyelid_bot_c", [-1.95, 9.72, -1.50],  [1.95, 9.92, 1.50],  six_faces(default_uv=uv_lid_b), light_emission=15)
    els.extend([f_t, f_b, f_l, f_r, eye_bulge, eye_pupil, lid_t, lid_b])

    # CLASSIC IMP / DEMON BAT WINGS (cánh tiểu quỷ) mirrored 1:1 from tw_weapon_athame (-8.0, +3.7, -8.0)!
    # All 3D skeletal segments stay strictly inside the upper leading arm & thumb-claw so the concave bays stay hollow.
    uv_rw_arm_dk = atlas.solid(4, 4, hex_rgb("#4a2618"), hi_top=hex_rgb("#8b5a3c"), sh_bot=hex_rgb("#2e150c"))
    rw_left_els = []
    rw_right_els = []
    for side, sname, bucket in ((-1, "l", rw_left_els), (1, "r", rw_right_els)):
        pivot = [1.8, 13.3, round(side * 0.42, 3)]
        yaw = -side * 45.0  # +45 for left (-Z flare), -45 for right (+Z flare!)
        def zspan(lo_off, hi_off):
            a = side * lo_off
            b = side * hi_off
            return (min(a, b), max(a, b))
        zs0, zs1 = zspan(0.31, 0.53)   # 0.22u thin scalloped alpha-cutout membrane
        zc0, zc1 = zspan(0.16, 0.68)   # 0.52u wing shoulder anchoring cleanly into +X hub
        zm0, zm1 = zspan(0.20, 0.64)   # 0.44u diagonal leading wing arm
        zh0, zh1 = zspan(0.23, 0.61)   # 0.38u soaring mid-wing bone arch
        zq0, zq1 = zspan(0.25, 0.59)   # 0.34u sleek outer soaring wing spar
        parts = [
            cube(f"rw_{sname}_web_sheet",     [1.6, 10.5, zs0],  [10.0, 21.3, zs1], six_faces({"north": uv_rw_web_f, "south": uv_rw_web_b}), origin=pivot, rotation=[0, yaw, 0], light_emission=12),
            cube(f"rw_{sname}_shoulder_root", [1.7, 13.7, zc0],  [3.3, 16.3, zc1],  six_faces(default_uv=uv_rw_arm_dk), origin=pivot, rotation=[0, yaw, 0]),
            cube(f"rw_{sname}_arm_upper",     [3.0, 15.7, zm0],  [5.8, 18.0, zm1],  six_faces(default_uv=uv_bronze_quill), origin=pivot, rotation=[0, yaw, 0]),
            cube(f"rw_{sname}_arm_outer",     [5.6, 17.4, zh0],  [8.4, 18.9, zh1],  six_faces(default_uv=uv_bronze_quill), origin=pivot, rotation=[0, yaw, 0]),
            cube(f"rw_{sname}_arm_tip",       [8.1, 18.6, zq0],  [9.3, 20.1, zq1],  six_faces(default_uv=uv_bronze_quill), origin=pivot, rotation=[0, yaw, 0]),
        ]
        bucket.extend(parts)
        els.extend(parts)

    # Exact 1:1 translated 3-tier razor-taper curved blade matching tw_weapon_athame
    b_ric = cube("blade_ricasso_3d", [-1.3, 14.0, -0.62], [1.5, 15.8, 0.62], six_faces(default_uv=uv_ruby_bevel))
    b_sp_lo = cube("blade_spine_lo_3d", [-0.25, 15.4, -0.58], [0.75, 20.2, 0.58], six_faces(default_uv=uv_ruby_spine))
    b_sp_hi = cube("blade_spine_hi_3d", [0.05, 19.8, -0.44], [0.85, 24.2, 0.44], six_faces(default_uv=uv_ruby_spine))
    b_body_lo = cube("blade_body_lo_3d", [-0.8, 15.4, -0.20], [1.2, 20.2, 0.20], six_faces(default_uv=uv_ruby_bevel))
    b_body_hi = cube("blade_body_hi_3d", [-0.15, 19.8, -0.14], [1.35, 23.3, 0.14], six_faces(default_uv=uv_ruby_bevel))
    bl_p = cube("blade_idle_p", [-3.0, 14.0, -0.04], [3.0, 27.0, 0.04],
                six_faces({"north": uv_blade_f, "south": uv_blade_b}), light_emission=14)
    b_tip = cube("blade_tip_taper", [0.85, 23.2, -0.24], [1.45, 25.6, 0.24],
                 six_faces(default_uv=uv_ruby_bevel), origin=[1.15, 23.0, 0.0], rotation=[0, 0, -22.5])

    # Curling crimson blood plume + 2 floating sparks strictly on FRONT/UNDERSIDE (-X) matching tw_weapon_athame!
    bw_lo = cube("blood_wisp_front_lo", [-4.6, 13.4, -0.07], [-2.1, 22.6, 0.07],
                 six_faces({"north": uv_wisp_f, "south": uv_wisp_b}), light_emission=15)
    bw_hi = cube("blood_wisp_front_hi", [-5.0, 19.6, -0.09], [-4.1, 20.5, 0.09],
                 six_faces({"north": uv_drop_f, "south": uv_drop_b}), light_emission=15)
    bw_hi2 = cube("blood_wisp_front_hi2", [-5.5, 15.6, -0.08], [-4.7, 16.4, 0.08],
                  six_faces({"north": uv_drop_f, "south": uv_drop_b}), light_emission=15)
    els.extend([b_ric, b_sp_lo, b_sp_hi, b_body_lo, b_body_hi, bl_p, b_tip, bw_lo, bw_hi, bw_hi2])

    # 6 sleek glossy liquid crimson teardrop streaks falling beneath the eye hub (zero hollow border!)
    drop_nodes = []
    arc_specs = (
        (-1.6, 8.2,  0.2, 0.26, 1.30),
        ( 1.4, 7.0, -0.3, 0.25, 1.25),
        (-0.5, 5.6, -0.1, 0.24, 1.20),
        ( 1.9, 4.4,  0.3, 0.22, 1.10),
        (-1.3, 3.0,  0.2, 0.21, 1.00),
        ( 0.3, 1.8, -0.2, 0.19, 0.90),
    )
    for i, (dx, dy, dz, sx, sy) in enumerate(arc_specs):
        uv_d = uv_drop if i % 2 == 0 else uv_drop_dk
        dp = cube(f"blood_drop_{i}", [dx - sx, dy - sy * 0.5, dz - sx], [dx + sx, dy + sy * 0.5, dz + sx],
                  six_faces(default_uv=uv_d), origin=[dx, dy, dz], light_emission=15)
        ts = sx * 0.68
        dt = cube(f"blood_tail_{i}", [dx - ts, dy + sy * 0.25, dz - ts], [dx + ts, dy + sy * 0.92, dz + ts],
                  six_faces(default_uv=uv_d), origin=[dx, dy + sy * 0.5, dz], light_emission=15)
        els.extend([dp, dt])
        drop_nodes.append({"name": f"drop_{i}", "origin": [dx, dy, dz], "children": [dp["uuid"], dt["uuid"]]})

    tree = [{"name": "root", "origin": [0, 12, 0], "children": [
        {"name": "eye_hub", "origin": [0, 12, 0], "children": [
            f_t["uuid"], f_b["uuid"], f_l["uuid"], f_r["uuid"], eye_bulge["uuid"], eye_pupil["uuid"],
            {"name": "eyelid_top", "origin": [0, 14.28, 0], "children": [lid_t["uuid"]]},
            {"name": "eyelid_bot", "origin": [0, 9.72, 0], "children": [lid_b["uuid"]]},
        ]},
        {"name": "rear_wing_left", "origin": [1.8, 13.3, -0.42], "children": [p["uuid"] for p in rw_left_els]},
        {"name": "rear_wing_right", "origin": [1.8, 13.3, 0.42], "children": [p["uuid"] for p in rw_right_els]},
        {"name": "blade_grp", "origin": [0, 14.4, 0], "children": [
            b_ric["uuid"], b_sp_lo["uuid"], b_sp_hi["uuid"],
            b_body_lo["uuid"], b_body_hi["uuid"], bl_p["uuid"], b_tip["uuid"],
        ]},
        {"name": "blood_wisp_0", "origin": [-3.35, 18.0, 0.0], "children": [bw_lo["uuid"]]},
        {"name": "blood_wisp_1", "origin": [-4.8, 18.0, 0.0], "children": [bw_hi["uuid"], bw_hi2["uuid"]]},
        *drop_nodes,
    ]}]

    # Clean golden-slit blink at 1.40-1.50s + gentle upward-flicked bat-wing Y-flutter + flowing -X blood wisps!
    tr_idle = {
        "eyelid_top": {
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(1.30, [1.0, 1.0, 1.0]),
                      kf(1.40, [1.0, 11.4, 1.0]), kf(1.50, [1.0, 11.4, 1.0]),
                      kf(1.60, [1.0, 1.0, 1.0]), kf(2.00, [1.0, 1.0, 1.0])],
        },
        "eyelid_bot": {
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(1.30, [1.0, 1.0, 1.0]),
                      kf(1.40, [1.0, 11.4, 1.0]), kf(1.50, [1.0, 11.4, 1.0]),
                      kf(1.60, [1.0, 1.0, 1.0]), kf(2.00, [1.0, 1.0, 1.0])],
        },
        "rear_wing_left": {
            "rotation": [kf(0.0, [0, 0, 0]), kf(1.00, [0, 12, 0]), kf(2.00, [0, 0, 0])],
        },
        "rear_wing_right": {
            "rotation": [kf(0.0, [0, 0, 0]), kf(1.00, [0, -12, 0]), kf(2.00, [0, 0, 0])],
        },
        "blood_wisp_0": {
            "position": [kf(0.0, [0, 0.4, 0]), kf(1.00, [0, -1.6, 0]), kf(2.00, [0, 0.4, 0])],
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(1.00, [0.92, 1.12, 1.0]), kf(2.00, [1.0, 1.0, 1.0])],
        },
        "blood_wisp_1": {
            "position": [kf(0.0, [0, -1.4, 0]), kf(1.00, [0, 0.5, 0]), kf(2.00, [0, -1.4, 0])],
            "scale": [kf(0.0, [0.92, 1.10, 1.0]), kf(1.00, [1.0, 0.96, 1.0]), kf(2.00, [0.92, 1.10, 1.0])],
        },
    }
    for i in range(6):
        if i % 2 == 0:
            tr_idle[f"drop_{i}"] = {
                "position": [kf(0.0, [0, 0.3, 0]), kf(0.50, [0, -1.4, 0]),
                             kf(1.00, [0, -3.4, 0]), kf(1.50, [0, -0.8, 0]), kf(2.00, [0, 0.3, 0])],
                "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(0.50, [0.85, 0.92, 0.85]),
                          kf(1.00, [0.22, 0.35, 0.22]), kf(1.50, [0.95, 1.0, 0.95]), kf(2.00, [1.0, 1.0, 1.0])],
            }
        else:
            tr_idle[f"drop_{i}"] = {
                "position": [kf(0.0, [0, -2.6, 0]), kf(0.50, [0, 0.2, 0]),
                             kf(1.00, [0, -1.6, 0]), kf(1.50, [0, -3.6, 0]), kf(2.00, [0, -2.6, 0])],
                "scale": [kf(0.0, [0.42, 0.55, 0.42]), kf(0.50, [1.05, 1.10, 1.05]),
                          kf(1.00, [0.78, 0.88, 0.78]), kf(1.50, [0.20, 0.32, 0.20]), kf(2.00, [0.42, 0.55, 0.42])],
            }

    save_vfx_bbmodel("tw_vfx_athame_idle", atlas, els, tree, [
        ("idle_blink_drip", 2.00, "loop", tr_idle),
    ])


# ---------------------------------------------------------------------------
# 1. tw_vfx_thread_halo (Passive: vertical circle with 6 square eyes on target — caster-only!)
# ---------------------------------------------------------------------------
def build_thread_halo():
    atlas = VfxAtlas(256)
    uv_active = atlas.add(paint_square_eye_glyph(48, active=True), emit_lum=110, emit_red=170)
    uv_idle = atlas.add(paint_square_eye_glyph(48, active=False), emit_lum=155, emit_red=175)
    uv_ring_v = atlas.add(paint_thin_ring(96, color=hex_rgb("#d7243a"), rim=INK_WINE, width=3), emit_lum=140, emit_red=185)
    uv_ring_g = atlas.add(paint_thin_ring(96, color=hex_rgb("#ffda88"), rim=hex_rgb("#e82448"), width=3), emit_lum=115, emit_red=190)
    uv_thread = atlas.solid(4, 16, hex_rgb("#c81838"), border=INK_WINE, emit=True)
    uv_core_act = atlas.solid(8, 8, hex_rgb("#ffaa33"), border=INK_WINE, emit=True)
    uv_core_idl = atlas.solid(8, 8, hex_rgb("#120618"), border=hex_rgb("#e81c3a"), emit=True)

    els = []
    children = []
    R = 11.2
    for i in range(6):
        ang = math.radians(i * 60.0 - 90.0)
        ox = R * math.cos(ang)
        oy = 14.5 + R * math.sin(ang)
        pz_idle = plane_z(f"halo_eye_idle_{i}", ox - 2.35, oy - 2.35, ox + 2.35, oy + 2.35, 0.0, uv_idle, emit=10)
        pc_idle = cube(f"halo_core_idle_{i}", [ox - 0.50, oy - 0.50, -0.45], [ox + 0.50, oy + 0.50, 0.45],
                       six_faces(default_uv=uv_core_idl), light_emission=10)
        pz_act = plane_z(f"halo_eye_act_{i}", ox - 3.15, oy - 3.15, ox + 3.15, oy + 3.15, 0.10, uv_active, emit=15)
        pc_act = cube(f"halo_core_act_{i}", [ox - 0.80, oy - 0.80, -0.52], [ox + 0.80, oy + 0.80, 0.52],
                      six_faces(default_uv=uv_core_act), light_emission=15)
        els.extend([pz_idle, pc_idle, pz_act, pc_act])
        children.append({"name": f"eye_{i}", "origin": [ox, oy, 0], "children": [
            {"name": f"eye_idle_{i}", "origin": [ox, oy, 0], "children": [pz_idle["uuid"], pc_idle["uuid"]]},
            {"name": f"eye_lit_{i}", "origin": [ox, oy, 0], "children": [pz_act["uuid"], pc_act["uuid"]]},
        ]})

    core_ring_v = plane_z("halo_ring_vertical", -11.2, 3.3, 11.2, 25.7, -0.35, uv_ring_v, emit=12)
    rim_els = []
    for ri in range(12):
        a0 = math.radians(ri * 30.0)
        a1 = math.radians((ri + 1) * 30.0)
        am = 0.5 * (a0 + a1)
        rx = R * math.cos(am)
        ry = 14.5 + R * math.sin(am)
        chord = 2.0 * R * math.sin(math.radians(15.0)) + 0.45
        seg = cube(f"halo_rim_3d_{ri}", [rx - 0.28, ry - chord * 0.5, -0.28], [rx + 0.28, ry + chord * 0.5, 0.28],
                   six_faces(default_uv=uv_thread), origin=[rx, ry, 0.0], rotation=[0, 0, math.degrees(am)], light_emission=12)
        els.append(seg)
        rim_els.append(seg["uuid"])
    ground_ring = plane_y("ground_mark_ring", -11.0, -11.0, 11.0, 11.0, 0.35, uv_ring_g, emit=14)
    els.extend([core_ring_v, ground_ring])
    tree = [{"name": "root", "origin": [0, 14.5, 0], "children": [
        {"name": "halo_wheel", "origin": [0, 14.5, 0], "children": [core_ring_v["uuid"], *rim_els, *children]},
        {"name": "ground_mark_ring", "origin": [0, 0.35, 0], "children": [ground_ring["uuid"]]},
    ]}]

    def make_stack_track(lit_count):
        tr = {
            "halo_wheel": {
                "rotation": [kf(0.0, [0, 0, 0], "linear"),
                             kf(1.0, [0, 0, 180], "linear"),
                             kf(2.0, [0, 0, 360], "linear")],
            },
            "ground_mark_ring": {
                "scale": [kf(0.0, [0.95, 1.0, 0.95]), kf(1.0, [1.06, 1.0, 1.06]), kf(2.0, [0.95, 1.0, 0.95])],
            },
        }
        for i in range(6):
            ph = q20(i * 0.15)
            tr[f"eye_{i}"] = {
                "rotation": [kf(0.0, [0, 0, 0], "linear"),
                             kf(1.0, [0, 0, -180], "linear"),
                             kf(2.0, [0, 0, -360], "linear")],
            }
            if i < lit_count:
                tr[f"eye_idle_{i}"] = {"scale": [kf(0.0, [0, 0, 0], "step"), kf(2.0, [0, 0, 0], "step")]}
                tr[f"eye_lit_{i}"] = {
                    "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(q20(0.45 + ph), [1.18, 1.18, 1.18]),
                              kf(q20(0.95 + ph), [1.0, 1.0, 1.0]), kf(2.0, [1.0, 1.0, 1.0])]
                }
            else:
                tr[f"eye_lit_{i}"] = {"scale": [kf(0.0, [0, 0, 0], "step"), kf(2.0, [0, 0, 0], "step")]}
                tr[f"eye_idle_{i}"] = {"scale": [kf(0.0, [0.92, 0.92, 0.92]), kf(2.0, [0.92, 0.92, 0.92])]}
        return tr

    tr_pulse = {
        "halo_wheel": {"scale": [kf(0.0, [0.85, 0.85, 0.85]), kf(0.10, [1.25, 1.25, 1.25]),
                                 kf(0.25, [1.14, 1.14, 1.14]), kf(0.50, [1.0, 1.0, 1.0])]},
        "ground_mark_ring": {"scale": [kf(0.0, [0.8, 1.0, 0.8]), kf(0.20, [1.3, 1.0, 1.3]), kf(0.50, [1.0, 1.0, 1.0])]},
    }
    for i in range(6):
        tr_pulse[f"eye_idle_{i}"] = {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.50, [0, 0, 0], "step")]}

    anims = [
        ("orbit_loop", 2.00, "loop", make_stack_track(6)),
        ("charge_pulse", 0.50, "once", tr_pulse),
    ]
    for k in range(1, 7):
        anims.append((f"stack_{k}", 2.00, "loop", make_stack_track(k)))

    save_vfx_bbmodel("tw_vfx_thread_halo", atlas, els, tree, anims)


# ---------------------------------------------------------------------------
# 2. tw_vfx_sigil_scroll (LMB: clean Ofuda scroll + slim cream spiral wrap rings, zero card pile!)
# ---------------------------------------------------------------------------
def build_sigil_scroll():
    atlas = VfxAtlas(256)
    uv_card = atlas.add(paint_ofuda_scroll(48, 112), emit_lum=185, emit_red=215)
    uv_trail = atlas.add(paint_sigil_trail(24, 96), emit_lum=135, emit_red=190)
    uv_ring = atlas.add(paint_thin_ring(96, color=hex_rgb("#fff0d4"), rim=hex_rgb("#e89a68"), width=2), emit_lum=115, emit_red=185)

    # 3 distinct vertical tiers of orbiting ofuda cards (tier_1 -> tier_2 -> tier_3!) matching yt_05
    els = []
    orbit_tiers = []
    tier_specs = [
        (0, 11.0, 9.0, 0.0, 8),
        (1, 16.0, 10.2, 60.0, -10),
        (2, 6.2, 9.6, 120.0, 10),
    ]
    for ti, ty, R, ang_off, tilt in tier_specs:
        t_els = []
        for ci in range(2):
            ang = math.radians(ang_off + ci * 180.0)
            cx, cz = math.cos(ang) * R, math.sin(ang) * R
            yaw = -math.degrees(ang) + 90.0
            c_plane = plane_z(f"orbit_card_t{ti}_{ci}", cx - 2.1, ty - 3.6, cx + 2.1, ty + 3.6, cz, uv_card,
                              origin=[cx, ty, cz], rotation=[tilt, yaw, 8 if ci == 0 else -8], emit=14)
            els.append(c_plane)
            t_els.append(c_plane["uuid"])
        orbit_tiers.append({"name": f"orbit_tier_{ti}", "origin": [0, ty, 0], "children": t_els})

    # 3 crisp thin cream-gold spiral rings rising smoothly along target torso (yt_05!)
    ring_nodes = []
    for i, (yy, rr) in enumerate(((4.2, 9.2), (10.2, 9.6), (16.0, 9.2))):
        re_ = plane_y(f"spiral_ring_{i}", -rr, -rr, rr, rr, yy, uv_ring, emit=15)
        els.append(re_)
        ring_nodes.append({"name": f"spiral_ring_{i}", "origin": [0, yy, 0], "children": [re_["uuid"]]})

    tree = [{"name": "root", "origin": [0, 10, 0], "children": [
        {"name": "orbit_cards", "origin": [0, 11, 0], "children": orbit_tiers},
        {"name": "spiral_rings", "origin": [0, 11, 0], "children": ring_nodes},
    ]}]

    def make_tier_anim(count):
        tr = {}
        for ti in range(3):
            if ti < count:
                sgn = 1 if ti % 2 == 0 else -1
                tr[f"orbit_tier_{ti}"] = {
                    "scale": [kf(0.0, [0.95, 0.95, 0.95]), kf(0.60, [1.05, 1.05, 1.05]), kf(1.20, [0.95, 0.95, 0.95])],
                    "rotation": [kf(0.0, [0, 0, 0], "linear"), kf(0.60, [0, sgn * 180, 0], "linear"), kf(1.20, [0, sgn * 360, 0], "linear")],
                }
            else:
                tr[f"orbit_tier_{ti}"] = {"scale": [kf(0.0, [0, 0, 0], "step"), kf(1.20, [0, 0, 0], "step")]}
        for i in range(3):
            if i < count:
                dy = (i - 1) * 3.0
                tr[f"spiral_ring_{i}"] = {
                    "position": [kf(0.0, [0, -dy, 0]), kf(0.60, [0, dy, 0]), kf(1.20, [0, -dy, 0])],
                    "rotation": [kf(0.0, [0, 0, 0], "linear"), kf(0.60, [0, 180, 0], "linear"), kf(1.20, [0, 360, 0], "linear")],
                    "scale": [kf(0.0, [0.90, 1, 0.90]), kf(0.60, [1.08, 1, 1.08]), kf(1.20, [0.90, 1, 0.90])],
                }
            else:
                tr[f"spiral_ring_{i}"] = {"scale": [kf(0.0, [0, 0, 0], "step"), kf(1.20, [0, 0, 0], "step")]}
        return tr

    # Centered flying single talisman card at origin (0, 0, 0) so TW_FlyingSigil uses up=0.0 cleanly!
    fc_card = plane_y("fly_sigil_card", -2.4, -5.4, 2.4, 5.4, 0.0, uv_card, emit=14)
    fc_trail = plane_y("fly_sigil_trail", -1.6, 4.8, 1.6, 16.5, -0.06, uv_trail, emit=14)
    fc_tree = [{"name": "fly_sigil", "origin": [0, 0, 0], "children": [fc_card["uuid"], fc_trail["uuid"]]}]
    fc_anim = {"fly_sigil": {"rotation": [kf(0.0, [0, 0, -8]), kf(0.30, [0, 0, 8]), kf(0.60, [0, 0, -8])]}}
    save_vfx_bbmodel("tw_flying_sigil", atlas, [fc_card, fc_trail], fc_tree, [("flight", 0.60, "loop", fc_anim)])
    save_vfx_bbmodel("tw_vfx_sigil_scroll", atlas, els, tree, [
        ("tier_1", 1.20, "loop", make_tier_anim(1)),
        ("tier_2", 1.20, "loop", make_tier_anim(2)),
        ("tier_3", 1.20, "loop", make_tier_anim(3)),
        ("impact_rings", 1.20, "loop", make_tier_anim(1)),
    ])


# ---------------------------------------------------------------------------
# 3. tw_vfx_crow_hex (RMB: ink splash + crow -> diamond white eye mark -> sharp ribbon vortex + 4-pt stars!)
# ---------------------------------------------------------------------------
def build_crow_hex():
    atlas = VfxAtlas(512)
    wing_img = paint_jagged_wing(96, 48)
    # Right wing flips horizontally so BOTH wings have solid root edge at inner torso side!
    uv_wing_l = atlas.add(wing_img, emit_lum=145, emit_red=195)
    uv_wing_r = atlas.add(wing_img.transpose(Image.Transpose.FLIP_LEFT_RIGHT), emit_lum=145, emit_red=195)
    uv_slash = atlas.add(paint_sweeping_arc_ribbon(128, 56), emit_lum=125, emit_red=185)
    uv_needle = atlas.add(paint_slash_crescent(96, 28), emit_lum=125, emit_red=185)
    uv_mark = atlas.add(paint_hex_mark(64), emit_lum=120, emit_red=185)
    uv_body = atlas.solid(16, 20, hex_rgb("#420612"), border=hex_rgb("#1a020a"), hi_top=hex_rgb("#e81c3a"))
    uv_head = atlas.solid(12, 12, hex_rgb("#68081c"), border=hex_rgb("#1a020a"), hi_top=hex_rgb("#ff2a55"))
    uv_beak = atlas.solid(8, 8, GOLD_BRT, border=GOLD_DK, emit=True)
    uv_eye = atlas.solid(4, 4, PURE_WHITE, emit=True)
    uv_tail = atlas.add(paint_crow_tail_fan(48, 64), emit_lum=155, emit_red=200)
    uv_star = atlas.add(paint_star_flare(48, hex_rgb("#ff4060"), PURE_WHITE), emit_lum=105, emit_red=195)
    uv_det_eye = atlas.add(paint_eye_frame_plate(64, GOLD_BRT), emit_lum=115, emit_red=180)
    uv_det_ring = atlas.add(paint_thin_ring(96, color=hex_rgb("#ff2454"), rim=hex_rgb("#7a0620"), width=4), emit_lum=115, emit_red=185)

    els = []
    # Sleek tapered crow body: torso -> neck -> crown -> hooked golden beak
    chest = cube("crow_chest", [-2.7, 8.2, -4.6], [2.7, 12.6, 1.4], six_faces(default_uv=uv_body), light_emission=10)
    rump = cube("crow_rump", [-1.9, 8.9, 0.8], [1.9, 11.8, 6.2], six_faces(default_uv=uv_body), light_emission=10)
    tail_root = cube("crow_tail_root", [-1.6, 9.5, 5.2], [1.6, 11.2, 8.2], six_faces(default_uv=uv_body), light_emission=10)
    neck = cube("crow_neck", [-2.0, 9.2, -6.2], [2.0, 12.4, -3.6], six_faces(default_uv=uv_body),
                origin=[0, 10.8, -4.4], rotation=[12, 0, 0], light_emission=11)
    head = cube("crow_head", [-1.7, 9.9, -8.8], [1.7, 12.9, -5.2], six_faces(default_uv=uv_head), light_emission=12)
    crown = cube("crow_crown", [-1.2, 12.2, -8.2], [1.2, 13.5, -5.8], six_faces(default_uv=uv_head),
                 origin=[0, 12.6, -7.0], rotation=[-18, 0, 0], light_emission=12)
    beak_u = cube("crow_beak", [-0.75, 10.4, -11.6], [0.75, 11.6, -8.4], six_faces(default_uv=uv_beak), light_emission=15)
    beak_tip = cube("crow_beak_hook", [-0.45, 9.8, -12.6], [0.45, 10.9, -11.0], six_faces(default_uv=uv_beak),
                    origin=[0, 10.8, -11.3], rotation=[-24, 0, 0], light_emission=15)
    eye_l = cube("crow_eye_l", [-1.85, 11.1, -7.8], [-1.45, 11.8, -6.9], six_faces(default_uv=uv_eye), light_emission=15)
    eye_r = cube("crow_eye_r", [1.45, 11.1, -7.8], [1.85, 11.8, -6.9], six_faces(default_uv=uv_eye), light_emission=15)
    # 3D beveled leading-edge wing spars + overlapping feathered planes (continuous in ALL ortho views & clay!)
    wl_sp1 = cube("wing_spar_l1", [-12.2, 10.85, -3.2], [-1.6, 11.55, -2.0], six_faces(default_uv=uv_body),
                  origin=[-2.0, 11.2, 0.0], rotation=[0, 0, -6], light_emission=10)
    wl_sp2 = cube("wing_spar_l2", [-22.2, 10.95, -2.5], [-11.2, 11.45, -1.6], six_faces(default_uv=uv_head),
                  origin=[-11.8, 11.2, 0.0], rotation=[0, 0, -18], light_emission=12)
    wr_sp1 = cube("wing_spar_r1", [1.6, 10.85, -3.2], [12.2, 11.55, -2.0], six_faces(default_uv=uv_body),
                  origin=[2.0, 11.2, 0.0], rotation=[0, 0, 6], light_emission=10)
    wr_sp2 = cube("wing_spar_r2", [11.2, 10.95, -2.5], [22.2, 11.45, -1.6], six_faces(default_uv=uv_head),
                  origin=[11.8, 11.2, 0.0], rotation=[0, 0, 18], light_emission=12)
    wl1 = plane_y("crow_wing_l_inner", -12.6, -4.6, -1.2, 5.2, 11.2, uv_wing_l, origin=[-2.0, 11.2, 0.0], rotation=[0, 0, -6])
    wl2 = plane_y("crow_wing_l_tip", -23.0, -3.6, -10.8, 5.2, 11.2, uv_wing_l, origin=[-11.8, 11.2, 0.0], rotation=[0, 0, -18])
    wr1 = plane_y("crow_wing_r_inner", 1.2, -4.6, 12.6, 5.2, 11.2, uv_wing_r, origin=[2.0, 11.2, 0.0], rotation=[0, 0, 6])
    wr2 = plane_y("crow_wing_r_tip", 10.8, -3.6, 23.0, 5.2, 11.2, uv_wing_r, origin=[11.8, 11.2, 0.0], rotation=[0, 0, 18])
    # Solid-root forked tail fan welded squarely over tail_root (z=3.2..15.5, ZERO gap!)
    tail_l = plane_y("crow_tail_l", -3.8, 3.2, 0.4, 15.5, 10.35, uv_tail, origin=[-0.8, 10.35, 5.2], rotation=[0, -12, 0], emit=14)
    tail_r = plane_y("crow_tail_r", -0.4, 3.2, 3.8, 15.5, 10.35, uv_tail, origin=[0.8, 10.35, 5.2], rotation=[0, 12, 0], emit=14)
    els.extend([chest, rump, tail_root, neck, head, crown, beak_u, beak_tip, eye_l, eye_r,
                wl_sp1, wl_sp2, wr_sp1, wr_sp2, wl1, wl2, wr1, wr2, tail_l, tail_r])

    # 4 fierce sweeping crimson ink-splash waves behind launching crow (video 00:26.0!)
    sp_els = []
    for si, (ox, oy, rz) in enumerate(((-6.5, 13.0, 22), (6.5, 13.0, -22), (-4.5, 7.2, -18), (4.5, 7.2, 18))):
        sp = plane_y(f"launch_needle_{si}", ox - 2.6, 2.0, ox + 2.6, 22.0, oy, uv_slash,
                     origin=[ox, oy, 11.5], rotation=[0, 90, rz], emit=15)
        els.append(sp)
        sp_els.append(sp["uuid"])

    mark_f = plane_z("vfx_hex_mark_f", -4.8, 9.9, 4.8, 19.5, 0.0, uv_mark, emit=15)
    mark_s = plane_x("vfx_hex_mark_s", 9.9, -4.8, 19.5, 4.8, 0.0, uv_mark, emit=15)
    els.extend([mark_f, mark_s])

    # Detonation vortex: 8 BOLD sweeping feathered crimson crescent arcs + 4 pixel 4-point white-red stars!
    s_nodes = []
    for i in range(8):
        yaw = i * 45.0
        rad = math.radians(yaw)
        cx, cz = math.sin(rad) * 5.8, math.cos(rad) * 5.8
        pitch = 26.0 if i % 2 == 0 else -26.0
        roll = 18.0 if (i // 2) % 2 == 0 else -18.0
        sl = plane_z(f"vfx_det_slash_{i}", cx - 18.0, 4.4 + (i % 3) * 1.6, cx + 18.0, 16.4 + (i % 3) * 1.6, cz, uv_slash,
                     origin=[cx, 10.4 + (i % 3) * 1.6, cz], rotation=[pitch, yaw, roll], emit=15)
        els.append(sl)
        s_nodes.append({"name": f"vfx_det_slash_{i}", "origin": [0, 10.0, 0], "children": [sl["uuid"]]})

    st_nodes = []
    for i in range(4):
        ang = math.radians(i * 90.0 + 45.0)
        sx, sz = math.cos(ang) * 12.0, math.sin(ang) * 12.0
        sy = 13.0 if i % 2 == 0 else 8.0
        st = plane_z(f"vfx_det_star_{i}", sx - 3.8, sy - 3.8, sx + 3.8, sy + 3.8, sz, uv_star,
                     origin=[sx, sy, sz], rotation=[0, -i * 90.0, 0], emit=15)
        els.append(st)
        st_nodes.append({"name": f"vfx_det_star_{i}", "origin": [sx, sy, sz], "children": [st["uuid"]]})

    core_z = plane_z("vfx_det_core_z", -5.2, 4.8, 5.2, 15.2, 0.0, uv_star, emit=15)
    core_x = plane_x("vfx_det_core_x", 4.8, -5.2, 15.2, 5.2, 0.0, uv_star, emit=15)
    det_eye_core = cube("vfx_det_eye_core", [-5.4, 4.6, -5.4], [5.4, 15.4, 5.4], six_faces(default_uv=uv_det_eye), light_emission=15)
    det_ring = plane_y("vfx_det_ground_ring", -20.0, -20.0, 20.0, 20.0, 0.4, uv_det_ring, emit=15)
    els.extend([core_z, core_x, det_eye_core, det_ring])

    tree = [{"name": "root", "origin": [0, 10, 0], "children": [
        {"name": "crow_core", "origin": [0, 10, 0], "children": [
            chest["uuid"], rump["uuid"], tail_root["uuid"], neck["uuid"], head["uuid"], crown["uuid"],
            beak_u["uuid"], beak_tip["uuid"], eye_l["uuid"], eye_r["uuid"], tail_l["uuid"], tail_r["uuid"],
            {"name": "wing_l", "origin": [-2.0, 11.2, 0], "children": [
                wl_sp1["uuid"], wl1["uuid"],
                {"name": "wing_l_tip", "origin": [-11.8, 11.2, 0], "children": [wl_sp2["uuid"], wl2["uuid"]]}
            ]},
            {"name": "wing_r", "origin": [2.0, 11.2, 0], "children": [
                wr_sp1["uuid"], wr1["uuid"],
                {"name": "wing_r_tip", "origin": [11.8, 11.2, 0], "children": [wr_sp2["uuid"], wr2["uuid"]]}
            ]},
        ]},
        {"name": "launch_splash", "origin": [0, 10, 11.5], "children": sp_els},
        {"name": "hex_mark", "origin": [0, 14.7, 0], "children": [mark_f["uuid"], mark_s["uuid"]]},
        {"name": "detonate_vortex", "origin": [0, 10, 0], "children": [
            core_z["uuid"], core_x["uuid"],
            {"name": "det_eye_pop", "origin": [0, 10.0, 0], "children": [det_eye_core["uuid"]]},
            {"name": "det_ground_ring", "origin": [0, 0.4, 0], "children": [det_ring["uuid"]]},
            *s_nodes, *st_nodes,
        ]},
    ]}]

    hide = lambda ln: {"scale": [kf(0.0, [0, 0, 0], "step"), kf(ln, [0, 0, 0], "step")]}
    tr_flight = {
        "hex_mark": hide(0.50),
        "detonate_vortex": hide(0.50),
        "launch_splash": hide(0.50),
        "crow_core": {"position": [kf(0.0, [0, 0, 0]), kf(0.25, [0, 1.4, 0]), kf(0.50, [0, 0, 0])]},
        "wing_l": {"rotation": [kf(0.0, [0, 0, -24]), kf(0.25, [0, 0, 18]), kf(0.50, [0, 0, -24])]},
        "wing_r": {"rotation": [kf(0.0, [0, 0, 24]), kf(0.25, [0, 0, -18]), kf(0.50, [0, 0, 24])]},
        "wing_l_tip": {"rotation": [kf(0.0, [0, 0, -12]), kf(0.25, [0, 0, 20]), kf(0.50, [0, 0, -12])]},
        "wing_r_tip": {"rotation": [kf(0.0, [0, 0, 12]), kf(0.25, [0, 0, -20]), kf(0.50, [0, 0, 12])]},
    }
    tr_mark = {
        "crow_core": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(1.00, [0, 0, 0], "step")]},
        "launch_splash": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(1.00, [0, 0, 0], "step")]},
        "detonate_vortex": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(1.00, [0, 0, 0], "step")]},
        "hex_mark": {
            "position": [kf(0.0, [0, 0, 0]), kf(0.50, [0, 1.8, 0]), kf(1.00, [0, 0, 0])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.50, [0, 180, 0]), kf(1.00, [0, 360, 0])],
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(0.50, [1.22, 1.22, 1.22]), kf(1.00, [1.0, 1.0, 1.0])],
        },
    }
    # Extended 0.85s readable vortex burst (yt_08!) -> crisp collapse to 0.0
    tr_det = {
        "crow_core": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.85, [0, 0, 0], "step")]},
        "launch_splash": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.85, [0, 0, 0], "step")]},
        "hex_mark": {"scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(0.10, [1.25, 1.25, 1.25]),
                               kf(0.20, [0, 0, 0], "step"), kf(0.85, [0, 0, 0], "step")]},
        "detonate_vortex": {
            "scale": [kf(0.0, [0.55, 0.55, 0.55]), kf(0.15, [1.85, 1.45, 1.85]),
                      kf(0.35, [2.75, 2.05, 2.75]), kf(0.60, [2.35, 1.75, 2.35]),
                      kf(0.75, [0.75, 0.55, 0.75]), kf(0.85, [0.0, 0.0, 0.0])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.35, [0, 165, 0]), kf(0.85, [0, 380, 0])],
        },
        "det_eye_pop": {
            "scale": [kf(0.0, [0.25, 0.25, 0.25]), kf(0.15, [1.35, 1.35, 1.35]),
                      kf(0.50, [1.10, 1.10, 1.10]), kf(0.75, [0.0, 0.0, 0.0]), kf(0.85, [0.0, 0.0, 0.0])],
        },
        "det_ground_ring": {
            "scale": [kf(0.0, [0.3, 1.0, 0.3]), kf(0.25, [1.75, 1.0, 1.75]),
                      kf(0.65, [2.05, 1.0, 2.05]), kf(0.85, [0.0, 1.0, 0.0])],
        },
    }
    tr_launch_wave = {
        "crow_core": hide(0.45),
        "hex_mark": hide(0.45),
        "detonate_vortex": hide(0.45),
        "launch_splash": {
            "position": [kf(0.0, [0, 0, 4.0]), kf(0.20, [0, 0, -6.0]), kf(0.45, [0, 0, -14.0])],
            "scale": [kf(0.0, [0.55, 0.55, 0.55]), kf(0.15, [1.95, 1.50, 1.95]),
                      kf(0.30, [1.60, 1.25, 1.60]), kf(0.45, [0.0, 0.0, 0.0])],
        },
    }
    for i in range(8):
        t0 = q20((i % 4) * 0.05 + 0.05)
        tr_det[f"vfx_det_slash_{i}"] = {
            "scale": [kf(0.0, [0.45, 0.45, 0.45]), kf(q20(t0 + 0.10), [1.30, 1.30, 1.30]),
                      kf(0.70, [0.85, 0.85, 0.85]), kf(0.85, [0.0, 0.0, 0.0])],
        }
    for i in range(4):
        tr_det[f"vfx_det_star_{i}"] = {
            "scale": [kf(0.0, [0.25, 0.25, 0.25]), kf(q20(0.10 + i * 0.05), [1.35, 1.35, 1.35]),
                      kf(0.70, [0.78, 0.78, 0.78]), kf(0.85, [0.0, 0.0, 0.0])],
        }

    save_vfx_bbmodel("tw_vfx_crow_hex", atlas, els, tree, [
        ("flight", 0.50, "loop", tr_flight),
        ("hex_mark_loop", 1.00, "loop", tr_mark),
        ("detonate", 0.85, "once", tr_det),
        ("launch_wave", 0.45, "once", tr_launch_wave),
    ])


# ---------------------------------------------------------------------------
# 4. tw_vfx_eldritch_elixirs (3 outlined bottles + cylindrical red shockwave ring!)
# ---------------------------------------------------------------------------
def make_flask_tex(atlas, c_top, c_bot, c_hi):
    fl_img = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    fd = ImageDraw.Draw(fl_img)
    # Bold glowing white cel outline + bright tinted inner glass frame (video 00:39, 00:46!)
    fd.rectangle([0, 0, 15, 15], fill=(255, 255, 255, 255))
    fd.rectangle([1, 1, 14, 14], fill=(*c_hi, 255))
    fd.rectangle([2, 2, 13, 13], fill=(*c_bot, 255))
    for py in range(2, 14):
        col = lerp_rgb(c_top, c_bot, (py - 2) / 11.0)
        fd.line([(2, py), (13, py)], fill=(*col, 255))
    fd.rectangle([2, 2, 13, 3], fill=(*c_hi, 255))
    fd.rectangle([3, 4, 5, 7], fill=(255, 255, 255, 255))
    fd.rectangle([4, 8, 4, 9], fill=(255, 255, 255, 255))
    return atlas.add(fl_img, emit_lum=145, emit_red=185)


def build_flying_flasks():
    # One centered chunky bottle per projectile. Impact animations stay in the shared model.
    atlas = VfxAtlas(64)

    uv_cork = atlas.solid(8, 8, hex_rgb("#a0522d"), border=INK_BRN)
    uv_neck = atlas.solid(8, 6, hex_rgb("#ffffff"), border=hex_rgb("#b8b2c4"), emit=True)
    for kind, colors in {
        "ice": ("#68e0d8", "#1c6870", "#bafaf2"),
        "blood": ("#ff3868", "#880624", "#ff9ab8"),
        "magma": ("#ffaa33", "#9c2d10", "#ffe488"),
        "void": ("#ab66ff", "#411070", "#efd0ff"),
    }.items():
        liquid = make_flask_tex(atlas, *(hex_rgb(c) for c in colors))
        parts = [
            cube("body", [-3.6, -3.6, -3.6], [3.6, 3.6, 3.6], six_faces(default_uv=liquid), light_emission=15),
            cube("neck", [-1.8, 3.6, -1.8], [1.8, 5.4, 1.8], six_faces(default_uv=uv_neck), light_emission=12),
            cube("cork", [-2.1, 5.4, -2.1], [2.1, 7.2, 2.1], six_faces(default_uv=uv_cork)),
        ]
        tree = [{"name": "root", "origin": [0,0,0], "children": [p["uuid"] for p in parts]}]
        spin = {"root": {"rotation": [kf(i * 0.15, [90*i,0,15], "linear") for i in range(5)]}}
        save_vfx_bbmodel("tw_flask_" + kind, atlas, parts, tree, [("spin", 0.6, "loop", spin)])


def build_eldritch_elixirs():
    atlas = VfxAtlas(512)

    uv_cork = atlas.solid(8, 8, hex_rgb("#a0522d"), border=INK_BRN)
    uv_neck = atlas.solid(8, 6, hex_rgb("#ffffff"), border=hex_rgb("#b8b2c4"), emit=True)
    uv_liq_cyan = make_flask_tex(atlas, hex_rgb("#68e0d8"), hex_rgb("#1c6870"), hex_rgb("#bafaf2"))
    uv_liq_red = make_flask_tex(atlas, hex_rgb("#ff3868"), hex_rgb("#880624"), hex_rgb("#ff9ab8"))
    uv_liq_org = make_flask_tex(atlas, hex_rgb("#ffaa33"), hex_rgb("#9c2d10"), hex_rgb("#ffe488"))

    uv_ice = atlas.add(paint_ice_crystal(32, 64), emit_lum=150)
    uv_frost = atlas.add(paint_ice_puddle(96), emit_lum=210)
    uv_red_pool = atlas.add(paint_red_blood_pool(128), emit_lum=155, emit_red=195)
    uv_red_wall_out = atlas.add(paint_red_shockwave_wall(24, 32, is_inner=False), emit_lum=135, emit_red=185)
    uv_red_wall_in = atlas.add(paint_red_shockwave_wall(24, 32, is_inner=True), emit_lum=145, emit_red=195)
    uv_red_fin = atlas.add(paint_sweeping_arc_ribbon(64, 32, hex_rgb("#ff2a55"), INK_WINE, hex_rgb("#ffe0ec")), emit_lum=130, emit_red=185)
    uv_magma = atlas.add(paint_magma_chunk(24), emit_lum=125)
    uv_magma_disc = atlas.add(paint_magma_ground_disc(96), emit_lum=150)
    uv_void_shard = atlas.add(paint_void_crystal(24, 56), emit_lum=145)
    uv_void_disc = atlas.add(paint_void_rift_disc(96), emit_lum=165)
    uv_void_eye = atlas.add(paint_eye_frame_plate(64, VOID_CORE), emit_lum=145)

    els = []
    # 3 BIG blocky potion bottles with glowing white outlines & brown corks in dynamic arc (f_00_46.png!)
    flask_els = []
    for nm, fx, fy, fz, rz, uv_l in (
        ("red", -9.5, 16.0, 2.0, 18, uv_liq_red),
        ("cyan", 0.0, 20.0, -2.5, -6, uv_liq_cyan),
        ("orange", 9.5, 15.5, 1.5, -22, uv_liq_org),
    ):
        fc = cube(f"flask_{nm}_body", [fx - 3.0, fy - 3.0, fz - 3.0], [fx + 3.0, fy + 3.0, fz + 3.0],
                  six_faces(default_uv=uv_l), origin=[fx, fy, fz], rotation=[12, 0, rz], light_emission=15)
        fn = cube(f"flask_{nm}_neck", [fx - 1.5, fy + 2.6, fz - 1.5], [fx + 1.5, fy + 4.8, fz + 1.5],
                  six_faces(default_uv=uv_neck), origin=[fx, fy, fz], rotation=[12, 0, rz], light_emission=12)
        fk = cube(f"flask_{nm}_cork", [fx - 1.7, fy + 4.4, fz - 1.7], [fx + 1.7, fy + 6.4, fz + 1.7],
                  six_faces(default_uv=uv_cork), origin=[fx, fy, fz], rotation=[12, 0, rz])
        els.extend([fc, fn, fk])
        flask_els.extend([fc["uuid"], fn["uuid"], fk["uuid"]])

    # Burst 1: Cyan Ice Crystal Cluster + larger pale-cyan cracked frost puddle (yt_10!)
    ice_patch = plane_y("ice_frost_patch", -17.0, -17.0, 17.0, 17.0, 0.3, uv_frost, emit=14)
    ice_nodes = []
    heights = [14.5, 10.6, 17.0, 9.8, 15.6, 11.8]
    tilts = [34.0, 42.0, 26.0, 44.0, 30.0, 38.0]
    for i in range(6):
        ang = math.radians(i * 60.0 + (8 if i % 2 else -5))
        cx, cz = math.cos(ang) * (10.2 + (i % 2) * 1.6), math.sin(ang) * (10.2 + (i % 2) * 1.6)
        h_tot = heights[i]
        h1, h2 = h_tot * 0.44, h_tot * 0.78
        t_deg = tilts[i]
        rx, rz = math.sin(ang) * t_deg, -math.cos(ang) * t_deg
        sp_base = cube(f"ice_base_{i}", [cx - 1.7, 0.0, cz - 1.7], [cx + 1.7, h1, cz + 1.7],
                       six_faces(default_uv=uv_ice), origin=[cx, 0.4, cz], rotation=[rx, 0, rz], light_emission=12)
        sp_mid = cube(f"ice_mid_{i}", [cx - 1.05, h1 - 0.8, cz - 1.05], [cx + 1.05, h2, cz + 1.05],
                      six_faces(default_uv=uv_ice), origin=[cx, 0.4, cz], rotation=[rx, 0, rz], light_emission=14)
        sp_tip = cube(f"ice_tip_{i}", [cx - 0.50, h2 - 0.8, cz - 0.50], [cx + 0.50, h_tot, cz + 0.50],
                      six_faces(default_uv=uv_ice), origin=[cx, 0.4, cz], rotation=[rx, 0, rz], light_emission=15)
        els.extend([sp_base, sp_mid, sp_tip])
        ice_nodes.append({"name": f"ice_{i}", "origin": [cx, 0.4, cz], "children": [sp_base["uuid"], sp_mid["uuid"], sp_tip["uuid"]]})
    els.append(ice_patch)

    # Burst 2: FILLED glowing crimson-magenta blood pool + raised cylindrical shockwave ring (yt_12!)
    rb_ring = plane_y("red_blood_pool", -15.5, -15.5, 15.5, 15.5, 0.32, uv_red_pool, emit=15)
    rb_mound_1 = cube("red_blood_mound_1", [-7.5, 0.25, -7.5], [7.5, 2.2, 7.5],
                      six_faces({"up": uv_red_pool}, default_uv=uv_red_wall_in), light_emission=15)
    rb_mound_1b = cube("red_blood_mound_1b", [-7.5, 0.25, -7.5], [7.5, 2.15, 7.5],
                       six_faces({"up": uv_red_pool}, default_uv=uv_red_wall_in),
                       origin=[0, 1.1, 0], rotation=[0, 45, 0], light_emission=15)
    rb_mound_2 = cube("red_blood_mound_2", [-4.4, 1.6, -4.4], [4.4, 3.8, 4.4],
                      six_faces({"up": uv_red_pool}, default_uv=uv_red_wall_in),
                      origin=[0, 2.7, 0], rotation=[0, 22.5, 0], light_emission=15)
    rb_top_pool = plane_y("red_blood_top_pool", -12.4, -12.4, 12.4, 12.4, 5.0, uv_red_pool, emit=15)
    rb_cols = [rb_mound_1["uuid"], rb_mound_1b["uuid"], rb_mound_2["uuid"], rb_top_pool["uuid"]]
    els.extend([rb_mound_1, rb_mound_1b, rb_mound_2, rb_top_pool])
    for i in range(8):
        yaw = i * 45.0
        rad = math.radians(yaw)
        lx, lz = math.sin(rad) * 13.0, math.cos(rad) * 13.0
        w_out = cube(f"red_cyl_out_{i}", [lx - 5.4, 0.2, lz - 0.72], [lx + 5.4, 5.3, lz + 0.72],
                     six_faces(default_uv=uv_red_wall_out), origin=[lx, 2.75, lz], rotation=[10, yaw, 0], light_emission=15)
        ix, iz = math.sin(rad) * 11.2, math.cos(rad) * 11.2
        w_in = cube(f"red_cyl_in_{i}", [ix - 4.6, 0.2, iz - 0.48], [ix + 4.6, 4.8, iz + 0.48],
                    six_faces(default_uv=uv_red_wall_in), origin=[ix, 2.5, iz], rotation=[10, yaw, 0], light_emission=15)
        els.extend([w_out, w_in])
        rb_cols.extend([w_out["uuid"], w_in["uuid"]])
    for i in range(4):
        yaw = i * 90.0 + 45.0
        rad = math.radians(yaw)
        fx, fz = math.sin(rad) * 9.4, math.cos(rad) * 9.4
        fin = plane_z(f"red_splash_fin_{i}", fx - 5.4, 0.3, fx + 5.4, 3.8, fz, uv_red_fin,
                      origin=[fx, 2.05, fz], rotation=[-45, yaw, 0], emit=15)
        els.append(fin)
        rb_cols.append(fin["uuid"])
    els.append(rb_ring)

    # Burst 3: Orange Magma Shards scattering brightly on ground over charred ember disc (yt_12!)
    mag_disc = plane_y("magma_scorch_disc", -15.5, -15.5, 15.5, 15.5, 0.35, uv_magma_disc, emit=15)
    mag_specs = [
        (0.3, 5.5, 2.6, 2.6), (1.4, 9.8, 5.2, 2.2), (2.3, 6.8, 3.2, 2.4),
        (3.5, 11.0, 5.8, 2.1), (4.6, 6.2, 2.0, 2.8), (5.5, 9.2, 4.4, 2.3),
    ]
    mag_nodes = []
    for i, (ang, r_m, h_m, s_m) in enumerate(mag_specs):
        mx, mz = math.cos(ang) * r_m, math.sin(ang) * r_m
        mc = cube(f"magma_chunk_{i}", [mx - s_m, h_m - s_m, mz - s_m], [mx + s_m, h_m + s_m, mz + s_m],
                  six_faces(default_uv=uv_magma), origin=[mx, h_m, mz], rotation=[20 * (i % 3), i * 42, 14], light_emission=15)
        els.append(mc)
        mag_nodes.append({"name": f"magma_{i}", "origin": [mx, h_m, mz], "children": [mc["uuid"]]})
    els.append(mag_disc)

    # Burst 4: Bespoke Eldritch Void Rift
    v_disc = plane_y("void_rift_disc", -15.5, -15.5, 15.5, 15.5, 0.35, uv_void_disc, emit=15)
    v_prism_core = cube("void_eye_prism", [-3.0, 6.4, -3.0], [3.0, 12.4, 3.0], six_faces(default_uv=uv_void_eye),
                        origin=[0, 9.4, 0], rotation=[25, 45, 25], light_emission=15)
    v_nodes = []
    for i in range(4):
        ang = math.radians(i * 90.0 + 45.0)
        vx, vz = math.cos(ang) * 11.2, math.sin(ang) * 11.2
        rx, rz = -math.sin(ang) * 26.0, math.cos(ang) * 26.0
        vs_b = cube(f"void_mono_{i}", [vx - 1.5, 0.2, vz - 1.5], [vx + 1.5, 9.6, vz + 1.5],
                    six_faces(default_uv=uv_void_shard), origin=[vx, 0.6, vz], rotation=[rx, i * 45, rz], light_emission=15)
        els.append(vs_b)
        v_nodes.append({"name": f"void_{i}", "origin": [vx, 0.6, vz], "children": [vs_b["uuid"]]})
    els.extend([v_disc, v_prism_core])

    tree = [{"name": "root", "origin": [0, 6, 0], "children": [
        {"name": "flask_group", "origin": [0, 17, 0], "children": flask_els},
        {"name": "burst_ice", "origin": [0, 1, 0], "children": [ice_patch["uuid"], *ice_nodes]},
        {"name": "burst_red", "origin": [0, 0.3, 0], "children": [rb_ring["uuid"], *rb_cols]},
        {"name": "burst_magma", "origin": [0, 1, 0], "children": [mag_disc["uuid"], *mag_nodes]},
        {"name": "burst_void", "origin": [0, 1, 0], "children": [v_disc["uuid"], v_prism_core["uuid"], *v_nodes]},
    ]}]

    hide = lambda ln: {"scale": [kf(0.0, [0, 0, 0], "step"), kf(ln, [0, 0, 0], "step")]}
    tr_throw = {
        "burst_ice": hide(0.60), "burst_red": hide(0.60), "burst_magma": hide(0.60), "burst_void": hide(0.60),
        "flask_group": {
            "position": [kf(0.0, [0, -1.5, 0]), kf(0.30, [0, 3.0, 0]), kf(0.60, [0, -1.5, 0])],
            "rotation": [kf(0.0, [0, 0, -10]), kf(0.30, [0, 12, 10]), kf(0.60, [0, 0, -10])],
        },
    }
    tr_ice = {
        "flask_group": hide(1.80), "burst_red": hide(1.80), "burst_magma": hide(1.80), "burst_void": hide(1.80),
        "burst_ice": {"scale": [kf(0.0, [0.35, 0.15, 0.35]), kf(0.20, [1.22, 1.22, 1.22]),
                                kf(1.45, [1.15, 1.05, 1.15]), kf(1.65, [0.55, 0.35, 0.55]), kf(1.80, [0, 0, 0])]},
    }
    for i in range(6):
        t0 = q20((i + 1) * 0.05)
        tr_ice[f"ice_{i}"] = {"scale": [kf(0.0, [0.15, 0.08, 0.15]), kf(t0, [0.45, 0.45, 0.45]),
                                        kf(q20(t0 + 0.15), [1.20, 1.30, 1.20]), kf(1.45, [1.05, 1.10, 1.05]),
                                        kf(1.80, [0, 0, 0])]}

    # Cylindrical red-pink luminous blood basin holds full readable height through 1.45s then collapses!
    tr_red = {
        "flask_group": hide(1.80), "burst_ice": hide(1.80), "burst_magma": hide(1.80), "burst_void": hide(1.80),
        "burst_red": {
            "scale": [kf(0.0, [0.35, 0.45, 0.35]), kf(0.20, [1.18, 1.12, 1.18]),
                      kf(1.45, [1.34, 1.0, 1.34]), kf(1.65, [1.40, 0.40, 1.40]), kf(1.80, [1.42, 0.0, 1.42])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(1.80, [0, 120, 0])],
        },
    }
    tr_magma = {
        "flask_group": hide(1.80), "burst_ice": hide(1.80), "burst_red": hide(1.80), "burst_void": hide(1.80),
        "burst_magma": {"scale": [kf(0.0, [0.35, 0.35, 0.35]), kf(0.20, [1.25, 1.25, 1.25]),
                                  kf(1.45, [1.12, 1.0, 1.12]), kf(1.65, [0.55, 0.35, 0.55]), kf(1.80, [0, 0, 0])]},
    }
    for i, (ang, r_m, h_m, _) in enumerate(mag_specs):
        ca, sa = math.cos(ang), math.sin(ang)
        tr_magma[f"magma_{i}"] = {
            "position": [
                kf(0.0, [0, -h_m * 0.5, 0]),
                kf(0.25, [ca * 3.0, 6.2, sa * 3.0]),
                kf(0.60, [ca * 5.2, -h_m * 0.42, sa * 5.2]),
                kf(1.00, [ca * 6.0, 1.6, sa * 6.0]),
                kf(1.45, [ca * 6.6, -h_m * 0.48, sa * 6.6]),
                kf(1.80, [ca * 7.2, -h_m * 0.65, sa * 7.2]),
            ],
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.60, [140, 60, 40]), kf(1.45, [280, 140, 100]), kf(1.80, [320, 160, 120])],
        }
    tr_void = {
        "flask_group": hide(1.80), "burst_ice": hide(1.80), "burst_red": hide(1.80), "burst_magma": hide(1.80),
        "burst_void": {
            "scale": [kf(0.0, [0.25, 0.25, 0.25]), kf(0.20, [1.26, 1.20, 1.26]),
                      kf(1.45, [1.14, 1.12, 1.14]), kf(1.65, [0.50, 0.35, 0.50]), kf(1.80, [0, 0, 0])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(1.80, [0, -240, 0])],
        },
    }

    save_vfx_bbmodel("tw_vfx_eldritch_elixirs", atlas, els, tree, [
        ("throw_spin", 0.60, "loop", tr_throw),
        ("burst_cyan_ice", 1.80, "once", tr_ice),
        ("burst_red_blood", 1.80, "once", tr_red),
        ("burst_orange_magma", 1.80, "once", tr_magma),
        ("burst_void_hex", 1.80, "once", tr_void),
    ])


# ---------------------------------------------------------------------------
# 5. tw_vfx_doomspike (Shift+LMB: 3 crimson eye-seal thorn-lances + trailing flame plumes — video 00:50-01:01!)
# ---------------------------------------------------------------------------
def build_doomspike():
    atlas = VfxAtlas(512)
    uv_head = atlas.add(paint_doomspike_head(64), emit_lum=110, emit_red=175)
    tail_img_h = paint_doomspike_flame_tail(128, 40)
    uv_tail_ve = atlas.add(tail_img_h.transpose(Image.Transpose.FLIP_LEFT_RIGHT), emit_lum=125, emit_red=180)
    uv_tail_vw = atlas.add(tail_img_h, emit_lum=125, emit_red=180)
    uv_tail_h = atlas.add(tail_img_h.rotate(-90, expand=True), emit_lum=125, emit_red=180)
    uv_flame = atlas.add(paint_hover_flame(48), emit_lum=120, emit_red=185)
    wake_img = paint_doomspike_wake_ribbon(128, 36)
    uv_wake_ve = atlas.add(wake_img.transpose(Image.Transpose.FLIP_LEFT_RIGHT), emit_lum=125, emit_red=180)
    uv_wake_vw = atlas.add(wake_img, emit_lum=125, emit_red=180)
    uv_wake_h = atlas.add(wake_img.rotate(-90, expand=True), emit_lum=125, emit_red=180)
    uv_tip = atlas.solid(8, 16, hex_rgb("#e81c3a"), border=INK_WINE, hi_top=hex_rgb("#ff6884"), emit=True)
    uv_thorn = atlas.solid(6, 10, hex_rgb("#ff244e"), border=INK_WINE, hi_top=hex_rgb("#ff88a8"), emit=True)
    uv_imp_ring = atlas.add(paint_thin_ring(96, color=GOLD_BRT, rim=FIRE_BRT, width=3), emit_lum=115, emit_red=185)

    def make_lance_parts(prefix, sx, sy, sz, with_fx=True):
        """Video-faithful Doomspike lance (00:50-01:01): spiky crimson eye-seal front head + long thorny shaft + rear flame plume."""
        parts = []
        # Big spiky 8-thorn crimson star-square eye-seal right at the FRONT (-Z)
        hd = plane_z(f"{prefix}_head", sx - 7.4, sy - 7.4, sx + 7.4, sy + 7.4, sz - 1.6, uv_head, emit=15)
        hd_c = cube(f"{prefix}_head_box", [sx - 3.3, sy - 3.3, sz - 2.3], [sx + 3.3, sy + 3.3, sz - 0.8],
                    six_faces({"north": uv_head, "south": uv_head}, default_uv=uv_tip), light_emission=14)
        # Short sharp crimson spear-nose barb in front of eye (NO giant sword blade!)
        nose = cube(f"{prefix}_nose_barb", [sx - 0.65, sy - 0.65, sz - 5.2], [sx + 0.65, sy + 0.65, sz - 2.0],
                    six_faces(default_uv=uv_thorn), origin=[sx, sy, sz - 3.6], rotation=[0, 0, 45], light_emission=15)
        # Compact thorny crimson shaft trailing backward (+Z, ~18u instead of 34u!)
        shaft_c = cube(f"{prefix}_shaft_core", [sx - 0.65, sy - 0.65, sz - 1.0], [sx + 0.65, sy + 0.65, sz + 18.0],
                       six_faces(default_uv=uv_tip), light_emission=14)
        parts.extend([hd, hd_c, nose, shaft_c])
        # 4 pairs of angled 3D crimson thorns along the compact shaft (yt_13/yt_14)
        for ti, tz in enumerate((4.0, 8.8, 13.5, 17.5)):
            t_len = 2.9 - ti * 0.25
            if ti % 2 == 0:
                th_a = cube(f"{prefix}_th_l_{ti}", [sx - t_len, sy - 0.4, sz + tz - 0.4], [sx + t_len, sy + 0.4, sz + tz + 0.4],
                            six_faces(default_uv=uv_thorn), origin=[sx, sy, sz + tz], rotation=[0, 28, 12], light_emission=15)
            else:
                th_a = cube(f"{prefix}_th_v_{ti}", [sx - 0.4, sy - t_len, sz + tz - 0.4], [sx + 0.4, sy + t_len, sz + tz + 0.4],
                            six_faces(default_uv=uv_thorn), origin=[sx, sy, sz + tz], rotation=[-28, 0, 12], light_emission=15)
            parts.append(th_a)
        # Compact crossed flaming crimson energy tail plume at the rear (+Z)
        tl_h = plane_y(f"{prefix}_tail_h", sx - 4.0, sz + 1.0, sx + 4.0, sz + 22.0, sy, uv_tail_h, emit=15)
        tl_v = plane_x(f"{prefix}_tail_v", sy - 4.0, sz + 1.0, sy + 4.0, sz + 22.0, sx, uv_tail_ve, uv_w=uv_tail_vw, emit=15)
        parts.extend([tl_h, tl_v])
        fx_nodes = []
        if with_fx:
            fl_z = plane_z(f"{prefix}_hover_fl", sx - 4.4, sy - 3.2, sx + 4.4, sy + 6.2, sz - 1.8, uv_flame, emit=15)
            sl_h = plane_y(f"{prefix}_wake_h", sx - 3.8, sz + 2.0, sx + 3.8, sz + 24.0, sy, uv_wake_h, emit=15)
            sl_v = plane_x(f"{prefix}_wake_v", sy - 3.8, sz + 2.0, sy + 3.8, sz + 24.0, sx, uv_wake_ve, uv_w=uv_wake_vw, emit=15)
            parts.extend([fl_z, sl_h, sl_v])
            fx_nodes = [fl_z, sl_h, sl_v]
        return parts, fx_nodes

    els = []
    spear_nodes = []
    # Tight 3-lance shoulder arc flanking/behind player (fits cleanly in 3P frame — yt_13/yt_14!)
    arc_pos = ((-8.5, 24.5, 2.0), (-10.0, 16.5, 3.5), (9.0, 19.0, 2.5))
    for i, (sx, sy, sz) in enumerate(arc_pos):
        parts, fx = make_lance_parts(f"ds_{i}", sx, sy, sz, with_fx=True)
        els.extend(parts)
        core_uuids = [p["uuid"] for p in parts if p not in fx]
        fl_z, sl_h, sl_v = fx
        spear_nodes.append({
            "name": f"spear_{i}", "origin": [sx, sy, sz],
            "children": [
                *core_uuids,
                {"name": f"hover_flame_{i}", "origin": [sx, sy, sz - 1.8], "children": [fl_z["uuid"]]},
                {"name": f"wake_ribbon_{i}", "origin": [sx, sy, sz + 2.0], "children": [sl_h["uuid"], sl_v["uuid"]]},
            ],
        })

    tree = [{"name": "root", "origin": [0, 15, 0], "children": [*spear_nodes]}]

    hide = lambda ln: {"scale": [kf(0.0, [0, 0, 0], "step"), kf(ln, [0, 0, 0], "step")]}
    tr_ready = {}
    for i in range(3):
        bob = 1.4 if i % 2 == 0 else -1.2
        tr_ready[f"wake_ribbon_{i}"] = hide(1.00)
        # Seamless looping hover bob — scale ALWAYS [1, 1, 1] (zero loop restart snap!)
        tr_ready[f"spear_{i}"] = {
            "position": [kf(0.0, [0, 0.0, 0.0]), kf(0.50, [0, bob, -0.8]), kf(1.00, [0, 0.0, 0.0])],
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(1.00, [1.0, 1.0, 1.0])],
        }
        tr_ready[f"hover_flame_{i}"] = {
            "scale": [kf(0.0, [0.95, 0.95, 0.95]), kf(0.25, [1.28, 1.32, 1.12]), kf(0.50, [0.90, 1.02, 0.92]),
                      kf(0.75, [1.30, 1.24, 1.14]), kf(1.00, [0.95, 0.95, 0.95])],
        }

    tr_launch = {}
    launch_sched = (
        (0, 0.10, [(0.00, 0.0), (0.10, 4.0), (0.20, -14.0), (0.40, -34.0), (0.65, -56.0), (0.85, -70.0), (1.00, -78.0)]),
        (1, 0.20, [(0.00, 0.0), (0.20, 4.0), (0.40, -18.0), (0.65, -40.0), (0.85, -58.0), (1.00, -68.0)]),
        (2, 0.40, [(0.00, 0.0), (0.40, 4.0), (0.65, -22.0), (0.85, -44.0), (1.00, -56.0)]),
    )
    for i, t_go, pts in launch_sched:
        tr_launch[f"hover_flame_{i}"] = {
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(t_go, [1.15, 1.15, 1.15]),
                      kf(q20(t_go + 0.10), [0.0, 0.0, 0.0]), kf(1.00, [0.0, 0.0, 0.0])],
        }
        tr_launch[f"wake_ribbon_{i}"] = {
            "scale": [kf(0.0, [0.0, 0.0, 0.0]), kf(t_go, [0.0, 0.0, 0.0]),
                      kf(q20(t_go + 0.10), [1.0, 1.0, 1.0]), kf(0.90, [1.0, 1.0, 1.0]),
                      kf(1.00, [0.0, 0.0, 0.0])],
        }
        tr_launch[f"spear_{i}"] = {
            "position": [kf(tm, [0, 0, zv], "linear") for tm, zv in pts],
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(0.90, [1.0, 1.0, 1.0]), kf(1.00, [0.0, 0.0, 0.0])],
        }

    tr_ready_2 = dict(tr_ready)
    tr_ready_2["spear_0"] = hide(1.00)
    tr_ready_1 = dict(tr_ready)
    tr_ready_1["spear_0"] = hide(1.00)
    tr_ready_1["spear_1"] = hide(1.00)

    # Separate dedicated sky-rain ground-impale model plunging DOWN from sky (yt_18!)
    imp_head = plane_z("impale_head_z", -6.4, 4.0, 6.4, 16.8, 0.0, uv_head, emit=15)
    imp_head_x = plane_x("impale_head_x", 4.0, -6.4, 16.8, 6.4, 0.0, uv_head, emit=15)
    imp_shaft = cube("impale_needle", [-0.75, 0.0, -0.75], [0.75, 50.0, 0.75], six_faces(default_uv=uv_tip), light_emission=15)
    imp_tip = cube("impale_needle_tip", [-0.42, 48.0, -0.42], [0.42, 58.0, 0.42], six_faces(default_uv=uv_thorn), light_emission=15)
    imp_th1 = cube("impale_th_1", [-3.0, 20.0, -0.4], [3.0, 21.0, 0.4], six_faces(default_uv=uv_thorn), origin=[0, 20.5, 0], rotation=[0, 0, 24], light_emission=15)
    imp_th2 = cube("impale_th_2", [-0.4, 32.0, -2.6], [0.4, 33.0, 2.6], six_faces(default_uv=uv_thorn), origin=[0, 32.5, 0], rotation=[-24, 0, 0], light_emission=15)
    imp_th3 = cube("impale_th_3", [-2.2, 42.0, -0.4], [2.2, 43.0, 0.4], six_faces(default_uv=uv_thorn), origin=[0, 42.5, 0], rotation=[0, 0, -24], light_emission=15)
    imp_r = plane_y("impale_ground_ring", -11.5, -11.5, 11.5, 11.5, 0.35, uv_imp_ring, emit=15)
    imp_els = [imp_head, imp_head_x, imp_shaft, imp_tip, imp_th1, imp_th2, imp_th3, imp_r]
    imp_tree = [{"name": "root", "origin": [0, 0, 0], "children": [
        {"name": "impale_lance", "origin": [0, 0.0, 0], "children": [
            imp_head["uuid"], imp_head_x["uuid"], imp_shaft["uuid"], imp_tip["uuid"],
            imp_th1["uuid"], imp_th2["uuid"], imp_th3["uuid"],
        ]},
        {"name": "impale_ring", "origin": [0, 0.35, 0], "children": [imp_r["uuid"]]},
    ]}]
    tr_impale = {
        "impale_lance": {
            "position": [kf(0.0, [0, 44.0, 0], "linear"), kf(0.15, [0, 0.0, 0]), kf(0.95, [0, 0.0, 0]), kf(1.15, [0, -8.0, 0])],
            "scale": [kf(0.0, [0.95, 1.0, 0.95]), kf(0.15, [1.08, 1.08, 1.08]), kf(0.95, [1.0, 1.0, 1.0]), kf(1.15, [0, 0, 0])],
            "rotation": [kf(0.0, [8, 0, -10]), kf(0.15, [8, 0, -10]), kf(1.15, [8, 0, -10])],
        },
        "impale_ring": {
            "scale": [kf(0.0, [0, 0, 0], "step"), kf(0.15, [0.35, 1.0, 0.35]),
                      kf(0.55, [1.55, 1.0, 1.55]), kf(0.95, [1.90, 1.0, 1.90]), kf(1.15, [0, 1.0, 0])],
        },
    }
    save_vfx_bbmodel("tw_vfx_doomspike_impale", atlas, imp_els, imp_tree, [("ground_impale", 1.15, "once", tr_impale)])

    # Centered single flying Doomspike lance at (0, 0, 0) so TW_FlyingSpike uses up=0.0 cleanly!
    fly_parts, _ = make_lance_parts("fly_ds", 0.0, 0.0, 0.0, with_fx=False)
    fly_tree = [{"name": "fly_lance", "origin": [0, 0, 0], "children": [p["uuid"] for p in fly_parts]}]
    roll = {"fly_lance": {"rotation": [kf(i * 0.2, [0, 0, 120 * i], "linear") for i in range(4)]}}
    save_vfx_bbmodel("tw_flying_spike", atlas, fly_parts, fly_tree, [("flight", 0.60, "loop", roll)])
    save_vfx_bbmodel("tw_vfx_doomspike", atlas, els, tree, [
        ("summon_ready", 1.00, "loop", tr_ready),
        ("ready_2", 1.00, "loop", tr_ready_2),
        ("ready_1", 1.00, "loop", tr_ready_1),
        ("launch_burst", 1.00, "once", tr_launch),
    ])


# ---------------------------------------------------------------------------
# 6. tw_vfx_circle_wings (thin curved red tentacle-strip wings w/ curled spiral tips — image_4.png!)
# ---------------------------------------------------------------------------
def build_circle_wings():
    atlas = VfxAtlas(512)
    wing_b = paint_eldritch_wing_blade(128, 64)
    wing_c = paint_eldritch_wing_curled(128, 72)
    uv_b_l = atlas.add(wing_b, emit_lum=150, emit_red=185)
    uv_b_r = atlas.add(wing_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), emit_lum=150, emit_red=185)
    uv_c_l = atlas.add(wing_c, emit_lum=150, emit_red=185)
    uv_c_r = atlas.add(wing_c.transpose(Image.Transpose.FLIP_LEFT_RIGHT), emit_lum=150, emit_red=185)
    uv_crest = atlas.add(paint_hex_mark(64), emit_lum=130, emit_red=185)
    uv_fire_ring = atlas.add(paint_spiky_firing_ring(128), emit_lum=120, emit_red=185)

    els = []
    # Sleek compact diamond eye crest joining both scythe wings at the spine
    crest = plane_z("wing_back_crest", -3.4, 17.5, 3.4, 24.5, 4.3, uv_crest, emit=15)
    fire_ring = plane_z("wing_fire_ring", -10.5, 10.5, 10.5, 31.5, 4.4, uv_fire_ring, origin=[0, 21.0, 4.4], emit=15)
    els.extend([crest, fire_ring])

    wing_nodes = []
    specs = [
        # (name, span, h, base_y, rot_z, rot_y, uv) — compact graceful backward V-sweep (~42% smaller, yt_18!)
        ("l_1", 22.0, 9.0,  26.5, -48,  32, uv_b_l),
        ("l_2", 26.0, 10.0, 22.0, -24,  28, uv_b_l),
        ("l_3", 29.0, 11.0, 17.5,  -4,  26, uv_b_l),
        ("l_4", 32.0, 15.0, 13.0,  16,  24, uv_c_l),
        ("r_1", 22.0, 9.0,  26.5,  48, -32, uv_b_r),
        ("r_2", 26.0, 10.0, 22.0,  24, -28, uv_b_r),
        ("r_3", 29.0, 11.0, 17.5,   4, -26, uv_b_r),
        ("r_4", 32.0, 15.0, 13.0, -16, -24, uv_c_r),
    ]
    for nm, span, ph_h, by, rz, ry, uv in specs:
        is_l = nm.startswith("l_")
        px = -2.8 if is_l else 2.8
        ix0, ix1 = (px - span, px + 0.5) if is_l else (px - 0.5, px + span)
        hh = ph_h * 0.5
        blade = plane_z(f"wing_{nm}_strip", ix0, by - hh, ix1, by + hh, 4.6, uv, origin=[px, by, 4.6], emit=15)
        els.append(blade)
        wing_nodes.append({
            "name": nm, "origin": [px, by, 4.6], "rotation": [4, ry, rz],
            "children": [blade["uuid"]],
        })

    tree = [{"name": "root", "origin": [0, 21, 4.3], "children": [
        {"name": "wing_hub", "origin": [0, 21, 4.3], "children": [
            crest["uuid"],
            {"name": "firing_ring", "origin": [0, 21.0, 4.4], "children": [fire_ring["uuid"]]},
            *wing_nodes,
        ]}
    ]}]

    tr_unfold = {
        "wing_hub": {"scale": [kf(0.0, [0.25, 0.25, 0.25]), kf(0.25, [1.10, 1.10, 1.10]), kf(0.45, [1.0, 1.0, 1.0])]},
        "firing_ring": {"scale": [kf(0.0, [0.25, 0.25, 0.25]), kf(0.25, [1.18, 1.18, 1.18]), kf(0.45, [1.0, 1.0, 1.0])]},
    }
    tr_hover = {
        "wing_hub": {"position": [kf(0.0, [0, -1.0, 0]), kf(1.00, [0, 2.0, 0]), kf(2.00, [0, -1.0, 0])]},
        "firing_ring": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 0, 180], "linear"), kf(2.00, [0, 0, 360], "linear")]},
    }
    tr_fire = {
        "wing_hub": {"position": [kf(0.0, [0, 0, 0]), kf(0.10, [0, 0, 3.0]), kf(0.45, [0, 0, 0])]},
        "firing_ring": {
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(0.10, [1.32, 1.32, 1.32]), kf(0.45, [1.0, 1.0, 1.0])],
            "rotation": [kf(0.0, [0, 0, 0], "linear"), kf(0.45, [0, 0, 180], "linear")],
        },
    }
    for idx, (nm, *_) in enumerate(specs):
        sgn = -1 if nm.startswith("l_") else 1
        # Keep wings gracefully flared outward in ALL states (gentle ±8° Y, ±5° Z — NEVER collapses into a vertical pillar!)
        tr_unfold[nm] = {"rotation": [kf(0.0, [0, sgn * 18, 0]), kf(0.25, [0, -sgn * 6, 0]), kf(0.45, [0, 0, 0])]}
        tr_hover[nm] = {
            "rotation": [
                kf(0.00, [0, -sgn * 6,  sgn * 4]),
                kf(1.00, [0,  sgn * 8, -sgn * 5]),
                kf(2.00, [0, -sgn * 6,  sgn * 4]),
            ]
        }
        tr_fire[nm] = {"rotation": [kf(0.0, [0, 0, 0]), kf(0.10, [0, sgn * 10, -sgn * 4]), kf(0.45, [0, 0, 0])]}

    save_vfx_bbmodel("tw_vfx_circle_wings", atlas, els, tree, [
        ("unfold", 0.45, "once", tr_unfold),
        ("hover_loop", 2.00, "loop", tr_hover),
        ("fire_pulse", 0.45, "once", tr_fire),
    ])


# ---------------------------------------------------------------------------
# 7. tw_vfx_abyssal_crucible (potion cauldron + blinking eye + stir + ground slam — image_3.png!)
# ---------------------------------------------------------------------------
def build_abyssal_crucible():
    atlas = VfxAtlas(512)
    uv_stone = atlas.add(paint_cauldron_stone(32, 24), emit_lum=None)
    uv_trim = atlas.solid(24, 6, hex_rgb("#90667c"), border=hex_rgb("#3e2438"), hi_top=hex_rgb("#c8a6b8"), sh_bot=hex_rgb("#54344a"))
    uv_eye_fr = atlas.add(paint_cauldron_eye_frame(48), emit_lum=120, emit_red=185)
    uv_lid = atlas.solid(8, 6, hex_rgb("#482038"), border=hex_rgb("#261026"))
    uv_vent = atlas.add(paint_side_rune_vent(32), emit_lum=120, emit_red=175)
    uv_brew = atlas.add(paint_cauldron_brew(32), emit_lum=130, emit_red=175)
    uv_rod = atlas.solid(8, 28, hex_rgb("#ff2a55"), border=hex_rgb("#5c0920"), hi_top=hex_rgb("#ff88a8"), sh_bot=hex_rgb("#a01435"), emit=True)
    uv_ring_w = atlas.add(paint_thin_ring(96, color=hex_rgb("#ffd0dc"), rim=hex_rgb("#ff4070"), width=3), emit_lum=110, emit_red=190)
    uv_slash = atlas.add(paint_sweeping_arc_ribbon(128, 56), emit_lum=125, emit_red=185)
    uv_magma = atlas.add(paint_magma_chunk(24), emit_lum=125)
    uv_flash = atlas.add(paint_star_flare(48, GOLD_BRT, PURE_WHITE), emit_lum=110, emit_red=190)
    uv_pull_dash = atlas.add(paint_dashed_pull_ring(160), emit_lum=115, emit_red=185)
    uv_combo_eye = atlas.add(paint_eye_frame_plate(64, GOLD_BRT), emit_lum=115, emit_red=180)

    els = []
    # Sturdy dark-purple potion cauldron with horizontal metallic mauve bands & wide lip (image_3.png!)
    feet = [
        cube("foot_fl", [-9.0, 0.0, -9.0], [-4.8, 2.8, -4.8], six_faces(default_uv=uv_stone)),
        cube("foot_fr", [4.8, 0.0, -9.0], [9.0, 2.8, -4.8], six_faces(default_uv=uv_stone)),
        cube("foot_bl", [-9.0, 0.0, 4.8], [-4.8, 2.8, 9.0], six_faces(default_uv=uv_stone)),
        cube("foot_br", [4.8, 0.0, 4.8], [9.0, 2.8, 9.0], six_faces(default_uv=uv_stone)),
    ]
    base = cube("crucible_base", [-8.8, 2.4, -8.8], [8.8, 4.8, 8.8], six_faces(default_uv=uv_stone))
    band_mid = cube("metal_band_mid", [-9.5, 5.2, -9.5], [9.5, 6.8, 9.5], six_faces(default_uv=uv_trim))
    w_n = cube("wall_n", [-8.6, 4.6, -8.6], [8.6, 14.2, -5.6], six_faces(default_uv=uv_stone))
    w_s = cube("wall_s", [-8.6, 4.6, 5.6], [8.6, 14.2, 8.6], six_faces(default_uv=uv_stone))
    w_w = cube("wall_w", [-8.6, 4.6, -5.8], [-5.6, 14.2, 5.8], six_faces(default_uv=uv_stone))
    w_e = cube("wall_e", [5.6, 4.6, -5.8], [8.6, 14.2, 5.8], six_faces(default_uv=uv_stone))
    # Wide protruding warm mauve metallic top lip
    rim_n = cube("rim_n", [-10.2, 13.8, -10.2], [10.2, 16.0, -5.2], six_faces(default_uv=uv_trim))
    rim_s = cube("rim_s", [-10.2, 13.8, 5.2], [10.2, 16.0, 10.2], six_faces(default_uv=uv_trim))
    rim_w = cube("rim_w", [-10.2, 13.8, -5.4], [-5.2, 16.0, 5.4], six_faces(default_uv=uv_trim))
    rim_e = cube("rim_e", [5.2, 13.8, -5.4], [10.2, 16.0, 5.4], six_faces(default_uv=uv_trim))

    # Front raised slightly tilted metallic eye frame with matched-tilt eyelids (ZERO z-fighting @ 0.95s!)
    uv_lid_t = atlas.solid(8, 6, hex_rgb("#6e5666"), border=hex_rgb("#3e2438"), sh_bot=hex_rgb("#ffaa33"))
    uv_lid_b = atlas.solid(8, 6, hex_rgb("#6e5666"), border=hex_rgb("#3e2438"), hi_top=hex_rgb("#ffaa33"))
    uv_lime = atlas.solid(4, 4, hex_rgb("#6aff78"), border=hex_rgb("#1c6028"), emit=True)
    eye_fr = cube("front_eye_frame", [-3.4, 7.6, -9.8], [3.4, 14.2, -8.3],
                  six_faces({"north": uv_eye_fr}, default_uv=uv_trim),
                  origin=[0, 10.9, -9.0], rotation=[-8, 0, 0], light_emission=10)
    clasp = cube("front_clasp", [-1.9, 4.6, -9.9], [1.9, 7.4, -8.6], six_faces(default_uv=uv_trim))
    # Matched bone tilt [-8, 0, 0] around [0, 10.9, -9.0], eyelids strictly inside opening w/ golden seam!
    lid_t = cube("crucible_lid_top", [-1.9, 11.85, -9.98], [1.9, 12.85, -9.66], six_faces(default_uv=uv_lid_t))
    lid_b = cube("crucible_lid_bot", [-1.9, 8.95, -9.98], [1.9, 9.95, -9.66], six_faces(default_uv=uv_lid_b))

    # Side glowing U-shaped runes (image_3.png!)
    vent_w = plane_x("glow_vent_w", 7.8, -2.5, 13.0, 2.5, -8.85, uv_vent, emit=15)
    vent_e = plane_x("glow_vent_e", 7.8, -2.5, 13.0, 2.5, 8.85, uv_vent, emit=15)
    vent_s = plane_z("glow_vent_s", -2.5, 7.8, 2.5, 13.0, 8.85, uv_vent, emit=15)

    brew = plane_y("glow_brew_surface", -6.2, -6.2, 6.2, 6.2, 13.4, uv_brew, emit=15)
    rod = cube("glow_stirring_rod", [-1.1, 11.5, -1.1], [1.1, 29.0, 1.1], six_faces(default_uv=uv_rod),
               origin=[0, 12.5, 0], rotation=[22, 0, -16], light_emission=15)
    slam_ring = plane_y("ground_slam_ring", -13.0, -13.0, 13.0, 13.0, 0.35, uv_ring_w, emit=15)
    pull_dash = plane_y("ground_pull_dash_ring", -36.0, -36.0, 36.0, 36.0, 0.30, uv_pull_dash, emit=15)
    # 4 tiny glowing lime-green rune beads perched along base ring (image_3.png polish!)
    lime_beads = []
    for bi in range(4):
        bang = math.radians(bi * 90.0 + 45.0)
        bx, bz = math.cos(bang) * 12.5, math.sin(bang) * 12.5
        bd = cube(f"ring_lime_bead_{bi}", [bx - 0.38, 0.35, bz - 0.38], [bx + 0.38, 1.05, bz + 0.38],
                  six_faces(default_uv=uv_lime), light_emission=15)
        els.append(bd)
        lime_beads.append(bd["uuid"])
    els.extend([*feet, base, band_mid, w_n, w_s, w_w, w_e, rim_n, rim_s, rim_w, rim_e,
                eye_fr, clasp, lid_t, lid_b, vent_w, vent_e, vent_s, brew, rod, slam_ring, pull_dash])

    # Combo fire explosion 100% HIDDEN below brew surface (y=13.4) in static rest ortho views!
    uv_vplume = atlas.add(paint_vertical_blast_pillar(48, 96), emit_lum=120, emit_red=190)
    c_fl_z = plane_z("vfx_combo_flash_z", -5.5, 6.0, 5.5, 12.6, 0.0, uv_vplume, origin=[0, 9.3, 0], emit=15)
    c_fl_x = plane_x("vfx_combo_flash_x", 6.0, -5.5, 12.6, 5.5, 0.0, uv_vplume, origin=[0, 9.3, 0], emit=15)
    combo_eye = cube("vfx_combo_eye_core", [-5.0, 6.0, -5.0], [5.0, 16.0, 5.0], six_faces(default_uv=uv_combo_eye), light_emission=15)
    d_sw = []
    for si in range(4):
        yaw = si * 90.0
        sl = plane_z(f"vfx_combo_slash_{si}", -5.2, 7.0, 5.2, 12.2, 0.0, uv_slash,
                     origin=[0, 9.6, 0], rotation=[16 if si % 2 == 0 else -16, yaw, 12], emit=15)
        els.append(sl)
        d_sw.append(sl["uuid"])
    magma_bones = []
    for i in range(8):
        ang = math.radians(i * 45.0 + (i % 2) * 12.0)
        rr = 2.0 + (i % 2) * 1.1
        yy = 10.6 + (i % 3) * 0.5
        mx, mz = math.cos(ang) * rr, math.sin(ang) * rr
        mc = cube(f"vfx_combo_magma_{i}", [mx - 1.25, yy - 1.25, mz - 1.25], [mx + 1.25, yy + 1.25, mz + 1.25],
                  six_faces(default_uv=uv_magma), origin=[mx, yy, mz], rotation=[20, i * 40, 22], light_emission=15)
        els.append(mc)
        magma_bones.append({"name": f"combo_magma_{i}", "origin": [mx, yy, mz], "children": [mc["uuid"]]})
    els.extend([c_fl_z, c_fl_x, combo_eye])

    tree = [{"name": "root", "origin": [0, 0, 0], "children": [
        {"name": "crucible_body", "origin": [0, 0, 0], "children": [
            *[f["uuid"] for f in feet], base["uuid"], band_mid["uuid"],
            w_n["uuid"], w_s["uuid"], w_w["uuid"], w_e["uuid"],
            rim_n["uuid"], rim_s["uuid"], rim_w["uuid"], rim_e["uuid"],
            eye_fr["uuid"], clasp["uuid"], vent_w["uuid"], vent_e["uuid"], vent_s["uuid"], brew["uuid"],
            {"name": "eye_lid_frame", "origin": [0, 10.9, -9.0], "rotation": [-8, 0, 0], "children": [
                {"name": "eyelid_top", "origin": [0, 12.85, -9.80], "children": [lid_t["uuid"]]},
                {"name": "eyelid_bot", "origin": [0, 8.95, -9.80], "children": [lid_b["uuid"]]},
            ]},
            {"name": "stirring_rod", "origin": [0, 12.5, 0], "children": [rod["uuid"]]},
        ]},
        {"name": "ground_slam_ring", "origin": [0, 0.35, 0], "children": [slam_ring["uuid"], *lime_beads]},
        {"name": "pull_dash_ring", "origin": [0, 0.30, 0], "children": [pull_dash["uuid"]]},
        {"name": "vfx_detonate_combo", "origin": [0, 10.0, 0], "children": [
            {"name": "combo_plume", "origin": [0, 9.3, 0], "children": [c_fl_z["uuid"], c_fl_x["uuid"]]},
            {"name": "combo_eye_pop", "origin": [0, 11.0, 0], "children": [combo_eye["uuid"]]},
            {"name": "combo_swirl", "origin": [0, 9.6, 0], "children": d_sw},
            *magma_bones,
        ]},
    ]}]

    hide = lambda ln: {"scale": [kf(0.0, [0, 0, 0], "step"), kf(ln, [0, 0, 0], "step")]}
    tr_summon = {
        "vfx_detonate_combo": hide(0.45),
        "pull_dash_ring": {"scale": [kf(0.0, [0.0, 1, 0.0]), kf(0.45, [1.0, 1, 1.0])]},
        "crucible_body": {"scale": [kf(0.0, [0.4, 0.1, 0.4]), kf(0.20, [1.14, 0.88, 1.14]), kf(0.35, [0.97, 1.04, 0.97]), kf(0.45, [1, 1, 1])]},
        "ground_slam_ring": {"scale": [kf(0.0, [0.4, 1, 0.4]), kf(0.25, [1.28, 1, 1.28]), kf(0.45, [1.0, 1, 1.0])]},
    }
    # 2.00s loop: continuous stirring x2 + golden-seam blink + dashed red inward pull ring + grounded slam!
    tr_pull = {
        "vfx_detonate_combo": hide(2.00),
        "pull_dash_ring": {
            "scale": [kf(0.0, [1.12, 1, 1.12]), kf(0.85, [0.52, 1, 0.52]), kf(1.00, [1.12, 1, 1.12], "step"),
                      kf(1.85, [0.52, 1, 0.52]), kf(2.00, [1.12, 1, 1.12], "step")],
            "rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 180, 0], "linear"), kf(2.00, [0, 360, 0], "linear")],
        },
        "stirring_rod": {
            "rotation": [kf(0.0, [8, 0, 0], "linear"), kf(0.50, [0, 180, 8], "linear"),
                         kf(1.00, [-8, 360, 0], "linear"), kf(1.50, [0, 540, -8], "linear"),
                         kf(2.00, [8, 720, 0], "linear")],
        },
        "eyelid_top": {
            "scale": [kf(0.0, [1, 0.06, 1]), kf(0.85, [1, 0.06, 1]),
                      kf(0.95, [1, 1.90, 1]), kf(1.05, [1, 1.90, 1]),
                      kf(1.15, [1, 0.06, 1]), kf(2.00, [1, 0.06, 1])],
        },
        "eyelid_bot": {
            "scale": [kf(0.0, [1, 0.06, 1]), kf(0.85, [1, 0.06, 1]),
                      kf(0.95, [1, 1.90, 1]), kf(1.05, [1, 1.90, 1]),
                      kf(1.15, [1, 0.06, 1]), kf(2.00, [1, 0.06, 1])],
        },
        "crucible_body": {
            "position": [kf(0.0, [0, 0, 0]), kf(1.22, [0, 0, 0]), kf(1.40, [0, 2.0, 0]),
                         kf(1.55, [0, 0, 0]), kf(1.70, [0, 0.4, 0]), kf(1.85, [0, 0, 0]), kf(2.00, [0, 0, 0])],
            "scale": [kf(0.0, [1, 1, 1]), kf(1.22, [1, 1, 1]), kf(1.40, [0.97, 1.04, 0.97]),
                      kf(1.55, [1.07, 0.93, 1.07]), kf(1.70, [0.98, 1.02, 0.98]), kf(1.85, [1, 1, 1]), kf(2.00, [1, 1, 1])],
        },
        "ground_slam_ring": {
            "scale": [kf(0.0, [0.90, 1, 0.90]), kf(0.75, [1.08, 1, 1.08]), kf(1.50, [0.80, 1, 0.80]),
                      kf(1.55, [0.85, 1, 0.85]), kf(1.90, [1.55, 1, 1.55]), kf(2.00, [0.90, 1, 0.90])],
        },
    }
    tr_det = {
        "pull_dash_ring": hide(0.90),
        "combo_eye_pop": {
            "scale": [kf(0.0, [0.0, 0.0, 0.0]), kf(0.15, [1.45, 1.45, 1.45]),
                      kf(0.40, [1.2, 1.2, 1.2]), kf(0.65, [0.0, 0.0, 0.0])],
        },
        "crucible_body": {
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(0.10, [1.14, 0.88, 1.14]),
                      kf(0.20, [0.92, 1.12, 0.92]), kf(0.45, [1.05, 0.95, 1.05]),
                      kf(0.75, [1.0, 1.0, 1.0]), kf(0.90, [1.0, 1.0, 1.0])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.10, [0, 0, 4]),
                         kf(0.20, [0, 0, -4]), kf(0.45, [0, 0, 0]), kf(0.90, [0, 0, 0])],
        },
        "ground_slam_ring": {
            "scale": [kf(0.0, [0.65, 1, 0.65]), kf(0.20, [1.45, 1, 1.45]),
                      kf(0.45, [2.15, 1, 2.15]), kf(0.75, [2.45, 1, 2.45]), kf(0.90, [0.0, 1, 0.0])],
        },
        "combo_plume": {
            "position": [kf(0.0, [0, 0, 0]), kf(0.10, [0, 5, 0]), kf(0.20, [0, 13, 0]),
                         kf(0.45, [0, 17, 0]), kf(0.75, [0, 19, 0]), kf(0.90, [0, 19, 0])],
            "scale": [kf(0.0, [0.0, 0.0, 0.0]), kf(0.10, [1.1, 1.4, 1.1]), kf(0.20, [1.7, 3.6, 1.7]),
                      kf(0.45, [2.0, 4.1, 2.0]), kf(0.75, [0.9, 1.9, 0.9]), kf(0.90, [0.0, 0.0, 0.0])],
        },
        "combo_swirl": {
            "position": [kf(0.0, [0, 0, 0]), kf(0.20, [0, 5.5, 0]), kf(0.45, [0, 6.0, 0]), kf(0.90, [0, 6.0, 0])],
            "scale": [kf(0.0, [0.0, 0.0, 0.0]), kf(0.20, [1.85, 1.45, 1.85]),
                      kf(0.45, [2.45, 1.75, 2.45]), kf(0.75, [1.45, 0.95, 1.45]), kf(0.90, [0.0, 0.0, 0.0])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.20, [0, 90, 0]), kf(0.45, [0, 210, 0]), kf(0.75, [0, 320, 0]), kf(0.90, [0, 360, 0])],
        },
    }
    for i in range(8):
        ang = math.radians(i * 45.0 + (i % 2) * 12.0)
        ca, sa = math.cos(ang), math.sin(ang)
        h_peak = 12.5 + (i % 3) * 2.5
        h_mid = 10.0 + (i % 2) * 3.5
        tr_det[f"combo_magma_{i}"] = {
            "position": [
                kf(0.0, [0, 0, 0]),
                kf(0.10, [ca * 2.5, 4.5, sa * 2.5]),
                kf(0.20, [ca * 9.5, h_peak, sa * 9.5]),
                kf(0.45, [ca * 17.5, h_mid, sa * 17.5]),
                kf(0.75, [ca * 23.5, -5.0, sa * 23.5]),
                kf(0.90, [ca * 25.0, -7.0, sa * 25.0]),
            ],
            "scale": [
                kf(0.0, [0.0, 0.0, 0.0]),
                kf(0.10, [0.7, 0.7, 0.7]),
                kf(0.20, [1.15, 1.15, 1.15]),
                kf(0.45, [1.05, 1.05, 1.05]),
                kf(0.75, [0.55, 0.55, 0.55]),
                kf(0.90, [0.0, 0.0, 0.0]),
            ],
            "rotation": [
                kf(0.0, [0, 0, 0]),
                kf(0.20, [90, i * 45, 50]),
                kf(0.45, [190, i * 90, 120]),
                kf(0.75, [290, i * 135, 190]),
                kf(0.90, [340, i * 160, 220]),
            ],
        }

    save_vfx_bbmodel("tw_vfx_abyssal_crucible", atlas, els, tree, [
        ("summon", 0.45, "once", tr_summon),
        ("pull_loop", 2.00, "loop", tr_pull),
        ("elixir_detonate", 0.90, "once", tr_det),
    ])


# ---------------------------------------------------------------------------
# 8. tw_vfx_spell_circle (counter-rotating decal + 3 thin crossing dome arches w/ stars & square eyes!)
# ---------------------------------------------------------------------------
def build_spell_circle():
    atlas = VfxAtlas(512)
    uv_disc = atlas.add(paint_spell_circle_disc(320), emit_lum=135, emit_red=180)
    uv_inner = atlas.add(paint_inner_rune_disc(176), emit_lum=125, emit_red=180)
    uv_star = atlas.add(paint_star_flare(48, GOLD_BRT, PURE_WHITE), emit_lum=105, emit_red=185)
    uv_arch = atlas.solid(16, 48, hex_rgb("#ff1e42"), border=INK_WINE, hi_top=PINK_CORE, emit=True)
    uv_node = atlas.add(paint_square_eye_glyph(48, active=True), emit_lum=110, emit_red=185)

    els = []
    disc = plane_y("circle_ground_disc", -34.0, -34.0, 34.0, 34.0, 0.2, uv_disc, emit=15)
    inner_d = plane_y("circle_inner_disc", -20.0, -20.0, 20.0, 20.0, 0.38, uv_inner, emit=15)
    els.extend([disc, inner_d])

    R = 30.0
    apex_z = plane_z("vfx_apex_star_z", -3.4, R - 2.6, 3.4, R + 4.2, 0.0, uv_star, origin=[0, R + 0.8, 0], emit=15)
    apex_x = plane_x("vfx_apex_star_x", R - 2.6, -3.4, R + 4.2, 3.4, 0.0, uv_star, origin=[0, R + 0.8, 0], emit=15)
    els.extend([apex_z, apex_x])

    arch_nodes = []
    n_seg = 8
    for ai in range(3):
        yaw_deg = ai * 60.0
        segs = []
        for si in range(n_seg):
            a0 = math.radians(si * (180.0 / n_seg))
            a1 = math.radians((si + 1) * (180.0 / n_seg))
            am = 0.5 * (a0 + a1)
            mx, my = math.cos(am) * R, math.sin(am) * R
            chord = 2.0 * R * math.sin((a1 - a0) * 0.5) + 0.50
            seg = cube(f"arch_{ai}_s{si}", [mx - 0.22, my - chord * 0.5, -0.22], [mx + 0.22, my + chord * 0.5, 0.22],
                       six_faces(default_uv=uv_arch), origin=[mx, my, 0.0], rotation=[0, 0, math.degrees(am)], light_emission=15)
            els.append(seg)
            segs.append(seg["uuid"])
        star_l = plane_z(f"vfx_star_l_{ai}", -R * 0.707 - 2.4, R * 0.707 - 2.4, -R * 0.707 + 2.4, R * 0.707 + 2.4, 0.0, uv_star,
                         origin=[-R * 0.707, R * 0.707, 0], emit=15)
        star_r = plane_z(f"vfx_star_r_{ai}", R * 0.707 - 2.4, R * 0.707 - 2.4, R * 0.707 + 2.4, R * 0.707 + 2.4, 0.0, uv_star,
                         origin=[R * 0.707, R * 0.707, 0], emit=15)
        eye_n = plane_z(f"vfx_eye_node_{ai}", R * 0.94 - 1.6, 8.4, R * 0.94 + 1.6, 11.6, 0.0, uv_node,
                        origin=[R * 0.94, 10.0, 0], rotation=[0, 90, 0], emit=15)
        els.extend([star_l, star_r, eye_n])
        arch_nodes.append({"name": f"halo_arch_{ai}", "origin": [0, 0, 0], "rotation": [0, yaw_deg, 0],
                           "children": [*segs, star_l["uuid"], star_r["uuid"], eye_n["uuid"]]})

    tree = [{"name": "root", "origin": [0, 0, 0], "children": [
        {"name": "ground_sigil", "origin": [0, 0.2, 0], "children": [disc["uuid"]]},
        {"name": "inner_sigil", "origin": [0, 0.38, 0], "children": [inner_d["uuid"]]},
        {"name": "dome_arches", "origin": [0, 0, 0], "children": [
            {"name": "halo_apex_star", "origin": [0, R + 1.2, 0], "children": [apex_z["uuid"], apex_x["uuid"]]},
            *arch_nodes,
        ]},
    ]}]

    tr_unfold = {
        "ground_sigil": {"scale": [kf(0.0, [0.05, 1, 0.05]), kf(0.30, [1.12, 1, 1.12]), kf(0.45, [1, 1, 1]), kf(0.65, [1, 1, 1])]},
        "inner_sigil": {"scale": [kf(0.0, [0.0, 1, 0.0]), kf(0.20, [0.25, 1, 0.25]), kf(0.55, [1, 1, 1]), kf(0.65, [1, 1, 1])]},
    }
    tr_active = {
        "ground_sigil": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 180, 0], "linear"), kf(2.00, [0, 360, 0], "linear")]},
        "inner_sigil": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, -180, 0], "linear"), kf(2.00, [0, -360, 0], "linear")]},
        "dome_arches": {
            "rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, -180, 0], "linear"), kf(2.00, [0, -360, 0], "linear")],
            "scale": [kf(0.0, [1.0, 1.0, 1.0]), kf(1.00, [1.0, 1.04, 1.0]), kf(2.00, [1.0, 1.0, 1.0])],
        },
    }
    tr_fade = {
        "ground_sigil": {"scale": [kf(0.0, [1, 1, 1]), kf(0.45, [0.05, 1, 0.05])]},
        "inner_sigil": {"scale": [kf(0.0, [1, 1, 1]), kf(0.45, [0.05, 1, 0.05])]},
        "dome_arches": {"scale": [kf(0.0, [1, 1, 1]), kf(0.45, [1.15, 0.0, 1.15])]},
    }
    for ai in range(3):
        t0 = q20(0.10 + ai * 0.05)
        tr_unfold[f"halo_arch_{ai}"] = {"scale": [kf(0.0, [0.1, 0.0, 0.1], "step"), kf(t0, [0.2, 0.05, 0.2]),
                                                  kf(q20(t0 + 0.30), [1.05, 1.08, 1.05]), kf(0.65, [1, 1, 1])]}

    save_vfx_bbmodel("tw_vfx_spell_circle", atlas, els, tree, [
        ("unfold", 0.65, "once", tr_unfold),
        ("active_loop", 2.00, "loop", tr_active),
        ("fade", 0.45, "once", tr_fade),
    ])


# ---------------------------------------------------------------------------
# 9. tw_vfx_outer_god (Demon Deer Entity, own summon circle, head raised to sky,
#    2 orbiting skulls, void swamp ground, 3 tilted chain-square rings, clap blast — image_6.png!)
# ---------------------------------------------------------------------------
def build_outer_god():
    atlas = VfxAtlas(512)
    uv_floor = atlas.add(paint_outer_god_floor(224), emit_lum=232, emit_red=248)
    uv_summon = atlas.add(paint_summon_circle_under(144), emit_lum=155, emit_red=190)
    uv_orb_ring = atlas.add(paint_orbital_eye_ring(168), emit_lum=135, emit_red=185)
    uv_skull = atlas.add(paint_skull_mask(48, 48), emit_lum=None)
    uv_snout = atlas.add(paint_deer_snout_tip(24, 24), emit_lum=None)
    uv_robe = atlas.add(paint_tattered_robe(48, 64), emit_lum=None)
    uv_shawl = atlas.add(paint_feather_shawl(48, 36), emit_lum=None)
    uv_mantle = atlas.solid(16, 12, hex_rgb("#d6ba8c"), border=hex_rgb("#7e5e44"), hi_top=hex_rgb("#f0e3c8"))
    uv_mantle_dk = atlas.solid(16, 12, hex_rgb("#b0875f"), border=hex_rgb("#5a3936"), hi_top=hex_rgb("#d6ba8c"))
    uv_bone = atlas.solid(10, 14, hex_rgb("#ede8dc"), border=hex_rgb("#b49468"), hi_top=hex_rgb("#f7f4ec"))
    uv_bone_sh = atlas.solid(8, 12, hex_rgb("#cfc2ab"), border=hex_rgb("#8f7858"))
    uv_socket = atlas.solid(4, 4, hex_rgb("#140814"))
    uv_ant_base = atlas.solid(8, 14, hex_rgb("#687285"), border=hex_rgb("#3e4554"), hi_top=hex_rgb("#8e98ab"))
    uv_ant_tip = atlas.solid(6, 16, hex_rgb("#ece6da"), border=hex_rgb("#9e8462"), hi_top=hex_rgb("#ffffff"))
    uv_hand = atlas.solid(10, 10, hex_rgb("#f0e6d2"), border=hex_rgb("#a08e74"), hi_top=hex_rgb("#fff8ea"))
    uv_claw = atlas.solid(4, 10, hex_rgb("#fff4e0"), border=hex_rgb("#b09a7a"))
    uv_crown_orb = atlas.solid(6, 6, hex_rgb("#f7f2e8"), border=hex_rgb("#c4a892"), emit=True)
    uv_blast = atlas.add(paint_thin_ring(96, color=hex_rgb("#ffd8e4"), rim=hex_rgb("#ff1e68"), width=10), emit_lum=120, emit_red=190)
    uv_vpillar = atlas.add(paint_vertical_blast_pillar(36, 84), emit_lum=120, emit_red=190)
    uv_arc = atlas.add(paint_sweeping_arc_ribbon(96, 44, hex_rgb("#ff1e68"), INK_WINE, PURE_WHITE), emit_lum=125, emit_red=190)

    els = []
    # 1. Transformed mottled purple-rose Void Marsh ground + thick neon-pink rim (sits cleanly above grass at y=0.45!)
    cz = 0.0
    floor = plane_y("outer_god_floor", -58.0, -58.0, 58.0, 58.0, 0.45, uv_floor, emit=15)
    # 2. Concentric summoning circle anchored directly beneath Demon Deer at Y=0.65
    sub_circle = plane_y("summon_circle_under", -27.0, -27.0, 27.0, 27.0, 0.65, uv_summon, emit=15)
    els.extend([floor, sub_circle])

    # 3. Taller, leaner DARK-PLUM FEATHERED CLOAK (light_emission=4 so it reads richly at dusk instead of crushing black!)
    robe_bot = cube("robe_tatter_skirt", [-12.2, 0.0, cz - 8.2], [12.2, 23.0, cz + 8.2], six_faces(default_uv=uv_robe), light_emission=4)
    robe_mid = cube("robe_torso", [-10.0, 21.0, cz - 7.0], [10.0, 44.0, cz + 7.0], six_faces(default_uv=uv_robe), light_emission=4)
    robe_top = cube("robe_chest", [-9.2, 42.0, cz - 6.4], [9.2, 50.0, cz + 6.4], six_faces(default_uv=uv_robe), light_emission=4)
    drape_f = cube("robe_drape_f", [-9.8, 0.4, cz - 9.4], [9.8, 24.0, cz - 6.8], six_faces(default_uv=uv_robe),
                   origin=[0, 24.0, cz - 6.8], rotation=[10, 0, 0], light_emission=4)
    drape_b = cube("robe_drape_b", [-10.4, 0.4, cz + 6.8], [10.4, 26.0, cz + 9.6], six_faces(default_uv=uv_robe),
                   origin=[0, 26.0, cz + 6.8], rotation=[-12, 0, 0], light_emission=4)
    plume_l = cube("cloak_plume_l", [-13.8, 12.0, cz - 6.6], [-9.4, 42.0, cz + 6.6], six_faces(default_uv=uv_robe),
                   origin=[-10.0, 41.0, cz], rotation=[0, 0, -10], light_emission=4)
    plume_r = cube("cloak_plume_r", [9.4, 12.0, cz - 6.6], [13.8, 42.0, cz + 6.6], six_faces(default_uv=uv_robe),
                   origin=[10.0, 41.0, cz], rotation=[0, 0, 10], light_emission=4)
    plume_b_hi = cube("cloak_plume_back", [-10.8, 24.0, cz + 6.2], [10.8, 44.5, cz + 9.2], six_faces(default_uv=uv_robe),
                      origin=[0, 44.0, cz + 6.4], rotation=[-12, 0, 0], light_emission=4)

    # Jagged cream-tan FEATHER SHAWL (self-lit light_emission=10!)
    mantle_l = cube("fur_pauldron_l", [-13.6, 42.5, cz - 7.4], [-5.2, 48.8, cz + 7.4],
                    six_faces({"north": uv_shawl, "south": uv_shawl, "west": uv_shawl}, default_uv=uv_mantle),
                    origin=[-8.4, 47.8, cz], rotation=[0, 0, -24], light_emission=10)
    mantle_r = cube("fur_pauldron_r", [5.2, 42.5, cz - 7.4], [13.6, 48.8, cz + 7.4],
                    six_faces({"north": uv_shawl, "south": uv_shawl, "east": uv_shawl}, default_uv=uv_mantle),
                    origin=[8.4, 47.8, cz], rotation=[0, 0, 24], light_emission=10)
    mantle_c = cube("fur_collar_center", [-7.6, 43.2, cz - 8.2], [7.6, 49.4, cz + 8.0],
                    six_faces({"north": uv_shawl, "south": uv_shawl, "up": uv_mantle}, default_uv=uv_mantle), light_emission=10)
    mantle_v = cube("fur_chest_v", [-4.6, 36.2, cz - 9.0], [4.6, 44.0, cz - 5.8],
                    six_faces({"north": uv_shawl}, default_uv=uv_mantle_dk),
                    origin=[0, 43.6, cz - 6.8], rotation=[16, 0, 0], light_emission=10)
    fur_l = cube("fur_fringe_l", [-15.2, 38.6, cz - 6.0], [-9.4, 46.6, cz + 6.0],
                 six_faces({"north": uv_shawl, "south": uv_shawl, "west": uv_shawl}, default_uv=uv_mantle_dk),
                 origin=[-11.0, 46.2, cz], rotation=[0, 0, -32], light_emission=10)
    fur_r = cube("fur_fringe_r", [9.4, 38.6, cz - 6.0], [15.2, 46.6, cz + 6.0],
                 six_faces({"north": uv_shawl, "south": uv_shawl, "east": uv_shawl}, default_uv=uv_mantle_dk),
                 origin=[11.0, 46.2, cz], rotation=[0, 0, 32], light_emission=10)
    fur_b = cube("fur_fringe_b", [-9.8, 38.0, cz + 6.4], [9.8, 47.6, cz + 9.4],
                 six_faces({"south": uv_shawl}, default_uv=uv_mantle_dk),
                 origin=[0, 47.2, cz + 6.8], rotation=[-20, 0, 0], light_emission=10)

    # 4. Luminous Ivory SCULPTED DEER SKULL (light_emission=14 so it blazes brightly above cloak at dusk!)
    head = cube("deer_cranium", [-3.8, 52.8, cz - 4.4], [3.8, 60.2, cz + 3.8],
                six_faces({"north": uv_skull}, default_uv=uv_bone), light_emission=14)
    brow = cube("deer_brow_ridge", [-4.1, 54.8, cz - 6.6], [4.1, 59.0, cz - 2.6],
                six_faces({"north": uv_skull}, default_uv=uv_bone),
                origin=[0, 57.2, cz - 3.6], rotation=[-14, 0, 0], light_emission=14)
    eye_l = cube("deer_eye_l", [-3.9, 52.4, cz - 6.1], [-1.45, 55.2, cz - 3.2], six_faces(default_uv=uv_socket))
    eye_r = cube("deer_eye_r", [1.45, 52.4, cz - 6.1], [3.9, 55.2, cz - 3.2], six_faces(default_uv=uv_socket))
    cheek_l = cube("deer_cheek_l", [-3.55, 50.2, cz - 8.4], [-2.05, 52.8, cz - 3.0], six_faces(default_uv=uv_bone_sh),
                   origin=[-2.7, 52.2, cz - 3.4], rotation=[-12, 0, 0], light_emission=14)
    cheek_r = cube("deer_cheek_r", [2.05, 50.2, cz - 8.4], [3.55, 52.8, cz - 3.0], six_faces(default_uv=uv_bone_sh),
                   origin=[2.7, 52.2, cz - 3.4], rotation=[-12, 0, 0], light_emission=14)
    snout_br = cube("deer_snout_bridge", [-2.45, 50.6, cz - 11.8], [2.45, 55.0, cz - 3.8],
                    six_faces(default_uv=uv_bone), origin=[0, 53.4, cz - 4.0], rotation=[-14, 0, 0], light_emission=14)
    snout_tip = cube("deer_snout_tip", [-1.75, 47.8, cz - 17.0], [1.75, 51.6, cz - 10.0],
                     six_faces({"north": uv_snout}, default_uv=uv_bone),
                     origin=[0, 51.0, cz - 10.2], rotation=[-18, 0, 0], light_emission=14)
    jaw = cube("deer_jaw", [-1.35, 46.8, cz - 13.8], [1.35, 48.6, cz - 4.6], six_faces(default_uv=uv_bone_sh),
               origin=[0, 48.4, cz - 5.0], rotation=[-12, 0, 0], light_emission=14)

    # BACKWARD-SWEPT towering Stag Antlers (light_emission=14, height up to ~79u!)
    ant_l1 = cube("antler_l_main", [-5.6, 58.6, cz - 0.1], [-3.6, 70.8, cz + 1.9], six_faces(default_uv=uv_ant_base),
                  origin=[-4.6, 59.4, cz + 0.9], rotation=[0, 0, 50], light_emission=14)
    ant_l2 = cube("antler_l_mid", [-13.8, 65.4, cz + 0.0], [-12.0, 77.2, cz + 1.8], six_faces(default_uv=uv_ant_tip),
                  origin=[-12.9, 66.2, cz + 0.9], rotation=[0, 0, 22], light_emission=14)
    ant_l3 = cube("antler_l_outer", [-16.2, 69.2, cz + 0.1], [-14.6, 79.0, cz + 1.7], six_faces(default_uv=uv_ant_tip),
                  origin=[-15.4, 70.0, cz + 0.9], rotation=[0, 0, 48], light_emission=14)
    ant_l4 = cube("antler_l_in", [-9.6, 62.2, cz + 0.1], [-8.0, 71.4, cz + 1.7], six_faces(default_uv=uv_ant_tip),
                  origin=[-8.8, 63.0, cz + 0.9], rotation=[0, 0, -14], light_emission=14)
    ant_r1 = cube("antler_r_main", [3.6, 58.6, cz - 0.1], [5.6, 70.8, cz + 1.9], six_faces(default_uv=uv_ant_base),
                  origin=[4.6, 59.4, cz + 0.9], rotation=[0, 0, -50], light_emission=14)
    ant_r2 = cube("antler_r_mid", [12.0, 65.4, cz + 0.0], [13.8, 77.2, cz + 1.8], six_faces(default_uv=uv_ant_tip),
                  origin=[12.9, 66.2, cz + 0.9], rotation=[0, 0, -22], light_emission=14)
    ant_r3 = cube("antler_r_outer", [14.6, 69.2, cz + 0.1], [16.2, 79.0, cz + 1.7], six_faces(default_uv=uv_ant_tip),
                  origin=[15.4, 70.0, cz + 0.9], rotation=[0, 0, -48], light_emission=14)
    ant_r4 = cube("antler_r_in", [8.0, 62.2, cz + 0.1], [9.6, 71.4, cz + 1.7], six_faces(default_uv=uv_ant_tip),
                  origin=[8.8, 63.0, cz + 0.9], rotation=[0, 0, 14], light_emission=14)

    # Leaner hooded sleeves & warm-ivory bone claw hands (light_emission=10 on hands!)
    arm_l = cube("arm_left", [-16.8, 25.5, -4.0], [-11.2, 44.5, 2.0], six_faces(default_uv=uv_robe),
                 origin=[-12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=4)
    hand_l = cube("hand_left", [-16.2, 19.8, -3.2], [-11.8, 26.2, 1.4], six_faces(default_uv=uv_hand),
                  origin=[-12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)
    claw_l1 = cube("claw_l_1", [-16.0, 16.4, -2.7], [-14.9, 20.4, -1.4], six_faces(default_uv=uv_claw),
                   origin=[-12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)
    claw_l2 = cube("claw_l_2", [-14.3, 15.8, -2.7], [-13.2, 20.4, -1.4], six_faces(default_uv=uv_claw),
                   origin=[-12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)
    claw_l3 = cube("claw_l_3", [-12.6, 16.6, -2.7], [-11.5, 20.4, -1.4], six_faces(default_uv=uv_claw),
                   origin=[-12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)

    arm_r = cube("arm_right", [11.2, 25.5, -4.0], [16.8, 44.5, 2.0], six_faces(default_uv=uv_robe),
                 origin=[12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=4)
    hand_r = cube("hand_right", [11.8, 19.8, -3.2], [16.2, 26.2, 1.4], six_faces(default_uv=uv_hand),
                  origin=[12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)
    claw_r1 = cube("claw_r_1", [14.9, 16.4, -2.7], [16.0, 20.4, -1.4], six_faces(default_uv=uv_claw),
                   origin=[12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)
    claw_r2 = cube("claw_r_2", [13.2, 15.8, -2.7], [14.3, 20.4, -1.4], six_faces(default_uv=uv_claw),
                   origin=[12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)
    claw_r3 = cube("claw_r_3", [11.5, 16.6, -2.7], [12.6, 20.4, -1.4], six_faces(default_uv=uv_claw),
                   origin=[12.4, 44.0, -1.0], rotation=[0, 0, 0], light_emission=10)

    # Vertical trio of bright ivory crown rune orbs + 2 floating ivory MINI-SKULLS (yt_19/yt_20 & user spec!)
    orb_0 = cube("crown_orb_0", [-1.8, 63.2, cz - 1.8], [1.8, 66.8, cz + 1.8], six_faces(default_uv=uv_crown_orb), light_emission=14)
    orb_1 = cube("crown_orb_1", [-1.4, 68.0, cz - 1.4], [1.4, 70.8, cz + 1.4], six_faces(default_uv=uv_crown_orb), light_emission=15)
    orb_2 = cube("crown_orb_2", [-1.1, 72.2, cz - 1.1], [1.1, 74.4, cz + 1.1], six_faces(default_uv=uv_crown_orb), light_emission=15)
    mini_skull_chest = cube("mini_skull_chest", [-2.4, 35.6, -16.4], [2.4, 40.4, -11.6],
                            six_faces({"north": uv_skull}, default_uv=uv_bone), light_emission=14)
    mini_skull_crown = cube("mini_skull_crown", [-2.2, 69.8, -2.2], [2.2, 74.2, 2.2],
                            six_faces({"north": uv_skull}, default_uv=uv_bone), light_emission=14)

    els.extend([robe_bot, robe_mid, robe_top, drape_f, drape_b, plume_l, plume_r, plume_b_hi,
                mantle_l, mantle_r, mantle_c, mantle_v, fur_l, fur_r, fur_b,
                head, brow, eye_l, eye_r, cheek_l, cheek_r, snout_br, snout_tip, jaw,
                ant_l1, ant_l2, ant_l3, ant_l4, ant_r1, ant_r2, ant_r3, ant_r4,
                arm_l, hand_l, claw_l1, claw_l2, claw_l3,
                arm_r, hand_r, claw_r1, claw_r2, claw_r3,
                orb_0, orb_1, orb_2, mini_skull_chest, mini_skull_crown])

    # 3 BOLD tilted planetary chain-square rings arching dramatically around & above Outer God (yt_20!)
    ring_a = plane_y("orb_ring_a_p", -56.0, -56.0, 56.0, 56.0, 48.0, uv_orb_ring, emit=15)
    ring_b = plane_y("orb_ring_b_p", -60.0, -60.0, 60.0, 60.0, 54.0, uv_orb_ring, emit=15)
    ring_c = plane_y("orb_ring_c_p", -54.0, -54.0, 54.0, 54.0, 58.0, uv_orb_ring, emit=15)
    els.extend([ring_a, ring_b, ring_c])

    # Massive forward clap shockwave rings & pillar (yt_21!)
    blast_r1 = plane_y("vfx_final_blast_ring_1", -44.0, -30.0 - 44.0, 44.0, -30.0 + 44.0, 1.6, uv_blast, emit=15)
    blast_r2 = plane_y("vfx_final_blast_ring_2", -32.0, -30.0 - 32.0, 32.0, -30.0 + 32.0, 14.0, uv_blast, emit=15)
    pil_z = plane_z("vfx_blast_pillar_z", -18.0, 0.5, 18.0, 52.0, -30.0, uv_vpillar,
                    origin=[0, 26.0, -30.0], rotation=[0, 0, 0], emit=15)
    pil_x = plane_x("vfx_blast_pillar_x", 0.5, -30.0 - 18.0, 52.0, -30.0 + 18.0, 0.0, uv_vpillar,
                    origin=[0, 26.0, -30.0], rotation=[0, 0, 0], emit=15)
    b_arcs = []
    for ai in range(4):
        yaw = ai * 90.0 + 45.0
        ba = plane_z(f"vfx_final_arc_{ai}", -22.0, 3.0, 22.0, 22.0, -30.0, uv_arc,
                     origin=[0, 12.0, -30.0], rotation=[18, yaw, 0], emit=15)
        els.append(ba)
        b_arcs.append(ba["uuid"])
    els.extend([blast_r1, blast_r2, pil_z, pil_x])

    tree = [{"name": "root", "origin": [0, 0, 0], "children": [
        {"name": "ground_void_floor", "origin": [0, 0.45, 0], "children": [floor["uuid"]]},
        {"name": "summon_circle_under", "origin": [0, 0.65, 0], "children": [sub_circle["uuid"]]},
        {"name": "god_body", "origin": [0, 0, 0], "children": [
            robe_bot["uuid"], robe_mid["uuid"], robe_top["uuid"], drape_f["uuid"], drape_b["uuid"],
            plume_l["uuid"], plume_r["uuid"], plume_b_hi["uuid"],
            mantle_l["uuid"], mantle_r["uuid"], mantle_c["uuid"], mantle_v["uuid"],
            fur_l["uuid"], fur_r["uuid"], fur_b["uuid"],
            {"name": "god_head", "origin": [0, 50.0, -1.5], "children": [
                head["uuid"], brow["uuid"], eye_l["uuid"], eye_r["uuid"],
                cheek_l["uuid"], cheek_r["uuid"], snout_br["uuid"], snout_tip["uuid"], jaw["uuid"],
                {"name": "antlers_l", "origin": [-4.6, 59.4, 0.9], "rotation": [26, 0, 0], "children": [
                    ant_l1["uuid"], ant_l2["uuid"], ant_l3["uuid"], ant_l4["uuid"],
                ]},
                {"name": "antlers_r", "origin": [4.6, 59.4, 0.9], "rotation": [26, 0, 0], "children": [
                    ant_r1["uuid"], ant_r2["uuid"], ant_r3["uuid"], ant_r4["uuid"],
                ]},
            ]},
            {"name": "arm_l_grp", "origin": [-12.4, 44.0, -1.0], "children": [
                arm_l["uuid"], hand_l["uuid"], claw_l1["uuid"], claw_l2["uuid"], claw_l3["uuid"]
            ]},
            {"name": "arm_r_grp", "origin": [12.4, 44.0, -1.0], "children": [
                arm_r["uuid"], hand_r["uuid"], claw_r1["uuid"], claw_r2["uuid"], claw_r3["uuid"]
            ]},
        ]},
        {"name": "crown_orbs", "origin": [0, 68.8, 0.0], "children": [orb_0["uuid"], orb_1["uuid"], orb_2["uuid"]]},
        {"name": "mini_skulls", "origin": [0, 54.0, 0.0], "children": [mini_skull_chest["uuid"], mini_skull_crown["uuid"]]},
        {"name": "orbit_ring_a_tilt", "origin": [0, 48.0, 0], "rotation": [-24, 0, 18], "children": [
            {"name": "orbit_ring_a_spin", "origin": [0, 48.0, 0], "children": [ring_a["uuid"]]},
        ]},
        {"name": "orbit_ring_b_tilt", "origin": [0, 54.0, 0], "rotation": [-18, 0, -22], "children": [
            {"name": "orbit_ring_b_spin", "origin": [0, 54.0, 0], "children": [ring_b["uuid"]]},
        ]},
        {"name": "orbit_ring_c_tilt", "origin": [0, 58.0, 0], "rotation": [28, 0, 10], "children": [
            {"name": "orbit_ring_c_spin", "origin": [0, 58.0, 0], "children": [ring_c["uuid"]]},
        ]},
        {"name": "final_blast", "origin": [0, 1.0, -30.0], "children": [blast_r1["uuid"], blast_r2["uuid"], pil_z["uuid"], pil_x["uuid"], *b_arcs]},
    ]}]

    hide = lambda ln: {"scale": [kf(0.0, [0, 0, 0], "step"), kf(ln, [0, 0, 0], "step")]}
    tr_summon = {
        "final_blast": hide(1.10),
        "summon_circle_under": {"scale": [kf(0.0, [0.30, 1, 0.30]), kf(0.25, [1.08, 1, 1.08]), kf(0.55, [1, 1, 1]), kf(1.10, [1, 1, 1])]},
        "ground_void_floor": {"scale": [kf(0.0, [0.20, 1, 0.20]), kf(0.45, [1.04, 1, 1.04]), kf(0.80, [1, 1, 1]), kf(1.10, [1, 1, 1])]},
        "god_body": {"scale": [kf(0.0, [0.65, 0.58, 0.65]), kf(0.25, [0.82, 0.78, 0.82]),
                               kf(0.55, [0.98, 0.98, 0.98]), kf(0.85, [1.03, 1.03, 1.03]), kf(1.10, [1, 1, 1])]},
        "god_head": {"rotation": [kf(0.0, [-10, 0, 0]), kf(0.55, [4, 0, 0]), kf(0.95, [12, 0, 0]), kf(1.10, [8, 0, 0])]},
        "arm_l_grp": {"rotation": [kf(0.0, [10, 0, 6]), kf(0.55, [28, 0, -45]), kf(1.10, [24, 0, -110])]},
        "arm_r_grp": {"rotation": [kf(0.0, [10, 0, -6]), kf(0.55, [28, 0, 45]), kf(1.10, [24, 0, 110])]},
        "crown_orbs": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.35, [0, 0, 0], "step"), kf(0.65, [0.65, 0.65, 0.65]), kf(0.95, [1, 1, 1]), kf(1.10, [1, 1, 1])]},
        "mini_skulls": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.35, [0.5, 0.5, 0.5]), kf(0.85, [1.08, 1.08, 1.08]), kf(1.10, [1, 1, 1])]},
        "orbit_ring_a_tilt": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.30, [0.35, 1, 0.35]), kf(0.60, [0.80, 1, 0.80]), kf(0.95, [1, 1, 1]), kf(1.10, [1, 1, 1])]},
        "orbit_ring_b_tilt": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.35, [0.35, 1, 0.35]), kf(0.65, [0.80, 1, 0.80]), kf(0.95, [1, 1, 1]), kf(1.10, [1, 1, 1])]},
        "orbit_ring_c_tilt": {"scale": [kf(0.0, [0, 0, 0], "step"), kf(0.40, [0.35, 1, 0.35]), kf(0.70, [0.80, 1, 0.80]), kf(0.95, [1, 1, 1]), kf(1.10, [1, 1, 1])]},
    }
    tr_channel = {
        "final_blast": hide(2.00),
        "ground_void_floor": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 180, 0], "linear"), kf(2.00, [0, 360, 0], "linear")]},
        "summon_circle_under": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, -180, 0], "linear"), kf(2.00, [0, -360, 0], "linear")]},
        "god_body": {"scale": [kf(0.0, [1, 1, 1]), kf(1.00, [1.02, 1.03, 1.02]), kf(2.00, [1, 1, 1])]},
        "god_head": {"rotation": [kf(0.0, [8, 0, 0]), kf(1.00, [16, 0, 0]), kf(2.00, [8, 0, 0])]},
        "arm_l_grp": {"rotation": [kf(0.0, [24, 0, -110]), kf(1.00, [32, 0, -124]), kf(2.00, [24, 0, -110])]},
        "arm_r_grp": {"rotation": [kf(0.0, [24, 0, 110]), kf(1.00, [32, 0, 124]), kf(2.00, [24, 0, 110])]},
        "crown_orbs": {"position": [kf(0.0, [0, -0.8, 0]), kf(1.00, [0, 2.0, 0]), kf(2.00, [0, -0.8, 0])]},
        "mini_skulls": {
            "position": [kf(0.0, [0, -1.2, 0]), kf(1.00, [0, 2.0, 0]), kf(2.00, [0, -1.2, 0])],
            "rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 180, 0], "linear"), kf(2.00, [0, 360, 0], "linear")],
        },
        "orbit_ring_a_spin": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 180, 0], "linear"), kf(2.00, [0, 360, 0], "linear")]},
        "orbit_ring_b_spin": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, -180, 0], "linear"), kf(2.00, [0, -360, 0], "linear")]},
        "orbit_ring_c_spin": {"rotation": [kf(0.0, [0, 0, 0], "linear"), kf(1.00, [0, 180, 0], "linear"), kf(2.00, [0, 360, 0], "linear")]},
    }
    tr_blast = {
        "god_head": {"rotation": [kf(0.0, [8, 0, 0]), kf(0.15, [28, 0, 0]), kf(0.35, [-22, 0, 0]), kf(0.90, [-12, 0, 0]), kf(1.10, [0, 0, 0])]},
        "arm_l_grp": {"rotation": [kf(0.0, [24, 0, -110]), kf(0.15, [16, 0, -138]), kf(0.35, [80, 0, 28]),
                                   kf(0.65, [72, 0, 22]), kf(0.90, [54, 0, 24]), kf(1.10, [44, 0, 26])]},
        "arm_r_grp": {"rotation": [kf(0.0, [24, 0, 110]), kf(0.15, [16, 0, 138]), kf(0.35, [80, 0, -28]),
                                   kf(0.65, [72, 0, -22]), kf(0.90, [54, 0, -24]), kf(1.10, [44, 0, -26])]},
        "final_blast": {
            "scale": [kf(0.0, [0, 0, 0], "step"), kf(0.20, [0, 0, 0], "step"),
                      kf(0.35, [1.25, 1.15, 1.25]), kf(0.65, [1.75, 1.35, 1.75]),
                      kf(0.90, [1.55, 0.85, 1.55]), kf(1.10, [0, 0, 0])],
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.35, [0, 12, 0]), kf(0.90, [0, 108, 0])],
        },
        "god_body": {
            "rotation": [kf(0.0, [0, 0, 0]), kf(0.15, [8, 0, 0]), kf(0.35, [-10, 0, 0]),
                         kf(0.65, [-8, 0, 0]), kf(0.90, [-3, 0, 0]), kf(1.10, [0, 0, 0])],
            "scale": [kf(0.0, [1, 1, 1]), kf(0.95, [1, 1, 1]), kf(1.10, [0, 0, 0])],
        },
        "crown_orbs": {"scale": [kf(0.0, [1, 1, 1]), kf(0.35, [1.28, 1.28, 1.28]), kf(0.95, [1, 1, 1]), kf(1.10, [0, 0, 0])]},
        "mini_skulls": {"scale": [kf(0.0, [1, 1, 1]), kf(0.35, [1.25, 1.25, 1.25]), kf(0.95, [1, 1, 1]), kf(1.10, [0, 0, 0])]},
        "orbit_ring_a_tilt": {"scale": [kf(0.0, [1, 1, 1]), kf(0.35, [1.14, 1, 1.14]), kf(0.95, [0.98, 1, 0.98]), kf(1.10, [0, 1, 0])]},
        "orbit_ring_b_tilt": {"scale": [kf(0.0, [1, 1, 1]), kf(0.35, [1.14, 1, 1.14]), kf(0.95, [0.98, 1, 0.98]), kf(1.10, [0, 1, 0])]},
        "orbit_ring_c_tilt": {"scale": [kf(0.0, [1, 1, 1]), kf(0.35, [1.14, 1, 1.14]), kf(0.95, [0.98, 1, 0.98]), kf(1.10, [0, 1, 0])]},
        "summon_circle_under": {"scale": [kf(0.0, [1, 1, 1]), kf(0.95, [0.96, 1, 0.96]), kf(1.10, [0, 1, 0])]},
        "ground_void_floor": {"scale": [kf(0.0, [1, 1, 1]), kf(0.35, [1.08, 1, 1.08]), kf(0.95, [0.96, 1, 0.96]), kf(1.10, [0, 1, 0])]},
    }

    save_vfx_bbmodel("tw_vfx_outer_god", atlas, els, tree, [
        ("summon_unfold", 1.10, "once", tr_summon),
        ("ritual_channel", 2.00, "loop", tr_channel),
        ("final_slam_blast", 1.10, "once", tr_blast),
    ])


if __name__ == "__main__":
    build_athame_idle()
    build_thread_halo()
    build_sigil_scroll()
    build_crow_hex()
    build_flying_flasks()
    build_eldritch_elixirs()
    build_doomspike()
    build_circle_wings()
    build_abyssal_crucible()
    build_spell_circle()
    build_outer_god()
    print("\n=== All 10 BetterModel VFX assets built successfully! ===")
