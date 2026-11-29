package com.fleetflow.backend;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class TenantTestAuthentication {

    private TenantTestAuthentication() {
    }

    static ApplicationUser signIn(
            Long tenantId,
            ApplicationUserRepository userRepository) {
        ApplicationUser user = userRepository.saveAndFlush(
                new ApplicationUser(
                        tenantId,
                        "test-" + UUID.randomUUID() + "@fleetflow.invalid",
                        "Test Administrator",
                        "test-only-password-hash",
                        UserRole.BUSINESS_ADMIN));
        authenticate(user.getId());
        return user;
    }

    static void authenticate(Long userId) {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-only-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .claim("roles", List.of(UserRole.BUSINESS_ADMIN.name()))
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt));
    }

    static void signOut() {
        SecurityContextHolder.clearContext();
    }
}
