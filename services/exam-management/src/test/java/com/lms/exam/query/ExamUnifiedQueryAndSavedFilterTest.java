package com.lms.exam.query;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.query.model.*;
import com.lms.exam.query.validation.QueryValidationException;
import com.lms.exam.service.proctoring.evidence.EvidenceStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExamUnifiedQueryAndSavedFilterTest {

    private JdbcTemplate jdbc;
    private EvidenceStorageService storage;
    private ExamQuerySchemas schemas;
    private ExamQueryProperties properties;
    private ExamUnifiedQueryEngine engine;
    private SavedFilterService savedFilters;

    @BeforeEach
    void setup() {
        jdbc = mock(JdbcTemplate.class);
        storage = mock(EvidenceStorageService.class);
        schemas = new ExamQuerySchemas();
        properties = new ExamQueryProperties();
        engine = new ExamUnifiedQueryEngine(jdbc, schemas, properties, storage);
        savedFilters = new SavedFilterService(jdbc, new ObjectMapper().findAndRegisterModules(), schemas, properties);
    }

    @Test
    @SuppressWarnings("unchecked")
    void criticalAcceptanceTest_SearchUniversityProgrammeStatusDateRange_ConsistentAcrossListCountAndExport() {
        UUID orgId = UUID.randomUUID();
        UUID uniId = UUID.randomUUID();
        UUID progId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        Map<String, Object> exam1 = new LinkedHashMap<>();
        exam1.put("id", UUID.randomUUID());
        exam1.put("examCode", "SEM-BSC-001");
        exam1.put("examName", "Semester 1 Physics");
        exam1.put("universityName", "IIMT University");
        exam1.put("programmeName", "B.Sc.");
        exam1.put("status", "APPROVED");
        exam1.put("createdAt", Timestamp.from(Instant.parse("2026-12-10T09:00:00Z")));

        Map<String, Object> exam2 = new LinkedHashMap<>();
        exam2.put("id", UUID.randomUUID());
        exam2.put("examCode", "SEM-BSC-002");
        exam2.put("examName", "Semester 2 Chemistry");
        exam2.put("universityName", "IIMT University");
        exam2.put("programmeName", "B.Sc.");
        exam2.put("status", "APPROVED");
        exam2.put("createdAt", Timestamp.from(Instant.parse("2026-12-20T09:00:00Z")));

        when(jdbc.queryForObject(startsWith("SELECT COUNT(*)"), eq(Long.class), any(Object[].class))).thenReturn(2L);
        when(jdbc.queryForList(startsWith("SELECT e.id"), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0);
                    return sql.contains("OFFSET ?") ? List.of(exam2) : List.of(exam2, exam1);
                });
        when(jdbc.query(startsWith("SELECT id, university_id"), any(RowMapper.class), any(UUID.class)))
                .thenReturn(List.of(new ExportJobView(
                        UUID.randomUUID(), "exams", ExportFormat.CSV, ExportScope.ALL_FILTERED,
                        "COMPLETED", 2L, "exams.csv", "text/csv", 120L, "dig", actorId.toString(),
                        Instant.now(), Instant.now(), Instant.now().plusSeconds(3600), "/api/v1/exports/jobs/1/download", null
                )));

        UnifiedQueryRequest req = new UnifiedQueryRequest(
                new SearchCondition("Semester", List.of("examName", "examCode")),
                List.of(
                        new FilterCondition("universityId", FilterOperator.EQUALS, uniId.toString(), null),
                        new FilterCondition("programmeId", FilterOperator.EQUALS, progId.toString(), null),
                        new FilterCondition("status", FilterOperator.EQUALS, "APPROVED", null)
                ),
                LogicalOperator.AND,
                new DateRangeCondition("createdAt", "2026-12-01", "2026-12-30", DateRangePreset.CUSTOM, "Asia/Kolkata"),
                new PaginationCondition(0, 1),
                List.of(new SortCondition("createdAt", SortDirection.DESC))
        );

        var secClauses = List.of("e.deleted_at IS NULL", "e.organisation_id = ?", "e.university_id = ?");
        var secParams = List.<Object>of(orgId, uniId);

        var listing = engine.query(ExamQuerySchemas.RES_EXAMS, req, Set.of("UNIVERSITY_ADMIN"), secClauses, secParams);
        var count = engine.count(ExamQuerySchemas.RES_EXAMS, req, Set.of("UNIVERSITY_ADMIN"), secClauses, secParams);
        var export = engine.executeExport(
                ExamQuerySchemas.RES_EXAMS,
                new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, req,
                        List.of("examCode", "examName", "programmeName", "status", "createdAt"), null, false),
                orgId, uniId, actorId, "UNIVERSITY_ADMIN", Set.of("UNIVERSITY_ADMIN"), true, secClauses, secParams
        );

        assertEquals(2L, listing.totalElements());
        assertEquals(1, listing.content().size());
        assertEquals(2L, count.totalElements());
        assertEquals(listing.queryDigest(), count.queryDigest());
        assertEquals(2L, export.syncResult().recordCount());
        assertEquals(listing.queryDigest(), export.syncResult().queryDigest());
        String csv = new String(export.syncResult().content(), StandardCharsets.UTF_8);
        assertTrue(csv.contains("SEM-BSC-001"));
        assertTrue(csv.contains("SEM-BSC-002"));

        ArgumentCaptor<String> sqlCap = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(3)).queryForObject(sqlCap.capture(), eq(Long.class), any(Object[].class));
        assertEquals(sqlCap.getAllValues().get(0), sqlCap.getAllValues().get(1));
        assertEquals(sqlCap.getAllValues().get(0), sqlCap.getAllValues().get(2));
        verify(storage).write(startsWith("exports/" + uniId + "/"), any(byte[].class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void savedFilterEnforcesOwnershipOnDeleteAndUpdate() {
        UUID owner = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID presetId = UUID.randomUUID();

        when(jdbc.query(startsWith("SELECT id, owner_user_id"), any(RowMapper.class), eq(presetId), eq(orgId)))
                .thenReturn(List.of(new SavedFilterService.SavedFilterPresetView(
                        presetId, owner, UUID.randomUUID(), "exams", "admin-exams", "exams",
                        "Approved Semester", Map.of(), false, true, false, List.of(), Instant.now(), Instant.now()
                )));

        assertThrows(ApiException.class, () -> savedFilters.delete(presetId, intruder, orgId));
        assertThrows(ApiException.class, () -> savedFilters.setDefault(presetId, intruder, orgId));
    }

    @Test
    void rejectsUnknownFieldOnExamMetadataValidation() {
        assertThrows(QueryValidationException.class, () -> engine.query(
                ExamQuerySchemas.RES_EXAMS,
                new UnifiedQueryRequest(null, List.of(new FilterCondition("secretSqlCol", FilterOperator.EQUALS, "x", null)), null, null, null, null),
                Set.of("UNIVERSITY_ADMIN"), List.of("e.organisation_id = ?"), List.of(UUID.randomUUID())
        ));
    }
}
