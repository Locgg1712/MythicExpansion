(() => {
/* ============================================================
   高精度渐开线直齿轮 —— Blockbench 程序化生成
   轴线 Z，齿宽对称于 z = 0
   ============================================================ */
const TAU = Math.PI * 2;
const report = { errors: [], info: {} };

/* ---------- 0. 清空 ---------- */
Outliner.root.slice().forEach(e => { try { e.remove(false); } catch (err) {} });
Texture.all.slice().forEach(t => { try { t.remove(false); } catch (err) {} });
try { Animation.all.slice().forEach(a => { try { a.remove(); } catch (e2) {} }); } catch (err) {}

/* ---------- 1. 参数 ---------- */
const N = 24, MOD = 3.0;
const ALPHA = 20 * Math.PI / 180;
const RP = MOD * N / 2, RB = RP * Math.cos(ALPHA), RA = RP + MOD, RF = RP - 1.25 * MOD;
const ZH = 7.0, R_RIM_IN = 26.5, R_STEP = 29.4, R_HUB = 13.0, R_BORE = 5.5;
const C_OUT = 0.25, C_IN = 0.28;
const ZH_WEB = 6.3;   // 轮缘腹板（下沉面）
const ZH_BOLT_RIM = 28.0;
const S = TAU / N;

/* ---------- 2. 齿形 ---------- */
const inv = a => Math.tan(a) - a;
const INV_P = inv(ALPHA);
const halfAng = r => {
  const ca = Math.min(1, RB / r);
  return Math.PI * MOD / (4 * RP) + INV_P - inv(Math.acos(ca));
};
const P2 = (r, a) => [r * Math.cos(a), r * Math.sin(a)];
const HA_RB = halfAng(RB), HA_RA = halfAng(RA), G = HA_RB + 0.0175;

function fillet(r0, a0, r1, a1, n) {
  const p0 = P2(r0, a0), p2 = P2(r1, a1);
  const pc = P2(r0 + 0.2 * (r1 - r0), a0 + 0.5 * (a1 - a0));
  const res = [];
  for (let i = 1; i <= n; i++) {
    const t = i / (n + 1), u = 1 - t;
    res.push([u * u * p0[0] + 2 * u * t * pc[0] + t * t * p2[0],
              u * u * p0[1] + 2 * u * t * pc[1] + t * t * p2[1]]);
  }
  return res;
}

const INVO_K = 15;
function toothLoopPoints(tc) {
  const arr = [];
  const aStart = tc - S + G, aEnd = tc - G;
  arr.push(P2(RF, aStart), P2(RF, (aStart + aEnd) / 2), P2(RF, aEnd));
  fillet(RF, aEnd, RB, tc - HA_RB, 2).forEach(p => arr.push(p));
  arr.push(P2(RB, tc - HA_RB));
  for (let k = 1; k <= INVO_K; k++) {
    const r = RB + (RA - RB) * Math.pow(k / INVO_K, 0.82);
    arr.push(P2(r, tc - halfAng(r)));
  }
  arr.push(P2(RA, tc - HA_RA * 0.72), P2(RA, tc - HA_RA * 0.36), P2(RA, tc),
           P2(RA, tc + HA_RA * 0.36), P2(RA, tc + HA_RA * 0.72));
  for (let k = INVO_K; k >= 0; k--) {
    const r = RB + (RA - RB) * Math.pow(k / INVO_K, 0.82);
    arr.push(P2(r, tc + halfAng(r)));
  }
  fillet(RB, tc + HA_RB, RF, tc + G, 2).forEach(p => arr.push(p));
  arr.push(P2(RF, tc + G));
  return arr;
}

const outerLoop = [];
for (let i = 0; i < N; i++) {
  const pts = toothLoopPoints(i * S);
  (i === 0 ? pts : pts.slice(1)).forEach(p => outerLoop.push(p));
}
outerLoop.pop();

function innerLoopFrom(outer, r) {
  const res = [];
  let prev = null, off = 0;
  for (const p of outer) {
    let a = Math.atan2(p[1], p[0]);
    if (prev !== null) { while (a + off < prev - 1e-9) off += TAU; }
    a += off; prev = a;
    res.push([r * Math.cos(a), r * Math.sin(a)]);
  }
  return res;
}

function circleLoop(r, n) {
  const res = [];
  for (let i = 0; i < n; i++) {
    const a = i * TAU / n;
    res.push([r * Math.cos(a), r * Math.sin(a)]);
  }
  return res;
}

/* ---------- 3. 环内缩 ---------- */
function insetLoop(loop, d) {
  const n = loop.length, out = new Array(n);
  for (let i = 0; i < n; i++) {
    const p = loop[i], a = loop[(i - 1 + n) % n], b = loop[(i + 1) % n];
    let d1x = p[0] - a[0], d1y = p[1] - a[1];
    let d2x = b[0] - p[0], d2y = b[1] - p[1];
    const l1 = Math.hypot(d1x, d1y) || 1, l2 = Math.hypot(d2x, d2y) || 1;
    d1x /= l1; d1y /= l1; d2x /= l2; d2y /= l2;
    const n1x = -d1y, n1y = d1x, n2x = -d2y, n2y = d2x;
    let mx = n1x + n2x, my = n1y + n2y;
    const den = 1 + (n1x * n2x + n1y * n2y);
    if (den < 1e-4) { mx = n1x; my = n1y; } else { mx /= den; my /= den; }
    out[i] = [p[0] + mx * d, p[1] + my * d];
  }
  return out;
}

/* ---------- 4. 几何辅助 ---------- */
function rnd4(v) { return Math.round(v * 10000) / 10000; }

const V = {
  add(list, x, y, z) { list.push([x, y, z]); return list.length - 1; },
  quad(verts, faces, i0, i1, i2, i3, wx, wy, wz) {
    const a = verts[i0], b = verts[i1], c = verts[i2];
    const ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
    const vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    faces.push((nx * wx + ny * wy + nz * wz) < 0 ? [i0, i3, i2, i1] : [i0, i1, i2, i3]);
  },
  tri(verts, faces, i0, i1, i2, wx, wy, wz) {
    const a = verts[i0], b = verts[i1], c = verts[i2];
    const ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
    const vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    faces.push((nx * wx + ny * wy + nz * wz) < 0 ? [i0, i2, i1] : [i0, i1, i2]);
  }
};

function buildRing(outer, inner, z0, z1, cO, cI, texCfg) {
  const cfg = texCfg || { body: 'body' };
  const verts = [], faces = [], faceTex = [];
  const M = outer.length;
  const R = [
    { z: z0,      o: insetLoop(outer, cO), i: insetLoop(inner, -cI) },
    { z: z0 + cO, o: outer,                i: inner },
    { z: z1 - cO, o: outer,                i: inner },
    { z: z1,      o: insetLoop(outer, cO), i: insetLoop(inner, -cI) }
  ];
  const idx = [[], [], [], []], iidx = [[], [], [], []];
  for (let r = 0; r < 4; r++) {
    for (let i = 0; i < M; i++) idx[r].push(V.add(verts, R[r].o[i][0], R[r].o[i][1], R[r].z));
    for (let i = 0; i < M; i++) iidx[r].push(V.add(verts, R[r].i[i][0], R[r].i[i][1], R[r].z));
  }
  const outNormal = i => {
    const a = outer[i], b = outer[(i + 1) % M];
    const dx = b[0] - a[0], dy = b[1] - a[1], l = Math.hypot(dx, dy) || 1;
    return [dy / l, -dx / l];
  };
  for (let r = 0; r < 3; r++) {
    for (let i = 0; i < M; i++) {
      const j = (i + 1) % M;
      const n = outNormal(i);
      /* 中段侧壁 = 齿面，按半径区分「磨齿面」与「淬火齿根」 */
      let key = cfg.body;
      if (r === 1 && cfg.flank) {
        const rA = Math.hypot(outer[i][0], outer[i][1]);
        const rB = Math.hypot(outer[j][0], outer[j][1]);
        key = (rA + rB) * 0.5 >= cfg.rb ? cfg.flank : (cfg.root || cfg.flank);
      }
      V.quad(verts, faces, idx[r][i], idx[r][j], idx[r + 1][j], idx[r + 1][i], n[0], n[1], 0);
      faceTex.push(key);
      const ip = inner[i], il = Math.hypot(ip[0], ip[1]) || 1;
      V.quad(verts, faces, iidx[r][i], iidx[r][j], iidx[r + 1][j], iidx[r + 1][i], -ip[0] / il, -ip[1] / il, 0);
      faceTex.push(cfg.body);
    }
  }
  for (let i = 0; i < M; i++) {
    const j = (i + 1) % M;
    V.quad(verts, faces, idx[0][i], idx[0][j], iidx[0][j], iidx[0][i], 0, 0, -1);
    faceTex.push(cfg.body);
    V.quad(verts, faces, idx[3][i], idx[3][j], iidx[3][j], iidx[3][i], 0, 0, 1);
    faceTex.push(cfg.body);
  }
  return { verts, faces, faceTex };
}

function buildLathe(profile, segs, a0) {
  const verts = [], faces = [];
  const n = profile.length, off = a0 || 0, idx = [];
  for (let s = 0; s < segs; s++) {
    const a = off + s * TAU / segs, ca = Math.cos(a), sa = Math.sin(a), row = [];
    for (let i = 0; i < n; i++) row.push(V.add(verts, profile[i][0] * ca, profile[i][0] * sa, profile[i][1]));
    idx.push(row);
  }
  let area = 0;
  for (let i = 0; i < n; i++) {
    const a = profile[i], b = profile[(i + 1) % n];
    area += a[0] * b[1] - b[0] * a[1];
  }
  const ccw = area > 0;
  for (let s = 0; s < segs; s++) {
    const s2 = (s + 1) % segs, am = off + (s + 0.5) * TAU / segs;
    const ca = Math.cos(am), sa = Math.sin(am);
    for (let i = 0; i < n; i++) {
      const i2 = (i + 1) % n, p = profile[i], q = profile[i2];
      const dr = q[0] - p[0], dz = q[1] - p[1], l = Math.hypot(dr, dz) || 1;
      let nr = dz / l, nz = -dr / l;
      if (!ccw) { nr = -nr; nz = -nz; }
      V.quad(verts, faces, idx[s][i], idx[s][i2], idx[s2][i2], idx[s2][i], nr * ca, nr * sa, nz);
    }
  }
  return { verts, faces };
}

function loftOctSections(verts, faces, theta, sections) {
  const ct = Math.cos(theta), st = Math.sin(theta), tx = -st, ty = ct, rings = [];
  for (const sec of sections) {
    const w = sec.w, h = sec.h, c = sec.ch;
    const prof = [
      [-w, -h + c], [-w + c, -h], [w - c, -h], [w, -h + c],
      [w, h - c], [w - c, h], [-w + c, h], [-w, h - c]
    ];
    const ring = [];
    for (const pr of prof) ring.push(V.add(verts, sec.r * ct + pr[0] * tx, sec.r * st + pr[0] * ty, pr[1] + sec.zc));
    rings.push(ring);
  }
  for (let k = 0; k < rings.length - 1; k++) {
    for (let i = 0; i < 8; i++) {
      const i2 = (i + 1) % 8;
      const va = verts[rings[k][i]], vb = verts[rings[k][i2]];
      V.quad(verts, faces, rings[k][i], rings[k][i2], rings[k + 1][i2], rings[k + 1][i],
        (va[0] + vb[0]) / 2, (va[1] + vb[1]) / 2, (va[2] + vb[2]) / 2 - sections[k].zc);
    }
  }
  const cap = (ring, dirR) => {
    for (let i = 1; i < 7; i++) V.tri(verts, faces, ring[0], ring[i], ring[i + 1], dirR * ct, dirR * st, 0);
  };
  cap(rings[0], -1);
  cap(rings[rings.length - 1], 1);
}

/* ---------- 5. 纹理 ---------- */
function mulberry32(seed) {
  return function () {
    seed |= 0; seed = seed + 0x6D2B79F5 | 0;
    let t = Math.imul(seed ^ seed >>> 15, 1 | seed);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
}

function paintTexture(kind, size) {
  const c = document.createElement('canvas');
  c.width = size; c.height = size;
  const ctx = c.getContext('2d');
  const rnd = mulberry32(kind.seed);
  const base = kind.base;
  ctx.fillStyle = 'rgb(' + base[0] + ',' + base[1] + ',' + base[2] + ')';
  ctx.fillRect(0, 0, size, size);

  for (let i = 0; i < kind.blobs; i++) {
    const x = rnd() * size, y = rnd() * size, r = kind.blobSize * (0.4 + rnd());
    const g = ctx.createRadialGradient(x, y, 0, x, y, r);
    const amp = kind.blobAmp * (0.4 + rnd() * 0.8);
    g.addColorStop(0, rnd() > 0.5
      ? 'rgba(' + Math.min(255, base[0] + 26) + ',' + Math.min(255, base[1] + 28) + ',' + Math.min(255, base[2] + 30) + ',' + amp + ')'
      : 'rgba(' + (base[0] * 0.62 | 0) + ',' + (base[1] * 0.62 | 0) + ',' + (base[2] * 0.64 | 0) + ',' + amp + ')');
    g.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = g;
    ctx.beginPath(); ctx.arc(x, y, r, 0, TAU); ctx.fill();
  }

  ctx.lineWidth = 1;
  for (let i = 0; i < kind.streaks; i++) {
    const alpha = kind.streakAmp * (0.3 + rnd());
    ctx.strokeStyle = rnd() > 0.5 ? 'rgba(255,255,255,' + alpha + ')' : 'rgba(0,0,0,' + alpha * 0.9 + ')';
    const len = kind.streakLen * (0.3 + rnd());
    if (kind.dir === 'h') {
      const y = rnd() * size, x = rnd() * size;
      ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + len, y + (rnd() - 0.5) * 0.6); ctx.stroke();
    } else {
      const x = rnd() * size, y = rnd() * size;
      ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + (rnd() - 0.5) * 0.6, y + len); ctx.stroke();
    }
  }

  for (let i = 0; i < kind.sparks; i++) {
    const a = 0.05 + rnd() * 0.13;
    ctx.fillStyle = rnd() > 0.4 ? 'rgba(255,255,255,' + a + ')' : 'rgba(0,0,0,' + a + ')';
    ctx.fillRect(rnd() * size, rnd() * size, 1 + (rnd() > 0.86 ? 1 : 0), 1 + (rnd() > 0.9 ? 1 : 0));
  }

  for (let i = 0; i < (kind.scratches || 0); i++) {
    ctx.strokeStyle = 'rgba(255,255,255,' + (0.05 + rnd() * 0.06) + ')';
    ctx.lineWidth = 0.6 + rnd() * 0.8;
    const x = rnd() * size, y = rnd() * size, a = rnd() * Math.PI, len = 20 + rnd() * size * 0.7;
    ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + Math.cos(a) * len, y + Math.sin(a) * len); ctx.stroke();
  }
  return c;
}

const TEXDEF = [
  { key: 'steel',  name: 'gear_steel_machined', seed: 1207, base: [158, 165, 172], blobs: 26, blobSize: 170, blobAmp: 0.05, streaks: 6200, streakAmp: 0.026, streakLen: 240, sparks: 16000, scratches: 26, dir: 'h' },
  { key: 'iron',   name: 'gear_cast_iron',      seed: 4471, base: [96, 102, 108],  blobs: 52, blobSize: 130, blobAmp: 0.10, streaks: 1500, streakAmp: 0.035, streakLen: 60,  sparks: 22000, scratches: 8,  dir: 'v' },
  { key: 'brass',  name: 'gear_brass_accent',   seed: 9931, base: [186, 146, 84],  blobs: 30, blobSize: 90,  blobAmp: 0.09, streaks: 2600, streakAmp: 0.035, streakLen: 260, sparks: 7000,  scratches: 10, dir: 'h' },
  /* 齿面：渗碳淬火后磨齿 —— 亮、细密纵向磨纹 */
  { key: 'flank',  name: 'gear_steel_ground',   seed: 2711, base: [177, 183, 190], blobs: 14, blobSize: 150, blobAmp: 0.035, streaks: 5600, streakAmp: 0.014, streakLen: 74,  sparks: 8200,  scratches: 12, dir: 'v' },
  /* 齿根 / 过渡圆角：未磨削，比齿面暗一档，颗粒更粗 */
  { key: 'root',   name: 'gear_steel_tempered', seed: 6143, base: [101, 101, 102], blobs: 40, blobSize: 120, blobAmp: 0.06, streaks: 1800, streakAmp: 0.022, streakLen: 70, sparks: 18000, scratches: 4,  dir: 'h' }
];

const fs = require('fs');
const TEX_SIZE = 512;
const texDir = './textures'; // 相对路径：解析到脚本运行目录
try { fs.mkdirSync(texDir, { recursive: true }); } catch (e) {}
const texMap = {};
for (const def of TEXDEF) {
  try {
    const canvas = paintTexture(def, TEX_SIZE);
    const url = canvas.toDataURL('image/png');
    fs.writeFileSync(texDir + '/' + def.name + '.png', Buffer.from(url.split(',')[1], 'base64'));
    const tex = new Texture({ name: def.name, mode: 'bitmap' });
    tex.fromDataURL(url);
    tex.add();
    tex.uv_width = TEX_SIZE; tex.uv_height = TEX_SIZE;
    tex.internal = true; tex.saved = true;
    texMap[def.key] = tex.uuid;
  } catch (e) { report.errors.push('tex ' + def.name + ': ' + e.message); }
}

/* ---------- 6. 网格提交 ---------- */
function hash(s) {
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619); }
  return (h >>> 0) / 4294967296;
}

/* 顶点焊合：同位置 + 法线夹角 < 阈值 才合并，保证曲面平滑而棱线锐利 */
function weldMesh(data, creaseDeg) {
  const verts = data.verts, faces = data.faces;
  const cosT = Math.cos(creaseDeg * Math.PI / 180);
  const nrm = faces.map(f => {
    const a = verts[f[0]], b = verts[f[1]], c = verts[f[2]];
    const ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
    const vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
    let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    const l = Math.hypot(nx, ny, nz) || 1;
    return [nx / l, ny / l, nz / l];
  });
  const q = v => Math.round(v * 2000) / 2000;
  const posMap = new Map(), outVerts = [];
  const remap = faces.map(f => f.map(() => -1));
  faces.forEach((f, fi) => {
    const n = nrm[fi];
    f.forEach((vi, ci) => {
      const p = verts[vi];
      const key = q(p[0]) + '|' + q(p[1]) + '|' + q(p[2]);
      let cl = posMap.get(key);
      if (!cl) { cl = []; posMap.set(key, cl); }
      let hit = -1;
      for (let k = 0; k < cl.length; k++) {
        const cn = cl[k].n;
        if (cn[0] * n[0] + cn[1] * n[1] + cn[2] * n[2] > cosT) { hit = cl[k].idx; break; }
      }
      if (hit < 0) { hit = outVerts.length; outVerts.push(p); cl.push({ n: n, idx: hit }); }
      remap[fi][ci] = hit;
    });
  });
  return { verts: outVerts, faces: remap, faceTex: data.faceTex };
}

const CREASE_DEG = 36;

function commitMesh(name, group, data, tex, density) {
  data = weldMesh(data, CREASE_DEG);
  const isMap = tex && typeof tex === 'object';
  const pickTex = fi => (isMap
    ? (tex[(data.faceTex && data.faceTex[fi]) || 'body'] || tex.body)
    : tex);
  const m = new Mesh({ name });
  try { m.shading = 'smooth'; } catch (e) {}
  m.vertices = {}; m.faces = {};
  const verts = data.verts;
  verts.forEach((v, i) => { m.vertices['v' + i] = [rnd4(v[0]), rnd4(v[1]), rnd4(v[2])]; });

  const T = TEX_SIZE;
  data.faces.forEach((f, fi) => {
    const keys = f.map(k => 'v' + k);
    const pts = f.map(k => verts[k]);
    let area = 0;
    for (let i = 1; i < pts.length - 1; i++) {
      const a = pts[0], b = pts[i], c = pts[i + 1];
      const ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
      const vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
      area += Math.hypot(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx) / 2;
    }
    const e0 = [pts[1][0] - pts[0][0], pts[1][1] - pts[0][1], pts[1][2] - pts[0][2]];
    const L0 = Math.max(0.05, Math.hypot(e0[0], e0[1], e0[2]));
    const L1 = Math.max(0.04, area / L0);
    const sU = Math.min(T - 10, Math.max(6, L0 * density));
    const sV = Math.min(T - 10, Math.max(6, L1 * density));
    const ou = Math.min(T - sU, hash(name + fi + 'u') * (T - sU));
    const ov = Math.min(T - sV, hash(name + fi + 'v') * (T - sV));
    const corners = [[ou, ov], [ou + sU, ov], [ou + sU, ov + sV], [ou, ov + sV]];
    const uv = {};
    keys.forEach((k, i) => { uv[k] = corners[Math.min(i, 3)]; });
    const face = new MeshFace(m, { vertices: keys, texture: pickTex(fi), uv: uv });
    m.faces['f' + fi] = face;
  });

  m.addTo(group);
  try { m.init(); } catch (e) { report.errors.push('init ' + name + ': ' + e.message); }
  try { m.normals = m.calculateNormals(); } catch (e) { report.errors.push('normals ' + name + ': ' + e.message); }
  return m;
}

/* ---------- 7. 组装 ---------- */
const rootG = new Group({ name: 'gear_root', origin: [0, 0, 0] }); rootG.addTo(); rootG.init();
const gRim = new Group({ name: 'g_rim', origin: [0, 0, 0] }); gRim.addTo(rootG); gRim.init();
const gWeb = new Group({ name: 'g_web', origin: [0, 0, 0] }); gWeb.addTo(rootG); gWeb.init();
const gHub = new Group({ name: 'g_hub', origin: [0, 0, 0] }); gHub.addTo(rootG); gHub.init();
const gFix = new Group({ name: 'g_bolts', origin: [0, 0, 0] }); gFix.addTo(rootG); gFix.init();

/* 7.1 轮缘：淬硬齿圈 + 下沉腹板 */
const rimData = buildRing(outerLoop, innerLoopFrom(outerLoop, R_STEP), -ZH, ZH, C_OUT, C_IN,
  { body: 'steel', flank: 'flank', root: 'root', rb: RB });
const rim = commitMesh('rim_teeth', gRim, rimData, texMap, 19);
const webData = buildRing(circleLoop(R_STEP + 0.06, 180), circleLoop(R_RIM_IN, 180),
  -ZH_WEB, ZH_WEB, 0.30, 0.30, { body: 'iron' });
const rimWeb = commitMesh('rim_web', gRim, webData, texMap, 17);

/* 7.2 辐条 + 加强筋 */
const sv = [], sf = [];
for (let s = 0; s < 6; s++) {
  const th = s * TAU / 6;
  loftOctSections(sv, sf, th, [
    { r: 12.2, w: 4.35, h: 3.55, zc: 0, ch: 0.70 },
    { r: 19.5, w: 3.85, h: 3.20, zc: 0, ch: 0.62 },
    { r: 26.9, w: 3.25, h: 2.90, zc: 0, ch: 0.55 }
  ]);
  [1, -1].forEach(sgn => {
    loftOctSections(sv, sf, th, [
      { r: 13.6, w: 1.20, h: 0.34, zc: sgn * 3.42, ch: 0.13 },
      { r: 20.0, w: 1.05, h: 0.32, zc: sgn * 3.12, ch: 0.12 },
      { r: 26.0, w: 0.95, h: 0.30, zc: sgn * 2.88, ch: 0.11 }
    ]);
  });
}
const spokes = commitMesh('spokes_x6', gWeb, { verts: sv, faces: sf }, texMap.iron, 18);

/* 7.3 轮毂 */
const HZ = 9.2, CB = 6.9, CBZ = 7.4;
const hubProfile = [
  [R_HUB, -(HZ - 0.7)], [R_HUB, HZ - 0.7], [R_HUB - 0.7, HZ], [CB, HZ],
  [CB, CBZ], [R_BORE, 6.0], [R_BORE, -6.0], [CB, -CBZ], [CB, -HZ],
  [R_HUB - 0.7, -HZ], [R_HUB, -(HZ - 0.7)]
];
const hub = commitMesh('hub_stepped', gHub, buildLathe(hubProfile, 88, 0), texMap.iron, 17);

/* 7.4 螺栓 */
const bv = [], bf = [];
function addBolt(r, ang, R, h, zc, sgn) {
  sgn = sgn || 1;
  const px = r * Math.cos(ang), py = r * Math.sin(ang);
  const prof = [
    [0.14, 0], [R, 0], [R, h - 0.22], [R - 0.22, h],
    [R * 0.62, h], [R * 0.62, h - 0.55], [0.14, h - 0.55]
  ].map(p => [p[0], p[1] * sgn]);
  const rings = [];
  for (let s = 0; s < 6; s++) {
    const a = ang + Math.PI / 6 + s * TAU / 6, ca = Math.cos(a), sa = Math.sin(a), row = [];
    for (const pr of prof) row.push(V.add(bv, px + pr[0] * ca, py + pr[0] * sa, pr[1] + zc));
    rings.push(row);
  }
  for (let s = 0; s < 6; s++) {
    const s2 = (s + 1) % 6, am = ang + Math.PI / 6 + (s + 0.5) * TAU / 6;
    const ca = Math.cos(am), sa = Math.sin(am);
    for (let i = 0; i < prof.length; i++) {
      const i2 = (i + 1) % prof.length, p = prof[i], q = prof[i2];
      const dr = q[0] - p[0], dz = q[1] - p[1], l = Math.hypot(dr, dz) || 1;
      V.quad(bv, bf, rings[s][i], rings[s][i2], rings[s2][i2], rings[s2][i], (dz / l) * ca, (dz / l) * sa, -dr / l);
    }
  }
}
for (let s = 0; s < 6; s++) {
  addBolt(9.7, s * TAU / 6, 1.50, 1.40, HZ - 0.06, 1);
  addBolt(9.7, s * TAU / 6, 1.50, 1.40, -HZ + 0.06, -1);
}
for (let s = 0; s < 12; s++) {
  const a = s * TAU / 12 + TAU / 24;
  addBolt(ZH_BOLT_RIM, a, 0.82, 0.90, ZH_WEB - 0.06, 1);
  addBolt(ZH_BOLT_RIM, a, 0.82, 0.90, -ZH_WEB + 0.06, -1);
}
const bolts = commitMesh('bolts_hardware', gFix, { verts: bv, faces: bf }, texMap.brass, 26);

/* 7.5 端面钢印：单线矢量字模 → 凸起 0.13 的笔画实体 */
const GLYPH = {
  'M': { w: 0.62, s: [[[0, 0], [0, 1], [0.31, 0.34], [0.62, 1], [0.62, 0]]] },
  '3': { w: 0.62, s: [[[0, 0.86], [0.12, 1], [0.50, 1], [0.62, 0.86], [0.62, 0.68], [0.50, 0.53], [0.26, 0.53]],
                      [[0.50, 0.53], [0.62, 0.38], [0.62, 0.14], [0.50, 0], [0.12, 0], [0, 0.14]]] },
  'Z': { w: 0.62, s: [[[0, 1], [0.62, 1], [0, 0], [0.62, 0]]] },
  '2': { w: 0.62, s: [[[0, 0.84], [0.12, 1], [0.50, 1], [0.62, 0.84], [0.62, 0.66], [0, 0], [0.62, 0]]] },
  '4': { w: 0.62, s: [[[0.50, 0], [0.50, 1], [0, 0.30], [0.62, 0.30]]] },
  ' ': { w: 0.34, s: [] }
};

const stv = [], stf = [];
function stampText(text, opt) {
  const H = opt.H, Rt = opt.Rt, thc = opt.thc, dir = opt.dir || 1;
  const zBase = opt.zBase, zTop = opt.zTop, nz = zTop > zBase ? 1 : -1;
  const track = 0.30 * H, w = opt.w;
  const strokes = [];
  let pen = 0;
  for (const ch of text) {
    const g = GLYPH[ch] || GLYPH[' '];
    for (const st of g.s) strokes.push(st.map(p => [pen + p[0] * H, p[1] * H]));
    pen += (g.w * H) + track;
  }
  const W = pen - track;
  const to3 = (p, z) => {
    const x = -W / 2 + p[0], y = -H / 2 + p[1];
    const t = thc + dir * x / Rt, r = Rt + y;
    return [r * Math.cos(t), r * Math.sin(t), z];
  };
  let k = 0;
  for (const st of strokes) {
    for (let i = 0; i < st.length - 1; i++) {
      const p = st[i], q = st[i + 1];
      let dx = q[0] - p[0], dy = q[1] - p[1];
      const L = Math.hypot(dx, dy) || 1; dx /= L; dy /= L;
      const nx = -dy, ny = dx, ext = w * 0.5;
      const P = [p[0] - dx * ext, p[1] - dy * ext], Q = [q[0] + dx * ext, q[1] + dy * ext];
      const A = [P[0] + nx * w * 0.5, P[1] + ny * w * 0.5];
      const B = [P[0] - nx * w * 0.5, P[1] - ny * w * 0.5];
      const C = [Q[0] - nx * w * 0.5, Q[1] - ny * w * 0.5];
      const D = [Q[0] + nx * w * 0.5, Q[1] + ny * w * 0.5];
      const zt = zTop + (k % 5) * 0.004 * nz;
      const At = V.add(stv, ...to3(A, zt)), Bt = V.add(stv, ...to3(B, zt));
      const Ct = V.add(stv, ...to3(C, zt)), Dt = V.add(stv, ...to3(D, zt));
      const Ab = V.add(stv, ...to3(A, zBase)), Bb = V.add(stv, ...to3(B, zBase));
      const Cb = V.add(stv, ...to3(C, zBase)), Db = V.add(stv, ...to3(D, zBase));
      const tm = thc + dir * ((-W / 2 + (P[0] + Q[0]) * 0.5) / Rt);
      const ex = dir === 1 ? [-Math.sin(tm), Math.cos(tm)] : [Math.sin(tm), -Math.cos(tm)];
      const ey = [Math.cos(tm), Math.sin(tm)];
      const hint = (ux, uy) => [ux * ex[0] + uy * ey[0], ux * ex[1] + uy * ey[1], 0];
      const h1 = hint(-nx, -ny), h2 = hint(-dx, -dy), h3 = hint(nx, ny), h4 = hint(dx, dy);
      V.quad(stv, stf, At, Bt, Ct, Dt, 0, 0, nz);
      V.quad(stv, stf, Ab, Bb, Bt, At, h1[0], h1[1], 0);
      V.quad(stv, stf, Db, Cb, Ct, Dt, h3[0], h3[1], 0);
      V.quad(stv, stf, Bb, Cb, Ct, Bt, h2[0], h2[1], 0);
      V.quad(stv, stf, Ab, Db, Dt, At, h4[0], h4[1], 0);
      k++;
    }
  }
}
stampText('M3 Z24', { H: 1.74, Rt: 30.55, thc: Math.PI / 2, dir: -1, w: 0.28, zBase: ZH, zTop: ZH + 0.12 });
stampText('M3 Z24', { H: 1.74, Rt: 30.55, thc: Math.PI / 2, dir: 1, w: 0.28, zBase: -ZH, zTop: -ZH - 0.12 });
const stamp = commitMesh('rim_stamp', gRim, { verts: stv, faces: stf }, texMap.root, 30);

/* ---------- 8. 场景挂载 ---------- */
try { settings.pixel_grid.value = false; } catch (e) {}
try { settings.painting_grid.value = false; } catch (e) {}

const walk = (e) => {
  try {
    const pc = e.preview_controller;
    if (pc) { if (!e.mesh) pc.setup(e); else pc.updateAll(e); }
  } catch (err) { report.errors.push(e.name + ': ' + err.message); }
  (e.children || []).forEach(walk);
};
Outliner.root.forEach(walk);

const scene = three_grid.parent;
const attach = (e) => {
  const p3 = e.parent ? Project.nodes_3d[e.parent.uuid] : scene;
  if (e.mesh && p3 && e.mesh.parent !== p3) p3.add(e.mesh);
  (e.children || []).forEach(attach);
};
Outliner.root.forEach(attach);

const refresh = (e) => {
  try { if (e.preview_controller) e.preview_controller.updateAll(e); } catch (err) {}
  try {
    if (e.mesh) {
      if (e.mesh.vertex_points) e.mesh.vertex_points.visible = false;
      if (e.mesh.outline) e.mesh.outline.visible = false;
    }
  } catch (err) {}
  (e.children || []).forEach(refresh);
};
Outliner.root.forEach(refresh);

report.info.outerPoints = outerLoop.length;
report.info.counts = [rim, rimWeb, spokes, hub, bolts, stamp].map(m => ({
  n: m.name, v: Object.keys(m.vertices).length, f: Object.keys(m.faces).length
}));
report.info.tex = Texture.all.map(t => ({ n: t.name, w: t.width, uvw: t.uv_width }));
report.info.root = Outliner.root.map(e => ({ n: e.name, ch: (e.children || []).map(c => c.name) }));
try { Canvas.updateAll(); } catch (e) { report.errors.push('canvas: ' + e.message); }
return report;
})()
