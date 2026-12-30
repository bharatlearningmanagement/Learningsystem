package com.lms.exam.role.query;

import com.lms.exam.query.model.*;
import com.lms.exam.query.validation.QueryValidationException;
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

class RoleUnifiedQueryEngineTest {

    private JdbcTemplate jdbc;
    private RoleExportStorageService storage;
    private RoleUnifiedQueryEngine engine;

    @BeforeEach
    void setup() {
        jdbc = mock(JdbcTemplate.class);
        storage = mock(RoleExportStorageService.class);
        engine = new RoleUnifiedQueryEngine(jdbc, new RoleQuerySchemas(), new RoleQueryProperties(), storage);
    }

    @Test
    @SuppressWarnings("unchecked")
    void usersQueryCountAndAllFilteredExportAreIdentical() {
        UUID orgId = UUID.randomUUID();
        UUID uniId = UUID.randomUUID();
        UUID deptId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        Map<String, Object> r1 = new LinkedHashMap<>();
        r1.put("id", UUID.randomUUID());
        r1.put("username", "dean.cse");
        r1.put("displayName", "=SUM(1,2)");
        r1.put("officialEmail", "dean@iimt.edu");
        r1.put("activationStatus", "ACTIVE");
        r1.put("approvalStatus", "APPROVED");
        r1.put("primaryDepartmentId", deptId);
        r1.put("createdAt", Timestamp.from(Instant.parse("2026-12-10T08:00:00Z")));

        Map<String, Object> r2 = new LinkedHashMap<>();
        r2.put("id", UUID.randomUUID());
        r2.put("username", "faculty.cse");
        r2.put("displayName", "Dr. Verma");
        r2.put("officialEmail", "verma@iimt.edu");
        r2.put("activationStatus", "ACTIVE");
        r2.put("approvalStatus", "APPROVED");
        r2.put("primaryDepartmentId", deptId);
        r2.put("createdAt", Timestamp.from(Instant.parse("2026-12-12T08:00:00Z")));

        when(jdbc.queryForObject(startsWith("SELECT COUNT(*)"), eq(Long.class), any(Object[].class))).thenReturn(2L);
        when(jdbc.queryForList(startsWith("SELECT p.id"), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0);
                    return sql.contains("OFFSET ?") ? List.of(r2) : List.of(r2, r1);
                });
        when(storage.store(eq(uniId), any(UUID.class), anyString(), any(byte[].class))).thenReturn("uni/job.csv");
        when(jdbc.query(startsWith("SELECT id, university_id"), any(RowMapper.class), any(UUID.class)))
                .thenReturn(List.of(new ExportJobView(
                        UUID.randomUUID(), "users", ExportFormat.CSV, ExportScope.ALL_FILTERED,
                        "COMPLETED", 2L, "users.csv", "text/csv", 100L, "d", actorId.toString(),
                        Instant.now(), Instant.now(), Instant.now().plusSeconds(3600), "/api/v1/users/exports/jobs/1/download", null
                )));

        UnifiedQueryRequest req = new UnifiedQueryRequest(
                new SearchCondition("cse", null),
                List.of(
                        new FilterCondition("activationStatus", FilterOperator.EQUALS, "ACTIVE", null),
                        new FilterCondition("primaryDepartmentId", FilterOperator.EQUALS, deptId.toString(), null)
                ),
                LogicalOperator.AND,
                new DateRangeCondition("createdAt", "2026-12-01", "2026-12-30", DateRangePreset.CUSTOM, "Asia/Kolkata"),
                new PaginationCondition(0, 1),
                List.of(new SortCondition("createdAt", SortDirection.DESC))
        );

        var pageRes = engine.query(RoleQuerySchemas.RES_USERS, req, Set.of("UNIVERSITY_ADMIN"),
                List.of("p.organisation_id = ?", "p.university_id = ?"), List.of(orgId, uniId));
        var countRes = engine.count(RoleQuerySchemas.RES_USERS, req, Set.of("UNIVERSITY_ADMIN"),
                List.of("p.organisation_id = ?", "p.university_id = ?"), List.of(orgId, uniId));
        var exportRes = engine.executeExport(
                RoleQuerySchemas.RES_USERS,
                new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, req, List.of("username", "displayName", "activationStatus"), null, false),
                orgId, uniId, actorId, "UNIVERSITY_ADMIN", Set.of("UNIVERSITY_ADMIN"), true,
                List.of("p.organisation_id = ?", "p.university_id = ?"), List.of(orgId, uniId), "/api/v1/users/exports/jobs"
        );

        assertEquals(2L, pageRes.totalElements());
        assertEquals(1, pageRes.content().size());
        assertEquals(2L, countRes.totalElements());
        assertEquals(pageRes.queryDigest(), countRes.queryDigest());
        assertEquals(2L, exportRes.syncResult().recordCount());
        String csv = new String(exportRes.syncResult().content(), StandardCharsets.UTF_8);
        assertTrue(csv.contains("'=SUM(1,2)"));
        assertTrue(csv.contains("Dr. Verma"));

        ArgumentCaptor<String> cap = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(3)).queryForObject(cap.capture(), eq(Long.class), any(Object[].class));
        assertEquals(cap.getAllValues().get(0), cap.getAllValues().get(1));
        assertEquals(cap.getAllValues().get(0), cap.getAllValues().get(2));
    }

    @Test
    void rejectsUnauthorizedOrCombinatorAndDisallowedAllAuthorisedScope() {
        assertThrows(QueryValidationException.class, () -> engine.query(
                RoleQuerySchemas.RES_DEPARTMENTS,
                new UnifiedQueryRequest(null, List.of(), LogicalOperator.OR, null, null, null),
                Set.of("UNIVERSITY_ADMIN"), List.of("d.organisation_id = ?"), List.of(UUID.randomUUID())
        ));
        assertThrows(QueryValidationException.class, () -> engine.executeExport(
                RoleQuerySchemas.RES_DEPARTMENTS,
                new ExportRequest(ExportFormat.XLSX, ExportScope.ALL_AUTHORISED, UnifiedQueryRequest.empty(), null, null, false),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "DEPARTMENT", Set.of("DEPARTMENT"), false,
                List.of("d.organisation_id = ?"), List.of(UUID.randomUUID()), "/api/v1/departments/exports/jobs"
        ));
    }
}
