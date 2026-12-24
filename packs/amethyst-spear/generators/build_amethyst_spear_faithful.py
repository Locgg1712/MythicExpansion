#!/usr/bin/env python3
"""build_amethyst_spear_faithful.py

True-3D Blockbench 5.0 recreation of the Amethyst Spear (Melee + Twin Form Ranged)
grounded in the public MCModels #17718 gallery (ref_01..ref_07) and verbatim specs
(Texture Resolution: 16, fixed rotations -45/-22.5/0/22.5/45).

Key upgrades over flat sprite v1:
  - TRUE 3D hollow open-frame razor kite spearhead (real see-through cavity + floating core crystal)
  - Open swept C-wing filigree guard with clean air gaps separating wings from central jewel
  - Independent royal-amethyst collar diamond + exact asymmetric cascading floating shards
  - 3-stage stepped diamond pommel on sleek dark midnight-violet shaft
  - Crisp 128x128 integer-packed pixel-art atlas (16px-density beveled amethyst facets)
  - ZERO gold trim, ZERO grey metal, ZERO bubblegum pink
  - Epic ~3-block polearm third-person display scale matching ref_02 / ref_05
  - Aspect-accurate side-by-side comparison vs ref_01 (no vertical stretching!)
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

PACK_DIR = Path(__file__).resolve().parents[1]
OUT_REMASTER = PACK_DIR / "amethyst_spear_remaster"
MODELS_DIR = PACK_DIR / "models"
REF_IMG_PATH = PACK_DIR / "reference" / "ref_01_weapon_closeup.png"
RENDERS_DIR = PACK_DIR / "renders"

# Exact curated palette sampled from ref_01_weapon_closeup.png (no gold, no grey, no hot pink)
C = {
    "T": (0, 0, 0, 0),            # transparent
    "K": (24, 6, 38, 255),        # #180626 deepest plum / hollow recess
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
    "C": (182, 230, 255, 255),    # #b6e6ff subtle ice-cyan glint (seen in ref_07/energy cores)
}
EMIT_KEYS = {"G", "W", "H", "C"}
ALLOWED_ANGLES = {-45.0, -22.5, 0.0, 22.5, 45.0}


def uid():
    return str(_uuid.uuid4())


def _clamp_bb(val):
    return round(max(-15.9, min(31.9, float(val))), 3)


class PixelAtlas128:
    """Clean integer-packed 128x128 pixel-art atlas + separate emissive map."""

    def __init__(self, w=128, h=128):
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

    def set_pix(self, x, y, key):
        col = C[key]
        self.px[x, y] = col
        if key in EMIT_KEYS:
            self.epx[x, y] = col

    def paint_box_faces(self, size_px, style="lilac_gem"):
        """Paint crisp Minecraft beveled pixel art for all 6 faces of a cube."""
        sw, sh, sd = [max(2, int(round(s))) for s in size_px]
        face_dims = {
            "north": (sw, sh), "south": (sw, sh),
            "east": (sd, sh), "west": (sd, sh),
            "up": (sw, sd), "down": (sw, sd),
        }
        uvs = {}
        for fn, (fw, fh) in face_dims.items():
            x0, y0 = self.alloc(fw, fh)
            is_side = fn in ("east", "west", "up", "down")
            for py in range(fh):
                for px in range(fw):
                    key = self._sample_style(style, px, py, fw, fh, fn, is_side)
                    self.set_pix(x0 + px, y0 + py, key)
            uvs[fn] = [x0, y0, x0 + fw, y0 + fh]
        return uvs

    def _sample_style(self, style, x, y, w, h, fn, is_side):
        on_edge = (x == 0 or y == 0 or x == w - 1 or y == h - 1)
        on_tl = (x == 0 or y == 0)
        on_br = (x == w - 1 or y == h - 1)
        nx = (x + 0.5) / w
        ny = (y + 0.5) / h
        dist_c = max(abs(nx - 0.5), abs(ny - 0.5)) * 2.0  # 0 center .. 1 edge
        manhattan = (abs(nx - 0.5) + abs(ny - 0.5)) * 2.0

        if style == "shaft":
            if fn in ("up", "down"):
                return "P" if on_edge else "D"
            if x == 0:
                return "S" if (y % 6 in (1, 2)) else "D"
            if x == w - 1:
                return "K"
            return "S" if (y % 9 == 4) else "D"

        if style == "lilac_gem":
            # Matches ref_01 pommel & guard center diamond: crisp lilac border + vibrant amethyst core + small glint
            if on_edge:
                if on_tl and not is_side:
                    return "B"
                if on_br:
                    return "L" if is_side else "V"
                return "L"
            if is_side:
                return "M" if dist_c < 0.5 else "P"
            if x == 1 and y == 1 and w >= 4 and h >= 4:
                return "H"
            if manhattan < 0.34:
                return "G" if (w >= 6 and h >= 6) else "V"
            if manhattan < 0.65:
                return "V"
            return "L" if (x + y < (w + h) * 0.52) else "M"

        if style == "open_diamond":
            # Matches ref_01 collar diamond & lower guard diamond: lilac bezel + deep royal-amethyst (not pitch black!)
            if on_edge:
                return "B" if (on_tl and not is_side) else "L"
            if is_side:
                return "P" if dist_c < 0.45 else "R"
            if dist_c < 0.38:
                return "R" if (w >= 5 and h >= 5) else "P"
            if dist_c < 0.66:
                return "P" if (nx + ny < 1.05) else "R"
            return "M" if (nx + ny < 1.0) else "P"

        if style == "silver_lilac_wing":
            # Matches ref_01 chunkier faceted lilac/violet guard brackets
            if on_edge:
                return "B" if (on_tl and not is_side) else "L"
            if is_side:
                return "M" if ny < 0.5 else "P"
            if ny < 0.35:
                return "H" if (x == 1 and y == 1) else "B"
            return "V" if nx < 0.55 else "M"

        if style == "blade_outer_left":
            # Razor edge on LEFT (x == 0): crisp silver-lilac bevel -> rich royal amethyst face
            if fn == "west":
                return "H" if ny < 0.35 else ("B" if ny < 0.72 else "L")
            if fn == "east":
                return "R" if ny > 0.45 else "P"
            if fn in ("up", "down"):
                return "H" if fn == "up" else "L"
            if x == 0:
                return "H" if ny < 0.25 else ("B" if ny < 0.65 else "L")
            if x == w - 1:
                return "R"
            return "M" if ny < 0.42 else "P"

        if style == "blade_outer_right":
            # Mirror razor edge on RIGHT (x == w - 1)
            if fn == "east":
                return "H" if ny < 0.35 else ("B" if ny < 0.72 else "L")
            if fn == "west":
                return "R" if ny > 0.45 else "P"
            if fn in ("up", "down"):
                return "H" if fn == "up" else "L"
            if x == w - 1:
                return "H" if ny < 0.25 else ("B" if ny < 0.65 else "L")
            if x == 0:
                return "R"
            return "M" if ny < 0.42 else "P"

        if style == "blade_inner_bevel":
            # Deep royal-violet faceted inner frame lining the hollow spearhead opening
            if on_edge:
                return "P" if on_tl else "S"
            if is_side:
                return "R" if ny < 0.5 else "S"
            if nx < 0.45 and ny < 0.55:
                return "M"
            return "P" if ny < 0.65 else "R"

        if style == "blade_lower":
            # Lower kite shoulder closing down to collar diamond
            if on_edge:
                return "B" if (on_br and not is_side) else "L"
            if is_side:
                return "P"
            return "V" if ny < 0.45 else "M"

        if style == "core_glow":
            # Luminous faceted amethyst-lavender diamond crystal suspended in hollow cavity
            if on_edge:
                return "H" if on_tl else "B"
            if manhattan < 0.36:
                return "W" if (x <= w // 2 and y <= h // 2) else "G"
            if manhattan < 0.68:
                return "H"
            return "V" if not is_side else "M"

        if style == "ranged_lance":
            # Supersonic white-ice-violet energy javelin needle
            if on_edge:
                return "H" if ny < 0.55 else "V"
            if manhattan < 0.36:
                return "W"
            if ny < 0.35:
                return "C"
            return "G" if nx < 0.6 else "L"

        if style == "shard":
            # Crisp floating amethyst micro-diamond matching ref_01's exact rich purple-lilac contrast
            if on_edge:
                return "B" if (on_tl and not is_side) else "L"
            if is_side:
                return "P"
            if x == 1 and y == 1 and w >= 3 and h >= 3:
                return "H"
            return "V" if (nx + ny < 0.95) else "P"

        return "M"

    def png_bytes(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return buf.getvalue()

    def save(self, path):
        self.img.save(path)
        e_path = Path(str(path).replace(".png", "_e.png"))
        self.emit.save(e_path)


class BBBuilder:
    def __init__(self, name, res_w=128, res_h=128):
        self.name = name
        self.res_w, self.res_h = res_w, res_h
        self.elements = []
        self.groups = []
        self._children = {}
        self._root_nodes = []

    def group(self, name, origin=(8, 8, 8), parent=None):
        g_uuid = uid()
        self.groups.append({
            "name": name,
            "origin": [round(float(v), 3) for v in origin],
            "rotation": [0, 0, 0],
            "color": 5,
            "uuid": g_uuid,
            "export": True,
            "mirror_uv": False,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
        })
        self._children[g_uuid] = []
        if parent is None:
            self._root_nodes.append(g_uuid)
        else:
            self._children[parent].append(g_uuid)
        return g_uuid

    def cube_centered(self, group_uuid, name, center, size, atlas, style="lilac_gem",
                      rot=(0, 0, 0), tex_scale=2.2):
        """Create a Blockbench 5.0 cube centered at `center` with exact 6-face completeness."""
        cx, cy, cz = center
        sx, sy, sz = [max(1.0, float(s)) for s in size]
        rx, ry, rz = [float(a) for a in rot]
        nz = [(i, a) for i, a in enumerate((rx, ry, rz)) if abs(a) > 1e-6]
        if len(nz) > 1:
            raise ValueError(f"Cube {name} has multi-axis rotation {rot}")
        if nz and nz[0][1] not in ALLOWED_ANGLES:
            raise ValueError(f"Cube {name} has disallowed rotation {rot}")

        f = [_clamp_bb(cx - sx * 0.5), _clamp_bb(cy - sy * 0.5), _clamp_bb(cz - sz * 0.5)]
        t = [_clamp_bb(cx + sx * 0.5), _clamp_bb(cy + sy * 0.5), _clamp_bb(cz + sz * 0.5)]
        # Re-check minimum width after clamping
        for i in range(3):
            if t[i] - f[i] < 1.0:
                mid = (f[i] + t[i]) * 0.5
                f[i] = _clamp_bb(mid - 0.5)
                t[i] = _clamp_bb(mid + 0.5)

        px_dims = (
            max(2, min(14, int(round(sx * tex_scale)))),
            max(2, min(28, int(round(sy * tex_scale)))),
            max(2, min(10, int(round(sz * tex_scale)))),
        )
        uvs = atlas.paint_box_faces(px_dims, style=style)
        faces = {fn: {"uv": uvs[fn], "texture": 0} for fn in ("north", "east", "south", "west", "up", "down")}
        origin = [round((f[0] + t[0]) * 0.5, 3), round((f[1] + t[1]) * 0.5, 3), round((f[2] + t[2]) * 0.5, 3)]
        e_uuid = uid()
        self.elements.append({
            "name": name,
            "type": "cube",
            "from": f,
            "to": t,
            "origin": origin,
            "rotation": [rx, ry, rz],
            "inflate": 0,
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "autouv": 0,
            "color": 0,
            "faces": faces,
            "uuid": e_uuid,
        })
        self._children[group_uuid].append(e_uuid)
        return e_uuid

    def _build_outliner(self, node_ids):
        out = []
        for nid in node_ids:
            if nid in self._children:
                out.append({"uuid": nid, "isOpen": True, "children": self._build_outliner(self._children[nid])})
            else:
                out.append(nid)
        return out

    def to_dict(self, atlas):
        tex_b64 = base64.b64encode(atlas.png_bytes()).decode("ascii")
        return {
            "meta": {
                "format_version": "5.0",
                "model_format": "free",
                "box_uv": False,
            },
            "name": self.name,
            "model_identifier": self.name,
            "visible_box": [1, 3, 1],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": {"width": self.res_w, "height": self.res_h},
            "elements": self.elements,
            "groups": self.groups,
            "outliner": self._build_outliner(self._root_nodes),
            "textures": [
                {
                    "path": f"{self.name}.png",
                    "name": f"{self.name}.png",
                    "folder": "",
                    "namespace": "amethyst_spear",
                    "id": "0",
                    "width": self.res_w,
                    "height": self.res_h,
                    "uv_width": self.res_w,
                    "uv_height": self.res_h,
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
                    "relative_path": f"{self.name}.png",
                    "source": f"data:image/png;base64,{tex_b64}",
                }
            ],
            "animations": [],
        }


def build_spear(name="amethyst_spear", ranged=False):
    atlas = PixelAtlas128(128, 128)
    b = BBBuilder(name, 128, 128)

    g_root = b.group(name, origin=(8, 8, 8))
    g_pommel = b.group("pommel_crystals", origin=(8, -10.5, 8), parent=g_root)
    g_shaft = b.group("shaft", origin=(8, 1.0, 8), parent=g_root)
    g_shards = b.group("floating_shaft_shards", origin=(8, 8.0, 8), parent=g_root)
    g_guard = b.group("crystal_guard", origin=(8, 15.2, 8), parent=g_root)
    g_collar = b.group("collar_diamond", origin=(8, 20.3, 8), parent=g_root)
    g_head = b.group("glow_spearhead", origin=(8, 26.2, 8), parent=g_root)

    # 1. SLEEK DARK MIDNIGHT-VIOLET SHAFT (Y: -11.4 .. +12.6, subtle faceted shadow)
    b.cube_centered(g_shaft, "shaft_main", (8.0, 0.6, 8.0), (1.15, 24.0, 1.15), atlas, "shaft", tex_scale=1.0)

    # 2. 3-STAGE STEPPED DIAMOND POMMEL (exact ref_01 proportions, Y: -15.9 .. -4.1)
    b.cube_centered(g_pommel, "pommel_base_diamond", (8.0, -13.6, 8.0), (3.15, 3.15, 1.8), atlas, "lilac_gem", (0, 0, 45), tex_scale=2.0)
    b.cube_centered(g_pommel, "pommel_mid_diamond", (8.0, -10.0, 8.0), (2.25, 2.25, 1.5), atlas, "silver_lilac_wing", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_pommel, "pommel_upper_diamond", (8.0, -6.5, 8.0), (2.15, 2.15, 1.45), atlas, "lilac_gem", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_pommel, "pommel_collar_pip", (8.0, -4.9, 8.0), (1.1, 1.1, 1.3), atlas, "silver_lilac_wing", (0, 0, 45), tex_scale=2.0)

    # 3. ASYMMETRIC CASCADING FLOATING SHAFT SHARDS (exact ref_01 positions!)
    b.cube_centered(g_shards, "shard_l1", (5.35, 8.6, 8.0), (1.85, 1.85, 1.3), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_shards, "shard_l2", (5.8, 6.7, 8.0), (1.45, 1.45, 1.2), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_shards, "shard_l3", (6.2, 4.7, 8.0), (1.05, 1.05, 1.05), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_shards, "shard_r1", (10.25, 10.8, 8.0), (1.6, 1.6, 1.25), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_shards, "shard_r2", (9.75, 9.0, 8.0), (1.1, 1.1, 1.05), atlas, "shard", (0, 0, 45), tex_scale=2.2)

    # 4. ANGULAR FACETED GUARD BRACKETS (clean air gaps flanking central jewel, matching ref_01!)
    b.cube_centered(g_guard, "guard_lower_diamond", (8.0, 12.6, 8.0), (2.2, 2.2, 1.55), atlas, "lilac_gem", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_guard, "guard_center_jewel", (8.0, 15.2, 8.0), (3.1, 3.1, 2.0), atlas, "lilac_gem", (0, 0, 45), tex_scale=2.0)
    b.cube_centered(g_guard, "guard_upper_bridge", (8.0, 17.4, 8.0), (2.0, 2.0, 1.6), atlas, "silver_lilac_wing", (0, 0, 45), tex_scale=2.2)

    spread = 0.85 if ranged else 0.0
    # Left faceted claw-bracket (tighter, chunkier, matching ref_01!)
    b.cube_centered(g_guard, "wing_l_upper", (4.95 - spread, 16.0, 8.0), (1.28, 2.6, 1.3), atlas, "silver_lilac_wing", (0, 0, -45), tex_scale=2.0)
    b.cube_centered(g_guard, "wing_l_claw", (4.6 - spread, 13.85, 8.0), (1.25, 2.55, 1.25), atlas, "silver_lilac_wing", (0, 0, 22.5), tex_scale=2.0)
    b.cube_centered(g_guard, "wing_l_crest", (5.95 - spread * 0.5, 17.85, 8.0), (1.15, 1.15, 1.15), atlas, "silver_lilac_wing", (0, 0, 45), tex_scale=2.0)
    b.cube_centered(g_guard, "wing_l_tip", (5.35 - spread, 12.25, 8.0), (1.1, 1.1, 1.05), atlas, "shard", (0, 0, 45), tex_scale=2.0)
    # Right faceted claw-bracket (mirror)
    b.cube_centered(g_guard, "wing_r_upper", (11.05 + spread, 16.0, 8.0), (1.28, 2.6, 1.3), atlas, "silver_lilac_wing", (0, 0, 45), tex_scale=2.0)
    b.cube_centered(g_guard, "wing_r_claw", (11.4 + spread, 13.85, 8.0), (1.25, 2.55, 1.25), atlas, "silver_lilac_wing", (0, 0, -22.5), tex_scale=2.0)
    b.cube_centered(g_guard, "wing_r_crest", (10.05 + spread * 0.5, 17.85, 8.0), (1.15, 1.15, 1.15), atlas, "silver_lilac_wing", (0, 0, 45), tex_scale=2.0)
    b.cube_centered(g_guard, "wing_r_tip", (10.65 + spread, 12.25, 8.0), (1.1, 1.1, 1.05), atlas, "shard", (0, 0, 45), tex_scale=2.0)

    # 5. INDEPENDENT OPEN ROYAL-AMETHYST COLLAR DIAMOND + MICRO-SHARDS
    b.cube_centered(g_collar, "collar_diamond_frame", (8.0, 20.3, 8.0), (3.2, 3.2, 1.95), atlas, "open_diamond", (0, 0, 45), tex_scale=2.0)
    b.cube_centered(g_collar, "collar_shard_l_hi", (5.1 - spread * 0.5, 21.5, 8.0), (1.5, 1.5, 1.25), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_collar, "collar_shard_l_lo", (5.9 - spread * 0.4, 19.3, 8.0), (1.05, 1.05, 1.05), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_collar, "collar_shard_r_hi", (10.9 + spread * 0.5, 19.8, 8.0), (1.5, 1.5, 1.25), atlas, "shard", (0, 0, 45), tex_scale=2.2)
    b.cube_centered(g_collar, "collar_shard_r_lo", (10.3 + spread * 0.4, 18.0, 8.0), (1.05, 1.05, 1.05), atlas, "shard", (0, 0, 45), tex_scale=2.2)

    if not ranged:
        # 6A. MELEE FORM — TRUE 3D HOLLOW OPEN-FRAME RAZOR KITE SPEARHEAD (ref_01 & ref_02!)
        b.cube_centered(g_head, "blade_upper_l", (6.46, 27.60, 8.0), (1.42, 7.75, 1.45), atlas, "blade_outer_left", (0, 0, -22.5), tex_scale=1.8)
        b.cube_centered(g_head, "blade_upper_r", (9.54, 27.60, 8.0), (1.42, 7.75, 1.45), atlas, "blade_outer_right", (0, 0, 22.5), tex_scale=1.8)
        b.cube_centered(g_head, "blade_inner_bevel_l", (6.82, 26.8, 8.0), (1.1, 5.7, 1.85), atlas, "blade_inner_bevel", (0, 0, -22.5), tex_scale=1.6)
        b.cube_centered(g_head, "blade_inner_bevel_r", (9.18, 26.8, 8.0), (1.1, 5.7, 1.85), atlas, "blade_inner_bevel", (0, 0, 22.5), tex_scale=1.6)
        b.cube_centered(g_head, "blade_lower_l", (6.48, 23.05, 8.0), (1.35, 4.35, 1.45), atlas, "blade_lower", (0, 0, 45), tex_scale=1.8)
        b.cube_centered(g_head, "blade_lower_r", (9.52, 23.05, 8.0), (1.35, 4.35, 1.45), atlas, "blade_lower", (0, 0, -45), tex_scale=1.8)
        b.cube_centered(g_head, "blade_apex_tip", (8.0, 30.8, 8.0), (1.28, 1.28, 1.3), atlas, "core_glow", (0, 0, 45), tex_scale=2.0)
        b.cube_centered(g_head, "blade_core_gem", (8.0, 25.85, 8.0), (1.55, 1.95, 1.55), atlas, "core_glow", (0, 0, 45), tex_scale=2.0)
        b.cube_centered(g_head, "blade_core_facet", (8.0, 25.85, 8.0), (1.05, 1.35, 2.15), atlas, "lilac_gem", (0, 0, 45), tex_scale=2.0)
    else:
        # 6B. RANGED FORM (TWIN FORM) — Split Channeling Prongs + Floating Supersonic Needle Lance
        # Floating arcane cradle ring around collar
        b.cube_centered(g_collar, "conduit_halo_f", (8.0, 20.3, 6.2), (3.4, 1.0, 1.0), atlas, "silver_lilac_wing", (0, 0, 0), tex_scale=1.4)
        b.cube_centered(g_collar, "conduit_halo_b", (8.0, 20.3, 9.8), (3.4, 1.0, 1.0), atlas, "silver_lilac_wing", (0, 0, 0), tex_scale=1.4)
        # Twin outer split channeling kite prongs
        b.cube_centered(g_head, "prong_upper_l", (4.55, 26.8, 8.0), (1.15, 7.2, 1.35), atlas, "blade_outer_left", (0, 0, -22.5), tex_scale=1.6)
        b.cube_centered(g_head, "prong_upper_r", (11.45, 26.8, 8.0), (1.15, 7.2, 1.35), atlas, "blade_outer_right", (0, 0, 22.5), tex_scale=1.6)
        b.cube_centered(g_head, "prong_inner_l", (5.15, 25.6, 8.0), (1.0, 5.2, 1.75), atlas, "blade_inner_bevel", (0, 0, -22.5), tex_scale=1.5)
        b.cube_centered(g_head, "prong_inner_r", (10.85, 25.6, 8.0), (1.0, 5.2, 1.75), atlas, "blade_inner_bevel", (0, 0, 22.5), tex_scale=1.5)
        b.cube_centered(g_head, "prong_base_l", (5.15, 22.8, 8.0), (1.1, 3.8, 1.25), atlas, "blade_lower", (0, 0, 45), tex_scale=1.6)
        b.cube_centered(g_head, "prong_base_r", (10.85, 22.8, 8.0), (1.1, 3.8, 1.25), atlas, "blade_lower", (0, 0, -45), tex_scale=1.6)
        # Levitating central supersonic crystal needle lance!
        b.cube_centered(g_head, "lance_core_lo", (8.0, 24.4, 8.0), (1.35, 5.4, 1.35), atlas, "ranged_lance", (0, 0, 0), tex_scale=1.6)
        b.cube_centered(g_head, "lance_core_hi", (8.0, 28.4, 8.0), (1.05, 4.6, 1.05), atlas, "ranged_lance", (0, 0, 0), tex_scale=1.6)
        b.cube_centered(g_head, "lance_tip_needle", (8.0, 30.9, 8.0), (1.35, 1.35, 1.25), atlas, "core_glow", (0, 0, 45), tex_scale=2.0)
        b.cube_centered(g_head, "lance_core_diamond", (8.0, 25.0, 8.0), (1.85, 1.85, 1.85), atlas, "core_glow", (0, 0, 45), tex_scale=1.8)
        # Floating orbiting resonance shards
        b.cube_centered(g_head, "orbit_shard_l", (2.3, 25.4, 8.0), (1.2, 1.2, 1.1), atlas, "core_glow", (0, 0, 45), tex_scale=2.0)
        b.cube_centered(g_head, "orbit_shard_r", (13.7, 25.4, 8.0), (1.2, 1.2, 1.1), atlas, "core_glow", (0, 0, 45), tex_scale=2.0)

    return b.to_dict(atlas), atlas


def subset_model(model, keep_groups):
    """Clone model retaining only specified group names (for construction stage renders)."""
    keep_uuids = {g["uuid"] for g in model["groups"] if g["name"] in keep_groups}
    kept_elem_uuids = set()

    def collect(nodes, inside=False):
        for n in nodes:
            if isinstance(n, dict):
                collect(n.get("children", []), inside or (n["uuid"] in keep_uuids))
            elif inside:
                kept_elem_uuids.add(n)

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

    collect(model["outliner"], False)
    m2 = json.loads(json.dumps(model))
    m2["elements"] = [e for e in model["elements"] if e["uuid"] in kept_elem_uuids]
    m2["groups"] = [g for g in model["groups"] if g["uuid"] in keep_uuids or g["name"] == model["name"]]
    m2["outliner"] = walk(model["outliner"])
    return m2


def crop_square_ref(ref_path, size=540):
    """Square-crop ref_01 weapon zone preserving 1:1 aspect ratio (zero distortion!)."""
    ref = Image.open(ref_path).convert("RGB")
    rw, rh = ref.size
    side = int(rh * 0.72)  # 410x410 centered on upper weapon box above logo
    x0 = max(0, (rw - side) // 2)
    y0 = 0
    return ref.crop((x0, y0, x0 + side, y0 + side)).resize((size, size), Image.Resampling.NEAREST)


def make_comparison_image(ref_path, model_dict, out_path):
    size = 540
    ref_crop = crop_square_ref(ref_path, size=size)
    ours = studio.render_model_image(model_dict, view="hero45", size=size, no_grid=True, bloom=True)

    board = Image.new("RGB", (size * 2 + 24, size + 56), (14, 11, 22))
    d = ImageDraw.Draw(board)
    d.text((16, 16), "ANH GOC (1:1 crop) — MCModels #17718 (Lost Assets)", fill=(228, 199, 235))
    d.text((size + 28, 16), "MODEL 3D TAI TAO — Blockbench 5.0 (hero45 + bloom)", fill=(205, 163, 255))
    board.paste(ref_crop, (8, 46))
    board.paste(ours, (size + 16, 46))
    board.save(out_path)


def make_texture_preview(atlas, out_path):
    scale = max(2, 512 // max(atlas.w, atlas.h))
    w, h = atlas.w * scale, atlas.h * scale
    checker = Image.new("RGB", (w, h), (30, 26, 40))
    cd = ImageDraw.Draw(checker)
    step = scale * 8
    for y in range(0, h, step):
        for x in range(0, w, step):
            if ((x // step) + (y // step)) % 2 == 0:
                cd.rectangle([x, y, x + step, y + step], fill=(42, 36, 56))
    alb_big = atlas.img.resize((w, h), Image.Resampling.NEAREST)
    checker.paste(alb_big, (0, 0), alb_big)

    emit_bg = Image.new("RGB", (w, h), (6, 4, 12))
    emit_big = atlas.emit.resize((w, h), Image.Resampling.NEAREST)
    emit_bg.paste(emit_big, (0, 0), emit_big)

    board = Image.new("RGB", (w * 2 + 30, h + 52), (14, 11, 22))
    d = ImageDraw.Draw(board)
    d.text((12, 14), f"ALBEDO — amethyst_spear.png ({atlas.w}x{atlas.h}, zoom {scale}x)", fill=(228, 199, 235))
    d.text((w + 22, 14), f"EMISSIVE — amethyst_spear_e.png ({atlas.w}x{atlas.h}, zoom {scale}x)", fill=(247, 236, 252))
    board.paste(checker, (10, 42))
    board.paste(emit_bg, (w + 20, 42))
    board.save(out_path)


def export_faithful_java_item(model_dict, out_path, texture_ref):
    tw, th = model_dict["resolution"]["width"], model_dict["resolution"]["height"]
    # Epic ~3-block polearm presence matching ref_02 & ref_05 in-game stances
    display = {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0.0, 2.0, 1.5], "scale": [1.10, 1.22, 1.10]},
        "thirdperson_lefthand":  {"rotation": [0, -90, 0], "translation": [0.0, 2.0, 1.5], "scale": [1.10, 1.22, 1.10]},
        "firstperson_righthand": {"rotation": [-10, 88, 12], "translation": [2.4, 1.5, -0.8], "scale": [0.78, 0.86, 0.78]},
        "firstperson_lefthand":  {"rotation": [-10, -88, -12], "translation": [2.4, 1.5, -0.8], "scale": [0.78, 0.86, 0.78]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.5, 0.0], "scale": [0.55, 0.55, 0.55]},
        "gui":    {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.56, 0.56, 0.56]},
        "head":   {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed":  {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.68, 0.68, 0.68]},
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
    Path(out_path).parent.mkdir(parents=True, exist_ok=True)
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
        md_lines.append(f"| `{g}` | `{e['name']}` | `{f}` | `{t}` | `{sz}` | `{o}` | `{r}` |")
    Path(out_json).write_text(json.dumps(rows, indent=2), encoding="utf-8")
    Path(out_md).write_text("\n".join(md_lines) + "\n", encoding="utf-8")


def main():
    OUT_REMASTER.mkdir(parents=True, exist_ok=True)
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)

    melee_dict, melee_atlas = build_spear("amethyst_spear", ranged=False)
    ranged_dict, ranged_atlas = build_spear("amethyst_spear_ranged", ranged=True)

    bb_path = OUT_REMASTER / "amethyst_spear.bbmodel"
    bb_path.write_text(json.dumps(melee_dict, indent=2), encoding="utf-8")
    melee_atlas.save(OUT_REMASTER / "amethyst_spear.png")
    export_faithful_java_item(melee_dict, OUT_REMASTER / "amethyst_spear.json", "amethyst_spear:item/amethyst_spear_melee")
    dump_cube_table(melee_dict, OUT_REMASTER / "cube_coordinates.json", OUT_REMASTER / "cube_coordinates.md")

    stages = [
        ("stage1_shaft_pommel.png", {"pommel_crystals", "shaft"}, True, "front"),
        ("stage2_guard_filigree.png", {"pommel_crystals", "shaft", "crystal_guard", "collar_diamond"}, True, "front"),
        ("stage3_spearhead_shards.png", {"pommel_crystals", "shaft", "floating_shaft_shards", "crystal_guard", "collar_diamond", "glow_spearhead"}, True, "front"),
        ("stage4_textured_final.png", {"pommel_crystals", "shaft", "floating_shaft_shards", "crystal_guard", "collar_diamond", "glow_spearhead"}, False, "hero45"),
    ]
    for fname, grp_set, is_clay, vw in stages:
        sub = subset_model(melee_dict, grp_set)
        im = studio.render_model_image(sub, view=vw, size=540, clay=is_clay, no_grid=(vw == "hero45"), bloom=not is_clay)
        im.save(OUT_REMASTER / fname)
        print(f"rendered {fname}")

    studio.make_contact_sheet(bb_path, OUT_REMASTER / "preview_contact_sheet.png", panel_size=440)
    make_texture_preview(melee_atlas, OUT_REMASTER / "amethyst_spear_texture_preview_8x.png")
    if REF_IMG_PATH.exists():
        make_comparison_image(REF_IMG_PATH, melee_dict, OUT_REMASTER / "preview_comparison_ref_vs_model.png")

    melee_pack = json.loads(json.dumps(melee_dict))
    melee_pack["name"] = "amethyst_spear_melee"
    melee_pack["model_identifier"] = "amethyst_spear_melee"
    melee_pack["textures"][0]["name"] = "amethyst_spear_melee.png"
    (MODELS_DIR / "amethyst_spear_melee.bbmodel").write_text(json.dumps(melee_pack), encoding="utf-8")
    melee_atlas.save(MODELS_DIR / "amethyst_spear_melee.png")
    (MODELS_DIR / "amethyst_spear_ranged.bbmodel").write_text(json.dumps(ranged_dict), encoding="utf-8")
    ranged_atlas.save(MODELS_DIR / "amethyst_spear_ranged.png")

    for target_root in [
        PACK_DIR / "resourcepack" / "assets" / "amethyst_spear",
        PACK_DIR / "ItemsAdder" / "contents" / "amethyst_spear" / "resourcepack" / "assets" / "amethyst_spear",
    ]:
        export_faithful_java_item(melee_pack, target_root / "models" / "item" / "amethyst_spear_melee.json", "amethyst_spear:item/amethyst_spear_melee")
        export_faithful_java_item(ranged_dict, target_root / "models" / "item" / "amethyst_spear_ranged.json", "amethyst_spear:item/amethyst_spear_ranged")
        (target_root / "textures" / "item").mkdir(parents=True, exist_ok=True)
        for fn in ("amethyst_spear_melee.png", "amethyst_spear_melee_e.png", "amethyst_spear_ranged.png", "amethyst_spear_ranged_e.png"):
            shutil.copy2(MODELS_DIR / fn, target_root / "textures" / "item" / fn)

    studio.make_contact_sheet(MODELS_DIR / "amethyst_spear_melee.bbmodel", RENDERS_DIR / "amethyst_spear_melee_sheet.png", panel_size=400)
    studio.make_contact_sheet(MODELS_DIR / "amethyst_spear_ranged.bbmodel", RENDERS_DIR / "amethyst_spear_ranged_sheet.png", panel_size=400)

    print(f"DONE: amethyst_spear.bbmodel ({len(melee_dict['elements'])} cubes, {len(melee_dict['groups'])} groups)")
    print(f"DONE: amethyst_spear_ranged.bbmodel ({len(ranged_dict['elements'])} cubes, {len(ranged_dict['groups'])} groups)")


if __name__ == "__main__":
    main()
