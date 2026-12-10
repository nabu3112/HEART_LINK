# A7 – Ghi SSE bất đồng bộ, hàng đợi có giới hạn cho từng kết nối

**Người phụ trách:** Người 3 · **Mẫu:** ngoài slide (tách ghi mạng khỏi luồng xử lý; backpressure).

## 1. Vấn đề
Phase 1 gửi sự kiện SSE **ngay trong luồng request** sau khi commit: `emitter.send(...)` là ghi mạng đồng bộ. Một client chậm hoặc treo (cửa sổ TCP đầy) làm luồng request của người vừa quẹt/nhắn bị giữ lại, và khi lặp qua danh sách kết nối thì một kết nối chậm làm chậm cả các kết nối phía sau. Một lượt like khớp cặp phát cho hai người; lỗi hoặc chậm ở một người ảnh hưởng người kia.

## 2. Lý thuyết
Tách **producer** (luồng request) khỏi **consumer** (ghi mạng) bằng hàng đợi (producer-consumer). Hàng đợi **có giới hạn** tạo *backpressure*: khi consumer không theo kịp, thay vì tích lũy bộ nhớ vô hạn hay chặn producer, ta ngắt kết nối chậm; client tự kết nối lại (`reconnectTime`) và lấy phần bị lỡ từ lịch sử REST (thông báo, tin nhắn có tham số `after`). Đây là dạng *load shedding* ở mức một kết nối.

## 3. Vì sao hiệu quả
- `deliver()` chỉ `offer` vào `ArrayBlockingQueue` (độ dài `app.sse.queue-capacity`, mặc định 64) rồi trả về: thời gian của producer không phụ thuộc vào mạng.
- Tối đa một luồng ghi cho mỗi kết nối tại một thời điểm (cờ `draining`), nên thứ tự sự kiện được giữ; bốn luồng `sse-writer` dùng chung cho mọi kết nối.
- Hàng đợi đầy → `close(connection)`: một client chậm không ảnh hưởng người khác.
- Việc phát sự kiện sau commit chuyển sang `MatchEventRelay` + `EventBus` (xem R4); `NotificationStream` chỉ còn quản lý kết nối cục bộ qua `LocalDelivery`.

## 4. Thực nghiệm (`AsyncSseTests`)
- 20 sự kiện cho một client bị treo: `deliver` chạy xong trong dưới 200 ms và kết nối vẫn còn.
- Client treo, hàng đợi 4, gửi 50 sự kiện → kết nối bị đóng (`connectionCount() == 0`).
- 10 sự kiện cho người dùng 1 đến đúng thứ tự, người dùng 2 không nhận gì.

## 5. Đánh đổi
Một sự kiện đã vào hàng đợi có thể mất nếu server tắt đột ngột hoặc kết nối bị ngắt; thông báo vẫn được lưu trong DB nên client lấy lại qua REST. SSE không đảm bảo giao đúng một lần.
