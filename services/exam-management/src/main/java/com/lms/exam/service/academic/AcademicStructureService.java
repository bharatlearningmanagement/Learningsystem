package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreatePhaseRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateSessionRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateStructureRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.GenerateSessionsRequest;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.AcademicYearResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.PhaseResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.SemesterResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.SessionResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.StructureResponse;
import com.lms.exam.domain.academic.AcademicStatus;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.UUID;

public interface AcademicStructureService {
    StructureResponse createStructure(UUID orgId, UUID actorId, UUID corrId, CreateStructureRequest req);
    StructureResponse getStructure(UUID orgId, UUID id);
    StructureResponse setStructureStatus(UUID orgId, UUID id, UUID actorId, UUID corrId, long version, AcademicStatus status);
    Page<StructureResponse> listStructures(UUID orgId, UUID programmeOfferingId, AcademicStatus status, int page, int size);

    PhaseResponse addPhase(UUID orgId, UUID structureId, UUID actorId, UUID corrId, CreatePhaseRequest req);
    List<PhaseResponse> listPhases(UUID orgId, UUID structureId);

    List<AcademicYearResponse> generateTerms(UUID orgId, UUID structureId, UUID actorId, UUID corrId);
    List<AcademicYearResponse> listYears(UUID orgId, UUID structureId);
    List<SemesterResponse> listSemesters(UUID orgId, UUID structureId, Integer academicYearNumber, UUID phaseId);

    SessionResponse createSession(UUID orgId, UUID actorId, UUID corrId, CreateSessionRequest req);
    List<SessionResponse> generateSessions(UUID orgId, UUID actorId, UUID corrId, GenerateSessionsRequest req);
    SessionResponse setCurrentSession(UUID orgId, UUID sessionId, UUID actorId, UUID corrId, long version);
    Page<SessionResponse> listSessions(UUID orgId, UUID universityId, AcademicStatus status, int page, int size);
}
