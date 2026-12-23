package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateSpecialisationRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateSpecialisationRequest;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.DegreeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.DepartmentResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.OfferingResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.ProgrammeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.ProgrammeTypeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.SpecialisationResponse;
import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.DegreeLevel;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface AcademicMasterService {
    DepartmentResponse createDepartment(UUID orgId, UUID actorId, UUID corrId, CreateDepartmentRequest req);
    DepartmentResponse updateDepartment(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDepartmentRequest req);
    DepartmentResponse setDepartmentStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<DepartmentResponse> listDepartments(UUID orgId, UUID universityId, AcademicStatus status, String q, int page, int size);

    ProgrammeTypeResponse createProgrammeType(UUID orgId, UUID actorId, UUID corrId, CreateProgrammeTypeRequest req);
    ProgrammeTypeResponse updateProgrammeType(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateProgrammeTypeRequest req);
    ProgrammeTypeResponse setProgrammeTypeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<ProgrammeTypeResponse> listProgrammeTypes(UUID orgId, AcademicStatus status, String q, int page, int size);

    DegreeResponse createDegree(UUID orgId, UUID actorId, UUID corrId, CreateDegreeRequest req);
    DegreeResponse updateDegree(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDegreeRequest req);
    DegreeResponse setDegreeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<DegreeResponse> listDegrees(UUID orgId, DegreeLevel level, AcademicStatus status, String q, int page, int size);

    ProgrammeResponse createProgramme(UUID orgId, UUID actorId, UUID corrId, CreateProgrammeRequest req);
    ProgrammeResponse updateProgramme(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateProgrammeRequest req);
    ProgrammeResponse setProgrammeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<ProgrammeResponse> listProgrammes(UUID orgId, UUID degreeId, UUID programmeTypeId, AcademicStatus status, String q, int page, int size);

    SpecialisationResponse createSpecialisation(UUID orgId, UUID actorId, UUID corrId, CreateSpecialisationRequest req);
    SpecialisationResponse updateSpecialisation(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateSpecialisationRequest req);
    SpecialisationResponse setSpecialisationStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<SpecialisationResponse> listSpecialisations(UUID orgId, AcademicStatus status, String q, int page, int size);

    OfferingResponse createOffering(UUID orgId, UUID actorId, UUID corrId, CreateOfferingRequest req);
    OfferingResponse updateOffering(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateOfferingRequest req);
    OfferingResponse setOfferingStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    OfferingResponse getOffering(UUID orgId, UUID id);
    Page<OfferingResponse> listOfferings(UUID orgId, UUID universityId, UUID departmentId, UUID degreeId,
                                         UUID programmeId, UUID specialisationId, AcademicStatus status, int page, int size);
}
