# R5 – Idempotency-Key cho swipe (retry an toàn)

**Người phụ trách:** Người 1 · **Mẫu:** Retry (slide Khả năng phục hồi) + khóa idempotent, phần lưu kết quả là ngoài slide.

## 1. Vấn đề
Khi mạng chập chờn, client không biết swipe đã thành công hay chưa. Gửi lại sẽ nhận 409 `ALREADY_SWIPED` mà không có kết quả match của lần đầu (người dùng mất thông báo "It's a match"), hoặc phải bỏ qua lỗi. Pattern Retry trong slide chỉ an toàn với thao tác idempotent; swipe ban đầu thì không.

## 2. Lý thuyết
Client sinh `Idempotency-Key`, server lưu `(user, key) → request_hash, response`. Gặp lại cùng khóa: cùng nội dung thì trả đúng phản hồi cũ (không thực hiện lại), khác nội dung thì từ chối (422) vì đó là lỗi dùng khóa. Bản ghi được ghi **trong cùng giao dịch** với swipe và **sau khi đã giữ khóa cặp** nên "đã làm" và "đã lưu kết quả" cùng commit hoặc cùng rollback; hai request cùng khóa chạy song song bị khóa cặp tuần tự hóa nên chỉ một request làm việc, request còn lại đọc được bản ghi vừa commit.

## 3. Vì sao hiệu quả
Retry trở thành an toàn: kết quả không đổi dù gửi bao nhiêu lần. Khóa hết hạn sau `app.idempotency.ttl-hours` (24 giờ) và `IdempotencyCleanup` xóa mỗi giờ nên bảng không phình. Header là tùy chọn, không có thì hành vi cũ (409 khi trùng) được giữ nguyên.

## 4. Thực nghiệm (`IdempotencyTests`)
- Cùng khóa, cùng nội dung → cùng phản hồi, không thêm hàng swipe/match/notification.
- Cùng khóa, khác nội dung (like → pass) → 422 `IDEMPOTENCY_KEY_REUSED`.
- Hai request đồng thời cùng khóa → cùng kết quả, chỉ một hàng swipe.
- Khóa sai định dạng (có ký tự lạ, rỗng, dài 65) → 400. Không khóa, trùng swipe → 409.
- `purge()` chỉ xóa bản ghi quá hạn.

## 5. Đánh đổi
Thêm một lần đọc/ghi bảng `idempotency_keys` cho request có khóa. Phản hồi lưu dạng chuỗi `swipeId|matched|matchId|withUserId` (không dùng JSON để tránh phụ thuộc Jackson 3 của Boot 4).
