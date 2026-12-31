#!/usr/bin/env python3
"""build_watchers_vfx.py — 6 BetterModel VFX Rigs for [Class Pack] The Watcher's Shield.

100% original procedural geometry & anti-aliased RGBA sprite atlases (512x512 + _e.png).
Zero-Premium BetterModel 3.10.0 compatible: <= 24 bones per rig, <= 80 cubes, 20 TPS keyframe snap.
Every sprite uses crisp dark-ink borders so dark obsidian AND daylight snow (220,234,232) stay sharp.

Models:
  1. ws_vfx_shields.bbmodel      — 4 articulated tower shields (idle_orbit, ward_orbit, rift_shift, rift_thrust)
  2. ws_vfx_perihelion.bbmodel   — Hurled tower shield trail + upward white-cyan cone explosion
  3. ws_vfx_ward.bbmodel         — 3 orbiting cyan-blue crescent slashes + undulating discharge wave
  4. ws_vfx_singularity.bbmodel  — 12-sided iridescent spectral polygon ring + vortex + 4 sentinels + lightning arcs
  5. ws_vfx_lurker_beam.bbmodel  — Amber charge orb + long white-core/orange-aura rectangular laser beam
  6. ws_vfx_awakening.bbmodel    — 4-point starburst rift + giant teal-framed All-in-One Eye (4 legs) + void vortex
  + ws_vfx_light_bg_compare.png  — Daylight snow contrast check across all 6 VFX rigs
"""
import base64
import io
import json
import math
import shutil
import sys
import uuid as _uuid
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / ".agents" / "skills" / "mc-classpack-recreation" / "scripts"))
import bbmodel_studio as studio  # noqa: E402

PACK_DIR = Path(__file__).resolve().parents[1]
MODELS_DIR = PACK_DIR / "models"
BM_DIR = PACK_DIR / "BetterModel" / "models"
RENDERS_DIR = PACK_DIR / "renders"

# Palette
INK = np.array([9.0, 10.0, 16.0])
STEEL_DK = np.array([40.0, 48.0, 64.0])
STEEL_MD = np.array([76.0, 88.0, 112.0])
STEEL_LT = np.array([139.0, 155.0, 184.0])
INDIGO_DK = np.array([22.0, 14.0, 38.0])
INDIGO_MD = np.array([58.0, 31.0, 93.0])
VIOLET = np.array([124.0, 58.0, 237.0])
MAGENTA = np.array([218.0, 72.0, 188.0])
CRIMSON = np.array([184.0, 29.0, 36.0])
ORANGE = np.array([255.0, 122.0, 0.0])
AMBER = np.array([255.0, 209.0, 102.0])
GOLD_WHITE = np.array([255.0, 245.0, 168.0])
BLUE_DK = np.array([20.0, 82.0, 210.0])
CYAN = np.array([76.0, 232.0, 255.0])
ICE = np.array([200.0, 250.0, 255.0])
WHITE = np.array([255.0, 255.0, 255.0])
TEAL_DK = np.array([15.0, 76.0, 76.0])
TEAL = np.array([20.0, 184.0, 166.0])
TEAL_LT = np.array([94.0, 234.0, 212.0])


def uid():
    return str(_uuid.uuid4())


def _mix(c0, c1, t):
    t = np.clip(t, 0.0, 1.0)[..., None]
    return c0 * (1.0 - t) + c1 * t


def _grid(size):
    lin = np.linspace(-1.0, 1.0, size, dtype=np.float32)
    yy, xx = np.meshgrid(lin, lin, indexing="ij")
    return xx, yy, np.hypot(xx, yy), np.arctan2(yy, xx)


class SpriteAtlas512:
    def __init__(self, w=512, h=512):
        self.w, self.h = w, h
        self.img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.emit = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self._x = 2
        self._y = 2
        self._row_h = 0

    def put_sprite(self, arr_rgba, emit_lum=105):
        sh, sw = arr_rgba.shape[:2]
        if self._x + sw + 2 > self.w:
            self._x = 2
            self._y += self._row_h + 2
            self._row_h = 0
        if self._y + sh + 2 > self.h:
            raise RuntimeError(f"Atlas overflow placing {sw}x{sh} at ({self._x},{self._y})")
        x0, y0 = self._x, self._y
        self._x += sw + 2
        self._row_h = max(self._row_h, sh)
        self.img.paste(Image.fromarray(arr_rgba.astype(np.uint8), "RGBA"), (x0, y0))
        lum = 0.299 * arr_rgba[:, :, 0] + 0.587 * arr_rgba[:, :, 1] + 0.114 * arr_rgba[:, :, 2]
        em = np.zeros_like(arr_rgba)
        mask = (arr_rgba[:, :, 3] > 28) & (lum >= emit_lum)
        em[mask] = arr_rgba[mask]
        self.emit.paste(Image.fromarray(em.astype(np.uint8), "RGBA"), (x0, y0))
        return [x0, y0, x0 + sw, y0 + sh]

    def save_pair(self, png_path):
        self.img.save(png_path)
        self.emit.save(str(png_path).replace(".png", "_e.png"))

    def png_b64(self):
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return base64.b64encode(buf.getvalue()).decode("ascii")


# ---------------------------------------------------------------------------
# Procedural Sprite Painters (Original, crisp dark-ink outlines)
# ---------------------------------------------------------------------------
def paint_shield_face(w=64, h=128):
    """Sculpted Watcher's Tower Shield front plate: steel/indigo kite shape, Eye, astrolabe cross-circle."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    # Kite profile: broad upper shoulders, tapers smoothly to sharp bottom point
    half_w = np.where(yy < 0.42, 0.92 - 0.12 * np.abs(yy - 0.22), np.maximum(0.04, 0.90 * (np.maximum(0.0, 1.0 - (yy - 0.42) / 0.58) ** 0.78)))
    d = np.abs(xx)
    inside = (d <= half_w) & (yy >= 0.03) & (yy <= 0.97)
    outer_ink = inside & ((d >= half_w - 0.10) | (yy <= 0.065) | (yy >= 0.94))
    silver_rim = inside & (~outer_ink) & ((d >= half_w - 0.18) | (yy <= 0.10))

    col = _mix(INDIGO_DK, INDIGO_MD, np.clip(1.0 - np.abs(xx) * 0.9, 0.0, 1.0))
    # Inverted V chevron armor plates
    v1 = np.abs((yy - 0.48) - np.abs(xx) * 0.22) < 0.025
    v2 = np.abs((yy - 0.62) - np.abs(xx) * 0.24) < 0.022
    col = np.where((inside & (v1 | v2))[..., None], STEEL_LT, col)
    # Embossed lower diamond Watcher seal + slender vertical ward line
    d_ast = np.abs(xx) * 1.15 + np.abs((yy - 0.67) * 2.2)
    ast_ring = ((np.abs(d_ast - 0.44) < 0.065) | ((np.abs(xx) < 0.05) & (d_ast < 0.48)) | ((np.abs(yy - 0.67) < 0.022) & (d_ast < 0.56)))
    ast_core = d_ast < 0.14
    col = np.where((inside & ast_ring)[..., None], STEEL_LT, col)
    col = np.where((inside & ast_core)[..., None], AMBER, col)

    # Upper glowing Eldritch Eye with vertical obsidian slit pupil
    ex, ey = xx / 0.36, (yy - 0.26) / 0.115
    er = np.hypot(ex, ey)
    eye_frame = (er >= 0.92) & (er <= 1.24)
    eye_glow = er < 0.92
    eye_slit = (np.abs(ex) < 0.20) & (np.abs(ey) < 0.72)
    col = np.where((inside & eye_frame)[..., None], INK, col)
    eye_col = _mix(GOLD_WHITE, ORANGE, np.clip(er * 1.1, 0.0, 1.0))
    eye_col = _mix(eye_col, CRIMSON, np.clip((er - 0.62) * 3.0, 0.0, 1.0))
    col = np.where((inside & eye_glow)[..., None], eye_col, col)
    col = np.where((inside & eye_slit)[..., None], INK, col)

    col = np.where(silver_rim[..., None], STEEL_MD, col)
    col = np.where(outer_ink[..., None], INK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 255, 0).astype(np.uint8)
    return out


def paint_shield_wing(w=48, h=80):
    """Articulated bat-like steel/indigo wing panel attached to sides of each tower shield."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    scallop = 0.18 * np.abs(np.sin(yy * math.pi * 2.5))
    edge_x = 0.96 - 0.55 * (yy ** 1.1) - scallop * 0.6
    inside = (xx <= edge_x) & (yy >= 0.04) & (yy <= 0.96)
    ink = inside & ((xx >= edge_x - 0.10) | (xx <= 0.08) | (yy <= 0.09) | (yy >= 0.91))
    rib = inside & (np.abs(yy - 0.35) < 0.045) | inside & (np.abs(yy - 0.68) < 0.04)
    col = _mix(STEEL_MD, INDIGO_MD, np.clip(xx * 1.15, 0.0, 1.0))
    col = np.where(rib[..., None], STEEL_LT, col)
    col = np.where(ink[..., None], INK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 255, 0).astype(np.uint8)
    return out


def paint_steel_panel(w=48, h=48, glowing=False, color=ORANGE):
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    border = (xx < 0.10) | (xx > 0.90) | (yy < 0.10) | (yy > 0.90)
    if glowing:
        d = np.hypot(xx - 0.5, yy - 0.5)
        col = _mix(WHITE, color, np.clip(d * 1.65, 0.0, 1.0))
    else:
        col = np.where(((xx + yy * 0.5) < 0.65)[..., None], STEEL_LT, STEEL_MD)
        col = np.where(((xx + yy) > 1.45)[..., None], STEEL_DK, col)
    col = np.where(border[..., None], INK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = 255
    return out


def paint_cyan_blade(w=48, h=112):
    """Retractable icy-cyan Rift Ripper energy spear tip with crisp dark-blue ink rim."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    half_w = np.clip(0.04 + 0.86 * (yy ** 0.72), 0.0, 0.92)
    d = np.abs(xx)
    inside = (d <= half_w) & (yy > 0.02)
    ink = inside & (d >= half_w - 0.11)
    core = np.exp(-((d / np.maximum(0.08, half_w * 0.36)) ** 2))
    col = _mix(BLUE_DK, CYAN, np.clip(1.0 - d / np.maximum(0.05, half_w), 0.0, 1.0))
    col = _mix(col, WHITE, np.clip(core * (1.1 - yy * 0.55), 0.0, 1.0))
    col = np.where(ink[..., None], INK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 250, 0).astype(np.uint8)
    return out


def paint_cyan_thrust_ribbon(w=160, h=56):
    """Translucent wide cyan-teal frontal thrust ribbon for Rift Ripper."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    taper = np.clip(1.0 - (xx - 0.15) ** 2 * 1.15, 0.0, 1.0) * np.clip(xx * 5.0, 0.0, 1.0)
    env = np.abs(yy) <= (0.82 * taper)
    core = np.exp(-((yy / np.maximum(0.08, 0.36 * taper)) ** 2))
    rim = env & (np.abs(yy) >= 0.68 * taper)
    col = _mix(TEAL, CYAN, np.clip(core * 0.8 + (1.0 - xx) * 0.4, 0.0, 1.0))
    col = _mix(col, WHITE, np.clip(core * (1.0 - xx * 0.6) * 0.85, 0.0, 1.0))
    col = np.where(rim[..., None], INK, col)
    alpha = np.where(env, (130.0 + 115.0 * core) * np.maximum(0.25, taper), 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_ward_crescent(size=220):
    """Smooth electric cyan/violet/amber orbiting ward crescent arc without broken dotted tails."""
    _, _, r, ang = _grid(size)
    rel = (ang + math.pi * 0.5 + math.pi) % (2.0 * math.pi) - math.pi
    half = math.radians(84.0)
    t = rel / half
    in_arc = np.abs(t) <= 1.0
    u = np.clip((t + 1.0) * 0.5, 0.0, 1.0)
    taper = np.where(in_arc, (np.maximum(0.0, np.sin(u * math.pi)) ** 0.38) * (0.48 + 0.52 * u), 0.0)
    w_arc = 0.32 * taper
    r_mid = 0.74
    dist = np.abs(r - r_mid)
    inside = (dist <= w_arc * 0.58) & (taper > 0.09)
    pos = np.clip((r - (r_mid - w_arc * 0.58)) / np.maximum(0.04, w_arc * 1.16), 0.0, 1.0)
    edge = np.exp(-(((pos - 0.5) / 0.48) ** 4))
    col = _mix(INDIGO_MD, VIOLET, np.clip(pos * 1.2, 0.0, 1.0))
    col = _mix(col, BLUE_DK, np.clip((pos - 0.15) * 1.4, 0.0, 1.0))
    col = _mix(col, CYAN, np.clip((pos - 0.38) * 1.7, 0.0, 1.0))
    # Subtle warm amber-gold Watcher energy thread weaving along the crescent spine
    gold_thread = np.exp(-((pos - (0.58 + 0.10 * np.sin(u * math.pi * 3.0))) / 0.075) ** 2)
    col = _mix(col, AMBER, np.clip(gold_thread * 0.72 * u, 0.0, 1.0))
    col = _mix(col, WHITE, np.clip((pos - 0.74) * 3.2 * (0.35 + 0.65 * u), 0.0, 1.0))
    rim = inside & ((pos < 0.10) | (pos > 0.91))
    col = np.where(rim[..., None], _mix(INDIGO_DK, BLUE_DK, np.full_like(pos, 0.30)), col)
    alpha = np.where(inside, np.clip((185.0 + 68.0 * edge) * (taper ** 0.28), 0.0, 250.0), 0.0)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_energy_wave_wall(w=128, h=48, col_bot=INDIGO_DK, col_mid=VIOLET, col_top=CYAN, gold_crown=False):
    """Cosmic eldritch rune band with varied diamond/chevron Watcher glyphs & optional bespoke amber-gold crown."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    crest = 0.14 if gold_crown else 0.18
    inside = (yy >= crest) & (yy <= 0.96)
    ry = np.clip((yy - crest) / (0.96 - crest), 0.0, 1.0)
    top_rim = (ry >= 0.0) & (ry < 0.08)
    bot_rim = ry > 0.90
    glow_band = np.exp(-((ry - 0.16) / 0.10) ** 2)
    # Varied Watcher runes: alternating diamonds, V-chevrons, and glowing eye pips (NO barcode!)
    cell = (xx * 4.0) % 1.0
    cx = cell - 0.5
    cy = ry - 0.52
    diamond = (np.abs(np.abs(cx * 2.2) + np.abs(cy * 2.4) - 0.42) < 0.085) & (xx * 4.0 % 2.0 < 1.0)
    eye_pip = (np.hypot(cx * 3.0, cy * 4.0) < 0.20) & (xx * 4.0 % 2.0 < 1.0)
    chev = (np.abs(np.abs(cx * 2.6) - (0.32 - cy * 1.6)) < 0.08) & (ry > 0.30) & (ry < 0.74) & (xx * 4.0 % 2.0 >= 1.0)
    band_trim = np.abs(ry - 0.28) < 0.032
    col = _mix(col_bot, col_mid, np.clip(1.0 - ry * 0.85, 0.0, 1.0))
    col = _mix(col, col_top, np.clip(glow_band * 0.90, 0.0, 1.0))
    rune_col = GOLD_WHITE if gold_crown else _mix(col_top, AMBER, np.full_like(ry, 0.52))
    col = np.where((diamond | chev)[..., None], rune_col, col)
    col = np.where(eye_pip[..., None], ORANGE, col)
    col = np.where(band_trim[..., None], AMBER if gold_crown else col_top, col)
    if gold_crown:
        crown_bar = (ry >= 0.06) & (ry < 0.14)
        col = np.where(crown_bar[..., None], AMBER, col)
        mid_bar = (ry > 0.78) & (ry < 0.85)
        col = np.where(mid_bar[..., None], CYAN, col)
    col = np.where((top_rim | bot_rim)[..., None], INDIGO_DK, col)
    rune_mask = diamond | chev | eye_pip | band_trim
    alpha = np.where(inside, np.clip(130.0 + 90.0 * glow_band + 100.0 * rune_mask + 65.0 * (top_rim | bot_rim), 0.0, 248.0), 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_singularity_core(size=64):
    """Ominous obsidian-violet Singularity core cube with glowing diamond Watcher Eye rune (NO play button)."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, size), np.linspace(-1.0, 1.0, size), indexing="ij")
    edge = (np.abs(xx) > 0.84) | (np.abs(yy) > 0.84)
    inner_bezel = (np.abs(xx) > 0.72) | (np.abs(yy) > 0.72)
    diam = np.abs(xx) + np.abs(yy)
    ring = (diam > 0.54) & (diam < 0.70)
    r = np.hypot(xx * 1.15, yy * 0.90)
    slit = (np.abs(xx) < 0.14) & (np.abs(yy) < 0.44)
    col = _mix(VIOLET, INDIGO_DK, np.clip(np.hypot(xx, yy) * 1.15, 0.0, 1.0))
    eye_col = _mix(GOLD_WHITE, ORANGE, np.clip(r * 1.45, 0.0, 1.0))
    eye_col = _mix(eye_col, CRIMSON, np.clip((r - 0.36) * 3.0, 0.0, 1.0))
    col = np.where((diam < 0.54)[..., None], eye_col, col)
    col = np.where(slit[..., None], INK, col)
    col = np.where(ring[..., None], CYAN, col)
    col = np.where(inner_bezel[..., None], INDIGO_MD, col)
    col = np.where(edge[..., None], INK, col)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = 255
    return out


def paint_spectral_ring_disc(size=248):
    """Singularity 12-sided eldritch event-horizon disc: void-indigo -> royal violet -> electric cyan -> amber-gold edge."""
    _, _, r, ang = _grid(size)
    n_sides = 12
    sector = ((ang + math.pi) % (2.0 * math.pi / n_sides)) - (math.pi / n_sides)
    rp = r * np.cos(sector) / math.cos(math.pi / n_sides)
    band_ink_out = (rp > 0.925) & (rp <= 0.96)
    band_gold = np.exp(-((rp - 0.895) / 0.028) ** 2)
    band_cyan = np.exp(-((rp - 0.835) / 0.032) ** 2)
    band_violet = np.exp(-((rp - 0.765) / 0.042) ** 2)
    band_ink_in = (rp > 0.705) & (rp <= 0.73)
    inner_field = np.where(rp < 0.725, 0.48 * (0.42 + 0.58 * rp), 0.0)

    col = _mix(INDIGO_DK, INDIGO_MD, np.clip(rp * 1.1, 0.0, 1.0))
    col = _mix(col, VIOLET, np.clip(band_violet * 1.15, 0.0, 1.0))
    col = _mix(col, CYAN, np.clip(band_cyan * 0.85, 0.0, 1.0))
    col = _mix(col, ORANGE, np.clip(band_gold * 1.15, 0.0, 1.0))
    col = _mix(col, GOLD_WHITE, np.clip((band_gold - 0.62) * 2.4, 0.0, 1.0))
    col = np.where((band_ink_out | band_ink_in)[..., None], INDIGO_DK, col)

    alpha = np.where(rp <= 0.965, np.maximum.reduce([
        inner_field * 190.0,
        band_violet * 240.0,
        band_cyan * 235.0,
        band_gold * 255.0,
        (band_ink_out | band_ink_in).astype(np.float32) * 235.0,
    ]), 0.0)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_void_vortex_disc(size=220, with_pinwheel=False):
    """Swirling void-indigo & violet spiral vortex disc; optional crimson-gold 4-blade pinwheel for Awakening."""
    _, _, r, ang = _grid(size)
    swirl = 0.5 + 0.5 * np.sin(ang * 4.0 + r * 10.5)
    core_hole = r < 0.14
    col = _mix(INDIGO_DK, VIOLET, np.clip(swirl * (1.0 - r * 0.45), 0.0, 1.0))
    col = _mix(col, MAGENTA, np.clip((swirl - 0.58) * 1.8 * (1.0 - r * 0.6), 0.0, 1.0))
    if with_pinwheel:
        pw = np.exp(-((np.sin(ang * 2.0 + r * 3.5)) / 0.24) ** 2) * (r < 0.48) * (r > 0.08)
        col = _mix(col, CRIMSON, np.clip(pw * 1.1, 0.0, 1.0))
        col = _mix(col, AMBER, np.clip((pw - 0.50) * 2.2, 0.0, 1.0))
    col = np.where(core_hole[..., None], INK, col)
    rim_ink = (r > 0.90) & (r <= 0.95)
    col = np.where(rim_ink[..., None], INDIGO_DK, col)
    fade = np.clip((0.96 - r) * 5.0, 0.0, 1.0)
    alpha = np.where(r <= 0.96, np.clip((125.0 + 122.0 * swirl) * fade, 0.0, 248.0), 0.0)
    alpha = np.where(rim_ink, 225.0, alpha)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_lightning_arc(w=128, h=48, col_outer=ORANGE, col_core=GOLD_WHITE):
    """Jagged luminous lightning arc linking shields to Singularity/Awakening core."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    zig = 0.24 * np.sin(xx * math.pi * 5.0) + 0.12 * np.cos(xx * math.pi * 11.0)
    d = np.abs(yy - zig)
    inside = (d < 0.26) & (xx > 0.0) & (xx < 1.0)
    rim = inside & (d >= 0.18)
    core = d < 0.085
    col = _mix(col_outer, col_core, np.clip(core.astype(np.float32) * 1.1, 0.0, 1.0))
    col = np.where(rim[..., None], _mix(INDIGO_DK, col_outer, np.full_like(d, 0.35)), col)
    alpha = np.where(inside, np.where(core, 255.0, 225.0), 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_starburst_4(size=160):
    """Sharp 4-point glowing spatial rift starburst opening Awakening / beam tip impact."""
    xx, yy, r, _ = _grid(size)
    sx = np.abs(xx)
    sy = np.abs(yy)
    star_val = sx ** 0.44 + sy ** 0.44
    star = star_val < 0.92
    rim = star & (star_val >= 0.80)
    inner = star_val < 0.56
    col = np.where(inner[..., None], WHITE, AMBER)
    col = np.where(rim[..., None], _mix(INDIGO_DK, ORANGE, np.full_like(star_val, 0.45)), col)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(star, 252, 0).astype(np.uint8)
    return out


def paint_all_in_one_eye(w=192, h=144):
    """Sculpted almond/diamond Watcher Eye with layered obsidian-steel/teal eyelids & fiery amber iris."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    # Classic almond eye curve: pointed horizontal corners, full rounded top/bottom lids
    lid = 0.72 * np.maximum(0.0, 1.0 - (np.abs(xx) / 0.94) ** 1.65)
    ay = np.abs(yy)
    in_outer = (np.abs(xx) <= 0.94) & (ay <= lid + 0.16)
    in_bezel = (np.abs(xx) <= 0.86) & (ay <= lid + 0.08)
    in_socket = (np.abs(xx) <= 0.76) & (ay <= lid - 0.01)
    # Dark steel/teal-trimmed sculpted outer eyelids
    bezel_col = _mix(TEAL_DK, STEEL_LT, np.clip(0.8 - ay * 0.8, 0.0, 1.0))
    bezel_col = np.where((ay > lid + 0.02)[..., None], _mix(INDIGO_DK, TEAL_DK, np.full_like(ay, 0.5)), bezel_col)
    # Fiery amber-to-crimson glowing sclera + crisp golden inner ring
    ir = np.hypot(xx / 0.54, yy / 0.58)
    iris_col = _mix(GOLD_WHITE, ORANGE, np.clip(ir * 1.05, 0.0, 1.0))
    iris_col = _mix(iris_col, CRIMSON, np.clip((ir - 0.58) * 2.4, 0.0, 1.0))
    iris_col = np.where((ir > 0.96)[..., None], _mix(INDIGO_DK, CRIMSON, np.full_like(ir, 0.45)), iris_col)
    col = np.where(in_bezel[..., None], bezel_col, INDIGO_DK)
    col = np.where(in_socket[..., None], iris_col, col)
    # Crisp outer rim around almond silhouette
    outer_rim = in_outer & (~in_bezel) & (ay > lid + 0.10)
    col = np.where(outer_rim[..., None], INK, col)
    # Subtle glowing gold corners on left/right tear ducts
    corners = in_bezel & (np.abs(xx) > 0.68) & (ay < 0.11)
    col = np.where(corners[..., None], AMBER, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(in_outer, 255, 0).astype(np.uint8)
    return out


def paint_beam_tex(w=128, h=48, is_shell=False):
    """Dynamic helical plasma beam for Gaze of the Lurker (luminous streaks, soft outer aura, no crayon border)."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    d = np.abs(yy)
    if is_shell:
        helix = 0.5 + 0.5 * np.sin(xx * math.pi * 12.0 + yy * 4.5)
        helix2 = 0.5 + 0.5 * np.cos(xx * math.pi * 10.0 - yy * 4.0)
        energy = np.maximum(helix, helix2)
        col = _mix(ORANGE, AMBER, np.clip(1.0 - d * 0.85 + energy * 0.35, 0.0, 1.0))
        col = _mix(col, CRIMSON, np.clip((d - 0.56) * 2.2, 0.0, 1.0))
        col = _mix(col, GOLD_WHITE, np.clip((energy - 0.72) * 3.0 * (1.0 - d), 0.0, 1.0))
        # Soft luminous fade at extreme edges (no blunt black outline)
        fade = np.clip((0.96 - d) * 3.2, 0.0, 1.0)
        alpha = np.where(d < 0.96, (105.0 + 135.0 * energy) * fade, 0.0)
    else:
        col = _mix(WHITE, GOLD_WHITE, np.clip(d * 0.85, 0.0, 1.0))
        alpha = np.full_like(d, 255.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_impact_cone(w=96, h=128):
    """Feathered tapered cosmic Perihelion eruption plume (smoothly fades to 0 at top, NO cardboard edge)."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    # Tapered flame/plume profile: narrower bright base erupting upward into feathered violet/cyan tips
    half_w = 0.22 + 0.68 * (1.0 - yy) ** 0.72
    d = np.abs(xx) / np.maximum(0.08, half_w)
    streak = 0.5 + 0.5 * np.sin(xx * math.pi * 6.0 + yy * 8.0)
    # Organic scalloped flame crown dissolving softly at yy -> 0
    top_fade = np.clip((yy - 0.02 - 0.10 * np.abs(xx)) * 3.4, 0.0, 1.0)
    side_fade = np.clip((1.0 - d) * 2.6, 0.0, 1.0)
    inside = (d <= 1.0) & (top_fade > 0.02) & (yy < 0.98)
    core = np.exp(-((d / 0.36) ** 2))
    col = _mix(VIOLET, BLUE_DK, np.clip(1.0 - yy * 0.6, 0.0, 1.0))
    col = _mix(col, CYAN, np.clip((1.0 - d) * 1.15 + streak * 0.25, 0.0, 1.0))
    col = _mix(col, AMBER, np.clip(np.exp(-((d / 0.28) ** 2)) * (yy ** 1.4) * 0.72, 0.0, 1.0))
    col = _mix(col, WHITE, np.clip(core * 0.90 * (0.45 + 0.55 * yy), 0.0, 1.0))
    alpha = np.where(inside, (115.0 + 135.0 * core + 35.0 * streak) * top_fade * side_fade, 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_constellation(size=180):
    """Delicate white-cyan geometric constellation triangle/diamond lines for Awakening."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pts = [(28, 38), (92, 18), (156, 62), (132, 134), (48, 148), (88, 86)]
    edges = [(0, 1), (1, 2), (2, 3), (3, 4), (4, 0), (0, 5), (2, 5), (4, 5)]
    for a, b in edges:
        d.line([pts[a], pts[b]], fill=(9, 10, 16, 200), width=4)
        d.line([pts[a], pts[b]], fill=(200, 250, 255, 245), width=2)
    for x, y in pts:
        d.ellipse((x - 5, y - 5, x + 5, y + 5), fill=(9, 10, 16, 240))
        d.ellipse((x - 3, y - 3, x + 3, y + 3), fill=(255, 255, 255, 255))
    return np.array(img, dtype=np.uint8)


# ---------------------------------------------------------------------------
# BetterModel Rig Builder (20 TPS snap)
# ---------------------------------------------------------------------------
class VfxModelBuilder:
    def __init__(self, name, atlas):
        self.name = name
        self.atlas = atlas
        self.elements = []
        self.groups = []
        self.outliner = []
        self._gmap = {}
        self.animations = []

    def add_bone(self, name, origin=(0, 0, 0), parent=None, rotation=(0, 0, 0)):
        assert name not in self._gmap, f"Duplicate bone: {name}"
        gu = uid()
        grp = {
            "name": name, "origin": [round(float(v), 3) for v in origin],
            "rotation": [round(float(v), 3) for v in rotation],
            "color": 0, "uuid": gu, "export": True, "mirror_uv": False,
            "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
        }
        self.groups.append(grp)
        node = {"uuid": gu, "isOpen": True, "children": []}
        self._gmap[name] = (grp, node)
        if parent is None:
            self.outliner.append(node)
        else:
            self._gmap[parent][1]["children"].append(node)
        return name

    def add_box(self, bone, name, f, t, uv, rot=(0, 0, 0), origin=None, light_emission=0, double_plane=None):
        eu = uid()
        orig = [(f[i] + t[i]) * 0.5 for i in range(3)] if origin is None else list(origin)

        def _fuv(fn):
            if double_plane is not None and fn not in double_plane:
                return {"uv": [0, 0, 0, 0], "texture": None}
            if fn == "down" and double_plane is not None and "up" in double_plane and "down" in double_plane:
                return {"uv": [uv[0], uv[3], uv[2], uv[1]], "texture": 0}
            return {"uv": list(uv), "texture": 0}

        faces = {fn: _fuv(fn) for fn in ("north", "east", "south", "west", "up", "down")}
        self.elements.append({
            "name": name, "box_uv": False, "rescale": False, "locked": False,
            "light_emission": int(light_emission), "render_order": "default",
            "allow_mirror_modeling": True,
            "from": [round(float(v), 3) for v in f], "to": [round(float(v), 3) for v in t],
            "autouv": 0, "color": 0,
            "origin": [round(float(v), 3) for v in orig], "rotation": [round(float(v), 3) for v in rot],
            "faces": faces, "type": "cube", "uuid": eu,
        })
        self._gmap[bone][1]["children"].append(eu)
        return eu

    def add_cyl_wall(self, parent_bone, prefix, radius, height, uv, sides=12, y0=0.0, emit=14):
        half_w = radius * math.tan(math.pi / sides) * 1.04
        for i in range(sides):
            ang_deg = i * (360.0 / sides)
            ang = math.radians(ang_deg)
            px, pz = math.sin(ang) * radius, math.cos(ang) * radius
            self.add_box(parent_bone, f"{prefix}_p_{i}",
                         [px - half_w, y0, pz - 0.14], [px + half_w, y0 + height, pz + 0.14],
                         uv, rot=(0, ang_deg, 0), origin=(px, y0 + height * 0.5, pz),
                         light_emission=emit, double_plane=("north", "south"))

    def add_anim(self, name, length, loop_mode, bone_tracks):
        animators = {}
        for bname, channels in bone_tracks.items():
            bu = self._gmap[bname][0]["uuid"]
            kfs = []
            for ch, pts in channels.items():
                seen = set()
                for pt in pts:
                    t, x, y, z = pt[:4]
                    ts = round(round(float(t) * 20.0) / 20.0, 2)
                    if ts in seen:
                        continue
                    seen.add(ts)
                    interp = pt[4] if len(pt) >= 5 else "catmullrom"
                    kfs.append({
                        "channel": ch,
                        "data_points": [{"x": str(round(x, 4)), "y": str(round(y, 4)), "z": str(round(z, 4))}],
                        "uuid": uid(), "time": ts, "color": -1, "interpolation": interp,
                    })
            animators[bu] = {"name": bname, "type": "bone", "keyframes": kfs}
        self.animations.append({
            "uuid": uid(), "name": name, "loop": loop_mode, "override": False,
            "length": round(round(float(length) * 20.0) / 20.0, 2),
            "snapping": 20, "selected": False, "saved": False, "path": "",
            "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "",
            "animators": animators,
        })

    def to_dict(self):
        return {
            "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
            "name": self.name, "model_identifier": self.name,
            "visible_box": [4, 4, 2],
            "variable_placeholders": "", "variable_placeholder_buttons": [],
            "timeline_setups": [], "unhandled_root_fields": {},
            "resolution": {"width": self.atlas.w, "height": self.atlas.h},
            "elements": self.elements, "groups": self.groups, "outliner": self.outliner,
            "textures": [{
                "path": f"{self.name}.png", "name": f"{self.name}.png",
                "folder": "vfx", "namespace": "watchers_shield", "id": "0",
                "width": self.atlas.w, "height": self.atlas.h,
                "uv_width": self.atlas.w, "uv_height": self.atlas.h,
                "particle": False, "use_as_default": False, "layers_enabled": False,
                "sync_to_project": "", "render_mode": "default", "render_sides": "double",
                "frame_time": 1, "frame_order_type": "loop", "frame_order": "",
                "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
                "uuid": uid(), "relative_path": f"{self.name}.png",
                "source": "data:image/png;base64," + self.atlas.png_b64(),
            }],
            "animations": self.animations,
        }


def save_vfx(builder, sheet_specs):
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    BM_DIR.mkdir(parents=True, exist_ok=True)
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)
    m = builder.to_dict()
    txt = json.dumps(m, indent=2)
    bb_src = MODELS_DIR / f"{builder.name}.bbmodel"
    bb_bm = BM_DIR / f"{builder.name}.bbmodel"
    bb_src.write_text(txt, encoding="utf-8")
    shutil.copy2(bb_src, bb_bm)
    builder.atlas.save_pair(MODELS_DIR / f"{builder.name}.png")
    print(f"Saved VFX {builder.name}: {len(m['elements'])} cubes, {len(m['groups'])} bones, {len(m['animations'])} anims")
    for anim_name, times, fname in sheet_specs:
        studio.make_contact_sheet(bb_src, RENDERS_DIR / fname, anim_arg=anim_name, times_arg=",".join(str(t) for t in times), panel_size=360)
    return bb_bm


# ---------------------------------------------------------------------------
# 1. ws_vfx_shields — 4 Articulated Tower Shields (18 bones)
# ---------------------------------------------------------------------------
def build_shields():
    atlas = SpriteAtlas512()
    uv_face = atlas.put_sprite(paint_shield_face(64, 128), emit_lum=120)
    uv_wing = atlas.put_sprite(paint_shield_wing(48, 80), emit_lum=140)
    uv_steel = atlas.put_sprite(paint_steel_panel(48, 48), emit_lum=180)
    uv_horn = atlas.put_sprite(paint_steel_panel(48, 48, glowing=True, color=ORANGE), emit_lum=125)
    uv_blade = atlas.put_sprite(paint_cyan_blade(48, 112), emit_lum=110)
    uv_rib = atlas.put_sprite(paint_cyan_thrust_ribbon(160, 56), emit_lum=115)

    b = VfxModelBuilder("ws_vfx_shields", atlas)
    b.add_bone("root", (0, 0, 0))
    b.add_bone("orbit_ring", (0, 16, 0), "root")

    # 4 shields evenly spaced 90° apart around player perimeter (zero bunching or horn clipping)
    slots = [
        (-20.0, 16.0, -20.0, -120.0),
        (20.0, 16.0, -20.0, 150.0),
        (20.0, 16.0, 20.0, 60.0),
        (-20.0, 16.0, 20.0, -30.0),
    ]
    idle_tr = {"orbit_ring": {"rotation": [(0.0, 0, 0, 0, "linear"), (2.0, 0, 360, 0, "linear")]}}
    ward_tr = {"orbit_ring": {"rotation": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 360, 0, "linear")], "scale": [(0.0, 0.80, 1.0, 0.80, "linear"), (1.0, 0.80, 1.0, 0.80, "linear")]}}
    shift_tr = {}
    thrust_tr = {}

    for i, (sx, sy, sz, yaw) in enumerate(slots):
        sb = f"shield_{i}"
        wl = f"s_wing_l_{i}"
        wr = f"s_wing_r_{i}"
        tp = f"s_tip_{i}"
        b.add_bone(sb, (sx, sy, sz), "orbit_ring", rotation=(0, yaw, 0))
        b.add_box(sb, f"sh_body_{i}", [sx - 6.0, sy - 13.5, sz - 1.5], [sx + 6.0, sy + 13.5, sz + 1.5], uv_face, light_emission=14)
        # Twin crown horns
        b.add_box(sb, f"sh_hl_{i}", [sx - 5.2, sy + 12.0, sz - 1.2], [sx - 2.6, sy + 18.0, sz + 1.2], uv_horn, rot=(0, 0, -18), origin=(sx - 3.9, sy + 12.5, sz), light_emission=15)
        b.add_box(sb, f"sh_hr_{i}", [sx + 2.6, sy + 12.0, sz - 1.2], [sx + 5.2, sy + 18.0, sz + 1.2], uv_horn, rot=(0, 0, 18), origin=(sx + 3.9, sy + 12.5, sz), light_emission=15)

        b.add_bone(wl, (sx - 5.8, sy + 2.0, sz), sb)
        b.add_box(wl, f"sh_wl_{i}", [sx - 10.6, sy - 5.0, sz - 0.5], [sx - 5.5, sy + 7.5, sz + 0.5], uv_wing, light_emission=6)
        b.add_bone(wr, (sx + 5.8, sy + 2.0, sz), sb)
        b.add_box(wr, f"sh_wr_{i}", [sx + 5.5, sy - 5.0, sz - 0.5], [sx + 10.6, sy + 7.5, sz + 0.5], uv_wing, light_emission=6)

        b.add_bone(tp, (sx, sy - 13.0, sz), sb)
        b.add_box(tp, f"sh_tip_{i}", [sx - 3.6, sy - 27.0, sz - 0.2], [sx + 3.6, sy - 12.5, sz + 0.2], uv_blade, light_emission=15, double_plane=("north", "south"))
        b.add_box(tp, f"sh_rib_{i}", [sx - 0.2, sy - 42.0, sz - 3.8], [sx + 0.2, sy - 14.0, sz + 3.8], uv_rib, rot=(0, 0, 90), origin=(sx, sy - 28.0, sz), light_emission=15, double_plane=("east", "west"))
        b.add_box(tp, f"sh_rib2_{i}", [sx - 3.8, sy - 42.0, sz - 0.2], [sx + 3.8, sy - 14.0, sz + 0.2], uv_blade, light_emission=15, double_plane=("north", "south"))

        idle_tr[sb] = {"position": [(0.0, 0, 0, 0), (0.5, 0, 2.8 if i % 2 == 0 else -2.2, 0), (1.0, 0, 0, 0), (1.5, 0, -2.2 if i % 2 == 0 else 2.8, 0), (2.0, 0, 0, 0)]}
        idle_tr[tp] = {"scale": [(0.0, 0, 0, 0, "linear"), (2.0, 0, 0, 0, "linear")]}
        ward_tr[tp] = {"scale": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 0, 0, "linear")]}
        shift_tr[sb] = {"rotation": [(0.0, 0, 0, 0), (0.25, -88, 0, 0), (0.40, -90, 0, 0)]}
        shift_tr[wl] = {"rotation": [(0.0, 0, 0, 0), (0.25, 0, 34, 0), (0.40, 0, 32, 0)]}
        shift_tr[wr] = {"rotation": [(0.0, 0, 0, 0), (0.25, 0, -34, 0), (0.40, 0, -32, 0)]}
        shift_tr[tp] = {"scale": [(0.0, 0, 0, 0), (0.20, 0.4, 0.5, 0.4), (0.40, 1.0, 1.0, 1.0)]}
        d = (i % 2) * 0.05
        # Dramatic anticipation -> thrust lunge -> flare -> retract progression
        thrust_tr[sb] = {
            "rotation": [(0.0, -90, 0, 0, "linear"), (0.50, -90, 0, 0, "linear")],
            "position": [(0.0, 0, 0, 0), (0.08, 0, 0, 8), (0.22 + d, 0, 0, -36), (0.36, 0, 0, -18), (0.50, 0, 0, 0)],
        }
        thrust_tr[wl] = {"rotation": [(0.0, 0, 32, 0, "linear"), (0.50, 0, 32, 0, "linear")]}
        thrust_tr[wr] = {"rotation": [(0.0, 0, -32, 0, "linear"), (0.50, 0, -32, 0, "linear")]}
        thrust_tr[tp] = {"scale": [(0.0, 0.4, 0.4, 0.4), (0.12, 0.7, 0.8, 0.7), (0.24 + d, 1.45, 1.85, 1.45), (0.38, 0.95, 1.1, 0.95), (0.50, 0.2, 0.2, 0.2)]}

    b.add_anim("idle_orbit", 2.00, "loop", idle_tr)
    b.add_anim("ward_orbit", 1.00, "loop", ward_tr)
    b.add_anim("rift_shift", 0.40, "once", shift_tr)
    b.add_anim("rift_thrust", 0.50, "once", thrust_tr)
    return save_vfx(b, [
        ("idle_orbit", [0.0, 0.25, 0.50, 0.75], "ws_vfx_shields_sheet.png"),
        ("rift_thrust", [0.05, 0.15, 0.25, 0.45], "ws_vfx_rift_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 2. ws_vfx_perihelion — Hurled Shield + Feathered Cosmic Eruption (5 bones)
# ---------------------------------------------------------------------------
def build_perihelion():
    atlas = SpriteAtlas512()
    uv_face = atlas.put_sprite(paint_shield_face(64, 128), emit_lum=120)
    uv_rib = atlas.put_sprite(paint_cyan_thrust_ribbon(160, 56), emit_lum=115)
    uv_cone = atlas.put_sprite(paint_impact_cone(96, 128), emit_lum=110)
    uv_wave = atlas.put_sprite(paint_energy_wave_wall(128, 48, INDIGO_DK, VIOLET, CYAN), emit_lum=115)
    uv_arc = atlas.put_sprite(paint_ward_crescent(220), emit_lum=110)

    b = VfxModelBuilder("ws_vfx_perihelion", atlas)
    b.add_bone("root", (0, 0, 0))
    b.add_bone("proj_shield", (0, 16, 0), "root")
    b.add_box("proj_shield", "ps_body", [-6, 4, -1], [6, 28, 1], uv_face, rot=(-75, 0, 0), origin=(0, 16, 0), light_emission=14)
    b.add_bone("proj_trail", (0, 16, 4), "proj_shield")
    b.add_box("proj_trail", "pt_h", [-10, 15.8, 0], [10, 16.2, 42], uv_rib, light_emission=15, double_plane=("up", "down"))
    b.add_box("proj_trail", "pt_v", [-0.2, 8, 0], [0.2, 24, 42], uv_rib, light_emission=15, double_plane=("east", "west"))

    b.add_bone("impact_cone", (0, 0, 0), "root")
    # Three 60°-spaced feathered eruption plumes for richer 3D volume without blunt X-plane notch
    for k in range(3):
        b.add_box("impact_cone", f"ic_{k}", [-14, 0, -0.15], [14, 38, 0.15], uv_cone, rot=(0, k * 60.0, 0), origin=(0, 19, 0), light_emission=15, double_plane=("north", "south"))
    b.add_bone("vfx_impact_ring", (0, 0.5, 0), "root")
    b.add_cyl_wall("vfx_impact_ring", "ir_w", radius=22.0, height=8.5, uv=uv_wave, sides=12, y0=0.5, emit=14)
    b.add_bone("vfx_impact_halo", (0, 2.0, 0), "root")
    b.add_box("vfx_impact_halo", "ih_a", [-26, 1.9, -26], [26, 2.1, 26], uv_arc, light_emission=15, double_plane=("up", "down"))

    b.add_anim("perihelion_throw", 0.60, "once", {
        "proj_shield": {"position": [(0.0, 0, 0, 0, "linear"), (0.55, 0, -4, -90, "linear")], "scale": [(0.0, 0.6, 0.6, 0.6), (0.10, 1.0, 1.0, 1.0), (0.50, 1.0, 1.0, 1.0), (0.60, 0, 0, 0)]},
        "proj_trail": {"scale": [(0.0, 0.5, 0.5, 0.3), (0.15, 1.1, 1.1, 1.3), (0.55, 0.8, 0.8, 1.0), (0.60, 0, 0, 0)]},
        "impact_cone": {"scale": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 0, 0, "linear")]},
        "vfx_impact_ring": {"scale": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 0, 0, "linear")]},
        "vfx_impact_halo": {"scale": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 0, 0, "linear")]},
    })
    b.add_anim("perihelion_impact", 0.60, "once", {
        "proj_shield": {"scale": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 0, 0, "linear")]},
        "impact_cone": {"scale": [(0.0, 0.35, 0.25, 0.35), (0.15, 1.25, 1.4, 1.25), (0.45, 0.95, 0.72, 0.95), (0.60, 0, 0, 0)], "rotation": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 120, 0, "linear")]},
        "vfx_impact_ring": {"scale": [(0.0, 0.35, 0.5, 0.35), (0.15, 1.05, 1.1, 1.05), (0.45, 1.65, 0.35, 1.65), (0.60, 0, 0, 0)]},
        "vfx_impact_halo": {"scale": [(0.0, 0.4, 1.0, 0.4), (0.20, 1.45, 1.0, 1.45), (0.60, 0, 0, 0)], "rotation": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 260, 0, "linear")]},
    })
    return save_vfx(b, [
        ("perihelion_impact", [0.05, 0.15, 0.30, 0.45], "ws_vfx_perihelion_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 3. ws_vfx_ward — Orbiting Eldritch Crescent Arcs & Grounded Rune Ring (5 bones)
# ---------------------------------------------------------------------------
def build_ward():
    atlas = SpriteAtlas512()
    uv_arc = atlas.put_sprite(paint_ward_crescent(220), emit_lum=110)
    uv_wave = atlas.put_sprite(paint_energy_wave_wall(128, 48, INDIGO_DK, VIOLET, CYAN), emit_lum=115)

    b = VfxModelBuilder("ws_vfx_ward", atlas)
    b.add_bone("root", (0, 0, 0))
    for i, (y, rx, rz, ry0) in enumerate(((12, 10, -8, 0), (17, -12, 10, 120), (22, 8, 12, 240))):
        bn = f"arc_{i}"
        b.add_bone(bn, (0, y, 0), "root", rotation=(rx, ry0, rz))
        b.add_box(bn, f"wa_{i}", [-28, y - 0.15, -28], [28, y + 0.15, 28], uv_arc, light_emission=15, double_plane=("up", "down"))
    b.add_bone("vfx_wave_ring", (0, 0.5, 0), "root")
    b.add_cyl_wall("vfx_wave_ring", "ww_r", radius=26.0, height=9.5, uv=uv_wave, sides=12, y0=0.5, emit=14)

    b.add_anim("ward_arcs", 0.80, "loop", {
        "arc_0": {"rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 360, 0, "linear")]},
        "arc_1": {"rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, -360, 0, "linear")]},
        "arc_2": {"rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 360, 0, "linear")]},
        "vfx_wave_ring": {"scale": [(0.0, 0.88, 0.72, 0.88, "linear"), (0.80, 0.88, 0.72, 0.88, "linear")], "rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, -90, 0, "linear")]},
    })
    b.add_anim("ward_discharge", 0.70, "once", {
        "arc_0": {"scale": [(0.0, 0.8, 1.0, 0.8), (0.20, 1.8, 1.0, 1.8), (0.65, 2.4, 0.1, 2.4), (0.70, 0, 0, 0)], "rotation": [(0.0, 0, 0, 0, "linear"), (0.70, 0, 240, 0, "linear")]},
        "arc_1": {"scale": [(0.0, 0.7, 1.0, 0.7), (0.20, 1.6, 1.0, 1.6), (0.70, 0, 0, 0)], "rotation": [(0.0, 0, 0, 0, "linear"), (0.70, 0, -240, 0, "linear")]},
        "arc_2": {"scale": [(0.0, 0, 0, 0, "linear"), (0.70, 0, 0, 0, "linear")]},
        "vfx_wave_ring": {"scale": [(0.0, 0.45, 0.65, 0.45), (0.20, 1.25, 1.2, 1.25), (0.50, 1.85, 0.45, 1.85), (0.70, 0, 0, 0)], "rotation": [(0.0, 0, 0, 0, "linear"), (0.70, 0, 180, 0, "linear")]},
    })
    return save_vfx(b, [
        ("ward_arcs", [0.0, 0.2, 0.4, 0.6], "ws_vfx_ward_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 4. ws_vfx_singularity — Event Horizon + 3D Core Orb + 4 Thick Sentinels + Continuous Arcs (13 bones)
# ---------------------------------------------------------------------------
def build_singularity():
    atlas = SpriteAtlas512()
    uv_disc = atlas.put_sprite(paint_spectral_ring_disc(228), emit_lum=105)
    uv_vortex = atlas.put_sprite(paint_void_vortex_disc(196, with_pinwheel=False), emit_lum=110)
    uv_face = atlas.put_sprite(paint_shield_face(64, 128), emit_lum=120)
    uv_bolt = atlas.put_sprite(paint_lightning_arc(128, 48, ORANGE, GOLD_WHITE), emit_lum=110)
    uv_bolt_v = atlas.put_sprite(paint_lightning_arc(128, 48, VIOLET, CYAN), emit_lum=110)
    uv_core = atlas.put_sprite(paint_singularity_core(64), emit_lum=105)
    uv_arc = atlas.put_sprite(paint_ward_crescent(128), emit_lum=110)

    b = VfxModelBuilder("ws_vfx_singularity", atlas)
    b.add_bone("root", (0, 0, 0))
    b.add_bone("spec_ring", (0, 0.8, 0), "root")
    b.add_box("spec_ring", "sr_p", [-56, 0.7, -56], [56, 0.9, 56], uv_disc, light_emission=14, double_plane=("up", "down"))
    b.add_bone("vortex_core", (0, 1.4, 0), "root")
    b.add_box("vortex_core", "vc_p", [-28, 1.3, -28], [28, 1.5, 28], uv_vortex, light_emission=15, double_plane=("up", "down"))
    # Central 3D singularity orb + angled accretion ring so it reads strongly from every camera angle
    b.add_bone("vfx_orb_core", (0, 15, 0), "root")
    b.add_box("vfx_orb_core", "oc_a", [-6.5, 8.5, -6.5], [6.5, 21.5, 6.5], uv_core, light_emission=15)
    b.add_box("vfx_orb_core", "oc_b", [-5.0, 10.0, -5.0], [5.0, 20.0, 5.0], uv_core, rot=(45, 45, 0), origin=(0, 15, 0), light_emission=15)
    b.add_bone("vfx_accretion", (0, 15, 0), "root", rotation=(22, 0, -18))
    b.add_box("vfx_accretion", "ac_p", [-18, 14.8, -18], [18, 15.2, 18], uv_arc, light_emission=15, double_plane=("up", "down"))

    tracks = {
        "spec_ring": {"rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, 120, 0, "linear")]},
        "vortex_core": {"rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, -360, 0, "linear")]},
        "vfx_orb_core": {
            "scale": [(0.0, 0.85, 0.85, 0.85), (0.30, 1.22, 1.22, 1.22), (0.60, 0.88, 0.88, 0.88), (0.90, 1.18, 1.18, 1.18), (1.20, 0.85, 0.85, 0.85)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, 360, 0, "linear")],
        },
        "vfx_accretion": {"rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, -360, 0, "linear")]},
    }
    for i in range(4):
        ang_deg = i * 90.0 + 45.0
        ang = math.radians(ang_deg)
        sx, sz = math.sin(ang) * 38.0, math.cos(ang) * 38.0
        bn = f"sentinel_{i}"
        # Thickened body & +22° offset yaw so shields stay readable instead of 1px slivers
        b.add_bone(bn, (sx, 14, sz), "root", rotation=(0, ang_deg + 158.0, 0))
        b.add_box(bn, f"sn_b_{i}", [sx - 6.0, 1.5, sz - 1.6], [sx + 6.0, 27.5, sz + 1.6], uv_face, light_emission=14)
        ab = f"arc_bolt_{i}"
        bx, bz = sx * 0.50, sz * 0.50
        # Full radial span (42u) linking sentinel shield cleanly into the 3D core orb with zero gap
        b.add_bone(ab, (bx, 15, bz), "root", rotation=(0, ang_deg + 90.0, 8 if i % 2 == 0 else -8))
        b.add_box(ab, f"ab_p_{i}", [bx - 21.0, 11.2, bz - 0.15], [bx + 21.0, 18.8, bz + 0.15],
                  uv_bolt if i % 2 == 0 else uv_bolt_v, light_emission=15, double_plane=("north", "south"))
        tracks[bn] = {"position": [(0.0, 0, 0, 0), (0.60, 0, 3.0 if i % 2 == 0 else -2.5, 0), (1.20, 0, 0, 0)]}
        tracks[ab] = {"scale": [(0.0, 0.96, 0.85, 1.0), (0.30, 1.04, 1.35, 1.0), (0.60, 0.95, 0.72, 1.0), (0.90, 1.04, 1.30, 1.0), (1.20, 0.96, 0.85, 1.0)]}

    b.add_anim("singularity_loop", 1.20, "loop", tracks)
    return save_vfx(b, [
        ("singularity_loop", [0.0, 0.30, 0.60, 0.90], "ws_vfx_singularity_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 5. ws_vfx_lurker_beam — Charge Orb + White-Core / Orange-Shell Laser Beam (6 bones)
# ---------------------------------------------------------------------------
def build_lurker_beam():
    atlas = SpriteAtlas512()
    uv_core = atlas.put_sprite(paint_beam_tex(128, 48, is_shell=False), emit_lum=100)
    uv_shell = atlas.put_sprite(paint_beam_tex(128, 48, is_shell=True), emit_lum=95)
    uv_star = atlas.put_sprite(paint_starburst_4(160), emit_lum=110)
    uv_wave = atlas.put_sprite(paint_energy_wave_wall(128, 48, INDIGO_DK, CRIMSON, GOLD_WHITE), emit_lum=110)

    b = VfxModelBuilder("ws_vfx_lurker_beam", atlas)
    b.add_bone("root", (0, 18, 0))
    b.add_bone("charge_orb", (0, 18, -8), "root")
    b.add_box("charge_orb", "co_a", [-12, 6, -8.2], [12, 30, -7.8], uv_star, light_emission=15, double_plane=("north", "south"))
    b.add_box("charge_orb", "co_b", [-12, 6, -8.2], [12, 30, -7.8], uv_star, rot=(0, 90, 0), origin=(0, 18, -8), light_emission=15, double_plane=("north", "south"))

    # Beam extending straight ahead along -Z centered cleanly on y=18
    b.add_bone("beam_core", (0, 18, -8), "root")
    b.add_box("beam_core", "bc_main", [-2.0, 16.0, -216], [2.0, 20.0, -8], uv_core, light_emission=15)
    b.add_bone("beam_shell", (0, 18, -8), "root")
    b.add_box("beam_shell", "bs_h", [-7.2, 17.8, -216], [7.2, 18.2, -8], uv_shell, light_emission=15, double_plane=("up", "down"))
    b.add_box("beam_shell", "bs_v", [-0.2, 10.8, -216], [0.2, 25.2, -8], uv_shell, light_emission=15, double_plane=("east", "west"))

    # Muzzle energy collar oriented squarely around the beam (-Z) axis at y=18, z=-14
    b.add_bone("vfx_muzzle_ring", (0, 18, -14), "root")
    for i in range(8):
        ang_d = i * 45.0
        ang_r = math.radians(ang_d)
        mx, my = math.cos(ang_r) * 12.0, 18.0 + math.sin(ang_r) * 12.0
        b.add_box("vfx_muzzle_ring", f"mr_w_{i}", [mx - 5.2, my - 2.6, -15.5], [mx + 5.2, my + 2.6, -12.5],
                  uv_wave, rot=(0, 0, ang_d + 90.0), origin=(mx, my, -14.0), light_emission=15, double_plane=("north", "south"))

    # Impact burst flare at the far end of the beam (eliminates blunt pencil cut!)
    b.add_bone("vfx_tip_flare", (0, 18, -216), "root")
    b.add_box("vfx_tip_flare", "tf_a", [-18, 0, -216.2], [18, 36, -215.8], uv_star, light_emission=15, double_plane=("north", "south"))
    b.add_box("vfx_tip_flare", "tf_b", [-18, 0, -216.2], [18, 36, -215.8], uv_star, rot=(0, 90, 0), origin=(0, 18, -216), light_emission=15, double_plane=("north", "south"))

    # 3 ornate violet-gold energy collar rings pulsing along the beam shaft
    collar_tracks = {}
    for ci, cz in enumerate((-65.0, -120.0, -175.0)):
        cb = f"vfx_collar_{ci}"
        b.add_bone(cb, (0, 18, cz), "root")
        for i in range(6):
            ang_d = i * 60.0
            ang_r = math.radians(ang_d)
            mx, my = math.cos(ang_r) * 9.5, 18.0 + math.sin(ang_r) * 9.5
            b.add_box(cb, f"cr_{ci}_{i}", [mx - 4.8, my - 2.0, cz - 1.4], [mx + 4.8, my + 2.0, cz + 1.4],
                      uv_wave, rot=(0, 0, ang_d + 90.0), origin=(mx, my, cz), light_emission=15, double_plane=("north", "south"))
        collar_tracks[cb] = {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.45 + ci * 0.05, 1.15, 1.15, 1.0), (0.95, 0.92, 0.92, 1.0), (1.20, 0, 0, 0)],
            "rotation": [(0.35, 0, 0, 0, "linear"), (1.20, 0, 0, -240 if ci % 2 == 0 else 240, "linear")],
        }

    b.add_anim("lurker_beam", 1.20, "once", {
        "charge_orb": {
            "scale": [(0.0, 0.35, 0.35, 0.35), (0.20, 1.15, 1.15, 1.15), (0.35, 1.45, 1.45, 1.45), (0.45, 0.95, 0.95, 0.95), (1.05, 0.72, 0.72, 0.72), (1.20, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, 0, 270, "linear")],
        },
        "beam_core": {"scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.45, 1.15, 1.15, 1.0), (0.95, 1.0, 1.0, 1.0), (1.20, 0, 0, 1.0)]},
        "beam_shell": {"scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.45, 1.25, 1.25, 1.0), (0.95, 1.1, 1.1, 1.0), (1.20, 0, 0, 1.0)], "rotation": [(0.40, 0, 0, 0, "linear"), (1.20, 0, 0, 180, "linear")]},
        "vfx_muzzle_ring": {"scale": [(0.0, 0.25, 0.25, 0.5, "linear"), (0.20, 0.65, 0.65, 0.8, "linear"), (0.35, 0.95, 0.95, 1.0), (0.45, 1.15, 1.15, 1.0), (0.95, 1.35, 1.35, 0.5), (1.20, 0, 0, 0)], "rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, 0, 240, "linear")]},
        "vfx_tip_flare": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.45, 1.35, 1.35, 1.35), (0.80, 1.15, 1.15, 1.15), (1.20, 0, 0, 0)],
            "rotation": [(0.35, 0, 0, 0, "linear"), (1.20, 0, 0, -240, "linear")],
        },
        **collar_tracks,
    })
    return save_vfx(b, [
        ("lurker_beam", [0.20, 0.45, 0.75, 1.05], "ws_vfx_lurker_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 6. ws_vfx_awakening — Starburst + Sculpted 3D Almond Watcher Eye + Gold-Crowned Ultimate Ring
# ---------------------------------------------------------------------------
def build_awakening():
    atlas = SpriteAtlas512()
    uv_vortex = atlas.put_sprite(paint_void_vortex_disc(220, with_pinwheel=True), emit_lum=105)
    uv_star = atlas.put_sprite(paint_starburst_4(160), emit_lum=110)
    uv_eye = atlas.put_sprite(paint_all_in_one_eye(192, 144), emit_lum=105)
    uv_face = atlas.put_sprite(paint_shield_face(64, 128), emit_lum=120)
    uv_bolt = atlas.put_sprite(paint_lightning_arc(128, 48, ORANGE, GOLD_WHITE), emit_lum=110)
    uv_wave_c = atlas.put_sprite(paint_energy_wave_wall(128, 48, INDIGO_DK, VIOLET, CYAN, gold_crown=True), emit_lum=115)
    uv_conduit = atlas.put_sprite(paint_impact_cone(64, 96), emit_lum=115)
    uv_pupil = atlas.put_sprite(paint_steel_panel(48, 48, glowing=False), emit_lum=255)
    uv_core = atlas.put_sprite(paint_singularity_core(64), emit_lum=100)

    b = VfxModelBuilder("ws_vfx_awakening", atlas)
    b.add_bone("root", (0, 0, 0))
    b.add_bone("rift_star", (0, 34, 0), "root")
    b.add_box("rift_star", "rs_a", [-36, -2, -0.2], [36, 70, 0.2], uv_star, light_emission=15, double_plane=("north", "south"))
    b.add_box("rift_star", "rs_b", [-0.2, -2, -36], [0.2, 70, 36], uv_star, light_emission=15, double_plane=("east", "west"))

    b.add_bone("void_vortex", (0, 0.9, 0), "root")
    b.add_box("void_vortex", "vv_p", [-78, 0.8, -78], [78, 1.0, 78], uv_vortex, light_emission=14, double_plane=("up", "down"))
    b.add_bone("vfx_outer_ribbons", (0, 22, 0), "root")
    b.add_cyl_wall("vfx_outer_ribbons", "or_w", radius=74.0, height=14.0, uv=uv_wave_c, sides=12, y0=14.0, emit=14)
    # 4 vertical energy conduits bridging ground void vortex -> upper ring -> hovering eye
    b.add_bone("vfx_conduits", (0, 18, 0), "root")
    for i in range(4):
        ang = i * 90.0
        rad = math.radians(ang)
        cx, cz = math.sin(rad) * 44.0, math.cos(rad) * 44.0
        b.add_box("vfx_conduits", f"cd_{i}", [cx - 10, 1.0, cz - 0.15], [cx + 10, 38.0, cz + 0.15],
                  uv_conduit, rot=(0, ang, 0), origin=(cx, 19.5, cz), light_emission=15, double_plane=("north", "south"))

    # Sculpted hovering 3D Almond Watcher Eye (outer almond faces + solid 3D beveled ocular core)
    b.add_bone("eye_root", (0, 50, 0), "root")
    b.add_box("eye_root", "er_housing", [-14, 36, -8.5], [14, 64, 8.5], uv_core, light_emission=12)
    b.add_box("eye_root", "er_bevel_l", [-20, 41, -5.5], [-12, 59, 5.5], uv_core, light_emission=11)
    b.add_box("eye_root", "er_bevel_r", [12, 41, -5.5], [20, 59, 5.5], uv_core, light_emission=11)
    b.add_box("eye_root", "er_front", [-34, 24, 8.7], [34, 76, 9.1], uv_eye, light_emission=14, double_plane=("north", "south"))
    b.add_box("eye_root", "er_back", [-34, 24, -9.1], [34, 76, -8.7], uv_eye, light_emission=14, double_plane=("north", "south"))
    b.add_bone("vfx_eye_pupil", (0, 50, 0), "eye_root")
    b.add_box("vfx_eye_pupil", "ep_f", [-3.6, 34, 9.2], [3.6, 66, 9.8], uv_pupil)
    b.add_box("vfx_eye_pupil", "ep_b", [-3.6, 34, -9.8], [3.6, 66, -9.2], uv_pupil)

    leg_specs = [(-22, 32, 10, -18, 22), (22, 32, 10, -18, -22), (-22, 32, -10, 18, 22), (22, 32, -10, 18, -22)]
    tracks = {
        "rift_star": {
            "scale": [(0.0, 0.25, 0.25, 0.25), (0.20, 1.5, 1.5, 1.5), (0.45, 0.12, 0.12, 0.12), (0.50, 0, 0, 0, "linear"), (3.50, 0, 0, 0, "linear")],
            "rotation": [(0.0, 0, 0, 0, "linear"), (0.50, 0, 120, 0, "linear")],
        },
        "void_vortex": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.30, 0.3, 1.0, 0.3, "linear"), (0.80, 0.92, 1.0, 0.92), (1.80, 1.18, 1.0, 1.18), (3.10, 0.72, 1.0, 0.72), (3.50, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (3.50, 0, -320, 0, "linear")],
        },
        "vfx_outer_ribbons": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.40, 0.35, 0.4, 0.35, "linear"), (0.80, 0.88, 0.85, 0.88), (1.80, 1.15, 1.25, 1.15), (3.10, 0.70, 0.65, 0.70), (3.50, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (3.50, 0, 200, 0, "linear")],
        },
        "vfx_conduits": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.40, 0, 0, 0, "linear"), (0.80, 0.85, 0.8, 0.85), (1.80, 1.18, 1.35, 1.18), (3.10, 0.65, 0.55, 0.65), (3.50, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (3.50, 0, -180, 0, "linear")],
        },
        "eye_root": {
            "position": [(0.0, 0, 28, 0, "linear"), (0.35, 0, 28, 0, "linear"), (0.80, 0, 4, 0), (1.80, 0, -2, 0), (3.10, 0, 14, 0), (3.50, 0, 28, 0)],
            "scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.80, 0.82, 0.62, 0.82), (1.80, 1.22, 1.28, 1.22), (3.10, 0.72, 0.52, 0.72), (3.50, 0, 0, 0)],
        },
        "vfx_eye_pupil": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.80, 0.65, 0.9, 1.0), (1.80, 1.35, 1.15, 1.0), (3.10, 0.6, 0.85, 1.0), (3.50, 0, 0, 0)],
            "position": [(0.0, 0, 0, 0), (1.05, -7, 0, 0), (1.80, 0, 0, 0), (2.45, 7, 0, 0), (3.10, 0, 0, 0)],
        },
    }
    for i, (lx, ly, lz, rx, rz) in enumerate(leg_specs):
        ln = f"leg_{i}"
        b.add_bone(ln, (lx, ly, lz), "eye_root", rotation=(rx, 0, rz))
        b.add_box(ln, f"lg_s_{i}", [lx - 5.5, 10.0, lz - 1.1], [lx + 5.5, 32.0, lz + 1.1], uv_face, light_emission=14)
        tracks[ln] = {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.35, 0, 0, 0, "linear"), (0.80, 0.85, 0.85, 0.85), (1.80, 1.18, 1.18, 1.18), (3.10, 0.70, 0.70, 0.70), (3.50, 0, 0, 0)],
            "rotation": [(0.0, rx, 0, rz), (1.40, rx + 10, 0, rz - 8), (2.60, rx - 8, 0, rz + 10), (3.50, rx, 0, rz)],
        }

    for i in range(4):
        ang = i * 90.0 + 45.0
        rad = math.radians(ang)
        bx, bz = math.sin(rad) * 37.0, math.cos(rad) * 37.0
        bn = f"bolt_{i}"
        b.add_bone(bn, (bx, 34, bz), "root", rotation=(0, ang + 90.0, 18 if i % 2 == 0 else -18))
        b.add_box(bn, f"bt_{i}", [bx - 19, 28, bz - 0.2], [bx + 19, 40, bz + 0.2], uv_bolt, light_emission=15, double_plane=("north", "south"))
        # Linear 0.0 -> 0.55 hold eliminates the Catmull-Rom overshoot specks seen at 0.20s!
        tracks[bn] = {"scale": [(0.0, 0, 0, 0, "linear"), (0.55, 0, 0, 0, "linear"), (0.80, 0.85, 0.9, 1.0), (1.80, 1.25, 1.35, 1.0), (2.60, 0.82, 0.82, 1.0), (3.10, 0.35, 0.35, 1.0), (3.50, 0, 0, 0)]}

    b.add_anim("awakening_full", 3.50, "once", tracks)
    return save_vfx(b, [
        ("awakening_full", [0.20, 0.80, 1.80, 3.10], "ws_vfx_awakening_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# Daylight / Snow Contrast Verification Sheet (All 6 VFX Rigs)
# ---------------------------------------------------------------------------
def build_light_bg_sheet():
    specs = [
        ("ws_vfx_shields", "idle_orbit", 0.50, "4 Shields Idle (0.50s)"),
        ("ws_vfx_shields", "rift_thrust", 0.20, "Rift Ripper Thrust (0.20s)"),
        ("ws_vfx_perihelion", "perihelion_impact", 0.15, "Perihelion Impact (0.15s)"),
        ("ws_vfx_ward", "ward_arcs", 0.20, "Eldritch Ward Arcs (0.20s)"),
        ("ws_vfx_singularity", "singularity_loop", 0.30, "Singularity Field (0.30s)"),
        ("ws_vfx_lurker_beam", "lurker_beam", 0.60, "Lurker Laser (0.60s)"),
        ("ws_vfx_awakening", "awakening_full", 1.80, "Awakening Eye (1.80s)"),
        ("ws_vfx_awakening", "awakening_full", 0.20, "Awakening Rift (0.20s)"),
    ]
    ps = 320
    cols, rows = 4, 2
    board = Image.new("RGB", (cols * ps, rows * ps + 42), (220, 234, 232))
    draw = ImageDraw.Draw(board)
    draw.rectangle((0, 0, cols * ps, 36), fill=(18, 22, 32))
    draw.text((14, 11), "DAYLIGHT / SNOW LIGHT-BG CONTRAST CHECK - ALL 6 WATCHER'S SHIELD VFX (BG 220,234,232)", fill=(255, 209, 102))
    from collections import deque
    for i, (mname, anim, tm, lbl) in enumerate(specs):
        model = json.loads((MODELS_DIR / f"{mname}.bbmodel").read_text(encoding="utf-8"))
        im = studio.render_model_image(model, view="iso", anim_name=anim, anim_time=tm, size=ps, clay=False, no_grid=True, bloom=False).convert("RGBA")
        arr = np.array(im)
        h, w = arr.shape[:2]
        bg_plate = np.array(studio.render_model_image({**model, "elements": [], "outliner": []}, view="iso", size=ps, clay=False, no_grid=True, bloom=False).convert("RGBA"))
        bg_cand = np.max(np.abs(arr[:, :, :3].astype(np.int16) - bg_plate[:, :, :3].astype(np.int16)), axis=2) <= 1
        visited = np.zeros((h, w), dtype=bool)
        q = deque()
        for x in range(w):
            if bg_cand[0, x]: visited[0, x] = True; q.append((0, x))
            if bg_cand[h - 1, x]: visited[h - 1, x] = True; q.append((h - 1, x))
        for y in range(h):
            if bg_cand[y, 0] and not visited[y, 0]: visited[y, 0] = True; q.append((y, 0))
            if bg_cand[y, w - 1] and not visited[y, w - 1]: visited[y, w - 1] = True; q.append((y, w - 1))
        while q:
            cy, cx = q.popleft()
            for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
                if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx] and bg_cand[ny, nx]:
                    visited[ny, nx] = True; q.append((ny, nx))
        arr[visited, 3] = 0
        cut = Image.fromarray(arr, "RGBA")
        cell = Image.new("RGB", (ps, ps), (220, 234, 232))
        cell.paste(cut, (0, 0), cut)
        cd = ImageDraw.Draw(cell)
        cd.rectangle((0, ps - 22, ps, ps), fill=(18, 22, 32))
        cd.text((8, ps - 16), lbl, fill=(255, 209, 102))
        rr, cc = divmod(i, cols)
        board.paste(cell, (cc * ps, 42 + rr * ps))
    out = RENDERS_DIR / "ws_vfx_light_bg_compare.png"
    board.save(out)
    print(f"Saved Light-BG sheet: {out}")


def main():
    paths = [build_shields(), build_perihelion(), build_ward(), build_singularity(), build_lurker_beam(), build_awakening()]
    build_light_bg_sheet()
    print(f"DONE: Built {len(paths)} BetterModel VFX models in {BM_DIR}")


if __name__ == "__main__":
    main()
