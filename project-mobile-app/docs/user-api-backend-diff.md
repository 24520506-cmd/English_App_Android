# Đối chiếu API User: Backend và Android

**Ngày rà soát:** 2026-11-07
**Nguồn đối chiếu:** OpenAPI đang chạy tại `https://doangay.duckdns.org/v3/api-docs` và thông tin base URL từ backend owner.
**Phạm vi:** Các endpoint User API trong contract và phần Android Retrofit đang khai báo/gọi.
**Giới hạn xác minh:** Workspace không có source backend. OpenAPI truy cập được qua HTTPS; trạng thái Gmail/eSMS/Google credentials trên VPS chưa được xác nhận. Chưa xác minh runtime trên Android.

## 1. Kết luận

Android gọi ở mã nguồn các luồng đăng ký/đăng nhập/refresh, hồ sơ, sở thích, session, đổi mật khẩu, logout, activity signal, password reset, xác minh email và lesson/audio. Onboarding, Preferences trong Hồ sơ và Home tải topics từ `GET /topics`; response live hiện có 3 ID `emotions`, `feelings_emotions`, `personal_finance`. Các màn chọn band và Home tải danh sách từ `GET /bands`; response live hiện có 6 band ID từ `5_5_6_0` đến `8_0_PLUS`. Home tải lessons qua catalog cho từng topic learner đã chọn rồi gộp theo content ID. Base URL mặc định của cả debug và release hiện là `https://doangay.duckdns.org/api/v1/` (có thể override bằng Gradle property `apiBaseUrl`). Email verification có Retrofit, repository và UI; phone verification không có client API. Contact change mới được khai báo trong Retrofit, chưa có repository/UI. Google-link start chưa được khai báo trong Retrofit; callback là redirect backend.

Swagger `servers.url` hiện tự sinh `http://doangay.duckdns.org`; app dùng HTTPS theo base URL backend owner xác nhận. Cần cập nhật `servers.url` trên backend để nút “Try it out” cũng gửi qua HTTPS.

Xác minh điện thoại, contact change và Google link chưa nối UI. Backend provider credentials chưa được xác minh trên VPS; riêng nhắc push cần cấu hình FCM/device token.

## 2. Bảng đối chiếu endpoint

| ID | Endpoint | Backend theo tài liệu | Android khai báo | Android gọi từ luồng app | Khoảng trống / việc tiếp theo |
|---|---|---|---|---|---|
| API-U01 | `POST /users` | Đã triển khai | Có | Có — `RegisterActivity` tạo user | Đối chiếu payload, validation và response thực tế; đăng ký hiện gửi email/phone null. |
| API-U02 | `POST /auth/login` | Đã triển khai | Có | Có — `LoginActivity`, sau đăng ký và màn hình auth state | Kiểm tra response token, lỗi `INVALID_CREDENTIALS`, giới hạn đăng nhập và device label. |
| API-U03 | `POST /auth/refresh` | Đã triển khai | Có | Có — khôi phục session bằng refresh token | Kiểm tra token rotation, xử lý refresh không chắc kết quả và hành vi khi refresh/revoke đồng thời. |
| API-U04 | `GET /auth/session` | Đã triển khai | Có | Có — màn quản lý phiên | Hiện phiên hiện tại từ response. |
| API-U05 | `POST /auth/logout` | Đã triển khai | Có | Có — luồng logout trong `StateScreensActivity` | Kiểm tra revoke server thành công trước khi xóa token/cập nhật UI. |
| API-T01 | `GET /topics` | Public, trả danh sách theo `sort_order` | Có | Có — Onboarding, Preferences trong Hồ sơ và Home summary | Response live hiện có 3 topics; app hiển thị `label` và gửi `id` trong `topic_ids`. APK cũ có thể còn chứa danh sách trước đây. |
| API-T02 | `GET /bands` | Public, trả danh sách theo `sort_order` | Có | Có — Onboarding, Preferences trong Hồ sơ và Home summary | Response live hiện có 6 bands; app hiển thị `label` và gửi `id` trong `band`. |
| API-U06 | `GET /me` | Đã triển khai | Có | Có — Home và Profile | Home chỉ dùng tên hiển thị; khi lỗi API, giữ lời chào trung tính nên lỗi không hiện rõ. |
| API-U07 | `PATCH /me` | Đã triển khai | Có | Có — chỉnh tên hồ sơ trong `ProfileUiActivity` | Kiểm tra trường được phép sửa, null/empty và lỗi validation theo backend. |
| API-U08 | `POST /me/password-change` | Có theo checklist | Có | Có — Hồ sơ | Thành công xóa token cục bộ và đưa về đăng nhập. |
| API-U09 | `GET /me/sessions` | Có theo checklist | Có | Có — Hồ sơ → Quản lý phiên | Hiển thị session và thao tác thu hồi. |
| API-U10 | `DELETE /me/sessions/{session_id}` | Có theo checklist | Có | Có — từng dòng session | Thu hồi session hiện tại sẽ kết thúc task và về đăng nhập. |
| API-U11 | `POST /me/sessions/revoke-all` | Có theo checklist | Có | Có — xác nhận đăng xuất tất cả | Xóa token cục bộ sau khi BE xác nhận. |
| API-U12–U15 | Password reset | Có trong backend | Có trong Retrofit/repository | Có — `ForgotPasswordActivity` | Payload verify dùng `otp`; chưa xác minh delivery/provider trên thiết bị. |
| API-U16–U18 | Email/phone verification | Có trong backend | Email có; phone chưa có (ngoài phạm vi hiện tại) | Email có trong Profile; phone chưa nối | Verify dùng `code`; email/phone delivery runtime chưa được xác nhận. |
| API-U19–U20 | Contact change | Có trong backend | Có khai báo Retrofit, chưa có repository wrapper | Chưa gọi từ UI | Payload verify dùng `otp`; cần nối nếu đưa đổi email vào phạm vi. |
| API-U21–U22 | Google link/callback | Có trong backend | Start chưa khai báo; callback do backend nhận redirect | Ngoài phạm vi theo chỉ dẫn | Cần app deep link và provider setup khi được yêu cầu. |
| API-U23 | `POST /auth/activity` | Có theo checklist | Có | Có — tương tác foreground trong các màn learner | Throttle tối đa một request mỗi phút. |

### API bài học

| Endpoint | Android | Trạng thái |
|---|---|---|
| `GET /lessons?band={band_id}&topic={topic_id}` | Có | Home gửi band ID cùng từng topic ID đã chọn; gộp kết quả và khử trùng theo content ID. |
| `GET /lessons/{content_id}` | Có | Mở từ danh sách lesson trên Home. |
| `GET /lessons/{content_id}/audio` | Có | Tải WAV có auth vào cache rồi phát bằng MediaPlayer. |

`GET /topics` và `GET /bands` đều public, trả ID, label và thứ tự sắp xếp. Onboarding, Preferences trong Hồ sơ và Home lấy cả danh sách topics lẫn bands từ backend; `PUT /me/preferences` gửi band ID và topic IDs. Live backend hiện trả 6 bands, gồm `5_5_6_0`, `6_0_6_5`, `6_5_7_0`, `7_0_7_5`, `7_5_8_0`, `8_0_PLUS`. Product spec vẫn mô tả thêm `<5.5`; cần xử lý như khác biệt nội dung giữa spec và danh sách đang được backend cung cấp.

## 3. Chênh lệch ưu tiên

### P0 — Cần để xác nhận luồng chạy thật

1. Xác nhận runtime trên Android với domain public HTTPS.
2. So sánh response thật của đăng ký, đăng nhập, refresh, `/me`, preferences và lessons với model Android; OpenAPI hiện mô tả phần lớn response là object tổng quát.
3. Chạy đăng ký → đăng nhập → refresh/khôi phục → Home tải `/me` trên thiết bị/emulator.

### P1 — Đối chiếu sau khi có URL

1. Xác nhận response list lesson là JSON array và chi tiết trả JSON trực tiếp như client đang khai báo.
2. Kiểm tra audio response là WAV body; xác nhận codec WAV mà thiết bị Genymotion hỗ trợ.
3. Android lấy 6 lựa chọn live từ `GET /bands` và gửi `id` trong `PUT /me/preferences.band` cùng query lessons. Product spec còn có thêm `<5.5`, hiện không được endpoint cung cấp.

### P2 — Provider-dependent flows

1. Xác minh Gmail/eSMS/OAuth credentials đã cấu hình trên VPS chưa.
2. Sau khi provider credentials và callback URI sẵn sàng, nối UI cho recovery, xác minh liên hệ và Google link.

## 4. Các điểm cần đối chiếu trực tiếp với backend

- Contract đề xuất `Idempotency-Key` cho một số mutation, nhưng OpenAPI hiện không đánh dấu header này là bắt buộc; chưa bật retry tự động cho các mutation.
- Contract đề xuất refresh token rotate mỗi lần; client đang lưu refresh token mới sau response thành công. Cần kiểm tra server có đúng response shape `access_token`, `refresh_token`, `session`, `user`.
- Contract yêu cầu lỗi theo envelope `{ "error": { "code", "message", ... } }`; client parse cấu trúc này nhưng fallback sang `HTTP_<status>` nếu response backend khác định dạng.
- OpenAPI có schema OTP khác nhau theo luồng: email/phone verification dùng `code`; password recovery dùng `otp`; contact-change verification dùng `otp`. Client hiện khai báo đúng các field này.
- Schema response của Swagger còn tổng quát, vì vậy cần response mẫu hoặc kiểm tra runtime trước khi kết luận toàn bộ model Android khớp.

## 5. Tiêu chí hoàn tất đối chiếu P0

- Backend owner xác nhận phiên bản endpoint/schema đang chạy khớp contract hoặc cung cấp OpenAPI/collection chính thức.
- Đăng ký tạo đúng learner; login trả session/token hợp lệ; refresh xoay token; logout revoke session.
- `GET /me` trả đúng account của token hiện tại; Home hiển thị `profile.display_name` hoặc fallback `username`.
- Session bị hết hạn/thu hồi không đưa user vào Home; lỗi mạng được phân biệt với lỗi xác thực.
- Các request/response và kết quả thử nghiệm được ghi nhận (HTTP status, mã lỗi, kết quả mong đợi/thực tế), không lưu password/token thật vào tài liệu hoặc log.

## 6. Nhật ký bổ sung — 2026-12-04

Đối chiếu source Android với `~/server_english_app/server_english_app_stage` và bổ sung client API cho các route learner còn thiếu:

| Endpoint | Backend source | Android Retrofit/repository | UI / runtime |
|---|---|---|---|
| `GET /me/lessons/{content_id}/progress` | Có trong `LessonProgressController` | Có trong `LearningApi` và `AuthRepository.lessonStageProgress` | Chưa gọi từ UI. Backend contract ghi đây là API legacy; flow mới tiếp tục dùng attempts làm nguồn tiến độ chính. Runtime chưa chạy. |
| `PUT /me/lessons/{content_id}/progress/{stage_id}` | Có trong `LessonProgressController`; body `{ "completed": boolean }`; stage hợp lệ `stage_1`, `stage_2` | Có trong `LearningApi` và `AuthRepository.updateLessonStageProgress` | Chưa gọi từ UI để tránh ghi tiến độ song song với attempts. Runtime chưa chạy. |
| `PUT /me/review-reminders/devices` | Có trong `ReviewController`; body `{ "device_key": string, "push_token": string }` | Có trong `ReviewApi` và `AuthRepository.registerReviewReminderDevice` | Chưa gọi từ UI: app hiện không có Firebase/FCM dependency hoặc nguồn push token. Không gửi token giả. Runtime chưa chạy. |
| `DELETE /me/review-reminders/devices/{device_key}` | Có trong `ReviewController` | Có trong `ReviewApi` và `AuthRepository.removeReviewReminderDevice` | Chưa gọi từ UI; cần thiết bị đã đăng ký token. Runtime chưa chạy. |

`GET/PUT /me/review-reminders` đã có Retrofit, repository và luồng cài đặt trong `ReviewFlowActivity`. Điện thoại OTP, Google link và API admin được loại khỏi phạm vi theo chỉ dẫn. Bổ sung unit test contract tại `app/src/test/java/com/example/english_app/api/LearnerApiCoverageTest.java`; assistant không chạy test hoặc build theo yêu cầu. Lệnh để chạy sau:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Tình trạng: source route/payload đã đối chiếu với backend source; **chưa xác nhận runtime trên backend/thiết bị Android**. Muốn bật push reminder end-to-end cần cấu hình FCM và cấp push token thật trước.

### Curl kiểm tra backend live — 2026-12-04

Đã gọi HTTPS read-only tới domain production:

| Request | Kết quả | Ghi chú |
|---|---:|---|
| `GET /swagger-ui/index.html` | `200` | Swagger UI đang được phục vụ. |
| `GET /v3/api-docs` | `200` | OpenAPI 3.1 trả danh sách paths; có đủ 4 path stage progress và reminder device ở trên. |
| `GET /api/v1/topics` | `200` | Live hiện trả `feelings`, `financial`. |
| `GET /api/v1/bands` | `200` | Live trả 6 bands từ `5_5_6_0` tới `8_0_PLUS`. |
| `GET /api/v1/lessons` | `401` | Route yêu cầu bearer token trên backend live. |
| `GET /api/v1/me`, `/me/preferences`, `/me/review-reminders`, `/me/reviews`, `/me/progress`, `/auth/session` | `401` | Đúng hành vi bảo vệ khi không gửi bearer token. |
| `GET /api/v1/me/lessons/00000000-0000-4000-8000-000000000001/progress` | `401` | Endpoint stage progress tồn tại và yêu cầu bearer token; chưa kiểm tra response thành công có auth. |

OpenAPI live đang khai báo `servers.url` là `http://doangay.duckdns.org` trong khi các curl HTTPS trả lời thành công. Vì vậy Swagger UI có thể tạo request `Try it out` qua HTTP; nên sửa `servers.url` backend sang HTTPS. Chưa thử bất kỳ POST/PUT/PATCH/DELETE nào trên production vì không có tài khoản test và các lệnh đó có thể thay đổi dữ liệu. Những mã `401` chỉ xác nhận route đang được bảo vệ, không xác nhận response thành công hay payload của một luồng learner đã chạy end-to-end.

### So khớp toàn bộ route live với Android

Đã chuẩn hóa tên path variable và HTTP method giữa 86 operation trong `/v3/api-docs` với các Retrofit interface Android. Bổ sung `GET /lessons/{content_id}/audio-assets/{asset_id}` vào `HomeApi` và `AuthRepository.lessonAudioAsset`, dùng chung xử lý tải/cache WAV. Sau khi loại API admin, phone và Google theo phạm vi:

- Các learner operation hiện có trong OpenAPI đều có Retrofit declaration Android tương ứng.
- Android khai báo `POST /me/contact-changes/{changeId}/verify`, nhưng path này không xuất hiện trong OpenAPI live. Backend source checkout có controller mapping tương ứng; cần đồng bộ OpenAPI/deployment để Swagger hiển thị. Android hiện cũng chưa có repository/UI cho contact-change flow.
- Stage progress và reminder device đã có Retrofit + repository. Chúng chưa được gọi từ UI: stage progress là legacy; push device cần FCM token. Vì vậy declaration coverage đã đủ cho hai nhóm đó nhưng UI/runtime coverage chưa đủ.

Kết luận coverage: **đủ Retrofit declaration cho learner routes đang được Swagger live công bố**, sau khi thêm audio asset-specific. Chưa thể xác nhận luồng thành công có auth; contact-change verify còn lệch giữa OpenAPI live và backend source, và một số routes chưa nối repository/UI như ghi trên.
