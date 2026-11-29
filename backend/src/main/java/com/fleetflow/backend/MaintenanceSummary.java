package com.fleetflow.backend;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record MaintenanceSummary(
        Long id,
        Long vehicleId,
        OffsetDateTime serviceDate,
        BigDecimal mileage,
        String description,
        BigDecimal serviceCost,
        String currency,
        MaintenanceStatus status,
        OffsetDateTime nextServiceDate) {

    static MaintenanceSummary from(MaintenanceRecord record) {
        return new MaintenanceSummary(
                record.getId(),
                record.getVehicleId(),
                record.getServiceDate(),
                record.getMileage(),
                record.getDescription(),
                record.getServiceCost(),
                record.getCurrency(),
                record.getStatus(),
                record.getNextServiceDate());
    }
}
