package com.lms.exam.role.controller;

import com.lms.exam.role.dto.RbacDtos.RoleMasterResponse;
import com.lms.exam.role.service.TenantRbacService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/roles", "/api/v1/role-management/roles"})
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
public class RoleMasterController {
    private final TenantRbacService rbacService;

    public RoleMasterController(TenantRbacService rbacService) {
        this.rbacService = rbacService;
    }

    @GetMapping("/master")
    @Operation(summary = "List canonical Role Master entries mapped to EMUMS system RBAC roles")
    public List<RoleMasterResponse> listRoleMaster(@RequestParam(required = false) String status) {
        return rbacService.listRoleMaster(status);
    }
}
