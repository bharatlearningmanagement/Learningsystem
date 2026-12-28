package com.lms.exam.bean.response;

import java.math.BigDecimal;
import java.util.UUID;

public record PaperItemResponse(
        UUID id,
        UUID sectionId,
        UUID questionVersionId,
        int sequence,
        String difficulty,
        String questionType,
        BigDecimal marks,
        BigDecimal negativeMarks) {
}
