#!/usr/bin/env python3
"""bbmodel_studio.py - Linux cloud headless Blockbench & Minecraft Pack Studio.

Provides Linux-friendly CLI equivalents of the Windows bbmodel / minecode MCP tools:
  - validate       Validate .bbmodel geometry, UVs, rig connectivity, joints, grip, anims & BetterModel tags
  - render         Pure Python (numpy + Pillow) Z-buffered 3D software renderer (supports --display QA)
  - contact-sheet  Render labeled multi-angle + animation peak contact sheet PNG
  - display-sheet  Render 2x2 held/in-game QA sheet (1st-person crosshair, 3rd-person 1.8b player, GUI, 3/4)
  - export-java    Export Minecraft Java 1.21.4+/26.3 item model JSON with unified display presets, auto-grip & light_emission
  - export-geo     Export Bedrock / GeckoLib .geo.json (via export_targets.py, BB 4.x & 5.0 safe)
  - synth-sfx      Generate 4-layer anime RPG SFX (.ogg/.wav) + sounds.json (via sfx_synth.py)
  - web-url        Output Blockbench Web App URL
  - validate-pack  Validate complete RPG class pack (resourcepack, items, models, ItemsAdder, sounds.json, YAML, BetterModel anim parity)
"""
import argparse
import base64
import copy
import io
import json
import math
import os
import re
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

try:
    import yaml
except ImportError:
    yaml = None

HERE = Path(__file__).resolve().parent
SCRIPT_DIR = HERE / "scripts"
ALL_FACES = {"north", "east", "south", "west", "up", "down"}
EMISSIVE_KEYWORDS = ("glow", "core", "emissive", "eye")
GRIP_KEYWORDS = ("grip", "handle", "wrap")
BETTERMODEL_TAG_PREFIXES = (
    "h_", "hi_", "b_", "ob_", "p_", "sp_", "tag_", "mtag_", "ptag_",
    "glow_", "li", "ri", "pli", "pri", "vfx_", "hit_", "ph_", "cape"
)


def resolve_script(name):
    """Locate sibling helper script whether running from tools/mc3d/ or skill scripts/."""
    for base in (HERE, HERE / "scripts"):
        cand = base / name
        if cand.exists():
            return cand
    return None


# Face vertex definitions matching Blockbench / Minecraft space (+X east, +Y up, +Z south, faces -Z north).
# Each face lists 4 corners in CCW order when viewed from outside + UV corner coords (u0,v0)-(u1,v1).
FACE_SHADE = {
    "up": 1.00,
    "north": 0.88,
    "south": 0.82,
    "east": 0.74,
    "west": 0.78,
    "down": 0.58,
}

# Unified display presets (matches references/phase1_modeling_vfx.md and weapon_modeling_majestica.md).
DISPLAY_PRESETS = {
    "spear_melee": {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0.0, 2.0, 1.5], "scale": [1.10, 1.22, 1.10]},
        "thirdperson_lefthand": {"rotation": [0, -90, 0], "translation": [0.0, 2.0, 1.5], "scale": [1.10, 1.22, 1.10]},
        "firstperson_righthand": {"rotation": [-10, 88, 12], "translation": [2.4, 1.5, -0.8], "scale": [0.78, 0.86, 0.78]},
        "firstperson_lefthand": {"rotation": [-10, -88, -12], "translation": [2.4, 1.5, -0.8], "scale": [0.78, 0.86, 0.78]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.5, 0.0], "scale": [0.55, 0.55, 0.55]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.56, 0.56, 0.56]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.68, 0.68, 0.68]},
    },
    "spear_ranged": {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0.0, 2.2, 1.6], "scale": [1.12, 1.25, 1.12]},
        "thirdperson_lefthand": {"rotation": [0, -90, 0], "translation": [0.0, 2.2, 1.6], "scale": [1.12, 1.25, 1.12]},
        "firstperson_righthand": {"rotation": [-10, 88, 12], "translation": [2.4, 1.5, -0.8], "scale": [0.78, 0.86, 0.78]},
        "firstperson_lefthand": {"rotation": [-10, -88, -12], "translation": [2.4, 1.5, -0.8], "scale": [0.78, 0.86, 0.78]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.5, 0.0], "scale": [0.55, 0.55, 0.55]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.56, 0.56, 0.56]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.68, 0.68, 0.68]},
    },
    "sword": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 3.5, 1.0], "scale": [1.0, 1.0, 1.0]},
        "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0.0, 3.5, 1.0], "scale": [1.0, 1.0, 1.0]},
        "firstperson_righthand": {"rotation": [0, -90, 20], "translation": [1.6, 2.6, 0.8], "scale": [0.78, 0.78, 0.78]},
        "firstperson_lefthand": {"rotation": [0, 90, -20], "translation": [1.6, 2.6, 0.8], "scale": [0.78, 0.78, 0.78]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.0, 0.0], "scale": [0.60, 0.60, 0.60]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.65, 0.65, 0.65]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.75, 0.75, 0.75]},
    },
    "greatsword": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 4.0, 1.2], "scale": [1.22, 1.28, 1.22]},
        "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0.0, 4.0, 1.2], "scale": [1.22, 1.28, 1.22]},
        "firstperson_righthand": {"rotation": [-4, -88, 22], "translation": [2.2, 2.0, 0.4], "scale": [0.76, 0.80, 0.76]},
        "firstperson_lefthand": {"rotation": [-4, 88, -22], "translation": [2.2, 2.0, 0.4], "scale": [0.76, 0.80, 0.76]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.5, 0.0], "scale": [0.58, 0.58, 0.58]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.56, 0.56, 0.56]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.70, 0.70, 0.70]},
    },
    "katana": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 3.5, 1.0], "scale": [1.08, 1.12, 1.08]},
        "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0.0, 3.5, 1.0], "scale": [1.08, 1.12, 1.08]},
        "firstperson_righthand": {"rotation": [-6, -90, 24], "translation": [2.0, 2.4, 0.5], "scale": [0.78, 0.82, 0.78]},
        "firstperson_lefthand": {"rotation": [-6, 90, -24], "translation": [2.0, 2.4, 0.5], "scale": [0.78, 0.82, 0.78]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.2, 0.0], "scale": [0.58, 0.58, 0.58]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.60, 0.60, 0.60]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.72, 0.72, 0.72]},
    },
    "scythe": {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0.0, 2.5, 1.4], "scale": [1.18, 1.24, 1.18]},
        "thirdperson_lefthand": {"rotation": [0, -90, 0], "translation": [0.0, 2.5, 1.4], "scale": [1.18, 1.24, 1.18]},
        "firstperson_righthand": {"rotation": [-8, 86, 16], "translation": [2.6, 1.4, -0.6], "scale": [0.72, 0.78, 0.72]},
        "firstperson_lefthand": {"rotation": [-8, -86, -16], "translation": [2.6, 1.4, -0.6], "scale": [0.72, 0.78, 0.72]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.6, 0.0], "scale": [0.54, 0.54, 0.54]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.52, 0.52, 0.52]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.64, 0.64, 0.64]},
    },
    "staff": {
        "thirdperson_righthand": {"rotation": [0, 90, 0], "translation": [0.0, 1.8, 1.2], "scale": [1.08, 1.16, 1.08]},
        "thirdperson_lefthand": {"rotation": [0, -90, 0], "translation": [0.0, 1.8, 1.2], "scale": [1.08, 1.16, 1.08]},
        "firstperson_righthand": {"rotation": [-6, 90, 10], "translation": [2.2, 1.8, -0.4], "scale": [0.75, 0.80, 0.75]},
        "firstperson_lefthand": {"rotation": [-6, -90, -10], "translation": [2.2, 1.8, -0.4], "scale": [0.75, 0.80, 0.75]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.2, 0.0], "scale": [0.56, 0.56, 0.56]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.56, 0.56, 0.56]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.68, 0.68, 0.68]},
    },
    "axe": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 3.2, 1.0], "scale": [1.10, 1.10, 1.10]},
        "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0.0, 3.2, 1.0], "scale": [1.10, 1.10, 1.10]},
        "firstperson_righthand": {"rotation": [0, -90, 18], "translation": [1.8, 2.2, 0.6], "scale": [0.78, 0.78, 0.78]},
        "firstperson_lefthand": {"rotation": [0, 90, -18], "translation": [1.8, 2.2, 0.6], "scale": [0.78, 0.78, 0.78]},
        "ground": {"rotation": [0, 0, -45], "translation": [0.0, 3.0, 0.0], "scale": [0.60, 0.60, 0.60]},
        "gui": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.62, 0.62, 0.62]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, 0.0, 0.0], "scale": [0.72, 0.72, 0.72]},
    },
}


def compute_grip_display(model, base_preset="spear_melee"):
    """Align third/first-person translation.y so the explicit grip/handle/wrap center meets the hand anchor."""
    preset = copy.deepcopy(DISPLAY_PRESETS.get(base_preset, DISPLAY_PRESETS["spear_melee"]))
    group_defs, _, group_of_elem, _ = parse_bbmodel_groups(model)
    ys = []
    for e in model.get("elements", []):
        if e.get("type", "cube") != "cube":
            continue
        ename = (e.get("name") or "").lower()
        g_uid = group_of_elem.get(e.get("uuid"))
        gname = (group_defs.get(g_uid, {}).get("name") or "").lower()
        if any(kw in ename or kw in gname for kw in GRIP_KEYWORDS):
            ys.append(float(e["from"][1]))
            ys.append(float(e["to"][1]))
    if not ys:
        return preset
    grip_cy = (min(ys) + max(ys)) * 0.5
    # In MC item display space, pivot [8,8,8] sits at the hand before translation.
    for slot in ("thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand", "firstperson_lefthand"):
        if slot not in preset:
            continue
        sy = float(preset[slot]["scale"][1])
        tx, _, tz = preset[slot]["translation"]
        # Shift along Y so grip_cy maps to hand Y (clamped to MC's safe [-80, 80] range)
        dy = max(-24.0, min(24.0, round((8.0 - grip_cy) * sy, 2)))
        preset[slot]["translation"] = [tx, dy, tz]
    return preset


# ---------------------------------------------------------------------------
# Math / Transform Helpers (Blockbench intrinsic XYZ Euler)
# ---------------------------------------------------------------------------
def mat_identity():
    return np.eye(4, dtype=np.float64)


def mat_translate(x, y, z):
    m = np.eye(4, dtype=np.float64)
    m[0, 3] = x
    m[1, 3] = y
    m[2, 3] = z
    return m


def mat_scale(sx, sy, sz):
    m = np.eye(4, dtype=np.float64)
    m[0, 0] = sx
    m[1, 1] = sy
    m[2, 2] = sz
    return m


def mat_rot_x(deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return np.array([
        [1, 0, 0, 0],
        [0, c, -s, 0],
        [0, s, c, 0],
        [0, 0, 0, 1],
    ], dtype=np.float64)


def mat_rot_y(deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return np.array([
        [c, 0, s, 0],
        [0, 1, 0, 0],
        [-s, 0, c, 0],
        [0, 0, 0, 1],
    ], dtype=np.float64)


def mat_rot_z(deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return np.array([
        [c, -s, 0, 0],
        [s, c, 0, 0],
        [0, 0, 1, 0],
        [0, 0, 0, 1],
    ], dtype=np.float64)


def mat_rot_euler_xyz(rx, ry, rz):
    # Matches bbgen.rot_xyz (X first, then Y, then Z)
    return mat_rot_z(rz) @ mat_rot_y(ry) @ mat_rot_x(rx)


def mat_around_pivot(pivot, rot_deg, pos=(0, 0, 0), scl=(1, 1, 1)):
    px, py, pz = pivot
    return (
        mat_translate(px + pos[0], py + pos[1], pz + pos[2])
        @ mat_rot_euler_xyz(rot_deg[0], rot_deg[1], rot_deg[2])
        @ mat_scale(scl[0], scl[1], scl[2])
        @ mat_translate(-px, -py, -pz)
    )


def parse_bbmodel_groups(model):
    """Support both Blockbench 5.0 (top-level groups + uuid outliner) and 4.x nested outliner."""
    group_defs = {}
    for g in model.get("groups", []):
        if isinstance(g, dict) and "uuid" in g:
            group_defs[g["uuid"]] = g

    parent_of_group = {}
    group_of_elem = {}
    ordered_groups = []

    def walk(nodes, parent_uuid=None):
        for n in nodes:
            if isinstance(n, dict):
                uid = n.get("uuid")
                if uid and uid not in group_defs:
                    group_defs[uid] = n
                if uid:
                    parent_of_group[uid] = parent_uuid
                    ordered_groups.append(uid)
                walk(n.get("children", []), uid)
            elif isinstance(n, str):
                group_of_elem[n] = parent_uuid

    walk(model.get("outliner", []), None)
    return group_defs, parent_of_group, group_of_elem, ordered_groups


def load_embedded_texture(model):
    textures = model.get("textures", [])
    if not textures:
        tw = model.get("resolution", {}).get("width", 64)
        th = model.get("resolution", {}).get("height", 64)
        arr = np.full((th, tw, 4), 200, dtype=np.uint8)
        return arr, None
    src = textures[0].get("source", "")
    if "," in src:
        raw = base64.b64decode(src.split(",", 1)[1])
        img = Image.open(io.BytesIO(raw)).convert("RGBA")
        arr = np.array(img, dtype=np.uint8)
        # Heuristic emissive detection: bright violet/magenta/gold/cyan pixels can glow slightly
        emit = np.zeros((arr.shape[0], arr.shape[1]), dtype=bool)
        return arr, emit
    tw = model.get("resolution", {}).get("width", 64)
    th = model.get("resolution", {}).get("height", 64)
    return np.full((th, tw, 4), 200, dtype=np.uint8), None


def sample_track(keyframes, channel, t, default):
    pts = []
    for kf in keyframes:
        if kf.get("channel") != channel:
            continue
        kt = float(kf.get("time", 0.0))
        dp = kf.get("data_points", [{}])[0]
        try:
            x = float(dp.get("x", default[0]) or default[0])
            y = float(dp.get("y", default[1]) or default[1])
            z = float(dp.get("z", default[2]) or default[2])
        except (TypeError, ValueError):
            x, y, z = default
        pts.append((kt, (x, y, z)))
    if not pts:
        return default
    pts.sort(key=lambda item: item[0])
    if t <= pts[0][0]:
        return pts[0][1]
    if t >= pts[-1][0]:
        return pts[-1][1]
    for i in range(len(pts) - 1):
        t0, v0 = pts[i]
        t1, v1 = pts[i + 1]
        if t0 <= t <= t1:
            dt = t1 - t0
            a = (t - t0) / dt if dt > 1e-9 else 0.0
            return (
                v0[0] + (v1[0] - v0[0]) * a,
                v0[1] + (v1[1] - v0[1]) * a,
                v0[2] + (v1[2] - v0[2]) * a,
            )
    return default


def build_group_world_matrices(model, anim_name=None, anim_time=0.0):
    group_defs, parent_of_group, group_of_elem, ordered = parse_bbmodel_groups(model)
    anim_map = {}
    if anim_name:
        for an in model.get("animations", []):
            if an.get("name") == anim_name or an.get("name", "").endswith("." + anim_name):
                length = float(an.get("length", 0.0) or 0.0)
                t = anim_time
                if an.get("loop") == "loop" and length > 1e-6:
                    t = anim_time % length
                for uid, animator in an.get("animators", {}).items():
                    anim_map[uid] = (animator.get("keyframes", []), t)
                break

    world = {}
    for uid in ordered:
        g = group_defs[uid]
        origin = g.get("origin", [0, 0, 0])
        base_rot = g.get("rotation", [0, 0, 0])
        pos = (0.0, 0.0, 0.0)
        d_rot = (0.0, 0.0, 0.0)
        scl = (1.0, 1.0, 1.0)
        if uid in anim_map:
            kfs, t = anim_map[uid]
            d_rot = sample_track(kfs, "rotation", t, (0.0, 0.0, 0.0))
            pos = sample_track(kfs, "position", t, (0.0, 0.0, 0.0))
            scl = sample_track(kfs, "scale", t, (1.0, 1.0, 1.0))
        local = mat_around_pivot(
            origin,
            (base_rot[0] + d_rot[0], base_rot[1] + d_rot[1], base_rot[2] + d_rot[2]),
            pos=pos,
            scl=scl,
        )
        puid = parent_of_group.get(uid)
        world[uid] = (world[puid] @ local) if (puid and puid in world) else local
    return world, group_defs, group_of_elem


def element_quads(elem):
    x0, y0, z0 = elem["from"]
    x1, y1, z1 = elem["to"]
    inf = float(elem.get("inflate", 0.0) or 0.0)
    x0, y0, z0 = x0 - inf, y0 - inf, z0 - inf
    x1, y1, z1 = x1 + inf, y1 + inf, z1 + inf
    faces = elem.get("faces", {})
    # 4 vertices ordered (TL, TR, BR, BL) in texture UV space for each face
    face_verts = {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }
    quads = []
    for fname, verts in face_verts.items():
        fd = faces.get(fname)
        if not fd or fd.get("texture") is None:
            continue
        uv = fd.get("uv", [0, 0, 1, 1])
        u0, v0, u1, v1 = uv
        uvs = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
        quads.append((fname, verts, uvs))
    return quads


def look_at_matrix(eye, target, up=(0.0, 1.0, 0.0)):
    eye = np.asarray(eye, dtype=np.float64)
    target = np.asarray(target, dtype=np.float64)
    up = np.asarray(up, dtype=np.float64)
    f = target - eye
    f = f / (np.linalg.norm(f) + 1e-12)
    s = np.cross(f, up)
    sn = np.linalg.norm(s)
    if sn < 1e-6:
        up = np.array([0.0, 0.0, 1.0])
        s = np.cross(f, up)
        sn = np.linalg.norm(s)
    s = s / (sn + 1e-12)
    u = np.cross(s, f)
    m = np.eye(4, dtype=np.float64)
    m[0, :3] = s
    m[1, :3] = u
    m[2, :3] = -f
    m[0, 3] = -np.dot(s, eye)
    m[1, 3] = -np.dot(u, eye)
    m[2, 3] = np.dot(f, eye)
    return m


def render_model_image(model, view="iso", anim_name=None, anim_time=0.0, size=512, label=None, clay=False, no_grid=False, bloom=True):
    tex, _ = load_embedded_texture(model)
    th, tw = tex.shape[:2]
    res_w = float(model.get("resolution", {}).get("width", tw) or tw)
    res_h = float(model.get("resolution", {}).get("height", th) or th)
    sx_uv, sy_uv = tw / res_w, th / res_h

    alpha_ch = tex[:, :, 3]
    has_translucent = (not clay) and bool(np.any((alpha_ch >= 16) & (alpha_ch < 235)))

    world_mats, group_defs, group_of_elem = build_group_world_matrices(model, anim_name, anim_time)

    # For hero45 comparison view, tilt weapon -45 deg around Z (pommel bottom-left -> tip top-right)
    hero_rot = mat_identity()
    if view == "hero45":
        pts0 = []
        for el in model.get("elements", []):
            if el.get("type", "cube") == "cube":
                pts0.extend([el["from"], el["to"]])
        if pts0:
            arr0 = np.array(pts0, dtype=np.float64)
            c0 = (arr0.min(axis=0) + arr0.max(axis=0)) * 0.5
            hero_rot = mat_around_pivot(c0, (0.0, 0.0, -45.0))

    # Collect transformed triangles & compute bounding box
    tris = []
    all_pts = []
    for elem in model.get("elements", []):
        if elem.get("type", "cube") != "cube":
            continue
        uid = elem.get("uuid")
        g_uid = group_of_elem.get(uid)
        g_name = group_defs[g_uid]["name"] if g_uid in group_defs else ""
        ename_l = elem.get("name", "").lower()
        is_glow = (not clay) and (
            g_name.startswith("glow_") or "glow" in ename_l or "core" in ename_l or "flame" in ename_l
        )
        g_mat = world_mats.get(g_uid, mat_identity())
        e_mat = mat_around_pivot(elem.get("origin", [0, 0, 0]), elem.get("rotation", [0, 0, 0]))
        m = hero_rot @ g_mat @ e_mat
        for fname, verts, uvs in element_quads(elem):
            w_verts = []
            for vx, vy, vz in verts:
                p = m @ np.array([vx, vy, vz, 1.0], dtype=np.float64)
                w_verts.append(p[:3])
                all_pts.append(p[:3])
            shade = 1.0 if (view == "hero45" and not clay) else (1.06 if is_glow else FACE_SHADE.get(fname, 0.85))
            if clay:
                shade = FACE_SHADE.get(fname, 0.85)
            tris.append((w_verts[0], w_verts[1], w_verts[2], uvs[0], uvs[1], uvs[2], shade, is_glow))
            tris.append((w_verts[0], w_verts[2], w_verts[3], uvs[0], uvs[2], uvs[3], shade, is_glow))

    # Studio background gradient
    yy, xx = np.mgrid[0:size, 0:size]
    grad = yy / float(max(1, size - 1))
    bg = np.zeros((size, size, 3), dtype=np.float32)
    if view == "hero45":
        bg[:, :, 0] = 24.0 + 10.0 * grad
        bg[:, :, 1] = 22.0 + 10.0 * grad
        bg[:, :, 2] = 30.0 + 12.0 * grad
    else:
        bg[:, :, 0] = 14.0 + 16.0 * grad
        bg[:, :, 1] = 12.0 + 14.0 * grad
        bg[:, :, 2] = 26.0 + 24.0 * grad
    cx, cy = size * 0.5, size * 0.48
    dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / (size * 0.72)
    spot = np.clip(1.0 - dist * 0.45, 0.65, 1.15)
    bg = np.clip(bg * spot[:, :, None], 0, 255)
    color_buf = bg.astype(np.uint8)
    z_buf = np.full((size, size), np.inf, dtype=np.float64)
    glow_buf = np.zeros((size, size, 3), dtype=np.float32) if (bloom and not clay) else None

    if not all_pts:
        return Image.fromarray(color_buf, "RGB")

    pts_arr = np.array(all_pts, dtype=np.float64)
    bmin = pts_arr.min(axis=0)
    bmax = pts_arr.max(axis=0)
    center = (bmin + bmax) * 0.5
    span = np.max(bmax - bmin)
    radius = max(span * (0.56 if view == "hero45" else 0.62), 6.0)

    view_dirs = {
        "front": np.array([0.0, 0.08, -1.0]),
        "hero45": np.array([0.0, 0.0, 1.0]),
        "back": np.array([0.0, 0.08, 1.0]),
        "right": np.array([1.0, 0.08, 0.0]),
        "left": np.array([-1.0, 0.08, 0.0]),
        "top": np.array([0.0, 1.0, -0.05]),
        "iso": np.array([0.72, 0.42, -0.78]),
    }
    vdir = view_dirs.get(view, view_dirs["iso"])
    vdir = vdir / np.linalg.norm(vdir)
    eye = center + vdir * (radius * 2.65)
    view_mat = look_at_matrix(eye, center)

    ortho_half = radius * (1.06 if view == "hero45" else 1.15)
    half_px = size * 0.5

    def project(p):
        cp = view_mat @ np.array([p[0], p[1], p[2], 1.0], dtype=np.float64)
        sx = (cp[0] / ortho_half) * (half_px * 0.90) + half_px
        sy = (-cp[1] / ortho_half) * (half_px * 0.90) + half_px
        depth = -cp[2]
        return sx, sy, depth

    # Subtle floor reference grid at y = min(0, bmin[1])
    if not no_grid and view != "hero45":
        floor_y = 0.0 if bmin[1] >= -1.0 else bmin[1]
        grid_img = Image.fromarray(color_buf, "RGB")
        draw = ImageDraw.Draw(grid_img, "RGBA")
        g_range = int(max(16, min(48, math.ceil(radius / 8.0) * 8)))
        step = 8
        for g in range(-g_range, g_range + 1, step):
            col = (120, 95, 165, 58) if g == 0 else (90, 82, 128, 30)
            p1, p2 = project((g, floor_y, -g_range)), project((g, floor_y, g_range))
            draw.line([(p1[0], p1[1]), (p2[0], p2[1])], fill=col, width=1)
            q1, q2 = project((-g_range, floor_y, g)), project((g_range, floor_y, g))
            draw.line([(q1[0], q1[1]), (q2[0], q2[1])], fill=col, width=1)
        color_buf = np.array(grid_img, dtype=np.uint8)

    clay_base = np.array([186.0, 174.0, 206.0], dtype=np.float32)

    # Pre-project triangles once for fast two-pass rasterization
    proj_tris = []
    for p0, p1, p2, uv0, uv1, uv2, shade, is_glow in tris:
        x0, y0, z0 = project(p0)
        x1, y1, z1 = project(p1)
        x2, y2, z2 = project(p2)
        min_x = max(0, int(math.floor(min(x0, x1, x2))))
        max_x = min(size - 1, int(math.ceil(max(x0, x1, x2))))
        min_y = max(0, int(math.floor(min(y0, y1, y2))))
        max_y = min(size - 1, int(math.ceil(max(y0, y1, y2))))
        if min_x > max_x or min_y > max_y:
            continue
        denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
        if abs(denom) < 1e-9:
            continue
        depth_c = (z0 + z1 + z2) / 3.0
        proj_tris.append((depth_c, x0, y0, z0, x1, y1, z1, x2, y2, z2, min_x, max_x, min_y, max_y, denom, uv0, uv1, uv2, shade, is_glow))

    # Pass 1: Opaque pixels (alpha >= 235; or >= 16 when clay or fully opaque texture)
    opaque_thresh = 16 if (clay or not has_translucent) else 235
    trans_tris = []
    for pt in proj_tris:
        (depth_c, x0, y0, z0, x1, y1, z1, x2, y2, z2, min_x, max_x, min_y, max_y, denom, uv0, uv1, uv2, shade, is_glow) = pt
        gy, gx = np.mgrid[min_y:max_y + 1, min_x:max_x + 1]
        px = gx + 0.5
        py = gy + 0.5
        w0 = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) / denom
        w1 = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) / denom
        w2 = 1.0 - w0 - w1
        inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
        if not np.any(inside):
            continue

        z = w0 * z0 + w1 * z1 + w2 * z2
        z_slice = z_buf[min_y:max_y + 1, min_x:max_x + 1]
        mask = inside & (z < z_slice)
        if not np.any(mask):
            continue

        u = (w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]) * sx_uv
        v = (w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]) * sy_uv
        ui = np.clip(np.floor(u).astype(np.int32), 0, tw - 1)
        vi = np.clip(np.floor(v).astype(np.int32), 0, th - 1)
        rgba = tex[vi, ui]
        alpha = rgba[:, :, 3]

        if has_translucent and np.any(inside & (alpha >= 16) & (alpha < 235)):
            trans_tris.append((depth_c, min_x, max_x, min_y, max_y, inside, z, rgba, alpha, shade, is_glow))

        final_mask = mask & (alpha >= opaque_thresh)
        if not np.any(final_mask):
            continue

        z_slice[final_mask] = z[final_mask]
        c_slice = color_buf[min_y:max_y + 1, min_x:max_x + 1]
        if clay:
            c_slice[final_mask] = np.clip(clay_base * shade, 0, 255).astype(np.uint8)
        else:
            rgb = rgba[final_mask, :3].astype(np.float32) * shade
            if is_glow:
                rgb = rgb + np.array([3.0, 1.0, 5.0], dtype=np.float32)
            rgb_clamped = np.clip(rgb, 0, 255)
            c_slice[final_mask] = rgb_clamped.astype(np.uint8)
            if glow_buf is not None:
                lum = 0.299 * rgb_clamped[:, 0] + 0.587 * rgb_clamped[:, 1] + 0.114 * rgb_clamped[:, 2]
                gmask = (lum > 218.0) if is_glow else (lum > 232.0)
                if np.any(gmask):
                    g_slice = glow_buf[min_y:max_y + 1, min_x:max_x + 1]
                    ys_m, xs_m = np.where(final_mask)
                    sel_y, sel_x = ys_m[gmask], xs_m[gmask]
                    boost = ((lum[gmask] - 210.0) / 45.0).clip(0.0, 1.0)[:, None]
                    g_slice[sel_y, sel_x] = np.maximum(g_slice[sel_y, sel_x], rgb_clamped[gmask] * boost)

    # Pass 2: Translucent pixels sorted back-to-front (largest depth_c first, no z-write)
    if trans_tris:
        trans_tris.sort(key=lambda item: item[0], reverse=True)
        for (_, min_x, max_x, min_y, max_y, inside, z, rgba, alpha, shade, is_glow) in trans_tris:
            z_slice = z_buf[min_y:max_y + 1, min_x:max_x + 1]
            tmask = inside & (z < z_slice) & (alpha >= 16) & (alpha < 235)
            if not np.any(tmask):
                continue
            a = (alpha[tmask].astype(np.float32) / 255.0)[:, None]
            src = rgba[tmask, :3].astype(np.float32) * shade
            c_slice = color_buf[min_y:max_y + 1, min_x:max_x + 1]
            dst = c_slice[tmask].astype(np.float32)
            if is_glow:
                blended = np.clip(dst * (1.0 - a * 0.85) + src * a * 1.03, 0.0, 255.0)
            else:
                blended = np.clip(src * a + dst * (1.0 - a), 0.0, 255.0)
            c_slice[tmask] = blended.astype(np.uint8)
            if glow_buf is not None:
                lum = 0.299 * src[:, 0] + 0.587 * src[:, 1] + 0.114 * src[:, 2]
                gmask = lum > 188.0
                if np.any(gmask):
                    g_slice = glow_buf[min_y:max_y + 1, min_x:max_x + 1]
                    ys_m, xs_m = np.where(tmask)
                    sel_y, sel_x = ys_m[gmask], xs_m[gmask]
                    strength = (a[gmask] * ((lum[gmask] - 180.0) / 75.0).clip(0.0, 1.0)[:, None])
                    g_slice[sel_y, sel_x] = np.maximum(g_slice[sel_y, sel_x], src[gmask] * strength)

    # Subtle emissive bloom
    if glow_buf is not None and glow_buf.max() > 1.0:
        blur_r = max(3, size // 110)
        glow_img = Image.fromarray(np.clip(glow_buf, 0, 255).astype(np.uint8), "RGB")
        blurred = np.asarray(glow_img.filter(ImageFilter.GaussianBlur(radius=blur_r)), dtype=np.float32)
        color_buf = np.clip(color_buf.astype(np.float32) + blurred * 0.18, 0.0, 255.0).astype(np.uint8)

    img = Image.fromarray(color_buf, "RGB")
    if label:
        d = ImageDraw.Draw(img, "RGBA")
        d.rectangle([0, 0, size, 28], fill=(10, 8, 18, 200))
        d.text((10, 7), label, fill=(232, 212, 255, 255))
    return img


def make_contact_sheet(model_path, out_path, anim_arg=None, times_arg=None, panel_size=384):
    model = json.load(open(model_path, encoding="utf-8"))
    panels = [
        ("Front (-Z)", "front", None, 0.0),
        ("Right (+X)", "right", None, 0.0),
        ("Back (+Z)", "back", None, 0.0),
        ("3/4 Iso", "iso", None, 0.0),
    ]
    if anim_arg:
        times = [float(x) for x in (times_arg.split(",") if times_arg else ["0.2", "0.5"])]
        for anim_name in anim_arg.split(","):
            anim_name = anim_name.strip()
            for t in times:
                panels.append((f"{anim_name} @ {t:.2f}s", "iso", anim_name, t))
    cols = 4 if len(panels) >= 4 else len(panels)
    rows = math.ceil(len(panels) / cols)
    sheet = Image.new("RGB", (cols * panel_size, rows * panel_size + 42), (12, 10, 22))
    d = ImageDraw.Draw(sheet)
    title = f"{Path(model_path).name}  |  {len(model.get('elements', []))} cubes, {len(model.get('groups', []))} bones, {len(model.get('animations', []))} anims"
    d.text((14, 12), title, fill=(224, 170, 255))
    for i, (lbl, vw, an, tm) in enumerate(panels):
        im = render_model_image(model, view=vw, anim_name=an, anim_time=tm, size=panel_size, label=lbl)
        r, c = divmod(i, cols)
        sheet.paste(im, (c * panel_size, 42 + r * panel_size))
    os.makedirs(os.path.dirname(out_path) or ".", exist_ok=True)
    sheet.save(out_path)
    return out_path


# ---------------------------------------------------------------------------
# Held / Display Context QA Renderer (1st-person, 3rd-person 1.8b, GUI, 3/4)
# ---------------------------------------------------------------------------
def _java_item_to_bbmodel(item_json, item_path, texture_png=None):
    """Convert a Minecraft Java item model JSON into an internal bbmodel-like dict for display rendering."""
    tw, th = item_json.get("texture_size", [16, 16])
    # Resolve texture PNG
    tex_img = None
    if texture_png and Path(texture_png).exists():
        tex_img = Image.open(texture_png).convert("RGBA")
    else:
        tex_ref = (item_json.get("textures") or {}).get("0") or (item_json.get("textures") or {}).get("layer0")
        if tex_ref and ":" in tex_ref:
            tns, tpath = tex_ref.split(":", 1)
            # Walk up from item_path to locate assets/<ns>/textures/<tpath>.png
            p = Path(item_path).resolve()
            for parent in [p.parent, *p.parents]:
                cand = parent / "assets" / tns / "textures" / f"{tpath}.png"
                if cand.exists():
                    tex_img = Image.open(cand).convert("RGBA")
                    break
                if parent.name == "assets":
                    cand2 = parent / tns / "textures" / f"{tpath}.png"
                    if cand2.exists():
                        tex_img = Image.open(cand2).convert("RGBA")
                        break
    if tex_img is None:
        tex_img = Image.new("RGBA", (int(tw), int(th)), (180, 140, 220, 255))
    buf = io.BytesIO()
    tex_img.save(buf, format="PNG")
    src = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

    elements = []
    for idx, el in enumerate(item_json.get("elements", [])):
        rot_obj = el.get("rotation")
        rot = [0.0, 0.0, 0.0]
        origin = [8.0, 8.0, 8.0]
        if rot_obj:
            axis = rot_obj.get("axis", "x")
            ang = float(rot_obj.get("angle", 0.0))
            if axis in "xyz":
                rot["xyz".index(axis)] = ang
            origin = [float(v) for v in rot_obj.get("origin", [8, 8, 8])]
        faces = {}
        for fname in ALL_FACES:
            fd = (el.get("faces") or {}).get(fname)
            if not fd:
                faces[fname] = {"uv": [0, 0, 0, 0], "texture": None}
            else:
                u0, v0, u1, v1 = fd.get("uv", [0, 0, 16, 16])
                faces[fname] = {
                    "uv": [u0 * tw / 16.0, v0 * th / 16.0, u1 * tw / 16.0, v1 * th / 16.0],
                    "texture": 0,
                }
        elements.append({
            "name": el.get("name", f"el_{idx}"),
            "type": "cube",
            "uuid": f"el_{idx}",
            "from": [float(v) for v in el["from"]],
            "to": [float(v) for v in el["to"]],
            "origin": origin,
            "rotation": rot,
            "faces": faces,
            "light_emission": int(el.get("light_emission", 0) or 0),
        })

    return {
        "name": Path(item_path).stem,
        "resolution": {"width": tw, "height": th},
        "elements": elements,
        "groups": [],
        "outliner": [e["uuid"] for e in elements],
        "textures": [{"source": src}],
        "display": item_json.get("display", {}),
    }


def _load_model_for_display(path, preset="spear_melee", texture_png=None):
    raw = json.load(open(path, encoding="utf-8"))
    if "textures" in raw and isinstance(raw["textures"], dict):
        # Java item model JSON
        model = _java_item_to_bbmodel(raw, path, texture_png=texture_png)
        display_cfg = raw.get("display") or DISPLAY_PRESETS.get(preset, DISPLAY_PRESETS["spear_melee"])
    else:
        model = raw
        display_cfg = raw.get("display") or DISPLAY_PRESETS.get(preset, DISPLAY_PRESETS["spear_melee"])
        if texture_png and Path(texture_png).exists():
            img = Image.open(texture_png).convert("RGBA")
            buf = io.BytesIO()
            img.save(buf, format="PNG")
            model = dict(model)
            model["textures"] = [{"source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")}]
    return model, display_cfg


def _display_transform_matrix(cfg):
    rot = cfg.get("rotation", [0.0, 0.0, 0.0])
    trans = cfg.get("translation", [0.0, 0.0, 0.0])
    scl = cfg.get("scale", [1.0, 1.0, 1.0])
    return (
        mat_translate(trans[0], trans[1], trans[2])
        @ mat_rot_euler_xyz(rot[0], rot[1], rot[2])
        @ mat_scale(scl[0], scl[1], scl[2])
        @ mat_translate(-8.0, -8.0, -8.0)
    )


def _rasterize_tris(tris, tex, res_w, res_h, width, height, project_fn, color_buf, z_buf, mask_buf=None):
    th, tw = tex.shape[:2]
    sx_uv, sy_uv = tw / res_w, th / res_h
    alpha_ch = tex[:, :, 3]
    has_translucent = bool(np.any((alpha_ch >= 16) & (alpha_ch < 235)))
    opaque_thresh = 235 if has_translucent else 16
    trans_tris = []

    for p0, p1, p2, uv0, uv1, uv2, shade, emit in tris:
        x0, y0, z0 = project_fn(p0)
        x1, y1, z1 = project_fn(p1)
        x2, y2, z2 = project_fn(p2)
        if z0 is None or z1 is None or z2 is None:
            continue
        min_x = max(0, int(math.floor(min(x0, x1, x2))))
        max_x = min(width - 1, int(math.ceil(max(x0, x1, x2))))
        min_y = max(0, int(math.floor(min(y0, y1, y2))))
        max_y = min(height - 1, int(math.ceil(max(y0, y1, y2))))
        if min_x > max_x or min_y > max_y:
            continue
        denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
        if abs(denom) < 1e-9:
            continue
        gy, gx = np.mgrid[min_y:max_y + 1, min_x:max_x + 1]
        px = gx + 0.5
        py = gy + 0.5
        w0 = ((y1 - y2) * (px - x2) + (x2 - x1) * (py - y2)) / denom
        w1 = ((y2 - y0) * (px - x2) + (x0 - x2) * (py - y2)) / denom
        w2 = 1.0 - w0 - w1
        inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
        if not np.any(inside):
            continue
        z = w0 * z0 + w1 * z1 + w2 * z2
        z_slice = z_buf[min_y:max_y + 1, min_x:max_x + 1]
        mask = inside & (z < z_slice)
        if not np.any(mask):
            continue
        u = (w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]) * sx_uv
        v = (w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]) * sy_uv
        ui = np.clip(np.floor(u).astype(np.int32), 0, tw - 1)
        vi = np.clip(np.floor(v).astype(np.int32), 0, th - 1)
        rgba = tex[vi, ui]
        alpha = rgba[:, :, 3]
        if has_translucent and np.any(inside & (alpha >= 16) & (alpha < 235)):
            trans_tris.append(((z0 + z1 + z2) / 3.0, min_x, max_x, min_y, max_y, inside, z, rgba, alpha, shade, emit))
        fmask = mask & (alpha >= opaque_thresh)
        if not np.any(fmask):
            continue
        z_slice[fmask] = z[fmask]
        c_slice = color_buf[min_y:max_y + 1, min_x:max_x + 1]
        eff_shade = 1.0 if emit else shade
        c_slice[fmask] = np.clip(rgba[fmask, :3].astype(np.float32) * eff_shade, 0, 255).astype(np.uint8)
        if mask_buf is not None:
            mask_buf[min_y:max_y + 1, min_x:max_x + 1][fmask] = True

    if trans_tris:
        trans_tris.sort(key=lambda item: item[0], reverse=True)
        for _, min_x, max_x, min_y, max_y, inside, z, rgba, alpha, shade, emit in trans_tris:
            z_slice = z_buf[min_y:max_y + 1, min_x:max_x + 1]
            tmask = inside & (z < z_slice) & (alpha >= 16) & (alpha < 235)
            if not np.any(tmask):
                continue
            a = (alpha[tmask].astype(np.float32) / 255.0)[:, None]
            eff_shade = 1.0 if emit else shade
            src = rgba[tmask, :3].astype(np.float32) * eff_shade
            c_slice = color_buf[min_y:max_y + 1, min_x:max_x + 1]
            dst = c_slice[tmask].astype(np.float32)
            c_slice[tmask] = np.clip(src * a + dst * (1.0 - a), 0, 255).astype(np.uint8)
            if mask_buf is not None:
                mask_buf[min_y:max_y + 1, min_x:max_x + 1][tmask] = True


def _collect_tris(model, extra_mat, world_mats=None, group_defs=None, group_of_elem=None):
    if world_mats is None:
        world_mats, group_defs, group_of_elem = build_group_world_matrices(model)
    tris = []
    pts = []
    for elem in model.get("elements", []):
        if elem.get("type", "cube") != "cube":
            continue
        uid = elem.get("uuid")
        g_uid = group_of_elem.get(uid)
        g_name = group_defs[g_uid].get("name", "") if g_uid in group_defs else ""
        ename_l = (elem.get("name") or "").lower()
        emit = bool(elem.get("light_emission", 0)) or g_name.startswith("glow_") or any(
            kw in ename_l for kw in EMISSIVE_KEYWORDS
        )
        m = extra_mat @ world_mats.get(g_uid, mat_identity()) @ mat_around_pivot(
            elem.get("origin", [0, 0, 0]), elem.get("rotation", [0, 0, 0])
        )
        for fname, verts, uvs in element_quads(elem):
            wv = []
            for vx, vy, vz in verts:
                p = m @ np.array([vx, vy, vz, 1.0], dtype=np.float64)
                wv.append(p[:3])
                pts.append(p[:3])
            shade = FACE_SHADE.get(fname, 0.85)
            tris.append((wv[0], wv[1], wv[2], uvs[0], uvs[1], uvs[2], shade, emit))
            tris.append((wv[0], wv[2], wv[3], uvs[0], uvs[2], uvs[3], shade, emit))
    return tris, pts


def _append_solid_box(tris_out, x0, y0, z0, x1, y1, z1, rgb, alpha=255):
    """Helper to append a flat-colored reference box (player silhouette / sleeve) as triangles."""
    pass  # kept lightweight; player silhouette drawn via dedicated solid rasterizer below


def _rasterize_solid_box(x0, y0, z0, x1, y1, z1, base_rgb, project_fn, color_buf, z_buf, width, height):
    faces = {
        "north": ([(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)], 0.88),
        "south": ([(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)], 0.82),
        "east":  ([(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)], 0.74),
        "west":  ([(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)], 0.78),
        "up":    ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], 1.00),
        "down":  ([(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], 0.58),
    }
    col_base = np.array(base_rgb, dtype=np.float32)
    for _, (verts, sh) in faces.items():
        col = np.clip(col_base * sh, 0, 255).astype(np.uint8)
        for p0, p1, p2 in ((verts[0], verts[1], verts[2]), (verts[0], verts[2], verts[3])):
            x0p, y0p, z0p = project_fn(p0)
            x1p, y1p, z1p = project_fn(p1)
            x2p, y2p, z2p = project_fn(p2)
            if z0p is None or z1p is None or z2p is None:
                continue
            min_x = max(0, int(math.floor(min(x0p, x1p, x2p))))
            max_x = min(width - 1, int(math.ceil(max(x0p, x1p, x2p))))
            min_y = max(0, int(math.floor(min(y0p, y1p, y2p))))
            max_y = min(height - 1, int(math.ceil(max(y0p, y1p, y2p))))
            if min_x > max_x or min_y > max_y:
                continue
            denom = (y1p - y2p) * (x0p - x2p) + (x2p - x1p) * (y0p - y2p)
            if abs(denom) < 1e-9:
                continue
            gy, gx = np.mgrid[min_y:max_y + 1, min_x:max_x + 1]
            px, py = gx + 0.5, gy + 0.5
            w0 = ((y1p - y2p) * (px - x2p) + (x2p - x1p) * (py - y2p)) / denom
            w1 = ((y2p - y0p) * (px - x2p) + (x0p - x2p) * (py - y2p)) / denom
            w2 = 1.0 - w0 - w1
            inside = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
            if not np.any(inside):
                continue
            z = w0 * z0p + w1 * z1p + w2 * z2p
            z_slice = z_buf[min_y:max_y + 1, min_x:max_x + 1]
            mask = inside & (z < z_slice)
            if np.any(mask):
                z_slice[mask] = z[mask]
                color_buf[min_y:max_y + 1, min_x:max_x + 1][mask] = col


def render_display_image(model, display_cfg, slot="firstperson_righthand", size=384, label=None):
    """Render a weapon inside a realistic Minecraft display context (1st-person crosshair, 3rd-person 1.8b player, GUI)."""
    tex, _ = load_embedded_texture(model)
    res_w = float(model.get("resolution", {}).get("width", tex.shape[1]) or tex.shape[1])
    res_h = float(model.get("resolution", {}).get("height", tex.shape[0]) or tex.shape[0])
    slot_cfg = display_cfg.get(slot) or DISPLAY_PRESETS["spear_melee"].get(slot, {})

    if slot == "firstperson_righthand":
        w, h = size, int(size * 9 / 16)
        canvas = np.zeros((h, w, 3), dtype=np.uint8)
        yy = np.linspace(0.0, 1.0, h)[:, None]
        # Subtle MC horizon sky -> ground gradient so crosshair & bright edges read clearly
        sky = yy < 0.56
        canvas[:, :, 0] = np.where(sky, 92 + 52 * yy, 68 + 20 * (yy - 0.56)).astype(np.uint8)
        canvas[:, :, 1] = np.where(sky, 118 + 48 * yy, 92 + 16 * (yy - 0.56)).astype(np.uint8)
        canvas[:, :, 2] = np.where(sky, 168 + 38 * yy, 66 + 12 * (yy - 0.56)).astype(np.uint8)
        z_buf = np.full((h, w), np.inf, dtype=np.float64)
        weapon_mask = np.zeros((h, w), dtype=bool)

        # Minecraft first-person hand anchor sits bottom-right in camera space (-Z forward)
        hand_anchor = mat_translate(9.0, -7.2, -16.0)
        dmat = hand_anchor @ _display_transform_matrix(slot_cfg)
        tris, _ = _collect_tris(model, dmat)
        f_len = w * 0.78

        def proj_fp(p):
            z = -p[2]
            if z < 0.8:
                return 0.0, 0.0, None
            sx = (p[0] / z) * f_len + w * 0.5
            sy = (-p[1] / z) * f_len + h * 0.5
            return sx, sy, z

        # Right-hand sleeve/fist anchor
        _rasterize_solid_box(7.0, -13.0, -18.0, 11.0, -5.5, -14.0, (196, 152, 124), proj_fp, canvas, z_buf, w, h)
        _rasterize_tris(tris, tex, res_w, res_h, w, h, proj_fp, canvas, z_buf, mask_buf=weapon_mask)

        # Compute crosshair occlusion inside center 24x24 box (scaled proportionally)
        box_r = max(8, int(round(12 * size / 384.0)))
        cx, cy = w // 2, h // 2
        patch = weapon_mask[max(0, cy - box_r):cy + box_r, max(0, cx - box_r):cx + box_r]
        occ_pct = (100.0 * float(patch.sum()) / max(1, patch.size))
        status = "BLOCKED" if occ_pct >= 12.0 else "CLEAR"
        badge_col = (220, 64, 64, 230) if status == "BLOCKED" else (52, 184, 112, 230)

        # Frame onto square panel with dark letterbox margins so 2x2 sheet stays uniform
        out = Image.new("RGB", (size, size), (14, 12, 22))
        fp_img = Image.fromarray(canvas, "RGB")
        fd = ImageDraw.Draw(fp_img, "RGBA")
        # Draw Minecraft crosshair (+)
        cr = max(5, int(round(7 * size / 384.0)))
        fd.line([(cx - cr, cy), (cx + cr, cy)], fill=(255, 255, 255, 220), width=2)
        fd.line([(cx, cy - cr), (cx, cy + cr)], fill=(255, 255, 255, 220), width=2)
        fd.rectangle([cx - box_r, cy - box_r, cx + box_r, cy + box_r], outline=(255, 255, 255, 85), width=1)
        out.paste(fp_img, (0, (size - h) // 2))
        od = ImageDraw.Draw(out, "RGBA")
        od.rectangle([0, 0, size, 26], fill=(10, 8, 18, 215))
        od.text((10, 6), label or "1st-Person Righthand", fill=(232, 212, 255, 255))
        od.rectangle([size - 138, size - 28, size - 8, size - 6], fill=badge_col)
        od.text((size - 130, size - 23), f"{status} ({occ_pct:.1f}%)", fill=(255, 255, 255, 255))
        return out

    if slot == "thirdperson_righthand":
        # Proportional 1.8-block player silhouette (28.8 BB units tall; feet y=0, hand y=14)
        canvas = np.zeros((size, size, 3), dtype=np.uint8)
        yy = np.linspace(0.0, 1.0, size)[:, None]
        canvas[:, :, 0] = (20 + 18 * yy).astype(np.uint8)
        canvas[:, :, 1] = (20 + 20 * yy).astype(np.uint8)
        canvas[:, :, 2] = (34 + 28 * yy).astype(np.uint8)
        z_buf = np.full((size, size), np.inf, dtype=np.float64)

        hand_mat = mat_translate(-6.0, 13.5, -2.5) @ mat_rot_x(-70.0) @ _display_transform_matrix(slot_cfg)
        tris, pts = _collect_tris(model, hand_mat)
        # Include player bounds in framing
        all_pts = list(pts) + [[-10, 0, -6], [10, 32, 6]]
        arr = np.array(all_pts, dtype=np.float64)
        bmin, bmax = arr.min(axis=0), arr.max(axis=0)
        center = (bmin + bmax) * 0.5
        span = max(float(np.max(bmax - bmin)), 36.0)
        vdir = np.array([0.82, 0.25, -0.58], dtype=np.float64)
        vdir /= np.linalg.norm(vdir)
        view_mat = look_at_matrix(center + vdir * (span * 2.2), center)
        ortho = span * 0.62
        half = size * 0.5

        def proj_tp(p):
            cp = view_mat @ np.array([p[0], p[1], p[2], 1.0], dtype=np.float64)
            return (cp[0] / ortho) * (half * 0.88) + half, (-cp[1] / ortho) * (half * 0.88) + half, -cp[2]

        # Legs, torso, head, arms (standard Steve proportions in BB units)
        _rasterize_solid_box(-4, 0, -2, 0, 12, 2, (62, 74, 122), proj_tp, canvas, z_buf, size, size)
        _rasterize_solid_box(0, 0, -2, 4, 12, 2, (56, 68, 114), proj_tp, canvas, z_buf, size, size)
        _rasterize_solid_box(-4, 12, -2, 4, 24, 2, (66, 138, 152), proj_tp, canvas, z_buf, size, size)
        _rasterize_solid_box(-4, 24, -4, 4, 32, 4, (196, 152, 124), proj_tp, canvas, z_buf, size, size)
        _rasterize_solid_box(4, 12, -2, 8, 24, 2, (196, 152, 124), proj_tp, canvas, z_buf, size, size)
        _rasterize_solid_box(-8, 18, -6, -4, 24, 2, (196, 152, 124), proj_tp, canvas, z_buf, size, size)
        _rasterize_tris(tris, tex, res_w, res_h, size, size, proj_tp, canvas, z_buf)

        img = Image.fromarray(canvas, "RGB")
        d = ImageDraw.Draw(img, "RGBA")
        d.rectangle([0, 0, size, 26], fill=(10, 8, 18, 215))
        d.text((10, 6), label or "3rd-Person (1.8b Player)", fill=(232, 212, 255, 255))
        h_blk = (bmax[1] - bmin[1]) / 16.0
        d.rectangle([8, size - 26, 146, size - 6], fill=(12, 10, 24, 210))
        d.text((14, size - 22), f"span ~{h_blk:.1f} blk", fill=(210, 224, 255, 255))
        return img

    if slot == "gui":
        canvas = np.full((size, size, 3), 38, dtype=np.uint8)
        slot_sz = int(size * 0.66)
        sx0 = (size - slot_sz) // 2
        sy0 = (size - slot_sz) // 2
        base_img = Image.fromarray(canvas, "RGB")
        bd = ImageDraw.Draw(base_img)
        # Classic MC inventory slot bevel
        bd.rectangle([sx0 - 4, sy0 - 4, sx0 + slot_sz + 4, sy0 + slot_sz + 4], fill=(55, 55, 55))
        bd.rectangle([sx0, sy0, sx0 + slot_sz, sy0 + slot_sz], fill=(139, 139, 139))
        bd.line([(sx0, sy0 + slot_sz), (sx0 + slot_sz, sy0 + slot_sz)], fill=(255, 255, 255), width=2)
        bd.line([(sx0 + slot_sz, sy0), (sx0 + slot_sz, sy0 + slot_sz)], fill=(255, 255, 255), width=2)
        canvas = np.array(base_img, dtype=np.uint8)
        z_buf = np.full((size, size), np.inf, dtype=np.float64)

        dmat = _display_transform_matrix(slot_cfg)
        tris, _ = _collect_tris(model, dmat)
        ortho = 8.0
        half = slot_sz * 0.5
        cx, cy = size * 0.5, size * 0.5

        def proj_gui(p):
            return (p[0] / ortho) * half + cx, (-p[1] / ortho) * half + cy, -p[2]

        _rasterize_tris(tris, tex, res_w, res_h, size, size, proj_gui, canvas, z_buf)
        img = Image.fromarray(canvas, "RGB")
        d = ImageDraw.Draw(img, "RGBA")
        d.rectangle([0, 0, size, 26], fill=(10, 8, 18, 215))
        d.text((10, 6), label or "GUI Inventory Slot", fill=(232, 212, 255, 255))
        return img

    # Fallback: 3/4 closeup iso or ground
    im = render_model_image(model, view="iso", size=size, label=label or slot, no_grid=False, bloom=True)
    return im


def make_display_sheet(path, out_path, preset="spear_melee", texture_png=None, panel_size=384):
    model, display_cfg = _load_model_for_display(path, preset=preset, texture_png=texture_png)
    p1 = render_display_image(model, display_cfg, slot="firstperson_righthand", size=panel_size, label="1st-Person Righthand")
    p2 = render_display_image(model, display_cfg, slot="thirdperson_righthand", size=panel_size, label="3rd-Person (1.8b Player)")
    p3 = render_display_image(model, display_cfg, slot="gui", size=panel_size, label="GUI Inventory Slot")
    p4 = render_model_image(model, view="iso", size=panel_size, label="3/4 Iso Closeup", no_grid=False, bloom=True)

    sheet = Image.new("RGB", (panel_size * 2, panel_size * 2 + 40), (12, 10, 22))
    d = ImageDraw.Draw(sheet)
    d.text((14, 12), f"DISPLAY QA  |  {Path(path).name}  |  preset={preset}", fill=(224, 170, 255))
    sheet.paste(p1, (0, 40))
    sheet.paste(p2, (panel_size, 40))
    sheet.paste(p3, (0, 40 + panel_size))
    sheet.paste(p4, (panel_size, 40 + panel_size))
    os.makedirs(os.path.dirname(out_path) or ".", exist_ok=True)
    sheet.save(out_path)
    return out_path


# ---------------------------------------------------------------------------
# Validation (mc_lint + animation + BetterModel tag checks)
# ---------------------------------------------------------------------------
def validate_bbmodel(model_path, tier="weapon", target="display", vfx=False, flying=False, strict_rig=False):
    errors, warns = [], []
    with open(model_path, encoding="utf-8") as f:
        m = json.load(f)

    # 1. Run mc_lint.py checks (FAIL LOUDLY if missing — never silently report CLEAN!)
    lint_py = resolve_script("mc_lint.py")
    if lint_py is None:
        errors.append("mc_lint.py not found next to bbmodel_studio.py — cannot certify model")
    else:
        cmd = [sys.executable, str(lint_py), str(model_path), "--tier", tier, "--target", target, "--json"]
        if flying:
            cmd.append("--flying")
        if strict_rig:
            cmd.append("--strict-rig")
        proc = subprocess.run(cmd, capture_output=True, text=True)
        try:
            lint_data = json.loads(proc.stdout)
            for item in lint_data.get("issues", []):
                msg = item["msg"]
                if vfx and item["level"] == "WARN" and msg.startswith("missing clips:"):
                    continue
                if vfx and item["level"] == "WARN" and "should rest on y=0" in msg:
                    continue
                (errors if item["level"] == "ERROR" else warns).append(msg)
        except Exception as exc:
            errors.append(f"mc_lint execution failed: {exc} {proc.stderr.strip()}")

    # 2. Validate animations & BetterModel bone hierarchy
    group_defs, _, group_of_elem, _ = parse_bbmodel_groups(m)
    valid_group_uuids = set(group_defs.keys())
    recognized_tags = []
    for uid, g in group_defs.items():
        name = g.get("name", "")
        if any(name == p or name.startswith(p) for p in BETTERMODEL_TAG_PREFIXES):
            recognized_tags.append(name)

    for el in m.get("elements", []):
        if el.get("uuid") not in group_of_elem and group_defs:
            warns.append(f"element '{el.get('name')}' is not inside any bone group")

    for an in m.get("animations", []):
        an_name = an.get("name", "<unnamed>")
        length = float(an.get("length", -1))
        if length <= 0:
            errors.append(f"animation '{an_name}' has invalid length {length}")
        for bone_uid, animator in an.get("animators", {}).items():
            if bone_uid not in valid_group_uuids:
                errors.append(f"animation '{an_name}' references missing bone uuid '{bone_uid}'")
            for kf in animator.get("keyframes", []):
                kt = kf.get("time", -1)
                if not isinstance(kt, (int, float)) or kt < 0:
                    errors.append(f"animation '{an_name}' has negative/invalid keyframe time {kt}")
                dps = kf.get("data_points", [])
                if not dps:
                    errors.append(f"animation '{an_name}' keyframe missing data_points")
                else:
                    for axis in ("x", "y", "z"):
                        val = dps[0].get(axis, 0)
                        try:
                            float(val)
                        except (TypeError, ValueError):
                            errors.append(f"animation '{an_name}' non-numeric {axis}='{val}'")

    # 3. Ensure texture is embedded and non-empty
    if not m.get("textures") or not m["textures"][0].get("source", "").startswith("data:image/png;base64,"):
        errors.append("missing embedded PNG texture in textures[0].source")

    return {
        "file": str(model_path),
        "cubes": len([e for e in m.get("elements", []) if e.get("type", "cube") == "cube"]),
        "bones": len(group_defs),
        "animations": len(m.get("animations", [])),
        "bettermodel_tags": recognized_tags,
        "errors": errors,
        "warnings": warns,
    }


def export_java_item(model_path, out_path, texture_ref, preset="spear_melee", auto_grip=False, emissive_light=15):
    m = json.load(open(model_path, encoding="utf-8"))
    tw = m["resolution"]["width"]
    th = m["resolution"]["height"]
    group_defs, _, group_of_elem, _ = parse_bbmodel_groups(m)
    display_block = compute_grip_display(m, preset) if auto_grip else copy.deepcopy(
        DISPLAY_PRESETS.get(preset, DISPLAY_PRESETS["spear_melee"])
    )
    out = {
        "credit": "Generated by MythicExpansion bbmodel_studio.py (Linux cloud pipeline)",
        "texture_size": [tw, th],
        "textures": {
            "0": texture_ref,
            "particle": texture_ref,
        },
        "elements": [],
        "display": display_block,
    }
    for e in m.get("elements", []):
        if e.get("type", "cube") != "cube":
            continue
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": {}}
        g_uid = group_of_elem.get(e.get("uuid"))
        g_name = (group_defs.get(g_uid, {}).get("name") or "").lower()
        ename_l = (e.get("name") or "").lower()
        if emissive_light and (g_name.startswith("glow_") or any(kw in ename_l for kw in EMISSIVE_KEYWORDS)):
            el["light_emission"] = int(emissive_light)
        r = e.get("rotation", [0, 0, 0])
        nz = [(i, v) for i, v in enumerate(r) if abs(v) > 1e-6]
        if len(nz) > 1:
            raise ValueError(f"{e['name']}: multi-axis rotation {r} invalid for Java item JSON")
        if nz:
            i, v = nz[0]
            el["rotation"] = {"angle": v, "axis": "xyz"[i], "origin": e["origin"]}
        for fname, fd in e["faces"].items():
            if fd.get("texture") is None:
                continue
            u = fd["uv"]
            el["faces"][fname] = {
                "uv": [round(u[0] * 16.0 / tw, 4), round(u[1] * 16.0 / th, 4),
                       round(u[2] * 16.0 / tw, 4), round(u[3] * 16.0 / th, 4)],
                "texture": "#0",
            }
        if el["faces"]:
            out["elements"].append(el)
    os.makedirs(os.path.dirname(out_path) or ".", exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(out, f, indent=2)
    return out_path


def _extract_item_model_refs(node):
    """Recursively gather model references from modern Vanilla items/*.json (model, select, condition, range_dispatch, composite)."""
    refs = []
    if isinstance(node, dict):
        if node.get("type") == "minecraft:model" and isinstance(node.get("model"), str):
            refs.append(node["model"])
        for key in ("model", "on_true", "on_false", "fallback"):
            if key in node:
                if isinstance(node[key], dict):
                    refs.extend(_extract_item_model_refs(node[key]))
                elif isinstance(node[key], str) and key == "model" and node.get("type") != "minecraft:model":
                    refs.append(node[key])
        for case in node.get("cases", []) or []:
            if isinstance(case, dict) and "model" in case:
                refs.extend(_extract_item_model_refs(case["model"]))
        for entry in node.get("entries", []) or []:
            if isinstance(entry, dict) and "model" in entry:
                refs.extend(_extract_item_model_refs(entry["model"]))
        for sub in node.get("models", []) or []:
            refs.extend(_extract_item_model_refs(sub))
    elif isinstance(node, list):
        for item in node:
            refs.extend(_extract_item_model_refs(item))
    return refs


def validate_pack(pack_dir):
    root = Path(pack_dir)
    errors, warns = [], []

    # 1. Resource pack mcmeta & items & models & textures
    rp = root / "resourcepack"
    mcmeta = rp / "pack.mcmeta"
    if not mcmeta.exists():
        errors.append("Missing resourcepack/pack.mcmeta")
    else:
        try:
            data = json.load(open(mcmeta, encoding="utf-8"))
            pinfo = data.get("pack")
            if not isinstance(pinfo, dict):
                errors.append("pack.mcmeta missing 'pack' object")
            elif ("pack_format" not in pinfo) and ("min_format" not in pinfo or "max_format" not in pinfo):
                errors.append("pack.mcmeta must define pack_format (or min_format/max_format for MC 1.21.9+/26.x)")
        except Exception as exc:
            errors.append(f"Invalid pack.mcmeta JSON: {exc}")

    for item_def in sorted((rp / "assets").glob("*/items/*.json")) if (rp / "assets").exists() else []:
        try:
            d = json.load(open(item_def, encoding="utf-8"))
            refs = _extract_item_model_refs(d.get("model", {}))
            if not refs:
                errors.append(f"{item_def.relative_to(root)}: no model reference found inside 'model'")
            for model_ref in refs:
                if ":" not in model_ref:
                    errors.append(f"{item_def.relative_to(root)}: invalid model ref '{model_ref}'")
                else:
                    mns, mpath = model_ref.split(":", 1)
                    target_json = rp / "assets" / mns / "models" / f"{mpath}.json"
                    if not target_json.exists():
                        errors.append(f"{item_def.relative_to(root)}: missing model file {target_json.relative_to(root)}")
        except Exception as exc:
            errors.append(f"{item_def.relative_to(root)}: invalid JSON: {exc}")

    has_light_emission_any = False
    for model_json in sorted((rp / "assets").glob("*/models/item/*.json")) if (rp / "assets").exists() else []:
        try:
            d = json.load(open(model_json, encoding="utf-8"))
            for tk, tref in d.get("textures", {}).items():
                if ":" in tref:
                    tns, tpath = tref.split(":", 1)
                    tex_file = rp / "assets" / tns / "textures" / f"{tpath}.png"
                    if not tex_file.exists():
                        errors.append(f"{model_json.relative_to(root)}: missing texture {tex_file.relative_to(root)}")
            for el in d.get("elements", []):
                if el.get("light_emission"):
                    has_light_emission_any = True
                vals = el.get("from", []) + el.get("to", [])
                if any(v < -16 or v > 32 for v in vals):
                    errors.append(f"{model_json.relative_to(root)}: element '{el.get('name')}' outside [-16, 32]")
                rot = el.get("rotation")
                if rot:
                    ang = rot.get("angle", 0)
                    if ang not in (-45, -22.5, 0, 22.5, 45):
                        errors.append(f"{model_json.relative_to(root)}: element '{el.get('name')}' bad angle {ang}")
        except Exception as exc:
            errors.append(f"{model_json.relative_to(root)}: invalid JSON: {exc}")

    # Check weapon emissive map vs native Vanilla light_emission
    emit_maps = list((root / "models").glob("*_e.png")) if (root / "models").exists() else []
    weapon_emits = [p for p in emit_maps if "vfx" not in p.stem.lower()]
    if weapon_emits and not has_light_emission_any:
        warns.append(
            f"Found {len(weapon_emits)} weapon emissive map(s) (*_e.png), but exported Java item JSON has zero "
            f"light_emission fields (Vanilla 1.21.4+/26.x ignores _e.png without light_emission)"
        )

    # Check sounds.json if present
    sfx_mod = resolve_script("sfx_synth.py")
    if sfx_mod and rp.exists() and list((rp / "assets").glob("*/sounds.json")):
        import importlib.util
        spec = importlib.util.spec_from_file_location("sfx_synth", str(sfx_mod))
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        se, sw = mod.validate_sounds_json(rp)
        errors.extend(se)
        warns.extend(sw)

    # 2. BetterModel .bbmodel files (propagate BOTH errors and warnings!)
    bm_dir = root / "BetterModel" / "models"
    bm_models = {}
    if bm_dir.exists():
        for bb in sorted(bm_dir.glob("*.bbmodel")):
            try:
                raw_bb = json.load(open(bb, encoding="utf-8"))
                anim_names = {an.get("name", "") for an in raw_bb.get("animations", []) if an.get("name")}
                anim_names |= {nm.split(".")[-1] for nm in anim_names}
                bm_models[bb.stem] = anim_names
            except Exception as exc:
                errors.append(f"BetterModel/{bb.name}: invalid JSON: {exc}")
                continue
            res = validate_bbmodel(bb, tier="vfx", target="bettermodel", vfx=True)
            for e in res["errors"]:
                errors.append(f"BetterModel/{bb.name}: {e}")
            for w in res["warnings"]:
                warns.append(f"BetterModel/{bb.name}: {w}")
    else:
        errors.append("Missing BetterModel/models directory")

    # 3. ItemsAdder content pack validation (if present)
    ia_contents = root / "ItemsAdder" / "contents"
    if ia_contents.exists():
        if yaml is None:
            warns.append("PyYAML not installed; skipping ItemsAdder checks")
        else:
            for yml_file in sorted(ia_contents.glob("*/configs/*.yml")):
                ns_root = yml_file.parents[1]
                try:
                    data = yaml.safe_load(open(yml_file, encoding="utf-8")) or {}
                    items_sec = data.get("items", {}) if isinstance(data, dict) else {}
                    for item_id, icfg in (items_sec.items() if isinstance(items_sec, dict) else []):
                        res_cfg = icfg.get("resource", {}) if isinstance(icfg, dict) else {}
                        mpath = res_cfg.get("model_path")
                        if not mpath:
                            continue
                        if ":" in mpath:
                            mns, mrp = mpath.split(":", 1)
                        else:
                            mns, mrp = data.get("info", {}).get("namespace", ns_root.name), mpath
                        mj = ns_root / "resourcepack" / "assets" / mns / "models" / f"{mrp}.json"
                        if not mj.exists():
                            errors.append(f"{yml_file.relative_to(root)}[{item_id}]: missing ItemsAdder model {mj.relative_to(root)}")
                        else:
                            try:
                                md = json.load(open(mj, encoding="utf-8"))
                                for _, tref in md.get("textures", {}).items():
                                    if ":" in tref:
                                        tns, tpath = tref.split(":", 1)
                                        tf = ns_root / "resourcepack" / "assets" / tns / "textures" / f"{tpath}.png"
                                        if not tf.exists():
                                            errors.append(f"{mj.relative_to(root)}: missing texture {tf.relative_to(root)}")
                            except Exception as exc:
                                errors.append(f"{mj.relative_to(root)}: invalid JSON: {exc}")
                except Exception as exc:
                    errors.append(f"{yml_file.relative_to(root)}: YAML error: {exc}")

    # 4. YAML syntax & cross-reference checks (including BetterModel animation parity!)
    defined_skills = set()
    referenced_skills = set()
    referenced_vfx = set()
    referenced_vfx_anims = set()
    if yaml is None:
        warns.append("PyYAML not installed; skipping YAML checks")
    else:
        for yml_file in sorted((root / "MythicMobs" / "Skills").glob("*.yml")):
            try:
                data = yaml.safe_load(open(yml_file, encoding="utf-8")) or {}
                if isinstance(data, dict):
                    defined_skills.update(data.keys())
                    raw = open(yml_file, encoding="utf-8").read()
                    for m in re.finditer(r"mxVfx\{([^}]*)\}", raw):
                        body = m.group(1)
                        mm = re.search(r"(?:^|[;{,\s])(?:model|m)=([A-Za-z0-9_.-]+)", body)
                        if mm:
                            mid = mm.group(1)
                            referenced_vfx.add(mid)
                            ma = re.search(r"(?:^|[;{,\s])(?:anim|animation)=([A-Za-z0-9_.-]+)", body)
                            if ma:
                                referenced_vfx_anims.add((mid, ma.group(1)))
                    for m in re.finditer(r"(?:[;{,\s])(?:skill|onHitSkill|onBounceSkill|onHitBlockSkill|onEndSkill)=([A-Za-z0-9_.-]+)", raw):
                        referenced_skills.add(m.group(1))
            except Exception as exc:
                errors.append(f"{yml_file.relative_to(root)}: YAML error: {exc}")

        for yml_file in sorted((root / "MythicMobs" / "Items").glob("*.yml")):
            try:
                data = yaml.safe_load(open(yml_file, encoding="utf-8")) or {}
                if not isinstance(data, dict) or not data:
                    errors.append(f"{yml_file.relative_to(root)}: empty or invalid items YAML")
            except Exception as exc:
                errors.append(f"{yml_file.relative_to(root)}: YAML error: {exc}")

        for yml_file in sorted((root / "MythicMobs" / "Mobs").glob("*.yml")):
            try:
                data = yaml.safe_load(open(yml_file, encoding="utf-8")) or {}
                if not isinstance(data, dict) or not data:
                    errors.append(f"{yml_file.relative_to(root)}: empty or invalid mobs YAML")
            except Exception as exc:
                errors.append(f"{yml_file.relative_to(root)}: YAML error: {exc}")

        for yml_file in sorted((root / "MythicExpansion" / "weapons").glob("*.yml")):
            try:
                data = yaml.safe_load(open(yml_file, encoding="utf-8")) or {}
                weapons = data.get("weapons", {}) if isinstance(data, dict) else {}
                if not weapons:
                    errors.append(f"{yml_file.relative_to(root)}: missing 'weapons:' section")
                for wid, wcfg in weapons.items():
                    triggers = wcfg.get("triggers", {})
                    for tname, tcfg in triggers.items():
                        if tcfg.get("skill"):
                            referenced_skills.add(tcfg["skill"])
                        for fskill in (tcfg.get("forms") or {}).values():
                            if isinstance(fskill, str):
                                referenced_skills.add(fskill)
                            elif isinstance(fskill, dict) and fskill.get("skill"):
                                referenced_skills.add(fskill["skill"])
            except Exception as exc:
                errors.append(f"{yml_file.relative_to(root)}: YAML error: {exc}")

        for s in sorted(referenced_skills):
            if s not in defined_skills:
                errors.append(f"Referenced skill '{s}' is not defined in MythicMobs/Skills/*.yml")
        for v in sorted(referenced_vfx):
            if v not in bm_models:
                errors.append(f"Referenced BetterModel VFX '{v}' missing in BetterModel/models/{v}.bbmodel")
        for v, aname in sorted(referenced_vfx_anims):
            if v in bm_models and aname not in bm_models[v]:
                errors.append(f"BetterModel/{v}.bbmodel missing referenced animation '{aname}'")

    return {
        "pack": str(root),
        "bettermodel_vfx": sorted(bm_models.keys()),
        "skills_defined": len(defined_skills),
        "skills_referenced": len(referenced_skills),
        "errors": errors,
        "warnings": warns,
    }


def main():
    ap = argparse.ArgumentParser(description="Linux cloud headless Blockbench & Minecraft Pack Studio")
    sub = ap.add_subparsers(dest="cmd", required=True)

    p_val = sub.add_parser("validate")
    p_val.add_argument("file")
    p_val.add_argument("--tier", default="weapon", choices=["humanoid", "dungeon", "world", "weapon", "weapon_hd", "vfx"])
    p_val.add_argument("--target", default="display", choices=["display", "bettermodel", "geckolib"])
    p_val.add_argument("--vfx", action="store_true")
    p_val.add_argument("--flying", action="store_true")
    p_val.add_argument("--strict-rig", action="store_true")
    p_val.add_argument("--json", action="store_true")

    p_ren = sub.add_parser("render")
    p_ren.add_argument("file")
    p_ren.add_argument("--out", required=True)
    p_ren.add_argument("--view", default="iso", choices=["front", "hero45", "right", "left", "back", "iso", "top"])
    p_ren.add_argument("--display", default=None, choices=["firstperson_righthand", "thirdperson_righthand", "gui", "ground"])
    p_ren.add_argument("--preset", default="spear_melee", choices=list(DISPLAY_PRESETS.keys()))
    p_ren.add_argument("--texture-png", default=None)
    p_ren.add_argument("--anim", default=None)
    p_ren.add_argument("--time", type=float, default=0.0)
    p_ren.add_argument("--size", type=int, default=512)
    p_ren.add_argument("--clay", action="store_true")
    p_ren.add_argument("--no-grid", action="store_true")

    p_cs = sub.add_parser("contact-sheet")
    p_cs.add_argument("file")
    p_cs.add_argument("--out", required=True)
    p_cs.add_argument("--anim", default=None, help="Comma-separated animation name(s)")
    p_cs.add_argument("--times", default=None, help="Comma-separated timestamp(s) in seconds")
    p_cs.add_argument("--size", type=int, default=384)

    p_ds = sub.add_parser("display-sheet")
    p_ds.add_argument("file", help=".bbmodel or Java item model .json")
    p_ds.add_argument("--out", required=True)
    p_ds.add_argument("--preset", default="spear_melee", choices=list(DISPLAY_PRESETS.keys()))
    p_ds.add_argument("--texture-png", default=None)
    p_ds.add_argument("--size", type=int, default=384)

    p_exp = sub.add_parser("export-java")
    p_exp.add_argument("file")
    p_exp.add_argument("--out", required=True)
    p_exp.add_argument("--texture", required=True)
    p_exp.add_argument("--preset", default="spear_melee", choices=list(DISPLAY_PRESETS.keys()))
    p_exp.add_argument("--auto-grip", action="store_true")
    p_exp.add_argument("--no-emissive", action="store_true")

    p_geo = sub.add_parser("export-geo")
    p_geo.add_argument("file")
    p_geo.add_argument("--out", required=True)

    p_sfx = sub.add_parser("synth-sfx")
    p_sfx.add_argument("--namespace", required=True)
    p_sfx.add_argument("--out", required=True)
    p_sfx.add_argument("--skills", default="slash,lance,tempest,ultimate")
    p_sfx.add_argument("--theme", default="crystal", choices=["crystal", "flame", "void", "steel"])

    p_web = sub.add_parser("web-url")
    p_web.add_argument("file")

    p_vp = sub.add_parser("validate-pack")
    p_vp.add_argument("pack_dir")
    p_vp.add_argument("--json", action="store_true")

    args = ap.parse_args()

    if args.cmd == "validate":
        res = validate_bbmodel(args.file, args.tier, args.target, args.vfx, args.flying, strict_rig=args.strict_rig)
        if args.json:
            print(json.dumps(res, indent=2))
        else:
            print(f"{res['file']}: {res['cubes']} cubes, {res['bones']} bones, {res['animations']} anims")
            if res["bettermodel_tags"]:
                print(f"  BetterModel tags: {', '.join(res['bettermodel_tags'])}")
            for e in res["errors"]:
                print(f"  [ERROR] {e}")
            for w in res["warnings"]:
                print(f"  [WARN]  {w}")
            if not res["errors"] and not res["warnings"]:
                print("  CLEAN (0 errors, 0 warnings)")
        sys.exit(1 if res["errors"] else 0)

    elif args.cmd == "render":
        if args.display:
            model, display_cfg = _load_model_for_display(args.file, preset=args.preset, texture_png=args.texture_png)
            im = render_display_image(model, display_cfg, slot=args.display, size=args.size)
        else:
            model = json.load(open(args.file, encoding="utf-8"))
            im = render_model_image(
                model, view=args.view, anim_name=args.anim, anim_time=args.time,
                size=args.size, clay=args.clay, no_grid=args.no_grid,
            )
        os.makedirs(os.path.dirname(args.out) or ".", exist_ok=True)
        im.save(args.out)
        print(f"rendered {args.out}")

    elif args.cmd == "contact-sheet":
        out = make_contact_sheet(args.file, args.out, args.anim, args.times, args.size)
        print(f"contact-sheet {out}")

    elif args.cmd == "display-sheet":
        out = make_display_sheet(args.file, args.out, preset=args.preset, texture_png=args.texture_png, panel_size=args.size)
        print(f"display-sheet {out}")

    elif args.cmd == "export-java":
        out = export_java_item(
            args.file, args.out, args.texture, args.preset,
            auto_grip=args.auto_grip, emissive_light=0 if args.no_emissive else 15,
        )
        print(f"exported {out}")

    elif args.cmd == "export-geo":
        exp_py = resolve_script("export_targets.py")
        if exp_py is None:
            print("ERROR: export_targets.py not found next to bbmodel_studio.py", file=sys.stderr)
            sys.exit(1)
        proc = subprocess.run([sys.executable, str(exp_py), args.file, "--to", "geo", args.out], check=False)
        sys.exit(proc.returncode)

    elif args.cmd == "synth-sfx":
        sfx_py = resolve_script("sfx_synth.py")
        if sfx_py is None:
            print("ERROR: sfx_synth.py not found next to bbmodel_studio.py", file=sys.stderr)
            sys.exit(1)
        proc = subprocess.run(
            [sys.executable, str(sfx_py), "--namespace", args.namespace, "--out", args.out,
             "--skills", args.skills, "--theme", args.theme],
            check=False,
        )
        sys.exit(proc.returncode)

    elif args.cmd == "web-url":
        p = Path(args.file).resolve()
        print("Blockbench Web App: https://web.blockbench.net/")
        print(f"Open locally in Blockbench Web: File -> Open Model -> {p}")
        print(f"File URI: {p.as_uri()}")

    elif args.cmd == "validate-pack":
        res = validate_pack(args.pack_dir)
        if args.json:
            print(json.dumps(res, indent=2))
        else:
            print(f"Pack: {res['pack']}")
            print(f"  BetterModel VFX: {', '.join(res['bettermodel_vfx'])}")
            print(f"  Skills: {res['skills_defined']} defined, {res['skills_referenced']} referenced")
            for e in res["errors"]:
                print(f"  [ERROR] {e}")
            for w in res["warnings"]:
                print(f"  [WARN]  {w}")
            if not res["errors"] and not res["warnings"]:
                print("  CLEAN (0 errors, 0 warnings)")
        sys.exit(1 if res["errors"] else 0)


if __name__ == "__main__":
    main()
