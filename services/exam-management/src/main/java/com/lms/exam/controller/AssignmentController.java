package com.lms.exam.controller;

import com.lms.exam.api.mapper.AssignmentMapper;
import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.bean.request.AssignmentRequest;
import com.lms.exam.bean.request.BulkAssignmentRequest;
import com.lms.exam.bean.request.CancelAssignmentRequest;
import com.lms.exam.bean.request.GroupAssignmentRequest;
import com.lms.exam.bean.response.AssignmentResponse;
import com.lms.exam.bean.response.BulkAssignmentResponse;
import com.lms.exam.bean.response.AssignmentCsvImportResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.AssignmentService;
import com.lms.exam.entity.ExamAssignment;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/exams/{examId}/assignments")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'CONSULTANT', 'TEAMLEADER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class AssignmentController {
    private final AssignmentService service;
    private final AssignmentMapper mapper;
    private final ActorContext actorContext;

    public AssignmentController(AssignmentService service, AssignmentMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @PostMapping
    @Operation(summary = "Assign an eligible candidate to an examination")
    public ResponseEntity<AssignmentResponse> assign(
            @PathVariable UUID examId, @Valid @RequestBody AssignmentRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        ExamAssignment assignment = service.assign(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication),
                request.candidateId(), request.maxAttempts(), authentication.getToken().getTokenValue(),
                correlationId(servletRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(assignment));
    }

    @PostMapping("/bulk")
    @Operation(summary = "Assign eligible candidates in bulk and report rejected candidates")
    public ResponseEntity<BulkAssignmentResponse> bulkAssign(
            @PathVariable UUID examId, @Valid @RequestBody BulkAssignmentRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        var result = service.bulkAssign(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication),
                request.candidateIds(), request.maxAttempts(), authentication.getToken().getTokenValue(),
                correlationId(servletRequest));
        return ResponseEntity.ok(toBulkResponse(request.candidateIds().size(), result));
    }

    @PostMapping(value = "/bulk/csv", consumes = "multipart/form-data")
    @Operation(summary = "Import candidate assignments from a one-column CSV file")
    public ResponseEntity<AssignmentCsvImportResponse> importCsv(
            @PathVariable UUID examId, @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "1") int maxAttempts,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        if (file.isEmpty() || file.getSize() > 1_048_576) {
            throw com.lms.exam.application.ApiException.badRequest(
                    "CSV file must be non-empty and no larger than 1 MB");
        }
        String text;
        try {
            text = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException exception) {
            throw new com.lms.exam.application.ApiException(
                    HttpStatus.BAD_REQUEST, "Could not read the uploaded CSV file");
        }
        String[] lines = text.replace("\uFEFF", "").split("\\R", -1);
        List<UUID> candidates = new ArrayList<>();
        List<Integer> candidateRows = new ArrayList<>();
        List<AssignmentCsvImportResponse.RowError> errors = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        int dataRows = 0;
        boolean firstValue = true;
        for (int i = 0; i < lines.length; i++) {
            String value = lines[i].trim();
            if (value.isEmpty()) continue;
            if (firstValue && (value.equalsIgnoreCase("candidate_id")
                    || value.equalsIgnoreCase("candidateId"))) {
                firstValue = false;
                continue;
            }
            firstValue = false;
            dataRows++;
            int row = i + 1;
            if (dataRows > 500) {
                throw com.lms.exam.application.ApiException.badRequest(
                        "CSV imports support at most 500 candidate rows");
            }
            if (value.indexOf(',') >= 0) {
                errors.add(new AssignmentCsvImportResponse.RowError(
                        row, value, "Each CSV row must contain one candidate UUID"));
                continue;
            }
            UUID candidateId;
            try {
                candidateId = UUID.fromString(value);
            } catch (IllegalArgumentException exception) {
                errors.add(new AssignmentCsvImportResponse.RowError(row, value, "Invalid candidate UUID"));
                continue;
            }
            if (!seen.add(candidateId)) {
                errors.add(new AssignmentCsvImportResponse.RowError(
                        row, value, "Candidate appears more than once in this CSV"));
                continue;
            }
            candidates.add(candidateId);
            candidateRows.add(row);
        }
        List<AssignmentResponse> assigned = List.of();
        if (!candidates.isEmpty()) {
            var result = service.bulkAssign(actorContext.organisationId(authentication), examId,
                    actorContext.userId(authentication), isAdministrator(authentication), candidates,
                    maxAttempts, authentication.getToken().getTokenValue(), correlationId(servletRequest));
            assigned = result.assigned().stream().map(mapper::toResponse).toList();
            for (var rejected : result.rejected()) {
                int index = candidates.indexOf(rejected.candidateId());
                errors.add(new AssignmentCsvImportResponse.RowError(
                        candidateRows.get(index), rejected.candidateId().toString(), rejected.reason()));
            }
        }
        return ResponseEntity.ok(new AssignmentCsvImportResponse(
                dataRows, assigned.size(), assigned, List.copyOf(errors)));
    }

    @PostMapping("/groups")
    @Operation(summary = "Assign every eligible student in an organisation-scoped candidate group")
    public ResponseEntity<BulkAssignmentResponse> assignGroup(
            @PathVariable UUID examId, @Valid @RequestBody GroupAssignmentRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        var result = service.assignGroup(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication),
                request.groupId(), request.maxAttempts(), authentication.getToken().getTokenValue(),
                correlationId(servletRequest));
        return ResponseEntity.ok(toBulkResponse(result.assigned().size() + result.rejected().size(), result));
    }

    @PostMapping("/{assignmentId}/cancel")
    @Operation(summary = "Cancel an active candidate assignment and preserve its history")
    public AssignmentResponse cancel(
            @PathVariable UUID examId, @PathVariable UUID assignmentId,
            @Valid @RequestBody(required = false) CancelAssignmentRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        ExamAssignment assignment = service.cancel(actorContext.organisationId(authentication), examId,
                assignmentId, actorContext.userId(authentication), isAdministrator(authentication),
                correlationId(servletRequest), request == null ? null : request.reason());
        return mapper.toResponse(assignment);
    }

    private UUID correlationId(HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return value instanceof UUID id ? id : UUID.randomUUID();
    }

    @GetMapping
    @Operation(summary = "List examination candidate assignments")
    public List<AssignmentResponse> list(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return service.list(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication))
                .stream().map(mapper::toResponse).toList();
    }

    @GetMapping("/page")
    @Operation(summary = "List examination candidate assignments with pagination")
    public Page<AssignmentResponse> listPage(
            @PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw com.lms.exam.application.ApiException.badRequest(
                    "page must be >= 0 and size must be from 1 to 100");
        }
        return service.list(actorContext.organisationId(authentication), examId,
                        actorContext.userId(authentication), isAdministrator(authentication),
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "assignedAt")))
                .map(mapper::toResponse);
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(a.getAuthority())
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN")
                        || a.getAuthority().equals("ROLE_DEPARTMENT")
                        || a.getAuthority().equals("ROLE_DEPARTMENT_ADMIN")
                        || a.getAuthority().equals("ROLE_FACULTY")
                        || a.getAuthority().equals("ROLE_CONSULTANT")
                        || a.getAuthority().equals("ROLE_TEAMLEADER"));
    }

    private BulkAssignmentResponse toBulkResponse(
            int requestedCount, AssignmentService.BulkAssignmentResult result) {
        return new BulkAssignmentResponse(
                requestedCount,
                result.assigned().size(),
                result.rejected().size(),
                result.assigned().stream().map(mapper::toResponse).toList(),
                result.rejected().stream()
                        .map(rejection -> new BulkAssignmentResponse.Rejection(
                                rejection.candidateId(), rejection.reason()))
                        .toList());
    }
}
