# Đo tải Phase 1 và Phase 2 — local và Kaggle

Đã có [báo cáo nghiệm thu](REPORT.md), minh chứng local ([phase2/results](phase2/results)) và minh chứng Kaggle ([kaggle/results](kaggle/results)).
Phase 1 là commit `6703b4f`; Phase 2 là thẻ `phase2-code` (commit `8ae9b40`). Cả hai nền tảng đo cùng một cách: **một biến thay đổi duy nhất là bản build**, chạy theo thứ tự A B B A (Phase 1, Phase 2, Phase 2, Phase 1), 2 phiên mỗi bản. Thiết kế đầy đủ, tiêu chí chấp nhận và mối đe dọa tính hợp lệ: [docs/experiments/DESIGN.md](../docs/experiments/DESIGN.md).

| Thư mục | Nội dung |
|---|---|
| [phase2/](phase2) | Script đo local (`run_all.py`, `s_*.py`, `seed.py`, `compare.py`), kết quả trong `phase2/results/` |
| [kaggle/](kaggle) | Notebook Kaggle (`heartlink_kaggle_ab.ipynb`), `compare_kaggle.py`, kết quả trong `kaggle/results/` |
| [REPORT.md](REPORT.md) | Báo cáo nghiệm thu: kết quả, tiêu chí H1 đến H5, chi phí, giới hạn |

Không trộn số của hai nền tảng trong một bảng: hai máy, hai cách cài PostgreSQL. Không lấy số của báo cáo Phase 1 (máy khác) để tính tỷ lệ.

## Thực hiện trên máy local

1. Chuẩn bị một lần. Build Phase 1 ở thư mục riêng và Phase 2 ở thư mục repo, cài thư viện Python:

   ```powershell
   git worktree add ..\phase1 6703b4f
   cd ..\phase1\heartlink; .\mvnw.cmd clean package -DskipTests
   cd ..\..\HEART_LINK\heartlink; git checkout phase2-code; .\mvnw.cmd clean package -DskipTests
   pip install aiohttp psycopg2-binary pyjwt pytest
   ```

2. Mỗi phiên dùng database mới (Phase 1 tạo bảng bằng Hibernate, Phase 2 bằng Flyway nên phải xóa giữa hai bản):

   ```powershell
   docker rm -f hl-bench-db
   docker run -d --name hl-bench-db -p 5432:5432 -e POSTGRES_DB=heartlink -e POSTGRES_PASSWORD=123456 postgres:16-alpine -c shared_buffers=512MB -c max_connections=200
   ```

3. Phiên Phase 1: tab 1 chạy app trong `..\phase1\heartlink`, tab 2 chạy đo ở thư mục gốc repo sau khi thấy `Started HeartlinkApplication`:

   ```powershell
   java -Xms1g -Xmx2g -jar target\heartlink-0.0.1-SNAPSHOT.jar
   python benchmark\phase2\run_all.py phase1-s1
   ```

4. Phiên Phase 2 gồm hai lần chạy app vì R6 cần giới hạn tần suất bật:

   ```powershell
   java -Xms1g -Xmx2g -jar target\heartlink-0.0.1-SNAPSHOT.jar --app.ratelimit.enabled=false
   python benchmark\phase2\run_all.py phase2-s1 --only core
   # Ctrl+C tắt app, chạy lại không có cờ, rồi:
   python benchmark\phase2\run_all.py phase2-s1 --only r6
   ```

5. Lặp theo thứ tự `phase1-s1`, `phase2-s1`, `phase2-s2`, `phase1-s2`. Mỗi phiên Phase 1 khoảng 48 phút, Phase 2 khoảng 36 phút (`core`) cộng 13 phút (`r6`). Trong lúc đo không làm việc khác, cắm sạc, tắt tiết kiệm pin. Chạy thử nhanh: thêm `--duration 15`.

6. Tổng hợp (UTF-8 an toàn trên PowerShell 5.1, không dùng `>` của PowerShell):

   ```powershell
   cmd /c "set PYTHONIOENCODING=utf-8&& python benchmark\phase2\compare.py > docs\results\comparison.md"
   ```

`run_all.py` chạy một lượt làm nóng không ghi nhận, rồi các kịch bản; kết quả ở `benchmark/phase2/results/<label>/*.csv` và `meta-<only>.json` (thời điểm xong, số phút, kịch bản lỗi). `compare.py` in bảng median (min-max giữa 2 phiên) và kết quả tiêu chí H1 đến H5.

## Thực hiện trên Kaggle

1. Tạo Kaggle Notebook, Accelerator = None (CPU), bật Internet. Import [kaggle/heartlink_kaggle_ab.ipynb](kaggle/heartlink_kaggle_ab.ipynb). Notebook dựa trên notebook Phase 1 ([heartlink/benchmark/heartlink_kaggle_bench.ipynb](../heartlink/benchmark/heartlink_kaggle_bench.ipynb), kịch bản S1 đến S7) và thêm phần 13 chạy bộ script `benchmark/phase2`.
2. Ở cell cấu hình đặt `BUILD = "phase1"` hoặc `"phase2"` và `SESSION = 1` hoặc `2`; giữ `HL_QUICK` không đặt để đo đủ. Notebook clone `https://github.com/nabu3112/HEART_LINK.git`, checkout cứng `6703b4f` hoặc `phase2-code`, kiểm tra migration V3 có mặt đúng với bản build, rồi build JAR.
3. Mỗi phiên dùng một session Kaggle mới. Thứ tự: `phase1` s1, `phase2` s1, `phase2` s2, `phase1` s2.
4. Tải `results_<build>_s<session>.zip` từ Output. Kiểm tra trong ZIP: `env.json` có `quick_mode: false` và đúng commit; `harness/<label>/meta-*.json` có `failed: []`; S3 có `matches_created = expected_matches`.
5. Giải nén bốn ZIP vào `p1s1 p1s2 p2s1 p2s2` rồi tổng hợp:

   ```powershell
   pip install pandas
   python benchmark\kaggle\compare_kaggle.py <thư mục chứa p1s1 p1s2 p2s1 p2s2>
   ```

PostgreSQL 16 cài thẳng trong session (không Docker), app và bộ sinh tải cùng một máy. Notebook tắt giới hạn tần suất cho S1 đến S7 và nhóm `core`, bật lại cho nhóm `r6`. S3 của Phase 2 thử lại tối đa 40 lần khi gặp `503` của bulkhead.

## Kịch bản

| Kịch bản local | Kịch bản Kaggle | Cải tiến | Tải và chỉ số chính |
|---|---|---|---|
| `s_r1_zipf.py` | S4, harness R1 | R1 | 24 client swipe: đều, Zipf (60% vào 10 hồ sơ), hot (100% vào 1 hồ sơ); RPS hot chia RPS đều |
| `s_r2_recommendations.py` | S1, harness R2 | R2 | 8 client, lịch sử quẹt H = 0 đến 20.000; RPS(H=20.000)/RPS(H=0), thời gian SQL (`EXPLAIN ANALYZE`) |
| `s_r3_mixed.py` | S6, harness R3 | R3 (cộng R1) | 8 client đọc chat, rồi thêm 48 client swipe vào hồ sơ nóng; p95 chat khi có swipe chia p95 một mình |
| `s_r4_chat.py` | S5, S7e, harness R4 | R4, A7 | 200 người: polling 2 giây so với push SSE; độ trễ POST đến sự kiện, số sự kiện mất |
| `s_r6_bot.py` | harness R6 | R6 | Bot hết tốc độ (4 và 16 kết nối) cùng lúc với 16 client của 5.000 tài khoản thường; tỷ lệ 429, p95 người thường |
| `s_mixed_final.py` | S6, harness mixed | Tất cả | Đọc chat, gợi ý, swipe hồ sơ nóng cùng lúc; RPS và p95 từng loại |
| (không có) | S3, S7d | R1, A5 | Chỉ kiểm tính đúng: số match, deadlock, bất biến database, quyền chat |

Mỗi phép đo: người dùng ảo vòng kín, bỏ 5 giây làm nóng, cửa sổ 30 giây, lặp 5 lần trong phiên, báo median. JVM `-Xms1g -Xmx2g`, PostgreSQL `shared_buffers=512MB` `max_connections=200`, Hikari mặc định (10), 50.000 người dùng từ `seed.py` rồi `ANALYZE`.

## Giới hạn và tiêu chí nghiệm thu

- App, PostgreSQL và bộ sinh tải chia CPU một máy, gọi localhost; số tuyệt đối thấp hơn thực tế, chỉ so tỷ lệ giữa hai bản trên cùng máy.
- 2 phiên mỗi bản không đủ để kiểm định thống kê; dựa vào hiệu ứng lớn và khoảng min-max không chồng nhau, không dùng giá trị p.
- Kịch bản `hot` và mức bot 16 được thêm sau khi thấy số thử của Phase 1; ngưỡng Phase 2 không hoàn toàn đặt trước (xem DESIGN.md mục 6).
- Giới hạn tần suất tắt ở R1 đến R4 và mixed nên các số đó không phải cấu hình triển khai thật.
- Hai phiên Kaggle chạy chế độ Commit, hai phiên chạy tương tác vì hàng đợi Commit bị kẹt; Kaggle có thể đặt phiên lên máy vật lý khác nhau.
- Tầng hai (Redis, hai instance, nginx) chỉ kiểm bằng test, chưa đo tải.
- Phiên hỏng (app lỗi, máy nhiễu) thì chạy lại và ghi lý do; không loại số liệu vì "không đẹp".
- Tiêu chí H1 đến H5 đặt trong DESIGN.md mục 5; `compare.py` in sẵn đạt hay không đạt cho số local.

## Kiểm tra offline

```powershell
pytest benchmark\phase2\test_lib.py
```

Đây chỉ là test hàm thống kê của bộ đo (median, phân vị), không phát sinh số liệu hiệu năng.
