#!/usr/bin/env python3
"""build_orbs_and_icons.py — Group 1: Carved Hollow-Lattice Relic Orbs & 7 Pixel-Art Skill Icons.

Clean-room original designs matching the Shadowmancer Charcoal Slate + Spectral Seafoam-Cyan
aesthetic (zero handles, zero protruding equatorial rings, zero floating bars, zero purple neon
on Normal Orb).

Outputs:
  - packs/shadowmancer/models/orb_of_shadowmancer.bbmodel (+ .png / _e.png)
  - packs/shadowmancer/models/shiny_orb_of_shadowmancer.bbmodel (+ .png / _e.png)
  - 7x 32x32 RGBA pixel-art skill icons in BOTH:
      packs/shadowmancer/resourcepack/assets/shadowmancer/textures/item/icons/
      packs/shadowmancer/ItemsAdder/contents/shadowmancer/resourcepack/assets/shadowmancer/textures/item/icons/
  - packs/shadowmancer/renders_v2/skill_icons_sheet_v2.png (5x NEAREST + 1x native badge + labels)
"""
from __future__ import annotations

import shutil
import sys
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFont

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from shadowmancer_kit import (
    IA_RP_NS,
    PACK_DIR,
    RP_NS,
    Model5,
    PixelAtlas,
    hex_rgba,
)

# ---------------------------------------------------------------------------
# 1. Carved Hollow-Lattice Relic Orbs (java_block, weapon_hd, 256x256, ppu=4)
# ---------------------------------------------------------------------------
ORB_DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2.8, 1.8], "scale": [0.42, 0.42, 0.42]},
    "thirdperson_lefthand": {"rotation": [0, -45, 0], "translation": [0, 2.8, 1.8], "scale": [0.42, 0.42, 0.42]},
    "firstperson_righthand": {"rotation": [18, 35, 0], "translation": [-2.2, 4.4, 0.2], "scale": [0.46, 0.46, 0.46]},
    "firstperson_lefthand": {"rotation": [18, -35, 0], "translation": [2.2, 4.4, 0.2], "scale": [0.46, 0.46, 0.46]},
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.95, 0.95, 0.95]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3.0, 0], "scale": [0.48, 0.48, 0.48]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 14.0, 0], "scale": [0.65, 0.65, 0.65]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.82, 0.82, 0.82]},
}


def _shiny_core_panel(atlas: PixelAtlas, w: int, h: int) -> List[int]:
    """Rich cyan-amethyst glowing core panel (thin royal-violet edge -> vivid seafoam-cyan heart)."""
    arr = np.zeros((h, w, 4), dtype=np.uint8)
    em = np.zeros((h, w), dtype=bool)
    rim_violet = hex_rgba("#7B3DAD")[:3]
    rim_orchid = hex_rgba("#9B51E0")[:3]
    mid_teal = hex_rgba("#2B7F87")[:3]
    bright_cyan = hex_rgba("#4EB8B5")[:3]
    core_aqua = hex_rgba("#86E2DC")[:3]
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            if edge == 0:
                c = rim_violet if (x + y) % 3 != 0 else rim_orchid
            elif edge == 1 and w >= 7 and h >= 7:
                c = mid_teal
            else:
                dx = abs(x - (w - 1) * 0.5) / max(1.0, (w - 1) * 0.5)
                dy = abs(y - (h - 1) * 0.5) / max(1.0, (h - 1) * 0.5)
                d = max(dx, dy)
                if d < 0.36:
                    c = core_aqua
                elif d < 0.62:
                    c = bright_cyan if (x + y) % 3 != 0 else core_aqua
                else:
                    c = mid_teal if (x + y) % 2 == 0 else bright_cyan
            em[y, x] = True
            arr[y, x] = (*c, 255)
    return atlas.put_rgba(arr, em)


def _heart_box(
    m: Model5,
    cache: Dict[Tuple[int, int, str, str, int], List[int]],
    group: str,
    name: str,
    frm: Sequence[float],
    to: Sequence[float],
    ppu: float,
    ramp: str,
    origin: Sequence[float],
    rotation: Sequence[float],
    light_emission: int,
    variant: int = 0,
    dual_cyan_amethyst: bool = False,
) -> str:
    """Allocate integer-pixel UVs for the glowing inner core heart."""
    size = [to[i] - frm[i] for i in range(3)]
    faces: Dict[str, dict] = {}
    for f in ("north", "east", "south", "west", "up", "down"):
        sx, sy, sz = abs(size[0]), abs(size[1]), abs(size[2])
        fw, fh = (sx, sy) if f in ("north", "south") else (sz, sy) if f in ("east", "west") else (sx, sz)
        pw = max(1, int(round(fw * ppu)))
        ph = max(1, int(round(fh * ppu)))
        kind = "shiny_dual_glow" if dual_cyan_amethyst else "glow"
        key = (pw, ph, ramp, kind, variant)
        if key not in cache:
            if dual_cyan_amethyst:
                cache[key] = _shiny_core_panel(m.atlas, pw, ph)
            else:
                cache[key] = m.atlas.panel(pw, ph, ramp=ramp, kind="glow", seed=variant * 7)
        faces[f] = {"uv": list(cache[key]), "texture": 0}
    return m.cube(group, name, frm, to, faces, origin=origin, rotation=rotation, light_emission=light_emission)


def _box_cached(
    m: Model5,
    cache: Dict[Tuple[int, int, str, str, int], List[int]],
    group: str,
    name: str,
    frm: Sequence[float],
    to: Sequence[float],
    ppu: float,
    ramp: str,
    kind: str,
    origin: Sequence[float] | None = None,
    rotation: Sequence[float] = (0, 0, 0),
    light_emission: int = 0,
    variant: int = 0,
) -> str:
    """Allocate/reuse exact oriented integer-pixel face UVs (zero density drift)."""
    size = [to[i] - frm[i] for i in range(3)]
    faces: Dict[str, dict] = {}
    for f in ("north", "east", "south", "west", "up", "down"):
        sx, sy, sz = abs(size[0]), abs(size[1]), abs(size[2])
        fw, fh = (sx, sy) if f in ("north", "south") else (sz, sy) if f in ("east", "west") else (sx, sz)
        pw = max(1, int(round(fw * ppu)))
        ph = max(1, int(round(fh * ppu)))
        key = (pw, ph, ramp, kind, variant)
        if key not in cache:
            cache[key] = m.atlas.panel(pw, ph, ramp=ramp, kind=kind, seed=variant * 7)
        faces[f] = {"uv": list(cache[key]), "texture": 0}
    return m.cube(group, name, frm, to, faces, origin=origin, rotation=rotation, light_emission=light_emission)


def build_relic_orb(
    name: str,
    lattice_ramp: str,
    core_ramp: str,
    heart_ramp: str,
    shiny: bool = False,
) -> Path:
    """Build a 9x9x9u carved hollow-lattice relic orb cage centered at [8, 8, 8].

    Shiny variant adds chunky 2-step beveled amethyst corner shards/talons at all
    8 vertices (11x11x11u outer silhouette) and a larger 3-axis rotated core heart.
    Every cube dimension is an exact multiple of 0.25u so at ppu=4.0 every face
    receives exact integer pixel UVs and uniform 4.00 px/unit texel density.
    """
    ppu = 4.0
    atlas = PixelAtlas(128, 128)
    cache: Dict[Tuple[int, int, str, str, int], List[int]] = {}
    m = Model5(name, atlas, model_format="java_block")
    m.display = ORB_DISPLAY

    root = m.group("orb_root", pivot=[8, 8, 8])

    # ---- Inner dark recessed chamber (core_grip Y-span = 5.75u: 5.125..10.875)
    # Four slim 1.0x5.75x1.0u corner pillars leave a generous 4.0x4.0u hollow
    # cavity [6.0..10.0], anchor 0.375u into top/bottom corner caps without
    # poking above the collar bars in 3/4 views, and stay 0.065u clear of
    # face_rib_u_b (10.94) / face_rib_d_b (5.06).
    pillar_spans_x = (("w", 5.0, 6.0), ("e", 10.0, 11.0))
    pillar_spans_z = (("n", 5.0, 6.0), ("s", 10.0, 11.0))
    for i, (zx, z0, z1) in enumerate(pillar_spans_z):
        for j, (xx, x0, x1) in enumerate(pillar_spans_x):
            _box_cached(
                m, cache, root,
                f"core_grip_{zx}{xx}",
                [x0, 5.125, z0], [x1, 10.875, z1],
                ppu=ppu, ramp=core_ramp, kind="orb_core", variant=(i + j) % 2,
            )

    # Top/bottom inner collar slats — perfectly 4-way symmetric on N/S/W/E
    # (0.75u thick = exact 3px at ppu=4.0), recessed 0.125u inside core_grip ends.
    for yn, y0, y1 in (("t", 10.0, 10.75), ("b", 5.25, 6.0)):
        _box_cached(m, cache, root, f"core_rim_{yn}n", [6.0, y0, 5.125], [10.0, y1, 5.875], ppu, core_ramp, "orb_core", variant=0)
        _box_cached(m, cache, root, f"core_rim_{yn}s", [6.0, y0, 10.125], [10.0, y1, 10.875], ppu, core_ramp, "orb_core", variant=1)
        _box_cached(m, cache, root, f"core_rim_{yn}w", [5.125, y0, 6.0], [5.875, y1, 10.0], ppu, core_ramp, "orb_core", variant=0)
        _box_cached(m, cache, root, f"core_rim_{yn}e", [10.125, y0, 6.0], [10.875, y1, 10.0], ppu, core_ramp, "orb_core", variant=1)

    # ---- Glowing 3-axis 45-deg diamond-orb core inside the hollow cage -------
    # Three orthogonal single-axis 45-deg rotated cubes (Java item_display legal)
    # with distinct flat-face depths so zero coplanar faces overlap.
    # Lower emission (5) keeps rich saturated seafoam-cyan / cyan-amethyst
    # under Lavapipe software rendering without chalk-white washout.
    hd = 1.625 if shiny else 1.375  # 3.25u vs 2.75u diamond span
    ht = 1.375 if shiny else 1.25   # 2.75u vs 2.50u axial thickness
    h_emit = 5
    _heart_box(
        m, cache, root, "inner_heart_xy",
        [8.0 - hd, 8.0 - hd, 8.0 - ht], [8.0 + hd, 8.0 + hd, 8.0 + ht],
        ppu=ppu, ramp=heart_ramp, origin=[8, 8, 8], rotation=[0, 0, 45],
        light_emission=h_emit, variant=0, dual_cyan_amethyst=shiny,
    )
    _heart_box(
        m, cache, root, "inner_heart_yz",
        [8.0 - ht, 8.0 - hd, 8.0 - hd], [8.0 + ht, 8.0 + hd, 8.0 + hd],
        ppu=ppu, ramp=heart_ramp, origin=[8, 8, 8], rotation=[45, 0, 0],
        light_emission=h_emit, variant=1, dual_cyan_amethyst=shiny,
    )
    _heart_box(
        m, cache, root, "inner_heart_xz",
        [8.0 - hd, 8.0 - ht, 8.0 - hd], [8.0 + hd, 8.0 + ht, 8.0 + hd],
        ppu=ppu, ramp=heart_ramp, origin=[8, 8, 8], rotation=[0, 45, 0],
        light_emission=h_emit, variant=0, dual_cyan_amethyst=shiny,
    )

    # ---- 8 Stepped Outer Corner Brackets (2.0u^3 caps overlapping core_grip) --
    corner_coords = (("b", 3.5, 5.5), ("t", 10.5, 12.5))
    c_idx = 0
    for yn, y0, y1 in corner_coords:
        for zn, z0, z1 in (("n", 3.5, 5.5), ("s", 10.5, 12.5)):
            for xn, x0, x1 in (("w", 3.5, 5.5), ("e", 10.5, 12.5)):
                _box_cached(
                    m, cache, root,
                    f"corner_cap_{yn}{zn}{xn}",
                    [x0, y0, z0], [x1, y1, z1],
                    ppu=ppu, ramp=lattice_ramp, kind="stone_lattice", variant=c_idx % 2,
                )
                # Shiny Orb: compact 1-step beveled deep-amethyst corner caps
                # hugging all 8 vertices (light_emission=0 so zero pale washout).
                if shiny:
                    bx0 = 3.0 if x0 == 3.5 else 11.25
                    by0 = 3.0 if y0 == 3.5 else 11.25
                    bz0 = 3.0 if z0 == 3.5 else 11.25
                    _box_cached(
                        m, cache, root,
                        f"shiny_corner_armor_{yn}{zn}{xn}",
                        [bx0, by0, bz0], [bx0 + 1.75, by0 + 1.75, bz0 + 1.75],
                        ppu=ppu, ramp="amethyst", kind="plate", light_emission=0, variant=c_idx % 2,
                    )
                c_idx += 1

    # ---- 12 Recessed Edge Frame Rails + 12 Carved Center Clasps (notched) -----
    # Rails sit recessed 0.25u inside outer corner planes [3.75..4.75] & [11.25..12.25]
    # and overlap 0.25u into both corner caps ([5.25..10.75]).
    rail_idx = 0
    for yn, y0 in (("b", 3.75), ("t", 11.25)):
        for zn, z0 in (("n", 3.75), ("s", 11.25)):
            _box_cached(m, cache, root, f"edge_rail_x_{yn}{zn}", [5.25, y0, z0], [10.75, y0 + 1.0, z0 + 1.0], ppu, lattice_ramp, "stone_lattice", variant=rail_idx % 2)
            cy0 = 3.5 if y0 == 3.75 else 11.0
            cz0 = 3.5 if z0 == 3.75 else 11.0
            _box_cached(m, cache, root, f"edge_notch_x_{yn}{zn}", [7.25, cy0, cz0], [8.75, cy0 + 1.5, cz0 + 1.5], ppu, lattice_ramp, "plate", variant=0)
            rail_idx += 1

    for yn, y0 in (("b", 3.75), ("t", 11.25)):
        for xn, x0 in (("w", 3.75), ("e", 11.25)):
            _box_cached(m, cache, root, f"edge_rail_z_{yn}{xn}", [x0, y0, 5.25], [x0 + 1.0, y0 + 1.0, 10.75], ppu, lattice_ramp, "stone_lattice", variant=rail_idx % 2)
            cx0 = 3.5 if x0 == 3.75 else 11.0
            cy0 = 3.5 if y0 == 3.75 else 11.0
            _box_cached(m, cache, root, f"edge_notch_z_{yn}{xn}", [cx0, cy0, 7.25], [cx0 + 1.5, cy0 + 1.5, 8.75], ppu, lattice_ramp, "plate", variant=0)
            rail_idx += 1

    for zn, z0 in (("n", 3.75), ("s", 11.25)):
        for xn, x0 in (("w", 3.75), ("e", 11.25)):
            _box_cached(m, cache, root, f"edge_rail_y_{zn}{xn}", [x0, 5.25, z0], [x0 + 1.0, 10.75, z0 + 1.0], ppu, lattice_ramp, "stone_lattice", variant=rail_idx % 2)
            cx0 = 3.5 if x0 == 3.75 else 11.0
            cz0 = 3.5 if z0 == 3.75 else 11.0
            _box_cached(m, cache, root, f"edge_notch_y_{zn}{xn}", [cx0, 7.25, cz0], [cx0 + 1.5, 8.75, cz0 + 1.5], ppu, lattice_ramp, "plate", variant=0)
            rail_idx += 1

    # ---- 6 Recessed Face X-Cross Ribs (0.06u clear air gap — ZERO Z-fight) ---
    # Each 8.0 x 0.5 x 0.5u bar uses single-axis +-45 deg rotation (Java legal).
    # Bar tips reach 3.005u from center -> solidly embedded 0.5u inside corner
    # caps while clearing all edge rails by 0.245u. Outer bar `a` and inner bar
    # `b` are separated by a strict 0.06u gap along the face normal so zero
    # faces overlap or intersect at the X crossing.
    _box_cached(m, cache, root, "face_rib_n_a", [4.0, 7.75, 4.0], [12.0, 8.25, 4.5], ppu, lattice_ramp, "stone_lattice", origin=[8, 8, 4.25], rotation=[0, 0, 45], variant=0)
    _box_cached(m, cache, root, "face_rib_n_b", [4.0, 7.75, 4.56], [12.0, 8.25, 5.06], ppu, lattice_ramp, "stone_lattice", origin=[8, 8, 4.81], rotation=[0, 0, -45], variant=1)
    _box_cached(m, cache, root, "face_rib_s_a", [4.0, 7.75, 11.5], [12.0, 8.25, 12.0], ppu, lattice_ramp, "stone_lattice", origin=[8, 8, 11.75], rotation=[0, 0, 45], variant=0)
    _box_cached(m, cache, root, "face_rib_s_b", [4.0, 7.75, 10.94], [12.0, 8.25, 11.44], ppu, lattice_ramp, "stone_lattice", origin=[8, 8, 11.19], rotation=[0, 0, -45], variant=1)

    _box_cached(m, cache, root, "face_rib_w_a", [4.0, 7.75, 4.0], [4.5, 8.25, 12.0], ppu, lattice_ramp, "stone_lattice", origin=[4.25, 8, 8], rotation=[45, 0, 0], variant=0)
    _box_cached(m, cache, root, "face_rib_w_b", [4.56, 7.75, 4.0], [5.06, 8.25, 12.0], ppu, lattice_ramp, "stone_lattice", origin=[4.81, 8, 8], rotation=[-45, 0, 0], variant=1)
    _box_cached(m, cache, root, "face_rib_e_a", [11.5, 7.75, 4.0], [12.0, 8.25, 12.0], ppu, lattice_ramp, "stone_lattice", origin=[11.75, 8, 8], rotation=[45, 0, 0], variant=0)
    _box_cached(m, cache, root, "face_rib_e_b", [10.94, 7.75, 4.0], [11.44, 8.25, 12.0], ppu, lattice_ramp, "stone_lattice", origin=[11.19, 8, 8], rotation=[-45, 0, 0], variant=1)

    _box_cached(m, cache, root, "face_rib_d_a", [4.0, 4.0, 7.75], [12.0, 4.5, 8.25], ppu, lattice_ramp, "stone_lattice", origin=[8, 4.25, 8], rotation=[0, 45, 0], variant=0)
    _box_cached(m, cache, root, "face_rib_d_b", [4.0, 4.56, 7.75], [12.0, 5.06, 8.25], ppu, lattice_ramp, "stone_lattice", origin=[8, 4.81, 8], rotation=[0, -45, 0], variant=1)
    _box_cached(m, cache, root, "face_rib_u_a", [4.0, 11.5, 7.75], [12.0, 12.0, 8.25], ppu, lattice_ramp, "stone_lattice", origin=[8, 11.75, 8], rotation=[0, 45, 0], variant=0)
    _box_cached(m, cache, root, "face_rib_u_b", [4.0, 10.94, 7.75], [12.0, 11.44, 8.25], ppu, lattice_ramp, "stone_lattice", origin=[8, 11.19, 8], rotation=[0, -45, 0], variant=1)

    return m.save(copy_to_bm=False)


# ---------------------------------------------------------------------------
# 2. Seven Hand-Authored 32x32 True Pixel-Art Skill Icons
# ---------------------------------------------------------------------------
# Strict Charcoal Slate + Spectral Seafoam-Cyan palette.
ICON_PALETTE: Dict[str, Tuple[int, int, int, int]] = {
    "k": hex_rgba("#07090D"),  # deepest shadow silhouette
    "0": hex_rgba("#0E1117"),  # void charcoal
    "1": hex_rgba("#1B2028"),  # dark forged slate
    "2": hex_rgba("#2B333E"),  # mid charcoal slate
    "3": hex_rgba("#424D5C"),  # steel highlight
    "4": hex_rgba("#606F82"),  # sharp steel bevel glint
    "5": hex_rgba("#8799AE"),  # bright silver-slate silhouette rim
    "s": hex_rgba("#161B23"),  # dark smoke body
    "t": hex_rgba("#252C36"),  # mid smoke wisp
    "u": hex_rgba("#384352"),  # light smoke crest
    "a": hex_rgba("#1D565C"),  # deep seafoam shadow
    "b": hex_rgba("#308287"),  # dark cyan
    "c": hex_rgba("#52B3B0"),  # spectral seafoam-cyan
    "d": hex_rgba("#86E2DC"),  # bright seafoam-cyan
    "e": hex_rgba("#B6F3EF"),  # emissive ice-cyan core
}

# Each sprite matrix is exactly 28x28 characters, centered inside a 32x32 beveled RPG frame.
ICON_SPRITES: List[Tuple[str, str, str, List[str]]] = [
    (
        "icon_dark_monarch",
        "Dark Monarch",
        "Passive",
        [
            "............................",
            "..........55...55...........",
            ".........534..534...........",
            "........5324.5324...........",
            "........4213542134...c......",
            ".......53212321234..bc......",
            "......532234432123..cd......",
            "....554312345321134.bc......",
            "...5343210cde211234.a.......",
            "..53221100bde1122345..c.....",
            ".5321122222211122345.bc.....",
            ".421011222100112234..b......",
            ".545e2d2c1001122345.bc......",
            "..3443211112223345.bcd......",
            "...a.532112223344.bcd.......",
            "..54e3c222223344..bc........",
            "..5343222223343..bc.........",
            "...54322223343..bcd.........",
            ".....53223343..bcdc.........",
            "..b...532334..bcdd..........",
            ".bc..532234..bcde...........",
            "..cd.422233.bcdcb...........",
            "...c.4222234ccb.............",
            "....b4222234b...............",
            ".....5322345................",
            "......54455.................",
            "............................",
            "............................",
        ],
    ),
    (
        "icon_shadow_burst",
        "Shadow Burst",
        "LMB",
        [
            ".............45.............",
            "............5324............",
            "...5.......421024.......5...",
            "...43.....t32ab23t.....34...",
            "...423...ut1bcdc1tu...324...",
            "....323..t12cdec21t..323....",
            ".5..3124t312bdeb213t4213..5.",
            ".43.t113210baceab012311t.34.",
            "..32110210ab.cd.ba01201123..",
            "..t32100k1a..ce..a1k00123t..",
            "543210k01ab.bdeb.ba10k012345",
            ".43210k0a.bcdeedcb.a0k01234.",
            "..32100k.bcdeeedecb.k00123..",
            ".u.4210k.cddeeedddc.k0124.u.",
            "5432100kbcdeeeeeedcbk0012345",
            ".432100k.cddeeedddc.k001234.",
            "..32100k.bcdeeedecb.k00123..",
            ".t3210k0a.bcdeedcb.a0k0123t.",
            "543210001ab.bdeb.ba100012345",
            "..t3210010ab.ce.ba0100123t..",
            "..32112101a.bccb.a10121123..",
            ".43.3210212a.ab.a2120123.34.",
            ".5..43211232122123211234..5.",
            "...t43211123211232111234t...",
            "..ut21001223100132210012tu..",
            ".st1000011210000121100001ts.",
            "..ss00000000000000000000ss..",
            "............................",
        ],
    ),
    (
        "icon_shadow_teleport",
        "Shadow Teleport",
        "RMB",
        [
            "............................",
            ".............4554...........",
            "............532235..........",
            "...........53211235.........",
            "...........42111124.........",
            "...........421d1d24...bc....",
            "....utttss.42111124.bcdeb...",
            "..sabcddcbss321123abccdec...",
            "...tt3322334321123433223t...",
            "..........4321111234........",
            ".....ssss432111111234.......",
            "...abcddcc3211111123cb......",
            "..abceeedc3211111123edca....",
            "...st33223321111112332t.....",
            ".........432111111234.......",
            "......ss.432111111234..u....",
            "..uttabc332111111123cbabca..",
            "...ss3322321123321123322st..",
            "........43212344321234......",
            ".......4321234..4321234.....",
            ".....ss321234....432123ss...",
            "...abcdec2123....3212cedcba.",
            "..st332232124....42123223t..",
            "........32124....42123......",
            ".......432124....421234.....",
            "......5432235....5322345....",
            "............................",
            "............................",
        ],
    ),
    (
        "icon_shadow_knight",
        "Shadow Knight",
        "2x Shift",
        [
            "............................",
            "....e............u..........",
            "...cde..........utu.........",
            "..bcdeb........ut3tu........",
            ".abcdedc.......t321u........",
            "..bcdeb.......544322........",
            "...cde......544332211.......",
            "...cde......432222101.......",
            "...545......421243201.......",
            "..5345......4210kde01.......",
            ".53235......421kkde01.......",
            "...cd.......42bcdeeb1.......",
            "...cd.......421kkde01.......",
            "...cd.......4210kde01.......",
            "...cd........321kbb01.......",
            "...cd........32112101.......",
            "...cd.....55432222210144....",
            "...cd...54322112232112321...",
            "...cd.54321122121cd1211210..",
            "..54343211112210bcde101210..",
            "..4253211012110bcde101210...",
            "..53432110121112332111210...",
            "...cd...32011222233221120...",
            "...cd...21011222222211100...",
            "...cd....210112222211100....",
            "...cd.....1100111111000.....",
            "............................",
            "............................",
        ],
    ),
    (
        "icon_shadow_archer",
        "Shadow Archer",
        "Shift+RMB",
        [
            "............................",
            "............................",
            "....u................u......",
            "...ut...u...........32......",
            "...t2..ut...4554...231......",
            "..st2t.t2..532235..321b.....",
            "..t232t22.53211235.21b......",
            "..t2232325321111235321b.....",
            "...t22323421111112421b......",
            "....t2232421111de1432b......",
            ".....2332421111112421b......",
            "......223421111223521b......",
            "....ss23342123333221c.......",
            "...t223324212344322cde......",
            "..st23322322cccdeeeedee.....",
            "..t2332222223344222cde......",
            ".st23322222123332321c.......",
            ".t233222221211112321b.......",
            ".t23222221121111221b........",
            "..23222211211111232b........",
            "..t2222112211112.21b........",
            "..s2221112211113.321b.......",
            "...221112211112..21b........",
            "...s11122111112..321b.......",
            "....s112211112....231b......",
            ".....ss211111......32.......",
            "............................",
            "............................",
        ],
    ),
    (
        "icon_blades_of_shadow",
        "Blades of Shadow",
        "Hold Shift",
        [
            "............................",
            ".............32.............",
            ".............12.............",
            ".....32......12......32.....",
            ".....12......12......12.....",
            ".....12..u...12...u..12.....",
            ".u...12..tu.3233.ut..12...u.",
            ".tu.323.ut.t1221t.tu.323.ut.",
            ".t1321231tt12kk21tt1321231t.",
            ".s121k121ss10ab01ss121k121s.",
            "..12abb21..1abcd1..12abb21..",
            "..12bcc21..1bcde1..12bcc21..",
            "..1abcb21..1bcde1..1abcb21..",
            "..1bcde21..1bced1..1bcde21..",
            "..1bced21..1bced1..1bced21..",
            "..1bcde21..1cdeec..1bcde21..",
            "..1bced21..cdeeec..1bced21..",
            "..1cdeec...cdeedc...cdeec...",
            "..cdeedc...cdeedc...cdeedc..",
            "...cddc....ddeedd....cddc...",
            "...cdde....ddeedd....cdde...",
            "....dd.....ddeedd.....dd....",
            "....ee......deed......ee....",
            ".....e......deed......e.....",
            ".............ee.............",
            ".............ee.............",
            "..............e.............",
            "............................",
        ],
    ),
    (
        "icon_shadow_dragon",
        "Shadow Dragon",
        "Shift+LMB",
        [
            "............................",
            "......................55....",
            "....................54324...",
            "..................54322345..",
            "................54321bcc235.",
            "...............5321bccddcc4.",
            "........55....5321bccddcb24.",
            ".......534...5321bcddcb21bc.",
            "......5324555321bcddb21bcdd.",
            ".....53213245321bcddb2bcddb.",
            "....543221244321abcb21bcdb..",
            "..543223432123212ab21221ab..",
            ".5322321de2123212212132..a..",
            "53212211de12321212134.......",
            "5e2d2e21121234532134........",
            "..c..c....123453213.........",
            ".5d..d...5322343214.........",
            ".421112..4212343235.........",
            "..5432235321234324..........",
            "...543222212345325..........",
            ".....532112345435...........",
            "......53212345.4............",
            ".......4212345..............",
            ".......53212345.............",
            "......532112345.............",
            "......54322345..............",
            ".......554455...............",
            "............................",
        ],
    ),
]


def _render_icon(rows: List[str]) -> Image.Image:
    if len(rows) != 28 or any(len(r) != 28 for r in rows):
        raise ValueError(f"Expected 28x28 sprite matrix, got {len(rows)} rows with lengths {set(len(r) for r in rows)}")

    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()

    outer = hex_rgba("#0E1117")
    rim_hi = hex_rgba("#384454")
    rim_mid = hex_rgba("#2D3642")
    rim_lo = hex_rgba("#1C232D")
    bg_top = hex_rgba("#151A24")
    bg_bot = hex_rgba("#0C0F15")

    # 32x32 beveled dark-stone RPG icon tile with crisp 1px outer chamfer
    for y in range(32):
        ty = y / 31.0
        for x in range(32):
            if (x == 0 or x == 31) and (y == 0 or y == 31):
                px[x, y] = (0, 0, 0, 0)
                continue
            if x == 0 or y == 0 or x == 31 or y == 31:
                px[x, y] = outer
            elif x == 1 or y == 1:
                px[x, y] = rim_hi if (x + y < 32) else rim_mid
            elif x == 30 or y == 30:
                px[x, y] = rim_lo if (x + y > 32) else rim_mid
            else:
                # Subtle vertical dark gradient + delicate inner cyan-slate bottom haze
                r = int(round(bg_top[0] + (bg_bot[0] - bg_top[0]) * ty))
                g = int(round(bg_top[1] + (bg_bot[1] - bg_top[1]) * ty))
                b = int(round(bg_top[2] + (bg_bot[2] - bg_top[2]) * ty))
                # Gentle radial center lift for strong dark silhouette separation
                dx = (x - 15.5) / 14.0
                dy = (y - 15.5) / 14.0
                d2 = dx * dx + dy * dy
                if d2 < 0.72:
                    lift = int(round((1.0 - d2 / 0.72) * 7.0))
                    r = min(255, r + lift)
                    g = min(255, g + lift + 2)
                    b = min(255, b + lift + 4)
                px[x, y] = (r, g, b, 255)

    # Stamp the 28x28 pixel-art sprite
    for sy, row in enumerate(rows):
        for sx, ch in enumerate(row):
            if ch == ".":
                continue
            col = ICON_PALETTE.get(ch)
            if col is None:
                raise ValueError(f"Unknown palette token {ch!r} at ({sx},{sy})")
            px[sx + 2, sy + 2] = col

    return img


def _load_font(size: int, bold: bool = False) -> ImageFont.ImageFont:
    candidates = (
        ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"]
        if bold
        else ["/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf"]
    )
    for fp in candidates:
        if Path(fp).exists():
            return ImageFont.truetype(fp, size)
    return ImageFont.load_default()


def build_icons() -> List[Path]:
    icon_dir = RP_NS / "textures" / "item" / "icons"
    ia_icon_dir = IA_RP_NS / "textures" / "item" / "icons"
    renders_dir = PACK_DIR / "renders_v2"
    icon_dir.mkdir(parents=True, exist_ok=True)
    ia_icon_dir.mkdir(parents=True, exist_ok=True)
    renders_dir.mkdir(parents=True, exist_ok=True)

    rendered: List[Tuple[str, str, str, Image.Image]] = []
    paths: List[Path] = []
    for fname, title, bind, rows in ICON_SPRITES:
        im = _render_icon(rows)
        out = icon_dir / f"{fname}.png"
        im.save(out)
        shutil.copy2(out, ia_icon_dir / f"{fname}.png")
        rendered.append((fname, title, bind, im))
        paths.append(out)

    # Preview contact sheet: each icon at 5x NEAREST (160x160) + 1x native (32x32) badge + labels
    card_w, card_h = 236, 224
    pad = 16
    header_h = 46
    cols = 4
    rows_n = 2
    sheet_w = pad + cols * (card_w + pad)
    sheet_h = header_h + pad + rows_n * (card_h + pad)
    sheet = Image.new("RGBA", (sheet_w, sheet_h), hex_rgba("#0B0E14"))
    draw = ImageDraw.Draw(sheet)

    f_title = _load_font(20, bold=True)
    f_card = _load_font(13, bold=True)
    f_sub = _load_font(11, bold=False)

    draw.text((pad, 13), "SHADOWMANCER — 32x32 PIXEL-ART SKILL ICONS (5x NEAREST + 1x NATIVE)", fill=hex_rgba("#CCF4F0"), font=f_title)

    for idx, (fname, title, bind, im) in enumerate(rendered):
        r = idx // cols
        c = idx % cols
        x0 = pad + c * (card_w + pad)
        y0 = header_h + pad + r * (card_h + pad)
        draw.rectangle([x0, y0, x0 + card_w, y0 + card_h], fill=hex_rgba("#121720"), outline=hex_rgba("#2B333E"), width=1)
        big = im.resize((160, 160), Image.Resampling.NEAREST)
        sheet.paste(big, (x0 + 14, y0 + 14), big)
        # 1x native 32x32 badge beside the 5x icon
        bx = x0 + 186
        by = y0 + 26
        draw.rectangle([bx - 3, by - 3, bx + 35, by + 35], fill=hex_rgba("#0B0E14"), outline=hex_rgba("#3F6C70"), width=1)
        sheet.paste(im, (bx, by), im)
        draw.text((bx - 2, by + 40), "32px", fill=hex_rgba("#8FC9C7"), font=f_sub)
        draw.text((x0 + 14, y0 + 182), f"{title}", fill=hex_rgba("#E4EEF2"), font=f_card)
        draw.text((x0 + 14, y0 + 200), f"{bind} · {fname}", fill=hex_rgba("#76879B"), font=f_sub)

    sheet_path = renders_dir / "skill_icons_sheet_v2.png"
    sheet.save(sheet_path)
    return paths + [sheet_path]


def main() -> None:
    p1 = build_relic_orb("orb_of_shadowmancer", lattice_ramp="silver", core_ramp="orb_core", heart_ramp="cyan", shiny=False)
    p2 = build_relic_orb("shiny_orb_of_shadowmancer", lattice_ramp="amethyst", core_ramp="shiny_core", heart_ramp="cyan", shiny=True)
    icon_paths = build_icons()
    print(f"Built: {p1}")
    print(f"Built: {p2}")
    print(f"Built {len(icon_paths) - 1} icons (dual-copied) + sheet: {icon_paths[-1]}")


if __name__ == "__main__":
    main()
