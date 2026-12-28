package com.lms.exam.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * HTTP client for querying authoritative role assignments, effective permissions,
 * and active university memberships from role-management-service.
 * Authentication credentials and password hashes remain owned by auth-service.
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

    public record RoleSummary(
            UUID id,
            String code,
            String name,
            String scopeLevel,
            UUID universityId,
            boolean systemRole,
            String status,
            Set<String> permissions
    ) {}

    public ActiveTenantContext getCurrentContext(String bearerToken, UUID universityId) {
        return restClient.get()
                .uri("/api/v1/tenant/context")
                .headers(h -> {
                    h.set(HttpHeaders.AUTHORIZATION, bearerToken);
                    if (universityId != null) {
                        h.set("X-Tenant-Id", universityId.toString());
                    }
                })
                .retrieve()
                .body(ActiveTenantContext.class);
    }

    public List<RoleSummary> listRoles(String bearerToken, UUID universityId) {
        return restClient.get()
                .uri(uriBuilder -> {
                    var b = uriBuilder.path("/api/v1/tenant/roles");
                    if (universityId != null) {
                        b.queryParam("universityId", universityId);
                    }
                    return b.build();
                })
                .header(HttpHeaders.AUTHORIZATION, bearerToken)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }
}
