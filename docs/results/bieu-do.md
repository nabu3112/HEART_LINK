# Biểu đồ so sánh Phase 1 và Phase 2

Nguồn số liệu: 4 phiên Kaggle CPU theo thứ tự A B B A ([kaggle/results](../../benchmark/kaggle/results)). Mỗi bản chạy 2 phiên; cột là trung vị 2 phiên, chấm đen là từng phiên.
Vẽ lại: `python benchmark/kaggle/make_charts.py benchmark/kaggle/results docs/results/charts` (cần `pandas`, `matplotlib`). Bảng đầy đủ: [comparison.md](../../benchmark/kaggle/results/comparison.md); phân tích: [REPORT.md](../../benchmark/REPORT.md).

## Tổng quan

![Tổng quan](charts/tong_quan_he_so.png)

Thông lượng tính Phase 2 / Phase 1, độ trễ tính Phase 1 / Phase 2: lớn hơn 1 là Phase 2 tốt hơn. Ba dòng dưới 1 là chi phí của Phase 2.

## R1 — Khóa theo cặp

![R1](charts/r1_ho_so_hot.png)

| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 |
|---|---|---|---|
| RPS swipe, dồn 1 hồ sơ hot | 864; 919 | 1.789; 1.843 | 2,04 |
| p95 swipe hồ sơ hot (ms) | 44,2; 41,2 | 17,9; 17,7 | 0,42 |
| RPS hot / RPS đều | 0,58; 0,57 | 1,09; 1,11 | 1,90 |

## R2 — Cursor và mốc `feed_state`

![R2](charts/r2_goi_y_theo_lich_su.png)

| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 |
|---|---|---|---|
| RPS gợi ý, H = 20.000 | 218; 219 | 518; 481 | 2,29 |
| RPS gợi ý, H = 0 | 1.927; 1.851 | 992; 998 | 0,53 |
| SQL gợi ý H = 20.000 (ms) | 11,7; 12,8 | 4,0; 4,7 | 0,35 |

## R3 — Bulkhead cho swipe

![R3](charts/r3_chat_khi_swipe_don.png)

| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 |
|---|---|---|---|
| p95 đọc chat, chạy một mình (ms) | 6,9; 6,4 | 5,9; 5,9 | 0,89 |
| p95 đọc chat khi swipe dồn (ms) | 71,1; 64,9 | 27,3; 28,8 | 0,41 |
| RPS đọc chat khi swipe dồn | 229; 247 | 531; 493 | 2,15 |

## R4 — Đẩy tin nhắn qua SSE

![R4](charts/r4_day_tin_nhan.png)

| Chỉ số | Phase 1 | Phase 2 |
|---|---|---|
| Tin nhắn nhận qua SSE (trên 50) | 0; 0 | 50; 50 |
| Độ trễ đẩy p50 (ms) | không có | 6,3; 6,0 |

## R6 — Giới hạn tần suất

![R6](charts/r6_bot.png)

| Chỉ số (16 bot) | Phase 1 | Phase 2 | Phase 2 / Phase 1 |
|---|---|---|---|
| Request của bot bị 429 | 0%; 0% | 99,6%; 99,7% | |
| Request người thường bị 429 | 0%; 0% | 0%; 0% | |
| RPS người thường khi có bot | 874; 950 | 1.189; 1.239 | 1,33 |

## A7 — Ghi SSE bất đồng bộ

![A7](charts/a7_su_kien_sse_bi_mat.png)

| Chỉ số | Phase 1 | Phase 2 |
|---|---|---|
| Sự kiện mất ở 3.000 kết nối (trên 200) | 3; 7 | 0; 0 |

## Tải hỗn hợp

![Tải hỗn hợp](charts/tai_hon_hop.png)

| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 |
|---|---|---|---|
| RPS đọc chat | 143; 170 | 580; 547 | 3,59 |
| RPS gợi ý | 148; 174 | 413; 382 | 2,47 |
| RPS swipe | 591; 691 | 494; 532 | 0,80 |

R5, A1, A2, A3, A5 và Health không đo tốc độ; minh chứng bằng test.
