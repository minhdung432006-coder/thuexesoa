package com.example.api_gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.example.testsupport.TestKeys;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "spring.cloud.gateway.server.webflux.httpclient.response-timeout=700ms"
})
@Import(GatewayIntegrationTest.ErrorRoutes.class)
class GatewayIntegrationTest {
    private static final String TOKEN = TestKeys.token("42", "CUSTOMER");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private static final JsonMapper JSON = new JsonMapper();
    private static final AtomicReference<Seen> LAST = new AtomicReference<>();
    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final HttpServer AUTH = backend("auth");
    private static final HttpServer CARS = backend("cars");
    private static final HttpServer RENTAL = backend("rental");
    private record Seen(String service, String method, String path, String query, String authorization,
                        String idempotency, byte[] bytes) {}

    @LocalServerPort int port;

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry props) {
        props.add("app.jwt.public-key-location", () -> TestKeys.PUBLIC.toUri().toString());
        props.add("spring.cloud.discovery.client.simple.instances.auth-service[0].uri", () -> url(AUTH));
        props.add("spring.cloud.discovery.client.simple.instances.carmanage-service[0].uri", () -> url(CARS));
        props.add("spring.cloud.discovery.client.simple.instances.rental-service[0].uri", () -> url(RENTAL));
        props.add("spring.cloud.discovery.client.simple.instances.offline-service[0].uri", () -> {
            try (var socket = new ServerSocket(0)) { return "http://127.0.0.1:" + socket.getLocalPort(); }
            catch (Exception e) { throw new IllegalStateException(e); }
        });
    }

    @TestConfiguration
    static class ErrorRoutes {
        @Bean RouteLocator errorRoutes(RouteLocatorBuilder builder) {
            return builder.routes()
                    .route("missing-test", r -> r.path("/api/missing").uri("lb://missing-service"))
                    .route("offline-test", r -> r.path("/api/offline").uri("lb://offline-service"))
                    .build();
        }
    }

    @AfterAll static void stop() { AUTH.stop(0); CARS.stop(0); RENTAL.stop(0); }
    private static String url(HttpServer server) { return "http://127.0.0.1:" + server.getAddress().getPort(); }

    private static HttpServer backend(String name) {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/", exchange -> {
                CALLS.incrementAndGet();
                var uri = exchange.getRequestURI();
                var bytes = exchange.getRequestBody().readAllBytes();
                LAST.set(new Seen(name, exchange.getRequestMethod(), uri.getPath(), uri.getRawQuery(),
                        exchange.getRequestHeaders().getFirst("Authorization"),
                        exchange.getRequestHeaders().getFirst("Idempotency-Key"), bytes));
                if (uri.getPath().contains("slow")) {
                    try { Thread.sleep(1800); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                }
                int status = uri.getPath().endsWith("404") ? 404 : uri.getPath().endsWith("403") ? 403
                        : uri.getPath().endsWith("409") ? 409 : uri.getPath().endsWith("503") ? 503
                        : "days=0".equals(uri.getRawQuery()) ? 400 : 200;
                String response = "{\"service\":\"" + name + "\",\"message\":\"upstream\"}";
                if (uri.getPath().equals("/api/auth/login")) response = "{\"accessToken\":\"" + TOKEN + "\"}";
                if (uri.getPath().startsWith("/api/rentals/quote/") && status == 200)
                    response = "{\"carId\":2,\"days\":3,\"pricePerDay\":800000,\"totalPrice\":2400000}";
                var headers = exchange.getResponseHeaders();
                headers.set("Content-Type", "application/json");
                headers.set("X-Service-Instance", name + "-test");
                if (name.equals("rental")) headers.set("X-CarManage-Instance", "cars-test");
                if (uri.getPath().startsWith("/media/")) headers.set("Content-Type", "image/png");
                byte[] body = uri.getPath().startsWith("/media/") ? new byte[]{1, 2, 3, 4} : response.getBytes(StandardCharsets.UTF_8);
                try {
                    exchange.sendResponseHeaders(status, body.length);
                    exchange.getResponseBody().write(body);
                } finally { exchange.close(); }
            });
            server.start(); return server;
        } catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }

    private HttpResponse<String> send(String method, String path, String token, String body, String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(8));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (headers.length > 0) builder.headers(headers);
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void publicWebsiteAndVehicleReadRoutes() throws Exception {
        for (String path : List.of("/", "/dashboard.html", "/js/config.js", "/images/cars/vinfast-vf6.webp",
                "/api/cars", "/api/cars/2", "/api/car-catalog", "/api/locations/provinces")) {
            assertEquals(200, send("GET", path, null, null).statusCode(), path);
            assertEquals("cars", LAST.get().service()); assertEquals(path, LAST.get().path());
        }
        assertEquals(200, send("GET", "/api/availability?startsAt=2026-12-01", null, null).statusCode());
        assertEquals("rental", LAST.get().service());
    }

    @Test void loginThenUseReturnedTokenAcrossGateway() throws Exception {
        String credentials = "{\"username\":\"customer\",\"password\":\"test-only\"}";
        var login = send("POST", "/api/auth/login", null, credentials, "Content-Type", "application/json");
        assertEquals(200, login.statusCode()); assertEquals("auth", LAST.get().service());
        assertEquals(credentials, new String(LAST.get().bytes(), StandardCharsets.UTF_8));
        String token = JSON.readTree(login.body()).get("accessToken").asText();
        var quote = send("GET", "/api/rentals/quote/2?days=3", token, null);
        assertEquals(200, quote.statusCode()); assertEquals("rental", LAST.get().service());
        assertEquals("days=3", LAST.get().query()); assertEquals("Bearer " + token, LAST.get().authorization());
        assertEquals(2400000, JSON.readTree(quote.body()).get("totalPrice").asInt());
        assertEquals("cars-test", quote.headers().firstValue("X-CarManage-Instance").orElseThrow());
        assertEquals("api-gateway-8088", quote.headers().firstValue("X-Gateway-Instance").orElseThrow());
    }

    @Test void registrationAndProfilePreserveMethodsBodiesAndToken() throws Exception {
        assertEquals(200, send("POST", "/api/auth/register", null, "{\"role\":\"CUSTOMER\"}",
                "Content-Type", "application/json").statusCode());
        assertEquals(200, send("PUT", "/api/auth/me", TOKEN, "{\"fullName\":\"Nguyen Van A\"}",
                "Content-Type", "application/json").statusCode());
        assertEquals("auth", LAST.get().service()); assertEquals("PUT", LAST.get().method());
        assertEquals("Bearer " + TOKEN, LAST.get().authorization());
    }

    @Test void backendBusinessErrorsArePreserved() throws Exception {
        for (int status : List.of(403, 404, 409, 503)) {
            var response = send("GET", "/api/rentals/quote/" + status, TOKEN, null);
            assertEquals(status, response.statusCode()); assertTrue(response.body().contains("upstream"));
        }
        assertEquals(400, send("GET", "/api/rentals/quote/2?days=0", TOKEN, null).statusCode());
    }

    @Test void bookingRequestsKeepIdempotencyHeaderAndBody() throws Exception {
        var r = send("POST", "/api/bookings", TOKEN, "{\"carId\":2}",
                "Content-Type", "application/json", "Idempotency-Key", "gateway-booking-123");
        assertEquals(200, r.statusCode()); assertEquals("rental", LAST.get().service());
        assertEquals("gateway-booking-123", LAST.get().idempotency());
        assertEquals("{\"carId\":2}", new String(LAST.get().bytes(), StandardCharsets.UTF_8));
    }

    @Test void allRentalAndAccountManagementPathsReachCorrectService() throws Exception {
        for (String path : List.of("/api/quotes?carId=2", "/api/bookings/1/payment-instructions", "/api/owner/payment-settings")) {
            assertEquals(200, send("GET", path, TOKEN, null).statusCode()); assertEquals("rental", LAST.get().service());
        }
        assertEquals(200, send("GET", "/api/admin/accounts", TOKEN, null).statusCode());
        assertEquals("auth", LAST.get().service());
    }

    @Test void fileUploadAndBinaryDownloadAreForwarded() throws Exception {
        String multipart = "--boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"car.png\"\r\nContent-Type: image/png\r\n\r\nimagebytes\r\n--boundary--\r\n";
        assertEquals(200, send("POST", "/api/car-media", TOKEN, multipart,
                "Content-Type", "multipart/form-data; boundary=boundary").statusCode());
        assertEquals(multipart, new String(LAST.get().bytes(), StandardCharsets.UTF_8));
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/media/car-image")).GET().build();
        var result = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, result.statusCode()); assertArrayEquals(new byte[]{1,2,3,4}, result.body());
        assertTrue(result.headers().firstValue("Content-Type").orElseThrow().startsWith("image/png"));
    }

    @Test void protectedEndpointsRejectMissingTokenWithoutCallingBackend() throws Exception {
        int before = CALLS.get();
        for (String path : List.of("/api/rentals/quote/2?days=3", "/api/auth/me", "/api/admin/accounts", "/api/bookings")) {
            assertEquals(401, send("GET", path, null, null).statusCode());
        }
        assertEquals(401, send("POST", "/api/cars", null, "{}").statusCode());
        assertEquals(before, CALLS.get());
    }

    @Test void invalidExpiredWrongIssuerAndWrongAudienceTokensAreRejected() throws Exception {
        for (String token : List.of("not-a-jwt", TOKEN.substring(0, TOKEN.lastIndexOf('.') + 1) + "invalid",
                TestKeys.token("42", "CUSTOMER", "https://ptpmhdv.local/auth", "rental-api", -120),
                TestKeys.token("42", "CUSTOMER", "https://other.invalid", "rental-api", 900),
                TestKeys.token("42", "CUSTOMER", "https://ptpmhdv.local/auth", "other-api", 900),
                TestKeys.token("", "CUSTOMER"))) {
            assertEquals(401, send("GET", "/api/rentals/quote/2?days=3", token, null).statusCode());
        }
    }

    @Test void unknownApiDoesNotFallThroughToWebsite() throws Exception {
        int before = CALLS.get();
        assertEquals(404, send("GET", "/api/unknown", TOKEN, null).statusCode());
        assertEquals(before, CALLS.get());
    }

    @Test void noServiceInstanceReturnsControlled503() throws Exception {
        var response = send("GET", "/api/missing", TOKEN, null);
        assertEquals(503, response.statusCode()); assertTrue(response.body().contains("message"));
        assertFalse(response.body().contains("stackTrace"));
    }

    @Test void refusedConnectionReturnsControlled503() throws Exception {
        var response = send("GET", "/api/offline", TOKEN, null);
        assertEquals(503, response.statusCode()); assertTrue(response.body().contains("message"));
    }

    @Test void slowBackendReturnsControlled504() throws Exception {
        var response = send("GET", "/api/rentals/quote/slow", TOKEN, null);
        assertEquals(504, response.statusCode()); assertTrue(response.body().contains("message"));
    }

    @Test void allowedCorsPreflightIncludesAuthorizationAndIdempotency() throws Exception {
        var r = send("OPTIONS", "/api/bookings", null, null, "Origin", "http://localhost:8080",
                "Access-Control-Request-Method", "POST", "Access-Control-Request-Headers", "authorization,idempotency-key,content-type");
        assertEquals(200, r.statusCode());
        assertEquals("http://localhost:8080", r.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
        assertEquals(403, send("OPTIONS", "/api/bookings", null, null, "Origin", "https://untrusted.invalid",
                "Access-Control-Request-Method", "POST").statusCode());
    }

    @Test void gatewayOwnHealthDoesNotDependOnUpstreams() throws Exception {
        var result = send("GET", "/actuator/health", null, null);
        assertEquals(200, result.statusCode()); assertEquals("UP", JSON.readTree(result.body()).get("status").asText());
        assertEquals("api-gateway-8088", result.headers().firstValue("X-Gateway-Instance").orElseThrow());
    }
}
