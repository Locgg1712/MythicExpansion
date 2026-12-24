---
name: mc-classpack-recreation
description: >-
  Two-phase pipeline to recreate high-fidelity (95-100%) Minecraft 3D weapons, VFX, and RPG
  class packs on Linux cloud from public product pages, screenshots, and YouTube showcases.
  Phase 1 researches imagery/videos to build true-3D Blockbench 5.0 weapons and translucent
  anime VFX with 1:1 visual QA; Phase 2 studies verbatim product specs, notes, videos, and
  gameplay screenshots to implement and validate full server operations on MythicMobs Free,
  MythicExpansion, BetterModel, ItemsAdder, and Vanilla 1.21.4+/26.3 resource packs. Use
  whenever the user asks to recreate Minecraft 3D models/VFX or build an RPG class pack
  from reference links/images — including Vietnamese prompts like "tái hiện model VFX",
  "dựng Blockbench từ ảnh/video", or "triển khai class pack".
---

# Minecraft 3D Model, VFX & Class Pack Recreation (2-Phase Pipeline)

Quy trình 2 Phase tách bạch **chất lượng hình ảnh ~95–100%** (Phase 1) và **triển khai vận hành server chuẩn xác** (Phase 2) cho mục đích học tập / phi thương mại.

- Chi tiết kỹ thuật Phase 1: [phase1_modeling_vfx.md](./references/phase1_modeling_vfx.md)
- Chi tiết kỹ thuật Phase 2: [phase2_implementation_ops.md](./references/phase2_implementation_ops.md)

## Bước 0 — Bootstrap môi trường Linux Cloud
1. Kiểm tra `PIL` (Pillow), `numpy`, `pyyaml`. Nếu thiếu, chạy `tools/setup-linux-3d-env.sh` (hoặc `pip install pillow numpy pyyaml`).
2. Định vị CLI studio: ưu tiên `tools/mc3d/bbmodel_studio.py` nếu repo có sẵn; nếu không, dùng [bbmodel_studio.py](./scripts/bbmodel_studio.py) đi kèm bản Global của skill.

---

## PHASE 1 — Nghiên cứu Hình ảnh/Video & Tái hiện Model 3D + VFX (~95–100%)

### 1.1 Thu thập tư liệu thị giác
1. Dùng `browser` subagent (`Model: "flash"`) mở trang sản phẩm (MCModels, Sketchfab...) và link video YouTube:
   - Chụp/lưu toàn bộ ảnh gallery độ phân giải gốc vào `reference/ref_01_*.png`, `ref_02_*.png`, ...
   - Đọc tiêu đề, mô tả/chapter video và chụp frame showcase/skill nếu trình phát hoạt động.
2. **Minh bạch nguồn bị chặn:** Không vượt paywall, CAPTCHA hay login wall. Nếu video báo `"Video unavailable"` hoặc trang bị chặn, ghi chú trung thực và xin người dùng upload ảnh/frame cắt — **không** tự bịa ảnh AI thay thế.

### 1.2 Phân tích hình học & bảng màu thực
1. Mở toàn bộ ảnh `ref_*.png` bằng `view_file`.
2. Dùng Python (`PIL` + `numpy`) xoay ảnh vũ khí chéo (`45°`) về trục đứng để đo chính xác tỷ lệ từng đoạn (`pommel`, `shaft`, `shards`, `guard`, `collar`, `spearhead`), độ rộng tối đa và mật độ texel (`Texture Resolution: 16`).
3. Lập bảng tách rõ **Quan sát trực tiếp** vs. **Phải ước lượng** (độ dày trục Z, đối xứng mặt sau, offset góc nhìn thứ nhất).
4. Trích xuất bảng màu hex thực (`<= 16–24` màu + tập emissive riêng cho `_e.png`). Không tự thêm viền vàng, kim loại xám hay màu neon không có trong ảnh gốc.

### 1.3 Dựng True-3D Weapon & Translucent Anime VFX bằng script tái lập
1. **Vũ khí (`generators/build_<name>_faithful.py`):**
   - Ưu tiên **khối hình học 3D góc cạnh** (khung rỗng xuyên thấu, ngoàm hở khe không khí, mũi vát `±22.5°/±45°`) thay vì sprite 2D phẳng bo tròn.
   - Ràng buộc Blockbench 5.0: ghi đủ **6 face keys** trên mọi cube, tọa độ trong `[-16, 32]`, xoay đơn trục thuộc `{-45, -22.5, 0, 22.5, 45}`, cạnh `>= 1.0`.
   - Đóng gói integer-packed `128×128` atlas + `_e.png`; đặt `display` 3rd-person đúng tỷ lệ hoành tráng in-game (ví dụ trường thương ~3 block).
2. **VFX BetterModel (`generators/build_<name>_pack.py`):**
   - Dùng tấm mỏng (`1.0` unit dày, chỉ mặt rộng gán texture, các cạnh mỏng để `texture: None` để không lộ viền hộp thô).
   - Vẽ sprite RGBA alpha-gradient `128×128` giàu sắc độ tím/tối chủ đạo (vệt chém trăng khuyết, tia sáng 4 cánh, giáo siêu thanh, vòng xung kích bát giác, vòng lửa hoa sen, trụ năng lượng + màn khói tối + gai tinh thể).

### 1.4 Vòng lặp Kiểm định Thị giác (Visual QA — lặp tối thiểu 2 vòng nếu còn lệch)
1. Chạy `python3 <studio> validate <file.bbmodel>` → yêu cầu **`0 ERROR`** trên toàn bộ model vũ khí & VFX.
2. Render bằng `bbmodel_studio.py` (2-pass alpha + bloom dịu `mix=0.18`):
   - 4 giai đoạn dựng (`stage1..3` clay + `stage4` textured `hero45` chuẩn `-45°`).
   - `contact-sheet` 4 góc cho vũ khí (Melee & Ranged) và 4 VFX.
   - **So sánh 1:1** (`ref_01` crop vuông không méo tỷ lệ cạnh `hero45`).
   - **Bảng đối chiếu 4 VFX** cạnh các ảnh `ref_02..ref_07`.
3. **Bắt buộc mở kiểm tra từng ảnh bằng `view_file`**. Sửa độ bão hòa, bloom, góc cạnh, khoảng hở → rebuild → render lại cho tới khi đạt chuẩn ~95–100%.
4. Xuất HTML 3D viewer tương tác (nhúng toàn bộ model vũ khí + VFX, affine pixel-art `imageSmoothingEnabled = false`, nút bật/tắt **Emissive Glow** & **Player Scale 1.8 block**) và tài liệu hướng dẫn Blockbench kèm bảng tọa độ cube chính xác.

### Phase 1 → Phase 2 Gate
> **Dừng kiểm duyệt:** Chỉ chuyển sang Phase 2 khi model 3D & VFX đã đạt độ giống trực quan (~95–100%) và được người dùng xác nhận (trừ khi người dùng yêu cầu chạy trọn gói cả 2 phase ngay từ đầu).

---

## PHASE 2 — Nghiên cứu Ghi chú/Video/Ảnh & Triển khai Vận hành Server Pack

### 2.1 Trích xuất đầy đủ Spec vận hành
1. Đọc **nguyên văn** các mục `Overview`, `Updates`, `Compatibility`, `Important Notes`, `Specs` trên trang sản phẩm cùng mô tả video YouTube và từng ảnh gameplay (`ref_02..ref_07`).
2. Lập bảng đặc tả vận hành đầy đủ:
   - Cơ chế thụ động / đổi dạng (ví dụ `Twin Form` giữ Shift 1s).
   - Ánh xạ từng nút (`Left Click`, `Right Click`, `Double Shift`, `Shift + L/R`), dạng Melee/Ranged, cooldown, bản test không hồi chiêu (`nocool`).
   - Yêu cầu phiên bản Minecraft/plugin và danh sách sound, particle, VFX animation.

### 2.2 Thiết kế kiến trúc tương thích trên stack mục tiêu
1. Đối chiếu tính năng bản trả phí (MythicMobs Premium / ModelEngine) với stack miễn phí mục tiêu (ví dụ **MythicMobs Free + MythicExpansion + BetterModel + Vanilla/ItemsAdder**).
2. Bổ sung hoặc mở rộng module plugin còn thiếu (trigger, cooldown HUD, bridge gọi BetterModel/ItemsAdder) kèm unit test (`./gradlew test build` → `BUILD SUCCESSFUL`).
3. Dùng `NETHERITE_SWORD` (tránh `TRIDENT`) làm base material cho vũ khí chuột phải dùng skill để không xung đột ném/gồng mặc định.

### 2.3 Đóng gói & Đồng bộ đa mục tiêu
1. Đồng bộ `.bbmodel` VFX vào `BetterModel/models/` (tiền tố bone `glow_`/`vfx_`, keyframe bội số `50ms`/20 TPS, khớp **100% tên animation** với file skill MythicMobs).
2. Xuất song song:
   - Vanilla Java 1.21.4+/26.3 (`pack_format: 46`, `supported_formats: [46, 99]`, `items/*.json`, `models/item/*.json`, `textures/item/*.png`).
   - ItemsAdder 4.x (`contents/<ns>/configs/*.yml` + `resourcepack/...`).
3. Hoàn thiện cấu hình `MythicExpansion/weapons/*.yml`, `MythicMobs/{Items,Mobs,Skills}/*.yml` (cả bản thường & `nocool`) và `README.md` hướng dẫn cài đặt.

### 2.4 Kiểm định vận hành cuối cùng
1. Chạy `python3 <studio> validate-pack <pack_dir>` → yêu cầu **`CLEAN (0 errors, 0 warnings)`** (khớp 100% skill, VFX model ID, YAML/JSON/texture).
2. Nếu có thay đổi Java plugin: chạy `./gradlew test build` xác nhận pass toàn bộ test.

## Guardrails & Giới hạn đạo đức
- Chỉ dùng ảnh, video và mô tả công khai cho mục đích học tập / phi thương mại; không vượt paywall/CAPTCHA/login; không tuyên bố model tái tạo là tài sản chính thức của tác giả gốc.
- Không bàn giao khi chưa qua vòng lặp Visual QA bằng `view_file` (Phase 1) hoặc `validate-pack` sạch `0 errors, 0 warnings` (Phase 2).
