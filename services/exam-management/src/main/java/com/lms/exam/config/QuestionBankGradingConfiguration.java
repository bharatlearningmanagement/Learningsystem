package com.lms.exam.config;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.QuestionGrader;
import com.lms.exam.service.questionbank.LocalQuestionBankAdapter;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Configuration
public class QuestionBankGradingConfiguration {
    @Bean
    QuestionGrader questionGrader(
            @Value("${question-bank.base-url:}") String baseUrl,
            @Value("${question-bank.grading-path:/api/v1/question-attempts/grade}") String gradingPath,
            RestClient.Builder clientBuilder, LocalQuestionBankAdapter localQuestions,
            ExaminationRepository examinations) {
        return (examId, candidateId, attemptId, answers, accessToken) -> {
            if (baseUrl == null || baseUrl.isBlank()) {
                UUID organisationId = examinations.findById(examId)
                        .orElseThrow(() -> ApiException.notFound("Examination")).getOrganisationId();
                return localQuestions.grade(organisationId, answers);
            }
            GradeRequest request = new GradeRequest(
                    attemptId, examId, candidateId,
                    answers.stream().map(answer -> new GradeAnswer(
                            answer.questionVersionId(), answer.answer(), answer.marks(), answer.negativeMarks()))
                            .toList());
            try {
                GradeResponse response = clientBuilder.clone().baseUrl(baseUrl).build()
                        .post().uri(gradingPath)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .body(request)
                        .retrieve()
                        .body(GradeResponse.class);
                if (response == null || response.items() == null) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Question Bank returned an empty grading response");
                }
                return response.items().stream()
                        .map(item -> new QuestionGrader.GradeResult(item.questionVersionId(), item.awardedMarks()))
                        .toList();
            } catch (RestClientResponseException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Question Bank could not grade the submitted attempt");
            } catch (ResourceAccessException exception) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Question Bank grading service is unavailable");
            }
        };
    }

    private record GradeRequest(UUID attemptId, UUID examId, UUID candidateId, List<GradeAnswer> answers) {
    }

    private record GradeAnswer(
            UUID questionVersionId, String answer, BigDecimal marks, BigDecimal negativeMarks) {
    }

    private record GradeResponse(List<GradeItem> items) {
    }

    private record GradeItem(UUID questionVersionId, BigDecimal awardedMarks) {
    }
}
