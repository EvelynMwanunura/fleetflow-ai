package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "transport_requests")
public class TransportRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "pickup_location", nullable = false, length = 500)
    private String pickupLocation;

    @Column(name = "delivery_location", nullable = false, length = 500)
    private String deliveryLocation;

    @Column(name = "requested_pickup_at", nullable = false)
    private OffsetDateTime requestedPickupAt;

    @Column(name = "cargo_description", nullable = false, length = 2000)
    private String cargoDescription;

    @Column(name = "cargo_weight", nullable = false, precision = 12, scale = 3)
    private BigDecimal cargoWeight;

    @Column(name = "required_capacity", precision = 12, scale = 3)
    private BigDecimal requiredCapacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TransportRequestStatus status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    protected TransportRequest() {
    }

    public TransportRequest(
            Long tenantId,
            Long customerId,
            String pickupLocation,
            String deliveryLocation,
            OffsetDateTime requestedPickupAt,
            String cargoDescription,
            BigDecimal cargoWeight,
            BigDecimal requiredCapacity) {
        this.tenantId = tenantId;
        this.customerId = customerId;
        this.pickupLocation = pickupLocation;
        this.deliveryLocation = deliveryLocation;
        this.requestedPickupAt = requestedPickupAt;
        this.cargoDescription = cargoDescription;
        this.cargoWeight = cargoWeight;
        this.requiredCapacity = requiredCapacity;
        this.status = TransportRequestStatus.REQUESTED;
    }

    public Long getId() {
        return id;
    }

    Long getTenantId() {
        return tenantId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public String getPickupLocation() {
        return pickupLocation;
    }

    public String getDeliveryLocation() {
        return deliveryLocation;
    }

    public OffsetDateTime getRequestedPickupAt() {
        return requestedPickupAt;
    }

    public String getCargoDescription() {
        return cargoDescription;
    }

    public BigDecimal getCargoWeight() {
        return cargoWeight;
    }

    public BigDecimal getRequiredCapacity() {
        return requiredCapacity;
    }

    public TransportRequestStatus getStatus() {
        return status;
    }

    void transitionTo(TransportRequestStatus newStatus) {
        this.status = newStatus;
        this.updatedAt = OffsetDateTime.now();
    }
}
