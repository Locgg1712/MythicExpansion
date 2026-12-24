# Phase 2 Reference — Spec Analysis, Plugin Integration & Pack Operations

Detailed engineering playbook for turning approved Phase 1 models/VFX into a **validated, drop-in Minecraft RPG Class Pack** running on **MythicMobs Free + MythicExpansion + BetterModel + Vanilla `item_model` / ItemsAdder 4.x**.

---

## 1. Verbatim Spec Intake Checklist

Before writing a single YAML skill or Java line, extract verbatim metadata from:
- **Product Page:** `Overview` tab, `Updates` tab, `COMPATIBILITY` sidebar, `SPECS` sidebar (`Texture Resolution`, tested Minecraft & plugin versions, optional Nexo/Oraxen/MMOItems notes, `nocool` test item ID).
- **Video Showcase (YouTube):** title, duration, full description, chapter timestamps, pinned comment, and key skill frames (if playable).
- **Gameplay Screenshots (`ref_02..ref_07`):** visual cues for skill stances, projectile trails, AoE radii, damage ticks, and VFX durations.

Record a structured matrix:

| Skill Name | Trigger | Form (Melee / Ranged) | Cooldown | BetterModel VFX + Animation | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `Twin Form` | Hold Shift 1s | Toggles MELEE ↔ RANGED | `1.0s` | `amethyst_vfx_domain:form_shift` | Swaps `item_model` & variable |
| `Amethyst Strike` | Left Click | Form-dependent | `0.45s / 0.55s` | `slash:slash_horizontal` / `spear:fly_spin` | Primary combo |
| `Crystal Lance` | Right Click | Form-dependent | `4.0s / 4.5s` | `slash:slash_cross` / `spear:rain_drop` | Dash / Spear rain |
| `Violet Tempest` | Double Shift | Form-dependent | `6.0s / 6.5s` | `slash:tempest_flurry` / `spear:explode` | Flurry / Leap bomb |
| `Shard Breaker` | Shift + Left Click | Form-dependent | `7.0s / 7.5s` | `slash:cleave_slam` / `spear:blade_wave` | Leap slam / 3+1 waves |
| `Amethyst Judgment` | Shift + Right Click | Shared Ultimate | `18.0s` | `domain:domain_expand` + `colossal_spear:judgment_fall` | Domain + Rain + Colossal spear |

---

## 2. Paid-Stack → Free-Stack Mapping Strategy

When the original pack requires `MythicMobs Premium + ModelEngine`, map cleanly onto free/open alternatives:
- **Item Triggers, Double-Shift, Hold-Shift, Form Switching, Cooldown ActionBar HUD:** Implement or configure via `MythicExpansion/weapons/<name>.yml` (plus Java bridges `BetterModelBridge` & `ItemsAdderBridge` when extending `MythicExpansion`).
- **Base Material Rule:** Always use **`NETHERITE_SWORD`** (never `TRIDENT`) for right-click skill weapons to prevent vanilla trident charge/throw conflicts.
- **Test Variant:** Always include a zero-cooldown test weapon (`*_NoCool` / `*_nocool`) mirroring the author's preview convenience.
- **Java Plugin Changes:** When editing plugin code, always run `./gradlew test build` and verify `BUILD SUCCESSFUL` with unit tests covering triggers, form switching, cooldowns, and dash/VFX mechanics.

---

## 3. Dual Export Directory Structure (Vanilla 1.21.4+/26.3 + ItemsAdder 4.x)

Keep all pack deliverables synchronized from the single generator source:

```text
packs/<name>/
├── amethyst_spear_remaster/             # Editable .bbmodel, .json, .png, _e.png, stages, comparison, cube_coordinates.{json,md}
├── models/                              # Master .bbmodel + .png + _e.png (weapons + VFX)
├── renders/                             # Contact sheets + preview_vfx_comparison.png
├── BetterModel/models/                  # Copied VFX .bbmodel files (only VFX models)
├── resourcepack/                        # Vanilla Java 1.21.4+/26.3 resource pack
│   ├── pack.mcmeta                      # pack_format: 46, supported_formats: [46, 99]
│   └── assets/<ns>/
│       ├── items/*.json
│       ├── models/item/*.json
│       └── textures/item/*.png
├── ItemsAdder/contents/<ns>/            # Drop-in ItemsAdder 4.x content pack
│   ├── configs/*.yml
│   └── resourcepack/assets/<ns>/{models,textures}/item/
├── MythicExpansion/weapons/*.yml        # Weapon triggers, forms, cooldowns, item_model swaps
├── MythicMobs/{Items,Mobs,Skills}/*.yml # Items, invisible VFX carrier mobs, skill scripts
└── README.md                            # Install & test commands
```

---

## 4. BetterModel VFX & `validate-pack` Conventions

- **Bone naming:** Prefix emissive/VFX groups with `glow_` and effect locators with `vfx_` (e.g., `glow_arc`, `glow_lance`, `glow_ring`, `vfx_tip`).
- **Tick alignment:** Use `snapping: 20` and keyframe times aligned cleanly to `0.05s` (`50ms`, 20 TPS).
- **100% animation-name parity:** Every `anim=<name>` referenced in `MythicMobs/Skills/*.yml` MUST match an exact animation name inside the corresponding `BetterModel/models/*.bbmodel` file. Never overwrite weapon `.bbmodel` files with legacy generators — delegate weapon generation cleanly to `build_<name>_faithful.py`.
- **End-to-end validation:**
  ```bash
  python3 tools/mc3d/bbmodel_studio.py validate-pack packs/<name>
  ```
  Must pass with **`CLEAN (0 errors, 0 warnings)`** (verifies JSON, textures, YAML syntax, BetterModel VFX presence, and skill cross-references).

---

## 5. Pitfalls & Proven Fixes Log

| Symptom / Pitfall | Root Cause | Proven Fix |
| :--- | :--- | :--- |
| Ugly/generic weapon ignoring source style | Modeled blind from text without capturing real reference images | Always fetch full-res public gallery images first via `browser` subagent; ask user to upload if blocked. |
| Side-by-side comparison looks stretched | Resized rectangular crop (`570×410`) into square (`540×540`) | Square-crop `ref_01` centered on the weapon (`side = int(rh * 0.72)`) before resizing. |
| Anime VFX blows out to flat white neon | High translucent boost (`1.18`) + strong bloom (`0.34`, low threshold) | Use dark-void violet dominance in textures, `1.03` blend boost, `lum>218/188` threshold, bloom mix `0.18`. |
| Domain VFX looks like tall corner candles | Vertical perimeter beacons overpowered the ground crown | Build low outward-flaring lotus flame petals hugging the magic circle (`ref_02`). |
| Clay render hides alpha-cutout silhouette | `if clay:` branch returned before texture alpha check | Evaluate `alpha >= 16` before applying clay shading. |
| `validate-pack` flags false missing model ID | Regex `(?:model|m)=` matched trailing `m=` inside `anim=` | Anchor regex with delimiter boundary `(?:[;{,\s])(?:model|m)=`. |
| MythicExpansion compile error on `VariableScope` / `getBukkitWorld()` | Assumed wrong MythicMobs API helper | Use `VariableStore.getEntity/setEntity(UUID, String, ...)` and `BukkitAdapter.adapt(target)`. |
| BetterModel GitHub API 404 on `master` | Default branch is `v3`, not `master` | Query `gh api repos/toxicity188/BetterModel --jq '.default_branch'` first. |
| YouTube player shows `"Video unavailable"` | Cloud browser sandbox cannot stream certain YouTube videos | Record honestly in guide/report, read title/description/comments, rely on full-res gallery images, and invite user-uploaded video frames if desired. |
