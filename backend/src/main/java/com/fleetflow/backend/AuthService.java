package com.fleetflow.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final TenantRepository tenantRepository;
    private final ApplicationUserRepository userRepository;
    private final AuthSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final Duration tokenTtl;

    public AuthService(
            TenantRepository tenantRepository,
            ApplicationUserRepository userRepository,
            AuthSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            @Value("${fleetflow.security.jwt-issuer}") String issuer,
            @Value("${fleetflow.security.jwt-ttl}") Duration tokenTtl) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.tokenTtl = tokenTtl;
    }

    @Transactional
    public UserSummary register(RegisterRequest request) {
        String slug = request.tenantSlug().trim().toLowerCase(Locale.ROOT);
        String email = normalizeEmail(request.email());
        if (tenantRepository.existsBySlug(slug)) {
            throw new ResourceConflictException(
                    "An organisation with that URL slug already exists.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ResourceConflictException(
                    "An account with that email already exists.");
        }

        Tenant tenant;
        try {
            tenant = tenantRepository.saveAndFlush(
                    new Tenant(request.tenantName().trim(), slug));
        } catch (DataIntegrityViolationException exception) {
            if (DatabaseConstraintViolation.isUnique(
                    exception,
                    "uq_tenants_slug")) {
                throw new ResourceConflictException(
                        "An organisation with that URL slug already exists.");
            }
            throw exception;
        }

        ApplicationUser user;
        try {
            user = userRepository.saveAndFlush(new ApplicationUser(
                    tenant.getId(),
                    email,
                    request.displayName().trim(),
                    passwordEncoder.encode(request.password()),
                    UserRole.BUSINESS_ADMIN));
        } catch (DataIntegrityViolationException exception) {
            if (DatabaseConstraintViolation.isUnique(
                    exception,
                    "uq_app_users_email")) {
                throw new ResourceConflictException(
                        "An account with that email already exists.");
            }
            throw exception;
        }
        return UserSummary.from(user);
    }

    @Transactional
    public IssuedSession login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        ApplicationUser user = userRepository.findByEmail(email)
                .orElseThrow(AuthenticationFailureException::new);
        if (!user.isActive()
                || !passwordEncoder.matches(
                        request.password(),
                        user.getPasswordHash())) {
            throw new AuthenticationFailureException();
        }
        if (user.getTenantId() != null) {
            Tenant tenant = tenantRepository.findById(user.getTenantId())
                    .orElseThrow(AuthenticationFailureException::new);
            if (!tenant.isActive()) {
                throw new AuthenticationFailureException();
            }
        }

        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(tokenTtl);
        String tokenId = UUID.randomUUID().toString();
        sessionRepository.save(new AuthSession(
                tokenId,
                user.getId(),
                OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC)));

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(user.getId().toString())
                .id(tokenId)
                .claim("roles", List.of(user.getRole().name()))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims)).getTokenValue();
        return new IssuedSession(token, expiresAt, UserSummary.from(user));
    }

    @Transactional
    public void logout(String tokenId) {
        if (tokenId != null) {
            sessionRepository.revoke(
                    tokenId,
                    OffsetDateTime.now(ZoneOffset.UTC));
        }
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public record IssuedSession(
            String token,
            Instant expiresAt,
            UserSummary user) {
    }
}
