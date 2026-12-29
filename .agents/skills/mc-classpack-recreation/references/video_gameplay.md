# Tái hiện chiêu thức từ video trên Paper

Dùng khi dựng chiêu từ clip, sửa theo video test hoặc đánh giá độ lệch. Bắt đầu từ hành vi mà người chơi muốn đạt. Chỉ sửa phần được giao. Nếu chỉ review, ghi bằng chứng, cách tái hiện và đề xuất, giữ nguyên code và pack.

## 1. Lập bảng theo từng lần thi triển

- Ghi tên clip gốc, clip test, mốc thời gian, góc quay, tốc độ phát và phiên bản đã biết. Giữ hai dòng thời gian độc lập. Nếu thiếu clip, dùng các ảnh hoặc mô tả có sẵn và chỉ rõ điều chưa quan sát được. Không suy ra phím bấm, số sát thương hoặc cooldown từ một ảnh.
- Xem toàn đoạn để tìm các chiêu, sau đó xem sát từng mốc chuyển động. Đánh dấu lúc bấm nếu thấy, dấu hiệu đầu tiên, từng lần va chạm, lúc hồi quyền điều khiển và lúc hiệu ứng biến mất. Kiểm tra đoạn cắt, tua chậm và chữ biên tập chèn lên video. Xác nhận HUD nào cần có trong game.
- Chọn cùng mốc t0 ở hai clip, ví dụ frame đầu tay vung lên. Tại tốc độ thật và 20 TPS, tick tương đối ≈ round((thời điểm sự kiện − t0) × 20). Với clip lấy mẫu 5 FPS, mỗi mẫu cách nhau 4 tick. Báo khoảng sai số. Ưu tiên log tick của server khi tụt TPS. Không đồng nhất thời lượng hoạt ảnh với thời gian gây sát thương.

Sao chép bảng cho từng chiêu. Ghi rõ quan sát, giả thuyết và thông số tự chọn. Ví dụ minh họa dùng dữ liệu của dự án Shadowmancer.

| Chiêu | Bằng chứng và mốc | Điều phải kiểm chứng | Phép thử phân biệt |
|---|---|---|---|
| Dark Monarch | Ảnh gốc 00:11 có bóng trên nhiều quái | Chạm quỹ đạo hay phản đòn khi chủ bị đánh? | Cho quái đứng yên ngoài tầm đánh, sau đó thử riêng khi chủ nhận sát thương |
| Dragon Fire Breath | test2 02:43–02:47 có tên chiêu và ít hạt | Góc phun hiển thị có khớp vùng trúng? | Đo HP trái, giữa, phải, ngoài biên và sau tường |
| Shadow Dragon | test2 04:30–04:35 người chơi đứng trên model | Người chơi có ngồi thật và thân có chạm nền? | Kiểm tra passenger, tọa độ đáy thân và góc quay ngoài |

## 2. Viết phép thử trước khi đổi YAML hoặc Java

Với mỗi lần cast, ghi một dòng theo mẫu dưới đây. Điền dấu ? nếu chưa biết. Chọn ngưỡng sai số theo chất lượng nguồn và nhu cầu chơi.

```text
ID / form trước → sau / thao tác / điều kiện / cooldown và nhóm
t0 / tick báo chiêu / tick trúng từng đợt / tick kết thúc / cách hủy
điểm phát / hướng và thời điểm khóa hướng / hình va chạm / tầm / vật cản
mục tiêu được phép / loại trừ / giới hạn / số lần trúng mỗi mục tiêu
model / clip / điểm neo / hạt / âm thanh / HUD / dọn khi kết thúc
kỳ vọng / kết quả trước sửa / sau sửa / ảnh hoặc log / phần chưa xác minh
```

Dựng ca lỗi nhỏ nhất. Kiểm tra bằng test tự động cho toán hình học, phân nhánh trạng thái và cooldown. Với YAML, kiểm tra cả liên kết từ thao tác đến kỹ năng con và đúng mục tiêu. Nếu có thể, chứng minh test bắt được lỗi trên bản trước. Khi tối ưu, giữ nguyên đầu vào, so số hit, tick, vị trí và trạng thái kết thúc. Đo chi phí khi tăng số người, số quái và hiệu ứng trước khi kết luận nhanh hơn.

## 3. Chọn cách triển khai

Đọc file đang được nạp và mã đăng ký mechanic của đúng nhánh. Xác minh phiên bản Paper, MythicMobs, BetterModel và plugin tùy chọn. Ưu tiên dùng mechanic đã có. Chỉ mở rộng Java khi cấu hình chưa thể diễn đạt hành vi. Giữ mặc định của các class cũ. Các tên dưới đây thuộc ví dụ MythicExpansion trên nhánh gameplay.

| Kiểu chiêu | Quyết định triển khai và thử lỗi |
|---|---|
| Quỹ đạo và bản sao | Tách chạm mục tiêu khỏi sự kiện chủ bị đánh. Với mxOrbital có hitAsTrigger=true, kỹ năng con dùng @trigger để bám đúng con vừa chạm. Thử khi tâm ngắm hướng sang con khác. Ghi thời gian nghỉ theo từng mục tiêu, thử đổi đồ và làm mới nội tại. |
| Hất văng | Với mxVelocity mode=AWAY, x là lực ngang, y là lực nâng. Đo hướng từ chủ đến từng quái, thử trùng vị trí. Để AI bật và đặt tốc độ tự đi bằng 0 khi đo lực. NoAI có thể làm sai kết quả. |
| Vùng quạt, đường đạn, vòng kiếm | Chốt điểm phát tại miệng, vũ khí hoặc mặt đất. So mục tiêu ở hai biên, sau lưng, khác độ cao, sát vật cản. Tách số tia hạt khỏi số hit. Với đòn nhiều nhịp, kiểm tra đòn thứ hai khi mục tiêu đang có miễn thương. |
| Triệu hồi và loạt bắn | Đổi hướng giữa các nhịp, di chuyển sau khi bắn và để mục tiêu chết giữa chừng. Kiểm tra đạn phát từ đâu, hướng chốt lúc gọi hay lúc bắn, tác động khi hụt và thu hồi model. |
| Dịch chuyển và đổi dạng | Kiểm tra tái kích hoạt, hết hạn, đổi thế giới, điểm trở về bị chặn. Hẹn giờ cũ chỉ được đóng đúng lần cast đã tạo nó. |
| Cưỡi | So tọa độ thân với nền, thử dốc, trần thấp và tường. Thử giữ Shift xuyên lúc lên, nhấp sàn và không khí, nhả rồi nhấn lại, hết hạn, thoát game. Đối chiếu quyền bay trước và sau. Nêu rõ phần model ngoài hitbox. |
| HUD | Dùng icon của pack được phép sử dụng. Kiểm đúng font, nhãn phím, cooldown từng nhóm, chiêu bị khóa, đổi dạng, đổi tay, GUI Scale và ActionBar dùng chung. Test bằng vũ khí thường, sau đó mới dùng bản bỏ hồi chiêu. ShadowHud hiện cố định cho Shadowmancer. Với class khác phải ánh xạ lại icon và thao tác. |

Đối chiếu [hướng dẫn hình ảnh](../../mc-combat-vfx-art-direction/SKILL.md). Mỗi lần chỉ thay một nhóm thông số rồi quay lại cùng bài thử. Tham khảo [YAML chiêu](../../../../packs/shadowmancer/MythicMobs/Skills/ShadowmancerSkills.yml), [cấu hình Orb](../../../../packs/shadowmancer/MythicExpansion/weapons/shadowmancer.yml), [thử va chạm](../../../../docs/SHADOWMANCER_DRAGON.md) và [thử HUD](../../../../docs/SHADOWMANCER_HUD.md) khi các file này có trong nhánh.

## 4. Kiểm tra và bàn giao

1. Từ thư mục gốc MythicExpansion, chạy các task có trong nhánh. Ví dụ cho Shadowmancer dùng `./gradlew jar test quickCheck shadowmancerReview`. Tách kết quả từng nhóm vì có thể trùng test. Các class mới cần test riêng.
2. Trên server thử được phép sử dụng, cài đúng JAR, YAML và resource pack mới. Kiểm log đăng ký, lỗi nạp model, font và skill. Dùng phím thật để kiểm tra thao tác. Lệnh gọi trực tiếp giúp tách lỗi xử lý chiêu khỏi lỗi nhận phím.
3. Giữ cố định vị trí, góc nhìn, ánh sáng và mục tiêu. Chụp góc người chơi có HUD và góc ngoài ở lúc báo chiêu, trúng và kết thúc khi phù hợp. Đo HP trước/sau, vận tốc hoặc tọa độ, số bản sao và số thực thể còn lại. Thử hai chủ cùng lúc nếu có thể.
4. Đối chiếu với từng dòng ở bước 1. Ghi rõ khác biệt còn lại, kể cả trường hợp chỉ có kết quả mô phỏng hoặc chưa vào được game. Khi đóng gói, đối chiếu hash JAR và file cấu hình với máy thử. Nêu file cần thay, phím thử, phiên bản đã chạy và cách quay lại bản cũ.
