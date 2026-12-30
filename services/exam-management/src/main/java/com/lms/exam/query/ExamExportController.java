package com.lms.exam.query;

import com.lms.exam.application.ActorContext;
import com.lms.exam.query.model.ExportJobView;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import com.lms.exam.util.AuthRoleUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exports/jobs")
@PreAuthorize("isAuthenticated()")
public class ExamExportController {

    private final ExamUnifiedQueryEngine engine;
    private final ActorContext actor;

    public ExamExportController(ExamUnifiedQueryEngine engine, ActorContext actor) {
        this.engine = engine;
        this.actor = actor;
    }

    @GetMapping("/{jobId}")
    public ExportJobView status(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        return engine.getExportJob(
                jobId, actor.userId(auth), TenantContextHolder.currentUniversityId(),
                AuthRoleUtils.isAdministrator(auth)
        );
    }

    @GetMapping("/{jobId}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        var payload = engine.downloadExportJob(
                jobId, actor.userId(auth), TenantContextHolder.currentUniversityId(),
                AuthRoleUtils.isAdministrator(auth)
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + payload.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, payload.contentType())
                .header("X-Export-Query-Digest", payload.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(payload.totalRecords()))
                .body(payload.content());
    }
}
