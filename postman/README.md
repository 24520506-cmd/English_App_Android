# Kịch bản Postman cho English App

Các collection, môi trường và script QA được giữ trong thư mục này. ZIP và báo cáo của từng lượt chạy nằm ở `../qa-artifacts/` và không được commit. Chạy `node postman/build-video-qa.cjs` từ thư mục dự án để tạo lại bộ video. Hai script gọi API (`api-check.cjs`, `video-evidence.cjs`) cần cài `newman` và chỉ chạy khi chủ động kiểm thử máy chủ; `api-check.cjs` ghi kết quả vào `postman/reports/`.

## Chạy một lượt trong Postman Desktop

1. Giải nén gói. Trong workspace riêng, bấm **Import**, chọn hai file JSON có tên bắt đầu bằng **01-Auto** và **English-QA**.
2. Chọn **English App QA** ở ô môi trường trên cùng. Kiểm tra `qa_base` là `https://doangay.duckdns.org/api/v1`, không có dấu / cuối. Bộ này gửi request thật đến máy chủ đó.
3. Ở Collections, chọn **English App | 01 - Chạy tự động**, bấm **Run**. Chọn chạy thủ công trong Runner, giữ đủ 6 thư mục và thứ tự gốc. Đặt **Iterations = 1**, **Delay = 0 ms**, không cần file dữ liệu. Tắt lưu phản hồi và giữ giá trị biến sau lượt chạy nếu có lựa chọn này.
4. Bấm **Run English App**. Mong đợi 64 request, 64 kiểm tra đạt, 0 lỗi. Kiểm tra số lượng vì lượt chạy dừng ngay khi một kiểm tra không đạt. Không bấm Send từng bước trong bộ 01 vì biến cục bộ chỉ tồn tại trong lượt chạy.
5. Mở Console để xem tên bước, HTTP, mã request và trạng thái chấm. Khi đối chiếu Docker, tìm theo x-request-id. Chỉ chia sẻ tên bước, HTTP, request ID và thông báo lỗi đã che dữ liệu riêng tư. Raw log có thể chứa mật khẩu, token, OTP.

Mỗi lượt tạo một user QA ngẫu nhiên với địa chỉ example.com, ghi tiến độ, gửi một bài chấm, có thể làm thay đổi bảng xếp hạng và tạo lượt ôn. Chỉ dùng trên máy chủ được phép thử. Đăng xuất không xóa tài khoản, bài nộp hay lịch sử. Nếu dừng giữa chừng, bước đăng xuất cuối có thể chưa chạy. Mật khẩu và token do script tạo trong bộ nhớ, không ghi vào file môi trường.

## Kịch bản nghiệm thu

| Bước | Hành động | Kết quả cần xem |
|---|---|---|
| 01–07 | Tải chủ đề và band, đăng ký, đăng nhập, kiểm tra phiên, activity, refresh | 201 khi tạo, 204 khi ghi hoạt động, đúng user và phiên |
| 08–17 | Sửa hồ sơ, chọn mục tiêu, xem phiên, đặt lại tên công khai, tắt nhắc học | Đọc lại tên QA Learner, band 5_5_6_0, chủ đề feelings và enabled=false |
| 18–32 | Chọn bài mẫu, lấy audio, mở lượt học và ghi nhận 8 từ | 201 khi tạo lượt, audio có dữ liệu, mỗi từ trả 200 |
| 33–48 | Audio, 7 nháp nghe, nộp nghe, 3 nháp viết, nộp viết, đọc trạng thái | completed và có trạng thái chấm. queued là đang chờ, chưa có kết quả cuối |
| 49–57 | Mở lượt ôn, đọc lịch sử, tiến độ và 3 bảng xếp hạng | Lịch ôn có lượt học vừa tạo và mở được lượt ôn |
| 58–64 | Đổi mật khẩu QA, đăng nhập lại, thu hồi phiên và logout | Các thao tác thu hồi và logout trả 204 |

Bộ tự động kiểm tra 42 API khác nhau. Một số bước chỉ kiểm tra HTTP và JSON. Không đánh giá chất lượng câu trả lời, điểm số, giao diện Android hoặc kết quả chấm cuối. Bài cố định 17467bf6-4c1b-35c6-b6df-505af72cf660 dùng AUD_LISTEN_001 dài 80.275 giây. Runner mô phỏng hoàn tất nghe bằng thời lượng đã đo, dùng đáp án mẫu. Nếu thay bài cần cập nhật dữ liệu, thời lượng và số vòng lặp trước khi chạy.

## 19 API cần dữ liệu riêng

Import hai file **02-Manual** và **Manual-QA**, chọn **English App QA Manual**. Đây là các mẫu để gửi từng bước bằng Send. Không chạy cả collection. Dùng tài khoản QA riêng có thể nhận email khi cần. Bộ 01 đã logout và không chuyển phiên sang bộ 02.

Đặt biến local `manual_step` bằng hai chữ số đầu tên request, ví dụ `09`. Điền các biến m_ xuất hiện trong URL, Headers và Body của bước đó. Từ bước 05 cần m_access của tài khoản QA được phép thử. Không thêm chữ Bearer vào giá trị. Sau mỗi bước xóa manual_step. Không chia sẻ hay đồng bộ giá trị nhạy cảm. Các mẫu này chỉ kiểm tra 2xx, cần đọc kết quả thủ công.

| Bước | Dữ liệu và thứ tự |
|---|---|
| 01–04 | Hộp thư QA đã xác minh. Lấy challengeId từ lần yêu cầu, chỉ gửi lại nếu cần, dùng OTP mới nhất rồi lấy grant để hoàn tất. Thao tác đổi mật khẩu thật. |
| 05 | content_id và stage_id của bước học QA. Đọc lại tiến độ để xác nhận completed. |
| 06–07 | Chỉ thử lại job chấm đã lỗi và cho phép thử lại. Dùng prompt_id và bài sửa của đúng lượt học khi được phép. |
| 08 | Chỉ gửi khi có hồ sơ QA dành cho thử báo cáo và được phép tạo báo cáo. Nếu không có thì bỏ qua. |
| 09–11 | Lượt ôn của tài khoản QA. Tải audio, lưu nháp từng từ, điền m_vocab_json và m_listen_json dạng mảng JSON với item_id/seen và question_id/answer, m_ms kiểu số, asset và câu viết. |
| 12–13 | Thiết bị QA với push token hợp lệ. Đăng ký rồi gỡ đúng device_key. |
| 14–16 | Xác minh hộp thư QA, lưu challengeId, gửi lại nếu cần, xác nhận mã mới nhất. |
| 17–19 | Đổi sang hộp thư QA khác do bạn kiểm soát. Lưu changeId, gửi lại nếu cần, xác nhận mã. |

## Khi có lỗi

- Nếu báo thiếu môi trường, chọn đúng environment theo bộ và bắt đầu lại từ đầu.
- Nếu 400 khi lưu nháp, xem bước trước đó và dữ liệu câu hỏi. Kiểm tra đã xong từ vựng và audio trước Listening, đã nộp Listening trước Writing.
- Nếu 403 khi đặt lại tên, đối chiếu request ID với log backend để xem mã thật. Lần kiểm tra trước từng ghi nhận lỗi SQL ở PublicNameService.
- Muốn theo dõi chấm bài sau lượt tự động, dùng request ID của bước nộp Writing để đối chiếu với log backend và worker.
