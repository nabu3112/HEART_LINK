> **Bảng dưới là lượt đo thử đầu tiên của Phase 2 (một bản, cột Phase 1 lấy từ báo cáo của máy khác), đã được thay bằng thực nghiệm A B B A cùng máy.** Số dùng trong báo cáo: [benchmark/REPORT.md](../../benchmark/REPORT.md) (local: [comparison.md](comparison.md); Kaggle: [benchmark/kaggle/results/comparison.md](../../benchmark/kaggle/results/comparison.md)). File này được giữ để lưu lịch sử và vì mục cuối ghi kết quả bộ kiểm thử.

# Tổng hợp kết quả thực nghiệm Phase 2

Mốc Phase 1 lấy từ báo cáo benchmark của nhóm Phase 1. Cột Phase 2 là số đo trên **một laptop Windows 11, JDK 24, PostgreSQL 16 trong Docker**
(`shared_buffers=512MB`, `max_connections=200`), JVM `-Xms1g -Xmx2g`, Hikari mặc định, dữ liệu từ `benchmark/phase2/seed.py` (50.000 người dùng),
giá trị là **median của các lần lặp** (script in cả min và max, xem `benchmark/phase2/results/*.csv`).

## Lưu ý khi đọc số
- Bộ sinh tải (Python) và ứng dụng chạy **cùng một máy**, nên số tuyệt đối (RPS, p95) bị chặn bởi máy và client. Ví dụ ở H=0, SQL chỉ 0,22 ms nhưng p50 là 11 ms.
- Máy đo Phase 1 khác máy này, vì vậy **không so RPS tuyệt đối giữa hai phase**. So bằng **tỷ lệ suy giảm** (cùng một thiết bị, hai điều kiện) và bằng các chỉ số ít phụ thuộc máy (thời gian SQL, số request nền).
- Giới hạn tần suất (R6) được **tắt** (`--app.ratelimit.enabled=false`) trong R1–R4 và mixed để các request không bị 429 che khuất số liệu; chỉ bật ở R6.
- Chạy một instance, không Redis, không nginx (tầng 1). Tầng 2 (Redis, hai instance) được kiểm bằng kiểm thử (`RedisEventBusTests`, `RedisRateLimitTests`), chưa đo tải.

## Bảng kết quả

| Mã | Cải tiến | Chỉ số | Phase 1 | Phase 2 | Đọc kết quả |
|---|---|---|---|---|---|
| R1 | Khóa theo cặp | RPS swipe: lưu lượng đều → lệch Zipf | 1.299 → 1.119 (-14%); báo cáo cục bộ: 1.035 → 297 (-71%) với một hồ sơ hot | 755 → 763 (+1%, trong phạm vi nhiễu) | Tập trung vào hồ sơ nổi tiếng không còn làm giảm thông lượng |
| R2 | Cursor + watermark | RPS gợi ý, H=0 → H=20.000 | 2.038 → 170 (giữ 8%) | 704 → 508 (giữ 72%) | Suy giảm theo lịch sử quẹt nhẹ hơn nhiều |
| R2 | | SQL thực thi tại H=20.000 (ms) | 14,69 | 3,35 | Vẫn tăng theo H (0,22 → 3,35 ms) nhưng chậm |
| R3 | Bulkhead | p95 đọc chat: một mình → cùng 48 client swipe nóng (ms) | 4,88 → 167,78 (34 lần) | 8,18 → 14,83 (1,8 lần) | Swipe không còn làm nghẽn đọc chat |
| R3 | | p95 swipe khi chịu tải (ms); số request bị từ chối | không áp dụng | 118; 0 | Cái giá: swipe xếp hàng chờ (tối đa 6 swipe cùng lúc) |
| R4 | Chat realtime (SSE) | request nền khi chờ tin mới | 94,5 req/s cho 200 người (khoảng 499 cho 1.000) | 0 request lặp; giữ 200 kết nối mở | Loại bỏ truy vấn lặp |
| R4 | | độ trễ từ lúc gửi tới lúc nhận (ms) | tối đa 2.000 (chu kỳ polling) | p50 5,2; p95 8,0; 50/50 tin nhận được | |
| R6 | Throttling | tỷ lệ 429 của bot (token hợp lệ, không giới hạn tốc độ) | không áp dụng (không giới hạn) | 99,86% (khoảng 3.450 req/s bị từ chối nhanh) | Bot bị chặn gần hết |
| R6 | | tỷ lệ 429 của người dùng thường; p95 (ms) | không áp dụng | 0%; 37 | Không chặn nhầm |
| Tổng | Mixed (swipe + chat + gợi ý) | RPS / p95 (ms) | chưa đo trên cùng điều kiện | chat 610 / 18,2; gợi ý 509 / 21,1; swipe 381 / 118,8 | Đọc chat và gợi ý giữ p95 dưới 22 ms khi swipe chịu tải |

## Hạn chế cần nêu trong báo cáo
- **Khác máy và client chung máy** (xem trên): kết luận dựa trên tỷ lệ, không dựa trên RPS tuyệt đối.
- **Chưa đo Phase 1 trên cùng máy**: ô "chưa đo" của dòng Mixed, và R6 không có mốc Phase 1 vì Phase 1 không có giới hạn tần suất. Muốn chặt hơn, build commit gốc (cha của commit base) và chạy cùng các script.
- **R1** dùng 60% lưu lượng vào 10 hồ sơ hot (Zipf), không phải một hồ sơ duy nhất như báo cáo cục bộ. Lượt đo lưu lượng đều chạy trước nên p95 của nó (56 ms) có thể còn dính giai đoạn làm nóng JVM; không kết luận Zipf "nhanh hơn".
- **R3**: `swipe_rps` dao động 373–494 giữa các lần lặp; nên nêu cả khoảng min–max.
- **R4** chỉ đo độ trễ của 50 tin và 200 kết nối, không đo 1.000 kết nối như báo cáo Phase 1.
- Tầng 2 (Redis, hai instance sau nginx) chưa đo tải.

## Cải tiến kiểm bằng kiểm thử hành vi, không đo bằng tải
R5 (`IdempotencyTests`), A1 (`ProductionConfigTests`), A2 (`PasswordBytesTests`), A3 (`MigrationTests`), A5 (`ChatLockTests`), A7 (`AsyncSseTests`), Health (`HealthControllerTests`).
Kết quả bộ kiểm thử: 92 test, 0 lỗi, 1 bỏ qua (`HeartlinkApplicationTests`, chỉ chạy khi đặt `HEARTLINK_FULL_CONTEXT=true`).
