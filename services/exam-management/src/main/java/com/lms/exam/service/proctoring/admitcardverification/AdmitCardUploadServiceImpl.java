package com.lms.exam.service.proctoring.admitcardverification;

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
public class AdmitCardUploadServiceImpl implements AdmitCardUploadService {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "jpg", "jpeg", "png");

    private final JdbcTemplate jdbc;
    private final EvidenceUploadService evidenceUpload;
    private final AdmitCardFieldExtractor fieldExtractor;
    private final long maxFileSizeBytes;

    public AdmitCardUploadServiceImpl(JdbcTemplate jdbc, EvidenceUploadService evidenceUpload,
            AdmitCardFieldExtractor fieldExtractor,
            @Value("${proctoring.evidence.admit-card.max-file-bytes:5242880}") long maxFileSizeBytes) {
        this.jdbc = jdbc;
        this.evidenceUpload = evidenceUpload;
        this.fieldExtractor = fieldExtractor;
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    @Override
    public AdmitCard upload(UUID organisationId, UUID examId, UUID candidateId, String originalFilename,
            byte[] content, String declaredName, String declaredEnrolmentNumber) {
        requireExam(organisationId, examId);
        String text = requireText(declaredName, "Declared name");
        String enrolment = requireText(declaredEnrolmentNumber, "Declared enrolment number");

        List<String> existingStatus = jdbc.query(
                "SELECT status FROM exam_admit_cards WHERE exam_id = ? AND candidate_id = ? FOR UPDATE",
                (rs, row) -> rs.getString("status"), examId, candidateId);
        if (!existingStatus.isEmpty()) {
            String status = existingStatus.getFirst();
            if ("PENDING_REVIEW".equals(status) || "APPROVED".equals(status)) {
                throw ApiException.conflict("An admit card is already " + status.toLowerCase() + " for this exam");
            }
        }

        EvidenceRecord evidence = evidenceUpload.upload(new EvidenceUploadService.UploadRequest(
                organisationId, EvidenceType.ADMIT_CARD, examId, null, candidateId, candidateId,
                originalFilename, content, ALLOWED_EXTENSIONS, maxFileSizeBytes, null));

        AdmitCardFieldExtractor.ExtractionResult extraction = fieldExtractor.extract(content, evidence.contentType());
        String extractionStatus = extraction.available() ? "EXTRACTED" : "UNAVAILABLE";

        if (existingStatus.isEmpty()) {
            jdbc.update("""
                    INSERT INTO exam_admit_cards (id, exam_id, candidate_id, evidence_id, status,
                        declared_name, declared_enrolment_number, extraction_status)
                    VALUES (?, ?, ?, ?, 'PENDING_REVIEW', ?, ?, ?)
                    """, UUID.randomUUID(), examId, candidateId, evidence.id(), text, enrolment, extractionStatus);
        } else {
            jdbc.update("""
                    UPDATE exam_admit_cards SET evidence_id = ?, status = 'PENDING_REVIEW', declared_name = ?,
                        declared_enrolment_number = ?, extraction_status = ?, reviewed_by = NULL, reviewed_at = NULL,
                        review_notes = NULL, updated_at = CURRENT_TIMESTAMP, version = version + 1
                    WHERE exam_id = ? AND candidate_id = ?
                    """, evidence.id(), text, enrolment, extractionStatus, examId, candidateId);
        }
        appendHistory(organisationId, examId, candidateId, candidateId,
                existingStatus.isEmpty() ? "SUBMITTED" : "RESUBMITTED", existingStatus.isEmpty() ? null : existingStatus.getFirst(),
                "PENDING_REVIEW", null);
        return findOwn(organisationId, examId, candidateId).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdmitCard> findOwn(UUID organisationId, UUID examId, UUID candidateId) {
        requireExam(organisationId, examId);
        return jdbc.query("""
                SELECT ac.* FROM exam_admit_cards ac JOIN examinations e ON e.id = ac.exam_id
                WHERE e.organisation_id = ? AND ac.exam_id = ? AND ac.candidate_id = ?
                """, this::map, organisationId, examId, candidateId);
    }

    private void appendHistory(UUID organisationId, UUID examId, UUID candidateId, UUID actorId,
            String action, String previousStatus, String newStatus, String notes) {
        UUID admitCardId = jdbc.queryForObject(
                "SELECT id FROM exam_admit_cards WHERE exam_id = ? AND candidate_id = ?",
                UUID.class, examId, candidateId);
        jdbc.update("""
                INSERT INTO admit_card_verifications (id, admit_card_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), admitCardId, actorId, action, previousStatus, newStatus, notes);
    }

    private void requireExam(UUID organisationId, UUID examId) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ?)",
                Boolean.class, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) throw ApiException.badRequest(field + " is required");
        return value.trim();
    }

    private AdmitCard map(ResultSet rs, int row) throws SQLException {
        return new AdmitCard(rs.getObject("id", UUID.class), rs.getObject("exam_id", UUID.class),
                rs.getObject("candidate_id", UUID.class), rs.getObject("evidence_id", UUID.class),
                rs.getString("status"), rs.getString("declared_name"), rs.getString("declared_enrolment_number"),
                rs.getString("extraction_status"), rs.getObject("reviewed_by", UUID.class),
                rs.getTimestamp("reviewed_at") == null ? null : rs.getTimestamp("reviewed_at").toInstant(),
                rs.getString("review_notes"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), rs.getLong("version"));
    }
}
