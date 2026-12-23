package com.lms.exam.service.proctoring.recordingmanagement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Manages chunked examination video recordings, upload retry/resumption, missing chunk
 * detection, integrity verification, and finalisation. Binaries are stored via the
 * shared evidence subsystem.
 */
public interface RecordingService {

    Recording startRecording(
            UUID organisationId,
            UUID examId,
            UUID attemptId,
            UUID sessionId,
            UUID candidateId,
            String recordingType);

    ChunkRecord uploadChunk(
            UUID organisationId,
            UUID recordingId,
            UUID candidateId,
            int chunkSequence,
            String originalFilename,
            byte[] content,
            Integer durationMs);

    Recording finalizeRecording(
            UUID organisationId,
            UUID recordingId,
            UUID actorId,
            Integer expectedChunks);

    List<Integer> findMissingChunkSequences(UUID organisationId, UUID recordingId);

    List<Recording> listByExam(UUID organisationId, UUID examId, int page, int size);

    List<ChunkRecord> listChunks(UUID organisationId, UUID recordingId);

    record Recording(
            UUID id,
            UUID examId,
            UUID examAttemptId,
            UUID sessionId,
            UUID candidateId,
            String recordingType,
            String status,
            Integer expectedChunks,
            int receivedChunks,
            long totalSizeBytes,
            Instant startedAt,
            Instant endedAt,
            Instant finalizedAt,
            long version) {}

    record ChunkRecord(
            UUID id,
            UUID recordingId,
            int chunkSequence,
            UUID evidenceId,
            long sizeBytes,
            String sha256Hash,
            Integer durationMs,
            Instant uploadedAt) {}
}
