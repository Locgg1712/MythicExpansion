# Design Blueprint: Neo Prism Shuriken (Story Method & 20 TPS Clock)

## 1. Story Method (Một câu khóa tạo hình)
> **Neo Prism Assassin** dùng **phi tiêu 4 cánh lăng trụ năng lượng** để **cắt, kéo gom và làm sụp đổ lưới không gian mạng**. Lực đi từ **lõi biểu tượng hồng trong khung kim loại tối** qua **gốc tinh thể cyan và sống giữa tím** tới **4 mũi chém neon hồng–trắng**. Khi đứng yên vẫn thấy **hình sao 4 cánh đối xứng rỗng khe giữa và hai vệ tinh quỹ đạo quay ngược nhau**.

## 2. Bảng màu Cyber-Neon khóa cứng
| Vai trò | Tên | Mã Hex | Emissive (`_e.png` / `light_emission`) | Giới hạn diện tích |
|---|---|---|---|---|
| Vật liệu nền (không sáng) | Dark Gunmetal / Obsidian | `#1E1F29` – `#2D2F40` | `0` (trong suốt trên `_e.png`) | Lõi & ngàm giữ khối |
| Dẫn lực / HUD / Vòng ngoài | Electric Cyan / Aqua | `#00F0FF` – `#25D8FF` | `15` | Viền ray, gốc cánh, sóng khiên |
| Chuyển sắc / Thân VFX | Cyber Violet / Electric Blue | `#5A4BFF` – `#9B2BFF` | `12–15` (bán trong suốt `65–80%` ở VFX) | Thân cánh, ruy-băng, đĩa giữa |
| Điểm nhấn sát thương | Hot Neon Magenta / Pink | `#FF1EE5` – `#FF45B5` | `15` | Mũi cánh, X-Slash, laser, gai glitch |
| Lõi đỉnh (chống mù trắng) | Luminous Ice White | `#F4FFFF` | `15` | **≤ 20%** mặt trước — chỉ ở sống & tâm chém |

## 3. Chiến lược chống VFX cứng ("robot") & phân lớp nguyên tố
Mỗi VFX áp dụng đủ **4 lớp**:
1. **Core:** sống trắng/hồng hẹp (`1–2 px`) để không bết sáng khi qua shader bloom.
2. **Shell / Corona:** vỏ cyan/violet bão hòa hơn để giữ rõ silhouette cả ban ngày/tuyết.
3. **Wake / Trail:** ruy-băng cong hoặc 2–4 mảnh sao trễ pha theo quán tính.
4. **Surface Aftermath:** vòng nứt/sét phẳng bám mặt đất (`Y = 0.02–0.06`, lệch lớp chống Z-fighting).

Kỹ thuật chuyển động bắt buộc:
- **Wave Cascade:** các gai tinh thể (`nps_vfx_collapse_domain`, `nps_vfx_glitch_spikes`), mảnh sao (`nps_vfx_x_slash`), và luồng xoáy (`nps_vfx_vortex_cross`) bung lệch pha `1–3 tick` (`0.05–0.15s`).
- **Progressive Peel / Unfold:** 4 ray chữ thập, 3 tầng vòng tròn domain, hoa sen tụ lực và đôi cánh plasma bung/thu mượt trong `4–10 tick` bằng đường cong `catmullrom` / `bezier` (tuyệt đối không để `100% linear`).
- **Seamless Loop (`N-1 → 0`):** `spin_throw`, `tether_loop`, `wings_glide`, `orbiter_spin` đều dùng số vòng quay nguyên (`360°`, `720°`) và khớp vị trí/góc đầu–cuối.
- **Tất cả keyframe** nằm chính xác trên lưới **20 TPS (`0.05s`)**.

## 4. Hợp đồng đồng hồ chiến đấu 20 TPS (Single Combat Clock)

| # | Kỹ năng | Trigger | Cooldown | `telegraph_start` | `release` | `hit_tick` | `hitstop` | `recovery_end` | VFX Model (`anim`) |
|---:|---|---|---:|---:|---:|---:|---:|---:|---|
| 1 | **Cyber Ricochet** | `LEFT_CLICK` | `0.55s` | `t0` | `t0` | Va chạm `mxBullet` + 3 bounce (`+4t/hop`) | `1t` | `t18` | `nps_vfx_shuriken_proj` (`spin_throw`), `nps_vfx_x_slash` (`x_slash_pop`) |
| 2 | **Cyber Tether** | `RIGHT_CLICK` | `6.0s` | `t0` | `t4` | `t10, t20, t30, t40, t50` (pull+dmg) | `1t` | `t55` | `nps_vfx_lotus_tether` (`tether_loop`) |
| 3 | **Cyber Vortex Cross** | `SHIFT_RIGHT_CLICK` | `9.0s` | `t0` | `t6` | Pull `t6, t12` → Nexus burst `t18` | `2t` | `t30` | `nps_vfx_vortex_cross` (`cross_expand`) |
| 4 | **System Collapse** | `SHIFT_LEFT_CLICK` | `22.0s` | `t0` | `t14` | Laser `t14, t24, t34` → Overload `t46` → Shatter `t68` | `3t` | `t92` | `nps_vfx_collapse_domain` (`collapse_full`), `nps_vfx_shuriken_proj` (`orbit_laser`), `nps_vfx_ground_crack` (`crack_fade`) |
| 5 | **Plasma Updraft** | `DOUBLE_SHIFT` | `8.0s` | `t0` | `t0` | Knockup `t0` → Wings `t4` → Glide `t4..t54` | `1t` | `t68` | `nps_vfx_updraft_vortex` (`updraft_rise`), `nps_vfx_plasma_wings` (`wings_glide`) |
| 6 | **Glitch Counter** | `passive` | `4.0s` *(aura)* | Liên tục | `onDamaged` | Burst tức thì khi trúng đòn | `2t` | `t12` | `nps_vfx_orbiter` (`orbiter_spin`), `nps_vfx_glitch_spikes` (`counter_burst`) |
| 7 | **Binary Barrage** | `HOLD_SHIFT` | `12.0s` | `t0` | `t20` | Giant `t10` → 360° barrage `t20` & `t24` | `2t` | `t34` | `nps_vfx_lotus_tether` (`barrage_charge`), `nps_vfx_shuriken_proj` (`giant_hover`), `nps_vfx_x_slash` (`x_slash_pop`) |

## 5. Kiến trúc âm thanh 4 lớp (22 file `.ogg` Vorbis)
Tất cả file xuất ở `44100 Hz`, mono, chuẩn hóa đỉnh `-1.5 dBFS`, không clip, tách rõ phổ **Telegraph** (quét lên) / **Whiff** (gió-xoay broadband) / **Hit Confirm** (transient đanh + sub-punch) / **Elemental Glitch Tail** (hài âm tinh thể & bit-crush ngắn):
- `ricochet`: `throw`, `impact`, `bounce`
- `tether`: `cast`, `pulse`, `end`
- `vortex`: `telegraph`, `converge`, `impact`
- `collapse`: `open`, `laser`, `overload`, `shatter`
- `updraft`: `launch`, `wings`, `glide`
- `counter`: `hum`, `shatter`
- `barrage`: `charge`, `giant`, `release`, `impact`

## 6. Kiến trúc đóng gói & Ngân sách hiệu năng
- **Weapon (`java_block`):** `neo_prism_shuriken.bbmodel`, `128×128` atlas, ≤ 32 cube, `light_emission: 15` trên cánh neon & lõi phát sáng, `0` trên khung gunmetal.
- **VFX (`free`):** 10 file `.bbmodel` đặt trong `BetterModel/models/` (mỗi file ≤ 20 bone; VFX thường ≤ 60 cube/plane; Ultimate `collapse_domain` ≤ 100 cube/plane).
- **Entity cleanup:** Mọi `mxVfx` và `mxOrbital` đều có `duration` hữu hạn và slot đặt tên (`nps_wings`, `nps_glitch_counter`) để tự dọn khi đổi vũ khí, chết hoặc thoát game.
