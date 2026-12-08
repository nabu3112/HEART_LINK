# Benchmark Phase 2

Cùng phương pháp với notebook Kaggle của Phase 1 (`../heartlink_kaggle_bench.ipynb`): người dùng ảo
gửi request liên tục (closed loop), bỏ 5 giây khởi động, mỗi cửa sổ >= 30 giây, **lặp >= 5 lần**,
báo trung vị và khoảng dao động.

## Cố định để so sánh công bằng
- Baseline: commit `6703b4f` (Phase 1) và commit cải tiến cần đo, cùng máy, cùng dữ liệu.
- JVM `-Xms1g -Xmx2g`; PostgreSQL `shared_buffers=512MB`, `max_connections=200`; Hikari mặc định (10).
- Dữ liệu: `seed.py` (50.000 người dùng) rồi `ANALYZE`.
- Ghi lại CPU của ứng dụng, database và bộ sinh tải; nếu bộ sinh tải chiếm phần lớn CPU thì số liệu bị chặn bởi client.

## Cài đặt
`pip install aiohttp psycopg2-binary pyjwt pytest` rồi `pytest benchmark/phase2/test_lib.py`.

## Chạy
Mỗi người một kịch bản (`s_*.py`); đặt `HL_BASE`, `JWT_SECRET`, `HL_DSN` nếu khác mặc định.
Kết quả CSV nằm ở `results/`; điền số vào `docs/improvements/<mã>.md`.
