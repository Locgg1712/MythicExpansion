# Phase 2 QA Report — Outer Gods Classes: The Threadweaver of Crawling Chaos

**Pack path:** `packs/threadweaver-of-crawling-chaos/`  
**Date:** 2026-12-30  
**Target MC version:** `1.21.4` (`pack_format: 46`)  
**Stack:** MythicMobs Free + MythicExpansion + BetterModel + Vanilla ResourcePack 1.21.4 + ItemsAdder 4.x *(+ optional MythicCrucible YAML)*  
**Overall Phase 2 Static Verdict:** **PASS (0 errors, 0 warnings across both `item` and `class` profiles)**

> **Verification Boundary**  
> All validation in this report is **static / headless** (`bbmodel_studio.py validate-pack`, Python schema checks against `WeaponRegistry.java` & `CinematicEngine.java`, SHA-256 sync, `OggS` binary header checks, and ZIP root layout checks). **Live Paper/Minecraft runtime testing, BetterModel in-game rendering, ItemsAdder `/iazip` reload, and multiplayer latency/cooldown testing have NOT been executed.**

---

## 1. Automated Gate Summary

| Gate | Command / Check | Result | Details |
| --- | --- | --- | --- |
| Revised Weapon Delivery | `validate-pack item_delivery_r02 --profile item --mc 1.21.4 --json` | **PASS** | `items: 1`, **`errors: 0`**, **`warnings: 0`** |
| Full Class Pack | `validate-pack packs/threadweaver-of-crawling-chaos --profile class --mc 1.21.4 --json` | **PASS** | `items: 10`, `bettermodel_vfx: 10/10`, `skills_defined: 61`, `skills_referenced: 51`, **`errors: 0`**, **`warnings: 0`** |
| BetterModel Sync | SHA-256 compare `models/tw_vfx_*.bbmodel` vs `BetterModel/models/` | **PASS** | `10/10` exact byte-for-byte match (`bm_mism=0`) |
| WeaponEngine Schema | Python check vs `WeaponRegistry.java` | **PASS** | 2 weapons (`ThreadweaverAthame`, `ThreadweaverAthame_NoCool`) × 6 triggers (`LEFT_CLICK`, `RIGHT_CLICK`, `DOUBLE_SHIFT`, `SHIFT_LEFT_CLICK`, `SHIFT_RIGHT_CLICK`, `HOLD_SHIFT`) |
| Cinematic Schema | Python check vs `CinematicEngine.java` | **PASS** | `threadweaver_outer_god_arena`, `4` spline points (`CATMULL_ROM`, `EASE_OUT`), `restore-location: true`, `restore-gamemode: true` (isolated in optional `TW_OuterGod_ShowcaseCamera`) |
| Audio Format | `OggS` magic byte & WAV scan | **PASS** | **38** valid Ogg Vorbis `.ogg` files, **0** `.wav` fallbacks, **38** events in `sounds.json` (incl. custom `glass_shatter`, `combo_detonate`, `cataclysm_slam`) |
| ZIP Root Layouts | `zipfile` assertion | **PASS** | `pack.mcmeta` at root of `threadweaver-resourcepack.zip` & `item_delivery_r02/resourcepack.zip`; `contents/threadweaver/configs/` inside `threadweaver-itemsadder.zip` |

---

## 2. Single Combat Clock (20 TPS Sync Table)

| Skill / Combo | Trigger | Telegraph / Unfold | Release / Active | Hit / Detonate / Recovery | BetterModel VFX & Clips |
| --- | --- | --- | --- | --- | --- |
| **Thread of Crawling Chaos** | Passive | — | `40t` loop (`240t` aura) | `charge_pulse` `10t` on Sigil hit | `tw_vfx_thread_halo` (`orbit_loop`, `charge_pulse`), `tw_vfx_athame_idle` (`idle_blink_drip`) |
| **Sigil Volley** | `LMB` | `0t` cast | `0t / 2t / 4t` stagger | Tier `1–3` rings `24t`; 3-stack pop | `tw_vfx_sigil_scroll` (`fly_loop`, `impact_rings`) |
| **Crow Hex** | `RMB` | `0–2t` ink splash | `2t` launch (`16t` flight) | `80t` mark → `13t` vortex burst on any skill | `tw_vfx_crow_hex` (`flight`, `hex_mark_loop`, `detonate`) |
| **Eldritch Elixirs** | `2× Shift` | `0–2t` backdash | `2t / 4t / 6t` random flasks (4 types) | `18–20t` burst + `3×15t` pool + Crucible check | `tw_vfx_eldritch_elixirs` (`throw_spin`, `burst_cyan_ice`, `burst_red_blood`, `burst_orange_magma`, `burst_void_hex`) |
| **Doomspike (Base)** | `Shift+LMB` | `0t` summon 3 spears | `140t` armed (`160t` aura) | LMB launches 1-2-3 (`20t` burst) | `tw_vfx_doomspike` (`summon_ready`, `launch_burst`) |
| **Spell Circle + Doomspike** | `Shift+LMB` / `LMB` in Circle | `10t` wing unfold | `0t / 3t / 6t` raytrace barrage | `16t` upward `ground_impale` per hit | `tw_vfx_circle_wings` (`unfold`, `hover_loop`, `fire_pulse`), `tw_vfx_doomspike` (`launch_burst`, `ground_impale`) |
| **Abyssal Crucible** | `Shift+RMB` | `9t` summon | `10t` pull / `20t` slam (`110t` life) | `18t` `elixir_detonate` combo (+Magma bonus) | `tw_vfx_abyssal_crucible` (`summon`, `pull_loop`, `elixir_detonate`) |
| **Spell Circle** | `Hold Shift (18t)` | `13t` unfold | `40t` loop (`220t` aura) | `9t` fade + restore `BASE` stance | `tw_vfx_spell_circle` (`unfold`, `active_loop`, `fade`) |
| **Outer God (Circle + Crucible)** | `Shift+RMB` in Circle | `22t` unfold | `2×40t` channel (`4×20t` pull/snare) | `22t` `final_slam_blast` (clap dmg at `+7t`) | `tw_vfx_outer_god` (`summon_unfold`, `ritual_channel`, `final_slam_blast`) |

---

## 3. Deliverable Manifest (`dist/` & `item_delivery_r02/`)

| Archive | Bytes | Entries | Top-Level Layout | SHA-256 |
| --- | ---: | ---: | --- | --- |
| `dist/threadweaver-resourcepack.zip` | 319,182 | 74 | `['assets', 'pack.mcmeta']` | `3a943cd6a78d2755e4ae9c5b5fdf0fd9b0c1282d6cfc984136f23529d057fc1e` |
| `dist/threadweaver-itemsadder.zip` | 36,044 | 25 | `['contents']` | `dc0853785c6f21bf55be6f06b99feefcdb8b78d8e946355146d313fd5139f72a` |
| `dist/threadweaver-classpack-full.zip` | 566,559 | 116 | `['BetterModel', 'ItemsAdder', 'MythicCrucible', 'MythicExpansion', 'MythicMobs', 'README.md', 'resourcepack']` | `744d9c44afa91e60501f710ab46dbc37213d9c95e9be155d37796d7e38f80313` |
| `item_delivery_r02/resourcepack.zip` | 20,718 | 7 | `['assets', 'pack.mcmeta']` | `b6e1ed9b92c74be881669b68df67e91053e41f60155c0bb1a583838cd8cd7f20` |
| `item_delivery_r02/ItemsAdder.zip` | 20,613 | 6 | `['contents']` | `cd48943aafd09b8307a811e8acc922a292cfd42c54d52a3d54530b3ec0e816db` |

---

## 4. Known Non-Blocking Notes for Live Server QA

1. **Floating Damage Numbers:** Not bundled in YAML (requires separate TextDisplay / hologram plugin if desired).
2. **`ThreadweaverAthame` `1P` / `3P` Framing:** Blind judges rated `tw_weapon_athame` `8.0/8.0` with `CLEAR (0.0%)` crosshair, noting slight right/bottom viewport crop in static `display_qa` simulation — fine-tune `firstperson_righthand` / `thirdperson_righthand` live in Minecraft with actual player FOV and swing animation.
3. **`tw_vfx_athame_idle` Overlay Check:** Confirm live in-game that offsetting `side=0.55;up=0.9;scale=0.55` prevents z-fighting or overlapping drips against the held weapon handle.
4. **Audio Levels & Pitch:** All 38 `.ogg` events passed header/JSON checks; listen test multi-hit volume balance (`Sigil Volley` / `Outer God`) in multiplayer combat.
5. **Repo Source Integrity:** Zero Java files under `src/` were modified.
