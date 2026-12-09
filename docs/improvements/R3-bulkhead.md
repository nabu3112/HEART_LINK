# R3 – Bulkhead: swipe không được chiếm hết kết nối database

**Người phụ trách:** Người 4 · **Mẫu trong slide:** *Bulkhead* (bài Độ tin cậy).

## 1. Vấn đề
Các chức năng dùng chung một pool Hikari (10 kết nối). Khi nhiều swipe cùng chờ khóa của một hồ sơ nổi tiếng, mỗi swipe giữ một kết nối trong lúc chờ. Mười swipe là đủ cạn pool, và một người chỉ muốn đọc tin nhắn cũng phải chờ kết nối dù không liên quan tới hồ sơ đó.
Số liệu baseline (local, commit `6703b4f`): p95 đọc chat từ **4,88 ms** (chỉ đọc) lên **167,78 ms** khi có 48 client swipe; số lượt đọc chat mỗi giây giảm 56%.

## 2. Lý thuyết
*Bulkhead* (vách ngăn, slide Độ tin cậy): chia tài nguyên thành các khoang riêng để sự cố ở một khoang không lan sang khoang khác, giống khoang kín nước của tàu. Đánh đổi nêu trong slide: tốn tài nguyên hơn dùng chung, và phải chia khoang theo nghiệp vụ, đừng quá vụn.
Cách chia ở đây: *khoang swipe* tối đa 6 yêu cầu đồng thời; 4 kết nối còn lại của pool luôn dành cho phần khác. Khoang cài bằng semaphore (Resilience4j `Bulkhead`) chứ không tách pool riêng, vì tách pool làm tổng số kết nối khó khớp với `max_connections` của PostgreSQL. (Ngoài slide: lý do chọn semaphore thay cho pool riêng. Theo slide cần phân biệt: Throttling hạn chế request từ ngoài vào, Bulkhead chia tài nguyên bên trong.)

## 3. Vì sao hiệu quả
Semaphore nằm trong một servlet filter, **trước** khi service mở transaction. Swipe thứ 7 trở đi chờ tối đa 200 ms rồi bị từ chối bằng 503 + `Retry-After: 1`; nó chưa từng mượn kết nối nên không làm cạn pool. Tối đa 6 kết nối bị swipe giữ, nên đọc chat luôn có ít nhất 4 kết nối. Độ trễ của chat không còn phụ thuộc số swipe đang xếp hàng.

## 4. Thực nghiệm (điền sau khi đo)
Kịch bản `benchmark/phase2/s_r3_mixed.py`: 8 client đọc chat + 48 client swipe vào hồ sơ nóng, lặp ≥ 5 lần.
| Chỉ số | Baseline Phase 1 | Sau cải tiến |
|---|---|---|
| p95 đọc chat khi có swipe (ms) | 167,78 | _đo_ |
| RPS đọc chat | 57,09 | _đo_ |
| RPS swipe thành công | _đo baseline_ | _đo_ |
| Tỉ lệ swipe bị 503 | 0 | _đo_ |
Ghi thêm: thời gian chờ kết nối Hikari và số tiến trình chờ khóa.

## 5. Đánh đổi
Một phần swipe bị từ chối sớm (client thử lại theo `Retry-After`) đổi lấy việc các chức năng khác không bị kéo chậm. 6/10 là giá trị khởi điểm; chọn lại theo kích thước pool và tỉ lệ 503 chấp nhận được.
