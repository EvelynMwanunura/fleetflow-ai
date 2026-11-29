package com.fleetflow.backend;

import java.time.OffsetDateTime;

public record TripSummary(
        Long id,
        Long transportRequestId,
        Long driverId,
        Long vehicleId,
        TripStatus status,
        String pickupLocation,
        String destinationLocation,
        OffsetDateTime plannedDepartureAt,
        OffsetDateTime actualDepartureAt,
        OffsetDateTime actualArrivalAt) {

    static TripSummary from(Trip trip) {
        return new TripSummary(
                trip.getId(),
                trip.getTransportRequestId(),
                trip.getDriverId(),
                trip.getVehicleId(),
                trip.getStatus(),
                trip.getPickupLocation(),
                trip.getDestinationLocation(),
                trip.getPlannedDepartureAt(),
                trip.getActualDepartureAt(),
                trip.getActualArrivalAt());
    }
}
