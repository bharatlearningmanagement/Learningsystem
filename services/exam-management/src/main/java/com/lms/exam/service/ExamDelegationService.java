package com.lms.exam.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.entity.ExamExaminerDelegation;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamExaminerDelegationRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ExamDelegationService {
    private final ExaminationRepository examinations;
    private final ExamExaminerDelegationRepository delegations;
    private final ExamAuditLogRepository auditLogs;
    private final ObjectMapper objectMapper;

    public ExamDelegationService(ExaminationRepository examinations,
                                 ExamExaminerDelegationRepository delegations,
                                 ExamAuditLogRepository auditLogs, ObjectMapper objectMapper) {
        this.examinations = examinations;
        this.delegations = delegations;
        this.auditLogs = auditLogs;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ExamExaminerDelegation> list(UUID organisationId, UUID examId) {
        requireExam(organisationId, examId);
        return delegations.findByExamIdOrderByGrantedAtAsc(examId);
    }

    public ExamExaminerDelegation grant(
            UUID organisationId, UUID examId, UUID examinerId, UUID actorId, UUID correlationId) {
        requireExam(organisationId, examId);
        ExamExaminerDelegation existing = delegations.findByExamIdAndExaminerId(examId, examinerId).orElse(null);
        if (existing != null) return existing;
        ExamExaminerDelegation delegation;
        try {
            delegation = delegations.saveAndFlush(ExamExaminerDelegation.create(examId, examinerId, actorId));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Examiner access has already been granted");
        }
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_DELEGATION_GRANTED", actorId, null,
                objectMapper.createObjectNode().put("examinerId", examinerId.toString()), correlationId));
        return delegation;
    }

    public void revoke(UUID organisationId, UUID examId, UUID examinerId, UUID actorId, UUID correlationId) {
        requireExam(organisationId, examId);
        ExamExaminerDelegation delegation = delegations.findByExamIdAndExaminerId(examId, examinerId)
                .orElseThrow(() -> ApiException.notFound("Examiner delegation"));
        delegations.delete(delegation);
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_DELEGATION_REVOKED", actorId,
                objectMapper.createObjectNode().put("examinerId", examinerId.toString()), null, correlationId));
    }

    private void requireExam(UUID organisationId, UUID examId) {
        examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
    }
}
