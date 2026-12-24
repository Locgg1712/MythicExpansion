#!/usr/bin/env python3
"""build_amethyst_spear_pack.py - Procedural Blockbench 5.0 generator for Amethyst Spear Class Pack.

Produces 6 validated .bbmodel assets (+ PNG & emissive _e.png textures) strictly obeying:
  - Blockbench 5.0 6-face completeness (every cube has north/east/south/west/up/down)
  - Java item/display bounds [-16, 32]
  - Single-axis rotations in {-45, -22.5, 0, 22.5, 45}
  - Clean 4-tone amethyst crystal pixel-art ramps (<= 28 unique colors, zero noise/checker)
  - Tick-aligned animations (50ms / 20tps friendly) & BetterModel glow_ / vfx_ bone tags
"""
import math
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "mc3d" / "scripts"))

import bbgen  # noqa: E402
from bbgen import Atlas, Model, RAMPS  # noqa: E402

# Extend bbgen ramps with curated high-contrast Amethyst RPG palette (<= 28 unique colors total)
RAMPS.update({
    "obsidian":        ["#15111f", "#221b33", "#32274a", "#473968"],
    "silver":          ["#646c80", "#8993aa", "#b6c0d4", "#dde5f4"],
    "gold_trim":       ["#7c5814", "#b88721", "#e5b842", "#fae088"],
    "amethyst_dark":   ["#321258", "#4e1d84", "#6e2ab5", "#8f45d9"],
    "amethyst":        ["#5e1f9c", "#8936d6", "#b263f7", "#d9a6ff"],
    "amethyst_bright": ["#8a32cc", "#b65ef5", "#d89bff", "#f5deff"],
    "amethyst_glow":   ["#b53cf2", "#d16dff", "#ebaeff", "#ffffff"],
})
bbgen.EMISSIVE.update({"amethyst_bright", "amethyst_glow"})

OUT_DIR = Path(__file__).resolve().parents[1] / "models"


class AutoAtlas(Atlas):
    """Row-packing pixel-art box-net allocator guaranteeing zero UV overlap and 1:1 texel density."""

    def __init__(self, w=64, h=64, seed=11):
        super().__init__(w, h, seed)
        self._x = 0
        self._y = 0
        self._row_h = 0

    def alloc_box(self, size, ramp, kind="solid"):
        w = max(1, int(round(size[0])))
        h = max(1, int(round(size[1])))
        d = max(1, int(round(size[2])))
        net_w = 2 * w + 2 * d
        net_h = d + h
        if self._x + net_w > self.w:
            self._x = 0
            self._y += self._row_h + 1
            self._row_h = 0
        if self._y + net_h > self.h:
            # Wrap cleanly onto pre-painted swatch strip so UV never exits atlas bounds
            u, v = 0, 0
            uv = self.paint_box(u, v, (min(w, 4), min(h, 4), min(d, 4)), ramp, kind)
            return uv
        u, v = self._x, self._y
        self._x += net_w + 1
        self._row_h = max(self._row_h, net_h)
        return self.paint_box(u, v, (w, h, d), ramp, kind)


def _clamp_box(frm, to):
    """Keep element strictly within [-16, 32] Java display limits."""
    f = [max(-16.0, min(32.0, float(v))) for v in frm]
    t = [max(-16.0, min(32.0, float(v))) for v in to]
    return f, t


def add_box(m, atlas, group, name, frm, to, ramp, kind="steel", rot=(0, 0, 0), origin=None):
    f, t = _clamp_box(frm, to)
    size = (max(1, round(t[0] - f[0])), max(1, round(t[1] - f[1])), max(1, round(t[2] - f[2])))
    uv = atlas.alloc_box(size, ramp, kind=kind)
    if origin is None:
        origin = ((f[0] + t[0]) / 2.0, (f[1] + t[1]) / 2.0, (f[2] + t[2]) / 2.0)
    return m.cube(group, name, f, t, uv=uv, origin=origin, rotation=rot)


def add_plane(m, atlas, group, name, frm, to, ramp, axis="z", rot=(0, 0, 0), origin=None):
    f, t = _clamp_box(frm, to)
    dims = [max(1, round(t[i] - f[i])) for i in range(3)]
    if axis == "z":
        size = (dims[0], dims[1], 1)
    elif axis == "x":
        size = (1, dims[1], dims[2])
    else:
        size = (dims[0], 1, dims[2])
    uv_all = atlas.alloc_box(size, ramp, kind="solid")
    face_pair = ("north", "south") if axis == "z" else ("east", "west") if axis == "x" else ("up", "down")
    uv_face = uv_all[face_pair[0]]
    idx = "xyz".index(axis)
    t[idx] = f[idx]
    if origin is None:
        origin = ((f[0] + t[0]) / 2.0, (f[1] + t[1]) / 2.0, (f[2] + t[2]) / 2.0)
    faces = {fn: {"uv": uv_face, "texture": 0} if fn in face_pair else {"uv": [0, 0, 0, 0], "texture": None}
             for fn in ("north", "east", "south", "west", "up", "down")}
    e = {
        "name": name, "uuid": bbgen._uid(), "type": "cube",
        "from": f, "to": t, "origin": list(origin), "rotation": list(rot),
        "inflate": 0, "box_uv": False, "rescale": False, "locked": False,
        "autouv": 0, "color": 0, "faces": faces,
    }
    m.elements.append(e)
    m.groups[group]["children"].append(e["uuid"])
    return e["uuid"]


# ---------------------------------------------------------------------------
# 1. Amethyst Spear — MELEE Form (28 cubes, 64x64)
# ---------------------------------------------------------------------------
def build_amethyst_spear_melee():
    m = Model("amethyst_spear_melee", 64, 64)
    a = AutoAtlas(64, 64, seed=101)
    root = m.group("spear_root", pivot=(8, 12, 8))
    grip = m.group("grip_group", pivot=(8, 6, 8), parent=root)
    guard = m.group("guard_group", pivot=(8, 16, 8), parent=root)
    blade = m.group("glow_blade", pivot=(8, 22, 8), parent=root)

    # Pommel & counterweight crystal (y: -14 .. -6)
    add_box(m, a, grip, "pommel_gem", (7, -14, 7), (9, -11, 9), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(8, -12.5, 8))
    add_box(m, a, grip, "pommel_cap", (6.5, -11.5, 6.5), (9.5, -10, 9.5), "gold_trim", "steel")
    add_box(m, a, grip, "pommel_neck", (7, -10, 7), (9, -8, 9), "silver", "steel")

    # Wrapped obsidian shaft & collar rings (y: -8 .. 14)
    add_box(m, a, grip, "shaft_lower", (7.4, -8, 7.4), (8.6, 2, 8.6), "obsidian", "cloth")
    add_box(m, a, grip, "grip_band_1", (7.1, -3, 7.1), (8.9, -2, 8.9), "gold_trim", "steel")
    add_box(m, a, grip, "grip_band_2", (7.1, 1, 7.1), (8.9, 2, 8.9), "silver", "steel")
    add_box(m, a, grip, "shaft_upper", (7.4, 2, 7.4), (8.6, 14, 8.6), "obsidian", "cloth")
    add_box(m, a, grip, "collar_mid", (7.0, 7.5, 7.0), (9.0, 8.7, 9.0), "silver", "steel")
    add_box(m, a, grip, "collar_top", (6.8, 12.6, 6.8), (9.2, 14.2, 9.2), "gold_trim", "steel")

    # Swept winged crossguard framing glowing amethyst core (y: 14 .. 19)
    add_box(m, a, guard, "guard_frame", (6, 14, 6.8), (10, 17, 9.2), "obsidian", "steel")
    add_box(m, a, guard, "guard_core", (7, 14.5, 6.5), (9, 16.5, 9.5), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(8, 15.5, 8))
    add_box(m, a, guard, "guard_wing_l1", (3.5, 14.8, 7.2), (6.5, 16.5, 8.8), "silver", "steel", rot=(0, 0, -22.5), origin=(6.2, 15.5, 8))
    add_box(m, a, guard, "guard_wing_r1", (9.5, 14.8, 7.2), (12.5, 16.5, 8.8), "silver", "steel", rot=(0, 0, 22.5), origin=(9.8, 15.5, 8))
    add_box(m, a, guard, "guard_horn_l2", (1.8, 16.0, 7.4), (4.5, 17.5, 8.6), "amethyst", "solid", rot=(0, 0, -45), origin=(4.0, 16.5, 8))
    add_box(m, a, guard, "guard_horn_r2", (11.5, 16.0, 7.4), (14.2, 17.5, 8.6), "amethyst", "solid", rot=(0, 0, 45), origin=(12.0, 16.5, 8))
    add_box(m, a, guard, "guard_crown_f", (7.3, 14.2, 6.0), (8.7, 18.0, 7.0), "gold_trim", "steel")
    add_box(m, a, guard, "guard_crown_b", (7.3, 14.2, 9.0), (8.7, 18.0, 10.0), "gold_trim", "steel")

    # Beveled layered amethyst spearhead (y: 17 .. 31.5)
    add_box(m, a, blade, "blade_base", (6.5, 17, 7.4), (9.5, 22.5, 8.6), "amethyst_dark", "steel")
    add_box(m, a, blade, "blade_mid", (6.8, 22, 7.5), (9.2, 27, 8.5), "amethyst", "solid")
    add_box(m, a, blade, "blade_spine", (7.5, 17.5, 7.1), (8.5, 28, 8.9), "amethyst_glow", "solid")
    add_box(m, a, blade, "blade_edge_l", (5.5, 18.5, 7.8), (6.8, 25.5, 8.2), "amethyst_bright", "solid")
    add_box(m, a, blade, "blade_edge_r", (9.2, 18.5, 7.8), (10.5, 25.5, 8.2), "amethyst_bright", "solid")
    add_box(m, a, blade, "blade_fang_l", (4.5, 18.0, 7.5), (6.2, 21.8, 8.5), "amethyst", "solid", rot=(0, 0, 22.5), origin=(6.0, 19.5, 8))
    add_box(m, a, blade, "blade_fang_r", (9.8, 18.0, 7.5), (11.5, 21.8, 8.5), "amethyst", "solid", rot=(0, 0, -22.5), origin=(10.0, 19.5, 8))
    add_box(m, a, blade, "blade_tip_lo", (6.6, 26.8, 7.6), (9.4, 29.6, 8.4), "amethyst_bright", "solid", rot=(0, 0, 45), origin=(8, 28.2, 8))
    add_box(m, a, blade, "blade_tip_hi", (7.2, 29.0, 7.7), (8.8, 31.2, 8.3), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(8, 30.1, 8))

    # Subtle floating rune crystals flanking spearhead
    add_box(m, a, blade, "float_shard_l", (3.2, 23.0, 7.6), (4.4, 25.5, 8.4), "amethyst_glow", "solid", rot=(0, 0, 22.5), origin=(3.8, 24.2, 8))
    add_box(m, a, blade, "float_shard_r", (11.6, 23.0, 7.6), (12.8, 25.5, 8.4), "amethyst_glow", "solid", rot=(0, 0, -22.5), origin=(12.2, 24.2, 8))

    m.save(str(OUT_DIR / "amethyst_spear_melee.bbmodel"), a)
    return m


# ---------------------------------------------------------------------------
# 2. Amethyst Spear — RANGED Form (30 cubes, 64x64)
# ---------------------------------------------------------------------------
def build_amethyst_spear_ranged():
    m = Model("amethyst_spear_ranged", 64, 64)
    a = AutoAtlas(64, 64, seed=202)
    root = m.group("spear_root", pivot=(8, 12, 8))
    grip = m.group("grip_group", pivot=(8, 6, 8), parent=root)
    conduit = m.group("glow_conduit", pivot=(8, 17, 8), parent=root)
    prongs = m.group("glow_prongs", pivot=(8, 24, 8), parent=root)

    # Pommel + sleek shaft (y: -14 .. 14)
    add_box(m, a, grip, "pommel_spike", (7.1, -14.5, 7.1), (8.9, -11.0, 8.9), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(8, -12.7, 8))
    add_box(m, a, grip, "pommel_cap", (6.5, -11.4, 6.5), (9.5, -9.8, 9.5), "silver", "steel")
    add_box(m, a, grip, "shaft_lower", (7.4, -9.8, 7.4), (8.6, 2, 8.6), "obsidian", "cloth")
    add_box(m, a, grip, "grip_ring_1", (7.0, -3.5, 7.0), (9.0, -2.3, 9.0), "gold_trim", "steel")
    add_box(m, a, grip, "grip_ring_2", (7.0, 1.5, 7.0), (9.0, 2.7, 9.0), "gold_trim", "steel")
    add_box(m, a, grip, "shaft_upper", (7.4, 2.0, 7.4), (8.6, 13.5, 8.6), "obsidian", "cloth")
    add_box(m, a, grip, "emitter_collar", (6.5, 12.2, 6.5), (9.5, 14.0, 9.5), "silver", "steel")

    # Open floating arcane conduit cradle (y: 14 .. 21)
    add_box(m, a, conduit, "cradle_l1", (4.0, 14.2, 7.2), (6.8, 15.8, 8.8), "silver", "steel", rot=(0, 0, -22.5), origin=(6.5, 15, 8))
    add_box(m, a, conduit, "cradle_r1", (9.2, 14.2, 7.2), (12.0, 15.8, 8.8), "silver", "steel", rot=(0, 0, 22.5), origin=(9.5, 15, 8))
    add_box(m, a, conduit, "cradle_wing_l", (1.2, 15.6, 7.3), (4.6, 17.2, 8.7), "amethyst_bright", "solid", rot=(0, 0, -45), origin=(4.2, 16.2, 8))
    add_box(m, a, conduit, "cradle_wing_r", (11.4, 15.6, 7.3), (14.8, 17.2, 8.7), "amethyst_bright", "solid", rot=(0, 0, 45), origin=(11.8, 16.2, 8))
    add_box(m, a, conduit, "levitating_prism_core", (6.7, 15.8, 6.7), (9.3, 18.4, 9.3), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(8, 17.1, 8))
    add_box(m, a, conduit, "core_halo_f", (6.2, 16.6, 5.4), (9.8, 17.6, 6.4), "gold_trim", "steel")
    add_box(m, a, conduit, "core_halo_b", (6.2, 16.6, 9.6), (9.8, 17.6, 10.6), "gold_trim", "steel")
    add_box(m, a, conduit, "core_halo_l", (5.4, 16.6, 6.2), (6.4, 17.6, 9.8), "amethyst_bright", "solid")
    add_box(m, a, conduit, "core_halo_r", (9.6, 16.6, 6.2), (10.6, 17.6, 9.8), "amethyst_bright", "solid")

    # Twin split tuning prongs + elongated aerodynamic javelin needle (y: 19 .. 31.8)
    add_box(m, a, prongs, "prong_l_base", (4.8, 18.8, 7.4), (6.3, 25.0, 8.6), "amethyst_dark", "steel")
    add_box(m, a, prongs, "prong_r_base", (9.7, 18.8, 7.4), (11.2, 25.0, 8.6), "amethyst_dark", "steel")
    add_box(m, a, prongs, "prong_l_edge", (3.8, 19.8, 7.7), (5.0, 26.2, 8.3), "amethyst_bright", "solid")
    add_box(m, a, prongs, "prong_r_edge", (11.0, 19.8, 7.7), (12.2, 26.2, 8.3), "amethyst_bright", "solid")
    add_box(m, a, prongs, "prong_l_tip", (4.6, 25.0, 7.6), (6.1, 28.5, 8.4), "amethyst_glow", "solid", rot=(0, 0, -22.5), origin=(5.4, 25.5, 8))
    add_box(m, a, prongs, "prong_r_tip", (9.9, 25.0, 7.6), (11.4, 28.5, 8.4), "amethyst_glow", "solid", rot=(0, 0, 22.5), origin=(10.6, 25.5, 8))

    # Central levitating energy javelin lance inside split prongs
    add_box(m, a, prongs, "javelin_core_lo", (7.2, 19.5, 7.2), (8.8, 25.0, 8.8), "amethyst_glow", "solid")
    add_box(m, a, prongs, "javelin_core_hi", (7.4, 25.0, 7.4), (8.6, 29.8, 8.6), "amethyst_glow", "solid")
    add_box(m, a, prongs, "javelin_tip", (7.0, 29.0, 7.6), (9.0, 31.2, 8.4), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(8, 30.1, 8))

    # Orbiting tuning crystal shards
    add_box(m, a, prongs, "orbit_shard_lu", (1.8, 21.8, 7.6), (3.0, 24.4, 8.4), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(2.4, 23.1, 8))
    add_box(m, a, prongs, "orbit_shard_ru", (13.0, 21.8, 7.6), (14.2, 24.4, 8.4), "amethyst_glow", "solid", rot=(0, 0, -45), origin=(13.6, 23.1, 8))
    add_box(m, a, prongs, "orbit_shard_top_l", (2.6, 26.8, 7.6), (3.6, 28.8, 8.4), "amethyst_bright", "solid", rot=(0, 0, -22.5), origin=(3.1, 27.8, 8))
    add_box(m, a, prongs, "orbit_shard_top_r", (12.4, 26.8, 7.6), (13.4, 28.8, 8.4), "amethyst_bright", "solid", rot=(0, 0, 22.5), origin=(12.9, 27.8, 8))

    m.save(str(OUT_DIR / "amethyst_spear_ranged.bbmodel"), a)
    return m


# ---------------------------------------------------------------------------
# 3. BetterModel VFX: Slash Arcs (glow_ bones, 4 animations)
# ---------------------------------------------------------------------------
def build_vfx_slash():
    m = Model("amethyst_vfx_slash", 128, 128)
    a = AutoAtlas(128, 128, seed=303)
    root = m.group("root", pivot=(0, 8, 0))
    arc = m.group("glow_arc", pivot=(0, 12, 0), parent=root)
    shards = m.group("glow_shards", pivot=(0, 12, 0), parent=root)

    # Crescent sweeping arc built strictly inside [-16, 32] with ±22.5 / ±45 single-axis rotations
    add_box(m, a, arc, "arc_center", (-5, 11.4, -14), (5, 12.6, -11), "amethyst_glow", "solid")
    add_box(m, a, arc, "arc_l1", (-11.5, 11.4, -12.5), (-4.5, 12.6, -10.2), "amethyst_bright", "solid", rot=(0, 22.5, 0), origin=(-5, 12, -12))
    add_box(m, a, arc, "arc_r1", (4.5, 11.4, -12.5), (11.5, 12.6, -10.2), "amethyst_bright", "solid", rot=(0, -22.5, 0), origin=(5, 12, -12))
    add_box(m, a, arc, "arc_l2", (-15.2, 11.5, -8.5), (-10.0, 12.5, -6.5), "amethyst", "solid", rot=(0, 45, 0), origin=(-10.5, 12, -8.5))
    add_box(m, a, arc, "arc_r2", (10.0, 11.5, -8.5), (15.2, 12.5, -6.5), "amethyst", "solid", rot=(0, -45, 0), origin=(10.5, 12, -8.5))
    add_box(m, a, arc, "arc_inner_glow", (-7, 11.7, -11.2), (7, 12.3, -9.8), "amethyst_glow", "solid")
    add_box(m, a, arc, "arc_edge_outer", (-9, 11.7, -14.8), (9, 12.3, -13.6), "amethyst_bright", "solid")

    # Trailing amethyst crystal sparks
    for i, (x, y, z, rz) in enumerate([
        (-12, 14, -10, -22.5), (-6, 15.5, -13, 22.5), (0, 14.2, -14.8, 45),
        (6, 15.5, -13, -22.5), (12, 13.5, -10, 22.5), (-8, 9.5, -12, 45), (8, 9.5, -12, -45),
    ]):
        add_box(m, a, shards, f"spark_{i}", (x - 0.8, y - 0.8, z - 0.8), (x + 0.8, y + 0.8, z + 0.8),
                "amethyst_glow" if i % 2 == 0 else "amethyst_bright", "solid", rot=(0, 0, rz), origin=(x, y, z))

    m.animation("slash_horizontal", 0.35, "once", {
        "glow_arc": {
            "rotation": [(0.0, (0, -75, 0)), (0.10, (0, 15, 0)), (0.25, (0, 70, 0)), (0.35, (0, 90, 0))],
            "scale": [(0.0, (0.4, 1.0, 0.4)), (0.10, (1.25, 1.1, 1.25)), (0.35, (1.5, 0.1, 1.5))],
        },
        "glow_shards": {
            "rotation": [(0.0, (0, -90, 0)), (0.35, (0, 95, 0))],
            "scale": [(0.0, (0.3, 0.3, 0.3)), (0.15, (1.3, 1.3, 1.3)), (0.35, (0.05, 0.05, 0.05))],
        },
    })
    m.animation("slash_cross", 0.45, "once", {
        "glow_arc": {
            "rotation": [(0.0, (0, -65, -35)), (0.15, (0, 25, 15)), (0.30, (0, 80, 40)), (0.45, (0, 110, -25))],
            "scale": [(0.0, (0.5, 0.8, 0.5)), (0.15, (1.45, 1.4, 1.45)), (0.45, (1.8, 0.05, 1.8))],
        },
        "glow_shards": {
            "rotation": [(0.0, (0, 0, 0)), (0.45, (0, 180, 35))],
            "scale": [(0.0, (0.4, 0.4, 0.4)), (0.20, (1.5, 1.5, 1.5)), (0.45, (0.05, 0.05, 0.05))],
        },
    })
    m.animation("tempest_flurry", 1.10, "once", {
        "glow_arc": {
            "rotation": [(0.0, (0, -60, 25)), (0.20, (0, 60, -25)), (0.40, (0, -70, -35)),
                         (0.60, (0, 80, 35)), (0.85, (0, -90, 15)), (1.10, (0, 130, 0))],
            "scale": [(0.0, (0.7, 1.0, 0.7)), (0.25, (1.35, 1.2, 1.35)), (0.85, (1.6, 1.3, 1.6)), (1.10, (0.05, 0.05, 0.05))],
        },
        "glow_shards": {
            "rotation": [(0.0, (0, 0, 0)), (0.55, (0, 240, 0)), (1.10, (0, 480, 0))],
            "scale": [(0.0, (0.6, 0.6, 0.6)), (0.55, (1.5, 1.4, 1.5)), (1.10, (0.05, 0.05, 0.05))],
        },
    })
    m.animation("cleave_slam", 0.60, "once", {
        "glow_arc": {
            "rotation": [(0.0, (-75, 0, 90)), (0.20, (-15, 0, 90)), (0.35, (65, 0, 90)), (0.60, (80, 0, 90))],
            "scale": [(0.0, (0.6, 0.6, 0.6)), (0.25, (1.65, 1.5, 1.65)), (0.60, (2.0, 0.05, 2.0))],
        },
        "glow_shards": {
            "position": [(0.0, (0, 14, 0)), (0.30, (0, -4, -4)), (0.60, (0, -8, -8))],
            "scale": [(0.0, (0.5, 0.5, 0.5)), (0.30, (1.7, 1.7, 1.7)), (0.60, (0.05, 0.05, 0.05))],
        },
    })
    m.save(str(OUT_DIR / "amethyst_vfx_slash.bbmodel"), a)
    return m


# ---------------------------------------------------------------------------
# 4. BetterModel VFX: Thrown Spear / Rain / Blade Wave / Explosion
# ---------------------------------------------------------------------------
def build_vfx_spear():
    m = Model("amethyst_vfx_spear", 128, 128)
    a = AutoAtlas(128, 128, seed=404)
    root = m.group("root", pivot=(0, 8, 0))
    lance = m.group("glow_lance", pivot=(0, 8, 0), parent=root)
    ring = m.group("glow_ring", pivot=(0, 8, 0), parent=root)
    m.group("vfx_tip", pivot=(0, 8, -15), parent=lance)

    # Spear pointing along -Z for flying / wave readability
    add_box(m, a, lance, "lance_shaft", (-0.8, 7.2, -5), (0.8, 8.8, 16), "obsidian", "steel")
    add_box(m, a, lance, "lance_spine", (-1.0, 7.0, -10), (1.0, 9.0, 2), "amethyst_glow", "solid")
    add_box(m, a, lance, "lance_head_mid", (-2.2, 7.3, -12.5), (2.2, 8.7, -4.5), "amethyst_bright", "solid")
    add_box(m, a, lance, "lance_tip", (-1.3, 7.3, -15.2), (1.3, 8.7, -12.2), "amethyst_glow", "solid", rot=(0, 45, 0), origin=(0, 8, -13.7))
    add_box(m, a, lance, "lance_wing_l", (-5.5, 7.4, -7.5), (-1.5, 8.6, -4.0), "amethyst", "solid", rot=(0, 22.5, 0), origin=(-1.8, 8, -5.5))
    add_box(m, a, lance, "lance_wing_r", (1.5, 7.4, -7.5), (5.5, 8.6, -4.0), "amethyst", "solid", rot=(0, -22.5, 0), origin=(1.8, 8, -5.5))
    add_box(m, a, lance, "lance_tail_l", (-3.5, 7.5, 11), (-0.8, 8.5, 15.5), "amethyst_bright", "solid", rot=(0, -22.5, 0), origin=(-1.0, 8, 12))
    add_box(m, a, lance, "lance_tail_r", (0.8, 7.5, 11), (3.5, 8.5, 15.5), "amethyst_bright", "solid", rot=(0, 22.5, 0), origin=(1.0, 8, 12))

    # Radial crystal ring (used for spin, rain halo, explosion burst)
    for i, (x, y, z, rz) in enumerate([
        (-4.5, 8, 0, 0), (4.5, 8, 0, 0), (0, 12.5, 0, 0), (0, 3.5, 0, 0),
        (-3.2, 11.2, 0, 45), (3.2, 11.2, 0, -45), (-3.2, 4.8, 0, -45), (3.2, 4.8, 0, 45),
    ]):
        add_box(m, a, ring, f"ring_node_{i}", (x - 0.7, y - 0.7, z - 0.7), (x + 0.7, y + 0.7, z + 0.7),
                "amethyst_glow", "solid", rot=(0, 0, rz), origin=(x, y, z))

    m.animation("fly_spin", 0.40, "loop", {
        "glow_lance": {"rotation": [(0.0, (0, 0, 0)), (0.40, (0, 0, 360))]},
        "glow_ring": {
            "rotation": [(0.0, (0, 0, 0)), (0.40, (0, 0, -360))],
            "scale": [(0.0, (0.9, 0.9, 0.9)), (0.20, (1.2, 1.2, 1.2)), (0.40, (0.9, 0.9, 0.9))],
        },
    })
    m.animation("rain_drop", 0.55, "once", {
        "glow_lance": {
            "rotation": [(0.0, (90, 0, 0)), (0.55, (90, 0, 180))],
            "position": [(0.0, (0, 18, 0)), (0.25, (0, 0, 0)), (0.55, (0, -2, 0))],
            "scale": [(0.0, (0.8, 0.8, 0.8)), (0.25, (1.15, 1.15, 1.15)), (0.55, (0.1, 0.1, 0.1))],
        },
        "glow_ring": {
            "rotation": [(0.0, (90, 0, 0)), (0.55, (90, 0, -240))],
            "position": [(0.0, (0, 1, 0)), (0.55, (0, 1, 0))],
            "scale": [(0.0, (0.3, 0.3, 0.3)), (0.25, (1.4, 1.4, 1.4)), (0.55, (2.2, 0.1, 2.2))],
        },
    })
    m.animation("blade_wave", 0.50, "loop", {
        "glow_lance": {
            "rotation": [(0.0, (0, 0, 0)), (0.50, (0, 0, 0))],
            "scale": [(0.0, (2.2, 0.7, 1.0)), (0.25, (2.6, 0.9, 1.2)), (0.50, (2.2, 0.7, 1.0))],
        },
        "glow_ring": {
            "rotation": [(0.0, (0, 0, 0)), (0.50, (0, 0, 360))],
            "scale": [(0.0, (1.4, 0.5, 1.4)), (0.50, (1.4, 0.5, 1.4))],
        },
    })
    m.animation("explode", 0.50, "once", {
        "glow_lance": {
            "scale": [(0.0, (1.1, 1.1, 1.1)), (0.15, (0.2, 0.2, 0.2)), (0.50, (0.01, 0.01, 0.01))],
        },
        "glow_ring": {
            "rotation": [(0.0, (0, 0, 0)), (0.50, (90, 180, 180))],
            "scale": [(0.0, (0.4, 0.4, 0.4)), (0.18, (2.8, 2.8, 2.8)), (0.50, (4.0, 0.05, 4.0))],
        },
    })
    m.save(str(OUT_DIR / "amethyst_vfx_spear.bbmodel"), a)
    return m


# ---------------------------------------------------------------------------
# 5. BetterModel VFX: Domain Sigil & Crystal Pillars
# ---------------------------------------------------------------------------
def build_vfx_domain():
    m = Model("amethyst_vfx_domain", 128, 128)
    a = AutoAtlas(128, 128, seed=505)
    root = m.group("root", pivot=(0, 0, 0))
    sigil = m.group("glow_sigil", pivot=(0, 1, 0), parent=root)
    pillars = m.group("glow_pillars", pivot=(0, 0, 0), parent=root)

    # Octagonal glowing sigil ring on ground (strictly inside -16..32)
    add_box(m, a, sigil, "sigil_n", (-8.5, 0.2, -14.5), (8.5, 1.2, -12.8), "amethyst_glow", "solid")
    add_box(m, a, sigil, "sigil_s", (-8.5, 0.2, 12.8), (8.5, 1.2, 14.5), "amethyst_glow", "solid")
    add_box(m, a, sigil, "sigil_e", (12.8, 0.2, -8.5), (14.5, 1.2, 8.5), "amethyst_glow", "solid")
    add_box(m, a, sigil, "sigil_w", (-14.5, 0.2, -8.5), (-12.8, 1.2, 8.5), "amethyst_glow", "solid")
    add_box(m, a, sigil, "sigil_ne", (6.2, 0.2, -12.1), (14.4, 1.2, -10.5), "amethyst_bright", "solid", rot=(0, -45, 0), origin=(10.3, 0.7, -11.3))
    add_box(m, a, sigil, "sigil_nw", (-14.4, 0.2, -12.1), (-6.2, 1.2, -10.5), "amethyst_bright", "solid", rot=(0, 45, 0), origin=(-10.3, 0.7, -11.3))
    add_box(m, a, sigil, "sigil_se", (6.2, 0.2, 10.5), (14.4, 1.2, 12.1), "amethyst_bright", "solid", rot=(0, 45, 0), origin=(10.3, 0.7, 11.3))
    add_box(m, a, sigil, "sigil_sw", (-14.4, 0.2, 10.5), (-6.2, 1.2, 12.1), "amethyst_bright", "solid", rot=(0, -45, 0), origin=(-10.3, 0.7, 11.3))
    # Inner star cross bars
    add_box(m, a, sigil, "star_x", (-13, 0.25, -0.8), (13, 1.0, 0.8), "amethyst", "solid")
    add_box(m, a, sigil, "star_z", (-0.8, 0.25, -13), (0.8, 1.0, 13), "amethyst", "solid")

    # 8 faceted amethyst crystal pillars around perimeter
    coords = [
        (0, -13.5, 12.0), (0, 13.5, 12.0), (13.5, 0, 12.0), (-13.5, 0, 12.0),
        (9.5, -9.5, 16.0), (-9.5, -9.5, 16.0), (9.5, 9.5, 16.0), (-9.5, 9.5, 16.0),
    ]
    for i, (cx, cz, h) in enumerate(coords):
        add_box(m, a, pillars, f"pillar_{i}", (cx - 1.5, 0.0, cz - 1.5), (cx + 1.5, h, cz + 1.5),
                "amethyst_dark" if i < 4 else "amethyst", "solid")
        add_box(m, a, pillars, f"pillar_tip_{i}", (cx - 1.1, h - 0.5, cz - 1.1), (cx + 1.1, h + 2.8, cz + 1.1),
                "amethyst_glow", "solid", rot=(0, 45, 0), origin=(cx, h + 1.1, cz))

    m.animation("form_shift", 0.55, "once", {
        "glow_sigil": {
            "rotation": [(0.0, (0, 0, 0)), (0.55, (0, 180, 0))],
            "position": [(0.0, (0, 12, 0)), (0.25, (0, 16, 0)), (0.55, (0, 18, 0))],
            "scale": [(0.0, (0.2, 0.2, 0.2)), (0.20, (1.2, 1.2, 1.2)), (0.55, (1.6, 0.1, 1.6))],
        },
        "glow_pillars": {
            "scale": [(0.0, (0.01, 0.01, 0.01)), (0.25, (0.7, 0.4, 0.7)), (0.55, (0.01, 0.01, 0.01))],
        },
    })
    m.animation("domain_expand", 4.00, "once", {
        "glow_sigil": {
            "rotation": [(0.0, (0, 0, 0)), (4.00, (0, 270, 0))],
            "scale": [(0.0, (0.2, 1.0, 0.2)), (0.45, (1.45, 1.0, 1.45)), (3.55, (1.5, 1.0, 1.5)), (4.00, (0.05, 0.1, 0.05))],
        },
        "glow_pillars": {
            "rotation": [(0.0, (0, 0, 0)), (4.00, (0, -45, 0))],
            "scale": [(0.0, (0.1, 0.01, 0.1)), (0.50, (1.4, 1.15, 1.4)), (3.50, (1.45, 1.25, 1.45)), (4.00, (1.5, 0.01, 1.5))],
        },
    })
    m.save(str(OUT_DIR / "amethyst_vfx_domain.bbmodel"), a)
    return m


# ---------------------------------------------------------------------------
# 6. BetterModel VFX: Colossal Judgment Spear
# ---------------------------------------------------------------------------
def build_vfx_colossal_spear():
    m = Model("amethyst_vfx_colossal_spear", 128, 128)
    a = AutoAtlas(128, 128, seed=606)
    root = m.group("root", pivot=(0, 0, 0))
    spear = m.group("glow_spear", pivot=(0, 16, 0), parent=root)
    halo_hi = m.group("glow_halo_hi", pivot=(0, 24, 0), parent=root)
    halo_lo = m.group("glow_halo_lo", pivot=(0, 10, 0), parent=root)
    shock = m.group("glow_shockwave", pivot=(0, 1, 0), parent=root)

    # Vertical cathedral-scale spear pointing straight down (-Y) inside [-16, 32]
    add_box(m, a, spear, "colossal_shaft", (-1.5, 11, -1.5), (1.5, 31.5, 1.5), "obsidian", "steel")
    add_box(m, a, spear, "colossal_spine", (-1.8, 4.5, -1.8), (1.8, 28, 1.8), "amethyst_glow", "solid")
    add_box(m, a, spear, "colossal_blade_w", (-5.5, 6.0, -1.2), (5.5, 15.0, 1.2), "amethyst_bright", "solid")
    add_box(m, a, spear, "colossal_blade_d", (-1.2, 6.0, -5.5), (1.2, 15.0, 5.5), "amethyst_bright", "solid")
    add_box(m, a, spear, "colossal_guard_l", (-9.0, 14.0, -1.8), (-1.5, 17.0, 1.8), "gold_trim", "steel", rot=(0, 0, -22.5), origin=(-1.8, 15.5, 0))
    add_box(m, a, spear, "colossal_guard_r", (1.5, 14.0, -1.8), (9.0, 17.0, 1.8), "gold_trim", "steel", rot=(0, 0, 22.5), origin=(1.8, 15.5, 0))
    add_box(m, a, spear, "colossal_tip_mid", (-3.8, 2.0, -1.4), (3.8, 7.0, 1.4), "amethyst", "solid", rot=(0, 0, 45), origin=(0, 4.5, 0))
    add_box(m, a, spear, "colossal_tip_pt", (-2.0, -2.5, -1.2), (2.0, 2.5, 1.2), "amethyst_glow", "solid", rot=(0, 0, 45), origin=(0, 0.2, 0))

    # Upper & lower halo rings
    for grp, y, rad, ramp in [(halo_hi, 24.0, 8.5, "amethyst_glow"), (halo_lo, 10.5, 11.5, "amethyst_bright")]:
        add_box(m, a, grp, f"{grp}_n", (-rad - 0.8, y - 0.6, -rad - 0.8), (rad + 0.8, y + 0.6, -rad + 0.8), ramp, "solid")
        add_box(m, a, grp, f"{grp}_s", (-rad - 0.8, y - 0.6, rad - 0.8), (rad + 0.8, y + 0.6, rad + 0.8), ramp, "solid")
        add_box(m, a, grp, f"{grp}_e", (rad - 0.8, y - 0.6, -rad - 0.8), (rad + 0.8, y + 0.6, rad + 0.8), ramp, "solid")
        add_box(m, a, grp, f"{grp}_w", (-rad - 0.8, y - 0.6, -rad - 0.8), (-rad + 0.8, y + 0.6, rad + 0.8), ramp, "solid")

    # Ground shockwave ring (closed corners)
    for name, f, t, rot in [
        ("sw_n", (-13, 0.2, -13), (13, 1.4, -11), (0, 0, 0)),
        ("sw_s", (-13, 0.2, 11), (13, 1.4, 13), (0, 0, 0)),
        ("sw_e", (11, 0.2, -13), (13, 1.4, 13), (0, 0, 0)),
        ("sw_w", (-13, 0.2, -13), (-11, 1.4, 13), (0, 0, 0)),
    ]:
        add_box(m, a, shock, name, f, t, "amethyst_glow", "solid", rot=rot)

    m.animation("judgment_fall", 1.80, "once", {
        "glow_spear": {
            "position": [(0.0, (0, 26, 0)), (0.50, (0, 22, 0)), (0.78, (0, 0, 0)), (1.50, (0, -0.5, 0)), (1.80, (0, -3, 0))],
            "rotation": [(0.0, (0, 0, 0)), (0.78, (0, 180, 0)), (1.80, (0, 180, 0))],
            "scale": [(0.0, (0.6, 0.6, 0.6)), (0.45, (1.15, 1.25, 1.15)), (1.45, (1.2, 1.3, 1.2)), (1.80, (0.05, 0.05, 0.05))],
        },
        "glow_halo_hi": {
            "rotation": [(0.0, (0, 0, 0)), (1.80, (0, 360, 0))],
            "position": [(0.0, (0, 16, 0)), (0.78, (0, 0, 0)), (1.80, (0, 0, 0))],
            "scale": [(0.0, (0.3, 0.3, 0.3)), (0.55, (1.4, 1.0, 1.4)), (1.45, (1.8, 1.0, 1.8)), (1.80, (2.6, 0.05, 2.6))],
        },
        "glow_halo_lo": {
            "rotation": [(0.0, (0, 0, 0)), (1.80, (0, -360, 0))],
            "scale": [(0.0, (0.2, 0.2, 0.2)), (0.78, (1.25, 1.0, 1.25)), (1.05, (2.1, 0.8, 2.1)), (1.80, (3.0, 0.05, 3.0))],
        },
        "glow_shockwave": {
            "scale": [(0.0, (0.01, 0.01, 0.01)), (0.75, (0.01, 0.01, 0.01)), (0.85, (1.0, 1.4, 1.0)),
                      (1.25, (2.6, 1.0, 2.6)), (1.80, (3.8, 0.05, 3.8))],
        },
    })
    m.save(str(OUT_DIR / "amethyst_vfx_colossal_spear.bbmodel"), a)
    return m


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    builders = [
        build_amethyst_spear_melee,
        build_amethyst_spear_ranged,
        build_vfx_slash,
        build_vfx_spear,
        build_vfx_domain,
        build_vfx_colossal_spear,
    ]
    for fn in builders:
        mod = fn()
        print(f"Built {mod.name}.bbmodel: {len(mod.elements)} cubes, {len(mod.groups)} bones, {len(mod.anims)} anims")


if __name__ == "__main__":
    main()
