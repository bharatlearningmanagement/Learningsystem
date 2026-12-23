package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.CreateEnrolmentRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.EnrolmentStatusRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.PromoteRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.UpdateBacklogsRequest;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.EligibilityResponse;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.ProgressionEntryResponse;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.StudentEnrolmentResponse;
import com.lms.exam.domain.academic.StudentEnrolmentStatus;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.UUID;

public interface StudentEnrolmentService {
    StudentEnrolmentResponse enrol(UUID orgId, UUID actorId, CreateEnrolmentRequest req);
    StudentEnrolmentResponse get(UUID orgId, UUID id);
    List<StudentEnrolmentResponse> listForStudent(UUID orgId, UUID studentId);
    Page<StudentEnrolmentResponse> list(UUID orgId, UUID universityId, UUID programmeOfferingId,
                                        UUID semesterId, StudentEnrolmentStatus status, int page, int size);
    StudentEnrolmentResponse promote(UUID orgId, UUID id, UUID actorId, PromoteRequest req);
    StudentEnrolmentResponse updateBacklogs(UUID orgId, UUID id, UUID actorId, UpdateBacklogsRequest req);
    StudentEnrolmentResponse changeStatus(UUID orgId, UUID id, UUID actorId, EnrolmentStatusRequest req);
    List<ProgressionEntryResponse> progressionHistory(UUID orgId, UUID enrolmentId);
    EligibilityResponse checkExamEligibility(UUID orgId, UUID studentId, UUID programmeStructureId, UUID semesterId);
}
