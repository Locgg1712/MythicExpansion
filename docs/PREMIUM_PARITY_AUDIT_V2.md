# Kiểm Toán Đối Chiếu Đầy Đủ: MythicMobs Premium vs MythicExpansion v2.0.0

> **Ngày kiểm toán:** 25/12/2026  
> **Đối tượng đối chiếu:**  
> - Wiki chính thức: [`https://wiki.mythiccraft.io/mythicmobs/Premium-Features`](https://wiki.mythiccraft.io/mythicmobs/Premium-Features) *(cập nhật 19/08/2026)*  
> - Bytecode chính thức: `io.lumine:Mythic-Dist:5.14.0` (**58 class** tham chiếu `MythicBukkit.isVolatile()`)  
> - Mã tham chiếu bổ sung: `libs/MythicMobs-5.13.1-community.1.jar` (**45 file** gọi `isVolatile()`)  
> - Phiên bản MythicExpansion: **`v2.0.0`** (commit `9078b0a`, Paper `26.3.build.277-stable`, OpenJDK `25`, **83/83 unit test PASS**)

> **Nguyên tắc:** MythicExpansion là plugin mở rộng độc lập 100% qua public API của Paper và MythicMobs Free (zero NMS, không sửa JAR gốc, không bypass bản quyền). Vì vậy báo cáo phân biệt rõ **thiếu nhưng làm được bằng public API** và **thiếu do giới hạn kiến trúc**.

---

## 1. Tổng quan & Bảng điểm mức độ phủ

Ký hiệu trạng thái:
- ✅ **Đầy đủ**: Tính năng hoạt động tương đương chức năng qua API `mx*` / `/mx`.
- ⚠️ **Một phần**: Đã có phần lõi nhưng thiếu một số tuỳ chọn/nhánh phụ hoặc cần cú pháp bọc (`mxExec`, `mxSkill`, `mxDamage`).
- ❌ **Còn thiếu**: Chưa triển khai trong `v2.0.0`.
- 🚫 **Ngoài phạm vi plugin**: Đặc quyền dịch vụ/hệ sinh thái hoặc yêu cầu sửa trực tiếp lõi MythicMobs / NMS.

| Nhóm tính năng | Trạng thái | Tỷ lệ / Ghi chú ngắn |
|---|---|---|
| Mechanics độc quyền (`raytrace`, `raytraceTo`, `chainMissile`, `wePaste`, `weReplace`) | ✅ | 5/5 (WorldEdit/FAWE tuỳ chọn runtime) |
| Custom Damage Types, Modifiers, `bonusDamage`, `tags` | ✅ / ⚠️ | Đủ tính năng lõi trong `mxDamage` / `mxOnDamaged` / `mxDamageHasTag` (không mở khoá `damage{element=...}` gốc) |
| Math & Placeholders (Mob, Skill, Item, Drop) | ✅ / ⚠️ | Mạnh ở `mx*`, `mxExec`, `ScalingEngine`, `ItemAttributeEngine`, `mxDrop`; thiếu inline native trên mọi mechanic Free |
| Skill Parameters & `MetaVariableSkill` | ✅ | `mxSkill`, `mxVarSkill`, `ParameterScope` (kế thừa, defaults, ép kiểu an toàn) |
| In-Line Target Conditions | ⚠️ | Đã có `@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound`; thiếu wrapper tổng quát cho 40+ targeter khác + `fallback=` / `sudo*` |
| Projectile `hitConditions`, `stopConditions`, `blockConditions`, `bounce` | ✅ / ⚠️ | Đủ ở `mxProjectile`, `mxMissile`, `mxOrbital`; thiếu `mxBullet` (ItemDisplay/TextDisplay) |
| Conditional AI Goals & Targeters | ⚠️ | **5/10** goal (thiếu 5 goal tấn công/giữ cự ly có điều kiện) |
| `origin=@targeter` trong mọi mechanic | ⚠️ | Hoạt động trong `mxOrigin`, `mxSkill`, `mxProjectile` và qua `mxExec{line="...";origin=@...}` |
| WorldScaling đa thế giới & đa chỉ số | ✅ | `scaling.worlds.<world>` + `mob > world > global` (`health`, `damage`, `armor`, `speed`) |
| Terminable / Aura Engine | ✅ / ⚠️ | `mxAura` có stacks, charges, terminateConditions, `onAttack`/`onShoot`/`onDeath`/`rebound`; thiếu `deep=true` & 10+ aura component khác |
| Custom YAML Menus | ✅ / ⚠️ | `mxOpenMenu` + `/mx menu <id>`; thiếu `IconLoreTemplate` đa điều kiện & `CustomMenuBindingFunction` |
| Native MC 26.3 Dialogs | ✅ / ⚠️ | `mxDialog` + `/mx dialog show` (`NOTICE`, `CONFIRMATION`, `MULTI_ACTION`, `TEXT`/`BOOLEAN`/`NUMBER_RANGE`); thiếu `ItemDialogBody`, `SingleOptionDialogInput`, `DialogListType`, events |
| CommandSkills | ✅ / ⚠️ | `CommandSkillEngine` + `/mx cmdskill` (Paper `CommandMap`, permission, cooldown, params, tab); ưu tiên player-only |
| Browser & Editor GUI / CLI | ⚠️ | Đã có GUI browse/edit Mob, Item (Lore, Enchants, Attributes), Spawner; thiếu Stats editor, CLI quick-edit, MC 26.3 35-button Item Component Editor |
| `AsyncPathfinding` (11 NMS adapter) | ❌ / 🚫 | **Bị cổng `isVolatile()` chặn trong 5.14.0** — không thể tái tạo kiểu zero-NMS từ plugin ngoài |
| `PackImpl` check `MythicMobsPremium` | 🚫 | Kiểm tra nội bộ trong `packinfo.yml` của MythicMobs core |
| Perks Discord / Support / Dev builds / Multi-server / Addons Lumine | 🚫 | Ngoài phạm vi phần mềm |

---

## 2. Đối chiếu chi tiết danh sách chính thức trên Wiki `Premium-Features`

| # | Mục trên Wiki `Premium-Features` | Thành phần MythicExpansion v2.0.0 | Trạng thái | Chi tiết đang có / còn thiếu |
|---|---|---|---|---|
| 1 | **Premium-only mechanics** (`raytrace`, `raytraceTo`, `chain-missile`, `pasteSchematic`, `weReplace`) | `mxRaytrace`, `mxRaytraceTo`, `mxChainMissile` (`mxChain`, `mxCmi`), `mxPasteSchematic`, `mxWeReplace` | ✅ | Đầy đủ cơ chế va chạm entity/block, headshot, xuyên thấu, falloff, giới hạn an toàn WorldEdit/FAWE. |
| 2 | **Custom damage types & damage modifiers** | `mxDamage`, `mxOnDamaged`, `mxDamageHasTag`, `DamageEngine`, `<mx.damage.*>` | ✅ / ⚠️ | Hỗ trợ nguyên tố tuỳ biến, `bonusDamage`, `bonusDamageModifiers`, `tags`, pipeline `ADD → MULTIPLY → resistance → crit → SET → absorption → MIN/MAX`, immunity/loop guard. **Thiếu:** không tự động mở khoá dòng `damage{element=...}` built-in của Free (cần đổi sang `mxDamage` hoặc chạy `/mx convert`). |
| 3 | **Math & Placeholders in Mob attributes** | `ScalingEngine`, `MobScalingListener`, `scaling.mobs.*`, `scaling.worlds.*` | ✅ / ⚠️ | Đã hỗ trợ `health`, `damage`, `armor`, `speed`, biến `base`/`v`, `level`/`l`, `power`, `armor` với độ ưu tiên `mob > world > global`. **Thiếu:** chưa hỗ trợ biểu thức toán học nội tuyến trong `Options.*`, `BossBar.*`, `Modules.*` của mob YAML gốc. |
| 4 | **Math & Placeholders in Most skills** | `ExpressionEngine`, `VariableResolver`, `mxMath`, `mxExec`, `VectorMathEngine`, 30 placeholders `<mx.*>` | ✅ / ⚠️ | Đủ AST parser an toàn, cache LRU, hàm toán/lượng giác/clamp/lerp/if/round(x,d), token vector/góc/bool/duration/color/ternary. **Thiếu:** mechanic built-in của MythicMobs Free không tự hiểu toán inline nếu không bọc qua `mxExec` hoặc dùng `mx*`. |
| 5 | **Math & Placeholders in Item attributes** | `ItemAttributeEngine`, `MythicItemGenerateListener` | ✅ / ⚠️ | Hỗ trợ công thức động & `<item.droplevel>`/`<drop.*>`/`<caster.*>`/`<trigger.*>` qua `MythicMobItemGenerateEvent`. **Thiếu:** chưa xử lý biểu thức động cho các MC 26.3 Item Components mới (`Consumable`, `AttackRange`, `BlocksAttacks`, `DeathProtection`, `Equippable`, v.v.). |
| 6 | **Math & Placeholders in Drop table amounts** | `DropAmountEngine`, `MxMathDrop` (`mxDrop`, `mxMathDrop`, `mxItemDrop`) | ✅ | Đã hỗ trợ `amount` và `chance` động kèm kẹp miền `[min, max]`. |
| 7 | **Skill Parameters** | `mxSkill` (`mxMetaSkill`), `mxVarSkill` (`mxMetaVarSkill`), `ParameterScope` | ✅ | Đầy đủ named params, `defaults="..."`, `inherit=true|false`, cách ly lexical, giới hạn độ sâu 32, ép kiểu an toàn. **Ghi chú:** cần gọi bằng `mxSkill` / `mxVarSkill` thay vì `skill{}` built-in. |
| 8 | **In-Line Target Conditions** | `ConditionExpressionParser`, `TargeterConditionEvaluator`, `@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound` | ⚠️ | Đã hỗ trợ `AND`/`OR`/`!` + ngoặc, sắp xếp, giới hạn số lượng và vùng hình học (`cuboid`/`sphere`/`cylinder`). **Thiếu:** (a) chưa có targeter wrapper tổng quát cho 40+ built-in targeter khác (`@PIR`, `@Cone`, `@Line`, `@Ring`, `@NearestPlayer`, `@ThreatTable`...); (b) thiếu `fallback=` khi targeter chính rỗng; (c) thiếu các cờ `sudoParent`, `sudoOwner`, `sudoTrigger` (có trên `SkillTargeter.java` của 5.13.1/5.14.0). |
| 9 | **On-hit conditions & bounce in projectile skills** | `mxProjectile`, `mxMissile`, `mxOrbital`, `BouncePhysics` | ✅ / ⚠️ | Đầy đủ `bounce`/`bounces`, restitution, retention, `hugSurface`, `hitConditions`, `stopConditions`, `blockConditions`, `inertia`, `immuneDelay`, bộ lọc loại thực thể. **Thiếu:** `BulletMechanic` (đạn 3D bằng `ItemDisplay`/`TextDisplay`/model của 5.13.1+). |
| 10 | **Conditional AI goals/targeters** | `AiAndBossEngine`, `MobAiAttachListener`, 5 Paper `MobGoals` | ⚠️ **(5/10)** | **Đang có (5):** `mxDoNothing`, `mxFleeIf`, `mxMoveIf`, `mxNearestIf`, `mxGoToIf` (+ tự gắn qua `MythicExpansion.AIGoals`). **Còn thiếu (5 goal thật trong 5.14.0 `v26_3/ai/goals/`):** `MeleeAttackConditionalGoal`, `ArrowAttackConditionalGoal`, `BowAttackConditionalGoal`, `CrossbowAttackConditionalGoal`, `MoveWithinConditionalGoal`. |
| 11 | **`origin=@targeter` in any mechanic** | `OriginSpec`, `OriginResolver`, `mxOrigin`, `mxSkill`, `mxProjectile`, `mxExec` | ⚠️ | Chạy đầy đủ trong `mx*` và bất kỳ mechanic Free nào được bọc bằng `mxExec{line="...";origin=@...}` (đủ `FIRST`/`NEAREST`/`FARTHEST`/`RANDOM`/`ALL`, fallback, offset). **Không thể:** sửa trực tiếp parser `SkillMechanic` gốc của Free để dùng không cần `mxExec`. |
| 12 | **Discord role / Premium support / Faster versions / Dev builds / Premium+ multi-server** | — | 🚫 | Đặc quyền dịch vụ từ Lumine, không thuộc phần mềm plugin. |
| 13 | **Unlocking Premium perks in other Mythic addons** (`Crucible`, `RPG`, `Enchants`, `Achievements`, `Dungeons`) | — | 🚫 | Các addon của Lumine kiểm tra trực tiếp `MythicBukkit.isVolatile()` của MythicMobs core. |

---

## 3. Kiểm toán toàn bộ 58 cổng `isVolatile()` trong Bytecode `Mythic-Dist-5.14.0.jar` ("Much more!")

Quét trực tiếp toàn bộ JAR `io.lumine:Mythic-Dist:5.14.0` cho thấy có **58 class** tham chiếu `MythicBukkit.isVolatile()` (tăng 13 class so với `5.13.1` chủ yếu do `AsyncPathfinding` trên 11 NMS adapter, `DialogManager`, và `PackImpl`).

| Nhóm | Class tham chiếu `isVolatile()` trong 5.14.0 | Số class | Trạng thái ở v2.0.0 | Ghi chú chi tiết |
|---|---|---|---|---|
| **Core & Meta** | `MythicBukkit`, `BaseCommand`, `VersionCommand`, `bStats`, `PremiumCondition` | 5 | ✅ / 🚫 | `mxCapable` (`mxPremium`) báo trạng thái module hợp lệ; không giả mạo trạng thái license của MythicMobs. |
| **Pack dependency gate** | `core/packs/PackImpl` | 1 | 🚫 | Kiểm tra `"MythicMobsPremium"` trong dependency của pack (`packinfo.yml`); thuộc core loader của MythicMobs. |
| **WorldScaling** | `core/config/ConfigExecutor` | 1 | ✅ | Đã có `ScalingEngine` + `scaling.worlds.<world>` + đa chỉ số (`health`, `damage`, `armor`, `speed`). |
| **Placeholder Parsers (toán & biến)** | `PlaceholderAngleImpl`, `PlaceholderBooleanImpl`, `PlaceholderDoubleImpl`, `PlaceholderFloatImpl`, `PlaceholderIntImpl`, `PlaceholderLongImpl`, `PlaceholderVectorImpl`, `PolymorphicPlaceholderImpl` | 8 | ✅ / ⚠️ | Bao phủ qua `VariableResolver`, `VectorMathEngine`, `<mx.math.*>`, `<mx.vec.*>`, `<mx.angle.*>`, `<mx.bool.*>`, `<mx.if.*>`, `<mx.duration.*>`, `<mx.color.*>`, `<mx.iter.*>` khi dùng trong `mx*` / `mxExec`. |
| **Skill Core** | `SkillMechanic`, `SkillTargeter`, `SkillExecutor` (`CommandSkillExecutor`) | 3 | ⚠️ | Đã có `mxOrigin`/`mxExec`, `@mx*`, `CommandSkillEngine`. **Thiếu:** `fallback=` & `sudo*` ở targeter, CommandSkill cho console/entity target. |
| **Mechanics lõi** | `ChainMissileMechanic`, `RaytraceMechanic`, `RaytraceToMechanic`, `WEPasteSchematicMechanic`, `WEReplaceMechanic`, `DamagingMechanic`, `MetaSkillMechanic`, `MetaVariableSkillMechanic`, `OrbitalMechanic`, `MissileMechanic$MissileTracker`, `ProjectileMechanic$ProjectileMechanicTracker`, `Projectile`, `TerminableMechanic`, `OpenCustomMenuMechanic`, `ShowDialogMechanic` | 15 | ✅ / ⚠️ | Đã có đầy đủ lớp tương đương `mx*` trong v2.0.0. **Thiếu nhỏ:** `deep=true` trong `mxAura` (`TerminableMechanic`), `ItemDialogBody`/`SingleOptionDialogInput`/`DialogListType` trong `mxDialog`, `IconLoreTemplate`/binding trong `mxOpenMenu`. |
| **Dialog Manager** | `core/dialogs/DialogManager` | 1 | ⚠️ | Đã có `DialogEngine` dùng Paper 26.3 native Dialog API. **Thiếu:** chưa bắn event tuỳ biến `MxDialogOpenEvent` / `MxDialogClickEvent` (tương đương 2 event mới của 5.14.0). |
| **In-Game Browser / Editor Commands** | `MenuCommand`, `MobBrowserMenuCommand`, `ItemBrowserMenuCommand`, `SpawnerBrowserMenuCommand`, `OpenCommand`, `ShowDialogCommand`, `mobs/BrowseCommand`, `mobs/EditCommand`, `items/BrowseCommand`, `items/edit/ItemEditCommand`, `EditLoreCommand`, `EditEnchantsCommand`, `EditStatsCommand` | 13 | ⚠️ | `/mx` đã có GUI browse/edit Mobs, Items (Display, Material, Lore, Enchants, Attributes), Spawners, Custom Menus, Dialogs. **Thiếu:** `EditStatsCommand` (Stats editor), lệnh CLI chỉnh nhanh item (`/mx items edit lore|enchants|stats`), và bộ 35 nút chỉnh **Item Components 26.3**. |
| **Async Pathfinding (NMS)** | `core/volatilecode/<ver>/ai/pathfinding/AsyncPathfinding` trên **11 adapter** (`v1_20_R1`, `v1_20_R3`, `v1_21_R1` → `v1_21_R7`, `v26_1`, `v26_2`, `v26_3`) | 11 | ❌ / 🚫 | **Phát hiện quan trọng từ bytecode 5.14.0:** `AsyncPathfinding` **CÓ** bị cổng `isVolatile()` chặn trong bản 5.14.0 (gồm `AsyncPathFinder`, `AsyncEntityScan`, `AsyncGround/Flying/Water/WallClimberNavigation`, `Workers`). Vì cần thay thế NMS navigator nội bộ của Minecraft nên **không thể** làm đúng nghĩa ở một plugin zero-NMS. |
| **Tổng cộng** | | **58** | | |

---

## 4. Những gì ĐANG CÓ đầy đủ trong MythicExpansion `v2.0.0`

- **38 ComponentDescriptors** đã đăng ký trong [`MythicMobsComponentRegistrar`](../src/main/java/dev/mythicexpansion/core/integration/MythicMobsComponentRegistrar.java) (kiểm chứng không trùng tên built-in MythicMobs).
- **30 Placeholders** trong [`MxPlaceholderRegistrar`](../src/main/java/dev/mythicexpansion/modules/skill/MxPlaceholderRegistrar.java): `<mx.math.*>`, `<mx.param.*>`, `<mx.var.*>`, `<mx.boss.phase|phase_time|topthreat>`, `<mx.damage.last|element|crit|post|tags>`, `<mx.weapon.form|cooldown>`, `<mx.skill.power>`, `<mx.random.uuid>`, `<mx.round.*>`, `<mx.aura.stacks|remaining>`, `<mx.vec.forward|right|up|rotate>`, `<mx.angle.yaw|pitch>`, `<mx.bool.*>`, `<mx.if.*>`, `<mx.duration.*>`, `<mx.color.*>`, `<mx.iter.index|count>`.
- **Mechanics & Conditions chính:** `mxSkill`, `mxVarSkill`, `mxExec`, `mxMath`, `mxOrigin`, `mxDamage`, `mxOnDamaged`, `mxAura`, `mxRemoveAura`, `mxProjectile`, `mxOrbital`, `mxMissile`, `mxChainMissile`, `mxRaytrace`, `mxRaytraceTo`, `mxPasteSchematic`, `mxWeReplace`, `mxAiGoal`, `mxDoNothing`, `mxFleeIf`, `mxMoveIf`, `mxNearestIf`, `mxGoToIf`, `mxOpenMenu`, `mxDialog`, `mxCapable`, `mxExpr`, `mxHasAura`, `mxDamageHasTag`, `mxForm`.
- **Targeters & Drops & Items:** `@mxEntitiesInRadius`, `@mxLocationsInRadius`, `@mxBound`, `mxDrop`, `ItemAttributeEngine`.
- **Lệnh & GUI:** `/mx` (Mob/Item/Spawner browser & editor có backup YAML), `/mx menu <list|<id>>`, `/mx dialog <list|show <id>>`, `/mx cmdskill <list|reload>`, `/mx convert <packPath>`, `/mx weapon <list|give>`, `/mx reload`, `/mx debug [registry]`, `/mx version`.
- **Product Extensions (vượt ngoài Premium core):**
  - Boss Phase State Machine (`mxBossPhase`) & Threat Table (`mxBossThreat`).
  - RPG Class Weapon Engine (`mxDash`, `mxForm`, `mxVfx`, BetterModel & ItemsAdder bridges, double-shift/hold-shift trigger).
  - Pack Converter không phá huỷ (`/mx convert` + `MIGRATION_REPORT.md`).
- **Kiểm chứng:** `83/83` unit test PASS trên OpenJDK 25, JAR `releases/MythicExpansion-2.0.0.jar` chứa `0` entry `io/lumine/`.

---

## 5. Tổng hợp đầy đủ những gì HIỆN ĐANG THIẾU

### 5.1. Thiếu nhưng **CÓ THỂ** xây dựng tiếp bằng Public API

#### Ưu tiên cao (P1 — Nên làm ở `v2.1.0`)
1. **5 Conditional AI Goals còn thiếu của 5.14.0:**
   - `mxMeleeIf` (`MeleeAttackConditionalGoal`)
   - `mxArrowIf` (`ArrowAttackConditionalGoal`)
   - `mxBowIf` (`BowAttackConditionalGoal`)
   - `mxCrossbowIf` (`CrossbowAttackConditionalGoal`)
   - `mxMoveWithinIf` (`MoveWithinConditionalGoal` — giữ khoảng cách min/max so với mục tiêu)
2. **Targeter Wrapper tổng quát & cờ mở rộng:**
   - `@mxFilter{targeter=@...;conditions="...";fallback=@...}` — lọc điều kiện nội tuyến cho **mọi** built-in targeter của MythicMobs Free + hỗ trợ `fallback=` khi rỗng.
   - Hỗ trợ cờ `sudoParent` / `sudoOwner` / `sudoTrigger` khi resolve ngữ cảnh.
3. **Hoàn thiện Dialog Engine (`mxDialog`):**
   - `ItemDialogBody` (hiển thị icon vật phẩm trong dialog).
   - `SingleOptionDialogInput` (dropdown chọn 1 giá trị).
   - `DialogListType` và `ServerLinksType`.
   - Phát sự kiện Bukkit tuỳ biến `MxDialogOpenEvent` và `MxDialogClickEvent` (tương đương 5.14.0).
4. **Hoàn thiện Custom Menu Engine (`mxOpenMenu`):**
   - `IconLoreTemplate` / `IconLoreSection` (ẩn/hiện từng dòng/khối lore theo điều kiện động).
   - `CustomMenuBindingFunction` (bind động dữ liệu sống khi menu đang mở, tự refresh theo chu kỳ).
5. **Hoàn thiện Aura & Terminable Engine (`mxAura`):**
   - Tham số `deep=true` để huỷ đệ quy các skill con/channel liên kết.
   - Các Aura Component còn lại từ 5.13.1+: `Fear`, `Fly`, `Glow`, `Stun`, `Stat`, `ChunkLoad`, `OnBlockBreak`, `OnBlockPlace`, `OnInteract`, `OnLeftClick`, `OnChat`, `OnPlayerInput`.
6. **Item Stats & MC 26.3 Item Components Editor (`/mx items edit`):**
   - Bổ sung editor cho custom stats (tương đương `EditStatsCommand`).
   - Bổ sung lệnh CLI chỉnh nhanh (`lore`, `enchants`, `stats`).
   - Bổ sung GUI chỉnh các **MC 26.3 Item Components** (`Consumable`, `CustomModelData`, `AttackRange`, `BreakSound`, `Durability`, `BlocksAttacks`, `DeathProtection`, `Equippable`, v.v. — tương đương 35 nút trong 5.13.1/5.14.0).

#### Ưu tiên trung bình (P2 — Phù hợp `v2.2.0`)
7. **`BulletMechanic` (`mxBullet`)**: hệ thống đạn 3D hiển thị bằng Paper `ItemDisplay` / `TextDisplay` (hoặc BetterModel).
8. **Cinematic Camera (`mxCamera`)**: camera path theo keyframe + hàm easing (`CameraPath`, `CameraPoint`, `Easing`) cho cutscene.
9. **Pins & Pin Regions (`mxPin`, `@mxEntitiesNearPin`, `@mxBlocksInPinRegion`)**: hệ thống ghim toạ độ và vùng pin trong world kèm lệnh `/mx pin`.
10. **CommandSkill mở rộng**: hỗ trợ thực thi từ console / command block và chỉ định target entity thay vì chỉ player.
11. **Dynamic Math cho Mob `Options.*` / Item Components**: mở rộng `ItemAttributeEngine` và spawn listener cho các trường mở rộng.
12. **Xác minh tương thích Folia**: kiểm tra và chuyển sang `RegionScheduler` / `EntityScheduler` để bỏ giới hạn Paper-only.

### 5.2. Thiếu do **GIỚI HẠN KIẾN TRÚC** (Không sửa JAR / Zero-NMS)
- **Native inline math / `origin=@targeter` không cần `mxExec`:** Bắt buộc phải có `mxExec` hoặc dùng `mx*` vì plugin ngoài không patch được `SkillMechanic` / `Placeholder*Impl` gốc của MythicMobs Free.
- **`AsyncPathfinding` NMS đa luồng (11 adapter `v1_20_R1` → `v26_3`):** Trong 5.14.0 tính năng này bị chặn bởi `isVolatile()`; việc thay thế Pathfinder/Navigator gốc của Minecraft đòi hỏi NMS sâu, trái với nguyên tắc zero-NMS của dự án.
- **`PackImpl` kiểm tra phụ thuộc `MythicMobsPremium`:** Nằm trong bộ nạp pack nội bộ của MythicMobs core.
- **Tự mở khoá tính năng Premium cho addon Lumine khác** (`MythicCrucible`, `MythicRPG`, `MythicEnchants`, `MythicDungeons`, `MythicAchievements`).

### 5.3. Đặc quyền dịch vụ ngoài phần mềm
- Role Discord Premium / Premium+.
- Kênh hỗ trợ ưu tiên / ping developer.
- Truy cập bản cập nhật sớm / dev builds.
- Giấy phép Premium+ cho nhiều server.

---

## 6. Đề xuất lộ trình nâng cấp tiếp theo

| Phiên bản | Mục tiêu trọng tâm | Kết quả kỳ vọng |
|---|---|---|
| **`v2.1.0`** | **Full Conditional AI (10/10)** + **`@mxFilter` wrapper (`fallback`/`sudo`)** + **Dialog nâng cao** (`ItemDialogBody`, `SingleOption`, `DialogList`, events) + **CustomMenu `IconLoreTemplate`** | Đóng gần như toàn bộ khoảng trống P1 có thể làm được qua public API |
| **`v2.2.0`** | **Aura Components 5.13.1** (`deep=true`, `Stun`/`Fear`/`Glow`/`Fly`/`Stat`, input/interact/block hooks) + **Item Stats & MC 26.3 Components Editor** | Nâng parity GUI và hệ thống aura ngang bằng bản 5.14.0 |
| **`v3.0.0`** | **`mxBullet` (Display Entities)** + **`mxCamera` (Cinematics)** + **`mxPin` (Pins/PinRegions)** + **Folia support** | Hoàn thiện nhóm tính năng sáng tạo thế hệ mới của MythicMobs 5.13–5.14 |

---

## 7. Kế hoạch công việc chi tiết tiến tới tương đương chức năng tối đa (100% Public API / Zero-NMS)

> **Ranh giới thiết kế quan trọng:** Hoàn thành toàn bộ danh sách `T-01` → `T-15` bên dưới giúp **MythicMobs Free + MythicExpansion** đạt **~100% tương đương chức năng có thể tái hiện qua public API**. Các chốt kiểm tra nội bộ trong lõi MythicMobs (`PackImpl` trên pack chưa convert, native inline math không qua `mx*`/`mxExec`, NMS `AsyncPathfinding` nội bộ, addon Lumine tự kiểm tra `MythicBukkit.isVolatile()`, và dịch vụ Discord/Support/Dev builds) **cố ý không can thiệp** để giữ đúng nguyên tắc zero-NMS, không sửa JAR gốc và không bypass DRM.

### Phase A — `v2.1.0` (Đóng kín AI, Targeter, Converter & trải nghiệm YAML)

- [x] **`T-01` — Bổ sung 5 Conditional AI Goals còn thiếu (đạt 10/10)**
  - **Package/Class:** `modules/ai/` (`MeleeAttackConditionalGoal`, `ArrowAttackConditionalGoal`, `BowAttackConditionalGoal`, `CrossbowAttackConditionalGoal`, `MoveWithinConditionalGoal`), cập nhật `AiAndBossEngine`, `MobAiAttachListener`, `MythicMobsComponentRegistrar`.
  - **Cú pháp:** `mxMeleeIf`, `mxArrowIf`, `mxBowIf`, `mxCrossbowIf`, `mxMoveWithinIf` (tự gắn được qua `MythicExpansion.AIGoals`).
  - **Kiểm thử JUnit 5:** test khoảng cách min/max (`MoveWithin`), cooldown đánh/bắn, kiểm tra `selfConditions`/`targetConditions`, dọn dẹp khi despawn/chết.

- [x] **`T-02` — Tối ưu hiệu năng AI kiểu Zero-NMS (thay thế hướng tiếp cận `AsyncPathfinding`)**
  - **Package/Class:** `modules/ai/` (worker pool snapshot bất đồng bộ + bộ điều tiết `AdaptiveAiThrottle`).
  - **Cơ chế:** Main thread chụp immutable snapshot vị trí/entity ứng viên → worker pool lọc điều kiện/tính điểm đích bất đồng bộ → apply `mob.getPathfinder().moveTo(...)` trên main thread; tự giãn `goal-tick-interval` khi mob ở xa người chơi.
  - **Khuyến nghị vận hành:** Tài liệu hoá kết hợp với fork tương thích Paper có sẵn async AI/pathfinding ở tầng server core (**Leaf / Petal / Pufferfish DAB / Purpur**).
  - **Kiểm thử JUnit 5:** test giãn tick theo khoảng cách, thread-safety snapshot, huỷ task sạch khi shutdown.

- [x] **`T-03` — Targeter Wrapper tổng quát `@mxFilter`**
  - **Package/Class:** `modules/targeter/MxFilterTargeter.java`, cập nhật `MythicMobsComponentRegistrar`.
  - **Cú pháp:** `@mxFilter{targeter=@...;conditions="...";fallback=@...;sudoParent=false;sudoOwner=false;sudoTrigger=false}`.
  - **Mục tiêu:** Cho phép lọc điều kiện nội tuyến và chuỗi `fallback=` trên **mọi** built-in targeter của MythicMobs Free (`@PIR`, `@Cone`, `@Line`, `@Ring`, `@NearestPlayer`, `@ThreatTable`, v.v.).
  - **Kiểm thử JUnit 5:** test lọc boolean AST, kích hoạt `fallback` khi tập rỗng, chuyển ngữ cảnh `sudo*`.

- [x] **`T-04` — Nâng cấp `PackConverterEngine` (`/mx convert`) xử lý `packinfo.yml` & Source-Pack**
  - **Package/Class:** `modules/converter/PackConverterEngine.java`, `modules/gui/MxCommand.java`.
  - **Cơ chế:** Khi convert pack sang `<packPath>_mx_converted/`, tự động thay phụ thuộc `MythicMobsPremium` → `MythicExpansion` trong `packinfo.yml` của bản đã convert (không đụng bản gốc) và ghi rõ vào `MIGRATION_REPORT.md`; bổ sung chế độ biên dịch từ `source-packs/` → `plugins/MythicMobs/Packs/<ten>_mx/`.
  - **Kiểm thử JUnit 5:** test đổi `packinfo.yml`, bảo toàn file nguồn, kiểm tra bảng ánh xạ mechanic/targeter mới.

- [x] **`T-05` — Bộ mechanic `mx*` phổ biến giảm phụ thuộc `mxExec`**
  - **Package/Class:** `modules/skill/common/` (`MxCommonMechanics` hoặc từng lớp riêng) + cập nhật `PackConverterEngine`.
  - **Cú pháp:** `mxHeal`, `mxPotion`, `mxParticle`, `mxSound`, `mxTeleport`, `mxVelocity` — hỗ trợ trực tiếp toán inline (`$[...]` / biểu thức) và `origin=@targeter` mà không cần bọc `mxExec{line="..."}`.
  - **Kiểm thử JUnit 5:** test parse `MythicLineConfig`, resolve math/origin, fallback an toàn khi giá trị NaN/âm.

### Phase B — `v2.2.0` (Hoàn thiện Dialog, CustomMenu, Aura, Item Editor & CommandSkill)

- [x] **`T-06` — Nâng cấp `DialogEngine` (parity `5.14.0`)**
  - **Package/Class:** `modules/dialog/` (`DialogDefinition`, `DialogEngine`, thêm `events/MxDialogOpenEvent.java`, `events/MxDialogClickEvent.java`).
  - **Mở rộng:** `ItemDialogBody`, `SingleOptionDialogInput` (dropdown), `DialogListType`, `ServerLinksType`, và phát sự kiện Bukkit tuỳ biến khi mở/bấm nút dialog.
  - **Kiểm thử JUnit 5:** test parse YAML cho đủ 3 loại body/input/type mới và xác nhận metadata event.

- [x] **`T-07` — Nâng cấp `CustomMenuEngine`**
  - **Package/Class:** `modules/menu/` (`CustomMenuDefinition`, `CustomMenuEngine`).
  - **Mở rộng:** `IconLoreTemplate` / `IconLoreSection` (ẩn/hiện dòng hoặc khối lore theo điều kiện động) và live binding tự làm mới (`refresh-interval-ticks`) khi menu đang mở.
  - **Kiểm thử JUnit 5:** test lọc điều kiện từng dòng/khối lore và giới hạn an toàn chu kỳ refresh.

- [x] **`T-08` — Mở rộng `AuraEngine` (`deep=true` & các Aura Component `5.13.1`)**
  - **Package/Class:** `modules/aura/` (`AuraEngine`, `MxAuraMechanic`), cập nhật listener trong `MythicExpansionPlugin`.
  - **Mở rộng:** Tham số `deep=true` huỷ đệ quy skill con/channel liên kết; bổ sung các component `Fear`, `Fly`, `Glow`, `Stun`, `Stat`, `ChunkLoad`, `OnBlockBreak`, `OnBlockPlace`, `OnInteract`, `OnLeftClick`, `OnChat`, `OnPlayerInput`.
  - **Kiểm thử JUnit 5:** test huỷ đệ quy `deep=true`, vòng đời stack/charge cho component mới, cleanup khi logout/despawn/death.

- [x] **`T-09` — Item Stats Editor & MC 26.3 Item Components Editor**
  - **Package/Class:** `modules/gui/` (`GuiManager`, `MxCommand`, `SafeYamlPersistence`).
  - **Mở rộng:** Editor custom stats (tương đương `EditStatsCommand`), CLI quick-edit (`/mx items edit lore|enchants|stats`), và GUI chỉnh các MC 26.3 Item Components (`Consumable`, `CustomModelData`, `AttackRange`, `BreakSound`, `Durability`, `BlocksAttacks`, `DeathProtection`, `Equippable`, v.v.).
  - **Kiểm thử JUnit 5:** test validation + ghi YAML bảo toàn trường lạ và tạo backup tự động.

- [x] **`T-10` — Mở rộng `CommandSkillEngine` cho Console / Command Block / Entity Target**
  - **Package/Class:** `modules/command/CommandSkillEngine.java`.
  - **Mở rộng:** Hỗ trợ `player-only: false`, cho phép truyền target entity theo selector/tên người chơi và thực thi an toàn từ console.
  - **Kiểm thử JUnit 5:** test map tham số cho cả console và player sender, cooldown và tab completion.

- [x] **`T-11` — Dynamic Math cho Mob `Options.*` & MC 26.3 Item Components**
  - **Package/Class:** `modules/scaling/MobScalingListener.java`, `modules/item/ItemAttributeEngine.java`.
  - **Mở rộng:** Cho phép biểu thức toán học/placeholder trong các trường số mở rộng của mob options và item components lúc spawn/generate (kèm kẹp miền an toàn).
  - **Kiểm thử JUnit 5:** test biểu thức hợp lệ, lỗi chia 0, clamp min/max.

### Phase C — `v3.0.0` (Hệ thống sáng tạo thế hệ mới `5.13–5.14` & Folia)

- [x] **`T-12` — `mxBullet` (`BulletMechanic` — Đạn 3D Display Entities)**
  - **Package/Class:** `modules/projectile/BulletEngine.java`, `MxBulletMechanic.java`.
  - **Cơ chế:** Dựng đạn bằng Paper `ItemDisplay` / `TextDisplay` (kết hợp BetterModel khi có), dùng chung kiểm tra `hitConditions`/`stopConditions`/`blockConditions` và dọn sạch entity khi hết hạn/shutdown.
  - **Kiểm thử JUnit 5:** test tính toán transform/nội suy vị trí, giới hạn số bullet đồng thời.

- [x] **`T-13` — `mxCamera` (Cinematic Camera Paths)**
  - **Package/Class:** `modules/cinematic/` (`CameraPath`, `CameraPoint`, `Easing`, `CinematicEngine`, `MxCameraMechanic`).
  - **Cơ chế:** Nội suy vị trí & góc quay theo keyframe với các hàm easing (`LINEAR`, `EASE_IN`, `EASE_OUT`, `EASE_IN_OUT`, `CATMULL_ROM`), khoá/khôi phục trạng thái người chơi an toàn khi thoát/chết/quit.
  - **Kiểm thử JUnit 5:** test toán học easing, Catmull-Rom, thứ tự keyframe.

- [x] **`T-14` — `mxPin` (Pins & Pin Regions)**
  - **Package/Class:** `modules/pin/` (`PinStore`, `PinRegion`, `PinCommand`, `MxPinMechanic`, `@mxEntitiesNearPin`, `@mxBlocksInPinRegion`).
  - **Cơ chế:** Lưu/tải pin và vùng pin theo YAML, lệnh `/mx pin add|remove|list|move|region`, targeter lọc thực thể/block trong vùng pin.
  - **Kiểm thử JUnit 5:** test CRUD pin, kiểm tra biên cuboid/sphere/cylinder, world mismatch.

- [x] **`T-15` — Xác minh & Hỗ trợ Folia**
  - **Package/Class:** lớp bọc scheduler (`SchedulerAdapter`) áp dụng cho toàn bộ task định kỳ (`ProjectileEngine`, `AuraEngine`, `OrbitalEngine`, `MissileEngine`, `ChainMissileEngine`, `DialogEngine`, `CustomMenuEngine`, `WeaponTriggerListener`).
  - **Cơ chế:** Tự động phát hiện Folia và điều phối qua `RegionScheduler` / `EntityScheduler` / `GlobalRegionScheduler`, giữ nguyên đường chạy Paper.
  - **Kiểm thử JUnit 5:** test chọn đúng adapter và hợp đồng an toàn luồng.

---

## 8. So sánh kiến trúc: Tự tạo API độc lập (`MythicExpansion mx*`) vs Bản gốc (`MythicMobs Premium`) vs Bản mở khoá không chính thức (`target3`)

| Tiêu chí | `MythicMobs Free` + `MythicExpansion` (tự tạo API `mx*`) | `MythicMobs Premium` (bản gốc Lumine) | `target3` (`5.13.1-community.1` mở khoá sẵn) |
|---|---|---|---|
| **Cơ chế & tính hợp pháp** | **Hợp pháp 100%** — chỉ dùng public API của Paper & MythicMobs Free, không sửa JAR gốc, không bypass DRM | **Hợp pháp 100%** — license chính thức từ Lumine | Bản Premium cũ đã gỡ watermark & hardcode `isVolatile() == true` (vi phạm bản quyền, không phải bản chính thức) |
| **Cú pháp YAML & trải nghiệm viết skill** | Dùng tiền tố `mx*` (hoặc `mxExec` cho mechanic built-in của Free có toán inline/`origin=@targeter`); có `/mx convert` hỗ trợ chuyển đổi tự động | Dùng trực tiếp cú pháp gốc (`damage`, `skill`, `raytrace`, `@EIR`, inline math ở mọi nơi) không cần bọc hay đổi tên | Giống bản gốc ở mốc `5.13.1` (chạy thẳng inline math/origin/`SkillTargeter`) |
| **Tương thích pack tải từ chợ (MCModels / MythicCraft)** | Cần chạy `/mx convert <packPath>` để chuyển sang `mx*` và sửa `packinfo.yml` trên bản sao | Chạy thẳng ngay khi thả vào `plugins/MythicMobs/Packs/` | Chạy được pack viết cho `≤ 5.13.1`; **lỗi/thiếu** với pack dùng tính năng `5.14.0` (`@bound`, `Arrow/Bow/Crossbow/MoveWithin/GoToLocation`, `TickRate`) |
| **Addon Lumine (`Crucible`, `RPG`, `Dungeons`, `Enchants`, `Achievements`)** | Vẫn gọi được skill/mechanic `mx*` từ bên trong file skill, **nhưng không** tự mở khoá cổng `isVolatile()` nội bộ của chính addon | Mở khoá đồng bộ toàn bộ tính năng Premium trên tất cả addon cùng hệ sinh thái | Mở khoá nếu addon chỉ kiểm tra `isVolatile()` và tương thích ABI với `5.13.1` (có thể gãy trên bản mới) |
| **Kiến trúc NMS & độ bền khi nâng Minecraft** | **Zero-NMS** — chỉ dựa vào Paper public API & MythicMobs API; dễ bảo trì và ít gãy khi nâng từ `26.x` lên bản mới hơn | Phụ thuộc **11 NMS adapter** do đội ngũ Lumine tự cập nhật theo từng bản Minecraft | Đóng băng ở `5.13.1` (bytecode đã vá cứng, adapter `v26_3` có sẵn một số no-op như selector/fireworks/skin persistence) |
| **Hiệu năng & `AsyncPathfinding`** | Chưa có NMS `AsyncPathfinding` nội bộ; bù đắp bằng thiết kế async compute (`T-02`) + Adaptive AI Throttling và chạy trên Leaf/Petal/Pufferfish DAB | Có sẵn **`AsyncPathfinding` đa luồng gốc từ `5.14.0`** tích hợp sâu trong 11 NMS adapter | **Không có `AsyncPathfinding`** (`0` class trong JAR `5.13.1`) |
| **Kiểm soát mã nguồn, kiểm thử & bảo mật** | **Kiểm soát 100%** — mã nguồn sạch do dự án tự viết, có `83/83` JUnit 5 test, build tái lập Gradle, `0` class `io/lumine/` đóng gói kèm | Mã nguồn đóng (thương mại), tin tưởng vào nhà phát hành chính thức | Khó kiểm toán toàn bộ (`12.297` class bytecode giữ nguyên từ nguồn JAR gốc chưa xác thực, decompile toàn phần còn lỗi cú pháp) |
| **Tính năng mở rộng riêng (ngoài Premium core)** | Có sẵn **`mxBossPhase`**, **`mxBossThreat`**, **RPG Class Weapon Engine** (`mxDash`, `mxForm`, `mxVfx`, BetterModel & ItemsAdder bridge), **`/mx convert`**, **safe YAML backup** | Không có sẵn các hệ thống tuỳ biến riêng kiểu RPG Weapon Engine / `/mx convert` / Boss Phase state machine | Không có các tính năng riêng của MythicExpansion |
| **Hỗ trợ chính thức & vòng đời cập nhật** | Tự chủ động sửa lỗi & thêm tính năng ngay trong repo; phụ thuộc nhịp cập nhật Paper/MythicMobs Free API | Có Discord Premium, kênh support ưu tiên, dev builds, bản sửa lỗi nhanh từ Lumine | Không có support chính thức; phải tự sửa/vá lại mỗi khi MythicMobs hoặc Minecraft đổi phiên bản |
| **Độ phủ tính năng mốc `5.14.0`** | **Cao & đang mở rộng chủ động** (đã có `@mxBound`, `mxGoToIf`, native MC 26.3 Dialog, WorldScaling đa chỉ số; đóng nốt qua `T-01`→`T-15`) | **100% chuẩn gốc** | **Thiếu toàn bộ phần mới của `5.14.0`**: `AsyncPathfinding`, 5 AI goal mới, `@bound`, `MythicDialogOpen/ClickEvent`, `TickRateMechanic`, `IterationVariableRegistry`, `PackImpl` |

### Gợi ý lựa chọn thực tế
- **Chọn `MythicMobs Free + MythicExpansion`** khi bạn muốn **hợp pháp 100%**, tự kiểm soát mã nguồn/kiểm thử, cần các tính năng mở rộng riêng (Boss Phase/Threat, RPG Weapon Engine, BetterModel/ItemsAdder bridge, `/mx convert`, zero-NMS dễ nâng bản), và chấp nhận dùng cú pháp `mx*` hoặc chạy convert pack.
- **Chọn `MythicMobs Premium` chính thức** khi server thương mại lớn cần chạy thẳng mọi pack chợ không cần convert, dùng sâu hệ sinh thái addon Lumine (`Crucible`/`RPG`/`Dungeons`/`Enchants`), cần `AsyncPathfinding` NMS gốc của `5.14.0`, và cần hỗ trợ chính thức từ Lumine.

---

## 9. Trạng thái hoàn thành (`v3.0.0`)
- **Hoàn thành toàn bộ `15/15` hạng mục (`T-01` → `T-15`)** theo kiến trúc **100% clean-room** (zero-NMS, không sửa JAR gốc, không bypass `isVolatile()`, `0` class `io/lumine/` đóng gói kèm).
- **Artifact phát hành:** `releases/MythicExpansion-3.0.0.jar` (`681K`, SHA-256: `efd4cd3ec62c1dc0e6e1fc0dc416ca04eb000137e0e389e77e152331b836e2ef`).
- **Kiểm thử JUnit 5:** `101/101` test **PASSED** (`BUILD SUCCESSFUL` trên OpenJDK 25 / Gradle 9.2.1 / Paper `26.3.build.277-stable` / `Mythic-Dist:5.14.0`).
- **Manifest:** `version: '3.0.0'`, `folia-supported: true`, `55` component descriptor đã đăng ký (không xung đột tên).

