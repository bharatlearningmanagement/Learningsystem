package com.lms.exam.repository;

import com.lms.exam.entity.ExamAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExamAuditLogRepository extends JpaRepository<ExamAuditLog, UUID> {
}
