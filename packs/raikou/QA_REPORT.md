# RAIKOU Class Pack — QA & Verification Report

## 1. Blind Visual QA Progression (Lower of 2 Independent Read-Only Critics)

All renders evaluated via real headless **Lavapipe Vulkan (`bbmodel-mcp`)** transparent renders and 20 TPS (`0.05s`) contact sheets across **2 weapons + 8 BetterModel VFX** against the storyboard references. Gate requires **Readability >= 7/10 AND Art >= 7/10**, both seamless loop checks **PASS**, and **0 release blockers**.

| Round | Critic #1 (Readability / Art) | Critic #2 (Readability / Art) | Effective Score (Lower) | Loop Seams | Verdict |
|---|---|---|---|---|---|
| **Round 1** | `3/10` / `3/10` | `3/10` / `4/10` | **`3/10` / `3/10`** | N/A (early blockers) | FAIL |
| **Round 2** | `5/10` / `4/10` (Weapons) | `7/10` / `8/10` (Motion) | **`5/10` / `4/10`** | `galaxy_aura_loop`: PASS; `voltaic_loop`: FAIL | FAIL |
| **Round 3** | `8/10` / `8/10` (Weapons, PASS) | `6/10` / `7/10` (Motion, FAIL) | **`6/10` / `7/10`** | `galaxy_aura_loop`: PASS; `voltaic_loop`: FAIL | FAIL |
| **Round 4 (Final)** | **`8/10` / `8/10`** (Weapons) | **`8/10` / `8/10`** (Motion) | **`8/10` / `8/10`** | **`voltaic_loop`: PASS; `galaxy_aura_loop`: PASS** | **PASS (0 blockers)** |

### Key Fixes Landed Across Rounds
- **Round 1 -> Round 2**: Replaced edge-on camera renders with real Lavapipe Vulkan `iso` / `three-quarter` / `front` renders + alpha silhouettes; darkened Odachi fuller and isolated emissive cutting edges; removed ground shadows from GUI icons; removed stuck `+` artifact on `vfx_raikou_slash`; replaced square rectangle with organic jagged fissure on `vfx_raikou_raijin_down`; added 4-plane star-cross prism on `vfx_raikou_galaxy_beam`.
- **Round 2 -> Round 3**: Deepened Galaxy amber-gold palette (`#92400E` / `#D97706` / `#F5B420`) with royal-violet `tsuba_galaxy_core` to eliminate light-background washout; made blade cutting edge continuous (`0.32u` wide) and aligned Kissaki tip flush at `-22.5°`; converted `paint_mitsudomoe` into a hollow 3-comma alpha cutout; refactored `voltaic_charge` orbital rings into static parent tilt bones + single-axis Y spin child bones; upgraded `vfx_raikou_raijin_ult_arm` with almond Cosmic Eye iris/pupil, broad curved Odachi, bold gold bracers, and cleave smear.
- **Round 3 -> Round 4 (Final)**: Removed edge-on `vfx_core_x` plane inside `glow_core_sphere` and switched core spin to Z-axis so `voltaic_loop` wraps seamlessly (`PASS`); flipped Z-staging of `vfx_raikou_raijin_ult_arm` so Sky Eye sits behind at `z=+22` while Divine Arm + Odachi + cleave smear + lower blade-tip X-cuts operate cleanly in foreground `-Z` (zero clipping); shrunk `vfx_raikou_abyssal_pool` debris by `2.75s` and snapped `vfx_raikou_raijin_down` ground rift/cracks to zero at `3.45s`; cleaned Unicode em-dash header glyphs in QA sheets.

### Non-Blocking Minor Polish Notes (Optional Future Pass)
- Light-theme (`#E8ECF2`) Kashira ring and Tsuba horn tips sit close to white; a subtle 1px darker lilac/violet outer rim would sharpen light-GUI contrast.
- `16px D` Odachi blade reads dimmer than the Tsuba/pommel on `#121218` dark slots.
- `vfx_raikou_raijin_down @ 3.10s (t62)` retains a faint 1px hairline before snapping cleanly to 0; `vfx_raikou_abyssal_pool @ 2.85s (t57)` has faint 1-2px specks during tail fade.
- `vfx_raikou_slash` radial wedge seams show slightly in flat-lit renders (softened by in-game emissive/bloom).
- `01_odachi_ref_vs_render.png` top-right label typo lists `BASE ODACHI` over both rows (cosmetic caption only).

---

## 2. Automated & Structural Verification Results

- **`bbmodel_studio.py validate-pack packs/raikou --profile class --mc 1.21.4 --json`**: `errors: []`, `warnings: []` (2 items, 8 BetterModel VFX, 27 skills defined, 25 referenced).
- **`tools/mc3d/bbmodel_studio.py validate-pack packs/raikou`**: `CLEAN (0 errors, 0 warnings)`.
- **`bbmodel_studio.py validate`**:
  - 8/8 VFX (`--tier vfx --target bettermodel --vfx`): **`CLEAN (0 errors, 0 warnings)`**.
  - 2/2 weapons (`--tier weapon_hd --target display --strict-rig`): **`0 errors`** (expected texel-density WARN on intentional full-width blade swatches).
- **`bbmodel-mcp` (`bbmodel_validate` + `bbmodel_validate_animations`)**:
  - **10/10 models**: `passed=True, errors=0`.
  - **8/8 VFX animation suites**: `passed=True, errors=0`.
- **Audio & Emissive Hygiene**:
  - 14 original synthesized `.ogg` Vorbis SFX files verified with `OggS` headers and registered in `resourcepack/assets/raikou/sounds.json`.
  - Base Odachi `_e.png` verified **0 yellow/gold pixels**; both Java item JSONs carry `"light_emission": 15`.
- **Gradle Build & Contract Tests (`./gradlew quickCheck test jar --no-daemon`)**:
  - **`BUILD SUCCESSFUL`** (all test suites passing, 0 failures, 0 errors, 0 skipped), including:
    - `PackContractTest`: `24/24 PASSED`
    - `RaikouPackContractTest`: `4/4 PASSED`
    - `Milestone332ShadowmancerPackContractTest`: `2/2 PASSED`
- **Distribution ZIPs (`packs/raikou/dist/`)**:
  - `raikou-resourcepack.zip` (`155,911` bytes, `24` files, `pack.mcmeta` at root).
  - `raikou-itemsadder.zip` (`11,617` bytes, `7` files, `contents/raikou/...`).
  - Zero files from `reference/` or `renders/` included in either ZIP.

---

## 3. Verification Boundaries

### Verified in This Environment
- MythicExpansion YAML schema, dual-form trigger routing, and `WeaponRegistry` loading (`RaikouPackContractTest`, `PackContractTest`).
- MythicMobs Free syntax compatibility (zero Premium, ModelEngine, MMOItems, or MythicLib dependencies).
- Blockbench 5.0 JSON validity, UV/outliner integrity, BetterModel bone naming, and 20 TPS keyframe checks (`bbmodel_studio.py` + `bbmodel-mcp`).
- Headless **Lavapipe Vulkan** 3D renders, true-alpha silhouettes, 16/32/64px shadow-free GUI icons, and 20 TPS contact strips across 4 Blind Red-Team QA rounds.
- Original `.ogg` Vorbis audio file headers (`OggS`) and distribution ZIP layouts.

### Not Yet Verified In-Game (Requires Live Server & Client)
- Runtime plugin loading and tick behavior on a live **Paper 1.21.4–26.x** server with **MythicMobs Free + MythicExpansion + BetterModel**.
- In-game Minecraft client shader/bloom rendering, `_e.png` emissive appearance under dynamic lighting, and `firstperson`/`thirdperson` hand framing.
- Live FPS/TPS profiling under multi-player combat load, audio attenuation/volume balance, and hitbox/camera-spline game-feel tuning.
