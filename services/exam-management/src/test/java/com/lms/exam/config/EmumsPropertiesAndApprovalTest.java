package com.lms.exam.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmumsPropertiesAndApprovalTest {

    @Test
    void defaultPropertiesSatisfySecurityInvariants() {
        EmumsProperties props = new EmumsProperties();
        assertFalse(props.getExamination().isSelfApprovalAllowed());
        assertFalse(props.getApproval().isSelfApprovalAllowed());
        assertTrue(props.getApproval().isRejectionReasonRequired());
        assertTrue(props.getExamination().getCreation().isRequireBlueprint());
        assertTrue(props.getExamination().getCreation().isRequireQuestionPaperForPublication());
        assertDoesNotThrow(props::validateSecurityInvariants);
    }

    @Test
    void enablingApprovalSelfApprovalIsRejectedAtStartup() {
        EmumsProperties props = new EmumsProperties();
        props.getApproval().setSelfApprovalAllowed(true);
        assertThrows(IllegalStateException.class, props::validateSecurityInvariants);
    }

    @Test
    void enablingExaminationSelfApprovalIsRejectedAtStartup() {
        EmumsProperties props = new EmumsProperties();
        props.getExamination().setSelfApprovalAllowed(true);
        assertThrows(IllegalStateException.class, props::validateSecurityInvariants);
    }
}
