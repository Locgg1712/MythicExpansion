#!/usr/bin/env python3
"""Procedural generator for all 10 Neo Prism Shuriken BetterModel VFX .bbmodel files.

Strict quality guarantees:
- Blockbench 5.0 `free` format (BetterModel 3.10+ compatible)
- All keyframes strictly snapped to the 20 TPS (0.05s) grid
- Catmull-Rom / Bezier easing (never 100% linear)
- Wave Cascade staggering (1-3 ticks) & Progressive Peel unfold/retract
- Seamless loops (matched t=0 and t=T with integer rotation multiples)
- Y-layer separation (0.03-0.06u) preventing Z-fighting
- Crisp Cyber-Neon pixel-art textures with alpha transparency & matching _e.png masks
- Master copies written to models/ and BetterModel runtime copies to BetterModel/models/
"""
from __future__ import annotations

import base64
import io
import json
import math
import shutil
import uuid
from pathlib import Path
from typing import Any

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
MODELS_DIR = ROOT / "models"
BM_DIR = ROOT / "BetterModel" / "models"
MODELS_DIR.mkdir(parents=True, exist_ok=True)
BM_DIR.mkdir(parents=True, exist_ok=True)

# Locked Cyber-Neon palette
DARK_BG    = (18, 20, 30)
GUN_MID    = (45, 47, 64)
CYAN_DEEP  = (0, 148, 204)
CYAN_HI    = (0, 240, 255)
AQUA_SOFT  = (110, 248, 255)
VIO_DEEP   = (66, 38, 178)
VIO_MID    = (96, 72, 255)
VIO_HI     = (155, 43, 255)
MAG_DEEP   = (185, 16, 162)
MAG_HI     = (255, 30, 229)
PINK_HI    = (255, 96, 204)
ICE_WHITE  = (244, 255, 255)


def det_uuid(ns: str, tag: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"neo-prism-shuriken.vfx.{ns}.{tag}"))


def snap20(t: float) -> float:
    return round(round(t * 20.0) / 20.0, 2)


def img_to_data_url(im: Image.Image) -> str:
    buf = io.BytesIO()
    im.save(buf, format="PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")


def make_emissive_from_alpha(im: Image.Image, min_alpha: int = 30, boost: float = 1.0) -> Image.Image:
    """Create matching _e.png keeping only luminous neon pixels (ignoring dark gunmetal)."""
    arr = np.array(im, dtype=np.uint8)
    em = np.zeros_like(arr)
    lum = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]
    sat = arr[:, :, :3].max(axis=2) - arr[:, :, :3].min(axis=2)
    mask = (arr[:, :, 3] >= min_alpha) & ((lum > 68) | (sat > 55))
    em[mask, :3] = arr[mask, :3]
    em[mask, 3] = np.clip(arr[mask, 3].astype(np.float32) * boost, 0, 255).astype(np.uint8)
    return Image.fromarray(em, mode="RGBA")


def quantize_rgb(c: tuple[int, int, int]) -> tuple[int, int, int]:
    return c


class BbModelBuilder:
    def __init__(self, name: str, atlas_w: int = 128, atlas_h: int = 128) -> None:
        self.name = name
        self.atlas_w = atlas_w
        self.atlas_h = atlas_h
        self.elements: list[dict[str, Any]] = []
        self.groups: list[dict[str, Any]] = []
        self.group_map: dict[str, dict[str, Any]] = {}
        self.root_children: list[Any] = []
        self.outliner_nodes: dict[str, dict[str, Any]] = {}
        self.animations: list[dict[str, Any]] = []
        self.albedo = Image.new("RGBA", (atlas_w, atlas_h), (0, 0, 0, 0))
        self.emissive: Image.Image | None = None

    def add_bone(
        self,
        name: str,
        origin: list[float],
        parent: str | None = None,
        rotation: list[float] | None = None,
        color: int = 5,
    ) -> str:
        uid = det_uuid(self.name, f"bone.{name}")
        grp = {
            "name": name,
            "origin": [round(v, 4) for v in origin],
            "rotation": [round(v, 4) for v in (rotation or [0.0, 0.0, 0.0])],
            "color": color,
            "uuid": uid,
            "export": True,
            "mirror_uv": False,
            "isOpen": True,
            "locked": False,
            "visibility": True,
            "autouv": 0,
        }
        node = {"uuid": uid, "isOpen": True, "children": []}
        self.groups.append(grp)
        self.group_map[name] = grp
        self.outliner_nodes[name] = node
        if parent is None:
            self.root_children.append(node)
        else:
            self.outliner_nodes[parent]["children"].append(node)
        return uid

    def add_cube(
        self,
        name: str,
        bone: str,
        fr: list[float],
        to: list[float],
        faces_uv: dict[str, list[int] | None],
        *,
        origin: list[float] | None = None,
        rotation: list[float] | None = None,
        color: int = 0,
    ) -> str:
        uid = det_uuid(self.name, f"cube.{name}")
        faces = {}
        for f in ("north", "east", "south", "west", "up", "down"):
            rect = faces_uv.get(f)
            if rect is None:
                faces[f] = {"uv": [0, 0, 0, 0], "texture": None}
            else:
                faces[f] = {"uv": list(rect), "texture": 0}
        piv = origin if origin is not None else self.group_map[bone]["origin"]
        el = {
            "name": name,
            "type": "cube",
            "from": [round(v, 4) for v in fr],
            "to": [round(v, 4) for v in to],
            "origin": [round(v, 4) for v in piv],
            "rotation": [round(v, 4) for v in (rotation or [0.0, 0.0, 0.0])],
            "inflate": 0,
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "autouv": 0,
            "color": color,
            "faces": faces,
            "uuid": uid,
        }
        self.elements.append(el)
        self.outliner_nodes[bone]["children"].append(uid)
        return uid

    def add_all_faces_cube(
        self,
        name: str,
        bone: str,
        fr: list[float],
        to: list[float],
        uv: list[int],
        *,
        origin: list[float] | None = None,
        rotation: list[float] | None = None,
        color: int = 0,
    ) -> str:
        return self.add_cube(
            name, bone, fr, to,
            {f: uv for f in ("north", "east", "south", "west", "up", "down")},
            origin=origin, rotation=rotation, color=color,
        )

    def add_h_plane(
        self,
        name: str,
        bone: str,
        cx: float,
        y: float,
        cz: float,
        sx: float,
        sz: float,
        uv: list[int],
        *,
        thickness: float = 0.08,
        rotation: list[float] | None = None,
        origin: list[float] | None = None,
        color: int = 0,
    ) -> str:
        """Horizontal thin plane with visible up & down faces."""
        return self.add_cube(
            name, bone,
            [cx - sx / 2.0, y - thickness / 2.0, cz - sz / 2.0],
            [cx + sx / 2.0, y + thickness / 2.0, cz + sz / 2.0],
            {"up": uv, "down": uv},
            origin=origin if origin is not None else [cx, y, cz],
            rotation=rotation,
            color=color,
        )

    def add_v_plane(
        self,
        name: str,
        bone: str,
        cx: float,
        cy: float,
        cz: float,
        sx: float,
        sy: float,
        uv: list[int],
        *,
        thickness: float = 0.08,
        rotation: list[float] | None = None,
        origin: list[float] | None = None,
        color: int = 0,
    ) -> str:
        """Vertical thin plane facing north/south."""
        return self.add_cube(
            name, bone,
            [cx - sx / 2.0, cy - sy / 2.0, cz - thickness / 2.0],
            [cx + sx / 2.0, cy + sy / 2.0, cz + thickness / 2.0],
            {"north": uv, "south": uv},
            origin=origin if origin is not None else [cx, cy, cz],
            rotation=rotation,
            color=color,
        )

    def add_anim(
        self,
        name: str,
        length: float,
        loop: str,
        tracks: dict[str, dict[str, list[tuple[float, tuple[float, float, float], str]]]],
    ) -> None:
        """Add animation with 20 TPS snapped keyframes and explicit interpolation."""
        length = snap20(length)
        animators: dict[str, Any] = {}
        for bone_name, channels in tracks.items():
            b_uid = self.group_map[bone_name]["uuid"]
            kfs = []
            for ch, pts in channels.items():
                for idx, (t, vals, interp) in enumerate(pts):
                    t_s = snap20(t)
                    kfs.append({
                        "channel": ch,
                        "data_points": [{"x": round(vals[0], 3), "y": round(vals[1], 3), "z": round(vals[2], 3)}],
                        "uuid": det_uuid(self.name, f"anim.{name}.{bone_name}.{ch}.{idx}"),
                        "time": t_s,
                        "color": -1,
                        "interpolation": interp,
                    })
            animators[b_uid] = {
                "name": bone_name,
                "type": "bone",
                "keyframes": kfs,
            }
        self.animations.append({
            "uuid": det_uuid(self.name, f"anim.{name}"),
            "name": name,
            "loop": loop,
            "override": False,
            "length": length,
            "snapping": 20,
            "selected": False,
            "saved": False,
            "path": "",
            "anim_time_update": "",
            "blend_weight": "",
            "start_delay": "",
            "loop_delay": "",
            "animators": animators,
        })

    def save(self) -> Path:
        em = self.emissive if self.emissive is not None else make_emissive_from_alpha(self.albedo)
        bb = {
            "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
            "name": self.name,
            "model_identifier": self.name,
            "visible_box": [1, 1, 0],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": {"width": self.atlas_w, "height": self.atlas_h},
            "elements": self.elements,
            "groups": self.groups,
            "outliner": self.root_children,
            "textures": [
                {
                    "name": f"{self.name}.png",
                    "path": f"{self.name}.png",
                    "folder": "vfx",
                    "namespace": "neo_prism_shuriken",
                    "id": "0",
                    "width": self.atlas_w,
                    "height": self.atlas_h,
                    "uv_width": self.atlas_w,
                    "uv_height": self.atlas_h,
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
                    "uuid": det_uuid(self.name, "texture.0"),
                    "source": img_to_data_url(self.albedo),
                }
            ],
            "animations": self.animations,
        }
        bb_path = MODELS_DIR / f"{self.name}.bbmodel"
        bb_path.write_text(json.dumps(bb, indent=2), encoding="utf-8")
        self.albedo.save(MODELS_DIR / f"{self.name}.png")
        em.save(MODELS_DIR / f"{self.name}_e.png")
        shutil.copy2(bb_path, BM_DIR / f"{self.name}.bbmodel")
        print(f"  [VFX] {self.name}: {len(self.elements)} cubes, {len(self.groups)} bones, {len(self.animations)} anims")
        return bb_path


# ---------------------------------------------------------------------------
# 1. nps_vfx_shuriken_proj (Skill 1 Ricochet, Skill 4 Orbit Laser, Skill 7 Giant)
# ---------------------------------------------------------------------------
def build_shuriken_proj() -> Path:
    b = BbModelBuilder("nps_vfx_shuriken_proj", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Hub beveled gunmetal frame with hollow interior matching main weapon (no dead black box on Day bg)
    d.rectangle([2, 2, 22, 22], fill=(0, 0, 0, 0), outline=(96, 108, 146, 255), width=2)
    d.rectangle([4, 4, 20, 20], fill=(0, 0, 0, 0), outline=(54, 62, 88, 255), width=1)
    d.polygon([(12, 5), (17, 12), (12, 19), (7, 12)], fill=(*MAG_HI, 255))
    d.rectangle([11, 10, 13, 14], fill=(*ICE_WHITE, 255))
    # Blade gradient tile (28..52, 2..34)
    for y in range(2, 34):
        t = (y - 2) / 31.0
        col = CYAN_HI if t < 0.32 else (VIO_MID if t < 0.65 else MAG_HI)
        d.line([(28, y), (52, y)], fill=(*col, 255))
        d.line([(39, y), (41, y)], fill=(*(ICE_WHITE if 0.25 < t < 0.72 else AQUA_SOFT), 255))
    # HUD bracket tile (58..82, 2..26) - crisp hollow cyan L-corner
    d.line([(60, 4), (78, 4)], fill=(*CYAN_HI, 255), width=2)
    d.line([(60, 4), (60, 22)], fill=(*CYAN_HI, 255), width=2)
    d.line([(64, 8), (72, 8)], fill=(*AQUA_SOFT, 200), width=1)
    # Laser beam tile (2..64, 42..58) - magenta outer shell + narrow white core
    d.rectangle([2, 42, 64, 58], fill=(*MAG_DEEP, 140))
    d.rectangle([2, 45, 64, 55], fill=(*MAG_HI, 235))
    d.rectangle([2, 48, 64, 52], fill=(*PINK_HI, 255))
    d.rectangle([2, 49, 64, 51], fill=(*ICE_WHITE, 255))
    # Star trail disc (68..100, 42..74)
    d.ellipse([70, 44, 98, 72], outline=(*CYAN_HI, 175), width=2)
    d.ellipse([74, 48, 94, 68], outline=(*MAG_HI, 190), width=2)

    uv_hub = [2, 2, 22, 22]
    uv_blade = [28, 2, 52, 34]
    uv_hud = [58, 2, 82, 26]
    uv_beam = [2, 42, 64, 58]
    uv_ring = [68, 42, 100, 74]

    b.add_bone("root", [0, 8, 0])
    b.add_bone("spin_pivot", [0, 8, 0], parent="root")
    b.add_all_faces_cube("core_hub", "spin_pivot", [-2.6, 7.2, -2.6], [2.6, 8.8, 2.6], uv_hub, rotation=[0, 45, 0], origin=[0, 8, 0])
    b.add_h_plane("spin_halo", "spin_pivot", 0, 8.02, 0, 14.0, 14.0, uv_ring)

    # 4 horizontal prism blades radiating N/S/E/W
    for bname, ang in [("north", 0), ("east", 90), ("south", 180), ("west", 270)]:
        b.add_all_faces_cube(
            f"blade_{bname}_root", "spin_pivot",
            [-2.2, 7.45, -6.5], [2.2, 8.55, -2.8], uv_blade,
            origin=[0, 8, 0], rotation=[0, ang, 0],
        )
        b.add_all_faces_cube(
            f"blade_{bname}_tip", "spin_pivot",
            [-1.25, 7.65, -10.8], [1.25, 8.35, -6.3], uv_blade,
            origin=[0, 8, 0], rotation=[0, ang, 0],
        )

    # 4 cyan HUD corner brackets (unfold in giant_hover) — each on its own rooted child bone
    b.add_bone("hud_frame", [0, 8, 0], parent="root")
    for idx, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang)
        cx = -10.0 * math.cos(rad) + (-10.0) * math.sin(rad)
        cz = 10.0 * math.sin(rad) + (-10.0) * math.cos(rad)
        b.add_bone(f"hud_c_{idx}", [cx, 8.08, cz], parent="hud_frame")
        b.add_h_plane(f"hud_corner_{idx}", f"hud_c_{idx}", cx, 8.08, cz, 5.5, 5.5, uv_hud,
                      origin=[cx, 8.08, cz], rotation=[0, ang, 0])

    # Laser beam (active in orbit_laser; clean crossed H+V planes along -Z from -2 to -48)
    b.add_bone("laser_beam", [0, 8, 0], parent="root")
    b.add_h_plane("beam_h", "laser_beam", 0, 8.0, -25.0, 3.4, 46.0, uv_beam, origin=[0, 8, 0])
    b.add_cube("beam_cross", "laser_beam", [-0.12, 6.3, -48.0], [0.12, 9.7, -2.0],
               {"east": uv_beam, "west": uv_beam}, origin=[0, 8, 0])

    # 1) spin_throw (0.25s seamless loop)
    b.add_anim("spin_throw", 0.25, "loop", {
        "spin_pivot": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (0.25, (0, 360, 0), "linear")],
        },
        "hud_frame": {
            "scale": [(0.0, (0, 0, 0), "catmullrom"), (0.25, (0, 0, 0), "catmullrom")],
        },
        "laser_beam": {
            "scale": [(0.0, (0, 0, 0), "catmullrom"), (0.25, (0, 0, 0), "catmullrom")],
        },
    })

    # 2) giant_hover (0.70s once — progressive peel HUD frame + charge scale)
    b.add_anim("giant_hover", 0.70, "once", {
        "root": {
            "position": [(0.0, (0, -2.0, 0), "catmullrom"), (0.25, (0, 2.5, 0), "catmullrom"), (0.55, (0, 3.0, 0), "catmullrom"), (0.70, (0, 2.0, 0), "catmullrom")],
            "scale": [(0.0, (0.15, 0.15, 0.15), "catmullrom"), (0.20, (1.15, 1.15, 1.15), "catmullrom"), (0.55, (1.25, 1.25, 1.25), "catmullrom"), (0.70, (0.0, 0.0, 0.0), "catmullrom")],
        },
        "spin_pivot": {
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.35, (0, 270, 0), "catmullrom"), (0.70, (0, 720, 0), "catmullrom")],
        },
        "hud_frame": {
            "rotation": [(0.0, (0, 45, 0), "catmullrom"), (0.35, (0, -45, 0), "catmullrom"), (0.70, (0, -90, 0), "catmullrom")],
            "scale": [(0.0, (0.0, 0.0, 0.0), "catmullrom"), (0.20, (1.1, 1.1, 1.1), "catmullrom"), (0.55, (1.2, 1.2, 1.2), "catmullrom"), (0.70, (0.0, 0.0, 0.0), "catmullrom")],
        },
        "laser_beam": {
            "scale": [(0.0, (0, 0, 0), "catmullrom"), (0.70, (0, 0, 0), "catmullrom")],
        },
    })

    # 3) orbit_laser (1.60s once — System Collapse orbiting shuriken firing twin lasers)
    b.add_anim("orbit_laser", 1.60, "once", {
        "root": {
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.80, (0, 180, 0), "catmullrom"), (1.60, (0, 360, 0), "catmullrom")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.40, (0, 4.0, 0), "catmullrom"), (1.20, (0, 3.0, 0), "catmullrom"), (1.60, (0, 0, 0), "catmullrom")],
        },
        "spin_pivot": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.60, (0, 1440, 0), "linear")],
        },
        "hud_frame": {
            "scale": [(0.0, (0.0, 0.0, 0.0), "catmullrom"), (0.20, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (1.0, 1.0, 1.0), "catmullrom"), (1.60, (0.0, 0.0, 0.0), "catmullrom")],
        },
        "laser_beam": {
            "scale": [
                (0.0, (0, 0, 0), "catmullrom"),
                (0.20, (0, 0, 0), "catmullrom"),
                (0.30, (1.2, 1.2, 1.0), "catmullrom"),
                (0.55, (0.25, 0.25, 0.9), "catmullrom"),
                (0.75, (1.35, 1.35, 1.1), "catmullrom"),
                (1.05, (0.2, 0.2, 0.8), "catmullrom"),
                (1.25, (1.3, 1.3, 1.05), "catmullrom"),
                (1.50, (0.0, 0.0, 0.0), "catmullrom"),
                (1.60, (0.0, 0.0, 0.0), "catmullrom"),
            ],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 2. nps_vfx_x_slash (Skill 1 Ricochet, Skill 7 Binary Barrage)
# ---------------------------------------------------------------------------
def build_x_slash() -> Path:
    b = BbModelBuilder("nps_vfx_x_slash", 128, 64)
    d = ImageDraw.Draw(b.albedo)
    # Tapered neon magenta slash blade (2..120, 4..26) with narrow white center spine
    cx, cy = 61, 15
    d.polygon([(4, 15), (61, 5), (118, 15), (61, 25)], fill=(*VIO_HI, 175))
    d.polygon([(12, 15), (61, 8), (110, 15), (61, 22)], fill=(*MAG_HI, 240))
    d.polygon([(22, 15), (61, 11), (100, 15), (61, 19)], fill=(*PINK_HI, 255))
    d.polygon([(38, 15), (61, 13), (84, 15), (61, 17)], fill=(*ICE_WHITE, 255))
    # 4-point star spark (12..40, 32..60)
    sx, sy = 26, 46
    d.polygon([(sx, 33), (sx + 3, sy - 3), (39, sy), (sx + 3, sy + 3), (sx, 59), (sx - 3, sy + 3), (13, sy), (sx - 3, sy - 3)], fill=(*PINK_HI, 255))
    d.polygon([(sx, 38), (sx + 2, sy - 2), (34, sy), (sx + 2, sy + 2), (sx, 54), (sx - 2, sy + 2), (18, sy), (sx - 2, sy - 2)], fill=(*ICE_WHITE, 255))
    # 4-point electric cyan star spark (50..78, 32..60) — replaces stray rectangular dashes
    gx, gy = 64, 46
    d.polygon([(gx, 34), (gx + 3, gy - 3), (76, gy), (gx + 3, gy + 3), (gx, 58), (gx - 3, gy + 3), (52, gy), (gx - 3, gy - 3)], fill=(*CYAN_HI, 255))
    d.polygon([(gx, 39), (gx + 2, gy - 2), (71, gy), (gx + 2, gy + 2), (gx, 53), (gx - 2, gy + 2), (57, gy), (gx - 2, gy - 2)], fill=(*ICE_WHITE, 255))

    uv_slash = [2, 4, 120, 26]
    uv_star = [12, 32, 40, 60]
    uv_glitch = [50, 32, 78, 60]

    b.add_bone("root", [0, 12, 0])
    b.add_bone("slash_a", [0, 12, 0], parent="root")
    b.add_v_plane("blade_a1", "slash_a", 0, 12, 0, 30.0, 5.5, uv_slash, rotation=[0, 0, 45])
    b.add_h_plane("blade_a2", "slash_a", 0, 12, 0, 30.0, 3.0, uv_slash, rotation=[0, 0, 45])

    b.add_bone("slash_b", [0, 12, 0], parent="root")
    b.add_v_plane("blade_b1", "slash_b", 0, 12, 0.12, 30.0, 5.5, uv_slash, rotation=[0, 0, -45])
    b.add_h_plane("blade_b2", "slash_b", 0, 12, 0.12, 30.0, 3.0, uv_slash, rotation=[0, 0, -45])

    # Staggered star micro-shards (Wave Cascade 1-2 ticks) — child bones centered on each shard
    b.add_bone("stars_1", [0, 12, 0], parent="root")
    b.add_bone("star_tl_b", [-9.0, 19.0, 0.5], parent="stars_1")
    b.add_v_plane("star_tl", "star_tl_b", -9.0, 19.0, 0.5, 5.0, 5.0, uv_star)
    b.add_bone("star_br_b", [9.0, 5.0, -0.5], parent="stars_1")
    b.add_v_plane("star_br", "star_br_b", 9.0, 5.0, -0.5, 4.5, 4.5, uv_star)

    b.add_bone("stars_2", [0, 12, 0], parent="root")
    b.add_bone("star_tr_b", [10.0, 18.0, 0.2], parent="stars_2")
    b.add_v_plane("star_tr", "star_tr_b", 10.0, 18.0, 0.2, 4.0, 4.0, uv_glitch)
    b.add_bone("star_bl_b", [-10.0, 6.0, -0.2], parent="stars_2")
    b.add_v_plane("star_bl", "star_bl_b", -10.0, 6.0, -0.2, 4.0, 4.0, uv_glitch)

    b.add_anim("x_slash_pop", 0.35, "once", {
        "slash_a": {
            "scale": [(0.0, (0.05, 0.1, 1.0), "catmullrom"), (0.05, (1.35, 1.2, 1.0), "catmullrom"), (0.15, (1.15, 0.85, 1.0), "catmullrom"), (0.25, (0.82, 0.38, 1.0), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
            "rotation": [(0.0, (0, 0, -10), "catmullrom"), (0.35, (0, 0, 12), "catmullrom")],
        },
        "slash_b": {
            "scale": [(0.0, (0.0, 0.0, 0.0), "linear"), (0.05, (0.2, 0.2, 1.0), "catmullrom"), (0.10, (1.35, 1.25, 1.0), "catmullrom"), (0.15, (1.20, 0.95, 1.0), "catmullrom"), (0.25, (0.82, 0.38, 1.0), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
            "rotation": [(0.05, (0, 0, 10), "catmullrom"), (0.35, (0, 0, -14), "catmullrom")],
        },
        "stars_1": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.10, (1.3, 1.3, 1.3), "catmullrom"), (0.25, (0.65, 0.65, 0.65), "linear"), (0.30, (0.0, 0.0, 0.0), "linear")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.25, (0, 3.5, 0), "catmullrom"), (0.30, (0, 4.5, 0), "linear")],
        },
        "stars_2": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.15, (1.25, 1.25, 1.25), "catmullrom"), (0.25, (0.75, 0.75, 0.75), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
            "position": [(0.05, (0, 0, 0), "catmullrom"), (0.25, (2.5, -3.5, 0), "catmullrom"), (0.35, (3.5, -4.5, 0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 3. nps_vfx_lotus_tether (Skill 2 Tether, Skill 7 Binary Barrage charge)
# ---------------------------------------------------------------------------
def build_lotus_tether() -> Path:
    b = BbModelBuilder("nps_vfx_lotus_tether", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Translucent lotus petal (4..48, 4..56) — alpha 75% body + bright magenta rim
    d.polygon([(26, 4), (44, 22), (40, 50), (26, 56), (12, 50), (8, 22)], fill=(*VIO_HI, 155))
    d.polygon([(26, 7), (40, 23), (36, 48), (26, 53), (16, 48), (12, 23)], fill=(*MAG_HI, 190))
    d.line([(26, 6), (42, 22), (38, 49), (26, 55), (14, 49), (10, 22), (26, 6)], fill=(*PINK_HI, 255), width=2)
    # Subtle horizontal tech scanlines
    for sy in range(14, 48, 6):
        d.line([(16, sy), (36, sy)], fill=(*ICE_WHITE, 120), width=1)
    # Crescent ribbon slash (54..122, 4..34)
    d.arc([54, 4, 122, 62], start=190, end=350, fill=(*VIO_MID, 200), width=12)
    d.arc([56, 8, 120, 60], start=198, end=342, fill=(*MAG_HI, 240), width=7)
    d.arc([60, 12, 116, 56], start=212, end=328, fill=(*CYAN_HI, 235), width=3)
    d.arc([64, 14, 112, 52], start=225, end=315, fill=(*ICE_WHITE, 255), width=2)
    # Cyber-beacon crystal pylon (4..36, 68..100) — tapered obelisk spire (NO horizontal cross-bar!)
    d.polygon([(20, 69), (28, 82), (25, 98), (15, 98), (12, 82)], fill=(*VIO_MID, 235))
    d.polygon([(20, 72), (25, 82), (23, 96), (17, 96), (15, 82)], fill=(*CYAN_HI, 240))
    d.line([(20, 69), (28, 82), (25, 98), (15, 98), (12, 82), (20, 69)], fill=(*CYAN_DEEP, 255), width=2)
    d.line([(20, 71), (20, 96)], fill=(*ICE_WHITE, 245), width=2)
    d.polygon([(20, 68), (24, 72), (20, 76), (16, 72)], fill=(*MAG_HI, 255))
    d.rectangle([19, 71, 21, 73], fill=(*ICE_WHITE, 255))
    # Dark square core pad (48..84, 68..104)
    d.rectangle([48, 68, 84, 104], fill=(32, 24, 64, 245), outline=(*CYAN_HI, 255), width=3)
    d.polygon([(66, 76), (76, 86), (66, 96), (56, 86)], fill=(*MAG_HI, 255))
    d.rectangle([64, 84, 68, 88], fill=(*ICE_WHITE, 255))
    # Bright full-length tether energy beam strip (90..124, 70..82) — ZERO dark navy fade ends!
    d.rectangle([90, 70, 124, 82], fill=(*CYAN_HI, 235))
    d.rectangle([90, 73, 124, 79], fill=(*MAG_HI, 245))
    d.rectangle([90, 75, 124, 77], fill=(*ICE_WHITE, 255))

    uv_petal = [4, 4, 48, 56]
    uv_cresc = [54, 4, 122, 36]
    uv_hud = [4, 68, 36, 100]
    uv_pad = [48, 68, 84, 104]
    uv_tether = [90, 70, 124, 82]

    b.add_bone("root", [0, 4, 0])
    b.add_bone("lotus_base", [0, 2, 0], parent="root")
    b.add_h_plane("core_pad", "lotus_base", 0, 2.0, 0, 9.5, 9.5, uv_pad)
    for i, ang in enumerate((0, 90, 180, 270)):
        b.add_h_plane(f"petal_{i}", "lotus_base", 0, 2.4 + i * 0.03, -14.0, 16.0, 22.0, uv_petal,
                      origin=[0, 2.4, 0], rotation=[8, ang, 0])
    # 4 inward cyber tether beams connecting outer perimeter to center hub (y=4.8, below crescents!)
    b.add_bone("tether_links", [0, 4.8, 0], parent="root")
    b.add_h_plane("link_n", "tether_links", 0, 4.8, -16.0, 2.6, 28.0, uv_tether, origin=[0, 4.8, 0])
    b.add_h_plane("link_s", "tether_links", 0, 4.8, 16.0, 2.6, 28.0, uv_tether, origin=[0, 4.8, 0])
    b.add_h_plane("link_e", "tether_links", 16.0, 4.8, 0, 28.0, 2.6, uv_tether, origin=[0, 4.8, 0])
    b.add_h_plane("link_w", "tether_links", -16.0, 4.8, 0, 28.0, 2.6, uv_tether, origin=[0, 4.8, 0])

    # Elevated crescents (y=13.0) floating cleanly above horizontal tether beams (zero intersection!)
    b.add_bone("crescent_ring", [0, 13.0, 0], parent="root")
    for i, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang)
        cx, cz = math.sin(rad) * -24.0, math.cos(rad) * -24.0
        b.add_bone(f"cresc_b_{i}", [cx, 13.0, cz], parent="crescent_ring")
        b.add_v_plane(f"crescent_{i}", f"cresc_b_{i}", cx, 13.0, cz, 26.0, 8.5, uv_cresc,
                      origin=[cx, 13.0, cz], rotation=[18 * (1 if i % 2 == 0 else -1), ang, 10])

    # 6 true 3D crossed crystal beacon pylons (2 intersecting planes each -> never 1px edge-on!)
    b.add_bone("hud_ticks", [0, 12, 0], parent="root")
    for i in range(6):
        ang = i * 60
        rad = math.radians(ang)
        cx, cy_h, cz = math.sin(rad) * -32.0, 10.5 + (i % 2) * 3.0, math.cos(rad) * -32.0
        b.add_bone(f"hud_b_{i}", [cx, cy_h, cz], parent="hud_ticks")
        b.add_v_plane(f"hud_{i}_a", f"hud_b_{i}", cx, cy_h, cz, 7.0, 9.5, uv_hud,
                      origin=[cx, cy_h, cz], rotation=[0, ang, 0])
        b.add_v_plane(f"hud_{i}_b", f"hud_b_{i}", cx, cy_h, cz, 7.0, 9.5, uv_hud,
                      origin=[cx, cy_h, cz], rotation=[0, ang + 90, 0])

    # Seamless 1.50s loop (integer rotations: +720 / -360 / +360)
    b.add_anim("tether_loop", 1.50, "loop", {
        "lotus_base": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, 720, 0), "linear")],
            "scale": [(0.0, (1.0, 1.0, 1.0), "catmullrom"), (0.75, (1.10, 1.05, 1.10), "catmullrom"), (1.50, (1.0, 1.0, 1.0), "catmullrom")],
        },
        "tether_links": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, 360, 0), "linear")],
            "scale": [(0.0, (1.15, 1.0, 1.15), "catmullrom"), (0.50, (0.75, 1.0, 0.75), "catmullrom"), (1.00, (1.05, 1.0, 1.05), "catmullrom"), (1.50, (1.15, 1.0, 1.15), "catmullrom")],
        },
        "crescent_ring": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, -360, 0), "linear")],
            "scale": [(0.0, (1.16, 1.0, 1.16), "catmullrom"), (0.50, (0.84, 1.08, 0.84), "catmullrom"), (1.00, (1.04, 0.96, 1.04), "catmullrom"), (1.50, (1.16, 1.0, 1.16), "catmullrom")],
        },
        "hud_ticks": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, 360, 0), "linear")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.75, (0, 2.2, 0), "catmullrom"), (1.50, (0, 0, 0), "catmullrom")],
        },
    })

    # Barrage charge-up (0.60s once — pure ascending pylons + converging beams lock-on cage, crescents hidden!)
    b.add_anim("barrage_charge", 0.60, "once", {
        "lotus_base": {
            "scale": [(0.0, (0.0, 0.0, 0.0), "linear"), (0.60, (0.0, 0.0, 0.0), "linear")],
        },
        "crescent_ring": {
            "scale": [(0.0, (0.0, 0.0, 0.0), "linear"), (0.60, (0.0, 0.0, 0.0), "linear")],
        },
        "tether_links": {
            "scale": [(0.0, (0.72, 1.2, 0.72), "catmullrom"), (0.35, (0.45, 2.2, 0.45), "catmullrom"), (0.60, (0.0, 0.0, 0.0), "linear")],
            "rotation": [(0.0, (24, 45, 24), "catmullrom"), (0.60, (0, 405, 0), "catmullrom")],
            "position": [(0.0, (0, 12.0, 0), "catmullrom"), (0.45, (0, 24.0, 0), "catmullrom"), (0.60, (0, 28.0, 0), "linear")],
        },
        "hud_ticks": {
            "scale": [(0.0, (0.85, 1.45, 0.85), "catmullrom"), (0.35, (0.55, 1.15, 0.55), "catmullrom"), (0.60, (0.0, 0.0, 0.0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.60, (0, 270, 0), "catmullrom")],
            "position": [(0.0, (0, 12.0, 0), "catmullrom"), (0.45, (0, 22.0, 0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 4. nps_vfx_vortex_cross (Skill 3 Cyber Vortex Cross)
# ---------------------------------------------------------------------------
def build_vortex_cross() -> Path:
    b = BbModelBuilder("nps_vfx_vortex_cross", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Cyber-grid center pad with double cyan border & glowing magenta corner nodes (no dead black void!)
    d.rectangle([2, 2, 46, 46], fill=(32, 22, 68, 240), outline=(*CYAN_HI, 255), width=3)
    d.rectangle([8, 8, 40, 40], fill=(44, 28, 92, 235), outline=(*AQUA_SOFT, 235), width=2)
    d.line([(24, 10), (24, 38)], fill=(*CYAN_HI, 220), width=2)
    d.line([(10, 24), (38, 24)], fill=(*CYAN_HI, 220), width=2)
    d.polygon([(24, 16), (32, 24), (24, 32), (16, 24)], fill=(*MAG_HI, 240))
    d.rectangle([22, 22, 26, 26], fill=(*ICE_WHITE, 255))
    # Rail strip (52..76, 2..98) — central cyan beam + dual magenta outer rails
    d.rectangle([52, 2, 76, 98], fill=(28, 22, 54, 110))
    d.rectangle([53, 2, 57, 98], fill=(*MAG_HI, 255))
    d.rectangle([71, 2, 75, 98], fill=(*MAG_HI, 255))
    d.rectangle([61, 2, 67, 98], fill=(*CYAN_HI, 255))
    d.rectangle([63, 2, 65, 98], fill=(*ICE_WHITE, 235))
    # Plasma cone spiral wind streak (80..124, 2..78)
    d.polygon([(102, 4), (122, 42), (112, 76), (92, 76), (82, 42)], fill=(*VIO_MID, 175))
    d.polygon([(102, 8), (116, 40), (108, 72), (96, 72), (88, 40)], fill=(*MAG_HI, 225))
    d.polygon([(102, 10), (108, 36), (104, 62), (100, 62), (96, 36)], fill=(*ICE_WHITE, 250))
    d.line([(86, 46), (118, 46)], fill=(*CYAN_HI, 235), width=2)
    # Nexus burst ring (4..52, 56..104)
    d.ellipse([6, 58, 50, 102], outline=(*CYAN_HI, 235), width=4)
    d.ellipse([12, 64, 44, 96], fill=(*MAG_HI, 185), outline=(*PINK_HI, 255), width=3)
    d.ellipse([21, 73, 35, 87], fill=(*ICE_WHITE, 255))

    uv_pad = [2, 2, 46, 46]
    uv_rail = [52, 2, 76, 98]
    uv_cone = [80, 2, 124, 78]
    uv_burst = [4, 56, 52, 104]

    b.add_bone("root", [0, 1, 0])
    b.add_bone("pad_bone", [0, 1.0, 0], parent="root")
    b.add_h_plane("center_pad", "pad_bone", 0, 1.0, 0, 16.0, 16.0, uv_pad)

    # Radial directions: (name, ux, uz, scale_axis, rot_y)
    # Use uniform horizontal min_scale (0,1,0) so rails stay slim & attached to center_pad (never detached fat stubs!)
    dirs = [
        ("n",  0, -1, (0.0, 1.0, 0.0), 0),
        ("s",  0,  1, (0.0, 1.0, 0.0), 180),
        ("e",  1,  0, (0.0, 1.0, 0.0), 270),
        ("w", -1,  0, (0.0, 1.0, 0.0), 90),
    ]
    for cname, ux, uz, min_scale, ry in dirs:
        rx0, rz0 = ux * 8.0, uz * 8.0
        rcx, rcz = ux * 36.0, uz * 36.0
        rsx, rsz = (9.0, 56.0) if ux == 0 else (56.0, 9.0)
        b.add_bone(f"rail_{cname}", [rx0, 1.04, rz0], parent="root")
        b.add_h_plane(f"rail_{cname}_p", f"rail_{cname}", rcx, 1.04, rcz, rsx, rsz, uv_rail,
                      origin=[rx0, 1.04, rz0])
        if ux != 0:
            el = b.elements[-1]
            for fk in ("up", "down"):
                el["faces"][fk]["rotation"] = 90

        cx, cz = ux * 54.0, uz * 54.0
        b.add_bone(f"cone_{cname}", [cx, 9.0, cz], parent="root")
        b.add_h_plane(f"cone_{cname}_h", f"cone_{cname}", cx, 9.0, cz, 13.0, 22.0, uv_cone,
                      origin=[cx, 9.0, cz], rotation=[0, ry, 0])
        if ux == 0:
            b.add_cube(f"cone_{cname}_v", f"cone_{cname}",
                       [cx - 0.1, 2.5, cz - 11.0], [cx + 0.1, 15.5, cz + 11.0],
                       {"east": uv_cone, "west": uv_cone}, origin=[cx, 9.0, cz])
        else:
            b.add_cube(f"cone_{cname}_v", f"cone_{cname}",
                       [cx - 11.0, 2.5, cz - 0.1], [cx + 11.0, 15.5, cz + 0.1],
                       {"north": uv_cone, "south": uv_cone}, origin=[cx, 9.0, cz])

    # Anchor nexus_burst directly onto the floor hub [0, 1.2, 0] so shrinking stays locked dead-center!
    b.add_bone("nexus_burst", [0, 1.2, 0], parent="root")
    b.add_h_plane("burst_h", "nexus_burst", 0, 1.4, 0, 30.0, 30.0, uv_burst, origin=[0, 1.2, 0])
    b.add_v_plane("burst_v", "nexus_burst", 0, 13.2, 0, 24.0, 24.0, uv_burst, origin=[0, 1.2, 0])
    b.add_v_plane("burst_v2", "nexus_burst", 0, 13.2, 0, 24.0, 24.0, uv_burst, origin=[0, 1.2, 0], rotation=[0, 90, 0])

    tracks: dict[str, Any] = {
        "pad_bone": {
            "scale": [
                (0.0, (0.2, 1.0, 0.2), "catmullrom"),
                (0.15, (1.05, 1.0, 1.05), "catmullrom"),
                (1.15, (1.0, 1.0, 1.0), "catmullrom"),
                (1.35, (0.65, 1.0, 0.65), "linear"),
                (1.50, (0.0, 1.0, 0.0), "linear"),
            ],
        },
        "nexus_burst": {
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (0.80, (0, 0, 0), "linear"),
                (0.95, (1.15, 1.20, 1.15), "catmullrom"),
                (1.25, (1.65, 1.55, 1.65), "catmullrom"),
                (1.45, (0.35, 0.45, 0.35), "linear"),
                (1.50, (0.0, 0.0, 0.0), "linear"),
            ],
            "rotation": [(0.80, (0, 0, 0), "catmullrom"), (1.50, (0, 270, 0), "catmullrom")],
        }
    }
    for i, (cname, ux, uz, min_scale, ry) in enumerate(dirs):
        dly = i * 0.05
        tracks[f"rail_{cname}"] = {
            "scale": [
                (0.0, min_scale, "linear"),
                (snap20(dly + 0.25), (1.0, 1.0, 1.0), "catmullrom"),
                (1.15, (1.0, 1.0, 1.0), "catmullrom"),
                (1.35, (0.55, 1.0, 0.55), "linear"),
                (1.50, min_scale, "linear"),
            ],
            "position": [
                (0.0, (-ux * 6.0, 0, -uz * 6.0), "linear"),
                (snap20(dly + 0.25), (0, 0, 0), "catmullrom"),
                (1.15, (0, 0, 0), "catmullrom"),
                (1.50, (-ux * 7.5, 0, -uz * 7.5), "linear"),
            ],
        }
        in_x, in_z = -ux * 48.0, -uz * 48.0
        spin_rot = (0, 0, 540) if ux == 0 else (540, 0, 0)
        tracks[f"cone_{cname}"] = {
            "position": [
                (0.0, (0, 0, 0), "catmullrom"),
                (0.30, (0, 0, 0), "catmullrom"),
                (0.85, (in_x, 0, in_z), "catmullrom"),
                (0.90, (in_x, 1.5, in_z), "linear"),
            ],
            "rotation": [
                (0.30, (0, 0, 0), "catmullrom"),
                (0.90, spin_rot, "catmullrom"),
            ],
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (0.30, (0.95, 0.95, 0.95), "catmullrom"),
                (0.80, (1.20, 1.20, 1.20), "catmullrom"),
                (0.90, (0.0, 0.0, 0.0), "linear"),
            ],
        }

    b.add_anim("cross_expand", 1.50, "once", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 5. nps_vfx_collapse_domain (Skill 4 System Collapse — Ultimate)
# ---------------------------------------------------------------------------
def build_collapse_domain() -> Path:
    b = BbModelBuilder("nps_vfx_collapse_domain", 256, 256)
    d = ImageDraw.Draw(b.albedo)

    # Outer cyan segmented arc ring (0..128, 0..128)
    cx, cy = 64, 64
    for i in range(8):
        a0 = i * 45 + 6
        a1 = i * 45 + 39
        d.arc([6, 6, 122, 122], start=a0, end=a1, fill=(*CYAN_HI, 255), width=10)
        d.arc([9, 9, 119, 119], start=a0 + 2, end=a1 - 2, fill=(*AQUA_SOFT, 235), width=4)
    # Mid translucent violet disc + inner notched magenta ring (128..256, 0..128)
    mx, my = 192, 64
    d.ellipse([134, 6, 250, 122], fill=(*VIO_HI, 120), outline=(*CYAN_DEEP, 200), width=4)
    d.ellipse([150, 22, 234, 106], fill=(*VIO_DEEP, 155), outline=(*MAG_HI, 240), width=12)
    for i in range(12):
        ang = math.radians(i * 30)
        x0, y0 = mx + math.cos(ang) * 34, my + math.sin(ang) * 34
        x1, y1 = mx + math.cos(ang) * 44, my + math.sin(ang) * 44
        d.line([(x0, y0), (x1, y1)], fill=(*DARK_BG, 240), width=3)
    d.ellipse([172, 44, 212, 84], fill=(*DARK_BG, 230), outline=(*PINK_HI, 255), width=3)

    # Futuristic cyber HUD holo-shield frame (4..120, 136..196) — ZERO horizontal bench slats!
    d.rectangle([8, 140, 116, 192], fill=(*VIO_DEEP, 115))
    # Corner L-brackets in electric cyan
    for (cx0, cy0, sx, sy) in [(6, 138, 1, 1), (118, 138, -1, 1), (6, 194, 1, -1), (118, 194, -1, -1)]:
        d.line([(cx0, cy0), (cx0 + sx * 22, cy0)], fill=(*CYAN_HI, 255), width=4)
        d.line([(cx0, cy0), (cx0, cy0 + sy * 16)], fill=(*CYAN_HI, 255), width=4)
    # Diagonal inner chevron accents
    d.line([(20, 152), (38, 166), (20, 180)], fill=(*AQUA_SOFT, 215), width=4)
    d.line([(104, 152), (86, 166), (104, 180)], fill=(*AQUA_SOFT, 215), width=4)
    # Central vertical glowing prism emblem
    d.polygon([(62, 144), (76, 166), (62, 188), (48, 166)], fill=(*MAG_HI, 215), outline=(*CYAN_HI, 255))
    d.polygon([(62, 152), (69, 166), (62, 180), (55, 166)], fill=(*PINK_HI, 245))
    d.line([(62, 148), (62, 184)], fill=(*ICE_WHITE, 255), width=2)

    # Crystal spire texture (132..172, 136..244) — translucent violet body + sharp cyan/pink edges
    d.polygon([(152, 138), (170, 242), (134, 242)], fill=(*VIO_MID, 185))
    d.line([(152, 138), (170, 242)], fill=(*CYAN_HI, 255), width=3)
    d.line([(152, 138), (134, 242)], fill=(*MAG_HI, 255), width=3)
    d.line([(152, 142), (152, 238)], fill=(*ICE_WHITE, 230), width=2)

    # Vertical lightning beam (180..212, 136..244) with tapered lance top & deep violet edge rim for Day/Snow!
    for by in range(136, 245):
        t_top = min(1.0, max(0.0, (by - 136) / 32.0))
        hw_rim = int(round(16 * (0.20 + 0.80 * t_top)))
        hw_out = max(1, hw_rim - 2)
        hw_mid = max(1, int(round(10 * (0.18 + 0.82 * t_top))))
        hw_core = int(round(3 * (0.35 + 0.65 * t_top)))
        a_rim = int(round(235 * (0.35 + 0.65 * t_top)))
        a_out = int(round(190 * (0.3 + 0.7 * t_top)))
        a_mid = int(round(240 * (0.25 + 0.75 * t_top)))
        a_core = int(round(255 * (0.2 + 0.8 * t_top)))
        d.line([(196 - hw_rim, by), (196 + hw_rim, by)], fill=(*VIO_DEEP, a_rim))
        d.line([(196 - hw_out, by), (196 + hw_out, by)], fill=(*MAG_DEEP, a_out))
        d.line([(196 - hw_mid, by), (196 + hw_mid, by)], fill=(*PINK_HI, a_mid))
        if hw_core > 0:
            d.line([(196 - hw_core, by), (196 + hw_core, by)], fill=(*ICE_WHITE, a_core))

    # Glitch glyph tile (220..250, 136..166)
    d.line([(224, 140), (246, 140), (246, 160)], fill=(*MAG_HI, 255), width=4)
    d.line([(224, 154), (236, 154)], fill=(*CYAN_HI, 255), width=3)

    # Corrupted core cube (220..250, 174..204)
    d.rectangle([220, 174, 250, 204], fill=(*DARK_BG, 250), outline=(*VIO_HI, 255), width=4)
    d.rectangle([228, 182, 242, 196], fill=(*MAG_HI, 255))

    # Expanding horizontal shockwave ring (2..54, 200..252)
    d.ellipse([4, 202, 52, 250], outline=(*CYAN_HI, 235), width=6)
    d.ellipse([8, 206, 48, 246], outline=(*MAG_HI, 240), width=4)
    d.ellipse([12, 210, 44, 242], outline=(*ICE_WHITE, 230), width=2)

    uv_outer = [0, 0, 128, 128]
    uv_mid = [128, 0, 256, 128]
    uv_wave = [4, 136, 120, 196]
    uv_spire = [132, 136, 172, 244]
    uv_beam = [180, 136, 212, 244]
    uv_glyph = [220, 136, 250, 166]
    uv_core = [220, 174, 250, 204]
    uv_shock = [2, 200, 54, 252]

    b.add_bone("root", [0, 0, 0])
    # 3 concentric rings offset strictly on Y (0.02 / 0.05 / 0.08 -> converted cleanly to world u)
    b.add_bone("ring_outer", [0, 0.4, 0], parent="root")
    b.add_h_plane("ring_outer_p", "ring_outer", 0, 0.4, 0, 128.0, 128.0, uv_outer)

    b.add_bone("ring_mid", [0, 0.9, 0], parent="root")
    b.add_h_plane("ring_mid_p", "ring_mid", 0, 0.9, 0, 96.0, 96.0, uv_mid)

    # 20th bone exact (<= 20): expanding cyan-magenta horizontal shockwave ring at overload
    b.add_bone("shockwave", [0, 1.4, 0], parent="root")
    b.add_h_plane("shockwave_p", "shockwave", 0, 1.4, 0, 118.0, 118.0, uv_shock)

    b.add_bone("corrupted_core", [0, 14, 0], parent="root")
    b.add_all_faces_cube("core_cube", "corrupted_core", [-7, 7, -7], [7, 21, 7], uv_core, rotation=[15, 45, 15], origin=[0, 14, 0])

    # 2 orbiting curved cyan hologram wave shields (child bones rooted at each shield)
    b.add_bone("wave_arcs", [0, 14, 0], parent="root")
    for side_i, ang in enumerate((0, 180)):
        rad = math.radians(ang)
        wz = math.cos(rad) * -56.0
        b.add_bone(f"wave_b_{side_i}", [0, 14.0, wz], parent="wave_arcs")
        b.add_h_plane(f"wave_arc_{side_i}_a", f"wave_b_{side_i}", 0, 10.0, wz, 48.0, 18.0, uv_wave,
                      origin=[0, 14.0, wz], rotation=[22, ang, 0])
        b.add_v_plane(f"wave_arc_{side_i}_b", f"wave_b_{side_i}", 0, 18.0, wz, 44.0, 16.0, uv_wave,
                      origin=[0, 14.0, wz], rotation=[-12, ang, 0])

    # 6 Wave-Cascade crystal spires
    for i in range(6):
        ang = i * 60
        rad = 14.0 if i % 2 == 0 else 24.0
        px = math.cos(math.radians(ang)) * rad
        pz = math.sin(math.radians(ang)) * rad
        b.add_bone(f"spire_{i}", [px, 0.8, pz], parent="root")
        b.add_v_plane(f"spire_{i}_a", f"spire_{i}", px, 28.0, pz, 10.0, 54.0, uv_spire,
                      origin=[px, 0.8, pz], rotation=[8 if i % 2 == 0 else -10, ang, 10 if i % 2 == 0 else -8])
        b.add_v_plane(f"spire_{i}_b", f"spire_{i}", px, 28.0, pz, 10.0, 54.0, uv_spire,
                      origin=[px, 0.8, pz], rotation=[8 if i % 2 == 0 else -10, ang + 90, 10 if i % 2 == 0 else -8])

    # Central vertical overload beam (widened to 14u for dramatic Ult silhouette)
    b.add_bone("center_beam", [0, 1.0, 0], parent="root")
    b.add_v_plane("beam_a", "center_beam", 0, 56.0, 0, 14.0, 112.0, uv_beam, origin=[0, 1, 0])
    b.add_v_plane("beam_b", "center_beam", 0, 56.0, 0, 14.0, 112.0, uv_beam, origin=[0, 1, 0], rotation=[0, 90, 0])

    # 4 floating magenta glitch glyphs (keeps total rig at 20 bones exact <= 20)
    b.add_bone("glyphs", [0, 26, 0], parent="root")
    for i in range(4):
        ang = math.radians(i * 90 + 35)
        gx, gy_g, gz = math.cos(ang) * 44.0, 24.0 + (i % 2) * 14.0, math.sin(ang) * 44.0
        b.add_bone(f"glyph_b_{i}", [gx, gy_g, gz], parent="glyphs")
        b.add_v_plane(f"glyph_{i}", f"glyph_b_{i}", gx, gy_g, gz,
                      8.5, 8.5, uv_glyph, origin=[gx, gy_g, gz], rotation=[0, i * 90, 0])

    tracks: dict[str, Any] = {
        "ring_outer": {
            "scale": [
                (0.0, (0.05, 1.0, 0.05), "catmullrom"),
                (0.35, (1.05, 1.0, 1.05), "catmullrom"),
                (2.90, (1.0, 1.0, 1.0), "catmullrom"),
                (3.30, (0.58, 1.0, 0.58), "linear"),
                (3.60, (0.18, 1.0, 0.18), "linear"),
                (3.80, (0.0, 1.0, 0.0), "linear"),
            ],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, 360, 0), "linear")],
        },
        "ring_mid": {
            "scale": [
                (0.0, (0.0, 1.0, 0.0), "linear"),
                (0.45, (1.0, 1.0, 1.0), "catmullrom"),
                (2.85, (1.05, 1.0, 1.05), "catmullrom"),
                (3.20, (0.48, 1.0, 0.48), "linear"),
                (3.45, (0.0, 1.0, 0.0), "linear"),
                (3.80, (0.0, 1.0, 0.0), "linear"),
            ],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, -720, 0), "linear")],
        },
        "shockwave": {
            "scale": [
                (0.0, (0.0, 1.0, 0.0), "linear"),
                (2.15, (0.0, 1.0, 0.0), "linear"),
                (2.25, (0.35, 1.0, 0.35), "catmullrom"),
                (2.55, (1.15, 1.0, 1.15), "catmullrom"),
                (2.80, (1.35, 1.0, 1.35), "catmullrom"),
                (3.15, (0.0, 1.0, 0.0), "linear"),
                (3.80, (0.0, 1.0, 0.0), "linear"),
            ],
            "position": [
                (0.0, (0, 0, 0), "linear"),
                (2.20, (0, 0, 0), "linear"),
                (2.80, (0, 8.0, 0), "catmullrom"),
                (3.15, (0, 14.0, 0), "linear"),
            ],
            "rotation": [(2.20, (0, 0, 0), "linear"), (2.80, (0, 180, 0), "linear")],
        },
        "corrupted_core": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.50, (1.1, 1.1, 1.1), "catmullrom"), (2.30, (1.45, 1.45, 1.45), "catmullrom"), (3.00, (0.2, 0.2, 0.2), "linear"), (3.80, (0, 0, 0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (1.90, (180, 360, 90), "catmullrom"), (3.80, (360, 720, 180), "catmullrom")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (1.80, (0, 12, 0), "catmullrom"), (2.40, (0, 18, 0), "catmullrom"), (3.80, (0, 0, 0), "linear")],
        },
        "wave_arcs": {
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (0.50, (1.0, 1.0, 1.0), "catmullrom"),
                (2.90, (1.0, 1.0, 1.0), "catmullrom"),
                (3.25, (0.48, 0.48, 0.48), "linear"),
                (3.45, (0, 0, 0), "linear"),
                (3.80, (0, 0, 0), "linear"),
            ],
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (1.90, (0, 420, 0), "catmullrom"), (3.80, (0, 840, 0), "catmullrom")],
        },
        "center_beam": {
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (2.15, (0, 0, 0), "linear"),
                (2.30, (1.65, 1.35, 1.65), "catmullrom"),
                (2.60, (1.15, 1.25, 1.15), "catmullrom"),
                (3.10, (0.45, 1.1, 0.45), "linear"),
                (3.50, (0, 0, 0), "linear"),
                (3.80, (0, 0, 0), "linear"),
            ],
        },
        "glyphs": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.80, (1.0, 1.0, 1.0), "catmullrom"), (2.40, (1.35, 1.35, 1.35), "catmullrom"), (3.45, (0.28, 0.28, 0.28), "linear"), (3.60, (0.14, 0.14, 0.14), "linear"), (3.80, (0, 0, 0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, -360, 0), "linear")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (2.30, (0, 6, 0), "catmullrom"), (3.60, (0, 4, 0), "linear"), (3.80, (0, 2, 0), "linear")],
        },
    }
    # Wave Cascade spires firing around t=2.20s -> 2.45s
    for i in range(6):
        st = snap20(2.15 + i * 0.05)
        pk = snap20(st + 0.15)
        tracks[f"spire_{i}"] = {
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (st, (0.1, 0.0, 0.1), "linear"),
                (pk, (1.25, 1.4 + (i % 2) * 0.35, 1.25), "catmullrom"),
                (3.10, (0.85, 0.95, 0.85), "catmullrom"),
                (3.55, (0.15, 0.15, 0.15), "linear"),
                (3.65, (0.0, 0.0, 0.0), "linear"),
            ],
        }

    b.add_anim("collapse_full", 3.80, "once", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 6. nps_vfx_ground_crack (Skill 4 Phase 4 Aftermath)
# ---------------------------------------------------------------------------
def build_ground_crack() -> Path:
    b = BbModelBuilder("nps_vfx_ground_crack", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Branching neon magenta + electric cyan ground lightning cracks radiating from center
    branches = [
        [(64, 64), (56, 48), (62, 34), (50, 16), (46, 6)],
        [(64, 64), (78, 52), (96, 44), (112, 24)],
        [(64, 64), (82, 70), (104, 80), (120, 96)],
        [(64, 64), (66, 84), (58, 102), (62, 120)],
        [(64, 64), (48, 76), (30, 88), (12, 106)],
        [(64, 64), (42, 58), (22, 46), (8, 32)],
        # Secondary forks
        [(56, 48), (44, 38)],
        [(78, 52), (88, 32)],
        [(82, 70), (96, 62)],
        [(48, 76), (40, 98)],
    ]
    cyan_forks = [
        [(64, 64), (60, 42), (48, 28)],
        [(64, 64), (84, 58), (102, 48)],
        [(64, 64), (74, 80), (92, 92)],
        [(64, 64), (46, 70), (26, 68)],
        [(56, 48), (68, 38)],
        [(82, 70), (76, 88)],
        [(42, 58), (32, 38)],
    ]
    for br in branches:
        d.line(br, fill=(*VIO_HI, 175), width=6)
        d.line(br, fill=(*MAG_HI, 245), width=3)
        d.line(br, fill=(*PINK_HI, 255), width=1)
    for cf in cyan_forks:
        d.line(cf, fill=(*CYAN_DEEP, 190), width=4)
        d.line(cf, fill=(*CYAN_HI, 255), width=2)
        d.line(cf, fill=(*ICE_WHITE, 230), width=1)
    # Outer cyan diamond spark nodes at crack tips (energy sparks, NOT chunky PCB squares)
    for gx, gy in [(46, 6), (112, 24), (120, 96), (62, 120), (12, 106), (8, 32), (102, 48), (26, 68)]:
        d.polygon([(gx, gy - 4), (gx + 4, gy), (gx, gy + 4), (gx - 4, gy)], fill=(*CYAN_HI, 245))
        d.rectangle([gx - 1, gy - 1, gx + 1, gy + 1], fill=(*ICE_WHITE, 255))
    # Dual cyan-magenta core ring
    d.ellipse([48, 48, 80, 80], outline=(*CYAN_HI, 245), width=3)
    d.ellipse([54, 54, 74, 74], fill=(*VIO_DEEP, 210), outline=(*MAG_HI, 255), width=3)
    d.ellipse([60, 60, 68, 68], fill=(*ICE_WHITE, 255))

    uv_crack = [0, 0, 128, 128]
    uv_spark = [50, 50, 78, 78]
    b.add_bone("root", [0, 0.5, 0])
    b.add_bone("crack_plane", [0, 0.5, 0], parent="root")
    b.add_h_plane("crack_mesh", "crack_plane", 0, 0.5, 0, 112.0, 112.0, uv_crack)

    b.add_bone("sparks", [0, 4, 0], parent="root")
    for i in range(4):
        ang = math.radians(i * 90 + 30)
        sx, sz = math.cos(ang) * 28, math.sin(ang) * 28
        b.add_bone(f"spark_b_{i}", [sx, 6.0, sz], parent="sparks")
        b.add_v_plane(f"spark_{i}", f"spark_b_{i}", sx, 6.0, sz, 4.0, 9.0, uv_spark, origin=[sx, 6.0, sz])

    b.add_anim("crack_fade", 1.20, "once", {
        "crack_plane": {
            "scale": [(0.0, (0.2, 1.0, 0.2), "catmullrom"), (0.15, (1.05, 1.0, 1.05), "catmullrom"), (0.85, (1.0, 1.0, 1.0), "catmullrom"), (1.20, (0.0, 1.0, 0.0), "catmullrom")],
        },
        "sparks": {
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.90, (0, 18, 0), "catmullrom"), (1.20, (0, 24, 0), "catmullrom")],
            "scale": [(0.0, (0.4, 0.4, 0.4), "catmullrom"), (0.20, (1.2, 1.5, 1.2), "catmullrom"), (1.20, (0.0, 0.0, 0.0), "catmullrom")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 7. nps_vfx_updraft_vortex (Skill 5 Plasma Updraft Phase 1)
# ---------------------------------------------------------------------------
def build_updraft_vortex() -> Path:
    b = BbModelBuilder("nps_vfx_updraft_vortex", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Dedicated tight cyan-violet cyclone ground ring (4..54, 4..54) — distinct from Tether lotus!
    d.ellipse([6, 6, 52, 52], outline=(*CYAN_HI, 235), width=6)
    d.ellipse([11, 11, 47, 47], outline=(*VIO_HI, 225), width=5)
    d.ellipse([17, 17, 41, 41], outline=(*MAG_HI, 210), width=3)
    # Turbine notch gaps for dynamic updraft spin readability
    for i in range(4):
        ang = math.radians(i * 90 + 20)
        x0, y0 = 29 + math.cos(ang) * 12, 29 + math.sin(ang) * 12
        x1, y1 = 29 + math.cos(ang) * 26, 29 + math.sin(ang) * 26
        d.line([(x0, y0), (x1, y1)], fill=(0, 0, 0, 0), width=4)
    # Spiral violet ribbon ring (56..124, 4..72)
    d.ellipse([58, 6, 122, 70], outline=(*VIO_HI, 215), width=9)
    d.ellipse([61, 9, 119, 67], outline=(*MAG_HI, 240), width=4)
    d.arc([64, 12, 116, 64], start=30, end=210, fill=(*CYAN_HI, 235), width=3)
    # Cut gaps to give swirling ribbon feel
    d.line([(56, 38), (74, 38)], fill=(0, 0, 0, 0), width=10)
    d.line([(106, 38), (124, 38)], fill=(0, 0, 0, 0), width=10)
    # Wind shear crescent (4..80, 82..116)
    d.arc([6, 82, 78, 140], start=195, end=345, fill=(*CYAN_HI, 215), width=10)
    d.arc([10, 86, 74, 136], start=210, end=330, fill=(*ICE_WHITE, 235), width=3)

    uv_ground = [4, 4, 54, 54]
    uv_ring = [56, 4, 124, 72]
    uv_shear = [4, 82, 80, 116]

    b.add_bone("root", [0, 1, 0])
    b.add_bone("ground_ring", [0, 1.2, 0], parent="root")
    b.add_h_plane("ground_ring_base", "ground_ring", 0, 1.2, 0, 30.0, 30.0, uv_ground, origin=[0, 1.2, 0])
    b.add_h_plane("ground_ring_inner", "ground_ring", 0, 2.2, 0, 22.0, 22.0, uv_ring, origin=[0, 2.2, 0], rotation=[0, 45, 0])

    # 6 tightly stacked spiral ribbon rings starting flush at y=2.8u (zero gap above ground_ring!)
    for i in range(6):
        ry = 2.8 + i * 6.2
        sz = 18.0 + i * 5.0
        b.add_bone(f"ring_{i}", [0, ry, 0], parent="root")
        b.add_h_plane(f"ring_{i}_p", f"ring_{i}", 0, ry, 0, sz, sz, uv_ring,
                      origin=[0, ry, 0], rotation=[8 * (1 if i % 2 == 0 else -1), i * 35, 5])

    # 2 tall sweeping diagonal wind ribbons wrapping vertically around the rings (unmistakable tornado!)
    b.add_bone("shear", [0, 20, 0], parent="root")
    b.add_bone("shear_ba", [0, 20, -18], parent="shear")
    b.add_v_plane("shear_a", "shear_ba", 0, 20, -18, 16.0, 38.0, uv_shear, origin=[0, 20, -18], rotation=[0, 0, 28])
    b.add_bone("shear_bb", [0, 20, 18], parent="shear")
    b.add_v_plane("shear_b", "shear_bb", 0, 20, 18, 16.0, 38.0, uv_shear, origin=[0, 20, 18], rotation=[0, 180, -28])

    tracks: dict[str, Any] = {
        "ground_ring": {
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (1.40, (0, -720, 0), "catmullrom")],
            "scale": [(0.0, (0.20, 1.0, 0.20), "catmullrom"), (0.15, (1.15, 1.0, 1.15), "catmullrom"), (1.05, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0.0, 1.0, 0.0), "linear")],
        },
        "shear": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, -720, 0), "linear")],
            "position": [(0.0, (0, -6, 0), "catmullrom"), (0.90, (0, 10, 0), "catmullrom"), (1.40, (0, 18, 0), "linear")],
            "scale": [(0.0, (0.25, 0.35, 0.25), "linear"), (0.20, (1.1, 1.05, 1.1), "catmullrom"), (1.10, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0.0, 0.0, 0.0), "linear")],
        },
    }
    for i in range(6):
        st = snap20(i * 0.05)
        tracks[f"ring_{i}"] = {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, 720 * (1 if i % 2 == 0 else -1), 0), "linear")],
            "position": [(st, (0, -4, 0), "catmullrom"), (snap20(st + 0.55), (0, 12, 0), "catmullrom"), (1.40, (0, 22, 0), "catmullrom")],
            "scale": [(0.0, (0, 0, 0), "catmullrom"), (snap20(st + 0.15), (1.1, 1.0, 1.1), "catmullrom"), (1.15, (0.95, 1.0, 0.95), "catmullrom"), (1.40, (0, 0, 0), "catmullrom")],
        }
    b.add_anim("updraft_rise", 1.40, "once", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 8. nps_vfx_plasma_wings (Skill 5 Plasma Updraft Phase 2)
# ---------------------------------------------------------------------------
def build_plasma_wings() -> Path:
    b = BbModelBuilder("nps_vfx_plasma_wings", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Feather segment 1: root (white-cyan) (4..56, 4..56)
    d.polygon([(4, 24), (24, 6), (54, 14), (48, 38), (22, 52), (4, 42)], fill=(*CYAN_HI, 230))
    d.polygon([(8, 26), (26, 12), (48, 18), (42, 34), (22, 44)], fill=(*AQUA_SOFT, 245))
    d.line([(8, 28), (42, 20)], fill=(*ICE_WHITE, 255), width=3)
    # Feather segment 2: mid (cyan -> violet -> magenta) (64..122, 4..62)
    d.polygon([(66, 20), (118, 6), (112, 32), (120, 44), (92, 52), (72, 60), (66, 42)], fill=(*VIO_HI, 230))
    d.polygon([(70, 22), (112, 12), (104, 30), (88, 44), (72, 48)], fill=(*MAG_HI, 240))
    d.line([(68, 24), (108, 14)], fill=(*CYAN_HI, 255), width=3)
    # Feather segment 3: tip plume (sleek swept dual-feather cyber blade matching root/mid style)
    d.polygon([(6, 86), (116, 72), (102, 92), (76, 106), (38, 114), (8, 102)], fill=(*VIO_HI, 225))
    d.polygon([(8, 88), (110, 75), (92, 92), (66, 102), (24, 104)], fill=(*MAG_HI, 245))
    d.polygon([(14, 90), (96, 79), (74, 93), (34, 99)], fill=(*PINK_HI, 250))
    d.line([(8, 88), (108, 76)], fill=(*CYAN_HI, 235), width=2)
    d.line([(10, 91), (84, 82)], fill=(*ICE_WHITE, 240), width=2)

    uv_root = [4, 4, 56, 56]
    uv_mid = [64, 4, 122, 62]
    uv_tip = [4, 70, 118, 124]

    b.add_bone("back_anchor", [0, 20, 4])
    for side_name, sgn in (("left", -1), ("right", 1)):
        # Flip UV horizontally for left wing
        u_r = uv_root if sgn > 0 else [uv_root[2], uv_root[1], uv_root[0], uv_root[3]]
        u_m = uv_mid if sgn > 0 else [uv_mid[2], uv_mid[1], uv_mid[0], uv_mid[3]]
        u_t = uv_tip if sgn > 0 else [uv_tip[2], uv_tip[1], uv_tip[0], uv_tip[3]]

        b.add_bone(f"wing_{side_name}_base", [sgn * 2.0, 22.0, 4.5], parent="back_anchor")
        b.add_v_plane(f"w_{side_name}_b1", f"wing_{side_name}_base", sgn * 8.0, 22.0, 5.2, 13.0, 11.0, u_r,
                      origin=[sgn * 2.0, 22.0, 4.5], rotation=[0, sgn * -16, sgn * 10])
        b.add_v_plane(f"w_{side_name}_b2", f"wing_{side_name}_base", sgn * 7.5, 19.0, 5.8, 11.0, 8.0, u_r,
                      origin=[sgn * 2.0, 22.0, 4.5], rotation=[8, sgn * -24, sgn * -6])

        b.add_bone(f"wing_{side_name}_mid", [sgn * 13.0, 24.0, 7.2], parent=f"wing_{side_name}_base")
        b.add_v_plane(f"w_{side_name}_m1", f"wing_{side_name}_mid", sgn * 21.0, 25.5, 9.0, 18.0, 15.0, u_m,
                      origin=[sgn * 13.0, 24.0, 7.2], rotation=[0, sgn * -18, sgn * 12])
        b.add_v_plane(f"w_{side_name}_m2", f"wing_{side_name}_mid", sgn * 19.5, 20.5, 9.4, 15.0, 11.0, u_m,
                      origin=[sgn * 13.0, 24.0, 7.2], rotation=[6, sgn * -26, sgn * -8])

        b.add_bone(f"wing_{side_name}_tip", [sgn * 28.0, 27.0, 11.2], parent=f"wing_{side_name}_mid")
        b.add_v_plane(f"w_{side_name}_t1", f"wing_{side_name}_tip", sgn * 38.0, 30.0, 14.0, 24.0, 16.0, u_t,
                      origin=[sgn * 28.0, 27.0, 11.2], rotation=[0, sgn * -22, sgn * 18])

    # Seamless 1.00s glide flap loop using periodic cosine wave sampled on 20 TPS grid (0.10s steps)
    # Follow-through phase delay: base=0.00s, mid=0.15s, tip=0.25s; t=1.00 matches t=0.00 exactly
    sample_times = [round(i * 0.10, 2) for i in range(11)]  # 0.00 .. 1.00
    tracks: dict[str, Any] = {}
    for side_name, sgn in (("left", -1), ("right", 1)):
        for seg, phase, yaw_amp, roll_amp in (
            ("base", 0.00, 12.0, 6.0),
            ("mid",  0.15, 16.0, 8.0),
            ("tip",  0.25, 20.0, 10.0),
        ):
            frames = []
            for t in sample_times:
                w = math.cos(2.0 * math.pi * (t - phase))
                frames.append((t, (0, round(sgn * yaw_amp * w, 2), round(sgn * roll_amp * w, 2)), "catmullrom"))
            # Enforce exact bitwise equality at loop seam t=1.00 == t=0.00
            frames[-1] = (1.00, frames[0][1], "catmullrom")
            tracks[f"wing_{side_name}_{seg}"] = {"rotation": frames}
    b.add_anim("wings_glide", 1.00, "loop", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 9. nps_vfx_orbiter (Skill 6 Glitch Counter idle orbiting sentinel)
# ---------------------------------------------------------------------------
def build_orbiter() -> Path:
    b = BbModelBuilder("nps_vfx_orbiter", 64, 64)
    d = ImageDraw.Draw(b.albedo)
    # Sleek diamond-prism drone face (4..28, 4..28) — NOT concentric circles
    d.polygon([(16, 4), (28, 16), (16, 28), (4, 16)], fill=(*VIO_DEEP, 245), outline=(*CYAN_HI, 255))
    d.line([(16, 4), (28, 16), (16, 28), (4, 16), (16, 4)], fill=(*CYAN_HI, 255), width=2)
    d.polygon([(16, 9), (23, 16), (16, 23), (9, 16)], fill=(*MAG_HI, 245))
    d.rectangle([15, 15, 17, 17], fill=(*ICE_WHITE, 255))
    # Corner micro-bevel cyan ticks
    for px, py in ((6, 6), (26, 6), (6, 26), (26, 26)):
        d.rectangle([px - 1, py - 1, px + 1, py + 1], fill=(*CYAN_DEEP, 210))

    # Crisp cyan orbital halo ring (32..60, 4..32)
    d.ellipse([34, 6, 58, 30], outline=(*CYAN_HI, 235), width=3)
    d.arc([37, 9, 55, 27], start=20, end=155, fill=(*MAG_HI, 230), width=2)
    d.arc([37, 9, 55, 27], start=200, end=335, fill=(*ICE_WHITE, 220), width=2)

    # Swept cyan -> violet -> magenta comet wake (4..60, 34..58)
    d.polygon([(58, 46), (24, 36), (6, 46), (24, 56)], fill=(*VIO_HI, 155))
    d.polygon([(56, 46), (36, 40), (14, 46), (36, 52)], fill=(*MAG_HI, 225))
    d.polygon([(58, 46), (42, 41), (32, 46), (42, 51)], fill=(*CYAN_HI, 235))
    d.line([(16, 46), (54, 46)], fill=(*ICE_WHITE, 240), width=2)

    uv_orb = [4, 4, 28, 28]
    uv_halo = [32, 4, 60, 32]
    uv_tail = [4, 34, 60, 58]

    b.add_bone("root", [0, 8, 0])
    # Rotated diamond crystal-prism core
    b.add_all_faces_cube("orb_core", "root", [-2.0, 6.0, -2.0], [2.0, 10.0, 2.0], uv_orb,
                         origin=[0, 8, 0], rotation=[0, 45, 45])
    # Thin cyan orbital halo plane encircling prism core
    b.add_cube("orb_halo", "root", [-3.4, 7.95, -3.4], [3.4, 8.05, 3.4],
               {"up": uv_halo, "down": uv_halo}, origin=[0, 8, 0], rotation=[18, 0, 0])
    # Clean axis-aligned crossed comet tail attached directly behind prism (+Z from 2.0 to 15.0)
    b.add_cube("tail_h", "root", [-2.1, 7.92, 2.0], [2.1, 8.08, 15.0],
               {"up": uv_tail, "down": uv_tail}, origin=[0, 8, 0])
    b.add_cube("tail_v", "root", [-0.08, 5.9, 2.0], [0.08, 10.1, 15.0],
               {"east": uv_tail, "west": uv_tail}, origin=[0, 8, 0])

    b.add_anim("orbiter_spin", 1.00, "loop", {
        "root": {
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.50, (0, 2.5, 0), "catmullrom"), (1.00, (0, 0, 0), "catmullrom")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.00, (0, 360, 0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 10. nps_vfx_glitch_spikes (Skill 6 Glitch Counter burst)
# ---------------------------------------------------------------------------
def build_glitch_spikes() -> Path:
    b = BbModelBuilder("nps_vfx_glitch_spikes", 256, 128)
    d = ImageDraw.Draw(b.albedo)
    # Brighter translucent cyber-violet polygonal spike with razor-bright neon magenta/cyan/white edges
    d.polygon([(64, 4), (96, 118), (32, 118)], fill=(*VIO_MID, 205))
    d.polygon([(64, 14), (88, 114), (40, 114)], fill=(*VIO_HI, 215))
    d.polygon([(64, 28), (76, 112), (52, 112)], fill=(*CYAN_DEEP, 180))
    d.line([(64, 4), (96, 118)], fill=(*MAG_HI, 255), width=4)
    d.line([(64, 4), (32, 118)], fill=(*PINK_HI, 255), width=4)
    d.line([(64, 6), (64, 114)], fill=(*CYAN_HI, 255), width=3)
    d.line([(64, 8), (64, 102)], fill=(*ICE_WHITE, 240), width=1)
    d.line([(32, 118), (96, 118)], fill=(*CYAN_HI, 235), width=4)

    # Fractured cyan-magenta ground glitch anchor ring (132..252, 4..124)
    for i in range(6):
        a0 = i * 60 + 8
        a1 = i * 60 + 50
        d.arc([136, 8, 248, 120], start=a0, end=a1, fill=(*CYAN_HI, 235), width=6)
        d.arc([144, 16, 240, 112], start=a0 + 4, end=a1 - 4, fill=(*MAG_HI, 230), width=4)
    d.ellipse([162, 34, 222, 94], outline=(*PINK_HI, 220), width=3)

    uv_spike = [28, 2, 100, 120]
    uv_ring = [132, 4, 252, 124]
    b.add_bone("root", [0, 0, 0])
    # Ground anchor ring visible from tk 01..tk 10 so true growth & collapse read unmistakably
    b.add_bone("base_ring", [0, 0.6, 0], parent="root")
    b.add_h_plane("base_ring_p", "base_ring", 0, 0.6, 0, 38.0, 38.0, uv_ring, origin=[0, 0.6, 0])

    # 7 asymmetric sharp polygonal spikes bursting outward at crisp angles (9 bones total <= 20)
    specs = [
        ("s0", (18, 0, -24),  (5.5, 34.0),  [0, 10, 0]),
        ("s1", (-16, 0, 22),  (6.0, 38.0),  [0, 140, 0]),
        ("s2", (28, 0, 18),   (4.8, 30.0),  [0, 75, 0]),
        ("s3", (-24, 0, -16), (5.2, 32.0),  [0, -55, 0]),
        ("s4", (8, 0, 30),    (4.6, 26.0),  [0, 195, 0]),
        ("s5", (-8, 0, -28),  (4.4, 24.0),  [0, -15, 0]),
        ("s6", (0, 0, 0),     (6.5, 42.0),  [0, 45, 0]),
    ]
    tracks: dict[str, Any] = {
        "base_ring": {
            "scale": [
                (0.0, (0.35, 1.0, 0.35), "linear"),
                (0.05, (0.95, 1.0, 0.95), "catmullrom"),
                (0.20, (1.15, 1.0, 1.15), "catmullrom"),
                (0.50, (0.78, 1.0, 0.78), "linear"),
                (0.60, (0.0, 1.0, 0.0), "linear"),
            ],
            "rotation": [(0.0, (0, 0, 0), "linear"), (0.60, (0, 240, 0), "linear")],
        },
    }
    for i, (sn, rot, (sw, sh), yaw) in enumerate(specs):
        b.add_bone(sn, [0, 2.0, 0], parent="root", rotation=list(rot))
        b.add_v_plane(f"{sn}_a", sn, 0, sh * 0.5, 0, sw, sh, uv_spike, origin=[0, 2.0, 0], rotation=[0, yaw[1], 0])
        b.add_v_plane(f"{sn}_b", sn, 0, sh * 0.5, 0, sw, sh, uv_spike, origin=[0, 2.0, 0], rotation=[0, yaw[1] + 90, 0])
        is_center = (sn == "s6")
        # 3-phase timing: tk 01 anticipation (low emergence), tk 04 staggered impact peak, tk 10 crumbling collapse!
        tk1_sc = (0.70, 0.35, 0.70) if is_center else (0.50, 0.15, 0.50)
        pk_t = 0.15 if is_center else snap20(0.15 + (i % 2) * 0.05)
        pk_sc = (1.28, 1.38, 1.28) if is_center else (1.18, 1.25 + (i % 3) * 0.06, 1.18)
        tk10_sc = (0.35, 0.18, 0.35) if is_center else (0.45, 0.32, 0.45)
        tracks[sn] = {
            "scale": [
                (0.0, (0.0, 0.0, 0.0), "linear"),
                (0.05, tk1_sc, "catmullrom"),
                (pk_t, pk_sc, "catmullrom"),
                (0.35, (0.92, 0.80, 0.92) if is_center else (1.05, 0.95, 1.05), "catmullrom"),
                (0.50, tk10_sc, "linear"),
                (0.60, (0.0, 0.0, 0.0), "linear"),
            ],
            "rotation": [
                (0.0, (0, 0, 0), "linear"),
                (0.20, (0, 0, 0), "catmullrom"),
                (0.50, (0, 0, 0) if is_center else (12 if i % 2 == 0 else -12, 0, -10 if i % 2 == 0 else 10), "linear"),
            ],
        }
    b.add_anim("counter_burst", 0.60, "once", tracks)
    return b.save()


def main() -> None:
    print("=== Building 10 Neo Prism Shuriken BetterModel VFX ===")
    builders = [
        build_shuriken_proj,
        build_x_slash,
        build_lotus_tether,
        build_vortex_cross,
        build_collapse_domain,
        build_ground_crack,
        build_updraft_vortex,
        build_plasma_wings,
        build_orbiter,
        build_glitch_spikes,
    ]
    for fn in builders:
        fn()
    print("=== Done ===")


if __name__ == "__main__":
    main()
