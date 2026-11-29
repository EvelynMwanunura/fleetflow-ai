package com.fleetflow.backend;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BusinessDuplicateConflictTest {

    @Test
    void driverLicenceUniqueViolationBecomesConflict() {
        DriverRepository repository = mock(DriverRepository.class);
        TenantContext tenantContext = mock(TenantContext.class);
        when(tenantContext.requireTenantId()).thenReturn(1L);
        when(repository.existsByTenantIdAndLicenceNumber(1L, "LIC-1"))
                .thenReturn(false);
        DataIntegrityViolationException violation =
                uniqueViolation("uq_drivers_tenant_licence");
        when(repository.saveAndFlush(any(Driver.class))).thenThrow(violation);
        DriverService service = new DriverService(repository, tenantContext);

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(new DriverRequest(
                        "Driver",
                        null,
                        null,
                        "LIC-1",
                        LocalDate.now().plusDays(1))));
    }

    @Test
    void customerBusinessRegistrationUniqueViolationBecomesConflict() {
        CustomerRepository repository = mock(CustomerRepository.class);
        TenantContext tenantContext = mock(TenantContext.class);
        when(tenantContext.requireTenantId()).thenReturn(1L);
        when(repository.existsByTenantIdAndBusinessRegistration(1L, "REG-1"))
                .thenReturn(false);
        DataIntegrityViolationException violation =
                uniqueViolation("uq_customers_tenant_business_registration");
        when(repository.saveAndFlush(any(Customer.class))).thenThrow(violation);
        CustomerService service = new CustomerService(repository, tenantContext);

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(new CustomerRequest(
                        "Customer",
                        null,
                        null,
                        null,
                        "REG-1",
                        null,
                        null)));
    }

    @Test
    void unrelatedCustomerIntegrityFailureIsRethrown() {
        CustomerRepository repository = mock(CustomerRepository.class);
        TenantContext tenantContext = mock(TenantContext.class);
        when(tenantContext.requireTenantId()).thenReturn(1L);
        DataIntegrityViolationException violation =
                new DataIntegrityViolationException(
                        "Database integrity violation",
                        new ConstraintViolationException(
                                "Database integrity violation",
                                new SQLException("Database integrity violation", "23514"),
                                "ck_customers_status"));
        when(repository.saveAndFlush(any(Customer.class))).thenThrow(violation);
        CustomerService service = new CustomerService(repository, tenantContext);

        DataIntegrityViolationException thrown = assertThrows(
                DataIntegrityViolationException.class,
                () -> service.create(new CustomerRequest(
                        "Customer",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null)));

        assertSame(violation, thrown);
    }

    @Test
    void tenantSlugUniqueViolationBecomesConflict() {
        TenantRepository tenantRepository = mock(TenantRepository.class);
        ApplicationUserRepository userRepository =
                mock(ApplicationUserRepository.class);
        when(tenantRepository.existsBySlug("fleet")).thenReturn(false);
        when(userRepository.existsByEmail("admin@example.invalid"))
                .thenReturn(false);
        when(tenantRepository.saveAndFlush(any(Tenant.class)))
                .thenThrow(uniqueViolation("uq_tenants_slug"));
        AuthService service = new AuthService(
                tenantRepository,
                userRepository,
                mock(AuthSessionRepository.class),
                mock(PasswordEncoder.class),
                mock(JwtEncoder.class),
                "issuer",
                Duration.ofMinutes(15));

        assertThrows(
                ResourceConflictException.class,
                () -> service.register(new RegisterRequest(
                        "Fleet",
                        "fleet",
                        "admin@example.invalid",
                        "Admin",
                        "test-password-long")));
        verify(userRepository, never()).saveAndFlush(any(ApplicationUser.class));
    }

    @Test
    void userEmailUniqueViolationBecomesConflict() {
        TenantRepository tenantRepository = mock(TenantRepository.class);
        ApplicationUserRepository userRepository =
                mock(ApplicationUserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        Tenant tenant = mock(Tenant.class);
        when(tenantRepository.existsBySlug("fleet")).thenReturn(false);
        when(userRepository.existsByEmail("admin@example.invalid"))
                .thenReturn(false);
        when(tenantRepository.saveAndFlush(any(Tenant.class)))
                .thenReturn(tenant);
        when(tenant.getId()).thenReturn(1L);
        when(passwordEncoder.encode("test-password-long")).thenReturn("hash");
        when(userRepository.saveAndFlush(any(ApplicationUser.class)))
                .thenThrow(uniqueViolation("uq_app_users_email"));
        AuthService service = new AuthService(
                tenantRepository,
                userRepository,
                mock(AuthSessionRepository.class),
                passwordEncoder,
                mock(JwtEncoder.class),
                "issuer",
                Duration.ofMinutes(15));

        assertThrows(
                ResourceConflictException.class,
                () -> service.register(new RegisterRequest(
                        "Fleet",
                        "fleet",
                        "admin@example.invalid",
                        "Admin",
                        "test-password-long")));
    }

    @Test
    void invitationAcceptanceEmailUniqueViolationBecomesConflict() {
        TenantContext tenantContext = mock(TenantContext.class);
        ApplicationUserRepository userRepository =
                mock(ApplicationUserRepository.class);
        UserInvitationRepository invitationRepository =
                mock(UserInvitationRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        UserInvitation invitation = mock(UserInvitation.class);
        when(invitationRepository.findByIdForUpdate(anyString()))
                .thenReturn(Optional.of(invitation));
        when(invitation.getAcceptedAt()).thenReturn(null);
        when(invitation.getExpiresAt())
                .thenReturn(OffsetDateTime.now(ZoneOffset.UTC).plusHours(1));
        when(invitation.getEmail()).thenReturn("invitee@example.invalid");
        when(invitation.getTenantId()).thenReturn(1L);
        when(invitation.getDisplayName()).thenReturn("Invitee");
        when(invitation.getRole()).thenReturn(UserRole.DRIVER);
        when(userRepository.existsByEmail("invitee@example.invalid"))
                .thenReturn(false);
        when(passwordEncoder.encode("test-password-long")).thenReturn("hash");
        when(userRepository.saveAndFlush(any(ApplicationUser.class)))
                .thenThrow(uniqueViolation("uq_app_users_email"));
        InvitationService service = new InvitationService(
                tenantContext,
                userRepository,
                invitationRepository,
                passwordEncoder,
                mock(JavaMailSender.class),
                "http://localhost");

        assertThrows(
                ResourceConflictException.class,
                () -> service.accept(new AcceptInvitationRequest(
                        "one-time-token",
                        "test-password-long")));
        verify(invitation, never()).accept(any(OffsetDateTime.class));
    }

    private static DataIntegrityViolationException uniqueViolation(
            String constraintName) {
        return new DataIntegrityViolationException(
                "Database integrity violation",
                new ConstraintViolationException(
                        "Database integrity violation",
                        new SQLException("Database integrity violation", "23505"),
                        constraintName));
    }
}
