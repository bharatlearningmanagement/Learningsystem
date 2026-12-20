package com.lms.exam.repository;

import com.lms.exam.api.response.ProctorEventResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ExamProctorEventRepository extends JpaRepository<com.lms.exam.entity.ExamProctorEvent, UUID> {
    @Query("""
            select new com.lms.exam.api.response.ProctorEventResponse(
                event.id, event.attemptId, attempt.candidateId, event.eventType,
                event.occurredAt, event.receivedAt, event.metadata)
            from ExamProctorEvent event
            join ExamAttempt attempt on attempt.id = event.attemptId
            where attempt.examId = :examId
            order by event.occurredAt desc
            """)
    Page<ProctorEventResponse> findByExamId(@Param("examId") UUID examId, Pageable pageable);
}
