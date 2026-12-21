package com.lms.exam.service.proctoring.admitcardverification;

import com.lms.exam.application.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdmitCardVerificationServiceImpl implements AdmitCardVerificationService {
    private static final String SELECT_ADMIT_CARD = """
            SELECT ac.* FROM exam_admit_cards ac JOIN examinations e ON e.id = ac.exam_id
            """;

    private final JdbcTemplate jdbc;

    public AdmitCardVerificationServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdmitCardUploadService.AdmitCard> list(UUID organisationId, UUID examId, int page, int size) {
        checkPage(page, size);
        requireExam(organisationId, examId);
        return jdbc.query(SELECT_ADMIT_CARD + """
                WHERE e.organisation_id = ? AND ac.exam_id = ?
                ORDER BY ac.created_at DESC, ac.id DESC LIMIT ? OFFSET ?
                """, this::map, organisationId, examId, size, (long) page * size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdmitCardVerification> history(UUID organisationId, UUID examId, UUID admitCardId, int page, int size) {
        checkPage(page, size);
        find(organisationId, examId, admitCardId, false);
        return jdbc.query("""
                SELECT * FROM admit_card_verifications WHERE admit_card_id = ?
                ORDER BY occurred_at, id LIMIT ? OFFSET ?
                """, (rs, row) -> new AdmitCardVerification(rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class), rs.getString("action"), rs.getString("previous_status"),
                rs.getString("new_status"), rs.getString("notes"), rs.getTimestamp("occurred_at").toInstant()),
                admitCardId, size, (long) page * size);
    }

    @Override
    public AdmitCardUploadService.AdmitCard review(UUID organisationId, UUID examId, UUID admitCardId, UUID actorId,
            long version, String status, String notes) {
        String text = requireText(notes, "Review notes");
        if (!Set.of("APPROVED", "REJECTED").contains(status)) {
            throw ApiException.badRequest("Status must be APPROVED or REJECTED");
        }
        AdmitCardUploadService.AdmitCard current = find(organisationId, examId, admitCardId, true);
        if (!"PENDING_REVIEW".equals(current.status())) {
            throw ApiException.conflict("Only admit cards pending review can be approved or rejected");
        }
        if (current.version() != version) throw ApiException.conflict("Admit card has changed; reload and try again");
        jdbc.update("""
                UPDATE exam_admit_cards SET status = ?, reviewed_by = ?, reviewed_at = CURRENT_TIMESTAMP,
                    review_notes = ?, updated_at = CURRENT_TIMESTAMP, version = version + 1 WHERE id = ?
                """, status, actorId, text, admitCardId);
        jdbc.update("""
                INSERT INTO admit_card_verifications (id, admit_card_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), admitCardId, actorId, status, current.status(), status, text);
        return find(organisationId, examId, admitCardId, false);
    }

    private AdmitCardUploadService.AdmitCard find(UUID organisationId, UUID examId, UUID admitCardId, boolean lock) {
        var results = jdbc.query(SELECT_ADMIT_CARD + """
                WHERE e.organisation_id = ? AND ac.exam_id = ? AND ac.id = ?
                """ + (lock ? " FOR UPDATE OF ac" : ""), this::map, organisationId, examId, admitCardId);
        if (results.isEmpty()) throw ApiException.notFound("Admit card");
        return results.getFirst();
    }

    private void requireExam(UUID organisationId, UUID examId) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ?)",
                Boolean.class, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private static void checkPage(int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw ApiException.badRequest("Invalid pagination parameters");
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) throw ApiException.badRequest(field + " is required");
        return value.trim();
    }

    private AdmitCardUploadService.AdmitCard map(ResultSet rs, int row) throws SQLException {
        return new AdmitCardUploadService.AdmitCard(rs.getObject("id", UUID.class), rs.getObject("exam_id", UUID.class),
                rs.getObject("candidate_id", UUID.class), rs.getObject("evidence_id", UUID.class),
                rs.getString("status"), rs.getString("declared_name"), rs.getString("declared_enrolment_number"),
                rs.getString("extraction_status"), rs.getObject("reviewed_by", UUID.class),
                rs.getTimestamp("reviewed_at") == null ? null : rs.getTimestamp("reviewed_at").toInstant(),
                rs.getString("review_notes"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), rs.getLong("version"));
    }
}
