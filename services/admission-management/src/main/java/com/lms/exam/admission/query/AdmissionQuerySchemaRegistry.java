package com.lms.exam.admission.query;

import com.lms.exam.query.metadata.DropdownSource;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.FilterDataType;
import com.lms.exam.query.model.SortDirection;
import com.lms.exam.query.sql.ColumnMapping;
import com.lms.exam.query.sql.SqlValueType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class AdmissionQuerySchemaRegistry {

    public static final String RESOURCE_KEY = "admissions";

    public static final List<String> STATUS_VALUES = List.of(
            "DRAFT",
            "SUBMITTED_TO_TL",
            "CORRECTION_REQUESTED",
            "FORWARDED_TO_CONSULTANT",
            "FORWARDED_TO_DEPARTMENT",
            "DEPT_APPROVED_LOCKED_FOR_FEE",
            "DEPT_REJECTED"
    );

    private static final Set<String> OVERSIGHT_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
            "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER",
            "DEPARTMENT", "DEPARTMENT_ADMIN", "CONSULTANT", "TEAMLEADER", "VENDOR"
    );

    private final ResourceQuerySchema schema;
    private final Map<String, ColumnMapping> columnMappings;

    public AdmissionQuerySchemaRegistry() {
        this.schema = new ResourceQuerySchema(
                RESOURCE_KEY,
                "Admission Applications (Steps 1–7)",
                "createdAt",
                SortDirection.DESC,
                false,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                List.of(
                        FieldMetadata.builder("applicationRef", "Application Number", FilterDataType.TEXT)
                                .searchable(true).build(),
                        FieldMetadata.builder("enrollmentNumber", "Enrollment Number", FilterDataType.TEXT)
                                .searchable(true).build(),
                        FieldMetadata.builder("applicantName", "Applicant Name", FilterDataType.TEXT)
                                .searchable(true).build(),
                        FieldMetadata.builder("applicantEmail", "Applicant Email", FilterDataType.TEXT)
                                .searchable(true).build(),
                        FieldMetadata.builder("applicantPhone", "Applicant Phone", FilterDataType.TEXT)
                                .searchable(true).sortable(false).build(),
                        FieldMetadata.builder("universityId", "University", FilterDataType.REFERENCE)
                                .dropdownSource(new DropdownSource("/api/v1/academic/universities", "id", "name", null, null))
                                .exportable(false)
                                .build(),
                        FieldMetadata.builder("departmentId", "Department", FilterDataType.REFERENCE)
                                .dropdownSource(new DropdownSource("/api/v1/academic/departments", "id", "name", "universityId", "universityId"))
                                .exportable(false)
                                .build(),
                        FieldMetadata.builder("programmeId", "Programme", FilterDataType.REFERENCE)
                                .dropdownSource(new DropdownSource("/api/v1/academic/programmes", "id", "name", "universityId", "universityId"))
                                .exportable(false)
                                .build(),
                        FieldMetadata.builder("academicSessionId", "Academic Session", FilterDataType.REFERENCE)
                                .dropdownSource(new DropdownSource("/api/v1/academic/sessions", "id", "sessionCode", "universityId", "universityId"))
                                .exportable(false)
                                .build(),
                        FieldMetadata.builder("currentStep", "Current Step", FilterDataType.NUMBER).build(),
                        FieldMetadata.builder("status", "Admission Status", FilterDataType.ENUM)
                                .enumValues(STATUS_VALUES)
                                .build(),
                        FieldMetadata.builder("lockedForFeePayment", "Locked For Fee", FilterDataType.BOOLEAN).build(),
                        FieldMetadata.builder("vendorId", "Vendor User", FilterDataType.REFERENCE).sortable(false).exportable(false).build(),
                        FieldMetadata.builder("teamLeaderId", "Team Leader User", FilterDataType.REFERENCE).sortable(false).exportable(false).build(),
                        FieldMetadata.builder("consultantId", "Consultant User", FilterDataType.REFERENCE).sortable(false).exportable(false).build(),
                        FieldMetadata.builder("verifiedBy", "Assigned Verifier", FilterDataType.REFERENCE).sortable(false).exportable(false).build(),
                        FieldMetadata.builder("rejectionReason", "Rejection / Correction Reason", FilterDataType.TEXT)
                                .searchable(true).sortable(false).allowedRoles(OVERSIGHT_ROLES).build(),
                        FieldMetadata.builder("submittedAt", "Submitted Date", FilterDataType.DATE_TIME)
                                .dateRangeSupported(true).build(),
                        FieldMetadata.builder("verifiedAt", "Approval / Decision Date", FilterDataType.DATE_TIME)
                                .dateRangeSupported(true).build(),
                        FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME)
                                .dateRangeSupported(true).build(),
                        FieldMetadata.builder("updatedAt", "Updated Date", FilterDataType.DATE_TIME)
                                .dateRangeSupported(true).build()
                )
        );

        this.columnMappings = Map.ofEntries(
                Map.entry("applicationRef", new ColumnMapping("applicationRef", "a.application_ref", SqlValueType.TEXT)),
                Map.entry("enrollmentNumber", new ColumnMapping("enrollmentNumber", "a.enrollment_number", SqlValueType.TEXT)),
                Map.entry("applicantName", new ColumnMapping("applicantName", "ap.full_name", SqlValueType.TEXT)),
                Map.entry("applicantEmail", new ColumnMapping("applicantEmail", "ap.email", SqlValueType.TEXT)),
                Map.entry("applicantPhone", new ColumnMapping("applicantPhone", "ap.phone", SqlValueType.TEXT)),
                Map.entry("universityId", new ColumnMapping("universityId", "a.university_id", SqlValueType.UUID)),
                Map.entry("departmentId", new ColumnMapping("departmentId", "a.department_id", SqlValueType.UUID)),
                Map.entry("programmeId", new ColumnMapping("programmeId", "a.programme_id", SqlValueType.UUID)),
                Map.entry("academicSessionId", new ColumnMapping("academicSessionId", "a.academic_session_id", SqlValueType.UUID)),
                Map.entry("currentStep", new ColumnMapping("currentStep", "a.current_step", SqlValueType.INTEGER)),
                Map.entry("status", new ColumnMapping("status", "a.status", SqlValueType.TEXT)),
                Map.entry("lockedForFeePayment", new ColumnMapping("lockedForFeePayment", "a.locked_for_fee_payment", SqlValueType.BOOLEAN)),
                Map.entry("vendorId", new ColumnMapping("vendorId", "a.vendor_id", SqlValueType.UUID)),
                Map.entry("teamLeaderId", new ColumnMapping("teamLeaderId", "a.team_leader_id", SqlValueType.UUID)),
                Map.entry("consultantId", new ColumnMapping("consultantId", "a.consultant_id", SqlValueType.UUID)),
                Map.entry("verifiedBy", new ColumnMapping("verifiedBy", "a.verified_by", SqlValueType.UUID)),
                Map.entry("rejectionReason", new ColumnMapping("rejectionReason", "a.rejection_reason", SqlValueType.TEXT)),
                Map.entry("submittedAt", new ColumnMapping("submittedAt", "a.submitted_at", SqlValueType.TIMESTAMPTZ)),
                Map.entry("verifiedAt", new ColumnMapping("verifiedAt", "a.verified_at", SqlValueType.TIMESTAMPTZ)),
                Map.entry("createdAt", new ColumnMapping("createdAt", "a.created_at", SqlValueType.TIMESTAMPTZ)),
                Map.entry("updatedAt", new ColumnMapping("updatedAt", "a.updated_at", SqlValueType.TIMESTAMPTZ))
        );
    }

    public ResourceQuerySchema getSchema() {
        return schema;
    }

    public Map<String, ColumnMapping> getColumnMappings() {
        return columnMappings;
    }
}
