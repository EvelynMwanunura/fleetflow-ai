package com.fleetflow.backend;

public record UserSummary(
        Long id,
        String email,
        String displayName,
        UserRole role,
        Long tenantId) {

    static UserSummary from(ApplicationUser user) {
        return new UserSummary(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole(),
                user.getTenantId());
    }
}
