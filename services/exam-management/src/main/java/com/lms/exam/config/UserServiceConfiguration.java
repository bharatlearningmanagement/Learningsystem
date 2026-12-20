package com.lms.exam.config;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.QuestionPublicationVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.UUID;

@Configuration
public class UserServiceConfiguration {

    @Bean
    CandidateEligibilityVerifier candidateEligibilityVerifier(
            @Value("${user-service.base-url:}") String baseUrl) {
        return candidateId -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Candidate validation is unavailable: USER_SERVICE_BASE_URL is not configured");
            }
            try {
                EligibilityResponse response = RestClient.builder().baseUrl(baseUrl)
                        .build()
                        .get()
                        .uri("/api/v1/candidates/{candidateId}/eligibility", candidateId)
                        .retrieve()
                        .body(EligibilityResponse.class);
                if (response == null) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "User Service returned an empty candidate eligibility response");
                }
                return response.eligible();
            } catch (RestClientResponseException exception) {
                if (exception.getStatusCode() == HttpStatus.NOT_FOUND) return false;
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Candidate eligibility could not be verified by User Service");
            }
        };
    }

    @Bean
    QuestionPublicationVerifier questionPublicationVerifier(
            @Value("${question-bank.base-url:}") String baseUrl) {
        return questionVersionId -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Paper publication is unavailable: QUESTION_BANK_BASE_URL is not configured");
            }
            try {
                QuestionValidationResponse response = RestClient.builder().baseUrl(baseUrl)
                        .build()
                        .get()
                        .uri("/api/v1/question-versions/{questionVersionId}/publication-validation",
                                questionVersionId)
                        .retrieve()
                        .body(QuestionValidationResponse.class);
                if (response == null) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank returned an empty publication-validation response");
                }
                return response.publishable() && response.answerKeyAvailable();
            } catch (RestClientResponseException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY,
                        "Question version could not be validated by Question Bank");
            }
        };
    }

    private record EligibilityResponse(UUID candidateId, boolean eligible) {
    }

    private record QuestionValidationResponse(
            UUID questionVersionId, boolean publishable, boolean answerKeyAvailable) {
    }
}
