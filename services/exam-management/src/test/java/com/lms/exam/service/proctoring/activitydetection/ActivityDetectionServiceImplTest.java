package com.lms.exam.service.proctoring.activitydetection;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.lms.exam.application.ApiException;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

class ActivityDetectionServiceImplTest {
    private final ActivityDetectionServiceImpl service =
            new ActivityDetectionServiceImpl(mock(JdbcTemplate.class), new ObjectMapper(), 60);

    @Test
    void rejectsConfidenceOutOfBounds() {
        assertThatThrownBy(() -> service.recordObservation(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                ActivityDetectionService.ObservableEventType.POSSIBLE_PHONE_VISIBLE,
                "cv-provider", new BigDecimal("1.50"), new BigDecimal("0.70"), Map.of()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("confidence");
    }

    @Test
    void rejectsMissingEventType() {
        assertThatThrownBy(() -> service.recordObservation(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, "cv-provider", null, null, Map.of()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("eventType");
    }
}
