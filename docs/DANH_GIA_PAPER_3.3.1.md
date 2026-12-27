# MythicExpansion 3.3.1 · Kiểm tra lại trên Paper

**Có thể tiếp tục thử nội bộ.** Với server có PvP hoặc boss dùng tia rộng và đạn nối chuỗi, nên sửa hai lỗi chiến đấu bên dưới trước khi mở cho người chơi. Bản 3.3.1 đã vượt qua toàn bộ 11 ca của lần đánh giá trước. Trong 8 ca bổ sung lần này, 4 ca đối chứng qua và 4 ca còn lỗi.

Đã kiểm tra [commit 9145d97](https://github.com/Locgg1712/MythicExpansion/commit/9145d97aaa186c3ef8f73786e4162e7789ed4077) trên `main`, đối chiếu với 3.3.0 (`2b72d52`). Chạy bằng JDK 25 với Paper API, Mythic-Dist 5.14.0, JUnit và Mockito. Chưa chạy trên server Paper thật. Số lần gọi hàm sát thương dưới đây được ghi nhận qua mock, chưa đo HP người chơi trong game.

## Những gì đã xác nhận

- [CI trên GitHub](https://github.com/Locgg1712/MythicExpansion/actions/runs/51976293875) qua cả 4 cấu hình. Tại máy kiểm tra, Paper API 26.3 qua 120 ca nhanh và 249/249 ca đầy đủ. Bộ nhanh có phần trùng với bộ đầy đủ.
- File `MythicExpansionPaperReviewTest.java` trong Git giống từng byte với file từ lần đánh giá 3.3.0. Kết quả từ 3/11 lên 11/11. Sáu ca trong `V331GameplayIntegrationTest` cũng qua.
- Đã xác nhận giới hạn nhật ký theo mob và giới hạn chung, tia có bước vẽ lớn dừng ở tường, đạn bám được đích đầu cách 12 khối, validator nhận đúng cấu trúc vũ khí và `mxSkill` chuyển được tên mốc. Pack Amethyst Spear có 5 file YAML, 18 skill, 2 vũ khí, 0 lỗi và 0 cảnh báo.
- JaCoCo tăng từ 41,77% lên 43,68% số dòng. Đáng chú ý hơn, bộ test của dự án đã chạy 90/139 dòng trong `executeRaytrace` và 39/44 dòng trong `startChain`. Trước đây cả hai đều là 0. PIT phát hiện 164/173 biến đổi trên bốn lớp cũ, chưa kiểm tra đột biến trên hai luồng trên.
- SHA-256 của file JAR build lại khớp bản phát hành `03b706f7be3ac8175fd668c98b4c41931c89132d68f13eb2ca4490d89f2e8516`.

## Bốn tình huống cần sửa

### 1. Tia rộng có thể gây sát thương xuyên tường

Đặt gốc ở X = 0,5. Tường kín từ X = 1 đến 2. Hộp va chạm của mob bắt đầu ở X = 2,1. Bật `stopOnBlock`, tắt `penetrate`.

| Độ rộng | Kết quả |
| --- | --- |
| 0,25 | Dừng ở tường sau 0,5 khối, không gọi sát thương |
| 1,25 | Gọi sát thương sau 0,35 khối, bỏ qua va chạm với tường |

[RaytraceEngine.java · 197-218](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/raytrace/RaytraceEngine.java#L197-L218) nới hộp va chạm mục tiêu theo cả ba trục. Mặt trước của hộp sau khi nới nằm ở X = 0,85, trước tường. [RaytraceEngine.java · 338-362](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/raytrace/RaytraceEngine.java#L338-L362) dùng kết quả này để gây sát thương.

**Hướng sửa.** Kiểm tra vật cản tới bề mặt thật của mục tiêu trước khi xác nhận hit. Giữ khả năng đánh lệch tâm của tia rộng. Thêm ca mục tiêu ở phía trước tường, phía sau tường, cạnh mép tường và bắn chéo. Với tường kín, phải không có sát thương hay callback trúng mob.

### 2. Đạn mất chặng kế tiếp khi mục tiêu nằm ở rìa vùng quét

Bắn từ X = 0 vào A ở X = 2, tốc độ 2 khối/tick, bán kính nối 5, tầm bay 40, tối đa 2 đích. Đặt B tại X = 4 thì cả hai trúng. Đổi B sang X = 6, chỉ còn A trúng dù B cách A đúng 4 khối.

Đã đối chiếu cả hai JAR phát hành bằng cùng mô phỏng với điều kiện `isLiving`. **3.3.0 đánh được cả A và B trong hai trường hợp. 3.3.1 bỏ sót B tại X = 6.** Đây là lỗi hồi quy đã xác nhận.

[ChainMissileEngine.java · 294-317](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/projectile/ChainMissileEngine.java#L294-L317) lấy danh sách ứng viên trước khi di chuyển. [ChainProjectileState.java · 147-178](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/projectile/ChainProjectileState.java#L147-L178) chọn đích từ danh sách đó sau khi đạn tới A.

**Hướng sửa.** Tách xử lý mất đích giữa đường khỏi việc chọn đích sau va chạm. Khi trúng A, truy vấn từ điểm trúng. Có thể giảm số lần quét bằng cách chỉ tìm ứng viên lúc cần đổi đích. Kiểm tra thêm tốc độ cao, đích chết và trường hợp chỉ gọi hiệu ứng kết thúc một lần.

### 3. Validator dùng nhầm loại điều kiện

```yaml
A:
  Skills:
    - mxProjectile{hitConditions="isLiving"} @mxLocationsInRadius{r=4;cond="passable"}
```

[PackValidatorEngine.java · 405-425](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/converter/PackValidatorEngine.java#L405-L425) chọn loại điều kiện theo toàn bộ dòng. Do cuối dòng có targeter vị trí, validator báo `Unsupported condition predicate: isLiving` cho phần lọc thực thể. Cùng mechanic đi với `@target` thì qua.

**Hướng sửa.** Xác định điều kiện thuộc mechanic hay targeter trước khi chọn bộ đánh giá. Tách `hitConditions` cho thực thể và `cond` của targeter vị trí. Khi quét toàn bộ `examples/` độc lập, validator còn báo thiếu [RingPointImpact](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/examples/conditions/TargeterAndConditionExamples.yml#L14-L16) dù tên này được khai báo ngay trong file ở dòng 16. Bộ quét hiện chỉ lập danh sách skill từ các đường dẫn có thư mục `skills/`. Có thể chuyển file ví dụ này về đúng thư mục hoặc khai báo thư mục skill khi kiểm tra.

### 4. Mất mốc nhưng mxOrigin vẫn báo thành công

Khi không có mốc và yêu cầu `CANCEL`, dịch vụ tạo skill con hủy đúng. Với `mxOrigin{type=pin:absent;onEmptyOrigin=CANCEL}`, kết quả lại là `SUCCESS` khi có vị trí cũ.

[MxMathMechanic.java · 144-157](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/skill/MxMathMechanic.java#L144-L157) gọi [OriginResolver.java · 229-232](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/core/context/OriginResolver.java#L229-L232), nơi `PIN` dùng chung nhánh lấy vị trí hiện tại. `mxExec` cũng đi qua `resolveAll` và cần kiểm tra thêm. Ca tự động lần này chỉ xác nhận lỗi qua `mxOrigin`.

**Hướng sửa.** Dùng chung bộ tra mốc với `mxSkill`. Kiểm tra tọa độ sau khi áp dụng độ lệch, mốc đã xóa, khác thế giới và chính sách hủy. Khi hủy phải giữ nguyên dữ liệu của lần tung chiêu.

## Cách chạy lại

Bộ [Paper331EdgeTest.java](../src/test/java/dev/mythicexpansion/contract/Paper331EdgeTest.java) có sẵn trên nhánh này. Chạy từ thư mục gốc của dự án.

```sh
./gradlew test --tests '*.Paper331EdgeTest'
./gradlew test --tests '*.MythicExpansionPaperReviewTest' --tests '*.V331GameplayIntegrationTest'
```

Bốn ca trên thất bại giống nhau ở `26.1.2.build.74-stable`, `26.2.build.135-stable`, `26.3.build.277-stable` và `26.4.1.build.90-beta`. Bộ test bổ sung nằm trên nhánh đánh giá. Sau khi sửa, kiểm tra 8/8 ca và chạy lại toàn bộ test.

**Ưu tiên tiếp theo trên Paper thật.** Thử đổi thế giới khi mob còn 20/100 HP, kiểm tra kết quả 40/200 và thử hủy teleport. Đối chiếu HP thực với nhật ký khi có giáp và khi plugin khác hủy đòn. Bộ gốc chưa chạy qua `onEntityTeleport` và `onMythicDamage`. Riêng [MythicDamageListener.java · 95-100](https://github.com/Locgg1712/MythicExpansion/blob/9145d97aaa186c3ef8f73786e4162e7789ed4077/src/main/java/dev/mythicexpansion/modules/damage/MythicDamageListener.java#L95-L100) hiện điền 0 cho HP đã mất trước khi biết kết quả cuối. Nên phân biệt chưa đo với mất đúng 0 HP.
