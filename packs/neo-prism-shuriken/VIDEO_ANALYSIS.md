# Phân tích Video Tham chiếu: Neo Prism Shuriken (RPG Class)

## 1. Thông tin nguồn tham chiếu
- **Thư mục Drive:** `Neo Prism Shuriken` (`1LN4mv3tsgLPOz1gG8swbUrzUCrK8cBgV`)
- **Video:** `Neo Prism Shuriken - Rpg Class Minecraft_720p.mp4`
  - Độ phân giải: `1280×720`, `30 fps`, H.264 / AAC
  - Thời lượng: `66.13s` (`00:00` – `01:06`)
  - Mức âm thanh tổng thể: `peak = 1.0000`, `RMS = 0.1948` (`22050 Hz` mono analysis)
- **Tài liệu kèm theo:** *Phân tích chi tiết Neo Prism Shuriken - Vũ khí, VFX, Triển khai & Hướng dẫn Blockbench* (27 ảnh trích xuất)
- **Stack tham chiếu gốc:** MythicMobs + ModelEngine + ItemsAdder/Oraxen/Nexo (Minecraft 1.21+)
- **Stack tái dựng 100% Zero-Premium trong nhánh này:** Paper/Folia `26.x` (Java 25), MythicMobs Free `5.14.0`, MythicExpansion `3.4.0-mc.26.x`, BetterModel `3.10+` (MIT), Vanilla `item_model` (`light_emission: 15`) + ItemsAdder `4.x`.

## 2. Phân tích từng đoạn video & hồ sơ âm thanh

| Đoạn | Thời gian | RMS | Peak | Spectral Centroid | Quan sát hình ảnh chính từ frame 1-fps & ảnh trích |
|---|---:|---:|---:|---:|---|
| Intro | `00:00–00:04` | `0.0555` | `0.3096` | `1130 Hz` | Nhân vật đứng quay nghiêng ban đêm; phi tiêu 4 cánh đối xứng cầm lệch hông phải; lõi gunmetal tối, 4 cánh chuyển sắc Cyan → Violet → Magenta sáng rõ nhờ tương phản nền tối. |
| 1. Cyber Ricochet | `00:04–00:18` | `0.1489` | `0.7169` | `2063 Hz` | Shuriken phóng ngang, xoay nhanh quanh trục Y (`00:08`), chạm mục tiêu bung chữ **X** hồng neon + mảnh sao 4 cánh (`00:13`), nảy sang quái kế cận kèm ký tự glitch cyan dọc đường (`00:12.9–00:14`). |
| 2. Cyber Tether | `00:18–00:22` | `0.2182` | `1.0000` | `2193 Hz` | Lõi hoa sen 4 cánh hồng bán trong suốt ở mặt đất, 4–6 lưỡi chém lưỡi liềm trắng-tím xoáy siết vào tâm (`00:18–00:20.3`), vòng ngoài gồm các ký hiệu HUD chữ `T`, góc vuông cyan lơ lửng. |
| 3. Cyber Vortex Cross | `00:22–00:26` | `0.2139` | `1.0000` | `2465 Hz` | Ô vuông tâm nền tối viền cyan kép bung 4 nhánh chữ thập (`+`) gồm lõi cyan + 2 viền magenta song song (`00:23–00:24`). 4 luồng nón plasma trắng-hồng-cyan lao dọc ray vào tâm và nổ giao điểm (`00:24.7`). |
| 4. System Collapse *(Ult)* | `00:26–00:40` | `0.2638` | `1.0000` | `2903 Hz` | Năng lượng âm thanh cao nhất (`RMS 0.2638`). 4 pha: (1) vòng tròn hologram 3 tầng lệch cao độ + lõi lỗi đen-tím (`00:27.5`); (2) shuriken phóng đại bay quỹ đạo bắn laser hồng xuyên tâm + 2 tấm sóng cong cyan quét rìa (`00:28.5–00:34`); (3) chùm gai tinh thể cyan-hồng & cột sét dọc bùng lên + glyph glitch (`00:37.5`); (4) mạng nứt/sét hồng neon lan trên mặt đất (`00:39.2`). |
| 5. Plasma Updraft | `00:40–00:52` | `0.1975` | `1.0000` | `2002 Hz` | Video ghi nhầm nhãn `"SENAK"`. Pha 1 (`00:40–00:42.3`): hoa sen 4 cánh ở đáy + cột 6–8 vòng ruy-băng tím xoắn ốc vươn ~4–5 block đẩy nhân vật lên cao. Pha 2 (`00:43–00:51`): đôi cánh lông vũ plasma gốc trắng-cyan chuyển chóp hồng neon gắn lưng lượn xa. |
| 6. Glitch Counter *(Passive)* | `00:52–01:01` | `0.1709` | `0.9648` | `3105 Hz` | Centroid cao nhất (`3105 Hz`) do tiếng vỡ tinh thể sắc/giòn. Trạng thái chờ (`00:52–00:54`): 2 cầu hồng kèm đuôi sao chổi quay đối xứng `180°` quanh ngực/eo. Khi bị đánh (`00:55.5–00:58`): cụm 6–8 gai đa giác tím bán trong suốt viền hồng neon sắc bùng nổ tại kẻ tấn công. |
| 7. Binary Barrage | `01:01–01:06` | `0.1462` | `0.6757` | `2833 Hz` | Tụ lực (`01:02.3`) hoa sen hồng → (`01:03.3`) shuriken khổng lồ (~2.4×) lơ lửng ngang kèm vạch HUD góc cyan → (`01:04–01:05`) nhân bản vòng 6 phi tiêu con tỏa `360°`, chém X-Slash đồng loạt quanh người. |

## 3. Phân tích rủi ro thị giác rút ra từ video gốc
1. **Cháy lóa ban đêm / mờ ban ngày:** Video quay hoàn toàn lúc hoàng hôn/ban đêm với shader bloom mạnh. Bản tái dựng phải đảm bảo tỷ lệ lõi trắng `#F4FFFF` ≤ `20%` diện tích mặt trước và luôn có lớp vỏ bão hòa (`#5A4BFF`, `#FF1EE5`, `#00F0FF`) + lõi gunmetal tối (`#1E1F29`) để đọc rõ cả **nền tối lẫn nền sáng**.
2. **Đụng phím kích hoạt trên MythicExpansion:** Video gốc ghi `"SENAK"` cho Plasma Updraft và `"HOLD SHIFT"` cho Binary Barrage. Để không xung đột giữa `SHIFT+LMB`, `SHIFT+RMB`, `DOUBLE_SHIFT` và `HOLD_SHIFT`, bản tái dựng ánh xạ:
   - `LEFT_CLICK` → **Cyber Ricochet**
   - `RIGHT_CLICK` → **Cyber Tether**
   - `SHIFT_RIGHT_CLICK` → **Cyber Vortex Cross**
   - `SHIFT_LEFT_CLICK` → **System Collapse** (Ultimate)
   - `DOUBLE_SHIFT` → **Plasma Updraft** (thay cho nhãn "SENAK")
   - `HOLD_SHIFT` → **Binary Barrage**
   - `passive` (`nps_glitch_counter`) → **Glitch Counter**
3. **Chuyển đổi cơ chế sang MythicExpansion 3.4.0 (Zero-Premium):**
   - `Cyber Ricochet`: `mxBullet` (gắn `betterModel=nps_vfx_shuriken_proj`) kết hợp `mxChainMissile{mode=PROJECTILE;bounces=3;bounceradius=8.5}` để tạo đúng chuyển động nảy đa mục tiêu thật thay vì hitscan giả.
   - `Cyber Tether` & `Cyber Vortex Cross` & `System Collapse`: dùng `mxPin` cố định tâm đấu trường để toàn bộ nhịp pull/damage/aftermath khóa đúng tọa độ gốc khi người chơi di chuyển.
   - `Plasma Updraft`: dùng `mxDash` + `mxOnDamaged{immunities=FALL}` + `mxAura` (glide tick) + `mxVfx{slot=nps_wings;follow=true}`.
   - `Glitch Counter`: dùng trực tiếp hệ thống `passive` của MythicExpansion 3.4.0 (`mxOrbital{slot=nps_glitch_counter;points=2}` + `mxOnDamaged{onHitSkill=NPS_GlitchCounter_Trigger}` kèm aura cooldown `nps_counter_cd` 80 ticks).

## 4. Ranh giới kiểm chứng
- Tài liệu này dựa trên file video MP4 720p, biểu đồ âm thanh đã trích xuất và 27 ảnh tĩnh từ tài liệu phân tích.
- Ảnh render từ `bbmodel-mcp` (Lavapipe WebGPU) và bộ script Python kiểm tra hình học/silhouette/UV/animation, **chưa thay thế** bài test FPS/shader/FOV trực tiếp trên client Minecraft thật.
