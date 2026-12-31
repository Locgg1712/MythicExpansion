# Soul Axe — Anime RPG Class Pack (MythicMobs Free + MythicExpansion + BetterModel)

Xem [hướng dẫn khắc phục và kiểm thử trên Paper](KHAC_PHUC.md) để chọn JAR hỗ trợ đẩy lùi theo hướng từ người chơi tới mục tiêu.

Bộ class pack **Soul Axe (`Phantom Reaper`)** được xây dựng hoàn toàn nguyên bản (clean-room) theo phong cách **Spectral Emerald-Mint + Pitch-Black Ink** — chạy 100% trên **MythicMobs Free + MythicExpansion `v3.3.1-mc.26.x` + BetterModel (MIT)**, **không cần** MythicMobs Premium, ModelEngine, MMOItems hay MythicLib.

Hỗ trợ song song cả **2 chế độ hiển thị vũ khí 3D**:
1. **Vanilla Paper 1.21.4+ / 26.x (`item_model`)** — dùng [`resourcepack-final.zip`](resourcepack-final.zip), không cần ItemsAdder.
2. **ItemsAdder 4.x (`contents/soul_axe/` + `/iazip`)** — dùng [`ItemsAdder.zip`](ItemsAdder.zip), hỗ trợ cả `soul_axe:soul_axe` và `soul_axe:soul_axe_nocool`.

---

## Kiến trúc Zero-Premium Stack

| Thành phần thương mại thường dùng | Giải pháp miễn phí trong pack này |
|---|---|
| MythicMobs Premium | **MythicMobs Free** + **MythicExpansion `v3.3.1-mc.26.x`** (`mxAura`, `mxHasAura`, `mxRemoveAura`, `mxDamage`, `mxDash`, `mxVelocity`, `mxPotion`, `mxSkill`, `mxVfx`, `@mxEntitiesInRadius`, `@mxBound`) |
| ModelEngine R4 | **BetterModel** (MIT) + `mxVfx` DummyTracker (tự fallback particle `SOUL_FIRE_FLAME` / `SOUL` / `END_ROD` nếu chưa cài BetterModel) |
| MMOItems / MythicLib | **MythicExpansion Weapon Engine** (`weapons/soul_axe.yml` — cooldown, combo, double-shift, hold-shift, action bar) |
| ItemsAdder bắt buộc | **Vanilla `item_model`** (`resourcepack-final.zip`) **HOẶC** **ItemsAdder 4.x** (`ItemsAdder.zip`) |

---

## Danh sách 6 kỹ năng & thông số thực tế

| Thao tác | Kỹ năng | Hiệu ứng chính | VFX BetterModel | Cooldown |
|---|---|---|---|---|
| **Passive / Giữ Shift (12 ticks)** | **Soul Resonance** | Kích hoạt aura `soul_resonance` (hiệu ứng `GLOW`, không hấp thụ sát thương). Khi nhận đòn tích đủ **5 stack** `soul_resonance_stack` → tiêu hao stack, cấp **Resistance + Speed** (`100t`), nổ sóng trụ xung kích bán kính `5.5` block (`14 + lvl×0.9` SOUL), gây **Slowness** (`60t`) + đẩy lùi | `soul_axe_vfx_resonance` (`orbit_idle` 20t loop / `shockwave_burst` 16t) | `0.8s` (burst CD `40t`) |
| **LMB** | **Reaper Cleave** | Combo 3 nhịp (cửa sổ `40t`): 2 nhát chém cong lưỡi liềm mượt phải/trái (`10 + lvl×0.6` SOUL, bán kính lần lượt `4.8` và `5.0`) → nhịp 3 bổ dọc + nứt đất (`22 + lvl×1.25` SOUL, bán kính `5.4`) | `soul_axe_vfx_slash` (`cleave_wide_r`, `cleave_wide_l`, `cleave_overhead`) + `soul_axe_vfx_ground` (`fissure_slam`) | `0.45s` |
| **RMB** | **Grave Leap** | Nhảy tới bổ dọc tạo vết nứt (`18 + lvl×1.1` SOUL, hất nhẹ, bán kính `5.6`) → nối tiếp `6t` sau bằng nhát chém ngang diện rộng (`16 + lvl×1.0` SOUL, bán kính `6.0`) | `soul_axe_vfx_slash` (`cleave_overhead`, `cleave_followup_wide`) + `soul_axe_vfx_ground` (`fissure_slam`) | `5.0s` |
| **Double Shift** (`350ms`) | **Soul Crusher** | Nhảy cao bổ xuống → phun gai 2 pha (vòng gai vương miện + rừng gai dọc cao), nổ **3 nhịp sát thương** hình trụ (`r=5.8, h=5.0`, xuyên giáp, `13 + hit×2 + lvl×0.75` SOUL mỗi nhịp) | `soul_axe_vfx_crusher` (`spike_eruption` 24t) | `7.0s` |
| **Shift + LMB** | **Wraith Rush** | Lướt nhanh về trước (`forward=1.15`) để lại vệt gai lưng + tia mảnh, tung liên hoàn **4 nhát chém** cách nhau `3t` (`11 + lvl×0.65` SOUL/nhát, bán kính `4.8` ở ba nhát đầu, `5.2` ở nhát cuối) | `soul_axe_vfx_wraith` (`rush_spike_wake` 16t) + `soul_axe_vfx_slash` | `6.0s` |
| **Shift + RMB** | **Dragon's Requiem** *(Ultimate)* | Bật cao cùng Rồng Linh Hồn cel-shaded lao xuống đất đúng `hit_tick=18` → 2 tầng sóng xung kích bát giác + cột xoáy + hố nứt mạng nhện khổng lồ (`58 + lvl×3.2` VOID xuyên giáp, bán kính `9.5`, Slowness `80t`, đẩy lùi) | `soul_axe_vfx_dragon` (`dragon_dive` 40t) + `soul_axe_vfx_ground` (`requiem_crater`) | `20.0s` |

> **Phiên bản test không hồi chiêu:** `SoulAxe_NoCool` (`cooldown: 0.0` cho cả 6 trigger).
> **Âm thanh 4 lớp tùy chỉnh:** 30 file `.ogg` Vorbis (`windup`, `slash`, `impact`, `shatter`, `full` cho cả 6 kỹ năng) đã đóng gói sẵn trong `resourcepack/assets/soul_axe/sounds/skills/` và khai báo tại `assets/soul_axe/sounds.json`.

---

## Cấu trúc thư mục

```text
packs/soul-axe/
├── packinfo.yml                        # Metadata & dependencies
├── VIDEO_ANALYSIS.md                   # Phân tích thực tế từ video MP4 & gallery
├── DESIGN_BLUEPRINT.md                 # Blueprint v3 (bảng màu, xương, timing 20 TPS)
├── QA_REPORT.md                        # Báo cáo kiểm định chi tiết (static, MCP, blind QA, giới hạn live MC)
├── handoff.json / qa.json              # Hồ sơ bàn giao item 3D
├── resourcepack-final.zip              # Resource pack Vanilla 1.21.4+/26.x (pack.mcmeta ở root + 30 OGG)
├── ItemsAdder.zip                      # Gói ItemsAdder 4.x (soul_axe + soul_axe_nocool)
├── models/soul_axe.bbmodel             # Vũ khí gốc (44 cubes, 6 groups, 256×256 atlas + _e.png)
├── BetterModel/models/*.bbmodel        # 6 VFX hoạt hình (slash, resonance, ground, crusher, wraith, dragon)
├── MythicExpansion/weapons/soul_axe.yml
├── MythicMobs/{Items,Mobs,Skills}/     # SoulAxeItems.yml, SoulAxeVfxMobs.yml, SoulAxeSkills.yml (24 skills)
├── generators/                         # Script Python tái tạo model (clean-room)
└── renders/                            # Bộ ảnh render 360, display, icon, contact sheet VFX
```

---

## Hướng dẫn cài đặt trên Paper / Folia Server (1.21.4 – 26.x)

1. **Cài plugin nền:**
   - MythicMobs Free (khuyến nghị `5.x` / `5.14+` tương thích Paper `1.21.4–26.x`)
   - Với Paper 26.x, dùng JDK 25 chạy `./gradlew jar` trên [main](https://github.com/Locgg1712/MythicExpansion/tree/main) có hỗ trợ `AWAY`. Chép JAR từ `build/libs/` vào `plugins/`. Với Paper 1.21, kiểm tra hỗ trợ `AWAY` trên nhánh Java 21 trước khi dùng.
   - *(Khuyến nghị)* **BetterModel** (MIT) → `plugins/` để hiển thị đầy đủ 6 VFX `.bbmodel`.
2. **Copy cấu hình MythicExpansion:**
   - `packs/soul-axe/MythicExpansion/weapons/soul_axe.yml` → `plugins/MythicExpansion/weapons/`
3. **Copy cấu hình MythicMobs Free:**
   - `packs/soul-axe/MythicMobs/Items/SoulAxeItems.yml` → `plugins/MythicMobs/Items/`
   - `packs/soul-axe/MythicMobs/Skills/SoulAxeSkills.yml` → `plugins/MythicMobs/Skills/`
   - `packs/soul-axe/MythicMobs/Mobs/SoulAxeVfxMobs.yml` → `plugins/MythicMobs/Mobs/`
4. **Copy 6 model VFX BetterModel:**
   - `packs/soul-axe/BetterModel/models/*.bbmodel` → `plugins/BetterModel/models/`
5. **Chọn 1 trong 2 cách cài Resource Pack cho vũ khí & âm thanh:**
   - **Cách A — Vanilla `item_model` (khuyến nghị, không cần ItemsAdder):** Dùng `packs/soul-axe/resourcepack-final.zip` (gồm model, texture emissive, `sounds.json` và 30 `.ogg`).
   - **Cách B — ItemsAdder 4.x:** Giải nén `packs/soul-axe/ItemsAdder.zip` vào `plugins/ItemsAdder/` (giữ đúng `contents/soul_axe/...`), chạy `/iazip`. Nếu muốn có âm thanh tùy chỉnh khi dùng ItemsAdder, copy thêm `resourcepack/assets/soul_axe/sounds/` và `sounds.json` vào resourcepack của ItemsAdder rồi `/iazip`.
6. **Reload & nhận vũ khí:**
   ```text
   /bm reload
   /mx reload
   /mm reload
   /mx weapon list
   /mx weapon give SoulAxe
   /mx weapon give SoulAxe_NoCool
   /mm mobs spawn SoulAxe_TrainingDummy
   ```
   Test nhanh riêng item Vanilla (không cần MythicMobs):
   ```mcfunction
   /give @s minecraft:netherite_axe[minecraft:item_model="soul_axe:soul_axe"]
   ```

### Mẹo hiệu năng / giảm hiệu ứng (Reduced Effects)
- Nếu test trên server đông người hoặc máy yếu: tắt particle phụ bằng cách giảm `a=...` ở các dòng `particles{...}` trong `SoulAxeSkills.yml`, hoặc tạm giảm `scale` của `soul_axe_vfx_dragon` (`2.35` → `1.7`) và `soul_axe_vfx_crusher` (`1.75` → `1.3`).
- Nếu không cài BetterModel, `mxVfx` sẽ tự động dùng `fallbackParticle` nên server không bị lỗi console.

---

## Checklist test thực trong game (Live Minecraft Server/Client)

*(Dành cho kiểm thử thực tế trên Paper server + Minecraft client thật, vì VM Linux headless không chạy Minecraft client)*

- [ ] **Startup & Reload sạch:** `/bm reload`, `/mx reload`, `/mm reload` không báo ERROR/Exception; `/mx weapon list` hiện `SoulAxe` và `SoulAxe_NoCool`.
- [ ] **Hiển thị vũ khí 3D:** Cầm tay phải góc nhìn thứ 1 (không che màn hình), góc nhìn thứ 3 (đúng vị trí `grip`), rơi trên đất và icon trong kho đồ/hotbar không bị cắt mép.
- [ ] **Soul Resonance (Passive / Hold Shift):** Giữ Shift `0.6s` thấy vòng mảnh sáng dưới chân (`orbit_idle`); để `SoulAxe_TrainingDummy` / mob đánh đủ 5 lần → kích hoạt `shockwave_burst`, nhận Resistance + Speed, mob quanh `5.5` block dính Slowness và bị đẩy lùi.
- [ ] **Reaper Cleave (LMB 3 nhịp):** Chém 3 lần liên tiếp trong `40t` ra đúng thứ tự `cleave_wide_r` → `cleave_wide_l` → `cleave_overhead` + vết nứt đất; âm thanh whiff tách biệt với hit confirm.
- [ ] **Grave Leap (RMB):** Nhân vật nhảy lên bổ xuống tạo vết nứt, hất nhẹ mục tiêu; `6t` sau xuất hiện nhát chém ngang rộng (`cleave_followup_wide`).
- [ ] **Soul Crusher (Double Shift):** Nhấn Shift 2 lần trong `350ms` nhảy cao bổ xuống, gai 2 pha trồi lên và gây **3 nhịp sát thương** xuyên giáp trong vùng trụ `r=5.8`.
- [ ] **Wraith Rush (Shift + LMB):** Lướt thẳng để lại vệt gai lưng + dải gió cong 2 bên và chém 4 nhịp xen kẽ trái/phải/rộng (`SoulAxe_WraithRush_CleaveR` → `CleaveL` → `CleaveR` → `CleaveWide`).
- [ ] **Dragon's Requiem (Shift + RMB):** Nhảy cao cùng rồng lao xuống đúng `tick 18`, 2 tầng sóng bát giác + hố nứt mạng nhện khổng lồ + âm thanh trầm nặng; sát thương `VOID` xuyên giáp trong `9.5` block.
- [ ] **Chế độ No Cooldown & Unmount:** Đổi sang `SoulAxe_NoCool` xác nhận spam được cả 6 kỹ năng; đổi sang item khác xác nhận aura/VFX tự dọn sạch.
- [ ] **Âm thanh `.ogg`:** Nghe đủ `windup`, `slash`, `impact`, `shatter` cho cả 6 kỹ năng qua Resource Pack (`resourcepack-final.zip`).

---

## Tái tạo model từ script nguồn

```bash
python3 packs/soul-axe/generators/build_soul_axe_weapon.py
python3 packs/soul-axe/generators/build_soul_axe_vfx.py
python3 .agents/skills/mc-classpack-recreation/scripts/bbmodel_studio.py validate-pack packs/soul-axe --profile class --mc 1.21.4 --json
```
