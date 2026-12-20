package com.lms.exam.config;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.CandidateGroupMemberProvider;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.lms.exam.service.QuestionBankQuestionProvider;
import com.lms.exam.service.QuestionGrader;
import com.lms.exam.domain.QuestionDifficulty;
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
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.web.client.RestClient;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExternalServiceContractTests {
    private HttpServer server;
    private final AtomicReference<String> response = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> query = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private String baseUrl;

    private RestClient.Builder clientBuilder() {
        return new UserServiceConfiguration()
                .examRestClientBuilder(Duration.ofSeconds(2), Duration.ofSeconds(5));
    }

    @BeforeEach
    void startHttpStub() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            query.set(exchange.getRequestURI().getQuery());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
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
                new UserServiceConfiguration().candidateEligibilityVerifier(baseUrl, clientBuilder());

        response.set("{\"candidateId\":\"" + candidateId + "\",\"eligible\":true}");
        responseStatus.set(200);
        assertThat(verifier.isEligible(candidateId, "manager-token")).isTrue();
        assertThat(path.get()).isEqualTo("/auth/candidates/" + candidateId + "/eligibility");
        assertThat(authorization.get()).isEqualTo("Bearer manager-token");

        response.set(null);
        assertThat(verifier.isEligible(candidateId, "manager-token")).isFalse();

        response.set("{\"error\":\"unavailable\"}");
        responseStatus.set(502);
        assertThatThrownBy(() -> verifier.isEligible(candidateId, "manager-token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Candidate eligibility could not be verified");
    }

    @Test
    void questionBankPublicationContractRequiresPublishableQuestionAndAnswerKey() {
        UUID questionId = UUID.randomUUID();
        QuestionPublicationVerifier verifier =
                new UserServiceConfiguration().questionPublicationVerifier(baseUrl, clientBuilder());

        response.set("{\"questionVersionId\":\"" + questionId
                + "\",\"publishable\":true,\"answerKeyAvailable\":true}");
        responseStatus.set(200);
        assertThat(verifier.isPublishableWithAnswerKey(questionId)).isTrue();
        assertThat(path.get()).isEqualTo(
                "/api/v1/question-versions/" + questionId + "/publication-validation");

        response.set("{\"questionVersionId\":\"" + questionId
                + "\",\"publishable\":true,\"answerKeyAvailable\":false}");
        assertThat(verifier.isPublishableWithAnswerKey(questionId)).isFalse();

        response.set(null);
        assertThatThrownBy(() -> verifier.isPublishableWithAnswerKey(questionId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Question version could not be validated");
    }

    @Test
    void questionBankGradingContractForwardsCandidateAnswersAndParsesScores() {
        UUID questionId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        response.set("""
                {"items":[{"questionVersionId":"%s","awardedMarks":1.5}]
                """.formatted(questionId) + "}");

        QuestionGrader grader = new QuestionBankGradingConfiguration()
                .questionGrader(baseUrl, "/api/v1/question-attempts/grade", clientBuilder());
        var grades = grader.grade(examId, candidateId, attemptId,
                List.of(new QuestionGrader.Answer(
                        questionId, "A",
                        new BigDecimal("2.0"), new BigDecimal("0.5"))),
                "candidate-token");

        assertThat(path.get()).isEqualTo("/api/v1/question-attempts/grade");
        assertThat(authorization.get()).startsWith("Bearer ").endsWith("-token");
        assertThat(grades).containsExactly(new QuestionGrader.GradeResult(
                questionId, new BigDecimal("1.5")));
    }

    @Test
    void questionBankSearchForwardsFiltersAndValidatesReturnedVersions() {
        UUID questionId = UUID.randomUUID();
        QuestionBankQuestionProvider provider =
                new UserServiceConfiguration().questionBankQuestionProvider(baseUrl, clientBuilder());
        response.set("""
                {"content":[{"questionVersionId":"%s","difficulty":"HARD","questionType":"CODING"}]}
                """.formatted(questionId));

        assertThat(provider.search(new QuestionBankQuestionProvider.Filter(
                QuestionDifficulty.HARD, UUID.randomUUID(), "CODING", 25), "manager-token"))
                .containsExactly(new QuestionBankQuestionProvider.Question(
                        questionId, QuestionDifficulty.HARD, "CODING"));
        assertThat(path.get()).isEqualTo("/api/v1/question-versions/search");
        assertThat(query.get()).contains("difficulty=HARD", "categoryId=", "questionType=CODING", "size=25");
        assertThat(authorization.get()).startsWith("Bearer ").endsWith("-token");

        response.set("{\"content\":[{\"id\":\"not-a-uuid\"}]}");
        assertThatThrownBy(() -> provider.search(
                new QuestionBankQuestionProvider.Filter(null, null, null, 10), "manager-token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("invalid question metadata");
    }

    @Test
    void candidateQuestionContractReturnsOptionsWithoutAnswerMetadata() {
        UUID questionId = UUID.randomUUID();
        CandidateQuestionContentProvider provider =
                new UserServiceConfiguration().candidateQuestionContentProvider(baseUrl,
                        "/api/v1/question-versions/{questionVersionId}/candidate-view", clientBuilder());
        response.set("""
                {
                  "questionVersionId":"%s",
                  "questionType":"MULTI_SELECT",
                  "content":{"text":"Choose all valid answers","answerKey":["A"],"nested":{"solution":"secret"}},
                  "options":[
                    {"id":"A","text":"First","isCorrect":true},
                    {"id":"B","text":"Second","is_correct":false}
                  ],
                  "correctAnswers":["A"]
                }
                """.formatted(questionId));

        CandidateQuestionContentProvider.CandidateQuestion question =
                provider.fetch(questionId, "candidate-token");
        assertThat(path.get()).isEqualTo(
                "/api/v1/question-versions/" + questionId + "/candidate-view");
        assertThat(authorization.get()).startsWith("Bearer ").endsWith("-token");
        assertThat(question.content().get("text").asText()).isEqualTo("Choose all valid answers");
        assertThat(question.content().has("answerKey")).isFalse();
        assertThat(question.content().get("nested").has("solution")).isFalse();
        assertThat(question.options().get(0).get("text").asText()).isEqualTo("First");
        assertThat(question.options().get(0).has("isCorrect")).isFalse();
        assertThat(question.options().get(1).has("is_correct")).isFalse();
    }

    @Test
    void candidateGroupContractReturnsOrganisationScopedActiveStudents() {
        UUID groupId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        CandidateGroupMemberProvider provider =
                new UserServiceConfiguration().candidateGroupMemberProvider(baseUrl, clientBuilder());

        response.set("[{\"id\":\"" + candidateId
                + "\",\"fullName\":\"Student\",\"email\":\"student@example.test\"}]");
        responseStatus.set(200);
        assertThat(provider.members(groupId, "manager-token")).containsExactly(candidateId);
        assertThat(path.get()).isEqualTo("/auth/groups/" + groupId + "/students");
        assertThat(authorization.get()).isEqualTo("Bearer manager-token");

        response.set(null);
        assertThatThrownBy(() -> provider.members(groupId, "manager-token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Candidate group");
    }

    @Test
    void missingExternalServiceConfigurationFailsClosed() {
        UUID id = UUID.randomUUID();
        CandidateEligibilityVerifier candidateVerifier =
                new UserServiceConfiguration().candidateEligibilityVerifier("", clientBuilder());
        CandidateGroupMemberProvider groupProvider =
                new UserServiceConfiguration().candidateGroupMemberProvider("", clientBuilder());
        QuestionPublicationVerifier questionVerifier =
                new UserServiceConfiguration().questionPublicationVerifier("", clientBuilder());
        QuestionBankQuestionProvider questionSearch =
                new UserServiceConfiguration().questionBankQuestionProvider("", clientBuilder());
        CandidateQuestionContentProvider candidateQuestion =
                new UserServiceConfiguration().candidateQuestionContentProvider("", null, clientBuilder());

        assertThatThrownBy(() -> candidateVerifier.isEligible(id, "manager-token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("USER_SERVICE_BASE_URL is not configured");
        assertThatThrownBy(() -> groupProvider.members(id, "manager-token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("USER_SERVICE_BASE_URL is not configured");
        assertThatThrownBy(() -> questionVerifier.isPublishableWithAnswerKey(id))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("QUESTION_BANK_BASE_URL is not configured");
        assertThatThrownBy(() -> questionSearch.search(
                new QuestionBankQuestionProvider.Filter(null, null, null, 10), "token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("QUESTION_BANK_BASE_URL is not configured");
        assertThatThrownBy(() -> candidateQuestion.fetch(id, "token"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("QUESTION_BANK_BASE_URL is not configured");
    }

    @Test
    void jwtDecoderVerifiesAuthServiceHmacSignatureAndExpiry() throws Exception {
        String secret = "unit-test-shared-auth-gateway-secret";
        JwtDecoder decoder = new SecurityConfiguration()
                .jwtDecoder(secret, "auth-service", "examination-service");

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
                .issuer("auth-service")
                .audience("examination-service")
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
