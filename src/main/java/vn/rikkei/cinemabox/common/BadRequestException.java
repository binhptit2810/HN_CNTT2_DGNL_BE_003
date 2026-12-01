package vn.rikkei.cinemabox.common;

/** Yêu cầu không hợp lệ (tham số sai phạm vi, dữ liệu đầu vào không hợp lệ). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
