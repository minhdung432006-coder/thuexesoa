package com.example.api_gateway;

import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Configuration
public class GatewaySecurity {
    @Bean
    ReactiveJwtDecoder jwtDecoder(@Value("${app.jwt.public-key-location}") Resource resource,
                                  @Value("${app.jwt.issuer}") String issuer) throws Exception {
        RSAPublicKey key;
        try (var in = resource.getInputStream()) { key = RsaKeyConverters.x509().convert(in); }
        var decoder = NimbusReactiveJwtDecoder.withPublicKey(key).build();
        Set<String> audiences = Set.of("auth-api", "carmanage-api", "rental-api");
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>("aud",
                values -> values != null && values.stream().anyMatch(audiences::contains));
        OAuth2TokenValidator<Jwt> required = jwt -> jwt.getExpiresAt() != null
                && jwt.getSubject() != null && !jwt.getSubject().isBlank()
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), audience, required));
        return decoder;
    }

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .cors(cors -> cors.configurationSource(corsSource()))
                .authorizeExchange(auth -> auth
                        .pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
                        .pathMatchers(HttpMethod.GET, "/", "/index.html", "/dashboard.html", "/css/**", "/js/**",
                                "/images/**", "/media/**", "/favicon.ico", "/api/car-catalog",
                                "/api/locations/provinces", "/api/cars", "/api/cars/**", "/api/availability").permitAll()
                        .pathMatchers("/api/**").authenticated()
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> {})
                        .authenticationEntryPoint((exchange, error) -> unauthorized(exchange)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((exchange, error) -> unauthorized(exchange))
                        .accessDeniedHandler((exchange, error) -> json(exchange, HttpStatus.FORBIDDEN,
                                "{\"message\":\"Không có quyền truy cập\"}")))
                .build();
    }

    private UrlBasedCorsConfigurationSource corsSource() {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:8088", "http://127.0.0.1:8088",
                "http://localhost:8080", "http://127.0.0.1:8080", "http://localhost:8090", "http://127.0.0.1:8090"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        config.setExposedHeaders(List.of("X-Gateway-Instance", "X-Service-Instance", "X-CarManage-Instance", "Location"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        exchange.getResponse().getHeaders().set("WWW-Authenticate", "Bearer");
        return json(exchange, HttpStatus.UNAUTHORIZED, "{\"message\":\"Cần đăng nhập hoặc mã truy cập không hợp lệ\"}");
    }

    static Mono<Void> json(ServerWebExchange exchange, HttpStatus status, String body) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().setCacheControl("no-store");
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }
}
