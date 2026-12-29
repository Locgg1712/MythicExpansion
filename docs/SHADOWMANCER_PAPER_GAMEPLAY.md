# Shadowmancer trên Paper 26.3
> Cập nhật phần cưỡi rồng và phun lửa ở [Shadow Dragon](SHADOWMANCER_DRAGON.md). Các kết quả dưới đây ghi lại bản gameplay trước.

**Nhận xét chính** — Bản Bandicam đã có model cho các chiêu. Chỗ dễ nhận ra nhất khi chơi là hướng đánh, thời điểm chiêu có hiệu lực và trạng thái của rồng. Không thể suy ra phần trăm giống nhau từ hai clip vì góc máy, địa hình, ánh sáng và mục tiêu khác nhau.

Bản tham chiếu là [video giới thiệu Shadowmancer](https://www.youtube.com/watch?v=CzxPXqmNR34) dài khoảng 90 giây do bạn gửi qua Drive. Bản thử Bandicam dài 181 giây. Các mốc dưới đây tính theo từng clip. Bản sửa dùng model và hiệu ứng âm thanh trong dự án ở nhánh `feat/shadowmancer-classpack-example`, commit `e62f93c`.

## Đối chiếu và cách thử

| Chiêu | Quan sát | Bản sửa và điều cần kiểm tra |
| --- | --- | --- |
| Dark Monarch | Gốc 00:08–00:12 có bóng nhỏ đi quanh người, hiệu ứng xuất hiện ở nhóm địch khi bị đánh. Bandicam 00:00–00:05 có viền tím rõ. | Cầm Orb để kích hoạt. Giảm kích thước, tắt viền, di chuyển theo quỹ đạo 108 độ/giây. Đổi sang tay trống phải hết nội tại. Thử bị đánh bởi nhiều mob để kiểm tra hiệu ứng nâng. |
| Shadow Burst | Gốc 00:15–00:19 nổ ở cụm địch. | Nhấp trái. Tính vùng trúng quanh điểm va chạm. Đặt một Husk phía trước và một con sau lưng để phát hiện việc tính sát thương nhầm quanh người chơi. |
| Shadow Teleport | Gốc 00:19–00:22 để lại bóng rồi quay về. Bandicam 00:00–00:03 có bóng nhưng thanh Shift báo MARKED. | Nhấp phải để lướt, nhấp lại trong 100 tick để về. Recall có hồi chiêu riêng. Mốc hết hạn cũ không được xóa dấu lần sau hay ngắt dạng rồng. Vẫn là lướt bằng vận tốc nên tầm phụ thuộc địa hình. |
| Shadow Knight | Gốc 00:28–00:32 hiệp sĩ đánh trước mặt. Bandicam 00:03 và 00:11 model che phần lớn người chơi. | Nhấn Shift hai lần trong 350 ms. Đặt tâm combo trước mặt 3,6 block theo phương ngang. Hai nhát rồi đòn hất ở tick 6, 14 và 24. Model có điểm triệu hồi cố định, chưa di chuyển theo địch. |
| Shadow Archer | Gốc 00:38–00:46 bắn qua sân và làm chậm. | Shift + phải. Ba phát ở tick 6, 12 và 18 theo hướng nhìn. Model tên đi theo đường đạn. Vị trí cung thủ và đường đạn lấy theo người chơi khi thi triển và lúc bắn tương ứng, có thể lệch nếu di chuyển nhanh. |
| Blades of Shadow | Gốc 00:52–00:55 có kiếm ở nhiều phía quanh người. Bandicam 01:01 ghi tên chiêu kiếm trong dạng rồng. | Giữ Shift 18 tick. Năm kiếm cùng xuất hiện trên vòng bán kính khoảng 3,2 block. Mỗi điểm tạo sóng sau 8 tick. Địch giữa hai vùng có thể trúng cả hai. Mặt phẳng lấy theo độ cao lúc thi triển, cần kiểm tra thêm trên dốc và cạnh vực. |
| Shadow Dragon | Gốc 01:01–01:09 người chơi ở trên lưng rồng. Bandicam 01:09 và 01:17 model che camera, HUD vẫn ghi Shadow Knight. | Shift + trái để bay và xuống sớm. Phải để phun lửa. Tối đa 240 tick. Một model theo người, đổi hoạt ảnh khi thở lửa. HUD khi khóa chiêu ghi Mounted. Đây là bay tạm bằng API Paper, chưa có ghế hành khách vật lý. Tốc độ phun khi giữ chuột còn phụ thuộc các lần tương tác client gửi lên. |

Thời gian trên tính ở 20 TPS. Các thông số là lựa chọn cho bộ model của dự án, không phải số liệu trích từ mã nguồn của video.

## Cài thử trên máy chủ riêng

1. Dùng JDK 25, Paper 26.3 build 277, MythicMobs Free 5.14.0 và BetterModel 3.9.0. Tự cài hai plugin phụ thuộc. Không cần ItemsAdder cho cấu hình đã thử.
2. Dừng máy chủ, sao lưu JAR và YAML cũ. Chép thư mục `plugins/` trong ZIP vào thư mục máy chủ. Chỉ để một JAR MythicExpansion. Bản này vẫn có tên phiên bản 3.3.1-mc.26.x. Xóa cấu hình trùng ID trong thư mục nạp khác sau khi đã sao lưu.
3. Bật file ZIP bên trong `client/resourcepacks/` ở Minecraft 26.3. File này đã gộp hai namespace BetterModel và Shadowmancer cho máy thử. Nếu máy chủ có nhiều pack riêng, hãy gộp lại từ chính bản build BetterModel của máy chủ đó.
4. Khởi động lại, dùng `/mx weapon give OrbOfShadowmancer` trong game. Thử thêm `ShinyOrbOfShadowmancer` và `OrbOfShadowmancer_NoCool` trên máy thử. Dùng Orb thường khi kiểm tra hồi chiêu.
5. Nếu dùng mã nguồn, áp dụng hai YAML trong `packs/shadowmancer/` lên bộ ví dụ ở commit `e62f93c`. Thư mục `src/test/resources/packs/shadowmancer/` giữ nguyên bản cũ để đối chứng.

## Kiểm thử và lỗi đã sửa

Chạy `./gradlew test quickCheck shadowmancerReview jar` với JDK 25. Đã qua **331/331** ca JVM, trong đó có **202** ca quickCheck và **26** ca Shadowmancer. Hai nhóm này nằm trong bộ đầy đủ. CI chạy bộ chuẩn sẽ bắt được hồi quy của các lỗi trước đây. Có thể chạy riêng `./gradlew shadowmancerReview`.

Trên máy chủ Paper cục bộ, client vanilla kết nối bằng tài khoản Survival. Công cụ thử trên console gọi trực tiếp bộ xử lý chiêu của plugin. Phép thử này đi qua MythicMobs và BetterModel thật. Trên client, đã thử Shift + trái, chuột phải và Shift + trái lần nữa. Vị trí Y tăng từ −60 lên −57,88 rồi về −60. Quyền bay bật khi vào DRAGON và tắt khi về NORMAL. Ảnh HUD ghi Dragon Fire Breath. Các phép đo sát thương bên dưới dùng bộ gọi chiêu trên console. Không dùng máy chủ thử offline để mở ra Internet.

| Lỗi | Cách phát hiện và kết quả |
| --- | --- |
| Qua test nhưng lỗi âm thanh | Sau delay của Knight, Paper báo `Asynchronous play sound!`. Đăng ký các thao tác Bukkit liên quan với `SYNC_ONLY`. Khi chạy lại không thấy lỗi đó. Máy thử không có thiết bị âm thanh nên chưa đánh giá chất âm. |
| Có VFX nhưng sát thương bằng 0 | Hai Husk cùng còn 20 HP. Chuẩn hóa dấu nháy ngoài của điều kiện và biểu thức số, dùng công thức gọn trong YAML. Ở lượt đối chứng, Burst đưa mục tiêu cách 9 block từ 20 xuống 8,34 HP. Con phía sau còn 20. |
| Archer bắn về người niệm | Đích kế thừa là chính người chơi, tên bị hướng ngược về điểm xuất phát. Ở lượt lỗi, Husk phía sau còn 7,31 HP. Sau khi lấy hướng nhìn, Husk phía trước còn 7,36 HP rồi bị hạ. Con phía sau còn 20. |
| Knight và kiếm đánh lệch | Kiểm tra vị trí trước và sau theo hướng +Z. Knight đánh mục tiêu trước từ 20 xuống 6,32 HP rồi hạ, phía sau còn 20. Kiếm tạo năm tracker cộng một nội tại trước khi tạo sóng. Kết quả HP có thể thay đổi do chí mạng. |
| Rồng bị ngắt hoặc giữ quyền bay | Lướt, lên rồng trước khi dấu hết hạn, phun lửa trước và sau mốc 100 tick. Kiểm tra `flight` và `allowed` khi xuống sớm và khi hết 240 tick. Có hẹn giờ dự phòng và dọn quyền khi chết, đổi thế giới, đổi chế độ, thoát hoặc reload plugin. Cần thử thêm với plugin bay khác trên máy chủ đích. |

Ảnh F5 từ phía trước cho thấy một thanh kiếm có thể chắn tâm camera lúc rơi. Góc sau nhìn rõ hơn. Khi phun lửa, hạt lửa ngay trước máy quay cũng có thể che người chơi. Nên thử xoay vòng kiếm khoảng 18 độ và đẩy điểm xuất phát hạt về phía đầu rồng, rồi kiểm tra lại tâm va chạm trước khi áp dụng.

Số HP trong bảng lấy từ lượt đo trước khi tắt viền và giảm kích thước linh hồn. Trong lượt chạy JAR đóng gói, Burst có lần chí mạng làm mục tiêu còn 0,76 HP, Archer làm mục tiêu còn 7,36 HP sau loạt đầu. Mục tiêu phía sau đều còn 20 HP. Không thấy lỗi phát âm thanh sai luồng ở lượt cuối. Máy thử offline có cảnh báo kết nối dịch vụ tài khoản Minecraft.

## Việc còn nên làm trước khi đưa vào máy chủ đông người

- Thử hai người dùng Orb cạnh nhau, đổi đồ, mất kết nối và vào lại giữa lúc bay. Kiểm tra riêng khi server khởi động lại đột ngột.
- Thử giữ chuột phải liên tục, quay đầu trong lúc bắn và dùng camera F5 sát tường. Nếu muốn phun lửa liên tục tuyệt đối, cần theo dõi trạng thái sử dụng vật phẩm ở client.
- Đo tải khi nhiều người cùng thả kiếm. Theo dõi số tracker và số tác vụ sau 15 giây. Tránh tăng hạt trước khi xác nhận chi phí mỗi tick.
- Kiểm tra độ cao từng điểm rơi trên cầu, nền nhiều tầng và dốc. Chỉ thêm dò mặt đất khi có quy tắc rõ cho trần thấp và khoảng trống.
