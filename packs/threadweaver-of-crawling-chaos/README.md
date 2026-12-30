# Outer Gods Classes — The Threadweaver of Crawling Chaos (Phase 1 + Phase 2 Pack)

> Bản này cần MythicExpansion có hỗ trợ `mxProjectile{hitAsTrigger=true}`. Hãy cập nhật plugin cùng với cấu hình và tạo lại gói tài nguyên BetterModel qua MythicAssets. Nếu chỉ thay YAML, lá bài bật lại có thể áp hiệu ứng sai mục tiêu.

Gói class RPG **MythicMobs Free + MythicExpansion + BetterModel** hoàn chỉnh (không phụ thuộc MythicMobs Premium, ModelEngine, MMOItems hay MythicLib), hỗ trợ đồng thời **Vanilla ResourcePack 1.21.4 (`pack_format: 46`)** và **ItemsAdder 4.0.13+ (modern `graphics.model`)**.

## Bản chỉnh hiệu ứng

Cập nhật cả 16 model BetterModel, hai file Skills và Mobs. Tạo lại resource pack BetterModel và tải lại trên client. Dùng MythicExpansion để nhận 2× Shift và giữ Shift. Chỉ cài một bộ trigger.

- Kiểm tra bằng cách bắn Sigil Volley trúng địch để tích Thread trước. Mỗi lần dùng Crow Hex, Elixirs, Doomspike, Crucible hoặc Spell Circle tốn 1 Thread. Đây là mức thử nghiệm vì trang sản phẩm không ghi chi phí. Bản thử VFX riêng bỏ điều kiện này.
- Nhấn Shift hai lần trong 350 ms. Bình rời tay sau 2, 4 và 6 tick, mỗi lần chọn ngẫu nhiên một trong bốn màu. Thử ném ngoài đồng, trước tường và vào vạc. Mỗi bình chỉ gọi một kỹ năng va chạm, vùng tác dụng có nhiều nhịp.
- Giữ Shift 18 tick. Đi ra ngoài và kiểm tra vòng giữ nguyên tâm, rìa ở khoảng 6 block. Vòng mở 13 tick, duy trì 207 tick, khép 9 tick. Dùng Shift + chuột phải trong vòng để kiểm tra hai vành Outer God.
- Cấu hình dùng projectile MOB của MythicMobs. Đã kiểm tra tĩnh, chưa chạy thử Paper và client. Dùng phiên bản MythicExpansion tương thích với server của bạn. Các báo cáo QA cũ mô tả bản trước khi sửa.

---

## 1. Cấu trúc bàn giao

- **`dist/threadweaver-resourcepack.zip`** — Resource pack Vanilla 1.21.4 (`pack.mcmeta` ở gốc): gồm `eye_seal_athame` (texture động `.mcmeta` 8 frame chớp mắt + chảy máu), `witch_hat`, **8 icon 32×32**, và **38 file âm thanh Ogg Vorbis** (`sounds.json`).
- **`dist/threadweaver-itemsadder.zip`** — Gói ItemsAdder 4.x (`contents/threadweaver/`): gồm `eye_seal_athame`, `eye_seal_athame_nocool`, `witch_hat`, và 8 icon.
- **`dist/threadweaver-classpack-full.zip`** — Trọn bộ server pack (`BetterModel/`, `MythicExpansion/`, `MythicMobs/`, `MythicCrucible/`, `ItemsAdder/`, `resourcepack/`, `README.md`).
- **`item_delivery_r02/`** — Gói giao riêng cây dao `Eye-Seal Athame` bản R21 (cánh tiểu quỷ + `.mcmeta` 8 frame).
- **Tài liệu QA:** [`PHASE1_QA_REPORT.md`](PHASE1_QA_REPORT.md) và [`PHASE2_QA_REPORT.md`](PHASE2_QA_REPORT.md).

---

## 2. Cài đặt

### A. Plugin bắt buộc
- Paper `1.21.4+`
- **MythicMobs Free**
- **MythicExpansion** (Weapon Engine + `mxVfx`, `mxDamage`, `mxRaytrace`, `mxDash`, `mxAura`, `mxMath`, `mxExpr`, `mxCamera`)
- **BetterModel** (để hiển thị 16 model VFX 3D; nếu thiếu, `mxVfx` tự fallback sang hạt particle)
- *(Tùy chọn)* **ItemsAdder 4.0.13+** nếu không dùng Vanilla ResourcePack
- *(Tùy chọn)* **MythicCrucible** — **chỉ cài 1 trong 2**: `MythicExpansion/weapons/threadweaver.yml` **HOẶC** `MythicCrucible/ThreadweaverCrucibleItems.yml` (không bật đồng thời để tránh double-trigger).

### B. Copy file
1. **BetterModel:** copy `BetterModel/models/tw_*.bbmodel` (16 file) vào `plugins/BetterModel/models/` rồi chạy reload BetterModel.
2. **MythicMobs:**
   - `MythicMobs/Skills/ThreadweaverSkills.yml` → `plugins/MythicMobs/Skills/`
   - `MythicMobs/items/ThreadweaverItems.yml` → `plugins/MythicMobs/items/`
   - `MythicMobs/Mobs/ThreadweaverVfxMobs.yml` → `plugins/MythicMobs/Mobs/`
   - Chạy `/mm reload`.
3. **MythicExpansion:**
   - `MythicExpansion/weapons/threadweaver.yml` → `plugins/MythicExpansion/weapons/`
   - *(Tùy chọn showcase arena)* `MythicExpansion/cinematics/threadweaver_outer_god_arena.yml` → `plugins/MythicExpansion/cinematics/` (chỉnh `world` và `x/y/z` theo tọa độ đấu trường của bạn).
   - Chạy reload MythicExpansion.
4. **Hình ảnh & Âm thanh (chọn 1 nhánh):**
   - **Vanilla 1.21.4:** đặt `dist/threadweaver-resourcepack.zip` vào `resourcepacks/` (hoặc host làm server resource pack).
   - **ItemsAdder 4.x:** giải nén `dist/threadweaver-itemsadder.zip` vào `plugins/ItemsAdder/`, chạy `/iazip` (tùy chọn chép thêm `assets/threadweaver/sounds/` & `sounds.json` nếu muốn dùng SFX Ogg custom trong pack ItemsAdder).

---

## 3. Lệnh thử nghiệm

- **Vanilla item model (1.21.4):**
  - `/give @s minecraft:netherite_sword[minecraft:item_model="threadweaver:eye_seal_athame"]`
  - `/give @s minecraft:carved_pumpkin[minecraft:item_model="threadweaver:witch_hat"]`
  - `/give @s minecraft:paper[minecraft:item_model="threadweaver:icon_sigil_volley"]` *(tương tự cho `icon_eye_seal_athame`, `icon_thread_passive`, `icon_crow_hex`, `icon_eldritch_elixirs`, `icon_doomspike`, `icon_abyssal_crucible`, `icon_spell_circle`)*
- **MythicMobs Free:**
  - `/mm items give <player> ThreadweaverAthame`
  - `/mm items give <player> ThreadweaverAthame_NoCool` *(bản test không hồi chiêu)*
  - `/mm items give <player> ThreadweaverWitchHat`
  - `/mm mobs spawn ThreadweaverAvatarBoss` *(boss trình diễn đội mũ phù thủy + cầm dao)*
- **ItemsAdder:**
  - `/iagive <player> threadweaver:eye_seal_athame`
  - `/iagive <player> threadweaver:eye_seal_athame_nocool`
  - `/iagive <player> threadweaver:witch_hat`

---

## 4. Bảng chiêu thức & Combo

| Thao tác Input | Kỹ năng | Cooldown | Cơ chế & tương tác chéo |
| --- | --- | ---: | --- |
| **Passive** | **Thread of Crawling Chaos** | — | Tối đa `6` điểm `tw_thread`; vòng 6 mắt (`tw_vfx_thread_halo`) + đầu mắt bay phụ (`tw_vfx_athame_idle`). Hồi khi `Sigil Volley` trúng đích. |
| **LMB** | **Sigil Volley** *(hoặc Doomspike)* | `0.45s` | Phóng 1 bùa Ofuda, phản xạ 1 lần khi chạm khối. Ba lá cách nhau 120° quay quanh mục tiêu ở mọi tầng, tích tầng `1–3` vòng quanh mục tiêu (đủ 3 tầng nổ `VOID` phụ), hồi `Thread`, kích nổ `Crow Hex`. Tự ưu tiên bắn **Empowered Doomspike** nếu đứng trong `Spell Circle` và còn `Thread`, hoặc bắn **Armed Doomspike** 1-2-3 nếu đã nạp giáo. |
| **RMB** | **Crow Hex** | `5.0s` | 3 nhịp: tóe mực + phóng quạ (`flight`) → gắn ấn `tw_hex_mark` (`hex_mark_loop`, `80t`) → mọi kỹ năng Threadweaver khác đánh trúng đều kích nổ `detonate` gây sát thương `VOID` diện rộng theo `tw_thread`. |
| **2× Shift** | **Eldritch Elixirs** | `7.0s` | Nhảy lùi (`mxDash`) và ném ngẫu nhiên 3 bình theo quỹ đạo parabol từ 4 loại (**Cyan Ice** làm chậm, **Red Blood** hồi máu, **Orange Magma** đốt cháy, **Void Hex** suy yếu & Wither). Ném trúng `TW_Crucible` sẽ **kích nổ vạc** (bình Magma gây nổ cực đại hơn!). |
| **Shift + LMB** | **Doomspike** | `8.0s` | Triệu hồi 3 giáo lơ lửng (`summon_ready`, `tw_doomspike_charges = 3`), bấm LMB phóng lần lượt `1-2-3`. **Trong `Spell Circle`:** bung cánh gai sau lưng (`tw_vfx_circle_wings`) và bắn loạt 3 tia xuyên + cọc gai trồi từ đất (`ground_impale`). |
| **Shift + RMB** | **Abyssal Crucible** | `14.0s` | Gọi vạc `TW_Crucible` hút quái vào tâm mỗi `10t`, đập đất định kỳ `20t`, nổ cực đại khi trúng bình thuốc. **Trong `Spell Circle`:** gọi combo tối thượng **Outer God** (`summon_unfold` → `ritual_channel` 80t kéo/trói → `final_slam_blast` đập tay nổ diện rộng `12m`). |
| **Hold Shift** (`18t`) | **Spell Circle** | `16.0s` | Mở vùng cường hóa bán kính 11 khối, không tự gây sát thương. Vòm ma trận đỏ (`unfold` → `active_loop` → `fade`), lưu tạm `(tw_circle_x, y, z)` trong `VariableStore` (không ghi bẩn `pins.yml`), chuyển stance `CIRCLE_EMPOWERED` trong `220t`. |

> **Lưu ý về `mxCamera`:** `CinematicEngine` dùng tọa độ thế giới cố định và chế độ `SPECTATOR`, nên `mxCamera{path=threadweaver_outer_god_arena}` **không** được gắn mặc định vào chiêu đánh thế giới mở. Chỉ gọi qua skill showcase đấu trường `TW_OuterGod_ShowcaseCamera`.

---

## 5. Gỡ cài đặt

1. Xóa 16 file `tw_*.bbmodel` khỏi `plugins/BetterModel/models/`.
2. Xóa `ThreadweaverSkills.yml`, `ThreadweaverItems.yml`, `ThreadweaverVfxMobs.yml` khỏi `plugins/MythicMobs/`.
3. Xóa `threadweaver.yml` khỏi `plugins/MythicExpansion/weapons/` và `threadweaver_outer_god_arena.yml` khỏi `plugins/MythicExpansion/cinematics/`.
4. Xóa `contents/threadweaver/` khỏi `plugins/ItemsAdder/` (hoặc gỡ `threadweaver-resourcepack.zip` khỏi `resourcepacks/`), rồi reload/tạo lại pack.
