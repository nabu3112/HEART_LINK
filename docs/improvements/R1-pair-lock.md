# R1 – Khóa theo cặp người dùng thay cho khóa hàng (swipe)

**Người phụ trách:** Người 1 · **Mẫu:** ngoài slide (giảm phạm vi khóa / lock granularity).

## 1. Vấn đề
Phase 1 xử lý swipe bằng `SELECT ... FOR UPDATE` trên **cả hai hàng `users`** (theo thứ tự id tăng dần) để hai lượt like ngược nhau A→B và B→A thấy nhau và chỉ tạo một match. Hậu quả: mọi swipe vào cùng một người nổi tiếng B đều xếp hàng chờ khóa hàng B dù chúng thuộc các cặp khác nhau (A1-B, A2-B, ...). Số liệu Phase 1: tải Zipf làm RPS giảm 1.299 → 1.119 với 6 backend chờ khóa; báo cáo cục bộ cho thấy 1.035 → 297 RPS ở 24 client trên một hồ sơ nóng. Giao dịch giữ khóa trong lúc còn đọc, ghi swipe, tạo match và notification nên thời gian giữ khóa dài.

## 2. Lý thuyết
Khóa chỉ nên bao đúng tập dữ liệu cần được tuần tự hóa (**giảm độ hạt khóa**, hay *lock granularity*). Điều kiện đúng ở đây chỉ liên quan tới **cặp không có thứ tự {A,B}**: hai giao dịch xung đột khi và chỉ khi cùng một cặp. PostgreSQL có *advisory lock* theo khóa số nguyên do ứng dụng tự đặt. `pg_advisory_xact_lock(key)` giữ đến khi giao dịch kết thúc, nên không cần mở khóa thủ công và không rò rỉ khi lỗi.

## 3. Vì sao hiệu quả
- `PairLock.pairKey(a, b)` chuẩn hóa (min, max) rồi băm 64 bit, nên `(A,B)` và `(B,A)` cho cùng khóa còn `(A,B)` và `(A,C)` khác khóa: chỉ đúng cặp xung đột mới chờ nhau.
- Ở mức `READ_COMMITTED`, truy vấn "đối phương đã like chưa" thấy dữ liệu đã commit của giao dịch giữ khóa trước, nên hai like ngược nhau luôn có một bên thấy bên kia: đúng một match, hai notification.
- Hai cặp khác nhau có thể trùng khóa băm: hậu quả chỉ là chờ nhau thừa (rất hiếm), không sai kết quả.
- Không còn khóa hàng `users` nên không còn thứ tự khóa, và `findByIdForUpdate` bị xóa.

## 4. Thực nghiệm
- Đúng đắn: `PairLockTests` – cặp khác nhau chung một user không chặn nhau, cùng cặp theo cả hai chiều thì chờ; 100 vòng like ngược đồng thời tạo đúng 100 match và 200 notification.
- Kiểm tra SQL trên PostgreSQL 16: khóa cặp (1,2) giữ 2 s; lấy khóa (1,3) chờ 34 ms, lấy khóa (2,1) chờ ~1.5 s.
- Hiệu năng: `benchmark/phase2/s_r1_zipf.py` (24 client: lưu lượng đều, Zipf 60% vào 10 hồ sơ, hot 100% vào một hồ sơ). Nguồn số: [benchmark/REPORT.md](../../benchmark/REPORT.md) (local: [comparison.md](../results/comparison.md); Kaggle: [comparison.md](../../benchmark/kaggle/results/comparison.md)). Thứ tự A B B A, 2 phiên mỗi bản; local ghi median (min-max), Kaggle ghi giá trị phiên s1; s2.

| Chỉ số | Nền | Phase 1 | Phase 2 |
|---|---|---|---|
| RPS swipe một hồ sơ nóng | Local | 314 (246-382) | 792 (787-796), ×2,52 |
| RPS swipe một hồ sơ nóng | Kaggle | 864; 919 | 1.789; 1.843, ×2,04 |
| RPS hot / RPS đều | Local | 0,357 | 1,07 |
| RPS hot / RPS đều | Kaggle | 0,58; 0,57 | 1,09; 1,11 |
| p95 swipe hot (ms) | Local | 108 | 35,4 |
| p95 swipe hot (ms) | Kaggle | 44,2; 41,2 | 17,9; 17,7 |
| RPS lưu lượng đều | Local | 902 (827-976) | 742 (712-771), ×0,82 |
| RPS lưu lượng đều | Kaggle | 1.478; 1.611 | 1.646; 1.660, ×1,07 |

Tiêu chí H1 (RPS hot >= 0,8 × RPS đều và cao hơn Phase 1) đạt trên cả hai nền. S3 của notebook Kaggle (swipe đồng thời hai chiều): 1.150/1.150 match, 0 deadlock, 0 vi phạm bất biến ở cả hai bản. Lưu lượng đều trên local chậm hơn 18%; chưa tách được phần do R1 với phần do bulkhead (R3).

## 5. Đánh đổi
Khóa advisory nằm ngoài bảng nên cần giữ quy ước "mọi đường đi tạo match đều gọi `PairLock`". Chỉ có một đường đó (`SwipeService`), nên chấp nhận được.
