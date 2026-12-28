package com.lms.exam.config;


import com.lms.exam.config.DomainConfigurationProperties;
import tools.jackson.databind.JsonNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.CandidateQuestionContentSanitizer;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.CandidateGroupMemberProvider;
import com.lms.exam.service.QuestionBankQuestionProvider;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.lms.exam.service.questionbank.QuestionBankService;
import com.lms.exam.service.questionbank.LocalQuestionBankAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Configuration
public class UserServiceConfiguration {

    @Bean
    RestClient.Builder examRestClientBuilder(
            @Value("${external-http.connect-timeout:2s}") java.time.Duration connectTimeout,
            @Value("${external-http.read-timeout:5s}") java.time.Duration readTimeout) {
        if (connectTimeout.isNegative() || connectTimeout.isZero()
                || readTimeout.isNegative() || readTimeout.isZero()) {
            throw new IllegalArgumentException("External HTTP timeouts must be positive");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory);
    }

    @Bean
    CandidateEligibilityVerifier candidateEligibilityVerifier(
            @Value("${user-service.base-url:}") String baseUrl, RestClient.Builder clientBuilder) {
        return (candidateId, accessToken) -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Candidate validation is unavailable: USER_SERVICE_BASE_URL is not configured");
            }
            try {
                EligibilityResponse response = clientBuilder.clone().baseUrl(baseUrl).build()
                        .get().uri("/auth/candidates/{candidateId}/eligibility", candidateId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .retrieve().body(EligibilityResponse.class);
                if (response == null) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "User Service returned an empty candidate eligibility response");
                }
                if (!candidateId.equals(response.candidateId())) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "User Service returned eligibility for a different candidate");
                }
                return response.eligible();
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode() == HttpStatus.NOT_FOUND) return false;
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Candidate eligibility could not be verified by User Service");
            } catch (ResourceAccessException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Candidate eligibility service is unavailable");
            }
        };
    }

    @Bean
    CandidateGroupMemberProvider candidateGroupMemberProvider(
            @Value("${user-service.base-url:}") String baseUrl, RestClient.Builder clientBuilder) {
        return (groupId, accessToken) -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Candidate group assignment is unavailable: USER_SERVICE_BASE_URL is not configured");
            }
            try {
                List<CandidateResponse> response = clientBuilder.clone().baseUrl(baseUrl).build()
                        .get().uri("/auth/groups/{groupId}/students", groupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .retrieve().body(new ParameterizedTypeReference<>() {});
                if (response == null) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "User Service returned an empty candidate-group response");
                }
                return response.stream().map(CandidateResponse::id).distinct().toList();
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode() == HttpStatus.NOT_FOUND) {
                    throw ApiException.notFound("Candidate group");
                }
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Candidate group members could not be loaded from User Service");
            } catch (ResourceAccessException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Candidate group service is unavailable");
            }
        };
    }

    @Bean
    QuestionPublicationVerifier questionPublicationVerifier(
            @Value("${question-bank.base-url:}") String baseUrl, RestClient.Builder clientBuilder,
            LocalQuestionBankAdapter localQuestions) {
        return (organisationId, questionVersionId) -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                return localQuestions.publishable(organisationId, questionVersionId);
            }
            try {
                QuestionValidationResponse response = clientBuilder.clone().baseUrl(baseUrl).build()
                        .get().uri("/api/v1/question-versions/{questionVersionId}/publication-validation",
                                questionVersionId)
                        .retrieve().body(QuestionValidationResponse.class);
                if (response == null) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank returned an empty publication-validation response");
                }
                if (!questionVersionId.equals(response.questionVersionId())) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank returned validation for a different question version");
                }
                return response.publishable() && response.answerKeyAvailable();
            } catch (RestClientResponseException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Question version could not be validated by Question Bank");
            } catch (ResourceAccessException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Question Bank publication validation is unavailable");
            }
        };
    }

    @Bean
    QuestionBankQuestionProvider questionBankQuestionProvider(
            @Value("${question-bank.base-url:}") String baseUrl, RestClient.Builder clientBuilder,
            QuestionBankService localQuestions) {
        return (organisationId, filter, accessToken) -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                if (filter.categoryId() != null) {
                    throw ApiException.badRequest("Local Question Bank search does not support exam category filters");
                }
                return localQuestions.search(organisationId, null, filter.difficulty(), filter.questionType(),
                                0, filter.size()).stream()
                        .map(question -> new QuestionBankQuestionProvider.Question(question.questionVersionId(),
                                question.difficulty(), question.questionType(), question.text()))
                        .toList();
            }
            try {
                JsonNode body = clientBuilder.clone().baseUrl(baseUrl).build().get()
                        .uri(uri -> {
                            var builder = uri.path("/api/v1/question-versions/search")
                                    .queryParam("published", true).queryParam("size", filter.size());
                            if (filter.difficulty() != null) {
                                builder.queryParam("difficulty", filter.difficulty());
                            }
                            if (filter.categoryId() != null) {
                                builder.queryParam("categoryId", filter.categoryId());
                            }
                            if (filter.questionType() != null && !filter.questionType().isBlank()) {
                                builder.queryParam("questionType", filter.questionType().trim());
                            }
                            return builder.build();
                        })
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .retrieve().body(JsonNode.class);
                JsonNode questions = body == null ? null : body.has("content") ? body.get("content") : body;
                if (questions == null || !questions.isArray()) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank search returned an invalid response");
                }
                List<QuestionBankQuestionProvider.Question> result = new ArrayList<>();
                for (JsonNode question : questions) {
                    JsonNode id = question.hasNonNull("questionVersionId")
                            ? question.get("questionVersionId") : question.get("id");
                    if (id == null || !id.isTextual()) {
                        throw new ApiException(HttpStatus.BAD_GATEWAY,
                                "Question Bank search returned a question without a version ID");
                    }
                    try {
                        String difficulty = question.hasNonNull("difficulty")
                                ? DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.QUESTION_DIFFICULTY, question.get("difficulty").asText()) : null;
                        String type = question.hasNonNull("questionType")
                                ? question.get("questionType").asText() : null;
                        JsonNode textNode = question.get("text");
                        String text = textNode != null && textNode.isTextual() && !textNode.asText().isBlank()
                                ? textNode.asText() : null;
                        result.add(new QuestionBankQuestionProvider.Question(
                                UUID.fromString(id.asText()), difficulty, type, text));
                    } catch (IllegalArgumentException exception) {
                        throw new ApiException(HttpStatus.BAD_GATEWAY,
                                "Question Bank search returned invalid question metadata");
                    }
                }
                return List.copyOf(result);
            } catch (RestClientResponseException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Questions could not be searched in the Question Bank");
            } catch (ResourceAccessException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Question Bank is unavailable");
            }
        };
    }

    @Bean
    CandidateQuestionContentProvider candidateQuestionContentProvider(
            @Value("${question-bank.base-url:}") String baseUrl,
            @Value("${question-bank.candidate-view-path:/api/v1/question-versions/{questionVersionId}/candidate-view}")
                    String candidateViewPath,
            RestClient.Builder clientBuilder, LocalQuestionBankAdapter localQuestions) {
        return (organisationId, questionVersionId, accessToken) -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                return localQuestions.candidateView(organisationId, questionVersionId);
            }
            try {
                JsonNode body = clientBuilder.clone().baseUrl(baseUrl).build()
                        .get().uri(candidateViewPath, questionVersionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .retrieve().body(JsonNode.class);
                if (body == null || body.isNull()) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank returned an empty candidate question");
                }
                JsonNode returnedId = body.hasNonNull("questionVersionId")
                        ? body.get("questionVersionId") : body.get("id");
                if (returnedId == null || !returnedId.isTextual()
                        || !questionVersionId.toString().equals(returnedId.asText())) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank returned content for a different question version");
                }
                JsonNode content = firstNode(body, "content", "questionText", "prompt", "question");
                if (content == null || content.isNull()) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank candidate content is missing the question stem");
                }
                JsonNode options = firstNode(body, "options", "answerOptions", "choices");
                String type = firstText(body, "questionType", "type");
                return new CandidateQuestionContentProvider.CandidateQuestion(
                        questionVersionId,
                        type,
                        CandidateQuestionContentSanitizer.sanitize(content),
                        CandidateQuestionContentSanitizer.sanitize(options));
            } catch (RestClientResponseException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Question content could not be loaded from Question Bank");
            } catch (ResourceAccessException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Question Bank is unavailable");
            }
        };
    }

    private static JsonNode firstNode(JsonNode source, String... names) {
        for (String name : names) {
            JsonNode value = source.get(name);
            if (value != null && !value.isNull()) return value;
        }
        return null;
    }

    private static String firstText(JsonNode source, String... names) {
        for (String name : names) {
            JsonNode value = source.get(name);
            if (value != null && value.isTextual()) return value.asText();
        }
        return null;
    }

    private record EligibilityResponse(UUID candidateId, boolean eligible) {
    }

    private record CandidateResponse(UUID id, String fullName, String email) {
    }

    private record QuestionValidationResponse(UUID questionVersionId, boolean publishable,
                                              boolean answerKeyAvailable) {
    }
}
