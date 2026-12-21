package com.lms.exam.bean.response;

import java.util.UUID;
import java.math.BigDecimal;

public record SectionResponse(
        UUID id,
        UUID examId,
        String name,
        String description,
        int sequence,
        Integer durationMinutes,
        boolean negativeMarking,
        long questionCount,
        BigDecimal totalMarks) {
}
