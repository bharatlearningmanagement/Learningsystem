package com.lms.exam.service.proctoring.recordingmanagement;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.proctoring.evidence.EvidenceRecord;
import com.lms.exam.service.proctoring.evidence.EvidenceType;
import com.lms.exam.service.proctoring.evidence.EvidenceUploadService;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RecordingServiceImpl implements RecordingService {
    private static final Set<String> ALLOWED_VIDEO_EXTENSIONS = Set.of("webm", "mp4");
    private static final Set<String> ALLOWED_TYPES = Set.of("WEBCAM", "WEBCAM_AUDIO", "SCREEN_SHARE");

    private final JdbcTemplate jdbc;
    private final EvidenceUploadService evidenceUpload;
    private final long maxChunkBytes;

    public RecordingServiceImpl(
            JdbcTemplate jdbc,
            EvidenceUploadService evidenceUpload,
            @Value("${proctoring.recording.max-chunk-bytes:10485760}") long maxChunkBytes) {
        this.jdbc = jdbc;
        this.evidenceUpload = evidenceUpload;
        this.maxChunkBytes = maxChunkBytes;
    }

    @Override
    public Recording startRecording(
            UUID organisationId,
            UUID examId,
            UUID attemptId,
            UUID sessionId,
            UUID candidateId,
            String recordingType) {
        if (!ALLOWED_TYPES.contains(recordingType)) {
            throw ApiException.badRequest("recordingType must be WEBCAM, WEBCAM_AUDIO, or SCREEN_SHARE");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_recordings (
                    id, organisation_id, exam_id, exam_attempt_id, session_id, candidate_id,
                    recording_type, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'RECORDING')
                """, id, organisationId, examId, attemptId, sessionId, candidateId, recordingType);
        return find(organisationId, id, false);
    }

    @Override
    public ChunkRecord uploadChunk(
            UUID organisationId,
            UUID recordingId,
            UUID candidateId,
            int chunkSequence,
            String originalFilename,
            byte[] content,
            Integer durationMs) {
        if (chunkSequence < 0) throw ApiException.badRequest("chunkSequence must be >= 0");
        Recording rec = find(organisationId, recordingId, true);
        if (!rec.candidateId().equals(candidateId)) {
            throw ApiException.conflict("You may only upload chunks for your own recording");
        }
        if ("FINALIZED".equals(rec.status())) {
            throw ApiException.conflict("Recording has already been finalised");
        }

        // Idempotent retry: return existing chunk if sequence was already uploaded.
        List<ChunkRecord> existing = jdbc.query(
                "SELECT * FROM monitoring_recording_chunks WHERE recording_id = ? AND chunk_sequence = ?",
                this::mapChunk, recordingId, chunkSequence);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }

        EvidenceRecord evidence = evidenceUpload.upload(new EvidenceUploadService.UploadRequest(
                organisationId, EvidenceType.EXAM_RECORDING, rec.examId(), rec.examAttemptId(),
                candidateId, candidateId, originalFilename, content, ALLOWED_VIDEO_EXTENSIONS,
                maxChunkBytes, null));

        UUID chunkId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_recording_chunks (
                    id, recording_id, chunk_sequence, evidence_id, size_bytes, sha256_hash, duration_ms)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, chunkId, recordingId, chunkSequence, evidence.id(),
                evidence.sizeBytes(), evidence.sha256Hash(), durationMs);

        jdbc.update("""
                UPDATE monitoring_recordings
                SET status = 'UPLOADING',
                    received_chunks = received_chunks + 1,
                    total_size_bytes = total_size_bytes + ?,
                    version = version + 1
                WHERE id = ?
                """, evidence.sizeBytes(), recordingId);
        return jdbc.queryForObject("SELECT * FROM monitoring_recording_chunks WHERE id = ?", this::mapChunk, chunkId);
    }

    @Override
    public Recording finalizeRecording(
            UUID organisationId,
            UUID recordingId,
            UUID actorId,
            Integer expectedChunks) {
        Recording rec = find(organisationId, recordingId, true);
        List<Integer> missing = findMissingInternal(recordingId, expectedChunks);
        String finalStatus = missing.isEmpty() ? "FINALIZED" : "INCOMPLETE";
        jdbc.update("""
                UPDATE monitoring_recordings
                SET status = ?,
                    expected_chunks = ?,
                    ended_at = COALESCE(ended_at, clock_timestamp()),
                    finalized_at = clock_timestamp(),
                    version = version + 1
                WHERE id = ?
                """, finalStatus, expectedChunks, recordingId);
        return find(organisationId, recordingId, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Integer> findMissingChunkSequences(UUID organisationId, UUID recordingId) {
        Recording rec = find(organisationId, recordingId, false);
        return findMissingInternal(recordingId, rec.expectedChunks());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Recording> listByExam(UUID organisationId, UUID examId, int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw ApiException.badRequest("Invalid pagination parameters");
        return jdbc.query("""
                SELECT * FROM monitoring_recordings
                WHERE organisation_id = ? AND exam_id = ?
                ORDER BY started_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::mapRecording, organisationId, examId, size, (long) page * size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChunkRecord> listChunks(UUID organisationId, UUID recordingId) {
        find(organisationId, recordingId, false);
        return jdbc.query(
                "SELECT * FROM monitoring_recording_chunks WHERE recording_id = ? ORDER BY chunk_sequence",
                this::mapChunk, recordingId);
    }

    private List<Integer> findMissingInternal(UUID recordingId, Integer expectedChunks) {
        List<Integer> received = jdbc.query(
                "SELECT chunk_sequence FROM monitoring_recording_chunks WHERE recording_id = ? ORDER BY chunk_sequence",
                (rs, row) -> rs.getInt("chunk_sequence"), recordingId);
        if (expectedChunks == null) {
            if (received.isEmpty()) return List.of();
            int max = received.getLast();
            Set<Integer> present = new HashSet<>(received);
            List<Integer> missing = new ArrayList<>();
            for (int i = 0; i <= max; i++) {
                if (!present.contains(i)) missing.add(i);
            }
            return missing;
        }
        Set<Integer> present = new HashSet<>(received);
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < expectedChunks; i++) {
            if (!present.contains(i)) missing.add(i);
        }
        return missing;
    }

    private Recording find(UUID organisationId, UUID recordingId, boolean lock) {
        var rows = jdbc.query(
                "SELECT * FROM monitoring_recordings WHERE organisation_id = ? AND id = ?" + (lock ? " FOR UPDATE" : ""),
                this::mapRecording, organisationId, recordingId);
        if (rows.isEmpty()) throw ApiException.notFound("Recording");
        return rows.getFirst();
    }

    private Recording mapRecording(ResultSet rs, int row) throws SQLException {
        Integer expected = rs.getObject("expected_chunks") == null ? null : rs.getInt("expected_chunks");
        return new Recording(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("exam_attempt_id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getString("recording_type"),
                rs.getString("status"),
                expected,
                rs.getInt("received_chunks"),
                rs.getLong("total_size_bytes"),
                rs.getTimestamp("started_at").toInstant(),
                rs.getTimestamp("ended_at") == null ? null : rs.getTimestamp("ended_at").toInstant(),
                rs.getTimestamp("finalized_at") == null ? null : rs.getTimestamp("finalized_at").toInstant(),
                rs.getLong("version"));
    }

    private ChunkRecord mapChunk(ResultSet rs, int row) throws SQLException {
        Integer duration = rs.getObject("duration_ms") == null ? null : rs.getInt("duration_ms");
        return new ChunkRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("recording_id", UUID.class),
                rs.getInt("chunk_sequence"),
                rs.getObject("evidence_id", UUID.class),
                rs.getLong("size_bytes"),
                rs.getString("sha256_hash"),
                duration,
                rs.getTimestamp("uploaded_at").toInstant());
    }
}
