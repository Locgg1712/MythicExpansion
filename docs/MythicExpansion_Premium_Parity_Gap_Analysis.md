# MythicExpansion -- Premium Feature Parity Gap Analysis

**Document type:** Specification Addendum\
**Baseline:** MythicMobs 5.14.0 (stable)\
**Development reference:** MythicMobs 5.14.1-SNAPSHOT (not a stable
baseline)\
**Project:** MythicExpansion\
**Purpose:** bổ sung checklist đối chiếu và yêu cầu triển khai để nâng
cấp `docs/MythicExpansion_Master_Specification.md`.

> **Phạm vi và độ tin cậy:** Đây là tài liệu addendum để nhập vào Master
> Specification, không phải bản thay thế toàn bộ file gốc. Các nhận xét
> về section hiện có dựa trên bản đánh giá trước đó; cần đối chiếu lại
> trực tiếp từng dòng trong repository trước khi merge. Không coi một
> tính năng là đã tương thích chỉ vì đã có tên trong tài liệu.

------------------------------------------------------------------------

## 1. Baseline và nguyên tắc đối chiếu

### 1.1 Baseline chính thức

Tại thời điểm lập tài liệu:

-   MythicMobs **5.14.0** được trang MythicCraft công bố là latest
    stable release.
-   MythicMobs **5.14.1-SNAPSHOT** là development build, không dùng làm
    baseline tương thích ổn định.
-   Premium Features page liệt kê các khả năng Premium cốt lõi như
    Math/Placeholders ở nhiều ngữ cảnh, Skill Parameters, Inline Target
    Conditions, projectile hit conditions/bounce, conditional AI
    goals/targeters và `origin=@targeter`.

Mọi yêu cầu trong tài liệu này phải gắn với phiên bản nguồn cụ thể.
Không trộn tính năng từ SNAPSHOT vào cam kết 5.14.0.

### 1.2 Các trạng thái đánh giá

  -----------------------------------------------------------------------
  Trạng thái                          Ý nghĩa
  ----------------------------------- -----------------------------------
  `IMPLEMENTED`                       Có mã nguồn, đăng ký, xử lý runtime
                                      và test chứng minh hoạt động

  `PARTIAL`                           Có một phần hành vi, chưa đạt đủ
                                      ngữ nghĩa hoặc phạm vi

  `DOCUMENTED_ONLY`                   Mới được mô tả trong specification,
                                      chưa có bằng chứng implementation

  `MISSING`                           Chưa có thiết kế hoặc
                                      implementation

  `NOT_APPLICABLE`                    Không thuộc phạm vi tương thích đã
                                      chọn

  `NEEDS_VERIFICATION`                Chưa đủ bằng chứng từ tài
                                      liệu/API/mã nguồn chính thức
  -----------------------------------------------------------------------

**Quy tắc:** không đánh dấu `IMPLEMENTED` chỉ dựa vào việc đã tạo class
hoặc đăng ký tên mechanic. Phải có parser/config test, runtime test và
kiểm tra tương thích.

------------------------------------------------------------------------

## 2. Premium Feature Parity Matrix

Bảng này là checklist bắt buộc để kiểm tra Master Specification. Trạng
thái ban đầu phải được xác nhận bằng code và test của repository.

  -----------------------------------------------------------------------------
  ID                Tính năng Premium    Yêu cầu tối thiểu Trạng thái ban đầu
  ----------------- -------------------- ----------------- --------------------
  P-001             Math trong Mob       Biểu thức cho     `PARTIAL / VERIFY`
                    Attributes           health, damage và 
                                         các thuộc tính    
                                         mob được hỗ trợ   

  P-002             Placeholder trong    Placeholder được  `PARTIAL / VERIFY`
                    Mob Attributes       resolve đúng      
                                         context và đúng   
                                         thời điểm         

  P-003             Math trong Skills    Biểu thức trong   `PARTIAL / VERIFY`
                                         các tham số skill 
                                         được hỗ trợ       

  P-004             Placeholder trong    Placeholder trong `PARTIAL / VERIFY`
                    Skills               tham số           
                                         mechanic/skill    

  P-005             Math trong Item      Biểu thức trong   `MISSING / VERIFY`
                    Attributes           item attributes   

  P-006             Placeholder trong    Placeholder và    `MISSING / VERIFY`
                    Item Attributes      context item phù  
                                         hợp               

  P-007             Math trong Drop      Số lượng drop có  `MISSING / VERIFY`
                    Table Amounts        thể tính động     

  P-008             Placeholder trong    Resolve số lượng  `MISSING / VERIFY`
                    Drop Table Amounts   theo context drop 

  P-009             Skill Parameters     Khai báo, truyền  `PARTIAL / VERIFY`
                                         và đọc tham số    
                                         skill             

  P-010             Parameter            Quy tắc kế        `PARTIAL / VERIFY`
                    Inheritance          thừa/ghi đè tham  
                                         số qua skill lồng 
                                         nhau              

  P-011             Inline Target        Điều kiện lọc     `PARTIAL / VERIFY`
                    Conditions           target ngay trong 
                                         targeter          

  P-012             Projectile Hit       Điều kiện xác     `PARTIAL / VERIFY`
                    Conditions           định projectile   
                                         có hit hợp lệ     

  P-013             Projectile Bounce    Nảy projectile    `PARTIAL / VERIFY`
                                         theo cấu hình và  
                                         giới hạn          

  P-014             Conditional AI Goals Goal chỉ hoạt     `PARTIAL / VERIFY`
                                         động khi điều     
                                         kiện thỏa mãn     

  P-015             Conditional          Lọc/chọn target   `PARTIAL / VERIFY`
                    Targeters            dựa trên điều     
                                         kiện              

  P-016             `origin=@targeter`   Dùng targeter để  `PARTIAL / VERIFY`
                                         xác định origin   
                                         cho mechanic      

  P-017             Chain Missile        Chuỗi missile     `PARTIAL / VERIFY`
                                         theo quy tắc      
                                         target/chain      

  P-018             Raytrace             Raytrace theo     `PARTIAL / VERIFY`
                                         phạm vi, va chạm  
                                         và context        

  P-019             Raytrace To          Raytrace tới      `PARTIAL / VERIFY`
                                         điểm/target được  
                                         chỉ định          

  P-020             Custom Damage Types  Định nghĩa và     `PARTIAL / VERIFY`
                                         truyền damage     
                                         type              

  P-021             Custom Damage        Áp dụng modifier  `PARTIAL / VERIFY`
                    Modifiers            đúng thứ tự và    
                                         đúng context      
  -----------------------------------------------------------------------------

> Bảng trên là yêu cầu kiểm toán, không phải tuyên bố rằng tất cả các
> mục đều đã được xác nhận có trong MythicMobs 5.14.0. Đối chiếu với
> Premium Features page và tài liệu từng mechanic trước khi chốt parity.

------------------------------------------------------------------------

## 3. Yêu cầu kỹ thuật chi tiết

### 3.1 Math và Placeholder Resolution Engine

Master Specification cần định nghĩa rõ một pipeline thống nhất:

1.  Parse cấu hình và nhận diện biểu thức.
2.  Xác định context: caster, target, trigger, skill, item, drop và
    location.
3.  Resolve placeholder theo đúng thời điểm thực thi.
4.  Chuyển giá trị về kiểu dữ liệu mà thuộc tính yêu cầu.
5.  Đánh giá biểu thức an toàn.
6.  Kiểm tra giá trị hợp lệ, giới hạn và lỗi.
7.  Trả kết quả hoặc fallback theo chính sách cấu hình.

#### Phạm vi phải kiểm tra

-   Mob attributes: health, damage và các attribute được hỗ trợ.
-   Skill/mechanic parameters.
-   Item attributes.
-   Drop table amounts.
-   Targeter parameters nếu nguồn hỗ trợ.
-   Placeholder lồng nhau và placeholder trả về chuỗi số.
-   Giá trị âm, `NaN`, vô cực, chia cho 0 và giá trị vượt giới hạn.
-   Cache biểu thức tĩnh, không cache nhầm kết quả phụ thuộc
    entity/context.

#### Yêu cầu an toàn

-   Không dùng `eval`, JavaScript engine hoặc thực thi mã tùy ý.
-   Dùng parser biểu thức có whitelist toán tử/hàm.
-   Có giới hạn độ dài, độ sâu và số phép tính.
-   Không giữ tham chiếu entity/world lâu hơn vòng đời cần thiết.
-   Phân biệt lỗi parse với lỗi resolve runtime.
-   Có logging theo file, dòng cấu hình và tên mechanic/attribute.

#### Acceptance criteria

-   [ ] Biểu thức số học cơ bản hoạt động.
-   [ ] Hàm được hỗ trợ có danh sách và test cụ thể.
-   [ ] Placeholder được resolve trong đúng context.
-   [ ] Item attributes được test riêng.
-   [ ] Drop amounts được test riêng.
-   [ ] Biểu thức lồng nhau có giới hạn độ sâu.
-   [ ] Chia cho 0 và kết quả không hữu hạn được xử lý an toàn.
-   [ ] Không gây lỗi khi caster/target không tồn tại.
-   [ ] Cache không làm rò rỉ hoặc dùng nhầm context.

### 3.2 Skill Parameters và Inline Target Conditions

Phải đặc tả:

-   Khai báo parameter.
-   Giá trị mặc định.
-   Truyền parameter khi gọi skill.
-   Quy tắc ưu tiên giữa default, caller và callee.
-   Kiểu dữ liệu và chuyển kiểu.
-   Placeholder trong parameter.
-   Parameter inheritance qua skill lồng nhau.
-   Phạm vi sống của parameter.
-   Hành vi khi thiếu hoặc truyền sai parameter.
-   Inline conditions: cú pháp, thứ tự đánh giá, điều kiện nhiều nhánh
    và xử lý target không hợp lệ.

#### Acceptance criteria

-   [ ] Có test skill gọi skill con.
-   [ ] Có test ghi đè parameter.
-   [ ] Có test default parameter.
-   [ ] Có test parameter sai kiểu.
-   [ ] Có test nhiều inline conditions.
-   [ ] Có test target biến mất giữa lúc chọn và lúc thực thi.

### 3.3 Origin và Location Resolution

Bổ sung đặc tả riêng cho `origin=@targeter`.

Các loại origin cần kiểm tra:

-   Caster location.
-   Target location.
-   Explicit location.
-   Offset location.
-   Directional origin.
-   Targeter-derived origin.

Phải định nghĩa:

-   Thời điểm resolve origin.
-   Origin trả về một hay nhiều location.
-   Quy tắc chọn location khi targeter trả nhiều kết quả.
-   Kế thừa yaw/pitch/direction.
-   Offset theo local coordinates hay world coordinates.
-   Hành vi khi targeter trả rỗng.
-   Kiểm tra world mismatch và location không hợp lệ.
-   Không giữ Location/Bukkit object không cần thiết.

#### Acceptance criteria

-   [ ] Targeter trả một location.
-   [ ] Targeter trả nhiều location.
-   [ ] Targeter trả rỗng.
-   [ ] Origin có offset và direction.
-   [ ] Có test khác world.
-   [ ] Mọi mechanic dùng origin có hành vi nhất quán.

### 3.4 Projectile, Raytrace và Chain Missile

Tách thành các module có contract rõ ràng:

**Projectile** - Spawn và trajectory. - Hit detection. - Hit
conditions. - Bounce count và bounce rules. - Collision block/entity. -
Piercing/penetration nếu nằm trong phạm vi. - Cleanup khi hết lifetime
hoặc chunk unload.

**Raytrace** - Start/end hoặc direction/range. - Block collision. -
Entity collision. - Filter và target conditions. - Độ chính xác và giới
hạn bước. - Xử lý unloaded chunks. - Quy tắc ưu tiên khi block và entity
cùng nằm trên đường trace.

**Chain Missile** - Chọn target tiếp theo. - Không lặp target đã đánh. -
Số lượng chain tối đa. - Chain range. - Chain delay. - Hành vi khi không
còn target hợp lệ. - Hủy chain khi caster chết/despawn nếu được cấu
hình.

#### Acceptance criteria

-   [ ] Projectile hit condition đúng.
-   [ ] Bounce có giới hạn và không lặp vô hạn.
-   [ ] Raytrace block/entity được kiểm thử.
-   [ ] Chain không đánh trùng target.
-   [ ] Cleanup không để lại task/entity.
-   [ ] Có test tải nhiều projectile đồng thời.

### 3.5 Conditional AI và Targeters

Không giới hạn thiết kế ở một vài Goal class cụ thể. Xây dựng framework
có thể mở rộng:

-   Goal registration.
-   Goal priority.
-   Goal lifecycle.
-   Condition evaluation.
-   Target acquisition.
-   Target filtering.
-   Target switching.
-   Target validity.
-   Goal interruption.
-   Cleanup khi mob despawn.

**Lưu ý:** phải kiểm tra khả năng tương thích với Paper/Folia và API AI
thực tế. Không gọi Bukkit API không an toàn từ async thread.

#### Acceptance criteria

-   [ ] Goal chỉ chạy khi condition thỏa mãn.
-   [ ] Goal dừng khi condition không còn đúng.
-   [ ] Priority giữa nhiều goal hoạt động đúng.
-   [ ] Target không hợp lệ được loại bỏ.
-   [ ] Có test nhiều goal cạnh tranh.
-   [ ] Có test mob despawn trong lúc goal hoạt động.

### 3.6 Custom Damage Types và Modifiers

Đặc tả damage pipeline:

1.  Nhận damage request.
2.  Xác định damage type.
3.  Resolve attacker, victim và skill context.
4.  Áp dụng modifier theo thứ tự đã định nghĩa.
5.  Áp dụng resistance/immunity nếu thuộc phạm vi.
6.  Gửi damage tới hệ thống thực thi.
7.  Ghi nhận final damage và kết quả event.

Phải làm rõ:

-   Thứ tự modifier.
-   Modifier cộng, nhân, đặt giá trị hoặc giới hạn.
-   Damage type mặc định.
-   Khả năng tương thích vanilla damage.
-   Interaction với armor, potion, shield và plugin khác.
-   Hành vi khi event bị cancel.
-   Chống áp dụng damage hai lần.

### 3.7 GUI và Spawner Management

Không mặc định mọi chức năng GUI dưới đây đều là Premium 5.14.0. Đây là
**phạm vi sản phẩm đề xuất cho MythicExpansion**, cần phân biệt với
parity chính thức.

Đề xuất các màn hình:

-   Mob Browser/Editor.
-   Item Browser/Editor.
-   Skill Browser/Editor.
-   Spawner Browser/Editor.
-   Search, filter và pagination.
-   Preview cấu hình.
-   Validation trước khi lưu.
-   Reload có kiểm soát.
-   Permission theo từng hành động.

Spawner Editor đề xuất hỗ trợ:

-   Mob type và level.
-   World và coordinates.
-   Group.
-   Cooldown và warmup.
-   Spawn chance.
-   Spawn limits.
-   Radius/range.
-   Player requirements.
-   Timer enable/disable.
-   Breakable và leash options.
-   Random rotation.
-   World scaling.

Mọi trường phải được đối chiếu với schema spawner mà MythicExpansion
thực sự hỗ trợ. Không tạo UI cho trường chưa có runtime implementation.

------------------------------------------------------------------------

## 4. MythicMobs 5.14.0 -- Changelog Coverage

Phần này mở rộng phạm vi tương thích của dự án. Đây là **các thay đổi
của MythicMobs 5.14.0**, không đồng nghĩa tất cả đều là Premium-only.

### 4.1 General và Pack Loading

-   `PackOverrides` trong `packinfo.yml`.
-   `FileOverrides` trong `packinfo.yml`.
-   Điều kiện kết hợp `&&`, `||`, `!` và parentheses.
-   Điều kiện theo plugin, pack folder hoặc `MythicMobsPremium`.
-   Sửa lỗi `FileDependencies`.
-   `Hidden: true` cho metaskills, mobs, items và skills.

**Việc cần làm:** kiểm tra pack parser/loader của MythicExpansion có cần
tương thích với các metadata này hay không. Nếu không quản lý pack
loading, ghi rõ `NOT_APPLICABLE`.

### 4.2 Menus

Kiểm tra các thay đổi menu trong changelog 5.14.0 và xác định rõ:

-   Phần nào do MythicMobs base cung cấp.
-   Phần nào yêu cầu Premium hoặc plugin khác.
-   Phần nào MythicExpansion tự triển khai.
-   Không tuyên bố tương thích GUI nếu chỉ có command backend.

### 4.3 Mechanics

Đưa vào compatibility checklist:

-   `tickRate`.
-   `addDamageTag`.
-   `setTextOpacity`.
-   Execution Audiences.
-   Damage-related changes.
-   DropItem Owner.
-   OnDamaged Aura Component.
-   Các thay đổi Misc trong changelog.

Với từng mechanic/component, ghi: - Tên và cú pháp. - Tham số. -
Targeter mặc định. - Context bắt buộc. - Paper version dependency. - Có
cần Premium hay không. - Test config và expected result.

### 4.4 Conditions

Kiểm tra toàn bộ condition mới/thay đổi trong 5.14.0, bao gồm:

-   Cú pháp.
-   Aliases.
-   Parameter types.
-   Placeholder/math support.
-   Entity/block context.
-   Tương tác với composite conditions.

Không chỉ kiểm tra tên condition; phải xác nhận parser và runtime
semantics.

### 4.5 Targeters

Bổ sung targeter mới `bound` vào checklist tương thích:

-   Cú pháp và tham số.
-   Hình dạng bounds.
-   Kết quả khi entity nằm trên biên.
-   World mismatch.
-   Tương tác với target filters.
-   Hiệu năng khi kiểm tra nhiều entity.

### 4.6 Mobs và Conditional AI

Kiểm tra:

-   Sulfur Cube options.
-   Conditional AI Goals.
-   Các mob options mới/thay đổi.
-   Tương thích với vanilla entity type của Minecraft mục tiêu.
-   Hành vi trên Paper và các fork được hỗ trợ.

### 4.7 Triggers và Bounds

Kiểm tra các trigger được changelog liệt kê:

-   `onPlayerEnter`.
-   `onPlayerExit`.
-   `onTotemPop`.
-   `onLeash`.
-   `onUnleash`.
-   Bounds dạng cuboid.
-   Bounds dạng sphere.
-   Bounds dạng cylinder.
-   Location/corner dùng targeter.
-   Coordinate override `x1/y1/z1`, `x2/y2/z2`.

Test các trường hợp player logout, death, đổi world và entity despawn.
Không giả định `onPlayerExit` luôn chạy trong các trường hợp rời server.

### 4.8 Dialogs

Kiểm tra Dialog API và các khả năng:

-   `ForEach`.
-   `PageSize`.
-   Skills trên button.
-   Clickable skill text.
-   Initial values.
-   MiniMessage và placeholders trong labels.
-   Item elements.
-   Conditions trên body/input/button.
-   Dialog placeholders.
-   API events và DialogManager.

Nếu MythicExpansion không triển khai Dialogs, ghi rõ không nằm trong
phạm vi parity.

### 4.9 Placeholders

Kiểm tra các thay đổi được liệt kê trong changelog:

-   Placeholder parser/segment pipeline.
-   Wildcard registration.
-   Generic return types.
-   Default value cho variable placeholders.
-   Input placeholders.
-   Aura stacks placeholder.
-   `<skill.power>`.
-   Skill charge placeholders.
-   `damage-amount-post`.
-   Dialog placeholders.
-   `itemcount`.
-   `<char.*>`.
-   `<random.uuid>`.
-   `sortByValue`.
-   `round`.
-   Đổi tên `<item.level>` thành `<item.droplevel>`.

### 4.10 Items và Components

Kiểm tra tương thích item component theo Minecraft/Paper version:

-   `UseEffects`.
-   `SwingAnimation`.
-   `MinimumAttackCharge`.
-   `AttackAnimation` và `InteractAnimation` (26.3+).
-   `ItemName`.
-   `HideTooltip`.
-   Potion components.
-   `DamageType` theo phiên bản hỗ trợ.
-   `UnsetComponents`.
-   `DamageResistant`.
-   `PaintingVariant`.
-   `Compostable`.
-   `CookingFuel`.
-   `BrewingFuel`.
-   `Equippable` options.
-   `CanPlaceOn`, `CanBreak` và tool rules hỗ trợ tags/namespaced IDs.

Phải có version gate cho từng component. Không serialize component của
phiên bản mới lên server cũ.

------------------------------------------------------------------------

## 5. Các module đề xuất trong kiến trúc MythicExpansion

Đây là cấu trúc tham khảo, có thể điều chỉnh theo kiến trúc hiện tại của
repository:

``` text
mythicexpansion/
├── core/
│   ├── component-registry/
│   ├── context/
│   ├── config/
│   └── compatibility/
├── expression/
│   ├── parser/
│   ├── functions/
│   ├── placeholders/
│   └── cache/
├── skills/
│   ├── parameters/
│   ├── inheritance/
│   └── conditions/
├── origin/
│   ├── resolver/
│   └── targeter-origin/
├── projectile/
│   ├── trajectory/
│   ├── hit-conditions/
│   ├── bounce/
│   └── chain-missile/
├── raytrace/
├── ai/
│   ├── goals/
│   ├── conditions/
│   └── target-selection/
├── damage/
│   ├── types/
│   └── modifiers/
├── gui/
│   ├── mobs/
│   ├── items/
│   └── spawners/
└── integrations/
    ├── worldedit/
    └── paper/
```

Không bắt buộc tạo tất cả module ngay từ đầu. Chỉ tách module khi có API
boundary và trách nhiệm riêng rõ ràng.

------------------------------------------------------------------------

## 6. Compatibility Registry

Xây dựng một registry trung tâm cho mọi component:

  Trường              Ý nghĩa
  ------------------- ------------------------------------------------------
  `id`                ID duy nhất
  `type`              Mechanic/Condition/Targeter/Trigger/Placeholder/Goal
  `aliases`           Bí danh
  `introducedIn`      Phiên bản MythicMobs nguồn
  `requiresPremium`   Có yêu cầu Premium ở nguồn hay không
  `minMinecraft`      Minecraft tối thiểu
  `maxMinecraft`      Minecraft tối đa đã test, nếu có
  `platforms`         Paper/Folia/Spigot đã xác nhận
  `status`            Trạng thái implementation
  `tests`             Bộ test liên quan
  `notes`             Giới hạn và khác biệt

Ví dụ dữ liệu minh họa:

``` yaml
components:
  - id: custom_damage_type
    type: damage
    introducedIn: "verified-source-version"
    requiresPremium: true
    platforms:
      - paper
    status: documented_only
    tests:
      - damage/custom-type/basic
```

`verified-source-version` chỉ là placeholder trong ví dụ, phải thay bằng
version đã xác minh trước khi dùng thật.

### Quy tắc tương thích

-   Không dùng reflection vào private internals nếu có API công khai phù
    hợp.
-   Nếu buộc phải dùng reflection, cô lập trong adapter và có version
    guard.
-   Không patch hoặc sửa MythicMobs JAR.
-   Không bypass license, Premium checks hoặc cơ chế xác thực.
-   Không giả lập Premium bằng cách gọi private method trái contract.
-   Không gọi Bukkit API từ async thread nếu API không thread-safe.
-   Tách adapter theo phiên bản thay vì rải điều kiện version khắp code.

------------------------------------------------------------------------

## 7. Testing Strategy và Definition of Done

### 7.1 Test layers

1.  **Parser tests:** cú pháp, alias, thiếu/sai tham số.
2.  **Unit tests:** expression, conditions, parameter inheritance.
3.  **Integration tests:** MythicMobs API và Paper runtime.
4.  **Compatibility tests:** từng Minecraft/Paper/MythicMobs version
    được hỗ trợ.
5.  **Performance tests:** nhiều mob, projectile, target scan và
    expression.
6.  **Regression tests:** config cũ không bị hỏng sau update.

### 7.2 Definition of Done cho một Premium feature

Một feature chỉ được đánh dấu hoàn thành khi:

-   [ ] Có tài liệu cú pháp.
-   [ ] Có parser/registration.
-   [ ] Có runtime implementation.
-   [ ] Có validation và error handling.
-   [ ] Có permission nếu cần.
-   [ ] Có unit tests.
-   [ ] Có integration tests.
-   [ ] Có test trên baseline MythicMobs 5.14.0.
-   [ ] Có kiểm tra tương thích Minecraft/Paper mục tiêu.
-   [ ] Có ví dụ cấu hình chạy được.
-   [ ] Có ghi rõ khác biệt so với hành vi MythicMobs gốc.
-   [ ] Không sửa JAR và không can thiệp license verification.

### 7.3 Test matrix

  -----------------------------------------------------------------------
  Test environment                    Mục tiêu
  ----------------------------------- -----------------------------------
  MythicMobs Free 5.14.0 + Paper      Baseline chính

  MythicMobs Premium 5.14.0 + Paper   So sánh hành vi nguồn, nếu có
                                      license hợp lệ

  MythicMobs 5.14.1-SNAPSHOT          Kiểm tra thử nghiệm, không dùng làm
                                      cam kết stable

  Folia                               Chỉ test các module được xác nhận
                                      hỗ trợ

  Minecraft 26.3                      Kiểm tra item components và entity
                                      API tương ứng
  -----------------------------------------------------------------------

Không tuyên bố hỗ trợ một môi trường chỉ vì plugin load thành công. Cần
test hành vi.

------------------------------------------------------------------------

## 8. Ưu tiên triển khai

### P0 -- Nền tảng và tính đúng đắn

-   [ ] Chốt baseline MythicMobs 5.14.0.
-   [ ] Tạo Compatibility Registry.
-   [ ] Audit toàn bộ Premium Feature Parity Matrix.
-   [ ] Hoàn thiện Math/Placeholder context model.
-   [ ] Hoàn thiện Skill Parameters và inheritance.
-   [ ] Hoàn thiện `origin=@targeter`.
-   [ ] Xây dựng regression test framework.

### P1 -- Premium core

-   [ ] Math trong Item Attributes.
-   [ ] Math trong Drop Table Amounts.
-   [ ] Inline Target Conditions.
-   [ ] Projectile Hit Conditions.
-   [ ] Projectile Bounce.
-   [ ] Conditional AI Goals.
-   [ ] Conditional Targeters.
-   [ ] Custom Damage Types.
-   [ ] Custom Damage Modifiers.

### P2 -- Advanced mechanics

-   [ ] Chain Missile.
-   [ ] Raytrace.
-   [ ] Raytrace To.
-   [ ] Origin chaining/offset/direction.
-   [ ] Target filtering và dynamic switching.
-   [ ] Performance profiling.

### P3 -- Product expansion

-   [ ] Mob Editor.
-   [ ] Item Editor.
-   [ ] Spawner Browser/Editor.
-   [ ] GUI validation.
-   [ ] WorldEdit/FAWE integration nếu nằm trong phạm vi sản phẩm.
-   [ ] Tài liệu migration và ví dụ pack.

------------------------------------------------------------------------

## 9. Các điểm cần sửa trong Master Specification hiện tại

1.  Đổi baseline tham khảo cũ thành 5.14.0 stable.
2.  Giữ 5.14.1-SNAPSHOT ở mục experimental/future compatibility.
3.  Tách rõ tính năng Premium chính thức và tính năng mở rộng do
    MythicExpansion tự thiết kế.
4.  Bổ sung các mục Math/Placeholder cho Item Attributes và Drop Table
    Amounts.
5.  Bổ sung yêu cầu `origin=@targeter`.
6.  Bổ sung checklist conditional AI/targeters.
7.  Bổ sung các mục changelog 5.14.0 trong Section Compatibility.
8.  Bổ sung Compatibility Registry.
9.  Bổ sung Definition of Done và test matrix.
10. Loại bỏ mọi tuyên bố chưa có bằng chứng, đặc biệt các tính năng bị
    gán nhầm cho 5.14.0.

### Lưu ý về Async Pathfinding và Spawner GUI

Không có đủ căn cứ từ changelog 5.14.0 đã đối chiếu để khẳng định
**Async Pathfinding**, **Async AI Target Scanning**, **Configurable
Thread Count** hoặc **Spawner Browser/Editor** là các tính năng mới của
MythicMobs 5.14.0.

Vì vậy:

-   Không đưa các mục này vào danh sách "Premium 5.14.0 chính thức" nếu
    chưa có nguồn xác nhận.
-   Có thể giữ chúng ở mục **MythicExpansion Product Roadmap** nếu nhóm
    phát triển muốn tự xây dựng.
-   Chỉ chuyển sang Premium Parity Matrix khi có tài liệu nguồn đáng tin
    cậy chứng minh.

------------------------------------------------------------------------

## 10. Nguồn tham khảo chính thức

-   MythicMobs download/release page:
    https://mythiccraft.io/index.php?resources/mythicmobs.1/product-download=
-   Premium Features:
    https://wiki.mythiccraft.io/mythicmobs/Premium-Features
-   Changelog:
    https://wiki.mythiccraft.io/mythicmobs/changelogs/Changelogs
-   MythicMobs repository của dự án:
    https://github.com/Locgg1712/MythicExpansion
-   Master Specification:
    https://github.com/Locgg1712/MythicExpansion/blob/main/docs/MythicExpansion_Master_Specification.md

**Quy tắc cập nhật:** khi MythicMobs có stable release mới, tạo một
compatibility review riêng, cập nhật matrix và test trước khi đổi
baseline. Không tự động gộp development build vào stable specification.
