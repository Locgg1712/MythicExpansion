# Phase 1 QA Report — Outer Gods Classes: The Threadweaver of Crawling Chaos

**Pack path:** `packs/threadweaver-of-crawling-chaos/`  
**Date:** 2026-12-30  
**Target MC version (item delivery pack):** `1.21.4`  
**Overall Phase 1 Verdict:** **PASS** (All automated gates green + **12/12 assets locked & passing** independent 2-judge blind visual QA with `0 BLOCKER` and `Silent-Playback: PASS` on both judges through Round 20)

> **Headless-Only Verification Boundary**  
> All geometry, UV, animation, item-pack, emissive-mask, display-transform, and blind visual checks in this report were executed **headlessly** (`bbmodel_studio.py`, `bbmodel-mcp` JSON-RPC, software multi-angle rasterizer, standalone HTML viewer, and blind visual review of rendered PNG sheets). **Live Minecraft / Paper server runtime loading, BetterModel in-game playback, ItemsAdder reload, and in-client shader/bloom testing have NOT been performed.**

---

## 1. Deliverables & SHA-256 Manifest

### 1.1 Blockbench Models (12 `.bbmodel`)

| File | Bytes | Cubes | Bones | Anims | Locked Round | BetterModel Sync | SHA-256 |
| --- | ---: | ---: | ---: | ---: | :---: | :---: | --- |
| `models/tw_weapon_athame.bbmodel` | 49,633 | 39 | 9 | 0 | R19 | N/A (item) | `2cf8e9657895f756ca0f91a02c9e11c23433ed2cea01da46376c94a16817ad21` |
| `models/tw_cosmetic_witch_hat.bbmodel` | 21,733 | 15 | 4 | 0 | R11 | N/A (cosmetic) | `a0e1e4c0fb48d3274155499b236991703e00964eaf981e6bebe7040e5d635b19` |
| `models/tw_vfx_athame_idle.bbmodel` | 80,116 | 40 | 15 | 1 | R20 | MATCH | `5d38d9a06c736e60a0cf494d657803db0252341cad652783b82b277e8be1dd1c` |
| `models/tw_vfx_thread_halo.bbmodel` | 55,576 | 26 | 9 | 2 | R10 | MATCH | `ff74af2a3c39b6d7268544dc5924d7b208fc5bb87faee12a62104d6b79cb7fbf` |
| `models/tw_vfx_sigil_scroll.bbmodel` | 58,368 | 18 | 13 | 2 | R10 | MATCH | `dd24937ef18403e76e55d49a95431238214382d462aed2857c2fc0cad86fd320` |
| `models/tw_vfx_crow_hex.bbmodel` | 96,177 | 38 | 19 | 3 | R10 | MATCH | `9eea495bbbcf291c2bebb10d634e0e887d7f2e30bf2121fbe5c91e479d3ff7eb` |
| `models/tw_vfx_eldritch_elixirs.bbmodel` | 159,529 | 65 | 22 | 5 | R10 | MATCH | `2cde43650db13583bdbde68fd5cfe7a310723c687eb039d83911cd44a83047e1` |
| `models/tw_vfx_doomspike.bbmodel` | 97,098 | 34 | 11 | 3 | R10 | MATCH | `9e00d5504b302d071cf2c91593db277a7c5fe09ce7f58291e9b86366b36e445b` |
| `models/tw_vfx_circle_wings.bbmodel` | 53,091 | 9 | 10 | 3 | R10 | MATCH | `e13e53760e6ecdea9a900f0eae40428c8dba1ffbeab657b9a64b3652f6b5f617` |
| `models/tw_vfx_abyssal_crucible.bbmodel` | 138,075 | 42 | 18 | 3 | R10 | MATCH | `54272e90fcd50cf557a9fa19abfcf8c6f3b83ffa2fcf5556c7869f7f01baae7a` |
| `models/tw_vfx_spell_circle.bbmodel` | 78,429 | 37 | 8 | 3 | R10 | MATCH | `ad3a8c54b715c65189416888c2fbcadc925aaecefcf09a012a00b95d217f154e` |
| `models/tw_vfx_outer_god.bbmodel` | 135,821 | 57 | 15 | 3 | R11 | MATCH | `6de6869496ad426bea3ed2b795c38e4e2e5e61d3f156dce25c51845c5c89133f` |

`BetterModel/models/` verification: **10/10** `tw_vfx_*.bbmodel` files are byte-for-byte SHA-256 identical (`bm_mism=0`).

### 1.2 Java Item Export & Delivery Bundles (with 8-frame `.mcmeta` Animated Blink & Blood Filmstrip)

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `models/tw_weapon_athame.json` | 43,800 | `b5dc85a8ba432ff3ebdd9613611f713c1ac6c481549858327d5b6d718b1be0ee` |
| `item_delivery_r01/resourcepack.zip` | 18,971 | `106c62b0b7218bf08986c46db6d9262ebbafeb8e667d8b1c0634ce34d46c57af` |
| `item_delivery_r01/ItemsAdder.zip` | 18,866 | `e19330c7190343aac83b8814a2d2bfcff1fdfd9a2ee90259c8f6f39debc82269` |

### 1.3 Skill Icons (8 PNGs, `32×32`)

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `textures/icons/icon_abyssal_crucible.png` | 730 | `4b144f4179cd5a6724e91adefde6eea27dd4c9d0b4017360fe284cce41c43de2` |
| `textures/icons/icon_crow_hex.png` | 731 | `604b9f695a5c782809f1e5c0df40e9f05c9f0c8995ef87e4a2f25e9c9a6dfcd0` |
| `textures/icons/icon_doomspike.png` | 599 | `5e91d0f7216ad4d6c0061d874ca9ab82ab062b8eccac9d9430cb0cffdbfe9b25` |
| `textures/icons/icon_eldritch_elixirs.png` | 703 | `1b3b11d65a5cc82930404ab2a480dbd405c417eed6e7e4f59e4a69b5d60706a8` |
| `textures/icons/icon_eye_seal_athame.png` | 464 | `4b8daec474018fda79fbe2d6ca33ba8d2a58835d6ac6ca741dbf5fc74d54373b` |
| `textures/icons/icon_sigil_volley.png` | 696 | `ea12afe5c11cc9f580badba763d5d82fd784cfd6384e19d70933591d06645d0b` |
| `textures/icons/icon_spell_circle.png` | 686 | `70c84210845f59f35a9672cc200969db33799bacfd0cc898259fff2ab99d21f` |
| `textures/icons/icon_thread_passive.png` | 776 | `5e4501bb156f862d719f0690a1d075f1d335717e320cda8ae40686caf365b173` |

### 1.4 Supporting Documentation & Renders

- `models/cube_coordinates.md` & `models/cube_coordinates.json`
- `renders/threadweaver_3d_viewer.html`
- `renders/*.png` (**29** rendered QA, action-progression, blink `.mcmeta` filmstrip, clay silhouette, emissive mask, display transform, icon, and Night/Daylight comparison sheets)
- `qa/validation_summary.json`

---

## 2. Automated QA Summary (Round 20 Final)

| Gate | Command / Tool | Result | Notes |
| --- | --- | --- | --- |
| Geometry & Schema | `bbmodel_studio.py validate` | **PASS (12/12 `rc=0`, `err=0`)** | **10/10 VFX models: `0 warnings`.** Minor advisories only on `tw_weapon_athame` (`warn=1`) and `tw_cosmetic_witch_hat` (`warn=3`). |
| Headless MCP Validation | `bbmodel-mcp` (`bbmodel_validate` + `bbmodel_validate_animations`) | **PASS (12/12 + 10/10)** | `val_err=0` on all 12 models; `anim_err=0` on all 10 animated VFX models. |
| Item Delivery Pack | `bbmodel_studio.py validate-pack item_delivery_r01 --profile item --mc 1.21.4` | **CLEAN (0 errors, 0 warnings)** | Both `resourcepack.zip` and `ItemsAdder.zip` include 8-frame `.png.mcmeta` animated blink & blood textures. |
| Independent Group Hierarchy | Outliner assertion (`tw_weapon_athame`, `tw_vfx_athame_idle`) | **PASS** | `rear_wing_left` and `rear_wing_right` are independent top-level sibling groups under `root` (NOT inside `blade` / `blade_grp`). |
| 1st-Person Sightline | `display_qa` (`firstperson_righthand`) | **CLEAR (0.0%)** | Zero crosshair occlusion. |
| BetterModel Sync | SHA-256 check | **PASS (10/10 match)** | `bm_mism=0`. |
| Git Hygiene | `git status -s` | **PASS** | Only `?? packs/threadweaver-of-crawling-chaos/` untracked; zero tracked repo files modified; no Phase 2 MythicMobs YAML created. |

---

## 3. Summary of User-Requested Visual Revisions (R11–R20)

- **`tw_cosmetic_witch_hat` (R11 locked):** Replaced overly bright red with a muted 6-tone dark-wine/burgundy velvet tonal ramp (`#1a060e → #c95872`, crisp `đậm → nhạt → đậm` gradation), preserving the round brim.
- **`tw_vfx_outer_god` (R11 locked):** Rebuilt blocky head into a sculpted deer skull with elongated snout & twin dark oval nostrils, backward-swept two-tone stag antlers (`antlers_l`/`antlers_r`, `rotation=[26,0,0]`), layered dark-plum feathered cloak & plume flaps, and jagged cream-tan feather shawl.
- **`tw_weapon_athame` (R19 locked):**
  - **Upward-flicked bat-style Rear Blade Wings:** Replaced side-protruding wings with `16×18` bat-style wings strictly behind the blade (`+X`), separated into independent sibling groups `rear_wing_left` & `rear_wing_right` flaring symmetrically via `Ry(∓45°)` with crisp warm bronze outer bone bar, scalloped crimson-magenta membrane, and solid 3D tapered thickness.
  - **Large bulging 3D square eye:** Replaced recessed eye with a `4.5×4.5u` glowing square eye block protruding `+0.50u` past the bronze frame on both sides (`red → orange → cream-yellow` rim + protruding dark square pupil).
  - **Animated `.mcmeta` blink + blood:** 8-frame Java filmstrip closing cleanly into a glowing `#ffe27a` golden slit (`Frame 5`) plus non-wrapping drifting/pulsing S-curve crimson blood plume & droplets strictly on the `-X` front/underside.
  - **Fixed inverted blade edge gradient (R16):** Oriented `paint_blade_edge_plane` so the `-X` front edge facing the blood plume glows luminous coral-crimson (eliminating all dark maroon bars behind the wisps).
- **`tw_vfx_athame_idle` (R20 locked):** Reuses `tw_weapon_athame`'s exact pixel-art sprites and translated geometry for **1:1 parity** (bulging 3D square eye, upward-flicked `Ry(∓45°)` bat-style rear wings, 3-tier curved crimson blade, curling S-curve blood plume, sleek falling crimson teardrops). Eyelids rest tucked wide open (`0.20u` inside the bronze frame at bind pose and `0.00s`) and scale cleanly to meet at `Y=12.0` (`1.45s`) revealing a blazing `#ffe27a` golden horizontal slit.

---

## 4. Independent 2-Judge Blind Visual QA Progression

*(Every round used 2 fresh `research` subagents inspecting images strictly blind — zero code, prior scores, or excuses leaked. Combined scores report `min(Judge A, Judge B)` separately for Readability and Art.)*

| Round | Scope | Judge A (R / A) | Judge B (R / A) | `min(A, B)` (R / A) | Blockers | Silent-Playback | Status |
| :---: | --- | :---: | :---: | :---: | :---: | :---: | :---: |
| R5 | Full suite | 7.3 / 6.6 | 7.0 / 6.0 | 7.0 / 6.0 | 4–5 | — | FAIL |
| R6 | Full suite | 7.8 / 7.5 | 7.4 / 6.9 | 7.4 / 6.9 | 4 | — | FAIL |
| R7 | Full suite | 7.5 / 6.5 | 7.1 / 6.8 | 7.1 / 6.5 | 3–5 | — | FAIL |
| R8 | Full suite | 7.3 / 6.9 | 7.8 / 7.3 | 7.3 / 6.9 | 4–9 | — | FAIL |
| R9 | Full suite | 8.0 / 7.6 | 8.6 / 7.9 | 8.0 / 7.6 | 1 | — | FAIL |
| **R10** | **Full suite (8 VFX locked)** | **8.6 / 8.4** | **8.7 / 8.1** | **8.6 / 8.1** | **0** | **PASS / PASS** | **PASS** |
| R11 | 4 revised (`witch_hat` & `outer_god` locked) | 7.9 / 8.0 | 7.8 / 7.8 | 7.8 / 7.8 | 1 (`athame_idle`) | PASS / PASS | FAIL (2/4 locked) |
| R12 | Athame & idle (rear wings v1) | 6.1 / 5.6 | 7.4 / 5.8 | 6.1 / 5.6 | >0 | — | FAIL |
| R13 | Athame & idle (rear wings v2) | 7.5 / 6.4 | 6.9 / 6.1 | 6.9 / 6.1 | >0 | — | FAIL |
| R14 | Athame & idle (`Rx ∓22.5°`) | 7.4 / 7.2 | 7.6 / 6.7 | 7.4 / 6.7 | 2 | PASS / PASS | FAIL |
| R15 | Athame & idle (tucked wings) | 6.8 / 6.2 | 6.5 / 5.5 | 6.5 / 5.5 | 1–3 | PASS / PASS | FAIL |
| R16 | Athame & idle (blade gradient fix) | 5.5 / 5.2 | 7.2 / 6.5 | 5.5 / 5.2 | 1 (`athame_idle`) | PASS / PASS | FAIL (`athame` 8.5/8.2 OK) |
| R17 | `athame_idle` (1:1 sprite parity) | 8.5 / 8.7 | 6.5 / 6.8 | 6.5 / 6.8 | 1 (dim slit) | PASS / PASS | FAIL |
| R18 | `athame_idle` (gold slit — superseded by user msg) | — | — | — | — | — | Superseded |
| **R19** | **Athame & idle (`athame` locked)** | **5.5 / 7.2** *(athame: 8.6 / 8.4)* | **7.4 / 7.8** *(athame: 8.8 / 8.6)* | **athame: 8.6 / 8.4** | **0 (athame)** / 1 (idle rest lid) | **PASS / PASS** | **athame PASS** |
| **R20** | **`tw_vfx_athame_idle` (rest-open lids)** | **8.8 / 8.7** | **8.4 / 8.6** | **8.4 / 8.6** | **0** | **PASS / PASS** | **PASS (12/12)** |

*Hard gate thresholds:* `min(Readability) >= 6.0`, `min(Art) >= 7.0`, `0 BLOCKER` on BOTH judges, `Silent-Playback: PASS` on BOTH judges.

### 4.1 Final Locked Per-Asset Blind Scores (All 12 Models + 8 Icons)

| Asset | Locked Round | Judge A (R / A) | Judge B (R / A) | `min(A, B)` (R / A) | Verdict |
| --- | :---: | :---: | :---: | :---: | :---: |
| `tw_weapon_athame` | R19 | 8.6 / 8.4 | 8.8 / 8.6 | **8.6 / 8.4** | **PASS (0 BLOCKER)** |
| `tw_cosmetic_witch_hat` | R11 | 8.5 / 8.5 | 8.5 / 8.0 | **8.5 / 8.0** | **PASS (0 BLOCKER)** |
| `tw_vfx_athame_idle` | R20 | 8.8 / 8.7 | 8.4 / 8.6 | **8.4 / 8.6** | **PASS (0 BLOCKER)** |
| `tw_vfx_outer_god` | R11 | 8.5 / 8.5 | 8.5 / 8.5 | **8.5 / 8.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_thread_halo` | R10 | 8.8 / 8.5 | 9.0 / 8.5 | **8.8 / 8.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_sigil_scroll` | R10 | 8.8 / 8.6 | 9.0 / 8.5 | **8.8 / 8.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_crow_hex` | R10 | 8.3 / 8.0 | 8.5 / 7.5 | **8.3 / 7.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_eldritch_elixirs` | R10 | 8.3 / 8.2 | 8.5 / 8.5 | **8.3 / 8.2** | **PASS (0 BLOCKER)** |
| `tw_vfx_doomspike` | R10 | 8.0 / 7.5 | 8.0 / 7.5 | **8.0 / 7.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_circle_wings` | R10 | 9.0 / 8.8 | 9.0 / 8.5 | **9.0 / 8.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_abyssal_crucible` | R10 | 8.8 / 8.7 | 9.0 / 8.5 | **8.8 / 8.5** | **PASS (0 BLOCKER)** |
| `tw_vfx_spell_circle` | R10 | 8.8 / 8.6 | 9.0 / 8.5 | **8.8 / 8.5** | **PASS (0 BLOCKER)** |
| Skill Icons (8, 16px/32px) | R10 | 9.0 / 8.8 | 9.0 / 8.5 | **9.0 / 8.5** | **PASS (0 BLOCKER)** |

---

## 5. Round 21 Revision — Imp / Demon Bat-Wing Redesign ("Cánh Tiểu Quỷ")

Per user feedback that the R19 rear wings did not clearly read as imp/demon wings, `paint_rear_demon_wing` was redesigned (`20×20` px) with a sweeping diagonal bronze leading arm, upward elbow thumb-claw horn, soaring outer wingtip spike, and **3 continuous webbed concave crescent bat-wing bays** (eliminating paddle filler cubes and vertical comb slits). Mirrored 1:1 into `tw_vfx_athame_idle.bbmodel` with recessed 2-row bright golden slit eyelids (`1.45s`) and `±12°` secondary wing flutter. Display QA preset fixed from `spear_melee` to `sword`.

### 5.1 Updated SHA-256 Manifest (R21 Locked)

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `models/tw_weapon_athame.bbmodel` | 50,152 | `d69b47d270b133e0e28fe4b5507dc7462c778a8240a5227e2510d60e0592bc87` |
| `models/tw_weapon_athame.json` | 43,339 | `4929ca59021b96fee030f18b103b61e21cc2f6c4b6dfa55ae33f40f1638b5b56` |
| `models/tw_cosmetic_witch_hat.bbmodel` | 21,733 | `0748da9c7a34fcd53178df31ff6b0635fae252663a052d509e2daf5e43fc3085` |
| `models/tw_cosmetic_witch_hat.json` | 19,644 | `5ec5f59b8a9f4a5c1bf47d626e2b1bb5260b3612d3410169f88dc7aedd24a0d7` |
| `models/tw_vfx_athame_idle.bbmodel` | 80,664 | `8ca445a22947ebf76f83bda9eb3155cb265f0001574e263f61310e1a3f0a2b1b` |

### 5.2 Pass 3 (R21) Independent 2-Judge Blind Visual QA

| Asset | Locked Round | Judge A (R / A) | Judge B (R / A) | `min(A, B)` (R / A) | Blockers | Silent-Playback | Verdict |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| `tw_weapon_athame` | R21 | 8.0 / 9.0 | 8.0 / 8.0 | **8.0 / 8.0** | **0** | **PASS / PASS** | **PASS** |
| `tw_vfx_athame_idle` | R21 | 8.0 / 9.0 | 8.0 / 8.0 | **8.0 / 8.0** | **0** | **PASS / PASS** | **PASS** |

*Non-blocking polish notes for future refinement:* `.mcmeta` `Frame 4` half-closed eye shows two side specks before joining into the crisp `Frame 5` golden slit; `1P` right/bottom margin slightly tight in static simulation (`CLEAR 0.0%` crosshair); idle wing flutter subtle at 3/4 iso.

