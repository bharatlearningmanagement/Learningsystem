package com.sourcecode.exam.api_gateway.filter;


import com.sourcecode.exam.api_gateway.config.ErrorResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginRateLimitFilter implements WebFilter, Ordered {

    private static final long WINDOW_MS = 60_000;

    private final int maxPerMinute;
    private final ConcurrentHashMap<String, long[]> counters = new ConcurrentHashMap<>();

    public LoginRateLimitFilter(@Value("${app.rate-limit.login-per-minute}") int maxPerMinute) {
        this.maxPerMinute = maxPerMinute;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;   // runs before Spring Security
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        boolean isLogin = exchange.getRequest().getMethod() == HttpMethod.POST
                && "/api/auth/login".equals(exchange.getRequest().getPath().value());
        if (!isLogin) {
            return chain.filter(exchange);
        }

        String ip = exchange.getRequest().getRemoteAddress() != null
                ? exchange.getRequest().getRemoteAddress().getAddress().getHostAddress()
                : "unknown";
        long now = System.currentTimeMillis();

        if (counters.size() > 10_000) {
            counters.clear();                      // simple protection against memory growth
        }
        long[] entry = counters.compute(ip, (k, v) -> {
            if (v == null || now - v[0] > WINDOW_MS) {
                return new long[]{now, 1};
            }
            v[1]++;
            return v;
        });

        if (entry[1] > maxPerMinute) {
            exchange.getResponse().getHeaders().set("Retry-After", "60");
            return ErrorResponses.write(exchange, HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMITED", "Too many login attempts. Try again in a minute.");
        }
        return chain.filter(exchange);
    }
}