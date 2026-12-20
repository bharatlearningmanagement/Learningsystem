package com.lms.exam.repository;

import com.lms.exam.entity.ExamAssignmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExamAssignmentHistoryRepository extends JpaRepository<ExamAssignmentHistory, UUID> {
}
