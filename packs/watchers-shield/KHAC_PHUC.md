# The Watcher’s Shield · Kế hoạch khắc phục và kiểm thử Paper

Mốc đánh giá [8dbb817](https://github.com/Locgg1712/MythicExpansion/commit/8dbb817). Tài liệu này mô tả công việc cần sửa trong pack. Các bước có tương tác với người chơi cần kiểm tra trên server và client. Dùng [vũ khí thường](MythicExpansion/weapons/watchers_shield.yml) cho các ca hồi chiêu và dùng WatchersShield_NoCool để so sánh.

## 1. Cho phép xả Ward sớm đúng một lần

**Hiện tượng.** Chuột phải kích hoạt WS_EldritchWard và khóa RIGHT_CLICK trong 8 giây. Aura ws_ward_active tồn tại 50 tick, khoảng 2,5 giây ở 20 TPS. Nếu bấm lại trong thời gian đó, WeaponSkillEngine trả ON_COOLDOWN trước khi [WS_Ward_ToggleOff](MythicMobs/Skills/WatchersShieldSkills.yml#L81-L101) được gọi. Gọi thẳng skill từ console có thể bỏ qua bước này.

**Cách sửa đề xuất**

1. Cho phép binding mô tả riêng thao tác xả và aura cần có. Tên skill và tên aura thuộc cấu hình pack. Trong lõi, kiểm tra đúng UUID, vũ khí, trigger và lần kích hoạt còn hiệu lực.
2. Khi đang hồi và đủ điều kiện, chỉ cho gọi WS_Ward_ToggleOff. Tiêu quyền xả một lần. Nếu đã hết aura, trả kết quả đang hồi như bình thường. Giữ mốc hồi 8 giây kể từ khi mở khiên để người chơi không được mở lại ngay.
3. Dùng một đường kết thúc qua onEndSkill cho cả xả tay và hết hạn tự nhiên. Không gọi WS_Ward_Discharge lần thứ hai từ sự kiện bấm. Kết thúc VFX vòng khiên, xử lý Resistance còn dư mà không xóa hiệu ứng do nguồn khác cấp.
4. Xóa trạng thái xả khi bỏ vũ khí, chết, đổi world, reload hoặc thoát. Phân biệt hủy với kết thúc thông thường để tránh gây sát thương ngoài ý muốn.

| Thao tác trên mỗi lượt riêng | Kết quả phải có |
|---|---|
| Bấm ở tick 0, chờ hết aura | Đúng một lần nổ tự nhiên |
| Bấm lại ở tick 1, 25 hoặc 49 | Đúng một lần nổ sớm, không nổ thêm tại tick 50 |
| Bấm đúng tick hết hạn hoặc bấm liên tiếp hai lần | Tối đa một lần xả cho lần mở đó |
| Thử mở lại trước và sau 8 giây | Chặn trước hạn, mở được khi đủ hạn |
| Hai người cùng mở khiên và một người xả | Trạng thái người còn lại không thay đổi |

## 2. Sát thương phải phụ thuộc vào số stack

[Thiết kế dòng 28](DESIGN_BLUEPRINT.md#L28) quy định 14 + 4 × stack. [Cấu hình dòng 103–120](MythicMobs/Skills/WatchersShieldSkills.yml#L103-L120) cộng tối đa 5 stack, sau đó dùng sát thương cố định 14. [Báo cáo T2](QA_REPORT.md#L93) ghi nhận 14 sau khi trúng một lần. Sửa tiêu chí QA cùng lúc với skill.

- Lấy số stack của **caster** một lần ngay trước khi xóa ws_ward_charge. Giới hạn từ 0 đến 5 và chuyển cùng một giá trị cho tất cả mục tiêu. Không đọc stack của nạn nhân.
- Nếu chưa có biến số stack dùng được trong biểu thức, có thể dùng sáu nhánh theo mức stack, chỉ cho phép đúng một nhánh khớp. Nếu dùng điều kiện minStacks, cần kiểm tra cả cận trên để tránh nhiều nhánh cùng nổ.
- Dọn stack dù không có mục tiêu. Đảm bảo mục tiêu ngoài 5,5 block và caster không nhận đòn.
- Tắt crit và hệ số phụ khi đo. Ghi damage trước và sau giảm trừ để phân biệt công thức skill với sát thương cuối.

| Stack | 0 | 1 | 2 | 3 | 4 | 5 | 6 đòn nhận |
|---|---:|---:|---:|---:|---:|---:|---:|
| Sát thương VOID dự kiến | 14 | 18 | 22 | 26 | 30 | 34 | 34 |

## 3. Khôi phục âm thanh và đường dẫn cài đặt

Cả 16 ID được gọi dùng tiền tố `watchers_shield:skills.`. [sounds.json](resourcepack/assets/watchers_shield/sounds.json#L102) đăng ký tiền tố `watchers_shield:skill.`. Đổi trong các lệnh sound của YAML, ví dụ `watchers_shield:skill.ward.windup`. Giữ nguyên đường dẫn âm thanh `watchers_shield:skills/ward_windup` và thư mục sounds/skills/.

Chạy từ gốc repo để kiểm tra ZIP thật. Mốc gốc sẽ thất bại ở bước so ID. Sau sửa phải khớp toàn bộ 16 ID và mọi file OGG được tham chiếu.

```bash
python3 - <<'PY'
import json, re, zipfile
from pathlib import Path
p = Path("packs/watchers-shield")
s = (p / "MythicMobs/Skills/WatchersShieldSkills.yml").read_text(encoding="utf-8")
used = set(re.findall(r"sound\{(?:s|sound)=watchers_shield:([^;}]+)", s, re.I))
with zipfile.ZipFile(p / "resourcepack-final.zip") as pack:
    events = json.loads(pack.read("assets/watchers_shield/sounds.json"))
    assert len(used) >= 16, used
    assert not used.difference(events), sorted(used.difference(events))
    for event in events.values():
        for sound in event["sounds"]:
            key = sound if isinstance(sound, str) else sound["name"]
            ns, path = key.split(":", 1)
            assert pack.read(f"assets/{ns}/sounds/{path}.ogg").startswith(b"OggS"), key
    print("OK", len(used))
PY
```

- **ItemsAdder.** [ItemsAdder.zip](ItemsAdder.zip) đã có contents/ ở gốc. Bước 4 của README đã cập nhật đường dẫn giải nén thành plugins/ItemsAdder/. Đảm bảo chỉ có một cấp contents. Gói bảy file hiện có model và texture, cần bổ sung sounds.json và OGG vào namespace watchers_shield của gói phát cho client trước khi chạy /iazip.
- **Vanilla.** [pack.mcmeta](resourcepack/pack.mcmeta) chỉ ghi format 46. Client 26.3 báo 97.1. Xác nhận metadata phù hợp, kiểm tra hai model WARDEN và RIFT, tạo lại ZIP với pack.mcmeta tại gốc rồi thử trên client thật. Kiểm tra âm thanh bằng /playsound và bằng thao tác chuột phải.

## 4. Tiêu khiên và cập nhật HUD

[Singularity](MythicMobs/Skills/WatchersShieldSkills.yml#L125-L138) luôn gán s1 và s2. Nếu Perihelion đã dùng một trong hai slot, thao tác này có thể làm mới nhầm thời gian trả khiên. Chọn hai slot còn trống trong bốn slot và chỉ thực hiện sau khi xác nhận đủ cả hai. Nếu thiếu, không tính hồi chiêu và không tạo pin, VFX hoặc gây sát thương.

Đếm lại số slot khả dụng khi phóng và khi từng khiên quay về. Tránh gắn cứng số hiển thị theo thứ tự slot. Giữ đúng một lần hồi 2,5 HP mỗi khiên trở về. Thử cả 16 trạng thái bận/rảnh của bốn slot, hai caster dùng chung tên pin, ngắt chiêu và đổi form khi đang chờ khiên quay lại.

## 5. Kiểm tra trước khi bàn giao

- Chạy `./gradlew test --tests '*WatchersShieldClassPackContractTest'` ở gốc repo. Ba ca hiện có kiểm tra nạp cấu hình, validator và quy tắc cú pháp. Bổ sung tag contract để quickCheck chạy chúng và kiểm tra XML.
- Bổ sung test qua WeaponSkillEngine cho chuột phải có hồi, sát thương theo stack, slot và callback kết thúc. Test dữ liệu ZIP phải khai báo ZIP là đầu vào Gradle.
- Trên server ghi tick, UUID, stack, HP và số lần xả. Kiểm tra cả hai form, bản thường và NoCool. Lưu riêng kết quả client, ảnh HUD và log nạp resource pack.
