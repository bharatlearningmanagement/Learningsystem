package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamExaminerDelegationRepository;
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
