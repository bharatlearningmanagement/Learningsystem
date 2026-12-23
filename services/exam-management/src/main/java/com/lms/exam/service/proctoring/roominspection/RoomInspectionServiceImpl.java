package com.lms.exam.service.proctoring.roominspection;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.proctoring.evidence.EvidenceRecord;
import com.lms.exam.service.proctoring.evidence.EvidenceType;
import com.lms.exam.service.proctoring.evidence.EvidenceUploadService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class RoomInspectionServiceImpl
        implements RoomInspectionService, RoomInspectionRecordingService, RoomInspectionReviewService {

    private static final Set<String> ALLOWED_VIDEO_EXTENSIONS = Set.of("webm", "mp4");
    private static final Set<String> REVIEW_DECISIONS = Set.of("APPROVED", "REJECTED", "REINSPECTION_REQUIRED");

    private final JdbcTemplate jdbc;
    private final EvidenceUploadService evidenceUpload;
    private final ObjectMapper objectMapper;
    private final long maxVideoBytes;

    public RoomInspectionServiceImpl(
            JdbcTemplate jdbc,
            EvidenceUploadService evidenceUpload,
            ObjectMapper objectMapper,
            @Value("${proctoring.room-inspection.max-file-bytes:52428800}") long maxVideoBytes) {
        this.jdbc = jdbc;
        this.evidenceUpload = evidenceUpload;
        this.objectMapper = objectMapper;
        this.maxVideoBytes = maxVideoBytes;
    }

    @Override
    public RoomInspection start(UUID organisationId, UUID examId, UUID candidateId) {
        requireExam(organisationId, examId);
        List<RoomInspection> existing = findOwn(organisationId, examId, candidateId);
        if (!existing.isEmpty()) {
            RoomInspection current = existing.getFirst();
            if ("APPROVED".equals(current.status()) || "PENDING_REVIEW".equals(current.status())) {
                return current;
            }
            jdbc.update("""
                    UPDATE room_inspections SET status = 'IN_PROGRESS', updated_at = clock_timestamp(),
                        version = version + 1 WHERE id = ?
                    """, current.id());
            appendHistory(current.id(), candidateId, "STARTED", current.status(), "IN_PROGRESS",
                    "Guided room inspection started");
            return find(organisationId, examId, current.id(), false);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO room_inspections (id, organisation_id, exam_id, candidate_id, status)
                VALUES (?, ?, ?, ?, 'IN_PROGRESS')
                """, id, organisationId, examId, candidateId);
        appendHistory(id, candidateId, "STARTED", null, "IN_PROGRESS", "Guided room inspection started");
        return find(organisationId, examId, id, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomInspection> findOwn(UUID organisationId, UUID examId, UUID candidateId) {
        requireExam(organisationId, examId);
        return jdbc.query("""
                SELECT * FROM room_inspections
                WHERE organisation_id = ? AND exam_id = ? AND candidate_id = ?
                """, this::map, organisationId, examId, candidateId);
    }

    @Override
    public RoomInspection uploadRecording(
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            String originalFilename,
            byte[] content,
            List<String> completedSteps,
            String candidateNotes) {
        requireExam(organisationId, examId);
        if (completedSteps == null || completedSteps.isEmpty()) {
            throw ApiException.badRequest("At least one guided room inspection step must be completed");
        }
        List<String> existingStatus = jdbc.query(
                "SELECT status FROM room_inspections WHERE exam_id = ? AND candidate_id = ? FOR UPDATE",
                (rs, row) -> rs.getString("status"), examId, candidateId);
        if (!existingStatus.isEmpty()) {
            String status = existingStatus.getFirst();
            if ("APPROVED".equals(status) || "PENDING_REVIEW".equals(status)) {
                throw ApiException.conflict("Room inspection is already " + status.toLowerCase());
            }
        }

        EvidenceRecord evidence = evidenceUpload.upload(new EvidenceUploadService.UploadRequest(
                organisationId, EvidenceType.ROOM_INSPECTION_VIDEO, examId, null, candidateId, candidateId,
                originalFilename, content, ALLOWED_VIDEO_EXTENSIONS, maxVideoBytes, null));

        String stepsJson = toJson(completedSteps);
        String sanitizedNotes = sanitizeOptional(candidateNotes);

        if (existingStatus.isEmpty()) {
            UUID id = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO room_inspections (id, organisation_id, exam_id, candidate_id, evidence_id,
                        status, guidance_steps_completed, candidate_notes)
                    VALUES (?, ?, ?, ?, ?, 'PENDING_REVIEW', CAST(? AS jsonb), ?)
                    """, id, organisationId, examId, candidateId, evidence.id(), stepsJson, sanitizedNotes);
            appendHistory(id, candidateId, "SUBMITTED", null, "PENDING_REVIEW", sanitizedNotes);
            return find(organisationId, examId, id, false);
        } else {
            UUID id = jdbc.queryForObject(
                    "SELECT id FROM room_inspections WHERE exam_id = ? AND candidate_id = ?",
                    UUID.class, examId, candidateId);
            String previous = existingStatus.getFirst();
            jdbc.update("""
                    UPDATE room_inspections
                    SET evidence_id = ?, status = 'PENDING_REVIEW',
                        guidance_steps_completed = CAST(? AS jsonb),
                        candidate_notes = ?, reviewed_by = NULL, reviewed_at = NULL, review_notes = NULL,
                        updated_at = clock_timestamp(), version = version + 1
                    WHERE id = ?
                    """, evidence.id(), stepsJson, sanitizedNotes, id);
            appendHistory(id, candidateId, "RESUBMITTED", previous, "PENDING_REVIEW", sanitizedNotes);
            return find(organisationId, examId, id, false);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomInspection> list(UUID organisationId, UUID examId, int page, int size) {
        checkPage(page, size);
        requireExam(organisationId, examId);
        return jdbc.query("""
                SELECT * FROM room_inspections
                WHERE organisation_id = ? AND exam_id = ?
                ORDER BY updated_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::map, organisationId, examId, size, (long) page * size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HistoryEntry> history(UUID organisationId, UUID examId, UUID inspectionId, int page, int size) {
        checkPage(page, size);
        find(organisationId, examId, inspectionId, false);
        return jdbc.query("""
                SELECT id, actor_id, action, previous_status, new_status, notes, occurred_at
                FROM room_inspection_history WHERE inspection_id = ?
                ORDER BY occurred_at, id LIMIT ? OFFSET ?
                """, (rs, row) -> new HistoryEntry(
                        rs.getObject("id", UUID.class),
                        rs.getObject("actor_id", UUID.class),
                        rs.getString("action"),
                        rs.getString("previous_status"),
                        rs.getString("new_status"),
                        rs.getString("notes"),
                        rs.getTimestamp("occurred_at").toInstant()),
                inspectionId, size, (long) page * size);
    }

    @Override
    public RoomInspection review(
            UUID organisationId,
            UUID examId,
            UUID inspectionId,
            UUID reviewerId,
            long version,
            String decision,
            String notes) {
        String text = requireText(notes, "Review notes");
        if (!REVIEW_DECISIONS.contains(decision)) {
            throw ApiException.badRequest("Decision must be APPROVED, REJECTED, or REINSPECTION_REQUIRED");
        }
        RoomInspection current = find(organisationId, examId, inspectionId, true);
        if (current.candidateId().equals(reviewerId)) {
            throw ApiException.conflict("Candidates cannot review their own room inspection");
        }
        if (!"PENDING_REVIEW".equals(current.status())) {
            throw ApiException.conflict("Only room inspections pending review can be decided");
        }
        if (current.version() != version) {
            throw ApiException.conflict("Room inspection has changed; reload and try again");
        }
        jdbc.update("""
                UPDATE room_inspections
                SET status = ?, reviewed_by = ?, reviewed_at = clock_timestamp(),
                    review_notes = ?, updated_at = clock_timestamp(), version = version + 1
                WHERE id = ?
                """, decision, reviewerId, text, inspectionId);
        appendHistory(inspectionId, reviewerId, decision, current.status(), decision, text);
        return find(organisationId, examId, inspectionId, false);
    }

    private RoomInspection find(UUID organisationId, UUID examId, UUID inspectionId, boolean lock) {
        var rows = jdbc.query("""
                SELECT * FROM room_inspections
                WHERE organisation_id = ? AND exam_id = ? AND id = ?
                """ + (lock ? " FOR UPDATE" : ""), this::map, organisationId, examId, inspectionId);
        if (rows.isEmpty()) throw ApiException.notFound("Room inspection");
        return rows.getFirst();
    }

    private void appendHistory(UUID inspectionId, UUID actorId, String action,
            String previousStatus, String newStatus, String notes) {
        jdbc.update("""
                INSERT INTO room_inspection_history
                    (id, inspection_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), inspectionId, actorId, action, previousStatus, newStatus, notes);
    }

    private void requireExam(UUID organisationId, UUID examId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ?)",
                Boolean.class, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private RoomInspection map(ResultSet rs, int row) throws SQLException {
        return new RoomInspection(
                rs.getObject("id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getObject("evidence_id", UUID.class),
                rs.getString("status"),
                parseSteps(rs.getString("guidance_steps_completed")),
                rs.getString("candidate_notes"),
                rs.getObject("reviewed_by", UUID.class),
                rs.getTimestamp("reviewed_at") == null ? null : rs.getTimestamp("reviewed_at").toInstant(),
                rs.getString("review_notes"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private String toJson(List<String> steps) {
        try {
            return objectMapper.writeValueAsString(steps);
        } catch (Exception e) {
            throw ApiException.badRequest("Invalid guidance steps");
        }
    }

    private List<String> parseSteps(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return Arrays.asList(objectMapper.readValue(json, String[].class));
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank() || value.length() > 2000) {
            throw ApiException.badRequest(field + " must contain between 1 and 2000 characters");
        }
        return value.trim();
    }

    private static String sanitizeOptional(String value) {
        if (value == null || value.isBlank()) return null;
        return value.length() > 2000 ? value.substring(0, 2000) : value.trim();
    }

    private static void checkPage(int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw ApiException.badRequest("Invalid pagination parameters");
    }
}
