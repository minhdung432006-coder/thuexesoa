# Kiểm thử tích hợp

Bảng dưới ghi đúng trạng thái ngày 28/11/2026. “JVM đạt” không chứng minh Docker/PostgreSQL đã chạy. Thao tác chi tiết: ../demo/KICH_BAN_8_BUOC.md. File kết quả thật do collector sinh trong ../evidence/runtime/.

| Mã | Thao tác | Mong đợi | Kết quả hiện tại |
|---|---|---|---|
| IT01 | Quote carId thật, days=3 | 200; tổng đúng; X-CarManage-Instance | JVM đạt; Docker chờ chạy |
| IT02 | Quote days=0 hoặc thiếu days | 400; không gọi Provider | JVM đạt; Docker chờ chạy |
| IT03 | Quote missingCarId | 404; message phù hợp | JVM đạt; Docker chờ chạy |
| IT04 | Quote ID có thật | Không có báo giá 200; thường 503; lưu lỗi thực nhận | JVM tình huống lỗi đạt; Docker chờ chạy |
| IT05 | Provider trì hoãn phản hồi | 504 timeout | JVM đạt; không tiêm trễ trên Docker |
| IT06 | DTO/JSON sai, ID sai hoặc giá không hợp lệ | 502; không tính trên DTO lỗi | JVM đạt |
| IT07 | Xe không AVAILABLE hoặc JWT không hợp lệ | 409 cho trạng thái; 401 cho JWT | JVM đạt |
