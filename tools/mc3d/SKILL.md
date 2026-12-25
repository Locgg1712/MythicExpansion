---
name: minecraft-rpg-3d-modeling
description: >-
  Design, build, texture, rig, animate, validate and export vanilla-looking Minecraft
  mobs, bosses and weapons in Blockbench (.bbmodel) for MODS (GeckoLib / Bedrock geo.json),
  DATAPACKS (Animated Java, item_display, item_model) and PLUGINS (BetterModel, ModelEngine,
  MythicMobs, Oraxen). Use this whenever the user wants a new custom mob, boss, creature,
  NPC, or weapon model, wants an existing model to look "more Minecraft", wants a mod
  geo.json converted to .bbmodel, or wants to automate model creation with scripts -
  even if they never say "Blockbench" or "skill".
---

# Minecraft Mob & Weapon Modeling (vanilla-feel, automated)

Goal: models that look like they belong next to an Iron Golem or a Warden, produced by a
repeatable pipeline instead of hand-placing hundreds of cubes.

**Core law: detail lives in the texture and the silhouette, not in the cube count.**
(Voxel-clutter models with 100-270 tiny cubes are the #1 failure mode - see the budget table.)

## Pipeline (follow in order)

### 0. Intake - get these 6 answers (infer what you can, ask only what is missing)
1. **Target**:
   - `display` (vanilla Java item JSON / datapack `item_display`: strict 1-axis `±22.5°/±45°`, `[-16, 32]`).
   - `bettermodel` (BetterModel / ModelEngine VFX & bosses: free multi-axis bone rotations, curved chains, 20 TPS anim grid).
   - `geckolib` (mods: free rotations allowed).
   *(For full RPG class packs with weapons, VFX, and 4-layer SFX, pair with the `mc-classpack-recreation` skill.)*
2. **Tier**: `humanoid` / `dungeon` / `world` / `weapon` / `weapon_hd` / `vfx` (budgets below).
3. **Concept**: name, 1-line fantasy, the ONE signature feature (crown, wings, lava fissures...).
4. **Size** in blocks (use vanilla comparison: player 1.8, iron golem 2.7, warden 2.9).
5. **Palette**: <= 5 ramps from `scripts/bbgen.py: RAMPS` + 1 emissive accent.
6. **Flying?** (adds a `fly` clip and wing rules)

### 1. Reference first
- Named mod boss -> look up wiki/screenshots (web search) and note silhouette, colours, eyes, weapon. **Never copy textures or geometry** from a licensed mod; recreate the look. Check the mod's license before redistributing anything extracted from a JAR (see `references/targets_mod_datapack.md`).
- **AI Visual Kit (recommended for bosses, remasters, OCs & legendary weapons):** Use **Nano Banana 3** at `https://aistudio.google.com/prompts/new_chat?model=gemini-nano-banana-3` (via `browser` subagent; fallbacks: `gemini-api image` CLI or `image-generator`) in ONE chat to produce the **2-Sheet Blockbench Production Kit** (`sheet1_model_sheet.jpg`: 4-view orthographic turnaround on a 1-block voxel grid + detail sidebar; `sheet2_uv_atlas_emissive.jpg`: unfolded 6-face cross-net box UVs + matching black-background emissive glow pass + material specs) saved to `out/<name>/concept/`. Follow `references/ai_concept_to_bbmodel.md`. Inspect both sheets with vision (`read_file`) to derive exact voxel dimensions, bone hierarchy, pivots, and animation plans.
- Pick 2 vanilla mobs as structural reference (table in `references/mc_look_cookbook.md`).
- Write a 5-line blueprint: bone tree, cube budget per bone, texture size, signature feature, animation list.

### 2. Budget (hard limits - synced with `scripts/mc_lint.py`)

| Tier | Cubes | Bones | Texture | Typical height | Thin/Plane Rule |
|---|---|---|---|---|---|
| `humanoid` / elite | 14-45 | 8-16 | 64x64 | 2.2-3.5 blocks | min side >= 1u, planes <= 35% |
| `dungeon` boss | 35-70 | 12-18 | 64-128 | 3-4.5 blocks | min side >= 1u, planes <= 35% |
| `world` boss | 50-100 | 12-20 | 128-256 | 5-10 blocks (worms longer) | min side >= 1u, planes <= 35% |
| `weapon` (vanilla) | 8-35 | 0-6 | 16-64 | 26-42 units | min side >= 1u, planes <= 35% |
| `weapon_hd` (MCModels) | 12-75 | 0-10 | 16-256 | 28-48 units | thin bevels `0.0–0.6u` & alpha edge planes allowed |
| `vfx` (BetterModel) | 4-80 | 1-24 | 64-512 | skill-dependent | zero-thickness curved planes & multi-axis bone chains allowed |

Rules that follow from the budget:
- **1 px = 1 unit texel density** everywhere (keep texel density distinct from total **atlas size**). Bigger boss = bigger cubes + bigger atlas, not 200+ tiny cubes (avoid voxel-clutter spirits!).
- Taper limbs/tails/necks across 2-4 segments; one row of spines, not clusters. **Winged bosses MUST use 3-stage razor-pointed tapered wings** (inner spar + elbow spike -> mid-outer spar & finger ribs -> **narrowing needle tip spar + diagonally tapered `enforce_pointed_wingtip` alpha membrane — NEVER blunt/chopped rectangular outer wing edges!**).
- **Dark-Fantasy Menace (never cute/chibi/stubby):** Place glowing eyes recessed beneath overhanging 3D brow ridges, sculpt articulated fanged jaws, multi-segment tapered horns/claws, hunched predatory posture, and battle-scarred layered armor. Avoid copy-pasting the same generic ring halo across multiple bosses/spirits.
- Rest pose: face north (-Z), centred X=0, lowest point at `Y=0` (unless `--flying`). Bone rest rotation `0` for `display` rigs; static angles live on elements (single-axis `±22.5°/±45°`).

### 3. Build with scripts, not by hand (Seamless Rig Continuity)
Use `scripts/bbgen.py` (builder + pixel-art painter). Write ONE generator script per model (`out/<name>/build_<name>.py`) so the model is reproducible and tweakable (change a constant -> rebuild).
- `Atlas.paint_box(u, v, (w,h,d), ramp, kind)` paints vanilla-style box nets with ramp-correct pixels (`solid|steel|stone|cloth|fur|bone`); `Atlas.eye()` for 2x1 / 2x2 emissive eyes.
- **Joint Overlap & Pivot Rule:** Overlap child bones **`0.5–2.0u`** inside their parent (weapons: `0.3–0.6u` through collars/ferrules) so swinging limbs NEVER detach. Place every bone's pivot inside or within **`<= 2.5u`** of its own cubes (`bad_joints = 0`).
- **No Unintended Floating Parts:** Any deliberately floating shard, card, orb, or halo MUST use a bone/element prefix: `float_`, `orbit_`, `halo_`, `vfx_`, or `glow_`. Everything else must form a single connected component.
- Humanoids: use the 2-layer skin layout (head 8x8x8, body 8x12x4, limbs 4x12x4, `inflate` overlays, 1 px cape).
- Do not use `mirror_x` on segments whose centre `x != 0` (worms/coils): place `cx +/- offset` explicitly.

### 4. Texture rules (see `references/mc_look_cookbook.md` for recipes)
- 4-tone ramps, 60-30-10 colour split, no noise/checker/dark outlines on mobs, simple face (eyes 2x1 or 2x2, emissive), emissive <= ~10% of surface, flat shading (Minecraft already shades by face).
- **Native Emissives:** In MC 1.21.4+/26.3, Vanilla ignores `*_e.png`. Emit `"light_emission": 15` on eye/core cubes individually rather than marking entire metal+glow parts `brightness: 15`.
- **AI-to-Pixel Projection (when using Nano Banana 3 sheets):** Never paste a raw AI image as a Blockbench UV atlas (mixel/blur/UV mismatch). Allocate clean 1:1 UVs with `bbgen.py` first, then project unfolded 6-face cross-nets (`paste_cross_net`), flat panels/wing cutouts (`paste_ai_region`), and black-background glow passes (`project_emissive_guide`) via `scripts/img2atlas.py`.
- **Held weapons (`ri`/`li`):** Always mount the shaft/grip through the clenched fist pointing **forward (`-Z`)** with vertical blade/prong plane (`+Y/-Y`) like a vanilla Minecraft hand grip — never leave a vertical turnaround staff floating beside the hand.

### 5. Rig, Animation & Datapack Export Rules
- Bone prefixes and engine tags: `references/engine_tags_and_export.md` (`h_` head, `b_/ob_/hit_` hitboxes, `li/ri` held items, `vfx_` locators, `tag_` nametag). Add 1-3 `vfx_` locators on every boss.
- Required mob clips: `idle walk run attack hurt death spawn phase_enrage skill_1 skill_2` (+ `fly` if winged). Winged bosses beat both wing stages in walk/run/fly.
- **20 TPS Grid & Smooth Easing:** Snap ALL keyframe timestamps strictly to multiples of **`0.05s` (`50ms`)**. Do NOT author 100% `linear` keyframes — use **`catmullrom` / bezier easing** with **anticipation (40-50%) -> snap (10-15%) -> peak hold (1-2t) -> follow-through (35-45%)**; stagger tails/capes/wing-outer `0.10-0.20s` behind the torso.
- **`death` = prone collapse** (root rot Z stays 0; details in `references/boss_archetypes_and_rigs.md`).
- **Datapack `item_display` Boss Export (CRITICAL):**
  - **NEVER** split a boss into flat, unlinked `item_display` parts rotating around fixed local origins (arms/forearms/weapons visibly detach during animations!). Always **bake full Forward Kinematics (FK) parent-child `transformation` matrices per tick** from the real `.bbmodel` clips.
  - Do **NOT** rely on exporter angle-snapping to hide non-Java rotations (`±22.5°/±45°`). Either model within Java rotation rules from the start (`--target display`) or bake multi-axis bone transforms via FK `item_display` / BetterModel.
- Rotation signs: **run a calibration render first** (rotate `h_head` +30 X, `l_arm` +30 X, cape -20 X, render once) and fix signs before animating the whole rig.

### 6. Validate (all must pass before delivering)
1. `python3 scripts/bbmodel_studio.py validate model.bbmodel --tier <tier> --target <display|bettermodel|geckolib> [--flying] [--strict-rig]` -> **`0 ERROR`**; resolve or justify every `WARN`. (Also works directly via `scripts/mc_lint.py`.)
   - Enforces Blockbench 5.0 6-face completeness, cube/bone budget, rotation/range rules, **world-space connectivity (`detached parts`)**, **bone pivot proximity (`bad_joints`)**, **weapon `grip` presence**, UV alignment, texel density, palette/noise, ground contact, **20 TPS keyframe grid**, **non-linear easing**, required clips, and sideways death.
2. Render contact sheet (`bbmodel_studio.py contact-sheet` with peak `skill_1`, `attack`, `death`) — and **`display-sheet`** for weapons (`1st-person crosshair CLEAR`, `3rd-person 1.8b player`, `GUI slot`).
3. Manual MC-ness score >= 12/16 using the 8 items in `references/mc_look_cookbook.md`.
4. Inspect EVERY render visually. Fix -> re-run. Never present a model that was not re-validated after the last edit.

### 7. Export (details + folder layouts in `references/targets_mod_datapack.md`)
- Prefer Blockbench's native export. Fallbacks: `bbmodel_studio.py export-java --auto-grip` (writes `light_emission: 15` and grip-aligned display transforms) and `bbmodel_studio.py export-geo` (BB 4.x & 5.0 safe). Always re-import/re-render and compare.
- Deliver a complete structured folder (`out/<name>/`): `.bbmodel`, `build_<name>.py`, optional `concept/`, `textures/`, `renders/` (`contact_sheet.png` + `display_qa.png` for weapons), `exports/`, lint report, Blockbench Web App link (`web-url`), and install note.

## Weapons
Follow `references/weapon_modeling_majestica.md` (3-tier razor blade layering, explicit `grip`, collar overlaps, `light_emission: 15`, unified display presets). Use `--tier weapon_hd --strict-rig` for high-detail class-pack weapons and ALWAYS inspect `display-sheet` for crosshair clearance.

## When rules conflict
1. User's explicit request. 2. Budget table above. 3. Target constraints (`display` vs `bettermodel` vs `geckolib`). 4. Legacy notes in reference files.

## Reference files
- `references/ai_concept_to_bbmodel.md` - Nano Banana 3 web/CLI split-sheet prompt kit and hybrid AI-to-Blockbench pipeline
- `references/mc_look_cookbook.md` - vanilla look: reference mobs, ramps, pixel recipes, faces, MC-ness score
- `references/boss_archetypes_and_rigs.md` - 5 archetypes, rotation cheat-sheet, death/flight recipes, Datapack FK & Joint Continuity checklist
- `references/weapon_modeling_majestica.md` - weapon anatomy, 3-tier sharpness, grip & unified Java item display presets
- `references/engine_tags_and_export.md` - BetterModel / ModelEngine / Animated Java bone tags, geo.json import
- `references/targets_mod_datapack.md` - per-target export, folder layout, constraints, licensing
- `scripts/bbmodel_studio.py`, `scripts/bbgen.py`, `scripts/img2atlas.py`, `scripts/mc_lint.py`, `scripts/export_targets.py`, `scripts/sfx_synth.py`
