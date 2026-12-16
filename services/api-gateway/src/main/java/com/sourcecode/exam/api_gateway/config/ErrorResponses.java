package com.sourcecode.exam.api_gateway.config;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

public final class ErrorResponses {

    private ErrorResponses() {}

    public static Mono<Void> write(ServerWebExchange exchange, HttpStatus status,
                                   String code, String detail) {
        ServerHttpResponse res = exchange.getResponse();
        if (res.isCommitted()) {
            return Mono.empty();
        }
        Object requestId = exchange.getAttribute("requestId");
        String json = """
                {"title":"%s","status":%d,"detail":"%s","code":"%s","traceId":%s,"timestamp":"%s"}"""
                .formatted(status.getReasonPhrase(), status.value(), detail, code,
                        requestId == null ? "null" : "\"" + requestId + "\"",
                        Instant.now());
        res.setStatusCode(status);
        res.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return res.writeWith(Mono.just(
                res.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8))));
    }
}