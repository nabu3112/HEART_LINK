# Chat text theo match (Phase 2)

Một match đang hoạt động là một cuộc trò chuyện giữa hai người. Tin nhắn lưu trong bảng `messages`, với FK `match_id` đến `matches` và `sender_id` đến `users`, chỉ mục `(match_id, id)`. Bảng do Flyway tạo (`V1__baseline.sql`); Hibernate chỉ kiểm tra schema khớp entity (`ddl-auto=validate`).

Phase 2 thêm đẩy tin qua SSE (`message.created`), đọc tin mới bằng `after`, kiểm tra quyền trước khi khóa match và giới hạn tần suất gửi. Lý do và số đo: [R4](../../docs/improvements/R4-chat-realtime.md), [A5](../../docs/improvements/A5-lock-after-authz.md), [A7](../../docs/improvements/A7-async-sse.md), [R6](../../docs/improvements/R6-throttling.md).

## Gửi tin

```http
POST /api/v1/matches/42/messages
Authorization: Bearer <access_token>
Content-Type: application/json

{ "content": "Chào bạn!" }
```

Response `201`:

```json
{
  "id": 124,
  "sender_id": 1,
  "content": "Chào bạn!",
  "created_at": "2026-10-28T09:00:00Z"
}
```

Nội dung không được rỗng hoặc chỉ chứa khoảng trắng, tối đa 2.000 ký tự Java. Backend lấy người gửi từ JWT.

Thứ tự xử lý: đọc match không khóa và kiểm tra người gửi thuộc match đang hoạt động; chỉ khi đúng mới khóa bản ghi match (`SELECT … FOR UPDATE`) đến lúc transaction kết thúc rồi lưu tin. Người ngoài vì vậy nhận `403` ngay, không phải xếp hàng chờ khóa của match người khác. Unmatch dùng cùng bản ghi nên phải chờ thao tác gửi hoàn tất hoặc ngược lại; nếu unmatch hoàn tất trước, request gửi sau bị từ chối.

Mỗi người gửi có hạn mức 20 tin dồn liền, sau đó 2 tin mỗi giây (token bucket); vượt hạn mức nhận `429 RATE_LIMITED` kèm header `Retry-After`. Gửi lại POST tạo một tin mới; chat không dùng `Idempotency-Key` (chỉ swipe có).

## Nhận tin mới qua SSE

Người nhận giữ một kết nối `GET /api/v1/notifications/stream` (dùng chung với thông báo match). Sau khi transaction gửi tin commit, server đẩy cho người còn lại trong match:

```text
id: 124
event: message.created
data: {"match_id":42,"message_id":124,"sender_id":1}
```

Sự kiện chỉ chứa id, không chứa nội dung. Client gọi `GET …/messages?after=<id cuối đã có>` để lấy nội dung, nên lịch sử trong database vẫn là nguồn chính: mất một sự kiện (mất mạng, server khởi động lại, client chậm bị ngắt) không làm mất tin. Sự kiện không bảo đảm giao đúng một lần; khi kết nối lại, client đọc lại lịch sử.

Server ghi SSE bất đồng bộ: mỗi kết nối có hàng đợi tối đa 64 sự kiện (`app.sse.queue-capacity`); client không theo kịp bị ngắt và trình duyệt kết nối lại sau 3 giây. Khi chạy hai instance sau nginx, sự kiện đi qua Redis pub/sub nên người nhận ở instance khác vẫn nhận được. Mở kết nối SSE cũng có hạn mức (5 lần dồn liền, sau đó 1 lần mỗi 10 giây).

## Đọc lịch sử

```http
GET /api/v1/matches/42/messages?limit=20
Authorization: Bearer <access_token>
```

```json
{
  "items": [
    { "id": 124, "sender_id": 1, "content": "Chào bạn!", "created_at": "2026-10-28T09:00:00Z" }
  ],
  "next_before": null
}
```

| Cách gọi | Kết quả |
|---|---|
| Không `before`, không `after` | Trang mới nhất, ID giảm dần |
| `before=<next_before>` | Trang cũ hơn, ID giảm dần; `next_before: null` là hết lịch sử |
| `after=<id cuối đã có>` | Chỉ tin có ID lớn hơn, **ID tăng dần**; rỗng khi đã đủ. Dùng sau khi nhận `message.created` |
| `before` cùng `after` | `400 VALIDATION_ERROR` |

`limit` mặc định 20, cho phép 1–50. Query luôn lọc theo match nên ID của match khác không làm lộ tin nhắn.

Cả hai API yêu cầu JWT và người dùng tồn tại. Người ngoài match nhận `403 MATCH_FORBIDDEN`; thành viên của match đã huỷ hoặc match không tồn tại nhận `404 MATCH_NOT_FOUND`. Huỷ match giữ lịch sử trong database nhưng chặn gửi/đọc mới. Request đọc đã được chấp nhận trước khi unmatch có thể vẫn hoàn tất.

Client vẫn có thể polling (gọi GET định kỳ) như Phase 1; khi đã mở SSE thì không cần. Chưa có trạng thái đã xem, sửa/xoá tin hay gửi ảnh. Client hiển thị nội dung dưới dạng text, không render thành HTML.

## Kiểm tra

Chạy trong `heartlink/`, dùng riêng PostgreSQL test (cổng 55432):

```powershell
docker compose -f docker-compose.test.yml up -d --wait
$env:HEARTLINK_DB_TESTS="true"
.\mvnw.cmd "-Dtest=Phase1ApiTests,ChatRealtimeTests,ChatLockTests,AsyncSseTests" test
docker compose -f docker-compose.test.yml stop
```

| Test | Kiểm tra |
|---|---|
| `Phase1ApiTests` | JWT, nội dung, phân trang `before`, lưu tin hai chiều, chặn người ngoài và cursor chéo match, chặn truy cập sau unmatch |
| `ChatRealtimeTests` | Gửi tin phát đúng một `message.created` cho người còn lại; người bị từ chối không phát gì; `after` trả tin mới tăng dần; `after` cùng `before` bị 400 |
| `ChatLockTests` | Match đang bị khóa, người ngoài gọi gửi vẫn bị từ chối trong dưới 1 giây |
| `AsyncSseTests` | Client treo không làm chậm bên gửi; hàng đợi đầy thì ngắt kết nối; giữ thứ tự sự kiện |

Thử bằng tay: [docs/match-chat-demo.http](../../docs/match-chat-demo.http) và README mục 8.
