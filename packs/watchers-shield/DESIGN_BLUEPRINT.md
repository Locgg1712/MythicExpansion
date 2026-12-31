# Design Blueprint — The Watcher's Shield (Zero-Premium)

## 1. Bảng màu chuẩn (Hex Palette)
- **Armor Steel (Thép lạnh cổ đại):** `#181D28` (ink) → `#2B3242` → `#4C5870` → `#8B9BB8` (highlight)
- **Void Indigo (Tím hư không):** `#0D0716` → `#160E24` → `#3A1F5D` → `#7C3AED` → `#C084FC`
- **Eldritch Eye (Con Mắt hỏa-vàng):** `#4A0D10` → `#B81D24` → `#FF7A00` → `#FFD166` → `#FFF59D`
- **Rift Cyan (Năng lượng khe nứt / Ward / Perihelion):** `#0E3A7E` → `#1D63FF` → `#4CE8FF` → `#C8FAFF` → `#FFFFFF`
- **All-in-One Teal (Khung Con Mắt Ultimate):** `#0F4C4C` → `#0D9488` → `#14B8A6` → `#5EEAD4`
- **Nguyên tắc tương phản 2 nền:** Toàn bộ vũ khí & 6 VFX đều giữ **viền mực tối (`#090A10`)** quanh mép silhouette để không bị chìm trên nền tuyết sáng (`rgb 220,234,232`), đồng thời giữ phần lõi `_e.png` rực sáng trên nền tối ban đêm.

## 2. Danh sách Model 3D & Budget
| File | Format / Tier | Mục tiêu | Bones / Cubes |
|---|---|---|---|
| `eldritch_gauntlet.bbmodel` | `java_block` / `weapon_hd` | Form `WARDEN` (256×256, `4 px/u`) | `<= 8` groups / `~36` cubes |
| `eldritch_gauntlet_rift.bbmodel` | `java_block` / `weapon_hd` | Form `RIFT` (tĩnh mạch băng xanh) | `<= 8` groups / `~40` cubes |
| `ws_vfx_shields.bbmodel` | `free` / `vfx` BetterModel | 4 khiên tháp bay, xoay Ward, biến hình Rift | `18` bones (`<= 24`) |
| `ws_vfx_perihelion.bbmodel` | `free` / `vfx` BetterModel | Ném 1 khiên + chóp nổ nón trắng-lam | `8` bones |
| `ws_vfx_ward.bbmodel` | `free` / `vfx` BetterModel | Vòng cung chém xanh + sóng xả áp | `10` bones |
| `ws_vfx_singularity.bbmodel` | `free` / `vfx` BetterModel | Vòng quang phổ 12 cạnh + xoáy + 4 khiên + sét | `14` bones |
| `ws_vfx_lurker_beam.bbmodel` | `free` / `vfx` BetterModel | Tụ cầu mắt + chùm laser trắng-cam `~15 blk` | `8` bones |
| `ws_vfx_awakening.bbmodel` | `free` / `vfx` BetterModel | Ngôi sao 4 cánh + Mắt teal khổng lồ 4 chân + xoáy | `20` bones |

## 3. Bảng Tick 20 TPS & Trigger (7 kỹ năng)
| Kỹ năng | Trigger | Cooldown | Telegraph | Release / Hit Ticks | Recovery | Sát thương / Hiệu ứng |
|---|---|---:|---:|---|---:|---|
| **Resonance** | Passive (khi khiên về) | — | — | `onEndSkill` (`t+35` hoặc `t+70`) | — | Hồi **`2.5 HP`** (`mxHeal`) + xung sáng xanh |
| **Perihelion** | `LMB` (`WARDEN`) | `0.5s` | `0t` | `t+4` impact cone (`r=3.2`, `fwd=6`) | `t+12` | Tiêu 1 slot khiên (`1..4`); **`12.0 VOID`** `ignoreArmor` |
| **Eldritch Ward** | `RMB` | `8.0s` | `0t` | Duy trì `50t` (`Resistance II`), xả tại `onEnd` / bấm lại | `t+14` | Mỗi đòn nhận vào +1 `ws_ward_charge` (max 5); xả `r=5.5` **`14.0 + 4.0×stack` VOID** |
| **Singularity** | `Shift + LMB` | `10.0s` | `0t` | `mxPin` (`fwd=5, r=6.5`), xung `t+0/20/40/60` | `t+80` | Tiêu 2 slot khiên; kéo vào tâm + Slowness II + **`10.0 VOID`** ×4 nhịp |
| **Gaze of the Lurker** | `Double Shift` | `9.0s` | `8t` tụ cầu | `t+8` piercing `mxRaytrace` (`range=20, width=1.5`) | `t+28` | **`36.0 VOID`** xuyên tối đa 12 mục tiêu thẳng hàng |
| **Rift Ripper** | `Hold Shift` → `LMB` | `0.8s` / `0.55s` | `0t` | Đổi form `WARDEN↔RIFT`; `LMB` chém nón `r=5.5, fwd=3.5` | `t+10` | **`16.0 VOID`** `ignoreArmor` + biến hình 4 khiên ngang |
| **Awakening** | `Shift + RMB` | `20.0s` | `8t` mở vết nứt | `mxPin` (`fwd=6, r=10.0`), kéo+Slowness III `t+8`, mưa nổ `t+20/40/60` | `t+75` | **`22.0 VOID`** `ignoreArmor` ×3 đợt oanh kích + dọn sạch tracker |

## 4. Âm thanh 4 lớp (`35` file `.ogg`)
7 kỹ năng (`resonance`, `perihelion`, `ward`, `singularity`, `lurker`, `rift`, `awakening`) × 5 file (`windup`, `slash`, `impact`, `shatter`, `full`) trong `assets/watchers_shield/sounds/skills/`.
