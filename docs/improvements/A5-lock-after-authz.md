# A5 – Kiểm tra quyền trước khi xin khóa hàng (gửi tin nhắn)

**Người phụ trách:** Người 1 · **Mẫu:** ngoài slide (kiểm tra quyền sớm, giảm thời gian chiếm tài nguyên).

## 1. Vấn đề
`ChatService.send` gọi `findByIdForMessage` (`SELECT ... FOR UPDATE` trên hàng `matches`) **trước** khi kiểm tra người gửi có thuộc match không. Một người không phải thành viên (hoặc kẻ cố ý) vẫn xếp hàng chờ khóa của match người khác, giữ một kết nối DB trong lúc chờ, rồi mới nhận 403.

## 2. Lý thuyết
Nguyên tắc *fail fast*: việc rẻ và không cần khóa (xác thực/ủy quyền bằng đọc thường) phải làm trước việc đắt và chiếm tài nguyên chung (khóa, kết nối). Đọc thường dưới MVCC không bị khóa ghi chặn.

## 3. Vì sao hiệu quả
`send` đọc match bằng `findById` (không khóa) và kiểm tra `requireParticipant`; chỉ người trong match mới gọi `findByIdForMessage` để khóa. Kẻ ngoài nhận 403 ngay cả khi match đang bị giữ khóa. Hàng `matches` của thành viên ghi chéo với việc hủy match vẫn được tuần tự hóa như cũ.

## 4. Thực nghiệm
`ChatLockTests`: một giao dịch giữ `FOR UPDATE` trên match; người ngoài gọi `send` nhận lỗi `ApiException` trong dưới 1 giây thay vì bị treo đến khi nhả khóa.

## 5. Đánh đổi
Thêm một lần đọc hàng match (theo khóa chính, rất rẻ) cho mỗi tin nhắn hợp lệ.
