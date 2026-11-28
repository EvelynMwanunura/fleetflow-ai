package com.fleetflow.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("integration")
@EnabledIfSystemProperty(
        named = "fleetflow.postgres.integration",
        matches = "true")
class VehiclePostgresIntegrationTest {

    @Autowired
    private VehicleRepository vehicleRepository;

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
}
