#!/usr/bin/env python3
"""build_threadweaver_phase2_pack.py — Unified Phase 2 ResourcePack, ItemsAdder, Delivery & ZIP Builder.

Builds:
  1. models/tw_weapon_athame.json & models/tw_cosmetic_witch_hat.json (fresh Java exports)
  2. resourcepack/ (Vanilla 1.21.4 pack_format=46: 10 items + animated .mcmeta + 38 Ogg Vorbis SFX)
  3. ItemsAdder/contents/threadweaver/ (ItemsAdder 4.x modern configs/models/textures)
  4. item_delivery_r02/ (standalone dagger delivery with animated .mcmeta overlay)
  5. dist/threadweaver-resourcepack.zip, dist/threadweaver-itemsadder.zip, dist/threadweaver-classpack-full.zip
"""
import json
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

PACK = Path(__file__).resolve().parents[1]
REPO = PACK.parents[1]
MODELS = PACK / "models"
ICONS_DIR = PACK / "textures" / "icons"
RP = PACK / "resourcepack"
IA_ROOT = PACK / "ItemsAdder"
IA_NS = IA_ROOT / "contents" / "threadweaver"
DIST = PACK / "dist"
DELIVERY_R02 = PACK / "item_delivery_r02"

STUDIO = REPO / "tools" / "mc3d" / "bbmodel_studio.py"
DELIVERY_SCRIPT = REPO / ".agents" / "skills" / "mc-classpack-recreation" / "scripts" / "delivery.py"

ICON_NAMES = [
    ("icon_eye_seal_athame", "Eye-Seal Athame Icon"),
    ("icon_thread_passive", "Thread of Crawling Chaos Icon"),
    ("icon_sigil_volley", "Sigil Volley Icon"),
    ("icon_crow_hex", "Crow Hex Icon"),
    ("icon_eldritch_elixirs", "Eldritch Elixirs Icon"),
    ("icon_doomspike", "Doomspike Icon"),
    ("icon_abyssal_crucible", "Abyssal Crucible Icon"),
    ("icon_spell_circle", "Spell Circle Icon"),
]


def write_zip_from_dir(src_dir: Path, zip_path: Path, prefix: str = "") -> None:
    zip_path.parent.mkdir(parents=True, exist_ok=True)
    if zip_path.exists():
        zip_path.unlink()
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for p in sorted(src_dir.rglob("*")):
            if p.is_file():
                arc = p.relative_to(src_dir).as_posix()
                if prefix:
                    arc = f"{prefix.rstrip('/')}/{arc}"
                zf.write(p, arc)


def make_icon_model_json(texture_ref: str) -> dict:
    """Self-contained single-cube textured quad (no parent -> 0 validate-pack warnings!)."""
    return {
        "textures": {"0": texture_ref, "particle": texture_ref},
        "elements": [
            {
                "from": [0, 0, 7.5],
                "to": [16, 16, 8.5],
                "faces": {
                    "north": {"uv": [0, 0, 16, 16], "texture": "#0"},
                    "south": {"uv": [0, 0, 16, 16], "texture": "#0"},
                },
            }
        ],
        "display": {
            "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2, 1], "scale": [0.5, 0.5, 0.5]},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
        },
    }


def make_item_selector(model_ref: str) -> dict:
    return {"model": {"type": "minecraft:model", "model": model_ref}}


def export_java_models() -> tuple[Path, Path]:
    athame_json = MODELS / "tw_weapon_athame.json"
    hat_json = MODELS / "tw_cosmetic_witch_hat.json"
    # Use the same R02 geometry and hand transforms in all distributions.
    shutil.copy2(DELIVERY_R02 / "resourcepack/assets/threadweaver/models/item/eye_seal_athame.json", athame_json)
    subprocess.run([
        sys.executable, str(STUDIO), "export-java",
        str(MODELS / "tw_cosmetic_witch_hat.bbmodel"),
        "--out", str(hat_json),
        "--texture", "threadweaver:item/witch_hat",
        "--preset", "sword",
    ], check=True)
    hat_data = json.loads(hat_json.read_text(encoding="utf-8"))
    hat_data.setdefault("display", {})
    hat_data["display"]["head"] = {
        "rotation": [0, 0, 0],
        "translation": [0.0, 7.6, 0.0],
        "scale": [1.72, 1.62, 1.72],
    }
    hat_json.write_text(json.dumps(hat_data, indent=2) + "\n", encoding="utf-8")
    return athame_json, hat_json


def copy_athame_textures(tex_dir: Path) -> None:
    tex_dir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(MODELS / "tw_weapon_athame_anim.png", tex_dir / "eye_seal_athame.png")
    shutil.copy2(MODELS / "tw_weapon_athame_anim.png.mcmeta", tex_dir / "eye_seal_athame.png.mcmeta")
    shutil.copy2(MODELS / "tw_weapon_athame_anim_e.png", tex_dir / "eye_seal_athame_e.png")
    shutil.copy2(MODELS / "tw_weapon_athame_anim_e.png.mcmeta", tex_dir / "eye_seal_athame_e.png.mcmeta")


def build_resourcepack_and_itemsadder(athame_json: Path, hat_json: Path) -> None:
    # Preserve existing sounds/ & sounds.json inside resourcepack/
    ns = RP / "assets" / "threadweaver"
    rp_items = ns / "items"
    rp_models = ns / "models" / "item"
    rp_tex = ns / "textures" / "item"
    for d in (rp_items, rp_models, rp_tex):
        d.mkdir(parents=True, exist_ok=True)

    # Pack metadata (dual-era: Minecraft 1.21.4 through 26.x -> pack_format 46..104)
    (RP / "pack.mcmeta").write_text(json.dumps({
        "pack": {
            "pack_format": 46,
            "supported_formats": [46, 104],
            "min_format": 46,
            "max_format": 104,
            "description": "Outer Gods: The Threadweaver of Crawling Chaos (Phase 2 Class Pack)",
        }
    }, indent=2) + "\n", encoding="utf-8")

    # Clean ItemsAdder target subtree
    if IA_NS.exists():
        shutil.rmtree(IA_NS)
    ia_cfg = IA_NS / "configs"
    ia_models = IA_NS / "models" / "item"
    ia_tex = IA_NS / "textures" / "item"
    for d in (ia_cfg, ia_models, ia_tex):
        d.mkdir(parents=True, exist_ok=True)

    # 1. Eye-Seal Athame (animated 8-frame blink + flowing blood)
    shutil.copy2(athame_json, rp_models / "eye_seal_athame.json")
    shutil.copy2(athame_json, ia_models / "eye_seal_athame.json")
    (rp_items / "eye_seal_athame.json").write_text(
        json.dumps(make_item_selector("threadweaver:item/eye_seal_athame"), indent=2) + "\n",
        encoding="utf-8",
    )
    copy_athame_textures(rp_tex)
    copy_athame_textures(ia_tex)

    # 2. Cosmetic Witch Hat + transparent pumpkinblur.png so 1P view never shows pumpkin overlay
    shutil.copy2(hat_json, rp_models / "witch_hat.json")
    shutil.copy2(hat_json, ia_models / "witch_hat.json")
    (rp_items / "witch_hat.json").write_text(
        json.dumps(make_item_selector("threadweaver:item/witch_hat"), indent=2) + "\n",
        encoding="utf-8",
    )
    for suf in ("", "_e"):
        shutil.copy2(MODELS / f"tw_cosmetic_witch_hat{suf}.png", rp_tex / f"witch_hat{suf}.png")
        shutil.copy2(MODELS / f"tw_cosmetic_witch_hat{suf}.png", ia_tex / f"witch_hat{suf}.png")
    mc_misc = RP / "assets" / "minecraft" / "textures" / "misc"
    mc_misc.mkdir(parents=True, exist_ok=True)
    from PIL import Image as _PilImage
    _PilImage.new("RGBA", (1, 1), (0, 0, 0, 0)).save(mc_misc / "pumpkinblur.png")

    # 3. All 8 Skill & Weapon Icons (32x32 self-contained quad models)
    for icon_id, _label in ICON_NAMES:
        src_png = ICONS_DIR / f"{icon_id}.png"
        if not src_png.is_file():
            raise FileNotFoundError(f"Missing icon PNG: {src_png}")
        shutil.copy2(src_png, rp_tex / f"{icon_id}.png")
        shutil.copy2(src_png, ia_tex / f"{icon_id}.png")
        qm = make_icon_model_json(f"threadweaver:item/{icon_id}")
        (rp_models / f"{icon_id}.json").write_text(json.dumps(qm, indent=2) + "\n", encoding="utf-8")
        (ia_models / f"{icon_id}.json").write_text(json.dumps(qm, indent=2) + "\n", encoding="utf-8")
        (rp_items / f"{icon_id}.json").write_text(
            json.dumps(make_item_selector(f"threadweaver:item/{icon_id}"), indent=2) + "\n",
            encoding="utf-8",
        )

    # 4. ItemsAdder 4.0.13+ modern config YAML
    ia_lines = [
        "info:",
        "  namespace: threadweaver",
        "items:",
        "  eye_seal_athame:",
        "    name: '&c&lEye-Seal Athame &7[&5Threadweaver&7]'",
        "    material: NETHERITE_SWORD",
        "    permission: threadweaver.use",
        "    lore:",
        "      - '&7Dao nghi le mat vuong canh tieu quy det soi hon mang.'",
        "      - '&cLMB:&7 Sigil Volley &8| &4RMB:&7 Crow Hex'",
        "      - '&b2x Shift:&7 Eldritch Elixirs &8| &6Shift+LMB:&7 Doomspike'",
        "      - '&5Shift+RMB:&7 Abyssal Crucible &8| &dHold Shift:&7 Spell Circle'",
        "    durability:",
        "      unbreakable: true",
        "    graphics:",
        "      model: item/eye_seal_athame",
        "  eye_seal_athame_nocool:",
        "    name: '&c&lEye-Seal Athame &8(&eNo Cooldown Test&8)'",
        "    material: NETHERITE_SWORD",
        "    permission: threadweaver.admin",
        "    lore:",
        "      - '&ePhien ban thu nghiem khong hoi chieu.'",
        "    durability:",
        "      unbreakable: true",
        "    graphics:",
        "      model: item/eye_seal_athame",
        "  witch_hat:",
        "    name: '&5&lThreadweaver Witch Hat &7[&dCosmetic&7]'",
        "    material: PAPER",
        "    permission: threadweaver.cosmetic",
        "    lore:",
        "      - '&7Mu phu thuy nhung do ruou vang rong vanh.'",
        "    durability:",
        "      unbreakable: true",
        "    graphics:",
        "      model: item/witch_hat",
    ]
    for icon_id, label in ICON_NAMES:
        ia_lines.extend([
            f"  {icon_id}:",
            f"    name: '&d{label}'",
            "    material: PAPER",
            "    graphics:",
            f"      model: item/{icon_id}",
        ])
    (ia_cfg / "threadweaver.yml").write_text("\n".join(ia_lines) + "\n", encoding="utf-8")
    print("[OK] Populated unified resourcepack/ and ItemsAdder/contents/threadweaver/ (10 items + 8 icons)")


def build_item_delivery_r02() -> None:
    if DELIVERY_R02.exists():
        shutil.rmtree(DELIVERY_R02)
    subprocess.run([
        sys.executable, str(DELIVERY_SCRIPT),
        str(MODELS / "tw_weapon_athame.bbmodel"),
        "--mc", "1.21.4",
        "--id", "threadweaver:eye_seal_athame",
        "--material", "netherite_sword",
        "--preset", "sword",
        "--itemsadder", "modern",
        "--revision", "r21",
        "--out", str(DELIVERY_R02),
    ], check=True)
    # Overlay 8-frame animated .mcmeta blink & blood filmstrip onto delivery_r02
    copy_athame_textures(DELIVERY_R02 / "resourcepack" / "assets" / "threadweaver" / "textures" / "item")
    copy_athame_textures(DELIVERY_R02 / "ItemsAdder" / "contents" / "threadweaver" / "textures" / "item")
    # Guarantee authored display transforms from tw_weapon_athame.bbmodel are preserved verbatim
    bb_display = json.loads((MODELS / "tw_weapon_athame.bbmodel").read_text(encoding="utf-8")).get("display", {})
    if bb_display:
        for rel in (
            "resourcepack/assets/threadweaver/models/item/eye_seal_athame.json",
            "ItemsAdder/contents/threadweaver/models/item/eye_seal_athame.json",
        ):
            jp = DELIVERY_R02 / rel
            jd = json.loads(jp.read_text(encoding="utf-8"))
            jd["display"] = bb_display
            jp.write_text(json.dumps(jd, indent=2) + "\n", encoding="utf-8")
    write_zip_from_dir(DELIVERY_R02 / "resourcepack", DELIVERY_R02 / "resourcepack.zip")
    write_zip_from_dir(DELIVERY_R02 / "ItemsAdder", DELIVERY_R02 / "ItemsAdder.zip")
    print("[OK] Built item_delivery_r02/ with revised imp wings + animated .mcmeta filmstrip")


def build_dist_zips() -> None:
    DIST.mkdir(parents=True, exist_ok=True)
    rp_zip = DIST / "threadweaver-resourcepack.zip"
    ia_zip = DIST / "threadweaver-itemsadder.zip"
    full_zip = DIST / "threadweaver-classpack-full.zip"

    write_zip_from_dir(RP, rp_zip)
    write_zip_from_dir(IA_ROOT, ia_zip)

    if full_zip.exists():
        full_zip.unlink()
    include_dirs = ["BetterModel", "MythicExpansion", "MythicMobs", "MythicCrucible", "ItemsAdder", "resourcepack"]
    with zipfile.ZipFile(full_zip, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for dname in include_dirs:
            dpath = PACK / dname
            if not dpath.exists():
                continue
            for p in sorted(dpath.rglob("*")):
                if p.is_file():
                    zf.write(p, p.relative_to(PACK).as_posix())
        readme = PACK / "README.md"
        if readme.is_file():
            zf.write(readme, "README.md")

    for z in (rp_zip, ia_zip, full_zip):
        print(f"[OK] Built {z.name} ({z.stat().st_size:,} bytes)")


def main() -> None:
    build_item_delivery_r02()
    athame_json, hat_json = export_java_models()
    build_resourcepack_and_itemsadder(athame_json, hat_json)
    build_dist_zips()


if __name__ == "__main__":
    main()
