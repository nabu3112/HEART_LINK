# Nhóm Chống lạm dụng và Bảo mật (`R6`, `A5`, `A2`)

## 1. R6 — Kiểm soát lưu lượng và chống lạm dụng (`Throttling` + `Circuit Breaker` + `Fallback`)

### 1.1. Vấn đề và nguyên nhân ở Phase 1

Ở Phase 1, hệ thống **chưa triển khai cơ chế giới hạn tần suất yêu cầu (`Throttling`)**. \
Xác thực JWT chỉ xác định danh tính người gọi chứ không giới hạn tần suất truy cập: các tác nhân tự động (bot) hoặc hành vi tấn công vét cạn mật khẩu có thể gửi hàng trăm đến hàng nghìn yêu cầu mỗi giây, chiếm dụng CPU, luồng xử lý ứng dụng và kết nối cơ sở dữ liệu PostgreSQL, làm suy giảm thời gian phản hồi đối với người dùng hợp lệ.



### 1.2. Giải pháp cải tiến ở Phase 2

Heartlink Phase 2 triển khai **kiểm soát lưu lượng 3 lớp** phối hợp từ tầng biên đến tầng ứng dụng:

#### Lớp 1: Giới hạn lưu lượng tầng biên tại `nginx`

* Thiết lập ngưỡng **`200r/s burst=400 nodelay`** theo địa chỉ IP tại `heartlink/nginx/default.conf:2, 13–14` (`limit_req_status 429`) nhằm loại bỏ sớm lưu lượng đột biến trước khi chuyển tiếp tới tầng ứng dụng Spring Boot.

#### Lớp 2: Thuật toán Token Bucket nguyên tử trên Redis

* **Vị trí trong chuỗi bộ lọc:** `JwtAuthFilter` (`@Order(10)`) → `RateLimitFilter` (`@Order(20)`) → `SwipeBulkheadFilter` (`@Order(30)`). Đặt `RateLimitFilter` ở vị trí trung gian để trích xuất được `userId` sau xác thực và từ chối sớm bằng **`429 RATE_LIMITED`** trước khi yêu cầu chiếm dụng giới hạn đồng thời trong Bulkhead.
* **Cơ chế vận hành:** Mỗi khóa định danh được cấp sức chứa tối đa `burst` và tự nạp lại `refill` lượt mỗi giây thông qua script Lua nguyên tử `ratelimit/token_bucket.lua` sử dụng đồng hồ Redis. Khi hết lượt, máy chủ trả về mã `429` kèm tiêu đề `Retry-After`.

| Nhóm API | Khóa định danh | Hạn mức đột biến (`burst`) | Tốc độ bổ sung (`req/s`) | Hành vi thực tế khi vận hành |
| ----- | ----- | ----- | ----- | ----- |
| **`swipe`** | `userId` | `30` | `5` | Thao tác thông thường (~1–2 yêu cầu/giây) không bị gián đoạn; bot gửi liên tục bị từ chối `429` từ yêu cầu thứ 31 |
| **`chat`** | `userId` | `20` | `2` | Đáp ứng nhịp nhắn tin tự nhiên; ngăn chặn hành vi gửi tin nhắn hàng loạt |
| **`auth`** | Địa chỉ **IP** | `10` | `0,2` | Chưa có `userId` trước khi đăng nhập; sau 10 lần thử chỉ phục hồi 1 lượt mỗi 5 giây để chống vét cạn mật khẩu |
| **`sse`** | `userId` | `5` | `0,1` | Giới hạn tần suất khởi tạo lại kết nối dài hạn, tránh cạn kiệt tài nguyên máy chủ |

```java
// RateLimitFilter.java:64–77 (rút gọn) — Định danh theo userId (hoặc IP cho auth) và từ chối bằng 429 khi hết lượt.
String key = target.perUser() && request.getAttribute(CurrentUser.ID) != null
        ? "u:" + request.getAttribute(CurrentUser.ID) + ":" + target.bucket()
        : "ip:" + clientAddress(request) + ":" + target.bucket();
RateLimiter.Decision decision = limiter.tryAcquire(key, target.policy());
if (!decision.allowed()) {
    ErrorResponses.write(response, 429, "RATE_LIMITED", "Too many requests, slow down",
            String.valueOf(Math.max(1, decision.retryAfterSeconds())));
    return;
}
```

#### Lớp 3: Cơ chế chịu lỗi khi Redis gặp sự cố (`Resilience4j Circuit Breaker` + `LocalTokenBucketLimiter`)

`RateLimitConfig.java:20–29` bao bọc `RedisTokenBucketLimiter` bằng **Resilience4j Circuit Breaker** (cửa sổ trượt `10`, tối thiểu `5` lần gọi, ngưỡng lỗi `50%`, mở mạch `10s`, thăm dò `3` yêu cầu trong trạng thái `Half-Open`):

| Trạng thái | Điều kiện chuyển trạng thái | Cách hệ thống xử lý yêu cầu |
| ----- | ----- | ----- |
| **`Closed` (Đóng)** | Chuyển sang `Open` khi có ≥ `5` lần gọi (trong 10 lần gần nhất) đạt tỷ lệ lỗi ≥ `50%` | Kiểm tra hạn mức bình thường qua Redis |
| **`Open` (Mở — `10s`)** | Duy trì trong `10s`, sau đó chuyển sang `Half-Open` | Ngắt gọi Redis tức thời (tránh chờ timeout `500 ms`/yêu cầu), chuyển sang **`LocalTokenBucketLimiter`** trên bộ nhớ của từng JVM |
| **`Half-Open` (Nửa mở)** | Thử nghiệm `3` yêu cầu tới Redis: lỗi < `50%` → `Closed`; ngược lại → `Open` thêm `10s` | Chỉ gửi `3` yêu cầu thăm dò tới Redis; các yêu cầu còn lại sử dụng bộ đếm cục bộ |

```java
// ResilientRateLimiter.java:22–28 — Khi Redis phát sinh lỗi hoặc breaker mở, hệ thống chuyển sang bộ đếm cục bộ.
public Decision tryAcquire(String key, Policy policy) {
    try {
        return breaker.executeSupplier(() -> primary.tryAcquire(key, policy));
    } catch (RuntimeException e) {
        return fallback.tryAcquire(key, policy);
    }
}
```

### 1.3. Kết quả thực nghiệm, biểu đồ và đánh đổi

**Kết quả kiểm thử tải trên Kaggle:**

| Chỉ số (`16` bot) | Kaggle (`Phase 1 → Phase 2`) | Đánh giá |
| ----- | ----- | ----- |
| Tỷ lệ bot bị từ chối (`429`) | `0% → 99,6–99,7%` | Đạt ngưỡng (≥ `95%`) |
| Tỷ lệ người dùng hợp lệ bị từ chối nhầm | `0% → 0%` | Đạt ngưỡng (≤ `1%`) |
| **RPS người dùng hợp lệ khi có bot** | `912 → 1.214` (**`×1,33`**) | Bảo toàn thông lượng phục vụ |
| **Mức tăng độ trễ `p95` của người dùng hợp lệ** *(có bot / chạy đơn)* | `2,05× → 1,36×` | Giảm đáng kể tác động suy giảm từ bot |

![R6 — Thông lượng người dùng thường và tỷ lệ request bot bị chặn](charts/r6_bot.png)

* **Kiểm chứng hành vi:** `RateLimitTests` thực thi độc lập không cần hạ tầng ngoài (kiểm tra token bucket và chuyển mạch fallback khi Redis lỗi); `RedisRateLimitTests` xác nhận đồng bộ hạn mức giữa 2 instance qua Redis (`HEARTLINK_REDIS_TESTS=true`).
* **Đánh đổi và giới hạn:**
  * Mặc định `app.redis.enabled=false` (dùng bộ đếm cục bộ); khi bật Redis để đồng bộ giữa nhiều instance (`app.redis.enabled=true`), mỗi yêu cầu kiểm tra hạn mức phát sinh thêm 1 lượt giao tiếp mạng ngắn tới Redis. Ở cấu hình mặc định chạy đơn không có bot trên Kaggle, thông lượng đạt `1.692 → 1.964` RPS (`×1,16`).
  * Khi mạch Redis chuyển sang trạng thái mở, `LocalTokenBucketLimiter` duy trì bộ đếm độc lập trên từng JVM nên ở cấu hình **2 instance**, hạn mức tối đa trên mỗi tác nhân tạm thời tăng gấp đôi — đây là đánh đổi có chủ đích nhằm bảo toàn **tính sẵn sàng (Availability)**. Cơ chế chuyển mạch dự phòng mới được kiểm chứng bằng kiểm thử hành vi (`RateLimitTests`), chưa thực hiện đo tải riêng.

---

## 2. A5 — Kiểm tra quyền truy cập trước khi khóa bản ghi `matches`

### 2.1. Vấn đề và nguyên nhân ở Phase 1

Khi hai người dùng A và B xác nhận ghép đôi, hệ thống tạo một bản ghi trong bảng `matches` (`status = ACTIVE`). Để ngăn ngừa tranh chấp đồng thời *check-then-act* giữa thao tác **gửi tin nhắn** và **hủy ghép đôi (`CANCELLED`)**, phương thức `ChatService.send` cần khóa mức dòng trên bản ghi `matches` bằng `SELECT ... FOR UPDATE`.

Tuy nhiên, **Phase 1 gọi `findByIdForMessage(matchId)` (`FOR UPDATE`) trước khi thực hiện `requireParticipant`**:

```java
// Phase 1  — chat/ChatService.java: yêu cầu khóa FOR UPDATE trước khi xác thực quyền thành viên.
var match = matches.findByIdForMessage(matchId).orElseThrow(this::notFound);
requireParticipant(match, userId);
```

Do `matchId` là số nguyên tự tăng có thể suy đoán, người dùng ngoài cuộc C (sở hữu JWT hợp lệ) khi gửi yêu cầu liên tục tới `POST /api/v1/matches/{matchId}/messages` vẫn khiến PostgreSQL cấp phát hoặc xếp hàng khóa dòng `matches` trước khi tầng ứng dụng trả về mã `403`, gây chậm trễ cho các tin nhắn hợp lệ của A và B.

### 2.2. Giải pháp cải tiến ở Phase 2

Áp dụng nguyên tắc **kiểm tra quyền sớm** tại `ChatService.java:38–40` bằng cách tách thao tác đọc không khóa trước bước xin khóa:

```java
// Phase 2 — chat/ChatService.java:38–40: đọc thường kiểm tra quyền trước, chỉ thành viên hợp lệ mới khóa dòng.
requireParticipant(matches.findById(matchId).orElseThrow(this::notFound), userId);
var match = matches.findByIdForMessage(matchId).orElseThrow(this::notFound);
```

1. **Bước 1:** Thực hiện truy vấn `findById(matchId)` (đọc thường theo cơ chế MVCC, không khóa dòng) và `requireParticipant(...)` để xác minh `userId` thuộc cặp `{A, B}` với `status == ACTIVE`; người ngoài cuộc bị từ chối ngay với mã **`403 Forbidden`** (và nếu match đã hủy trả về `404 Not Found`).
2. **Bước 2:** Chỉ các yêu cầu từ thành viên hợp lệ mới tiếp tục gọi `findByIdForMessage(matchId)` (`FOR UPDATE`) nhằm tuần tự hóa với thao tác hủy ghép đôi (`CANCELLED`).

### 2.3. Đối chiếu cơ chế, kiểm chứng và đánh đổi

| Đối tượng gọi `POST /api/v1/matches/{matchId}/messages` | Diễn biến ở Phase 1 | Diễn biến ở Phase 2 |
| ----- | ----- | ----- |
| **Người dùng ngoài cuộc (C)** | Giữ hoặc xếp hàng chờ khóa `FOR UPDATE` trên dòng `match`, sau đó mới nhận mã `403` | Bị từ chối ngay tại Bước 1 bằng truy vấn đọc không khóa, trả về **`403`** trong `< 1 giây` |
| **Thành viên hợp lệ (A, B)** | Bị trì hoãn theo hàng đợi khóa khi C gửi yêu cầu liên tục | Vượt qua Bước 1 và vào Bước 2 (`FOR UPDATE`), bảo toàn tính đúng khi hủy ghép đôi |

* **Kiểm chứng hành vi:** `ChatLockTests` mô phỏng một giao dịch đang giữ khóa `FOR UPDATE` trên bản ghi `matches`; người dùng ngoài cuộc gọi `send` vẫn bị từ chối (`ApiException` `403`) trong `< 1 giây` thay vì bị treo chờ khóa.
* **Đánh đổi:** Mỗi tin nhắn hợp lệ phát sinh thêm một truy vấn đọc nhẹ theo khóa chính `findById` trước khi khóa dòng; chi phí này không đáng kể so với rủi ro nghẽn khóa do truy cập trái phép.

---

## 3. A2 — Kiểm soát độ dài mật khẩu theo byte UTF-8

### 3.1. Vấn đề và nguyên nhân ở Phase 1

Spring Security sử dụng thuật toán băm **BCrypt**, vốn áp dụng **giới hạn cứng 72 byte đầu vào theo mã hóa UTF-8** (ký tự ASCII chiếm `1` byte, `é` chiếm `2` byte, `ế`/`ộ` chiếm `3` byte, emoji chiếm `4` byte).

Ở Phase 1, `RegisterRequest` sử dụng `@Size(max = 72)` đếm theo **số lượng ký tự UTF-16 (`String.length()`)**, còn `LoginRequest` không có ràng buộc giới hạn độ dài tối đa:

```java
// Phase 1  — RegisterRequest.java:9 & LoginRequest.java:7
@NotBlank @Size(min = 6, max = 72) String password   // 37 ký tự 'é' vượt quá 72 byte nhưng vẫn hợp lệ với @Size(max = 72).
@NotBlank String password                             // Yêu cầu đăng nhập chưa kiểm tra giới hạn độ dài.
```

Một mật khẩu gồm `37` ký tự `é` có độ dài `37 ≤ 72` nên vượt qua lớp kiểm tra đầu vào tại Controller, nhưng mang kích thước **`74` byte UTF-8**, khiến BCrypt tại `AuthService` phát sinh ngoại lệ và trả về **HTTP `500 Internal Server Error`** thay vì lỗi đầu vào `400`.

### 3.2. Giải pháp cải tiến ở Phase 2

Thay thế bằng ràng buộc kiểm tra tùy biến **`@MaxUtf8Bytes(72)`** nhằm đo chính xác số byte sau mã hóa UTF-8 ngay tại biên API cho cả `RegisterRequest.java:10` và `LoginRequest.java:8`:

```java
// MaxUtf8BytesValidator.java:18–19
public boolean isValid(CharSequence value, ConstraintValidatorContext context) {
    return value == null || value.toString().getBytes(StandardCharsets.UTF_8).length <= max;
}
```

Mọi mật khẩu có độ dài vượt quá `72` byte bị `MethodArgumentNotValidException` từ chối ngay tại Controller và trả về **`400 Bad Request` (`VALIDATION_ERROR`)**.

### 3.3. Kết quả kiểm chứng (`PasswordBytesTests`)

* **Kết quả kiểm thử hành vi (`PasswordBytesTests.java`, thực thi độc lập không cần DB/Docker):**

| Đầu vào mật khẩu | Kích thước UTF-8 (byte) | Kết quả Phase 1 | Kết quả Phase 2 |
| ----- | ---: | ----- | ----- |
| `72` ký tự ASCII (`a` × 72) | `72` | Chấp nhận | **Chấp nhận** (đăng ký & đăng nhập) |
| `36` ký tự `é` (`é` × 36) | `72` | Chấp nhận | **Chấp nhận** |
| `37` ký tự `é` (`é` × 37) | `74` | Vượt qua DTO → **HTTP `500`** | **Từ chối (`400 Bad Request`) tại Controller** |
| `73` ký tự ASCII (`a` × 73) | `73` | Từ chối (`400`) | **Từ chối (`400 Bad Request`)** |
| Đăng nhập với `74` byte (`é` × 37) | `74` | Phát sinh **HTTP `500`** tại BCrypt | **Từ chối (`400 Bad Request`)** |
