# RAIKOU — Electro-Cosmic Odachi RPG Class Pack

Bộ class pack nguyên bản **RAIKOU (Electro-Cosmic Odachi)** chạy hoàn toàn trên **MythicMobs Free + MythicExpansion + BetterModel (MIT)**, **không cần** MythicMobs Premium, ModelEngine, MMOItems hay MythicLib.

Hỗ trợ song song:
- **Vanilla Paper 1.21.4 – 26.x** (`item_model` + `light_emission: 15` trong `dist/raikou-resourcepack.zip`)
- **ItemsAdder 4.x** (`dist/raikou-itemsadder.zip` -> `plugins/ItemsAdder/contents/raikou/`)

---

## Bảng đồng hồ chiến đấu 20 TPS (Single Combat Clock — 8 kỹ năng)

| Thao tác | Thế (Stance) | Kỹ năng | Telegraph | Release / Impact | Dài clip VFX | Âm thanh riêng (`raikou:`) | Cooldown |
|---|---|---|---:|---:|---:|---|---:|
| **LMB** | `BASE` | **Raikou Slash** (3-hit combo) | t0–t2 | t3 (`slash_crescent_right` / `left+X` / `wave`) | 12–16t | `skill.slash.whoosh` / `skill.slash.hit` | 0.40s |
| **LMB** | `GALAXY` | **Galaxy Slash** (18-block beam) | t0–t2 | t3 (`beam_cut` + `mxRaytrace`) | 24t | `skill.galaxy_slash.fire` / `skill.slash.hit` | 0.75s |
| **RMB** | `BASE` / `GALAXY` | **Galaxy Dash** (+ `mxChainMissile` ở Galaxy) | t0–t2 | t3 (`dash_pierce` / `dash_galaxy_burst`) | 13–16t | `skill.galaxy_dash.launch` / `skill.galaxy_dash.hit` | 4.0s / 3.5s |
| **Hold Shift (1s)** | Cả hai | **Voltaic Onslaught** | t0–t23 | t24 (`voltaic_cleave_vert`), t30 (`horiz`) | 30t + 16t | `skill.voltaic.charge` / `skill.voltaic.cleave` | 7.0s |
| **2x Shift** | Cả hai | **Abyssal Spike Stab** (pool pull + Wave Cascade) | t0–t15 | t16 (`pool_erupt` + knockup), t20 | 60t | `skill.abyssal.open` / `skill.abyssal.erupt` | 8.5s |
| **Shift + RMB** | Đảo thế | **Celestial Stance Alteration** (Mitsudomoe) | t0–t5 | t0 (`emblem_awaken` -> `galaxy_aura_loop`) | 24t + loop | `skill.stance.alter` | 1.5s |
| **Shift + LMB** | `BASE` | **Tenkai Shinzen Raijin Down** | t0–t23 | t24 (`raijin_down` pillar + raytrace) | 70t | `skill.raijin_down.rift` / `skill.raijin_down.impact` | 14.0s |
| **Shift + LMB** | `GALAXY` | **Tenkai Shinzen Raijin** (Sky Eye Rift + Divine Arm) | t0–t49 | t50 (`tenkai_raijin_ult` cleave + chain) | 90t | `skill.raijin_ult.open` / `skill.raijin_ult.cleave` | 22.0s |

Biến thể **Reduced Effects** (`RaikouOdachi_ReducedVfx`): giữ nguyên hitbox, damage và mốc tick, cắt bớt mesh VFX phụ/loop để tối ưu FPS trên server đông người.

---

## Cài đặt & Gỡ bỏ

1. Build và copy `MythicExpansion-3.4.0-mc.26.x.jar` vào `plugins/`.
2. Copy config:
   - `packs/raikou/MythicExpansion/weapons/raikou.yml` → `plugins/MythicExpansion/weapons/`
   - `packs/raikou/MythicExpansion/cinematics/raikou_cinematics.yml` → `plugins/MythicExpansion/cinematics/`
   - `packs/raikou/MythicMobs/{Items,Skills,Mobs}/*.yml` → `plugins/MythicMobs/{Items,Skills,Mobs}/`
   - `packs/raikou/BetterModel/models/*.bbmodel` → `plugins/BetterModel/models/`
3. Chọn **1 trong 2** gói asset (không cài đè nhau):
   - **Vanilla:** dùng `packs/raikou/dist/raikou-resourcepack.zip` (`pack.mcmeta` nằm ngay gốc ZIP).
   - **ItemsAdder 4.x:** giải nén `packs/raikou/dist/raikou-itemsadder.zip` vào `plugins/ItemsAdder/` và chạy `/iazip`.
4. Reload & test:
   ```text
   /bm reload
   /mx reload
   /mm reload
   /mx weapon give RaikouOdachi
   /mx weapon give RaikouOdachi_NoCool
   /mx weapon give RaikouOdachi_ReducedVfx
   /mm m spawn RaikouShogun
   ```
5. Gỡ bỏ: xóa `raikou.yml`, `raikou_cinematics.yml`, `Raikou*.yml`, `vfx_raikou_*.bbmodel` và `contents/raikou/` (hoặc gỡ resourcepack).

---

## Giới hạn kiểm chứng
- **Đã xác nhận tĩnh & headless**: `bbmodel_studio.py validate`, `bbmodel-mcp` (`bbmodel_validate`, `bbmodel_validate_animations`, Lavapipe Vulkan `bbmodel_render`), `validate-pack`, JUnit `RaikouPackContractTest` / `PackContractTest`, và header `OggS` cho 14 file âm thanh `.ogg` tổng hợp gốc.
- **Chưa kiểm chứng trên Minecraft client thật**: ánh sáng shader Iris/Oculus, cảm nhận FPS/overdraw khi nhiều người chơi cast cùng lúc, góc nhìn thứ nhất thực tế (`firstperson_righthand`) và tương tác `mxCamera` trên server Paper/Folia đang chạy.
