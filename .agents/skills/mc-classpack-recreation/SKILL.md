---
name: mc-classpack-recreation
description: >-
  Two-phase pipeline to recreate MCModels-grade Minecraft 3D weapons, translucent anime VFX,
  4-layer RPG sound design, and class packs on Linux cloud from public product pages,
  screenshots, and YouTube showcases. Phase 1 builds seamless true-3D Blockbench 5.0 weapons
  (explicit grip, 3-tier razor taper, light_emission, 1st/3rd-person display QA) and sharp
  anime VFX (ink contrast, curved BetterModel bones, Snap-Hold-Fade easing); Phase 2 implements
  and validates full server operations on MythicMobs Free, MythicExpansion, BetterModel,
  ItemsAdder, custom .ogg/sounds.json, and Vanilla 1.21.4+/26.3 resource packs. Use whenever
  the user asks to recreate Minecraft 3D models/VFX or build an RPG class pack from reference
  links/images — including Vietnamese prompts like "tái hiện model VFX", "dựng Blockbench từ
  ảnh/video", or "triển khai class pack".
file_names:
  - references/phase1_modeling_vfx.md
  - references/phase2_implementation_ops.md
  - references/sound_design_pipeline.md
  - scripts/bbmodel_studio.py
  - scripts/mc_lint.py
  - scripts/export_targets.py
  - scripts/bbgen.py
  - scripts/sfx_synth.py
---

# Minecraft 3D Model, VFX & Class Pack Recreation (MCModels-Grade 2-Phase Pipeline)

Quy trình 2 Phase tách bạch **chất lượng hình ảnh + cảm giác lực chuẩn MCModels** (Phase 1) và **triển khai vận hành + âm thanh server chuẩn xác** (Phase 2) cho mục đích học tập / phi thương mại.

- Chi tiết kỹ thuật Phase 1 (Weapon, Grip, Display QA, Anime VFX): [phase1_modeling_vfx.md](./references/phase1_modeling_vfx.md)
- Chi tiết kỹ thuật Phase 2 (Spec, Dual Export, ItemsAdder, Validation): [phase2_implementation_ops.md](./references/phase2_implementation_ops.md)
- Chi tiết thiết kế âm thanh 4 lớp & `.ogg`/`sounds.json`: [sound_design_pipeline.md](./references/sound_design_pipeline.md)
- Để dựng **boss / mob / creature** (rig FK, xương khớp, `humanoid/dungeon/world`), kết hợp với skill `minecraft-rpg-3d-modeling`.

## Bước 0 — Bootstrap môi trường Linux Cloud
1. Kiểm tra `PIL` (Pillow), `numpy`, `pyyaml` (tùy chọn `soundfile` hoặc `ffmpeg`/`oggenc` để xuất `.ogg` Vorbis). Nếu thiếu, chạy `tools/setup-linux-3d-env.sh` (hoặc `pip install pillow numpy pyyaml soundfile`).
2. Định vị CLI studio: ưu tiên `tools/mc3d/bbmodel_studio.py` nếu repo có sẵn; nếu không, dùng [bbmodel_studio.py](./scripts/bbmodel_studio.py) đi kèm bản Global (đã tích hợp đủ `mc_lint.py`, `export_targets.py`, `bbgen.py`, `sfx_synth.py` — **tuyệt đối không** chạy khi thiếu `mc_lint.py`).

---

## PHASE 1 — Nghiên cứu Thị giác & Tái hiện Weapon + VFX + Display QA

### 1.1 Thu thập tư liệu thị giác
1. Dùng `browser` subagent (`Model: "flash"`) mở trang sản phẩm công khai (MCModels, Sketchfab...) và link video YouTube:
   - Chụp/lưu toàn bộ ảnh gallery độ phân giải gốc vào `reference/ref_01_*.png`, `ref_02_*.png`, ...
   - Đọc tiêu đề, mô tả/chapter video và chụp frame showcase/skill nếu trình phát hoạt động.
2. **Minh bạch nguồn bị chặn:** Không vượt paywall, CAPTCHA hay login wall. Nếu video báo `"Video unavailable"` hoặc trang bị chặn, ghi chú trung thực và xin người dùng upload ảnh/frame cắt — **không** tự bịa ảnh AI thay thế.

### 1.2 Phân tích hình học, mật độ texel & bảng màu thực
1. Mở toàn bộ ảnh `ref_*.png` bằng `view_file`.
2. Dùng Python (`PIL` + `numpy`) xoay ảnh vũ khí chéo (`45°`) về trục đứng để đo tỷ lệ từng đoạn (`pommel`, `grip`, `guard`, `collar`, `blade`/`head`), độ rộng tối đa và **mật độ texel** (`texel density`, ví dụ `16 px/block` — tách biệt với kích thước ảnh **atlas** `128×128` / `256×256` / `512×512`).
3. Lập bảng tách rõ **Quan sát trực tiếp** vs. **Phải ước lượng** (độ dày trục Z, đối xứng mặt sau, offset góc nhìn thứ nhất).
4. Trích xuất bảng màu hex thực của tác phẩm mục tiêu (`<= 16–32` màu + tập màu emissive riêng). **Không** áp bảng màu cố định của pack mẫu sang sản phẩm khác.

### 1.3 Dựng Vũ khí Sắc Bén & Liên Kết Liền Mạch (`generators/build_<name>_faithful.py`)
1. **Liên kết khối & khớp gối đầu ("Mềm & Liền"):** Mọi bộ phận nối tiếp phải **gối đầu `0.3–0.6u`** qua đai/cổ khâu (`collar`/`socket`). **Không** để mảnh lơ lửng vô chủ — chi tiết cố ý bay lơ lửng bắt buộc đặt tiền tố `float_` / `orbit_` / `halo_` / `vfx_` / `glow_`.
2. **3 tầng độ dày lưỡi sắc bén:** Sống lưỡi (`1.0–1.4u`) → thân vát (`0.4–0.6u`) → **mép cắt & mũi nhọn (`0.0–0.2u` plane cắt alpha)**. Ràng buộc Blockbench 5.0: đủ **6 face keys** trên mọi cube/plane, tọa độ `[-16, 32]`, xoay đơn trục `{-45, -22.5, 0, 22.5, 45}`.
3. **Bắt buộc nhóm `grip`:** Đặt tên rõ nhóm/cube `grip` (dài `>= 4u`, có texture quấn cán), dùng `--auto-grip` hoặc preset chuẩn thống nhất trong `bbmodel_studio.py` để tâm tay cầm khớp khít vào bàn tay cho từng dạng (`MELEE`/`RANGED`).
4. **Phát sáng gốc Vanilla:** Xuất `light_emission: 15` trực tiếp lên các cube phát sáng (`glow_*`, `*core*`, `*eye*`, `*emissive*`) — không chỉ dựa vào `_e.png` vì Vanilla 1.21.4+/26.3 bỏ qua `_e.png`.

### 1.4 Dựng VFX Anime Sắc Bén (`generators/build_<name>_pack.py`)
1. Dùng profile `--tier vfx --target bettermodel --vfx`: cho phép plane `0` dày và xoay tự do nhiều trục trên chuỗi **8–16 bone cong mượt** (vệt chém, tà lụa, trụ khí).
2. Atlas **`256×256`–`512×512`** theo quy tắc **3 lớp Anime Ink Contrast**: viền mực tối (`#07040e`–`#1a0a2e`) → thân gradient sạch theo hướng lực → lõi trắng mảnh (`< 8%` bề rộng). **Cấm** nhiễu `sin*cos`/checker làm nhòe nét.
3. Animation dùng đường cong **`catmullrom`/easing** với nhịp **Snap → Hold → Fade** (bùng trong 1–3 tick, giữ đỉnh lực 1–2 tick, thu mỏng tan dần), **keyframe bắt buộc chẵn lưới 20 TPS (`0.05s`)** — cấm 100% `linear`.

### 1.5 Vòng lặp Kiểm định Hình học & Thị giác (Visual QA)
1. Validate tự động:
   - Vũ khí: `python3 <studio> validate <weapon.bbmodel> --tier weapon_hd --target display --strict-rig` → **`0 ERROR`**.
   - VFX: `python3 <studio> validate <vfx.bbmodel> --tier vfx --target bettermodel --vfx` → **`0 ERROR`**.
2. Render kiểm định bắt buộc:
   - **`display-sheet`** (`python3 <studio> display-sheet <weapon.json> --out <png> --preset <preset>`): kiểm tra **góc nhìn thứ nhất (chữ thập + badge `CLEAR`/`BLOCKED`)**, **góc nhìn thứ ba cạnh người chơi 1.8 block**, **ô GUI**, và góc 3/4.
   - **`contact-sheet`** đa góc + frame đỉnh lực animation cho vũ khí và mọi VFX.
   - **So sánh 1:1** (`ref_01` **crop vuông** cạnh `hero45` `-45°`) và bảng đối chiếu từng VFX cạnh screenshot gameplay.
3. **Bắt buộc mở kiểm tra mọi ảnh bằng `view_file`**. Sửa độ sắc, độ liền khối, grip, góc nhìn thứ nhất, độ tương phản mực VFX → rebuild → kiểm định lại.
4. Xuất HTML 3D viewer tương tác (affine pixel-art `imageSmoothingEnabled = false`, nút bật/tắt **Emissive** & **Player Scale 1.8b**) và bảng tọa độ cube Blockbench.

### Phase 1 → Phase 2 Gate
> **Dừng kiểm duyệt:** Chỉ chuyển sang Phase 2 khi model 3D, `display-sheet` và VFX đạt chuẩn MCModels và được người dùng xác nhận (trừ khi người dùng yêu cầu chạy trọn gói cả 2 phase ngay từ đầu).

---

## PHASE 2 — Spec Vận hành, Âm thanh 4 Lớp & Đóng gói Server Pack

### 2.1 Trích xuất đầy đủ Spec vận hành
Đọc **nguyên văn** `Overview`, `Updates`, `Compatibility`, `Important Notes`, `Specs`, mô tả YouTube và từng ảnh gameplay để lập ma trận: cơ chế thụ động/đổi dạng, ánh xạ nút, cooldown, bản test `nocool`, danh sách hiệu ứng khi cầm (`idle aura`), neo VFX (`hand`/`tip`) và yêu cầu phiên bản.

### 2.2 Kiến trúc tương thích & Thiết kế Âm thanh 4 lớp
1. Ánh xạ tính năng bản trả phí (MythicMobs Premium / ModelEngine) sang stack miễn phí mục tiêu (**MythicMobs Free + MythicExpansion + BetterModel + Vanilla/ItemsAdder**). Dùng `NETHERITE_SWORD` (tránh `TRIDENT`) làm base material cho vũ khí chuột phải dùng skill.
2. Thêm hiệu ứng tinh tế quanh vũ khí khi cầm (ambient particles/glow), chuyển cảnh khi đổi dạng, và neo VFX theo tay/mũi vũ khí.
3. **Âm thanh 4 lớp (bắt buộc):** Theo [sound_design_pipeline.md](./references/sound_design_pipeline.md), thiết kế đủ **Windup → Slash → Sub-Bass Impact → Resonance/Shatter Tail** khớp tick đỉnh lực animation. Dùng `python3 <studio> synth-sfx --namespace <ns> --out <pack_dir>/resourcepack --theme <crystal|flame|void|steel>` để tạo audio + `sounds.json` (hoặc phối lớp âm Vanilla nếu không dùng custom sound).

### 2.3 Đóng gói & Kiểm định vận hành cuối cùng
1. Xuất song song Vanilla 1.21.4+/26.3 (`pack_format: 46` + `supported_formats` hoặc `min_format`/`max_format` cho 1.21.9+/26.x, `items/*.json`, `models/item/*.json`, `textures/item/*.png`, `sounds.json`) và ItemsAdder 4.x (`contents/<ns>/configs/*.yml` + `resourcepack/...`).
2. Chạy `python3 <studio> validate-pack <pack_dir>`:
   - Kiểm tra đầy đủ `pack.mcmeta`, mọi kiểu `items/*.json` (`model`, `select`, `condition`, `range_dispatch`, `composite`), texture, `light_emission`, `sounds.json`, YAML ItemsAdder, **khớp 100% tên `anim=` trong `BetterModel/models/*.bbmodel`**, và **hiển thị cả `ERROR` lẫn `WARN`** (không giấu cảnh báo).
   - Yêu cầu **`0 ERROR`**; xử lý hoặc giải trình rõ mọi `WARN`.
3. Nếu sửa plugin Java: chạy `./gradlew test build` xác nhận `BUILD SUCCESSFUL`.

## Guardrails & Giới hạn đạo đức
- Chỉ dùng ảnh, video và mô tả công khai cho mục đích học tập / phi thương mại; không vượt paywall/CAPTCHA/login; không tuyên bố model tái tạo là tài sản chính thức của tác giả gốc.
- Không bàn giao khi chưa qua `validate --strict-rig`, kiểm tra `display-sheet` & contact-sheet bằng `view_file` (Phase 1), và `validate-pack` không còn lỗi (Phase 2).
