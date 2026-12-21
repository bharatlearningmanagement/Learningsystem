package com.lms.exam.service;

import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.GradingStatus;
import com.lms.exam.repository.ExamAttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "exam.attempts.auto-submit-enabled", havingValue = "true")
public class ExpiredAttemptAutoSubmitter {
    private static final Logger log = LoggerFactory.getLogger(ExpiredAttemptAutoSubmitter.class);

    private final ExamAttemptRepository attempts;
    private final CandidateAttemptService candidateAttempts;
    private final String serviceToken;

    public ExpiredAttemptAutoSubmitter(
            ExamAttemptRepository attempts,
            CandidateAttemptService candidateAttempts,
            @Value("${question-bank.service-token:}") String serviceToken,
            @Value("${question-bank.base-url:}") String baseUrl) {
        if (baseUrl != null && !baseUrl.isBlank() && (serviceToken == null || serviceToken.isBlank())) {
            throw new IllegalArgumentException(
                    "QUESTION_BANK_SERVICE_TOKEN is required when scheduled auto-submit is enabled");
        }
        this.attempts = attempts;
        this.candidateAttempts = candidateAttempts;
        this.serviceToken = serviceToken;
    }

    @Scheduled(fixedDelayString = "${exam.attempts.auto-submit-interval:30s}")
    public void submitExpiredAttempts() {
        var expired = attempts.findByStatusAndDeadlineAtLessThanEqualOrderByDeadlineAtAsc(
                AttemptStatus.IN_PROGRESS, Instant.now(), PageRequest.of(0, 100));
        for (var attempt : expired) {
            try {
                candidateAttempts.finalizeExpired(attempt.getId());
            } catch (RuntimeException exception) {
                log.warn("Finalizing expired attempt {} failed: {}",
                        attempt.getId(), exception.getMessage());
            }
        }
        UUID lastId = null;
        while (true) {
            var pending = lastId == null
                    ? attempts.findByStatusAndGradingStatusOrderByIdAsc(
                            AttemptStatus.SUBMITTED, GradingStatus.PENDING, PageRequest.of(0, 100))
                    : attempts.findByStatusAndGradingStatusAndIdGreaterThanOrderByIdAsc(
                            AttemptStatus.SUBMITTED, GradingStatus.PENDING, lastId, PageRequest.of(0, 100));
            if (pending.isEmpty()) break;
            for (var attempt : pending) {
                lastId = attempt.getId();
                try {
                    candidateAttempts.gradePending(attempt.getId(), serviceToken);
                } catch (RuntimeException exception) {
                    log.warn("Grading pending attempt {} failed: {}", attempt.getId(), exception.getMessage());
                }
            }
        }
    }
}
