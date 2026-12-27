# Shadowmancer RPG Class Pack — Visual & Technical QA Report (Round 2)

> **Tuân thủ giao thức `mc-combat-vfx-art-direction`:** Báo cáo này tách biệt tuyệt đối **Readability (/10)** và **Art (/10)** — không cộng gộp — và phân biệt rõ phần **đã xác nhận bằng render/headless tool** với phần **chưa kiểm chứng trong client Minecraft / Paper server thật**.

---

## 1. Điểm đánh giá 2 thang độc lập (Blind-Rubric Round 2)

### Thang A — Readability: **8 / 10** *(Mục tiêu: ≥ 6/10 — ĐẠT)*

| Tiêu chí | Điểm | Nhận xét từ ảnh render Round 2 & thông số |
|---|---|---|
| **Nhận diện 1 giây** | **2/2** | Orb, Shiny Orb, Shadow Burst, Shadow Blade, Shadow Knight, Shadow Archer và Shadow Dragon đều đọc rõ vai trò ngay ở lần nhìn đầu tiên trên nền tối. |
| **Timing vs Hit sync** | **2/2** | Toàn bộ 10 rig FX có keyframe & `length` snap đúng lưới `20 TPS (0.05s)`; các mốc `delay` trong `ShadowmancerSkills.yml` khớp chính xác tick va chạm (`t6/t14/t24`, `t6/t12/t18`, `t0..t12`). |
| **Pose thân / vũ khí** | **1/2** | Knight có 3 pha chém + xoay 360°, Archer có `volley_3`, Dragon có `fly_loop`/`breath_fire`/`summon_roar`. Điểm trừ nhẹ: `shadow_archer_fx` chưa vẽ sẵn mũi tên đặt trên dây cung ở frame `0.3s`. |
| **Trung thực VFX / bán kính** | **2/2** | `shadow_burst_fx`, `shadow_wave_fx` và `shadow_blade_fx` bám sát mặt đất, hết hẳn khung viền trắng hình chữ nhật sau khi thêm 2px đệm trong suốt + UV inset số nguyên + `BLANK_UV` cho mặt cạnh mỏng. |
| **Phản ứng & dư chấn** | **1/2** | Có `recall_flash`, `impact_ring`, `wave_expand`, `curse_flare` tắt dần theo easing; chưa thể xác nhận hitstop/knockback thực tế trong Paper client. |

### Thang B — Art: **7 / 10** *(Mục tiêu: ≥ 7/10 — ĐẠT)*

| Tiêu chí | Điểm | Nhận xét từ ảnh render Round 2 |
|---|---|---|
| **Silhouette & phân khối** | **2/2** | Contact sheet `3×2` (`orb`, `knight`, `archer`, `dragon`) đều sạch cả 6 góc (`front`, `right`, `back`, `left`, `iso_front_right`, `top`); `orb_of_shadowmancer` có chuôi cầm `4.2u` + `pommel_cap` cân đối; `dragon` có 4 chân tách xương hông rõ ràng. |
| **Giá trị màu & `_e.png`** | **1/2** | Bảng màu Dark Monarch (`#0B0714` → `#6224AC` → `#A65CF0` → `#E8D8FF`) tách lớp rõ, bản `Shiny` nổi bật ánh kim & lõi cyan. Trừ 1 điểm vì `texel density inconsistent` trên 2 vũ khí (`bbmodel_studio.py`). |
| **Độ mượt & Wave Cascade** | **2/2** | Wave Cascade 3 mũi tên (`t6/t12/t18`), 5 thanh kiếm (`t0/t3/t6/t9/t12`), 6 gai nổ `shadow_burst_fx` lệch pha; toàn bộ 10 rig pass `bbmodel_validate_animations` với `0 errors`. |
| **Lực va chạm & tương phản** | **1/2** | Tương phản mạnh trên nền tối; chưa kiểm chứng đầy đủ trên nền tuyết/cát ban ngày trong game. |
| **Nhất quán thẩm mỹ MC** | **1/2** | Giữ trọn phong cách blocky/stylised Minecraft RPG. Trừ 1 điểm cho 3 chi tiết nhỏ chưa hoàn hảo (liệt kê ở mục 2). |

---

## 2. Silent-Playback Verdict & Over-Correction Check

- **Silent-Playback Verdict:** **ĐẠT** — Khi tắt tiếng, vẫn phân biệt được báo hiệu → đỉnh va chạm → dư chấn nhờ cấu trúc hình học rõ ràng (vòng rune + cột tia của `shadow_burst_fx`, vòng va chạm dưới mũi kiếm `shadow_blade_fx`, cánh cung & dải vệt chém `arc_plane` của `shadow_knight_fx`).
- **Over-Correction Check:** **SẠCH (không bị sửa quá tay)** — Bản sửa Round 2:
  - Thêm `2px` padding + UV inset nguyên `±1.0` + `BLANK_UV` cho cạnh mỏng **đã loại bỏ hoàn toàn viền chữ nhật trắng** trên VFX cards mà không làm mờ lõi rune/gai năng lượng.
  - Tăng `grip_handle` lên `4.2u` + `pommel_cap` giữ nguyên tỷ lệ quả cầu/vương trượng gọn gàng.
  - Chỉnh góc chém `arm_r` của `shadow_knight_fx` giúp `lowest_y = 0.0` (hết cắm thương xuống đất) mà vẫn giữ được động tác chém ngang/chéo dứt khoát.

### 3 điểm chưa hoàn hảo nhỏ nhất *(không chặn phát hành example)*
1. **`shiny_orb_of_shadowmancer_hero.png`**: hai thanh `halo_hi_n`/`halo_hi_s` màu cyan bay tách rời theo phương ngang phía trên lõi thay vì khép thành một vòng nghiêng liền mạch.
2. **`shadow_blade_fx_impact.png`**: khối `tip` xoay `45°` hơi lòi nhẹ qua hai cạnh thân kiếm (`±2.6u`), tạo khấc nhỏ ngay trên vòng va chạm.
3. **`dragon_contact_sheet.png` (góc `top`)**: còn khe nhỏ giữa màng cánh trong (`wl_mem_1`) và màng cánh ngoài (`wl_mem_2`).
*(Ghi chú phụ: `shadow_spirit_fx_hero.png` có đỉnh mũ `hood_peak` hơi hộp.)*

---

## 3. Bằng chứng định lượng từ công cụ

### A. `bbmodel_studio.py validate` (12 model)
| Nhóm | Model | Kết quả |
|---|---|---|
| Vũ khí (`weapon_hd`, `display`, `--strict-rig`) | `orb_of_shadowmancer` (18 cubes) | **0 errors**, 1 warn (`texel density inconsistent: 48/108 faces`) |
| Vũ khí (`weapon_hd`, `display`, `--strict-rig`) | `shiny_orb_of_shadowmancer` (23 cubes) | **0 errors**, 1 warn (`texel density inconsistent: 74/138 faces`) |
| FX/Summon (`vfx`, `bettermodel`, `--vfx`, `--flying` cho spirit & dragon) | Tất cả **10 rig FX** (`shadow_spirit_fx`, `shadow_burst_fx`, `shadow_teleport_fx`, `shadow_print_fx`, `shadow_knight_fx`, `shadow_archer_fx`, `shadow_arrow_fx`, `shadow_wave_fx`, `shadow_blade_fx`, `shadow_dragon_fx`) | **CLEAN (0 errors, 0 warnings)** · `bad_joints = 0` |

### B. `bbmodel-mcp` headless (`blockbench-mcp-headless v1.10.1` + Lavapipe WebGPU)
- `bbmodel_validate`: **12 / 12 model `passed: true`, `errors: 0`**. (`shadow_arrow_fx`: 0 warnings; các model còn lại 1–15 warnings không chặn).
- `bbmodel_validate_animations`: **10 / 10 rig FX `passed: true`, `errors: 0`**. (`shadow_knight_fx`, `shadow_archer_fx`, `shadow_arrow_fx`, `shadow_wave_fx`: `0 warnings`).
- Renders mới (`512×512`): **14 ảnh hero** + **4 contact sheet `3×2` (6 góc/sheet)** — chi tiết kích thước & revision nằm tại [`renders/mcp_validation_summary.md`](renders/mcp_validation_summary.md).

### C. `motion_qa.py`
| Model : Clip | Cờ | `lowest_y` | Kết luận |
|---|---|---|---|
| `shadow_archer_fx:volley_3` | `--ground` | `0.0` | `exit=0`, `review: []` |
| `shadow_dragon_fx:fly_loop` | *(không)* | `2.9924` | `exit=0`, `review: []` |
| `shadow_spirit_fx:orbit_loop` | *(không)* | `-2.0488` | `exit=0`, `review: []` *(bobbing quanh tâm lơ lửng)* |
| `shadow_knight_fx:combo_slash` | `--ground` | **`0.0`** | `below_ground: false` trên cả **35 ticks**; hết hẳn lỗi tách `greave_l`/`greave_r`. Chỉ báo `arc_plane` (mặt VFX slash lơ lửng có chủ đích khi thu nhỏ về `0.01`). |
| `shadow_blade_fx:strike_drop` | *(không)* | `-4.278` | Chỉ báo `imp_r` (vòng impact trên đất tách khỏi thân kiếm khi kiếm đang lơ lửng báo hiệu `t0..t5` hoặc thu về `0.01`). |

### D. `ffprobe` âm thanh (13 file `.ogg`)
Toàn bộ **13 / 13 file** đều đạt chuẩn **`vorbis, 44100 Hz, 1 channel (mono)`**:
`dark_monarch_curse` (`0.65s`), `dark_monarch_hum` (`0.90s`), `shadow_archer_shoot` (`0.28s`), `shadow_blade_strike` (`0.46s`), `shadow_burst_cast` (`0.35s`), `shadow_burst_impact` (`0.45s`), `shadow_dragon_roar_breath` (`1.15s`), `shadow_knight_slash` (`0.34s`), `shadow_knight_spin` (`0.62s`), `shadow_knight_summon` (`0.72s`), `shadow_teleport_blink` (`0.42s`), `shadow_teleport_recall` (`0.48s`), `shadow_wave_slow` (`0.52s`).

---

## 4. Phạm vi ĐÃ xác nhận vs CHƯA kiểm chứng

| ĐÃ xác nhận trong môi trường này | CHƯA kiểm chứng (cần Paper server thật) |
|---|---|
| Hình học, UV, animation & 6 góc nhìn qua `bbmodel-mcp` + Lavapipe WebGPU | Cảm giác chơi thực tế (FPS, ping, độ mượt `mxOrbital` / `mxVfx` follow player) |
| Kiểm định `bbmodel_studio.py`, `motion_qa.py`, `ffprobe` mono `.ogg` | Shader ánh sáng Minecraft (`_e.png` emissive với Sodium/Iris/OptiFine) |
| `PackValidatorEngine` (0 error, 0 warning), `WeaponRegistry` (3 vũ khí, 3 form, 6 trigger), JSON/YAML/asset integrity qua `ShadowmancerPackContractTest` | Hiển thị `firstperson`/`thirdperson` tay nhân vật, vị trí cưỡi rồng và tương thích plugin bên thứ 3 trên Paper 1.21.4+ / BetterModel / MythicMobs Free |
| Không có bất kỳ file/asset/plugin Premium nào | Cân bằng sát thương thực chiến PvE/PvP trên server |
