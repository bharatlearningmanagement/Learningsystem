package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.SubjectRequests.CreateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateSubjectRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateSubjectRequest;
import com.lms.exam.bean.response.academic.SubjectResponses.MappingResponse;
import com.lms.exam.bean.response.academic.SubjectResponses.SubjectResponse;
import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.SubjectType;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface SubjectMasterService {
    SubjectResponse createSubject(UUID orgId, UUID actorId, UUID corrId, CreateSubjectRequest req);
    SubjectResponse updateSubject(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateSubjectRequest req);
    SubjectResponse setSubjectStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<SubjectResponse> listSubjects(UUID orgId, UUID universityId, SubjectType subjectType, AcademicStatus status,
                                       String q, int page, int size);

    MappingResponse createMapping(UUID orgId, UUID actorId, UUID corrId, CreateMappingRequest req);
    MappingResponse updateMapping(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateMappingRequest req);
    MappingResponse setMappingStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    MappingResponse getMapping(UUID orgId, UUID id);
    Page<MappingResponse> listMappings(UUID orgId, UUID programmeStructureId, UUID semesterId, UUID phaseId,
                                       UUID subjectId, Boolean isMandatory, AcademicStatus status, int page, int size);
}
