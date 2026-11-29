package com.fleetflow.backend;

public class VehicleVersionRequiredException extends RuntimeException {

    public VehicleVersionRequiredException() {
        super("A vehicle version is required for updates.");
    }
}
