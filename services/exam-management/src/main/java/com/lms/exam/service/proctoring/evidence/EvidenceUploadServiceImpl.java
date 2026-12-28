package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.documentverification.DocumentMalwareScanner;
import java.io.ByteArrayInputStream;
import com.lms.exam.config.DomainConfigurationProperties;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EvidenceUploadServiceImpl implements EvidenceUploadService {
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "pdf", "application/pdf",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp",
            "webm", "video/webm",
            "mp4", "video/mp4");

    private final JdbcTemplate jdbc;
    private final EvidenceStorageService storage;
    private final EvidenceIntegrityService integrity;
    private final EvidenceAuditService audit;
    private final FileSignatureValidator signatureValidator;
    private final DocumentMalwareScanner malwareScanner;

    public EvidenceUploadServiceImpl(
            JdbcTemplate jdbc,
            EvidenceStorageService storage,
            EvidenceIntegrityService integrity,
            EvidenceAuditService audit,
            FileSignatureValidator signatureValidator,
            DocumentMalwareScanner malwareScanner) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.integrity = integrity;
        this.audit = audit;
        this.signatureValidator = signatureValidator;
        this.malwareScanner = malwareScanner;
    }

    @Override
    public EvidenceRecord upload(UploadRequest request) {
        if (request.content() == null || request.content().length == 0) {
            throw ApiException.badRequest("Uploaded file is empty");
        }
        if (request.content().length > request.maxSizeBytes()) {
            throw ApiException.badRequest("Uploaded file exceeds the maximum allowed size");
        }
        signatureValidator.requireValid(request.originalFilename(), request.content(), request.allowedExtensions());
        malwareScanner.requireClean(new ByteArrayInputStream(request.content()));

        String extension = extensionOf(request.originalFilename());
        String contentType = CONTENT_TYPES.getOrDefault(extension, "application/octet-stream");
        String hash = integrity.sha256Hex(request.content());
        UUID evidenceId = UUID.randomUUID();
        String storageKey = "%s/%04d/%02d/%s.%s".formatted(
                request.evidenceType().toLowerCase(Locale.ROOT),
                Instant.now().atZone(ZoneOffset.UTC).getYear(),
                Instant.now().atZone(ZoneOffset.UTC).getMonthValue(),
                evidenceId, extension);

        storage.write(storageKey, request.content());
        try {
            jdbc.update("""
                    INSERT INTO proctoring_evidence (id, organisation_id, evidence_type, exam_id, exam_attempt_id,
                        candidate_id, uploaded_by, storage_key, content_type, original_filename, size_bytes,
                        sha256_hash, status, retention_expires_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                    """, evidenceId, request.organisationId(), request.evidenceType(), request.examId(),
                    request.examAttemptId(), request.candidateId(), request.uploadedBy(), storageKey, contentType,
                    request.originalFilename(), (long) request.content().length, hash,
                    request.retentionExpiresAt());
        } catch (RuntimeException exception) {
            storage.delete(storageKey);
            throw exception;
        }
        audit.record(request.organisationId(), evidenceId, request.uploadedBy(), "UPLOADED",
                Map.of("evidenceType", request.evidenceType(), "sizeBytes", request.content().length));
        return find(evidenceId);
    }

    private EvidenceRecord find(UUID evidenceId) {
        return jdbc.queryForObject("SELECT * FROM proctoring_evidence WHERE id = ?",
                (rs, row) -> new EvidenceRecord(
                        rs.getObject("id", UUID.class),
                        rs.getObject("organisation_id", UUID.class),
                        DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.EVIDENCE_TYPE, rs.getString("evidence_type")),
                        rs.getObject("exam_id", UUID.class),
                        rs.getObject("exam_attempt_id", UUID.class),
                        rs.getObject("candidate_id", UUID.class),
                        rs.getObject("uploaded_by", UUID.class),
                        rs.getString("storage_key"),
                        rs.getString("content_type"),
                        rs.getString("original_filename"),
                        rs.getLong("size_bytes"),
                        rs.getString("sha256_hash"),
                        rs.getString("status"),
                        rs.getTimestamp("retention_expires_at") == null ? null
                                : rs.getTimestamp("retention_expires_at").toInstant(),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("deleted_at") == null ? null : rs.getTimestamp("deleted_at").toInstant(),
                        rs.getLong("version")),
                evidenceId);
    }

    private static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
