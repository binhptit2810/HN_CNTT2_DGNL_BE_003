package vn.rikkei.cinemabox.common;

/** Dữ liệu duy nhất đã tồn tại trong hệ thống (ví dụ trùng email). */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
