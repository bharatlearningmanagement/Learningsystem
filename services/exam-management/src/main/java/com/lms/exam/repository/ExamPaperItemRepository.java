package com.lms.exam.repository;

import com.lms.exam.entity.ExamPaperItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ExamPaperItemRepository extends JpaRepository<ExamPaperItem, UUID> {
    List<ExamPaperItem> findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(UUID snapshotId);
    long countBySnapshotId(UUID snapshotId);
    long countBySnapshotIdAndSectionId(UUID snapshotId, UUID sectionId);
    boolean existsBySnapshotIdAndQuestionVersionId(UUID snapshotId, UUID questionVersionId);

    @Query("select coalesce(sum(item.marks), 0) from ExamPaperItem item where item.snapshotId = :snapshotId")
    BigDecimal totalMarks(UUID snapshotId);
}
