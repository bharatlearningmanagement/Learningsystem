package com.lms.exam.repository;

import com.lms.exam.entity.ExamSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamSectionRepository extends JpaRepository<ExamSection, UUID> {
    List<ExamSection> findByExamIdOrderBySequenceAsc(UUID examId);
    Optional<ExamSection> findByIdAndExamId(UUID id, UUID examId);
}
