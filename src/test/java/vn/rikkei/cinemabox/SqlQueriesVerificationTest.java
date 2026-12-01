package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Kiểm chứng toàn bộ 6 tệp SQL (I1-I3, F1-F3) trực tiếp trên H2 chế độ MySQL tách biệt.
 */
class SqlQueriesVerificationTest {

    private Connection newIsolatedH2() throws Exception {
        String url = "jdbc:h2:mem:sqlverify_" + System.nanoTime() + ";MODE=MySQL";
        Connection conn = DriverManager.getConnection(url, "sa", "");
        try (Statement st = conn.createStatement()) {
            st.execute(Files.readString(Path.of("src/main/resources/schema.sql")));
            st.execute(Files.readString(Path.of("src/main/resources/data.sql")));
        }
        return conn;
    }

    @Test
    void kiemTraI1_phimThang11() throws Exception {
        try (Connection conn = newIsolatedH2();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(Files.readString(Path.of("sql/intern/i1_phim_thang_11.sql")))) {

            ResultSetMetaData md = rs.getMetaData();
            assertEquals(3, md.getColumnCount());
            assertEquals("TITLE", md.getColumnLabel(1).toUpperCase());
            assertEquals("GENRE", md.getColumnLabel(2).toUpperCase());
            assertEquals("RELEASE_DATE", md.getColumnLabel(3).toUpperCase());

            List<String> titles = new ArrayList<>();
            while (rs.next()) {
                titles.add(rs.getString("title"));
            }
            assertEquals(List.of("Chú Mèo Phi Hành Gia", "Biệt Đội Sấm Sét", "Ngôi Nhà Trong Sương"), titles);
        }
    }

    @Test
    void kiemTraI2_suatBuoiToiConGhe() throws Exception {
        try (Connection conn = newIsolatedH2();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(Files.readString(Path.of("sql/intern/i2_suat_buoi_toi.sql")))) {

            ResultSetMetaData md = rs.getMetaData();
            assertEquals(4, md.getColumnCount());
            assertEquals("TITLE", md.getColumnLabel(1).toUpperCase());
            assertEquals("ROOM_NAME", md.getColumnLabel(2).toUpperCase());
            assertEquals("START_TIME", md.getColumnLabel(3).toUpperCase());
            assertEquals("AVAILABLE_SEATS", md.getColumnLabel(4).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getString("start_time") + "|" + rs.getString("room_name"));
            }
            // Các suất từ 18:00:00 đến 23:59:59 còn ghế trên data.sql (6 suất)
            assertEquals(List.of(
                    "2026-12-04 19:00:00|Phòng IMAX",
                    "2026-12-04 20:30:00|Phòng 1",
                    "2026-12-05 19:30:00|Phòng 1",
                    "2026-12-05 20:00:00|Phòng IMAX",
                    "2026-12-05 21:45:00|Phòng 3",
                    "2026-12-06 20:00:00|Phòng IMAX"
            ), rows);
        }
    }

    @Test
    void kiemTraI3_veKhachGoldConfirmed() throws Exception {
        try (Connection conn = newIsolatedH2();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(Files.readString(Path.of("sql/intern/i3_ve_khach_gold.sql")))) {

            ResultSetMetaData md = rs.getMetaData();
            assertEquals(4, md.getColumnCount());
            assertEquals("BOOKING_ID", md.getColumnLabel(1).toUpperCase());
            assertEquals("FULL_NAME", md.getColumnLabel(2).toUpperCase());
            assertEquals("TITLE", md.getColumnLabel(3).toUpperCase());
            assertEquals("TOTAL_AMOUNT", md.getColumnLabel(4).toUpperCase());

            List<Long> bookingIds = new ArrayList<>();
            while (rs.next()) {
                bookingIds.add(rs.getLong("booking_id"));
                assertNotNull(rs.getString("full_name"));
            }
            assertEquals(List.of(11L, 6L, 7L, 1L, 2L, 13L), bookingIds);
        }
    }

    @Test
    void kiemTraF1_bangEmployeesVaCacRangBuoc() throws Exception {
        try (Connection conn = newIsolatedH2(); Statement st = conn.createStatement()) {
            st.execute(Files.readString(Path.of("sql/fresher/f1_employees.sql")));

            // Hợp lệ: không truyền hired_at (tự có ngày), room_id NULL, salary đúng biên 4.000.000
            st.executeUpdate("INSERT INTO employees (full_name, email, role, room_id, salary) "
                    + "VALUES ('NV 1', 'nv1@cinema.vn', 'CASHIER', NULL, 4000000)");
            // Hợp lệ: có room_id tồn tại, role MANAGER / TECHNICIAN
            st.executeUpdate("INSERT INTO employees (full_name, email, role, room_id, salary) "
                    + "VALUES ('NV 2', 'nv2@cinema.vn', 'MANAGER', 1, 12000000)");
            st.executeUpdate("INSERT INTO employees (full_name, email, role, room_id, salary) "
                    + "VALUES ('NV 3', 'nv3@cinema.vn', 'TECHNICIAN', 4, 8000000)");

            try (ResultSet rs = st.executeQuery("SELECT id, hired_at FROM employees ORDER BY id ASC")) {
                int expectedId = 1;
                while (rs.next()) {
                    assertEquals(expectedId++, rs.getLong("id"));
                    assertNotNull(rs.getDate("hired_at"));
                }
                assertEquals(4, expectedId);
            }

            // Chặn room_id không tồn tại
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) "
                            + "VALUES ('Bad Room', 'badroom@cinema.vn', 'CASHIER', 9999, 5000000)"));

            // Chặn role sai
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) "
                            + "VALUES ('Bad Role', 'badrole@cinema.vn', 'ADMIN', 5000000)"));

            // Chặn salary < 4.000.000
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) "
                            + "VALUES ('Low Salary', 'low@cinema.vn', 'CASHIER', 3999999)"));

            // Chặn trùng email
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) "
                            + "VALUES ('Dup Email', 'nv1@cinema.vn', 'CASHIER', 5000000)"));

            // Chặn NULL ở các cột bắt buộc
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES (NULL, 'n1@c.vn', 'CASHIER', 5000000)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('A', NULL, 'CASHIER', 5000000)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('A', 'n2@c.vn', NULL, 5000000)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES ('A', 'n3@c.vn', 'CASHIER', NULL)"));
            assertThrows(SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO employees (full_name, email, role, salary, hired_at) VALUES ('A', 'n4@c.vn', 'CASHIER', 5000000, NULL)"));
        }
    }

    @Test
    void kiemTraF2_soPhimVaSoVeTheoTheLoai() throws Exception {
        try (Connection conn = newIsolatedH2(); Statement st = conn.createStatement()) {
            // Thêm 1 phim thể loại mới chưa bán vé để chắc chắn so_ve = 0 (không NULL)
            st.executeUpdate("INSERT INTO movies (title, genre, duration_min, age_rating, release_date) "
                    + "VALUES ('Phim Khoa Học', 'SCIFI', 120, 'P', '2026-12-20')");

            try (ResultSet rs = st.executeQuery(Files.readString(Path.of("sql/fresher/f2_ve_theo_the_loai.sql")))) {
                ResultSetMetaData md = rs.getMetaData();
                assertEquals(3, md.getColumnCount());
                assertEquals("GENRE", md.getColumnLabel(1).toUpperCase());
                assertEquals("SO_PHIM", md.getColumnLabel(2).toUpperCase());
                assertEquals("SO_VE", md.getColumnLabel(3).toUpperCase());

                List<String> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(rs.getString("genre") + "|" + rs.getInt("so_phim") + "|" + rs.getInt("so_ve"));
                }
                assertEquals(List.of(
                        "ACTION|4|23",
                        "DRAMA|2|5",
                        "ANIMATION|2|2",
                        "HORROR|1|2",
                        "COMEDY|1|1",
                        "SCIFI|1|0"
                ), rows);
            }
        }
    }

    @Test
    void kiemTraF3_khachMuaTu6VeTroLen() throws Exception {
        try (Connection conn = newIsolatedH2();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(Files.readString(Path.of("sql/fresher/f3_khach_mua_nhieu.sql")))) {

            ResultSetMetaData md = rs.getMetaData();
            assertEquals(3, md.getColumnCount());
            assertEquals("FULL_NAME", md.getColumnLabel(1).toUpperCase());
            assertEquals("EMAIL", md.getColumnLabel(2).toUpperCase());
            assertEquals("TONG_VE", md.getColumnLabel(3).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getString("email") + "|" + rs.getInt("tong_ve"));
            }
            assertEquals(List.of(
                    "binh.tran@example.com|8",
                    "duc.hoang@example.com|6",
                    "ha.vu@example.com|6"
            ), rows);
        }
    }
}
