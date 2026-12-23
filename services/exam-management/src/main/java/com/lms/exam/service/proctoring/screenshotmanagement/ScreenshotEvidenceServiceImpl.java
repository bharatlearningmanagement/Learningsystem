package com.lms.exam.service.proctoring.screenshotmanagement;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.proctoring.evidence.EvidenceRecord;
import com.lms.exam.service.proctoring.evidence.EvidenceType;
import com.lms.exam.service.proctoring.evidence.EvidenceUploadService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ScreenshotEvidenceServiceImpl implements ScreenshotEvidenceService {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> ALLOWED_SOURCES = Set.of("WEBCAM", "SCREEN_SHARE", "SUPERVISOR_UPLOAD");

    private final JdbcTemplate jdbc;
    private final EvidenceUploadService evidenceUpload;
    private final long maxFileBytes;

    public ScreenshotEvidenceServiceImpl(
            JdbcTemplate jdbc,
            EvidenceUploadService evidenceUpload,
            @Value("${proctoring.screenshot.max-file-bytes:5242880}") long maxFileBytes) {
        this.jdbc = jdbc;
        this.evidenceUpload = evidenceUpload;
        this.maxFileBytes = maxFileBytes;
    }

    @Override
    public Screenshot upload(
            UUID organisationId,
            UUID examId,
            UUID attemptId,
            UUID sessionId,
            UUID candidateId,
            UUID uploadedBy,
            String source,
            String originalFilename,
            byte[] content,
            String candidateDescription,
            String eventDescription) {
        if (!ALLOWED_SOURCES.contains(source)) {
            throw ApiException.badRequest("Source must be WEBCAM, SCREEN_SHARE, or SUPERVISOR_UPLOAD");
        }
        EvidenceType type = switch (source) {
            case "WEBCAM" -> EvidenceType.WEBCAM_SCREENSHOT;
            case "SCREEN_SHARE" -> EvidenceType.SCREEN_SHARE_SCREENSHOT;
            default -> EvidenceType.SUPERVISOR_UPLOAD;
        };
        EvidenceRecord evidence = evidenceUpload.upload(new EvidenceUploadService.UploadRequest(
                organisationId, type, examId, attemptId, candidateId, uploadedBy,
                originalFilename, content, ALLOWED_EXTENSIONS, maxFileBytes, null));

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_screenshots (
                    id, organisation_id, exam_id, exam_attempt_id, session_id, candidate_id,
                    evidence_id, source, candidate_description, event_description, captured_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, organisationId, examId, attemptId, sessionId, candidateId,
                evidence.id(), source, trimOptional(candidateDescription), trimOptional(eventDescription), uploadedBy);
        return jdbc.queryForObject("SELECT * FROM monitoring_screenshots WHERE id = ?", this::map, id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Screenshot> listByExam(UUID organisationId, UUID examId, int page, int size) {
        checkPage(page, size);
        return jdbc.query("""
                SELECT * FROM monitoring_screenshots
                WHERE organisation_id = ? AND exam_id = ?
                ORDER BY captured_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::map, organisationId, examId, size, (long) page * size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Screenshot> listByAttempt(UUID organisationId, UUID attemptId, int page, int size) {
        checkPage(page, size);
        return jdbc.query("""
                SELECT * FROM monitoring_screenshots
                WHERE organisation_id = ? AND exam_attempt_id = ?
                ORDER BY captured_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::map, organisationId, attemptId, size, (long) page * size);
    }

    private Screenshot map(ResultSet rs, int row) throws SQLException {
        return new Screenshot(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("exam_attempt_id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getObject("evidence_id", UUID.class),
                rs.getString("source"),
                rs.getString("candidate_description"),
                rs.getString("event_description"),
                rs.getObject("captured_by", UUID.class),
                rs.getTimestamp("captured_at").toInstant());
    }

    private static String trimOptional(String s) {
        if (s == null || s.isBlank()) return null;
        return s.length() > 2000 ? s.substring(0, 2000) : s.trim();
    }

    private static void checkPage(int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw ApiException.badRequest("Invalid pagination parameters");
    }
}
