-- I1. Phim khởi chiếu trong tháng 11/2026 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select title, genre,release_date
from movies m
where m.RELEASE_DATE >= '2026-11-01' and m.RELEASE_DATE<= '2026-11-30'
order by release_date asc , title asc ;