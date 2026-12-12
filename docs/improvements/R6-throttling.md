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

## 4. Thực nghiệm
`benchmark/phase2/s_r6_bot.py`: một bot chạy hết tốc độ (4 và 16 kết nối) **cùng lúc** với 16 client của 5.000 tài khoản thường; người dùng thường cũng được đo khi chạy một mình. Phase 2 chạy với giới hạn bật. Nguồn số: [benchmark/REPORT.md](../../benchmark/REPORT.md) (local: [comparison.md](../results/comparison.md); Kaggle: [comparison.md](../../benchmark/kaggle/results/comparison.md)). Thứ tự A B B A, 2 phiên mỗi bản; local ghi median (min-max), Kaggle ghi giá trị phiên s1; s2.

| Chỉ số (bot 16 kết nối) | Nền | Phase 1 (không giới hạn) | Phase 2 (có giới hạn) |
|---|---|---|---|
| Bot: tỷ lệ 429 | Local | 0 | 0,996 |
| Bot: tỷ lệ 429 | Kaggle | 0; 0 | 0,996; 0,997 |
| Người dùng thường: tỷ lệ 429 | Local, Kaggle | 0 | 0 |
| p95 người thường khi có bot / một mình | Local | 2,06 | 1,10 |
| p95 người thường khi có bot / một mình | Kaggle | 2,12; 1,99 | 1,37; 1,35 |
| RPS người thường khi có bot | Local | 477 | 688 |
| RPS người thường khi có bot | Kaggle | 874; 950 | 1.189; 1.239 |
| RPS người thường một mình | Local | 1.035 | 796, ×0,77 |
| RPS người thường một mình | Kaggle | 1.632; 1.753 | 1.939; 1.989, ×1,16 |

Với bot 4 kết nối (local): bot bị 429 99,5%, người thường 0%. Tiêu chí H5 đạt trên cả hai nền. Tắt Redis giữa chừng chưa đo tải; hành vi circuit breaker chỉ kiểm bằng `RedisRateLimitTests`. RPS người thường chạy một mình trên local thấp hơn Phase 1 (0,77) nhưng trên Kaggle không thấp hơn (1,16); nguyên nhân chưa xác định.

## 5. Đánh đổi
Ngưỡng quá thấp chặn nhầm người dùng thật, quá cao thì bot vẫn lọt; các giá trị khởi điểm (swipe 30/5, chat 20/2, auth 10/0,2, SSE 5/0,1) phải chỉnh sau khi đo tải hợp lệ. Khi mạch Redis mở, giới hạn chỉ đúng theo từng instance (với 2 instance, bot có thể đạt gấp đôi). IP sau NAT chung dùng chung hạn mức auth.
