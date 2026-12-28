package com.lms.exam.repository;

import com.lms.exam.entity.ExamSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.Instant;
import java.util.UUID;

public interface ExamScheduleRepository extends JpaRepository<ExamSchedule, UUID> {
    List<ExamSchedule> findByExamIdOrderByStartTimeAsc(UUID examId);
    Optional<ExamSchedule> findByIdAndExamId(UUID id, UUID examId);
    boolean existsByExamIdAndStatus(UUID examId, String status);
    boolean existsByExamIdAndStatusAndEndTimeAfter(
            UUID examId, String status, Instant endTime);
}
