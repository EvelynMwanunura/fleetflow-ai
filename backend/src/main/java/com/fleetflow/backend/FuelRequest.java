package com.fleetflow.backend;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record FuelRequest(
        @NotNull Long vehicleId,
        @NotNull @PastOrPresent OffsetDateTime occurredAt,
        @NotNull @DecimalMin(value = "0.001")
        @Digits(integer = 9, fraction = 3) BigDecimal quantityLitres,
        @NotNull @DecimalMin("0.0")
        @Digits(integer = 10, fraction = 4) BigDecimal unitPrice,
        @CurrencyCode String currency,
        @NotNull @DecimalMin("0.0")
        @Digits(integer = 12, fraction = 2) BigDecimal odometerReading,
        @Size(max = 200) String fuelStation) {
}
