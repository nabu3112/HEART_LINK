# Script đo local Phase 2

Bộ script đo tải chạy trên máy cá nhân, và cũng được notebook Kaggle gọi ở phần 13. Hướng dẫn chạy đầy đủ (A B B A, database mới mỗi phiên, bật/tắt giới hạn tần suất): [../README.md](../README.md). Kết quả và kết luận: [../REPORT.md](../REPORT.md).

Phương pháp giống notebook Kaggle của Phase 1 ([heartlink/benchmark/heartlink_kaggle_bench.ipynb](../../heartlink/benchmark/heartlink_kaggle_bench.ipynb)): người dùng ảo gửi request liên tục (closed loop), bỏ 5 giây khởi động, mỗi cửa sổ 30 giây, lặp 5 lần, báo trung vị và khoảng dao động.

| File | Vai trò |
|---|---|
| `run_all.py` | Chạy một phiên: làm nóng, rồi các kịch bản theo nhóm `core`, `r6` hoặc `all`; ghi `results/<label>/` |
| `seed.py`, `warmup.py` | Nạp 50.000 người dùng và tài khoản thăm dò có lịch sử quẹt (chạy lại trước mỗi kịch bản để kịch bản nào cũng bắt đầu từ cùng dữ liệu); lượt làm nóng 25 giây không ghi nhận |
| `s_r1_zipf.py`, `s_r2_recommendations.py`, `s_r3_mixed.py`, `s_r4_chat.py`, `s_r6_bot.py`, `s_mixed_final.py` | Một kịch bản cho mỗi cải tiến và một kịch bản tổng hợp |
| `compare.py` | Gộp 4 phiên thành bảng median (min-max) và kết quả tiêu chí H1 đến H5 |
| `lib.py`, `test_lib.py` | Hàm dùng chung (JWT, vòng kín, thống kê) và test của chúng |
| [results/](results) | Minh chứng lượt đo 10/12/2026, xem [results/README.md](results/README.md) |
| `results-tham-khao/` | Lượt A B B A trước đó (7–8/12/2026), chỉ để tham khảo |

## Cố định để so sánh công bằng
- Phase 1 là commit `6703b4f`, Phase 2 là thẻ `phase2-code`; cùng máy, cùng dữ liệu, cùng script.
- JVM `-Xms1g -Xmx2g`; PostgreSQL `shared_buffers=512MB`, `max_connections=200`; Hikari mặc định (10).
- Dữ liệu: `seed.py` (50.000 người dùng) rồi `ANALYZE`.
- Ghi lại CPU của ứng dụng, database và bộ sinh tải; nếu bộ sinh tải chiếm phần lớn CPU thì số liệu bị chặn bởi client.

## Cài đặt và chạy một kịch bản riêng
`pip install aiohttp psycopg2-binary pyjwt pytest` rồi `pytest benchmark/phase2/test_lib.py`. Đặt `HL_BASE`, `JWT_SECRET`, `HL_DSN` nếu khác mặc định, rồi chạy `python benchmark/phase2/s_<tên>.py`. Kết quả CSV ghi vào `results/`.
