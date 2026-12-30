package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsLearningProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsLearningProgressRepository extends JpaRepository<LmsLearningProgress, UUID> {
    Optional<LmsLearningProgress> findByUniversityIdAndStudentIdAndItemTypeAndItemId(
            UUID universityId, UUID studentId, String itemType, UUID itemId);
    List<LmsLearningProgress> findByUniversityIdAndStudentId(UUID universityId, UUID studentId);
    List<LmsLearningProgress> findByUniversityIdAndStudentIdAndSubjectId(UUID universityId, UUID studentId, UUID subjectId);
    long countByUniversityIdAndStudentIdAndSubjectId(UUID universityId, UUID studentId, UUID subjectId);
    long countByUniversityId(UUID universityId);
}
