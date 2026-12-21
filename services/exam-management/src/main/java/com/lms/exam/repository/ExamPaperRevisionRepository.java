package com.lms.exam.repository;

import com.lms.exam.entity.ExamPaperRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ExamPaperRevisionRepository extends JpaRepository<ExamPaperRevision, UUID> {
    Optional<ExamPaperRevision> findBySnapshotIdAndExamId(UUID snapshotId, UUID examId);

    @Query("""
            select count(revision) > 0 from ExamPaperRevision revision
            join ExamPaperSnapshot snapshot on snapshot.id = revision.snapshotId
            where revision.examId = :examId and snapshot.status = com.lms.exam.domain.PaperSnapshotStatus.DRAFT
            """)
    boolean existsDraftByExamId(@Param("examId") UUID examId);
}
