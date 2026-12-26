"""Generate 32x32 pixel-art textures for burger_v2 (MC-style, palette-disciplined)."""
import zlib, struct, os, math

OUT = os.path.dirname(os.path.abspath(__file__))

def h2(x, y, seed=0):
    n = (x * 374761393 + y * 668265263 + seed * 1442695040888963407) & 0xFFFFFFFF
    n = (n ^ (n >> 13)) * 1274126177 & 0xFFFFFFFF
    n = n ^ (n >> 16)
    return (n & 0xFFFFFF) / float(0xFFFFFF)

def write_png(path, w, h, px):
    raw = b''
    for y in range(h):
        raw += b'\x00' + b''.join(bytes(p) for p in px[y])
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xFFFFFFFF)
    ihdr = struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0)
    data = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', ihdr)
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))
    open(path, 'wb').write(data)

def quant(v, pal, th):
    for i, t in enumerate(th):
        if v < t:
            return pal[i]
    return pal[-1]

# ---------------- bun ----------------
def tex_bun(S=32):
    pal = [(0x8C,0x4F,0x17),(0xA9,0x64,0x1F),(0xC8,0x7B,0x2A),(0xDF,0x9A,0x47),(0xEF,0xC0,0x7E)]
    th = [0.10, 0.30, 0.66, 0.90]
    px = []
    for y in range(S):
        row = []
        for x in range(S):
            coarse = h2(x // 3, y // 3, 7)
            fine = h2(x, y, 11)
            v = coarse * 0.82 + fine * 0.18
            if h2(x // 5, y // 5, 21) > 0.93: v -= 0.16      # sparse dark crust pits
            c = quant(v, pal, th)
            row.append((c[0], c[1], c[2], 255))
        px.append(row)
    # a few deliberate shell highlights (crust sheen), placed off-grid
    for (x, y) in [(4, 6), (19, 3), (12, 21), (27, 15), (8, 27)]:
        px[y][x] = (0xF7, 0xD3, 0x9C, 255)
    return px

# ---------------- patty ----------------
def tex_patty(S=32):
    pal = [(0x5A,0x2D,0x18),(0x6C,0x38,0x1E),(0x82,0x44,0x25),(0x97,0x54,0x2E)]
    th = [0.34, 0.66, 0.88]
    px = []
    for y in range(S):
        row = []
        for x in range(S):
            coarse = h2(x // 3, y // 3, 31)
            fine = h2(x, y, 37)
            v = coarse * 0.88 + fine * 0.12
            c = quant(v, pal, th)
            row.append((c[0], c[1], c[2], 255))
        px.append(row)
    # char clusters: sparse, clustered, so the base brown still reads as meat
    for y in range(S):
        for x in range(S):
            if h2(x // 2, y // 2, 41) > 0.90:
                px[y][x] = (0x33, 0x1A, 0x10, 255)
    # grill bars: interrupted 2px bands, dark but leaving visible gaps
    for (y0) in (6, 16, 26):
        for x in range(S):
            if h2(x // 4, y0, 51) > 0.28:
                for dy in (0, 1):
                    px[y0 + dy][x] = (0x2B, 0x15, 0x0E, 255)
    # fat glints
    for (x, y) in [(7, 12), (22, 20), (14, 30), (28, 9), (3, 22)]:
        px[y][x] = (0xA5, 0x60, 0x38, 255)
    return px

# ---------------- cheese ----------------
def tex_cheese(S=32):
    pal = [(0xDD,0x9C,0x1C),(0xEA,0xA8,0x24),(0xF4,0xB6,0x33)]
    th = [0.30, 0.70]
    px = []
    for y in range(S):
        row = []
        for x in range(S):
            v = h2(x // 8, y // 8, 71) * 0.80 + h2(x // 3, y // 3, 73) * 0.20
            c = quant(v, pal, th)
            row.append((c[0], c[1], c[2], 255))
        px.append(row)
    # specular glints: semi-gloss, clustered (reads as melted fat sheen)
    for (x, y) in [(7, 8), (8, 8), (7, 9), (22, 20), (23, 20), (14, 27)]:
        px[y][x] = (0xFF, 0xD8, 0x7A, 255)
    # fold shadows: short, only near the edges where cheese creases
    for (x, y, ln) in [(28, 6, 3), (3, 27, 3), (17, 2, 2), (9, 24, 2)]:
        for i in range(ln):
            if x + i < S:
                px[y + i % 2][x + i] = (0xC2, 0x84, 0x14, 255)
    return px

# ---------------- lettuce ----------------
def tex_lettuce(S=32):
    pal = [(0x3C,0x6E,0x28),(0x4E,0x8F,0x35),(0x5F,0xA3,0x3F),(0x7C,0xBB,0x50),(0xA5,0xD9,0x7A)]
    th = [0.12, 0.34, 0.68, 0.90]
    px = []
    for y in range(S):
        row = []
        for x in range(S):
            coarse = h2(x // 4, y // 3, 91)
            fine = h2(x, y, 97)
            v = coarse * 0.78 + fine * 0.22
            c = quant(v, pal, th)
            row.append((c[0], c[1], c[2], 255))
        px.append(row)
    # pale rib tips: sparse, clustered in short runs (leaf structure, no long directional lines)
    for (x, y, ln) in [(9, 4, 3), (23, 12, 2), (4, 20, 3), (17, 27, 2), (28, 30, 2)]:
        for i in range(ln):
            if x + i < S:
                px[y][x + i] = (0xC6, 0xE8, 0x9B, 255)
    return px

# ---------------- tomato ----------------
def tex_tomato(S=32):
    skin = (0x93, 0x23, 0x23)
    pal = [(0xB4, 0x30, 0x2C), (0xC9, 0x3B, 0x33), (0xDE, 0x5A, 0x48)]
    px = []
    c0 = (S - 1) / 2.0
    for y in range(S):
        row = []
        for x in range(S):
            d = math.hypot((x - c0) / c0, (y - c0) / c0)
            n = (h2(x // 2, y // 2, 101) - 0.5) * 0.10
            if d > 0.86 + n:
                c = skin
            elif d > 0.50 + n:
                c = pal[0] if h2(x // 2, y // 3, 103) < 0.55 else pal[1]
            elif d > 0.22 + n:
                c = pal[1] if h2(x // 2, y // 3, 107) < 0.55 else pal[2]
            else:
                c = pal[2]
            row.append((c[0], c[1], c[2], 255))
        px.append(row)
    # locules / seeds: small pale clusters, deliberately off-center
    for (x, y) in [(11, 13), (12, 13), (13, 14), (19, 18), (20, 18), (16, 21), (10, 19)]:
        px[y][x] = (0xF2, 0xB8, 0xA4, 255)
    return px

# ---------------- sesame ----------------
def tex_sesame(S=32):
    pal = [(0xCB, 0xB0, 0x7A),(0xDD, 0xC6, 0x95),(0xEC, 0xD9, 0xA9),(0xF8, 0xEC, 0xCB)]
    th = [0.26, 0.56, 0.84]
    px = []
    for y in range(S):
        row = []
        for x in range(S):
            v = 0.52 + (h2(x // 9, y // 9, 111) - 0.5) * 0.34 + (h2(x, y, 113) - 0.5) * 0.10
            c = quant(v, pal, th)
            row.append((c[0], c[1], c[2], 255))
        px.append(row)
    return px

SPECS = {'bun': tex_bun, 'patty': tex_patty, 'cheese': tex_cheese,
         'lettuce': tex_lettuce, 'tomato': tex_tomato, 'sesame': tex_sesame}

if __name__ == '__main__':
    d = os.path.join(OUT, 'textures')
    os.makedirs(d, exist_ok=True)
    for name, fn in SPECS.items():
        px = fn(32)
        p = os.path.join(d, name + '.png')
        write_png(p, 32, 32, px)
        cols = {}
        for row in px:
            for c in row:
                cols[c] = cols.get(c, 0) + 1
        print(name, '->', p, 'colors=', len(cols), sorted(cols.values(), reverse=True))
