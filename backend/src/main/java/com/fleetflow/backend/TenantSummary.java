package com.fleetflow.backend;

public record TenantSummary(Long id, String name, String slug, boolean active) {

    static TenantSummary from(Tenant tenant) {
        return new TenantSummary(
                tenant.getId(),
                tenant.getName(),
                tenant.getSlug(),
                tenant.isActive());
    }
}
