package com.lms.exam.service;

import com.lms.exam.bean.request.SectionRuleRequest;
import com.lms.exam.bean.response.SectionRuleResponse;

import java.util.UUID;

public interface SectionRuleService {
    SectionRuleResponse get(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator);
    SectionRuleResponse update(
            UUID organisationId, UUID examId, UUID sectionId, UUID actorId,
            boolean administrator, SectionRuleRequest request);
}
