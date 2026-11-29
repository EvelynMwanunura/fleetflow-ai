package com.fleetflow.backend;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record FuelSummary(
        Long id,
        Long vehicleId,
        OffsetDateTime occurredAt,
        BigDecimal quantityLitres,
        BigDecimal unitPrice,
        BigDecimal totalCost,
        String currency,
        BigDecimal odometerReading,
        String fuelStation) {

    static FuelSummary from(FuelTransaction transaction) {
        return new FuelSummary(
                transaction.getId(),
                transaction.getVehicleId(),
                transaction.getOccurredAt(),
                transaction.getQuantityLitres(),
                transaction.getUnitPrice(),
                transaction.getTotalCost(),
                transaction.getCurrency(),
                transaction.getOdometerReading(),
                transaction.getFuelStation());
    }
}
