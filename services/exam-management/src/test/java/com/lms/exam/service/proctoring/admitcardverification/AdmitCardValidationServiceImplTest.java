package com.lms.exam.service.proctoring.admitcardverification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class AdmitCardValidationServiceImplTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AdmitCardValidationServiceImpl service = new AdmitCardValidationServiceImpl(jdbc);

    @Test
    void ocrMatchNeverBypassesManualReview() {
        when(jdbc.queryForObject(anyString(), any(Class.class), any(), any(), any())).thenReturn(true);

        var report = service.validate(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Alice Smith", "ENR-100",
                new AdmitCardFieldExtractor.ExtractionResult(true, "alice smith", "enr-100"));

        assertThat(report.registrationVerified()).isTrue();
        assertThat(report.extractionAvailable()).isTrue();
        assertThat(report.nameMatchesExtraction()).isTrue();
        assertThat(report.enrolmentMatchesExtraction()).isTrue();
        assertThat(report.requiresManualReview()).isTrue();
        assertThat(report.findings()).anyMatch(f -> f.contains("cannot establish authenticity"));
    }

    @Test
    void missingRegistrationAndUnavailableOcrAreReported() {
        when(jdbc.queryForObject(anyString(), any(Class.class), any(), any(), any())).thenReturn(false);

        var report = service.validate(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Alice Smith", "ENR-100",
                AdmitCardFieldExtractor.ExtractionResult.unavailable());

        assertThat(report.registrationVerified()).isFalse();
        assertThat(report.extractionAvailable()).isFalse();
        assertThat(report.requiresManualReview()).isTrue();
        assertThat(report.findings()).hasSize(2);
    }
}
