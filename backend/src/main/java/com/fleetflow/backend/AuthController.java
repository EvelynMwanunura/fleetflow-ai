package com.fleetflow.backend;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String SESSION_COOKIE = "FLEETFLOW_SESSION";

    private final AuthService authService;
    private final InvitationService invitationService;
    private final TenantContext tenantContext;
    private final boolean secureCookie;

    public AuthController(
            AuthService authService,
            InvitationService invitationService,
            TenantContext tenantContext,
            @Value("${fleetflow.security.cookie-secure:true}") boolean secureCookie) {
        this.authService = authService;
        this.invitationService = invitationService;
        this.tenantContext = tenantContext;
        this.secureCookie = secureCookie;
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken csrfToken) {
        csrfToken.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/register")
    public ResponseEntity<UserSummary> register(
            @Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<UserSummary> login(
            @Valid @RequestBody LoginRequest request) {
        AuthService.IssuedSession session = authService.login(request);
        Duration maxAge = Duration.between(Instant.now(), session.expiresAt());
        ResponseCookie cookie = ResponseCookie.from(
                        SESSION_COOKIE,
                        session.token())
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(session.user());
    }

    @GetMapping("/me")
    public ResponseEntity<UserSummary> currentUser() {
        return ResponseEntity.ok(
                UserSummary.from(tenantContext.requireCurrentUser()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal Jwt jwt) {
        authService.logout(jwt.getId());
        ResponseCookie cookie = ResponseCookie.from(SESSION_COOKIE, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .build();
    }

    @PostMapping("/invitations")
    public ResponseEntity<InvitationSummary> invite(
            @Valid @RequestBody InvitationRequest request) {
        return ResponseEntity.accepted()
                .body(invitationService.invite(request));
    }

    @PostMapping("/invitations/accept")
    public ResponseEntity<Void> acceptInvitation(
            @Valid @RequestBody AcceptInvitationRequest request) {
        invitationService.accept(request);
        return ResponseEntity.noContent().build();
    }
}
