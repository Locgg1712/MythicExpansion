# Neo Prism Shuriken — QA Report (V2.4 · World-Space Scale, Ground Clearance & Video-Fidelity Polish)

## 1. Tổng quan kỹ thuật (Static, Headless WebGPU & Audio)

| Hạng mục | Kết quả | Chi tiết |
| --- | --- | --- |
| **Main Weapon** ([neo_prism_shuriken.bbmodel](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/models/neo_prism_shuriken.bbmodel)) | **0 errors / 1 WARN** | Giữ nguyên bản khối 3D V1 (`da0fb67`): 33 cubes, 6 bones, `display.gui: [0,0,45]`, 15 màu duy nhất (≤ 28), white-core `3.0%` (≤ 20%). `bbmodel-mcp validate`: `errors=0, passed=True`. WARN dự kiến: lệch mật độ texel (`100/198` faces > 25% so với median `4.95 px/u`). |
| **10 BetterModel VFX** (`BetterModel/models/*.bbmodel`) | **10/10 CLEAN** | Tất cả `0 errors, 0 warnings` với `--tier vfx --target bettermodel --strict-rig`. Toàn bộ **10/10 VFX có mọi pixel đặc nằm trên mặt đất (`opaque_y > 0.0b`)**. `nps_vfx_plasma_wings` `512×256` lông vũ cong Bezier (bỏ hoàn toàn lông teal thừa ngoài chóp). `orbit_laser` nghiêng `58°–64°` hướng visor vào đấu trường. 100% keyframe đúng lưới **20 TPS (`0.05s`)**, tối đa `20` bones. |
| **Pack Validators** | **CLEAN (0/0)** | Cả `tools/mc3d/bbmodel_studio.py validate-pack` và `.agents/skills/mc-classpack-recreation/scripts/bbmodel_studio.py validate-pack --profile class` đều báo `CLEAN (0 errors, 0 warnings)` (34 skills defined, 31 referenced). |
| **Audio (4-Layer Cyber-Neon)** | **22/22 OggS hợp lệ** | `44100 Hz` mono, độ dài `0.22–0.95s`, peak `0.772–0.883`, `0` file clipping. Khớp 22/22 sound ID trong `NeoPrismShurikenSkills.yml` và `sounds.json`. |
| **Packaging (Dual-Format)** | **PASS** | `resourcepack-final.zip` (27 files, `159,038` bytes, `pack_format: 46`, `min_format: 46`, `max_format: 98`), `ItemsAdder.zip` (28 files, `164,715` bytes, prefix `contents/` sạch), `handoff.json` schema 3 (`light_emission_elements: 26`, `vfx: 10`). |

### SHA-256 Artifacts chính (V2.4)
- `resourcepack-final.zip`: `f0b8184dc754bf330f985c3bee1411adf2a71828d4a613b862c4575bbf3513d7`
- `ItemsAdder.zip`: `630038c32f4428f14a989c8de5f06956778bd878c9b6f19431f746f12a338e32`
- `handoff.json`: `e16d3937a6a16d4bd7e336c1cbc6b91488b564d49b0669e8868cdf44e955eb5c`
- `models/neo_prism_shuriken.bbmodel`: `72f20d9525be2d1505516aed052ab1782912372dc2c52563c2857d1fba8462f8`
- `models/neo_prism_shuriken_native.json`: `daa34efd4cf985acaa54d50551deaf15cd38f4f243179926dc031dd755c8d528`
- `BetterModel/models/nps_vfx_collapse_domain.bbmodel`: `da501a6711a01a0af9ca79b2841f45b69dacd2b48719ac3eb32c83341ca24a97`
- `BetterModel/models/nps_vfx_plasma_wings.bbmodel`: `99d81a45095e1a46f1365c3ccc4799e6a4bd5d513f91352df68e788e31c54065` (`512×256`, Paper `26.3` `bm reload`: `10/10` models, `988.845 KB`, `128 ms`, `0` errors)

---

## 2. Thiết kế lại theo Ảnh Gốc Từng Giây (V2 → V2.1)

Dựa trên toàn bộ **66 ảnh gốc từng giây (`00s.png`–`66s.png`)** trong thư mục Drive tham khảo, V2 tái dựng lại toàn bộ silhouette, hình học và phối màu của vũ khí cùng 10 VFX, và được đối chiếu trực tiếp tại `renders/reference_vs_recreation.png`:

1. **Vũ khí chính ([build_neo_prism_weapon.py](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/generators/build_neo_prism_weapon.py))**: Hub vuông kim loại warm-gunmetal đặc (unlit) + biểu tượng cyber-visor / split-V hồng neon nổi + 4 lưỡi diều sắc vát **ở 4 góc chéo (`NE/NW/SE/SW`, ±45°)** chuyển sắc `Cyan → Blue-Violet → Hot Magenta`; sửa lỗi `Inverted Java bounds` (28 phần tử `blade_*`) và chuyển `display.gui` về `[0, 0, 0]`.
2. **`nps_vfx_shuriken_proj`**: Hub vuông visor + 4 cánh chéo + **2 tia laser hồng bắn thẳng đối xứng 2 phía** (`orbit_laser`), nối sát gốc tia vào tâm hub (`bad_joints: 5.0u → 0.0u`).
3. **`nps_vfx_x_slash` (V2.1 fix)**: 4 mũi thương năng lượng hồng mảnh tách biệt, tỏa đối xứng thành chữ **X có tâm rỗng** (sửa lỗi cộng dồn trục Y ở V2 khiến tách thành V / Λ).
4. **`nps_vfx_lotus_tether`**: Sen hồng 4 cánh nở rộng + 4 nụ kim cương cyan + 4 phi tiêu trắng-tím xoay quanh (`tether_loop` liền seam); `barrage_charge` ẩn phi tiêu để chỉ xoay đài sen hồng.
5. **`nps_vfx_vortex_cross` (V2.1 fix)**: Bệ vuông viền đôi cyan + 3 dải ray (2 magenta + 1 cyan) + luồng gió plasma mảnh mượt (bỏ họa tiết caro sọc) + **4 tia sáng neo đúng 4 đầu ray** + vòng X-vortex ngang đối xứng cân bằng tại `t=1.15s`.
6. **`nps_vfx_collapse_domain`**: Đấu trường **bát giác** viền cyan + đĩa tâm tím-hồng + 2 sóng plasma cyan-trắng + cột sét xoắn dọc + dải xoắn kép tím + 6 mũi lao chéo tỏa ra (`20/20` bones, bỏ khối hộp đen & thanh ghế công viên của V1).
7. **`nps_vfx_ground_crack`**: Vết nứt sét phân nhánh magenta-violet có lõi cyan mảnh.
8. **`nps_vfx_updraft_vortex`**: Đế sen hồng 4 cánh + tháp xoắn kép ruy-băng tím-hồng + lưỡi gió trắng-hồng lượn xung quanh.
9. **`nps_vfx_plasma_wings` (V2.1 fix)**: Cánh thiên thần cyber nhiều lớp lông (trắng-cyan → xanh-tím → 5 lông magenta xòe rộng), thu gọn khớp `mid/tip` vào trong (`14.5→11.8`, `30.5→25.8`) để không hở khe khi vỗ (`wings_glide` liền seam).
10. **`nps_vfx_orbiter` (V2.1 fix)**: Thay khối hộp `orb_core` (tạo vòng halo lơ lửng phía trên) bằng **3 đĩa phát sáng trực giao** giao tại tâm `[0, 8, 0]` và nối liền đuôi sao chổi cong về `z=0.0`.
11. **`nps_vfx_glitch_spikes`**: Cụm tinh thể tím-hồng vỡ 3D lơ lửng quanh `y=16u` kèm mảnh vụn pixel ngoài rìa.

---

## 3. Trạng thái Chấm Mù Thị Giác & Lịch sử V1

- **V2 Blind Visual QA (`blocked_by_quota`)**: Hai giám khảo độc lập mới (`Judge 1`: `573aa51789cec10138f726a66fc55b01`, `Judge 2`: `b1be0343a4d723b2557473431281e712`) đều bị chặn ngay khi khởi chạy do lỗi **`generic::resource_exhausted: Individual quota reached`**. Báo cáo này **không bịa đặt điểm số V2**. Có thể chạy lại 2 giám khảo mù sau khi quota được làm mới hoặc khi người dùng chọn model khác.
- **V2.1 Direct Visual Inspection (`passed`)**: Đã kiểm tra trực quan toàn bộ `renders/reference_vs_recreation.png` (10 cặp đối chiếu) và cả 15 bảng ảnh QA WebGPU trên nền Đêm `#0D0F18` / Tuyết `#DCE8F5`. Không còn lỗi tách đôi chữ X, vòng halo rời, khe khớp cánh, họa tiết caro hay X-burst lệch.
- **Lịch sử V1 Baseline (Round 4)**: Trước khi thiết kế lại theo ảnh gốc từng giây, V1 đạt 4 vòng chấm mù (lấy điểm thấp hơn giữa 2 giám khảo): Round 1 `5/5`, Round 2 `5/5`, Round 3 `5/5`, Round 4 **`Readability 6/10` / `Art 6/10`** (Judge 2: `6/7`).

---

## 4. Ranh giới kiểm chứng (Bắt buộc minh bạch)

### ĐÃ xác nhận (tĩnh, headless WebGPU, âm thanh & contract test)
- Hình học V2.1, UV, bảng màu 18 màu, mặt nạ `_e.png`, `strict-rig` (10/10 VFX `CLEAN`, vũ khí `0` lỗi), `bbmodel-mcp validate` + `validate_animations` (11/11 `0 issues`), 100% keyframe đúng lưới 20 TPS.
- Toàn bộ 22 file Ogg Vorbis `44100 Hz` mono hợp lệ, `sounds.json` & skill IDs khớp tuyệt đối.
- Cấu trúc gói `resourcepack-final.zip`, `ItemsAdder.zip`, `handoff.json`, injection `light_emission: 15` (`25` phần tử), cả 2 `validate-pack` đều `CLEAN`.
- Đối chiếu trực quan ảnh gốc vs WebGPU (`reference_vs_recreation.png`) và 15 ảnh render QA V2.1 trên nền `#0D0F18` & `#DCE8F5`.

### CHƯA kiểm chứng hoặc đang bị chặn
- **Chấm mù V2 bằng 2 subagent độc lập**: bị chặn bởi `Individual quota reached`.
- **Client Minecraft `26.3` đồ họa thật**: độ rực/bloom `light_emission: 15` dưới Vanilla / Iris / OptiFine; góc cầm First/Third-Person & clipping của `plasma_wings` trên giáp/cape; hiệu ứng `glow=true`, alpha sorting & moiré của BetterModel `3.10+` và đường bay `mxCamera` từ góc nhìn người chơi.

---

## 5. Kiểm chứng thực tế trên Server Paper 26.3 V2.4 (`7/7` kỹ năng + vật lý thật + World-Space Clearance)

- **Stack chạy thật:** `Paper 26.3-280` (Java `25.0.5.1`) + `MythicMobs Free 5.14.0` + `BetterModel 3.10.0-SNAPSHOT-569` + `MythicExpansion 3.4.0-mc.26.x`.
- **Khởi động & reload:** `0` lỗi / `0` warning từ `MythicExpansion`, `MythicMobs`, `BetterModel` (chỉ có dòng thông báo dev build `569` của BetterModel). `mx validate`: `Scanned 7 YAML file(s), 0 skill(s), 2 weapon(s): 0 error(s), 0 warning(s).`; `mm reload`: `37 skills, 19 mobs, 5 mythic items`; `bm reload`: **`10/10` model (`988.845 KB`) trong `128 ms`**, tạo pack `45 ms`.
- **Kiểm toán `BetterModel/build.zip`:** `1,012,577` bytes, `3,054` entries, `197` PNG, `2,758` model JSON (`use-obfuscation: true`). JSON biên dịch của BetterModel **không** chèn `element.light_emission` (`0/50` file mẫu) — hiệu ứng phát sáng ban đêm do `mxVfx glow=true;glowColor=...` qua `BetterModelBridge` điều khiển ở runtime.
- **TPS runtime (`mx debug perf`):** **`19.98`** (`Throttle=1x`), `AuraEngine avg=254.3µs`, `BulletEngine avg=5425.2µs`, `OrbitalEngine avg=745.9µs`, `Resources: projectiles=0 bullets=0 tasks=0 models=0 hitboxes=0` sau khi dọn.

### Bảng tỉ lệ không gian thực & độ hở mặt đất (`10/10` VFX `opaque_y > 0.0b`)

| VFX Model | `scale` | `up` (blocks) | Dải `opaque_y` thực (blocks) | Đánh giá |
| --- | :---: | :---: | :---: | :---: |
| `nps_vfx_shuriken_proj` (`bullet`) | `0.65` | `0.00` | `[+0.248 .. 0.43]` | Khớp `f_008`/`f_014` |
| `nps_vfx_x_slash` | `0.95` | `0.90` | `[+0.774 .. 2.45]` | Tâm X rỗng, trên đất |
| `nps_vfx_lotus_tether` | `1.15` | `0.00` | `[+0.124 .. 1.05]` | Hoa sen hồng tươi `f_019` |
| `nps_vfx_vortex_cross` | `1.15` | `0.00` | `[+0.086 .. 0.72]` | Không z-fighting |
| `nps_vfx_collapse_domain` | `1.45` | `0.00` | `[+0.105 .. 10.33]` | Gai tinh thể vuốt gốc, 0 xuyên đất |
| `nps_vfx_ground_crack` | `1.45` | `0.00` | `[+0.114 .. 0.93]` | Không z-fighting |
| `nps_vfx_updraft_vortex` | `1.25` | `0.00` | `[+0.078 .. 4.84]` | Cao `~4.8b` khớp `f_041`/`f_048` |
| `nps_vfx_plasma_wings` | `0.74` | `0.35` | `[+1.024 .. 2.26]` | Sải `~5.0b` ôm vai khớp `f_046` |
| `nps_vfx_orbiter` | `0.85` | `1.00` | `[+1.276 .. 1.57]` | Quỹ đạo quanh eo |
| `nps_vfx_glitch_spikes` | `1.15` | `0.00` | `[+0.575 .. 2.88]` | Cụm tinh thể lơ lửng |

### Bảng kết quả `7/7` kỹ năng V2.4 (`NPS_LiveDummy` `500 HP`, `NoAI: false`, `MovementSpeed: 0.0`)

| Kỹ năng | HP trước → sau | Vật lý đo được (`Pos`) | Kết quả |
| --- | --- | --- | :---: |
| **Passive — Glitch Counter** | `500 → 489.47 / 489.47` (`-10.53`) | Đẩy lùi `z: 3.0 → 6.24`, `(2,3) → (3.79, 5.69)` sau `/damage 2` thật | **PASS** |
| **1. Cyber Ricochet** (`scale=0.65`) | `500 → 490.55 / 492.35 / 491.50` | Đẩy `z: 4.0 → 5.75–5.97` (`idle` spin + `text=§r` + trail + 3 bounce) | **PASS** |
| **2. Cyber Tether** | `500 → 478.60 / 478.60` (`-21.40`) | **Kéo đối xứng vào tâm `x: ±3.50 → ±0.75`** (`z=5.0` giữ nguyên) | **PASS** |
| **3. Cyber Vortex Cross** | Mid `492.62` → Final `475.79` (`-24.21`) | **Mid-pull `x: ±4.00 → +2.51/-2.57`, `y: 65 → 67.03`**, burst đẩy ra `+3.90/-3.96` | **PASS** |
| **4. System Collapse (ULT)** | `500 → 435.32 / 435.32 / 435.32` (`-64.68`) | Đủ 3 laser `120°` (`orbit_laser` nghiêng `58°–64°`) + overload `t47` + crack `t68`, đẩy `(0,5.99), (±4.35,4.35)` | **PASS** |
| **5. Plasma Updraft** | `500 → 493.70 / 493.70` (`-6.30`) | Caster phóng lên **`y: 65.0 → 72.96, z: 0 → 1.47`**; dummy `(0,3)→(0,5.64)`, `(2,2)→(3.87,3.87)` | **PASS** |
| **6. Binary Barrage** (`giant=1.45`) | `500 → 468.51 / 468.51 / 459.07` | Nova đẩy văng `(0,4)→(0,11.19)`, `(±2,4)→(±4.78–4.95, 9.56–9.91)` | **PASS** |
