# Soul Axe · Kế hoạch khắc phục và kiểm thử Paper

Áp dụng cho [bản mẫu 4457970](https://github.com/Locgg1712/MythicExpansion/commit/4457970). Dùng [cấu hình vũ khí](MythicExpansion/weapons/soul_axe.yml) và [skill gốc](MythicMobs/Skills/SoulAxeSkills.yml) cùng JAR biên dịch từ main có thay đổi [eb54d30](https://github.com/Locgg1712/MythicExpansion/commit/eb54d30). Biên dịch riêng nhánh ví dụ ở mốc 4457970 sẽ dùng lại cách đẩy lùi cũ.

## 1. Đẩy lùi đúng hướng

Soul Resonance ở dòng 51 và Dragon’s Requiem ở dòng 267 yêu cầu AWAY. Lõi cũ coi mọi mode ngoài ADD và MULTIPLY như SET, nên đặt vận tốc ngang vào trục X. Nếu đứng phía tây caster, mục tiêu có thể bị đẩy về phía caster. Chỉ đo số block dịch chuyển như trong báo cáo QA sẽ bỏ sót lỗi này.

**Cách xử lý trong lõi.** MxCommonMechanics.MxVelocityMechanic lấy vị trí mục tiêu trừ vị trí caster, đặt Y về 0 rồi chuẩn hóa. Nhân hướng này với lực ngang và thêm lực Y trước khi giới hạn tốc độ. Giữ nguyên mode ADD dùng ở Grave Leap. Trường hợp khác world hoặc trùng tọa độ XZ phải bỏ qua an toàn.

| Skill | Lực ngang | Lực Y | Điều kiện xác nhận |
|---|---:|---:|---|
| Soul Resonance | 0,65 | 0,28 | Mục tiêu phía đông và tây có dấu X đối nhau |
| Dragon’s Requiem | 0,85 | 0,45 | Mục tiêu phía bắc và nam có dấu Z đối nhau |
| Grave Leap | 0 cộng thêm | 0,35 cộng thêm | Giữ thành phần ngang đang có |

**Tái hiện trên Paper.** Dùng SoulAxe thường, đứng tại tâm sân phẳng. Đặt bốn mob ở bốn hướng cách 3 block và một mob theo đường chéo. Tắt AI hoặc ghi lại vị trí ngay trước lúc trúng. Với chiêu có dash, lấy tâm ở tick va chạm. Tích vô hướng của vận tốc ngang ngay sau lần gọi mxVelocity với hướng từ tâm tới từng mob phải dương. Đo riêng lực do skill đặt và chuyển động thực sau va chạm. Lặp lại sát tường và khi mob đứng cùng XZ với caster.

## 2. Đồng bộ các thông số đã thay đổi

- **Soul Resonance.** Hai nơi khởi tạo tại dòng 15 và 23 chỉ có GLOW. [QA mục sửa lỗi](QA_REPORT.md) ghi đã bỏ hấp thụ để đòn bị chắn vẫn cộng stack. Bảng kỹ năng trong README đã được đồng bộ với cấu hình này. Nếu muốn khôi phục, cập nhật cả Prime và EnsureResonance, dùng lõi hỗ trợ triggerOnAbsorbed rồi thử riêng đòn bị chặn hết, đòn phá khiên và đòn xuyên khiên. Mỗi sự kiện hợp lệ chỉ tăng một stack.
- **Wraith Rush.** Dòng 204 dùng forward=1.15. Các nhịp đánh ở dòng 218, 224, 230 có bán kính 4,8 và 5,2. README đã dùng các giá trị trong YAML. Kiểm tra các nhịp ở tick 0, 3, 6, 9. Đo khoảng cách mỗi nhịp từ vị trí hiện tại của người chơi.
- **Reaper Cleave.** Các nhịp ở dòng 102, 109, 119 dùng bán kính 4,8 / 5,0 / 5,4. Test bốn cú liên tiếp cách nhau 10 tick phải ra 1 → 2 → 3 → 1. Chờ quá 40 tick rồi đánh lại phải bắt đầu ở 1. Ghi cả số lần trúng trên cùng UUID để phát hiện sát thương lặp.
- **Soul Crusher.** Ba lần gọi tại dòng 182–186 phải truyền lần lượt hit=1, 2, 3. Ở cấp 0, tắt crit và bỏ giảm sát thương, kỳ vọng 15 / 17 / 19. Thử hai người dùng chiêu lệch nhau một tick để phát hiện rò tham số.

## 3. Đóng gói và điều kiện phát hành

1. Đối chiếu 23 ID âm thanh đang gọi với [sounds.json](resourcepack/assets/soul_axe/sounds.json), kiểm tra mọi tệp OGG trong ZIP. Đối chiếu các cặp model và animation với [BetterModel](BetterModel/models). Lần kiểm tra tĩnh tại 4457970 khớp 23/23 ID và 11/11 cặp tĩnh.
2. File [pack.mcmeta](resourcepack/pack.mcmeta) khai báo format 46. Client 26.3 báo 97.1. Kiểm tra tài nguyên trên phiên bản đích, khai báo dải tương thích theo kết quả đã thử và tạo lại ZIP từ nguồn. Kiểm tra model trên tay, âm thanh và log client sau khi xóa cache thử nghiệm.
3. Khi dùng [ItemsAdder.zip](ItemsAdder.zip), giải nén tại plugins/ItemsAdder/. Gói bốn file chưa có âm thanh. Đưa sounds.json và sounds/ vào namespace soul_axe của resource pack được phát trước khi chạy /iazip.
4. Chạy test bên dưới. Thêm tag contract cho SoulAxeClassPackContractTest nếu muốn quickCheck chạy cả ba ca. Kiểm tra tên suite trong báo cáo XML. Xác minh thêm khi đổi vũ khí, chết, reload và thoát trong lúc đang có aura.

Trên nhánh ví dụ, chạy từ gốc repo với JDK 25.

```bash
./gradlew test --tests '*SoulAxeClassPackContractTest'
```

Trên main đã cập nhật, chạy các test lõi.

```bash
./gradlew test --tests '*Milestone332OriginPinContractTest' --tests '*InlineParamsTest'
./gradlew quickCheck test jar
```

Khi ghi kết quả mới, lưu commit JAR, commit pack, phiên bản Paper, MythicMobs và BetterModel. Tách kết quả JVM khỏi các ca bấm phím, hiệu ứng và âm thanh trên client.
