# Hướng phát triển MythicExpansion trên Paper

MythicExpansion hướng tới việc giúp người làm nội dung RPG viết kỹ năng, kiểm tra chúng trước khi mở server và điều chỉnh trận đấu bằng dữ liệu từ gameplay. Các mục dưới đây là đề xuất phát triển. Mỗi mục có một tình huống để đội kiểm tra trước khi phát hành.

## Đợt 1 · Chọn đúng mục tiêu và kiểm soát tầm đánh

**Ưu tiên đầu tiên là ngăn một dòng cấu hình sai khiến đòn đánh trúng nhầm người.** Dùng một trận đấu thử có hai người chơi đứng cạnh nhau, sau đó thay đổi từng điều kiện.

| Việc cần làm | Cách triển khai | Điều kiện nghiệm thu |
| --- | --- | --- |
| Kiểm tra pack trước khi nạp | Đọc toàn bộ YAML vào vùng tạm. Kiểm tra ID trùng, tên skill, dạng vũ khí, phụ thuộc và tham chiếu giữa các file. In đường dẫn, số dòng và khóa bị lỗi. | Gõ sai tên một skill ở file cuối. Lệnh kiểm tra phải chỉ ra lỗi. Khi nạp lại thất bại, cấu hình đang chạy vẫn dùng được. |
| Lọc từng mục tiêu | Tạo danh sách ứng viên, kiểm tra điều kiện độc lập cho từng người rồi mới sắp xếp và giới hạn số mục tiêu. Nếu gặp điều kiện chưa hỗ trợ, báo lỗi trước khi đưa pack vào sử dụng. | Hai người có 8 và 16 máu cùng đứng trong vùng. Đặt điều kiện trên 10 máu và giới hạn một mục tiêu. Chỉ người còn 16 máu bị đánh, kể cả khi đứng xa hơn. |
| Tách tầm bắn và sát thương | Dùng trường riêng cho tầm, độ rộng, hướng ngắm và sát thương. Kiểm tra điểm va chạm đầu tiên, vật cản và kỹ năng được gọi khi trúng. | Đặt bia lần lượt ở 29 và 31 khối với tầm 30. Chỉ bia đầu được nhận đòn. Thêm tường chắn phải chặn được tia. Mỗi lần trúng chỉ tính sát thương một lần theo cấu hình. |

## Đợt 2 · Điều khiển đường đạn và chỉ số mob

### Đạn đổi mục tiêu giữa đường

Tách quá trình bay thành từng chặng. Mỗi chặng ghi vị trí, vận tốc, đích, khoảng cách còn lại và các mục tiêu đã trúng. Khi đích chết hoặc rời thế giới, kiểm tra lại danh sách ứng viên và quy tắc kết thúc. Cho phép người viết skill lựa chọn đạn tự dẫn hoặc hiệu ứng nối tức thời.

**Nghiệm thu** — Bắn vào ba mob A, B và C. Cho B biến mất giữa đường. Khi cấu hình cho phép tìm đích mới, đạn phải chuyển sang C, giữ tốc độ đã đặt, không đánh lại A và chỉ chạy hiệu ứng kết thúc một lần. Thử thêm trường hợp hết tầm trước khi đến C.

### Công thức theo cấp độ và thế giới

Dùng chung bộ đọc công thức cho máu, giáp, tốc độ và sát thương. Xác định rõ giá trị gốc và thứ tự ưu tiên từ cấu hình riêng của mob, cấu hình thế giới đến mặc định chung. Cho phép xem trước kết quả cho từng cấp, kể cả cấp 1.

**Nghiệm thu** — Với máu gốc 100 và mức tăng 10 mỗi cấp sau cấp 1, cấp 1 và 5 phải lần lượt có 100 và 140 máu. Nạp lại hai lần không được cộng dồn chỉ số. Khi chuyển sang thế giới khác, chỉ quy tắc của thế giới mới và quy tắc riêng của mob được áp dụng theo thứ tự đã định.

## Đợt 3 · Dùng lại kỹ năng và vận hành nhiều trận cùng lúc

| Hướng phát triển | Cách triển khai | Tình huống kiểm tra |
| --- | --- | --- |
| Công thức và tham số skill | Phân tích biểu thức khi nạp pack. Mỗi lần tung chiêu giữ riêng tham số, người tung và mục tiêu. Chỉ dùng chung phần biểu thức đã biên dịch. | Hai mob gọi cùng skill với giá trị 20 và 35. Sau bước chờ, mỗi lần gọi vẫn giữ đúng giá trị, kể cả khi skill con ghi đè tham số. |
| Điểm xuất phát | Cho phép kỹ năng lấy vị trí từ người tung, mục tiêu hoặc mốc trên bản đồ. Quy định cách xử lý khi mốc biến mất. | Tạo đòn đánh từ một trụ đá, sau đó cho người tung di chuyển. Tia, hạt và vùng sát thương phải bắt đầu từ trụ đá. |
| Nhật ký sát thương và khiên | Gán mã cho từng lần tung chiêu. Theo dõi sát thương tính toán, sự kiện bị hủy, lượng hấp thụ và máu thực mất. Tách điều kiện hủy đòn khỏi quy tắc tiêu hao khiên. | Khiên có hai lượt, chỉ chặn đòn từ 6 trở xuống. Cho hai đòn 5 và 9 đi qua. Nếu mỗi đòn tiêu một lượt thì chỉ đòn đầu bị chặn và khiên hết sau đòn thứ hai. |
| Phạm vi trận đấu | Gắn mã trận vào tác vụ trễ, người xem hiệu ứng, đạn, phần thưởng và danh sách mục tiêu. Dọn trạng thái khi chết, thoát, đổi thế giới hoặc kết thúc trận. | Hai nhóm đứng cạnh nhau. Nhóm ngoài trận không thấy cảnh báo riêng và không nhận thưởng. Chơi lại ba lượt, không còn đạn hoặc sát thương từ lượt trước. |

## Đợt 4 · Tối ưu sau khi có số đo

1. **Xác định chi phí trên Paper.** Giữ nguyên bản server, thế giới, số mob, số người và kịch bản chiến đấu. Đo ba lượt sau khi máy chủ đã ổn định. Ghi thời gian xử lý mỗi tick ở trung vị và phân vị 95, lượng bộ nhớ cấp phát và số mục tiêu được quét.
2. **Nếu AI tốn nhiều thời gian**, chụp dữ liệu trên luồng chính, tính điểm ứng viên trên luồng phụ và xác nhận lại mục tiêu trước khi dùng. Bỏ kết quả quá hạn. Thử tình huống mob đã chết hoặc chuyển thế giới trong lúc chờ.
3. **Nếu hiệu ứng gây tải**, giảm hạt trang trí ở xa trước. Giữ cảnh báo nguy hiểm và nhịp kiểm tra va chạm. Đối chiếu số đòn trúng, thứ tự xử lý và máu thực mất trên cùng trận thử.
4. **Khi rút gọn code**, lưu mốc kiểm thử trước mỗi thay đổi. Gộp từng phần nhỏ như tính hồi chiêu, lọc mục tiêu hoặc phép toán vector. Chỉ giữ bản sửa sau khi hành vi đúng và số đo cho thấy lợi ích.

## Quy trình cho mỗi thay đổi

- Viết tình huống có đầu vào và kết quả mong đợi trước khi viết tính năng. Với lỗi đã gặp, xác nhận bài test tái hiện được lỗi trên mã cũ.
- Chạy kiểm tra nhanh trong lúc sửa. Kiểm tra cả trường hợp sai cấu hình, thiếu mục tiêu, thoát giữa chừng và nạp lại.
- Chạy đầy đủ các bài kiểm thử trước khi đóng gói. Với thay đổi liên quan đến sự kiện, thời gian hoặc plugin bên ngoài, thử thêm trên máy chủ Paper dùng đúng bộ plugin dự kiến.
- Ghi lại phiên bản, kết quả và cách quay về bản ổn định. Chỉ đưa vào ghi chú phát hành những tính năng đã được xác nhận.

## Trạng thái triển khai (`v3.3.0-mc.26.x`)

| Đợt | Thành phần chính đã triển khai | Test hợp đồng (`@Tag("contract")`) |
| --- | --- | --- |
| Đợt 1 | `PackValidatorEngine` (`/mx validate [path]`), `TargeterConditionEvaluator.validateCondition(...)`, `MxFilterTargeter.selectFilteredAndSorted(...)` (sync-safe), `RaytraceEngine.traceContinuous(...)` & giao cắt `intersectRayAabb` theo đoạn | `Phase1TargetAndRaytraceContractTest` (6 ca) |
| Đợt 2 | `ChainProjectileState` (`HOMING`/`INSTANT`, đổi đích giữa đường giữ tốc độ, `onEndSkill` chạy đúng 1 lần) tích hợp `ChainMissileEngine`; `ScalingEngine` hỗ trợ cấp 1 + `previewLevels` + `RuleSources`, `MobScalingListener` lưu base stats bất biến & tự tính lại khi đổi thế giới (`/mx scaling preview`) | `Phase2ProjectileAndScalingContractTest` (3 ca) |
| Đợt 3 | `ExpressionEngine.precompileAll(...)`, `OriginType.PIN` + `AnchorMissingPolicy` tích hợp `MetaSkillParameterService`; `DamageAuditEntry`, `castId` & quy tắc khiên tách biệt (`maxBlockDamage`, `consumeChargeOnPassThrough`) trên `DamageEngine`/`MxOnDamagedMechanic`/`MythicDamageListener`; `EncounterManager` cách ly theo `encounterId` | `Phase3SkillOriginShieldEncounterContractTest` (4 ca) |
| Đợt 4 | `EngineProfiler` (`p50`, `p95`, `p99`, `targetsScanned`, `allocatedBytes`, `/mx debug perf`), `AsyncAiSnapshotExecutor.validateResult(...)`, `SafeParticleSpawner.computeLodParticleCount(...)` & `spawnWithLod(...)` | `Phase4PerfAndLodContractTest` (3 ca) |

