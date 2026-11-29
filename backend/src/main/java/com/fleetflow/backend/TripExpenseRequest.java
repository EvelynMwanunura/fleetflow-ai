package com.fleetflow.backend;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record TripExpenseRequest(
        @NotNull Long tripId,
        @NotBlank @Size(max = 60) String category,
        @NotNull @DecimalMin("0.0")
        @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @CurrencyCode String currency,
        @NotNull @PastOrPresent OffsetDateTime expenseDate,
        @Size(max = 500) String documentKey,
        @Size(max = 1000) String notes) {
}
