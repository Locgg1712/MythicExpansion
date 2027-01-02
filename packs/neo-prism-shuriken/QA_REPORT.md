# Neo Prism Shuriken — QA Report

## 1. Tổng quan kỹ thuật (Static, Headless WebGPU & Audio)

| Hạng mục | Kết quả | Chi tiết |
| --- | --- | --- |
| **Main Weapon** ([neo_prism_shuriken.bbmodel](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/models/neo_prism_shuriken.bbmodel)) | **0 errors / 1 WARN** | 33 cubes, 6 bones, 15 màu duy nhất (≤ 28), white-core `3.0%` (≤ 20%). `bbmodel-mcp validate`: `passed=True, issues=0`. WARN dự kiến: lệch mật độ texel (`100/198` faces > 25% so với median `4.95 px/u` do cạnh vát mỏng kim loại). |
| **10 BetterModel VFX** (`BetterModel/models/*.bbmodel`) | **10/10 CLEAN** | Tất cả `0 errors, 0 warnings` với `--tier vfx --target bettermodel --vfx --strict-rig`. `bbmodel-mcp validate` + `validate_animations`: `10/10 passed=True, 0 issues`, 100% keyframe nằm đúng lưới **20 TPS (`0.05s`)**, tối đa `20` bones (`collapse_domain`: 26 cubes / 20 bones). |
| **Pack Validators** | **CLEAN (0/0)** | Cả `tools/mc3d/bbmodel_studio.py validate-pack` và `.agents/skills/mc-classpack-recreation/scripts/bbmodel_studio.py validate-pack --profile class` đều báo `CLEAN (0 errors, 0 warnings)` (31 skills defined, 29 referenced). |
| **Audio (4-Layer Cyber-Neon)** | **22/22 OggS hợp lệ** | `44100 Hz` mono, độ dài `0.22–0.95s`, peak `0.772–0.883`, `0` file clipping. Khớp 22/22 sound ID trong `NeoPrismShurikenSkills.yml` và `sounds.json`. |
| **Packaging (Dual-Format)** | **PASS** | `resourcepack-final.zip` (27 files, `159,038` bytes, `pack_format: 46`, `min_format: 46`, `max_format: 98`), `ItemsAdder.zip` (28 files, `164,715` bytes, prefix `contents/` sạch), `handoff.json` schema 3 (`light_emission_elements: 26`, `vfx: 10`). |

### SHA-256 Artifacts chính
- `resourcepack-final.zip`: `6909a711d9d12707fdef70e0b1e09f8df51f799b7ce4e3c7cea08be9bb8ff6af`
- `ItemsAdder.zip`: `47236d3e6426364dbadce0941114cb74ecb3f73394d258743b77867ace7e0268`
- `handoff.json`: `4ef98106006292cb45e101611c9ebeb4279394c3c2a8aa9a3f392ef575e1ad1f`
- `models/neo_prism_shuriken.bbmodel`: `72f20d9525be2d1505516aed052ab1782912372dc2c52563c2857d1fba8462f8`
- `models/neo_prism_shuriken_native.json`: `daa34efd4cf985acaa54d50551deaf15cd38f4f243179926dc031dd755c8d528`

---

## 2. Kết quả Chấm Mù Thị Giác Độc Lập (4 Vòng · Readability vs Art tách riêng)

Tuân thủ [blind_visual_qa_rubric.md](file:///home/antigravity/Locgg1712/MythicExpansion/.agents/skills/mc-combat-vfx-art-direction/references/blind_visual_qa_rubric.md): mỗi vòng dùng **2 giám khảo `research` độc lập mới, CHỈ ĐỌC**, không cấp code/YAML/điểm vòng trước, luôn **tách riêng Readability & Art** và **lấy điểm thấp hơn** giữa 2 giám khảo.

| Vòng | Giám khảo 1 (Readability / Art) | Giám khảo 2 (Readability / Art) | Điểm thấp hơn (Readability / Art) |
| --- | :---: | :---: | :---: |
| **Round 1** | `5/10` / `5/10` | `5/10` / `5/10` | **`5/10` / `5/10`** |
| **Round 2** | `5/10` / `5/10` | `7/10` / `6/10` | **`5/10` / `5/10`** |
| **Round 3** | `5/10` / `5/10` | `5/10` / `5/10` | **`5/10` / `5/10`** |
| **Round 4 (Final)** | **`6/10` / `6/10`** | **`6/10` / `7/10`** | **`6/10` / `6/10`** |

- **Mục tiêu Readability per-skill (`>= 6/10`)**: **ĐẠT** (cả 2 giám khảo Round 4 đều chấm `6/10`).
- **Mục tiêu Art flagship (`>= 7/10`)**: Giám khảo 2 chấm **`7/10`**, Giám khảo 1 chấm **`6/10`** (lấy điểm thấp hơn: **`6/10`**). Không phát sinh lỗi hồi quy (regression) ở Round 4.

### Các đợt sửa lỗi chính đã thực hiện (Round 1 → Round 4)
1. **Weapon ([build_neo_prism_weapon.py](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/generators/build_neo_prism_weapon.py))**:
   - Di chuyển `light_emission: 15` ra khỏi `.bbmodel` sang bước xuất JSON (`package_pack.py`) để tránh cháy sáng pastel trắng trên WebGPU.
   - Đục cửa sổ rỗng xuyên thấu trong hub gunmetal, thay chữ `I` phẳng hở cạnh bằng **tinh thể kim cương 3D đặc đối xứng 4 chiều** xoay 45°.
   - Sửa xoay UV riêng biệt `north` vs `south` cho 2 cánh ngang (`blade_left`/`blade_right`) để cả 4 cánh chảy đúng `Cyan → Violet → Magenta` ở cả mặt trước lẫn sau.
   - Làm sáng viền `gun_hi` `(128,142,184)` / `gun_mid` `(76,86,120)`, mở rộng `collar` bịt khe V, khử bóng đổ và pixel méo góc ở icon `16px/32px`.
2. **10 BetterModel VFX ([build_neo_prism_vfx.py](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/generators/build_neo_prism_vfx.py))**:
   - **`nps_vfx_vortex_cross`**: Khóa `min_scale=(0,1,0)` kèm trượt tâm cho 4 ray, dời pivot `nexus_burst` về sàn `[0,1.2,0]`, ẩn mũi thoi trước `tk 19` hết clip cổng, thêm đỉnh burst `tk 25` và thu tâm gọn ở `tk 29` (khắc phục triệt để bug zoom ô vuông đen / lệch cổng).
   - **`nps_vfx_collapse_domain`**: Thêm xương thứ 20 `shockwave` (đúng mốc `<= 20` bones, chụp mẫu `tk 53`), mở rộng `center_beam`, vuốt thon chóp tia có viền tím đậm bảo vệ tương phản trên tuyết `#DCE8F5`, thay nan ngang giống ghế công viên bằng **khung khiên HUD hologram**, chuyển toàn bộ tail key sang `linear` để triệt tiêu overshoot âm dưới sàn ở `tk 72`, ẩn sớm `ring_mid`/`wave_arcs` khi fade.
   - **`nps_vfx_lotus_tether`**: Thay cọc chữ `T`/`†` phẳng bằng **6 pylon tinh thể 3D chéo**, làm sáng toàn chiều dài tia tether, nâng cung cầu vồng khỏi thanh ngang, và tách hẳn `barrage_charge` thành lồng khóa mục tiêu 6 pylon dựng đứng (ẩn vòng sen và cung).
   - **`nps_vfx_glitch_spikes`**: Thêm vòng neo đất `base_ring`, làm sáng thân gai tím/cyan, xây đủ 3 pha `tk 01` (nhú) → `tk 04` (đỉnh lệch pha) → `tk 10` (sụp/thu gọn).
   - **`nps_vfx_x_slash`**: Thay nét gạch rời bằng sao 4 cánh cyan, làm mảnh dư chấn `tk 05` và tách rời quỹ đạo 2 sao bên trái tránh chồng lấp.
   - **`nps_vfx_ground_crack`, `updraft_vortex`, `plasma_wings`, `orbiter`, `shuriken_proj`**: Bổ sung nhánh sét cyan + spark kim cương (bỏ ô vuông PCB); hạ khít vòng đáy + thêm dải xoáy dọc cho lốc nâng; làm mượt đầu cánh plasma + lấy mẫu cosin tuần hoàn `0.10s` liền khớp seam `tk 19 → 20 == tk 00`; đổi orbiter sang lõi lăng kính kim cương + halo cyan; đục sáng tâm rỗng `shuriken_proj`.
3. **Bằng chứng render ([render_qa_bundle.py](file:///home/antigravity/Locgg1712/MythicExpansion/packs/neo-prism-shuriken/generators/render_qa_bundle.py))**:
   - Đủ 15 PNG (bao gồm `vfx_sheet_combat_bursts.png` đủ pha bật–đỉnh–dư chấn, `vfx_day_night_contrast.png` cho toàn bộ 10 VFX, silhouette không bóng đổ, nhãn `ALBEDO ATLAS (15 COLOURS)` tính động).

---

## 3. Silent-Playback Verdict & Over-Correction Check (Round 4)

- **Silent-Playback Verdict (Đạt / Partial Pass ở ảnh tĩnh):**
  - Đọc rõ trọn vẹn `Báo hiệu → Va chạm → Dư chấn` khi tắt tiếng ở **`Collapse Ult`** (`tk 04–36` → `tk 47–53` → `tk 72`), **`Glitch Spikes`** (`tk 01` → `tk 04` → `tk 10`), **`X-Slash`** (`tk 01` → `tk 03` → `tk 05`), và chu kỳ mượt của **`Plasma Wings`**.
  - Điểm còn hạn chế chủ yếu nằm ở các kỹ năng chưa có ảnh sau đỉnh hoặc mục tiêu thật (`Vortex Cross` dừng ở `tk 29`, `Lotus Tether` khác bội số 6 pylon vs 4 cung).
- **Over-Correction Check:**
  - Không bị cháy trắng (`white-core: 3.0%`). Không có VFX nào tàng hình trên cả nền Đêm `#0D0F18` lẫn Tuyết `#DCE8F5`.
  - Loop seam (`tether_loop`, `wings_glide`) mượt, không giật khung.

### Đề xuất đánh bóng tùy chọn cho phiên bản v1.1 (không chặn đóng gói kỹ thuật)
1. Đồng bộ bội số hình học của `lotus_tether` (`4 pylon ↔ 4 cung` hoặc `6 pylon ↔ 6 cung`) và gắn đầu cung chạm sát đỉnh pylon.
2. Ẩn sớm khối `corrupted_core` tại `tk 40–47` trong `collapse_domain` trước khi cột tia overload bùng lên và thêm frame `tk 32` fade-out cho `vortex_cross`.
3. Đồng nhất thêm mật độ texel các mặt vai lưỡi vũ khí quanh `~4.95 px/u` và làm thon đầu nhánh `ground_crack`.

---

## 4. Ranh giới kiểm chứng (Bắt buộc minh bạch)

### ĐÃ xác nhận (tĩnh, headless WebGPU, âm thanh & contract test)
- Hình học, UV, bảng màu 15 màu, mặt nạ `_e.png`, `strict-rig` (10/10 VFX CLEAN, vũ khí 0 lỗi), `bbmodel-mcp validate` + `validate_animations` (11/11 `0 issues`), 100% keyframe đúng lưới 20 TPS.
- Toàn bộ 22 file Ogg Vorbis `44100 Hz` mono hợp lệ, `sounds.json` & skill IDs khớp tuyệt đối.
- Cấu trúc gói `resourcepack-final.zip`, `ItemsAdder.zip`, `handoff.json`, injection `light_emission: 15`, cả 2 `validate-pack` đều `CLEAN`.
- 4 vòng chấm mù độc lập trên 15 ảnh PNG render WebGPU (nền `#0D0F18` và `#DCE8F5`).

### CHƯA kiểm chứng trên client Minecraft 26.x chạy thật
- Độ rực/bloom thực tế của `light_emission: 15` và `_e.png` dưới ánh sáng vanilla hoặc shader Iris/OptiFine.
- Góc cầm First-Person / Third-Person trên model nhân vật và độ khớp/clipping của `plasma_wings` khi mặc giáp hoặc đeo cape.
- Nội suy BetterModel 3.10+ thời gian thực ở 20 TPS, thứ tự alpha sorting và hiện tượng răng cưa/moiré ở khoảng cách giao tranh 8–24 block.
- Tỷ lệ bán kính thực tế so với hitbox MythicMobs (vì `bbmodel_render` tự `auto-frame` từng frame riêng lẻ).
- Phản ứng trúng đòn trên mob thật (knockback, hit-flash), âm thanh không gian 3D và đường bay `mxCamera` `CATMULL_ROM`.
