# Story Method cho class Minecraft RPG

Phỏng theo [The Story Method của Kler Builds](https://flare.klerbuilds.com/guides/story-method/). Dùng một hành động đặc trưng để quyết định hình dáng class. Với model tĩnh, dừng sau phần 1 và kiểm tra ảnh ở phần 3.

## 1. Từ hành động đến model Blockbench

Viết ngắn trong brief hiện có, rồi dùng ngay để dựng khối.

> [Class] dùng [bộ phận/vũ khí] để [động tác]. Lực đi từ [nguồn] qua [đường truyền] tới [điểm tác động]. Khi đứng yên vẫn thấy [dấu hiệu nhận diện].

- **Dáng** — Chọn một hình khối chính và một khoảng hở dễ nhận ra. Kiểm ở tư thế cầm thật. Nếu bỏ màu mà hai class trông giống nhau, đổi tỷ lệ, hướng hoặc mặt cắt trước khi thêm họa tiết.
- **Cấu tạo** — Cho thấy bộ phận nào giữ, dẫn hoặc giải phóng lực. Dựng độ dày và khoảng hở bằng khối khi chúng ảnh hưởng đường bao. Vẽ vết mòn, rãnh nhỏ và chuyển sắc bằng cụm pixel. Đặt pivot tại khớp thật nếu bộ phận cần mở.
- **Màu** — Gán vai trò cho từng màu trong palette sẵn có. Tách vật liệu nền, đường dẫn và điểm tập trung bằng độ sáng. Giữ vùng tối cạnh điểm sáng nhất. Nếu cần màu bất ngờ, dành riêng cho đỉnh chiêu. Model tĩnh vẫn phải rõ khi tắt emissive.
- **Cả bộ class** — Lặp lại một nét nhận diện trên trang bị và chiêu thức. Phân biệt từng chiêu bằng hướng lực, phạm vi và nhịp. Giữ điểm nhấn phụ yếu hơn vũ khí chính.

### Ví dụ tạo hình — thương thạch anh tím

Người cầm dồn lực dọc cán rồi đâm xuyên mục tiêu. Hai ngàm kim loại ôm một mũi tinh thể dài, để hở khe chữ V ngay dưới mũi. Nhìn nghiêng, lõi nhô khỏi ngàm để vẫn thấy độ dày. Vẽ rãnh tím chạy từ tay cầm đến chân tinh thể trên nền thép tối. Lặp nét chữ V nhỏ ở giáp tay nếu có. Khi thu icon xuống 16 px, nếu khe bị bít, nới khoảng hở trước khi tăng sáng.

## 2. Khi có animation hoặc VFX

Lấy mốc từ gameplay ở 20 TPS. Với chiêu ngắn, ưu tiên báo hiệu → dồn lực → ra đòn, sau đó hồi theo clip. Với ultimate dài, có thể mở rộng thành khởi động → môi trường phản ứng → hình thành vật thể → nén và giữ → tăng áp → giải phóng → hồi. Chỉ giữ yên trên phần đang diễn, trong thời gian gameplay cho phép. Không tự khóa camera hay thay đổi tốc độ server.

Ví dụ minh họa cho một cú đâm cận chiến giả định, không thay thông số pack đang dùng.

| Tick | Hình và chuyển động | Kiểm tra gameplay |
|---|---|---|
| 0–3 | Rút thương, lộ khe V và hướng mũi | Người đối diện đọc được đường đâm |
| 4–7 | Rãnh tím sáng dần từ tay tới ngàm, giữ tư thế ở tick 7 | Chưa phát tín hiệu trúng |
| 8–9 | Phóng mũi về trước, vệt mảnh bám theo đầu thương | Release ở tick 8, âm vung có cả khi hụt |
| 10 | Nếu trúng, lóe tím trắng tại tiếp điểm, mảnh tách theo chữ V | Chỉ phát hiệu ứng trúng khi xác nhận va chạm |
| 11–16 | Thu thương, ánh sáng rút về rãnh ban đầu | Hết vệt, về tư thế sẵn sàng |

Với đạn bay, gắn đỉnh va chạm vào sự kiện trúng thực tế. Khi hụt hoặc bị hủy, dọn vệt và trả trạng thái. Không tạo mảnh vỡ tại mục tiêu giả. Nếu item tĩnh không hỗ trợ đổi texture, giữ nguyên atlas và chỉ diễn phần động bằng rig hoặc VFX được hỗ trợ.

## 3. Xem và sửa

- **Ảnh** — So clay trước, cạnh và 3/4 ở cự ly chơi. Kiểm điểm cầm, khe hở và đường bao khi bỏ hiệu ứng. Với item, xem thêm icon 16 và 32 px.
- **Clip** — Xem tốc độ 1×, tắt tiếng, từ phía người dùng chiêu và người đối diện. Có đọc được hướng trước khi trúng và phân biệt trúng với hụt không? Sau đó mới dừng hình để tìm tick lỗi. Nếu chỉ có ảnh, ghi rõ chưa kiểm nhịp phát.
- **Một vòng sửa** — Nêu phần giữ nguyên, chỉ ra một lỗi bằng góc nhìn hoặc tick và ảnh, sửa rồi so lại cùng điều kiện. Ví dụ “Giữ mũi thương và màu thép. Ở tick 8 nhìn từ trước, vệt che mất khe V. Thu bề ngang vệt về trong hai ngàm.”
