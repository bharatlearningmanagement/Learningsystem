package com.lms.exam.role.audit;

import com.lms.exam.role.dto.RbacDtos.SecurityAuditResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/role-management/audit-logs")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
public class SecurityAuditController {
    private final JdbcTemplate jdbc;

    public SecurityAuditController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public List<SecurityAuditResponse> listSecurityAuditLogs(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(defaultValue = "50") int limit) {
        int boundedLimit = Math.min(Math.max(limit, 1), 200);
        return jdbc.query("""
                SELECT id, actor_id, university_id, organisation_id, event_type,
                       resource_type, resource_id, outcome, reason, correlation_id, occurred_at
                FROM tenant_security_audit_logs
                WHERE (CAST(? AS UUID) IS NULL OR university_id = ?)
                ORDER BY occurred_at DESC, id DESC
                LIMIT ?
                """, (rs, i) -> new SecurityAuditResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getString("event_type"),
                rs.getString("resource_type"),
                rs.getObject("resource_id", UUID.class),
                rs.getString("outcome"),
                rs.getString("reason"),
                rs.getObject("correlation_id", UUID.class),
                toInstant(rs.getTimestamp("occurred_at"))
        ), universityId, universityId, boundedLimit);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
