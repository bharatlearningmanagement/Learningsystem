package com.lms.exam.repository;

import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.domain.PaperSnapshotStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamPaperSnapshotRepository extends JpaRepository<ExamPaperSnapshot, UUID> {
    List<ExamPaperSnapshot> findByExamIdOrderByVersionNoDesc(UUID examId);
    Optional<ExamPaperSnapshot> findByIdAndExamId(UUID id, UUID examId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ExamPaperSnapshot s where s.id = :id and s.examId = :examId")
    Optional<ExamPaperSnapshot> findLockedByIdAndExamId(@Param("id") UUID id, @Param("examId") UUID examId);
    Optional<ExamPaperSnapshot> findByIdAndExamIdAndStatus(
            UUID id, UUID examId, PaperSnapshotStatus status);
    Optional<ExamPaperSnapshot> findFirstByExamIdAndStatusOrderByVersionNoDesc(
            UUID examId, PaperSnapshotStatus status);
}
