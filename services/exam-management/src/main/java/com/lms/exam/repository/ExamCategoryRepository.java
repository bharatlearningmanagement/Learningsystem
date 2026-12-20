package com.lms.exam.repository;

import com.lms.exam.entity.ExamCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;
import java.util.Optional;

public interface ExamCategoryRepository extends JpaRepository<ExamCategory, UUID> {
    Optional<ExamCategory> findByIdAndActiveTrue(UUID id);
    Page<ExamCategory> findByActiveTrueOrderByNameAsc(Pageable pageable);
}
