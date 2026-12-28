package com.lms.exam.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnumRegistryPropertiesTest {

    @Test
    void configurationPropertiesLoadsAllCoreGroups() {
        DomainConfigurationProperties cfg = DomainConfigurationProperties.current();
        List<String> expectedGroups = List.of(
                DomainConfigurationProperties.EXAM_TYPE,
                DomainConfigurationProperties.EXAM_MODE,
                DomainConfigurationProperties.EXAM_STATUS,
                DomainConfigurationProperties.ASSIGNMENT_STATUS,
                DomainConfigurationProperties.ATTEMPT_STATUS,
                DomainConfigurationProperties.GRADING_STATUS,
                DomainConfigurationProperties.LATE_ENTRY_POLICY,
                DomainConfigurationProperties.PAPER_SNAPSHOT_STATUS,
                DomainConfigurationProperties.PROCTOR_EVENT_TYPE,
                DomainConfigurationProperties.QUESTION_DIFFICULTY,
                DomainConfigurationProperties.RESULT_VISIBILITY,
                DomainConfigurationProperties.SCHEDULE_STATUS,
                DomainConfigurationProperties.SECTION_SELECTION_MODE,
                DomainConfigurationProperties.SESSION_RECOVERY_POLICY,
                DomainConfigurationProperties.ACADEMIC_PATTERN,
                DomainConfigurationProperties.ACADEMIC_STATUS,
                DomainConfigurationProperties.DEGREE_LEVEL,
                DomainConfigurationProperties.STUDENT_ENROLMENT_STATUS,
                DomainConfigurationProperties.SUBJECT_TYPE,
                DomainConfigurationProperties.UNIVERSITY_STATUS,
                DomainConfigurationProperties.UNIVERSITY_TYPE,
                DomainConfigurationProperties.TENANT_ASSIGNMENT_STATUS,
                DomainConfigurationProperties.TENANT_STATUS,
                DomainConfigurationProperties.ROLE_SCOPE_LEVEL,
                DomainConfigurationProperties.SUBSCRIPTION_PLAN_CODE,
                DomainConfigurationProperties.PRE_EXAM_STATUS,
                DomainConfigurationProperties.EVIDENCE_TYPE,
                DomainConfigurationProperties.QUESTION_TYPE,
                DomainConfigurationProperties.DEPARTMENT_TYPE,
                DomainConfigurationProperties.DEPARTMENT_STATUS
        );

        for (String key : expectedGroups) {
            assertFalse(cfg.allowedValues(key).isEmpty(), "Missing property group: " + key);
        }

        assertTrue(cfg.isValidExamTransition("DRAFT", "READY_FOR_REVIEW"));
        assertFalse(cfg.isValidExamTransition("DRAFT", "PUBLISHED"));
        assertEquals(1, cfg.roleScopeRank("PLATFORM"));
        assertTrue(cfg.canManageScope("PLATFORM", "UNIVERSITY"));
        assertFalse(cfg.canManageScope("UNIVERSITY", "PLATFORM"));
    }
}
