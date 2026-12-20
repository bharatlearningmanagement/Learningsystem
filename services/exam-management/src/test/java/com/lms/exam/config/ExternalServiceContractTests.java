package com.lms.exam.config;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExternalServiceContractTests {
    private HttpServer server;
    private final AtomicReference<String> response = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private String baseUrl;

    @BeforeEach
    void startHttpStub() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            String body = response.get();
            int status = body == null ? 404 : responseStatus.get();
            byte[] bytes = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopHttpStub() {
        server.stop(0);
    }

    @Test
    void userServiceEligibilityContractHandlesEligibleMissingAndBadGatewayResponses() {
        UUID candidateId = UUID.randomUUID();
        CandidateEligibilityVerifier verifier =
                new UserServiceConfiguration().candidateEligibilityVerifier(baseUrl);

        response.set("{\"candidateId\":\"" + candidateId + "\",\"eligible\":true}");
        responseStatus.set(200);
        assertThat(verifier.isEligible(candidateId)).isTrue();
        assertThat(path.get()).isEqualTo("/api/v1/candidates/" + candidateId + "/eligibility");

        response.set(null);
        assertThat(verifier.isEligible(candidateId)).isFalse();

        response.set("{\"error\":\"unavailable\"}");
        responseStatus.set(502);
        assertThatThrownBy(() -> verifier.isEligible(candidateId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Candidate eligibility could not be verified");
    }

    @Test
    void questionBankPublicationContractRequiresPublishableQuestionAndAnswerKey() {
        UUID questionId = UUID.randomUUID();
        QuestionPublicationVerifier verifier =
                new UserServiceConfiguration().questionPublicationVerifier(baseUrl);

        response.set("{\"questionVersionId\":\"" + questionId
                + "\",\"publishable\":true,\"answerKeyAvailable\":true}");
        responseStatus.set(200);
        assertThat(verifier.isPublishableWithAnswerKey(questionId)).isTrue();
        assertThat(path.get()).isEqualTo(
                "/api/v1/question-versions/" + questionId + "/publication-validation");

        response.set("{\"publishable\":true,\"answerKeyAvailable\":false}");
        assertThat(verifier.isPublishableWithAnswerKey(questionId)).isFalse();

        response.set(null);
        assertThatThrownBy(() -> verifier.isPublishableWithAnswerKey(questionId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Question version could not be validated");
    }

    @Test
    void missingExternalServiceConfigurationFailsClosed() {
        UUID id = UUID.randomUUID();
        CandidateEligibilityVerifier candidateVerifier =
                new UserServiceConfiguration().candidateEligibilityVerifier("");
        QuestionPublicationVerifier questionVerifier =
                new UserServiceConfiguration().questionPublicationVerifier("");

        assertThatThrownBy(() -> candidateVerifier.isEligible(id))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("USER_SERVICE_BASE_URL is not configured");
        assertThatThrownBy(() -> questionVerifier.isPublishableWithAnswerKey(id))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("QUESTION_BANK_BASE_URL is not configured");
    }

    @Test
    void jwtDecoderVerifiesAuthServiceHmacSignatureAndExpiry() throws Exception {
        String secret = "unit-test-shared-auth-gateway-secret";
        JwtDecoder decoder = new SecurityConfiguration().jwtDecoder(secret);

        assertThat(decoder.decode(signedToken(secret, Instant.now().plusSeconds(60))))
                .extracting(jwt -> jwt.getClaimAsString("role"))
                .isEqualTo("STUDENT");
        assertThatThrownBy(() -> decoder.decode(signedToken(
                "different-test-secret-that-is-long-enough", Instant.now().plusSeconds(60))))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> decoder.decode(signedToken(secret, Instant.now().minusSeconds(60))))
                .isInstanceOf(RuntimeException.class);
    }

    private String signedToken(String secret, Instant expiresAt) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .claim("role", "STUDENT")
                .claim("sid", UUID.randomUUID().toString())
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(expiresAt))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
}
