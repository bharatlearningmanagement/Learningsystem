package com.lms.exam.query.validation;

import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.*;
import com.lms.exam.query.sql.ColumnMapping;
import com.lms.exam.query.sql.JdbcUnifiedQueryBuilder;
import com.lms.exam.query.sql.SqlValueType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UnifiedQueryValidatorAndSqlTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC);

    private ResourceQuerySchema sampleSchema() {
        return new ResourceQuerySchema(
                "exams",
                "Examinations",
                "createdAt",
                SortDirection.DESC,
                false,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                List.of(
                        FieldMetadata.builder("examName", "Examination Name", FilterDataType.TEXT).searchable(true).build(),
                        FieldMetadata.builder("examCode", "Examination Code", FilterDataType.TEXT).searchable(true).build(),
                        FieldMetadata.builder("status", "Status", FilterDataType.ENUM)
                                .enumValues(List.of("DRAFT", "APPROVED", "PUBLISHED"))
                                .build(),
                        FieldMetadata.builder("programmeId", "Programme", FilterDataType.REFERENCE).build(),
                        FieldMetadata.builder("maximumMarks", "Maximum Marks", FilterDataType.NUMBER).build(),
                        FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME)
                                .dateRangeSupported(true)
                                .build(),
                        FieldMetadata.builder("internalNotes", "Internal Audit Notes", FilterDataType.TEXT)
                                .allowedRoles(Set.of("UNIVERSITY_ADMIN", "PLATFORM_SUPER_ADMIN"))
                                .exportAllowedRoles(Set.of("PLATFORM_SUPER_ADMIN"))
                                .build()
                )
        );
    }

    @Test
    void validatesSearchFiltersDateRangeAndBuildsConsistentSql() {
        UnifiedQueryValidator validator = new UnifiedQueryValidator(FIXED_CLOCK);
        UUID progId = UUID.randomUUID();
        UnifiedQueryRequest req = new UnifiedQueryRequest(
                new SearchCondition("  Semester   50%_Final ", null),
                List.of(
                        new FilterCondition("status", FilterOperator.EQUALS, "APPROVED", null),
                        new FilterCondition("programmeId", FilterOperator.EQUALS, progId.toString(), null),
                        new FilterCondition("maximumMarks", FilterOperator.BETWEEN, "40", "100")
                ),
                LogicalOperator.AND,
                new DateRangeCondition("createdAt", "2026-12-01", "2026-12-30", DateRangePreset.CUSTOM, "Asia/Kolkata"),
                new PaginationCondition(1, 20),
                List.of(new SortCondition("examName", SortDirection.ASC))
        );

        ValidatedQuery vq = validator.validateQuery(req, sampleSchema(), Set.of("DEPARTMENT_ADMIN"), QueryFrameworkSettings.defaults());
        assertEquals("Semester 50%_Final", vq.normalizedSearchText());
        assertEquals(2, vq.searchFields().size());
        assertEquals(3, vq.filters().size());
        assertEquals(new BigDecimal("40"), vq.filters().get(2).typedValue());
        assertEquals(LocalDate.of(2026, 12, 1), vq.dateRange().fromDate());
        assertEquals(LocalDate.of(2026, 12, 30), vq.dateRange().toDate());
        assertEquals(LocalDate.of(2026, 12, 1).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant(), vq.dateRange().startInclusive());
        assertEquals(LocalDate.of(2026, 12, 31).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant(), vq.dateRange().endExclusive());

        Map<String, ColumnMapping> cols = Map.of(
                "examName", new ColumnMapping("examName", "e.exam_name", SqlValueType.TEXT),
                "examCode", new ColumnMapping("examCode", "e.exam_code", SqlValueType.TEXT),
                "status", new ColumnMapping("status", "e.status", SqlValueType.TEXT),
                "programmeId", new ColumnMapping("programmeId", "e.programme_id", SqlValueType.UUID),
                "maximumMarks", new ColumnMapping("maximumMarks", "e.maximum_marks", SqlValueType.DECIMAL),
                "createdAt", new ColumnMapping("createdAt", "e.created_at", SqlValueType.TIMESTAMPTZ)
        );
        JdbcUnifiedQueryBuilder.BuiltSql sql = JdbcUnifiedQueryBuilder.build(
                vq, cols, List.of("e.university_id = ?"), List.of(UUID.randomUUID()), "e.id"
        );
        assertTrue(sql.whereClause().contains("e.university_id = ?"));
        assertTrue(sql.whereClause().contains("LIKE ? ESCAPE '\\'"));
        assertTrue(sql.params().contains("%semester 50\\%\\_final%"));
        assertTrue(sql.orderByClause().contains("LOWER(e.exam_name) ASC NULLS LAST, e.id ASC"));
    }

    @Test
    void rejectsUnauthorizedFieldInvalidOperatorAndReversedDates() {
        UnifiedQueryValidator validator = new UnifiedQueryValidator(FIXED_CLOCK);

        assertThrows(QueryValidationException.class, () -> validator.validateQuery(
                new UnifiedQueryRequest(
                        null,
                        List.of(new FilterCondition("internalNotes", FilterOperator.CONTAINS, "secret", null)),
                        null, null, null, null),
                sampleSchema(),
                Set.of("FACULTY"),
                QueryFrameworkSettings.defaults()
        ));

        assertThrows(QueryValidationException.class, () -> validator.validateQuery(
                new UnifiedQueryRequest(
                        null,
                        List.of(new FilterCondition("maximumMarks", FilterOperator.CONTAINS, "50", null)),
                        null, null, null, null),
                sampleSchema(),
                Set.of("UNIVERSITY_ADMIN"),
                QueryFrameworkSettings.defaults()
        ));

        assertThrows(QueryValidationException.class, () -> validator.validateQuery(
                new UnifiedQueryRequest(
                        null, null, null,
                        new DateRangeCondition("createdAt", "2026-12-30", "2026-12-01", DateRangePreset.CUSTOM, "UTC"),
                        null, null),
                sampleSchema(),
                Set.of("UNIVERSITY_ADMIN"),
                QueryFrameworkSettings.defaults()
        ));
    }

    @Test
    void enforcesExportPermissionsAndColumnAllowlist() {
        UnifiedQueryValidator validator = new UnifiedQueryValidator(FIXED_CLOCK);

        // UNIVERSITY_ADMIN can see internalNotes, but exportAllowedRoles is PLATFORM_SUPER_ADMIN only
        assertThrows(QueryValidationException.class, () -> validator.validateExport(
                new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, UnifiedQueryRequest.empty(),
                        List.of("examName", "internalNotes"), null, false),
                sampleSchema(),
                Set.of("UNIVERSITY_ADMIN"),
                QueryFrameworkSettings.defaults(),
                false
        ));

        // ALL_AUTHORISED rejected when caller lacks permission
        assertThrows(QueryValidationException.class, () -> validator.validateExport(
                new ExportRequest(ExportFormat.XLSX, ExportScope.ALL_AUTHORISED, UnifiedQueryRequest.empty(),
                        List.of("examName", "status"), null, false),
                sampleSchema(),
                Set.of("UNIVERSITY_ADMIN"),
                QueryFrameworkSettings.defaults(),
                false
        ));

        ValidatedExport ok = validator.validateExport(
                new ExportRequest(ExportFormat.XLSX, ExportScope.ALL_FILTERED, UnifiedQueryRequest.empty(),
                        null, null, false),
                sampleSchema(),
                Set.of("UNIVERSITY_ADMIN"),
                QueryFrameworkSettings.defaults(),
                true
        );
        assertFalse(ok.exportColumns().stream().anyMatch(f -> f.field().equals("internalNotes")));
    }
}
