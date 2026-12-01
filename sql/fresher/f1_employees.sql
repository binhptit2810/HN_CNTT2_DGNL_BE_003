-- F1. Lệnh CREATE TABLE employees (xem đề). Chỉ tạo bảng employees, không sửa bảng có sẵn.
create table employees (
    id  BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name varchar(100) not null ,
    email  varchar(150) not null ,
    role enum('CASHIER' 'MANAGER' 'TECHNICIAN'),
    room_id int,
    salary bigint not null check (salary>4000000),
    hired_at DATE default current_timestamp
);

