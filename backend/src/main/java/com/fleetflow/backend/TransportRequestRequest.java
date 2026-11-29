package com.fleetflow.backend;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record TransportRequestRequest(
        @NotNull Long customerId,
        @NotBlank @Size(max = 500) String pickupLocation,
        @NotBlank @Size(max = 500) String deliveryLocation,
        @NotNull @FutureOrPresent OffsetDateTime requestedPickupAt,
        @NotBlank @Size(max = 2000) String cargoDescription,
        @NotNull @DecimalMin(value = "0.001") BigDecimal cargoWeight,
        @DecimalMin(value = "0.001") BigDecimal requiredCapacity) {
}
