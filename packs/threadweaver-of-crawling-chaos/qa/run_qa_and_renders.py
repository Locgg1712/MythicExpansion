#!/usr/bin/env python3
"""run_qa_and_renders.py - Full Phase 1 V3 Automated QA + Multi-Background Render Suite.

Runs:
  1. bbmodel_studio.py validate (all 11 .bbmodel)
  2. motion_qa.py (all animated clips, --ground on grounded assets)
  3. bbmodel-mcp headless JSON-RPC validation (bbmodel_validate + bbmodel_validate_animations)
  4. Per-VFX contact sheets (telegraph, hit-1, hit, hit+1, recovery, loop seam)
  5. Clay silhouette sheet (360px untextured)
  6. Emissive mask verification sheet (all 11 _e.png maps on dark charcoal)
  7. 1:1 Reference Comparison sheets on BOTH Dark Night and TRUE Bright-Sky Daylight backgrounds
     (Thread/Sigil/Crow, All 4 Elixirs individually, Doomspike/Wings/Crucible/Circle/Outer God)
  8. Standalone interactive HTML 3D viewer (affine pixel-art, Emissive & 1.8b Player Scale toggles)
"""
import hashlib
import json
import math
import os
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

PACK = Path(__file__).resolve().parents[1]
MODELS = PACK / "models"
REF = PACK / "reference"
RENDERS = PACK / "renders"
QA = PACK / "qa"
SKILL_SCRIPTS = Path("/home/antigravity/Locgg1712/MythicExpansion/.agents/skills/minecraft-rpg-3d-modeling/scripts")
STUDIO = SKILL_SCRIPTS / "bbmodel_studio.py"
MOTION_QA = SKILL_SCRIPTS / "motion_qa.py"
BBMCP = "/home/antigravity/.local/bin/bbmodel-mcp"
RENDERS.mkdir(parents=True, exist_ok=True)
QA.mkdir(parents=True, exist_ok=True)

# Import bbmodel_studio read-only for true bright-sky software rasterization (zero floodfill holes!)
sys.path.insert(0, str(SKILL_SCRIPTS))
import bbmodel_studio as bbs  # noqa: E402

VFX_SHEET_SPECS = [
    ("tw_vfx_athame_idle",      "idle_blink_drip",   "0.00,0.45,1.00,1.45,1.75"),
    ("tw_vfx_thread_halo",      "orbit_loop",        "0.00,0.50,1.00,1.50,1.95"),
    ("tw_vfx_sigil_scroll",     "impact_rings",      "0.00,0.20,0.45,0.75,1.05"),
    ("tw_vfx_crow_hex",         "detonate",          "0.00,0.10,0.20,0.40,0.55"),
    ("tw_vfx_eldritch_elixirs", "burst_cyan_ice",    "0.00,0.15,0.35,0.60,0.85"),
    ("tw_vfx_doomspike",        "summon_ready",      "0.00,0.25,0.50,0.75,0.95"),
    ("tw_vfx_circle_wings",     "hover_loop",        "0.00,0.50,1.00,1.50,1.95"),
    ("tw_vfx_abyssal_crucible", "pull_loop",         "0.00,0.50,0.95,1.40,1.55"),
    ("tw_vfx_spell_circle",     "active_loop",       "0.00,0.50,1.00,1.50,1.95"),
    ("tw_vfx_outer_god",        "ritual_channel",    "0.00,0.50,1.00,1.50,1.95"),
]

GROUNDED_VFX = {"tw_vfx_abyssal_crucible", "tw_vfx_spell_circle", "tw_vfx_outer_god"}


def sha256_file(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def run_studio_render(bb_path: Path, out_png: Path, view="iso", anim=None, time_s=None, size=360, clay=False, no_grid=True):
    cmd = ["python3", str(STUDIO), "render", str(bb_path), "--out", str(out_png), "--view", view, "--size", str(size)]
    if anim:
        cmd += ["--anim", anim, "--time", str(time_s if time_s is not None else 0.0)]
    if clay:
        cmd += ["--clay"]
    if no_grid:
        cmd += ["--no-grid"]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return Image.open(out_png).convert("RGB")


def render_model_sky(bb_path: Path, view="iso", anim_name=None, anim_time=0.0, size=360, bloom=False) -> Image.Image:
    """True direct rasterization onto a bright Minecraft daytime sky gradient (no floodfill holes inside rings!)."""
    model = json.loads(bb_path.read_text(encoding="utf-8"))
    tex, _ = bbs.load_embedded_texture(model)
    th, tw = tex.shape[:2]
    res_w = float(model.get("resolution", {}).get("width", tw) or tw)
    res_h = float(model.get("resolution", {}).get("height", th) or th)
    sx_uv, sy_uv = tw / res_w, th / res_h

    alpha_ch = tex[:, :, 3]
    has_translucent = bool(np.any((alpha_ch >= 16) & (alpha_ch < 235)))

    world_mats, group_defs, group_of_elem = bbs.build_group_world_matrices(model, anim_name, anim_time)

    hero_rot = bbs.mat_identity()
    if view == "hero45":
        pts0 = []
        for el in model.get("elements", []):
            if el.get("type", "cube") == "cube":
                pts0.extend([el["from"], el["to"]])
        if pts0:
            arr0 = np.array(pts0, dtype=np.float64)
            c0 = (arr0.min(axis=0) + arr0.max(axis=0)) * 0.5
            hero_rot = bbs.mat_around_pivot(c0, (0.0, 0.0, -45.0))

    tris = []
    all_pts = []
    for elem in model.get("elements", []):
        if elem.get("type", "cube") != "cube":
            continue
        uid = elem.get("uuid")
        g_uid = group_of_elem.get(uid)
        g_name = group_defs[g_uid]["name"] if g_uid in group_defs else ""
        ename_l = elem.get("name", "").lower()
        is_glow = bool(
            elem.get("light_emission", g_name.startswith("glow_") or any(k in ename_l for k in bbs.EMISSIVE_KEYWORDS))
        )
        g_mat = world_mats.get(g_uid, bbs.mat_identity())
        e_mat = bbs.mat_around_pivot(elem.get("origin", [0, 0, 0]), elem.get("rotation", [0, 0, 0]))
        m = hero_rot @ g_mat @ e_mat
        for fname, verts, uvs in bbs.element_quads(elem):
            w_verts = []
            for vx, vy, vz in verts:
                p = m @ np.array([vx, vy, vz, 1.0], dtype=np.float64)
                w_verts.append(p[:3])
                all_pts.append(p[:3])
            shade = 1.0 if view == "hero45" else (1.04 if is_glow else bbs.FACE_SHADE.get(fname, 0.85))
            tris.append((w_verts[0], w_verts[1], w_verts[2], uvs[0], uvs[1], uvs[2], shade, is_glow))
            tris.append((w_verts[0], w_verts[2], w_verts[3], uvs[0], uvs[2], uvs[3], shade, is_glow))

    # Bright Minecraft daytime sky gradient: top=(186, 212, 240) -> bot=(232, 240, 248)
    yy = np.linspace(0.0, 1.0, size)[:, None]
    bg = np.zeros((size, size, 3), dtype=np.uint8)
    bg[:, :, 0] = np.clip(186.0 + (232.0 - 186.0) * yy, 0, 255).astype(np.uint8)
    bg[:, :, 1] = np.clip(212.0 + (240.0 - 212.0) * yy, 0, 255).astype(np.uint8)
    bg[:, :, 2] = np.clip(240.0 + (248.0 - 240.0) * yy, 0, 255).astype(np.uint8)

    color_buf = bg
    z_buf = np.full((size, size), np.inf, dtype=np.float64)
    glow_buf = np.zeros((size, size, 3), dtype=np.float32) if bloom else None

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
    view_mat = bbs.look_at_matrix(eye, center)
    ortho_half = radius * (1.06 if view == "hero45" else 1.15)
    half_px = size * 0.5

    def project(p):
        cp = view_mat @ np.array([p[0], p[1], p[2], 1.0], dtype=np.float64)
        sx = (cp[0] / ortho_half) * (half_px * 0.90) + half_px
        sy = (-cp[1] / ortho_half) * (half_px * 0.90) + half_px
        return sx, sy, -cp[2]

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

    opaque_thresh = 16 if not has_translucent else 235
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
        rgb = np.clip(rgba[final_mask, :3].astype(np.float32) * shade, 0, 255)
        c_slice[final_mask] = rgb.astype(np.uint8)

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
            c_slice[tmask] = np.clip(src * a + dst * (1.0 - a), 0.0, 255.0).astype(np.uint8)

    if glow_buf is not None and glow_buf.max() > 1.0:
        glow_img = Image.fromarray(np.clip(glow_buf, 0, 255).astype(np.uint8), "RGB")
        blurred = np.asarray(glow_img.filter(ImageFilter.GaussianBlur(radius=3)), dtype=np.float32)
        color_buf = np.clip(color_buf.astype(np.float32) + blurred * 0.14, 0.0, 255.0).astype(np.uint8)

    return Image.fromarray(color_buf, "RGB")


def run_bbmodel_mcp_checks(bb_files):
    results = {}
    if not os.path.exists(BBMCP):
        return {"error": "bbmodel-mcp binary missing"}
    env = os.environ.copy()
    if os.path.exists("/usr/share/vulkan/icd.d/lvp_icd.json"):
        env.setdefault("VK_ICD_FILENAMES", "/usr/share/vulkan/icd.d/lvp_icd.json")
    proc = subprocess.Popen([BBMCP, "--root", str(PACK)], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE, text=True, env=env)
    req_id = 1

    def rpc(method, params):
        nonlocal req_id
        rid = req_id
        req_id += 1
        proc.stdin.write(json.dumps({"jsonrpc": "2.0", "id": rid, "method": method, "params": params}) + "\n")
        proc.stdin.flush()
        while True:
            line = proc.stdout.readline()
            if not line:
                return {"error": "EOF"}
            s = line.strip()
            if not s.startswith("{"):
                continue
            msg = json.loads(s)
            if msg.get("id") == rid:
                return msg.get("result", msg.get("error", {}))

    try:
        rpc("initialize", {"protocolVersion": "2024-11-05", "capabilities": {}, "clientInfo": {"name": "tw-qa", "version": "1.0"}})
        proc.stdin.write(json.dumps({"jsonrpc": "2.0", "method": "notifications/initialized", "params": {}}) + "\n")
        proc.stdin.flush()
        for f in bb_files:
            v = rpc("tools/call", {"name": "bbmodel_validate", "arguments": {"file": str(f)}})
            data = json.loads(f.read_text(encoding="utf-8"))
            va = None
            if data.get("animations"):
                va = rpc("tools/call", {"name": "bbmodel_validate_animations", "arguments": {"file": str(f)}})
            results[f.name] = {
                "validate_isError": v.get("isError", False),
                "validate_text": (v.get("content", [{}])[0].get("text", "") if isinstance(v, dict) else "")[:500],
                "anim_isError": (va.get("isError", False) if isinstance(va, dict) else None),
                "anim_text": (va.get("content", [{}])[0].get("text", "")[:400] if isinstance(va, dict) else None),
            }
    finally:
        proc.terminate()
        try:
            proc.wait(timeout=5)
        except Exception:
            proc.kill()
    return results


def build_html_viewer(bb_files):
    """Build self-contained HTML 3D canvas viewer (imageSmoothingEnabled=false, Emissive & Player Scale toggles)."""
    payload = {}
    for f in bb_files:
        m = json.loads(f.read_text(encoding="utf-8"))
        payload[f.stem] = {
            "name": f.stem,
            "resolution": m.get("resolution", {"width": 64, "height": 64}),
            "elements": m.get("elements", []),
            "tex": m["textures"][0]["source"] if m.get("textures") else "",
        }
    data_json = json.dumps(payload)
    html = f"""<!doctype html>
<html lang="vi"><head><meta charset="utf-8"/>
<title>Threadweaver of Crawling Chaos - 3D Pixel-Art Viewer</title>
<style>
  body {{ margin:0; background:#120c1a; color:#efe4f7; font-family:system-ui,sans-serif; display:flex; flex-direction:column; height:100vh; }}
  header {{ padding:10px 16px; background:#1e142c; border-bottom:1px solid #3c2854; display:flex; gap:12px; align-items:center; flex-wrap:wrap; }}
  select, button {{ background:#2b1e3d; color:#f5ebff; border:1px solid #6b4c88; border-radius:6px; padding:6px 10px; cursor:pointer; }}
  button.active {{ background:#a30626; border-color:#ff7a8a; }}
  canvas {{ flex:1; display:block; width:100%; height:100%; cursor:grab; }}
  .note {{ font-size:12px; color:#b8a4c9; margin-left:auto; }}
</style></head><body>
<header>
  <strong>Threadweaver of Crawling Chaos - Phase 1 3D Viewer</strong>
  <select id="modelSel"></select>
  <button id="emBtn" class="active">Emissive: ON</button>
  <button id="plBtn">Player Scale 1.8b: OFF</button>
  <button id="rstBtn">Reset View</button>
  <span class="note">Keo de xoay | Lan chuot de zoom | imageSmoothingEnabled = false</span>
</header>
<canvas id="cv"></canvas>
<script>
const MODELS = {data_json};
const sel = document.getElementById('modelSel');
Object.keys(MODELS).forEach(k => {{ const o = document.createElement('option'); o.value = k; o.textContent = k; sel.appendChild(o); }});
const cv = document.getElementById('cv');
const ctx = cv.getContext('2d');
let yaw = -0.65, pitch = 0.35, zoom = 11, emissiveOn = true, showPlayer = false, dragging = false, lx = 0, ly = 0;
let cur = null, texImg = new Image();

function loadModel(k) {{
  cur = MODELS[k];
  texImg = new Image();
  texImg.onload = draw;
  texImg.src = cur.tex;
  if (k.includes('outer_god')) zoom = 4.2;
  else if (k.includes('spell_circle')) zoom = 4.8;
  else if (k.includes('wings') || k.includes('crucible') || k.includes('doomspike')) zoom = 7.0;
  else zoom = 12.0;
  draw();
}}
sel.onchange = () => loadModel(sel.value);
document.getElementById('emBtn').onclick = e => {{ emissiveOn = !emissiveOn; e.target.textContent = 'Emissive: ' + (emissiveOn ? 'ON' : 'OFF'); e.target.classList.toggle('active', emissiveOn); draw(); }};
document.getElementById('plBtn').onclick = e => {{ showPlayer = !showPlayer; e.target.textContent = 'Player Scale 1.8b: ' + (showPlayer ? 'ON' : 'OFF'); e.target.classList.toggle('active', showPlayer); draw(); }};
document.getElementById('rstBtn').onclick = () => {{ yaw = -0.65; pitch = 0.35; loadModel(sel.value); }};
cv.onmousedown = e => {{ dragging = true; lx = e.clientX; ly = e.clientY; }};
window.onmouseup = () => dragging = false;
window.onmousemove = e => {{ if (!dragging) return; yaw += (e.clientX - lx) * 0.01; pitch = Math.max(-1.4, Math.min(1.4, pitch + (e.clientY - ly) * 0.01)); lx = e.clientX; ly = e.clientY; draw(); }};
cv.onwheel = e => {{ e.preventDefault(); zoom = Math.max(2, Math.min(35, zoom * (e.deltaY > 0 ? 0.9 : 1.1))); draw(); }};
window.onresize = () => {{ cv.width = cv.clientWidth; cv.height = cv.clientHeight; draw(); }};

function rotVec(p, o, r) {{
  let x = p[0]-o[0], y = p[1]-o[1], z = p[2]-o[2];
  const rx = r[0]*Math.PI/180, ry = r[1]*Math.PI/180, rz = r[2]*Math.PI/180;
  let c, s, t;
  c=Math.cos(rx); s=Math.sin(rx); t=y*c-z*s; z=y*s+z*c; y=t;
  c=Math.cos(ry); s=Math.sin(ry); t=x*c+z*s; z=-x*s+z*c; x=t;
  c=Math.cos(rz); s=Math.sin(rz); t=x*c-y*s; y=x*s+y*c; x=t;
  return [x+o[0], y+o[1], z+o[2]];
}}
function proj(p, cx, cy, center) {{
  let x = p[0]-center[0], y = p[1]-center[1], z = p[2]-center[2];
  let cyaw=Math.cos(yaw), syaw=Math.sin(yaw), cp=Math.cos(pitch), sp=Math.sin(pitch);
  let x1 = x*cyaw - z*syaw, z1 = x*syaw + z*cyaw;
  let y2 = y*cp - z1*sp, z2 = y*sp + z1*cp;
  return [cx + x1 * zoom, cy - y2 * zoom, z2];
}}
const FACE_IDX = {{
  north: [[0,0,0],[1,0,0],[1,1,0],[0,1,0]], south: [[1,0,1],[0,0,1],[0,1,1],[1,1,1]],
  east: [[1,0,0],[1,0,1],[1,1,1],[1,1,0]], west: [[0,0,1],[0,0,0],[0,1,0],[0,1,1]],
  up: [[0,1,0],[1,1,0],[1,1,1],[0,1,1]], down: [[0,0,1],[1,0,1],[1,0,0],[0,0,0]],
}};
function avgColor(uv) {{
  if (!texImg.complete || !texImg.naturalWidth) return '#c20835';
  const tc = document.createElement('canvas'); tc.width = texImg.naturalWidth; tc.height = texImg.naturalHeight;
  const tx = tc.getContext('2d'); tx.drawImage(texImg, 0, 0);
  const x0 = Math.floor(Math.min(uv[0], uv[2])), y0 = Math.floor(Math.min(uv[1], uv[3]));
  const w = Math.max(1, Math.floor(Math.abs(uv[2]-uv[0]))), h = Math.max(1, Math.floor(Math.abs(uv[3]-uv[1])));
  const d = tx.getImageData(x0, y0, w, h).data;
  let r=0,g=0,b=0,n=0;
  for (let i=0;i<d.length;i+=4) if (d[i+3]>30) {{ r+=d[i]; g+=d[i+1]; b+=d[i+2]; n++; }}
  if (!n) return null;
  return `rgb(${{Math.round(r/n)}},${{Math.round(g/n)}},${{Math.round(b/n)}})`;
}}
const colorCache = {{}};
function draw() {{
  if (!cur) return;
  cv.width = cv.clientWidth || 960; cv.height = cv.clientHeight || 600;
  ctx.imageSmoothingEnabled = false;
  ctx.fillStyle = '#120c1a'; ctx.fillRect(0,0,cv.width,cv.height);
  const els = cur.elements.filter(e => e.from && e.to);
  let mn=[1e9,1e9,1e9], mx=[-1e9,-1e9,-1e9];
  els.forEach(e => {{ for(let i=0;i<3;i++){{ mn[i]=Math.min(mn[i],e.from[i],e.to[i]); mx[i]=Math.max(mx[i],e.from[i],e.to[i]); }} }});
  const center = [(mn[0]+mx[0])/2, (mn[1]+mx[1])/2, (mn[2]+mx[2])/2];
  const quads = [];
  function pushBox(f, t, o, r, faces, em, solidCol) {{
    for (const [fn, idxs] of Object.entries(FACE_IDX)) {{
      let col = solidCol;
      if (!col) {{
        const fd = faces && faces[fn]; if (!fd || fd.texture === null) continue;
        const ck = cur.name + ':' + (fd.uv||[]).join(',');
        if (!(ck in colorCache)) colorCache[ck] = avgColor(fd.uv);
        col = colorCache[ck]; if (!col) continue;
      }}
      const pts = idxs.map(ix => proj(rotVec([ix[0]?t[0]:f[0], ix[1]?t[1]:f[1], ix[2]?t[2]:f[2]], o, r), cv.width/2, cv.height/2, center));
      const z = pts.reduce((s,p)=>s+p[2],0)/4;
      quads.push({{pts, z, col, em: em && emissiveOn}});
    }}
  }}
  if (showPlayer) {{
    const px = center[0] + (mx[0]-mn[0])*0.5 + 14, pz = center[2], py = mn[1];
    pushBox([px-4,py,pz-2],[px+4,py+12,pz+2],[px,py,pz],[0,0,0],null,false,'#34497a');
    pushBox([px-4,py+12,pz-2],[px+4,py+24,pz+2],[px,py,pz],[0,0,0],null,false,'#2f7a85');
    pushBox([px-4,py+24,pz-4],[px+4,py+32,pz+4],[px,py,pz],[0,0,0],null,false,'#b98e72');
  }}
  els.forEach(e => pushBox(e.from, e.to, e.origin||[0,0,0], e.rotation||[0,0,0], e.faces, (e.light_emission||0)>0, null));
  quads.sort((a,b)=>a.z-b.z);
  quads.forEach(q => {{
    ctx.beginPath(); q.pts.forEach((p,i)=>i?ctx.lineTo(p[0],p[1]):ctx.moveTo(p[0],p[1])); ctx.closePath();
    ctx.fillStyle = q.col;
    if (q.em) {{ ctx.shadowColor = q.col; ctx.shadowBlur = 10; }} else {{ ctx.shadowBlur = 0; }}
    ctx.fill();
    ctx.strokeStyle = 'rgba(15,8,24,0.35)'; ctx.lineWidth = 0.8; ctx.stroke();
  }});
  ctx.shadowBlur = 0;
}}
loadModel(Object.keys(MODELS)[0]);
</script></body></html>"""
    out = RENDERS / "threadweaver_3d_viewer.html"
    out.write_text(html, encoding="utf-8")
    print(f"[OK] Built interactive 3D viewer: {out}")


def paste_panel(sheet: Image.Image, draw: ImageDraw.ImageDraw, img: Image.Image, box, title, sub="", nearest=False):
    x0, y0, x1, y1 = box
    draw.rectangle([x0 - 2, y0 - 2, x1 + 2, y1 + 2], fill=(20, 15, 28), outline=(92, 66, 118), width=1)
    bw, bh = x1 - x0, y1 - y0
    ratio = min(bw / img.width, bh / img.height)
    nw, nh = max(1, int(img.width * ratio)), max(1, int(img.height * ratio))
    rs = img.resize((nw, nh), Image.Resampling.NEAREST if nearest else Image.Resampling.BILINEAR)
    sheet.paste(rs, (x0 + (bw - nw) // 2, y0 + (bh - nh) // 2))
    draw.text((x0 + 4, y0 - 16), title, fill=(255, 232, 175))
    if sub:
        draw.text((x0 + 4, y1 + 4), sub, fill=(185, 172, 205))


def build_emissive_mask_sheet(bb_files):
    """Display all 11 models' _e.png selective emissive masks side-by-side on dark charcoal."""
    cols = 4
    rows = math.ceil(len(bb_files) / cols)
    cw, ch = 260, 260
    sh = Image.new("RGB", (cols * (cw + 20) + 20, rows * (ch + 44) + 54), (14, 10, 20))
    dr = ImageDraw.Draw(sh)
    dr.text((16, 14), "Selective Emissive Masks (_e.png) - All 12 Models (black = non-emissive)", fill=(250, 232, 185))
    for i, f in enumerate(bb_files):
        r, c = divmod(i, cols)
        x0 = 20 + c * (cw + 20)
        y0 = 54 + r * (ch + 44)
        ep = MODELS / f"{f.stem}_e.png"
        if ep.exists():
            ea = Image.open(ep).convert("RGBA")
            arr = np.array(ea)
            active = int(np.sum(arr[:, :, 3] > 16))
            total = arr.shape[0] * arr.shape[1]
            pct = 100.0 * active / max(1, total)
            bg = Image.new("RGBA", ea.size, (10, 8, 16, 255))
            comp = Image.alpha_composite(bg, ea).convert("RGB")
            sub = f"{ea.width}x{ea.height} | lit {pct:.1f}% px"
        else:
            comp = Image.new("RGB", (64, 64), (40, 12, 16))
            sub = "MISSING _e.png"
        paste_panel(sh, dr, comp, (x0, y0, x0 + cw, y0 + ch), f.stem, sub=sub, nearest=True)
    out = RENDERS / "preview_emissive_masks.png"
    sh.save(out)
    print(f"[OK] Built emissive mask verification sheet: {out}")


def main():
    bb_files = sorted(MODELS.glob("*.bbmodel"))
    summary = {"validate": {}, "motion_qa": {}, "bbmodel_mcp": {}, "sha256": {}}

    # 1. Automated validate + SHA256
    for f in bb_files:
        summary["sha256"][f.name] = sha256_file(f)
        if f.name == "tw_weapon_athame.bbmodel":
            cmd = ["python3", str(STUDIO), "validate", str(f), "--tier", "weapon_hd", "--target", "display", "--strict-rig", "--json"]
        elif f.name == "tw_cosmetic_witch_hat.bbmodel":
            cmd = ["python3", str(STUDIO), "validate", str(f), "--tier", "weapon", "--target", "display", "--json"]
        else:
            cmd = ["python3", str(STUDIO), "validate", str(f), "--tier", "vfx", "--target", "bettermodel", "--vfx", "--strict-rig", "--json"]
        res = subprocess.run(cmd, capture_output=True, text=True)
        try:
            summary["validate"][f.name] = json.loads(res.stdout)
        except Exception:
            summary["validate"][f.name] = {"raw": res.stdout + res.stderr, "rc": res.returncode}
        summary["validate"][f.name]["exit_code"] = res.returncode

    # 2. motion_qa on every animated clip
    for f in bb_files:
        m = json.loads(f.read_text(encoding="utf-8"))
        for an in m.get("animations", []):
            cname = an["name"]
            cmd = ["python3", str(MOTION_QA), str(f), "--clip", cname]
            if f.stem in GROUNDED_VFX:
                cmd.append("--ground")
            res = subprocess.run(cmd, capture_output=True, text=True)
            summary["motion_qa"][f"{f.stem}:{cname}"] = {"exit_code": res.returncode, "output": (res.stdout + res.stderr).strip()[:300]}

    # 3. bbmodel-mcp validation
    summary["bbmodel_mcp"] = run_bbmodel_mcp_checks(bb_files)
    (QA / "validation_summary.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("[OK] Saved qa/validation_summary.json")

    # 4. Per-VFX Contact Sheets
    tmp_dir = QA / "_tmp_renders"
    tmp_dir.mkdir(exist_ok=True)
    for stem, anim, times in VFX_SHEET_SPECS:
        if stem in ("tw_vfx_eldritch_elixirs", "tw_vfx_sigil_scroll", "tw_vfx_crow_hex", "tw_vfx_outer_god"):
            continue
        bb = MODELS / f"{stem}.bbmodel"
        out = RENDERS / f"{stem}_sheet.png"
        subprocess.run(["python3", str(STUDIO), "contact-sheet", str(bb), "--out", str(out),
                        "--anim", anim, "--times", times, "--size", "320"], check=True)

    def render_two_row_sheet(out_name, title, bb_path, row1_specs, row2_specs):
        sh = Image.new("RGB", (5 * 300 + 24, 2 * 336 + 52), (16, 12, 22))
        dr = ImageDraw.Draw(sh)
        dr.text((14, 12), title, fill=(250, 232, 185))
        for ci, (lbl, vw, an, tm) in enumerate(row1_specs):
            im = run_studio_render(bb_path, tmp_dir / f"{out_name}_r1_{ci}.png", view=vw, anim=an, time_s=tm, size=320)
            x0 = 12 + ci * 300
            paste_panel(sh, dr, im, (x0, 50, x0 + 286, 336), lbl)
        for ci, (lbl, vw, an, tm) in enumerate(row2_specs):
            im = run_studio_render(bb_path, tmp_dir / f"{out_name}_r2_{ci}.png", view=vw, anim=an, time_s=tm, size=320)
            x0 = 12 + ci * 300
            paste_panel(sh, dr, im, (x0, 386, x0 + 286, 672), lbl)
        sh.save(RENDERS / out_name)

    # Clean 2-row sheet for tw_vfx_sigil_scroll (Row 1: fly_loop cast->flight, Row 2: impact_rings wrap)
    sig_bb = MODELS / "tw_vfx_sigil_scroll.bbmodel"
    render_two_row_sheet(
        "tw_vfx_sigil_scroll_sheet.png",
        "tw_vfx_sigil_scroll - Clean Action Progression (Row 1: fly_loop, Row 2: impact_rings)",
        sig_bb,
        [(f"fly_loop @ {tm:.2f}s", "iso", "fly_loop", tm) for tm in (0.00, 0.15, 0.30, 0.45, 0.55)],
        [(f"impact_rings @ {tm:.2f}s", "iso", "impact_rings", tm) for tm in (0.00, 0.20, 0.45, 0.75, 1.05)],
    )
    # Clean 2-row sheet for tw_vfx_eldritch_elixirs (zero rest-pose overlap)
    elx_bb = MODELS / "tw_vfx_eldritch_elixirs.bbmodel"
    render_two_row_sheet(
        "tw_vfx_eldritch_elixirs_sheet.png",
        "tw_vfx_eldritch_elixirs - Clean Hero Variants (Row 1) & Cyan Ice Progression (Row 2)",
        elx_bb,
        [
            ("Throw Flask (0.10s)",        "iso", "throw_spin",         0.10),
            ("Elixir 1: Cyan Ice (0.35s)", "iso", "burst_cyan_ice",     0.35),
            ("Elixir 2: Red Blood (0.30s)","iso", "burst_red_blood",    0.30),
            ("Elixir 3: Magma (0.35s)",    "iso", "burst_orange_magma", 0.35),
            ("Elixir 4: Void Hex (0.35s)", "iso", "burst_void_hex",     0.35),
        ],
        [(f"burst_cyan_ice @ {tm:.2f}s", "iso", "burst_cyan_ice", tm) for tm in (0.00, 0.15, 0.35, 0.60, 0.85)],
    )
    # Clean 2-row sheets for Crow Hex, Outer God, Crucible detonate, Doomspike launch
    crow_bb = MODELS / "tw_vfx_crow_hex.bbmodel"
    render_two_row_sheet(
        "tw_vfx_crow_hex_sheet.png",
        "tw_vfx_crow_hex - Clean Action Sheet (Row 1: flight, Row 2: detonate)",
        crow_bb,
        [(f"flight @ {tm:.2f}s", "iso", "flight", tm) for tm in (0.00, 0.10, 0.25, 0.35, 0.45)],
        [(f"detonate @ {tm:.2f}s", "iso", "detonate", tm) for tm in (0.00, 0.10, 0.20, 0.40, 0.55)],
    )
    render_two_row_sheet(
        "tw_vfx_crow_hex_flight_sheet.png",
        "tw_vfx_crow_hex - Flight Multi-Angle (Row 1 @ 0.15s) & Progression (Row 2)",
        crow_bb,
        [(f"flight {vw} (0.15s)", vw, "flight", 0.15) for vw in ("front", "right", "back", "top", "iso")],
        [(f"flight @ {tm:.2f}s", "iso", "flight", tm) for tm in (0.00, 0.10, 0.25, 0.35, 0.45)],
    )
    og_bb = MODELS / "tw_vfx_outer_god.bbmodel"
    render_two_row_sheet(
        "tw_vfx_outer_god_sheet.png",
        "tw_vfx_outer_god - ritual_channel Multi-Angle (Row 1 @ 0.50s) & Loop (Row 2)",
        og_bb,
        [(f"channel {vw} (0.50s)", vw, "ritual_channel", 0.50) for vw in ("front", "right", "back", "top", "iso")],
        [(f"ritual_channel @ {tm:.2f}s", "iso", "ritual_channel", tm) for tm in (0.00, 0.50, 1.00, 1.50, 1.95)],
    )
    render_two_row_sheet(
        "tw_vfx_outer_god_summon_sheet.png",
        "tw_vfx_outer_god - summon_unfold (Row 1: Iso, Row 2: Front)",
        og_bb,
        [(f"summon iso @ {tm:.2f}s", "iso", "summon_unfold", tm) for tm in (0.00, 0.25, 0.55, 0.80, 1.05)],
        [(f"summon front @ {tm:.2f}s", "front", "summon_unfold", tm) for tm in (0.00, 0.25, 0.55, 0.80, 1.05)],
    )
    render_two_row_sheet(
        "tw_vfx_outer_god_blast_sheet.png",
        "tw_vfx_outer_god - final_slam_blast (Row 1: Iso, Row 2: Front)",
        og_bb,
        [(f"blast iso @ {tm:.2f}s", "iso", "final_slam_blast", tm) for tm in (0.00, 0.15, 0.35, 0.65, 0.90)],
        [(f"blast front @ {tm:.2f}s", "front", "final_slam_blast", tm) for tm in (0.00, 0.15, 0.35, 0.65, 0.90)],
    )
    cru_bb = MODELS / "tw_vfx_abyssal_crucible.bbmodel"
    render_two_row_sheet(
        "tw_vfx_abyssal_crucible_detonate_sheet.png",
        "tw_vfx_abyssal_crucible - elixir_detonate (Row 1: Iso, Row 2: Front)",
        cru_bb,
        [(f"detonate iso @ {tm:.2f}s", "iso", "elixir_detonate", tm) for tm in (0.00, 0.10, 0.20, 0.45, 0.75)],
        [(f"detonate front @ {tm:.2f}s", "front", "elixir_detonate", tm) for tm in (0.00, 0.10, 0.20, 0.45, 0.75)],
    )
    def render_model_fixed_cam(bb_path: Path, view="iso", anim_name=None, anim_time=0.0,
                               bmin_fix=None, bmax_fix=None, size=320) -> Image.Image:
        model = json.loads(bb_path.read_text(encoding="utf-8"))
        tex, _ = bbs.load_embedded_texture(model)
        th, tw = tex.shape[:2]
        res_w = float(model.get("resolution", {}).get("width", tw) or tw)
        res_h = float(model.get("resolution", {}).get("height", th) or th)
        sx_uv, sy_uv = tw / res_w, th / res_h
        alpha_ch = tex[:, :, 3]
        has_translucent = bool(np.any((alpha_ch >= 16) & (alpha_ch < 235)))
        world_mats, group_defs, group_of_elem = bbs.build_group_world_matrices(model, anim_name, anim_time)
        tris = []
        for elem in model.get("elements", []):
            if elem.get("type", "cube") != "cube":
                continue
            uid = elem.get("uuid")
            g_uid = group_of_elem.get(uid)
            g_name = group_defs[g_uid]["name"] if g_uid in group_defs else ""
            ename_l = elem.get("name", "").lower()
            is_glow = bool(elem.get("light_emission", g_name.startswith("glow_") or any(k in ename_l for k in bbs.EMISSIVE_KEYWORDS)))
            m = world_mats.get(g_uid, bbs.mat_identity()) @ bbs.mat_around_pivot(elem.get("origin", [0, 0, 0]), elem.get("rotation", [0, 0, 0]))
            for fname, verts, uvs in bbs.element_quads(elem):
                wv = [(m @ np.array([vx, vy, vz, 1.0], dtype=np.float64))[:3] for vx, vy, vz in verts]
                shade = 1.04 if is_glow else bbs.FACE_SHADE.get(fname, 0.85)
                tris.append((wv[0], wv[1], wv[2], uvs[0], uvs[1], uvs[2], shade))
                tris.append((wv[0], wv[2], wv[3], uvs[0], uvs[2], uvs[3], shade))
        color_buf = np.full((size, size, 3), (16, 12, 24), dtype=np.uint8)
        z_buf = np.full((size, size), np.inf, dtype=np.float64)
        bmin = np.array(bmin_fix, dtype=np.float64)
        bmax = np.array(bmax_fix, dtype=np.float64)
        center = (bmin + bmax) * 0.5
        span = float(np.max(bmax - bmin))
        radius = max(span * 0.58, 6.0)
        view_dirs = {"right": np.array([1.0, 0.04, 0.0]), "iso": np.array([-0.55, 0.34, -0.76])}
        vdir = view_dirs.get(view, view_dirs["iso"])
        vdir = vdir / np.linalg.norm(vdir)
        view_mat = bbs.look_at_matrix(center + vdir * (radius * 2.5), center)
        ortho_half = radius * 0.92
        half_px = size * 0.5
        def project(p):
            cp = view_mat @ np.array([p[0], p[1], p[2], 1.0], dtype=np.float64)
            return (cp[0] / ortho_half) * (half_px * 0.95) + half_px, (-cp[1] / ortho_half) * (half_px * 0.95) + half_px, -cp[2]
        opaque_thresh = 16 if not has_translucent else 235
        trans_tris = []
        for p0, p1, p2, uv0, uv1, uv2, shade in tris:
            x0, y0, z0 = project(p0); x1, y1, z1 = project(p1); x2, y2, z2 = project(p2)
            min_x = max(0, int(math.floor(min(x0, x1, x2)))); max_x = min(size - 1, int(math.ceil(max(x0, x1, x2))))
            min_y = max(0, int(math.floor(min(y0, y1, y2)))); max_y = min(size - 1, int(math.ceil(max(y0, y1, y2))))
            if min_x > max_x or min_y > max_y:
                continue
            denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
            if abs(denom) < 1e-9:
                continue
            gy, gx = np.mgrid[min_y:max_y + 1, min_x:max_x + 1]
            px, py = gx + 0.5, gy + 0.5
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
            ui = np.clip(np.floor((w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]) * sx_uv).astype(np.int32), 0, tw - 1)
            vi = np.clip(np.floor((w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]) * sy_uv).astype(np.int32), 0, th - 1)
            rgba = tex[vi, ui]; alpha = rgba[:, :, 3]
            if has_translucent and np.any(inside & (alpha >= 16) & (alpha < 235)):
                trans_tris.append(((z0 + z1 + z2) / 3.0, min_x, max_x, min_y, max_y, inside, z, rgba, alpha, shade))
            fmask = mask & (alpha >= opaque_thresh)
            if np.any(fmask):
                z_slice[fmask] = z[fmask]
                color_buf[min_y:max_y + 1, min_x:max_x + 1][fmask] = np.clip(rgba[fmask, :3].astype(np.float32) * shade, 0, 255).astype(np.uint8)
        if trans_tris:
            trans_tris.sort(key=lambda item: item[0], reverse=True)
            for (_, min_x, max_x, min_y, max_y, inside, z, rgba, alpha, shade) in trans_tris:
                z_slice = z_buf[min_y:max_y + 1, min_x:max_x + 1]
                tmask = inside & (z < z_slice) & (alpha >= 16) & (alpha < 235)
                if np.any(tmask):
                    a = (alpha[tmask].astype(np.float32) / 255.0)[:, None]
                    src = rgba[tmask, :3].astype(np.float32) * shade
                    c_slice = color_buf[min_y:max_y + 1, min_x:max_x + 1]
                    c_slice[tmask] = np.clip(src * a + c_slice[tmask].astype(np.float32) * (1.0 - a), 0, 255).astype(np.uint8)
        return Image.fromarray(color_buf, "RGB")

    ds_bb = MODELS / "tw_vfx_doomspike.bbmodel"
    ds_sh = Image.new("RGB", (5 * 300 + 24, 2 * 336 + 52), (16, 12, 22))
    ds_dr = ImageDraw.Draw(ds_sh)
    ds_dr.text((14, 12), "tw_vfx_doomspike - launch_burst Fixed-Camera (Row 1: 3/4 Front-Iso, Row 2: Right/Side Profile)", fill=(250, 232, 185))
    for ci, tm in enumerate((0.00, 0.20, 0.40, 0.65, 0.85)):
        im_i = render_model_fixed_cam(ds_bb, "iso", "launch_burst", tm, [-22.0, 4.0, -72.0], [22.0, 32.0, 26.0], size=320)
        im_r = render_model_fixed_cam(ds_bb, "right", "launch_burst", tm, [-22.0, 4.0, -72.0], [22.0, 32.0, 26.0], size=320)
        x0 = 12 + ci * 300
        paste_panel(ds_sh, ds_dr, im_i, (x0, 50, x0 + 286, 336), f"launch iso @ {tm:.2f}s")
        paste_panel(ds_sh, ds_dr, im_r, (x0, 386, x0 + 286, 672), f"launch side @ {tm:.2f}s")
    ds_sh.save(RENDERS / "tw_vfx_doomspike_launch_sheet.png")
    # Clean 1-row progression strips for Red/Magma/Void elixirs (no multi-variant rest-pose overlap!)
    for suffix, an, label in (
        ("red",   "burst_red_blood",    "Elixir 2: Red Blood Pool (filled glowing crimson + splash crest)"),
        ("magma", "burst_orange_magma", "Elixir 3: Orange Magma Burst"),
        ("void",  "burst_void_hex",     "Elixir 4: Void Hex Rift"),
    ):
        strip = Image.new("RGB", (5 * 300 + 24, 336 + 52), (16, 12, 22))
        sd = ImageDraw.Draw(strip)
        sd.text((14, 12), f"tw_vfx_eldritch_elixirs - {label}", fill=(250, 232, 185))
        for ci, tm in enumerate([0.00, 0.15, 0.35, 0.60, 0.80]):
            im = run_studio_render(elx_bb, tmp_dir / f"elx_{suffix}_{ci}.png", view="iso", anim=an, time_s=tm, size=320)
            x0 = 12 + ci * 300
            paste_panel(strip, sd, im, (x0, 50, x0 + 286, 336), f"{an} @ {tm:.2f}s")
        strip.save(RENDERS / f"tw_vfx_eldritch_elixirs_{suffix}_sheet.png")
    # Witch hat + Athame multi-angle & display QA sheets
    subprocess.run(["python3", str(STUDIO), "contact-sheet", str(MODELS / "tw_cosmetic_witch_hat.bbmodel"),
                    "--out", str(RENDERS / "tw_cosmetic_witch_hat_sheet.png"), "--size", "320"], check=True)
    subprocess.run(["python3", str(STUDIO), "contact-sheet", str(MODELS / "tw_weapon_athame.bbmodel"),
                    "--out", str(RENDERS / "tw_weapon_athame_sheet.png"), "--size", "320"], check=True)
    subprocess.run(["python3", str(STUDIO), "display-sheet", str(MODELS / "tw_weapon_athame.bbmodel"),
                    "--out", str(RENDERS / "tw_weapon_athame_display_qa.png"), "--preset", "spear_melee"], check=True)
    # 4-panel Java animated texture (.mcmeta) eye-blink & flowing-blood preview
    anim_strip_path = MODELS / "tw_weapon_athame_anim.png"
    if anim_strip_path.exists():
        import base64 as _b64, io as _io
        strip_im = Image.open(anim_strip_path).convert("RGBA")
        sw, sh_tot = strip_im.size
        base_bb = json.loads((MODELS / "tw_weapon_athame.bbmodel").read_text(encoding="utf-8"))
        blink_sheet = Image.new("RGB", (4 * 340 + 24, 390 + 52), (16, 12, 22))
        bdr = ImageDraw.Draw(blink_sheet)
        bdr.text((14, 12), "tw_weapon_athame - Java Animated Texture (.mcmeta) Eye Blink & Flowing Blood Preview", fill=(250, 232, 185))
        for ci, (fi, lbl) in enumerate([(0, "Frame 0: Open + Blood Flow"), (4, "Frame 4: Half-Closed Eyelids"), (5, "Frame 5: Closed Golden Slit"), (7, "Frame 7: Open + Blood Pulse")]):
            fr = strip_im.crop((0, fi * sw, sw, (fi + 1) * sw))
            buf = _io.BytesIO()
            fr.save(buf, format="PNG")
            tmp_bb = json.loads(json.dumps(base_bb))
            tmp_bb["textures"][0]["source"] = "data:image/png;base64," + _b64.b64encode(buf.getvalue()).decode("ascii")
            tmp_bb_path = tmp_dir / f"athame_blink_{fi}.bbmodel"
            tmp_bb_path.write_text(json.dumps(tmp_bb), encoding="utf-8")
            im = run_studio_render(tmp_bb_path, tmp_dir / f"athame_blink_{fi}.png", view="front", size=340)
            x0 = 12 + ci * 340
            paste_panel(blink_sheet, bdr, im, (x0, 50, x0 + 324, 386), lbl)
        blink_sheet.save(RENDERS / "tw_weapon_athame_blink_sheet.png")
    print("[OK] Rendered all VFX, Athame, Blink Preview & Witch Hat contact sheets")

    # 5. Clay Silhouette Sheet (360px untextured)
    clay_items = [
        ("Athame Front",    MODELS / "tw_weapon_athame.bbmodel",       "front", None, None),
        ("Athame Side",     MODELS / "tw_weapon_athame.bbmodel",       "right", None, None),
        ("Athame Iso",      MODELS / "tw_weapon_athame.bbmodel",       "iso",   None, None),
        ("Witch Hat Iso",   MODELS / "tw_cosmetic_witch_hat.bbmodel",  "iso",   None, None),
        ("Crow Hex Flight", MODELS / "tw_vfx_crow_hex.bbmodel",        "iso",   "flight", 0.10),
        ("Doomspike",       MODELS / "tw_vfx_doomspike.bbmodel",       "iso",   "summon_ready", 0.40),
        ("Crucible",        MODELS / "tw_vfx_abyssal_crucible.bbmodel","iso",   "pull_loop", 0.25),
        ("Outer God",       MODELS / "tw_vfx_outer_god.bbmodel",       "iso",   "ritual_channel", 0.50),
    ]
    clay_sheet = Image.new("RGB", (4 * 340 + 30, 2 * 370 + 50), (18, 14, 24))
    cd = ImageDraw.Draw(clay_sheet)
    cd.text((16, 10), "V3 Untextured Clay Silhouettes (360px pass - zero color/emissive)", fill=(240, 225, 250))
    for i, (lbl, bb, vw, an, tm) in enumerate(clay_items):
        r, c = divmod(i, 4)
        im = run_studio_render(bb, tmp_dir / f"clay_{i}.png", view=vw, anim=an, time_s=tm, size=360, clay=True)
        paste_panel(clay_sheet, cd, im, (16 + c * 340, 48 + r * 365, 16 + c * 340 + 320, 48 + r * 365 + 320), lbl)
    clay_sheet.save(RENDERS / "preview_clay_silhouettes.png")

    # 6. Emissive Mask Verification Sheet (all 11 _e.png)
    build_emissive_mask_sheet(bb_files)

    # 7. Weapon & Witch Hat 1:1 Comparison Sheet (true bright-sky daylight render!)
    ref01 = Image.open(REF / "ref_01_mcmodels_banner_lightbox.png").convert("RGB")
    rw, rh = ref01.size
    side = rh - 62
    ref01_sq = ref01.crop(((rw - side) // 2, 62, (rw + side) // 2, 62 + side))
    yt01 = Image.open(REF / "yt_01_weapon_3p_closeup.png").convert("RGB")
    yt04 = Image.open(REF / "yt_04_weapon_1p_thread_passive.png").convert("RGB")
    our_h45 = run_studio_render(MODELS / "tw_weapon_athame.bbmodel", tmp_dir / "w_h45.png", view="hero45", size=420)
    our_front = run_studio_render(MODELS / "tw_weapon_athame.bbmodel", tmp_dir / "w_fr.png", view="front", size=420)
    our_day = render_model_sky(MODELS / "tw_weapon_athame.bbmodel", view="hero45", size=420)
    hat_night = run_studio_render(MODELS / "tw_cosmetic_witch_hat.bbmodel", tmp_dir / "hat_n.png", view="iso", size=420)
    hat_day = render_model_sky(MODELS / "tw_cosmetic_witch_hat.bbmodel", view="iso", size=420)
    w_sheet = Image.new("RGB", (3 * 380 + 32, 3 * 380 + 72), (16, 12, 22))
    wd = ImageDraw.Draw(w_sheet)
    wd.text((16, 12), "Eye-Seal Athame & Witch Hat - 1:1 Reference vs Recreated Models (Dark & True Daylight Sky)", fill=(250, 232, 185))
    paste_panel(w_sheet, wd, ref01_sq, (16, 52, 376, 412), "Ref 01 - MCModels Square Crop")
    paste_panel(w_sheet, wd, yt01,     (396, 52, 756, 412), "Video yt_01 - 3P In-Game")
    paste_panel(w_sheet, wd, yt04,     (776, 52, 1136, 412), "Video yt_04 - 1P In-Game")
    paste_panel(w_sheet, wd, our_h45,  (16, 444, 376, 804), "Our Athame - Hero -45 (Night)")
    paste_panel(w_sheet, wd, our_day,  (396, 444, 756, 804), "Our Athame - Hero -45 (Daylight Sky)")
    paste_panel(w_sheet, wd, our_front,(776, 444, 1136, 804), "Our Athame - Front 3-Tier Check")
    paste_panel(w_sheet, wd, yt01,     (16, 836, 376, 1196), "Ref 01 / yt_01 - Witch Hat In-Game")
    paste_panel(w_sheet, wd, hat_night,(396, 836, 756, 1196), "Our Witch Hat - Iso (Night)")
    paste_panel(w_sheet, wd, hat_day,  (776, 836, 1136, 1196), "Our Witch Hat - Iso (True Daylight Sky)")
    w_sheet.save(RENDERS / "preview_weapon_comparison.png")

    # 8. VFX Comparison Sheets (1: Thread/Sigil/Crow, Elixirs: all 4 individually, 2: Doomspike/Wings/Crucible/Circle/Outer God)
    def build_vfx_cmp(out_name, title, rows):
        sh = Image.new("RGB", (3 * 380 + 32, len(rows) * 265 + 56), (16, 12, 22))
        dr = ImageDraw.Draw(sh)
        dr.text((16, 12), title, fill=(250, 232, 185))
        for ri, (label, ref_fn, bb_stem, anim, t_s, vw) in enumerate(rows):
            y0 = 48 + ri * 265
            r_im = Image.open(REF / ref_fn).convert("RGB")
            bb_p = MODELS / f"{bb_stem}.bbmodel"
            n_im = run_studio_render(bb_p, tmp_dir / f"cmp_{out_name}_{ri}.png",
                                     view=vw, anim=anim, time_s=t_s, size=360)
            d_im = render_model_sky(bb_p, view=vw, anim_name=anim, anim_time=t_s, size=360)
            paste_panel(sh, dr, r_im, (16, y0, 376, y0 + 230), f"Ref: {ref_fn}")
            paste_panel(sh, dr, n_im, (396, y0, 756, y0 + 230), f"{label} (Dark/Night)")
            paste_panel(sh, dr, d_im, (776, y0, 1136, y0 + 230), f"{label} (True Daylight Sky)")
        sh.save(RENDERS / out_name)

    build_vfx_cmp("preview_vfx_comparison_1.png",
                  "VFX Batch 1 - Reference vs Night vs True Daylight Sky (Thread Halo, Sigil Volley, Crow Hex)", [
                      ("Thread Halo (orbit)",    "yt_04_weapon_1p_thread_passive.png", "tw_vfx_thread_halo",  "orbit_loop", 0.50, "front"),
                      ("Sigil Volley (fly)",     "yt_05_sigil_volley.png",             "tw_vfx_sigil_scroll", "fly_loop",   0.20, "iso"),
                      ("Crow Hex (detonate)",    "yt_08_crow_hex_detonate.png",        "tw_vfx_crow_hex",     "detonate",   0.20, "iso"),
                  ])
    build_vfx_cmp("preview_vfx_comparison_elixirs.png",
                  "Eldritch Elixirs (All 4 Variants) - Reference vs Night vs True Daylight Sky", [
                      ("Elixir 1: Cyan Ice",     "yt_10_eldritch_elixirs_ice.png",   "tw_vfx_eldritch_elixirs", "burst_cyan_ice",     0.35, "iso"),
                      ("Elixir 2: Red Blood",    "yt_12_eldritch_elixirs_pools.png", "tw_vfx_eldritch_elixirs", "burst_red_blood",    0.30, "iso"),
                      ("Elixir 3: Orange Magma", "yt_12_eldritch_elixirs_pools.png", "tw_vfx_eldritch_elixirs", "burst_orange_magma", 0.35, "iso"),
                      ("Elixir 4: Void Hex",     "yt_12_eldritch_elixirs_pools.png", "tw_vfx_eldritch_elixirs", "burst_void_hex",     0.35, "iso"),
                  ])
    build_vfx_cmp("preview_vfx_comparison_2.png",
                  "VFX Batch 2 - Reference vs Night vs True Daylight Sky (Doomspike, Wings, Crucible, Circle, Outer God)", [
                      ("Doomspike (ready)",      "yt_13_doomspike_summon.png",       "tw_vfx_doomspike",        "summon_ready",   0.40, "iso"),
                      ("Circle Wings (hover)",   "yt_18_circle_wings_doomspike.png", "tw_vfx_circle_wings",     "hover_loop",     0.50, "front"),
                      ("Abyssal Crucible",       "yt_15_abyssal_crucible_model.png", "tw_vfx_abyssal_crucible", "pull_loop",      0.25, "iso"),
                      ("Spell Circle (dome)",    "yt_17_spell_circle_dome.png",      "tw_vfx_spell_circle",     "active_loop",    0.50, "iso"),
                      ("Outer God (channel)",    "yt_20_outer_god_orbit.png",        "tw_vfx_outer_god",        "ritual_channel", 0.50, "iso"),
                  ])

    # 9. Standalone interactive HTML 3D viewer
    build_html_viewer(bb_files)
    print("\n=== ALL QA & RENDERS COMPLETE ===")


if __name__ == "__main__":
    main()
