package com.fleetflow.backend;

import jakarta.validation.constraints.NotNull;

public record MaintenanceStatusUpdate(@NotNull MaintenanceStatus status) {
}
