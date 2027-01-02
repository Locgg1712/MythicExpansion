#!/usr/bin/env python3
"""Assemble Vanilla resourcepack, ItemsAdder 4.x bundle, ZIPs, and handoff.json."""
from __future__ import annotations

import hashlib
import json
import shutil
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODELS = ROOT / "models"
RP = ROOT / "resourcepack"
RP_NS = RP / "assets" / "neo_prism_shuriken"
IA_ROOT = ROOT / "ItemsAdder"
IA_NS = IA_ROOT / "contents" / "neo_prism_shuriken"


def sha256_file(p: Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def write_zip_from_dir(src_dir: Path, zip_path: Path, prefix: str = "") -> int:
    if zip_path.exists():
        zip_path.unlink()
    count = 0
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for p in sorted(src_dir.rglob("*")):
            if not p.is_file():
                continue
            rel = p.relative_to(src_dir).as_posix()
            arc = f"{prefix}{rel}"
            zf.write(p, arc)
            count += 1
    return count


def build_item_model_json() -> dict:
    """Convert native Blockbench export into resourcepack item geometry JSON preserving light_emission."""
    native_path = MODELS / "neo_prism_shuriken_native.json"
    bb_path = MODELS / "neo_prism_shuriken.bbmodel"
    native = json.loads(native_path.read_text(encoding="utf-8"))
    bb = json.loads(bb_path.read_text(encoding="utf-8"))

    # Remap texture path to namespace:item/neo_prism_shuriken
    native["textures"] = {
        "0": "neo_prism_shuriken:item/neo_prism_shuriken",
        "particle": "neo_prism_shuriken:item/neo_prism_shuriken",
    }
    # Apply Vanilla 1.21.4+/26.x light_emission: 15 deterministically to neon elements
    # (gunmetal hub frame, recess chamber, and blade collars remain unlit at 0).
    for el in native.get("elements", []):
        name = str(el.get("name", ""))
        is_unlit = (
            name.startswith("hub_plate")
            or name.startswith("hub_rim")
            or name.startswith("hub_diamond")
            or name.startswith("hub_inner")
            or name.endswith("_collar")
        )
        if is_unlit:
            el.pop("light_emission", None)
        else:
            el["light_emission"] = 15
    native["ambientocclusion"] = False
    native["gui_light"] = "front"
    return native


def main() -> None:
    # 1. Vanilla Resource Pack (1.21.4+ / 26.x dual-format pack.mcmeta)
    (RP_NS / "items").mkdir(parents=True, exist_ok=True)
    (RP_NS / "models" / "item").mkdir(parents=True, exist_ok=True)
    (RP_NS / "textures" / "item").mkdir(parents=True, exist_ok=True)

    pack_mcmeta = {
        "pack": {
            "description": "Neo Prism Shuriken — Custom 3D Cyber-Neon Model, Emissive Textures & 4-Layer SFX",
            "pack_format": 46,
            "supported_formats": [46, 98],
            "min_format": [46, 0],
            "max_format": [98, 0],
        }
    }
    (RP / "pack.mcmeta").write_text(json.dumps(pack_mcmeta, indent=2) + "\n", encoding="utf-8")

    # 1.21.4+ items selector JSON
    item_def = {
        "model": {
            "type": "minecraft:model",
            "model": "neo_prism_shuriken:item/neo_prism_shuriken",
        }
    }
    (RP_NS / "items" / "neo_prism_shuriken.json").write_text(json.dumps(item_def, indent=2) + "\n", encoding="utf-8")

    # Geometry JSON
    geom = build_item_model_json()
    geom_text = json.dumps(geom, indent=2) + "\n"
    (RP_NS / "models" / "item" / "neo_prism_shuriken.json").write_text(geom_text, encoding="utf-8")

    # Texture PNG
    shutil.copy2(MODELS / "neo_prism_shuriken.png", RP_NS / "textures" / "item" / "neo_prism_shuriken.png")

    # Build resourcepack-final.zip
    rp_zip = ROOT / "resourcepack-final.zip"
    rp_count = write_zip_from_dir(RP, rp_zip)
    print(f"Wrote {rp_zip} ({rp_count} files, {rp_zip.stat().st_size} bytes)")

    # 2. ItemsAdder 4.x Bundle (contents/neo_prism_shuriken/...)
    (IA_NS / "configs").mkdir(parents=True, exist_ok=True)
    (IA_NS / "models" / "item").mkdir(parents=True, exist_ok=True)
    (IA_NS / "textures" / "item").mkdir(parents=True, exist_ok=True)
    ia_rp_ns = IA_NS / "resourcepack" / "assets" / "neo_prism_shuriken"
    (ia_rp_ns / "models" / "item").mkdir(parents=True, exist_ok=True)
    (ia_rp_ns / "textures" / "item").mkdir(parents=True, exist_ok=True)
    (ia_rp_ns / "sounds" / "skills").mkdir(parents=True, exist_ok=True)

    ia_cfg = """info:
  namespace: neo_prism_shuriken
items:
  neo_prism_shuriken:
    display_name: "&b&lNeo Prism Shuriken &8[&d&lCyber&8]"
    permission: neo_prism_shuriken.use
    resource:
      material: NETHERITE_SWORD
      generate: false
      model_path: item/neo_prism_shuriken
  neo_prism_shuriken_nocool:
    display_name: "&b&lNeo Prism Shuriken &8(&eNo Cooldown&8)"
    permission: neo_prism_shuriken.admin
    resource:
      material: NETHERITE_SWORD
      generate: false
      model_path: item/neo_prism_shuriken
"""
    (IA_NS / "configs" / "neo_prism_shuriken.yml").write_text(ia_cfg, encoding="utf-8")
    # Write model & texture to both IA legacy root and IA 4.x resourcepack/assets/<ns>/ paths
    (IA_NS / "models" / "item" / "neo_prism_shuriken.json").write_text(geom_text, encoding="utf-8")
    shutil.copy2(MODELS / "neo_prism_shuriken.png", IA_NS / "textures" / "item" / "neo_prism_shuriken.png")
    (ia_rp_ns / "models" / "item" / "neo_prism_shuriken.json").write_text(geom_text, encoding="utf-8")
    shutil.copy2(MODELS / "neo_prism_shuriken.png", ia_rp_ns / "textures" / "item" / "neo_prism_shuriken.png")

    # Copy sounds.json and all .ogg files into ItemsAdder resourcepack/assets/neo_prism_shuriken/
    shutil.copy2(RP_NS / "sounds.json", ia_rp_ns / "sounds.json")
    for ogg in sorted((RP_NS / "sounds" / "skills").glob("*.ogg")):
        shutil.copy2(ogg, ia_rp_ns / "sounds" / "skills" / ogg.name)

    ia_zip = ROOT / "ItemsAdder.zip"
    ia_count = write_zip_from_dir(IA_ROOT / "contents", ia_zip, prefix="contents/")
    print(f"Wrote {ia_zip} ({ia_count} files, {ia_zip.stat().st_size} bytes)")

    # 3. handoff.json (schema 3)
    weapon_bb = MODELS / "neo_prism_shuriken.bbmodel"
    vfx_hashes = {
        p.name: sha256_file(p)
        for p in sorted((ROOT / "BetterModel" / "models").glob("*.bbmodel"))
    }
    handoff = {
        "schema": 3,
        "id": "neo_prism_shuriken:neo_prism_shuriken",
        "name": "Neo Prism Shuriken",
        "version": "1.0.0",
        "source_model": "models/neo_prism_shuriken.bbmodel",
        "source_sha256": sha256_file(weapon_bb),
        "native_export": "models/neo_prism_shuriken_native.json",
        "material": "NETHERITE_SWORD",
        "preset": "shuriken",
        "minecraft_target": "1.21.4+ / 26.x",
        "pack_format_range": [46, 98],
        "light_emission_elements": sum(1 for el in geom.get("elements", []) if el.get("light_emission", 0) > 0),
        "vfx_models": vfx_hashes,
        "resourcepack_zip": "resourcepack-final.zip",
        "itemsadder_zip": "ItemsAdder.zip",
    }
    (ROOT / "handoff.json").write_text(json.dumps(handoff, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {ROOT / 'handoff.json'} (light_emission_elements={handoff['light_emission_elements']}, vfx={len(vfx_hashes)})")


if __name__ == "__main__":
    main()
