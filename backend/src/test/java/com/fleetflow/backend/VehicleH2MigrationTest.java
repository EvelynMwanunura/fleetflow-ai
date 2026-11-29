package com.fleetflow.backend;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class VehicleH2MigrationTest {

    private static final String INSERT_VEHICLE_SQL = """
            INSERT INTO vehicles (
                tenant_id, registration_number, make, model, year_of_manufacture,
                vehicle_type, capacity, current_mileage, status
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_PRE_TENANT_VEHICLE_SQL = """
            INSERT INTO vehicles (
                registration_number, make, model, year_of_manufacture,
                vehicle_type, capacity, current_mileage, status
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private ApplicationUserRepository userRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private Flyway flyway;

    private Long tenantId;
    private ApplicationUser testUser;

    @BeforeEach
    void setUpTenantAuthentication() {
        tenantId = tenantRepository.findBySlug("legacy")
                .orElseThrow()
                .getId();
        testUser = TenantTestAuthentication.signIn(tenantId, userRepository);
    }

    @AfterEach
    void clearTenantAuthentication() {
        TenantTestAuthentication.signOut();
        if (testUser != null) {
            userRepository.delete(testUser);
        }
    }

    @Test
    void migrationEnforcesVehicleCheckConstraints() {
        assertRejectedInsert("invalid-type", 2024, "INVALID", 5.0, 100.0,
                "AVAILABLE");
        assertRejectedInsert("invalid-status", 2024, "VAN", 5.0, 100.0,
                "INVALID");
        assertRejectedInsert("year-too-early", 1899, "VAN", 5.0, 100.0,
                "AVAILABLE");
        assertRejectedInsert("year-too-late", 2101, "VAN", 5.0, 100.0,
                "AVAILABLE");
        assertRejectedInsert("negative-capacity", 2024, "VAN", -0.1, 100.0,
                "AVAILABLE");
        assertRejectedInsert("negative-mileage", 2024, "VAN", 5.0, -0.1,
                "AVAILABLE");
    }

    @Test
    void migrationAcceptsFixedYearUpperBoundAndRejectsNormalizedDuplicates() {
        String normalizedRegistration = "H2-" + UUID.randomUUID();
        String paddedLowercaseRegistration = " "
                + normalizedRegistration.toLowerCase(Locale.ROOT) + " ";
        try {
            insertVehicle(
                    normalizedRegistration,
                    2100,
                    "VAN",
                    null,
                    null,
                    "AVAILABLE");

            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> insertVehicle(
                            paddedLowercaseRegistration,
                            2024,
                            "VAN",
                            null,
                            null,
                            "AVAILABLE"));
        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE registration_number_normalized = ?",
                    normalizedRegistration);
        }
    }

    @Test
    void v3MigrationBackfillsExistingVehiclesWithVersionZero() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL(
                "jdbc:h2:mem:vehicle_v3_" + UUID.randomUUID()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        JdbcTemplate isolatedJdbcTemplate = new JdbcTemplate(dataSource);
        String registrationNumber = "H2-BACKFILL-" + UUID.randomUUID();

        try {
            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .target(MigrationVersion.fromVersion("2"))
                    .load()
                    .migrate();

            insertPreTenantVehicle(isolatedJdbcTemplate, registrationNumber);

            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .load()
                    .migrate();

            assertEquals(
                    0L,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT version FROM vehicles WHERE registration_number = ?",
                            Long.class,
                            registrationNumber));
        } finally {
            isolatedJdbcTemplate.execute("SHUTDOWN");
        }
    }

    @Test
    void v4MigrationPreservesLegacyVehiclesAndScopesRegistrationUniqueness()
            throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL(
                "jdbc:h2:mem:vehicle_v4_" + UUID.randomUUID()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        JdbcTemplate isolatedJdbcTemplate = new JdbcTemplate(dataSource);
        String registrationNumber = "H2-TENANT-" + UUID.randomUUID();
        String secondTenantSlug = "tenant-" + UUID.randomUUID();

        try {
            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .target(MigrationVersion.fromVersion("3"))
                    .load()
                    .migrate();

            String generatedConstraint = isolatedJdbcTemplate.queryForObject(
                    """
                            SELECT tc.constraint_name
                            FROM information_schema.table_constraints tc
                            JOIN information_schema.key_column_usage kcu
                              ON kcu.constraint_catalog = tc.constraint_catalog
                             AND kcu.constraint_schema = tc.constraint_schema
                             AND kcu.constraint_name = tc.constraint_name
                             AND kcu.table_catalog = tc.table_catalog
                             AND kcu.table_schema = tc.table_schema
                             AND kcu.table_name = tc.table_name
                            WHERE tc.table_schema = 'PUBLIC'
                              AND tc.table_name = 'VEHICLES'
                              AND tc.constraint_type = 'UNIQUE'
                            GROUP BY tc.constraint_name
                            HAVING COUNT(*) = 1
                               AND MAX(kcu.column_name) = 'REGISTRATION_NUMBER'
                            """,
                    String.class);
            isolatedJdbcTemplate.execute(
                    "ALTER TABLE vehicles RENAME CONSTRAINT \""
                            + generatedConstraint.replace("\"", "\"\"")
                            + "\" TO \"RENAMED_REGISTRATION_UNIQUE\"");
            insertPreTenantVehicle(isolatedJdbcTemplate, registrationNumber);

            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .load()
                    .migrate();

            Long legacyTenantId = isolatedJdbcTemplate.queryForObject(
                    "SELECT tenant_id FROM vehicles WHERE registration_number = ?",
                    Long.class,
                    registrationNumber);
            assertEquals(
                    "legacy",
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT slug FROM tenants WHERE id = ?",
                            String.class,
                            legacyTenantId));
            assertEquals(
                    0L,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT version FROM vehicles WHERE registration_number = ?",
                            Long.class,
                            registrationNumber));

            isolatedJdbcTemplate.update(
                    "INSERT INTO tenants (name, slug) VALUES (?, ?)",
                    "Second Fleet",
                    secondTenantSlug);
            Long secondTenantId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM tenants WHERE slug = ?",
                    Long.class,
                    secondTenantSlug);

            isolatedJdbcTemplate.update(
                    INSERT_VEHICLE_SQL,
                    secondTenantId,
                    registrationNumber,
                    "FleetFlow",
                    "Transit",
                    2024,
                    "VAN",
                    5.0,
                    100.0,
                    "AVAILABLE");
            assertEquals(
                    2,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM vehicles "
                                    + "WHERE registration_number = ?",
                            Integer.class,
                            registrationNumber));
        } finally {
            isolatedJdbcTemplate.execute("SHUTDOWN");
        }
    }

    @Test
    void v5MigrationBackfillsTripCustomerAndConstrainsInvoiceCustomer()
            throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL(
                "jdbc:h2:mem:invoice_v5_" + UUID.randomUUID()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        JdbcTemplate isolatedJdbcTemplate = new JdbcTemplate(dataSource);
        String suffix = UUID.randomUUID().toString();
        String registrationNumber = "H2-INVOICE-" + suffix;

        try {
            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .target(MigrationVersion.fromVersion("4"))
                    .load()
                    .migrate();

            Long legacyTenantId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM tenants WHERE slug = 'legacy'",
                    Long.class);
            isolatedJdbcTemplate.update(
                    INSERT_VEHICLE_SQL,
                    legacyTenantId,
                    registrationNumber,
                    "FleetFlow",
                    "Transit",
                    2024,
                    "VAN",
                    5.0,
                    100.0,
                    "AVAILABLE");
            Long vehicleId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM vehicles WHERE registration_number = ?",
                    Long.class,
                    registrationNumber);

            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO drivers (
                                tenant_id, full_name, licence_number,
                                licence_expiry, status
                            ) VALUES (?, 'Migration Driver', ?, DATE '2030-01-01', 'AVAILABLE')
                            """,
                    legacyTenantId,
                    "H2-LIC-" + suffix);
            Long driverId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM drivers WHERE licence_number = ?",
                    Long.class,
                    "H2-LIC-" + suffix);

            isolatedJdbcTemplate.update(
                    "INSERT INTO customers (tenant_id, name) VALUES (?, ?)",
                    legacyTenantId,
                    "Migration Customer");
            Long customerId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM customers WHERE name = ?",
                    Long.class,
                    "Migration Customer");
            isolatedJdbcTemplate.update(
                    "INSERT INTO customers (tenant_id, name) VALUES (?, ?)",
                    legacyTenantId,
                    "Other Migration Customer");
            Long otherCustomerId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM customers WHERE name = ?",
                    Long.class,
                    "Other Migration Customer");

            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO transport_requests (
                                tenant_id, customer_id, pickup_location,
                                delivery_location, requested_pickup_at,
                                cargo_description, cargo_weight, status
                            ) VALUES (?, ?, 'Origin', 'Destination',
                                CURRENT_TIMESTAMP, 'Cargo', 1, 'REQUESTED')
                            """,
                    legacyTenantId,
                    customerId);
            Long requestId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM transport_requests WHERE customer_id = ?",
                    Long.class,
                    customerId);
            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO trips (
                                tenant_id, transport_request_id, driver_id,
                                vehicle_id, status, pickup_location,
                                destination_location
                            ) VALUES (?, ?, ?, ?, 'PLANNED', 'Origin', 'Destination')
                            """,
                    legacyTenantId,
                    requestId,
                    driverId,
                    vehicleId);
            Long tripId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM trips WHERE transport_request_id = ?",
                    Long.class,
                    requestId);
            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO invoices (
                                tenant_id, customer_id, trip_id, invoice_number,
                                amount, currency, status, issued_at
                            ) VALUES (?, ?, ?, ?, 50, 'USD', 'DRAFT', CURRENT_TIMESTAMP)
                            """,
                    legacyTenantId,
                    customerId,
                    tripId,
                    "H2-INV-" + suffix);

            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .load()
                    .migrate();

            assertEquals(
                    customerId,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT customer_id FROM trips WHERE id = ?",
                            Long.class,
                            tripId));
            assertEquals(
                    1,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM invoices WHERE trip_id = ?",
                            Integer.class,
                            tripId));
            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> isolatedJdbcTemplate.update(
                            """
                                    INSERT INTO invoices (
                                        tenant_id, customer_id, trip_id,
                                        invoice_number, amount, currency, status,
                                        issued_at
                                    ) VALUES (?, ?, ?, ?, 25, 'USD', 'DRAFT',
                                        CURRENT_TIMESTAMP)
                                    """,
                            legacyTenantId,
                            otherCustomerId,
                            tripId,
                            "H2-INV-MISMATCH-" + suffix));
        } finally {
            isolatedJdbcTemplate.execute("SHUTDOWN");
        }
    }

    @Test
    void v6MigrationPreservesHistoryAndNormalizesRegistrationWhitespace()
            throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL(
                "jdbc:h2:mem:integrity_v6_" + UUID.randomUUID()
                        + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        JdbcTemplate isolatedJdbcTemplate = new JdbcTemplate(dataSource);
        String suffix = UUID.randomUUID().toString();
        String registrationNumber = "H2-NORMALIZED-" + suffix;
        Long legacyTenantId;
        Long requestId;
        Long actorId;

        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .target(MigrationVersion.fromVersion("5"))
                    .load();
            flyway.migrate();

            legacyTenantId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM tenants WHERE slug = 'legacy'",
                    Long.class);
            insertVehicle(
                    isolatedJdbcTemplate,
                    legacyTenantId,
                    registrationNumber);

            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO app_users (
                                tenant_id, email, display_name, password_hash,
                                role
                            ) VALUES (?, ?, 'History Actor', 'test-hash',
                                'BUSINESS_ADMIN')
                            """,
                    legacyTenantId,
                    "history-" + suffix + "@fleetflow.invalid");
            actorId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM app_users WHERE email = ?",
                    Long.class,
                    "history-" + suffix + "@fleetflow.invalid");

            isolatedJdbcTemplate.update(
                    "INSERT INTO customers (tenant_id, name) VALUES (?, ?)",
                    legacyTenantId,
                    "History Customer " + suffix);
            Long customerId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM customers WHERE name = ?",
                    Long.class,
                    "History Customer " + suffix);
            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO transport_requests (
                                tenant_id, customer_id, pickup_location,
                                delivery_location, requested_pickup_at,
                                cargo_description, cargo_weight, status
                            ) VALUES (?, ?, 'Origin', 'Destination',
                                CURRENT_TIMESTAMP, 'Cargo', 1, 'REQUESTED')
                            """,
                    legacyTenantId,
                    customerId);
            requestId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM transport_requests WHERE customer_id = ?",
                    Long.class,
                    customerId);
            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO transport_request_history (
                                tenant_id, request_id, status, changed_by_user_id
                            ) VALUES (?, ?, 'REQUESTED', ?)
                            """,
                    legacyTenantId,
                    requestId,
                    actorId);

            flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .locations(
                            "classpath:db/migration",
                            "classpath:db/migration-h2")
                    .load();
            flyway.migrate();
            flyway.migrate();

            assertEquals(
                    1,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM vehicles "
                                    + "WHERE tenant_id = ? AND registration_number = ?",
                            Integer.class,
                            legacyTenantId,
                            registrationNumber));
            assertEquals(
                    actorId,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT changed_by_user_id "
                                    + "FROM transport_request_history "
                                    + "WHERE request_id = ?",
                            Long.class,
                            requestId));
            assertEquals(
                    1,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM transport_request_history "
                                    + "WHERE tenant_id = ? AND request_id = ? "
                                    + "AND status = 'REQUESTED'",
                            Integer.class,
                            legacyTenantId,
                            requestId));

            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> insertVehicle(
                            isolatedJdbcTemplate,
                            legacyTenantId,
                            "\t" + registrationNumber.toLowerCase(Locale.ROOT)
                                    + "\r\n"));

            isolatedJdbcTemplate.update(
                    "INSERT INTO tenants (name, slug) VALUES (?, ?)",
                    "Registration Scope " + suffix,
                    "scope-" + suffix);
            Long secondTenantId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM tenants WHERE slug = ?",
                    Long.class,
                    "scope-" + suffix);
            insertVehicle(
                    isolatedJdbcTemplate,
                    secondTenantId,
                    registrationNumber.toLowerCase(Locale.ROOT));

            isolatedJdbcTemplate.update(
                    """
                            INSERT INTO app_users (
                                tenant_id, email, display_name, password_hash,
                                role
                            ) VALUES (?, ?, 'Other Actor', 'test-hash',
                                'BUSINESS_ADMIN')
                            """,
                    secondTenantId,
                    "other-history-" + suffix + "@fleetflow.invalid");
            Long otherActorId = isolatedJdbcTemplate.queryForObject(
                    "SELECT id FROM app_users WHERE email = ?",
                    Long.class,
                    "other-history-" + suffix + "@fleetflow.invalid");
            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> isolatedJdbcTemplate.update(
                            """
                                    INSERT INTO transport_request_history (
                                        tenant_id, request_id, status,
                                        changed_by_user_id
                                    ) VALUES (?, ?, 'ASSIGNED', ?)
                                    """,
                            legacyTenantId,
                            requestId,
                            otherActorId));
            assertEquals(
                    "6",
                    flyway.info().current().getVersion().getVersion());
            isolatedJdbcTemplate.update(
                    "DELETE FROM app_users WHERE id = ?",
                    actorId);
            assertEquals(
                    1,
                    isolatedJdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM transport_request_history "
                                    + "WHERE tenant_id = ? AND request_id = ? "
                                    + "AND status = 'REQUESTED' "
                                    + "AND changed_by_user_id IS NULL",
                            Integer.class,
                            legacyTenantId,
                            requestId));
        } finally {
            isolatedJdbcTemplate.execute("SHUTDOWN");
        }
    }

    @Test
    void freshH2TestDatabaseAppliesAllVersionedMigrations() {
        assertEquals(
                "6",
                flyway.info().current().getVersion().getVersion());
    }

    @Test
    void serviceUpdateIncrementsVersionAndRejectsStaleVersion() {
        Vehicle vehicle = createVehicle("H2-VERSION-" + UUID.randomUUID());
        Vehicle saved = vehicleRepository.saveAndFlush(vehicle);
        try {
            assertEquals(0L, saved.getVersion());

            Vehicle update = createUpdateRequest(saved, 0L);
            update.setMake("Updated Make");
            Vehicle updated = vehicleService.updateVehicle(saved.getId(), update);

            assertEquals(1L, updated.getVersion());
            assertEquals("Updated Make", updated.getMake());
            assertEquals(
                    1L,
                    vehicleRepository.findById(saved.getId())
                            .orElseThrow()
                            .getVersion());

            Vehicle staleUpdate = createUpdateRequest(saved, 0L);
            assertThrows(
                    StaleVehicleException.class,
                    () -> vehicleService.updateVehicle(
                            saved.getId(),
                            staleUpdate));
        } finally {
            vehicleRepository.deleteById(saved.getId());
            vehicleRepository.flush();
        }
    }

    @Test
    void serviceScopesVehicleAccessAndRegistrationUniquenessToTenant() {
        String registrationNumber = "H2-SCOPED-" + UUID.randomUUID();
        Vehicle localVehicle = vehicleRepository.saveAndFlush(
                createVehicle(registrationNumber));
        Tenant secondTenant = tenantRepository.saveAndFlush(
                new Tenant("Second Test Fleet", "test-" + UUID.randomUUID()));
        Vehicle otherTenantVehicle = createVehicle(registrationNumber);
        otherTenantVehicle.setTenantId(secondTenant.getId());

        try {
            Vehicle savedOtherTenantVehicle = vehicleRepository.saveAndFlush(
                    otherTenantVehicle);

            assertFalse(vehicleService.getAllVehicles().stream()
                    .anyMatch(vehicle -> vehicle.getId()
                            .equals(savedOtherTenantVehicle.getId())));
            assertThrows(
                    VehicleNotFoundException.class,
                    () -> vehicleService.getVehicleById(
                            savedOtherTenantVehicle.getId()));
            assertThrows(
                    DataIntegrityViolationException.class,
                    () -> jdbcTemplate.update(
                            """
                                    INSERT INTO fuel_transactions (
                                        tenant_id, vehicle_id, occurred_at,
                                        quantity_litres, unit_price, total_cost,
                                        currency, odometer_reading
                                    ) VALUES (
                                        ?, ?, CURRENT_TIMESTAMP, 1, 1, 1, 'USD', 100
                                    )
                                    """,
                            tenantId,
                            savedOtherTenantVehicle.getId()));
        } finally {
            vehicleRepository.delete(otherTenantVehicle);
            vehicleRepository.delete(localVehicle);
            vehicleRepository.flush();
            tenantRepository.delete(secondTenant);
        }
    }

    private void assertRejectedInsert(
            String registrationSuffix,
            int year,
            String vehicleType,
            Double capacity,
            Double mileage,
            String status) {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertVehicle(
                        "H2-" + registrationSuffix + "-" + UUID.randomUUID(),
                        year,
                        vehicleType,
                        capacity,
                        mileage,
                        status));
    }

    private void insertVehicle(
            String registrationNumber,
            int year,
            String vehicleType,
            Double capacity,
            Double mileage,
            String status) {
        jdbcTemplate.update(
                INSERT_VEHICLE_SQL,
                tenantId,
                registrationNumber,
                "FleetFlow",
                "Transit",
                year,
                vehicleType,
                capacity,
                mileage,
                status);
    }

    private static void insertVehicle(
            JdbcTemplate jdbcTemplate,
            Long tenantId,
            String registrationNumber) {
        jdbcTemplate.update(
                INSERT_VEHICLE_SQL,
                tenantId,
                registrationNumber,
                "FleetFlow",
                "Transit",
                2024,
                "VAN",
                5.0,
                100.0,
                "AVAILABLE");
    }

    private static void insertPreTenantVehicle(
            JdbcTemplate jdbcTemplate,
            String registrationNumber) {
        jdbcTemplate.update(
                INSERT_PRE_TENANT_VEHICLE_SQL,
                registrationNumber,
                "FleetFlow",
                "Transit",
                2024,
                "VAN",
                5.0,
                100.0,
                "AVAILABLE");
    }

    private Vehicle createVehicle(String registrationNumber) {
        Vehicle vehicle = new Vehicle();
        vehicle.setTenantId(tenantId);
        vehicle.setRegistrationNumber(registrationNumber);
        vehicle.setMake("FleetFlow");
        vehicle.setModel("Transit");
        vehicle.setYearOfManufacture(2024);
        vehicle.setVehicleType("VAN");
        vehicle.setCapacity(5.0);
        vehicle.setCurrentMileage(100.0);
        vehicle.setStatus("AVAILABLE");
        return vehicle;
    }

    private Vehicle createUpdateRequest(Vehicle vehicle, Long version) {
        Vehicle update = createVehicle(vehicle.getRegistrationNumber());
        update.setVersion(version);
        return update;
    }
}
