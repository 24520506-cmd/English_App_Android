# Checklist kiểm thử 61 API người học

Cập nhật ngày 07/12/2026. Phạm vi gồm đúng danh sách endpoint người học đã thống nhất. **Pass** nghĩa là hành vi chính đã được xác nhận ít nhất một lần. **Một phần** nghĩa là đã gọi API nhưng còn ca chính, điều kiện hoặc môi trường chưa xác nhận. **Chưa pass** nghĩa là ca mong đợi chưa thành công. Kết quả lấy từ các lượt QA trên live, Genymotion và PostgreSQL local như ghi ở từng dòng.

Tổng cộng **50 Pass, 9 Một phần, 2 Chưa pass**. Bảng này tổng hợp nhiều lượt kiểm thử.

## Đối chiếu phạm vi với đặc tả ngày 09/12/2026

- Checklist đủ 61 API trong phạm vi người học đã thống nhất. Admin nằm ở web admin riêng và Phone OTP đã bỏ.
- Mã backend hiện dùng Google OAuth có `change_id` để hoàn tất đổi Gmail. Hướng đã chọn cho bản tiếp theo là dùng OTP Gmail với mục đích riêng `contact_change`. Hai route gửi lại và xác minh của hướng này chưa có trên live, nên chưa tính vào tổng 61 endpoint. Xem [hợp đồng User API](user-api-contract.md#64-gmail-verification-and-change).
- Đặc tả đã cập nhật LES-R12 và PRG-R07 theo live. Nộp bài nghe của lesson khi trả lời đủ, và bảng xếp hạng dùng tên đăng ký trừ khi admin ẩn tên.

## Auth và tài khoản (24)

| API | Trạng thái | Bằng chứng / phần còn thiếu |
|---|---|---|
| `POST /users` | Pass | Live trả `201`, trùng tên trả `400`. Đăng ký và onboarding đã chạy trên Android. |
| `POST /auth/login` | Pass | Đăng nhập live và Android được. Sai thông tin trả `401`. |
| `POST /auth/refresh` | Pass | Token mới đọc được hồ sơ. Phiên đã thu hồi không refresh được. |
| `POST /auth/logout` | Pass | Trả `204`, token cũ bị từ chối, Android về Đăng nhập. |
| `POST /auth/activity` | Pass | Tài khoản QA hợp lệ nhận `204`. |
| `GET /auth/session` | Pass | Trả user và phiên hiện tại. |
| `POST /auth/password-reset/challenges` | Pass | Gửi yêu cầu Gmail qua Android và nhận OTP. |
| `POST /auth/password-reset/challenges/{challengeId}/resend` | Một phần | ID ngẫu nhiên trả `202` chung. Chưa xác nhận gửi lại cho challenge hợp lệ trên live. |
| `POST /auth/password-reset/challenges/{challengeId}/verify` | Pass | Người dùng nhập OTP trên máy ảo và app chuyển đến màn đặt mật khẩu. |
| `POST /auth/password-reset/complete` | Pass | Đặt lại mật khẩu và đăng nhập lại trên Android thành công. |
| `GET /me` | Pass | Trả đúng hồ sơ QA, thiếu session trả `401`. |
| `PATCH /me` | Pass | Lưu tên mới và đọc lại đúng trên API lẫn Android. |
| `GET /me/preferences` | Pass | Đọc lại band và chủ đề đã lưu. |
| `PUT /me/preferences` | Pass | Lưu hợp lệ. Chủ đề sai trả `400` và dữ liệu cũ vẫn còn. |
| `POST /me/contact-changes` | Một phần | Body rỗng trả `400`. Chưa xác nhận luồng đổi liên hệ hợp lệ trên live. |
| `POST /me/password-change` | Pass | Sai mật khẩu hiện tại bị từ chối. Đổi hợp lệ vô hiệu hóa phiên cũ và đăng nhập được bằng mật khẩu mới. |
| `GET /me/sessions` | Pass | API trả danh sách. Android hiện đúng phiên hiện tại. |
| `DELETE /me/sessions/{sessionId}` | Pass | Phiên bị chọn mất quyền, phiên còn lại vẫn dùng được. |
| `POST /me/sessions/revoke-all` | Pass | Access token và refresh token của hai phiên QA bị thu hồi. |
| `POST /me/email-verifications` | Pass | Khởi tạo xác minh Gmail trên Android. |
| `POST /me/email-verifications/{challengeId}/resend` | Một phần | ID ngẫu nhiên trả `403`. Chưa xác nhận gửi lại thành công. |
| `POST /me/email-verifications/{challengeId}/verify` | Pass | Người dùng nhập OTP trên máy ảo, Hồ sơ chuyển sang Đã xác minh. |
| `POST /me/google-link/start` | Chưa pass | Live trả `503 GOOGLE_NOT_CONFIGURED`. |
| `GET /auth/google-link/callback` | Một phần | Thiếu tham số trả `302`. Chưa xác nhận callback của luồng Google hợp lệ. |

## Bands, topics và bài học (16)

| API | Trạng thái | Bằng chứng / phần còn thiếu |
|---|---|---|
| `GET /bands` | Pass | Live trả 6 band, Android tải danh sách. |
| `GET /topics` | Pass | Live trả 2 chủ đề, Android tải danh sách. |
| `GET /lessons` | Pass | Live trả danh mục, đợt QA ghi nhận 12 bài. |
| `GET /lessons/{contentId}` | Pass | Mở được bài QA. ID ngẫu nhiên trả `404`. |
| `GET /lessons/{contentId}/audio` | Pass | Tải WAV hợp lệ. |
| `GET /lessons/{contentId}/audio-assets/{assetId}` | Pass | Tải WAV hợp lệ theo asset ID. |
| `GET /me/catalog` | Pass | Trả danh mục người học và bài dùng trong ca QA. |
| `GET /me/lessons/{contentId}/attempts/{attemptId}` | Pass | Đọc lại tiến độ và bản nháp. |
| `POST /me/lessons/{contentId}/attempts` | Pass | Tạo hoặc tiếp tục đúng lượt đang làm. |
| `PUT /me/lessons/{contentId}/attempts/{attemptId}/vocabulary/{itemId}` | Pass | Hoàn thành 8/8 từ trên Android và API. |
| `PUT /me/lessons/{contentId}/attempts/{attemptId}/listening/drafts/{questionId}` | Pass | Ghi đè nháp, đọc lại thấy đáp án mới. |
| `PUT /me/lessons/{contentId}/attempts/{attemptId}/writing/drafts/{promptId}` | Pass | Đọc lại đúng câu đã lưu. Android khôi phục nháp khi mở lại. |
| `POST /me/lessons/{contentId}/attempts/{attemptId}/listening/audio-completions` | Pass | Bị chặn trước khi xong từ vựng. Payload thời lượng WAV hợp lệ lưu `audio_completed=true`. |
| `POST /me/lessons/{contentId}/attempts/{attemptId}/listening/submissions` | Pass | Thiếu câu trả `400`, đủ câu khi chưa nghe hết trả `200`. Replay cùng nội dung trả kết quả cũ, thay nội dung với cùng khóa trả `409`. |
| `POST /me/lessons/{contentId}/attempts/{attemptId}/writing/submissions` | Pass | Nộp đủ 3 câu thành công. Nộp lại bằng khóa mới trả `409`. |
| `GET /me/learning/history` | Pass | Bài vừa nộp xuất hiện với trạng thái hoàn thành. |

## Writing feedback và tiến độ bài học (5)

| API | Trạng thái | Bằng chứng / phần còn thiếu |
|---|---|---|
| `GET /me/learning/attempts/{attemptId}/writing-feedback` | Một phần | Đọc được đủ câu gốc. Từng có lượt Android nhận đủ nhận xét, nhưng lượt live gần nhất có kiểm tra AI gặp `invalid_schema`. Chưa đo lại sau lần rebuild mở ôn. |
| `POST /me/learning/attempts/{attemptId}/writing-feedback/{jobId}/retry` | Một phần | Android gửi được yêu cầu thử lại. Chưa xác nhận job retry trả nhận xét thành công. |
| `POST /me/learning/attempts/{attemptId}/writing-feedback/corrections` | Pass | Gửi bản sửa qua Android, lưu và đọc lại bản gốc cùng bản sửa. Chưa chạy ca gửi bản sửa lần hai trực tiếp. |
| `GET /me/lessons/{contentId}/progress` | Pass | Đọc cờ tương thích trong trường `stages`. |
| `PUT /me/lessons/{contentId}/progress/{stageId}` | Pass | Bật, tắt và đọc lại đúng. Stage sai trả `400`. |

## Tiến độ, xếp hạng và ôn tập (16)

| API | Trạng thái | Bằng chứng / phần còn thiếu |
|---|---|---|
| `GET /me/progress` | Pass | Tài khoản mới hoàn thành một bài và thống kê báo đúng một bài. |
| `GET /me/ranking` | Một phần | Cả ba kỳ trả đúng tên đăng ký trên live. Android hiển thị đúng. Ca `size=1` vẫn trả hai dòng. |
| `GET /me/public-name` | Pass | Đọc được hồ sơ và ID công khai. |
| `PUT /me/public-name` | Chưa pass | Hai tên thử trả `403` body rỗng. Android đã bỏ nút đổi tên riêng khi chuyển sang dùng tên đăng ký. |
| `POST /me/public-name/reports` | Pass | Báo cáo hợp lệ tạo một lần. Gửi trùng trả cùng ID với `created=false`. Lý do sai trả `400`. |
| `GET /me/reviews` | Pass | Live tạo đủ mốc D+1, D+3, D+7. |
| `POST /me/reviews/{sourceAttemptId}` | Pass | Sau rebuild, mở live trả `200`. Gọi lại trả cùng ID. Ca đúng hạn pass local. |
| `GET /me/reviews/attempts/{reviewAttemptId}` | Pass | Live đọc được lượt ôn và nháp đã lưu. |
| `GET /me/reviews/attempts/{reviewAttemptId}/audio` | Pass | Live tải WAV hợp lệ. |
| `PUT /me/reviews/attempts/{reviewAttemptId}/drafts/{kind}/{itemId}` | Pass | Live lưu nháp nghe và đọc lại đúng. Chưa chạy riêng hai loại nháp còn lại. |
| `POST /me/reviews/attempts/{reviewAttemptId}/submissions` | Pass | Live nộp trước hạn trả `completed=true`, 0 điểm, không hoàn thành mốc. PostgreSQL QA đúng hạn hoàn thành mốc và cộng 2 điểm. Chưa chạy đúng hạn trên Android nối live. |
| `GET /me/review-history` | Pass | Live ghi nhận một lượt sau khi nộp. |
| `GET /me/review-reminders` | Pass | Đọc đúng thiết lập và danh sách thiết bị. |
| `PUT /me/review-reminders` | Pass | Bật/tắt qua API và đọc lại đúng. Nút lưu ở màn Hồ sơ chưa được kiểm tra lại. |
| `PUT /me/review-reminders/devices` | Một phần | Thiếu token trả `400`. Chưa xác nhận đăng ký/cập nhật với token FCM thật. |
| `DELETE /me/review-reminders/devices/{deviceKey}` | Một phần | Xóa khóa chưa tồn tại trả `200`. Chưa xác nhận xóa thiết bị đã đăng ký thật. |

## Log đối chiếu

- [Ca kiểm thử luồng học và log HTTP](learning-test-run-2026-12-07.md)
- [Kiểm thử hồi quy Android và API](learner-api-regression-2026-12-07.md)
- Lượt ôn live đã nộp sau rebuild: `9d7b3d04-84a9-4071-b844-2b05d3f8f151`. Lượt học nguồn: `2aedf2d1-2489-41fb-80f9-d09ef1ebf96a`.
