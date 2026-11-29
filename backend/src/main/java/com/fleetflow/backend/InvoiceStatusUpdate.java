package com.fleetflow.backend;

import jakarta.validation.constraints.NotNull;

public record InvoiceStatusUpdate(@NotNull InvoiceStatus status) {
}
