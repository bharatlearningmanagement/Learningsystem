package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateBrandingRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateUniversityRequest;
import com.lms.exam.bean.response.academic.UniversityResponses.ActiveBrandingResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityAuditResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityBrandingResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityResponse;
import com.lms.exam.domain.academic.UniversityStatus;
import org.springframework.data.domain.Page;

import java.util.Optional;
import java.util.UUID;

public interface UniversityMasterService {
    UniversityResponse create(UUID organisationId, UUID actorId, UUID correlationId, CreateUniversityRequest request);

    UniversityResponse update(UUID organisationId, UUID universityId, UUID actorId, UUID correlationId,
                              UpdateUniversityRequest request);

    UniversityResponse get(UUID organisationId, UUID universityId);

    Page<UniversityResponse> list(UUID organisationId, UniversityStatus status, String query, int page, int size);

    UniversityResponse setDefault(UUID organisationId, UUID universityId, UUID actorId, UUID correlationId, long version);

    UniversityResponse changeStatus(UUID organisationId, UUID universityId, UUID actorId, UUID correlationId,
                                    long version, UniversityStatus status);

    UniversityBrandingResponse getBranding(UUID organisationId, UUID universityId);

    UniversityBrandingResponse updateBranding(UUID organisationId, UUID universityId, UUID actorId,
                                              UUID correlationId, UpdateBrandingRequest request);

    Optional<ActiveBrandingResponse> getActiveBranding(UUID organisationId);

    Page<UniversityAuditResponse> auditLogs(UUID organisationId, UUID universityId, int page, int size);
}
