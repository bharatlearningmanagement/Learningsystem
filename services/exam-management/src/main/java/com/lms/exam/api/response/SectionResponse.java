package com.lms.exam.api.response;

import java.util.UUID;

public record SectionResponse(
        UUID id,
        UUID examId,
        String name,
        String description,
        int sequence,
        Integer durationMinutes,
        boolean negativeMarking) {
}
