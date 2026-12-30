package com.lms.exam.lms.integration;

import com.lms.exam.lms.configuration.LmsProperties;
import com.lms.exam.lms.exception.LmsApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Authoritative cross-service integration client calling exam-management for:
 *  - Student academic enrolments (the primary LMS access gate)
 *  - Programme-subject mappings (assigned subjects per semester; paginated size=100)
 *  - Cross-university enrolment verification for LMS activation & SLM dispatch
 * Zero duplicate master tables or cross-DB queries exist inside learning-management.
 */
@Component
public class AcademicIntegrationClient {
    private static final Logger log = LoggerFactory.getLogger(AcademicIntegrationClient.class);
    private static final int MAX_EXAM_PAGE_SIZE = 100;
    private static final int MAX_PAGES = 5;

    private final RestClient examClient;
    private final boolean strictEnrolmentValidation;
    private final boolean strictMasterValidation;

    public AcademicIntegrationClient(
            @Value("${exam-management.base-url}") String examBaseUrl,
            LmsProperties props) {
        this.examClient = RestClient.builder().baseUrl(examBaseUrl).build();
        this.strictEnrolmentValidation = props.strictEnrolmentValidation();
        this.strictMasterValidation = props.strictMasterValidation();
    }

    public record StudentEnrolmentSnapshot(
            UUID id,
            UUID studentId,
            String enrolmentCode,
            UUID universityId,
            String universityName,
            UUID departmentId,
            String departmentName,
            UUID degreeNameId,
            String degreeName,
            UUID programmeId,
            String programmeName,
            UUID programmeStructureId,
            String admissionSessionCode,
            Integer currentAcademicYear,
            UUID currentSemesterId,
            String currentSemesterName,
            String enrolmentStatus
    ) {
        public boolean isActive() {
            return "ACTIVE".equalsIgnoreCase(enrolmentStatus);
        }
    }

    public record MappedSubject(
            UUID mappingId,
            UUID subjectId,
            String subjectCode,
            String subjectName,
            String subjectType,
            Integer credits,
            boolean isMandatory,
            UUID semesterId,
            String semesterName
    ) {}

    public List<StudentEnrolmentSnapshot> fetchMyEnrolments(String bearerToken, UUID universityId) {
        try {
            List<Map<String, Object>> rows = examClient.get()
                    .uri("/api/v1/academic/enrolments/me")
                    .headers(h -> applyHeaders(h, bearerToken, universityId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (rows == null) return List.of();
            return rows.stream().map(this::toEnrolmentSnapshot).toList();
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.Unauthorized ex) {
            throw LmsApiException.accessDenied("LMS_ACCESS_DENIED",
                    "Enrolment verification failed: unauthorised to read academic enrolment.");
        } catch (HttpClientErrorException.BadRequest ex) {
            throw LmsApiException.badRequest("Invalid enrolment query against academic service.");
        } catch (Exception ex) {
            log.warn("Authoritative enrolment lookup failed ({})", ex.getMessage());
            if (strictEnrolmentValidation) {
                throw LmsApiException.serviceUnavailable(
                        "Unable to verify student enrolment with academic service. Please retry shortly.");
            }
            return List.of();
        }
    }

    /**
     * Cross-application validation for staff-initiated LMS access activation/sync.
     * Verifies the enrolment exists in exam-management, belongs to the active university,
     * matches studentId & enrolmentCode, and matches programmeStructureId.
     */
    public void verifyEnrolmentForUniversity(
            UUID enrolmentId,
            UUID studentId,
            String enrolmentCode,
            UUID programmeStructureId,
            String bearerToken,
            UUID universityId) {
        if (enrolmentId == null || studentId == null) {
            throw LmsApiException.badRequest("enrolmentId and studentId are required");
        }
        try {
            Map<String, Object> row = examClient.get()
                    .uri("/api/v1/academic/enrolments/{id}", enrolmentId)
                    .headers(h -> applyHeaders(h, bearerToken, universityId))
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (row == null) {
                throw LmsApiException.badRequest("Enrolment record not found in academic service: " + enrolmentId);
            }
            StudentEnrolmentSnapshot snap = toEnrolmentSnapshot(row);
            if (snap.universityId() != null && universityId != null && !universityId.equals(snap.universityId())) {
                throw LmsApiException.accessDenied("CROSS_TENANT_DENIED",
                        "Enrolment " + enrolmentId + " belongs to a different university");
            }
            if (snap.studentId() != null && !studentId.equals(snap.studentId())) {
                throw LmsApiException.badRequest("Enrolment studentId does not match authoritative enrolment record");
            }
            if (enrolmentCode != null && !enrolmentCode.isBlank() && snap.enrolmentCode() != null
                    && !enrolmentCode.trim().equalsIgnoreCase(snap.enrolmentCode())) {
                throw LmsApiException.badRequest("Enrolment code does not match authoritative record (" + snap.enrolmentCode() + ")");
            }
            if (programmeStructureId != null && snap.programmeStructureId() != null
                    && !programmeStructureId.equals(snap.programmeStructureId())) {
                throw LmsApiException.badRequest("Programme structure does not match authoritative enrolment record");
            }
        } catch (HttpClientErrorException.NotFound ex) {
            throw LmsApiException.badRequest("Invalid enrolment reference: " + enrolmentId);
        } catch (LmsApiException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Authoritative enrolment verification unavailable for {} ({})", enrolmentId, ex.getMessage());
            if (strictMasterValidation) {
                throw LmsApiException.serviceUnavailable(
                        "Unable to verify enrolment with academic service. Please retry shortly.");
            }
        }
    }

    /**
     * Fetches all ACTIVE subject mappings for a programme structure + semester.
     * Strictly uses size=100 (matching exam-management's 1..100 pagination rule) and paginates safely.
     */
    @SuppressWarnings("unchecked")
    public List<MappedSubject> fetchMappedSubjects(
            UUID programmeStructureId,
            UUID semesterId,
            String bearerToken,
            UUID universityId) {
        List<MappedSubject> all = new ArrayList<>();
        try {
            for (int pageIndex = 0; pageIndex < MAX_PAGES; pageIndex++) {
                final int currentPage = pageIndex;
                Map<String, Object> page = examClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/api/v1/academic/programme-subject-mappings")
                                .queryParam("programmeStructureId", programmeStructureId)
                                .queryParam("semesterId", semesterId)
                                .queryParam("status", "ACTIVE")
                                .queryParam("page", currentPage)
                                .queryParam("size", MAX_EXAM_PAGE_SIZE)
                                .build())
                        .headers(h -> applyHeaders(h, bearerToken, universityId))
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                if (page == null || !(page.get("content") instanceof List<?> content) || content.isEmpty()) {
                    break;
                }
                for (Object item : content) {
                    if (item instanceof Map<?, ?> m) {
                        all.add(toMappedSubject((Map<String, Object>) m));
                    }
                }
                Integer totalPages = asInt(page.get("totalPages"));
                if (totalPages == null || currentPage + 1 >= totalPages) {
                    break;
                }
            }
            return all;
        } catch (HttpClientErrorException.BadRequest ex) {
            log.error("Invalid programme-subject-mappings request for structure={} sem={} ({})",
                    programmeStructureId, semesterId, ex.getResponseBodyAsString());
            throw LmsApiException.badRequest("Academic subject mapping request was rejected: " + ex.getMessage());
        } catch (Exception ex) {
            log.warn("Programme-subject mapping lookup failed for structure={} sem={} ({})",
                    programmeStructureId, semesterId, ex.getMessage());
            if (strictEnrolmentValidation) {
                throw LmsApiException.serviceUnavailable(
                        "Unable to verify assigned subjects with academic service.");
            }
            return List.of();
        }
    }

    public Set<UUID> fetchMappedSubjectIds(
            UUID programmeStructureId,
            UUID semesterId,
            String bearerToken,
            UUID universityId) {
        return fetchMappedSubjects(programmeStructureId, semesterId, bearerToken, universityId).stream()
                .map(MappedSubject::subjectId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
    }

    public void validateSubjectMapping(
            UUID programmeStructureId,
            UUID semesterId,
            UUID subjectId,
            String bearerToken,
            UUID universityId) {
        if (programmeStructureId == null || semesterId == null || subjectId == null) {
            throw LmsApiException.badRequest("programmeStructureId, semesterId and subjectId are required");
        }
        try {
            Set<UUID> mapped = fetchMappedSubjectIds(programmeStructureId, semesterId, bearerToken, universityId);
            if (!mapped.contains(subjectId)) {
                if (!mapped.isEmpty() || strictMasterValidation) {
                    throw LmsApiException.badRequest("Subject " + subjectId + " is not mapped to the specified programme semester");
                }
                log.warn("No active subject mappings found for structure={} sem={}; allowing because strict-master-validation=false",
                        programmeStructureId, semesterId);
            }
        } catch (LmsApiException ex) {
            if (strictMasterValidation || ex.getStatus().value() == 400) {
                throw ex;
            }
            log.warn("Skipping strict master validation for subject {} ({})", subjectId, ex.getMessage());
        }
    }

    private void applyHeaders(HttpHeaders h, String bearerToken, UUID universityId) {
        if (bearerToken != null && !bearerToken.isBlank()) {
            h.set(HttpHeaders.AUTHORIZATION, bearerToken);
        }
        if (universityId != null) {
            h.set("X-Tenant-Id", universityId.toString());
        }
        String corrId = MDC.get("correlationId");
        if (corrId != null && !corrId.isBlank()) {
            h.set("X-Correlation-Id", corrId);
        }
    }

    private StudentEnrolmentSnapshot toEnrolmentSnapshot(Map<String, Object> m) {
        return new StudentEnrolmentSnapshot(
                asUuid(m.get("id")),
                asUuid(m.get("studentId")),
                asStr(m.get("enrolmentCode")),
                asUuid(m.get("universityId")),
                asStr(m.get("universityName")),
                asUuid(m.get("departmentId")),
                asStr(m.get("departmentName")),
                asUuid(m.get("degreeId")),
                asStr(m.get("degreeName")),
                asUuid(m.get("programmeId")),
                asStr(m.get("programmeName")),
                asUuid(m.get("programmeStructureId")),
                asStr(m.get("admissionSessionCode")),
                asInt(m.get("currentAcademicYear")),
                asUuid(m.get("currentSemesterId")),
                asStr(m.get("currentSemesterName")),
                asStr(m.get("enrolmentStatus"))
        );
    }

    private MappedSubject toMappedSubject(Map<String, Object> m) {
        return new MappedSubject(
                asUuid(m.get("id")),
                asUuid(m.get("subjectId")),
                asStr(m.get("effectiveSubjectCode") != null ? m.get("effectiveSubjectCode") : m.get("subjectCode")),
                asStr(m.get("subjectName")),
                asStr(m.get("subjectType")),
                asInt(m.get("credits")),
                Boolean.TRUE.equals(m.get("isMandatory")),
                asUuid(m.get("semesterId")),
                asStr(m.get("semesterName"))
        );
    }

    private static UUID asUuid(Object v) {
        if (v == null) return null;
        try { return UUID.fromString(String.valueOf(v)); } catch (Exception ex) { return null; }
    }

    private static String asStr(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static Integer asInt(Object v) {
        if (v instanceof Number n) return n.intValue();
        try { return v == null ? null : Integer.parseInt(String.valueOf(v)); } catch (Exception ex) { return null; }
    }
}
