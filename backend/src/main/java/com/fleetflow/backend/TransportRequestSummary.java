package com.fleetflow.backend;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record TransportRequestSummary(
        Long id,
        Long customerId,
        String pickupLocation,
        String deliveryLocation,
        OffsetDateTime requestedPickupAt,
        String cargoDescription,
        BigDecimal cargoWeight,
        BigDecimal requiredCapacity,
        TransportRequestStatus status) {

    static TransportRequestSummary from(TransportRequest request) {
        return new TransportRequestSummary(
                request.getId(),
                request.getCustomerId(),
                request.getPickupLocation(),
                request.getDeliveryLocation(),
                request.getRequestedPickupAt(),
                request.getCargoDescription(),
                request.getCargoWeight(),
                request.getRequiredCapacity(),
                request.getStatus());
    }
}
