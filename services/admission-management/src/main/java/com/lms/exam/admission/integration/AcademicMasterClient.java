package com.lms.exam.admission.integration;

import com.lms.exam.admission.exception.AdmissionApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Authoritative academic master-data validation client.
 * Admission Management stores only UUID references — zero duplicate master tables.
 */
@Component
public class AcademicMasterClient {
    private static final Logger log = LoggerFactory.getLogger(AcademicMasterClient.class);

    private final RestClient examClient;
    private final RestClient roleClient;
    private final boolean strictValidation;

    public AcademicMasterClient(
            @Value("${exam-management.base-url}") String examBaseUrl,
            @Value("${role-management.base-url}") String roleBaseUrl,
            @Value("${app.admission.strict-master-validation}") boolean strictValidation) {
        this.examClient = RestClient.builder().baseUrl(examBaseUrl).build();
        this.roleClient = RestClient.builder().baseUrl(roleBaseUrl).build();
        this.strictValidation = strictValidation;
    }

    public void validateReferences(
            UUID universityId,
            UUID departmentId,
            UUID degreeId,
            UUID programmeId,
            UUID specialisationId,
            UUID academicSessionId,
            String bearerToken) {
        checkExists(examClient, "/api/v1/academic/universities/{id}", universityId, "university", bearerToken, true);
        checkExists(roleClient, "/api/v1/departments/{id}", departmentId, "department", bearerToken, false);
        checkExists(examClient, "/api/v1/academic/degrees/{id}", degreeId, "degree", bearerToken, false);
        checkExists(examClient, "/api/v1/academic/programmes/{id}", programmeId, "programme", bearerToken, true);
        checkExists(examClient, "/api/v1/academic/specialisations/{id}", specialisationId, "specialisation", bearerToken, false);
        checkExists(examClient, "/api/v1/academic/sessions/{id}", academicSessionId, "academic session", bearerToken, true);
    }

    public boolean verifyProgrammeExists(UUID programmeId, String bearerToken) {
        return checkExists(examClient, "/api/v1/academic/programmes/{id}", programmeId, "programme", bearerToken, true);
    }

    private boolean checkExists(RestClient client, String uri, UUID id, String label, String bearerToken, boolean required) {
        if (id == null) {
            if (required) throw AdmissionApiException.badRequest(label + " ID is required");
            return true;
        }
        try {
            client.get()
                    .uri(uri, id)
                    .headers(h -> {
                        if (bearerToken != null && !bearerToken.isBlank()) {
                            h.set(HttpHeaders.AUTHORIZATION, bearerToken);
                        }
                        String corr = MDC.get("correlationId");
                        if (corr != null && !corr.isBlank()) {
                            h.set("X-Correlation-Id", corr);
                        }
                    })
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.NotFound ex) {
            throw AdmissionApiException.badRequest("Invalid " + label + " reference: " + id);
        } catch (Exception ex) {
            if (strictValidation) {
                throw AdmissionApiException.conflict("Unable to validate " + label + " against authoritative service");
            }
            log.warn("Master-data validation unavailable for {} {} ({})", label, id, ex.getMessage());
            return true;
        }
    }
}
