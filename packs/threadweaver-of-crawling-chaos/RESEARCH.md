# Nghiên cứu Giai đoạn 1 (Đã xác minh qua Video) — Outer Gods Classes: The Threadweaver of Crawling Chaos

> **Phạm vi báo cáo:** Tài liệu này hoàn thành **Bước 0 (thiết lập môi trường + đồng bộ 3 Skill V3 từ `main`)** và **Phase 1.1–1.2 hoàn chỉnh đã xác minh bằng video showcase thật** (`128.43s`, `640×360`, `30 fps`, AAC stereo) cho class **The Threadweaver of Crawling Chaos** thuộc series **Outer Gods Classes**.
> **Chưa tạo** model `.bbmodel`, texture atlas, script generator, YAML MythicMobs/ItemsAdder hay sửa mã Java — giữ sạch repo chờ bạn duyệt trước khi bắt đầu Phase 1 dựng model.
> **Mục đích:** Học tập / nghiên cứu thiết kế class RPG & tái hiện độc lập phi thương mại trên stack miễn phí. Không tuyên bố bất kỳ tài sản tái tạo nào là sản phẩm chính thức của tác giả gốc (`ModelFoundry`).

---

## 1. Trạng thái Môi trường (Environment Verification)

| Thành phần | Trạng thái | Phiên bản / Đường dẫn đã xác minh |
|---|---|---|
| **Project Boot Setup** | OK (`exit 0`) | `/home/antigravity/env-setup.sh` → `tools/setup-cloud-env.sh` |
| **Linux 3D & Audio Setup** | OK (`exit 0`) | `bash tools/setup-linux-3d-env.sh` (đã cài `soundfile 0.14.0`) |
| **Python 3D / CV / YAML / Audio** | OK | `PIL 13.0.0`, `numpy 2.6.0`, `yaml 6.0.5`, `soundfile 0.14.0`, `scipy`, `matplotlib`, `cv2`, `requests` |
| **Java / Build** | OK | OpenJDK `25`, JDK `17`, Gradle `9.2.1` wrapper |
| **CLI Đóng gói & Media** | OK | `ffmpeg`, `ffprobe`, `node`, `bun`, `jq`, `zip`, `unzip` |
| **Headless Blockbench MCP** | OK | `/home/antigravity/.local/bin/bbmodel-mcp` (`24 tools`) |
| **Blockbench & Pack Studio CLI** | OK | `python3 tools/mc3d/bbmodel_studio.py --help` + bộ V3 scripts (`route_skills.py`, `motion_qa.py`, `delivery.py`) |
| **Bộ 3 Skill V3 (đồng bộ từ `main`)** | OK (`a4124a2`) | `mc-combat-vfx-art-direction` (V3 + Story Method), `mc-classpack-recreation` (V3), `minecraft-rpg-3d-modeling` (V3) |
| **Google Drive CLI (`gdrive`)** | OK | Tải thành công `videoplayback.mp4` (`7,321,500 bytes`) về vùng scratch (không commit `.mp4` vào repo) |

---

## 2. Tư liệu Tham khảo & Dòng thời gian Video (`videoplayback.mp4`)

### Nguồn đã thu thập
1. **Trang sản phẩm MCModels (HTTP 200):** `https://mcmodels.net/products/14444/outer-gods-classes-the-threadweaver-of-crawling-chaos` (đủ `Overview`, `SPECS`, `COMPATIBILITY`, `Reviews`, banner `1/1`).
2. **Video YouTube showcase (`oE5m9QUPpX8`):** trực tiếp trên YouTube bị chặn bot-check ([`yt_00_bot_gate_evidence.png`](reference/yt_00_bot_gate_evidence.png)), **đã được người dùng chia sẻ bản MP4 qua Google Drive** (`1wasW7wKMlOrtksmicZjhIYQbcpVPpOwg`).
   - **Thông số kỹ thuật video:** `H.264 Main`, **`640×360` @ `30 fps` (`3853` frame)**, thời lượng **`128.43s` (`02:08.4`)**, audio **`AAC stereo 44100 Hz 96 kbps`**.
   - **Đã trích & kiểm tra bằng mắt:** 7 bảng tổng quan 1 fps (`00:00`–`02:07`), 7 dải frame dày theo từng kỹ năng (`0.5s–1.0s`/tile), 20 frame gốc `640×360` lưu tại `reference/yt_*.png` và phân tích phổ/envelope audio WAV.

### Dòng thời gian chi tiết của Video (`mm:ss`)

| Mốc thời gian | Phân đoạn | Nội dung quan sát trực tiếp |
|---|---|---|
| `00:00` – `00:07` | **Intro & Vũ khí 3rd-Person** | Pháp sư đỏ thẫm đội mũ phù thủy rộng vành màu mận cầm dao nghi lễ **Eye-Seal Athame**; có hạt lửa/tinh thể hồng rơi lơ lửng dưới lưỡi (`00:04–00:06`), xoay mặt trước rõ ở `00:07`. |
| `00:08` – `00:13` | **Vòng 7 Icon kỹ năng** | Zoom làm mờ nền, hiển thị **7 icon xếp thành hình thất giác** quanh bản render 3D đầy đủ của dao (thấy trọn vẹn cán cầm + chuôi bị che trên banner!). |
| `00:14` – `00:18` | **`THREAD OF CRAWLING CHAOS` [Passive] & 1st-Person** | Góc nhìn thứ nhất tay phải cầm dao; giữa màn hình là **vòng 8 viên ngọc/con mắt đỏ sẫm lơ lửng** (1 viên góc 1h sáng rõ biểu tượng mắt), actionbar hiện `"You are now in combat!"`. |
| `00:19` – `00:24` | **`SIGIL VOLLEY` [LMB]** | Phóng các lá **bùa Ofuda kem–đỏ** bay thẳng; mục tiêu bị trúng hiện **3 vòng tròn mảnh màu kem/vàng xếp tầng**. |
| `00:25` – `00:38` | **`CROW HEX` [RMB]** | Bắn **luồng quạ/vệt chém đỏ thẫm răng cưa** (`00:26`), gắn **ấn ký tam giác/mắt đỏ–trắng** lên quái (`00:27`). Khi dính `Sigil Volley` (`00:28`, `00:36`), dấu **nổ thành xoáy chém đỏ nhiều vòng + chớp lõi trắng**. |
| `00:39` – `00:49` | **`ELDRITCH ELIXIRS` [Shift+Shift]** | Nhảy lùi kèm **dải vòng cung đỏ dày** dưới chân, ném **3 bình thuốc 3D viền trắng cel-shaded** (lượt 1 `00:39`: 2 Cyan + 1 Red; lượt 2 `00:46`: Red + Cyan + Orange). Tạo cụm băng nhọn (`Cyan`), vũng trụ đỏ (`Red`), và mảnh dung nham cháy (`Orange`). |
| `00:50` – `01:02` | **`DOOMSPIKE` [Shift+LMB]** | Triệu hồi **3 mũi thương đỏ thẫm nhiều ngạnh có khung mắt vàng vuông ở chuôi** bay cạnh caster kèm vệt khói đỏ dày (`00:50`, `00:58`); phóng liên tiếp từng gai (`00:59–01:01`). |
| `01:05` – `01:23` | **`ABYSSAL CRUCIBLE` [Shift+RMB] + Combo `Elixirs`** | Triệu hồi **bệ vạc vuông đá tím–hồng có que khuấy/cần lửa đỏ xiên bên trong** (`01:06–01:10`) hút chặt zombie. `01:12`: ném `Eldritch Elixirs` (3 bình cam) vào Crucible → **nổ dữ dội (`01:13–01:15`)** kèm xoáy đỏ & mảnh magma thiêu cháy toàn bộ zombie! |
| `01:24` – `01:47` | **`SPELL CIRCLE` [Hold Shift] + Empowered `DOOMSPIKE`** | Mở vòng ma trận đỏ dưới đất + **3 vòm dây cung đỏ cong trên không gắn sao chữ thập vàng–cam** (`01:26–01:30`). Đánh trong vòng (`01:31–01:47`): hiện **đôi cánh/vòng gai đỏ khổng lồ phía sau**, bắn chùm tia `Doomspike` ngang + **cọc gai phóng ngược từ đất lên**! |
| `01:48` – `02:05` | **`SPELL CIRCLE` + `ABYSSAL CRUCIBLE` → `OUTER GOD`** | Inside Spell Circle (`01:54–01:55`): sàn biến thành **đĩa mê cung hồng–trắng rực sáng**, triệu hồi **Outer God khổng lồ (~4.5–5 block)** mặc áo choàng mận tối, **đeo mặt nạ sọ hươu có gạc sừng**, giơ hai tay nâng **khối lập phương cổ ngữ + 2 vòng nhẫn rune hồng xoay nghiêng trên trời** (`01:57–01:59`), rồi đập xuống **nổ cực đại (`02:00`, peak audio `119.75s`)**! |
| `02:06` – `02:08` | Fade out | Màn hình đen kết thúc video. |

### Danh mục ảnh tham chiếu đã lưu tại `reference/` (`24` tệp)
- **Từ MCModels:** [`ref_01_mcmodels_banner_lightbox.png`](reference/ref_01_mcmodels_banner_lightbox.png), [`ref_02_mcmodels_overview_top.png`](reference/ref_02_mcmodels_overview_top.png), [`ref_03_mcmodels_overview_skills.png`](reference/ref_03_mcmodels_overview_skills.png), [`yt_00_bot_gate_evidence.png`](reference/yt_00_bot_gate_evidence.png).
- **Frame gốc từ Video (`640×360`, đã kiểm tra trực tiếp bằng `view_file`):**
  - Vũ khí & UI: [`yt_01_weapon_3p_closeup.png`](reference/yt_01_weapon_3p_closeup.png), [`yt_03_icon_wheel_7.png`](reference/yt_03_icon_wheel_7.png), [`yt_04_weapon_1p_thread_passive.png`](reference/yt_04_weapon_1p_thread_passive.png)
  - Sigil & Crow Hex: [`yt_05_sigil_volley.png`](reference/yt_05_sigil_volley.png), [`yt_06_crow_hex_flight.png`](reference/yt_06_crow_hex_flight.png), [`yt_07_crow_hex_mark.png`](reference/yt_07_crow_hex_mark.png), [`yt_08_crow_hex_detonate.png`](reference/yt_08_crow_hex_detonate.png)
  - Eldritch Elixirs: [`yt_09_eldritch_elixirs_throw1.png`](reference/yt_09_eldritch_elixirs_throw1.png), [`yt_10_eldritch_elixirs_ice.png`](reference/yt_10_eldritch_elixirs_ice.png), [`yt_11_eldritch_elixirs_throw2.png`](reference/yt_11_eldritch_elixirs_throw2.png), [`yt_12_eldritch_elixirs_pools.png`](reference/yt_12_eldritch_elixirs_pools.png)
  - Doomspike: [`yt_13_doomspike_summon.png`](reference/yt_13_doomspike_summon.png), [`yt_14_doomspike_volley.png`](reference/yt_14_doomspike_volley.png)
  - Abyssal Crucible & Combo: [`yt_15_abyssal_crucible_model.png`](reference/yt_15_abyssal_crucible_model.png), [`yt_16_crucible_elixir_combo.png`](reference/yt_16_crucible_elixir_combo.png)
  - Spell Circle & Winged Doomspike: [`yt_17_spell_circle_dome.png`](reference/yt_17_spell_circle_dome.png), [`yt_18_circle_wings_doomspike.png`](reference/yt_18_circle_wings_doomspike.png)
  - Outer God Ultimate: [`yt_19_outer_god_summon.png`](reference/yt_19_outer_god_summon.png), [`yt_20_outer_god_orbit.png`](reference/yt_20_outer_god_orbit.png), [`yt_21_outer_god_blast.png`](reference/yt_21_outer_god_blast.png)

---

## 3. Spec Vận hành Đầy đủ (Đã hiệu chỉnh từ Video + MCModels)

### Thông tin sản phẩm
- **Tên:** `Outer Gods Classes - The Threadweaver of Crawling Chaos` (`ModelFoundry`, `v1.0.0`, `$25.00`, `Texture Resolution: 16`).
- **Yêu cầu gốc:** `ModelEngine 4.0`, `ItemsAdder`, `MythicMobs Premium` + 1 trong (`MMOCore` / `MMOItems` / `MythicCrucible`) + `MythicLib`.
- **Vai trò:** `Burst Mage | High Damage Caster`.

### Đính chính ánh xạ đủ 7 Icon kỹ năng (từ `yt_03_icon_wheel_7.png`)
*(Đã sửa sai sót trước đó khi chỉ nhìn lưới 2×3 trên banner)*:
- **12h (Đỉnh):** **Thread of Crawling Chaos** [Passive] — ô mắt vuông bắn tia năng lượng
- **2h:** **Crow Hex** [RMB] — con quạ xanh đậm lao chéo kèm vệt lửa vàng–hồng *(không phải Doomspike!)*
- **4h:** **Abyssal Crucible** [Shift+RMB] — vạc tối chứa chất lỏng đỏ thẫm
- **5h:** **Spell Circle** [Hold Shift] — vòng tròn ma trận tam giác + con mắt
- **7h:** **Eldritch Elixirs** [Shift+Shift] — 2 lọ thuốc đỏ & xanh cyan xoáy
- **8h:** **Doomspike** [Shift+LMB] — lõi mắt đen bùng gai đỏ thẫm
- **10h:** **Sigil Volley** [LMB] — lá bùa Ofuda kem–cam có sao 4 cánh

### Cơ chế thực tế quan sát trong video

| Kỹ năng | Cơ chế hiển thị & gameplay xác minh từ video | Chi tiết đáng lưu ý |
|---|---|---|
| **Thread of Crawling Chaos [Passive]** | **Vòng 8 viên ngọc/mắt đỏ sẫm lơ lửng trong không gian thế giới** (`yt_04`), sáng dần/tối theo lượng Thread (không dùng BossBar). | Actionbar gốc chỉ hiện plugin combat (`"You are now in combat!"`), hotbar slot 1 chứa icon dao nghi lễ. |
| **Sigil Volley [LMB]** | Phóng các lá **bùa Ofuda chữ nhật dẹt kem–cam** theo hướng nhìn; trúng tạo **3 vòng tròn mỏng đồng tâm màu vàng–kem** quanh mục tiêu (`yt_04`, `yt_05`). | Có số sát thương nổi trắng bay lên khi trúng (`17`, `2.9`). |
| **Crow Hex [RMB]** | Phóng **luồng chém quạ/hắc vũ đỏ rực xé gió** (`yt_06`), gắn **dấu Hex Mark đỏ–trắng** lên quái đầu tiên (`yt_07`). Mọi chiêu sau (như `Sigil Volley`) kích nổ dấu thành **xoáy chém đỏ lớn + lóe trắng** (`yt_08`). | Vụ nổ có bán kính rộng hơn hẳn viên đạn ban đầu. |
| **Eldritch Elixirs [Shift+Shift]** | Nhảy lùi kèm **dải lụa đỏ cuộn quanh người** (`yt_10`), ném **3 bình thuốc 3D viền trắng cel-shaded** bay hình parabol. **Đã xác minh 3/4 loại trong video:**<br>1. **Cyan / Băng (`#bae8d6`):** bung **cụm tinh thể băng nhọn 3D + mặt băng dưới đất** (gây slow + tick dmg `2.9`).<br>2. **Red / Huyết (`#c31b2b`):** tạo **khối trụ/vòm sóng đỏ 2 tầng** rồi nở thành vòng đỏ phẳng trên đất (`yt_12`).<br>3. **Orange / Hỏa (`#ed7c2b`):** nổ tung **mảnh khối magma cháy rực** văng xung quanh (`yt_12`).<br>4. **Loại thứ 4:** *MCModels ghi "four eldritch types" nhưng **chưa từng xuất hiện** trong 2 lượt ném (`00:39`, `00:46`) và lượt combo (`01:12`) của video* (trùng bình luận YouTube công khai). | Khi thiết kế Phase 2, đề xuất loại 4 là **Purple / Void (Hư không / Amethyst)** gây `WEAKNESS`/`WITHER` để hoàn thiện bộ 4 màu hài hòa với theme Outer Gods. |
| **Doomspike [Shift+LMB]** | Triệu hồi **3 mũi thương đỏ thẫm nhiều ngạnh có khung mắt vàng vuông** lơ lửng phía sau/cạnh caster kèm vệt khói đỏ đặc (`yt_13`). Bấm `LMB` phóng từng mũi theo đường thẳng. | **Trong `Spell Circle` (`yt_18`):** hiện **đôi cánh gai đỏ lớn xòe ra sau lưng**, giữ hướng về vòng trận khi di chuyển ngang và liên tục bắn tia `Doomspike` + gọi cọc gai xuyên từ đất lên! |
| **Abyssal Crucible [Shift+RMB]** | Triệu hồi **bệ vạc vuông đá tím–hồng** (có 4 chân đế, phù hiệu mắt đỏ mặt trước & que khuấy/cột lửa đỏ xiên bên trong) (`yt_15`). Hút chặt zombie vào sát tâm. | **Combo `Crucible + Elixirs` (`yt_16`):** ném `Eldritch Elixirs` trúng bệ vạc sẽ **kích nổ thành vòng chém đỏ + hàng loạt khối magma cháy** thiêu rụi toàn bộ quái! |
| **Spell Circle [Hold Shift]** | Bung **vòng ma trận đỏ phức tạp dưới đất (~6–8 block đường kính)** cùng **3 vòm dây cung mảnh uốn cong qua đầu có các đốm sao vàng–cam** chạy dọc vòm (`yt_17`). | Chịu trách nhiệm nâng cấp cả `Doomspike` và `Abyssal Crucible`. |
| **Outer God (Crucible trong Spell Circle)** | Sàn vòng tròn chuyển thành **đĩa mê cung hồng–trắng phát sáng với vành hồng nóng rực**. Triệu hồi **Outer God (~4.5–5 block)** áo choàng mận tối, **mặt nạ sọ hươu có gạc sừng**, giơ tay nâng **khối lập phương cổ ngữ** giữa **2 vòng nhẫn rune hồng xoay nghiêng trên trời** (`yt_19`, `yt_20`). | Giữ/trói quái ở giữa `~5s` (`01:55`–`02:00`), sau đó **dập tay gây vụ nổ cực đại** (`119.75s` peak audio!). |

*(Về mũ phù thủy rộng vành: xuất hiện trong toàn bộ cảnh 3rd-person intro `00:00–00:07`, là trang phục nhân vật showcase `ModelFoundry`; không bắt buộc nhưng có thể làm phụ kiện tùy chọn.)*

---

## 4. Phân tích Thị giác, Hình học & Bảng màu Thực In-Game (Phase 1.2)

### Quan sát trực tiếp vs Phải ước lượng (sau khi có video)

| Hạng mục | **Quan sát trực tiếp (Video + `ref_01`)** | **Còn phải ước lượng** |
|---|---|---|
| **Vũ khí (`Eye-Seal Athame`)** | **Toàn bộ giải phẫu từ mũi tới chuôi** (thấy cả cán quấn sáng + chuôi vuông từ `yt_03`), góc cầm 3rd-person (`yt_01`), góc cầm **1st-person góc dưới phải** (`yt_04`), hotbar icon 16/32px, hạt hồng rơi dưới lưỡi. | UV chính xác mặt sau & chỉ số sát thương/cooldown gốc của server. |
| **HUD & Passive** | Vòng 8 viên ngọc/mắt (`Thread`) nổi trong không gian + icon combo `[Skill A] + [Skill B]` trong video edit. | Thời gian hồi chiêu thực tế từng skill & con số hồi/tiêu `Thread` chính xác. |
| **Toàn bộ VFX 3D** | Hình dáng thật của **Ofuda**, **Crow Hex + Mark**, **3/4 lọ Elixir + 3 VFX nổ**, **Doomspike**, **Crucible vuông**, **Spell Circle vòm 3 cung**, **Cánh gai Empowered**, **Outer God sọ hươu + 2 nhẫn rune**. | **Loại thuốc Elixir thứ 4** (không xuất hiện trong video). |
| **Audio** | Đã phân tích đầy đủ RMS & tần số trọng tâm `fc` theo thời gian từ track AAC gốc. | Nguồn gốc từng âm (vanilla mix hay custom `.ogg`) — Phase 2 sẽ tự tổng hợp bộ 4 lớp `.ogg` mới. |

### Tỷ lệ & Thiết kế Vũ khí đề xuất (đã kiểm chứng trên `yt_01` + `yt_03` + `yt_04`)
- **Tổng chiều dài:** `~24.0u` (`1.50 block` gốc, nằm gọn trong `[-16, 32]`).
- **Lưỡi (`blade`):** `11.0u`, rộng `3.2–4.0u` → vát 3 tầng (`1.0u` sống → `0.45u` thân → `0.1u` mép răng cưa bước pixel sắc + mũi nhọn).
- **Khung mắt vuông (`hub`):** `4.8u × 4.8u × 1.6u`, rỗng lõm phía trong có nền mắt tối + viền sáng `light_emission: 15`.
- **Chắn tay cánh dơi (`wings`):** tổng sải `11.0u`, màng mỏng `0.2u` nẹp gai xương vàng `0.6u` gối `0.4u` vào hub.
- **Cổ khâu (`collar`) + Cán (`grip`) + Chuôi (`pommel`):** `2.2u` cổ khâu gối đầu → **`4.5u` cán cầm quấn dải vàng/kem đan chéo** (`yt_03` cho thấy cán sáng tương phản rất đẹp với thân áo tối!) → **`1.5u` chuôi kim cương/vuông**.
- **Hạt nổi (`float_` / `glow_`):** 2–3 giọt/mảnh năng lượng đỏ–hồng tách rời mép dưới lưỡi (`yt_01`, `yt_04`).

### Bảng màu Hex Thực In-Game (So sánh với Banner)

> **Phát hiện quan trọng:** Màu in-game **đỏ ruby – crimson sâu – vàng đất – mận tối** đậm đà và tương phản cao hơn rất nhiều so với banner hồng phấn bị bloom mạnh! Dùng bảng **in-game** dưới đây làm nguồn chuẩn để dựng model & VFX.

| Thành phần | Màu In-Game trích từ Video (`640×360`) | Ghi chú so với Banner |
|---|---|---|
| **Vũ khí — Lưỡi ruby/crimson** | `#de454f`, `#cb283e`, `#b51a35`, `#961533`, `#63102d` | Đỏ ruby rực, **không** bị bệt hồng phấn như banner |
| **Vũ khí — Khung vàng/đồng & sắt** | `#ba886e`, `#8a4231`, `#501c1a`, `#381c1d`, `#321b10` | Vàng ấm dịu ở viền mắt, lõi cực tối tạo chiều sâu |
| **Bùa Ofuda (`Sigil Volley`)** | `#f2c1a2` (giấy), `#cd8d65`, `#c2754e`, `#9c4933` (viền/chữ), `#5c3926` (mực) | Ấm cổ điển hơn kem trắng của banner |
| **Crow Hex / Spell Circle / Doomspike** | `#d7243a`, `#cb152c`, `#c20835`, `#a30626` → viền mực `#77091c`, `#5e0515`, `#490210` | Tông đỏ máu nhất quán, cực nổi trên nền cỏ xanh ban đêm & ban ngày |
| **Elixir 1 — Cyan (Ice)** | `#ddf5e4`, `#bae8d6`, `#88b8a9` | Lạnh sắc, tách biệt hẳn khỏi bộ màu đỏ |
| **Elixir 2 — Red (Blood/Ring)** | `#de8b7f` (vành), `#d53e42`, `#c31b2b`, `#a60e26`, `#7f0a22` | Dạng trụ thạch đỏ 2 tầng phát sáng chân |
| **Elixir 3 — Orange (Magma)** | `#ed7c2b`, `#943519` | Mảnh dung nham rực cam |
| **Abyssal Crucible (Bệ vuông)** | `#a87a7c` (viền sáng), `#6f242f` (emblem), `#432327`, `#401524`, `#34161b` | Đá plum-tối trầm, tôn ánh lửa đỏ ở giữa |
| **Outer God & Đĩa sàn** | Sọ: `#d9beb6` · Áo: `#40516e`, `#39252d`, `#27181e`, `#222933` · Sàn: `#eeb8b8`, `#c9828b`, `#ad5f6d`, `#893e51`, `#9e2545` | Sọ trắng ngà tương phản cực mạnh trên nền áo mận–chàm tối! |

### Chuẩn V3 4 Lớp VFX & Thiết kế Asset (`mc-combat-vfx-art-direction`)

| VFX `.bbmodel` (BetterModel) | 4 Lớp: **Core / Shell / Wake / Aftermath** | Bone & Kỹ thuật chống "robot" |
|---|---|---|
| `tw_vfx_sigil_scroll` | Core `#ffffff`/`#f2c1a2` · Shell `#c2754e` · Wake tia sao nhỏ · Aftermath 3 vòng kem xếp tầng | 6 bone cong nhẹ, lượn sóng `±8%` khi bay (**Wave Cascade `1–2t`** giữa 3 lá) |
| `tw_vfx_crow_hex` | Core `#fff2e6` (mắt/lóe) · Shell `#d7243a` + mực `#490210` · Wake lông vũ/tàn đỏ · Aftermath dấu tam giác mắt + xoáy chém nổ | 10–12 bone cong 2 cánh + đuôi xé gió; nổ **Progressive Peel `4t`** |
| `tw_vfx_elixir_flask` (×4 biến thể) | Vỏ **cel-outline trắng kem** (inverted hull) · Lõi lỏng phát sáng riêng 4 màu · Wake giọt · Aftermath: **cụm băng 3D** / **vòng đỏ 2 tầng** / **mảnh magma** / **vortex tím hư không** | Ném lệch pha `1–2t`, bounce & tan `10–20t` |
| `tw_vfx_doomspike` | Core ô mắt vàng `#fdf0bc` · Shell gai `#c20835`/`#5e0515` · Wake khói đỏ dài · Aftermath tia vỡ & cọc gai trồi | 3 cụm thương trồi **Wave Cascade `2t`**, bản Empowered thêm **bone đôi cánh gai 12 khớp** |
| `tw_vfx_abyssal_crucible` | Core dung nham đỏ–tím trong lòng · Shell bệ vuông đá `#432327` + emblem `#a87a7c` · Wake que khuấy & hạt hút · Aftermath nổ magma + vòng chém đỏ | Rơi nén `4t` → loop hút kín seam `20t` → nổ bung mảnh `3t` hold |
| `tw_vfx_spell_circle` | Core đốm sao vàng `#ffd87b` · Shell đĩa rune `#c20835` + **3 vòm dây cung** · Wake tia lướt dọc cung · Aftermath thu vòng mượt | **Progressive Peel `8–12t`** (mở trụ → trải đĩa → dựng 3 cung vòm), **loop `40t`** |
| `tw_vfx_outer_god` | Core khối lập phương cổ ngữ + mắt/sọ `#d9beb6` · Shell áo mận `#27181e` + sừng hươu · Wake **2 vòng nhẫn rune hồng xoay nghiêng** · Aftermath đĩa hồng rực + khói trắng/mảnh vỡ | Unfold **`12–16t`** → giơ tay tích áp **`80–100t`** → dập tay nổ cực đại **`3t` hitstop** → tan `12t` |

*Ràng buộc V3 chung:* trắng tinh `≤ 15–25%` diện tích mặt trước; tương phản tốt trên cả **nền tối (như đấu trường video)** lẫn **nền sáng (ban ngày/tuyết)**; keyframe bội `0.05s` (`20 TPS`, easing `catmullrom`/step, cấm 100% `linear`); có **Reduced-Effects Profile** cắt bớt hạt/nhẫn phụ nhưng giữ nguyên hitbox & telegraph.

---

## 5. Story Method, Nhịp 20 TPS & Phân tích Âm thanh Thực từ Video

### Câu nhận diện 1 giây
> *"Pháp sư dệt hỗn mang cầm dao mắt vuông đỏ ruby, tung bùa ofuda, gọi quạ đỏ, ném 4 lọ thuốc giả kim, dựng vòm trận đỏ rực và giáng Thần Ngoại Giới mặt nạ sọ hươu xé nát cả đấu trường."*

### Công thức Story Method
> **Threadweaver** dùng **dao nghi lễ mắt vuông (Eye-Seal Athame)** để **khắc bùa chú và dệt/giật đứt sợi hỗn mang**. Lực đi từ **vòng 8 viên ngọc Thread** tụ về **con mắt vuông ở chắn tay**, qua **đôi cánh đỏ ruby**, giải phóng thành **bùa Ofuda, gai Doomspike và vòng trận Outer God**. Đứng yên vẫn thấy rõ **khung mắt rỗng sáng viền vàng** giữa **cánh đỏ răng cưa** và **dải bùa/hạt hồng lơ lửng**.

### Hợp đồng đồng hồ 20 TPS & Hồ sơ Audio đo thực từ Video

*(Chuyển đổi từ video `30 fps` & phân tích envelope audio `22050 Hz` cửa sổ `250ms`)*:

| Kỹ năng | Telegraph / Unfold | Release / Bay | Hold / Duration | Peak / Blast | Audio RMS avg / max & Trọng tâm `fc` |
|---|---:|---:|---:|---:|---|
| **Intro / Idle Weapon** | — | — | loop `40t` | — | `0.010` / `0.014` (`789 Hz` — ambient trầm nhẹ) |
| **Thread Passive** | — | — | loop liên tục | — | `0.022` / `0.037` (`1288 Hz`) |
| **Sigil Volley** (`LMB`) | `0–2t` | `3t` (3 lá lệch `1–2t`) | `8–12t` | va chạm (`1t`) | `0.022` / `0.034` (`1292 Hz` — xé giấy/bùa gọn) |
| **Crow Hex** (`RMB`) | `0–3t` | `4t` (`26.2s`) | Mark `60–100t` | Nổ tại `28.0s` (`~4t` VFX) | `0.034` / **`0.065`** (`1460 Hz` — cú rít nổ rõ) |
| **Eldritch Elixirs** (`Shift+Shift`) | `0–2t` | `2t` nhảy lùi + ném | bay `~10–14t` | Vũng `~40–60t` | `0.031` / `0.045` (**đỉnh vỡ kính `3835 Hz`** ở `46.55s`!) |
| **Doomspike** (`Shift+LMB`) | `0–6t` (3 gai hiện) | `2t` / mũi | giữ chờ bắn | phóng `~10t` / hitstop `2t` | `0.027` / `0.056` (`1279 Hz` — nhát xuyên nặng) |
| **Abyssal Crucible** (`Shift+RMB`) | `0–8t` (đặt vạc) | — | hút `~100t` | Combo nổ `~14t` (`73.4s`) | `0.018` / `0.047` (`1855 Hz` — **cộng hưởng `2680 Hz`** khi nổ!) |
| **Spell Circle** (`Hold Shift`) | `0–16t` (mở đĩa + vòm) | — | duy trì `~200t+` | Winged Doomspike liên thanh | `0.041` / **`0.060`** (`1320 Hz`) |
| **Outer God** (Emp. Crucible) | `0–18t` (mở đĩa + triệu hồi) | — | trói & quay nhẫn `~80–100t` | **Slam nổ tại `119.75s` (`~3t` hold)** | **`0.056` / `0.160`** (`1533 Hz` — **to gấp `2.7×` mọi chiêu khác!**) |

**Cổng chấm mù V3 (Readability vs Art):** Sau khi dựng `.bbmodel` Phase 1, bắt buộc tách riêng **Readability (`≥ 6/10`)** và **Art (`≥ 7/10`)** qua 2 lượt chấm mù độc lập kèm **Silent-Playback Verdict** và **Over-Correction Check** trước khi bàn giao.

---

## 6. Bản đồ Kiến trúc Chuyển đổi sang MythicExpansion `v3.3.1` (Zero-Premium Stack)

| Thành phần gốc trả phí | Giải pháp tương đương sẵn có trong `MythicExpansion` |
|---|---|
| `MythicMobs Premium` | **MythicMobs Free** + **MythicExpansion** (`mxDamage`, `mxBullet`, `mxProjectile`, `mxMissile`, `mxRaytrace`, `mxDash`, `mxForm`, `mxVfx`, `mxAura`, `@mxEntitiesInRadius`, `@mxFilter`, `mxExpr`, `mxCamera`) |
| `ModelEngine 4.0` | **BetterModel** + `mxVfx` (tự fallback particle nếu thiếu BetterModel) |
| `MMOCore` / `MMOItems` / `MythicCrucible` | **Weapon Engine** (`weapons/threadweaver.yml` — đủ sẵn 6 trigger `LEFT_CLICK`, `RIGHT_CLICK`, `SHIFT_LEFT_CLICK`, `SHIFT_RIGHT_CLICK`, `DOUBLE_SHIFT`, `HOLD_SHIFT` + bản `NoCool`) |
| `ItemsAdder` | **Dual Export:** Vanilla `item_model` 1.21.4+/26.x (`light_emission: 15`) **VÀ** ItemsAdder 4.x (`contents/threadweaver/`) |
| Âm thanh | Tự tổng hợp 4 lớp `.ogg` Vorbis + `sounds.json` (dùng `synth-sfx --theme void` + custom `glass_shatter` / `outer_god_slam` qua `numpy`/`soundfile`) |

### Ánh xạ từng kỹ năng đã xác minh
- **Thread Passive:** Biến `tw_thread` (`0..8` hoặc `0..100`) + **vòng 8 viên ngọc nổi diegetic** (gắn bằng dummy VFX BetterModel `tw_vfx_thread_halo` chuyển bone/visibility theo mức `Thread` — giống hệt video `yt_04`, **không cần sửa ActionBar!**; vẫn có thể hiện số phụ nếu muốn).
- **Sigil Volley (`LEFT_CLICK`):** Bắn 3 `mxBullet` (`tw_vfx_sigil_scroll`) lệch pha `1–2t`; mỗi hit cộng `tw_thread`, kiểm nổ `Crow Hex`.
- **Crow Hex (`RIGHT_CLICK`):** `mxBullet` (`tw_vfx_crow_hex`) → trúng gắn **`mxAura{name=tw_hex_mark}`** (`onDamagedSkill` hoặc kiểm tra từ mọi skill khác để nổ `tw_vfx_hex_detonate` + `mxDamage` bonus rồi `mxRemoveAura`).
- **Eldritch Elixirs (`DOUBLE_SHIFT`):** `mxDash` bật lùi + VFX vòng đỏ (`tw_vfx_dash_ring`) + 3 `mxBullet` parabol chọn ngẫu nhiên **4 biến thể** (`CYAN_ICE`, `RED_BLOOD`, `ORANGE_MAGMA`, `VOID_HEX` tự thiết kế cho loại 4). Trong `onHitBlock`/`onHitEntity`/`onEnd`, quét `@mxEntitiesInRadius` thấy `TW_Crucible` thì **kích nổ combo Crucible**!
- **Doomspike (`SHIFT_LEFT_CLICK`):** `mxAura{name=tw_doomspike_armed;charges=3}` + 3 VFX `tw_vfx_doomspike` quanh caster; bấm `LMB` kiểm tra charge để phóng. Nếu đang trong `Spell Circle` → hiện `tw_vfx_circle_wings` + phóng chùm tia + cọc gai từ đất (`mxRaytrace` / `mxVfx`).
- **Abyssal Crucible (`SHIFT_RIGHT_CLICK`):** Ngoài `Spell Circle` → gọi `TW_Crucible` hút `@mxEntitiesInRadius` bằng `mxVelocity`. Trong `Spell Circle` → gọi **`TW_OuterGod`** (nâng `mxAura{components=STUN}` hoặc kéo chặt ở tâm → đếm `80t` → dập tay nổ AoE lớn + `mxCamera` optional).
- **Spell Circle (`HOLD_SHIFT`):** Gọi `TW_SpellCircle` (`tw_vfx_spell_circle`) + lưu `(tw_circle_x, y, z)` trong `VariableStore` (tránh `mxPin` vì `mxPin` ghi vào `pins.yml`) để mọi skill kiểm khoảng cách bằng `mxExpr`.

### Gap Analysis đã cập nhật (rất gọn!)
1. **Không còn blocker bắt buộc sửa Java!** Nhờ phát hiện từ video rằng `Thread` hiển thị bằng **vòng 8 viên ngọc diegetic** (không cần thanh ActionBar ép buộc) và `Spell Circle` có thể dùng tọa độ tạm trong `VariableStore`, toàn bộ class có thể xây **100% trên MythicExpansion `v3.3.1` hiện tại**!
2. **Tùy chọn UX nhỏ:**
   - **Floating Damage Numbers (`17`, `2.9`)** thấy trong video — có thể dùng `TextDisplay` / plugin phụ hoặc để ngoài phạm vi class pack.
   - **4th Elixir** (chưa thấy trong video) — đề xuất `VOID_HEX` (tím hư không, gây `WITHER`/`WEAKNESS` + đồng bộ bảng màu).
   - **Fallback khi hết `Thread` trong `Spell Circle`:** `LMB` tự quay về `Sigil Volley` để người chơi không bị khóa hồi tài nguyên.

---

## 7. Cổng Quyết định trước khi bắt tay dựng Phase 1

Mọi tư liệu thị giác, bảng màu in-game, giải phẫu đầy đủ vũ khí + 7 VFX + Outer God, nhịp 20 TPS và biên độ audio đã được xác minh trọn vẹn. Bạn muốn làm gì tiếp theo?

1. **Bắt đầu dựng Phase 1 ngay (Model vũ khí `Eye-Seal Athame` + 7 bộ VFX `.bbmodel` chuẩn V3 + `display-sheet` + `contact-sheet` + chấm mù Readability vs Art)** theo đúng thông số đã xác minh trong báo cáo này.
2. **Bổ sung/chỉnh thiết kế trước khi dựng** — ví dụ chốt hiệu ứng cho **bình thuốc thứ 4 (`VOID_HEX`)**, có làm **mũ phù thủy cosmetic** không, có bật **màu/thanh `Thread` ActionBar** phụ hay giữ nguyên vòng 8 viên ngọc diegetic như video gốc.
3. **Sửa luôn guard symlink dòng 242 trong `tools/setup-cloud-env.sh`** (để lần chạy setup sau không tạo symlink lồng bên trong thư mục thật `~/.agents/skills/mc-combat-vfx-art-direction`).
