# Kiểm thử sớm và bảo vệ hành vi khi rút gọn MythicExpansion

**Khi đang sửa code hoặc YAML, chạy `./gradlew quickCheck --continuous`.** Khi chuẩn bị gộp hàm, xóa nhánh hoặc thay thuật toán, lưu mốc trước khi sửa rồi so sánh bằng `tools/refactor_guard.py`. Mục tiêu là phát hiện thay đổi hành vi ngay cả khi code vẫn biên dịch và JAR vẫn nạp được.

## 1. Chọn kiểm tra theo công việc

Dùng JDK 25, Gradle Wrapper có trong dự án và Python 3.10+ cho công cụ so sánh. Trên Windows thay `./gradlew` bằng `gradlew.bat` và dùng `py -3` nếu cần. Lần chạy đầu cần tải thư viện. Các lệnh chạy từ thư mục chứa `build.gradle.kts`.

| Thời điểm | Lệnh | Kết quả cần xem |
| --- | --- | --- |
| Khi viết code, chỉnh skill hay YAML | `./gradlew quickCheck --continuous` | Chạy lại khi đầu vào thay đổi. Dừng ở lỗi đầu để sửa nhanh. |
| Khi cần xem tất cả lỗi mới | `./gradlew quickCheck --no-fail-fast` | Chạy nhóm `contract`. Có thể bỏ `--continuous` để chạy một lần. |
| Khi sửa một chức năng | `./gradlew test --tests '*WeaponContractTest'` | Khoanh vùng một lớp. Sau đó chạy lại toàn bộ test. |
| Trước khi tạo JAR thử | `./gradlew clean test jacocoTestReport jar` | Xem báo cáo JUnit và độ phủ JaCoCo. |
| Trước khi gộp logic quan trọng | `./gradlew mutationTest` | PIT chạy test gốc trước rồi tạo các phiên bản bytecode có thay đổi nhỏ để đo khả năng phát hiện lỗi. |

Gradle theo dõi cả `examples/`, YAML của plugin, phần MythicMobs và MythicExpansion trong Amethyst Spear. Đã thử thay duy nhất tên skill cận chiến trong bản sao, không sửa Java. Lần chạy kế tiếp phát hiện sai ở `LEFT_CLICK`. Có thể cần dùng lệnh một lần nếu hệ thống tệp không hỗ trợ theo dõi thay đổi.

## 2. Quy trình trước và sau khi giảm code

```bash
# Trước khi bắt đầu, tại phiên bản đã biết là đúng
python3 tools/refactor_guard.py save

# Sau khi sửa một nhóm nhỏ
python3 tools/refactor_guard.py compare
```

- Mỗi lệnh tự chạy build sạch. Mốc mặc định ở `.gradle/refactor-baseline.json`. Có thể thêm đường dẫn riêng sau `save` và `compare`. Giữ mốc ngoài `build/` vì bước `clean` xóa thư mục này. Công cụ từ chối ghi đè mốc có sẵn.
- Lệnh trả mã lỗi khi test hỏng, bị bỏ qua, bị xóa hoặc đổi tên, khi phạm vi lớp PIT đổi, tỷ lệ dòng, nhánh hoặc đột biến phát hiện được giảm, hoặc khi PIT gặp lỗi chạy. Kiểm tra kết quả trên cùng phiên bản Paper và cùng môi trường. Đổi tên test có chủ ý cũng cần được xem xét.
- Công cụ in tổng số dòng vật lý của Java sản phẩm và kích thước JAR, không phạt bản sửa chỉ vì số dòng tăng. Xóa code đã được kiểm tra có thể làm giảm tỷ lệ phủ dù hành vi giữ nguyên. Khi đó hãy xem chênh lệch, giải thích trong lần review và lưu mốc mới dưới tên khác sau khi chấp nhận.
- Trong bản sao đối chứng, chạy lại nguyên trạng trả mã 0. Bỏ riêng test bắt khóa YAML trùng trả mã 1, dù cả ba tỷ lệ không đổi. Điều này giúp phát hiện mất test mà báo cáo phần trăm có thể bỏ sót.
- So sánh này không phát hiện được mọi trường hợp sửa yếu assertion nhưng giữ nguyên tên. Giữ fixture đầu ra để duyệt thủ công, đọc danh sách đột biến còn sống, chạy trên Paper khi thay đổi event, scheduler, vật lý hoặc API bên ngoài. Không dùng thời gian chạy JUnit làm số đo TPS.

### Ví dụ thay đổi an toàn

Muốn gộp các hàm tính hồi chiêu, trước tiên lưu mốc. Chỉ thay cách tra cứu theo form. Chạy `WeaponContractTest` để so kết quả ở 449 ms và 450 ms, khác người, khác vũ khí, khác nút, cấu hình không hồi chiêu và thời điểm reload. So sánh lại toàn bộ. Sau đó mới sửa tới phần xử lý Shift. Nếu đổi cả cooldown và cách gọi skill trong một lần, rất khó xác định nguồn lỗi.

## 3. Bộ test hiện có

Mốc trước sửa là **129 test**. Bản hiện tại thêm **87 ca** và có **216 ca** chạy trong `test`. Nhóm nhanh nằm trong bộ đầy đủ. Không cộng kết quả của hai lệnh với nhau.

| Nhóm | Số ca | Hành vi phải giữ |
| --- | ---: | --- |
| [WeaponContractTest](../src/test/java/dev/mythicexpansion/contract/WeaponContractTest.java) | 25 | Cả hai dạng giáo, 6 thao tác, 2 biến thể, tên skill và thời gian hồi. Lọc tay phụ, phân biệt nhấp khối và không khí, nhấn kép đúng biên, giữ Shift, thoát và tải lại. |
| [PackContractTest](../src/test/java/dev/mythicexpansion/contract/PackContractTest.java) | 19 | 18 file YAML và ca âm cho khóa trùng. Kiểm tra cấu trúc gốc, cú pháp bộ lọc trong các tham số đặt giữa dấu nháy kép trên cùng một dòng. |
| [ConversionContractTest](../src/test/java/dev/mythicexpansion/contract/ConversionContractTest.java) | 15 | So đầu ra chuẩn, kiểm tra preview, nguồn không đổi, chuyển lần hai, số dòng cảnh báo, bảng chân trị và điều kiện thiếu toán hạng. |
| [GameplayContractTest](../src/test/java/dev/mythicexpansion/contract/GameplayContractTest.java) | 14 | Thứ tự tính sát thương, ranh giới chí mạng, sát thương cộng thêm, trạng thái hai boss, biến skill con, trần đồ rơi và 512 quỹ đạo với seed 5140. |
| [TrajectoryContractTest](../src/test/java/dev/mythicexpansion/contract/TrajectoryContractTest.java) | 14 | Mặt va chạm, góc cạnh, tọa độ âm, đạn quay đầu, hướng thẳng đứng, bảo toàn vận tốc và độ lệch ngang/dọc. |

**Kết quả JVM (`v3.3.1-mc.26.x`)** — Toàn bộ **249/249** ca JUnit 5 (bao gồm **11/11** ca trong `MythicExpansionPaperReviewTest` và **6/6** ca trong `V331GameplayIntegrationTest`) đã qua trên cả 4 phiên bản Paper API `26.1.2.build.74-stable`, `26.2.build.135-stable`, `26.3.build.277-stable` và `26.4.1.build.90-beta` với MythicMobs 5.14.0. `python3 tools/refactor_guard.py compare` so với mốc `3.3.0-mc.26.x` trả mã `0`.

## 4. Cách đọc kết quả để chọn phần nên sửa

| Chỉ số trên Paper API 26.3 | Mốc `3.3.0` | `v3.3.1-mc.26.x` |
| --- | ---: | ---: |
| Độ phủ dòng JaCoCo toàn plugin | 41,773% | **43,684%** |
| Độ phủ nhánh JaCoCo toàn plugin | 30,284% | **31,673%** |
| Đột biến PIT bị phát hiện trong bốn lớp được chọn | 164 / 173 (94,798%) | **164 / 173 (94,798%)** |

Mẫu số thay đổi do mã sản phẩm tăng từ `29.580` lên `29.872` dòng Java. PIT trên bốn lớp giữ nguyên **94,798%**. Hai công cụ đo hai việc khác nhau. Một nhánh đã chạy qua vẫn có thể thiếu khẳng định về kết quả.

| Lớp thuộc phạm vi PIT | Đột biến bị phát hiện | Còn lọt |
| --- | ---: | ---: |
| WeaponCooldownManager | 55 / 55 | 0 |
| WeaponSkillBinding | 23 / 23 | 0 |
| DropAmountEngine | 18 / 18 | 0 |
| BouncePhysics | 68 / 77 | 9 |

Chín thay đổi còn lọt đều đổi dấu so sánh ở biên. Xem các ngưỡng rất nhỏ trong `reflect`, `steerHoming`, `applyAccuracyNoise` và thứ tự chọn mặt ở `inferBlockNormal`. Kiểm tra giá trị có thể đạt được rồi mới kết luận đó là lỗi quan sát được hay hai nhánh tương đương. Không xóa đột biến khó chỉ để tăng điểm.

Ngưỡng mặc định do dự án thử áp dụng cho **bốn lớp này** là PIT phát hiện ít nhất 90% và phủ ít nhất 95% dòng theo PIT. Công cụ so mốc còn kiểm tra mức giảm so với lần lưu, ngay cả khi vẫn trên ngưỡng. Khi mở rộng PIT sang lớp mới, đo riêng lớp đó trước để xác định phần chưa có test.

## 5. Các lỗi đã sửa và cách kiểm tra lại

| Rủi ro | Cách xử lý | Cách tái hiện |
| --- | --- | --- |
| Vũ khí thường dùng chung hình ảnh với bản thử | ID ItemsAdder khai báo tường minh được ưu tiên hơn ID hình ảnh dùng chung. | Đảo thứ tự đăng ký hai biến thể, tra ID của từng dạng. |
| Reload dở dang, còn dữ liệu cũ khi tắt | Đọc thư mục vũ khí vào bộ tạm. Khi YAML lỗi cú pháp hoặc thiếu mục weapons, giữ bộ cũ và báo file. Khi tắt, xóa chỉ mục. Dừng tác vụ giữ Shift sẽ xóa cử chỉ nhưng giữ hạn hồi chiêu. | Đặt file hợp lệ trước một file hỏng, rồi sửa file hỏng và tải lại. Thử tắt module giữa lúc giữ Shift. |
| Đồ rơi vượt trần hoặc tràn số | Dùng cùng hàm chặn biên trước và sau khi nhân số lượng, trước khi ép về int. | Thử min 8.000, max 9.000, hệ số rất lớn và NaN. |
| Tia dùng nhầm tầm bắn làm sát thương | Chuyển `d` gốc sang `maxDistance` khi rõ nghĩa. Dòng lồng hoặc mâu thuẫn được giữ để duyệt. | Chuyển `raytrace{d=30}` và một dòng `mxRaytrace{d=5}` đã có sẵn. Chỉ dòng đầu được thay đổi. |
| Điều kiện thiếu vế vẫn có thể chọn mục tiêu | Biểu thức sai cấu trúc trả nút Invalid và đánh giá false. Bộ kiểm tra YAML nêu dòng lỗi cho cú pháp hỗ trợ. | Thử `false OR`, `true AND`, ngoặc thiếu và ký hiệu phủ định đứng riêng. |
| Đạn tự dẫn mất tốc độ khi quay đầu | Tính lại hướng theo đích khi hai vector triệt tiêu. | Vận tốc (2,0,0), đích (-8,0,0), hệ số 0,5 phải cho (-2,0,0). |

Bộ 10 dòng chuyển đổi ban đầu hiện cho 5 dòng thay đổi và 6 cảnh báo. Một dòng Chain Missile vừa được đổi tên vừa cần kiểm tra. Khi sửa converter, đọc diff của [đầu vào](../src/test/resources/converter/input.yml) và [đầu ra chuẩn](../src/test/resources/converter/expected.yml). Không tự sinh lại kết quả mong đợi từ chính hàm đang sửa.

## 6. Giới hạn và hàng đợi kiểm thử tiếp theo

1. **Khởi động và tải lại plugin.** JaCoCo ghi nhận 0/305 dòng ở MythicExpansionPlugin và 0/631 ở GuiManager. Cần kiểm tra trên Paper thật với bộ plugin nội bộ, đặc biệt thao tác GUI ghi file, khôi phục sau lỗi và đăng ký listener sau nhiều lượt reload. Bộ đọc vũ khí tạm chưa xác nhận mọi tên skill, trigger và ID ở mọi pack bên ngoài.
2. **Sự kiện người chơi.** Các test click dùng mock. Thử trên server với tay phụ có vật phẩm, người chơi nhấp vào mob, khu vực chặn tương tác, đổi slot giữa lúc giữ Shift và skill bị MythicMobs từ chối. Kiểm tra số lần cast, thời gian hồi và trạng thái tương tác gốc.
3. **Sát thương và raytrace.** Đo máu mất, số hit và thứ tự callback trên hai mục tiêu ở 29 và 31 khối. Kiểm tra thêm giáp, miễn nhiễm, khiên và tác vụ trễ. Không giả định rằng sát thương engine tính luôn bằng máu mất.
4. **Vòng đời.** Hủy camera khi người chơi chết, thoát, bị từ chối teleport. Khởi động trận mới và kiểm tra còn task, aura, display hoặc threat của trận cũ không.
5. **Hiệu năng.** Dùng cùng tình huống và số người trước/sau. Thu spark, MSPT p95 và lượng bộ nhớ cấp phát. Giảm số dòng và thu nhỏ JAR không tự chứng minh giảm tải server.

Xem thêm [hướng phát triển MythicExpansion trên Paper](HUONG_PHAT_TRIEN.md).

## 7. Khi phát hiện lỗi mới

- Ghi phiên bản Paper, MythicMobs, plugin liên quan, file YAML tối thiểu, thời điểm hoặc seed và hành vi mong đợi.
- Viết một test tái hiện lỗi và chạy trên mã cũ để thấy đúng nguyên nhân. Cố định thời gian bằng đồng hồ giả và truyền nguồn ngẫu nhiên khi có thể.
- Sửa phần nhỏ nhất, chạy nhóm liên quan rồi chạy toàn bộ. Với lỗi ngữ nghĩa YAML, giữ cả file nguồn và đầu ra đã duyệt.
- Khi lỗi liên quan server, ghi thêm cách tái hiện trong game và kết quả thực tế. Chỉ ghi đã xác nhận sau khi chạy.
- Mở báo cáo tại `build/reports/tests/quickCheck/index.html`, `build/reports/tests/test/index.html`, `build/reports/jacoco/test/html/index.html` và `build/reports/pit/index.html`.
