package com.fleetflow.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("integration")
@EnabledIfSystemProperty(
        named = "fleetflow.postgres.integration",
        matches = "true")
class VehiclePostgresIntegrationTest {

    private static final String INSERT_VEHICLE_SQL = """
            INSERT INTO vehicles (
                registration_number, make, model, year_of_manufacture,
                vehicle_type, capacity, current_mileage, status
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private VehicleService vehicleService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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

        Vehicle savedVehicle = vehicleRepository.saveAndFlush(vehicle);
        try {
            Vehicle retrievedVehicle = vehicleRepository
                    .findByRegistrationNumber(savedVehicle.getRegistrationNumber())
                    .orElseThrow();

            assertEquals(savedVehicle.getId(), retrievedVehicle.getId());
            assertEquals(
                    savedVehicle.getRegistrationNumber(),
                    retrievedVehicle.getRegistrationNumber());
        } finally {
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
        String paddedLowercaseRegistration = " "
                + normalizedRegistration.toLowerCase(Locale.ROOT) + " ";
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
                    "DELETE FROM vehicles WHERE UPPER(BTRIM(registration_number)) = ?",
                    normalizedRegistration);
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

    @Test
    void serviceRethrowsUnrelatedDatabaseDataViolation() {
        Vehicle invalidVehicle = createVehicle("IT-DATA-" + UUID.randomUUID());
        invalidVehicle.setMake("M".repeat(256));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> vehicleService.createVehicle(invalidVehicle));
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
                registrationNumber,
                "FleetFlow",
                "Transit",
                year,
                vehicleType,
                capacity,
                mileage,
                status);
    }

    private static Vehicle createVehicle(String registrationNumber) {
        Vehicle vehicle = new Vehicle();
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
