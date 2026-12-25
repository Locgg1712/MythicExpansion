# Phase 2 Reference — Spec Analysis, Plugin Integration, SFX & Pack Operations

Engineering playbook for turning approved Phase 1 models/VFX into a **validated, drop-in Minecraft RPG Class Pack** running on **MythicMobs Free + MythicExpansion + BetterModel + Vanilla `item_model` / ItemsAdder 4.x + custom `sounds.json`**.

---

## 1. Verbatim Spec Intake Checklist

Before writing any YAML skill or Java code, extract verbatim metadata from:
- **Product Page:** `Overview`, `Updates`, `COMPATIBILITY`, `SPECS` (`Texture Resolution` / texel density, tested Minecraft & plugin versions, optional Nexo/Oraxen/MMOItems notes, `nocool` test item ID).
- **Video Showcase (YouTube):** title, duration, full description, chapter timestamps, pinned comment, key skill frames & audio cues (if playable).
- **Gameplay Screenshots (`ref_02..ref_07`):** stance offsets, projectile trails, AoE radii, damage ticks, VFX durations, and idle held effects.

Document a complete skill matrix (template example below — replace with the actual class pack's skills):

| Skill Name | Trigger | Form / State | Cooldown | BetterModel VFX + Anim | SFX Layers (see `sound_design_pipeline.md`) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `<Form Shift>` | Hold Shift 1s | Toggles Form A ↔ B | `1.0s` | `<domain>:<shift_anim>` | Windup + Shatter |
| `<Primary>` | Left Click | Form-dependent | `0.45s / 0.55s` | `<slash>:<primary_anim>` | Slash + Light Impact |
| `<Secondary>` | Right Click | Form-dependent | `4.0s / 4.5s` | `<proj>:<sec_anim>` | Windup + Slash + Impact |
| `<Mobility/Burst>` | Double Shift | Form-dependent | `6.0s / 6.5s` | `<burst>:<burst_anim>` | Windup + Sub-Impact + Tail |
| `<Heavy>` | Shift + Left Click | Form-dependent | `7.0s / 7.5s` | `<heavy>:<heavy_anim>` | Windup + Slash + Sub-Impact |
| `<Ultimate>` | Shift + Right Click | Shared Ultimate | `18.0s` | `<domain> + <colossal>` | Full 4-layer staggered sequence |

---

## 2. Paid-Stack → Free-Stack Mapping & Held Weapon Feel

- **Triggers, Double-Shift, Hold-Shift, Form Switching, Cooldown ActionBar HUD:** Implement via `MythicExpansion/weapons/<name>.yml` (plus Java bridges `BetterModelBridge` / `ItemsAdderBridge` if extending `MythicExpansion`).
- **Base Material Rule:** Always use **`NETHERITE_SWORD`** (never `TRIDENT`) for right-click skill weapons to prevent vanilla trident charge/throw conflicts.
- **Ambient Held FX & Form Transitions:**
  - Add subtle idle aura/particles at the weapon tip when held (low tick rate so hubs stay lag-free).
  - Play a quick burst particle + sound on form switch (`MELEE ↔ RANGED`) instead of an abrupt silent model swap.
  - Anchor slash/thrust VFX relative to **player hand / forward blade tip** offsets derived from the model's real reach — not arbitrary ground centers.
- **No-Cooldown Test Variant:** Include a `*_NoCool` test weapon mirroring author preview convenience.
- **Java Plugin Changes:** Always run `./gradlew test build` and verify `BUILD SUCCESSFUL` with unit tests.

---

## 3. Dual Export Directory Structure (Vanilla 1.21.4+/26.3 + ItemsAdder 4.x)

```text
packs/<name>/
├── models/                              # Master .bbmodel + .png + optional _e.png (weapons + VFX)
├── renders/                             # display_qa.png, contact sheets, 1:1 comparison, VFX comparison
├── BetterModel/models/                  # Copied VFX .bbmodel files (only VFX models)
├── resourcepack/                        # Vanilla Java 1.21.4+/26.3 resource pack
│   ├── pack.mcmeta                      # pack_format/supported_formats OR min_format/max_format
│   └── assets/<ns>/
│       ├── items/*.json                 # Supports model, select, condition, range_dispatch, composite
│       ├── models/item/*.json           # Includes native light_emission: 15 on emissive elements
│       ├── textures/item/*.png
│       ├── sounds.json                  # Optional custom 4-layer SFX events
│       └── sounds/skills/*.ogg          # Vorbis .ogg audio files
├── ItemsAdder/contents/<ns>/            # Drop-in ItemsAdder 4.x content pack
│   ├── configs/*.yml
│   └── resourcepack/assets/<ns>/{models,textures}/item/
├── MythicExpansion/weapons/*.yml        # Weapon triggers, forms, cooldowns, item_model swaps
├── MythicMobs/{Items,Mobs,Skills}/*.yml # Items, invisible VFX carrier mobs, skill + SFX scripts
└── README.md                            # Install & test commands
```

### `pack.mcmeta` Compatibility Note (MC 1.21.4 → 26.3)
- For broad **1.21.4–1.21.8** compatibility: keep `"pack_format": 46` and `"supported_formats": [46, 64]`.
- For **1.21.9+ / 26.x** packs: Minecraft supports `"min_format"` / `"max_format"` (check the exact target server's pack format rather than guessing `99`).
- `bbmodel_studio.py validate-pack` accepts **either** `pack_format` or `min_format`+`max_format`.

---

## 4. BetterModel VFX, Sounds & Strict `validate-pack`

- **Bone naming:** Prefix emissive/VFX groups with `glow_` / `vfx_`, intentional floaters with `float_` / `orbit_` / `halo_`.
- **Tick alignment & easing:** `snapping: 20`, keyframes strictly on multiples of `0.05s` (`50ms`), easing curves (`catmullrom`/bezier) for smooth Snap-Hold-Fade motion.
- **100% animation-name parity:** Every `mxVfx{model=<id>;anim=<name>}` in `MythicMobs/Skills/*.yml` is automatically cross-checked against `BetterModel/models/<id>.bbmodel`.
- **Run end-to-end validation:**
  ```bash
  python3 <studio> validate-pack packs/<name>
  ```
  It verifies:
  1. `resourcepack/pack.mcmeta` and all modern `items/*.json` branches (`model`, `select`, `condition`, `range_dispatch`, `composite`).
  2. Model JSON bounds (`[-16, 32]`), rotations (`±22.5°/±45°`), textures, and warns if `*_e.png` exists without native `light_emission`.
  3. `resourcepack/assets/*/sounds.json` integrity and `.ogg` vs `.wav` fallback.
  4. `BetterModel/models/*.bbmodel` linted under **`--tier vfx --target bettermodel --vfx`** — surfacing **both `ERROR` and `WARN`**.
  5. `ItemsAdder/contents/*/configs/*.yml` YAML syntax and `model_path` + texture resolution.
  6. MythicMobs/MythicExpansion YAML syntax, skill cross-references, and **BetterModel `anim=` parity**.

---

## 5. Proven Pitfalls & Fixes

| Symptom / Pitfall | Root Cause | Proven Fix |
| :--- | :--- | :--- |
| Global `validate` printed `CLEAN` on broken models | `SCRIPT_DIR` pointed to `scripts/scripts/mc_lint.py` and silently skipped | Fixed via `resolve_script()` + hard `ERROR` if `mc_lint.py` is missing. |
| Stretched 1:1 comparison | Rectangular crop resized into square | Square-crop `ref_01` centered on weapon before resizing. |
| VFX looks blurry/fuzzy or blows out white | `sin*cos` noise + high blend boost (`1.18`) + heavy bloom (`0.34`) | `256–512px` Anime Ink Contrast atlas, `1.03` boost, bloom `0.18`. |
| Flat dull weapons in caves/night | Vanilla ignores `_e.png` | Emit native `"light_emission": 15` on emissive cubes. |
| First-person weapon blocks crosshair | Unchecked `display` preset | Always run `display-sheet` and verify `CLEAR` badge (`<12%`). |
| Sounds feel thin/plastic | Single vanilla sound event | Apply 4-layer SFX (`sound_design_pipeline.md`) or `synth-sfx`. |
| `export-geo` crashes with `KeyError: 'origin'` | Only parsed BB 4.x nested outliner | Fixed in `export_targets.py` to support BB 5.0 `groups[]` + UUIDs. |
| `validate-pack` flags false missing model ID | Regex matched `m=` inside `anim=` | Delimiter-anchored regex `(?:^|[;{,\s])(?:model|m)=`. |
| YouTube shows `"Video unavailable"` | Sandbox cannot stream restricted videos | Record honestly, use gallery images + invite user frames. |
