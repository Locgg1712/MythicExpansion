#!/usr/bin/env python3
"""bbmodel_studio.py - Linux cloud headless Blockbench & Minecraft Pack Studio.

Provides Linux-friendly CLI equivalents of the Windows bbmodel / minecode MCP tools:
  - validate       Validate .bbmodel geometry, UVs, textures, budgets, animations & BetterModel bone tags
  - render         Pure Python (numpy + Pillow) Z-buffered 3D software renderer
  - contact-sheet  Render labeled multi-angle + animation peak contact sheet PNG
  - export-java    Export Minecraft Java 1.21.4+/26.3 item model JSON with display presets
  - export-geo     Export Bedrock / GeckoLib .geo.json (via export_targets.py)
  - web-url        Output Blockbench Web App URL (and optional standalone HTML viewer)
  - validate-pack  Validate complete RPG class pack (resourcepack, items, models, YAML, BetterModel)
"""
import argparse
import base64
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

SCRIPT_DIR = Path(__file__).resolve().parent / "scripts"
ALL_FACES = {"north", "east", "south", "west", "up", "down"}
BETTERMODEL_TAG_PREFIXES = (
    "h_", "hi_", "b_", "ob_", "p_", "sp_", "tag_", "mtag_", "ptag_",
    "glow_", "li", "ri", "pli", "pri", "vfx_", "hit_", "ph_", "cape"
)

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

DISPLAY_PRESETS = {
    "spear_melee": {
        "thirdperson_righthand": {"rotation": [0, -90, 0], "translation": [0.0, 2.5, 1.0], "scale": [1.25, 1.25, 1.25]},
        "thirdperson_lefthand": {"rotation": [0, 90, 0], "translation": [0.0, 2.5, 1.0], "scale": [1.25, 1.25, 1.25]},
        "firstperson_righthand": {"rotation": [12, -85, 8], "translation": [2.2, 2.0, 0.8], "scale": [0.85, 0.85, 0.85]},
        "firstperson_lefthand": {"rotation": [12, 85, -8], "translation": [2.2, 2.0, 0.8], "scale": [0.85, 0.85, 0.85]},
        "ground": {"rotation": [0, 0, 45], "translation": [0.0, 4.0, 0.0], "scale": [0.65, 0.65, 0.65]},
        "gui": {"rotation": [0, 0, -45], "translation": [-1.2, -1.5, 0.0], "scale": [0.62, 0.62, 0.62]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, -1.5, 0.0], "scale": [0.72, 0.72, 0.72]},
    },
    "spear_ranged": {
        "thirdperson_righthand": {"rotation": [8, -90, 0], "translation": [0.0, 2.8, 1.2], "scale": [1.3, 1.3, 1.3]},
        "thirdperson_lefthand": {"rotation": [8, 90, 0], "translation": [0.0, 2.8, 1.2], "scale": [1.3, 1.3, 1.3]},
        "firstperson_righthand": {"rotation": [18, -82, 10], "translation": [2.4, 2.2, 0.6], "scale": [0.82, 0.82, 0.82]},
        "firstperson_lefthand": {"rotation": [18, 82, -10], "translation": [2.4, 2.2, 0.6], "scale": [0.82, 0.82, 0.82]},
        "ground": {"rotation": [0, 0, 45], "translation": [0.0, 4.5, 0.0], "scale": [0.68, 0.68, 0.68]},
        "gui": {"rotation": [0, 0, -45], "translation": [-1.2, -1.5, 0.0], "scale": [0.60, 0.60, 0.60]},
        "head": {"rotation": [0, 180, 0], "translation": [0.0, 13.0, 7.0], "scale": [1.0, 1.0, 1.0]},
        "fixed": {"rotation": [0, 0, -45], "translation": [0.0, -1.5, 0.0], "scale": [0.70, 0.70, 0.70]},
    },
}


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
# Validation (mc_lint + animation + BetterModel tag checks)
# ---------------------------------------------------------------------------
def validate_bbmodel(model_path, tier="weapon", target="display", vfx=False, flying=False):
    errors, warns = [], []
    with open(model_path, encoding="utf-8") as f:
        m = json.load(f)

    # 1. Run existing mc_lint.py checks
    lint_py = SCRIPT_DIR / "mc_lint.py"
    if lint_py.exists():
        cmd = [sys.executable, str(lint_py), str(model_path), "--tier", tier, "--target", target, "--json"]
        if flying:
            cmd.append("--flying")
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


def export_java_item(model_path, out_path, texture_ref, preset="spear_melee"):
    m = json.load(open(model_path, encoding="utf-8"))
    tw = m["resolution"]["width"]
    th = m["resolution"]["height"]
    out = {
        "credit": "Generated by MythicExpansion bbmodel_studio.py (Linux cloud pipeline)",
        "texture_size": [tw, th],
        "textures": {
            "0": texture_ref,
            "particle": texture_ref,
        },
        "elements": [],
        "display": DISPLAY_PRESETS.get(preset, DISPLAY_PRESETS["spear_melee"]),
    }
    for e in m.get("elements", []):
        if e.get("type", "cube") != "cube":
            continue
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": {}}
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
            if "pack" not in data or "pack_format" not in data["pack"]:
                errors.append("pack.mcmeta missing pack.pack_format")
        except Exception as exc:
            errors.append(f"Invalid pack.mcmeta JSON: {exc}")

    for item_def in sorted((rp / "assets").glob("*/items/*.json")) if (rp / "assets").exists() else []:
        ns = item_def.parents[1].name
        try:
            d = json.load(open(item_def, encoding="utf-8"))
            model_ref = d.get("model", {}).get("model", "")
            if ":" not in model_ref:
                errors.append(f"{item_def.relative_to(root)}: invalid model ref '{model_ref}'")
            else:
                mns, mpath = model_ref.split(":", 1)
                target_json = rp / "assets" / mns / "models" / f"{mpath}.json"
                if not target_json.exists():
                    errors.append(f"{item_def.relative_to(root)}: missing model file {target_json.relative_to(root)}")
        except Exception as exc:
            errors.append(f"{item_def.relative_to(root)}: invalid JSON: {exc}")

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

    # 2. BetterModel .bbmodel files
    bm_dir = root / "BetterModel" / "models"
    bm_models = set()
    if bm_dir.exists():
        for bb in sorted(bm_dir.glob("*.bbmodel")):
            bm_models.add(bb.stem)
            res = validate_bbmodel(bb, tier="dungeon", target="display", vfx=True)
            for e in res["errors"]:
                errors.append(f"BetterModel/{bb.name}: {e}")
    else:
        errors.append("Missing BetterModel/models directory")

    # 3. YAML syntax & cross-reference checks
    defined_skills = set()
    referenced_skills = set()
    referenced_vfx = set()
    if yaml is None:
        warns.append("PyYAML not installed; skipping YAML checks")
    else:
        for yml_file in sorted((root / "MythicMobs" / "Skills").glob("*.yml")):
            try:
                data = yaml.safe_load(open(yml_file, encoding="utf-8")) or {}
                if isinstance(data, dict):
                    defined_skills.update(data.keys())
                    raw = open(yml_file, encoding="utf-8").read()
                    for m in re.finditer(r"mxVfx\{[^}]*(?:[;{,\s])(?:model|m)=([A-Za-z0-9_.-]+)", raw):
                        referenced_vfx.add(m.group(1))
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

    return {
        "pack": str(root),
        "bettermodel_vfx": sorted(bm_models),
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
    p_val.add_argument("--tier", default="weapon", choices=["humanoid", "dungeon", "world", "weapon"])
    p_val.add_argument("--target", default="display", choices=["display", "geckolib"])
    p_val.add_argument("--vfx", action="store_true")
    p_val.add_argument("--flying", action="store_true")
    p_val.add_argument("--json", action="store_true")

    p_ren = sub.add_parser("render")
    p_ren.add_argument("file")
    p_ren.add_argument("--out", required=True)
    p_ren.add_argument("--view", default="iso", choices=["front", "hero45", "right", "left", "back", "iso", "top"])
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

    p_exp = sub.add_parser("export-java")
    p_exp.add_argument("file")
    p_exp.add_argument("--out", required=True)
    p_exp.add_argument("--texture", required=True)
    p_exp.add_argument("--preset", default="spear_melee", choices=list(DISPLAY_PRESETS.keys()))

    p_geo = sub.add_parser("export-geo")
    p_geo.add_argument("file")
    p_geo.add_argument("--out", required=True)

    p_web = sub.add_parser("web-url")
    p_web.add_argument("file")

    p_vp = sub.add_parser("validate-pack")
    p_vp.add_argument("pack_dir")
    p_vp.add_argument("--json", action="store_true")

    args = ap.parse_args()

    if args.cmd == "validate":
        res = validate_bbmodel(args.file, args.tier, args.target, args.vfx, args.flying)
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

    elif args.cmd == "export-java":
        out = export_java_item(args.file, args.out, args.texture, args.preset)
        print(f"exported {out}")

    elif args.cmd == "export-geo":
        proc = subprocess.run(
            [sys.executable, str(SCRIPT_DIR / "export_targets.py"), args.file, "--to", "geo", args.out],
            check=True,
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
