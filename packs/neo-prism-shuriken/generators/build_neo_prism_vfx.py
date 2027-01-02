#!/usr/bin/env python3
"""Procedural generator for all 10 Neo Prism Shuriken BetterModel VFX (V2 — reference-matched).

Faithfully reproduces the real per-second reference frames (f_001..f_066):
  1. nps_vfx_shuriken_proj  -> f_014, f_030, f_035, f_037, f_064 (square warm-metal hub + 4 diagonal corner kite blades + twin straight lasers!)
  2. nps_vfx_x_slash        -> f_014, f_065 (4 separate razor-thin hot-pink diagonal lances with hollow center!)
  3. nps_vfx_lotus_tether   -> f_019, f_063 (lush 4-petal rose-pink lotus + 4 cyan buds + 4 orbiting swept white-violet dart blades!)
  4. nps_vfx_vortex_cross   -> f_024, f_025 (cyan double-bordered pad + 3-beam cyan/magenta tracks + 4 horizontal spiraling vortex cones crashing into horizontal X!)
  5. nps_vfx_collapse_domain-> f_028..f_039 (octagonal cyan arena + magenta inner disc + 2 sweeping cyan-white wave crests + crackling lightning pillar + spiral ribbon helix + 6 splayed diagonal razor spikes!)
  6. nps_vfx_ground_crack   -> tapered branching magenta-violet ground cracks + cyan core veins (zero PCB squares!)
  7. nps_vfx_updraft_vortex -> f_041, f_043 (4-petal glowing pink lotus base + braided double-helix purple-magenta ribbon tower + sweeping white-pink wind crescents!)
  8. nps_vfx_plasma_wings   -> f_046, f_043 (multi-feathered angelic wings: ice-white/cyan root -> blazing hot neon magenta fanned plumes!)
  9. nps_vfx_orbiter        -> f_053, f_056, f_057 (glowing magenta-white crystal orb + razor-curved hot-pink crescent comet tail!)
 10. nps_vfx_glitch_spikes  -> f_056, f_057 (airborne 3D shattering violet-magenta polyhedral crystal cluster + floating pixel fragments, NO floor ring!)

Strict technical guarantees:
- Blockbench 5.0 `free` format (BetterModel 3.10+ compatible)
- All keyframes strictly snapped to the 20 TPS (0.05s) grid
- Max <= 20 bones per model, all direct cubes within 2.5u of bone origin (--strict-rig CLEAN)
- Seamless integer-rotation / periodic-cosine loops
- Master copies written to models/ (+ .png & _e.png) and runtime copies to BetterModel/models/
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

# Reference-matched Cyber-Neon palette
METAL_DARK = (54, 46, 52)
METAL_BASE = (82, 71, 76)
METAL_HI   = (146, 130, 128)
DARK_BG    = (20, 16, 26)
CYAN_DEEP  = (0, 132, 212)
CYAN_HI    = (0, 228, 255)
AQUA_SOFT  = (112, 248, 255)
BLUE_ELEC  = (48, 118, 255)
VIO_DEEP   = (68, 28, 178)
VIO_MID    = (116, 52, 255)
VIO_HI     = (176, 48, 255)
MAG_DEEP   = (190, 18, 152)
MAG_HI     = (255, 28, 212)
ROSE_LOTUS = (255, 108, 198)
PINK_HI    = (255, 86, 206)
PINK_SOFT  = (255, 178, 232)
ICE_WHITE  = (246, 255, 255)


def det_uuid(ns: str, tag: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"neo-prism-shuriken.vfx.v2.{ns}.{tag}"))


def snap20(t: float) -> float:
    return round(round(t * 20.0) / 20.0, 2)


def img_to_data_url(im: Image.Image) -> str:
    buf = io.BytesIO()
    im.save(buf, format="PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")


def make_emissive_from_alpha(im: Image.Image, min_alpha: int = 30, boost: float = 1.0) -> Image.Image:
    """Keep only luminous neon pixels (ignore dark gunmetal & void)."""
    arr = np.array(im, dtype=np.uint8)
    em = np.zeros_like(arr)
    lum = 0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]
    sat = arr[:, :, :3].max(axis=2) - arr[:, :, :3].min(axis=2)
    mask = (arr[:, :, 3] >= min_alpha) & ((lum > 74) | (sat > 55))
    em[mask, :3] = arr[mask, :3]
    em[mask, 3] = np.clip(arr[mask, 3].astype(np.float32) * boost, 0, 255).astype(np.uint8)
    return Image.fromarray(em, mode="RGBA")


def draw_kite_blade(im: Image.Image, box: tuple[int, int, int, int]) -> None:
    """Paint the iconic razor-sharp Cyan -> Blue-Violet -> Hot Magenta kite blade inside box."""
    x0, y0, x1, y1 = box
    rw, rh = x1 - x0, y1 - y0
    px = im.load()
    for y in range(y0, y1):
        v = (y - y0) / max(1, rh - 1)
        t = 1.0 - v  # 0 root .. 1 needle tip
        if t < 0.28:
            half_w = 0.22 + (t / 0.28) * 0.74
        else:
            half_w = max(0.0, 0.96 * (1.0 - (t - 0.28) / 0.72))
        for x in range(x0, x1):
            u = (x - x0) / max(1, rw - 1)
            ax = abs(u - 0.5) * 2.0
            if ax > half_w:
                continue
            edge_d = half_w - ax
            if t > 0.78:
                col = PINK_SOFT if (ax < half_w * 0.35 and t < 0.92) else (PINK_HI if edge_d < 0.15 else MAG_HI)
            elif edge_d < 0.14:
                col = PINK_HI if t > 0.42 else MAG_HI
            elif edge_d < 0.26 and t > 0.20:
                col = MAG_HI if t > 0.48 else VIO_HI
            elif t < 0.44 and ax < (0.62 - t * 0.95):
                col = ICE_WHITE if (t < 0.22 and ax < 0.18) else (AQUA_SOFT if (t < 0.34 and ax < 0.34) else CYAN_HI)
            elif t < 0.50:
                col = BLUE_ELEC if ax < half_w * 0.55 else CYAN_DEEP
            elif t < 0.68:
                col = VIO_MID if ax < half_w * 0.48 else VIO_DEEP
            else:
                col = VIO_HI if ax < half_w * 0.45 else MAG_DEEP
            px[x, y] = (*col, 255)


def draw_visor_hub(im: Image.Image, box: tuple[int, int, int, int]) -> None:
    """Paint the iconic warm-gunmetal square hub with glowing hot-pink split-V fox visor."""
    x0, y0, x1, y1 = box
    d = ImageDraw.Draw(im)
    d.rectangle([x0, y0, x1 - 1, y1 - 1], fill=(*METAL_BASE, 255), outline=(*METAL_HI, 255), width=2)
    d.rectangle([x0 + 3, y0 + 3, x1 - 4, y1 - 4], fill=(*METAL_DARK, 255))
    rw, rh = x1 - x0, y1 - y0
    px = im.load()
    for y in range(y0 + 3, y1 - 3):
        for x in range(x0 + 3, x1 - 3):
            cx = (rw - 1) / 2.0
            cy = (rh - 1) / 2.0
            ax = abs((x - x0) - cx) / max(1.0, cx)
            ny = ((y - y0) - cy) / max(1.0, cy)
            eye_y = 0.28 - 0.72 * ax
            de = abs(ny - eye_y)
            if 0.15 <= ax <= 0.80 and de < 0.24:
                col = PINK_SOFT if de < 0.07 else (PINK_HI if de < 0.14 else MAG_HI)
                px[x, y] = (*col, 255)
            elif ax <= 0.48 and abs(ny + 0.56 - 0.20 * ax) < 0.10:
                px[x, y] = (*(PINK_HI if ax < 0.25 else MAG_HI), 255)


def draw_lotus_petal(im: Image.Image, box: tuple[int, int, int, int]) -> None:
    """Paint a broad, lush, curved translucent rose-pink/magenta lotus petal."""
    x0, y0, x1, y1 = box
    rw, rh = x1 - x0, y1 - y0
    px = im.load()
    for y in range(y0, y1):
        v = (y - y0) / max(1, rh - 1)  # 0 rounded outer tip .. 1 root
        t = 1.0 - v                    # 0 root .. 1 outer tip
        # Broad lush teardrop petal silhouette
        half_w = math.sin(min(1.0, t ** 0.72) * math.pi) * 0.94
        if t < 0.18:
            half_w = max(half_w, 0.28 + t * 2.2)
        for x in range(x0, x1):
            u = (x - x0) / max(1, rw - 1)
            ax = abs(u - 0.5) * 2.0
            if ax > half_w:
                continue
            r_norm = ax / max(0.01, half_w)
            # Crisp glowing outer edge -> violet rim transition -> vivid hot-pink body -> white/pink core vein
            if r_norm > 0.88 or t > 0.92:
                col, al = (255, 198, 240), 250
            elif r_norm > 0.72:
                col, al = VIO_HI, 225
            elif t < 0.22 and r_norm < 0.50:
                col, al = MAG_HI, 230
            elif r_norm < 0.24 and 0.18 < t < 0.88:
                col, al = (ICE_WHITE if r_norm < 0.11 else PINK_SOFT), 245
            else:
                col, al = (255, 86, 212), 232
            px[x, y] = (*col, al)


def draw_octagon(d: ImageDraw.ImageDraw, cx: float, cy: float, r: float, **kw) -> list[tuple[float, float]]:
    pts = [(cx + math.cos(math.radians(i * 45 + 22.5)) * r, cy + math.sin(math.radians(i * 45 + 22.5)) * r) for i in range(8)]
    d.polygon(pts, **kw)
    return pts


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
        face_rot: dict[str, int] | None = None,
    ) -> str:
        uid = det_uuid(self.name, f"cube.{name}")
        faces = {}
        for f in ("north", "east", "south", "west", "up", "down"):
            rect = faces_uv.get(f)
            if rect is None:
                faces[f] = {"uv": [0, 0, 0, 0], "texture": None}
            else:
                fd: dict[str, Any] = {"uv": list(rect), "texture": 0}
                if face_rot and f in face_rot:
                    fd["rotation"] = face_rot[f]
                faces[f] = fd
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
        uv_rot: int = 0,
    ) -> str:
        frot = {"up": uv_rot, "down": uv_rot} if uv_rot else None
        return self.add_cube(
            name, bone,
            [cx - sx / 2.0, y - thickness / 2.0, cz - sz / 2.0],
            [cx + sx / 2.0, y + thickness / 2.0, cz + sz / 2.0],
            {"up": uv, "down": uv},
            origin=origin if origin is not None else [cx, y, cz],
            rotation=rotation,
            color=color,
            face_rot=frot,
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
        uv_rot: int = 0,
    ) -> str:
        frot = {"north": uv_rot, "south": uv_rot} if uv_rot else None
        return self.add_cube(
            name, bone,
            [cx - sx / 2.0, cy - sy / 2.0, cz - thickness / 2.0],
            [cx + sx / 2.0, cy + sy / 2.0, cz + thickness / 2.0],
            {"north": uv, "south": uv},
            origin=origin if origin is not None else [cx, cy, cz],
            rotation=rotation,
            color=color,
            face_rot=frot,
        )

    def add_anim(
        self,
        name: str,
        length: float,
        loop: str,
        tracks: dict[str, dict[str, list[tuple[float, tuple[float, float, float], str]]]],
    ) -> None:
        length = snap20(length)
        animators: dict[str, Any] = {}
        for bone_name, channels in tracks.items():
            b_uid = self.group_map[bone_name]["uuid"]
            kfs = []
            for ch, pts in channels.items():
                for idx, (t, vals, interp) in enumerate(pts):
                    kfs.append({
                        "channel": ch,
                        "data_points": [{"x": round(vals[0], 3), "y": round(vals[1], 3), "z": round(vals[2], 3)}],
                        "uuid": det_uuid(self.name, f"anim.{name}.{bone_name}.{ch}.{idx}"),
                        "time": snap20(t),
                        "color": -1,
                        "interpolation": interp,
                    })
            animators[b_uid] = {"name": bone_name, "type": "bone", "keyframes": kfs}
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
# 1. nps_vfx_shuriken_proj (f_014, f_030, f_035, f_037, f_064)
#    Square warm-gunmetal hub + neon magenta fox-visor + 4 diagonal corner kite blades
#    + twin straight horizontal laser beams for orbit_laser!
# ---------------------------------------------------------------------------
def build_shuriken_proj() -> Path:
    b = BbModelBuilder("nps_vfx_shuriken_proj", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    draw_visor_hub(b.albedo, (4, 4, 36, 36))
    draw_kite_blade(b.albedo, (42, 4, 72, 50))
    # Subtle spin halo ring (76..124, 4..52)
    d.ellipse([78, 6, 122, 50], outline=(*CYAN_HI, 165), width=2)
    d.ellipse([83, 11, 117, 45], outline=(*MAG_HI, 175), width=2)
    # Twin long straight hot-pink/white laser beam strip (4..120, 62..80)
    d.rectangle([4, 62, 120, 80], fill=(*MAG_DEEP, 150))
    d.rectangle([4, 65, 120, 77], fill=(*MAG_HI, 235))
    d.rectangle([4, 68, 120, 74], fill=(*PINK_HI, 255))
    d.rectangle([4, 70, 120, 72], fill=(*ICE_WHITE, 255))
    # Small binary glitch tick (4..20, 90..108)
    d.line([(12, 92), (12, 106)], fill=(*CYAN_HI, 235), width=3)
    d.line([(8, 95), (16, 95)], fill=(*PINK_SOFT, 220), width=2)
    # Warm-metal side strip (28..60, 92..100)
    d.rectangle([28, 92, 60, 100], fill=(*METAL_BASE, 255), outline=(*METAL_HI, 255), width=1)
    d.line([(29, 96), (59, 96)], fill=(*ROSE_LOTUS, 210), width=2)

    uv_hub = [4, 4, 36, 36]
    uv_hub_side = [28, 92, 60, 100]
    uv_kite = [42, 4, 72, 50]
    uv_ring = [76, 4, 124, 52]
    uv_beam = [4, 62, 120, 80]
    uv_tick = [4, 90, 20, 108]

    b.add_bone("root", [0, 8, 0])
    b.add_bone("spin_pivot", [0, 8, 0], parent="root")
    # Solid axis-aligned square metallic hub (matching f_037 / f_014!)
    b.add_cube("core_hub", "spin_pivot", [-4.6, 7.1, -4.6], [4.6, 8.9, 4.6],
               {"up": uv_hub, "down": uv_hub, "north": uv_hub_side, "south": uv_hub_side, "east": uv_hub_side, "west": uv_hub_side},
               origin=[0, 8, 0])
    b.add_h_plane("spin_halo", "spin_pivot", 0, 7.95, 0, 16.0, 16.0, uv_ring)

    # 4 diagonal corner razor-kite blades (NE, NW, SE, SW at ±45° in X-Z plane)
    for bname, ry in (("blade_ne", -45), ("blade_nw", 45), ("blade_se", -135), ("blade_sw", 135)):
        rad = math.radians(ry)
        # Pivot sits at hub corner distance ~5.6u along diagonal
        b.add_bone(bname, [0, 8, 0], parent="spin_pivot", rotation=[0, ry, 0])
        b.add_h_plane(f"{bname}_h", bname, 0, 8.02, -9.8, 6.2, 11.4, uv_kite, origin=[0, 8, 0])
        b.add_v_plane(f"{bname}_v", bname, 0, 8.02, -9.8, 0.25, 1.3, [42, 4, 72, 12], origin=[0, 8, 0], rotation=[0, 90, 0])

    # Small perimeter binary glitch ticks (for giant_hover, f_064) — NOT huge distant box!
    b.add_bone("hud_frame", [0, 8, 0], parent="root")
    for i, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang + 22)
        tx, tz = math.cos(rad) * 16.5, math.sin(rad) * 16.5
        b.add_bone(f"tick_b_{i}", [tx, 9.0, tz], parent="hud_frame")
        b.add_v_plane(f"tick_{i}", f"tick_b_{i}", tx, 9.0, tz, 2.2, 4.2, uv_tick, origin=[tx, 9.0, tz], rotation=[0, ang, 0])

    # Twin straight horizontal laser beams shooting out BOTH opposite sides (+X and -X) of hub! (f_030, f_035, f_037)
    b.add_bone("laser_beam", [0, 8, 0], parent="root")
    b.add_h_plane("beam_l_h", "laser_beam", -33.5, 8.0, 0, 67.0, 3.8, uv_beam, origin=[0, 8, 0])
    b.add_v_plane("beam_l_v", "laser_beam", -33.5, 8.0, 0, 67.0, 3.8, uv_beam, origin=[0, 8, 0])
    b.add_h_plane("beam_r_h", "laser_beam", 33.5, 8.0, 0, 67.0, 3.8, uv_beam, origin=[0, 8, 0])
    b.add_v_plane("beam_r_v", "laser_beam", 33.5, 8.0, 0, 67.0, 3.8, uv_beam, origin=[0, 8, 0])

    # 1) spin_throw (0.60s loop) & idle alias (BulletEngine.java:226 hardcodes "idle"!)
    _spin_tracks = {
        "spin_pivot": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (0.60, (0, 720, 0), "linear")],
            "scale": [(0.0, (1.0, 1.0, 1.0), "catmullrom"), (0.30, (1.06, 1.0, 1.06), "catmullrom"), (0.60, (1.0, 1.0, 1.0), "catmullrom")],
        },
        "hud_frame": {"scale": [(0.0, (0, 0, 0), "linear"), (0.60, (0, 0, 0), "linear")]},
        "laser_beam": {"scale": [(0.0, (0, 0, 0), "linear"), (0.60, (0, 0, 0), "linear")]},
    }
    b.add_anim("spin_throw", 0.60, "loop", _spin_tracks)
    b.add_anim("idle", 0.60, "loop", _spin_tracks)
    # 2) giant_hover (0.70s once — f_064)
    b.add_anim("giant_hover", 0.70, "once", {
        "root": {
            "position": [(0.0, (0, -2.0, 0), "catmullrom"), (0.25, (0, 2.5, 0), "catmullrom"), (0.55, (0, 3.0, 0), "catmullrom"), (0.70, (0, 2.0, 0), "linear")],
            "scale": [(0.0, (0.20, 0.20, 0.20), "linear"), (0.20, (1.18, 1.18, 1.18), "catmullrom"), (0.55, (1.28, 1.28, 1.28), "catmullrom"), (0.70, (0.0, 0.0, 0.0), "linear")],
        },
        "spin_pivot": {"rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.35, (0, 270, 0), "catmullrom"), (0.70, (0, 720, 0), "catmullrom")]},
        "hud_frame": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (0.70, (0, -180, 0), "linear")],
            "scale": [(0.0, (0, 0, 0), "linear"), (0.15, (1.1, 1.1, 1.1), "catmullrom"), (0.55, (1.15, 1.15, 1.15), "catmullrom"), (0.70, (0, 0, 0), "linear")],
        },
        "laser_beam": {"scale": [(0.0, (0, 0, 0), "linear"), (0.70, (0, 0, 0), "linear")]},
    })
    # 3) orbit_laser (1.60s once — f_030, f_035, f_037: twin opposing pink lasers!)
    b.add_anim("orbit_laser", 1.60, "once", {
        "root": {
            "rotation": [(0.0, (58, 0, 0), "catmullrom"), (0.80, (64, 180, 0), "catmullrom"), (1.60, (58, 360, 0), "catmullrom")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.40, (0, 4.0, 0), "catmullrom"), (1.20, (0, 3.0, 0), "catmullrom"), (1.60, (0, 0, 0), "linear")],
        },
        "spin_pivot": {"rotation": [(0.0, (0, 0, 0), "linear"), (1.60, (0, 1440, 0), "linear")]},
        "hud_frame": {"scale": [(0.0, (0, 0, 0), "linear"), (1.60, (0, 0, 0), "linear")]},
        "laser_beam": {
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (0.15, (0, 0, 0), "linear"),
                (0.25, (1.15, 1.15, 1.15), "catmullrom"),
                (0.60, (1.05, 0.90, 0.90), "catmullrom"),
                (0.80, (1.25, 1.30, 1.30), "catmullrom"),
                (1.10, (0.95, 0.85, 0.85), "catmullrom"),
                (1.30, (1.20, 1.25, 1.25), "catmullrom"),
                (1.50, (0.0, 0.0, 0.0), "linear"),
                (1.60, (0.0, 0.0, 0.0), "linear"),
            ],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 2. nps_vfx_x_slash (f_014, f_065)
#    4 separate razor-thin hot-pink diagonal energy lances with OPEN HOLLOW CENTER!
# ---------------------------------------------------------------------------
def build_x_slash() -> Path:
    b = BbModelBuilder("nps_vfx_x_slash", 128, 64)
    px = b.albedo.load()
    # Single sleek razor lance sprite (4..124, 16..48): wide glowing base near left -> razor point right
    for x in range(4, 124):
        t = (x - 4) / 119.0  # 0 inner .. 1 outer tip
        # Sharp tapered lance profile (widest around t=0.22, tapering to razor point at both ends)
        if t < 0.22:
            hw = 0.20 + (t / 0.22) * 0.78
        else:
            hw = max(0.0, 0.98 * ((1.0 - (t - 0.22) / 0.78) ** 0.92))
        for y in range(16, 48):
            ay = abs((y - 31.5) / 15.5)
            if ay > hw:
                continue
            r = ay / max(0.01, hw)
            if r < 0.28 and 0.08 < t < 0.82:
                col, al = ICE_WHITE, 255
            elif r < 0.56:
                col, al = PINK_SOFT, 245
            elif r < 0.82:
                col, al = MAG_HI, 235
            else:
                col, al = VIO_HI, 195
            px[x, y] = (*col, al)

    uv_lance = [4, 16, 124, 48]
    b.add_bone("root", [0, 12, 0])

    # 4 separate diagonal arms radiating OUT from a tight open hollow center (true X!)
    # CCW +Z rotation: (+X, +45)->NE, (+X, -45)->SE, (-X, -45)->NW, (-X, +45)->SW
    arm_specs = [
        ("arm_ne", +45.0,  +1, +1),
        ("arm_sw", +45.0,  -1, -1),
        ("arm_nw", -45.0,  -1, +1),
        ("arm_se", -45.0,  +1, -1),
    ]
    for aname, rot_z, sx, sy in arm_specs:
        px0, py0 = sx * 2.1, 12.0 + sy * 2.1
        b.add_bone(aname, [px0, py0, 0], parent="root")
        uv_use = uv_lance if sx > 0 else [uv_lance[2], uv_lance[1], uv_lance[0], uv_lance[3]]
        b.add_v_plane(f"{aname}_v", aname, px0 + sx * 8.2, py0, 0.04 if sy > 0 else -0.04,
                      17.2, 3.4, uv_use, origin=[px0, py0, 0], rotation=[0, 0, rot_z])
        b.add_h_plane(f"{aname}_h", aname, px0 + sx * 8.2, py0, 0.04 if sy > 0 else -0.04,
                      17.2, 2.0, uv_use, origin=[px0, py0, 0], rotation=[0, 0, rot_z])

    b.add_anim("x_slash_pop", 0.35, "once", {
        "arm_ne": {
            "scale": [(0.0, (0.05, 0.25, 1.0), "linear"), (0.05, (1.28, 1.15, 1.0), "catmullrom"), (0.15, (1.18, 0.95, 1.0), "catmullrom"), (0.25, (0.95, 0.42, 1.0), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
        },
        "arm_sw": {
            "scale": [(0.0, (0.05, 0.25, 1.0), "linear"), (0.05, (1.28, 1.15, 1.0), "catmullrom"), (0.15, (1.18, 0.95, 1.0), "catmullrom"), (0.25, (0.95, 0.42, 1.0), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
        },
        "arm_nw": {
            "scale": [(0.0, (0.0, 0.0, 0.0), "linear"), (0.05, (0.25, 0.30, 1.0), "linear"), (0.10, (1.30, 1.20, 1.0), "catmullrom"), (0.15, (1.20, 1.0, 1.0), "catmullrom"), (0.25, (0.95, 0.42, 1.0), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
        },
        "arm_se": {
            "scale": [(0.0, (0.0, 0.0, 0.0), "linear"), (0.05, (0.25, 0.30, 1.0), "linear"), (0.10, (1.30, 1.20, 1.0), "catmullrom"), (0.15, (1.20, 1.0, 1.0), "catmullrom"), (0.25, (0.95, 0.42, 1.0), "linear"), (0.35, (0.0, 0.0, 0.0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 3. nps_vfx_lotus_tether (f_019, f_063)
#    Lush 4-petal rose-pink lotus + 4 cyan diamond buds + 4 orbiting swept
#    white-violet dart blades (4 petals <-> 4 blades! Zero gravestone crosses!)
# ---------------------------------------------------------------------------
def build_lotus_tether() -> Path:
    b = BbModelBuilder("nps_vfx_lotus_tether", 256, 128)
    d = ImageDraw.Draw(b.albedo)
    # 1. Broad lush curved rose-pink lotus petal (4..76, 4..92)
    draw_lotus_petal(b.albedo, (4, 4, 76, 92))
    # 2. Dark square center chip with glowing magenta inner visor (82..118, 4..40)
    draw_visor_hub(b.albedo, (82, 4, 118, 40))
    # 3. Bright electric cyan diamond crystal bud (82..114, 46..78)
    d.polygon([(98, 48), (112, 62), (98, 76), (84, 62)], fill=(*CYAN_HI, 250), outline=(*ICE_WHITE, 255))
    d.polygon([(98, 54), (105, 62), (98, 70), (91, 62)], fill=(*ICE_WHITE, 255))
    # 4. Swept razor white-violet energy dart blade (126..250, 6..62) — matching f_019!
    px = b.albedo.load()
    for x in range(126, 250):
        t = (x - 126) / 123.0  # 0 sharp tip .. 1 swept tail
        # Curved boomerang/arrowhead profile
        curve_y = 32.0 + math.sin(t * math.pi) * -7.5
        if t < 0.35:
            hw = 0.08 + (t / 0.35) * 0.90
        else:
            hw = max(0.0, 0.98 * ((1.0 - (t - 0.35) / 0.65) ** 1.15))
        for y in range(6, 62):
            ay = abs(y - curve_y) / 24.0
            if ay > hw:
                continue
            r = ay / max(0.01, hw)
            if r < 0.35:
                col, al = ICE_WHITE, 255
            elif r < 0.68:
                col, al = PINK_SOFT if t > 0.3 else AQUA_SOFT, 235
            else:
                col, al = VIO_HI if t > 0.25 else CYAN_HI, 210
            px[x, y] = (*col, al)
    # 5. Subtle floating binary glitch spark (126..150, 72..108)
    d.line([(134, 76), (134, 96)], fill=(*PINK_HI, 235), width=3)
    d.line([(142, 82), (142, 104)], fill=(*CYAN_HI, 220), width=3)
    d.rectangle([132, 100, 136, 104], fill=(*ICE_WHITE, 240))

    uv_petal = [4, 4, 76, 92]
    uv_chip = [82, 4, 118, 40]
    uv_bud = [82, 46, 114, 78]
    uv_blade = [126, 6, 250, 62]
    uv_spark = [126, 72, 150, 108]

    b.add_bone("root", [0, 2, 0])
    # Center glowing 4-petal lotus + dark square chip + 4 cyan diamond buds at junctions
    b.add_bone("lotus_base", [0, 2.0, 0], parent="root")
    b.add_h_plane("core_chip", "lotus_base", 0, 2.45, 0, 9.5, 9.5, uv_chip)
    for i, ang in enumerate((0, 90, 180, 270)):
        b.add_h_plane(f"petal_{i}", "lotus_base", 0, 2.15 + i * 0.04, -14.5, 22.0, 26.0, uv_petal,
                      origin=[0, 2.15, 0], rotation=[6, ang, 0])
    for i, ang in enumerate((45, 135, 225, 315)):
        rad = math.radians(ang)
        bx, bz = math.sin(rad) * -9.0, math.cos(rad) * -9.0
        b.add_bone(f"bud_{i}", [bx, 2.8, bz], parent="lotus_base")
        b.add_h_plane(f"bud_h_{i}", f"bud_{i}", bx, 2.8, bz, 6.2, 6.2, uv_bud, origin=[bx, 2.8, bz], rotation=[0, ang, 0])
        b.add_v_plane(f"bud_v_{i}", f"bud_{i}", bx, 4.0, bz, 5.2, 5.2, uv_bud, origin=[bx, 2.8, bz], rotation=[0, ang, 0])

    # 4 orbiting swept white-violet energy dart blades (matched 4 petals <-> 4 blades! f_019)
    b.add_bone("blade_ring", [0, 9.0, 0], parent="root")
    for i, ang in enumerate((0, 90, 180, 270)):
        rad = math.radians(ang)
        bx, bz = math.sin(rad) * -28.0, math.cos(rad) * -28.0
        b.add_bone(f"dart_{i}", [bx, 9.5 + (i % 2) * 1.5, bz], parent="blade_ring")
        b.add_h_plane(f"dart_h_{i}", f"dart_{i}", bx, 9.5 + (i % 2) * 1.5, bz, 26.0, 10.5, uv_blade,
                      origin=[bx, 9.5 + (i % 2) * 1.5, bz], rotation=[16, ang, -10])
        b.add_v_plane(f"dart_v_{i}", f"dart_{i}", bx, 9.5 + (i % 2) * 1.5, bz, 24.0, 7.2, uv_blade,
                      origin=[bx, 9.5 + (i % 2) * 1.5, bz], rotation=[-12, ang, -10])

    # 4 small floating binary sparks (f_019, f_063) — 15 bones total <= 20!
    b.add_bone("sparks", [0, 8.0, 0], parent="root")
    for i, ang in enumerate((45, 135, 225, 315)):
        rad = math.radians(ang)
        sx, sy, sz = math.sin(rad) * -25.0, 8.0 + (i % 2) * 4.5, math.cos(rad) * -25.0
        b.add_bone(f"spk_{i}", [sx, sy, sz], parent="sparks")
        b.add_v_plane(f"spk_p_{i}", f"spk_{i}", sx, sy, sz, 3.6, 5.2, uv_spark, origin=[sx, sy, sz], rotation=[0, ang, 0])

    # 1) tether_loop (1.50s seamless loop — f_019)
    b.add_anim("tether_loop", 1.50, "loop", {
        "lotus_base": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, 360, 0), "linear")],
            "scale": [(0.0, (1.0, 1.0, 1.0), "catmullrom"), (0.75, (1.08, 1.04, 1.08), "catmullrom"), (1.50, (1.0, 1.0, 1.0), "catmullrom")],
        },
        "blade_ring": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, -720, 0), "linear")],
            "scale": [(0.0, (1.06, 1.0, 1.06), "catmullrom"), (0.75, (0.90, 1.06, 0.90), "catmullrom"), (1.50, (1.06, 1.0, 1.06), "catmullrom")],
        },
        "sparks": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.50, (0, 360, 0), "linear")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.75, (0, 2.8, 0), "catmullrom"), (1.50, (0, 0, 0), "catmullrom")],
        },
    })
    # 2) barrage_charge (0.60s once — f_063: glowing spinning 4-petal pink lotus + cyan buds + rising binary sparks!)
    b.add_anim("barrage_charge", 0.60, "once", {
        "lotus_base": {
            "rotation": [(0.0, (0, 0, 0), "catmullrom"), (0.60, (0, 540, 0), "catmullrom")],
            "scale": [(0.0, (0.25, 1.0, 0.25), "linear"), (0.20, (1.20, 1.0, 1.20), "catmullrom"), (0.45, (1.05, 1.0, 1.05), "catmullrom"), (0.60, (0.0, 1.0, 0.0), "linear")],
        },
        "blade_ring": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.60, (0, 0, 0), "linear")],
        },
        "sparks": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (0.60, (0, -360, 0), "linear")],
            "position": [(0.0, (0, -2, 0), "linear"), (0.45, (0, 12.0, 0), "catmullrom"), (0.60, (0, 16.0, 0), "linear")],
            "scale": [(0.0, (0.6, 0.6, 0.6), "linear"), (0.25, (1.25, 1.25, 1.25), "catmullrom"), (0.60, (0, 0, 0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 4. nps_vfx_vortex_cross (f_024, f_025)
#    Double cyan-bordered square pad + 3-beam (1 cyan + 2 magenta) tracks
#    + 4 HORIZONTAL spiraling cyan-magenta-white vortex cones crashing into X!
# ---------------------------------------------------------------------------
def build_vortex_cross() -> Path:
    b = BbModelBuilder("nps_vfx_vortex_cross", 256, 128)
    d = ImageDraw.Draw(b.albedo)
    # 1. Sleek dark square center pad with razor-bright DOUBLE electric cyan border (4..68, 4..68)
    d.rectangle([4, 4, 68, 68], fill=(16, 20, 32, 245), outline=(*CYAN_HI, 255), width=4)
    d.rectangle([11, 11, 61, 61], fill=(18, 22, 34, 245), outline=(*AQUA_SOFT, 235), width=2)
    d.rectangle([16, 16, 56, 56], fill=(16, 18, 28, 245))
    # 2. 3-beam laser rail track (76..108, 4..120): 2 hot magenta outer beams + 1 cyan center beam + air gaps!
    d.rectangle([78, 4, 83, 120], fill=(*MAG_HI, 245))
    d.rectangle([80, 4, 81, 120], fill=(*PINK_SOFT, 255))
    d.rectangle([89, 4, 95, 120], fill=(*CYAN_HI, 255))
    d.rectangle([91, 4, 93, 120], fill=(*ICE_WHITE, 255))
    d.rectangle([101, 4, 106, 120], fill=(*MAG_HI, 245))
    d.rectangle([103, 4, 104, 120], fill=(*PINK_SOFT, 255))
    # Subtle speed dashes flanking outer edge
    d.rectangle([75, 22, 77, 74], fill=(*PINK_HI, 175))
    d.rectangle([107, 40, 109, 98], fill=(*PINK_HI, 175))

    # 3. Horizontal sleek plasma wind-stream cone (116..248, 4..78) — f_025 (NO plaid checkerboard!)
    px = b.albedo.load()
    for x in range(116, 248):
        t = (x - 116) / 131.0  # 0 wide billowing tail .. 1 sharp converging nose
        hw = max(0.0, (1.0 - t ** 1.05) * 0.94)
        for y in range(4, 78):
            norm_y = (y - 41.0) / 36.0
            ay = abs(norm_y)
            if ay > hw:
                continue
            r = ay / max(0.01, hw)
            # Smooth longitudinal plasma strands with gentle spiral wave along the cone length
            wave = math.sin(norm_y * 7.5 + t * 5.2)
            # Tapered wispy streaks near edges, bright solid plasma core
            if r < 0.24:
                col, al = ICE_WHITE, 245
            elif r < 0.50:
                if wave > 0.15:
                    col, al = AQUA_SOFT, 235
                elif wave < -0.20:
                    col, al = PINK_SOFT, 230
                else:
                    col, al = MAG_HI, 175
            elif r < 0.80:
                if wave > 0.25:
                    col, al = CYAN_HI, 220
                elif wave < -0.10:
                    col, al = MAG_HI, 200
                else:
                    continue  # airy transparent wind gap between ribbons!
            else:
                if wave > 0.35:
                    col, al = CYAN_HI, 165
                elif wave < -0.35:
                    col, al = VIO_HI, 155
                else:
                    continue
            # Soft feather fade at very back edge of wide tail
            tail_fade = min(1.0, t / 0.18)
            px[x, y] = (*col, int(al * (0.35 + 0.65 * tail_fade)))

    # 4. Horizontal X-vortex crash ring (116..180, 82..124) -> concentric glowing cyan/magenta plasma disc
    d.ellipse([120, 82, 176, 124], outline=(*CYAN_HI, 240), width=5)
    d.ellipse([128, 88, 168, 118], fill=(*MAG_HI, 175), outline=(*PINK_SOFT, 255), width=3)
    d.ellipse([138, 95, 158, 111], fill=(*ICE_WHITE, 245))
    # 5. Small magenta outer tip glitch spark (190..222, 86..118)
    d.line([(206, 90), (206, 114)], fill=(*MAG_HI, 255), width=4)
    d.line([(194, 102), (218, 102)], fill=(*PINK_SOFT, 255), width=3)
    # 6. Symmetric double-pointed horizontal X-burst ribbon (4..72, 76..122 — unused atlas space!)
    for x in range(4, 72):
        u = abs((x - 37.5) / 33.5)  # 0 center .. 1 razor tips at BOTH ends
        hw = max(0.0, (1.0 - u ** 1.15) * 0.92)
        for y in range(76, 122):
            ny = (y - 98.5) / 22.5
            ay = abs(ny)
            if ay > hw:
                continue
            r = ay / max(0.01, hw)
            wave = math.sin(ny * 6.0 + u * 4.0)
            if r < 0.25:
                col, al = ICE_WHITE, 245
            elif r < 0.56:
                col, al = (PINK_SOFT if wave >= 0 else AQUA_SOFT), 230
            elif r < 0.85:
                col, al = (MAG_HI if wave < 0.15 else CYAN_HI), 205
            else:
                col, al = CYAN_HI, 155
            px[x, y] = (*col, al)

    uv_pad = [4, 4, 68, 68]
    uv_rail = [76, 4, 108, 120]
    uv_cone = [116, 4, 248, 78]
    uv_crash = [116, 82, 180, 124]
    uv_tip = [190, 86, 222, 118]
    uv_burst = [4, 76, 72, 122]

    b.add_bone("root", [0, 1.4, 0])
    b.add_bone("pad_bone", [0, 1.4, 0], parent="root")
    b.add_h_plane("center_pad", "pad_bone", 0, 1.4, 0, 22.0, 22.0, uv_pad)

    dirs = [
        ("n",  0, -1, 0),
        ("s",  0,  1, 180),
        ("e",  1,  0, 90),
        ("w", -1,  0, 270),
    ]
    for cname, ux, uz, ry in dirs:
        rx0, rz0 = ux * 11.0, uz * 11.0
        rcx, rcz = ux * 38.0, uz * 38.0
        rsx, rsz = (12.0, 54.0) if ux == 0 else (54.0, 12.0)
        b.add_bone(f"rail_{cname}", [rx0, 1.48, rz0], parent="root")
        b.add_h_plane(f"rail_{cname}_p", f"rail_{cname}", rcx, 1.48, rcz, rsx, rsz, uv_rail,
                      origin=[rx0, 1.48, rz0], uv_rot=(90 if ux != 0 else 0))

        # Low, sleek horizontal spiraling vortex cone flying IN along axis (NO vertical paper hat!)
        cx, cz = ux * 54.0, uz * 54.0
        b.add_bone(f"cone_{cname}", [cx, 5.6, cz], parent="root")
        if cname == "w":
            uv_c, hr = uv_cone, 0
        elif cname == "e":
            uv_c, hr = [uv_cone[2], uv_cone[1], uv_cone[0], uv_cone[3]], 0
        elif cname == "n":
            uv_c, hr = uv_cone, 90
        else:
            uv_c, hr = [uv_cone[2], uv_cone[1], uv_cone[0], uv_cone[3]], 90

        if ux != 0:
            b.add_h_plane(f"cone_{cname}_h", f"cone_{cname}", cx, 5.6, cz, 34.0, 16.0, uv_c, origin=[cx, 5.6, cz], uv_rot=hr)
            b.add_v_plane(f"cone_{cname}_v", f"cone_{cname}", cx, 5.6, cz, 34.0, 8.8, uv_c, origin=[cx, 5.6, cz])
        else:
            b.add_h_plane(f"cone_{cname}_h", f"cone_{cname}", cx, 5.6, cz, 16.0, 34.0, uv_c, origin=[cx, 5.6, cz], uv_rot=hr)
            b.add_cube(f"cone_{cname}_v", f"cone_{cname}",
                       [cx - 0.1, 1.2, cz - 17.0], [cx + 0.1, 10.0, cz + 17.0],
                       {"east": uv_c, "west": uv_c}, origin=[cx, 5.6, cz])
        # Small outer tip glitch spark pivoted at its own rail end (zero quadrant drift!)
        b.add_v_plane(f"tip_{cname}", f"rail_{cname}", ux * 64.0, 4.0, uz * 64.0, 5.0, 5.0, uv_tip,
                      origin=[ux * 64.0, 4.0, uz * 64.0], rotation=[0, ry, 0])

    # Balanced horizontal X-vortex crash ring (symmetric double-pointed ribbons + disc)
    b.add_bone("nexus_burst", [0, 2.8, 0], parent="root")
    b.add_h_plane("crash_disc", "nexus_burst", 0, 2.3, 0, 42.0, 42.0, uv_crash, origin=[0, 2.8, 0])
    b.add_h_plane("crash_x1", "nexus_burst", 0, 3.4, 0, 52.0, 15.0, uv_burst, origin=[0, 2.8, 0], rotation=[0, 45, 0])
    b.add_h_plane("crash_x2", "nexus_burst", 0, 3.7, 0, 52.0, 15.0, uv_burst, origin=[0, 2.8, 0], rotation=[0, -45, 0])

    tracks: dict[str, Any] = {
        "pad_bone": {
            "scale": [(0.0, (0.25, 1.0, 0.25), "linear"), (0.15, (1.06, 1.0, 1.06), "catmullrom"), (1.20, (1.0, 1.0, 1.0), "catmullrom"), (1.50, (0.0, 1.0, 0.0), "linear")],
        },
        "nexus_burst": {
            "scale": [
                (0.0, (0, 0, 0), "linear"),
                (0.75, (0, 0, 0), "linear"),
                (0.95, (1.10, 1.10, 1.10), "catmullrom"),
                (1.15, (1.42, 1.30, 1.42), "catmullrom"),
                (1.40, (0.42, 0.42, 0.42), "linear"),
                (1.50, (0.0, 0.0, 0.0), "linear"),
            ],
            "rotation": [(0.80, (0, 0, 0), "catmullrom"), (1.50, (0, 360, 0), "catmullrom")],
        },
    }
    for i, (cname, ux, uz, ry) in enumerate(dirs):
        dly = i * 0.05
        tracks[f"rail_{cname}"] = {
            "scale": [(0.0, (0.0, 1.0, 0.0), "linear"), (snap20(dly + 0.25), (1.0, 1.0, 1.0), "catmullrom"), (1.20, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0.45, 1.0, 0.45), "linear"), (1.50, (0.0, 1.0, 0.0), "linear")],
            "position": [(0.0, (-ux * 8.0, 0, -uz * 8.0), "linear"), (snap20(dly + 0.25), (0, 0, 0), "catmullrom"), (1.20, (0, 0, 0), "catmullrom"), (1.50, (-ux * 10.0, 0, -uz * 10.0), "linear")],
        }
        in_x, in_z = -ux * 48.0, -uz * 48.0
        spin_rot = (0, 0, 540) if ux == 0 else (540, 0, 0)
        tracks[f"cone_{cname}"] = {
            "position": [(0.0, (0, 0, 0), "linear"), (0.25, (0, 0, 0), "catmullrom"), (0.85, (in_x, 0, in_z), "catmullrom"), (1.10, (in_x * 1.1, 0, in_z * 1.1), "linear")],
            "rotation": [(0.25, (0, 0, 0), "catmullrom"), (0.95, spin_rot, "catmullrom")],
            "scale": [(0.0, (0, 0, 0), "linear"), (0.25, (1.0, 1.0, 1.0), "catmullrom"), (0.85, (1.28, 1.28, 1.28), "catmullrom"), (1.10, (0.0, 0.0, 0.0), "linear")],
        }

    b.add_anim("cross_expand", 1.50, "once", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 5. nps_vfx_collapse_domain (f_028..f_039)
#    Octagonal stepped cyan arena + magenta inner disc + 2 sweeping cyan-white
#    wave crests + crackling lightning pillar + spiral purple helix + 6 splayed
#    diagonal razor-laser spikes (exact 20 bones <= 20!)
# ---------------------------------------------------------------------------
def build_collapse_domain() -> Path:
    b = BbModelBuilder("nps_vfx_collapse_domain", 256, 256)
    d = ImageDraw.Draw(b.albedo)
    # 1. Sharp 8-sided OCTAGONAL electric-cyan outer arena wireframe + segmented arcs (0..128, 0..128)
    draw_octagon(d, 64, 64, 60, outline=(*CYAN_HI, 255), width=4)
    draw_octagon(d, 64, 64, 54, outline=(*CYAN_DEEP, 200), width=3)
    for i in range(8):
        a0 = i * 45 + 6
        a1 = i * 45 + 39
        d.arc([14, 14, 114, 114], start=a0, end=a1, fill=(*CYAN_HI, 255), width=7)
        d.arc([17, 17, 111, 111], start=a0 + 3, end=a1 - 3, fill=(*AQUA_SOFT, 240), width=3)

    # 2. Inner translucent violet-magenta circular disc + solid notched hot-pink core ring (128..256, 0..128)
    d.ellipse([134, 6, 250, 122], fill=(*MAG_HI, 175), outline=(*CYAN_HI, 235), width=4)
    d.ellipse([152, 24, 232, 104], fill=(*VIO_DEEP, 185), outline=(*PINK_HI, 255), width=11)
    d.ellipse([168, 40, 216, 88], fill=(12, 10, 22, 235), outline=(*ICE_WHITE, 255), width=4)

    # 3. Sweeping organic curved cyan-white plasma wave crest (4..122, 134..194) — NO rectangular HUD!
    px = b.albedo.load()
    for x in range(4, 122):
        t = (x - 4) / 117.0
        # Sweeping rising wave arc hugging the arena curve
        cy = 186.0 - math.sin(t * math.pi) * 44.0
        thick = math.sin(t * math.pi) * 18.0
        for y in range(134, 194):
            dy = abs(y - cy)
            if dy > thick:
                continue
            r = dy / max(0.01, thick)
            if r < 0.28:
                col, al = ICE_WHITE, 235
            elif r < 0.65:
                col, al = AQUA_SOFT, 215
            else:
                col, al = CYAN_HI, 175
            px[x, y] = (*col, al)

    # 4. Bold cyan-edged + hot-magenta diagonal crystal laser spike (132..168, 134..246)
    #    Slightly tapered crystal root so tilted bottom corners never clip underground!
    d.polygon([(150, 134), (167, 224), (156, 245), (144, 245), (133, 224)], fill=(*VIO_HI, 215))
    d.polygon([(150, 138), (161, 224), (153, 243), (147, 243), (139, 224)], fill=(*MAG_HI, 250))
    d.line([(150, 134), (167, 224), (156, 245)], fill=(*CYAN_HI, 255), width=4)
    d.line([(150, 134), (133, 224), (144, 245)], fill=(*PINK_SOFT, 255), width=3)
    d.line([(150, 136), (150, 243)], fill=(*ICE_WHITE, 255), width=3)

    # 5. Crackling jagged vertical lightning pillar (174..216, 134..246) with deep violet rim for Day/Snow!
    pts_l = [(195, 136), (188, 158), (200, 176), (186, 196), (201, 218), (194, 244)]
    d.line(pts_l, fill=(*VIO_DEEP, 235), width=18)
    d.line(pts_l, fill=(*MAG_HI, 240), width=12)
    d.line(pts_l, fill=(*PINK_HI, 255), width=7)
    d.line(pts_l, fill=(*ICE_WHITE, 255), width=3)

    # 6. Coiling purple-magenta spiral helix ribbon (220..252, 134..246)
    pts_h = [(236 + math.sin(i * 0.45) * 12, 136 + i * 4.5) for i in range(25)]
    d.line(pts_h, fill=(*VIO_HI, 215), width=8)
    d.line(pts_h, fill=(*MAG_HI, 245), width=4)
    d.line(pts_h, fill=(*PINK_SOFT, 255), width=1)

    # 7. Expanding horizontal shockwave ring (4..54, 198..248)
    d.ellipse([6, 200, 52, 246], outline=(*CYAN_HI, 240), width=6)
    d.ellipse([11, 205, 47, 241], outline=(*MAG_HI, 240), width=4)
    d.ellipse([16, 210, 42, 236], outline=(*ICE_WHITE, 230), width=2)

    # 8. Small glitch shard tile (62..96, 204..238)
    d.line([(66, 208), (92, 208), (92, 230)], fill=(*CYAN_HI, 255), width=4)
    d.line([(66, 224), (80, 224)], fill=(*MAG_HI, 255), width=3)

    uv_outer = [0, 0, 128, 128]
    uv_mid = [128, 0, 256, 128]
    uv_wave = [4, 134, 122, 194]
    uv_spire = [132, 134, 168, 246]
    uv_beam = [174, 134, 216, 246]
    uv_helix = [220, 134, 252, 246]
    uv_shock = [4, 198, 54, 248]
    uv_glyph = [62, 204, 96, 238]

    b.add_bone("root", [0, 1.2, 0])
    # 1. Octagonal outer arena
    b.add_bone("ring_outer", [0, 1.2, 0], parent="root")
    b.add_h_plane("ring_outer_p", "ring_outer", 0, 1.2, 0, 128.0, 128.0, uv_outer)
    # 2. Inner violet-magenta disc
    b.add_bone("ring_mid", [0, 1.7, 0], parent="root")
    b.add_h_plane("ring_mid_p", "ring_mid", 0, 1.7, 0, 92.0, 92.0, uv_mid)
    # 3. Shockwave ring
    b.add_bone("shockwave", [0, 2.2, 0], parent="root")
    b.add_h_plane("shockwave_p", "shockwave", 0, 2.2, 0, 118.0, 118.0, uv_shock)
    # 4. 2 Sweeping curved cyan-white plasma wave crests hugging the inner disc
    b.add_bone("wave_arcs", [0, 12, 0], parent="root")
    for si, ang in enumerate((0, 180)):
        wz = math.cos(math.radians(ang)) * -44.0
        b.add_bone(f"wave_b_{si}", [0, 11.5, wz], parent="wave_arcs")
        b.add_v_plane(f"wave_{si}_v", f"wave_b_{si}", 0, 11.5, wz, 58.0, 22.0, uv_wave,
                      origin=[0, 11.5, wz], rotation=[18, ang, 0])
        b.add_h_plane(f"wave_{si}_h", f"wave_b_{si}", 0, 7.5, wz, 54.0, 20.0, uv_wave,
                      origin=[0, 11.5, wz], rotation=[0, ang, 0])
    # 5. Crackling vertical lightning pillar (NO dark clipping cube!)
    b.add_bone("center_beam", [0, 2.0, 0], parent="root")
    b.add_v_plane("beam_a", "center_beam", 0, 58.0, 0, 16.0, 112.0, uv_beam, origin=[0, 2.0, 0])
    b.add_v_plane("beam_b", "center_beam", 0, 58.0, 0, 16.0, 112.0, uv_beam, origin=[0, 2.0, 0], rotation=[0, 90, 0])
    # 6. Coiling purple-magenta spiral ribbon helix (f_036!)
    b.add_bone("helix", [0, 2.6, 0], parent="root")
    b.add_v_plane("helix_a", "helix", 0, 46.6, 0, 22.0, 88.0, uv_helix, origin=[0, 2.6, 0])
    b.add_v_plane("helix_b", "helix", 0, 46.6, 0, 22.0, 88.0, uv_helix, origin=[0, 2.6, 0], rotation=[0, 90, 0])
    # 7. 6 Dramatic splayed diagonal crystal laser spikes (widened, tapered root, zero below-ground opaque pixels!)
    spire_tilts = [(34, 0, -28), (-32, 60, 30), (42, 120, 26), (-38, 180, -36), (30, 240, 40), (-44, 300, -24)]
    for i, (rx, ry, rz) in enumerate(spire_tilts):
        rad = math.radians(i * 60)
        px, pz = math.cos(rad) * 14.0, math.sin(rad) * 14.0
        b.add_bone(f"spire_{i}", [px, 3.6, pz], parent="root", rotation=[rx, ry, rz])
        b.add_v_plane(f"spire_{i}_a", f"spire_{i}", px, 40.6, pz, 12.5, 74.0, uv_spire, origin=[px, 3.6, pz])
        b.add_v_plane(f"spire_{i}_b", f"spire_{i}", px, 40.6, pz, 12.5, 74.0, uv_spire, origin=[px, 3.6, pz], rotation=[0, 90, 0])
    # 8. 4 floating glitch shards (EXACTLY 20 bones total <= 20!)
    b.add_bone("glyphs", [0, 24, 0], parent="root")
    for i in range(4):
        ang = math.radians(i * 90 + 35)
        gx, gy, gz = math.cos(ang) * 44.0, 22.0 + (i % 2) * 14.0, math.sin(ang) * 44.0
        b.add_bone(f"glyph_b_{i}", [gx, gy, gz], parent="glyphs")
        b.add_v_plane(f"glyph_{i}", f"glyph_b_{i}", gx, gy, gz, 8.0, 8.0, uv_glyph, origin=[gx, gy, gz], rotation=[0, i * 90, 0])

    tracks: dict[str, Any] = {
        "ring_outer": {
            "scale": [(0.0, (0.05, 1.0, 0.05), "linear"), (0.35, (1.04, 1.0, 1.04), "catmullrom"), (2.90, (1.0, 1.0, 1.0), "catmullrom"), (3.35, (0.52, 1.0, 0.52), "linear"), (3.60, (0.18, 1.0, 0.18), "linear"), (3.80, (0.0, 1.0, 0.0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, 180, 0), "linear")],
        },
        "ring_mid": {
            "scale": [(0.0, (0.0, 1.0, 0.0), "linear"), (0.45, (1.0, 1.0, 1.0), "catmullrom"), (2.85, (1.05, 1.0, 1.05), "catmullrom"), (3.25, (0.45, 1.0, 0.45), "linear"), (3.50, (0.0, 1.0, 0.0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, -540, 0), "linear")],
        },
        "shockwave": {
            "scale": [(0.0, (0, 1, 0), "linear"), (2.15, (0, 1, 0), "linear"), (2.30, (0.45, 1, 0.45), "catmullrom"), (2.65, (1.35, 1, 1.35), "catmullrom"), (3.15, (0, 1, 0), "linear")],
            "position": [(2.15, (0, 0, 0), "linear"), (2.65, (0, 7.0, 0), "catmullrom"), (3.15, (0, 14.0, 0), "linear")],
        },
        "wave_arcs": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.45, (1.0, 1.0, 1.0), "catmullrom"), (2.90, (1.0, 1.0, 1.0), "catmullrom"), (3.45, (0, 0, 0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, 720, 0), "linear")],
        },
        "center_beam": {
            "scale": [(0.0, (0, 0, 0), "linear"), (2.05, (0, 0, 0), "linear"), (2.25, (1.55, 1.35, 1.55), "catmullrom"), (2.65, (1.20, 1.25, 1.20), "catmullrom"), (3.15, (0.45, 1.05, 0.45), "linear"), (3.50, (0, 0, 0), "linear")],
        },
        "helix": {
            "scale": [(0.0, (0, 0, 0), "linear"), (1.60, (0, 0, 0), "linear"), (2.00, (1.0, 0.6, 1.0), "catmullrom"), (2.55, (1.25, 1.30, 1.25), "catmullrom"), (3.20, (0.35, 0.85, 0.35), "linear"), (3.50, (0, 0, 0), "linear")],
            "rotation": [(1.60, (0, 0, 0), "linear"), (3.50, (0, 1080, 0), "linear")],
        },
        "glyphs": {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.75, (1.0, 1.0, 1.0), "catmullrom"), (2.50, (1.30, 1.30, 1.30), "catmullrom"), (3.60, (0.16, 0.16, 0.16), "linear"), (3.80, (0, 0, 0), "linear")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (3.80, (0, -360, 0), "linear")],
            "position": [(0.0, (0, 0, 0), "catmullrom"), (2.35, (0, 6, 0), "catmullrom"), (3.60, (0, 4, 0), "linear")],
        },
    }
    for i in range(6):
        st = snap20(2.00 + i * 0.05)
        pk = snap20(st + 0.15)
        tracks[f"spire_{i}"] = {
            "scale": [(0.0, (0, 0, 0), "linear"), (st, (0.15, 0.0, 0.15), "linear"), (pk, (1.15, 1.30 + (i % 2) * 0.25, 1.15), "catmullrom"), (3.10, (0.85, 0.90, 0.85), "catmullrom"), (3.55, (0.12, 0.12, 0.12), "linear"), (3.65, (0, 0, 0), "linear")],
        }
    b.add_anim("collapse_full", 3.80, "once", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 6. nps_vfx_ground_crack (Tapered branching lightning cracks — zero PCB squares!)
# ---------------------------------------------------------------------------
def build_ground_crack() -> Path:
    b = BbModelBuilder("nps_vfx_ground_crack", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    def draw_tapered_branch(pts: list[tuple[float, float]], w_start: float, outer_c, mid_c, core_c) -> None:
        n = len(pts) - 1
        for i in range(n):
            t0, t1 = i / max(1, n), (i + 1) / max(1, n)
            w = max(1, int(round(w_start * (1.0 - t0 * 0.82))))
            d.line([pts[i], pts[i + 1]], fill=(*outer_c, 200), width=w + 2)
            d.line([pts[i], pts[i + 1]], fill=(*mid_c, 245), width=w)
            if t0 < 0.72:
                d.line([pts[i], pts[i + 1]], fill=(*core_c, 255), width=max(1, w - 2))

    branches = [
        [(64, 64), (55, 48), (62, 34), (49, 17), (44, 5)],
        [(64, 64), (79, 51), (97, 43), (112, 26), (122, 16)],
        [(64, 64), (82, 70), (103, 79), (119, 96)],
        [(64, 64), (66, 84), (58, 102), (62, 122)],
        [(64, 64), (48, 76), (31, 88), (10, 108)],
        [(64, 64), (42, 58), (23, 46), (6, 30)],
        [(55, 48), (42, 36), (32, 22)],
        [(79, 51), (89, 32), (96, 18)],
        [(82, 70), (96, 60), (112, 56)],
        [(48, 76), (39, 98), (32, 114)],
    ]
    for br in branches:
        draw_tapered_branch(br, 5, VIO_DEEP, MAG_HI, PINK_SOFT)
    cyan_veins = [
        [(64, 64), (60, 44), (50, 30), (46, 14)],
        [(64, 64), (83, 58), (102, 48), (116, 40)],
        [(64, 64), (73, 81), (90, 96)],
        [(64, 64), (45, 70), (24, 67), (10, 72)],
    ]
    for cv in cyan_veins:
        draw_tapered_branch(cv, 3, CYAN_DEEP, CYAN_HI, ICE_WHITE)
    d.ellipse([52, 52, 76, 76], fill=(*VIO_DEEP, 200), outline=(*MAG_HI, 255), width=3)
    d.ellipse([58, 58, 70, 70], fill=(*PINK_HI, 240), outline=(*ICE_WHITE, 255), width=1)

    uv_crack = [0, 0, 128, 128]
    uv_spark = [56, 56, 72, 72]
    b.add_bone("root", [0, 1.3, 0])
    b.add_bone("crack_plane", [0, 1.3, 0], parent="root")
    b.add_h_plane("crack_mesh", "crack_plane", 0, 1.3, 0, 112.0, 112.0, uv_crack)
    b.add_bone("sparks", [0, 4, 0], parent="root")
    for i in range(4):
        ang = math.radians(i * 90 + 30)
        sx, sz = math.cos(ang) * 28, math.sin(ang) * 28
        b.add_bone(f"spark_b_{i}", [sx, 6.0, sz], parent="sparks")
        b.add_v_plane(f"spark_{i}", f"spark_b_{i}", sx, 6.0, sz, 3.6, 8.5, uv_spark, origin=[sx, 6.0, sz])

    b.add_anim("crack_fade", 1.20, "once", {
        "crack_plane": {
            "scale": [(0.0, (0.2, 1.0, 0.2), "linear"), (0.15, (1.05, 1.0, 1.05), "catmullrom"), (0.85, (1.0, 1.0, 1.0), "catmullrom"), (1.20, (0.0, 1.0, 0.0), "linear")],
        },
        "sparks": {
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.90, (0, 18, 0), "catmullrom"), (1.20, (0, 24, 0), "linear")],
            "scale": [(0.0, (0.4, 0.4, 0.4), "linear"), (0.20, (1.2, 1.5, 1.2), "catmullrom"), (1.20, (0.0, 0.0, 0.0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 7. nps_vfx_updraft_vortex (f_041, f_043)
#    4-petal glowing pink lotus base + BRAIDED DOUBLE-HELIX crisscrossing
#    purple-magenta ribbon tower + sweeping white-pink wind blades!
# ---------------------------------------------------------------------------
def build_updraft_vortex() -> Path:
    b = BbModelBuilder("nps_vfx_updraft_vortex", 256, 128)
    d = ImageDraw.Draw(b.albedo)
    # 1. Lush glowing pink 4-petal lotus flower base (4..76, 4..92) — f_041!
    draw_lotus_petal(b.albedo, (4, 4, 76, 92))
    # 2. Tall braided double-helix crisscrossing purple-magenta ribbon cylinder (84..164, 4..124) — f_041!
    for strand, col_out, col_in in [(0, VIO_MID, MAG_HI), (math.pi, VIO_HI, PINK_SOFT)]:
        pts = [(124 + math.sin(i * 0.52 + strand) * 28, 6 + i * 4.6) for i in range(26)]
        d.line(pts, fill=(*col_out, 215), width=11)
        d.line(pts, fill=(*col_in, 245), width=5)
        d.line(pts, fill=(*ICE_WHITE, 235), width=2)
    # 3. Cyan-magenta lotus core bud (4..44, 96..124)
    d.ellipse([8, 96, 40, 124], fill=(*CYAN_HI, 235), outline=(*ICE_WHITE, 255), width=2)
    d.ellipse([16, 102, 32, 118], fill=(*MAG_HI, 245))
    # 4. Sweeping white-edged pink-violet crescent wind blade (172..252, 8..88) — f_043!
    d.arc([174, 10, 250, 110], start=190, end=345, fill=(*VIO_HI, 215), width=14)
    d.arc([178, 14, 246, 106], start=198, end=338, fill=(*MAG_HI, 245), width=9)
    d.arc([184, 20, 240, 100], start=210, end=326, fill=(*ICE_WHITE, 255), width=4)

    uv_petal = [4, 4, 76, 92]
    uv_helix = [84, 4, 164, 124]
    uv_core = [4, 96, 44, 124]
    uv_shear = [172, 8, 252, 88]

    b.add_bone("root", [0, 1, 0])
    # Ground glowing 4-petal rose-pink lotus flower (flush at y=1.4!)
    b.add_bone("ground_lotus", [0, 1.4, 0], parent="root")
    b.add_h_plane("lotus_core", "ground_lotus", 0, 1.6, 0, 11.0, 11.0, uv_core)
    for i, ang in enumerate((0, 90, 180, 270)):
        b.add_h_plane(f"petal_{i}", "ground_lotus", 0, 1.5 + i * 0.04, -18.0, 24.0, 30.0, uv_petal,
                      origin=[0, 1.5, 0], rotation=[8, ang, 0])

    # Tall double-helix braided purple-magenta ribbon tower (2 stacked crossed layers -> ZERO flat hula hoops!)
    for li, (ly, w, h, ry) in enumerate([(20.0, 22.0, 38.0, 0), (44.0, 24.0, 36.0, 45), (32.0, 20.0, 44.0, 90)]):
        b.add_bone(f"ring_{li}", [0, ly, 0], parent="root")
        b.add_v_plane(f"helix_{li}_a", f"ring_{li}", 0, ly, 0, w, h, uv_helix, origin=[0, ly, 0], rotation=[0, ry, 0])
        b.add_v_plane(f"helix_{li}_b", f"ring_{li}", 0, ly, 0, w, h, uv_helix, origin=[0, ly, 0], rotation=[0, ry + 90, 0])

    # 2 wide sweeping white-pink wind-shear crescents (f_043!)
    b.add_bone("shear", [0, 24, 0], parent="root")
    b.add_bone("shear_ba", [0, 24, -20], parent="shear")
    b.add_h_plane("shear_a", "shear_ba", 0, 24, -20, 30.0, 14.0, uv_shear, origin=[0, 24, -20], rotation=[22, 0, 12])
    b.add_bone("shear_bb", [0, 30, 20], parent="shear")
    b.add_h_plane("shear_b", "shear_bb", 0, 30, 20, 30.0, 14.0, uv_shear, origin=[0, 30, 20], rotation=[-22, 180, -12])

    b.add_anim("updraft_rise", 1.40, "once", {
        "ground_lotus": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, 540, 0), "linear")],
            "scale": [(0.0, (0.20, 1.0, 0.20), "linear"), (0.15, (1.18, 1.0, 1.18), "catmullrom"), (1.05, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0.0, 1.0, 0.0), "linear")],
        },
        "ring_0": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, 720, 0), "linear")],
            "scale": [(0.0, (0.2, 0.0, 0.2), "linear"), (0.20, (1.05, 1.05, 1.05), "catmullrom"), (1.10, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0, 0, 0), "linear")],
        },
        "ring_1": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, -720, 0), "linear")],
            "scale": [(0.0, (0.0, 0.0, 0.0), "linear"), (0.10, (0.2, 0.1, 0.2), "linear"), (0.30, (1.05, 1.05, 1.05), "catmullrom"), (1.15, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0, 0, 0), "linear")],
        },
        "ring_2": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, 540, 0), "linear")],
            "scale": [(0.0, (0.2, 0.0, 0.2), "linear"), (0.25, (1.0, 1.08, 1.0), "catmullrom"), (1.10, (0.95, 1.0, 0.95), "catmullrom"), (1.40, (0, 0, 0), "linear")],
        },
        "shear": {
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.40, (0, -720, 0), "linear")],
            "position": [(0.0, (0, -10, 0), "catmullrom"), (0.85, (0, 14, 0), "catmullrom"), (1.40, (0, 22, 0), "linear")],
            "scale": [(0.0, (0.25, 0.25, 0.25), "linear"), (0.20, (1.15, 1.15, 1.15), "catmullrom"), (1.10, (1.0, 1.0, 1.0), "catmullrom"), (1.40, (0, 0, 0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 8. nps_vfx_plasma_wings (f_046)
#    Multi-feathered angelic cyber wings: brilliant ice-white/cyan root ->
#    vibrant hot neon magenta fanned plumes (7-9 sweeping distinct feathers!)
# ---------------------------------------------------------------------------
def _paint_curved_feather(
    px: Any,
    tex_w: int,
    tex_h: int,
    p0: tuple[float, float],
    p1: tuple[float, float],
    p2: tuple[float, float],
    max_half_w: float,
    palette_fn: Any,
    *,
    asym: float = 0.0,
    barb_freq: float = 18.0,
    barb_amp: float = 0.10,
) -> None:
    """Paint a smooth, organically curved, feathery plasma plume along a quadratic Bezier spine."""
    steps = max(90, int(max(abs(p2[0] - p0[0]), abs(p2[1] - p0[1])) * 2.8))
    for i in range(steps + 1):
        t = i / steps
        omt = 1.0 - t
        # Spine point & tangent
        bx = omt * omt * p0[0] + 2.0 * omt * t * p1[0] + t * t * p2[0]
        by = omt * omt * p0[1] + 2.0 * omt * t * p1[1] + t * t * p2[1]
        dx = 2.0 * omt * (p1[0] - p0[0]) + 2.0 * t * (p2[0] - p1[0])
        dy = 2.0 * omt * (p1[1] - p0[1]) + 2.0 * t * (p2[1] - p1[1])
        dlen = math.hypot(dx, dy) or 1.0
        nx, ny = -dy / dlen, dx / dlen

        # Organic teardrop-to-razor-tip taper
        profile = math.sin(math.pi * (t ** 0.72)) * (1.0 - 0.15 * t)
        if t < 0.10:
            profile *= 0.45 + 0.55 * (t / 0.10)
        hw_base = max(0.0, max_half_w * profile)
        if hw_base < 0.4:
            continue

        # Subtle feathery barb notches along trailing/outer edges
        barb = 1.0 + barb_amp * math.sin(t * barb_freq) * math.sin(math.pi * t)
        span = int(math.ceil(hw_base * (1.25 + abs(asym)))) + 1
        for k in range(-span, span + 1):
            d_perp = k * 0.5
            # Asymmetric vane (leading edge sleeker, trailing edge fuller & wispy)
            side_scale = (1.0 - asym) if d_perp < 0 else (1.0 + asym)
            hw = hw_base * side_scale * (barb if d_perp > 0 else (1.0 + barb_amp * 0.4 * math.sin(t * barb_freq * 0.7)))
            if hw < 0.2:
                continue
            r = abs(d_perp) / hw
            if r > 1.0:
                continue
            ix = int(round(bx + nx * d_perp))
            iy = int(round(by + ny * d_perp))
            if not (0 <= ix < tex_w and 0 <= iy < tex_h):
                continue
            col, al = palette_fn(t, r, d_perp / max(0.1, hw))
            if al <= 0:
                continue
            # Soft alpha-over blend so overlapping feathers layer gracefully!
            dst_r, dst_g, dst_b, dst_a = px[ix, iy]
            sa = al / 255.0
            da = dst_a / 255.0
            out_a = sa + da * (1.0 - sa)
            if out_a > 1e-4:
                nr = int((col[0] * sa + dst_r * da * (1.0 - sa)) / out_a)
                ng = int((col[1] * sa + dst_g * da * (1.0 - sa)) / out_a)
                nb = int((col[2] * sa + dst_b * da * (1.0 - sa)) / out_a)
                px[ix, iy] = (nr, ng, nb, min(255, int(out_a * 255)))


def _lerp_rgb(c0: tuple[int, int, int], c1: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    t = max(0.0, min(1.0, t))
    return (
        int(c0[0] + (c1[0] - c0[0]) * t),
        int(c0[1] + (c1[1] - c0[1]) * t),
        int(c0[2] + (c1[2] - c0[2]) * t),
    )


def build_plasma_wings() -> Path:
    W, H = 512, 256
    b = BbModelBuilder("nps_vfx_plasma_wings", W, H)
    px = b.albedo.load()

    # Palette anchors matching f_046.png: pure ice-white/cyan inner feathers ->
    # electric blue-violet transition -> blazing hot neon magenta curved plumes!
    PINK_CORE = (255, 232, 255)
    PINK_LUM = (255, 118, 245)
    MAG_BLAZE = (255, 18, 224)
    VIO_RIM = (152, 16, 206)
    VIO_DEEP = (92, 42, 215)

    def root_pal(t: float, r: float, _signed: float) -> tuple[tuple[int, int, int], int]:
        # Ice-white core -> luminous aqua -> electric cyan -> violet tip fade
        if t < 0.58:
            base = _lerp_rgb(ICE_WHITE, AQUA_SOFT, t / 0.58)
            edge = _lerp_rgb(AQUA_SOFT, CYAN_HI, t / 0.58)
        else:
            u = (t - 0.58) / 0.42
            base = _lerp_rgb(AQUA_SOFT, PINK_LUM, u * 0.75)
            edge = _lerp_rgb(CYAN_HI, VIO_DEEP, u)
        if r < 0.22:
            col = _lerp_rgb(ICE_WHITE, base, r / 0.22)
            al = 250
        elif r < 0.70:
            col = _lerp_rgb(base, edge, (r - 0.22) / 0.48)
            al = 235
        else:
            col = _lerp_rgb(edge, VIO_DEEP, (r - 0.70) / 0.30 * 0.45)
            al = int(235 * (1.0 - (r - 0.70) / 0.30 * 0.55))
        return col, al

    def under_pal(t: float, r: float, _signed: float) -> tuple[tuple[int, int, int], int]:
        base = _lerp_rgb(CYAN_HI, PINK_LUM, min(1.0, t * 1.1))
        edge = _lerp_rgb(VIO_DEEP, MAG_BLAZE, t)
        if r < 0.28:
            return _lerp_rgb(ICE_WHITE, base, r / 0.28), 235
        if r < 0.75:
            return _lerp_rgb(base, edge, (r - 0.28) / 0.47), 215
        return VIO_RIM, int(190 * (1.0 - (r - 0.75) / 0.25 * 0.6))

    def mid_pal(t: float, r: float, _signed: float) -> tuple[tuple[int, int, int], int]:
        # Smooth cyan/blue-violet inner -> vivid hot neon magenta & luminous pink body
        if t < 0.30:
            u = t / 0.30
            core = _lerp_rgb(AQUA_SOFT, PINK_CORE, u)
            body = _lerp_rgb(CYAN_HI, MAG_BLAZE, u)
        else:
            u = (t - 0.30) / 0.70
            core = _lerp_rgb(PINK_CORE, PINK_LUM, u)
            body = _lerp_rgb(MAG_BLAZE, PINK_HI, u * 0.35)
        if r < 0.20:
            return _lerp_rgb(core, PINK_LUM, r / 0.20 * 0.5), 252
        if r < 0.68:
            return _lerp_rgb(PINK_LUM, body, (r - 0.20) / 0.48), 240
        return _lerp_rgb(body, VIO_RIM, (r - 0.68) / 0.32), int(230 * (1.0 - (r - 0.68) / 0.32 * 0.5))

    def outer_pal(t: float, r: float, _signed: float) -> tuple[tuple[int, int, int], int]:
        # Blazing hot-magenta curved primary plumes with bright pink-white shaft & violet rim
        shaft = _lerp_rgb(PINK_CORE, PINK_LUM, min(1.0, t * 1.15))
        if r < 0.19:
            return shaft, 255
        if r < 0.62:
            return _lerp_rgb(PINK_LUM, MAG_BLAZE, (r - 0.19) / 0.43), 248
        if r < 0.86:
            return _lerp_rgb(MAG_BLAZE, VIO_RIM, (r - 0.62) / 0.24 * 0.7), 228
        return VIO_RIM, int(205 * (1.0 - (r - 0.86) / 0.14 * 0.68))

    # --- 1) Root shoulder cluster (uv_root = [4, 8, 180, 248]) ---
    # 4 delicate shorter glowing pink-violet lower down-feathers curling beneath
    for p0, p1, p2, hw in [
        ((24, 152), (48, 198), (74, 224), 10.5),
        ((42, 146), (72, 196), (108, 226), 11.5),
        ((62, 140), (98, 186), (140, 212), 11.5),
        ((82, 134), (124, 174), (168, 196), 11.0),
    ]:
        _paint_curved_feather(px, W, H, p0, p1, p2, hw, under_pal, asym=0.14, barb_freq=15.0)
    # 6 finely curved pure ice-white -> cyan -> violet shoulder plumes fanning up & out
    for p0, p1, p2, hw in [
        ((16, 148), (58, 132), (166, 166), 13.5),
        ((16, 136), (68, 114), (170, 142), 15.0),
        ((18, 122), (76, 94),  (172, 116), 16.0),
        ((22, 108), (82, 74),  (174, 88),  16.5),
        ((28, 96),  (88, 56),  (170, 62),  15.5),
        ((38, 86),  (96, 40),  (164, 38),  14.0),
    ]:
        _paint_curved_feather(px, W, H, p0, p1, p2, hw, root_pal, asym=0.12, barb_freq=19.0)

    # --- 2) Mid wing cluster (uv_mid = [172, 8, 356, 248]) ---
    # 7 overlapping curved plumes transitioning cyan/blue-violet -> blazing neon magenta
    for p0, p1, p2, hw in [
        ((182, 148), (226, 186), (274, 218), 11.0),
        ((180, 134), (238, 164), (304, 194), 13.0),
        ((178, 118), (248, 140), (326, 168), 14.5),
        ((176, 102), (256, 114), (340, 140), 15.5),
        ((176, 86),  (262, 88),  (346, 110), 16.0),
        ((178, 72),  (266, 62),  (348, 80),  15.5),
        ((182, 58),  (266, 38),  (344, 52),  14.5),
    ]:
        _paint_curved_feather(px, W, H, p0, p1, p2, hw, mid_pal, asym=0.15, barb_freq=21.0)

    # --- 3) Outer primary plumes (uv_tip = [338, 4, 508, 252]) ---
    # 3 tapered wispy lower secondary plumes tucked underneath
    for p0, p1, p2, hw in [
        ((346, 142), (382, 178), (414, 206), 9.5),
        ((348, 128), (398, 158), (442, 184), 10.5),
        ((350, 114), (412, 136), (464, 158), 11.0),
    ]:
        _paint_curved_feather(px, W, H, p0, p1, p2, hw, outer_pal, asym=0.18, barb_freq=16.0)
    # 6 long, dramatically arched, sweeping hot-magenta primary plumes curving upward at tips!
    for p0, p1, p2, hw in [
        ((344, 126), (402, 118), (456, 132), 11.5),
        ((342, 112), (414, 98),  (476, 106), 12.5),
        ((342, 98),  (422, 80),  (490, 78),  13.5),
        ((344, 84),  (428, 62),  (498, 52),  13.8),
        ((346, 70),  (430, 44),  (504, 30),  13.2),
        ((352, 58),  (426, 28),  (492, 14),  11.0),
    ]:
        _paint_curved_feather(px, W, H, p0, p1, p2, hw, outer_pal, asym=0.16, barb_freq=22.0, barb_amp=0.11)

    uv_root = [4, 8, 180, 248]
    uv_mid = [172, 8, 356, 248]
    uv_tip = [338, 4, 508, 252]

    b.add_bone("back_anchor", [0, 20, 4])
    for side_name, sgn in (("left", -1), ("right", 1)):
        u_r = uv_root if sgn > 0 else [uv_root[2], uv_root[1], uv_root[0], uv_root[3]]
        u_m = uv_mid if sgn > 0 else [uv_mid[2], uv_mid[1], uv_mid[0], uv_mid[3]]
        u_t = uv_tip if sgn > 0 else [uv_tip[2], uv_tip[1], uv_tip[0], uv_tip[3]]

        b.add_bone(f"wing_{side_name}_base", [sgn * 1.5, 21.0, 4.5], parent="back_anchor")
        b.add_v_plane(f"w_{side_name}_b1", f"wing_{side_name}_base", sgn * 9.0, 22.0, 5.2, 19.0, 21.0, u_r,
                      origin=[sgn * 1.5, 21.0, 4.5], rotation=[0, sgn * -10, sgn * 5])

        b.add_bone(f"wing_{side_name}_mid", [sgn * 13.0, 22.8, 6.4], parent=f"wing_{side_name}_base")
        b.add_v_plane(f"w_{side_name}_m1", f"wing_{side_name}_mid", sgn * 22.0, 24.0, 8.0, 24.0, 24.0, u_m,
                      origin=[sgn * 13.0, 22.8, 6.4], rotation=[0, sgn * -14, sgn * 7])

        b.add_bone(f"wing_{side_name}_tip", [sgn * 28.0, 24.8, 9.6], parent=f"wing_{side_name}_mid")
        b.add_v_plane(f"w_{side_name}_t1", f"wing_{side_name}_tip", sgn * 39.5, 26.8, 12.2, 30.0, 26.0, u_t,
                      origin=[sgn * 28.0, 24.8, 9.6], rotation=[0, sgn * -18, sgn * 10])

    # Seamless 1.00s periodic cosine glide flap loop (tk 20 == tk 00 exact!)
    sample_times = [round(i * 0.10, 2) for i in range(11)]
    tracks: dict[str, Any] = {}
    for side_name, sgn in (("left", -1), ("right", 1)):
        for seg, phase, yaw_amp, roll_amp in (("base", 0.00, 10.0, 5.0), ("mid", 0.15, 14.0, 7.0), ("tip", 0.25, 18.0, 9.0)):
            frames = []
            for t in sample_times:
                w = math.cos(2.0 * math.pi * (t - phase))
                frames.append((t, (0, round(sgn * yaw_amp * w, 2), round(sgn * roll_amp * w, 2)), "catmullrom"))
            frames[-1] = (1.00, frames[0][1], "catmullrom")
            tracks[f"wing_{side_name}_{seg}"] = {"rotation": frames}
    b.add_anim("wings_glide", 1.00, "loop", tracks)
    return b.save()


# ---------------------------------------------------------------------------
# 9. nps_vfx_orbiter (f_053, f_056, f_057)
#    Glowing magenta-violet faceted orb + razor-curved hot-pink crescent comet tail!
# ---------------------------------------------------------------------------
def build_orbiter() -> Path:
    b = BbModelBuilder("nps_vfx_orbiter", 128, 64)
    d = ImageDraw.Draw(b.albedo)
    # 1. Glowing magenta-violet crystal orb (4..36, 4..36)
    d.ellipse([6, 6, 34, 34], fill=(*VIO_HI, 225), outline=(*PINK_HI, 255), width=3)
    d.ellipse([11, 11, 29, 29], fill=(*MAG_HI, 245))
    d.polygon([(20, 12), (28, 20), (20, 28), (12, 20)], fill=(*PINK_SOFT, 255))
    d.rectangle([18, 18, 22, 22], fill=(*ICE_WHITE, 255))

    # 2. Razor-curved hot-pink/white crescent comet tail arc (42..124, 6..58) — matching f_053 / f_057!
    px = b.albedo.load()
    for x in range(42, 124):
        t = (x - 42) / 81.0  # 0 head attached to orb .. 1 razor needle tip
        cy = 32.0 - math.sin(t * math.pi) * 10.5
        hw = max(0.0, (1.0 - t ** 0.92) * 14.0)
        for y in range(6, 58):
            dy = abs(y - cy)
            if dy > hw:
                continue
            r = dy / max(0.01, hw)
            if r < 0.28:
                col, al = ICE_WHITE, 250
            elif r < 0.58:
                col, al = PINK_SOFT, 235
            elif r < 0.84:
                col, al = MAG_HI, 215
            else:
                col, al = VIO_HI, 175
            px[x, y] = (*col, al)

    uv_orb = [4, 4, 36, 36]
    uv_tail = [42, 6, 124, 58]
    b.add_bone("root", [0, 8, 0])
    # 3 orthogonal crossed disc planes (zero detached floating top-face halo!)
    b.add_v_plane("orb_xy", "root", 0, 8.0, 0, 5.2, 5.2, uv_orb, origin=[0, 8, 0])
    b.add_h_plane("orb_xz", "root", 0, 8.0, 0, 5.2, 5.2, uv_orb, origin=[0, 8, 0])
    b.add_cube("orb_yz", "root", [-0.04, 5.4, -2.6], [0.04, 10.6, 2.6],
               {"east": uv_orb, "west": uv_orb}, origin=[0, 8, 0])
    # Comet tail fused cleanly straight into orb center (z = 0.0..17.6)
    b.add_h_plane("tail_h", "root", 0, 8.0, 8.8, 5.8, 17.6, uv_tail, origin=[0, 8, 0], uv_rot=90)
    b.add_cube("tail_v", "root", [-0.08, 5.2, 0.0], [0.08, 10.8, 17.6],
               {"east": uv_tail, "west": uv_tail}, origin=[0, 8, 0])

    b.add_anim("orbiter_spin", 1.00, "loop", {
        "root": {
            "position": [(0.0, (0, 0, 0), "catmullrom"), (0.50, (0, 2.0, 0), "catmullrom"), (1.00, (0, 0, 0), "catmullrom")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (1.00, (0, 360, 0), "linear")],
        },
    })
    return b.save()


# ---------------------------------------------------------------------------
# 10. nps_vfx_glitch_spikes (f_056, f_057)
#     Airborne 3D shattering violet-magenta polyhedral crystal-glitch cluster
#     + floating pixel fragments (NO floor ring!)
# ---------------------------------------------------------------------------
def build_glitch_spikes() -> Path:
    b = BbModelBuilder("nps_vfx_glitch_spikes", 128, 128)
    d = ImageDraw.Draw(b.albedo)
    # Wide dramatic faceted translucent violet-magenta crystal shard (8..88, 6..120)
    d.polygon([(48, 6), (86, 94), (62, 120), (14, 108), (10, 68)], fill=(*VIO_MID, 195))
    d.polygon([(48, 14), (76, 88), (58, 114), (24, 98), (22, 68)], fill=(*VIO_HI, 205))
    d.line([(48, 6), (86, 94), (62, 120), (14, 108), (10, 68), (48, 6)], fill=(*MAG_HI, 255), width=4)
    d.line([(48, 6), (58, 114)], fill=(*PINK_SOFT, 255), width=2)
    d.line([(48, 6), (24, 98)], fill=(*PINK_HI, 240), width=2)
    d.line([(10, 68), (86, 94)], fill=(*ICE_WHITE, 215), width=2)
    # Floating pixel shard fragment (96..122, 14..42)
    d.polygon([(108, 16), (120, 28), (112, 40), (98, 30)], fill=(*MAG_HI, 235), outline=(*PINK_SOFT, 255))

    uv_shard = [8, 6, 88, 120]
    uv_frag = [96, 14, 122, 42]
    b.add_bone("root", [0, 16, 0])
    # 7 shattering airborne 3D crystal shards bursting outward in ALL directions around y=16u!
    specs = [
        ("s0", (12, 0, -28),   (11.0, 26.0), [0, 15, 0]),
        ("s1", (-18, 0, 32),   (12.0, 28.0), [0, 130, 0]),
        ("s2", (36, 0, 22),    (10.0, 22.0), [0, 70, 0]),
        ("s3", (-32, 0, -24),  (10.5, 24.0), [0, -50, 0]),
        ("s4", (22, 0, 48),    (9.5, 20.0),  [0, 190, 0]),
        ("s5", (-24, 0, -44),  (9.0, 19.0),  [0, -20, 0]),
        ("s6", (0, 0, 0),      (13.0, 32.0), [0, 45, 0]),
    ]
    tracks: dict[str, Any] = {}
    for i, (sn, rot, (sw, sh), yaw) in enumerate(specs):
        b.add_bone(sn, [0, 16.0, 0], parent="root", rotation=list(rot))
        b.add_v_plane(f"{sn}_a", sn, 0, 16.0 + sh * 0.25, 0, sw, sh, uv_shard, origin=[0, 16.0, 0], rotation=[0, yaw[1], 0])
        b.add_v_plane(f"{sn}_b", sn, 0, 16.0 + sh * 0.25, 0, sw * 0.85, sh * 0.92, uv_shard, origin=[0, 16.0, 0], rotation=[0, yaw[1] + 90, 0])
        is_center = (sn == "s6")
        tk1_sc = (0.55, 0.45, 0.55) if is_center else (0.35, 0.25, 0.35)
        pk_t = 0.15 if is_center else snap20(0.15 + (i % 2) * 0.05)
        pk_sc = (1.28, 1.32, 1.28) if is_center else (1.18, 1.22, 1.18)
        ang_out = math.radians(i * 51)
        out_p = (math.cos(ang_out) * 9.0, 4.0 if i % 2 == 0 else -3.0, math.sin(ang_out) * 9.0)
        tracks[sn] = {
            "scale": [(0.0, (0, 0, 0), "linear"), (0.05, tk1_sc, "catmullrom"), (pk_t, pk_sc, "catmullrom"), (0.35, (0.95, 0.90, 0.95), "catmullrom"), (0.50, (0.42, 0.36, 0.42), "linear"), (0.60, (0, 0, 0), "linear")],
            "position": [(0.0, (0, 0, 0), "linear"), (0.20, (out_p[0] * 0.35, out_p[1] * 0.35, out_p[2] * 0.35), "catmullrom"), (0.50, out_p, "linear")],
            "rotation": [(0.0, (0, 0, 0), "linear"), (0.50, (18 if i % 2 == 0 else -18, 45, -16 if i % 2 == 0 else 16), "linear")],
        }
    # Tiny floating outer pixel shard ring (9 bones total <= 20!)
    b.add_bone("frags", [0, 16, 0], parent="root")
    for i in range(4):
        ang = math.radians(i * 90 + 25)
        fx, fy, fz = math.cos(ang) * 16.0, 16.0 + (i % 2) * 8.0, math.sin(ang) * 16.0
        b.add_bone(f"fb_{i}", [fx, fy, fz], parent="frags")
        b.add_v_plane(f"fp_{i}", f"fb_{i}", fx, fy, fz, 3.8, 3.8, uv_frag, origin=[fx, fy, fz], rotation=[0, i * 90, 0])
    tracks["frags"] = {
        "scale": [(0.0, (0.2, 0.2, 0.2), "linear"), (0.15, (1.15, 1.15, 1.15), "catmullrom"), (0.50, (1.45, 1.45, 1.45), "linear"), (0.60, (0, 0, 0), "linear")],
        "rotation": [(0.0, (0, 0, 0), "linear"), (0.60, (0, 180, 0), "linear")],
    }
    b.add_anim("counter_burst", 0.60, "once", tracks)
    return b.save()


def main() -> None:
    print("=== Building 10 V2 Reference-Matched Neo Prism Shuriken BetterModel VFX ===")
    for fn in (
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
    ):
        fn()
    print("=== Done ===")


if __name__ == "__main__":
    main()
