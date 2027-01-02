#!/usr/bin/env python3
"""
Procedural Blockbench 5.0 generator (v2 — Evolved Warden Rebuild) for
The Sculk Terror (Sculk Souls Boss).

Generates 3 editable .bbmodel variants + external 256x256 RGBA atlas + _e.png emissive map:
  1. sculk_terror           (Phase 1 — Evolved Warden, NO back chains)
  2. sculk_terror_p2        (Phase 2 — + 4 sleek S-curving barbed hollow cyan chains)
  3. sculk_terror_overload  (Crimson Overload — charred obsidian Warden + crimson energy & chains)

Coordinate conventions:
  - Model faces -Z (north)
  - +Y is up, ground plane is Y = 0.0
  - +X is model's left (viewer's right in front view)
  - Every bone group at rest has rotation = [0, 0, 0]; static tilts live on elements
  - Child bone origins computed via Blockbench intrinsic XYZ Euler (_rot_xyz)
  - Exact integer local cube dimensions so UV islands match 1 px/u with integer coordinates
  - Coplanar same-facing faces offset >= 0.25u along their normal (0 Z-fighting conflicts)
  - light_emission omitted from cubes so _e.png drives selective in-game bloom without whiteout
  - All 27 animation clips strictly on the 20 TPS grid (0.05s multiples) with smooth catmullrom curves
"""

import base64
import io
import json
import math
import random
import uuid
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parents[3]
MODELS_DIR = REPO_ROOT / "packs" / "sculk-terror" / "models"

ATLAS_SIZE = 256
FACES = ("north", "east", "south", "west", "up", "down")


def _det_uuid(seed: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"sculk_terror_v2.{seed}"))


def _rot_xyz(dx: float, dy: float, dz: float, rx_d: float, ry_d: float, rz_d: float) -> Tuple[float, float, float]:
    """Exact Blockbench intrinsic Euler XYZ rotation."""
    rx, ry, rz = math.radians(rx_d), math.radians(ry_d), math.radians(rz_d)
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    y1, z1 = dy * cx - dz * sx, dy * sx + dz * cx
    x2, z2 = dx * cy + z1 * sy, -dx * sy + z1 * cy
    x3, y3 = x2 * cz - y1 * sz, x2 * sz + y1 * cz
    return x3, y3, z2


def _dir_to_euler_xy(dx: float, dy: float, dz: float) -> Tuple[float, float, float]:
    """Compute Blockbench (rx, ry) such that _rot_xyz(0, 0, L, rx, ry, 0) == (dx, dy, dz)."""
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    if length < 1e-8:
        return 0.0, 0.0, 0.0
    ux, uy, uz = dx / length, dy / length, dz / length
    rx = math.degrees(-math.asin(max(-1.0, min(1.0, uy))))
    ry = math.degrees(math.atan2(ux, uz))
    return rx, ry, length


def _hex(h: str, a: int = 255) -> Tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def _catmull_rom_sample(pts: List[Tuple[float, float, float]], n_seg: int) -> List[Tuple[float, float, float]]:
    """Sample n_seg+1 evenly-parameterized points along a 3D Catmull-Rom spline."""
    def interp_one(p0, p1, p2, p3, t):
        t2 = t * t
        t3 = t2 * t
        out = []
        for k in range(3):
            v = 0.5 * (
                (2.0 * p1[k])
                + (-p0[k] + p2[k]) * t
                + (2.0 * p0[k] - 5.0 * p1[k] + 4.0 * p2[k] - p3[k]) * t2
                + (-p0[k] + 3.0 * p1[k] - 3.0 * p2[k] + p3[k]) * t3
            )
            out.append(v)
        return tuple(out)

    ext = [pts[0]] + list(pts) + [pts[-1]]
    dense: List[Tuple[float, float, float]] = []
    steps_per = 32
    for i in range(len(pts) - 1):
        for s in range(steps_per):
            dense.append(interp_one(ext[i], ext[i + 1], ext[i + 2], ext[i + 3], s / steps_per))
    dense.append(pts[-1])

    # Arc-length reparameterization so chain links are uniform length along the S-curve
    cum = [0.0]
    for i in range(1, len(dense)):
        dx = dense[i][0] - dense[i - 1][0]
        dy = dense[i][1] - dense[i - 1][1]
        dz = dense[i][2] - dense[i - 1][2]
        cum.append(cum[-1] + math.sqrt(dx * dx + dy * dy + dz * dz))
    total = cum[-1]
    res: List[Tuple[float, float, float]] = [dense[0]]
    j = 1
    for k in range(1, n_seg):
        target = total * (k / n_seg)
        while j < len(cum) - 1 and cum[j] < target:
            j += 1
        d0, d1 = cum[j - 1], cum[j]
        u = (target - d0) / max(1e-8, d1 - d0)
        p = tuple(dense[j - 1][c] + (dense[j][c] - dense[j - 1][c]) * u for c in range(3))
        res.append(p)
    res.append(dense[-1])
    return res


# ---------------------------------------------------------------------------
# Color Palettes — Authentic Evolved Minecraft Warden Palette
# ---------------------------------------------------------------------------
PALETTES = {
    "cyan": {
        "flesh": [
            _hex("#06131A"),
            _hex("#0B222E"),
            _hex("#123645"),
            _hex("#1B4F5E"),
            _hex("#256B7A"),
        ],
        "flesh_spot": _hex("#25E5DC"),
        # Warm weathered olive-ivory Warden bone (NOT cold blue-grey!)
        "bone": [
            _hex("#5B6458"),
            _hex("#7C8778"),
            _hex("#A3AE9A"),
            _hex("#C7D0BA"),
            _hex("#E1E8D5"),
        ],
        # Near-pure abyssal pitch-black gaping maw (NO grey louver stripes!)
        "maw": [
            _hex("#020507"),
            _hex("#050C10"),
            _hex("#0A1A22"),
            _hex("#122D38"),
        ],
        "maw_fang_tip": _hex("#3B6972"),
        "energy_rim": _hex("#063B45"),
        "energy": [
            _hex("#0B5E6A"),
            _hex("#12A8B8"),
            _hex("#2BECE8"),
            _hex("#D4FFFF"),
        ],
        "is_overload": False,
    },
    "overload": {
        # Deeper charred obsidian body for blazing crimson contrast
        "flesh": [
            _hex("#030305"),
            _hex("#08090D"),
            _hex("#111218"),
            _hex("#1A1920"),
            _hex("#272226"),
        ],
        "flesh_spot": _hex("#C81822"),
        # Warm ash/charcoal tinted weathered bone ribs
        "bone": [
            _hex("#5B5555"),
            _hex("#7D7370"),
            _hex("#A39691"),
            _hex("#C4B6AF"),
            _hex("#DDD1CA"),
        ],
        # Near-pure abyssal black maw with faint blood-char depth
        "maw": [
            _hex("#020203"),
            _hex("#060304"),
            _hex("#120507"),
            _hex("#22080B"),
        ],
        "maw_fang_tip": _hex("#6E2428"),
        # True saturated blood-crimson & fiery ruby ramp (NO matte pastel salmon!)
        "energy_rim": _hex("#3A0408"),
        "energy": [
            _hex("#7A0D16"),
            _hex("#C81822"),
            _hex("#F5382F"),
            _hex("#FFA892"),
        ],
        "is_overload": True,
    },
}


# ---------------------------------------------------------------------------
# Pixel-Art Material Painters (connected clusters, baked AO, crisp 0/255 alpha)
# ---------------------------------------------------------------------------
def _make_face_pixels(
    w: int,
    h: int,
    material: str,
    face_name: str,
    pal: dict,
    rng: random.Random,
    cube_name: str,
) -> Tuple[np.ndarray, np.ndarray]:
    """Return (albedo_rgba[h,w,4], emissive_rgba[h,w,4]) with crisp 1 px/u pixel art."""
    albedo = np.zeros((h, w, 4), dtype=np.uint8)
    emiss = np.zeros((h, w, 4), dtype=np.uint8)

    flesh = pal["flesh"]
    bone = pal["bone"]
    maw = pal["maw"]
    en = pal["energy"]
    en_rim = pal["energy_rim"]
    fang_tip = pal["maw_fang_tip"]
    spot = pal["flesh_spot"]

    def put(y: int, x: int, col: Tuple[int, int, int, int], emit: bool = False):
        if 0 <= y < h and 0 <= x < w:
            albedo[y, x] = col
            if emit:
                emiss[y, x] = col

    phase_x = rng.uniform(0, math.tau)
    phase_y = rng.uniform(0, math.tau)
    is_top = face_name == "up"
    is_bot = face_name == "down"
    is_front = face_name == "north"

    if material == "sculk_flesh":
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                ridge = (
                    0.46 * math.sin(un * 4.2 + math.sin(vn * 2.8 + phase_y) * 1.1 + phase_x)
                    + 0.34 * math.cos(vn * 3.5 + un * 1.3 + phase_y)
                )
                ao = 0.24 if is_top else (-0.42 if is_bot else (0.16 - 0.42 * vn))
                if is_front:
                    ao += 0.08
                edge_dist = min(x, y, w - 1 - x, h - 1 - y)
                if w >= 4 and h >= 4 and edge_dist == 0:
                    ao -= 0.20
                val = 0.46 + ridge * 0.28 + ao
                if val < 0.20:
                    idx = 0
                elif val < 0.40:
                    idx = 1
                elif val < 0.62:
                    idx = 2
                elif val < 0.82:
                    idx = 3
                else:
                    idx = 4
                put(y, x, flesh[idx], emit=False)

        # Subtle connected Warden bioluminescent sculk spots (<= 3% area, never on maw/head face)
        if w >= 6 and h >= 6 and "skull" not in cube_name and "maw" not in cube_name and "jaw" not in cube_name and not is_bot:
            n_spots = max(1, (w * h) // 75)
            for _ in range(n_spots):
                if rng.random() < 0.55:
                    sx = rng.randint(1, w - 2)
                    sy = rng.randint(1, h - 2)
                    put(sy, sx, spot, emit=True)
                    if rng.random() < 0.45 and sx + 1 < w - 1:
                        put(sy, sx + 1, flesh[4], emit=False)

    elif material == "sculk_skull":
        # Rich deep-ocean Warden skull with subtle horizontal rim striations (NO eyes, NO noise!)
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                band = 0.30 * math.sin(vn * 6.5 + phase_y) + 0.22 * math.cos(un * 5.0 + phase_x)
                ao = 0.26 if is_top else (-0.42 if is_bot else (0.18 - 0.38 * vn))
                edge_dist = min(x, y, w - 1 - x, h - 1 - y)
                if w >= 3 and h >= 3 and y == 0 and not is_bot:
                    ao += 0.22  # subtle teal brow catchlight
                elif w >= 3 and h >= 3 and edge_dist == 0:
                    ao -= 0.24
                val = 0.42 + band * 0.22 + ao
                idx = 0 if val < 0.22 else (1 if val < 0.44 else (2 if val < 0.66 else (3 if val < 0.85 else 4)))
                put(y, x, flesh[idx], emit=False)
        # Subtle teal acoustic speckles along outer cheeks only (east/west faces)
        if face_name in ("east", "west") and w >= 4 and h >= 6:
            put(2, 1, flesh[4], emit=False)
            put(h - 3, w - 2, spot, emit=True)

    elif material == "sculk_drip_fringe":
        # Alpha-cutout dripping dark-teal sculk upper-lip overhang (image.png!)
        if face_name in ("north", "south"):
            # Top 1-2 rows solid dark-teal overhanging brow, below that staggered stalactite drips!
            for x in range(w):
                # Symmetric rugged drip lengths
                dist_edge = min(x, w - 1 - x)
                if dist_edge == 0:
                    drip_len = h
                elif dist_edge == 1:
                    drip_len = max(2, h - 1)
                elif x in (w // 2, w // 2 - 1):
                    drip_len = max(2, h - 1)
                else:
                    # Alternating drip tooth pattern
                    drip_len = 2 if (x % 2 == 0) else max(1, h - 1)
                for y in range(drip_len):
                    if y == 0:
                        col = flesh[3] if (dist_edge > 0) else flesh[2]
                    elif y == drip_len - 1:
                        col = flesh[0]
                    else:
                        col = flesh[2] if (x % 3 == 0) else flesh[1]
                    put(y, x, col, emit=False)
        # Keep top edge solid dark teal, leave side/bottom faces transparent for crisp drips
        elif face_name == "up":
            for y in range(h):
                for x in range(w):
                    put(y, x, flesh[3], emit=False)

    elif material == "sculk_vein_arm":
        # Heavy dark-teal forearm with glowing cyan branching sculk fissure veins (image.png left!)
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                ridge = 0.42 * math.sin(un * 4.5 + phase_x) + 0.30 * math.cos(vn * 3.2 + phase_y)
                ao = 0.20 if is_top else (-0.40 if is_bot else (0.14 - 0.38 * vn))
                edge_dist = min(x, y, w - 1 - x, h - 1 - y)
                if w >= 4 and h >= 4 and edge_dist == 0:
                    ao -= 0.18
                val = 0.44 + ridge * 0.24 + ao
                idx = 0 if val < 0.22 else (1 if val < 0.42 else (2 if val < 0.64 else (3 if val < 0.84 else 4)))
                put(y, x, flesh[idx], emit=False)
        # Branching glowing cyan vein fissures down outer & front faces
        if face_name in ("north", "east", "west", "south") and w >= 5 and h >= 8:
            vx = w // 2
            for y in range(1, h - 1):
                if y in (4, 8, 12):
                    vx = max(1, min(w - 2, vx + (1 if (y // 4) % 2 == 0 else -1)))
                col = en[2] if y >= h - 3 else (en[1] if y % 3 != 0 else en[0])
                put(y, vx, col, emit=True)
                # Tiny fork branch near wrist
                if y in (h - 5, h - 3) and vx + 1 < w - 1:
                    put(y, vx + 1, en[0] if y == h - 5 else en[1], emit=True)
                if y == h - 4 and vx - 1 >= 1:
                    put(y, vx - 1, en_rim, emit=True)

    elif material == "sculk_claw_dark":
        # Predatory curved hand talons: dark obsidian/teal base fading through deep rim to glowing cutting edge!
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                if vn > 0.78:
                    put(y, x, en[2] if vn > 0.90 else en[1], emit=True)
                elif vn > 0.62:
                    put(y, x, en[0] if x == 0 else en_rim, emit=True)
                else:
                    idx = 0 if vn < 0.25 else (1 if vn < 0.45 else 2)
                    put(y, x, flesh[idx], emit=False)

    elif material == "bone_armor":
        # Authentic warm weathered olive-ivory Warden bone with dark root seams & ivory top highlight
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                grain = (
                    0.34 * math.sin(vn * 4.8 + un * 1.4 + phase_x)
                    + 0.20 * math.cos(un * 5.6 + phase_y)
                )
                ao = 0.28 if is_top else (-0.42 if is_bot else (0.22 - 0.44 * vn))
                edge_dist = min(x, y, w - 1 - x, h - 1 - y)
                if w >= 3 and h >= 3 and y == 0 and not is_bot:
                    ao += 0.28
                elif w >= 3 and h >= 3 and (y == h - 1 or edge_dist == 0):
                    ao -= 0.22
                val = 0.50 + grain * 0.22 + ao
                idx = 0 if val < 0.20 else (1 if val < 0.40 else (2 if val < 0.62 else (3 if val < 0.82 else 4)))
                put(y, x, bone[idx], emit=False)

    elif material == "maw_dark":
        # Near-pure abyssal vertical throat darkness (NO horizontal grey mailbox louvers!)
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                # Deepest void black down the center column, stepping gently to dark walls
                side = abs(un - 0.5) * 2.0
                depth = side * 0.78 + abs(vn - 0.5) * 0.28
                if depth < 0.48:
                    put(y, x, maw[0], emit=False)
                elif depth < 0.74:
                    put(y, x, maw[1], emit=False)
                else:
                    put(y, x, maw[2], emit=False)

    elif material == "maw_cavity":
        # Deep pitch-black abyssal throat with subtle vertical gullet darkness & tiny jagged rim fangs ONLY
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                side = abs(un - 0.5) * 2.0
                # Vertical recessed gullet shading — darkest straight down the middle
                if side < 0.58 and 0.14 < vn < 0.86:
                    put(y, x, maw[0], emit=False)
                elif side < 0.78:
                    put(y, x, maw[1], emit=False)
                else:
                    put(y, x, maw[2], emit=False)
        # Tiny jagged dark-teal / pale-edge serrations along upper & lower inner rim ONLY (NO goofy white buck-teeth!)
        if face_name in ("north", "south") and w >= 7 and h >= 6:
            # Upper inner rim fangs (short dark-teal nubs + 1-px outer fang edge)
            for fx in (1, 3, w - 4, w - 2):
                put(0, fx, maw[3], emit=False)
                if fx in (1, w - 2):
                    put(1, fx, fang_tip, emit=False)
                elif h >= 8:
                    put(1, fx, maw[2], emit=False)
            # Lower inner rim fangs
            for fx in (1, 2, w - 3, w - 2):
                put(h - 1, fx, maw[3], emit=False)
            if w >= 9:
                put(h - 2, 1, fang_tip, emit=False)
                put(h - 2, w - 2, fang_tip, emit=False)

    elif material == "warden_face_closed":
        # Closed blind evolved Minecraft Warden skull face (ZERO eyes, ZERO white teeth!)
        # Automatically switches to charred-obsidian palette on overload via pal.
        if face_name == "north":
            for y in range(h):
                vn = y / max(1, h - 1) if h > 1 else 0.5
                for x in range(w):
                    un = x / max(1, w - 1) if w > 1 else 0.5
                    # Symmetrical broad horizontal Warden skull plating & subtle organic contour
                    cx = abs(un - 0.5) * 2.0  # 0 at center, 1 at cheek edge
                    band = 0.24 * math.sin(vn * 5.8 + 0.4) + 0.16 * math.cos(cx * 3.1)
                    ao = 0.14 - 0.36 * vn
                    # Deepen vertical cheek/brow framing grooves near outer left/right columns
                    if x in (0, w - 1):
                        ao -= 0.34
                    elif x in (1, w - 2) and 1 <= y <= h - 2:
                        ao -= 0.14
                    # Slight chin highlight near lower center for sculpted blind skull planes
                    if y in (h - 2, h - 3) and 2 <= x <= w - 3:
                        ao += 0.14
                    val = 0.44 + band * 0.18 + ao
                    idx = 0 if val < 0.22 else (1 if val < 0.44 else (2 if val < 0.66 else (3 if val < 0.85 else 4)))
                    put(y, x, flesh[idx], emit=False)
            # Subtle dark horizontal closed-mouth seam near the upper edge (under overhanging lip drips)
            seam_y1 = min(h - 1, 2)
            seam_y2 = min(h - 1, 3) if h >= 9 else seam_y1
            for x in range(1, max(1, w - 1)):
                put(seam_y1, x, maw[0], emit=False)
                if seam_y2 != seam_y1 and 1 <= x <= w - 2:
                    put(seam_y2, x, maw[1] if (x in (1, w - 2)) else flesh[0], emit=False)
            # Dark corner dimples flanking the closed mouth seam (classic Warden frown line)
            if seam_y2 + 1 < h and w >= 7:
                put(seam_y2 + 1, 1, maw[1], emit=False)
                put(seam_y2 + 1, w - 2, maw[1], emit=False)
            # Subtle vertical cheek/brow shading grooves below the seam
            if h >= 8 and w >= 7:
                for y in range(seam_y2 + 1, h - 2):
                    put(y, 2, flesh[1], emit=False)
                    put(y, w - 3, flesh[1], emit=False)
        elif face_name == "south":
            # Deep pitch-black inner lower jaw revealed ONLY when roaring/biting!
            for y in range(h):
                for x in range(w):
                    un = x / max(1, w - 1) if w > 1 else 0.5
                    side = abs(un - 0.5) * 2.0
                    put(y, x, maw[0] if side < 0.72 else maw[1], emit=False)
            # Tiny subtle jagged lower-lip serrations along top edge only
            if w >= 7 and h >= 4:
                for fx in (1, w - 2):
                    put(0, fx, fang_tip, emit=False)
                for fx in (2, w - 3):
                    put(0, fx, maw[3], emit=False)
        elif face_name == "up":
            # Pitch-black inner lower-lip rim exposed when roaring
            for y in range(h):
                for x in range(w):
                    put(y, x, maw[0] if (0 < x < w - 1) else maw[1], emit=False)
        else:
            # Side & bottom edges blend cleanly into dark ocean-teal / obsidian skull framing
            for y in range(h):
                vn = y / max(1, h - 1) if h > 1 else 0.5
                for x in range(w):
                    if is_bot:
                        put(y, x, flesh[0], emit=False)
                    else:
                        idx = 0 if vn > 0.65 else (1 if vn > 0.25 else 2)
                        put(y, x, flesh[idx], emit=False)

    elif material == "energy_soul_heart":
        # Menacing, jagged, asymmetric fractured Warden soul-vortex (NOT a cute smiley heart!)
        # Centered vertically inside the pitch-black chest cavity (matches image_4.png!).
        if face_name in ("north", "south"):
            vortex_mask = [
                "..r...d..",
                ".dm..mbr.",
                "rb..bhm..",
                "..mbhbr.d",
                ".dbhbmdr.",
                "rm.bhmd..",
                "..dmd.md.",
                ".rd...r..",
                "...r..d..",
            ]
            cmap = {
                "r": en_rim,
                "d": en[0],
                "m": en[1],
                "b": en[2],
                "h": en[3],
            }
            mh = len(vortex_mask)
            mw = len(vortex_mask[0])
            for y in range(h):
                my = min(mh - 1, int(y * mh / max(1, h)))
                for x in range(w):
                    mx = min(mw - 1, int(x * mw / max(1, w)))
                    ch = vortex_mask[my][mx]
                    if ch in cmap:
                        put(y, x, cmap[ch], emit=True)
        # Keep edge faces transparent so fractured vortex burns cleanly inside the dark chest void

    elif material == "energy_core_glow":
        # Subtle recessed inner core glow behind the soul-vortex cutout
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                d = math.hypot(un - 0.5, vn - 0.5)
                if d < 0.25:
                    put(y, x, en[2], emit=True)
                elif d < 0.48:
                    put(y, x, en[1], emit=True)
                elif d < 0.72:
                    put(y, x, en[0], emit=True)
                else:
                    put(y, x, en_rim, emit=True)

    elif material == "energy_ear_blade":
        # SOLID sweeping, tapering, stepped pixel-flame horn silhouette (NO pegboard holes!)
        # In Blockbench north face UV, x=w-1 is inner (head side) and x=0 is outer edge;
        # mirror on north so ux=0 is ALWAYS inner/attached edge and ux=w-1 is outer flame edge!
        if face_name in ("north", "south"):
            for y in range(h):
                vn = y / max(1, h - 1) if h > 1 else 0.5  # 0 = razor tip (top), 1 = notched base (bottom)
                # Row-specific jagged sweeping horn silhouette: wide notched base -> bold stepped belly -> razor tip!
                # Expressed as (inner_start_u, outer_end_u) in [0..w-1]
                if h >= 16:
                    # 20-row sweeping tapered pixel-flame ear silhouette (100% solid interior!)
                    prof_20 = [
                        (0, 1),   # 0: razor glowing tip!
                        (0, 2),   # 1
                        (0, 3),   # 2: upper flame step
                        (0, 3),   # 3
                        (0, 4),   # 4: stepped notch flare
                        (0, 5),   # 5
                        (0, 4),   # 6: subtle outer flame carve
                        (0, 5),   # 7
                        (0, 6),   # 8: strong flame sweep
                        (0, 6),   # 9
                        (0, 7),   # 10: widest mid-horn tooth
                        (0, 6),   # 11: subtle stepped carve
                        (0, 7),   # 12
                        (0, 7),   # 13
                        (0, 6),   # 14: waist notch above base
                        (0, 7),   # 15
                        (0, 7),   # 16: wide dark base flare
                        (0, 6),   # 17
                        (0, 5),   # 18: notched root taper
                        (0, 4),   # 19: socket root
                    ]
                    pr = min(len(prof_20) - 1, int(y * len(prof_20) / h))
                    u_lo, u_hi = prof_20[pr]
                    u_lo = min(w - 1, int(round(u_lo * (w / 8.0))))
                    u_hi = min(w - 1, max(u_lo, int(round((u_hi + 1) * (w / 8.0))) - 1))
                else:
                    # Compact stepped flame fin (ear_side_flare)
                    taper = 1.0 - (1.0 - vn) ** 1.15
                    notch = 1 if (y % 3 == 1 and y not in (0, h - 1)) else 0
                    u_lo = 0
                    u_hi = max(1, min(w - 1, int(round((w - 1) * (0.28 + 0.72 * taper))) - notch))

                for x in range(w):
                    ux = (w - 1 - x) if face_name == "north" else x
                    if u_lo <= ux <= u_hi:
                        span = max(1, u_hi - u_lo)
                        un_in = (ux - u_lo) / span  # 0 = inner spine, 1 = outer flame edge
                        is_outer = (ux == u_hi)
                        # Dark-teal / deep-crimson notched root base
                        if vn > 0.88:
                            col = flesh[1] if (ux % 2 == 0 and vn > 0.93) else en_rim
                            put(y, x, col, emit=(col != flesh[1]))
                        elif vn > 0.74:
                            col = en_rim if (is_outer or ux == 0) else en[0]
                            put(y, x, col, emit=True)
                        # Tiny blazing highlight ONLY on top razor tip pixels (<= 10%!)
                        elif y <= 1 and ux <= 1:
                            put(y, x, en[3], emit=True)
                        elif vn < 0.22:
                            put(y, x, en[2] if not is_outer else en[1], emit=True)
                        elif is_outer:
                            put(y, x, en[0] if (y % 3 == 0) else en[1], emit=True)
                        elif ux <= 1:
                            # Crisp glowing leading ridge
                            put(y, x, en[2] if vn < 0.56 else en[1], emit=True)
                        else:
                            # Rich solid mid-horn gradient (NO holes!)
                            if vn < 0.45 and un_in < 0.62:
                                col = en[2]
                            elif vn < 0.66 and un_in < 0.78:
                                col = en[1]
                            else:
                                col = en[0]
                            put(y, x, col, emit=True)
        elif face_name == "west":
            # Slim glowing inner spine edge along attached skull side
            for y in range(h):
                vn = y / max(1, h - 1) if h > 1 else 0.5
                for x in range(w):
                    if y == 0:
                        col = en[3]
                    elif vn < 0.30:
                        col = en[2]
                    elif vn < 0.66:
                        col = en[1]
                    elif vn < 0.86:
                        col = en[0]
                    else:
                        col = en_rim
                    put(y, x, col, emit=True)

    elif material == "energy_ear_spine":
        # Slim solid leading-edge spine rib of the Warden ear horn (stops cleanly below tip!)
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                if vn < 0.10:
                    put(y, x, en[2], emit=True)
                elif vn < 0.42:
                    put(y, x, en[1], emit=True)
                elif vn < 0.76:
                    put(y, x, en[0], emit=True)
                else:
                    put(y, x, en_rim, emit=True)

    elif material == "energy_shin_core":
        # Deep saturated fluted energy shin blade (rich dark-rim edges, <=12% highlight spark at ground tip!)
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5  # 0=knee top, 1=planted foot tip
            for x in range(w):
                edge = (w >= 4 and (x == 0 or x == w - 1))
                center = (w <= 2 or x == w // 2 or (w >= 5 and x == w // 2 - 1))
                if edge:
                    col = en[0] if vn > 0.55 else en_rim
                elif center and vn > 0.88:
                    col = en[3]
                elif center and vn > 0.48:
                    col = en[2]
                elif vn > 0.30:
                    col = en[1]
                elif vn > 0.10:
                    col = en[0]
                else:
                    col = en_rim
                put(y, x, col, emit=True)

    elif material == "energy_shin_flame":
        # Alpha-cutout jagged trailing pixel-flame fins sweeping off calves & ankles (rich crimson/cyan depth!)
        if face_name in ("east", "west"):
            for y in range(h):
                vn = y / max(1, h - 1) if h > 1 else 0.5  # 0=top calf, 1=bottom ankle/ground
                for x in range(w):
                    un = x / max(1, w - 1) if w > 1 else 0.5
                    u_trail = un if face_name == "west" else (1.0 - un)
                    base_width = 0.28 + 0.68 * (vn ** 1.15)
                    tongue = 0.16 * math.sin(y * 1.9 + 0.4) + 0.12 * (1.0 if y % 3 == 0 else -0.5)
                    cutoff = base_width + tongue
                    if y >= h - 2 and u_trail < 0.82:
                        if u_trail < 0.16 and y == h - 1:
                            col = en[3]
                        elif u_trail < 0.34:
                            col = en[2]
                        elif u_trail < 0.62:
                            col = en[1]
                        else:
                            col = en[0]
                        put(y, x, col, emit=True)
                    elif u_trail < cutoff:
                        # Subtle darker inner flame streaks instead of harsh gaps
                        if 0.42 < u_trail < 0.66 and y % 4 == 2 and vn < 0.82:
                            col = en_rim
                        elif u_trail < 0.14 and vn > 0.84:
                            col = en[3]
                        elif u_trail < 0.28 and vn > 0.54:
                            col = en[2]
                        elif u_trail < 0.54:
                            col = en[1]
                        elif u_trail < 0.78:
                            col = en[0]
                        else:
                            col = en_rim
                        put(y, x, col, emit=True)
        elif face_name == "down":
            for y in range(h):
                for x in range(w):
                    put(y, x, en[1], emit=True)

    elif material == "energy_shin_front_fin":
        # Sharp vertical front shin-blade keel alpha-cutout card
        if face_name in ("east", "west"):
            for y in range(h):
                vn = y / max(1, h - 1) if h > 1 else 0.5
                for x in range(w):
                    un = x / max(1, w - 1) if w > 1 else 0.5
                    u_fwd = (1.0 - un) if face_name == "west" else un
                    edge = 0.48 + 0.42 * (vn ** 1.4) + (0.14 if y % 4 == 1 else -0.05)
                    if u_fwd < edge:
                        if vn > 0.86 and u_fwd < 0.24:
                            col = en[3]
                        elif vn > 0.58 and u_fwd < 0.48:
                            col = en[2]
                        elif u_fwd < 0.68:
                            col = en[1]
                        elif u_fwd < 0.88:
                            col = en[0]
                        else:
                            col = en_rim
                        put(y, x, col, emit=True)
        elif face_name in ("north", "down"):
            for y in range(h):
                for x in range(w):
                    put(y, x, en[1], emit=True)

    elif material == "energy_chain":
        # Chunky forged hollow chain link bars: deep rim border, saturated blood-crimson/cyan body, tiny single rivet spark!
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                edge = (x == 0 or x == w - 1) if w >= 3 else False
                end = (y == 0 or y == h - 1) if h >= 3 else False
                if h >= 6 and y == h // 2 and x == w // 2:
                    col = en[3]  # single tiny hot core rivet spark
                elif edge and end:
                    col = en_rim
                elif edge or end:
                    col = en_rim if (x == 0 or y == 0) else en[0]
                elif w >= 2 and h >= 6 and (y == h // 2 or y == h // 2 - 1):
                    col = en[2]
                elif 0.16 < vn < 0.84:
                    col = en[1]
                else:
                    col = en[0]
                put(y, x, col, emit=True)

    elif material == "energy_barb":
        # Sharp tapered chain barbs & single blade tip: dark root -> rich mid -> fiery edge -> tiny tip spark
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                if y == h - 1 and (w == 1 or x == w // 2):
                    put(y, x, en[3], emit=True)
                elif vn > 0.65:
                    put(y, x, en[2], emit=True)
                elif vn > 0.30:
                    put(y, x, en[1], emit=True)
                elif vn > 0.12:
                    put(y, x, en[0], emit=True)
                else:
                    put(y, x, en_rim, emit=True)

    elif material == "energy_socket":
        for y in range(h):
            vn = y / max(1, h - 1) if h > 1 else 0.5
            for x in range(w):
                un = x / max(1, w - 1) if w > 1 else 0.5
                d = max(abs(un - 0.5), abs(vn - 0.5)) * 2.0
                if d < 0.24:
                    col = en[3]
                elif d < 0.54:
                    col = en[2]
                elif d < 0.78:
                    col = en[1]
                elif d < 0.94:
                    col = en[0]
                else:
                    col = en_rim
                put(y, x, col, emit=True)

    else:
        for y in range(h):
            for x in range(w):
                put(y, x, en[1], emit=True)

    return albedo, emiss


# ---------------------------------------------------------------------------
# Shelf-Pack UV Allocator (sorted tallest-first for tight 256x256 packing!)
# ---------------------------------------------------------------------------
class UVPacker:
    def __init__(self, size: int = ATLAS_SIZE, pad: int = 1):
        self.size = size
        self.pad = pad
        self.albedo = np.zeros((size, size, 4), dtype=np.uint8)
        self.emiss = np.zeros((size, size, 4), dtype=np.uint8)
        self.cur_x = pad
        self.cur_y = pad
        self.row_h = 0
        self.cache: Dict[str, Tuple[int, int, int, int]] = {}
        self.allocated = 0

    def alloc_and_paint(
        self,
        key: Optional[str],
        w: int,
        h: int,
        material: str,
        face_name: str,
        pal: dict,
        rng: random.Random,
        cube_name: str,
    ) -> List[int]:
        w = max(1, int(round(w)))
        h = max(1, int(round(h)))
        if key and key in self.cache:
            u0, v0, u1, v1 = self.cache[key]
            return [u0, v0, u1, v1]

        if self.cur_x + w + self.pad > self.size:
            self.cur_x = self.pad
            self.cur_y += self.row_h + self.pad
            self.row_h = 0
        if self.cur_y + h + self.pad > self.size:
            raise RuntimeError(
                f"UV atlas overflow ({self.size}x{self.size}) placing {cube_name}/{face_name} {w}x{h} at ({self.cur_x},{self.cur_y})"
            )

        u0, v0 = self.cur_x, self.cur_y
        u1, v1 = u0 + w, v0 + h
        alb, emi = _make_face_pixels(w, h, material, face_name, pal, rng, cube_name)
        self.albedo[v0:v1, u0:u1] = alb
        self.emiss[v0:v1, u0:u1] = emi

        self.cur_x += w + self.pad
        self.row_h = max(self.row_h, h)
        self.allocated += 1
        if key:
            self.cache[key] = (u0, v0, u1, v1)
        return [u0, v0, u1, v1]


# ---------------------------------------------------------------------------
# Cube / Bone Builder Helpers
# ---------------------------------------------------------------------------
class ModelBuilder:
    def __init__(self, variant: str):
        self.variant = variant
        self.is_p2 = variant in ("sculk_terror_p2", "sculk_terror_overload")
        self.pal = PALETTES["overload" if variant == "sculk_terror_overload" else "cyan"]
        self.elements: List[dict] = []
        self.elem_meta: List[Tuple[dict, str, Optional[str]]] = []
        self.groups: Dict[str, dict] = {}
        self.group_order: List[str] = []

    def add_group(self, name: str, origin: List[float], parent: Optional[str] = None) -> dict:
        g = {
            "name": name,
            "origin": [round(float(x), 4) for x in origin],
            "rotation": [0, 0, 0],
            "color": 0,
            "uuid": _det_uuid(f"grp.{name}"),
            "export": True,
            "mirror_uv": False,
            "isOpen": False,
            "locked": False,
            "visibility": True,
            "autouv": 0,
            "children": [],
            "_parent": parent,
        }
        self.groups[name] = g
        self.group_order.append(name)
        if parent:
            self.groups[parent]["children"].append(g)
        return g

    def add_cube(
        self,
        name: str,
        group: str,
        from_pt: List[float],
        to_pt: List[float],
        material: str,
        rot: Optional[List[float]] = None,
        origin: Optional[List[float]] = None,
        share_key: Optional[str] = None,
        mirror_uv: bool = False,
    ) -> dict:
        dx = to_pt[0] - from_pt[0]
        dy = to_pt[1] - from_pt[1]
        dz = to_pt[2] - from_pt[2]
        assert dx >= 1 - 1e-6 and dy >= 1 - 1e-6 and dz >= 1 - 1e-6, f"{name}: dims must be >=1, got {(dx, dy, dz)}"
        assert abs(dx - round(dx)) < 1e-6 and abs(dy - round(dy)) < 1e-6 and abs(dz - round(dz)) < 1e-6, (
            f"{name}: dims must be integer, got {(dx, dy, dz)}"
        )
        cx = (from_pt[0] + to_pt[0]) / 2.0
        cy = (from_pt[1] + to_pt[1]) / 2.0
        cz = (from_pt[2] + to_pt[2]) / 2.0
        el = {
            "name": name,
            "box_uv": False,
            "rescale": False,
            "locked": False,
            "render_order": "default",
            "allow_mirror_modeling": True,
            "from": [round(float(x), 4) for x in from_pt],
            "to": [round(float(x), 4) for x in to_pt],
            "autouv": 0,
            "color": 0,
            "inflate": 0,
            "origin": [round(float(x), 4) for x in (origin if origin is not None else [cx, cy, cz])],
            "rotation": [round(float(x), 4) for x in (rot if rot is not None else [0, 0, 0])],
            "type": "cube",
            "uuid": _det_uuid(f"el.{name}"),
            "faces": {f: {"uv": [0, 0, 1, 1], "texture": 0} for f in FACES},
        }
        if mirror_uv:
            el["_mirror_uv"] = True
        self.elements.append(el)
        self.elem_meta.append((el, material, share_key))
        self.groups[group]["children"].append(el["uuid"])
        return el

    def add_sym_cube(
        self,
        base_name: str,
        group_l: str,
        group_r: str,
        from_l: List[float],
        to_l: List[float],
        material: str,
        rot_l: Optional[List[float]] = None,
        origin_l: Optional[List[float]] = None,
        share_prefix: Optional[str] = None,
    ):
        """Add left (+X) cube and exact X-mirrored right (-X) cube sharing clean UV islands."""
        sk = share_prefix or f"sym.{base_name}"
        self.add_cube(
            f"{base_name}_l", group_l, from_l, to_l, material,
            rot=rot_l, origin=origin_l, share_key=sk,
        )
        fr_r = [-to_l[0], from_l[1], from_l[2]]
        to_r = [-from_l[0], to_l[1], to_l[2]]
        rot_r = [rot_l[0], -rot_l[1], -rot_l[2]] if rot_l else [0, 0, 0]
        org_r = [-origin_l[0], origin_l[1], origin_l[2]] if origin_l else None
        self.add_cube(
            f"{base_name}_r", group_r, fr_r, to_r, material,
            rot=rot_r, origin=org_r, share_key=sk, mirror_uv=True,
        )

    def pack_textures(self) -> Tuple[Image.Image, Image.Image, dict]:
        packer = UVPacker(ATLAS_SIZE, pad=1)
        rng = random.Random(2027)

        # Collect all face allocation requests and sort tallest-first for tight packing
        requests = []
        for idx, (el, mat, sk) in enumerate(self.elem_meta):
            x = int(round(el["to"][0] - el["from"][0]))
            y = int(round(el["to"][1] - el["from"][1]))
            z = int(round(el["to"][2] - el["from"][2]))
            mirror = el.pop("_mirror_uv", False)
            dims = {"north": (x, y), "south": (x, y), "east": (z, y), "west": (z, y), "up": (x, z), "down": (x, z)}
            for f in FACES:
                fw, fh = dims[f]
                fk = {"east": "west", "west": "east"}.get(f, f) if mirror else f
                key = f"{sk}.{fk}.{fw}x{fh}" if sk else None
                requests.append((fh, fw, idx, el, mat, f, fk, key, mirror))

        requests.sort(key=lambda r: (-r[0], -r[1], r[2]))
        for fh, fw, _idx, el, mat, f, fk, key, mirror in requests:
            uv = packer.alloc_and_paint(key, fw, fh, mat, fk, self.pal, rng, el["name"])
            if mirror:
                uv = [uv[2], uv[1], uv[0], uv[3]]
            el["faces"][f] = {"uv": uv, "texture": 0}

        alb_img = Image.fromarray(packer.albedo, mode="RGBA")
        emi_img = Image.fromarray(packer.emiss, mode="RGBA")

        # Audit highlight cap (<= 20% of emissive pixels)
        emi_arr = packer.emiss
        emi_mask = emi_arr[:, :, 3] > 0
        hi_col = np.array(self.pal["energy"][3][:3], dtype=np.uint8)
        hi_mask = emi_mask & np.all(emi_arr[:, :, :3] == hi_col, axis=2)
        emi_total = int(emi_mask.sum())
        hi_total = int(hi_mask.sum())
        stats = {
            "unique_islands": packer.allocated,
            "atlas_rows_used_y": packer.cur_y + packer.row_h,
            "emissive_px": emi_total,
            "highlight_px": hi_total,
            "highlight_pct": round(100.0 * hi_total / max(1, emi_total), 1),
        }
        return alb_img, emi_img, stats


# ---------------------------------------------------------------------------
# Sculpt The Sculk Terror — v2 Evolved Minecraft Warden Anatomy
# ---------------------------------------------------------------------------
def build_geometry(variant: str) -> ModelBuilder:
    mb = ModelBuilder(variant)
    is_p2 = mb.is_p2

    # --- Bone Hierarchy (ALL rest rotations = [0, 0, 0]!) ---
    mb.add_group("root", [0, 0, 0])
    mb.add_group("hips", [0, 31, 1], "root")
    mb.add_group("torso", [0, 35, 1], "hips")
    mb.add_group("neck", [0, 53, -3.5], "torso")
    mb.add_group("h_head", [0, 56, -7.5], "neck")
    mb.add_group("jaw", [0, 54.5, -10.0], "h_head")
    mb.add_group("ear_l", [7.0, 63.0, -8.5], "h_head")
    mb.add_group("ear_r", [-7.0, 63.0, -8.5], "h_head")

    mb.add_group("arm_l", [14.5, 51, -1.5], "torso")
    mb.add_group("forearm_l", [21.5, 37, -1], "arm_l")
    mb.add_group("hand_l", [26.0, 22.5, -4], "forearm_l")

    mb.add_group("arm_r", [-14.5, 51, -1.5], "torso")
    mb.add_group("forearm_r", [-21.5, 37, -1], "arm_r")
    mb.add_group("hand_r", [-26.0, 22.5, -4], "forearm_r")

    mb.add_group("leg_l", [6.5, 30, 0.5], "hips")
    mb.add_group("shin_l", [8.0, 16.5, 0.5], "leg_l")
    mb.add_group("leg_r", [-6.5, 30, 0.5], "hips")
    mb.add_group("shin_r", [-8.0, 16.5, 0.5], "leg_r")

    # =========================================================================
    # 1. LEAN TAPERED WAIST & PELVIS (Y = 27 -> 38) — dramatic V-taper!
    # =========================================================================
    mb.add_cube("pelvis_core", "hips", [-6.5, 27.0, -3.0], [6.5, 33.0, 4.0], "sculk_flesh")
    mb.add_cube("waist_mid", "hips", [-6.0, 32.0, -3.5], [6.0, 38.0, 3.5], "sculk_flesh")
    mb.add_cube("waist_bone_crest", "hips", [-3.0, 26.5, -4.0], [3.0, 31.5, -2.0], "bone_armor", rot=[10, 0, 0])
    mb.add_cube("pelvis_bone_back", "hips", [-2.5, 27.5, 3.2], [2.5, 33.5, 5.2], "bone_armor", rot=[-10, 0, 0])
    mb.add_sym_cube("hip_guard", "hips", "hips", [5.5, 28.0, -2.5], [8.5, 32.0, 3.5], "sculk_flesh", rot_l=[0, 0, 8], share_prefix="hip_g")
    mb.add_sym_cube("hip_bone_lip", "hips", "hips", [3.0, 30.0, -3.9], [7.0, 32.0, -1.9], "bone_armor", rot_l=[0, -12, -16], share_prefix="hip_b")

    # =========================================================================
    # 2. LONG ATHLETIC LEGS & BLAZING CYAN PIXEL-FLAME SHINS (Y = 0.0 -> 30.5)
    #    Wide predatory stance — clear open negative space between thighs!
    #    NO boxy cartoon toes!
    # =========================================================================
    # Upper thighs (dark deep-ocean teal Warden sculk, gentle outward stance)
    mb.add_sym_cube(
        "thigh_main", "leg_l", "leg_r",
        [3.5, 16.0, -2.5], [9.5, 31.0, 3.5], "sculk_flesh",
        rot_l=[-4, 0, 8], origin_l=[6.5, 30.0, 0.5], share_prefix="thigh_m",
    )
    mb.add_sym_cube(
        "thigh_muscle_out", "leg_l", "leg_r",
        [8.4, 20.0, -2.0], [10.4, 29.0, 3.0], "sculk_flesh",
        rot_l=[-4, 0, 10], origin_l=[7.5, 29.0, 0.5], share_prefix="thigh_out",
    )
    # Weathered olive-ivory bone knee cap & outer hip spur
    mb.add_sym_cube(
        "knee_bone", "leg_l", "leg_r",
        [5.0, 14.5, -4.2], [10.0, 18.5, -1.2], "bone_armor",
        rot_l=[-8, 0, 6], origin_l=[7.5, 16.5, -2.0], share_prefix="knee_b",
    )
    mb.add_sym_cube(
        "thigh_bone_spur", "leg_l", "leg_r",
        [8.8, 22.5, -1.0], [10.8, 27.5, 2.0], "bone_armor",
        rot_l=[0, 0, 12], share_prefix="th_spur",
    )

    # Lower Shins — ICONIC BLAZING TAPERED CYAN PIXEL-FLAME SHIN-BLADES (image_2.png & 02_06_2.png!)
    # Flat planted base exact at Y = 0.0 (rot=[0,0,0] on grounded base pieces!)
    mb.add_sym_cube(
        "shin_core_dark", "shin_l", "shin_r",
        [6.5, 2.0, -0.5], [10.5, 17.0, 3.5], "sculk_flesh",
        share_prefix="shin_dk",
    )
    mb.add_sym_cube(
        "shin_energy_main", "shin_l", "shin_r",
        [6.0, 0.5, -2.5], [11.0, 16.5, 1.5], "energy_shin_core",
        share_prefix="shin_en",
    )
    mb.add_sym_cube(
        "shin_energy_anklet", "shin_l", "shin_r",
        [5.5, 0.0, -3.2], [11.5, 5.0, 2.8], "energy_shin_core",
        share_prefix="shin_ank",
    )
    # Sharp forward shin-blade ridge (alpha-cutout card, NO cartoon toes!)
    mb.add_sym_cube(
        "shin_front_keel", "shin_l", "shin_r",
        [8.0, 0.0, -6.2], [9.0, 15.0, -3.2], "energy_shin_front_fin",
        share_prefix="shin_keel",
    )
    # Twin parallel jagged alpha-cutout trailing cyan pixel-flame fins sweeping off calves/ankles!
    mb.add_sym_cube(
        "shin_flame_out", "shin_l", "shin_r",
        [10.2, 0.35, 1.2], [11.2, 16.35, 11.2], "energy_shin_flame",
        rot_l=[0, 6, 0], origin_l=[10.7, 0.35, 1.2], share_prefix="shin_flm",
    )
    mb.add_sym_cube(
        "shin_flame_in", "shin_l", "shin_r",
        [5.8, 0.35, 1.2], [6.8, 16.35, 11.2], "energy_shin_flame",
        rot_l=[0, -6, 0], origin_l=[6.3, 0.35, 1.2], share_prefix="shin_flm",
    )
    # Sleek tapered outer calf side blade glow
    mb.add_sym_cube(
        "shin_side_blade", "shin_l", "shin_r",
        [11.6, 0.6, -1.8], [12.6, 14.6, 2.2], "energy_shin_core",
        rot_l=[0, 0, -4], origin_l=[11.6, 14.6, 0.2], share_prefix="shin_sb",
    )

    # =========================================================================
    # 3. BROAD FORWARD-HUNCHED WARDEN TORSO, BONE RIBCAGE & SOUL-HEART CORE
    #    (Y = 36 -> 56, chest ~25u wide, shoulders ~36u wide!)
    # =========================================================================
    mb.add_cube("chest_lower", "torso", [-9.0, 36.0, -5.0], [9.0, 44.0, 5.0], "sculk_flesh", rot=[-6, 0, 0], origin=[0, 39, 0])
    mb.add_cube("chest_upper", "torso", [-12.5, 42.0, -7.5], [12.5, 55.0, 6.5], "sculk_flesh", rot=[-14, 0, 0], origin=[0, 48, 0])
    mb.add_cube("back_hump", "torso", [-11.0, 44.0, 0.5], [11.0, 56.0, 8.5], "sculk_flesh", rot=[-22, 0, 0], origin=[0, 49, 4])
    mb.add_cube("trap_bridge", "torso", [-9.5, 51.0, -4.5], [9.5, 57.0, 4.5], "sculk_flesh", rot=[-14, 0, 0], origin=[0, 54, 0])
    # Sculpted flaring lats creating strong V-taper from waist up to huge shoulders
    mb.add_sym_cube(
        "lat_muscle", "torso", "torso",
        [8.5, 39.0, -4.0], [13.5, 52.0, 5.0], "sculk_flesh",
        rot_l=[-8, 0, 16], origin_l=[9.0, 39.5, 0.5], share_prefix="lat_m",
    )

    # Central Recessed Pitch-Black Cavity + Iconic Hollow Glowing Cyan Warden Soul-Heart!
    mb.add_cube("core_void", "torso", [-5.5, 38.5, -8.8], [5.5, 49.5, -5.8], "maw_dark", share_key="core_v")
    mb.add_cube("core_soul_heart", "torso", [-4.5, 39.5, -9.8], [4.5, 48.5, -8.8], "energy_soul_heart", share_key="core_sh")

    # Warm Weathered Olive-Ivory Bone Collar Mantle & 3 Sleek Curved Warden Rib Pairs
    mb.add_sym_cube(
        "bone_collar_v", "torso", "torso",
        [4.5, 49.2, -10.5], [16.5, 53.2, -6.5], "bone_armor",
        rot_l=[-12, -10, -24], share_prefix="b_col",
    )
    # Curved Rib 1 (upper — sleek 2u tall with crisp dark-teal rib gaps!)
    mb.add_sym_cube(
        "bone_rib1_front", "torso", "torso",
        [5.2, 46.2, -10.3], [13.2, 48.2, -7.3], "bone_armor",
        rot_l=[-12, -16, -24], share_prefix="b_r1f",
    )
    mb.add_sym_cube(
        "bone_rib1_side", "torso", "torso",
        [11.0, 46.2, -7.2], [14.0, 48.2, 4.8], "bone_armor",
        rot_l=[-10, -6, 10], share_prefix="b_r1s",
    )
    # Curved Rib 2 (mid)
    mb.add_sym_cube(
        "bone_rib2_front", "torso", "torso",
        [4.8, 42.0, -10.0], [11.8, 44.0, -7.0], "bone_armor",
        rot_l=[-10, -16, -28], share_prefix="b_r2f",
    )
    mb.add_sym_cube(
        "bone_rib2_side", "torso", "torso",
        [10.0, 42.0, -6.8], [13.0, 44.0, 3.2], "bone_armor",
        rot_l=[-8, -6, 12], share_prefix="b_r2s",
    )
    # Curved Rib 3 (lower)
    mb.add_sym_cube(
        "bone_rib3_front", "torso", "torso",
        [3.8, 38.0, -9.5], [9.8, 40.0, -6.5], "bone_armor",
        rot_l=[-8, -14, -32], share_prefix="b_r3f",
    )
    mb.add_sym_cube(
        "bone_rib3_side", "torso", "torso",
        [8.8, 38.0, -5.8], [11.8, 40.0, 2.2], "bone_armor",
        rot_l=[-6, -6, 12], share_prefix="b_r3s",
    )
    mb.add_cube("bone_sternum_base", "torso", [-2.5, 35.5, -9.0], [2.5, 38.5, -6.0], "bone_armor", rot=[8, 0, 0], share_key="b_st_b")

    # Massive Weathered Bone Shoulder Mantle Caps (image.png!)
    mb.add_sym_cube(
        "shoulder_bone_cap", "torso", "torso",
        [9.5, 51.5, -6.5], [17.5, 56.5, 3.5], "bone_armor",
        rot_l=[-14, -6, -20], share_prefix="sh_bcap",
    )
    # 5 Tall Jagged Weathered-Bone Dorsal Neck & Back Spines (image.png top center!)
    mb.add_cube(
        "dorsal_spine_c1", "torso", [-1.5, 54.0, 0.5], [1.5, 65.0, 3.5], "bone_armor",
        rot=[-24, 0, 0], origin=[0, 54.5, 2.0], share_key="dsp_c1",
    )
    mb.add_cube(
        "dorsal_spine_c2", "torso", [-1.0, 50.0, 4.5], [1.0, 60.0, 7.5], "bone_armor",
        rot=[-34, 0, 0], origin=[0, 50.5, 6.0], share_key="dsp_c2",
    )
    mb.add_cube(
        "dorsal_spine_c3", "torso", [-0.5, 44.0, 6.5], [0.5, 52.0, 9.5], "bone_armor",
        rot=[-28, 0, 0], origin=[0, 44.5, 8.0], share_key="dsp_c3",
    )
    mb.add_sym_cube(
        "dorsal_spine_mid", "torso", "torso",
        [4.5, 53.0, -1.5], [7.5, 65.0, 1.5], "bone_armor",
        rot_l=[-20, 14, -22], origin_l=[6.0, 53.5, 0.0], share_prefix="dsp_m",
    )
    mb.add_sym_cube(
        "dorsal_spine_out", "torso", "torso",
        [8.5, 51.0, 1.5], [11.5, 62.0, 4.5], "bone_armor",
        rot_l=[-28, 18, -32], origin_l=[10.0, 51.5, 3.0], share_prefix="dsp_o",
    )

    # =========================================================================
    # 4. HEAVY HUNCHED NECK (neck)
    # =========================================================================
    mb.add_cube("neck_core", "neck", [-5.5, 51.0, -10.0], [5.5, 58.0, -2.0], "sculk_flesh", rot=[-20, 0, 0], origin=[0, 54, -6])
    mb.add_sym_cube("neck_bone_gill", "neck", "neck", [5.2, 52.0, -8.0], [8.2, 56.0, -4.0], "bone_armor", rot_l=[-16, -20, -24], share_prefix="n_gill")

    # =========================================================================
    # 5. AUTHENTIC BLIND EVOLVED WARDEN HEAD, GAPING BLACK MAW & PIXEL-FLAME EARS
    #    ZERO EYES! ZERO WHITE BUCK-TEETH! (image.png & image_2.png!)
    # =========================================================================
    # Hollow-carved Warden skull framing a HUGE recessed abyssal vertical maw!
    mb.add_cube("skull_back", "h_head", [-6.0, 53.5, -10.5], [6.0, 67.5, -2.5], "sculk_skull")
    mb.add_cube("skull_top_brow", "h_head", [-7.0, 64.5, -15.8], [7.0, 68.5, -9.8], "sculk_skull")
    mb.add_sym_cube("skull_cheek", "h_head", "h_head", [4.8, 54.5, -15.5], [7.8, 64.5, -9.5], "sculk_skull", share_prefix="sk_chk")
    mb.add_sym_cube("skull_brow_ridge", "h_head", "h_head", [4.0, 66.0, -16.2], [8.0, 69.0, -12.2], "sculk_skull", rot_l=[-8, 0, -6], share_prefix="sk_brw")

    # Recessed pitch-black gaping vertical maw (NO eyes, NO horizontal mailbox louvers, NO goofy white teeth!)
    mb.add_cube("maw_void_back", "h_head", [-4.5, 54.5, -11.5], [4.5, 64.5, -10.5], "maw_cavity", share_key="maw_vb")
    mb.add_sym_cube("maw_wall_v", "h_head", "h_head", [3.5, 55.0, -13.5], [4.5, 64.0, -11.5], "maw_dark", share_prefix="maw_wv")

    # Iconic dripping dark-teal sculk upper-lip overhang (image.png!) — overhangs closed mouth seam by 0.7u
    mb.add_cube("maw_upper_lip_drip", "h_head", [-5.5, 61.6, -16.4], [5.5, 65.6, -15.4], "sculk_drip_fringe", share_key="maw_drip")

    # Subtle weathered bone cheek trim on outer rear jaw corners only
    mb.add_sym_cube("skull_rear_bone", "h_head", "h_head", [7.1, 54.5, -9.2], [8.1, 61.5, -4.2], "bone_armor", rot_l=[0, -10, -8], share_prefix="sk_rb")

    # Articulated LOWER JAW (closed blind Warden face at rest; swings -52..-56 deg X downward on roars/howls/bites!)
    mb.add_cube("jaw_face_front", "jaw", [-4.5, 54.0, -15.7], [4.5, 64.0, -14.7], "warden_face_closed", share_key="jaw_ff")
    mb.add_cube("jaw_floor", "jaw", [-6.5, 52.0, -15.2], [6.5, 55.0, -9.2], "sculk_skull", share_key="jaw_fl")
    mb.add_cube("jaw_inner_dark", "jaw", [-4.0, 54.8, -14.2], [4.0, 55.8, -11.2], "maw_dark", share_key="jaw_in")
    mb.add_sym_cube("jaw_lip_rim", "jaw", "jaw", [4.0, 54.2, -14.9], [6.0, 56.2, -10.9], "sculk_skull", share_prefix="jaw_lr")

    # Massive SOLID Stepped Pixel-Flame Warden Acoustic Tendril Ears (ear_l / ear_r!)
    # Sweeping, tapering flame-horn silhouette flared boldly outward at ~40 deg (NO pegboard holes!)
    mb.add_sym_cube(
        "ear_root", "ear_l", "ear_r",
        [6.0, 62.0, -9.5], [10.0, 66.0, -7.5], "sculk_flesh",
        rot_l=[8, -6, -34], origin_l=[7.0, 63.0, -8.5], share_prefix="ear_rt",
    )
    mb.add_sym_cube(
        "ear_spine_rail", "ear_l", "ear_r",
        [6.4, 63.0, -9.5], [7.4, 78.0, -7.5], "energy_ear_spine",
        rot_l=[10, -8, -40], origin_l=[7.0, 63.0, -8.5], share_prefix="ear_sp",
    )
    mb.add_sym_cube(
        "ear_blade_front", "ear_l", "ear_r",
        [6.8, 62.2, -9.0], [14.8, 82.2, -8.0], "energy_ear_blade",
        rot_l=[10, -8, -40], origin_l=[7.0, 63.0, -8.5], share_prefix="ear_bf",
    )
    mb.add_sym_cube(
        "ear_blade_back", "ear_l", "ear_r",
        [7.4, 63.0, -7.6], [14.4, 81.0, -6.6], "energy_ear_blade",
        rot_l=[12, -12, -41], origin_l=[7.0, 63.0, -8.5], share_prefix="ear_bb",
    )
    mb.add_sym_cube(
        "ear_side_flare", "ear_l", "ear_r",
        [8.2, 64.0, -10.0], [14.2, 74.0, -9.0], "energy_ear_blade",
        rot_l=[8, 6, -46], origin_l=[7.0, 63.0, -8.5], share_prefix="ear_sf",
    )

    # =========================================================================
    # 6. MASSIVE OUTSTRETCHED CLAWED WARDEN ARMS (wingspan ~66-70u!)
    #    Angled boldly OUTWARD from shoulders — ferocious wide predatory stance!
    # =========================================================================
    # Upper arms (arm_l / arm_r, pivot [±14.5, 51, -1.5])
    mb.add_sym_cube(
        "shoulder_deltoid", "arm_l", "arm_r",
        [12.0, 44.0, -5.0], [21.0, 54.0, 4.0], "sculk_flesh",
        rot_l=[4, 0, 20], origin_l=[14.5, 51.0, -1.5], share_prefix="sh_delt",
    )
    mb.add_sym_cube(
        "pauldron_bone_cap", "arm_l", "arm_r",
        [16.0, 47.0, -5.5], [23.0, 55.0, 4.5], "bone_armor",
        rot_l=[2, -4, 24], origin_l=[14.5, 51.0, -1.5], share_prefix="pld_b",
    )
    mb.add_sym_cube(
        "pauldron_crest", "arm_l", "arm_r",
        [18.5, 52.0, -3.5], [23.5, 57.0, 2.5], "bone_armor",
        rot_l=[-10, -8, 28], origin_l=[19.5, 52.5, -0.5], share_prefix="pld_cr",
    )
    mb.add_sym_cube(
        "bicep", "arm_l", "arm_r",
        [15.0, 35.0, -4.5], [22.0, 48.0, 2.5], "sculk_flesh",
        rot_l=[4, 0, 20], origin_l=[14.5, 51.0, -1.5], share_prefix="bicep_m",
    )
    mb.add_sym_cube(
        "elbow_bone_spur", "arm_l", "arm_r",
        [20.8, 36.2, 1.5], [23.8, 41.2, 5.5], "bone_armor",
        rot_l=[18, 0, 20], origin_l=[21.5, 38.0, 2.0], share_prefix="elb_sp",
    )

    # Enormous heavy Warden forearms (cyan-veined deep-ocean teal! image.png left!)
    mb.add_sym_cube(
        "forearm_main", "forearm_l", "forearm_r",
        [18.5, 22.0, -6.5], [26.5, 38.0, 1.5], "sculk_vein_arm",
        rot_l=[-10, 0, 15], origin_l=[21.5, 37.0, -1.0], share_prefix="fa_main",
    )
    mb.add_sym_cube(
        "forearm_outer_ridge", "forearm_l", "forearm_r",
        [25.2, 25.0, -4.5], [28.2, 36.0, 0.5], "sculk_flesh",
        rot_l=[-10, 0, 17], origin_l=[21.5, 37.0, -1.0], share_prefix="fa_rdg",
    )
    mb.add_sym_cube(
        "forearm_bone_guard", "forearm_l", "forearm_r",
        [25.8, 30.0, -1.5], [27.8, 37.0, 2.5], "bone_armor",
        rot_l=[-6, 0, 17], origin_l=[21.5, 37.0, -1.0], share_prefix="fa_bg",
    )

    # Massive predatory clawed hand + 4 long curved 2-segment talon fingers (02_06_2.png!)
    mb.add_sym_cube(
        "palm", "hand_l", "hand_r",
        [23.2, 17.5, -8.0], [30.2, 23.5, -1.0], "sculk_flesh",
        rot_l=[-8, -6, 10], origin_l=[26.0, 22.5, -4.0], share_prefix="palm_m",
    )
    # 3 primary predatory fingers + 1 opposable inner thumb (base + inward-hooked talon tip!)
    fingers = [
        ("f_out", 28.6, -6.8, -14, -22, 18, -36),
        ("f_mid", 26.2, -8.2, -16, 0, 6, -34),
        ("f_in", 23.8, -7.2, -14, 18, -10, -40),
        ("f_thm", 22.0, -4.4, -10, 32, -26, -48),
    ]
    for fn, fx, fz, brx, bry, brz, tip_rz in fingers:
        mb.add_sym_cube(
            f"{fn}_base", "hand_l", "hand_r",
            [fx, 12.2, fz], [fx + 2.0, 18.2, fz + 2.0], "sculk_flesh",
            rot_l=[brx, bry, brz], origin_l=[fx + 1.0, 18.0, fz + 1.0], share_prefix="fng_base",
        )
        adx, ady, adz = _rot_xyz(0.0, -5.2, 0.0, brx, bry, brz)
        tx, ty, tz = fx + 1.0 + adx, 18.0 + ady, fz + 1.0 + adz
        mb.add_sym_cube(
            f"{fn}_tip", "hand_l", "hand_r",
            [tx - 0.5, ty - 5.2, tz - 1.0], [tx + 0.5, ty + 0.8, tz + 1.0], "sculk_claw_dark",
            rot_l=[brx - 12, bry, tip_rz], origin_l=[tx, ty, tz], share_prefix="fng_tip",
        )

    # =========================================================================
    # 7. PHASE 2 & OVERLOAD — 4 CHUNKY ORGANICALLY S-CURVING BARBED HOLLOW CHAINS
    #    Upper sockets wider & lower so chains arch cleanly OUTSIDE the ears!
    #    Lower pair sweeps wide so chest soul-vortex stays 100% unobstructed!
    # =========================================================================
    if is_p2:
        chain_splines = {
            # Upper pair: wider & lower scapula socket -> sweeps boldly outside ears (~|X|>=25 at ear height)!
            "ul": [
                (11.5, 47.5, 7.0),
                (22.0, 53.5, 13.0),
                (31.5, 64.5, 12.5),
                (39.0, 74.5, 4.5),
                (39.5, 77.5, -6.5),
                (32.5, 71.0, -15.0),
            ],
            # Lower pair: sweeping wide flank arcs clear of chest core!
            "ll": [
                (11.0, 38.5, 6.5),
                (22.5, 35.5, 12.5),
                (34.0, 37.5, 10.5),
                (42.5, 43.5, 1.5),
                (41.0, 51.0, -8.5),
                (33.5, 55.0, -17.0),
            ],
        }
        chain_splines["ur"] = [(-x, y, z) for (x, y, z) in chain_splines["ul"]]
        chain_splines["lr"] = [(-x, y, z) for (x, y, z) in chain_splines["ll"]]

        for sid in ("ul", "ur", "ll", "lr"):
            sx, sy, sz = chain_splines[sid][0]
            # 5-cube hollow glowing socket anchored cleanly on outer scapula / lower back
            mb.add_cube(f"sock_{sid}_core", "torso", [sx - 1.5, sy - 1.5, sz - 0.8], [sx + 1.5, sy + 1.5, sz + 0.2], "energy_socket", share_key="sock_c")
            mb.add_cube(f"sock_{sid}_top", "torso", [sx - 2.5, sy + 1.5, sz - 0.5], [sx + 2.5, sy + 2.5, sz + 1.5], "energy_chain", share_key="sock_tb")
            mb.add_cube(f"sock_{sid}_bot", "torso", [sx - 2.5, sy - 2.5, sz - 0.5], [sx + 2.5, sy - 1.5, sz + 1.5], "energy_chain", share_key="sock_tb")
            mb.add_cube(f"sock_{sid}_l", "torso", [sx + 1.5, sy - 1.5, sz - 0.2], [sx + 2.5, sy + 1.5, sz + 1.8], "energy_chain", share_key="sock_lr")
            mb.add_cube(f"sock_{sid}_r", "torso", [sx - 2.5, sy - 1.5, sz - 0.2], [sx - 1.5, sy + 1.5, sz + 1.8], "energy_chain", share_key="sock_lr")

            # Sample 7 evenly arc-length spaced points -> 6 chunky tightly-interlocking hollow links!
            pts = _catmull_rom_sample(chain_splines[sid], 6)
            parent_bone = "torso"
            for seg_i in range(1, 7):
                p0 = pts[seg_i - 1]
                p1 = pts[seg_i]
                px, py, pz = p0
                seg_rx, seg_ry, seg_dist = _dir_to_euler_xy(p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2])
                link_len = max(12, int(round(seg_dist + 4.0)))
                z_start = pz - 2.0  # tightly interlocks over previous link endpoint -> ZERO mid-arc gaps!
                rail_len = (link_len - 2) if seg_i == 6 else link_len  # stop before closed tip collar (no pitchfork!)

                bname = f"chain_{sid}_s{seg_i}"
                mb.add_group(bname, [px, py, pz], parent_bone)
                org = [px, py, pz]
                is_vert = (seg_i % 2 == 1)

                if is_vert:
                    # Chunky 2x2 hollow vertical link frame + 0.5u-recessed 1x3x2 crossbars (0 coplanar / near_parallel!)
                    mb.add_cube(
                        f"{bname}_top", bname,
                        [px - 1.0, py + 1.5, z_start], [px + 1.0, py + 3.5, z_start + rail_len],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_rail",
                    )
                    mb.add_cube(
                        f"{bname}_bot", bname,
                        [px - 1.0, py - 3.5, z_start], [px + 1.0, py - 1.5, z_start + rail_len],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_rail",
                    )
                    mb.add_cube(
                        f"{bname}_fr", bname,
                        [px - 0.5, py - 1.5, z_start + 0.5], [px + 0.5, py + 1.5, z_start + 2.5],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_end",
                    )
                    mb.add_cube(
                        f"{bname}_bk", bname,
                        [px - 0.5, py - 1.5, z_start + rail_len - 2.5], [px + 0.5, py + 1.5, z_start + rail_len - 0.5],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_end",
                    )
                    if seg_i < 6:
                        by0, by1 = (py + 3.5, py + 6.5) if (seg_i % 4 == 1) else (py - 6.5, py - 3.5)
                        mb.add_cube(
                            f"{bname}_barb", bname,
                            [px - 0.5, by0, z_start + rail_len // 2], [px + 0.5, by1, z_start + rail_len // 2 + 1],
                            "energy_barb", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_barb",
                        )
                else:
                    # Chunky 2x2 hollow horizontal link frame + 0.5u-recessed 3x1x2 crossbars (0 coplanar / near_parallel!)
                    mb.add_cube(
                        f"{bname}_l", bname,
                        [px + 1.5, py - 1.0, z_start], [px + 3.5, py + 1.0, z_start + rail_len],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_rail",
                    )
                    mb.add_cube(
                        f"{bname}_r", bname,
                        [px - 3.5, py - 1.0, z_start], [px - 1.5, py + 1.0, z_start + rail_len],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_rail",
                    )
                    mb.add_cube(
                        f"{bname}_fr", bname,
                        [px - 1.5, py - 0.5, z_start + 0.5], [px + 1.5, py + 0.5, z_start + 2.5],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_end",
                    )
                    mb.add_cube(
                        f"{bname}_bk", bname,
                        [px - 1.5, py - 0.5, z_start + rail_len - 2.5], [px + 1.5, py + 0.5, z_start + rail_len - 0.5],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_end",
                    )
                    if seg_i < 6:
                        if sid.endswith("l"):
                            bx0, bx1 = (px + 3.5, px + 6.5)
                        else:
                            bx0, bx1 = (px - 6.5, px - 3.5)
                        mb.add_cube(
                            f"{bname}_barb", bname,
                            [bx0, py - 0.5, z_start + rail_len // 2], [bx1, py + 0.5, z_start + rail_len // 2 + 1],
                            "energy_barb", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_barb",
                        )

                # Closed single sharp pointed voxel blade barb at chain tip (NO 2-prong pitchfork!)
                if seg_i == 6:
                    tip_z = z_start + rail_len
                    mb.add_cube(
                        f"{bname}_tip_cap", bname,
                        [px - 2.0, py - 1.5, tip_z - 0.5], [px + 2.0, py + 1.5, tip_z + 1.5],
                        "energy_chain", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_tip_cap",
                    )
                    mb.add_cube(
                        f"{bname}_tip_base", bname,
                        [px - 1.0, py - 1.0, tip_z + 1.5], [px + 1.0, py + 1.0, tip_z + 4.5],
                        "energy_barb", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_tip_b",
                    )
                    mb.add_cube(
                        f"{bname}_tip", bname,
                        [px - 0.5, py - 0.5, tip_z + 4.5], [px + 0.5, py + 0.5, tip_z + 8.5],
                        "energy_barb", rot=[seg_rx, seg_ry, 0], origin=org, share_key="cl_tip",
                    )
                parent_bone = bname

    return mb


# ---------------------------------------------------------------------------
# Animation Helpers (strictly 20 TPS grid = multiples of 0.05s, catmullrom)
# ---------------------------------------------------------------------------
def _snap_t(t: float) -> float:
    return round(round(t * 20.0) / 20.0, 4)


def _kf_ch(channel: str, t: float, x: float, y: float, z: float, interp: str = "catmullrom") -> dict:
    return {
        "channel": channel,
        "data_points": [{"x": round(x, 3), "y": round(y, 3), "z": round(z, 3)}],
        "uuid": str(uuid.uuid4()),
        "time": _snap_t(t),
        "color": -1,
        "interpolation": interp,
    }


def _build_anim(name: str, length: float, loop: str, bone_tracks: Dict[str, List[dict]], groups: Dict[str, dict]) -> dict:
    animators = {}
    for bname, kfs in bone_tracks.items():
        if bname not in groups:
            continue
        by_ch: Dict[str, List[dict]] = {}
        for k in kfs:
            by_ch.setdefault(k["channel"], []).append(k)
        merged: List[dict] = []
        for ch, ch_kfs in by_ch.items():
            ch_kfs.sort(key=lambda item: item["time"])
            if ch_kfs[0]["time"] > 0.0 and loop != "loop":
                merged.append(_kf_ch(ch, 0.0, 0.0, 0.0, 0.0, "catmullrom"))
            merged.extend(ch_kfs)
        clean_kfs = []
        for idx, k in enumerate(sorted(merged, key=lambda item: (item["channel"], item["time"]))):
            kk = dict(k)
            kk["uuid"] = _det_uuid(f"kf.{name}.{bname}.{kk['channel']}.{idx}")
            clean_kfs.append(kk)
        animators[groups[bname]["uuid"]] = {
            "name": bname,
            "type": "bone",
            "keyframes": clean_kfs,
        }
    return {
        "uuid": _det_uuid(f"anim.{name}"),
        "name": name,
        "loop": loop,
        "override": False,
        "length": _snap_t(length),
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


def _chain_wave(
    tracks: Dict[str, List[dict]],
    length: float,
    samples: int,
    amp_x: float = 6.0,
    amp_y: float = 5.0,
    base_pitch: Optional[Dict[str, float]] = None,
    base_yaw: Optional[Dict[str, float]] = None,
    loop: bool = True,
    phase_speed: float = 1.0,
    interp: str = "catmullrom",
):
    """Add smooth sinusoidal serpent ripple across the 4 S-curving chains (24 bones)."""
    for ci, sid in enumerate(("ul", "ur", "ll", "lr")):
        side_sgn = 1.0 if sid.endswith("l") else -1.0
        row_phase = 0.0 if sid.startswith("u") else 1.25
        bp = (base_pitch or {}).get(sid, 0.0)
        by = (base_yaw or {}).get(sid, 0.0)
        for seg_i in range(1, 7):
            bname = f"chain_{sid}_s{seg_i}"
            kfs = tracks.setdefault(bname, [])
            gain = 0.45 + seg_i * 0.14
            for si in range(samples + 1):
                t = length * (si / samples)
                u = t / length
                ph = u * math.tau * phase_speed - seg_i * 0.62 + row_phase + ci * 0.40
                rx = bp + math.sin(ph) * amp_x * gain
                ry = by + math.cos(ph) * amp_y * gain * side_sgn
                rz = math.sin(ph * 2.0 if loop else ph) * 2.2 * side_sgn
                if loop and si == samples:
                    ph0 = -seg_i * 0.62 + row_phase + ci * 0.40
                    rx = bp + math.sin(ph0) * amp_x * gain
                    ry = by + math.cos(ph0) * amp_y * gain * side_sgn
                    rz = math.sin(ph0 * 2.0) * 2.2 * side_sgn
                kfs.append(_kf_ch("rotation", t, rx, ry, rz, interp))


def _chain_pose(
    tracks: Dict[str, List[dict]],
    t: float,
    poses: Dict[str, Tuple[float, float, float]],
    interp: str = "catmullrom",
):
    for sid in ("ul", "ur", "ll", "lr"):
        if sid not in poses:
            continue
        rx, ry, rz = poses[sid]
        for seg_i in range(1, 7):
            bname = f"chain_{sid}_s{seg_i}"
            f = 0.72 + seg_i * 0.08
            tracks.setdefault(bname, []).append(_kf_ch("rotation", t, rx * f, ry * f, rz, interp))


def _set_pose(tracks: Dict[str, List[dict]], t: float, pose: Dict[str, Tuple[float, float, float]], interp: str = "catmullrom"):
    for bone, (x, y, z) in pose.items():
        if bone.endswith(".pos"):
            tracks.setdefault(bone[:-4], []).append(_kf_ch("position", t, x, y, z, interp))
        else:
            tracks.setdefault(bone, []).append(_kf_ch("rotation", t, x, y, z, interp))


def build_all_27_animations(groups: Dict[str, dict], is_p2: bool) -> List[dict]:
    anims: List[dict] = []

    def add(name: str, length: float, loop: str, tracks: Dict[str, List[dict]]):
        anims.append(_build_anim(name, length, loop, tracks, groups))

    # NOTE on Blockbench right-hand-rule rotations (facing -Z, +X = left, +Y = up):
    # - +X pitch: swings hanging -Y FORWARD (-Z); lifts -Z UP (+Y); tilts +Y BACK (+Z)
    # - -X pitch: swings hanging -Y BACKWARD (+Z); tilts +Y FORWARD (-Z) (hunch forward!)
    # - +Z roll on +X side: swings hanging -Y OUTWARD (+X) -> arm_l raise out = +Z, arm_r = -Z
    # - Jaw open: -X lowers -Z jaw DOWN! Head roar back: +X lifts -Z face UP!

    # 1. spawn (2.50s / 50t, hit 26t)
    tr: Dict[str, List[dict]] = {}
    _set_pose(tr, 0.00, {
        "root.pos": (0, 0, 0), "hips.pos": (0, 3.0, 0), "torso": (-36, 0, 0), "neck": (-18, 0, 0), "h_head": (-14, 0, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, 8), "ear_r": (0, 0, -8),
        "arm_l": (22, 0, 18), "forearm_l": (16, 0, 0), "arm_r": (22, 0, -18), "forearm_r": (16, 0, 0),
        "leg_l": (16, 0, 4), "shin_l": (-18, 0, 0), "leg_r": (16, 0, -4), "shin_r": (-18, 0, 0),
    })
    _set_pose(tr, 0.65, {
        "hips.pos": (0, 3.6, 0), "torso": (-42, 0, 0), "h_head": (-18, 0, 0), "jaw": (-10, 0, 0),
        "ear_l": (0, -8, 12), "ear_r": (0, 8, -12),
        "arm_l": (10, 0, 26), "arm_r": (10, 0, -26),
    })
    _set_pose(tr, 1.30, {  # 26t roar burst hit — roaring straight toward viewer with gaping black maw!
        "hips.pos": (0, 1.2, 0), "torso": (0, 0, 0), "neck": (4, 0, 0), "h_head": (10, 0, 0), "jaw": (-56, 0, 0),
        "ear_l": (-10, -14, -14), "ear_r": (-10, 14, 14),
        "arm_l": (48, 0, 42), "forearm_l": (18, 0, 0), "arm_r": (48, 0, -42), "forearm_r": (18, 0, 0),
        "leg_l": (0, 0, 4), "shin_l": (0, 0, 0), "leg_r": (0, 0, -4), "shin_r": (0, 0, 0),
    })
    _set_pose(tr, 1.90, {
        "hips.pos": (0, 0.6, 0), "torso": (4, 0, 0), "h_head": (10, 0, 0), "jaw": (-24, 0, 0),
        "ear_l": (0, 0, -6), "ear_r": (0, 0, 6),
        "arm_l": (18, 0, 24), "arm_r": (18, 0, -24),
    })
    _set_pose(tr, 2.50, {
        "root.pos": (0, 0, 0), "hips.pos": (0, 0, 0), "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, 0), "ear_r": (0, 0, 0),
        "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0),
        "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0),
    })
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (10, 12, 0), "ur": (10, -12, 0), "ll": (10, 12, 0), "lr": (10, -12, 0)})
        _chain_pose(tr, 1.30, {"ul": (-12, -16, 0), "ur": (-12, 16, 0), "ll": (-6, -18, 0), "lr": (-6, 18, 0)})
        _chain_pose(tr, 2.50, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("spawn", 2.50, "once", tr)

    # 2. idle (2.00s / 40t, loop — subtle heavy breathing, jaw stays CLOSED!)
    tr = {}
    _set_pose(tr, 0.00, {
        "hips.pos": (0, 0, 0), "torso": (-2, 0, 0), "neck": (0, 0, 0), "h_head": (0, 2, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, -2), "ear_r": (0, 0, 2),
        "arm_l": (6, 0, 5), "forearm_l": (8, 0, 0), "hand_l": (6, 0, 0),
        "arm_r": (4, 0, -5), "forearm_r": (8, 0, 0), "hand_r": (6, 0, 0),
    })
    _set_pose(tr, 1.00, {
        "hips.pos": (0, 0.9, 0), "torso": (-6, 0, 0), "neck": (4, 0, 0), "h_head": (5, -3, 0), "jaw": (-3, 0, 0),
        "ear_l": (-4, -6, 6), "ear_r": (-4, 6, -6),
        "arm_l": (12, 0, 9), "forearm_l": (14, 0, 0), "hand_l": (12, 0, 0),
        "arm_r": (10, 0, -9), "forearm_r": (14, 0, 0), "hand_r": (12, 0, 0),
    })
    _set_pose(tr, 2.00, {
        "hips.pos": (0, 0, 0), "torso": (-2, 0, 0), "neck": (0, 0, 0), "h_head": (0, 2, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, -2), "ear_r": (0, 0, 2),
        "arm_l": (6, 0, 5), "forearm_l": (8, 0, 0), "hand_l": (6, 0, 0),
        "arm_r": (4, 0, -5), "forearm_r": (8, 0, 0), "hand_r": (6, 0, 0),
    })
    if is_p2:
        _chain_wave(tr, 2.00, 8, amp_x=4.5, amp_y=4.0, loop=True)
    add("idle", 2.00, "loop", tr)

    # 3. idle_phase2 (2.00s / 40t, loop — sinuous serpent-wave sway, jaw stays CLOSED!)
    tr = {}
    _set_pose(tr, 0.00, {
        "hips.pos": (0, 0, 0), "torso": (-6, 0, 0), "h_head": (4, 3, 0), "jaw": (0, 0, 0),
        "ear_l": (0, -4, 4), "ear_r": (0, 4, -4),
        "arm_l": (10, 0, 10), "forearm_l": (12, 0, 0), "hand_l": (10, 0, 0),
        "arm_r": (10, 0, -10), "forearm_r": (12, 0, 0), "hand_r": (10, 0, 0),
    })
    _set_pose(tr, 1.00, {
        "hips.pos": (0, 1.2, 0), "torso": (-1, 0, 0), "h_head": (8, -3, 0), "jaw": (-4, 0, 0),
        "ear_l": (-6, -8, -6), "ear_r": (-6, 8, 6),
        "arm_l": (18, 0, 14), "forearm_l": (18, 0, 0), "hand_l": (16, 0, 0),
        "arm_r": (18, 0, -14), "forearm_r": (18, 0, 0), "hand_r": (16, 0, 0),
    })
    _set_pose(tr, 2.00, {
        "hips.pos": (0, 0, 0), "torso": (-6, 0, 0), "h_head": (4, 3, 0), "jaw": (0, 0, 0),
        "ear_l": (0, -4, 4), "ear_r": (0, 4, -4),
        "arm_l": (10, 0, 10), "forearm_l": (12, 0, 0), "hand_l": (10, 0, 0),
        "arm_r": (10, 0, -10), "forearm_r": (12, 0, 0), "hand_r": (10, 0, 0),
    })
    if is_p2:
        _chain_wave(tr, 2.00, 10, amp_x=7.5, amp_y=6.5, base_pitch={"ul": -3, "ur": -3, "ll": -2, "lr": -2}, loop=True)
    add("idle_phase2", 2.00, "loop", tr)

    # 4. walk (1.20s / 24t, loop — long athletic Warden stride, closed mouth, ZERO ground sink!)
    tr = {}
    _set_pose(tr, 0.00, {
        "hips.pos": (0, 4.0, 0), "torso": (-6, -8, -3), "h_head": (4, 8, 2), "jaw": (0, 0, 0),
        "leg_l": (22, 0, 0), "shin_l": (-10, 0, 0),
        "leg_r": (-18, 0, 0), "shin_r": (-8, 0, 0),
        "arm_l": (-20, 0, 8), "forearm_l": (14, 0, 0),
        "arm_r": (24, 0, -8), "forearm_r": (20, 0, 0),
    })
    _set_pose(tr, 0.30, {
        "hips.pos": (0, 4.6, 0), "torso": (-8, 0, 0), "h_head": (6, 0, 0), "jaw": (0, 0, 0),
        "leg_l": (2, 0, 0), "shin_l": (-2, 0, 0),
        "leg_r": (0, 0, 0), "shin_r": (-14, 0, 0),
        "arm_l": (0, 0, 10), "forearm_l": (10, 0, 0),
        "arm_r": (0, 0, -10), "forearm_r": (10, 0, 0),
    })
    _set_pose(tr, 0.60, {
        "hips.pos": (0, 4.0, 0), "torso": (-6, 8, 3), "h_head": (4, -8, -2), "jaw": (0, 0, 0),
        "leg_l": (-18, 0, 0), "shin_l": (-8, 0, 0),
        "leg_r": (22, 0, 0), "shin_r": (-10, 0, 0),
        "arm_l": (24, 0, 8), "forearm_l": (20, 0, 0),
        "arm_r": (-20, 0, -8), "forearm_r": (14, 0, 0),
    })
    _set_pose(tr, 0.90, {
        "hips.pos": (0, 4.6, 0), "torso": (-8, 0, 0), "h_head": (6, 0, 0), "jaw": (0, 0, 0),
        "leg_l": (0, 0, 0), "shin_l": (-14, 0, 0),
        "leg_r": (2, 0, 0), "shin_r": (-2, 0, 0),
        "arm_l": (0, 0, 10), "forearm_l": (10, 0, 0),
        "arm_r": (0, 0, -10), "forearm_r": (10, 0, 0),
    })
    _set_pose(tr, 1.20, {
        "hips.pos": (0, 4.0, 0), "torso": (-6, -8, -3), "h_head": (4, 8, 2), "jaw": (0, 0, 0),
        "leg_l": (22, 0, 0), "shin_l": (-10, 0, 0),
        "leg_r": (-18, 0, 0), "shin_r": (-8, 0, 0),
        "arm_l": (-20, 0, 8), "forearm_l": (14, 0, 0),
        "arm_r": (24, 0, -8), "forearm_r": (20, 0, 0),
    })
    if is_p2:
        _chain_wave(tr, 1.20, 8, amp_x=6.5, amp_y=4.5, base_pitch={"ul": -2, "ur": -2, "ll": -2, "lr": -2}, loop=True)
    add("walk", 1.20, "loop", tr)

    # 5. run (0.80s / 16t, loop — hunched predatory bounding charge, jaw closed!)
    tr = {}
    _set_pose(tr, 0.00, {
        "hips.pos": (0, 4.8, 0), "torso": (-18, -10, -4), "neck": (6, 0, 0), "h_head": (12, 10, 2), "jaw": (0, 0, 0),
        "leg_l": (32, 0, 0), "shin_l": (-14, 0, 0),
        "leg_r": (-26, 0, 0), "shin_r": (-10, 0, 0),
        "arm_l": (-32, 0, 12), "forearm_l": (22, 0, 0),
        "arm_r": (40, 0, -12), "forearm_r": (26, 0, 0),
    })
    _set_pose(tr, 0.20, {
        "hips.pos": (0, 6.2, 0), "torso": (-20, 0, 0), "h_head": (14, 0, 0), "jaw": (-4, 0, 0),
        "leg_l": (4, 0, 0), "shin_l": (-6, 0, 0),
        "leg_r": (2, 0, 0), "shin_r": (-18, 0, 0),
        "arm_l": (6, 0, 14), "forearm_l": (16, 0, 0),
        "arm_r": (6, 0, -14), "forearm_r": (16, 0, 0),
    })
    _set_pose(tr, 0.40, {
        "hips.pos": (0, 4.8, 0), "torso": (-18, 10, 4), "neck": (6, 0, 0), "h_head": (12, -10, -2), "jaw": (0, 0, 0),
        "leg_l": (-26, 0, 0), "shin_l": (-10, 0, 0),
        "leg_r": (32, 0, 0), "shin_r": (-14, 0, 0),
        "arm_l": (40, 0, 12), "forearm_l": (26, 0, 0),
        "arm_r": (-32, 0, -12), "forearm_r": (22, 0, 0),
    })
    _set_pose(tr, 0.60, {
        "hips.pos": (0, 6.2, 0), "torso": (-20, 0, 0), "h_head": (14, 0, 0), "jaw": (-4, 0, 0),
        "leg_l": (2, 0, 0), "shin_l": (-18, 0, 0),
        "leg_r": (4, 0, 0), "shin_r": (-6, 0, 0),
        "arm_l": (6, 0, 14), "forearm_l": (16, 0, 0),
        "arm_r": (6, 0, -14), "forearm_r": (16, 0, 0),
    })
    _set_pose(tr, 0.80, {
        "hips.pos": (0, 4.8, 0), "torso": (-18, -10, -4), "neck": (6, 0, 0), "h_head": (12, 10, 2), "jaw": (0, 0, 0),
        "leg_l": (32, 0, 0), "shin_l": (-14, 0, 0),
        "leg_r": (-26, 0, 0), "shin_r": (-10, 0, 0),
        "arm_l": (-32, 0, 12), "forearm_l": (22, 0, 0),
        "arm_r": (40, 0, -12), "forearm_r": (26, 0, 0),
    })
    if is_p2:
        _chain_wave(tr, 0.80, 8, amp_x=7.5, amp_y=5.0, base_pitch={"ul": 4, "ur": 4, "ll": 3, "lr": 3}, loop=True)
    add("run", 0.80, "loop", tr)

    # 6. wide_scratch (1.20s / 24t, hit 12t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0), "arm_l": (0, 0, 0)})
    _set_pose(tr, 0.45, {"torso": (8, -32, 0), "h_head": (6, 22, 0), "jaw": (0, 0, 0), "arm_r": (58, -28, -58), "forearm_r": (24, 0, 0), "arm_l": (-16, 0, 16)})
    _set_pose(tr, 0.60, {"torso": (-16, 40, 0), "h_head": (10, -24, 0), "jaw": (-6, 0, 0), "arm_r": (78, 52, 24), "forearm_r": (16, 0, 0), "arm_l": (-26, 0, 22)})
    _set_pose(tr, 0.85, {"torso": (-12, 32, 0), "h_head": (6, -16, 0), "jaw": (-3, 0, 0), "arm_r": (56, 38, 12), "forearm_r": (10, 0, 0), "arm_l": (-14, 0, 12)})
    _set_pose(tr, 1.20, {"torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0), "arm_l": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.60, {"ul": (-8, 10, 0), "ur": (-4, -14, 0), "ll": (-6, 10, 0), "lr": (-2, -16, 0)})
        _chain_pose(tr, 1.20, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("wide_scratch", 1.20, "once", tr)

    # 7. kick (1.00s / 20t, hit 10t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "jaw": (0, 0, 0)})
    _set_pose(tr, 0.15, {"hips.pos": (0, 5.2, 0)})
    _set_pose(tr, 0.30, {"hips.pos": (0, 5.6, 0), "torso": (-12, -16, 4), "leg_r": (-28, 0, -6), "shin_r": (-34, 0, 0), "arm_l": (22, 0, 18), "arm_r": (-20, 0, -14)})
    _set_pose(tr, 0.50, {"hips.pos": (0, 1.8, 0), "torso": (18, 18, -6), "leg_r": (72, 0, -4), "shin_r": (8, 0, 0), "arm_l": (-26, 0, 26), "arm_r": (18, 0, -24), "jaw": (-6, 0, 0)})
    _set_pose(tr, 0.70, {"hips.pos": (0, 2.4, 0), "torso": (10, 10, -2), "leg_r": (38, 0, -2), "shin_r": (-8, 0, 0), "arm_l": (-10, 0, 12), "arm_r": (8, 0, -12), "jaw": (-2, 0, 0)})
    _set_pose(tr, 1.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "jaw": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.50, {"ul": (-10, -6, 0), "ur": (-14, 10, 0), "ll": (-4, -6, 0), "lr": (-8, 10, 0)})
        _chain_pose(tr, 1.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("kick", 1.00, "once", tr)

    # 8. dig (1.40s / 28t, dive 14-18t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "leg_l": (0, 0, 0), "leg_r": (0, 0, 0)})
    _set_pose(tr, 0.40, {"hips.pos": (0, 3.6, 0), "torso": (12, 0, 0), "h_head": (22, 0, 0), "jaw": (-5, 0, 0), "arm_l": (105, 0, 22), "arm_r": (105, 0, -22), "leg_l": (-10, 0, 0), "leg_r": (-10, 0, 0)})
    _set_pose(tr, 0.70, {"hips.pos": (0, 3.2, 0), "torso": (-36, 0, 0), "h_head": (-20, 0, 0), "jaw": (-2, 0, 0), "arm_l": (56, 0, 18), "forearm_l": (12, 0, 0), "arm_r": (56, 0, -18), "forearm_r": (12, 0, 0), "leg_l": (16, 0, 0), "shin_l": (-16, 0, 0), "leg_r": (16, 0, 0), "shin_r": (-16, 0, 0)})
    _set_pose(tr, 0.90, {"hips.pos": (0, 3.0, 0), "torso": (-44, 0, 0), "h_head": (-24, 0, 0), "jaw": (0, 0, 0), "arm_l": (64, 0, 14), "forearm_l": (18, 0, 0), "arm_r": (64, 0, -14), "forearm_r": (18, 0, 0), "leg_l": (22, 0, 0), "shin_l": (-22, 0, 0), "leg_r": (22, 0, 0), "shin_r": (-22, 0, 0)})
    _set_pose(tr, 1.40, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0), "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.70, {"ul": (-14, -8, 0), "ur": (-14, 8, 0), "ll": (-8, -10, 0), "lr": (-8, 10, 0)})
        _chain_pose(tr, 1.40, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("dig", 1.40, "once", tr)

    # 9. dig_emerge (1.20s / 24t, erupt 10t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 4.8, 0), "torso": (-38, 0, 0), "h_head": (-16, 0, 0), "jaw": (0, 0, 0), "arm_l": (28, 0, 16), "arm_r": (28, 0, -16)})
    _set_pose(tr, 0.30, {"hips.pos": (0, 5.4, 0), "torso": (-46, 0, 0), "h_head": (-22, 0, 0), "jaw": (0, 0, 0), "arm_l": (22, 0, 20), "arm_r": (22, 0, -20)})
    _set_pose(tr, 0.50, {"hips.pos": (0, 6.2, 0), "torso": (20, 0, 0), "h_head": (30, 0, 0), "jaw": (-6, 0, 0), "ear_l": (-10, -12, -12), "ear_r": (-10, 12, 12), "arm_l": (88, 0, 44), "arm_r": (88, 0, -44), "leg_l": (-10, 0, 4), "leg_r": (-10, 0, -4)})
    _set_pose(tr, 0.85, {"hips.pos": (0, 2.2, 0), "torso": (6, 0, 0), "h_head": (12, 0, 0), "jaw": (-2, 0, 0), "ear_l": (0, 0, 0), "ear_r": (0, 0, 0), "arm_l": (36, 0, 24), "arm_r": (36, 0, -24), "leg_l": (0, 0, 2), "leg_r": (0, 0, -2)})
    _set_pose(tr, 1.20, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "leg_l": (0, 0, 0), "leg_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 10, 0), "ur": (0, -10, 0), "ll": (-4, 10, 0), "lr": (-4, -10, 0)})
        _chain_pose(tr, 0.50, {"ul": (-14, -18, 0), "ur": (-14, 18, 0), "ll": (-10, -18, 0), "lr": (-10, 18, 0)})
        _chain_pose(tr, 1.20, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("dig_emerge", 1.20, "once", tr)

    # 10. grab (1.60s / 32t, seize 14t, bite/slam 24t — wide-open bite peak -52 X then snap shut!)
    tr = {}
    _set_pose(tr, 0.00, {"torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.40, {"torso": (8, 0, 0), "h_head": (10, 0, 0), "jaw": (-18, 0, 0), "arm_l": (76, -12, 34), "arm_r": (76, 12, -34)})
    _set_pose(tr, 0.70, {"torso": (-20, 0, 0), "h_head": (-8, 0, 0), "jaw": (-36, 0, 0), "arm_l": (64, 24, -10), "forearm_l": (28, 0, 0), "arm_r": (64, -24, 10), "forearm_r": (28, 0, 0)})
    _set_pose(tr, 1.20, {"torso": (-32, 0, 0), "h_head": (-14, 0, 0), "jaw": (-52, 0, 0), "arm_l": (48, 18, -4), "forearm_l": (16, 0, 0), "arm_r": (48, -18, 4), "forearm_r": (16, 0, 0)})
    _set_pose(tr, 1.35, {"jaw": (0, 0, 0)})
    _set_pose(tr, 1.60, {"torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.70, {"ul": (-8, 10, 0), "ur": (-8, -10, 0), "ll": (-4, 12, 0), "lr": (-4, -12, 0)})
        _chain_pose(tr, 1.60, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("grab", 1.60, "once", tr)

    # 11. scratch_dash (1.30s / 26t, hit 14t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.45, {"hips.pos": (0, 0.8, 2), "torso": (-24, -22, 0), "h_head": (18, 18, 0), "jaw": (-3, 0, 0), "arm_l": (-34, 0, 18), "arm_r": (48, -28, -42)})
    _set_pose(tr, 0.70, {"hips.pos": (0, 1.6, -5), "torso": (-16, 36, 0), "h_head": (12, -24, 0), "jaw": (-6, 0, 0), "arm_l": (-38, 0, 24), "arm_r": (84, 48, 22), "forearm_r": (18, 0, 0)})
    _set_pose(tr, 1.00, {"hips.pos": (0, 0.8, -2), "torso": (-8, 16, 0), "jaw": (-2, 0, 0), "arm_l": (-16, 0, 10), "arm_r": (36, 18, 6), "forearm_r": (6, 0, 0)})
    _set_pose(tr, 1.30, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.70, {"ul": (10, 12, 0), "ur": (10, -12, 0), "ll": (6, 14, 0), "lr": (6, -14, 0)})
        _chain_pose(tr, 1.30, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("scratch_dash", 1.30, "once", tr)

    # 12. slam_sweep (1.50s / 30t, slam 15t, sweep 21t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.45, {"torso": (12, 16, 0), "h_head": (12, -12, 0), "jaw": (-3, 0, 0), "arm_l": (118, 0, 18), "arm_r": (-18, 0, -28)})
    _set_pose(tr, 0.75, {"torso": (-28, -14, 0), "h_head": (-12, 10, 0), "jaw": (-6, 0, 0), "arm_l": (48, 0, 10), "forearm_l": (14, 0, 0), "arm_r": (40, -26, -48)})
    _set_pose(tr, 1.05, {"torso": (-14, 34, 0), "h_head": (8, -22, 0), "jaw": (-4, 0, 0), "arm_l": (-18, 0, 18), "arm_r": (80, 44, 18), "forearm_r": (16, 0, 0)})
    _set_pose(tr, 1.50, {"torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.75, {"ul": (-12, -6, 0), "ur": (-12, 6, 0), "ll": (-6, -10, 0), "lr": (-6, 10, 0)})
        _chain_pose(tr, 1.50, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("slam_sweep", 1.50, "once", tr)

    # 13. table_flip (1.80s / 36t, telegraph 0-16t, asymmetric crouching heave hit 20t)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.80, {
        "hips.pos": (0, 3.6, 0), "torso": (-42, -10, 0), "h_head": (-18, 8, 0), "jaw": (0, 0, 0),
        "arm_l": (52, 0, 14), "forearm_l": (22, 0, 0), "arm_r": (42, 0, -16), "forearm_r": (24, 0, 0),
        "leg_l": (20, 0, 4), "shin_l": (-20, 0, 0), "leg_r": (18, 0, -4), "shin_r": (-18, 0, 0),
    })
    _set_pose(tr, 1.00, {  # 20t asymmetric crouching upward heave (left arm leading higher, head hunched forward!)
        "hips.pos": (0, 2.8, 0), "torso": (-16, 18, -5), "neck": (-6, 0, 0), "h_head": (-10, -12, 0), "jaw": (-18, 0, 0),
        "ear_l": (-10, -10, -14), "ear_r": (-8, 10, 12),
        "arm_l": (96, 14, 34), "forearm_l": (26, 0, 0), "arm_r": (58, -16, -42), "forearm_r": (22, 0, 0),
        "leg_l": (16, 0, 6), "shin_l": (-16, 0, 0), "leg_r": (-10, 0, -6), "shin_r": (-10, 0, 0),
    })
    _set_pose(tr, 1.35, {
        "hips.pos": (0, 1.6, 0), "torso": (-6, 8, -2), "neck": (0, 0, 0), "h_head": (-2, -4, 0), "jaw": (-6, 0, 0),
        "ear_l": (0, 0, 0), "ear_r": (0, 0, 0),
        "arm_l": (64, 8, 22), "forearm_l": (14, 0, 0), "arm_r": (38, -8, -26), "forearm_r": (12, 0, 0),
    })
    _set_pose(tr, 1.80, {
        "hips.pos": (0, 0, 0), "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0),
        "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0),
        "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0),
    })
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.80, {"ul": (8, 10, 0), "ur": (8, -10, 0), "ll": (10, -10, 0), "lr": (10, 10, 0)})
        _chain_pose(tr, 1.00, {"ul": (-18, -12, 0), "ur": (-10, 14, 0), "ll": (-10, -16, 0), "lr": (-6, 18, 0)})
        _chain_pose(tr, 1.80, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("table_flip", 1.80, "once", tr)

    # 14. echo_howl (1.80s / 36t, charge 0-16t, beam hit 18t — roaring sonic scream peak -56 X!)
    tr = {}
    _set_pose(tr, 0.00, {"torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.80, {"torso": (-24, 0, 0), "neck": (-16, 0, 0), "h_head": (-18, 0, 0), "jaw": (0, 0, 0), "ear_l": (8, 10, 14), "ear_r": (8, -10, -14), "arm_l": (36, 20, -12), "arm_r": (36, -20, 12)})
    _set_pose(tr, 0.90, {"torso": (2, 0, 0), "neck": (4, 0, 0), "h_head": (10, 0, 0), "jaw": (-56, 0, 0), "ear_l": (-16, -18, -18), "ear_r": (-16, 18, 18), "arm_l": (16, -18, 44), "arm_r": (16, 18, -44)})
    _set_pose(tr, 1.35, {"torso": (0, 0, 0), "neck": (2, 0, 0), "h_head": (8, 0, 0), "jaw": (-48, 0, 0), "ear_l": (-10, -12, -12), "ear_r": (-10, 12, 12), "arm_l": (12, -14, 38), "arm_r": (12, 14, -38)})
    _set_pose(tr, 1.80, {"torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "ear_l": (0, 0, 0), "ear_r": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.80, {"ul": (6, 14, 0), "ur": (6, -14, 0), "ll": (6, 14, 0), "lr": (6, -14, 0)})
        _chain_pose(tr, 0.90, {"ul": (-10, -18, 0), "ur": (-10, 18, 0), "ll": (-6, -22, 0), "lr": (-6, 22, 0)})
        _chain_pose(tr, 1.80, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("echo_howl", 1.80, "once", tr)

    # 15. spin_slash (1.20s / 24t, windup 0-8t, 360° hit 10t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"root": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.40, {"root": (0, -28, 0), "torso": (-12, -16, 0), "jaw": (-3, 0, 0), "arm_l": (64, -22, 42), "arm_r": (64, -22, -48)})
    _set_pose(tr, 0.50, {"root": (0, 90, 0), "torso": (-14, 18, 0), "jaw": (-6, 0, 0), "arm_l": (84, 10, 62), "arm_r": (84, -10, -62)})
    _set_pose(tr, 0.70, {"root": (0, 220, 0), "torso": (-12, 16, 0), "jaw": (-5, 0, 0), "arm_l": (80, 10, 60), "arm_r": (80, -10, -60)})
    _set_pose(tr, 0.90, {"root": (0, 340, 0), "torso": (-6, 8, 0), "jaw": (-2, 0, 0), "arm_l": (40, 0, 34), "arm_r": (40, 0, -34)})
    _set_pose(tr, 1.20, {"root": (0, 360, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.50, {"ul": (6, -20, 0), "ur": (6, 20, 0), "ll": (8, -22, 0), "lr": (8, 22, 0)})
        _chain_pose(tr, 1.20, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("spin_slash", 1.20, "once", tr)

    # 16. dig_combo (2.00s / 40t, hits 16t & 28t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.45, {"hips.pos": (0, 3.6, 0), "torso": (-36, 0, 0), "jaw": (0, 0, 0), "arm_l": (46, 0, 14), "arm_r": (46, 0, -14)})
    _set_pose(tr, 0.80, {"hips.pos": (0, 3.0, 0), "torso": (12, 26, 0), "jaw": (-5, 0, 0), "arm_l": (110, 18, 24), "arm_r": (-16, 0, -24)})
    _set_pose(tr, 1.15, {"hips.pos": (0, 1.8, 0), "torso": (-14, -22, 0), "jaw": (-2, 0, 0), "arm_l": (22, 0, 12), "arm_r": (46, -24, -46)})
    _set_pose(tr, 1.40, {"hips.pos": (0, 2.2, 0), "torso": (-12, 34, 0), "jaw": (-6, 0, 0), "arm_l": (-18, 0, 20), "arm_r": (88, 46, 20)})
    _set_pose(tr, 2.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_wave(tr, 2.00, 8, amp_x=7.0, amp_y=8.0, base_pitch={"ul": -3, "ur": -3, "ll": -4, "lr": -4}, loop=False)
    add("dig_combo", 2.00, "once", tr)

    # 17. double_slash (1.40s / 28t, hits 10t & 18t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.30, {"torso": (6, -26, 0), "jaw": (0, 0, 0), "arm_r": (68, -24, -48), "arm_l": (-12, 0, 16)})
    _set_pose(tr, 0.50, {"torso": (-14, 34, 0), "jaw": (-5, 0, 0), "arm_r": (74, 44, 24), "arm_l": (48, 22, 38)})
    _set_pose(tr, 0.70, {"torso": (4, 28, 0), "jaw": (-2, 0, 0), "arm_r": (-16, 0, -24), "arm_l": (70, 22, 52)})
    _set_pose(tr, 0.90, {"torso": (-14, -36, 0), "jaw": (-6, 0, 0), "arm_r": (-20, 0, -18), "arm_l": (76, -44, -22)})
    _set_pose(tr, 1.40, {"torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.50, {"ul": (-6, 12, 0), "ur": (-4, -12, 0), "ll": (-4, 12, 0), "lr": (-2, -14, 0)})
        _chain_pose(tr, 0.90, {"ul": (-4, -12, 0), "ur": (-6, 12, 0), "ll": (-2, -14, 0), "lr": (-4, 12, 0)})
        _chain_pose(tr, 1.40, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("double_slash", 1.40, "once", tr)

    # 18. double_slam_smash (1.80s / 36t, hits 14t & 24t — closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.45, {"hips.pos": (0, 1.8, 0), "torso": (12, -14, 0), "jaw": (0, 0, 0), "arm_r": (118, 0, -18), "arm_l": (-10, 0, 12)})
    _set_pose(tr, 0.70, {"hips.pos": (0, 2.2, 0), "torso": (-28, 12, 0), "jaw": (-5, 0, 0), "arm_r": (48, 0, -10), "arm_l": (96, 0, 22)})
    _set_pose(tr, 0.95, {"hips.pos": (0, 3.0, 0), "torso": (16, 0, 0), "jaw": (-2, 0, 0), "arm_l": (124, 0, 18), "arm_r": (124, 0, -18)})
    _set_pose(tr, 1.20, {"hips.pos": (0, 3.6, 0), "torso": (-36, 0, 0), "jaw": (-6, 0, 0), "arm_l": (48, 0, 14), "arm_r": (48, 0, -14)})
    _set_pose(tr, 1.80, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 1.20, {"ul": (-14, -10, 0), "ur": (-14, 10, 0), "ll": (-10, -14, 0), "lr": (-10, 14, 0)})
        _chain_pose(tr, 1.80, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("double_slam_smash", 1.80, "once", tr)

    # 19. slam_bite (1.40s / 28t, hit 15t — wide-open chomp peak -54 X then snap shut!)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.45, {"hips.pos": (0, 2.2, 0), "torso": (16, 0, 0), "h_head": (18, 0, 0), "jaw": (-36, 0, 0), "ear_l": (-10, -10, -10), "ear_r": (-10, 10, 10), "arm_l": (94, 0, 26), "arm_r": (94, 0, -26)})
    _set_pose(tr, 0.75, {"hips.pos": (0, 2.0, -3), "torso": (-34, 0, 0), "h_head": (-10, 0, 0), "jaw": (-54, 0, 0), "ear_l": (6, 8, 8), "ear_r": (6, -8, -8), "arm_l": (52, 0, 18), "arm_r": (52, 0, -18)})
    _set_pose(tr, 0.90, {"jaw": (0, 0, 0)})
    _set_pose(tr, 1.05, {"hips.pos": (0, 1.0, -1), "torso": (-16, 0, 0), "h_head": (-6, 0, 0), "jaw": (0, 0, 0), "ear_l": (0, 0, 0), "ear_r": (0, 0, 0), "arm_l": (22, 0, 10), "arm_r": (22, 0, -10)})
    _set_pose(tr, 1.40, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.75, {"ul": (-12, 10, 0), "ur": (-12, -10, 0), "ll": (-8, 12, 0), "lr": (-8, -12, 0)})
        _chain_pose(tr, 1.40, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("slam_bite", 1.40, "once", tr)

    # 20. slam_bite_combo (2.20s / 44t, whips 12t & 22t, bite 32t — wide-open bite peak -54 X then snap shut!)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.60, {"hips.pos": (0, 2.0, 0), "torso": (-18, -14, 0), "jaw": (0, 0, 0), "arm_l": (40, 0, 26), "arm_r": (20, 0, -24)})
    _set_pose(tr, 1.10, {"hips.pos": (0, 2.0, 0), "torso": (-18, 14, 0), "jaw": (0, 0, 0), "arm_l": (20, 0, 24), "arm_r": (40, 0, -26)})
    _set_pose(tr, 1.40, {"hips.pos": (0, 2.4, 0), "torso": (14, 0, 0), "h_head": (20, 0, 0), "jaw": (-34, 0, 0), "arm_l": (88, 0, 30), "arm_r": (88, 0, -30)})
    _set_pose(tr, 1.60, {"hips.pos": (0, 2.0, -4), "torso": (-32, 0, 0), "h_head": (-10, 0, 0), "jaw": (-54, 0, 0), "arm_l": (50, 0, 18), "arm_r": (50, 0, -18)})
    _set_pose(tr, 1.75, {"jaw": (0, 0, 0)})
    _set_pose(tr, 2.20, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.60, {"ul": (10, 12, 0), "ur": (10, -12, 0), "ll": (-10, -10, 0), "lr": (-10, 10, 0)})
        _chain_pose(tr, 1.10, {"ul": (-12, -10, 0), "ur": (-12, 10, 0), "ll": (4, 16, 0), "lr": (4, -16, 0)})
        _chain_pose(tr, 1.60, {"ul": (-10, 12, 0), "ur": (-10, -12, 0), "ll": (-6, 12, 0), "lr": (-6, -12, 0)})
        _chain_pose(tr, 2.20, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("slam_bite_combo", 2.20, "once", tr)

    # 21. slam_dash (2.20s / 44t, grounded crouch windup 14t, soaring leap 23t, dive slam 30t)
    tr = {}
    _set_pose(tr, 0.00, {"root.pos": (0, 0, 0), "hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "leg_l": (0, 0, 0), "leg_r": (0, 0, 0)})
    _set_pose(tr, 0.30, {"root.pos": (0, 0, 0), "hips.pos": (0, 2.2, 0), "torso": (-18, 0, 0), "jaw": (0, 0, 0), "leg_l": (12, 0, 2), "shin_l": (-12, 0, 0), "leg_r": (12, 0, -2), "shin_r": (-12, 0, 0), "arm_l": (-14, 0, 32), "arm_r": (-14, 0, -32)})
    _set_pose(tr, 0.70, {  # 14t grounded crouch windup — feet braced solidly at Y=0, arms flared wide away from head!
        "root.pos": (0, 0.0, 0), "hips.pos": (0, 1.8, 0), "torso": (-28, 0, 0), "neck": (6, 0, 0), "h_head": (18, 0, 0), "jaw": (-12, 0, 0),
        "arm_l": (-18, 0, 58), "forearm_l": (24, 0, 0), "arm_r": (-18, 0, -58), "forearm_r": (24, 0, 0),
        "leg_l": (18, 0, 4), "shin_l": (-18, 0, 0), "leg_r": (18, 0, -4), "shin_r": (-18, 0, 0),
    })
    _set_pose(tr, 1.15, {  # 23t soaring leap!
        "root.pos": (0, 18.0, 0), "hips.pos": (0, 0, 0), "torso": (-12, 0, 0), "h_head": (10, 0, 0), "jaw": (-24, 0, 0),
        "arm_l": (88, 0, 48), "forearm_l": (14, 0, 0), "arm_r": (88, 0, -48), "forearm_r": (14, 0, 0),
        "leg_l": (-14, 0, 6), "shin_l": (-22, 0, 0), "leg_r": (-14, 0, -6), "shin_r": (-22, 0, 0),
    })
    _set_pose(tr, 1.50, {  # 30t colossal dive slam landing cleanly at Y >= 0!
        "root.pos": (0, 0.6, 0), "hips.pos": (0, 3.0, 0), "torso": (-38, 0, 0), "h_head": (-14, 0, 0), "jaw": (-16, 0, 0),
        "arm_l": (48, 0, 22), "forearm_l": (16, 0, 0), "arm_r": (48, 0, -22), "forearm_r": (16, 0, 0),
        "leg_l": (18, 0, 4), "shin_l": (-18, 0, 0), "leg_r": (18, 0, -4), "shin_r": (-18, 0, 0),
    })
    _set_pose(tr, 2.20, {
        "root.pos": (0, 0, 0), "hips.pos": (0, 0, 0), "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0),
        "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0),
        "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0),
    })
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.70, {"ul": (12, -16, 0), "ur": (12, 16, 0), "ll": (8, -20, 0), "lr": (8, 20, 0)})
        _chain_pose(tr, 1.50, {"ul": (-16, -14, 0), "ur": (-16, 14, 0), "ll": (-10, -18, 0), "lr": (-10, 18, 0)})
        _chain_pose(tr, 2.20, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("slam_dash", 2.20, "once", tr)

    # 22. serious_table_flip (2.60s / 52t, windup 18t, towering lift 25t, violent roaring forward slam 32t!)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.90, {  # 18t wide coiled telegraph!
        "hips.pos": (0, 3.8, 0), "torso": (-32, 0, 0), "h_head": (-12, 0, 0), "jaw": (0, 0, 0),
        "arm_l": (46, 0, 26), "arm_r": (46, 0, -26), "leg_l": (16, 0, 4), "shin_l": (-16, 0, 0), "leg_r": (16, 0, -4), "shin_r": (-16, 0, 0),
    })
    _set_pose(tr, 1.25, {  # 25t towering overhead heave before the slam
        "hips.pos": (0, 1.4, 0), "torso": (16, 0, 0), "h_head": (18, 0, 0), "jaw": (-32, 0, 0),
        "arm_l": (116, 0, 38), "arm_r": (116, 0, -38), "leg_l": (-6, 0, 4), "shin_l": (0, 0, 0), "leg_r": (-6, 0, -4), "shin_r": (0, 0, 0),
    })
    _set_pose(tr, 1.60, {  # 32t VIOLENT forward ground slam + roaring wide-open jaw (-54°)!
        "hips.pos": (0, 4.0, -2), "torso": (-36, 0, 0), "neck": (8, 0, 0), "h_head": (18, 0, 0), "jaw": (-54, 0, 0),
        "ear_l": (-16, -16, -16), "ear_r": (-16, 16, 16),
        "arm_l": (52, 16, 22), "forearm_l": (18, 0, 0), "arm_r": (52, -16, -22), "forearm_r": (18, 0, 0),
        "leg_l": (20, 0, 6), "shin_l": (-20, 0, 0), "leg_r": (20, 0, -6), "shin_r": (-20, 0, 0),
    })
    _set_pose(tr, 2.05, {
        "hips.pos": (0, 2.0, -1), "torso": (-16, 0, 0), "neck": (2, 0, 0), "h_head": (8, 0, 0), "jaw": (-22, 0, 0),
        "ear_l": (-6, -6, -6), "ear_r": (-6, 6, 6),
        "arm_l": (24, 6, 14), "forearm_l": (8, 0, 0), "arm_r": (24, -6, -14), "forearm_r": (8, 0, 0),
    })
    _set_pose(tr, 2.60, {
        "hips.pos": (0, 0, 0), "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, 0), "ear_r": (0, 0, 0),
        "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0),
        "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0),
    })
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.90, {"ul": (6, -14, 0), "ur": (6, 14, 0), "ll": (2, -18, 0), "lr": (2, 18, 0)})
        _chain_pose(tr, 1.60, {"ul": (-18, -14, 0), "ur": (-18, 14, 0), "ll": (-10, -20, 0), "lr": (-10, 20, 0)})
        _chain_pose(tr, 2.60, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("serious_table_flip", 2.60, "once", tr)

    # 23. roar_of_the_deep (2.40s / 48t, shockwave 22t — wide-open roar peak -56 X!)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.75, {"hips.pos": (0, 1.8, 0), "torso": (-26, 0, 0), "h_head": (-18, 0, 0), "jaw": (0, 0, 0), "ear_l": (8, 8, 12), "ear_r": (8, -8, -12), "arm_l": (42, 22, -14), "arm_r": (42, -22, 14)})
    _set_pose(tr, 1.10, {"hips.pos": (0, 2.6, 0), "torso": (2, 0, 0), "neck": (4, 0, 0), "h_head": (12, 0, 0), "jaw": (-56, 0, 0), "ear_l": (-18, -18, -16), "ear_r": (-18, 18, 16), "arm_l": (28, -22, 56), "arm_r": (28, 22, -56)})
    _set_pose(tr, 1.75, {"hips.pos": (0, 1.6, 0), "torso": (0, 0, 0), "neck": (2, 0, 0), "h_head": (8, 0, 0), "jaw": (-44, 0, 0), "ear_l": (-10, -10, -10), "ear_r": (-10, 10, 10), "arm_l": (20, -16, 46), "arm_r": (20, 16, -46)})
    _set_pose(tr, 2.40, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "ear_l": (0, 0, 0), "ear_r": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 1.10, {"ul": (-12, -18, 0), "ur": (-12, 18, 0), "ll": (-4, -22, 0), "lr": (-4, 22, 0)})
        _chain_pose(tr, 2.40, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("roar_of_the_deep", 2.40, "once", tr)

    # 24. phase2_transition (2.50s / 50t, chain burst 20t, halo shockwave 26t — awakening roar -56 X!)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.65, {"hips.pos": (0, 2.6, 0), "torso": (-32, 0, 0), "h_head": (-16, 0, 0), "jaw": (-10, 0, 0), "ear_l": (8, 8, 12), "ear_r": (8, -8, -12), "arm_l": (38, 18, -12), "arm_r": (38, -18, 12)})
    _set_pose(tr, 1.00, {  # 20t burst!
        "hips.pos": (0, 3.0, 0), "torso": (0, 0, 0), "neck": (4, 0, 0), "h_head": (10, 0, 0), "jaw": (-56, 0, 0),
        "ear_l": (-12, -12, -12), "ear_r": (-12, 12, 12),
        "arm_l": (34, -18, 52), "arm_r": (34, 18, -52),
    })
    _set_pose(tr, 1.30, {  # 26t dramatic halo shockwave!
        "hips.pos": (0, 3.6, 0), "torso": (0, 0, 0), "neck": (4, 0, 0), "h_head": (10, 0, 0), "jaw": (-56, 0, 0),
        "ear_l": (-18, -18, -16), "ear_r": (-18, 18, 16),
        "arm_l": (48, -22, 62), "arm_r": (48, 22, -62),
    })
    _set_pose(tr, 2.00, {"jaw": (-16, 0, 0)})
    _set_pose(tr, 2.50, {
        "hips.pos": (0, 0, 0), "torso": (-4, 0, 0), "neck": (0, 0, 0), "h_head": (4, 0, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, 0), "ear_r": (0, 0, 0),
        "arm_l": (10, 0, 12), "arm_r": (10, 0, -12),
    })
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 8, 0), "ur": (0, -8, 0), "ll": (0, -8, 0), "lr": (0, 8, 0)})
        _chain_pose(tr, 1.00, {"ul": (-12, -16, 0), "ur": (-12, 16, 0), "ll": (-6, -18, 0), "lr": (-6, 18, 0)})
        _chain_pose(tr, 1.30, {"ul": (-14, -18, -10), "ur": (-14, 18, 10), "ll": (-8, -22, -8), "lr": (-8, 22, 8)})
        _chain_pose(tr, 2.50, {"ul": (-4, 0, 0), "ur": (-4, 0, 0), "ll": (-2, 0, 0), "lr": (-2, 0, 0)})
    add("phase2_transition", 2.50, "once", tr)

    # 25. stagger (1.20s / 24t — knee drop posture break, closed mouth)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "leg_l": (0, 0, 0), "leg_r": (0, 0, 0)})
    _set_pose(tr, 0.20, {"hips.pos": (0, 3.8, 0)})
    _set_pose(tr, 0.35, {"hips.pos": (0, 4.4, 0), "torso": (-28, 8, -4), "h_head": (-22, 6, 0), "jaw": (-4, 0, 0), "arm_l": (22, 0, 18), "arm_r": (16, 0, -18), "leg_l": (16, 0, 0), "shin_l": (-16, 0, 0), "leg_r": (-12, 0, 0), "shin_r": (-14, 0, 0)})
    _set_pose(tr, 0.80, {"hips.pos": (0, 5.0, 0), "torso": (-32, -6, 4), "h_head": (-24, -6, 0), "jaw": (-6, 0, 0), "arm_l": (28, 0, 16), "arm_r": (20, 0, -16)})
    _set_pose(tr, 1.20, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0), "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.55, {"ul": (4, 6, 0), "ur": (4, -6, 0), "ll": (0, 6, 0), "lr": (0, -6, 0)})
        _chain_pose(tr, 1.20, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
    add("stagger", 1.20, "once", tr)

    # 26. overload_enrage (2.00s / 40t, crimson surge 24t — wide-open roar peak -56 X!)
    tr = {}
    _set_pose(tr, 0.00, {"hips.pos": (0, 0, 0), "torso": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0), "arm_l": (0, 0, 0), "arm_r": (0, 0, 0)})
    _set_pose(tr, 0.55, {"hips.pos": (0, 3.6, 0), "torso": (-26, 6, 0), "h_head": (-14, -6, 0), "jaw": (-6, 0, 0), "arm_l": (28, 12, 16), "arm_r": (28, -12, -16)})
    _set_pose(tr, 0.90, {"hips.pos": (0, 5.2, 0), "torso": (-32, -8, 0), "h_head": (-18, 8, 0), "jaw": (-12, 0, 0), "arm_l": (36, 16, 20), "arm_r": (36, -16, -20)})
    _set_pose(tr, 1.20, {"hips.pos": (0, 3.4, 0), "torso": (2, 0, 0), "neck": (4, 0, 0), "h_head": (10, 0, 0), "jaw": (-56, 0, 0), "ear_l": (-16, -16, -16), "ear_r": (-16, 16, 16), "arm_l": (56, -18, 60), "arm_r": (56, 18, -60)})
    _set_pose(tr, 2.00, {"hips.pos": (0, 0, 0), "torso": (-6, 0, 0), "neck": (0, 0, 0), "h_head": (4, 0, 0), "jaw": (0, 0, 0), "ear_l": (0, 0, 0), "ear_r": (0, 0, 0), "arm_l": (14, 0, 18), "arm_r": (14, 0, -18)})
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 0.90, {"ul": (2, 10, 0), "ur": (2, -10, 0), "ll": (0, 12, 0), "lr": (0, -12, 0)})
        _chain_pose(tr, 1.20, {"ul": (-14, -20, 0), "ur": (-14, 20, 0), "ll": (-8, -24, 0), "lr": (-8, 24, 0)})
        _chain_pose(tr, 2.00, {"ul": (-4, -6, 0), "ur": (-4, 6, 0), "ll": (-2, -8, 0), "lr": (-2, 8, 0)})
    add("overload_enrage", 2.00, "once", tr)

    # 27. death (3.20s / 64t, chest-clutch buckling recoil 24t, rift implode 44t, prone collapse + flat draped chains 64t!)
    tr = {}
    _set_pose(tr, 0.00, {
        "root": (0, 0, 0), "root.pos": (0, 0, 0), "hips.pos": (0, 0, 0),
        "torso": (0, 0, 0), "neck": (0, 0, 0), "h_head": (0, 0, 0), "jaw": (0, 0, 0),
        "ear_l": (0, 0, 0), "ear_r": (0, 0, 0),
        "arm_l": (0, 0, 0), "forearm_l": (0, 0, 0), "arm_r": (0, 0, 0), "forearm_r": (0, 0, 0),
        "leg_l": (0, 0, 0), "shin_l": (0, 0, 0), "leg_r": (0, 0, 0), "shin_r": (0, 0, 0),
    })
    _set_pose(tr, 0.50, {
        "root": (2, 0, 0), "root.pos": (0, 1.0, 0), "hips.pos": (0, 2.4, 0),
        "torso": (-12, 8, -4), "h_head": (10, -6, 0), "jaw": (-22, 0, 0),
        "arm_l": (28, 22, -16), "forearm_l": (24, 0, 0), "arm_r": (20, -18, 18), "forearm_r": (22, 0, 0),
        "leg_l": (12, 0, 4), "shin_l": (-14, 0, 0), "leg_r": (8, 0, -4), "shin_r": (-10, 0, 0),
    })
    _set_pose(tr, 1.20, {  # 24t staggered chest-clutch / buckling knees recoil + roaring death wail (-44°)!
        "root": (0, 0, 0), "root.pos": (0, 0.0, 0), "hips.pos": (0, 4.2, 0),
        "torso": (-20, -10, 6), "neck": (4, 0, 0), "h_head": (18, 8, -4), "jaw": (-44, 0, 0),
        "ear_l": (-14, -10, -14), "ear_r": (-14, 10, 14),
        "arm_l": (36, 30, -24), "forearm_l": (30, 0, 0), "arm_r": (28, -26, 20), "forearm_r": (26, 0, 0),
        "leg_l": (22, 0, 6), "shin_l": (-24, 0, 0), "leg_r": (16, 0, -8), "shin_r": (-20, 0, 0),
    })
    _set_pose(tr, 2.20, {  # 44t rift implode sinking low to knees
        "root": (-20, 0, 0), "root.pos": (0, 12.5, 0), "hips.pos": (0, 0, 0),
        "torso": (-22, 0, 0), "h_head": (-14, 0, 0), "jaw": (-16, 0, 0),
        "arm_l": (24, 22, -16), "forearm_l": (18, 0, 0), "arm_r": (24, -22, 16), "forearm_r": (18, 0, 0),
        "leg_l": (12, 0, 4), "shin_l": (-14, 0, 0), "leg_r": (12, 0, -4), "shin_r": (-14, 0, 0),
    })
    _set_pose(tr, 3.20, {  # 64t prone collapse flat on ground, ZERO ground_sink!
        "root": (-82, 0, 0), "root.pos": (0, 26.0, 0), "hips.pos": (0, 0, 0),
        "torso": (4, 0, 0), "neck": (6, 0, 0), "h_head": (18, 0, 0), "jaw": (-8, 0, 0),
        "ear_l": (10, 8, 12), "ear_r": (10, -8, -12),
        "arm_l": (-6, 0, 56), "forearm_l": (-8, 0, 0), "arm_r": (-6, 0, -56), "forearm_r": (-8, 0, 0),
        "leg_l": (4, 0, 8), "shin_l": (4, 0, 0), "leg_r": (4, 0, -8), "shin_r": (4, 0, 0),
    })
    if is_p2:
        _chain_pose(tr, 0.00, {"ul": (0, 0, 0), "ur": (0, 0, 0), "ll": (0, 0, 0), "lr": (0, 0, 0)})
        _chain_pose(tr, 1.20, {"ul": (8, -10, 0), "ur": (8, 10, 0), "ll": (10, -14, 0), "lr": (10, 14, 0)})
        # Explicitly relax/drape all 4 chains outward & flat down toward ground (no rigid floating cage!)
        for sid, sgn in (("ul", 1.0), ("ur", -1.0), ("ll", 1.0), ("lr", -1.0)):
            is_u = sid.startswith("u")
            for seg_i in range(1, 7):
                bn = f"chain_{sid}_s{seg_i}"
                tr.setdefault(bn, []).append(_kf_ch(
                    "rotation", 2.20,
                    (14.0 if seg_i <= 2 else 6.0),
                    -8.0 * sgn * (0.6 if is_u else 0.8),
                    (-18.0 if seg_i == 1 else -4.0) * sgn,
                ))
                tr.setdefault(bn, []).append(_kf_ch(
                    "rotation", 3.20,
                    (22.0 if seg_i == 1 else (12.0 if seg_i == 2 else 2.0)) if is_u else (18.0 if seg_i == 1 else (8.0 if seg_i == 2 else 1.0)),
                    -10.0 * sgn if seg_i == 1 else -3.0 * sgn,
                    (-58.0 if seg_i == 1 else (-14.0 if seg_i == 2 else 0.0)) * sgn if is_u else (-44.0 if seg_i == 1 else (-10.0 if seg_i == 2 else 0.0)) * sgn,
                ))
    add("death", 3.20, "hold", tr)

    return anims


# ---------------------------------------------------------------------------
# Serialize .bbmodel 5.0 (nested outliner + top-level groups)
# ---------------------------------------------------------------------------
def _strip_internal(node: dict) -> dict:
    clean = {k: v for k, v in node.items() if not k.startswith("_")}
    clean["children"] = [(_strip_internal(c) if isinstance(c, dict) else c) for c in node["children"]]
    return clean


def _collect_group_defs(node: dict, out: List[dict]):
    if isinstance(node, dict):
        out.append({k: v for k, v in node.items() if k != "children" and not k.startswith("_")})
        for c in node.get("children", []):
            _collect_group_defs(c, out)


def pack_textures_and_save(mb: ModelBuilder, variant: str) -> Tuple[Image.Image, Image.Image, dict]:
    alb_img, emi_img, stats = mb.pack_textures()
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    alb_img.save(MODELS_DIR / f"{variant}.png")
    emi_img.save(MODELS_DIR / f"{variant}_e.png")
    return alb_img, emi_img, stats


def save_variant(variant: str) -> dict:
    mb = build_geometry(variant)
    alb_img, _emi_img, tex_stats = pack_textures_and_save(mb, variant)
    anims = build_all_27_animations(mb.groups, mb.is_p2)

    buf = io.BytesIO()
    alb_img.save(buf, format="PNG")
    b64 = base64.b64encode(buf.getvalue()).decode("ascii")

    outliner = [_strip_internal(mb.groups["root"])]
    group_defs: List[dict] = []
    for n in outliner:
        _collect_group_defs(n, group_defs)

    bb = {
        "meta": {
            "format_version": "5.0",
            "model_format": "free",
            "box_uv": False,
        },
        "name": variant,
        "model_identifier": variant,
        "visible_box": [3.5, 5.2, 0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": ATLAS_SIZE, "height": ATLAS_SIZE},
        "elements": mb.elements,
        "groups": group_defs,
        "outliner": outliner,
        "textures": [
            {
                "path": f"{variant}.png",
                "name": f"{variant}.png",
                "folder": "",
                "namespace": "",
                "id": "0",
                "width": ATLAS_SIZE,
                "height": ATLAS_SIZE,
                "uv_width": ATLAS_SIZE,
                "uv_height": ATLAS_SIZE,
                "particle": False,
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
                "uuid": _det_uuid(f"tex.{variant}"),
                "source": f"data:image/png;base64,{b64}",
            }
        ],
        "animations": anims,
    }

    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    out_bb = MODELS_DIR / f"{variant}.bbmodel"
    out_bb.write_text(json.dumps(bb, indent=2), encoding="utf-8")
    return {
        "variant": variant,
        "cubes": len(mb.elements),
        "bones": len(mb.group_order),
        "animations": len(anims),
        "texture": tex_stats,
        "bbmodel": str(out_bb),
    }


def main():
    for v in ("sculk_terror", "sculk_terror_p2", "sculk_terror_overload"):
        summary = save_variant(v)
        print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
