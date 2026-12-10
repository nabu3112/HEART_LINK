# So sánh Phase 1 và Phase 2 (cùng máy, cùng dữ liệu, cùng script)

Phase 1: 2 phiên; Phase 2: 2 phiên. Ô có dạng `median (min-max giữa các phiên)`.

| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 | Khoảng dao động chồng nhau? |
|---|---|---|---|---|
| R1 RPS uniform | 902 (827-976) | 742 (712-771) | 0.823 | không |
| R1 RPS zipf | 654 (525-783) | 780 (776-784) | 1.19 | có |
| R1 RPS hot | 314 (246-382) | 792 (787-796) | 2.52 | không |
| R1 p95 hot (ms) | 108 (75.9-141) | 35.4 (35-35.9) | 0.327 | không |
| R1 zipf/uniform | 0.743 (0.538-0.947) | 1.05 (1.01-1.1) | 1.42 | không |
| R1 hot/uniform | 0.357 (0.253-0.462) | 1.07 (1.03-1.11) | 2.99 | không |
| R2 RPS H=0 | 967 (565-1.37e+03) | 735 (724-746) | 0.76 | có |
| R2 RPS H=20000 | 428 (354-502) | 514 (512-515) | 1.2 | không |
| R2 p95 H=20000 (ms) | 22.9 (18.8-27) | 21 (20.9-21) | 0.918 | có |
| R2 SQL H=20000 (ms) | 10.6 (9.22-11.9) | 3.23 (3.22-3.24) | 0.306 | không |
| R2 RPS H=20000 / H=0 | 0.496 (0.366-0.626) | 0.699 (0.686-0.711) | 1.41 | không |
| R3 chat p95 alone (ms) | 9.29 (7.57-11) | 8.01 (7.96-8.05) | 0.862 | có |
| R3 chat p95 with swipes (ms) | 109 (101-118) | 14 (13.9-14) | 0.128 | không |
| R3 swipe p95 (ms) | 133 (117-148) | 127 (126-129) | 0.961 | có |
| R3 swipe RPS | 535 (451-620) | 498 (497-499) | 0.93 | có |
| R3 chat p95 with / alone | 12 (10.7-13.4) | 1.74 (1.74-1.75) | 0.145 | không |
| R4 polling req/s (200 users) | 93.3 (93.3-93.3) | 95 (94.8-95.2) | 1.02 | không |
| R4 push delay p50 (ms) | n/a | 8.1 (7-9.2) | n/a | n/a |
| R4 push delay p95 (ms) | n/a | 15.6 (12.3-18.8) | n/a | n/a |
| R6[4 bot clients] bot 429 share | 0 (0-0) | 0.995 (0.995-0.995) | n/a | không |
| R6[4 bot clients] normal 429 share | 0 (0-0) | 0 (0-0) | n/a | có |
| R6[4 bot clients] normal p95 with bot (ms) | 32.5 (28.9-36) | 28.4 (27.9-28.9) | 0.874 | không |
| R6[4 bot clients] normal RPS with bot | 755 (701-810) | 675 (672-677) | 0.893 | không |
| R6[4 bot clients] normal p95 alone (ms) | 23 (21.1-24.9) | 26.5 (26.3-26.7) | 1.15 | không |
| R6[4 bot clients] normal RPS alone | 925 (834-1.02e+03) | 775 (767-783) | 0.838 | không |
| R6[4 bot clients] normal p95 with / alone | 1.19 (1.14-1.24) | 1.06 (1.06-1.06) | 0.892 | không |
| R6[4 bot clients] normal RPS with / alone | 0.819 (0.797-0.841) | 0.871 (0.865-0.877) | 1.06 | không |
| R6[16 bot clients] bot 429 share | 0 (0-0) | 0.996 (0.996-0.996) | n/a | không |
| R6[16 bot clients] normal 429 share | 0 (0-0) | 0 (0-0) | n/a | có |
| R6[16 bot clients] normal p95 with bot (ms) | 40 (37.1-43) | 27.8 (27.6-28.1) | 0.696 | không |
| R6[16 bot clients] normal RPS with bot | 477 (444-511) | 688 (683-692) | 1.44 | không |
| R6[16 bot clients] normal p95 alone (ms) | 19.8 (16.3-23.3) | 25.5 (25.1-25.9) | 1.29 | không |
| R6[16 bot clients] normal RPS alone | 1,035 (854-1,215) | 796 (790-802) | 0.769 | không |
| R6[16 bot clients] normal p95 with / alone | 2.06 (1.84-2.27) | 1.1 (1.1-1.11) | 0.537 | không |
| R6[16 bot clients] normal RPS with / alone | 0.47 (0.42-0.52) | 0.864 (0.863-0.865) | 1.84 | không |
| Mixed chat_read p95 (ms) | 130 (115-145) | 30.6 (30.2-31) | 0.235 | không |
| Mixed chat_read RPS | 92.5 (77.9-107) | 377 (372-382) | 4.08 | không |
| Mixed reco p95 (ms) | 129 (115-143) | 37.1 (35.6-38.5) | 0.287 | không |
| Mixed reco RPS | 92.2 (78-106) | 304 (289-319) | 3.3 | không |
| Mixed swipe p95 (ms) | 163 (141-185) | 220 (211-228) | 1.35 | không |
| Mixed swipe RPS | 380 (319-442) | 225 (217-233) | 0.591 | không |

## Kiểm tra tiêu chí chấp nhận (docs/experiments/DESIGN.md, mục 5)

| Giả thuyết | Tiêu chí | Kết quả |
|---|---|---|
| H1 (R1) | Phase 2: RPS một hồ sơ hot >= 0,8 x RPS đều, và tỷ lệ này cao hơn Phase 1 | ĐẠT |
| H2 (R2) | Phase 2 giữ được >= 0,5 RPS khi H=20.000 so với H=0 và hơn Phase 1; SQL(H=20.000) nhỏ hơn Phase 1 | ĐẠT |
| H3 (R3) | p95 chat khi có swipe nóng tăng <= 3 lần so với chạy một mình, và ít hơn Phase 1 | ĐẠT |
| H4 (R4) | Phase 2: p95 độ trễ push <= 100 ms (Phase 1 chờ tới 2.000 ms) | ĐẠT |
| H5 (R6) | Phase 2: bot 16 kết nối bị 429 >= 95%, người dùng thường bị 429 <= 1% ở cả hai mức bot; Phase 1: bot không bị chặn (< 5%) | ĐẠT |
