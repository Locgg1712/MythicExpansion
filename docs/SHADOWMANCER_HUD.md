# Shadowmancer • Thanh kỹ năng và Dark Monarch

## Nâng cấp từ bản Dragon

1. Dừng Paper, sao lưu bản cũ. Chép lại JAR MythicExpansion cùng hai file `plugins/MythicExpansion/weapons/shadowmancer.yml` và `plugins/MythicMobs/Skills/ShadowmancerSkills.yml` trong gói. Không để hai JAR trùng plugin. Máy thử dùng Paper 26.3, Java 25, BetterModel 3.9.0 và MythicMobs Free 5.14.0.
2. Thay bản cũ của `client/resourcepacks/ShadowQA.zip` trong Minecraft, bật pack rồi nhấn F3 + T nếu client đang mở. Nếu gộp pack riêng, lấy `assets/shadowmancer/font/skills.json` và đủ bảy ảnh trong `assets/shadowmancer/textures/item/icons/`. Font dùng lại bảng chữ ASCII của client.
3. Mở lại server. Dùng `/mx weapon give OrbOfShadowmancer` rồi cầm Orb ở tay chính. Bật giao diện Minecraft nếu đang ẩn bằng F1. Orb NoCool không hiện hồi chiêu.
4. HUD dùng chung ActionBar với các plugin khác. Nếu không dùng pack mới, đặt `shadowHud: false` ở từng Orb để trở lại thông báo chữ. Muốn hiện icon cần bật cả `actionbar-hud` trong cấu hình plugin và `actionBar` trên vũ khí.

## Đọc thanh kỹ năng

| Nhãn | Kỹ năng | Cách dùng |
| --- | --- | --- |
| P | Dark Monarch | Tự kích hoạt khi cầm Orb |
| LMB | Shadow Burst | Chuột trái |
| RMB | Shadow Teleport | Chuột phải. BACK để quay về dấu cũ |
| 2xS | Shadow Knight | Nhấn Shift hai lần |
| S+R | Shadow Archer | Shift + chuột phải |
| HOLD | Blades of Shadow | Giữ Shift |
| S+L | Shadow Dragon | Shift + chuột trái |

S là Shift theo mặc định. Icon tối với số giây màu cam báo chiêu đang hồi. Thanh cập nhật mỗi 4 tick, làm tròn số giây lên. Khi cưỡi rồng, thanh đổi sang thời gian còn lại, chuột phải phun lửa và Shift xuống rồng.

## Dark Monarch

Khi bóng nhỏ ở bán kính 1,65 block quét qua quái thuộc nhóm Bukkit Monster, bản sao đi theo từng quái trong 32 tick. Quái bị đẩy ra xa người cầm Orb, nâng nhẹ và làm chậm. Khoảng nghỉ giữa hai lần chạm cùng mục tiêu là 45 tick trong một vòng đời nội tại. Khi làm mới nội tại, bộ đếm này cũng được tạo lại. Hiệu ứng chạm không tự gây sát thương. Lời nguyền cũ khi chủ bị đánh là cơ chế riêng.

- `hitAsTrigger=true` truyền từng quái sang `@trigger` của kỹ năng con. Dùng `@target` có thể đẩy nhầm con ở tâm ngắm.
- Với `mxVelocity{mode=AWAY}`, x là lực ngang từ chủ ra ngoài và y là lực nâng. Cấu hình đang dùng 0,52 và 0,35. Đây là đẩy lùi kèm làm chậm, không thay AI bằng hành vi chạy trốn.

## Thử nghiệm

Trên hai client Minecraft 26.3 ở GUI Scale 2, kiểm tra thanh thường, thời gian hồi Knight và Archer, lên rồng, phun lửa và xuống rồng. Một số lần gọi Knight và Archer dùng lệnh kiểm thử để chụp đúng thời điểm. Ba Husk có tốc độ tự đi bằng 0, vẫn nhận vận tốc. Từ hàng ngang Z = 2,1, hai con bên lệch ra hai phía và con giữa tới Z ≈ 4,69. Bốn model cùng hoạt động gồm một bóng gốc và ba bản sao. Xem ảnh và log trong QA.

Chạy `./gradlew test shadowmancerReview quickCheck`. Kết quả lần lượt 345, 28 và 216 test đạt. Các nhóm có thể trùng nhau. Chưa thử plugin khác chiếm ActionBar hoặc nhiều người cùng kích hoạt.
