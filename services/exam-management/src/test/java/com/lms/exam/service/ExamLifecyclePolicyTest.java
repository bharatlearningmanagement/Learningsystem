package com.lms.exam.service;


import com.lms.exam.config.DomainConfigurationProperties;
import com.lms.exam.application.ApiException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExamLifecyclePolicyTest {
    @Test
    void allowsOnlyTheSpecifiedTransitions() {
        var policy = new ExamLifecyclePolicy();
        Map<String, Set<String>> allowed = Map.of(
                "DRAFT", Set.of("READY_FOR_REVIEW"),
                "READY_FOR_REVIEW", Set.of("APPROVED", "DRAFT"),
                "APPROVED", Set.of("PUBLISHED", "DRAFT"),
                "PUBLISHED", Set.of("CLOSED", "CANCELLED"),
                "CLOSED", Set.of("ARCHIVED"));
        for (String current : DomainConfigurationProperties.current().allowedValues(DomainConfigurationProperties.EXAM_STATUS)) {
            for (String target : DomainConfigurationProperties.current().allowedValues(DomainConfigurationProperties.EXAM_STATUS)) {
                if (allowed.getOrDefault(current, Set.of()).contains(target)) {
                    assertThatCode(() -> policy.validate(current, target)).doesNotThrowAnyException();
                } else {
                    assertThatThrownBy(() -> policy.validate(current, target)).isInstanceOf(ApiException.class);
                }
            }
        }
    }
}
