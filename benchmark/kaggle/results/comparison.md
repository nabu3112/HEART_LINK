# So sánh Kaggle A B B A (tự sinh)

Sinh bằng `python benchmark/kaggle/compare_kaggle.py benchmark/kaggle/results` (cần `pandas`). Mỗi ô ghi giá trị phiên s1 và s2; cột tỷ lệ là median Phase 2 chia median Phase 1. Cột cuối chỉ so khoảng của 2 phiên, không phải kiểm định thống kê. Đọc cùng [báo cáo nghiệm thu](../../REPORT.md).

| Chỉ số | Phase 1 (s1; s2) | Phase 2 (s1; s2) | Phase 2 / Phase 1 | Khoảng chồng nhau? |
|---|---|---|---|---|
| S1 RPS H=0 (notebook) | 1926.5; 1851.2 | 992.2; 997.6 | 0.53 | KHÔNG |
| S1 RPS H=20000 | 217.9; 218.9 | 517.8; 480.5 | 2.29 | KHÔNG |
| S1 RPS(H=20000)/RPS(H=0) | 0.11; 0.12 | 0.52; 0.48 | 4.34 | KHÔNG |
| S1 SQL ms H=20000 (EXPLAIN) | 11.73; 12.82 | 3.96; 4.73 | 0.35 | KHÔNG |
| S1 p95 ms H=20000 | 51.9; 52.3 | 21.8; 23.4 | 0.43 | KHÔNG |
| S2 swipe RPS @1 clients | 146.5; 148.0 | 164.3; 183.5 | 1.18 | KHÔNG |
| S2 swipe RPS @16 clients | 1253.0; 1361.5 | 1076.4; 1128.2 | 0.84 | KHÔNG |
| S2 swipe RPS @64 clients | 1214.7; 1268.8 | 887.2; 1047.0 | 0.78 | KHÔNG |
| S2 swipe p95 ms @64 | 98.6; 95.8 | 88.1; 66.3 | 0.79 | KHÔNG |
| S4 zipf hot RPS | 413.0; 444.0 | 376.9; 412.2 | 0.92 | KHÔNG |
| S4 zipf hot p95 ms | 58.5; 53.9 | 40.1; 34.1 | 0.66 | KHÔNG |
| S6 @64 GET /recommendations p95 ms | 149.5; 140.9 | 25.4; 26.6 | 0.18 | KHÔNG |
| S6 @64 swipe RPS | 693.2; 723.4 | 597.4; 607.1 | 0.85 | KHÔNG |
| S6 @64 swipe p95 ms | 158.2; 151.4 | 141.4; 141.7 | 0.91 | KHÔNG |
| S7a chat send spread RPS | 1291.7; 1360.2 | 1324.0; 1436.4 | 1.04 | có |
| S7b chat send hot match RPS | 248.7; 299.0 | 319.4; 328.7 | 1.18 | KHÔNG |
| S7b chat hot match p95 ms | 145.6; 123.7 | 114.9; 105.1 | 0.82 | KHÔNG |
| S5 SSE events lost @3000 (of 200) | 3; 7 | 0; 0 | 0.00 | KHÔNG |
| R1 uniform RPS | 1477.9; 1611.4 | 1646.0; 1659.7 | 1.07 | KHÔNG |
| R1 hot RPS | 864.3; 918.8 | 1789.3; 1842.6 | 2.04 | KHÔNG |
| R1 hot/uniform ratio | 0.58; 0.57 | 1.09; 1.11 | 1.90 | KHÔNG |
| R1 hot p95 ms | 44.2; 41.2 | 17.9; 17.7 | 0.42 | KHÔNG |
| R2 RPS H=0 | 1834.4; 1910.1 | 1061.8; 1087.5 | 0.57 | KHÔNG |
| R2 RPS H=20000 | 216.2; 220.8 | 503.7; 466.9 | 2.22 | KHÔNG |
| R2 RPS(H=20000)/RPS(H=0) | 0.12; 0.12 | 0.47; 0.43 | 3.87 | KHÔNG |
| R2 SQL ms H=20000 | 12.01; 11.47 | 3.95; 4.80 | 0.37 | KHÔNG |
| R3 chat p95 ms alone | 6.9; 6.4 | 5.9; 5.9 | 0.89 | KHÔNG |
| R3 chat p95 ms with swipes | 71.1; 64.9 | 27.3; 28.8 | 0.41 | KHÔNG |
| R3 chat p95 with/alone | 10.2; 10.2 | 4.6; 4.9 | 0.46 | KHÔNG |
| R3 chat RPS with swipes | 229.1; 246.9 | 531.4; 493.4 | 2.15 | KHÔNG |
| R3 swipe RPS | 1209.1; 1294.8 | 1317.1; 1383.8 | 1.08 | KHÔNG |
| R3 swipe p95 ms | 77.8; 72.5 | 61.5; 60.2 | 0.81 | KHÔNG |
| R4 push delay p50 ms | nan; nan | 6.3; 6.0 | nan | có |
| R4 push delivered (of 50) | 0; 0 | 50; 50 | nan | KHÔNG |
| Mixed chat_read RPS | 143.3; 170.0 | 579.5; 546.8 | 3.59 | KHÔNG |
| Mixed chat_read p95 ms | 113.0; 95.2 | 24.8; 26.3 | 0.25 | KHÔNG |
| Mixed reco RPS | 147.8; 173.7 | 412.6; 381.8 | 2.47 | KHÔNG |
| Mixed swipe RPS | 590.6; 690.7 | 494.4; 532.1 | 0.80 | KHÔNG |
| Mixed swipe p95 ms | 126.6; 110.3 | 106.2; 103.1 | 0.88 | KHÔNG |
| R6 bot 429 share @16 | 0.000; 0.000 | 0.996; 0.997 | nan | KHÔNG |
| R6 normal 429 share @16 | 0.000; 0.000 | 0.000; 0.000 | nan | có |
| R6 normal p95 ratio @16 (with bot/alone) | 2.12; 1.99 | 1.37; 1.35 | 0.66 | KHÔNG |
| R6 normal RPS with bot @16 | 874.2; 949.6 | 1189.2; 1239.2 | 1.33 | KHÔNG |
| R6 normal alone RPS @16 | 1631.8; 1753.0 | 1938.7; 1988.8 | 1.16 | KHÔNG |
| R6 normal alone p95 ms @16 | 14.2; 12.8 | 11.0; 10.8 | 0.81 | KHÔNG |
