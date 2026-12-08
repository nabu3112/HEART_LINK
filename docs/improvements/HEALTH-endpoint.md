# Health endpoint: `/health/live` và `/health/ready`

**Người phụ trách:** Người 4 · **Mẫu trong slide:** *Health Endpoint Monitoring* (bài Độ tin cậy).

## 1. Vấn đề
Khi chạy 2 instance sau nginx, cần biết instance nào còn phục vụ được. Phase 1 không có endpoint kiểm tra sức khỏe.

## 2. Lý thuyết (đúng như slide)
Tách hai loại: **live** (tiến trình còn trả lời, *không gọi DB* để DB chậm không làm orchestrator khởi động lại ứng dụng oan) và **ready** (kiểm tra phụ thuộc bắt buộc, có timeout, lỗi thì 503 để ngừng gửi request tới máy đó). Endpoint chỉ báo tình trạng; việc loại máy khỏi luồng do bộ cân bằng tải hoặc compose `depends_on`/`healthcheck` làm.

## 3. Vì sao hiệu quả
- `live` rẻ (không I/O) nên gọi dày cũng không tốn tài nguyên.
- `ready` dùng `select 1` với timeout 1 giây và `PING` Redis; vì mỗi lần hỏi là một request thật, compose chỉ hỏi mỗi 10 giây (xem phần "hỏi định kỳ cũng tốn tài nguyên" trong slide).
- nginx bản miễn phí chỉ có kiểm tra bị động (`max_fails`, `fail_timeout`), nên kiểm tra chủ động nằm ở `healthcheck` của compose.

## 4. Thực nghiệm
Tắt `postgres` rồi gọi `/health/ready` trên từng instance → 503 trong ≤ 1 giây; `/health/live` vẫn 200. Tắt `app1`: nginx chuyển toàn bộ sang `app2`, tỉ lệ lỗi phía client sau `fail_timeout` bằng 0.

## 5. Đánh đổi
Kiểm tra càng sâu và càng dày thì phát hiện lỗi càng nhanh nhưng tốn tài nguyên; endpoint không có xác thực nên chỉ trả trạng thái chung, không lộ chi tiết nội bộ.
