package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.AssignmentService;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.ExamAssignmentHistory;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentHistoryRepository;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class AssignmentServiceImpl implements AssignmentService {
    private final ExamAssignmentRepository assignments;
    private final ExamAssignmentHistoryRepository history;
    private final ExaminationRepository examinations;
    private final CandidateEligibilityVerifier candidateVerifier;

    public AssignmentServiceImpl(ExamAssignmentRepository assignments,
                                 ExamAssignmentHistoryRepository history,
                                 ExaminationRepository examinations,
                                 CandidateEligibilityVerifier candidateVerifier) {
        this.assignments = assignments;
        this.history = history;
        this.examinations = examinations;
        this.candidateVerifier = candidateVerifier;
    }

    @Override
    public ExamAssignment assign(UUID organisationId, UUID examId, UUID actorId,
                                 boolean administrator, UUID candidateId, int maxAttempts) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.APPROVED && exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Candidates may only be assigned to approved or published examinations");
        }
        if (maxAttempts < 1) throw ApiException.badRequest("maxAttempts must be positive");
        if (!candidateVerifier.isEligible(candidateId)) {
            throw ApiException.badRequest("Candidate does not exist or is not eligible");
        }
        if (assignments.existsByExamIdAndCandidateIdAndStatus(examId, candidateId, AssignmentStatus.ASSIGNED)) {
            throw ApiException.conflict("Candidate already has an active assignment for this examination");
        }
        try {
            ExamAssignment assignment = assignments.saveAndFlush(
                    ExamAssignment.create(examId, candidateId, maxAttempts, actorId));
            history.save(ExamAssignmentHistory.create(assignment.getId(), null,
                    AssignmentStatus.ASSIGNED, actorId, "Assigned to examination"));
            return assignment;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Candidate already has an active assignment for this examination");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamAssignment> list(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return assignments.findByExamIdOrderByAssignedAtDesc(examId);
    }

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
        return exam;
    }
}
