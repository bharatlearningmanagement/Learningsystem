package com.lms.exam.integration.rolemanagement;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Integration client for reading authoritative roles, effective permissions,
 * and department records from role-management-service.
 */
@Component
public class RoleManagementClient {
    private final RestClient restClient;

    public RoleManagementClient(
            @Value("${role-management.base-url:http://localhost:8083}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public record ActiveTenantContext(
            UUID userId,
            UUID universityId,
            UUID organisationId,
            String tenantKey,
            String universityName,
            boolean platformAdmin,
            Set<String> roles,
            Set<String> permissions
    ) {}

    public record RoleMasterItem(
            Long roleId,
            String roleCode,
            String roleName,
            String roleType,
            String mappedSystemRole,
            String status
    ) {}

    public record DepartmentItem(
            UUID id,
            UUID universityId,
            String code,
            String name,
            String departmentType,
            UUID parentDepartmentId,
            String status
    ) {}

    public ActiveTenantContext resolveContext(String bearerToken, UUID universityId) {
        return restClient.get()
                .uri("/api/v1/role-management/tenant/context")
                .headers(h -> {
                    h.set(HttpHeaders.AUTHORIZATION, bearerToken);
                    if (universityId != null) {
                        h.set("X-Tenant-Id", universityId.toString());
                    }
                })
                .retrieve()
                .body(ActiveTenantContext.class);
    }

    public List<RoleMasterItem> listRoleMaster(String bearerToken) {
        return restClient.get()
                .uri("/api/v1/role-management/roles/master")
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    public DepartmentItem getDepartment(String bearerToken, UUID departmentId) {
        return restClient.get()
                .uri("/api/v1/role-management/departments/{id}", departmentId)
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .retrieve()
                .body(DepartmentItem.class);
    }
}
