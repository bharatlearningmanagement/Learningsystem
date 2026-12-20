package com.lms.exam.repository;

import com.lms.exam.entity.ExamSectionRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ExamSectionRuleRepository extends JpaRepository<ExamSectionRule, UUID> {
    Optional<ExamSectionRule> findBySectionId(UUID sectionId);
}
