package vn.rikkei.cinemabox.booking;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Điều phối khoá theo từng suất chiếu kết hợp với PESSIMISTIC_WRITE trong CSDL:
 * - Nhiều request cùng đặt một suất được tuần tự hoá gọn nhẹ ngoài transaction, tránh cạn pool kết nối DB
 *   và đảm bảo không từ chối nhầm khi có request bị lỗi thanh toán.
 * - Các suất chiếu khác nhau vẫn chạy song song bình thường.
 */
@Service
public class BookingService {

    private final ConcurrentHashMap<Long, ReentrantLock> showtimeLocks = new ConcurrentHashMap<>();
    private final BookingTransactionService bookingTransactionService;
    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;

    public BookingService(
            BookingTransactionService bookingTransactionService,
            BookingRepository bookingRepository,
            CustomerRepository customerRepository,
            ShowtimeRepository showtimeRepository) {
        this.bookingTransactionService = bookingTransactionService;
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
    }

    public BookingResponse create(CreateBookingRequest req) {
        if (!customerRepository.existsById(req.customerId())) {
            throw new ResourceNotFoundException("Không tìm thấy khách hàng id=" + req.customerId());
        }
        if (!showtimeRepository.existsById(req.showtimeId())) {
            throw new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + req.showtimeId());
        }

        ReentrantLock lock = showtimeLocks.computeIfAbsent(req.showtimeId(), id -> new ReentrantLock(true));
        lock.lock();
        try {
            return bookingTransactionService.createInTransaction(req);
        } finally {
            lock.unlock();
        }
    }

    public BookingResponse cancel(Long bookingId) {
        Long showtimeId = bookingRepository.findShowtimeIdById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + bookingId));

        ReentrantLock lock = showtimeLocks.computeIfAbsent(showtimeId, id -> new ReentrantLock(true));
        lock.lock();
        try {
            return bookingTransactionService.cancelInTransaction(bookingId);
        } finally {
            lock.unlock();
        }
    }
}
