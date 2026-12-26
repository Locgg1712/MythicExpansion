"""burger_v2 geometry + textures. Sections are tuned from render passes."""
import json, math, os, zlib, struct

OUT = os.path.dirname(os.path.abspath(__file__))

# ---------------------------------------------------------------- stack layout
HEEL = [(0.00, 6.85), (0.35, 7.20), (0.90, 7.28), (2.30, 7.26), (2.80, 7.14)]
PATTY = [(2.75, 7.46), (2.95, 7.82), (4.35, 7.82), (4.60, 7.64)]
CHEESE = [(4.55, 7.35), (4.61, 7.95), (5.45, 7.95), (5.51, 7.75)]
TOMATO = [(5.45, 7.28), (5.62, 7.55), (6.62, 7.52), (6.80, 7.32)]
LETTUCE = [(6.74, 7.22), (6.94, 7.42), (7.52, 7.38), (7.70, 7.24)]
CROWN = [(7.66, 7.10), (7.76, 7.36), (8.14, 7.46), (8.86, 7.42), (9.62, 7.21),
         (10.36, 6.83), (11.02, 6.18), (11.46, 5.24), (11.73, 3.90), (11.90, 2.42), (12.00, 1.35)]

LEAF_Y = 6.76
LEAF_R = 6.98
LEAF_HL, LEAF_HD, LEAF_TH = 1.95, 0.95, 0.60
N_LEAF = 12


def h2(x, y, s=0):
    n = (x * 374761393 + y * 668265263 + s * 2246822519) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFFFFFF


def rnd(x, y, s=0):
    return h2(x, y, s) / float(0xFFFFFF)


def write_png(path, w, h, px):
    raw = b''.join(b'\x00' + b''.join(bytes(p) for p in row) for row in px)

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xFFFFFFFF)

    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n'
                           + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def quant(v, pal, th):
    for i, t in enumerate(th):
        if v < t:
            return pal[i]
    return pal[-1]


def C(c):
    return (c[0], c[1], c[2], 255)


# ---------------------------------------------------------------- textures
def tex_bun(w, h):
    pal = [(0x8A, 0x4D, 0x16), (0xA8, 0x63, 0x1E), (0xC2, 0x76, 0x28), (0xD9, 0x94, 0x43), (0xEC, 0xBB, 0x78)]
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            v = rnd(x // 3, y // 2, 21) * 0.80 + rnd(x, y, 22) * 0.20
            row.append(C(quant(v, pal, [0.14, 0.36, 0.68, 0.90])))
        px.append(row)
    for i in range(w // 9):
        x = int(rnd(i, 3, 23) * (w - 3))
        y = int(rnd(i, 5, 24) * h)
        for k in range(2):
            px[y][x + k] = C(pal[4])
    for x in range(w):
        if rnd(x, 9, 25) > 0.30:
            px[h - 1][x] = C(pal[0])
    return px


def tex_patty(w, h):
    pal = [(0x46, 0x22, 0x14), (0x5A, 0x2D, 0x18), (0x70, 0x39, 0x1F), (0x88, 0x48, 0x27), (0x9E, 0x5A, 0x32)]
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            v = rnd(x // 3, y // 2, 31) * 0.86 + rnd(x, y, 32) * 0.14
            row.append(C(quant(v, pal, [0.20, 0.44, 0.72, 0.90])))
        px.append(row)
    for x in range(w):
        if rnd(x // 3, 1, 33) > 0.32:
            px[1][x] = C(pal[0])
        if rnd(x // 4, 2, 34) > 0.58:
            px[h - 2][x] = C(pal[0])
    for i in range(w // 9):
        px[int(rnd(i, 11, 35) * h)][int(rnd(i, 7, 36) * w)] = C(pal[4])
    return px


def tex_tomato(w, h):
    pal = [(0x8C, 0x21, 0x21), (0xA6, 0x2B, 0x28), (0xBE, 0x37, 0x2F), (0xD2, 0x4B, 0x3C), (0xE6, 0x74, 0x5C)]
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            v = rnd(x // 3, y // 2, 41) * 0.78 + rnd(x, y, 42) * 0.22
            row.append(C(quant(v, pal, [0.16, 0.40, 0.70, 0.90])))
        px.append(row)
    for x in range(w):
        px[0][x] = C(pal[0])
        px[h - 1][x] = C(pal[0])
    return px


def tex_lettuce(w, h):
    pal = [(0x36, 0x64, 0x25), (0x46, 0x83, 0x30), (0x58, 0x9D, 0x3B), (0x6F, 0xB2, 0x49), (0x8A, 0xC8, 0x60)]
    px = []
    for y in range(h):
        row = []
        for x in range(w):
            v = rnd(x // 2, y // 2, 51) * 0.70 + rnd(x, y, 52) * 0.30
            row.append(C(quant(v, pal, [0.16, 0.42, 0.72, 0.92])))
        px.append(row)
    for i in range(w // 10):
        x = int(rnd(i, 2, 53) * (w - 3))
        y = int(rnd(i, 6, 54) * h)
        for k in range(2):
            px[y][x + k] = C((0xB4, 0xDC, 0x86))
    return px


def tex_cheese(w, h):
    pal = [(0xDE, 0x9D, 0x1D), (0xEB, 0xA9, 0x25), (0xF5, 0xB7, 0x34)]
    px = [[C(quant(rnd(x // 7, y // 6, 61) * 0.82 + rnd(x // 3, y // 3, 62) * 0.18, pal, [0.30, 0.70]))
           for x in range(w)] for y in range(h)]
    for i in range(w // 7):
        x, y = int(rnd(i, 3, 63) * (w - 2)), int(rnd(i, 5, 64) * h)
        px[y][x] = C((0xFF, 0xD8, 0x7A))
        px[y][min(x + 1, w - 1)] = C((0xFF, 0xD8, 0x7A))
    for i in range(w // 12):
        x, y = int(rnd(i, 7, 65) * (w - 1)), int(rnd(i, 9, 66) * h)
        px[y][x] = C((0xC3, 0x85, 0x15))
    return px


def tex_sesame(s=32):
    pal = [(0xCB, 0xB0, 0x7A), (0xDD, 0xC6, 0x95), (0xEC, 0xD9, 0xA9), (0xF8, 0xEC, 0xCB)]
    return [[C(quant(0.52 + (rnd(x // 9, y // 9, 71) - 0.5) * 0.36 + (rnd(x, y, 72) - 0.5) * 0.10,
                    pal, [0.26, 0.56, 0.84])) for x in range(s)] for y in range(s)]


# ---------------------------------------------------------------- lathe mesh
def build_lathe(name, profile, segs, wobble=0.0, wob_seed=0, cap_region=(20.0, 2.0, 2.0, 12.0),
                v_top=16.0, v_bottom=0.0, cap_top=True, cap_bottom=True):
    y0, y1 = profile[0][0], profile[-1][0]
    verts, faces, uvs, rings = [], [], [], []
    for (y, r) in profile:
        idx = []
        for j in range(segs):
            a = 2 * math.pi * j / segs
            rr = r * (1 + wobble * (rnd(j, int(y * 100), wob_seed) - 0.5) * 2)
            idx.append(len(verts))
            verts.append([round(rr * math.cos(a), 4), round(y, 4), round(rr * math.sin(a), 4)])
        rings.append(idx)

    def v_of(y):
        return v_bottom + (y - y0) / (y1 - y0) * (v_top - v_bottom)

    for i in range(len(profile) - 1):
        for j in range(segs):
            j2 = (j + 1) % segs
            A, D = rings[i][j], rings[i + 1][j]
            Cv, B = rings[i + 1][j2], rings[i][j2]
            faces.append([A, D, Cv, B])
            uvs.append({A: [j / segs * 16.0, round(v_of(profile[i][0]), 4)],
                        D: [j / segs * 16.0, round(v_of(profile[i + 1][0]), 4)],
                        Cv: [j2 / segs * 16.0, round(v_of(profile[i + 1][0]), 4)],
                        B: [j2 / segs * 16.0, round(v_of(profile[i][0]), 4)]})

    dia = max(max(abs(v[0]) for v in verts), max(abs(v[2]) for v in verts)) * 2

    def cap(ring, y, up):
        cx = sum(verts[i][0] for i in ring) / len(ring)
        cz = sum(verts[i][2] for i in ring) / len(ring)
        c = len(verts)
        verts.append([round(cx, 4), round(y, 4), round(cz, 4)])
        u0, v0, wu, wv = cap_region
        sx, sz = wu / max(dia, 0.001), wv / max(dia, 0.001)

        def uv(i):
            return [u0 + wu / 2 + (verts[i][0] - cx) * sx, v0 + wv / 2 + (verts[i][2] - cz) * sz]

        for j in range(segs):
            j2 = (j + 1) % segs
            f = [c, ring[j2], ring[j]] if up else [c, ring[j], ring[j2]]
            faces.append(f)
            uvs.append({k: uv(k) for k in f})

    if cap_bottom:
        cap(rings[0], y0, False)
    if cap_top:
        cap(rings[-1], y1, True)
    return {'name': name, 'verts': verts, 'faces': faces, 'uvs': uvs}


def densify(profile, n):
    y0, y1 = profile[0][0], profile[-1][0]
    out = []
    for k in range(n):
        y = y0 + (y1 - y0) * k / (n - 1)
        for i in range(len(profile) - 1):
            a, b = profile[i], profile[i + 1]
            if a[0] <= y <= b[0]:
                t = (y - a[0]) / max(b[0] - a[0], 1e-9)
                out.append((y, a[1] + (b[1] - a[1]) * t))
                break
    return out


def crown_y(d):
    for i in range(len(CROWN) - 1):
        y1, r1 = CROWN[i]
        y2, r2 = CROWN[i + 1]
        if r1 >= d >= r2:
            return y1 + (y2 - y1) * ((r1 - d) / max(r1 - r2, 1e-6))
    return CROWN[-1][0]


MESHES = [
    build_lathe('bun_heel_mesh', HEEL, 20, cap_region=(20.0, 2.0, 2.0, 12.0), v_top=5.8, v_bottom=0.0),
    build_lathe('patty_mesh', PATTY, 16, wobble=0.022, wob_seed=7, cap_region=(40.0, 2.0, 2.0, 12.0),
                v_top=3.8, v_bottom=0.0),
    build_lathe('tomato_mesh', TOMATO, 16, cap_region=(60.0, 2.0, 2.0, 12.0), v_top=2.8, v_bottom=0.0),
    build_lathe('lettuce_mesh', LETTUCE, 16, wobble=0.030, wob_seed=13, cap_region=(80.0, 2.0, 2.0, 12.0),
                v_top=2.0, v_bottom=0.0),
    build_lathe('bun_crown_mesh', densify(CROWN, 22), 22, cap_region=(30.0, 2.0, 1.0, 6.0), v_top=9.0, v_bottom=0.0),
    build_lathe('cheese_mesh', CHEESE, 8, cap_region=(20.0, 2.0, 2.0, 12.0), v_top=2.0, v_bottom=0.0),
]


# ---------------------------------------------------------------- cubes
def face_set(side_v, top_v=(0, 0, 16, 16)):
    return [{"face": f, "uv": [0, 0, 16, side_v]} for f in ("north", "south", "east", "west")] + \
           [{"face": f, "uv": list(top_v)} for f in ("up", "down")]


def clean(name, frm, to, origin, rot=None):
    d = {"name": name, "from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to],
         "origin": [round(v, 3) for v in origin]}
    if rot:
        d["rotation"] = list(rot)
    return d


TABS = []

LEAVES = []
for i in range(N_LEAF):
    ang = i * (360.0 / N_LEAF) + (i % 3 - 1) * 5
    r = LEAF_R if i % 2 == 0 else LEAF_R - 0.30
    yb = LEAF_Y + (0.0, 0.13, 0.05)[i % 3]
    cx, cz = r * math.cos(math.radians(ang)), r * math.sin(math.radians(ang))
    cy = yb + LEAF_TH / 2
    LEAVES.append(clean("leaf_%02d" % (i + 1),
                        (cx - LEAF_HL, cy - LEAF_TH / 2, cz - LEAF_HD),
                        (cx + LEAF_HL, cy + LEAF_TH / 2, cz + LEAF_HD),
                        (cx, cy, cz), (0, -(ang + 90) % 360, 0)))

SEEDS = [(0.00, 0, 12), (1.15, 55, -30), (1.05, 210, 40), (1.95, 130, 8),
         (2.05, 300, -18), (2.55, 20, 55), (2.65, 170, -44), (2.85, 250, 25)]
SESAME = []
for i, (d, ang, yaw) in enumerate(SEEDS):
    cx, cz = d * math.cos(math.radians(ang)), d * math.sin(math.radians(ang))
    cy = crown_y(d) + 0.10
    SESAME.append(clean("sesame_%02d" % (i + 1), (cx - 0.44, cy - 0.17, cz - 0.30),
                        (cx + 0.44, cy + 0.17, cz + 0.30), (cx, cy, cz), (0, yaw, 0)))

if __name__ == '__main__':
    td = os.path.join(OUT, 'textures')
    os.makedirs(td, exist_ok=True)
    write_png(os.path.join(td, 'bun.png'), 96, 16, tex_bun(96, 16))
    write_png(os.path.join(td, 'patty.png'), 96, 16, tex_patty(96, 16))
    write_png(os.path.join(td, 'tomato.png'), 96, 16, tex_tomato(96, 16))
    write_png(os.path.join(td, 'lettuce.png'), 96, 16, tex_lettuce(96, 16))
    write_png(os.path.join(td, 'cheese.png'), 96, 16, tex_cheese(96, 16))
    write_png(os.path.join(td, 'sesame.png'), 32, 32, tex_sesame(32))
    plan = {
        'meshes': [{'name': m['name'], 'position': [0, 0, 0], 'vertices': m['verts'], 'faces': m['faces']}
                   for m in MESHES],
        'uvs': [{'name': m['name'], 'uv': m['uvs']} for m in MESHES],
        'cubes': {
            'cheese': {'group': 'cheese', 'texture': 'cheese', 'faces': [], 'elements': TABS},
            'leaves': {'group': 'lettuce', 'texture': 'lettuce',
                       'faces': [{"face": f, "uv": [2, 2, 10, 3.6]} for f in ("north", "south", "east", "west")]
                                + [{"face": f, "uv": [2, 2, 10, 7]} for f in ("up", "down")],
                       'elements': LEAVES},
            'sesame': {'group': 'sesame', 'texture': 'sesame',
                       'faces': [{"face": f, "uv": [4, 4, 6, 4.8]} for f in ("north", "south", "east", "west")]
                                + [{"face": f, "uv": [4, 4, 8, 6]} for f in ("up", "down")],
                       'elements': SESAME},
        },
    }
    with open(os.path.join(OUT, 'plan.json'), 'w', encoding='utf-8') as f:
        json.dump(plan, f, separators=(',', ':'))
    for m in MESHES:
        print(m['name'], len(m['verts']), 'v', len(m['faces']), 'f')
    print('cubes', len(TABS) + len(LEAVES) + len(SESAME), '| height', CROWN[-1][0])
