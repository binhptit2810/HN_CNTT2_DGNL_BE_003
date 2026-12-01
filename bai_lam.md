# Bài làm CinemaBox – Database + Backend

Họ tên: Đặng Thanh Bình
Mã sinh viên: HN-PTIT-255
Lớp: CNTT2

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/rooms/{id}
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Ở Pha 1 đã hoàn thiện I1 và viết nháp I2, I3, F1, F2, F3 cùng khung lớp `showtime` nhưng còn một số lỗi biên/cột và chưa kịp hoàn thiện API; sang Pha 2 đã dùng AI rà soát, sửa lỗi và bổ sung đầy đủ 4.1, 4.2, 4.3 cùng bộ test kiểm chứng.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Kết hợp **khoá tuần tự theo từng suất chiếu (`ConcurrentHashMap<Long, ReentrantLock>` fair lock) ở `BookingService`** với **khoá bi quan mức dòng trong CSDL (`@Lock(LockModeType.PESSIMISTIC_WRITE)` — `SELECT ... FOR UPDATE`) trong `BookingTransactionService`** và **ràng buộc `CHECK (available_seats >= 0)` ngay trong `schema.sql`**. Khoá theo `showtimeId` giúp nhiều request vào cùng một suất được xử lý lần lượt mà không làm cạn pool kết nối DB trong lúc gọi `PaymentGateway` (~80 ms) và không từ chối nhầm request hợp lệ khi có request thanh toán lỗi bị hoàn tác, trong khi các suất chiếu khác nhau vẫn chạy song song bình thường. Đã kiểm chứng bằng các test đa luồng trong `BookingApiAndConcurrencyTest` (`datVeDongThoiMotSuat_khongBanVuotKhongTuChoiNham`, `datVeDongThoiHaiSuat_khongSuatNaoBanVuot`, `datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung`) và test ràng buộc CSDL (`coSoDuLieuTuChanSoGheAm`).

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ bước kiểm tra ghế, trừ `available_seats` (`saveAndFlush`), gọi `paymentGateway.charge(customerId, totalAmount)` và lưu `Booking` được đặt trong một `@Transactional(rollbackFor = Exception.class)` ở `BookingTransactionService` (tách khỏi `BookingService` để Spring AOP proxy đảm bảo transaction commit/rollback hoàn tất trước khi nhả `ReentrantLock`). Khi cổng thanh toán từ chối và ném `PaymentFailedException` (`RuntimeException`), Spring tự động rollback toàn bộ transaction nên số ghế `available_seats` giữ nguyên và không có bản ghi `Booking` nào được tạo, còn `GlobalExceptionHandler` trả về HTTP `402` với mã `PAYMENT_FAILED`. Đã kiểm chứng bằng test `thanhToanBiTuChoi_tra402VaHoanTacDuLieu`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

1. **`SqlQueriesVerificationTest`** (chạy trực tiếp 6 tệp SQL trên H2 chế độ MySQL tách biệt):
   - `kiemTraI1_phimThang11`: kiểm tra tập dòng, biên tháng 11/2026, tên cột và thứ tự sắp xếp của `i1_phim_thang_11.sql`.
   - `kiemTraI2_suatBuoiToiConGhe`: kiểm tra lọc giờ từ `18:00:00` đến `23:59:59` mọi ngày, `available_seats >= 1`, tên cột và thứ tự sắp xếp của `i2_suat_buoi_toi.sql`.
   - `kiemTraI3_veKhachGoldConfirmed`: kiểm tra JOIN 4 bảng, khách `GOLD`, vé `CONFIRMED`, đúng 4 cột và sắp xếp của `i3_ve_khach_gold.sql`.
   - `kiemTraF1_bangEmployeesVaCacRangBuoc`: kiểm tra tạo bảng `employees`, `id` tự tăng, `hired_at` tự có ngày, `room_id` cho phép `NULL`, và kiểm tra CSDL tự chặn `room_id` không tồn tại, `role` sai, `salary < 4000000`, trùng `email`, `NULL` ở các cột bắt buộc.
   - `kiemTraF2_soPhimVaSoVeTheoTheLoai`: kiểm tra thống kê theo `genre`, đếm phim không trùng (`COUNT(DISTINCT m.id)`), chỉ tính vé `CONFIRMED`, thể loại chưa bán vé trả `so_ve = 0` không `NULL`.
   - `kiemTraF3_khachMuaTu6VeTroLen`: kiểm tra lọc `HAVING SUM(b.quantity) >= 6`, đúng cột và thứ tự sắp xếp.
2. **`RoomAndCustomerApiTest`** (kiểm tra API 4.1.4 và 4.2.4 qua `MockMvc`):
   - `xemPhongChieuCoSuat_tra200Du4Truong`, `xemPhongChieuChuaCoSuat_traShowtimeCountBang0`, `xemPhongKhongTonTai_tra404NotFound`: kiểm tra `GET /api/rooms/{id}` đủ đúng 4 trường, đếm bằng truy vấn DB, phòng chưa có suất trả `0`, không tồn tại trả `404 NOT_FOUND`.
   - `taoKhachHangHopLe_macDinhStandardVaDocLaiDuoc`, `taoKhachHangKhongGuiPhone_hopLe`, `xemKhachHangKhongTonTai_tra404`: kiểm tra tạo mới `201`, mặc định `STANDARD`, trim `fullName`, đọc lại qua `GET /api/customers/{id}` và `404`.
   - `taoKhachHangTrungEmail_tra409Conflict`: kiểm tra trùng email trả `409 CONFLICT`.
   - `taoKhachHangSaiDuLieu_tra400ValidationFailedVaDetails`, `taoKhachHangJsonHong_tra400BadRequest`: kiểm tra `fullName` dưới 2 ký tự sau trim, email/phone/`memberLevel` sai trả `400 VALIDATION_FAILED` kèm `details`, JSON hỏng trả `400 BAD_REQUEST`.
   - `danhSachKhachHangPhanTrangSapXepTheoEmailVaTrangVuotQua`, `danhSachKhachHangThamSoSai_tra400BadRequest`: kiểm tra phân trang mặc định `page=0, size=8`, sắp xếp `email` tăng dần, trang cuối, trang vượt quá (`200` content rỗng), và tham số `page`/`size` sai trả `400 BAD_REQUEST`.
3. **`BookingApiAndConcurrencyTest`** (kiểm tra API đặt vé, hoàn tác, huỷ vé, ràng buộc CSDL và đồng thời):
   - `datVeHopLe_standardVaGoldGiam20PhanTram_truGheDung`: kiểm tra tính tiền thường, giảm 20% làm tròn xuống cho khách `GOLD`, trừ ghế và lưu `paymentRef`.
   - `datVeDungBangSoGheConLai_thanhCong_vuotGheTra409KhongDoiDuLieu`: kiểm tra đặt đúng bằng số ghế còn lại thành công, vượt ghế trả `409 NOT_ENOUGH_SEATS` và giữ nguyên dữ liệu.
   - `datVeSaiDuLieuHoacKhongTonTai_tra400Va404`: kiểm tra `quantity` ngoài `1..6` trả `400 VALIDATION_FAILED`, khách/suất không tồn tại trả `404 NOT_FOUND`.
   - `thanhToanBiTuChoi_tra402VaHoanTacDuLieu`: kiểm tra giao dịch vượt 1.000.000 đ trả `402 PAYMENT_FAILED`, hoàn tác số ghế và không tạo bản ghi booking.
   - `huyVeConfirmed_traLaiGhe_huyLanHaiTra409_khongTonTaiTra404`: kiểm tra `POST /api/bookings/{id}/cancel` chuyển `CANCELLED` và trả ghế, huỷ lần 2 trả `409 INVALID_STATE`, không tồn tại trả `404 NOT_FOUND`.
   - `coSoDuLieuTuChanSoGheAm`: kiểm tra ràng buộc `CHECK (available_seats >= 0)` trong `schema.sql` trực tiếp chặn cập nhật ghế âm.
   - `datVeDongThoiMotSuat_khongBanVuotKhongTuChoiNham`: 16 luồng cùng đặt 1 suất 8 ghế → đúng 8 thành công (`201`), 8 từ chối (`409`), `available_seats = 0`.
   - `datVeDongThoiHaiSuat_khongSuatNaoBanVuot`: 20 luồng đặt đồng thời 2 suất khác nhau → không suất nào bán vượt, số ghế khớp số vé.
   - `datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung`: 5 luồng đặt đồng thời vào suất còn 2 ghế gồm 4 request vượt hạn mức (`402`/`409`) và 1 request `GOLD` hợp lệ (`201`) → request hợp lệ vẫn đặt thành công, dữ liệu cuối khớp hoàn toàn.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Rà soát phần Pha 1 (6 tệp SQL và 3 lớp `showtime`) so với yêu cầu đề bài và lỗi trên H2 | Chỉ ra các lỗi cụ thể: `I2` hard-code ngày, `I3` thiếu `full_name`, `F1` thiếu dấu phẩy trong `ENUM`, thiếu `UNIQUE`/`FOREIGN KEY`/`NOT NULL` và sai dấu `>` ở `salary`, `F2` gom theo phim thay vì `genre`, `F3` dùng `> 6` thay vì `>= 6`, và gói `showtime` dùng nhầm DTO `ShowtimeResponse` thay vì `RoomResponse` | **Giữ** toàn bộ hướng sửa SQL (dùng `EXTRACT(HOUR FROM s.start_time) >= 18`, `VARCHAR + CHECK` thay cho `ENUM` trong `F1`, `COUNT(DISTINCT m.id)` trong `F2`, `>= 6` trong `F3`) và **bỏ** 3 tệp nháp `ShowtimeController/Service/Response` để thay bằng `RoomController/Service/Response`. Đã kiểm chứng trực tiếp bằng `SqlQueriesVerificationTest` (6/6 test xanh trên H2 chế độ MySQL). |
| 2 | Triển khai API khách hàng (`4.2.4`) với Bean Validation, phân trang và xử lý lỗi tập trung | Gợi ý dùng `CreateCustomerRequest` có compact constructor `strip()` cho `fullName` để kiểm tra độ dài 2–80 sau khi bỏ khoảng trắng đầu cuối, `@Pattern` cho `phone` và `memberLevel`, `CustomerService` kiểm tra trùng email + phạm vi `page/size`, và bổ sung các `@ExceptionHandler` vào `GlobalExceptionHandler` | **Giữ** thiết kế vì xử lý đúng mọi ca biên (kể cả `fullName = "   a   "`, `memberLevel` lạ, JSON hỏng, `size > 30`) mà không phát sinh lỗi 500. Đã kiểm chứng bằng `RoomAndCustomerApiTest` (11/11 test xanh). |
| 3 | Thiết kế API đặt vé an toàn đồng thời (`4.3`) tránh bán vượt, tránh từ chối nhầm khi lẫn thanh toán lỗi và hoàn tác khi `PaymentFailedException` | Gợi ý tách `BookingService` (giữ fair `ReentrantLock` theo từng `showtimeId`) và `BookingTransactionService` (`@Transactional` + `PESSIMISTIC_WRITE` + trừ ghế trước khi gọi `PaymentGateway` để rollback tự động), kèm `CHECK (available_seats >= 0)` trong `schema.sql` và endpoint huỷ vé `/cancel` | **Giữ** việc tách 2 lớp service để tránh lỗi self-invocation của `@Transactional` trong Spring AOP và đảm bảo không giữ nhiều kết nối DB chờ khoá trong lúc gọi `FakePaymentGateway` (80 ms). Đã kiểm chứng bằng `.\gradlew.bat clean test bootJar` với 28/28 test xanh (gồm `BookingApiAndConcurrencyTest` và `TuKiemTraTest`). |
