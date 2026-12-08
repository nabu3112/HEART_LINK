# A1 – Cấu hình bắt buộc và đóng cổng database

**Người phụ trách:** Người 4 · **Mẫu:** gần *Gatekeeper* (bài Bảo mật: thu hẹp bề mặt tấn công); phần còn lại ngoài slide.

## 1. Vấn đề
Phase 1 chạy profile `docker` với khóa JWT và mật khẩu DB mặc định (`123456`), và `docker-compose.yml` publish cổng 5432 ra máy chủ. Ai biết khóa mặc định có thể tự ký token cho bất kỳ người dùng nào; ai chạm được cổng 5432 có thể đăng nhập DB bằng mật khẩu mặc định.

## 2. Lý thuyết
Nguyên tắc *secure by default*: cấu hình thiếu thì hệ thống **không khởi động** (fail fast), thay vì chạy với giá trị yếu. *Gatekeeper*: chỉ một thành phần (nginx) lộ ra Internet; database và Redis chỉ nằm trong mạng nội bộ của compose.

## 3. Vì sao hiệu quả
- `application-docker.properties` dùng `${JWT_SECRET}` và `${DB_PASSWORD}` không có giá trị mặc định: Spring từ chối khởi động nếu thiếu biến.
- `docker-compose.yml` dùng `${VAR:?thông báo}` nên `docker compose up` dừng ngay khi thiếu `.env`.
- Không publish cổng DB/Redis; chỉ nginx mở cổng 8080.

## 4. Thực nghiệm (kiểm tra hành vi, không phải hiệu năng)
| Kiểm tra | Cách làm | Kết quả mong đợi |
|---|---|---|
| Thiếu `JWT_SECRET` | `ProductionConfigTests` | Bind thuộc tính thất bại, nhắc `JWT_SECRET` |
| Thiếu `DB_PASSWORD` | `ProductionConfigTests` | Bind thất bại, nhắc `DB_PASSWORD` |
| `docker compose up` không có `.env` | chạy tay | Dừng với thông báo thiếu biến |
| Cổng 5432 từ máy chủ | `psql -h localhost -p 5432` | Từ chối kết nối |

## 5. Đánh đổi
Dev phải tạo `.env` (có `.env.example`). Chạy trực tiếp bằng Maven (profile mặc định) vẫn dùng giá trị dev như cũ.
