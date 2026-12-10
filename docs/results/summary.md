# Tổng hợp kết quả thực nghiệm Phase 2

Điền sau khi nhóm chạy benchmark (`benchmark/phase2/README.md`). Mốc Phase 1 lấy từ báo cáo benchmark cũ của nhóm trước; cột "Phase 2" là số đo của nhóm chạy cùng máy, cùng dữ liệu seed, lấy **median của 5 lần**.

| Mã | Cải tiến | Chỉ số | Phase 1 | Phase 2 | Script |
|---|---|---|---|---|---|
| R1 | Khóa theo cặp | RPS swipe Zipf (24 client) | 1.119 | _điền_ | `s_r1_zipf.py` |
| R2 | Cursor + watermark | RPS gợi ý tại H=20.000 | 170 | _điền_ | `s_r2_recommendations.py` |
| R2 | | SQL thực thi (ms) tại H=20.000 | 14,69 | _điền_ | cùng script |
| R3 | Bulkhead | p95 đọc chat khi swipe nóng (ms) | 167,78 | _điền_ | `s_r3_mixed.py` |
| R4 | Chat realtime | req/s nền với 1.000 người dùng | ≈499 | _điền_ | `s_r4_chat.py` |
| R6 | Throttling | RPS hữu ích khi có bot | _đo Phase 1_ | _điền_ | `s_r6_bot.py` |
| Tổng | Mixed | p95 swipe / chat / reco | _đo Phase 1_ | _điền_ | `s_mixed_final.py` |

Các cải tiến không đo bằng tải mà kiểm bằng kiểm thử hành vi: R5 (`IdempotencyTests`), A1 (`ProductionConfigTests`), A2 (`PasswordBytesTests`), A3 (`MigrationTests`), A5 (`ChatLockTests`), A7 (`AsyncSseTests`), Health (`HealthControllerTests`).

## Cách đo Phase 1 để có cột đối chứng
`git checkout <commit gốc trước [W4-T0]>` (cha của commit base), chạy cùng script; script dùng REST nên không cần sửa.
