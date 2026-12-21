package com.lms.exam.repository;

import com.lms.exam.bean.response.ProctorEventResponse;
import com.lms.exam.bean.response.ProctorAlertResponse;
import com.lms.exam.entity.ExamProctorEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;

import java.util.UUID;
import java.util.Optional;

public interface ExamProctorEventRepository extends JpaRepository<ExamProctorEvent, UUID> {
    @Query("""
            select new com.lms.exam.bean.response.ProctorEventResponse(
                event.id, event.attemptId, attempt.candidateId, event.eventType,
                event.occurredAt, event.receivedAt, event.metadata)
            from ExamProctorEvent event
            join ExamAttempt attempt on attempt.id = event.attemptId
            where attempt.examId = :examId
            order by event.occurredAt desc
            """)
    Page<ProctorEventResponse> findByExamId(@Param("examId") UUID examId, Pageable pageable);

    @Query("""
            select new com.lms.exam.bean.response.ProctorAlertResponse(
                event.id, event.attemptId, attempt.candidateId, event.eventType,
                event.occurredAt, event.receivedAt, event.metadata, event.acknowledgedAt, event.acknowledgedBy)
            from ExamProctorEvent event
            join ExamAttempt attempt on attempt.id = event.attemptId
            where attempt.examId = :examId and (:unacknowledgedOnly = false or event.acknowledgedAt is null)
            """)
    Page<ProctorAlertResponse> findAlerts(@Param("examId") UUID examId,
            @Param("unacknowledgedOnly") boolean unacknowledgedOnly, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select event from ExamProctorEvent event
            where event.id = :eventId and exists (
                select attempt.id from ExamAttempt attempt
                where attempt.id = event.attemptId and attempt.examId = :examId)
            """)
    Optional<ExamProctorEvent> findLockedForExam(@Param("eventId") UUID eventId, @Param("examId") UUID examId);
}
