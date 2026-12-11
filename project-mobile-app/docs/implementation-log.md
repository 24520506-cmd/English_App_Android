# Implementation log

## 2026-12-06

- Listening submission follows the existing rule that all answers must be filled; full audio playback is not required to submit. Audio completion remains progress tracking.
- Added device-side draft storage for listening answers and writing responses. Every edit is saved locally immediately, while server sync remains debounced.
- On reopening an attempt, local drafts are restored over the server snapshot and queued for sync. If the snapshot request fails, local drafts remain visible and sync is retried.
- A successful submission clears local drafts for that attempt and activity. Failed draft sync keeps local content for recovery.
- Verification performed: `git diff --check` passed. Android build and runtime tests were not run; they are left for manual testing in the emulator.

## 2026-12-06 · Màn Học, Hồ sơ và Lịch sử

- Đưa danh sách bài đang học và bài gợi ý lên trước thẻ hành trình và ôn tập; bài `in_progress` được xếp trước bài chưa bắt đầu.
- Xóa dấu tích ngày học viết cứng. Chuỗi ngày học lấy từ API tiến độ; số mốc đến hạn lấy từ `reviewMilestones`, và Home hiển thị trạng thái chưa có mốc khi danh sách không có `due_today`.
- Đổi mô tả cài đặt nhắc ôn trong Hồ sơ thành “Bật hoặc tắt nhắc ôn trên thiết bị”.
- Lịch sử học chỉ còn tiêu đề tiếng Việt; bước `vocabulary` hiển thị “Từ vựng”, trạng thái đi cùng bước học, thời gian được định dạng theo cài đặt ngày giờ của thiết bị.

## 2026-12-06 · System bars và lint Android

- Genymotion Android 15 ở chế độ ba nút tái hiện việc chạm vị trí tab Ôn tập mở launcher; ảnh màn hình cho thấy hàng tab nằm dưới navigation bar. Root view ban đầu không dành padding cho system bars.
- Thêm `SystemBarInsets` và áp dụng cho các activity học, hồ sơ, tiến độ, Home và màn trạng thái; vùng nội dung và thanh tab được đẩy khỏi system bars.
- Chuyển các màn có xử lý back tùy chỉnh sang AndroidX `OnBackPressedDispatcher` để back gesture tiếp tục theo đúng luồng màn hình.
- Thay các literal `1` truyền vào `setTypeface` bằng `Typeface.BOLD`.
- `lintDebug` chạy thành công sau các chỉnh sửa. Người dùng sẽ tự kiểm tra luồng học trên emulator; chưa chạy lại luồng Từ vựng → Nghe → Viết.

## 2026-12-07 · Khôi phục nút mở bài và câu gốc nhận xét

- Khi server mở lượt học thành công, bật lại nút ở màn chi tiết, đổi nhãn thành “Tiếp tục học” và xóa trạng thái “Đang mở lượt học…”. Quay lại từ Từ vựng/Nghe/Viết có thể tiếp tục cùng lượt.
- Truyền phần câu trả lời đã nộp từ màn Hoàn thành sang Nhận xét. Màn Nhận xét hiện các câu đã nộp ngay trong lúc tải; nếu dữ liệu gốc chưa về từ API thì hiện thông báo đang tải thay vì “Không có bản viết gốc”.
- Chưa chạy test/build; người dùng sẽ tự kiểm tra trên app.

## 2026-12-07 · Bảng xếp hạng và lộ trình Home

- Home tiếp tục ẩn bài đã hoàn thành khỏi danh sách gợi ý, nhưng giữ chúng trong dữ liệu lộ trình. Chủ đề đã học xong nay hiện trạng thái hoàn thành và thông báo chờ bài mới thay vì báo không có bài phù hợp; chủ đề chưa có nội dung xuất bản được ghi rõ riêng.
- Bảng xếp hạng chỉ tính tài khoản đang hoạt động; loại tài khoản đã khóa hoặc vô hiệu hóa khỏi truy vấn backend. Android bỏ qua profile lặp nếu API trả về trùng và thay bí danh `Learner-<mã>` bằng nhãn trung tính để không lộ mã như tên người.
- Số người còn lại vẫn phản ánh số tài khoản đang hoạt động có điểm trong kỳ. Tên thật chỉ hiện khi chủ tài khoản tự đặt tên hiển thị công khai.
- Không chạy build hoặc test theo yêu cầu; chỉ kiểm tra whitespace/diff.

## 2026-12-07 · Hiển thị rõ trạng thái lộ trình

- Bổ sung nhãn trạng thái nổi bật ngay trên lộ trình: “ĐÃ HOÀN THÀNH · 2/2 BƯỚC”, “ĐANG HỌC · n/2 BƯỚC” hoặc “SẴN SÀNG BẮT ĐẦU · 0/2 BƯỚC”. Hai nút trên đường học vẫn dùng dấu tích khi API xác nhận hoàn thành.
- Chủ đề chưa có bài xuất bản không gắn nhãn hoàn thành; giữ thông báo riêng để phân biệt thiếu nội dung với đã học xong.
- Không chạy build/test; người dùng sẽ tự kiểm tra giao diện.

## 2026-12-07 · Lưu cài đặt nhắc ôn trong Hồ sơ

- Nút Lưu ở màn Nhắc ôn trước đây chỉ hiện thông báo “chưa được lưu hoặc kích hoạt”; thay bằng luồng GET/PUT thật cho tùy chọn `enabled`.
- Màn hình tải trạng thái hiện tại từ API, xin quyền thông báo Android trước khi bật, lưu lên backend, đồng bộ cài đặt trên máy và đặt lại lịch nhắc theo các mốc ôn. Lỗi tải/lưu và trạng thái đang lưu được hiển thị ngay dưới checkbox.
- Bỏ các mốc giờ tĩnh 19:00/21:00 vốn không khớp với scheduler; nêu đúng lịch hiện tại là 9:00 vào ngày đến hạn.
- Không chạy build/test theo yêu cầu; chỉ kiểm tra whitespace/diff.

## 2026-12-07 · Không khóa lộ trình khi lỗi tải tiến độ

- Home trước đây tạm khóa node học khi tải lượt học đang mở; nếu API thất bại thì chỉ hiện Toast và để node bị khóa đến khi tải lại màn.
- Khi request tiến độ hoặc resume attempt thất bại, mở lại node có thể tiếp tục bài và hiện nhãn lỗi ngay trên lộ trình.
- Không chạy build/test; người dùng sẽ tự kiểm tra trên Genymotion.

## 2026-12-07 · Nhãn tiến độ Home theo trạng thái người học

- Khi catalog báo bài chưa hoàn thành nhưng API chi tiết lượt học không phản hồi, Home vẫn giữ node đầu có thể bấm và hiển thị “CHƯA HOÀN THÀNH · CHẠM ĐỂ TIẾP TỤC”. Không đưa lỗi tải tiến độ nội bộ lên nhãn người học.
- Không chạy build/test; chỉ kiểm tra whitespace/diff.

## 2026-12-07 · Nhận xét Writing theo hợp đồng feedback API

- Điều tra xác nhận Retrofit dùng đúng GET `me/learning/attempts/{attempt_id}/writing-feedback`, trả `JsonObject` qua Gson; API base URL và auth token vẫn đi qua `AuthRepository` hiện có. Lỗi nằm ở UI: coi mỗi job là một câu, đọc `jobs.prompt_id` (null với job initial), và chỉ lấy feedback đầu tiên.
- Thêm mapper ghép từng `writing_versions[].text` với `jobs[].feedback[]` đúng theo `prompt_id + version`. Màn hình render từng bản viết, đủ nhận xét ngữ pháp, cách dùng từ, độ tự nhiên, mục tiêu còn thiếu và câu gợi ý; không tạo nhận xét giả khi feedback chưa về.
- Trạng thái queued/processing/retryable_error/deferred_quota hiển thị chờ và tự tải lại; ready chỉ được ghi nhận khi feedback tương ứng có thật. Retry chỉ xuất hiện với failed, gửi `job_id` chính xác như backend yêu cầu.
- Bổ sung unit test cho thứ tự phần tử khác nhau, job initial có prompt_id null, giữ ba câu khi processing và retry đúng quy tắc.
- Verification: `:app:testDebugUnitTest :app:assembleDebug` thành công. APK: `app/build/outputs/apk/debug/app-debug.apk`. Không thay backend hoặc database schema.

## 2026-12-07 · Tách tóm tắt bài viết/từ vựng và mở nhận xét từ Lịch sử

- Màn Hoàn thành trước dùng nhãn mẫu “7 TỪ ĐÃ HỌC” trên phần đang hiển thị câu viết, còn danh sách từ bên dưới cũng là nội dung mẫu. Tách thành “CÂU VIẾT ĐÃ NỘP · n” và “TỪ VỰNG ĐÃ HỌC · n”; lấy câu từ submission và từ/count từ lesson JSON hoặc snapshot API.
- Luồng mở Nhận xét từ Lịch sử trước không chuyển writing_submission. Giờ truyền bản nộp đã lưu để hiện ba câu ngay; trạng thái retryable_error được dịch là AI đang tự thử lại, chưa có nhận xét.
- Màn Nhận xét dùng trạng thái tải nhận xét thay vì nói đang tải bài viết gốc; câu gốc vẫn lấy từ submission trong lúc chờ API feedback.
- Theo yêu cầu người dùng, không chạy build/test.
