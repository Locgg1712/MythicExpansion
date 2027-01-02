#!/usr/bin/env python3
"""Render complete visual QA evidence bundle using headless bbmodel-mcp WebGPU + Pillow."""
from __future__ import annotations

import json
import sys
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

REPO = Path(__file__).resolve().parents[3]
PACK = Path(__file__).resolve().parent.parent
MODELS = PACK / "models"
BM = PACK / "BetterModel" / "models"
RENDERS = PACK / "renders"
RENDERS.mkdir(parents=True, exist_ok=True)

sys.path.insert(0, str(Path(__file__).resolve().parent))
from bbmcp_client import BbModelMcpClient  # noqa: E402

NIGHT_BG = (13, 15, 24, 255)
DAY_BG = (220, 232, 245, 255)


def rel(p: Path) -> str:
    return p.relative_to(REPO).as_posix()


def load_font(size: int = 16) -> ImageFont.ImageFont:
    for path in (
        "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    ):
        if Path(path).is_file():
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def composite_bg(im: Image.Image, bg: tuple[int, int, int, int]) -> Image.Image:
    base = Image.new("RGBA", im.size, bg)
    return Image.alpha_composite(base, im.convert("RGBA"))


def render_weapon_bundle(mcp: BbModelMcpClient) -> None:
    print("=== Rendering Weapon Bundle ===")
    bb_path = MODELS / "neo_prism_shuriken.bbmodel"
    views = [
        ("weapon_front", "front", False),
        ("weapon_side", "right", False),
        ("weapon_back", "back", False),
        ("weapon_34", "three-quarter", False),
        ("weapon_front_t", "front", True),
        ("weapon_side_t", "right", True),
        ("weapon_34_t", "three-quarter", True),
    ]
    for name, view, transp in views:
        out = RENDERS / f"{name}.png"
        mcp.call_tool("bbmodel_render", {
            "file": rel(bb_path),
            "output": rel(out),
            "view": view,
            "width": 512,
            "height": 512,
            "lighting": "flat" if (transp or view in ("front", "back")) else "studio",
            "transparent": transp,
            "overwrite": True,
        })
        print(f"  rendered {out.name}")

    # 1. Clay / silhouette 360px sheet (front, side, 3/4) — shadow-free flat cutouts
    font = load_font(15)
    sz = 360
    clay_sheet = Image.new("RGBA", (sz * 3, sz * 2 + 64), (242, 244, 248, 255))
    cd = ImageDraw.Draw(clay_sheet)
    for col, (lbl, src_name) in enumerate([
        ("FRONT (360px)", "weapon_front_t.png"),
        ("SIDE (360px)", "weapon_side_t.png"),
        ("3/4 VIEW (360px)", "weapon_34_t.png"),
    ]):
        im = Image.open(RENDERS / src_name).convert("RGBA").resize((sz, sz), Image.Resampling.LANCZOS)
        arr = np.array(im)
        alpha = np.where(arr[:, :, 3] > 160, 255, 0).astype(np.uint8)
        # Clay pass: neutral matte grey shaded from luminance
        lum = (0.299 * arr[:, :, 0] + 0.587 * arr[:, :, 1] + 0.114 * arr[:, :, 2]).astype(np.float32)
        clay_val = np.clip(115.0 + (lum - 100.0) * 0.45, 70, 210).astype(np.uint8)
        clay = np.zeros_like(arr)
        clay[:, :, 0] = clay_val
        clay[:, :, 1] = clay_val
        clay[:, :, 2] = np.clip(clay_val + 4, 0, 255)
        clay[:, :, 3] = alpha
        clay_im = Image.alpha_composite(Image.new("RGBA", (sz, sz), (218, 224, 232, 255)), Image.fromarray(clay))
        # Black-on-white pure silhouette (zero ground drop-shadow!)
        sil = np.zeros_like(arr)
        sil[:, :, 0] = 20
        sil[:, :, 1] = 22
        sil[:, :, 2] = 28
        sil[:, :, 3] = alpha
        sil_im = Image.alpha_composite(Image.new("RGBA", (sz, sz), (255, 255, 255, 255)), Image.fromarray(sil))

        clay_sheet.paste(clay_im, (col * sz, 30))
        clay_sheet.paste(sil_im, (col * sz, 30 + sz + 32))
        cd.text((col * sz + 12, 6), f"CLAY — {lbl}", fill=(25, 28, 36, 255), font=font)
        cd.text((col * sz + 12, 30 + sz + 6), "SILHOUETTE (NO COLOUR)", fill=(25, 28, 36, 255), font=font)
    clay_sheet.convert("RGB").save(RENDERS / "weapon_clay_silhouette_360.png")

    # 2. GUI Icons 16px & 32px readability sheet (rotated 45° matching V1 sculpted display.gui!)
    src_front = Image.open(RENDERS / "weapon_front_t.png").convert("RGBA")
    bbox = src_front.getbbox()
    cropped = src_front.crop(bbox) if bbox else src_front
    pad = int(max(cropped.size) * 1.12)
    sq = Image.new("RGBA", (pad, pad), (0, 0, 0, 0))
    sq.paste(cropped, ((pad - cropped.width) // 2, (pad - cropped.height) // 2))
    rot45 = sq.rotate(45, resample=Image.Resampling.BICUBIC, expand=True)
    rot_arr = np.array(rot45)
    rot_arr[rot_arr[:, :, 3] < 96] = 0
    rot45 = Image.fromarray(rot_arr, mode="RGBA")
    bbox2 = rot45.getbbox()
    icon_src = rot45.crop(bbox2) if bbox2 else rot45
    pad2 = int(max(icon_src.size) * 1.08)
    icon_sq = Image.new("RGBA", (pad2, pad2), (0, 0, 0, 0))
    icon_sq.paste(icon_src, ((pad2 - icon_src.width) // 2, (pad2 - icon_src.height) // 2))

    def crisp_icon(size: int) -> Image.Image:
        ds = icon_sq.resize((size, size), Image.Resampling.LANCZOS)
        da = np.array(ds)
        da[:, :, 3] = np.where(da[:, :, 3] >= 115, 255, 0).astype(np.uint8)
        da[da[:, :, 3] == 0, :3] = 0
        return Image.fromarray(da, mode="RGBA")

    i16 = crisp_icon(16)
    i32 = crisp_icon(32)
    sheet_i = Image.new("RGBA", (780, 260), (24, 26, 34, 255))
    idraw = ImageDraw.Draw(sheet_i)
    idraw.text((16, 10), "GUI ICON READABILITY — 16px / 32px (rotated 45 deg, nearest-neighbor)", fill=(235, 240, 255, 255), font=font)
    # Dark slot panels + Day slot panels with generous spacing so labels never clip
    panels = [
        ("16px Dark",   i16, (44, 46, 56, 255), 24,  54, 16),
        ("16px x6",     i16.resize((96, 96), Image.Resampling.NEAREST), (44, 46, 56, 255), 100, 54, 96),
        ("32px Dark",   i32, (44, 46, 56, 255), 224, 54, 32),
        ("32px x4",     i32.resize((128, 128), Image.Resampling.NEAREST), (44, 46, 56, 255), 314, 54, 128),
        ("16px Day x6", i16.resize((96, 96), Image.Resampling.NEAREST), DAY_BG, 470, 54, 96),
        ("32px Day x4", i32.resize((128, 128), Image.Resampling.NEAREST), DAY_BG, 598, 54, 128),
    ]
    for lbl, im_p, bg, x0, y0, box_s in panels:
        box = composite_bg(im_p, bg)
        sheet_i.paste(box, (x0, y0))
        idraw.rectangle([x0 - 1, y0 - 1, x0 + box_s, y0 + box_s], outline=(110, 120, 150, 255))
        idraw.text((x0, y0 + box_s + 8), lbl, fill=(215, 222, 238, 255), font=load_font(12))
    sheet_i.convert("RGB").save(RENDERS / "weapon_icons_16_32.png")

    # 3. 1:1 hub/blade junction crop + albedo vs _e.png mask
    hub_crop = Image.open(RENDERS / "weapon_front.png").convert("RGBA").crop((128, 128, 384, 384))
    full_alb = Image.open(MODELS / "neo_prism_shuriken.png").convert("RGBA")
    fa = np.array(full_alb)
    uniq_cols = len(np.unique(fa[fa[:, :, 3] > 200][:, :3], axis=0))
    albedo = full_alb.crop((0, 0, 80, 64)).resize((256, 205), Image.Resampling.NEAREST)
    em_mask = Image.open(MODELS / "neo_prism_shuriken_e.png").convert("RGBA").crop((0, 0, 80, 64)).resize((256, 205), Image.Resampling.NEAREST)
    em_comp = composite_bg(em_mask, (10, 11, 18, 255))
    alb_comp = composite_bg(albedo, (28, 30, 42, 255))
    crop_sheet = Image.new("RGBA", (820, 300), (18, 20, 28, 255))
    kd = ImageDraw.Draw(crop_sheet)
    crop_sheet.paste(hub_crop, (14, 30))
    crop_sheet.paste(alb_comp, (284, 52))
    crop_sheet.paste(em_comp, (552, 52))
    kd.text((14, 8), "1:1 HUB / BLADE JUNCTION CROP", fill=(235, 240, 255, 255), font=load_font(13))
    kd.text((284, 28), f"ALBEDO ATLAS ({uniq_cols} COLOURS)", fill=(235, 240, 255, 255), font=load_font(13))
    kd.text((552, 28), "EMISSIVE MASK _e.png (HUB=0)", fill=(0, 240, 255, 255), font=load_font(13))
    crop_sheet.convert("RGB").save(RENDERS / "weapon_hub_crop_1to1.png")

    # 4. Day vs Night Contrast Sheet
    w34t = Image.open(RENDERS / "weapon_34_t.png").convert("RGBA").resize((360, 360), Image.Resampling.LANCZOS)
    dn = Image.new("RGBA", (740, 400), (18, 20, 28, 255))
    dd = ImageDraw.Draw(dn)
    dn.paste(composite_bg(w34t, NIGHT_BG), (10, 30))
    dn.paste(composite_bg(w34t, DAY_BG), (370, 30))
    dd.text((14, 8), "NIGHT / OBSIDIAN (#0D0F18)", fill=(230, 236, 255, 255), font=font)
    dd.text((374, 8), "DAY / SNOW (#DCE8F5)", fill=(230, 236, 255, 255), font=font)
    dn.convert("RGB").save(RENDERS / "weapon_day_night_contrast.png")

    # Remove intermediate transparent scratch PNGs (keep weapon_front_t.png & weapon_34_t.png until comparison sheet finishes)
    for tmp in ("weapon_side_t.png",):
        (RENDERS / tmp).unlink(missing_ok=True)


def render_clip_strip(
    mcp: BbModelMcpClient,
    model_name: str,
    clip: str,
    times: list[float],
    out_name: str,
    *,
    view: str = "three-quarter",
    bg: tuple[int, int, int, int] = NIGHT_BG,
    cell: int = 340,
    title: str = "",
) -> Path:
    bb_path = BM / f"{model_name}.bbmodel"
    cols = min(3, len(times))
    rows = (len(times) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell, rows * cell + 34), (16, 18, 26, 255))
    draw = ImageDraw.Draw(sheet)
    font = load_font(15)
    tfont = load_font(13)
    draw.text((12, 8), title or f"{model_name} :: {clip}", fill=(0, 240, 255, 255), font=font)

    tmp_dir = RENDERS / "_tmp_strip"
    tmp_dir.mkdir(exist_ok=True)
    for idx, t in enumerate(times):
        tmp_png = tmp_dir / f"{model_name}_{clip}_{idx}.png"
        mcp.call_tool("bbmodel_render", {
            "file": rel(bb_path),
            "output": rel(tmp_png),
            "view": view,
            "clip": clip,
            "time": float(t),
            "width": cell,
            "height": cell,
            "lighting": "flat",
            "transparent": True,
            "overwrite": True,
        })
        im = composite_bg(Image.open(tmp_png).convert("RGBA"), bg)
        r, c = divmod(idx, cols)
        x0, y0 = c * cell, 34 + r * cell
        sheet.paste(im, (x0, y0))
        draw.rectangle([x0 + 6, y0 + 6, x0 + 132, y0 + 28], fill=(0, 0, 0, 200))
        tick = int(round(t * 20))
        draw.text((x0 + 12, y0 + 10), f"t={t:.2f}s (tk {tick:02d})", fill=(255, 230, 80, 255), font=tfont)
        tmp_png.unlink(missing_ok=True)
    try:
        tmp_dir.rmdir()
    except OSError:
        pass
    out_path = RENDERS / out_name
    sheet.convert("RGB").save(out_path)
    print(f"  saved strip {out_path.name}")
    return out_path


def render_vfx_bundle(mcp: BbModelMcpClient) -> None:
    print("=== Rendering VFX Contact Strips ===")
    render_clip_strip(
        mcp, "nps_vfx_lotus_tether", "tether_loop",
        [0.00, 0.35, 0.75, 1.15, 1.45, 1.50],
        "vfx_sheet_tether.png",
        title="SKILL 2: CYBER TETHER — tether_loop (seamless loop seam tk 29 -> 30)",
    )
    render_clip_strip(
        mcp, "nps_vfx_vortex_cross", "cross_expand",
        [0.05, 0.25, 0.60, 0.95, 1.15, 1.40],
        "vfx_sheet_vortex_cross.png",
        title="SKILL 3: CYBER VORTEX CROSS — cross_expand (pad -> beams -> horizontal X crash -> fade)",
    )
    render_clip_strip(
        mcp, "nps_vfx_collapse_domain", "collapse_full",
        [0.20, 1.00, 1.80, 2.35, 2.65, 3.60],
        "vfx_sheet_collapse.png",
        title="SKILL 4: SYSTEM COLLAPSE (ULT) — collapse_full (octagon -> lightning -> helix+spikes -> fade)",
    )
    render_clip_strip(
        mcp, "nps_vfx_plasma_wings", "wings_glide",
        [0.00, 0.25, 0.50, 0.75, 0.95, 1.00],
        "vfx_sheet_wings.png",
        view="back",
        title="SKILL 5: PLASMA WINGS — wings_glide (back view, follow-through + loop seam)",
    )

    # Combined misc VFX showcase grid (peak frames)
    misc_specs = [
        ("nps_vfx_x_slash",       "x_slash_pop",   0.10, "front",         "X-Slash (tk 2)"),
        ("nps_vfx_shuriken_proj", "giant_hover",   0.35, "three-quarter", "Giant Shuriken (tk 7)"),
        ("nps_vfx_shuriken_proj", "orbit_laser",   0.80, "three-quarter", "Orbit Laser (tk 16)"),
        ("nps_vfx_updraft_vortex","updraft_rise",  0.55, "three-quarter", "Updraft Vortex (tk 11)"),
        ("nps_vfx_glitch_spikes", "counter_burst", 0.15, "three-quarter", "Glitch Spikes (tk 3)"),
        ("nps_vfx_ground_crack",  "crack_fade",    0.30, "top",           "Ground Crack (tk 6)"),
        ("nps_vfx_orbiter",       "orbiter_spin",  0.50, "three-quarter", "Orbiter (tk 10)"),
        ("nps_vfx_lotus_tether",  "barrage_charge",0.25, "three-quarter", "Barrage Charge (tk 5)"),
    ]
    cell = 300
    cols = 4
    rows = 2
    misc = Image.new("RGBA", (cols * cell, rows * cell + 34), (16, 18, 26, 255))
    md = ImageDraw.Draw(misc)
    md.text((12, 8), "NEO PRISM SHURIKEN — PEAK FRAME SHOWCASE (ALL REMAINING VFX)", fill=(0, 240, 255, 255), font=load_font(15))
    tmp_dir = RENDERS / "_tmp_misc"
    tmp_dir.mkdir(exist_ok=True)
    for idx, (mn, cl, tm, vw, lbl) in enumerate(misc_specs):
        tp = tmp_dir / f"{idx}.png"
        mcp.call_tool("bbmodel_render", {
            "file": rel(BM / f"{mn}.bbmodel"),
            "output": rel(tp),
            "view": vw,
            "clip": cl,
            "time": float(tm),
            "width": cell,
            "height": cell,
            "lighting": "flat",
            "transparent": True,
            "overwrite": True,
        })
        im = composite_bg(Image.open(tp).convert("RGBA"), NIGHT_BG)
        r, c = divmod(idx, cols)
        x0, y0 = c * cell, 34 + r * cell
        misc.paste(im, (x0, y0))
        md.rectangle([x0 + 6, y0 + 6, x0 + 215, y0 + 28], fill=(0, 0, 0, 200))
        md.text((x0 + 12, y0 + 10), lbl, fill=(255, 230, 80, 255), font=load_font(12))
        tp.unlink(missing_ok=True)
    try:
        tmp_dir.rmdir()
    except OSError:
        pass
    misc.convert("RGB").save(RENDERS / "vfx_sheet_combat_misc.png")
    print("  saved strip vfx_sheet_combat_misc.png")

    # Multi-tick fast combat burst strip: X-Slash (row 1) + Glitch Spikes (row 2)
    burst_rows = [
        ("nps_vfx_x_slash",       "x_slash_pop",   [0.05, 0.15, 0.25], "front",         "X-Slash"),
        ("nps_vfx_glitch_spikes", "counter_burst", [0.05, 0.20, 0.50], "three-quarter", "Glitch Spikes"),
    ]
    bcell = 320
    burst_sheet = Image.new("RGBA", (bcell * 3, bcell * 2 + 34), (16, 18, 26, 255))
    bd = ImageDraw.Draw(burst_sheet)
    bd.text((12, 8), "FAST COMBAT BURSTS — ANTICIPATION / IMPACT / AFTERMATH", fill=(0, 240, 255, 255), font=load_font(14))
    tmp_dir_b = RENDERS / "_tmp_burst"
    tmp_dir_b.mkdir(exist_ok=True)
    for r_idx, (mn, cl, times, vw, label) in enumerate(burst_rows):
        for c_idx, tm in enumerate(times):
            tp = tmp_dir_b / f"{r_idx}_{c_idx}.png"
            mcp.call_tool("bbmodel_render", {
                "file": rel(BM / f"{mn}.bbmodel"),
                "output": rel(tp),
                "view": vw,
                "clip": cl,
                "time": float(tm),
                "width": bcell,
                "height": bcell,
                "lighting": "flat",
                "transparent": True,
                "overwrite": True,
            })
            im = composite_bg(Image.open(tp).convert("RGBA"), NIGHT_BG)
            x0, y0 = c_idx * bcell, 34 + r_idx * bcell
            burst_sheet.paste(im, (x0, y0))
            bd.rectangle([x0 + 6, y0 + 6, x0 + 235, y0 + 28], fill=(0, 0, 0, 200))
            tick = int(round(tm * 20))
            bd.text((x0 + 12, y0 + 10), f"{label} t={tm:.2f}s (tk {tick:02d})", fill=(255, 230, 80, 255), font=load_font(12))
            tp.unlink(missing_ok=True)
    try:
        tmp_dir_b.rmdir()
    except OSError:
        pass
    burst_sheet.convert("RGB").save(RENDERS / "vfx_sheet_combat_bursts.png")
    print("  saved strip vfx_sheet_combat_bursts.png")

    # Day vs Night contrast comparison for ALL 10 VFX (2 stacked 5-column bands: Night over Day)
    contrast_specs = [
        ("nps_vfx_shuriken_proj",   "spin_throw",     0.20, "three-quarter", "Shuriken Proj"),
        ("nps_vfx_x_slash",         "x_slash_pop",    0.10, "front",         "X-Slash"),
        ("nps_vfx_lotus_tether",    "tether_loop",    0.35, "three-quarter", "Lotus Tether"),
        ("nps_vfx_vortex_cross",    "cross_expand",   0.90, "three-quarter", "Vortex Cross"),
        ("nps_vfx_collapse_domain", "collapse_full",  2.35, "three-quarter", "Collapse Ult"),
        ("nps_vfx_ground_crack",    "crack_fade",     0.30, "top",           "Ground Crack"),
        ("nps_vfx_updraft_vortex",  "updraft_rise",   0.55, "three-quarter", "Updraft Vortex"),
        ("nps_vfx_plasma_wings",    "wings_glide",    0.25, "back",          "Plasma Wings"),
        ("nps_vfx_orbiter",         "orbiter_spin",   0.50, "three-quarter", "Orbiter"),
        ("nps_vfx_glitch_spikes",   "counter_burst",  0.15, "three-quarter", "Glitch Spikes"),
    ]
    cw = 260
    band_gap = 26
    total_h = 34 + cw * 2 + band_gap + cw * 2 + 8
    dn = Image.new("RGBA", (cw * 5, total_h), (16, 18, 26, 255))
    dd = ImageDraw.Draw(dn)
    dd.text((12, 8), "DAY vs NIGHT READABILITY CHECK — ALL 10 VFX (NIGHT #0D0F18 OVER DAY/SNOW #DCE8F5)", fill=(0, 240, 255, 255), font=load_font(14))
    tmp_dir2 = RENDERS / "_tmp_dn"
    tmp_dir2.mkdir(exist_ok=True)
    for idx, (mn, cl, tm, vw, lbl) in enumerate(contrast_specs):
        band, col = divmod(idx, 5)
        tp = tmp_dir2 / f"{idx}.png"
        mcp.call_tool("bbmodel_render", {
            "file": rel(BM / f"{mn}.bbmodel"),
            "output": rel(tp),
            "view": vw,
            "clip": cl,
            "time": float(tm),
            "width": cw,
            "height": cw,
            "lighting": "flat",
            "transparent": True,
            "overwrite": True,
        })
        raw = Image.open(tp).convert("RGBA")
        x0 = col * cw
        y_night = 34 + band * (cw * 2 + band_gap)
        y_day = y_night + cw
        dn.paste(composite_bg(raw, NIGHT_BG), (x0, y_night))
        dn.paste(composite_bg(raw, DAY_BG), (x0, y_day))
        dd.rectangle([x0 + 6, y_night + 6, x0 + 160, y_night + 26], fill=(0, 0, 0, 200))
        dd.text((x0 + 12, y_night + 10), f"{lbl} (Night)", fill=(255, 255, 255, 255), font=load_font(11))
        dd.rectangle([x0 + 6, y_day + 6, x0 + 160, y_day + 26], fill=(0, 0, 0, 200))
        dd.text((x0 + 12, y_day + 10), f"{lbl} (Day)", fill=(255, 255, 255, 255), font=load_font(11))
        tp.unlink(missing_ok=True)
    try:
        tmp_dir2.rmdir()
    except OSError:
        pass
    dn.convert("RGB").save(RENDERS / "vfx_day_night_contrast.png")
    print("  saved vfx_day_night_contrast.png")


def _fit_panel(im: Image.Image, w: int, h: int, bg: tuple[int, int, int, int]) -> Image.Image:
    im = im.convert("RGBA")
    scale = min(w / im.width, h / im.height)
    nw, nh = max(1, int(round(im.width * scale))), max(1, int(round(im.height * scale)))
    resized = im.resize((nw, nh), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (w, h), bg)
    canvas.paste(resized, ((w - nw) // 2, (h - nh) // 2), resized)
    return canvas


def render_reference_comparison(mcp: BbModelMcpClient) -> None:
    ref_dir = Path(
        "/home/antigravity/.gemini/jetski/brain/v1/default/jetski_remote_agents_3p_devbox/"
        "5ed13456-16d4-4969-8cd0-a5b55f622449/scratch/neo-prism-shuriken-ref/frames"
    )
    if not ref_dir.is_dir():
        print(f"  skipping reference_vs_recreation.png (missing {ref_dir})")
        return

    print("=== Rendering Reference vs V2 Recreation Comparison ===")
    # (label, ref_frame, kind, model/file, clip, time, view)
    pairs = [
        ("Weapon (3D Sculpted Shuriken)",   "f_002.png", "weapon", "weapon_34_t.png", None, 0.0, "three-quarter"),
        ("Orbiter (Crescent Comet)",        "f_053.png", "vfx", "nps_vfx_orbiter",         "orbiter_spin",  0.50, "three-quarter"),
        ("X-Slash (4 Hollow Lances)",       "f_014.png", "vfx", "nps_vfx_x_slash",         "x_slash_pop",   0.10, "front"),
        ("Lotus Tether (4-Petal + Darts)",  "f_019.png", "vfx", "nps_vfx_lotus_tether",    "tether_loop",   0.35, "three-quarter"),
        ("Vortex Cross (Pad + Beams)",      "f_024.png", "vfx", "nps_vfx_vortex_cross",    "cross_expand",  0.60, "three-quarter"),
        ("Vortex Cross (Horizontal X)",     "f_025.png", "vfx", "nps_vfx_vortex_cross",    "cross_expand",  1.15, "three-quarter"),
        ("System Collapse (Ult Domain)",    "f_036.png", "vfx", "nps_vfx_collapse_domain", "collapse_full", 2.35, "three-quarter"),
        ("Plasma Updraft (Helix Tower)",    "f_041.png", "vfx", "nps_vfx_updraft_vortex",  "updraft_rise",  0.55, "three-quarter"),
        ("Plasma Wings (Angelic Plumes)",   "f_046.png", "vfx", "nps_vfx_plasma_wings",    "wings_glide",   0.25, "back"),
        ("Glitch Counter (3D Shatter)",     "f_057.png", "vfx", "nps_vfx_glitch_spikes",   "counter_burst", 0.15, "three-quarter"),
    ]
    pw, ph = 280, 190
    pair_gap = 6
    col_gap = 16
    row_hdr = 24
    margin = 12
    cols = 2
    rows = (len(pairs) + cols - 1) // cols
    pair_w = pw * 2 + pair_gap
    pair_h = ph + row_hdr
    W = margin * 2 + cols * pair_w + (cols - 1) * col_gap
    H = 44 + margin + rows * pair_h + (rows - 1) * 10
    sheet = Image.new("RGBA", (W, H), (14, 16, 24, 255))
    draw = ImageDraw.Draw(sheet)
    draw.text(
        (margin, 12),
        "REFERENCE FRAME (LEFT) vs V2 WEBGPU RECREATION (RIGHT) — NEO PRISM SHURIKEN",
        fill=(0, 240, 255, 255),
        font=load_font(15),
    )
    lfont = load_font(12)
    bfont = load_font(11)
    tmp_dir = RENDERS / "_tmp_cmp"
    tmp_dir.mkdir(exist_ok=True)
    for idx, (label, ref_name, kind, target, clip, tm, view) in enumerate(pairs):
        r, c = divmod(idx, cols)
        x0 = margin + c * (pair_w + col_gap)
        y0 = 44 + r * (pair_h + 10)
        draw.rectangle([x0, y0, x0 + pair_w, y0 + row_hdr], fill=(28, 32, 46, 255))
        draw.text((x0 + 8, y0 + 5), f"{label}  [{ref_name[:-4]}]", fill=(255, 232, 110, 255), font=lfont)

        ref_path = ref_dir / ref_name
        ref_im = _fit_panel(Image.open(ref_path), pw, ph, (0, 0, 0, 255))
        sheet.paste(ref_im, (x0, y0 + row_hdr))

        if kind == "weapon":
            rec_raw = Image.open(RENDERS / target).convert("RGBA")
        else:
            tp = tmp_dir / f"cmp_{idx}.png"
            mcp.call_tool("bbmodel_render", {
                "file": rel(BM / f"{target}.bbmodel"),
                "output": rel(tp),
                "view": view,
                "clip": clip,
                "time": float(tm),
                "width": pw,
                "height": ph,
                "lighting": "flat",
                "transparent": True,
                "overwrite": True,
            })
            rec_raw = Image.open(tp).convert("RGBA")
            tp.unlink(missing_ok=True)

        rec_im = _fit_panel(rec_raw, pw, ph, NIGHT_BG)
        sheet.paste(rec_im, (x0 + pw + pair_gap, y0 + row_hdr))

        draw.rectangle([x0 + 4, y0 + row_hdr + 4, x0 + 42, y0 + row_hdr + 20], fill=(0, 0, 0, 190))
        draw.text((x0 + 8, y0 + row_hdr + 6), "REF", fill=(255, 255, 255, 255), font=bfont)
        rx = x0 + pw + pair_gap
        draw.rectangle([rx + 4, y0 + row_hdr + 4, rx + 62, y0 + row_hdr + 20], fill=(0, 0, 0, 190))
        draw.text((rx + 8, y0 + row_hdr + 6), "V2 REC", fill=(0, 240, 255, 255), font=bfont)
        draw.rectangle([x0, y0, x0 + pair_w, y0 + pair_h], outline=(64, 72, 96, 255))
    try:
        tmp_dir.rmdir()
    except OSError:
        pass
    out = RENDERS / "reference_vs_recreation.png"
    sheet.convert("RGB").save(out)
    print(f"  saved {out.name}")


def main() -> None:
    with BbModelMcpClient(REPO) as mcp:
        render_weapon_bundle(mcp)
        render_vfx_bundle(mcp)
        render_reference_comparison(mcp)
    (RENDERS / "weapon_front_t.png").unlink(missing_ok=True)
    (RENDERS / "weapon_34_t.png").unlink(missing_ok=True)
    print("=== QA Render Bundle Complete ===")


if __name__ == "__main__":
    main()
