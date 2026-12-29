package com.lms.exam.admission.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Structured notification emitter for PDF Steps 1-7 admission lifecycle events.
 * Events are logged with tenant and correlation context for downstream notification delivery.
 */
@Service
public class AdmissionNotificationService {
    private static final Logger log = LoggerFactory.getLogger(AdmissionNotificationService.class);

    public void emit(String eventType, UUID universityId, UUID applicationId, String applicationRef,
                     String targetRole, String message, String correlationId) {
        log.info("ADMISSION_NOTIFICATION event={} uni={} app={} ref={} targetRole={} corr={} msg=\"{}\"",
                eventType, universityId, applicationId, applicationRef, targetRole,
                correlationId == null ? "-" : correlationId,
                message == null ? "" : message);
    }
}
