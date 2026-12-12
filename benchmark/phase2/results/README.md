# Minh chứng đo local A B B A — 10/12/2026

Phase 1 đo ở commit `6703b4f`, Phase 2 ở thẻ `phase2-code` (commit `8ae9b40`), cùng một laptop Windows (`Windows-10-10.0.26300`), Python 3.10.18, PostgreSQL 16 trong Docker. Số đo được chạy bằng `run_all.py` và commit nguyên trạng; không file CSV nào bị sửa tay.

| Phiên | Nhóm | Xong lúc | Phút | Kịch bản lỗi |
|---|---|---|---:|---|
| `phase1-s1` | all | 2026-12-10 11:00:54 | 48,2 | không |
| `phase2-s1` | core, r6 | 11:58:47, 12:13:06 | 35,8 + 12,8 | không |
| `phase2-s2` | core, r6 | 12:53:04, 15:04:32 | 35,8 + 12,8 | không |
| `phase1-s2` | all | 2026-12-10 17:06:44 | 48,8 | không |

Nguồn: `meta-*.json` trong từng thư mục phiên. Phase 2 chạy `core` với giới hạn tần suất tắt và `r6` với giới hạn bật (hai lần khởi động app).

Mỗi thư mục phiên có `r1_zipf.csv`, `r2_recommendations.csv`, `r3_mixed.csv`, `r4_chat.csv`, `r6_bot.csv`, `mixed_final.csv`. Mỗi dòng là median của 5 lần lặp trong phiên. Bảng so sánh sinh bằng `python benchmark/phase2/compare.py` ra [docs/results/comparison.md](../../../docs/results/comparison.md); chạy lại lệnh này cho ra đúng file đã commit. Kết luận và giới hạn: [báo cáo nghiệm thu](../../REPORT.md).

Các file khác trong thư mục:

- `probes.json`: id tài khoản thăm dò theo mức lịch sử H, do `seed.py` ghi cho `s_r2_recommendations.py`.
- `r1_zipf.csv`, `r2_recommendations.csv`, `r3_mixed.csv`, `r4_chat.csv`, `mixed_final.csv` ở thư mục gốc: lượt đo thử đầu tiên của Phase 2 (một bản, không có Phase 1 cùng máy), là nguồn của bảng cũ trong [docs/results/summary.md](../../../docs/results/summary.md). Không dùng để so sánh.

Thư mục [../results-tham-khao](../results-tham-khao) là lượt A B B A trước đó (7–8/12/2026), giữ để tham khảo. Báo cáo dùng lượt 10/12 ở đây.
