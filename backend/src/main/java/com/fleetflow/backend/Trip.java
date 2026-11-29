package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "trips")
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "transport_request_id", nullable = false)
    private Long transportRequestId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "driver_id", nullable = false)
    private Long driverId;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TripStatus status;

    @Column(name = "pickup_location", nullable = false, length = 500)
    private String pickupLocation;

    @Column(name = "destination_location", nullable = false, length = 500)
    private String destinationLocation;

    @Column(name = "planned_departure_at")
    private OffsetDateTime plannedDepartureAt;

    @Column(name = "actual_departure_at")
    private OffsetDateTime actualDepartureAt;

    @Column(name = "actual_arrival_at")
    private OffsetDateTime actualArrivalAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    protected Trip() {
    }

    public Trip(
            Long tenantId,
            Long transportRequestId,
            Long customerId,
            Long driverId,
            Long vehicleId,
            String pickupLocation,
            String destinationLocation,
            OffsetDateTime plannedDepartureAt) {
        this.tenantId = tenantId;
        this.transportRequestId = transportRequestId;
        this.customerId = customerId;
        this.driverId = driverId;
        this.vehicleId = vehicleId;
        this.pickupLocation = pickupLocation;
        this.destinationLocation = destinationLocation;
        this.plannedDepartureAt = plannedDepartureAt;
        this.status = TripStatus.PLANNED;
    }

    public Long getId() {
        return id;
    }

    Long getTenantId() {
        return tenantId;
    }

    public Long getTransportRequestId() {
        return transportRequestId;
    }

    public Long getDriverId() {
        return driverId;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public TripStatus getStatus() {
        return status;
    }

    public String getPickupLocation() {
        return pickupLocation;
    }

    public String getDestinationLocation() {
        return destinationLocation;
    }

    public OffsetDateTime getPlannedDepartureAt() {
        return plannedDepartureAt;
    }

    public OffsetDateTime getActualDepartureAt() {
        return actualDepartureAt;
    }

    public OffsetDateTime getActualArrivalAt() {
        return actualArrivalAt;
    }

    void start(OffsetDateTime now) {
        status = TripStatus.IN_PROGRESS;
        actualDepartureAt = now;
    }

    void complete(OffsetDateTime now) {
        status = TripStatus.COMPLETED;
        actualArrivalAt = now;
    }

    void cancel() {
        status = TripStatus.CANCELLED;
    }
}
