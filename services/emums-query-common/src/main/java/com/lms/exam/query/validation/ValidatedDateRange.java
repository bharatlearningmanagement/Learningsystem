package com.lms.exam.query.validation;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.DateRangePreset;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public record ValidatedDateRange(
        FieldMetadata metadata,
        DateRangePreset preset,
        LocalDate fromDate,
        LocalDate toDate,
        Instant startInclusive,
        Instant endExclusive,
        ZoneId zoneId
) {
}
