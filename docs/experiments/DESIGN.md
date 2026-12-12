# Thiết kế thực nghiệm so sánh trước và sau (Phase 1 và Phase 2)

Mục tiêu: có số liệu **cùng máy, cùng dữ liệu, cùng script** cho hai bản của hệ thống, để trả lời từng cải tiến có thật sự hiệu quả không.
Phase 1 là commit `6703b4f` (nhánh `main` của repo gốc). Phase 2 là bản có đủ các cải tiến R1 đến R6 (thẻ `phase2-code`).
Kết quả đã đo và kết luận: [benchmark/REPORT.md](../../benchmark/REPORT.md); cách chạy rút gọn: [benchmark/README.md](../../benchmark/README.md).

## 1. Nguyên tắc
1. **Một biến thay đổi duy nhất: bản build** (Phase 1 hay Phase 2). Mọi thứ khác giữ cố định (mục 2).
2. **So sánh trên cùng một máy.** Số tuyệt đối của hai máy khác nhau không so sánh được; chỉ so sánh Phase 1 và Phase 2 đo trên máy này, và so theo tỷ lệ.
3. **Đo xen kẽ theo thứ tự A B B A** (Phase 1, Phase 2, Phase 2, Phase 1) để trôi dạt của máy (nhiệt độ, tác vụ nền, bộ nhớ đệm) chia đều cho cả hai bên, không dồn vào một bên.
4. **Lặp lại.** Mỗi script tự lặp 5 lần và báo median; mỗi bản có 2 phiên, tức 10 lần đo cho mỗi chỉ số. Báo cáo ghi median và khoảng min-max.
5. **Tiêu chí chấp nhận đặt trước khi đọc số Phase 1** (mục 5).

## 2. Biến và điều kiện cố định

| | Giá trị |
|---|---|
| Biến độc lập | Bản build: `phase1` hoặc `phase2` |
| Biến phụ thuộc | RPS, p50/p95/p99, tỷ lệ 429, thời gian SQL, độ trễ push (mục 4) |
| Cố định | Máy, JVM `-Xms1g -Xmx2g`, PostgreSQL 16 `shared_buffers=512MB` `max_connections=200`, Hikari mặc định (10), dữ liệu từ `seed.py` (50.000 người dùng, 1.000 match, `ANALYZE`), cùng số client và thời lượng, cùng script |
| Giới hạn tần suất (R6) | **Tắt** ở R1 đến R4 và mixed trên Phase 2 (`--app.ratelimit.enabled=false`) để 429 không che kết quả. **Bật** ở R6. |
| Không có Redis, không nginx | Tầng 1 (một instance). Tầng 2 chỉ kiểm bằng test. |
| Ghi lại | CPU của ứng dụng, database và bộ sinh tải khi đang đo (Task Manager); nếu bộ sinh tải chiếm gần hết CPU thì số liệu bị chặn bởi client |

## 3. Quy trình chạy

Mỗi **phiên** gồm: tạo database mới, chạy ứng dụng của bản đó, chạy `run_all.py`, tắt ứng dụng. Thứ tự các phiên: `phase1-s1`, `phase2-s1`, `phase2-s2`, `phase1-s2`.

**Chuẩn bị một lần.** Build Phase 1 ở thư mục riêng (từ thư mục gốc của repo, nơi có commit `6703b4f`):

```powershell
git worktree add ..\phase1 6703b4f
cd ..\phase1\heartlink
.\mvnw.cmd clean package -DskipTests
```

Build Phase 2 như bình thường (`cd heartlink` rồi `.\mvnw.cmd clean package -DskipTests`). Cài `pip install aiohttp psycopg2-binary pyjwt`.

**Database mới cho mỗi phiên.** Phase 1 tạo bảng bằng Hibernate, Phase 2 bằng Flyway, nên **phải xóa database giữa hai bản**:

```powershell
docker rm -f hl-bench-db
docker run -d --name hl-bench-db -p 5432:5432 -e POSTGRES_DB=heartlink -e POSTGRES_PASSWORD=123456 postgres:16-alpine -c shared_buffers=512MB -c max_connections=200
```

**Phiên Phase 1** (tab 1 chạy ứng dụng, tab 2 chạy đo):

```powershell
# tab 1, trong ..\phase1\heartlink
java -Xms1g -Xmx2g -jar target\heartlink-0.0.1-SNAPSHOT.jar
# tab 2, trong thư mục gốc của repo Phase 2, sau khi thấy "Started HeartlinkApplication"
python benchmark\phase2\run_all.py phase1-s1
```

**Phiên Phase 2** gồm hai lần chạy ứng dụng vì R6 cần giới hạn tần suất bật:

```powershell
# tab 1
java -Xms1g -Xmx2g -jar target\heartlink-0.0.1-SNAPSHOT.jar --app.ratelimit.enabled=false
# tab 2
python benchmark\phase2\run_all.py phase2-s1 --only core
# tắt ứng dụng (Ctrl+C), chạy lại không có cờ, rồi:
python benchmark\phase2\run_all.py phase2-s1 --only r6
```

Chạy thử nhanh: thêm `--duration 15`. Ước lượng thời gian: khoảng 35 phút cho phần `core` và 15 đến 17 phút cho `r6` (hai mức bot), tức khoảng 3,5 giờ cho cả bốn phiên (con số ước lượng, bạn đo lại lần chạy đầu). Trong lúc đo **không làm việc gì khác trên máy**, cắm sạc, tắt chế độ tiết kiệm pin.

**Tổng hợp:**

```powershell
cmd /c "set PYTHONIOENCODING=utf-8&& python benchmark\phase2\compare.py > docs\results\comparison.md"
```

## 4. Các thí nghiệm

| Mã | Giả thuyết (điều dự đoán) | Tải | Chỉ số chính | Vì sao đo như vậy |
|---|---|---|---|---|
| R1 | Khóa theo cặp làm lưu lượng dồn vào hồ sơ nổi tiếng không còn làm giảm thông lượng | `s_r1_zipf.py`: ba kiểu lưu lượng với 24 client: đều; Zipf (60% vào 10 hồ sơ); **hot** (100% vào một hồ sơ, như báo cáo cục bộ của Phase 1) | RPS hot chia RPS đều (và Zipf chia RPS đều) | Phase 1 khóa cả dòng người nhận nên các swipe cùng hồ sơ xếp hàng; khóa theo cặp chỉ xếp hàng các cặp trùng nhau |
| R2 | Cursor và watermark giữ thời gian lấy gợi ý gần như không đổi khi lịch sử quẹt dài | `s_r2_recommendations.py`: H = 0 đến 20.000, 8 client | RPS(H=20.000) chia RPS(H=0); thời gian SQL (EXPLAIN ANALYZE) | Truy vấn Phase 1 luôn duyệt lại từ id nhỏ nhất rồi loại các hồ sơ đã quẹt; Phase 2 bắt đầu từ vị trí đã xem |
| R3 | Bulkhead ngăn swipe nghẽn chiếm hết kết nối làm chậm đọc chat | `s_r3_mixed.py`: đọc chat một mình, rồi cùng 48 client swipe vào hồ sơ nóng | p95 chat khi có swipe chia p95 chat một mình | Đo mức lan truyền của tải swipe sang chức năng khác dùng chung pool kết nối |
| R4 | Push SSE loại bỏ request hỏi lại và giảm độ trễ nhận tin | `s_r4_chat.py`: 200 người; phần A polling mỗi 2 giây, phần B push | request mỗi giây; độ trễ từ POST đến sự kiện (chỉ Phase 2) | Phase 1 không có push nên chỉ đo phần polling; độ trễ tối đa của Phase 1 là chu kỳ polling (2 giây) |
| R6 | Giới hạn tần suất chặn bot có token hợp lệ, không chặn người dùng thường, và bảo vệ người dùng thường khỏi tải của bot | `s_r6_bot.py`: 1 bot chạy hết tốc độ (4 và 16 kết nối) **cùng lúc** với 16 client của 5.000 tài khoản thường; người dùng thường cũng được đo khi chạy một mình | tỷ lệ 429 của bot và của người dùng thường; p95 người dùng thường khi có bot chia p95 khi chạy một mình | Phase 1 không có giới hạn: bot dùng chung tài nguyên với người dùng thường |
| Tổng | Các cải tiến không làm hỏng nhau khi chạy cùng lúc | `s_mixed_final.py`: đọc chat, gợi ý, swipe trên hồ sơ nóng | RPS và p95 của từng loại | Kiểm tra hồi quy cuối |

**Thí nghiệm bổ sung (tách riêng R3, tùy chọn).** Chạy `s_r3_mixed.py` trên Phase 2 với `--app.bulkhead.swipe.max-concurrent=1000` (bulkhead gần như không giới hạn) rồi so với mặc định (6). Cách này tách tác dụng riêng của bulkhead khỏi tác dụng của khóa theo cặp (R1), vì so sánh Phase 1 và Phase 2 gộp cả hai cải tiến.

## 5. Tiêu chí chấp nhận (`compare.py` in sẵn kết quả)

| Mã | Tiêu chí |
|---|---|
| H1 (R1) | Phase 2: RPS một hồ sơ hot >= 0,8 lần RPS đều, và tỷ lệ này cao hơn tỷ lệ của Phase 1 |
| H2 (R2) | Phase 2 giữ >= 0,5 RPS khi H=20.000 so với H=0, hơn Phase 1; thời gian SQL ở H=20.000 nhỏ hơn Phase 1 |
| H3 (R3) | p95 chat khi có swipe nóng tăng <= 3 lần so với chạy một mình, và ít hơn Phase 1 |
| H4 (R4) | Phase 2: p95 độ trễ push <= 100 ms |
| H5 (R6) | Phase 2: bot 16 kết nối bị 429 >= 95%, người dùng thường bị 429 <= 1% ở cả hai mức bot; Phase 1: bot không bị chặn (< 5%). Tác dụng bảo vệ (p95 người dùng thường khi có bot chia khi một mình) được báo cáo, không đặt ngưỡng đạt/không đạt vì chưa biết Phase 1 có bị ảnh hưởng không |

Ngưỡng lấy theo mục tiêu thiết kế của từng cải tiến. **Cần nói thật trong báo cáo:** Phase 2 đã được đo thử một lượt (kết quả trong `docs/results/summary.md`) trước khi viết tài liệu này, nên các ngưỡng không phải là "đặt trước hoàn toàn". Điều được đặt trước là ngưỡng của **Phase 1** (chưa có số liệu nào) và cách so sánh.

## 6. Mối đe dọa tính hợp lệ (ghi trong báo cáo)
- **Thay đổi thiết kế sau khi chạy thử Phase 1 (cần nêu thật).** Lần chạy thử 5 giây trên Phase 1 cho thấy kiểu lưu lượng Zipf (60% vào 10 hồ sơ) **không làm Phase 1 chậm đi** (RPS Zipf không thấp hơn RPS đều), vì 10 hồ sơ hot chưa đủ để nghẽn khóa. Kiểu lưu lượng có tranh chấp rõ nhất là một hồ sơ hot duy nhất, như báo cáo cục bộ của Phase 1. Vì vậy mình thêm kiểu `hot` và đổi tiêu chí H1 sang `hot`. Đây là thay đổi sau khi đã thấy một số liệu thử của Phase 1, không phải đặt trước hoàn toàn; kết quả Zipf vẫn được giữ và báo cáo.
- **R6 phiên bản đầu đo bot và người dùng thường lần lượt, không đồng thời** nên không đo được tác dụng bảo vệ; phát hiện khi đọc kết quả Phase 1 và đã sửa (bot và người dùng thường chạy cùng lúc, kèm lần đo người dùng thường chạy một mình). Số R6 của Phase 2 đo trước khi sửa cần đo lại.
- **Mức bot.** Với bot 4 kết nối, Phase 1 chỉ chậm đi khoảng 18% thông lượng người dùng thường (p95 gấp 1,18 lần, dao động 0,97 đến 1,66), nên tác dụng bảo vệ khó thấy; mình thêm mức bot 16 kết nối để có tải bất lợi hơn. Mức 16 chọn sau khi thấy số Phase 1 của mức 4.
- **Làm nóng JVM.** Lần chạy thử cho thấy kịch bản đầu tiên của một phiên chậm hơn các kịch bản sau do JVM chưa nóng. `run_all.py` chạy một lượt làm nóng không ghi nhận trước các kịch bản, và thứ tự A B B A chia đều phần sai lệch còn lại.
- **Bộ sinh tải cùng máy với ứng dụng và database**: tranh CPU, số tuyệt đối thấp hơn thực tế. So sánh vẫn công bằng vì cả hai bản cùng chịu điều kiện đó.
- **Laptop**: nhiệt độ và chế độ nguồn làm số trôi dạt. Giảm bằng thứ tự A B B A, cắm sạc, và báo khoảng min-max.
- **Số phiên ít (2 mỗi bản)**: không đủ để tính ý nghĩa thống kê bằng kiểm định. Bằng chứng là khoảng min-max **không chồng nhau** và hiệu ứng lớn; không dùng giá trị p.
- **Phase 2 đã tắt giới hạn tần suất khi đo R1 đến R4**: đo cải tiến tách khỏi R6, nên số này không phản ánh cấu hình triển khai thật (bật giới hạn).
- **R4** đo 200 người và 50 tin; Phase 1 chỉ có phần polling.
- **Tầng 2** (Redis, hai instance, nginx) chưa đo tải.
- **Chọn lọc dữ liệu**: nếu một phiên bị hỏng (ứng dụng báo lỗi, máy bị nhiễu), chạy lại và ghi lý do; không loại số liệu vì "không đẹp".
- **Máy local chưa ghi cấu hình** (CPU, RAM, phiên bản Docker). Ghi bổ sung trước khi nộp (`Get-CimInstance Win32_Processor`).
- **Kịch bản `hot` và R6 được thiết kế sau khi đã thấy một số Phase 1**: xem các gạch đầu dòng đầu của mục này; báo cáo phải nêu điều đó.
- **Chi phí của Phase 2 chưa tách theo cải tiến**: RPS swipe khi tải hỗn hợp thấp hơn (0,59 local, 0,80 Kaggle), RPS gợi ý H=0 thấp hơn trên Kaggle (khoảng 0,55). Nguyên nhân chưa xác định; thí nghiệm tách biến đề xuất ở mục 4 (bulkhead 6 so với 1000) chưa chạy. Giả thuyết cho gợi ý H=0: R2 làm endpoint không còn chỉ đọc (có ghi `feed_state`).

## 7. Lặp lại trên Kaggle và các hạn chế riêng

Toàn bộ quy trình A B B A (2 phiên mỗi bản) được chạy lại độc lập trên Kaggle (Xeon 2,2 GHz, 4 vCPU, 32 GB; PostgreSQL 16.16 cài trực tiếp, không Docker; `-Xms1g -Xmx2g`, `shared_buffers=512MB`, 50.000 người dùng, mỗi cửa sổ đo 30 giây, làm nóng 5 giây). Notebook `benchmark/kaggle/heartlink_kaggle_ab.ipynb` là bản sửa từ notebook Kaggle của Phase 1 (S1 đến S7) cộng phần 13 chạy bộ script `benchmark/phase2`. Kết quả: `benchmark/kaggle/results/` (minh chứng và `comparison.md`), kết luận trong `benchmark/REPORT.md`.

Hạn chế riêng của Kaggle (ghi trong báo cáo):
- Hai phiên (`phase1-s1`, `phase2-s1`) chạy ở chế độ Commit, hai phiên (`phase2-s2`, `phase1-s2`) chạy tương tác (Run All) vì hàng đợi Commit bị kẹt.
- S3 của notebook được sửa để thử lại tối đa 40 lần khi gặp 503 (Phase 2 có bulkhead). Vì vậy p95 của S3 không so được giữa hai bản; S3 chỉ chứng minh tính đúng (đủ 1.150 match, 0 deadlock, 0 vi phạm bất biến).
- Giới hạn tần suất (R6) tắt ở S1 đến S7 và nhóm `core`; bật ở nhóm `r6`.
- Kaggle có thể đặt các phiên lên máy vật lý khác nhau; hai phiên mỗi bản chưa đủ để kiểm định thống kê, bảng chỉ ghi cả hai giá trị và tỷ lệ median.
- Không trộn số Kaggle và số local trong cùng một bảng.
- Tiêu chí mục 5 áp dụng nguyên cho Kaggle, không nới sau khi thấy số: trên Kaggle H2 (0,43–0,47 so với ngưỡng 0,5) và H3 (4,6–4,9 lần so với ngưỡng 3) không đạt.

## 8. Ánh xạ kịch bản với cải tiến

| Kịch bản (local `benchmark/phase2`) | Kịch bản Kaggle tương ứng | Cải tiến đang đo | Loại bằng chứng |
|---|---|---|---|
| `s_r1_zipf.py` (hot) | S4 hot | R1 | Hiệu năng |
| `s_r2_recommendations.py` | S1 | R2 | Hiệu năng |
| `s_r3_mixed.py` | S6, harness R3 | R3 (cộng R1) | Hiệu năng |
| `s_r4_chat.py` | S5, S7e | R4, A7 | Hiệu năng, mất sự kiện |
| `s_r6_bot.py` | harness R6 | R6 | Hiệu năng, chặn bot |
| `s_mixed_final.py` | S6 | Tất cả cùng lúc | Kiểm tra hồi quy |
| (không có) | S3, S7d | R1, A5 | Chỉ kiểm tính đúng, không kiểm tốc độ |
| Test đơn vị | | R5, A1, A2, A3, A5, A7, Health | Hành vi |
