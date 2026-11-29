package com.fleetflow.backend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "transport_request_history")
public class TransportRequestHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "changed_at", nullable = false)
    private OffsetDateTime changedAt = OffsetDateTime.now();

    @Column(name = "changed_by_user_id")
    private Long changedByUserId;

    protected TransportRequestHistory() {
    }

    TransportRequestHistory(
            Long tenantId,
            Long requestId,
            TransportRequestStatus status,
            Long changedByUserId) {
        this.tenantId = tenantId;
        this.requestId = requestId;
        this.status = status.name();
        this.changedByUserId = changedByUserId;
    }

    public Long getId() {
        return id;
    }

    public String getStatus() {
        return status;
    }

    public OffsetDateTime getChangedAt() {
        return changedAt;
    }
}
