package com.lms.exam.role.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.role.dto.UserDtos.SaveUserProfileRequest;
import com.lms.exam.role.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UniversityUserServiceTest {

    private final UniversityUserService service =
            new UniversityUserService(new JdbcTemplate(), new ObjectMapper());

    private SaveUserProfileRequest baseRequest(
            String loginMethod,
            String roleScope,
            List<UUID> roleIds,
            List<UUID> deptIds,
            LocalDate memberStart,
            LocalDate memberEnd,
            LocalDate roleEff,
            LocalDate roleExp) {
        return new SaveUserProfileRequest(
                UUID.randomUUID(), "Asha", "K", "Sharma", null,
                "asha.sharma@uni.edu", "+919876543210", "en",
                "EMP-101", "Professor", "asha.sharma", loginMethod,
                null, "ACADEMIC", roleScope,
                roleIds, roleIds == null || roleIds.isEmpty() ? null : roleIds.getFirst(),
                deptIds, deptIds == null || deptIds.isEmpty() ? null : deptIds.getFirst(),
                roleEff, roleExp, "PERMANENT", memberStart, memberEnd,
                true, "Initial onboarding");
    }

    @Test
    void rejectsPlatformScopeInUniversityUserCreation() {
        SaveUserProfileRequest req = baseRequest(
                "LOCAL", "PLATFORM", List.of(UUID.randomUUID()), List.of(),
                LocalDate.now(), null, null, null);
        assertThrows(ApiException.class, () -> service.validateCommon(req, true));
    }

    @Test
    void rejectsSubmitWithoutRoles() {
        SaveUserProfileRequest req = baseRequest(
                "LOCAL", "UNIVERSITY", List.of(), List.of(),
                LocalDate.now(), null, null, null);
        assertThrows(ApiException.class, () -> service.validateCommon(req, true));
    }

    @Test
    void rejectsDepartmentScopeWithoutDepartment() {
        SaveUserProfileRequest req = baseRequest(
                "LOCAL", "DEPARTMENT", List.of(UUID.randomUUID()), List.of(),
                LocalDate.now(), null, null, null);
        assertThrows(ApiException.class, () -> service.validateCommon(req, true));
    }

    @Test
    void rejectsInvalidMembershipDates() {
        SaveUserProfileRequest req = baseRequest(
                "LOCAL", "UNIVERSITY", List.of(UUID.randomUUID()), List.of(),
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 1), null, null);
        assertThrows(ApiException.class, () -> service.validateCommon(req, true));
    }

    @Test
    void rejectsInvalidRoleExpiryDates() {
        SaveUserProfileRequest req = baseRequest(
                "LOCAL", "UNIVERSITY", List.of(UUID.randomUUID()), List.of(),
                LocalDate.now(), null,
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 1));
        assertThrows(ApiException.class, () -> service.validateCommon(req, true));
    }

    @Test
    void rejectsUnsupportedLoginMethod() {
        SaveUserProfileRequest req = baseRequest(
                "BASIC", "UNIVERSITY", List.of(UUID.randomUUID()), List.of(),
                LocalDate.now(), null, null, null);
        assertThrows(ApiException.class, () -> service.validateCommon(req, true));
    }

    @Test
    void acceptsValidUniversityScopedRequest() {
        SaveUserProfileRequest req = baseRequest(
                "LOCAL", "DEPARTMENT", List.of(UUID.randomUUID()), List.of(UUID.randomUUID()),
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1),
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1));
        assertDoesNotThrow(() -> service.validateCommon(req, true));
    }
}
