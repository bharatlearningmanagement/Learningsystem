package com.lms.exam.admission.query;

import com.lms.exam.admission.document.AdmissionDocumentStorageService;
import com.lms.exam.admission.exception.AdmissionApiException;
import com.lms.exam.admission.security.AdmissionActor;
import com.lms.exam.query.model.*;
import com.lms.exam.query.validation.QueryValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdmissionUnifiedQueryServiceTest {

    private JdbcTemplate jdbc;
    private AdmissionDocumentStorageService storage;
    private AdmissionUnifiedQueryService service;

    private final UUID uniId = UUID.randomUUID();
    private final UUID progId = UUID.randomUUID();
    private final UUID vendorId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        jdbc = mock(JdbcTemplate.class);
        storage = mock(AdmissionDocumentStorageService.class);
        service = new AdmissionUnifiedQueryService(
                jdbc,
                new AdmissionQuerySchemaRegistry(),
                new AdmissionQueryProperties(),
                storage
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryCountAndAllFilteredExportUseIdenticalPredicatesAndNeutralizeFormulas() {
        AdmissionActor actor = new AdmissionActor(UUID.randomUUID(), "DEPARTMENT_ADMIN", uniId);
        List<AdmissionUnifiedQueryService.AdmissionQueryRow> mockRows = List.of(
                new AdmissionUnifiedQueryService.AdmissionQueryRow(
                        UUID.randomUUID(), uniId, null, progId, UUID.randomUUID(),
                        "ADM-2026-001", "IIMT-2026-001", "=HYPERLINK(\"bad\")", "a@iimt.edu", "9999999999",
                        7, "DEPT_APPROVED_LOCKED_FOR_FEE", 1, true, vendorId, UUID.randomUUID(), UUID.randomUUID(),
                        actor.userId(), null, Instant.parse("2026-12-10T09:00:00Z"),
                        Instant.parse("2026-12-15T12:00:00Z"), 1L,
                        Instant.parse("2026-12-05T08:00:00Z"), Instant.parse("2026-12-15T12:00:00Z")
                ),
                new AdmissionUnifiedQueryService.AdmissionQueryRow(
                        UUID.randomUUID(), uniId, null, progId, UUID.randomUUID(),
                        "ADM-2026-002", "IIMT-2026-002", "Riya Sharma", "riya@iimt.edu", "8888888888",
                        7, "DEPT_APPROVED_LOCKED_FOR_FEE", 1, true, vendorId, UUID.randomUUID(), UUID.randomUUID(),
                        actor.userId(), null, Instant.parse("2026-12-11T09:00:00Z"),
                        Instant.parse("2026-12-16T12:00:00Z"), 1L,
                        Instant.parse("2026-12-06T08:00:00Z"), Instant.parse("2026-12-16T12:00:00Z")
                )
        );

        when(jdbc.queryForObject(startsWith("SELECT COUNT(*)"), eq(Long.class), any(Object[].class))).thenReturn(2L);
        when(jdbc.query(startsWith("SELECT a.id"), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    String sql = inv.getArgument(0);
                    if (sql.contains("OFFSET ?")) return List.of(mockRows.get(0));
                    return mockRows;
                });
        when(jdbc.query(startsWith("SELECT id, university_id"), any(RowMapper.class), any(UUID.class)))
                .thenReturn(List.of(new ExportJobView(
                        UUID.randomUUID(), "admissions", ExportFormat.CSV, ExportScope.ALL_FILTERED,
                        "COMPLETED", 2L, "adm.csv", "text/csv; charset=utf-8", 120L, "digest",
                        actor.userId().toString(), Instant.now(), Instant.now(), Instant.now().plusSeconds(3600),
                        "/api/v1/admissions/exports/jobs/1/download", null
                )));
        when(storage.storeExportBytes(eq(uniId), any(UUID.class), anyString(), anyString(), any(byte[].class)))
                .thenReturn("tenants/" + uniId + "/exports/test.csv");

        UnifiedQueryRequest req = new UnifiedQueryRequest(
                new SearchCondition("IIMT-2026", null),
                List.of(
                        new FilterCondition("status", FilterOperator.EQUALS, "DEPT_APPROVED_LOCKED_FOR_FEE", null),
                        new FilterCondition("programmeId", FilterOperator.EQUALS, progId.toString(), null)
                ),
                LogicalOperator.AND,
                new DateRangeCondition("createdAt", "2026-12-01", "2026-12-30", DateRangePreset.CUSTOM, "Asia/Kolkata"),
                new PaginationCondition(0, 1),
                List.of(new SortCondition("createdAt", SortDirection.DESC))
        );

        UnifiedQueryResponse<AdmissionUnifiedQueryService.AdmissionQueryRow> pageResp = service.query(actor, req, false);
        CountResponse countResp = service.count(actor, req, false);
        var exportOutcome = service.executeExport(
                actor,
                new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, req,
                        List.of("applicationRef", "applicantName", "status", "createdAt"), null, false),
                false
        );

        assertEquals(2L, pageResp.totalElements());
        assertEquals(1, pageResp.content().size());
        assertEquals(2L, countResp.totalElements());
        assertEquals(pageResp.queryDigest(), countResp.queryDigest());
        assertFalse(exportOutcome.async());
        assertEquals(2L, exportOutcome.syncResult().recordCount());
        assertEquals(pageResp.queryDigest(), exportOutcome.syncResult().queryDigest());

        String csv = new String(exportOutcome.syncResult().content(), StandardCharsets.UTF_8);
        assertTrue(csv.contains("'=HYPERLINK(\"\"bad\"\")"));
        assertTrue(csv.contains("ADM-2026-002"));

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(3)).queryForObject(sqlCaptor.capture(), eq(Long.class), any(Object[].class));
        assertEquals(sqlCaptor.getAllValues().get(0), sqlCaptor.getAllValues().get(1));
        assertEquals(sqlCaptor.getAllValues().get(0), sqlCaptor.getAllValues().get(2));
    }

    @Test
    @SuppressWarnings("unchecked")
    void enforcesVendorOwnershipScopeAndRejectsUnauthorizedExportScope() {
        AdmissionActor vendor = new AdmissionActor(vendorId, "VENDOR", uniId);
        when(jdbc.queryForObject(startsWith("SELECT COUNT(*)"), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(startsWith("SELECT a.id"), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        service.query(vendor, UnifiedQueryRequest.empty(), false);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForObject(sqlCaptor.capture(), eq(Long.class), any(Object[].class));
        assertTrue(sqlCaptor.getValue().contains("a.university_id = ? AND a.vendor_id = ?"));

        QueryValidationException ex = assertThrows(QueryValidationException.class, () ->
                service.executeExport(
                        vendor,
                        new ExportRequest(ExportFormat.CSV, ExportScope.ALL_AUTHORISED, UnifiedQueryRequest.empty(), null, null, false),
                        false
                ));
        assertEquals("EXPORT_FORBIDDEN", ex.getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void preventsCrossTenantExportJobDownload() {
        UUID otherUni = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        AdmissionActor actor = new AdmissionActor(UUID.randomUUID(), "UNIVERSITY_ADMIN", uniId);
        when(jdbc.query(startsWith("SELECT id, university_id"), any(RowMapper.class), eq(jobId)))
                .thenAnswer(inv -> {
                    throw AdmissionApiException.forbidden("Cross-tenant export job access denied");
                });
        assertThrows(AdmissionApiException.class, () -> service.downloadExportJob(actor, jobId));
    }
}
