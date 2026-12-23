package com.sourcecode.exam.api_gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.webflux.autoconfigure.WebFluxProperties;
import org.springframework.cloud.gateway.handler.predicate.PathRoutePredicateFactory;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.util.Arrays;
import java.util.function.Predicate;
import org.springframework.web.server.ServerWebExchange;

import static org.assertj.core.api.Assertions.assertThat;

class ExaminationRouteTests {
    @Test
    void examinationRouteMatchesCandidateEndpointsAndExistingExamRoutes() throws Exception {
        PropertySource<?> properties = new YamlPropertySourceLoader()
                .load("gateway", new ClassPathResource("application.yaml")).get(0);
        String prefix = "spring.cloud.gateway.server.webflux.routes[";
        String pathPredicate = null;
        for (int i = 0; properties.containsProperty(prefix + i + "].id"); i++) {
            if ("examination-management-service".equals(properties.getProperty(prefix + i + "].id"))) {
                pathPredicate = (String) properties.getProperty(prefix + i + "].predicates[0]");
                break;
            }
        }
        assertThat(pathPredicate).startsWith("Path=");
        var config = new PathRoutePredicateFactory.Config()
                .setPatterns(Arrays.asList(pathPredicate.substring("Path=".length()).split(",")));
        Predicate<ServerWebExchange> matches = new PathRoutePredicateFactory(new WebFluxProperties()).apply(config);

        assertThat(matches.test(exchange("/api/v1/candidate/exams"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/candidate/exams/attempts"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/candidate/exams/attempts/123/submit"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/exams/123"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/exam-categories/123"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/question-bank/versions"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/enrollment-catalog/institutions"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/enrollment-catalog/institutions/123/courses"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/enrollments"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/enrollments/123/submit"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/admin/enrollments/pending"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/academic/universities"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/academic/universities/active-branding"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/tenant/my-universities"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/tenant/roles"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/tenant/permissions"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/platform/tenants"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/question-paper-blueprints"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/question-paper-blueprints/123/approve"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/student/examinations/descriptive-answers"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/proctoring/evidence"))).isTrue();
        assertThat(matches.test(exchange("/api/v1/candidate/unrelated"))).isFalse();
    }

    private ServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
    }
}
