# Shadowmancer v2 RPG Class Pack — Visual & Technical QA Report

> **Tuân thủ giao thức `mc-combat-vfx-art-direction`:** Báo cáo này tách biệt tuyệt đối **Readability (/10)** và **Art (/10)** — không cộng gộp, lấy **điểm thấp hơn (Lower-of-2)** giữa 2 blind critic độc lập (chỉ đọc PNG, không đọc code/YAML/ghi chú tác giả), và phân biệt rạch ròi phần **đã xác minh headless** với phần **chưa kiểm chứng trong Paper + BetterModel + MythicMobs Free client thật**.

---

## 1. Điểm Blind Visual QA (Lower-of-2, tách riêng Readability vs Art)

| Nhóm | Blind Critic A (R / A) | Blind Critic B (R / A) | **Lower-of-2 (R / A)** | Kết luận | Ghi chú trung thực |
|---|---:|---:|---:|---|---|
| **Orbs & 7 Icons** *(Round 3)* | 7 / 7 (`PASS`) | 8 / 7 (`PASS`) | **7 / 7** | **`PASS`** | Cả 2 critic pass; lưu ý nhỏ: góc cầm 3rd-person dummy & thanh chéo mép trên trên cận cảnh. |
| **Creatures (`Dragon`, `Spirit`)** *(Round 3)* | 8 / 8 (`PASS`) | 7 / 7 (`PASS`) | **7 / 7** | **`PASS`** | Cả 2 critic pass; lưu ý nhỏ: hàm dưới rồng đơn giản khi gầm, vây lưng spirit mỏng ở góc trực diện. |
| **Humanoids (`Knight`, `Archer`)** *(Round 4)* | 3 / 5 (`FAIL`) | 5 / 6 (`FAIL`) | **3 / 5** | **`FAIL`** | `Knight` gần đạt (~6/7) sau khi hàn kín khe sau mũ và thả rũ áo choàng; **`Archer volley_3`** là điểm bị trừ mạnh nhất (dây cung cứng, góc tay rút cung và nhịp 3 mũi tên còn yếu trong ảnh tĩnh). |
| **6 Combat VFX** *(Round 4, trước bản sửa cuối)* | 4 / 4 (`FAIL`) | 3 / 3 (`FAIL`) | **3 / 3** | **`FAIL` (trước sửa cuối)** | Critic chấm mù không xem video SamusDev nên chê `shadow_wave_fx` hình vuông (dù video gốc `00:38–00:54` **ĐÚNG** là tường vuông 4 mặt). 4 lỗi thật (`burst` kiểu hàng rào → 6 cánh khói-lửa nghiêng 36°; `teleport` 3 đĩa bánh & cột vuông → 1 vòng xoáy đáy + 6 tia khói xoắn; `blade @ 0.95s` bay lên trời → neo pivot `[0,0,0]` tan xuống vòng xung kích; `wave` khe hở đáy → chân tường đục liền mạch tại `y=0.08`) **đã sửa trực tiếp sau Round 4 và xác nhận bằng PNG mới**, chưa chạy lại blind critic vòng 5. |

- **Ghi chú Renderer:** Render studio `bbmodel-mcp` (Lavapipe `v2_*.png`, `dl_*.png`) làm nhạt/bạc màu cyan phát sáng hơn so với raster không ánh sáng (`strip_*.png`, `display_*.png`).
- **Quyết định đóng gói Phase 3:** Người dùng đã xem gallery v2 đầy đủ (`renders/`) và duyệt chuyển sang Phase 3 (*"ok ddc do"*).

---

## 2. Silent-Playback Verdict & Over-Correction Check

- **Silent-Playback Verdict:**
  - **Đạt rõ:** `Shadow Burst`, `Shadow Wave`, `Shadow Blade` (sau khi sửa pivot `[0,0,0]` tan xuống vòng xung kích), `Shadow Knight` (`combo_slash`), `Shadow Dragon` (`fly_loop`, `summon_roar`), `Shadow Spirit` (`orbit_loop`).
  - **Còn yếu khi tắt tiếng:** `Shadow Archer volley_3` (cần thêm độ bật dây cung & hiệu ứng phóng tên rõ hơn), `Shadow Print recall_flash` (thu gọn nhanh), và `Shadow Dragon breath_fire` (cần particle `SOUL_FIRE_FLAME` runtime từ MythicMobs).
- **Over-Correction Check:**
  - **Đã xử lý washout/tối chết:** Hạ `light_emission` về `0` trên khói tối/tường sóng/bóng print, giữ `3–5` chỉ trên lõi/điểm nhấn cyan; nâng ramp `charcoal`/`armor`/`void_sil` để mặt sau giữ khối.
  - **Các lỗi còn tồn tại đã ghi nhận (không giấu):** góc `top` của `cs_shadow_teleport_fx.png` còn lõi chữ X nhỏ phát sáng ở tâm; `v2_blade_impact.png` còn đường vát tối mảnh nơi `tip_bevel_upper` gặp `tip_spine_mid`; `Shadow Archer volley_3` còn cứng trong contact strip tĩnh.

---

## 3. Bằng chứng định lượng từ công cụ

### A. `bbmodel_studio.py validate` & `bbmodel-mcp` (`12/12` models, `10/10` anim rigs)
| Model | Format | Cubes | Bones | `bbmodel_validate` (Errors / Warn / Passed) | `bbmodel_validate_animations` | Revision |
|---|---|---:|---:|---|---|---|
| `orb_of_shadowmancer` | `java_block` | 59 | 1 | `0 / 1 / True` | — | `8d49e8fabcf07517` |
| `shiny_orb_of_shadowmancer` | `java_block` | 67 | 1 | `0 / 0 / True` | — | `e67746fe548d6524` |
| `shadow_knight_fx` | `free` | 60 | 19 | `0 / 37 / True` | `idle_loop,combo_slash`: `0 err / 1 warn` | `c7d0952d70889e17` |
| `shadow_archer_fx` | `free` | 55 | 16 | `0 / 46 / True` | `idle_loop,volley_3`: `0 err / 0 warn` | `d2f69ae0e3b9c6e8` |
| `shadow_dragon_fx` | `free` | 82 | 19 | `0 / 86 / True` | `fly_loop,summon_roar,breath_fire`: `0 err / 3 warn` | `e7922b5d4f2d6816` |
| `shadow_spirit_fx` | `free` | 39 | 8 | `0 / 39 / True` | `orbit_loop,curse_flare`: `0 err / 2 warn` | `5305e6c0561f071b` |
| `shadow_burst_fx` | `free` | 13 | 12 | `0 / 16 / True` | `burst`: `0 err / 2 warn` | `f1f9d8bef1b54876` |
| `shadow_print_fx` | `free` | 10 | 7 | `0 / 0 / True` | `idle_loop,recall_flash`: `0 err / 0 warn` | `63d95129a2acf960` |
| `shadow_teleport_fx` | `free` | 11 | 9 | `0 / 22 / True` | `rift_open`: `0 err / 0 warn` | `59f2b35056748598` |
| `shadow_arrow_fx` | `free` | 18 | 2 | `0 / 0 / True` | `fly_loop`: `0 err / 1 warn` | `4c60470487cde416` |
| `shadow_wave_fx` | `free` | 8 | 1 | `0 / 7 / True` | `wave_expand`: `0 err / 0 warn` | `5f0c7b3aa4d285b6` |
| `shadow_blade_fx` | `free` | 28 | 5 | `0 / 0 / True` | `strike_drop`: `0 err / 0 warn` | `0e78bef25160349d` |

*(Ghi chú: `bbmodel_studio.py validate` đạt `CLEAN (0 errors, 0 warnings)` trên toàn bộ 6 VFX sau bản sửa cuối, cũng như Humanoids/Creatures/Orbs ở các vòng kiểm định trước. Các cảnh báo trong `bbmodel-mcp` trên mob/VFX là thông báo hình học plane mảnh không chặn runtime.)*

### B. `bbmodel_export_java_block` & `delivery.py` Verification (2 Orbs)
- **`orb_of_shadowmancer`**: `59 elements`, `texture_size: [128, 128]`, `light_emission: [5, 5, 5]` (3 lõi phát sáng), đủ 8 `display` slots, single-axis rotations `{x, y, z} × {-45, 0, 45}`, `delivery.py --preset staff --itemsadder modern --mc 1.21.4 --expect-sha256` → **`exit=0`**.
- **`shiny_orb_of_shadowmancer`**: `67 elements`, `texture_size: [128, 128]`, `light_emission: [5, 5, 5]` (3 lõi phát sáng), đủ 8 `display` slots, single-axis rotations `{x, y, z} × {-45, 0, 45}`, `delivery.py --preset staff --itemsadder modern --mc 1.21.4 --expect-sha256` → **`exit=0`**.

### C. `motion_qa.py --ground` (bản VFX cuối + Humanoids)
- `shadow_burst_fx:burst` (`11 samples`), `shadow_wave_fx:wave_expand` (`15 samples`), `shadow_blade_fx:strike_drop` (`21 samples`), `shadow_teleport_fx:rift_open` (`11 samples`), `shadow_print_fx:recall_flash` (`8 samples`), `shadow_knight_fx:combo_slash` (`35 samples`), `shadow_archer_fx:volley_3` (`33 samples`): tất cả **`lowest_y: 0.0`, `review: []`**.

### D. `bbmodel_studio.py validate-pack --profile class --mc 1.21.4`
- `items: 2`, `bettermodel_vfx: 10`, `skills_defined: 21`, `skills_referenced: 20`, **`errors: []`**, **`runtime_tested: false`**.
- **2 cảnh báo `no light_emission` của v1 trên 2 Orb đã được xóa sạch.** Chỉ còn 7 thông báo `icon_*: outside explicit model path check` (vì ItemsAdder dùng `generate: true`).

### E. `ffprobe` Âm thanh 4 lớp (13 file `.ogg`)
Toàn bộ **13 / 13 file** đều là **`vorbis, 44100 Hz, 1 channel (mono), peak = 0.88 (~ -1.1 dB)`**:
`dark_monarch_curse` (`0.65s`), `dark_monarch_hum` (`0.90s`), `shadow_archer_shoot` (`0.28s`), `shadow_blade_strike` (`0.46s`), `shadow_burst_cast` (`0.35s`), `shadow_burst_impact` (`0.45s`), `shadow_dragon_roar_breath` (`1.15s`), `shadow_knight_slash` (`0.34s`), `shadow_knight_spin` (`0.62s`), `shadow_knight_summon` (`0.72s`), `shadow_teleport_blink` (`0.42s`), `shadow_teleport_recall` (`0.48s`), `shadow_wave_slow` (`0.52s`).

### F. 20 TPS Combat Sync Alignment
- `Shadowmancer_ShadowBurstImpact`: `duration=10` khớp `shadow_burst_fx:burst` (`0.50s`).
- `Shadowmancer_ShadowTeleport_Cast/Return/Dismount`: `duration=10` khớp `shadow_teleport_fx:rift_open` (`0.50s`).
- `Shadowmancer_ShadowBladeStrike`: **`delay 8`** khớp chính xác khoảnh khắc mũi kiếm chạm đất `0.40s` trong `shadow_blade_fx:strike_drop`.

---

## 4. Phạm vi ĐÃ xác nhận vs CHƯA kiểm chứng

| ĐÃ xác nhận (Headless / Automated) | CHƯA kiểm chứng (cần Paper server live) |
|---|---|
| Cấu trúc `.bbmodel`, animation 20 TPS, export Java JSON + `delivery.py` SHA-256 | Cảm giác chơi thật (FPS/TPS, độ mượt `mxOrbital` / `mxVfx` follow player, ping) |
| 60 ảnh render trong [`renders/`](renders/) (`hero`, `cs_*`, `dl_*`, `strip_*`, `display_*`, `clay_*`) | Bloom emissive `_e.png` dưới lighting vanilla / Iris / Sodium / OptiFine |
| `bbmodel_studio.py validate-pack` (`0 errors`), `ffprobe` 13 mono `.ogg` | Góc cầm 1st/3rd-person thực tế, alpha sorting/z-fighting và shadow casting của VFX planes |
| `PackValidatorEngine`, `WeaponRegistry` (3 orbs, 3 forms, 6 triggers), `ShadowmancerPackContractTest` | Particle runtime (`SOUL_FIRE_FLAME`, `SMOKE`, `SQUID_INK`, `SOUL`), hit-tick sync & cân bằng sát thương PvE/PvP trên Paper 1.21.4+ / BetterModel / MythicMobs Free |
| 0 dependency vào plugin Premium (MMOItems, ModelEngine, MythicMobs Premium...) | Cài đặt thực tế `/bm reload`, `/mm reload`, `/mx reload`, `/iazip` |
