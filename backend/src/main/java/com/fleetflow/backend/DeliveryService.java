package com.fleetflow.backend;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Set;

@Service
public class DeliveryService {

    private static final Set<String> DELIVERY_STATUSES =
            Set.of("DELIVERED", "FAILED");

    private final DeliveryRepository deliveryRepository;
    private final TripRepository tripRepository;
    private final TenantContext tenantContext;

    public DeliveryService(
            DeliveryRepository deliveryRepository,
            TripRepository tripRepository,
            TenantContext tenantContext) {
        this.deliveryRepository = deliveryRepository;
        this.tripRepository = tripRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional
    public DeliverySummary record(Long tripId, DeliveryRequest request) {
        Long tenantId = tenantContext.requireTenantId();
        Trip trip = tripRepository.findByIdAndTenantIdForUpdate(tripId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found."));
        if (trip.getStatus() != TripStatus.COMPLETED) {
            throw new ResourceConflictException(
                    "Delivery can only be recorded for a completed trip.");
        }
        Delivery delivery = deliveryRepository.findByTripIdAndTenantIdForUpdate(
                        tripId,
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Delivery record not found."));
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!"PENDING".equals(delivery.getStatus())
                || !DELIVERY_STATUSES.contains(status)) {
            throw new ResourceConflictException(
                    "Delivery status cannot be changed from its current state.");
        }
        if ("FAILED".equals(status)
                && (request.failedReason() == null
                || request.failedReason().isBlank())) {
            throw new ResourceConflictException(
                    "A failed delivery requires a failure reason.");
        }
        if ("DELIVERED".equals(status)
                && (request.recipientName() == null
                || request.recipientName().isBlank())) {
            throw new ResourceConflictException(
                    "A delivered shipment requires a recipient name.");
        }

        delivery.record(
                status,
                normalize(request.recipientName()),
                "DELIVERED".equals(status)
                        ? OffsetDateTime.now(ZoneOffset.UTC)
                        : null,
                normalize(request.proofDocumentKey()),
                normalize(request.notes()),
                normalize(request.failedReason()));
        return DeliverySummary.from(delivery);
    }

    @Transactional(readOnly = true)
    public DeliverySummary get(Long tripId) {
        Long tenantId = tenantContext.requireTenantId();
        Trip trip = tripRepository.findByIdAndTenantId(tripId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found."));
        Delivery delivery = deliveryRepository.findByTripIdAndTenantId(
                        trip.getId(),
                        tenantId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Delivery record not found."));
        return DeliverySummary.from(delivery);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
