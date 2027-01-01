# MythicExpansion 4.0 — Hướng dẫn chuyển đổi & hợp đồng API

Tài liệu này mô tả hợp đồng mở rộng đã đóng băng ở mốc **4.0** và hướng dẫn nâng cấp pack từ dòng 3.x mà không làm hỏng khả năng tương thích ngược.

## 1. Hợp đồng API đã đóng băng (`4.0`)

Điểm vào ổn định duy nhất cho plugin/extension bên ngoài là [`MythicExpansionApi`](../src/main/java/dev/mythicexpansion/api/MythicExpansionApi.java) (được gắn nhãn `@ApiStability(level = STABLE, since = "4.0")`), truy cập qua `MythicExpansionPlugin#getApi()`.

- `API_VERSION = "4.0"`
- `apiVersion()` / `pluginVersion()`
- `componentRegistry()` — danh mục component & alias đã đăng ký (từ chối trùng tên reserved của MythicMobs)
- `packValidator()` — kiểm tra tĩnh và kiểm tra di trú (`validateForMigration`)
- `weaponRegistry()` / `weaponSkillEngine()` — quản lý vũ khí và kết quả cast có cấu trúc (`WeaponCastResult`)
- `pinEngine()` — PIN toàn cục và theo chủ sở hữu có TTL
- `combatStateEngine()` — chuẩn hóa combo, charge, parry và hủy khi đổi vũ khí
- `skillTraceEngine()` — theo dõi `mx_cast_id` qua delay & lỗi muộn (giới hạn bản ghi, tự hết hạn)
- `engineProfiler()` — đo p50/p95/p99/max theo engine, skill, mục tiêu, MSPT và tài nguyên hoạt động (có công tắc tắt chi phí gần bằng 0)
- `modelHitboxSyncEngine()` — đồng bộ keyframe–bone hitbox, mỗi mốc đánh chỉ trúng một lần, dọn sạch khi hủy/mất model
- `frozenStableComponentIds()` — tập bất biến các canonical component ID đã ổn định ở mốc 4.0

**Cam kết tương thích:** Các pack 3.x hợp lệ (ví dụ `packs/amethyst-spear`, `Shadowmancer` nguyên bản) vẫn chạy được ở 4.0 mà không phát sinh lỗi `ERROR`.

## 2. Quy trình kiểm tra trước khi nâng cấp (`/mx validate migrate`)

Chạy lệnh sau trên server hoặc qua `PackValidatorEngine#validateForMigration(Path)`:

```text
/mx validate migrate [đường-dẫn-pack]
```

Lệnh thực hiện kiểm tra chuẩn đồng thời liệt kê **migration hint** chỉ rõ **tệp, dòng, trường cũ, giá trị hiện tại và giá trị thay thế đề xuất**.

## 3. Bảng chuyển đổi trường từ 3.x sang 4.0

| Thành phần | Dạng cũ (3.x) | Dạng khuyến nghị (4.0) | Ghi chú |
|---|---|---|---|
| Weapon triggers | `triggers.<FORM>.<TRIGGER>: <skill>` | `triggers.<TRIGGER>.forms.<FORM>: <skill>` | Dạng cũ vẫn chạy được; `validateForMigration` đánh dấu rõ từng `triggers.<FORM>` cần đổi. |
| `mxPotion` `type` | `SLOW`, `INCREASE_DAMAGE`, `DAMAGE_RESISTANCE`, `JUMP`, `FAST_DIGGING`, `SLOW_DIGGING`, `CONFUSION`, `HARM`, `HEAL` | `SLOWNESS`, `STRENGTH`, `RESISTANCE`, `JUMP_BOOST`, `HASTE`, `MINING_FATIGUE`, `NAUSEA`, `INSTANT_DAMAGE`, `INSTANT_HEALTH` | Runtime vẫn nhận alias cũ; validator phát `WARNING` chỉ rõ tên mới theo Paper/Minecraft hiện đại. |
| `mxSound` `sound` | `ENTITY_BLAZE_SHOOT` (enum viết hoa) | `minecraft:entity.blaze.shoot` (hoặc `<namespace>:<path>` giữ nguyên ID tùy chỉnh) | Âm thanh custom có namespace không còn bị đổi `_` thành `.`. |
| `mxPin` | Thiếu `scope` và `duration`/`ttl` | Thêm `scope=caster;duration=100` (hoặc `ttl=...`) | Giảm rò rỉ PIN và tránh đụng độ tên giữa hai người chơi. |
| `packinfo.yml` | `dependencies: [MythicMobsPremium]` | Thay bằng `MythicExpansion` | Dùng `/mx convert compile` khi chuyển đổi pack từ Premium. |

## 4. Các lệnh chẩn đoán & vận hành mới ở 4.0

- `/mx debug last [player]` — xem lần cast gần nhất và lỗi đầu tiên (quyền `mythicexpansion.admin`).
- `/mx debug trace <<castId> | on|off [player]>` — xem trace chi tiết qua delay (quyền `mythicexpansion.admin`).
- `/mx debug perf [on|off|reset|skills]` — xem/bật/tắt profiler, MSPT, số tài nguyên hoạt động và thời gian theo skill.
- `/mx validate migrate [path]` — kiểm tra pack và xuất gợi ý nâng cấp chi tiết lên chuẩn 4.0.
