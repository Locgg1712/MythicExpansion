#!/usr/bin/env python3
"""render_raikou_qa.py — Round 2 Real-Vulkan Blind Visual QA Render Pipeline for RAIKOU.

Fixes ALL Round 1 QA renderer issues:
  - Uses valid bbmodel_render view names ("front", "iso", "three-quarter", etc.)
  - Uses lighting="flat" on weapon GUI icons so ZERO ground shadow bleeds into 16/32/64px icons
  - Uses real transparent Vulkan renders (rgba[:,:,3] > 20) for ALL 8 VFX silhouettes
    so vfx_silhouettes_360.png shows razor-sharp true silhouettes (ZERO vignette circles!)
  - Renders ALL 8 VFX contact strips via real Lavapipe Vulkan (elevated "iso" / "three-quarter" /
    "front" views) composited cleanly onto #120E1C dark studio background
  - Renders 2-row multi-tick vfx_raikou_slash_sheet.png (4 ticks of slash_crescent_right + 4 peaks)
  - Cleans up all temporary render files after compositing
"""
import json
import os
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / ".agents" / "skills" / "mc-classpack-recreation" / "scripts"))
import bbmodel_studio as studio  # noqa: E402

PACK = ROOT / "packs" / "raikou"
MODELS = PACK / "models"
BM_MODELS = PACK / "BetterModel" / "models"
REFS = PACK / "reference"
RENDERS = PACK / "renders"

for sub in ("clay", "icons", "contacts", "crops", "comparison"):
    (RENDERS / sub).mkdir(parents=True, exist_ok=True)

TMP_FILES = []


class McpClient:
    def __init__(self):
        env = os.environ.copy()
        if os.path.exists("/usr/share/vulkan/icd.d/lvp_icd.json"):
            env.setdefault("VK_ICD_FILENAMES", "/usr/share/vulkan/icd.d/lvp_icd.json")
        self.proc = subprocess.Popen(
            [os.path.expanduser("~/.local/bin/bbmodel-mcp"), "--root", str(ROOT)],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, env=env,
        )
        self._id = 0
        self.rpc("initialize", {
            "protocolVersion": "2024-11-05",
            "capabilities": {},
            "clientInfo": {"name": "raikou-qa-r2", "version": "2.0"},
        })
        self.proc.stdin.write(json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized", "params": {}}) + "\n")
        self.proc.stdin.flush()

    def rpc(self, method, params):
        self._id += 1
        rid = self._id
        self.proc.stdin.write(json.dumps({"jsonrpc": "2.0", "id": rid, "method": method, "params": params}) + "\n")
        self.proc.stdin.flush()
        while True:
            line = self.proc.stdout.readline()
            if not line:
                err = self.proc.stderr.read() if self.proc.stderr else ""
                raise RuntimeError(f"bbmodel-mcp exited early during {method}: {err[:400]}")
            s = line.strip()
            if not s.startswith("{"):
                continue
            msg = json.loads(s)
            if msg.get("id") == rid:
                if "error" in msg:
                    raise RuntimeError(f"RPC error in {method}: {msg['error']}")
                return msg.get("result", {})

    def render_vulkan(self, bb_rel_path, out_rel_path, view="iso", width=360, height=360,
                      transparent=True, lighting="flat", clip=None, time=0.0):
        args = {
            "file": bb_rel_path,
            "view": view,
            "width": width,
            "height": height,
            "transparent": transparent,
            "lighting": lighting,
            "output": out_rel_path,
            "overwrite": True,
        }
        if clip:
            args["clip"] = clip
            args["time"] = float(time)
        res = self.rpc("tools/call", {"name": "bbmodel_render", "arguments": args})
        if res.get("isError"):
            txt = res.get("content", [{}])[0].get("text", "")
            raise RuntimeError(f"bbmodel_render error for {bb_rel_path}: {txt}")
        out_p = ROOT / out_rel_path
        TMP_FILES.append(out_p)
        return Image.open(out_p).convert("RGBA")

    def close(self):
        self.proc.terminate()
        try:
            self.proc.wait(timeout=5)
        except Exception:
            self.proc.kill()


def load_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def paste_on_bg(im, bg_rgb, size=None):
    im_r = im.convert("RGBA")
    if size is not None and im_r.size != size:
        im_r = im_r.resize(size, Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", im_r.size, (*bg_rgb, 255))
    canvas.alpha_composite(im_r)
    return canvas.convert("RGB")


def strip_shadow_pixels(im_rgba):
    """Ensure transparent renders with flat lighting have zero faint dark floor shadow."""
    arr = np.array(im_rgba.convert("RGBA"))
    # Ground shadows have semi-transparent neutral dark grey (low alpha < 160 & low RGB < 60)
    shadow = (arr[:, :, 3] < 175) & (arr[:, :, 0] < 55) & (arr[:, :, 1] < 55) & (arr[:, :, 2] < 55)
    arr[shadow, 3] = 0
    return Image.fromarray(arr, "RGBA")


def true_silhouette(im_rgba, fg_rgb, bg_rgb, size=(240, 240)):
    rgba = np.array(im_rgba.convert("RGBA"))
    mask = rgba[:, :, 3] > 28
    out = np.zeros((rgba.shape[0], rgba.shape[1], 3), dtype=np.uint8)
    out[:] = bg_rgb
    out[mask] = fg_rgb
    return Image.fromarray(out, "RGB").resize(size, Image.Resampling.NEAREST)


def build_strip(title, panels, bg=(14, 10, 22), pad=10, header=38):
    w_total = sum(p[0].size[0] for p in panels) + pad * (len(panels) + 1)
    h_max = max(p[0].size[1] for p in panels)
    board = Image.new("RGB", (w_total, h_max + header + 30), bg)
    d = ImageDraw.Draw(board)
    d.text((pad, 12), title, fill=(240, 210, 255))
    x = pad
    for im, lbl in panels:
        board.paste(im.convert("RGB"), (x, header))
        d.text((x + 6, header + h_max + 6), lbl, fill=(210, 195, 225))
        x += im.size[0] + pad
    return board


def build_grid_strip(title, rows, bg=(14, 10, 22), pad=10, header=38):
    row_w = max(sum(p[0].size[0] for p in r) + pad * (len(r) + 1) for r in rows)
    row_h = max(max(p[0].size[1] for p in r) for r in rows)
    total_h = header + len(rows) * (row_h + 28) + pad
    board = Image.new("RGB", (row_w, total_h), bg)
    d = ImageDraw.Draw(board)
    d.text((pad, 12), title, fill=(240, 210, 255))
    for ri, r in enumerate(rows):
        x = pad
        y = header + ri * (row_h + 28)
        for im, lbl in r:
            board.paste(im.convert("RGB"), (x, y))
            d.text((x + 6, y + row_h + 5), lbl, fill=(210, 195, 225))
            x += im.size[0] + pad
    return board


def build_weapon_qa(mcp):
    base_rel = "packs/raikou/models/raikou_odachi.bbmodel"
    gal_rel = "packs/raikou/models/raikou_odachi_galaxy.bbmodel"
    base = load_json(MODELS / "raikou_odachi.bbmodel")

    # 1. Clay / untextured silhouette 360px 4-view sheet
    clay_panels = []
    for vk, vl in [("front", "FRONT"), ("side", "SIDE"), ("back", "BACK"), ("hero45", "3/4 HERO")]:
        im = studio.render_model_image(base, view=vk, size=360, clay=True, no_grid=True, bloom=False)
        clay_panels.append((im, vl))
    build_strip("RAIKOU ODACHI - CLAY / UNTEXTURED SILHOUETTE (360px)", clay_panels).save(
        RENDERS / "clay" / "raikou_odachi_clay_360.png"
    )

    # 2. Vulkan transparent flat-lit renders (ZERO ground shadows!)
    base_vk = strip_shadow_pixels(mcp.render_vulkan(base_rel, "packs/raikou/renders/comparison/_tmp_base_vk.png",
                                                    view="front", width=512, height=512, transparent=True, lighting="flat"))
    gal_vk = strip_shadow_pixels(mcp.render_vulkan(gal_rel, "packs/raikou/renders/comparison/_tmp_gal_vk.png",
                                                   view="front", width=512, height=512, transparent=True, lighting="flat"))
    base_3q = strip_shadow_pixels(mcp.render_vulkan(base_rel, "packs/raikou/renders/comparison/_tmp_base_3q.png",
                                                    view="three-quarter", width=512, height=512, transparent=True, lighting="flat"))
    gal_3q = strip_shadow_pixels(mcp.render_vulkan(gal_rel, "packs/raikou/renders/comparison/_tmp_gal_3q.png",
                                                   view="three-quarter", width=512, height=512, transparent=True, lighting="flat"))

    # 3. Side-by-side comparison vs odachi_zoom_sheet.png (Dark & Light BG, Base vs Galaxy)
    ref = Image.open(REFS / "odachi_zoom_sheet.png").convert("RGB").resize((512, 384), Image.Resampling.LANCZOS)
    b_dark = paste_on_bg(base_vk, (18, 14, 28), (384, 384))
    b_light = paste_on_bg(base_vk, (232, 236, 242), (384, 384))
    g_dark = paste_on_bg(gal_vk, (18, 14, 28), (384, 384))
    g_light = paste_on_bg(gal_vk, (232, 236, 242), (384, 384))
    b3_dark = paste_on_bg(base_3q, (18, 14, 28), (250, 250))
    g3_dark = paste_on_bg(gal_3q, (18, 14, 28), (250, 250))

    board = Image.new("RGB", (512 + 384 * 2 + 40, 384 * 2 + 80), (14, 10, 22))
    d = ImageDraw.Draw(board)
    d.text((12, 12), "VIDEO REF (odachi_zoom_sheet) + 3/4 VIEWS", fill=(252, 231, 255))
    d.text((532, 12), "BASE ODACHI - DARK / LIGHT (VULKAN FLAT)", fill=(217, 70, 239))
    d.text((532, 412), "GALAXY ODACHI - DARK / LIGHT (VULKAN FLAT)", fill=(253, 230, 138))
    board.paste(ref, (10, 40))
    board.paste(b3_dark, (10, 444))
    board.paste(g3_dark, (272, 444))
    d.text((16, 700), "BASE 3/4", fill=(217, 70, 239))
    d.text((278, 700), "GALAXY 3/4", fill=(253, 230, 138))
    board.paste(b_dark, (530, 40))
    board.paste(b_light, (530 + 392, 40))
    board.paste(g_dark, (530, 434))
    board.paste(g_light, (530 + 392, 434))
    board.save(RENDERS / "comparison" / "01_odachi_ref_vs_render.png")

    # 4. Shadow-free GUI Icons at 16px, 32px, 64px (Dark #121218 & Light #E8ECF2)
    def crop_alpha(im):
        bb = im.getbbox()
        return im.crop(bb) if bb else im

    def make_square(im, sz):
        w, h = im.size
        s = int(max(w, h) * 1.08)
        sq = Image.new("RGBA", (s, s), (0, 0, 0, 0))
        sq.paste(im, ((s - w) // 2, (s - h) // 2), im)
        return sq.resize((sz, sz), Image.Resampling.LANCZOS)

    ib = crop_alpha(base_vk.rotate(-45, expand=True, resample=Image.Resampling.BILINEAR))
    ig = crop_alpha(gal_vk.rotate(-45, expand=True, resample=Image.Resampling.BILINEAR))

    icon_board = Image.new("RGB", (690, 320), (20, 16, 28))
    idraw = ImageDraw.Draw(icon_board)
    idraw.text((16, 10), "RAIKOU ODACHI GUI ICONS (16 / 32 / 64px - SHADOW-FREE, Dark #121218 & Light #E8ECF2)", fill=(240, 210, 255))
    for row_i, (label, src) in enumerate([("BASE", ib), ("GALAXY", ig)]):
        y = 42 + row_i * 135
        idraw.text((14, y + 42), label, fill=(252, 231, 255))
        x = 82
        for sz in (16, 32, 64):
            ic = make_square(src, sz)
            for bg_name, bg_rgb in (("D", (18, 18, 24)), ("L", (232, 236, 242))):
                tile = paste_on_bg(ic, bg_rgb, (sz, sz)).resize((96, 96), Image.Resampling.NEAREST)
                icon_board.paste(tile, (x, y))
                idraw.text((x + 4, y + 100), f"{sz}px {bg_name}", fill=(200, 190, 215))
                x += 100
    icon_board.save(RENDERS / "icons" / "raikou_odachi_icons.png")

    # 5. Tight 1:1 Risk-Area Crops + Base & Galaxy Emissive Masks (_e.png)
    w_im = studio.render_model_image(base, view="front", size=640, no_grid=True, bloom=False).convert("RGB")
    crops = [
        (w_im.crop((220, 445, 420, 625)).resize((240, 210), Image.Resampling.NEAREST), "KASHIRA RING (1:1)"),
        (w_im.crop((190, 290, 450, 470)).resize((260, 210), Image.Resampling.NEAREST), "TSUBA CRESCENT (1:1)"),
        (w_im.crop((220, 20, 440, 200)).resize((240, 210), Image.Resampling.NEAREST), "KISSAKI TIP (1:1)"),
        (paste_on_bg(Image.open(MODELS / "raikou_odachi_e.png"), (8, 5, 16), (210, 210)), "BASE _e.png (NO GOLD)"),
        (paste_on_bg(Image.open(MODELS / "raikou_odachi_galaxy_e.png"), (8, 5, 16), (210, 210)), "GALAXY _e.png"),
    ]
    build_strip("RAIKOU ODACHI - 1:1 RISK-AREA CROPS & EMISSIVE MASKS", crops).save(
        RENDERS / "crops" / "raikou_odachi_1to1_crops.png"
    )
    print("Weapon QA sheets complete")


def build_vfx_qa(mcp):
    # Separate 2-row multi-tick sheet for vfx_raikou_slash
    slash_rel = "packs/raikou/BetterModel/models/vfx_raikou_slash.bbmodel"
    slash_r1 = []
    for t_s in (0.05, 0.15, 0.25, 0.45):
        im = mcp.render_vulkan(slash_rel, f"packs/raikou/renders/contacts/_tmp_sl1_{t_s:.2f}.png",
                               view="iso", width=300, height=300, transparent=True, clip="slash_crescent_right", time=t_s)
        slash_r1.append((paste_on_bg(im, (18, 14, 28)), f"crescent_R @ {t_s:.2f}s (t{int(round(t_s*20))})"))
    slash_r2 = []
    for clip, t_s in [("slash_cross_x", 0.20), ("slash_wave_proj", 0.25), ("voltaic_cleave_vert", 0.25), ("voltaic_cleave_horiz", 0.25)]:
        im = mcp.render_vulkan(slash_rel, f"packs/raikou/renders/contacts/_tmp_sl2_{clip}.png",
                               view="iso", width=300, height=300, transparent=True, clip=clip, time=t_s)
        slash_r2.append((paste_on_bg(im, (18, 14, 28)), f"{clip} @ {t_s:.2f}s (t{int(round(t_s*20))})"))
    build_grid_strip("VFX_RAIKOU_SLASH - MULTI-TICK & ALL CLIP PEAKS (VULKAN ISO)", [slash_r1, slash_r2]).save(
        RENDERS / "contacts" / "vfx_raikou_slash_sheet.png"
    )

    specs = [
        ("vfx_raikou_galaxy_dash", "iso",
         [("dash_pierce", 0.05), ("dash_pierce", 0.20), ("dash_pierce", 0.35), ("dash_pierce", 0.55)],
         ("03_galaxy_dash.png", "dash_pierce", 0.20)),
        ("vfx_raikou_voltaic_charge", "front",
         [("voltaic_charge", 0.25), ("voltaic_charge", 0.80), ("voltaic_loop", 0.95), ("voltaic_loop", 0.00)],
         ("04_voltaic_onslaught.png", "voltaic_charge", 0.80)),
        ("vfx_raikou_abyssal_pool", "iso",
         [("pool_erupt", 0.15), ("pool_erupt", 0.50), ("pool_erupt", 0.90), ("pool_erupt", 1.35), ("pool_erupt", 2.40), ("pool_erupt", 2.85)],
         ("05_abyssal_spike_stab.png", "pool_erupt", 1.35)),
        ("vfx_raikou_stance_emblem", "front",
         [("emblem_awaken", 0.30), ("emblem_awaken", 1.15), ("galaxy_aura_loop", 1.95), ("galaxy_aura_loop", 0.00)],
         ("07_stance_and_galaxy_slash.png", "emblem_awaken", 0.35)),
        ("vfx_raikou_galaxy_beam", "iso",
         [("beam_cut", 0.05), ("beam_cut", 0.20), ("beam_cut", 0.55), ("beam_cut", 0.95)],
         ("07_stance_and_galaxy_slash.png", "beam_cut", 0.25)),
        ("vfx_raikou_raijin_down", "iso",
         [("raijin_down", 0.30), ("raijin_down", 0.80), ("raijin_down", 1.45), ("raijin_down", 2.15), ("raijin_down", 3.10)],
         ("06_tenkai_raijin_down.png", "raijin_down", 1.45)),
        ("vfx_raikou_raijin_ult_arm", "three-quarter",
         [("tenkai_raijin_ult", 0.50), ("tenkai_raijin_ult", 1.30), ("tenkai_raijin_ult", 2.00), ("tenkai_raijin_ult", 2.50), ("tenkai_raijin_ult", 2.75), ("tenkai_raijin_ult", 4.25)],
         ("08_tenkai_raijin_galaxy.png", "tenkai_raijin_ult", 2.75)),
    ]

    # Collect silhouettes (start with slash!)
    sl_peak_rgba = mcp.render_vulkan(slash_rel, "packs/raikou/renders/clay/_tmp_sil_slash.png",
                                     view="iso", width=320, height=320, transparent=True, clip="slash_crescent_right", time=0.20)
    sil_rows = [("vfx_raikou_slash", true_silhouette(sl_peak_rgba, (18, 12, 30), (236, 238, 244)), true_silhouette(sl_peak_rgba, (248, 236, 255), (14, 10, 22)))]
    sl_ref = Image.open(REFS / "02_raikou_slash.png").convert("RGB").resize((420, 280), Image.Resampling.LANCZOS)
    cmp_rows = [("vfx_raikou_slash (slash_crescent_right@0.20s)", sl_ref, paste_on_bg(sl_peak_rgba, (18, 14, 28), (280, 280)))]

    for name, view, strip_items, (ref_fn, peak_anim, peak_t) in specs:
        rel = f"packs/raikou/BetterModel/models/{name}.bbmodel"
        panels = []
        for idx, (anim_n, t_s) in enumerate(strip_items):
            im = mcp.render_vulkan(rel, f"packs/raikou/renders/contacts/_tmp_{name}_{idx}.png",
                                   view=view, width=290, height=290, transparent=True, clip=anim_n, time=t_s)
            panels.append((paste_on_bg(im, (18, 14, 28)), f"{anim_n} @ {t_s:.2f}s (t{int(round(t_s*20))})"))
        build_strip(f"{name.upper()} - 20 TPS CONTACT STRIP (VULKAN {view.upper()})", panels).save(
            RENDERS / "contacts" / f"{name}_sheet.png"
        )

        peak_rgba = mcp.render_vulkan(rel, f"packs/raikou/renders/clay/_tmp_sil_{name}.png",
                                      view=view, width=320, height=320, transparent=True, clip=peak_anim, time=peak_t)
        sil_rows.append((name, true_silhouette(peak_rgba, (18, 12, 30), (236, 238, 244)), true_silhouette(peak_rgba, (248, 236, 255), (14, 10, 22))))

        ref_im = Image.open(REFS / ref_fn).convert("RGB").resize((420, 280), Image.Resampling.LANCZOS)
        cmp_rows.append((f"{name} ({peak_anim}@{peak_t:.2f}s)", ref_im, paste_on_bg(peak_rgba, (18, 14, 28), (280, 280))))

    # Silhouette Grid (4x2 pairs - razor-sharp real alpha!)
    sg = Image.new("RGB", (4 * 500 + 20, 2 * 280 + 50), (14, 10, 22))
    sd = ImageDraw.Draw(sg)
    sd.text((12, 12), "RAIKOU VFX TRUE ALPHA SILHOUETTES (VULKAN TRANSPARENT - Black-on-Light vs White-on-Dark)", fill=(240, 210, 255))
    for i, (nm, sl, sd_im) in enumerate(sil_rows):
        cx = 10 + (i % 4) * 500
        cy = 44 + (i // 4) * 280
        sg.paste(sl, (cx, cy))
        sg.paste(sd_im, (cx + 244, cy))
        sd.text((cx + 4, cy + 244), nm, fill=(210, 195, 225))
    sg.save(RENDERS / "clay" / "vfx_silhouettes_360.png")

    # Comparison Grid (2 cols x 4 rows)
    cg = Image.new("RGB", (2 * 725 + 20, 4 * 316 + 50), (14, 10, 22))
    cd = ImageDraw.Draw(cg)
    cd.text((12, 12), "RAIKOU VFX - STORYBOARD REF (LEFT) vs VULKAN 3D RENDER (RIGHT)", fill=(240, 210, 255))
    for i, (lbl, ref_im, ren_im) in enumerate(cmp_rows):
        cx = 10 + (i % 2) * 725
        cy = 44 + (i // 2) * 316
        cg.paste(ref_im, (cx, cy))
        cg.paste(ren_im, (cx + 426, cy))
        cd.text((cx + 4, cy + 284), lbl, fill=(215, 200, 230))
    cg.save(RENDERS / "comparison" / "02_vfx_ref_vs_render_grid.png")
    print("All 8 VFX Vulkan QA sheets, true silhouettes, and comparison grid complete")


def cleanup():
    for p in TMP_FILES:
        try:
            p.unlink(missing_ok=True)
        except Exception:
            pass
    for extra in (RENDERS / "comparison" / "raikou_odachi_mcp_export.json",):
        extra.unlink(missing_ok=True)


def main():
    mcp = McpClient()
    try:
        build_weapon_qa(mcp)
        build_vfx_qa(mcp)
    finally:
        mcp.close()
        cleanup()


if __name__ == "__main__":
    main()
