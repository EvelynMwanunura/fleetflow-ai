package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "deliveries")
public class Delivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "trip_id", nullable = false, unique = true)
    private Long tripId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "recipient_name", length = 200)
    private String recipientName;

    @Column(name = "delivered_at")
    private OffsetDateTime deliveredAt;

    @Column(name = "proof_document_key", length = 500)
    private String proofDocumentKey;

    @Column(length = 2000)
    private String notes;

    @Column(name = "failed_reason", length = 1000)
    private String failedReason;

    protected Delivery() {
    }

    public Delivery(Long tenantId, Long tripId) {
        this.tenantId = tenantId;
        this.tripId = tripId;
        this.status = "PENDING";
    }

    public Long getId() {
        return id;
    }

    public Long getTripId() {
        return tripId;
    }

    public String getStatus() {
        return status;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public OffsetDateTime getDeliveredAt() {
        return deliveredAt;
    }

    public String getProofDocumentKey() {
        return proofDocumentKey;
    }

    public String getNotes() {
        return notes;
    }

    public String getFailedReason() {
        return failedReason;
    }

    void record(
            String status,
            String recipientName,
            OffsetDateTime deliveredAt,
            String proofDocumentKey,
            String notes,
            String failedReason) {
        this.status = status;
        this.recipientName = recipientName;
        this.deliveredAt = deliveredAt;
        this.proofDocumentKey = proofDocumentKey;
        this.notes = notes;
        this.failedReason = failedReason;
    }

    void cancelIfPending() {
        if ("PENDING".equals(status)) {
            status = "CANCELLED";
        }
    }
}
