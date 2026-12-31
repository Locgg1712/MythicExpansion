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

---

## Remediation Pass (`KHAC_PHUC.md`) — 2026-12-31

- **Core `main` JAR commit:** `1b1ad1c` (`MythicExpansion-3.4.0-mc.26.x.jar`, includes `664b69f` early release / condition pre-check / `caster.mx.aura.*` lookup / ZIP inputs, `d5dfd33` `SkillMetadataImpl.deeperClone(false)` metadata isolation, and `1b1ad1c` atomic `AuraEngine.tickAll()` expiry removal).
- **Server versions:** Paper `26.3-278-3ea487e` (MC `26.3`), MythicMobs `5.14.0-SNAPSHOT-local`, BetterModel `3.10.0-SNAPSHOT-567`.
- **Static & ZIP validation:**
  - `bbmodel_studio.py validate-pack packs/watchers-shield --mc 1.21.4`: **`CLEAN (0 errors, 0 warnings)`** (40 defined, 36 referenced).
  - `resourcepack-final.zip`: **`RP_OK 16`**, 45 entries, `pack.mcmeta` dual-compatible (`pack_format: 46`, `supported_formats: [46, 98]`, `min_format: [46, 0]`, `max_format: [98, 0]`), all 16/16 `watchers_shield:skill.*` sound IDs present and OGG headers verified (`OggS`).
  - `ItemsAdder.zip`: **`IA_OK 16`**, 43 entries, single `contents/` root (no double `contents/contents/`), includes `contents/watchers_shield/resourcepack/assets/watchers_shield/sounds.json` + all 35 `.ogg` files.

### 1. JVM & Contract Test Verification (`@Tag("contract")`)
- `./gradlew quickCheck test --no-daemon`: **`BUILD SUCCESSFUL`** (includes `WatchersShieldClassPackContractTest` 5/5 PASS in XML report, `WeaponEarlyReleaseContractTest` PASS, `InlineParamsTest` sibling-depth regression PASS).
- Verified via `WeaponSkillEngine` + `AuraEngine` + `VariableResolver`:
  - `RIGHT_CLICK` early release (`releaseSkill: WS_Ward_ToggleOff`, `releaseAura: ws_ward_active`) fires **once** while keeping the 8s cooldown intact; double-click and expiry-tick races fire at most once; blocked before 8s and allowed after 8s; 2-player isolation; cancel paths (`unequip`, `drop`, `death`, `world`, `gamemode`, `quit`, `reload`) invoke `onTerminateSkill` (`WS_Ward_CancelCleanup`) with zero discharge damage.
  - `NoCool` supports the same single-use early release while active; rejected casts (`REJECTED_BY_API`) do not start cooldown.
  - `14+4*min(5,<caster.mx.aura.stacks.ws_ward_charge>)` evaluates to `14, 18, 22, 26, 30, 34, 34` while ignoring victim stacks.
  - All 16/16 shield-slot bitmasks (`0..15`) evaluate exact free shield counts (`0..4`).

### 2. Live Headless Paper `26.3-278` Verification (`WatchersShieldLiveHarness v2`)
- **Result:** **`failures=0`**, **0 ERROR / 0 Exception / 0 plugin WARN** in `logs/latest.log`.
- **T1 — 16 Shield-Slot Bitmasks & Dynamic 2-Slot Singularity:**
  - All 16/16 masks match `WS_Perihelion` (`free >= 1`) and `WS_Singularity` (`free >= 2`).
  - After spending `s1` via Perihelion (`s1Before=1.48s`), `WS_Singularity` skips `s1` (`s1After=1.45s`) and spends `s2+s3` (`s4=false`).
  - `WS_Singularity` rejected (`usable=false`) when only 1 slot is free.
  - `T1_Near5m` received 5 hits = **`52.00 VOID`** (12 + 4×10); caster healed **`280.0 -> 287.50`** (+7.50 = strictly 3 × 2.5 HP).
- **T2 — Eldritch Ward Stack-Scaled Discharge Matrix (victim holds 5 decoy stacks):**
  - 0 hits → `14.00 VOID`, 1 hit → `18.00 VOID`, 2 hits → `22.00 VOID`, 3 hits → `26.00 VOID`, 4 hits → `30.00 VOID`, 5 hits → `34.00 VOID`, 6 hits → `34.00 VOID`.
  - Every level: `hits=1`, `far=0`, `self=0`, `leftStacks=0`.
- **T3 — Ward Lifecycle & Safety:**
  - Early release fires strictly once even past tick 50 (`hits=1`).
  - External Resistance III (`amp=2, dur=140`) preserved after Ward ends early.
  - Cancel (`terminated=true`) deals `0` discharge damage.
  - Zero-target solo discharge clears `ws_ward_charge` (`leftStacks=0`).
- **T4 — Two Casters Sharing Pin ID (`ws_singularity`) + Form Swap Mid-Return:**
  - Both casters' targets received `4×10 = 40.0 VOID` independently.
  - Form swapped `WARDEN -> RIFT` mid-return; both shields returned cleanly (`hp=285.00`, +5.00 = strictly 2 × 2.5 HP).
- **T5 — Beam + Thrust + Awakening + Tracker Cleanup:**
  - `Slowness III` (`amp=2`), `b1=118.00 VOID`, `b2=102.00 VOID`, `activeTrackers=0`.

### 3. Live Fixes Uncovered During Paper `26.3-278` Testing
1. **Core `SkillMetadataImpl.deepClone()` metadata sharing (`d5dfd33`):** MythicMobs `5.14.0` `deepClone()` shared `metadata`, causing sequential sibling `mxSkill` calls to exceed nesting depth 32; fixed via `MetaSkillParameterService.cloneWithIsolatedMetadata(...)` (`deeperClone(false)`).
2. **Core `AuraEngine.tickAll()` re-entrant double `onEndSkill` (`1b1ad1c`):** Lazy expiry inside `getActiveAura()` during a sibling's `onEndSkill` (`WS_ShieldHud_Update`) caused `tickAll()` to fire `WS_ShieldReturn_Resonance` twice (+2.5 HP extra); fixed with atomic `entry.getValue().remove(aura.config.name(), aura)`.
3. **Pack timing (`WatchersShieldSkills.yml`):** Switched slot/pair/HUD dispatch to synchronous `mxSkill`, extended `ws_perihelion_cast_lock` / `ws_singularity_slot_lock` to `duration=20` with explicit removal after selector completion, and moved `mxPin{id=ws_perihelion}` before `delay 4` in `WS_Perihelion_Fire`.

### 4. Pending Live GPU Minecraft Client Checks (Not Automated on Headless Server)
- Visual rendering of `WARDEN` and `RIFT` item models (`eldritch_gauntlet`, `eldritch_gauntlet_rift`) and resource pack load log on a MC `26.3` client after clearing cache.
- In-game `/playsound watchers_shield:skill.*` and RMB audio playback.
- Screenshots of dynamic ActionBar shield HUD (`4/4` → `0/4` → `4/4`) and live player keybind interactions.
