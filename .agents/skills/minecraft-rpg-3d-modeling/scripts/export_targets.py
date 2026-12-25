#!/usr/bin/env python3
"""export_targets.py - fallback exporters when Blockbench itself is not available.

    python3 export_targets.py model.bbmodel --to java-item out/model.json     # datapack / Oraxen item model
    python3 export_targets.py model.bbmodel --to geo out/model.geo.json        # GeckoLib / Bedrock geometry (mods)

Supports both Blockbench 5.0 (top-level groups[] + UUID outliner) and 4.x nested outliner.
PREFER Blockbench's native export when you can run it. These are geometry-only fallbacks (no animations).
After export, ALWAYS load the result back into Blockbench / the game and compare with the source render:
side faces (east/west) and rotation signs are the usual breakage.
"""
import argparse, json, sys

EMISSIVE_KEYWORDS = ("glow", "core", "emissive", "eye")


def flat_elements(m):
    return [e for e in m.get("elements", []) if e.get("type", "cube") == "cube"]


def _is_emissive(name):
    low = (name or "").lower()
    return any(kw in low for kw in EMISSIVE_KEYWORDS)


def to_java_item(m, emissive_light=15):
    tw, th = m["resolution"]["width"], m["resolution"]["height"]
    out = {
        "texture_size": [tw, th],
        "textures": {"0": "REPLACE:namespace/path", "particle": "REPLACE:namespace/path"},
        "elements": [],
    }
    for e in flat_elements(m):
        el = {"name": e["name"], "from": e["from"], "to": e["to"], "faces": {}}
        if emissive_light and _is_emissive(e.get("name", "")):
            el["light_emission"] = int(emissive_light)
        r = e.get("rotation", [0, 0, 0])
        nz = [(i, v) for i, v in enumerate(r) if abs(v) > 1e-6]
        if len(nz) > 1:
            sys.exit(f"{e['name']}: multi-axis rotation not valid for Java item model - split into child bones/elements")
        if nz:
            i, v = nz[0]
            el["rotation"] = {"angle": v, "axis": "xyz"[i], "origin": e["origin"]}
        for f, fd in e.get("faces", {}).items():
            if fd is None or fd.get("texture") is None:
                continue
            u = fd["uv"]
            el["faces"][f] = {
                "uv": [
                    round(u[0] * 16 / tw, 4),
                    round(u[1] * 16 / th, 4),
                    round(u[2] * 16 / tw, 4),
                    round(u[3] * 16 / th, 4),
                ],
                "texture": "#0",
            }
        if el["faces"]:
            out["elements"].append(el)
    return out


def to_geo(m):
    ident = m.get("model_identifier") or m.get("name") or "model"
    elem_by_uuid = {e["uuid"]: e for e in flat_elements(m) if "uuid" in e}

    # Blockbench 5.0 stores bone definitions in top-level groups[] and outliner nodes may only hold uuid + children
    group_defs = {}
    for g in m.get("groups", []):
        if isinstance(g, dict) and "uuid" in g:
            group_defs[g["uuid"]] = g

    bones = []
    used_names = set()

    def walk(nodes, parent=None):
        for node in nodes:
            if not isinstance(node, dict):
                continue
            uid = node.get("uuid")
            gdef = group_defs.get(uid, {})
            name = node.get("name") or gdef.get("name") or f"bone_{len(bones)}"
            if name in used_names:
                name = f"{name}_{len(bones)}"
            used_names.add(name)

            origin = gdef.get("origin", node.get("origin", [0, 0, 0]))
            ox, oy, oz = (float(origin[0]), float(origin[1]), float(origin[2]))
            rot = gdef.get("rotation", node.get("rotation", [0, 0, 0]))
            r = (float(rot[0]), float(rot[1]), float(rot[2]))

            b = {"name": name, "pivot": [-ox, oy, oz], "cubes": []}
            if parent:
                b["parent"] = parent
            if any(abs(v) > 1e-6 for v in r):
                b["rotation"] = [-r[0], -r[1], r[2]]

            child_ids = [c for c in node.get("children", []) if isinstance(c, str)]
            for cid in child_ids:
                e = elem_by_uuid.get(cid)
                if not e:
                    continue
                sz = [e["to"][i] - e["from"][i] for i in range(3)]
                uv_map = {}
                for f, fd in e.get("faces", {}).items():
                    if fd is None or fd.get("texture") is None:
                        continue
                    uv = fd["uv"]
                    uv_map[f] = {"uv": uv[:2], "uv_size": [uv[2] - uv[0], uv[3] - uv[1]]}
                if not uv_map:
                    continue
                cu = {
                    "origin": [-e["to"][0], e["from"][1], e["from"][2]],
                    "size": sz,
                    "uv": uv_map,
                }
                er = e.get("rotation", [0, 0, 0])
                if any(abs(v) > 1e-6 for v in er):
                    eo = e.get("origin", [0, 0, 0])
                    cu["pivot"] = [-eo[0], eo[1], eo[2]]
                    cu["rotation"] = [-er[0], -er[1], er[2]]
                b["cubes"].append(cu)
            bones.append(b)
            walk([c for c in node.get("children", []) if isinstance(c, dict)], name)

    walk(m.get("outliner", []))

    # Include any ungrouped elements under a root bone so nothing is silently dropped
    assigned = {c for b_node in _iter_children_str(m.get("outliner", [])) for c in [b_node]}
    loose = [e for e in flat_elements(m) if e.get("uuid") not in assigned]
    if loose:
        root_b = {"name": "root_loose", "pivot": [0, 0, 0], "cubes": []}
        for e in loose:
            sz = [e["to"][i] - e["from"][i] for i in range(3)]
            uv_map = {
                f: {"uv": fd["uv"][:2], "uv_size": [fd["uv"][2] - fd["uv"][0], fd["uv"][3] - fd["uv"][1]]}
                for f, fd in e.get("faces", {}).items()
                if fd is not None and fd.get("texture") is not None
            }
            if uv_map:
                root_b["cubes"].append({"origin": [-e["to"][0], e["from"][1], e["from"][2]], "size": sz, "uv": uv_map})
        if root_b["cubes"]:
            bones.append(root_b)

    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.{ident}",
                "texture_width": m["resolution"]["width"],
                "texture_height": m["resolution"]["height"],
            },
            "bones": bones,
        }],
    }


def _iter_children_str(nodes):
    for n in nodes:
        if isinstance(n, str):
            yield n
        elif isinstance(n, dict):
            yield from _iter_children_str(n.get("children", []))


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("file")
    ap.add_argument("--to", required=True, choices=["java-item", "geo"])
    ap.add_argument("--no-emissive", action="store_true")
    ap.add_argument("out")
    a = ap.parse_args()
    m = json.load(open(a.file, encoding="utf-8"))
    res = to_java_item(m, emissive_light=0 if a.no_emissive else 15) if a.to == "java-item" else to_geo(m)
    import os
    os.makedirs(os.path.dirname(a.out) or ".", exist_ok=True)
    json.dump(res, open(a.out, "w", encoding="utf-8"), indent=1)
    print("wrote", a.out)
