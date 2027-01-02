# QA Report — The Sculk Terror (Boss Only Pack)

**Target Stack (Zero Premium):** MythicMobs Free + MythicExpansion + BetterModel (MIT)  
**Scope:** Boss Only Pack (`sculk_terror`, `sculk_terror_p2`, `sculk_terror_overload` + 7 BetterModel combat VFX + 24 procedural `.ogg` 4-layer SFX + optional `mxCamera` cinematic + Boss Summoner/Trophy items). Arena schematics, crates, mimics, pets, and full player armor/weapon sets are intentionally out of scope.

---

## 1. Skills, References & Toolchain Used
- **Skills:** `minecraft-rpg-3d-modeling`, `mc-combat-vfx-art-direction`, `mc-classpack-recreation`, `blockbench-texture-artist` (V5/V6 geometry & UV gates), `mc-blockbench-art-en`, `dispatching-parallel-agents`.
- **Headless 3D & Rendering:** `bbmodel-mcp` (24 tools via Lavapipe Vulkan ICD `/usr/share/vulkan/icd.d/lvp_icd.json` — Three.js WebGPU headless render).
- **Audio Synthesis:** Python `numpy`, `scipy`, `soundfile` (44.1 kHz mono Ogg Vorbis) verified with `ffprobe` & `soundfile.info`.
- **Reference Sources:** User-provided Google Drive folder (`analysis.md` + 720p MP4 extracted into 194 1fps frames & 24 high-res gamma-lifted anatomy stills), 5 user-uploaded official reference images (`image.png`–`image_5.png`), and public MCModels product specification (`https://mcmodels.net/products/16138/the-sculk-terror-sculk-souls-boss`).

---

## 2. Iterative Evolution (v1 → v2 → v2.1 → v2.2)
| Iteration | Key Changes | Blind Critic Lower-Bound |
|---|---|---|
| **v1** | Initial hunched Warden-Gorilla prototype with white buck-teeth & straight X-wing chains | Rejected by user (not evolved-Warden enough) |
| **v2** | Full evolved-Warden rebuild from 5 official images & 24 video frames: tall V-taper, warm olive-ivory bone ribcage, cyan soul-heart, pixel-flame ears, blazing cyan shins, outstretched clawed arms, S-curved hollow barbed chains | Caught by user: mouth left permanently open at rest (thumbnail `image.png` only showed mid-roar) |
| **v2.1** | Added closed blind Warden face plate (`jaw_face_front`) on articulated `jaw` bone (closed at rest/walk/normal melee, opens `-52°..-56°` X only on roars/howls/bites) + adjusted roar head pitch so open maw faces player | Critic A: Readability **5/10**, Art **5/10**<br>Critic B: Readability **5/10**, Art **5/10** |
| **v2.2 (Final)** | **Boss:** Deep blood-crimson Overload palette (`#3A0408`–`#F5382F`), solid stepped pixel-flame ears (no pegboard holes), fractured jagged soul-vortex core, pitch-black abyssal maw interior (no grey louvers), wider/chunkier ear-clearing hollow barbed chains with single-blade tips & relaxed death drop, distinct `table_flip`/`serious_table_flip`/`death` peak poses, grounded `slam_dash` windup, deeper `walk` stride.<br>**VFX:** Deep ocean-teal daylight rims (`#042129`–`#084B59`), 5-tier needle-sharp crystal spears, T-crossbar removed on `claw_rake`, unbroken `slash_360` ring, tangent-connected `ribbon_beam`, kinetic `dash_arc`, asymmetric shattered-glass `rift_shatter`, ballistic outward debris on `table_flip`. | Critic A: Readability **8/10**, Art **8/10**<br>Critic B: Readability **7/10**, Art **7/10**<br>**Lower Bound: Readability `7/10` (PASS ≥ 6), Art `7/10` (PASS ≥ 7)** |

---

## 3. Automated Quantitative Validation Results (Final v2.2)

### A. Boss Models (3 Variants — 27 Clips Each on Exact 20 TPS Grid)
| Model | Cubes | Bones | Anims | `bbmodel_validate` | `bbmodel_validate_animations` | `check_uv.py` | `check_z_fighting.py --hz 0 --strict-near` | `motion_qa.py --ground` (`walk`/`run`/`table_flip`/`serious_table_flip`/`slam_dash`/`death`) |
|---|---:|---:|---:|---|---|---|---|---|
| `sculk_terror` (P1) | 126 | 18 | 27 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` (15 opposing) | **0 alerts, 0 ground_sink** |
| `sculk_terror_p2` (P2) | 274 | 42 | 27 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` (175 opposing) | **0 alerts, 0 ground_sink** |
| `sculk_terror_overload` | 274 | 42 | 27 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` (175 opposing) | **0 alerts, 0 ground_sink** |

> *Note on `bbmodel_studio.py validate --tier world`:* Flags generic budget warnings/errors (`126`/`274` cubes vs `50–100`, `42` bones vs `12–20`) and generic placeholder clip names (`attack, hurt, phase_enrage, skill_1, skill_2`). These are **expected** for a 4-chained evolved-Warden raid boss with 27 canonical Sculk Terror clip names; verify live multiplayer client FPS in BetterModel before high-population server deployment.

### B. Combat VFX BetterModels (7 Models — 14 Clips Total)
| Model | Cubes | Bones | Anims | `bbmodel_studio.py` (`--tier vfx --vfx --strict-rig`) | `bbmodel_validate` (`allow_planes:true`) & anims | `check_uv.py` | `check_z_fighting.py --hz 20 --strict-near` |
|---|---:|---:|---:|---|---|---|---|
| `sculk_claw_marks` | 15 | 12 | 1 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |
| `sculk_spin_slash` | 39 | 19 | 3 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |
| `sculk_emerging_spikes` | 64 | 21 | 2 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |
| `sculk_spike_crater` | 61 | 23 | 2 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |
| `sculk_table_flip_rocks` | 32 | 21 | 2 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |
| `sculk_dig_fx` | 24 | 15 | 2 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |
| `sculk_dimensional_rift` | 48 | 17 | 2 | **0 err, 0 warn** | **0 err, 0 warn** | **0 err** | `coplanar=0, near_parallel=0` |

### C. Pack Sync, YAML, Audio & Cross-References
- **BetterModel sync:** 10/10 `.bbmodel` files copied to `packs/sculk-terror/BetterModel/models/`.
- **YAML syntax:** 4/4 files pass `yaml.safe_load` (`SculkTerrorBoss.yml`, `SculkTerrorSkills.yml`, `SculkTerrorItems.yml`, `sculk_terror_cinematics.yml`).
- **Audio resource pack:** `pack.mcmeta` (`pack_format: 46`, `supported_formats: 46–75`), `sounds.json` (**24/24** events referenced, 0 unused), **24/24** Ogg Vorbis 44.1 kHz mono files verified by `soundfile.info` & `ffprobe`.
- **Cross-references:** **0 errors** across all `model{mid=...}`, `state{s=...}`, `mxVfx{model=...;anim=...}`, and `sculk_terror:*` sound refs. **0** MythicMobs Premium or ModelEngine tokens. **9/9** named `mxVfx` slots cleanly closed on death/despawn.
- **Distributable Resource Pack:** `packs/sculk-terror/sculk-terror-resourcepack.zip` (`301 KB`, built strictly from `resourcepack/`).

---

## 4. Independent Blind Visual QA Results (v2.2)

- **Blind Critic A (v2.2, read-only):** Readability **`8/10`** · Art **`8/10`** · Silent-Playback: **PASS** · Over-Correction: **Clean**.
- **Blind Critic B (v2.2, read-only Red-Team):** Readability **`7/10`** · Art **`7/10`** · Silent-Playback: **PASS (minor caveats)** · Over-Correction: **1 localized dark-head note on Overload roar**.
- **Official Recorded Score (Lower Bound):** **Readability `7/10` (≥6 target)** · **Art `7/10` (≥7 target)** · **0 Blocking Visual Defects**.

### Minor Non-Blocking Polish Opportunities Noted for Future Revisions
1. `sculk_spin_slash` (`slash_360` & `ribbon_beam`): remove tiny stray sliver/inner bar on `slash_360`, close early `t=0.20s` gap and add soft decay tail before `t=0.95s` on `ribbon_beam`.
2. `sculk_dimensional_rift` (`rift_burst` / `rift_shatter`): slightly soften outer square perimeter bars so corner intersections look more organically jagged.
3. Boss minor nits: 1 stray bright red pixel on Overload flat upper-back plate; slightly brighten inner throat edge rim on Overload `enrage` roar; lower arched chain tips fully flat onto ground at `death t=3.20s`; optionally refine `death t=24–44t` knee clearance & ear clearance on steep downward head pitches.
4. `boss_crops_1to1.png` panels 1–3 show isolated crop masking (the full boss renders in `boss_vs_reference.png` & `*_6view.png` are intact and connected).

---

## 5. Verification Boundaries (Honest Disclosure)
- **Verified in this environment:** Headless Three.js WebGPU multi-angle & animation renders (`bbmodel-mcp` + Lavapipe), rest-pose Z-fighting (`--strict-near`), VFX 20 Hz linearized Z-fighting (`--strict-near`), UV integrity, `motion_qa.py --ground`, YAML parsing, Ogg Vorbis audio headers, full model/clip/sound cross-references, and 2 independent read-only Blind Visual QA Critics.
- **NOT yet verified (requires live Paper 1.21.4+/26.x server + client):** Real-time in-game `_e.png` emissive glow & shader bloom (Iris/BSL/Complementary), BetterModel runtime rendering & display-entity bone transforms, multiplayer FPS/TPS with 274-cube/42-bone P2/Overload rigs + live VFX, MythicMobs Free live skill firing & hit-tick feel against moving players, uneven-terrain grounding, and actual stereo attenuation of the 24 `.ogg` SFX.
