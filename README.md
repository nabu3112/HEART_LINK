# Heartlink — Backend ứng dụng hẹn hò, Phase 2

Phase 2 cải tiến kiến trúc và mã nguồn của Heartlink Phase 1 (commit `6703b4f`). Bản cải tiến được đánh dấu bằng thẻ `phase2-code` (commit `8ae9b40`).
README Phase 1 được giữ ở [docs/phase1/README.md](docs/phase1/README.md); báo cáo nghiệm thu hiệu năng ở [benchmark/REPORT.md](benchmark/REPORT.md).

Backend ghép đôi: gợi ý hồ sơ, quẹt thích/bỏ qua, tạo match khi thích hai chiều, chat và thông báo thời gian thực.

## 1. Bài toán và phạm vi
- Dịch vụ RESTful cho một ứng dụng hẹn hò gồm các phân hệ: xác thực và hồ sơ, gợi ý, quẹt, match, chat, thông báo.
- Phase 1 đã có đủ nghiệp vụ. Phase 2 giữ nguyên nghiệp vụ và API, tập trung vào hiệu năng khi dữ liệu lớn và nhiều thao tác ghi đồng thời, độ tin cậy, bảo mật cấu hình và khả năng chạy nhiều instance.
- Phạm vi: một database PostgreSQL; chạy một instance (mặc định) hoặc hai instance sau nginx, dùng Redis để chia sẻ sự kiện và giới hạn tần suất.

| Tác nhân | Chức năng |
| --- | --- |
| Public | Đăng ký, đăng nhập, làm mới token, đăng xuất |
| Người dùng đã đăng nhập | Xem/sửa hồ sơ, lấy gợi ý, quẹt, xem/hủy match, chat, xem và nhận thông báo |
| Bộ cân bằng tải / giám sát | Gọi `/health/live`, `/health/ready` để biết instance còn phục vụ được |

## 2. Nghiệp vụ
### 2.1. Tài khoản và hồ sơ
- Đăng ký bằng email, mật khẩu (6 đến 72 ký tự và **tối đa 72 byte UTF-8**, giới hạn của BCrypt), tên và giới thiệu.
- Đăng nhập trả `access_token` (1 giờ) và `refresh_token` (7 ngày); refresh thu hồi token cũ, logout thu hồi refresh token được gửi.
- Xem và sửa tên, giới thiệu của mình; `bio: null` để xóa giới thiệu.

### 2.2. Gợi ý và quẹt
- Gợi ý trả hồ sơ chưa quẹt, sắp theo id, kèm `next_cursor` để lấy trang tiếp. Server nhớ vị trí đã quẹt (`feed_state`) nên lần mở app sau không phải duyệt lại lịch sử.
- Quẹt `like` hoặc `pass`; không tự quẹt, không quẹt trùng một người (`409 ALREADY_SWIPED`).
- Client có thể gửi header `Idempotency-Key`: gửi lại cùng khóa và cùng nội dung nhận lại đúng kết quả cũ (kể cả thông tin match), không tạo thêm dữ liệu; cùng khóa khác nội dung bị `422`. Khóa giữ 24 giờ.

### 2.3. Match
- Like hai chiều tạo match ngay trong lượt quẹt thứ hai và một thông báo cho mỗi người; trong database id nhỏ luôn ở `user_a_id`.
- Người dùng xem các match đang hoạt động và có thể hủy (`CANCELLED`, giữ dữ liệu cũ, chặn chat sau khi hủy).

### 2.4. Chat
- Chỉ hai người trong match đang hoạt động được gửi và đọc tin; nội dung không rỗng, tối đa 2.000 ký tự.
- Tin mới được đẩy qua SSE (sự kiện `message.created` chỉ chứa id); client lấy nội dung bằng `GET …/messages?after=<id cuối>`. Đọc tin cũ dùng `before=next_before`.

### 2.5. Thông báo
- Lịch sử thông báo đọc theo trang (`cursor=next_cursor`).
- Kết nối SSE `/api/v1/notifications/stream` nhận `match.created` và `message.created`. Sự kiện chỉ phát sau khi giao dịch commit; client kết nối lại thì đọc lại lịch sử qua REST.

### 2.6. Giới hạn tải
- Quá tần suất cho phép (swipe, gửi tin, auth, mở SSE) trả `429 RATE_LIMITED` kèm `Retry-After`.
- Quá nhiều swipe cùng lúc trên một instance (tối đa 6) trả `503 SERVER_BUSY` kèm `Retry-After`; client thử lại sau.

## 3. Công nghệ sử dụng
| Thành phần | Lựa chọn |
| :--- | :--- |
| Ngôn ngữ | Java 21 |
| Framework | Spring Boot 4.1.1, Spring Security, SSE (`SseEmitter`) |
| Truy cập dữ liệu | Spring Data JPA/Hibernate 7 (`ddl-auto=validate`), PostgreSQL advisory lock |
| Cơ sở dữ liệu | PostgreSQL 16; schema do Flyway quản lý (V1 đến V4) |
| Độ tin cậy | Resilience4j (bulkhead swipe, circuit breaker cho Redis) |
| Nhiều instance | Redis 7 (pub/sub sự kiện, token bucket bằng script Lua), nginx 1.27 |
| Xác thực | JWT, BCrypt |
| Build và đóng gói | Maven Wrapper, Docker, Docker Compose |
| Đo tải | Python (`aiohttp`), notebook Kaggle |

## 4. Kiến trúc
`HTTP → nginx (2 instance) → rate limit filter → swipe bulkhead → JWT filter → Controller → Service → Repository → PostgreSQL`

Sự kiện: `Service → @TransactionalEventListener (sau commit) → EventBus (trong tiến trình hoặc Redis pub/sub) → hàng đợi SSE của từng kết nối → client`.

- Monolith Spring Boot, mã chia theo chức năng: `auth`, `user`, `recommendation`, `swipe`, `match`, `chat`, `notification`; phần dùng chung trong `common` (bảo mật, lỗi, health, bulkhead, cursor), `event`, `ratelimit`.
- Quẹt khóa theo **cặp** người dùng (`pg_advisory_xact_lock`) thay cho khóa hai dòng `users`: A–B và A–C chạy song song, A–B và B–A vẫn tuần tự nên chỉ tạo một match.
- Swipe mới, match, hai thông báo và bản ghi idempotency cùng một transaction; lỗi thì rollback tất cả.
- Gửi tin kiểm tra quyền trước, rồi mới khóa dòng match đến cuối transaction; hủy match dùng cùng dòng nên gửi sau khi hủy bị từ chối.
- Ghi SSE bất đồng bộ: mỗi kết nối có hàng đợi tối đa 64 sự kiện; client không theo kịp bị ngắt và tự kết nối lại.
- Không bật Redis thì dùng `InProcessEventBus` và bộ đếm trong bộ nhớ; Redis lỗi thì circuit breaker chuyển sang bộ đếm cục bộ.

```text
heartlink/
├── pom.xml, mvnw, mvnw.cmd          # Build Maven
├── Dockerfile, docker-compose.yml   # postgres + redis + app1 + app2 + nginx
├── docker-compose.test.yml          # PostgreSQL và Redis cho test tích hợp
├── nginx/default.conf               # Cân bằng tải, limit_req theo IP, không đệm SSE
├── openapi.yaml, seed/seed.sql      # Đặc tả API và dữ liệu demo
└── src/main/
    ├── java/com/example/heartlink/  # auth, user, recommendation, swipe, match, chat,
    │                                # notification, event, ratelimit, common, entity, repository
    └── resources/
        ├── db/migration/V1..V4      # Flyway
        └── ratelimit/token_bucket.lua
benchmark/                           # Script đo tải, notebook Kaggle, báo cáo nghiệm thu
docs/                                # Cải tiến, thiết kế thực nghiệm, kết quả, demo API
images/ER.png                        # Sơ đồ ER
```

## 5. Sơ đồ ER
![Sơ đồ ER Phase 2](images/ER.png)

Sơ đồ vẽ từ schema thật sau khi áp V1 đến V4 lên PostgreSQL 16. V1 tái hiện 6 bảng của Phase 1; V2 thêm `ck_swipe_not_self` và `ck_match_ordered`; V3 thêm `feed_state` (mốc quét gợi ý, quan hệ 1–1 với `users`); V4 thêm `idempotency_keys`. Thiết kế database của Phase 1: [v1.1](heartlink/docs/Database-v1.1.pdf).

## 6. API

Các API nghiệp vụ cần header `Authorization: Bearer <access_token>`, trừ nhóm `/api/v1/auth/**` và `/health/**`. Backend lấy danh tính từ token.

### 6.1. Tài khoản, hồ sơ và sức khỏe
| Method | Đường dẫn | Quyền | Mục đích |
| :--- | :--- | :--- | :--- |
| POST | `/api/v1/auth/register` | Public | Tạo tài khoản |
| POST | `/api/v1/auth/login` | Public | Đăng nhập, nhận access token và refresh token |
| POST | `/api/v1/auth/refresh` | Public | Đổi refresh token còn hiệu lực lấy bộ token mới |
| POST | `/api/v1/auth/logout` | Public | Thu hồi refresh token được gửi |
| GET | `/api/v1/users/me` | Đăng nhập | Xem hồ sơ của mình |
| PATCH | `/api/v1/users/me` | Đăng nhập | Sửa tên, giới thiệu |
| GET | `/health/live` | Public | Tiến trình còn trả lời (không gọi database) |
| GET | `/health/ready` | Public | Database (và Redis nếu bật) sẵn sàng; lỗi trả `503` |

### 6.2. Gợi ý, quẹt, match, chat và thông báo
| Method | Đường dẫn | Quyền | Mục đích |
| :--- | :--- | :--- | :--- |
| GET | `/api/v1/recommendations?limit=20&cursor=` | Đăng nhập | Hồ sơ chưa quẹt; `cursor=next_cursor` để lấy trang tiếp |
| POST | `/api/v1/swipes` | Đăng nhập | `{"target_id": 2, "action": "like"}`; header tùy chọn `Idempotency-Key` |
| GET | `/api/v1/matches?limit=20&offset=0` | Đăng nhập | Các match đang hoạt động |
| DELETE | `/api/v1/matches/{id}` | Thành viên match | Hủy match |
| POST | `/api/v1/matches/{matchId}/messages` | Thành viên match | Gửi `{"content": "Chào bạn!"}` |
| GET | `/api/v1/matches/{matchId}/messages?limit=20` | Thành viên match | Đọc tin; `before=next_before` lấy tin cũ, `after=<id>` lấy tin mới (không dùng cùng lúc) |
| GET | `/api/v1/notifications?limit=20` | Đăng nhập | Lịch sử thông báo; `cursor=next_cursor` lấy trang cũ |
| GET | `/api/v1/notifications/stream` | Đăng nhập | Mở SSE nhận `match.created`, `message.created` |

Mã HTTP: `200/201` thành công, `204` khi hủy/logout, `400` đầu vào sai, `401` chưa xác thực, `403` không thuộc match, `404` không tìm thấy, `409` email hoặc lượt quẹt trùng, `422` dùng lại `Idempotency-Key` cho nội dung khác, `429` quá tần suất, `503` swipe quá tải. Lỗi có dạng:

```json
{ "error": { "code": "ALREADY_SWIPED", "message": "You have already swiped this user" } }
```

## 7. Cài đặt và chạy

PowerShell. Cần Git, JDK 21 và Docker Desktop (Linux engine); Python 3.10+ khi chạy đo tải.

```powershell
git clone https://github.com/nabu3112/HEART_LINK.git
cd HEART_LINK\heartlink
.\mvnw.cmd -version
```

### Cách 1: một instance, chạy app bằng Maven
PostgreSQL chạy trong Docker và mở cổng 5432 cho máy cá nhân (chỉ dùng khi phát triển). App dùng cấu hình mặc định `localhost:5432`, `postgres` / `123456`; Flyway tự tạo bảng khi khởi động.

```powershell
docker run -d --name heartlink-db -p 5432:5432 -e POSTGRES_DB=heartlink -e POSTGRES_PASSWORD=123456 postgres:16-alpine
.\mvnw.cmd spring-boot:run
```

Chờ log `Started HeartlinkApplication`, mở [Swagger UI](http://localhost:8080/swagger-ui/index.html). Redis tắt mặc định nên app dùng bộ đếm và EventBus trong bộ nhớ. IntelliJ: SDK JDK 21, Run `HeartlinkApplication`, không bật profile `docker`. Linux/macOS dùng `./mvnw`.

Nạp dữ liệu demo (xóa dữ liệu hiện có rồi nạp 8 tài khoản, 4 match, 8 thông báo; mật khẩu chung `123456`, ví dụ `anna@example.com`):

```powershell
docker cp seed\seed.sql heartlink-db:/seed.sql
docker exec heartlink-db psql -U postgres -d heartlink -f /seed.sql
```

Dùng `docker cp` thay cho chuyển hướng `<` vì PowerShell không hỗ trợ `<`, còn pipe của PowerShell 5.1 làm hỏng chữ tiếng Việt.

### Cách 2: hai instance sau nginx (Docker Compose)
Compose chạy `postgres`, `redis`, `app1`, `app2`, `nginx`. Chỉ nginx mở cổng `8080`; database và Redis không mở cổng ra máy. Thiếu `DB_PASSWORD` hoặc `JWT_SECRET` thì Compose dừng ngay.

```powershell
if (-not (Test-Path -LiteralPath .env)) { Copy-Item -LiteralPath .env.example -Destination .env }
$jwtBytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($jwtBytes)
[Convert]::ToBase64String($jwtBytes)
notepad .env
```

Dán chuỗi Base64 vào `JWT_SECRET`, đặt `DB_PASSWORD` riêng, lưu file. Dockerfile chép JAR đã build nên phải build trước:

```powershell
.\mvnw.cmd clean package -DskipTests
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
Invoke-RestMethod http://localhost:8080/health/ready
```

Mở [Swagger qua nginx](http://localhost:8080/swagger-ui/index.html). Nạp dữ liệu demo:

```powershell
docker compose cp seed\seed.sql postgres:/seed.sql
docker compose exec postgres psql -U postgres -d heartlink -f /seed.sql
```

Lệnh thường dùng: `docker compose logs -f app1`; `docker compose down` dừng và giữ dữ liệu; thêm `-v` để xóa volume. Database đã chạy Phase 1 được Flyway baseline ở phiên bản 1 rồi chạy tiếp từ V2.

## 8. Dùng thử tính năng và xem đặc tả API

- Đặc tả OpenAPI: [heartlink/openapi.yaml](heartlink/openapi.yaml), gồm 12 thao tác của nhóm auth, gợi ý, quẹt, match, chat, thông báo, kể cả `cursor`, `Idempotency-Key`, `after` và sự kiện SSE. File chưa mô tả `/api/v1/users/me`, `/health/*` và các phản hồi `429`/`503`; xem bảng ở mục 6 hoặc Swagger của app.
- Preview không gửi request: [docs/api-preview.html](docs/api-preview.html). Mở file rồi chọn `heartlink/openapi.yaml`, hoặc import vào [Swagger Editor](https://editor.swagger.io/).
- Swagger UI của app (`/swagger-ui/index.html`) **không đọc `openapi.yaml`**: springdoc sinh đặc tả từ controller lúc chạy (`/v3/api-docs`), nên có đủ 16 endpoint của Phase 2, kể cả `/api/v1/users/me`, `/health/*`, header `Idempotency-Key` và tham số `after`. SSE (`/notifications/stream`) không xem được trong Swagger vì kết nối không kết thúc; dùng `curl.exe -N` như bước 5 dưới.
- Trong Swagger: `Try it out → Execute`. Đăng nhập qua `POST /api/v1/auth/login`, copy riêng `access_token` vào **Authorize**.

Luồng demo trên database thử (dùng email mới và id thật trả về):

1. Đăng ký hai tài khoản mới A và B bằng `POST /api/v1/auth/register`, ví dụ `{"email":"demo-a-001@example.test","password":"Demo@123","name":"Demo A"}`, rồi đăng nhập từng người.
2. A gọi `POST /api/v1/swipes` với `{"target_id": <id B>, "action": "like"}`: mong đợi `201`, `"matched": false`.
3. B like A: mong đợi `201`, `"matched": true` và `match.id`. Gửi lại đúng request đó (không có `Idempotency-Key`) trả `409 ALREADY_SWIPED`.
4. Thử retry an toàn: C like D với header `Idempotency-Key: demo-key-001`, gửi lại y hệt nhận cùng `swipe_id`; đổi `action` thành `pass` với cùng khóa nhận `422 IDEMPOTENCY_KEY_REUSED`.
5. A mở `GET /api/v1/notifications/stream` (`curl.exe -N` kèm header Authorization) rồi B gửi `POST /api/v1/matches/{matchId}/messages`: A nhận sự kiện `message.created`, sau đó `GET …/messages?after=0` trả tin vừa gửi.
6. A `DELETE /api/v1/matches/{id}` trả `204`; B gửi tin tiếp nhận `404 MATCH_NOT_FOUND`.

Có thể chạy cùng luồng bằng IntelliJ HTTP Client: [demo match và chat](docs/match-chat-demo.http), [demo quẹt và retry](docs/swipe-retry-demo.http), môi trường `local` trong [docs/http-client.env.json](docs/http-client.env.json). Hai file này viết theo mã nguồn của thẻ `phase2-code` (DTO, controller, mã lỗi) nhưng **chưa được chạy thử**; đổi email trước mỗi lần chạy, và lưu ý giới hạn auth là 10 request rồi 1 request mỗi 5 giây cho mỗi địa chỉ.

## 9. Kiểm thử và xử lý lỗi

```powershell
cd heartlink
.\mvnw.cmd test
docker compose -f docker-compose.test.yml up -d --wait
$env:HEARTLINK_DB_TESTS="true"; $env:HEARTLINK_REDIS_TESTS="true"
.\mvnw.cmd test
docker compose -f docker-compose.test.yml down
```

Lệnh `test` đầu chỉ chạy test không cần hạ tầng. Test tích hợp dùng PostgreSQL `localhost:55432` và Redis `localhost:56379` do `docker-compose.test.yml` mở, bật bằng `HEARTLINK_DB_TESTS` và `HEARTLINK_REDIS_TESTS`; `HeartlinkApplicationTests` chỉ chạy khi đặt `HEARTLINK_FULL_CONTEXT=true`. Báo cáo ở `target/surefire-reports`. Lần chạy đầy đủ ghi trong [docs/results/summary.md](docs/results/summary.md): 92 test, 0 lỗi, 1 bỏ qua.

| Kiểm thử | Kiểm tra gì |
| --- | --- |
| `PairLockTests`, `SwipeServiceTests` | Khóa theo cặp; like ngược đồng thời tạo đúng một match |
| `RecommendationServiceTests`, `RecommendationWatermarkTests` | Cursor, mốc `feed_state`, không gợi ý lại hồ sơ đã quẹt |
| `SwipeBulkheadFilterTests` | Swipe vượt giới hạn đồng thời chờ rồi nhận `503` |
| `ChatRealtimeTests`, `AsyncSseTests`, `EventCodecTests`, `RedisEventBusTests` | `message.created`, `after`, hàng đợi SSE, sự kiện qua Redis |
| `IdempotencyTests` | Gửi lại cùng khóa, khóa dùng lại cho nội dung khác, gửi đồng thời |
| `RateLimitTests`, `RedisRateLimitTests` | Token bucket, `429` + `Retry-After`, circuit breaker khi Redis lỗi |
| `ProductionConfigTests`, `PasswordBytesTests`, `MigrationTests`, `ChatLockTests`, `HealthControllerTests` | Bí mật bắt buộc, giới hạn 72 byte, ràng buộc CHECK, quyền trước khóa, health |
| `Phase1ApiTests` | Hành vi API của Phase 1 vẫn giữ |

Đo tải theo thứ tự A B B A trên máy local và trên Kaggle: [hướng dẫn chạy](benchmark/README.md), [báo cáo nghiệm thu](benchmark/REPORT.md).

## 10. Cải tiến Phase 2

Mỗi cải tiến có một tài liệu theo cấu trúc *vấn đề – lý thuyết – vì sao hiệu quả – thực nghiệm – đánh đổi* trong [docs/improvements/](docs/improvements).

| Mã | Cải tiến | Mẫu trong slide | Kết quả chính |
|---|---|---|---|
| [R1](docs/improvements/R1-pair-lock.md) | Khóa advisory theo cặp người dùng | Ngoài slide | RPS swipe vào một hồ sơ nóng ×2,5 (local), ×2,0 (Kaggle) |
| [R2](docs/improvements/R2-recommendation.md) | Cursor và mốc `feed_state` | Gần Index table | SQL gợi ý ở H=20.000 còn 0,31 lần (local), 0,37 lần (Kaggle) |
| [R3](docs/improvements/R3-bulkhead.md) | Bulkhead cho swipe | Bulkhead | p95 đọc chat khi có swipe nóng còn 0,13 lần (local), 0,41 lần (Kaggle) |
| [R4](docs/improvements/R4-chat-realtime.md) | Đẩy tin qua SSE, `after`, EventBus Redis | Ngoài slide | Độ trễ push p50 8,1 ms (local), 6,0 đến 6,3 ms (Kaggle) |
| [R5](docs/improvements/R5-idempotency.md) | `Idempotency-Key` cho swipe | Retry | Kiểm bằng test |
| [R6](docs/improvements/R6-throttling.md) | Token bucket, circuit breaker Redis, nginx | Throttling, Gateway Offloading, Circuit Breaker | Bot bị `429` từ 99,5% trở lên, người dùng thường 0% |
| [A1](docs/improvements/A1-hardening.md) | Bí mật bắt buộc, không mở cổng database | Gần Gatekeeper | Kiểm bằng test |
| [A2](docs/improvements/A2-password-bytes.md) | Mật khẩu giới hạn theo byte UTF-8 | Ngoài slide | Kiểm bằng test |
| [A3](docs/improvements/A3-migration.md) | Flyway thay `ddl-auto=update`, ràng buộc CHECK | Khả năng triển khai | Kiểm bằng test |
| [A5](docs/improvements/A5-lock-after-authz.md) | Kiểm tra quyền trước khi khóa match | Ngoài slide | Kiểm bằng test |
| [A7](docs/improvements/A7-async-sse.md) | Ghi SSE bất đồng bộ, hàng đợi có giới hạn | Gần Queue-Based Load Leveling | 0 sự kiện mất ở 3.000 kết nối (Phase 1 mất 3 và 7 trên 200) |
| [Health](docs/improvements/HEALTH-endpoint.md) | `/health/live`, `/health/ready` | Health Endpoint Monitoring | Kiểm bằng test |

Cái giá đo được: RPS swipe khi tải hỗn hợp còn 0,59 lần (local) và 0,80 lần (Kaggle); RPS gợi ý khi lịch sử rỗng thấp hơn trên Kaggle. Hạn chế đầy đủ ở [benchmark/REPORT.md](benchmark/REPORT.md).

## 11. Tài liệu

| Tài liệu | Nội dung |
| --- | --- |
| [docs/improvements/](docs/improvements) | 12 cải tiến, mỗi file một cải tiến |
| [docs/experiments/DESIGN.md](docs/experiments/DESIGN.md) | Thiết kế thực nghiệm A B B A, tiêu chí chấp nhận, mối đe dọa tính hợp lệ |
| [benchmark/README.md](benchmark/README.md) | Cách chạy đo tải local và Kaggle |
| [benchmark/REPORT.md](benchmark/REPORT.md) | Báo cáo nghiệm thu hiệu năng |
| [docs/results/comparison.md](docs/results/comparison.md) | Bảng so sánh local do `compare.py` sinh |
| [benchmark/kaggle/results/comparison.md](benchmark/kaggle/results/comparison.md) | Bảng so sánh Kaggle do `compare_kaggle.py` sinh |
| [heartlink/openapi.yaml](heartlink/openapi.yaml), [docs/api-preview.html](docs/api-preview.html) | Đặc tả API và trang xem |
| [docs/phase1/README.md](docs/phase1/README.md) | README Phase 1 |
| [heartlink/docs/chat.md](heartlink/docs/chat.md) | Chat theo match: gửi, đọc, `after`, sự kiện `message.created` (cập nhật cho Phase 2) |
| [heartlink/docs/](heartlink/docs) | Tài liệu Phase 1: thiết kế database (v1.0, v1.1), đánh giá Phase 1 |
