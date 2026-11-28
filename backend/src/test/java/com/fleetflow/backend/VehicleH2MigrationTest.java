package com.fleetflow.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class VehicleH2MigrationTest {

    private static final String INSERT_VEHICLE_SQL = """
            INSERT INTO vehicles (
                registration_number, make, model, year_of_manufacture,
                vehicle_type, capacity, current_mileage, status
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
                registrationNumber,
                "FleetFlow",
                "Transit",
                year,
                vehicleType,
                capacity,
                mileage,
                status);
    }
}
