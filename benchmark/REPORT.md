# Báo cáo nghiệm thu hiệu năng Heartlink — Phase 2 so với Phase 1

## Phiên bản và kết luận

- Phase 1: commit `6703b4f`. Phase 2: thẻ `phase2-code`, commit `8ae9b40`.
- Hai thực nghiệm độc lập, mỗi thực nghiệm 4 phiên theo thứ tự A B B A:
  - Local (laptop Windows, PostgreSQL trong Docker): 10/12/2026, `phase1-s1` → `phase2-s1` → `phase2-s2` → `phase1-s2`.
  - Kaggle CPU (PostgreSQL cài trực tiếp): 10–11/12/2026, cùng thứ tự.
- Mọi phiên có `failed: []` trong metadata; bảng local sinh lại từ CSV bằng `compare.py` khớp từng dòng với [docs/results/comparison.md](../docs/results/comparison.md); bảng Kaggle sinh bằng `compare_kaggle.py` ([kaggle/results/comparison.md](kaggle/results/comparison.md)).
- **Cả năm tiêu chí H1 đến H5 đạt trên local.** Trên Kaggle H1, H4, H5 đạt; **H2 và H3 không đạt đúng ngưỡng**: tỷ lệ RPS gợi ý H=20.000/H=0 là 0,43–0,47 (ngưỡng 0,5; Phase 1 là 0,12) và p95 chat tăng 4,6–4,9 lần khi có swipe nóng (ngưỡng 3 lần; Phase 1 là 10,2 lần).
- Hai nền cùng chiều với R1, R2, R3, R4, R6. Phase 2 có chi phí đo được: RPS swipe khi tải hỗn hợp thấp hơn (0,59 lần local, 0,80 lần Kaggle) và RPS gợi ý khi lịch sử rỗng thấp hơn trên Kaggle (0,53 đến 0,57 lần).

Biểu đồ của các bảng dưới đây: [docs/results/bieu-do.md](../docs/results/bieu-do.md).

Kết luận chỉ áp dụng cho một instance, giới hạn tần suất tắt (trừ R6), dữ liệu tổng hợp 50.000 người dùng. Không suy ra sẵn sàng production.

## Môi trường và phương pháp

| | Local | Kaggle |
|---|---|---|
| Máy | Laptop Windows (`Windows-10-10.0.26300`), CPU và RAM chưa ghi | Intel Xeon 2,20 GHz, 4 vCPU, 32 GB |
| Java | JDK 24 | OpenJDK 21.0.12.1 |
| PostgreSQL | 16 (`postgres:16-alpine` trong Docker) | 16.16 cài trực tiếp |
| Bộ sinh tải | Python 3.10.18, `benchmark/phase2` | Notebook S1 đến S7 cộng `benchmark/phase2` (phần 13) |
| Cấu hình chung | JVM `-Xms1g -Xmx2g`, `shared_buffers=512MB`, `max_connections=200`, Hikari 10, 50.000 người dùng, cửa sổ 30 giây, làm nóng 5 giây, 5 lần lặp mỗi phiên | như local |

Mỗi phiên tạo database mới. Giới hạn tần suất tắt ở R1 đến R4 và mixed (Phase 2 chạy với `--app.ratelimit.enabled=false`), bật ở R6. Cách chạy: [README.md](README.md); thiết kế và tiêu chí: [docs/experiments/DESIGN.md](../docs/experiments/DESIGN.md).

## Kết quả local — bảng chính

Nguồn: [phase2/results](phase2/results) qua `compare.py`. Ô có dạng median (min-max giữa 2 phiên); tỷ lệ là Phase 2 chia Phase 1.

| Chỉ số | Phase 1 | Phase 2 | Tỷ lệ | Khoảng chồng nhau? |
|---|---|---|---|---|
| R1 RPS swipe một hồ sơ nóng | 314 (246-382) | 792 (787-796) | 2,52 | không |
| R1 p95 hot (ms) | 108 (75,9-141) | 35,4 (35-35,9) | 0,33 | không |
| R1 RPS hot / RPS đều | 0,357 | 1,07 | 2,99 | không |
| R1 RPS lưu lượng đều | 902 (827-976) | 742 (712-771) | 0,82 | không |
| R2 SQL tại H=20.000 (ms) | 10,6 (9,22-11,9) | 3,23 (3,22-3,24) | 0,31 | không |
| R2 RPS tại H=20.000 | 428 (354-502) | 514 (512-515) | 1,20 | không |
| R2 RPS(H=20.000) / RPS(H=0) | 0,496 | 0,699 | 1,41 | không |
| R2 RPS tại H=0 | 967 (565-1.370) | 735 (724-746) | 0,76 | có |
| R3 p95 chat khi có swipe (ms) | 109 (101-118) | 14 (13,9-14) | 0,13 | không |
| R3 p95 chat khi có swipe / một mình | 12 | 1,74 | 0,15 | không |
| R3 RPS swipe | 535 (451-620) | 498 (497-499) | 0,93 | có |
| R4 độ trễ push p50 / p95 (ms) | không có push | 8,1 / 15,6 | | |
| R4 request nền khi polling (200 người, req/s) | 93,3 | 95 | 1,02 | không |
| R6 bot 16 kết nối: tỷ lệ 429 | 0 | 0,996 | | |
| R6 bot 16: người thường bị 429 | 0 | 0 | | |
| R6 bot 16: p95 người thường khi có bot / một mình | 2,06 | 1,10 | 0,54 | không |
| R6 bot 16: RPS người thường khi có bot | 477 | 688 | 1,44 | không |
| R6 bot 16: RPS người thường một mình | 1.035 | 796 | 0,77 | không |
| Mixed: RPS đọc chat | 92,5 | 377 | 4,08 | không |
| Mixed: RPS gợi ý | 92,2 | 304 | 3,30 | không |
| Mixed: RPS swipe | 380 | 225 | 0,59 | không |

R4 ở dòng polling đo phần polling của cả hai bản (Phase 2 vẫn hỗ trợ polling); lợi ích của R4 là client dùng push thì không cần các request đó.

## Kết quả Kaggle — bảng chính

Nguồn: [kaggle/results](kaggle/results) qua `compare_kaggle.py`. Mỗi ô ghi giá trị phiên s1; s2. Tỷ lệ là median Phase 2 chia median Phase 1.

| Chỉ số | Phase 1 | Phase 2 | Tỷ lệ |
|---|---|---|---|
| S1 RPS gợi ý, H=0 | 1.926; 1.851 | 992; 998 | 0,53 |
| S1 RPS gợi ý, H=20.000 | 218; 219 | 518; 481 | 2,29 |
| S1 SQL tại H=20.000 (ms) | 11,7; 12,8 | 4,0; 4,7 | 0,35 |
| R1 RPS một hồ sơ nóng | 864; 919 | 1.789; 1.843 | 2,04 |
| R1 RPS hot / RPS đều | 0,58; 0,57 | 1,09; 1,11 | |
| R1 RPS lưu lượng đều | 1.478; 1.611 | 1.646; 1.660 | 1,07 |
| R2 RPS(H=20.000) / RPS(H=0) | 0,12; 0,12 | 0,47; 0,43 | |
| R2 SQL tại H=20.000 (ms) | 12,0; 11,5 | 3,95; 4,80 | 0,37 |
| R3 p95 chat khi có swipe (ms) | 71,1; 64,9 | 27,3; 28,8 | 0,41 |
| R3 p95 chat khi có swipe / một mình | 10,2; 10,2 | 4,6; 4,9 | |
| R3 RPS swipe | 1.209; 1.295 | 1.317; 1.384 | 1,08 |
| R4 độ trễ push p50 (ms), tin nhận được | không có push | 6,3; 6,0 — 50/50 | |
| S5 sự kiện SSE mất ở 3.000 kết nối (trên 200) | 3; 7 | 0; 0 | |
| R6 bot 16: tỷ lệ 429 | 0; 0 | 0,996; 0,997 | |
| R6 bot 16: p95 người thường khi có bot / một mình | 2,12; 1,99 | 1,37; 1,35 | 0,66 |
| R6 người thường một mình, RPS | 1.632; 1.753 | 1.939; 1.989 | 1,16 |
| Mixed: RPS đọc chat | 143; 170 | 580; 547 | 3,59 |
| Mixed: RPS gợi ý | 148; 174 | 413; 382 | 2,47 |
| Mixed: RPS swipe | 591; 691 | 494; 532 | 0,80 |
| S2 swipe RPS @64 client | 1.215; 1.269 | 887; 1.047 | 0,78 |

Đối chiếu với báo cáo Kaggle của nhóm Phase 1: S1 Phase 1 của chúng tôi (H=0: 1.927; H=20.000: 218 RPS; SQL 12,0 ms) và S2 (147/544/1.253/1.267/1.215 RPS ở 1/4/16/32/64 client) lệch 10 đến 25% so với số của họ (2.038; 170; 14,69 ms; 133/588/1.379/1.347/1.322), nên thiết lập tái lập được.

## Tiêu chí chấp nhận

| Giả thuyết | Tiêu chí (DESIGN.md mục 5) | Local | Kaggle |
|---|---|---|---|
| H1 (R1) | RPS hot >= 0,8 × RPS đều và cao hơn Phase 1 | Đạt: 1,07 so với 0,357 | Đạt: 1,09–1,11 so với 0,57–0,58 |
| H2 (R2) | RPS(H=20.000)/RPS(H=0) >= 0,5 và hơn Phase 1; SQL nhỏ hơn | Đạt: 0,699; SQL 3,23 so với 10,6 ms | **Không đạt** ngưỡng 0,5: 0,43–0,47 (Phase 1: 0,12); SQL 4,4 so với 11,8 ms |
| H3 (R3) | p95 chat khi có swipe tăng <= 3 lần và ít hơn Phase 1 | Đạt: 1,74 lần | **Không đạt**: 4,6–4,9 lần (Phase 1: 10,2) |
| H4 (R4) | p95 độ trễ push <= 100 ms | Đạt: 15,6 ms | Đạt (p50 6,0–6,3 ms; 50/50 tin) |
| H5 (R6) | Bot 16 bị 429 >= 95%, người thường <= 1% | Đạt: 99,6% và 0% | Đạt: 99,6–99,7% và 0% |

H2 trên Kaggle: hai điều kiện "hơn Phase 1" và "SQL nhỏ hơn" đạt, riêng ngưỡng tuyệt đối 0,5 không đạt. Ngưỡng được đặt trước khi chạy Kaggle và không được nới lại sau khi thấy số.

## Kiểm tính đúng (không đo tốc độ)

| Kiểm tra | Phase 1 | Phase 2 |
|---|---|---|
| S3 swipe đồng thời hai chiều: match tạo ra so với dự kiến | 1.150 / 1.150 cả 2 phiên | 1.150 / 1.150 cả 2 phiên |
| S3 deadlock, vi phạm bất biến database, lỗi 5xx khác 503 | 0 | 0 |
| S3 số lần thử lại sau `503` (bulkhead) | 0 | 1.864/1.031/959 (s1), 1.926/713/550 (s2) |
| S7d quyền chat sau khi hủy match: vi phạm | 0 (1.602 và 1.580 request) | 0 (1.605 và 1.592 request) |

S3 của Phase 2 phải thử lại khi gặp `503` nên p95 của S3 không so được giữa hai bản.

## Chi phí và điểm chưa giải thích

- RPS swipe khi tải hỗn hợp thấp hơn: 0,59 lần (local), 0,80 lần (Kaggle). Đây là đánh đổi của bulkhead (tối đa 6 swipe đồng thời) để đọc chat và gợi ý không bị kéo chậm.
- Khi tải nhẹ và đều, local cho Phase 2 thấp hơn (R1 đều 0,82; R6 người thường một mình 0,77) còn Kaggle thì không (1,07 và 1,16). Chưa biết nguyên nhân; thí nghiệm tách biến đề xuất (bulkhead 1000 so với 6) chưa chạy.
- RPS gợi ý khi lịch sử rỗng thấp hơn trên Kaggle (0,53–0,57), trên local khoảng dao động chồng nhau. Giả thuyết chưa kiểm chứng: R2 làm endpoint gợi ý ghi `feed_state` nên không còn là giao dịch chỉ đọc.

## Giới hạn

- 2 phiên mỗi bản; cột "khoảng chồng nhau" không phải kiểm định thống kê.
- Kịch bản `hot` và mức bot 16 được thiết kế sau khi thấy số thử của Phase 1.
- Local: bộ sinh tải cùng máy với app và database; cấu hình CPU/RAM chưa ghi. Kaggle: hai phiên Commit, hai phiên tương tác; có thể khác máy vật lý.
- Giới hạn tần suất tắt ngoài R6; tầng hai (Redis, hai instance, nginx) chưa đo tải.
- R4 chỉ đo 200 kết nối và 50 tin; S5 đo tới 3.000 kết nối.
- R5, A1, A2, A3, A5, A7, Health được kiểm bằng test hành vi, không thuộc báo cáo này (xem [README](../README.md) mục 9).
