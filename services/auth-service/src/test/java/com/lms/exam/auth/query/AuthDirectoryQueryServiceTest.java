package com.lms.exam.auth.query;

import com.lms.exam.auth.crypto.CryptoService;
import com.lms.exam.query.model.*;
import com.lms.exam.query.validation.QueryValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthDirectoryQueryServiceTest {

    private JdbcTemplate jdbc;
    private CryptoService crypto;
    private AuthDirectoryQueryService service;

    @BeforeEach
    void setup() {
        jdbc = mock(JdbcTemplate.class);
        crypto = mock(CryptoService.class);
        service = new AuthDirectoryQueryService(jdbc, crypto);
    }

    @Test
    @SuppressWarnings("unchecked")
    void decryptedUsersQueryCountAndExportRemainConsistentWithFormulaDefense() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        List<AuthDirectoryQueryService.AuthUserDirectoryRow> decrypted = List.of(
                new AuthDirectoryQueryService.AuthUserDirectoryRow(
                        u1, "=HYPERLINK(\"bad\")", "semester.admin@iimt.edu", "sem_admin", "9999999999",
                        "EXAM_CONTROLLER", true, Instant.parse("2026-12-10T10:00:00Z")
                ),
                new AuthDirectoryQueryService.AuthUserDirectoryRow(
                        u2, "Ananya Gupta", "ananya.student@iimt.edu", "ananya", "8888888888",
                        "STUDENT", true, Instant.parse("2026-12-12T10:00:00Z")
                )
        );
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(decrypted);

        UnifiedQueryRequest req = new UnifiedQueryRequest(
                new SearchCondition("semester", null),
                List.of(new FilterCondition("active", FilterOperator.TRUE, null, null)),
                LogicalOperator.AND,
                new DateRangeCondition("createdAt", "2026-12-01", "2026-12-30", DateRangePreset.CUSTOM, "Asia/Kolkata"),
                new PaginationCondition(0, 10),
                null
        );

        var page = service.query(false, req, "UNIVERSITY_ADMIN");
        var count = service.count(false, req, "UNIVERSITY_ADMIN");
        var exp = service.export(
                false,
                new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, req, List.of("fullName", "email", "role"), null, false),
                UUID.randomUUID(), "UNIVERSITY_ADMIN"
        );

        assertEquals(1L, page.totalElements());
        assertEquals(1L, count.totalElements());
        assertEquals(page.queryDigest(), count.queryDigest());
        assertEquals(1L, exp.recordCount());
        String csv = new String(exp.content(), StandardCharsets.UTF_8);
        assertTrue(csv.contains("'=HYPERLINK(\"\"bad\"\")"));
        assertTrue(csv.contains("semester.admin@iimt.edu"));
    }

    @Test
    void nonAdminCannotExportAuthDirectory() {
        assertThrows(QueryValidationException.class, () -> service.export(
                false,
                new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, UnifiedQueryRequest.empty(), null, null, false),
                UUID.randomUUID(), "FACULTY"
        ));
    }
}
