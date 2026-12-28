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
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface AcademicMasterService {
    DepartmentResponse createDepartment(UUID orgId, UUID actorId, UUID corrId, CreateDepartmentRequest req);
    DepartmentResponse updateDepartment(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDepartmentRequest req);
    DepartmentResponse setDepartmentStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    Page<DepartmentResponse> listDepartments(UUID orgId, UUID universityId, String status, String q, int page, int size);

    ProgrammeTypeResponse createProgrammeType(UUID orgId, UUID actorId, UUID corrId, CreateProgrammeTypeRequest req);
    ProgrammeTypeResponse updateProgrammeType(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateProgrammeTypeRequest req);
    ProgrammeTypeResponse setProgrammeTypeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    Page<ProgrammeTypeResponse> listProgrammeTypes(UUID orgId, String status, String q, int page, int size);

    DegreeResponse createDegree(UUID orgId, UUID actorId, UUID corrId, CreateDegreeRequest req);
    DegreeResponse updateDegree(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDegreeRequest req);
    DegreeResponse setDegreeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    Page<DegreeResponse> listDegrees(UUID orgId, String level, String status, String q, int page, int size);

    ProgrammeResponse createProgramme(UUID orgId, UUID actorId, UUID corrId, CreateProgrammeRequest req);
    ProgrammeResponse updateProgramme(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateProgrammeRequest req);
    ProgrammeResponse setProgrammeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    Page<ProgrammeResponse> listProgrammes(UUID orgId, UUID degreeId, UUID programmeTypeId, String status, String q, int page, int size);

    SpecialisationResponse createSpecialisation(UUID orgId, UUID actorId, UUID corrId, CreateSpecialisationRequest req);
    SpecialisationResponse updateSpecialisation(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateSpecialisationRequest req);
    SpecialisationResponse setSpecialisationStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    Page<SpecialisationResponse> listSpecialisations(UUID orgId, String status, String q, int page, int size);

    OfferingResponse createOffering(UUID orgId, UUID actorId, UUID corrId, CreateOfferingRequest req);
    OfferingResponse updateOffering(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateOfferingRequest req);
    OfferingResponse setOfferingStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, String status);
    OfferingResponse getOffering(UUID orgId, UUID id);
    Page<OfferingResponse> listOfferings(UUID orgId, UUID universityId, UUID departmentId, UUID degreeId,
                                         UUID programmeId, UUID specialisationId, String status, int page, int size);
}
