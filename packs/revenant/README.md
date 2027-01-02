# [Class Pack] Revenant — Zero-Premium Edition

Original Minecraft RPG class pack inspired by Revenant (MCModels Class Pack 04), rebuilt from scratch for the **zero-premium** stack:

- **Paper 26.3** (Java 25, DataComponents 16/16)
- **MythicExpansion 3.4.0-mc.26.x**
- **MythicMobs Free 5.14.0** (zero MythicMobs Premium placeholders/math in numeric fields)
- **BetterModel 3.9.0** (`V26_R3`, 6 Generic `.bbmodel` rigs + VFX)
- **Vanilla Resource Pack (`item_model`)** **OR** **ItemsAdder 4.x (`modern`)**

No dependency on ModelEngine, MythicMobs Premium, MMOItems, or MythicLib.

---

## Contents (`packs/revenant/`)

| Path | Description |
| --- | --- |
| [`models/revenant_spear.bbmodel`](models/revenant_spear.bbmodel) | Editable Java Block/Item weapon (`28` cubes, `[-16, 32]`, `128×128` atlas + selective `_e.png`) |
| [`models/revenant_spear_native.json`](models/revenant_spear_native.json) | Native Java Block JSON exported via `bbmodel-mcp` (`version: 1.21.6`) |
| [`models/abyssal_entity.bbmodel`](models/abyssal_entity.bbmodel) | Floating dark-stone wraith (`45` cubes, `7` bones, `7` clips: `idle`, `spawn`, `slash_finisher`, `dark_rush`, `shadow_blade`, `cataclysm_throw`, `death`) |
| [`models/revenant_vfx_shadow_slash.bbmodel`](models/revenant_vfx_shadow_slash.bbmodel) | Dual-locked crescent sweep arc + 4-point star flares (`slash_lr`, `slash_rl`, `slash_heavy`) |
| [`models/revenant_vfx_dark_rush.bbmodel`](models/revenant_vfx_dark_rush.bbmodel) | 6 yaw-fanned vertical claw ribbons + trailing smoke (`rush_wave`) |
| [`models/revenant_vfx_shadow_blade.bbmodel`](models/revenant_vfx_shadow_blade.bbmodel) | Open 3D spherical vortex cage + 5-hit X-cross beam core (`vortex_5hit`) |
| [`models/revenant_vfx_cataclysm_dome.bbmodel`](models/revenant_vfx_cataclysm_dome.bbmodel) | Ground telegraph ring + 6 meridian arches anchored to 6 hex crack-rune nodes (`dome_erupt`) |
| [`models/revenant_vfx_giant_spear.bbmodel`](models/revenant_vfx_giant_spear.bbmodel) | 2.3× mirrored clone of `revenant_spear` plunging at 45° + impact shock ring (`spear_throw`) |
| `BetterModel/models/*.bbmodel` | Drop-in BetterModel folder (6 Generic models) |
| `MythicExpansion/weapons/revenant_spear.yml` | `RevenantSpear` and `RevenantSpear_NoCool` definitions |
| `MythicExpansion/cinematics/revenant_showcase.yml` | Optional `mxCamera` Catmull-Rom spline (`revenant_abyss_intro`) |
| `MythicMobs/Items/RevenantItems.yml` | MythicMobs item definitions |
| `MythicMobs/Skills/RevenantSkills.yml` | Single 20 TPS combat clock skills + reduced-effects ultimate profile |
| `MythicMobs/Mobs/RevenantVfxMobs.yml` | Bonus boss showcase: `RevenantLord` (`WITHER_SKELETON`, 520 HP) |
| `audio_staging/assets/revenant/` | 20 custom mono 44.1 kHz Vorbis `.ogg` clips + `sounds.json` (theme `void`) |
| `resourcepack/` & `resourcepack-final.zip` | Vanilla resource pack with `pack.mcmeta` at root and merged `sounds/` |
| `ItemsAdder/` & `dist/r03/ItemsAdder.zip` | ItemsAdder 4.x `modern` config + bundled audio namespace |
| `dist/r03/` | Final validated delivery bundle (`validate-pack --profile class` 0 errors / 0 warnings) |
| `generators/build_revenant_spear.py` | Reproducible spear generator |
| `generators/build_revenant_models.py` | Reproducible BetterModel entity + 5 VFX generator |

---

## Single 20 TPS Combat Clock

| Trigger | Skill | Cooldown | Telegraph / Release | Active Hit Tick(s) | Recovery |
| --- | --- | --- | --- | --- | --- |
| `LMB` (Hit 1–2) | `Revenant_ShadowSlash` (`Hit1` / `Hit2`) | `0.40s` | `0–1t` / `2t` | `3t` (`0.15s`) | `9t` (`0.45s`) |
| `LMB` (Hit 3) | `Revenant_ShadowSlash_Hit3` (150% dmg) | `0.40s` | `0–2t` / `3t` | `4t` (`0.20s`) | `12t` (`0.60s`) |
| `RMB` | `Revenant_DarkRush` | `4.5s` | `0–2t` / `3t` | `4t, 7t, 10t` (`f=2.5, 5.5, 8.5`) | `17t` (`0.85s`) |
| `Shift+LMB` | `Revenant_ShadowBlade` | `7.0s` | `0–2t` / `3t` | `3t, 6t, 9t, 12t, 15t` | `20t` (`1.00s`) |
| `Shift+RMB` | `Revenant_AbyssCataclysm` | `18.0s` | hover `0–8t` / throw `8–11t` | spear `11t` · dome `15t` · burst `20t` | `48t` (`2.40s`) |

Reduced-effects profile: `Revenant_AbyssCataclysm_Reduced` (preserves exact damage ticks and hitbox radii while trimming secondary bursts).

---

## Installation

### 1. Server Plugins
Copy from `packs/revenant/dist/r03/` into your server's `plugins/` folder:

- `BetterModel/models/*.bbmodel` → `plugins/BetterModel/models/`
- `MythicMobs/Items/RevenantItems.yml` → `plugins/MythicMobs/Items/`
- `MythicMobs/Skills/RevenantSkills.yml` → `plugins/MythicMobs/Skills/`
- `MythicMobs/Mobs/RevenantVfxMobs.yml` → `plugins/MythicMobs/Mobs/`
- `MythicExpansion/weapons/revenant_spear.yml` → `plugins/MythicExpansion/weapons/`
- `MythicExpansion/cinematics/revenant_showcase.yml` → `plugins/MythicExpansion/cinematics/`

Then reload:

```text
/mm reload
/bm reload
/mx reload
/mx validate
```

### 2. Resource Pack (choose one)
- **Vanilla `item_model` (no ItemsAdder):** Distribute `packs/revenant/dist/r03/resourcepack-final.zip` (`pack.mcmeta` at zip root, includes all 20 `.ogg` Vorbis files and `sounds.json`).
- **ItemsAdder 4.x (`modern`):** Extract `packs/revenant/dist/r03/ItemsAdder.zip` into `plugins/ItemsAdder/`, then run `/iazip`.

### 3. In-Game Test Commands

```text
/mx weapon give RevenantSpear
/mx weapon give RevenantSpear_NoCool
/mm mobs spawn RevenantLord
/mx camera play revenant_abyss_intro <player>
```

---

## Verification Matrix

- **Static / Structural QA (`dist/r03`):**
  - `bbmodel-mcp` `bbmodel_validate`: **7/7 models, 0 errors** (`revenant_spear`, `abyssal_entity`, 5 VFX)
  - `bbmodel-mcp` `bbmodel_validate_animations`: **6/6 animated models, 0 errors**
  - `bbmodel_studio.py validate`: **5/5 VFX CLEAN (0 errors, 0 warnings)**
  - `blockbench-texture-artist/scripts/check_z_fighting.py --hz 0` (legacy 4.10 export): `revenant_spear` **`coplanar=0, opposing_contact=0, near_parallel=1`**; `abyssal_entity` **`coplanar=0, near_parallel=2, opposing_contact=2`**
  - `bbmodel_studio.py validate-pack dist/r03 --profile class --mc 1.21.4`: **`errors: [], warnings: []`**
  - `mythic-validation/scripts/audit.py dist/r03/MythicMobs --review`: **`0 errors, 0 warnings`**
  - Gradle `./gradlew test --no-daemon`: **BUILD SUCCESSFUL**
- **Blind Visual QA (2 independent read-only critics, lower score governs):**
  - Round 1 (v2/v3): Critic #1 **Readability 4/10, Art 4/10** · Critic #2 **Readability 1/10, Art 1/10** → Lower: **1/10 · 1/10**
  - Round 2 (v5): Critic #1 **Readability 5/10, Art 5/10** · Critic #2 **Readability 4/10, Art 4/10** → Lower: **4/10 · 4/10**
  - Round 3 (v6 / `dist/r03`): Critic #1 **Readability 7/10, Art 7/10** · Critic #2 **Readability 6/10, Art 7/10** → Lower: **Readability `6/10` (≥ 6 ✅), Art `7/10` (≥ 7 ✅)**
  - *Known minor polish opportunities (non-blocking):* `vfx_giant_spear @ 2.40s` end-frame scale/auto-zoom separation between shock ring (`y=1.4`) and shrunk spear (`y=-2.0`), `vfx_shadow_blade @ 0.45/0.60s` edge-on single-plane beam, adding extra volume/distinction to `slash_heavy` vs `slash_lr`, and adding brighter inner smoke fill on `dark_rush` for night contrast.
- **Headless Paper 26.3 Runtime Test (`mc-test-server`, `dist/r03`):**
  - `mm reload`: 0 warnings, 0 errors (0 `mx.param` warnings)
  - `bm reload`: compiled `BetterModel/build.zip` (`874K`) on `V26_R3`
  - `mx validate`: `Scanned 6 YAML file(s), 0 skill(s), 2 weapon(s): 0 error(s), 0 warning(s).`
  - `mx weapon list`: `RevenantSpear` & `RevenantSpear_NoCool` registered
  - `mm mobs spawn RevenantLord 1 world,0,-60,0`: spawned cleanly with 0 exceptions
- **Unverified (environment limit):**
  - No live graphical Minecraft client session exists inside this headless Linux VM; real in-game FOV, hand alignment, lightmap 0–15, shader/bloom/mipmap bleeding, emissive rendering, dynamic Z-fighting, hit-flash/knockback sync, and live player audio mix still require a quick smoke test on a desktop Minecraft 26.3 / 1.21.4+ client.
