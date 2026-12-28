package com.lms.exam.service.proctoring.admitcardverification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdmitCardValidationServiceImpl implements AdmitCardValidationService {
    private final JdbcTemplate jdbc;

    public AdmitCardValidationServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ValidationReport validate(
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            String declaredName,
            String declaredEnrolmentNumber,
            AdmitCardFieldExtractor.ExtractionResult extraction) {
        List<String> findings = new ArrayList<>();

        Boolean assigned = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM exam_assignments a
                    JOIN examinations e ON e.id = a.exam_id
                    WHERE e.organisation_id = ? AND a.exam_id = ?
                      AND a.candidate_id = ? AND a.assignment_status = 'ASSIGNED'
                )
                """, Boolean.class, organisationId, examId, candidateId);
        boolean registrationVerified = Boolean.TRUE.equals(assigned);
        if (!registrationVerified) {
            findings.add("Candidate does not have an active examination assignment");
        }

        boolean extractionAvailable = extraction != null && extraction.available();
        boolean nameMatches = false;
        boolean enrolmentMatches = false;
        if (!extractionAvailable) {
            findings.add("Automated OCR extraction is unavailable; manual verification is required");
        } else {
            if (extraction.extractedName() != null && declaredName != null) {
                nameMatches = extraction.extractedName().trim().equalsIgnoreCase(declaredName.trim());
                if (!nameMatches) {
                    findings.add("Extracted candidate name does not match declared name");
                }
            }
            if (extraction.extractedEnrolmentNumber() != null && declaredEnrolmentNumber != null) {
                enrolmentMatches = extraction.extractedEnrolmentNumber().trim()
                        .equalsIgnoreCase(declaredEnrolmentNumber.trim());
                if (!enrolmentMatches) {
                    findings.add("Extracted enrolment number does not match declared enrolment number");
                }
            }
            findings.add("OCR matching alone is preliminary and cannot establish authenticity");
        }

        // Human review is always required for final admit card verification.
        return new ValidationReport(
                registrationVerified,
                extractionAvailable,
                nameMatches,
                enrolmentMatches,
                true,
                findings);
    }
}
