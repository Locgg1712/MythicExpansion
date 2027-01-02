# Neo Prism Shuriken — QA Report (V2.3 · V1 Sculpted Weapon + Feathery 512×256 Wings)

## 1. Tổng quan kỹ thuật (Static, Headless WebGPU & Audio)

| Hạng mục | Kết quả | Chi tiết |
| --- | --- | --- |
| **Main Weapon** ([neo_prism_shuriken.bbmodel](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/models/neo_prism_shuriken.bbmodel)) | **0 errors / 1 WARN** | Khôi phục bản khối 3D V1 (`da0fb67`): 33 cubes, 6 bones, `display.gui: [0,0,45]`, 15 màu duy nhất (≤ 28), white-core `3.0%` (≤ 20%). `bbmodel-mcp validate`: `errors=0, passed=True`. WARN dự kiến: lệch mật độ texel (`100/198` faces > 25% so với median `4.95 px/u`). |
| **10 BetterModel VFX** (`BetterModel/models/*.bbmodel`) | **10/10 CLEAN** | Tất cả `0 errors, 0 warnings` với `--tier vfx --target bettermodel --vfx --strict-rig`. `nps_vfx_plasma_wings` nâng cấp lên atlas **`512×256`** vẽ lông vũ cong Bezier mượt nhiều lớp; `nps_vfx_shuriken_proj` có animation **`idle`** spin. 100% keyframe đúng lưới **20 TPS (`0.05s`)**, tối đa `20` bones. |
| **Pack Validators** | **CLEAN (0/0)** | Cả `tools/mc3d/bbmodel_studio.py validate-pack` và `.agents/skills/mc-classpack-recreation/scripts/bbmodel_studio.py validate-pack --profile class` đều báo `CLEAN (0 errors, 0 warnings)` (34 skills defined, 31 referenced). |
| **Audio (4-Layer Cyber-Neon)** | **22/22 OggS hợp lệ** | `44100 Hz` mono, độ dài `0.22–0.95s`, peak `0.772–0.883`, `0` file clipping. Khớp 22/22 sound ID trong `NeoPrismShurikenSkills.yml` và `sounds.json`. |
| **Packaging (Dual-Format)** | **PASS** | `resourcepack-final.zip` (27 files, `159,038` bytes, `pack_format: 46`, `min_format: 46`, `max_format: 98`), `ItemsAdder.zip` (28 files, `164,715` bytes, prefix `contents/` sạch), `handoff.json` schema 3 (`light_emission_elements: 26`, `vfx: 10`). |

### SHA-256 Artifacts chính (V2.3)
- `resourcepack-final.zip`: `2d68de15f26639ab238dc608bd6e76cd3f12c87d9851797665d0461974c42e66`
- `ItemsAdder.zip`: `8a421c898935c9fed27a091a82b754c9b5ab7768e4ff95b3071effe7e05c390a`
- `handoff.json`: `a180560bb0511a3897dc9757fc3d2735f3fe0dabd7f829f9f5ba21e6a7d591e7`
- `models/neo_prism_shuriken.bbmodel`: `72f20d9525be2d1505516aed052ab1782912372dc2c52563c2857d1fba8462f8`
- `models/neo_prism_shuriken_native.json`: `daa34efd4cf985acaa54d50551deaf15cd38f4f243179926dc031dd755c8d528`
- `BetterModel/models/nps_vfx_plasma_wings.bbmodel`: `7ec7617929e7a9d3703578d66903979983a5cb5e682f204097096440eb6017b2` (`512×256`, Paper `26.3` `bm reload`: `10/10` models, `990.588 KB`, `105 ms`, `0` errors)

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

## 5. Kiểm chứng thực tế trên Server Paper 26.3 (7/7 kỹ năng + vật lý thật)

- **Stack chạy thật:** `Paper 26.3-280` (Java `25.0.5.1`) + `MythicMobs Free 5.14.0` + `BetterModel 3.10.0-SNAPSHOT-569` + `MythicExpansion 3.4.0-mc.26.x`.
- **Khởi động & reload:** `0` lỗi / `0` warning từ cả 3 plugin (`mx validate`: `0/0`; `mm reload`: `37 skills, 19 mobs, 5 mythic items`; `bm reload`: **`10/10` model (`901.803 KB`) trong `113 ms`**).
- **TPS runtime (`mx debug perf`):** **`19.78`** (`Throttle=1x`), `AuraEngine avg=250.7µs`, `BulletEngine avg=5297.0µs`, `OrbitalEngine avg=634.1µs`, `models=0 bullets=0 tasks=0` sau khi kết thúc.

### 7 chỉnh sửa đối chiếu video ↔ runtime server trước lượt test cuối
1. `nps_vfx_shuriken_proj.bbmodel`: thêm animation **`idle`** (`0.60s` loop) khớp `BulletEngine.java:226` để shuriken ném ra quay thật khi bay.
2. `NPS_CyberRicochet`: đổi `mxBullet` sang `display=TEXT;text=§r` (ẩn kiếm vanilla lồng trong shuriken) + thêm `NPS_CyberRicochet_Trail` (`ELECTRIC_SPARK`/`WITCH`) + `glowColor=#FF1EE5`.
3. `NPS_GlitchCounter_Passive`: khớp `mxOrbital duration=180` + thêm `mxAura{onDamagedSkill=NPS_GlitchCounter_Trigger}` bắt sát thương Bukkit thường song song `mxOnDamaged` (chung aura cooldown `nps_counter_cd` 80t).
4. `NPS_CyberTether`: truyền `origin=pin:nps_tether`, đổi `mode=TOWARD` (không tồn tại) sang **`pull{velocity=4.5;toOrigin=true}`** kéo thẳng vào tâm hoa sen `1.15×`.
5. `NPS_CyberVortexCross`: đổi `mode=TOWARD` sang **`mxVelocity{mode=AWAY;x=-0.72;y=0.14}`**, đồng bộ burst `delay=19` (đúng `tk 19`), scale `1.15×` + glow cyan `#00F0FF`.
6. `NPS_SystemCollapse`: scale domain & nứt đất `1.45×`, tách 3 volley laser **`120°`** (`LaserVolley_A/B/C`) quanh đấu trường bát giác, đồng bộ overload `delay=47`.
7. `NPS_PlasmaUpdraft` & `NPS_BinaryBarrage`: nới knockup lên `r=4.5`, thêm `SLOW_FALLING` đệm hạ cánh `t48–78`, kéo dài `mxOrbital` lên `18t`, thêm hạt nova + `glow=true` đồng bộ màu neon.

### Bảng kết quả 7/7 kỹ năng (`NPS_LiveDummy` `500 HP`, `NoAI: false`, `MovementSpeed: 0.0`)

| Kỹ năng | HP trước → sau | Vật lý đo được (`Pos`) | Kết quả |
| --- | --- | --- | :---: |
| **Passive — Glitch Counter** | `500 → 489.47 / 489.47` (`-10.53`) | Đẩy lùi `z: 3.0 → 6.24`, `(2,3) → (3.79, 5.69)` sau `/damage 2` thật | **PASS** |
| **1. Cyber Ricochet** | `500 → 490.55 / 492.35 / 491.50` | Đẩy `z: 4.0 → 5.70–5.92` (`idle` spin + trail + 3 bounce) | **PASS** |
| **2. Cyber Tether** | `500 → 478.60 / 478.60` (`-21.40`) | **Kéo đối xứng vào tâm `x: ±3.50 → ±0.75`** (`z=5.0` giữ nguyên) | **PASS** |
| **3. Cyber Vortex Cross** | Mid `492.62` → Final `475.79` (`-24.21`) | **Mid-pull `x: ±4.00 → +2.51/-2.57`, `y: 65 → 67.03`**, burst đẩy ra `±3.90/3.96` | **PASS** |
| **4. System Collapse (ULT)** | `500 → 418.94 / 435.32 / 435.32` | Đủ 3 laser `120°` + overload `t47` + crack `t68`, đẩy ra ngoài | **PASS** |
| **5. Plasma Updraft** | `500 → 493.70 / 493.70` (`-6.30`) | Caster phóng lên **`y: 65.0 → 72.96`**; dummy bị đẩy `(0,3)→(0,5.64)`, `(2,2)→(3.87,3.87)` | **PASS** |
| **6. Binary Barrage** | `500 → 468.51 / 468.51 / 459.07` | Nova đẩy văng `(0,4)→(0,11.19)`, `(±2,4)→(±4.78–4.95, 9.56–9.91)` | **PASS** |
