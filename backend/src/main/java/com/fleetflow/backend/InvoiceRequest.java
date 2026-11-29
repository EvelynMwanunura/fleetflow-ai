package com.fleetflow.backend;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import jakarta.validation.constraints.AssertTrue;

public record InvoiceRequest(
        @NotNull Long customerId,
        Long tripId,
        @NotBlank @Size(max = 100) String invoiceNumber,
        @NotNull @DecimalMin("0.0")
        @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @CurrencyCode String currency,
        @NotNull @PastOrPresent OffsetDateTime issuedAt,
        OffsetDateTime dueAt) {
    @AssertTrue(message = "due date must not be before issue date")
    public boolean isDueDateValid() {
        return dueAt == null || issuedAt == null || !dueAt.isBefore(issuedAt);
    }
}
