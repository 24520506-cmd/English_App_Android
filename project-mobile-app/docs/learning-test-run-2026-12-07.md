# Kiểm thử luồng học ngày 07/12/2026

APK debug từ workspace, Genymotion Android 15, backend `https://doangay.duckdns.org/api/v1/`. Dùng các tài khoản QA riêng và bài **Building Better Money Habits**. Các ID ca dưới đây bám theo [kịch bản API](api-test-scenarios.md). Dấu `{attempt}` trong bảng là tiền tố `/me/lessons/{contentId}/attempts/{attemptId}`.

## Kiểm thử trực tiếp trên Android

| Ca | Kết quả |
|---|---|
| UI-01 | Pass. Mở bài chưa học, xem đủ 8 từ và chuyển sang Nghe. |
| UI-02 | Pass. Quay lại rồi tiếp tục bước Nghe, đáp án vừa chọn còn. Audio chạy đến `00:06 / 02:41`, tạm dừng, trả lời đủ 7 câu và nộp thành công. Màn kết quả hiển thị điểm và giải thích. |
| UI-03 | Pass. Thoát màn Viết sau khi nhập câu đầu, mở lại thấy nháp. Nộp đủ 3 câu, vào màn Hoàn thành và nhận 32 điểm. Nhãn đã đúng **Câu viết đã nộp · 3** và **Từ vựng đã học · 8**. |
| UI-04 | Pass hiển thị bài gốc. Mở Nhận xét từ Hoàn thành và từ Lịch sử đều thấy đủ 3 câu. Giữ màn Nhận xét mở 40 giây, vẫn chưa có nhận xét AI. |
| UI-05 | Màn Ôn tập hiện chưa có mốc đến hạn. Đối chiếu lịch tạo thành công ở ca REV-01 qua API. |

Lượt Android `fb90c8a0-65b5-4573-a1e2-f66df9bcc9b9`. [Log Android và HTTP](learning-test-run-2026-12-07.log).

## API đã kiểm tra

Đã gọi 21 thao tác học theo cặp HTTP method/path, trong đó có 12/14 thao tác của `LearningApi`. Hai thao tác còn thiếu trong interface này là thử lại nhận xét và nộp bản sửa. Không tính đăng ký, đăng nhập và đăng xuất dùng để chuẩn bị dữ liệu test.

| Ca | API | Thao tác và kết quả thực tế |
|---|---|---|
| CAT-01 | `GET /lessons`, `GET /me/catalog` | Pass. Danh mục có 12 bài, bài QA xuất hiện ở cả hai API. |
| CAT-02 | `GET /lessons/{contentId}` | Pass. Bài có 7 câu nghe. ID ngẫu nhiên trả `404 LESSON_NOT_FOUND`. |
| CAT-03 | `GET /lessons/{contentId}/audio`, `GET /lessons/{contentId}/audio-assets/{assetId}` | Pass. Cả hai trả `200` và dữ liệu có chữ ký WAV. |
| PRG-01 | `GET /me/lessons/{contentId}/progress`, `PUT /me/lessons/{contentId}/progress/{stageId}` | Pass khi đọc theo schema `stages`. Bật hai stage, tắt stage 1, đọc lại đúng. Stage sai trả `400`. Lần đo đầu đọc nhầm trường cấp ngoài. |
| LES-01 | `POST /me/lessons/{contentId}/attempts`, `GET {attempt}` | Pass. Mở hai lần nhận cùng ID, đọc được lượt đó. |
| LES-02 | `PUT {attempt}/vocabulary/{itemId}` | Pass. Đánh dấu đủ 8 từ, đọc lại thấy đã xem 8. |
| LES-03 | `PUT {attempt}/listening/drafts/{questionId}` | Pass. Ghi đè bản nháp, snapshot trả giá trị mới. |
| LES-04 | `POST {attempt}/listening/audio-completions` | Pass. Trước khi xong từ vựng trả `400`. Sau từ vựng, payload dùng thời lượng đo từ WAV trả `200` và lưu `audio_completed=true`. |
| LES-05 | `POST {attempt}/listening/submissions` | Pass. Thiếu câu trả `400`. Đủ câu trả `200` khi audio chưa hoàn thành. Cùng khóa và payload trả kết quả cũ, cùng khóa và payload đổi trả `409 IDEMPOTENCY_KEY_REUSED`. |
| LES-06 | `PUT {attempt}/writing/drafts/{promptId}` | Pass. Snapshot trả đúng câu đã lưu. |
| LES-07 | `POST {attempt}/writing/submissions` | Pass. Thiếu câu trả `400`. Đủ 3 câu trả `200`, `completed=true`, cộng 32 điểm. |
| LES-08 | `POST {attempt}/writing/submissions`, `GET /me/learning/history` | Pass. Nộp viết lần nữa bằng khóa mới trả `409 SUBMISSION_ALREADY_COMPLETED`. Lịch sử có lượt vừa hoàn thành. |
| LES-08b / AI-40 | `GET /me/learning/attempts/{attemptId}/writing-feedback` | HTTP `200`, đủ 3 câu trong `writing_versions`. Sau 40 giây, job vẫn `processing`, có mã job, `feedback=null` và chưa có mã lỗi. Chưa xác nhận AI trả nhận xét thành công. |
| PRG-02 | `GET /me/progress` | Pass. Tài khoản QA có đúng một bài hoàn thành. |
| REV-01 | `GET /me/reviews`, `POST /me/reviews/{sourceAttemptId}` | Tạo đủ D+1, D+3, D+7. Mở trước hạn trả `403` body rỗng. Ca mở đúng hạn vẫn chưa được chạy. |
| REV-05 | `GET /me/review-history` | Pass cho tài khoản mới. Trả `200` và danh sách rỗng. |

Lượt API `8dc771e4-fcd5-4be8-92b3-ebe4f9954277`. Request đọc nhận xét sau 40 giây `req_308d0712fb6a437ea9c93408b2531b99`. Request mở ôn trước hạn `req_8f560f2f79084f27a691e36026776404`.

## Phạm vi còn thiếu

- Chưa chạy retry nhận xét trong lượt bổ sung, gửi bản sửa lần hai trực tiếp qua API, mở lượt ôn đúng hạn, snapshot/audio/nháp/nộp ôn, thông báo và push.
- Các ca trên xác minh từng hành vi được ghi trong bảng. Chưa bao phủ mọi biến thể validation, phân trang hoặc mọi bài/band.

## Kiểm tra bổ sung trên cùng lượt Android

| Ca | API được app sử dụng | Kết quả |
|---|---|---|
| UI-06 | `GET /me/learning/attempts/{attemptId}/writing-feedback` | Pass. Khi mở lại sau mốc 40 giây, cả 3 câu gốc đã có nhận xét ngữ pháp, cách dùng từ và độ tự nhiên. Chưa đo được thời điểm chính xác kết quả xuất hiện. |
| UI-07 / LES-09 | `POST /me/learning/attempts/{attemptId}/writing-feedback/corrections` | Pass qua giao diện. Gửi bản sửa câu 2, app xác nhận đã gửi và khóa nút gửi. Mở lại nhận xét thấy câu gốc và **Bản sửa v2** cùng tồn tại. Nhận xét riêng cho bản sửa vẫn đang xử lý tại lần đọc cuối. |
