package com.lms.exam.admission.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Integration client consuming authoritative role & permission definitions from role-management.
 */
@Component
public class RoleManagementClient {
    private static final Logger log = LoggerFactory.getLogger(RoleManagementClient.class);

    private final RestClient client;

    public RoleManagementClient(@Value("${role-management.base-url:http://localhost:8083}") String baseUrl) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
    }

    public record HierarchyChain(
            java.util.UUID userId,
            String roleCode,
            java.util.UUID universityId,
            java.util.UUID organisationId,
            java.util.UUID vendorId,
            java.util.UUID teamLeaderId,
            java.util.UUID consultantId,
            boolean active
    ) {}

    public HierarchyChain resolveHierarchyChain(String bearerToken, java.util.UUID universityId) {
        try {
            return client.get()
                    .uri("/api/v1/role-management/hierarchy/resolve")
                    .headers(h -> {
                        if (bearerToken != null && !bearerToken.isBlank()) {
                            h.set(HttpHeaders.AUTHORIZATION, bearerToken);
                        }
                        if (universityId != null) {
                            h.set("X-Tenant-Id", universityId.toString());
                        }
                    })
                    .retrieve()
                    .body(HierarchyChain.class);
        } catch (Exception ex) {
            log.warn("Role-management hierarchy lookup failed ({})", ex.getMessage());
            return null;
        }
    }

    public List<String> fetchEffectivePermissions(String bearerToken) {
        try {
            Map<String, Object> response = client.get()
                    .uri("/api/v1/tenant/context")
                    .headers(h -> {
                        if (bearerToken != null && !bearerToken.isBlank()) {
                            h.set(HttpHeaders.AUTHORIZATION, bearerToken);
                        }
                    })
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (response != null && response.get("permissions") instanceof List<?> perms) {
                return perms.stream().map(String::valueOf).toList();
            }
            return List.of();
        } catch (Exception ex) {
            log.warn("Role-management permission lookup unavailable ({})", ex.getMessage());
            return List.of();
        }
    }
}
