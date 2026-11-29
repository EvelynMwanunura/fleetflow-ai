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
@Table(name = "maintenance_records")
public class MaintenanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Column(name = "service_date", nullable = false)
    private OffsetDateTime serviceDate;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal mileage;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "service_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal serviceCost;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MaintenanceStatus status;

    @Column(name = "next_service_date")
    private OffsetDateTime nextServiceDate;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    protected MaintenanceRecord() {
    }

    public MaintenanceRecord(
            Long tenantId,
            Long vehicleId,
            OffsetDateTime serviceDate,
            BigDecimal mileage,
            String description,
            BigDecimal serviceCost,
            String currency,
            OffsetDateTime nextServiceDate) {
        this.tenantId = tenantId;
        this.vehicleId = vehicleId;
        this.serviceDate = serviceDate;
        this.mileage = mileage;
        this.description = description;
        this.serviceCost = serviceCost;
        this.currency = currency;
        this.nextServiceDate = nextServiceDate;
        this.status = MaintenanceStatus.SCHEDULED;
    }

    public Long getId() {
        return id;
    }

    Long getTenantId() {
        return tenantId;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public OffsetDateTime getServiceDate() {
        return serviceDate;
    }

    public BigDecimal getMileage() {
        return mileage;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getServiceCost() {
        return serviceCost;
    }

    public String getCurrency() {
        return currency;
    }

    public MaintenanceStatus getStatus() {
        return status;
    }

    public OffsetDateTime getNextServiceDate() {
        return nextServiceDate;
    }

    void setStatus(MaintenanceStatus status) {
        this.status = status;
    }
}
