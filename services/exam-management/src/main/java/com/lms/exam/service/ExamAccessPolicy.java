package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamExaminerDelegationRepository;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ExamAccessPolicy {
    private final ExamExaminerDelegationRepository delegations;

    public ExamAccessPolicy(ExamExaminerDelegationRepository delegations) {
        this.delegations = delegations;
    }

    public void requireAccess(Examination exam, UUID actorId, boolean administrator) {
        var tenantCtx = TenantContextHolder.get().orElse(null);
        if (tenantCtx != null && !tenantCtx.platformAdmin() && tenantCtx.universityId() != null
                && exam.getUniversityId() != null && !tenantCtx.universityId().equals(exam.getUniversityId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Cross-tenant access denied for this examination");
        }
        if (administrator || exam.getCreatedBy().equals(actorId)) return;
        if (isAuthenticatedExaminer(actorId) && delegations.existsByExamIdAndExaminerId(exam.getId(), actorId)) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
    }

    public boolean isAuthenticatedExaminer(UUID actorId) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated()
                && actorId.toString().equals(jwt.getToken().getSubject())
                && jwt.getAuthorities().stream()
                        .anyMatch(authority -> authority.getAuthority().equals("ROLE_EXAMINER"));
    }
}
