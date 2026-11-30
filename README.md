# VELODRIVE – HỆ THỐNG CHO THUÊ XE TỰ LÁI

## 1. Giới thiệu đề tài

- Đại học Công nghiệp Hà Nội
- Trường Công nghệ thông tin và Truyền Thông
- Học phần: Phát triển phần mềm hướng dịch vụ
- Đề tài: Xây dựng và phát triển hệ thống cho thuê xe tự lái theo kiến trúc hướng dịch vụ
- Giảng viên hướng dẫn: TS. Hoàng Quang Huy
- Nhóm thực hiện: Nhóm 8

## 2. Thành viên nhóm

| STT | Họ và tên | Mã sinh viên |
|---|---|---|
| 1 | Nguyễn Minh Dũng | 2024609803 |
| 2 | Phạm Chí Hiếu | 2024608723 |
| 3 | Nguyễn Anh Vũ | 2024608012 |

## 3. Tổng quan hệ thống

VeloDrive là hệ thống cho thuê xe tự lái được xây dựng
theo kiến trúc hướng dịch vụ (Microservices).

Hệ thống hỗ trợ khách hàng tìm kiếm xe, xem thông tin xe,
nhận báo giá và thực hiện nghiệp vụ thuê xe. Chủ xe có thể
đăng xe, quản lý thông tin xe, giá thuê và yêu cầu thuê xe.

Các dịch vụ được phân chia độc lập, giao tiếp thông qua
REST API, tích hợp API Gateway và Eureka Service Registry.

## 4. Công nghệ sử dụng

| Công nghệ | Vai trò |
|---|---|
| Java 21 | Ngôn ngữ lập trình |
| Spring Boot | Phát triển các dịch vụ |
| Spring Cloud Gateway | Cổng giao tiếp tập trung |
| Netflix Eureka | Đăng ký và khám phá dịch vụ |
| OpenFeign | Giao tiếp liên dịch vụ |
| Spring Security | Xác thực và phân quyền |
| JWT | Xác thực người dùng |
| PostgreSQL 17 | Quản lý cơ sở dữ liệu |
| Spring Data JPA | Truy cập cơ sở dữ liệu |
| HTML, CSS, JavaScript | Xây dựng giao diện |
| Maven | Quản lý và đóng gói dự án |
| Docker | Đóng gói ứng dụng |
| Docker Compose | Triển khai hệ thống |
| Postman | Kiểm thử REST API |
| Spring Boot Actuator | Giám sát sức khỏe dịch vụ |

## 5. Kiến trúc hệ thống

### 5.1. Kiến trúc tích hợp dịch vụ

![Integration Architecture](docs/architecture/integration-architecture.png)

### 5.2. Kiến trúc triển khai

![Deployment Architecture](docs/architecture/deployment-architecture.png)

### 5.3. Các dịch vụ trong hệ thống

| Dịch vụ | Cổng | Chức năng |
|---|---|---|
| API Gateway | 8088 | Tiếp nhận và định tuyến yêu cầu |
| Eureka Server | 8761 | Đăng ký và khám phá dịch vụ |
| Auth Service | 8082 | Quản lý tài khoản và xác thực |
| CarManage Service | 8080 | Quản lý xe và thông tin xe |
| Rental Service | 8081 | Báo giá và quản lý thuê xe |

Hệ thống sử dụng ba cơ sở dữ liệu PostgreSQL độc lập:

- auth_db: Quản lý dữ liệu tài khoản.
- carmanage_db: Quản lý dữ liệu xe.
- rental_db: Quản lý dữ liệu thuê xe.

## 6. Chức năng chính

### 6.1. Khách hàng

- Đăng ký và đăng nhập tài khoản.
- Tìm kiếm và xem thông tin xe.
- Xem giá thuê xe.
- Nhận báo giá theo số ngày thuê.
- Đặt xe và quản lý chuyến thuê.
- Quản lý thông tin cá nhân.

### 6.2. Chủ xe

- Đăng xe cho thuê.
- Quản lý thông tin xe.
- Cập nhật giá thuê và hình ảnh xe.
- Quản lý trạng thái xe.
- Quản lý yêu cầu thuê xe.

### 6.3. Quản trị viên

- Quản lý tài khoản người dùng.
- Thực hiện các chức năng quản trị theo quyền được cấp.

## 7. Cấu trúc thư mục

```text
thuexesoa/
├── source-code/
│   ├── .mvn/
│   ├── eureka-server/
│   ├── api-gateway/
│   ├── auth-service/
│   ├── carmanage-service/
│   ├── rental-service/
│   ├── pom.xml
│   ├── mvnw
│   └── mvnw.cmd
├── docs/
│   ├── report.pdf
│   ├── architecture/
│   ├── api/
│   └── testing/
├── postman/
├── scripts/
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

## 8. Hướng dẫn cài đặt và triển khai

### 8.1. Yêu cầu môi trường

- Docker Desktop.
- Docker Compose.
- Git.
- Java Development Kit 21 (nếu chạy hoặc kiểm thử bằng Maven).
- Postman (để kiểm thử API).

### 8.2. Tải mã nguồn

```bash
git clone https://github.com/minhdung432006-coder/thuexesoa.git
cd thuexesoa
```

### 8.3. Khởi tạo cấu hình môi trường

Mở PowerShell tại thư mục gốc của dự án.

```powershell
.\scripts\00a_setup_local.cmd
```

Script thiết lập cấu hình môi trường, mật khẩu cơ sở dữ liệu
và khóa JWT dành riêng cho máy triển khai.

### 8.4. Khởi động hệ thống

```bash
docker compose up -d --build
```

### 8.5. Kiểm tra trạng thái các container

```bash
docker compose ps
```

### 8.6. Truy cập hệ thống

| Thành phần | Địa chỉ truy cập |
|---|---|
| Website VeloDrive | http://localhost:8088 |
| Eureka Dashboard | http://localhost:8761 |
| API Gateway Health | http://localhost:8088/actuator/health |
| Auth Service Health | http://localhost:8082/actuator/health |
| CarManage Service Health | http://localhost:8080/actuator/health |
| Rental Service Health | http://localhost:8081/actuator/health |

### 8.7. Dừng hệ thống

```bash
docker compose down
```

## 9. Tích hợp dịch vụ

Rental Service đóng vai trò Consumer, gọi CarManage Service
đóng vai trò Provider để lấy thông tin xe và đơn giá thuê.

Các dịch vụ được khám phá thông qua Eureka và giao tiếp
bằng OpenFeign.

API báo giá:

```http
GET /api/rentals/quote/2?days=3
```

Địa chỉ truy cập thông qua API Gateway:

```text
http://localhost:8088/api/rentals/quote/2?days=3
```

Yêu cầu cần có JWT hợp lệ và xe tương ứng phải tồn tại,
đủ điều kiện cho thuê.

Ví dụ kết quả báo giá:

```json
{
  "carId": 2,
  "carName": "Toyota Vios",
  "days": 3,
  "pricePerDay": 800000.00,
  "totalPrice": 2400000.00,
  "currency": "VND"
}
```

## 10. Kiểm thử hệ thống

Các nội dung kiểm thử bao gồm:

- Kiểm thử tích hợp dịch vụ.
- Kiểm thử đăng ký và khám phá dịch vụ.
- Kiểm thử định tuyến qua API Gateway.
- Kiểm thử xác thực và phân quyền.
- Kiểm thử đầu vào không hợp lệ.
- Kiểm thử khi không tìm thấy xe.
- Kiểm thử khi dịch vụ cung cấp ngừng hoạt động.
- Kiểm thử khả năng phục hồi dịch vụ.
- Kiểm thử tính bền vững của dữ liệu.
- Kiểm tra sức khỏe và nhật ký hệ thống.

### Các mã trạng thái HTTP

| Mã HTTP | Ý nghĩa |
|---|---|
| 200 | Yêu cầu thành công |
| 400 | Dữ liệu đầu vào không hợp lệ |
| 401 | Chưa xác thực |
| 403 | Không có quyền truy cập |
| 404 | Không tìm thấy tài nguyên |
| 409 | Xung đột trạng thái nghiệp vụ |
| 502 | Phản hồi từ dịch vụ cung cấp không hợp lệ |
| 503 | Dịch vụ không khả dụng |
| 504 | Hết thời gian chờ phản hồi |

## 11. Vận hành hệ thống

### Xem nhật ký API Gateway

```bash
docker compose logs --tail=30 api-gateway
```

### Xem nhật ký Rental Service

```bash
docker compose logs --tail=30 rental-service
```

### Kiểm thử sự cố dịch vụ cung cấp

```bash
docker compose --profile balance stop carmanage-service carmanage-replica
```

### Khôi phục dịch vụ

```bash
docker compose start carmanage-service
```

### Khởi động lại cơ sở dữ liệu xe

```bash
docker compose restart car-db
```

Dữ liệu được lưu trữ trong Docker Volume để duy trì
qua các lần khởi động lại hệ thống.

## 12. Tài liệu dự án

- Báo cáo: [Report](docs/report.pdf)
- Sơ đồ tích hợp: [Integration Architecture](docs/architecture/integration-architecture.png)
- Sơ đồ triển khai: [Deployment Architecture](docs/architecture/deployment-architecture.png)
- Tài liệu API: [API Contract](docs/api/)
- Tài liệu kiểm thử: [Testing](docs/testing/)
- Bộ kiểm thử Postman: [Postman](postman/)

## 13. Bảo mật cấu hình

Các tệp chứa mật khẩu, khóa JWT và cấu hình cá nhân
không được công khai trên GitHub.

Tệp .env.example cung cấp mẫu cấu hình môi trường.
Các thông tin bảo mật được khởi tạo riêng khi triển khai.

## 14. Kết luận

Hệ thống VeloDrive áp dụng kiến trúc hướng dịch vụ,
tích hợp API Gateway, Service Registry, giao tiếp liên
dịch vụ, cơ sở dữ liệu độc lập và triển khai bằng Docker.

Dự án phục vụ mục đích học tập, nghiên cứu và thực hành
học phần Phát triển phần mềm hướng dịch vụ.

---

**Nhóm 8 – Trường Công nghệ thông tin và Truyền Thông – Đại học Công nghiệp Hà Nội – 2026**
