# MythicExpansion (`mc/1.21`)

> **Nhánh bảo trì chuyên biệt cho Minecraft `1.21.x` (`Java 21`).**
> Đây là phiên bản tách riêng cho Paper / Folia **`1.21.11`** (tương thích **`1.21.4` – `1.21.11`**). Quá trình phát triển tính năng mới tiếp tục ở nhánh `main` (mục tiêu MC `26.x+` / Java `25`).

**MythicExpansion `v3.3.1-mc.1.21.11`** là plugin mở rộng **độc lập, module hoá, zero-NMS** dành cho **Paper / Folia `1.21.11` (`1.21.4`–`1.21.11`)**, hoạt động song hành cùng **MythicMobs `5.14.0`** để mang lại bộ công cụ toàn diện cho server RPG: biểu thức toán học & biến theo phạm vi, sát thương nguyên tố kèm khiên & audit log có giới hạn bộ nhớ, đạn vật lý 3D, chain projectile tự dẫn theo dõi UUID & đổi mục tiêu giữa đường, raytrace 3D DDA tách bước hạt khỏi va chạm, **10 AI Goals có điều kiện**, Boss Phase & Threat Table, Encounter isolation, RPG Class Weapon Engine, Aura v3.1, Custom YAML Menus phân trang & animation, Native Minecraft `1.21.7+` Dialogs có validation & wizard (tự fallback chat trên `1.21.4`–`1.21.6`), CommandSkills, Cinematic Camera Catmull-Rom spline, Pins đa hình học, Pack Validator đồng bộ schema vũ khí & Converter kèm dry-run preview, lớp tương thích runtime, Engine Profiler (`p50`/`p95`/`p99`/`targets`) & TPS Guard, và trình chỉnh sửa GUI/CLI an toàn.

- **Phiên bản:** `3.3.1-mc.1.21.11` (`api-version: '1.21'`, `folia-supported: true` — kiểm chứng 100% định tuyến qua `SchedulerAdapter`)
- **Bytecode / JVM:** **Java `21`** (class major version `65`)
- **Tương thích MC `1.21.x`:** Một file JAR duy nhất chạy trên Paper / Folia **`1.21.11`** (đầy đủ 100%), **`1.21.7`–`1.21.10`** (~99%, `AttackRange` tự bỏ qua nếu thiếu), **`1.21.5`–`1.21.6`** và **`1.21.4`** (Native Dialog fallback chat Adventure, Data Component mới tự fallback `ItemMeta`). Không hỗ trợ `1.21.0`–`1.21.3`.
- **Thành phần mở rộng:** **55** mechanic / condition / targeter / drop (tiền tố `mx*`, không xung đột định danh gốc)
- **Placeholder:** **30** class `@MythicPlaceholder` chuẩn mới (`GenericPlaceholder<String>`, 0 cảnh báo API cũ)
- **CI tự động:** GitHub Actions (`.github/workflows/ci.yml`) trên nhánh `mc/1.21` (Java `21`, Paper `1.21.11-R0.1-SNAPSHOT` & `1.21.8-R0.1-SNAPSHOT`) kiểm tra JAR sạch & bytecode `<= 65`
- **Kiến trúc:** 100% public API, zero-NMS, build sạch hoàn toàn từ Maven

---

## Tính năng nổi bật

### Tương thích Đa phiên bản (`dev.mythicexpansion.core.compat`)
- `McVersion`: phân tích chính xác chuỗi `1.21.x` (`isMc121Family()`, `isSupported121Branch()`) và CalVer `26.x`.
- `ServerPlatformProfile` (`/mx debug compat`): tự nhận diện phiên bản MC, `Paper`/`Folia`, phiên bản `MythicMobs`, `DataComponentTypes`, `NativeDialog`, `MobGoals`, `DisplayEntity`, `RegistryAccess` khi khởi động.
- `DataComponentBridge`: dò phản chiếu (reflection-probed) đủ **16 Data Components** kèm fallback `ItemMeta` an toàn nếu bản `1.21.x` cụ thể thiếu field mới.
- `AttributeCompat`: ánh xạ alias chuẩn và dò động qua Paper `RegistryAccess`.
- `NativeDialogAdapter`: cô lập hoàn toàn API `io.papermc.paper.dialog.*` để `DialogEngine` tự suy giảm về chat Adventure trên Paper `1.21.4`–`1.21.6` hoặc khi thiếu Dialog native.
- `ItemsAdderBridge`: hỗ trợ fallback an toàn cho Paper `1.21.4` khi chưa có `ItemMeta#hasCustomModelDataComponent()`.

### Toán học, Biến & MetaSkill
- Bộ phân tích biểu thức AST an toàn (`ExpressionEngine`) kèm cache LRU, giới hạn độ sâu và xử lý chia cho `0`.
- Hỗ trợ toán vector/góc/xoay (`VectorMathEngine`), biến theo nhiều phạm vi (`VariableStore`, `<key|default>`, `$[...]`), và **30+** placeholder `<mx.*>`.
- MetaSkill cô lập tham số (`mxSkill`, `mxVarSkill`), thực thi động (`mxExec`), tuỳ biến gốc thực thi (`mxOrigin`, `origin=@targeter`).
- **6 mechanic tiện ích** hỗ trợ toán inline trực tiếp: `mxHeal`, `mxPotion`, `mxParticle`, `mxSound`, `mxTeleport`, `mxVelocity`.

### Sát thương Nguyên tố, Scaling & 16 MC `26.x` Data Components
- Hệ thống nguyên tố tuỳ biến (`mxDamage`, `mxOnDamaged`, `mxDamageHasTag`, `DamageEngine`, `<mx.damage.*>`) với `bonusDamage`, `bonusDamageModifiers`, `tags`, kháng nguyên tố, hấp thụ và chống lặp đệ quy.
- Công thức scale theo đa thế giới và đa chỉ số (`scaling.worlds.*` với ưu tiên `mob > world > global` cho `health`, `damage`, `armor`, `speed`).
- Toán động cho chỉ số mở rộng của mob (`MythicExpansion.DynamicOptions`: `FollowRange`, `KnockbackResistance`, `MovementSpeed`, `Scale`).
- Áp dụng trực tiếp **16 MC `26.x` Data Components** (`ItemAttributeEngine` → `DataComponentBridge`, `MythicExpansion.Components`):
  `CustomModelData`, `MaxStackSize`, `MaxDamage`, `Unbreakable`, `EnchantmentGlintOverride`, `Consumable`, `AttackRange`, `BreakSound`, `BlocksAttacks`, `DeathProtection`, `Equippable`, `Tool`, `Weapon`, `HideTooltip`, `Rarity`, `FireResistant`.
- Rơi đồ theo biểu thức (`mxDrop`).

### Targeter & 10 Conditional AI Goals
- Bộ targeter lọc điều kiện nội tuyến (`AND`/`OR`/`!`, ngoặc, sắp xếp, giới hạn): `@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound` (cuboid/sphere/cylinder), và wrapper đa năng **`@mxFilter`** (`targeter=`, `conditions=`, `fallback=`, `sudoParent`, `sudoOwner`, `sudoTrigger`, `sort`, `limit`).
- **10 Conditional AI Goals** chạy trực tiếp qua Paper `MobGoals`:
  `mxDoNothing`, `mxFleeIf`, `mxMoveIf`, `mxNearestIf`, `mxGoToIf`, `mxMeleeIf`, `mxArrowIf`, `mxBowIf`, `mxCrossbowIf`, `mxMoveWithinIf`.
- Tối ưu hiệu năng AI kiểu zero-NMS với `AdaptiveAiThrottle` (tự giãn chu kỳ theo khoảng cách người chơi) và `AsyncAiSnapshotExecutor` (worker pool chụp snapshot tính điểm bất đồng bộ).

### Đạn Vật Lý 3D, Projectile, Raytrace & WorldEdit
- `mxBullet`: đạn 3D hiển thị bằng Paper `ItemDisplay` / `TextDisplay` kết hợp raycast bước tick, trọng lực, tỉ lệ scale, **giới hạn đồng thời toàn cục** (`maxActiveBullets`), điều kiện **`hitConditions`/`stopConditions`/`blockConditions`**, tuỳ chọn gắn **BetterModel VFX** (`betterModel=`), và skill callback (`onTick`, `onHitEntity`, `onHitBlock`, `onEnd`).
- `mxProjectile` (nảy/bounce, `hitConditions`, `stopConditions`, `blockConditions`), `mxOrbital`, `mxMissile` (homing), `mxChainMissile` (bắn chuỗi kèm falloff).
- `mxRaytrace` / `mxRaytraceTo` (va chạm entity/block, xuyên thấu, headshot).
- Tích hợp tuỳ chọn WorldEdit / FAWE an toàn: `mxPasteSchematic`, `mxWeReplace` (giới hạn số block, bán kính, cooldown, định tuyến qua `SchedulerAdapter`).

### Aura Engine v3.1
- `mxAura`, `mxRemoveAura`, `mxHasAura` hỗ trợ stacks, charges, `terminateConditions`, và **`deep=true`** huỷ đệ quy aura con theo `parentAura`.
- **10 component hiệu ứng:** `GLOW`, `FLY`, `STUN`, `FEAR`, `STAT` (`AttributeModifier` tạm thời), `CHUNK_LOAD`, **`INVISIBLE`**, **`INVULNERABLE`**, **`SILENCE`**, **`DAMAGE_ABSORB`** (`absorb=`).
- **10 sự kiện hook:** `onAttack`, `onShoot`, `onDeath`, `rebound` (phản đạn), `onBlockBreak`, `onBlockPlace`, `onInteract`, `onLeftClick`, `onChat`, `onPlayerInput`, và **`onDamagedSkill`**.

### Boss Controller & RPG Class Weapon Engine
- Máy trạng thái giai đoạn Boss (`mxBossPhase`) và bảng đe doạ (`mxBossThreat`).
- Hệ thống vũ khí đa dạng thái cho lớp nhân vật RPG (`mxDash`, `mxForm`, `mxVfx`), hỗ trợ trigger `double-shift` / `hold-shift`, actionbar HUD, tích hợp tuỳ chọn `BetterModel` & `ItemsAdder`.

### Giao diện, Hội thoại & Hệ thống Sáng Tạo
- **Custom YAML Menus (`mxOpenMenu`):** nút bấm chạy skill/lệnh, điều kiện xem/bấm, **lore động theo điều kiện** (`?cond::text`, `lore-sections`), **tự làm mới khi mở** (`refresh-interval-ticks`), **phân trang** (`page`, `page-action: next|prev|page:<n>`, an toàn chống đụng slot giữa các trang), **animation icon** (`frames`), và **`click-sound`**.
- **Native MC `26.x` Dialogs (`mxDialog`):** `NOTICE`, `CONFIRMATION`, `MULTI_ACTION`, `DIALOG_LIST`, `SERVER_LINKS`, `body-items`, input `TEXT`/`BOOLEAN`/`NUMBER_RANGE`/`SELECT`, **kiểm tra dữ liệu đầu vào** (`min-length`, `max-length`, `regex`), **chuyển bước wizard** (`next-dialog`), kèm sự kiện Bukkit `MxDialogOpenEvent` & `MxDialogClickEvent` và fallback chat tự động.
- **CommandSkills (`CommandSkillEngine`):** đăng ký slash command động qua Paper `CommandMap` có quyền, cooldown, tham số, tab completion; hỗ trợ **`player-only: false`** để chạy từ console / command block (`@p` hoặc tên người chơi).
- **Cinematic Camera (`mxCamera` / `/mx camera`):** nội suy keyframe (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, **`CATMULL_ROM`** spline) kèm **`look-at`**, kích hoạt **`sound` / `title` / `subtitle` / `skill`** theo keyframe ở chế độ `SPECTATOR`, luôn khôi phục `GameMode` & vị trí khi kết thúc/huỷ/chết/quit/shutdown.
- **Pins & Pin Regions (`mxPin` / `/mx pin`):** lưu bền vững trong `pins.yml`, hỗ trợ hình dạng **`CUBOID` / `SPHERE` / `CYLINDER`**, lệnh `move` / `tp` / `info`, kèm targeter `@mxEntitiesNearPin` và `@mxBlocksInPinRegion`.
- **GUI & CLI Editor (`/mx`):** duyệt/chỉnh Mob, Item (Display, Material, Lore, Enchants, Attributes, **Stats**, **16 MC `26.x` Item Components**), Spawner; hỗ trợ chỉnh nhanh qua CLI `/mx items edit`; lưu bất đồng bộ kèm backup tự động có dấu thời gian và giữ nguyên trường YAML không xác định.

### Chuyển đổi & Biên dịch Pack
- `/mx convert preview <packPath>`: xem trước dry-run chỉ đọc (không tạo/sửa file) kèm thống kê thay đổi và cảnh báo rà soát thủ công.
- `/mx convert <packPath>` và `/mx convert compile [packName]`: chuyển đổi không phá huỷ pack YAML sang cú pháp `mx*`, tự động tách các khối `CustomMenus:` / `Dialogs:` / `Cinematics:` sang `extracted/<kind>/`, xuất `MIGRATION_REPORT.md` và cập nhật `packinfo.yml` ở bản sao.

### Hỗ trợ Folia 100%, Profiler & TPS Guard
- **100% định tuyến qua `SchedulerAdapter`** (`GlobalRegionScheduler`, `RegionScheduler`, `EntityScheduler`, `AsyncScheduler`) và bật sẵn `folia-supported: true` trong `plugin.yml` — được bảo vệ tự động bởi `ArchitectureGuardTest`.
- **`EngineProfiler` (`/mx debug perf`):** ring buffer 64 mẫu đo `avg` / `p50` / `p95` / `p99` / `max` (µs), `targets` và `alloc` cho từng engine kèm chỉ báo TPS Guard (`computeThrottleMultiplier`, `shouldShedLoad`).

---

## Ví dụ nhanh (YAML)

```yaml
# Đạn vật lý 3D bằng ItemDisplay + điều kiện lọc + BetterModel VFX + sát thương nguyên tố
FrostBoltSkill:
  Skills:
    - mxBullet{display=ITEM;material=BLUE_ICE;speed=1.8;gravity=0.02;scale=0.6;betterModel=frost_lance_vfx;hitConditions="!dead";stopConditions="distance>38";onHitSkill=FrostBoltHit} @target

FrostBoltHit:
  Skills:
    - mxDamage{amount="12 + <caster.level|1> * 1.5";element=ICE;tags=spell,frost} @target

# Khiên hấp thụ sát thương + phản chiêu khi bị đánh
AegisWard:
  Skills:
    - mxAura{name=aegis_shield;duration=200;interval=20;components=GLOW,DAMAGE_ABSORB;absorb=30;onDamagedSkill=AegisCounter} @self
```

Xem thêm 6 bộ ví dụ đầy đủ tại:
- [`examples/skills/v3_advanced_mechanics.yml`](examples/skills/v3_advanced_mechanics.yml)
- [`examples/mobs/v3_boss_10_ai_goals.yml`](examples/mobs/v3_boss_10_ai_goals.yml)
- [`examples/menus/v3_paginated_animated_menu.yml`](examples/menus/v3_paginated_animated_menu.yml)
- [`examples/dialogs/v3_wizard_dialog.yml`](examples/dialogs/v3_wizard_dialog.yml)
- [`examples/cinematics/v3_spline_intro.yml`](examples/cinematics/v3_spline_intro.yml)
- [`examples/items/v3_mc26_components_item.yml`](examples/items/v3_mc26_components_item.yml)

---

## Yêu cầu hệ thống & Tích hợp tuỳ chọn

- **Server:** Paper hoặc Folia **`1.21.11`** (tương thích **`1.21.4`–`1.21.11`**; đã kiểm chứng trên `1.21.11-R0.1-SNAPSHOT` và `1.21.8-R0.1-SNAPSHOT`)
- **Plugin bắt buộc:** MythicMobs `5.14.0`
- **Java:** OpenJDK **`21`**
- **Build tool:** Gradle `9.2.1` (Wrapper đi kèm)
- **Tích hợp tuỳ chọn (`softdepend`):** `PlaceholderAPI`, `WorldEdit 7.3.19+`, `FastAsyncWorldEdit`, `BetterModel`, `ItemsAdder` (tự suy giảm an toàn khi không cài)

---

## Cài đặt nhanh & Lệnh `/mx`

1. Tải `MythicExpansion-3.3.1-mc.1.21.11.jar` từ mục **Assets** tại [Release v3.3.1-mc.1.21.11](https://github.com/Locgg1712/MythicExpansion/releases/tag/v3.3.1-mc.1.21.11).
2. Đặt cùng `MythicMobs` (`5.14.0`) vào thư mục `plugins/` trên server Paper/Folia `1.21.4`–`1.21.11` (Java `21`).
3. Khởi động server và kiểm tra bằng `/mx version`, `/mx validate`, `/mx debug`, `/mx debug compat`, `/mx debug registry`, `/mx debug perf`.

| Lệnh | Chức năng |
|---|---|
| `/mx` | Mở menu GUI chính |
| `/mx menu [list\|<id>] [player]` | Liệt kê & mở Custom YAML Menus |
| `/mx dialog <list\|show <id> [player]>` | Liệt kê & mở Native MC `1.21.7+` Dialogs (fallback chat trên `1.21.4`–`1.21.6`) |
| `/mx cmdskill <list\|reload>` | Quản lý CommandSkills động |
| `/mx camera <list\|play <id> [player]\|stop [player]>` | Điều khiển đường bay cinematic |
| `/mx pin <list\|add <id>\|remove <id>\|move <id>\|tp <id>\|info <id>\|region <id> <radius> [cuboid\|sphere\|cylinder]>` | Quản lý pin & vùng pin đa hình học |
| `/mx mobs\|items\|spawners <browse\|edit> ...` | Duyệt/sửa Mob, Item, Spawner qua GUI hoặc CLI `/mx items edit <item> <lore\|enchants\|stats\|components> ...` |
| `/mx weapon <list\|give <id> [player]>` | Quản lý RPG Class Weapons |
| `/mx convert <preview <packPath>\|<packPath>\|compile [packName]>` | Xem trước dry-run, chuyển đổi & biên dịch pack sang cú pháp `mx*` |
| `/mx validate [path]` | Kiểm tra chỉ đọc YAML, ID trùng, tham chiếu skill, điều kiện lọc & công thức trước khi nạp |
| `/mx scaling preview <mobType> <level> [world]` | Xem trước chỉ số mob theo cấp (kể cả cấp 1) và thế giới kèm lớp quy tắc áp dụng |
| `/mx reload` / `/mx debug [registry\|perf\|compat]` / `/mx version` | Tải lại cấu hình, chẩn đoán runtime, hiệu năng engine (`p50`/`p95`/`p99`/`targets`), tương thích & phiên bản |

---

## Build và kiểm thử

Xem [kiểm thử sớm và so sánh trước/sau refactor](docs/KIEM_THU_SHIFT_LEFT.md) cùng [hướng phát triển MythicExpansion trên Paper](docs/HUONG_PHAT_TRIEN.md).

- `./gradlew quickCheck --continuous` chạy lại các ca hồi quy khi sửa Java hoặc cấu hình mẫu.
- `./gradlew test jacocoTestReport mutationTest` chạy toàn bộ test, đo độ phủ và kiểm tra khả năng phát hiện thay đổi sai trong bốn lớp lõi.
- `python3 tools/refactor_guard.py save` lưu mốc trước khi rút gọn code. Sau khi sửa, chạy `python3 tools/refactor_guard.py compare` để đối chiếu.

```bash
# Build mặc định (Paper 1.21.11-R0.1-SNAPSHOT, Java 21)
./gradlew clean test jar --no-daemon

# Kiểm thử với phiên bản Paper 1.21.x khác
./gradlew clean test -PpaperApiVersion=1.21.8-R0.1-SNAPSHOT --no-daemon
```

Artifact sau khi build: `build/libs/MythicExpansion-3.3.1-mc.1.21.11.jar` (bản phát hành được tự động build & gắn kèm trong mục **Assets** tại [Release v3.3.1-mc.1.21.11](https://github.com/Locgg1712/MythicExpansion/releases/tag/v3.3.1-mc.1.21.11) bởi `.github/workflows/release.yml`).

---

## Tài liệu & Ví dụ
- [Sổ Tay Wiki & Hướng Dẫn Tiếng Việt](docs/WIKI_HUONG_DAN_TIENG_VIET.md)
- [Master Specification](docs/MythicExpansion_Master_Specification.md)
- [Compatibility Matrix](docs/COMPATIBILITY_MATRIX.md)
- [Behavioral Specifications](docs/BEHAVIORAL_SPECIFICATIONS.md)
- [Administrator Guide](docs/ADMIN_GUIDE.md)
- [Developer Guide](docs/DEVELOPER_GUIDE.md)
- Ví dụ YAML: `examples/mobs/`, `examples/skills/`, `examples/items/`, `examples/drops/`, `examples/conditions/`, `examples/menus/`, `examples/dialogs/`, `examples/cinematics/`
