# Kiểm thử hồi quy Android và API người học

Ngày 07/12/2026. APK debug trên Genymotion Android 15 ở chế độ ba nút. API live tại `doangay.duckdns.org`. Bộ test backend local chạy với PostgreSQL 17 dùng riêng cho QA.

| Nhóm / ca | Kết quả |
|---|---|
| Android build và unit test | Build APK và APK test, cài thành công. 8/8 unit test pass. |
| Instrumentation Android | 2/3 pass. Ca `vocabularyContinueReservesThreeButtonNavigationBarSpace` fail và tái hiện khi chạy riêng. Assertion cho thấy đáy nút vượt giới hạn vùng an toàn trong fixture của test. |
| Backend local | 44 test, 40 pass, 3 fail, 1 error. Test mới xác nhận xếp hạng và báo cáo lưu username pass. |
| Xếp hạng live | Hai tài khoản QA có điểm và được xếp hạng. Tuần, tháng và toàn thời gian đều trả bí danh `Learner-…` thay cho username. `size=1` trả 2 dòng ở cả trang 0 và 1. |
| Tài khoản live | Đăng ký, login, refresh, activity, logout, hồ sơ, sở thích, đổi mật khẩu, thu hồi một/tất cả phiên và lưu nhắc ôn pass các ca chạy. |
| Học live | Danh mục, chi tiết, hai URL WAV, mở lại lượt, lưu từ vựng, lưu nháp nghe/viết, xác nhận audio, nộp nghe không cần nghe hết, nộp viết, idempotency, lịch sử và tổng tiến độ pass. Stage legacy pass khi kiểm tra theo trường `stages`. |
| Nhận xét live | GET trả đủ 3 câu gốc. Sau 40 giây job vẫn `queued`, chưa có nội dung nhận xét trong lượt này. |
| Ôn tập live | Tạo đủ D+1/D+3/D+7. Mở lượt chưa đến hạn trả `403` body rỗng. Chi tiết/audio/lưu nháp/nộp với ID không tồn tại đều trả `404`. Chưa chạy ca thành công với lượt đến hạn. |
| Tên công khai live | PUT tên hợp lệ trả `403` body rỗng. Báo cáo tên pass, gửi trùng trả cùng ID với `created=false`. |
| Thiết bị push live | Thiếu token trả `400`, xóa khóa không tồn tại trả `200`. Chưa test đăng ký/cập nhật hoặc xóa thiết bị đã lưu với FCM token thật. |
| OTP, đổi liên hệ và Google live | Resend quên mật khẩu với ID ngẫu nhiên trả `202` chung. Resend xác minh email với ID ngẫu nhiên trả `403`. Đổi liên hệ với body rỗng trả `400`. Google link start trả `503 GOOGLE_NOT_CONFIGURED`; callback thiếu tham số trả `302`. Lượt này chưa gửi OTP thật hay xác nhận các luồng thành công. |

## Các ca fail của backend local

- Nộp nghe lặp lại trả JSON có cùng dữ liệu nhưng thứ tự trường khác. Test đang so sánh chuỗi JSON.
- Test nộp viết ném `ClassCastException` tại `assertTrue(JsonPath.read(...))`.
- Hai test song song về resend OTP hết hạn và đổi liên hệ hết hạn fail assertion. Các lỗi này cần tái hiện riêng trước khi kết luận về hành vi live.

## Đối chiếu

- Lượt học live `74dba0ce-7078-4b12-a9ab-b31d4cd95023`.
- Request mở ôn trước hạn `req_1aacb04efcd8463bb7ad2d0ce6ae5f87`.
- Request đọc nhận xét sau 40 giây `req_237cc2e4216746c7850dc50c011a0793`.
- Request đổi tên công khai `req_8117a48376a14fa0a696b2be7f255183`.
- [Log test live và Android](learner-api-regression-2026-12-07.log).

## Kiểm tra bổ sung để chuẩn bị demo

- **REV-01–05, backend local:** Hoàn thành bài trên PostgreSQL QA và đặt riêng mốc D+1 đến hạn. Trước khi sửa, mở lượt trả `403`. Log backend ghi PostgreSQL từ chối ghi `lesson_snapshot` vì tham số là chuỗi còn cột là `jsonb`. Sau khi sửa kiểu tham số, API mở và mở lại cùng lượt, tải WAV, lưu và đọc lại bản nháp nghe, nộp, gửi lại cùng khóa và đọc lịch sử đều pass. Lượt ôn hoàn thành mốc và trả 2 điểm. Chưa chạy trên backend live hoặc qua giao diện Android.
- **Xếp hạng live:** Hai tài khoản QA mới vẫn nhận bí danh thay cho username ở cả ba kỳ. Phân trang `size=1` vẫn trả 2 dòng. Bản sửa local chưa được triển khai trong lượt này.
- **Android:** Genymotion Android 15 chế độ ba nút bấm qua đủ 8 nút Tiếp tục/Hoàn tất và mở Nghe. Test cũ đo khi lệnh cuộn còn chạy hoạt ảnh. Sau khi chuyển fixture sang cuộn tức thời trước khi đo, instrumentation pass 3/3. APK và unit test build thành công.
- Request mở lượt QA sau sửa `req_1f3e6e8058244c3786e09b791deae7a7`. Request nộp ôn thành công `req_55c148de061843ebb08a65471d395e9b`.

## Kiểm tra lại live sau deploy

- **Ranking pass:** Hai tài khoản QA trả đúng username ở tuần, tháng và toàn thời gian. Genymotion cũng hiện username trong danh sách. `size=1` vẫn có thể trả hai dòng.
- **Ôn tập:** Vẫn tạo đủ ba mốc. Hai lượt QA mới đều được thử trước hạn và API mở lượt trả `403` body rỗng. Chưa xác nhận hành vi đúng hạn trên live. Lượt đối chiếu `ef805a31-1ea4-48ec-bafe-2f246f215ecb`, request `req_80783bd793f949aba4ce1cefdff5c24c`.
- **Lần deploy kế tiếp:** Lượt `a0bef85b-189d-4db9-b2bc-a4c673b76b36` vẫn trả `403` khi mở ôn, request `req_4026c1eb2a1a4d679970e1b54e1f0207`. `ReviewService.java` trong workspace WSL có cast `::jsonb`, còn Git HEAD chưa có. Nhận xét trả đủ ba câu gốc, job `ce90ddd4-71f5-49c1-bf30-23b63f3f65ea` báo `invalid_schema` và chưa có nội dung sau 40 giây.
- **Kiểm lại sau rebuild API:** Live trả `200` khi mở lượt ôn `9d7b3d04-84a9-4071-b844-2b05d3f8f151` từ bài `2aedf2d1-2489-41fb-80f9-d09ef1ebf96a`. Mở lại cùng ID, tải WAV, lưu/đọc lại nháp và nộp đủ đều pass. Lịch sử có 1 lượt. Ca trước hạn trả `completed=true`, `milestone_completed=false`, `points_awarded=0`.
