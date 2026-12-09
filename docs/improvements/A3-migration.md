# A3 – Migration có phiên bản (Flyway) và ràng buộc ở tầng database

**Người phụ trách:** Người 2 · **Mẫu:** ngoài slide (quản lý thay đổi schema; liên quan bài DB ở chỗ toàn vẹn dữ liệu).

## 1. Vấn đề
Phase 1 dùng `spring.jpa.hibernate.ddl-auto=update`: Hibernate tự sửa bảng mỗi lần khởi động. Hậu quả: không có lịch sử thay đổi schema, không lặp lại được trên môi trường khác, và thay đổi nguy hiểm (xóa cột, đổi kiểu) có thể xảy ra ngầm hoặc bị bỏ qua. Hai quy tắc quan trọng (không tự quẹt mình, cặp match luôn có `user_a_id < user_b_id`) chỉ được kiểm tra trong code, nên một script hay lỗi ở nơi khác vẫn ghi được dữ liệu sai.

## 2. Lý thuyết
- **Migration có phiên bản:** schema là một chuỗi tệp SQL đánh số (`V1`, `V2`…) chạy đúng một lần theo thứ tự; Flyway ghi bảng `flyway_schema_history` kèm checksum nên sửa tệp đã chạy bị phát hiện. Schema trở thành một phần của mã nguồn, có review và có thể tái tạo.
- **`ddl-auto=validate`:** Hibernate không sửa gì, chỉ kiểm tra bảng khớp entity và dừng khởi động nếu lệch, nên lệch giữa code và schema bị bắt sớm.
- **Ràng buộc CHECK (defense in depth):** quy tắc bất biến đặt ở tầng dữ liệu thì mọi đường ghi (kể cả ngoài ứng dụng) đều bị ràng buộc. Cùng ý với `uq_swipe_pair` và `uq_match_pair` đã có: cơ sở dữ liệu là lưới an toàn cuối cùng.
- **Baseline:** database đã chạy Phase 1 không có lịch sử Flyway; `baseline-on-migrate` đánh dấu nó ở phiên bản 1 (bỏ qua `V1`) rồi chạy tiếp từ `V2`.

## 3. Vì sao hiệu quả
`V1` tái hiện schema Phase 1; `V2` thêm `ck_swipe_not_self` và `ck_match_ordered`; các cải tiến sau chỉ thêm `V3` (feed_state), `V4` (idempotency_keys). Số phiên bản đã đặt trước để bốn người không đụng nhau. Trước khi áp `V2` lên dữ liệu thật, hai truy vấn ghi trong đầu tệp phải trả 0 dòng.

## 4. Thực nghiệm (kiểm tra hành vi)
| Kiểm tra | Kết quả |
|---|---|
| Áp `V1`, `V2` lên PostgreSQL 16 trống | Thành công (đã chạy thử khi soạn) |
| Chèn swipe tự quẹt | Bị từ chối bởi `ck_swipe_not_self` (`MigrationTests`) |
| Chèn match với `user_a_id > user_b_id` | Bị từ chối bởi `ck_match_ordered` |
| Khởi động với `ddl-auto=validate` | Thành công khi entity khớp migration (cần chạy trên IntelliJ) |
| Database Phase 1 có sẵn dữ liệu | Baseline ở 1, chạy `V2`+ (cần thử trên bản sao) |

## 5. Đánh đổi
Mỗi thay đổi schema phải viết migration (chậm hơn `update`, đổi lại an toàn). `V1` được viết tay theo entity; nếu `validate` báo lệch kiểu cột thì sửa `V1` cho khớp (so với `pg_dump --schema-only` của database Phase 1) trước khi đưa vào sử dụng.
