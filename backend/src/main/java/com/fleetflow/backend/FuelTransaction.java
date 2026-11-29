package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "fuel_transactions")
public class FuelTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    @Column(name = "quantity_litres", nullable = false, precision = 12, scale = 3)
    private BigDecimal quantityLitres;

    @Column(name = "unit_price", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "total_cost", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalCost;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "odometer_reading", nullable = false, precision = 14, scale = 2)
    private BigDecimal odometerReading;

    @Column(name = "fuel_station", length = 200)
    private String fuelStation;

    protected FuelTransaction() {
    }

    public FuelTransaction(
            Long tenantId,
            Long vehicleId,
            OffsetDateTime occurredAt,
            BigDecimal quantityLitres,
            BigDecimal unitPrice,
            BigDecimal totalCost,
            String currency,
            BigDecimal odometerReading,
            String fuelStation) {
        this.tenantId = tenantId;
        this.vehicleId = vehicleId;
        this.occurredAt = occurredAt;
        this.quantityLitres = quantityLitres;
        this.unitPrice = unitPrice;
        this.totalCost = totalCost;
        this.currency = currency;
        this.odometerReading = odometerReading;
        this.fuelStation = fuelStation;
    }

    public Long getId() {
        return id;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public OffsetDateTime getOccurredAt() {
        return occurredAt;
    }

    public BigDecimal getQuantityLitres() {
        return quantityLitres;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getTotalCost() {
        return totalCost;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getOdometerReading() {
        return odometerReading;
    }

    public String getFuelStation() {
        return fuelStation;
    }
}
