# Shadowmancer v2 RPG Class Pack (Example — Zero-Premium Clean-Room)

Bản tái dựng **clean-room nguyên bản 100%** lấy cảm hứng từ archetype [RPG Class Series | Shadowmancer [v1.5] - SamusDev](https://samusdev.com/product/rpg-class-series-shadowmancer/) (phân tích từ 11 ảnh gallery và full video showcase `1:29`), chạy trên **MythicMobs Free + MythicExpansion + BetterModel (MIT) + Vanilla 1.21.4–26.x / ItemsAdder 4.x** — **không phụ thuộc bất kỳ plugin Premium nào**.

- **Bảng màu v2:** **Charcoal Slate + Spectral Seafoam-Cyan (`#52B3B0` / `#308287` / `#86E2DC`) + Alpha Smoke Wisps** (riêng `Shiny Orb` có khung lattice amethyst thức tỉnh).
- **Nguồn sinh sạch:** Toàn bộ 12 `.bbmodel`, 7 icon `32×32`, 13 file SFX 4 lớp mono `.ogg`, Java item JSONs và metadata pack đều được sinh từ 5 module builder + master orchestrator [`generators/build_shadowmancer_pack.py`](generators/build_shadowmancer_pack.py). Không sao chép asset, texture, audio hay YAML gốc từ SamusDev.

---

## 1. Ma trận chuyển đổi: SamusDev v1.5 → Zero-Premium Stack

| Thành phần | Bản gốc SamusDev [v1.5] | Bản Example v2 (`packs/shadowmancer`) |
|---|---|---|
| Core Skill Engine | MythicMobs **Premium** | MythicMobs **Free** + **MythicExpansion** (`mx*` mechanics/targeters) |
| 3D Model / Rig Engine | ModelEngine **R4** | **BetterModel** (Free/MIT) + `mxVfx` / `mxOrbital` |
| Weapon / Skill Binding | MMOItems / MMOCore / MythicCrucible / MythicLib | MythicExpansion [`weapons/shadowmancer.yml`](MythicExpansion/weapons/shadowmancer.yml) (`forms: [NORMAL, MARKED, DRAGON]`, 6 trigger native) |
| Custom Item Pack | ItemsAdder / Oraxen / Crucible | **Dual-mode:** Vanilla 1.21.4–26.x (`items/*.json`, `item_model`, `pack_format: 46`, `supported_formats: [46, 64]`) **và** ItemsAdder 4.x |
| Equipment | Orb of Shadowmancer, Shiny Orb of Shadowmancer | `OrbOfShadowmancer` (silver lattice), `ShinyOrbOfShadowmancer` (amethyst lattice), `OrbOfShadowmancer_NoCool` |
| FX & Summon Rigs | 10 model summon/FX | 10 rig `.bbmodel` animated (`models/` & `BetterModel/models/`) |
| Skill Icons | 7 icon | 7 icon pixel-art `32×32` + [`renders/skill_icons_sheet_v2.png`](renders/skill_icons_sheet_v2.png) |
| Custom SFX | 13 SFX mono (v1.5) | 13 file Vorbis `.ogg` **mono 44.1 kHz, 4 lớp** (Telegraph / Whoosh / Impact / Spectral Tail) + `sounds.json` |
| Reduced-FX Profile | Không tách riêng | `Shadowmancer_ReducedFx_Burst` (giữ nguyên quỹ đạo & hitbox) |

---

## 2. Bảng 7 kỹ năng, Trigger & 20 TPS Combat Clock

| Kỹ năng | Trigger | Form áp dụng | Cơ chế MythicExpansion | Nhịp 20 TPS / Cooldown (Orb / Shiny) |
|---|---|---|---|---|
| **Dark Monarch** *(Passive)* | Kích hoạt qua `LEFT_CLICK` | Tất cả | `mxOrbital` (`shadow_spirit_fx`) + `mxOnDamaged` → `Shadowmancer_DarkMonarchCurse` (`SOUL_FIRE_FLAME` / `SOUL`, `#52B3B0`) | Aura `240t` (12s), `curse_flare` `12t` |
| **Shadow Burst** | `LEFT_CLICK` (LMB) | `NORMAL`, `MARKED` | `mxRaytrace` (`range=24`, `SMOKE`) → `Shadowmancer_ShadowBurstImpact` (`shadow_burst_fx`, `SQUID_INK`) | `burst` **`10t`** (`0.50s`) · CD `0.65s` / `0.55s` |
| **Shadow Teleport** | `RIGHT_CLICK` (RMB) | `NORMAL` → `MARKED` → `NORMAL` | Cast: `mxPin` (`shadow_print`) + `mxDash` + `mxForm=MARKED`; Recast: `origin="pin:shadow_print"` + `mxTeleport` + `recall_flash` | `rift_open` **`10t`** (`0.50s`), recall window `100t` (5s) · CD `5.0s` / `4.5s` |
| **Shadow Knight** | `DOUBLE_SHIFT` (2× Shift) | `NORMAL`, `MARKED` | `mxVfx` (`shadow_knight_fx:combo_slash`) + 3 đòn `mxBound` cylinder | Slash 1 @ `t6`, Slash 2 @ `t14`, Spin Airborne @ `t24`, end `t34` · CD `8.0s` / `7.0s` |
| **Shadow Archer** | `SHIFT_RIGHT_CLICK` | `NORMAL`, `MARKED` | `mxVfx` (`shadow_archer_fx:volley_3`) + 3× `mxProjectile` (`shadow_arrow_fx`) → tường sóng vuông `shadow_wave_fx` (Slowness) | Wave Cascade @ `t6`, `t12`, `t18`, `wave_expand` `14t` · CD `9.0s` / `8.0s` |
| **Blades of Shadow** | `HOLD_SHIFT` (`18t`) | `NORMAL`, `MARKED` | 5× `mxSkill` (`params="fwd=...,side=..."`) → `shadow_blade_fx:strike_drop` → `shadow_wave_fx` (Slowness) | Wave Cascade @ `t0`, `t3`, `t6`, `t9`, `t12` (**plunge `+8t` = `0.40s`** khớp điểm chạm đất) · CD `10.0s` / `9.0s` |
| **Shadow Dragon** | `SHIFT_LEFT_CLICK` | `NORMAL`/`MARKED` ↔ `DRAGON` | Mount: `mxForm=DRAGON` khóa 4 skill thường + `mxAura` + `shadow_dragon_fx` (`summon_roar` `18t` → `fly_loop` `222t`). Khi `DRAGON`, **RMB** phun lửa `SOUL_FIRE_FLAME` (`range=18`, `penetrate=true`). | Tổng `240t` (12s) · CD `24.0s` / `21.0s` |

---

## 3. Kiểm kê tài nguyên v2 (`packs/shadowmancer/`)

### 12 Model `.bbmodel` (2 Java Item + 10 BetterModel FX/Summon Rigs)
| Model | Format | Cubes | Bones | Animations |
|---|---|---:|---:|---|
| `orb_of_shadowmancer` | `java_block` | 59 | 1 | — *(display 8 slots, `light_emission=5` lõi)* |
| `shiny_orb_of_shadowmancer` | `java_block` | 67 | 1 | — *(display 8 slots, `light_emission=5` lõi)* |
| `shadow_knight_fx` | `free` | 60 | 19 | `idle_loop` (1.2s, loop), `combo_slash` (1.7s, once) |
| `shadow_archer_fx` | `free` | 55 | 16 | `idle_loop` (1.2s, loop), `volley_3` (1.6s, once) |
| `shadow_dragon_fx` | `free` | 82 | 19 | `fly_loop` (1.2s, loop), `summon_roar` (0.9s, once), `breath_fire` (0.7s, once) |
| `shadow_spirit_fx` | `free` | 39 | 8 | `orbit_loop` (1.6s, loop), `curse_flare` (0.6s, once) |
| `shadow_burst_fx` | `free` | 13 | 12 | `burst` (0.5s, once) |
| `shadow_print_fx` | `free` | 10 | 7 | `idle_loop` (1.2s, loop), `recall_flash` (0.35s, once) |
| `shadow_teleport_fx` | `free` | 11 | 9 | `rift_open` (0.5s, once) |
| `shadow_arrow_fx` | `free` | 18 | 2 | `fly_loop` (0.3s, loop) |
| `shadow_wave_fx` | `free` | 8 | 1 | `wave_expand` (0.7s, once) *(4-sided hollow square wall)* |
| `shadow_blade_fx` | `free` | 28 | 5 | `strike_drop` (1.0s, once) |

- **7 Skill Icons (`32×32` RGBA):** `icon_dark_monarch`, `icon_shadow_burst`, `icon_shadow_teleport`, `icon_shadow_knight`, `icon_shadow_archer`, `icon_blades_of_shadow`, `icon_shadow_dragon`
- **13 Mono 4-Layer SFX (`vorbis`, `44100 Hz`, `1 ch`, peak `-1.1 dB`):** `dark_monarch_hum`, `dark_monarch_curse`, `shadow_burst_cast`, `shadow_burst_impact`, `shadow_teleport_blink`, `shadow_teleport_recall`, `shadow_knight_summon`, `shadow_knight_slash`, `shadow_knight_spin`, `shadow_archer_shoot`, `shadow_wave_slow`, `shadow_blade_strike`, `shadow_dragon_roar_breath`
- **Bonus Showcase Mobs:** `ShadowDragonMount`, `ShadowMonarchBoss` trong [`MythicMobs/Mobs/ShadowmancerVfxMobs.yml`](MythicMobs/Mobs/ShadowmancerVfxMobs.yml)
- **Generators (modular v2):**
  - [`generators/shadowmancer_kit.py`](generators/shadowmancer_kit.py) — Blockbench 5.0 toolkit & color ramps
  - [`generators/build_orbs_and_icons.py`](generators/build_orbs_and_icons.py) — 2 Orbs + 7 `32×32` icons
  - [`generators/build_humanoids.py`](generators/build_humanoids.py) — Knight & Archer
  - [`generators/build_creatures.py`](generators/build_creatures.py) — Dragon & Spirit
  - [`generators/build_vfx.py`](generators/build_vfx.py) — 6 Combat VFX
  - [`generators/build_shadowmancer_pack.py`](generators/build_shadowmancer_pack.py) — Master orchestrator (runs all 4 builders, exports Java item JSONs, synthesizes 13 4-layer mono SFX, syncs `pack.mcmeta` & ItemsAdder config)
- **Canonical Renders:** [`renders/`](renders/) (60 files: hero renders, `cs_*` 6-view contact sheets, `dl_*` Dark vs Snow, `strip_*` animation tick strips, `display_*` GUI/1st/3rd person, `clay_*` silhouettes, `skill_icons_sheet_v2.png`, `mcp_v2_summary.md`).

---

## 4. Cài đặt, gỡ cài đặt & kiểm thử trên Paper Server

```text
Cài đặt:
1. Copy MythicExpansion/weapons/shadowmancer.yml -> plugins/MythicExpansion/weapons/
2. Copy MythicMobs/{Items,Mobs,Skills}/*.yml     -> plugins/MythicMobs/{Items,Mobs,Skills}/
3. Copy BetterModel/models/*.bbmodel             -> plugins/BetterModel/models/
4. Chọn 1 trong 2 chế độ Resource Pack:
   - Vanilla 1.21.4–26.x: nén thư mục resourcepack/ làm server resource pack
   - ItemsAdder 4.x:      copy ItemsAdder/contents/shadowmancer/ -> plugins/ItemsAdder/contents/shadowmancer/
5. Reload: /bm reload && /mm reload && /mx reload (/iazip nếu dùng ItemsAdder)

Gỡ cài đặt:
Xóa các file shadowmancer.yml, Shadowmancer*.yml, 10 file BetterModel shadow_*_fx.bbmodel,
và thư mục ItemsAdder/contents/shadowmancer/ (hoặc bỏ server resource pack), rồi reload lại.
```

**Lệnh test nhanh trong game:**
```text
/mx weapon give OrbOfShadowmancer
/mx weapon give ShinyOrbOfShadowmancer
/mx weapon give OrbOfShadowmancer_NoCool
/mm mobs spawn ShadowMonarchBoss
```

---

## 5. Tái tạo asset & QA cục bộ

```bash
# Chạy toàn bộ v2 pipeline (models + icons + Java export + 13 4-layer SFX + metadata)
python3 packs/shadowmancer/generators/build_shadowmancer_pack.py

# Chỉ sinh lại 13 SFX & metadata (không đụng .bbmodel / Java JSON xuất từ MCP)
python3 packs/shadowmancer/generators/build_shadowmancer_pack.py --skip-models --skip-java-export

# Kiểm định cấu trúc class pack
python3 .agents/skills/mc-classpack-recreation/scripts/bbmodel_studio.py validate-pack packs/shadowmancer --profile class --mc 1.21.4 --json

# Kiểm thử contract trong Gradle
./gradlew test --tests '*.ShadowmancerPackContractTest'
```

Xem báo cáo QA trung thực (tách riêng **Readability /10** và **Art /10**, điểm lower-of-2 blind critics, số liệu công cụ và giới hạn chưa test runtime) tại [`QA_REPORT.md`](QA_REPORT.md).
