# Hợp đồng API cho quy trình báo giá

Nguồn áp dụng: commit 9cacf915afaa534919a6131be78e600187f7ff12. Hợp đồng toàn hệ thống nằm ở `api/openapi.json`; phần này giới hạn vào quy trình dùng để trình diễn Câu 2.

## Xác thực

`POST http://localhost:8082/api/auth/login` với JSON `{"username":"tài khoản đã tạo","password":"mật khẩu đã đặt"}`. Thành công 200 trả `accessToken`, `tokenType`, `expiresIn` và `user`. Không đưa mật khẩu/JWT vào ảnh nộp bài. Các API nghiệp vụ gửi `Authorization: Bearer <accessToken>`.

JWT ký RS256, issuer `https://ptpmhdv.local/auth`, có audience tương ứng API. Token hết hạn mặc định sau 900 giây; đăng nhập lại khi gặp 401. API báo giá chấp nhận CUSTOMER, OWNER, ADMIN; kịch bản dùng CUSTOMER.

## Provider CarManage

`GET /api/cars/{id}`. `id` là số nguyên dương. CarManage tra DB của chính mình và kiểm tra quyền nhìn thấy xe. Customer dùng xe có `published=true`, `listingStatus=PUBLISHED`, `status=AVAILABLE`.

DTO đầy đủ `CarView` có id, ownerId, licensePlate, name, brand, seatCount, pricePerDay, status, listingStatus, published, city, district, pickupAddress, description, modelYear, transmission, fuelType, reviewNote, photoIds, imageUrls, imageUrl, modelId. Customer thấy biển số được che và không thấy địa chỉ nhận xe cụ thể. Consumer chỉ giải mã id, name, pricePerDay, status; bỏ qua các trường bổ sung.

Header phản hồi `X-Service-Instance` xác định instance phục vụ. Xe không tồn tại hoặc không được phép nhìn thấy trả 404. Xem CarController và CarAccessPolicy để đối chiếu chính sách.

## Consumer Rental

`GET http://localhost:8081/api/rentals/quote/{carId}?days=3`.

- `carId`: kiểu long, > 0.
- `days`: kiểu Integer, bắt buộc, > 0. Mã nghiệp vụ hiện chưa đặt trần tối đa; công cụ thu minh chứng tự giới hạn 1–30 để thao tác.
- Không có request body.
- Consumer chuyển tiếp JWT sang `@FeignClient(name = "carmanage-service")`. Connect timeout 2 giây; read timeout 4 giây theo cấu hình Feign.
- Kết quả Provider phải HTTP 200, DTO khác null, id khớp, name không rỗng, pricePerDay > 0, status khác null và AVAILABLE.
- `totalPrice = pricePerDay × days`, dùng BigDecimal, currency VND.

Ví dụ cấu trúc phản hồi 200 (số liệu giải thích hợp đồng, không phải minh chứng chạy Docker):

```json
{"carId":1,"carName":"Toyota Vios","days":3,"pricePerDay":800000.00,"totalPrice":2400000.00,"currency":"VND"}
```

Header `X-CarManage-Instance` lấy từ header `X-Service-Instance` của Provider. Trong Postman, xem **Headers của response ở khung dưới** sau khi Send.

## Ánh xạ lỗi

| Tình huống | HTTP tại Consumer | Hành vi |
|---|---|---|
| carId ≤ 0; thiếu days; days ≤ 0 | 400 | Từ chối trước khi gọi Provider |
| Thiếu JWT, JWT sai hoặc hết hạn | 401 | Lớp bảo mật từ chối |
| Provider từ chối quyền | 401/403 | Chuyển mã phù hợp, thông báo ngắn |
| Provider không tìm thấy xe | 404 | Trả message không tìm thấy xe |
| Xe không AVAILABLE | 409 | Không tính giá xe không sẵn sàng |
| DTO/JSON Provider không hợp lệ | 502 | Không tính giá trên dữ liệu sai |
| Không có instance/kết nối thất bại/Provider 503 | 503 | Báo Provider không khả dụng |
| Timeout hoặc Provider 504 | 504 | Báo hết thời gian chờ |
| HTTP lỗi khác từ Provider | 502 | Báo lỗi upstream, không trả stack trace |

Lỗi nghiệp vụ của endpoint trả JSON `{"message":"..."}`. Phản hồi do Spring Security tạo có thể không cùng cấu trúc. Khi dừng Provider, mã cụ thể phụ thuộc giai đoạn kết nối/discovery; phải lưu mã thực nhận và log, không sửa kết quả thành mã mong đợi.

## Giới hạn quy trình

Endpoint báo giá theo ngày là nghiệp vụ tính giá xuyên dịch vụ, chưa tạo Booking và chưa khóa lịch. Các API `/api/quotes` theo thời gian và `/api/bookings` thuộc luồng đặt chuyến riêng. Trình diễn báo giá không được gọi là đã đặt xe hoặc đã thanh toán.
