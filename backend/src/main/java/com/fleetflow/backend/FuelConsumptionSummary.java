package com.fleetflow.backend;

import java.math.BigDecimal;

public record FuelConsumptionSummary(
        Long vehicleId,
        int transactionCount,
        BigDecimal distanceKm,
        BigDecimal litresPer100Km) {
}
