"""Emit the element plan (groups + cubes) for burger_v2 as JSON for place_cube calls."""
import json, math

UV = [0, 0, 32, 32]
FACES = [{"face": f, "uv": UV} for f in ("north", "south", "east", "west", "up", "down")]


def cube(name, frm, to, origin=None, rot=None):
    e = {"name": name, "from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to]}
    e["origin"] = [round(v, 3) for v in (origin if origin else [(frm[i] + to[i]) / 2 for i in range(3)])]
    if rot:
        e["rotation"] = [round(v, 3) for v in rot]
    e["faces"] = FACES
    return e


plan = {}

# ---- heel -------------------------------------------------------------
plan["bun_heel"] = {
    "origin": [0, 0, 0],
    "cubes": [cube("heel", (-7, 0, -7), (7, 4, 7))],
}

# ---- patty ------------------------------------------------------------
plan["patty"] = {
    "origin": [0, 4, 0],
    "cubes": [cube("patty", (-7.6, 4.15, -7.6), (7.6, 6.55, 7.6))],
}

# ---- cheese: slice + 4 folds drooping over the patty rim --------------
cheese_tabs = [
    ("cheese_fold_n", (-5.4, 6.45, -7.9), (5.4, 7.25, -6.6), (0, 6.85, -6.6), (-20, 0, 0)),
    ("cheese_fold_s", (-5.4, 6.45, 6.6), (5.4, 7.25, 7.9), (0, 6.85, 6.6), (20, 0, 0)),
    ("cheese_fold_e", (6.6, 6.45, -5.4), (7.9, 7.25, 5.4), (6.6, 6.85, 0), (0, 0, -20)),
    ("cheese_fold_w", (-7.9, 6.45, -5.4), (-6.6, 7.25, 5.4), (-6.6, 6.85, 0), (0, 0, 20)),
]
plan["cheese"] = {
    "origin": [0, 6.5, 0],
    "cubes": [cube("cheese_slice", (-6.9, 6.45, -6.9), (6.9, 7.25, 6.9))]
             + [cube(n, f, t, o, r) for n, f, t, o, r in cheese_tabs],
}

# ---- tomato -----------------------------------------------------------
plan["tomato"] = {
    "origin": [0, 7.2, 0],
    "cubes": [cube("tomato_slice", (-6.4, 7.25, -6.4), (6.4, 8.45, 6.4))],
}

# ---- lettuce: core + 12-leaf frill -----------------------------------
leaves = []
for i in range(12):
    ang = i * 30 + (i % 3 - 1) * 4            # 30deg spacing with jitter
    r = 6.85 if i % 2 == 0 else 6.45
    yb = 8.40 + (0.0 if i % 3 else 0.22)
    th = 0.72
    hl, hd = 2.02, 1.18                        # tangential half-length, radial half-depth
    cx, cz = r * math.cos(math.radians(ang)), r * math.sin(math.radians(ang))
    cy = yb + th / 2
    frm = (cx - hl, cy - th / 2, cz - hd)
    to = (cx + hl, cy + th / 2, cz + hd)
    leaves.append(cube("leaf_%02d" % (i + 1), frm, to, (cx, cy, cz),
                       (0, -(ang + 90) % 360, 0)))
plan["lettuce"] = {
    "origin": [0, 8.4, 0],
    "cubes": [cube("lettuce_core", (-7.0, 8.40, -7.0), (7.0, 9.35, 7.0))] + leaves,
}

# ---- crown: 5-step dome ----------------------------------------------
plan["bun_crown"] = {
    "origin": [0, 9.3, 0],
    "cubes": [
        cube("crown_brim", (-7.4, 9.30, -7.4), (7.4, 11.35, 7.4)),
        cube("crown_step2", (-6.9, 11.35, -6.9), (6.9, 12.85, 6.9)),
        cube("crown_step3", (-6.0, 12.85, -6.0), (6.0, 14.05, 6.0)),
        cube("crown_step4", (-4.7, 14.05, -4.7), (4.7, 15.05, 4.7)),
        cube("crown_top", (-3.1, 15.05, -3.1), (3.1, 15.75, 3.1)),
    ],
}

# ---- sesame: 11 seeds, spread over the crown steps --------------------
seeds = [
    (0.0, 0.0, 15.75, 10), (-1.9, 0.6, 15.75, -28), (1.6, -1.5, 15.75, 42),
    (3.8, 0.4, 15.05, 8), (-3.6, -1.2, 15.05, -20), (0.5, 3.9, 15.05, 58),
    (-1.4, -3.8, 15.05, 33), (5.1, 1.4, 14.05, -38), (-5.2, 1.9, 14.05, 16),
    (1.2, -5.3, 14.05, -6), (-2.6, 5.0, 14.05, 62),
]
seed_cubes = []
for i, (x, z, y, yaw) in enumerate(seeds):
    cx, cz, cy = x, z, y + 0.19
    seed_cubes.append(cube("sesame_%02d" % (i + 1),
                           (cx - 0.52, cy - 0.19, cz - 0.34),
                           (cx + 0.52, cy + 0.19, cz + 0.34),
                           (cx, cy, cz), (0, yaw, 0)))
plan["sesame"] = {"origin": [0, 15.0, 0], "cubes": seed_cubes}

if __name__ == "__main__":
    for k, v in plan.items():
        print("== %s (origin %s) %d cubes" % (k, v["origin"], len(v["cubes"])))
    with open("plan.json", "w", encoding="utf-8") as f:
        json.dump(plan, f, ensure_ascii=False, separators=(",", ":"))
    total = sum(len(v["cubes"]) for v in plan.values())
    print("total cubes:", total, "groups:", len(plan))
