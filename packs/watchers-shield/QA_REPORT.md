# QA Report — `[Class Pack] The Watcher's Shield`

**Branch:** `example/the-watchers-shield` (rebased cleanly onto `main` @ `3e88120`)  
**Stack (Zero-Premium):** Paper `26.3-278-3ea487e` (MC `26.3`) · MythicMobs Free `5.14.0-SNAPSHOT-local` · BetterModel `3.10.0-SNAPSHOT-567` (MIT) · MythicExpansion `3.3.1-mc.26.x` · Vanilla `item_model` (`1.21.4+`) + ItemsAdder `4.x`

---

## 1. Pack Inventory & Structural Validation

### 3D Weapon Models (Blockbench `5.0`, Java `item_model`, `256×256` @ `3.0 px/u`)
| Model | Cubes | Groups | Atlas Usage | `mc_lint` |
| --- | ---: | ---: | --- | --- |
| `models/eldritch_gauntlet.bbmodel` (`WARDEN`) | 30 | 6 | `y_end=201/256` | Clean (`0 errors / 0 warnings`) |
| `models/eldritch_gauntlet_rift.bbmodel` (`RIFT`) | 36 | 9 | `y_end=215/256` | Clean (`0 errors / 0 warnings`) |

### 6 BetterModel VFX Rigs (`512×512` RGBA + `_e.png`, `20 TPS` keyframe snap)
| Model | Cubes | Bones | Anims | BetterModel `3.10.0` |
| --- | ---: | ---: | ---: | --- |
| `BetterModel/models/ws_vfx_shields.bbmodel` | 32 | 18 | 4 | `ModelRenderer` OK |
| `BetterModel/models/ws_vfx_perihelion.bbmodel` | 19 | 6 | 2 | `ModelRenderer` OK |
| `BetterModel/models/ws_vfx_ward.bbmodel` | 15 | 5 | 2 | `ModelRenderer` OK |
| `BetterModel/models/ws_vfx_singularity.bbmodel` | 13 | 13 | 1 | `ModelRenderer` OK |
| `BetterModel/models/ws_vfx_lurker_beam.bbmodel` | 33 | 9 | 1 | `ModelRenderer` OK |
| `BetterModel/models/ws_vfx_awakening.bbmodel` | 34 | 15 | 1 | `ModelRenderer` OK |

### Audio & Distribution Bundles
- **Audio:** 35 synthesized `.ogg` layers (`resonance`, `perihelion`, `ward`, `singularity`, `lurker`, `rift`, `awakening` × 5 layers, `theme="void"`) + `sounds.json`.
- **`resourcepack-final.zip`:** `45` files · `238,176` bytes (`pack.mcmeta` at root, `items/eldritch_gauntlet.json`, `items/eldritch_gauntlet_rift.json`).
- **`ItemsAdder.zip`:** `7` files · `20,829` bytes (`contents/watchers_shield/...`).
- **`bbmodel_studio.py validate-pack packs/watchers-shield --profile class --mc 1.21.4 --json`:**
  - `items: 2`, `bettermodel_vfx: 6`, `skills_defined: 26`, `skills_referenced: 25`
  - **`errors: []` · `warnings: []`**

---

## 2. Blind 2-Judge Visual QA (`R1 → R2 → R3`)

*Hard rule: **Readability** and **Art** scored strictly separately (`0–10`), never averaged or combined; gate is always the **lower judge**. Judges inspected strictly the 15 rendered PNGs in `packs/watchers-shield/renders/` with zero access to source/config/model files.*

### Final Round 3 Scores (Both Judges + Lower-Judge Gate)
| Category | `WS-R3-A` (R / A) | `WS-R3-B` (R / A) | **Lower Gate (R / A)** |
| --- | :---: | :---: | :---: |
| **1. Gauntlet 3D & Forms** | 8.5 / 8.0 | 7.8 / 7.9 | **7.8 / 7.9** |
| **2. Tower Shields & Rift Ripper VFX** | 8.5 / 8.2 | 8.3 / 8.2 | **8.3 / 8.2** |
| **3. Perihelion & Eldritch Ward VFX** | 8.3 / 7.8 | 7.7 / 7.6 | **7.7 / 7.6** |
| **4. Singularity & Lurker Beam VFX** | 8.8 / 8.2 | 8.4 / 8.0 | **8.4 / 8.0** |
| **5. Awakening Eye Ultimate & Cohesion** | 8.8 / 8.6 | 8.6 / 8.4 | **8.6 / 8.4** |

- **Judge Verdicts:** `WS-R3-A`: **Ready (~82–85%)** · `WS-R3-B`: **Ready (~80–83%)**

### Lower-Judge Progression (`R1 → R2 → R3`, Readability / Art)
| Category | R1 Lower (R / A) | R2 Lower (R / A) | R3 Lower (R / A) | Gain (`R1 → R3`) |
| --- | :---: | :---: | :---: | :---: |
| 1. Gauntlet 3D & Forms | 6.0 / 5.5 | 6.5 / 6.0 | **7.8 / 7.9** | **+1.8 R / +2.4 A** |
| 2. Tower Shields & Rift Ripper VFX | 6.5 / 6.0 | 6.5 / 7.0 | **8.3 / 8.2** | **+1.8 R / +2.2 A** |
| 3. Perihelion & Eldritch Ward VFX | 6.2 / 4.8 | 7.2 / 6.0 | **7.7 / 7.6** | **+1.5 R / +2.8 A** |
| 4. Singularity & Lurker Beam VFX | 7.2 / 5.3 | 7.6 / 7.0 | **8.4 / 8.0** | **+1.2 R / +2.7 A** |
| 5. Awakening Eye Ultimate & Cohesion | 6.8 / 4.9 | 8.0 / 7.8 | **8.6 / 8.4** | **+1.8 R / +3.5 A** |

*Key upgrades driven by Blind QA:* fixed `1st-Person Righthand` framing (`CLEAR 0.0%`), stepped crown & unified wrist cuff (no stubby feet), recessed eye + bolder dark slit in 3/4 views, jagged Rift plasma fissures + `C0`/`K` snow border + 2-tier spire (no polka dots / stray specks), replaced swimming-pool caustic wall with cosmic void-indigo/violet/cyan/amber Watcher rune bands, bespoke gold-crowned Awakening ring + 3D almond Watcher Eye housing + vertical energy conduits + anchored bolts + zero `0.20s` Catmull-Rom overshoot specks, diamond Watcher Eye core rune cube for Singularity, forming Lurker muzzle ring + 3 shaft pulse collars + tip starburst flare, thickened slanted shields with cross-planed blades and `45°`-stepped orbit frames.

---

## 3. Core Runtime Bugfix Landed on `main` (`3e88120`)

Live Paper `26.3-278` testing uncovered a genuine core bug in MythicExpansion:
- **`MxEntitiesNearPinTargeter`** previously called `engine.getLocation(pinId)` (global scope only), making every default caster-scoped transient `mxPin` invisible to `@mxEntitiesNearPin` (causing `0` hits in `Singularity` and `Awakening`).
- **Fix committed & pushed to `origin/main` (`3e88120`):**
  - `src/main/java/dev/mythicexpansion/modules/pin/MxEntitiesNearPinTargeter.java`: resolve owner-scoped pins first via `engine.getLocationForOwner(ownerId, pinId)` (falling back to global), enforce spherical radius, `includeCaster`, and inline `cond=` evaluation via `TargeterConditionEvaluator`.
  - `src/main/java/dev/mythicexpansion/core/integration/MythicMobsComponentRegistrar.java`: pass `plugin.getTargeterConditionEvaluator()`.
  - `src/test/java/dev/mythicexpansion/MythicMobs514CompatibilityFixTest.java`: added headless regression test covering owner-scoped override, global fallback, `includeCaster`, and `cond=` parsing.

---

## 4. Automated & Live Paper `26.3-278` Test Results

### Gradle JUnit Suite (`./gradlew test --no-daemon`)
- **`57` test files · `318` tests · `0` failures · `0` errors · `0` skipped** (`BUILD SUCCESSFUL`).
- Includes all 3 tests in `WatchersShieldClassPackContractTest`:
  - `loadsWatchersShieldWithBothFormsAllSixTriggersAndItemsAdderIds()` — PASS
  - `validatesWatchersShieldPackWithZeroPackValidatorErrors()` — PASS
  - `noWhitespaceInsideBracesAndNoAtTargetOnAoECallbacks()` — PASS

### Live Paper `26.3-278` Runtime Verification (`WatchersShieldLiveHarness`)
- **Result:** **`43/43 PASS · failures=0`** (`22` integration checks + `21` gameplay assertions)
- **BetterModel `build.zip`:** `1.2 MB` fresh compile, all 6 `ws_vfx_*.bbmodel` loaded as `ModelRenderer`
- **Server `logs/latest.log`:** **`0` `ERROR` / `Exception` / `FATAL` lines**

| Suite | Skill(s) Verified | Key Live Paper Assertions | Status |
| --- | --- | --- | :---: |
| Integration | All 2 items, 6 VFX, 8 top-level skills | Plugins enabled, `BetterModelBridge.isAvailable()=true`, 6 `ModelRenderer`, `WeaponRegistry`, `MythicItem`, 8 `WS_*` skills | **22/22 PASS** |
| **T1** | `WS_Perihelion` + `WS_ShieldReturn_Resonance` | Slots 1 & 2 spent (`s1=true, s2=true`), `2×12 = 24.00 VOID` at `5m`, `far 15m = 0`, caster healed `280.0 → 285.00 HP` (`+5.0`) on return | **PASS** |
| **T2** | `WS_EldritchWard` | `ws_ward_active` + Resistance, `onDamagedSkill` charged `ws_ward_charge` (`stacks=1`), toggle discharge `14.00 VOID` at `3.5m`, `far 15m = 0` | **PASS** |
| **T3** | `WS_Singularity` | Owner-scoped `mxPin` + `@mxEntitiesNearPin`: `4×10 = 40.00 VOID` pulses, Slowness applied, `far 16m = 0` | **PASS** |
| **T4** | `WS_GazeOfTheLurker` | Piercing `mxRaytrace` (single hit via `WS_Lurker_Hit`, `damage=0` on ray): `beam_1 (6m) = 36.00 VOID`, `beam_2 (14m) = 36.00 VOID`, `off_axis = 0` | **PASS** |
| **T5** | `WS_RiftRipper_Toggle` + `WS_RiftRipper_Thrust` | Form toggle `WARDEN → RIFT → WARDEN`, thrust `16.00 VOID` at `4m`, `far 15m = 0` | **PASS** |
| **T6** | `WS_Awakening` | Slowness III (`amp=2`), `3×22 = 66.00 VOID` salvos at `6m`, `far 20m = 0`, BetterModel trackers `1` (`t+14`) → **`0` leaked (`t+110`)** | **PASS** |

*Note on live harness determinism:* `T4` spawns adult zombie dummies (`setAdult()`) with `setAI(false)` on caster/targets so random baby-zombie hitboxes (`0.975m < startYOffset=1.2`) and idle head-turns during the `8`-tick windup do not skew ray alignment.

---

## 5. Honest Similarity & Verification Boundary

| Layer | Estimated Readiness | Verification Status |
| --- | :---: | --- |
| **Combat Mechanics / Triggers / Damage / Auras / Pins / Forms** | **~90–95%** | **Verified live** on Paper `26.3-278` (`43/43 PASS`, `0` errors) |
| **3D Weapon & 6 BetterModel VFX Static/Contact-Sheet Visuals** | **~80–85%** | **Verified** via Blind 2-Judge R3 (`WS-R3-A: 82–85%`, `WS-R3-B: 80–83%`, all lower-judge scores `>= 7.6`) & BetterModel `build.zip` (`1.2 MB`) |
| **Audio Synthesis (`35 .ogg` + `sounds.json`)** | **~75–85%** | **Packaged & validated** structurally (not audibly mixed in a live client) |
| **Live GPU Minecraft Client (Shaders / Bloom / FPS / Swing Feel)** | *Not Yet Verified* | Requires running a real Minecraft `1.21.4+`/`26.x` client with `resourcepack-final.zip` + BetterModel pack against Paper |

### Minor Optional Follow-Ups (Non-Blocking)
- Align the gauntlet's square `||` eye more closely with the curved almond eye motif on the tower shields and Awakening Eye.
- Show horizontal pose orthos on `ws_vfx_rift_sheet.png` and remove the rest-pose projectile cone clutter from `ws_vfx_perihelion_sheet.png`'s top row.
- Further refine `16×16` GUI icon contrast and test live shader bloom / audio volume balance on a GPU Minecraft client.
