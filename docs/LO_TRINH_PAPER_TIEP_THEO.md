# MythicExpansion trên Paper — kế hoạch sau 3.3.1

## Ưu tiên hiện tại · Giữ hai bản sửa Paper qua các lần cập nhật

Mốc tái hiện là [dfd7596](https://github.com/Locgg1712/MythicExpansion/commit/dfd7596). Trong lúc lập bộ test, [d74fbd3](https://github.com/Locgg1712/MythicExpansion/commit/d74fbd3) đã sửa cả hai lỗi trên `main`. Khi đồng bộ nhánh ví dụ, giữ các thay đổi dưới đây. Các mục đánh số từ 1 đến 4 phía sau lưu kế hoạch cũ.

### Chạy lại từ thư mục gốc

Dùng JDK 25, Python 3 và Gradle Wrapper của repo trên Linux. Lần chạy đầu cần tải phụ thuộc. Nếu máy đã có cache, có thể thêm `--offline` vào từng lệnh.

```bash
python3 tools/paper-regressions/check_pack_inputs.py
./gradlew test --tests '*InlineParamsTest'
./gradlew quickCheck test jar
```

[CI](../.github/workflows/ci.yml) chạy phép thử YAML riêng trên Paper API 26.3. Lớp [InlineParamsTest](../src/test/java/dev/mythicexpansion/contract/InlineParamsTest.java) có tag `contract` nên chạy trong cả `test` và `quickCheck`. Đếm từng nhóm riêng vì có test trùng.

### P0 · Gradle bỏ sót thay đổi YAML của pack

**Tác động.** Ở nhánh Soul Axe, đổi riêng tên skill của LEFT_CLICK trong YAML vẫn có thể nhận kết quả xanh từ lần chạy trước. CI chạy `clean` sẽ khó phát hiện lỗi này. Trên bản cũ, Gradle chỉ theo dõi một số thư mục đã liệt kê, trong đó có Amethyst Spear. Một pack mới nằm ngoài danh sách sẽ không làm thay đổi đầu vào của task.

**Cách sửa trong [build.gradle.kts](../build.gradle.kts).** Trong `tasks.withType<Test>().configureEach`, giữ đầu vào Java, resources và các ví dụ hiện có. Khai báo thêm cây file tương đối bắt đầu từ `packs` để cả hai task theo dõi cả pack mới. Đây là phiên bản đang dùng tại d74fbd3.

```kotlin
inputs.files(fileTree("packs") {
    include("**/*.yml", "**/*.yaml", "**/*.json", "**/*.mcmeta", "**/*.bbmodel", "**/*.ogg", "**/*.png", "**/*.md")
    exclude("**/renders/**", "**/renders_v2/**", "**/__pycache__/**")
}).withPathSensitivity(PathSensitivity.RELATIVE)
```

**Phép thử.** [Script Python](../tools/paper-regressions/check_pack_inputs.py) tạo project Gradle tạm từ mã hiện tại. [PackInputTest](../tools/paper-regressions/PackInputTest.java) dùng WeaponRegistry thật để đọc vũ khí thử ở `packs/regression-probe/MythicExpansion/weapons/`. Không cần tải nhánh Soul Axe hoặc sửa file của người chơi.

1. Nạp hai file đúng và xác nhận LEFT_CLICK gọi `Probe_Cleave`.
2. Chỉ thay một file thành `Wrong_yml` hoặc `Wrong_yaml`. Giữ nguyên tên thư mục, mã test, lệnh Gradle và kết quả lần trước. Dùng `--no-build-cache` để cô lập kiểm tra `UP-TO-DATE` tại máy.
3. Mỗi task phải tự chạy lại và báo đúng tên skill sai trong XML JUnit. Lỗi biên dịch, mất báo cáo hoặc thất bại vì lý do khác đều làm script báo lỗi. Nếu Gradle bỏ qua, script ép chạy riêng task đó để xác minh test có bắt được lỗi, rồi vẫn trả về trạng thái thất bại.
4. Khôi phục dữ liệu đúng, yêu cầu cả hai task xanh, lặp lại với phần mở rộng còn lại. Bốn dòng PASS và mã thoát 0 xác nhận hai task đều phát hiện hai thay đổi độc lập. Không thêm `clean` giữa các lần chạy hoặc dùng `--rerun-tasks` để che lỗi.

### P0 · mxSkill cắt chuỗi ở dấu phẩy trong ngoặc kép

**Tác động.** Với `label="A,B",hit=2`, bản cũ chỉ giữ `"A`. Với `label="A,extra=42",hit=2`, nó tạo nhầm tham số `extra`. Với `label='(',hit=2`, dấu ngoặc trong chuỗi làm lệch bộ đếm và mất cả `hit`. Lỗi ảnh hưởng cả `params` lẫn `defaults` khi gọi skill con.

**Cách sửa trong [MxSkillMechanic.java](../src/main/java/dev/mythicexpansion/modules/skill/MxSkillMechanic.java).**

1. Chỉ tháo cặp nháy bao trọn danh sách. Chuẩn hóa các token MythicMobs như `<&dq>`, `<&sq>`, `<&cm>`, `<&eq>`, rồi kiểm tra lại lớp nháy ngoài.
2. Khi quét, lưu loại nháy đang mở, trạng thái escape và độ sâu ngoặc. Bên trong chuỗi, bỏ qua dấu phẩy và ngoặc. Một dấu nháy được escape không kết thúc chuỗi.
3. Chỉ tách ở dấu phẩy ngoài chuỗi khi độ sâu bằng 0. Xử lý đoạn cuối kể cả khi đầu vào thiếu nháy đóng. Tách khóa và giá trị ở dấu bằng phù hợp, giữ nguyên dấu bằng bên trong giá trị, sau đó tháo nháy và giải escape.
4. Kiểm tra toàn bộ map để phát hiện khóa dư. Dùng Mockito kiểm tra hai map tới `MetaSkillParameterService.invokeSkill` qua `MxSkillMechanic.cast`. Không suy ra kết quả hiển thị trong game từ test Java.

| Đầu vào | Kết quả phải giữ |
|---|---|
| `label=<&dq>A<&cm>B<&dq>,hit=2` | `label` là `A,B`, `hit` là `2` |
| `label="A,extra=42",hit=2` | Đúng hai khóa `label` và `hit` |
| `label='(',hit=2` | Dấu ngoặc là dữ liệu, `hit` vẫn tồn tại |
| `damage=max(1,min(2,<caster.level\|1>)),hit=2` | Giữ nguyên biểu thức lồng |
| `"a<&eq>1<&cm>b<&eq>2"` | Hai tham số độc lập |

### Kết quả đối chiếu và bước tiếp theo

| Kiểm tra | Trước sửa · dfd7596 | Sau sửa · d74fbd3 kèm bộ test mới |
|---|---|---|
| Đổi một file .yml và một file .yaml, mỗi file thử hai task | Cả 4 lần bỏ qua, chạy ép mới thấy YAML sai | Cả 4 lần tự phát hiện YAML sai và chạy xanh sau khôi phục |
| InlineParamsTest | 8/11 ca thất bại | 11/11 đạt trong cả hai task |

Chạy cục bộ với JDK 25, Paper API 26.3 build 277 và Mythic-Dist 5.14.0. Trên bản mới có 325/325 test chính và 190/190 quickCheck đạt, build JAR thành công. Phép thử YAML độc lập với hai tổng này. Chưa kiểm tra trên Minecraft client hoặc máy chủ thật ở lần này.

- [ ] Khi đưa các bản sửa vào nhánh ví dụ, chạy lại ca Soul Axe thật trong bản sao làm việc. Đổi riêng `SoulAxe_ReaperCleave` ở LEFT_CLICK, kiểm tra task `test --tests '*SoulAxeClassPackContractTest'` bắt được tên sai rồi khôi phục. Chỉ thêm test pack vào quickCheck khi đã gắn tag contract.
- [ ] Thêm thử nghiệm thay đổi font JSON và model bbmodel. Bộ test hiện xác nhận hai đuôi YAML. Những loại tài sản còn lại đã khai báo đầu vào nhưng cần phép thử riêng.
- [ ] Trước khi phát hành, kiểm tra một skill cha truyền cả params và defaults qua YAML trên Paper, ghi giá trị chiêu con nhận được. Đối chiếu commit nguồn trong manifest JAR, đặc biệt khi tag phát hành cũ hơn commit sửa lỗi.

---

## Kế hoạch ban đầu · Mốc 3.3.1

**Mục tiêu của đợt đầu** Chạy Shadowmancer với YAML gốc, xác định chính xác bước nào làm kỹ năng dừng và phát hiện lỗi đó trong CI trước khi vào game. Các số phiên bản bên dưới là mốc đề xuất. Tài liệu này chưa xác nhận bất kỳ bản sửa mới nào.

Mốc đối chiếu là [main f1fc685](https://github.com/Locgg1712/MythicExpansion/commit/f1fc685) và [Shadowmancer e62f93c](https://github.com/Locgg1712/MythicExpansion/blob/e62f93c/packs/shadowmancer/MythicMobs/Skills/ShadowmancerSkills.yml). Pack nằm trên nhánh ví dụ. Dùng bản cố định này để tái hiện, tránh phụ thuộc vào HEAD thay đổi.

Đọc cùng [đánh giá 3.3.1](DANH_GIA_PAPER_3.3.1.md) và [kế hoạch kiểm thử sớm](KIEM_THU_SHIFT_LEFT.md). Giữ các test đã có cho raytrace qua tường, chain missile, phạm vi điều kiện và PIN từ PR #2. Đợt này tập trung vào đường thực thi từ thao tác người chơi đến kết quả trong thế giới Paper.

## 1. Mốc 3.3.2 — bốn PR nhỏ theo thứ tự ưu tiên

### PR 1 · Giữ nguyên ID âm thanh tùy chỉnh

**Bằng chứng.** Trong [MxCommonMechanics](../src/main/java/dev/mythicexpansion/modules/skill/MxCommonMechanics.java), parseSoundName đổi mọi dấu gạch dưới thành dấu chấm. Sau đó NamespacedKey.minecraft nhận cả chuỗi chứa dấu hai chấm. Lần chạy trước ghi nhận lỗi ngay tại bước tạo khóa. Đổi sang sound của MythicMobs trên server thử giúp chuỗi kỹ năng chạy tiếp.

- [ ] Viết test thất bại trước cho ID tùy chỉnh. Giữ tương thích với tên enum cũ và đường dẫn vanilla có dấu gạch dưới.
- [ ] Phân biệt ID có namespace với alias enum. Với âm thanh riêng của pack, dùng API phát theo chuỗi khi registry vanilla không có mục tương ứng.
- [ ] Dùng cùng quy tắc trong validator và runtime. Báo lỗi kèm tên skill và giá trị sai. Lỗi âm thanh phụ không được làm mất sát thương tiếp theo.
- [ ] Kiểm tra riêng ba mức bằng chứng gồm ID truyền cho API, client tải file và người thử nghe được âm thanh. Lần thử cũ chưa xác minh đầu ra âm thanh.

| Đầu vào | Kỳ vọng |
|---|---|
| ENTITY_BLAZE_SHOOT | Vẫn nhận alias entity.blaze.shoot |
| shadowmancer:shadow_burst_cast | Giữ nguyên toàn bộ ID |
| minecraft:entity.player.levelup | Không thêm namespace lần hai |
| bad:key:extra | Validator từ chối, runtime không ném lỗi ra ngoài mechanic |

### PR 2 · Bảo đảm mxPotion chạy đúng luồng

**Bằng chứng.** Log cũ có lỗi Asynchronous effect add! khi Paper xử lý addPotionEffect sau delay. Kiểm tra cả bước đọc entity và bước ghi hiệu ứng trong MxPotionMechanic.

- [ ] Tái hiện bằng skill có delay rồi áp dụng SLOWNESS lên nhiều mục tiêu. Ghi lại luồng tại điểm gọi Bukkit.
- [ ] Tận dụng cơ chế điều phối hiện có. Chạy ngay khi đã ở main thread. Khi cần chuyển luồng, giữ đúng thứ tự các bước phụ thuộc nhau và kiểm tra lại UUID, thế giới, trạng thái sống và phiên plugin.
- [ ] Với mục tiêu hợp lệ, assert đúng loại, cấp, thời lượng tại tick áp dụng và đúng một lần cho mỗi mục tiêu. Với mục tiêu đã chết, đổi thế giới hoặc plugin bị tắt, không áp dụng muộn.
- [ ] Chạy lại trên Paper thật. Test mô phỏng chỉ chứng minh quyết định điều phối.

### PR 3 · Đồng nhất cú pháp origin giữa validator và runtime

[OriginSpec](../src/main/java/dev/mythicexpansion/core/context/OriginSpec.java) cần được thử qua đường đọc mxSkill thực tế. Lần trước, bỏ dấu nháy quanh pin:shadow_print giúp Recall đưa Z từ khoảng 10,53 về 0,50. Đây là kết quả trên cấu hình sửa tạm.

- [ ] Thử cả origin="pin:shadow_print" và origin=pin:shadow_print. Tìm tầng giữ lại dấu nháy. Chỉ bóc một cặp nháy bao hợp lệ tại biên đọc tham số.
- [ ] Kiểm tra dấu nháy lệch, PIN hết hạn, người khác trùng tên PIN và khác thế giới. Tôn trọng onEmptyOrigin=CANCEL và chính sách sameWorld.
- [ ] Trên sân phẳng, lưu XYZ trước khi lướt, xác nhận có dịch chuyển rồi kích hoạt Recall trong thời hạn. Sai lệch vị trí sau khi ổn định tối đa 0,2 block là ngưỡng thử đề xuất. Xác nhận PIN đã bị xóa và form trở về NORMAL.

### PR 4 · Giải thích vì sao một lần cast thất bại

[WeaponSkillEngine](../src/main/java/dev/mythicexpansion/modules/weapon/WeaponSkillEngine.java) đang bắt Throwable rồi bỏ qua trong castMythicSkill. HUD và cooldown dựa trên kết quả boolean từ API. Một lần gọi được tiếp nhận vẫn có thể lỗi ở mechanic chạy sau delay.

- [ ] Phân biệt thiếu binding, đang hồi chiêu, thiếu API, bị từ chối, được tiếp nhận và exception. Ghi nguyên nhân có giới hạn tần suất, tránh bắt toàn bộ Throwable.
- [ ] Khi API trả false hoặc ném exception trước khi tiếp nhận, không thêm cooldown hay gửi HUD thành công. Khi đã tiếp nhận, giữ hành vi cooldown hiện tại và ghi riêng lỗi muộn.
- [ ] Chỉ đánh dấu hoàn tất nếu có tín hiệu kết thúc đáng tin cậy. Với bước không quan sát được, hiển thị trạng thái chưa xác định.
- [ ] Test cả Orb thường và NoCool. Kiểm tra trường hợp nhấn hai lần trong cùng tick và hai người dùng cùng ID vũ khí.

## 2. Nghiệm thu trước khi phát hành

Dùng Paper 26.3, JDK 25, MythicMobs Free 5.14.0 và BetterModel 3.9.0 làm cấu hình đối chiếu lần thử cũ. Ghi lại build thực tế, commit, cấu hình, resource pack và log của từng lần chạy. Giữ YAML nguyên bản ở lượt nghiệm thu. Nếu cần bản chỉnh để chẩn đoán, lưu kết quả riêng.

| Thao tác | Điều phải đo |
|---|---|
| Chuột trái ở NORMAL | Burst trúng mục tiêu trong vùng, máu trước và sau, mục tiêu ngoài vùng không bị ảnh hưởng |
| Nhấn Shift hai lần | Knight xuất hiện đúng một lần trong cửa sổ kích hoạt, thử thêm ngay ngoài biên |
| Shift + chuột phải | Archer chọn đúng mục tiêu, ghi nhận tick bắn và tick trúng |
| Giữ Shift | Blades kích hoạt đúng ngưỡng, thả sớm không kích hoạt nhầm |
| Shift + chuột trái, rồi chuột phải | Form DRAGON, Breath có hiệu ứng và sát thương, xuống rồng dọn model |
| Chuột phải hai lần ở NORMAL | Lướt rồi Recall, thử thêm khi PIN hết hạn |
| Thoát, chết, đổi thế giới hoặc reload giữa chiêu | Không còn tác vụ gây sát thương muộn, model mồ côi hay PIN của phiên cũ |

Mỗi ca lưu kết quả đạt, lỗi hoặc chưa chạy. Ảnh xác nhận hiển thị. Đối chiếu log, tick, trạng thái và máu để xác nhận gameplay. Nếu dữ liệu sát thương thiếu thì ghi chưa đo được, tránh quy về 0.

## 3. Kiểm thử sớm để có thể rút gọn code an toàn

1. **Trước khi sửa** đưa đầu vào tối thiểu gây lỗi vào test. Ghi nhận test đỏ vì đúng nguyên nhân. Dùng đồng hồ tick giả cho cooldown, delay và combo.
2. **Trên mỗi PR** chạy các tác vụ CI hiện có với phiên bản Paper của ma trận dự án.

~~~bash
./gradlew clean quickCheck test jar jacocoTestReport mutationTest -PpaperApiVersion="${PAPER_API_VERSION}" --no-daemon
~~~

3. **Trước khi refactor** lưu chuỗi sự kiện kỳ vọng gồm tick, người cast, mục tiêu, sát thương, form, cooldown và thời điểm dọn trạng thái. Dùng cùng seed và kịch bản để so trước và sau. Chỉ thay kỳ vọng khi thay đổi hành vi đã được giải thích.
4. **Kiểm tra độ nhạy của test** thử bỏ điều kiện kiểm tra luồng, đảo điều kiện PIN và dịch ngưỡng cooldown một tick. Nếu mutation còn sống, bổ sung ca phân biệt hành vi hoặc giải thích vì sao hai biến thể tương đương.
5. **Trước phát hành** chạy server tạm với hai người chơi. Lặp chuỗi cast và dọn trạng thái 100 lần. Sau khi hết thời lượng hợp lệ, so số task, PIN và model với mốc ban đầu. Điều tra mọi mức tăng kéo dài.

## 4. Hướng phát triển sau khi ổn định

| Mốc đề xuất | Phần việc đầu tiên | Tiêu chí nghiệm thu |
|---|---|---|
| 3.4 · Debug kỹ năng | Đề xuất /mx debug last và /mx debug trace theo người chơi, gắn ID lần cast qua delay | Truy ra mechanic đầu tiên bị lỗi, giữ giới hạn số bản ghi, tự hết hạn và chỉ cho quản trị viên xem |
| 3.5 · Combat | Chuẩn hóa combo, charge, parry và cơ chế hủy khi đổi vũ khí | Test trước, tại và sau ngưỡng một tick. Không trừ tài nguyên hai lần |
| 3.6 · Projectile | Rà soát va chạm liên tục, giới hạn quay và tìm lại mục tiêu trên engine hiện có | Đạn tốc độ cao không xuyên tường mỏng ngoài cấu hình, không đánh trùng mục tiêu |
| 3.7 · BetterModel | Đồng bộ keyframe với hitbox theo bone và xử lý mất model | Mỗi mốc đánh chỉ gây sát thương một lần, hủy animation không để lại hitbox |
| 3.8 · Hiệu năng | Đo thời gian theo skill, số mục tiêu, projectile, task và model | So p50, p95 và MSPT trên cùng JDK, cấu hình và tải, đo cả chi phí khi tắt debug |
| 4.0 · API | Đóng băng hợp đồng mở rộng đã ổn định và lập hướng dẫn chuyển đổi | Pack cũ chạy được hoặc validator chỉ rõ trường cần đổi |

Trước mỗi mốc, rà lại chức năng đã có và viết test cho khoảng trống cụ thể. Bắt đầu ngay bằng PR 1 vì lỗi âm thanh có thể chặn các bước phía sau và che khuất kết quả kiểm thử gameplay.
