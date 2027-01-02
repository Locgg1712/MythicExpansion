# Neo Prism Shuriken — Zero-Premium RPG Class Pack

Tái dựng độc lập class **Neo Prism Shuriken** (*Cyber-Corruption Assassin*) theo stack **100% Zero-Premium**:
- **Paper / Folia `26.x`** (Java `25`)
- **MythicMobs Free `5.14.0`**
- **MythicExpansion `3.4.0-mc.26.x`**
- **BetterModel `3.10+`** (MIT)
- **Vanilla `item_model` (`1.21.4+` / `26.x`, `light_emission: 15`)** + **ItemsAdder `4.x`**

---

## Thành phần gói
- **Vũ khí 3D (`java_block`, `128×128`, 15 màu pixel-art chuẩn):** [`models/neo_prism_shuriken.bbmodel`](models/neo_prism_shuriken.bbmodel) (33 cubes, 6 bones, `display.gui: [0,0,45]`), native JSON export (`light_emission: 15` trên 26 element neon, `0` trên khung gunmetal/collar), kèm albedo `.png` và emissive mask `_e.png`.
- **10 BetterModel VFX (`free`, lưới chuẩn 20 TPS, `catmullrom`/`bezier`, `<= 20` bone):**
  - `nps_vfx_shuriken_proj` (`spin_throw`, `idle`, `giant_hover`, `orbit_laser`)
  - `nps_vfx_x_slash` (`x_slash_pop`)
  - `nps_vfx_lotus_tether` (`tether_loop`, `barrage_charge`)
  - `nps_vfx_vortex_cross` (`cross_expand`)
  - `nps_vfx_collapse_domain` (`collapse_full`)
  - `nps_vfx_ground_crack` (`crack_fade`)
  - `nps_vfx_updraft_vortex` (`updraft_rise`)
  - `nps_vfx_plasma_wings` (`wings_glide`)
  - `nps_vfx_orbiter` (`orbiter_spin`)
  - `nps_vfx_glitch_spikes` (`counter_burst`)
- **Âm thanh 4 lớp (`22` file `.ogg` Vorbis, `44100 Hz` mono, đỉnh ≤ `-1.5 dBFS`):** `sounds.json` + `sounds/skills/*.ogg`.
- **Gói đóng sẵn:**
  - `resourcepack-final.zip` (Vanilla, `pack.mcmeta` dual-format `[46, 98]` ngay tại gốc)
  - `ItemsAdder.zip` (đủ `contents/neo_prism_shuriken/` kèm `models/`, `textures/`, `resourcepack/assets/neo_prism_shuriken/` và toàn bộ 22 `.ogg`)
- **Cinematic mẫu:** [`MythicExpansion/cinematics/neo_prism_showcase.yml`](MythicExpansion/MythicExpansion/cinematics/neo_prism_showcase.yml) (`CATMULL_ROM` spline).

---

## Bảng 7 kỹ năng & Đồng hồ chiến đấu 20 TPS

| # | Kỹ năng | Phím kích hoạt | Cooldown | Nhịp chính (ticks @ 20 TPS) | Cơ chế MythicExpansion 3.4.0 |
|---:|---|---|---:|---|---|
| 0 | **Glitch Counter** | `Passive` (`nps_glitch_counter`) | `4.0s` *(aura)* | Liên tục (`180t`) → phản đòn tức thì | `mxOrbital` (2 vệ tinh `180°`) + `mxAura{onDamagedSkill}` + `mxOnDamaged` → gai glitch đẩy lùi |
| 1 | **Cyber Ricochet** | `LEFT_CLICK` | `0.55s` | Phóng `t0` → 3 lần nảy (`+4t/hop`) | `mxBullet` (`text=§r` + `betterModel` `idle` spin + trail) + `mxChainMissile{mode=PROJECTILE}` + X-Slash |
| 2 | **Cyber Tether** | `RIGHT_CLICK` | `6.0s` | `t0` mở hoa sen → nhịp `t0/10/20/30/40` → đóng `t50` | `mxPin` + `origin=pin:nps_tether` + `pull{velocity=4.5;toOrigin=true}` + `SLOWNESS` |
| 3 | **Cyber Vortex Cross** | `SHIFT_RIGHT_CLICK` | `9.0s` | Bung ray `t0–t6` → kéo `t6, t12` → nổ tâm `t19` | `mxPin` + `mxVelocity{mode=AWAY;x=-0.72}` pull → `AWAY` blast |
| 4 | **System Collapse** | `SHIFT_LEFT_CLICK` | `22.0s` | Domain `t0` (`1.45×`) → 3 laser `120°` (`t14/24/34`) → overload `t47` → nứt đất `t68` | `mxPin` + bát giác hologram + 3 góc laser + spikes + aftermath |
| 5 | **Plasma Updraft** | `DOUBLE_SHIFT` | `8.0s` | Lốc `t0` (`1.25×`, `r=4.5`) → bật cánh `t4` (`0.74×`, `up=0.35`) → lượn `t4–t54` → `SLOW_FALLING` `t48–78` | `mxDash` + `mxOnDamaged{immunities=FALL}` + `mxPotion{SLOW_FALLING}` + `slot=nps_wings` |
| 6 | **Binary Barrage** | `HOLD_SHIFT` (`18t`) | `12.0s` | Hoa sen `t0` → Shuriken `1.45×` `t10` → 360° nova `t20/24` | `mxOrbital` (`18t`, 6 phi tiêu quay) + `X-Slash` diện rộng `r=7.5` |

> **Lưu ý phím:** Video gốc ghi nhầm `"SENAK"` cho Plasma Updraft. Pack ánh xạ Plasma Updraft sang **`DOUBLE_SHIFT`** để không đụng `HOLD_SHIFT` (Binary Barrage), `SHIFT+LMB` (System Collapse) hay `SHIFT+RMB` (Cyber Vortex Cross).

---

## Cài đặt nhanh
1. Copy `MythicExpansion/weapons/neo_prism_shuriken.yml` → `plugins/MythicExpansion/weapons/`
2. Copy `MythicExpansion/cinematics/neo_prism_showcase.yml` → `plugins/MythicExpansion/cinematics/` *(tuỳ chọn)*
3. Copy `MythicMobs/Items/*`, `Skills/*`, `Mobs/*` → tương ứng trong `plugins/MythicMobs/`
4. Copy `BetterModel/models/nps_vfx_*.bbmodel` → `plugins/BetterModel/models/`
5. Chọn **1 trong 2** cách cài resource pack:
   - **Vanilla:** đặt `resourcepack-final.zip` vào `resourcepacks/` (hoặc host cho `server.properties`).
   - **ItemsAdder 4.x:** giải nén `ItemsAdder.zip` vào `plugins/ItemsAdder/` (đã có sẵn `contents/neo_prism_shuriken/`) rồi chạy `/iazip`.
6. Tải lại plugin:
   ```text
   /mm reload
   /bm reload
   /mx reload
   /mx validate
   ```

## Lệnh thử nghiệm & Gỡ cài đặt
```text
/mx weapon list
/mx weapon give NeoPrismShuriken
/mx weapon give NeoPrismShuriken_NoCool
/mm items get NeoPrismShuriken
/give @p netherite_sword[minecraft:item_model="neo_prism_shuriken:neo_prism_shuriken"]
/mx camera play nps_showcase
```
**Gỡ thử:** Xoá các file `neo_prism_shuriken*` / `NeoPrismShuriken*` / `nps_vfx_*` trong 3 thư mục plugin và khôi phục resource pack cũ, sau đó chạy `/mm reload`, `/bm reload`, `/mx reload`.

---

## Tái dựng & Kiểm tra nội bộ
```bash
python3 packs/neo-prism-shuriken/generators/build_neo_prism_weapon.py
python3 packs/neo-prism-shuriken/generators/build_neo_prism_vfx.py
python3 packs/neo-prism-shuriken/generators/build_neo_prism_audio.py
python3 packs/neo-prism-shuriken/generators/package_pack.py
python3 packs/neo-prism-shuriken/generators/render_qa_bundle.py
python3 tools/mc3d/bbmodel_studio.py validate-pack packs/neo-prism-shuriken
```
Xem chi tiết phân tích video tại [`VIDEO_ANALYSIS.md`](VIDEO_ANALYSIS.md), thiết kế 20 TPS tại [`DESIGN_BLUEPRINT.md`](DESIGN_BLUEPRINT.md), và kết quả QA mù 2 lượt tại [`QA_REPORT.md`](QA_REPORT.md).
