package com.fleetflow.backend;

import jakarta.validation.constraints.NotNull;

public record RequestStatusUpdate(@NotNull TransportRequestStatus status) {
}
