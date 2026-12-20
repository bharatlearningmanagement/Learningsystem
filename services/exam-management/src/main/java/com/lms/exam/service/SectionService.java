package com.lms.exam.service;

import com.lms.exam.entity.ExamSection;

import java.util.List;
import java.util.UUID;
import java.math.BigDecimal;

public interface SectionService {
    ExamSection create(UUID organisationId, UUID examId, UUID actorId, boolean administrator, SectionCommand command);
    List<ExamSection> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    ExamSection get(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator);
    ExamSection update(
            UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator,
            SectionCommand command);
    void delete(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator);
    void reorder(UUID organisationId, UUID examId, UUID actorId, boolean administrator, List<UUID> sectionIds);
    SectionSummary summary(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator);
    List<SectionSummary> summaries(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    record SectionSummary(ExamSection section, long questionCount, BigDecimal totalMarks) {
    }

    record SectionCommand(String name, String description, int sequence, Integer durationMinutes,
                          boolean negativeMarking) {}
}
