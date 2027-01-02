# RAIKOU — Electro-Cosmic Odachi RPG Class Pack (V2 Modular Layered VFX)

Bộ class pack nguyên bản **RAIKOU (Electro-Cosmic Odachi)** chạy hoàn toàn trên **MythicMobs Free + MythicExpansion + BetterModel (MIT)**, **không cần** MythicMobs Premium, ModelEngine, MMOItems hay MythicLib.

Hỗ trợ song song:
- **Vanilla Paper 1.21.4 – 26.x** (`item_model` + `light_emission: 15` trong `dist/raikou-resourcepack.zip`)
- **ItemsAdder 4.x** (`dist/raikou-itemsadder.zip` -> `plugins/ItemsAdder/contents/raikou/`)

---

## Kiến trúc 10 Modular BetterModel VFX (Ghép lớp theo nhịp 20 TPS)

Thay vì nhồi nhiều hiệu ứng vào 1 model duy nhất, V2 tách thành **10 model BetterModel chuyên biệt** độ phân giải cao (`128x128` & `256x256`) rồi ghép lớp (layered composition) trực tiếp trong `RaikouSkills.yml`:

| Model BetterModel | Res | Clip chính | Vai trò & cách ghép lớp |
|---|---:|---|---|
| `vfx_raikou_crescent_slash` | 256×256 | `slash_right`, `slash_left`, `slash_vert`, `slash_horiz_wide`, `ult_sweep_giant` | 1 cung trăng liền mạch cực sắc (0 đường nối cánh hoa!) cho combo LMB, Voltaic & cú quét khổng lồ Ult `60s`. |
| `vfx_raikou_lightning_burst` | 128×128 | `spark_cross_x`, `sky_bolt_strike`, `ground_cracks_burst`, `wave_projectile` | Tia sét mảnh ziczac, tia chém X sắc, sét đánh từ trời, vết nứt sét tỏa nền, sóng kiếm bay. |
| `vfx_raikou_galaxy_dash` | 128×128 | `dash_pierce`, `dash_galaxy_burst` | Mũi giáo năng lượng 6 cánh 3D + sao khởi phát sáng đầu tia. |
| `vfx_raikou_voltaic_orb` | 256×256 | `voltaic_charge`, `voltaic_loop` (seamless) | Quả cầu điện + 3 vòng **nhát chém tròn sắc bén** (2 cung đối xứng 155° tím/vàng kim). |
| `vfx_raikou_void_rift_ground` | 256×256 | `void_rift_open` | Vết nứt hư không **bất đối xứng không phải hình tròn** với răng cưa trắng-tím & nền sao vũ trụ. |
| `vfx_raikou_abyssal_impale` | 128×128 | `impale_stab` | 6 gai hư không cong tím đen có ngạnh **đâm chụm vào từng thực thể** trong vết nứt (`@mxEntitiesInRadius`). |
| `vfx_raikou_stance_emblem` | 128×128 | `emblem_awaken`, `galaxy_aura_loop` (seamless) | Ấn ký **Mitsudomoe 3 dấu phẩy rỗng thuần** (không vòng ngoài, không đĩa đặc) + vòng halo đất. |
| `vfx_raikou_galaxy_beam` | 128×128 | `beam_cut` | Hành lang vết nứt 4 mặt hình ngôi sao dài 18 block + tia X tại chuôi kiếm. |
| `vfx_raikou_sky_rift` | 256×256 | `rift_diag_down`, `rift_sky_giant` | Vết nứt không gian xé dài trên trời (KHÔNG con mắt!) + ấn Mitsudomoe xoay tại miệng khe nứt. |
| `vfx_raikou_divine_arm` | 256×256 | `arm_raijin_down_slam`, `arm_ult_galaxy_cleave` | Cánh tay thần lực + 2 còng vàng Nhật **cầm chính thanh Colossal RaiKou Galaxy Odachi điêu khắc** (Kashira, Tsuka, Tsuba sừng vàng-tím, lưỡi cong 3 đốt + Kissaki). |

---

## Bảng đồng hồ chiến đấu 20 TPS (Single Combat Clock — 8 kỹ năng)

| Thao tác | Thế (Stance) | Kỹ năng | Telegraph | Layered Release / Impact | Cooldown |
|---|---|---|---:|---|---:|
| **LMB** | `BASE` | **Raikou Slash** (3-hit combo) | t0–t1 | `crescent_slash` (`slash_right`/`left`) + t2 `spark_cross_x` / Hit3 `wave_projectile` | 0.40s |
| **LMB** | `GALAXY` | **Galaxy Slash** (18-block beam) | t0–t2 | t3 `galaxy_beam{beam_cut}` + `mxRaytrace` | 0.75s |
| **RMB** | `BASE` / `GALAXY` | **Galaxy Dash** (+ `mxChainMissile`) | t0–t2 | t3 `galaxy_dash{dash_pierce / dash_galaxy_burst}` | 4.0s / 3.5s |
| **Hold Shift (1s)** | Cả hai | **Voltaic Onslaught** | t0–t23 | `voltaic_orb{voltaic_charge}` + 2× `sky_bolt_strike` → t24 `slash_vert` + `spark_cross_x` → t30 `slash_horiz_wide` | 7.0s |
| **2x Shift** | Cả hai | **Abyssal Spike Stab** | t0–t15 | `void_rift_ground{void_rift_open}` + kéo quái → t16 `abyssal_impale{impale_stab}` trên **mỗi thực thể** | 8.5s |
| **Shift + RMB** | Đảo thế | **Celestial Stance Alteration** | t0–t5 | `stance_emblem{emblem_awaken}` → `galaxy_aura_loop` | 1.5s |
| **Shift + LMB** | `BASE` | **Tenkai Shinzen Raijin Down** | t0–t29 | `sky_rift{rift_diag_down}` + `divine_arm{arm_raijin_down_slam}` → t30 `ground_cracks_burst` + raytrace | 14.0s |
| **Shift + LMB** | `GALAXY` | **Tenkai Shinzen Raijin** (Ult) | t0–t47 | `sky_rift{rift_sky_giant}` + `divine_arm{arm_ult_galaxy_cleave}` → t48 `ult_sweep_giant` + `ground_cracks_burst` + chain | 22.0s |

Biến thể **Reduced Effects** (`RaikouOdachi_ReducedVfx`): giữ nguyên hitbox, damage và mốc tick, cắt bớt mesh VFX phụ/loop để tối ưu FPS trên server đông người.

---

## Cài đặt & Gỡ bỏ

1. Build và copy `MythicExpansion-3.4.0-mc.26.x.jar` vào `plugins/`.
2. Copy config:
   - `packs/raikou/MythicExpansion/weapons/raikou.yml` → `plugins/MythicExpansion/weapons/`
   - `packs/raikou/MythicExpansion/cinematics/raikou_cinematics.yml` → `plugins/MythicExpansion/cinematics/`
   - `packs/raikou/MythicMobs/{Items,Skills,Mobs}/*.yml` → `plugins/MythicMobs/{Items,Skills,Mobs}/`
   - `packs/raikou/BetterModel/models/*.bbmodel` → `plugins/BetterModel/models/`
3. Chọn **1 trong 2** gói asset (không cài đè nhau):
   - **Vanilla:** dùng `packs/raikou/dist/raikou-resourcepack.zip` (`pack.mcmeta` nằm ngay gốc ZIP).
   - **ItemsAdder 4.x:** giải nén `packs/raikou/dist/raikou-itemsadder.zip` vào `plugins/ItemsAdder/` và chạy `/iazip`.
4. Reload & test:
   ```text
   /bm reload
   /mx reload
   /mm reload
   /mx weapon give RaikouOdachi
   /mx weapon give RaikouOdachi_NoCool
   /mx weapon give RaikouOdachi_ReducedVfx
   /mm m spawn RaikouShogun
   ```
5. Gỡ bỏ: xóa `raikou.yml`, `raikou_cinematics.yml`, `Raikou*.yml`, `vfx_raikou_*.bbmodel` và `contents/raikou/` (hoặc gỡ resourcepack).

---

## Giới hạn kiểm chứng
- **Đã xác nhận tĩnh & headless**: `bbmodel_studio.py validate`, `bbmodel-mcp` (`bbmodel_validate`, `bbmodel_validate_animations`, Lavapipe Vulkan `bbmodel_render`), `validate-pack`, JUnit `RaikouPackContractTest` / `PackContractTest`, và header `OggS` cho 14 file âm thanh `.ogg` tổng hợp gốc.
- **Chưa kiểm chứng trên Minecraft client thật**: ánh sáng shader Iris/Oculus, cảm nhận FPS/overdraw khi nhiều người chơi cast cùng lúc, góc nhìn thứ nhất thực tế (`firstperson_righthand`) và tương tác `mxCamera` trên server Paper/Folia đang chạy.
