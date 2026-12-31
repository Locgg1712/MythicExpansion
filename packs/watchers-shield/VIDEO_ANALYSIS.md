# Phân tích Video & Tài liệu Tham khảo — The Watcher's Shield

*Nguồn tham khảo: [MCModels #14340 (PixelBarrel)](https://mcmodels.net/products/14340/outer-gods-classes-the-watchers-shield), [YouTube `eck-wFh6TfY`](https://youtu.be/eck-wFh6TfY), video MP4 gốc từ Google Drive (`101.66s`, `854×480`, `24fps`, `4.29 MB`) và tài liệu Google Docs đi kèm.*

> **Ghi chú trung thực:** YouTube player bị chặn bởi bước xác minh bot nên mình **không** vượt cổng; toàn bộ khung hình được trích xuất trực tiếp từ file MP4 gốc trên Google Drive (`contact_strip_1..3.png`) và đối chiếu với 3 ảnh gallery MCModels + 9 hình minh họa trong Google Docs.

## 1. Bản sắc & Cơ chế cốt lõi (Story Method)
- **Tựa đề:** *The Unblinking Warden of Yog-Sothoth* — Outer Gods Series.
- **Vai trò:** Khống chế diện rộng (Crowd Control) / Chặn vùng (Area Denial) / Đỡ đòn phản công.
- **Câu đọc nhanh 1 giây:** *"Găng tay thép-tím có Con Mắt rực cam và 2 sừng vàng điều khiển 4 khiên tháp bay lơ lửng; gom quái vào hố đen quang phổ, bắn laser trắng-cam xuyên phá hoặc bẻ ngang 4 khiên thành cặp vuốt băng xanh đâm nón."*
- **Tài nguyên độc quyền:** **4 Khiên Tháp (`ws_s1_out..ws_s4_out`)** — ném khiên làm giảm lượng khiên đang bảo vệ quanh người; khi mỗi khiên bay về sẽ kích hoạt nội tại `Resonance` hồi máu nhẹ.

## 2. Timeline thực tế quan sát từ MP4 (`00:00 – 01:41`)

| Mốc thời gian | Phân đoạn | Quan sát hình ảnh & nhịp VFX trực tiếp |
|---|---|---|
| `00:00 – 00:08` | Intro | Đền Deep Dark / sculk, logo `THE OUTER GODS SERIES — WATCHER'S SHIELD`. |
| `00:10 – 00:16` | Showcase găng tay | **Eldritch Gauntlet** xoay 360° giữa 6 icon kỹ năng: cổ tay thép xám rãnh dọc, giáp ngón tay tím-xanh đen xếp vảy, hốc mắt kim cương phát sáng vàng-cam-đỏ có đồng tử khe dọc, **2 sừng cong nhọn khảm đầu vàng đồng**. |
| `00:18 – 00:24` | Đội hình chờ & cận cảnh | 4 khiên tháp cao ~1.7–1.8 block xếp vòng cung phía sau & hai bên hông, mỗi khiên có sừng đôi đỉnh đầu, Con Mắt cam có khe đen dọc, mặt dưới khắc **vòng tròn đồng tâm cắt chữ thập (astrolabe)** và 2 mảng cánh bên có bản lề. |
| `00:26 – 00:30` | **Perihelion [LMB]** | Tay vung ném 1 khiên tạo dải vệt trắng-xanh lam sắc, va chạm nổ chùm sóng hình nón trắng-lam hướng ngược lên; HUD hiển thị 4 vạch xanh lam dưới crosshair giảm dần theo số khiên đã phóng. |
| `00:32 – 00:38` | **Eldritch Ward [RMB]** | Các khiên còn lại thu hẹp quỹ đạo xoay sát người chơi, kèm dải cung lưỡi liềm xanh lơ → xanh dương đậm quét vòng ngoài; tắt chiêu bùng nổ sóng xung kích xanh dương. |
| `00:42 – 00:54` | **Singularity [Shift+LMB]** | **Vòng đa giác quang phổ phẳng** (viền ngoài cam vàng → hồng tím → xanh lam → tím thẫm) + đĩa xoáy tâm đen-tím-hồng; **4 khiên cắm đứng quanh chu vi** phóng tia hồ quang cam/tím kéo quái về tâm mỗi giây. |
| `01:00 – 01:14` | **Awakening [Shift+RMB]** | Ngôi sao 4 cánh trắng-đen mở vết nứt → **Con Mắt khổng lồ viền xanh ngọc (`#14B8A6`)** rực vàng-cam có đồng tử đỏ dọc & **4 chân khiên cơ khí** lơ lửng trên đĩa xoáy tím đen + chong chóng đỏ-vàng 4 cánh + dải lụa xanh-cam + sét cam + chòm sao trắng; dội mưa nổ *Perihelion* mỗi giây. |
| `01:16 – 01:20` | **Gaze of the Lurker [Shift→Shift]** | Tụ cầu năng lượng ngắn rồi phóng **chùm tia laser hộp nằm ngang siêu dài** lõi trắng chói bọc vỏ cam rực, xuyên thẳng nhiều mục tiêu và hắt sáng vàng xuống mặt đất. |
| `01:24 – 01:32` | **Rift Ripper [Hold Shift]** | 4 khiên **xoay ngang 90°**, bung mở 2 cánh bên thành vuốt cơ khí, bùng **mũi dao năng lượng xanh băng-trắng**, mỗi nhịp LMB đâm tới phóng vệt quét bản rộng xanh ngọc bán trong suốt. |
| `01:36 – 01:41` | Outro | Cảnh đền Deep Dark tĩnh kết thúc. |

## 3. Chuyển đổi sang Stack Zero-Premium của Repo
Bản thương mại dùng `ModelEngine 4.0.8` + `MythicMobs Premium 5.9.0` + `MMOCore/MMOItems/MythicCrucible`. Bản dựng lại này chạy **100% Zero-Premium**:
- **Paper `26.3-278`**, **MythicMobs Free `5.14.0`**, **BetterModel `3.10.0` (MIT)**, **MythicExpansion `3.3.1`**, Vanilla `item_model` + `ItemsAdder 4.x`.
- Không dùng biến thể thương mại hay asset sao chép; mọi model `.bbmodel`, texture `.png`/`_e.png`, và 35 file `.ogg` đều được dựng procedural nguyên bản.
