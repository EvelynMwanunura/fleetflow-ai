package com.fleetflow.backend;

public class VehicleTenantSelectionRequiredException extends RuntimeException {

    public VehicleTenantSelectionRequiredException() {
        super("X-Tenant-ID header is required for platform administrator vehicle access.");
    }
}
