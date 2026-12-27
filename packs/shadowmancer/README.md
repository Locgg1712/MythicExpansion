# Shadowmancer RPG Class Pack (Example — Zero-Premium Clean-Room)

Bản tái dựng **clean-room nguyên bản 100%** lấy cảm hứng từ archetype [RPG Class Series | Shadowmancer [v1.5] - SamusDev](https://samusdev.com/product/rpg-class-series-shadowmancer/), được thiết kế chạy trên **MythicMobs Free + MythicExpansion + BetterModel (MIT) + Vanilla 1.21.4–26.x / ItemsAdder 4.x** — **không phụ thuộc bất kỳ plugin Premium nào**.

> **Lưu ý bản quyền:** Toàn bộ 12 model `.bbmodel`, 7 icon `32×32`, 13 file âm thanh mono `.ogg` và YAML skill đều được sinh mới 100% từ [`generators/build_shadowmancer_pack.py`](generators/build_shadowmancer_pack.py). Không sao chép asset, texture, audio hay cấu hình gốc nào từ SamusDev.

---

## 1. Ma trận chuyển đổi: SamusDev v1.5 → Zero-Premium Stack

| Thành phần | Bản gốc SamusDev [v1.5] | Bản Example (`packs/shadowmancer`) |
|---|---|---|
| Core Skill Engine | MythicMobs **Premium** | MythicMobs **Free** + **MythicExpansion** (`mx*` mechanics/targeters) |
| 3D Model / Rig Engine | ModelEngine **R4** | **BetterModel** (Free/MIT) + `mxVfx` / `mxOrbital` |
| Weapon / Skill Binding | MMOItems / MMOCore / MythicCrucible / MythicLib | MythicExpansion [`weapons/shadowmancer.yml`](MythicExpansion/weapons/shadowmancer.yml) (`forms: [NORMAL, MARKED, DRAGON]`, 6 trigger native) |
| Custom Item Pack | ItemsAdder / Oraxen / Crucible | **Dual-mode:** Vanilla 1.21.4–26.x (`items/*.json`, `item_model`, `pack_format: 46`, `supported_formats: [46, 64]`) **và** ItemsAdder 4.x |
| Equipment | Orb of Shadowmancer, Shiny Orb of Shadowmancer | `OrbOfShadowmancer`, `ShinyOrbOfShadowmancer`, `OrbOfShadowmancer_NoCool` (bản test) |
| FX & Summon Rigs | 10 model summon/FX | 10 rig `.bbmodel` animated (`models/` & `BetterModel/models/`) |
| Skill Icons | 7 icon | 7 icon pixel-art `32×32` + [`renders/skill_icons_sheet.png`](renders/skill_icons_sheet.png) |
| Custom SFX | 13 SFX mono (v1.5) | 13 file Vorbis `.ogg` **mono 44.1 kHz** + `sounds.json` |
| Reduced-FX Profile | Không tách riêng | `Shadowmancer_ReducedFx_Burst` (giữ nguyên quỹ đạo & hitbox) |

---

## 2. Bảng 7 kỹ năng, Trigger & 20 TPS Combat Clock

| Kỹ năng | Trigger | Form áp dụng | Cơ chế MythicExpansion | Nhịp 20 TPS / Cooldown (Orb / Shiny) |
|---|---|---|---|---|
| **Dark Monarch** *(Passive)* | Kích hoạt qua `LEFT_CLICK` | Tất cả | `mxOrbital` (`shadow_spirit_fx`) + `mxOnDamaged` → `Shadowmancer_DarkMonarchCurse` (Levitation + push + VOID damage) | Aura `240t` (12s), `curse_flare` `12t` |
| **Shadow Burst** | `LEFT_CLICK` (LMB) | `NORMAL`, `MARKED` | `mxRaytrace` (`range=24`) → `Shadowmancer_ShadowBurstImpact` (`shadow_burst_fx`) | Hit @ `t1`, burst `12t` · CD `0.65s` / `0.55s` |
| **Shadow Teleport** | `RIGHT_CLICK` (RMB) | `NORMAL` → `MARKED` → `NORMAL` | Cast: `mxPin` (`shadow_print`) + `mxDash` + `mxForm=MARKED`; Recast: `origin="pin:shadow_print"` + `mxTeleport` + recall flash | Cửa sổ recall `100t` (5s) · CD `5.0s` / `4.5s` |
| **Shadow Knight** | `DOUBLE_SHIFT` (2× Shift) | `NORMAL`, `MARKED` | `mxVfx` (`shadow_knight_fx:combo_slash`) + 3 đòn `mxBound` cylinder | Slash 1 @ `t6`, Slash 2 @ `t14`, Spin Airborne @ `t24`, end `t34` · CD `8.0s` / `7.0s` |
| **Shadow Archer** | `SHIFT_RIGHT_CLICK` | `NORMAL`, `MARKED` | `mxVfx` (`shadow_archer_fx:volley_3`) + 3× `mxProjectile` (`shadow_arrow_fx`) → `shadow_wave_fx` (Slowness) | Wave Cascade @ `t6`, `t12`, `t18` · CD `9.0s` / `8.0s` |
| **Blades of Shadow** | `HOLD_SHIFT` (`18t`) | `NORMAL`, `MARKED` | 5× `mxSkill` (`params="fwd=...,side=..."`) → `shadow_blade_fx:strike_drop` → `shadow_wave_fx` (Slowness) | Wave Cascade @ `t0`, `t3`, `t6`, `t9`, `t12` (plunge +`5t`) · CD `10.0s` / `9.0s` |
| **Shadow Dragon** | `SHIFT_LEFT_CLICK` | `NORMAL`/`MARKED` ↔ `DRAGON` | Mount: `mxForm=DRAGON` khóa 4 skill thường + `mxAura` + `shadow_dragon_fx` (`summon_roar` → `fly_loop`). Khi đang `DRAGON`, **RMB** phun lửa `mxRaytrace` (`FIRE`, `range=18`, `penetrate=true`). | Roar `18t`, bay `222t` (tổng 12s) · CD `24.0s` / `21.0s` |

---

## 3. Kiểm kê tài nguyên (`packs/shadowmancer/`)

- **2 Weapon Models (`java_block`, `64×64` + `_e.png`):**
  - `orb_of_shadowmancer.bbmodel` (18 cubes)
  - `shiny_orb_of_shadowmancer.bbmodel` (23 cubes, viền vàng & lõi cyan)
- **10 Animated BetterModel FX / Summon Rigs (`free`, copied to `BetterModel/models/`):**
  - `shadow_spirit_fx` (`orbit_loop`, `curse_flare`)
  - `shadow_burst_fx` (`burst`)
  - `shadow_teleport_fx` (`rift_open`)
  - `shadow_print_fx` (`idle_loop`, `recall_flash`)
  - `shadow_knight_fx` (`idle_loop`, `combo_slash`)
  - `shadow_archer_fx` (`idle_loop`, `volley_3`)
  - `shadow_arrow_fx` (`fly_loop`)
  - `shadow_wave_fx` (`wave_expand`)
  - `shadow_blade_fx` (`strike_drop`)
  - `shadow_dragon_fx` (`fly_loop`, `breath_fire`, `summon_roar` — 16 bones, 4 hip-pivoted legs)
- **7 Skill Icons (`32×32` RGBA):** `icon_dark_monarch`, `icon_shadow_burst`, `icon_shadow_teleport`, `icon_shadow_knight`, `icon_shadow_archer`, `icon_blades_of_shadow`, `icon_shadow_dragon`
- **13 Mono SFX (`vorbis`, `44100 Hz`, `1 ch`):** `dark_monarch_hum`, `dark_monarch_curse`, `shadow_burst_cast`, `shadow_burst_impact`, `shadow_teleport_blink`, `shadow_teleport_recall`, `shadow_knight_summon`, `shadow_knight_slash`, `shadow_knight_spin`, `shadow_archer_shoot`, `shadow_wave_slow`, `shadow_blade_strike`, `shadow_dragon_roar_breath`
- **Bonus Showcase Mob:** `ShadowDragonMount`, `ShadowMonarchBoss` trong [`MythicMobs/Mobs/ShadowmancerVfxMobs.yml`](MythicMobs/Mobs/ShadowmancerVfxMobs.yml)

---

## 4. Cài đặt & kiểm thử trên Paper Server

```text
1. Copy MythicExpansion/weapons/shadowmancer.yml -> plugins/MythicExpansion/weapons/
2. Copy MythicMobs/{Items,Mobs,Skills}/*.yml     -> plugins/MythicMobs/{Items,Mobs,Skills}/
3. Copy BetterModel/models/*.bbmodel             -> plugins/BetterModel/models/
4. Chọn 1 trong 2 chế độ Resource Pack:
   - Vanilla 1.21.4–26.x: nén thư mục resourcepack/ làm server resource pack
   - ItemsAdder 4.x:      copy ItemsAdder/contents/shadowmancer/ -> plugins/ItemsAdder/contents/shadowmancer/
5. Reload:
   /bm reload
   /mm reload
   /mx reload
   (/iazip nếu dùng ItemsAdder)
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
# Sinh lại toàn bộ 12 .bbmodel, 7 icon, 13 mono .ogg, resourcepack & ItemsAdder
python3 packs/shadowmancer/generators/build_shadowmancer_pack.py

# Kiểm thử contract trong Gradle (PackValidatorEngine + WeaponRegistry + asset integrity)
./gradlew test --tests '*.ShadowmancerPackContractTest'
```

Xem kết quả chấm mù Visual QA (tách riêng **Readability** và **Art**), kiểm tra `bbmodel-mcp`, `bbmodel_studio.py`, `motion_qa.py` và `ffprobe` tại [`QA_REPORT.md`](QA_REPORT.md).
