package com.lms.exam.repository;

import com.lms.exam.entity.ExamExaminerDelegation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamExaminerDelegationRepository extends JpaRepository<ExamExaminerDelegation, UUID> {
    boolean existsByExamIdAndExaminerId(UUID examId, UUID examinerId);
    Optional<ExamExaminerDelegation> findByExamIdAndExaminerId(UUID examId, UUID examinerId);
    List<ExamExaminerDelegation> findByExamIdOrderByGrantedAtAsc(UUID examId);
}
