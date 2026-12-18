# MythicMobs: Premium vs Free (Tài liệu tham khảo)

Tài liệu này tóm tắt phạm vi các nhóm tính năng Premium được dùng làm **tài liệu tham khảo hành vi** cho việc triển khai độc lập của MythicExpansion trên nền tảng **MythicMobs Free 5.14.0** và **Paper 26.3**.

> **Nguyên tắc:** MythicExpansion được xây dựng hoàn toàn độc lập thông qua các public API chính thức của MythicMobs và Paper, không sao chép mã nguồn Premium, không chỉnh sửa JAR gốc và không can thiệp kiểm tra bản quyền.

## Các nhóm tính năng tham khảo chính

- Biểu thức toán học (Math) và biến/placeholder trong thuộc tính mob, skill, item và drop table.
- MetaSkill có tham số động, giá trị mặc định và kế thừa tham số tách biệt ngữ cảnh (`mxSkill`).
- Tùy chỉnh gốc thực thi skill (`mxOrigin`, `origin=@targeter`).
- Điều kiện lọc nội tuyến trong targeter (`@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound`).
- Hệ thống sát thương nguyên tố, custom damage types và bộ điều chỉnh sát thương theo thứ tự (`mxDamage`, `mxOnDamaged`).
- Công thức scale máu/sát thương mob theo cấp độ (`base`/`v`, `level`/`l`).
- `chainMissile` (`mxChainMissile`), `raytrace` / `raytraceTo` (`mxRaytrace`, `mxRaytraceTo`).
- Tích hợp WorldEdit / FAWE tùy chọn (`mxPasteSchematic`, `mxWeReplace`).
- Projectile nảy và điều kiện va chạm (`mxProjectile`).
- Mục tiêu AI có điều kiện trên Paper `MobGoals` (`mxDoNothing`, `mxFleeIf`, `mxNearestIf`).
- Điều kiện kiểm tra khả năng module mở rộng (`mxCapable` / `mxPremium`).
- Giao diện quản lý GUI bất đồng bộ (`/mx` cho Mobs, Items, Spawners).

Tất cả các thành phần trên đều được triển khai độc lập trong MythicExpansion dưới định danh `mx*` để không xung đột với built-in của MythicMobs. Chi tiết đối chiếu xem tại [COMPATIBILITY_MATRIX.md](COMPATIBILITY_MATRIX.md).
