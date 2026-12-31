# Soul Axe — Phân tích Video Gốc (720p 60fps)

> **File nguồn:** `YTSave.to_YouTube_Media_D37NFkE-UAU_Minecraft-Anime-RPG-Class-Pack-02-SOUL-AXE_002_720p.mp4` (`1280×720`, `60 fps`, `67.71s`, `4059 frames`, từ Google Drive `1cqYs0jCPq1lcXzJI3u9WKgUrqUnifbhU`).  
> **Quy chuẩn phân tích:** `video_gameplay.md` (nhánh `feat/shadowmancer-classpack-example`, commit `a9da7f3`) + `mc-combat-vfx-art-direction`.  
> **Sai số mốc thời gian:** Đọc trên khung mẫu 1 fps (sai số ước lượng ±10 tick ở các pha nhanh); mọi thiết kế & thông số YAML là bản tái hiện **100% nguyên bản** trên stack Zero-Premium (`MythicMobs Free + MythicExpansion + BetterModel`).

---

## 1. Vũ khí Soul Axe (`00:00–00:08`, `00:59–01:07`)

- **Hình khối & tỷ lệ:** Đại rìu chiến hai lưỡi dáng mảnh, bất đối xứng rõ rệt:
  - Lưỡi phải/dưới rộng hơn, ngạnh trên vuốt cao, râu dưới móc về phía cán.
  - Lưỡi trái/trên hẹp và gọn hơn, tạo dáng linh hoạt kiểu Anime RPG.
  - Mặt lưỡi obsidian đen mực có khấc/ô pixel xanh ngọc ăn vào trong; mép cắt ngoài là dải cong trắng–bạc hà phát sáng liên tục.
- **Chi tiết nhận diện bắt buộc:**
  - Lõi trung tâm là **tinh thể hình thoi đóng khung vuông xanh ngọc** + **1 tinh thể thoi nhỏ đồng bộ ngay dưới cổ cán**.
  - **2 cặp sợi xích pixel tối** kéo chéo từ mặt trong cánh lưỡi xuống cổ cán.
  - **4 hạt vuông rỗng viền xanh ngọc** bay lơ lửng quanh lưỡi và cổ.
  - Cán mảnh tối có **đường chỉ xanh ngọc phát sáng chạy dọc giữa**, các vòng đai tối, và chuôi gắn tinh thể hình thoi đồng bộ.
- **Bảng màu quan sát:** Spectral Emerald-Mint (`#1AE5A0`, `#42F5C4`, `#8CFFE4`, `#D4FFF5`) đối lập gắt với Pitch-Black Ink (`#050908`, `#0A1411`) và Deep Forest Emerald (`#0C3326`).

---

## 2. Bảng đối chiếu từng kỹ năng theo mốc thời gian video

| STT | Kỹ năng & Thao tác | Mốc video | Quan sát trực tiếp trong video | Thiết kế v3 & Điểm cần test thực trong game |
|---|---|---|---|---|
| 01 | **Soul Resonance** (`Passive – When Hit`) | `00:08–00:16` | `00:12`: **5 mảnh tinh thể thoi nằm ngang tỏa cánh sao** quanh chân báo stack khi bị đánh. `00:09`, `00:15`: Đủ stack kích nổ **vòng trụ thấp trong suốt cực rộng** (`r≈5.5m`) viền sáng sắc + **10 tia hình thoi/sao phát sáng tỏa hướng tâm trên sàn** + lửa linh hồn bay lên. Dummy `-8` dmg + Slow; người chơi nhận Resistance + Speed. | `orbit_idle` (20t loop): 5 mảnh thoi nằm ngang + rune seal. `shockwave_burst` (16t): tường trụ thấp 8 cạnh + đĩa sàn 10 tia sao + rising wisps. Test: đánh liên tục 5 lần xem stack, buff và cooldown nội bộ `40t`. |
| 02 | **Reaper Cleave** (`Left Click`) | `00:17–00:24` | Combo 3 nhịp: 2 nhát chém ngang/chéo (`3`, `3` dmg) + 1 cú **bổ dọc kết liễu** (`45` dmg ở `00:20`, `00:24`). Ở `00:21`: vệt chém là **lưỡi liềm MỞ ~168° siêu mượt** (KHÔNG vòng kín donut, KHÔNG ghép đoạn gấp khúc), vuốt đuôi kim mảnh, lõi nét mực đen thư pháp bọc xanh ngọc + **3–4 tia tốc độ thẳng mảnh** xẹt tiếp tuyến. | `cleave_wide_r` (10t), `cleave_wide_l` (10t), `cleave_overhead` (12t, 2t hitstop). Test: đánh thường 3 nhịp liên tiếp, kiểm reset combo và phân tách âm Whiff/Hit Confirm. |
| 03 | **Grave Leap** (`Right Click`) | `00:25–00:30` | `00:25`, `00:28`: Nhảy tới bổ rìu dọc tạo **vết chém dọc cong mượt đen–ngọc** vồng qua đầu. `00:26`: Chạm đất bung **vết nứt xanh ngọc** + **vòng gió xoáy mỏng xanh rêu–đen**. `00:29`: Chém bồi thêm **1 nhát ngang siêu rộng cực mỏng** kèm **tia cắt neon xanh ngọc thẳng tắp dưới sàn** (`10` dmg × 2). | `cleave_overhead` + `fissure_slam` → 6t sau bồi `cleave_followup_wide` (12t). Test: khoảng cách nhảy, va chạm 2 nhịp và hủy khi chạm trần/đổi vũ khí. |
| 04 | **Soul Crusher** (`Shift x2`) | `00:31–00:37` | **2 pha cực rõ:** Pha 1 (`00:31–00:33`): nhảy cao đập xuống nổ **cụm gai vương miện xòe chéo** + **vòng sóng đa giác góc cạnh** sát đất. Pha 2 (`00:35–00:36`): **rừng ~10 mũi gai hình chóp siêu cao đâm thẳng đứng lên trời** (thân xanh–đen đậm, sống sáng xanh ngọc) + bụi đen và lửa linh hồn. Gây sát thương **3 lần**. | `spike_eruption` (24t / 1.20s): pha 1 gai vương miện xòe chéo + vòng đa giác (`0–0.45s`), pha 2 rừng 10 gai chóp thẳng đứng (`0.35–1.20s`). 3 nhịp dmg (`0/5/10t`). Test: kiểm i-frame vanilla có nuốt dmg nhịp 2/3 không. |
| 05 | **Wraith Rush** (`Shift + Left Click`) | `00:38–00:45` | `00:39`, `00:41`, `00:44`: Lướt thẳng cực nhanh tung **4 cú chém lớn liên hoàn**. Dọc đường lướt trồi lên **dải gai/vây năng lượng dựng đứng xanh ngọc viền đen** + **nhiều tia xé gió trắng–xanh mảnh dài như kim (`streak lines`)** bắn chéo + bụi/mảnh vỡ văng hai bên. | `rush_spike_wake` (16t): dải gai dựng đứng trồi Wave Cascade dọc `-Z` + nhiều tia xé gió kim mảnh trắng–xanh + mảnh vỡ bên hông, phối 4 nhịp `cleave_wide_r/l/followup_wide`. Test: lướt sát tường/bậc thang và dọn VFX khi chết. |
| 06 | **Dragon's Requiem** (`Shift + Right Click`) | `00:46–00:53` | `00:46`, `00:50–00:51`: Nhảy vọt lên trời cùng **con rồng linh hồn 3D góc cạnh cel-shaded** (xanh ngọc rực viền mực đen comic dày, **thân & đuôi chia đốt rời**) lao xuống kèm **vệt quỹ đạo cong dài**. `00:47`: Chạm đất nổ **cột xoáy thẳng đứng ở tâm** + **2 tầng vòng sóng xung kích trụ kép** (1 vòng lớn sát đất có gai xòe, 1 vòng nhỏ hơn lơ lửng tầm ngực xoay ngược chiều). `00:48`, `00:52`: **mạng vết nứt khổng lồ** + tia neon + vòng khói mỏng mở rộng. | `dragon_dive` (40t): rồng đốt rời cel-shaded viền mực đen + dải vệt bay cong → `hit_tick=18` (`0.90s`) nổ cột xoáy tâm + 2 tầng vòng trụ xung kích kép + cụm gai tinh thể comic-ink + `requiem_crater` (36t). Test: chiều cao nhảy, đáy thân rồng không lún sàn, bán kính `9.5m`. |

---

## 3. Hợp đồng kiểm thử thực tế (`video_gameplay.md` — Template)

```text
ID: SoulAxe / SoulAxe_NoCool | Base: NETHERITE_AXE | ItemModel: soul_axe:soul_axe
Triggers: HOLD_SHIFT (12t) | LMB | RMB | DOUBLE_SHIFT | SHIFT_LMB | SHIFT_RMB
Tick clock: 20 TPS (1t = 0.05s) | All VFX keyframes quantized to 0.05s
Element: SOUL (and VOID finisher on Dragon's Requiem)
Audio: 4-layer OGG Vorbis (windup, slash/whiff, impact hit-confirm, shatter tail)
Pending live verification: Paper 1.21.4+/26.x real server + Minecraft client FOV/shader/TPS test
```
