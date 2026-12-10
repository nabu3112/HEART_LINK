# So sánh Phase 1 và Phase 2 (cùng máy, cùng dữ liệu, cùng script)

Phase 1: 2 phiên; Phase 2: 2 phiên. Ô có dạng `median (min-max giữa các phiên)`.

| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 | Khoảng dao động chồng nhau? |
|---|---|---|---|---|
| R1 RPS uniform | 959 (826-1.09e+03) | 648 (593-702) | 0.675 | không |
| R1 RPS zipf | 663 (590-737) | 674 (626-722) | 1.02 | có |
| R1 RPS hot | 315 (230-401) | 684 (639-729) | 2.17 | không |
| R1 p95 hot (ms) | 144 (80.5-207) | 50.1 (39.3-60.9) | 0.348 | không |
| R1 zipf/uniform | 0.694 (0.674-0.715) | 1.04 (1.03-1.06) | 1.5 | không |
| R1 hot/uniform | 0.322 (0.278-0.367) | 1.06 (1.04-1.08) | 3.28 | không |
| R2 RPS H=0 | 1,153 (1,021-1,286) | 711 (703-720) | 0.617 | không |
| R2 RPS H=20000 | 480 (468-492) | 487 (479-494) | 1.01 | có |
| R2 p95 H=20000 (ms) | 20.6 (19.2-22) | 22.8 (21.7-23.9) | 1.11 | có |
| R2 SQL H=20000 (ms) | 9.19 (9.16-9.23) | 3.67 (3.41-3.94) | 0.4 | không |
| R2 RPS H=20000 / H=0 | 0.42 (0.382-0.458) | 0.685 (0.666-0.703) | 1.63 | không |
| R3 chat p95 alone (ms) | 11 (8.4-13.7) | 8.77 (8.64-8.91) | 0.796 | có |
| R3 chat p95 with swipes (ms) | 131 (107-155) | 15.7 (15.5-15.9) | 0.12 | không |
| R3 swipe p95 (ms) | 151 (131-171) | 129 (122-135) | 0.854 | có |
| R3 swipe RPS | 485 (456-514) | 459 (448-470) | 0.946 | có |
| R3 chat p95 with / alone | 12 (11.3-12.7) | 1.79 (1.78-1.79) | 0.149 | không |
| R4 polling req/s (200 users) | 93.5 (93.4-93.6) | 93.6 (93.4-93.7) | 1 | có |
| R4 push delay p50 (ms) | n/a | 8.7 (7.3-10.1) | n/a | n/a |
| R4 push delay p95 (ms) | n/a | 13.4 (12-14.8) | n/a | n/a |
| R6[4 bot clients] bot 429 share | 0 (0-0) | 0.995 (0.995-0.995) | n/a | không |
| R6[4 bot clients] normal 429 share | 0 (0-0) | 0 (0-0) | n/a | có |
| R6[4 bot clients] normal p95 with bot (ms) | 24.9 (22-27.9) | 30.6 (29.4-31.8) | 1.23 | không |
| R6[4 bot clients] normal RPS with bot | 847 (780-915) | 635 (630-640) | 0.749 | không |
| R6[4 bot clients] normal p95 alone (ms) | 20.8 (20.2-21.4) | 30.2 (29.9-30.4) | 1.45 | không |
| R6[4 bot clients] normal RPS alone | 1,062 (1,006-1,119) | 700 (679-720) | 0.659 | không |
| R6[4 bot clients] normal p95 with / alone | 1.09 (1.09-1.1) | 1.02 (1.01-1.03) | 0.934 | không |
| R6[4 bot clients] normal RPS with / alone | 0.797 (0.776-0.818) | 0.908 (0.888-0.928) | 1.14 | không |
| R6[16 bot clients] bot 429 share | 0 (0-0) | 0.996 (0.996-0.996) | n/a | không |
| R6[16 bot clients] normal 429 share | 0 (0-0) | 0 (0-0) | n/a | có |
| R6[16 bot clients] normal p95 with bot (ms) | 42.7 (40.7-44.7) | 30 (30-30) | 0.702 | không |
| R6[16 bot clients] normal RPS with bot | 460 (442-478) | 638 (637-640) | 1.39 | không |
| R6[16 bot clients] normal p95 alone (ms) | 18.6 (17.4-19.7) | 28.2 (28.1-28.3) | 1.52 | không |
| R6[16 bot clients] normal RPS alone | 1,085 (1,027-1,144) | 733 (728-737) | 0.675 | không |
| R6[16 bot clients] normal p95 with / alone | 2.32 (2.28-2.36) | 1.07 (1.07-1.07) | 0.462 | không |
| R6[16 bot clients] normal RPS with / alone | 0.424 (0.418-0.43) | 0.871 (0.868-0.874) | 2.06 | không |
| Mixed chat_read p95 (ms) | 145 (113-177) | 26.4 (23.7-29.1) | 0.183 | không |
| Mixed chat_read RPS | 89.2 (78.1-100) | 413 (358-469) | 4.63 | không |
| Mixed reco p95 (ms) | 144 (111-177) | 30.6 (27.3-33.9) | 0.213 | không |
| Mixed reco RPS | 90 (78.5-101) | 347 (301-393) | 3.86 | không |
| Mixed swipe p95 (ms) | 176 (142-210) | 185 (161-209) | 1.05 | có |
| Mixed swipe RPS | 369 (321-417) | 250 (214-285) | 0.677 | không |

## Kiểm tra tiêu chí chấp nhận (docs/experiments/DESIGN.md, mục 5)

| Giả thuyết | Tiêu chí | Kết quả |
|---|---|---|
| H1 (R1) | Phase 2: RPS một hồ sơ hot >= 0,8 x RPS đều, và tỷ lệ này cao hơn Phase 1 | ĐẠT |
| H2 (R2) | Phase 2 giữ được >= 0,5 RPS khi H=20.000 so với H=0 và hơn Phase 1; SQL(H=20.000) nhỏ hơn Phase 1 | ĐẠT |
| H3 (R3) | p95 chat khi có swipe nóng tăng <= 3 lần so với chạy một mình, và ít hơn Phase 1 | ĐẠT |
| H4 (R4) | Phase 2: p95 độ trễ push <= 100 ms (Phase 1 chờ tới 2.000 ms) | ĐẠT |
| H5 (R6) | Phase 2: bot 16 kết nối bị 429 >= 95%, người dùng thường bị 429 <= 1% ở cả hai mức bot; Phase 1: bot không bị chặn (< 5%) | ĐẠT |
