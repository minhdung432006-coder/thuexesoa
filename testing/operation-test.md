# Kiểm thử vận hành và bảo toàn dữ liệu

Bảng dưới ghi đúng trạng thái ngày 28/11/2026. “JVM đạt” không chứng minh Docker/PostgreSQL đã chạy. Thao tác chi tiết: ../demo/KICH_BAN_8_BUOC.md. File kết quả thật do collector sinh trong ../evidence/runtime/.

| Mã | Thao tác | Mong đợi | Kết quả hiện tại |
|---|---|---|---|
| OP01 | compose up -d; ps; 4 health | 7 container mặc định; 4 health UP | Docker chờ chạy |
| OP02 | Rental health, Car health; logs 2 dịch vụ | Rental có thể UP; Car không truy cập; có log lỗi | Docker chờ chạy |
| OP03 | So xe trước/sau restart Provider | ID, tên, giá, trạng thái và địa điểm giữ nguyên | Docker chờ chạy |
| OP04 | restart car-db; chờ; GET cùng ID | Cùng dữ liệu và báo giá phục hồi | Docker chờ chạy |
| OP05 | down không -v; up -d; GET cùng ID | Dữ liệu giữ nguyên khi container được tạo lại | Docker tùy chọn; chờ chạy |
