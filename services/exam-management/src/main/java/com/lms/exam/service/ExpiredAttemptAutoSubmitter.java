package com.lms.exam.service;

import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.repository.ExamAttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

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
            @Value("${question-bank.service-token}") String serviceToken) {
        if (serviceToken == null || serviceToken.isBlank()) {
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
                candidateAttempts.autoSubmitExpired(attempt.getId(), serviceToken);
            } catch (RuntimeException exception) {
                log.warn("Automatic submission failed for attempt {}: {}",
                        attempt.getId(), exception.getMessage());
            }
        }
    }
}
