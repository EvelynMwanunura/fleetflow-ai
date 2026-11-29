package com.fleetflow.backend;

public class StaleVehicleException extends RuntimeException {

    public StaleVehicleException(Long id) {
        super("Vehicle with ID " + id
                + " has changed since the supplied version.");
    }
}
