# Kiểm thử Registry và discovery

Bảng dưới ghi đúng trạng thái ngày 28/11/2026. “JVM đạt” không chứng minh Docker/PostgreSQL đã chạy. Thao tác chi tiết: ../demo/KICH_BAN_8_BUOC.md. File kết quả thật do collector sinh trong ../evidence/runtime/.

| Mã | Thao tác | Mong đợi | Kết quả hiện tại |
|---|---|---|---|
| SD01 | GET Eureka apps / xem UI | Ba ứng dụng nghiệp vụ UP | Docker chờ chạy |
| SD02 | Start CarManage; chờ healthy; Quote | 200 trở lại qua Service ID | Docker chờ chạy |
