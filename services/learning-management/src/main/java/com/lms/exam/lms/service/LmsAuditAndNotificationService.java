package com.lms.exam.lms.service;

import com.lms.exam.lms.entity.LmsApprovalHistory;
import com.lms.exam.lms.entity.LmsAuditEvent;
import com.lms.exam.lms.entity.LmsNotification;
import com.lms.exam.lms.repository.LmsApprovalHistoryRepository;
import com.lms.exam.lms.repository.LmsAuditEventRepository;
import com.lms.exam.lms.repository.LmsNotificationRepository;
import com.lms.exam.lms.security.LmsActor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class LmsAuditAndNotificationService {
    private final LmsAuditEventRepository auditRepo;
    private final LmsApprovalHistoryRepository approvalHistoryRepo;
    private final LmsNotificationRepository notificationRepo;

    public LmsAuditAndNotificationService(
            LmsAuditEventRepository auditRepo,
            LmsApprovalHistoryRepository approvalHistoryRepo,
            LmsNotificationRepository notificationRepo) {
        this.auditRepo = auditRepo;
        this.approvalHistoryRepo = approvalHistoryRepo;
        this.notificationRepo = notificationRepo;
    }

    @Transactional
    public void audit(LmsActor actor, UUID universityId, String action, String entityType, UUID entityId, String details) {
        LmsAuditEvent ev = new LmsAuditEvent();
        ev.setUniversityId(universityId);
        ev.setCorrelationId(MDC.get("correlationId"));
        ev.setActorId(actor.userId());
        ev.setActorRole(actor.role());
        ev.setAction(action);
        ev.setEntityType(entityType);
        ev.setEntityId(entityId);
        ev.setDetails(truncate(details, 1000));
        ev.setOccurredAt(Instant.now());
        auditRepo.save(ev);
    }

    @Transactional
    public void recordApproval(LmsActor actor, UUID universityId, String entityType, UUID entityId,
                               String fromStatus, String toStatus, String action, String remarks) {
        LmsApprovalHistory h = new LmsApprovalHistory();
        h.setUniversityId(universityId);
        h.setEntityType(entityType);
        h.setEntityId(entityId);
        h.setFromStatus(fromStatus);
        h.setToStatus(toStatus);
        h.setAction(action);
        h.setActorId(actor.userId());
        h.setActorRole(actor.role());
        h.setRemarks(truncate(remarks, 1000));
        h.setOccurredAt(Instant.now());
        approvalHistoryRepo.save(h);
    }

    @Transactional
    public void notifyUser(UUID universityId, UUID recipientUserId, String eventType, String title,
                           String message, String referenceType, UUID referenceId) {
        if (recipientUserId == null || universityId == null) return;
        LmsNotification n = new LmsNotification();
        n.setUniversityId(universityId);
        n.setRecipientUserId(recipientUserId);
        n.setEventType(eventType);
        n.setTitle(truncate(title, 200));
        n.setMessage(truncate(message, 1000));
        n.setReferenceType(referenceType);
        n.setReferenceId(referenceId);
        n.setReadFlag(false);
        n.setCreatedAt(Instant.now());
        notificationRepo.save(n);
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
