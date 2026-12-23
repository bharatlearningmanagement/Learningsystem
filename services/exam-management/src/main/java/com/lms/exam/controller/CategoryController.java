package com.lms.exam.controller;

import com.lms.exam.api.mapper.CategoryMapper;
import com.lms.exam.bean.request.CategoryRequest;
import com.lms.exam.bean.response.CategoryResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/exam-categories")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'EXAMINER', 'PROCTOR', 'INVIGILATOR', 'EVALUATOR', 'DEPARTMENT', 'CONSULTANT', 'TEAMLEADER')")
public class CategoryController {
    private final CategoryService service;
    private final CategoryMapper mapper;
    private final ActorContext actorContext;

    public CategoryController(CategoryService service, CategoryMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @GetMapping
    @Operation(summary = "List active examination categories")
    public Page<CategoryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw com.lms.exam.application.ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        return service.list(PageRequest.of(page, size)).map(mapper::toResponse);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    @Operation(summary = "Create an examination category")
    public ResponseEntity<CategoryResponse> create(
            @Valid @RequestBody CategoryRequest request, JwtAuthenticationToken authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(
                service.create(request.code(), request.name(), request.description(),
                        actorContext.userId(authentication))));
    }

    @GetMapping("/{categoryId}")
    public CategoryResponse get(@PathVariable java.util.UUID categoryId) {
        return mapper.toResponse(service.get(categoryId));
    }

    @PutMapping("/{categoryId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public CategoryResponse update(@PathVariable java.util.UUID categoryId,
                                   @Valid @RequestBody CategoryRequest request,
                                   JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.update(categoryId, request.code(), request.name(),
                request.description(), actorContext.userId(authentication)));
    }

    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<Void> deactivate(
            @PathVariable java.util.UUID categoryId, JwtAuthenticationToken authentication) {
        service.deactivate(categoryId, actorContext.userId(authentication));
        return ResponseEntity.noContent().build();
    }
}
