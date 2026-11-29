package com.fleetflow.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Locale;

@Service
public class InvitationService {

    private final TenantContext tenantContext;
    private final ApplicationUserRepository userRepository;
    private final UserInvitationRepository invitationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private final String publicApiUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    public InvitationService(
            TenantContext tenantContext,
            ApplicationUserRepository userRepository,
            UserInvitationRepository invitationRepository,
            PasswordEncoder passwordEncoder,
            JavaMailSender mailSender,
            @Value("${fleetflow.security.public-api-url}") String publicApiUrl) {
        this.tenantContext = tenantContext;
        this.userRepository = userRepository;
        this.invitationRepository = invitationRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.publicApiUrl = publicApiUrl;
    }

    @Transactional
    public InvitationSummary invite(InvitationRequest request) {
        ApplicationUser inviter = tenantContext.requireCurrentUser();
        Long tenantId = tenantContext.requireTenantId();
        if (inviter.getRole() != UserRole.BUSINESS_ADMIN
                && inviter.getRole() != UserRole.FLEET_MANAGER) {
            throw new AccessDeniedException(
                    "Only business administrators and fleet managers can invite users.");
        }
        if (request.role() == UserRole.SUPER_ADMIN) {
            throw new AccessDeniedException(
                    "Tenant administrators cannot invite platform administrators.");
        }
        if (inviter.getRole() == UserRole.FLEET_MANAGER
                && request.role() != UserRole.DRIVER
                && request.role() != UserRole.DISPATCHER) {
            throw new AccessDeniedException(
                    "Fleet managers may invite drivers and dispatchers only.");
        }

        String email = AuthService.normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ResourceConflictException(
                    "An account with that email already exists.");
        }

        byte[] random = new byte[32];
        secureRandom.nextBytes(random);
        String rawToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(random);
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC)
                .plusHours(24);
        UserInvitation invitation = new UserInvitation(
                sha256(rawToken),
                tenantId,
                email,
                request.displayName().trim(),
                request.role(),
                expiresAt,
                inviter.getId());
        invitationRepository.save(invitation);
        sendInvitation(email, rawToken);
        return new InvitationSummary(email, expiresAt);
    }

    @Transactional
    public void accept(AcceptInvitationRequest request) {
        UserInvitation invitation = invitationRepository.findByIdForUpdate(
                        sha256(request.token()))
                .orElseThrow(InvalidInvitationException::new);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (invitation.getAcceptedAt() != null
                || !invitation.getExpiresAt().isAfter(now)
                || userRepository.existsByEmail(invitation.getEmail())) {
            throw new InvalidInvitationException();
        }

        try {
            userRepository.saveAndFlush(new ApplicationUser(
                    invitation.getTenantId(),
                    invitation.getEmail(),
                    invitation.getDisplayName(),
                    passwordEncoder.encode(request.password()),
                    invitation.getRole()));
        } catch (DataIntegrityViolationException exception) {
            if (DatabaseConstraintViolation.isUnique(
                    exception,
                    "uq_app_users_email")) {
                throw new ResourceConflictException(
                        "An account with that email already exists.");
            }
            throw exception;
        }
        invitation.accept(now);
    }

    private void sendInvitation(String email, String rawToken) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(email);
        message.setSubject("FleetFlow account invitation");
        message.setText("Complete account setup using this one-time invitation "
                + "token: " + rawToken + "\n"
                + "Submit it to " + publicApiUrl
                + "/api/v1/auth/invitations/accept in the token field. "
                + "The token expires in 24 hours.");
        mailSender.send(message);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
