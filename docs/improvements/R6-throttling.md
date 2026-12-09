# R6 – Giới hạn tần suất (Throttling) và Circuit Breaker cho Redis

**Người phụ trách:** Người 4 · **Mẫu trong slide:** *Throttling*, *Gatekeeper/Offloading* (bài Bảo mật), *Circuit Breaker* (bài Độ tin cậy). **Ngoài slide:** thuật toán token bucket, script Lua nguyên tử.

## 1. Vấn đề
JWT chỉ cho biết *ai* gọi, không giới hạn *bao nhiêu lần*. Một tài khoản hợp lệ chạy script có thể quẹt hàng nghìn hồ sơ hoặc gửi tin liên tục, làm tăng ghi vào database, chiếm kết nối và làm chậm người dùng bình thường.

## 2. Lý thuyết
- **Đúng thuật ngữ slide:** đây là *Throttling* (bên **nhận** tự vệ: từ chối bằng 429 kèm "bao lâu thì thử lại", slide Hiệu năng & chịu tải), không phải *Rate Limiting* (bên **gửi** tự giảm tốc để không vượt hạn mức dịch vụ khác).
- **Gatekeeper/Offloading:** kiểm tra đặt ở cửa vào (nginx `limit_req` thô theo IP, và bộ lọc ứng dụng theo user) thay vì rải trong từng service.
- **Token bucket (ngoài slide):** mỗi khóa có một "thùng" chứa tối đa `capacity` token, nạp `refill` token mỗi giây; mỗi request lấy 1 token; hết token thì từ chối. `capacity` cho phép dồn một đợt ngắn (người dùng thật quẹt liên tục vài giây), `refill` là tốc độ bền vững. Thời gian chờ báo cho client = `ceil((1 - tokens) / refill)`.
- **Nhiều instance:** bộ đếm trong bộ nhớ chỉ đúng với 1 instance; nên thùng nằm trong Redis. Một script Lua thực hiện "đọc, nạp lại, trừ, ghi" trong một lệnh nên không có race giữa các instance, và dùng đồng hồ của Redis nên lệch giờ giữa các máy không ảnh hưởng.
- **Circuit Breaker (slide Độ tin cậy):** nếu Redis lỗi, mỗi request sẽ chờ timeout. Breaker đếm lỗi gần đây; vượt ngưỡng thì *mở mạch*, bỏ qua Redis ngay và dùng bộ đếm cục bộ; sau một lúc thử lại (nửa mở). Breaker không sửa Redis, chỉ ngăn lỗi kéo dài lan ra người dùng; đây là fallback đúng như slide yêu cầu ("cần phương án dự phòng").

## 3. Vì sao hiệu quả
- Bot bị chặn ngay ở request thứ `capacity + 1` rồi chỉ qua được `refill` request mỗi giây; tải vào database giảm theo.
- Người dùng bình thường ít khi vượt 5 swipe/giây nên không bị chặn (cần xác nhận bằng số đo).
- Khi Redis chết, độ trễ không tăng (mạch mở nên không chờ timeout 500 ms mỗi request) và giới hạn vẫn còn, chỉ là theo từng instance.

## 4. Thực nghiệm (điền sau khi đo)
`benchmark/phase2/s_r6_bot.py`, lặp ≥ 5 lần.
| Chỉ số | Không giới hạn (Phase 1) | Có giới hạn |
|---|---|---|
| Bot: tỉ lệ 429 | 0 | _đo_ |
| Bot: request/giây được xử lý | _đo_ | _đo_ (≈ refill) |
| Người dùng thường: tỉ lệ 429 | 0 | _đo_ (kỳ vọng 0) |
| p95 người dùng thường (ms) | _đo_ | _đo_ |
| Tắt Redis giữa chừng: tỉ lệ lỗi 5xx | — | _đo_ (kỳ vọng 0) |

## 5. Đánh đổi
Ngưỡng quá thấp chặn nhầm người dùng thật, quá cao thì bot vẫn lọt; các giá trị khởi điểm (swipe 30/5, chat 20/2, auth 10/0,2, SSE 5/0,1) phải chỉnh sau khi đo tải hợp lệ. Khi mạch Redis mở, giới hạn chỉ đúng theo từng instance (với 2 instance, bot có thể đạt gấp đôi). IP sau NAT chung dùng chung hạn mức auth.
