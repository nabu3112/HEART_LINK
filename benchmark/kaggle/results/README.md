# Minh chứng Kaggle A B B A — 10–11/12/2026

Bốn phiên chạy notebook [../heartlink_kaggle_ab.ipynb](../heartlink_kaggle_ab.ipynb) trên Kaggle CPU (Intel Xeon 2,20 GHz, 4 vCPU, 32 GB; OpenJDK 21.0.12.1; PostgreSQL 16.16 cài trực tiếp). Nguồn là bốn ZIP do nhóm tải từ Kaggle; ZIP gốc không đưa vào repo vì chứa file thô `raw_*.csv.gz` (14–17 MB mỗi ZIP).

| Thư mục | ZIP gốc | Commit | Bắt đầu (`env.json`) | Chế độ chạy | SHA256 ZIP gốc |
|---|---|---|---|---|---|
| `p1s1` | `results_phase1_s1.zip` | `6703b4f` | 2026-12-10 16:28:07 | Commit | `8aa0da64290f852d1f7488a236ea6cd0464e2674b3c312f9c4d3d2f7c83d7a72` |
| `p2s1` | `results_phase2_s1.zip` | `8ae9b40` | 2026-12-10 18:17:53 | Commit | `3e0180af70f609042d5e3a01db15608a45e5f628982c41f5d6e7b4e5c960e503` |
| `p2s2` | `results_phase2_s2.zip` | `8ae9b40` | 2026-12-11 00:19:30 | Tương tác (Run All) | `5801f1ad999536dbccd4a4cf0216344492cfc3247b48e758dd4530aa411453a0` |
| `p1s2` | `results_phase1_s2.zip` | `6703b4f` | 2026-12-11 05:59:56 | Tương tác (Run All) | `f8f1102e7d0b7e20da04d16e8bcfe39cceec63eb195281031cbb357d9c6a5e5b` |

Mỗi thư mục giữ nguyên byte các file nhỏ của ZIP: `env.json` (cấu hình, phần cứng, commit, `quick_mode: false`), `summary.csv` (S1 đến S7), `s3_correctness.csv`, `s5_sse.csv`, `s7d_unmatch_consistency.csv`, và `harness/<label>/` (CSV và `meta-*.json` của bộ script `benchmark/phase2`, đều `failed: []`). Bỏ ra ngoài: `raw_*.csv.gz` và ảnh `*.png`.

[comparison.md](comparison.md) sinh bằng `python benchmark/kaggle/compare_kaggle.py benchmark/kaggle/results`; chạy trên các file trong repo cho cùng kết quả với chạy trên bốn ZIP đầy đủ. Kết luận, tiêu chí và giới hạn: [báo cáo nghiệm thu](../../REPORT.md).

CSV/JSON là dữ liệu minh chứng, không phải script cần chạy. Không đưa `.env`, token hay mật khẩu vào thư mục này.
