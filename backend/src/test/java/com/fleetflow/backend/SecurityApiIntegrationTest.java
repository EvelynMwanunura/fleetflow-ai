package com.fleetflow.backend;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "management.health.mail.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityApiIntegrationTest {

    private static final String PASSWORD = "local-test-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private ApplicationUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JavaMailSender mailSender;

    private String slug;
    private String adminEmail;
    private String driverEmail;
    private final List<String> testRoleEmails = new ArrayList<>();

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();
        slug = "test-" + suffix;
        adminEmail = "admin-" + suffix + "@fleetflow.invalid";
        driverEmail = "driver-" + suffix + "@fleetflow.invalid";
    }

    @AfterEach
    void cleanUp() {
        testRoleEmails.forEach(email ->
                userRepository.findByEmail(email).ifPresent(userRepository::delete));
        tenantRepository.findBySlug(slug).ifPresent(tenant -> {
            jdbcTemplate.update(
                    "DELETE FROM user_invitations WHERE tenant_id = ?",
                    tenant.getId());
            vehicleRepository.findAllByTenantId(tenant.getId())
                    .forEach(vehicleRepository::delete);
            vehicleRepository.flush();
            userRepository.findByEmail(driverEmail)
                    .ifPresent(userRepository::delete);
            userRepository.findByEmail(adminEmail)
                    .ifPresent(userRepository::delete);
            tenantRepository.delete(tenant);
        });
    }

    @Test
    void loginUsesHttpOnlyCookieAndLogoutRevokesItsSession() throws Exception {
        registerAdmin();

        var login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(adminEmail.toUpperCase(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(adminEmail))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(cookie().exists("FLEETFLOW_SESSION"))
                .andExpect(cookie().httpOnly("FLEETFLOW_SESSION", true))
                .andReturn();

        Cookie sessionCookie = login.getResponse().getCookie("FLEETFLOW_SESSION");
        mockMvc.perform(get("/api/v1/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(adminEmail));
        mockMvc.perform(get("/api/v1/vehicles").cookie(sessionCookie))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout").cookie(sessionCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));

        Cookie csrfCookie = fetchCsrfCookie();
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(sessionCookie, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/vehicles").cookie(sessionCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
        mockMvc.perform(get("/api/v1/auth/me").cookie(sessionCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void currentUserReturnsTheAuthenticatedUserSummary() throws Exception {
        registerAdmin();
        ApplicationUser expectedUser = userRepository.findByEmail(adminEmail)
                .orElseThrow();
        Cookie sessionCookie = login(adminEmail);

        mockMvc.perform(get("/api/v1/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(expectedUser.getId()))
                .andExpect(jsonPath("$.email").value(expectedUser.getEmail()))
                .andExpect(jsonPath("$.displayName").value("Test Admin"))
                .andExpect(jsonPath("$.role").value("BUSINESS_ADMIN"))
                .andExpect(jsonPath("$.tenantId").value(expectedUser.getTenantId()))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.sessionId").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void currentUserRequiresAnAuthenticatedSession() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void driverCannotAccessFinanceOrVehicleManagementEndpoints() throws Exception {
        registerAdmin();
        Tenant tenant = tenantRepository.findBySlug(slug).orElseThrow();
        userRepository.saveAndFlush(new ApplicationUser(
                tenant.getId(),
                driverEmail,
                "Test Driver",
                passwordEncoder.encode(PASSWORD),
                UserRole.DRIVER));

        var login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(driverEmail, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        Cookie sessionCookie = login.getResponse().getCookie("FLEETFLOW_SESSION");

        mockMvc.perform(get("/api/v1/finance/invoices").cookie(sessionCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access is denied."));

        mockMvc.perform(get("/api/v1/vehicles").cookie(sessionCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void vehicleReadPermissionsMatchTheRoleMatrix() throws Exception {
        registerAdmin();
        Long tenantId = tenantRepository.findBySlug(slug)
                .orElseThrow()
                .getId();
        Vehicle vehicle = vehicleRepository.saveAndFlush(createVehicle(
                tenantId,
                "AUTHZ-READ-" + UUID.randomUUID()));

        for (UserRole role : UserRole.values()) {
            Cookie sessionCookie = loginAsRole(role, tenantId);
            org.springframework.test.web.servlet.ResultMatcher expectedStatus =
                    role == UserRole.DRIVER
                            ? status().isForbidden()
                            : status().isOk();

            MockHttpServletRequestBuilder listRequest =
                    get("/api/v1/vehicles").cookie(sessionCookie);
            withTenantSelection(listRequest, role, tenantId);
            mockMvc.perform(listRequest).andExpect(expectedStatus);

            MockHttpServletRequestBuilder getRequest =
                    get("/api/v1/vehicles/{id}", vehicle.getId())
                            .cookie(sessionCookie);
            withTenantSelection(getRequest, role, tenantId);
            mockMvc.perform(getRequest).andExpect(expectedStatus);

            if (role == UserRole.SUPER_ADMIN) {
                mockMvc.perform(get("/api/v1/vehicles").cookie(sessionCookie))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.message").value(
                                "X-Tenant-ID header is required for platform administrator vehicle access."));
            } else if (role == UserRole.BUSINESS_ADMIN) {
                Long otherTenantId = tenantRepository.findBySlug("legacy")
                        .orElseThrow()
                        .getId();
                mockMvc.perform(get("/api/v1/vehicles")
                                .cookie(sessionCookie)
                                .header("X-Tenant-ID", otherTenantId))
                        .andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void vehicleWritePermissionsMatchTheRoleMatrix() throws Exception {
        registerAdmin();
        Long tenantId = tenantRepository.findBySlug(slug)
                .orElseThrow()
                .getId();

        for (UserRole role : UserRole.values()) {
            Cookie sessionCookie = loginAsRole(role, tenantId);
            Cookie csrfCookie = fetchCsrfCookie();
            boolean canWrite = role == UserRole.SUPER_ADMIN
                    || role == UserRole.BUSINESS_ADMIN
                    || role == UserRole.FLEET_MANAGER;
            String registration = "AUTHZ-WRITE-" + UUID.randomUUID();

            MockHttpServletRequestBuilder createRequest =
                    post("/api/v1/vehicles")
                            .cookie(sessionCookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(vehicleJson(registration));
            withTenantSelection(createRequest, role, tenantId);
            withCsrf(createRequest, csrfCookie);
            mockMvc.perform(createRequest)
                    .andExpect(canWrite
                            ? status().isCreated()
                            : status().isForbidden());

            Vehicle vehicle = vehicleRepository.saveAndFlush(
                    createVehicle(tenantId, registration + "-EXISTING"));
            MockHttpServletRequestBuilder updateRequest =
                    put("/api/v1/vehicles/{id}", vehicle.getId())
                            .cookie(sessionCookie)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(vehicleJsonWithVersion(
                                    vehicle.getRegistrationNumber(),
                                    0L));
            withTenantSelection(updateRequest, role, tenantId);
            withCsrf(updateRequest, csrfCookie);
            mockMvc.perform(updateRequest)
                    .andExpect(canWrite
                            ? status().isOk()
                            : status().isForbidden());

            MockHttpServletRequestBuilder deleteRequest =
                    delete("/api/v1/vehicles/{id}", vehicle.getId())
                            .cookie(sessionCookie);
            withTenantSelection(deleteRequest, role, tenantId);
            withCsrf(deleteRequest, csrfCookie);
            mockMvc.perform(deleteRequest)
                    .andExpect(canWrite
                            ? status().isNoContent()
                            : status().isForbidden());
        }
    }

    @Test
    void anonymousBusinessApiRequestUsesStandardUnauthorizedError() throws Exception {
        mockMvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication required."));
    }

    @Test
    void malformedRequestBodyUsesStandardBadRequestError() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Request body is invalid."));
    }

    @Test
    void invalidCredentialsUseConsistentUnauthorizedResponse() throws Exception {
        registerAdmin();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "not-the-correct-password"
                                }
                                """.formatted(adminEmail)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "missing-%s",
                                  "password": "not-the-correct-password"
                                }
                                """.formatted(adminEmail)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void concurrentDuplicateRegistrationsCreateOneTenantAndReturnConflict()
            throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(() ->
                    registerConcurrently(ready, start));
            Future<Integer> second = executor.submit(() ->
                    registerConcurrently(ready, start));

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int firstStatus = first.get(10, TimeUnit.SECONDS);
            int secondStatus = second.get(10, TimeUnit.SECONDS);

            assertEquals(1, List.of(firstStatus, secondStatus).stream()
                    .filter(statusCode -> statusCode == 201)
                    .count());
            assertEquals(1, List.of(firstStatus, secondStatus).stream()
                    .filter(statusCode -> statusCode == 409)
                    .count());
            assertEquals(1, tenantRepository.findAllByOrderByIdAsc(
                    org.springframework.data.domain.PageRequest.of(0, 1000))
                    .stream()
                    .filter(tenant -> tenant.getSlug().equals(slug))
                    .count());
            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(registrationJson()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("Conflict"));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void invitationTokenIsDeliveredByEmailAndCanOnlyBeAcceptedOnce()
            throws Exception {
        registerAdmin();
        Cookie adminCookie = login(adminEmail);
        Cookie csrfCookie = fetchCsrfCookie();

        mockMvc.perform(post("/api/v1/auth/invitations")
                        .cookie(adminCookie, csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "displayName": "Test Driver",
                                  "role": "DRIVER"
                                }
                                """.formatted(driverEmail)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value(driverEmail))
                .andExpect(jsonPath("$.token").doesNotExist());

        ArgumentCaptor<SimpleMailMessage> messageCaptor =
                ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        Matcher tokenMatch = Pattern.compile("token: ([^\\r\\n]+)")
                .matcher(messageCaptor.getValue().getText());
        assertTrue(tokenMatch.find());
        String invitationToken = tokenMatch.group(1);

        mockMvc.perform(post("/api/v1/auth/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "%s",
                                  "password": "%s"
                                }
                                """.formatted(invitationToken, PASSWORD)))
                .andExpect(status().isNoContent());
        assertEquals(
                UserRole.DRIVER,
                userRepository.findByEmail(driverEmail).orElseThrow().getRole());

        mockMvc.perform(post("/api/v1/auth/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "token": "%s",
                                  "password": "%s"
                                }
                                """.formatted(invitationToken, PASSWORD)))
                .andExpect(status().isBadRequest());
    }

    private void registerAdmin() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(adminEmail))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.role").value("BUSINESS_ADMIN"))
                .andExpect(content().string(not(containsString(PASSWORD))));
    }

    private int registerConcurrently(
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Concurrent registration start timed out.");
        }
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson()))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private String registrationJson() {
        return """
                {
                  "tenantName": "Test Fleet",
                  "tenantSlug": "%s",
                  "email": "%s",
                  "displayName": "Test Admin",
                  "password": "%s"
                }
                """.formatted(slug, adminEmail, PASSWORD);
    }

    private Cookie login(String email) throws Exception {
        var result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("FLEETFLOW_SESSION");
    }

    private Cookie loginAsRole(UserRole role, Long tenantId)
            throws Exception {
        String email = role.name().toLowerCase()
                + "-" + UUID.randomUUID() + "@fleetflow.invalid";
        testRoleEmails.add(email);
        userRepository.saveAndFlush(new ApplicationUser(
                role == UserRole.SUPER_ADMIN ? null : tenantId,
                email,
                "Test " + role.name(),
                passwordEncoder.encode(PASSWORD),
                role));
        return login(email);
    }

    private static void withTenantSelection(
            MockHttpServletRequestBuilder request,
            UserRole role,
            Long tenantId) {
        if (role == UserRole.SUPER_ADMIN) {
            request.header("X-Tenant-ID", tenantId);
        }
    }

    private static void withCsrf(
            MockHttpServletRequestBuilder request,
            Cookie csrfCookie) {
        request.cookie(csrfCookie)
                .header("X-XSRF-TOKEN", csrfCookie.getValue());
    }

    private static Vehicle createVehicle(Long tenantId, String registration) {
        Vehicle vehicle = new Vehicle();
        vehicle.setTenantId(tenantId);
        vehicle.setRegistrationNumber(registration);
        vehicle.setMake("FleetFlow");
        vehicle.setModel("Test Vehicle");
        vehicle.setYearOfManufacture(2024);
        vehicle.setVehicleType("VAN");
        vehicle.setCapacity(5.0);
        vehicle.setCurrentMileage(100.0);
        vehicle.setStatus("AVAILABLE");
        return vehicle;
    }

    private static String vehicleJson(String registration) {
        return """
                {
                  "registrationNumber": "%s",
                  "make": "FleetFlow",
                  "model": "Test Vehicle",
                  "yearOfManufacture": 2024,
                  "vehicleType": "VAN",
                  "capacity": 5.0,
                  "currentMileage": 100.0,
                  "status": "AVAILABLE"
                }
                """.formatted(registration);
    }

    private static String vehicleJsonWithVersion(
            String registration,
            long version) {
        return """
                {
                  "version": %d,
                  "registrationNumber": "%s",
                  "make": "FleetFlow",
                  "model": "Test Vehicle",
                  "yearOfManufacture": 2024,
                  "vehicleType": "VAN",
                  "capacity": 5.0,
                  "currentMileage": 100.0,
                  "status": "AVAILABLE"
                }
                """.formatted(version, registration);
    }

    private Cookie fetchCsrfCookie() throws Exception {
        var result = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        return result.getResponse().getCookie("XSRF-TOKEN");
    }
}
