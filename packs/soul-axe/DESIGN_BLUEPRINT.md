# Soul Axe — Design Blueprint v3 (Grounded in Real 720p 60fps MP4 + 7 Gallery Stills)

> **Stack mục tiêu (Zero-Premium):** Paper / Folia `1.21.4–26.x` + MythicMobs Free + MythicExpansion `v3.3.1-mc.26.x` + BetterModel (MIT) + Vanilla `item_model` **hoặc** ItemsAdder `4.x`.  
> **Nguồn tham chiếu:** Video showcase thực `67.71s / 1280×720 / 60fps` (`VIDEO_ANALYSIS.md`) + 7 ảnh gallery công khai MCModels #17713.

---

## 1. Story Method — Bản sắc 1 giây (v3)

> **Soul Reaper** dùng **đại rìu linh hồn hai lưỡi mảnh bất đối xứng** để **xé và dập vỡ sinh lực kẻ địch**. Lực dồn từ **tinh thể lõi hình thoi đóng khung vuông xanh ngọc**, nối qua **viên ngọc cổ cán** và **hai cặp xích pixel tối** sang hai lưỡi bán nguyệt đen–bạc hà phát sáng, giải phóng thành **lưỡi liềm mở `~168°` mượt thư pháp**, **rừng gai năng lượng hai pha** và **rồng linh hồn đốt rời cel-shaded** giáng thế.

---

## 2. Bảng màu (Spectral Emerald-Mint vs Pitch-Black Ink)

| Vai trò | Tên | Mã Hex | RGB | Emissive |
|---|---|---|---|---|
| Viền mực comic / Lõi bóng | Pitch-Black Ink | `#050908` | `(5, 9, 8)` | Không (`0`) |
| Nét mực đậm / Thân rìu | Deep Ink Charcoal | `#0A1411` | `(10, 20, 17)` | Không (`0`) |
| Bóng năng lượng sâu | Deep Forest Emerald | `#0C3828` | `(12, 56, 40)` | Không (`0`) |
| Năng lượng trung tính | Dark Emerald Teal | `#106C4E` | `(16, 108, 78)` | Nhẹ |
| Năng lượng chủ đạo | Spectral Emerald | `#1AE5A0` | `(26, 229, 160)` | Có (`13`) |
| Mép lưỡi / Sóng rực | Mint-Emerald Glow | `#42F5C4` | `(66, 245, 196)` | Có (`14`) |
| Rìa sáng cao | Pale Mint Aqua | `#94FFE8` | `(148, 255, 232)` | Có (`14–15`) |
| Tâm sáng / Tia kim | Mint Specular | `#DAFFF6` | `(218, 255, 246)` | Có (`15`, ≤ 15% diện tích) |

---

## 3. Hợp đồng đồng hồ chiến đấu 20 TPS (Single Combat Clock — v3)

| STT | Kỹ năng | Thao tác | CD | `telegraph` | `release` | `hit_tick` | `hitstop` | `recovery` | VFX Model & Clip |
|---|---|---|---|---:|---:|---:|---:|---:|---|
| 01 | **Soul Resonance** | Passive (bị đánh) / `HOLD_SHIFT` (12t) | 0.8s / 2.0s proc | 0t | 0t | 2t | 1t | 16t | `soul_axe_vfx_resonance` (`orbit_idle` 20t loop / `shockwave_burst` 16t) |
| 02 | **Reaper Cleave** | `LMB` (combo 3 nhịp) | 0.45s | 0t | 1t | 2t / 2t / 4t | 1t / 1t / 2t | 10t / 10t / 12t | `soul_axe_vfx_slash` (`cleave_wide_r`, `cleave_wide_l`, `cleave_overhead`) + `fissure_slam` |
| 03 | **Grave Leap** | `RMB` | 5.0s | 0t | 1t → 7t | 10t, 16t | 2t | 20t | `soul_axe_vfx_slash` (`cleave_overhead`, `cleave_followup_wide`) + `fissure_slam` |
| 04 | **Soul Crusher** | `2x Shift` | 7.0s | 0t | 1t → 7t | 10t, 15t, 20t | 2t | 24t | `soul_axe_vfx_crusher` (`spike_eruption` 24t — 2 pha: vương miện xòe + rừng gai đứng) |
| 05 | **Wraith Rush** | `Shift + LMB` | 6.0s | 0t | 1t | 1t, 4t, 7t, 10t | 1t | 16t | `soul_axe_vfx_wraith` (`rush_spike_wake` 16t) + `soul_axe_vfx_slash` |
| 06 | **Dragon's Requiem** | `Shift + RMB` (Ult) | 20.0s | 0t | 6t | 18t | 3t | 40t | `soul_axe_vfx_dragon` (`dragon_dive` 40t — rồng đốt rời + 2 vòng trụ kép) + `requiem_crater` (36t) |
