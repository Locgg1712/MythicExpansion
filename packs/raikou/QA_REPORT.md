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

### Live Paper 26.3 Server Runtime Verification (Headless Run 5)
- **Live Stack**: **Paper `26.3-280`** (`MC 26.3.0`, NMS `V26_R3`) + **MythicMobs Free `5.14.0-bc4229f5`** + **BetterModel `3.9.0`** + **MythicExpansion `3.4.0-mc.26.x`** (isolated under `/tmp/raikou-live-paper`, outside Git).
- **Boot & Registration**:
  - `MythicExpansion` enabled cleanly (`DataComponents=16/16`, `56 registered components`, `scheduler=PAPER_SINGLE_MAIN`, `BetterModel=true`, `3D DummyTracker VFX enabled`).
  - BetterModel loaded **`10/10` models (`904.524 KB`)** cleanly.
  - `mx weapon list`: `RaikouOdachi`, `RaikouOdachi_NoCool`, `RaikouOdachi_ReducedVfx` (`forms=[BASE, GALAXY]`).
  - `mx camera list`: `raikou_tenkai_ult`.
  - `mx validate`: `Scanned 6 YAML file(s), 0 skill(s), 3 weapon(s): 0 error(s), 0 warning(s).`
- **Real Bugs Caught & Fixed During Live Testing**:
  1. `ChainMissileEngine.MxChainMissileMechanic` missed `SyncMechanic` (`ThreadSafetyLevel.SYNC_ONLY`), triggering `IllegalStateException: EntityDamageByEntityEvent may only be triggered synchronously` after MythicMobs delays during `DASH_GALAXY` and `ULT`. Fixed + regression-tested in `RuntimeHotfixTest.mxChainMissileMechanicDeclaresSyncOnlyThreadSafety`.
  2. MythicMobs 5.14 `@target` overrides `SkillMetadata.getEntityTargets()` inside child hit skills (`Raikou_Slash_Confirm`, `Raikou_Slash_WaveHit`, `Raikou_DashHit`, `Raikou_GalaxySlashHit`, `Raikou_RaijinDownHit`), causing `0` damage; omitted `@target` so mechanics inherit passed targets.
  3. `@targetLocation` on `mxProjectile` in `Raikou_Slash_Hit3` threw a `TargetLocationTargeter` NPE on non-creature casters (`Couldn't execute skill 'Raikou_Slash_Hit3'`); switched to `mxProjectile{speed=2.5;gravity=0;...;useEyeDirection=true} @self`.
  4. MythicMobs 5.14 parity hardening: `cond="isLiving&&!isCaster"` (no spaces), `preventImmunity=true`, `Conditions:` blocks + 3-tick `raikou_combo_lock`, and explicit `mxOrigin{type=CASTER;forward=...} @self`.
- **Live Combat Verification (Run 5 — `RaikouTestCaster` vs 3× `1024.0f` HP Husks)**:

| Signal / Skill | `tgt1` HP | `tgt2` HP | Result |
|---|---|---|---|
| Baseline | `1024.0f` | `1024.0f` | Ready |
| `SLASH` (Hit 1) | `1024.0 -> 1006.2683` (`-17.73`) | `1024.0` | PASS |
| `SLASH` (Hit 2) | `1006.2683 -> 992.8859` (`-13.38`) | `1024.0` | PASS |
| `SLASH` (Hit 3 Wave) | `992.8859 -> 976.25635` (`-16.63`) | `1024.0 -> 1007.3704` (`-16.63`) | PASS |
| `DASH_BASE` | `976.25635 -> 947.3267` (`-28.93`) | `1007.3704 -> 978.4408` (`-28.93`) | PASS |
| `DASH_GALAXY` | `947.3267 -> 883.17` (`-64.16`) | `978.4408 -> 914.28406` (`-64.16`) | PASS |
| `VOLTAIC` | `883.17 -> 836.67` (`-46.50`) | `914.28406 -> 844.40906` (`-69.88`) | PASS |
| `ABYSSAL` | `836.67 -> 801.246` (`-35.42`) | `844.40906 -> 808.98505` (`-35.42`) | PASS |
| `STANCE` (`BASE -> GALAXY`) | `801.246` | `808.98505` | PASS (no stray dmg) |
| `GALAXY_SLASH` | `801.246 -> 781.146` (`-20.10`) | `808.98505 -> 788.8851` (`-20.10`) | PASS |
| `RAIJIN_DOWN` | `781.146 -> 689.54596` (`-91.60`) | `788.8851 -> 729.68506` (`-59.20`) | PASS |
| `ULT` (`Tenkai Raijin Galaxy`) | `689.54596 -> 535.26794` (`-154.28`) | `729.68506 -> 575.40704` (`-154.28`) | PASS |
| `STANCE` (`GALAXY -> BASE`) | `535.26794` | `575.40704` | PASS (`tgt3` final: `580.2632f`) |

- **Console Health & Leak Audit**: `TOTAL LINES: 206 | ERROR/EXCEPTION LINES: 0 | EXIT: 0`, **0 plugin/skill warnings**, `mx debug perf`: **`TPS=19.94, Throttle=1x, Profiling=ON`**, **`Resources: projectiles=0 bullets=0 tasks=0 models=0 hitboxes=0`** (only expected JVM `sun.misc.Unsafe` BetterModel Libby notice and Paper `offline-mode` notice).

---

## 3. Verification Boundaries

### Verified in This Environment
- **Live Paper `26.3-280` server runtime** with **MythicMobs Free `5.14.0` + BetterModel `3.9.0` + MythicExpansion `3.4.0-mc.26.x`** (all 10 BetterModel VFX models loaded, all 3 weapon variants & cinematic registered, all 8 combat skills + 3-hit combo verified dealing damage with 0 errors/warnings and 0 resource leaks).
- MythicExpansion YAML schema, dual-form trigger routing, and `WeaponRegistry` loading (`RaikouPackContractTest`, `PackContractTest`, `RuntimeHotfixTest`).
- MythicMobs Free syntax compatibility (zero Premium, ModelEngine, MMOItems, or MythicLib dependencies).
- Blockbench 5.0 JSON validity, UV/outliner integrity, BetterModel bone naming, and 20 TPS keyframe checks (`bbmodel_studio.py` + `bbmodel-mcp`).
- Headless **Lavapipe Vulkan** 3D renders, true-alpha silhouettes, 16/32/64px shadow-free GUI icons, and 20 TPS contact strips across 5 Blind Red-Team QA rounds.
- Original `.ogg` Vorbis audio file headers (`OggS`) and distribution ZIP layouts.

### Not Yet Verified In-Game (Requires Live Minecraft Client)
- In-game Minecraft client shader/bloom rendering, `_e.png` emissive appearance under dynamic lighting, and `firstperson`/`thirdperson` hand framing.
- Live client FPS/multi-player TPS profiling under heavy combat load, audio attenuation/volume balance, and player-perspective hitbox/camera-spline game-feel tuning.
