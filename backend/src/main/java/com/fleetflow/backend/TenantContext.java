package com.fleetflow.backend;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class TenantContext {

    private final ApplicationUserRepository userRepository;
    private final TenantRepository tenantRepository;

    public TenantContext(
            ApplicationUserRepository userRepository,
            TenantRepository tenantRepository) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
    }

    public ApplicationUser requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new AccessDeniedException("Authenticated account required.");
        }

        Long userId;
        try {
            userId = Long.valueOf(jwtAuthentication.getToken().getSubject());
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("Authenticated account is invalid.");
        }

        ApplicationUser user = userRepository.findById(userId)
                .orElseThrow(() -> new AccessDeniedException(
                        "Authenticated account is no longer available."));
        if (!user.isActive()) {
            throw new AccessDeniedException("Account is inactive.");
        }
        return user;
    }

    public Long requireTenantId() {
        ApplicationUser user = requireCurrentUser();
        Long tenantId = user.getTenantId();
        if (tenantId == null) {
            throw new AccessDeniedException(
                    "Platform administrators cannot access tenant data.");
        }

        return requireActiveTenant(tenantId);
    }

    public Long requireVehicleTenantId(Long selectedTenantId) {
        ApplicationUser user = requireCurrentUser();
        if (user.getRole() == UserRole.SUPER_ADMIN) {
            if (selectedTenantId == null) {
                throw new VehicleTenantSelectionRequiredException();
            }
            return requireActiveTenant(selectedTenantId);
        }

        Long tenantId = user.getTenantId();
        if (tenantId == null) {
            throw new AccessDeniedException(
                    "Platform administrators cannot access tenant data.");
        }
        if (selectedTenantId != null && !selectedTenantId.equals(tenantId)) {
            throw new AccessDeniedException(
                    "Tenant selection is not allowed for this account.");
        }
        return requireActiveTenant(tenantId);
    }

    private Long requireActiveTenant(Long tenantId) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new AccessDeniedException(
                        "Tenant is no longer available."));
        if (!tenant.isActive()) {
            throw new AccessDeniedException("Tenant is inactive.");
        }
        return tenantId;
    }
}
