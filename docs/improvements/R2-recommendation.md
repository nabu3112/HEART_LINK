# R2 – Gợi ý nhanh bất kể lịch sử quẹt dài bao nhiêu

**Người phụ trách:** Người 2 · **Mẫu trong slide:** gần *Index table* (bài DB: dựng sẵn đường truy cập phụ thay vì quét lại); **ngoài slide:** phân trang keyset và bất biến "mốc quét thấp nhất".

## 1. Vấn đề
Truy vấn gợi ý luôn quét `users` từ id nhỏ nhất, loại từng dòng đã quẹt bằng `NOT EXISTS`, rồi lấy 20 dòng đầu. Người đã quẹt H hồ sơ đầu tiên (đúng thứ tự id) buộc PostgreSQL duyệt H dòng chỉ để bỏ đi.
Số liệu Phase 1 (Kaggle): H từ 0 lên 20.000 làm RPS giảm 2.038 → 170, thời gian SQL 0,18 → 14,69 ms (×82), số block đọc ×57. Báo cáo local: ở H = 20.000 PostgreSQL duyệt 20.020 dòng để trả 20 hồ sơ.

## 2. Lý thuyết
- **Offset so với keyset:** `OFFSET k` bắt DB đếm và bỏ k dòng nên chi phí tăng theo k. Phân trang *keyset* thay bằng điều kiện `id > <id cuối đã thấy>` đi thẳng tới vị trí nhờ chỉ mục khóa chính, chi phí không đổi theo vị trí. Đây là thay đổi cursor.
- **Nhưng cursor chưa đủ:** lần mở app mới không có cursor nên vẫn quét từ đầu. Cần *nhớ* vị trí giữa các lần mở app.
- **Mốc quét thấp nhất (low watermark):** bảng `feed_state(user_id, scan_from_id)` giữ bất biến "mọi id ≤ `scan_from_id` (trừ chính mình) đã được người này quẹt". Vì lượt quẹt không bao giờ bị xóa, bất biến chỉ ngày càng đúng. Truy vấn bắt đầu sau `max(cursor, mốc)`. Khi trả trang, nếu truy vấn bắt đầu *đúng tại mốc*, hồ sơ đầu tiên trả về là `f` thì mọi id nhỏ hơn `f` đều đã quẹt (truy vấn đã bỏ qua chúng), nên đẩy mốc lên `f − 1`. Khi client dùng cursor vượt mốc, các hồ sơ bị bỏ qua có thể chưa quẹt nên **không** đẩy mốc. Mốc chỉ tăng (`UPDATE … WHERE cũ < mới`), an toàn khi gọi đồng thời.
- Quan hệ với *Index table* (slide DB): cũng là dựng thêm một cấu trúc phụ để truy vấn khỏi duyệt lại dữ liệu; ở đây cấu trúc phụ có đúng một số cho mỗi người dùng.

## 3. Vì sao hiệu quả
Chi phí mỗi lần gợi ý chỉ còn phụ thuộc số hồ sơ chưa quẹt phải xem để đủ 20, không phụ thuộc H. Với lịch sử "quẹt theo thứ tự id" (trường hợp xấu nhất của Phase 1) quãng cần quét bằng 0. Với lịch sử rải rác, mốc dừng ở khoảng trống đầu tiên và quãng quét còn lại ngắn hơn nhiều so với toàn bộ lịch sử. Tính đúng được giữ nguyên: truy vấn vẫn có `NOT EXISTS` nên hồ sơ đã quẹt ngoài thứ tự không bao giờ quay lại.

## 4. Thực nghiệm
`seed.py` (50.000 người dùng, 6 mức H, 16 tài khoản mỗi mức) rồi `s_r2_recommendations.py`; 8 client, 5 lần lặp mỗi phiên. Nguồn số: [benchmark/REPORT.md](../../benchmark/REPORT.md) (local: [comparison.md](../results/comparison.md); Kaggle: [comparison.md](../../benchmark/kaggle/results/comparison.md)). Thứ tự A B B A, 2 phiên mỗi bản; local ghi median (min-max), Kaggle ghi giá trị phiên s1; s2.

Local, từng mức H (giá trị của phiên s1; s2):

| H | RPS Phase 1 | RPS Phase 2 | SQL Phase 1 (ms) | SQL Phase 2 (ms) |
|---|---|---|---|---|
| 0 | 565; 1.370 | 724; 746 | 0,39; 0,27 | 0,15; 0,16 |
| 1.000 | 899; 1.281 | 606; 615 | 0,89; 0,77 | 0,34; 0,34 |
| 5.000 | 578; 956 | 594; 592 | 3,26; 2,72 | 1,02; 0,94 |
| 10.000 | 459; 731 | 560; 563 | 7,39; 4,65 | 1,74; 1,61 |
| 20.000 | 354; 502 | 515; 512 | 11,90; 9,22 | 3,24; 3,22 |

| Chỉ số | Nền | Phase 1 | Phase 2 |
|---|---|---|---|
| RPS(H=20.000) / RPS(H=0) | Local | 0,496 | 0,699 |
| RPS(H=20.000) / RPS(H=0) | Kaggle | 0,12; 0,12 | 0,47; 0,43 |
| SQL tại H=20.000 (ms) | Kaggle | 12,0; 11,5 | 3,95; 4,80 |
| RPS tại H=0 | Kaggle | 1.834; 1.910 | 1.062; 1.088, ×0,57 |

Thời gian SQL của Phase 2 vẫn tăng theo H nhưng chậm hơn nhiều (0,15 → 3,2 ms so với 0,3 → 10,6 ms). RPS Phase 1 trên local dao động mạnh giữa hai phiên. Tiêu chí H2 đạt trên local; trên Kaggle tỷ lệ 0,43–0,47 **không đạt** ngưỡng 0,5, dù gấp gần 4 lần Phase 1. Chưa đo kịch bản lịch sử rải rác.

## 5. Đánh đổi
Thêm một bảng và một lần ghi (có điều kiện) mỗi lần gợi ý, nên endpoint không còn chỉ đọc (transaction không `readOnly`). Mốc chỉ hữu ích khi người dùng quẹt gần đúng thứ tự gợi ý, mà ứng dụng vốn gợi ý theo id nên điều này gần như luôn đúng. Chưa giải quyết thứ hạng gợi ý theo tuổi, vị trí, sở thích (ngoài phạm vi Phase 2 lần này).
