package com.lms.exam.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.bean.response.ProctorAlertResponse;
import com.lms.exam.application.ApiException;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamProctorEventRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class ProctorAlertService {
    private final ExamProctorEventRepository events;
    private final ExaminationRepository examinations;
    private final ExamAuditLogRepository auditLogs;
    private final ObjectMapper objectMapper;

    public ProctorAlertService(ExamProctorEventRepository events, ExaminationRepository examinations,
                               ExamAuditLogRepository auditLogs, ObjectMapper objectMapper) {
        this.events = events;
        this.examinations = examinations;
        this.auditLogs = auditLogs;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<ProctorAlertResponse> list(UUID organisationId, UUID examId,
                                           boolean unacknowledgedOnly, Pageable pageable) {
        requireExam(organisationId, examId);
        return events.findAlerts(examId, unacknowledgedOnly, pageable);
    }

    public void acknowledge(UUID organisationId, UUID examId, UUID eventId, UUID actorId, UUID correlationId) {
        requireExam(organisationId, examId);
        var event = events.findLockedForExam(eventId, examId)
                .orElseThrow(() -> ApiException.notFound("Proctor alert"));
        if (event.acknowledge(actorId)) {
            auditLogs.save(ExamAuditLog.create(examId, "PROCTOR_ALERT_ACKNOWLEDGED", actorId, null,
                    objectMapper.createObjectNode().put("eventId", eventId.toString()), correlationId));
        }
    }

    private void requireExam(UUID organisationId, UUID examId) {
        examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
    }
}
