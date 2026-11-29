package com.fleetflow.backend;

import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;

public record DispatchRequest(
        @NotNull Long transportRequestId,
        @NotNull Long driverId,
        @NotNull Long vehicleId,
        OffsetDateTime plannedDepartureAt) {
}
