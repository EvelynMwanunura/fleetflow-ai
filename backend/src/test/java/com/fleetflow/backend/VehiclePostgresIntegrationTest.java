package com.fleetflow.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("integration")
@EnabledIfSystemProperty(
        named = "fleetflow.postgres.integration",
        matches = "true")
class VehiclePostgresIntegrationTest {

    private static final String INSERT_VEHICLE_SQL = """
            INSERT INTO vehicles (
                tenant_id, registration_number, make, model, year_of_manufacture,
                vehicle_type, capacity, current_mileage, status
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private ApplicationUserRepository userRepository;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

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
    void savesAndRetrievesVehicleFromPostgres() {
        Vehicle vehicle = new Vehicle();
        vehicle.setRegistrationNumber("IT-" + UUID.randomUUID());
        vehicle.setMake("FleetFlow");
        vehicle.setModel("Transit");
        vehicle.setYearOfManufacture(2024);
        vehicle.setVehicleType("VAN");
        vehicle.setCapacity(5.0);
        vehicle.setCurrentMileage(100.0);
        vehicle.setStatus("AVAILABLE");
        vehicle.setTenantId(tenantId);

        Vehicle savedVehicle = vehicleRepository.saveAndFlush(vehicle);
        try {
            assertEquals(0L, savedVehicle.getVersion());
            Vehicle retrievedVehicle = vehicleRepository
                    .findByTenantIdAndRegistrationNumberIgnoreCase(
                            tenantId,
                            savedVehicle.getRegistrationNumber())
                    .orElseThrow();

            assertEquals(savedVehicle.getId(), retrievedVehicle.getId());
            assertEquals(savedVehicle.getVersion(), retrievedVehicle.getVersion());
            assertEquals(
                    savedVehicle.getRegistrationNumber(),
                    retrievedVehicle.getRegistrationNumber());
        } finally {
            vehicleRepository.deleteById(savedVehicle.getId());
            vehicleRepository.flush();
        }
    }

    @Test
    void concurrentUpdatesWithSameVersionAllowOnlyOneCommit() throws Exception {
        Vehicle savedVehicle = vehicleRepository.saveAndFlush(
                createVehicle("IT-CONCURRENT-" + UUID.randomUUID()));
        CyclicBarrier bothTransactionsRead = new CyclicBarrier(2);
        AtomicReference<Long> firstReadVersion = new AtomicReference<>();
        AtomicReference<Long> secondReadVersion = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Vehicle> firstUpdate = executor.submit(
                    () -> updateInIndependentTransaction(
                            savedVehicle.getId(),
                            "Concurrent Winner A",
                            bothTransactionsRead,
                            firstReadVersion));
            Future<Vehicle> secondUpdate = executor.submit(
                    () -> updateInIndependentTransaction(
                            savedVehicle.getId(),
                            "Concurrent Winner B",
                            bothTransactionsRead,
                            secondReadVersion));

            int successfulUpdates = 0;
            int optimisticLockConflicts = 0;
            for (Future<Vehicle> update : List.of(firstUpdate, secondUpdate)) {
                try {
                    update.get(30, TimeUnit.SECONDS);
                    successfulUpdates++;
                } catch (ExecutionException exception) {
                    if (containsStaleVehicleException(exception)) {
                        optimisticLockConflicts++;
                    } else {
                        throw new AssertionError(
                                "Concurrent update failed unexpectedly",
                                exception.getCause());
                    }
                }
            }

            assertEquals(1, successfulUpdates);
            assertEquals(1, optimisticLockConflicts);
            assertEquals(Long.valueOf(0L), firstReadVersion.get());
            assertEquals(firstReadVersion.get(), secondReadVersion.get());

            Vehicle storedVehicle = vehicleRepository
                    .findById(savedVehicle.getId())
                    .orElseThrow();
            assertEquals(1L, storedVehicle.getVersion());
            assertTrue(Set.of(
                    "Concurrent Winner A",
                    "Concurrent Winner B").contains(storedVehicle.getMake()));
        } finally {
            executor.shutdownNow();
            vehicleRepository.deleteById(savedVehicle.getId());
            vehicleRepository.flush();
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
    void migrationAcceptsFixedYearUpperBound2100() {
        String registrationNumber = "IT-YEAR-" + UUID.randomUUID();
        try {
            insertVehicle(
                    registrationNumber,
                    2100,
                    "VAN",
                    null,
                    null,
                    "AVAILABLE");
        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE registration_number = ?",
                    registrationNumber);
        }
    }

    @Test
    void serviceTranslatesNormalizedRegistrationUniqueViolation() {
        String normalizedRegistration = "IT-DUP-" + UUID.randomUUID();
        String paddedLowercaseRegistration = "\t"
                + normalizedRegistration.toLowerCase(Locale.ROOT) + "\r\n";
        try {
            insertVehicle(
                    paddedLowercaseRegistration,
                    2024,
                    "VAN",
                    null,
                    null,
                    "AVAILABLE");

            Vehicle duplicate = createVehicle(normalizedRegistration);
            assertThrows(
                    DuplicateVehicleException.class,
                    () -> vehicleService.createVehicle(duplicate));
        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE tenant_id = ? "
                            + "AND registration_number = ?",
                    tenantId,
                    paddedLowercaseRegistration);
        }
    }

    @Test
    void postgresRejectsUnrelatedCheckConstraintViolation() {
        assertThrows(
                DataIntegrityViolationException.class,
                () -> insertVehicle(
                        "IT-CHECK-" + UUID.randomUUID(),
                        2024,
                        "VAN",
                        null,
                        null,
                        "INVALID"));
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
                        "IT-" + registrationSuffix + "-" + UUID.randomUUID(),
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

    private Vehicle updateInIndependentTransaction(
            Long vehicleId,
            String make,
            CyclicBarrier bothTransactionsRead,
            AtomicReference<Long> readVersion) {
        TenantTestAuthentication.authenticate(testUser.getId());
        TransactionTemplate transaction = new TransactionTemplate(
                transactionManager);
        try {
            return transaction.execute(status -> {
                Vehicle currentVehicle = vehicleRepository
                        .findByIdAndTenantId(vehicleId, tenantId)
                        .orElseThrow();
                readVersion.set(currentVehicle.getVersion());
                await(bothTransactionsRead);
                Vehicle update = createVehicle(
                        currentVehicle.getRegistrationNumber());
                update.setVersion(currentVehicle.getVersion());
                update.setMake(make);
                return vehicleService.updateVehicle(vehicleId, update);
            });
        } finally {
            TenantTestAuthentication.signOut();
        }
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "Interrupted while coordinating concurrent updates",
                    exception);
        } catch (BrokenBarrierException | TimeoutException exception) {
            throw new IllegalStateException(
                    "Concurrent update transactions did not synchronize",
                    exception);
        }
    }

    private static boolean containsStaleVehicleException(Throwable exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof StaleVehicleException) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private Vehicle createVehicle(String registrationNumber) {
        Vehicle vehicle = new Vehicle();
        vehicle.setTenantId(tenantId);
        vehicle.setRegistrationNumber(registrationNumber);
        vehicle.setMake("FleetFlow");
        vehicle.setModel("Transit");
        vehicle.setYearOfManufacture(2024);
        vehicle.setVehicleType("VAN");
        vehicle.setCapacity(null);
        vehicle.setCurrentMileage(null);
        vehicle.setStatus("AVAILABLE");
        return vehicle;
    }
}
