package com.lms.exam.role.service;

import com.lms.exam.role.domain.RoleScopeLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoleScopeLevelHierarchyTest {

    @Test
    void platformCanManageAllLowerScopes() {
        assertTrue(RoleScopeLevel.PLATFORM.canManage(RoleScopeLevel.PLATFORM));
        assertTrue(RoleScopeLevel.PLATFORM.canManage(RoleScopeLevel.MULTI_UNIVERSITY));
        assertTrue(RoleScopeLevel.PLATFORM.canManage(RoleScopeLevel.UNIVERSITY));
        assertTrue(RoleScopeLevel.PLATFORM.canManage(RoleScopeLevel.DEPARTMENT));
        assertTrue(RoleScopeLevel.PLATFORM.canManage(RoleScopeLevel.EXAMINATION));
    }

    @Test
    void universityCannotManagePlatformOrMultiUniversity() {
        assertFalse(RoleScopeLevel.UNIVERSITY.canManage(RoleScopeLevel.PLATFORM));
        assertFalse(RoleScopeLevel.UNIVERSITY.canManage(RoleScopeLevel.MULTI_UNIVERSITY));
        assertTrue(RoleScopeLevel.UNIVERSITY.canManage(RoleScopeLevel.UNIVERSITY));
        assertTrue(RoleScopeLevel.UNIVERSITY.canManage(RoleScopeLevel.DEPARTMENT));
        assertTrue(RoleScopeLevel.UNIVERSITY.canManage(RoleScopeLevel.EXAMINATION));
    }

    @Test
    void departmentCannotManageUniversityOrAbove() {
        assertFalse(RoleScopeLevel.DEPARTMENT.canManage(RoleScopeLevel.PLATFORM));
        assertFalse(RoleScopeLevel.DEPARTMENT.canManage(RoleScopeLevel.MULTI_UNIVERSITY));
        assertFalse(RoleScopeLevel.DEPARTMENT.canManage(RoleScopeLevel.UNIVERSITY));
        assertTrue(RoleScopeLevel.DEPARTMENT.canManage(RoleScopeLevel.DEPARTMENT));
        assertTrue(RoleScopeLevel.DEPARTMENT.canManage(RoleScopeLevel.EXAMINATION));
    }
}
