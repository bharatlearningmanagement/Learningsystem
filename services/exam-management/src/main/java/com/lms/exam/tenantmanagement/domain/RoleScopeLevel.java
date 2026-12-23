package com.lms.exam.tenantmanagement.domain;

public enum RoleScopeLevel {
    PLATFORM(1),
    MULTI_UNIVERSITY(2),
    UNIVERSITY(3),
    DEPARTMENT(4),
    EXAMINATION(5);

    private final int level;

    RoleScopeLevel(int level) {
        this.level = level;
    }

    public int level() {
        return level;
    }

    public boolean canManage(RoleScopeLevel target) {
        return this.level <= target.level;
    }
}
