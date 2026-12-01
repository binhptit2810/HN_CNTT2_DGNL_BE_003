-- F2. Số phim và số vé theo thể loại (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select m.title,
        coalesce(sum(b.quantity), 0) as so_ve,
        coalesce(sum(s.MOVIE_ID), 0) as so_phim
from movies m
left join showtimes s on s.movie_id = m.id
left join bookings b  on b.showtime_id = s.id and b.status = 'CONFIRMED'
group by m.id, m.title
order by so_ve desc , m.title asc ;
