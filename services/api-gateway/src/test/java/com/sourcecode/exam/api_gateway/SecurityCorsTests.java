package com.sourcecode.exam.api_gateway;

import com.sourcecode.exam.api_gateway.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.reactive.DefaultCorsProcessor;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityCorsTests {
    @Test
    void examUpdatePreflightAllowsIfMatchWithoutAllowingOtherOrigins() {
        var source = new SecurityConfig().corsConfigurationSource("http://localhost:5173");
        var request = MockServerHttpRequest.options("http://localhost:8080/api/v1/exams/123")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type,if-match")
                .build();
        var exchange = MockServerWebExchange.from(request);

        assertThat(new DefaultCorsProcessor().process(source.getCorsConfiguration(exchange), exchange)).isTrue();
        assertThat(exchange.getResponse().getHeaders().getAccessControlAllowOrigin())
                .isEqualTo("http://localhost:5173");
        assertThat(exchange.getResponse().getHeaders().getAccessControlAllowMethods()).contains(HttpMethod.PUT);
        assertThat(exchange.getResponse().getHeaders().getAccessControlAllowHeaders())
                .containsExactlyInAnyOrder("authorization", "content-type", "if-match");

        var untrusted = MockServerWebExchange.from(MockServerHttpRequest.options("http://localhost:8080/api/v1/exams/123")
                .header(HttpHeaders.ORIGIN, "http://untrusted.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "PUT")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "if-match")
                .build());
        assertThat(new DefaultCorsProcessor().process(source.getCorsConfiguration(untrusted), untrusted)).isFalse();
    }
}
