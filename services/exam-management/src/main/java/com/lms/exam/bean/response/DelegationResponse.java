package com.lms.exam.bean.response;

import com.lms.exam.entity.ExamExaminerDelegation;
import java.time.Instant;
import java.util.UUID;

public record DelegationResponse(UUID examId, UUID examinerId, UUID grantedBy, Instant grantedAt) {
    public static DelegationResponse from(ExamExaminerDelegation delegation) {
        return new DelegationResponse(delegation.getExamId(), delegation.getExaminerId(),
                delegation.getGrantedBy(), delegation.getGrantedAt());
    }
}
