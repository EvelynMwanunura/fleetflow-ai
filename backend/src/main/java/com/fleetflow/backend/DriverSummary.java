package com.fleetflow.backend;

import java.time.LocalDate;

public record DriverSummary(
        Long id,
        String fullName,
        String email,
        String phone,
        String licenceNumber,
        LocalDate licenceExpiry,
        String status) {

    static DriverSummary from(Driver driver) {
        return new DriverSummary(
                driver.getId(),
                driver.getFullName(),
                driver.getEmail(),
                driver.getPhone(),
                driver.getLicenceNumber(),
                driver.getLicenceExpiry(),
                driver.getStatus());
    }
}
