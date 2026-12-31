#!/usr/bin/env python3
"""build_soul_axe_vfx.py — v4 Video-Matched & QA-Polished Soul Axe BetterModel VFX Generator.

100% original geometry & anti-aliased RGBA textures (Spectral Emerald-Mint + Pitch-Black Ink).
All animations snapped strictly to 20 TPS (0.05s) grid with <= 24 bones per model.

Models:
  1. soul_axe_vfx_slash.bbmodel      — Heavy tapered anime crescents + curved spark arcs + overhead impact flare
  2. soul_axe_vfx_resonance.bbmodel  — Seamless tilted 5-shard loop + 12-side monotonic outward shockwave burst
  3. soul_axe_vfx_ground.bbmodel     — Branching cracks + 3D crater-rim wedges + jagged rock/soul debris
  4. soul_axe_vfx_crusher.bbmodel    — Symmetric radial crown flare + overlapping bright-tipped tall crystal pillars
  5. soul_axe_vfx_wraith.bbmodel     — Dorsal spike wake + curved flanking wind ribbons (zero straight skewers)
  6. soul_axe_vfx_dragon.bbmodel     — Sculpted anime spectral dragon (neck/jaw/fangs/horns/webbed wings) +
                                       tapered energy spire + 12-side dual shockwave rings + smooth dissolve bridge
  + soul_axe_vfx_light_bg_compare.png — Daylight/snow contrast verification across ALL 6 VFX models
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

# Spectral Emerald-Mint + Pitch-Black Ink palette
INK_BLK = np.array([5.0, 9.0, 8.0])
INK_DK = np.array([10.0, 22.0, 18.0])
FOREST = np.array([12.0, 56.0, 40.0])
DARK_EM = np.array([16.0, 108.0, 78.0])
EMERALD = np.array([26.0, 229.0, 160.0])
MINT = np.array([66.0, 245.0, 196.0])
PALE_MINT = np.array([148.0, 255.0, 232.0])
SPEC_MINT = np.array([224.0, 255.0, 248.0])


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

    def put_sprite(self, arr_rgba, emit_lum=108):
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
# Procedural Sprite Painters (v4 Polished)
# ---------------------------------------------------------------------------
def paint_open_crescent(size=248, arc_deg=150.0, thin_wide=False):
    """Heavy tapered anime calligraphic crescent: needle tail -> broad belly -> sharp blade tip."""
    _, _, r, ang = _grid(size)
    rel = (ang + math.pi * 0.5 + math.pi) % (2.0 * math.pi) - math.pi
    half = math.radians(arc_deg * 0.5)
    t_arc = rel / half  # -1 (tail) .. +1 (leading edge)
    in_arc = np.abs(t_arc) <= 1.0

    u = np.clip((t_arc + 1.0) * 0.5, 0.0, 1.0)
    # Sharp whip taper peaking broadly near u=0.68
    taper = np.where(in_arc, (np.maximum(0.0, np.sin(u * math.pi)) ** 0.58) * (0.28 + 0.72 * u), 0.0)
    base_w = 0.26 if thin_wide else 0.36
    w_arc = base_w * taper
    r_mid = 0.74 - 0.04 * taper
    r_out = r_mid + w_arc * 0.56
    r_in = r_mid - w_arc * 0.78

    wave = (0.010 * np.sin(t_arc * 10.0)) * taper
    rr = r + wave
    inside = (rr >= r_in - 0.025 * taper) & (rr <= r_out + 0.025 * taper) & (taper > 0.025)
    pos = np.clip((rr - (r_in - 0.025 * taper)) / np.maximum(0.02, (r_out + 0.025 * taper) - (r_in - 0.025 * taper)), 0.0, 1.0)

    # Bold calligraphic ink spine inside thick luminous emerald-mint sweep
    s1 = np.exp(-((pos - 0.44 + 0.02 * np.sin(t_arc * 9.0)) / 0.13) ** 2)
    s2 = np.exp(-((pos - 0.22) / 0.05) ** 2)
    ink = np.clip(np.maximum(s1 * 1.18, s2 * 0.78), 0.0, 1.0) * np.clip(1.0 - (u ** 4) * 0.92, 0.0, 1.0)

    edge_glow = np.exp(-((pos - 0.86) / 0.11) ** 2)
    head_flash = np.clip((u - 0.62) / 0.38, 0.0, 1.0) * np.exp(-((pos - 0.70) / 0.24) ** 2)

    col = _mix(EMERALD, PALE_MINT, np.clip(edge_glow + head_flash * 0.85, 0.0, 1.0))
    col = _mix(col, FOREST, np.clip(ink * 1.15 - 0.18, 0.0, 1.0))
    col = _mix(col, INK_BLK, np.clip((ink - 0.44) * 1.8, 0.0, 1.0))
    col = _mix(col, SPEC_MINT, np.clip(head_flash * 0.95, 0.0, 1.0))

    veil_a = (188.0 * (np.maximum(0.0, np.sin(pos * math.pi)) ** 0.50) + 92.0 * edge_glow) * (np.maximum(0.0, taper) ** 0.60)
    alpha = np.where(inside, np.maximum(veil_a, 248.0 * ink * (np.maximum(0.0, taper) ** 0.42)), 0.0)

    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = np.clip(col, 0, 255).astype(np.uint8)
    out[..., 3] = np.clip(alpha, 0, 255).astype(np.uint8)
    return out


def paint_slash_spark_arc(size=128):
    """Curved broken anime spark-arc accents following the slash curve."""
    _, _, r, ang = _grid(size)
    rel = (ang + math.pi * 0.5 + math.pi) % (2.0 * math.pi) - math.pi
    t = rel / math.radians(78.0)
    b1 = np.exp(-((r - 0.90) / 0.028) ** 2) * (np.abs(t + 0.18) < 0.34)
    b2 = np.exp(-((r - 0.81) / 0.022) ** 2) * (np.abs(t - 0.40) < 0.24)
    b3 = np.exp(-((r - 0.94) / 0.020) ** 2) * (np.abs(t - 0.08) < 0.18)
    m = np.maximum.reduce([b1, b2, b3])
    col = _mix(EMERALD, SPEC_MINT, np.clip(m * 1.25, 0.0, 1.0))
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(m > 0.18, m * 250.0, 0.0).clip(0, 255).astype(np.uint8)
    return out


def paint_impact_flare(size=128):
    """Crisp 6-ray anime impact starburst flare for overhead chop contact."""
    _, _, r, ang = _grid(size)
    rays = np.maximum(0.0, np.cos(ang * 6.0)) ** 6
    core = np.exp(-((r / 0.24) ** 2))
    ring = np.exp(-(((r - 0.56) / 0.048) ** 2)) * 0.82
    spike = rays * np.clip(1.0 - r * 1.02, 0.0, 1.0)
    v = np.maximum.reduce([core, spike * 0.95, ring])
    col = _mix(EMERALD, SPEC_MINT, np.clip(core + spike * 0.8, 0.0, 1.0))
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where((r < 0.96) & (v > 0.12), v * 250.0, 0.0).clip(0, 255).astype(np.uint8)
    return out


def paint_star_floor_disc(size=248):
    """Mystic emerald soul sigil floor disc: soft radial aura, double arcane rings & 5 diamond rune nodes."""
    xx, yy, r, ang = _grid(size)
    # Soft dark-emerald translucent aura field fading gently toward outer ring
    aura = np.exp(-(((r - 0.62) / 0.28) ** 2)) * 0.52 + np.where(r < 0.90, 0.26 * (1.0 - r * 0.45), 0.0)
    # Crisp double outer sigil rings separated by dark ink seam (high contrast on dark AND snow)
    outer_rim = np.exp(-((r - 0.90) / 0.024) ** 2)
    outer_ink = (r > 0.855) & (r < 0.878) | (r > 0.922) & (r < 0.946)
    inner_rim = np.exp(-((r - 0.78) / 0.018) ** 2)
    core_rim = np.exp(-((r - 0.30) / 0.020) ** 2)
    core_glow = np.exp(-((r / 0.22) ** 2)) * 0.45

    # Delicate 5-point curved pentagram-style arcane web + 5 diamond rune nodes at crystal positions (0, 72, 144, 216, 288 deg)
    arc_wave = np.exp(-(((r - (0.54 + 0.14 * np.cos(ang * 5.0 - math.pi * 0.5))) / 0.020) ** 2)) * (r < 0.86)
    nodes = np.zeros_like(r)
    for i in range(5):
        a = math.radians(i * 72.0)
        nx, ny = math.sin(a) * 0.68, math.cos(a) * 0.68
        d_node = np.abs(xx - nx) + np.abs(yy - ny)
        nodes = np.maximum(nodes, np.exp(-((d_node / 0.068) ** 2)))

    # Faint translucent outer swirl wisps (NO harsh pie-slice wedges!)
    swirl = (0.5 + 0.5 * np.sin(ang * 5.0 + r * 7.5)) * np.exp(-(((r - 0.56) / 0.24) ** 2)) * 0.24

    col = _mix(INK_DK, FOREST, np.clip(aura * 1.4, 0.0, 1.0))
    col = _mix(col, DARK_EM, np.clip(swirl * 1.8 + aura * 0.55, 0.0, 1.0))
    col = _mix(col, EMERALD, np.clip(outer_rim * 0.9 + inner_rim * 0.95 + core_rim * 0.85 + arc_wave * 0.95 + core_glow, 0.0, 1.0))
    col = _mix(col, PALE_MINT, np.clip(outer_rim * 0.72 + inner_rim * 0.50 + nodes * 0.85, 0.0, 1.0))
    col = _mix(col, SPEC_MINT, np.clip(nodes * 0.95 * (nodes > 0.55), 0.0, 1.0))
    col = np.where(outer_ink[..., None], INK_BLK, col)

    alpha = np.where(r <= 0.96, np.maximum.reduce([
        (aura + swirl) * 195.0,
        arc_wave * 215.0,
        nodes * 245.0,
        outer_rim * 252.0,
        inner_rim * 228.0,
        core_rim * 210.0,
        core_glow * 185.0,
        outer_ink.astype(np.float32) * 235.0,
    ]), 0.0)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_cylinder_wall_band(w=128, h=48):
    """Sleek undulating translucent emerald-mint energy wave ring with clean ink contour (no sawtooth!)."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    # Smooth flowing wind-wave crest rather than jagged sawtooth triangles
    crest = 0.14 + 0.07 * np.sin(xx * math.pi * 4.0 + 0.5) + 0.03 * np.cos(xx * math.pi * 6.0)
    in_wall = (yy >= crest) & (yy <= 0.98)
    rel_y = np.clip((yy - crest) / np.maximum(0.18, 0.98 - crest), 0.0, 1.0)

    top_rim = np.exp(-((rel_y - 0.06) / 0.065) ** 2)
    top_ink = (rel_y >= 0.0) & (rel_y < 0.055)
    bot_rim = np.exp(-((rel_y - 0.93) / 0.08) ** 2)
    bot_ink = rel_y > 0.935
    # Flowing diagonal wind wisps instead of harsh zig-zag line
    wisp_a = np.exp(-(((rel_y - (0.36 + 0.12 * np.sin(xx * math.pi * 2.0 + 0.4))) / 0.08) ** 2))
    wisp_b = np.exp(-(((rel_y - (0.64 - 0.10 * np.sin(xx * math.pi * 4.0))) / 0.07) ** 2))
    fade_mid = 0.42 + 0.35 * (1.0 - rel_y)

    col = _mix(DARK_EM, FOREST, rel_y * 0.65)
    col = _mix(col, EMERALD, np.clip(fade_mid * 0.65 + wisp_a * 0.8 + wisp_b * 0.7, 0.0, 1.0))
    col = _mix(col, PALE_MINT, np.clip(top_rim * 0.95 + wisp_a * 0.45 + bot_rim * 0.60, 0.0, 1.0))
    col = _mix(col, SPEC_MINT, np.clip(top_rim * 0.65, 0.0, 1.0))
    col = np.where((top_ink | bot_ink)[..., None], INK_BLK, col)

    alpha = np.where(in_wall, np.clip(68.0 + 135.0 * top_rim + 85.0 * bot_rim + 72.0 * wisp_a + 54.0 * wisp_b + 120.0 * (top_ink | bot_ink), 0.0, 240.0), 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_fissure_beam_and_cracks(size=248):
    """Bright neon-emerald straight slash fissure + branching dark-emerald/ink spiderweb cracks."""
    xx, yy, r, ang = _grid(size)
    beam = np.exp(-((xx / 0.032) ** 2)) * np.exp(-((yy / 0.70) ** 2))
    beam_core = np.exp(-((xx / 0.014) ** 2)) * np.exp(-((yy / 0.60) ** 2))

    crack_angles = [0.0, 0.66, 1.34, 2.02, 2.72, -2.52, -1.86, -1.16, -0.50]
    min_d = np.full_like(r, 99.0)
    for ca in crack_angles:
        wob = 0.11 * np.sin(r * 14.0 + ca * 4.0) + 0.04 * np.cos(r * 28.0)
        diff = np.abs((ang - ca + wob + math.pi) % (2.0 * math.pi) - math.pi)
        min_d = np.minimum(min_d, diff * np.maximum(0.14, r))
    fade = np.clip(1.0 - r ** 1.55, 0.0, 1.0)
    crack_glow = (min_d < 0.022) & (r < 0.94)
    crack_ink = (min_d >= 0.022) & (min_d < 0.056) & (r < 0.94)

    col = np.zeros((size, size, 3), dtype=np.float32)
    alpha = np.zeros((size, size), dtype=np.float32)
    col = np.where(crack_ink[..., None], INK_BLK, col)
    alpha = np.where(crack_ink, 215.0 * fade, alpha)
    col = np.where(crack_glow[..., None], _mix(EMERALD, PALE_MINT, fade), col)
    alpha = np.where(crack_glow, 245.0 * fade, alpha)

    b_mask = beam > 0.08
    b_col = _mix(EMERALD, SPEC_MINT, np.clip(beam_core * 1.4, 0.0, 1.0))
    col = np.where(b_mask[..., None], _mix(col, b_col, np.clip(beam * 1.25, 0.0, 1.0)), col)
    alpha = np.maximum(alpha, np.where(b_mask, np.clip(beam * 255.0, 0.0, 255.0), 0.0))

    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_swirl_collar_ring(size=248):
    """Thin swirling dark-forest-emerald & ink wind collar ring."""
    _, _, r, ang = _grid(size)
    wob = 0.025 * np.sin(ang * 7.0) + 0.015 * np.cos(ang * 13.0)
    band = np.exp(-(((r - 0.80 + wob) / 0.065) ** 2))
    inner = np.exp(-(((r - 0.66 - wob) / 0.032) ** 2)) * 0.75
    v = np.maximum(band, inner)
    col = _mix(INK_BLK, FOREST, np.clip(v * 1.15, 0.0, 1.0))
    col = _mix(col, EMERALD, np.clip((v - 0.68) * 3.0, 0.0, 1.0))
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = (np.clip(v, 0.0, 1.0) * 215.0).astype(np.uint8)
    return out


def paint_debris_shard(w=48, h=64):
    """Jagged faceted cel-shaded rock/soul splinter (replaces glossy teardrops)."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    # Asymmetric angular crystal shard polygon via skewed Manhattan metric
    skew_x = xx + 0.18 * yy
    d = np.abs(skew_x) * 1.35 + np.abs(yy - 0.08 * np.sign(xx))
    inside = d <= 0.86
    outline = inside & (d >= 0.74)
    lit = inside & (~outline) & (skew_x < 0.05)
    col = np.where(lit[..., None], _mix(PALE_MINT, EMERALD, np.clip((yy + 1.0) * 0.5, 0.0, 1.0)), _mix(FOREST, DARK_EM, np.clip(0.8 - yy * 0.5, 0.0, 1.0)))
    col = np.where(outline[..., None], INK_BLK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 255, 0).astype(np.uint8)
    return out


def paint_crown_spike(w=72, h=144):
    """Cel-shaded faceted spike with crisp dark ink border (balanced thickness)."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    half_w = 0.03 + 0.88 * (yy ** 0.88)
    d = np.abs(xx)
    inside = d <= half_w
    outline = inside & ((d >= half_w - 0.085) | (yy <= 0.035) | (yy >= 0.965))
    lit = inside & (~outline) & (xx < 0.06)
    hi = inside & (~outline) & (xx >= -0.32) & (xx < 0.06)
    shd = inside & (~outline) & (xx >= 0.06)
    col = np.zeros((h, w, 3), dtype=np.float32)
    col = np.where(lit[..., None], _mix(PALE_MINT, EMERALD, yy * 0.8), col)
    col = np.where(hi[..., None], _mix(SPEC_MINT, MINT, yy * 0.7), col)
    col = np.where(shd[..., None], _mix(DARK_EM, FOREST, 0.35 + 0.45 * yy), col)
    col = np.where(outline[..., None], INK_BLK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 255, 0).astype(np.uint8)
    return out


def paint_tall_pyramidal_spike(w=64, h=180):
    """Phase 2 tall crystal pillar: BRIGHT luminous emerald-mint tip & central vein framed by crisp thin ink edges."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    half_w = 0.04 + 0.86 * (yy ** 0.88)
    d = np.abs(xx)
    inside = d <= half_w
    ridge = np.exp(-((d / np.maximum(0.07, half_w * 0.30)) ** 2))
    outline = inside & (d >= half_w - 0.09)
    # Bright luminous tip at yy=0 -> emerald body -> deep emerald base at yy=1
    base_col = _mix(SPEC_MINT, EMERALD, np.clip(yy * 1.15, 0.0, 1.0))
    base_col = _mix(base_col, DARK_EM, np.clip((yy - 0.55) * 1.6, 0.0, 1.0))
    col = _mix(base_col, PALE_MINT, np.clip(ridge * (0.95 - 0.45 * yy), 0.0, 1.0))
    col = _mix(col, SPEC_MINT, np.clip((1.0 - yy * 3.0) * 0.9, 0.0, 1.0))
    col = np.where(outline[..., None], INK_BLK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 252, 0).astype(np.uint8)
    return out


def paint_wind_ribbon(w=160, h=48):
    """Curved tapered flanking wind ribbon with dark-emerald outer ink edge for day/night contrast."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    curve = 0.38 * np.sin(xx * math.pi * 1.15) - 0.12
    taper = np.maximum(0.0, np.sin(xx * math.pi)) ** 0.65
    dist = np.abs(yy - curve)
    env = np.exp(-((dist / np.maximum(0.06, 0.24 * taper)) ** 2))
    col = _mix(PALE_MINT, EMERALD, np.clip(dist * 2.2, 0.0, 1.0))
    col = _mix(col, FOREST, np.clip((dist - 0.16) * 4.5, 0.0, 1.0))
    col = _mix(col, INK_BLK, np.clip((dist - 0.26) * 5.0, 0.0, 1.0))
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where((env > 0.12) & (taper > 0.05), env * taper * 250.0, 0.0).clip(0, 255).astype(np.uint8)
    return out


def paint_vortex_column(w=96, h=180):
    """Organic asymmetric upward-swirling anime soul-flame vortex (NO rigid X-lattice traffic cone!)."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    # Dynamic asymmetric sway & flame-tongue silhouette tapering smoothly to wispy top
    sway = 0.08 * np.sin(yy * 7.5 + 0.6) * (1.0 - yy)
    tongue = 0.16 * np.sin(yy * 12.0 + np.sign(xx - sway) * 1.4) * (1.0 - yy * 0.75)
    hw = np.clip(0.08 + 0.80 * (yy ** 0.66) + tongue * 0.40, 0.04, 0.96)
    d = np.abs(xx - sway) / hw
    inside = (d < 1.0) & (yy > 0.02)

    # Single-direction upward spiral wind ribbons (clockwise — NO crossing X-grid!)
    s1 = np.exp(-((np.sin(yy * 9.5 + (xx - sway) * 3.8 + 0.4)) / 0.30) ** 2)
    s2 = np.exp(-((np.sin(yy * 15.0 + (xx - sway) * 2.4 + 2.1)) / 0.24) ** 2) * 0.75
    core = np.exp(-((d / 0.30) ** 2))
    ink_streak = np.clip(np.exp(-((np.sin(yy * 9.5 + (xx - sway) * 3.8 + 1.9)) / 0.20) ** 2) * (0.4 + 0.6 * d), 0.0, 1.0)
    edge_ink = inside & (d > 0.85)
    fade_bot = np.clip((1.0 - yy) * 12.0, 0.0, 1.0)
    # Soft organic flame-tongue apex breakup instead of sharp blurry cone point
    fade_top = np.clip((yy - 0.04) * 3.2, 0.0, 1.0)

    col = _mix(FOREST, DARK_EM, np.clip((1.0 - d) * 1.2, 0.0, 1.0))
    col = _mix(col, EMERALD, np.clip(s1 * 0.95 + s2 * 0.65 + (1.0 - d) * 0.5, 0.0, 1.0))
    col = _mix(col, PALE_MINT, np.clip(core * 0.95 + s1 * 0.42 * (1.0 - yy * 0.5), 0.0, 1.0))
    col = _mix(col, SPEC_MINT, np.clip(core * (1.0 - yy * 0.35) * 0.92, 0.0, 1.0))
    col = _mix(col, INK_BLK, np.clip(ink_streak * 0.68 * (1.0 - core * 0.65), 0.0, 1.0))
    col = np.where(edge_ink[..., None], INK_BLK, col)

    alpha = np.where(inside, (140.0 + 90.0 * core + 55.0 * s1 + 30.0 * s2) * fade_top * np.maximum(0.55, fade_bot), 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_foot_diamond(w=64, h=96):
    """Two-tone faceted anime emerald diamond crystal with crisp ink border & luminous specular ridge."""
    yy, xx = np.meshgrid(np.linspace(-1.0, 1.0, h), np.linspace(-1.0, 1.0, w), indexing="ij")
    # Sharper elongated diamond facet silhouette
    d = np.abs(xx) * 1.48 + np.abs(yy)
    inside = d <= 0.90
    outline = inside & (d >= 0.78)
    ridge = np.abs(xx) < 0.075
    left_facet = inside & (~outline) & (xx <= 0.0)
    right_facet = inside & (~outline) & (xx > 0.0)
    center_gem = np.exp(-((xx / 0.24) ** 2 + (yy / 0.36) ** 2))

    col = np.zeros((h, w, 3), dtype=np.float32)
    # Bright luminous mint-white left bevel facet vs rich spectral emerald right facet
    col = np.where(left_facet[..., None], _mix(SPEC_MINT, MINT, np.clip(d * 1.08, 0.0, 1.0)), col)
    col = np.where(right_facet[..., None], _mix(EMERALD, DARK_EM, np.clip(d * 1.15, 0.0, 1.0)), col)
    col = np.where((inside & (~outline))[..., None], _mix(col, SPEC_MINT, np.clip(center_gem * 0.70, 0.0, 1.0)), col)
    col = np.where((inside & (~outline) & ridge)[..., None], _mix(col, np.array([255.0, 255.0, 255.0]), 0.55), col)
    col = np.where(outline[..., None], INK_BLK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(inside, 255, 0).astype(np.uint8)
    return out


def paint_cel_dragon_panel(w=64, h=64, glowing=False):
    """Deep emerald cel-shaded armor panel with 8% pitch-black ink trim for crisp day/night contrast."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    edge = (xx < 0.08) | (xx > 0.92) | (yy < 0.08) | (yy > 0.92)
    if glowing:
        d = np.hypot(xx - 0.5, yy - 0.5)
        col = _mix(MINT, EMERALD, np.clip(d * 1.45, 0.0, 1.0))
        col = _mix(col, DARK_EM, np.clip((d - 0.38) * 2.6, 0.0, 1.0))
    else:
        col = np.where(((xx + yy * 0.5) < 0.58)[..., None], EMERALD, DARK_EM)
        col = np.where(((xx + yy * 0.5) >= 0.96)[..., None], FOREST, col)
        col = np.where(((xx + yy) > 1.52)[..., None], INK_DK, col)
    col = np.where(edge[..., None], INK_BLK, col)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = 255
    return out


def paint_dragon_wing_membrane(w=160, h=112):
    """Wide razor-sharp swept anime comic-ink dragon wing with crisp outer ink outline for daylight snow."""
    yy, xx = np.meshgrid(np.linspace(0.0, 1.0, h), np.linspace(0.0, 1.0, w), indexing="ij")
    lead = 0.04 + 0.22 * (xx ** 1.35) - 0.06 * np.sin(xx * math.pi)
    scallop = 0.19 * np.abs(np.sin(xx * math.pi * 3.5)) * (1.0 - 0.35 * xx)
    trail = 0.98 - 0.52 * (xx ** 1.15) - scallop
    inside = (yy >= lead) & (yy <= trail) & (xx <= 0.98) & (xx >= 0.01)

    ang = np.arctan2(yy - 0.05, np.maximum(0.01, xx - 0.01))
    rib_angles = [0.24, 0.54, 0.86, 1.18]
    rib = np.zeros_like(xx, dtype=bool)
    for ra in rib_angles:
        rib |= np.abs(ang - ra) < 0.036
    # Crisp dark-ink outline all the way around leading edge, outer wingtip, root & scalloped trailing edge
    outer_ink = inside & (((yy - lead) < 0.058) | ((trail - yy) < 0.050) | (xx > 0.945) | (xx < 0.035))
    lead_glow = inside & (yy >= lead + 0.058) & (yy <= lead + 0.115)
    energy = np.exp(-(((yy - (lead + 0.28)) / 0.14) ** 2)) * (0.35 + 0.65 * xx)

    col = _mix(EMERALD, DARK_EM, np.clip((yy - lead) * 1.35 + (xx - 0.35) * 0.6, 0.0, 1.0))
    col = _mix(col, FOREST, np.clip((yy - 0.58) * 1.25, 0.0, 1.0))
    col = _mix(col, PALE_MINT, np.clip(energy * 0.68, 0.0, 1.0))
    col = np.where(lead_glow[..., None], PALE_MINT, col)
    col = np.where((rib | outer_ink)[..., None], INK_BLK, col)
    alpha = np.where(inside, np.where(rib | outer_ink, 255.0, 228.0 * (1.0 - 0.18 * yy)), 0.0)
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = alpha.clip(0, 255).astype(np.uint8)
    return out


def paint_polygon_ring(size=248):
    """Sharp 10-sided polygonal shockwave ring for Soul Crusher Phase 1."""
    _, _, r, ang = _grid(size)
    n_sides = 10
    sector = ((ang + math.pi) % (2.0 * math.pi / n_sides)) - (math.pi / n_sides)
    r_poly = r * np.cos(sector) / math.cos(math.pi / n_sides)
    outer = np.exp(-((r_poly - 0.84) / 0.052) ** 2)
    inner = np.exp(-((r_poly - 0.74) / 0.025) ** 2)
    col = _mix(INK_BLK, EMERALD, np.clip(outer * 1.2, 0.0, 1.0))
    col = _mix(col, SPEC_MINT, np.clip((outer - 0.72) * 3.0, 0.0, 1.0))
    alpha = np.maximum(outer * 250.0, inner * 180.0)
    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[..., :3] = col.clip(0, 255).astype(np.uint8)
    out[..., 3] = np.where(r_poly <= 0.98, alpha, 0.0).clip(0, 255).astype(np.uint8)
    return out


# ---------------------------------------------------------------------------
# BetterModel Rig Builder (20 TPS keyframe snap)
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
        assert name not in self._gmap, f"Duplicate bone name: {name}"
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
        def _face_uv(fn):
            if double_plane is not None and fn not in double_plane:
                return {"uv": [0, 0, 0, 0], "texture": None}
            if fn == "down" and double_plane is not None and "up" in double_plane and "down" in double_plane:
                return {"uv": [uv[0], uv[3], uv[2], uv[1]], "texture": 0}
            return {"uv": list(uv), "texture": 0}

        faces = {fn: _face_uv(fn) for fn in ("north", "east", "south", "west", "up", "down")}
        el = {
            "name": name, "box_uv": False, "rescale": False, "locked": False,
            "light_emission": int(light_emission), "render_order": "default",
            "allow_mirror_modeling": True,
            "from": [round(float(v), 3) for v in f], "to": [round(float(v), 3) for v in t],
            "autouv": 0, "color": 0,
            "origin": [round(float(v), 3) for v in orig], "rotation": [round(float(v), 3) for v in rot],
            "faces": faces, "type": "cube", "uuid": eu,
        }
        self.elements.append(el)
        self._gmap[bone][1]["children"].append(eu)
        return eu

    def add_cyl_wall(self, parent_bone, prefix, radius, height, uv, sides=12, y0=0.0, emit=14):
        """Builds a smooth closed cylindrical shockwave wall (12-sided default)."""
        half_w = radius * math.tan(math.pi / sides) * 1.04
        for i in range(sides):
            ang_deg = i * (360.0 / sides)
            ang = math.radians(ang_deg)
            px, pz = math.sin(ang) * radius, math.cos(ang) * radius
            self.add_box(parent_bone, f"{prefix}_p_{i}",
                         [px - half_w, y0, pz - 0.12], [px + half_w, y0 + height, pz + 0.12],
                         uv, rot=(0, ang_deg, 0), origin=(px, y0 + height * 0.5, pz),
                         light_emission=emit, double_plane=("north", "south"))

    def add_anim(self, name, length, loop_mode, bone_tracks):
        animators = {}
        for bname, channels in bone_tracks.items():
            bu = self._gmap[bname][0]["uuid"]
            kfs = []
            for ch, pts in channels.items():
                seen_t = set()
                for pt in pts:
                    t, x, y, z = pt[:4]
                    ts = round(round(float(t) * 20.0) / 20.0, 2)
                    if ts in seen_t:
                        continue
                    seen_t.add(ts)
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
                "folder": "vfx", "namespace": "soul_axe", "id": "0",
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


def save_vfx(builder, sheets):
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    BM_DIR.mkdir(parents=True, exist_ok=True)
    RENDERS_DIR.mkdir(parents=True, exist_ok=True)
    d = builder.to_dict()
    p = MODELS_DIR / f"{builder.name}.bbmodel"
    p.write_text(json.dumps(d), encoding="utf-8")
    builder.atlas.save_pair(MODELS_DIR / f"{builder.name}.png")
    shutil.copy2(p, BM_DIR / p.name)
    for anim, times, out_name in sheets:
        studio.make_contact_sheet(p, RENDERS_DIR / out_name, anim_arg=anim, times_arg=",".join(str(t) for t in times), panel_size=360)
    print(f"Saved v4 VFX {builder.name}: {len(builder.elements)} cubes, {len(builder.groups)} bones, {len(builder.animations)} anims")
    return p


# ---------------------------------------------------------------------------
# 1. soul_axe_vfx_slash — Heavy tapered anime crescents + curved spark arcs + impact flare
# ---------------------------------------------------------------------------
def build_slash():
    atlas = SpriteAtlas512()
    uv_open = atlas.put_sprite(paint_open_crescent(248, arc_deg=150.0, thin_wide=False), emit_lum=105)
    uv_vert = atlas.put_sprite(paint_open_crescent(248, arc_deg=165.0, thin_wide=False), emit_lum=105)
    uv_wide = atlas.put_sprite(paint_open_crescent(248, arc_deg=158.0, thin_wide=True), emit_lum=105)
    uv_spark = atlas.put_sprite(paint_slash_spark_arc(128), emit_lum=110)
    uv_flare = atlas.put_sprite(paint_impact_flare(128), emit_lum=110)

    b = VfxModelBuilder("soul_axe_vfx_slash", atlas)
    b.add_bone("root", (0, 0, 0))

    b.add_bone("vfx_open_pivot", (0, 14, 0), "root")
    b.add_box("vfx_open_pivot", "vfx_open_plane", [-34, 13.9, -34], [34, 14.1, 34], uv_open,
              light_emission=14, double_plane=("up", "down"))
    b.add_box("vfx_open_pivot", "vfx_open_spark", [-38, 15.2, -38], [38, 15.4, 38], uv_spark,
              light_emission=15, double_plane=("up", "down"))

    b.add_bone("vfx_vert_pivot", (0, 18, 0), "root")
    b.add_box("vfx_vert_pivot", "vfx_vert_plane", [-0.15, -16, -34], [0.15, 52, 34], uv_vert,
              light_emission=14, double_plane=("east", "west"))

    b.add_bone("vfx_wide_pivot", (0, 14, 0), "root")
    b.add_box("vfx_wide_pivot", "vfx_wide_plane", [-40, 13.9, -40], [40, 14.1, 40], uv_wide,
              light_emission=15, double_plane=("up", "down"))
    b.add_box("vfx_wide_pivot", "vfx_wide_spark", [-44, 15.2, -44], [44, 15.4, 44], uv_spark,
              light_emission=15, double_plane=("up", "down"))

    # Crisp ground impact flare visible on overhead slam contact
    b.add_bone("vfx_impact_flare", (0, 1.0, -18), "root")
    b.add_box("vfx_impact_flare", "vfx_flare_p", [-18, 0.9, -36], [18, 1.1, 0], uv_flare,
              light_emission=15, double_plane=("up", "down"))

    def hide(dur):
        return [(0.0, 0, 0, 0, "linear"), (dur, 0, 0, 0, "linear")]

    b.add_anim("cleave_wide_r", 0.50, "once", {
        "vfx_open_pivot": {
            "rotation": [(0.0, 12, -55, -14), (0.15, 12, 5, -14), (0.30, 12, 36, -14), (0.50, 12, 62, -14)],
            "scale": [(0.0, 0.40, 1.0, 0.40), (0.15, 1.25, 1.0, 1.25), (0.30, 1.38, 1.0, 1.38), (0.45, 1.35, 0.05, 1.35), (0.50, 0, 0, 0)],
        },
        "vfx_vert_pivot": {"scale": hide(0.50)},
        "vfx_wide_pivot": {"scale": hide(0.50)},
        "vfx_impact_flare": {"scale": hide(0.50)},
    })

    b.add_anim("cleave_wide_l", 0.50, "once", {
        "vfx_open_pivot": {
            "rotation": [(0.0, -12, 55, 14), (0.15, -12, -5, 14), (0.30, -12, -36, 14), (0.50, -12, -62, 14)],
            "scale": [(0.0, 0.40, 1.0, 0.40), (0.15, 1.28, 1.0, 1.28), (0.30, 1.40, 1.0, 1.40), (0.45, 1.35, 0.05, 1.35), (0.50, 0, 0, 0)],
        },
        "vfx_vert_pivot": {"scale": hide(0.50)},
        "vfx_wide_pivot": {"scale": hide(0.50)},
        "vfx_impact_flare": {"scale": hide(0.50)},
    })

    b.add_anim("cleave_overhead", 0.60, "once", {
        "vfx_open_pivot": {"scale": hide(0.60)},
        "vfx_wide_pivot": {"scale": hide(0.60)},
        "vfx_vert_pivot": {
            "position": [(0.0, 0, 10, 0), (0.15, 0, -8, -6), (0.30, 0, -12, -8, "linear"), (0.50, 0, -14, -8), (0.60, 0, -14, -8)],
            "rotation": [(0.0, 62, 0, 0), (0.15, 4, 0, 0), (0.30, -14, 0, 0, "linear"), (0.50, -32, 0, 0), (0.60, -36, 0, 0)],
            "scale": [(0.0, 1.0, 0.40, 0.40), (0.15, 1.0, 1.28, 1.28), (0.25, 1.0, 1.25, 1.25, "linear"), (0.45, 0.35, 0.55, 0.55), (0.60, 0, 0, 0)],
        },
        "vfx_impact_flare": {
            "scale": [(0.0, 0, 0, 0), (0.10, 0.2, 1.0, 0.2), (0.15, 1.35, 1.0, 1.35), (0.30, 1.65, 1.0, 1.65), (0.50, 0.2, 0.1, 0.2), (0.60, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (0.60, 0, 90, 0, "linear")],
        },
    })

    b.add_anim("cleave_followup_wide", 0.60, "once", {
        "vfx_open_pivot": {"scale": hide(0.60)},
        "vfx_vert_pivot": {"scale": hide(0.60)},
        "vfx_impact_flare": {"scale": hide(0.60)},
        "vfx_wide_pivot": {
            "rotation": [(0.0, -16, 70, 14), (0.15, -16, 0, 14), (0.30, -16, -40, 14), (0.60, -16, -75, 14)],
            "scale": [(0.0, 0.40, 1.0, 0.40), (0.15, 1.38, 1.0, 1.38), (0.35, 1.54, 1.0, 1.54), (0.50, 1.35, 0.05, 1.35), (0.60, 0, 0, 0)],
        },
    })

    return save_vfx(b, [
        ("cleave_wide_r", [0.05, 0.15, 0.30, 0.45], "soul_axe_vfx_slash_sheet.png"),
        ("cleave_overhead", [0.05, 0.15, 0.25, 0.45], "soul_axe_vfx_overhead_sheet.png"),
        ("cleave_followup_wide", [0.05, 0.15, 0.30, 0.50], "soul_axe_vfx_followup_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 2. soul_axe_vfx_resonance — Seamless tilted 5-shard loop + 12-side monotonic outward burst
# ---------------------------------------------------------------------------
def build_resonance():
    atlas = SpriteAtlas512()
    uv_disc = atlas.put_sprite(paint_star_floor_disc(248), emit_lum=105)
    uv_wall = atlas.put_sprite(paint_cylinder_wall_band(128, 48), emit_lum=108)
    uv_shard = atlas.put_sprite(paint_foot_diamond(64, 96), emit_lum=105)
    uv_debris = atlas.put_sprite(paint_debris_shard(48, 64), emit_lum=108)

    b = VfxModelBuilder("soul_axe_vfx_resonance", atlas)
    b.add_bone("root", (0, 0, 0))

    b.add_bone("vfx_floor_disc", (0, 0.8, 0), "root")
    b.add_box("vfx_floor_disc", "vfx_floor_plane", [-32, 0.7, -32], [32, 0.9, 32], uv_disc,
              light_emission=14, double_plane=("up", "down"))

    # Smooth 12-sided cylindrical shockwave wall with jagged anime energy crest
    b.add_bone("vfx_cyl_wall", (0, 0.5, 0), "root")
    b.add_cyl_wall("vfx_cyl_wall", "vfx_cw", radius=28.0, height=13.0, uv=uv_wall, sides=12, y0=0.5, emit=14)

    # 5 outward-tilted crossed 3D emerald diamond prisms (zero edge-on disappearance from any 360° angle!)
    b.add_bone("vfx_orbit", (0, 4.0, 0), "root")
    for i in range(5):
        ang_deg = i * 72.0
        ang = math.radians(ang_deg)
        ox, oz = math.sin(ang) * 15.0, math.cos(ang) * 15.0
        bn = f"vfx_foot_shard_{i}"
        b.add_bone(bn, (ox, 4.0, oz), "vfx_orbit", rotation=(52.0, ang_deg, 0.0))
        b.add_box(bn, f"vfx_fs_ns_{i}", [ox - 3.2, 1.5, oz - 0.14], [ox + 3.2, 9.2, oz + 0.14],
                  uv_shard, light_emission=15, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_fs_ew_{i}", [ox - 0.14, 1.65, oz - 3.0], [ox + 0.14, 9.05, oz + 3.0],
                  uv_shard, light_emission=15, double_plane=("east", "west"))

    # Jagged radial crystal burst sparks (crossed for 3D readability)
    for i in range(4):
        ang_deg = i * 90.0 + 25.0
        ang = math.radians(ang_deg)
        wx, wz = math.sin(ang) * 14.5, math.cos(ang) * 14.5
        bn = f"vfx_burst_shard_{i}"
        b.add_bone(bn, (wx, 2.5, wz), "root", rotation=(24.0, ang_deg, 0.0))
        b.add_box(bn, f"vfx_bs_ns_{i}", [wx - 3.0, 1.0, wz - 0.12], [wx + 3.0, 8.8, wz + 0.12],
                  uv_debris, light_emission=14, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_bs_ew_{i}", [wx - 0.12, 1.2, wz - 2.6], [wx + 0.12, 8.6, wz + 2.6],
                  uv_debris, light_emission=14, double_plane=("east", "west"))

    b.add_anim("orbit_idle", 1.00, "loop", {
        "vfx_orbit": {"rotation": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 360, 0, "linear")]},
        "vfx_floor_disc": {"scale": [(0.0, 0.42, 1.0, 0.42, "linear"), (1.0, 0.42, 1.0, 0.42, "linear")]},
        "vfx_cyl_wall": {"scale": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 0, 0, "linear")]},
        "vfx_burst_shard_0": {"scale": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 0, 0, "linear")]},
        "vfx_burst_shard_1": {"scale": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 0, 0, "linear")]},
        "vfx_burst_shard_2": {"scale": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 0, 0, "linear")]},
        "vfx_burst_shard_3": {"scale": [(0.0, 0, 0, 0, "linear"), (1.0, 0, 0, 0, "linear")]},
    })

    # Monotonic outward expansion on floor disc, cylinder wall, and shards
    bt = {
        "vfx_floor_disc": {
            "scale": [(0.0, 0.25, 1.0, 0.25, "linear"), (0.15, 0.85, 1.0, 0.85, "linear"), (0.40, 1.30, 1.0, 1.30, "linear"), (0.65, 1.65, 0.3, 1.65, "linear"), (0.80, 1.85, 0.02, 1.85, "linear")],
            "rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 90, 0, "linear")],
        },
        "vfx_cyl_wall": {
            "scale": [(0.0, 0.35, 0.5, 0.35, "linear"), (0.15, 0.95, 1.2, 0.95, "linear"), (0.40, 1.40, 0.95, 1.40, "linear"), (0.65, 1.75, 0.35, 1.75, "linear"), (0.80, 1.95, 0.02, 1.95, "linear")],
            "rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, -120, 0, "linear")],
        },
        "vfx_orbit": {
            "scale": [(0.0, 0.30, 0.6, 0.30, "linear"), (0.15, 0.95, 1.1, 0.95, "linear"), (0.40, 1.45, 0.9, 1.45, "linear"), (0.65, 1.85, 0.35, 1.85, "linear"), (0.80, 0, 0, 0, "linear")],
            "rotation": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 270, 0, "linear")],
        },
    }
    for i in range(4):
        d = i * 0.05
        bt[f"vfx_burst_shard_{i}"] = {
            "position": [(d, 0, 0, 0, "linear"), (0.75, 0, 12, 0, "linear")],
            "scale": [(0.0, 0, 0, 0), (d + 0.05, 0.9, 1.0, 0.9), (0.50, 1.1, 1.0, 1.1), (0.80, 0, 0, 0)],
        }
    b.add_anim("shockwave_burst", 0.80, "once", bt)

    return save_vfx(b, [
        ("shockwave_burst", [0.05, 0.15, 0.35, 0.65], "soul_axe_vfx_resonance_sheet.png"),
        ("orbit_idle", [0.0, 0.25, 0.50, 0.95], "soul_axe_vfx_resonance_loop_seam.png"),
    ])


# ---------------------------------------------------------------------------
# 3. soul_axe_vfx_ground — Cracks + 3D crater-rim wedges + jagged rock/soul debris
# ---------------------------------------------------------------------------
def build_ground():
    atlas = SpriteAtlas512()
    uv_fis = atlas.put_sprite(paint_fissure_beam_and_cracks(248), emit_lum=105)
    uv_collar = atlas.put_sprite(paint_swirl_collar_ring(248), emit_lum=110)
    uv_debris = atlas.put_sprite(paint_debris_shard(48, 64), emit_lum=106)
    uv_ridge = atlas.put_sprite(paint_crown_spike(72, 144), emit_lum=106)

    b = VfxModelBuilder("soul_axe_vfx_ground", atlas)
    b.add_bone("root", (0, 0, 0))
    b.add_bone("vfx_cracks", (0, 0.7, 0), "root")
    b.add_box("vfx_cracks", "vfx_crack_plane", [-34, 0.6, -34], [34, 0.8, 34], uv_fis,
              light_emission=14, double_plane=("up", "down"))
    b.add_bone("vfx_collar_a", (0, 1.5, 0), "root")
    b.add_box("vfx_collar_a", "vfx_collar_a_p", [-34, 1.4, -34], [34, 1.6, 34], uv_collar,
              light_emission=13, double_plane=("up", "down"))
    b.add_bone("vfx_collar_b", (0, 3.8, 0), "root")
    b.add_box("vfx_collar_b", "vfx_collar_b_p", [-28, 3.7, -28], [28, 3.9, 28], uv_collar,
              light_emission=13, double_plane=("up", "down"))

    # 4 low angled 3D crater-rim ridge wedges around r=10 for real ground relief
    for i in range(4):
        ang_deg = i * 90.0 + 45.0
        ang = math.radians(ang_deg)
        rx, rz = math.sin(ang) * 10.0, math.cos(ang) * 10.0
        bn = f"vfx_rim_{i}"
        b.add_bone(bn, (rx, 0.0, rz), "root", rotation=(28.0, ang_deg, 0.0))
        b.add_box(bn, f"vfx_rim_w_{i}", [rx - 4.2, 0.0, rz - 0.16], [rx + 4.2, 6.2, rz + 0.16],
                  uv_ridge, light_emission=13, double_plane=("north", "south"))

    # 4 jagged cel-shaded obsidian/emerald debris splinters arcing up & outward
    for i in range(4):
        ang = i * math.pi * 0.5 + 0.35
        ex, ez = math.cos(ang) * 9.0, math.sin(ang) * 9.0
        bn = f"vfx_debris_{i}"
        b.add_bone(bn, (ex, 1.5, ez), "root")
        b.add_box(bn, f"vfx_deb_a_{i}", [ex - 2.6, 0.6, ez - 0.12], [ex + 2.6, 6.2, ez + 0.12],
                  uv_debris, light_emission=14, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_deb_b_{i}", [ex - 0.12, 0.6, ez - 2.6], [ex + 0.12, 6.2, ez + 2.6],
                  uv_debris, light_emission=14, double_plane=("east", "west"))

    ft = {
        "vfx_cracks": {"scale": [(0.0, 0.15, 1.0, 0.15), (0.15, 1.05, 1.0, 1.05), (0.70, 1.15, 1.0, 1.15), (0.85, 0.85, 0.4, 0.85), (1.00, 0, 0, 0)]},
        "vfx_collar_a": {
            "scale": [(0.0, 0.15, 1.0, 0.15), (0.20, 1.15, 1.0, 1.15), (0.75, 1.35, 0.5, 1.35), (0.85, 0.9, 0.1, 0.9), (1.00, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (1.00, 0, 210, 0, "linear")],
        },
        "vfx_collar_b": {"scale": [(0.0, 0, 0, 0, "linear"), (1.00, 0, 0, 0, "linear")]},
    }
    for i in range(4):
        d = i * 0.05
        ang = i * math.pi * 0.5 + 0.35
        ft[f"vfx_rim_{i}"] = {"scale": [(0.0, 0, 0, 0), (0.10, 1.0, 1.1, 1.0), (0.65, 1.0, 0.85, 1.0), (0.95, 0, 0, 0)]}
        ft[f"vfx_debris_{i}"] = {
            "position": [(d, 0, 0, 0), (0.40, math.cos(ang) * 7.0, 12.0, math.sin(ang) * 7.0), (0.75, math.cos(ang) * 12.0, 2.0, math.sin(ang) * 12.0)],
            "rotation": [(d, 0, 0, 0), (0.75, 160, 90, 80)],
            "scale": [(0.0, 0, 0, 0), (d + 0.05, 1.1, 1.1, 1.1), (0.65, 0.5, 0.5, 0.5), (0.75, 0, 0, 0)],
        }
    b.add_anim("fissure_slam", 1.00, "once", ft)

    rt = {
        "vfx_cracks": {"scale": [(0.0, 0.15, 1.0, 0.15), (0.20, 1.60, 1.0, 1.60), (1.40, 1.80, 1.0, 1.80), (1.80, 0, 0, 0)]},
        "vfx_collar_a": {
            "scale": [(0.0, 0.15, 1.0, 0.15), (0.25, 1.65, 1.0, 1.65), (1.45, 2.10, 0.35, 2.10), (1.80, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (1.80, 0, 360, 0, "linear")],
        },
        "vfx_collar_b": {
            "scale": [(0.0, 0.10, 1.0, 0.10), (0.30, 1.35, 1.0, 1.35), (1.45, 1.85, 0.30, 1.85), (1.80, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (1.80, 0, -420, 0, "linear")],
        },
    }
    for i in range(4):
        d = i * 0.05
        ang = i * math.pi * 0.5 + 0.35
        rt[f"vfx_rim_{i}"] = {"scale": [(0.0, 0, 0, 0), (0.15, 1.4, 1.4, 1.4), (1.35, 1.35, 1.1, 1.35), (1.80, 0, 0, 0)]}
        rt[f"vfx_debris_{i}"] = {
            "position": [(d, 0, 0, 0), (0.55, math.cos(ang) * 14.0, 22.0, math.sin(ang) * 14.0), (1.15, math.cos(ang) * 22.0, 2.0, math.sin(ang) * 22.0)],
            "rotation": [(d, 0, 0, 0), (1.15, 220, 140, 100)],
            "scale": [(0.0, 0, 0, 0), (d + 0.10, 1.35, 1.35, 1.35), (1.00, 0.6, 0.6, 0.6), (1.20, 0, 0, 0)],
        }
    b.add_anim("requiem_crater", 1.80, "once", rt)

    return save_vfx(b, [
        ("fissure_slam", [0.05, 0.15, 0.40, 0.85], "soul_axe_vfx_ground_sheet.png"),
        ("requiem_crater", [0.10, 0.35, 0.90, 1.60], "soul_axe_vfx_requiem_crater_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 4. soul_axe_vfx_crusher — Symmetric radial crown flare + overlapping bright crystal pillars
# ---------------------------------------------------------------------------
def build_crusher():
    atlas = SpriteAtlas512()
    uv_crown = atlas.put_sprite(paint_crown_spike(72, 144), emit_lum=105)
    uv_tall = atlas.put_sprite(paint_tall_pyramidal_spike(64, 180), emit_lum=105)
    uv_poly = atlas.put_sprite(paint_polygon_ring(248), emit_lum=108)

    b = VfxModelBuilder("soul_axe_vfx_crusher", atlas)
    b.add_bone("root", (0, 0, 0))
    b.add_bone("vfx_poly_ring", (0, 0.8, 0), "root")
    b.add_box("vfx_poly_ring", "vfx_poly_plane", [-34, 0.7, -34], [34, 0.9, 34], uv_poly,
              light_emission=14, double_plane=("up", "down"))

    tracks = {
        "vfx_poly_ring": {
            "scale": [(0.0, 0.15, 1.0, 0.15), (0.15, 1.15, 1.0, 1.15), (0.50, 1.45, 1.0, 1.45), (0.90, 1.50, 0.75, 1.50), (1.15, 1.55, 0.05, 1.55), (1.20, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (1.20, 0, 80, 0, "linear")],
        }
    }

    # Phase 1 (0.00-0.55s): 8 SYMMETRIC outward-flaring crown spikes (+ang_deg matches mat_rot_y!)
    for i in range(8):
        ang_deg = i * 45.0
        ang = math.radians(ang_deg)
        sx, sz = math.sin(ang) * 15.5, math.cos(ang) * 15.5
        bn = f"vfx_crn_{i}"
        b.add_bone(bn, (sx, 0.0, sz), "root", rotation=(36.0, ang_deg, 0.0))
        # Stagger heights & widths slightly to eliminate coplanar z-fighting stipple!
        b.add_box(bn, f"vfx_crn_a_{i}", [sx - 5.8, 0.0, sz - 0.14], [sx + 5.8, 32.0, sz + 0.14],
                  uv_crown, light_emission=14, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_crn_b_{i}", [sx - 0.14, 0.2, sz - 5.6], [sx + 0.14, 31.6, sz + 5.6],
                  uv_crown, light_emission=14, double_plane=("east", "west"))
        d = (i % 2) * 0.05
        tracks[bn] = {
            "scale": [(0.0, 0, 0, 0), (d + 0.05, 0.95, 1.12, 0.95), (0.25, 1.15, 1.32, 1.15), (0.45, 0.85, 0.55, 0.85), (0.55, 0, 0, 0)]
        }

    # Phase 2 (0.25-1.15s, overlapping Phase 1!): 10 chunky bright-tipped crystal pillars
    tall_pts = [(0, 0, 54), (-12, -8, 46), (12, -8, 46), (-18, 8, 42), (18, 8, 42),
                (-8, 18, 48), (8, 18, 48), (-22, -14, 38), (22, -14, 38), (0, -20, 44)]
    for i, (tx, tz, th) in enumerate(tall_pts):
        bn = f"vfx_tspike_{i}"
        b.add_bone(bn, (tx, 0.0, tz), "root")
        b.add_box(bn, f"vfx_ts_a_{i}", [tx - 5.2, 0.0, tz - 0.14], [tx + 5.2, th, tz + 0.14],
                  uv_tall, light_emission=14, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_ts_b_{i}", [tx - 0.14, 0.2, tz - 5.0], [tx + 0.14, th - 0.4, tz + 5.0],
                  uv_tall, light_emission=14, double_plane=("east", "west"))
        d = 0.25 + (i % 3) * 0.05
        tracks[bn] = {
            "scale": [(0.0, 0, 0, 0), (d, 0.55, 0.2, 0.55), (d + 0.15, 1.05, 1.18, 1.05), (0.85, 0.95, 1.0, 0.95), (1.10, 0.45, 0.10, 0.45), (1.15, 0, 0, 0)]
        }

    b.add_anim("spike_eruption", 1.20, "once", tracks)
    return save_vfx(b, [
        ("spike_eruption", [0.10, 0.30, 0.50, 0.85], "soul_axe_vfx_crusher_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 5. soul_axe_vfx_wraith — Dorsal spike wake + curved flanking wind ribbons
# ---------------------------------------------------------------------------
def build_wraith():
    atlas = SpriteAtlas512()
    uv_spike = atlas.put_sprite(paint_crown_spike(72, 144), emit_lum=106)
    uv_tall = atlas.put_sprite(paint_tall_pyramidal_spike(64, 180), emit_lum=105)
    uv_ribbon = atlas.put_sprite(paint_wind_ribbon(160, 48), emit_lum=108)

    b = VfxModelBuilder("soul_axe_vfx_wraith", atlas)
    b.add_bone("root", (0, 0, 0))

    # Curved flanking wind ribbons (left & right flanks — NEVER piercing dorsal cones!)
    ribbon_specs = [
        (-8.5, 12.0, 2.0, 0.0, 12.0, -14.0),
        (8.5, 12.0, 2.0, 0.0, -12.0, 14.0),
        (-11.5, 20.0, -8.0, 8.0, 16.0, -22.0),
        (11.5, 20.0, -8.0, 8.0, -16.0, 22.0),
    ]
    tracks = {}
    for i, (rx, ry, rz, rot_x, rot_y, rot_z) in enumerate(ribbon_specs):
        bn = f"vfx_ribbon_{i}"
        b.add_bone(bn, (rx, ry, rz), "root", rotation=(rot_x, rot_y, rot_z))
        b.add_box(bn, f"vfx_rib_p_{i}", [rx - 0.14, ry - 6.0, rz - 24.0], [rx + 0.14, ry + 6.0, rz + 22.0],
                  uv_ribbon, light_emission=15, double_plane=("east", "west"))
        d = (i // 2) * 0.05
        tracks[bn] = {
            "scale": [(0.0, 0, 0, 0), (d + 0.05, 1.0, 1.15, 1.2), (d + 0.25, 1.0, 0.9, 1.3), (0.45, 0, 0, 0, "linear"), (0.70, 0, 0, 0, "linear")]
        }

    # Erect dorsal row of 6 bright-tipped spikes erupting sequentially along -Z
    for i in range(6):
        z = 22.0 - i * 9.5
        h = 20.0 + i * 3.0
        bn = f"vfx_dorsal_{i}"
        uv = uv_tall if i % 2 == 0 else uv_spike
        b.add_bone(bn, (0, 0, z), "root", rotation=(-16.0, 0, 0))
        b.add_box(bn, f"vfx_d_a_{i}", [-5.2, 0.0, z - 0.14], [5.2, h, z + 0.14],
                  uv, light_emission=14, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_d_b_{i}", [-0.14, 0.2, z - 5.0], [0.14, h - 0.4, z + 5.0],
                  uv, light_emission=14, double_plane=("east", "west"))
        d = i * 0.05
        tracks[bn] = {
            "scale": [(0.0, 0, 0, 0), (d + 0.05, 0.9, 1.2, 0.9), (d + 0.20, 1.1, 1.25, 1.1), (0.55, 0.35, 0.25, 0.35), (0.65, 0, 0, 0)]
        }

    # Lateral debris shards blasting sideways & vanishing cleanly with the wake
    for i in range(4):
        side = -1.0 if i % 2 == 0 else 1.0
        z = 12.0 - i * 8.0
        bn = f"vfx_shard_{i}"
        b.add_bone(bn, (side * 7, 6, z), "root", rotation=(0, 0, side * 38))
        b.add_box(bn, f"vfx_sh_c_{i}", [side * 7 - 3.6, 2, z - 0.12], [side * 7 + 3.6, 13, z + 0.12],
                  uv_spike, light_emission=14, double_plane=("north", "south"))
        tracks[bn] = {
            "position": [(0.05, 0, 0, 0), (0.60, side * 14, 6, -4)],
            "scale": [(0.0, 0, 0, 0), (0.15, 1.0, 1.0, 1.0), (0.55, 0.2, 0.2, 0.2), (0.60, 0, 0, 0)],
        }

    b.add_anim("rush_spike_wake", 0.70, "once", tracks)
    return save_vfx(b, [
        ("rush_spike_wake", [0.05, 0.15, 0.30, 0.50], "soul_axe_vfx_wraith_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# 6. soul_axe_vfx_dragon — Sculpted anime spectral dragon + tapered spire + 12-side dual rings
# ---------------------------------------------------------------------------
def build_dragon():
    atlas = SpriteAtlas512()
    # Pack tallest/largest sprites first for clean 512x512 layout
    uv_disc = atlas.put_sprite(paint_star_floor_disc(192), emit_lum=105)
    uv_spire = atlas.put_sprite(paint_vortex_column(96, 180), emit_lum=105)
    uv_spike = atlas.put_sprite(paint_crown_spike(72, 144), emit_lum=105)
    uv_wing = atlas.put_sprite(paint_dragon_wing_membrane(160, 112), emit_lum=106)
    uv_wall = atlas.put_sprite(paint_cylinder_wall_band(128, 48), emit_lum=108)
    uv_trail = atlas.put_sprite(paint_wind_ribbon(160, 48), emit_lum=108)
    uv_armor = atlas.put_sprite(paint_cel_dragon_panel(64, 64, glowing=False), emit_lum=105)
    uv_glow = atlas.put_sprite(paint_cel_dragon_panel(64, 64, glowing=True), emit_lum=105)

    b = VfxModelBuilder("soul_axe_vfx_dragon", atlas)
    b.add_bone("root", (0, 0, 0))

    # Tapered vertical energy spire with spiraling comic-ink vortex ribbons
    b.add_bone("vfx_vortex", (0, 0, 0), "root")
    b.add_box("vfx_vortex", "vfx_vortex_a", [-16, 0, -0.2], [16, 72, 0.2], uv_spire,
              light_emission=15, double_plane=("north", "south"))
    b.add_box("vfx_vortex", "vfx_vortex_b", [-0.2, 0, -16], [0.2, 72, 16], uv_spire,
              light_emission=15, double_plane=("east", "west"))

    # Smooth 12-sided DUAL TIERED jagged-crest cylindrical shockwave rings
    b.add_bone("vfx_cyl_low", (0, 0.5, 0), "root")
    b.add_cyl_wall("vfx_cyl_low", "vfx_cl", radius=33.0, height=13.0, uv=uv_wall, sides=12, y0=0.5, emit=14)
    b.add_bone("vfx_cyl_high", (0, 20.0, 0), "root")
    b.add_cyl_wall("vfx_cyl_high", "vfx_ch", radius=21.0, height=9.5, uv=uv_wall, sides=12, y0=20.0, emit=15)

    # Ground impact 10-point star-burst flash disc beneath twin shockwave cylinders
    b.add_bone("vfx_impact_disc", (0, 0.8, 0), "root")
    b.add_box("vfx_impact_disc", "vfx_id_p", [-38, 0.7, -38], [38, 0.9, 38], uv_disc,
              light_emission=14, double_plane=("up", "down"))

    # Cluster of sharp cel-shaded crystal impact spikes
    spike_specs = [
        (0.0, 0.0, 42.0, 20.0, 0.0),
        (-11.0, -4.0, 32.0, 26.0, -24.0),
        (11.0, -4.0, 32.0, 26.0, 24.0),
        (-18.0, 6.0, 26.0, 34.0, -34.0),
        (18.0, 6.0, 26.0, 34.0, 34.0),
    ]
    tracks = {
        "vfx_vortex": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 0, 0, "linear"), (0.85, 0.35, 0.40, 0.35, "linear"), (0.95, 1.35, 1.32, 1.35), (1.15, 1.10, 1.48, 1.10), (1.40, 0.62, 1.25, 0.62), (1.85, 0.14, 0.70, 0.14), (2.00, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (2.00, 0, 540, 0, "linear")],
        },
        "vfx_cyl_low": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 0, 0, "linear"), (0.85, 0.40, 0.65, 0.40, "linear"), (1.00, 1.38, 1.18, 1.38), (1.70, 1.92, 0.18, 1.92), (2.00, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (2.00, 0, 240, 0, "linear")],
        },
        "vfx_cyl_high": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 0, 0, "linear"), (0.90, 0.32, 0.60, 0.32, "linear"), (1.05, 1.28, 1.12, 1.28), (1.75, 1.78, 0.15, 1.78), (2.00, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (2.00, 0, -300, 0, "linear")],
        },
        "vfx_impact_disc": {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 0, 0, "linear"), (0.85, 0.35, 1.0, 0.35, "linear"), (1.05, 1.22, 1.0, 1.22), (1.65, 1.55, 0.25, 1.55), (1.95, 0, 0, 0)],
            "rotation": [(0.0, 0, 0, 0, "linear"), (2.00, 0, 135, 0, "linear")],
        },
    }
    for i, (sx, sz, h, rx, rz) in enumerate(spike_specs):
        bn = f"vfx_ispike_{i}"
        b.add_bone(bn, (sx, 0, sz), "root", rotation=(rx, 0, rz))
        b.add_box(bn, f"vfx_isp_a_{i}", [sx - 7.4, 0, sz - 0.14], [sx + 7.4, h, sz + 0.14],
                  uv_spike, light_emission=14, double_plane=("north", "south"))
        b.add_box(bn, f"vfx_isp_b_{i}", [sx - 0.14, 0.2, sz - 7.2], [sx + 0.14, h - 0.4, sz + 7.2],
                  uv_spike, light_emission=14, double_plane=("east", "west"))
        d = 0.85 + (i % 3) * 0.05
        tracks[bn] = {
            "scale": [(0.0, 0, 0, 0, "linear"), (0.80, 0, 0, 0, "linear"), (d, 0.25, 0.15, 0.25, "linear"), (d + 0.10, 1.22, 1.35, 1.22), (1.55, 1.15, 1.15, 1.15), (1.95, 0.55, 0.05, 0.55), (2.00, 0, 0, 0)]
        }

    # Sculpted Anime Spectral Dragon (20 bones total <= 24 budget!)
    b.add_bone("dragon_root", (0, 48, 0), "root")

    b.add_bone("dragon_body", (0, 48, 0), "dragon_root")
    b.add_box("dragon_body", "d_chest", [-5.4, 44.0, -9], [5.4, 52.0, 6], uv_armor, light_emission=13)
    b.add_box("dragon_body", "d_core", [-3.2, 45.6, -7], [3.2, 50.4, 4], uv_glow, light_emission=15)
    b.add_box("dragon_body", "d_spine_b", [-1.0, 51.5, -6], [1.0, 57.2, 4], uv_glow, rot=(-24, 0, 0), origin=(0, 51.5, -1), light_emission=15)

    # Curved spectral dive-trail ribbons streaking behind the dragon during descent
    b.add_bone("vfx_dive_trail", (0, 48.0, 6.0), "dragon_body")
    b.add_box("vfx_dive_trail", "vfx_dt_h", [-12.0, 47.8, 4.0], [12.0, 48.2, 54.0], uv_trail,
              light_emission=15, double_plane=("up", "down"))
    b.add_box("vfx_dive_trail", "vfx_dt_v", [-0.2, 39.0, 4.0], [0.2, 57.0, 54.0], uv_trail,
              light_emission=15, double_plane=("east", "west"))

    # Arched dragon neck linking chest to sculpted head
    b.add_bone("dragon_neck", (0, 49, -9), "dragon_body")
    b.add_box("dragon_neck", "d_neck_seg", [-3.8, 46.2, -17], [3.8, 52.8, -8.5], uv_armor, rot=(18, 0, 0), origin=(0, 49, -9), light_emission=13)
    b.add_box("dragon_neck", "d_neck_fin", [-0.9, 52.2, -15], [0.9, 58.2, -9.5], uv_glow, rot=(-28, 0, 0), origin=(0, 52.2, -12), light_emission=15)

    # Fierce sculpted head: snout, jaw + fangs, glowing eyes, long double-segmented swept horns
    b.add_bone("dragon_head", (0, 50, -17), "dragon_neck")
    b.add_box("dragon_head", "d_skull", [-4.6, 47.0, -26], [4.6, 54.0, -16], uv_armor, light_emission=13)
    b.add_box("dragon_head", "d_snout", [-3.0, 48.2, -37], [3.0, 52.2, -25], uv_armor, light_emission=13)
    b.add_box("dragon_head", "d_fang_l", [-2.6, 46.6, -35.5], [-1.6, 48.6, -34.0], uv_glow, light_emission=15)
    b.add_box("dragon_head", "d_fang_r", [1.6, 46.6, -35.5], [2.6, 48.6, -34.0], uv_glow, light_emission=15)
    b.add_box("dragon_head", "d_eye_l", [-4.9, 50.8, -24.5], [-3.9, 52.6, -19.5], uv_glow, light_emission=15)
    b.add_box("dragon_head", "d_eye_r", [3.9, 50.8, -24.5], [4.9, 52.6, -19.5], uv_glow, light_emission=15)
    b.add_box("dragon_head", "d_jaw", [-2.7, 43.0, -34], [2.7, 45.6, -19], uv_armor, rot=(18, 0, 0), origin=(0, 45.4, -19), light_emission=13)
    # Long double-segmented curved swept-back twin horns
    b.add_box("dragon_head", "d_horn_l1", [-5.4, 52.6, -19], [-2.8, 63.5, -13], uv_glow,
              rot=(48, -14, -16), origin=(-4.0, 52.6, -17), light_emission=15)
    b.add_box("dragon_head", "d_horn_l2", [-7.0, 59.5, -10], [-5.2, 69.0, -6], uv_glow,
              rot=(64, -18, -20), origin=(-6.0, 59.5, -9), light_emission=15)
    b.add_box("dragon_head", "d_horn_r1", [2.8, 52.6, -19], [5.4, 63.5, -13], uv_glow,
              rot=(48, 14, 16), origin=(4.0, 52.6, -17), light_emission=15)
    b.add_box("dragon_head", "d_horn_r2", [5.2, 59.5, -10], [7.0, 69.0, -6], uv_glow,
              rot=(64, 18, 20), origin=(6.0, 59.5, -9), light_emission=15)

    # Wide razor-sharp swept comic-ink dragon wings (continuous seamless membrane — zero floating gap!)
    b.add_bone("dragon_wing_l", (-5.6, 50.5, -3), "dragon_body", rotation=(12, 16, -12))
    b.add_box("dragon_wing_l", "d_wl_arm", [-36, 49.4, -6.0], [-5.5, 51.8, -2.5], uv_armor, rot=(0, 18, -10), origin=(-5.6, 50.5, -3), light_emission=13)
    b.add_box("dragon_wing_l", "d_wl_mem", [-52, 50.3, -9], [-5.6, 50.7, 25], uv_wing, rot=(0, 16, -14), origin=(-5.6, 50.5, -3), light_emission=14, double_plane=("up", "down"))

    b.add_bone("dragon_wing_r", (5.6, 50.5, -3), "dragon_body", rotation=(12, -16, 12))
    b.add_box("dragon_wing_r", "d_wr_arm", [5.5, 49.4, -6.0], [36, 51.8, -2.5], uv_armor, rot=(0, -18, 10), origin=(5.6, 50.5, -3), light_emission=13)
    b.add_box("dragon_wing_r", "d_wr_mem", [5.6, 50.3, -9], [52, 50.7, 25], uv_wing, rot=(0, -16, 14), origin=(5.6, 50.5, -3), light_emission=14, double_plane=("up", "down"))

    # Longer sinuous articulated tail with glowing dorsal fins and snug crescent blade tip
    b.add_bone("dragon_tail_1", (0, 48, 6.5), "dragon_body")
    b.add_box("dragon_tail_1", "d_t1", [-3.8, 45.2, 6.5], [3.8, 50.8, 20.5], uv_armor, light_emission=13)
    b.add_box("dragon_tail_1", "d_t1_fin", [-0.8, 50.2, 9.0], [0.8, 55.4, 18.0], uv_glow, rot=(-24, 0, 0), origin=(0, 50.2, 13), light_emission=15)

    b.add_bone("dragon_tail_2", (0, 48, 20.5), "dragon_tail_1")
    b.add_box("dragon_tail_2", "d_t2", [-2.6, 46.0, 20.0], [2.6, 50.0, 35.0], uv_glow, light_emission=14)
    b.add_box("dragon_tail_2", "d_t2_fin", [-0.7, 49.4, 23.0], [0.7, 54.0, 32.0], uv_glow, rot=(-26, 0, 0), origin=(0, 49.4, 27), light_emission=15)

    b.add_bone("dragon_tail_3", (0, 48, 35.0), "dragon_tail_2")
    b.add_box("dragon_tail_3", "d_t3", [-1.6, 46.8, 34.5], [1.6, 49.2, 48.0], uv_glow, light_emission=15)
    b.add_box("dragon_tail_3", "d_t3_fin", [-0.6, 48.8, 37.0], [0.6, 52.8, 44.5], uv_glow, rot=(-28, 0, 0), origin=(0, 48.8, 40), light_emission=15)
    b.add_box("dragon_tail_3", "d_t3_tip", [-5.0, 47.6, 45.5], [5.0, 48.4, 55.5], uv_glow, rot=(0, 45, 0), origin=(0, 48, 50.5), light_emission=15)

    tracks.update({
        "dragon_root": {
            "position": [(0.0, 0, 26, 22), (0.35, 14, 24, 5), (0.65, -6, 8, -4), (0.80, 0, -14, 0), (0.90, 0, -24, 0)],
            "rotation": [(0.0, -14, -22, 0), (0.35, -32, 32, 10), (0.65, -56, 118, -8), (0.80, -72, 172, 0), (0.90, -78, 190, 0)],
            # Clean dissolve right into the impact burst so 0.90s/1.25s frames showcase the vortex spire & twin rings clearly!
            "scale": [(0.0, 0.30, 0.30, 0.30), (0.20, 1.18, 1.18, 1.18), (0.75, 1.18, 1.18, 1.18), (0.80, 0.65, 0.65, 0.65), (0.90, 0.0, 0.0, 0.0), (2.00, 0.0, 0.0, 0.0)],
        },
        "vfx_dive_trail": {
            "scale": [(0.0, 0.0, 0.0, 0.0, "linear"), (0.05, 0.85, 0.85, 0.60, "linear"), (0.55, 1.15, 1.15, 1.25), (0.80, 0.90, 0.90, 1.00), (0.90, 0.0, 0.0, 0.0), (2.00, 0.0, 0.0, 0.0)],
        },
        "dragon_head": {"rotation": [(0.0, 8, 0, 0), (0.40, -14, 0, 0), (0.85, -22, 0, 0)]},
        "dragon_wing_l": {"rotation": [(0.0, 0, 0, -20), (0.30, 0, 0, 28), (0.60, 0, 0, -16), (0.85, 0, 0, 28)]},
        "dragon_wing_r": {"rotation": [(0.0, 0, 0, 20), (0.30, 0, 0, -28), (0.60, 0, 0, 16), (0.85, 0, 0, -28)]},
        "dragon_tail_1": {"rotation": [(0.0, 0, 22, 0), (0.35, 0, -24, 0), (0.70, 0, 22, 0)]},
        "dragon_tail_2": {"rotation": [(0.0, 0, -24, 0), (0.35, 0, 26, 0), (0.70, 0, -24, 0)]},
        "dragon_tail_3": {"rotation": [(0.0, 0, 26, 0), (0.35, 0, -28, 0), (0.70, 0, 26, 0)]},
    })
    b.add_anim("dragon_dive", 2.00, "once", tracks)

    return save_vfx(b, [
        ("dragon_dive", [0.20, 0.55, 0.90, 1.25], "soul_axe_vfx_dragon_sheet.png"),
    ])


# ---------------------------------------------------------------------------
# Daylight / Light Background Contrast Verification Sheet (ALL 6 VFX!)
# ---------------------------------------------------------------------------
def build_light_bg_sheet():
    specs = [
        ("soul_axe_vfx_slash", "cleave_wide_r", 0.15, "Slash (0.15s)"),
        ("soul_axe_vfx_resonance", "shockwave_burst", 0.20, "Resonance Burst (0.20s)"),
        ("soul_axe_vfx_ground", "fissure_slam", 0.20, "Ground Fissure (0.20s)"),
        ("soul_axe_vfx_crusher", "spike_eruption", 0.30, "Crusher 2-Phase (0.30s)"),
        ("soul_axe_vfx_wraith", "rush_spike_wake", 0.20, "Wraith Wake (0.20s)"),
        ("soul_axe_vfx_dragon", "dragon_dive", 0.55, "Dragon Dive (0.55s)"),
        ("soul_axe_vfx_dragon", "dragon_dive", 1.05, "Dragon Impact (1.05s)"),
        ("soul_axe_vfx_resonance", "orbit_idle", 0.00, "Resonance Loop (0.00s)"),
    ]
    ps = 320
    cols, rows = 4, 2
    board = Image.new("RGB", (cols * ps, rows * ps + 42), (220, 234, 232))
    draw = ImageDraw.Draw(board)
    draw.rectangle((0, 0, cols * ps, 36), fill=(18, 28, 26))
    draw.text((14, 11), "DAYLIGHT / SNOW LIGHT-BG CONTRAST CHECK - ALL 6 BETTERMODEL VFX (BG rgb 220,234,232)", fill=(148, 255, 232))
    for i, (mname, anim, tm, lbl) in enumerate(specs):
        model = json.loads((MODELS_DIR / f"{mname}.bbmodel").read_text(encoding="utf-8"))
        im = studio.render_model_image(model, view="iso", anim_name=anim, anim_time=tm, size=ps, clay=False, no_grid=True, bloom=False).convert("RGBA")
        arr = np.array(im)
        r, g, b = arr[:, :, 0].astype(np.int16), arr[:, :, 1].astype(np.int16), arr[:, :, 2].astype(np.int16)
        is_bg = (r <= 28) & (g <= 24) & (b <= 44) & (b > g + 2)
        arr[is_bg, 3] = 0
        cut = Image.fromarray(arr, "RGBA")
        cell = Image.new("RGB", (ps, ps), (220, 234, 232))
        cell.paste(cut, (0, 0), cut)
        cd = ImageDraw.Draw(cell)
        cd.rectangle((0, ps - 22, ps, ps), fill=(18, 28, 26))
        cd.text((8, ps - 16), lbl, fill=(148, 255, 232))
        r, c = divmod(i, cols)
        board.paste(cell, (c * ps, 42 + r * ps))
    out_path = RENDERS_DIR / "soul_axe_vfx_light_bg_compare.png"
    board.save(out_path)
    print(f"Saved Light-BG contrast sheet: {out_path}")


def main():
    paths = [build_slash(), build_resonance(), build_ground(), build_crusher(), build_wraith(), build_dragon()]
    build_light_bg_sheet()
    print(f"DONE: Built {len(paths)} v4 QA-polished BetterModel VFX models in {BM_DIR}")


if __name__ == "__main__":
    main()
