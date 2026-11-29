package com.fleetflow.backend;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record MaintenanceRequest(
        @NotNull Long vehicleId,
        @NotNull OffsetDateTime serviceDate,
        @NotNull @DecimalMin("0.0")
        @Digits(integer = 12, fraction = 2) BigDecimal mileage,
        @NotBlank @Size(max = 2000) String description,
        @NotNull @DecimalMin("0.0")
        @Digits(integer = 12, fraction = 2) BigDecimal serviceCost,
        @CurrencyCode String currency,
        OffsetDateTime nextServiceDate) {
}
