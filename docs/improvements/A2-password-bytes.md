# A2 – Mật khẩu giới hạn theo byte UTF-8 (BCrypt 72 byte)

**Người phụ trách:** Người 2 · **Mẫu:** ngoài slide (kiểm tra đầu vào ở biên API).

## 1. Vấn đề
BCrypt chỉ nhận tối đa **72 byte**. Phase 1 giới hạn mật khẩu bằng `@Size(max = 72)`, nhưng `@Size` đếm *ký tự* (đơn vị UTF-16), không đếm byte. Mật khẩu 37 chữ `é` (mỗi chữ 2 byte trong UTF-8) dài 74 byte, qua được kiểm tra nhưng BCrypt (phiên bản đang dùng) từ chối bằng ngoại lệ, và người dùng nhận HTTP 500 thay vì 400. Đăng nhập với mật khẩu như vậy cũng gây 500.

## 2. Lý thuyết
Kiểm tra đầu vào phải đo **đúng đại lượng mà hệ thống phía sau bị giới hạn**: ở đây là độ dài sau khi mã hóa UTF-8. Lỗi do đầu vào của client phải được trả là 4xx ở biên API (validation), không để lọt xuống tầng thư viện rồi thành 5xx, vì 5xx báo hiệu lỗi của server và làm nhiễu giám sát. (Cùng nguyên tắc với việc từ chối sớm của Gatekeeper trong slide Bảo mật: loại đầu vào xấu trước khi vào vùng tin cậy.)

## 3. Vì sao hiệu quả
Annotation `@MaxUtf8Bytes(72)` tính `value.getBytes(UTF_8).length`, gắn vào cả `RegisterRequest` và `LoginRequest`. Giá trị vượt giới hạn bị `MethodArgumentNotValidException` bắt và trả `400 VALIDATION_ERROR` (đã có `GlobalExceptionHandler`). Giữ nguyên `@Size(min = 6, max = 72)`.

## 4. Thực nghiệm (kiểm tra hành vi, `PasswordBytesTests`)
| Mật khẩu | Byte | Kết quả mong đợi |
|---|---|---|
| 72 ký tự ASCII | 72 | hợp lệ |
| 36 chữ `é` | 72 | hợp lệ |
| 37 chữ `é` | 74 | 400 (trước đây 500) |
| 73 ký tự ASCII | 73 | 400 |
| đăng nhập với 74 byte | 74 | 400 |

## 5. Đánh đổi
Người dùng dùng nhiều ký tự ngoài ASCII có giới hạn ký tự thấp hơn 72. Cách khác là băm trước bằng SHA-256 rồi mới đưa vào BCrypt (bỏ giới hạn 72 byte) nhưng đổi cách lưu mật khẩu nên không làm ở lần này.
