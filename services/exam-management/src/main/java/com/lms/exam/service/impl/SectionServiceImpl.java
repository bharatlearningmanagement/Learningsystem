package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.SectionService;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class SectionServiceImpl implements SectionService {
    private final ExamSectionRepository sections;
    private final ExaminationRepository examinations;

    public SectionServiceImpl(ExamSectionRepository sections, ExaminationRepository examinations) {
        this.sections = sections;
        this.examinations = examinations;
    }

    @Override
    public ExamSection create(UUID organisationId, UUID examId, UUID actorId,
                              boolean administrator, SectionCommand command) {
        Examination exam = editableExam(organisationId, examId, actorId, administrator);
        try {
            return sections.saveAndFlush(ExamSection.create(exam.getId(), command.name().trim(),
                    command.description(), command.sequence(), command.durationMinutes(),
                    command.negativeMarking()));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section sequence number is already in use");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamSection> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        editableOrReadableExam(organisationId, examId, actorId, administrator);
        return sections.findByExamIdOrderBySequenceAsc(examId);
    }

    @Override
    @Transactional(readOnly = true)
    public ExamSection get(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator) {
        editableOrReadableExam(organisationId, examId, actorId, administrator);
        return sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
    }

    @Override
    public ExamSection update(UUID organisationId, UUID examId, UUID sectionId, UUID actorId,
                              boolean administrator, SectionCommand command) {
        editableExam(organisationId, examId, actorId, administrator);
        ExamSection section = sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
        section.update(command.name().trim(), command.description(), command.sequence(),
                command.durationMinutes(), command.negativeMarking());
        try {
            sections.flush();
            return section;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section sequence number is already in use");
        }
    }

    @Override
    public void delete(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator) {
        editableExam(organisationId, examId, actorId, administrator);
        ExamSection section = sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
        try {
            sections.delete(section);
            sections.flush();
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section has question-paper references and cannot be deleted");
        }
    }

    @Override
    public void reorder(UUID organisationId, UUID examId, UUID actorId,
                        boolean administrator, List<UUID> sectionIds) {
        editableExam(organisationId, examId, actorId, administrator);
        List<ExamSection> existing = sections.findByExamIdOrderBySequenceAsc(examId);
        if (sectionIds.size() != existing.size() || new HashSet<>(sectionIds).size() != sectionIds.size()
                || !new HashSet<>(sectionIds).equals(existing.stream().map(ExamSection::getId)
                .collect(java.util.stream.Collectors.toSet()))) {
            throw ApiException.badRequest("sectionIds must contain every section exactly once");
        }
        java.util.Map<UUID, ExamSection> byId = existing.stream()
                .collect(java.util.stream.Collectors.toMap(ExamSection::getId, section -> section));
        for (int i = 0; i < sectionIds.size(); i++) {
            ExamSection section = byId.get(sectionIds.get(i));
            section.update(section.getName(), section.getDescription(), i + 1,
                    section.getDurationMinutes(), section.isNegativeMarking());
        }
        sections.flush();
    }

    private Examination editableExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId);
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to manage this examination");
        }
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can have sections modified");
        }
        return exam;
    }

    private Examination editableOrReadableExam(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId);
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
        return exam;
    }

    private Examination findExam(UUID organisationId, UUID examId) {
        return examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
    }
}
