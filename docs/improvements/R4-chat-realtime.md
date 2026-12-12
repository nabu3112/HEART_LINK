# R4 – Chat realtime bằng SSE thay cho polling

**Người phụ trách:** Người 3 · **Mẫu:** ngoài slide (server push; publish/subscribe với sự kiện sau commit).

## 1. Vấn đề
Phase 1 chat không có đẩy tin: client hỏi lại `GET /matches/{id}/messages` mỗi 2 giây. Đo Phase 1: 1.000 người dùng ≈ 499 req/s và ≈ 0,78 lõi CPU chỉ để hỏi "có gì mới không", phần lớn trả về rỗng; tin nhắn đến chậm tối đa 2 giây.

## 2. Lý thuyết
Đảo chiều từ *pull* sang *push*: server giữ sẵn kết nối SSE (đã có cho match) và đẩy sự kiện khi có tin mới. Chi phí tỉ lệ với số tin thực sự được gửi, không phải với số người dùng × tần suất hỏi. Sự kiện chỉ phát **sau khi giao dịch commit** (`@TransactionalEventListener`), để không báo cho người nhận một tin có thể bị rollback. Payload chỉ chứa id (`match_id`, `message_id`, `sender_id`); client gọi `GET ...?after=<id cuối đã có>` để lấy nội dung, nên lịch sử trong DB vẫn là nguồn sự thật, mất một sự kiện không làm mất dữ liệu.

## 3. Vì sao hiệu quả
- Số request nền giảm từ N/2 req/s xuống gần 0 (chỉ heartbeat 15 giây).
- Độ trễ tin nhắn giảm từ trung bình 1 giây (tối đa 2 giây) xuống thời gian ghi SSE.
- `after` làm việc lấy bù rẻ: truy vấn theo khóa `(match_id, id)`, chỉ trả phần mới.
- Ghi SSE bất đồng bộ (A7) và qua `EventBus` (Redis ở lớp 2) nên cùng cơ chế chạy được với nhiều instance.

## 4. Thực nghiệm
- `ChatRealtimeTests`: gửi tin → đúng một `message.created` tới người còn lại với payload đúng định dạng; người ngoài bị từ chối thì không phát gì; `after` trả tin mới theo thứ tự cũ → mới và rỗng khi đã đủ; `after` kèm `before` bị 400.
- `benchmark/phase2/s_r4_chat.py` (200 người, 50 tin): so req/s của polling với push và đo độ trễ POST → sự kiện. Nguồn số: [benchmark/REPORT.md](../../benchmark/REPORT.md) (local: [comparison.md](../results/comparison.md); Kaggle: [comparison.md](../../benchmark/kaggle/results/comparison.md)). Thứ tự A B B A, 2 phiên mỗi bản; local ghi median (min-max), Kaggle ghi giá trị phiên s1; s2.

| Chỉ số | Nền | Phase 1 | Phase 2 |
|---|---|---|---|
| Độ trễ POST → sự kiện, p50 (ms) | Local | không có push (tối đa 2.000 theo chu kỳ polling) | 8,1 (7-9,2) |
| Độ trễ POST → sự kiện, p95 (ms) | Local | | 15,6 (12,3-18,8) |
| Độ trễ p50 (ms); tin nhận được | Kaggle | không có push | 6,3; 6,0 — 50/50 |
| Request khi polling 2 giây, 200 người (req/s) | Local | 93,3 | 95 |
| Sự kiện SSE mất ở 3.000 kết nối (S5, trên 200) | Kaggle | 3; 7 | 0; 0 |

Dòng polling đo cùng một cách trên cả hai bản (Phase 2 vẫn hỗ trợ polling); lợi ích là client dùng push thì không cần các request đó. Dòng S5 là bằng chứng cho ghi SSE bất đồng bộ (A7) nhiều hơn cho R4. Tiêu chí H4 (p95 <= 100 ms) đạt. Chưa đo 1.000 kết nối như báo cáo Phase 1; phần Redis hai instance chỉ kiểm bằng test.

## 5. Đánh đổi
Mỗi người dùng đang online giữ một kết nối mở (đã bị chặn trần bởi rate limit SSE). Sự kiện không đảm bảo giao đúng một lần nên client vẫn phải gọi lại lịch sử khi kết nối lại.

## 6. Nhiều instance: `EventBus` qua Redis (lớp 2)
Với hai instance sau nginx, người nhận có thể giữ kết nối SSE ở instance khác với instance xử lý request gửi. `RedisEventBus` publish sự kiện lên kênh `heartlink.events`; mọi instance đều subscribe và đẩy tới các kết nối cục bộ của mình (`LocalDelivery`). Bật bằng `app.redis.enabled=true` (profile `docker`); mặc định dùng `InProcessEventBus`. Nếu Redis không phản hồi, instance phát vẫn giao cho kết nối của chính nó (Circuit-breaker-style degrade), người ở instance khác lấy bù qua REST. Mã hóa sự kiện dùng chuỗi Base64 có phân cách (`EventCodec`), không dùng serialization của Java để tránh rủi ro giải mã dữ liệu lạ.

Kiểm thử: `EventCodecTests` (không cần Redis); `RedisEventBusTests` (đặt `HEARTLINK_REDIS_TESTS=true`, Redis ở cổng 56379): sự kiện từ instance A tới cả A và B; Redis không tới được thì vẫn giao cục bộ.
