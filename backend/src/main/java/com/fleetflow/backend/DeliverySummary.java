package com.fleetflow.backend;

import java.time.OffsetDateTime;

public record DeliverySummary(
        Long id,
        Long tripId,
        String status,
        String recipientName,
        OffsetDateTime deliveredAt,
        String proofDocumentKey,
        String notes,
        String failedReason) {

    static DeliverySummary from(Delivery delivery) {
        return new DeliverySummary(
                delivery.getId(),
                delivery.getTripId(),
                delivery.getStatus(),
                delivery.getRecipientName(),
                delivery.getDeliveredAt(),
                delivery.getProofDocumentKey(),
                delivery.getNotes(),
                delivery.getFailedReason());
    }
}
