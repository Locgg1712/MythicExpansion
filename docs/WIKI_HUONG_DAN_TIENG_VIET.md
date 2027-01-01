# MythicExpansion — Sổ Tay Wiki & Hướng Dẫn Sử Dụng (Tiếng Việt)

> **Phiên bản mục tiêu:** MythicMobs Free **5.14.0** (baseline ổn định) · Paper **26.3** · Java **25**  
> **Nguyên tắc:** Triển khai độc lập 100% qua public API của MythicMobs và Paper (không sửa JAR gốc, không bypass bản quyền, không ghi đè định danh built-in — mọi thành phần dùng tiền tố `mx*`).

---

## Mục Lục

1. [Tổng Quan & Cài Đặt](#1-tổng-quan--cài-đặt)
2. [Lệnh & Quyền (`/mx`)](#2-lệnh--quyền-mx)
3. [Biểu Thức Toán Học (`mxMath`)](#3-biểu-thức-toán-học-mxmath)
4. [Biến, Placeholder & Ký Tự Đặc Biệt](#4-biến-placeholder--ký-tự-đặc-biệt)
5. [MetaSkill Nâng Cao & Tham Số (`mxSkill`)](#5-metaskill-nâng-cao--tham-số-mxskill)
6. [Tùy Chỉnh Gốc Thực Thi (`mxOrigin` & `origin=@targeter`)](#6-tùy-chỉnh-gốc-thực-thi-mxorigin--origintargeter)
7. [Targeter Có Điều Kiện & Vùng Hình Học (`@mxBound`)](#7-targeter-có-điều-kiện--vùng-hình-học-mxbound)
8. [Điều Kiện Mở Rộng (`mxExpr`, `mxCapable`)](#8-điều-kiện-mở-rộng-mxexpr-mxcapable)
9. [Sát Thương Nguyên Tố & Aura Chỉnh Sát Thương (`mxDamage`, `mxOnDamaged`)](#9-sát-thương-nguyên-tố--aura-chỉnh-sát-thương-mxdamage-mxondamaged)
10. [Công Thức Scale Mob (`scaling.*`)](#10-công-thức-scale-mob-scaling)
11. [Thuộc Tính Vật Phẩm Động & Bảng Rơi Đồ Động (`mxDrop`)](#11-thuộc-tính-vật-phẩm-động--bảng-rơi-đồ-động-mxdrop)
12. [Đạn Nảy (`mxProjectile`), Đạn Chuỗi (`mxChainMissile`) & Tia Raytrace (`mxRaytrace` / `mxRaytraceTo`)](#12-đạn-nảy-mxprojectile-đạn-chuỗi-mxchainmissile--tia-raytrace-mxraytrace--mxraytraceto)
13. [Tích Hợp WorldEdit / FAWE (`mxPasteSchematic`, `mxWeReplace`)](#13-tích-hợp-worldedit--fawe-mxpasteschematic-mxwereplace)
14. [AI Có Điều Kiện & Hệ Thống Boss (`mxAiGoal`, `mxBossPhase`, `mxBossThreat`)](#14-ai-có-điều-kiện--hệ-thống-boss-mxaigoal-mxbossphase-mxbossthreat)
15. [Trình Chỉnh Sửa GUI An Toàn (`/mx`)](#15-trình-chỉnh-sửa-gui-an-toàn-mx)
16. [Xử Lý Sự Cố & Câu Hỏi Thường Gặp (FAQ)](#16-xử-lý-sự-cố--câu-hỏi-thường-gặp-faq)

---

## 1. Tổng Quan & Cài Đặt

### Yêu cầu hệ thống
| Thành phần | Phiên bản tối thiểu / đã xác minh | Bắt buộc? |
|---|---|---|
| Server | Paper `26.3` | Bắt buộc |
| Java | OpenJDK `25` | Bắt buộc |
| MythicMobs Free | `5.14.0` | Bắt buộc |
| PlaceholderAPI | `2.11.6+` | Tùy chọn |
| WorldEdit / FAWE | `7.4.6+` | Tùy chọn |

### Cài đặt nhanh
1. Đặt `MythicMobs` (bản Free `5.14.0`) và `MythicExpansion-2.0.0.jar` vào thư mục `plugins/`.
2. Khởi động lại server (không dùng `/reload`).
3. Kiểm tra trạng thái hoạt động bằng lệnh `/mx version` và `/mx debug registry`.
4. Chỉnh giới hạn an toàn và công thức scale trong `plugins/MythicExpansion/config.yml`, sau đó chạy `/mx reload`.
5. Các thư mục nội dung mới của **v2.0.0** tự động sinh file mẫu ở lần khởi động đầu: `menus/`, `dialogs/`, `commands/`.

---

## 2. Lệnh & Quyền (`/mx`)

Alias lệnh chính: `/mx`, `/mythicexpansion`.

| Lệnh | Quyền | Mô tả |
|---|---|---|
| `/mx` hoặc `/mx menu` | `mythicexpansion.gui.menu` | Mở menu GUI chính |
| `/mx menu list` / `/mx menu <id> [player]` | `mythicexpansion.gui.custommenu` | Liệt kê / mở Custom Menu YAML (`mxOpenMenu`) |
| `/mx dialog list` / `/mx dialog show <id> [player]` | `mythicexpansion.dialog` | Liệt kê / hiển thị Dialog native MC 26.3 (`mxDialog`) |
| `/mx cmdskill list` / `/mx cmdskill reload` | `mythicexpansion.cmdskill` | Liệt kê / tải lại các CommandSkill (`mxCommandSkill`) |
| `/mx convert <packPath>` | `mythicexpansion.convert` | Chuyển đổi pack YAML Premium sang `mx*` (không phá huỷ file gốc) |
| `/mx mobs browse [từ_khóa]` | `mythicexpansion.gui.mobs.browse` | Duyệt, tìm kiếm, phân trang MythicMobs |
| `/mx mobs edit <tên_mob>` | `mythicexpansion.gui.mobs.edit` | Mở trình chỉnh sửa YAML an toàn cho Mob |
| `/mx items browse [từ_khóa]` | `mythicexpansion.gui.items.browse` | Duyệt, tìm kiếm MythicItems |
| `/mx items edit <tên_item>` | `mythicexpansion.gui.items.edit` | Chỉnh sửa Display, Material, Lore từng dòng, Enchant, Attribute |
| `/mx spawners browse [từ_khóa]` | `mythicexpansion.gui.spawners.browse` | Duyệt, tìm kiếm, dịch chuyển tới MythicSpawners |
| `/mx spawners edit <tên_spawner>` | `mythicexpansion.gui.spawners.edit` | Chỉnh sửa thuộc tính spawner có kiểm tra hợp lệ |
| `/mx reload` | `mythicexpansion.reload` | Tải lại và kiểm tra `config.yml`, weapons, menus, dialogs, cmdskills |
| `/mx debug` | `mythicexpansion.debug` | Xem tích hợp, cache AST, menus, dialogs, cmdskills, projectile/aura |
| `/mx debug registry` | `mythicexpansion.debug` | Liệt kê toàn bộ Compatibility Registry (trạng thái parity 5.14.0) |
| `/mx version` | `mythicexpansion.use` | Xem phiên bản plugin và môi trường mục tiêu |

> **Tính năng mới nổi bật v2.0.0:** `mxOpenMenu`, `mxDialog` (native MC 26.3), `mxCommandSkill`, `mxDamage` (`bonusDamage`, `bonusDamageModifiers`, `tags`) + `mxDamageHasTag`, `mxProjectile` (`stopConditions`, `blockConditions`), `mxGoToIf` (goal AI thứ 5), WorldScaling theo world & đa chỉ số (`armor-equation`, `speed-equation`), `mxVarSkill`, placeholder `<mx.if.*>`/`<mx.duration.*>`/`<mx.color.*>`/`<mx.iter.index|count>`/`<mx.damage.tags>`, và `mxAura` (`onAttackSkill`, `onShootSkill`, `onDeathSkill`, `rebound`).

> Quyền tổng quản trị: `mythicexpansion.*` (mặc định: `op`).

---

## 3. Biểu Thức Toán Học (`mxMath`)

Bộ máy toán học của MythicExpansion sử dụng **recursive-descent parser có whitelist** (không dùng JavaScript `eval`), tích hợp bộ đệm AST dạng LRU và bảo vệ chống biểu thức quá dài, lồng quá sâu, vượt giới hạn phép tính hoặc chia cho 0.

### Toán tử & Độ ưu tiên (từ cao xuống thấp)
1. Ngoặc đơn `(...)`
2. Lũy thừa `^` (kết hợp phải: `2^3^2 = 512`)
3. Dấu một ngôi `+`, `-`
4. Nhân, chia, chia lấy dư `*`, `/`, `%`
5. Cộng, trừ `+`, `-`

### Danh sách hàm & hằng số hỗ trợ
| Tên | Cú pháp | Mô tả |
|---|---|---|
| Hằng số | `pi`, `e` | $\pi \approx 3.14159$, $e \approx 2.71828$ |
| Cơ bản | `abs(x)`, `sqrt(x)`, `cbrt(x)`, `pow(a,b)`, `exp(x)`, `sign(x)` | Trị tuyệt đối, căn bậc 2/3, lũy thừa, $e^x$, dấu |
| Làm tròn | `floor(x)`, `ceil(x)`, `round(x)`, `round(x, dec)` | Hỗ trợ làm tròn 1 tham số hoặc theo số chữ số thập phân |
| Lượng giác | `sin`, `cos`, `tan`, `asin`, `acos`, `atan`, `atan2(y,x)`, `rad`/`to_radians`, `deg`/`to_degrees` | Hàm lượng giác an toàn (tự kẹp miền `asin`/`acos`) |
| Logarit | `log(x)` / `ln(x)`, `log10(x)` | Log tự nhiên và log cơ số 10 (trả `0` nếu $x \le 0$) |
| So sánh & nội suy | `min(a,b,...)`, `max(a,b,...)`, `clamp(x,lo,hi)`, `lerp(a,b,t)`, `if(cond,a,b)` | `if` chọn `a` khi `|cond| > 0`, ngược lại chọn `b` |
| Ngẫu nhiên | `rand()`, `rand(lo,hi)`, `random()`, `random(lo,hi)` | Sinh số thực ngẫu nhiên trong $[0,1)$ hoặc $[lo,hi)$ |

### Mechanic `mxMath` (alias: `mxExprVar`)
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `var` | `variable`, `name` | Tên biến cần lưu (bắt buộc) | `""` |
| `scope` | `s` | Phạm vi lưu: `caster`, `target`, `global` | `caster` |
| `expr` | `expression`, `value`, `v` | Biểu thức toán học (hỗ trợ placeholder) | `"0"` |
| `type` | `t` | Kiểu lưu: `double`, `float`, `int` | `double` |
| `default` | `fallback` | Giá trị dự phòng nếu lỗi | `0.0` |

```yaml
TinhSatThuong:
  Skills:
    - mxMath{var=dmg;scope=caster;expr="round((25 + <caster.level|1> * 4.5) * 1.2, 1)";type=double} @self
    - mxDamage{amount="<caster.var.dmg>";element=FIRE} @target
```

---

## 4. Biến, Placeholder & Ký Tự Đặc Biệt

### Phạm vi Placeholder hỗ trợ
| Cú pháp | Ý nghĩa |
|---|---|
| `<caster.*>` / `<caster.var.*>` | Thuộc tính (`level`, `power`, `hp`, `health`, `mhp`, `hppct`, `damage`, `armor`, `x/y/z`, `stance`, `faction`, `mobtype`) hoặc biến đã lưu trên caster |
| `<target.*>` / `<target.var.*>` | Thuộc tính và biến trên target (`distance`, `hp`, `hppct`, `x/y/z`...) |
| `<trigger.*>` / `<trigger.var.*>` | Thuộc tính và biến của thực thể kích hoạt sự kiện |
| `<skill.*>` / `<param.*>` / `<mx.param.*>` | Tham số MetaSkill từ `ParameterScope` độc lập và `skill.power` |
| `<item.droplevel>` (alias `<item.level>`) | Cấp độ mob/drop khi sinh MythicItem |
| `<drop.level>`, `<drop.amount>`, `<drop.bias>` | Ngữ cảnh bảng rơi đồ (DropTable) |
| `<global.*>` / `<mx.var.*>` | Biến toàn cục |
| `<key\|mặc_định>` | Giá trị dự phòng khi khóa chưa tồn tại |
| `$[biểu_thức]` | Đánh giá toán học nội tuyến ngay trong chuỗi |
| `<mx.math.<expr>>` | Placeholder MythicMobs trả kết quả biểu thức |
| `<mx.round.<val>,<dec>>` | Làm tròn theo số thập phân |
| `<mx.skill.power>` | Trả về `power` của skill hiện tại |
| `<mx.random.uuid>` / `<random.uuid>` | Sinh UUID ngẫu nhiên |
| `<mx.boss.phase>`, `<mx.boss.phase_time>`, `<mx.boss.topthreat>` | Trạng thái phase, thời gian phase và mục tiêu threat cao nhất của boss |
| `<mx.damage.last>`, `<mx.damage.post>`, `<mx.damage.element>`, `<mx.damage.crit>` | Thông tin đòn đánh MythicExpansion gần nhất lên thực thể |

### Bảng Ký Tự Đặc Biệt (Escape Tokens)
Dùng khi cần chèn dấu `,`, `;`, `=`, `:` vào chuỗi/tham số mà không làm hỏng bộ phân tích dòng cấu hình YAML của MythicMobs:

| Token | Ký tự | Token | Ký tự | Token | Ký tự |
|---|---|---|---|---|---|
| `<&co>` | `:` | `<&cm>` | `,` | `<&sc>` | `;` |
| `<&eq>` | `=` | `<&sp>` | dấu cách | `<&nl>` | xuống dòng |
| `<&sq>` | `'` | `<&dq>` | `"` | `<&da>` | `-` |
| `<&lb>` | `[` | `<&rb>` | `]` | `<&lc>` | `{` |
| `<&rc>` | `}` | `<&bs>` | `\` | `<&fs>` | `/` |
| `<&ss>` | `§` | `<&nm>` | `#` | `<&heart>` / `<&skull>` | `♥` / `☠` |

---

## 5. MetaSkill Nâng Cao & Tham Số (`mxSkill`)

Alias: `mxSkill`, `mxMetaSkill`.  
Cô lập hoàn toàn ngữ cảnh tham số (`ParameterScope`, độ sâu tối đa 32 tầng) — kỹ năng con **không bao giờ** làm rò rỉ hay ghi đè tham số của kỹ năng cha.

### Thứ tự ưu tiên tham số
1. Tham số được truyền tường minh (`params="..."`) — cao nhất
2. Tham số kế thừa từ skill cha (khi `inherit=true`)
3. Giá trị mặc định khai báo (`defaults="..."`) — thấp nhất

| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `skill` | `s` | Tên MetaSkill cần gọi (hỗ trợ placeholder) | `""` |
| `params` | `parameters`, `p` | Danh sách `key=value` cách nhau bởi dấu phẩy | `""` |
| `defaults` | `defaultParams`, `d` | Danh sách mặc định `key=value` nếu cha/caller không truyền | `""` |
| `inherit` | `inheritParams` | Có kế thừa tham số từ skill cha hay không | `true` |
| `origin` | `origintype` | Gốc thực thi mới (`CASTER`, `CASTER_EYE`, `TARGET`, `TARGET_EYE`, `EXPLICIT`, `CURRENT` hoặc **`@targeter`**) | `""` |
| `originMode` | `originSelect`, `om` | Khi `origin=@targeter` trả nhiều vị trí: `FIRST`, `NEAREST`, `FARTHEST`, `RANDOM`, `ALL` | `FIRST` |
| `onEmptyOrigin` | `emptyOrigin` | Khi targeter rỗng: `FALLBACK_CURRENT`, `FALLBACK_CASTER`, `CANCEL` | `FALLBACK_CURRENT` |
| `sameWorld` | `requireSameWorld` | Loại bỏ vị trí khác world với caster | `false` |
| `ox`, `oy`, `oz` | `xOffset`, `yOffset`, `zOffset` | Độ lệch tọa độ thế giới (hỗ trợ biểu thức) | `0` |
| `forward`, `side`, `up` | `forwardOffset`, `sideOffset`, `upOffset` | Độ lệch cục bộ theo hướng nhìn | `0` |

```yaml
GoiSkillCon:
  Skills:
    - mxSkill{
        skill=NoiNoNguyenTo;
        params="dmg=<caster.level|1>*12,element=LIGHTNING";
        defaults="radius=6,element=FIRE";
        inherit=true;
        origin=@mxEntitiesInRadius{r=18;conditions=isPlayer};
        originMode=ALL;
        onEmptyOrigin=CANCEL;
        sameWorld=true
      } @self

NoiNoNguyenTo:
  Skills:
    - mxDamage{amount="<mx.param.dmg>";element="<mx.param.element>"} @mxEntitiesInRadius{r=<mx.param.radius>;conditions=isLiving}
```

---

## 6. Tùy Chỉnh Gốc Thực Thi (`mxOrigin` & `origin=@targeter`)

Alias: `mxOrigin`, `mxSetOrigin`.  
Cập nhật trực tiếp `origin` cho chuỗi mechanic phía sau (được tôn trọng bởi `mxProjectile`, `mxRaytrace`, `mxRaytraceTo`, `mxChainMissile`).

| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `type` | `origin`, `mode` | `CASTER`, `CASTER_EYE`, `TARGET`, `TARGET_EYE`, `EXPLICIT`, `CURRENT`, hoặc `@targeter` (ví dụ `@target`, `@PIR{r=10}`) | `CASTER` |
| `originMode` | `select`, `om` | `FIRST`, `NEAREST`, `FARTHEST`, `RANDOM` | `FIRST` |
| `onEmptyOrigin` | `emptyOrigin` | `FALLBACK_CURRENT`, `FALLBACK_CASTER`, `CANCEL` | `FALLBACK_CURRENT` |
| `sameWorld` | `requireSameWorld` | Yêu cầu cùng thế giới | `false` |
| `x`, `y`, `z` | `ox`, `oy`, `oz` | Tọa độ tường minh (với `EXPLICIT`) hoặc offset thế giới | `0` |
| `forward`, `side`, `up` | `f`, `s`, `u` | Độ lệch cục bộ theo yaw/pitch | `0` |

---

## 7. Targeter Có Điều Kiện & Vùng Hình Học (`@mxBound`)

### 7.1 `@mxEntitiesInRadius` (alias: `@mxFiltered`, `@mxEIR`)
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `radius` | `r` | Bán kính tìm kiếm (hỗ trợ biểu thức, tối đa 128) | `16` |
| `conditions` | `cond`, `c` | Biểu thức điều kiện nội tuyến hỗ trợ `AND`/`&&`, `OR`/`\|\|`, `!`/`NOT`, `(...)` | `""` |
| `limit` | `max` | Số mục tiêu tối đa (1..256) | `64` |
| `sort` | `s` | `nearest`, `farthest`, `lowest_health`, `highest_health`, `none` | `nearest` |
| `includeCaster` | `self` | Có bao gồm người thi triển không | `false` |

### 7.2 `@mxLocationsInRadius` (alias: `@mxLIR`)
Lọc vị trí theo điều kiện địa hình (`solid`, `air`/`passable`, `liquid`/`inwater`, `block:<MATERIAL>`, `world:<tên>`, `inBiome:<biome>`, `distance<op>N`, `x/y/z<op>N`).

### 7.3 `@mxBound` (alias: `@mxBounds`) — Vùng hình học chuẩn 5.14.0
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `shape` | `type`, `s` | Hình dạng: `cuboid`, `sphere`, `cylinder` | `cuboid` |
| `x1`, `y1`, `z1`, `x2`, `y2`, `z2` | — | Tọa độ 2 góc đối diện cho `cuboid` (hỗ trợ biểu thức) | Theo `radius`/`height` |
| `radius` | `r` | Bán kính cho `sphere`/`cylinder` hoặc nửa chiều ngang `cuboid` | `8` |
| `height` | `h`, `dy` | Chiều cao cho `cylinder`/`cuboid` | `8` |
| `conditions` | `cond`, `c` | Biểu thức điều kiện lọc thực thể bên trong biên (inclusive) | `""` |
| `limit` | `max` | Số thực thể tối đa | `64` |

### Các điều kiện nội tuyến (Inline Conditions) hỗ trợ cho Entity
- Cờ trạng thái: `isLiving`, `isPlayer`, `isMob`, `isMythicMob`, `onGround`, `inWater`, `onFire`, `sneaking`, `sprinting`, `flying`.
- Dạng `key:value`: `hasPermission:<perm>`, `entityType:<TYPE>`, `world:<tên>`, `inBiome:<biome>`, `expr:<so_sánh_toán_học>`.
- So sánh số (`<`, `<=`, `>`, `>=`, `==`, `!=`): `health<20`, `healthPercent<=50`, `distance<=12`, `y>=64`.

```yaml
- mxDamage{amount=30;element=ICE} @mxEntitiesInRadius{r=14;conditions="(isPlayer || isMob) && healthPercent<=60 && !hasPermission:vip.immune";sort=lowest_health;limit=5}
- mxDamage{amount=20;element=VOID} @mxBound{shape=cylinder;r=10;h=6;conditions="isPlayer && !flying"}
```

---

## 8. Điều Kiện Mở Rộng (`mxExpr`, `mxCapable`)

- **`mxExpr` (alias `mxMathCond`):** So sánh biểu thức toán học với đầy đủ placeholder.
  ```yaml
  Conditions:
    - mxExpr{expr="<caster.level>*10 >= 50"} true
  ```
- **`mxCapable` (alias `mxPremium`):** Kiểm tra module/thành phần MythicExpansion đã sẵn sàng mà không can thiệp kiểm tra bản quyền MythicMobs.
  ```yaml
  Conditions:
    - mxCapable{feature=damage-engine} true
  ```

---

## 9. Sát Thương Nguyên Tố & Aura Chỉnh Sát Thương (`mxDamage`, `mxOnDamaged`)

### Quy trình tính sát thương (Pipeline theo thứ tự cố định)
1. `base = max(0, amount) * max(0, multiplier)`
2. Áp dụng luật cộng `ADD` khớp nguyên tố (hoặc wildcard `*`)
3. Áp dụng luật nhân `MULTIPLY`
4. Kiểm tra miễn nhiễm (`immunities`) → nếu miễn nhiễm, trả sát thương `0`
5. Nhân hệ số kháng nguyên tố (`resistances`: `< 1.0` giảm sát thương, `> 1.0` tăng sát thương)
6. Tung xúc xắc chí mạng (`critChance` × `critMultiplier`)
7. Áp dụng luật ghi đè `SET` (nếu có)
8. Trừ lá chắn hấp thụ nguyên tố (`absorption`)
9. Kẹp biên `MIN` / `MAX`
10. Gây sát thương an toàn lên thực thể qua `DamageEventGuard` (chống vòng lặp đệ quy vô hạn).

### `mxDamage` (alias: `mxElementDamage`)
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `amount` | `a` | Biểu thức sát thương | `1` |
| `element` | `type`, `e` | Nguyên tố (`FIRE`, `ICE`, `WATER`, `LIGHTNING`, `EARTH`, `WIND`, `VOID`, `PHYSICAL` hoặc nguyên tố tự định nghĩa trong `config.yml`) | `PHYSICAL` |
| `multiplier` | `m` | Hệ số nhân (hỗ trợ biểu thức) | `1.0` |
| `critChance` | `cc` | Tỉ lệ chí mạng (`0.0`..`1.0`) | `0.0` |
| `critMultiplier` | `cm` | Hệ số chí mạng | `1.5` |
| `ignoreArmor` | `ia` | Bỏ qua giáp | `false` |
| `preventImmunity` | `pi` | Bỏ qua khung miễn nhiễm sát thương vanilla | `false` |
| `preventKnockback` | `pk` | Không gây đẩy lùi | `false` |

### `mxOnDamaged` (alias: `mxDamageModifier`, `mxElementShield`)
Áp dụng aura chỉnh sửa sát thương có thời hạn / số lần đỡ đòn, hỗ trợ kháng nguyên tố, miễn nhiễm, hấp thụ, luật theo thứ tự `rules` và kỹ năng phản đòn `onHitSkill`.

| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `action` | `mode`, `a` | `apply` hoặc `clear`/`remove` | `apply` |
| `auraName` | `aura`, `name`, `id` | Tên aura (truyền `all` khi `clear` để xóa hết) | `default` |
| `modifiers` | `damageModifiers`, `dm`, `m` | Hệ số kháng, ví dụ `"FIRE 0.5, ICE 1.5"` | `""` |
| `rules` | `damageRules`, `dr` | Luật theo thứ tự `<ELEM\|*> <ADD\|MULTIPLY\|SET\|MIN\|MAX> <VAL>`, ví dụ `"FIRE ADD 10, * MAX 50"` | `""` |
| `immunities` | `immune`, `imm` | Danh sách nguyên tố miễn nhiễm, ví dụ `"VOID, POISON"` | `""` |
| `absorption` | `absorb`, `abs` | Giáp hấp thụ phẳng theo nguyên tố, ví dụ `"PHYSICAL 25"` | `""` |
| `duration` | `d`, `ticks` | Thời lượng theo tick (`0` = không hết hạn theo thời gian) | `100` |
| `charges` | `maxHits`, `hits`, `c` | Số đòn đỡ tối đa (`0` = không giới hạn) | `0` |
| `cancelDamage` | `cancel`, `cd` | Hủy hoàn toàn sát thương khi aura kích hoạt | `false` |
| `onHitSkill` | `onDamagedSkill`, `onHit`, `oh` | Skill phản công khi bị đánh | `""` |

---

## 10. Công Thức Scale Mob (`scaling.*`)

Cấu hình trong `plugins/MythicExpansion/config.yml`, tự động áp dụng trên sự kiện `MythicMobSpawnEvent` khi `level > 1`.  
Biến hỗ trợ: `base` (alias `v`), `level` (alias `l`), `power`, `health`, `damage`, `armor`.

```yaml
scaling:
  enabled: true
  default-health-equation: "base * (1 + (level - 1) * 0.15)"
  default-damage-equation: "base * (1 + (level - 1) * 0.10)"
  min-health: 1.0
  max-health: 1000000.0
  mobs:
    StormLord:
      health-equation: "v * (1 + (l - 1) * 0.35)"
      damage-equation: "v + l * 2.5"
```

---

## 11. Thuộc Tính Vật Phẩm Động & Bảng Rơi Đồ Động (`mxDrop`)

### 11.1 Math & Placeholder trong Item Attributes (P-005 & P-006)
Tự động kích hoạt qua `MythicMobItemGenerateEvent`. Viết biểu thức ngay trong mục `Attributes.<Slot>.<Attr>` hoặc `MythicExpansion.Attributes.<Slot>.<Attr>` của file MythicItem YAML (hỗ trợ hậu tố toán tử tùy chọn `ADD`, `ADD_SCALAR`/`PERCENT`, `MULTIPLY`/`MULTIPLY_SCALAR_1`):

```yaml
DynamicScaledBlade:
  Id: NETHERITE_SWORD
  Display: '&bThanh Kiếm Bão Tố'
  Attributes:
    MainHand:
      Damage: "9 + <item.droplevel|1> * 1.5"
      AttackSpeed: "-2.2 + min(0.6, <drop.level|1> * 0.03)"
  MythicExpansion:
    Attributes:
      MainHand:
        MovementSpeed: "0.02 * min(5, <caster.level|1>) MULTIPLY"
```

### 11.2 Bảng Rơi Đồ Động `mxDrop` (alias: `mxMathDrop`, `mxItemDrop`) (P-007 & P-008)
Đăng ký qua `MythicDropLoadEvent`, dùng trực tiếp trong `DropTables/` hoặc mục `Drops:` của Mob:

| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `item` | `mythicitem`, `i` | Tên MythicItem cần rơi | `""` |
| `material` | `mat`, `m` | Tên Material vanilla (dự phòng khi không dùng `item`) | `""` |
| `amount` | `a`, `count`, `expr` | Biểu thức tính số lượng (hỗ trợ `<drop.level>`, `<caster.level>`, `rand(...)`) | `"1"` |
| `min` / `max` | `minAmount` / `maxAmount` | Giới hạn số lượng an toàn | `0` / `64` |
| `chance` | `c`, `prob` | Biểu thức xác suất rơi trong `[0.0, 1.0]` | `"1.0"` |

```yaml
StormLordDrops:
  Drops:
    - mxDrop{item=DynamicScaledBlade;amount="1";min=1;max=1;chance="min(1.0, 0.25 + <drop.level|1> * 0.05)"}
    - mxDrop{material=DIAMOND;amount="1 + floor(<caster.level|1> / 3)";min=1;max=16}
```

---

## 12. Đạn Nảy (`mxProjectile`), Đạn Chuỗi (`mxChainMissile`) & Tia Raytrace (`mxRaytrace` / `mxRaytraceTo`)

### 12.1 `mxProjectile` (alias: `mxBounceProjectile`)
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `velocity` | `v`, `speed` | Tốc độ bay (hỗ trợ biểu thức) | `1.5` |
| `gravity` | `g` | Trọng lực mỗi tick | `0.03` |
| `bounces` | `bounce` | Số lần nảy (`true` = 5, hoặc số/biểu thức) | `0` |
| `bounceVelocity` | `bv` | Hệ số đàn hồi khi nảy (`restitution`) | `0.9` |
| `bounceEntities` | `entityBounce` | Cho phép nảy khỏi thực thể | `false` |
| `duration` | `lifetime`, `maxDuration`, `md`, `d` | Thời gian sống tối đa (tick) | `200` |
| `maxRange` | `range`, `mr` | Tầm bay tối đa (block) | `40.0` |
| `horizontalRadius` | `hRadius`, `hR`, `hitRadius`, `r` | Bán kính va chạm thực thể | `0.75` |
| `pierce` | `piercing` | Số mục tiêu xuyên qua (`stopAtEntity=false` tự mở xuyên) | `0` |
| `homing` | `h` | Bật chế độ đạn đuổi mục tiêu | `false` |
| `homingStrength` | `hs` | Độ bẻ lái mỗi tick (`0..1`) | `0.2` |
| `homingRadius` | `hr` | Bán kính tìm mục tiêu mới khi `targetSwitch=true` | `12.0` |
| `hitPlayers` / `hitNonPlayers` | `hp` / `hnp` | Có trúng người chơi / không phải người chơi hay không | `true` / `true` |
| `hitSelf` / `hitArmorStands` / `hitTargetOnly` | — / `ha` / `hto` | Trúng bản thân / giá giáp / chỉ trúng mục tiêu ban đầu | `false` |
| `hugSurface` | `hug` | Trượt bám theo mặt đất thay vì dừng khi chạm bậc thấp | `false` |
| `immuneDelay` | `immune`, `id` | Số tick miễn nhiễm trước khi cùng thực thể bị trúng lại | `2000` |
| `startYOffset` / `startFOffset` / `startSOffset` | `syo` / `sfo` / `sso` | Độ lệch vị trí xuất phát (Y / trước / ngang) | `0` |
| `targetYOffset` | `targetty`, `tyo` | Độ lệch chiều cao điểm ngắm | `0` |
| `accuracy` / `horizontalNoise` / `verticalNoise` | `ac`, `a` / `hn` / `vn` | Độ chính xác (`1.0` = chuẩn tuyệt đối) và góc lệch ngang/dọc (độ) | `1.0` |
| `stopAtBlock` / `fromOrigin` | `sB` / `fo` | Dừng tại block đặc / xuất phát từ custom origin | `true` / `false` |
| `hitConditions` | `conditions`, `cond`, `c` | Điều kiện nội tuyến để tính trúng | `isLiving` |
| `onHitSkill`, `onBounceSkill`, `onHitBlockSkill`, `onTickSkill`, `onEndSkill` | `oH`, `ob`, `obh`/`ohb`, `oT`, `oE` | Các MetaSkill callback tương ứng | `""` |

### 12.2 `mxChainMissile` (alias: `mxChain`, `mxCmi`)
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `bounces` | `maxChains`, `chains`, `b`, `c` | Số mục tiêu tối đa trong chuỗi | `2` |
| `bounceradius` | `bouncerange`, `radius`, `chainRadius`, `r` | Bán kính nhảy sang mục tiêu tiếp theo | `5` |
| `delay` | `chainDelay`, `d` | Độ trễ giữa mỗi nhịp nhảy (tick) | `4` |
| `damage` | `amount`, `a` | Sát thương khởi đầu (biểu thức) | `10` |
| `falloff` | `damageFalloff`, `f` | Hệ số nhân sát thương mỗi nhịp (ví dụ `0.85`) | `0.85` |
| `element` | `type` | Nguyên tố sát thương | `LIGHTNING` |
| `bounceConditions` | `hitConditions`, `conditions`, `cond` | Điều kiện lọc mục tiêu nhảy tới | `isLiving` |
| `returnToCaster` | `return`, `rtc` | Hiệu ứng tia quay về caster khi kết thúc chuỗi | `false` |
| `cancelOnCasterDeath` | `stopOnDeath`, `cod` | Tự hủy chuỗi nếu caster chết/despawn | `false` |
| `onStartSkill`, `onHitSkill`, `onEndSkill` | `oS`, `oH`, `oE` | Skill callback khi bắt đầu / mỗi lần trúng / kết thúc | `""` |

### 12.3 `mxRaytrace` & `mxRaytraceTo`
| Tham số | Alias | Mô tả | Mặc định |
|---|---|---|---|
| `maxDistance` | `distance`, `range`, `md`, `r` | Độ dài tối đa của tia | `50` |
| `rayWidth` | `width`, `rw`, `w` | Độ rộng hitbox tia | `0.25` |
| `penetrate` / `maxTargets` | `pierce`, `p` / `max`, `mt` | Xuyên mục tiêu / số mục tiêu tối đa | `false` / `1` |
| `ignorePassableBlocks` | `ignorePassable`, `ip` | Bỏ qua block đi xuyên được (cỏ, bậc thang mở...) | `true` |
| `fluidCollisionMode` | `fcm` | Va chạm chất lỏng: `NEVER`, `SOURCE_ONLY`, `ALWAYS` | `NEVER` |
| `useEyeDirection` | `uel` | Bắn theo hướng mắt caster | `false` |
| `accuracy` / `horizontalNoise` / `verticalNoise` | `ac`, `a` / `hn` / `vn` | Độ chính xác & góc lệch ngang/dọc | `1.0` |
| `startYOffset` / `targetYOffset` / `forwardOffset` / `sideOffset` | `syo` / `tyo` / `sfo` / `sso` | Độ lệch vị trí xuất phát và điểm ngắm | `0` |
| `headshotMultiplier` / `headshotSkill` | `hsm` / `hs` | Nhân sát thương & skill kích hoạt khi trúng 25% trên cùng của hitbox | `1.0` / `""` |
| `entitySkill` / `locationSkill` | `es`, `oH` / `ls`, `ob` | Skill gọi khi trúng thực thể / trúng block | `""` |
| `raytraceConditions` | `rc`, `rcond`, `conditions` | Điều kiện lọc thực thể | `isLiving` |

---

## 13. Tích Hợp WorldEdit / FAWE (`mxPasteSchematic`, `mxWeReplace`)

Tùy chọn — tự động phát hiện WorldEdit / FastAsyncWorldEdit, trả về `MISSING_COMPATIBILITY` an toàn nếu không cài đặt, và luôn đi qua bộ giới hạn chống lag (`WorldEditOperationLimiter`: giới hạn số block, bán kính, cooldown, chống path traversal).

- `mxPasteSchematic` (alias `mxFawePaste`, `mxWePaste`): hỗ trợ `schematic`/`file`, `rotation`/`rot`/`r`, `pasteAir`/`air`/`a`, `xOffset`/`xo`, `yOffset`/`yo`, `zOffset`/`zo`.
- `mxWeReplace` (alias `mxWorldEditReplace`): hỗ trợ hình lập phương đối xứng (`radius`) hoặc bất đối xứng (`dx`/`dy`/`dz`), mặt nạ phủ định (`from=!AIR`), `to=<MATERIAL>`.

---

## 14. AI Có Điều Kiện & Hệ Thống Boss (`mxAiGoal`, `mxBossPhase`, `mxBossThreat`)

Triển khai bằng API chính thức **Paper `Bukkit.getMobGoals()`** (không dùng NMS) và tự động dọn dẹp trạng thái khi mob chết (`EntityDeathEvent`) hoặc biến mất (`MythicMobDespawnEvent`).

### Các mục tiêu AI có điều kiện
| Mechanic | Alias | Chức năng |
|---|---|---|
| `mxDoNothing` | `mxNothing`, `mxAiGoal{goal=doNothing}` | Tạm dừng các loại AI (`MOVE`, `LOOK`, `JUMP`, `TARGET`) khi điều kiện đúng trong `duration` tick |
| `mxFleeIf` | `mxFleeConditional`, `mxAiGoal{goal=fleeConditional}` | Chạy trốn khỏi thực thể thỏa `conditions` trong `range` với tốc độ `speed` |
| `mxNearestIf` | `mxNearestConditionalTarget`, `mxAiGoal{goal=nearestConditionalTarget}` | Chọn mục tiêu theo `targetPriority` (`nearest`, `lowest_health`, `highest_health`, `players_first`), tôn trọng `blacklist` & `ignoreSameFaction` |

> **Lưu ý tương thích Mob AI của Minecraft/Paper:** Các thực thể `SQUID`, `GLOW_SQUID`, `SLIME`, `MAGMA_CUBE`, `BAT`, `PHANTOM`, `ENDER_DRAGON`, `GHAST`, `VEX` không sử dụng vòng lặp Pathfinder tiêu chuẩn; MythicExpansion sẽ ghi cảnh báo rõ ràng trong console nếu bạn gắn AI Goal lên chúng. Với mob thụ động (như `CHICKEN`, `COW`), hãy khai báo `Damage: <số>` trong file Mob để chúng có thể tấn công cận chiến.

### Boss Phase & Threat (Mở rộng sản phẩm MythicExpansion)
- **`mxBossPhase` (`mxPhase`):** Hỗ trợ chuyển phase theo % máu (`phase2:60:Skill`), theo thời gian (`phase2:t=30:Skill`), kết hợp (`phase3:25@60:EnrageSkill`) hoặc ép buộc (`action=set;phase=phase3`).
- **`mxBossThreat` (`mxThreat`):** Thao tác bảng threat (`action=add|set|remove|taunt|clear`, `amount=<expr>`, `focusTop=true`).

---

## 15. Trình Chỉnh Sửa GUI An Toàn (`/mx`)

- **Mobs (`/mx mobs browse|edit`):** Tìm kiếm, phân trang, chỉnh `Display`, `Type`, `Health`, `Damage`, `Armor`, `Faction`, `MovementSpeed`, `AlwaysShowName`, `PreventOtherDrops`, và spawn thử mob tại chỗ.
- **Items (`/mx items browse|edit`):** Chỉnh `Display`, `Id` (Material), trình sửa **Lore từng dòng**, trình sửa **Enchantment từng mục**, trình sửa **Attribute đa slot**.
- **Spawners (`/mx spawners browse|edit`):** Duyệt, tìm kiếm theo tên/mob/nhóm, dịch chuyển tới spawner, chỉnh sửa `MobType`, `MobLevel`, `Group`, `Cooldown`, `Warmup`, `Chance`, `MaxMobs`, `MobsPerSpawn`, `SpawnRadius`, `ActivationRange`, `LeashRange`, các cờ `UseTimer`/`CheckForPlayers`/`Breakable`/`HealOnLeash`/`RandomRotation`/`UseWorldScaling`, di chuyển vị trí (có xác nhận), kích hoạt ngay & reset timer.
- **Đảm bảo an toàn dữ liệu:** Mọi thao tác lưu file YAML chạy bất đồng bộ, luôn tạo bản sao lưu có dấu thời gian trong `plugins/MythicExpansion/backups/`, kiểm tra hợp lệ trước khi ghi, giữ nguyên toàn bộ khóa không xác định, và yêu cầu xác nhận trước hành động xóa/di chuyển.

---

## 16. Xử Lý Sự Cố & Câu Hỏi Thường Gặp (FAQ)

- **Tại sao phải dùng `mxDamage`, `mxProjectile`, `mxSkill` thay vì tên gốc?**  
  MythicMobs `5.14.0` giữ độc quyền các định danh built-in nội bộ. Dùng tiền tố `mx*` giúp đăng ký sạch qua official extension events, không xung đột khi nâng cấp MythicMobs và tuân thủ quy tắc không chỉnh sửa JAR gốc.
- **Biểu thức có dấu phẩy `,` hoặc dấu `;` bị tách sai tham số?**  
  Bọc biểu thức trong dấu ngoặc kép `"..."`, hoặc dùng ký tự escape `<&cm>` (`,`), `<&sc>` (`;`), `<&eq>` (`=`), `<&co>` (`:`).
- **Làm sao kiểm tra thành phần nào đã sẵn sàng trên server?**  
  Chạy `/mx debug` và `/mx debug registry` trong game hoặc console.
- **Xem thêm ví dụ chạy được ngay ở đâu?**  
  Tham khảo thư mục `examples/` (`examples/mobs/`, `examples/skills/`, `examples/items/`, `examples/drops/`, `examples/conditions/`).

---

## 17. Tính Năng Mới Trong `v3.0.0` (`T-01` → `T-15` & Folia)

- **10/10 AI Goals Có Điều Kiện (`T-01`):** `mxMeleeIf`, `mxArrowIf`, `mxBowIf`, `mxCrossbowIf`, `mxMoveWithinIf` (tự gắn qua `MythicExpansion.AIGoals`).
- **Tối Ưu Hiệu Năng AI Zero-NMS (`T-02`):** `AdaptiveAiThrottle` + `AsyncAiSnapshotExecutor` (cấu hình trong `config.yml` mục `ai.adaptive-throttling`).
- **Targeter Lọc Đa Năng (`T-03`):** `@mxFilter{targeter=@PIR{r=8};conditions="...";fallback=@self;limit=3;sudoParent=false;sudoOwner=false;sudoTrigger=false}`.
- **Convert & Biên Dịch Pack (`T-04`):** Tự gỡ phụ thuộc `MythicMobsPremium` khỏi `packinfo.yml` bản sao và thêm lệnh `/mx convert compile [tenPack]` (đọc từ `source-packs/` → ghi vào `plugins/MythicMobs/Packs/<tenPack>_mx/`).
- **6 Mechanic Phổ Biến (`T-05`):** `mxHeal`, `mxPotion`, `mxParticle`, `mxSound`, `mxTeleport`, `mxVelocity` hỗ trợ toán inline trực tiếp mà không cần bọc `mxExec`.
- **Dialog & Menu `v3` (`T-06`, `T-07`):** Hỗ trợ `DIALOG_LIST`, `SERVER_LINKS`, `body-items`, input `SELECT`, sự kiện `MxDialogOpenEvent`/`MxDialogClickEvent`; menu hỗ trợ lore điều kiện (`?cond::text`, `lore-sections`) và tự làm mới (`refresh-interval-ticks`).
- **Aura `v3` (`T-08`):** Hỗ trợ `deep=true` huỷ đệ quy aura con theo `parentAura`, component `GLOW`/`FLY`/`STUN`/`FEAR`/`STAT`/`CHUNK_LOAD` và 6 hook mới (`onBlockBreak`, `onBlockPlace`, `onInteract`, `onLeftClick`, `onChat`, `onPlayerInput`).
- **Item Stats & MC 26.3 Components (`T-09`, `T-11`):** GUI chỉnh `MythicExpansion.Stats` & 16 component MC 26.3; lệnh nhanh `/mx items edit <item> <lore|enchants|stats|components> ...`; toán động cho `MythicExpansion.DynamicOptions` của mob và `CustomModelData`/`MaxStackSize`.
- **CommandSkill Console (`T-10`):** Đặt `player-only: false` để chạy từ console / command block (dùng `args[0]` là tên người chơi hoặc `@p`).
- **Đạn 3D, Cinematic & Pin (`T-12`–`T-14`):**
  - `mxBullet{display=ITEM|TEXT;material=ARROW;speed=1.5;gravity=0.05;scale=0.6}`
  - `mxCamera{path=example_cinematic}` / `/mx camera <list|play <id> [player]|stop [player]>`
  - `mxPin{id=boss_spawn;radius=8}` / `/mx pin <list|add <id>|remove <id>|region <id> <radius>>` kèm targeter `@mxEntitiesNearPin` và `@mxBlocksInPinRegion`.
- **Hỗ Trợ Folia (`T-15`):** Đã bật `folia-supported: true` trong `plugin.yml`, tự động chọn `SchedulerAdapter` (xem tại `/mx debug`).

---

## 18. Tính Năng Mới Trong `v3.1.0` (`U-02` → `U-10`)

- **100% Folia Scheduler (`U-02`):** Đã chuyển toàn bộ 9 lớp còn lại (`ProjectileEngine`, `MissileEngine`, `OrbitalEngine`, `ChainMissileEngine`, `DialogEngine`, `WeaponTriggerListener`, `GuiManager`, `WorldEditApiBridge`, `BetterModelBridge`) sang `SchedulerAdapter`, kiểm chứng tự động bằng `ArchitectureGuardTest`.
- **16 MC 26.3 Data Components (`U-03`):** Áp dụng trực tiếp qua Paper `DataComponentTypes` dưới `MythicExpansion.Components`: `CustomModelData`, `MaxStackSize`, `MaxDamage`, `Unbreakable`, `EnchantmentGlintOverride`, `Consumable`, `AttackRange`, `BreakSound`, `BlocksAttacks`, `DeathProtection`, `Equippable`, `Tool`, `Weapon`, `HideTooltip`, `Rarity`, `FireResistant`.
- **Bullet & Pin Nâng Cao (`U-04`):** `mxBullet` hỗ trợ `hitConditions`, `stopConditions`, `blockConditions`, `betterModel` VFX và giới hạn đồng thời toàn cục; `PinRegion` hỗ trợ `CUBOID`/`SPHERE`/`CYLINDER` (lưu trong `pins.yml`) kèm lệnh `/mx pin move|tp|info|region <id> <radius> [cuboid|sphere|cylinder]`.
- **Cinematic Catmull-Rom (`U-05`):** Bổ sung `easing: CATMULL_ROM`, `look-at` tự động xoay góc nhìn, và trigger `sound` / `title` / `subtitle` / `skill` tại mỗi keyframe.
- **Aura `v3.1` (`U-06`):** Bổ sung `INVISIBLE`, `INVULNERABLE`, `SILENCE`, `DAMAGE_ABSORB` (`absorb=`) và `onDamagedSkill`.
- **Menu & Dialog `v3.1` (`U-07`):** Menu hỗ trợ phân trang (`page`, `page-action: next|prev|page:<n>`, an toàn chống trùng slot), animation (`frames`) và `click-sound`; Dialog hỗ trợ kiểm tra đầu vào (`min-length`, `max-length`, `regex`) và wizard (`next-dialog`).
- **PackConverter Preview & Extract (`U-08`):** Lệnh `/mx convert preview <packPath>` xem trước chỉ đọc và tự tách `CustomMenus:`/`Dialogs:`/`Cinematics:` vào `extracted/<kind>/`.
- **Profiler & TPS Guard (`U-09`):** `EngineProfiler` đo `avg`/`p99`/`max` (µs) từng engine qua lệnh `/mx debug perf`.
- **CI & Ví Dụ (`U-10`):** Quy trình GitHub Actions tại `.github/workflows/ci.yml` và 6 file mẫu mới trong `examples/` (`skills/`, `mobs/`, `menus/`, `dialogs/`, `cinematics/`, `items/`).

---

## 19. Tương Thích Đa Phiên Bản MC `26.x` (`v3.2.0-mc.26.x`, `U-01`)

- **Một JAR duy nhất cho mọi bản `26.x`:** giữ `api-version: '1.21'` và `folia-supported: true` trong `plugin.yml`, đã build & pass **`119/119`** test trên cả 4 dòng Paper: `26.1.2.build.74-stable`, `26.2.build.135-stable`, `26.3.build.277-stable`, và `26.4.1.build.90-beta`.
- **Lớp tương thích `dev.mythicexpansion.core.compat`:**
  - `McVersion`: phân tích phiên bản CalVer `26.x` và `1.21.x`.
  - `ServerPlatformProfile`: tự động dò môi trường khi khởi động, xem chi tiết bằng **`/mx debug compat`**.
  - `DataComponentBridge`: dò phản chiếu đủ 16 Data Components + fallback `ItemMeta` an toàn.
  - `AttributeCompat`: ánh xạ alias và dò động qua Paper `RegistryAccess`.
  - `NativeDialogAdapter`: cô lập API `io.papermc.paper.dialog.*` để `DialogEngine` tự suy giảm về chat fallback khi cần.

---

## 20. Di Chuyển Sang Chuẩn `@MythicPlaceholder` Mới (`v3.2.1-mc.26.x`)

- Chuyển toàn bộ **30 placeholder** (`13` meta + `17` entity) từ `Placeholder.meta`/`Placeholder.entity` (`@Deprecated(forRemoval = true)`) sang **30 class `@MythicPlaceholder`** kế thừa `AbstractMxPlaceholder` (`GenericPlaceholder<String>` + `StringPlaceholder`) tại `dev.mythicexpansion.modules.skill.placeholders`.
- Đăng ký qua `PlaceholderManager.register(Class<?>)` với `MxPlaceholderServices` (tự động giải phóng trong `onDisable()`), loại bỏ **100% cảnh báo deprecated/removal** trong mã nguồn chính (`src/main/java/`).
- Giữ nguyên tương thích ngược cú pháp cũ có dấu chấm (`<mx.math.1.5 + 2.5>`, `<mx.var.caster.hp>`, `<mx.if.5>2?yes:no>`) nhờ `extractArgumentFromRaw(...)` và kiểm chứng **`124/124` PASSED** trên cả 4 dòng Paper `26.1.2`, `26.2`, `26.3`, `26.4.1`.

---

## 21. Bản Vá Runtime Async & Typed Particles (`v3.2.2-mc.26.x`)

- **Chống `IllegalStateException: Asynchronous getNearbyEntities!`:** bổ sung `SchedulerAdapter.isOnLocationThread(...)` và `callAtLocationSync(...)` (chạy trực tiếp nếu đã ở đúng thread, tự động đẩy về main/region thread khi bị gọi từ async thread sau `delay`). Áp dụng cho `MxFilteredEntityTargeter`, `MxBoundTargeter`, `MxEntitiesNearPinTargeter`, `RaytraceEngine` và gắn `ThreadSafetyLevel.SYNC_ONLY` cho `MxSkillMechanic` / `MxRaytraceMechanic`.
- **Chống `IllegalArgumentException: missing required data`:** thêm `SafeParticleSpawner` tự cấp data mặc định cho mọi particle có kiểu dữ liệu trên Paper `26.x` (`DRAGON_BREATH` → `Float`, `EFFECT`/`INSTANT_EFFECT` → `Spell`, `TRAIL` → `Trail`, `GEYSER`/`GEYSER_BASE` → `Geyser`/`GeyserBase`, `DUST`, `SHRIEK`, `SCULK_CHARGE`...). Đã thay toàn bộ lời gọi `.spawnParticle(` trực tiếp trên 7 class và khóa bằng `RuntimeHotfixTest` (**`129/129` PASSED** trên cả 4 dòng Paper `26.1.2`, `26.2`, `26.3`, `26.4.1`).

