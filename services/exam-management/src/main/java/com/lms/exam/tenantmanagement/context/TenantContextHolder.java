package com.lms.exam.tenantmanagement.context;

import java.util.Optional;
import java.util.UUID;

public final class TenantContextHolder {
    private static final ThreadLocal<TenantContext> HOLDER = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static void set(TenantContext context) {
        HOLDER.set(context);
    }

    public static Optional<TenantContext> get() {
        return Optional.ofNullable(HOLDER.get());
    }

    public static TenantContext require() {
        TenantContext context = HOLDER.get();
        if (context == null) {
            throw new IllegalStateException("No TenantContext bound to current thread");
        }
        return context;
    }

    public static UUID currentUniversityId() {
        return get().map(TenantContext::universityId).orElse(null);
    }

    public static void clear() {
        HOLDER.remove();
    }
}
