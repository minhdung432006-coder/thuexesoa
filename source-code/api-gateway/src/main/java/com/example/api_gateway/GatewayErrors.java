package com.example.api_gateway;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.TimeoutException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Component
@Order(-2)
public class GatewayErrors implements WebExceptionHandler {
    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) return Mono.error(error);
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException || cause instanceof SocketTimeoutException
                    || cause instanceof io.netty.handler.timeout.ReadTimeoutException) {
                return GatewaySecurity.json(exchange, HttpStatus.GATEWAY_TIMEOUT,
                        "{\"message\":\"Hết thời gian chờ dịch vụ phản hồi\"}");
            }
            if (cause instanceof ConnectException || cause instanceof UnknownHostException
                    || cause instanceof reactor.netty.http.client.PrematureCloseException) {
                return unavailable(exchange);
            }
        }
        if (error instanceof ResponseStatusException status && status.getStatusCode().value() == 503) {
            return unavailable(exchange);
        }
        if (error instanceof ResponseStatusException status && status.getStatusCode().value() == 504) {
            return GatewaySecurity.json(exchange, HttpStatus.GATEWAY_TIMEOUT,
                    "{\"message\":\"Hết thời gian chờ dịch vụ phản hồi\"}");
        }
        return Mono.error(error);
    }

    private Mono<Void> unavailable(ServerWebExchange exchange) {
        return GatewaySecurity.json(exchange, HttpStatus.SERVICE_UNAVAILABLE,
                "{\"message\":\"Dịch vụ đang tạm thời không khả dụng. Vui lòng thử lại\"}");
    }
}
