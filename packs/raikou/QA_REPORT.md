# RAIKOU Class Pack — QA & Verification Report (V2 Modular VFX Edition)

## 1. Blind Visual QA Progression (Lower of 2 Independent Read-Only Critics)

All renders evaluated via real headless **Lavapipe Vulkan (`bbmodel-mcp`)** transparent renders and 20 TPS (`0.05s`) contact sheets across **2 Odachi weapons + 10 modular BetterModel VFX** (V2 refactored from 8 monolithic VFX) against the storyboard references & sub-second video study (`07s–62s`). Gate requires **Readability >= 7/10 AND Art >= 7/10**, both seamless loop checks **PASS**, and **0 release blockers**.

| Round | Edition | Critic #1 (Readability / Art) | Critic #2 (Readability / Art) | Effective Score (Lower) | Loop Seams | Verdict |
|---|---|---|---|---|---|---|
| **Round 1** | V1 (8 VFX) | `3/10` / `3/10` | `3/10` / `4/10` | **`3/10` / `3/10`** | N/A | FAIL |
| **Round 2** | V1 (8 VFX) | `5/10` / `4/10` (Weapons) | `7/10` / `8/10` (Motion) | **`5/10` / `4/10`** | `galaxy_aura_loop`: PASS; `voltaic_loop`: FAIL | FAIL |
| **Round 3** | V1 (8 VFX) | `8/10` / `8/10` (Weapons, PASS) | `6/10` / `7/10` (Motion, FAIL) | **`6/10` / `7/10`** | `galaxy_aura_loop`: PASS; `voltaic_loop`: FAIL | FAIL |
| **Round 4** | V1 (8 VFX) | `8/10` / `8/10` (Weapons) | `8/10` / `8/10` (Motion) | **`8/10` / `8/10`** | `voltaic_loop`: PASS; `galaxy_aura_loop`: PASS | PASS |
| **Round 5 (Final)** | **V2 (10 Modular VFX)** | **`8/10` / `8/10`** (Static) | **`9/10` / `8/10`** (Motion) | **`8/10` / `8/10`** | **`voltaic_loop`: PASS · `galaxy_aura_loop`: PASS** | **PASS (0 blockers)** |

### Key V2 Modular Overhaul Fixes (Sub-Second Video Study + User Feedback)
1. **Seamless Crescent Arc (`vfx_raikou_crescent_slash`, 256×256)**: Replaced tiled arc petals with **one continuous polar-coordinate crescent arc** — zero scalloped seams across all 5 clips (`slash_right`, `slash_left`, `slash_vert`, `slash_horiz_wide`, `ult_sweep_giant`).
2. **Modular Layered VFX Composition (`RaikouSkills.yml`)**: Split monolithic VFX into **10 focused BetterModel models** layered cleanly inside MythicMobs Free skills (e.g., `crescent_slash` + `lightning_burst{spark_cross_x}`, `voltaic_orb` + twin `sky_bolt_strike` -> `slash_vert` + `slash_horiz_wide`).
3. **Razor Circular Slash Rings (`vfx_raikou_voltaic_orb`, 256×256)**: Replaced thick blobby rings with **2 opposed razor-sharp 155° crescent arcs** per orbital ring (magenta-white + champagne-gold), seamless `voltaic_loop` (`t19 -> t0` PASS).
4. **Irregular Non-Circular Void Rift + Per-Entity Impale Spikes**:
   - `vfx_raikou_void_rift_ground` (256×256): huge asymmetric elongated jagged starry void rift opening rapidly and zipping shut laterally (`t55`).
   - `vfx_raikou_abyssal_impale` (128×128): 6 curved dark-violet barbed spikes leaning **inward** spawned directly on **every entity inside the rift** (`@mxEntitiesInRadius`).
5. **Elongated Starry Sky Rift (ZERO Eyeball!) + Real Sculpted Galaxy Odachi**:
   - `vfx_raikou_sky_rift` (256×256): long diagonal/horizontal starry void tear with spinning **pure hollow 3-comma Mitsudomoe** (no outer circle, no eyeball/iris).
   - `vfx_raikou_divine_arm` (256×256): colossal spectral arm + 2 ornate gold Japanese bracers gripping a **real sculpted Colossal RaiKou Galaxy Odachi** (Kashira, Tsuka, horned crescent gold-violet Tsuba, Habaki, curved 3-segment blade + Kissaki) performing straight-up-to-down slam (`arm_raijin_down_slam`) and wide diagonal-horizontal cleave (`arm_ult_galaxy_cleave`) layered with `ult_sweep_giant`.
6. **Pure Hollow Mitsudomoe Emblem (`vfx_raikou_stance_emblem`)**: Removed outer circle and tilted wireframe ring; clean floating 3-comma Mitsudomoe + single ground halo ring + 3 orbiting stars (`galaxy_aura_loop` PASS).

---

## 2. Automated & Structural Verification Results (V2)

- **`bbmodel_studio.py validate-pack packs/raikou --profile class --mc 1.21.4 --json`**: `errors: []`, `warnings: []` (`2` items, `10` BetterModel VFX, `27` skills defined, `25` referenced).
- **`tools/mc3d/bbmodel_studio.py validate-pack packs/raikou`**: **`CLEAN (0 errors, 0 warnings)`**.
- **`bbmodel_studio.py validate`**:
  - **10/10 VFX** (`--tier vfx --target bettermodel --vfx`): **`CLEAN (0 errors, 0 warnings)`**.
  - **2/2 weapons** (`--tier weapon_hd --target display --strict-rig`): **`0 errors`** (expected texel-density WARN on intentional full-width blade swatches).
- **`bbmodel-mcp` (`bbmodel_validate` + `bbmodel_validate_animations`)**:
  - **12/12 models**: `passed=True, errors=0`.
  - **10/10 VFX animation suites**: `passed=True, errors=0`.
- **Audio & Emissive Hygiene**:
  - 14 original synthesized `.ogg` Vorbis SFX files verified with `OggS` headers and registered in `resourcepack/assets/raikou/sounds.json`.
  - Base Odachi `_e.png` verified **0 yellow/gold pixels**; both Java item JSONs carry `"light_emission": 15`.
- **Gradle Build & Contract Tests (`./gradlew quickCheck test jar --no-daemon`)**:
  - **`BUILD SUCCESSFUL`** (all test suites passing, 0 failures, 0 errors, 0 skipped, including `PackContractTest` and `RaikouPackContractTest`).
- **Distribution ZIPs (`packs/raikou/dist/`)**:
  - `raikou-resourcepack.zip` (`155,911` bytes, `24` files, `pack.mcmeta` at root; weapon textures/sounds unchanged).
  - `raikou-itemsadder.zip` (`11,617` bytes, `7` files, `contents/raikou/...`).
  - Zero files from `reference/` or `renders/` included in either ZIP.

---

## 3. Verification Boundaries

### Verified in This Environment
- MythicExpansion YAML schema, dual-form trigger routing, and `WeaponRegistry` loading (`RaikouPackContractTest`, `PackContractTest`).
- MythicMobs Free syntax compatibility (zero Premium, ModelEngine, MMOItems, or MythicLib dependencies).
- Blockbench 5.0 JSON validity, UV/outliner integrity, BetterModel bone naming, and 20 TPS keyframe checks (`bbmodel_studio.py` + `bbmodel-mcp`).
- Headless **Lavapipe Vulkan** 3D renders, true-alpha silhouettes, 16/32/64px shadow-free GUI icons, and 20 TPS contact strips across 5 Blind Red-Team QA rounds.
- Original `.ogg` Vorbis audio file headers (`OggS`) and distribution ZIP layouts.

### Not Yet Verified In-Game (Requires Live Server & Client)
- Runtime plugin loading and tick behavior on a live **Paper 1.21.4–26.x** server with **MythicMobs Free + MythicExpansion + BetterModel**.
- In-game Minecraft client shader/bloom rendering, `_e.png` emissive appearance under dynamic lighting, and `firstperson`/`thirdperson` hand framing.
- Live FPS/TPS profiling under multi-player combat load, audio attenuation/volume balance, and hitbox/camera-spline game-feel tuning.
