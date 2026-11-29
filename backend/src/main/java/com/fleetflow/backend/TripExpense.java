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
@Table(name = "trip_expenses")
public class TripExpense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    @Column(nullable = false, length = 60)
    private String category;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "expense_date", nullable = false)
    private OffsetDateTime expenseDate;

    @Column(name = "document_key", length = 500)
    private String documentKey;

    @Column(length = 1000)
    private String notes;

    protected TripExpense() {
    }

    public TripExpense(
            Long tenantId,
            Long tripId,
            String category,
            BigDecimal amount,
            String currency,
            OffsetDateTime expenseDate,
            String documentKey,
            String notes) {
        this.tenantId = tenantId;
        this.tripId = tripId;
        this.category = category;
        this.amount = amount;
        this.currency = currency;
        this.expenseDate = expenseDate;
        this.documentKey = documentKey;
        this.notes = notes;
    }

    public Long getId() {
        return id;
    }

    public Long getTripId() {
        return tripId;
    }

    public String getCategory() {
        return category;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public OffsetDateTime getExpenseDate() {
        return expenseDate;
    }

    public String getDocumentKey() {
        return documentKey;
    }

    public String getNotes() {
        return notes;
    }
}
