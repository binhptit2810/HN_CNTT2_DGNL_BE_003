package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Sql(scripts = {"/schema.sql", "/data.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = {"/schema.sql", "/data.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class BookingApiAndConcurrencyTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void datVeHopLe_standardVaGoldGiam20PhanTram_truGheDung() throws Exception {
        // Khách STANDARD (id=2), suất 9 (giá 80.000, 100 ghế) -> 2 vé = 160.000
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 2 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef", startsWith("PAY-")))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertEquals(98, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        // Khách GOLD (id=1), suất giá lẻ 75.001 -> giảm 20% làm tròn xuống: 75001 * 80 / 100 = 60000
        jdbcTemplate.update("UPDATE showtimes SET price = 75001 WHERE id = 9");

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 1, "showtimeId": 9, "quantity": 1 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(60000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertEquals(97, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());
    }

    @Test
    void datVeDungBangSoGheConLai_thanhCong_vuotGheTra409KhongDoiDuLieu() throws Exception {
        // Suất 7 còn 8 ghế -> đặt 6 còn 2, đặt 2 còn 0, đặt thêm 1 -> 409 NOT_ENOUGH_SEATS
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 7, "quantity": 6 }
                                """))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 7, "quantity": 2 }
                                """))
                .andExpect(status().isCreated());

        long countBefore = bookingRepository.count();
        assertEquals(0, showtimeRepository.findById(7L).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 7, "quantity": 1 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertEquals(0, showtimeRepository.findById(7L).orElseThrow().getAvailableSeats());
        assertEquals(countBefore, bookingRepository.count());
    }

    @Test
    void datVeSaiDuLieuHoacKhongTonTai_tra400Va404() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 7 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 9999, "showtimeId": 9, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9999, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void thanhToanBiTuChoi_tra402VaHoanTacDuLieu() throws Exception {
        // Suất 14 có giá 250.000, 40 ghế trống. Khách STANDARD (id=2) đặt 5 vé -> 1.250.000 > 1.000.000 -> bị từ chối.
        int seatsBefore = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        long bookingsBefore = bookingRepository.count();

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                                """))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        // Kiểm chứng rollback: số ghế giữ nguyên, không có bản ghi booking mới nào được lưu.
        assertEquals(seatsBefore, showtimeRepository.findById(14L).orElseThrow().getAvailableSeats());
        assertEquals(bookingsBefore, bookingRepository.count());
    }

    @Test
    void huyVeConfirmed_traLaiGhe_huyLanHaiTra409_khongTonTaiTra404() throws Exception {
        int initialSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();

        MvcResult created = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 3 }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        long bookingId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(initialSeats - 3, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        // Huỷ lần 1 -> 200 CANCELLED và hoàn lại đúng 3 ghế
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.quantity").value(3));

        assertEquals(initialSeats, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        // Huỷ lần 2 -> 409 INVALID_STATE, không cộng thêm ghế
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        assertEquals(initialSeats, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        // Huỷ vé không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings/99999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void coSoDuLieuTuChanSoGheAm() {
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("UPDATE showtimes SET available_seats = -1 WHERE id = 1"));
    }

    @Test
    void datVeDongThoiMotSuat_khongBanVuotKhongTuChoiNham() throws Exception {
        // Chuẩn bị suất chiếu 9 có đúng 8 ghế trống
        final int initialSeats = 8;
        final int totalThreads = 16;
        jdbcTemplate.update("UPDATE showtimes SET available_seats = ? WHERE id = 9", initialSeats);
        long bookingsBefore = bookingRepository.count();

        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < totalThreads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        { "customerId": 2, "showtimeId": 9, "quantity": 1 }
                                        """))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int successCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int code = f.get(30, TimeUnit.SECONDS);
            if (code == 201) {
                successCount++;
            } else if (code == 409) {
                conflictCount++;
            } else {
                throw new AssertionError("Mã HTTP không mong đợi: " + code);
            }
        }
        pool.shutdown();

        Showtime after = showtimeRepository.findById(9L).orElseThrow();
        List<Booking> newBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getId() > bookingsBefore)
                .toList();

        assertEquals(initialSeats, successCount, "Phải bán đúng bằng số ghế còn trống");
        assertEquals(totalThreads - initialSeats, conflictCount, "Các request vượt ghế phải trả 409");
        assertEquals(0, after.getAvailableSeats(), "Số ghế còn lại phải bằng 0");
        assertEquals(initialSeats, newBookings.size());
        assertTrue(newBookings.stream().allMatch(b -> "CONFIRMED".equals(b.getStatus()) && b.getPaymentRef() != null));
    }

    @Test
    void datVeDongThoiHaiSuat_khongSuatNaoBanVuot() throws Exception {
        jdbcTemplate.update("UPDATE showtimes SET available_seats = 5 WHERE id = 8");
        jdbcTemplate.update("UPDATE showtimes SET available_seats = 6 WHERE id = 9");

        int totalThreads = 20; // 10 cho suất 8, 10 cho suất 9
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<int[]>> futures = new ArrayList<>();

        for (int i = 0; i < totalThreads; i++) {
            long showtimeId = (i % 2 == 0) ? 8L : 9L;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                int statusCode = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\": 2, \"showtimeId\": " + showtimeId + ", \"quantity\": 1}"))
                        .andReturn()
                        .getResponse()
                        .getStatus();
                return new int[]{(int) showtimeId, statusCode};
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int s8Ok = 0, s9Ok = 0;
        for (Future<int[]> f : futures) {
            int[] res = f.get(30, TimeUnit.SECONDS);
            assertTrue(res[1] == 201 || res[1] == 409, "Mã HTTP không mong đợi: " + res[1]);
            if (res[0] == 8 && res[1] == 201) s8Ok++;
            if (res[0] == 9 && res[1] == 201) s9Ok++;
        }
        pool.shutdown();

        assertEquals(5, s8Ok);
        assertEquals(6, s9Ok);
        assertEquals(0, showtimeRepository.findById(8L).orElseThrow().getAvailableSeats());
        assertEquals(0, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());
    }

    @Test
    void datVeDongThoiLanThanhToanLoi_maTraVeVaDuLieuDung() throws Exception {
        // Suất 14: set giá 600.000, chỉ còn đúng 2 ghế trống.
        // - 4 request khách STANDARD (id=2) đặt 2 vé -> 1.200.000 > 1.000.000 -> lỗi thanh toán (402) hoặc 409 nếu hết ghế sau khi GOLD mua.
        // - 1 request khách GOLD (id=1) đặt 2 vé -> giảm 20% còn 960.000 <= 1.000.000 -> BẮT BUỘC phải đặt thành công (201), không bị từ chối nhầm!
        jdbcTemplate.update("UPDATE showtimes SET price = 600000, available_seats = 2 WHERE id = 14");
        long bookingsBefore = bookingRepository.count();

        int totalThreads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<int[]>> futures = new ArrayList<>();

        for (int i = 0; i < totalThreads; i++) {
            final boolean isGoldValid = (i == totalThreads - 1);
            final long customerId = isGoldValid ? 1L : 2L;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                int statusCode = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\": " + customerId + ", \"showtimeId\": 14, \"quantity\": 2}"))
                        .andReturn()
                        .getResponse()
                        .getStatus();
                return new int[]{isGoldValid ? 1 : 0, statusCode};
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int goldStatus = 0;
        for (Future<int[]> f : futures) {
            int[] res = f.get(30, TimeUnit.SECONDS);
            if (res[0] == 1) {
                goldStatus = res[1];
            } else {
                assertTrue(res[1] == 402 || res[1] == 409,
                        "Request vượt hạn mức thanh toán phải trả 402 hoặc 409, nhận: " + res[1]);
            }
        }
        pool.shutdown();

        assertEquals(201, goldStatus, "Request hợp lệ phải đặt được, không bị từ chối nhầm bởi request thanh toán lỗi");
        assertEquals(0, showtimeRepository.findById(14L).orElseThrow().getAvailableSeats());

        List<Booking> newBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getId() > bookingsBefore)
                .toList();
        assertEquals(1, newBookings.size());
        assertEquals("CONFIRMED", newBookings.get(0).getStatus());
        assertEquals(960000L, newBookings.get(0).getTotalAmount());
        assertNotNull(newBookings.get(0).getPaymentRef());
    }
}
