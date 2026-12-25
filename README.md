# MythicExpansion

**MythicExpansion `v3.0.0`** là plugin mở rộng **độc lập, module hoá, zero-NMS** dành cho **Paper / Folia `26.3`**, hoạt động song hành cùng **MythicMobs `5.14.0`** để mang lại bộ công cụ toàn diện cho server RPG: biểu thức toán học & biến theo phạm vi, sát thương nguyên tố, đạn vật lý 3D & raytrace, **10 AI Goals có điều kiện**, Boss Phase & Threat Table, RPG Class Weapon Engine, Aura v3, Custom YAML Menus, Native Minecraft `26.3` Dialogs, CommandSkills, Cinematic Camera, Pins, Pack Converter và trình chỉnh sửa GUI/CLI an toàn.

- **Phiên bản:** `3.0.0` (`folia-supported: true`)
- **Thành phần mở rộng:** **55** mechanic / condition / targeter / drop (tiền tố `mx*`, không xung đột định danh gốc)
- **Placeholder:** **30+** placeholder `<mx.*>`
- **Kiểm thử tự động:** **101/101** JUnit 5 tests **PASSED** (OpenJDK `25`)
- **Kiến trúc:** 100% public API, zero-NMS, build sạch hoàn toàn từ Maven

---

## Tính năng nổi bật

### Toán học, Biến & MetaSkill
- Bộ phân tích biểu thức AST an toàn (`ExpressionEngine`) kèm cache LRU, giới hạn độ sâu và xử lý chia cho `0`.
- Hỗ trợ toán vector/góc/xoay (`VectorMathEngine`), biến theo nhiều phạm vi (`VariableStore`, `<key|default>`, `$[...]`), và **30+** placeholder `<mx.*>`.
- MetaSkill cô lập tham số (`mxSkill`, `mxVarSkill`), thực thi động (`mxExec`), tuỳ biến gốc thực thi (`mxOrigin`, `origin=@targeter`).
- **6 mechanic tiện ích** hỗ trợ toán inline trực tiếp: `mxHeal`, `mxPotion`, `mxParticle`, `mxSound`, `mxTeleport`, `mxVelocity`.

### Sát thương Nguyên tố, Scaling & Vật phẩm Động
- Hệ thống nguyên tố tuỳ biến (`mxDamage`, `mxOnDamaged`, `mxDamageHasTag`, `DamageEngine`, `<mx.damage.*>`) với `bonusDamage`, `bonusDamageModifiers`, `tags`, kháng nguyên tố, hấp thụ và chống lặp đệ quy.
- Công thức scale theo đa thế giới và đa chỉ số (`scaling.worlds.*` với ưu tiên `mob > world > global` cho `health`, `damage`, `armor`, `speed`).
- Toán động cho chỉ số mở rộng của mob (`MythicExpansion.DynamicOptions`: `FollowRange`, `KnockbackResistance`, `MovementSpeed`, `Scale`).
- Thuộc tính & component vật phẩm động (`ItemAttributeEngine`, `MythicExpansion.Components`: `CustomModelData`, `MaxStackSize`) và rơi đồ theo biểu thức (`mxDrop`).

### Targeter & 10 Conditional AI Goals
- Bộ targeter lọc điều kiện nội tuyến (`AND`/`OR`/`!`, ngoặc, sắp xếp, giới hạn): `@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound` (cuboid/sphere/cylinder), và wrapper đa năng **`@mxFilter`** (`targeter=`, `conditions=`, `fallback=`, `sudoParent`, `sudoOwner`, `sudoTrigger`, `sort`, `limit`).
- **10 Conditional AI Goals** chạy trực tiếp qua Paper `MobGoals`:
  `mxDoNothing`, `mxFleeIf`, `mxMoveIf`, `mxNearestIf`, `mxGoToIf`, `mxMeleeIf`, `mxArrowIf`, `mxBowIf`, `mxCrossbowIf`, `mxMoveWithinIf`.
- Tối ưu hiệu năng AI kiểu zero-NMS với `AdaptiveAiThrottle` (tự giãn chu kỳ theo khoảng cách người chơi) và `AsyncAiSnapshotExecutor` (worker pool chụp snapshot tính điểm bất đồng bộ).

### Đạn Vật Lý 3D, Projectile, Raytrace & WorldEdit
- `mxBullet`: đạn 3D hiển thị bằng Paper `ItemDisplay` / `TextDisplay` kết hợp raycast bước tick, trọng lực, tỉ lệ scale và skill callback (`onTick`, `onHitEntity`, `onHitBlock`, `onEnd`).
- `mxProjectile` (nảy/bounce, `hitConditions`, `stopConditions`, `blockConditions`), `mxOrbital`, `mxMissile` (homing), `mxChainMissile` (bắn chuỗi kèm falloff).
- `mxRaytrace` / `mxRaytraceTo` (va chạm entity/block, xuyên thấu, headshot).
- Tích hợp tuỳ chọn WorldEdit / FAWE an toàn: `mxPasteSchematic`, `mxWeReplace` (giới hạn số block, bán kính, cooldown).

### Aura Engine v3
- `mxAura`, `mxRemoveAura`, `mxHasAura` hỗ trợ stacks, charges, `terminateConditions`, và **`deep=true`** huỷ đệ quy aura con theo `parentAura`.
- **6 component hiệu ứng:** `GLOW`, `FLY`, `STUN`, `FEAR`, `STAT` (`AttributeModifier` tạm thời), `CHUNK_LOAD`.
- **9 sự kiện hook:** `onAttack`, `onShoot`, `onDeath`, `rebound` (phản đạn), `onBlockBreak`, `onBlockPlace`, `onInteract`, `onLeftClick`, `onChat`, `onPlayerInput`.

### Boss Controller & RPG Class Weapon Engine
- Máy trạng thái giai đoạn Boss (`mxBossPhase`) và bảng đe doạ (`mxBossThreat`).
- Hệ thống vũ khí đa dạng thái cho lớp nhân vật RPG (`mxDash`, `mxForm`, `mxVfx`), hỗ trợ trigger `double-shift` / `hold-shift`, actionbar HUD, tích hợp tuỳ chọn `BetterModel` & `ItemsAdder`.

### Giao diện, Hội thoại & Hệ thống Sáng Tạo
- **Custom YAML Menus (`mxOpenMenu`):** nút bấm chạy skill/lệnh, điều kiện xem/bấm, **lore động theo điều kiện** (`?cond::text`, `lore-sections`) và **tự làm mới khi mở** (`refresh-interval-ticks`).
- **Native MC `26.3` Dialogs (`mxDialog`):** `NOTICE`, `CONFIRMATION`, `MULTI_ACTION`, `DIALOG_LIST`, `SERVER_LINKS`, `body-items`, input `TEXT`/`BOOLEAN`/`NUMBER_RANGE`/`SELECT`, kèm sự kiện Bukkit `MxDialogOpenEvent` & `MxDialogClickEvent`.
- **CommandSkills (`CommandSkillEngine`):** đăng ký slash command động qua Paper `CommandMap` có quyền, cooldown, tham số, tab completion; hỗ trợ **`player-only: false`** để chạy từ console / command block (`@p` hoặc tên người chơi).
- **Cinematic Camera (`mxCamera` / `/mx camera`):** nội suy keyframe (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`) ở chế độ `SPECTATOR`, luôn khôi phục `GameMode` & vị trí khi kết thúc/huỷ/chết/quit/shutdown.
- **Pins & Pin Regions (`mxPin` / `/mx pin`):** lưu bền vững trong `pins.yml`, kèm targeter `@mxEntitiesNearPin` và `@mxBlocksInPinRegion`.
- **GUI & CLI Editor (`/mx`):** duyệt/chỉnh Mob, Item (Display, Material, Lore, Enchants, Attributes, **Stats**, **16 MC 26.3 Item Components**), Spawner; hỗ trợ chỉnh nhanh qua CLI `/mx items edit`; lưu bất đồng bộ kèm backup tự động có dấu thời gian và giữ nguyên trường YAML không xác định.

### Chuyển đổi & Biên dịch Pack
- `/mx convert <packPath>` và `/mx convert compile [packName]`: chuyển đổi không phá huỷ pack YAML sang cú pháp `mx*` (tự động xuất `MIGRATION_REPORT.md` và cập nhật `packinfo.yml` ở bản sao).

### Hỗ trợ Folia
- `SchedulerAdapter` tự động nhận diện runtime **Paper** hoặc **Folia** (`GlobalRegionScheduler`, `RegionScheduler`, `EntityScheduler`, `AsyncScheduler`) và bật sẵn `folia-supported: true` trong `plugin.yml`.

---

## Ví dụ nhanh (YAML)

```yaml
# Đạn vật lý 3D bằng ItemDisplay + sát thương nguyên tố tuỳ biến
FrostBoltSkill:
  Skills:
    - mxBullet{display=ITEM;material=BLUE_ICE;speed=1.8;gravity=0.02;scale=0.6;onHitSkill=FrostBoltHit} @target

FrostBoltHit:
  Skills:
    - mxDamage{amount="12 + <caster.level|1> * 1.5";element=ICE;tags=spell,frost} @target

# Lọc điều kiện nội tuyến cho targeter có sẵn kèm fallback
SmartTargetSkill:
  Skills:
    - mxHeal{amount="6 + <caster.level|1>"} @mxFilter{targeter=@PIR{r=10};conditions="health<20";fallback=@self;limit=3}
```

---

## Yêu cầu hệ thống & Tích hợp tuỳ chọn

- **Server:** Paper hoặc Folia `26.3` (`io.papermc.paper:paper-api:26.3.build.277-stable`)
- **Plugin bắt buộc:** MythicMobs `5.14.0`
- **Java:** OpenJDK `25`
- **Build tool:** Gradle `9.2.1` (Wrapper đi kèm)
- **Tích hợp tuỳ chọn (`softdepend`):** `PlaceholderAPI`, `WorldEdit 7.4+`, `FastAsyncWorldEdit`, `BetterModel`, `ItemsAdder` (tự suy giảm an toàn khi không cài)

---

## Cài đặt nhanh & Lệnh `/mx`

1. Tải hoặc build `releases/MythicExpansion-3.0.0.jar`.
2. Đặt cùng `MythicMobs` (`5.14.0`) vào thư mục `plugins/` trên server Paper/Folia `26.3` (Java `25`).
3. Khởi động server và kiểm tra bằng `/mx version`, `/mx debug`, `/mx debug registry`.

| Lệnh | Chức năng |
|---|---|
| `/mx` | Mở menu GUI chính |
| `/mx menu [list\|<id>] [player]` | Liệt kê & mở Custom YAML Menus |
| `/mx dialog <list\|show <id> [player]>` | Liệt kê & mở Native MC `26.3` Dialogs |
| `/mx cmdskill <list\|reload>` | Quản lý CommandSkills động |
| `/mx camera <list\|play <id> [player]\|stop [player]>` | Điều khiển đường bay cinematic |
| `/mx pin <list\|add <id>\|remove <id>\|region <id> <radius>>` | Quản lý pin & vùng pin |
| `/mx mobs\|items\|spawners <browse\|edit> ...` | Duyệt/sửa Mob, Item, Spawner qua GUI hoặc CLI `/mx items edit <item> <lore\|enchants\|stats\|components> ...` |
| `/mx weapon <list\|give <id> [player]>` | Quản lý RPG Class Weapons |
| `/mx convert <packPath\|compile [packName]>` | Chuyển đổi / biên dịch pack sang cú pháp `mx*` |
| `/mx reload` / `/mx debug [registry]` / `/mx version` | Tải lại cấu hình, chẩn đoán runtime & phiên bản |

---

## Build & Kiểm thử (100% Maven)

```bash
./gradlew clean test jar --no-daemon
```

Artifact sau khi build: `build/libs/MythicExpansion-3.0.0.jar` (bản phát hành: `releases/MythicExpansion-3.0.0.jar`).

---

## Tài liệu & Ví dụ
- [Sổ Tay Wiki & Hướng Dẫn Tiếng Việt](docs/WIKI_HUONG_DAN_TIENG_VIET.md)
- [Master Specification](docs/MythicExpansion_Master_Specification.md)
- [Compatibility Matrix](docs/COMPATIBILITY_MATRIX.md)
- [Behavioral Specifications](docs/BEHAVIORAL_SPECIFICATIONS.md)
- [Administrator Guide](docs/ADMIN_GUIDE.md)
- [Developer Guide](docs/DEVELOPER_GUIDE.md)
- Ví dụ YAML: `examples/mobs/`, `examples/skills/`, `examples/items/`, `examples/drops/`, `examples/conditions/`
