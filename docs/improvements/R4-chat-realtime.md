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
- `benchmark/phase2/s_r4_chat.py`: so req/s của polling với số request nền khi dùng push, và độ trễ POST → sự kiện (p50, p95). Điền số đo vào `docs/results/summary.md`.

## 5. Đánh đổi
Mỗi người dùng đang online giữ một kết nối mở (đã bị chặn trần bởi rate limit SSE). Sự kiện không đảm bảo giao đúng một lần nên client vẫn phải gọi lại lịch sử khi kết nối lại.
