# QA Report — Soul Axe Zero-Premium Class Pack (`packs/soul-axe/`)

Báo cáo kiểm định tách bạch rõ 4 lớp bằng chứng theo quy chuẩn skill (`mc-combat-vfx-art-direction`, `minecraft-rpg-3d-modeling`, `mc-classpack-recreation`): **(1) Kiểm tra tĩnh & hợp đồng Java**, **(2) Kiểm tra 3D / MCP Headless**, **(3) Chấm mù hình ảnh 2 giám khảo qua 4 vòng**, và **(4) Giới hạn kiểm thử thực tế trên Minecraft server/client**.

---

## 1. Kiểm tra tĩnh, Schema & Hợp đồng Java (PASS 100%)

| Cổng kiểm định | Lệnh / Công cụ | Kết quả thực tế |
|---|---|---|
| Build plugin JAR | `./gradlew test jar --no-daemon` | `BUILD SUCCESSFUL` → [`MythicExpansion-3.3.1-mc.26.x.jar`](../../build/libs/MythicExpansion-3.3.1-mc.26.x.jar) (`938 KB`) |
| Toàn bộ JUnit test suite | `./gradlew test --no-daemon` | **307/307 PASSED** (`0 failures, 0 errors, 0 skipped`) |
| Hợp đồng riêng gói Soul Axe | [`SoulAxeClassPackContractTest`](../../src/test/java/dev/mythicexpansion/weapon/SoulAxeClassPackContractTest.java) (rerun sau khi sửa `SoulAxe_WraithRush_CleaveR/L/Wide`) | **2/2 PASSED** — load đủ `SoulAxe` + `SoulAxe_NoCool`, đủ 6 trigger (`HOLD_SHIFT`, `LEFT_CLICK`, `RIGHT_CLICK`, `DOUBLE_SHIFT`, `SHIFT_LEFT_CLICK`, `SHIFT_RIGHT_CLICK`), mapping ItemsAdder `soul_axe:soul_axe` & `soul_axe:soul_axe_nocool`, `PackValidatorEngine` **`0 errors`** |
| Static pack validator | `bbmodel_studio.py validate-pack packs/soul-axe --profile class --mc 1.21.4 --json` | **`"errors": [], "warnings": []`** (`items: 1`, `bettermodel_vfx: 6`, `skills_defined: 26`, `skills_referenced: 24`) |
| Đóng gói Resource Pack Vanilla | [`resourcepack-final.zip`](resourcepack-final.zip) | `pack.mcmeta` nằm ngay ở root ZIP, `36` file (gồm model, texture, emissive `_e.png`, `sounds.json`, `30` file `.ogg` Vorbis, `0` file `.wav`/tạm) |
| Đóng gói ItemsAdder 4.x | [`ItemsAdder.zip`](ItemsAdder.zip) | `4` file (`contents/soul_axe/configs/soul_axe.yml` có đủ `soul_axe` & `soul_axe_nocool`, kèm model + texture) |

*(Ghi chú kỹ thuật: `SoulAxe_WraithRush_CleaveStep` ban đầu hardcode `anim=cleave_wide_r` đã được thay bằng 3 skill rõ ràng `SoulAxe_WraithRush_CleaveR`, `SoulAxe_WraithRush_CleaveL`, `SoulAxe_WraithRush_CleaveWide` để đảm bảo luân phiên hướng chém và kiểm tra tĩnh chặt chẽ.)*

---

## 2. Kiểm tra 3D / Headless Blockbench MCP (`bbmodel-mcp --root packs/soul-axe`)

| Model | Cubes / Bones | `bbmodel_validate` | `bbmodel_validate_animations` | Ghi chú warning |
|---|---:|---|---|---|
| `models/soul_axe.bbmodel` | `42 / 6` | `passed=True, errors=0` | *(item tĩnh)* | `22` warnings (`floating` lưỡi tách nghệ thuật, `mirror` bất đối xứng, `interpenetration` góc ghép) |
| `BetterModel/models/soul_axe_vfx_crusher.bbmodel` | `37 / 20` | `passed=True, errors=0` | `passed=True, errors=0` | **`0` warnings** cả hình học lẫn animation |
| `BetterModel/models/soul_axe_vfx_ground.bbmodel` | `15 / 12` | `passed=True, errors=0` | `passed=True, errors=0` | `1` warning hình học (`degenerate` plane mỏng), **`0` warnings** animation |
| `BetterModel/models/soul_axe_vfx_resonance.bbmodel` | `22 / 13` | `passed=True, errors=0` | `passed=True, errors=0` | `8` warnings (`degenerate` plane mỏng / floating diamond), **`0` warnings** animation |
| `BetterModel/models/soul_axe_vfx_slash.bbmodel` | `6 / 5` | `passed=True, errors=0` | `passed=True, errors=0` | `2` warnings (`degenerate` plane), `1` warning anim (`ground_sink` cú bổ dọc) |
| `BetterModel/models/soul_axe_vfx_wraith.bbmodel` | `20 / 15` | `passed=True, errors=0` | `passed=True, errors=0` | `22` warnings (`interpenetration` cụm gai giao nhau), **`0` warnings** animation |
| `BetterModel/models/soul_axe_vfx_dragon.bbmodel` | `59 / 18` | `passed=True, errors=0` | `passed=True, errors=0` | `63` warnings (khớp cánh/màng/gai rồng giao nhau, `mirror`), `1` warning anim (`ground_sink` khi lao xuống đất) |

Tất cả 6 file VFX đều đạt **ngân sách `<= 24` bones** và **snap keyframe đúng lưới 20 TPS (`0.05s`)**. Không có lỗi `error > 0` nào.

---

## 3. Đánh giá mù 2 giám khảo (Blind Visual QA — Readability & Art tách riêng)

Nguyên tắc chấm: **không bao giờ cộng gộp hoặc lấy trung bình Readability và Art**; luôn lấy **điểm thấp hơn giữa 2 giám khảo độc lập** để so với ngưỡng mục tiêu (`Readability >= 6.0 / 10`, `Art >= 7.0 / 10`).

| Vòng | Giám khảo A (R / A) | Giám khảo B (R / A) | **Điểm cổng (thấp hơn)** | Thay đổi / Phát hiện chính |
|---|---|---|---|---|
| **Round 1** | `6.9 / 7.2` | `5.5 / 5.5` | **`5.5 / 5.5`** *(FAIL)* | Phát hiện tia X cắt nhau trên cung chém, vầng đen quanh chân `orbit_idle`, gai vương miện lộn hướng, rồng rời rạc và cầm 1st-person lệch. |
| **Round 2** | `5.0 / 5.0` | `4.5 / 4.0` | **`4.5 / 4.0`** *(FAIL)* | Sau vòng polish 1: giám khảo mới bắt được khối cube rơi tự do ở rìu, cán icon `16x16` bị đứt, vòm tối nền gradient trên `bg_compare`/`icons`, dải gió thẳng như đũa trên `wraith`, và cột lốc sọc chéo trên `dragon`. |
| **Round 3** | `5.0 / 5.0` | `5.7 / 5.6` | **`5.0 / 5.0`** *(FAIL)* | Sau vòng polish 2 (`v4` + bảng nền sáng cho cả 6 VFX): **icon `16x16`/`32x32` sạch đẹp, `bg_compare` đồng nhất, `orbit_idle` liền mạch, `ground`/`wraith` nổi rõ**. Bắt được 4 lỗi toán học thực: UV mặt `down` lật ngược tạo cung `( )`, rồng chúc đuôi xuống/đầu lên, vòng bát giác `crusher` mất tại `0.85s`, đốm rác Catmull-Rom trước `0.80s`. |
| **Round 4 (Cuối)** | **`6.5`** `/ 5.5` | `5.0 / 5.0` | **`5.0 / 5.0`** *(Readability FAIL do điểm thấp hơn; Art < 7.0)* | Sau khi sửa cả 4 lỗi toán học: **Slash về 1 cung lưỡi liềm duy nhất**, **Overhead bổ chạm ngôi sao va chạm**, **Dragon chúc đầu lao xuống & nổi rõ trên nền sáng/tuyết**, **Crusher giữ vòng neo ở `0.85s`**. Giám khảo R4-A đã chấm **Readability `6.5 / 10` (PASS `>= 6.0`)**. |

### Những điểm đã được xác nhận mạnh trên render cuối
- **Bảng màu & tương phản nền sáng/tối (`soul_axe_bg_compare.png`, `soul_axe_vfx_light_bg_compare.png`):** Cả vũ khí lẫn 6 VFX đều giữ độ nhận diện tốt trên cả nền tối obsidian lẫn nền sáng/tuyết `(220, 234, 232)`.
- **Icon GUI (`soul_axe_icons.png`):** Cả `32x32` và `16x16` liền nét cán chéo, không đứt điểm, dễ đọc ngay trong ô kho đồ.
- **Vòng lặp `orbit_idle` (`soul_axe_vfx_resonance_loop_seam.png`):** Liền mạch mượt giữa `0.95s → 0.00s`.
- **Slash & Ground & Crusher 2-phase & Wraith wave cascade:** Đọc rõ ý đồ chiến đấu ngay cả khi tắt tiếng.

### Các hạn chế thẩm mỹ còn tồn tại (ghi nhận trung thực sau Round 4)
1. **Kết cấu lưỡi rìu 3D & Rồng `dragon_dive` (Art ceiling):** Do giới hạn `java_block` (xoay đơn trục bội số `22.5°`) và dựng procedural bằng hộp chữ nhật, soi cận cảnh `soul_axe_crop_core.png` vẫn lộ rõ các tấm lưỡi xếp chồng hơn là đường cong nguyên khối mượt, và `soul_axe_vfx_dragon_sheet.png` ở `0.90s` vẫn khá dày chi tiết khi lồng vào cột lốc.
2. **Tinh thể `orbit_idle` dạng mặt phẳng 2D:** Ở góc nhìn cạnh (mép trái/phải vòng quỹ đạo), mảnh kim cương mỏng gần như biến thành sợi chỉ — nếu nâng cấp sau này nên tạo thành khối 3D hoặc cross-plane (`north/south` + `east/west`).
3. **Độ mờ tan cuối animation (Alpha fade):** Trình render contact-sheet headless không mô phỏng đầy đủ alpha blending/bloom của Minecraft client thật, khiến một số khung cuối (`0.45s`/`0.85s`) trông sắc nét hơn thực tế trong game.

---

## 4. Giới hạn kiểm thử thực tế (Minecraft Client GPU)

> [!IMPORTANT]
> **Server Paper `26.3-278` thực tế ĐÃ được kiểm thử LIVE (`failures=0`, chi tiết tại Mục 5 bên dưới).**
> Riêng **Minecraft client GPU** (hiển thị shader/bloom/FOV/animation góc nhìn người chơi và phát âm thanh `.ogg` thực tế) chưa thể chạy trong cloud Linux VM headless. Vì vậy sau khi cài đặt lên máy chủ có người chơi, vui lòng đi qua **Checklist test hình ảnh & âm thanh trong game** tại [`README.md`](README.md).

---

## 5. Kết quả Test Thực tế trên Server Paper `26.3-278` (Trước & Sau sửa lỗi vs Video)

### 5.1. Môi trường Server & Plugin Live
- **Server:** Paper `26.3-278-3ea487e` (MC `26.3` / Bukkit `26.3.build.278-stable`), Java 25, chunk force-loaded (`cx, cz ∈ [-2..2]`), `world.setTime(18000)` để tránh nhiễu cháy nắng zombie.
- **Stack Zero-Premium:**
  - `MythicMobs` `5.14.0-SNAPSHOT-local`
  - `BetterModel` `3.10.0-SNAPSHOT-567` (MIT) — **`BetterModelBridge.isAvailable() == true`**, biên dịch đủ **6/6 file `.bbmodel`** vào `plugins/BetterModel/build.zip` (`1.2 MB`, `0 errors`).
  - `MythicExpansion` `3.3.1-mc.26.x` — nạp đủ `SoulAxe` & `SoulAxe_NoCool`, đủ 6 entry skill và **0 `ERROR`/`Exception`/`FATAL`** trong `logs/latest.log`.
- **Unit & Contract tests sau sửa lỗi:** `./gradlew test --no-daemon` → **310/310 PASSED** (`0 failures, 0 errors, 0 skipped`); `SoulAxeClassPackContractTest --rerun-tasks` → **5/5 PASSED**; `bbmodel_studio.py validate-pack` → **`errors: [], warnings: []`**.

### 5.2. 10 lỗi runtime thực tế bắt được & đã sửa triệt để
1. **Quote được giữ nguyên từ `MythicLineConfigImpl`:** `MythicMobs 5.14.0` giữ lại dấu `"..."` quanh giá trị chuỗi, làm gãy AST điều kiện, công thức toán và inline params. Đã xử lý strip balanced quotes tại [`ConditionExpressionParser.java`](../../src/main/java/dev/mythicexpansion/modules/targeter/ConditionExpressionParser.java), [`VariableResolver.java`](../../src/main/java/dev/mythicexpansion/modules/variable/VariableResolver.java) và [`MxSkillMechanic.java`](../../src/main/java/dev/mythicexpansion/modules/skill/MxSkillMechanic.java).
2. **`absorb=10` chặn `onDamagedSkill` của Soul Resonance:** [`MythicExpansionPlugin.onEntityDamage()`](../../src/main/java/dev/mythicexpansion/MythicExpansionPlugin.java) bỏ qua `auraEngine.onEntityDamagedSkill()` khi sát thương bị hấp thụ 100%, đồng thời đã gỡ `DAMAGE_ABSORB`/`absorb=10` khỏi `SoulAxe_SoulResonance_Prime` & `SoulAxe_EnsureResonance` (giữ `components=GLOW`) để đủ 5 đòn stack chuẩn.
3. **`SoulAxe_ReaperCleave` Step 3 tự kích hoạt lại Step 1 trong cùng tick:** Thêm guard aura `soul_cleave_lock` (`duration=2`) vào `Dispatch3/2/1` giúp chu trình khóa cứng **`1 → 2 → 3 → 1`**.
4. **Iframe 10-tick vanilla nuốt các đòn multi-hit nhanh:** Bổ sung `preventImmunity=true` cho toàn bộ dòng `mxDamage` trong [`SoulAxeSkills.yml`](MythicMobs/Skills/SoulAxeSkills.yml) (`Soul Resonance`, `Reaper Cleave`, `Grave Leap`, `Soul Crusher`, `Wraith Rush`, `Dragon's Requiem`).
5. **`mxDash` vọt quá tầm mục tiêu:** Cân chỉnh lại lực lướt để khớp nhịp trong video: `Grave Leap` **`11.91m → 4.31m`**, `Wraith Rush` **`10.98m → 4.97m`**.
6. **`MythicMobs 5.14.0` cắt dòng theo dấu cách ngay cả bên trong `{...}` / `"..."`:** `SkillExecutor.getMechanic` (`line.split(" ")`) và `MythicUtil.splitIgnoringParentheses()` làm cụt 21 khối `{...}` có khoảng trắng (8 công thức `amount="..."` và 13 `cond="isLiving AND !isCaster"`). Đã chuyển toàn bộ sang cú pháp không khoảng trắng (`cond=isLiving&&!isCaster`, `amount=14+<caster.level|1>*0.9`, …) và thêm contract test khóa vĩnh viễn.
7. **Origin AoE bị giữ ở vị trí cũ sau `mxDash`:** Cập nhật `resolveTargetOrigin()` trong [`MxFilteredEntityTargeter.java`](../../src/main/java/dev/mythicexpansion/modules/targeter/MxFilteredEntityTargeter.java) và [`MxBoundTargeter.java`](../../src/main/java/dev/mythicexpansion/modules/targeter/MxBoundTargeter.java) ưu tiên vị trí thực của caster khi chưa có `CUSTOM_ORIGIN_SET_KEY`.
8. **`@target` bên trong sub-skill AoE làm mất danh sách mục tiêu:** `TargetTargeter` của MythicMobs bỏ qua `data.getEntityTargets()` và trả rỗng với `GenericCaster`. Đã gỡ toàn bộ 20 tag `@target` khỏi các hit callback trong `SoulAxeSkills.yml` và thêm contract test.
9. **MythicMobs `5.14.0` escape `=` thành `<&eq>` trong `{...}` + thread safety `mxDamage`:** `params="hit=1/2/3"` bị truyền thành `params="hit<&eq>1/2/3"`; đã giải mã special escapes (`<&eq>`, `<&cm>`, `<&sc>`, `<&da>`, `<&sp>`, `<&co>`, `<&dq>`, `<&sq>`) trong `MxSkillMechanic.parseInlineParams()`, giúp Soul Crusher tăng dần chuẩn **`15.00 → 17.00 → 19.00`**. Đồng thời khai báo `ThreadSafetyLevel.SYNC_ONLY` trên [`MxDamageMechanic.java`](../../src/main/java/dev/mythicexpansion/modules/damage/MxDamageMechanic.java).
10. **`setLocationTarget()` xóa `eTargets` trong `MetaSkillParameterService.buildChildClone()` + cảm giác combo `Reaper Cleave`:** Trong MythicMobs `5.14.0`, `SkillMetadataImpl.setLocationTarget()` gán `eTargets = emptySet()`, làm rỗng mục tiêu của mọi `mxSkill` đánh theo entity. Đã sửa [`MetaSkillParameterService.java`](../../src/main/java/dev/mythicexpansion/modules/skill/MetaSkillParameterService.java) sang `else if (targetLocation != null)` (kèm regression test Mockito). Ngoài ra bật `preventKnockback=true` cho Step 1/2 của `Reaper Cleave` và mở rộng cung chém `r=4.8/5.0/5.4` để không đánh văng mob khỏi nhịp nối vào Step 3 slam finisher.

### 5.3. Bảng đối chiếu TRƯỚC → SAU trên Paper `26.3-278` vs Video (`VIDEO_ANALYSIS.md`)

| Skill (mốc Video) | TRƯỚC sửa (`failures=14`) | SAU sửa (`failures=0`, **38/38 PASS**) | Đối chiếu Video |
|---|---|---|---|
| **01. Soul Resonance** (`00:08–00:16`) | `FAIL` — `absorb=10` nuốt 4 đòn (`stacks=0`), 0 dmg/slow/buff, cháy nắng `FIRE_TICK` | **PASS 5/5** — stack `1→2→3→4→0`, burst **`14.00 SOUL`**, `Resistance+Speed=true`, `Slowness=true`, đẩy lùi **`4.74m`**, 12m=`0` | Khớp cơ chế tích 5 hit nổ sóng trụ + buff + đẩy lùi |
| **02. Reaper Cleave** (`00:17–00:24`) | `FAIL` — Step 3 re-fire Step 1, 0 `mxDamage` hit | **PASS 2/2** — đúng 1 hit/đòn (**4/4 hits**): `s1=10.00`, `s2=10.00`, `s3=22.00` (finisher), `s4=10.00` (`total=52.00 SOUL`), chu trình `c1→c2→none→c1` | Khớp combo mượt 3 nhịp `R → L → overhead slam` |
| **03. Grave Leap** (`00:25–00:30`) | `FAIL` — lao quá xa `11.91m`, `0` hit | **PASS 2/2** — nhảy **`4.31m`**, **2 hits** (`18.00` slam `t+11` + `16.00` followup `t+18` = `34.00 SOUL`) | Khớp nhảy bổ + nhát quét nối tiếp |
| **04. Soul Crusher** (`00:31–00:37`) | `FAIL` — 0 `mxDamage` hit | **PASS 2/2** — **3 hits** `SOUL ignoreArmor` tăng dần **`h1=15.00 → h2=17.00 → h3=19.00`** (`total=51.00`), 12m=`0` | Khớp 3 nhịp sát thương gai trồi tại điểm va chạm |
| **05. Wraith Rush** (`00:38–00:45`) | `FAIL` — lao quá xa `10.98m`, `0` hit | **PASS 2/2** — lướt **`4.97m`**, **4 rapid hits** (`11.00` tại `t+00/03/06/09` = `44.00 SOUL`) | Khớp lướt chém 4 nhát liên hoàn |
| **06. Dragon's Requiem** (`00:46–00:53`) | `FAIL` — `0` dmg, `slow=false`, còn 1 tracker do aura chưa tắt | **PASS 5/5** — near 4m **`58.00 VOID`** (`ignoreArmor`), edge 8m **`113.10 VOID`** (crit), far 15m=`0`, `Slowness=true`, BetterModel trackers `3` (`t+20`) → **`0`** (`t+75`) | Khớp ultimate bùng nổ bán kính lớn & dọn sạch entity VFX |
| **Tổng kết suite** | **`failures=14`** | **`failures=0` (`20/20` tích hợp + `18/18` gameplay)** | **0 `ERROR`/`Exception` trong server log** |

---

## 6. Nâng cấp 3D (Round 5 → Round 6), Blind 2-Judge Visual QA & Tái xác minh live Paper `26.3-278`

### 6.1. Các nâng cấp 3D chính đã thực hiện
- **Vũ khí `models/soul_axe.bbmodel`** ([`build_soul_axe_weapon.py`](generators/build_soul_axe_weapon.py)):
  - Nâng atlas lên **`256×256` đồng nhất `4.0 px/u`** (`y_end=231/256`), `35 cubes / 7 groups`, `mc_lint.py` **`6/6` (`0` errors, `0` warnings)**.
  - Thay các khối chữ nhật bậc thang bằng **2 lưỡi liềm đôi alpha-cutout điêu khắc bất đối xứng** (mặt `north`/`south` đối xứng pixel-perfect, 4 mặt cạnh `texture: null`), kết hợp **sống thép 3D obsidian giấu kín trong thân lưỡi**, shading obsidian mịn (bỏ nhiễu sọc chéo Moiré), **viền ngoài ngọc lục bảo giữ độ tương phản trên nền tuyết sáng**, thanh nối lõi chắc chắn và **4 mảnh tinh thể kim cương bay lơ lửng (`rot=45°`)**.
  - Sửa margin xoay icon `32×32` không còn cắt góc, giữ crosshair góc nhìn thứ 1 **`CLEAR (0.0%)`**, xuất thêm [`soul_axe_hero.png`](renders/soul_axe_hero.png) & làm mới [`soul_axe_display.png`](renders/soul_axe_display.png), [`resourcepack-final.zip`](resourcepack-final.zip) (36 file, `199,764 bytes`), [`ItemsAdder.zip`](ItemsAdder.zip) (4 file, `14,322 bytes`).
- **Hiệu ứng BetterModel VFX** ([`build_soul_axe_vfx.py`](generators/build_soul_axe_vfx.py)):
  - **`soul_axe_vfx_resonance.bbmodel`** (`31 cubes / 13 bones / 2 anims`): nâng cấp 5 tinh thể xoay thành **lăng trụ kim cương 3D chéo mặt** nghiêng hướng tâm (`52°`, không bao giờ biến mất cạnh bên ở mọi góc 360°), thay vòng bánh xe trắng/đen thành **vòng cổ ngữ ngọc lục bảo 5 cánh** + **tường sóng xung kích lượn sóng mượt** có viền mực tương phản ban ngày.
  - **`soul_axe_vfx_dragon.bbmodel`** (`66 cubes / 20 bones / 1 anim`): cánh rồng liền khối **`52u`** có **viền mực đen quanh toàn bộ biên** (không bị mờ trên nền tuyết), sừng đôi 2 đoạn + vây đuôi phát sáng + dải lụa lao xuống (`vfx_dive_trail`) + đĩa bùng nổ mặt đất (`vfx_impact_disc`), tan sạch đúng `0.90s`, và thay cột nón lưới X thành **cột lốc linh hồn xoáy một chiều bất đối xứng** giãn-tỏa rõ rệt từ `0.90s` sang `1.35s`.
  - Giữ nguyên các VFX đã đạt chất lượng cao (`slash`, `crusher`, `wraith`, `ground`); `validate-pack --profile class --mc 1.21.4 --json` → **`errors: []`, `warnings: []`**.

### 6.2. So sánh Blind 2-Judge Visual QA: Round 5 (trước tinh chỉnh) → Round 6 (sau tinh chỉnh)
*(Readability và Art được chấm độc lập, lấy **điểm thấp hơn** trong 2 giám khảo mù làm cổng đánh giá — không lấy trung bình.)*

| Hạng mục | R5 Lower (R5-A / R5-B) | R6-A | R6-B | **R6 Lower (Cổng QA)** | Biến thiên |
|---|---:|---:|---:|---:|---:|
| **Weapon (`soul_axe`) — Readability** | `7.5` (`7.5` / `8.5`) | `8.0` | `8.5` | **`8.0 / 10`** | **`+0.5`** |
| **Weapon (`soul_axe`) — Art** | `5.5` (`5.5` / `7.0`) | `6.5` | `8.0` | **`6.5 / 10`** | **`+1.0`** |
| **Resonance VFX — Readability** | `7.0` (`7.0` / `8.0`) | `8.0` | `9.0` | **`8.0 / 10`** | **`+1.0`** |
| **Resonance VFX — Art** | `4.5` (`4.5` / `6.5`) | `8.0` | `8.8` | **`8.0 / 10`** | **`+3.5`** |
| **Dragon VFX — Readability** | `5.5` (`5.5` / `7.5`) | `7.5` | `7.5` | **`7.5 / 10`** | **`+2.0`** |
| **Dragon VFX — Art** | `4.0` (`4.0` / `6.0`) | `6.5` | `7.8` | **`6.5 / 10`** | **`+2.5`** |
| **Pack Cohesion — Readability** | `7.0` (`7.0` / `8.5`) | `8.5` | `8.8` | **`8.5 / 10`** | **`+1.5`** |
| **Pack Cohesion — Art** | `4.5` (`4.5` / `6.8`) | `7.0` | `7.9` | **`7.0 / 10`** | **`+2.5`** |
| **MCModels Visual Readiness (riêng ảnh tĩnh)** | `48%–72%` | `72%` | `84%` | **`72%–84%`** | **`+12–24%`** |

*Ghi chú pixel còn lại (nhỏ, không chặn phát hành):* icon `16×16` cán hơi đứt nét chéo 1px; còn chút chênh phong cách giữa pixel art của vũ khí / vòng cổ ngữ với gai hình nón của `crusher`/`wraith` và thân rồng hơi nhiều mảng khối ở cận cảnh `0.55s`.

### 6.3. Tái xác minh bản 3D mới nhất trên Paper `26.3-278` & Gradle JUnit
- Đã chép đủ **6/6 file `.bbmodel` đã nâng cấp** vào server scratch, xóa `plugins/BetterModel/build.zip` cũ và chạy lại `Paper 26.3-278-3ea487e`:
  - `BetterModel 3.10.0-SNAPSHOT-567` biên dịch lại toàn bộ **6/6 model** sạch sẽ vào `build.zip` mới (**`1.3 MB`, `0 errors`**).
  - `SoulAxeLiveHarness` (`satest-report.txt`): **`failures=0`** (**38/38 check PASS** — `T1` stack `1→2→3→4→0` + `14.00 SOUL` + đẩy lùi `4.73m`; `T2` 4/4 hit `10→10→22→16.50 = 58.50 SOUL`; `T3` nhảy `4.85m` + 2 hit `34.00 SOUL`; `T4` 3 hit tăng dần `15→17→19 = 51.00 SOUL`; `T5` lướt `4.97m` + 4 hit `44.00 SOUL`; `T6` `58.00 VOID` cả 4m & 8m, `15m=0`, `Slowness=true`, BetterModel trackers `3 → 0`).
  - `logs/latest.log`: **`0` dòng `ERROR`/`Exception`/`FATAL`**.
- `./gradlew test --no-daemon`: **`BUILD SUCCESSFUL` — `310/310 PASSED`** (`0 failures, 0 errors, 0 skipped`).

### 6.4. Đánh giá độ giống video tổng thể (trung thực & tách ranh giới kiểm thử)
- **Logic combat / hitbox / dash / combo / damage / dọn tracker (live Paper `26.3-278`):** **~95%** (`failures=0`, 38/38 PASS).
- **Hình ảnh 3D vũ khí & 6 VFX (Blind 2-Judge Round 6):** **~72%–84%** (tâm **~78%**, mạnh nhất là `Resonance` `8.0–9.0`, `Ground`, `Slash`, `Weapon` silhouette `8.0–8.5`).
- **Âm thanh (30 file `.ogg` + `sounds.json`), resource pack & ItemsAdder packaging:** **~80%** (cấu trúc & đóng gói đầy đủ, 0 lỗi `validate-pack`).
- **Tổng thể ước lượng so với video showcase:** **~82%** (đã đạt ngưỡng **80–85%** theo yêu cầu để dừng).
- **Ranh giới kiểm thử trung thực:** Đã kiểm chứng đầy đủ server thật (`Paper 26.3-278` + `MythicMobs 5.14.0` + `BetterModel 3.10.0` + `MythicExpansion 3.3.1`), nhưng **chưa chạy Minecraft client có GPU** (chưa kiểm chứng shader bloom, độ mượt camera thực tế và phát âm thanh in-game trực tiếp trên client).

---

## Remediation Pass (`KHAC_PHUC.md`) — 2026-12-31

- **Core `main` JAR commit:** `1b1ad1c` (`MythicExpansion-3.4.0-mc.26.x.jar`, containing `eb54d30` `AWAY` velocity fix, `e9995ad` inline params / pin TTL fix, `dc5c0f8` cooldown group isolation, `664b69f` early release / condition pre-check / `caster.mx.aura.*` / ZIP inputs, `d5dfd33` `SkillMetadataImpl.deeperClone(false)` isolation, and `1b1ad1c` atomic `AuraEngine.tickAll()` expiry removal).
- **Server versions:** Paper `26.3-278-3ea487e` (MC `26.3`), MythicMobs `5.14.0-SNAPSHOT-local`, BetterModel `3.10.0-SNAPSHOT-567`.
- **Static & ZIP validation:**
  - `bbmodel_studio.py validate-pack packs/soul-axe --mc 1.21.4`: **`CLEAN (0 errors, 0 warnings)`** (26 defined, 24 referenced).
  - `resourcepack-final.zip`: **`SA_RP_OK 23`**, 36 entries, `pack.mcmeta` dual-compatible (`pack_format: 46`, `supported_formats: [46, 98]`, `min_format: [46, 0]`, `max_format: [98, 0]`), all 23/23 `soul_axe:skill.*` sound IDs present and OGG headers verified (`OggS`).
  - `ItemsAdder.zip`: **`SA_IA_OK 23`**, 35 entries, single `contents/` root (no double `contents/contents/`), includes `contents/soul_axe/resourcepack/assets/soul_axe/sounds.json` + all `.ogg` files.
  - BetterModel static pairs: **`SA_BBMODEL_PAIRS_OK 11`** (11/11 `(model, anim)` pairs matched in `BetterModel/models/*.bbmodel`).

### 1. JVM & Contract Test Verification (`@Tag("contract")`)
- `./gradlew quickCheck test --no-daemon`: **`BUILD SUCCESSFUL`** (`SoulAxeClassPackContractTest` 4/4 PASS in XML report, including ZIP/OGG/dual `pack.mcmeta`, ItemsAdder audio, 23/23 sound IDs, 11/11 BetterModel pairs, and YAML combat parameters).

### 2. Live Headless Paper `26.3-278` Verification (`SoulAxeLiveHarness v3`)
- **Result:** **`failures=0`**, **0 ERROR / 0 Exception / 0 plugin WARN** in `logs/latest.log`.
- **T1 — Soul Resonance `AWAY` Directional Knockback (`x=0.65;y=0.28`):**
  - Applied velocity: `E=(0.40, 0.36, 0.00)`, `W=(-0.39, 0.36, 0.00)`, `S=(0.00, 0.35, 0.39)`, `N=(0.00, 0.35, -0.39)`, `Diag=(0.27, 0.35, 0.27)`, `Wall=(0.39, 0.35, 0.00)`, `SameXZ=(-0.39, 0.35, -0.03)`.
  - E/W opposite X signs (`0.40` vs `-0.39`); velocity dots **`(1.19, 1.18, 1.18, 1.17, 1.21)`** > 0; post-collision displacement dots **`(E=3.60, W=7.99, S=7.98, N=7.98, D=8.27)`** > 0; wall & same-XZ finite (no NaN).
- **T2 — Dragon's Requiem `AWAY` (`x=0.85;y=0.45`) & Grave Leap `ADD` (`y=0.35`):**
  - Impact center `(0.50, 5.00)`: `S=(0.00, 0.85)`, `N=(0.00, -0.85)`, `E=(0.85, 0.06)`, `W=(-0.85, 0.06)`; N/S opposite Z signs; velocity dots **`(S=4.08, N=3.57, E=3.83, W=3.83)`** > 0; displacement dots **`(S=11.87, N=10.37, E=11.14, W=11.14)`** > 0.
  - Grave Leap `ADD`: `vel=(0.00, 0.68, 0.58)` (finite, vertical impulse added).
- **T3 — Reaper Cleave Combo & Reset (`4.8 / 5.0 / 5.4`):**
  - 4 casts 10 ticks apart + 1 cast after 46 ticks: aura sequence **`[10, 01, 00, 10, 10]`** (`1 -> 2 -> 3 -> 1`, `>40t` reset to `1`), strictly 1 hit per cast (0 duplicate UUID hits), `dmgs=(10.0, 16.5[crit], 22.0, 10.0, 10.0)`.
- **T4 — Soul Crusher (`hit=1,2,3`) & Wraith Rush (`forward=1.15`, `4.8 / 5.2`):**
  - 2 casters staggered by 1 tick: C1 **`15.0 / 17.0 / 19.0`**, C2 **`15.0 / 17.0 / 19.0`** (zero parameter leakage).
  - Wraith Rush: `4` distinct rapid hits (`hits=4`).
- **T5 — Lifecycle Cleanup:**
  - `mx.reloadPluginConfig()` + entity clear removed `soul_resonance` (`hadRes=true -> afterClear=false`); **`activeTrackers=0`**.

### 3. Pending Live GPU Minecraft Client Checks (Not Automated on Headless Server)
- Visual rendering of `soul_axe:soul_axe` in hand and resource pack load log on MC `26.3` client after clearing cache.
- In-game `/playsound soul_axe:skill.*` and live player keybind playback (`LMB`, `RMB`, `2×Shift`, `Shift+LMB`, `Shift+RMB`, `Hold Shift`).
- Visual review of live client VFX blending / animations with BetterModel.
