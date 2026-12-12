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

## 4. Thực nghiệm
Kịch bản `benchmark/phase2/s_r3_mixed.py`: 8 client đọc chat, chạy một mình rồi cùng 48 client swipe vào hồ sơ nóng. Nguồn số: [benchmark/REPORT.md](../../benchmark/REPORT.md) (local: [comparison.md](../results/comparison.md); Kaggle: [comparison.md](../../benchmark/kaggle/results/comparison.md)). Thứ tự A B B A, 2 phiên mỗi bản; local ghi median (min-max), Kaggle ghi giá trị phiên s1; s2.

| Chỉ số | Nền | Phase 1 | Phase 2 |
|---|---|---|---|
| p95 đọc chat khi có swipe (ms) | Local | 109 (101-118) | 14 (13,9-14), ×0,13 |
| p95 đọc chat khi có swipe (ms) | Kaggle | 71,1; 64,9 | 27,3; 28,8, ×0,41 |
| p95 chat khi có swipe / một mình | Local | 12 | 1,74 |
| p95 chat khi có swipe / một mình | Kaggle | 10,2; 10,2 | 4,6; 4,9 |
| RPS đọc chat khi có swipe | Kaggle | 229; 247 | 531; 493, ×2,15 |
| RPS swipe | Local | 535 (451-620) | 498 (497-499), ×0,93 |
| RPS swipe | Kaggle | 1.209; 1.295 | 1.317; 1.384, ×1,08 |

Tiêu chí H3 (p95 chat tăng không quá 3 lần) đạt trên local, **không đạt trên Kaggle** (4,6–4,9 lần), dù giảm nhiều so với Phase 1. Trong S3 của notebook Kaggle, Phase 2 trả 503 cho một phần swipe dồn dập (550 đến 1.926 lần thử lại mỗi lượt), không mất match nào. So sánh này gộp cả R1 và R3; thí nghiệm tách riêng bulkhead (`--app.bulkhead.swipe.max-concurrent=1000`) chưa chạy.

## 5. Đánh đổi
Một phần swipe bị từ chối sớm (client thử lại theo `Retry-After`) đổi lấy việc các chức năng khác không bị kéo chậm. 6/10 là giá trị khởi điểm; chọn lại theo kích thước pool và tỉ lệ 503 chấp nhận được.
