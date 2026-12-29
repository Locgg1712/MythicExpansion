# MythicExpansion Paper — cải tiến sau PR #5

> Đây là biên bản tại mốc sau PR #5. Xem [bản sửa và kết quả kiểm thử Shadowmancer](SHADOWMANCER_PAPER_GAMEPLAY.md) cho nhánh gameplay.

**Ưu tiên sửa hồi chiêu và tác vụ hết hạn dấu trước khi phát hành pack.** Trên Paper 26.3, Orb thường và Shiny đều chặn Recall và thao tác xuống rồng sớm. Khi người chơi lướt rồi hóa rồng, dấu hết hạn còn có thể đổi chuột phải từ phun lửa sang dịch chuyển trong lúc model rồng vẫn hiển thị.

**Mốc đối chiếu** · [main 0b6cba2](https://github.com/Locgg1712/MythicExpansion/commit/0b6cba2726572c5559b54e7c485bc22de00d5976) sau [PR #5](https://github.com/Locgg1712/MythicExpansion/pull/5). JAR vẫn là `3.3.1-mc.26.x`. Số `4.0` trong [tài liệu API](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/docs/MIGRATION_4_0.md) là phiên bản hợp đồng mở rộng. Các thay đổi dưới đây là đề xuất cho những PR tiếp theo.

## 1. Kết quả và cách tái hiện

**Môi trường** · JDK 25, Paper 26.3 build 277, MythicMobs Free 5.14.0, BetterModel 3.9.0, client vanilla 26.3 dùng pack đã gộp. Không cài ItemsAdder. Dùng [YAML Shadowmancer gốc](../src/test/resources/packs/shadowmancer), không thay mxSound hay bỏ dấu nháy ở origin. JAR trên server trùng SHA-256 với bản build từ commit trên.

| Nguồn | Kết quả | Phạm vi |
|---|---|---|
| [CI sau merge PR #5](https://github.com/Locgg1712/MythicExpansion/actions/runs/52279215290) | Qua 4 phiên bản Paper | 26.1.2, 26.2, 26.3, 26.4.1 beta. Lượt CI này có trước bộ test mới |
| Paper API `26.3.build.277-stable` | 305/305 test chuẩn qua, gồm 176 ca quickCheck | Đóng gói JAR thành công |
| Paper API `26.4.1.build.90-beta` | 305/305 test chuẩn qua | Đóng gói JAR thành công. Chỉ chạy trên JVM, chưa thử client trên bản beta |
| Server và client | 4 YAML, 3 Orb, 21 skill, validator báo 0 lỗi | Đã thử Cast, Recall, Mount, Dismount, Breath, hết dấu và trace |
| [ShadowmancerReviewTest](../src/test/java/dev/mythicexpansion/contract/ShadowmancerReviewTest.java) | **18 ca, 7 đạt, 11 thất bại** | Hai bản API thất bại ở cùng 11 ca. Nhiều ca cùng tái hiện một nguyên nhân |

### Chạy bộ mới trong thư mục gốc

~~~bash
./gradlew shadowmancerReview
./gradlew shadowmancerReview --tests '*ShadowmancerReviewTest.dragonBreathSurvivesMarkDeadline'
~~~

Lệnh đầu chạy đủ 18 ca. Lệnh sau chạy riêng B3 và lượt đối chứng. Thêm `-PpaperApiVersion=26.4.1.build.90-beta` để thử trên API beta. Với mã ở mốc đối chiếu, cả hai lệnh trả mã khác 0 do kỳ vọng gameplay chưa đạt. Xem từng ca trong `build/reports/tests/shadowmancerReview/index.html` hoặc XML ở `build/test-results/shadowmancerReview/`. Nếu không có báo cáo, kiểm tra JDK, dependency và lỗi biên dịch trước khi kết luận về gameplay.

Tác vụ riêng trong [build.gradle.kts](../build.gradle.kts) giữ nguyên phạm vi của `test`, `quickCheck` và PIT. Chạy riêng khi sửa lỗi, không bỏ qua mã thoát. Khi từng nhóm đã qua, chuyển nhóm đó vào `src/test/java/dev/mythicexpansion/contract/` với `@Tag("contract")` để CI bảo vệ lâu dài. Bỏ bản trùng khỏi bộ chạy riêng.

| Nhóm | Đạt / tổng | Điều đang được kiểm tra |
|---|---:|---|
| A1–A6 | 2/6 | Tên và thứ tự gọi chiêu, hồi chiêu tại giây thứ 2 và ranh giới của chiêu mở đầu |
| B1, B3 và đối chứng | 2/4 | Đổi vũ khí, hết dấu khi cưỡi rồng, không có dấu, hết dấu thông thường |
| C1 và biên thời gian | 3/6 | Đổi vật phẩm, đổi ô, đổi qua lại và các mốc 349/350/351 ms |
| D1, D2 | 0/2 | Liên kết bước đồng bộ đầu tiên vào trace và dọn lịch sử khi quit |

**Cách đọc kết quả** · A1–A4 hiện dừng ở lần bấm thứ hai với `ON_COOLDOWN`. Các kiểm tra trước và đúng hạn hồi chiêu của lần mở đầu sẽ chạy tiếp khi sửa được bước này. C1 cũng dừng ngay lúc phát hiện gọi nhầm chiêu. B2, B4, B5, D3 và D4 là kịch bản đề xuất cho vòng sau, chưa nằm trong 18 ca trên.

**Giới hạn của JVM** · Test nạp định nghĩa vũ khí thật, dùng đồng hồ giả, gọi engine và listener của plugin. Riêng B1/B3, test đọc dòng `mxForm` trong YAML và gọi mechanic trực tiếp. B3 lấy thời hạn từ các dòng delay trước lệnh Expire. Test không chạy scheduler MythicMobs, điều kiện YAML, model, PIN hay âm thanh thực. Nếu chuyển phần bảo vệ sang điều kiện bên ngoài mxForm, cần kiểm tra chính điều kiện đó trong test hoặc chạy lại luồng đầy đủ trên Paper. Không suy kết quả gameplay từ số đếm của validator.

## 2. PR A · P0 · Tách hồi chiêu của hành động tiếp theo

### Hai lỗi đã xác nhận trong game

**Recall.** Đặt nhân vật tại (0,50 / −60 / 0,50), nhìn dọc trục +Z. Bấm chuột phải, đo tọa độ, bấm lại sau khoảng 2 giây rồi đo lần nữa. Trước khi đổi Orb, chờ dấu hết hạn và đưa nhân vật về điểm xuất phát.

| Vũ khí | Z sau lướt | Z sau bấm lại | Lệnh cuối trong trace |
|---|---:|---:|---|
| Orb thường | 10,535 | 10,535 | cast-1 vẫn là Cast |
| Shiny | 10,535 | 10,535 | cast-3 vẫn là Cast |
| NoCool | 10,535 | 0,500 | cast-5 Cast → cast-6 Recall |

**Xuống rồng sớm.** Bấm Shift + chuột trái hai lần cách nhau khoảng 2 giây. Bấm chuột phải để xác định form bằng skill thực sự được chọn. Đợi hết 240 tick trước lượt tiếp theo. Với Orb thường và Shiny, lần bấm thứ hai không ghi nhận Dismount. Chuột phải tiếp tục gọi Breath ở cast-9 và cast-12. Với NoCool, cast-14 là Dismount và cast-15 là Teleport. HUD có thể vẫn ghi tên chung của binding, nên cần đối chiếu tên skill trong trace.

**Vì sao CI bỏ sót.** [Test 100 vòng](../src/test/java/dev/mythicexpansion/contract/Milestone332ShadowmancerPackContractTest.java#L78-L103) đặt MARKED trước lần bấm đầu nên cả hai lần đều chọn Recall. Chỉnh test đó để xuất phát NORMAL, xác nhận đúng Cast rồi mới áp dụng MARKED và thử Recall. Các con số hồi chiêu dưới đây lấy từ đồng hồ JVM ở đúng 2.000 ms. Trong game thời gian bấm có sai số.

### Bốn ca cần chuyển từ đỏ sang xanh

Nạp [YAML gốc](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/test/resources/packs/shadowmancer/MythicExpansion/weapons/shadowmancer.yml). Đặt người chơi ở NORMAL, thực thi lần đầu, sau khi tiếp nhận mới áp dụng form kế tiếp. Tăng đồng hồ đúng 2.000 ms. Xác nhận cả tên và thứ tự lời gọi API, không chỉ kiểm tra kết quả ACCEPTED.

| Ca | Orb | Lần đầu → lần hai | Kết quả cũ ở giây thứ 2 | Kỳ vọng |
|---|---|---|---|---|
| A1 | Thường | Cast → Recall | Còn 3 giây hồi chiêu | Gọi Recall đúng 1 lần |
| A2 | Shiny | Cast → Recall | Còn 2,5 giây | Gọi Recall đúng 1 lần |
| A3 | Thường | Mount → Dismount | Còn 22 giây | Xuống rồng đúng 1 lần |
| A4 | Shiny | Mount → Dismount | Còn 19 giây | Xuống rồng đúng 1 lần |
| A5–A6 | NoCool | Lặp hai chuỗi trên | Đều qua | Giữ làm đối chứng |

Ở 20 TPS, dấu tồn tại 100 tick, còn Cast của Orb thường hồi trong 5 giây. Hai khoảng này gần như trùng nhau. Rồng tồn tại 240 tick, khoảng 12 giây, ngắn hơn cả hai thời gian hồi chiêu gọi rồng. Giảm mọi cooldown về 0 sẽ làm mất giới hạn dùng chiêu.

### Phương án triển khai

- [ ] Theo dõi từ [WeaponSkillEngine](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/main/java/dev/mythicexpansion/modules/weapon/WeaponSkillEngine.java#L209-L295) đến [WeaponCooldownManager](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/main/java/dev/mythicexpansion/modules/weapon/WeaponCooldownManager.java#L13). Hiện khóa gồm người chơi, ID vũ khí và thao tác. Thời lượng thay đổi theo form nhưng khóa không đổi.
- [ ] Tính khóa một lần sau khi chọn skill, trước khi gọi API. Dùng đúng khóa đó khi kiểm tra, hiển thị thời gian còn lại và ghi cooldown. Skill có thể đổi form ngay trong lúc API đang chạy.
- [ ] Đề xuất thêm `cooldownGroup` tùy chọn ở binding hoặc từng form. Ưu tiên cấu hình ở form, sau đó binding, cuối cùng là khóa theo thao tác hiện tại. Giữ các phương thức công khai cũ. Bảo đảm nhóm của hai người chơi và hai ID vũ khí độc lập.
- [ ] Đặt Cast, Recall và Breath vào ba nhóm riêng. Mount ở NORMAL và MARKED dùng chung nhóm gọi rồng. Dismount dùng nhóm khác. Không tự tách mọi form vì cùng một skill có thể dùng ở nhiều form.
- [ ] Giữ bản YAML gốc làm mẫu kiểm tra tương thích. Tạo thêm mẫu có nhóm mới để chạy A1–A6. Cập nhật cấu hình phát hành của Orb thường và Shiny cùng hướng dẫn chuyển đổi. Nếu chưa cập nhật pack cũ, nêu rõ người dùng vẫn gặp khóa chung. Không thay đổi âm thầm file đang chạy trên server.
- [ ] Chỉ ghi cooldown khi API tiếp nhận. Nếu API từ chối, thiếu binding hoặc ném lỗi trước khi tiếp nhận, không mất lượt. Kết thúc sớm không được xóa hồi chiêu của chiêu mở đầu.

Đoạn YAML dưới đây minh họa **cú pháp đề xuất**, trích riêng một thao tác của Orb thường. Trường mới cần được bổ sung vào bộ đọc và validator trước khi sử dụng.

~~~yaml
RIGHT_CLICK:
  forms:
    NORMAL:
      skill: Shadowmancer_ShadowTeleport_Cast
      cooldown: 5.0
      cooldownGroup: teleport_cast
    MARKED:
      skill: Shadowmancer_ShadowTeleport_Recall
      cooldown: 0.4
      cooldownGroup: teleport_recall
    DRAGON:
      skill: Shadowmancer_DragonFireBreath
      cooldown: 0.35
      cooldownGroup: dragon_breath
~~~

**Điều kiện merge** · Sau khi kết thúc chiêu ở giây thứ 2, thử lại chiêu mở đầu trước hạn đúng 1 ms rồi tại hạn. Lần đầu phải bị chặn và lần sau được nhận đúng một lần. Các mốc tính từ lần mở đầu là 5.000 ms và 4.500 ms cho Cast, 24.000 ms và 21.000 ms cho Mount, lần lượt với Orb thường và Shiny. Sau Dismount, đổi NORMAL ↔ MARKED không gọi lại rồng sớm. Hai người chơi dùng cùng Orb không ảnh hưởng nhau. Kiểm tra cả nhánh cấu hình cũ dùng chung khóa và nhánh mới dùng nhóm.

## 3. PR B · P0 · Bảo vệ trạng thái khi đổi vũ khí và khi chiêu hết hạn

### B3 · Dấu dịch chuyển cũ ghi đè form rồng mới

Dùng NoCool để tách lỗi trạng thái khỏi lỗi hồi chiêu. Bật `/mx debug trace on <người_chơi>`, ghi lại `/mx debug last <người_chơi>` sau mỗi bước và đo vị trí bằng `/data get entity <người_chơi> Pos`. ID trong bảng thuộc lượt ghi nhận này, sẽ thay đổi khi chạy lại.

| Lượt | Thao tác và thời điểm | Ghi nhận |
|---|---|---|
| Có dấu | 16:27:48 lướt, 16:27:50 hóa rồng rồi bấm phải | cast-16 Cast → cast-17 Mount → cast-18 DragonFireBreath |
| Qua hạn dấu | 16:27:55 bấm phải, chưa hết thời gian cưỡi | cast-19 ShadowTeleport_Cast. Z tăng tới 20,507. Model rồng vẫn còn |
| Đối chứng | Đợi sạch hiệu ứng, hóa rồng trực tiếp rồi bấm phải hai lần | cast-20 Mount → cast-21 và cast-22 đều DragonFireBreath |

**Cơ chế gây lỗi.** [Cast và Expire](../src/test/resources/packs/shadowmancer/MythicMobs/Skills/ShadowmancerSkills.yml#L55-L84) cách nhau 2 + 98 tick. Expire xóa `shadow_print` rồi đặt NORMAL vô điều kiện. [Mount](../src/test/resources/packs/shadowmancer/MythicMobs/Skills/ShadowmancerSkills.yml#L171-L181) có vòng đời riêng 18 + 222 tick. Tác vụ cũ có thể đổi form khi rồng vẫn đang bay. JVM tái hiện cùng sai lệch khi bấm phải ở tick 99 và 101. Ca không lướt trước và ca hết dấu thông thường đều qua.

**Cách sửa theo thứ tự**

1. Gắn mỗi dấu với UUID chủ sở hữu, vũ khí nguồn và mã phiên. Hẹn Expire với mã vừa tạo. Nếu dấu đã bị Recall tiêu thụ hoặc thuộc phiên mới, dừng tác vụ cũ.
2. Nếu dấu còn đúng phiên, xóa đúng dấu đó. Chỉ đưa form về NORMAL khi form vẫn là MARKED của lần Cast này. Khi form đã là DRAGON, giữ nguyên form, aura, model và thao tác của rồng. Thực hiện kiểm tra và cập nhật trong cùng lượt xử lý trên luồng quản lý entity.
3. Áp dụng cùng nguyên tắc cho Dismount tự động. Hủy tác vụ cũ khi có thể và vẫn kiểm tra mã phiên khi tác vụ chạy. Không dùng mỗi tên form để phân biệt hai lần đánh dấu liên tiếp.
4. Kiểm tra lại cả hai tầng. YAML phải gọi đúng điều kiện trước khi reset và plugin phải từ chối callback đã cũ. Nếu đổi cú pháp YAML, cập nhật pack phát hành, mẫu test và hướng dẫn chuyển đổi cùng lúc.

### B1 · Hết dấu khi đang cầm vũ khí khác

**Đã tái hiện trên JVM.** Orb có `shadowmancer_form=MARKED`. Người chơi đổi sang Spear đang RANGED. Khi chạy thao tác hết dấu, [MxFormMechanic](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/main/java/dev/mythicexpansion/modules/weapon/MxFormMechanic.java#L63-L84) chọn vũ khí hiện cầm trước khi xét biến được chỉ định. Kết quả là Spear thành NORMAL và Orb vẫn MARKED.

- [ ] Phân biệt `var` tác giả ghi rõ với giá trị mặc định của parser. Nếu có biến tường minh, cập nhật biến đó. Khi không có, giữ hành vi cũ cho pack đang dùng.
- [ ] Chỉ cập nhật item model và HUD nếu vũ khí hiện cầm khớp ngữ cảnh. Khi cầm lại vũ khí nguồn, đồng bộ ngoại hình từ form hiện hành.
- [ ] Với chiêu có delay, lưu chủ sở hữu, vũ khí nguồn, biến, ID lần thi triển và trạng thái dự kiến. Tác vụ cũ chỉ được kết thúc đúng phiên nó đã mở. So sánh tên form đơn thuần sẽ bỏ sót hai lần MARKED liên tiếp.
- [ ] Xử lý nhất quán [dấu vị trí và tác vụ hết hạn](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/test/resources/packs/shadowmancer/MythicMobs/Skills/ShadowmancerSkills.yml#L55-L84). Tách việc dọn dấu cũ khỏi việc đổi form. Hết dấu A không được xóa dấu B hay kết thúc trạng thái DRAGON mới.
- [ ] Kiểm tra ở 20 TPS và khi tick bị chậm. MxPinMechanic quy đổi TTL cấu hình sang mili giây, còn delay của pack tính theo tick. Ghi riêng hai trục thời gian và thống nhất cơ chế quyết định hết hạn cho từng trạng thái.

| Ca | Chuỗi cần kiểm tra | Điều kiện đạt |
|---|---|---|
| B1 | Orb MARKED → cầm Spear RANGED → hết dấu | Spear vẫn RANGED, Orb về NORMAL, ngoại hình Spear không đổi |
| B2 | Tạo dấu A → Recall → tạo dấu B bằng NoCool → đến hạn A | Dấu B còn hợp lệ và trả về tọa độ B |
| B3 | Đang MARKED → gọi rồng → hết hạn dấu | Vẫn DRAGON, không còn dấu cũ |
| B4 | Xuống rồng sớm → gọi lại bằng NoCool → đến hạn phiên trước | Không xóa aura, model hoặc form của phiên mới |
| B5 | Đổi thế giới, chết, quit hoặc reload giữa hai bước | Không dịch chuyển muộn, không tác động phiên đăng nhập kế tiếp, không tồn đọng task |

## 4. PR C · P1 · Cô lập Double Shift theo vũ khí

**Ca C1 trên JVM.** Nhấn rồi nhả Shift với Spear, chuyển sang Orb và nhấn Shift sau 200 ms. Listener gửi DOUBLE_SHIFT cho Orb. [WeaponTriggerListener](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/main/java/dev/mythicexpansion/modules/weapon/WeaponTriggerListener.java#L108-L165) đã hủy Hold Shift khi đổi ô đồ. Lần nhấn đầu của Double Shift vẫn chỉ gắn với UUID.

Bộ mới thử ba đường riêng. `sameSlot` thay vật phẩm trong cùng ô, `newSlot` đổi từ Spear sang Orb, `roundTrip` đổi Orb → Spear → Orb giữa hai lần Shift. Cả ba đều gọi nhầm `Shadowmancer_ShadowKnight`. Các ca chỉ dùng một vũ khí ở 349/350/351 ms đang qua. Sau khi chặn cặp sai, lần bấm đầu trên Orb mới vẫn phải mở được cặp tiếp theo.

- [ ] Lưu lần nhấn gần nhất gồm thời điểm và ID vũ khí. Nếu đổi ID, lần nhấn hiện tại mở một cặp mới. Khi đổi ô thành công, hủy cặp đang chờ để A → B → A không nối lại chuỗi cũ. Xử lý cả khi thay vật phẩm trong cùng ô.
- [ ] Đặt lại thao tác chờ khi chết, đổi thế giới, quit và reload. Không xóa cooldown chiến đấu chỉ vì đổi ô. Sự kiện đổi ô bị hủy không được làm mất chuỗi hợp lệ.
- [ ] Kiểm tra cùng vũ khí tại 349, 350 và 351 ms với cửa sổ 350 ms. Hai mốc đầu kích hoạt đúng một lần. Mốc cuối mở cặp mới. Thử giữ Shift đủ 18 tick sau một cặp Double Shift để loại trừ kích hoạt kép ngoài ý muốn.

## 5. PR D · Theo dõi skill, dọn lịch sử và kiểm tra trên server

| Ưu tiên | Khoảng trống cần kiểm tra | Bằng chứng để đóng việc |
|---|---|---|
| D1 · Theo dõi cast | [WeaponSkillEngine](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/main/java/dev/mythicexpansion/modules/weapon/WeaponSkillEngine.java#L542-L560) gọi API hai tham số. [MetaSkillParameterService](https://github.com/Locgg1712/MythicExpansion/blob/0b6cba2726572c5559b54e7c485bc22de00d5976/src/main/java/dev/mythicexpansion/modules/skill/MetaSkillParameterService.java#L172-L174) sao chép ID nếu cha đã có. Kiểm tra nơi gắn ID ban đầu và thời điểm mở trace | Skill gốc → mxSkill → delay → lỗi có cùng ID trong debug. Bắt được cả lỗi xảy ra đồng bộ trước khi API trả về. Hai người chơi không lẫn trace |
| D2 · Dọn lịch sử | Test 100 vòng gọi clearPlayerDiagnostics thủ công. Kiểm tra listener thật khi quit, giới hạn dữ liệu theo UUID và việc xóa ID đã rơi khỏi hàng đợi | Chạy nhiều UUID nối tiếp, tổng số mục lưu trở về giới hạn sau khi thoát. Không cần gọi hàm dọn trực tiếp trong test listener |
| D3 · Combat và BetterModel | Đã có CombatStateEngine và ModelHitboxSyncEngine. Chọn một đường dùng cụ thể qua API hoặc mechanic trên Spear | Nạp Spear, giữ rồi thả để đánh, một keyframe trúng mỗi mục tiêu tối đa một lần. Đổi vũ khí giữa chừng không trừ tài nguyên lần hai, không còn hitbox |
| D4 · Hiệu năng | Kiểm tra dữ liệu thật của /mx debug perf skills và các bộ đếm trước khi tối ưu | So cùng kịch bản khi bật và tắt đo. Ghi p50, p95, MSPT và số mẫu. Chỉ báo byte cấp phát khi có nguồn đo hợp lệ |

### D1 · Trace bị đứt ngay lúc gọi skill

Trong game, `/mx debug trace cast-6` và `/mx debug trace cast-19` chỉ ghi một bước `dispatch` với trạng thái accepted. Điều đó xác nhận API nhận lệnh, chưa xác nhận các bước con hoàn tất. D1 dùng adapter mặc định và mô phỏng một bước con chạy đồng bộ trong lời gọi API. Test không tự gắn ID vào metadata. Kết quả chỉ có dispatch.

**Hướng sửa.** Khởi tạo trace trước khi gọi MythicMobs. Dùng overload có hàm khởi tạo metadata để gắn `mx_cast_id` lên skill gốc trước khi chạy mechanic. Khi API trả về, nối kết quả dispatch vào trace hiện có, không tạo lại bản ghi và làm mất bước đã ghi. Khi bị từ chối hoặc ném lỗi, ghi rõ lý do và đóng lượt đó. Kiểm tra tiếp một skill con sau delay, hai người chơi đồng thời và lỗi đến muộn.

### D2 · Lịch sử vẫn tra được sau khi thoát

D2 gọi 33 lần trên NoCool rồi chuyển sự kiện thoát qua [WeaponTriggerListener](../src/main/java/dev/mythicexpansion/modules/weapon/WeaponTriggerListener.java). Trên JVM, danh sách theo người chơi và cả hai ID đầu, cuối vẫn còn. Đây là kiểm tra vòng đời dữ liệu, chưa phải phép đo rò rỉ bộ nhớ trên server.

**Hướng sửa.** Gọi `clearPlayerDiagnostics` ở một điểm xử lý quit duy nhất. Đồng bộ hàng đợi 32 mục và chỉ mục toàn cục 256 mục trong [WeaponSkillEngine](../src/main/java/dev/mythicexpansion/modules/weapon/WeaponSkillEngine.java). Khi ID cũ rơi khỏi hàng đợi, cần dọn cả chỉ mục hoặc xóa theo chủ sở hữu lúc quit. Kiểm tra người chơi thứ hai vẫn tra được lịch sử riêng. D3 và D4 còn cần nghiệm thu riêng trên server.

## 6. Quy trình kiểm thử trước khi phát hành

1. **Chạy lại ca lỗi trước khi sửa.** Dùng `./gradlew shadowmancerReview` và bổ sung ca còn thiếu. Khi đã sửa, chuyển ca tương ứng vào `src/test/java/dev/mythicexpansion/contract/` với `@Tag("contract")`. Đọc mẫu từ `src/test/resources/packs/shadowmancer/`. Ghi nhận lỗi đúng nguyên nhân trước khi sửa. Không đổi kỳ vọng để làm xanh CI.
2. **Dùng đồng hồ giả cho test JVM.** Dùng cùng nguồn thời gian cho engine và cooldown, điều khiển riêng số tick. Dùng `setSkillInvoker` để ghi tên skill, thứ tự, số lần gọi và kết quả. Không dùng sleep trong unit test.
3. **Chạy kiểm thử dưới đây bằng JDK 25.** Lệnh đầu dùng khi sửa. Lệnh sau dùng cho bản Paper tham chiếu. Giữ cả bốn job trên GitHub Actions.

~~~bash
./gradlew quickCheck
./gradlew clean quickCheck test jar jacocoTestReport mutationTest -PpaperApiVersion=26.3.build.277-stable --no-daemon
~~~

4. **Kiểm tra độ nhạy.** Thử cố ý dùng chung khóa Cast và Recall, bỏ kiểm tra vũ khí nguồn, bỏ xóa lần Shift cũ. Mỗi thay đổi phải khiến ít nhất một ca tương ứng thất bại. Hoàn tác các thay đổi thử nghiệm trước khi commit.
5. **Chạy lại 100 vòng với hai người chơi.** Mỗi vòng bắt đầu NORMAL. Kiểm tra lần đầu đúng Cast, sau đó mới đặt MARKED và tạo dấu trong phần mô phỏng. Lần hai phải đúng Recall. Đảo Orb thường, Shiny và NoCool. Không chỉ kiểm tra số lượng bản ghi sau dọn.
6. **Nghiệm thu trên Paper 26.3, MythicMobs Free 5.14.0 và BetterModel 3.9.0.** Chạy pack cũ và pack cập nhật riêng. Ghi tọa độ trước lướt, sau lướt, sau Recall, nhóm hồi chiêu, form hai vũ khí và số model còn lại. Với sân thử phẳng, đề xuất sai lệch tối đa 0,2 block sau khi ổn định. Kiểm tra âm thanh bằng client và log máy chủ riêng biệt.

### Mẫu kết luận cho từng PR

~~~text
Commit và phiên bản Paper
YAML gốc hoặc YAML đã chuyển đổi
Ca tái hiện và kết quả trước sửa
Kết quả sau sửa trên JVM
Kết quả trên Paper và client
Ảnh hưởng tương thích và cách quay lại cấu hình trước
Ca chưa chạy cùng lý do
~~~

**Điểm dừng trước phát hành** · Chỉ chốt bản thử nội bộ sau khi A1–A6, B1 và C1 đạt trên cấu hình đích, pack cũ đã có hướng dẫn chuyển đổi, các ca B2–B5 qua kiểm tra vòng đời và không còn tác vụ gây hiệu ứng nhầm người chơi. Những ca chưa kiểm chứng cần được ghi rõ trong ghi chú phát hành.
