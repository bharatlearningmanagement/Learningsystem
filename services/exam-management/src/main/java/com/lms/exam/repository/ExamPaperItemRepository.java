package com.lms.exam.repository;

import com.lms.exam.entity.ExamPaperItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.query.Param;

public interface ExamPaperItemRepository extends JpaRepository<ExamPaperItem, UUID> {
    List<ExamPaperItem> findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(UUID snapshotId);
    long countBySnapshotId(UUID snapshotId);
    long countBySnapshotIdAndSectionId(UUID snapshotId, UUID sectionId);
    boolean existsBySnapshotIdAndQuestionVersionId(UUID snapshotId, UUID questionVersionId);

    @Query("select coalesce(sum(item.marks), 0) from ExamPaperItem item where item.snapshotId = :snapshotId")
    BigDecimal totalMarks(UUID snapshotId);

    @Query("select coalesce(sum(item.marks), 0) from ExamPaperItem item "
            + "where item.snapshotId = :snapshotId and item.sectionId = :sectionId")
    BigDecimal totalMarksBySection(@Param("snapshotId") UUID snapshotId,
                                   @Param("sectionId") UUID sectionId);

    @Query("select item.sectionId as sectionId, count(item) as questionCount, "
            + "coalesce(sum(item.marks), 0) as totalMarks from ExamPaperItem item "
            + "where item.snapshotId = :snapshotId group by item.sectionId")
    List<SectionPaperTotals> sectionTotals(@Param("snapshotId") UUID snapshotId);

    interface SectionPaperTotals {
        UUID getSectionId();
        long getQuestionCount();
        BigDecimal getTotalMarks();
    }
}
