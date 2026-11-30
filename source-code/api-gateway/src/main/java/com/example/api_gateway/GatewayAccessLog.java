package com.example.api_gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayAccessLog implements WebFilter {
    private static final Logger log = LoggerFactory.getLogger(GatewayAccessLog.class);
    private final String instance;

    public GatewayAccessLog(@Value("${eureka.instance.instance-id}") String instance) { this.instance = instance; }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long start = System.nanoTime();
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set("X-Gateway-Instance", instance);
            log.info("Gateway method={} path={} status={} elapsedMs={}", exchange.getRequest().getMethod(),
                    exchange.getRequest().getPath().value(), exchange.getResponse().getStatusCode(),
                    (System.nanoTime() - start) / 1_000_000);
            return Mono.empty();
        });
        return chain.filter(exchange);
    }
}
