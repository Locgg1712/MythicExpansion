# Lịch sử phát hành MythicExpansion

## [v3.4.0-mc.26.x](https://github.com/Locgg1712/MythicExpansion/releases/tag/v3.4.0-mc.26.x)

Dành cho Minecraft 26.x, Java 25 và MythicMobs 5.14.0. Cấu hình vũ khí hiện có vẫn có thể dùng mà không khai báo thao tác xả sớm. Các model và cấu hình class mẫu nằm trên nhánh ví dụ riêng.

### Thay đổi khi chơi

- Vũ khí có thể dùng cùng phím để xả kỹ năng một lần trong thời gian aura còn hiệu lực. Lần xả giữ mốc hồi chiêu ban đầu. Kỹ năng bị từ chối do thiếu điều kiện sẽ không bắt đầu hồi chiêu.
- HUD hiển thị nội tại, dạng chiến đấu và hồi chiêu theo nhóm. Nhấp trái khi đánh trúng thực thể có thể kích hoạt kỹ năng. Đổi vũ khí giữa hai lần nhấn Shift sẽ hủy chuỗi thao tác.
- Thêm cơ chế cưỡi rồng và `mxDragonBreath` với vùng sát thương hình nón có kiểm tra vật cản. `mxVelocity{mode=AWAY}` tính hướng đẩy từ vị trí người thi triển tới từng mục tiêu.
- Đạn và quỹ đạo hỗ trợ `hitAsTrigger=true`. Hiệu ứng BetterModel có thể bám theo mục tiêu và được dọn khi thực thể biến mất.

### Cấu hình và sửa lỗi

- Đọc số stack qua `<caster.mx.aura.stacks.ten_aura>` và trạng thái 0 hoặc 1 qua `<caster.mx.aura.has.ten_aura>`. Khiên có thể điều khiển việc chạy `onDamagedSkill` khi hấp thụ toàn bộ sát thương bằng `triggerOnAbsorbed`.
- `mxSkill` giữ đúng tham số sau biểu thức so sánh, hàm lồng nhau, dấu phẩy trong chuỗi và dấu nháy đơn trong tên.
- `@mxEntitiesNearPin` ưu tiên pin cá nhân, áp dụng điều kiện lọc và dùng pin chung cùng tên ngay ở lần tra đầu tiên sau khi pin cá nhân hết hạn.
- Gradle theo dõi thay đổi YAML và ZIP trong pack khi chạy `test` và `quickCheck`. Manifest của JAR ghi commit, ref, phiên bản Paper API và Java.

<a id="cau-hinh-xa-som"></a>
### Ví dụ xả sớm

Đặt đoạn sau trong `triggers` của một vũ khí. Thay tên skill và aura bằng các định nghĩa trong pack của bạn.

```yaml
RIGHT_CLICK:
  skill: WS_EldritchWard
  cooldown: 8.0
  releaseSkill: WS_Ward_ToggleOff
  releaseAura: ws_ward_active
```

Skill mở khiên cần tạo aura `ws_ward_active`. Skill xả cần kết thúc aura đó. Nếu đã gây sát thương qua `onEndSkill`, chỉ gọi sát thương ở một nơi để tránh trúng hai lần.

### Cài đặt và kiểm tra

1. Tải `MythicExpansion-3.4.0-mc.26.x.jar` và `MythicExpansion-3.4.0-mc.26.x.jar.sha256` từ cùng bản phát hành. Trên Linux, chạy `sha256sum -c MythicExpansion-3.4.0-mc.26.x.jar.sha256` trong thư mục chứa hai file.
2. Sao lưu cấu hình, dừng server rồi thay JAR cũ trong `plugins/`. Chỉ giữ một JAR MythicExpansion.
3. Khởi động lại và chạy `/mx version` cùng `/mx validate`. Kiểm tra thao tác trên vũ khí có hồi chiêu, đặc biệt khi dùng lại phím hoặc đổi vũ khí.

[So sánh mã nguồn với v3.3.1](https://github.com/Locgg1712/MythicExpansion/compare/v3.3.1-mc.26.x...v3.4.0-mc.26.x)
