package com.sourcecode.exam.api_gateway.filter;


import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class RequestIdFilter implements WebFilter, Ordered {

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String incoming = exchange.getRequest().getHeaders().getFirst("X-Request-Id");
        // accept only a safe format, so nobody can inject text into the logs
        final String id = (incoming != null && incoming.matches("[A-Za-z0-9-]{8,64}"))
                ? incoming : UUID.randomUUID().toString();

        exchange.getAttributes().put("requestId", id);
        exchange.getResponse().getHeaders().set("X-Request-Id", id);

        ServerWebExchange mutated = exchange.mutate()
                .request(r -> r.header("X-Request-Id", id))
                .build();
        return chain.filter(mutated);
    }
}