package com.lms.exam.repository;

import com.lms.exam.entity.ExamStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExamStatusHistoryRepository extends JpaRepository<ExamStatusHistory, UUID> {
}
