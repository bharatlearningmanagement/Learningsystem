package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.SubjectRequests.CreateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateSubjectRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateSubjectRequest;
import com.lms.exam.bean.response.academic.SubjectResponses.MappingResponse;
import com.lms.exam.bean.response.academic.SubjectResponses.SubjectResponse;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface SubjectMasterService {
    SubjectResponse createSubject(UUID orgId, UUID actorId, UUID corrId, CreateSubjectRequest req);
    SubjectResponse updateSubject(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateSubjectRequest req);
    SubjectResponse setSubjectStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    Page<SubjectResponse> listSubjects(UUID orgId, UUID universityId, String subjectType, String status,
                                       String q, int page, int size);

    MappingResponse createMapping(UUID orgId, UUID actorId, UUID corrId, CreateMappingRequest req);
    MappingResponse updateMapping(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateMappingRequest req);
    MappingResponse setMappingStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    MappingResponse getMapping(UUID orgId, UUID id);
    Page<MappingResponse> listMappings(UUID orgId, UUID programmeStructureId, UUID semesterId, UUID phaseId,
                                       UUID subjectId, Boolean isMandatory, String status, int page, int size);
}
