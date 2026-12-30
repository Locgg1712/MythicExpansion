#!/usr/bin/env python3
"""build_threadweaver_weapons.py — Phase 1 True-3D Weapon & Cosmetic Hat Generator.

Generates MCModels-grade Blockbench 5.0 models for:
  1. tw_weapon_athame.bbmodel   — Eye-Seal Athame ceremonial dagger (weapon_hd, 128x128 atlas)
  2. tw_cosmetic_witch_hat.bbmodel — Outer Gods pointed witch hat (weapon/display, 64x64 atlas)

Grounded directly in verified in-game showcase frames (yt_01, yt_03, yt_04) and ref_01.
Strict Blockbench 5.0 rules: box_uv=false, all 6 face keys, coords in [-16, 32],
single-axis rotations in {-45, -22.5, 0, 22.5, 45}, seamless 0.3-0.6u overlaps, explicit grip/wrap.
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
MODELS_DIR = PACK_DIR / "models"
MODELS_DIR.mkdir(parents=True, exist_ok=True)


def uid():
    return str(_uuid.uuid4())


def hex_rgb(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def hex_rgba(h, a=255):
    r, g, b = hex_rgb(h)
    return (r, g, b, a)


# ---------------------------------------------------------------------------
# Verified In-Game Color Palettes (from RESEARCH.md — yt_01, yt_03, yt_04, ref_01)
# Kept crisp and disciplined (<= 28 colors total on weapon atlas)
# ---------------------------------------------------------------------------
C_INK       = hex_rgb("#1d0d30")  # deep void indigo-black pupil & dark recess
C_INK_RED   = hex_rgb("#381c1d")  # dark iron-blood shadow
C_WINE_DK   = hex_rgb("#490210")  # blade cutting-edge dark ink contour
C_WINE      = hex_rgb("#63102d")  # deep ruby fuller shadow
C_RUBY_DK   = hex_rgb("#961533")  # ruby mid-dark spine
C_RUBY      = hex_rgb("#c81d3f")  # main ruby body
C_RUBY_BRT  = hex_rgb("#e03052")  # lit ruby bevel
C_CRIMSON   = hex_rgb("#f04d65")  # bright crimson energy edge
C_CORAL     = hex_rgb("#ff7a8a")  # specular razor highlight
C_PINK_CORE = hex_rgb("#ffb3c2")  # selective emissive blade edge glint (small!)

C_BRONZE_DK = hex_rgb("#4a2618")  # deep warm bronze recess (image.png)
C_BRONZE    = hex_rgb("#6e442c")  # warm bronze frame shadow
C_GOLD_MID  = hex_rgb("#8b5a3c")  # warm bronze-brown eye frame (image.png)
C_GOLD_BRT  = hex_rgb("#b87c52")  # lit warm bronze trim
C_GOLD_GLOW = hex_rgb("#fff2a8")  # pale cream-yellow bottom eye band (image.png)
C_CREAM_GLW = hex_rgb("#fff6c4")  # bright inner eye corner & peak glint

C_GRIP_DK   = hex_rgb("#5c3926")  # leather wrap recess
C_GRIP_MID  = hex_rgb("#9f694c")  # leather wrap mid
C_GRIP_LT   = hex_rgb("#cd8d65")  # warm cross-band
C_GRIP_HI   = hex_rgb("#f2c1a2")  # cream parchment wrap highlight (yt_03!)

C_ORANGE_EY = hex_rgb("#ee8a30")  # middle eye flame rim (image.png)
C_RED_EY    = hex_rgb("#e83018")  # bright fiery crimson-red top eye band (image.png)
C_PUPIL_DK  = hex_rgb("#24080e")  # solid deep mahogany-black eye pupil
C_BLOOD_DRP = hex_rgb("#ff2a55")  # vivid crimson-pink blood droplet
C_BLOOD_MID = hex_rgb("#d4143a")  # blood droplet midtone

# Hat palette (100% blood-red crimson per user spec)
C_HAT_INK   = hex_rgb("#2b030a")
C_HAT_DK    = hex_rgb("#4d0815")
C_HAT_MID   = hex_rgb("#7d0f22")
C_HAT_BRT   = hex_rgb("#a8152f")
C_HAT_HI    = hex_rgb("#d42240")
C_BAND_DK   = hex_rgb("#3d0510")
C_BAND_MID  = hex_rgb("#5c0918")
C_BAND_BRT  = hex_rgb("#8f1229")


# ---------------------------------------------------------------------------
# Crisp Pixel-Art Atlas Packer + Emissive Map Builder
# ---------------------------------------------------------------------------
class PixelAtlas:
    def __init__(self, w=128, h=128):
        self.w, self.h = w, h
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self._x = 1
        self._y = 1
        self._row_h = 0

    def add(self, arr_rgba, emit_mask=None):
        """Pack HxWx4 uint8 array; returns integer UV [u0, v0, u1, v1]."""
        sh, sw = arr_rgba.shape[:2]
        if self._x + sw + 1 > self.w:
            self._x = 1
            self._y += self._row_h + 1
            self._row_h = 0
        if self._y + sh + 1 > self.h:
            raise RuntimeError(f"Atlas overflow placing {sw}x{sh} at ({self._x},{self._y})")
        x0, y0 = self._x, self._y
        self._x += sw + 1
        self._row_h = max(self._row_h, sh)
        self.img.paste(Image.fromarray(arr_rgba.astype(np.uint8), "RGBA"), (x0, y0))
        if emit_mask is not None:
            em = np.zeros_like(arr_rgba, dtype=np.uint8)
            em[emit_mask] = arr_rgba[emit_mask].astype(np.uint8)
            self.emit.paste(Image.fromarray(em, "RGBA"), (x0, y0))
        return [x0, y0, x0 + sw, y0 + sh]

    def solid(self, w, h, rgb, emit=False, border=None, hi_top=None, sh_bot=None):
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        arr[:, :, :3] = rgb
        arr[:, :, 3] = 255
        if border is not None:
            arr[0, :, :3] = border
            arr[-1, :, :3] = border
            arr[:, 0, :3] = border
            arr[:, -1, :3] = border
        if hi_top is not None and h >= 2:
            arr[0, :, :3] = hi_top
        if sh_bot is not None and h >= 2:
            arr[-1, :, :3] = sh_bot
        em = np.ones((h, w), dtype=bool) if emit else None
        return self.add(arr, em)

    def save_pair(self, png_path: Path):
        self.img.save(png_path)
        self.emit.save(png_path.with_name(png_path.stem + "_e.png"))

    def png_b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")


def make_face(uv, tex_idx=0, rot=0):
    return {"uv": uv, "texture": tex_idx, **({"rotation": rot} if rot else {})}


def null_face():
    return {"uv": [0, 0, 0, 0], "texture": None}


def all_six_faces(uv_map, default_uv=None):
    faces = {}
    for f in ("north", "east", "south", "west", "up", "down"):
        if f in uv_map:
            v = uv_map[f]
            faces[f] = null_face() if v is None else make_face(v)
        elif default_uv is not None:
            faces[f] = make_face(default_uv)
        else:
            faces[f] = null_face()
    return faces


def make_cube(name, p_from, p_to, faces, origin=None, rotation=None, light_emission=None):
    el = {
        "name": name,
        "box_uv": False,
        "rescale": False,
        "locked": False,
        "type": "cube",
        "from": [round(float(v), 3) for v in p_from],
        "to": [round(float(v), 3) for v in p_to],
        "autouv": 0,
        "color": 0,
        "origin": [round(float(v), 3) for v in (origin if origin is not None else [(p_from[i] + p_to[i]) * 0.5 for i in range(3)])],
        "rotation": [round(float(v), 3) for v in (rotation if rotation is not None else [0, 0, 0])],
        "faces": faces,
        "uuid": uid(),
    }
    if light_emission is not None:
        el["light_emission"] = int(light_emission)
    return el


def build_bbmodel(name, res_w, res_h, elements, groups_tree, atlas: PixelAtlas, display=None):
    """Assemble Blockbench 5.0 .bbmodel (top-level groups[] + UUID outliner)."""
    tex_uuid = uid()
    groups = []
    outliner = []

    def walk(nodes):
        out = []
        for item in nodes:
            if isinstance(item, str):
                out.append(item)
            else:
                g_uuid = uid()
                groups.append({
                    "name": item["name"],
                    "origin": [round(float(v), 3) for v in item.get("origin", [8, 8, 8])],
                    "rotation": [round(float(v), 3) for v in item.get("rotation", [0, 0, 0])],
                    "color": item.get("color", 0),
                    "uuid": g_uuid,
                    "export": True,
                    "mirror_uv": False,
                    "isOpen": True,
                    "locked": False,
                    "visibility": True,
                    "autouv": 0,
                })
                out.append({
                    "uuid": g_uuid,
                    "isOpen": True,
                    "children": walk(item.get("children", [])),
                })
        return out

    outliner = walk(groups_tree)
    m = {
        "meta": {
            "format_version": "5.0",
            "model_format": "java_block",
            "box_uv": False,
        },
        "name": name,
        "model_identifier": name,
        "visible_box": [1, 1, 0],
        "variable_placeholders": "",
        "resolution": {"width": res_w, "height": res_h},
        "elements": elements,
        "groups": groups,
        "outliner": outliner,
        "textures": [{
            "path": f"{name}.png",
            "name": f"{name}.png",
            "folder": "item",
            "namespace": "threadweaver",
            "id": "0",
            "width": res_w,
            "height": res_h,
            "uv_width": res_w,
            "uv_height": res_h,
            "particle": False,
            "use_as_default": False,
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
            "uuid": tex_uuid,
            "relative_path": f"{name}.png",
            "source": "data:image/png;base64," + atlas.png_b64(),
        }],
    }
    if display:
        m["display"] = display
    return m


# ---------------------------------------------------------------------------
# Sprite Painters for Eye-Seal Athame (crisp pixel art, zero muddy noise!)
# ---------------------------------------------------------------------------
def paint_blade_edge_plane(w=12, h=26):
    """Crisp serrated curved ruby-crimson blade plane matching yt_01 & yt_04.
    Width 12 px = 6u (x: 5..11), Height 26 px = 13u (y: 10.2..23.2).
    """
    # Exact pixel mask (row 0 = tip, row 25 = base collar)
    # Sleek curved needle tip tapering 1 -> 2 -> 3 -> 4 -> 5 px with crisp serrations
    rows = [
        ".X..........",  # 0  needle tip curving -X (1 px)
        ".XX.........",  # 1  (2 px)
        ".XXX........",  # 2  (3 px)
        ".XXXX.......",  # 3  (4 px)
        "..XXXXX.....",  # 4  (5 px)
        "..XXXXXX....",  # 5  (6 px)
        "..XXXXXXX...",  # 6  serrated step
        "...XXXXXXX..",  # 7
        "...XXXXXXXX.",  # 8
        "...XXXXXXXX.",  # 9  sleek upper belly
        "...XXXXXXXX.",  # 10
        "...XXXXXXXX.",  # 11
        "...XXXXXXX..",  # 12 notch
        "...XXXXXXXX.",  # 13
        "....XXXXXXX.",  # 14
        "....XXXXXXX.",  # 15
        "....XXXXXXX.",  # 16
        "...XXXXXXXX.",  # 17 lower flare
        "...XXXXXXXXX",  # 18
        "...XXXXXXXXX",  # 19
        "..XXXXXXXXXX",  # 20
        "..XXXXXXXXXX",  # 21
        ".XXXXXXXXXXX",  # 22 ricasso guard seat
        ".XXXXXXXXXXX",  # 23
        "..XXXXXXXXXX",  # 24
        "..XXXXXXXXXX",  # 25
    ]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y, rstr in enumerate(rows):
        filled = [x for x, ch in enumerate(rstr) if ch == "X"]
        if not filled:
            continue
        x_lo, x_hi = filled[0], filled[-1]
        for x in filled:
            # x == x_hi is the -X FRONT cutting edge meeting the glowing blood wisps!
            # x == x_lo is the +X REAR spine facing the rear blade wings!
            if x == x_hi:
                col = C_CORAL if y <= 9 else C_CRIMSON if y <= 19 else C_RUBY_BRT
                is_em = (y <= 21)
            elif x == x_hi - 1:
                col = C_CORAL if y <= 5 else C_CRIMSON if y <= 15 else C_RUBY_BRT
                is_em = (y <= 15)
            elif x == x_lo:
                col = C_CORAL if y <= 2 else C_CRIMSON if y <= 6 else C_RUBY if y <= 16 else C_RUBY_DK
                is_em = (y <= 4)
            elif x == x_lo + 1:
                col = C_CRIMSON if y <= 5 else C_RUBY_BRT if y <= 12 else C_RUBY
                is_em = (y <= 4)
            else:
                mid = (x_lo + x_hi) * 0.5
                if y <= 5:
                    col = C_CORAL if y <= 2 else C_CRIMSON
                    is_em = True
                elif x > mid:
                    col = C_RUBY_BRT
                    is_em = False
                else:
                    col = C_RUBY
                    is_em = False
            arr[y, x] = (col[0], col[1], col[2], 255)
            em[y, x] = is_em
    return arr, em


def paint_wing_membrane(w=10, h=16, flip=False):
    """Swept-up jagged crimson-magenta wing crest rising above the eye hub (matching image.png)."""
    rows = [
        "X.........",  # 0 soaring outer quill tip
        "XX........",  # 1
        "XXX.......",  # 2
        "XXXX......",  # 3
        "XXXX.X....",  # 4 upper feather barb
        "XXXXXX....",  # 5
        "XXXXXXX...",  # 6
        "XXXXXXXX..",  # 7
        "XXXXXXXXX.",  # 8 inner crest sweep
        "XXXXXXXXXX",  # 9 hub upper attachment
        "XXXXXXXXXX",  # 10 hub mid attachment
        ".XXXXXXXXX",  # 11
        ".XXX.XXXXX",  # 12 scalloped lower wing cut
        "..XX..XXXX",  # 13
        ".......XXX",  # 14 lower spur tip
        "........XX",  # 15
    ]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y, rstr in enumerate(rows):
        for x, ch in enumerate(rstr):
            if ch != "X":
                continue
            tx = (w - 1 - x) if flip else x
            if x == 0 and y <= 5:
                col = C_GOLD_BRT if y <= 3 else C_GOLD_MID
                is_em = (y <= 1)
            elif y <= 3 and x <= 3:
                col = C_CORAL if (y <= 2 and x <= 2) else C_CRIMSON
                is_em = True
            elif y <= 6 and x <= 4:
                col = C_CRIMSON if x <= 2 else C_RUBY_BRT
                is_em = (x <= 2)
            elif x == w - 1 or (y >= 10 and x >= 6):
                col = C_WINE_DK if y >= 13 else C_WINE
                is_em = False
            elif y <= 10:
                col = C_RUBY_BRT if x <= 5 else C_RUBY
                is_em = False
            else:
                col = C_RUBY_DK if (x + y) % 2 == 0 else C_WINE
                is_em = False
            arr[y, tx] = (col[0], col[1], col[2], 255)
            em[y, tx] = is_em
    return arr, em


def paint_blood_wisp_ribbon(w=8, h=20):
    """Sleek curling glowing crimson-pink blood plume (bottom 3 rows clear for clean drift)."""
    rows = [
        ".....X..",  # 0 small top spark
        "........",  # 1
        "....XX..",  # 2 curling upper tip
        "...XXX..",  # 3
        "..XXXX..",  # 4
        "..XXX...",  # 5
        "..XXX...",  # 6
        "...XXX..",  # 7
        "...XXXX.",  # 8 mid flowing swell
        "..XXXXX.",  # 9
        "..XXXXX.",  # 10
        ".XXXXX..",  # 11
        ".XXXX...",  # 12
        "..XXXX..",  # 13
        "...XXX..",  # 14 trailing lower wisp
        "....XX..",  # 15
        "....X...",  # 16
        "........",  # 17 clear buffer for dy=1..3 drift
        "........",  # 18
        "........",  # 19
    ]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y, rstr in enumerate(rows):
        for x, ch in enumerate(rstr):
            if ch != "X":
                continue
            if y <= 2:
                col = C_CORAL
            elif y <= 10:
                col = C_BLOOD_DRP if (x + y) % 2 == 0 else C_CRIMSON
            else:
                col = C_BLOOD_MID if y >= 15 else C_BLOOD_DRP
            arr[y, x] = (col[0], col[1], col[2], 255)
            em[y, x] = True
    return arr, em


def paint_rear_demon_wing(w=20, h=20):
    """Soaring classic imp/demon bat wing (x=0 hub root, x=19 soaring outer tip, y=0 peak).

    - Sweeping diagonal leading wing arm rising from hub (0, 10..14) past elbow horn (6..7, 3..5)
      all the way up to a razor soaring outer wingtip spike (18..19, 0..2).
    - Bold rich crimson-ruby bat membrane with 3 deep concave crescent scallops (NO flat shelf,
      NO toothpick dangling sticks!) framed by crisp non-emissive bronze bone ribs.
    """
    rows = [
        "..................BB",  # 0  soaring outer tip
        ".................BBB",  # 1
        ".......B........BBBB",  # 2  thumb-claw horn + outer spine
        "......BB......BBBBBM",  # 3
        ".....BBBB...BBBBMMMM",  # 4
        "....BBBBBBBBBBMMMMMM",  # 5  continuous leading bone arm
        "...BBBBMMMMMBMMMMMMM",  # 6  solid crimson web, mid rib x=12
        "..BBBBMMMMMMBMMMMMM.",  # 7  outer concave crescent curves inward
        ".BBBBMMMMMMMBMMMM...",  # 8
        "BBBBMMMMMMMMBMMM....",  # 9
        "BBBBMMBMMMMMBMMM....",  # 10 inner rib x=6 + mid rib x=12
        "BBBMMMBMMMMMBMM.....",  # 11 continuous web above mid crescent arch
        "BBBMMMBMM..MBM......",  # 12 smooth concave mid arch (zero vertical slits!)
        "BB.MMMBM....BB......",  # 13 inner arch + mid bat-wing tip
        "...MMMB.....BB......",  # 14
        "....MMB......B......",  # 15 inner claw tapers cleanly
        ".....BB.............",  # 16 inner claw tip
        "......B.............",  # 17 sharp point
        "....................",  # 18
        "....................",  # 19
    ]
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)

    for y, rstr in enumerate(rows):
        if len(rstr) != w:
            raise ValueError(f"Row {y} length {len(rstr)} != {w}")
        for x, ch in enumerate(rstr):
            if ch == ".":
                continue
            if ch == "B":
                is_top = (y == 0) or (rows[y - 1][x] == ".")
                is_bot = (y == h - 1) or (rows[y + 1][x] == ".")
                is_tip = (y <= 1 and x >= 17) or (y <= 3 and x == 6) or (y >= 16) or (x >= 17 and y >= 13)
                if is_tip:
                    col = C_GOLD_BRT if is_top else C_GOLD_MID
                elif is_top and y <= 6:
                    col = C_GOLD_BRT
                elif is_bot and y >= 5:
                    col = C_BRONZE_DK
                elif y <= 6:
                    col = C_GOLD_MID if (x + y) % 3 != 0 else C_GOLD_BRT
                else:
                    col = C_BRONZE if (y % 2 == 0) else C_BRONZE_DK
                arr[y, x] = (col[0], col[1], col[2], 255)
                em[y, x] = False
            elif ch == "M":
                dist_top = 0
                ty = y - 1
                while ty >= 0 and rows[ty][x] == "M":
                    dist_top += 1
                    ty -= 1
                dist_bot = 0
                by = y + 1
                while by < h and rows[by][x] == "M":
                    dist_bot += 1
                    by += 1
                is_low_rim = (dist_bot == 0) or (y < h - 1 and rows[y + 1][x] == ".")
                if is_low_rim and y >= 8:
                    col = C_CORAL if (y >= 12 and x >= 12) else C_CRIMSON
                    is_em = True
                elif dist_top <= 1:
                    col = C_WINE if y <= 7 else C_RUBY_DK
                    is_em = False
                elif dist_bot == 1 and y >= 7:
                    col = C_RUBY_BRT
                    is_em = ((x + y) % 2 == 0)
                elif (x + y) % 5 == 0 and y >= 7:
                    col = C_CRIMSON
                    is_em = True
                else:
                    col = C_RUBY if dist_top <= 3 else C_RUBY_BRT
                    is_em = False
                arr[y, x] = (col[0], col[1], col[2], 255)
                em[y, x] = is_em
    return arr, em


def paint_grip_wrap(w=4, h=10):
    """Cream-parchment cross-wrapped grip matching yt_03_icon_wheel_7.png."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        for x in range(w):
            band = (x + y) % 4
            if y == 0 or y == h - 1:
                col = C_BRONZE
            elif band == 0:
                col = C_GRIP_DK
            elif band == 1:
                col = C_GRIP_MID
            elif band == 2:
                col = C_GRIP_LT
            else:
                col = C_GRIP_HI
            arr[y, x] = (*col, 255)
    return arr


def paint_eye_pupil_recess(w=6, h=6):
    """Exact image.png 3-band eye cavity: solid dark-maroon/black pupil, fiery red top, orange mid, cream-yellow bottom."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            # Vertical 3-band glowing sclera surrounding solid dark pupil
            if y == 0:
                col = C_RED_EY
                em[y, x] = True
            elif y == 1:
                col = C_RED_EY if (x == 0 or x == w - 1) else C_PUPIL_DK
                em[y, x] = (x == 0 or x == w - 1)
            elif y in (2, 3):
                if x == 0 or x == w - 1:
                    col = C_ORANGE_EY
                    em[y, x] = True
                else:
                    col = C_PUPIL_DK
                    em[y, x] = False
            elif y == 4:
                col = C_GOLD_GLOW if (x == 0 or x == w - 1) else C_PUPIL_DK
                em[y, x] = (x == 0 or x == w - 1)
            else:
                col = C_GOLD_GLOW
                em[y, x] = True
            arr[y, x] = (*col, 255)
    return arr, em


def paint_eye_bulge_square(w=10, h=10):
    """Large bulging 3D square eye matching 7da57bc8/image.png: fiery red top, orange mid, cream-yellow lower/bottom rim, bold dark pupil."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    for y in range(h):
        for x in range(w):
            in_pupil = (2 <= x <= w - 3) and (2 <= y <= h - 3)
            if in_pupil:
                arr[y, x] = (*C_PUPIL_DK, 255)
                em[y, x] = False
            elif y <= 1:
                arr[y, x] = (*C_RED_EY, 255)
                em[y, x] = True
            elif y <= 4:
                arr[y, x] = (*C_ORANGE_EY, 255)
                em[y, x] = True
            else:
                arr[y, x] = (*C_GOLD_GLOW, 255)
                em[y, x] = True
    return arr, em


def paint_hub_frame_face(w=10, h=2):
    """Warm bronze-brown frame bar matching image.png."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    for y in range(h):
        for x in range(w):
            if x == 0 or x == w - 1:
                col = C_BRONZE_DK
            elif y == 0:
                col = C_GOLD_BRT
            else:
                col = C_GOLD_MID
            arr[y, x] = (*col, 255)
    return arr


def paint_float_droplet(w=4, h=4):
    """Pure luminous crimson-pink blood droplet (ZERO dark outline ring)."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    arr[0, 1] = (*C_PINK_CORE, 255)
    arr[1, 1] = (*C_BLOOD_DRP, 255); arr[1, 2] = (*C_CRIMSON, 255)
    arr[2, 0] = (*C_CRIMSON, 255);   arr[2, 1] = (*C_BLOOD_DRP, 255); arr[2, 2] = (*C_BLOOD_MID, 255)
    arr[3, 1] = (*C_BLOOD_MID, 255); arr[3, 2] = (*C_BLOOD_MID, 255)
    em[0, 1] = True; em[1, 1] = True; em[1, 2] = True; em[2, 0] = True; em[2, 1] = True
    return arr, em


def paint_collar_emblem(w=6, h=4):
    """Ornate dark-crimson lower collar with centered miniature square ruby jewel."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    arr[:, :, :3] = C_WINE
    arr[:, :, 3] = 255
    arr[0, :, :3] = C_GOLD_MID
    arr[-1, :, :3] = C_BRONZE
    # centered tiny jewel
    arr[1:3, 2:4, :3] = C_CRIMSON
    arr[1, 2, :3] = C_CORAL
    em[1, 2] = True
    return arr, em


def build_eye_seal_athame():
    """Build tw_weapon_athame.bbmodel (weapon_hd, 128x128 atlas, seamless overlaps, grip centered)."""
    atlas = PixelAtlas(128, 128)

    # Pack textures with clean integer pixel counts (~2 px/BB-unit for crisp HD look on blade/hub)
    uv_blade_arr, em_blade = paint_blade_edge_plane(12, 26)
    uv_blade_front = atlas.add(uv_blade_arr, em_blade)
    uv_blade_back  = atlas.add(uv_blade_arr[:, ::-1, :], em_blade[:, ::-1])

    uv_spine = atlas.solid(2, 18, C_RUBY_DK, hi_top=C_CRIMSON, sh_bot=C_WINE)
    uv_spine_side = atlas.solid(2, 18, C_WINE, hi_top=C_RUBY, sh_bot=C_WINE_DK)
    uv_bevel = atlas.solid(4, 14, C_RUBY_BRT, hi_top=C_CRIMSON, sh_bot=C_RUBY_DK)
    uv_bevel_side = atlas.solid(1, 14, C_RUBY, hi_top=C_CRIMSON, sh_bot=C_WINE)

    uv_rw_dk = atlas.solid(6, 6, C_RUBY_DK, hi_top=C_RUBY_BRT, sh_bot=C_WINE)
    uv_rw_brt = atlas.solid(6, 6, C_CRIMSON, hi_top=C_CORAL, sh_bot=C_RUBY_BRT, emit=True)
    uv_rw_frame = atlas.solid(6, 6, C_GOLD_MID, hi_top=C_GOLD_BRT, sh_bot=C_BRONZE)
    rw_arr, rw_em = paint_rear_demon_wing(20, 20)
    uv_rw_web_b = atlas.add(rw_arr, rw_em)
    uv_rw_web_f = atlas.add(rw_arr[:, ::-1, :], rw_em[:, ::-1])
    uv_wisp_arr, em_wisp = paint_blood_wisp_ribbon(8, 20)
    uv_wisp_f = atlas.add(uv_wisp_arr, em_wisp)
    uv_wisp_b = atlas.add(uv_wisp_arr[:, ::-1, :], em_wisp[:, ::-1])

    uv_gold_bar = atlas.add(paint_hub_frame_face(10, 2))
    uv_gold_vbar = atlas.add(np.rot90(paint_hub_frame_face(10, 2)))
    uv_gold_side = atlas.solid(4, 10, C_GOLD_MID, hi_top=C_GOLD_BRT, sh_bot=C_BRONZE)
    uv_gold_cap = atlas.solid(4, 4, C_GOLD_BRT, border=C_BRONZE)
    uv_gold_spur = atlas.solid(2, 8, C_GOLD_BRT, hi_top=C_CREAM_GLW, sh_bot=C_BRONZE)

    uv_eye_arr, em_eye = paint_eye_bulge_square(10, 10)
    uv_eye_face = atlas.add(uv_eye_arr, em_eye)
    uv_eye_side_cream = atlas.solid(4, 4, C_GOLD_GLOW, hi_top=C_CREAM_GLW, sh_bot=C_ORANGE_EY, emit=True)
    uv_eye_side_red = atlas.solid(4, 4, C_RED_EY, hi_top=C_ORANGE_EY, sh_bot=C_RED_EY, emit=True)
    uv_eye_pupil_core = atlas.solid(4, 4, C_PUPIL_DK)

    uv_grip_face = atlas.add(paint_grip_wrap(4, 10))
    uv_grip_top = atlas.solid(4, 4, C_GRIP_DK)

    uv_collar_arr, em_collar = paint_collar_emblem(6, 4)
    uv_collar = atlas.add(uv_collar_arr, em_collar)
    uv_collar_side = atlas.solid(3, 4, C_WINE, hi_top=C_GOLD_MID, sh_bot=C_BRONZE)
    uv_pommel = atlas.solid(4, 3, C_GOLD_MID, hi_top=C_GOLD_BRT, sh_bot=C_BRONZE_DK)
    uv_pommel_gem = atlas.solid(2, 2, C_CRIMSON, emit=True)

    uv_drop_arr, em_drop = paint_float_droplet(4, 4)
    uv_drop_f = atlas.add(uv_drop_arr, em_drop)
    uv_drop_b = atlas.add(uv_drop_arr[:, ::-1, :], em_drop[:, ::-1])
    uv_drop_solid = atlas.solid(2, 2, C_BLOOD_DRP, hi_top=C_PINK_CORE, emit=True)

    # Geometry centered on X=8, Z=8, extending +Y from -1.6 to +23.2 (~24.8u = 1.55 blocks)
    els = []

    # 1. POMMEL (Y -1.6 .. +0.2, overlaps grip by 0.4u)
    p_cap = make_cube("pommel_cap", [6.8, -0.9, 6.8], [9.2, 0.2, 9.2],
                      all_six_faces({}, default_uv=uv_pommel))
    p_tip = make_cube("pommel_diamond", [7.2, -1.6, 7.2], [8.8, -0.7, 8.8],
                      all_six_faces({}, default_uv=uv_pommel_gem),
                      origin=[8, -1.15, 8], rotation=[0, 0, 45], light_emission=10)
    els.extend([p_cap, p_tip])

    # 2. GRIP (Y -0.2 .. +4.6, 4.8u tall — explicit grip name for --auto-grip!)
    g_core = make_cube("grip", [7.2, -0.2, 7.2], [8.8, 4.6, 8.8],
                       all_six_faces({"north": uv_grip_face, "south": uv_grip_face,
                                      "east": uv_grip_face, "west": uv_grip_face,
                                      "up": uv_grip_top, "down": uv_grip_top}))
    # Lower & upper gold wrap rings for richer silhouette & overlap continuity
    g_ring_lo = make_cube("grip_ring_lower", [6.9, 0.1, 6.9], [9.1, 0.7, 9.1],
                          all_six_faces({}, default_uv=uv_gold_cap))
    g_ring_hi = make_cube("grip_ring_upper", [6.9, 3.6, 6.9], [9.1, 4.2, 9.1],
                          all_six_faces({}, default_uv=uv_gold_cap))
    els.extend([g_core, g_ring_lo, g_ring_hi])

    # 3. LOWER COLLAR & SUB-GEM (Y +4.0 .. +6.4, overlaps grip & hub by 0.4-0.5u)
    col_main = make_cube("collar_body", [6.5, 4.0, 6.9], [9.5, 6.3, 9.1],
                         all_six_faces({"north": uv_collar, "south": uv_collar,
                                        "east": uv_collar_side, "west": uv_collar_side,
                                        "up": uv_gold_cap, "down": uv_gold_cap}))
    col_prong_l = make_cube("collar_prong_left", [5.7, 4.5, 7.5], [6.8, 5.7, 8.5],
                            all_six_faces({}, default_uv=uv_gold_spur),
                            origin=[6.5, 5.1, 8.0], rotation=[0, 0, 22.5])
    col_prong_r = make_cube("collar_prong_right", [9.2, 4.5, 7.5], [10.3, 5.7, 8.5],
                            all_six_faces({}, default_uv=uv_gold_spur),
                            origin=[9.5, 5.1, 8.0], rotation=[0, 0, -22.5])
    els.extend([col_main, col_prong_l, col_prong_r])

    # 4. LARGE BULGING 3D SQUARE EYE-SEAL HUB (Y +5.5 .. +11.1, X 5.2 .. 10.8, matching 7da57bc8/image.png!)
    hub_bot = make_cube("hub_frame_bottom", [5.2, 5.5, 7.15], [10.8, 6.35, 8.85],
                        all_six_faces({"north": uv_gold_bar, "south": uv_gold_bar,
                                       "east": uv_gold_side, "west": uv_gold_side,
                                       "up": uv_gold_side, "down": uv_gold_side}))
    hub_top = make_cube("hub_frame_top", [5.2, 10.25, 7.15], [10.8, 11.1, 8.85],
                        all_six_faces({"north": uv_gold_bar, "south": uv_gold_bar,
                                       "east": uv_gold_side, "west": uv_gold_side,
                                       "up": uv_gold_side, "down": uv_gold_side}))
    hub_l = make_cube("hub_frame_left", [5.2, 6.15, 7.15], [6.05, 10.45, 8.85],
                      all_six_faces({"north": uv_gold_vbar, "south": uv_gold_vbar,
                                     "east": uv_gold_side, "west": uv_gold_side,
                                     "up": uv_gold_cap, "down": uv_gold_cap}))
    hub_r = make_cube("hub_frame_right", [9.95, 6.15, 7.15], [10.8, 10.45, 8.85],
                      all_six_faces({"north": uv_gold_vbar, "south": uv_gold_vbar,
                                     "east": uv_gold_side, "west": uv_gold_side,
                                     "up": uv_gold_cap, "down": uv_gold_cap}))
    riv_positions = [
        ("hub_rivet_bl", [5.05, 5.35, 7.25], [5.95, 6.25, 8.75]),
        ("hub_rivet_br", [10.05, 5.35, 7.25], [10.95, 6.25, 8.75]),
        ("hub_rivet_tl", [5.05, 10.35, 7.25], [5.95, 11.25, 8.75]),
        ("hub_rivet_tr", [10.05, 10.35, 7.25], [10.95, 11.25, 8.75]),
    ]
    rivets = [make_cube(nm, f, t, all_six_faces({}, default_uv=uv_gold_cap)) for nm, f, t in riv_positions]

    # HUGE protruding 3D square glowing eye block (+0.50u past bronze frame on both sides!)
    hub_eye_bulge = make_cube("hub_eye_bulge", [5.75, 6.05, 6.65], [10.25, 10.55, 9.35],
                              all_six_faces({"north": uv_eye_face, "south": uv_eye_face,
                                             "up": uv_eye_side_red, "down": uv_eye_side_cream,
                                             "east": uv_eye_side_cream, "west": uv_eye_side_cream}),
                              light_emission=15)
    hub_eye_pupil = make_cube("hub_eye_pupil", [6.75, 7.05, 6.55], [9.25, 9.55, 9.45],
                              all_six_faces({}, default_uv=uv_eye_pupil_core))
    els.extend([hub_bot, hub_top, hub_l, hub_r, hub_eye_bulge, hub_eye_pupil, *rivets])

    # 5. CLASSIC IMP / DEMON BAT WINGS (cánh tiểu quỷ) flared Ry(∓45°) strictly behind main blade (+X)!
    # Separated into independent sibling groups rear_wing_left (-Z) and rear_wing_right (+Z), NOT merged into blade!
    # All 3D skeletal segments stay strictly inside the upper leading arm & thumb-claw so the concave bays stay hollow.
    uv_rw_arm_dk = atlas.solid(4, 4, C_BRONZE_DK, hi_top=C_GOLD_MID, sh_bot=C_INK_RED)
    rw_left_els = []
    rw_right_els = []
    for side, sname, bucket in ((-1, "l", rw_left_els), (1, "r", rw_right_els)):
        pivot = [9.8, 9.6, round(8.0 + side * 0.42, 3)]
        yaw = -side * 45.0  # +45 for left (-Z flare), -45 for right (+Z flare!)
        def zspan(lo_off, hi_off):
            a = 8.0 + side * lo_off
            b = 8.0 + side * hi_off
            return (min(a, b), max(a, b))
        zs0, zs1 = zspan(0.31, 0.53)   # 0.22u thin scalloped alpha-cutout membrane
        zc0, zc1 = zspan(0.16, 0.68)   # 0.52u wing shoulder anchoring cleanly into +X hub
        zm0, zm1 = zspan(0.20, 0.64)   # 0.44u diagonal leading wing arm
        zh0, zh1 = zspan(0.23, 0.61)   # 0.38u soaring mid-wing bone arch
        zq0, zq1 = zspan(0.25, 0.59)   # 0.34u sleek outer soaring wing spar
        parts = [
            make_cube(f"rw_{sname}_web_sheet",     [9.6, 6.8, zs0],   [18.0, 17.6, zs1],
                      all_six_faces({"north": uv_rw_web_f, "south": uv_rw_web_b}),
                      origin=pivot, rotation=[0, yaw, 0], light_emission=12),
            make_cube(f"rw_{sname}_shoulder_root", [9.7, 10.0, zc0],  [11.3, 12.6, zc1],
                      all_six_faces({}, default_uv=uv_rw_arm_dk), origin=pivot, rotation=[0, yaw, 0]),
            make_cube(f"rw_{sname}_arm_upper",     [11.0, 12.0, zm0], [13.8, 14.3, zm1],
                      all_six_faces({}, default_uv=uv_rw_frame), origin=pivot, rotation=[0, yaw, 0]),
            make_cube(f"rw_{sname}_arm_outer",     [13.6, 13.7, zh0], [16.4, 15.2, zh1],
                      all_six_faces({}, default_uv=uv_rw_frame), origin=pivot, rotation=[0, yaw, 0]),
            make_cube(f"rw_{sname}_arm_tip",       [16.1, 14.9, zq0], [17.3, 16.4, zq1],
                      all_six_faces({}, default_uv=uv_rw_frame), origin=pivot, rotation=[0, yaw, 0]),
        ]
        bucket.extend(parts)
        els.extend(parts)

    # 6. 3-TIER RAZOR TAPER BLADE (Y +10.2 .. +23.2, overlaps hub by 0.5u!)
    # Tier 0: Ricasso collar seat
    b_ricasso = make_cube("blade_ricasso", [6.7, 10.2, 7.38], [9.5, 12.0, 8.62],
                          all_six_faces({"north": uv_bevel, "south": uv_bevel,
                                         "east": uv_spine_side, "west": uv_spine_side,
                                         "up": uv_gold_cap, "down": uv_gold_cap}))
    # Tier 1: Central fuller spine (sculpted 3D taper 1.16u -> 0.88u inside blade silhouette)
    b_spine_lo = make_cube("blade_spine_lower", [7.75, 11.6, 7.42], [8.75, 16.4, 8.58],
                           all_six_faces({"north": uv_spine, "south": uv_spine,
                                          "east": uv_spine_side, "west": uv_spine_side,
                                          "up": uv_spine_side, "down": uv_spine_side}))
    b_spine_hi = make_cube("blade_spine_upper", [8.05, 16.0, 7.56], [8.85, 20.4, 8.44],
                           all_six_faces({"north": uv_spine, "south": uv_spine,
                                          "east": uv_spine_side, "west": uv_spine_side,
                                          "up": uv_spine_side, "down": uv_spine_side}))
    # Tier 2: Beveled ruby body (0.40u thick, stays strictly inside cutting plane mask)
    b_body_lo = make_cube("blade_body_lower", [7.2, 11.6, 7.80], [9.2, 16.4, 8.20],
                          all_six_faces({"north": uv_bevel, "south": uv_bevel,
                                         "east": uv_bevel_side, "west": uv_bevel_side}))
    b_body_mid = make_cube("blade_body_upper", [7.85, 16.0, 7.86], [9.35, 19.5, 8.14],
                           all_six_faces({"north": uv_bevel, "south": uv_bevel,
                                          "east": uv_bevel_side, "west": uv_bevel_side}))
    # Tier 3: Razor serrated cutting-edge & single curved needle-tip plane (0.08u thin alpha cutout!)
    b_edge_plane = make_cube("glow_blade_edge", [5.0, 10.2, 7.96], [11.0, 23.2, 8.04],
                             all_six_faces({"north": uv_blade_front, "south": uv_blade_back}),
                             light_emission=14)
    # Single sleek spine taper tucked inside the curved +X needle tip (0.48u thick!)
    b_tip = make_cube("blade_tip_taper", [8.85, 19.4, 7.76], [9.45, 21.8, 8.24],
                      all_six_faces({"north": uv_bevel, "south": uv_bevel,
                                     "east": uv_bevel_side, "west": uv_bevel_side}),
                      origin=[9.15, 19.2, 8.0], rotation=[0, 0, -22.5])
    els.extend([b_ricasso, b_spine_lo, b_spine_hi, b_body_lo, b_body_mid, b_edge_plane, b_tip])

    # 7. AIRY CRIMSON BLOOD WISPS & FALLING DROPLETS STRICTLY ON FRONT/UNDERSIDE (-X hangs underneath in 3P!)
    blood_under = make_cube("blood_under_ribbon", [3.4, 9.6, 7.93], [5.9, 18.8, 8.07],
                            all_six_faces({"north": uv_wisp_f, "south": uv_wisp_b}), light_emission=15)
    fl1 = make_cube("float_ember_1", [3.0, 15.8, 7.91], [3.9, 16.7, 8.09],
                    all_six_faces({"north": uv_drop_f, "south": uv_drop_b}), light_emission=15)
    fl2 = make_cube("float_ember_2", [2.5, 11.8, 7.92], [3.3, 12.6, 8.08],
                    all_six_faces({"north": uv_drop_f, "south": uv_drop_b}), light_emission=15)
    fl3 = make_cube("float_ember_3", [4.0, 8.2, 7.93], [4.7, 8.9, 8.07],
                    all_six_faces({"north": uv_drop_solid, "south": uv_drop_solid}), light_emission=15)
    els.extend([blood_under, fl1, fl2, fl3])

    # Outliner bone groups — rear_wing_left & rear_wing_right are SEPARATE independent groups under root!
    groups_tree = [
        {"name": "root", "origin": [8, 2.2, 8], "children": [
            {"name": "pommel", "origin": [8, -0.4, 8], "children": [p_cap["uuid"], p_tip["uuid"]]},
            {"name": "grip", "origin": [8, 2.2, 8], "children": [g_core["uuid"], g_ring_lo["uuid"], g_ring_hi["uuid"]]},
            {"name": "collar", "origin": [8, 5.1, 8], "children": [col_main["uuid"], col_prong_l["uuid"], col_prong_r["uuid"]]},
            {"name": "eye_hub", "origin": [8, 8.3, 8], "children": [
                hub_bot["uuid"], hub_top["uuid"], hub_l["uuid"], hub_r["uuid"],
                hub_eye_bulge["uuid"], hub_eye_pupil["uuid"],
                *[rv["uuid"] for rv in rivets]
            ]},
            {"name": "rear_wing_left", "origin": [9.8, 9.6, 7.58], "children": [p["uuid"] for p in rw_left_els]},
            {"name": "rear_wing_right", "origin": [9.8, 9.6, 8.42], "children": [p["uuid"] for p in rw_right_els]},
            {"name": "blade", "origin": [8, 10.6, 8], "children": [
                b_ricasso["uuid"], b_spine_lo["uuid"], b_spine_hi["uuid"],
                b_body_lo["uuid"], b_body_mid["uuid"], b_edge_plane["uuid"], b_tip["uuid"],
            ]},
            {"name": "float_embers", "origin": [4.6, 13.0, 8], "children": [
                blood_under["uuid"], fl1["uuid"], fl2["uuid"], fl3["uuid"],
            ]},
        ]}
    ]

    # Display transforms tuned so:
    #  - 3rd-person blade extends FORWARD with +X rear_wing_left/right ON TOP flaring L/R & -X blood BELOW (image_5.png!)
    #  - 1st-person sits bottom-right upright matching image.png (+X rear wings right/behind, -X blood left/front, CLEAR 0.0%)
    #  - GUI frames the dagger diagonally with clean margin
    display = {
        "thirdperson_righthand": {"rotation": [10, -90, 0], "translation": [0.0, 4.8, 0.8], "scale": [0.86, 0.88, 0.86]},
        "thirdperson_lefthand":  {"rotation": [10, 90, 0], "translation": [0.0, 4.8, 0.8], "scale": [0.86, 0.88, 0.86]},
        "firstperson_righthand": {"rotation": [-6, 18, 12], "translation": [-1.6, 2.4, -1.8], "scale": [0.52, 0.54, 0.52]},
        "firstperson_lefthand":  {"rotation": [-8, -22, -16], "translation": [2.8, 3.2, -1.6], "scale": [0.60, 0.62, 0.60]},
        "ground":                {"rotation": [0, 0, -45], "translation": [0.0, 4.0, 0.0], "scale": [0.58, 0.58, 0.58]},
        "gui":                   {"rotation": [0, 0, -45], "translation": [-1.0, -1.0, 0.0], "scale": [0.64, 0.64, 0.64]},
        "head":                  {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed":                 {"rotation": [0, 0, -45], "translation": [-1.2, -1.2, 0.0], "scale": [0.72, 0.72, 0.72]},
    }

    bb = build_bbmodel("tw_weapon_athame", 128, 128, els, groups_tree, atlas, display=display)
    out_bb = MODELS_DIR / "tw_weapon_athame.bbmodel"
    out_png = MODELS_DIR / "tw_weapon_athame.png"
    out_bb.write_text(json.dumps(bb, indent=1), encoding="utf-8")
    atlas.save_pair(out_png)
    export_animated_athame_textures(
        atlas, uv_eye_face, uv_eye_side_cream, uv_eye_side_red,
        [uv_wisp_f, uv_wisp_b], [uv_drop_f, uv_drop_b, uv_drop_solid],
        MODELS_DIR / "tw_weapon_athame_anim",
        uv_eye_pupil_core=uv_eye_pupil_core,
    )

    # Export cube coordinate documentation
    coord_rows = []
    for e in els:
        coord_rows.append({
            "name": e["name"],
            "from": e["from"],
            "to": e["to"],
            "size": [round(e["to"][i] - e["from"][i], 3) for i in range(3)],
            "origin": e["origin"],
            "rotation": e["rotation"],
            "light_emission": e.get("light_emission", 0),
        })
    (MODELS_DIR / "cube_coordinates.json").write_text(json.dumps(coord_rows, indent=2), encoding="utf-8")
    md_lines = [
        "# Eye-Seal Athame (`tw_weapon_athame.bbmodel`) — Bảng Tọa độ Cube Blockbench 5.0",
        "",
        f"- **Tổng số cube:** `{len(els)}` (ngân sách `weapon_hd`: `12–75`)",
        "- **Atlas:** `128×128` RGBA + `_e.png` emissive chọn lọc + filmstrip 8 frame `.mcmeta` chớp mắt & chảy máu",
        "- **Khoảng tọa độ:** tất cả trong `[-16, 32]`, xoay đơn trục `{-45, -22.5, 0, 22.5, 45}`",
        "",
        "| Element | From `[x,y,z]` | To `[x,y,z]` | Size | Rotation | `light_emission` |",
        "|---|---|---|---|---|---:|",
    ]
    for r in coord_rows:
        md_lines.append(f"| `{r['name']}` | `{r['from']}` | `{r['to']}` | `{r['size']}` | `{r['rotation']}` | `{r['light_emission']}` |")
    (MODELS_DIR / "cube_coordinates.md").write_text("\n".join(md_lines) + "\n", encoding="utf-8")
    print(f"[OK] Built tw_weapon_athame.bbmodel ({len(els)} cubes, 128x128 atlas + 8-frame blink/blood filmstrip)")


def export_animated_athame_textures(atlas: PixelAtlas, uv_eye_face, uv_gold_glow, uv_red_ey_glow,
                                    wisp_uvs, drop_uvs, out_prefix: Path, uv_eye_pupil_core=None):
    """Build 8-frame vertical animated filmstrip (128x1024) + .mcmeta for Minecraft Java eye blink & flowing blood."""
    w, h = atlas.w, atlas.h
    n_frames = 8
    base_rgba = np.array(atlas.img, dtype=np.uint8)
    base_emit = np.array(atlas.emit, dtype=np.uint8)
    strip_rgba = np.zeros((h * n_frames, w, 4), dtype=np.uint8)
    strip_emit = np.zeros((h * n_frames, w, 4), dtype=np.uint8)

    lid_dark = (*hex_rgb("#5a2d1f"), 255)
    lid_mid = (*hex_rgb("#783a26"), 255)
    lid_edge = (*hex_rgb("#3e1c14"), 255)
    slit_gold = (*hex_rgb("#ffe27a"), 255)

    def paint_patch_blink(fr_rgba, fr_emit, uv, state):
        x0, y0, x1, y1 = [int(v) for v in uv]
        pw, ph = x1 - x0, y1 - y0
        if state == "half":
            th = max(2, ph // 3)
            fr_rgba[y0:y0 + th, x0:x1] = lid_mid
            fr_rgba[y0 + th - 1:y0 + th, x0:x1] = lid_edge
            fr_rgba[y1 - th:y1, x0:x1] = lid_mid
            fr_rgba[y1 - th:y1 - th + 1, x0:x1] = lid_edge
            fr_emit[y0:y0 + th, x0:x1] = 0
            fr_emit[y1 - th:y1, x0:x1] = 0
        elif state == "closed":
            fr_rgba[y0:y1, x0:x1] = lid_dark
            fr_rgba[y0:y0 + 1, x0:x1] = lid_mid
            fr_rgba[y1 - 1:y1, x0:x1] = lid_mid
            mid_y = y0 + ph // 2
            fr_rgba[mid_y - 1:mid_y, x0:x1] = lid_edge
            fr_rgba[mid_y:min(y1, mid_y + 2), x0:x1] = slit_gold
            fr_emit[y0:y1, x0:x1] = 0
            fr_emit[mid_y:min(y1, mid_y + 2), x0:x1] = slit_gold
        elif state == "pulse":
            mask = fr_emit[y0:y1, x0:x1, 3] > 0
            fr_rgba[y0:y1, x0:x1][mask, 0] = np.clip(fr_rgba[y0:y1, x0:x1][mask, 0].astype(np.int16) + 25, 0, 255)
            fr_rgba[y0:y1, x0:x1][mask, 1] = np.clip(fr_rgba[y0:y1, x0:x1][mask, 1].astype(np.int16) + 18, 0, 255)

    for fi in range(n_frames):
        fr_r = base_rgba.copy()
        fr_e = base_emit.copy()
        # Flowing blood wisp gentle non-wrapping drift + luminous pulse wave (ZERO boxy wrap artifacts!)
        drift_table = (0, 1, 2, 3, 2, 1, 2, 3)
        pulse_table = (0, 14, 28, 42, 24, 16, 32, 52)
        dy = drift_table[fi]
        pulse = pulse_table[fi]
        for uv in wisp_uvs:
            x0, y0, x1, y1 = [int(v) for v in uv]
            fr_r[y0:y1, x0:x1] = 0
            fr_e[y0:y1, x0:x1] = 0
            if dy == 0:
                fr_r[y0:y1, x0:x1] = base_rgba[y0:y1, x0:x1]
                fr_e[y0:y1, x0:x1] = base_emit[y0:y1, x0:x1]
            else:
                fr_r[y0 + dy:y1, x0:x1] = base_rgba[y0:y1 - dy, x0:x1]
                fr_e[y0 + dy:y1, x0:x1] = base_emit[y0:y1 - dy, x0:x1]
            if pulse:
                pm = fr_e[y0:y1, x0:x1, 3] > 0
                fr_r[y0:y1, x0:x1][pm, 0] = np.clip(fr_r[y0:y1, x0:x1][pm, 0].astype(np.int16) + pulse, 0, 255)
                fr_r[y0:y1, x0:x1][pm, 1] = np.clip(fr_r[y0:y1, x0:x1][pm, 1].astype(np.int16) + pulse // 2, 0, 255)
                fr_e[y0:y1, x0:x1][pm, 0] = np.clip(fr_e[y0:y1, x0:x1][pm, 0].astype(np.int16) + pulse, 0, 255)
                fr_e[y0:y1, x0:x1][pm, 1] = np.clip(fr_e[y0:y1, x0:x1][pm, 1].astype(np.int16) + pulse // 2, 0, 255)
        for uv in drop_uvs:
            x0, y0, x1, y1 = [int(v) for v in uv]
            if pulse:
                dm = fr_e[y0:y1, x0:x1, 3] > 0
                fr_r[y0:y1, x0:x1][dm, 0] = np.clip(fr_r[y0:y1, x0:x1][dm, 0].astype(np.int16) + pulse, 0, 255)
                fr_r[y0:y1, x0:x1][dm, 1] = np.clip(fr_r[y0:y1, x0:x1][dm, 1].astype(np.int16) + pulse // 2, 0, 255)
                fr_e[y0:y1, x0:x1][dm, 0] = np.clip(fr_e[y0:y1, x0:x1][dm, 0].astype(np.int16) + pulse, 0, 255)
                fr_e[y0:y1, x0:x1][dm, 1] = np.clip(fr_e[y0:y1, x0:x1][dm, 1].astype(np.int16) + pulse // 2, 0, 255)
        # Eye blink states: 0..3 open, 4 half-closed, 5 closed slit, 6 reopening half, 7 open glint
        if fi in (4, 6):
            paint_patch_blink(fr_r, fr_e, uv_eye_face, "half")
            if uv_eye_pupil_core is not None:
                paint_patch_blink(fr_r, fr_e, uv_eye_pupil_core, "half")
            for ruv in (uv_gold_glow, uv_red_ey_glow):
                x0, y0, x1, y1 = [int(v) for v in ruv]
                fr_r[y0:y1, x0:x1, :3] = (fr_r[y0:y1, x0:x1, :3].astype(np.float32) * 0.55).astype(np.uint8)
                fr_e[y0:y1, x0:x1, :3] = (fr_e[y0:y1, x0:x1, :3].astype(np.float32) * 0.55).astype(np.uint8)
        elif fi == 5:
            paint_patch_blink(fr_r, fr_e, uv_eye_face, "closed")
            if uv_eye_pupil_core is not None:
                paint_patch_blink(fr_r, fr_e, uv_eye_pupil_core, "closed")
            for ruv in (uv_gold_glow, uv_red_ey_glow):
                x0, y0, x1, y1 = [int(v) for v in ruv]
                fr_r[y0:y1, x0:x1] = lid_dark
                fr_e[y0:y1, x0:x1] = 0
        elif fi == 7:
            paint_patch_blink(fr_r, fr_e, uv_eye_face, "pulse")
        strip_rgba[fi * h:(fi + 1) * h] = fr_r
        strip_emit[fi * h:(fi + 1) * h] = fr_e

    out_prefix.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(strip_rgba, "RGBA").save(out_prefix.with_name(out_prefix.name + ".png"))
    Image.fromarray(strip_emit, "RGBA").save(out_prefix.with_name(out_prefix.name + "_e.png"))
    mcmeta = {"animation": {"frametime": 2, "frames": [0, 1, 2, 3, 0, 1, 2, 3, 4, 5, 5, 6, 7]}}
    out_prefix.with_name(out_prefix.name + ".png.mcmeta").write_text(json.dumps(mcmeta, indent=2) + "\n", encoding="utf-8")
    out_prefix.with_name(out_prefix.name + "_e.png.mcmeta").write_text(json.dumps(mcmeta, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# Cosmetic Class Hat: tw_cosmetic_witch_hat.bbmodel (100% blood-red, round brim!)
# ---------------------------------------------------------------------------
def build_witch_hat():
    atlas = PixelAtlas(128, 128)
    # Toned-down moody dark-wine / plum-burgundy velvet ramp (clear đậm→nhạt shading, never harsh neon red!)
    H_INK  = hex_rgb("#1a060e")  # deepest shadow
    H_DK   = hex_rgb("#330c1a")  # dark wine shadow
    H_MID  = hex_rgb("#541628")  # muted dark burgundy base
    H_SOFT = hex_rgb("#732339")  # soft velvet mid-light
    H_HI   = hex_rgb("#963950")  # gentle muted rose-crimson highlight
    H_RUNE = hex_rgb("#c95872")  # subtle rose brim-stitch emissive accent
    W_BAND_DK = hex_rgb("#250812")
    W_BAND_MD = hex_rgb("#3c1020")
    W_BAND_HI = hex_rgb("#591a30")

    RAMP = (H_INK, H_DK, H_MID, H_SOFT, H_HI)

    def ramp_at(t):
        t = max(0.0, min(1.0, t))
        idx = min(len(RAMP) - 1, int(round(t * (len(RAMP) - 1))))
        return RAMP[idx]

    def cloth_tex(w, h, t_top, t_mid, t_bot):
        """Crisp disciplined multi-tone vertical & pleat velvet gradient (đậm nhạt, zero checker noise!)."""
        arr = np.zeros((h, w, 4), dtype=np.uint8)
        for y in range(h):
            ny = y / max(1, h - 1)
            base_t = (t_top + (t_mid - t_top) * (ny * 2.0)) if ny < 0.5 else (t_mid + (t_bot - t_mid) * ((ny - 0.5) * 2.0))
            for x in range(w):
                nx = (x + 0.5) / max(1, w)
                pleat = math.sin(nx * math.pi * 2.0 - 0.6) * 0.16
                edge_sh = -0.22 if (x == 0 or x == w - 1) else (-0.18 if y == h - 1 else 0.0)
                arr[y, x] = (*ramp_at(base_t + pleat + edge_sh), 255)
        return atlas.add(arr)

    def paint_round_brim_disc(size=48, is_top=True):
        """Wide circular moody burgundy velvet brim with crisp stepped radial + directional light-to-dark bands."""
        arr = np.zeros((size, size, 4), dtype=np.uint8)
        em_mask = np.zeros((size, size), dtype=bool)
        c = (size - 1) * 0.5
        r_max = size * 0.48
        for y in range(size):
            for x in range(size):
                dx = x - c
                dy = y - c
                r = math.sqrt(dx * dx + dy * dy)
                if r > r_max:
                    continue
                rn = r / r_max
                ang = math.atan2(dy, dx)
                deg = (math.degrees(ang) + 360.0) % 360.0
                dir_lit = (-dx * 0.55 - dy * 0.45) / max(1.0, r_max)
                if r >= r_max - 1.5:
                    col = H_INK
                elif r >= r_max - 3.2:
                    col = H_DK if is_top else H_INK
                    if is_top and abs(r - (r_max - 2.3)) < 0.58 and (int(round(deg)) % 30) in (0, 1):
                        col = H_RUNE
                        em_mask[y, x] = True
                elif is_top:
                    if rn < 0.38:
                        col = H_INK if rn < 0.28 else H_DK
                    elif rn < 0.56:
                        col = H_MID if dir_lit > 0.22 else H_DK
                    elif rn < 0.78:
                        if dir_lit > 0.35:
                            col = H_HI
                        elif dir_lit > -0.18:
                            col = H_SOFT
                        else:
                            col = H_MID
                    else:
                        col = H_MID if dir_lit > 0.10 else H_DK
                else:
                    col = H_DK if rn < 0.65 else H_INK
                arr[y, x] = (*col, 255)
        if is_top:
            return atlas.add(arr, emit_mask=em_mask)
        return atlas.add(arr)

    uv_disc_top = paint_round_brim_disc(48, is_top=True)
    uv_disc_bot = paint_round_brim_disc(48, is_top=False)
    uv_brim_top = cloth_tex(12, 12, 0.55, 0.42, 0.22)
    uv_brim_bot = cloth_tex(12, 12, 0.22, 0.10, 0.00)
    uv_brim_edge = atlas.solid(12, 1, H_DK, hi_top=H_MID, sh_bot=H_INK)
    # True vertical đậm -> nhạt -> đậm tonal ramp across 7 crown tiers
    uv_cr_base = cloth_tex(10, 10, 0.40, 0.22, 0.04)
    uv_cr_lo   = cloth_tex(10, 10, 0.68, 0.48, 0.24)
    uv_cr_mid  = cloth_tex(8, 8, 0.96, 0.76, 0.48)
    uv_cr_up   = cloth_tex(8, 8, 0.76, 0.50, 0.26)
    uv_cr_tip  = cloth_tex(6, 6, 0.42, 0.22, 0.02)
    uv_band = atlas.solid(8, 2, W_BAND_MD, hi_top=W_BAND_HI, sh_bot=W_BAND_DK)
    uv_buckle = atlas.solid(4, 3, hex_rgb("#6e442c"), border=hex_rgb("#3e2214"), hi_top=hex_rgb("#8b5a3c"))
    uv_buckle_core = atlas.solid(2, 2, hex_rgb("#a81f3c"), emit=True)

    # Smooth wide ROUND burgundy velvet brim (28.0u diameter, solid base underneath, collar tucked cleanly inside!)
    brim_oct_0 = make_cube("brim_oct_0", [-1.6, 3.85, -1.6], [17.6, 4.42, 17.6],
                           all_six_faces({"up": uv_brim_top, "down": uv_brim_bot,
                                          "north": uv_brim_edge, "south": uv_brim_edge,
                                          "east": uv_brim_edge, "west": uv_brim_edge}))
    brim_oct_45 = make_cube("brim_oct_45", [-1.6, 3.92, -1.6], [17.6, 4.35, 17.6],
                            all_six_faces({"up": uv_brim_top, "down": uv_brim_bot,
                                           "north": uv_brim_edge, "south": uv_brim_edge,
                                           "east": uv_brim_edge, "west": uv_brim_edge}),
                            origin=[8.0, 4.14, 8.0], rotation=[0, 45, 0])
    brim_round = make_cube("brim_round_disc", [-6.0, 4.42, -6.0], [22.0, 4.72, 22.0],
                           all_six_faces({"up": uv_disc_top, "down": uv_disc_bot}))
    # Tucked strictly inside [3.4..12.6] so zero square corner flange protrudes onto the round brim!
    collar_0 = make_cube("brim_collar_0", [3.4, 4.72, 3.4], [12.6, 5.20, 12.6],
                         all_six_faces({"up": uv_brim_top, "down": uv_brim_bot}, default_uv=uv_brim_edge))
    collar_45 = make_cube("brim_collar_45", [3.5, 4.72, 3.5], [12.5, 5.08, 12.5],
                          all_six_faces({"up": uv_brim_top, "down": uv_brim_bot}, default_uv=uv_brim_edge),
                          origin=[8.0, 4.90, 8.0], rotation=[0, 45, 0])

    # Deep wine ribbon hatband + dark bronze buckle & muted deep crimson gem
    head_wrap = make_cube("head_wrap_band", [3.5, 5.05, 3.5], [12.5, 6.95, 12.5],
                          all_six_faces({}, default_uv=uv_band))
    buckle = make_cube("band_buckle", [6.1, 5.12, 2.95], [9.9, 7.12, 3.8],
                       all_six_faces({}, default_uv=uv_buckle))
    buckle_gem = make_cube("glow_buckle_gem", [7.0, 5.55, 2.78], [9.0, 6.7, 3.32],
                           all_six_faces({}, default_uv=uv_buckle_core), light_emission=12)

    # Sleek 7-tier smoothly tapered conical spire with vertical đậm→nhạt→đậm tonal gradient
    t1 = make_cube("crown_seg_1", [3.6, 6.2, 3.6], [12.4, 9.2, 12.4],
                   all_six_faces({}, default_uv=uv_cr_base))
    t2 = make_cube("crown_seg_2", [4.2, 8.2, 4.2], [11.8, 11.4, 11.8],
                   all_six_faces({}, default_uv=uv_cr_lo))
    t3 = make_cube("crown_seg_3", [4.8, 10.4, 5.0], [11.2, 13.6, 11.4],
                   all_six_faces({}, default_uv=uv_cr_mid),
                   origin=[8.0, 10.8, 8.2], rotation=[22.5, 0, 0])
    t4 = make_cube("crown_seg_4", [5.4, 12.6, 6.0], [10.6, 15.8, 11.2],
                   all_six_faces({}, default_uv=uv_cr_mid),
                   origin=[8.0, 13.0, 8.6], rotation=[22.5, 0, 0])
    t5 = make_cube("crown_seg_5", [6.0, 14.8, 7.0], [10.0, 17.8, 11.0],
                   all_six_faces({}, default_uv=uv_cr_up),
                   origin=[8.0, 15.2, 9.0], rotation=[22.5, 0, 0])
    t6 = make_cube("crown_seg_6", [6.6, 16.6, 8.1], [9.4, 19.6, 10.9],
                   all_six_faces({}, default_uv=uv_cr_tip),
                   origin=[8.0, 17.0, 9.5], rotation=[45, 0, 0])
    t_fin = make_cube("crown_tip", [7.25, 18.1, 9.6], [8.75, 20.8, 11.1],
                      all_six_faces({}, default_uv=uv_cr_tip),
                      origin=[8.0, 18.4, 10.35], rotation=[45, 0, 0])

    els = [brim_oct_0, brim_oct_45, brim_round, collar_0, collar_45,
           head_wrap, buckle, buckle_gem, t1, t2, t3, t4, t5, t6, t_fin]

    groups_tree = [
        {"name": "root", "origin": [8, 4.5, 8], "children": [
            {"name": "brim", "origin": [8, 4.5, 8], "children": [
                brim_oct_0["uuid"], brim_oct_45["uuid"], brim_round["uuid"],
                collar_0["uuid"], collar_45["uuid"],
            ]},
            {"name": "head_wrap", "origin": [8, 6.0, 8], "children": [
                head_wrap["uuid"], buckle["uuid"], buckle_gem["uuid"],
            ]},
            {"name": "crown", "origin": [8, 9.5, 8], "children": [
                t1["uuid"], t2["uuid"], t3["uuid"], t4["uuid"], t5["uuid"], t6["uuid"], t_fin["uuid"],
            ]},
        ]}
    ]

    display = {
        "head": {"rotation": [0, 0, 0], "translation": [0.0, 7.5, 0.0], "scale": [1.05, 1.05, 1.05]},
        "gui":  {"rotation": [25, 225, 0], "translation": [0.0, -2.0, 0.0], "scale": [0.62, 0.62, 0.62]},
        "ground": {"rotation": [0, 0, 0], "translation": [0.0, 2.0, 0.0], "scale": [0.55, 0.55, 0.55]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0.0, -1.0, 0.0], "scale": [0.75, 0.75, 0.75]},
        "thirdperson_righthand": {"rotation": [45, 0, 0], "translation": [0.0, 2.0, 2.0], "scale": [0.5, 0.5, 0.5]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0.0, 3.0, 0.0], "scale": [0.5, 0.5, 0.5]},
    }

    bb = build_bbmodel("tw_cosmetic_witch_hat", 128, 128, els, groups_tree, atlas, display=display)
    out_bb = MODELS_DIR / "tw_cosmetic_witch_hat.bbmodel"
    out_png = MODELS_DIR / "tw_cosmetic_witch_hat.png"
    out_bb.write_text(json.dumps(bb, indent=1), encoding="utf-8")
    atlas.save_pair(out_png)
    print(f"[OK] Built tw_cosmetic_witch_hat.bbmodel ({len(els)} cubes, 128x128 atlas)")


if __name__ == "__main__":
    build_eye_seal_athame()
    build_witch_hat()
