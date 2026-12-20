package com.lms.exam.repository;

import com.lms.exam.entity.ExamAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ExamAuditLogRepository extends JpaRepository<ExamAuditLog, UUID> {
    Page<ExamAuditLog> findByExamIdOrderByCreatedAtDesc(UUID examId, Pageable pageable);
}
