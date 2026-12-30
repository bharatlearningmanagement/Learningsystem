package com.lms.exam.query;

import com.lms.exam.application.ActorContext;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/saved-filters")
@PreAuthorize("isAuthenticated()")
public class SavedFilterController {

    private final SavedFilterService service;
    private final ActorContext actor;

    public SavedFilterController(SavedFilterService service, ActorContext actor) {
        this.service = service;
        this.actor = actor;
    }

    @GetMapping
    public List<SavedFilterService.SavedFilterPresetView> list(
            @RequestParam String pageKey,
            JwtAuthenticationToken auth
    ) {
        return service.listForPage(
                actor.userId(auth), actor.organisationId(auth),
                TenantContextHolder.currentUniversityId(), callerRoles(auth), pageKey
        );
    }

    @PostMapping
    public ResponseEntity<SavedFilterService.SavedFilterPresetView> create(
            @RequestBody SavedFilterService.SavePresetRequest req,
            JwtAuthenticationToken auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(
                actor.userId(auth), actor.organisationId(auth),
                TenantContextHolder.currentUniversityId(), callerRoles(auth), req
        ));
    }

    @PutMapping("/{id}")
    public SavedFilterService.SavedFilterPresetView update(
            @PathVariable UUID id,
            @RequestBody SavedFilterService.SavePresetRequest req,
            JwtAuthenticationToken auth
    ) {
        return service.update(
                id, actor.userId(auth), actor.organisationId(auth),
                TenantContextHolder.currentUniversityId(), callerRoles(auth), req
        );
    }

    @PostMapping("/{id}/default")
    public SavedFilterService.SavedFilterPresetView setDefault(
            @PathVariable UUID id,
            JwtAuthenticationToken auth
    ) {
        return service.setDefault(id, actor.userId(auth), actor.organisationId(auth));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, JwtAuthenticationToken auth) {
        service.delete(id, actor.userId(auth), actor.organisationId(auth));
        return ResponseEntity.noContent().build();
    }

    private static Set<String> callerRoles(JwtAuthenticationToken auth) {
        Set<String> roles = new LinkedHashSet<>();
        for (GrantedAuthority ga : auth.getAuthorities()) {
            String a = ga.getAuthority();
            if (a != null && a.startsWith("ROLE_")) roles.add(a.substring(5));
        }
        String claim = auth.getToken().getClaimAsString("role");
        if (claim != null && !claim.isBlank()) {
            roles.add(claim.trim().toUpperCase().replaceFirst("^ROLE_", ""));
        }
        return roles;
    }
}
