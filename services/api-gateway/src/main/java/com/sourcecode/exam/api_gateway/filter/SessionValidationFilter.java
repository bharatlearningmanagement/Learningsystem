package com.sourcecode.exam.api_gateway.filter;

import com.sourcecode.exam.api_gateway.config.ErrorResponses;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Optional;

public class SessionValidationFilter implements WebFilter {

    private final ReactiveStringRedisTemplate redis;
    private final Duration idleTimeout;

    public SessionValidationFilter(ReactiveStringRedisTemplate redis, Duration idleTimeout) {
        this.redis = redis;
        this.idleTimeout = idleTimeout;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // Optional avoids the classic bug where switchIfEmpty runs the chain twice
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(a -> a instanceof JwtAuthenticationToken)
                .map(a -> Optional.of((JwtAuthenticationToken) a))
                .defaultIfEmpty(Optional.empty())
                .flatMap(opt -> opt.isEmpty()
                        ? chain.filter(exchange)
                        : validate(opt.get(), exchange, chain));
    }

    private Mono<Void> validate(JwtAuthenticationToken auth, ServerWebExchange ex, WebFilterChain chain) {
        String userId = auth.getToken().getSubject();
        String sid = auth.getToken().getClaimAsString("sid");
        String key = "session:" + userId;
        String path = ex.getRequest().getPath().value();
        boolean post = ex.getRequest().getMethod() == HttpMethod.POST;

        return redis.opsForValue().get(key)
                .defaultIfEmpty("")
                .flatMap(current -> {
                    if (current.isEmpty()) {
                        return ErrorResponses.write(ex, HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED",
                                "Your session has expired. Please log in again.");
                    }
                    if (sid == null || !sid.equals(current)) {
                        return ErrorResponses.write(ex, HttpStatus.UNAUTHORIZED, "SESSION_REPLACED",
                                "This session is no longer active. Please log in again.");
                    }
                    // Only the CURRENT session can log out, so an old token cannot end a newer one
                    if (post && "/api/auth/logout".equals(path)) {
                        return redis.delete(key).then(Mono.defer(() -> noContent(ex)));
                    }
                    // Every valid request extends the session
                    Mono<Boolean> refresh = redis.expire(key, idleTimeout);
                    if (post && "/api/auth/heartbeat".equals(path)) {
                        return refresh.then(Mono.defer(() -> noContent(ex)));
                    }
                    return refresh.then(chain.filter(ex));
                });
    }

    private Mono<Void> noContent(ServerWebExchange ex) {
        ex.getResponse().setStatusCode(HttpStatus.NO_CONTENT);
        return ex.getResponse().setComplete();
    }
}