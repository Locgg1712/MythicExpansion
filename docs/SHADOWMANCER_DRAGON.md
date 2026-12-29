# Shadow Dragon trên Paper 26.3

## Cài bản thử

1. Máy thử dùng JDK 25, Paper 26.3 build 277, MythicMobs Free 5.14.0 và BetterModel 3.9.0. Cài riêng hai plugin phụ thuộc. Không cần ItemsAdder.
2. Dừng server và sao lưu. Chép thư mục `plugins/` trong gói vào server. Giữ đúng một JAR MythicExpansion. Nếu đã cài bản gameplay trước, chỉ cần thay JAR và `plugins/MythicMobs/Skills/ShadowmancerSkills.yml` cùng lúc. Tên phiên bản JAR vẫn là 3.3.1-mc.26.x.
3. Bật `client/resourcepacks/ShadowQA.zip` trên client thử. Nếu đã có pack BetterModel riêng, gộp tài nguyên theo bản build của server.
4. Khởi động lại rồi dùng `/mx weapon give OrbOfShadowmancer`. Khi thử lặp trên máy riêng có thể dùng `OrbOfShadowmancer_NoCool`.

## Điều khiển

- Shift + chuột trái để gọi rồng ở chỗ đủ rộng. Thả Shift sau khi lên. Nhấn giữ Shift lần nữa để xuống sớm.
- WASD di chuyển, nhìn lên hoặc xuống khi tiến để đổi độ cao. Space để bay lên. Hết 240 tick (12 giây ở 20 TPS) tự xuống.
- Khi HUD ở DRAGON, mỗi lần chuột phải hợp lệ phun một đợt theo hướng nhìn. Ngắm hơi thấp khi mục tiêu đứng dưới đất. Đặt Particles ở All để nhìn rõ.

## Đối chiếu test2.mp4

- 02:43–02:47 có chữ Dragon Fire Breath nhưng các hạt xanh thưa. Cấu hình trước dùng một tia xuyên mục tiêu. Bản này dùng 21 đường hạt lửa linh hồn, lửa cam và khói. Sát thương xét riêng theo tâm hitbox, trong góc 54°, tầm 16 block từ miệng, có dư 0,65 block ở gần tâm, tối đa 12 mục tiêu gần nhất. Mỗi mục tiêu nhận tối đa một lần mỗi đợt. Khối đặc chặn cả tia hạt và đường sát thương.
- 04:30–04:35 nhân vật đứng trên model. Giờ Paper đặt người chơi ngồi lên một Cow vô hình có hitbox, BetterModel đi theo thân này. Va chạm tính thân và khoảng trống phía trên đầu người cưỡi. Cánh, đầu và đuôi vẫn có thể lấn vào tường hoặc lá. Thân cưỡi bất tử, không phải boss có AI hay thanh máu chiến đấu riêng.

## Kiểm tra hồi quy

Chạy `./gradlew test shadowmancerReview quickCheck`. Các nhóm có thể trùng test. DragonConeTest kiểm tra hai phía, khoảng cách, độ cao và mục tiêu sau lưng. DragonRideTest kiểm tra bảo vệ lúc lên rồng, bỏ qua xe khác, cho xuống sau khi nhả Shift và tôn trọng sự kiện không thể hủy.

Trên Paper, thử cả nhấp vào không khí và nhấp vào sàn. Trước khi sửa, khi nhìn xuống 30° một lần bấm có thể gọi Mount rồi Dismount liên tiếp. Bản sửa bỏ qua lần bấm lặp trong khi còn giữ Shift gọi rồng. Khi bay chúc xuống sát nền, kiểm tra thân vẫn tiến ngang và không lọt sàn.

### Kết quả trên hai client 26.3, Orb NoCool

- Nhìn xuống 30°, nhấp sàn rồi giữ W. Tọa độ Z tăng từ 0,50 lên 10,79. Đáy thân ở Y −59,78 trên nền Y −60. Nhấn Shift lần nữa trả về NORMAL.
- Đặt người chơi ở (0,5 / −60 / 0,5), yaw 0°, pitch 12°. Đặt bốn Husk đứng yên tại Z 11, Y −60. Bấm chuột phải một lần sau khi lên rồng. Máu ban đầu là 20. Có 20% chí mạng nên giá trị mỗi lần có thể khác nhau.

| Điều kiện | X = −3 | X = 0 | X = 3 | X = 8 |
| --- | ---: | ---: | ---: | ---: |
| Trống | 2,546 | 9,422 | 9,422 | 20 |
| Kính X = 0, Z = 8 từ Y −60 đến −55 | 9,422 | 20 | 9,422 | 20 |

Trong ZIP, xem ảnh ở `QA/sit.png`, `QA/floor4.png`, `QA/wide.png`, `QA/wall.png` và số liệu ở `QA/results.txt`. Bộ test Gradle đạt 343/343 test, 214/214 quickCheck, 27/27 shadowmancerReview. Chưa đo tải nhiều người cùng phun hoặc thử lại trong đúng khu rừng của video.
