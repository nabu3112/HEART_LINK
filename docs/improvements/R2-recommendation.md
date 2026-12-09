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

## 4. Thực nghiệm (điền sau khi đo)
`seed.py` (50.000 người dùng, 6 mức H, 16 tài khoản mỗi mức) rồi `s_r2_recommendations.py`; 8 client, ≥ 5 lần lặp.
| H | RPS Phase 1 | RPS mới | Thời gian SQL Phase 1 (ms) | Thời gian SQL mới (ms) |
|---|---|---|---|---|
| 0 | 2.038 | _đo_ | 0,18 | _đo_ |
| 1.000 | 1.449 | _đo_ | 0,87 | _đo_ |
| 5.000 | 587 | _đo_ | 3,39 | _đo_ |
| 10.000 | 331 | _đo_ | 7,45 | _đo_ |
| 20.000 | 170 | _đo_ | 14,69 | _đo_ |
Ghi thêm số block đọc (`EXPLAIN (ANALYZE, BUFFERS)`) và một kịch bản lịch sử rải rác. (Cột Phase 1 lấy từ báo cáo Kaggle; nên chạy lại baseline trên máy của nhóm để so cùng điều kiện.)

## 5. Đánh đổi
Thêm một bảng và một lần ghi (có điều kiện) mỗi lần gợi ý, nên endpoint không còn chỉ đọc (transaction không `readOnly`). Mốc chỉ hữu ích khi người dùng quẹt gần đúng thứ tự gợi ý, mà ứng dụng vốn gợi ý theo id nên điều này gần như luôn đúng. Chưa giải quyết thứ hạng gợi ý theo tuổi, vị trí, sở thích (ngoài phạm vi Phase 2 lần này).
