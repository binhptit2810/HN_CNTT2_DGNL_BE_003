package vn.rikkei.cinemabox.showtime;

/** DTO trả về cho GET /api/rooms/{id}. */
public record RoomResponse(
        Long id,
        String name,
        Integer totalSeats,
        long showtimeCount) {

    public static RoomResponse from(Room room, long showtimeCount) {
        return new RoomResponse(room.getId(), room.getName(), room.getTotalSeats(), showtimeCount);
    }
}
